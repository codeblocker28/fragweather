package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeItem
import com.fragweather.app.data.Weather
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

enum class Season(val label: String) { WINTER("Winter"), SPRING("Spring"), SUMMER("Summer"), AUTUMN("Autumn") }

data class ScoreBreakdown(
    /** 0..100 daily suitability */
    val total: Int,
    /** 40% component: seasonal community votes */
    val seasonal: Int,
    /** 35% component: RealFeel vs main-accord ideal temperature */
    val accordPhysics: Int,
    /** 25% component: humidity/wind projection adjustments */
    val projection: Int,
    val season: Season,
    /** Weighted ideal RealFeel (°C) implied by the main accords */
    val idealTemperatureC: Double,
    val notes: List<String>
)

/**
 * Daily suitability score:
 *   total = 0.40 * seasonal votes + 0.35 * accord physics + 0.25 * humidity/wind projection
 * All components are deterministic 0..100 scores derived from the catalogue
 * row (season votes + accord weights) and the current Open-Meteo reading.
 */
object ScoringEngine {

    fun seasonFor(date: LocalDate = LocalDate.now()): Season = when (date.monthValue) {
        12, 1, 2 -> Season.WINTER
        3, 4, 5 -> Season.SPRING
        6, 7, 8 -> Season.SUMMER
        else -> Season.AUTUMN
    }

    fun score(
        perfume: Perfume, weather: Weather, date: LocalDate = LocalDate.now(),
        calibration: CommunityCalibration? = null, personalBias: Int = 0
    ): ScoreBreakdown {
        val season = seasonFor(date)
        val seasonal = seasonalScore(perfume, season)
        val ideal = idealTemperature(perfume)
        val physics = accordPhysicsScore(weather.apparentTemperatureC, ideal)
        val (projection, notes) = projectionScore(perfume, weather)

        val communityMod = calibration?.climateModifierFor(
            perfume, weather.apparentTemperatureC, weather.humidityPercent
        ) ?: 0
        val total = ((0.40 * seasonal + 0.35 * physics + 0.25 * projection)
            .roundToInt() + communityMod + personalBias).coerceIn(0, 100)

        val allNotes = notes.toMutableList()
        allNotes.add(
            if (seasonal >= 70) "Community votes peak in ${season.label.lowercase()} for this one."
            else if (seasonal < 40) "Off-season for most voters today (${season.label})."
            else "${season.label} is a reasonable season for this fragrance."
        )
        allNotes.add(
            "Main accords sit best near ${ideal.roundToInt()}°C RealFeel; today feels like ${weather.apparentTemperatureC.roundToInt()}°C."
        )
        if (communityMod != 0) {
            allNotes.add(
                "Community calibration adjusts this bottle by ${if (communityMod > 0) "+" else ""}$communityMod for today's air."
            )
        }
        if (personalBias != 0) {
            allNotes.add(
                "Your wear history adjusts this by ${if (personalBias > 0) "+" else ""}$personalBias."
            )
        }
        return ScoreBreakdown(total, seasonal, physics, projection, season, ideal, allNotes)
    }

    /** Encodes user-picked accords as catalogue-style pipe weights: 100, 80, 60, ... */
    fun encodeCustomAccords(accords: List<String>): String =
        accords.mapIndexed { index, accord -> "${accord.trim().lowercase()}:${100 - index * 20}" }
            .joinToString("|")

    fun customAccordTerms(item: WardrobeItem): List<com.fragweather.app.data.WeightedTerm> =
        Perfume.parseWeighted(item.customAccords)

    /**
     * Scores a wardrobe bottle with the same 40/35/25 engine.
     * Catalogue bottles score from their perfumes row (real season votes +
     * real accords). Custom bottles (perfumeId = 0, or carrying custom
     * accords) score from a synthetic row built from the user's declared
     * accords + primary season, so they rank on Home automatically:
     * primary season gets 100 synthetic votes vs 10 for each other season
     * (100 in-season, ~14 off-season); ALL_SEASON gets 25/25/25/25 (65).
     */
    fun scoreWardrobe(
        item: WardrobeItem,
        cataloguePerfume: Perfume?,
        weather: Weather,
        date: LocalDate = LocalDate.now(),
        calibration: CommunityCalibration? = null,
        personalBias: Int = 0
    ): ScoreBreakdown {
        val useCustom = item.customAccords.isNotBlank() || cataloguePerfume == null
        if (!useCustom) return score(cataloguePerfume!!, weather, date, calibration, personalBias)

        val (winter, spring, summer, autumn) = when (item.primarySeason.uppercase()) {
            "WINTER" -> listOf(100, 10, 10, 10)
            "SPRING" -> listOf(10, 100, 10, 10)
            "SUMMER" -> listOf(10, 10, 100, 10)
            "FALL", "AUTUMN" -> listOf(10, 10, 10, 100)
            else -> listOf(25, 25, 25, 25) // ALL_SEASON
        }
        val synthetic = Perfume(
            id = item.perfumeId,
            name = item.name,
            brand = item.brand,
            winter = winter, spring = spring, summer = summer, autumn = autumn,
            people = 100,
            accordsRaw = item.customAccords.ifBlank { "aromatic:100" }
        )
        return score(synthetic, weather, date, calibration, personalBias)
    }

