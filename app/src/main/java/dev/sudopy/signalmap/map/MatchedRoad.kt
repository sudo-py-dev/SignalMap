package dev.sudopy.signalmap.map

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import dev.sudopy.signalmap.data.GpsFix
import kotlinx.coroutines.delay
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.io.File

/** The road under a driving phone, once two readings agree on it. */
@Composable
internal fun rememberMatchedRoad(view: MapView, map: MapLibreMap?, tilesReady: Boolean, archive: File?, layer: MapLayer, live: GpsFix?): RoadProjection? {
    var roadMatch by remember(view, archive, layer) { mutableStateOf(RoadMatch()) }
    var evaluatedFix by remember(view, archive, layer) { mutableStateOf<GpsFix?>(null) }
    LaunchedEffect(map, tilesReady, archive, live) {
        if (live == null) {
            roadMatch = RoadMatch()
            evaluatedFix = null
            return@LaunchedEffect
        }
        val fix = live
        val instance = map
        val confirmedRoad = roadMatch.candidate?.takeIf { roadMatch.confirmed && fix.elapsedMs - roadMatch.timestamp in 1..ROAD_MATCH_MAX_AGE_MS }
        val course = fix.roadMatchCourse(SystemClock.elapsedRealtime(), evaluatedFix, confirmedRoad)
        val candidate = if (tilesReady && archive != null && instance != null && course != null) {
            uniqueRoadProjection(fix, course, instance.nearbyRoads(fix, view.width, view.height), confirmedRoad)
        } else {
            null
        }
        roadMatch = roadMatch.advance(fix, candidate)
        evaluatedFix = fix
        if (candidate != null) {
            delay((fix.elapsedMs + ROAD_MATCH_MAX_AGE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            roadMatch = RoadMatch(fix.elapsedMs)
        }
    }
    return roadMatch.candidate?.takeIf { roadMatch.confirmed && roadMatch.timestamp == live?.elapsedMs }
}
