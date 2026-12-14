package dev.sudopy.signalmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

class RoadMatchingTest {
    private val fix = GpsFix(32.0, 34.0, 6f, 10_000L, speedMps = 12f, course = 0f)

    private fun northbound(longitude: Double) = listOf(Point.fromLngLat(longitude, 31.999), Point.fromLngLat(longitude, 32.001))

    @Test
    fun confirmsAnIsolatedRoadAfterTwoFixesAndReleasesAfterLeaving() {
        val road = northbound(34.00005)
        val first = uniqueRoadProjection(fix, 0.0, sequenceOf(road))
        assertNotNull(first)
        assertEquals(34.00005, requireNotNull(first).point.longitude(), 0.000001)
        val unconfirmed = RoadMatch().advance(fix, first)
        assertFalse(unconfirmed.confirmed)
        assertFalse(unconfirmed.advance(fix, first).confirmed)

        val next = fix.copy(latitude = 32.00005, elapsedMs = 10_500L)
        val confirmed = unconfirmed.advance(next, uniqueRoadProjection(next, 0.0, sequenceOf(road)))
        assertTrue(confirmed.confirmed)
        val offRoad = next.copy(longitude = 34.00018, elapsedMs = 11_000L)
        val released = confirmed.advance(offRoad, uniqueRoadProjection(offRoad, 0.0, sequenceOf(road)))
        assertFalse(released.confirmed)
        assertNull(released.candidate)
    }

    @Test
    fun rejectsNearbyParallelRoadsAndIntersectionsButAcceptsDuplicateGeometry() {
        val road = northbound(34.00003)
        assertNull(uniqueRoadProjection(fix, 0.0, sequenceOf(road, northbound(33.99993))))
        val crossStreet = listOf(Point.fromLngLat(33.999, 32.00004), Point.fromLngLat(34.001, 32.00004))
        assertNull(uniqueRoadProjection(fix, 0.0, sequenceOf(road, crossStreet)))
        assertNotNull(uniqueRoadProjection(fix, 0.0, sequenceOf(road, road.reversed())))
    }

    @Test
    fun rejectsTurnsAwayFromTheRoadAndFixesPastItsEnd() {
        val road = northbound(34.0)
        assertNull(uniqueRoadProjection(fix, 55.0, sequenceOf(road)))
        val pastEnd = fix.copy(latitude = 32.00103)
        assertNull(uniqueRoadProjection(pastEnd, 0.0, sequenceOf(road)))
    }

    @Test
    fun onlyMatchesRecentAccurateFixesWithDrivingSpeedAndCourse() {
        assertEquals(0.0, fix.roadMatchCourse(10_100L)!!, 0.01)
        assertNull(fix.copy(speedMps = 1f).roadMatchCourse(10_100L))
        assertNull(fix.copy(accuracyM = 20f).roadMatchCourse(10_100L))
        assertNull(fix.copy(course = null).roadMatchCourse(10_100L))
        assertNull(fix.roadMatchCourse(12_000L))
    }
}
