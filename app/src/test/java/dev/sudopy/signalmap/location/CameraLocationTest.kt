package dev.sudopy.signalmap.location

import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.usableFix
import dev.sudopy.signalmap.map.gyroTurnDegrees
import dev.sudopy.signalmap.offline.OfflineRegionBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraLocationTest {
    private val now = 100_000L
    private val fix = GpsFix(32.1, 34.7, 8f, now)

    @Test fun markerAnimationTakesTheShortWayAcrossHeadingAndLongitudeWrap() {
        assertEquals(4.0, shortestTurnDegrees(358.0, 2.0), 0.01)
        assertEquals(-4.0, shortestTurnDegrees(2.0, 358.0), 0.01)
        assertEquals(-180.0, interpolateLongitude(179.8, -179.8, 0.5f), 0.01)
        assertEquals(900, followAnimationMs(fix, fix.copy(elapsedMs = now + 1_000)))
        assertEquals(180, followAnimationMs(fix, fix.copy(elapsedMs = now + 100)))
    }

    @Test fun walkingCameraRespondsToSmallMovementOnlyWhenTheFixIsPrecise() {
        val precise = fix.copy(accuracyM = 4f)
        val walked = precise.copy(latitude = precise.latitude + 0.000045, elapsedMs = now + 1_000)
        assertTrue(shouldMoveCamera(precise, walked))
        assertFalse(shouldMoveCamera(precise.copy(accuracyM = 25f), walked.copy(accuracyM = 25f)))
    }

    @Test fun gyroOnlyAddsABoundedClockwiseCorrectionAroundGravity() {
        val up = floatArrayOf(0f, 9.81f, 0f)
        val rightTurn = floatArrayOf(0f, -0.5f, 0f)
        assertEquals(2.86f, gyroTurnDegrees(0f, rightTurn, up, 0.1), 0.01f)
        assertEquals(15f, gyroTurnDegrees(14f, rightTurn, up, 0.1), 0.01f)
        assertEquals(0f, gyroTurnDegrees(0f, floatArrayOf(-0.5f, 0f, 0f), up, 0.1), 0.01f)
        assertEquals(0f, gyroTurnDegrees(0f, rightTurn, up, 0.2), 0.01f)
    }

    @Test fun automaticDrivingArrowRequiresFreshAndReliableDrivingCourse() {
        val driving = fix.copy(speedMps = 12f, course = 90f)
        assertEquals(90.0, driving.automaticDrivingHeading(now)!!, 0.01)
        assertNull(driving.copy(speedMps = 2f).automaticDrivingHeading(now))
        assertNull(driving.copy(course = null).automaticDrivingHeading(now))
        assertNull(driving.copy(accuracyM = 40f).automaticDrivingHeading(now))
        assertNull(driving.automaticDrivingHeading(now + DRIVING_MARKER_MAX_AGE_MS))
    }

    @Test fun drivingViewTiltsOnlyWithARegionAndGetsHeadingFromReliableTravel() {
        assertEquals(45.0, drivingViewTilt(enabled = true, hasDetailedMap = true), 0.01)
        assertEquals(0.0, drivingViewTilt(enabled = true, hasDetailedMap = false), 0.01)
        assertEquals(0.0, drivingViewTilt(enabled = false, hasDetailedMap = true), 0.01)
        assertEquals(4.0, headingChangeDegrees(358.0, 2.0), 0.01)
        assertEquals(90.0, travelHeading(null, fix.copy(course = 90f, speedMps = 12f))!!, 0.01)
        assertNull(travelHeading(null, fix.copy(course = 90f, speedMps = 0f)))
        assertNull(travelHeading(null, fix.copy(course = 90f, speedMps = 12f, accuracyM = 120f)))
    }

    @Test fun drivingHeadingAccumulatesBusMovementWithoutProviderBearingAndHoldsAtStops() {
        val start = fix.copy(accuracyM = 40f, speedMps = 12f)
        var tracker = TravelHeadingTracker().advance(start)
        tracker = tracker.advance(start.copy(longitude = start.longitude + 0.0003, elapsedMs = now + 2_000))
        assertNull(tracker.heading)
        tracker = tracker.advance(start.copy(longitude = start.longitude + 0.001, elapsedMs = now + 8_000))
        assertEquals(90.0, tracker.heading!!, 0.05)
        tracker = tracker.advance(start.copy(speedMps = 0f, course = 180f, elapsedMs = now + 9_000))
        assertEquals(90.0, tracker.heading!!, 0.05)
        assertFalse(usableFix(start, now, now))
        assertNull(TravelHeadingTracker().advance(start.copy(accuracyM = 150f)).baseline)
    }

    @Test fun followsDrivingCourseWithoutRotatingAtStops() {
        val driving = fix.copy(speedMps = 5f, course = 4f, latitude = 32.10004, elapsedMs = now + 1000)
        assertTrue(shouldMoveCamera(fix, driving))
        assertEquals(4.0, followBearing(fix, driving, 358.0), 0.01)
        assertEquals(6.0, followBearing(fix, driving, 6.0), 0.01)
        assertEquals(90.0, followBearing(fix, driving.copy(speedMps = 0f), 90.0), 0.01)
        assertEquals(90.0, followBearing(fix, driving.copy(accuracyM = 70f), 90.0), 0.01)
    }

    @Test fun infersCourseOnlyFromRecentSeparatedFixes() {
        val east = fix.copy(longitude = 34.7003, elapsedMs = now + 1500)
        assertEquals(90.0, followBearing(fix, east, 0.0), 0.01)
        assertEquals(0.0, followBearing(fix, east.copy(elapsedMs = now + 9000), 0.0), 0.01)
        assertEquals(0.0, followBearing(fix, east.copy(longitude = 34.70001), 0.0), 0.01)
    }

    @Test fun provisionalLocationDoesNotRelaxSurveyPinRequirements() {
        val cached = fix.copy(accuracyM = 80f, elapsedMs = now - 30_000)
        assertTrue(usableCameraFix(cached, now))
        assertFalse(usableFix(cached, now, now))
        assertFalse(usableCameraFix(cached.copy(elapsedMs = now - 30_001), now))
        assertFalse(usableCameraFix(fix.copy(elapsedMs = now + 1), now))
        assertFalse(usableCameraFix(fix.copy(accuracyM = Float.NaN), now))
        assertFalse(usableCameraFix(fix.copy(pickedOnMap = true), now))
    }

    @Test fun cameraIgnoresJitterAndOutOfOrderSamplesButTracksMovement() {
        assertTrue(shouldMoveCamera(null, fix))
        assertFalse(shouldMoveCamera(fix, fix.copy(latitude = 32.10002, elapsedMs = now + 1)))
        assertFalse(shouldMoveCamera(fix, fix.copy(latitude = 32.101, elapsedMs = now - 1)))
        assertTrue(shouldMoveCamera(fix, fix.copy(latitude = 32.10010, elapsedMs = now + 1)))
    }

    @Test fun nearbyFixesAcrossTheDateLineDoNotMakeTheCameraJump() {
        val east = fix.copy(latitude = 0.0, longitude = 179.99999)
        val west = east.copy(longitude = -179.99999, elapsedMs = now + 1)
        assertFalse(shouldMoveCamera(east, west))
    }

    @Test fun decidesWhyRecenteringMayNotMoveTheMap() {
        val north = OfflineRegionBounds(34.77, 32.36, 35.96, 33.34)
        assertEquals(RecenterState.Waiting, recenterState(null, north))
        assertEquals(RecenterState.OutsideRegion, recenterState(fix, north))
        assertEquals(RecenterState.Ready, recenterState(fix, null))
        assertEquals(RecenterState.Ready, recenterState(fix.copy(latitude = 32.79, longitude = 35.47), north))
    }

    @Test fun oneTapWaitsForAnAcceptedFixEvenAfterSeveralSeconds() {
        val north = OfflineRegionBounds(34.77, 32.36, 35.96, 33.34)
        val firstFix = GpsFix(32.79, 35.53, 8f, now + 8_000)
        assertNull(pendingCameraFix(true, null, now))
        assertNull(pendingCameraFix(true, firstFix.copy(accuracyM = 251f), now + 8_000))
        val approximate = firstFix.copy(accuracyM = 116.1f, elapsedMs = now + 7_000)
        assertEquals(approximate, pendingCameraFix(true, approximate, now + 7_000))
        assertFalse(usableFix(approximate, now + 7_000, now + 7_000))
        assertTrue(shouldMoveCamera(approximate, firstFix))
        assertEquals(RecenterState.Ready, recenterState(pendingCameraFix(true, firstFix, now + 8_000), north))
        assertNull(pendingCameraFix(false, firstFix, now + 8_000))
    }
}
