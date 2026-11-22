package com.draw.onme.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.draw.onme.domain.repository.ColoringPreferencesRepository

/**
 * SharedPreferences-backed implementation of [ColoringPreferencesRepository].
 * Safely persists whether the child or parent has seen the Coloring Mode walkthrough
 * across app launches.
 */
class SharedPreferencesColoringPreferencesRepository(
    context: Context
) : ColoringPreferencesRepository {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun hasSeenModeWalkthrough(): Boolean {
        return prefs.getBoolean(KEY_HAS_SEEN_MODE_WALKTHROUGH, false)
    }

    override fun setHasSeenModeWalkthrough(seen: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_SEEN_MODE_WALKTHROUGH, seen).apply()
    }

    companion object {
        const val PREFS_NAME: String = "draw_on_me_coloring_prefs"
        const val KEY_HAS_SEEN_MODE_WALKTHROUGH: String = "has_seen_coloring_mode_walkthrough"
    }
}
