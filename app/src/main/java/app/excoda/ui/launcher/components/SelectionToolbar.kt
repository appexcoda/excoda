package app.excoda.ui.launcher.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.excoda.R

private object SelectionToolbarDefaults {
    const val DISABLED_CONTENT_ALPHA = 0.38f
}

@Composable
fun SelectionToolbar(
    selectedCount: Int,
    infoEnabled: Boolean,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
    onExitSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val enabled = selectedCount > 0
            SelectionAction(
                icon = R.drawable.ic_drive_file_move,
                label = stringResource(R.string.launcher_selection_move),
                enabled = enabled,
                onClick = onMove,
            )
            SelectionAction(
                icon = R.drawable.ic_content_copy,
                label = stringResource(R.string.launcher_selection_copy),
                enabled = enabled,
                onClick = onCopy,
            )
            SelectionAction(
                icon = R.drawable.ic_delete,
                label = stringResource(R.string.launcher_selection_remove),
                enabled = enabled,
                onClick = onRemove,
            )
            SelectionAction(
                icon = R.drawable.ic_info,
                label = stringResource(R.string.launcher_selection_info),
                enabled = infoEnabled,
                onClick = onInfo,
            )
            SelectionAction(
                icon = R.drawable.ic_cancel,
                label = stringResource(R.string.action_cancel),
                enabled = true,
                onClick = onExitSelection,
            )
        }
    }
}

@Composable
private fun RowScope.SelectionAction(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SelectionToolbarDefaults.DISABLED_CONTENT_ALPHA)
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = contentColor,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
