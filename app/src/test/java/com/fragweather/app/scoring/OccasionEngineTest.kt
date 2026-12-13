package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.Weather
import com.fragweather.app.data.WeightedTerm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Occasion mode: identical weather, different occasions must re-rank the
 * same wardrobe. Covers Office/Class/Date/Party fit + 70/30 blending + tips.
 */
class OccasionEngineTest {

    private val weather = Weather(
        temperatureC = 22.0, apparentTemperatureC = 22.0, humidityPercent = 60,
        windSpeedKmh = 10.0, isDay = true, weatherCode = 0,
        latitude = 23.81, longitude = 90.41, fetchedAtMillis = 0L
    )

    private fun perfume(
        id: Long, name: String, sillage: Float, longevity: Float,
        day: Int, night: Int, accords: String
    ) = Perfume(
        id = id, name = name, brand = "Test",
        sillageAvg = sillage, longevityAvg = longevity,
        winter = 25, spring = 25, summer = 25, autumn = 25,
        day = day, night = night, people = 100,
        accordsRaw = accords
    )

    private val officeFresh = perfume(
        1, "Office Fresh", 2.2f, 3.0f, 80, 20, "citrus:100|aquatic:80|green:60"
    )
    private val beastOud = perfume(
        2, "Beast Oud", 4.5f, 4.6f, 15, 85, "oud:100|amber:90|smoky:70|sweet:60"
    )
    private val dateVanilla = perfume(
        3, "Date Vanilla", 3.0f, 4.2f, 40, 60, "vanilla:100|sandalwood:80|powdery:60"
    )

    private fun fit(occasion: Occasion, p: Perfume, attar: Boolean = false) =
        OccasionEngine.fit(occasion, p, p.accords, attar, weather)

    private fun blended(occasion: Occasion, p: Perfume): Int =
        OccasionEngine.blendedTotal(ScoringEngine.score(p, weather).total, fit(occasion, p).fit)

    @Test
    fun `blended total is 70 weather 30 occasion clamped`() {
        assertEquals(68, OccasionEngine.blendedTotal(80, 40)) // 56 + 12
        assertEquals(100, OccasionEngine.blendedTotal(100, 100))
        assertEquals(0, OccasionEngine.blendedTotal(0, 0))
    }

    @Test
    fun `office rewards the soft fresh scent and penalizes the beast`() {
        assertTrue(fit(Occasion.OFFICE, officeFresh).fit > fit(Occasion.OFFICE, beastOud).fit)
        assertTrue(fit(Occasion.OFFICE, beastOud).fit < 50)
        assertTrue(blended(Occasion.OFFICE, officeFresh) > blended(Occasion.OFFICE, beastOud))
    }

    @Test
    fun `class rewards versatile daytime over heavy evening oud`() {
        assertTrue(fit(Occasion.CLASS, officeFresh).fit > fit(Occasion.CLASS, beastOud).fit)
    }

    @Test
    fun `date rewards warm lingering vanilla`() {
        assertTrue(fit(Occasion.DATE, dateVanilla).fit > fit(Occasion.DATE, officeFresh).fit)
        assertTrue(fit(Occasion.DATE, dateVanilla).fit >= 70)
    }

    @Test
    fun `party rewards the beast over the weak citrus`() {
        assertTrue(fit(Occasion.PARTY, beastOud).fit > fit(Occasion.PARTY, officeFresh).fit)
        // Identical weather, different winner than Office: true re-ranking.
        val officeWinner = listOf(officeFresh, beastOud, dateVanilla).maxByOrNull { blended(Occasion.OFFICE, it) }
        assertEquals(officeFresh.name, officeWinner?.name)
        assertTrue(blended(Occasion.PARTY, beastOud) > blended(Occasion.PARTY, officeFresh))
        assertEquals(beastOud.name, listOf(officeFresh, beastOud, dateVanilla).maxByOrNull { fit(Occasion.PARTY, it).fit }?.name)
    }

    @Test
    fun `occasion insights are fragrance specific with sillage and day split`() {
        // Party + soft 2.0/5 sillage: crowd-fade reason + numeric tip.
        val softParty = fit(
            Occasion.PARTY,
            perfume(9, "Soft One", 2.0f, 3.0f, 30, 70, "citrus:100|fresh:80")
        )
        assertTrue(softParty.reason.contains("fades fast in a crowd"))
        assertTrue(softParty.tip.contains("2.0/5"))

        // Date + warm vanilla accords: tip names the actual accord.
        val date = fit(Occasion.DATE, dateVanilla)
        assertTrue(date.tip.contains("vanilla"))
        assertTrue(date.reason.contains("warm"))

        // Office + daytime fresh scent: reason cites the day split.
        val office = fit(Occasion.OFFICE, officeFresh)
        assertTrue(office.reason.contains("Day"))
        assertTrue(office.tip.contains("% Day"))

        // Office + beast sillage: reason cites strong sillage.
        val beast = fit(Occasion.OFFICE, beastOud)
        assertTrue(beast.reason.contains("sillage"))

        // No spray/dab counts in any specific tip or reason.
        listOf(softParty, date, office, beast).forEach { f ->
            assertTrue(
                !f.tip.contains("spray", ignoreCase = true) &&
                    !f.tip.contains("dab", ignoreCase = true) &&
                    !f.reason.contains("spray", ignoreCase = true) &&
                    !f.reason.contains("dab", ignoreCase = true)
            )
        }
    }

    @Test
    fun `all occasion is neutral and tipless so weather scores stay unchanged`() {
        val all = fit(Occasion.ALL, beastOud)
        assertEquals(50, all.fit)
        assertEquals("", all.tip)
    }

    @Test
    fun `custom bottle without catalogue stats still scores from accords`() {
        val custom = OccasionEngine.fit(
            Occasion.OFFICE, null,
            listOf(WeightedTerm("citrus", 100), WeightedTerm("aquatic", 80)),
            isAttar = false, weather = weather
        )
        assertTrue(custom.fit > 50) // clean/fresh accords bonus, no sillage penalty
    }
}
