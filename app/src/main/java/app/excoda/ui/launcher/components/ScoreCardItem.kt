package app.excoda.ui.launcher.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.ui.launcher.BadgeUi
import app.excoda.ui.launcher.ScoreCardUi
import app.excoda.ui.theme.BadgeGp
import app.excoda.ui.theme.BadgeGp3
import app.excoda.ui.theme.BadgeGp3Container
import app.excoda.ui.theme.BadgeGp4
import app.excoda.ui.theme.BadgeGp4Container
import app.excoda.ui.theme.BadgeGp5
import app.excoda.ui.theme.BadgeGp5Container
import app.excoda.ui.theme.BadgeGpContainer
import app.excoda.ui.theme.BadgeGpx
import app.excoda.ui.theme.BadgeGpxContainer
import app.excoda.ui.theme.BadgeMscz
import app.excoda.ui.theme.BadgeMsczContainer
import app.excoda.ui.theme.BadgeMusicxml
import app.excoda.ui.theme.BadgeMusicxmlContainer
import app.excoda.ui.theme.BadgePdf
import app.excoda.ui.theme.BadgePdfContainer
import app.excoda.ui.theme.BadgeXml
import app.excoda.ui.theme.BadgeXmlContainer
import sh.calvin.reorderable.ReorderableCollectionItemScope

@Composable
fun ScoreCardItem(
    scope: ReorderableCollectionItemScope,
    card: ScoreCardUi,
    selectionActive: Boolean,
    reorderEnabled: Boolean,
    onClick: () -> Unit,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onCheck: (Boolean) -> Unit,
    onDragStopped: () -> Unit,
    modifier: Modifier = Modifier,
    isDragging: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    val dragHandleLabel = stringResource(R.string.launcher_drag_handle_cd, card.name)
    val lastOpenedTint = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
    val elevation by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 2.dp,
        label = "scoreCardElevation",
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
        shadowElevation = elevation,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .clip(shape)
                .background(if (card.lastOpened) lastOpenedTint else Color.Transparent)
                .combinedClickable(
                    onClick = { if (selectionActive) onClick() else onOpen() },
                    onLongClick = onLongPress,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DragHandle(
                scope = scope,
                dragHandleLabel = dragHandleLabel,
                reorderEnabled = reorderEnabled,
                onDragStopped = onDragStopped,
            )
            Text(
                text = card.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            card.badge?.let { ScoreBadge(it) }
            Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                when {
                    card.opening -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )

                    selectionActive -> Checkbox(checked = card.checked, onCheckedChange = onCheck)
                }
            }
        }
    }
}

@Composable
private fun DragHandle(
    scope: ReorderableCollectionItemScope,
    dragHandleLabel: String,
    reorderEnabled: Boolean,
    onDragStopped: () -> Unit,
) {
    IconButton(
        modifier = with(scope) {
            val handle = Modifier
                .size(24.dp)
                .semantics { contentDescription = dragHandleLabel }
            if (reorderEnabled) {
                handle.draggableHandle(onDragStopped = { onDragStopped() })
            } else {
                handle
            }
        },
        onClick = {},
    ) {
        GripDots()
    }
}

@Composable
private fun ScoreBadge(badge: BadgeUi) {
    val (background, foreground) = when (badge) {
        BadgeUi.PDF -> BadgePdfContainer to BadgePdf
        BadgeUi.GP -> BadgeGpContainer to BadgeGp
        BadgeUi.GP3 -> BadgeGp3Container to BadgeGp3
        BadgeUi.GP4 -> BadgeGp4Container to BadgeGp4
        BadgeUi.GP5 -> BadgeGp5Container to BadgeGp5
        BadgeUi.GPX -> BadgeGpxContainer to BadgeGpx
        BadgeUi.MSCZ -> BadgeMsczContainer to BadgeMscz
        BadgeUi.MUSICXML -> BadgeMusicxmlContainer to BadgeMusicxml
        BadgeUi.XML -> BadgeXmlContainer to BadgeXml
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = background.compositeOver(MaterialTheme.colorScheme.surface),
        contentColor = foreground,
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 52.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = badge.label,
                style = MaterialTheme.typography.labelMedium,
                color = foreground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
