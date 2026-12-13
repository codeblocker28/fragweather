package com.fragweather.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

/**
 * Regression tests for the Open-Meteo hardening in WeatherSanitizer:
 * hostile numbers must be clamped or rejected, never cached/displayed raw,
 * and response bodies must be capped before they reach the JSON parser.
 */
class WeatherSanitizerTest {

    private fun weather(
        temperatureC: Double,
        apparentTemperatureC: Double,
        humidityPercent: Int,
        windSpeedKmh: Double,
        weatherCode: Int
    ) = Weather(
        temperatureC = temperatureC,
        apparentTemperatureC = apparentTemperatureC,
        humidityPercent = humidityPercent,
        windSpeedKmh = windSpeedKmh,
        isDay = true,
        weatherCode = weatherCode,
        latitude = 23.81,
        longitude = 90.41,
        fetchedAtMillis = 0L
    )

    @Test
    fun `clamps out-of-range values instead of caching them`() {
        val safe = requireNotNull(
            WeatherSanitizer.sanitizeWeather(
                weather(
                    temperatureC = 9999.0,
                    apparentTemperatureC = 9999.0,
                    humidityPercent = -50,
                    windSpeedKmh = 5000.0,
                    weatherCode = 1000
                )
            )
        )
        assertEquals(WeatherSanitizer.MAX_TEMPERATURE_C, safe.temperatureC, 0.0)
        assertEquals(WeatherSanitizer.MAX_TEMPERATURE_C, safe.apparentTemperatureC, 0.0)
        assertEquals(0, safe.humidityPercent)
        assertEquals(WeatherSanitizer.MAX_WIND_KMH, safe.windSpeedKmh, 0.0)
        assertEquals(WeatherSanitizer.MAX_WEATHER_CODE, safe.weatherCode)
    }

    @Test
    fun `clamps extreme cold and negative wind`() {
        val safe = requireNotNull(
            WeatherSanitizer.sanitizeWeather(
                weather(-9999.0, -9999.0, 120, -50.0, 0)
            )
        )
        assertEquals(WeatherSanitizer.MIN_TEMPERATURE_C, safe.temperatureC, 0.0)
        assertEquals(WeatherSanitizer.MIN_TEMPERATURE_C, safe.apparentTemperatureC, 0.0)
        assertEquals(100, safe.humidityPercent)
        assertEquals(0.0, safe.windSpeedKmh, 0.0)
    }

    @Test
    fun `rejects NaN and Infinity in any double`() {
        assertNull(WeatherSanitizer.sanitizeWeather(weather(Double.NaN, 20.0, 50, 10.0, 0)))
        assertNull(WeatherSanitizer.sanitizeWeather(weather(20.0, Double.POSITIVE_INFINITY, 50, 10.0, 0)))
        assertNull(WeatherSanitizer.sanitizeWeather(weather(20.0, 21.0, 50, Double.NaN, 0)))
        assertNull(WeatherSanitizer.sanitizeWeather(weather(20.0, 21.0, 50, Double.NEGATIVE_INFINITY, 0)))
    }

    @Test
    fun `passes a valid reading through unchanged`() {
        val input = weather(24.5, 26.0, 61, 11.5, 61)
        assertEquals(input, WeatherSanitizer.sanitizeWeather(input))
    }

    @Test
    fun `bounded read accepts a body exactly at the limit`() {
        val body = ByteArray(WeatherSanitizer.MAX_RESPONSE_BYTES) { 0x61 }
        val text = WeatherSanitizer.readBounded(ByteArrayInputStream(body))
        assertEquals(WeatherSanitizer.MAX_RESPONSE_BYTES, text.length)
    }

    @Test
    fun `bounded read rejects one byte over the limit`() {
        val body = ByteArray(WeatherSanitizer.MAX_RESPONSE_BYTES + 1) { 0x61 }
        try {
            WeatherSanitizer.readBounded(ByteArrayInputStream(body))
            org.junit.Assert.fail("expected ResponseTooLargeException")
        } catch (e: WeatherSanitizer.ResponseTooLargeException) {
            assertEquals(WeatherSanitizer.MAX_RESPONSE_BYTES, e.limit)
        }
    }

    @Test
    fun `bounded read handles empty bodies`() {
        assertEquals("", WeatherSanitizer.readBounded(ByteArrayInputStream(ByteArray(0))))
    }
}