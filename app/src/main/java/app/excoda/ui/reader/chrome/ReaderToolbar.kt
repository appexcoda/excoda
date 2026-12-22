package app.excoda.ui.reader.chrome

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.excoda.ui.theme.ReaderChromeTokens

@Composable
fun ReaderToolbar(slots: List<ReaderToolbarSlot>, id: String, modifier: Modifier = Modifier) {
    key(id) {
        val scroll = remember(id) { ScrollState(0) }
        Row(
            modifier = modifier
                .horizontalScroll(scroll)
                .padding(
                    horizontal = ReaderChromeTokens.ROW_PADDING_HORIZONTAL,
                    vertical = ReaderChromeTokens.ROW_PADDING_VERTICAL,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            slots.forEachIndexed { index, slot ->
                if (
                    index > 0 &&
                    slot !is ReaderToolbarSlot.Divider &&
                    slots[index - 1] !is ReaderToolbarSlot.Divider
                ) {
                    Spacer(Modifier.width(ReaderChromeTokens.ITEM_SPACING))
                }
                when (slot) {
                    is ReaderToolbarSlot.Item -> ReaderToolbarItemNode(slot.item)
                    is ReaderToolbarSlot.Group -> ReaderToolbarItemGroup(slot.items, slot.spacing)
                    is ReaderToolbarSlot.Divider -> ReaderToolbarDivider(slot.startSpacing, slot.endSpacing)
                    is ReaderToolbarSlot.Content -> slot.content()
                }
            }
        }
    }
}

@Composable
private fun ReaderToolbarItemGroup(items: List<ReaderToolbarItem>, spacing: Dp) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item -> ReaderToolbarItemNode(item) }
    }
}

@Composable
private fun ReaderToolbarItemNode(item: ReaderToolbarItem) {
    when (item) {
        is ReaderToolbarItem.Action -> ReaderToolbarAction(item)
        is ReaderToolbarItem.Chip -> ReaderToolbarChip(item)
    }
}

@Composable
private fun ReaderToolbarDivider(startSpacing: Dp, endSpacing: Dp, modifier: Modifier = Modifier) {
    val line = Modifier
        .size(
            width = ReaderChromeTokens.DIVIDER_WIDTH,
            height = ReaderChromeTokens.DIVIDER_HEIGHT,
        )
        .background(MaterialTheme.colorScheme.outlineVariant)
    Box(modifier.padding(start = startSpacing, end = endSpacing).then(line))
}
