package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeFormat
import com.fragweather.app.data.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Offline layering engine: complementary fresh-over-deep stacks score high,
 * attar oil goes on pulse points before a clothing spray, and marine/animalic
 * clashes plus dual nuclear bombs are penalized with explicit warnings.
 * Fixtures mirror real perfumes.db rows (Hawas Ice 89050, Supremacy Incense
 * 64372) so the assertions track catalogue data, not invented profiles.
 */
class LayeringEngineTest {

    private fun perfume(
        id: Long, name: String, brand: String,
        longevity: Float, sillage: Float,
        accords: String, top: String = "", middle: String = "", baseNotes: String = ""
    ) = Perfume(
        id = id, name = name, brand = brand,
        longevityAvg = longevity, sillageAvg = sillage,
        accordsRaw = accords, notesTopRaw = top,
        notesMiddleRaw = middle, notesBaseRaw = baseNotes
    )

    // perfumes.db id 89050 (Rasasi, 2023): fruity/citrus fresh topper.
    private val hawasIce = perfume(
        89050, "Hawas Ice", "Rasasi", 3.81f, 2.72f,
        accords = "fruity:100|citrus:89|sweet:39|fresh:34|aromatic:32|musky:29|powdery:27",
        top = "Apple:88|Italian Lemon:60|Sicilian Bergamot:56",
        middle = "Plum:100|Orange Blossom:20|Cardamon:6",
        baseNotes = "Musk:36|Amber:20|Driftwood:4|Moss:0"
    )

    // perfumes.db id 64372 (Afnan): smoky/amber/oud base (Supremacy family).
    private val supremacyIncense = perfume(
        64372, "Supremacy Incense", "Afnan", 4.09f, 2.98f,
        accords = "amber:100|smoky:85|fresh spicy:55|woody:48|warm spicy:45|oud:42|balsamic:39",
        top = "Oregano:62|Spices:56|Bergamot:0",
        middle = "Opoponax:49|Amber:36|Labdanum:25",
        baseNotes = "Smoke:100|Agarwood (Oud):48|Leather:31|Patchouli:22"
    )

    private val mildWeather = Weather(
        temperatureC = 22.0, apparentTemperatureC = 22.0, humidityPercent = 60,
        windSpeedKmh = 10.0, isDay = true, weatherCode = 0,
        latitude = 23.81, longitude = 90.41, fetchedAtMillis = 0L
    )

    @Test
    fun `fresh fruity topper over smoky woody base scores strong synergy`() {
        val result = LayeringEngine.analyze(
            base = LayeringScent.fromPerfume(supremacyIncense),
            top = LayeringScent.fromPerfume(hawasIce),
            weather = mildWeather
        )
        assertTrue("score=${result.compatibilityScore}", result.compatibilityScore >= 80)
        assertEquals(LayeringVerdict.STRONG_SYNERGY, result.verdict)
        assertTrue("air=${result.weatherFitScore}", result.weatherFitScore >= 80)

        val blended = result.combinedAccords.map { it.name }
        assertEquals(5, blended.size)
        assertTrue(blended.any { it.contains("citrus") || it.contains("fruity") })
        assertTrue(blended.any { it.contains("smoky") || it.contains("amber") || it.contains("woody") })

        // Application order respects base -> top.
        val order = result.suggestedApplication
        assertTrue(order.indexOf("Supremacy Incense") in 0 until order.indexOf("Hawas Ice"))
        assertTrue(result.expectedProfile.size == 3)
    }

