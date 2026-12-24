package dev.sudopy.signalmap.offline

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sudopy.signalmap.data.AppPreferences
import dev.sudopy.signalmap.data.GpsFix
import java.io.File

/** The map areas on this phone, the one in use, and the download that is running. */
internal class OfflineMaps(private val context: Context, private val preferences: AppPreferences) {
    val directory = File(context.filesDir, "offline-maps")
    var download by mutableStateOf(MapDownloadStatus())
        private set
    var archive by mutableStateOf(restoreOfflineRegion(directory, preferences.offlineRegion))
        private set

    /** The world overview is shown instead of the installed area, for a place outside it. */
    var overview by mutableStateOf(false)

    val shown: File? get() = archive.takeUnless { overview }
    val region: MapRegion? get() = mapRegionFor(shown)

    /** Every installed area, the one in use first and then the newest. */
    fun installed(): List<MapRegion> = PublishedMapRegions.mapNotNull { region -> region.installedFile(directory)?.let { region to it.lastModified() } }
        .sortedWith(compareByDescending<Pair<MapRegion, Long>> { it.first == mapRegionFor(archive) }.thenByDescending { it.second }.thenBy { it.first.id })
        .map { it.first }

    fun fileOf(region: MapRegion): File? = region.installedFile(directory)

    fun use(file: File) {
        overview = false
        archive = file
        MapDownloadService.clearFailure()
        preferences.offlineRegion = mapRegionFor(file)?.id
    }

    fun download(region: MapRegion) {
        MapDownloadService.enqueue(context, region)
    }

    fun suggestion(fix: GpsFix?, nowMs: Long): MapRegion? = suggestedOfflineRegion(fix, region, nowMs)

    fun onDownload(status: MapDownloadStatus) {
        download = status
        val file = status.installed
        if (file != null && file != archive && preferences.offlineRegion == mapRegionFor(file)?.id) use(file)
    }
}

@Composable
internal fun rememberOfflineMaps(preferences: AppPreferences): OfflineMaps {
    val context = LocalContext.current
    val maps = remember(preferences) { OfflineMaps(context.applicationContext, preferences) }
    val status by MapDownloadService.status.collectAsStateWithLifecycle()
    LaunchedEffect(maps, status) { maps.onDownload(status) }
    return maps
}
