package dev.sudopy.signalmap.check

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.TestApp
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.RadioMeasurements
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LogCheckTest {
    private val app = TestApp()
    private val fix = GpsFix(32.08, 34.78, 6f, 0)
    private val nothing = RadioMeasurements(null, null, null, null)

    private fun opened(canPin: Boolean = true) = app.survey(canPin).also {
        it.start(null, 1)
        app.settle()
        assertTrue(it.ready)
    }

    @Test fun aCheckIsStoredBeforeGpsAnswersAndGetsItsPinAfterwards() {
        val survey = opened()
        survey.log(Result.WEAK, nothing)
        app.settle()
        assertNull(app.store.load().single().fix)
        assertEquals(R.string.saved_waiting, survey.notice?.message)
        app.gps.complete(fix)
        app.settle()
        assertEquals(fix.latitude, app.store.load().single().fix?.latitude)
        assertEquals(fix.latitude, survey.marks.pins.single().fix?.latitude)
        assertEquals(fix.latitude, survey.history.single().fix?.latitude)
        assertEquals(R.string.pinned, survey.notice?.message)
    }

    @Test fun aCheckStaysWithoutAPinWhenGpsFindsNothing() {
        val survey = opened()
        survey.log(Result.GOOD, nothing)
        app.gps.complete(null)
        app.settle()
        assertNull(app.store.load().single().fix)
        assertEquals(1, survey.marks.unpinned)
        assertEquals(R.string.no_fix_saved, survey.notice?.message)
    }

    @Test fun checksWaitingForTheSameGpsAnswerAllGetAPin() {
        val survey = opened()
        Result.entries.forEach { survey.log(it, nothing) }
        app.settle()
        assertEquals(4, survey.marks.sessionCount)
        app.gps.complete(fix)
        app.settle()
        assertEquals(4, app.store.load().count { it.fix != null })
    }

    @Test fun undoTakesTheNewCheckBackAlsoWhileGpsIsStillSearching() {
        val survey = opened()
        survey.log(Result.GOOD, nothing)
        app.settle()
        survey.undo(requireNotNull(survey.notice?.undo))
        app.gps.complete(fix)
        app.settle()
        assertTrue(app.store.load().isEmpty())
        assertTrue(survey.history.isEmpty())
        assertNull(survey.notice)
    }

    @Test fun aDeletedCheckComesBackExactlyAsItWas() {
        val survey = opened(canPin = false)
        survey.log(Result.GOOD, RadioMeasurements(-97, 4.5, 433.92, "North"), mapPoint(32.1, 34.8))
        survey.log(Result.WEAK, nothing)
        app.settle()
        val before = app.store.load()
        survey.delete(survey.history.last())
        app.settle()
        assertEquals(listOf(Result.WEAK), app.store.load().map { it.result })
        survey.undo(requireNotNull(survey.notice?.undo))
        app.settle()
        assertEquals(before, app.store.load())
        assertEquals(before.reversed(), survey.history)
    }

    @Test fun aSpotPickedOnTheMapNeedsNoGps() {
        val survey = opened(canPin = false)
        survey.log(Result.MEDIUM, nothing, mapPoint(32.1, 34.8))
        app.settle()
        assertTrue(requireNotNull(app.store.load().single().fix).pickedOnMap)
        assertEquals(R.string.pinned, survey.notice?.message)
    }

    @Test fun anEndedSurveyTakesNoChecksUntilTheNextOneStarts() {
        val survey = opened(canPin = false)
        survey.log(Result.GOOD, nothing)
        app.settle()
        survey.endSurvey()
        survey.log(Result.GOOD, nothing)
        app.settle()
        assertEquals(1, app.store.load().size)
        assertTrue(
            app.survey().also {
                it.start(null, 1)
                app.settle()
            }.surveyStopped,
        )
        survey.startSurvey()
        survey.log(Result.GOOD, nothing)
        app.settle()
        assertEquals(2, app.store.load().map { it.surveyId }.distinct().size)
    }

    @Test fun switchingProjectKeepsAPinOnItsOwnCheck() {
        val survey = opened()
        val first = survey.project
        survey.log(Result.GOOD, nothing)
        survey.createProject("Second place")
        app.settle()
        assertEquals("Second place", survey.project.name)
        app.gps.complete(fix)
        app.settle()
        assertTrue(survey.history.isEmpty())
        assertTrue(survey.marks.pins.isEmpty())
        assertEquals(fix.latitude, app.store.load(first.id).single().fix?.latitude)
    }
}
