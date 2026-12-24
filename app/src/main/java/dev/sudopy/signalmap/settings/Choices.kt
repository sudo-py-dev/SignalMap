package dev.sudopy.signalmap.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.export.ImageLayers

internal enum class ThemeChoice(val label: Int) {
    SYSTEM(R.string.system),
    LIGHT(R.string.light),
    DARK(R.string.dark),
}

internal enum class LanguageChoice(val tag: String, val label: Int) {
    SYSTEM("", R.string.language_automatic),
    ENGLISH("en", R.string.english),
    HEBREW("he", R.string.hebrew),
    ARABIC("ar", R.string.arabic),
    ;

    companion object {
        fun current() = when (AppCompatDelegate.getApplicationLocales()[0]?.language) {
            "en" -> ENGLISH
            "he", "iw" -> HEBREW
            "ar" -> ARABIC
            else -> SYSTEM
        }
    }
}

internal data class SurveyPreferences(
    val keepScreenOn: Boolean = false,
    val exportGrid: Boolean? = null,
    val exportRssi: Boolean = false,
) {
    fun imageLayers(hasMap: Boolean) = ImageLayers(grid = exportGrid ?: !hasMap, rssi = exportRssi)
}
