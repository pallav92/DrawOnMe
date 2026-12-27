package com.draw.onme.domain.repository

import com.draw.onme.domain.model.ColoringDraft
import com.draw.onme.domain.model.DrawingTool
import com.draw.onme.domain.model.isComplete
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Repository interface for managing auto-saved coloring page drafts.
 * Ensures in-progress coloring survives app rotation, backgrounding, and process death.
 */
interface ColoringDraftRepository {

    /**
     * Retrieves the saved draft for [pageId], or null if none exists.
     */
    suspend fun getDraft(pageId: String): ColoringDraft?

    /**
     * Persists [draft] to storage.
     */
    suspend fun saveDraft(draft: ColoringDraft)

    /**
     * Removes the draft for [pageId].
     */
    suspend fun clearDraft(pageId: String)

    /**
     * Retrieves all saved drafts across all pages, mapped by page ID.
     */
    suspend fun getAllDrafts(): Map<String, ColoringDraft>

    fun observeDrafts(): Flow<Map<String, ColoringDraft>> = flow { emit(getAllDrafts()) }
}

/** Legacy drafts use their file time. Break ties deterministically instead of relying on listing order. */
fun ColoringBookRepository.latestUnfinished(drafts: Collection<ColoringDraft>): ColoringDraft? =
    drafts.asSequence().filter { draft ->
        val page = getPageById(draft.pageId) ?: return@filter false
        val hasMarks = page.regions.any { it.id in draft.fills } ||
            draft.strokes.any { it.tool == DrawingTool.PEN && it.points.isNotEmpty() } ||
            draft.customFills.any { it.spans.isNotEmpty() }
        hasMarks && !page.isComplete(draft.fills)
    }.maxWithOrNull(compareBy<ColoringDraft> { it.editedAt }.thenBy { it.pageId })
