package app.excoda.features.alphatab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.LabelOff
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.ModeEdit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun AlphaTabMainToolbar(
    currentPage: Int,
    totalPages: Int,
    isPlaying: Boolean,
    playbackSpeed: Double,
    onPlaybackSpeedChange: (Double) -> Unit,
    isLoopActive: Boolean,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onGoToPage: () -> Unit,
    onPlayPause: () -> Unit,
    onToggleLoop: () -> Unit,
    onShowSettings: () -> Unit,
    isGesturesEnabled: Boolean,
    onToggleGestures: () -> Unit,
    onAnnotate: () -> Unit,
    showAnnotations: Boolean,
    onToggleAnnotationVisibility: () -> Unit,
    onStripAllAnnotations: () -> Unit,
    onHide: () -> Unit
) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {

        IconButton(
            onClick = onPreviousPage,
            enabled = !isPlaying,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous page")
        }

        Box(
            modifier = Modifier
                .width(80.dp)
                .clickable(enabled = !isPlaying) { onGoToPage() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$currentPage / $totalPages",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        IconButton(
            onClick = onNextPage,
            enabled = !isPlaying,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next page")
        }


        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = onPlayPause,
            modifier = Modifier.padding(horizontal = 8.dp).size(40.dp)
        ) {
            Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPlaying) "Pause" else "Play")
        }

        var showSpeedMenu by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(48.dp)
                .height(40.dp)
                .clickable { showSpeedMenu = true },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${(playbackSpeed * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (playbackSpeed != 1.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )

            DropdownMenu(
                expanded = showSpeedMenu,
                onDismissRequest = { showSpeedMenu = false }
            ) {
                listOf(0.25, 0.5, 0.75, 1.0).forEach { speed ->
                    DropdownMenuItem(
                        text = { Text("${(speed * 100).toInt()}%") },
                        onClick = {
                            onPlaybackSpeedChange(speed)
                            showSpeedMenu = false
                        },
                        trailingIcon = {
                            if (playbackSpeed == speed) {
                                Text("✓", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleLoop,
            modifier = Modifier.padding(horizontal = 8.dp).size(40.dp)
        ) {
            Icon(
                Icons.Rounded.Loop,
                "Loop",
                tint = if (isLoopActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = onAnnotate,
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp)
        ) {
            Icon(Icons.Rounded.ModeEdit, "Annotate")
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = onToggleAnnotationVisibility,
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp)
        ) {
            Icon(
                imageVector = if (showAnnotations) Icons.AutoMirrored.Rounded.Label else Icons.AutoMirrored.Rounded.LabelOff,
                contentDescription = "Toggle annotations"
            )
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = onShowSettings,
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp)
        ) {
            Icon(Icons.Rounded.Menu, "Style settings")
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = onToggleGestures,
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp),
            colors = if (isGesturesEnabled) {
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                IconButtonDefaults.iconButtonColors()
            }
        ) {
            Icon(Icons.Rounded.Camera, "Gestures")
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = onStripAllAnnotations,
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp)
        ) {
            Icon(Icons.Rounded.DeleteSweep, "Strip all annotations")
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = onHide,
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp)
        ) {
            Icon(Icons.Rounded.ArrowCircleDown, "Hide toolbar")
        }
    }
}