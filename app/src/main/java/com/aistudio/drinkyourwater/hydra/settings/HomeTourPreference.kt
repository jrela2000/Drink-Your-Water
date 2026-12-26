package com.aistudio.drinkyourwater.hydra.settings

import android.content.Context

/**
 * Whether the first-run tour of the Home screen has been seen or skipped. Stored per device,
 * like Strict Mode, so the database schema doesn't change.
 */
object HomeTourPreference {
    private const val PREFS = "device_preferences"
    private const val KEY_SEEN = "home_tour_seen"

    fun isSeen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false)

    fun setSeen(context: Context, seen: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SEEN, seen)
            .apply()
    }
}
