package dev.sudopy.signalmap.location

import dev.sudopy.signalmap.data.GpsFix
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLocationAcquisitionTest {
    private val now = 100_000L
    private val fused = LocationSample(GpsFix(32.79, 35.53, 25f, now - 100), cached = false)
    private val gps = fused.copy(fix = fused.fix.copy(accuracyM = 10f, elapsedMs = now))

    @Test fun silentFusedFallsBackAndClosesItsListener() = runBlocking {
        var closed = false
        val silent = flow<LocationSample> {
            try {
                awaitCancellation()
            } finally {
                closed = true
            }
        }
        val result = withTimeout(2_000L) {
            acceptedMapLocation(silent, {
                assertTrue(closed)
                flowOf(gps)
            }, { now }, firstWindowMs = 30L).first()
        }
        assertEquals(gps, result)
    }

    @Test fun staleAndCoarseFusedReadingsDoNotPreventDirectGps() = runBlocking {
        val primary = flow {
            emit(fused.copy(fix = fused.fix.copy(elapsedMs = now - 30_001L)))
            emit(fused.copy(fix = fused.fix.copy(accuracyM = 251f)))
            awaitCancellation()
        }
        val result = withTimeout(2_000L) {
            acceptedMapLocation(primary, { flowOf(gps) }, { now }, firstWindowMs = 30L).first()
        }
        assertEquals(gps, result)
    }

    @Test fun closedFusedFallsBackImmediately() = runBlocking {
        val result = withTimeout(2_000L) {
            acceptedMapLocation(emptyFlow(), { flowOf(gps) }, { now }).first()
        }
        assertEquals(gps, result)
    }

    @Test fun coarseFusedHintsDoNotExtendTheHeadStart() = runBlocking {
        var elapsed = now
        val coarse = fused.copy(fix = fused.fix.copy(accuracyM = 121f))
        val primary = flow {
            emit(coarse)
            awaitCancellation()
        }
        val readings = withTimeout(1_000L) {
            acceptedMapLocation(primary, { flowOf(gps) }, { elapsed }, firstWindowMs = 30L)
                .onEach { if (it == coarse) elapsed += 30L }
                .take(2)
                .toList()
        }
        assertEquals(listOf(coarse, gps), readings)
    }

    @Test fun cachedHintDoesNotBlockFallbackButFreshFusedDoesNotStartGpsImmediately() = runBlocking {
        val cached = fused.copy(cached = true)
        val readings = withTimeout(2_000L) {
            acceptedMapLocation(flowOf(cached), { flowOf(gps) }, { now }).take(2).toList()
        }
        assertEquals(listOf(cached, gps), readings)
        var startedGps = false
        val first = acceptedMapLocation(flowOf(fused), {
            startedGps = true
            flowOf(gps)
        }, { now }).first()
        assertEquals(fused, first)
        assertFalse(startedGps)
    }

    @Test fun aStalledMapListenerRestartsAndSkipsTheOldCachedFix() = runBlocking {
        var subscriptions = 0
        var firstListenerClosed = false
        val recovered = withTimeout(2_000L) {
            recoveringMapLocation(
                open = {
                    when (++subscriptions) {
                        1 -> flow {
                            try {
                                emit(fused)
                                awaitCancellation()
                            } finally {
                                firstListenerClosed = true
                            }
                        }

                        else -> {
                            assertTrue(firstListenerClosed)
                            flowOf(fused.copy(cached = true), gps)
                        }
                    }
                },
                now = { now },
                timeoutMs = 30L,
                retryMs = 1L,
            ).take(3).toList()
        }
        assertEquals(listOf(fused, null, gps), recovered)
    }

    @Test fun initialAcquisitionGivesDirectGpsLongerThanTheTrackingWatchdog() = runBlocking {
        var subscriptions = 0
        val coarse = fused.copy(fix = fused.fix.copy(accuracyM = 121f))
        val readings = withTimeout(2_000L) {
            recoveringMapLocation(
                open = {
                    subscriptions++
                    flow {
                        emit(coarse)
                        delay(80L)
                        emit(gps)
                        awaitCancellation()
                    }
                },
                now = { now },
                timeoutMs = 20L,
                firstFixTimeoutMs = 1_000L,
            ).take(3).toList()
        }
        assertEquals(listOf(coarse, gps, null), readings)
        assertEquals(1, subscriptions)
    }
}
