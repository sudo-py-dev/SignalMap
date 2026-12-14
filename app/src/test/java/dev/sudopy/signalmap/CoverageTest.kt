package dev.sudopy.signalmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverageTest {
    @Test fun tinyClustersDoNotImplyBroadCoverage() {
        val pair = listOf(CoverageSite(1.5f, 0.5f, 1f), CoverageSite(2.5f, 0.5f, 1f))
        val pixels = coveragePixels(40, 1, pair, 100f)
        assertTrue(pixels[1] ushr 24 > 100)
        assertEquals(0, pixels[39])
    }

    @Test fun isolatedAndRepeatedChecksDoNotCreateCoverage() {
        val check = Check(1, 1, Result.GOOD, 0, mapPoint(32.0, 35.0))
        val sites = coverageSites(listOf(check, check.copy(result = Result.NO_CONTACT), check.copy(fix = null))) { 1f to 1f }
        assertEquals(listOf(CoverageSite(1f, 1f, 0.5f)), sites)
        assertTrue(coveragePixels(10, 10, sites, 5f).all { it == 0 })
    }

    @Test fun localResultsBlendAndDistantAreasRemainTransparent() {
        val points = listOf(CoverageSite(5.5f, 0.5f, 0f), CoverageSite(9.5f, 0.5f, 1f))
        val pixels = coveragePixels(16, 1, points, 6f)
        assertEquals(0, pixels.first())
        assertEquals(0, pixels.last())
        assertTrue(pixels[5] ushr 16 and 255 > 200)
        assertTrue(pixels[9] ushr 16 and 255 < 50)
        assertEquals(0xf0ac1d, pixels[7] and 0xffffff)
        assertTrue(coveragePixels(16, 1, points, 2f).all { it == 0 })
    }
}
