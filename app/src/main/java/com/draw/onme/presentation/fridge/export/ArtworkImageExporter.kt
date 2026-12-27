package com.draw.onme.presentation.fridge.export

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.print.PrintHelper
import com.draw.onme.domain.model.ArtworkBounds
import com.draw.onme.domain.model.ColoringCollection
import com.draw.onme.domain.model.ArtworkCropper
import com.draw.onme.domain.model.DrawingTool
import com.draw.onme.domain.model.SavedArtwork
import com.draw.onme.domain.model.Stroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Utility responsible for rendering [SavedArtwork] into high-resolution bitmap images,
 * saving them to temporary cache storage, and integrating with Android system sharing
 * and printing mechanisms.
 */
object ArtworkImageExporter {

    const val DEFAULT_BITMAP_WIDTH = 1200
    const val FOOTER_HEIGHT = 160f
    const val PADDING_PERCENTAGE = 0.08f
    const val PLAY_STORE_BASE_URL = "https://play.google.com/store/apps/details?id="
    const val DEFAULT_PACKAGE_NAME = "com.draw.onme"

    /**
     * Constructs the canonical Google Play Store URL for the application given its [packageName].
     */
    fun getPlayStoreUrl(packageName: String = DEFAULT_PACKAGE_NAME): String {
        val targetPackage = packageName.trim().ifBlank { DEFAULT_PACKAGE_NAME }
        return "$PLAY_STORE_BASE_URL$targetPackage"
    }

    /**
     * Builds the share caption message including artwork context and a Google Play Store download link
     * so recipients can download DrawOnMe and view or create their own drawings.
     *
     * @param packageName The application package name used to format the Play Store link.
     * @param artworkTitle Optional title of the shared artwork.
     */
    fun buildShareMessage(packageName: String = DEFAULT_PACKAGE_NAME, artworkTitle: String? = null): String {
        val playStoreUrl = getPlayStoreUrl(packageName)
        val trimmedTitle = artworkTitle?.trim()
        val hasMeaningfulTitle = !trimmedTitle.isNullOrBlank() &&
            !trimmedTitle.equals("Artwork", ignoreCase = true) &&
            !trimmedTitle.equals("Untitled", ignoreCase = true)

        val intro = if (hasMeaningfulTitle) {
            "Look what was drawn with DrawOnMe: \"$trimmedTitle\"! 🎨"
        } else {
            "Look what was drawn with DrawOnMe! 🎨"
        }

        return "$intro\n\nDownload DrawOnMe on Google Play:\n$playStoreUrl"
    }

    /**
     * Calculates the bounding box of all visible (non-eraser) strokes in [strokes].
     * Returns null if there are no visible points.
     */
    fun calculateBounds(strokes: List<Stroke>): ArtworkBounds? =
        ArtworkCropper.calculateBounds(strokes)

    /**
     * Calculates the bounding box of all visible content (strokes, vector fills, outlines) in [artwork].
     * Returns null if there is no visible content.
     */
    fun calculateBounds(artwork: SavedArtwork): ArtworkBounds? =
        ArtworkCropper.calculateBounds(artwork.strokes, artwork.vectorFills, artwork.vectorOutlines)

    /**
     * Renders [artwork] into a high-resolution [Bitmap] on a white canvas.
     *
     * @param artwork The saved artwork to render.
     * @param targetWidth The width of the exported bitmap in pixels.
     * @param includeFooter Whether to include a keepsake caption footer with title, date, and magnet.
     */
    fun renderToBitmap(
        artwork: SavedArtwork,
        targetWidth: Int = DEFAULT_BITMAP_WIDTH,
        includeFooter: Boolean = true
    ): Bitmap {
        val bounds = calculateBounds(artwork)
        val boundsAspectRatio = bounds?.aspectRatio?.coerceIn(0.70f, 1.45f) ?: 1.0f

        val drawingHeight = (targetWidth / boundsAspectRatio).roundToInt()
        val totalHeight = if (includeFooter) drawingHeight + FOOTER_HEIGHT.roundToInt() else drawingHeight

        val bitmap = Bitmap.createBitmap(targetWidth, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Clean white paper background
        canvas.drawColor(Color.WHITE)

        // Draw drawing content
        if (bounds != null) {
            val availableW = targetWidth * (1f - 2 * PADDING_PERCENTAGE)
            val availableH = drawingHeight * (1f - 2 * PADDING_PERCENTAGE)
            val scale = minOf(availableW / bounds.width, availableH / bounds.height)

            val contentWidth = bounds.width * scale
            val contentHeight = bounds.height * scale
            val offsetX = (targetWidth - contentWidth) / 2f - bounds.minX * scale
            val offsetY = (drawingHeight - contentHeight) / 2f - bounds.minY * scale

            // Render strokes to an offscreen bitmap to enable true PorterDuff clear masking for erasers
            val strokeBitmap = Bitmap.createBitmap(targetWidth, drawingHeight, Bitmap.Config.ARGB_8888)
            val strokeCanvas = Canvas(strokeBitmap)

            // Layer 1: Vector Fills (closed polygons with solid fill)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            for (fill in artwork.vectorFills) {
                if (fill.points.size < 3) continue
                fillPaint.color = fill.color.argb.toInt()
                val path = Path()
                val first = fill.points[0]
                path.moveTo(first.x * scale + offsetX, first.y * scale + offsetY)
                for (i in 1 until fill.points.size) {
                    val pt = fill.points[i]
                    path.lineTo(pt.x * scale + offsetX, pt.y * scale + offsetY)
                }
                path.close()
                strokeCanvas.drawPath(path, fillPaint)
            }

            // Layer 2: Freehand strokes and erasers
            val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }

            val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            }

