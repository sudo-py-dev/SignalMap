package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.offline.PublishedMapRegions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreetMapPagesTest {
    @Test fun distantPointGroupsGetTightPagesWithoutTheLandInBetween() {
        val rows = listOf(row(1, 32.0752, 34.771), row(2, 32.0753, 34.772), row(3, 32.0751, 35.05))
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), plan.pages.map { page -> page.rows.map { it.id } })
        val (west, east) = plan.pages
        assertTrue(west.viewport.east < east.viewport.west)
        assertTrue(west.viewport.east - west.viewport.west < 0.002)
        assertTrue(east.viewport.east - east.viewport.west < 0.002)
        assertEquals(3, plan.mapped)
        assertEquals(0, plan.unmapped)
    }

    @Test fun aDenseSurveyFitsOneFullBleedPageAndAssignsEveryCheckExactlyOnce() {
        // The full pixel budget is map now, so this 6.8 x 6.2 km survey is one image.
        val rows = List(200) { row(it.toLong(), 32.070 + (it % 8) * 0.008, 34.77 + (it / 8) * 0.003) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(1, plan.pages.size)
        assertEquals(rows.map { it.id }, plan.pages.flatMap { it.rows }.map { it.id }.sorted())
    }

    @Test fun aWiderSurveySplitsIntoPagesThatKeepTheZoomFloor() {
        val rows = List(200) { row(it.toLong(), 32.070 + (it % 8) * 0.012, 34.77 + (it / 8) * 0.004) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertTrue(plan.pages.size in 2..4)
        assertEquals(rows.map { it.id }, plan.pages.flatMap { it.rows }.map { it.id }.sorted())
        for (page in plan.pages) {
            assertTrue(page.rows.isNotEmpty())
            assertTrue(page.rows.size <= 500)
            // Street names never shrink: every page stays at or above the zoom floor.
            assertTrue(streetMapUnitsPerDegree(page.viewport) >= 15114.0 * 0.99)
            val size = page.imageSize()
            assertTrue(size.width <= 4608 && size.height <= 4608)
            assertTrue(size.width.toLong() * size.height <= 3240L * 3600L)
            val aspect = size.width.toDouble() / size.height
            assertTrue(aspect in 0.39..2.51)
        }
    }

    @Test fun anElongatedSurveyGetsAWidePageInsteadOfSquareCrops() {
        // 112 checks over roughly 8 x 2 km: one wide image, aspect clamped at 2.5.
        val rows = List(112) { row(it.toLong(), 32.84 + (it / 28) * 0.006, 35.42 + (it % 28) * 0.00317) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(1, plan.pages.size)
        val size = plan.pages.single().imageSize()
        assertEquals(4608, size.width)
        assertTrue(size.width.toDouble() / size.height in 2.49..2.51)
    }

    @Test fun aTallSurveyGetsATallPageInsteadOfSquareCrops() {
        // 112 checks over roughly 2 x 8 km: one tall image, aspect clamped at 0.4.
        val rows = List(112) { row(it.toLong(), 32.84 + (it / 4) * 0.00267, 35.42 + (it % 4) * 0.0071) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(1, plan.pages.size)
        val size = plan.pages.single().imageSize()
        assertEquals(4608, size.height)
        assertTrue(size.width.toDouble() / size.height in 0.39..0.41)
    }

    @Test fun coincidentDotsAndPageEdgesKeepAMarginAndUnlocatedChecksAreCounted() {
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

    @Test fun installedMapPriorityIsStableAndUncoveredOccupiedPagesAreNotDropped() {
        val coast = PublishedMapRegions.first { it.id == "israel-coast" }
        val north = PublishedMapRegions.first { it.id == "israel-north" }
        val plan = streetMapPlan(listOf(row(1, 32.4, 34.9), row(2, 32.4, 34.71), row(3, 45.0, 9.0)), listOf(north, coast))
        val byId = plan.pages.flatMap { page -> page.rows.map { it.id to page } }.toMap()
        assertEquals(north, byId.getValue(1L).region)
        assertEquals(coast, byId.getValue(2L).region)
        assertNull(byId.getValue(3L).region)
        assertEquals(3, plan.mapped)
    }

    @Test fun aSparseSurveyIsNotRejectedBecauseItSpansARegion() {
        // Checks ~0.94 km apart fill each page to the span cap instead of halving.
        val rows = List(401) { row(it.toLong(), 32.0, 20.0 + it * 0.01) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertTrue(plan.pages.size in 38..45)
        assertEquals(rows.map { it.id }, plan.pages.flatMap { it.rows }.map { it.id }.sorted())
    }

    @Test fun aVillageScaleSurveyFitsOnOnePageLikeTheLiveMap() {
        // 35 checks spread over roughly 1.1 km x 0.8 km: one page, like the map screenshot.
        val rows = List(35) { row(it.toLong(), 32.84 + (it / 7) * 0.0018, 35.42 + (it % 7) * 0.002) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(1, plan.pages.size)
        assertEquals(35, plan.pages.single().rows.size)
    }

    @Test fun aFullSurveyOf112ChecksFitsOnOnePage() {
        // 112 checks over roughly 4 km x 3 km: the minimum is one image.
        val rows = List(112) { row(it.toLong(), 32.84 + (it / 14) * 0.0038, 35.42 + (it % 14) * 0.0032) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(1, plan.pages.size)
        assertEquals(112, plan.pages.single().rows.size)
    }

    @Test fun twoVillagesSixKilometresApartFitOnOnePage() {
        // Minimum images: the land between them is map, not a white frame, so
        // both villages share one full-bleed page at the same street-name size.
        val west = List(56) { row(it.toLong(), 32.84 + (it / 8) * 0.0018, 35.39 + (it % 8) * 0.002) }
        val east = List(56) { row(100L + it, 32.84 + (it / 8) * 0.0018, 35.455 + (it % 8) * 0.002) }
        val plan = streetMapPlan(west + east, PublishedMapRegions)
        assertEquals(1, plan.pages.size)
        assertEquals(112, plan.pages.single().rows.size)
        assertTrue(streetMapUnitsPerDegree(plan.pages.single().viewport) >= 15114.0 * 0.99)
    }

    @Test fun manyChecksAtOneFixStayOnOnePage() {
        val rows = List(60) { row(it.toLong(), 32.84, 35.42) }
        val plan = streetMapPlan(rows, PublishedMapRegions)
        assertEquals(1, plan.pages.size)
        assertEquals(60, plan.mapped)
    }

    @Test fun numberedFilesSortCorrectlyBeyondNinePages() {
        assertEquals("SignalMap-street-map-01.png", streetMapPageFilename(1, 12))
        assertEquals("SignalMap-street-map-12.png", streetMapPageFilename(12, 12))
        assertEquals("SignalMap-street-map-001.png", streetMapPageFilename(1, 104))
    }

    private fun row(id: Long, lat: Double, lon: Double) = Check(id, 1, Result.WEAK, 0, mapPoint(lat, lon))
}
