package app.excoda.ui.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.data.files.ScoreMimeTypes
import app.excoda.ui.PendingSnackbarEffect
import app.excoda.ui.SnackbarHostWithClose
import app.excoda.ui.launcher.components.ConfirmTabDialog
import app.excoda.ui.launcher.components.CopyScoresDialog
import app.excoda.ui.launcher.components.EmptyState
import app.excoda.ui.launcher.components.LauncherBottomBar
import app.excoda.ui.launcher.components.LauncherSearchEntry
import app.excoda.ui.launcher.components.LauncherSplash
import app.excoda.ui.launcher.components.LauncherTabsRow
import app.excoda.ui.launcher.components.MoveScoresDialog
import app.excoda.ui.launcher.components.PermissionRepairDialog
import app.excoda.ui.launcher.components.RemoveScoresDialog
import app.excoda.ui.launcher.components.RenameTabDialog
import app.excoda.ui.launcher.components.ScoreInfoDialog
import app.excoda.ui.launcher.components.SelectionToolbar
import app.excoda.ui.launcher.components.SyncConfirmDialog
import app.excoda.ui.registra.failureText

@Composable
fun LauncherScreen(
    modifier: Modifier = Modifier,
    viewModel: LauncherViewModel = hiltViewModel(LocalActivity.current as ComponentActivity),
    onOpenDocument: (String, String, String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRegistra: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val splashFloorDone = viewModel.splashFloor.done.collectAsStateWithLifecycle().value
    val newTabName = stringResource(R.string.launcher_new_tab_name)
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val visibleCards = rememberOrderMirror(state.cards)
    val visibleTabs = rememberOrderMirror(state.tabs)
    val pickers = rememberScorePickers(viewModel)
    val repairLauncher = rememberLauncherForActivityResult(OpenDocumentWithHint()) { selected ->
        selected?.let { newUri -> viewModel.onRepairLocate(newUri) }
    }
    CollectLauncherEvents(
        viewModel,
        visibleCards,
        visibleTabs,
        onOpenDocument,
        onOpenRegistra,
    )
    PendingSnackbarEffect(
        queue = viewModel.snackbars,
        snackbarHostState = snackbarHostState,
        onShown = { viewModel.onSnackbarShown() },
    ) { event -> eventText(context, event) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPause() }
    LaunchedEffect(Unit) { viewModel.splashFloor.onLauncherComposed() }
    LaunchedEffect(Unit) { viewModel.ensureDefaultTab(newTabName) }

    LauncherScreenContent(
        modifier = modifier,
        state = state,
        splashFloorDone = splashFloorDone,
        newTabName = newTabName,
        context = context,
        snackbarHostState = snackbarHostState,
        visibleCardsState = visibleCards,
        visibleTabsState = visibleTabs,
        viewModel = viewModel,
        onOpenSettings = onOpenSettings,
        onOpenSearch = {
            viewModel.onExitSelection()
            onOpenSearch()
        },
        pickers = pickers,
    )

    LauncherDialog(state, viewModel, newTabName) { uri, reason ->
        repairLauncher.launch(ScoreMimeTypes.PICKER_TYPES to initialRepairUri(reason, uri))
    }
}

internal fun initialRepairUri(reason: RepairReason, uri: String): Uri? =
    if (reason == RepairReason.FILE_GONE) null else uri.toUri()

@Composable
private fun <T> rememberOrderMirror(persisted: List<T>): MutableState<List<T>> {
    val mirror = remember { mutableStateOf(persisted) }
    val mirrored = remember { mutableStateOf(persisted) }
    if (mirrored.value != persisted) {
        mirrored.value = persisted
        mirror.value = persisted
    }
    return mirror
}

@Composable
private fun LauncherScreenContent(
    modifier: Modifier,
    state: LauncherUiState,
    splashFloorDone: Boolean,
    newTabName: String,
    context: Context,
    snackbarHostState: SnackbarHostState,
    visibleCardsState: MutableState<List<ScoreCardUi>>,
    visibleTabsState: MutableState<List<TabUi>>,
    viewModel: LauncherViewModel,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    pickers: ScorePickers,
) {
    val visibleCardsList by visibleCardsState
    val visibleTabsList by visibleTabsState
    val density = LocalDensity.current
    val barHeightPx = remember { mutableIntStateOf(0) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (!state.ready || !splashFloorDone) {
                LauncherSplash()
            } else {
                Column {
                    LauncherHeader(
                        state = state,
                        visibleTabs = visibleTabsList,
                        onVisibleTabsChange = { visibleTabsState.value = it },
                        onReorderTabsStopped = {
                            viewModel.onReorderTabs(visibleTabsList.map(TabUi::id))
                        },
                        onAddTab = { viewModel.onAddTab(newTabName) },
                        onSelectTab = viewModel::onSelectTab,
                        onTabMenuAction = { tabId, action ->
                            viewModel.onTabMenuAction(tabId, action, newTabName)
                        },
                        viewModel = viewModel,
                        onOpenSearch = onOpenSearch,
                    )
                    LauncherCards(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f),
                        context = context,
                        visibleCards = visibleCardsList,
                        onVisibleCardsChange = { visibleCardsState.value = it },
                        onReorderStopped = {
                            viewModel.onReorderCards(visibleCardsList.map(ScoreCardUi::id))
                        },
                    )
                    LauncherActionBar(
                        state = state,
                        onAddScores = pickers.addScores,
                        onOpenFile = pickers.openFile,
                        onOpenSettings = onOpenSettings,
                        viewModel = viewModel,
                        modifier = Modifier.onSizeChanged { barHeightPx.intValue = it.height },
                    )
                }
            }
            SnackbarHostWithClose(
                snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = with(density) { barHeightPx.intValue.toDp() }),
            )
        }
    }
}

