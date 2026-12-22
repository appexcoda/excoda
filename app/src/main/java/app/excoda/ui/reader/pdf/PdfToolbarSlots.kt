package app.excoda.ui.reader.pdf

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import app.excoda.R
import app.excoda.ui.gestures.faceGestureButtonAppearance
import app.excoda.ui.reader.VoiceToolbarWiring
import app.excoda.ui.reader.chrome.ChipActiveColors
import app.excoda.ui.reader.chrome.ChipContent
import app.excoda.ui.reader.chrome.ChipGesture
import app.excoda.ui.reader.chrome.ReaderPageIndicator
import app.excoda.ui.reader.chrome.ReaderToolbarChip
import app.excoda.ui.reader.chrome.ReaderToolbarItem
import app.excoda.ui.reader.chrome.ReaderToolbarSlot
import app.excoda.ui.reader.chrome.rememberPageIndicatorChipWidth
import app.excoda.ui.reader.voiceToolbarItem
import app.excoda.ui.theme.CropActive
import app.excoda.ui.theme.ReaderChromeTokens

data class PdfToolbarLabels(
    val firstPage: String,
    val previousPage: String,
    val pageIndicator: String,
    val nextPage: String,
    val lastPage: String,
    val settings: String,
    val annotate: String,
    val toggleAnnotations: String,
    val gestures: String,
    val voice: String,
    val voiceOn: String,
    val voiceOff: String,
    val voiceUnavailable: String,
    val stripAnnotations: String,
    val hideToolbar: String,
    val crop: String,
)

data class PdfToolbarActions(
    val onFirstPage: () -> Unit,
    val onPreviousPage: () -> Unit,
    val onNextPage: () -> Unit,
    val onLastPage: () -> Unit,
    val onSettings: () -> Unit,
    val onAnnotate: () -> Unit,
    val onToggleAnnotations: () -> Unit,
    val onStripAnnotations: () -> Unit,
    val onCrop: () -> Unit,
)

object PdfToolbarSlots {
    fun build(
        labels: PdfToolbarLabels,
        activeChipColors: ChipActiveColors,
        actions: PdfToolbarActions,
        currentPage: Int,
        pagesPerRow: Int,
        pageCount: Int,
        onGoToPage: () -> Unit,
        onHideToolbar: () -> Unit,
        gesturesEnabled: Boolean,
        gesturesConfigured: Boolean,
        faceTracked: Boolean,
        onToggleGestures: () -> Unit,
        voice: VoiceToolbarWiring,
        annotationsVisible: Boolean,
        cropActive: Boolean,
    ): List<ReaderToolbarSlot> = listOf(
        navPair(
            action(labels.firstPage, R.drawable.ic_first_page, actions.onFirstPage),
            action(labels.previousPage, R.drawable.ic_keyboard_arrow_left, actions.onPreviousPage),
        ),
        pageIndicator(labels, currentPage, pagesPerRow, pageCount, onGoToPage),
        navPair(
            action(labels.nextPage, R.drawable.ic_keyboard_arrow_right, actions.onNextPage),
            action(labels.lastPage, R.drawable.ic_last_page, actions.onLastPage),
        ),
        ReaderToolbarSlot.Divider(endSpacing = ReaderChromeTokens.TOOL_DIVIDER_SPACING),
        item(labels.settings, R.drawable.ic_format_indent_increase, actions.onSettings),
        ReaderToolbarSlot.Divider(ReaderChromeTokens.TOOL_DIVIDER_SPACING),
        toolGroup(
            gestureAction(labels, gesturesEnabled, gesturesConfigured, faceTracked, onToggleGestures),
            voiceToolbarItem(labels.voice, labels.voiceOn, labels.voiceOff, labels.voiceUnavailable, voice),
        ),
        ReaderToolbarSlot.Divider(ReaderChromeTokens.TOOL_DIVIDER_SPACING),
        toolGroup(
            action(labels.annotate, R.drawable.ic_edit, actions.onAnnotate),
            ReaderToolbarItem.Action(
                contentDescription = labels.toggleAnnotations,
                iconRes = if (annotationsVisible) R.drawable.ic_visibility else R.drawable.ic_visibility_off,
                enabled = true,
                active = !annotationsVisible,
                activeColors = activeChipColors,
                onClick = actions.onToggleAnnotations,
            ),
            action(labels.stripAnnotations, R.drawable.ic_delete_sweep, actions.onStripAnnotations),
        ),
        ReaderToolbarSlot.Divider(ReaderChromeTokens.TOOL_DIVIDER_SPACING),
        ReaderToolbarSlot.Item(cropAction(labels, actions, cropActive)),
        item(labels.hideToolbar, R.drawable.ic_keyboard_arrow_down, onHideToolbar),
    )

    private fun cropAction(labels: PdfToolbarLabels, actions: PdfToolbarActions, active: Boolean): ReaderToolbarItem =
        ReaderToolbarItem.Action(
            contentDescription = labels.crop,
            iconRes = R.drawable.ic_crop,
            enabled = true,
            active = active,
            activeTint = CropActive,
            onClick = actions.onCrop,
        )

    private fun gestureAction(
        labels: PdfToolbarLabels,
        gesturesEnabled: Boolean,
        gesturesConfigured: Boolean,
        faceTracked: Boolean,
        onToggleGestures: () -> Unit,
    ): ReaderToolbarItem {
        val appearance = faceGestureButtonAppearance(gesturesEnabled, faceTracked)
        return ReaderToolbarItem.Action(
            contentDescription = labels.gestures,
            iconRes = appearance.iconRes,
            enabled = gesturesConfigured,
            tint = appearance.tint,
            onClick = onToggleGestures,
        )
    }

    private fun action(contentDescription: String, iconRes: Int, onClick: () -> Unit): ReaderToolbarItem =
        ReaderToolbarItem.Action(
            contentDescription = contentDescription,
            iconRes = iconRes,
            enabled = true,
            onClick = onClick,
        )

    private fun item(contentDescription: String, iconRes: Int, onClick: () -> Unit): ReaderToolbarSlot =
        ReaderToolbarSlot.Item(action(contentDescription, iconRes, onClick))

    private fun navPair(first: ReaderToolbarItem, second: ReaderToolbarItem) = ReaderToolbarSlot.Group(
        listOf(first, second),
        spacing = ReaderChromeTokens.NAV_PAIR_SPACING,
    )

    private fun toolGroup(vararg items: ReaderToolbarItem) = ReaderToolbarSlot.Group(
        items.toList(),
        spacing = ReaderChromeTokens.TOOL_GROUP_SPACING,
    )

    private fun pageIndicator(
        labels: PdfToolbarLabels,
        currentPage: Int,
        pagesPerRow: Int,
        pageCount: Int,
        onGoToPage: () -> Unit,
    ): ReaderToolbarSlot.Content = ReaderToolbarSlot.Content {
        ReaderToolbarChip(
            ReaderToolbarItem.Chip(
                contentDescription = labels.pageIndicator,
                content = ChipContent.Text(
                    ReaderPageIndicator.label(
                        firstVisiblePage = currentPage + 1,
                        pagesPerRow = pagesPerRow,
                        pageCount = pageCount,
                    ),
                ),
                gesture = ChipGesture.Clickable(onClick = onGoToPage),
            ),
            modifier = Modifier.widthIn(
                min = rememberPageIndicatorChipWidth(pagesPerRow, pageCount),
            ),
        )
    }
}
