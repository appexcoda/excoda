package app.excoda.ui.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private object SettingsLayout {
    val CARD_PADDING = 8.dp
    val TILE_PADDING = 12.dp
    val GRID_GAP = 6.dp
    val SECTION_HORIZONTAL = 20.dp
    val NARROW_BREAKPOINT = 320.dp
    val SWITCH_TRAILING = 16.dp
    const val DISABLED_ALPHA = 0.38f
    const val WIDE_COLUMNS = 3
    const val NARROW_COLUMNS = 2
    const val LABEL_SPACING = 1f
}

@Composable
fun SettingsSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = SettingsLayout.LABEL_SPACING.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = SettingsLayout.SECTION_HORIZONTAL),
    )
}

@Composable
fun SettingsSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        supportingContent = { SettingsSummary(summary) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.toggleable(
            value = checked,
            onValueChange = onCheckedChange,
            role = Role.Switch,
        ),
    ) {
        Text(title)
    }
}

@Composable
private fun SettingsSummary(summary: String) {
    Text(
        text = summary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun SettingsCard(content: @Composable () -> Unit, modifier: Modifier = Modifier) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column { content() }
    }
}

@Composable
fun SettingsSwitchGroup(switches: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    SettingsCard(modifier = modifier, content = {
        switches.forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            row()
        }
    })
}

@Composable
fun <T> SettingsOptionGrid(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> Unit,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    available: (T) -> Boolean = { true },
) {
    SettingsCard(modifier = modifier, content = {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SettingsLayout.CARD_PADDING)
                .alpha(if (enabled) 1f else SettingsLayout.DISABLED_ALPHA),
        ) {
            val columns = if (maxWidth < SettingsLayout.NARROW_BREAKPOINT) {
                SettingsLayout.NARROW_COLUMNS
            } else {
                SettingsLayout.WIDE_COLUMNS
            }
            Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.GRID_GAP)) {
                options.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(SettingsLayout.GRID_GAP)) {
                        row.forEach { option ->
                            val optionAvailable = available(option)
                            val dim = if (enabled && !optionAvailable) {
                                Modifier.alpha(SettingsLayout.DISABLED_ALPHA)
                            } else {
                                Modifier
                            }
                            SettingsOptionTile(
                                selected = option == selected,
                                enabled = enabled && optionAvailable,
                                onSelect = { onSelect(option) },
                                modifier = Modifier
                                    .weight(1f)
                                    .then(dim),
                            ) {
                                label(option)
                            }
                        }
                        repeat(columns - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    })
}

@Composable
fun SettingsToggleLabel(
    text: String,
    checked: Boolean,
    contentDescription: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .padding(end = SettingsLayout.SWITCH_TRAILING)
            .semantics { this.contentDescription = contentDescription },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsSectionLabel(text, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsOptionTile(
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (selected) {
        MaterialTheme.colorScheme.outline
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Card(
        modifier = modifier.selectable(
            selected = selected,
            enabled = enabled,
            onClick = onSelect,
            role = Role.RadioButton,
        ),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = contentColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SettingsLayout.TILE_PADDING),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
    }
}

@Composable
fun SettingsSectionRow(
    iconRes: Int,
    titleRes: Int,
    summaryRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        ListItem(
            supportingContent = { SettingsSummary(stringResource(summaryRes)) },
            leadingContent = { Icon(painter = painterResource(iconRes), contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClick),
        ) {
            Text(stringResource(titleRes))
        }
    }
}
