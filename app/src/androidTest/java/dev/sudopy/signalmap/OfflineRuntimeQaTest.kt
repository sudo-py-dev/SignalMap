package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.MapDownloadService
import dev.sudopy.signalmap.offline.PublishedMapRegions
import dev.sudopy.signalmap.offline.hasValidOfflineMapBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class OfflineRuntimeQaTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val coast get() = PublishedMapRegions.single { it.id == "israel-coast" }
    private val pack get() = coast.download.pack

    private fun isolatedContext(): Context {
        val context = instrumentation.targetContext
        assumeTrue(InstrumentationRegistry.getArguments().getString("offlineRuntimeQa") == "true")
        assumeTrue(context.packageName.endsWith(".glassqa"))
        return context
    }

    @Test
    fun chooseLayerAndView() {
        val context = isolatedContext()
        val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().putString("map-layer", MapLayer.STREET.id).putBoolean("driving-view", false).commit())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForMap(context)
            rule.onNodeWithContentDescription(context.getString(MapLayer.STREET.label)).performClick()
            rule.onNodeWithText(context.getString(MapLayer.SURVEY.label)).performClick()
            rule.onNodeWithContentDescription(context.getString(MapLayer.SURVEY.label)).performClick()
            rule.onNodeWithText(context.getString(R.string.map_driving_view)).performClick()
        }
        assertEquals(MapLayer.SURVEY.id, prefs.getString("map-layer", null))
        assertTrue(prefs.getBoolean("driving-view", false))
        Log.i(TAG, "LAYER_SET_PID=${android.os.Process.myPid()}")
    }

    @Test
    fun checkRestoredLayerAndView() {
        val context = isolatedContext()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForMap(context)
            rule.onNodeWithContentDescription(context.getString(MapLayer.SURVEY.label)).performClick()
            rule.onNodeWithText(context.getString(MapLayer.SURVEY.label)).assert(isSelected())
            rule.onNodeWithText(context.getString(R.string.map_driving_view)).assert(isSelected())
            Log.i(TAG, "LAYER_RESTORED_PID=${android.os.Process.myPid()}")
        }
    }

    @Test
    fun coastAdvancesWhileBackgroundedAndShowsRing() {
        val context = isolatedContext()
        val directory = context.filesDir.resolve("offline-maps")
        assertNull(coast.installedFile(directory))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openPacks(context)
            coastAction().performClick()
            rule.waitUntil(45_000L) { coastProgress() in 5..80 }
            rule.onNodeWithTag("region-progress-israel-coast").assertIsDisplayed()
            val beforeScreenshot = coastProgress()
            assertTrue("Expected active transfer before capture: $beforeScreenshot", beforeScreenshot in 1..99)
            val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            context.cacheDir.resolve("coast-progress.png").outputStream().use {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            scenario.onActivity { assertTrue(it.moveTaskToBack(true)) }
            rule.waitUntil(10_000L) { !scenario.state.isAtLeast(Lifecycle.State.STARTED) }
            val atBackground = coastProgress()
            assertTrue("Transfer must still be active in background: $atBackground", atBackground in 1..98)
            waitForService(90_000L) { coastProgress() > atBackground }
            Log.i(TAG, "COAST_BACKGROUND_PROGRESS=$atBackground->${coastProgress()}")
            waitForInstall(context, directory)
            assertFalse(scenario.state.isAtLeast(Lifecycle.State.STARTED))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            val more = context.getString(R.string.more)
            rule.waitUntil(20_000L) {
                rule.onAllNodes(hasContentDescription(more)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            val later = context.getString(R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
            // Once a region is active, the home download shortcut is normally hidden.
            rule.onNodeWithContentDescription(more).performClick()
            rule.onNodeWithText(context.getString(R.string.settings)).performClick()
            rule.onNodeWithText(context.getString(R.string.osm_offline_maps)).performScrollTo().performClick()
            coastAction().assert(hasText(context.getString(R.string.osm_region_active)))
        }
    }

    @Test
    fun beginCoastAndHoldForProcessStop() {
        val context = isolatedContext()
        val directory = context.filesDir.resolve("offline-maps")
        assertNull(coast.installedFile(directory))
        ActivityScenario.launch(MainActivity::class.java).use {
            openPacks(context)
            coastAction().performClick()
            rule.waitUntil(45_000L) { coastProgress() in 8..55 }
            assertTrue(checkpoint(directory).length() in (pack.sizeBytes / 20) until (pack.sizeBytes * 3 / 4))
            assertTrue(validator(directory).isFile)
            Log.i(TAG, "COAST_READY_TO_STOP_PID=${android.os.Process.myPid()}")
            context.cacheDir.resolve("coast-ready-to-stop").writeText("ready")
            // The runner force-stops the entire package here. Reaching this failure means it did not.
            SystemClock.sleep(25_000L)
            error("Runner did not stop the active download process")
        }
    }

    @Test
    fun retryCoastUsesCheckpointFromDeadProcess() {
        val context = isolatedContext()
        val directory = context.filesDir.resolve("offline-maps")
        val bytes = checkpoint(directory).length()
        val expected = (bytes * 100 / pack.sizeBytes).toInt()
        assertTrue("Expected a useful partial checkpoint: $bytes", expected in 5..90)
        assertNull(coast.installedFile(directory))
        assertNull(MapDownloadService.status.value.downloadingId)
        val firstPositive = AtomicInteger(0)
        val watch = CoroutineScope(Dispatchers.Unconfined).launch {
            MapDownloadService.status.collect { status ->
                if (status.downloadingId == coast.id && status.progress > 0) firstPositive.compareAndSet(0, status.progress)
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                openPacks(context)
                coastAction().performClick()
                waitForInstall(context, directory)
                // A complete restart emits 1% first. A resumed response starts at the saved percentage.
                assertEquals("First reported progress on retry", expected, firstPositive.get())
                Log.i(TAG, "COAST_RESUMED_PID=${android.os.Process.myPid()} BYTES=$bytes FIRST_PERCENT=${firstPositive.get()}")
                assertFalse(checkpoint(directory).exists())
                assertFalse(validator(directory).exists())
                coastAction().assert(hasText(context.getString(R.string.osm_region_active)))
            }
        } finally {
            watch.cancel()
        }
    }

    private fun waitForMap(context: Context) {
        rule.waitUntil(20_000L) {
            rule.onAllNodes(hasTestTag("offline-maps")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        val later = context.getString(R.string.location_later)
        if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
    }

    private fun openPacks(context: Context) {
        waitForMap(context)
        rule.onNodeWithTag("offline-maps").performClick()
    }

    private fun coastAction() = rule.onNodeWithTag("region-action-israel-coast").performScrollTo()

    private fun checkpoint(directory: File) = directory.resolve("downloads/${pack.id}/${pack.sha256}.part")

    private fun validator(directory: File) = directory.resolve("downloads/${pack.id}/${pack.sha256}.etag")

    private fun coastProgress(): Int = MapDownloadService.status.value.let { if (it.downloadingId == coast.id) it.progress else -1 }

    private fun waitForService(timeout: Long, predicate: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + timeout
        while (!predicate() && SystemClock.elapsedRealtime() < until) {
            assertFalse("Coast service reported failure", MapDownloadService.status.value.failedId == coast.id)
            SystemClock.sleep(25L)
        }
        assertTrue("Timed out waiting for Coast service", predicate())
    }

    private fun waitForInstall(context: Context, directory: File) {
        waitForService(120_000L) { MapDownloadService.status.value.installed != null }
        val installed = requireNotNull(coast.installedFile(directory))
        assertEquals(installed, MapDownloadService.status.value.installed)
        assertTrue(hasValidOfflineMapBytes(installed, pack) {})
        assertEquals(coast.id, context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("offline-map-region", null))
    }

    private companion object {
        const val TAG = "SignalMapOfflineQa"
    }
}
