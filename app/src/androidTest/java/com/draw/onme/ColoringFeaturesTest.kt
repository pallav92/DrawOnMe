package com.draw.onme

import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.draw.onme.data.repository.InMemoryColoringBookRepository
import com.draw.onme.domain.analytics.AnalyticsEvents
import com.draw.onme.domain.analytics.AnalyticsTracker
import com.draw.onme.domain.analytics.NoOpAnalyticsTracker
import com.draw.onme.domain.model.ColoringArtworkConverter
import com.draw.onme.domain.model.StrokeColor
import com.draw.onme.domain.model.collections
import com.draw.onme.domain.repository.ColoringPreferencesRepository
import com.draw.onme.presentation.analytics.LocalAnalyticsTracker
import com.draw.onme.presentation.coloring.studio.ColoringStudioScreen
import com.draw.onme.presentation.fridge.export.ArtworkImageExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ColoringFeaturesTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun rejectedTapsDoNotStartDrawingAndFirstFillLogsOnlyOnce() {
        val starts = mutableListOf<Map<String, Any>>()
        val tracker = object : AnalyticsTracker by NoOpAnalyticsTracker {
            override fun trackEvent(eventName: String, params: Map<String, Any>) {
                if (eventName == AnalyticsEvents.DRAWING_STARTED) starts.add(params)
            }
        }
        val prefs = object : ColoringPreferencesRepository {
            override fun hasSeenModeWalkthrough() = true
            override fun setHasSeenModeWalkthrough(seen: Boolean) = Unit
        }
        compose.setContent {
            CompositionLocalProvider(LocalAnalyticsTracker provides tracker) {
                ColoringStudioScreen("pbn_rainbow_flower", onNavigateBack = {}, preferencesRepository = prefs)
            }
        }
        fun tapAt(y: Float) {
            compose.onRoot().performTouchInput {
                val side = if (width > height) height * 0.84f else width * 0.98f
                click(Offset(center.x, center.y + (y - 0.5f) * side))
            }
            compose.waitForIdle()
        }
        repeat(2) { tapAt(0.2f) } // Red petal while brown is selected.
        assertTrue(starts.isEmpty())
        repeat(2) { tapAt(0.38f) } // Brown center, then an unchanged fill.
        assertEquals(listOf(mapOf("source" to "coloring_studio", "coloring_mode" to "paint_by_number",
            "resumed_draft" to false)), starts)
    }

    @Test
    fun sheetContainsAllThreeOriginalColorsInSeparateAreas() {
        val book = InMemoryColoringBookRepository()
        val colors = listOf(StrokeColor.Red, StrokeColor.Green, StrokeColor.Blue)
        val pins = book.collections(emptyList()).first().pictures.mapIndexed { index, picture ->
            val page = picture.page
            ColoringArtworkConverter.toSavedArtwork(page, page.regions.associate { it.id to colors[index] })
        }
        val sheet = ArtworkImageExporter.renderCollection(book.collections(pins).first())
        try {
            assertEquals(Color.WHITE, sheet.getPixel(0, 0))
            val hits = IntArray(3)
            for (y in 0 until sheet.height step 10) {
                for (x in 0 until sheet.width step 10) {
                    val slot = if (y < sheet.height / 2) 0 else if (x < sheet.width / 2) 1 else 2
                    if (sheet.getPixel(x, y) == colors[slot].argb.toInt()) hits[slot]++
                }
            }
            assertTrue(hits.all { it > 100 })
        } finally {
            sheet.recycle()
        }
    }
}
