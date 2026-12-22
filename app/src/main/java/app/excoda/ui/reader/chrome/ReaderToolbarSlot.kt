package app.excoda.ui.reader.chrome

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import app.excoda.ui.theme.ReaderChromeTokens

sealed interface ReaderToolbarSlot {
    data class Item(val item: ReaderToolbarItem) : ReaderToolbarSlot

    data class Group(val items: List<ReaderToolbarItem>, val spacing: Dp = ReaderChromeTokens.ITEM_SPACING) :
        ReaderToolbarSlot

    data class Divider(val startSpacing: Dp = ReaderChromeTokens.DIVIDER_SPACING, val endSpacing: Dp = startSpacing) :
        ReaderToolbarSlot

    data class Content(val content: @Composable () -> Unit) : ReaderToolbarSlot
}

sealed interface ReaderToolbarItem {
    val contentDescription: String

    data class Action(
        override val contentDescription: String,
        val iconRes: Int,
        val enabled: Boolean = true,
        val active: Boolean = false,
        val tint: Color? = null,
        val activeTint: Color? = null,
        val activeColors: ChipActiveColors? = null,
        val stateDescription: String? = null,
        val role: Role? = null,
        val onClick: () -> Unit,
        val onLongClick: (() -> Unit)? = null,
    ) : ReaderToolbarItem

    data class Chip(
        override val contentDescription: String,
        val content: ChipContent,
        val enabled: Boolean = true,
        val active: Boolean = false,
        val activeColors: ChipActiveColors? = null,
        val gesture: ChipGesture,
    ) : ReaderToolbarItem
}

data class ChipActiveColors(val container: Color, val content: Color) {
    constructor(colors: Pair<Color, Color>) : this(colors.first, colors.second)
}

sealed interface ChipGesture {
    data object Readout : ChipGesture

    data class Clickable(val onClick: () -> Unit, val onLongClick: (() -> Unit)? = null) : ChipGesture
}

sealed interface ChipContent {
    data class Text(val label: String) : ChipContent

    data class Icon(val iconRes: Int) : ChipContent

    data class IconText(val iconRes: Int, val label: String) : ChipContent
}
