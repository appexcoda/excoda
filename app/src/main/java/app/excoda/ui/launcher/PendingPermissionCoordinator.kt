package app.excoda.ui.launcher

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow

internal class PendingPermissionCoordinator(
    private val savedStateHandle: SavedStateHandle,
    private val dialog: MutableStateFlow<DialogUi>,
) {
    fun restore() {
        val uri = savedStateHandle.get<String>(URI_KEY)?.takeIf { it.isNotEmpty() }
        val name = savedStateHandle.get<String>(NAME_KEY)?.takeIf { it.isNotBlank() }
        val cardId = savedStateHandle.get<Long>(CARD_KEY)
        if (uri != null && name != null && cardId != null) {
            show(
                uri,
                name,
                cardId,
                savedStateHandle.get<String>(EXTENSION_KEY),
                reason(savedStateHandle.get<String>(REASON_KEY)),
            )
        }
    }

    fun show(card: ScoreCardUi, reason: RepairReason) = show(card.fileUri, card.name, card.id, card.extension, reason)

    fun show(uri: String, fileName: String, cardId: Long, extension: String?, reason: RepairReason) {
        dialog.value = DialogUi.PermissionRepair(uri, fileName, cardId, extension, reason)
        savedStateHandle[URI_KEY] = uri
        savedStateHandle[NAME_KEY] = fileName
        savedStateHandle[CARD_KEY] = cardId
        savedStateHandle[EXTENSION_KEY] = extension
        savedStateHandle[REASON_KEY] = reason.name
    }

    fun clear() {
        dialog.value = DialogUi.None
        savedStateHandle[URI_KEY] = null
        savedStateHandle[NAME_KEY] = null
        savedStateHandle[CARD_KEY] = null
        savedStateHandle[EXTENSION_KEY] = null
        savedStateHandle[REASON_KEY] = null
    }

    private fun reason(stored: String?): RepairReason = when (stored) {
        RepairReason.FILE_GONE.name -> RepairReason.FILE_GONE
        else -> RepairReason.LOST_GRANT
    }

    private companion object {
        const val URI_KEY = "launcher.pendingPermissionUri"
        const val NAME_KEY = "launcher.pendingPermissionName"
        const val CARD_KEY = "launcher.pendingPermissionCardId"
        const val EXTENSION_KEY = "launcher.pendingPermissionExtension"
        const val REASON_KEY = "launcher.pendingPermissionReason"
    }
}
