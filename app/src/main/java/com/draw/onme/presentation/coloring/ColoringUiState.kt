package com.draw.onme.presentation.coloring

import com.draw.onme.domain.model.ClosedAreaFill
import com.draw.onme.domain.model.ColoringMode
import com.draw.onme.domain.model.ColoringPage
import com.draw.onme.domain.model.ColoringTool
import com.draw.onme.domain.model.Point
import com.draw.onme.domain.model.Stroke
import com.draw.onme.domain.model.StrokeColor
import com.draw.onme.domain.model.isComplete

/**
 * UI State for the Coloring Book Studio screen.
 * Implements Unidirectional Data Flow (UDF) with immutable data modeling.
 */
data class ColoringUiState(
    val page: ColoringPage? = null,
    val fills: Map<String, StrokeColor> = emptyMap(),
    val customFills: List<ClosedAreaFill> = emptyList(),
    val strokes: List<Stroke> = emptyList(),
    val currentStroke: Stroke? = null,
    val activeRegionIdForStroke: String? = null,
    val selectedTool: ColoringTool = ColoringTool.BUCKET,
    val selectedColor: StrokeColor = StrokeColor.Red,
    val strokeWidth: Float = 16f,
    val availableColors: List<StrokeColor> = QuickPalette,
    val availableStrokeWidths: List<Float> = listOf(8f, 16f, 26f, 40f),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showClearDialog: Boolean = false,
    val hintRegionId: String? = null,
    val incorrectTapRegionId: String? = null,
    val coloringMode: ColoringMode = ColoringMode.NUMBER
) {
    /**
     * Percentage (0.0f..1.0f) of regions that have been colored.
     */
    val completionFraction: Float
        get() {
            val total = page?.regions?.size ?: return 0f
            if (total == 0) return 0f
            val colored = page.regions.count { it.id in fills }
            return colored.toFloat() / total
        }

    /**
     * True once every region of a template page is colored. Always false on blank canvases,
     * which have no regions to complete.
     */
    val isAllRegionsFilled: Boolean
        get() = page?.isComplete(fills) == true

    /**
     * Whether anything has been colored or drawn on this page.
     */
    val hasArtwork: Boolean
        get() = fills.isNotEmpty() || customFills.isNotEmpty() || strokes.isNotEmpty()

    /**
     * Whether the current page has predefined vector regions supporting Paint Bucket fill.
     * True for curated templates; false for user-created blank canvases (which use crayons only).
     */
    val supportsBucketFill: Boolean
        get() = page != null && page.regions.isNotEmpty()

    /**
     * True while actively in Number Mode on a template page: every swatch carries a number and
     * only the matching numbered region accepts a fill. Every template page supports this mode;
     * [coloringMode] is what actually toggles it on or off.
     */
    val isPaintByNumber: Boolean
        get() = coloringMode == ColoringMode.NUMBER && supportsBucketFill

    /**
     * Maps each numbered palette color's ARGB value to its 1-based number, for rendering
     * swatch badges and region number labels. Uses [ColoringPage.effectiveNumberedPalette] so
     * it covers every template page, not just hand-authored ones.
     */
    val numberByColorArgb: Map<Long, Int>
        get() = page?.effectiveNumberedPalette.orEmpty().withIndex().associate { (index, color) -> color.argb to index + 1 }

    companion object {
        /**
         * Curated rich child-friendly palette fitting cleanly on scrollable toolbar.
         */
        val QuickPalette: List<StrokeColor> = listOf(
            StrokeColor(0xFFE53935), // Cherry Red
            StrokeColor(0xFFF06292), // Bubblegum Pink
            StrokeColor(0xFFFB8C00), // Tangerine Orange
            StrokeColor(0xFFFDD835), // Sunny Yellow
            StrokeColor(0xFFFFF176), // Pastel Lemon
            StrokeColor(0xFF8BC34A), // Lime Green
            StrokeColor(0xFF43A047), // Grass Green
            StrokeColor(0xFF26A69A), // Mint Teal
            StrokeColor(0xFF00ACC1), // Sky Cyan
            StrokeColor(0xFF1E88E5), // Ocean Blue
            StrokeColor(0xFF3F51B5), // Royal Indigo
            StrokeColor(0xFF8E24AA), // Magic Purple
            StrokeColor(0xFFBA68C8), // Soft Lavender
            StrokeColor(0xFFFFCC80), // Warm Peach
            StrokeColor(0xFF8D6E63), // Teddy Brown
            StrokeColor(0xFF4E342E), // Chocolate Brown
            StrokeColor(0xFFFFFFFF), // Chalk White
            StrokeColor(0xFF212121)  // Classic Charcoal
        )

        /**
         * Extended child-friendly palette for coloring books.
         */
        val ExtendedPalette: List<StrokeColor> = QuickPalette
    }
}

/**
 * Discrete user intentions/events dispatched to [ColoringViewModel].
 */
sealed interface ColoringAction {
    /**
     * The studio was opened. The ViewModel outlives the screen, so it may be holding artwork whose
     * draft was since deleted from the gallery ("Color Again").
     */
    data object StudioOpened : ColoringAction
    data class TapCanvas(val point: Point) : ColoringAction
    data class StartStroke(val point: Point) : ColoringAction
    data class AddPoint(val point: Point) : ColoringAction
    data object EndStroke : ColoringAction
    data object CancelStroke : ColoringAction
    data class SelectTool(val tool: ColoringTool) : ColoringAction
    data class SelectColor(val color: StrokeColor) : ColoringAction
    data class SelectColoringMode(val mode: ColoringMode) : ColoringAction
    data class SetStrokeWidth(val width: Float) : ColoringAction
    data object Undo : ColoringAction
    data object Redo : ColoringAction
    data object RequestClear : ColoringAction
    data object ConfirmClear : ColoringAction
    data object DismissClear : ColoringAction
}
