package app.excoda.features.pdf

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.core.annotations.AnnotationGeometry
import app.excoda.core.annotations.AnnotationViewModelContract
import app.excoda.core.annotations.ToolState
import app.excoda.core.annotations.ToolType
import app.excoda.core.logging.LxLog
import app.excoda.core.reader.DocumentId
import app.excoda.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PdfReaderViewModel @Inject constructor(
    private val annotationDao: AnnotationDao
) : ViewModel(), AnnotationViewModelContract {
    private var pdfRendererCore: PdfRendererCore? = null
    private var loadJob: Job? = null
    private var saveJob: Job? = null
    private var settingsRepository: SettingsRepository? = null

    var pageCount by mutableIntStateOf(0)
        private set

    var currentZoomMode by mutableStateOf(ZoomMode.FitPage)
        private set

    var manualScale by mutableStateOf<Float?>(null)
        private set

    var resetToggle by mutableStateOf(false)
        private set

    var currentPage by mutableIntStateOf(0)
        private set

    var drawingPageIndex by mutableIntStateOf(0)
        private set

    var isInitialised by mutableStateOf(false)
        private set

    var currentOrientation by mutableIntStateOf(0)
        private set

    var isAnnotationMode by mutableStateOf(false)
        private set

    var showAnnotations by mutableStateOf(true)
        private set

    override var currentTool by mutableStateOf(ToolType.HIGHLIGHTER)
        private set

    override var isSelectMode by mutableStateOf(false)
        private set

    private val toolStates = mutableMapOf(
        ToolType.PEN to ToolState(0xFF9FA8DA.toInt(), 0.006f, 1.0f),
        ToolType.HIGHLIGHTER to ToolState(0xFFF8E16C.toInt(), 0.04f, 0.4f)
    )

    override var strokeWidth by mutableFloatStateOf(0.04f)
        private set

    override var strokeColor by mutableIntStateOf(0xFFF8E16C.toInt())
        private set

    var strokeAlpha by mutableFloatStateOf(0.4f)
        private set

    private val _documentId = MutableStateFlow<String?>(null)

    var selectedStrokeId by mutableStateOf<String?>(null)
        private set

    var selectionPos by mutableStateOf<Offset?>(null)
        private set

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAnnotationsForPage(pageIndex: Int): Flow<List<AnnotationEntity>> = _documentId.flatMapLatest { docId ->
        if (docId == null) kotlinx.coroutines.flow.flowOf(emptyList())
        else annotationDao.getAnnotations(docId, pageIndex)
    }

    private val _currentStrokePoints = mutableStateListOf<Float>()
    val currentStrokePoints: List<Float> = _currentStrokePoints

    val isNamedMode: Boolean
        get() = currentZoomMode.isNamed && manualScale == null

    val pages: Map<Int, Bitmap>
        get() = pdfRendererCore?.pageBitmaps ?: emptyMap()

    private var currentUri: Uri? = null

    fun needsResetForFile(fileUri: String): Boolean =
        currentUri?.toString() != fileUri

    fun clearCurrentUri() {
        currentUri = null
    }

    fun loadDocument(context: Context, uri: Uri, settingsRepo: SettingsRepository) {
        if (currentUri == uri && pdfRendererCore != null) {
            resetTransientAnnotationStates()
            return
        }

        closeDocument()
        resetTransientAnnotationStates()

        currentUri = uri
        settingsRepository = settingsRepo
        isInitialised = false

        val initialOrientation = context.resources.configuration.orientation
        currentOrientation = initialOrientation

        loadJob = viewModelScope.launch {
            LxLog.i("PdfReaderVM", "Loading document settings for: $uri")

            _documentId.value = DocumentId.fromUriWithMetadata(context, uri)

            val savedSettings = settingsRepo.observeSettings(
                fileUri = uri.toString(),
                moduleName = PdfSettings.MODULE_NAME,
                defaultSettings = PdfSettings.DEFAULT,
                deserializer = { PdfSettings.fromJson(it) }
            ).first()

            currentPage = savedSettings.lastPage

            if (savedSettings.lastOrientation == initialOrientation) {
                currentZoomMode = try {
                    ZoomMode.valueOf(savedSettings.zoomMode)
                } catch (_: Exception) {
                    ZoomMode.FitPage
                }
                manualScale = savedSettings.manualScale
            } else {
                currentZoomMode = if (initialOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                    ZoomMode.FitWidth
                } else {
                    ZoomMode.FitPage
                }
                manualScale = null
            }

            val core = PdfRendererCore(context, uri)
            core.open()
            if (core.pageCount > 0) {
                pdfRendererCore = core
                pageCount = core.pageCount
                core.requestPages(listOf(currentPage))
                while (isActive && !core.pageBitmaps.containsKey(currentPage)) {
                    delay(16.milliseconds)
                }
                isInitialised = true
                LxLog.i("PdfReaderVM", "Document ready: $pageCount pages")
            } else {
                LxLog.e("PdfReaderVM", "Failed to load document: $uri")
            }
        }
    }

    fun setZoomMode(mode: ZoomMode) {
        currentZoomMode = mode
        manualScale = null
        resetToggle = !resetToggle
        saveCurrentSettings()
    }

    fun updateManualScale(scale: Float) {
        manualScale = scale
        saveCurrentSettings()
    }

    fun updateCurrentPage(page: Int) {
        if (!isInitialised) return
        if (currentPage != page) {
            currentPage = page
            saveCurrentSettings()
        }
    }

    fun updateOrientation(orientation: Int) {
        if (!isInitialised) return
        if (currentOrientation == orientation) return

        currentOrientation = orientation

        if (isAnnotationMode) {
            clearSelection()
            isSelectMode = false
        }

        val targetMode = if (orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            ZoomMode.FitWidth
        } else {
            ZoomMode.FitPage
        }

        if (currentZoomMode != targetMode || manualScale != null) {
            currentZoomMode = targetMode
            manualScale = null
            resetToggle = !resetToggle
        }

        saveCurrentSettings()
    }

    fun resetZoom() {
        if (!isInitialised) return
        val targetMode = if (currentOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            ZoomMode.FitWidth
        } else {
            ZoomMode.FitPage
        }
        setZoomMode(targetMode)
    }

    private fun saveCurrentSettings() {
        if (!isInitialised) return
        val uri = currentUri ?: return
        val repo = settingsRepository ?: return

        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(300.milliseconds)
            val settings = PdfSettings(
                lastPage = currentPage,
                zoomMode = currentZoomMode.name,
                manualScale = manualScale,
                lastOrientation = currentOrientation
            )
            LxLog.d("PdfReaderVM", "Committing settings to disk for: $uri")
            repo.saveSettings(uri.toString(), PdfSettings.MODULE_NAME, settings)
        }
    }

    fun zoomIn() {
        val nextMode = when (currentZoomMode) {
            ZoomMode.Percent50 -> ZoomMode.Percent75
            ZoomMode.Percent75 -> ZoomMode.Percent100
            ZoomMode.Percent100 -> ZoomMode.Percent150
            ZoomMode.Percent150 -> ZoomMode.Percent200
            ZoomMode.Percent200 -> ZoomMode.Percent200
            else -> ZoomMode.Percent100
        }
        setZoomMode(nextMode)
    }

    fun zoomOut() {
        val nextMode = when (currentZoomMode) {
            ZoomMode.Percent200 -> ZoomMode.Percent150
            ZoomMode.Percent150 -> ZoomMode.Percent100
            ZoomMode.Percent100 -> ZoomMode.Percent75
            ZoomMode.Percent75 -> ZoomMode.Percent50
            ZoomMode.Percent50 -> ZoomMode.Percent50
            else -> ZoomMode.Percent100
        }
        setZoomMode(nextMode)
    }

    override fun toggleAnnotationMode() {
        isAnnotationMode = !isAnnotationMode
        if (isAnnotationMode && !showAnnotations) {
            showAnnotations = true
        }
        if (!isAnnotationMode) {
            clearSelection()
            isSelectMode = false
        }
    }

    fun toggleAnnotationVisibility() {
        showAnnotations = !showAnnotations
    }

    fun resetTransientAnnotationStates() {
        isAnnotationMode = false
        showAnnotations = true
    }

    private fun clearSelection() {
        selectedStrokeId = null
        selectionPos = null
    }

    override fun toggleSelectMode() {
        isSelectMode = !isSelectMode
        if (!isSelectMode) {
            clearSelection()
        }
    }

    override fun updateTool(tool: ToolType) {
        if (tool == currentTool) {
            isSelectMode = false
            return
        }

        toolStates[tool]?.let { state ->
            strokeWidth = state.width
            strokeColor = state.color
            strokeAlpha = state.alpha
        }

        currentTool = tool
        isSelectMode = false
        clearSelection()
    }

    override fun updateStrokeColor(color: Int) {
        strokeColor = color
        toolStates[currentTool] = toolStates[currentTool]?.copy(color = color)
            ?: ToolState(color, strokeWidth, strokeAlpha)
    }

    override fun updateStrokeWidth(width: Float) {
        strokeWidth = width
        toolStates[currentTool] = toolStates[currentTool]?.copy(width = width)
            ?: ToolState(strokeColor, width, strokeAlpha)
    }

    private var selectionJob: Job? = null

    fun selectStrokeAt(pageIndex: Int, x: Float, y: Float) {
        selectionJob?.cancel()
        selectionJob = viewModelScope.launch {
            val docId = _documentId.value ?: return@launch
            val currentAnnotations = annotationDao.getAnnotations(docId, pageIndex).first()

            val bestStrokeId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val candidates = currentAnnotations.filter {
                    x in it.minX..it.maxX && y in it.minY..it.maxY
                }

                var bestId: String? = null
                var minDistance = Float.MAX_VALUE

                for (stroke in candidates) {
                    val dist = AnnotationGeometry.minDistanceToStroke(x, y, stroke.points)
                    val threshold = (stroke.widthRatio / 2f) + 0.01f

                    if (dist < threshold && dist < minDistance) {
                        minDistance = dist
                        bestId = stroke.id
                    }
                }
                bestId
            }

            val wasSelected = selectedStrokeId != null
            selectedStrokeId = bestStrokeId
            selectionPos = if (bestStrokeId != null) Offset(x, y) else null

            if (bestStrokeId != null) {
                currentPage = pageIndex
            } else if (wasSelected) {
                isSelectMode = false
            }
        }
    }

    fun deleteSelectedStroke() {
        val id = selectedStrokeId ?: return
        viewModelScope.launch {
            annotationDao.deleteAnnotation(id)
            selectedStrokeId = null
            selectionPos = null
            isSelectMode = false
        }
    }

    fun clearCurrentPageAnnotations() {
        val docId = _documentId.value ?: return
        val isLandscape = currentOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

        viewModelScope.launch {
            if (isLandscape) {
                val basePage = (currentPage / 2) * 2
                annotationDao.clearPageAnnotations(docId, basePage)
                if (basePage + 1 < pageCount) {
                    annotationDao.clearPageAnnotations(docId, basePage + 1)
                }
            } else {
                annotationDao.clearPageAnnotations(docId, currentPage)
            }
            selectedStrokeId = null
            selectionPos = null
            isSelectMode = false
        }
    }

    fun clearAllAnnotations() {
        val docId = _documentId.value ?: return
        viewModelScope.launch {
            annotationDao.clearAnnotations(docId)
            selectedStrokeId = null
            selectionPos = null
            isSelectMode = false
        }
    }

    fun startStroke(pageIndex: Int, x: Float, y: Float) {
        if (!isAnnotationMode) return
        drawingPageIndex = pageIndex
        _currentStrokePoints.clear()
        _currentStrokePoints.add(x)
        _currentStrokePoints.add(y)
    }

    fun continueStroke(x: Float, y: Float) {
        if (!isAnnotationMode) return
        _currentStrokePoints.add(x)
        _currentStrokePoints.add(y)
    }

    fun endStroke() {
        if (!isAnnotationMode || _currentStrokePoints.isEmpty()) return
        val docId = _documentId.value ?: return
        val points = _currentStrokePoints.toList()
        val pageIndex = drawingPageIndex
        val width = strokeWidth
        val color = strokeColor
        val alpha = strokeAlpha

        _currentStrokePoints.clear()

        viewModelScope.launch {
            val bounds = AnnotationGeometry.computeBounds(points)
            val padding = width / 2f

            val annotation = AnnotationEntity(
                id = UUID.randomUUID().toString(),
                documentId = docId,
                pageIndex = pageIndex,
                points = points,
                widthRatio = width,
                colorArgb = color,
                alpha = alpha,
                minX = bounds.minX - padding,
                minY = bounds.minY - padding,
                maxX = bounds.maxX + padding,
                maxY = bounds.maxY + padding
            )

            annotationDao.insertAnnotation(annotation)
            currentPage = pageIndex
        }
    }

    fun cancelStroke() {
        _currentStrokePoints.clear()
    }

    fun updateVisiblePages(visiblePages: Set<Int>) {
        pdfRendererCore?.clearNonVisiblePages(visiblePages)
    }

    fun requestPages(pagesToRender: List<Int>) {
        pdfRendererCore?.requestPages(pagesToRender)
    }

    fun requestPage(pageIndex: Int) {
        pdfRendererCore?.requestPages(listOf(pageIndex))
    }

    fun closeDocument() {
        LxLog.i("PdfReaderVM", "Explicitly closing document and clearing cache")
        saveJob?.cancel()
        loadJob?.cancel()
        pdfRendererCore?.close()
        pdfRendererCore = null
        currentUri = null
        pageCount = 0
        _documentId.value = null
        isInitialised = false
    }

    override fun onCleared() {
        closeDocument()
    }
}