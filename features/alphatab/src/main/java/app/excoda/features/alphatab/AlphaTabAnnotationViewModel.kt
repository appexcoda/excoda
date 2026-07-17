package app.excoda.features.alphatab

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.core.annotations.AnnotationViewModelContract
import app.excoda.core.annotations.ToolState
import app.excoda.core.annotations.ToolType
import app.excoda.core.logging.LxLog
import app.excoda.core.reader.DocumentId
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AlphaTabAnnotationViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val annotationDao: AlphaTabAnnotationDao
) : ViewModel(), AlphaTabAnnotationOverlayView.Host, AnnotationViewModelContract {

    var isAnnotationMode by mutableStateOf(false)
        private set

    var showAnnotations by mutableStateOf(true)
        private set

    override var currentTool by mutableStateOf(ToolType.HIGHLIGHTER)
        private set

    override var isSelectMode by mutableStateOf(false)
        private set

    private val toolStates = mutableMapOf(
        ToolType.PEN to ToolState(
            0xFF9FA8DA.toInt(),
            AlphaTabAnnotationOverlayView.DEFAULT_PEN_WIDTH,
            1.0f
        ),
        ToolType.HIGHLIGHTER to ToolState(
            0xFFF8E16C.toInt(),
            AlphaTabAnnotationOverlayView.DEFAULT_HIGHLIGHTER_WIDTH,
            0.4f
        )
    )

    override var strokeWidth by mutableFloatStateOf(AlphaTabAnnotationOverlayView.DEFAULT_HIGHLIGHTER_WIDTH)
        private set

    override var strokeColor by mutableIntStateOf(0xFFF8E16C.toInt())
        private set

    var strokeAlpha by mutableFloatStateOf(0.4f)
        private set

    var selectedStrokeId by mutableStateOf<String?>(null)
        private set

    var selectionPos by mutableStateOf<Offset?>(null)
        private set

    private val _documentId = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getStrokesFlow(): Flow<List<AlphaTabAnnotationEntity>> = _documentId.flatMapLatest { docId ->
        if (docId == null) flowOf(emptyList())
        else annotationDao.getAnnotations(docId)
    }

    fun setDocumentUri(uri: Uri) {
        resetTransientAnnotationStates()
        val id = DocumentId.fromUriWithMetadata(context, uri)
        LxLog.d(TAG, "setDocumentUri: $uri -> documentId=$id")
        _documentId.value = id
    }

    fun resetTransientAnnotationStates() {
        isAnnotationMode = false
        showAnnotations = true
        isSelectMode = false
        selectedStrokeId = null
        selectionPos = null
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
        LxLog.d(TAG, "toggleAnnotationMode -> $isAnnotationMode")
    }

    fun toggleAnnotationVisibility() {
        showAnnotations = !showAnnotations
    }

    override fun toggleSelectMode() {
        isSelectMode = !isSelectMode
        if (!isSelectMode) clearSelection()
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

    fun clearSelection() {
        selectedStrokeId = null
        selectionPos = null
    }

    override fun commitStroke(
        anchorStaffIndex: Int,
        anchorStaffId: String,
        pointBars: List<Int>,
        pointBeats: List<Int>,
        points: List<Float>,
        widthScaledPx: Float,
        colorArgb: Int,
        alpha: Float
    ) {
        val docId = _documentId.value ?: run {
            LxLog.w(TAG, "commitStroke: no documentId, dropping stroke")
            return
        }
        viewModelScope.launch {
            val entity = AlphaTabAnnotationEntity(
                id = UUID.randomUUID().toString(),
                documentId = docId,
                anchorStaffIndex = anchorStaffIndex,
                anchorStaffId = anchorStaffId,
                pointBars = pointBars,
                pointBeats = pointBeats,
                points = points,
                widthScaledPx = widthScaledPx,
                colorArgb = colorArgb,
                alpha = alpha
            )
            LxLog.d(TAG, "commitStroke: id=${entity.id}, staff=$anchorStaffId/$anchorStaffIndex, " +
                "bars=${pointBars.toSet().size} distinct, pts=${points.size / 2}")
            annotationDao.insertAnnotation(entity)
        }
    }

    override fun onSelectionChanged(id: String?, handleScreenPxX: Float, handleScreenPxY: Float) {
        selectedStrokeId = id
        selectionPos = if (id != null) Offset(handleScreenPxX, handleScreenPxY) else null
    }

    override fun deleteStrokes(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            annotationDao.deleteAnnotations(ids)
            if (ids.contains(selectedStrokeId)) {
                selectedStrokeId = null
                selectionPos = null
            }
        }
    }

    fun deleteSelectedStroke() {
        val id = selectedStrokeId ?: return
        deleteStrokes(listOf(id))
    }

    fun clearAllAnnotations() {
        val docId = _documentId.value ?: return
        viewModelScope.launch {
            annotationDao.clearAnnotations(docId)
            selectedStrokeId = null
            selectionPos = null
        }
    }

    companion object {
        private const val TAG = "AlphaTabAnnotVM"
    }
}