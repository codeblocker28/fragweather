package com.fragweather.app.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Live-location naming + coordinate privacy rounding. The pill label is
 * always the reverse-geocoded device position (or its cached value) —
 * there is no preset-city list anywhere in the location stack.
 */
class LocationProviderTest {

    @Test
    fun `pickCityName prefers locality then administrative fallbacks`() {
        assertEquals(
            "Dhaka",
            LocationProvider.pickCityName("Dhaka", "Dhaka District", "Dhaka Division", "Road 5")
        )
        assertEquals(
            "Gazipur",
            LocationProvider.pickCityName(null, "Gazipur", "Dhaka Division", "Road 5")
        )
        assertEquals(
            "Dhaka Division",
            LocationProvider.pickCityName(" ", null, "Dhaka Division", "Road 5")
        )
    }

    @Test
    fun `pickCityName trims and rejects blank-only results`() {
        assertEquals(
            "Uttara",
            LocationProvider.pickCityName("  Uttara  ", null, null, null)
        )
        assertNull(LocationProvider.pickCityName(null, null, null, null))
        assertNull(LocationProvider.pickCityName(" ", "", null, "  "))
    }

    @Test
    fun `pickCityName caps an absurd geocoder label`() {
        val long = "x".repeat(200)
        assertEquals(
            LocationProvider.MAX_CITY_NAME_LENGTH,
            LocationProvider.pickCityName(long, null, null, null)!!.length
        )
    }

    @Test
    fun `roundCoord applies the two decimal privacy rule`() {
        assertEquals(23.81, LocationProvider.roundCoord(23.8103), 0.0)
        assertEquals(90.41, LocationProvider.roundCoord(90.4125), 0.0)
        assertEquals(23.82, LocationProvider.roundCoord(23.816), 0.0)
        assertEquals(-90.41, LocationProvider.roundCoord(-90.4125), 0.0)
        assertEquals(0.0, LocationProvider.roundCoord(0.004), 0.0)
    }
}
