package app.excoda.data.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.toJavaDuration

enum class UpdateFailureReason {
    UNREACHABLE,
    TIMEOUT,
    TLS,
    SERVER,
    MALFORMED,
}

data class UpdateRelease(
    val version: String,
    val name: String,
    val notes: String,
    val url: String,
    val publishedAt: String,
)

sealed interface UpdatesCheckOutcome {
    data class Available(val release: UpdateRelease) : UpdatesCheckOutcome
    data object UpToDate : UpdatesCheckOutcome
    data class Failed(val reason: UpdateFailureReason) : UpdatesCheckOutcome
}

interface UpdateRepository {
    suspend fun latestRelease(currentVersion: String): UpdatesCheckOutcome
}

class HttpUpdateRepository(client: OkHttpClient, private val endpoint: HttpUrl, timeout: Duration) : UpdateRepository {

    private val callClient = client.newBuilder()
        .callTimeout(timeout.toJavaDuration())
        .build()

    override suspend fun latestRelease(currentVersion: String): UpdatesCheckOutcome = withContext(Dispatchers.IO) {
        try {
            callClient.executeAwait(releaseRequest()).use { response -> verdictOn(response, currentVersion) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (expected: Exception) {
            UpdatesCheckOutcome.Failed(updateFailureReasonOf(expected))
        }
    }

    private fun releaseRequest(): Request = Request.Builder()
        .url(endpoint)
        .header(ACCEPT_HEADER, GITHUB_MEDIA_TYPE)
        .build()

    private fun verdictOn(response: Response, currentVersion: String): UpdatesCheckOutcome =
        if (response.isSuccessful) {
            compareRelease(readRelease(response), currentVersion)
        } else {
            UpdatesCheckOutcome.Failed(UpdateFailureReason.SERVER)
        }

    private fun compareRelease(release: UpdateRelease?, currentVersion: String): UpdatesCheckOutcome = when {
        release == null -> UpdatesCheckOutcome.Failed(UpdateFailureReason.MALFORMED)
        isNewerVersion(release.version, currentVersion) -> UpdatesCheckOutcome.Available(release)
        else -> UpdatesCheckOutcome.UpToDate
    }

    private fun readRelease(response: Response): UpdateRelease? =
        parseRelease(response.body.string())?.takeIf { readsAsVersion(it.version) }

    private fun parseRelease(body: String): UpdateRelease? {
        val payload = runCatching { updateJson.decodeFromString<ReleasePayload>(body) }.getOrNull() ?: return null
        return UpdateRelease(
            version = payload.tagName.removePrefix("v").removePrefix("V"),
            name = payload.name.orEmpty(),
            notes = payload.body.orEmpty(),
            url = payload.htmlUrl.orEmpty(),
            publishedAt = payload.publishedAt.orEmpty(),
        )
    }

    private fun readsAsVersion(value: String): Boolean =
        value.isNotBlank() && value.split('.').any { it.toBigIntegerOrNull() != null }

    private companion object {
        const val ACCEPT_HEADER = "Accept"
        const val GITHUB_MEDIA_TYPE = "application/vnd.github+json"
    }
}

private val updateJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class ReleasePayload(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("name") val name: String? = null,
    @SerialName("body") val body: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
)

internal fun updateFailureReasonOf(expected: Exception): UpdateFailureReason = when (expected) {
    is InterruptedIOException -> UpdateFailureReason.TIMEOUT
    is SSLException -> UpdateFailureReason.TLS
    is IOException -> UpdateFailureReason.UNREACHABLE
    else -> UpdateFailureReason.SERVER
}

private suspend fun OkHttpClient.executeAwait(request: Request): Response =
    suspendCancellableCoroutine { continuation ->
        val call = newCall(request)
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    continuation.resume(response)
                }
            },
        )
        continuation.invokeOnCancellation { call.cancel() }
    }
