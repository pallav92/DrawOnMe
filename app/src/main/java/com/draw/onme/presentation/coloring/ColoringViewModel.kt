package com.draw.onme.presentation.coloring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.draw.onme.domain.model.ClosedAreaFill
import com.draw.onme.domain.model.ClosedAreaFloodFiller
import com.draw.onme.domain.model.ColoringDraft
import com.draw.onme.domain.model.ColoringMode
import com.draw.onme.domain.model.ColoringTool
import com.draw.onme.domain.model.DrawingTool
import com.draw.onme.domain.model.Point
import com.draw.onme.domain.model.PointInPolygon
import com.draw.onme.domain.model.Stroke
import com.draw.onme.domain.model.StrokeColor
import com.draw.onme.domain.repository.ColoringBookRepository
import com.draw.onme.domain.repository.ColoringDraftRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Snapshot for atomic undo/redo of coloring operations (fills, custom closed area fills, and strokes).
 */
data class ColoringSnapshot(
    val fills: Map<String, StrokeColor>,
    val customFills: List<ClosedAreaFill>,
    val strokes: List<Stroke>
)

/**
 * ViewModel managing the state machine for the Coloring Book Studio.
 * Handles Tap-to-Fill bucket hits on arbitrary closed areas (outlines and user strokes),
 * unconstrained freehand crayon drawing anywhere on the canvas,
 * atomic undo/redo history, and auto-saving drafts.
 *
 * @param pageId ID of the coloring page being worked on.
 * @param bookRepository Repository providing coloring page templates.
 * @param draftRepository Optional repository for loading and saving coloring drafts.
 */
