package dev.sudopy.signalmap.home

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.location.RecenterState
import dev.sudopy.signalmap.location.recenterState
import dev.sudopy.signalmap.location.usableCameraFix
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.map.MapSearchResult
import dev.sudopy.signalmap.map.follow
import dev.sudopy.signalmap.offline.OfflineMaps
import dev.sudopy.signalmap.offline.mapRegionFor

/** Where the map looks: following the phone, paused by a drag, or at a spot chosen by hand. */
internal class MapState(private val now: () -> Long = SystemClock::elapsedRealtime) {
    var liveFix by mutableStateOf<GpsFix?>(null)
    var cameraFix by mutableStateOf<GpsFix?>(null)
    var picked by mutableStateOf<GpsFix?>(null)
    var searchTarget by mutableStateOf<MapName?>(null)
    var following by mutableStateOf(true)
        private set
    var resumeAfterPan by mutableStateOf(false)
        private set
    var panCount by mutableIntStateOf(0)
        private set
    var northUp by mutableStateOf(false)
        private set
    var northRequest by mutableIntStateOf(0)
        private set
    var recenterRequest by mutableIntStateOf(0)
        private set
    var recentered by mutableIntStateOf(0)
    var waitingForFix by mutableStateOf(false)
        private set
    var locationRetry by mutableIntStateOf(0)
        private set

    /** A message about finding the phone, or 0. */
    var message by mutableIntStateOf(0)

    fun follow(maps: OfflineMaps) {
        northUp = false
        resumeFollowing(maps)
    }

    fun resumeFollowing(maps: OfflineMaps) {
        picked = null
        following = true
        resumeAfterPan = false
        recenterRequest++
        val fix = cameraFix?.takeIf { usableCameraFix(it, now()) }
        waitingForFix = fix == null
        if (fix == null) locationRetry++
        finishRecenter(fix, maps)
    }

    fun stopFollowing() {
        following = false
        resumeAfterPan = false
        waitingForFix = false
        message = 0
    }

    /** In driving view the map goes back to the car by itself after a look around. */
    fun pauseForPan(drivingView: Boolean) {
        val resume = drivingView && picked == null && (following || resumeAfterPan)
        stopFollowing()
        if (resume) {
            resumeAfterPan = true
            panCount++
        }
    }

    fun pick(point: GpsFix) {
        picked = point
        stopFollowing()
    }

    /** Moves to a found place, on its own map area when that one is installed. */
    fun show(result: MapSearchResult, maps: OfflineMaps) {
        val file = result.region?.let(maps::fileOf)
        if (result.region != null && file == null) return
        stopFollowing()
        if (file != null && file != maps.archive) maps.use(file) else maps.overview = file == null
        searchTarget = result.name
    }

    fun clearPick() {
        picked = null
        following = true
        recenterRequest++
    }

    fun resetNorth() {
        northUp = true
        northRequest++
    }

    /** A new reading can finish a recenter that was waiting, or move the map in or out of the installed area. */
    fun onReading(fix: GpsFix, maps: OfflineMaps) {
        val outside = recenterState(fix, mapRegionFor(maps.archive)?.bounds) == RecenterState.OutsideRegion
        if (!waitingForFix && outside == maps.overview) return
        waitingForFix = false
        recenterRequest++
        finishRecenter(fix, maps)
    }

    fun onSignalLost() {
        if (following && liveFix != null) {
            waitingForFix = true
            message = R.string.gps_wait
        }
        clearFixes()
    }

    fun clearFixes() {
        liveFix = null
        cameraFix = null
    }

    private fun finishRecenter(fix: GpsFix?, maps: OfflineMaps) {
        val state = recenterState(fix, mapRegionFor(maps.archive)?.bounds)
        if (state != RecenterState.Waiting) maps.overview = state == RecenterState.OutsideRegion
        message = when (state) {
            RecenterState.Waiting -> R.string.gps_wait
            RecenterState.OutsideRegion -> R.string.osm_location_outside_region
            RecenterState.Ready -> R.string.osm_location_centering
        }
    }

    companion object {
        /** Survives turning the phone. Readings do not: they would be old. */
        val Saver: Saver<MapState, Any> = Saver(
            save = { state -> arrayListOf<Any?>(state.following, state.resumeAfterPan, state.northUp, state.picked?.latitude, state.picked?.longitude) },
            restore = { saved ->
                val values = saved as List<*>
                MapState().apply {
                    following = values[0] == true
                    resumeAfterPan = values[1] == true
                    northUp = values[2] == true
                    val latitude = values[3] as? Double
                    val longitude = values[4] as? Double
                    if (latitude != null && longitude != null) picked = mapPoint(latitude, longitude)
                }
            },
        )
    }
}

@Composable
internal fun rememberMapState(): MapState = rememberSaveable(saver = MapState.Saver) { MapState() }
