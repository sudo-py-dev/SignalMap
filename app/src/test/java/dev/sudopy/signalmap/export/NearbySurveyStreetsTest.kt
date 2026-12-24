package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbySurveyStreetsTest {
    @Test fun smallAndLargeCirclesChooseOneOrTwoByCenterDistance() {
        val roads = roads(1L to "First", 2L to "Second", 3L to "Third")
        roads.add(horizontal(1, 32.0001))
        roads.add(horizontal(2, 32.0004))
        roads.add(horizontal(3, 32.0008))
        val weak = listOf(check(1, 32.0001), check(2, 32.0004), check(3, 32.0008))
        val small = SurveyStreetCircle(1, point(32.0), 70.0, weak)
        val large = small.copy(radiusMeters = 100.0)
        assertEquals(listOf("First"), streetsAtWeakCircles(listOf(small), weak, roads, emptySet()).map { it.name })
        assertEquals(listOf("First", "Second"), streetsAtWeakCircles(listOf(large), weak, roads, emptySet()).map { it.name })
    }

    @Test fun excludesGoodStreetEvenIfItsGoodCheckIsOffTheImageAndDoesNotListUnknowns() {
        val roads = roads(1L to "Mixed", 2L to "Low", 3L to "Unknown")
        roads.add(horizontal(1, 32.0001))
        roads.add(horizontal(2, 32.0004))
        roads.add(horizontal(3, 32.0008))
        val weak = listOf(check(1, 32.0001), check(2, 32.0004))
        val hiddenGood = check(3, 32.0001, result = Result.GOOD, longitude = 35.002)
        val medium = check(4, 32.0008, result = Result.MEDIUM)
        val circle = SurveyStreetCircle(1, point(32.0), 110.0, weak)
        val selected = streetsAtWeakCircles(listOf(circle), weak + listOf(hiddenGood, medium), roads, emptySet())
        assertEquals(listOf("Low"), selected.map { it.name })
        assertEquals(44.5, selected.first().distanceMeters, 0.5)
        assertTrue(streetsAtWeakCircles(listOf(circle), weak + hiddenGood, roads, setOf("low")).isEmpty())
    }

    @Test fun junctionWithAnUnnamedCompetitorIsNotAConfidentMatch() {
        val roads = roads(1L to "Named")
        roads.add(horizontal(1, 32.0))
        roads.add(StreetSegment(-2, point(31.998), point(32.002)))
        val atJunction = listOf(check(1, 32.0), check(2, 32.0, longitude = 35.00001))
        val circle = SurveyStreetCircle(1, point(32.0), 40.0, atJunction)
        assertTrue(streetsAtWeakCircles(listOf(circle), atJunction, roads, emptySet()).isEmpty())
    }

    @Test fun uncertainGoodReadingAtCrossingSuppressesBothPlausibleStreets() {
        val roads = roads(1L to "Horizontal", 2L to "Vertical")
        roads.add(horizontal(1, 32.0))
        roads.add(StreetSegment(2, point(31.998), point(32.002)))
        val weak = listOf(check(1, 32.0, longitude = 35.0003), check(2, 32.0003))
        val good = check(3, 32.0, result = Result.GOOD)
        val circle = SurveyStreetCircle(1, point(32.0), 90.0, weak)
        assertEquals(2, streetsAtWeakCircles(listOf(circle), weak, roads, emptySet()).size)
        assertTrue(streetsAtWeakCircles(listOf(circle), weak + good, roads, emptySet()).isEmpty())
    }

    private fun roads(vararg names: Pair<Long, String>) = SurveyRoadIndex(names.toMap().mapValues { SurveyRoadName(it.value) })

    private fun horizontal(id: Long, latitude: Double) = StreetSegment(id, point(latitude, 34.997), point(latitude, 35.003))

    private fun point(latitude: Double, longitude: Double = 35.0) = StreetPoint(latitude, longitude)

    private fun check(id: Long, latitude: Double, result: Result = Result.WEAK, longitude: Double = 35.0) = Check(id, id, result, 0, GpsFix(latitude, longitude, 8f, 0))
}
