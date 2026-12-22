package app.excoda.ui.reader.pdf

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.excoda.R
import app.excoda.ui.reader.chrome.ChipContent
import app.excoda.ui.reader.chrome.ChipGesture
import app.excoda.ui.reader.chrome.ReaderPageIndicator
import app.excoda.ui.reader.chrome.ReaderToolbarChip
import app.excoda.ui.reader.chrome.ReaderToolbarItem
import app.excoda.ui.reader.chrome.ReaderToolbarSlot
import app.excoda.ui.theme.ReaderChromeTokens

internal data class PdfCropToolbarLabels(
    val previousPage: String,
    val pageIndicator: String,
    val nextPage: String,
    val auto: String,
    val autoAll: String,
    val applyAll: String,
    val resetPage: String,
    val resetAll: String,
    val done: String,
    val cancel: String,
)

internal data class PdfCropToolbarActions(
    val onPreviousPage: () -> Unit,
    val onPageIndicator: () -> Unit,
    val onNextPage: () -> Unit,
    val onAuto: () -> Unit,
    val onAutoAll: () -> Unit,
    val onApplyAll: () -> Unit,
    val onResetPage: () -> Unit,
    val onResetAll: () -> Unit,
    val onDone: () -> Unit,
    val onCancel: () -> Unit,
)

internal data class PdfCropToolbarState(
    val page: Int,
    val pageCount: Int,
    val detecting: Boolean,
    val batch: PdfCropBatch?,
    val hasRect: Boolean,
    val anyCrop: Boolean,
)

internal object PdfCropToolbarSlots {
    const val TOOLBAR_ID = "pdf.crop"

    fun build(
        labels: PdfCropToolbarLabels,
        actions: PdfCropToolbarActions,
        state: PdfCropToolbarState,
        autoAllStopFormat: (done: Int, total: Int) -> String,
    ): List<ReaderToolbarSlot> = navSlots(labels, state, actions) +
        listOf(ReaderToolbarSlot.Divider(PdfCropEditorTokens.TOOL_DIVIDER_SPACING)) +
        operationSlots(labels, state, autoAllStopFormat, actions) +
        listOf(ReaderToolbarSlot.Divider(PdfCropEditorTokens.TOOL_DIVIDER_SPACING)) +
        resetSlots(labels, state, actions) +
        finishSlots(labels, actions)

    private fun navSlots(
        labels: PdfCropToolbarLabels,
        state: PdfCropToolbarState,
        actions: PdfCropToolbarActions,
    ): List<ReaderToolbarSlot> = listOf(
        navGroup(
            navChip(labels.previousPage, R.drawable.ic_keyboard_arrow_left, state.page > 0, actions.onPreviousPage),
        ),
        pageIndicator(labels, state, actions),
        navGroup(
            navChip(
                labels.nextPage,
                R.drawable.ic_keyboard_arrow_right,
                state.page < state.pageCount - 1,
                actions.onNextPage,
            ),
        ),
    )

    private fun navGroup(first: ReaderToolbarItem): ReaderToolbarSlot =
        ReaderToolbarSlot.Group(listOf(first), spacing = ReaderChromeTokens.NAV_PAIR_SPACING)

    private fun navChip(label: String, iconRes: Int, enabled: Boolean, onClick: () -> Unit): ReaderToolbarItem =
        ReaderToolbarItem.Chip(
            contentDescription = label,
            content = ChipContent.Icon(iconRes),
            enabled = enabled,
            gesture = ChipGesture.Clickable(onClick = onClick),
        )

    private fun pageIndicator(
        labels: PdfCropToolbarLabels,
        state: PdfCropToolbarState,
        actions: PdfCropToolbarActions,
    ): ReaderToolbarSlot = ReaderToolbarSlot.Content {
        ReaderToolbarChip(
            ReaderToolbarItem.Chip(
                contentDescription = labels.pageIndicator,
                content = ChipContent.Text(
                    ReaderPageIndicator.label(state.page + 1, 1, state.pageCount),
                ),
                gesture = ChipGesture.Clickable(onClick = actions.onPageIndicator),
            ),
        )
    }

