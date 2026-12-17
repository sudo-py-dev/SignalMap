package dev.sudopy.signalmap

import android.Manifest
import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteConstraintException
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStreamReader

class SurveyModel(application: Application) : AndroidViewModel(application) {
    internal val store = CheckStore.shared(application)
    private val projectPreferences = application.getSharedPreferences("survey_projects", Context.MODE_PRIVATE)
    private var started = false
    private var pendingCsvImport: Pair<Uri, Long>? = null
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
    internal var surveyStopped by mutableStateOf(false)
        private set
    internal var projects by mutableStateOf(emptyList<SurveyProject>())
        private set
    internal var project by mutableStateOf(SurveyProject(DEFAULT_PROJECT_ID, null))
        private set
    internal var changingProject by mutableStateOf(false)
        private set
    internal var projectError by mutableIntStateOf(0)
        private set
    internal var ready by mutableStateOf(false)
        private set
    internal var busy by mutableStateOf(false)
        private set
    internal var deleting by mutableStateOf(false)
        private set
    internal var status by mutableStateOf<Notice?>(null)
        private set
    internal var csvImportOutcome by mutableStateOf<Int?>(null)
        private set
    internal var savedCheckId by mutableStateOf<Long?>(null)
        private set
    internal var hasOlder by mutableStateOf(false)
        private set
    internal var historyError by mutableStateOf(false)
        private set
    private var olderJob: Job? = null
    internal var pendingImage by mutableStateOf<Bitmap?>(null)
    internal var imageRows by mutableStateOf<List<Check>?>(null)
    internal var htmlRows by mutableStateOf<List<Check>?>(null)
    internal var pendingHtml by mutableStateOf<ByteArray?>(null)
    internal var htmlSaveFailed by mutableStateOf(false)

