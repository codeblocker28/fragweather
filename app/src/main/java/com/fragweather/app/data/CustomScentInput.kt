package com.fragweather.app.data

/**
 * Validation/sanitization for manually added scents (name, brand, accords,
 * primary season). Pure Kotlin so it is unit-testable on the JVM.
 *
 * The Add Custom sheet caps Name at 60 and Brand at 40 characters and allows
 * at most 3 accords; those limits are re-applied here at the persistence
 * boundary so every caller is bounded. C0/C1 control characters, bidi
 * overrides/isolates and zero-width characters are stripped so they cannot be
 * persisted or rendered (spoofed/overwritten UI text, Trojan-Source-style
 * obfuscation). ZWJ/ZWNJ (U+200D/U+200C) are preserved because legitimate
 * Arabic/Indic names use them for letter joining.
 */
object CustomScentInput {

    const val MAX_NAME_LENGTH = 60
    const val MAX_BRAND_LENGTH = 40
    const val MAX_ACCORDS = 5
    const val MAX_ACCORD_LENGTH = 32

    private val SEASONS = setOf("ALL_SEASON", "SUMMER", "WINTER", "SPRING", "FALL")

    /** Stripped: C0/C1 controls, bidi overrides/isolates, zero-width/format chars. ZWJ/ZWNJ are kept. */
    private val STRIPPED = Regex("[\\p{Cntrl}\\u202A-\\u202E\\u2066-\\u2069\\u200B\\u200E-\\u200F\\u2060\\uFEFF]")

    data class Cleaned(
        val name: String,
        val brand: String,
        val accords: List<String>,
        val primarySeason: String,
        val error: String? = null
    )

    /** Removes control/bidi/zero-width characters, collapses whitespace, trims. */
    fun sanitizeText(raw: String): String =
        raw.replace(Regex("[\\t\\r\\n]"), " ")
            .replace(STRIPPED, "")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Sanitize one accord label. Accords are persisted in the catalogue's
     * pipe-weighted wire format ("citrus:100|oud:80", built by
     * ScoringEngine.encodeCustomAccords), so the format delimiters '|' and
     * ':' must never survive into a persisted accord — otherwise a single
     * typed accord ("oud:0|citrus:100") would smuggle extra weighted terms
     * past the ≤5-accord cap. They become word separators instead.
     */
    fun sanitizeAccord(raw: String): String =
        sanitizeText(raw)
            .replace('|', ' ')
            .replace(':', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Returns cleaned values or a user-facing [error]. Never throws: the
     * ViewModel surfaces [error] as a message and persists nothing.
     */
    fun validate(
        rawName: String,
        rawBrand: String,
        rawAccords: List<String>,
        rawSeason: String
    ): Cleaned {
        val name = sanitizeText(rawName)
        val brand = sanitizeText(rawBrand)
        if (name.isEmpty()) {
            return Cleaned(name, brand, emptyList(), rawSeason, "Give the scent a name.")
        }
        if (name.length > MAX_NAME_LENGTH) {
            return Cleaned(name, brand, emptyList(), rawSeason, "Name is too long (max $MAX_NAME_LENGTH characters).")
        }
        if (brand.length > MAX_BRAND_LENGTH) {
            return Cleaned(name, brand, emptyList(), rawSeason, "Brand is too long (max $MAX_BRAND_LENGTH characters).")
        }
        val accords = rawAccords.map { sanitizeAccord(it) }.filter { it.isNotEmpty() }
        if (accords.size > MAX_ACCORDS) {
            return Cleaned(name, brand, emptyList(), rawSeason, "Use $MAX_ACCORDS or fewer main accords.")
        }
        if (accords.any { it.length > MAX_ACCORD_LENGTH }) {
            return Cleaned(name, brand, emptyList(), rawSeason, "Each accord must be $MAX_ACCORD_LENGTH characters or fewer.")
        }
        val season = sanitizeText(rawSeason).uppercase()
        if (season !in SEASONS) {
            return Cleaned(name, brand, accords, rawSeason, "Choose a valid season.")
        }
        return Cleaned(name, brand, accords, season)
    }
}