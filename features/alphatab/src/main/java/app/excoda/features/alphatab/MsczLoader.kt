package app.excoda.features.alphatab

import android.content.Context
import android.net.Uri
import app.excoda.core.logging.LxLog
import app.excoda.features.registra.RegistraApiFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException

internal class MsczLoader(
    private val webViewHolder: AlphaTabWebViewHolder,
    private val apiFactory: RegistraApiFactory,
    private val context: Context,
) {

    suspend fun loadMsczFile(
        uri: Uri,
        registraHost: String,
        registraApiKey: String,
        onError: (String) -> Unit
    ) {
        val isFileSwitch = webViewHolder.currentFileUri != null && webViewHolder.currentFileUri != uri.toString()

        webViewHolder.scoreData = null
        webViewHolder.lastAppliedSettings = null

        if (isFileSwitch) {
            LxLog.d("AlphaTab", "File switch detected, resetting viewer")
            withContext(Dispatchers.Main) {
                webViewHolder.callJs("window.AlphaTabBridge.resetViewer()") { result ->
                    LxLog.d("AlphaTab", "Reset complete: $result")
                }
            }
        }

        webViewHolder.onLoadingChanged?.invoke(true)

        try {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }

            if (bytes == null) {
                LxLog.w("AlphaTab", "No data for $uri")
                onError("Failed to read .mscz file")
                webViewHolder.onLoadingChanged?.invoke(false)
                return
            }

            val tempFile = withContext(Dispatchers.IO) {
                File.createTempFile("mscz_", ".mscz", context.cacheDir).apply {
                    writeBytes(bytes)
                }
            }

            try {
                val api = apiFactory.create(registraHost, registraApiKey) { false }

                val requestBody = tempFile.asRequestBody("application/octet-stream".toMediaTypeOrNull())
                val multipartBody = MultipartBody.Part.createFormData("file", tempFile.name, requestBody)

                val response = withContext(Dispatchers.IO) {
                    api.convertMscz(multipartBody)
                }

                if (response.isSuccessful) {
                    val convertedBytes = response.body()?.bytes()
                    if (convertedBytes != null) {
                        webViewHolder.scoreData = convertedBytes
                        webViewHolder.handleLoadedScore(convertedBytes)
                    } else {
                        LxLog.e("AlphaTab", "Empty response from Registra conversion")
                        onError("Conversion failed: empty response")
                        webViewHolder.onLoadingChanged?.invoke(false)
                    }
                } else {
                    val errorBody = response.errorBody()?.string()
                    val errorMsg = try {
                        errorBody?.let {
                            JSONObject(it).getString("error")
                        } ?: "Unknown error"
                    } catch (e: Exception) {
                        LxLog.e("AlphaTab", "Error parsing error response", e)
                        errorBody ?: "Unknown error"
                    }
                    LxLog.e("AlphaTab", "Registra conversion failed: ${response.code()} - $errorMsg")
                    onError("Conversion failed: $errorMsg")
                    webViewHolder.onLoadingChanged?.invoke(false)
                }
            } finally {
                withContext(Dispatchers.IO) {
                    tempFile.delete()
                }
            }
        } catch (e: CancellationException) {
            LxLog.d("AlphaTab", "MSCZ conversion cancelled (user navigated away)", e)
            webViewHolder.onLoadingChanged?.invoke(false)
        } catch (e: UnknownHostException) {
            LxLog.e("AlphaTab", "Failed to connect to Registra", e)
            onError("Cannot connect to Registra server")
            webViewHolder.onLoadingChanged?.invoke(false)
        } catch (e: SocketTimeoutException) {
            LxLog.e("AlphaTab", "Registra connection timeout", e)
            onError("Registra server timeout")
            webViewHolder.onLoadingChanged?.invoke(false)
        } catch (e: Exception) {
            LxLog.e("AlphaTab", "Failed to convert .mscz file", e)
            onError("Failed to convert file")
            webViewHolder.onLoadingChanged?.invoke(false)
        }
    }
}