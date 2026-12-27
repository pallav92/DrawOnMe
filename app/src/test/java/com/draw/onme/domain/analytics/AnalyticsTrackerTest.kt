package com.draw.onme.domain.analytics

import com.draw.onme.presentation.navigation.AppScreen
import com.draw.onme.presentation.navigation.analyticsName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AnalyticsTrackerTest {

    private lateinit var tracker: FakeAnalyticsTracker

    @Before
    fun setUp() {
        tracker = FakeAnalyticsTracker()
    }

    @Test
    fun `trackScreenView records correct screen names`() {
        tracker.trackScreenView("onboarding")
        tracker.trackScreenView("free_scribble")

        assertEquals(2, tracker.screenViews.size)
        assertEquals("onboarding", tracker.screenViews[0].screenName)
        assertEquals("free_scribble", tracker.screenViews[1].screenName)
    }

    @Test
    fun `trackScreenEngagement records screen name and duration`() {
        tracker.trackScreenEngagement("free_scribble", 45L, mapOf("strokes" to 12))

        assertEquals(1, tracker.screenEngagements.size)
        val event = tracker.screenEngagements.first()
        assertEquals("free_scribble", event.screenName)
        assertEquals(45L, event.durationSeconds)
        assertEquals(12, event.params["strokes"])
    }

    @Test
    fun `trackShare records only template usage`() {
        tracker.trackShare(hasStencil = true)

        assertEquals(1, tracker.shares.size)
        val share = tracker.shares.first()
        assertTrue(share.hasStencil)
    }

    @Test
    fun `trackPrint records only template usage`() {
        tracker.trackPrint(hasStencil = false)

        assertEquals(1, tracker.prints.size)
        val print = tracker.prints.first()
        assertEquals(false, print.hasStencil)
    }

    @Test
    fun `trackSaveToGallery records only template usage`() {
        tracker.trackSaveToGallery(hasStencil = true)

        assertEquals(1, tracker.savesToGallery.size)
        val save = tracker.savesToGallery.first()
        assertEquals(true, save.hasStencil)
    }

    @Test
    fun `trackBlankPress records target and screen name`() {
        tracker.trackBlankPress(target = "empty_canvas_save", screenName = "free_scribble")
        tracker.trackBlankPress(target = "empty_magic_wand", screenName = "stencil_drawing")
        tracker.trackBlankPress(target = "empty_fridge_tap", screenName = "fridge_gallery")

        assertEquals(3, tracker.blankPresses.size)
        assertEquals("empty_canvas_save", tracker.blankPresses[0].target)
        assertEquals("free_scribble", tracker.blankPresses[0].screenName)

        assertEquals("empty_magic_wand", tracker.blankPresses[1].target)
        assertEquals("stencil_drawing", tracker.blankPresses[1].screenName)

        assertEquals("empty_fridge_tap", tracker.blankPresses[2].target)
        assertEquals("fridge_gallery", tracker.blankPresses[2].screenName)
    }

    @Test
    fun `AppScreen analyticsName mapping is complete and consistent`() {
        assertEquals("splash", AppScreen.Splash.analyticsName)
        assertEquals("onboarding", AppScreen.Onboarding.analyticsName)
        assertEquals("free_scribble", AppScreen.FreeScribble.analyticsName)
        assertEquals("stencil_gallery", AppScreen.StencilGallery.analyticsName)
        assertEquals("stencil_drawing", AppScreen.StencilDrawing("house").analyticsName)
        assertEquals("fridge_gallery", AppScreen.FridgeGallery.analyticsName)
        assertEquals("coloring_studio", AppScreen.ColoringStudio("picture").analyticsName)
    }

    @Test
    fun `artworkCountBucket groups counts into coarse buckets`() {
        assertEquals("0", AnalyticsEvents.artworkCountBucket(0))
        assertEquals("1-4", AnalyticsEvents.artworkCountBucket(1))
        assertEquals("1-4", AnalyticsEvents.artworkCountBucket(4))
        assertEquals("5-19", AnalyticsEvents.artworkCountBucket(5))
        assertEquals("5-19", AnalyticsEvents.artworkCountBucket(19))
        assertEquals("20+", AnalyticsEvents.artworkCountBucket(20))
        assertEquals("20+", AnalyticsEvents.artworkCountBucket(500))
    }

    @Test
    fun `pin_to_fridge sources are distinct per creation screen`() {
        val sources = listOf(
            AnalyticsEvents.Sources.FREE_SCRIBBLE,
            AnalyticsEvents.Sources.STENCIL,
            AnalyticsEvents.Sources.COLORING
        )
        assertEquals(sources.size, sources.toSet().size)
        assertEquals(AppScreen.FreeScribble.analyticsName, AnalyticsEvents.Sources.FREE_SCRIBBLE)
        assertEquals(AppScreen.StencilDrawing("house").analyticsName, AnalyticsEvents.Sources.STENCIL)
        assertEquals(AppScreen.ColoringStudio("page").analyticsName, AnalyticsEvents.Sources.COLORING)
    }

    @Test
    fun `setUserProperty stores and clears values`() {
        tracker.setUserProperty(AnalyticsEvents.UserProperties.ARTWORK_COUNT, "1-4")
        assertEquals("1-4", tracker.userProperties[AnalyticsEvents.UserProperties.ARTWORK_COUNT])

        tracker.setUserProperty(AnalyticsEvents.UserProperties.ARTWORK_COUNT, null)
        assertTrue(AnalyticsEvents.UserProperties.ARTWORK_COUNT !in tracker.userProperties)
    }

    @Test
    fun `NoOpAnalyticsTracker executes safely without exceptions`() {
        NoOpAnalyticsTracker.trackScreenView("test")
        NoOpAnalyticsTracker.trackScreenEngagement("test", 10L)
        NoOpAnalyticsTracker.trackShare(false)
        NoOpAnalyticsTracker.trackPrint(false)
        NoOpAnalyticsTracker.trackBlankPress("target", "screen")
        NoOpAnalyticsTracker.trackEvent("event")
    }
}
