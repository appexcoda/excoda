package app.excoda.features.pdf

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.ModeEdit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun MainToolbar(
    viewModel: PdfReaderViewModel,
    spreadCount: Int,
    pagerState: androidx.compose.foundation.pager.PagerState,
    scope: kotlinx.coroutines.CoroutineScope,
    onShowZoomDialog: () -> Unit,
    onShowGoToPageDialog: () -> Unit,
    onToggleGestures: () -> Unit,
    isGesturesEnabled: Boolean,
    onStripAnnotations: () -> Unit,
    onHide: () -> Unit
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Row(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(0.dp)
    ) {
        IconButton(
            onClick = { scope.launch { pagerState.scrollToPage(0) } },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.Rounded.FirstPage, "First page")
        }
        IconButton(
            onClick = {
                if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.scrollToPage(pagerState.currentPage - 1) }
                }
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous page")
        }

        val displayPage = if (isLandscape) {
            val first = pagerState.currentPage * 2 + 1
            val second = (pagerState.currentPage * 2 + 2).coerceAtMost(viewModel.pageCount)
            if (first == second) "$first" else "$first-$second"
        } else {
            "${pagerState.currentPage + 1}"
        }

        Box(
            modifier = Modifier
                .width(if (isLandscape) 110.dp else 80.dp)
                .clickable { onShowGoToPageDialog() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$displayPage / ${viewModel.pageCount}",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        IconButton(
            onClick = {
                if (pagerState.currentPage < spreadCount - 1) {
                    scope.launch { pagerState.scrollToPage(pagerState.currentPage + 1) }
                }
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next page")
        }
        IconButton(
            onClick = {
                if (spreadCount > 0) {
                    scope.launch { pagerState.scrollToPage(spreadCount - 1) }
                }
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.LastPage, "Last page")
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = { viewModel.zoomOut() },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.Rounded.Remove, "Zoom out")
        }

        Box(
            modifier = Modifier
                .width(90.dp)
                .clickable { onShowZoomDialog() }
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val zoomLabel = if (viewModel.manualScale != null) {
                "${(viewModel.manualScale!! * 100).toInt()}%"
            } else {
                viewModel.currentZoomMode.label
            }

            Text(
                text = zoomLabel,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
        }

        IconButton(
            onClick = { viewModel.zoomIn() },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.Rounded.Add, "Zoom in")
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = { viewModel.toggleAnnotationMode() },
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp)
        ) {
            Icon(Icons.Rounded.ModeEdit, "Annotate")
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))

        IconButton(
            onClick = { viewModel.toggleAnnotationVisibility() },
            modifier = Modifier.padding(horizontal = 16.dp).size(40.dp)
        ) {
            Icon(
                imageVector = if (viewModel.showAnnotations) Icons.AutoMirrored.Rounded.Label else Icons.AutoMirrored.Rounded.LabelOff,
                contentDescription = "Toggle annotations"
            )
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
            onClick = onStripAnnotations,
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