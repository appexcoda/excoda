package app.excoda.ui.reader.pdf

import android.net.Uri
import app.excoda.data.crop.PageContentDetection
import app.excoda.data.crop.PdfCropRect
import app.excoda.data.crop.PdfPageCropStore
import app.excoda.data.settings.SequentialWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

internal data class PdfCropDocument(val uri: Uri, val pageCount: Int)

internal data class PdfCropEditorState(
    val page: Int = 0,
    val pageCount: Int = 0,
    val drafts: Map<Int, PdfCropRect> = emptyMap(),
    val autoDrafts: Set<Int> = emptySet(),
    val reset: Set<Int> = emptySet(),
    val detecting: Boolean = false,
    val batch: PdfCropBatch? = null,
)

internal data class PdfCropBatch(val done: Int, val total: Int)

internal sealed interface PdfCropMessage {
    data object LowConfidence : PdfCropMessage

    data object SaveFailed : PdfCropMessage

    data object AppliedAll : PdfCropMessage

    data class BatchDone(val cropped: Int, val pages: Int) : PdfCropMessage

    data class NeedsManual(val pages: List<Int>) : PdfCropMessage
}

internal data class PdfCropQueuedMessage(val id: Int, val message: PdfCropMessage)

internal class PdfCropSession(
    private val store: PdfPageCropStore,
    private val writes: SequentialWriter,
    private val scope: CoroutineScope,
    private val onCommitted: () -> Unit,
) {
    private val _crops = MutableStateFlow<Map<Int, PdfCropRect>>(emptyMap())
    val crops: StateFlow<Map<Int, PdfCropRect>> = _crops.asStateFlow()

    private val saved = MutableStateFlow<Map<Int, PdfCropRect>>(emptyMap())
    private val documentGeneration = AtomicInteger()

    private val _editor = MutableStateFlow<PdfCropEditorState?>(null)
    val editor: StateFlow<PdfCropEditorState?> = _editor.asStateFlow()

    private val _messages = MutableStateFlow<List<PdfCropQueuedMessage>>(emptyList())
    val messages: StateFlow<List<PdfCropQueuedMessage>> = _messages.asStateFlow()

    private val _editing = MutableStateFlow(false)
    val editing: StateFlow<Boolean> = _editing.asStateFlow()

    private var batchJob: Job? = null
    private var detectToken = 0
    private var loaded = false
    private val messageId = AtomicInteger()

    fun forgetDocument() {
        documentGeneration.incrementAndGet()
        detectToken++
        batchJob?.cancel()
        batchJob = null
        loaded = false
        saved.value = emptyMap()
        _crops.value = emptyMap()
        _editor.value = null
        _editing.value = false
        _messages.value = emptyList()
    }

    suspend fun read(uri: Uri): Map<Int, PdfCropRect>? = store.readAll(uri)

    fun adopt(crops: Map<Int, PdfCropRect>?) {
        loaded = crops != null
        val map = crops.orEmpty()
        _crops.value = map
        saved.value = map
    }

    fun openEditor(page: Int, pageCount: Int) {
        detectToken++
        _editor.value = PdfCropEditorState(
            page = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0)),
            pageCount = pageCount,
        )
        _editing.value = true
    }

    fun closeEditor() {
        detectToken++
        batchJob?.cancel()
        batchJob = null
        _editor.value = null
        _editing.value = false
    }

    fun selectPage(page: Int) {
        _editor.update { state ->
            state?.copy(page = page.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0)))
        }
    }

    fun editorPage(): Int? = _editor.value?.page

    fun setDraft(rect: PdfCropRect?) {
        val page = _editor.value?.page ?: return
        _editor.update { state ->
            when {
                state == null -> null
                rect == null -> state.copy(drafts = state.drafts - page, autoDrafts = state.autoDrafts - page)
                else -> state.copy(drafts = state.drafts + (page to rect), autoDrafts = state.autoDrafts - page)
            }
        }
    }

    private fun setAutoDraft(rect: PdfCropRect) {
        val page = _editor.value?.page ?: return
        _editor.update { state ->
            state?.copy(drafts = state.drafts + (page to rect), autoDrafts = state.autoDrafts + page)
        }
    }

    fun resetPage() {
        val page = _editor.value?.page ?: return
        _editor.update { state ->
            state?.copy(reset = state.reset + page, drafts = state.drafts - page, autoDrafts = state.autoDrafts - page)
        }
    }

    fun shownRect(page: Int): PdfCropRect? {
        val state = _editor.value ?: return null
        return state.drafts[page] ?: if (page in state.reset) null else _crops.value[page]
    }

    fun autoDetect(page: Int, detect: suspend (Int) -> PageContentDetection) {
        val state = _editor.value ?: return
        val manualBefore = page in state.drafts && page !in state.autoDrafts
        val token = ++detectToken
        setDetecting(true)
        scope.launch {
            try {
                val detection = detect(page)
                if (token != detectToken || _editor.value?.page != page) return@launch
                val manualNow = _editor.value?.let { page in it.drafts && page !in it.autoDrafts } == true
                when {
                    manualNow && !manualBefore -> Unit
                    detection.usable && detection.rect != null -> setAutoDraft(detection.rect)
                    else -> emit(PdfCropMessage.LowConfidence)
                }
            } finally {
                if (token == detectToken) setDetecting(false)
            }
        }
    }

    fun autoDetectAll(doc: PdfCropDocument, detect: suspend (Int) -> PageContentDetection) {
        val batchRunning = _editor.value?.batch != null
        if (batchRunning || doc.pageCount <= 0) return
        if (!loaded) {
            emit(PdfCropMessage.SaveFailed)
            return
        }
        detectToken++
        setDetecting(false)
        batchJob = scope.launch {
            val analysed = mutableMapOf<Int, PdfCropRect>()
            val uncropped = mutableListOf<Int>()
            var cropped = 0
            var visited = 0
            try {
                for (page in 0 until doc.pageCount) {
                    ensureActive()
                    val detection = detect(page)
                    visited++
                    when {
                        detection.usable && detection.rect != null -> {
                            analysed[page] = detection.rect
                            cropped++
                        }

                        else -> uncropped.add(page)
                    }
                    _editor.update { state ->
                        state?.copy(batch = PdfCropBatch(visited, doc.pageCount))
                    }
                }
                _editor.update { state ->
                    state?.copy(drafts = emptyMap(), autoDrafts = emptySet(), reset = emptySet())
                }
                replaceAll(doc, _crops.value + analysed)
                emit(PdfCropMessage.BatchDone(cropped, doc.pageCount))
                if (uncropped.isNotEmpty()) emit(PdfCropMessage.NeedsManual(uncropped))
            } finally {
                _editor.update { state -> state?.copy(batch = null) }
            }
        }
    }

    fun stopBatch() {
        batchJob?.cancel()
        batchJob = null
        _editor.update { state -> state?.copy(batch = null) }
    }

    fun done(doc: PdfCropDocument) {
        val drafts = _editor.value?.drafts.orEmpty()
        val resets = _editor.value?.reset.orEmpty()
        closeEditor()
        if (drafts.isEmpty() && resets.isEmpty()) return
        val merged = (_crops.value - resets) + drafts
        replaceAll(doc, merged)
    }

    fun applyToAll(doc: PdfCropDocument) {
        val state = _editor.value ?: return
        val rect = shownRect(state.page) ?: return
        val spread = (0 until doc.pageCount).associateWith { rect }
        _editor.value = state.copy(drafts = emptyMap(), autoDrafts = emptySet(), reset = emptySet())
        if (replaceAll(doc, spread)) emit(PdfCropMessage.AppliedAll)
    }

    fun resetAll(doc: PdfCropDocument) {
        _editor.update { state -> state?.copy(drafts = emptyMap(), autoDrafts = emptySet(), reset = emptySet()) }
        replaceAll(doc, emptyMap())
    }

    private fun replaceAll(doc: PdfCropDocument, map: Map<Int, PdfCropRect>): Boolean {
        if (!loaded) emit(PdfCropMessage.SaveFailed)
        if (!loaded || map == _crops.value) return false
        _crops.value = map
        onCommitted()
        val generation = documentGeneration.get()
        writes.enqueue {
            if (store.replaceAll(doc.uri, map)) {
                if (documentGeneration.get() == generation) saved.value = map
                return@enqueue
            }
            if (documentGeneration.get() != generation || _crops.compareAndSet(map, saved.value)) {
                emit(PdfCropMessage.SaveFailed)
            }
        }
        return true
    }

    private fun setDetecting(value: Boolean) {
        _editor.update { state -> state?.copy(detecting = value) }
    }

    private fun emit(message: PdfCropMessage) {
        val id = messageId.incrementAndGet()
        _messages.update { list -> list + PdfCropQueuedMessage(id, message) }
    }

    fun messageShown(id: Int) {
        _messages.update { list ->
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) list else list.toMutableList().apply { removeAt(index) }
        }
    }
}
