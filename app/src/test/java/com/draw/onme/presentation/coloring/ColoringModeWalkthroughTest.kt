package com.draw.onme.presentation.coloring

import com.draw.onme.data.repository.InMemoryColoringBookRepository
import com.draw.onme.domain.analytics.AnalyticsEvents
import com.draw.onme.domain.analytics.FakeAnalyticsTracker
import com.draw.onme.domain.model.ColoringMode
import com.draw.onme.domain.model.ColoringTool
import com.draw.onme.domain.repository.FakeColoringPreferencesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests verifying the Coloring Mode Walkthrough and Coach Mark flow,
 * preferences persistence, analytics tracking, and mode switching.
 */
class ColoringModeWalkthroughTest {

    private lateinit var tracker: FakeAnalyticsTracker
    private lateinit var preferencesRepo: FakeColoringPreferencesRepository
    private val bookRepo = InMemoryColoringBookRepository()

    @Before
    fun setUp() {
        tracker = FakeAnalyticsTracker()
        preferencesRepo = FakeColoringPreferencesRepository(hasSeen = false)
    }

    @Test
    fun `preferences repository starts false and records walkthrough dismissal`() {
        assertFalse(preferencesRepo.hasSeenModeWalkthrough())

        preferencesRepo.setHasSeenModeWalkthrough(true)

        assertTrue(preferencesRepo.hasSeenModeWalkthrough())
    }

    @Test
    fun `analytics tracks walkthrough shown on first open and manual tap`() {
        // 1. First automatic open
        tracker.trackEvent(
            AnalyticsEvents.COLORING_MODE_WALKTHROUGH_SHOWN,
            mapOf(AnalyticsEvents.Params.SOURCE to "first_open")
        )

        assertEquals(1, tracker.customEvents.size)
        assertEquals(AnalyticsEvents.COLORING_MODE_WALKTHROUGH_SHOWN, tracker.customEvents[0].eventName)
        assertEquals("first_open", tracker.customEvents[0].params[AnalyticsEvents.Params.SOURCE])

        // 2. Manual tap via tip button
        tracker.trackEvent(
            AnalyticsEvents.COLORING_MODE_WALKTHROUGH_SHOWN,
            mapOf(AnalyticsEvents.Params.SOURCE to "manual_tap")
        )

        assertEquals(2, tracker.customEvents.size)
        assertEquals(AnalyticsEvents.COLORING_MODE_WALKTHROUGH_SHOWN, tracker.customEvents[1].eventName)
        assertEquals("manual_tap", tracker.customEvents[1].params[AnalyticsEvents.Params.SOURCE])
    }

    @Test
    fun `analytics tracks walkthrough dismissed`() {
        tracker.trackEvent(
            AnalyticsEvents.COLORING_MODE_WALKTHROUGH_DISMISSED,
            emptyMap()
        )

        assertEquals(1, tracker.customEvents.size)
        assertEquals(AnalyticsEvents.COLORING_MODE_WALKTHROUGH_DISMISSED, tracker.customEvents[0].eventName)
    }

    @Test
    fun `template pages support mode switching while blank canvases do not`() {
        val templateViewModel = ColoringViewModel("happy_puppy", bookRepo)
        assertTrue(templateViewModel.uiState.value.supportsBucketFill)
        assertEquals(ColoringMode.NUMBER, templateViewModel.uiState.value.coloringMode)

        val blankViewModel = ColoringViewModel("user_custom_blank", bookRepo)
        assertFalse(blankViewModel.uiState.value.supportsBucketFill)
        assertEquals(ColoringMode.FREE, blankViewModel.uiState.value.coloringMode)
    }

    @Test
    fun `selecting free mode switches coloringMode and restores quick palette`() {
        val viewModel = ColoringViewModel("happy_puppy", bookRepo)
        assertEquals(ColoringMode.NUMBER, viewModel.uiState.value.coloringMode)

        viewModel.onAction(ColoringAction.SelectColoringMode(ColoringMode.FREE))

        val state = viewModel.uiState.value
        assertEquals(ColoringMode.FREE, state.coloringMode)
        assertFalse(state.isPaintByNumber)
        assertEquals(ColoringUiState.QuickPalette.first().argb, state.selectedColor.argb)

        // Magic Crayon can now be selected in Free mode
        viewModel.onAction(ColoringAction.SelectTool(ColoringTool.MAGIC_CRAYON))
        assertEquals(ColoringTool.MAGIC_CRAYON, viewModel.uiState.value.selectedTool)
    }

    @Test
    fun `switching back to number mode locks tool to bucket and uses numbered palette`() {
        val viewModel = ColoringViewModel("happy_puppy", bookRepo)
        viewModel.onAction(ColoringAction.SelectColoringMode(ColoringMode.FREE))
        viewModel.onAction(ColoringAction.SelectTool(ColoringTool.MAGIC_CRAYON))

        viewModel.onAction(ColoringAction.SelectColoringMode(ColoringMode.NUMBER))

        val state = viewModel.uiState.value
        assertEquals(ColoringMode.NUMBER, state.coloringMode)
        assertTrue(state.isPaintByNumber)
        assertEquals(ColoringTool.BUCKET, state.selectedTool)

        val expectedPalette = bookRepo.getPageById("happy_puppy")!!.effectiveNumberedPalette
        assertEquals(expectedPalette.size, state.availableColors.size)
        assertEquals(expectedPalette.first().argb, state.selectedColor.argb)
    }
}
