package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeFormat
import com.fragweather.app.data.WardrobeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Layering Lab picker reset rules: selecting a scent clears the search
 * before the next slot opens, switching pickers / Clear / Change scent clear
 * the query, and exiting the Lab resets everything — while a Detail-prefilled
 * base survives entry.
 */
class LayeringLabStateTest {

    private fun scent(id: Long, name: String) = LayeringScent(
        perfume = Perfume(id = id, name = name, brand = "Test"),
        format = WardrobeFormat.SPRAY,
        concentration = "EDP"
    )

    private val hawas = scent(89050, "Hawas Ice")
    private val supremacy = scent(64372, "Supremacy Incense")

    @Test
    fun `selecting a base scent clears the search query before selecting a topper`() {
        var state = LayeringLabUiState()
            .openPicker(LayerSlot.BASE)
            .withQuery("haw")
        assertEquals("haw", state.query)

        state = state.select(LayerSlot.BASE, hawas)
        assertEquals(hawas, state.base)
        assertEquals("", state.query)
        assertNull(state.choosing)

        // Opening the topper picker starts with an empty search box.
        state = state.withQuery("sup").openPicker(LayerSlot.TOP)
        assertEquals("", state.query)
        assertEquals(LayerSlot.TOP, state.choosing)
        assertEquals(hawas, state.base)
    }

    @Test
    fun `switching pickers and tapping clear reset the query`() {
        val pickingBase = LayeringLabUiState().openPicker(LayerSlot.BASE).withQuery("mal")
        val switched = pickingBase.openPicker(LayerSlot.TOP)
        assertEquals("", switched.query)
        assertEquals(LayerSlot.TOP, switched.choosing)

        val filled = LayeringLabUiState(base = hawas, top = supremacy).withQuery("q")
        val cleared = filled.clear(LayerSlot.BASE)
        assertNull(cleared.base)
        assertEquals(supremacy, cleared.top)
        assertEquals("", cleared.query)
    }

    @Test
    fun `exiting the lab resets scents and query cleanly`() {
        val prefilledEntry = LayeringLabUiState(base = hawas)
        // Entry from Detail prefill keeps the bottle until an explicit exit.
        assertEquals(hawas, prefilledEntry.base)
        assertEquals("", prefilledEntry.query)

        val inLab = prefilledEntry
            .openPicker(LayerSlot.TOP)
            .withQuery("sup")
            .select(LayerSlot.TOP, supremacy)
            .withQuery("leftover")
        val exited = inLab.resetOnExit()
        assertEquals(LayeringLabUiState(), exited)
        assertNull(exited.base)
        assertNull(exited.top)
        assertNull(exited.choosing)
        assertTrue(exited.query.isEmpty())
    }

    @Test
    fun `clear query button path empties a non-empty query`() {
        val state = LayeringLabUiState().withQuery("hawas")
        assertTrue(state.query.isNotEmpty())
        assertEquals("", state.clearQuery().query)
    }

    private fun wardrobeOf13(): List<WardrobeItem> =
        (1..10).map { i ->
            WardrobeItem(
                id = i.toLong(), perfumeId = 1000L + i,
                name = "Scent %02d".format(i), brand = "Brand$i", concentration = "EDP"
            )
        } + listOf(
            WardrobeItem(id = 11, perfumeId = 2000, name = "Extra Eleven", brand = "Brand11", concentration = "EDP"),
            WardrobeItem(id = 12, perfumeId = 89050, name = "Hawas Ice", brand = "Rasasi", concentration = "EDP"),
            WardrobeItem(
                id = 13, perfumeId = 0, name = "Home Oud Attar", brand = "Custom",
                format = "ATTAR", concentration = "Pure Oil", customAccords = "oud:100|amber:80"
            )
        )

    @Test
    fun `blank query shows every wardrobe bottle including beyond ten`() {
        val all = filterLayeringWardrobe(wardrobeOf13(), query = "", exclude = null)
        assertEquals(13, all.size)
        val names = all.map { it.name }
        assertTrue(names.contains("Extra Eleven"))
        assertTrue(names.contains("Hawas Ice"))
        assertTrue(names.contains("Home Oud Attar"))
    }

    @Test
    fun `searching hawas ice filters the wardrobe case-insensitively`() {
        val items = wardrobeOf13()
        val lower = filterLayeringWardrobe(items, query = "hawas ice", exclude = null)
        assertEquals(listOf("Hawas Ice"), lower.map { it.name })

        val upper = filterLayeringWardrobe(items, query = "HAWAS ICE", exclude = null)
        assertEquals(listOf("Hawas Ice"), upper.map { it.name })

        // Notes (custom accords) are searchable too.
        val byNotes = filterLayeringWardrobe(items, query = "oud", exclude = null)
        assertTrue(byNotes.map { it.name }.contains("Home Oud Attar"))
    }

    @Test
    fun `wardrobe search query is token bounded`() {
        // Positive proof of the 8-token cap: the haystack contains tokens
        // t1..t8 but NOT "nomatch". With the cap, "nomatch" (9th token) is
        // dropped and the bottle matches; without it the result would be empty.
        val item = WardrobeItem(
            id = 99, perfumeId = 0, name = "t1 t2 t3 t4 t5 t6 t7 t8", brand = "B",
            concentration = "EDP"
        )
        val capped = filterLayeringWardrobe(
            listOf(item), query = "t1 t2 t3 t4 t5 t6 t7 t8 nomatch", exclude = null
        )
        assertEquals(listOf(item), capped)
        // An over-long single token is truncated to 64 chars before matching:
        // "hawas" + 95 x's becomes a 64-char token that is not in any haystack.
        val longResult = filterLayeringWardrobe(
            wardrobeOf13(), query = "hawas" + "x".repeat(95), exclude = null
        )
        assertEquals(0, longResult.size)
    }

    @Test
    fun `already selected opposite bottle is excluded from the picker`() {
        val hawasScent = LayeringScent(
            perfume = Perfume(id = 89050, name = "Hawas Ice", brand = "Rasasi"),
            format = WardrobeFormat.SPRAY,
            concentration = "EDP"
        )
        val filtered = filterLayeringWardrobe(wardrobeOf13(), query = "", exclude = hawasScent)
        assertEquals(12, filtered.size)
        assertTrue(filtered.none { it.perfumeId == 89050L })
    }
}
