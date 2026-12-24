package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.descendants
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.map.MapLabelStyle
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.MapNames
import dev.sudopy.signalmap.offline.PublishedMapRegions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.log2

class LiveMapLabelScreenshotTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun northernOfflinePackAtMatchingViewports() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val feature = InstrumentationRegistry.getArguments().getString("liveMapLabelsQa") == "after"
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMapLabelsQa") in setOf("before", "after"))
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
        check(runBlocking { MapNames.load(context) }.isNotEmpty())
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
            val inkByView = mutableMapOf<String, Int>()
            for ((name, target, span) in views) {
                var zoom = 13.0
                scenario.onActivity {
                    val instance = map.get()
                    instance.moveCamera(CameraUpdateFactory.newLatLngZoom(target, 13.0))
                    val bounds = instance.projection.visibleRegion.latLngBounds
                    zoom += log2((bounds.longitudeEast - bounds.longitudeWest) / span)
                }
                val settled = AtomicBoolean(false)
                scenario.onActivity {
                    map.get().animateCamera(
                        CameraUpdateFactory.newLatLngZoom(target, zoom),
                        350,
                        object : MapLibreMap.CancelableCallback {
                            override fun onFinish() {
                                settled.set(true)
                            }

                            override fun onCancel() = Unit
                        },
                    )
                }
                rule.waitUntil(8_000) { settled.get() }
                scenario.onActivity {
                    val actual = map.get().projection.visibleRegion.latLngBounds
                    assertEquals("Viewport $name", span, actual.longitudeEast - actual.longitudeWest, 0.001)
                }
                if (feature) {
                    rule.waitUntil(10_000) {
                        rule.onAllNodes(hasTestTag("live-map-labels")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                    }
                }
                rule.waitForIdle()
                instrumentation.waitForIdleSync()
                // Wait for the GPU compositor and local PMTiles reads, not just Compose idleness.
                SystemClock.sleep(1_300)
                val image = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    val ink = MapLabelStyle.inkLight.toArgb()
                    var count = 0
                    for (y in image.height / 6 until image.height * 3 / 4) {
                        for (x in 0 until image.width * 3 / 4) {
                            if (image.getPixel(x, y) == ink) count++
                        }
                    }
                    Log.i("LiveLabelScreenshot", "$name ink pixels: $count")
                    inkByView[name] = count
                    context.cacheDir.resolve("live-labels-$name.png").outputStream().use {
                        check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally {
                    image.recycle()
                }
            }
            if (feature) assertTrue("Expected readable label ink in all views: $inkByView", inkByView.values.all { it >= 20 })
        }
    }
}
