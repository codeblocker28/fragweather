package com.fragweather.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Read-only catalogue access over the prepackaged assets/perfumes.db.
 *
 * Why not Room for this database? Room's createFromAsset() validates the
 * asset against the generated identity hash and refuses to create any
 * *additional* tables in that file — which would fight the writable
 * wardrobe_items store. The catalogue schema matches the Perfume model
 * exactly and is queried with SQLiteDatabase; the personal wardrobe
 * (fragweather.db) is a Room database with exported schemas + migrations.
 * This keeps the 140k-row asset immutable and the user data fully migratable.
 */
class PerfumeRepository(private val context: Context) {

    private val dbFile: File get() = context.getDatabasePath(DB_NAME)
    private val lock = Any()

    @Volatile
    private var database: SQLiteDatabase? = null

    /** Copies the asset on first launch, verifies the copy, and opens it read-only. */
    suspend fun ensureCatalogueReady(): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (database != null) return@withContext
            val target = dbFile
            val needsCopy = !target.exists() || target.length() == 0L ||
                catalogueUserVersion(target) != EXPECTED_USER_VERSION
            if (needsCopy) copyCatalogueAsset(target)
            // Drop any stale sidecar files from a previous writable open.
            File("${target.path}-journal").delete()
            File("${target.path}-wal").delete()
            File("${target.path}-shm").delete()
            database = openCatalogueReadOnly(target)
        }
    }

    /**
     * Streams assets/perfumes.db to a temp file, commits it with an atomic
     * rename, and verifies the committed bytes against SHA-256 of the asset.
     * Any mismatch deletes the target and throws, so the caller degrades to
     * "catalogue unavailable" (the ViewModel surfaces a message) instead of
     * opening a truncated/corrupt database that could crash a search.
     */
    private fun copyCatalogueAsset(target: File) {
        val parent = target.parentFile ?: throw IOException("Catalogue directory is unknown: $target")
        parent.mkdirs()
        // AssetCopy writes "$DB_NAME.tmp", renames it into place and verifies
        // SHA-256 of the committed bytes; it cleans up partial files on failure.
        context.assets.open(ASSET_NAME).use { input -> AssetCopy.copyVerified(input, target) }
    }

    /**
     * Opens the catalogue strictly read-only. If the on-device copy is corrupt
     * (e.g. truncated by a previous failed launch), rebuilds it once from the
     * packaged asset before giving up.
     */
    private fun openCatalogueReadOnly(target: File): SQLiteDatabase {
        repeat(2) { attempt ->
            try {
                return SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
            } catch (e: Exception) {
                if (attempt == 0 && target.exists()) {
                    target.delete()
                    copyCatalogueAsset(target)
                } else {
                    throw e
                }
            }
        }
        throw IllegalStateException("Catalogue could not be opened")
    }

    private fun db(): SQLiteDatabase =
        database ?: throw IllegalStateException("Catalogue not initialised; call ensureCatalogueReady() first.")

    /**
     * 3-tier hybrid catalogue search:
     *  1. FTS4 single-token prefix queries intersected in Kotlin (compound
     *     MATCH with AND returns zero rows on Android SQLite — see
     *     [queryTokenIntersection]).
     *  2. Normalized LIKE '%token%' fallback across name/brand/accords/notes
     *     when tier 1 returns fewer than [LIKE_FALLBACK_THRESHOLD] rows —
     *     rescues partial/mid-word substrings ("illon", "br540") and
     *     punctuation-split queries ("al-haramain", "l'eau").
     *  3. Relevance-first ordering (exact name → name prefix → brand+name →
     *     partial/note match; ties by suitability via [scoreOf] when the
     *     caller supplies it, then vote count) so exact title matches are
     *     never buried under side-note matches.
     */
    suspend fun search(
        query: String,
        limit: Int = 40,
        scoreOf: ((Perfume) -> Int)? = null
    ): List<Perfume> = withContext(Dispatchers.IO) {
        ensureCatalogueReady()
        val tokens = normalizeTokens(query)
        if (tokens.isEmpty()) return@withContext topByVotes(limit)
        // Last-resort guard: a malformed query must degrade to "no results",
        // never crash the search flow with a SQLiteException.
        runCatching { hybridSearch(tokens, limit, scoreOf) }.getOrDefault(emptyList())
    }

    suspend fun topByVotes(limit: Int = 40): List<Perfume> = withContext(Dispatchers.IO) {
        ensureCatalogueReady()
        queryPerfumes(
            "SELECT * FROM perfumes ORDER BY vote_count DESC LIMIT ?",
            arrayOf(limit.toString())
        )
    }

    /** Candidate pool for "wear today" scoring. */
    suspend fun topCandidates(limit: Int = 800): List<Perfume> = topByVotes(limit)

    suspend fun byId(id: Long): Perfume? = withContext(Dispatchers.IO) {
        ensureCatalogueReady()
        queryPerfumes("SELECT * FROM perfumes WHERE id = ?", arrayOf(id.toString())).firstOrNull()
    }

    suspend fun byIds(ids: List<Long>): List<Perfume> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        ensureCatalogueReady()
        val placeholders = ids.joinToString(",") { "?" }
        queryPerfumes(
            "SELECT * FROM perfumes WHERE id IN ($placeholders)",
            ids.map { it.toString() }.toTypedArray()
        )
    }

    /**
     * One page of the full catalogue for the All Fragrances tab.
     * Blank query pages by vote_count (stable order); a query FTS4-matches
     * and pages the same way, so scrolling never re-sorts under the user.
     */
    suspend fun page(offset: Int, limit: Int, query: String = ""): List<Perfume> =
        withContext(Dispatchers.IO) {
            ensureCatalogueReady()
            val tokens = normalizeTokens(query)
            when {
                tokens.isEmpty() -> queryPerfumes(
                    "SELECT * FROM perfumes ORDER BY vote_count DESC LIMIT ? OFFSET ?",
                    arrayOf(limit.toString(), offset.toString())
                )
                else -> runCatching {
                    hybridFetch(tokens, (offset + limit).coerceAtMost(PAGE_FETCH_CAP))
                        .drop(offset).take(limit)
                }.getOrDefault(emptyList())
            }
        }

    /** Tier 1 + tier 2 merged fetch (no relevance ordering — see [hybridSearch]). */
    private fun hybridFetch(tokens: List<String>, fetchLimit: Int): List<Perfume> {
        val tier1 = runCatching { queryTokenIntersection(tokens, fetchLimit) }
            .getOrDefault(emptyList())
        if (!shouldRunLike(tokens, tier1.size)) return tier1
        val merged = LinkedHashMap<Long, Perfume>()
        tier1.forEach { merged[it.id] = it }
        runCatching { likeFallback(tokens, LIKE_FETCH) }
            .getOrDefault(emptyList())
            .forEach { merged.putIfAbsent(it.id, it) }
        return merged.values.toList()
    }

    /** Tier 1+2 fetch with tier-3 relevance-first ordering applied. */
    private fun hybridSearch(
    tokens: List<String>,
    limit: Int,
    scoreOf: ((Perfume) -> Int)?
    ): List<Perfume> {
    val merged = hybridFetch(tokens, maxOf(limit, LIKE_FETCH))
    // Ordering: prominence group (exact | name-embedded query | partial |
    // accords/notes), then votes DESC, then suitability DESC. Prefix and
    // word-boundary name matches share one group so a popular
    // word-boundary hit ("Hawas Ice", 8.4k votes) is not buried under
    // 100 obscure "Iceberg…" prefix flankers (<1k votes each).
    return merged.sortedWith(
        compareBy<Perfume> { relevanceGroup(relevanceTier(it, tokens)) }
            .thenByDescending { it.voteCount }
            .thenByDescending { scoreOf?.invoke(it) ?: 0 }
    ).take(limit)
    }

    /**
     * Normalized substring fallback: every token must appear (case-insensitive
     * LIKE) in at least one of name/brand/accords/notes. Rescues mid-word
     * substrings the FTS prefix tier cannot match ("illon" → Million,
     * "br540" → Baccarat Rouge 540 style codes) and punctuation-split
     * queries whose tokens are too common for the capped FTS fetch.
     */
    private fun likeFallback(tokens: List<String>, limit: Int): List<Perfume> {
        if (tokens.isEmpty()) return emptyList()
        val cols = listOf(
            "lower(name)", "lower(brand)", "lower(accords)", "lower(notes_top)",
            "lower(notes_middle)", "lower(notes_base)", "lower(notes_flat)"
        )
        val group = cols.joinToString(" OR ") { "$it LIKE ? ESCAPE '\\'" }
        val where = tokens.joinToString(" AND ") { "($group)" }
        val args = tokens.flatMap { t ->
            List(cols.size) { "%${escapeLike(t)}%" }
        }.toMutableList()
        var orderBy = "ORDER BY vote_count DESC"
        if (tokens.size == 1) {
            // Single-token pools are relevance-ordered IN SQL so the wide
            // fetch (LIMIT 500) keeps word-boundary hits like "Hawas Ice"
            // ("ice") ahead of popular partial substrings before the
            // Kotlin tier sort: exact > prefix > word-boundary > brand/
            // substring > accords/notes, ties by votes.
            val t = escapeLike(tokens[0])
            orderBy = """
                ORDER BY
                  CASE
                    WHEN lower(name) = ? THEN 0
                    WHEN lower(name) LIKE ? || '%' ESCAPE '\' THEN 1
                    WHEN lower(name) LIKE '% ' || ? || '%' ESCAPE '\' THEN 2
                    WHEN lower(brand) LIKE '%' || ? || '%' ESCAPE '\'
                      OR lower(name) LIKE '%' || ? || '%' ESCAPE '\' THEN 3
                    ELSE 4
                  END,
                  vote_count DESC
            """.trimIndent()
            repeat(5) { args += t }
        }
        args += limit.toString()
        return queryPerfumes(
            "SELECT * FROM perfumes WHERE $where $orderBy LIMIT ?",
            args.toTypedArray()
        )
    }

    private fun querySingleToken(token: String, limit: Int): List<Perfume> {
        val sql = """
            SELECT p.* FROM perfumes_fts f
            JOIN perfumes p ON p.id = f.rowid
            WHERE perfumes_fts MATCH ?
            ORDER BY p.vote_count DESC
            LIMIT ?
        """.trimIndent()
        return queryPerfumes(sql, arrayOf("$token*", limit.toString()))
    }

    /**
     * Multi-token AND without compound MATCH: run one single-token prefix
     * query per token and intersect the id sets in Kotlin.
     *
     * Why: on Android's SQLite, compound MATCH with AND under tokenize=porter
     * returns ZERO rows in every shape tested on-device (quoted prefix,
     * unquoted prefix, plain stemmed terms; both token orders; same- and
     * cross-column) — while desktop SQLite 3.53 handles all of them. Single
     * prefix terms work everywhere. Intersection preserves the first token's
     * vote-descending order. Per-token fetch is capped (popularity-ordered),
     * which is the right bias for catalogue search results.
     */
    private fun queryTokenIntersection(tokens: List<String>, limit: Int): List<Perfume> {
        if (tokens.size == 1) return querySingleToken(tokens.first(), limit)
        val firstRows = querySingleToken(tokens.first(), MULTI_TOKEN_FETCH)
        if (firstRows.isEmpty()) return emptyList()
        var intersection = firstRows.map { it.id }.toSet()
        for (token in tokens.drop(1)) {
            val rows = querySingleToken(token, MULTI_TOKEN_FETCH)
            if (rows.isEmpty()) return emptyList()
            intersection = intersection.intersect(rows.map { it.id }.toSet())
            if (intersection.isEmpty()) return emptyList()
        }
        return firstRows.filter { it.id in intersection }.take(limit)
    }

    /**
     * Every real concentration variant of [perfume] in perfumes.db: sibling
     * rows with the same brand + base name (see [ConcentrationFamily]).
     * Falls back to just [perfume] if the catalogue is unavailable.
     */
    suspend fun concentrationFamily(perfume: Perfume): List<Perfume> =
        withContext(Dispatchers.IO) {
            try {
                ensureCatalogueReady()
                val rows = queryPerfumes(
                    "SELECT * FROM perfumes WHERE lower(brand) = lower(?)",
                    arrayOf(perfume.brand)
                )
                ConcentrationFamily.family(rows, perfume)
            } catch (e: Exception) {
                listOf(perfume)
            }
        }

    suspend fun count(): Long = withContext(Dispatchers.IO) {
        ensureCatalogueReady()
        synchronized(lock) {
            db().rawQuery("SELECT COUNT(*) FROM perfumes", null).use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            }
        }
    }

    private fun queryPerfumes(sql: String, args: Array<String>): List<Perfume> = synchronized(lock) {
        db().rawQuery(sql, args).use { cursor ->
            val out = ArrayList<Perfume>(cursor.count)
            while (cursor.moveToNext()) out.add(cursor.toPerfume())
            out
        }
    }

    private fun android.database.Cursor.toPerfume(): Perfume {
        fun idx(name: String) = getColumnIndexOrThrow(name)
        return Perfume(
            id = getLong(idx("id")),
            slug = getString(idx("slug")) ?: "",
            name = getString(idx("name")) ?: "",
            brand = getString(idx("brand")) ?: "",
            year = if (isNull(idx("year"))) null else getInt(idx("year")),
            collection = getString(idx("collection")) ?: "",
            gender = getString(idx("gender")) ?: "",
            url = getString(idx("url")) ?: "",
            ratingAvg = getFloat(idx("rating_avg")),
            voteCount = getInt(idx("vote_count")),
            longevityAvg = getFloat(idx("longevity_avg")),
            sillageAvg = getFloat(idx("sillage_avg")),
            priceValueAvg = getFloat(idx("price_value_avg")),
            have = getInt(idx("have")),
            want = getInt(idx("want")),
            winter = getInt(idx("winter")),
            spring = getInt(idx("spring")),
            summer = getInt(idx("summer")),
            autumn = getInt(idx("autumn")),
            day = getInt(idx("day")),
            night = getInt(idx("night")),
            people = getInt(idx("people")),
            accordsRaw = getString(idx("accords")) ?: "",
            notesTopRaw = getString(idx("notes_top")) ?: "",
            notesMiddleRaw = getString(idx("notes_middle")) ?: "",
            notesBaseRaw = getString(idx("notes_base")) ?: "",
            notesFlatRaw = getString(idx("notes_flat")) ?: "",
            perfumers = getString(idx("perfumers")) ?: "",
            description = getString(idx("description")) ?: ""
        )
    }

    companion object {
        private const val ASSET_NAME = "perfumes.db"
        private const val DB_NAME = "perfumes_catalogue.db"

        /** Per-token fetch cap for multi-token intersection (popularity-ordered). */
        private const val MULTI_TOKEN_FETCH = 500

        /** Tier-2 LIKE fallback runs when the FTS tier returns fewer rows. */
        internal const val LIKE_FALLBACK_THRESHOLD = 15

        /** Max rows pulled per LIKE fallback query (popularity-ordered). */
        private const val LIKE_FETCH = 500

        /** Cap on merged fetch for paged All-tab queries. */
        private const val PAGE_FETCH_CAP = 1000

        /**
         * Sanitizes a raw query into clean lowercase alphanumeric tokens:
         * split on any non-letter/digit run, so punctuation (- ' . * "),
         * quotes and MATCH operators (OR/AND/NOT/NEAR/^/:/etc.) can never
         * become MATCH syntax — "al-haramain" and "al haramain" both yield
         * [al, haramain], "l'eau" yields [l, eau], "a*men" yields [a, men].
         * Bounds: each token capped at 64 chars, at most 8 tokens.
         */
        internal fun normalizeTokens(query: String): List<String> = query
            .lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .map { it.trim().take(64) }
            .filter { it.isNotEmpty() }
            .take(8)

        /** Lowercase, punctuation-to-space, whitespace-collapsed text for tier matching. */
        internal fun normalizeText(s: String): String = s
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex(" +"), " ")

        /** Escapes LIKE wildcards in a user token (paired with ESCAPE '\'). */
        internal fun escapeLike(token: String): String =
            token.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

        /** Tier-2 trigger: FTS prefix search found too little to be trusted alone. */
        internal fun shouldLikeFallback(ftsResultCount: Int): Boolean =
            ftsResultCount < LIKE_FALLBACK_THRESHOLD

        /**
         * Relevance tier (lower is better), computed on normalized text —
         * strict priority: 0 exact full-name match · 1 name starts with the
         * query · 2 every token is a whole word in the name (word-boundary
         * match, e.g. "ice" in "Hawas Ice") · 3 all tokens present in
         * name+brand combined, or any token as substring of name/brand ·
         * 4 only in accords/notes · 5 no token anywhere.
         */
        internal fun relevanceTier(p: Perfume, tokens: List<String>): Int {
            if (tokens.isEmpty()) return 5
            val q = tokens.joinToString(" ")
            val nameN = normalizeText(p.name)
            val brandN = normalizeText(p.brand)
            if (nameN == q) return 0
            if (nameN.startsWith(q)) return 1
            val nameWords = nameN.split(" ")
            if (tokens.all { it in nameWords }) return 2
            val nameBrand = "$nameN $brandN"
            if (tokens.all { it in nameBrand } || tokens.any { it in nameN || it in brandN }) return 3
            val rest = (p.accordsRaw + " " + p.notesFlatRaw).lowercase()
            if (tokens.any { it in rest }) return 4
            return 5
        }

        /**
         * Prominence group for ordering: exact(0) | name-embedded query —
         * prefix or whole-word tier (1) | partial name/brand (2) |
         * accords/notes only (3). Within a group, votes DESC then
         * suitability DESC decide (see hybridSearch).
         */
        internal fun relevanceGroup(tier: Int): Int = when (tier) {
            0 -> 0
            1, 2 -> 1
            3 -> 2
            else -> 3
        }

        /**
         * Tier-2 trigger: too few FTS hits, OR a short (≤3 char) single-token
         * query. Short queries like "ice" always run the LIKE fallback too:
         * the FTS prefix tier is vote-capped and can truncate "Hawas Ice"
         * out of the pool before relevance ranking ever sees it.
         */
        internal fun shouldRunLike(tokens: List<String>, ftsResultCount: Int): Boolean =
            shouldLikeFallback(ftsResultCount) ||
                (tokens.size == 1 && tokens[0].length <= 3)

        /**
         * Must match `PRAGMA user_version` in scripts/build_perfumes_db.py.
         * Bump both together on catalogue schema rebuilds (v2 = external-content FTS4);
         * a mismatch forces a re-copy of the asset on next launch. The Room
         * wardrobe database is a separate file and is never touched here.
         */
        private const val EXPECTED_USER_VERSION = 2

        private fun catalogueUserVersion(file: File): Int = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
        } catch (e: Exception) {
            -1
        }
    }
}
