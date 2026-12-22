package app.excoda.data.files

import android.content.Context
import android.content.Intent
import android.content.UriPermission
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.net.toUri
import app.excoda.data.repo.NewScore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

class ScoreFileStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val granter: UriPermissionGranter,
) : UriPermissionReleaser,
    UriGrantReader,
    UriGrantSweeper {
    suspend fun resolveDisplayName(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            runInterruptible {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val column = cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)
                            cursor.getString(column)?.takeIf { it.isNotBlank() }
                        } else {
                            null
                        }
                    }
                    ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun folderNameOf(uri: Uri): String? = treeDocumentId(uri)
        ?.substringAfter(DOCUMENT_ID_SEPARATOR, "")
        ?.substringAfterLast('/')
        ?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }

    suspend fun resolveDevicePath(uri: Uri): String? = withContext(Dispatchers.IO) {
        if (uri.authority != EXTERNAL_STORAGE_AUTHORITY) return@withContext null
        val documentId = treeDocumentId(uri) ?: return@withContext null
        val volumeId = documentId.substringBefore(DOCUMENT_ID_SEPARATOR, documentId)
        val relative = documentId.substringAfter(DOCUMENT_ID_SEPARATOR, "")
        mountedRoot(volumeId)?.let { root -> if (relative.isEmpty()) root else "$root/$relative" }
    }

    private fun treeDocumentId(uri: Uri): String? = try {
        DocumentsContract.getTreeDocumentId(uri).takeIf { it.isNotBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun mountedRoot(volumeId: String): String? = if (volumeId == PRIMARY_VOLUME) {
        Environment.getExternalStorageDirectory().path
    } else {
        removableVolumeRoot(volumeId)
    }

    private fun removableVolumeRoot(volumeId: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return context.getSystemService(StorageManager::class.java)
            ?.storageVolumes
            ?.firstOrNull { it.uuid.equals(volumeId, ignoreCase = true) }
            ?.directory
            ?.path
    }

    suspend fun resolveExtension(uri: Uri): String? =
        resolveDisplayName(uri)?.let(ScoreFileNameParser::parse)?.extension

    suspend fun isPermissionMissing(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        withTimeoutOrNull(PROBE_TIMEOUT) { runInterruptible { probePermissionMissing(uri) } } ?: false
    }

    private fun probePermissionMissing(uri: Uri): Boolean = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            it.moveToFirst()
            false
        } ?: false
    } catch (e: CancellationException) {
        throw e
    } catch (_: SecurityException) {
        true
    } catch (_: Exception) {
        false
    }

    suspend fun takePersistableRead(uri: Uri): Boolean = granter.grant(uri)

    private val pickLanes = Semaphore(RESOLVE_LANES)

    suspend fun resolvePickedFiles(uris: List<Uri>): List<NewScore> = withContext(Dispatchers.IO) {
        val parsed = coroutineScope {
            uris.map { uri ->
                async {
                    pickLanes.withPermit {
                        try {
                            uri to resolveDisplayName(uri)?.let(ScoreFileNameParser::parse)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            uri to null
                        }
                    }
                }
            }.awaitAll()
        }
        coroutineScope {
            parsed.map { (uri, parsedName) ->
                async {
                    pickLanes.withPermit {
                        val name = parsedName ?: return@withPermit null
                        val extension = name.extension ?: return@withPermit null
                        try {
                            if (granter.grant(uri)) {
                                NewScore(name.display, extension, uri.toString())
                            } else {
                                null
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }.awaitAll()
        }.filterNotNull()
    }

    override suspend fun release(uris: List<String>) = withContext(Dispatchers.IO) {
        uris.forEach { value -> releaseRead(value) }
    }

    override suspend fun persistedReadGrantUris(): Set<String> = withContext(Dispatchers.IO) {
        persistedReadGrants().mapTo(mutableSetOf()) { it.uri.toString() }
    }

    override suspend fun sweep(keptUris: Set<String>, candidates: Set<String>) = withContext(Dispatchers.IO) {
        candidates.filterNot { it in keptUris }.forEach { releaseRead(it) }
    }

    private fun persistedReadGrants(): List<UriPermission> = try {
        context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private fun releaseRead(value: String) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                value.toUri(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    companion object {
        private val PROBE_TIMEOUT = 1.seconds

        private const val PRIMARY_VOLUME = "primary"

        private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

        private const val DOCUMENT_ID_SEPARATOR = ':'

        const val RESOLVE_LANES = 8
    }
}