    internal fun saveHtml(uri: Uri, document: ByteArray) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(getApplication<Application>().contentResolver.openOutputStream(uri)).use { it.write(document) }
                }
                htmlRows = null
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                htmlSaveFailed = true
            } finally {
                pendingHtml = null
            }
        }
    }
    internal var imageSaveFailed by mutableStateOf(false)
    internal var imageSaved by mutableStateOf(false)

    internal fun saveImage(uri: Uri, bitmap: Bitmap) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    requireNotNull(resolver.openOutputStream(uri)).use {
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                }
                imageRows = null
                imageSaved = true
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                imageSaveFailed = true
            } finally {
                pendingImage = null
            }
        }
    }

    // Keep the viewport across history navigation and recreation, never the MapView itself.
    internal val viewports = mutableMapOf<Pair<Long, String?>, org.maplibre.android.camera.CameraPosition>()

    internal data class Notice(val message: Int, val result: Result? = null)

    internal fun start(restoredSession: Long?, restoredProjectId: Long) {
        if (started) return
        started = true
        val selectedId = projectPreferences.getLong("selected", DEFAULT_PROJECT_ID)
        val stopped = wasStopped(selectedId)
        viewModelScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val available = store.projects()
                    val selected = available.firstOrNull { it.id == selectedId } ?: available.first()
                    val activeSession = restoredSession.takeIf { restoredProjectId == selected.id && !stopped }
                    Startup(available, ProjectSelection(selected, loadSurvey(selected.id, activeSession)), activeSession)
                }
                projects = loaded.projects
                val selection = loaded.selection
                applySurvey(selection.project, selection.survey, loaded.session, stopped && selection.project.id == selectedId)
                ready = true
                pendingCsvImport?.let { (uri, projectId) ->
                    pendingCsvImport = null
                    importCsv(uri, projectId)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (pendingCsvImport != null) csvImportOutcome = R.string.csv_import_failed
                pendingCsvImport = null
                status = Notice(R.string.open_error)
            }
        }
    }

    internal fun loadOlder() {
        val beforeId = historyRows.lastOrNull()?.id ?: return
        if (!hasOlder || olderJob?.isActive == true || changingProject || deleting) return
        val projectId = project.id
        historyError = false
        olderJob = viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { store.history(beforeId, HISTORY_PAGE, projectId) }
                historyRows.addAll(page)
                hasOlder = page.size == HISTORY_PAGE
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                historyError = true
            }
        }
    }

    internal fun selectProject(selected: SurveyProject) {
        if (selected.id == project.id) return
        changeProject { ProjectSelection(selected, loadSurvey(selected.id, null)) }
    }

    internal fun createProject(name: String) {
        if (projectName(name) == null) return
        changeProject {
            val created = store.createProject(name)
            ProjectSelection(created, InitialSurvey(), created = true)
        }
    }

    internal fun clearProjectError() {
        projectError = 0
    }

    private fun changeProject(load: () -> ProjectSelection) {
        if (busy || !ready || changingProject) return
        changingProject = true
        clearProjectError()
        viewModelScope.launch {
            try {
                val selection = withContext(Dispatchers.IO) { load() }
                olderJob?.cancel()
                olderJob = null
                val endedProjectId = project.id.takeIf { session != null }
                if (selection.created) projects = projects + selection.project
                applySurvey(selection.project, selection.survey, activeSession = null, stopped = wasStopped(selection.project.id))
                status = null
                rememberProject(endedProjectId)
            } catch (error: SQLiteConstraintException) {
                projectError = R.string.project_duplicate
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                projectError = R.string.project_open_error
            } finally {
                changingProject = false
            }
        }
    }

    private fun loadSurvey(projectId: Long, activeSession: Long?) = InitialSurvey(
        store.history(null, HISTORY_PAGE, projectId),
        store.latestPins(MAP_LIMIT + 1, projectId),
        store.unpinnedCount(projectId),
        activeSession?.let { store.surveyCount(it, projectId) } ?: 0,
    )

    private fun applySurvey(selected: SurveyProject, loaded: InitialSurvey, activeSession: Long?, stopped: Boolean) {
        project = selected
        session = activeSession
        surveyStopped = stopped
        historyRows.clear()
        historyRows.addAll(loaded.history)
        hasOlder = loaded.history.size == HISTORY_PAGE
        historyError = false
        pins = loaded.pins.take(MAP_LIMIT)
        hasOlderPins = loaded.pins.size > MAP_LIMIT
        unpinned = loaded.unpinned
        sessionCount = loaded.sessionCount
    }

    private fun wasStopped(projectId: Long): Boolean = projectPreferences.getBoolean("stopped_$projectId", false)

    private fun rememberProject(endedProjectId: Long? = null) {
        val editor = projectPreferences.edit().putLong("selected", project.id).putBoolean("stopped_${project.id}", surveyStopped)
        endedProjectId?.let { editor.putBoolean("stopped_$it", true) }
        editor.apply()
    }

    internal fun endSurvey() {
        if (busy || !ready || changingProject || session == null) return
        session = null
        sessionCount = 0
        surveyStopped = true
        rememberProject()
        status = Notice(R.string.survey_ended)
    }

    internal fun importCsv(uri: Uri, projectId: Long) {
        if (!ready) {
            if (status?.message == R.string.open_error) {
                csvImportOutcome = R.string.csv_import_failed
            } else {
                pendingCsvImport = uri to projectId
            }
            return
        }
        if (changingProject || busy || deleting || project.id != projectId) {
            csvImportOutcome = R.string.csv_import_failed
            return
        }
        val selected = project
        val activeSession = session
        csvImportOutcome = null
        busy = true
        status = Notice(R.string.csv_importing)
        olderJob?.cancel()
        olderJob = null
        viewModelScope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
                    val resolver = getApplication<Application>().contentResolver
                    val stream = requireNotNull(resolver.openInputStream(uri))
                    val importContext = coroutineContext
                    val checkActive = { importContext.ensureActive() }
                    val rows = InputStreamReader(stream, Charsets.UTF_8.newDecoder()).use { readCheckCsv(it, checkActive) }
                    val count = store.mergeCsvChecks(rows, projectId, checkActive)
                    count to loadSurvey(projectId, activeSession)
                }
                applySurvey(selected, imported.second, activeSession, surveyStopped)
                csvImportOutcome = if (imported.first > 0) R.string.csv_imported else R.string.csv_import_empty
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                csvImportOutcome = R.string.csv_import_failed
            } finally {
                status = null
                busy = false
            }
        }
    }

    internal fun consumeCsvImportOutcome() {
        csvImportOutcome = null
    }

    internal fun startSurvey() {
        if (!ready || changingProject || !surveyStopped) return
        surveyStopped = false
        rememberProject()
        status = null
    }

    /**
     * Saves a check at [picked] when chosen on the map, otherwise uses the direct GPS provider.
     */
    internal fun log(result: Result, radio: RadioMeasurements, longRange: Boolean?, picked: GpsFix? = null) {
        if (busy || !ready || changingProject || surveyStopped) return
        busy = true
        val at = System.currentTimeMillis()
        val surveyId = session ?: at
        val projectId = project.id
        val tap = SystemClock.elapsedRealtime()
        val context = getApplication<Application>()
        val precise = hasPreciseLocation(context)
        status = Notice(
            when {
                picked != null -> R.string.saving
                precise -> R.string.gps_wait
                else -> R.string.saving_without_pin
            },
        )
        viewModelScope.launch {
            try {
                val fix = picked ?: if (precise) findUsableLocation(context, tap) else null
                val saved = withContext(Dispatchers.IO) {
                    store.save(
                        Check(0, surveyId, result, at, fix, longRange = longRange, rawRssi = radio.rssi, snrDb = radio.snrDb, frequencyMhz = radio.frequencyMhz, station = radio.station),
                        projectId,
                    )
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

    internal fun removeCheck(check: Check) {
        if (!ready || changingProject || busy) return
        val selected = project
        val activeSession = session
        busy = true
        deleting = true
        status = Notice(R.string.removing_check)
        olderJob?.cancel()
        olderJob = null
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    val db = store.writableDatabase
                    db.beginTransaction()
                    try {
                        check(store.deleteCheck(check, selected.id))
                        loadSurvey(selected.id, activeSession).also { db.setTransactionSuccessful() }
                    } finally {
                        db.endTransaction()
                    }
                }
                applySurvey(selected, updated, activeSession, surveyStopped)
                status = Notice(R.string.removed_check)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                status = Notice(R.string.remove_check_error)
            } finally {
                deleting = false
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
        val history: List<Check> = emptyList(),
        val pins: List<Check> = emptyList(),
        val unpinned: Int = 0,
        val sessionCount: Int = 0,
    )

    private data class ProjectSelection(val project: SurveyProject, val survey: InitialSurvey, val created: Boolean = false)
    private data class Startup(val projects: List<SurveyProject>, val selection: ProjectSelection, val session: Long?)

    private companion object {
        const val HISTORY_PAGE = 200
        const val MAP_LIMIT = 500
    }
}

internal fun hasPreciseLocation(context: Context): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
    PackageManager.PERMISSION_GRANTED

internal suspend fun findUsableLocation(context: Context, tap: Long): GpsFix? = withTimeoutOrNull(10_000L) {
    gpsFixes(context, 0L).map { sample: LocationSample -> sample.fix }.firstUsableFix(tap, SystemClock::elapsedRealtime)
}

private fun Location.toFix() = GpsFix(
    latitude,
    longitude,
    if (hasAccuracy()) accuracy else -1f,
    elapsedRealtimeNanos / 1_000_000,
    speedMps = speed.takeIf { hasSpeed() },
    course = bearing.takeIf { hasBearing() && (!hasBearingAccuracy() || bearingAccuracyDegrees <= 30f) },
)

/** Map location can fall back to direct GPS; survey pins still use their own strict GPS check. */
internal fun liveFixes(context: Context, intervalMs: Long): Flow<LocationSample> {
    val manager = context.getSystemService(LocationManager::class.java)
    val fused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)
    val gps = { gpsFixes(context, intervalMs) }
    if (!fused) return acceptedMapLocation(gps(), null, SystemClock::elapsedRealtime)
    val fallback = gps.takeIf { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
    return acceptedMapLocation(gpsFixes(context, intervalMs, LocationManager.FUSED_PROVIDER), fallback, SystemClock::elapsedRealtime)
}

/**
 * Location readings while collected. Ends quietly when GPS is off, permission is missing, or the provider is
 * turned off, so callers can simply restart collection when those change.
 */
private fun gpsFixes(context: Context, intervalMs: Long, provider: String = LocationManager.GPS_PROVIDER): Flow<LocationSample> = callbackFlow {
    val manager = context.getSystemService(LocationManager::class.java)
    val listener = object : LocationListenerCompat {
        override fun onLocationChanged(location: Location) {
            trySend(LocationSample(location.toFix(), cached = false))
        }

        override fun onProviderDisabled(provider: String) {
            close()
        }
    }
    try {
        if (!manager.isProviderEnabled(provider)) {
            close()
        } else {
            manager.getLastKnownLocation(provider)?.let { trySend(LocationSample(it.toFix(), cached = true)) }
            val request = LocationRequestCompat.Builder(intervalMs)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                .build()
            LocationManagerCompat.requestLocationUpdates(manager, provider, request, listener, Looper.getMainLooper())
        }
    } catch (_: SecurityException) {
        close()
    } catch (_: IllegalArgumentException) {
        close()
    }
    awaitClose { manager.removeUpdates(listener) }
}

internal data class LocationSample(val fix: GpsFix, val cached: Boolean)
