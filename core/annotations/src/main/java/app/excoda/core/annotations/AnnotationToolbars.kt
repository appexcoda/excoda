package app.excoda.core.annotations

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

@Composable
fun AnnotationToolbar(
    viewModel: AnnotationViewModelContract,
    onClear: () -> Unit,
    clearConfirmText: String,
    clearConfirmButtonLabel: String,
    sizes: List<Float>,
    formatSizeLabel: (Float) -> String,
    sizeBarHeightScale: Float
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        AnnotationColorButton(viewModel)

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))
        AnnotationBrushButton(viewModel)

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))
        AnnotationSizeButton(
            viewModel = viewModel,
            sizes = sizes,
            formatLabel = formatSizeLabel,
            barHeightScale = sizeBarHeightScale
        )

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))
        AnnotationSelectButton(viewModel)

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))
        Box(modifier = Modifier.padding(horizontal = 16.dp).size(40.dp), contentAlignment = Alignment.Center) {
            IconButton(
                onClick = { showClearConfirm = true },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = "Clear",
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))
        Box(modifier = Modifier.padding(horizontal = 16.dp).width(72.dp), contentAlignment = Alignment.Center) {
            TextButton(
                onClick = { viewModel.toggleAnnotationMode() },
                modifier = Modifier.height(40.dp)
            ) {
                Text("Close", color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear annotations") },
            text = { Text(clearConfirmText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClear()
                        showClearConfirm = false
                    }
                ) {
                    Text(clearConfirmButtonLabel, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AnnotationColorButton(viewModel: AnnotationViewModelContract) {
    var showMenu by remember { mutableStateOf(false) }
    val colors = listOf(0xFFF8E16C, 0xFFA5D6A7, 0xFF80DEEA, 0xFF9FA8DA, 0xFFF8BBD0, 0xFFCE93D8)

    Box {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .height(40.dp)
                .clickable { showMenu = !showMenu },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Color", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(Color(viewModel.strokeColor), RoundedCornerShape(4.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            )
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            offset = DpOffset(0.dp, (-8).dp)
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                colors.forEach { colorVal ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(colorVal), RoundedCornerShape(4.dp))
                            .clickable {
                                viewModel.updateStrokeColor(colorVal.toInt())
                                showMenu = false
                            }
                    )
                }
            }
        }
    }
}

@Composable
fun AnnotationBrushButton(viewModel: AnnotationViewModelContract) {
    var showMenu by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .height(40.dp)
                .clickable { showMenu = !showMenu },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (viewModel.currentTool == ToolType.PEN) Icons.Rounded.Edit else Icons.Rounded.BorderColor,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (viewModel.currentTool == ToolType.PEN) "Pencil" else "Marker",
                style = MaterialTheme.typography.labelLarge
            )
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            offset = DpOffset(0.dp, (-8).dp)
        ) {
            Column(modifier = Modifier.padding(4.dp)) {
                DropdownItem(text = "Pencil", icon = Icons.Rounded.Edit) {
                    viewModel.updateTool(ToolType.PEN)
                    showMenu = false
                }
                DropdownItem(text = "Marker", icon = Icons.Rounded.BorderColor) {
                    viewModel.updateTool(ToolType.HIGHLIGHTER)
                    showMenu = false
                }
            }
        }
    }
}

@Composable
fun DropdownItem(text: String, icon: ImageVector, isActive: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .background(if (isActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            icon,
            null,
            modifier = Modifier.size(20.dp),
            tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun AnnotationSizeButton(
    viewModel: AnnotationViewModelContract,
    sizes: List<Float>,
    formatLabel: (Float) -> String,
    barHeightScale: Float
) {
    var showMenu by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .height(40.dp)
                .clickable { showMenu = !showMenu },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Size", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(32.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(2.dp))
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = formatLabel(viewModel.strokeWidth),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            offset = DpOffset(0.dp, (-8).dp)
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                sizes.forEach { width ->
                    Box(
                        modifier = Modifier
                            .width(60.dp)
                            .height(32.dp)
                            .clickable {
                                viewModel.updateStrokeWidth(width)
                                showMenu = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height((width * barHeightScale).dp.coerceAtLeast(1.dp))
                                .background(
                                    if (viewModel.strokeWidth == width) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    CircleShape
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnnotationSelectButton(viewModel: AnnotationViewModelContract) {
    val isSelectMode = viewModel.isSelectMode

    Box(modifier = Modifier.padding(horizontal = 16.dp).size(40.dp), contentAlignment = Alignment.Center) {
        IconButton(
            onClick = { viewModel.toggleSelectMode() },
            modifier = Modifier.size(40.dp),
            colors = if (isSelectMode)
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                else IconButtonDefaults.iconButtonColors()
        ) {
            Icon(
                imageVector = Icons.Rounded.AdsClick,
                contentDescription = "Select tool",
                modifier = Modifier.size(24.dp)
            )
        }
    }
}