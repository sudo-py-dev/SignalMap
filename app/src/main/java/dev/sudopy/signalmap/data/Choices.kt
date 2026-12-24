package dev.sudopy.signalmap.data

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import dev.sudopy.signalmap.R

internal enum class ThemeChoice(val label: Int) {
    SYSTEM(R.string.system),
    LIGHT(R.string.light),
    DARK(R.string.dark),
}

internal data class SurveyPreferences(
    val keepScreenOn: Boolean = false,
    val exportGrid: Boolean? = null,
    val exportRssi: Boolean = false,
)
