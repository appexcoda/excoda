package app.excoda.ui.reader.alphatab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private const val SPACING = 8

private object AlphaTabControlsLayout {
    const val CONTENT_PADDING_HORIZONTAL_DP = 4
    const val CONTENT_PADDING_VERTICAL_DP = 8
}

object AlphaTabSheetTestTags {
    const val TRACK_DROPDOWN = "alphatabTrackDropdown"
    const val SHEET_CONTENT = "alphatabSheetContent"
    const val SEGMENTED_SCALE = "alphatabScaleRow"
    const val SEGMENTED_STRETCH = "alphatabStretchRow"
    const val SEGMENTED_STAVES = "alphatabStavesRow"
    const val SEGMENTED_TAB_RHYTHM = "alphatabTabRhythmRow"
    const val SEGMENTED_BARS_PER_ROW = "alphatabBarsPerRowRow"
}

@Composable
internal fun AlphaTabSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun AlphaTabSegmentedRow(
    label: String? = null,
    choices: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    testTag: String,
    onSelected: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SPACING.dp)) {
        label?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
        ) {
            choices.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    enabled = enabled,
                    onClick = { onSelected(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = choices.size),
                    contentPadding = PaddingValues(
                        horizontal = AlphaTabControlsLayout.CONTENT_PADDING_HORIZONTAL_DP.dp,
                        vertical = AlphaTabControlsLayout.CONTENT_PADDING_VERTICAL_DP.dp,
                    ),
                    icon = {},
                ) {
                    Text(choice)
                }
            }
        }
    }
}

@Composable
internal fun AlphaTabDropdownRow(
    label: String,
    choices: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    onSelected: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedText = choices.getOrNull(selectedIndex) ?: choices.firstOrNull().orEmpty()
    val displayState = rememberTextFieldState(selectedText)
    LaunchedEffect(selectedText) {
        displayState.setTextAndPlaceCursorAtEnd(selectedText)
    }
    Column(verticalArrangement = Arrangement.spacedBy(SPACING.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { if (enabled) expanded = it },
        ) {
            OutlinedTextField(
                state = displayState,
                readOnly = true,
                enabled = enabled,
                lineLimits = TextFieldLineLimits.SingleLine,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled)
                    .testTag(AlphaTabSheetTestTags.TRACK_DROPDOWN),
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            )
            if (enabled) {
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    choices.forEachIndexed { index, choice ->
                        DropdownMenuItem(
                            text = { Text(choice) },
                            onClick = {
                                onSelected(index)
                                expanded = false
                            },
                            trailingIcon = if (index == selectedIndex) {
                                { Text(CHECK) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AlphaTabToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
}

private const val CHECK = "✓"
