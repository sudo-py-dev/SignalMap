package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalAnalysisTest {
    private fun placed(x: Float, y: Float, result: Result, at: Long = 0, picked: Boolean = false) = PlacedCheck(x, y, Check(at, 1, result, at, GpsFix(0.0, 0.0, 5f, 0, pickedOnMap = picked)))

    @Test
    fun coverageFollowsNearbyChecksAndStaysBlankFarAway() {
        val points = listOf(placed(5f, 5f, Result.GOOD), placed(95f, 5f, Result.NO_CONTACT))
        val grid = coverageGrid(points, width = 100f, height = 100f, cell = 10f, radius = 30f)
        assertEquals(10, grid.columns)
        assertEquals(Result.GOOD.score, grid.score[0], 0.01f)
        assertEquals(1f, grid.strength[0], 0f)
        assertEquals(Result.NO_CONTACT.score, grid.score[9], 0.01f)
        // The bottom corner is far from every check: nothing is guessed there.
        assertEquals(0f, grid.strength[grid.strength.size - 1], 0f)
    }

    @Test
    fun routeKeepsOrderAndBreaksOnPausesJumpsAndPickedSpots() {
        val points = listOf(
            placed(20f, 0f, Result.WEAK, at = 2_000),
            placed(0f, 0f, Result.GOOD, at = 1_000),
            placed(25f, 0f, Result.GOOD, at = 3_000, picked = true),
            placed(30f, 0f, Result.GOOD, at = 4_000),
            placed(40f, 0f, Result.GOOD, at = 900_000),
            placed(500f, 0f, Result.GOOD, at = 901_000),
        )
        val route = routeSegments(points, maxGapMs = 60_000, maxJump = 100f)
        assertEquals(2, route.size)
        assertEquals(1_000L, route[0].from.check.checkedAtMs)
        assertEquals(Result.WEAK, route[0].result)
        assertEquals(Result.WEAK, route[1].result)
    }

    @Test
    fun weakAreasNeedSeveralNearbyWeakChecks() {
        val points = listOf(
            placed(0f, 0f, Result.WEAK),
            placed(10f, 0f, Result.NO_CONTACT),
            placed(20f, 0f, Result.WEAK),
            placed(15f, 5f, Result.GOOD),
            placed(200f, 200f, Result.WEAK),
        )
        val areas = weakAreas(points, link = 15f, padding = 4f)
        assertEquals(1, areas.size)
        assertEquals(3, areas[0].count)
        assertEquals(10f, areas[0].x, 0.01f)
        assertEquals(14f, areas[0].radius, 0.01f)
    }

    @Test
    fun influenceRadiusScalesWithSpacingWithinBounds() {
        val dense = (0 until 10).map { placed(it * 5f, 0f, Result.GOOD) }
        assertEquals(15f, influenceRadius(dense, min = 10f, max = 100f), 0.01f)
        assertEquals(20f, influenceRadius(dense, min = 20f, max = 100f), 0.01f)
        val sparse = (0 until 3).map { placed(it * 200f, 0f, Result.GOOD) }
        assertTrue(influenceRadius(sparse, min = 10f, max = 100f) == 100f)
    }
}
