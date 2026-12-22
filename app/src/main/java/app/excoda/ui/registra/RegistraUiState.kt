package app.excoda.ui.registra

import android.net.Uri
import app.excoda.data.registra.CertificateInfo
import app.excoda.data.registra.FileResult
import app.excoda.data.registra.RegistraCheckState
import app.excoda.data.registra.RegistraSearchQuery

enum class RegistraTab { SEARCH, UPLOAD }

data class OverwriteTarget(val existingFileId: Long, val existingFileName: String)

data class RegistraUiState(
    val tab: RegistraTab = RegistraTab.SEARCH,
    val searchText: String = "",
    val searchArtist: String = "",
    val searchTitle: String = "",
    val searchFileType: String? = null,
    val submittedQuery: RegistraSearchQuery? = null,
    val hasSearched: Boolean = false,
    val results: List<FileResult> = emptyList(),
    val resultsGeneration: Int = 0,
    val page: Int = 1,
    val totalPages: Int = 1,
    val total: Int = 0,
    val isSearching: Boolean = false,
    val isRequestingPage: Boolean = false,
    val searchFailure: RegistraCheckState.Failed? = null,
    val uploadFailure: RegistraCheckState.Failed? = null,
    val actionTarget: FileResult? = null,
    val isDownloading: Boolean = false,
    val isPreviewing: Boolean = false,
    val uploadUri: Uri? = null,
    val uploadName: String = "",
    val uploadNamePending: Boolean = false,
    val isUploading: Boolean = false,
    val overwrite: OverwriteTarget? = null,
    val certificate: CertificateInfo? = null,
)
