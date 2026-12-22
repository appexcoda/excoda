package app.excoda.ui.launcher.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.ui.launcher.RepairReason
import app.excoda.ui.launcher.TabUi
import kotlinx.coroutines.flow.drop

@Composable
fun RenameTabDialog(
    currentName: String,
    defaultName: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDefault = currentName == defaultName
    val fieldState = rememberTextFieldState(draft)
    val latestOnDraftChange by rememberUpdatedState(onDraftChange)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { latestOnDraftChange(it) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.launcher_rename_title)) },
        text = {
            RenameTabTextField(
                fieldState = fieldState,
                defaultName = defaultName,
                showPlaceholder = isDefault,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = isDefault || draft.isNotBlank(),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun RenameTabTextField(fieldState: TextFieldState, defaultName: String, showPlaceholder: Boolean) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }
    OutlinedTextField(
        state = fieldState,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            autoCorrectEnabled = false,
        ),
        placeholder = if (showPlaceholder) {
            { Text(defaultName) }
        } else {
            null
        },
        modifier = Modifier.focusRequester(focusRequester),
    )
}

@Composable
fun ConfirmTabDialog(message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun MoveScoresDialog(
    tabs: List<TabUi>,
    targetTabId: Long?,
    onTargetChange: (Long) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = TabTransferDialog(
    title = stringResource(R.string.launcher_move_dialog_title),
    confirmLabel = stringResource(R.string.launcher_selection_move),
    icon = R.drawable.ic_drive_file_move,
    tabs = tabs,
    targetTabId = targetTabId,
    onTargetChange = onTargetChange,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

@Composable
fun CopyScoresDialog(
    tabs: List<TabUi>,
    targetTabId: Long?,
    onTargetChange: (Long) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = TabTransferDialog(
    title = stringResource(R.string.launcher_copy_dialog_title),
    confirmLabel = stringResource(R.string.launcher_selection_copy),
    icon = R.drawable.ic_library_add,
    tabs = tabs,
    targetTabId = targetTabId,
    onTargetChange = onTargetChange,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

@Composable
private fun TabTransferDialog(
    title: String,
    confirmLabel: String,
    icon: Int,
    tabs: List<TabUi>,
    targetTabId: Long?,
    onTargetChange: (Long) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val availableTabs = tabs.filter { !it.selected }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(title) },
        text = {
            if (availableTabs.isEmpty()) {
                Text(
                    text = stringResource(R.string.launcher_dialog_no_other_tabs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                TabDropdown(
                    tabs = availableTabs,
                    selectedTabId = targetTabId,
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    onSelect = {
                        onTargetChange(it)
                        expanded = false
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = targetTabId != null) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun TabDropdown(
    tabs: List<TabUi>,
    selectedTabId: Long?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (Long) -> Unit,
) {
    val selectedText = tabs.firstOrNull { it.id == selectedTabId }?.name.orEmpty()
    val displayState = rememberTextFieldState(selectedText)
    LaunchedEffect(selectedText) {
        displayState.setTextAndPlaceCursorAtEnd(selectedText)
    }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = onExpandedChange) {
        TextField(
            state = displayState,
            readOnly = true,
            label = { Text(stringResource(R.string.launcher_dialog_select_tab_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = ExposedDropdownMenuDefaults.textFieldColors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
            ),
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            tabs.forEach { tab ->
                DropdownMenuItem(
                    text = { Text(tab.name) },
                    onClick = { onSelect(tab.id) },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@Composable
fun RemoveScoresDialog(count: Int, tabName: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(pluralStringResource(R.plurals.launcher_remove_file_title, count, tabName, count)) },
        text = { Text(pluralStringResource(R.plurals.launcher_remove_file_body, count, tabName, count)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.launcher_selection_remove))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun ScoreInfoDialog(fullName: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.launcher_file_info_title)) },
        text = { Text(fullName) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.launcher_action_ok)) } },
    )
}

@Composable
fun SyncConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.launcher_sync_confirm_title)) },
        text = { Text(stringResource(R.string.launcher_sync_confirm_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.launcher_sync_confirm_action)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private data class RepairCopy(val title: Int, val body: Int, val hint: Int)

private fun repairCopy(reason: RepairReason): RepairCopy = when (reason) {
    RepairReason.LOST_GRANT -> RepairCopy(
        R.string.launcher_permission_required_title,
        R.string.launcher_permission_required_body,
        R.string.launcher_permission_locate_hint,
    )

    RepairReason.FILE_GONE -> RepairCopy(
        R.string.launcher_repair_file_gone_title,
        R.string.launcher_repair_file_gone_body,
        R.string.launcher_repair_file_gone_hint,
    )
}

@Composable
fun PermissionRepairDialog(fileName: String, reason: RepairReason, onLocate: () -> Unit, onDismiss: () -> Unit) {
    val copy = repairCopy(reason)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(copy.title)) },
        text = {
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(copy.body))
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.launcher_permission_locate_file))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.shapes.small,
                        )
                        .padding(12.dp),
                ) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(copy.hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onLocate) {
                Text(stringResource(R.string.launcher_permission_locate_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
