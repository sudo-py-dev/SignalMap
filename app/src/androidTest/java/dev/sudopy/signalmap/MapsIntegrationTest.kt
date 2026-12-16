package dev.sudopy.signalmap

import android.app.LocaleManager
import android.graphics.Bitmap
import android.os.LocaleList
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.view.descendants
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

class MapsIntegrationTest {
    @Test
    fun mapSearchCentersOnBundledPlace() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val later = context.getString(R.string.location_later)
            rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("log-check"), useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithText(later).performClick()
            }
            val search = context.getString(R.string.search_map)
            val place = runBlocking { MapNames.load(context) }.first { it.rank == 0 && it.aliases.contains("Eilat") }
            captureSearchScreen("home")
            rule.onNodeWithContentDescription(search).performClick()
            val input = rule.onNodeWithTag("map-search-input").assertIsFocused()
            // Search-only bottom while searching: the Log check pill is hidden until search closes.
            rule.onNodeWithTag("log-check").assertDoesNotExist()
            val fieldHeight = input.fetchSemanticsNode().boundsInRoot.height
            input.performTextReplacement("A long place name ".repeat(5))
            assertEquals(fieldHeight, input.fetchSemanticsNode().boundsInRoot.height, 0.5f)
            input.performTextReplacement("Eila")
            val result = hasTestTag("map-search-result") and hasText(place.text)
            rule.waitUntil(10_000) { rule.onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
            val firstMatch = rule.onAllNodes(result)[0]
            assertTrue(firstMatch.fetchSemanticsNode().boundsInRoot.bottom <= input.fetchSemanticsNode().boundsInRoot.top)
            captureSearchScreen("results")
            firstMatch.performClick()
            input.assertDoesNotExist()
            rule.waitUntil(20_000) {
                rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            val map = AtomicReference<MapLibreMap>()
            scenario.onActivity { activity ->
                (activity.window.decorView as ViewGroup).descendants.filterIsInstance<MapView>().first()
                    .getMapAsync { map.set(it) }
            }
            rule.waitUntil(5_000) { map.get() != null }
            rule.waitUntil(5_000) {
                rule.runOnIdle {
                    val latitude = map.get().cameraPosition.target?.latitude
                    latitude != null && kotlin.math.abs(latitude - place.latitude) < 0.00001
                }
            }
            rule.runOnIdle {
                val target = requireNotNull(map.get().cameraPosition.target)
                assertEquals(place.latitude, target.latitude, 0.00001)
                assertEquals(place.longitude, target.longitude, 0.00001)
            }
            rule.onNodeWithTag("log-check").performClick()
            rule.onNodeWithTag("home-log-check-dialog").assertIsDisplayed()
            captureSearchScreen("log-check")
            rule.onNodeWithTag("radio-extra-details").performClick()
            rule.onNodeWithTag("radio-station").performScrollTo().performTextReplacement("Test, Station")
            rule.onNodeWithTag("optional-rssi").performScrollTo().performTextReplacement("-108")
            rule.onNodeWithTag("radio-snr").performScrollTo().performTextReplacement("-3.25")
            rule.onNodeWithTag("radio-frequency").performScrollTo().performTextReplacement("433.92")
            captureSearchScreen("radio-details")
            rule.onNodeWithTag("radio-details-done").performClick()
            rule.onNodeWithTag("NO_CONTACT").performScrollTo().performClick()
            rule.onNodeWithTag("home-log-check-dialog").assertDoesNotExist()
            val store = CheckStore.shared(context)
            rule.waitUntil(20_000) { store.load().any { it.station == "Test, Station" } }
            val saved = store.load().single { it.station == "Test, Station" }
            assertEquals(-108, saved.rawRssi)
            assertEquals(-3.25, saved.snrDb)
            assertEquals(433.92, saved.frequencyMhz)
            scenario.recreate()
            val csv = StringBuilder().also { store.writeCsv(it) }
            val imported = readCheckCsv(csv.toString().reader())
            assertTrue(imported.any { it.copy(id = saved.id) == saved })
        }
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion = 33)
    @Test
    fun homeDockStaysPutAcrossSearchAndPickedSpot() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val locales = context.getSystemService(LocaleManager::class.java)
        val prior = locales.applicationLocales
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                rule.waitUntil(15_000) {
                    rule.onAllNodes(hasTestTag("log-check"), useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                val later = context.getString(R.string.location_later)
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onNodeWithText(later).performClick()
                }
                // Log one check so the status chip appears next to the map credit for the alignment capture.
                rule.onNodeWithTag("log-check").performClick()
                rule.onNodeWithTag("home-log-check-dialog").assertIsDisplayed()
                rule.onNodeWithTag("NO_CONTACT").performScrollTo().performClick()
                rule.onNodeWithTag("home-log-check-dialog").assertDoesNotExist()
                rule.onNodeWithTag("live-map-attribution").assertIsDisplayed()
                captureSearchScreen("credit-notice")
                // Search opens with a visible close; closing it leaves every other control in place.
                rule.onNodeWithContentDescription(context.getString(R.string.search_map)).performClick()
                rule.onNodeWithTag("map-search-input").assertIsDisplayed()
                captureSearchScreen("open")
                rule.onNodeWithContentDescription(context.getString(R.string.close_search)).performClick()
                rule.onNodeWithTag("map-search-input").assertDoesNotExist()
                captureSearchScreen("closed")
                rule.waitUntil(20_000) {
                    rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                // Picking a spot swaps only the dock's state line; the action below it stays put.
                rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center) }
                rule.waitUntil(10_000) {
                    rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                rule.onNodeWithTag("log-check").assertIsDisplayed()
                captureSearchScreen("picked")
                rule.onNodeWithText(context.getString(R.string.map_use_my_location)).performClick()
                rule.waitUntil(10_000) {
                    rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
                }
                captureSearchScreen("cleared")
                locales.applicationLocales = LocaleList(Locale.forLanguageTag("iw"))
                rule.waitUntil(15_000) {
                    rule.onAllNodes(hasText("רישום בדיקה")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                captureSearchScreen("home-he")
            }
        } finally {
            locales.applicationLocales = prior
        }
    }

    private fun captureSearchScreen(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        rule.waitForIdle()
        instrumentation.waitForIdleSync()
        // Window and IME compositor animations outlive Compose idleness.
        SystemClock.sleep(550)
        val image = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(instrumentation.targetContext.cacheDir, "search-$name.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            image.recycle()
        }
    }

    @Test
    fun liveMapRemainsReadyAfterChangingLayers() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("appearance", 0)
        val priorLayer = preferences.getString("map-layer", null)
        assertTrue(preferences.edit().putString("map-layer", MapLayer.STREET.id).commit())
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                fun waitForRenderedMap() {
                    rule.waitUntil(12_000L) {
                        rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                    }
                    rule.onNodeWithText(context.getString(R.string.map_unavailable)).assertDoesNotExist()
                }
                waitForRenderedMap()
                val later = context.getString(R.string.location_later)
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
                var current = MapLayer.STREET
                for (next in listOf(MapLayer.DARK, MapLayer.SURVEY, MapLayer.STREET)) {
                    rule.onNodeWithContentDescription(context.getString(current.label)).performClick()
                    rule.onNodeWithText(context.getString(next.label)).performClick()
                    rule.onNodeWithContentDescription(context.getString(next.label)).assertIsDisplayed()
                    // The view stays mounted. Each new style must independently reach ready.
                    waitForRenderedMap()
                    current = next
                }
                captureSearchScreen("map-layer-reload")
            }
        } finally {
            assertTrue(preferences.edit().putString("map-layer", priorLayer).commit())
        }
    }

    @Test
    fun liveLayerAndDrivingViewPersistAfterClosingAndLaunchingAgain() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("appearance", 0)
        val priorLayer = preferences.getString("map-layer", null)
        val hadDriving = preferences.contains("driving-view")
        val priorDriving = preferences.getBoolean("driving-view", false)
        preferences.edit().putString("map-layer", MapLayer.STREET.id).putBoolean("driving-view", false).commit()
        fun label(scenario: ActivityScenario<MainActivity>, id: Int): String {
            var label = ""
            scenario.onActivity { label = it.getString(id) }
            return label
        }
        fun dismissLocationIntro(scenario: ActivityScenario<MainActivity>) {
            val later = label(scenario, R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                dismissLocationIntro(scenario)
                rule.onNodeWithContentDescription(label(scenario, MapLayer.STREET.label)).performClick()
                rule.onNodeWithText(label(scenario, MapLayer.SURVEY.label)).performClick()
                rule.onNodeWithContentDescription(label(scenario, MapLayer.SURVEY.label)).performClick()
                rule.onNodeWithText(label(scenario, R.string.map_driving_view)).performClick()
            }
            assertEquals(MapLayer.SURVEY.id, preferences.getString("map-layer", null))
            assertTrue(preferences.getBoolean("driving-view", false))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                dismissLocationIntro(scenario)
                rule.onNodeWithContentDescription(label(scenario, MapLayer.SURVEY.label)).performClick()
                rule.onNodeWithText(label(scenario, MapLayer.SURVEY.label)).assert(isSelected())
                rule.onNodeWithText(label(scenario, R.string.map_driving_view)).assert(isSelected())
            }
        } finally {
            preferences.edit().putString("map-layer", priorLayer).apply {
                if (hadDriving) putBoolean("driving-view", priorDriving) else remove("driving-view")
            }.commit()
        }
    }

    @Test
    fun historyReturnsToSameCameraWithBackAndToolbar() = verifyMapReturn(pickPoint = true)

    @Test
    fun historyKeepsManuallyPannedCamera() = verifyMapReturn(pickPoint = false)

    private fun verifyMapReturn(pickPoint: Boolean) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            fun label(id: Int): String {
                var text = ""
                scenario.onActivity { text = it.getString(id) }
                return text
            }
            fun currentMap(): MapLibreMap {
                rule.waitUntil(20000) {
                    rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                val ref = AtomicReference<MapLibreMap>()
                scenario.onActivity {
                    (it.window.decorView as ViewGroup).descendants.filterIsInstance<MapView>().first().getMapAsync { map -> ref.set(map) }
                }
                rule.waitUntil(5000) { ref.get() != null }
                return ref.get()
            }
            val initial = currentMap()
            val later = label(R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
            if (!pickPoint) {
                rule.onNodeWithTag("map-tiles-ready").performTouchInput {
                    swipeLeft(startX = width * 0.7f, endX = width * 0.3f, durationMillis = 700)
                }
            }
            val position = CameraPosition.Builder().target(LatLng(32.79, 35.47)).zoom(16.5).bearing(73.0).tilt(20.0).build()
            rule.runOnIdle {
                initial.cancelTransitions()
                initial.moveCamera(CameraUpdateFactory.newCameraPosition(position))
            }
            if (pickPoint) {
                rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center) }
                rule.waitUntil(5000) { rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes().isNotEmpty() }
            }
            rule.runOnIdle { assertEquals(32.79, requireNotNull(initial.cameraPosition.target).latitude, 0.00001) }
            for (toolbar in listOf(true, false)) {
                rule.onNodeWithContentDescription(label(R.string.saved_checks)).performClick()
                val back = rule.onNodeWithContentDescription(label(R.string.return_to_map)).assertExists()
                if (toolbar) back.performClick() else scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                val restored = currentMap()
                rule.runOnIdle {
                    val actual = restored.cameraPosition
                    assertEquals(position.zoom, actual.zoom, 0.01)
                    assertEquals(position.bearing, actual.bearing, 0.01)
                    assertEquals(position.tilt, actual.tilt, 0.01)
                    assertEquals(32.79, requireNotNull(actual.target).latitude, 0.00001)
                    assertEquals(35.47, requireNotNull(actual.target).longitude, 0.00001)
                }
            }
        }
    }

    @Test
    fun downloadsAndVerifiesCoastPackWhileBackgrounded() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("signalMapDownloadQa") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName.endsWith(".glassqa"))
        val region = PublishedMapRegions.single { it.id == "israel-coast" }
        val directory = context.filesDir.resolve("offline-maps")
        val preferences = context.getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE)
        assumeTrue(region.installedFile(directory) == null)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            rule.waitUntil(10000) {
                rule.onAllNodes(hasTestTag("offline-maps")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            val later = context.getString(R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
            rule.onNodeWithTag("offline-maps").performClick()
            rule.onNodeWithTag("region-action-israel-coast").performScrollTo().performClick()
            scenario.onActivity {
                assertEquals(region.id, MapDownloadService.status.value.downloadingId)
                assertFalse(MapDownloadService.enqueue(it, region))
                assertFalse(MapDownloadService.enqueue(it, PublishedMapRegions.first()))
            }
            rule.onNodeWithTag("region-progress-israel-coast").assertExists()
            scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(region.id, MapDownloadService.status.value.downloadingId)
            val timeout = SystemClock.elapsedRealtime() + 90000
            while (MapDownloadService.status.value.downloadingId != null && SystemClock.elapsedRealtime() < timeout) {
                SystemClock.sleep(100)
            }
            val file = requireNotNull(region.installedFile(directory))
            assertEquals(file, MapDownloadService.status.value.installed)
            assertEquals(region.id, preferences.getString("offline-map-region", null))
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            assertEquals(region.download.pack.sha256, digest.digest().joinToString("") { "%02x".format(it) })
            assertFalse(directory.listFiles().orEmpty().any { it.extension == "partial" })
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10000) {
                rule.onAllNodes(hasTestTag("offline-maps")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            rule.onNodeWithTag("offline-maps").performClick()
            rule.onNodeWithTag("region-action-israel-coast").performScrollTo()
            rule.onNode(hasTestTag("region-action-israel-coast") and hasText(context.getString(R.string.osm_region_active))).assertExists()
        }
    }

    @Test
    fun rendersLabeledSurvey() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("signalMapVerifyOfflineMap") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val archive = requireNotNull(PublishedMapRegions.first().installedFile(context.filesDir.resolve("offline-maps")))
        val checks = Result.entries.mapIndexed { index, result ->
            Check(index.toLong(), 1, result, 0, mapPoint(32.810 + index * 0.0015, 34.993 + index * 0.002))
        }
        val map = runBlocking(Dispatchers.Main) { snapshotSurveyBasemap(context, archive, MapLayer.STREET, checks) }
        requireNotNull(map)
        assertTrue(map.points.size == 3)
        val image = renderSurveyImage(context, checks, ImageLayers(grid = false), map)
        // Map dots carry no glyph, so the center pixel is the status color.
        val frameWidth = SurveyExport.width - 2 * SurveyExport.margin
        checks.forEach { check ->
            val point = map.points.getValue(check.id)
            val x = ((SurveyExport.margin + point.x * frameWidth / map.bitmap.width) * SurveyExport.scale).toInt()
            val y = ((SurveyExport.mapTop + point.y * frameWidth * SurveyExport.mapAspect / map.bitmap.height) * SurveyExport.scale).toInt()
            assertEquals(check.result.style.ink.toArgb(), image.getPixel(x, y))
        }
        context.cacheDir.resolve("qa-survey.png").outputStream().use {
            assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun installedOfflinePackLoadsTiles() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(
            "Offline map rendering QA is opt-in; install the verified pack first",
            InstrumentationRegistry.getArguments().getString("signalMapVerifyOfflineMap") == "true",
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10_000L) {
                rule.onAllNodes(hasTestTag("log-check")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            val later = instrumentation.targetContext.getString(R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithText(later).performClick()
            }
            rule.waitUntil(30_000L) {
                rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun tappingTheMapSavesTheCheckAtThePickedPoint() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(
            "Offline map rendering QA is opt-in; install the verified pack first",
            InstrumentationRegistry.getArguments().getString("signalMapVerifyOfflineMap") == "true",
        )
        val context = instrumentation.targetContext
        val store = CheckStore.shared(context)
        val preferences = context.getSharedPreferences("survey_projects", 0)
        val previousSelection = preferences.getLong("selected", DEFAULT_PROJECT_ID)
        val wasStopped = preferences.getBoolean("stopped_$DEFAULT_PROJECT_ID", false)
        preferences.edit().putLong("selected", DEFAULT_PROJECT_ID).putBoolean("stopped_$DEFAULT_PROJECT_ID", false).commit()
        val before = store.history(null, 1).firstOrNull()?.id ?: 0L
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                rule.waitUntil(10_000L) {
                    rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                val later = context.getString(R.string.location_later)
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onNodeWithText(later).performClick()
                }
                rule.waitUntil(30_000L) {
                    rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty()
                }
                rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center - Offset(width * 0.15f, 0f)) }
                rule.waitUntil(5_000L) { rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithText(context.getString(R.string.map_point_picked)).assertIsDisplayed()
                rule.onNodeWithTag("log-check").performClick()
                rule.onNodeWithTag(Result.GOOD.name).performClick()
                rule.waitUntil(10_000L) { store.history(null, 1).firstOrNull()?.id?.let { it > before } == true }
                val saved = store.history(null, 1).single()
                assertTrue(saved.fix?.pickedOnMap == true)
                rule.waitUntil(5_000L) { rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes().isEmpty() }

                rule.onNodeWithContentDescription(context.getString(R.string.saved_checks)).performClick()
                rule.onNodeWithTag("remove-${saved.id}").performClick()
                rule.onNodeWithTag("confirm-remove").performClick()
                rule.waitUntil(5_000L) { store.history(null, 1).none { it.id == saved.id } }
                rule.onNodeWithContentDescription(context.getString(R.string.return_to_map)).performClick()
                val deletedLabel = context.getString(R.string.removed_check)
                rule.waitUntil(10_000L) {
                    rule.onAllNodes(hasText(deletedLabel)).fetchSemanticsNodes().isNotEmpty() &&
                        rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty()
                }
                rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center + Offset(width * 0.15f, 0f)) }
                rule.waitUntil(5_000L) { rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithText(context.getString(R.string.map_point_picked)).assertIsDisplayed()
                rule.onNodeWithText(deletedLabel).assertDoesNotExist()
            }
        } finally {
            store.writableDatabase.delete("checks", "id > ?", arrayOf(before.toString()))
            preferences.edit().putLong("selected", previousSelection).putBoolean("stopped_$DEFAULT_PROJECT_ID", wasStopped).commit()
        }
    }
}
