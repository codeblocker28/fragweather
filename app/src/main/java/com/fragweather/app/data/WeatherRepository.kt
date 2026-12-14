package com.fragweather.app.data

import com.fragweather.app.location.LocationProvider

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Context.weatherDataStore by preferencesDataStore(name = "weather_cache")

data class Weather(
    /** Air temperature, °C */
    val temperatureC: Double,
    /** RealFeel — Open-Meteo apparent_temperature, °C */
    val apparentTemperatureC: Double,
    val humidityPercent: Int,
    /** Wind at 10 m, km/h (Open-Meteo default unit) */
    val windSpeedKmh: Double,
    val isDay: Boolean,
    /** WMO weather code */
    val weatherCode: Int,
    val latitude: Double,
    val longitude: Double,
    /** Epoch millis when this reading was fetched. */
    val fetchedAtMillis: Long,
    /** True when served from the 2-hour DataStore cache instead of the network. */
    val fromCache: Boolean = false,
    /** True when no fresh or cached reading exists and a seasonal estimate is shown. */
    val estimated: Boolean = false
) {
    val weatherLabel: String get() = weatherCodeLabel(weatherCode)

    companion object {
        fun weatherCodeLabel(code: Int): String = when (code) {
            0 -> "Clear sky"
            1 -> "Mainly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            56, 57 -> "Freezing drizzle"
            61 -> "Slight rain"
            63 -> "Moderate rain"
            65 -> "Heavy rain"
            66, 67 -> "Freezing rain"
            71, 73, 75 -> "Snow"
            77 -> "Snow grains"
            80, 81, 82 -> "Rain showers"
            85, 86 -> "Snow showers"
            95 -> "Thunderstorm"
            96, 99 -> "Thunderstorm, hail"
            else -> "Unknown"
        }

        /** Last-resort estimate (late-monsoon Dhaka-ish) so scoring/UI never blank out offline. */
        fun estimate(lat: Double, lon: Double): Weather = Weather(
            temperatureC = 30.0,
            apparentTemperatureC = 33.0,
            humidityPercent = 75,
            windSpeedKmh = 12.0,
            isDay = true,
            weatherCode = 2,
            latitude = lat,
            longitude = lon,
            fetchedAtMillis = System.currentTimeMillis(),
            estimated = true
        )
    }
}

/**
 * Open-Meteo (no API key) with a 2-hour DataStore cache.
 * Endpoint:
 * https://api.open-meteo.com/v1/forecast?latitude={lat}&longitude={lon}
 *   &current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,is_day,weather_code
 */
class WeatherRepository(private val context: Context) {

    private val store = context.weatherDataStore

    suspend fun getWeather(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): Weather = withContext(Dispatchers.IO) {
        val cached = readCache()
        val fresh = cached != null &&
            (System.currentTimeMillis() - cached.fetchedAtMillis) < CACHE_TTL_MILLIS &&
            kotlin.math.abs(cached.latitude - latitude) < 0.25 &&
            kotlin.math.abs(cached.longitude - longitude) < 0.25

        if (!forceRefresh && fresh) {
            return@withContext cached!!.copy(fromCache = true)
        }
        try {
            val freshWeather = fetchFromOpenMeteo(latitude, longitude)
            writeCache(freshWeather)
            freshWeather
        } catch (e: CancellationException) {
            throw e // structured concurrency: never convert cancellation into stale-cache fallback
        } catch (e: Exception) {
            // Offline after expiry: stale cache beats an error screen. Coordinates are
            // rounded for the estimate too, so no 6-decimal fix is held in memory.
            cached?.copy(fromCache = true)
                ?: Weather.estimate(
                    LocationProvider.roundCoord(latitude),
                    LocationProvider.roundCoord(longitude)
                )
        }
    }

    private suspend fun readCache(): Weather? {
        val prefs = store.data.first()
        // Defence in depth: a legacy or poisoned cache must never be served raw.
        return snapshotToWeather(prefs)?.let(WeatherSanitizer::sanitizeWeather)
    }

