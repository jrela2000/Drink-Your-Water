package com.aistudio.drinkyourwater.hydra.water

import com.aistudio.drinkyourwater.hydra.data.model.UserProfile
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How water amounts are shown. Amounts are always stored in milliliters. Same choices and
 * defaults as the iOS app's VolumeUnit.
 */
enum class VolumeUnit(val id: String, val title: String) {
    OUNCES("oz", "Ounces (oz)"),
    MILLILITERS("ml", "Milliliters (ml)");

    val defaultGlassMl: Int get() = if (this == OUNCES) ml(fromOunces = 8) else 250
    val defaultGoalMl: Int get() = if (this == OUNCES) ml(fromOunces = 64) else 2000

    /** Amount buttons on the check-in screen. */
    val quickAmountsMl: List<Int>
        get() = if (this == OUNCES) listOf(4, 8, 12, 16).map { ml(it) } else listOf(150, 250, 330, 500)

    val glassChoicesMl: List<Int>
        get() = if (this == OUNCES) listOf(4, 6, 8, 10, 12, 16, 20, 24).map { ml(it) }
        else listOf(150, 200, 250, 300, 330, 400, 500, 750)

    val goalChoicesMl: List<Int>
        get() = if (this == OUNCES) (32..128 step 8).map { ml(it) } else (1000..4000 step 250).toList()

    /** "8 oz" or "250 ml" (1,000 ml and up as liters, e.g. "1.5 L"). */
    fun format(ml: Int): String = when (this) {
        OUNCES -> "${(ml / ML_PER_OUNCE).roundToInt()} oz"
        MILLILITERS -> if (ml >= 1000) {
            val liters = String.format(Locale.US, "%.2f", ml / 1000.0).trimEnd('0').trimEnd('.')
            "$liters L"
        } else "$ml ml"
    }

    /** The choice in [choices] closest to [ml], so switching units lands on a tidy value. */
    fun nearest(ml: Int, choices: List<Int>): Int = choices.minByOrNull { abs(it - ml) } ?: ml

    companion object {
        const val ML_PER_OUNCE = 29.5735

        fun ml(fromOunces: Int): Int = (fromOunces * ML_PER_OUNCE).roundToInt()

        fun fromId(id: String?): VolumeUnit? = entries.firstOrNull { it.id == id }

        /** US-style locales get ounces; everyone else gets milliliters. */
        fun localeDefault(locale: Locale = Locale.getDefault()): VolumeUnit =
            if (locale.country in setOf("US", "LR", "MM")) OUNCES else MILLILITERS
    }
}

// Water settings are nullable columns (added in database version 3); null means "not chosen
// yet", which resolves to the locale's defaults.
val UserProfile.unit: VolumeUnit get() = VolumeUnit.fromId(volumeUnit) ?: VolumeUnit.localeDefault()
val UserProfile.glassMl: Int get() = glassSizeMl ?: unit.defaultGlassMl
val UserProfile.goalMl: Int get() = dailyGoalMl ?: unit.defaultGoalMl
