package dev.sudopy.signalmap

import android.Manifest
import android.app.Application
import android.location.LocationManager
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.testTag
import androidx.test.core.app.ApplicationProvider
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.check.text
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.map.FieldMap
import dev.sudopy.signalmap.map.MapActions
import dev.sudopy.signalmap.map.MapScene
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.robolectric.Shadows.shadowOf
import java.util.UUID

/** The real app with a real database, an answer from GPS that the test gives, and a map that only takes notes. */
internal class TestApp(allowLocation: Boolean = true) {
    val context: Application = ApplicationProvider.getApplicationContext()
    val store = CheckStore(context, "test-${UUID.randomUUID()}.db")
    val gps = CompletableDeferred<GpsFix?>()
    var scene: MapScene? = null
        private set
    var map: MapActions? = null
        private set
    var clock = 1_766_480_000_000L

    init {
        if (allowLocation) shadowOf(context).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(context.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
    }

    fun survey(canPin: Boolean = true) = SurveyModel(context, store, Dispatchers.Main.immediate, now = { clock++ }, canPin = { canPin }, findFix = { gps.await() })

    val fieldMap: FieldMap = { scene, actions, modifier ->
        this.scene = scene
        map = actions
        LaunchedEffect(Unit) { actions.onLoaded(true) }
        Box(modifier.testTag("map"))
    }

    fun text(id: Int, vararg values: Any): String = context.getString(id, *values)

    fun settle() = shadowOf(Looper.getMainLooper()).idle()
}
