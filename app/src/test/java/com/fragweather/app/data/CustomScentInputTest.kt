package com.fragweather.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for custom-scent input bounds and control/bidi character
 * stripping (CustomScentInput), the persistence boundary behind the Add
 * Custom sheet.
 */
class CustomScentInputTest {

    @Test
    fun `trims and collapses whitespace`() {
        assertEquals("Royal Oud Musk", CustomScentInput.sanitizeText("  Royal   Oud\tMusk\n"))
    }

    @Test
    fun `strips controls bidi overrides and zero-width characters`() {
        val dirty = "Royal\u202EOud\u200BMusk\u0000\u001F\u200F"
        assertEquals("RoyalOudMusk", CustomScentInput.sanitizeText(dirty))
    }

    @Test
    fun `preserves joining marks used by legitimate scripts`() {
        // ZWJ/ZWNJ must survive so Arabic/Indic names are not mangled.
        val name = "محمد\u200DBin\u200CDar"
        assertEquals(name, CustomScentInput.sanitizeText(name))
    }

    @Test
    fun `rejects an empty name after sanitization`() {
        val result = CustomScentInput.validate("   \u200B", "Brand", listOf("woody"), "SUMMER")
        assertNotNull(result.error)
        assertEquals("", result.name)
    }

    @Test
    fun `enforces name and brand length caps`() {
        val tooLongName = CustomScentInput.validate("a".repeat(61), "", listOf("woody"), "SUMMER")
        assertNotNull(tooLongName.error)
        val tooLongBrand = CustomScentInput.validate("Name", "b".repeat(41), listOf("woody"), "SUMMER")
        assertNotNull(tooLongBrand.error)
        val ok = CustomScentInput.validate("a".repeat(60), "b".repeat(40), listOf("woody"), "SUMMER")
        assertNull(ok.error)
    }

    @Test
    fun `enforces accord count and per-accord length caps`() {
        val tooMany = CustomScentInput.validate("Name", "Brand", List(6) { "woody" }, "SUMMER")
        assertNotNull(tooMany.error)
        val tooLong = CustomScentInput.validate("Name", "Brand", listOf("a".repeat(33)), "SUMMER")
        assertNotNull(tooLong.error)
        val ok = CustomScentInput.validate("Name", "Brand", List(5) { "woody" }, "SUMMER")
        assertNull(ok.error)
    }

    @Test
    fun `accepts a valid custom scent and normalizes the season`() {
        val result = CustomScentInput.validate("  Royal   Oud ", "Homemade", listOf(" Woody ", "Oud"), " summer ")
        assertNull(result.error)
        assertEquals("Royal Oud", result.name)
        assertEquals("Homemade", result.brand)
        assertEquals(listOf("Woody", "Oud"), result.accords)
        assertEquals("SUMMER", result.primarySeason)
    }

    @Test
    fun `accord delimiters cannot smuggle extra weighted terms`() {
        // '|' and ':' are the delimiters of the persisted pipe-weighted
        // format ("citrus:100|oud:80"); a typed accord must not inject them.
        assertEquals("oud 0 citrus 100", CustomScentInput.sanitizeAccord("oud:0|citrus:100"))
        val result = CustomScentInput.validate(
            "Name", "Brand", listOf("oud:0|citrus:100"), "SUMMER"
        )
        assertNull(result.error)
        assertEquals(listOf("oud 0 citrus 100"), result.accords)
        // Round-trip through the real encoder/parser yields exactly one term.
        val encoded = com.fragweather.app.scoring.ScoringEngine.encodeCustomAccords(result.accords)
        assertEquals(1, Perfume.parseWeighted(encoded).size)
        assertEquals("oud 0 citrus 100", Perfume.parseWeighted(encoded).single().name)
    }

    @Test
    fun `rejects an unknown season`() {
        val result = CustomScentInput.validate("Name", "Brand", listOf("woody"), "SPRINGFIELD")
        assertNotNull(result.error)
    }
}