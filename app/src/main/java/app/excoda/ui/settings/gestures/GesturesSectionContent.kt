package app.excoda.ui.settings.gestures

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.ui.gestures.DelegateMode
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.GestureConsentDialog
import app.excoda.ui.gestures.HeadNodPreset
import app.excoda.ui.settings.components.SettingsCard
import app.excoda.ui.settings.components.SettingsOptionGrid
import app.excoda.ui.settings.components.SettingsSectionLabel
import app.excoda.ui.settings.components.SettingsSwitchGroup
import app.excoda.ui.settings.components.SettingsSwitchRow
import app.excoda.ui.settings.components.SettingsToggleLabel

private object GesturesLayout {
    val SCREEN_PADDING = 20.dp
    val SECTION_GAP = 24.dp
    val LABEL_GAP = 10.dp
    val CARD_PADDING = 16.dp
    val PICKABLE_GESTURES = FaceGestureType.entries.filter { it != FaceGestureType.None }
    val DIRECTIONS = Direction.entries
}

internal val GesturesPickingSaver: Saver<Set<Direction>, Any> = listSaver(
    save = { it.map(Direction::name) },
    restore = { it.map(Direction::valueOf).toSet() },
)

@Composable
fun GesturesSectionContent(viewModel: GesturesSettingsViewModel, modifier: Modifier = Modifier) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    var consentDialogVisible by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable(
        stateSaver = GesturesPickingSaver,
    ) { mutableStateOf(emptySet()) }

    LaunchedEffect(viewModel) {
        viewModel.consentRequired.collect { consentDialogVisible = true }
    }

    if (!state.loaded) {
        Box(modifier.fillMaxSize())
        return
    }

    val settings = state.settings

    fun pick(direction: Direction, gesture: FaceGestureType?) {
        picking = if (gesture == null) picking + direction else picking - direction
        if (gesture != null) viewModel.onGestureChosen(direction, gesture)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(GesturesLayout.SCREEN_PADDING),
        verticalArrangement = Arrangement.spacedBy(GesturesLayout.SECTION_GAP),
    ) {
        GestureSwitches(
            settings = settings,
            onPreviewChange = viewModel::onShowPreviewChange,
            onAutoEnableChange = viewModel::onToggleAutoEnable,
        )

        GestureDirectionSections(
            settings = settings,
            picking = picking,
            onPick = ::pick,
        )

        if (settings.usesHeadNod()) {
            GestureNodPresetSection(settings.headNodPreset) {
                viewModel.onNodPresetSelect(it)
            }
        }

        HardwareAccelerationSection(
            selected = settings.delegateMode,
            onSelect = { viewModel.onDelegateModeSelect(it) },
        )
    }

    if (consentDialogVisible) {
        GestureConsentDialog(
            onAccept = {
                consentDialogVisible = false
                viewModel.onConsentAccepted()
            },
            onDecline = { consentDialogVisible = false },
        )
    }
}

@Composable
private fun GestureSwitches(
    settings: GestureSettings,
    onPreviewChange: (Boolean) -> Unit,
    onAutoEnableChange: (Boolean) -> Unit,
) {
    SettingsSwitchGroup(
        switches = listOf(
            {
                SettingsSwitchRow(
                    title = stringResource(R.string.gestures_show_camera_preview),
                    summary = stringResource(R.string.gestures_show_camera_preview_summary),
                    checked = settings.showCameraPreview,
                    onCheckedChange = { onPreviewChange(it) },
                )
            },
            {
                SettingsSwitchRow(
                    title = stringResource(R.string.gestures_auto_enable),
                    summary = stringResource(R.string.gestures_auto_enable_summary),
                    checked = settings.autoEnableGestures,
                    onCheckedChange = { onAutoEnableChange(it) },
                )
            },
        ),
    )
}

