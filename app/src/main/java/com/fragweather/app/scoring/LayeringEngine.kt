package com.fragweather.app.scoring

import com.fragweather.app.data.ConcentrationFamily
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeFormat
import com.fragweather.app.data.Weather
import java.time.LocalDate
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One bottle in a layering pair: the catalogue row plus how the user wears
 * it (spray vs attar/oil, concentration). [displayName] is the short label
 * used in application guidance, e.g. "Hawas Ice EDP".
 */
data class LayeringScent(
    val perfume: Perfume,
    val format: WardrobeFormat,
    val concentration: String
) {
    val displayName: String
        get() = listOf(perfume.name, concentration.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")

    companion object {
        fun fromPerfume(
            perfume: Perfume,
            format: WardrobeFormat =
                if (perfume.isAttarProduct) WardrobeFormat.ATTAR else WardrobeFormat.SPRAY,
            concentration: String = ConcentrationFamily.label(perfume)
        ): LayeringScent = LayeringScent(perfume, format, concentration)
    }
}

enum class LayeringVerdict(val label: String) {
    STRONG_SYNERGY("Strong Synergy"),
    BALANCED_BLEND("Balanced Blend"),
    EXPERIMENTAL("Experimental"),
    HEAVY_CLASH("Heavy Clash")
}

data class BlendedAccord(val name: String, val score: Int)

/**
 * Deterministic, zero-network layering analysis. [expectedProfile] always
 * holds exactly three bullets: Opening, Drydown, Watch-out / Spray Tip.
 */
data class LayeringResult(
    val base: LayeringScent,
    val top: LayeringScent,
    val compatibilityScore: Int,
    val verdict: LayeringVerdict,
    val weatherFitScore: Int,
    val weatherDescription: String?,
    val suggestedApplication: String,
    val combinedAccords: List<BlendedAccord>,
    val expectedProfile: List<String>,
    val warnings: List<String>,
    val communityBadge: String? = null,
    val communityInsight: String? = null,
    val personalBias: Int = 0,
    val weatherNote: String? = null
) {
    val verdictLabel: String get() = verdict.label
}

/**
 * 100% offline layering analyzer. Everything is derived from the catalogue
 * rows in perfumes.db (note pyramids, main accords, longevity/sillage
 * averages, attar-vs-spray) plus the current weather telemetry — no network,
 * no randomness: the same pair + weather always yields the same result.
 *
 * [LayeringScent] convention: [analyze] takes the base bottle (worn first —
 * the heavier/longer-lasting scent or an attar/oil) and the topper (layered
 * on top — the brighter/lighter spray).
 */
object LayeringEngine {

    private val FRESH_KEYS = listOf(
        "bergamot", "lemon", "citrus", "mandarin", "grapefruit", "orange", "lime",
        "pineapple", "apple", "pear", "melon", "peach", "plum", "currant",
        "aquatic", "watery", "green", "fresh", "aldehyd"
    )
    private val DEEP_KEYS = listOf(
        "oud", "agarwood", "smoky", "smoke", "birch", "incense", "woody",
        "sandalwood", "cedar", "vetiver", "patchouli", "amber", "vanilla",
        "tonka", "benzoin", "leather", "animalic", "myrrh", "labdanum", "balsamic"
    )
    /** Sharp marine only — generic "aquatic/fresh" does not clash (Hawas Ice is safe). */
    private val MARINE_SHARP_KEYS = listOf("calone", "marine", "ozonic", "sea notes", "oceanic")
    private val ANIMALIC_KEYS = listOf("animalic", "barnyard", "castoreum", "civet", "hyraceum")
    private val SWEET_KEYS = listOf(
        "vanilla", "tonka", "caramel", "honey", "candy", "sweet", "ambroxan", "ambrox",
        "sugar", "gourmand"
    )
    private val ANCHOR_KEYS = listOf(
        "bergamot", "white musk", "musk", "cedar", "amber", "vanilla",
        "cardamom", "cardamon", "sandalwood"
    )
    private const val MIN_TERM_SCORE = 8

    fun analyze(
        base: LayeringScent, top: LayeringScent, weather: Weather?,
        community: CommunityCalibration? = null, personalBias: Int = 0
    ): LayeringResult =
        analyze(
            base, top,
            weather?.apparentTemperatureC ?: weather?.temperatureC,
            weather?.humidityPercent,
            community, personalBias,
            weather?.windSpeedKmh
        )

    fun analyze(
        base: LayeringScent,
        top: LayeringScent,
        apparentTemperatureC: Double?,
        humidityPercent: Int?,
        community: CommunityCalibration? = null,
        personalBias: Int = 0,
        windSpeedKmh: Double? = null,
        date: LocalDate = LocalDate.now()
    ): LayeringResult {
        val baseTerms = termMap(base.perfume)
        val topTerms = termMap(top.perfume)

        val baseFresh = strength(baseTerms, FRESH_KEYS)
        val topFresh = strength(topTerms, FRESH_KEYS)
        val baseDeep = strength(baseTerms, DEEP_KEYS)
        val topDeep = strength(topTerms, DEEP_KEYS)

        val baseLongEff = effLong(base.perfume)
        val topLongEff = effLong(top.perfume)
        val baseSillEff = effSill(base.perfume)
        val topSillEff = effSill(top.perfume)
        val combinedSill = baseSillEff + topSillEff

        val dualNuclear =
            base.perfume.longevityAvg >= 4.2f && base.perfume.sillageAvg >= 4.2f &&
                top.perfume.longevityAvg >= 4.2f && top.perfume.sillageAvg >= 4.2f

        val warnings = mutableListOf<String>()
        var score = 62

        // Shared smoothing anchors bridge the two scents.
        val sharedAnchors = ANCHOR_KEYS.count { key ->
            hasTerm(baseTerms, key) && hasTerm(topTerms, key)
        }
        score += min(sharedAnchors * 4, 16)

        // Classic complementary structure: fresh topper over a deep base.
        when {
            topFresh >= 35 && baseDeep >= 35 -> score += 14
            baseFresh >= 35 && topDeep >= 35 -> {
                score += 4
                warnings += "Heavy-on-top layering can smother the base — try swapping the order."
            }
        }
        if (baseDeep >= 60 && topDeep >= 60 && min(topFresh, baseFresh) < 35) {
            score -= 10
            warnings += "Two heavy bases compete instead of blending."
        }
        if (baseFresh >= 60 && topFresh >= 60 && maxOf(baseDeep, topDeep) < 35) {
            score -= 6
            warnings += "All freshness with no anchor — the drydown may feel thin."
        }

        // Oil-first layering (attar base + spray topper) is the classic stack.
        if (base.format == WardrobeFormat.ATTAR && top.format == WardrobeFormat.SPRAY) {
            score += 8
        }

        // Performance balance.
        val moderate = { v: Double, lo: Double, hi: Double -> v in lo..hi }
        if (moderate(baseLongEff, 2.5, 4.2) && moderate(topLongEff, 2.5, 4.2) &&
            moderate(baseSillEff, 2.0, 4.2) && moderate(topSillEff, 2.0, 4.2)
        ) {
            score += 6
        } else if (
            (baseLongEff < 1.5 || topLongEff < 1.5) &&
            (baseLongEff >= 3.5 || topLongEff >= 3.5)
        ) {
            score += 3 // a weak topper over a strong base (or vice versa) still works
        }

        // Sharp marine/calone against animalic or heavy oud reads metallic/harsh.
        val baseMarine = hasAny(baseTerms, MARINE_SHARP_KEYS)
        val topMarine = hasAny(topTerms, MARINE_SHARP_KEYS)
        val baseAnimalic = hasAny(baseTerms, ANIMALIC_KEYS)
        val topAnimalic = hasAny(topTerms, ANIMALIC_KEYS)
        when {
            (baseMarine && topAnimalic) || (topMarine && baseAnimalic) -> {
                score -= 38
                warnings += "Marine vs. animalic clash: sharp calone/marine over animalic oud can read metallic and harsh."
            }
            (baseMarine && heavyOud(topTerms)) || (topMarine && heavyOud(baseTerms)) -> {
                score -= 18
                warnings += "Sharp aquatic over heavy oud can turn metallic — spray the fresh topper on clothing only."
            }
        }

        // Dual nuclear perfumers (both bottles are bombs) overload the nose.
        if (dualNuclear) {
            score -= 22
            warnings += "High olfactory fatigue / cloying risk: both bottles are nuclear performers."
        } else if (
            strength(baseTerms, SWEET_KEYS) >= 40 && strength(topTerms, SWEET_KEYS) >= 40 &&
            combinedSill >= 7.5
        ) {
            score -= 8
            warnings += "High olfactory fatigue / cloying risk: double sweetness builds fast."
        }
        if (combinedSill >= 8.2) {
            score -= 8
            warnings += "Projection overload: together they will announce themselves."
        }

        val communityCombo = community?.comboFor(base.perfume, top.perfume)
        val compatibility = (
            score.coerceIn(0, 100) + (communityCombo?.synergyBoost ?: 0) + personalBias
            ).coerceIn(0, 100)
        val verdict = when {
            compatibility >= 80 -> LayeringVerdict.STRONG_SYNERGY
            compatibility >= 62 -> LayeringVerdict.BALANCED_BLEND
            compatibility >= 45 -> LayeringVerdict.EXPERIMENTAL
            else -> LayeringVerdict.HEAVY_CLASH
        }

        // --- Weather fit: per-bottle suitability physics in today's air. ---
        // Compatibility is weather-independent chemistry; Today's Air Fit is
        // the sillage-weighted blend of each bottle's own ScoringEngine
        // total in today's RealFeel/humidity/wind, so a proven summer pair
        // collapses in winter air instead of inheriting a static ~92.
        val realFeel = apparentTemperatureC ?: 24.0
        val humidity = (humidityPercent ?: 65).toDouble()
        val hot = realFeel >= 30.0 || humidity >= 80.0
        var weatherNote: String? = null
        val weatherFit: Int
        if (apparentTemperatureC != null) {
            val scoringWeather = Weather(
                temperatureC = realFeel,
                apparentTemperatureC = realFeel,
                humidityPercent = humidityPercent ?: 65,
                windSpeedKmh = windSpeedKmh ?: 10.0,
                isDay = true,
                weatherCode = 0,
                latitude = 0.0,
                longitude = 0.0,
                fetchedAtMillis = 0L
            )
            val baseTotal = ScoringEngine.score(base.perfume, scoringWeather, date).total
            val topTotal = ScoringEngine.score(top.perfume, scoringWeather, date).total
            weatherFit = (((baseTotal * baseSillEff + topTotal * topSillEff) /
                (baseSillEff + topSillEff)).roundToInt()).coerceIn(0, 100)
            if (weatherFit < 65 && realFeel <= 16.0 && baseFresh + topFresh >= 35) {
                weatherNote = "Cool ${realFeel.roundToInt()}°C air mutes fresh citrus/fruity projection — best in warm weather"
            }
        } else {
            var fit = 96.0
            if (realFeel > 27.0) fit -= min((realFeel - 27.0) * 2.0, 36.0)
            if (humidity > 70.0) fit -= min((humidity - 70.0) * 0.3, 9.0)
            if (combinedSill > 6.0) fit -= min((combinedSill - 6.0) * 5.0, 20.0)
            if (realFeel >= 30.0 && combinedSill >= 7.0) fit -= 8.0
            if (realFeel >= 32.0 && dualNuclear) fit -= 6.0
            weatherFit = fit.roundToInt().coerceIn(20, 96)
        }
        if (hot && combinedSill >= 7.0) {
            warnings += "High heat and humidity push projection hard — cut trigger counts."
        }

        val suggested = suggestedApplication(base, top, baseSillEff, combinedSill, hot)
        val profile = expectedProfile(
            base, top, baseTerms, topTerms,
            baseFresh, topFresh, baseDeep,
            maxOf(baseLongEff, topLongEff), combinedSill, hot, warnings
        )

        return LayeringResult(
            base = base,
            top = top,
            compatibilityScore = compatibility,
            verdict = verdict,
            weatherFitScore = weatherFit,
            weatherDescription = if (apparentTemperatureC != null || humidityPercent != null) {
                "${realFeel.roundToInt()}° RealFeel · ${humidity.roundToInt()}% humidity"
            } else {
                null
            },
            suggestedApplication = suggested,
            combinedAccords = blendedAccords(base.perfume, top.perfume),
            expectedProfile = profile,
            warnings = warnings.distinct(),
            communityBadge = if (communityCombo != null) "Community-Proven Pair" else null,
            communityInsight = communityCombo?.insight?.takeIf { it.isNotBlank() },
            personalBias = personalBias,
            weatherNote = weatherNote
        )
    }

    private fun suggestedApplication(
        base: LayeringScent,
        top: LayeringScent,
        baseSillEff: Double,
        combinedSill: Double,
        hot: Boolean
    ): String {
        val baseSprays = if (hot || baseSillEff >= 4.0) 1 else 2
        val topSprayLabel = if (hot || combinedSill >= 7.5) "1 spray" else "1–2 sprays"
        fun sprays(count: Int) = if (count == 1) "1 spray" else "$count sprays"
        // Generated from the SELECTED bottles only. A matched combo's
        // curated `order` text names its own bottles and must never be
        // rendered verbatim for an unrelated selection.
        return when {
            base.format == WardrobeFormat.ATTAR && top.format == WardrobeFormat.SPRAY ->
                "1 dab ${base.displayName} on pulse points first, let settle 2 min, " +
                    "then $topSprayLabel ${top.displayName} on shirt"
            base.format == WardrobeFormat.SPRAY && top.format == WardrobeFormat.ATTAR ->
                "${sprays(baseSprays)} ${base.displayName} on chest first, let settle 2 min, " +
                    "then 1 dab ${top.displayName} on pulse points"
            base.format == WardrobeFormat.ATTAR && top.format == WardrobeFormat.ATTAR ->
                "1 dab ${base.displayName} on pulse points first, let settle 2 min, " +
                    "then 1 dab ${top.displayName} on a different pulse point"
            else ->
                "${sprays(baseSprays)} ${base.displayName} on chest/neck first, let settle 2 min, " +
                    "then $topSprayLabel ${top.displayName} on collar/wrists"
        }
    }

    private fun expectedProfile(
        base: LayeringScent,
        top: LayeringScent,
        baseTerms: Map<String, Int>,
        topTerms: Map<String, Int>,
        baseFresh: Int,
        topFresh: Int,
        baseDeep: Int,
        maxLongevity: Double,
        combinedSill: Double,
        hot: Boolean,
        warnings: List<String>
    ): List<String> {
        // Leads come from real accord weights first; note names only fill
        // gaps, so e.g. Hawas Ice's drydown leads with its first base note
        // (Musk), never a stray deep-keyed note like Amber.
        val baseAccordTerms = termMapOf(base.perfume.accords)
        val topAccordTerms = termMapOf(top.perfume.accords)
        val topLead = leadTerm(topAccordTerms, FRESH_KEYS)
            ?: top.perfume.notesTop.firstOrNull()?.name
            ?: top.perfume.accords.firstOrNull()?.name ?: "the top notes"
        val baseLead = leadTerm(baseAccordTerms, DEEP_KEYS)
            ?: base.perfume.notesBase.firstOrNull()?.name
            ?: base.perfume.accords.firstOrNull()?.name ?: "the base notes"

        val opening = if (topFresh >= 35) {
            "Opening: $topLead lifts the first minutes over $baseLead — bright up top, richer underneath."
        } else {
            "Opening: $topLead leads; dense and assertive from the first spray."
        }

        val longPhrase = when {
            maxLongevity >= 4.2 -> "all-day longevity"
            maxLongevity >= 3.5 -> "8+ hours"
            maxLongevity >= 2.5 -> "a full workday"
            else -> "a few hours"
        }
        val sillPhrase = when {
            combinedSill >= 6.0 -> "head-turning"
            combinedSill >= 4.0 -> "noticeable"
            else -> "close-to-skin"
        }
        val drydown =
            "Drydown: ${base.perfume.name}'s $baseLead carries the tail as $topLead fades — " +
                "$longPhrase with a $sillPhrase trail."

        val watchBody = when {
            warnings.isNotEmpty() -> "${warnings.first()} Keep trigger counts low."
            base.format == WardrobeFormat.ATTAR && top.format == WardrobeFormat.SPRAY ->
                "Dab the oil on pulse points first and spray the topper on clothing so the oil isn't smothered."
            hot ->
                "Heat pushes projection — spray clothing, keep triggers low, and skip pulse points."
            else ->
                "Refresh with the topper only; reapplying the base overloads the drydown."
        }
        return listOf(opening, drydown, "Watch-out / Spray Tip: $watchBody")
    }

    private fun blendedAccords(base: Perfume, top: Perfume): List<BlendedAccord> {
        var combined = combineAccords(base.accords, top.accords)
        if (combined.isEmpty()) {
            combined = combineAccords(
                base.notesTop + base.notesMiddle + base.notesBase,
                top.notesTop + top.notesMiddle + top.notesBase
            )
        }
        if (combined.isEmpty()) return emptyList()
        val maxSum = combined.values.maxOrNull() ?: return emptyList()
        if (maxSum <= 0) return emptyList()
        return combined.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(5)
            .map { (name, sum) -> BlendedAccord(name, (sum * 100.0 / maxSum).roundToInt().coerceIn(0, 100)) }
    }

    private fun combineAccords(
        base: List<com.fragweather.app.data.WeightedTerm>,
        top: List<com.fragweather.app.data.WeightedTerm>
    ): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        (base + top).forEach { term ->
            val key = norm(term.name)
            if (key.isNotBlank()) out[key] = (out[key] ?: 0) + term.score
        }
        return out
    }

    private fun termMapOf(terms: List<com.fragweather.app.data.WeightedTerm>): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        terms.forEach { term ->
            val key = norm(term.name)
            if (key.isNotBlank()) out[key] = maxOf(out[key] ?: 0, term.score)
        }
        return out
    }

    private fun termMap(perfume: Perfume): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        (perfume.accords + perfume.notesTop + perfume.notesMiddle + perfume.notesBase)
            .forEach { term ->
                val key = norm(term.name)
                if (key.isNotBlank()) {
                    out[key] = maxOf(out[key] ?: 0, term.score)
                }
            }
        return out
    }

    private fun norm(name: String): String =
        name.trim().trim(' ', '​', '﻿').lowercase().replace(Regex("\\s+"), " ").trim()

    private fun hasTerm(terms: Map<String, Int>, key: String): Boolean =
        terms.any { (term, score) -> score >= MIN_TERM_SCORE && term.contains(key) }

    private fun hasAny(terms: Map<String, Int>, keys: List<String>): Boolean =
        keys.any { key -> hasTerm(terms, key) }

    private fun strength(terms: Map<String, Int>, keys: List<String>): Int {
        var total = 0
        terms.forEach { (term, score) ->
            if (keys.any { term.contains(it) }) total += score
        }
        return min(total, 200)
    }

    private fun heavyOud(terms: Map<String, Int>): Boolean =
        terms.any { (term, score) ->
            score >= 65 && (term.contains("oud") || term.contains("agarwood"))
        }

    private fun leadTerm(terms: Map<String, Int>, keys: List<String>): String? =
        terms.entries
            .filter { (term, score) -> score >= MIN_TERM_SCORE && keys.any { term.contains(it) } }
            .maxByOrNull { it.value }?.key

    private fun effLong(perfume: Perfume): Double =
        if (perfume.longevityAvg > 0f) perfume.longevityAvg.toDouble() else 3.0

    private fun effSill(perfume: Perfume): Double =
        if (perfume.sillageAvg > 0f) perfume.sillageAvg.toDouble() else 2.5
}
