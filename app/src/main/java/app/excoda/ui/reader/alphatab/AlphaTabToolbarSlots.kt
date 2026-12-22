package app.excoda.ui.reader.alphatab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import app.excoda.ui.reader.chrome.rememberChipTextWidth
import app.excoda.ui.reader.chrome.rememberPageIndicatorChipWidth
import app.excoda.ui.reader.voiceToolbarItem
import app.excoda.ui.theme.ReaderChromeTokens

private object AlphaTabSpeedTokens {
    const val PERCENT = 100
    const val DEFAULT_SPEED = 1.0
    const val CHECK_MARK = "✓"
    val CHOICES = listOf(0.25, 0.5, 0.75, 1.0)
    val WIDEST_LABEL = "${(CHOICES.max() * PERCENT).toInt()}%"
}

data class AlphaTabToolbarLabels(
    val firstPage: String,
    val previousPage: String,
    val pageIndicator: String,
    val nextPage: String,
    val lastPage: String,
    val play: String,
    val pause: String,
    val playbackSpeed: String,
    val loop: String,
    val countIn: String,
    val metronome: String,
    val styleSettings: String,
    val annotate: String,
    val toggleAnnotations: String,
    val gestures: String,
    val voice: String,
    val voiceOn: String,
    val voiceOff: String,
    val voiceUnavailable: String,
    val stripAnnotations: String,
    val hideToolbar: String,
)

data class AlphaTabToolbarActions(
    val onFirstPage: () -> Unit,
    val onPreviousPage: () -> Unit,
    val onNextPage: () -> Unit,
    val onLastPage: () -> Unit,
    val onPlayPause: () -> Unit,
    val onToggleLoop: () -> Unit,
    val onToggleCountIn: () -> Unit,
    val onToggleMetronome: () -> Unit,
    val onStyleSettings: () -> Unit,
    val onAnnotate: () -> Unit,
    val onToggleAnnotations: () -> Unit,
    val onStripAnnotations: () -> Unit,
    val onHideToolbar: () -> Unit,
)

data class AlphaTabToolbarViewport(
    val committedPage: Int,
    val columns: Int,
    val pageCount: Int,
    val isPlaying: Boolean,
    val isPlayerReady: Boolean,
    val isLoopActive: Boolean,
    val isCountInActive: Boolean,
    val isMetronomeActive: Boolean,
    val playbackSpeed: Double,
)

object AlphaTabToolbarSlots {
    fun build(
        labels: AlphaTabToolbarLabels,
        activeChipColors: ChipActiveColors,
        annotationsVisible: Boolean,
        actions: AlphaTabToolbarActions,
        viewport: AlphaTabToolbarViewport,
        onGoToPage: () -> Unit,
        speedMenu: @Composable () -> Unit,
        gesturesEnabled: Boolean,
        gesturesConfigured: Boolean,
        faceTracked: Boolean,
        onToggleGestures: () -> Unit,
        voice: VoiceToolbarWiring,
    ): List<ReaderToolbarSlot> = listOf(
        navPair(
            action(labels.firstPage, R.drawable.ic_first_page, true, actions.onFirstPage),
            action(
                labels.previousPage,
                R.drawable.ic_keyboard_arrow_left,
                AlphaTabLayout.previousPageOf(viewport.committedPage, viewport.columns) != null,
                actions.onPreviousPage,
            ),
        ),
        pageIndicator(labels, viewport, onGoToPage),
        navPair(
            action(
                labels.nextPage,
                R.drawable.ic_keyboard_arrow_right,
                AlphaTabLayout.nextPageOf(viewport.committedPage, viewport.columns, viewport.pageCount) != null,
                actions.onNextPage,
            ),
            action(labels.lastPage, R.drawable.ic_last_page, true, actions.onLastPage),
        ),
        ReaderToolbarSlot.Divider(),
        ReaderToolbarSlot.Item(playControl(labels, viewport, actions)),
        ReaderToolbarSlot.Content(speedMenu),
        ReaderToolbarSlot.Item(loopControl(labels, viewport, activeChipColors, actions)),
        ReaderToolbarSlot.Item(countInControl(labels, viewport, activeChipColors, actions)),
        ReaderToolbarSlot.Item(metronomeControl(labels, viewport, activeChipColors, actions)),
        ReaderToolbarSlot.Divider(endSpacing = ReaderChromeTokens.TOOL_DIVIDER_SPACING),
        item(labels.styleSettings, R.drawable.ic_format_indent_increase, true, actions.onStyleSettings),
        ReaderToolbarSlot.Divider(ReaderChromeTokens.TOOL_DIVIDER_SPACING),
        toolGroup(
            gestureAction(labels, gesturesEnabled, gesturesConfigured, faceTracked, onToggleGestures),
            voiceToolbarItem(labels.voice, labels.voiceOn, labels.voiceOff, labels.voiceUnavailable, voice),
        ),
        ReaderToolbarSlot.Divider(ReaderChromeTokens.TOOL_DIVIDER_SPACING),
        toolGroup(
            action(labels.annotate, R.drawable.ic_edit, true, actions.onAnnotate),
            ReaderToolbarItem.Action(
                contentDescription = labels.toggleAnnotations,
                iconRes = if (annotationsVisible) R.drawable.ic_visibility else R.drawable.ic_visibility_off,
                enabled = true,
                active = !annotationsVisible,
                activeColors = activeChipColors,
                onClick = actions.onToggleAnnotations,
            ),
            action(labels.stripAnnotations, R.drawable.ic_delete, true, actions.onStripAnnotations),
        ),
        item(labels.hideToolbar, R.drawable.ic_keyboard_arrow_down, true, actions.onHideToolbar),
    )

