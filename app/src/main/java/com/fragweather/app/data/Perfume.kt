package com.fragweather.app.data

/**
 * Catalogue row from the prepackaged `perfumes` table (assets/perfumes.db).
 * Column names/types mirror scripts/build_perfumes_db.py exactly, so the
 * asset database is Room-schema-compatible (see PerfumeRepository for why
 * the read-only catalogue is queried via SQLiteDatabase while the personal
 * wardrobe lives in Room).
 */
data class Perfume(
    val id: Long,
    val slug: String = "",
    val name: String,
    val brand: String,
    val year: Int? = null,
    val collection: String = "",
    val gender: String = "",
    val url: String = "",
    val ratingAvg: Float = 0f,
    val voteCount: Int = 0,
    val longevityAvg: Float = 0f,
    val sillageAvg: Float = 0f,
    val priceValueAvg: Float = 0f,
    val have: Int = 0,
    val want: Int = 0,
    val winter: Int = 0,
    val spring: Int = 0,
    val summer: Int = 0,
    val autumn: Int = 0,
    val day: Int = 0,
    val night: Int = 0,
    val people: Int = 0,
    /** Raw pipe format from source CSV: "citrus:100|fresh spicy:47|..." */
    val accordsRaw: String = "",
    val notesTopRaw: String = "",
    val notesMiddleRaw: String = "",
    val notesBaseRaw: String = "",
    val notesFlatRaw: String = "",
    val perfumers: String = "",
    val description: String = ""
) {
    val accords: List<WeightedTerm> get() = parseWeighted(accordsRaw)
    val notesTop: List<WeightedTerm> get() = parseWeighted(notesTopRaw)
    val notesMiddle: List<WeightedTerm> get() = parseWeighted(notesMiddleRaw)
    val notesBase: List<WeightedTerm> get() = parseWeighted(notesBaseRaw)
    val notesFlat: List<WeightedTerm> get() = parseWeighted(notesFlatRaw)
    val mainAccord: String? get() = accords.firstOrNull()?.name

    /**
     * True only for genuine attar/oil catalogue products (name/brand/
     * collection tokens include attar, oil, mukhallat, or dehn). Spray
     * houses' EDPs never qualify, so Detail disables the Attar/Oil format
     * for them (custom scents choose attar freely in the add sheet).
     */
    val isAttarProduct: Boolean
        get() {
            val tokens = (name + " " + brand + " " + collection)
                .lowercase()
                .split(Regex("[^a-z0-9]+"))
                .toSet()
            return tokens.any { it in ATTAR_TOKENS }
        }

    companion object {
        private val ATTAR_TOKENS = setOf("attar", "oil", "mukhallat", "dehn", "dehnal")

        /** Parses "Orange:100|Bergamot:28" into terms sorted by score desc. */
        fun parseWeighted(raw: String): List<WeightedTerm> {
            if (raw.isBlank()) return emptyList()
            return raw.split('|')
                .mapNotNull { part ->
                    val idx = part.lastIndexOf(':')
                    if (idx <= 0) null
                    else {
                        // Drop blank names incl. non-breaking-space-only segments
                        // (Kotlin trim() does not strip NBSP) so no empty pill renders.
                        val name = part.substring(0, idx).trim().trim(' ')
                        val score = part.substring(idx + 1).trim().toIntOrNull() ?: 0
                        if (name.isEmpty() || name.all {
                                it.isWhitespace() || it == ' ' || it == '​' || it == '‌' || it == '‍' || it == '﻿'
                            }) null
                        else WeightedTerm(name, score)
                    }
                }
                .sortedByDescending { it.score }
        }
    }
}

data class WeightedTerm(val name: String, val score: Int)

/** Physical format of a bottle in the user's wardrobe. Both persist equally. */
enum class WardrobeFormat(val label: String, val detail: String) {
    SPRAY("Spray", "Alcohol spray bottle"),
    ATTAR("Attar / Oil", "Alcohol-free oil / attar");
}
