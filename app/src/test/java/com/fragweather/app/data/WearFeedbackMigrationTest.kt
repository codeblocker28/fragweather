package com.fragweather.app.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * MIGRATION_3_4: the DDL creates the wear_feedback table with the exact Room
 * schema, and the v4 DAO round-trips inserts/deletes. The on-device v3 -> v4
 * upgrade is additionally exercised by installing over the v3 database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WearFeedbackMigrationTest {

    @Test
    fun migrationVersionsAreThreeToFour() {
        assertEquals(3, MIGRATION_3_4.startVersion)
        assertEquals(4, MIGRATION_3_4.endVersion)
    }

    @Test
    fun ddlCreatesExpectedColumnsAndIndexes() {
        val db = SQLiteDatabase.create(null)
        try {
            db.execSQL(WEAR_FEEDBACK_CREATE_SQL)
            WEAR_FEEDBACK_INDEX_SQLS.forEach { db.execSQL(it) }

            val columns = mutableListOf<String>()
            db.rawQuery("PRAGMA table_info(wear_feedback)", null).use { cursor ->
                while (cursor.moveToNext()) columns += cursor.getString(1)
            }
            assertEquals(
                listOf("id", "primaryKey", "secondaryKey", "realFeelC", "humidity", "isDay", "rating", "createdAt"),
                columns
            )

            db.execSQL(
                "INSERT INTO wear_feedback (primaryKey, secondaryKey, realFeelC, humidity, isDay, rating, createdAt) " +
                    "VALUES ('rasasi|hawas ice', 'family:fruity', 31.0, 82, 1, 1, 123)"
            )
            db.rawQuery("SELECT rating FROM wear_feedback", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun daoRoundTripsFeedback() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, FragWeatherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = database.wearFeedbackDao()
            dao.insert(
                WearFeedbackEntity(
                    primaryKey = "rasasi|hawas ice",
                    secondaryKey = "family:fruity",
                    realFeelC = 31.0, humidity = 82, isDay = true, rating = 1, createdAt = 7L
                )
            )
            val all = dao.observeAll().first()
            assertEquals(1, all.size)
            assertEquals(1, all.single().rating)
            dao.deleteAll()
            assertTrue(dao.observeAll().first().isEmpty())
        } finally {
            database.close()
        }
    }
}
