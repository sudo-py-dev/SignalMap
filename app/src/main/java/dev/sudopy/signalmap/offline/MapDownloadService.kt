package dev.sudopy.signalmap.offline

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import dev.sudopy.signalmap.MainActivity
import dev.sudopy.signalmap.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAP_DOWNLOAD_CHANNEL = "offline-maps"
private const val MAP_DOWNLOAD_NOTIFICATION = 2001
private const val REGION_EXTRA = "region"

internal data class MapDownloadStatus(
    val downloadingId: String? = null,
    val progress: Int = 0,
    val failedId: String? = null,
    val installed: File? = null,
)

/** Runs a single user-started transfer independently of the activity and its ViewModel. */
class MapDownloadService : Service() {
    private var worker: Job? = null
    private var foreground = false
    private val notifications get() = getSystemService(NotificationManager::class.java)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (worker != null) return START_NOT_STICKY
        val region = PublishedMapRegions.firstOrNull { it.id == intent?.getStringExtra(REGION_EXTRA) }
        if (region == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            notifications.createNotificationChannel(
                NotificationChannel(MAP_DOWNLOAD_CHANNEL, getString(R.string.osm_offline_maps), NotificationManager.IMPORTANCE_LOW),
            )
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            ServiceCompat.startForeground(this, MAP_DOWNLOAD_NOTIFICATION, notification(region, 0), type)
            foreground = true
        } catch (_: RuntimeException) {
            mutableStatus.value = MapDownloadStatus(failedId = region.id)
            stopSelf()
            return START_NOT_STICKY
        }
        if (mutableStatus.value.downloadingId != region.id) {
            leaveForeground()
            stopSelf()
            return START_NOT_STICKY
        }
        worker = CoroutineScope(Dispatchers.Main).launch {
            try {
                val archive = withContext(Dispatchers.IO) {
                    val directory = File(filesDir, "offline-maps")
                    // A process killed during a download cannot run the installer's finally block.
                    directory.listFiles()?.filter { it.name.startsWith("map-pack-") && it.extension == "partial" }?.forEach { it.delete() }
                    val context = coroutineContext
                    val check = { context.ensureActive() }
                    val progress: (Int) -> Unit = { percent ->
                        mutableStatus.value = MapDownloadStatus(downloadingId = region.id, progress = percent)
                        if (percent % 5 == 0) updateNotification(region, percent)
                    }
                    region.installedFile(directory) ?: downloadOfflineMapPack(directory, region.download, check, progress)
                }
                getSharedPreferences("appearance", MODE_PRIVATE).edit { putString("offline-map-region", region.id) }
                mutableStatus.value = MapDownloadStatus(installed = archive)
            } catch (error: Exception) {
                mutableStatus.value = MapDownloadStatus(failedId = region.id)
                if (error is CancellationException) throw error
            } finally {
                worker = null
                leaveForeground()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        worker?.cancel()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        worker?.cancel()
        leaveForeground()
        stopSelf()
    }

    private fun leaveForeground() {
        if (foreground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foreground = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateNotification(region: MapRegion, percent: Int) {
        // A foreground service may run without notification permission. Updates are optional.
        if (notifications.areNotificationsEnabled()) {
            try {
                notifications.notify(MAP_DOWNLOAD_NOTIFICATION, notification(region, percent))
            } catch (_: SecurityException) {
                // Permission may have changed since the previous check. Keep the transfer running.
            }
        }
    }

    private fun notification(region: MapRegion, percent: Int): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, MAP_DOWNLOAD_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.osm_region_downloading))
            .setContentText(getString(region.label))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, percent, percent == 0)
            .build()
    }

    companion object {
        private val mutableStatus = MutableStateFlow(MapDownloadStatus())
        internal val status = mutableStatus.asStateFlow()

        internal fun clearFailure() {
            val current = mutableStatus.value
            if (current.failedId != null) mutableStatus.value = current.copy(failedId = null)
        }

        // Called on the main thread from either visible download button. Reserve the slot
        // before dispatching the start intent so a second tap cannot enqueue a transfer.
        internal fun enqueue(context: Context, region: MapRegion): Boolean {
            if (mutableStatus.value.downloadingId != null) return false
            mutableStatus.value = MapDownloadStatus(downloadingId = region.id)
            try {
                ContextCompat.startForegroundService(context, Intent(context, MapDownloadService::class.java).putExtra(REGION_EXTRA, region.id))
            } catch (_: RuntimeException) {
                mutableStatus.value = MapDownloadStatus(failedId = region.id)
                return false
            }
            return true
        }
    }
}
