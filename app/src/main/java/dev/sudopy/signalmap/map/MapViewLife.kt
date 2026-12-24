package dev.sudopy.signalmap.map

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.offline.mapRegionFor
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import java.io.File

/** The map view needs to hear about every start, pause and stop of the screen it is on. */
internal fun MapView.follow(lifecycle: Lifecycle): LifecycleEventObserver {
    val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> onStart()
            Lifecycle.Event.ON_RESUME -> onResume()
            Lifecycle.Event.ON_PAUSE -> onPause()
            Lifecycle.Event.ON_STOP -> onStop()
            else -> Unit
        }
    }
    lifecycle.addObserver(observer)
    return observer
}

/** Closes the map from whatever state its screen is in. */
internal fun MapView.close(lifecycle: Lifecycle) {
    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) onPause()
    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onStop()
    onDestroy()
}

/** Where the map opens: the last view, else the newest check in the area, else the middle of the area. */
internal fun startCamera(archive: File?, pinned: List<Check>, last: CameraPosition?): CameraUpdate {
    if (last != null) return CameraUpdateFactory.newCameraPosition(last)
    if (archive == null) return CameraUpdateFactory.newLatLngZoom(LatLng(14.0, 20.0), 1.5)
    val region = mapRegionFor(archive)
    val check = pinned.firstNotNullOfOrNull { check -> check.fix?.takeIf { region?.bounds?.includes(it.latitude, it.longitude) == true } }
    val center = check?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(region?.centerLatitude ?: 31.4, region?.centerLongitude ?: 35.0)
    return CameraUpdateFactory.newLatLngZoom(center, 9.0)
}
