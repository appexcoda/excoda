package app.excoda.core.facegestures.calibration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.datastore.preferences.core.emptyPreferences
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.FaceGestureModuleDependencies
import app.excoda.core.facegestures.GestureConsentDialog
import app.excoda.core.settings.GlobalSettingsViewModel
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

private val CALIBRATABLE_GESTURES = listOf(
    FaceGestureType.Smile,
    FaceGestureType.BrowRaiseRight,
    FaceGestureType.BrowRaiseLeft,
    FaceGestureType.MouthStretchRight,
    FaceGestureType.MouthStretchLeft,
    FaceGestureType.HeadNod,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureCalibrationWizard(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val calibrationViewModel: GestureCalibrationViewModel = hiltViewModel()
    val globalSettingsViewModel: GlobalSettingsViewModel = hiltViewModel()
    val scope = rememberCoroutineScope()
    val dependencies = remember {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            FaceGestureModuleDependencies::class.java
        )
    }
    val config = remember { dependencies.gestureConfig() }

    val calibration by calibrationViewModel.repository.calibration.collectAsState(initial = GestureCalibration())
    val rawPrefs by calibrationViewModel.repository.rawPreferences.collectAsState(initial = emptyPreferences())
    val gestureConsentGiven by globalSettingsViewModel.repository.gestureConsentGiven.collectAsState(initial = false)

    var selectedGesture by rememberSaveable { mutableStateOf(FaceGestureType.Smile) }
    var dropdownExpanded by rememberSaveable { mutableStateOf(false) }
    var calibrationStepActive by rememberSaveable { mutableStateOf(false) }
    var showGestureConsent by rememberSaveable { mutableStateOf(false) }

    if (showGestureConsent) {
        GestureConsentDialog(
            onAccept = {
                scope.launch {
                    globalSettingsViewModel.repository.setGestureConsentGiven(true)
                    showGestureConsent = false
                    calibrationStepActive = true
                }
            },
            onDecline = { showGestureConsent = false }
        )
    }

    if (calibrationStepActive) {
        BasicAlertDialog(
            onDismissRequest = { calibrationStepActive = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            CalibrationStep(
                gestureType = selectedGesture,
                config = config,
                calibrationViewModel = calibrationViewModel,
                onCompleted = { calibrationStepActive = false },
            )
        }
        return
    }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Calibrate gestures",
                    style = MaterialTheme.typography.headlineSmall
                )

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = CalibrationCollector.displayName(selectedGesture),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Gesture") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        CALIBRATABLE_GESTURES.forEach { gesture ->
                            DropdownMenuItem(
                                text = { Text(CalibrationCollector.displayName(gesture)) },
                                onClick = {
                                    selectedGesture = gesture
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                val isCalibrated = calibrationViewModel.repository.isCalibrated(selectedGesture, rawPrefs)
                val statusText = if (isCalibrated) {
                    "Calibrated"
                } else {
                    "Using defaults"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Note: Gestures often work well without calibration.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (gestureConsentGiven) calibrationStepActive = true
                            else showGestureConsent = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Calibrate")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                calibrationViewModel.repository.resetGesture(selectedGesture)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reset calibration")
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close")
                }
            }
        }
    }
}

