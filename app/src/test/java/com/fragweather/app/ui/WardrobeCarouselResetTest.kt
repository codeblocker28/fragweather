package com.fragweather.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Wardrobe shelf (#2+) scroll reset: the LaunchedEffect in HomeScreen keys
 * on [shelfResetKey] and scrolls to [SHELF_START_INDEX] (= #2 card, index 0)
 * whenever mood, occasion, top-ranked bottle, or list size changes.
 * (The Compose scroll itself needs UI-test infra; the trigger logic and
 * target index are pure and asserted here.)
 */
class WardrobeCarouselResetTest {

    @Test
    fun `shelf resets to index zero which is the number two card`() {
        assertEquals(0, SHELF_START_INDEX)
    }

    @Test
    fun `identical shelf state keeps the same key so no reset occurs`() {
        val a = shelfResetKey("All", "All", 42L, 8)
        val b = shelfResetKey("All", "All", 42L, 8)
        assertEquals(a, b)
    }

    @Test
    fun `mood change forces a reset to number two`() {
        assertNotEquals(
            shelfResetKey("All", "All", 42L, 8),
            shelfResetKey("Fresh", "All", 42L, 8)
        )
    }

    @Test
    fun `occasion change forces a reset to number two`() {
        assertNotEquals(
            shelfResetKey("All", "All", 42L, 8),
            shelfResetKey("All", "Office", 42L, 8)
        )
    }

    @Test
    fun `re-sort changing the top bottle forces a reset to number two`() {
        assertNotEquals(
            shelfResetKey("All", "Party", 42L, 8),
            shelfResetKey("All", "Party", 7L, 8)
        )
    }

    @Test
    fun `wardrobe size change forces a reset to number two`() {
        assertNotEquals(
            shelfResetKey("All", "All", 42L, 8),
            shelfResetKey("All", "All", 42L, 9)
        )
        assertNotEquals(
            shelfResetKey("All", "All", null, 0),
            shelfResetKey("All", "All", 42L, 1)
        )
    }
}
