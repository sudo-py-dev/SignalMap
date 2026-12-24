package dev.sudopy.signalmap.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.sudopy.signalmap.data.AppPreferences

/** Whether the app may use precise location right now, and the way to ask for it. */
internal class LocationAccess(private val context: Context, private val preferences: AppPreferences) {
    var allowed by mutableStateOf(hasPreciseLocation(context))
        private set
    var systemOn by mutableStateOf(isSystemOn())
        private set
    val ready: Boolean get() = allowed && systemOn

    /** The person has already seen the explanation and chosen. */
    var asked by mutableStateOf(preferences.locationAsked)
        private set
    internal var askPermission: () -> Unit = {}
    internal var openSettings: (Intent) -> Unit = {}

    fun refresh() {
        allowed = hasPreciseLocation(context)
        systemOn = isSystemOn()
    }

    fun rememberAsked() {
        asked = true
        preferences.locationAsked = true
    }

    /** Asks the phone. When it will not ask again, opens the settings page where the person can change it. */
    fun request() {
        refresh()
        val activity = context.activity()
        when {
            !systemOn -> openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

            preferences.locationRequested && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) -> openSettings(appSettings())

            else -> {
                preferences.locationRequested = true
                askPermission()
            }
        }
    }

    fun openAppSettings() = openSettings(appSettings())

    private fun appSettings() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    private fun isSystemOn() = LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))
}

private tailrec fun Context.activity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

/** [onAnswer] runs when the person comes back from the question or from the phone settings. */
@Composable
internal fun rememberLocationAccess(preferences: AppPreferences, onAnswer: (ready: Boolean) -> Unit): LocationAccess {
    val context = LocalContext.current
    val answer by rememberUpdatedState(onAnswer)
    val access = remember(context, preferences) { LocationAccess(context, preferences) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access.refresh()
        answer(access.ready)
    }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        access.refresh()
        answer(access.ready)
    }
    access.askPermission = { permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    access.openSettings = settings::launch
    LifecycleResumeEffect(access) {
        access.refresh()
        onPauseOrDispose {}
    }
    return access
}
