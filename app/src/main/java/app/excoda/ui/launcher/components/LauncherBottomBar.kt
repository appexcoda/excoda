package app.excoda.ui.launcher.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.excoda.R
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun LauncherBottomBar(
    onAddScores: () -> Unit,
    onOpenFile: () -> Unit,
    onSync: () -> Unit,
    onRegistra: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    syncRunning: Boolean = false,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Button(
                onClick = onAddScores,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.launcher_add_scores))
            }
            BottomBarAction(R.drawable.ic_folder_open, R.string.launcher_open_file, onOpenFile)
            BottomBarAction(R.drawable.ic_sync, R.string.launcher_sync, onSync, spinning = syncRunning)
            BottomBarAction(R.drawable.ic_storage, R.string.launcher_registra, onRegistra)
            BottomBarAction(R.drawable.ic_settings, R.string.launcher_settings, onSettings)
        }
    }
}

@Composable
private fun BottomBarAction(icon: Int, label: Int, onClick: () -> Unit, spinning: Boolean = false) {
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    val spin = syncRotation(spinning)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !spinning) { if (!spinning) onClick() }
            .padding(vertical = 4.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(22.dp).rotate(spin),
            tint = contentColor,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun syncRotation(spinning: Boolean): Float {
    if (!spinning) return 0f
    val transition = rememberInfiniteTransition(label = SyncSpin.LABEL)
    val clock = transition.animateFloat(
        initialValue = 0f,
        targetValue = SyncSpin.CYCLE.inWholeMilliseconds.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(SyncSpin.CYCLE.inWholeMilliseconds.toInt(), easing = LinearEasing),
        ),
        label = SyncSpin.ANIMATION,
    ).value
    return syncIconRotation(clock.toLong().milliseconds, SyncSpin.CYCLE)
}

internal fun syncIconRotation(elapsed: Duration, duration: Duration): Float {
    val turned = elapsed.coerceAtLeast(Duration.ZERO)
    val durationMillis = duration.inWholeMilliseconds
    if (durationMillis <= 0L) return 0f
    val cycle = turned.inWholeMilliseconds % durationMillis
    return cycle.toFloat() / durationMillis.toFloat() * SyncSpin.FULL_TURN
}

private object SyncSpin {
    val CYCLE: Duration = 1_200.milliseconds
    const val FULL_TURN = -360f
    const val LABEL = "syncSpin"
    const val ANIMATION = "syncSpinClock"
}
