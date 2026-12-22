package app.excoda.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.ui.settings.components.SettingsSectionRow

private object SettingsScreenLayout {
    val HORIZONTAL_INSET = 20.dp
    val ROW_GAP = 8.dp
}

@Composable
fun SettingsScreen(
    registry: SettingsRegistry,
    onSelectSection: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.settings_back_cd),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(
                horizontal = SettingsScreenLayout.HORIZONTAL_INSET,
                vertical = SettingsScreenLayout.ROW_GAP,
            ),
            verticalArrangement = Arrangement.spacedBy(SettingsScreenLayout.ROW_GAP),
        ) {
            items(registry.sections, key = { it.id }) { section ->
                SettingsSectionRow(
                    iconRes = section.iconRes,
                    titleRes = section.titleRes,
                    summaryRes = section.summaryRes,
                    onClick = { onSelectSection(section.id) },
                )
            }
        }
    }
}
