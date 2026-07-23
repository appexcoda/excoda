package app.excoda.core.facegestures.calibration

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.GestureConfig
import app.excoda.core.logging.LxLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Composable
fun CalibrationStep(
    gestureType: FaceGestureType,
    config: GestureConfig,
    calibrationViewModel: GestureCalibrationViewModel,
    onCompleted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val collector = remember(gestureType) { CalibrationCollector(gestureType) }
    val currentPhase by collector.phase.collectAsState()
    val currentSamples by collector.samplesCollected.collectAsState()
    val countdownValue = remember { MutableStateFlow(0) }
    val isTracking = remember { MutableStateFlow(false) }

    var result by remember { mutableStateOf<CalibrationResult?>(null) }
    var resultComputed by remember { mutableStateOf(false) }

    val countdown by countdownValue.collectAsState()
    val tracking by isTracking.collectAsState()
    val scrollState = rememberScrollState()

    LaunchedEffect(gestureType) {
        collector.reset()
        result = null
        resultComputed = false
        scope.launch { runCalibrationCycle(collector, countdownValue, isTracking) }
    }

    LaunchedEffect(currentPhase) {
        if (currentPhase == CalibrationCollector.Phase.Completed && !resultComputed) {
            result = collector.computeResult()
            resultComputed = true
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .padding(16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp, top = 24.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Calibrating: ${CalibrationCollector.displayName(gestureType)}",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            Spacer(Modifier.height(24.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RectangleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    CalibrationCamera(
                        gestureType = gestureType,
                        config = config,
                        onScore = { score, secondary ->
                            collector.onFrame(score, secondary)
                        },
                        onTracking = { tracking ->
                            isTracking.value = tracking
                            if (tracking) {
                                collector.onBaselineReturned()
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (!tracking) {
                        Text("Looking for face...")
                    }
                }

                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (currentPhase) {
                        CalibrationCollector.Phase.Idle -> {
                            Text(
                                text = "Get ready... (sample ${currentSamples + 1} of ${collector.totalSamples()})",
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        CalibrationCollector.Phase.Countdown -> {
                            Text(
                                text = if (countdown > 0) countdown.toString() else "Go!",
                                fontSize = 64.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                                )
                            }
                            CalibrationCollector.Phase.Capturing -> {
                                Text(
                                    text = "Calibrating...",
                                    fontSize = 24.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            CalibrationCollector.Phase.WaitingBaseline -> {
                                Text(
                                    text = "Sample $currentSamples/${collector.totalSamples()} captured — relax",
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            CalibrationCollector.Phase.Completed -> {
                                result?.let { res ->
                                    if (res.isValid) {
                                        Text(
                                            text = "Done!",
                                            color = Color(0xFF4CAF50),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        Text(
                                            text = res.failureReason ?: "Calibration failed",
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                            CalibrationCollector.Phase.Failed -> {
                                Text("Failed", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                result?.let { res ->
                    if (res.isValid) {
                        Button(
                            onClick = {
                                scope.launch {
                                    saveCalibration(gestureType, res, calibrationViewModel)
                                    onCompleted()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save calibration")
                        }
                    }
                    OutlinedButton(
                        onClick = { onCompleted() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

private suspend fun runCalibrationCycle(
    collector: CalibrationCollector,
    countdownFlow: MutableStateFlow<Int>,
    isTracking: MutableStateFlow<Boolean>,
) {
    while (collector.phaseValue() != CalibrationCollector.Phase.Completed &&
        collector.phaseValue() != CalibrationCollector.Phase.Failed
    ) {
        while (!isTracking.value) {
            delay(100.milliseconds)
        }
        collector.startCountdown()
        for (i in 3 downTo 1) {
            countdownFlow.value = i
            delay(1.seconds)
        }
        countdownFlow.value = 0
        collector.beginCapture()
        while (collector.phaseValue() == CalibrationCollector.Phase.Capturing) {
            delay(50.milliseconds)
        }
        if (collector.phaseValue() == CalibrationCollector.Phase.WaitingBaseline) {
            delay(1.seconds)
            collector.onBaselineReturned()
        }
    }
}

private suspend fun saveCalibration(
    gestureType: FaceGestureType,
    result: CalibrationResult,
    viewModel: GestureCalibrationViewModel,
) {
    val thresholds = result.computedThresholds ?: return
    when (thresholds) {
        is SmileThresholds -> viewModel.repository.setSmileThresholds(thresholds)
        is BrowThresholds -> when (gestureType) {
            FaceGestureType.BrowRaiseRight -> viewModel.repository.setBrowRaiseRightThresholds(thresholds)
            FaceGestureType.BrowRaiseLeft -> viewModel.repository.setBrowRaiseLeftThresholds(thresholds)
            else -> {}
        }
        is MouthThresholds -> when (gestureType) {
            FaceGestureType.MouthStretchRight -> viewModel.repository.setMouthRightThresholds(thresholds)
            FaceGestureType.MouthStretchLeft -> viewModel.repository.setMouthLeftThresholds(thresholds)
            else -> {}
        }
        is HeadNodThresholds -> viewModel.repository.setHeadNodThresholds(thresholds)
    }
    LxLog.i("Calibration", "Saved calibration for $gestureType: $thresholds")
}
