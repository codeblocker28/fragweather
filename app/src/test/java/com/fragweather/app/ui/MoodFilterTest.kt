package com.fragweather.app.ui

import com.fragweather.app.data.WardrobeItem
import com.fragweather.app.data.Weather
import com.fragweather.app.scoring.ScoreBreakdown
import com.fragweather.app.scoring.Season
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mood pill predicates (HomeScreen.MoodFilter) against representative bottles. */
class MoodFilterTest {

    private val hotWet = Weather(
        temperatureC = 31.0, apparentTemperatureC = 33.0, humidityPercent = 85,
        windSpeedKmh = 9.0, isDay = true, weatherCode = 3,
        latitude = 23.81, longitude = 90.41, fetchedAtMillis = 0L
    )
    private val mild = hotWet.copy(apparentTemperatureC = 20.0)

    private fun scored(
        format: String = "SPRAY",
        concentration: String = "EDP",
        terms: List<String> = emptyList(),
        physics: Int = 80
    ): ScoredWardrobeItem {
        val item = WardrobeItem(
            id = 1L, perfumeId = 10L, name = "Test", brand = "Brand",
            format = format, concentration = concentration,
            customAccords = "", primarySeason = "ALL_SEASON", addedAt = 0L
        )
        val score = ScoreBreakdown(
            total = 70, seasonal = 50, accordPhysics = physics, projection = 60,
            season = Season.WINTER, idealTemperatureC = 22.0, notes = emptyList()
        )
        return ScoredWardrobeItem(item, score, terms)
    }

    @Test
    fun `all matches everything including unscored custom bottles`() {
        assertTrue(MoodFilter.ALL.matches(scored(terms = emptyList()), null))
        assertTrue(MoodFilter.ALL.matches(scored(), mild))
    }

    @Test
    fun `hot and humid needs heat and heat-proof accords`() {
        assertTrue(MoodFilter.HOT_HUMID.matches(scored(physics = 80), hotWet))
        assertFalse(MoodFilter.HOT_HUMID.matches(scored(physics = 40), hotWet))
        assertFalse(MoodFilter.HOT_HUMID.matches(scored(physics = 95), mild))
        assertFalse(MoodFilter.HOT_HUMID.matches(scored(physics = 95), null))
    }

    @Test
    fun `fresh matches fresh families case insensitively`() {
        assertTrue(MoodFilter.FRESH.matches(scored(terms = listOf("citrus", "woody")), mild))
        assertTrue(MoodFilter.FRESH.matches(scored(terms = listOf("Citrus")), mild))
        assertTrue(MoodFilter.FRESH.matches(scored(terms = listOf("marine")), mild))
        assertFalse(MoodFilter.FRESH.matches(scored(terms = listOf("oud", "amber")), mild))
        assertFalse(MoodFilter.FRESH.matches(scored(terms = emptyList()), mild))
    }

    @Test
    fun `woody matches woody families including sandalwood substring`() {
        assertTrue(MoodFilter.WOODY.matches(scored(terms = listOf("oud")), mild))
        assertTrue(MoodFilter.WOODY.matches(scored(terms = listOf("sandalwood")), mild))
        assertTrue(MoodFilter.WOODY.matches(scored(terms = listOf("vetiver")), mild))
        assertFalse(MoodFilter.WOODY.matches(scored(terms = listOf("citrus")), mild))
    }

    @Test
    fun `attars matches format flag or attar oil concentration`() {
        assertTrue(MoodFilter.ATTARS.matches(scored(format = "ATTAR"), mild))
        assertTrue(MoodFilter.ATTARS.matches(scored(format = "SPRAY", concentration = "Pure Oil"), mild))
        assertTrue(MoodFilter.ATTARS.matches(scored(format = "SPRAY", concentration = "Attar"), mild))
        assertFalse(MoodFilter.ATTARS.matches(scored(format = "SPRAY", concentration = "EDP"), mild))
    }

    @Test
    fun `evening matches warm dark families`() {
        assertTrue(MoodFilter.EVENING.matches(scored(terms = listOf("vanilla")), mild))
        assertTrue(MoodFilter.EVENING.matches(scored(terms = listOf("smoky")), mild))
        assertTrue(MoodFilter.EVENING.matches(scored(terms = listOf("leather")), mild))
        assertFalse(MoodFilter.EVENING.matches(scored(terms = listOf("citrus", "aquatic")), mild))
    }
}
