package app.excoda.ui.reader.pdf

import app.excoda.R

sealed interface PdfReaderUiState {
    data object Loading : PdfReaderUiState

    data class Failed(val reason: PdfOpenFailure, val message: Int = R.string.reader_cannot_open_body) :
        PdfReaderUiState

    data class Ready(val pageCount: Int) : PdfReaderUiState
}
