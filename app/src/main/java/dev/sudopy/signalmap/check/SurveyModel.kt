package dev.sudopy.signalmap.check

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.RadioMeasurements
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.SurveyProject
import dev.sudopy.signalmap.data.projectName
import dev.sudopy.signalmap.location.findUsableLocation
import dev.sudopy.signalmap.location.hasPreciseLocation
import dev.sudopy.signalmap.project.ProjectMemory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The open project: its checks, its running survey, and everything that changes them. */
internal class SurveyModel(
    application: Application,
    val store: CheckStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
    private val canPin: () -> Boolean = { hasPreciseLocation(application) },
    private val findFix: suspend () -> GpsFix? = { findUsableLocation(application, SystemClock.elapsedRealtime()) },
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, CheckStore.shared(application))

    private val memory = ProjectMemory(application)
    private val writes = Mutex()
    private var started = false
    private var pendingImport: Pair<Uri, Long>? = null
    private var olderJob: Job? = null
    private val historyRows = mutableStateListOf<Check>()
    val history: List<Check> get() = historyRows
    var marks by mutableStateOf(SurveyMarks())
        private set
    var session by mutableStateOf<Long?>(null)
        private set
    var surveyStopped by mutableStateOf(false)
        private set
    var projects by mutableStateOf(emptyList<SurveyProject>())
        private set
    var project by mutableStateOf(SurveyProject(DEFAULT_PROJECT_ID, null))
        private set
    var changingProject by mutableStateOf(false)
        private set
    var projectError by mutableIntStateOf(0)
        private set
    var ready by mutableStateOf(false)
        private set
    var importing by mutableStateOf(false)
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set
    var savedChecks by mutableIntStateOf(0)
        private set
    var hasOlder by mutableStateOf(false)
        private set
    var historyError by mutableStateOf(false)
        private set

    /** The survey can take a check, or another change to its checks. */
    val open: Boolean get() = ready && !changingProject && !importing

    fun find(id: Long): Check? = historyRows.firstOrNull { it.id == id } ?: marks.pins.firstOrNull { it.id == id }

    fun start(restoredSession: Long?, restoredProjectId: Long) {
        if (started) return
        started = true
        val stopped = memory.isStopped(memory.selectedId)
        run(R.string.open_error, onError = { failPendingImport() }) {
            val available = withContext(io) { store.projects() }
            val selected = available.firstOrNull { it.id == memory.selectedId } ?: available.first()
            val active = restoredSession.takeIf { restoredProjectId == selected.id && !stopped }
            val page = withContext(io) { store.surveyPage(selected.id, active) }
            projects = available
            show(selected, page, active, stopped && selected.id == memory.selectedId)
            ready = true
            pendingImport?.let { (uri, projectId) ->
                pendingImport = null
                importCsv(uri, projectId)
            }
        }
    }

    fun loadOlder() {
        val beforeId = historyRows.lastOrNull()?.id ?: return
        if (!hasOlder || olderJob?.isActive == true || !open) return
        val projectId = project.id
        historyError = false
        olderJob = run(onError = { historyError = true }) {
            val page = withContext(io) { store.history(beforeId, HISTORY_PAGE, projectId) }
            historyRows.addAll(page)
            hasOlder = page.size == HISTORY_PAGE
        }
    }

    fun selectProject(selected: SurveyProject) {
        if (selected.id != project.id) changeProject { ProjectPage(selected, store.surveyPage(selected.id, null)) }
    }

    fun createProject(name: String) {
        if (projectName(name) != null) changeProject { ProjectPage(store.createProject(name), SurveyPage(), created = true) }
    }

    fun clearProjectError() {
        projectError = 0
    }

    private fun changeProject(load: () -> ProjectPage) {
        if (!open) return
        changingProject = true
        clearProjectError()
        run(onError = { projectError = if (it is SQLiteConstraintException) R.string.project_duplicate else R.string.project_open_error }) {
            try {
                val opened = writes.withLock { withContext(io) { load() } }
                val endedId = project.id.takeIf { session != null }
                if (opened.created) projects = projects + opened.project
                show(opened.project, opened.page, activeSession = null, stopped = memory.isStopped(opened.project.id))
                notice = null
                memory.remember(project.id, surveyStopped, endedId)
            } finally {
                changingProject = false
            }
        }
    }

    private fun show(selected: SurveyProject, page: SurveyPage, activeSession: Long?, stopped: Boolean) {
        olderJob?.cancel()
        project = selected
        session = activeSession
        surveyStopped = stopped
        historyRows.clear()
        historyRows.addAll(page.history)
        hasOlder = page.history.size == HISTORY_PAGE
        historyError = false
        marks = page.marks
    }

    fun endSurvey() {
        if (!open || session == null) return
        session = null
        marks = marks.copy(sessionCount = 0)
        surveyStopped = true
        memory.remember(project.id, stopped = true)
        notice = Notice(R.string.survey_ended)
    }

    fun startSurvey() {
        if (!open || !surveyStopped) return
        surveyStopped = false
        memory.remember(project.id, stopped = false)
        notice = null
    }

    fun importCsv(uri: Uri, projectId: Long) {
        if (!ready) {
            pendingImport = uri to projectId
            if (notice?.message == R.string.open_error) failPendingImport()
            return
        }
        if (!open || project.id != projectId) {
            notice = Notice(R.string.csv_import_failed)
            return
        }
        importing = true
        notice = Notice(R.string.csv_importing, lasting = true)
        run(R.string.csv_import_failed) {
            try {
                val added = writes.withLock { withContext(io) { store.mergeCsvChecks(getApplication<Application>().contentResolver.readChecks(uri), projectId, ::ensureActive) } }
                show(project, withContext(io) { store.surveyPage(projectId, session) }, session, surveyStopped)
                notice = Notice(if (added > 0) R.string.csv_imported else R.string.csv_import_empty)
            } finally {
                importing = false
            }
        }
    }

    private fun failPendingImport() {
        if (pendingImport != null) notice = Notice(R.string.csv_import_failed)
        pendingImport = null
    }

    /** Saves the check at once, at [picked] when chosen on the map. Otherwise the pin is added when GPS answers. */
    fun log(result: Result, radio: RadioMeasurements, picked: GpsFix? = null, onSaved: () -> Unit = {}) {
        if (!open || surveyStopped) return
        val at = now()
        val survey = session ?: at.also { session = it }
        val projectId = project.id
        run(R.string.save_error) {
            val check = change(projectId) { store.save(radio.toCheck(survey, result, at, picked), projectId) }
            if (project.id == projectId) historyRows.add(0, check)
            onSaved()
            savedChecks++
            if (picked != null) {
                notice = Notice(R.string.pinned, result, Undo.Logged(check))
            } else {
                val wait = canPin()
                notice = Notice(if (wait) R.string.saved_waiting else R.string.saved_no_pin, result, Undo.Logged(check), lasting = wait)
                if (wait) run(onError = { notice = Notice(R.string.saved_no_pin, result, Undo.Logged(check)) }) { addPin(check, projectId) }
            }
        }
    }

    private suspend fun addPin(check: Check, projectId: Long) {
        val fix = findFix()
        val pinned = if (fix == null) null else change(projectId) { store.addFix(check, fix) }
        val row = historyRows.indexOfFirst { it.id == check.id && it.checkedAtMs == check.checkedAtMs }
        if (pinned != null && row >= 0) historyRows[row] = pinned
        // A newer check, or an Undo, may have replaced the message this one was waiting under.
        if ((notice?.undo as? Undo.Logged)?.check == check) {
            notice = Notice(if (pinned == null) R.string.no_fix_saved else R.string.pinned, check.result, Undo.Logged(pinned ?: check))
        }
    }

    fun delete(check: Check) = remove(check, Notice(R.string.removed_check, undo = Undo.Deleted(check, project.id)))

    fun undo(action: Undo) {
        when (action) {
            is Undo.Logged -> remove(action.check, null)
            is Undo.Deleted -> restore(action)
        }
    }

    private fun remove(check: Check, message: Notice?) {
        if (!open) return
        val projectId = project.id
        run(R.string.remove_check_error) {
            change(projectId) { check(store.deleteCheck(check, projectId)) }
            historyRows.removeAll { it.id == check.id }
            notice = message
        }
    }

    private fun restore(action: Undo.Deleted) {
        if (!open) return
        run(R.string.save_error) {
            val check = change(action.projectId) { store.restore(action.check, action.projectId) }
            if (project.id == action.projectId) {
                val next = historyRows.indexOfFirst { it.id < check.id }
                if (next >= 0) {
                    historyRows.add(next, check)
                } else if (!hasOlder) {
                    historyRows.add(check)
                }
            }
            notice = Notice(R.string.check_restored)
        }
    }

    fun tell(message: Int) {
        notice = Notice(message)
    }

    fun clearNotice() {
        if (ready) notice = null
    }

    /** One write at a time, then the map and counters are read again so they can never drift from what is stored. */
    private suspend fun <T> change(projectId: Long, write: () -> T): T = writes.withLock {
        val (value, updated) = withContext(io) { write() to store.surveyMarks(projectId, session) }
        if (project.id == projectId) marks = updated
        value
    }

    /** Every action ends here when it goes wrong, so a failure is a message and never a crash. */
    private fun run(message: Int? = null, onError: (Exception) -> Unit = {}, action: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            action()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("SignalMap", "A survey action failed", error)
            if (message != null) notice = Notice(message)
            onError(error)
        }
    }
}