class ColoringViewModel(
    val pageId: String,
    private val bookRepository: ColoringBookRepository,
    private val draftRepository: ColoringDraftRepository? = null
) : ViewModel() {

    private val undoHistory: ArrayDeque<ColoringSnapshot> = ArrayDeque()
    private val redoHistory: ArrayDeque<ColoringSnapshot> = ArrayDeque()

    /** Latest draft save; each save waits for the previous one so they reach disk in order. */
    private var saveJob: Job? = null
    private var restoring = draftRepository != null
    private var modeChosen = false
    private var wrongTaps = 0
    private var hasStartedDrawing = false
    private var feedbackJob: Job? = null

    private val loadedPage = bookRepository.getPageById(pageId)

    private val _uiState: MutableStateFlow<ColoringUiState> = MutableStateFlow(
        ColoringUiState(
            page = loadedPage,
            selectedTool = if (loadedPage != null && loadedPage.regions.isNotEmpty()) {
                ColoringTool.BUCKET
            } else {
                ColoringTool.MAGIC_CRAYON
            },
            coloringMode = if (loadedPage != null && loadedPage.regions.isNotEmpty()) {
                ColoringMode.NUMBER
            } else {
                ColoringMode.FREE
            },
            availableColors = loadedPage?.takeIf { it.regions.isNotEmpty() }?.effectiveNumberedPalette
                ?: ColoringUiState.QuickPalette,
            selectedColor = loadedPage?.takeIf { it.regions.isNotEmpty() }?.effectiveNumberedPalette?.firstOrNull()
                ?: StrokeColor.Red
        )
    )
    val uiState: StateFlow<ColoringUiState> = _uiState.asStateFlow()

    init {
        if (draftRepository != null) {
            viewModelScope.launch {
                val saved = draftRepository.getDraft(pageId)
                restoring = false
                if (saved != null) {
                    if (!modeChosen) saved.mode?.let { handleSelectColoringMode(it) }
                    _uiState.update { current ->
                        current.copy(
                            fills = saved.fills,
                            customFills = saved.customFills,
                            strokes = saved.strokes,
                            canUndo = false,
                            canRedo = false
                        )
                    }
                }
            }
        }
    }

    /** Only the first committed mark starts a drawing. This page's ViewModel survives gallery visits. */
    fun onAction(action: ColoringAction): Boolean {
        if (restoring && (action is ColoringAction.TapCanvas || action is ColoringAction.StartStroke)) {
            return false
        }
        val before = _uiState.value
        when (action) {
            is ColoringAction.StudioOpened -> handleStudioOpened()
            is ColoringAction.TapCanvas -> handleTapCanvas(action.point)
            is ColoringAction.StartStroke -> handleStartStroke(action.point)
            is ColoringAction.AddPoint -> handleAddPoint(action.point)
            is ColoringAction.EndStroke -> handleEndStroke()
            is ColoringAction.CancelStroke -> handleCancelStroke()
            is ColoringAction.SelectTool -> handleSelectTool(action.tool)
            is ColoringAction.SelectColor -> handleSelectColor(action.color)
            is ColoringAction.SelectColoringMode -> {
                modeChosen = true
                handleSelectColoringMode(action.mode)
            }
            is ColoringAction.SetStrokeWidth -> handleSetStrokeWidth(action.width)
            is ColoringAction.Undo -> handleUndo()
            is ColoringAction.Redo -> handleRedo()
            is ColoringAction.RequestClear -> handleRequestClear()
            is ColoringAction.ConfirmClear -> handleConfirmClear()
            is ColoringAction.DismissClear -> handleDismissClear()
        }
        val committed = when (action) {
            is ColoringAction.TapCanvas -> before.fills !== _uiState.value.fills
            ColoringAction.EndStroke -> before.strokes !== _uiState.value.strokes
            else -> false
        }
        if (!committed || hasStartedDrawing) return false
        hasStartedDrawing = true
        return true
    }

    private fun handleStudioOpened() {
        resetFeedback()
        val repository = draftRepository ?: return
        val opened = _uiState.value
        if (!opened.hasArtwork) return

        viewModelScope.launch {
            saveJob?.join()
            if (repository.getDraft(pageId) != null) return@launch

            _uiState.update { current ->
                val untouched = current.fills === opened.fills &&
                    current.customFills === opened.customFills &&
                    current.strokes === opened.strokes
                if (!untouched) return@update current
                undoHistory.clear()
                redoHistory.clear()
                current.copy(
                    fills = emptyMap(),
                    customFills = emptyList(),
                    strokes = emptyList(),
                    canUndo = false,
                    canRedo = false
                )
            }
        }
    }

    private fun handleTapCanvas(point: Point) {
        val page = _uiState.value.page ?: return
        // Pre-made templates support bucket tap-to-fill; user creations use crayons only
        if (page.regions.isEmpty()) return

        val newColor = _uiState.value.selectedColor
        val normalized = Point(
            x = (point.x / CANONICAL_SIZE).coerceIn(0f, 1f),
            y = (point.y / CANONICAL_SIZE).coerceIn(0f, 1f)
        )

        // Check if tap point falls inside a predefined vector template region.
        // When tap point is inside nested/overlapping regions (e.g. eyes inside face,
        // snout inside head, rims inside wheels), select the smallest region so child
        // features take precedence over enclosing containers!
        val hitRegion = page.regions
            .filter { PointInPolygon.contains(normalized, it.boundaryPoints) }
            .minByOrNull { PointInPolygon.calculateArea(it.boundaryPoints) }
            ?: return

        // Number Mode: only the color matching this region's number may fill it.
        if (_uiState.value.isPaintByNumber && page.effectiveTargetColor(hitRegion).argb != newColor.argb) {
            rejectIncorrectTap(hitRegion.id)
            return
        }

        val currentFills = _uiState.value.fills
        // Re-tapping with the same color changes nothing, so it must not cost an undo step.
        if (currentFills[hitRegion.id] == newColor) return

        pushToUndoHistory()
        redoHistory.clear()

        val updatedFills = currentFills + (hitRegion.id to newColor)

        _uiState.update {
            it.copy(
                fills = updatedFills,
                incorrectTapRegionId = null,
                canUndo = true,
                canRedo = false
            )
        }
        persistDraft()
    }

    private fun rejectIncorrectTap(regionId: String) {
        val state = _uiState.value
        val page = state.page ?: return
        wrongTaps++
        val hint = if (wrongTaps >= 2) {
            page.regions.firstOrNull {
                it.id !in state.fills && page.effectiveTargetColor(it) == state.selectedColor
            }?.id
        } else null

        feedbackJob?.cancel()
        _uiState.update { it.copy(incorrectTapRegionId = regionId, hintRegionId = hint) }
        feedbackJob = viewModelScope.launch {
            delay(INCORRECT_TAP_FLASH_MS)
            _uiState.update { it.copy(incorrectTapRegionId = null) }
            if (hint != null) {
                delay(1200L)
                _uiState.update { it.copy(hintRegionId = null) }
            }
        }
    }

    private fun resetFeedback() {
        wrongTaps = 0
        feedbackJob?.cancel()
        _uiState.update { it.copy(incorrectTapRegionId = null, hintRegionId = null) }
    }

    private fun handleStartStroke(point: Point) {
        val currentState = _uiState.value
        val newStroke = Stroke(
            points = listOf(point),
            color = currentState.selectedColor,
            strokeWidth = currentState.strokeWidth,
            tool = DrawingTool.PEN
        )

        _uiState.update {
            it.copy(
                currentStroke = newStroke,
                activeRegionIdForStroke = null // Freehand drawing anywhere on canvas!
            )
        }
    }

    private fun handleAddPoint(point: Point) {
        val active = _uiState.value.currentStroke ?: return
        val lastPoint = active.points.lastOrNull()
        if (lastPoint != null) {
            val dx = point.x - lastPoint.x
            val dy = point.y - lastPoint.y
            if (dx * dx + dy * dy < 4f) return
        }
        _uiState.update {
            it.copy(currentStroke = active.copy(points = active.points + point))
        }
    }

    private fun handleEndStroke() {
        val active = _uiState.value.currentStroke ?: return
        if (active.points.isEmpty()) {
            _uiState.update { it.copy(currentStroke = null, activeRegionIdForStroke = null) }
            return
        }

        pushToUndoHistory()
        redoHistory.clear()

        val updatedStrokes = _uiState.value.strokes + active
        _uiState.update {
            it.copy(
                strokes = updatedStrokes,
                currentStroke = null,
                activeRegionIdForStroke = null,
                canUndo = true,
                canRedo = false
            )
        }
        persistDraft()
    }

    private fun handleCancelStroke() {
        _uiState.update {
            it.copy(currentStroke = null, activeRegionIdForStroke = null)
        }
    }

    private fun handleSelectTool(tool: ColoringTool) {
        if (!_uiState.value.supportsBucketFill && tool == ColoringTool.BUCKET) {
            return
        }
        // Paint by Number is Bucket-only; free crayon strokes would bypass the number matching.
        if (_uiState.value.isPaintByNumber && tool != ColoringTool.BUCKET) {
            return
        }
        _uiState.update { it.copy(selectedTool = tool) }
    }

    private fun handleSelectColor(color: StrokeColor) {
        if (color != _uiState.value.selectedColor) resetFeedback()
        _uiState.update { state ->
            val updatedColors = if (state.isPaintByNumber || state.availableColors.any { it.argb == color.argb }) {
                state.availableColors
            } else {
                listOf(color) + state.availableColors
            }
            state.copy(
                selectedColor = color,
                availableColors = updatedColors
            )
        }
    }

    private fun handleSelectColoringMode(mode: ColoringMode) {
        if (mode != _uiState.value.coloringMode) resetFeedback()
        val page = _uiState.value.page ?: return
        // Blank canvases have no numbered regions; they stay in free crayon mode always.
        if (page.regions.isEmpty()) return

        _uiState.update { state ->
            if (state.coloringMode == mode) return@update state
            when (mode) {
                ColoringMode.NUMBER -> state.copy(
                    coloringMode = mode,
                    selectedTool = ColoringTool.BUCKET,
                    availableColors = page.effectiveNumberedPalette,
                    selectedColor = page.effectiveNumberedPalette.firstOrNull() ?: state.selectedColor,
                    incorrectTapRegionId = null
                )
                ColoringMode.FREE -> state.copy(
                    coloringMode = mode,
                    availableColors = ColoringUiState.QuickPalette,
                    selectedColor = ColoringUiState.QuickPalette.firstOrNull() ?: state.selectedColor,
                    incorrectTapRegionId = null
                )
            }
        }
    }

    private fun handleSetStrokeWidth(width: Float) {
        _uiState.update { it.copy(strokeWidth = width) }
    }

    private fun handleUndo() {
        if (undoHistory.isEmpty()) return

        val previous = undoHistory.removeLast()
        val current = _uiState.value
        redoHistory.addLast(ColoringSnapshot(current.fills, current.customFills, current.strokes))

        _uiState.update {
            it.copy(
                fills = previous.fills,
                customFills = previous.customFills,
                strokes = previous.strokes,
                currentStroke = null,
                activeRegionIdForStroke = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = true
            )
        }
        persistDraft()
    }

    private fun handleRedo() {
        if (redoHistory.isEmpty()) return

        val next = redoHistory.removeLast()
        val current = _uiState.value
        undoHistory.addLast(ColoringSnapshot(current.fills, current.customFills, current.strokes))

        _uiState.update {
            it.copy(
                fills = next.fills,
                customFills = next.customFills,
                strokes = next.strokes,
                currentStroke = null,
                activeRegionIdForStroke = null,
                canUndo = true,
                canRedo = redoHistory.isNotEmpty()
            )
        }
        persistDraft()
    }

    private fun handleRequestClear() {
        if (_uiState.value.hasArtwork) {
            _uiState.update { it.copy(showClearDialog = true) }
        }
    }

    private fun handleConfirmClear() {
        if (_uiState.value.hasArtwork) {
            pushToUndoHistory()
            redoHistory.clear()
        }

        _uiState.update {
            it.copy(
                fills = emptyMap(),
                customFills = emptyList(),
                strokes = emptyList(),
                currentStroke = null,
                activeRegionIdForStroke = null,
                canUndo = undoHistory.isNotEmpty(),
                canRedo = false,
                showClearDialog = false
            )
        }
        persistDraft()
    }

    private fun handleDismissClear() {
        _uiState.update { it.copy(showClearDialog = false) }
    }

    private fun pushToUndoHistory() {
        if (undoHistory.size >= MAX_HISTORY_SIZE) {
            undoHistory.removeFirst()
        }
        val current = _uiState.value
        undoHistory.addLast(ColoringSnapshot(current.fills, current.customFills, current.strokes))
    }

    private fun persistDraft() {
        resetFeedback()
        if (draftRepository != null) {
            val state = _uiState.value
            val editedAt = System.currentTimeMillis()
            val previousSave = saveJob
            saveJob = viewModelScope.launch {
                previousSave?.join()
                draftRepository.saveDraft(
                    ColoringDraft(
                        pageId = pageId,
                        fills = state.fills,
                        strokes = state.strokes,
                        customFills = state.customFills,
                        editedAt = editedAt,
                        mode = state.coloringMode
                    )
                )
            }
        }
    }

    companion object {
        const val CANONICAL_SIZE: Float = 1000f
        private const val MAX_HISTORY_SIZE: Int = 30
        private const val INCORRECT_TAP_FLASH_MS: Long = 350L

        fun provideFactory(
            pageId: String,
            bookRepository: ColoringBookRepository,
            draftRepository: ColoringDraftRepository? = null
        ): androidx.lifecycle.ViewModelProvider.Factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ColoringViewModel(pageId, bookRepository, draftRepository) as T
            }
        }
    }
}
