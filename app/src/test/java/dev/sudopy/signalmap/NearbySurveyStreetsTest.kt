package dev.sudopy.signalmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbySurveyStreetsTest {
    @Test fun excludesPrintedNamesAndNonStreetsButKeepsRejectedLabels() {
        val printed = street("King Street", 32.0, original = "דרך המלך")
        val secondAnchor = street("King St", 32.002, original = "דרך המלך")
        val local = street("Local Road", 32.0)
        val place = MapName(2, 32.0, 35.0, "Town", "Town")
        val visuallyRepeated = street("Town", 32.0)

        assertEquals(listOf(local), unlabeledSurveyStreetAnchors(listOf(printed, secondAnchor, local, place, visuallyRepeated), listOf(printed, place)))
    }

    @Test fun ranksFromIncludedLocatedChecksAndKeepsOnlyClosestDistinctNames() {
        val checks = listOf(
            Check(1, 1, Result.GOOD, 0, mapPoint(32.0, 35.0)),
            Check(2, 2, Result.WEAK, 0, mapPoint(32.05, 35.0)),
            Check(3, 3, Result.GOOD, 0, null),
        )
        val anchors = listOf(
            street("Middle", 32.0010),
            street("Nearest", 32.0020),
            street("nearest", 32.0002),
            street("Another check", 32.05),
            street("Too far", 32.0030),
        )
        val selected = nearestSurveyStreets(anchors, checks, setOf(Result.GOOD))
        assertEquals(listOf("nearest", "Middle"), selected.map { it.name })
        assertEquals(22.2, selected.first().distanceMeters, 0.5)
        assertEquals(listOf("Another check", "nearest", "Middle"), nearestSurveyStreets(anchors, checks, Result.entries.toSet()).map { it.name })
        assertTrue(nearestSurveyStreets(anchors, checks, setOf(Result.NO_CONTACT)).isEmpty())
    }

    @Test fun breaksDistanceTiesByNameAndLimitsTheFooterToSixRows() {
        val checks = listOf(Check(1, 1, Result.GOOD, 0, mapPoint(32.0, 35.0)))
        val names = listOf("H", "B", "A", "G", "D", "C", "F", "E")
        val ranked = nearestSurveyStreets(names.map { street(it, 32.0) }, checks, Result.entries.toSet())
        assertEquals(listOf("A", "B", "C", "D", "E", "F"), ranked.map { it.name })
    }

    private fun street(name: String, latitude: Double, original: String = name) = MapName(5, latitude, 35.0, name, "$original\t$name")
}