    @Test
    fun `attar base under vanilla spray gives pulse-point oil then clothing spray`() {
        val attar = perfume(
            108760, "Musk Tahara Royale", "Hekayat Attar", 3.6f, 2.2f,
            accords = "powdery:100|floral:76|vanilla:54|musky:54|honey:54|sweet:43",
            top = "Rose:60",
            middle = "Musk:80|Vanilla:70",
            baseNotes = "White Musk:90|Powdery Notes:60"
        )
        val vanillaSpray = perfume(
            991, "Warm Vanilla Amber", "Test", 3.4f, 2.8f,
            accords = "vanilla:100|amber:90|sweet:70|woody:40",
            top = "Bergamot:50",
            middle = "Vanilla:80",
            baseNotes = "Amber:90|Sandalwood:60|Musk:40"
        )
        val result = LayeringEngine.analyze(
            base = LayeringScent(attar, WardrobeFormat.ATTAR, "Pure Oil"),
            top = LayeringScent.fromPerfume(vanillaSpray),
            apparentTemperatureC = 24.0, humidityPercent = 60
        )
        assertTrue(result.suggestedApplication.contains("pulse point"))
        assertTrue(result.suggestedApplication.contains("clothing"))
        assertTrue(
            result.suggestedApplication.indexOf("Musk Tahara Royale") <
                result.suggestedApplication.indexOf("Warm Vanilla Amber")
        )
        assertTrue("score=${result.compatibilityScore}", result.compatibilityScore >= 75)
    }

    @Test
    fun `sharp aquatic over animalic oud is a heavy clash`() {
        val heavyOud = perfume(
            2, "Barnyard Beast Oud", "Test", 4.0f, 3.8f,
            accords = "oud:100|animalic:90|leather:80|smoky:70",
            top = "Saffron:50",
            middle = "Agarwood (Oud):90",
            baseNotes = "Castoreum:85|Leather:70"
        )
        val sharpAquatic = perfume(
            3, "Sharp Marine Splash", "Test", 3.0f, 3.0f,
            accords = "calone:100|marine:90|aquatic:80|citrus:60",
            top = "Calone:90|Sea Notes:80|Bergamot:40",
            middle = "Ozonic:70",
            baseNotes = "Amber:20"
        )
        val result = LayeringEngine.analyze(
            base = LayeringScent.fromPerfume(heavyOud),
            top = LayeringScent.fromPerfume(sharpAquatic),
            apparentTemperatureC = 24.0, humidityPercent = 60
        )
        assertEquals(LayeringVerdict.HEAVY_CLASH, result.verdict)
        assertTrue("score=${result.compatibilityScore}", result.compatibilityScore < 50)
        assertTrue(result.warnings.any { it.contains("metallic", ignoreCase = true) })
    }

    @Test
    fun `dual nuclear sweet bombs in high heat overload with cloying warning`() {
        val bombA = perfume(
            4, "Sweet Bomb A", "Test", 4.4f, 4.4f,
            accords = "vanilla:100|tonka:90|amber:85|caramel:70",
            baseNotes = "Vanilla:95|Tonka Bean:90|Amber:80"
        )
        val bombB = perfume(
            5, "Sweet Bomb B", "Test", 4.3f, 4.3f,
            accords = "sweet:100|honey:90|ambroxan:85|vanilla:80",
            top = "Honey:85",
            middle = "Vanilla:90",
            baseNotes = "Ambroxan:80"
        )
        val result = LayeringEngine.analyze(
            base = LayeringScent.fromPerfume(bombA),
            top = LayeringScent.fromPerfume(bombB),
            apparentTemperatureC = 33.0, humidityPercent = 85
        )
        assertTrue(
            "warnings=${result.warnings}",
            result.warnings.any { it.contains("High olfactory fatigue / cloying risk") }
        )
        assertTrue("score=${result.compatibilityScore}", result.compatibilityScore < 50)
        assertTrue("air=${result.weatherFitScore}", result.weatherFitScore < 60)
    }

    @Test
    fun `mild weather allows full sprays while hot weather cuts triggers`() {
        val mild = LayeringEngine.analyze(
            LayeringScent.fromPerfume(supremacyIncense),
            LayeringScent.fromPerfume(hawasIce),
            apparentTemperatureC = 22.0, humidityPercent = 60
        )
        val hot = LayeringEngine.analyze(
            LayeringScent.fromPerfume(supremacyIncense),
            LayeringScent.fromPerfume(hawasIce),
            apparentTemperatureC = 33.0, humidityPercent = 85
        )
        assertTrue(mild.suggestedApplication.contains("2 sprays"))
        assertTrue(hot.suggestedApplication.contains("(1 spray)"))
        assertTrue(!hot.suggestedApplication.contains("1–2"))
        assertTrue(hot.weatherFitScore < mild.weatherFitScore)
    }

