package com.fragweather.app.ui

import com.fragweather.app.data.Perfume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailFormattingTest {

    private fun perfume(
        name: String = "Test",
        brand: String = "House",
        day: Int = 0,
        night: Int = 0,
        longevityAvg: Float = 0f,
        sillageAvg: Float = 0f
    ) = Perfume(
        id = 1L,
        name = name,
        brand = brand,
        day = day,
        night = night,
        longevityAvg = longevityAvg,
        sillageAvg = sillageAvg
    )

    @Test
    fun `day night split formats as percent day dash percent night`() {
        assertEquals("32% Day – 68% Night", dayPctText(perfume(day = 32, night = 68)))
        assertEquals("100% Day – 0% Night", dayPctText(perfume(day = 10, night = 0)))
        assertEquals("0% Day – 100% Night", dayPctText(perfume(day = 0, night = 7)))
        assertEquals("—", dayPctText(perfume(day = 0, night = 0)))
    }

    @Test
    fun `rating text is one decimal out of five with em dash fallback`() {
        assertEquals("4.2 / 5", ratingText(4.2f))
        assertEquals("2.5 / 5", ratingText(2.5f))
        assertEquals("—", ratingText(0f))
    }

    @Test
    fun `clean note name strips vote counts and decimal suffixes`() {
        assertEquals("Cardamom", cleanNoteName("Cardamom · 33"))
        assertEquals("Bergamot", cleanNoteName("Bergamot.47"))
        assertEquals("Cinnamon", cleanNoteName("Cinnamon:69"))
        assertEquals("Oud", cleanNoteName("  Oud  "))
        assertEquals("Musk", cleanNoteName("Musk · 9 · 2"))
        assertEquals("", cleanNoteName(""))
        assertEquals("", cleanNoteName(" "))
        assertEquals("", cleanNoteName("​"))
    }

    @Test
    fun `attar product only for genuine attar oil mukhallat or dehn entries`() {
        assertTrue(perfume(name = "Mukhallat Al Haramain", brand = "Al Haramain").isAttarProduct)
        assertTrue(perfume(name = "Dehn El Oud", brand = "Ajmal").isAttarProduct)
        assertTrue(perfume(name = "Royal Attar", brand = "Surrati").isAttarProduct)
        assertTrue(perfume(name = "Pure Oud Oil", brand = "House").isAttarProduct)
        assertFalse(perfume(name = "Liquid Brun", brand = "French Avenue").isAttarProduct)
        assertFalse(perfume(name = "Sauvage", brand = "Dior").isAttarProduct)
        assertFalse(perfume(name = "Boiled Leather", brand = "House").isAttarProduct)
    }
}
