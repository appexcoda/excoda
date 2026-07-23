package app.excoda.features.alphatab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private data class StyleSetting(
    val label: String,
    val isChecked: Boolean,
    val onCheckedChange: (Boolean) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlphaTabSettingsDrawer(
    fileSettings: AlphaTabSettings,
    trackSettings: AlphaTabTrackSettings,
    availableTracks: List<TrackInfo>,
    fileExtension: String,
    onFileSettingsChanged: (AlphaTabSettings) -> Unit,
    onTrackSettingsChanged: (AlphaTabTrackSettings) -> Unit,
    onClose: () -> Unit
) {

    val supportsAllTracks = remember(fileExtension) {
        fileExtension in setOf("musicxml", "xml", "mscz")
    }
    
    val isAllTracksSelected = remember(fileSettings.selectedTrackIndex) {
        fileSettings.selectedTrackIndex == -1
    }

    val styleSettings by remember(trackSettings) {
        mutableStateOf(
            listOf(
                StyleSetting("Tempo", trackSettings.showTempo) { onTrackSettingsChanged(trackSettings.copy(showTempo = it)) },
                StyleSetting("Tuning", trackSettings.showTuning) { onTrackSettingsChanged(trackSettings.copy(showTuning = it)) },
                StyleSetting("Dynamics", trackSettings.showDynamics) { onTrackSettingsChanged(trackSettings.copy(showDynamics = it)) },
                StyleSetting("Text", trackSettings.showText) { onTrackSettingsChanged(trackSettings.copy(showText = it)) },
                StyleSetting("Beat barre", trackSettings.showBeatBarre) { onTrackSettingsChanged(trackSettings.copy(showBeatBarre = it)) },
                StyleSetting("Pick stroke", trackSettings.showPickStroke) { onTrackSettingsChanged(trackSettings.copy(showPickStroke = it)) },
                StyleSetting("Chord diagrams", trackSettings.showChordDiagrams) { onTrackSettingsChanged(trackSettings.copy(showChordDiagrams = it)) },
                StyleSetting("Chord names", trackSettings.showChordNames) { onTrackSettingsChanged(trackSettings.copy(showChordNames = it)) },
                StyleSetting("Lyrics", trackSettings.showLyrics) { onTrackSettingsChanged(trackSettings.copy(showLyrics = it)) }
            )
        )
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        scope.launch {
            drawerState.open()
        }
    }

    val currentOnClose by rememberUpdatedState(onClose)
    
    LaunchedEffect(drawerState) {
        snapshotFlow { drawerState.currentValue }
            .drop(1)
            .filter { it == DrawerValue.Closed }
            .collect {
                currentOnClose()
            }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(0.30f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    HorizontalDivider()
                    Box(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SettingsSectionHeader("General")

                                    val staveProfileOptions = remember {
                                        listOf(
                                            "default" to "Auto",
                                            "tabmixed" to "Tab Mixed",
                                            "scoretab" to "Score Tab",
                                            "score" to "Score",
                                            "tab" to "Tab"
                                        )
                                    }

                                    DropdownSetting(
                                        label = "Stave profile",
                                        options = staveProfileOptions,
                                        selectedValue = trackSettings.staveProfile,
                                        enabled = !supportsAllTracks,
                                        onValueChange = {
                                            onTrackSettingsChanged(trackSettings.copy(staveProfile = it))
                                        }
                                    )

                                    if (availableTracks.isNotEmpty()) {
                                        var trackDropdownExpanded by remember { mutableStateOf(false) }
                                        val hasMultipleTracks = availableTracks.size > 1
                                        val showTrackDropdown = hasMultipleTracks || supportsAllTracks

                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Track",
                                                style = MaterialTheme.typography.bodyLarge
                                            )

                                            ExposedDropdownMenuBox(
                                                expanded = trackDropdownExpanded,
                                                onExpandedChange = {
                                                    if (showTrackDropdown) {
                                                        trackDropdownExpanded = !trackDropdownExpanded
                                                    }
                                                }
                                            ) {
                                                OutlinedTextField(
                                                    value = when {
                                                        isAllTracksSelected -> "All tracks"
                                                        else -> availableTracks.getOrNull(fileSettings.selectedTrackIndex)?.name
                                                            ?: "Track 1"
                                                    },
                                                    onValueChange = {},
                                                    readOnly = true,
                                                    enabled = showTrackDropdown,
                                                    trailingIcon = {
                                                        if (showTrackDropdown) {
                                                            ExposedDropdownMenuDefaults.TrailingIcon(
                                                                expanded = trackDropdownExpanded
                                                            )
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .menuAnchor(
                                                            ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                                            enabled = showTrackDropdown
                                                        ),
                                                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                                                )

                                                if (showTrackDropdown) {
                                                    ExposedDropdownMenu(
                                                        expanded = trackDropdownExpanded,
                                                        onDismissRequest = { trackDropdownExpanded = false }
                                                    ) {
                                                       if (supportsAllTracks) {
                                                           DropdownMenuItem(
                                                               text = { Text("All tracks") },
                                                               onClick = {
                                                                   onFileSettingsChanged(
                                                                       fileSettings.copy(selectedTrackIndex = -1)
                                                                   )
                                                                   trackDropdownExpanded = false
                                                               },
                                                               leadingIcon = {
                                                                   if (isAllTracksSelected) {
                                                                       Icon(
                                                                           imageVector = Icons.Default.Check,
                                                                           contentDescription = "Selected",
                                                                           tint = MaterialTheme.colorScheme.primary
                                                                       )
                                                                   }
                                                               },
                                                               colors = MenuDefaults.itemColors(
                                                                   textColor = if (isAllTracksSelected) {
                                                                       MaterialTheme.colorScheme.primary
                                                                   } else {
                                                                       MaterialTheme.colorScheme.onSurface
                                                                   }
                                                               )
                                                           )
                                                            
                                                            if (availableTracks.isNotEmpty()) {
                                                                HorizontalDivider(
                                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                                                    thickness = 1.5.dp
                                                                )
                                                            }
                                                        }
                                                        
                                                        availableTracks.forEachIndexed { index, track ->
                                                            val isSelected =
                                                                track.index == fileSettings.selectedTrackIndex
                                                            DropdownMenuItem(
                                                                text = { Text(track.name) },
                                                                onClick = {
                                                                    onFileSettingsChanged(
                                                                        fileSettings.copy(selectedTrackIndex = track.index)
                                                                    )
                                                                    trackDropdownExpanded = false
                                                                },
                                                                leadingIcon = {
                                                                    if (isSelected) {
                                                                        Icon(
                                                                            imageVector = Icons.Default.Check,
                                                                            contentDescription = "Selected",
                                                                            tint = MaterialTheme.colorScheme.primary
                                                                        )
                                                                    }
                                                                },
                                                                colors = MenuDefaults.itemColors(
                                                                    textColor = if (isSelected) {
                                                                        MaterialTheme.colorScheme.primary
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurface
                                                                    }
                                                                )
                                                            )

                                                            if (index < availableTracks.size - 1) {
                                                                HorizontalDivider(
                                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                                                    thickness = 1.5.dp
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val scaleOptions = remember {
                                        listOf(
                                            0.7f to "0.7",
                                            0.8f to "0.8",
                                            0.9f to "0.9",
                                            1.0f to "1",
                                            1.25f to "1.25",
                                            1.5f to "1.5"
                                        )
                                    }

                                    DropdownSetting(
                                        label = "Scale",
                                        options = scaleOptions,
                                        selectedValue = trackSettings.scale,
                                        onValueChange = {
                                            onTrackSettingsChanged(trackSettings.copy(scale = it))
                                        }
                                    )

                                    val stretchOptions = remember {
                                        listOf(
                                            0.7f to "0.7",
                                            0.8f to "0.8",
                                            0.9f to "0.9",
                                            1.0f to "1",
                                            1.25f to "1.25",
                                            1.5f to "1.5"
                                        )
                                    }

                                    DropdownSetting(
                                        label = "Stretch",
                                        options = stretchOptions,
                                        selectedValue = trackSettings.stretch,
                                        onValueChange = {
                                            onTrackSettingsChanged(trackSettings.copy(stretch = it))
                                        }
                                    )

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val tabRhythmModeOptions = remember {
                                            listOf(
                                                "automatic" to "Automatic",
                                                "showwithbars" to "Show with bars",
                                                "showwithbeams" to "Show with beams",
                                                "hidden" to "Hidden"
                                            )
                                        }

                                        DropdownSetting(
                                            label = "Tab rhythm mode",
                                            options = tabRhythmModeOptions,
                                            selectedValue = trackSettings.tabRhythmMode,
                                            onValueChange = {
                                                onTrackSettingsChanged(trackSettings.copy(tabRhythmMode = it))
                                            }
                                        )
                                    }

                                    val barsPerRowOptions = remember {
                                        listOf(
                                            -1 to "Auto",
                                            1 to "1",
                                            2 to "2",
                                            3 to "3",
                                            4 to "4",
                                            5 to "5",
                                            6 to "6",
                                            7 to "7",
                                            8 to "8",
                                            9 to "9",
                                            10 to "10"
                                        )
                                    }

                                    DropdownSetting(
                                        label = "Bars per system",
                                        options = barsPerRowOptions,
                                        selectedValue = if (trackSettings.isAutomaticBarsPerRow) -1 else trackSettings.barsPerRow,
                                        onValueChange = { value ->
                                            if (value == -1) {
                                                onTrackSettingsChanged(trackSettings.copy(isAutomaticBarsPerRow = true))
                                            } else {
                                                onTrackSettingsChanged(trackSettings.copy(
                                                    barsPerRow = value,
                                                    isAutomaticBarsPerRow = false
                                                ))
                                            }
                                        }
                                    )
                                }
                            }
                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            item {
                                SettingsSectionHeader("Style")
                            }

                            items(styleSettings.size) { index ->
                                val setting = styleSettings[index]
                                SwitchSetting(
                                    label = setting.label,
                                    checked = setting.isChecked,
                                    onCheckedChange = setting.onCheckedChange
                                )
                            }

                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                        }
                    }
                }
            }
        },
        content = { }
    )
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SwitchSetting(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> DropdownSetting(
    label: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    enabled: Boolean = true,
    onValueChange: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { if (enabled) expanded = it }
        ) {
            OutlinedTextField(
                value = options.find { it.first == selectedValue }?.second ?: "",
                onValueChange = { },
                readOnly = true,
                enabled = enabled,
                trailingIcon = {
                    if (enabled) {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled),
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
            )
            if (enabled) {
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    options.forEach { (value, displayName) ->
                        DropdownMenuItem(
                            text = { Text(displayName) },
                            onClick = {
                                onValueChange(value)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}