    @Test
    fun `chosen order is respected and analysis is deterministic`() {
        val forward = LayeringEngine.analyze(
            LayeringScent.fromPerfume(supremacyIncense),
            LayeringScent.fromPerfume(hawasIce),
            mildWeather
        )
        val reversed = LayeringEngine.analyze(
            LayeringScent.fromPerfume(hawasIce),
            LayeringScent.fromPerfume(supremacyIncense),
            mildWeather
        )
        assertTrue(reversed.suggestedApplication.indexOf("Hawas Ice") <
            reversed.suggestedApplication.indexOf("Supremacy Incense"))
        assertEquals(forward, LayeringEngine.analyze(
            LayeringScent.fromPerfume(supremacyIncense),
            LayeringScent.fromPerfume(hawasIce),
            mildWeather
        ))
    }

    @Test
    fun `curated exact pair applies synergy boost order and insight`() {
        val calibration = CommunityCalibration(
            bottles = emptyList(),
            combos = listOf(
                CommunityCombo(
                    baseName = "Club de Nuit Intense Man", baseBrand = "Armaf",
                    topperName = "Baccarat Rouge 540 EDP", topperBrand = "Maison Francis Kurkdjian",
                    baseArchetype = "pineapple_birch_smoky", topperArchetype = "saffron_ambergris_sweet",
                    synergyBoost = 12, order = "Exact community order", insight = "Exact community insight"
                )
            )
        )
        val base = perfume(
            1, "Club de Nuit Intense Man", "Armaf", 3.5f, 2.8f,
            accords = "fruity:100|woody:80|smoky:70",
            top = "Pineapple:90|Bergamot:60", middle = "Birch:85",
            baseNotes = "Musk:50|Oakmoss:40|Ambergris:30"
        )
        val top = perfume(
            2, "Baccarat Rouge 540 EDP", "Maison Francis Kurkdjian", 4.0f, 3.5f,
            accords = "sweet:100|amber:80",
            top = "Saffron:90", middle = "Ambergris:85|Jasmine:40",
            baseNotes = "Amber:80|Fir Resin:50"
        )
        val plain = LayeringEngine.analyze(
            LayeringScent.fromPerfume(base), LayeringScent.fromPerfume(top), 24.0, 60
        )
        val boosted = LayeringEngine.analyze(
            LayeringScent.fromPerfume(base), LayeringScent.fromPerfume(top), 24.0, 60,
            community = calibration
        )
        assertEquals(minOf(100, plain.compatibilityScore + 12), boosted.compatibilityScore)
        assertEquals("Community-Proven Pair", boosted.communityBadge)
        assertEquals("Exact community insight", boosted.communityInsight)
        assertEquals("Exact community order", boosted.suggestedApplication)
    }

    @Test
    fun `archetype pair matches when exact bottles differ`() {
        val calibration = CommunityCalibration(
            bottles = emptyList(),
            combos = listOf(
                CommunityCombo(
                    baseName = "ZZZ Base", baseBrand = "Nowhere",
                    topperName = "ZZZ Topper", topperBrand = "Nowhere",
                    baseArchetype = "smoky_woody", topperArchetype = "fresh_citrus",
                    synergyBoost = 10, order = "Archetype order", insight = "Archetype insight"
                )
            )
        )
        val base = perfume(
            3, "Smoky Base", "Test", 3.8f, 3.0f,
            accords = "smoky:100|woody:80",
            baseNotes = "Smoke:80|Cedar:60"
        )
        val top = perfume(
            4, "Citrus Splash", "Test", 3.2f, 2.6f,
            accords = "citrus:100|fresh:80",
            top = "Bergamot:80|Lemon:70",
            baseNotes = "Musk:30"
        )
        val plain = LayeringEngine.analyze(
            LayeringScent.fromPerfume(base), LayeringScent.fromPerfume(top), 24.0, 60
        )
        val boosted = LayeringEngine.analyze(
            LayeringScent.fromPerfume(base), LayeringScent.fromPerfume(top), 24.0, 60,
            community = calibration
        )
        assertEquals(minOf(100, plain.compatibilityScore + 10), boosted.compatibilityScore)
        assertEquals("Community-Proven Pair", boosted.communityBadge)
        assertEquals("Archetype insight", boosted.communityInsight)
        assertEquals("Archetype order", boosted.suggestedApplication)
    }
}
