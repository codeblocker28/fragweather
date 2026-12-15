package com.fragweather.app.scoring

import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WearFeedbackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Personal wear-feedback bias: exact matches weigh most, weather band dampens, clamped to [-15, 15]. */
class WearFeedbackBiasTest {

    private val hawas = Perfume(
        id = 89050, name = "Hawas Ice", brand = "Rasasi",
        longevityAvg = 3.81f, sillageAvg = 2.72f,
        accordsRaw = "fruity:100|citrus:89|musky:29"
    )
    private val supremacy = Perfume(
        id = 64372, name = "Supremacy Incense", brand = "Afnan",
        longevityAvg = 4.09f, sillageAvg = 2.98f,
        accordsRaw = "smoky:85|woody:48|amber:40"
    )

    private fun row(
        primary: String, secondary: String, rating: Int,
        temp: Double = 30.0, humidity: Int = 80
    ) = WearFeedbackEntity(
        primaryKey = primary, secondaryKey = secondary,
        realFeelC = temp, humidity = humidity, isDay = true, rating = rating, createdAt = 0L
    )

    @Test
    fun `thumbs up in similar weather biases positive and thumbs down negative`() {
        val key = WearFeedbackKeys.bottleKey(hawas)
        val family = WearFeedbackKeys.familyKey(WearFeedbackKeys.familyOf(hawas))
        val up = listOf(row(key, family, rating = 1))
        val down = listOf(row(key, family, rating = -1))
        assertEquals(2, WearFeedbackBias.bottleBias(up, hawas, 32.0, 85))
        assertEquals(-2, WearFeedbackBias.bottleBias(down, hawas, 32.0, 85))
    }

    @Test
    fun `far weather band dampens the bias`() {
        val key = WearFeedbackKeys.bottleKey(hawas)
        val history = listOf(row(key, "", rating = 1, temp = 10.0, humidity = 40))
        val inBand = WearFeedbackBias.bottleBias(history, hawas, 10.0, 40)
        val farBand = WearFeedbackBias.bottleBias(history, hawas, 32.0, 90)
        assertEquals(2, inBand)
        assertTrue(farBand < inBand)
    }

    @Test
    fun `bias is clamped to the fifteen point bounds`() {
        val key = WearFeedbackKeys.bottleKey(hawas)
        val many = List(20) { row(key, "", rating = 1) }
        assertEquals(15, WearFeedbackBias.bottleBias(many, hawas, 30.0, 80))
        val manyDown = List(20) { row(key, "", rating = -1) }
        assertEquals(-15, WearFeedbackBias.bottleBias(manyDown, hawas, 30.0, 80))
    }

    @Test
    fun `pair bias rewards the exact proven pair`() {
        val baseKey = WearFeedbackKeys.bottleKey(supremacy)
        val topKey = WearFeedbackKeys.bottleKey(hawas)
        val history = listOf(
            row(baseKey, topKey, rating = 1),
            row(baseKey, topKey, rating = 1),
            row(baseKey, "", rating = -1)
        )
        // 2 exact-pair hits (3.0 each) - 1 base-bottle hit (1.0) = +5 in-band.
        assertEquals(5, WearFeedbackBias.pairBias(history, supremacy, hawas, 30.0, 80))
    }

    @Test
    fun `empty history yields zero bias`() {
        assertEquals(0, WearFeedbackBias.bottleBias(emptyList(), hawas, 30.0, 80))
        assertEquals(0, WearFeedbackBias.pairBias(emptyList(), supremacy, hawas, 30.0, 80))
    }
}
