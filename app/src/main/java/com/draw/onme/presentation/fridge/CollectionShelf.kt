package com.draw.onme.presentation.fridge

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.draw.onme.domain.model.ColoringArtworkConverter
import com.draw.onme.domain.model.ColoringCollection
import com.draw.onme.domain.model.SavedArtwork
import com.draw.onme.presentation.fridge.export.ArtworkImageExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CollectionShelf(
    collections: List<ColoringCollection>,
    onOpenPage: (String) -> Unit,
    onPreview: (SavedArtwork) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Mini collections", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Finish and pin all three pictures to print them on one sheet.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(collections, key = { it.title }) { collection ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.width(264.dp)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(collection.title, fontWeight = FontWeight.Bold)
                            Text("${collection.finished.size} / ${collection.pictures.size}")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            for ((page, pin) in collection.pictures) {
                                val preview = remember(page, pin) {
                                    pin ?: ColoringArtworkConverter.toSavedArtwork(page, emptyMap())
                                }
                                Box(
                                    Modifier.size(74.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                                        .clickable { if (pin == null) onOpenPage(page.id) else onPreview(pin) }
                                        .semantics {
                                            contentDescription = if (pin == null) "Color ${page.title}"
                                                else "View ${page.title}, finished"
                                        }
                                ) {
                                    ArtworkThumbnailCanvas(preview, Modifier.size(74.dp).padding(4.dp))
                                    if (pin != null) {
                                        Text("✓", Modifier.align(Alignment.TopEnd).padding(end = 4.dp),
                                            color = Color(0xFF00695C), fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                        if (collection.isComplete) {
                            TextButton(
                                enabled = !preparing,
                                onClick = {
                                    preparing = true
                                    scope.launch {
                                        try {
                                            ArtworkImageExporter.printCollection(context, collection)
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Print preview unavailable", Toast.LENGTH_SHORT).show()
                                        } finally {
                                            preparing = false
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null)
                                Text("Print collection", Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