    private fun operationSlots(
        labels: PdfCropToolbarLabels,
        state: PdfCropToolbarState,
        autoAllStopFormat: (done: Int, total: Int) -> String,
        actions: PdfCropToolbarActions,
    ): ReaderToolbarSlot = group(
        listOf(
            iconTextChip(
                labels.auto,
                R.drawable.ic_crop_free,
                enabled = !state.detecting && state.batch == null,
                onClick = actions.onAuto,
            ),
            autoAllChip(labels, state, autoAllStopFormat, actions),
            iconTextChip(
                labels.applyAll,
                R.drawable.ic_content_copy_outlined,
                enabled = state.hasRect && state.batch == null,
                onClick = actions.onApplyAll,
            ),
        ),
    )

    private fun resetSlots(
        labels: PdfCropToolbarLabels,
        state: PdfCropToolbarState,
        actions: PdfCropToolbarActions,
    ): ReaderToolbarSlot = group(
        listOf(
            iconTextChip(
                labels.resetPage,
                R.drawable.ic_restart_alt,
                enabled = state.hasRect && state.batch == null,
                onClick = actions.onResetPage,
            ),
            iconTextChip(
                labels.resetAll,
                R.drawable.ic_layers_clear,
                enabled = state.anyCrop && state.batch == null,
                onClick = actions.onResetAll,
            ),
        ),
    )

    private fun finishSlots(labels: PdfCropToolbarLabels, actions: PdfCropToolbarActions): ReaderToolbarSlot = group(
        listOf(
            iconChip(labels.cancel, R.drawable.ic_close, enabled = true, onClick = actions.onCancel),
            iconChip(labels.done, R.drawable.ic_check_mark, enabled = true, onClick = actions.onDone),
        ),
    )

    private fun group(items: List<ReaderToolbarItem>): ReaderToolbarSlot =
        ReaderToolbarSlot.Group(items, spacing = ReaderChromeTokens.TOOL_GROUP_SPACING)

    private fun autoAllChip(
        labels: PdfCropToolbarLabels,
        state: PdfCropToolbarState,
        autoAllStopFormat: (done: Int, total: Int) -> String,
        actions: PdfCropToolbarActions,
    ): ReaderToolbarItem {
        val batch = state.batch
        val label = if (batch == null) labels.autoAll else autoAllStopFormat(batch.done, batch.total)
        return iconTextChip(label, R.drawable.ic_auto_fix_high, enabled = !state.detecting, onClick = actions.onAutoAll)
    }

    private fun iconTextChip(label: String, iconRes: Int, enabled: Boolean, onClick: () -> Unit): ReaderToolbarItem =
        ReaderToolbarItem.Chip(
            contentDescription = label,
            content = ChipContent.IconText(iconRes, label),
            enabled = enabled,
            gesture = ChipGesture.Clickable(onClick = onClick),
        )

    private fun iconChip(label: String, iconRes: Int, enabled: Boolean, onClick: () -> Unit): ReaderToolbarItem =
        ReaderToolbarItem.Chip(
            contentDescription = label,
            content = ChipContent.Icon(iconRes),
            enabled = enabled,
            gesture = ChipGesture.Clickable(onClick = onClick),
        )
}

@Composable
internal fun pdfCropToolbarSlots(state: PdfCropToolbarState, actions: PdfCropToolbarActions): List<ReaderToolbarSlot> {
    val autoAllStopTemplate = stringResource(R.string.reader_crop_auto_all_stop)
    return PdfCropToolbarSlots.build(
        labels = PdfCropToolbarLabels(
            previousPage = stringResource(R.string.reader_page_previous_cd),
            pageIndicator = stringResource(R.string.reader_page_indicator_cd),
            nextPage = stringResource(R.string.reader_page_next_cd),
            auto = stringResource(R.string.reader_crop_auto),
            autoAll = stringResource(R.string.reader_crop_auto_all),
            applyAll = stringResource(R.string.reader_crop_apply_all),
            resetPage = stringResource(R.string.reader_crop_reset_page),
            resetAll = stringResource(R.string.reader_crop_reset_all),
            done = stringResource(R.string.reader_crop_done),
            cancel = stringResource(R.string.action_cancel),
        ),
        actions = actions,
        state = state,
        autoAllStopFormat = { done, total -> String.format(java.util.Locale.ROOT, autoAllStopTemplate, done, total) },
    )
}
