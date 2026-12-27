package com.draw.onme.domain.model

import com.draw.onme.domain.repository.ColoringBookRepository

data class CollectionPicture(val page: ColoringPage, val pin: SavedArtwork?)

data class ColoringCollection(val title: String, val pictures: List<CollectionPicture>) {
    val finished: List<SavedArtwork> = pictures.mapNotNull { it.pin }
    val isComplete: Boolean get() = pictures.size == 3 && finished.size == pictures.size
}

private val themes = listOf(
    "Animals" to listOf("happy_puppy", "playful_kitten", "wise_owl"),
    "Dinosaurs" to listOf("dino_stegosaurus", "dino_carnotaurus", "dino_ceratosaurus"),
    "Vehicles" to listOf("vehicle_race_car", "vehicle_school_bus", "vehicle_jet")
)

/** Pins already encode the template and one vector fill per painted region, including older pins.
 * A later partial attempt never displaces a finished picture. Removing a pin reveals the prior one.
 */
fun ColoringBookRepository.collections(artworks: List<SavedArtwork>): List<ColoringCollection> {
    val byTemplate = artworks.groupBy { it.stencilId }
    return themes.mapNotNull { (title, ids) ->
        val pictures = ids.map { id ->
            val page = getPageById(id) ?: return@mapNotNull null
            val pin = byTemplate["coloring_$id"].orEmpty()
                .filter { it.vectorFills.size == page.regions.size && it.vectorFills.isNotEmpty() }
                .maxByOrNull { it.createdAt }
            CollectionPicture(page, pin)
        }
        ColoringCollection(title, pictures)
    }
}
