package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.map.MapName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeakAreaPlaceNamesTest {
    private val center = StreetPoint(32.0, 35.0)

    @Test fun closestNamedCenterlineBeatsFurtherRoadAndSkipsUnnamedSegment() {
        val roads = SurveyRoadIndex(mapOf(1L to SurveyRoadName("Nearest Street"), 2L to SurveyRoadName("Further Street")))
        roads.add(segment(0, 32.0))
        roads.add(segment(1, 32.0002))
        roads.add(segment(2, 32.0004))
        assertEquals("Nearest Street", roads.nearestWeakAreaStreet(center))
    }

    @Test fun distantOrUnnamedStreetDoesNotProduceLabel() {
        val roads = SurveyRoadIndex(mapOf(1L to SurveyRoadName("Distant Street")))
        roads.add(segment(0, 32.0))
        roads.add(segment(1, 32.002))
        assertNull(roads.nearestWeakAreaStreet(center))
    }

    @Test fun cityFallbackUsesClosestCityOrTownRatherThanRoadOrNeighborhood() {
        val names = listOf(
            MapName(4, 32.0, 35.0, "Road anchor", ""),
            MapName(3, 32.0, 35.0, "Neighborhood", ""),
            MapName(0, 32.02, 35.0, "Further City", ""),
            MapName(1, 32.01, 35.0, "Closer Town", ""),
        )
        assertEquals("Closer Town", nearestWeakAreaCity(center, names))
        assertNull(nearestWeakAreaCity(StreetPoint(33.0, 35.0), names))
    }

    @Test fun plainPlotCenterFollowsTheWeakChecksAcrossTheDateLine() {
        val first = Check(1, 1, Result.WEAK, 0, mapPoint(30.0, 179.5))
        val second = Check(2, 1, Result.NO_CONTACT, 0, mapPoint(32.0, -179.5))
        val area = WeakArea(0f, 0f, 0f, listOf(first, second))
        assertEquals(StreetPoint(31.0, -180.0), area.checkCenter())
    }

    private fun segment(id: Long, lat: Double) = StreetSegment(id, StreetPoint(lat, 34.997), StreetPoint(lat, 35.003))
}
