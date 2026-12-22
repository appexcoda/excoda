package app.excoda.data.registra

import android.content.Context
import android.net.Uri
import app.excoda.data.files.ScoreFileStore
import app.excoda.data.localnet.LocalNetworkAccess
import app.excoda.data.settings.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.net.ConnectException
import java.net.UnknownHostException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

enum class RegistraFailureReason {
    NOT_CONFIGURED,
    UNREACHABLE,
    REFUSED,
    TIMEOUT,
    TLS,
    REJECTED,
    SERVER,
    LOCAL,
    LOCAL_NETWORK_NOT_GRANTED,
}

internal class RegistraLocalIoException(message: String, cause: Throwable? = null) : IOException(message, cause)

internal class RegistraLocalNetworkNotGrantedException : IOException("Local network access is not granted")

internal class RegistraShortCopyException(message: String) : IOException(message)

internal fun certificateRejectionIn(expected: Throwable): CertificateRejectedException? =
    generateSequence(expected) { it.cause }
        .filterIsInstance<CertificateRejectedException>()
        .firstOrNull()

internal fun uploadFailureOf(expected: Exception): UploadOutcome.Failed = UploadOutcome.Failed(
    registraFailureReasonOf(expected),
    expected.message.orEmpty(),
    certificateRejectionIn(expected)?.certificate,
)

internal fun registraFailureReasonOf(expected: Exception): RegistraFailureReason = when (expected) {
    is CancellationException -> throw expected
    is RegistraShortCopyException -> RegistraFailureReason.SERVER
    is RegistraLocalIoException -> RegistraFailureReason.LOCAL
    is RegistraLocalNetworkNotGrantedException -> RegistraFailureReason.LOCAL_NETWORK_NOT_GRANTED
    is CertificateRejectedException -> RegistraFailureReason.REJECTED
    is SSLHandshakeException -> sslFailureReason(expected)
    is SSLException -> RegistraFailureReason.TLS
    is InterruptedIOException -> RegistraFailureReason.TIMEOUT
    is ConnectException -> RegistraFailureReason.REFUSED
    is UnknownHostException -> RegistraFailureReason.UNREACHABLE
    is IOException -> RegistraFailureReason.UNREACHABLE
    else -> RegistraFailureReason.SERVER
}

internal fun copyWithLength(source: InputStream, sink: OutputStream, advertised: Long) {
    val copied = source.copyTo(sink)
    if (advertised > copied) {
        throw RegistraShortCopyException("The server sent less data than advertised")
    }
}

internal suspend fun Call.executeCancellable(): Response = suspendCancellableCoroutine { continuation ->
    enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response)
            }
        },
    )
    continuation.invokeOnCancellation { cancel() }
}

internal class RegistraLocalSink(private val sink: OutputStream) : OutputStream() {

    override fun write(b: Int) {
        guard { sink.write(b) }
    }

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        guard { sink.write(buffer, offset, length) }
    }

    override fun flush() {
        guard { sink.flush() }
    }

    override fun close() {
        guard { sink.close() }
    }

    private inline fun guard(block: () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (expected: IOException) {
            throw RegistraLocalIoException(expected.message.orEmpty(), expected)
        }
    }
}

sealed interface RegistraResult<out T> {
    data class Success<T>(val data: T) : RegistraResult<T>
    data class Error(
        val reason: RegistraFailureReason,
        val message: String = "",
        val certificate: CertificateInfo? = null,
    ) : RegistraResult<Nothing>
}

sealed interface UploadOutcome {
    data object Uploaded : UploadOutcome
    data class Conflict(val existingFileId: Long, val existingFileName: String) : UploadOutcome
    data class Failed(
        val reason: RegistraFailureReason,
        val detail: String? = null,
        val certificate: CertificateInfo? = null,
    ) : UploadOutcome
}

data class RegistraPage(val results: List<FileResult>, val page: Int, val totalPages: Int, val total: Int)

