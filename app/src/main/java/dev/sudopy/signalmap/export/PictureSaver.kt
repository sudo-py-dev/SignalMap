package dev.sudopy.signalmap.export

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Holds the picture while the person chooses where to save it, also when the phone is turned meanwhile. */
internal class PictureSaver : ViewModel() {
    private var picture: Bitmap? = null
    var saving by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun begin(image: Bitmap): Boolean {
        if (saving) return false
        picture = image
        saving = true
        failed = false
        return true
    }

    fun fail() {
        picture = null
        saving = false
        failed = true
    }

    fun write(context: Context, place: Uri?, onSaved: () -> Unit) {
        val image = picture
        if (place == null) {
            picture = null
            saving = false
            return
        }
        if (image == null) return fail()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(place, "wt")).use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                }
                picture = null
                saving = false
                onSaved()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("SignalMap", "The picture was not saved", error)
                fail()
            }
        }
    }
}

/** Returns the action that asks for a place and then saves the picture there. */
@Composable
internal fun rememberPictureSaving(saver: PictureSaver = viewModel(), onSaved: () -> Unit): (Bitmap, String) -> Unit {
    val context = LocalContext.current.applicationContext
    val latestSaved by rememberUpdatedState(onSaved)
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ShareFormat.PNG.mime)) { uri ->
        saver.write(context, uri) { latestSaved() }
    }
    return { picture, filename ->
        if (saver.begin(picture)) {
            try {
                place.launch(filename)
            } catch (_: ActivityNotFoundException) {
                saver.fail()
            }
        }
    }
}
