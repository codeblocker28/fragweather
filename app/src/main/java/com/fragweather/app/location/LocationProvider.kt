package com.fragweather.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.location.Geocoder
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Coordinates(val latitude: Double, val longitude: Double, val isFallback: Boolean)

object LocationProvider {
    /** Cap for a reverse-geocoded label persisted to DataStore (real city names are far shorter). */
    const val MAX_CITY_NAME_LENGTH = 80

    /** Dhaka — sensible default for this app's home region when permission is denied. */
    val FALLBACK = Coordinates(latitude = 23.8103, longitude = 90.4125, isFallback = true)

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Device coordinates via FusedLocationProviderClient, bounded to a single
     * 5-second budget for the whole live resolution (cached last-known first,
     * then one fresh balanced-power fix). Indoor GPS that stalls past the
     * budget times out cleanly via [withTimeoutOrNull] and falls back to
     * [FALLBACK] — the caller never hangs.
     */
    suspend fun currentCoordinates(context: Context): Coordinates {
        if (!hasPermission(context)) return FALLBACK
        val client: FusedLocationProviderClient =
            LocationServices.getFusedLocationProviderClient(context)

        val live = withTimeoutOrNull(5_000L) {
            val last = runCatching { client.lastLocation.awaitNullable() }.getOrNull()
            last ?: runCatching {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).awaitNullable()
            }.getOrNull()
        }
        return live?.let { Coordinates(it.latitude, it.longitude, isFallback = false) } ?: FALLBACK
    }

    /**
     * Reverse-geocodes live coordinates to a human area/city name for the
     * location pill (locality → sub-admin → admin → feature name). Returns
     * null when geocoding is unavailable or yields nothing usable; callers
     * fall back to the cached detected name, then "Your location".
     */
    suspend fun detectedCityName(context: Context, coords: Coordinates): String? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (coords.isFallback || !Geocoder.isPresent()) {
                null
            } else {
                runCatching {
                    @Suppress("DEPRECATION")
                    // Privacy rule (same as the weather query/cache): never hand
                    // exact GPS fixes to the network geocoder backend — a
                    // 2-decimal (~1 km) fix still resolves locality/admin area.
                    val results = Geocoder(context, Locale.getDefault())
                        .getFromLocation(roundCoord(coords.latitude), roundCoord(coords.longitude), 1)
                    val first = results?.firstOrNull()
                    pickCityName(
                        locality = first?.locality,
                        subAdminArea = first?.subAdminArea,
                        adminArea = first?.adminArea,
                        featureName = first?.featureName
                    )
                }.getOrNull()
            }
        }

    /** First non-blank administrative name, trimmed and length-capped; null when all blank. */
    internal fun pickCityName(
        locality: String?,
        subAdminArea: String?,
        adminArea: String?,
        featureName: String?
    ): String? = listOfNotNull(locality, subAdminArea, adminArea, featureName)
        .firstOrNull { it.isNotBlank() }?.trim()?.take(MAX_CITY_NAME_LENGTH)

    /** Two-decimal coordinate rounding (privacy rule for queries + cache). */
    internal fun roundCoord(value: Double): Double =
        (value * 100).roundToInt() / 100.0
}

/** Bridges a Play Services Task<Location?> into a coroutine without an extra dependency. */
private suspend fun com.google.android.gms.tasks.Task<android.location.Location?>.awaitNullable(): android.location.Location? =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { location -> if (cont.isActive) cont.resume(location) }
        addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        addOnCanceledListener { if (cont.isActive) cont.cancel() }
        cont.invokeOnCancellation {
            // Nothing to unsubscribe; the timeout wrapper abandons the result.
        }
    }
