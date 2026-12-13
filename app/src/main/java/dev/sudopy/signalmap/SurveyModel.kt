package dev.sudopy.signalmap

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class SurveyModel(application: Application) : AndroidViewModel(application) {
    internal val store = CheckStore.shared(application)
    private var started = false
    private val historyRows = mutableStateListOf<Check>()
    internal val history: List<Check> get() = historyRows
    internal var pins by mutableStateOf(emptyList<Check>())
        private set
    internal var hasOlderPins by mutableStateOf(false)
        private set
    internal var unpinned by mutableIntStateOf(0)
        private set
    internal var session by mutableStateOf<Long?>(null)
        private set
    internal var sessionCount by mutableIntStateOf(0)
        private set
    internal var ready by mutableStateOf(false)
        private set
    internal var busy by mutableStateOf(false)
        private set
    internal var status by mutableStateOf<Notice?>(null)
        private set
    internal var savedCheckId by mutableStateOf<Long?>(null)
        private set
    internal var hasOlder by mutableStateOf(false)
        private set
    internal var historyError by mutableStateOf(false)
        private set
    private var loadingOlder = false
    internal var pendingImage: Bitmap? = null

    internal data class Notice(val message: Int, val result: Result? = null)

    internal fun start(restoredSession: Long?) {
        if (started) return
        started = true
        session = restoredSession
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    InitialSurvey(
                        store.history(null, HISTORY_PAGE),
                        store.latestPins(MAP_LIMIT + 1),
                        store.unpinnedCount(),
                        restoredSession?.let(store::surveyCount) ?: 0,
                    )
                }.let { initial ->
                    historyRows.addAll(initial.history)
                    hasOlder = initial.history.size == HISTORY_PAGE
                    pins = initial.pins.take(MAP_LIMIT)
                    hasOlderPins = initial.pins.size > MAP_LIMIT
                    unpinned = initial.unpinned
                    sessionCount = initial.sessionCount
                    ready = true
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                status = Notice(R.string.open_error)
            }
        }
    }

    internal fun loadOlder() {
        val beforeId = historyRows.lastOrNull()?.id ?: return
        if (!hasOlder || loadingOlder) return
        loadingOlder = true
        historyError = false
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { store.history(beforeId, HISTORY_PAGE) }
                historyRows.addAll(page)
                hasOlder = page.size == HISTORY_PAGE
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                historyError = true
            } finally {
                loadingOlder = false
            }
        }
    }

    internal fun endSurvey() {
        if (busy || !ready) return
        session = null
        sessionCount = 0
        status = Notice(R.string.survey_ended)
    }

    internal fun log(result: Result, rssiDbm: Int?, longRange: Boolean) {
        if (busy || !ready) return
        busy = true
        val at = System.currentTimeMillis()
        val surveyId = session ?: at
        val tap = SystemClock.elapsedRealtime()
        val context = getApplication<Application>()
        val precise = hasPreciseLocation(context)
        status = Notice(if (precise) R.string.gps_wait else R.string.saving_without_pin)
        viewModelScope.launch {
            try {
                val fix = if (precise) findUsableLocation(context, tap) else null
                val saved = withContext(Dispatchers.IO) {
                    store.save(Check(0, surveyId, result, at, fix, rssiDbm, longRange))
                }
                historyRows.add(0, saved)
                session = surveyId
                sessionCount++
                if (fix == null) {
                    unpinned++
                } else {
                    hasOlderPins = hasOlderPins || pins.size == MAP_LIMIT
                    pins = (listOf(saved) + pins).take(MAP_LIMIT)
                }
                savedCheckId = saved.id
                status = Notice(if (fix != null) R.string.pinned else R.string.no_fix_saved, result)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                status = Notice(R.string.save_error)
            } finally {
                busy = false
            }
        }
    }

    internal fun consumeSavedCheck() {
        savedCheckId = null
    }

    internal fun clearStatus() {
        if (ready && !busy) status = null
    }

    private data class InitialSurvey(
        val history: List<Check>,
        val pins: List<Check>,
        val unpinned: Int,
        val sessionCount: Int,
    )

    private companion object {
        const val HISTORY_PAGE = 200
        const val MAP_LIMIT = 500
    }
}

internal fun hasPreciseLocation(context: Context): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
    PackageManager.PERMISSION_GRANTED

internal suspend fun findUsableLocation(context: Context, tap: Long): GpsFix? {
    val manager = context.getSystemService(LocationManager::class.java)
    return try {
        if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return null
        withTimeoutOrNull(10_000L) {
            callbackFlow {
                val listener = object : LocationListenerCompat {
                    override fun onLocationChanged(location: Location) {
                        trySend(
                            GpsFix(
                                location.latitude,
                                location.longitude,
                                if (location.hasAccuracy()) location.accuracy else -1f,
                                location.elapsedRealtimeNanos / 1_000_000,
                            ),
                        )
                    }

                    override fun onProviderDisabled(provider: String) {
                        close()
                    }
                }
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
                awaitClose { manager.removeUpdates(listener) }
            }.firstUsableFix(tap, SystemClock::elapsedRealtime)
        }
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
