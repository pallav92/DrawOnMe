package com.draw.onme.domain.repository

/**
 * In-memory test double for [ColoringPreferencesRepository].
 */
class FakeColoringPreferencesRepository(
    var hasSeen: Boolean = false
) : ColoringPreferencesRepository {

    override fun hasSeenModeWalkthrough(): Boolean = hasSeen

    override fun setHasSeenModeWalkthrough(seen: Boolean) {
        hasSeen = seen
    }
}
