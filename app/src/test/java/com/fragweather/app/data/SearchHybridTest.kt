package com.fragweather.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3-tier hybrid search (PerfumeRepository): normalization, LIKE fallback
 * trigger/escaping, and relevance-tier ordering. Pure-function tests —
 * the SQLite tiers themselves are exercised on-device.
 */
class SearchHybridTest {

    private fun perfume(name: String, brand: String, votes: Int = 0, accords: String = "", notesFlat: String = "") =
        Perfume(
            id = 1L, name = name, brand = brand, voteCount = votes,
            accordsRaw = accords, notesFlatRaw = notesFlat
        )

    @Test
    fun `hyphen and space queries tokenize identically`() {
        assertEquals(listOf("al", "haramain"), PerfumeRepository.normalizeTokens("al-haramain"))
        assertEquals(
            PerfumeRepository.normalizeTokens("al-haramain"),
            PerfumeRepository.normalizeTokens("al haramain")
        )
    }

    @Test
    fun `numeric and punctuation queries tokenize cleanly`() {
        assertEquals(listOf("1", "million"), PerfumeRepository.normalizeTokens("1 million"))
        assertEquals(listOf("a", "men"), PerfumeRepository.normalizeTokens("a*men"))
        assertEquals(listOf("l", "eau"), PerfumeRepository.normalizeTokens("l'eau"))
        assertEquals(listOf("hawas"), PerfumeRepository.normalizeTokens("  Hawas  "))
        assertEquals(listOf("vibrato"), PerfumeRepository.normalizeTokens("vibrato"))
    }

    @Test
    fun `hostile input can never become MATCH or LIKE syntax`() {
        val tokens = PerfumeRepository.normalizeTokens("\" OR 1=1; DROP TABLE perfumes --")
        assertEquals(listOf("or", "1", "1", "drop", "table", "perfumes"), tokens)
        assertTrue(tokens.none { t -> t.any { it in "*\"'();-%_" } })
        // LIKE wildcards in user tokens are escaped before pattern building.
        assertEquals("a\\%b\\_c\\\\d", PerfumeRepository.escapeLike("a%b_c\\d"))
        assertEquals("%illon%", "%${PerfumeRepository.escapeLike("illon")}%")
    }

    @Test
    fun `like fallback triggers below 15 fts results`() {
        assertTrue(PerfumeRepository.shouldLikeFallback(0))
        assertTrue(PerfumeRepository.shouldLikeFallback(14))
        assertFalse(PerfumeRepository.shouldLikeFallback(15))
        assertFalse(PerfumeRepository.shouldLikeFallback(40))
        assertEquals(15, PerfumeRepository.LIKE_FALLBACK_THRESHOLD)
    }

    @Test
    fun `exact name match is tier zero`() {
        val sauvage = perfume("Sauvage", "Dior", votes = 100)
        assertEquals(0, PerfumeRepository.relevanceTier(sauvage, listOf("sauvage")))
        val hawas = perfume("Hawas", "Rasasi", votes = 50)
        assertEquals(0, PerfumeRepository.relevanceTier(hawas, listOf("hawas")))
        val vibrato = perfume("Vibrato", "Parfums de Nicolaï", votes = 10)
        assertEquals(0, PerfumeRepository.relevanceTier(vibrato, listOf("vibrato")))
    }

    @Test
    fun `name prefix beats brand plus name beats partial`() {
        val elixir = perfume("Sauvage Elixir", "Dior", votes = 9999)
        assertEquals(1, PerfumeRepository.relevanceTier(elixir, listOf("sauvage")))

        val sauvage = perfume("Sauvage", "Dior", votes = 100)
        assertEquals(2, PerfumeRepository.relevanceTier(sauvage, listOf("dior", "sauvage")))

        // "illion" mid-word substring of "Million": every token present in
        // name+brand (tier 2) — the LIKE fallback is what surfaces it at all,
        // since the FTS prefix tier can never match mid-word.
        val million = perfume("1 Million", "Paco Rabanne", votes = 500)
        assertEquals(2, PerfumeRepository.relevanceTier(million, listOf("illion")))

        // Only one of two tokens present in name/brand -> tier 3.
        assertEquals(3, PerfumeRepository.relevanceTier(sauvage, listOf("sauvage", "xyz")))

        // Token only in accords/notes sinks to tier 4.
        val bg = perfume("Bleu", "Chanel", votes = 500, accords = "woody:100", notesFlat = "sauvage|lemon")
        assertEquals(4, PerfumeRepository.relevanceTier(bg, listOf("sauvage")))
    }

    @Test
    fun `exact match outranks popular prefix match regardless of votes`() {
        val tokens = listOf("sauvage")
        val exact = perfume("Sauvage", "Dior", votes = 10)
        val popularPrefix = perfume("Sauvage Elixir", "Dior", votes = 99999)
        val ranked = listOf(popularPrefix, exact)
            .sortedWith(
                compareBy<Perfume> { PerfumeRepository.relevanceTier(it, tokens) }
                    .thenByDescending { it.voteCount }
            )
        assertEquals("Sauvage", ranked.first().name)
    }
}
