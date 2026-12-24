package dev.sudopy.signalmap.location

import dev.sudopy.signalmap.map.close
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val FUSED_HEAD_START_MS = 3_000L
private const val MAX_FUSED_SILENCE_MS = 6_000L
private const val MAP_FIX_TIMEOUT_MS = 12_000L
private const val MAP_FIRST_FIX_TIMEOUT_MS = 45_000L
private const val MAP_RETRY_DELAY_MS = 1_500L
private const val MAX_TRACKING_ACCURACY_M = 30f

private sealed interface PrimaryLocationEvent {
    data class Sample(val value: LocationSample) : PrimaryLocationEvent
    data object End : PrimaryLocationEvent
}

/** Ignore stale/coarse readings for the acquisition deadline; a cached hint never delays direct GPS. */
internal fun acceptedMapLocation(
    primary: Flow<LocationSample>,
    fallback: (() -> Flow<LocationSample>)?,
    now: () -> Long,
    firstWindowMs: Long = FUSED_HEAD_START_MS,
    silenceMs: Long = MAX_FUSED_SILENCE_MS,
): Flow<LocationSample> = flow {
    if (fallback == null) {
        primary.collect { if (usableCameraFix(it.fix, now())) emit(it) }
        return@flow
    }
    coroutineScope {
        val events = Channel<PrimaryLocationEvent>(Channel.BUFFERED)
        val primaryJob = launch {
            primary.collect { events.send(PrimaryLocationEvent.Sample(it)) }
            events.send(PrimaryLocationEvent.End)
        }
        try {
            var deadline = now() + firstWindowMs
            while (true) {
                val remaining = deadline - now()
                if (remaining <= 0L) break
                when (val event = withTimeoutOrNull(remaining) { events.receive() }) {
                    null, PrimaryLocationEvent.End -> break

                    is PrimaryLocationEvent.Sample -> {
                        val sample = event.value
                        if (usableCameraFix(sample.fix, now())) {
                            if (!sample.cached && sample.fix.accuracyM <= MAX_TRACKING_ACCURACY_M) {
                                deadline = now() + silenceMs
                            }
                            emit(sample)
                        }
                    }
                }
            }
        } finally {
            // Once it stalls, prefer a single direct GPS listener rather than keeping both running.
            primaryJob.cancel()
        }
    }
    fallback().collect { if (usableCameraFix(it.fix, now())) emit(it) }
}

/** Retire a stalled listener and keep trying while the foreground map is collecting. */
internal fun recoveringMapLocation(
    open: () -> Flow<LocationSample>,
    now: () -> Long,
    timeoutMs: Long = MAP_FIX_TIMEOUT_MS,
    retryMs: Long = MAP_RETRY_DELAY_MS,
    firstFixTimeoutMs: Long = MAP_FIRST_FIX_TIMEOUT_MS,
): Flow<LocationSample?> = flow {
    var lastLiveTimestamp = 0L
    while (true) {
        coroutineScope {
            val samples = Channel<LocationSample>(Channel.BUFFERED)
            val listener = launch {
                try {
                    open().collect { samples.send(it) }
                } finally {
                    samples.close()
                }
            }
            try {
                var deadline = now() + firstFixTimeoutMs
                while (true) {
                    val remaining = deadline - now()
                    if (remaining <= 0L) break
                    val sample = withTimeoutOrNull(remaining) { samples.receiveCatching().getOrNull() } ?: break
                    if (!usableCameraFix(sample.fix, now()) || sample.fix.elapsedMs <= lastLiveTimestamp) continue
                    if (!sample.cached) {
                        lastLiveTimestamp = sample.fix.elapsedMs
                        if (sample.fix.accuracyM <= MAX_TRACKING_ACCURACY_M) deadline = now() + timeoutMs
                    }
                    emit(sample)
                }
            } finally {
                listener.cancel()
            }
        }
        emit(null)
        delay(retryMs)
    }
}
