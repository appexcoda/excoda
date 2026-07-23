package app.excoda.features.pdf

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ZoomOptionsDialog(
    currentMode: ZoomMode,
    onModeSelected: (ZoomMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zoom options") },
        text = {
            Column {
                Text("Modes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                ZoomOptionItem(ZoomMode.ActualSize, currentMode, onModeSelected)
                ZoomOptionItem(ZoomMode.FitPage, currentMode, onModeSelected)
                ZoomOptionItem(ZoomMode.FitWidth, currentMode, onModeSelected)

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text("Presets", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                ZoomOptionItem(ZoomMode.Percent50, currentMode, onModeSelected)
                ZoomOptionItem(ZoomMode.Percent75, currentMode, onModeSelected)
                ZoomOptionItem(ZoomMode.Percent100, currentMode, onModeSelected)
                ZoomOptionItem(ZoomMode.Percent150, currentMode, onModeSelected)
                ZoomOptionItem(ZoomMode.Percent200, currentMode, onModeSelected)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ZoomOptionItem(
    mode: ZoomMode,
    currentMode: ZoomMode,
    onClick: (ZoomMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = mode == currentMode,
                onClick = { onClick(mode) }
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = mode == currentMode,
            onClick = { onClick(mode) }
        )
        Text(
            text = mode.label,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}