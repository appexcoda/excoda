package app.excoda.ui.registra

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.registra.FileResult
import kotlinx.coroutines.flow.drop

private object SearchLayout {
    val FIELD_GAP = 10.dp
    val ROW_GAP = 6.dp
    val SCREEN_PADDING = 16.dp
    val RESULT_TITLE = 16.dp
    val CARD_GAP = 8.dp
    val CARD_PADDING_HORIZONTAL = 12.dp
    val CARD_PADDING_VERTICAL = 10.dp
    val CARD_SHAPE = RoundedCornerShape(12.dp)
}

@Composable
fun RegistraSearchTab(
    state: RegistraUiState,
    viewModel: RegistraViewModel,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(SearchLayout.SCREEN_PADDING)) {
        SearchField(
            label = stringResource(R.string.registra_filter_text),
            value = state.searchText,
            onChange = viewModel::onSearchTextChange,
        )
        SearchField(
            label = stringResource(R.string.registra_filter_artist),
            value = state.searchArtist,
            onChange = viewModel::onSearchArtistChange,
        )
        SearchField(
            label = stringResource(R.string.registra_filter_title),
            value = state.searchTitle,
            onChange = viewModel::onSearchTitleChange,
        )
        FileTypeDropdown(state.searchFileType, viewModel::onSearchFileTypeChange)
        SearchButton(state, viewModel)
        state.searchFailure?.takeIf { state.certificate == null }?.let { failure ->
            Text(
                text = failureText(LocalContext.current, failure.reason, failure.detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        ResultsList(state, viewModel, listState, Modifier.weight(1f))
    }
}

@Composable
private fun SearchField(label: String, value: String, onChange: (String) -> Unit) {
    val fieldState = rememberTextFieldState(value)
    var lastSent by remember(fieldState) { mutableStateOf(fieldState.text.toString()) }
    val latestOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { text ->
                lastSent = text
                latestOnChange(text)
            }
    }
    LaunchedEffect(value) {
        if (value != lastSent && fieldState.text.toString() != value) {
            fieldState.setTextAndPlaceCursorAtEnd(value)
        }
    }
    OutlinedTextField(
        state = fieldState,
        label = { Text(label) },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
        ),
        modifier = Modifier.fillMaxWidth().padding(bottom = SearchLayout.FIELD_GAP),
    )
}

@Composable
private fun FileTypeDropdown(selected: String?, onChange: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(
        null to stringResource(R.string.registra_type_all),
        "gp" to stringResource(R.string.registra_type_gp),
        "pdf" to stringResource(R.string.registra_type_pdf),
        "mscz" to stringResource(R.string.registra_type_mscz),
        "musicxml" to stringResource(R.string.registra_type_musicxml),
    )
    val label = options.firstOrNull { it.first == selected }?.second ?: options.first().second
    val displayState = rememberTextFieldState(label)
    LaunchedEffect(label) {
        displayState.setTextAndPlaceCursorAtEnd(label)
    }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            state = displayState,
            readOnly = true,
            label = { Text(stringResource(R.string.registra_filter_type)) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        expanded = false
                        onChange(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchButton(state: RegistraUiState, viewModel: RegistraViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = SearchLayout.FIELD_GAP),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = viewModel::search,
            enabled = !state.isSearching || state.isRequestingPage,
            modifier = Modifier.testTag("registraSearchButton"),
        ) {
            Text(text = stringResource(R.string.registra_search_button))
        }
    }
}

@Composable
private fun ResultsList(
    state: RegistraUiState,
    viewModel: RegistraViewModel,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        val showEmptyClaim = state.hasSearched &&
            state.results.isEmpty() &&
            !state.isSearching &&
            state.searchFailure == null
        if (showEmptyClaim) {
            Text(
                text = stringResource(R.string.registra_no_results),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = SearchLayout.RESULT_TITLE),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(SearchLayout.CARD_GAP),
        ) {
            itemsIndexed(state.results) { index, file ->
                ResultRow(file) { viewModel.onResultTap(file) }
            }
        }
        if (state.totalPages > 1) {
            PaginationRow(state, viewModel)
        }
    }
}

@Composable
private fun ResultRow(file: FileResult, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = SearchLayout.CARD_SHAPE,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = SearchLayout.CARD_PADDING_HORIZONTAL,
                vertical = SearchLayout.CARD_PADDING_VERTICAL,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = file.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (file.isUploaded) {
                    AssistChip(
                        onClick = {},
                        label = { Text(stringResource(R.string.registra_uploaded_chip)) },
                        modifier = Modifier.padding(start = SearchLayout.ROW_GAP),
                    )
                }
            }
            val line = listOfNotNull(file.artist?.takeIf { it.isNotBlank() }, file.title?.takeIf { it.isNotBlank() })
                .joinToString(" - ")
            if (line.isNotBlank()) {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val extra = listOfNotNull(file.subTitle?.takeIf { it.isNotBlank() }, file.album?.takeIf { it.isNotBlank() })
                .joinToString(" • ")
            if (extra.isNotBlank()) {
                Text(
                    text = extra,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PaginationRow(state: RegistraUiState, viewModel: RegistraViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = SearchLayout.ROW_GAP),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { viewModel.searchPage(state.page - 1) },
            enabled = state.page > 1 && !state.isSearching,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_keyboard_arrow_left),
                contentDescription = stringResource(R.string.registra_prev_page_cd),
            )
        }
        Text(
            text = stringResource(R.string.registra_page_of, state.page, state.totalPages),
            style = MaterialTheme.typography.labelMedium,
        )
        IconButton(
            onClick = { viewModel.searchPage(state.page + 1) },
            enabled = state.page < state.totalPages && !state.isSearching,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_keyboard_arrow_right),
                contentDescription = stringResource(R.string.registra_next_page_cd),
            )
        }
    }
}