data class RegistraSearchQuery(
    val text: String = "",
    val artist: String = "",
    val title: String = "",
    val fileType: String? = null,
)

interface RegistraRepository {
    suspend fun health(host: String, apiKey: String): RegistraResult<Unit>
    suspend fun search(query: RegistraSearchQuery, page: Int): RegistraResult<RegistraPage>
    suspend fun uploadDisplayName(source: Uri): String?
    suspend fun upload(source: Uri, fileName: String): UploadOutcome
    suspend fun delete(fileId: Long): RegistraResult<Unit>
    suspend fun download(fileId: Long, destination: Uri): RegistraResult<Unit>
    suspend fun preview(fileId: Long, destination: File): RegistraResult<Unit>
    suspend fun convertMscz(source: Uri, destination: File): RegistraResult<Unit>
}

class RegistraRepositoryImpl(
    @ApplicationContext private val context: Context,
    private val store: AppSettings,
    private val certificateStore: RegistraCertificateStore,
    private val fileStore: ScoreFileStore,
    private val localNetworkAccess: LocalNetworkAccess,
    private val defaultCallTimeout: Duration,
) : RegistraRepository {

    private val derivedClients = ConcurrentHashMap<String, OkHttpClient>()

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT.toJavaDuration())
        .readTimeout(TIMEOUT.toJavaDuration())
        .writeTimeout(TIMEOUT.toJavaDuration())
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun health(host: String, apiKey: String): RegistraResult<Unit> = runOrFailure {
        if (host.isBlank() || apiKey.isBlank()) return@runOrFailure notConfigured()
        withIo {
            clientFor(host, HEALTH_TIMEOUT).newCall(
                requestFor(endpointUrl(host, "health"), apiKey).get().build(),
            ).executeCancellable().use { response ->
                if (response.isSuccessful) RegistraResult.Success(Unit) else serverError(response)
            }
        }
    }

    override suspend fun search(query: RegistraSearchQuery, page: Int): RegistraResult<RegistraPage> = runOrFailure {
        val credentials = credentials() ?: return@runOrFailure notConfigured()
        withIo {
            val url = endpointUrl(credentials.host, "search").newBuilder()
                .addQueryParameter("page", page.toString())
                .addQueryParameter("page_size", PAGE_SIZE.toString())
                .apply {
                    query.text.takeIf { it.isNotBlank() }?.let { addQueryParameter("text", it) }
                    query.artist.takeIf { it.isNotBlank() }?.let { addQueryParameter("artist", it) }
                    query.title.takeIf { it.isNotBlank() }?.let { addQueryParameter("title", it) }
                    query.fileType?.takeIf { it.isNotBlank() }?.let { addQueryParameter("file_type", it) }
                }
                .build()
            clientFor(credentials.host).newCall(
                requestFor(url, credentials.apiKey).get().build(),
            ).executeCancellable().use { response ->
                if (!response.isSuccessful) {
                    serverError(response)
                } else {
                    decodedSearch(response.body.string())
                }
            }
        }
    }

    override suspend fun upload(source: Uri, fileName: String): UploadOutcome {
        val credentials = credentials() ?: return uploadNotConfigured()
        return withIo {
            try {
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(FILE_PART, fileName, streamBody(source, fileName))
                    .build()
                clientFor(credentials.host).newCall(
                    requestFor(endpointUrl(credentials.host, "files"), credentials.apiKey).post(body).build(),
                ).executeCancellable().use { response ->
                    when {
                        response.isSuccessful -> UploadOutcome.Uploaded
                        response.code == HTTP_CONFLICT -> conflictOutcome(response)
                        else -> uploadFailure(response)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (expected: Exception) {
                uploadFailure(expected)
            }
        }
    }

    override suspend fun delete(fileId: Long): RegistraResult<Unit> = runOrFailure {
        val credentials = credentials() ?: return@runOrFailure notConfigured()
        withIo {
            clientFor(credentials.host).newCall(
                requestFor(endpointUrl(credentials.host, "files/$fileId"), credentials.apiKey).delete().build(),
            ).executeCancellable().use { response ->
                if (response.isSuccessful) RegistraResult.Success(Unit) else serverError(response)
            }
        }
    }

    override suspend fun download(fileId: Long, destination: Uri): RegistraResult<Unit> = runOrFailure {
        val credentials = credentials() ?: return@runOrFailure notConfigured()
        withIo {
            clientFor(credentials.host).newCall(
                requestFor(endpointUrl(credentials.host, "files/$fileId"), credentials.apiKey).get().build(),
            ).executeCancellable().use { response ->
                when {
                    !response.isSuccessful -> serverError(response)
                    destination.scheme == FILE_SCHEME -> writeBody(response, fileDestination(destination))
                    else -> writeDocument(response, destination)
                }
            }
        }
    }

    override suspend fun preview(fileId: Long, destination: File): RegistraResult<Unit> = runOrFailure {
        val credentials = credentials() ?: return@runOrFailure notConfigured()
        withIo {
            clientFor(credentials.host).newCall(
                requestFor(endpointUrl(credentials.host, "files/$fileId/preview"), credentials.apiKey).get().build(),
            ).executeCancellable().use { response ->
                if (response.isSuccessful) writeBody(response, destination) else serverError(response)
            }
        }
    }

    override suspend fun convertMscz(source: Uri, destination: File): RegistraResult<Unit> = runOrFailure {
        val credentials = credentials() ?: return@runOrFailure notConfigured()
        withIo {
            val fileName = conversionName(source)
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(FILE_PART, fileName, streamBody(source, fileName))
                .build()
            clientFor(credentials.host).newCall(
                requestFor(endpointUrl(credentials.host, "mscz"), credentials.apiKey).post(body).build(),
            ).executeCancellable().use { response ->
                if (response.isSuccessful) writeBody(response, destination) else serverError(response)
            }
        }
    }

    private fun decodedSearch(body: String): RegistraResult<RegistraPage> = try {
        val decoded = registraJson.decodeFromString<SearchResponse>(body)
        RegistraResult.Success(
            RegistraPage(
                results = decoded.results.orEmpty(),
                page = decoded.page,
                totalPages = decoded.totalPages,
                total = decoded.total,
            ),
        )
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (expected: Exception) {
        RegistraResult.Error(RegistraFailureReason.SERVER, UNREADABLE_BODY)
    }

    private fun writeBody(response: Response, destination: File): RegistraResult<Unit> {
        destination.parentFile?.mkdirs()
        val temp = File(destination.parentFile, destination.name + "." + System.nanoTime() + TEMP_SUFFIX)
        try {
            localOutput(temp).use { sink -> copyBody(response, sink) }
            return when {
                temp.length() == 0L -> RegistraResult.Error(RegistraFailureReason.SERVER, EMPTY_BODY)
                moveOnto(temp, destination) -> RegistraResult.Success(Unit)
                else -> RegistraResult.Error(RegistraFailureReason.SERVER, RENAME_FAILED)
            }
        } finally {
            temp.delete()
        }
    }

    private fun writeDocument(response: Response, destination: Uri): RegistraResult<Unit> {
        val directory = File(context.cacheDir, RegistraScratchCleaner.DIRECTORY)
        directory.mkdirs()
        val temp = File(directory, DOWNLOAD_PREFIX + System.nanoTime() + TEMP_SUFFIX)
        try {
            localOutput(temp).use { sink -> copyBody(response, sink) }
            if (temp.length() == 0L) return RegistraResult.Error(RegistraFailureReason.SERVER, EMPTY_BODY)
            commitCopy(temp, destination)
            return RegistraResult.Success(Unit)
        } finally {
            temp.delete()
        }
    }

    private fun copyBody(response: Response, sink: OutputStream) {
        response.body.byteStream().use { stream ->
            copyWithLength(stream, sink, response.body.contentLength())
        }
    }

    private fun commitCopy(temp: File, destination: Uri) = try {
        val output = context.contentResolver.openOutputStream(destination, WRITE_TRUNCATE)
            ?: throw RegistraLocalIoException(NO_DESTINATION)
        output.use { sink ->
            temp.inputStream().use { stream -> stream.copyTo(sink) }
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (expected: RegistraLocalIoException) {
        throw expected
    } catch (expected: Exception) {
        throw RegistraLocalIoException(NO_DESTINATION, expected)
    }

    private fun localOutput(file: File): OutputStream = try {
        RegistraLocalSink(file.outputStream())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (expected: IOException) {
        throw RegistraLocalIoException(LOCAL_WRITE, expected)
    } catch (expected: SecurityException) {
        throw RegistraLocalIoException(LOCAL_WRITE, expected)
    }

    private fun fileDestination(destination: Uri): File =
        destination.path?.let { File(it) } ?: throw RegistraLocalIoException(NO_DESTINATION)

    private fun moveOnto(temp: File, destination: File): Boolean = try {
        Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        true
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (expected: Exception) {
        false
    }

    private suspend fun credentials(): RegistraCredentials? = readCredentials(store).takeIf { it.configured }

    override suspend fun uploadDisplayName(source: Uri): String? {
        val resolved = fileStore.resolveDisplayName(source)
        val name = resolved?.takeIf { it.isNotBlank() } ?: return null
        return name.substringAfterLast('/').substringAfterLast('\\').takeIf { it.isNotBlank() }
    }

    private suspend fun conversionName(source: Uri): String =
        uploadDisplayName(source)?.ifBlank { null } ?: (GENERATED_NAME_PREFIX + System.currentTimeMillis())

    private fun notConfigured(): RegistraResult.Error = RegistraResult.Error(RegistraFailureReason.NOT_CONFIGURED)

    private fun uploadNotConfigured(): UploadOutcome.Failed = UploadOutcome.Failed(RegistraFailureReason.NOT_CONFIGURED)

    private fun uploadFailure(expected: Exception): UploadOutcome.Failed = uploadFailureOf(expected)

    private fun uploadFailure(response: Response): UploadOutcome.Failed =
        serverError(response).let { UploadOutcome.Failed(it.reason, it.message) }

    private fun streamBody(source: Uri, fileName: String): RequestBody = object : RequestBody() {
        override fun contentType() = registraMimeType(fileName).toMediaTypeOrNull()

        override fun contentLength(): Long = -1L

        override fun writeTo(sink: okio.BufferedSink) {
            openSource(source).use { stream ->
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                while (true) {
                    val read = readSource(stream, buffer)
                    if (read == -1) break
                    sink.write(buffer, 0, read)
                }
            }
        }
    }

    private fun readSource(stream: InputStream, buffer: ByteArray): Int = try {
        stream.read(buffer)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (expected: IOException) {
        throw RegistraLocalIoException(NO_STREAM, expected)
    }

    private fun openSource(source: Uri): InputStream = try {
        context.contentResolver.openInputStream(source) ?: throw RegistraLocalIoException(NO_STREAM)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (expected: RegistraLocalIoException) {
        throw expected
    } catch (expected: IOException) {
        throw RegistraLocalIoException(NO_STREAM, expected)
    } catch (expected: SecurityException) {
        throw RegistraLocalIoException(NO_STREAM, expected)
    }

    private fun conflictOutcome(response: Response): UploadOutcome {
        val body = response.body.string()
        val conflict = parseConflictResponse(body)
        if (conflict != null) {
            return UploadOutcome.Conflict(conflict.existingFile.id, conflict.existingFile.filename)
        }
        return UploadOutcome.Failed(
            RegistraFailureReason.SERVER,
            parseErrorMessage(body) ?: ALREADY_EXISTS,
        )
    }

    private fun serverError(response: Response): RegistraResult.Error = RegistraResult.Error(
        RegistraFailureReason.SERVER,
        parseErrorMessage(response.body.string()) ?: "HTTP ${response.code}",
    )

    private fun failure(expected: Exception): RegistraResult.Error = RegistraResult.Error(
        registraFailureReasonOf(expected),
        expected.message.orEmpty(),
        certificateRejectionIn(expected)?.certificate,
    )

    private suspend fun <T> runOrFailure(block: suspend () -> RegistraResult<T>): RegistraResult<T> = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (expected: Exception) {
        failure(expected)
    }

    private suspend fun <T> withIo(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    internal suspend fun clientFor(host: String, callTimeout: Duration? = null): OkHttpClient {
        if (!localNetworkAccess.granted()) throw RegistraLocalNetworkNotGrantedException()
        val normalized = normalizedHost(host)
        val fingerprint = certificateStore.storedFingerprint(normalized)
        val timeout = callTimeout ?: defaultCallTimeout
        val key = "$normalized|$fingerprint|$timeout"
        return derivedClients.getOrPut(key) { derivedClient(normalized, fingerprint, timeout) }
    }

    private fun derivedClient(host: String, fingerprint: String?, callTimeout: Duration): OkHttpClient {
        val trustManager = TofuTrustManager(host, fingerprint)
        val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
        return baseClient.newBuilder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .hostnameVerifier(RegistraHostnameVerifier(host))
            .callTimeout(callTimeout.toJavaDuration())
            .build()
    }

    private fun endpointUrl(host: String, path: String): HttpUrl {
        val normalized = normalizedHost(host)
        val scheme = normalized.substringBefore("://", "")
        require(scheme.isEmpty() || scheme.equals(SCHEME_HTTPS, ignoreCase = true)) { HTTPS_REQUIRED }
        val base = if (normalized.lowercase().startsWith(SCHEME_PREFIX)) normalized else "$SCHEME_PREFIX$normalized"
        return base.trimEnd('/').plus("/api/v1/$path").toHttpUrlOrNull()
            ?: throw IllegalArgumentException(BAD_HOST)
    }

    private fun normalizedHost(host: String): String = RegistraSettingsRegistry.normalizedHost(host)

    private fun requestFor(url: HttpUrl, apiKey: String): Request.Builder =
        Request.Builder().url(url).header(API_KEY_HEADER, apiKey)

    private companion object {
        const val API_KEY_HEADER = "X-API-Key"
        const val SCHEME_PREFIX = "https://"
        const val SCHEME_HTTPS = "https"
        const val HTTPS_REQUIRED = "The server address must start with https://"
        const val BAD_HOST = "The server address is not valid"
        const val FILE_PART = "file"
        const val COPY_BUFFER_SIZE = 64 * 1024
        const val PAGE_SIZE = 20
        const val HTTP_CONFLICT = 409
        const val NO_DESTINATION = "Could not open the destination"
        const val NO_STREAM = "Could not read the selected file"
        const val ALREADY_EXISTS = "File already exists"
        const val GENERATED_NAME_PREFIX = "upload_"
        const val EMPTY_BODY = "The server returned no file"
        const val UNREADABLE_BODY = "The server response could not be read"
        const val WRITE_TRUNCATE = "wt"
        const val RENAME_FAILED = "Could not store the file"
        const val LOCAL_WRITE = "Could not write the file on this device"
        const val TEMP_SUFFIX = ".part"
        const val DOWNLOAD_PREFIX = "download_"
        const val FILE_SCHEME = "file"
        val TIMEOUT = 30.seconds
        val HEALTH_TIMEOUT = 10.seconds
    }
}

private fun sslFailureReason(expected: SSLHandshakeException): RegistraFailureReason =
    if (certificateRejectionIn(expected) != null) {
        RegistraFailureReason.REJECTED
    } else {
        RegistraFailureReason.TLS
    }