@Composable
internal fun CollectLauncherEvents(
    viewModel: LauncherViewModel,
    visibleCardsState: MutableState<List<ScoreCardUi>>?,
    visibleTabsState: MutableState<List<TabUi>>?,
    onOpenDocument: (String, String, String?) -> Unit,
    onOpenRegistra: () -> Unit,
) {
    val currentOnOpenDocument by rememberUpdatedState(onOpenDocument)
    val currentOnOpenRegistra by rememberUpdatedState(onOpenRegistra)
    LaunchedEffect(viewModel, visibleCardsState, visibleTabsState) {
        viewModel.events.collect { event ->
            when (event) {
                is LauncherEvent.OpenDocument -> currentOnOpenDocument(event.uri, event.extension, event.source)

                is LauncherEvent.OpenRegistra -> currentOnOpenRegistra()

                is LauncherEvent.CardReorderFailed ->
                    visibleCardsState?.let { it.value = viewModel.uiState.value.cards }

                is LauncherEvent.TabReorderFailed ->
                    visibleTabsState?.let { it.value = viewModel.uiState.value.tabs }
            }
        }
    }
}

@Composable
private fun LauncherActionBar(
    state: LauncherUiState,
    onAddScores: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LauncherViewModel,
    modifier: Modifier = Modifier,
) {
    if (state.selectionActive) {
        SelectionToolbar(
            selectedCount = state.selectedCount,
            infoEnabled = state.selectedCount == 1,
            onMove = viewModel::onMoveRequest,
            onCopy = viewModel::onCopyRequest,
            onRemove = viewModel::onRemoveRequest,
            onInfo = viewModel::onInfoRequest,
            onExitSelection = viewModel::onExitSelection,
            modifier = modifier,
        )
    } else {
        LauncherBottomBar(
            onAddScores = onAddScores,
            onOpenFile = onOpenFile,
            onSync = viewModel::onSyncClick,
            onRegistra = viewModel::onRegistraClick,
            onSettings = onOpenSettings,
            syncRunning = state.syncRunning,
            modifier = modifier,
        )
    }
}