    fun seasonalScore(perfume: Perfume, season: Season): Int {
        val votes = listOf(perfume.winter, perfume.spring, perfume.summer, perfume.autumn)
        val total = votes.sum()
        if (total <= 0 || perfume.people <= 0) return 50 // neutral: no signal
        val current = when (season) {
            Season.WINTER -> perfume.winter
            Season.SPRING -> perfume.spring
            Season.SUMMER -> perfume.summer
            Season.AUTUMN -> perfume.autumn
        }
        val share = current.toDouble() / total.toDouble()
        val best = votes.maxOrNull() ?: 1
        val absolute = min(100.0, share * 200.0) // 50% share => 100
        val relative = if (best > 0) current.toDouble() / best * 100.0 else 50.0
        return (0.7 * absolute + 0.3 * relative).roundToInt().coerceIn(0, 100)
    }

    /**
     * Ideal RealFeel per accord family, weighted by the top-3 accords.
     * Fresh families want heat (they bloom and project in warmth);
     * dense families want cold (heat turns them cloying).
     */
    fun idealTemperature(perfume: Perfume): Double {
        val top = perfume.accords.take(3)
        if (top.isEmpty()) return 22.0
        var weighted = 0.0
        var weightSum = 0.0
        for (term in top) {
            val ideal = idealForAccord(term.name.lowercase())
            weighted += ideal * term.score
            weightSum += term.score
        }
        return if (weightSum > 0) weighted / weightSum else 22.0
    }

    private fun idealForAccord(accord: String): Double = when {
        containsAny(accord, "citrus", "aquatic", "fresh", "green", "marine", "ozonic", "herbal") -> 28.0
        containsAny(accord, "fruity", "tropical", "melon", "coconut") -> 26.0
        containsAny(accord, "white floral", "floral", "yellow floral", "violet") -> 22.0
        containsAny(accord, "sweet", "honey", "vanilla", "gourmand", "caramel") -> 18.0
        containsAny(accord, "woody", "aromatic", "lavender", "sage", "rosemary", "spicy", "aromatic spicy", "fresh spicy") -> 17.0
        containsAny(accord, "powdery", "musky", "musk", "iris", "aldehyde", "clean") -> 16.0
        containsAny(accord, "amber", "animalic", "leather", "tobacco", "oud", "patchouli", "earthy", "smoky", "incense", "balsamic") -> 12.0
        else -> 21.0
    }

    fun accordPhysicsScore(apparentC: Double, idealC: Double): Int {
        // 4 points lost per °C away from the accords' ideal RealFeel.
        return (100.0 - abs(apparentC - idealC) * 4.0).roundToInt().coerceIn(0, 100)
    }

    /** Humidity / wind projection: starts at 60, adjusted ±40 by accord family fit. */
    fun projectionScore(perfume: Perfume, weather: Weather): Pair<Int, MutableList<String>> {
        var score = 60.0
        val notes = mutableListOf<String>()
        val topAccords = perfume.accords.take(3).joinToString(" ") { it.name.lowercase() }
        val isFresh = containsAny(topAccords, "citrus", "aquatic", "fresh", "green", "marine")
        val isHeavy = containsAny(topAccords, "amber", "vanilla", "powdery", "animalic", "leather", "sweet", "woody")
        val isDelicate = containsAny(topAccords, "floral", "white floral", "powdery", "musky", "aldehyde")

        when {
            weather.humidityPercent >= 75 -> {
                if (isFresh) { score += 18; notes.add("Humid air boosts fresh projection.") }
                if (isHeavy) { score -= 14; notes.add("High humidity makes heavy accords feel dense.") }
            }
            weather.humidityPercent <= 35 -> {
                if (isHeavy) { score += 10; notes.add("Dry air keeps dense accords wearable.") }
                if (isFresh) { score -= 8; notes.add("Very dry air flattens fresh top notes quickly.") }
            }
            else -> notes.add("Mid-range humidity (${weather.humidityPercent}%) — no projection penalty.")
        }

        when {
            weather.windSpeedKmh >= 25.0 -> {
                if (isHeavy) { score += 16; notes.add("Wind carries woody/amber sillage well today.") }
                if (isDelicate) { score -= 16; notes.add("Strong wind (${weather.windSpeedKmh.roundToInt()} km/h) strips delicate florals.") }
            }
            weather.windSpeedKmh <= 6.0 -> {
                if (isDelicate) { score += 12; notes.add("Still air lets soft florals/musks sit close and clean.") }
                if (isHeavy) { score -= 8; notes.add("Calm air can make heavy accords feel stuffy.") }
            }
            else -> notes.add("Moderate wind (${weather.windSpeedKmh.roundToInt()} km/h) — projection stays balanced.")
        }
        return score.roundToInt().coerceIn(0, 100) to notes
    }

    /** Fragrance-note chips recommended purely from current conditions (home hero). */
    fun recommendedNotes(weather: Weather): List<String> {
        val apparent = weather.apparentTemperatureC
        val base = when {
            apparent >= 30.0 -> listOf("Citrus", "Bergamot", "Aquatic", "Green Notes", "Mint")
            apparent >= 23.0 -> listOf("Fresh Spicy", "Fruity", "White Floral", "Bergamot")
            apparent >= 16.0 -> listOf("Woody", "Aromatic", "Floral", "Lavender")
            else -> listOf("Amber", "Vanilla", "Spicy", "Leather", "Woody")
        }
        val extra = mutableListOf<String>()
        if (weather.humidityPercent >= 75 && "Aquatic" !in base) extra.add("Aquatic")
        if (weather.humidityPercent <= 35 && "Powdery" !in base) extra.add("Powdery")
        if (weather.windSpeedKmh >= 25.0 && "Woody" !in base) extra.add("Woody")
        return (base + extra).distinct().take(6)
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}
