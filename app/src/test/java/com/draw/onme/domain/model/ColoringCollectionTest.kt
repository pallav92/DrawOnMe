package com.draw.onme.domain.model

import com.draw.onme.data.repository.FileArtworkRepository
import com.draw.onme.data.repository.InMemoryColoringBookRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColoringCollectionTest {
    private val book = InMemoryColoringBookRepository()

    @Test
    fun onlyDistinctFinishedPinsCountAndDeletingNewerPinRestoresOlderVersion() {
        val shelves = book.collections(emptyList())
        assertEquals(listOf("Animals", "Dinosaurs", "Vehicles"), shelves.map { it.title })
        for (shelf in shelves) {
            assertEquals(3, shelf.pictures.map { it.page.id }.distinct().size)
            assertFalse(shelf.isComplete)
            val pins = shelf.pictures.map { (page) ->
                val art = ColoringArtworkConverter.toSavedArtwork(page, page.regions.associate {
                    it.id to page.effectiveTargetColor(it)
                })
                FileArtworkRepository.jsonToArtwork(FileArtworkRepository.artworkToJson(art))
            }
            fun progress(input: List<SavedArtwork>) = book.collections(input).single { it.title == shelf.title }
            val older = pins.first().copy(id = "previous", createdAt = 1)
            val partial = older.copy(id = "partial", vectorFills = older.vectorFills.dropLast(1))
            assertTrue(progress(listOf(partial)).finished.isEmpty())
            assertFalse(progress(pins.drop(1) + partial).isComplete)
            val complete = progress(listOf(older, partial) + pins)
            assertTrue(complete.isComplete)
            assertEquals(pins, complete.finished)
            assertEquals(older, progress(pins.drop(1) + older).finished.first())
        }
    }
}
