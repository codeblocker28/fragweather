package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.Weather
import com.fragweather.app.data.WeightedTerm
import kotlin.math.roundToInt

/**
 * Occasion mode for the Home pill row + Detail suitability card.
 *
 * When an occasion other than [ALL] is selected, the *displayed* score is
 * blended: `displayed = 70% weather suitability + 30% occasion fit`
 * (clamped 0..100), and the ranked wardrobe re-sorts by that blended
 * number. With [ALL] selected the existing 40/35/25 weather score is
 * shown and sorted by, completely unchanged.
 *
 * Occasion fit (0..100, base 50) is derived only from metadata already in
 * `perfumes.db` — sillage/longevity averages, day vs night vote counts,
 * main accords — plus the wardrobe format (Spray vs Attar/Oil) and live
 * weather. No catalogue schema change is needed.
 */
enum class Occasion(val label: String) {
    ALL("All"),
    OFFICE("Office"),
    CLASS("Class"),
    DATE("Date"),
    PARTY("Party")
}

/** Occasion-fit result: 0..100 fit plus a one-line application tip. */
data class OccasionFit(val fit: Int, val tip: String)

object OccasionEngine {

    /** 70% weather suitability + 30% occasion fit, clamped 0..100. */
    fun blendedTotal(weatherTotal: Int, fit: Int): Int =
        (0.70 * weatherTotal + 0.30 * fit).roundToInt().coerceIn(0, 100)

