package com.fragweather.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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

    /** Copies the asset on first launch. Safe to call repeatedly / concurrently. */
    suspend fun ensureCatalogueReady(): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (database != null) return@withContext
            val target = dbFile
            val needsCopy = !target.exists() || target.length() == 0L ||
                catalogueUserVersion(target) != EXPECTED_USER_VERSION
            if (needsCopy) {
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "$DB_NAME.tmp")
                context.assets.open(ASSET_NAME).use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output, BUFFER_SIZE) }
                }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
            // Drop any stale sidecar files from a previous writable open.
            File("${target.path}-journal").delete()
            File("${target.path}-wal").delete()
            File("${target.path}-shm").delete()
            database = SQLiteDatabase.openDatabase(
                target.path, null, SQLiteDatabase.OPEN_READONLY
            )
        }
    }

    private fun db(): SQLiteDatabase =
        database ?: throw IllegalStateException("Catalogue not initialised; call ensureCatalogueReady() first.")

    /** Instant FTS4 search (prefix match per token), popular fragrances first. */
    suspend fun search(query: String, limit: Int = 40): List<Perfume> = withContext(Dispatchers.IO) {
        ensureCatalogueReady()
        val tokens = ftsTokens(query)
        if (tokens.isEmpty()) return@withContext topByVotes(limit)
        // Last-resort guard: a malformed MATCH must degrade to "no results",
        // never crash the search flow with a SQLiteException.
        runCatching { queryTokenIntersection(tokens, limit) }.getOrDefault(emptyList())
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
            val tokens = ftsTokens(query)
            when {
                tokens.isEmpty() -> queryPerfumes(
                    "SELECT * FROM perfumes ORDER BY vote_count DESC LIMIT ? OFFSET ?",
                    arrayOf(limit.toString(), offset.toString())
                )
                tokens.size == 1 -> runCatching {
                    queryPerfumes(
                        """
                        SELECT p.* FROM perfumes_fts f
                        JOIN perfumes p ON p.id = f.rowid
                        WHERE perfumes_fts MATCH ?
                        ORDER BY p.vote_count DESC
                        LIMIT ? OFFSET ?
                        """.trimIndent(),
                        arrayOf("${tokens.first()}*", limit.toString(), offset.toString())
                    )
                }.getOrDefault(emptyList())
                else -> runCatching {
                    queryTokenIntersection(tokens, offset + limit).drop(offset)
                }.getOrDefault(emptyList())
            }
        }

    /**
     * Sanitizes a raw query into alphanumeric FTS tokens: split on any
     * non-letter/digit run, so quotes/operators/punctuation in user input
     * can never become MATCH syntax. (" ` * ^ ( ) : - OR AND NOT NEAR and
     * any other input can only ever produce plain `token*` prefix terms.)
     * Bounds: each token capped at 64 chars, at most 8 tokens — hostile or
     * pasted input stays a cheap, well-formed query.
     */
    private fun ftsTokens(query: String): List<String> = query
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .map { it.trim().take(64) }
        .filter { it.isNotEmpty() }
        .take(8)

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
        private const val BUFFER_SIZE = 1024 * 1024

        /** Per-token fetch cap for multi-token intersection (popularity-ordered). */
        private const val MULTI_TOKEN_FETCH = 500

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
