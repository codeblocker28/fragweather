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
        assertEquals(3, PerfumeRepository.relevanceTier(sauvage, listOf("dior", "sauvage")))

        // "illion" mid-word substring of "Million": substring-of-name tier (3) —
        // the LIKE fallback is what surfaces it at all, since the FTS prefix
        // tier can never match mid-word.
        val million = perfume("1 Million", "Paco Rabanne", votes = 500)
        assertEquals(3, PerfumeRepository.relevanceTier(million, listOf("illion")))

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

    @Test
    fun `short queries always run the like fallback`() {
        // "ice" (3 chars): FTS prefix tier alone is vote-capped and can
        // truncate Hawas Ice before ranking — LIKE must always run.
        assertTrue(PerfumeRepository.shouldRunLike(listOf("ice"), 40))
        assertTrue(PerfumeRepository.shouldRunLike(listOf("ice"), 500))
        assertTrue(PerfumeRepository.shouldRunLike(listOf("ab"), 100))
        assertFalse(PerfumeRepository.shouldRunLike(listOf("sauvage"), 40))
        assertTrue(PerfumeRepository.shouldRunLike(listOf("sauvage"), 2))
        assertFalse(PerfumeRepository.shouldRunLike(listOf("a", "b"), 100))
    }

    @Test
    fun `searching ice returns Hawas Ice in the top results`() {
        val tokens = listOf("ice")
        val pool = listOf(
            perfume("Arctic", "Nord", votes = 99999, accords = "ice:100"),
            perfume("Iceberg Noir", "Test", votes = 99999),
            perfume("Hawas Ice", "Rasasi", votes = 100),
            perfume("Ice", "Test", votes = 5),
            perfume("Venice Blue", "Test", votes = 50000)
        )
        // Word-boundary tier: "ice" is a whole word of "Hawas Ice" only.
        assertEquals(2, PerfumeRepository.relevanceTier(pool[2], tokens))
        assertEquals(0, PerfumeRepository.relevanceTier(pool[3], tokens))
        assertEquals(1, PerfumeRepository.relevanceTier(pool[1], tokens))
        assertEquals(4, PerfumeRepository.relevanceTier(pool[0], tokens))

        val ranked = pool.sortedWith(
            compareBy<Perfume> { PerfumeRepository.relevanceGroup(PerfumeRepository.relevanceTier(it, tokens)) }
                .thenByDescending { it.voteCount }
        )
        val hawasIndex = ranked.indexOfFirst { it.name == "Hawas Ice" }
        assertTrue("Hawas Ice rank=$hawasIndex", hawasIndex in 0..2)
        assertTrue(hawasIndex < ranked.indexOfFirst { it.name == "Arctic" })
    }
}
