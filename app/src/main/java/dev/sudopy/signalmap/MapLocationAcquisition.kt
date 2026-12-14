package dev.sudopy.signalmap

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val FUSED_HEAD_START_MS = 3_000L
private const val MAX_FUSED_SILENCE_MS = 6_000L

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
                            if (!sample.cached) deadline = now() + silenceMs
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
