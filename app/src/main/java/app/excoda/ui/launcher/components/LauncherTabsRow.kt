package app.excoda.ui.launcher.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.settings.LauncherViewportState
import app.excoda.ui.launcher.TabMenuAction
import app.excoda.ui.launcher.TabUi
import app.excoda.ui.reorderMove
import app.excoda.ui.theme.selectedTabPillColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private object TabRowTokens {
    val SETTLE: Duration = 300.milliseconds
}

@Composable
private fun TabRowViewportEffect(
    listState: LazyListState,
    onSettled: (Int, Int) -> Unit,
    onFinal: (Int, Int) -> Unit,
) {
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collectLatest { position ->
            delay(TabRowTokens.SETTLE)
            onSettled(position.first, position.second)
        }
    }
    DisposableEffect(listState) {
        onDispose {
            onFinal(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
    }
}

@Composable
fun LauncherTabsRow(
    tabs: List<TabUi>,
    visibleTabs: List<TabUi>,
    viewport: LauncherViewportState,
    onVisibleTabsChange: (List<TabUi>) -> Unit,
    onAddTab: () -> Unit,
    onSelectTab: (Long) -> Unit,
    onReorderTabsStopped: () -> Unit,
    onTabMenuAction: (tabId: Long, action: TabMenuAction) -> Unit,
    onTabRowPositionChanged: (Int, Int) -> Unit,
    onTabRowPositionFinal: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = viewport.tabRowFirstIndex,
        initialFirstVisibleItemScrollOffset = viewport.tabRowFirstOffset,
    )
    val reorderState = rememberReorderableLazyListState(lazyListState) { from, to ->
        reorderMove(visibleTabs, from.index, to.index)?.let(onVisibleTabsChange)
    }
    TabRowViewportEffect(lazyListState, onTabRowPositionChanged, onTabRowPositionFinal)
    var openMenuTabId by remember { mutableStateOf<Long?>(null) }
    val previousCount = remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(tabs.size) {
        val previous = previousCount.value
        previousCount.value = tabs.size
        if (previous != null && tabs.size > previous && tabs.isNotEmpty()) {
            lazyListState.animateScrollToItem(tabs.lastIndex)
        }
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AddTabAction(onAddTab)
        VerticalDivider(
            modifier = Modifier.height(24.dp),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f),
        )
        LazyRow(
            state = lazyListState,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(visibleTabs, key = { it.id }) { tab ->
                ReorderableItem(
                    state = reorderState,
                    key = tab.id,
                    animateItemModifier = Modifier.animateItem(fadeInSpec = null),
                ) { isDragging ->
                    TabPill(
                        scope = this,
                        tab = tab,
                        isDragging = isDragging,
                        menuOpen = openMenuTabId == tab.id,
                        onSelect = { onSelectTab(tab.id) },
                        onLongPress = { openMenuTabId = tab.id },
                        onDismiss = { openMenuTabId = null },
                        onAction = {
                            openMenuTabId = null
                            onTabMenuAction(tab.id, it)
                        },
                        onDragStopped = { onReorderTabsStopped() },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddTabAction(onAddTab: () -> Unit) {
    Surface(
        onClick = onAddTab,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = stringResource(R.string.launcher_add_tab_cd),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun tabPillColors(selected: Boolean): Pair<Color, Color> {
    if (selected) {
        return selectedTabPillColors()
    }
    return MaterialTheme.colorScheme.surfaceContainerLow to MaterialTheme.colorScheme.primary
}

@Composable
private fun TabPill(
    scope: ReorderableCollectionItemScope,
    tab: TabUi,
    isDragging: Boolean,
    menuOpen: Boolean,
    onSelect: () -> Unit,
    onLongPress: () -> Unit,
    onDismiss: () -> Unit,
    onAction: (TabMenuAction) -> Unit,
    onDragStopped: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val dragHandleLabel = stringResource(R.string.launcher_drag_handle_cd, tab.name)
    val (containerColor, contentColor) = tabPillColors(tab.selected)
    val labelStyle = MaterialTheme.typography.labelLarge.copy(
        fontWeight = if (tab.selected) FontWeight.Bold else FontWeight.Medium,
    )
    Surface(
        modifier = Modifier.height(40.dp),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = if (tab.selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = if (isDragging) 8.dp else 0.dp,
        shadowElevation = if (isDragging) 8.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .combinedClickable(onClick = onSelect, onLongClick = onLongPress)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                modifier = with(scope) {
                    Modifier
                        .size(24.dp)
                        .semantics { contentDescription = dragHandleLabel }
                        .longPressDraggableHandle(onDragStopped = { onDragStopped() })
                },
                onClick = {},
            ) {
                GripDots(color = contentColor.copy(alpha = if (tab.selected) 0.7f else 0.5f))
            }
            Text(
                text = tab.name,
                style = labelStyle,
                color = contentColor,
                maxLines = 1,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .widthIn(min = rememberMinimumLabelWidth(labelStyle)),
            )
        }
        TabDropdownMenu(expanded = menuOpen, onDismiss = onDismiss, onAction = onAction)
    }
}

@Composable
private fun rememberMinimumLabelWidth(style: TextStyle): Dp {
    val reference = stringResource(R.string.launcher_new_tab_name)
    val textMeasurer = rememberTextMeasurer(cacheSize = 8)
    val density = LocalDensity.current
    return remember(reference, style, density) {
        with(density) {
            textMeasurer
                .measure(AnnotatedString(reference), style, constraints = Constraints())
                .size
                .width
                .toDp()
        }
    }
}

@Composable
private fun TabDropdownMenu(expanded: Boolean, onDismiss: () -> Unit, onAction: (TabMenuAction) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.launcher_menu_rename)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_edit), contentDescription = null) },
            onClick = { onAction(TabMenuAction.RENAME) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.launcher_menu_create_copy)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null) },
            onClick = { onAction(TabMenuAction.CREATE_COPY) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.launcher_menu_remove)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
            onClick = { onAction(TabMenuAction.REMOVE) },
        )
    }
}
