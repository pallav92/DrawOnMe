package com.draw.onme.presentation.coloring.gallery

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.draw.onme.data.repository.InMemoryColoringBookRepository
import com.draw.onme.domain.model.ColoringDraft
import com.draw.onme.domain.model.ColoringPage
import com.draw.onme.domain.repository.ColoringBookRepository
import com.draw.onme.domain.repository.ColoringDraftRepository
import com.draw.onme.presentation.coloring.gallery.components.ColoringCard
import kotlinx.coroutines.launch

/**
 * Screen displaying the Coloring Book album gallery.
 * Displays completed artworks rendered in the user's actual chosen colors,
 * completion badges, and instant "Color Again" retry buttons.
 */
@Composable
fun ColoringGalleryScreen(
    onSelectPage: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    repository: ColoringBookRepository = remember { InMemoryColoringBookRepository() },
    draftRepository: ColoringDraftRepository? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    categoryScroll: ScrollState = rememberScrollState(),
    selectedCategory: String = ALL_CATEGORIES,
    onSelectCategory: (String) -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    var drafts by remember { mutableStateOf<Map<String, ColoringDraft>>(emptyMap()) }

    LaunchedEffect(draftRepository) {
        draftRepository?.observeDrafts()?.collect { drafts = it }
    }

    val categories = remember { listOf(ALL_CATEGORIES) + repository.getCategories() }
    var pageToRestart by remember { mutableStateOf<ColoringPage?>(null) }

    val displayedPages = remember(selectedCategory) {
        if (selectedCategory == ALL_CATEGORIES) {
            repository.getColoringPages()
        } else {
            repository.getPagesByCategory(selectedCategory)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header Row: Back button and Screen Title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                    tonalElevation = 2.dp,
                    shadowElevation = 3.dp
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Home",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = "Coloring Book 🎨",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Scrollable Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(categoryScroll)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (cat in categories) {
                    CategoryFilterChip(
                        category = cat,
                        isSelected = cat == selectedCategory,
                        onSelect = { category ->
                            if (category != selectedCategory) {
                                gridState.requestScrollToItem(0)
                                onSelectCategory(category)
                            }
                        }
                    )
                }
            }

            // Grid of Coloring Pages
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 150.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = displayedPages,
                    key = { it.id },
                    contentType = { if (it.outlines.isEmpty()) "blank_canvas" else "template" }
                ) { page ->
                    val draft = drafts[page.id]
                    val onCardClick = remember(page.id, onSelectPage) {
                        { onSelectPage(page.id) }
                    }
                    val onRetry: (() -> Unit)? = remember(page.id, draftRepository) {
                        if (draftRepository != null) {
                            { pageToRestart = page }
                        } else null
                    }
                    ColoringCard(
                        page = page,
                        draft = draft,
                        onRetry = onRetry,
                        onClick = onCardClick
                    )
                }
            }
        }

        // Starting over throws the artwork away for good, so ask first - same as Clear in the studio
        pageToRestart?.let { page ->
            AlertDialog(
                onDismissRequest = { pageToRestart = null },
                title = { Text("Color Again?") },
                text = { Text("This will erase all your colors and crayon drawings on ${page.title}.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pageToRestart = null
                            coroutineScope.launch {
                                draftRepository?.clearDraft(page.id)
                                drafts = drafts - page.id
                            }
                        }
                    ) {
                        Text("Start Over", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pageToRestart = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

/** Category filter showing every page. */
const val ALL_CATEGORIES: String = "All"

@Composable
private fun CategoryFilterChip(
    category: String,
    isSelected: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val emoji = when (category) {
        InMemoryColoringBookRepository.CATEGORY_PAINT_BY_NUMBER -> "🔢 "
        InMemoryColoringBookRepository.CATEGORY_CREATE -> "🎨 "
        InMemoryColoringBookRepository.CATEGORY_ANIMALS -> "🐶 "
        InMemoryColoringBookRepository.CATEGORY_VEHICLES -> "🚗 "
        InMemoryColoringBookRepository.CATEGORY_FANTASY -> "🦄 "
        InMemoryColoringBookRepository.CATEGORY_NATURE -> "🌸 "
        InMemoryColoringBookRepository.CATEGORY_DINOS -> "🦖 "
        else -> "✨ "
    }

    FilterChip(
        selected = isSelected,
        onClick = { onSelect(category) },
        label = {
            Text(
                text = "$emoji$category",
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = modifier
    )
}
