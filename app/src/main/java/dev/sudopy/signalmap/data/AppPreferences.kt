package dev.sudopy.signalmap.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import dev.sudopy.signalmap.map.MapLayer

/** What the person chose in the app. The names in the file stay as they are, so an update keeps every choice. */
internal class AppPreferences(context: Context) {
    private val file = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val location = context.getSharedPreferences("location_prompt", Context.MODE_PRIVATE)

    var theme by mutableStateOf(ThemeChoice.entries.firstOrNull { it.name == file.getString("theme", null) } ?: ThemeChoice.SYSTEM)
        private set

    /** Null follows the app theme. */
    var mapLayer by mutableStateOf(file.getString("map-layer", null)?.let(MapLayer::fromId))
        private set
    var drivingView by mutableStateOf(file.getBoolean("driving-view", false))
        private set
    var survey by mutableStateOf(
        SurveyPreferences(
            keepScreenOn = file.getBoolean("keep_screen_on", false),
            exportGrid = file.getBoolean("export_grid", false).takeIf { file.contains("export_grid") },
            exportRssi = file.getBoolean("export_rssi", false),
        ),
    )
        private set

    /** The map download service writes this one too, so it is always read from the file. */
    var offlineRegion: String?
        get() = file.getString("offline-map-region", null)
        set(value) = file.edit { putString("offline-map-region", value) }

    var locationAsked: Boolean
        get() = location.getBoolean("seen", false)
        set(value) = location.edit { putBoolean("seen", value) }
    var locationRequested: Boolean
        get() = location.getBoolean("requested", false)
        set(value) = location.edit { putBoolean("requested", value) }

    fun chooseTheme(choice: ThemeChoice) {
        theme = choice
        file.edit { putString("theme", choice.name) }
    }

    fun chooseMapLayer(layer: MapLayer?) {
        mapLayer = layer
        file.edit { putString("map-layer", layer?.id) }
    }

    fun useDrivingView(on: Boolean) {
        drivingView = on
        file.edit { putBoolean("driving-view", on) }
    }

    fun saveSurvey(value: SurveyPreferences) {
        survey = value
        file.edit {
            putBoolean("keep_screen_on", value.keepScreenOn)
            if (value.exportGrid == null) remove("export_grid") else putBoolean("export_grid", value.exportGrid)
            putBoolean("export_rssi", value.exportRssi)
        }
    }
}
