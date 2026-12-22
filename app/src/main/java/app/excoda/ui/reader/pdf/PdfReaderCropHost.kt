package app.excoda.ui.reader.pdf

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.excoda.R
import app.excoda.data.crop.PdfCropRect
import app.excoda.ui.PendingSnackbarEffect
import app.excoda.ui.reader.chrome.ReaderConfirmDialog

internal class PdfCropConfirms {
    var applyAllVisible by mutableStateOf(false)
    var autoAllVisible by mutableStateOf(false)
    var resetAllVisible by mutableStateOf(false)
}

internal object PdfCropMessageTokens {
    const val MAX_NAMED_PAGES = 8
}

internal fun namedManualPages(pages: List<Int>): Pair<String, Int> {
    val named = pages.take(PdfCropMessageTokens.MAX_NAMED_PAGES).map { it + 1 }
    return named.joinToString(", ") to pages.size - named.size
}

@Composable
internal fun PdfCropMessages(viewModel: PdfReaderViewModel, snackbarHostState: SnackbarHostState) {
    val context = LocalContext.current
    PendingSnackbarEffect(
        queue = viewModel.cropMessages,
        snackbarHostState = snackbarHostState,
        onShown = { viewModel.onCropMessageShown(it.id) },
        text = { cropMessageText(context, it.message) },
    )
}

internal fun cropMessageText(context: Context, message: PdfCropMessage): String = when (message) {
    PdfCropMessage.LowConfidence -> context.getString(R.string.reader_crop_low_confidence)

    PdfCropMessage.SaveFailed -> context.getString(R.string.reader_crop_save_failed)

    PdfCropMessage.AppliedAll -> context.getString(R.string.reader_crop_apply_all_done)

    is PdfCropMessage.BatchDone -> context.resources.getQuantityString(
        R.plurals.reader_crop_batch_done,
        message.pages,
        message.cropped,
        message.pages,
    )

    is PdfCropMessage.NeedsManual -> {
        val (named, more) = namedManualPages(message.pages)
        if (more == 0) {
            context.getString(R.string.reader_crop_batch_needs_manual, named)
        } else {
            context.getString(R.string.reader_crop_batch_needs_manual_more, named, more)
        }
    }
}

internal fun cropToolActive(pages: List<Int>, crops: Map<Int, PdfCropRect>): Boolean =
    pages.any { page -> crops[page] != null && crops[page] != PdfCropRect.FULL }

internal fun cropToolbarState(
    cropEditing: PdfCropEditorState,
    crops: Map<Int, PdfCropRect>,
    shownRect: PdfCropRect?,
): PdfCropToolbarState = PdfCropToolbarState(
    page = cropEditing.page,
    pageCount = cropEditing.pageCount,
    detecting = cropEditing.detecting,
    batch = cropEditing.batch,
    hasRect = shownRect != null,
    anyCrop = cropEditing.drafts.isNotEmpty() || cropEditing.reset.isNotEmpty() || crops.isNotEmpty(),
)

internal fun cropToolbarActions(
    viewModel: PdfReaderViewModel,
    session: PdfSessionState,
    cropEditing: PdfCropEditorState,
    onGoToPage: () -> Unit,
): PdfCropToolbarActions = PdfCropToolbarActions(
    onPreviousPage = viewModel::onCropPreviousPage,
    onPageIndicator = onGoToPage,
    onNextPage = viewModel::onCropNextPage,
    onAuto = viewModel::onCropAutoDetect,
    onAutoAll = {
        if (cropEditing.batch == null) session.cropConfirms.autoAllVisible = true else viewModel.onCropBatchStop()
    },
    onApplyAll = { session.cropConfirms.applyAllVisible = true },
    onResetPage = viewModel::onCropResetPage,
    onResetAll = { session.cropConfirms.resetAllVisible = true },
    onDone = viewModel::onCropEditorDone,
    onCancel = viewModel::onCropEditorCancel,
)

@Composable
internal fun PdfCropConfirmHost(
    confirms: PdfCropConfirms,
    onApplyAll: () -> Unit,
    onAutoAll: () -> Unit,
    onResetAll: () -> Unit,
) {
    if (confirms.applyAllVisible) {
        ReaderConfirmDialog(
            title = stringResource(R.string.reader_crop_apply_all_title),
            body = stringResource(R.string.reader_crop_apply_all_body),
            confirmText = stringResource(R.string.reader_crop_apply_all),
            onConfirm = {
                confirms.applyAllVisible = false
                onApplyAll()
            },
            onDismiss = { confirms.applyAllVisible = false },
        )
    }
    if (confirms.autoAllVisible) {
        ReaderConfirmDialog(
            title = stringResource(R.string.reader_crop_auto_all_title),
            body = stringResource(R.string.reader_crop_auto_all_body),
            confirmText = stringResource(R.string.reader_crop_auto_all),
            onConfirm = {
                confirms.autoAllVisible = false
                onAutoAll()
            },
            onDismiss = { confirms.autoAllVisible = false },
        )
    }
    if (confirms.resetAllVisible) {
        ReaderConfirmDialog(
            title = stringResource(R.string.reader_crop_reset_all_title),
            body = stringResource(R.string.reader_crop_reset_all_body),
            confirmText = stringResource(R.string.reader_crop_reset_all),
            onConfirm = {
                confirms.resetAllVisible = false
                onResetAll()
            },
            onDismiss = { confirms.resetAllVisible = false },
        )
    }
}
