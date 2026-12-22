package app.excoda.ui.reader.pdf

import java.io.FileNotFoundException

sealed interface PdfOpenResult {
    data class Opened(val document: PdfRendererCore) : PdfOpenResult
    data class Failed(val reason: PdfOpenFailure) : PdfOpenResult
}

enum class PdfOpenFailure { NOT_FOUND, PERMISSION_DENIED, UNSUPPORTED }

internal fun descriptorFailureOf(error: Exception): PdfOpenFailure = when (error) {
    is FileNotFoundException -> PdfOpenFailure.NOT_FOUND
    is SecurityException -> PdfOpenFailure.PERMISSION_DENIED
    else -> PdfOpenFailure.UNSUPPORTED
}
