package com.fragweather.app.data

/**
 * Database-driven concentration families.
 *
 * perfumes.db has no concentration column (verified against the schema);
 * each concentration is its own catalogue row whose *name* carries the
 * marker (…Parfum, …Extrait, …Eau de Parfum, …Perfume Oil, …EDT…). A
 * fragrance's real concentrations are therefore exactly the sibling rows
 * sharing brand + base name — never invented. Unmarked spray rows default
 * to EDP (the standard modern designer concentration; e.g. Liquid Brun).
 * Every chip in the Detail selector maps 1:1 to a real row, and tapping it
 * switches the Detail screen to that row's data.
 */
object ConcentrationFamily {

    private val TRAILING_PHRASES = listOf(
        "eau de parfum", "eau de toilette", "extrait de parfum",
        "perfume oil", "parfum", "extrait", "cologne", "elixir",
        "edt", "edp", "attar", "mukhallat", "oil"
    )

    private val LABEL_ORDER = mapOf(
        "EDT" to 0, "EDP" to 1, "Parfum" to 2, "Extrait" to 3, "Elixir" to 4,
        "Cologne" to 5, "Pure Oil" to 6, "Attar" to 7, "Musk Oil" to 8
    )

    /** Normalized identity of a fragrance ignoring its concentration suffix. */
    fun baseKey(name: String): String {
        var base = name.lowercase().trim().replace(Regex("\\s+\\d{4}\\s*$"), "").trim()
        var changed = true
        while (changed) {
            changed = false
            for (phrase in TRAILING_PHRASES) {
                if (base == phrase) { base = ""; changed = true; break }
                if (base.endsWith(" $phrase")) {
                    base = base.dropLast(phrase.length + 1).trim()
                    changed = true
                    break
                }
            }
        }
        return base
    }

    /**
     * Concentration explicitly stated by the row's own name, or null when
     * the row is unlabeled. Attar/oil rows are always explicit (dehn,
     * mukhallat and oil rows are pure oils by definition).
     */
    fun explicitLabel(perfume: Perfume): String? {
        val n = perfume.name.lowercase()
        if (perfume.isAttarProduct) {
            val tokens = n.split(Regex("[^a-z0-9]+")).toSet()
            return when {
                "musk" in tokens && "oil" in tokens -> "Musk Oil"
                "attar" in tokens && "oil" !in tokens && "dehn" !in tokens && "mukhallat" !in tokens -> "Attar"
                else -> "Pure Oil"
            }
        }
        return when {
            "extrait" in n -> "Extrait"
            "elixir" in n -> "Elixir"
            "eau de toilette" in n || Regex("\\bedt\\b").containsMatchIn(n) -> "EDT"
            "eau de parfum" in n || Regex("\\bedp\\b").containsMatchIn(n) -> "EDP"
            "parfum" in n -> "Parfum"
            "cologne" in n -> "Cologne"
            else -> null
        }
    }

    /** Context-free label: explicit marker, else the EDP default. */
    fun label(perfume: Perfume): String = explicitLabel(perfume) ?: "EDP"

    /**
     * Family-aware labels by row id. Classic unlabeled base bottles (the
     * original EDT releases — Club de Nuit Intense Man, Sauvage, Bleu de
     * Chanel) carry no marker; when siblings explicitly say Eau de Parfum
     * or Parfum, the unlabeled base is the EDT, so it renders as EDT.
     * With no explicit EDP/Parfum sibling it keeps the EDP default
     * (e.g. Liquid Brun, which has no siblings at all).
     */
    fun familyLabels(family: List<Perfume>): Map<Long, String> {
        val sprays = family.filter { !it.isAttarProduct }
        val hasExplicitEdpOrParfum = sprays.any {
            explicitLabel(it) == "EDP" || explicitLabel(it) == "Parfum"
        }
        return family.associate { row ->
            val explicit = explicitLabel(row)
            val resolved = explicit
                ?: if (!row.isAttarProduct && hasExplicitEdpOrParfum) "EDT" else "EDP"
            row.id to resolved
        }
    }

    /**
     * All sibling variants of [target] among [candidates]: same brand
     * (case-insensitive) and same [baseKey]. Sorted sprays first by label
     * preference, then attars. Always includes [target] itself.
     */
    fun family(candidates: List<Perfume>, target: Perfume): List<Perfume> {
        val base = baseKey(target.name)
        val matched = candidates.filter {
            it.brand.equals(target.brand, ignoreCase = true) && baseKey(it.name) == base
        }
        val withSelf = if (matched.any { it.id == target.id }) matched else matched + target
        val labels = familyLabels(withSelf)
        return withSelf.sortedWith(
            compareBy<Perfume> { LABEL_ORDER[labels[it.id]] ?: 99 }.thenBy { it.id }
        )
    }

    /** Distinct concentration labels available for [perfumes], in preference order. */
    fun labels(perfumes: List<Perfume>): List<String> =
        familyLabels(perfumes).values.distinct()
            .sortedBy { LABEL_ORDER[it] ?: 99 }
}
