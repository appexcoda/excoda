package app.excoda.ui.launcher

import app.excoda.data.registra.RegistraFailureReason
import app.excoda.data.settings.LauncherViewportState
import app.excoda.data.settings.TabViewportState
import app.excoda.data.sync.SyncCoordinator

data class TabUi(val id: Long, val name: String, val selected: Boolean)

data class ScoreCardUi(
    val id: Long,
    val name: String,
    val extension: String?,
    val badge: BadgeUi?,
    val checked: Boolean,
    val fileUri: String,
    val lastOpened: Boolean = false,
    val opening: Boolean = false,
)

enum class BadgeUi(val label: String) {
    PDF("PDF"),
    GP("GP"),
    GP3("GP3"),
    GP4("GP4"),
    GP5("GP5"),
    GPX("GPX"),
    MSCZ("MSCZ"),
    MUSICXML("MXML"),
    XML("XML"),
}

enum class TabMenuAction { RENAME, CREATE_COPY, REMOVE }

internal data class SearchGroupUi(val tabId: Long, val tabName: String, val cards: List<ScoreCardUi>)

enum class RepairReason { LOST_GRANT, FILE_GONE }

sealed interface DialogUi {
    data object None : DialogUi
    data class RenameTab(val tabId: Long, val currentName: String, val draft: String) : DialogUi
    data class ConfirmCopy(val tabId: Long, val name: String) : DialogUi
    data class ConfirmRemove(val tabId: Long, val name: String) : DialogUi
    data class MoveScores(val targetTabId: Long? = null) : DialogUi
    data class CopyScores(val targetTabId: Long? = null) : DialogUi
    data class RemoveScores(val count: Int) : DialogUi
    data class ScoreInfo(val fullName: String) : DialogUi
    data object ConfirmSync : DialogUi
    data class PermissionRepair(
        val uri: String,
        val name: String,
        val cardId: Long,
        val extension: String?,
        val reason: RepairReason,
    ) : DialogUi
}

sealed interface LauncherEvent {
    data class OpenDocument(val uri: String, val extension: String, val source: String? = null) : LauncherEvent
    data object OpenRegistra : LauncherEvent
    data object CardReorderFailed : LauncherEvent
    data object TabReorderFailed : LauncherEvent
}

sealed interface LauncherSnackbar {
    data object OperationFailed : LauncherSnackbar
    data object SyncFailed : LauncherSnackbar
    data object SyncLocalNetworkNotGranted : LauncherSnackbar
    data object SyncSucceeded : LauncherSnackbar
    data object RegistraNotConfigured : LauncherSnackbar
    data object SyncNotConfigured : LauncherSnackbar
    data object MsczNotConfigured : LauncherSnackbar
    data class MsczFailed(val reason: RegistraFailureReason, val detail: String?) : LauncherSnackbar
    data class DocumentFailed(val message: String) : LauncherSnackbar
}

internal fun syncFailureSnackbarOf(errorName: String): LauncherSnackbar =
    if (errorName == SyncCoordinator.LOCAL_NETWORK_NOT_GRANTED) {
        LauncherSnackbar.SyncLocalNetworkNotGranted
    } else {
        LauncherSnackbar.SyncFailed
    }

internal data class LauncherUiState(
    val tabs: List<TabUi> = emptyList(),
    val tabsLoading: Boolean = false,
    val cards: List<ScoreCardUi> = emptyList(),
    val cardsLoading: Boolean = false,
    val query: String = "",
    val searchGroups: List<SearchGroupUi> = emptyList(),
    val selectionActive: Boolean = false,
    val selectedCount: Int = 0,
    val dialog: DialogUi = DialogUi.None,
    val ready: Boolean = false,
    val viewport: LauncherViewportState = LauncherViewportState(),
    val cardViewport: TabViewportState = TabViewportState(),
    val syncRunning: Boolean = false,
    val openingMscz: String? = null,
)
