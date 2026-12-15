package com.fragweather.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * A fragrance the user owns. Sprays and attars/oils share this table;
 * [format] holds the [WardrobeFormat] name, [concentration] e.g. "EDP",
 * "EDT", "Parfum" or "Pure Oil".
 *
 * Schema history:
 *  v1: id, perfumeId, name, brand, format, addedAt
 *  v2: + concentration, sizeMl  (MIGRATION_1_2 below, non-destructive)
 *  v3: + customAccords, primarySeason (MIGRATION_2_3, for manually added
 *      scents not in the Fragrantica catalogue; perfumeId = 0 rows)
 * Existing rows are never dropped or rewritten by a migration.
 */
@Entity(tableName = "wardrobe_items")
data class WardrobeItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Catalogue perfume id (perfumes.id), 0 for a manually named bottle. */
    val perfumeId: Long,
    val name: String,
    val brand: String = "",
    /** WardrobeFormat.name: "SPRAY" or "ATTAR". */
    val format: String = WardrobeFormat.SPRAY.name,
    val concentration: String = "EDP",
    val sizeMl: Float? = null,
    /**
     * For custom (non-catalogue) scents: pipe-weighted accords in the same
     * raw format as the catalogue, e.g. "citrus:100|oud:80". Empty for
     * catalogue bottles, which score from their perfumes row instead.
     */
    val customAccords: String = "",
    /**
     * For custom scents: ALL_SEASON / SUMMER / WINTER / SPRING / FALL.
     * Catalogue bottles keep ALL_SEASON and score from real season votes.
     */
    val primarySeason: String = "ALL_SEASON",
    val addedAt: Long = System.currentTimeMillis()
) {
    val wardrobeFormat: WardrobeFormat
        get() = runCatching { WardrobeFormat.valueOf(format) }.getOrDefault(WardrobeFormat.SPRAY)
}

@Dao
interface WardrobeDao {
    @Query("SELECT * FROM wardrobe_items ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WardrobeItem>>

    @Query("SELECT * FROM wardrobe_items WHERE perfumeId = :perfumeId ORDER BY addedAt DESC")
    fun observeByPerfumeId(perfumeId: Long): Flow<List<WardrobeItem>>

    @Query("SELECT COUNT(*) FROM wardrobe_items")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM wardrobe_items WHERE perfumeId = :perfumeId ORDER BY addedAt DESC LIMIT 1")
    suspend fun getByPerfumeId(perfumeId: Long): WardrobeItem?

    @Query("SELECT * FROM wardrobe_items WHERE perfumeId IN (:ids) ORDER BY addedAt DESC")
    suspend fun getByPerfumeIds(ids: List<Long>): List<WardrobeItem>

    @Query("SELECT * FROM wardrobe_items WHERE perfumeId = 0 AND lower(name) = lower(:name) AND lower(brand) = lower(:brand) ORDER BY addedAt DESC LIMIT 1")
    suspend fun getCustomByNameBrand(name: String, brand: String): WardrobeItem?

    @Query("DELETE FROM wardrobe_items WHERE perfumeId = :perfumeId AND id != :keepId")
    suspend fun deleteByPerfumeIdExcept(perfumeId: Long, keepId: Long)

    @Query("DELETE FROM wardrobe_items WHERE perfumeId = 0 AND lower(name) = lower(:name) AND lower(brand) = lower(:brand) AND id != :keepId")
    suspend fun deleteCustomExceptByNameBrand(name: String, brand: String, keepId: Long)

    @Update
    suspend fun update(item: WardrobeItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WardrobeItem): Long

    @Delete
    suspend fun delete(item: WardrobeItem)

    @Query("DELETE FROM wardrobe_items WHERE perfumeId = :perfumeId")
    suspend fun deleteByPerfumeId(perfumeId: Long)
}

/**
 * One personal wear-feedback tap (Home Best Match / Layering Lab thumbs).
 * [primaryKey]/[secondaryKey] are WearFeedbackKeys bottle/pair keys (bottle
 * feedback stores "family:<accord>" in secondaryKey); [rating] is +1
 * (worked) or -1 (too heavy). History never leaves the device.
 */
@Entity(
    tableName = "wear_feedback",
    indices = [Index("primaryKey"), Index("secondaryKey")]
)
data class WearFeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val primaryKey: String,
    val secondaryKey: String = "",
    val realFeelC: Double,
    val humidity: Int,
    val isDay: Boolean,
    val rating: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface WearFeedbackDao {
    @Query("SELECT * FROM wear_feedback ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<WearFeedbackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WearFeedbackEntity): Long

    @Query("DELETE FROM wear_feedback")
    suspend fun deleteAll()
}

/** v1 -> v2: adds concentration/sizeMl. Existing rows keep their format + timestamps. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE wardrobe_items ADD COLUMN concentration TEXT NOT NULL DEFAULT 'EDP'")
        db.execSQL("ALTER TABLE wardrobe_items ADD COLUMN sizeMl REAL")
    }
}

/**
 * v2 -> v3: adds custom-scent scoring columns with safe defaults.
 * Pre-existing catalogue rows (e.g. a saved attar) keep every value and
 * simply score with ALL_SEASON + no custom accords, exactly as before.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE wardrobe_items ADD COLUMN customAccords TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE wardrobe_items ADD COLUMN primarySeason TEXT NOT NULL DEFAULT 'ALL_SEASON'")
    }
}

/** DDL for the v4 wear_feedback table (must match the Room-generated schema exactly). */
internal const val WEAR_FEEDBACK_CREATE_SQL: String =
    "CREATE TABLE IF NOT EXISTS `wear_feedback` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`primaryKey` TEXT NOT NULL, `secondaryKey` TEXT NOT NULL, `realFeelC` REAL NOT NULL, " +
        "`humidity` INTEGER NOT NULL, `isDay` INTEGER NOT NULL, `rating` INTEGER NOT NULL, " +
        "`createdAt` INTEGER NOT NULL)"

internal val WEAR_FEEDBACK_INDEX_SQLS: List<String> = listOf(
    "CREATE INDEX IF NOT EXISTS `index_wear_feedback_primaryKey` ON `wear_feedback` (`primaryKey`)",
    "CREATE INDEX IF NOT EXISTS `index_wear_feedback_secondaryKey` ON `wear_feedback` (`secondaryKey`)"
)

/**
 * v3 -> v4: adds the personal wear-feedback table. Non-destructive: wardrobe
 * rows are untouched; the new table starts empty.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(WEAR_FEEDBACK_CREATE_SQL)
        WEAR_FEEDBACK_INDEX_SQLS.forEach { db.execSQL(it) }
    }
}

@Database(
    entities = [WardrobeItem::class, WearFeedbackEntity::class],
    version = 4,
    exportSchema = true
)
abstract class FragWeatherDatabase : RoomDatabase() {
    abstract fun wardrobeDao(): WardrobeDao

    abstract fun wearFeedbackDao(): WearFeedbackDao

    companion object {
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
    }
}