@Composable
private fun GestureDirectionSections(
    settings: GestureSettings,
    picking: Set<Direction>,
    onPick: (Direction, FaceGestureType?) -> Unit,
) {
    GesturesLayout.DIRECTIONS.forEach { direction ->
        val checked = settings.gestureFor(direction) != FaceGestureType.None || direction in picking
        GestureDirectionSection(
            label = stringResource(direction.labelRes()),
            checked = checked,
            contentDescription = stringResource(
                if (checked) direction.disableRes() else direction.enableRes(),
            ),
            selected = settings.gestureFor(direction),
            other = settings.gestureHeldBy(direction),
            onSelect = { onPick(direction, it) },
            onToggle = { onPick(direction, if (it) null else FaceGestureType.None) },
        )
    }
}

@Composable
private fun GestureDirectionSection(
    label: String,
    checked: Boolean,
    contentDescription: String,
    selected: FaceGestureType,
    other: FaceGestureType,
    onSelect: (FaceGestureType) -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GesturesLayout.LABEL_GAP)) {
        SettingsToggleLabel(
            text = label,
            checked = checked,
            contentDescription = contentDescription,
            onCheckedChange = onToggle,
        )
        SettingsOptionGrid(
            options = GesturesLayout.PICKABLE_GESTURES,
            selected = selected,
            label = { Text(faceGestureLabel(it), textAlign = TextAlign.Center) },
            onSelect = onSelect,
            enabled = checked,
            available = { it != other },
        )
    }
}

@Composable
private fun GestureNodPresetSection(selected: HeadNodPreset, onSelect: (HeadNodPreset) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(GesturesLayout.LABEL_GAP)) {
        SettingsSectionLabel(stringResource(R.string.gestures_nod_preset))
        SettingsOptionGrid(
            options = HeadNodPreset.entries,
            selected = selected,
            label = { Text(headNodPresetLabel(it), textAlign = TextAlign.Center) },
            onSelect = onSelect,
        )
    }
}

@Composable
private fun HardwareAccelerationSection(selected: DelegateMode, onSelect: (DelegateMode) -> Unit) {
    SettingsCard(content = {
        Column(
            modifier = Modifier.padding(GesturesLayout.CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(GesturesLayout.LABEL_GAP),
        ) {
            SettingsSectionLabel(
                stringResource(R.string.gestures_hardware_acceleration),
                modifier = Modifier.padding(horizontal = 0.dp),
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                DelegateMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = mode == selected,
                        onClick = { onSelect(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, DelegateMode.entries.size),
                        icon = {},
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledInactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Text(delegateModeLabel(mode), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    })
}

private fun GestureSettings.usesHeadNod(): Boolean =
    forwardGesture == FaceGestureType.HeadNod || backwardGesture == FaceGestureType.HeadNod

@Composable
private fun delegateModeLabel(mode: DelegateMode): String = stringResource(
    when (mode) {
        DelegateMode.AUTO -> R.string.gestures_delegate_auto
        DelegateMode.CPU -> R.string.gestures_delegate_cpu
        DelegateMode.GPU -> R.string.gestures_delegate_gpu
    },
)

@Composable
private fun faceGestureLabel(gesture: FaceGestureType): String = stringResource(
    when (gesture) {
        FaceGestureType.None -> R.string.gestures_none
        FaceGestureType.BrowRaiseRight -> R.string.gestures_brow_raise_right
        FaceGestureType.BrowRaiseLeft -> R.string.gestures_brow_raise_left
        FaceGestureType.Smile -> R.string.gestures_smile
        FaceGestureType.MouthStretchRight -> R.string.gestures_mouth_right
        FaceGestureType.MouthStretchLeft -> R.string.gestures_mouth_left
        FaceGestureType.HeadNod -> R.string.gestures_head_nod
    },
)

@Composable
private fun headNodPresetLabel(preset: HeadNodPreset): String = stringResource(
    when (preset) {
        HeadNodPreset.Normal -> R.string.gestures_preset_normal
        HeadNodPreset.Strict -> R.string.gestures_preset_strict
    },
)