@Composable
private fun LauncherHeader(
    state: LauncherUiState,
    visibleTabs: List<TabUi>,
    onVisibleTabsChange: (List<TabUi>) -> Unit,
    onReorderTabsStopped: () -> Unit,
    onOpenSearch: () -> Unit,
    onAddTab: () -> Unit,
    onSelectTab: (Long) -> Unit,
    onTabMenuAction: (tabId: Long, action: TabMenuAction) -> Unit,
    viewModel: LauncherViewModel,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LauncherSearchEntry(onOpenSearch = onOpenSearch)
            LauncherTabsRow(
                tabs = state.tabs,
                visibleTabs = visibleTabs,
                viewport = state.viewport,
                onVisibleTabsChange = onVisibleTabsChange,
                onAddTab = onAddTab,
                onSelectTab = onSelectTab,
                onReorderTabsStopped = onReorderTabsStopped,
                onTabMenuAction = onTabMenuAction,
                onTabRowPositionChanged = viewModel::onTabRowPositionChanged,
                onTabRowPositionFinal = viewModel::onTabRowPositionFinal,
            )
        }
    }
}

@Composable
private fun LauncherCards(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    modifier: Modifier,
    context: Context,
    visibleCards: List<ScoreCardUi>,
    onVisibleCardsChange: (List<ScoreCardUi>) -> Unit,
    onReorderStopped: () -> Unit,
) {
    val selectedTabId = state.tabs.firstOrNull { it.selected }?.id
    when {
        state.tabsLoading -> Box(modifier)

        state.tabs.isEmpty() -> EmptyState(stringResource(R.string.launcher_empty_no_tabs), modifier)

        state.cards.isEmpty() && state.cardsLoading -> Box(modifier)

        selectedTabId == null -> Box(modifier)

        state.cards.isEmpty() -> {
            val homeUrl = stringResource(R.string.launcher_home_url)
            EmptyState(
                text = stringResource(R.string.launcher_empty_no_scores),
                modifier = modifier,
                linkText = homeUrl,
                onLinkClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, homeUrl.toUri())) }
                },
            )
        }

        else -> key(selectedTabId) {
            LauncherCardList(
                tabId = selectedTabId,
                state = state,
                viewModel = viewModel,
                modifier = modifier,
                visibleCards = visibleCards,
                onVisibleCardsChange = onVisibleCardsChange,
                onReorderStopped = onReorderStopped,
            )
        }
    }
}

@Composable
internal fun LauncherDialog(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    defaultTabName: String,
    onRepairLocate: (String, RepairReason) -> Unit,
) {
    val selectedTabName = state.tabs.firstOrNull { it.selected }?.name.orEmpty()
    when (val dialog = state.dialog) {
        DialogUi.None -> Unit

        is DialogUi.PermissionRepair -> PermissionRepairDialog(
            fileName = dialog.name,
            reason = dialog.reason,
            onLocate = { onRepairLocate(dialog.uri, dialog.reason) },
            onDismiss = { viewModel.clearPendingPermission() },
        )

        is DialogUi.RenameTab -> LauncherTabDialog(dialog, defaultTabName, viewModel)

        is DialogUi.ConfirmCopy -> LauncherTabDialog(dialog, defaultTabName, viewModel)

        is DialogUi.ConfirmRemove -> LauncherTabDialog(dialog, defaultTabName, viewModel)

        is DialogUi.MoveScores -> MoveScoresDialog(
            tabs = state.tabs,
            targetTabId = dialog.targetTabId,
            onTargetChange = viewModel::onTransferTargetChange,
            onConfirm = viewModel::onMoveConfirmed,
            onDismiss = viewModel::onDismissDialog,
        )

        is DialogUi.CopyScores -> CopyScoresDialog(
            tabs = state.tabs,
            targetTabId = dialog.targetTabId,
            onTargetChange = viewModel::onTransferTargetChange,
            onConfirm = viewModel::onCopyConfirmed,
            onDismiss = viewModel::onDismissDialog,
        )

        is DialogUi.RemoveScores -> RemoveScoresDialog(
            count = dialog.count,
            tabName = selectedTabName,
            onConfirm = viewModel::onRemoveConfirmed,
            onDismiss = viewModel::onDismissDialog,
        )

        is DialogUi.ScoreInfo -> ScoreInfoDialog(
            fullName = dialog.fullName,
            onDismiss = viewModel::onDismissDialog,
        )

        DialogUi.ConfirmSync -> SyncConfirmDialog(
            onConfirm = viewModel::onSyncConfirmed,
            onDismiss = viewModel::onSyncDismissed,
        )
    }
}

