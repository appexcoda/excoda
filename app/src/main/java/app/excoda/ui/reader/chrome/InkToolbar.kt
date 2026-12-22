package app.excoda.ui.reader.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.ui.theme.ReaderChromeTokens

@Composable
internal fun inkToolbarSlots(
    state: InkToolState,
    sizes: List<Float>,
    tools: List<InkTool>,
    onTool: (InkTool) -> Unit,
    onColor: (Int) -> Unit,
    onWidth: (Float) -> Unit,
    onSelect: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
): List<ReaderToolbarSlot> = listOf(
    ReaderToolbarSlot.Content { InkStyleControl(state, sizes, onColor, onWidth) },
    ReaderToolbarSlot.Divider(),
    ReaderToolbarSlot.Content { InkBrushPill(tools, state.tool, onTool) },
    ReaderToolbarSlot.Divider(),
    ReaderToolbarSlot.Item(
        ReaderToolbarItem.Action(
            contentDescription = stringResource(R.string.reader_ink_select_cd),
            iconRes = R.drawable.ic_ads_click,
            active = state.selecting,
            activeTint = MaterialTheme.colorScheme.error,
            onClick = onSelect,
        ),
    ),
    ReaderToolbarSlot.Divider(),
    ReaderToolbarSlot.Item(
        ReaderToolbarItem.Action(
            contentDescription = stringResource(R.string.reader_ink_clear_cd),
            iconRes = R.drawable.ic_delete_sweep,
            onClick = onClear,
        ),
    ),
    ReaderToolbarSlot.Divider(),
    ReaderToolbarSlot.Item(
        ReaderToolbarItem.Action(
            contentDescription = stringResource(R.string.reader_ink_close_cd),
            iconRes = R.drawable.ic_close,
            onClick = onClose,
        ),
    ),
)

@Composable
private fun InkStyleControl(
    state: InkToolState,
    sizes: List<Float>,
    onColor: (Int) -> Unit,
    onWidth: (Float) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.reader_ink_color_cd)
    Box {
        Box(
            modifier = Modifier
                .height(ReaderChromeTokens.CHIP_HEIGHT)
                .clip(RoundedCornerShape(ReaderChromeTokens.CHIP_SHAPE))
                .background(chipBackground(active = false, scheme = MaterialTheme.colorScheme))
                .clickable { open = true }
                .padding(horizontal = ReaderChromeTokens.CHIP_PADDING_HORIZONTAL)
                .semantics(mergeDescendants = true) { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .size(SWATCH_SIZE)
                        .clip(CircleShape)
                        .background(Color(state.colorArgb))
                        .testTag(InkToolbarTokens.COLOR_SWATCH),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                    contentDescription = null,
                    tint = chipContentColor(true, false, true, MaterialTheme.colorScheme),
                    modifier = Modifier.size(CHEVRON_SIZE),
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            InkStylePopup(
                state = state,
                sizes = sizes,
                onColor = onColor,
                onWidth = onWidth,
            )
        }
    }
}

@Composable
private fun InkStylePopup(state: InkToolState, sizes: List<Float>, onColor: (Int) -> Unit, onWidth: (Float) -> Unit) {
    Column(modifier = Modifier.width(POPUP_WIDTH).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            InkPalette.colors.forEach { color ->
                InkSwatch(
                    colorArgb = color,
                    selected = color == state.colorArgb,
                    onClick = { onColor(color) },
                )
            }
        }
        PopupDivider()
        InkThicknessPresets(state, sizes, onWidth)
    }
}

