package com.draw.onme.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.draw.onme.data.analytics.FirebaseAnalyticsTracker
import com.draw.onme.data.repository.FileArtworkRepository
import com.draw.onme.data.repository.FileBoardDraftRepository
import com.draw.onme.data.repository.FileColoringDraftRepository
import com.draw.onme.data.repository.InMemoryColoringBookRepository
import com.draw.onme.domain.analytics.AnalyticsEvents
import com.draw.onme.domain.analytics.AnalyticsTracker
import com.draw.onme.domain.model.ColoringDraft
import com.draw.onme.domain.repository.ArtworkRepository
import com.draw.onme.domain.repository.BoardDraftRepository
import com.draw.onme.domain.repository.ColoringBookRepository
import com.draw.onme.domain.repository.ColoringDraftRepository
import com.draw.onme.domain.repository.latestUnfinished
import com.draw.onme.presentation.analytics.LocalAnalyticsTracker
import com.draw.onme.presentation.analytics.TrackScreenEngagement
import com.draw.onme.presentation.coloring.gallery.ALL_CATEGORIES
import com.draw.onme.presentation.coloring.gallery.ColoringGalleryScreen
import com.draw.onme.presentation.coloring.studio.ColoringStudioScreen
import com.draw.onme.presentation.fridge.FridgeGalleryScreen
import com.draw.onme.presentation.onboarding.ContinueColoring
import com.draw.onme.presentation.onboarding.OnboardingScreen
import com.draw.onme.presentation.scribble.ScribbleScreen
import com.draw.onme.presentation.splash.SplashScreen
import com.draw.onme.presentation.stencil.drawing.StencilDrawingScreen
import com.draw.onme.presentation.stencil.gallery.StencilGalleryScreen
import java.io.File
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Root composable hosting the app navigation stack between Onboarding,
 * Free Scribble notepad, Stencil Gallery, Coloring Studio, and My Fridge Door.
 */
