package com.fragweather.app.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * Pure-Kotlin hardening for the Open-Meteo response path (no Android imports,
 * so it is unit-testable on the JVM).
 *
 * Two failure modes a hostile or compromised HTTPS peer (or a buggy proxy) can
 * produce:
 *  1. an arbitrarily large body — readText() would balloon heap and get the
 *     process OOM-killed, losing the weather UI and any cached state;
 *  2. numeric garbage — NaN/Infinity/out-of-range values pass org.json's
 *     optDouble/optInt straight through, then flow into ScoringEngine and
 *     poison the 2-hour cache and every ranking.
 *
 * Both are handled here before a Weather is ever constructed or cached.
 */
object WeatherSanitizer {

    /** Open-Meteo forecast replies are a few KB; 512 KiB is a generous ceiling. */
    const val MAX_RESPONSE_BYTES = 512 * 1024

    /** Total (not per-read) deadline for the whole response body: defeats slow-drip peers. */
    const val MAX_RESPONSE_DURATION_MILLIS: Long = 15_000L

    // Physical/operational bounds. Anything outside these means the payload is
    // not trustworthy weather data, so it is clamped (never propagated raw).
    const val MIN_TEMPERATURE_C = -90.0
    const val MAX_TEMPERATURE_C = 60.0
    const val MIN_WIND_KMH = 0.0
    const val MAX_WIND_KMH = 400.0
    const val MAX_HUMIDITY_PERCENT = 100
    const val MAX_WEATHER_CODE = 99

    class ResponseTooLargeException(val limit: Int) : IOException("Response exceeded $limit bytes")

    /**
     * Reads at most [maxBytes] from [stream] and closes it, aborting once the
     * total elapsed time exceeds [maxDurationMillis]. The size cap alone is
     * not enough: a slow-drip peer (or hostile captive portal) that stalls
     * just under the socket read timeout between every chunk would otherwise
     * hold the IO thread for minutes. [nanoClock] is injectable for tests.
     *
     * @throws ResponseTooLargeException if the body is larger than [maxBytes];
     * @throws IOException if the total-duration deadline passes.
     * The caller treats both as a fetch failure and serves stale cache/estimate.
     */
    fun readBounded(
        stream: InputStream,
        maxBytes: Int = MAX_RESPONSE_BYTES,
        maxDurationMillis: Long = MAX_RESPONSE_DURATION_MILLIS,
        nanoClock: () -> Long = System::nanoTime
    ): String {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(maxDurationMillis > 0) { "maxDurationMillis must be positive" }
        val buffer = ByteArray(8 * 1024)
        val out = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
        var total = 0
        val startNanos = nanoClock()
        stream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw ResponseTooLargeException(maxBytes)
                out.write(buffer, 0, read)
                val elapsedMillis = (nanoClock() - startNanos) / 1_000_000
                if (elapsedMillis > maxDurationMillis) {
                    throw IOException("Response exceeded ${maxDurationMillis}ms total read deadline")
                }
            }
        }
        return out.toString(Charsets.UTF_8)
    }

    /**
     * Returns [weather] with numeric fields clamped into the safe ranges, or
     * null when any double is NaN/Infinity (never cache or display that).
     *
     * Latitude/longitude are not clamped (they are already rounded to 2
     * decimals by [com.fragweather.app.location.LocationProvider] before
     * construction), but non-finite or out-of-range values are rejected —
     * a poisoned/legacy cache row must never be served raw.
     */
    fun sanitizeWeather(weather: Weather): Weather? {
        if (!weather.temperatureC.isFinite() ||
            !weather.apparentTemperatureC.isFinite() ||
            !weather.windSpeedKmh.isFinite() ||
            !weather.latitude.isFinite() || weather.latitude !in -90.0..90.0 ||
            !weather.longitude.isFinite() || weather.longitude !in -180.0..180.0
        ) {
            return null
        }
        return weather.copy(
            temperatureC = weather.temperatureC.coerceIn(MIN_TEMPERATURE_C, MAX_TEMPERATURE_C),
            apparentTemperatureC = weather.apparentTemperatureC
                .coerceIn(MIN_TEMPERATURE_C, MAX_TEMPERATURE_C),
            humidityPercent = weather.humidityPercent.coerceIn(0, MAX_HUMIDITY_PERCENT),
            windSpeedKmh = weather.windSpeedKmh.coerceIn(MIN_WIND_KMH, MAX_WIND_KMH),
            weatherCode = weather.weatherCode.coerceIn(0, MAX_WEATHER_CODE)
        )
    }
}