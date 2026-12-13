package com.fragweather.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {

    @Test
    fun lateNightTwoAmIsGoodNight() {
        assertEquals("Good night", greetingForHour(2))
    }

    @Test
    fun morningEightAmIsGoodMorning() {
        assertEquals("Good morning", greetingForHour(8))
    }

    @Test
    fun afternoonTwoPmIsGoodAfternoon() {
        assertEquals("Good afternoon", greetingForHour(14))
    }

    @Test
    fun eveningEightPmIsGoodEvening() {
        assertEquals("Good evening", greetingForHour(20))
    }

    @Test
    fun midnightAndEarlyMorningAreGoodNight() {
        listOf(0, 1, 2, 3, 4).forEach { hour ->
            assertEquals("Good night", greetingForHour(hour))
        }
    }

    @Test
    fun lateNightHoursAreGoodNight() {
        listOf(21, 22, 23).forEach { hour ->
            assertEquals("Good night", greetingForHour(hour))
        }
    }

    @Test
    fun bucketBoundariesAreInclusive() {
        assertEquals("Good morning", greetingForHour(5))
        assertEquals("Good morning", greetingForHour(11))
        assertEquals("Good afternoon", greetingForHour(12))
        assertEquals("Good afternoon", greetingForHour(16))
        assertEquals("Good evening", greetingForHour(17))
        assertEquals("Good evening", greetingForHour(20))
    }
}