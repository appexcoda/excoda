package app.excoda.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun LoadingSpinner(modifier: Modifier = Modifier) {
    var rotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            delay(SpinnerMotion.FRAME_INTERVAL_MS.milliseconds)
            val elapsed = (SystemClock.elapsedRealtime() - start).toDouble()
            rotation = SpinnerMotion.angleDegrees(elapsed).toFloat()
        }
    }
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = modifier
            .size(SpinnerMotion.DIAMETER_DP.dp)
            .progressSemantics(),
    ) {
        val stroke = Stroke(width = SpinnerMotion.STROKE_WIDTH_DP.dp.toPx(), cap = StrokeCap.Round)
        rotate(rotation - SpinnerMotion.START_OFFSET_DEGREES.toFloat()) {
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = SpinnerMotion.SWEEP_DEGREES.toFloat(),
                useCenter = false,
                topLeft = Offset(stroke.width / 2, stroke.width / 2),
                size = Size(size.width - stroke.width, size.height - stroke.width),
                style = stroke,
            )
        }
    }
}
