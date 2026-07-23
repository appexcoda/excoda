package app.excoda

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.core.launcher.api.FileModule
import app.excoda.core.launcher.api.FileModuleRegistry
import app.excoda.core.logging.LxLog
import app.excoda.features.sync.SyncSettingsRepository
import app.excoda.core.settings.GlobalSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class LauncherViewModel @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val syncSettingsRepository: SyncSettingsRepository,
    private val globalSettingsRepository: GlobalSettingsRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(LauncherState())
    val state: StateFlow<LauncherState> = mutableState

    private val _snackbarMessage = MutableSharedFlow<String>()
    val snackbarMessage: SharedFlow<String> = _snackbarMessage

    fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        processUri(uri)
    }

    fun onFileOpened(uri: Uri) {
        processUri(uri)
    }

    fun handleBackPress(): Boolean {
        val currentState = mutableState.value.navigationState
        return when (currentState) {
            is NavigationState.ModuleActive -> {
                LxLog.d("Navigation", "Going back to launcher, destroying module")
                mutableState.update {
                    it.copy(
                        navigationState = NavigationState.LauncherEmpty,
                        showModuleSettingsDialog = false,
                        showGlobalSettingsDialog = false
                    )
                }
                true
            }

            is NavigationState.LauncherEmpty -> {
                false
            }
        }
    }

    fun showModuleSettingsDialog() {
        mutableState.update { it.copy(showModuleSettingsDialog = true) }
    }

    fun hideModuleSettingsDialog() {
        mutableState.update { it.copy(showModuleSettingsDialog = false) }
    }

    fun showGlobalSettingsDialog() {
        viewModelScope.launch {
            val forward = globalSettingsRepository.forwardGestureName.first()
            val backward = globalSettingsRepository.backwardGestureName.first()
            val showCamera = globalSettingsRepository.showCameraPreview.first()
            val autoEnable = globalSettingsRepository.autoEnableGestures.first()
            val delegateMode = globalSettingsRepository.delegateMode.first()
            val host = globalSettingsRepository.registraHost.first()
            val apiKey = globalSettingsRepository.registraApiKey.first()
            mutableState.update {
                it.copy(
                    initialForwardGesture = forward,
                    initialBackwardGesture = backward,
                    initialShowCameraPreview = showCamera,
                    initialAutoEnableGestures = autoEnable,
                    initialDelegateMode = delegateMode,
                    initialRegistraHost = host,
                    initialRegistraApiKey = apiKey,
                    showGlobalSettingsDialog = true
                )
            }
        }
    }

    fun hideGlobalSettingsDialog() {
        mutableState.update {
            it.copy(
                showGlobalSettingsDialog = false,
                initialForwardGesture = null,
                initialBackwardGesture = null,
                initialShowCameraPreview = null,
                initialAutoEnableGestures = null,
                initialDelegateMode = null,
                initialRegistraHost = null,
                initialRegistraApiKey = null
            )
        }
    }

    fun clearError() {
        mutableState.update { it.copy(errorMessage = null) }
    }

    fun dismissPermissionDialog() {
        mutableState.update { it.copy(pendingPermissionUri = null) }
    }


    private fun processUri(uri: Uri) {
        viewModelScope.launch {
            mutableState.update {
                it.copy(
                    showModuleSettingsDialog = false,
                    showGlobalSettingsDialog = false
                )
            }
            if (uri.toString().isBlank()) {
                LxLog.w("Launcher", "Cannot process empty or blank URI")
                mutableState.update {
                    it.copy(errorMessage = "Invalid file: No URI provided")
                }
                return@launch
            }

            var currentUri = uri
            var extension = resolveExtension(currentUri)

            if (extension == null && isPermissionMissing(currentUri)) {
                LxLog.i("Launcher", "Permission missing for $currentUri, attempting recovery via sync folder...")
                val recoveredUri = tryRecoverUri(currentUri)
                if (recoveredUri != null) {
                    LxLog.i("Launcher", "Successfully recovered URI: $recoveredUri")
                    currentUri = recoveredUri
                    extension = resolveExtension(currentUri)
                }
            }

            if (extension == null) {
                LxLog.w("Launcher", "Unable to resolve extension for $currentUri")
                if (isPermissionMissing(currentUri)) {
                    mutableState.update { it.copy(pendingPermissionUri = currentUri) }
                } else {
                    _snackbarMessage.emit("File not found or appears to be missing.")
                }
                return@launch
            }

            val module: FileModule? = FileModuleRegistry.findByExtension(extension)
            if (module == null) {
                LxLog.w("Launcher", "No module registered for extension .$extension ($currentUri)")
                mutableState.update {
                    it.copy(errorMessage = "Unsupported file format: .$extension")
                }
                return@launch
            }

            LxLog.i("Launcher", "Resolved ${module.descriptor.displayName} for $currentUri")

            mutableState.update {
                it.copy(
                    navigationState = NavigationState.ModuleActive(
                        module = module,
                        uri = currentUri.toString()
                    ),
                    showModuleSettingsDialog = false,
                    showGlobalSettingsDialog = false
                )
            }
        }
    }

    private suspend fun tryRecoverUri(documentUri: Uri): Uri? {
        val syncSettings = syncSettingsRepository.settings.first()
        val localFolder = syncSettings.localFolder
        if (localFolder.isBlank()) return null

        val treeUri = localFolder.toUri()
        
        if (documentUri.authority == treeUri.authority) {
            try {
                val documentId = DocumentsContract.getDocumentId(documentUri)
                return DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
            } catch (e: Exception) {
                LxLog.w("Launcher", "Failed to reconstruct URI for $documentUri", e)
            }
        }
        return null
    }

    private fun isPermissionMissing(uri: Uri): Boolean {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                it.moveToFirst() 
                false
            } ?: true
        } catch (_: SecurityException) {
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun resolveExtension(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            DocumentFile.fromSingleUri(appContext, uri)
                ?.name
                ?.substringAfterLast('.', missingDelimiterValue = "")
                ?.takeIf { it.isNotBlank() }
                ?.lowercase(Locale.ROOT)
                ?: queryDisplayName(uri)
                    ?.substringAfterLast('.', missingDelimiterValue = "")
                    ?.takeIf { it.isNotBlank() }
                    ?.lowercase(Locale.ROOT)
                ?: appContext.contentResolver.getType(uri)
                    ?.let { mime ->
                        MimeTypeMap.getSingleton()
                            .getExtensionFromMimeType(mime)
                            ?.lowercase(Locale.ROOT)
                    }
        } catch (_: SecurityException) {
            null
        }
    }


    private fun queryDisplayName(uri: Uri): String? {
        if (uri.toString().isBlank()) {
            LxLog.w("Launcher", "Cannot query display name for blank URI")
            return null
        }

        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        val cursor: android.database.Cursor? = try {
            appContext.contentResolver.query(uri, projection, null, null, null)
        } catch (_: SecurityException) {
            LxLog.i("Launcher", "Permission denial when querying $uri, file is likely missing.")
            null
        } catch (e: Exception) {
            LxLog.w("Launcher", "Exception during contentResolver.query for $uri.", e)
            null
        }

        if (cursor == null) {
            LxLog.w("Launcher", "ContentResolver returned a null cursor for $uri.")
            return null
        }

        var result: String? = null
        try {
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1) {
                    result = cursor.getString(nameIndex)
                } else {
                    LxLog.w("Launcher", "Display name column not found for $uri.")
                }
            }
        } catch (e: Exception) {
            LxLog.e("Launcher", "Exception while reading from cursor for $uri.", e)
        } finally {
            cursor.close()
        }
        return result
    }
}
