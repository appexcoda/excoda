@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package app.excoda.ui.reader.alphatab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.files.DocumentType

private object AlphaTabSheetLayout {
    const val PADDING_DP = 24
    const val SPACING_DP = 16
    const val TOGGLE_SPACING_DP = 8
    const val PERCENT = 100
    const val FALLBACK_TRACK_NUMBER_BASE = 1
    const val SHEET_WIDTH_FRACTION = 0.75f
    const val DRAG_HANDLE_DP = 48
}

@Composable
fun AlphaTabStyleSheet(
    style: AlphaTabStyleSettings,
    trackNames: List<String?>,
    documentType: DocumentType,
    onStyleChange: (AlphaTabStyleSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val windowWidthDp = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val currentSheetWidthDp = minOf(windowWidthDp, BottomSheetDefaults.SheetMaxWidth)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = currentSheetWidthDp * AlphaTabSheetLayout.SHEET_WIDTH_FRACTION,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
    ) {
        val density = LocalDensity.current
        val safeDrawing = WindowInsets.safeDrawing
        val statusBarTop = with(density) { safeDrawing.getTop(density).toDp() }
        val navigationBarBottom = with(density) { safeDrawing.getBottom(density).toDp() }
        val windowHeightDp = with(density) {
            LocalWindowInfo.current.containerSize.height.toDp()
        }
        val sheetContentMaxHeight = (
            windowHeightDp -
                statusBarTop -
                navigationBarBottom -
                AlphaTabSheetLayout.DRAG_HANDLE_DP.dp
            ).coerceAtLeast(0.dp)
        Column(
            modifier = Modifier
                .heightIn(max = sheetContentMaxHeight)
                .padding(all = AlphaTabSheetLayout.PADDING_DP.dp)
                .verticalScroll(rememberScrollState())
                .testTag(AlphaTabSheetTestTags.SHEET_CONTENT),
            verticalArrangement = Arrangement.spacedBy(AlphaTabSheetLayout.SPACING_DP.dp),
        ) {
            AlphaTabTrackChoice(style, trackNames, documentType, onStyleChange)
            AlphaTabPercentageChoice(
                label = stringResource(R.string.alphatab_style_scale),
                testTag = AlphaTabSheetTestTags.SEGMENTED_SCALE,
                choices = AlphaTabStyleSettings.SCALE_CHOICES,
                selected = style.scale,
                onSelected = { onStyleChange(style.copy(scale = it)) },
            )
            AlphaTabPercentageChoice(
                label = stringResource(R.string.alphatab_style_stretch),
                testTag = AlphaTabSheetTestTags.SEGMENTED_STRETCH,
                choices = AlphaTabStyleSettings.STRETCH_CHOICES,
                selected = style.stretch,
                onSelected = { onStyleChange(style.copy(stretch = it)) },
            )
            AlphaTabStaveProfileChoice(style, documentType, onStyleChange)
            AlphaTabTabRhythmChoice(style, onStyleChange)
            AlphaTabBarsPerRowChoice(style, onStyleChange)
            AlphaTabSectionHeader(stringResource(R.string.alphatab_style_section_style))
            AlphaTabStyleToggles(style, onStyleChange)
        }
    }
}

@Composable
private fun AlphaTabTrackChoice(
    style: AlphaTabStyleSettings,
    trackNames: List<String?>,
    documentType: DocumentType,
    onStyleChange: (AlphaTabStyleSettings) -> Unit,
) {
    if (trackNames.isEmpty()) return
    val offersAll = AlphaTabTrackSelection.offersAllTracks(documentType)
    val labels = buildList {
        if (offersAll) add(stringResource(R.string.alphatab_track_all))
        trackNames.forEachIndexed { index, name ->
            add(
                name
                    ?: stringResource(
                        R.string.alphatab_track_fallback,
                        index + AlphaTabSheetLayout.FALLBACK_TRACK_NUMBER_BASE,
                    ),
            )
        }
    }
    AlphaTabDropdownRow(
        label = stringResource(R.string.alphatab_track_label),
        choices = labels,
        selectedIndex = AlphaTabTrackSelection.choiceIndexFor(style.selectedTrackIndex, offersAll),
        enabled = AlphaTabTrackSelection.isControlEnabled(trackNames.size, documentType),
        onSelected = { chosen ->
            onStyleChange(
                style.copy(
                    selectedTrackIndex = AlphaTabTrackSelection.selectedIndexFor(
                        chosen,
                        offersAll,
                        trackNames.size,
                    ),
                ),
            )
        },
    )
}

@Composable
private fun AlphaTabPercentageChoice(
    label: String,
    testTag: String,
    choices: List<Double>,
    selected: Double,
    onSelected: (Double) -> Unit,
) = AlphaTabSegmentedRow(
    label = label,
    choices = choices.map { "${(it * AlphaTabSheetLayout.PERCENT).toInt()}%" },
    selectedIndex = choices.indexOf(selected).coerceAtLeast(0),
    enabled = true,
    testTag = testTag,
    onSelected = { onSelected(choices[it]) },
)

