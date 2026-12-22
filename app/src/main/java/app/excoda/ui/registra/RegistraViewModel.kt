package app.excoda.ui.registra

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.data.registra.CertificateInfo
import app.excoda.data.registra.FileResult
import app.excoda.data.registra.MsczOpenResult
import app.excoda.data.registra.MsczOpener
import app.excoda.data.registra.PreviewUriIssuer
import app.excoda.data.registra.RegistraCertificateStore
import app.excoda.data.registra.RegistraCheckState
import app.excoda.data.registra.RegistraFailureReason
import app.excoda.data.registra.RegistraRepository
import app.excoda.data.registra.RegistraResult
import app.excoda.data.registra.RegistraScratchCleaner.Companion.DIRECTORY
import app.excoda.data.registra.RegistraSearchQuery
import app.excoda.data.registra.RegistraSettingsRegistry
import app.excoda.data.registra.UploadOutcome
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

sealed interface RegistraEvent {
    data class OpenDocument(val uri: String, val extension: String) : RegistraEvent
}

sealed interface RegistraSnackbar {
    data class Downloaded(val name: String) : RegistraSnackbar

    data class Uploaded(val name: String) : RegistraSnackbar

    data class OperationFailed(val reason: RegistraFailureReason, val detail: String?) : RegistraSnackbar

    data class OverwriteUploadFailed(val name: String, val reason: RegistraFailureReason, val detail: String?) :
        RegistraSnackbar

    data class OverwriteUploadCancelled(val name: String) : RegistraSnackbar
}

