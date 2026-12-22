package app.excoda.ui.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.excoda.ui.launcher.components.ScoreCardItem
import app.excoda.ui.reorderMove
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private object ViewportTokens {
    val SETTLE: Duration = 300.milliseconds
}

internal object LauncherCardListTags {
    const val CARD_LIST = "launcherCardList"
}

@Composable
internal fun LauncherCardList(
    tabId: Long,
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    modifier: Modifier,
    visibleCards: List<ScoreCardUi>,
    onVisibleCardsChange: (List<ScoreCardUi>) -> Unit,
    onReorderStopped: () -> Unit,
) {
    val stored = state.cardViewport
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = stored.firstVisibleIndex,
        initialFirstVisibleItemScrollOffset = stored.firstVisibleOffset,
    )

    CardViewportEffects(
        tabId = tabId,
        listState = listState,
        onPositionSettled = viewModel::onCardPositionChanged,
        onPositionFinal = viewModel::onCardPositionFinal,
    )

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        reorderMove(visibleCards, from.index, to.index)?.let(onVisibleCardsChange)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.testTag(LauncherCardListTags.CARD_LIST),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(visibleCards, key = ScoreCardUi::id) { card ->
            ReorderableItem(
                state = reorderState,
                key = card.id,
                animateItemModifier = Modifier.animateItem(fadeInSpec = null),
            ) { isDragging ->
                ScoreCardItem(
                    scope = this,
                    card = card,
                    selectionActive = state.selectionActive,
                    reorderEnabled = true,
                    onClick = { viewModel.onCardCheck(card.id, !card.checked) },
                    onOpen = { viewModel.onCardClick(card.id) },
                    onLongPress = { viewModel.onCardLongPress(card.id) },
                    onCheck = { checked -> viewModel.onCardCheck(card.id, checked) },
                    onDragStopped = { onReorderStopped() },
                    isDragging = isDragging,
                    modifier = Modifier,
                )
            }
        }
    }
}

@Composable
private fun CardViewportEffects(
    tabId: Long,
    listState: LazyListState,
    onPositionSettled: (Long, Int, Int) -> Unit,
    onPositionFinal: (Long, Int, Int) -> Unit,
) {
    LaunchedEffect(listState) {
        snapshotFlow {
            CardPosition(tabId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }.collectLatest { position ->
            delay(ViewportTokens.SETTLE)
            onPositionSettled(position.tabId, position.firstIndex, position.firstOffset)
        }
    }

    DisposableEffect(tabId) {
        onDispose {
            onPositionFinal(
                tabId,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
    }
}
