package com.draw.onme.data.repository

import com.draw.onme.domain.model.ColoringDraft
import com.draw.onme.domain.model.ColoringMode
import com.draw.onme.domain.model.DrawingTool
import com.draw.onme.domain.repository.latestUnfinished
import com.draw.onme.domain.model.Point
import com.draw.onme.domain.model.Stroke
import com.draw.onme.domain.model.StrokeColor
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

class FileColoringDraftRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var repository: FileColoringDraftRepository

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "test_coloring_drafts_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        repository = FileColoringDraftRepository(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testSaveAndGetDraft_restoresFillsAndStrokes() = runBlocking {
        val draft = ColoringDraft(
            pageId = "happy_puppy",
            fills = mapOf(
                "head" to StrokeColor.Yellow,
                "left_ear" to StrokeColor.Orange
            ),
            strokes = listOf(
                Stroke(
                    points = listOf(Point(100f, 100f), Point(120f, 130f)),
                    color = StrokeColor.Blue,
                    strokeWidth = 12f,
                    tool = DrawingTool.PEN
                )
            )
        )

        repository.saveDraft(draft)

        val loaded = repository.getDraft("happy_puppy")
        assertNotNull(loaded)
        assertEquals("happy_puppy", loaded?.pageId)
        assertEquals(2, loaded?.fills?.size)
        assertEquals(StrokeColor.Yellow.argb, loaded?.fills?.get("head")?.argb)
        assertEquals(1, loaded?.strokes?.size)
        assertEquals(2, loaded?.strokes?.first()?.points?.size)
    }

    @Test
    fun testClearDraft_removesDraft() = runBlocking {
        val draft = ColoringDraft(
            pageId = "magic_castle",
            fills = mapOf("gate" to StrokeColor.Purple)
        )
        repository.saveDraft(draft)
        assertNotNull(repository.getDraft("magic_castle"))

        repository.clearDraft("magic_castle")
        assertNull(repository.getDraft("magic_castle"))
    }

    @Test
    fun testSaveAndGetDraft_restoresCustomFills() = runBlocking {
        val draft = ColoringDraft(
            pageId = "magic_castle",
            customFills = listOf(
                com.draw.onme.domain.model.ClosedAreaFill(
                    color = StrokeColor.Green,
                    spans = listOf(com.draw.onme.domain.model.FillSpan(200f, 100f, 300f)),
                    seedPoint = Point(200f, 200f),
                    regionId = "tower"
                )
            )
        )
        repository.saveDraft(draft)
        val loaded = repository.getDraft("magic_castle")
        assertNotNull(loaded)
        assertEquals(1, loaded?.customFills?.size)
        assertEquals(StrokeColor.Green.argb, loaded?.customFills?.first()?.color?.argb)
        assertEquals(1, loaded?.customFills?.first()?.spans?.size)
        assertEquals(200f, loaded?.customFills?.first()?.spans?.first()?.y)
    }

    @Test
    fun testGetAllDrafts_returnsAllSavedDrafts() = runBlocking {
        val draft1 = ColoringDraft(pageId = "puppy", fills = mapOf("head" to StrokeColor.Yellow))
        val draft2 = ColoringDraft(pageId = "kitten", fills = mapOf("tail" to StrokeColor.Orange))

        repository.saveDraft(draft1)
        repository.saveDraft(draft2)

        val all = repository.getAllDrafts()
        assertEquals(2, all.size)
        assertEquals(StrokeColor.Yellow.argb, all["puppy"]?.fills?.get("head")?.argb)
        assertEquals(StrokeColor.Orange.argb, all["kitten"]?.fills?.get("tail")?.argb)
    }

    @Test
    fun latestDraftSurvivesRestartWithLegacyAndBrokenFiles() = runBlocking {
        val book = InMemoryColoringBookRepository()
        val legacy = File(tempDir, "coloring_magic_castle.json")
        legacy.writeText("""{"pageId":"magic_castle","fills":{"gate":4293212469},"strokes":[]}""")
        check(legacy.setLastModified(10000L))
        File(tempDir, "coloring_wise_owl.json").writeText("{")
        val puppy = ColoringDraft("happy_puppy", mapOf("head" to StrokeColor.Green),
            editedAt = 20000L, mode = ColoringMode.FREE)
        repository.saveDraft(puppy)
        suspend fun latest() = book.latestUnfinished(FileColoringDraftRepository(tempDir).getAllDrafts().values)
        assertEquals(puppy, latest())
        repository.saveDraft(puppy.copy(fills = emptyMap()))
        assertNull(repository.getDraft(puppy.pageId))
        assertEquals("magic_castle", latest()?.pageId)
        assertEquals(legacy.lastModified(), latest()?.editedAt)
        repository.clearDraft("magic_castle")
        assertNull(latest())
    }

    @Test
    fun latestIgnoresCompletedUnknownAndEmptyPagesRegardlessOfOrder() {
        val book = InMemoryColoringBookRepository()
        val page = book.getPageById("happy_puppy")!!
        val full = ColoringDraft(page.id, page.regions.associate { it.id to StrokeColor.Red }, editedAt = 10)
        val older = ColoringDraft("magic_castle", mapOf("gate" to StrokeColor.Green), editedAt = 1)
        val newest = ColoringDraft("blank_canvas", strokes = listOf(
            Stroke(points = listOf(Point(1f, 2f)), color = StrokeColor.Blue, strokeWidth = 3f)
        ), editedAt = 3)
        val drafts = listOf(full, newest, older, ColoringDraft("wise_owl", editedAt = 7),
            older.copy(pageId = "retired", editedAt = 9))
        assertEquals(newest, book.latestUnfinished(drafts))
        assertEquals(newest, book.latestUnfinished(drafts.reversed()))
        assertNull(book.latestUnfinished(listOf(full, older.copy(fills = emptyMap()))))
    }
}