    /**
     * Fit of one fragrance for [occasion]. [perfume] is null for custom
     * bottles (sillage/longevity/day-night components then skip neutrally).
     * [isAttar] comes from the wardrobe format (or the Detail format picker).
     * Returns fit 50 + empty tip for [Occasion.ALL] (callers skip blending).
     */
    fun fit(
        occasion: Occasion,
        perfume: Perfume?,
        accords: List<WeightedTerm>,
        isAttar: Boolean,
        weather: Weather
    ): OccasionFit {
        if (occasion == Occasion.ALL) return OccasionFit(50, "")

        var score = 50.0
        val sillage = perfume?.sillageAvg ?: 0f
        val longevity = perfume?.longevityAvg ?: 0f
        val hasSillage = sillage > 0f
        val hasLongevity = longevity > 0f
        val dayTotal = (perfume?.day ?: 0) + (perfume?.night ?: 0)
        val dayShare = if (dayTotal > 0) (perfume!!.day.toDouble() / dayTotal) else null
        val nightShare = dayShare?.let { 1.0 - it }

        val topTerms = accords.take(4).joinToString(" ") { it.name.lowercase() }
        fun anyTerm(vararg keys: String) = keys.any { it in topTerms }
        val top1 = accords.firstOrNull()?.name?.lowercase().orEmpty()

        when (occasion) {
            Occasion.OFFICE -> {
                // Soft-to-moderate sillage, clean daytime scents.
                if (hasSillage) score += when {
                    sillage <= 2.0f -> 16.0
                    sillage <= 2.8f -> 12.0
                    sillage <= 3.5f -> -8.0
                    else -> -18.0 // beast-mode projection penalized
                }
                if (anyTerm("citrus", "aquatic", "green", "aromatic", "powdery", "musky", "clean")) score += 8.0
                if (anyTerm("oud", "amber", "smoky", "animalic", "boozy")) score -= 12.0
                if (dayShare != null) score += when {
                    dayShare >= 0.55 -> 8.0
                    dayShare <= 0.40 -> -8.0
                    else -> 0.0
                }
                if (isAttar) score -= 6.0
                if (weather.windSpeedKmh >= 25.0 && hasSillage && sillage > 3.5f) score -= 6.0
            }
            Occasion.CLASS -> {
                // Versatile moderate projection, solid longevity, daytime.
                if (hasSillage) score += when {
                    sillage in 2.2f..3.4f -> 14.0
                    sillage < 2.2f -> -8.0
                    else -> -12.0
                }
                if (hasLongevity) score += when {
                    longevity >= 3.5f -> 8.0
                    longevity < 2.5f -> -6.0
                    else -> 0.0
                }
                if (anyTerm("fresh", "fruity", "aromatic", "citrus", "woody")) score += 8.0
                if (anyTerm("smoky", "animalic", "amber", "leather")) score -= 12.0
                if (dayShare != null) score += when {
                    dayShare >= 0.55 -> 8.0
                    dayShare <= 0.40 -> -6.0
                    else -> 0.0
                }
                if (isAttar) score -= 3.0
            }
            Occasion.DATE -> {
                // Intimate-to-moderate, lingering, warm/inviting, evening.
                if (hasSillage) score += when {
                    sillage in 2.3f..3.5f -> 12.0
                    sillage < 2.3f -> -6.0
                    else -> -14.0 // over-projecting kills intimacy
                }
                if (hasLongevity) score += when {
                    longevity >= 3.8f -> 12.0
                    longevity >= 3.2f -> 6.0
                    longevity < 2.5f -> -6.0
                    else -> 0.0
                }
                if (anyTerm("vanilla", "amber", "spicy", "powdery", "iris", "woody", "musk")) score += 10.0
                if (nightShare != null) score += when {
                    nightShare >= 0.55 -> 10.0
                    nightShare <= 0.40 -> -8.0
                    else -> 0.0
                }
                val top2 = accords.take(2).joinToString(" ") { it.name.lowercase() }
                if (top2.contains("animalic") || top2.contains("smoky")) score -= 12.0
                if (isAttar) score += 6.0 // attars wear close and warm
            }
            Occasion.PARTY -> {
                // High sillage, bold accords, night votes.
                if (hasSillage) score += when {
                    sillage >= 3.2f -> 16.0
                    sillage >= 2.8f -> 6.0
                    sillage < 2.2f -> -16.0
                    else -> 0.0
                }
                if (hasLongevity && longevity >= 3.2f) score += 6.0
                if (anyTerm("sweet", "amber", "leather", "oud", "tobacco", "spicy")) score += 10.0
                if (nightShare != null) score += when {
                    nightShare >= 0.55 -> 10.0
                    nightShare <= 0.40 -> -6.0
                    else -> 0.0
                }
                // Weak skin-scent citrus colognes fade in crowds.
                if (hasSillage && sillage < 2.5f && (top1.contains("citrus") || top1.contains("aquatic"))) score -= 14.0
                if (isAttar) score += 2.0 // concentrated oils last through the night
            }
            Occasion.ALL -> Unit // handled above
        }

        val fit = score.roundToInt().coerceIn(0, 100)
        return OccasionFit(fit, tip(occasion, isAttar, sillage))
    }

    /** One-line application guidance, format- and projection-aware. */
    fun tip(occasion: Occasion, isAttar: Boolean, sillage: Float): String {
        if (occasion == Occasion.ALL) return ""
        return if (isAttar) {
            when (occasion) {
                Occasion.OFFICE -> "1–2 dabs on wrists · subtle for Office"
                Occasion.CLASS -> "1 dab behind each ear · balanced for Class"
                Occasion.DATE -> "1–2 dabs · warm & close for Date"
                Occasion.PARTY -> "2–3 dabs · project for Party"
                Occasion.ALL -> ""
            }
        } else {
            when (occasion) {
                Occasion.OFFICE ->
                    if (sillage > 3.2f) "1 spray on pulse points · subtle for Office"
                    else "2 sprays on pulse points · subtle for Office"
                Occasion.CLASS ->
                    if (sillage > 3.4f) "1 spray · balanced for Class"
                    else "2 sprays on pulse points · balanced for Class"
                Occasion.DATE ->
                    if (sillage > 3.5f) "1 spray · warm & close for Date"
                    else "2 sprays on pulse points · warm & close for Date"
                Occasion.PARTY ->
                    if (sillage > 0f && sillage < 2.5f) "3–4 sprays · project for Party"
                    else "3 sprays on pulse points · project for Party"
                Occasion.ALL -> ""
            }
        }
    }
}
