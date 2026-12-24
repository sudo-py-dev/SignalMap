package dev.sudopy.signalmap.location

import dev.sudopy.signalmap.data.GpsFix
import org.junit.Assert.assertEquals
import org.junit.Test

/** Both ways of finding the driving direction from two GPS points must agree, in every direction. */
class TravelHeadingTest {
    private val start = GpsFix(32.1, 34.7, 5f, 100_000L)

    private fun assertDirection(expected: Double, from: GpsFix, latitude: Double, longitude: Double) {
        val next = from.copy(latitude = latitude, longitude = longitude, elapsedMs = from.elapsedMs + 5_000)
        assertEquals(expected, travelHeading(from, next)!!, 1e-6)
        assertEquals(expected, TravelHeadingTracker().advance(from).advance(next).heading!!, 1e-6)
    }

    @Test fun twoPointsGiveTheDirectionOfTravelInEveryQuarter() {
        assertDirection(0.0, start, 32.101, 34.7)
        assertDirection(40.26824614293287, start, 32.101, 34.701)
        assertDirection(180.0, start, 32.099, 34.7)
        assertDirection(270.00026569934937, start, 32.1, 34.699)
        assertDirection(319.73175385686636, start, 32.101, 34.699)
    }

    @Test fun directionStaysEastAcrossTheDateLine() {
        assertDirection(90.0, start.copy(latitude = 0.0, longitude = 179.9995), 0.0, -179.9995)
    }
}
