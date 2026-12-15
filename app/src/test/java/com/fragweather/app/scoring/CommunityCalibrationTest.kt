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
}
