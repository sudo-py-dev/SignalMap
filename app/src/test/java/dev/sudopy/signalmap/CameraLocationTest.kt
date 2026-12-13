package dev.sudopy.signalmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraLocationTest {
    private val now = 100_000L
    private val fix = GpsFix(32.1, 34.7, 8f, now)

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
        assertNull(pendingCameraFix(true, firstFix.copy(accuracyM = 135f), now + 8_000))
        assertEquals(RecenterState.Ready, recenterState(pendingCameraFix(true, firstFix, now + 8_000), north))
        assertNull(pendingCameraFix(false, firstFix, now + 8_000))
    }
}
