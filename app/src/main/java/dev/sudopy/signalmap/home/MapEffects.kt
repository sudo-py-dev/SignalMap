package dev.sudopy.signalmap.home

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.location.LocationAccess
import dev.sudopy.signalmap.location.liveFixes
import dev.sudopy.signalmap.location.pendingCameraFix
import dev.sudopy.signalmap.location.recoveringMapLocation
import dev.sudopy.signalmap.offline.OfflineMaps
import kotlinx.coroutines.delay

private const val LIVE_FIX_INTERVAL_MS = 500L
private const val DRIVING_BROWSE_TIMEOUT_MS = 8_000L
private const val LOCATION_SWITCH_CHECK_MS = 2_000L
private const val GPS_PATIENCE_MS = 15_000L
private const val CENTERED_MESSAGE_MS = 1_500L
private const val CENTERING_PATIENCE_MS = 8_000L

/** Reads GPS only while the map is on the screen, and keeps the map on the phone. */
@Composable
internal fun MapEffects(state: MapState, access: LocationAccess, maps: OfflineMaps) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, access.allowed) {
        if (!access.allowed) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                access.refresh()
                delay(LOCATION_SWITCH_CHECK_MS)
            }
        }
    }
    LaunchedEffect(lifecycle, access.ready, state.locationRetry) {
        state.clearFixes()
        if (!access.ready) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                recoveringMapLocation({ liveFixes(context, LIVE_FIX_INTERVAL_MS) }, SystemClock::elapsedRealtime).collect { sample ->
                    if (sample == null) {
                        state.onSignalLost()
                    } else {
                        if (sample.fix.elapsedMs >= (state.cameraFix?.elapsedMs ?: 0L)) state.cameraFix = sample.fix
                        if (!sample.cached) state.liveFix = sample.fix
                    }
                }
            } finally {
                state.clearFixes()
            }
        }
    }
    LaunchedEffect(state.liveFix, state.waitingForFix, state.following, maps.archive) {
        pendingCameraFix(state.following, state.liveFix, SystemClock.elapsedRealtime())?.let { state.onReading(it, maps) }
    }
    LaunchedEffect(lifecycle, state.resumeAfterPan, state.panCount) {
        if (!state.resumeAfterPan) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(DRIVING_BROWSE_TIMEOUT_MS)
            state.resumeFollowing(maps)
        }
    }
    LaunchedEffect(state.recenterRequest, state.message, state.recentered) {
        when {
            state.message == R.string.gps_wait -> {
                delay(GPS_PATIENCE_MS)
                state.message = R.string.osm_location_still_waiting
            }

            state.message == 0 || state.message == R.string.osm_location_still_waiting || state.message == R.string.osm_location_camera_unavailable -> Unit

            state.recentered == state.recenterRequest -> {
                delay(CENTERED_MESSAGE_MS)
                state.message = 0
            }

            else -> {
                delay(CENTERING_PATIENCE_MS)
                state.message = R.string.osm_location_camera_unavailable
            }
        }
    }
}
