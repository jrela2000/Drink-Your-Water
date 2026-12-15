package com.aistudio.drinkyourwater.hydra.billing

import android.content.Context
import com.aistudio.drinkyourwater.hydra.data.model.Framework

/**
 * Custom habits made before paid plans existed stay free and don't count toward a plan's limit
 * (same rule as the iPhone app). The first time a paywall build runs, the ids of the custom
 * frameworks already on the phone are recorded here. Stored per device, like Strict Mode, so the
 * database schema doesn't change.
 */
object Grandfathering {
    private const val PREFS = "device_preferences"
    private const val KEY_RECORDED = "grandfathered_recorded"
    private const val KEY_IDS = "grandfathered_framework_ids"

    fun ids(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_IDS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    /** Records the existing custom frameworks once; later calls do nothing. Returns the ids. */
    fun recordOnce(context: Context, frameworks: List<Framework>): Set<Long> {
        val prefs = prefs(context)
        if (prefs.getBoolean(KEY_RECORDED, false)) return ids(context)
        val existing = frameworks.filter { !it.isWater }.map { it.id }.toSet()
        prefs.edit()
            .putStringSet(KEY_IDS, existing.map(Long::toString).toSet())
            .putBoolean(KEY_RECORDED, true)
            .apply()
        return existing
    }

    /** After Delete All Data: framework ids can be reused, so nothing stays grandfathered. */
    fun clear(context: Context) {
        prefs(context).edit().putStringSet(KEY_IDS, emptySet()).putBoolean(KEY_RECORDED, true).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