@Composable
private fun LauncherTabDialog(dialog: DialogUi, defaultTabName: String, viewModel: LauncherViewModel) {
    when (dialog) {
        is DialogUi.RenameTab -> RenameTabDialog(
            currentName = dialog.currentName,
            defaultName = defaultTabName,
            draft = dialog.draft,
            onDraftChange = viewModel::onRenameDraftChange,
            onConfirm = viewModel::onRenameConfirmed,
            onDismiss = viewModel::onDismissDialog,
        )

        is DialogUi.ConfirmCopy -> {
            val copyName = stringResource(R.string.launcher_copy_tab_name, dialog.name)
            ConfirmTabDialog(
                message = stringResource(R.string.launcher_copy_confirm, dialog.name),
                confirmLabel = stringResource(R.string.launcher_copy_tab_button),
                onConfirm = { viewModel.onTabDialogConfirm(copyName) },
                onDismiss = viewModel::onDismissDialog,
            )
        }

        is DialogUi.ConfirmRemove -> ConfirmTabDialog(
            message = stringResource(R.string.launcher_remove_confirm, dialog.name),
            confirmLabel = stringResource(R.string.launcher_remove_tab_button),
            onConfirm = { viewModel.onTabDialogConfirm(defaultTabName = defaultTabName) },
            onDismiss = viewModel::onDismissDialog,
        )

        else -> Unit
    }
}

private val PICK_SCORES = ActivityResultContracts.OpenMultipleDocuments()
private val PICK_ONE_FILE = ActivityResultContracts.OpenDocument()

internal class OpenDocumentWithHint : ActivityResultContract<Pair<Array<String>, Uri?>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<Array<String>, Uri?>): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, input.first)
            .apply { input.second?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, it) } }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (intent == null || resultCode != android.app.Activity.RESULT_OK) null else intent.data
}

private class ScorePickers(val addScores: () -> Unit, val openFile: () -> Unit)

@Composable
private fun rememberScorePickers(viewModel: LauncherViewModel): ScorePickers {
    val addLauncher = rememberLauncherForActivityResult(PICK_SCORES) { uris ->
        if (uris.isNotEmpty()) viewModel.onScoresPicked(uris)
    }
    val openLauncher = rememberLauncherForActivityResult(PICK_ONE_FILE) { uri ->
        uri?.let(viewModel::onOpenFilePicked)
    }
    return ScorePickers(
        addScores = { addLauncher.launch(ScoreMimeTypes.PICKER_TYPES) },
        openFile = { openLauncher.launch(ScoreMimeTypes.PICKER_TYPES) },
    )
}

internal fun eventText(context: Context, event: LauncherSnackbar): String = when (event) {
    LauncherSnackbar.OperationFailed -> context.getString(R.string.launcher_operation_failed)

    LauncherSnackbar.SyncFailed -> context.getString(R.string.launcher_sync_failed)

    LauncherSnackbar.SyncLocalNetworkNotGranted ->
        context.getString(R.string.launcher_sync_local_network_not_granted)

    LauncherSnackbar.SyncSucceeded -> context.getString(R.string.launcher_sync_finished)

    LauncherSnackbar.RegistraNotConfigured -> context.getString(R.string.launcher_registra_not_configured)

    LauncherSnackbar.SyncNotConfigured -> context.getString(R.string.launcher_sync_not_configured)

    LauncherSnackbar.MsczNotConfigured -> context.getString(R.string.registra_mscz_not_configured)

    is LauncherSnackbar.MsczFailed -> context.getString(
        R.string.registra_mscz_failed,
        failureText(context, event.reason, event.detail),
    )

    is LauncherSnackbar.DocumentFailed -> event.message
}
