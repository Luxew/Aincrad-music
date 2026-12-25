package com.stash.core.common.source

import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One outside source's pace and its automatic cut-off. Every request to that source, from anywhere in the app, goes
 * through the same gate, so the limits hold for the app as a whole.
 *
 * - **Pace.** Requests start at least [minIntervalMs] apart, one waiting for the next in order.
 * - **Cut-off.** After [failuresToPause] failures in a row nothing is sent for [firstPauseMs]. The request after a pause
 *   is the test: if it fails too, the next pause is twice as long, up to [maxPauseMs]; an answer ends it all. A source
 *   that says "too many requests" is left alone at once, for as long as it asks when it says how long.
 *
 * What counts as a failure is the caller's to say: a phone without network is not the source failing.
 *
 * [now] only has to move forward: the wall clock can be set back, which would leave requests waiting for hours.
 */
class SourceGate(
    val name: String,
    private val minIntervalMs: Long,
    private val failuresToPause: Int = 3,
    private val firstPauseMs: Long = FIRST_PAUSE_MS,
    private val maxPauseMs: Long = MAX_PAUSE_MS,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val pace = Mutex()
    private var lastStart: Long? = null

    /** The cut-off's state, guarded by this object. */
    private var failures = 0
    private var pauses = 0
    private var pausedUntil: Long? = null

    /** How much longer nothing is sent, in milliseconds; 0 when requests go through. */
    @Synchronized
    fun pausedForMs(): Long = pausedUntil?.let { (it - now()).coerceAtLeast(0L) } ?: 0L

    /** Waits for this request's turn. False, without waiting further, when the source is paused: don't send it. */
    suspend fun turn(): Boolean {
        if (pausedForMs() > 0L) return false
        return pace.withLock {
            val wait = lastStart?.let { it + minIntervalMs - now() } ?: 0L
            if (wait > 0L) delay(wait)
            // The request ahead may have been the one that failed.
            if (pausedForMs() > 0L) return@withLock false
            lastStart = now()
            true
        }
    }

    /** The source answered, whatever it said. */
    @Synchronized
    fun answered() {
        failures = 0
        pauses = 0
        pausedUntil = null
    }

    /** No answer, or a server error. [askedToWaitMs] is what the source asked for, when it did. */
    @Synchronized
    fun failed(askedToWaitMs: Long? = null) {
        failures++
        // After a pause one failure is enough: that request was the test.
        if (askedToWaitMs != null || pauses > 0 || failures >= failuresToPause) pause(askedToWaitMs)
    }

    /** The source said "too many requests": nothing more for now. */
    @Synchronized
    fun refused(askedToWaitMs: Long? = null) = pause(askedToWaitMs)

    private fun pause(askedToWaitMs: Long?) {
        // A request that was already on its way when the pause began doesn't make it longer.
        val stillPaused = pausedForMs() > 0L
        if (stillPaused && askedToWaitMs == null) return
        val backoff = firstPauseMs shl pauses.coerceAtMost(MAX_DOUBLINGS)
        val length = maxOf(askedToWaitMs ?: 0L, backoff).coerceIn(0L, maxPauseMs)
        if (stillPaused && length <= pausedForMs()) return
        pausedUntil = now() + length
        failures = 0
        if (!stillPaused) pauses++
        Log.w(TAG, "$name paused for ${length / 1_000} s")
    }

    companion object {
        private const val TAG = "SourceGate"
        private const val MAX_DOUBLINGS = 10

        const val FIRST_PAUSE_MS = 60_000L
        const val MAX_PAUSE_MS = 30 * 60_000L
    }
}
