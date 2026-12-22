package app.excoda.ui.reader.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import app.excoda.ui.theme.ReaderChromeTokens

internal fun actionIconColor(
    enabled: Boolean,
    active: Boolean,
    tint: Color?,
    scheme: ColorScheme,
    activeTint: Color? = null,
    activeColors: ChipActiveColors? = null,
): Color = when {
    active && activeColors != null -> when {
        enabled -> activeColors.content
        else -> activeColors.content.copy(alpha = ReaderChromeTokens.DISABLED_CONTENT_ALPHA)
    }

    !enabled -> scheme.onSurfaceVariant.copy(alpha = ReaderChromeTokens.DISABLED_CONTENT_ALPHA)

    tint != null -> tint

    active && activeTint != null -> activeTint

    active -> scheme.primary

    else -> scheme.onSurfaceVariant
}

internal fun chipBackground(active: Boolean, scheme: ColorScheme): Color = if (active) {
    scheme.primary.copy(alpha = ReaderChromeTokens.CHIP_ACTIVE_BACKGROUND_ALPHA)
} else {
    scheme.onBackground.copy(alpha = ReaderChromeTokens.CHIP_INACTIVE_BACKGROUND_ALPHA)
}

internal fun chipContentColor(enabled: Boolean, active: Boolean, hasClickAction: Boolean, scheme: ColorScheme): Color {
    val base = if (active && hasClickAction) scheme.primary else scheme.onSurfaceVariant
    return if (enabled) base else base.copy(alpha = ReaderChromeTokens.DISABLED_CONTENT_ALPHA)
}

internal fun chipActiveContainerColor(active: Boolean, activeColors: ChipActiveColors?, scheme: ColorScheme): Color =
    when {
        !active -> chipBackground(false, scheme)
        activeColors != null -> activeColors.container
        else -> chipBackground(true, scheme)
    }

internal fun chipActiveContentColor(
    enabled: Boolean,
    active: Boolean,
    activeColors: ChipActiveColors?,
    hasClickAction: Boolean,
    scheme: ColorScheme,
): Color = when {
    active && activeColors != null -> {
        val base = activeColors.content
        if (enabled) base else base.copy(alpha = ReaderChromeTokens.DISABLED_CONTENT_ALPHA)
    }

    else -> chipContentColor(enabled, active, hasClickAction, scheme)
}

@Composable
fun ReaderToolbarAction(item: ReaderToolbarItem.Action, modifier: Modifier = Modifier) {
    val background = if (item.active && item.activeColors != null) {
        Modifier.background(item.activeColors.container, CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(background)
            .size(ReaderChromeTokens.ACTION_SIZE)
            .clip(CircleShape)
            .actionState(item)
            .actionGestures(item),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(item.iconRes),
            contentDescription = item.contentDescription,
            tint = actionIconColor(
                item.enabled,
                item.active,
                item.tint,
                MaterialTheme.colorScheme,
                item.activeTint,
                item.activeColors,
            ),
            modifier = Modifier.size(ReaderChromeTokens.ICON_SIZE),
        )
    }
}

private fun Modifier.actionState(item: ReaderToolbarItem.Action): Modifier {
    val state = item.stateDescription ?: return this
    return semantics { stateDescription = state }
}

private fun Modifier.actionGestures(item: ReaderToolbarItem.Action): Modifier {
    val onLongClick = item.onLongClick
    return if (onLongClick != null) {
        combinedClickable(
            enabled = item.enabled,
            onClick = item.onClick,
            onLongClick = onLongClick,
            role = item.role,
        )
    } else {
        clickable(enabled = item.enabled, onClick = item.onClick, role = item.role)
    }
}

@Composable
fun ReaderToolbarChip(item: ReaderToolbarItem.Chip, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(ReaderChromeTokens.CHIP_HEIGHT)
            .clip(RoundedCornerShape(ReaderChromeTokens.CHIP_SHAPE))
            .background(chipActiveContainerColor(item.active, item.activeColors, MaterialTheme.colorScheme))
            .chipGestures(item)
            .padding(horizontal = ReaderChromeTokens.CHIP_PADDING_HORIZONTAL)
            .semantics(mergeDescendants = true) { contentDescription = item.contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        ChipContentNode(item)
    }
}

private fun Modifier.chipGestures(item: ReaderToolbarItem.Chip): Modifier = when (val gesture = item.gesture) {
    ChipGesture.Readout -> this

    is ChipGesture.Clickable -> {
        val onLongClick = gesture.onLongClick
        if (onLongClick == null) {
            clickable(enabled = item.enabled, onClick = gesture.onClick)
        } else {
            combinedClickable(
                enabled = item.enabled,
                onClick = gesture.onClick,
                onLongClick = onLongClick,
            )
        }
    }
}

@Composable
fun rememberChipTextWidth(reference: String): Dp {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.bodyMedium
    return remember(reference, style, density) {
        with(density) {
            textMeasurer
                .measure(AnnotatedString(reference), style, constraints = Constraints())
                .size
                .width
                .toDp() + ReaderChromeTokens.CHIP_PADDING_HORIZONTAL * 2
        }
    }
}

@Composable
fun rememberPageIndicatorChipWidth(pagesPerRow: Int, pageCount: Int): Dp =
    rememberChipTextWidth(ReaderPageIndicator.widestLabel(pagesPerRow, pageCount))

@Composable
private fun ChipContentNode(item: ReaderToolbarItem.Chip) {
    val tint = chipActiveContentColor(
        enabled = item.enabled,
        active = item.active,
        activeColors = item.activeColors,
        hasClickAction = item.gesture is ChipGesture.Clickable,
        scheme = MaterialTheme.colorScheme,
    )
    when (item.content) {
        is ChipContent.Text -> Text(
            text = item.content.label,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
        )

        is ChipContent.Icon -> Icon(
            painter = painterResource(item.content.iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(ReaderChromeTokens.ICON_SIZE),
        )

        is ChipContent.IconText -> Row(
            horizontalArrangement = Arrangement.spacedBy(ReaderChromeTokens.CHIP_ICON_SPACING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(item.content.iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(ReaderChromeTokens.ICON_SIZE),
            )
            Text(
                text = item.content.label,
                style = MaterialTheme.typography.bodyMedium,
                color = tint,
            )
        }
    }
}
