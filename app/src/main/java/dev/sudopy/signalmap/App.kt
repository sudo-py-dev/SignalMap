package dev.sudopy.signalmap

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.data.AppPreferences
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID
import dev.sudopy.signalmap.data.ThemeChoice
import dev.sudopy.signalmap.map.FieldMap
import dev.sudopy.signalmap.map.LiveFieldMap
import dev.sudopy.signalmap.ui.SignalHaptic
import dev.sudopy.signalmap.ui.SignalMapTheme
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.update.Updates
import dev.sudopy.signalmap.update.rememberUpdates

/** The whole app: its theme, and the screens inside it. */
@Composable
internal fun App(survey: SurveyModel = viewModel(), map: FieldMap = LiveFieldMap, updates: Updates = rememberUpdates()) {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context.applicationContext) }
    val dark = when (preferences.theme) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    OpenSurvey(survey)
    SystemBarIcons(dark)
    SavedCheckHaptic(survey)
    // why: a build from the computer would ask GitHub in every test
    if (!BuildConfig.DEBUG) LaunchedEffect(updates) { updates.checkDaily() }
    SignalMapTheme(dark) { AppScreens(survey, preferences, updates, dark, map) }
}

/** Opens the last project. A survey that was running goes on when the phone closed the app to save memory. */
@Composable
private fun OpenSurvey(survey: SurveyModel) {
    var session by rememberSaveable { mutableLongStateOf(0L) }
    var project by rememberSaveable { mutableLongStateOf(DEFAULT_PROJECT_ID) }
    LaunchedEffect(survey) { survey.start(session.takeUnless { it == 0L }, project) }
    if (survey.ready) {
        SideEffect {
            session = survey.session ?: 0L
            project = survey.project.id
        }
    }
}

@Composable
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    val window = (LocalContext.current as? Activity)?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

@Composable
private fun SavedCheckHaptic(survey: SurveyModel) {
    val view = LocalView.current
    val before = remember { survey.savedChecks }
    LaunchedEffect(survey.savedChecks) { if (survey.savedChecks > before) view.signalHaptic(SignalHaptic.Confirm) }
}
