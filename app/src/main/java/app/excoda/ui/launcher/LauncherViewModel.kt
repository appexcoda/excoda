package app.excoda.ui.launcher

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.data.files.DocumentType
import app.excoda.data.files.ScoreFileNameParser
import app.excoda.data.files.ScoreFileStore
import app.excoda.data.registra.MsczOpener
import app.excoda.data.registra.readCredentials
import app.excoda.data.repo.LauncherRepository
import app.excoda.data.repo.ScoreCard
import app.excoda.data.repo.Tab
import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.LauncherStateStore
import app.excoda.data.settings.LauncherViewportState
import app.excoda.data.settings.TabViewportState
import app.excoda.data.sync.SyncCoordinator
import app.excoda.data.sync.SyncPhase
import app.excoda.data.sync.SyncRunState
import app.excoda.data.sync.readSyncSettings
import app.excoda.di.ApplicationScope
import app.excoda.ui.reader.ReaderDocumentFailure
import app.excoda.ui.reader.ReaderFailureBus
import app.excoda.ui.reader.ReaderFailureReason
import app.excoda.ui.recoveringFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val repository: LauncherRepository,
    private val fileStore: ScoreFileStore,
    msczOpener: MsczOpener,
    private val savedStateHandle: SavedStateHandle,
    private val stateStore: LauncherStateStore,
    private val settings: AppSettings,
    private val syncCoordinator: SyncCoordinator,
    private val readerFailureBus: ReaderFailureBus,
    @ApplicationScope applicationScope: CoroutineScope,
) : ViewModel() {
    private companion object {
        const val SELECTED_TAB_KEY = "launcher.selectedTabId"
        const val MSCZ_EXTENSION = "mscz"
    }

    private val _events = Channel<LauncherEvent>(Channel.BUFFERED)
    val events: Flow<LauncherEvent> = _events.receiveAsFlow()

    private val _snackbars = MutableStateFlow(emptyList<LauncherSnackbar>())
    val snackbars: StateFlow<List<LauncherSnackbar>> = _snackbars.asStateFlow()

    private val tabsFailed = MutableStateFlow(false)
    private val scoresFailed = MutableStateFlow(false)
    private val writeFailed = MutableStateFlow(false)
    private val operationFailed: Flow<Boolean> =
        combine(tabsFailed, scoresFailed, writeFailed) { tabs, scores, writes -> tabs || scores || writes }
    private var readyLatch = false

    private val onTabsFailed: suspend () -> Unit = {
        tabsFailed.value = true
        report(LauncherSnackbar.OperationFailed)
    }

    private val onScoresFailed: suspend () -> Unit = {
        scoresFailed.value = true
        report(LauncherSnackbar.OperationFailed)
    }

    private val onOperationFailed: suspend () -> Unit = {
        writeFailed.value = true
        report(LauncherSnackbar.OperationFailed)
    }

    private suspend fun onReorderFailed(event: LauncherEvent) {
        onOperationFailed()
        _events.send(event)
    }

    private fun report(snackbar: LauncherSnackbar) {
        _snackbars.update { it + snackbar }
    }

    fun onSnackbarShown() {
        _snackbars.update { it.drop(1) }
    }

    private val onTabsRecovered: suspend () -> Unit = { tabsFailed.value = false }
    private val onScoresRecovered: suspend () -> Unit = { scoresFailed.value = false }

    private val selectedTabId = MutableStateFlow(savedStateHandle.get<Long>(SELECTED_TAB_KEY))
    private val query = MutableStateFlow("")
    private val selectionActive = MutableStateFlow(false)
    private val checkedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val openingMscz = MutableStateFlow<String?>(null)
    private val dialog = MutableStateFlow<DialogUi>(DialogUi.None)
    private val viewport = MutableStateFlow(LauncherViewportState())
    private val tabViewports = MutableStateFlow<Map<Long, TabViewportState>>(emptyMap())
    private val viewportLoaded = MutableStateFlow(false)
    private val tabViewportsLoaded = MutableStateFlow(false)
    private val viewportWriter = LauncherViewportWriter(stateStore, applicationScope, viewModelScope)
    private val msczOpen = MsczOpenEngine(
        msczOpener,
        savedStateHandle,
        viewModelScope,
        sendEvent = { _events.send(it) },
        report = ::report,
        onOpeningChange = { openingMscz.value = it },
    )
    private val syncState: StateFlow<SyncRunState> = syncCoordinator.state
    private val syncFailureReporter = SyncFailureReporter(syncState, syncCoordinator::claimFailure, ::report)
    private val pendingPermission = PendingPermissionCoordinator(savedStateHandle, dialog)

    private var lastKnownTabs: List<Tab>? = null
    private val lastKnownScoresByTab = mutableMapOf<Long, TaggedScores>()
    private var lastDispatchedTabIds: List<Long>? = null
    private var lastDispatchedCardIds: List<Long>? = null

    init {
        viewModelScope.launch { syncFailureReporter.collect() }
        viewModelScope.launch {
            val stored = runCatching { stateStore.readLauncherState() }
                .onFailure { error -> if (error is CancellationException) throw error }
                .getOrNull()
            if (stored != null) {
                viewport.value = stored
                if (selectedTabId.value == null) selectedTabId.value = stored.selectedTabId
            }
            viewportLoaded.value = true
            lastKnownTabs?.let(::selectTabIfStale)
        }
        pendingPermission.restore()
        msczOpen.restore()
        viewModelScope.launch {
            readerFailureBus.failures.collect { onReaderDocumentFailure(it) }
        }
    }

    private val tabsFlow: Flow<List<Tab>?> = recoveringFlow<List<Tab>?>(
        lastValue = emptyList(),
        source = repository::observeTabs,
        onFailure = onTabsFailed,
        onRecovered = onTabsRecovered,
    ).onEach { tabs ->
        if (tabs != null) lastKnownTabs = tabs
        tabs?.let(::selectTabIfStale)
    }.onEach { tabs ->
        if (tabs != null) reloadTabViewports(tabs.map(Tab::id))
        tabViewportsLoaded.value = true
    }.onStart { emit(lastKnownTabs) }

    private val pendingMirror = mutableMapOf<Long, TabViewportState>()

    private suspend fun reloadTabViewports(tabIds: List<Long>) {
        val live = tabIds.toSet()
        val stored = stateStore.readTabStates(tabIds) ?: return
        val merged = stored.toMutableMap()
        pendingMirror.entries.toList().forEach { (tabId, mirrored) ->
            when {
                tabId !in live -> pendingMirror.remove(tabId)
                stored[tabId] == mirrored -> pendingMirror.remove(tabId)
                else -> merged[tabId] = mirrored
            }
        }
        tabViewports.value = merged
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scoresFlow: Flow<TaggedScores?> = selectedTabId.flatMapLatest { id ->
        id?.let { tabId ->
            val tagged: Flow<TaggedScores?> = recoveringFlow(
                lastValue = emptyList(),
                source = { repository.observeScores(tabId) },
                onFailure = onScoresFailed,
                onRecovered = onScoresRecovered,
            ).map { scores -> TaggedScores(tabId, scores) }
                .onEach { scores -> lastKnownScoresByTab[tabId] = scores }
            tagged.onStart { emit(lastKnownScoresByTab[tabId]) }
        } ?: flowOf(null)
    }

    private val scoresByTabFlow: Flow<Map<Long, List<ScoreCard>>> = recoveringFlow(
        lastValue = emptyMap(),
        source = repository::observeScoresByTab,
        onFailure = {},
    ).onEach { byTab ->
        byTab.forEach { (tabId, cards) ->
            lastKnownScoresByTab[tabId] = TaggedScores(tabId, cards)
        }
    }.onStart { emit(lastKnownScoresByTab.mapValues { it.value.cards.orEmpty() }) }

    private val viewportInputs: Flow<TabViewportInputs> = combine(
        viewport,
        tabViewports,
        combine(viewportLoaded, tabViewportsLoaded) { a, b -> a && b },
    ) { appViewport, tabStates, loaded ->
        TabViewportInputs(appViewport, tabStates, loaded)
    }

    private val localFlows: Flow<LocalFlows> = combine(
        query,
        selectionActive,
        checkedIds,
        openingMscz,
    ) { text, active, checked, opening ->
        LocalFlows(text, active, checked, opening)
    }

    private val restFlows: Flow<RestFlows> = combine(
        dialog,
        operationFailed,
        viewportInputs,
        syncState,
    ) { currentDialog, failed, viewports, sync ->
        RestFlows(currentDialog, failed, viewports, sync)
    }

    internal val uiState: StateFlow<LauncherUiState> = combine(
        combine(tabsFlow, selectedTabId, scoresFlow, scoresByTabFlow) { tabs, selected, scores, byTab ->
            RepositoryInputs(tabs, selected, scores, byTab)
        },
        localFlows,
        restFlows,
    ) { inputs, local, rest ->
        val current = inputs.scores?.takeIf { it.tabId == inputs.selected }
            ?: inputs.selected?.let { lastKnownScoresByTab[it] }
        val viewports = rest.viewports
        val query = local.query
        val lastOpened = viewports.tabStates[inputs.selected]?.lastOpenedScoreId
        val allCards = current?.cards.orEmpty().map {
            it.toUi(local.checkedIds, lastOpened, it.fileUri == local.openingMscz)
        }
        val tabsLoading = inputs.tabs == null
        val cardsLoading = current == null
        val complete = viewports.loaded && (
            rest.failed || (!tabsLoading && !cardsLoading && inputs.tabs.isNotEmpty())
            )
        if (complete) readyLatch = true
        LauncherUiState(
            tabs = inputs.tabs.orEmpty().map { TabUi(it.id, it.name, it.id == inputs.selected) },
            tabsLoading = tabsLoading,
            cards = allCards,
            cardsLoading = cardsLoading,
            query = query,
            searchGroups = buildSearchGroups(
                query,
                inputs.tabs.orEmpty(),
                inputs.selected,
                inputs.scoresByTab,
                viewports.tabStates,
                local.checkedIds,
                local.openingMscz,
            ),
            selectionActive = local.selectionActive,
            selectedCount = local.checkedIds.size,
            dialog = rest.dialog,
            ready = readyLatch,
            viewport = viewports.viewport,
            cardViewport = viewports.tabStates[inputs.selected] ?: TabViewportState(),
            syncRunning = rest.sync.phase == SyncPhase.Running,
            openingMscz = local.openingMscz,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        LauncherUiState(tabsLoading = true, cardsLoading = true),
    )

    internal val splashFloor = SplashFloor(viewModelScope, uiState)

    private val visibleCards: List<ScoreCardUi> get() = (
        uiState.value.cards + uiState.value.searchGroups.flatMap { it.cards }
        ).distinctBy { it.id }

    private val checkedScoreCards: List<ScoreCardUi> get() = visibleCards.filter { it.checked }
    private val checkedScoreIds: List<Long> get() = checkedScoreCards.map { it.id }

    private fun selectTab(id: Long?) {
        selectionActive.value = false
        checkedIds.value = emptySet()
        savedStateHandle[SELECTED_TAB_KEY] = id
        selectedTabId.value = id
        viewportWriter.onTabSelected(id)
    }

    private fun selectTabIfStale(tabs: List<Tab>) {
        if (!viewportLoaded.value) return
        val current = selectedTabId.value
        if (current != null && tabs.any { it.id == current }) return
        tabs.firstOrNull()?.id?.let(::selectTab)
    }

    fun onQueryChange(query: String) {
        this.query.value = query
    }

    fun onCardPositionChanged(tabId: Long, firstIndex: Int, firstOffset: Int) {
        viewportWriter.onCardPosition(tabId, firstIndex, firstOffset)
        mirrorTabPosition(tabId, firstIndex, firstOffset)
    }

    fun onCardPositionFinal(tabId: Long, firstIndex: Int, firstOffset: Int) {
        viewportWriter.onCardPositionFinal(tabId, firstIndex, firstOffset)
        mirrorTabPosition(tabId, firstIndex, firstOffset)
    }

    private fun mirrorTabPosition(tabId: Long, firstIndex: Int, firstOffset: Int) {
        mirrorTab(tabId) { it.copy(firstVisibleIndex = firstIndex, firstVisibleOffset = firstOffset) }
    }

    private fun mirrorTab(tabId: Long, update: (TabViewportState) -> TabViewportState) {
        val existing = tabViewports.value[tabId] ?: TabViewportState()
        val updated = update(existing)
        if (existing == updated) return
        pendingMirror[tabId] = updated
        tabViewports.value = tabViewports.value + (tabId to updated)
    }

    fun onTabRowPositionChanged(index: Int, offset: Int) {
        viewportWriter.onTabRowPosition(index, offset)
        mirrorTabRowPosition(index, offset)
    }

    fun onTabRowPositionFinal(index: Int, offset: Int) {
        viewportWriter.onTabRowPositionFinal(index, offset)
        mirrorTabRowPosition(index, offset)
    }

    private fun mirrorTabRowPosition(index: Int, offset: Int) {
        val current = viewport.value
        if (current.tabRowFirstIndex != index || current.tabRowFirstOffset != offset) {
            viewport.value = current.copy(tabRowFirstIndex = index, tabRowFirstOffset = offset)
        }
    }

    fun onPause() = viewportWriter.flushNow()

    fun onAddTab(newTabName: String) = launchCatching(onOperationFailed) {
        selectTab(repository.addTab(newTabName))
    }

    fun ensureDefaultTab(defaultTabName: String) = launchCatching(onOperationFailed) {
        if (repository.observeTabs().first().isEmpty()) selectTab(repository.addTab(defaultTabName))
    }

    fun onRegistraClick() {
        viewModelScope.launch {
            if (readCredentials(settings).configured) {
                _events.send(LauncherEvent.OpenRegistra)
            } else {
                report(LauncherSnackbar.RegistraNotConfigured)
            }
        }
    }

    fun onSyncClick() {
        if (syncCoordinator.state.value.phase == SyncPhase.Running) return
        viewModelScope.launch {
            if (readSyncSettings(settings).usable) {
                dialog.value = DialogUi.ConfirmSync
            } else {
                report(LauncherSnackbar.SyncNotConfigured)
            }
        }
    }

    fun onSyncConfirmed() {
        dialog.value = DialogUi.None
        syncCoordinator.start()
    }

    fun onSyncDismissed() {
        dialog.value = DialogUi.None
    }

    fun onSelectTab(tabId: Long) {
        selectTab(tabId)
    }

    fun onReorderTabs(orderedIds: List<Long>) {
        val currentIds = uiState.value.tabs.map { it.id }
        if (orderedIds.size != currentIds.size || orderedIds.toSet() != currentIds.toSet()) {
            viewModelScope.launch { onReorderFailed(LauncherEvent.TabReorderFailed) }
            return
        }
        if (orderedIds != lastDispatchedTabIds) {
            lastDispatchedTabIds = orderedIds
            launchCatching(
                onFailure = {
                    lastDispatchedTabIds = null
                    onReorderFailed(LauncherEvent.TabReorderFailed)
                },
            ) {
                repository.reorderTabs(orderedIds)
            }
        }
    }

    fun onReorderCards(orderedIds: List<Long>) {
        val tabId = selectedTabId.value
        val currentIds = uiState.value.cards.map { it.id }
        if (orderedIds.size != currentIds.size || orderedIds.toSet() != currentIds.toSet()) {
            viewModelScope.launch { onReorderFailed(LauncherEvent.CardReorderFailed) }
            return
        }
        if (tabId != null && orderedIds != lastDispatchedCardIds) {
            lastDispatchedCardIds = orderedIds
            launchCatching(
                onFailure = {
                    lastDispatchedCardIds = null
                    onReorderFailed(LauncherEvent.CardReorderFailed)
                },
            ) {
                repository.reorderScores(tabId, orderedIds)
            }
        }
    }

    fun onTabMenuAction(tabId: Long, action: TabMenuAction, defaultTabName: String) {
        val name = uiState.value.tabs.firstOrNull { it.id == tabId }?.name ?: return
        dialog.value = when (action) {
            TabMenuAction.RENAME -> DialogUi.RenameTab(tabId, name, if (name == defaultTabName) "" else name)
            TabMenuAction.CREATE_COPY -> DialogUi.ConfirmCopy(tabId, name)
            TabMenuAction.REMOVE -> DialogUi.ConfirmRemove(tabId, name)
        }
    }

    fun onRenameDraftChange(text: String) {
        val current = dialog.value as? DialogUi.RenameTab ?: return
        dialog.value = current.copy(draft = text)
    }

    fun onRenameConfirmed() {
        val current = dialog.value as? DialogUi.RenameTab ?: return
        if (current.draft.isBlank()) {
            dialog.value = DialogUi.None
            return
        }
        launchCatching(onOperationFailed) {
            repository.renameTab(current.tabId, current.draft)
            dialog.value = DialogUi.None
        }
    }

    fun onTabDialogConfirm(newName: String? = null, defaultTabName: String? = null) {
        when (val current = dialog.value) {
            is DialogUi.ConfirmCopy -> launchCatching(onOperationFailed) {
                repository.copyTab(current.tabId, requireNotNull(newName))
                dialog.value = DialogUi.None
            }

            is DialogUi.ConfirmRemove -> launchCatching(onOperationFailed) {
                repository.removeTab(current.tabId)
                val remaining = repository.observeTabs().first().filter { it.id != current.tabId }
                when {
                    remaining.isNotEmpty() -> if (selectedTabId.value == current.tabId) {
                        selectTab(remaining.first().id)
                    }

                    else -> selectTab(repository.addTab(requireNotNull(defaultTabName)))
                }
                dialog.value = DialogUi.None
            }

            else -> Unit
        }
    }

    fun onDismissDialog() {
        dialog.value = DialogUi.None
    }

    fun onCardLongPress(cardId: Long) {
        selectionActive.value = true
        checkedIds.value += cardId
    }

    fun onCardClick(cardId: Long) {
        if (selectionActive.value) return
        val card = visibleCards.firstOrNull { it.id == cardId } ?: return
        val extension = card.extension
        val supported = extension != null && DocumentType.fromExtension(extension) != null
        viewModelScope.launch {
            if (!supported) return@launch
            if (fileStore.isPermissionMissing(card.fileUri.toUri())) {
                pendingPermission.show(card, RepairReason.LOST_GRANT)
            } else {
                recordOpen(cardId)
                openDocument(card.fileUri, extension)
            }
        }
    }

    private fun openDocument(uri: String, extension: String) {
        if (extension.equals(MSCZ_EXTENSION, ignoreCase = true)) {
            msczOpen.open(uri)
        } else {
            msczOpen.invalidate()
            viewModelScope.launch { _events.send(LauncherEvent.OpenDocument(uri, extension)) }
        }
    }

    private fun onReaderDocumentFailure(failure: ReaderDocumentFailure) {
        val reason = when (failure.reason) {
            ReaderFailureReason.NOT_FOUND -> RepairReason.FILE_GONE
            ReaderFailureReason.PERMISSION_DENIED -> RepairReason.LOST_GRANT
            ReaderFailureReason.UNSUPPORTED -> null
        }
        if (reason != null) {
            val card = visibleCards.firstOrNull { it.fileUri == failure.uri }
            val extension = card?.extension
            if (card != null && extension != null && DocumentType.fromExtension(extension) != null) {
                pendingPermission.show(card, reason)
                return
            }
        }
        report(LauncherSnackbar.DocumentFailed(failure.message))
    }

    private fun recordOpen(cardId: Long) {
        val owningTab = uiState.value.searchGroups
            .firstOrNull { group -> group.cards.any { it.id == cardId } }
            ?.tabId
            ?: selectedTabId.value
            ?: return
        mirrorTab(owningTab) { it.copy(lastOpenedScoreId = cardId) }
        viewportWriter.onFileOpened(owningTab, cardId, null)
    }

    fun onCardCheck(cardId: Long, checked: Boolean) {
        if (!selectionActive.value) return
        checkedIds.value = if (checked) checkedIds.value + cardId else checkedIds.value - cardId
    }

    fun onExitSelection() {
        selectionActive.value = false
        checkedIds.value = emptySet()
    }

    fun onMoveRequest() {
        if (checkedScoreIds.isNotEmpty()) dialog.value = DialogUi.MoveScores()
    }

    fun onCopyRequest() {
        if (checkedScoreIds.isNotEmpty()) dialog.value = DialogUi.CopyScores()
    }

    fun onRemoveRequest() {
        val checked = checkedScoreIds
        if (checked.isNotEmpty()) dialog.value = DialogUi.RemoveScores(checked.size)
    }

    fun onInfoRequest() {
        val card = checkedScoreCards.singleOrNull() ?: return
        val extension = card.extension ?: return
        dialog.value = DialogUi.ScoreInfo("${card.name}.$extension")
    }

    fun onTransferTargetChange(tabId: Long) {
        dialog.value = when (val current = dialog.value) {
            is DialogUi.MoveScores -> current.copy(targetTabId = tabId)
            is DialogUi.CopyScores -> current.copy(targetTabId = tabId)
            else -> return
        }
    }

    fun onMoveConfirmed() {
        val target = (dialog.value as? DialogUi.MoveScores)?.targetTabId ?: return
        if (canTransferTo(target)) {
            confirmSelection { tabId, scoreIds ->
                repository.moveScores(tabId, scoreIds, target)
            }
        }
    }

    fun onCopyConfirmed() {
        val target = (dialog.value as? DialogUi.CopyScores)?.targetTabId ?: return
        if (canTransferTo(target)) {
            confirmSelection { tabId, scoreIds ->
                repository.copyScores(tabId, scoreIds, target)
            }
        }
    }

    fun onRemoveConfirmed() = confirmSelection { tabId, scoreIds ->
        repository.removeScores(tabId, scoreIds)
    }

    fun onScoresPicked(uris: List<Uri>) {
        val tabId = selectedTabId.value ?: return
        launchCatching(onOperationFailed) {
            val resolved = fileStore.resolvePickedFiles(uris)
            if (resolved.isEmpty()) return@launchCatching
            repository.addScores(tabId, resolved)
        }
    }

    fun onOpenFilePicked(uri: Uri) {
        viewModelScope.launch {
            val extension = fileStore.resolveExtension(uri)
            if (extension != null && DocumentType.fromExtension(extension) != null) {
                openDocument(uri.toString(), extension)
            }
        }
    }

    fun clearPendingPermission() {
        pendingPermission.clear()
    }

    fun onRepairLocate(newUri: Uri) {
        val pending = dialog.value as? DialogUi.PermissionRepair ?: return
        clearPendingPermission()
        launchCatching(onFailure = { abandonRepair(pending) }) {
            if (!fileStore.takePersistableRead(newUri)) {
                abandonRepair(pending)
                return@launchCatching
            }
            val parsed = fileStore.resolveDisplayName(newUri)?.let(ScoreFileNameParser::parse)
            val extension = parsed?.extension ?: pending.extension
            repository.repointScoreUri(
                pending.uri,
                newUri.toString(),
                parsed?.display ?: pending.name,
                extension,
            )
            recordOpen(pending.cardId)
            if (extension != null && DocumentType.fromExtension(extension) != null) {
                openDocument(newUri.toString(), extension)
            }
        }
    }

    private suspend fun abandonRepair(pending: DialogUi.PermissionRepair) {
        pendingPermission.show(pending.uri, pending.name, pending.cardId, pending.extension, pending.reason)
        onOperationFailed()
    }

    private fun canTransferTo(toTabId: Long): Boolean {
        val tabId = selectedTabId.value ?: return false
        return tabId != toTabId && checkedScoreIds.isNotEmpty()
    }

    private fun confirmSelection(action: suspend (tabId: Long, scoreIds: List<Long>) -> Unit) {
        val tabId = selectedTabId.value ?: return
        val scoreIds = checkedScoreIds
        if (scoreIds.isEmpty()) return
        launchCatching(onOperationFailed) {
            action(tabId, scoreIds)
            onExitSelection()
            dialog.value = DialogUi.None
        }
    }
}

private data class TabViewportInputs(
    val viewport: LauncherViewportState,
    val tabStates: Map<Long, TabViewportState>,
    val loaded: Boolean,
)

private data class LocalFlows(
    val query: String,
    val selectionActive: Boolean,
    val checkedIds: Set<Long>,
    val openingMscz: String?,
)

private data class RestFlows(
    val dialog: DialogUi,
    val failed: Boolean,
    val viewports: TabViewportInputs,
    val sync: SyncRunState,
)

private data class RepositoryInputs(
    val tabs: List<Tab>?,
    val selected: Long?,
    val scores: TaggedScores?,
    val scoresByTab: Map<Long, List<ScoreCard>>,
)

private data class TaggedScores(val tabId: Long?, val cards: List<ScoreCard>?)

private fun buildSearchGroups(
    query: String,
    tabs: List<Tab>,
    selectedTabId: Long?,
    scoresByTab: Map<Long, List<ScoreCard>>,
    tabStates: Map<Long, TabViewportState>,
    checkedIds: Set<Long>,
    openingMscz: String?,
): List<SearchGroupUi> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    val groups = tabs.mapNotNull { tab ->
        val cards = scoresByTab[tab.id].orEmpty()
            .filter { it.name.contains(needle, ignoreCase = true) }
            .map { it.toUi(checkedIds, tabStates[tab.id]?.lastOpenedScoreId, it.fileUri == openingMscz) }
        if (cards.isEmpty()) null else SearchGroupUi(tab.id, tab.name, cards)
    }.toMutableList()
    val current = groups.indexOfFirst { it.tabId == selectedTabId }
    if (current > 0) groups.add(0, groups.removeAt(current))
    return groups
}

private fun ScoreCard.toUi(checked: Set<Long>, lastOpened: Long?, opening: Boolean): ScoreCardUi {
    val type = DocumentType.fromExtension(extension)
    return ScoreCardUi(
        id = id,
        name = name,
        extension = type?.extension,
        badge = when (type) {
            DocumentType.PDF -> BadgeUi.PDF
            DocumentType.GP -> BadgeUi.GP
            DocumentType.GP3 -> BadgeUi.GP3
            DocumentType.GP4 -> BadgeUi.GP4
            DocumentType.GP5 -> BadgeUi.GP5
            DocumentType.GPX -> BadgeUi.GPX
            DocumentType.MSCZ -> BadgeUi.MSCZ
            DocumentType.MUSICXML -> BadgeUi.MUSICXML
            DocumentType.XML -> BadgeUi.XML
            null -> null
        },
        checked = id in checked,
        fileUri = fileUri,
        lastOpened = id == lastOpened,
        opening = opening,
    )
}

private fun ViewModel.launchCatching(onFailure: suspend () -> Unit, block: suspend () -> Unit) {
    viewModelScope.launch {
        runCatching { block() }.onFailure { error ->
            if (error is CancellationException) throw error
            onFailure()
        }
    }
}
