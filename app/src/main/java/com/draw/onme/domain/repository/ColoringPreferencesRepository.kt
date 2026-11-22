package com.draw.onme.domain.repository

/**
 * Repository interface managing user preferences and first-time walkthrough flags
 * for the Coloring Book Studio.
 *
 * Keeps the domain layer free of Android framework dependencies.
 */
interface ColoringPreferencesRepository {
    /**
     * Returns true if the user has already viewed or dismissed the coloring mode walkthrough.
     */
    fun hasSeenModeWalkthrough(): Boolean

    /**
     * Updates the status of whether the user has viewed the coloring mode walkthrough.
     */
    fun setHasSeenModeWalkthrough(seen: Boolean)
}
