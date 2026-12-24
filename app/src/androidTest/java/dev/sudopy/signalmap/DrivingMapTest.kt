package dev.sudopy.signalmap

import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.check.CheckDetailsSheet
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.home.RecenterMapButton
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.OfflineFieldMap
import dev.sudopy.signalmap.map.nearbyRoads
import dev.sudopy.signalmap.map.uniqueRoadProjection
import dev.sudopy.signalmap.offline.PublishedMapRegions
import dev.sudopy.signalmap.ui.LocalMapGlass
import dev.sudopy.signalmap.ui.MapGlass
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

class DrivingMapTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun roadMatchingReadsRenderedGeometryFromTheLocalMap() {
        val fix = GpsFix(32.0, 34.0, 6f, SystemClock.elapsedRealtime(), speedMps = 10f, course = 0f)
        lateinit var root: ViewGroup
        val map = AtomicReference<MapLibreMap>()
        rule.setContent {
            root = LocalView.current.rootView as ViewGroup
            OfflineFieldMap(
                null, MapLayer.STREET, emptyList(), null, null, null, false, 0,
                onPan = {}, onPick = { _, _ -> }, onLoaded = {}, onSavedPoint = {}, onClearPick = {},
            )
        }
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty() }
        val view = rule.runOnIdle { root.descendants.filterIsInstance<MapView>().first() }
        val fixture = """
            {"version":8,"sources":{"fixture":{"type":"geojson","data":{"type":"Feature","properties":{},
            "geometry":{"type":"LineString","coordinates":[[34.00004,31.999],[34.00004,32.001]]}}}},
            "layers":[{"id":"road-fill","type":"line","source":"fixture","paint":{"line-width":5}}]}
        """.trimIndent()
        rule.runOnIdle {
            view.getMapAsync { instance ->
                instance.setStyle(Style.Builder().fromJson(fixture)) {
                    instance.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fix.latitude, fix.longitude), 16.0))
                    map.set(instance)
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.runOnUiThread { map.get()?.nearbyRoads(fix, view.width, view.height)?.any() == true }
        }
        val match = rule.runOnIdle { uniqueRoadProjection(fix, 0.0, map.get().nearbyRoads(fix, view.width, view.height)) }
        assertNotNull(match)
        assertEquals(34.00004, requireNotNull(match).point.longitude(), 0.000004)
    }

    @Test
    fun northResetKeepsFollowingWhenGpsReturns() {
        val start = GpsFix(32.79, 35.47, 5f, SystemClock.elapsedRealtime() - 1_000L, speedMps = 12f, course = 90f)
        val location = mutableStateOf<GpsFix?>(start)
        val reset = mutableStateOf(0)
        val map = AtomicReference<MapLibreMap>()
        lateinit var root: ViewGroup
        rule.setContent {
            root = LocalView.current.rootView as ViewGroup
            OfflineFieldMap(
                null, MapLayer.STREET, emptyList(), null, location.value, location.value, true, 0,
                onPan = {}, onPick = { _, _ -> }, onLoaded = {}, onSavedPoint = {}, onClearPick = {},
                drivingView = true, northUp = reset.value > 0, northResetRequest = reset.value,
            )
        }
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty() }
        rule.runOnIdle { root.descendants.filterIsInstance<MapView>().first().getMapAsync { map.set(it) } }
        rule.waitUntil(5_000) { rule.runOnUiThread { map.get()?.cameraPosition?.bearing == 90.0 } }
        rule.runOnIdle {
            reset.value++
            location.value = null
        }
        rule.waitUntil(5_000) { rule.runOnUiThread { map.get()?.cameraPosition?.bearing == 0.0 } }
        val recovered = start.copy(longitude = 35.472, elapsedMs = SystemClock.elapsedRealtime())
        rule.runOnIdle { location.value = recovered }
        rule.waitUntil(5_000) {
            rule.runOnUiThread {
                val position = map.get().cameraPosition
                position.bearing == 0.0 && abs(requireNotNull(position.target).longitude - recovered.longitude) < 0.00001
            }
        }
    }

    @Test
    fun drivingViewTurnsAndKeepsHeadingAtAStop() {
        val start = GpsFix(32.79396, 35.53152, 40f, SystemClock.elapsedRealtime() - 10_000L, speedMps = 12f)
        val location = mutableStateOf(start)
        val map = AtomicReference<MapLibreMap>()
        lateinit var root: ViewGroup
        rule.setContent {
            root = LocalView.current.rootView as ViewGroup
            SignalMapTheme(false) {
                OfflineFieldMap(
                    null, MapLayer.STREET, emptyList(), null, location.value, location.value, true, 0,
                    onPan = {}, onPick = { _, _ -> }, onLoaded = {}, onSavedPoint = {}, onClearPick = {},
                    drivingView = true,
                )
            }
        }
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty() }
        rule.runOnIdle {
            root.descendants.filterIsInstance<MapView>().first().getMapAsync { map.set(it) }
        }
        rule.waitUntil(5_000) { map.get() != null }
        rule.runOnIdle { location.value = start.copy(longitude = 35.53252, elapsedMs = start.elapsedMs + 8_000L) }
        rule.waitUntil(5_000) { rule.runOnUiThread { abs(map.get().cameraPosition.bearing - 90.0) < 0.1 } }
        val parked = start.copy(longitude = 35.5329, elapsedMs = SystemClock.elapsedRealtime(), speedMps = 0f, course = 180f)
        rule.runOnIdle { location.value = parked }
        rule.waitUntil(5_000) {
            rule.runOnUiThread {
                val position = map.get().cameraPosition
                abs(requireNotNull(position.target).longitude - parked.longitude) < 0.00001 && abs(position.bearing - 90.0) < 0.1
            }
        }
    }

    @Test
    fun ordinaryRecenterTapMovesRealCameraBackToVisibleFix() {
        val fix = GpsFix(32.79396, 35.53152, 8f, SystemClock.elapsedRealtime())
        val following = mutableStateOf(false)
        val request = mutableStateOf(0)
        val map = AtomicReference<MapLibreMap>()
        val confirmed = AtomicReference<Int>()
        lateinit var root: ViewGroup
        rule.setContent {
            root = LocalView.current.rootView as ViewGroup
            SignalMapTheme(false) {
                Box(Modifier.fillMaxSize()) {
                    OfflineFieldMap(
                        null, MapLayer.STREET, emptyList(), null, fix, fix, following.value, request.value,
                        onPan = { following.value = false }, onPick = { _, _ -> error("Recenter tapped the map") }, onLoaded = {},
                        modifier = Modifier.fillMaxSize(), onSavedPoint = {}, onClearPick = {},
                        onRecentered = { confirmed.set(it) },
                    )
                    Box(Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
                        RecenterMapButton(
                            following = following.value,
                            onFollow = {
                                following.value = true
                                request.value++
                            },
                            onUnfollow = { following.value = false },
                        )
                    }
                }
            }
        }
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty() }
        rule.runOnIdle { root.descendants.filterIsInstance<MapView>().first().getMapAsync { map.set(it) } }
        rule.waitUntil(5_000) { map.get() != null }
        rule.runOnIdle {
            map.get().moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fix.latitude, fix.longitude), 4.0))
        }
        fun cameraLongitude() = requireNotNull(map.get().cameraPosition.target).longitude
        // The swipe goes through the phone, so on a phone that just started another window can still take it.
        rule.waitUntil("The map is not in front", 15_000) { rule.runOnUiThread { root.hasWindowFocus() } }
        val swipe = rule.runOnUiThread {
            val view = root.descendants.filterIsInstance<MapView>().first()
            val origin = IntArray(2).also(view::getLocationOnScreen)
            val x = origin[0] + view.width / 2
            val y = origin[1] + view.height / 2
            "input swipe $x $y ${x - view.width / 4} $y 550"
        }
        val input = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(swipe)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(input).use { it.readBytes() }
        rule.waitUntil(5_000) { rule.runOnUiThread { abs(cameraLongitude() - fix.longitude) > 0.01 } }
        rule.onNodeWithTag("follow-me").performTouchInput { click(center) }
        rule.waitUntil(5_000) {
            rule.runOnUiThread {
                val actual = requireNotNull(map.get().cameraPosition.target)
                abs(actual.latitude - fix.latitude) < 0.00001 && abs(actual.longitude - fix.longitude) < 0.00001 && confirmed.get() == 1
            }
        }
    }

    @Test
    fun followsSyntheticTurnAndConfirmsOnlyTheTappedFixture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val archive = PublishedMapRegions.first().installedFile(context.filesDir.resolve("offline-maps"))
        val dbName = "follow-${UUID.randomUUID()}.db"
        val start = GpsFix(32.79, 35.47, 4f, SystemClock.elapsedRealtime() - 3000, speedMps = 14f, course = 0f)
        val east = start.copy(longitude = 35.47015, elapsedMs = start.elapsedMs + 1000, course = 90f)
        val location = mutableStateOf(start)
        val picked = mutableStateOf<GpsFix?>(null)
        val turns = mutableListOf<Double>()
        lateinit var glass: MapGlass
        val candidate = mutableStateOf<Check?>(null)
        val map = AtomicReference<MapLibreMap>()
        lateinit var root: ViewGroup
        try {
            CheckStore(context, dbName).use { store ->
                val saved = store.save(Check(0, 1, Result.GOOD, 100, mapPoint(east.latitude, east.longitude)))
                val pins = mutableStateOf(listOf(saved))
                rule.setContent {
                    root = LocalView.current.rootView as ViewGroup
                    SignalMapTheme(false) {
                        glass = requireNotNull(LocalMapGlass.current)
                        OfflineFieldMap(
                            archive, MapLayer.STREET, pins.value, picked.value, location.value, location.value, true, 0,
                            onPan = {}, onPick = { lat, lon -> picked.value = mapPoint(lat, lon) }, onLoaded = {},
                            onSavedPoint = { candidate.value = it }, onClearPick = { picked.value = null },
                        )
                        candidate.value?.let { point ->
                            CheckDetailsSheet(point, canDelete = true, onDismiss = { candidate.value = null }, onDelete = {
                                assertTrue(store.deleteCheck(point, DEFAULT_PROJECT_ID))
                                pins.value = store.latestPins(10)
                                candidate.value = null
                            })
                        }
                    }
                }
                rule.waitUntil(20000) { rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty() }
                rule.runOnIdle { root.descendants.filterIsInstance<MapView>().first().getMapAsync { map.set(it) } }
                rule.waitUntil(5000) { map.get() != null }
                rule.waitUntil(5000) { glass.frame != null }
                val frame = requireNotNull(glass.frame)
                assertTrue(frame.image.width < frame.size.width)
                rule.runOnIdle {
                    assertEquals(start.longitude, requireNotNull(map.get().cameraPosition.target).longitude, 0.00001)
                    map.get().addOnCameraMoveListener { turns.add(map.get().cameraPosition.bearing) }
                    location.value = east
                }
                rule.waitUntil(5000) {
                    rule.runOnUiThread {
                        val position = map.get().cameraPosition
                        abs(position.bearing - 90) < 0.1 && abs(requireNotNull(position.target).longitude - east.longitude) < 0.00001
                    }
                }
                fun tapPin() {
                    rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center) }
                    rule.waitUntil(5000) { candidate.value != null }
                }
                rule.runOnIdle { assertTrue(turns.count { it in 1.0..89.0 } >= 2) }
                rule.waitUntil(5000) { glass.frame != null && glass.frame !== frame }
                tapPin()
                rule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
                rule.runOnIdle { assertEquals(listOf(saved), store.latestPins(10)) }
                tapPin()
                rule.onNodeWithTag("delete-check").performClick()
                rule.runOnIdle { assertTrue(store.load().isEmpty()) }
                rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center) }
                rule.waitUntil(5000) { picked.value != null }
                rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center) }
                rule.waitUntil(5000) { picked.value == null }
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }
}
