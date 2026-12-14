package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeFormat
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
}
