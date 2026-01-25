package app.excoda.features.sync

import android.content.Context
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import app.excoda.core.logging.LxLog
import dagger.hilt.android.qualifiers.ApplicationContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Properties
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SyncSettingsRepository
) {
    private val tag = "SyncManager"

    suspend fun performSync(): Result<Unit> = withContext(Dispatchers.IO) {
        val settings = settingsRepository.settings.first()
        if (settings.serverName.isBlank() || settings.remoteFolder.isBlank() || settings.localFolder.isBlank()) {
            LxLog.e(tag, "Sync configuration is incomplete")
            return@withContext Result.failure(Exception("Sync configuration is incomplete. Ensure server, remote, and local folders are set."))
        }

        try {
            val props = Properties().apply {
                setProperty("jcifs.smb.client.enableSMB2", "true")
                setProperty("jcifs.smb.client.disableSMB1", "true")
            }
            val config = PropertyConfiguration(props)
            val baseContext = BaseContext(config)
            val authenticator = NtlmPasswordAuthenticator(null, settings.name, settings.password)
            val contextSmb = baseContext.withCredentials(authenticator)

            val remoteUrl = buildString {
                append("smb://")
                append(settings.serverName.trimEnd('/'))
                if (!settings.remoteFolder.startsWith("/")) append("/")
                append(settings.remoteFolder.trim('/'))
                append("/")
            }

            val remoteDir = try {
                SmbFile(remoteUrl, contextSmb)
            } catch (e: Exception) {
                LxLog.e(tag, "Invalid SMB path or authentication failed: $remoteUrl", e)
                return@withContext Result.failure(Exception("Cannot access remote folder. Check server, credentials, and path.", e))
            }

            val localTreeUri = settings.localFolder.toUri()
            val localDir = DocumentFile.fromTreeUri(context, localTreeUri)
                ?: return@withContext Result.failure(
                    Exception("Cannot access local folder. Ensure the URI is valid and the app has permission.")
                )

            if (!localDir.exists()) {
                return@withContext Result.failure(Exception("Local folder does not exist or access denied"))
            }

            syncRecursive(remoteDir, localDir)
            LxLog.i(tag, "Sync completed successfully")
            Result.success(Unit)
        } catch (e: jcifs.smb.SmbAuthException) {
            LxLog.e(tag, "Authentication failed for SMB server", e)
            Result.failure(Exception("Authentication failed. Check username/password/domain.", e))
        } catch (e: java.net.MalformedURLException) {
            LxLog.e(tag, "Malformed SMB URL", e)
            Result.failure(Exception("Invalid remote folder path. Check the server name and remote folder.", e))
        } catch (e: Exception) {
            LxLog.e(tag, "Sync failed", e)
            val message = when {
                e.message?.contains("The network name cannot be found") == true ->
                    "Failed to list remote files: The folder path might be incorrect."
                else -> e.message ?: "Sync failed due to an unexpected error."
            }
            Result.failure(Exception(message, e))
        }
    }


    private suspend fun syncRecursive(
        remoteDir: SmbFile,
        localDir: DocumentFile
    ) {
        val remoteFiles = try {
            remoteDir.listFiles()
        } catch (e: Exception) {
            LxLog.e(tag, "Failed to list remote files in ${remoteDir.path}", e)
            throw e
        } ?: return

        val localChildren = localDir.listFiles()
            .associateBy { it.name }

        for (remoteFile in remoteFiles) {
            val remoteName = remoteFile.name.trimEnd('/')

            if (remoteName == ".mscbackup") {
                LxLog.d(tag, "Skipping excluded folder: $remoteName")
                continue
            }

            if (remoteFile.isDirectory) {
                val localSubDir = localChildren[remoteName]
                    ?: localDir.createDirectory(remoteName)

                if (localSubDir != null) {
                    syncRecursive(remoteFile, localSubDir)
                } else {
                    LxLog.e(tag, "Failed to create local directory: $remoteName")
                }
            } else {
                val localFile = localChildren[remoteName]

                val remoteMtime = remoteFile.lastModified()
                val localMtime = localFile?.lastModified() ?: 0L

                if (remoteMtime > localMtime) {
                    LxLog.i(
                        tag,
                        "Copying $remoteName (remote=$remoteMtime local=$localMtime)"
                    )
                    copyFileToDocument(
                        remoteFile,
                        localDir,
                        localFile,
                        remoteName
                    )
                } else {
                    LxLog.d(tag, "Skipping $remoteName (up to date)")
                }
            }
        }
    }

    private suspend fun copyFileToDocument(
        remoteFile: SmbFile,
        parentDir: DocumentFile,
        existingFile: DocumentFile?,
        fileName: String
    ) = withContext(Dispatchers.IO) {
        try {
            val targetFile = existingFile ?: parentDir.createFile("application/octet-stream", fileName)
            if (targetFile == null) {
                LxLog.e(tag, "Failed to create/access local file: $fileName")
                return@withContext
            }

            context.contentResolver.openOutputStream(targetFile.uri, "w")?.use { output ->
                remoteFile.inputStream.use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: run {
                LxLog.e(tag, "Failed to open output stream for $fileName")
            }

        } catch (e: java.io.IOException) {
            LxLog.e(tag, "I/O error copying file $fileName", e)
            throw Exception("Failed to copy file $fileName. Check storage permission and available space.", e)
        } catch (e: Exception) {
            LxLog.e(tag, "Unexpected error copying file $fileName", e)
            throw Exception("Unexpected error copying file $fileName.", e)
        }
    }
}