package app.excoda.ui.launcher

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.data.files.ScoreMimeTypes
import app.excoda.ui.PendingSnackbarEffect
import app.excoda.ui.SnackbarHostWithClose
import app.excoda.ui.launcher.components.EmptyState
import app.excoda.ui.launcher.components.LauncherSearchRow

@Composable
fun SearchScreen(
    modifier: Modifier = Modifier,
    viewModel: LauncherViewModel = hiltViewModel(LocalActivity.current as ComponentActivity),
    onOpenDocument: (String, String, String?) -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val repairLauncher = rememberLauncherForActivityResult(OpenDocumentWithHint()) { selected ->
        selected?.let { newUri -> viewModel.onRepairLocate(newUri) }
    }
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val focusOnEntry = remember { state.query.isBlank() }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column {
                LauncherSearchRow(
                    query = state.query,
                    onQueryChange = viewModel::onQueryChange,
                    requestFocusWhenBlank = focusOnEntry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                when {
                    state.query.isBlank() -> Box(Modifier.weight(1f))

                    state.searchGroups.isEmpty() -> {
                        EmptyState(
                            text = stringResource(R.string.launcher_empty_no_matches),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    else -> LauncherSearchResults(state, viewModel, Modifier.weight(1f))
                }
            }
            SnackbarHostWithClose(
                snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
    CollectLauncherEvents(
        viewModel,
        null as MutableState<List<ScoreCardUi>>?,
        null as MutableState<List<TabUi>>?,
        onOpenDocument,
        {},
    )
    PendingSnackbarEffect(
        queue = viewModel.snackbars,
        snackbarHostState = snackbarHostState,
        onShown = { viewModel.onSnackbarShown() },
    ) { event -> eventText(context, event) }
    LauncherDialog(state, viewModel, stringResource(R.string.launcher_new_tab_name)) { uri, reason ->
        repairLauncher.launch(ScoreMimeTypes.PICKER_TYPES to initialRepairUri(reason, uri))
    }
}
