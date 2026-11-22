package com.draw.onme.domain.analytics

/**
 * Canonical names for funnel events that are emitted from more than one screen, so every
 * screen reports the same event name and GA4 funnels can be split by [Params.SOURCE].
 */
object AnalyticsEvents {
    const val DRAWING_STARTED = "drawing_started"
    const val PIN_TO_FRIDGE = "pin_to_fridge"
    const val COLORING_COMPLETED = "coloring_completed"
    const val COLORING_MODE_CHANGED = "coloring_mode_changed"
    const val COLORING_MODE_WALKTHROUGH_SHOWN = "coloring_mode_walkthrough_shown"
    const val COLORING_MODE_WALKTHROUGH_DISMISSED = "coloring_mode_walkthrough_dismissed"

    object Params {
        const val SOURCE = "source"
        const val COLORING_MODE = "coloring_mode"
        const val FROM_MODE = "from_mode"
        const val TO_MODE = "to_mode"
        const val RESUMED_DRAFT = "resumed_draft"
        const val STENCIL_ID = "stencil_id"
        const val PAGE_ID = "page_id"
        const val STROKE_COUNT = "stroke_count"
    }

    /** Values for [Params.SOURCE]; they match the emitting screen's `analyticsName`. */
    object Sources {
        const val FREE_SCRIBBLE = "free_scribble"
        const val STENCIL = "stencil_drawing"
        const val COLORING = "coloring_studio"
    }

    object ColoringModes {
        const val PAINT_BY_NUMBER = "paint_by_number"
        const val FREE = "free"
    }

    object UserProperties {
        const val ARTWORK_COUNT = "artwork_count"
    }

    /** Coarse buckets keep the user property low-cardinality and free of exact usage counts. */
    fun artworkCountBucket(count: Int): String = when {
        count <= 0 -> "0"
        count < 5 -> "1-4"
        count < 20 -> "5-19"
        else -> "20+"
    }
}
