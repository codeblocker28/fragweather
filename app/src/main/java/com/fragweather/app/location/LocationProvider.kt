package com.fragweather.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Coordinates(val latitude: Double, val longitude: Double, val isFallback: Boolean)

object LocationProvider {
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