@Composable
private fun AlphaTabStaveProfileChoice(
    style: AlphaTabStyleSettings,
    documentType: DocumentType,
    onStyleChange: (AlphaTabStyleSettings) -> Unit,
) = AlphaTabSegmentedRow(
    label = stringResource(R.string.alphatab_style_staves),
    choices = AlphaTabStaveProfile.entries.map { staveProfileLabel(it) },
    selectedIndex = AlphaTabStaveProfile.entries.indexOf(style.staveProfile),
    enabled = !AlphaTabTrackSelection.offersAllTracks(documentType),
    testTag = AlphaTabSheetTestTags.SEGMENTED_STAVES,
    onSelected = { onStyleChange(style.copy(staveProfile = AlphaTabStaveProfile.entries[it])) },
)

@Composable
private fun AlphaTabTabRhythmChoice(style: AlphaTabStyleSettings, onStyleChange: (AlphaTabStyleSettings) -> Unit) =
    AlphaTabSegmentedRow(
        label = stringResource(R.string.alphatab_style_tab_rhythm),
        choices = AlphaTabTabRhythmMode.entries.map { tabRhythmLabel(it) },
        selectedIndex = AlphaTabTabRhythmMode.entries.indexOf(style.tabRhythmMode),
        enabled = true,
        testTag = AlphaTabSheetTestTags.SEGMENTED_TAB_RHYTHM,
        onSelected = { onStyleChange(style.copy(tabRhythmMode = AlphaTabTabRhythmMode.entries[it])) },
    )

@Composable
private fun AlphaTabBarsPerRowChoice(style: AlphaTabStyleSettings, onStyleChange: (AlphaTabStyleSettings) -> Unit) =
    AlphaTabSegmentedRow(
        label = stringResource(R.string.alphatab_style_bars_per_row),
        choices = AlphaTabStyleSettings.BARS_PER_ROW_CHOICES.map {
            if (it == AlphaTabStyleSettings.AUTOMATIC_BARS_PER_ROW) {
                stringResource(R.string.alphatab_style_auto)
            } else {
                it.toString()
            }
        },
        selectedIndex = AlphaTabStyleSettings.BARS_PER_ROW_CHOICES.indexOf(style.barsPerRow).coerceAtLeast(0),
        testTag = AlphaTabSheetTestTags.SEGMENTED_BARS_PER_ROW,
        onSelected = { onStyleChange(style.copy(barsPerRow = AlphaTabStyleSettings.BARS_PER_ROW_CHOICES[it])) },
    )

@Composable
private fun AlphaTabStyleToggles(style: AlphaTabStyleSettings, onStyleChange: (AlphaTabStyleSettings) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AlphaTabSheetLayout.TOGGLE_SPACING_DP.dp),
    ) {
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_tempo), style.showTempo) {
            onStyleChange(style.copy(showTempo = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_tuning), style.showTuning) {
            onStyleChange(style.copy(showTuning = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_dynamics), style.showDynamics) {
            onStyleChange(style.copy(showDynamics = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_text), style.showText) {
            onStyleChange(style.copy(showText = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_beat_barre), style.showBeatBarre) {
            onStyleChange(style.copy(showBeatBarre = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_pick_stroke), style.showPickStroke) {
            onStyleChange(style.copy(showPickStroke = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_chord_diagrams), style.showChordDiagrams) {
            onStyleChange(style.copy(showChordDiagrams = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_chord_names), style.showChordNames) {
            onStyleChange(style.copy(showChordNames = it))
        }
        AlphaTabToggle(stringResource(R.string.alphatab_style_show_lyrics), style.showLyrics) {
            onStyleChange(style.copy(showLyrics = it))
        }
    }
}

@Composable
private fun AlphaTabToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) =
    AlphaTabToggleRow(label, checked, onCheckedChange)

@Composable
private fun staveProfileLabel(profile: AlphaTabStaveProfile): String = stringResource(
    when (profile) {
        AlphaTabStaveProfile.DEFAULT -> R.string.alphatab_stave_default
        AlphaTabStaveProfile.SCORE_TAB -> R.string.alphatab_stave_score_tab
        AlphaTabStaveProfile.SCORE -> R.string.alphatab_stave_score
        AlphaTabStaveProfile.TAB -> R.string.alphatab_stave_tab
    },
)

@Composable
private fun tabRhythmLabel(mode: AlphaTabTabRhythmMode): String = stringResource(
    when (mode) {
        AlphaTabTabRhythmMode.AUTOMATIC -> R.string.alphatab_rhythm_automatic
        AlphaTabTabRhythmMode.SHOW_WITH_BARS -> R.string.alphatab_rhythm_show_with_bars
        AlphaTabTabRhythmMode.SHOW_WITH_BEAMS -> R.string.alphatab_rhythm_show_with_beams
        AlphaTabTabRhythmMode.HIDDEN -> R.string.alphatab_rhythm_hidden
    },
)
