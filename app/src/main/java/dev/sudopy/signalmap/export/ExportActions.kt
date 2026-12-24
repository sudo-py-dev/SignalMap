package dev.sudopy.signalmap.export

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewModelScope
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.data.CheckStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves and shares the spreadsheet of one project, and shares pictures. The work goes on when the phone is turned. */
internal class ExportActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: CheckStore,
    private val tell: (Int) -> Unit,
) {
    var sharing by mutableStateOf(false)
        private set
    internal var chooseCsvPlace: (Long) -> Unit = {}

    fun saveCsv(projectId: Long) = chooseCsvPlace(projectId)

    fun shareCsv(projectId: Long) = share { context.shareCsv(store, projectId) }

    fun sharePicture(picture: Bitmap, filename: String) = share { context.sharePng(picture, filename) }

    private fun share(prepare: () -> Intent) {
        if (sharing) return
        sharing = true
        attempt(R.string.share_error) {
            try {
                val send = withContext(Dispatchers.IO) { prepare() }
                context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } finally {
                sharing = false
            }
        }
    }

    internal fun writeCsv(place: Uri, projectId: Long) = attempt(R.string.csv_error) {
        withContext(Dispatchers.IO) {
            requireNotNull(context.contentResolver.openOutputStream(place, "wt")).bufferedWriter().use { store.writeCsv(it, projectId) }
        }
        tell(R.string.csv_saved)
    }

    private fun attempt(message: Int, action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("SignalMap", "An export failed", error)
                tell(message)
            }
        }
    }
}

@Composable
internal fun rememberExportActions(survey: SurveyModel): ExportActions {
    val context = LocalContext.current.applicationContext
    var csvProject by rememberSaveable { mutableLongStateOf(0L) }
    val actions = remember(survey) { ExportActions(context, survey.viewModelScope, survey.store, survey::tell) }
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ShareFormat.CSV.mime)) { uri ->
        if (uri != null) actions.writeCsv(uri, csvProject)
    }
    actions.chooseCsvPlace = { projectId ->
        csvProject = projectId
        try {
            place.launch(ShareFormat.CSV.filename)
        } catch (_: ActivityNotFoundException) {
            survey.tell(R.string.csv_error)
        }
    }
    return actions
}