            for (stroke in artwork.strokes) {
                if (stroke.points.isEmpty()) continue

                val isEraser = stroke.tool == DrawingTool.ERASER
                val paint = if (isEraser) eraserPaint else penPaint
                if (!isEraser) {
                    paint.color = stroke.color.argb.toInt()
                }
                paint.strokeWidth = (stroke.strokeWidth * scale).coerceIn(2.5f, 36f)

                if (stroke.points.size == 1) {
                    val pt = stroke.points[0]
                    strokeCanvas.drawCircle(
                        pt.x * scale + offsetX,
                        pt.y * scale + offsetY,
                        paint.strokeWidth / 2f,
                        paint
                    )
                } else if (stroke.points.size == 2) {
                    val path = Path()
                    val p0 = stroke.points[0]
                    val p1 = stroke.points[1]
                    path.moveTo(p0.x * scale + offsetX, p0.y * scale + offsetY)
                    path.lineTo(p1.x * scale + offsetX, p1.y * scale + offsetY)
                    strokeCanvas.drawPath(path, paint)
                } else {
                    val path = Path()
                    val first = stroke.points[0]
                    path.moveTo(first.x * scale + offsetX, first.y * scale + offsetY)

                    for (i in 1 until stroke.points.size) {
                        val prev = stroke.points[i - 1]
                        val curr = stroke.points[i]
                        val prevX = prev.x * scale + offsetX
                        val prevY = prev.y * scale + offsetY
                        val currX = curr.x * scale + offsetX
                        val currY = curr.y * scale + offsetY
                        val midX = (prevX + currX) / 2f
                        val midY = (prevY + currY) / 2f
                        path.quadTo(prevX, prevY, midX, midY)
                    }
                    val last = stroke.points.last()
                    path.lineTo(last.x * scale + offsetX, last.y * scale + offsetY)

                    strokeCanvas.drawPath(path, paint)
                }
            }

            // Layer 3: Vector Outlines (sharp geometric outlines on top)
            val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (outline in artwork.vectorOutlines) {
                if (outline.points.isEmpty()) continue
                outlinePaint.color = outline.color.argb.toInt()
                outlinePaint.strokeWidth = (outline.strokeWidth * scale).coerceIn(2f, 36f)
                val path = Path()
                val first = outline.points[0]
                path.moveTo(first.x * scale + offsetX, first.y * scale + offsetY)
                for (i in 1 until outline.points.size) {
                    val pt = outline.points[i]
                    path.lineTo(pt.x * scale + offsetX, pt.y * scale + offsetY)
                }
                if (outline.isClosed) {
                    path.close()
                }
                strokeCanvas.drawPath(path, outlinePaint)
            }

