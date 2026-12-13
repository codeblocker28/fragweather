package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.Weather
import com.fragweather.app.data.WeightedTerm
import java.util.Locale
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

/**
 * Occasion-fit result: 0..100 fit, a fragrance-specific one-line tip for the
 * Detail insight callout, and a short [reason] naming the dominant driver
 * (shown right after the fit delta so point changes are explained).
 */
data class OccasionFit(val fit: Int, val tip: String, val reason: String = "")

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
        val (reason, tipText) = explain(occasion, perfume, accords, isAttar)
        return OccasionFit(fit, tipText, reason)
    }

    /**
     * Fragrance-specific occasion explanation: a short [reason] naming the
     * dominant score driver (shown beside the fit delta) and a full [tip]
     * sentence built from this fragrance's actual accords, sillage/5,
     * longevity/5, and day/night split — never a generic static line.
     * Spray/dab counts are never produced.
     */
    private fun explain(
        occasion: Occasion,
        perfume: Perfume?,
        accords: List<WeightedTerm>,
        isAttar: Boolean
    ): Pair<String, String> {
        val sillage = perfume?.sillageAvg ?: 0f
        val longevity = perfume?.longevityAvg ?: 0f
        fun fmt(v: Float) = String.format(Locale.US, "%.1f", v)
        val silTxt = if (sillage > 0f) "${fmt(sillage)}/5 sillage" else "unrated sillage"
        val lonTxt = if (longevity > 0f) "${fmt(longevity)}/5 longevity" else "unrated longevity"
        val dayTotal = (perfume?.day ?: 0) + (perfume?.night ?: 0)
        val dayPct = if (dayTotal > 0) (perfume!!.day * 100f / dayTotal).roundToInt() else null
        val nightPct = dayPct?.let { 100 - it }
        val dayTxt = if (dayPct != null) "$dayPct% Day – $nightPct% Night" else "day/night unrated"
        val topAccords = accords.take(3).joinToString(", ") { it.name.lowercase() }
        val top1 = accords.firstOrNull()?.name?.lowercase().orEmpty()
        val topTerms = accords.take(4).joinToString(" ") { it.name.lowercase() }
        fun any(vararg keys: String) = keys.any { it in topTerms }

        return when (occasion) {
            Occasion.ALL -> "" to ""
            Occasion.OFFICE -> when {
                sillage > 3.5f ->
                    "strong $silTxt fills a room" to
                        "For office hours, $silTxt projects far for close quarters — $dayTxt."
                any("oud", "amber", "smoky", "animalic", "boozy") ->
                    "heavy $top1 character reads strong indoors" to
                        "Heavy accords like $topAccords can overwhelm the office — $dayTxt balance matters."
                dayPct != null && dayPct >= 55 ->
                    "clean daytime balance at $dayPct% Day" to
                        "A daytime-leaning scent ($dayTxt) with $silTxt — non-overpowering reach for Office."
                sillage > 0f ->
                    "soft $silTxt keeps it office-close" to
                        "Soft projection ($silTxt) with $topAccords — subtle for Office."
                else ->
                    "office-close wear" to
                        "Unrated projection — wear it close for Office ($dayTxt)."
            }
            Occasion.CLASS -> when {
                (nightPct != null && nightPct >= 60) || any("smoky", "animalic", "leather", "oud") ->
                    "heavy evening accords feel strong for daytime class" to
                        "Evening-leaning accords ($topAccords, $dayTxt) can feel strong in daytime class — $silTxt."
                sillage > 3.4f ->
                    "strong $silTxt dominates a classroom" to
                        "Strong $silTxt may dominate class settings — $dayTxt."
                longevity > 0f && longevity < 2.5f ->
                    "short $lonTxt fades before evening" to
                        "Short $lonTxt — may fade through a full class day ($dayTxt)."
                dayPct != null && dayPct >= 55 ->
                    "versatile daytime balance ($dayPct% Day)" to
                        "Daytime-balanced ($dayTxt) with $silTxt — versatile for Class."
                else ->
                    "balanced all-day wear" to
                        "Balanced $silTxt and $lonTxt for Class ($dayTxt)."
            }
            Occasion.DATE -> when {
                sillage > 3.5f ->
                    "loud $silTxt overpowers close settings" to
                        "High $silTxt can overpower a close date setting — $dayTxt."
                any("vanilla", "amber", "spicy", "powdery", "iris", "woody", "musk") &&
                    (nightPct == null || nightPct >= 45) ->
                    "warm $top1 character, evening-leaning" to
                        "Warm, inviting accords ($topAccords) with $dayTxt — made for dates."
                longevity > 0f && longevity < 2.5f ->
                    "short $lonTxt may fade mid-date" to
                        "Short $lonTxt — apply fresh before dinner ($dayTxt)."
                else ->
                    "intimate $silTxt suits close settings" to
                        "Intimate $silTxt with $topAccords — warm & close for dates ($dayTxt)."
            }
            Occasion.PARTY -> when {
                sillage > 0f && sillage < 2.5f ->
                    "soft $silTxt fades fast in a crowd" to
                        "Soft $silTxt may not cut through noisy, crowded spaces — $dayTxt."
                sillage >= 3.2f ->
                    "bold $silTxt carries through noise" to
                        "Bold $silTxt with $topAccords — projects through a crowd ($dayTxt)."
                nightPct != null && nightPct < 40 ->
                    "daytime-leaning ($dayPct% Day) in a night setting" to
                        "Daytime-leaning profile ($dayTxt) — soft $silTxt for late nights."
                longevity > 0f && longevity < 2.5f ->
                    "short $lonTxt won't last the night" to
                        "Short $lonTxt against a long party night ($dayTxt)."
                else ->
                    "holds up for late nights" to
                        "Steady $silTxt and $lonTxt — holds up for Party nights ($dayTxt)."
            }
        }
    }
}
