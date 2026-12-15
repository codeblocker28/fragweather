package com.fragweather.app.scoring

import com.fragweather.app.data.ConcentrationFamily
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WearFeedbackEntity
import kotlin.math.roundToInt

/**
 * Stable keys for personal wear feedback. Bottle feedback stores the bottle
 * key in primaryKey and "family:<dominant accord>" in secondaryKey; pair
 * feedback stores the base bottle key / topper bottle key. The same keys are
 * used when reading history back for bias, so matching is exact and offline.
 */
object WearFeedbackKeys {

    fun bottleKey(brand: String, name: String): String =
        normalizeBrand(brand) + "|" + ConcentrationFamily.baseKey(name.trim())

    fun bottleKey(perfume: Perfume): String = bottleKey(perfume.brand, perfume.name)

    fun familyKey(family: String?): String =
        if (family.isNullOrBlank()) "" else "family:${family.lowercase().trim()}"

    /** Dominant (first) accord family of a perfume, lowercase; null if none. */
    fun familyOf(perfume: Perfume): String? =
        perfume.accords.firstOrNull()?.name?.lowercase()?.trim()?.takeIf { it.isNotBlank() }

    internal fun normalizeBrand(brand: String): String =
        brand.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\s+"), " ")
}

/**
 * Bounded personal skin/climate bias in [-15, +15], computed purely from
 * local wear-feedback history. Exact bottle/pair matches weigh most; the
 * recorded accord family adds a lighter signal; feedback recorded far from
 * today's temperature/humidity band is dampened. Deterministic: the same
 * history + weather always yields the same bias.
 */
object WearFeedbackBias {

    const val MIN_BIAS = -15
    const val MAX_BIAS = 15

    fun bottleBias(
        feedback: List<WearFeedbackEntity>,
        perfume: Perfume,
        realFeelC: Double,
        humidityPercent: Int
    ): Int {
        val key = WearFeedbackKeys.bottleKey(perfume)
        val family = WearFeedbackKeys.familyKey(WearFeedbackKeys.familyOf(perfume))
        var total = 0.0
        for (row in feedback) {
            val weight = when {
                row.primaryKey == key -> 2.0
                family.isNotEmpty() && row.secondaryKey == family -> 1.0
                else -> continue
            }
            total += row.rating * weight * bandFactor(row, realFeelC, humidityPercent)
        }
        return total.roundToInt().coerceIn(MIN_BIAS, MAX_BIAS)
    }

    fun pairBias(
        feedback: List<WearFeedbackEntity>,
        base: Perfume,
        top: Perfume,
        realFeelC: Double,
        humidityPercent: Int
    ): Int {
        val baseKey = WearFeedbackKeys.bottleKey(base)
        val topKey = WearFeedbackKeys.bottleKey(top)
        var total = 0.0
        for (row in feedback) {
            val weight = when {
                row.primaryKey == baseKey && row.secondaryKey == topKey -> 3.0
                row.primaryKey == baseKey || row.primaryKey == topKey -> 1.0
                else -> continue
            }
            total += row.rating * weight * bandFactor(row, realFeelC, humidityPercent)
        }
        return total.roundToInt().coerceIn(MIN_BIAS, MAX_BIAS)
    }

    /** 1.0 in-band (+-5C / +-20% RH), 0.5 near-band (+-10C / +-35%), else 0.25. */
    internal fun bandFactor(row: WearFeedbackEntity, realFeelC: Double, humidityPercent: Int): Double {
        val dTemp = kotlin.math.abs(row.realFeelC - realFeelC)
        val dHum = kotlin.math.abs(row.humidity - humidityPercent)
        return when {
            dTemp <= 5.0 && dHum <= 20 -> 1.0
            dTemp <= 10.0 && dHum <= 35 -> 0.5
            else -> 0.25
        }
    }
}