@Composable
private fun InkThicknessPresets(state: InkToolState, sizes: List<Float>, onWidth: (Float) -> Unit) {
    val presets = presetPairs(sizes)
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        presets.forEachIndexed { index, (name, size) ->
            SegmentedButton(
                selected = state.width == size,
                onClick = { onWidth(size) },
                shape = SegmentedButtonDefaults.itemShape(index, presets.size),
                contentPadding = SEGMENT_CONTENT_PADDING,
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.testTag(InkToolbarTokens.PRESET_ITEM),
            ) {
                Text(name, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun presetPairs(sizes: List<Float>): List<Pair<String, Float>> = listOf(
    stringResource(R.string.reader_ink_preset_fine),
    stringResource(R.string.reader_ink_preset_normal),
    stringResource(R.string.reader_ink_preset_medium),
    stringResource(R.string.reader_ink_preset_bold),
    stringResource(R.string.reader_ink_preset_broad),
).zip(sizes)

@Composable
private fun PopupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 8.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun InkSwatch(colorArgb: Int, selected: Boolean, onClick: () -> Unit) {
    val swatchDescription = stringResource(R.string.reader_ink_color_swatch_cd)
    val selectedDescription = stringResource(R.string.reader_ink_selected_cd)
    Box(
        modifier = Modifier
            .size(SWATCH_TARGET)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(InkToolbarTokens.COLOR_ITEM)
            .semantics(mergeDescendants = true) {
                contentDescription = if (selected) "$swatchDescription, $selectedDescription" else swatchDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(SWATCH_SELECTED).border(2.dp, Color(colorArgb), CircleShape))
        }
        Box(
            modifier = Modifier
                .size(if (selected) SWATCH_SELECTED else SWATCH_UNSELECTED)
                .clip(CircleShape)
                .background(Color(colorArgb)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_mark),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp).testTag(InkToolbarTokens.SELECTED_MARK),
                )
            }
        }
    }
}

@Composable
private fun InkBrushPill(tools: List<InkTool>, tool: InkTool, onTool: (InkTool) -> Unit) {
    val description = stringResource(R.string.reader_ink_brush_cd)
    Row(
        modifier = Modifier
            .background(
                MaterialTheme.colorScheme.onBackground.copy(alpha = ReaderChromeTokens.CHIP_INACTIVE_BACKGROUND_ALPHA),
                BRUSH_PILL_SHAPE,
            )
            .padding(2.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        tools.forEach { option ->
            InkBrushOption(option, selected = option == tool, onClick = { onTool(option) })
        }
    }
}

@Composable
private fun InkBrushOption(option: InkTool, selected: Boolean, onClick: () -> Unit) {
    val content = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val description = stringResource(brushDescription(option))
    Box(
        modifier = Modifier
            .size(ReaderChromeTokens.CHIP_HEIGHT)
            .clip(BRUSH_OPTION_SHAPE)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(InkToolbarTokens.brushItem(option))
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(brushIcon(option)),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(ReaderChromeTokens.ICON_SIZE),
        )
    }
}

private fun brushIcon(tool: InkTool): Int = when (tool) {
    InkTool.PEN -> R.drawable.ic_edit
    InkTool.HIGHLIGHTER -> R.drawable.ic_border_color
    InkTool.TEXT -> R.drawable.ic_type
}

private fun brushDescription(tool: InkTool): Int = when (tool) {
    InkTool.PEN -> R.string.reader_ink_pen
    InkTool.HIGHLIGHTER -> R.string.reader_ink_marker
    InkTool.TEXT -> R.string.reader_ink_text_cd
}

private val SWATCH_SIZE: Dp = 20.dp
private val CHEVRON_SIZE: Dp = 18.dp
private val SWATCH_TARGET: Dp = 48.dp
private val SWATCH_SELECTED: Dp = 28.dp
private val SWATCH_UNSELECTED: Dp = 32.dp
private val POPUP_WIDTH: Dp = 360.dp
private val SEGMENT_CONTENT_PADDING: PaddingValues = PaddingValues(horizontal = 4.dp)
private val BRUSH_PILL_SHAPE = RoundedCornerShape(18.dp)
private val BRUSH_OPTION_SHAPE = RoundedCornerShape(16.dp)

internal object InkToolbarTokens {
    const val COLOR_SWATCH = "inkColorSwatch"
    const val COLOR_ITEM = "inkColor"
    const val PRESET_ITEM = "inkPreset"
    const val SELECTED_MARK = "inkSelected"

    fun brushItem(tool: InkTool): String = "inkBrush$tool"
}