    fun indicatorLabel(committedPage: Int, columns: Int, pageCount: Int): String = ReaderPageIndicator.label(
        AlphaTabLayout.firstVisiblePageOf(committedPage, columns),
        AlphaTabLayout.atLeastOne(columns),
        pageCount,
    )

    private fun playControl(
        labels: AlphaTabToolbarLabels,
        viewport: AlphaTabToolbarViewport,
        actions: AlphaTabToolbarActions,
    ): ReaderToolbarItem = ReaderToolbarItem.Chip(
        contentDescription = if (viewport.isPlaying) labels.pause else labels.play,
        content = ChipContent.Icon(
            if (viewport.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
        ),
        enabled = viewport.isPlayerReady,
        gesture = ChipGesture.Clickable(actions.onPlayPause),
    )

    private fun loopControl(
        labels: AlphaTabToolbarLabels,
        viewport: AlphaTabToolbarViewport,
        activeChipColors: ChipActiveColors,
        actions: AlphaTabToolbarActions,
    ): ReaderToolbarItem = ReaderToolbarItem.Chip(
        contentDescription = labels.loop,
        content = ChipContent.Icon(R.drawable.ic_loop),
        enabled = viewport.isPlayerReady,
        active = viewport.isLoopActive,
        activeColors = activeChipColors,
        gesture = ChipGesture.Clickable(actions.onToggleLoop),
    )

    private fun countInControl(
        labels: AlphaTabToolbarLabels,
        viewport: AlphaTabToolbarViewport,
        activeChipColors: ChipActiveColors,
        actions: AlphaTabToolbarActions,
    ): ReaderToolbarItem = ReaderToolbarItem.Chip(
        contentDescription = labels.countIn,
        content = ChipContent.Icon(R.drawable.ic_count_in),
        enabled = viewport.isPlayerReady,
        active = viewport.isCountInActive,
        activeColors = activeChipColors,
        gesture = ChipGesture.Clickable(actions.onToggleCountIn),
    )

    private fun metronomeControl(
        labels: AlphaTabToolbarLabels,
        viewport: AlphaTabToolbarViewport,
        activeChipColors: ChipActiveColors,
        actions: AlphaTabToolbarActions,
    ): ReaderToolbarItem = ReaderToolbarItem.Chip(
        contentDescription = labels.metronome,
        content = ChipContent.Icon(R.drawable.ic_metronome),
        enabled = viewport.isPlayerReady,
        active = viewport.isMetronomeActive,
        activeColors = activeChipColors,
        gesture = ChipGesture.Clickable(actions.onToggleMetronome),
    )

    private fun gestureAction(
        labels: AlphaTabToolbarLabels,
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

    private fun action(
        contentDescription: String,
        iconRes: Int,
        enabled: Boolean,
        onClick: () -> Unit,
    ): ReaderToolbarItem = ReaderToolbarItem.Action(
        contentDescription = contentDescription,
        iconRes = iconRes,
        enabled = enabled,
        onClick = onClick,
    )

    private fun item(
        contentDescription: String,
        iconRes: Int,
        enabled: Boolean,
        onClick: () -> Unit,
    ): ReaderToolbarSlot = ReaderToolbarSlot.Item(action(contentDescription, iconRes, enabled, onClick))

    private fun navPair(first: ReaderToolbarItem, second: ReaderToolbarItem) = ReaderToolbarSlot.Group(
        listOf(first, second),
        spacing = ReaderChromeTokens.NAV_PAIR_SPACING,
    )

    private fun toolGroup(vararg items: ReaderToolbarItem) = ReaderToolbarSlot.Group(
        items.toList(),
        spacing = ReaderChromeTokens.TOOL_GROUP_SPACING,
    )

    private fun pageIndicator(
        labels: AlphaTabToolbarLabels,
        viewport: AlphaTabToolbarViewport,
        onGoToPage: () -> Unit,
    ): ReaderToolbarSlot = ReaderToolbarSlot.Content {
        ReaderToolbarChip(
            ReaderToolbarItem.Chip(
                contentDescription = labels.pageIndicator,
                content = ChipContent.Text(
                    indicatorLabel(viewport.committedPage, viewport.columns, viewport.pageCount),
                ),
                gesture = ChipGesture.Clickable(onClick = onGoToPage),
            ),
            modifier = Modifier.widthIn(
                min = rememberPageIndicatorChipWidth(viewport.columns, viewport.pageCount),
            ),
        )
    }
}

@Composable
fun AlphaTabSpeedChip(
    speed: Double,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelected: (Double) -> Unit,
) {
    Box {
        ReaderToolbarChip(
            ReaderToolbarItem.Chip(
                contentDescription = stringResource(R.string.alphatab_speed_cd),
                content = ChipContent.Text("${(speed * AlphaTabSpeedTokens.PERCENT).toInt()}%"),
                active = speed != AlphaTabSpeedTokens.DEFAULT_SPEED,
                gesture = ChipGesture.Clickable({ onExpandedChange(true) }),
            ),
            modifier = Modifier.widthIn(min = rememberChipTextWidth(AlphaTabSpeedTokens.WIDEST_LABEL)),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            AlphaTabSpeedTokens.CHOICES.forEach { option ->
                DropdownMenuItem(
                    text = { Text("${(option * AlphaTabSpeedTokens.PERCENT).toInt()}%") },
                    onClick = { onSelected(option) },
                    trailingIcon = if (option == speed) {
                        { Text(AlphaTabSpeedTokens.CHECK_MARK) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}
