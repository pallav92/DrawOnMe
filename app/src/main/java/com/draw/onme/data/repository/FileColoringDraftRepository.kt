package com.draw.onme.data.repository

import com.draw.onme.domain.model.ClosedAreaFill
import com.draw.onme.domain.model.ColoringDraft
import com.draw.onme.domain.model.ColoringMode
import com.draw.onme.domain.model.FillSpan
import com.draw.onme.domain.model.Point
import com.draw.onme.domain.model.StrokeColor
import com.draw.onme.domain.repository.ColoringDraftRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * File-based implementation of [ColoringDraftRepository] storing in-progress
 * coloring drafts as JSON in app-private storage.
 */
class FileColoringDraftRepository(
    private val storageDir: File
) : ColoringDraftRepository {

    private val cache = mutableMapOf<String, ColoringDraft>()
    private val lock = Mutex()
    private val revision = MutableStateFlow(0L)

    override fun observeDrafts() = revision.map { getAllDrafts() }

    // Serialize snapshots with updates, including immediate navigation after a fill or clear.
    private suspend fun <T> onDisk(block: () -> T): T = lock.withLock {
        withContext(Dispatchers.IO) { block() }
    }

    init {
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }
    }

    override suspend fun getDraft(pageId: String): ColoringDraft? = onDisk { readDraft(pageId) }

    private fun readDraft(pageId: String): ColoringDraft? {
        cache[pageId]?.let { return it }
        val file = getDraftFile(pageId)
        if (!file.exists()) return null

        return try {
            val json = JSONObject(file.readText())
            if (json.getString("pageId") != pageId) return null

            val fillsObj = json.getJSONObject("fills")
            val fills = mutableMapOf<String, StrokeColor>()
            val keys = fillsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                fills[k] = StrokeColor(fillsObj.getLong(k))
            }

            val strokesArray = json.getJSONArray("strokes")
            val strokes = FileBoardDraftRepository.deserializeStrokes(strokesArray)

            val customFills = mutableListOf<ClosedAreaFill>()
            val customFillsArray = json.optJSONArray("customFills")
            if (customFillsArray != null) {
                for (i in 0 until customFillsArray.length()) {
                    val fillObj = customFillsArray.getJSONObject(i)
                    val id = fillObj.getString("id")
                    val color = StrokeColor(fillObj.getLong("color"))
                    val seedX = fillObj.getDouble("seedX").toFloat()
                    val seedY = fillObj.getDouble("seedY").toFloat()
                    val regionId = fillObj.optString("regionId").takeIf { it.isNotEmpty() }

                    val spansArray = fillObj.getJSONArray("spans")
                    val spans = mutableListOf<FillSpan>()
                    for (j in 0 until spansArray.length()) {
                        val spanObj = spansArray.getJSONObject(j)
                        spans.add(
                            FillSpan(
                                y = spanObj.getDouble("y").toFloat(),
                                x1 = spanObj.getDouble("x1").toFloat(),
                                x2 = spanObj.getDouble("x2").toFloat()
                            )
                        )
                    }
                    customFills.add(
                        ClosedAreaFill(
                            id = id,
                            color = color,
                            spans = spans,
                            seedPoint = Point(seedX, seedY),
                            regionId = regionId
                        )
                    )
                }
            }

            val draft = ColoringDraft(
                pageId = pageId,
                editedAt = json.optLong("editedAt", file.lastModified()),
                mode = ColoringMode.entries.find { it.name == json.optString("mode") },
                fills = fills,
                strokes = strokes,
                customFills = customFills
            )
            cache[pageId] = draft
            draft
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun saveDraft(draft: ColoringDraft): Unit = onDisk {
        val file = getDraftFile(draft.pageId)

        if (draft.fills.isEmpty() && draft.strokes.isEmpty() && draft.customFills.isEmpty()) {
            removeDraft(draft.pageId)
        } else {
            if (!storageDir.exists()) {
                storageDir.mkdirs()
            }
            val json = JSONObject()
            val editedAt = draft.editedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
            json.put("pageId", draft.pageId)
            json.put("editedAt", editedAt)
            json.put("mode", draft.mode?.name)

            val fillsObj = JSONObject()
            for ((regionId, color) in draft.fills) {
                fillsObj.put(regionId, color.argb)
            }
            json.put("fills", fillsObj)

            val strokesArray = FileBoardDraftRepository.serializeStrokes(draft.strokes)
            json.put("strokes", strokesArray)

            val customFillsArray = JSONArray()
            for (fill in draft.customFills) {
                val fillObj = JSONObject()
                fillObj.put("id", fill.id)
                fillObj.put("color", fill.color.argb)
                fillObj.put("seedX", fill.seedPoint.x.toDouble())
                fillObj.put("seedY", fill.seedPoint.y.toDouble())
                fill.regionId?.let { fillObj.put("regionId", it) }

                val spansArray = JSONArray()
                for (span in fill.spans) {
                    val spanObj = JSONObject()
                    spanObj.put("y", span.y.toDouble())
                    spanObj.put("x1", span.x1.toDouble())
                    spanObj.put("x2", span.x2.toDouble())
                    spansArray.put(spanObj)
                }
                fillObj.put("spans", spansArray)
                customFillsArray.put(fillObj)
            }
            json.put("customFills", customFillsArray)

            // A process killed mid-write leaves the last complete JSON intact.
            val pending = File(storageDir, "${file.name}.tmp")
            pending.writeText(json.toString())
            if (!pending.renameTo(file)) throw IOException("Could not save coloring draft")
            cache[draft.pageId] = draft.copy(editedAt = editedAt)
            revision.update { it + 1 }
        }
    }

    override suspend fun clearDraft(pageId: String) = onDisk { removeDraft(pageId) }

    private fun removeDraft(pageId: String) {
        val file = getDraftFile(pageId)
        if (file.exists() && !file.delete()) throw IOException("Could not remove coloring draft")
        cache.remove(pageId)
        revision.update { it + 1 }
    }

    override suspend fun getAllDrafts(): Map<String, ColoringDraft> = onDisk {
        if (!storageDir.exists()) return@onDisk emptyMap()
        val files = storageDir.listFiles { _, name -> name.startsWith("coloring_") && name.endsWith(".json") }
            ?: return@onDisk emptyMap()

        val result = mutableMapOf<String, ColoringDraft>()
        for (file in files) {
            val pageId = file.name.removePrefix("coloring_").removeSuffix(".json")
            val draft = readDraft(pageId)
            if (draft != null) {
                result[draft.pageId] = draft
            }
        }
        result
    }

    private fun getDraftFile(pageId: String): File {
        val sanitized = pageId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(storageDir, "coloring_$sanitized.json")
    }
}
