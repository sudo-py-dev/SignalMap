package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.descendants
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.log2

class LiveMapLabelScreenshotTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun northernOfflinePackAtMatchingViewports() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMapLabelsQa") == "true")
        assumeTrue(context.packageName.endsWith(".glassqa"))
        val north = PublishedMapRegions.single { it.id == "israel-north" }
        checkNotNull(north.installedFile(context.filesDir.resolve("offline-maps")))
        check(
            context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit()
                .putString("offline-map-region", north.id)
                .putString("map-layer", MapLayer.STREET.id)
                .putBoolean("driving-view", false)
                .commit(),
        )
        val store = CheckStore.shared(context)
        val samples = listOf(
            Triple(Result.WEAK, 32.996, 35.264),
            Triple(Result.MEDIUM, 32.984, 35.248),
            Triple(Result.GOOD, 33.008, 35.235),
        )
        for ((result, lat, lon) in samples) {
            store.save(Check(0, 1, result, 0, mapPoint(lat, lon)))
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            rule.waitUntil(25_000) {
                rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            val later = context.getString(R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
            val map = AtomicReference<MapLibreMap>()
            scenario.onActivity { activity ->
                (activity.window.decorView as ViewGroup).descendants.filterIsInstance<MapView>().first().getMapAsync { map.set(it) }
            }
            rule.waitUntil(5_000) { map.get() != null }
            val views = listOf(
                Triple("wide", LatLng(32.997, 35.249), 0.099),
                Triple("mid", LatLng(32.991, 35.247), 0.048),
                Triple("close", LatLng(32.997, 35.267), 0.021),
            )
            for ((name, target, span) in views) {
                scenario.onActivity {
                    val instance = map.get()
                    instance.moveCamera(CameraUpdateFactory.newLatLngZoom(target, 13.0))
                    val bounds = instance.projection.visibleRegion.latLngBounds
                    val zoom = 13.0 + log2((bounds.longitudeEast - bounds.longitudeWest) / span)
                    instance.moveCamera(CameraUpdateFactory.newLatLngZoom(target, zoom))
                    val actual = instance.projection.visibleRegion.latLngBounds
                    assertEquals("Viewport $name", span, actual.longitudeEast - actual.longitudeWest, 0.001)
                }
                rule.waitForIdle()
                instrumentation.waitForIdleSync()
                // Wait for the GPU compositor and local PMTiles reads, not just Compose idleness.
                SystemClock.sleep(1_300)
                val image = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    context.cacheDir.resolve("live-labels-$name.png").outputStream().use {
                        check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally {
                    image.recycle()
                }
            }
        }
    }
}