@HiltViewModel
class RegistraViewModel @Inject constructor(
    private val repository: RegistraRepository,
    private val certificateStore: RegistraCertificateStore,
    private val msczOpener: MsczOpener,
    private val issuer: PreviewUriIssuer,
    @ApplicationContext private val context: Context,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        RegistraUiState(resultsGeneration = savedStateHandle.get<Int>(RESULTS_GENERATION_KEY) ?: 0),
    )
    val uiState: StateFlow<RegistraUiState> = _uiState.asStateFlow()

    private val _events = Channel<RegistraEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val _snackbars = MutableStateFlow(emptyList<RegistraSnackbar>())
    val snackbars: StateFlow<List<RegistraSnackbar>> = _snackbars.asStateFlow()

    private var searchJob: Job? = null
    private var searchToken = 0
    private var overwriteToken = 0
    private var actionToken = 0
    private var uploadAttempt = 0
    private var pickToken = 0
    private var pendingCertificateReport: RegistraSnackbar? = null
    private var certificateRetry: (() -> Unit)? = null

    fun setTab(tab: RegistraTab) {
        _uiState.value = _uiState.value.copy(tab = tab)
    }

    fun onSearchTextChange(value: String) = _uiState.update { it.copy(searchText = value) }

    fun onSearchArtistChange(value: String) = _uiState.update { it.copy(searchArtist = value) }

    fun onSearchTitleChange(value: String) = _uiState.update { it.copy(searchTitle = value) }

    fun onSearchFileTypeChange(value: String?) = _uiState.update { it.copy(searchFileType = value) }

    fun search() {
        val query = RegistraSearchQuery(
            text = _uiState.value.searchText,
            artist = _uiState.value.searchArtist,
            title = _uiState.value.searchTitle,
            fileType = _uiState.value.searchFileType,
        )
        searchOnPage(query, 1, requestingPage = false)
    }

    fun searchPage(page: Int) {
        val query = _uiState.value.submittedQuery ?: return
        searchOnPage(query, page, requestingPage = true)
    }

    private fun searchOnPage(query: RegistraSearchQuery, page: Int, requestingPage: Boolean) {
        searchJob?.cancel()
        val token = ++searchToken
        searchJob = viewModelScope.launch {
            if (token == searchToken) {
                _uiState.update {
                    it.copy(isSearching = true, isRequestingPage = requestingPage, searchFailure = null)
                }
            }
            when (val result = repository.search(query, page)) {
                is RegistraResult.Success -> if (token == searchToken) {
                    _uiState.update {
                        it.copy(
                            results = result.data.results,
                            page = result.data.page,
                            totalPages = result.data.totalPages,
                            total = result.data.total,
                            submittedQuery = query,
                            hasSearched = true,
                            isSearching = false,
                            isRequestingPage = false,
                            searchFailure = null,
                            resultsGeneration = it.resultsGeneration + 1,
                        )
                    }
                    savedStateHandle[RESULTS_GENERATION_KEY] = _uiState.value.resultsGeneration
                }

                is RegistraResult.Error -> if (token == searchToken) {
                    _uiState.update {
                        it.copy(isSearching = false, isRequestingPage = false, searchFailure = result.toFailure())
                    }
                    armCertificateQuestion(result.certificate, null) { searchOnPage(query, page, requestingPage) }
                }
            }
        }
    }

    fun onResultTap(file: FileResult) {
        actionToken++
        _uiState.value = _uiState.value.copy(actionTarget = file)
    }

    fun dismissResultActions() {
        actionToken++
        _uiState.value = _uiState.value.copy(actionTarget = null)
    }

    fun preview() {
        val state = _uiState.value
        val target = state.actionTarget ?: return
        if (state.isPreviewing || state.isDownloading) return
        val token = actionToken
        _uiState.value = state.copy(isPreviewing = true)
        viewModelScope.launch {
            try {
                if (target.fileType.equals(MSCZ_EXTENSION, ignoreCase = true)) {
                    openMsczPreview(target, token)
                } else {
                    openRawPreview(target, token)
                }
            } finally {
                _uiState.value = _uiState.value.copy(isPreviewing = false)
            }
        }
    }

    private suspend fun openRawPreview(target: FileResult, token: Int) {
        val destination = previewFile(target)
        when (val result = repository.preview(target.id, destination)) {
            is RegistraResult.Success -> {
                if (token == actionToken) {
                    val uri = issuePreview(destination)
                    if (uri == null) {
                        report(RegistraSnackbar.OperationFailed(RegistraFailureReason.SERVER, PREVIEW_WRITE_FAILED))
                    } else {
                        _events.send(RegistraEvent.OpenDocument(uri, previewExtension(target.fileType)))
                    }
                }
                clearActionTarget(token)
            }

            is RegistraResult.Error -> {
                if (token == actionToken) {
                    armCertificateQuestion(
                        result.certificate,
                        RegistraSnackbar.OperationFailed(result.reason, result.message.ifBlank { null }),
                    )
                }
                clearActionTarget(token)
            }
        }
    }

    private suspend fun openMsczPreview(target: FileResult, token: Int) {
        val source = withContext(Dispatchers.IO) { msczPreviewFile(target.id) }
        when (val result = repository.download(target.id, Uri.fromFile(source))) {
            is RegistraResult.Success -> openConvertedPreview(source, token)

            is RegistraResult.Error -> {
                reportPreviewFailure(result.reason, result.message.ifBlank { null }, result.certificate, token)
            }
        }
    }

    private suspend fun openConvertedPreview(source: File, token: Int) {
        when (val opened = msczOpener.open(Uri.fromFile(source))) {
            is MsczOpenResult.Opened -> {
                if (token == actionToken) {
                    _events.send(RegistraEvent.OpenDocument(opened.uri, CONVERTED_EXTENSION))
                }
                clearActionTarget(token)
            }

            is MsczOpenResult.NotConfigured -> {
                reportPreviewFailure(RegistraFailureReason.NOT_CONFIGURED, null, null, token)
            }

            is MsczOpenResult.Failed -> {
                reportPreviewFailure(opened.reason, opened.detail, opened.certificate, token)
            }
        }
    }

    private fun reportPreviewFailure(
        reason: RegistraFailureReason,
        detail: String?,
        certificate: CertificateInfo?,
        token: Int,
    ) {
        if (token == actionToken) {
            armCertificateQuestion(certificate, RegistraSnackbar.OperationFailed(reason, detail))
        }
        clearActionTarget(token)
    }

    private fun msczPreviewFile(id: Long): File = File(previewDirectory(), "mscz_preview_$id.$MSCZ_EXTENSION")

    private fun previewDirectory(): File = File(context.cacheDir, DIRECTORY).apply { mkdirs() }

    fun download(destination: Uri) {
        val state = _uiState.value
        val target = state.actionTarget ?: armedDownloadTarget() ?: return
        if (state.isDownloading) return
        val token = actionToken
        _uiState.value = state.copy(isDownloading = true)
        viewModelScope.launch {
            val result = repository.download(target.id, destination)
            _uiState.value = _uiState.value.copy(isDownloading = false)
            clearArmedDownload()
            clearActionTarget(token)
            when (result) {
                is RegistraResult.Success -> report(RegistraSnackbar.Downloaded(target.fileName))

                is RegistraResult.Error -> armCertificateQuestion(
                    result.certificate,
                    RegistraSnackbar.OperationFailed(result.reason, result.message.ifBlank { null }),
                )
            }
        }
    }

    fun onUploadPicked(source: Uri?) {
        if (source == null) return
        overwriteToken++
        pickToken++
        _uiState.update {
            it.copy(
                uploadUri = source,
                uploadName = "",
                uploadNamePending = true,
                uploadFailure = null,
                overwrite = null,
            )
        }
        viewModelScope.launch {
            val name = repository.uploadDisplayName(source).orEmpty().ifBlank { generatedName() }
            if (_uiState.value.uploadUri == source) {
                _uiState.update { it.copy(uploadName = name, uploadNamePending = false) }
            }
        }
    }

    fun upload() {
        val state = _uiState.value
        val source = state.uploadUri ?: return
        val name = state.uploadName
        if (state.uploadNamePending || state.isUploading || state.isDownloading) return
        uploadAttempt++
        val pick = pickToken
        _uiState.value = state.copy(isUploading = true, uploadFailure = null)
        viewModelScope.launch {
            runUpload(source, name, pick)
        }
    }

    private suspend fun runUpload(source: Uri?, name: String, pick: Int, replaceAttempt: Boolean = false) {
        if (source == null) {
            _uiState.value = _uiState.value.copy(isUploading = false)
            return
        }
        when (val result = repository.upload(source, name)) {
            is UploadOutcome.Uploaded -> {
                _uiState.update {
                    if (pick == pickToken) {
                        it.copy(isUploading = false, uploadUri = null, uploadName = "")
                    } else {
                        it.copy(isUploading = false)
                    }
                }
                report(RegistraSnackbar.Uploaded(name))
            }

            is UploadOutcome.Conflict -> _uiState.update {
                if (pick == pickToken) {
                    it.copy(
                        isUploading = false,
                        overwrite = OverwriteTarget(result.existingFileId, result.existingFileName),
                    )
                } else {
                    it.copy(isUploading = false)
                }
            }

            is UploadOutcome.Failed -> {
                _uiState.update {
                    if (pick == pickToken) {
                        it.copy(isUploading = false, uploadFailure = result.toFailure())
                    } else {
                        it.copy(isUploading = false)
                    }
                }
                val failure = if (replaceAttempt) {
                    RegistraSnackbar.OverwriteUploadFailed(name, result.reason, result.detail)
                } else {
                    RegistraSnackbar.OperationFailed(result.reason, result.detail)
                }
                if (pick == pickToken) {
                    armCertificateQuestion(result.certificate, failure) { upload() }
                } else {
                    report(failure)
                }
            }
        }
    }

    fun confirmOverwrite() {
        val state = _uiState.value
        val overwrite = state.overwrite ?: return
        if (state.isUploading || state.isDownloading) return
        val source = state.uploadUri
        val name = state.uploadName
        val token = ++overwriteToken
        val attempt = ++uploadAttempt
        val pick = pickToken
        _uiState.value = state.copy(isUploading = true)
        viewModelScope.launch {
            when (val result = repository.delete(overwrite.existingFileId)) {
                is RegistraResult.Success -> if (token == overwriteToken) {
                    _uiState.value = _uiState.value.copy(overwrite = null)
                    runUpload(source, name, pick, replaceAttempt = true)
                } else if (attempt == uploadAttempt) {
                    _uiState.value = _uiState.value.copy(isUploading = false)
                    report(RegistraSnackbar.OverwriteUploadCancelled(overwrite.existingFileName))
                }

                is RegistraResult.Error -> if (token == overwriteToken) {
                    _uiState.value = _uiState.value.copy(
                        overwrite = null,
                        isUploading = false,
                        uploadFailure = result.toFailure(),
                    )
                    report(RegistraSnackbar.OperationFailed(result.reason, result.message.ifBlank { null }))
                } else if (attempt == uploadAttempt) {
                    _uiState.value = _uiState.value.copy(isUploading = false)
                }
            }
        }
    }

    fun dismissOverwrite() {
        overwriteToken++
        _uiState.value = _uiState.value.copy(overwrite = null, isUploading = false)
    }

    fun armDownload(target: FileResult) {
        savedStateHandle[DOWNLOAD_TARGET_ID] = target.id
        savedStateHandle[DOWNLOAD_TARGET_NAME] = target.fileName
        savedStateHandle[DOWNLOAD_TARGET_PATH] = target.filePath
        savedStateHandle[DOWNLOAD_TARGET_TYPE] = target.fileType
    }

    private fun armedDownloadTarget(): FileResult? {
        val id = savedStateHandle.get<Long>(DOWNLOAD_TARGET_ID) ?: return null
        return FileResult(
            id = id,
            filePath = savedStateHandle.get<String>(DOWNLOAD_TARGET_PATH).orEmpty(),
            fileName = savedStateHandle.get<String>(DOWNLOAD_TARGET_NAME).orEmpty(),
            fileType = savedStateHandle.get<String>(DOWNLOAD_TARGET_TYPE).orEmpty(),
        )
    }

    private fun clearArmedDownload() {
        savedStateHandle[DOWNLOAD_TARGET_ID] = null
        savedStateHandle[DOWNLOAD_TARGET_NAME] = null
        savedStateHandle[DOWNLOAD_TARGET_PATH] = null
        savedStateHandle[DOWNLOAD_TARGET_TYPE] = null
    }

    fun onCertificateAccepted() {
        val info = _uiState.value.certificate ?: return
        val retry = certificateRetry
        _uiState.value = _uiState.value.copy(certificate = null)
        pendingCertificateReport = null
        certificateRetry = null
        viewModelScope.launch {
            val stored = certificateStore.storeFingerprint(
                RegistraSettingsRegistry.normalizedHost(info.host),
                info.fingerprint,
            )
            if (stored) {
                retry?.invoke()
            } else {
                report(RegistraSnackbar.OperationFailed(RegistraFailureReason.LOCAL, null))
            }
        }
    }

    fun onCertificateRejected() {
        _uiState.value = _uiState.value.copy(certificate = null)
        certificateRetry = null
        pendingCertificateReport?.let { report(it) }
        pendingCertificateReport = null
    }

    private fun armCertificateQuestion(
        info: CertificateInfo?,
        failure: RegistraSnackbar?,
        retry: (() -> Unit)? = null,
    ) {
        if (info == null) {
            failure?.let { report(it) }
            return
        }
        _uiState.value = _uiState.value.copy(certificate = info)
        pendingCertificateReport = failure
        certificateRetry = retry
    }

    private fun clearActionTarget(token: Int) {
        if (token == actionToken) {
            _uiState.value = _uiState.value.copy(actionTarget = null)
        }
    }

    private fun report(snackbar: RegistraSnackbar) {
        _snackbars.update { it + snackbar }
    }

    fun onSnackbarShown() {
        _snackbars.update { it.drop(1) }
    }

    private fun previewFile(target: FileResult): File =
        File(context.cacheDir, "$DIRECTORY/preview_${target.id}.${previewExtension(target.fileType)}")

    private suspend fun issuePreview(file: File): String? = withContext(Dispatchers.IO) {
        try {
            issuer.issue(file)
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Exception) {
            null
        }
    }

    private fun previewExtension(fileType: String): String =
        fileType.filter { it.isLetterOrDigit() }.take(PREVIEW_EXTENSION_MAX_LENGTH).ifEmpty { "dat" }

    private fun generatedName(): String = "upload_${System.currentTimeMillis()}"

    private fun RegistraResult.Error.toFailure(): RegistraCheckState.Failed =
        RegistraCheckState.Failed(reason, message.ifBlank { null }, certificate)

    private fun UploadOutcome.Failed.toFailure(): RegistraCheckState.Failed = RegistraCheckState.Failed(reason, detail)

    private companion object {
        const val RESULTS_GENERATION_KEY = "registra.resultsGeneration"
        const val DOWNLOAD_TARGET_ID = "registraDownloadTargetId"
        const val DOWNLOAD_TARGET_NAME = "registraDownloadTargetName"
        const val DOWNLOAD_TARGET_PATH = "registraDownloadTargetPath"
        const val DOWNLOAD_TARGET_TYPE = "registraDownloadTargetType"
        const val PREVIEW_WRITE_FAILED = "The converted file could not be prepared"
        const val MSCZ_EXTENSION = "mscz"
        const val CONVERTED_EXTENSION = "musicxml"
        const val PREVIEW_EXTENSION_MAX_LENGTH = 16
    }
}