    private fun snapshotToWeather(p: androidx.datastore.preferences.core.Preferences): Weather? {
        val temp = p[KEY_TEMPERATURE] ?: return null
        return Weather(
            temperatureC = temp,
            apparentTemperatureC = p[KEY_APPARENT] ?: temp,
            humidityPercent = p[KEY_HUMIDITY] ?: 50,
            windSpeedKmh = p[KEY_WIND] ?: 0.0,
            isDay = p[KEY_IS_DAY] ?: true,
            weatherCode = p[KEY_CODE] ?: 0,
            latitude = p[KEY_LAT] ?: 0.0,
            longitude = p[KEY_LON] ?: 0.0,
            fetchedAtMillis = p[KEY_FETCHED_AT] ?: 0L,
            fromCache = true
        )
    }

    /** Persist the last reverse-geocoded city name for offline fallback. */
    suspend fun saveDetectedCity(name: String) {
        store.edit { it[KEY_CITY] = name }
    }

    suspend fun detectedCity(): String? = store.data.first()[KEY_CITY]

    private suspend fun writeCache(w: Weather) {
        store.edit { p ->
            p[KEY_TEMPERATURE] = w.temperatureC
            p[KEY_APPARENT] = w.apparentTemperatureC
            p[KEY_HUMIDITY] = w.humidityPercent
            p[KEY_WIND] = w.windSpeedKmh
            p[KEY_IS_DAY] = w.isDay
            p[KEY_CODE] = w.weatherCode
            p[KEY_LAT] = w.latitude
            p[KEY_LON] = w.longitude
            p[KEY_FETCHED_AT] = w.fetchedAtMillis
        }
    }

    private fun fetchFromOpenMeteo(lat: Double, lon: Double): Weather {
        // Privacy rule: coordinates rounded to ~2 decimals before they
        // leave the device (query) and before they are cached.
        val rLat = LocationProvider.roundCoord(lat)
        val rLon = LocationProvider.roundCoord(lon)
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$rLat&longitude=$rLon" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,is_day,weather_code"
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            // A 3xx from a hostile portal/proxy is not weather data: never
            // follow it to an arbitrary host — treat it as a fetch failure
            // and serve cache/estimate instead.
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "FragWeather/1.0 Android")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Open-Meteo HTTP $code")
            // Hard size ceiling: a multi-MB/compressed bomb must not OOM the process.
            // The reader also closes the stream; disconnect() follows in finally.
            val body = WeatherSanitizer.readBounded(connection.inputStream)
            val current = JSONObject(body).optJSONObject("current")
                ?: throw IllegalStateException("Open-Meteo response missing 'current'")
            val weather = Weather(
                // optDouble returns NaN when a key is missing/non-numeric, which
                // sanitizeWeather rejects rather than silently caching 0.0.
                temperatureC = current.optDouble("temperature_2m"),
                apparentTemperatureC = current.optDouble("apparent_temperature", current.optDouble("temperature_2m")),
                humidityPercent = current.optInt("relative_humidity_2m", 50),
                windSpeedKmh = current.optDouble("wind_speed_10m"),
                isDay = current.optInt("is_day", 1) == 1,
                weatherCode = current.optInt("weather_code", 0),
                latitude = rLat,
                longitude = rLon,
                fetchedAtMillis = System.currentTimeMillis(),
                fromCache = false
            )
            return WeatherSanitizer.sanitizeWeather(weather)
                ?: throw IllegalStateException("Open-Meteo response failed numeric validation")
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val CACHE_TTL_MILLIS: Long = 2L * 60 * 60 * 1000 // 2 hours

        private val KEY_TEMPERATURE = doublePreferencesKey("temperature_2m")
        private val KEY_CITY = stringPreferencesKey("detected_city_name")
        private val KEY_APPARENT = doublePreferencesKey("apparent_temperature")
        private val KEY_HUMIDITY = intPreferencesKey("relative_humidity_2m")
        private val KEY_WIND = doublePreferencesKey("wind_speed_10m")
        private val KEY_IS_DAY = booleanPreferencesKey("is_day")
        private val KEY_CODE = intPreferencesKey("weather_code")
        private val KEY_LAT = doublePreferencesKey("latitude")
        private val KEY_LON = doublePreferencesKey("longitude")
        private val KEY_FETCHED_AT = longPreferencesKey("fetched_at")
    }
}
