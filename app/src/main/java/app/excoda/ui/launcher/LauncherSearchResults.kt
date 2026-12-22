package app.excoda.ui.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.excoda.ui.launcher.components.ScoreCardItem
import app.excoda.ui.theme.selectedTabPillColors
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun LauncherSearchResults(state: LauncherUiState, viewModel: LauncherViewModel, modifier: Modifier) {
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { _, _ -> }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.searchGroups.forEach { group ->
            item(key = "header-${group.tabId}") {
                SearchGroupHeader(group.tabName)
            }
            items(group.cards, key = ScoreCardUi::id) { card ->
                ReorderableItem(
                    state = reorderState,
                    key = card.id,
                ) {
                    ScoreCardItem(
                        scope = this,
                        card = card,
                        selectionActive = false,
                        reorderEnabled = false,
                        onClick = {},
                        onOpen = { viewModel.onCardClick(card.id) },
                        onLongPress = {},
                        onCheck = {},
                        onDragStopped = {},
                        modifier = Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchGroupHeader(name: String) {
    val (containerColor, contentColor) = selectedTabPillColors()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}