            canvas.drawBitmap(strokeBitmap, 0f, 0f, null)
            strokeBitmap.recycle()
        }


        // Render keepsake footer
        if (includeFooter) {
            val dividerY = drawingHeight.toFloat()
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 2f
            }
            canvas.drawLine(40f, dividerY, targetWidth - 40f, dividerY, dividerPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 38f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 24f
            }

            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }

            val titleY = dividerY + 62f
            val dateY = dividerY + 110f
            val fullTitle = "${artwork.magnetEmoji} ${artwork.title}"
            canvas.drawText(fullTitle, 48f, titleY, titlePaint)

            val formatter = SimpleDateFormat("MMMM d, yyyy", Locale.getDefault())
            val dateText = "Created on ${formatter.format(Date(artwork.createdAt))}"
            canvas.drawText(dateText, 48f, dateY, datePaint)

            canvas.drawText("DrawOnMe 🎨", targetWidth - 48f, dateY, brandPaint)
        }

        return bitmap
    }

    /**
     * Saves rendered artwork to application cache directory and returns a secure content [Uri].
     */
    suspend fun saveToCache(context: Context, artwork: SavedArtwork): Uri = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "shared_artworks").apply { mkdirs() }
        val file = File(cacheDir, "artwork_${artwork.id}.png")

        val bitmap = renderToBitmap(artwork)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    /**
     * Prepares and launches the Android System Share Sheet to share [artwork] as a PNG image
     * to any installed social media, messaging, or cloud application, including a link to
     * DrawOnMe on the Google Play Store.
     */
    suspend fun shareArtwork(context: Context, artwork: SavedArtwork) {
        val contentUri = saveToCache(context, artwork)
        val shareText = buildShareMessage(
            packageName = context.packageName,
            artworkTitle = artwork.title
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, artwork.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooserIntent = Intent.createChooser(shareIntent, "Share Artwork").apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooserIntent)
    }

    /**
     * Saves [artwork] as a high-resolution PNG image directly into the device's public Pictures
     * media store directory (e.g. Pictures/DrawOnMe) so it appears immediately in the device Gallery / Photos app.
     *
     * @return [Result] containing the [Uri] of the saved media item or the encountered failure.
     */
    suspend fun saveToGallery(context: Context, artwork: SavedArtwork): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderToBitmap(artwork, includeFooter = true)
            val cleanTitle = artwork.title
                .trim()
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .ifBlank { "Artwork" }
            val fileName = "DrawOnMe_${cleanTitle}_${System.currentTimeMillis()}.png"

            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DrawOnMe")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: error("Failed to create MediaStore entry for $fileName")

            try {
                resolver.openOutputStream(imageUri)?.use { outStream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, outStream)) {
                        error("Failed to write bitmap data to stream")
                    }
                } ?: error("Failed to open output stream for $imageUri")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(imageUri, contentValues, null, null)
                }
                imageUri
            } catch (e: Exception) {
                resolver.delete(imageUri, null, null)
                throw e
            } finally {
                bitmap.recycle()
            }
        }
    }

    /** A single portrait bitmap lets PrintHelper fit the whole collection to the chosen paper. */
    internal fun renderCollection(collection: ColoringCollection): Bitmap {
        require(collection.isComplete)
        val sheet = createBitmap(1800, 2280)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            color = Color.rgb(32, 60, 84)
            textSize = 86f
        }
        canvas.drawText(collection.title, 900f, 148f, text)
        text.textSize = 44f
        // Center one picture above a pair. Render a single tile at a time to bound peak memory.
        collection.finished.forEachIndexed { index, artwork ->
            val x = when (index) {
                0 -> 900f
                1 -> 465f
                else -> 1335f
            }
            val top = if (index == 0) 200f else 1200f
            val tile = renderToBitmap(artwork, targetWidth = 840, includeFooter = false)
            val scale = minOf(1f, 860f / tile.height)
            canvas.save()
            canvas.translate(x, top + 430f)
            canvas.scale(scale, scale)
            canvas.drawBitmap(tile, -tile.width / 2f, -tile.height / 2f, null)
            canvas.restore()
            tile.recycle()
            canvas.drawText(collection.pictures[index].page.title, x, top + 920f, text)
        }
        return sheet
    }

    suspend fun printCollection(context: Context, collection: ColoringCollection) {
        check(PrintHelper.systemSupportsPrint())
        val bitmap = withContext(Dispatchers.Default) { renderCollection(collection) }
        PrintHelper(context).apply {
            scaleMode = PrintHelper.SCALE_MODE_FIT
        }.printBitmap("${collection.title} - DrawOnMe", bitmap) { bitmap.recycle() }
    }

    /**
     * Launches Android's system [PrintHelper] to print [artwork] or save it as a PDF.
     */
    fun printArtwork(context: Context, artwork: SavedArtwork) {
        val printHelper = PrintHelper(context).apply {
            scaleMode = PrintHelper.SCALE_MODE_FIT
        }
        val bitmap = renderToBitmap(artwork, includeFooter = true)
        printHelper.printBitmap("${artwork.title} - DrawOnMe", bitmap)
    }
}
