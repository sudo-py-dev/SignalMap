package dev.sudopy.signalmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreetMapPagesTest {
    @Test fun tilesTheEntireWidthIncludingTheEmptyAreaBetweenGroups() {
        val rows = listOf(row(1, 32.075, 34.771), row(2, 32.0752, 34.772), row(3, 32.0751, 34.7875))
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(listOf(listOf(1L, 2L), emptyList(), listOf(3L)), plan.pages.map { page -> page.rows.map { it.id } })
        for ((west, east) in plan.pages.zipWithNext()) {
            assertEquals(west.core.east, east.core.west, 0.0)
            assertTrue(west.viewport.east > east.core.west)
            assertTrue(east.viewport.west < west.core.east)
        }
        assertEquals(3, plan.mapped)
        assertEquals(0, plan.unmapped)
    }

    @Test fun rowsOfPagesTouchAndReusedEdgeMarginsOverlap() {
        val plan = streetMapPlan(listOf(row(1, 32.070, 34.77), row(2, 32.079, 34.77)), emptyList())
        assertTrue(plan.pages.size >= 2)
        for ((north, south) in plan.pages.zipWithNext()) {
            assertEquals(north.core.south, south.core.north, 0.0)
            assertTrue(north.viewport.south < south.core.north)
            assertTrue(south.viewport.north > north.core.south)
        }
    }

    @Test fun boundaryAndCoincidentDotsAppearExactlyOnceWithRoomAtTheEdges() {
        val rows = listOf(
            row(1, 32.076, 34.769),
            row(2, 32.076, 34.775),
            row(3, 32.076, 34.775),
            row(4, 32.076, 34.781),
            row(5, 90.1, 0.0),
            row(6, Double.NaN, 0.0),
        )
        val plan = streetMapPlan(rows, emptyList())
        assertEquals(listOf(1L, 2L, 3L, 4L), plan.pages.flatMap { it.rows }.map { it.id }.sorted())
        for (page in plan.pages) {
            for (check in page.rows) {
                val fix = requireNotNull(check.fix)
                assertTrue(fix.longitude > page.viewport.west && fix.longitude < page.viewport.east)
                assertTrue(fix.latitude > page.viewport.south && fix.latitude < page.viewport.north)
            }
        }
        assertEquals(2, plan.unmapped)
        assertNull(plan.pages.first().region)
    }

    @Test fun installedMapPriorityIsStableAndUncoveredPagesAreNotDropped() {
        val coast = PublishedMapRegions.first { it.id == "israel-coast" }
        val north = PublishedMapRegions.first { it.id == "israel-north" }
        val plan = streetMapPlan(listOf(row(1, 32.4, 34.9), row(2, 32.4, 34.71)), listOf(north, coast))
        val byId = plan.pages.flatMap { page -> page.rows.map { it.id to page } }.toMap()
        assertEquals(north, byId.getValue(1L).region)
        assertEquals(coast, byId.getValue(2L).region)
        val uncovered = streetMapPlan(listOf(row(3, 45.0, 9.0)), listOf(north, coast))
        assertNull(uncovered.pages.single().region)
        assertEquals(1, uncovered.mapped)
    }

    @Test fun veryWideAreasAreRejectedInsteadOfReturningAnIncompleteSet() {
        val plan = streetMapPlan(listOf(row(1, 32.0, 34.0), row(2, 45.0, 9.0)), PublishedMapRegions)
        assertTrue(plan.areaTooLarge)
        assertTrue(plan.pages.isEmpty())
    }

    @Test fun numberedFilesSortCorrectlyBeyondNinePages() {
        assertEquals("SignalMap-street-map-01.png", streetMapPageFilename(1, 12))
        assertEquals("SignalMap-street-map-12.png", streetMapPageFilename(12, 12))
        assertEquals("SignalMap-street-map-001.png", streetMapPageFilename(1, 104))
    }

    private fun row(id: Long, lat: Double, lon: Double) = Check(id, 1, Result.WEAK, 0, mapPoint(lat, lon))
}
