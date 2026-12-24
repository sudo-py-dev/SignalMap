package dev.sudopy.signalmap.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.check.RadioDraft
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.check.Undo
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.location.LocationAccess
import dev.sudopy.signalmap.map.follow
import dev.sudopy.signalmap.offline.OfflineMaps

/** Turns one tap on a result into a saved check. The first time, it asks about location before saving. */
internal class CheckEntry(
    private val survey: SurveyModel,
    private val place: MapState,
    draft: MutableState<RadioDraft>,
    waiting: MutableState<Result?>,
    answered: MutableState<Boolean>,
    askingLocation: MutableState<Boolean>,
    editing: MutableState<Boolean>,
) {
    var draft by draft

    /** The result that was tapped while the location question is open. */
    var waiting by waiting
        private set
    var answered by answered
        private set
    var askingLocation by askingLocation
    var editing by editing

    fun choose(result: Result, access: LocationAccess) {
        access.refresh()
        when {
            draft.isWrong -> editing = true
            place.picked == null && !access.ready && !access.asked -> waiting = result
            else -> save(result)
        }
    }

    fun skipLocation(access: LocationAccess) {
        access.rememberAsked()
        askingLocation = false
        answered = waiting != null
    }

    fun allowLocation(access: LocationAccess) {
        access.rememberAsked()
        askingLocation = false
        access.request()
    }

    fun onLocationAnswer(ready: Boolean, maps: OfflineMaps) {
        when {
            waiting != null -> answered = true
            ready -> place.follow(maps)
            else -> survey.tell(R.string.precise_off)
        }
    }

    fun saveWaiting() {
        waiting?.let(::save)
        waiting = null
        answered = false
    }

    /** What was typed and the chosen spot are let go only after the check is stored. */
    private fun save(result: Result) = survey.log(result, draft.readings, place.picked) {
        draft = RadioDraft()
        place.picked = null
    }

    fun undo(action: Undo) {
        survey.undo(action)
        if (action is Undo.Logged) {
            if (draft.isBlank) draft = RadioDraft.of(action.check)
            action.check.fix?.takeIf { it.pickedOnMap }?.let(place::pick)
        }
    }
}

@Composable
internal fun rememberCheckEntry(survey: SurveyModel, place: MapState): CheckEntry {
    val draft = rememberSaveable { mutableStateOf(RadioDraft()) }
    val waiting = rememberSaveable { mutableStateOf<Result?>(null) }
    val answered = rememberSaveable { mutableStateOf(false) }
    val askingLocation = rememberSaveable { mutableStateOf(false) }
    val editing = rememberSaveable { mutableStateOf(false) }
    val entry = remember(survey, place) { CheckEntry(survey, place, draft, waiting, answered, askingLocation, editing) }
    // The phone may close the app behind the location question. The tapped result then waits until the project is open again.
    LaunchedEffect(entry.answered, survey.open) { if (entry.answered && survey.open) entry.saveWaiting() }
    return entry
}
