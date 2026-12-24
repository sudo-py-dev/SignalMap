package dev.sudopy.signalmap.location

import android.Manifest
import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteConstraintException
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.firstUsableFix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStreamReader

internal fun hasPreciseLocation(context: Context): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
    PackageManager.PERMISSION_GRANTED

internal suspend fun findUsableLocation(context: Context, tap: Long): GpsFix? = withTimeoutOrNull(10_000L) {
    gpsFixes(context, 0L).map { sample: LocationSample -> sample.fix }.firstUsableFix(tap, SystemClock::elapsedRealtime)
}

private fun Location.toFix() = GpsFix(
    latitude,
    longitude,
    if (hasAccuracy()) accuracy else -1f,
    elapsedRealtimeNanos / 1_000_000,
    speedMps = speed.takeIf { hasSpeed() },
    course = bearing.takeIf { hasBearing() && (!hasBearingAccuracy() || bearingAccuracyDegrees <= 30f) },
)

/** Map location can fall back to direct GPS; survey pins still use their own strict GPS check. */
internal fun liveFixes(context: Context, intervalMs: Long): Flow<LocationSample> {
    val manager = context.getSystemService(LocationManager::class.java)
    val fused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)
    val gps = { gpsFixes(context, intervalMs) }
    if (!fused) return acceptedMapLocation(gps(), null, SystemClock::elapsedRealtime)
    val fallback = gps.takeIf { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
    return acceptedMapLocation(gpsFixes(context, intervalMs, LocationManager.FUSED_PROVIDER), fallback, SystemClock::elapsedRealtime)
}

/**
 * Location readings while collected. Ends quietly when GPS is off, permission is missing, or the provider is
 * turned off, so callers can simply restart collection when those change.
 */
private fun gpsFixes(context: Context, intervalMs: Long, provider: String = LocationManager.GPS_PROVIDER): Flow<LocationSample> = callbackFlow {
    val manager = context.getSystemService(LocationManager::class.java)
    val listener = object : LocationListenerCompat {
        override fun onLocationChanged(location: Location) {
            trySend(LocationSample(location.toFix(), cached = false))
        }

        override fun onProviderDisabled(provider: String) {
            close()
        }
    }
    try {
        if (!manager.isProviderEnabled(provider)) {
            close()
        } else {
            manager.getLastKnownLocation(provider)?.let { trySend(LocationSample(it.toFix(), cached = true)) }
            val request = LocationRequestCompat.Builder(intervalMs)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                .build()
            LocationManagerCompat.requestLocationUpdates(manager, provider, request, listener, Looper.getMainLooper())
        }
    } catch (_: SecurityException) {
        close()
    } catch (_: IllegalArgumentException) {
        close()
    }
    awaitClose { manager.removeUpdates(listener) }
}

internal data class LocationSample(val fix: GpsFix, val cached: Boolean)