@Composable
fun DrawOnMeApp(
    modifier: Modifier = Modifier,
    artworkRepository: ArtworkRepository? = null,
    boardDraftRepository: BoardDraftRepository? = null,
    coloringBookRepository: ColoringBookRepository? = null,
    coloringDraftRepository: ColoringDraftRepository? = null,
    analyticsTracker: AnalyticsTracker? = null
) {
    val context = LocalContext.current
    val repository: ArtworkRepository = remember {
        artworkRepository ?: FileArtworkRepository(File(context.filesDir, "saved_artworks"))
    }
    val draftRepository: BoardDraftRepository = remember {
        boardDraftRepository ?: FileBoardDraftRepository(File(context.filesDir, "board_drafts"))
    }
    val coloringBookRepo: ColoringBookRepository = remember {
        coloringBookRepository ?: InMemoryColoringBookRepository()
    }
    val coloringDraftRepo: ColoringDraftRepository = remember {
        coloringDraftRepository ?: FileColoringDraftRepository(File(context.filesDir, "coloring_drafts"))
    }
    val tracker: AnalyticsTracker = remember {
        analyticsTracker ?: FirebaseAnalyticsTracker.getInstance(context)
    }

    LaunchedEffect(repository, tracker) {
        repository.observeArtworks()
            .map { AnalyticsEvents.artworkCountBucket(it.size) }
            .distinctUntilChanged()
            .collect { tracker.setUserProperty(AnalyticsEvents.UserProperties.ARTWORK_COUNT, it) }
    }

    var backStack by androidx.compose.runtime.saveable.rememberSaveable(saver = AppScreen.BackStackSaver) {
        mutableStateOf(listOf<AppScreen>(AppScreen.Splash))
    }
    val currentScreen = backStack.last()

    // Held above the screens, which leave composition on navigation, so coming back from a page
    // lands on the same spot of the coloring book.
    val coloringGridState = rememberLazyGridState()
    val categoryScroll = rememberScrollState()
    var coloringCategory by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ALL_CATEGORIES) }

    val canGoBack = backStack.size > 1 && currentScreen !is AppScreen.Splash
    val popBack: () -> Unit = {
        if (canGoBack) {
            backStack = backStack.dropLast(1)
        }
    }

    BackHandler(enabled = canGoBack) {
        popBack()
    }

    CompositionLocalProvider(
        LocalAnalyticsTracker provides tracker
    ) {
        TrackScreenEngagement(screenName = currentScreen.analyticsName)

        Surface(
            modifier = modifier.fillMaxSize()
        ) {
            when (currentScreen) {
            is AppScreen.Splash -> {
                SplashScreen(
                    onSplashFinished = {
                        backStack = listOf(AppScreen.Onboarding)
                    }
                )
            }

            is AppScreen.Onboarding -> {
                val latest by produceState<ColoringDraft?>(null, coloringDraftRepo, coloringBookRepo) {
                    coloringDraftRepo.observeDrafts().collect {
                        value = coloringBookRepo.latestUnfinished(it.values)
                    }
                }
                OnboardingScreen(
                    continueColoring = {
                        latest?.let { draft ->
                            coloringBookRepo.getPageById(draft.pageId)?.let { page ->
                                ContinueColoring(page, draft) {
                                    backStack = backStack + AppScreen.ColoringStudio(page.id)
                                }
                            }
                        }
                    },
                    onSelectFreeScribble = {
                        tracker.trackEvent("mode_selected", mapOf("mode" to "free_scribble"))
                        backStack = backStack + AppScreen.FreeScribble
                    },
                    onSelectColoringBook = {
                        tracker.trackEvent("mode_selected", mapOf("mode" to "coloring_book"))
                        backStack = backStack + AppScreen.ColoringGallery
                    },
                    onSelectStencils = {
                        tracker.trackEvent("mode_selected", mapOf("mode" to "stencils"))
                        backStack = backStack + AppScreen.StencilGallery
                    },
                    onSelectFridge = {
                        tracker.trackEvent("mode_selected", mapOf("mode" to "fridge"))
                        backStack = backStack + AppScreen.FridgeGallery
                    }
                )
            }

            is AppScreen.FreeScribble -> {
                ScribbleScreen(
                    onNavigateBack = popBack,
                    artworkRepository = repository,
                    boardDraftRepository = draftRepository
                )
            }

            is AppScreen.ColoringGallery -> {
                ColoringGalleryScreen(
                    repository = coloringBookRepo,
                    draftRepository = coloringDraftRepo,
                    gridState = coloringGridState,
                    categoryScroll = categoryScroll,
                    selectedCategory = coloringCategory,
                    onSelectCategory = { coloringCategory = it },
                    onSelectPage = { pageId ->
                        tracker.trackEvent("coloring_page_selected")
                        backStack = backStack + AppScreen.ColoringStudio(pageId)
                    },
                    onNavigateBack = popBack
                )
            }

            is AppScreen.ColoringStudio -> {
                ColoringStudioScreen(
                    pageId = currentScreen.pageId,
                    openInNumbers = backStack.getOrNull(backStack.lastIndex - 1) == AppScreen.ColoringGallery &&
                        coloringCategory == InMemoryColoringBookRepository.CATEGORY_PAINT_BY_NUMBER,
                    onNavigateBack = popBack,
                    repository = coloringBookRepo,
                    draftRepository = coloringDraftRepo,
                    artworkRepository = repository
                )
            }

            is AppScreen.StencilGallery -> {
                StencilGalleryScreen(
                    onSelectStencil = { stencilId ->
                        tracker.trackEvent("stencil_selected")
                        backStack = backStack + AppScreen.StencilDrawing(stencilId)
                    },
                    onNavigateBack = popBack
                )
            }

            is AppScreen.StencilDrawing -> {
                StencilDrawingScreen(
                    stencilId = currentScreen.stencilId,
                    onNavigateBack = popBack,
                    artworkRepository = repository,
                    boardDraftRepository = draftRepository
                )
            }

            is AppScreen.FridgeGallery -> {
                FridgeGalleryScreen(
                    book = coloringBookRepo,
                    onOpenPage = { backStack = backStack + AppScreen.ColoringStudio(it) },
                    repository = repository,
                    onNavigateBack = popBack,
                    onStartNewDrawing = {
                        backStack = backStack + AppScreen.FreeScribble
                    }
                )
            }
        }
    }
}
}
