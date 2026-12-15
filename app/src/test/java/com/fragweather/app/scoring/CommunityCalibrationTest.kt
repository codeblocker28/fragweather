package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * community_calibration.json integrity + parsing: SHA-256 gate, bounds
 * clamping, alias matching (CDNIM / BR540), climate modifiers, and scorer
 * integration. Runs under Robolectric because the loader uses org.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CommunityCalibrationTest {

    private fun assetBytes(): ByteArray {
        val candidates = listOf(
            "src/main/assets/community_calibration.json",
            "app/src/main/assets/community_calibration.json"
        )
        val file = candidates.map(::File).firstOrNull { it.exists() }
            ?: error("community_calibration.json not found from ${System.getProperty("user.dir")}")
        return file.readBytes()
    }

    private fun weather(temp: Double, humidity: Int) = Weather(
        temperatureC = temp, apparentTemperatureC = temp, humidityPercent = humidity,
        windSpeedKmh = 10.0, isDay = true, weatherCode = 0,
        latitude = 23.81, longitude = 90.41, fetchedAtMillis = 0L
    )

    private fun hawas() = Perfume(
        id = 89050, name = "Hawas Ice", brand = "Rasasi",
        longevityAvg = 3.81f, sillageAvg = 2.72f,
        accordsRaw = "fruity:100|citrus:89|sweet:39|fresh:34",
        notesTopRaw = "Bergamot:56", notesBaseRaw = "Musk:36|Amber:20"
    )

    @Test
    fun `verified asset parses with expected counts and bounded values`() {
        val bytes = assetBytes()
        assertTrue(bytes.size < 500 * 1024)
        assertEquals(
            CommunityCalibrationLoader.EXPECTED_SHA256,
            CommunityCalibrationLoader.sha256Hex(bytes)
        )
        val calibration = CommunityCalibrationLoader.parseVerified(bytes)
        assertNotNull(calibration)
        assertEquals(233, calibration!!.bottles.size)
        assertEquals(253, calibration.combos.size)
        assertTrue(calibration.bottles.all {
            it.heatMod in -12..12 && it.humidityMod in -12..12 && it.coldMod in -12..12
        })
        assertTrue(calibration.combos.all { it.synergyBoost in 8..15 })
    }

    @Test
    fun `tampered bytes fail the SHA-256 integrity gate`() {
        val tampered = assetBytes().copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        assertNull(CommunityCalibrationLoader.parseVerified(tampered))
    }

    @Test
    fun `out of bounds fixture values are clamped on load`() {
        val json = """
            {"version":1,"bottles":[{
              "name":"Wild One","brand":"Test","tags":["beast_mode"],
              "heat_mod":99,"humidity_mod":-99,"cold_mod":42,"note":"x"
            }],"curated_combos":[{
              "base_name":"A","base_brand":"T","topper_name":"B","topper_brand":"T",
              "base_archetype":"smoky_woody","topper_archetype":"fresh_citrus",
              "synergy_boost":99,"order":"o","insight":"i"
            }]}
        """.trimIndent()
        val calibration = CommunityCalibrationLoader.parse(json.toByteArray(Charsets.UTF_8))
        val bottle = calibration.bottles.single()
        assertEquals(12, bottle.heatMod)
        assertEquals(-12, bottle.humidityMod)
        assertEquals(12, bottle.coldMod)
        assertEquals(15, calibration.combos.single().synergyBoost)
    }

    @Test
    fun `climate modifier follows heat humidity and cold bands`() {
        val calibration = CommunityCalibrationLoader.parseVerified(assetBytes())
        assertNotNull(calibration)
        val perfume = hawas()
        // Hawas Ice: heat +10, humidity +8 (/2 when humid), cold -4.
        assertEquals(12, calibration!!.climateModifierFor(perfume, 32.0, 90))
        assertEquals(0, calibration.climateModifierFor(perfume, 22.0, 60))
        assertEquals(-4, calibration.climateModifierFor(perfume, 5.0, 60))
    }

    @Test
    fun `initials aliases match CDNIM and BR540 bottles`() {
        val calibration = CommunityCalibrationLoader.parseVerified(assetBytes())
        assertNotNull(calibration)
        val cdnim = Perfume(id = 1, name = "CDNIM", brand = "Armaf")
        val cdnimFull = Perfume(id = 2, name = "Club de Nuit Intense Man", brand = "Armaf")
        assertEquals(
            calibration!!.bottleFor(cdnimFull)?.name,
            calibration.bottleFor(cdnim)?.name
        )
        assertEquals("Club de Nuit Intense Man", calibration.bottleFor(cdnim)?.name)

        val br540 = Perfume(id = 3, name = "BR540", brand = "Maison Francis Kurkdjian")
        val br540Full = Perfume(
            id = 4, name = "Baccarat Rouge 540 EDP", brand = "Maison Francis Kurkdjian"
        )
        assertEquals(
            calibration.bottleFor(br540Full)?.name,
            calibration.bottleFor(br540)?.name
        )
        assertEquals("Baccarat Rouge 540 EDP", calibration.bottleFor(br540)?.name)
    }

    @Test
    fun `scorer applies the community climate modifier`() {
        val calibration = CommunityCalibrationLoader.parseVerified(assetBytes())
        assertNotNull(calibration)
        val hot = weather(32.0, 90)
        val plain = ScoringEngine.score(hawas(), hot)
        val calibrated = ScoringEngine.score(hawas(), hot, calibration = calibration)
        assertEquals(minOf(100, plain.total + 12), calibrated.total)
        assertTrue(calibrated.notes.any { it.contains("Community calibration") })
    }

    // ------------------------------------------------------------------
    // Badge season-consistency regression (A*Men / Spicebomb High Heat King)
    // Real DB season votes + accords (perfumes.db v3), mirrors web fixtures:
    //   A*Men     W5047 Sp1070 Su536  A3485 lon4.24 sil3.12 warm spicy/sweet/caramel
    //   Spicebomb W6930 Sp2278 Su902  A6265 lon3.54 sil2.50 warm spicy/cinnamon/tobacco
    //   Hawas Ice W1277 Sp5375 Su6355 A2686 lon3.81 sil2.72 fruity/citrus/sweet/fresh
    // ------------------------------------------------------------------

    private fun calWith(vararg entries: Triple<String, String, List<String>>): CommunityCalibration =
        CommunityCalibration(
            bottles = entries.map { (name, brand, tags) ->
                CommunityBottle(name = name, brand = brand, tags = tags, heatMod = 0, humidityMod = 0, coldMod = 0, note = "")
            },
            combos = emptyList()
        )

    private fun amenStats() = Perfume(
        id = 1, name = "A*Men", brand = "Mugler",
        winter = 5047, spring = 1070, summer = 536, autumn = 3485,
        longevityAvg = 4.24f, sillageAvg = 3.12f,
        accordsRaw = "warm spicy:100|sweet:100|caramel:93|vanilla:79"
    )

    private fun spicebombStats() = Perfume(
        id = 2, name = "Spicebomb", brand = "Viktor&Rolf",
        winter = 6930, spring = 2278, summer = 902, autumn = 6265,
        longevityAvg = 3.54f, sillageAvg = 2.50f,
        accordsRaw = "warm spicy:100|cinnamon:71|tobacco:58|sweet:39"
    )

    private fun hawasStats() = Perfume(
        id = 89050, name = "Hawas Ice", brand = "Rasasi",
        winter = 1277, spring = 5375, summer = 6355, autumn = 2686,
        longevityAvg = 3.81f, sillageAvg = 2.72f,
        accordsRaw = "fruity:100|citrus:89|sweet:39|fresh:34"
    )

    @Test
    fun `winter dominant bottles render winter badges never High Heat King`() {
        val calibration = calWith(
            Triple("Atlas", "Lattafa", listOf("high_heat_king")),
            Triple("Suqraat", "Lattafa", listOf("high_heat_king"))
        )
        // A*Men: winter share .50, sillage 3.12 -> Cold Weather Beast.
        assertEquals("Community: Cold Weather Beast", calibration.badgeFor(amenStats()))
        // Spicebomb: winter share .42, sillage 2.50 -> Winter King.
        assertEquals("Community: Winter King", calibration.badgeFor(spicebombStats()))
    }

    @Test
    fun `wrong high_heat_king curated tag degrades to winter badge`() {
        val calibration = calWith(
            Triple("A*Men", "Mugler", listOf("high_heat_king")),
            Triple("Spicebomb", "Viktor&Rolf", listOf("high_heat_king"))
        )
        assertEquals("Community: Cold Weather Beast", calibration.badgeFor(amenStats()))
        assertEquals("Community: Winter King", calibration.badgeFor(spicebombStats()))
    }

    @Test
    fun `Hawas Ice summer dominant renders High Heat King`() {
        val calibration = calWith(Triple("Hawas Ice", "Rasasi", listOf("beast_mode")))
        val badge = calibration.badgeFor(hawasStats())
        // Summer 6355 top season (share .405), longevity 3.81 strong.
        assertEquals("Community: High Heat King", badge)
        assertTrue(badge != null && !badge.contains("Winter"))
    }

    @Test
    fun `Liquid Brun winter dominant renders Winter King`() {
        val calibration = calWith(Triple("Liquid Brun", "French Avenue", listOf("beast_mode")))
        val liquidBrun = Perfume(
            id = 94713, name = "Liquid Brun", brand = "French Avenue",
            winter = 10854, spring = 2442, summer = 873, autumn = 8762,
            longevityAvg = 3.8602f, sillageAvg = 2.6896f,
            accordsRaw = "sweet:100|warm spicy:97|vanilla:95"
        )
        assertEquals("Community: Winter King", calibration.badgeFor(liquidBrun))
    }

    @Test
    fun `fall dominant bottle never keeps High Heat King`() {
        val calibration = calWith(Triple("Autumn Blend", "Test House", listOf("high_heat_king")))
        val badge = calibration.badgeFor(
            Perfume(
                id = 9, name = "Autumn Blend", brand = "Test House",
                winter = 300, spring = 100, summer = 500, autumn = 900,
                longevityAvg = 3.0f, sillageAvg = 2.6f,
                accordsRaw = "citrus:100"
            )
        )
        assertNull(badge)
    }

    @Test
    fun `versatile synth renders Office Safe and All-Season Staple`() {
        val calibration = calWith()
        assertEquals(
            "Community: Office Safe",
            calibration.badgeFor(
                Perfume(
                    id = 10, name = "Clean Versatile", brand = "X",
                    winter = 100, spring = 300, summer = 350, autumn = 250,
                    longevityAvg = 3.0f, sillageAvg = 2.4f,
                    accordsRaw = "citrus:100|musky:60"
                )
            )
        )
        assertEquals(
            "Community: All-Season Staple",
            calibration.badgeFor(
                Perfume(
                    id = 11, name = "Amber Versatile", brand = "X",
                    winter = 300, spring = 300, summer = 200, autumn = 200,
                    longevityAvg = 3.4f, sillageAvg = 3.4f,
                    accordsRaw = "amber:100"
                )
            )
        )
        // Insufficient stats (no votes, no entry) stays blank.
        assertNull(calibration.badgeFor(Perfume(id = 12, name = "Unknown", brand = "X")))
    }

    @Test
    fun `summer dominant renders High Heat King when strong else Summer Fresh`() {
        val calibration = calWith(Triple("Summer Splash", "Test House", listOf("high_heat_king")))
        fun splash(longevity: Float, sillage: Float) = Perfume(
            id = 13, name = "Summer Splash", brand = "Test House",
            winter = 100, spring = 200, summer = 900, autumn = 100,
            longevityAvg = longevity, sillageAvg = sillage,
            accordsRaw = "citrus:100|fruity:80"
        )
        assertEquals("Community: High Heat King", calibration.badgeFor(splash(4.1f, 3.0f)))
        assertEquals("Community: Summer Fresh", calibration.badgeFor(splash(3.0f, 2.6f)))
    }

    @Test
    fun `no season votes keeps curated beast tag from real asset`() {
        val calibration = CommunityCalibrationLoader.parseVerified(assetBytes())
        assertNotNull(calibration)
        // hawas() carries no season votes: curated tag passes through untouched.
        assertEquals("Community: Beast Mode", calibration!!.badgeFor(hawas()))
    }
}
