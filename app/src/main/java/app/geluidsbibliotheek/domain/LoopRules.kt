package app.geluidsbibliotheek.domain

/**
 * Rules for loop playback. The player repeats the trimmed range itself; these rules cover
 * the optional pause between repeats and checks that a loop range is usable.
 */
object LoopRules {
    /** Longest pause allowed between two repeats. */
    const val MAX_PAUSE_MS = 10_000L

    fun clampPause(requestedMs: Long): Long = requestedMs.coerceIn(0L, MAX_PAUSE_MS)

    fun hasPause(pauseMs: Long): Boolean = clampPause(pauseMs) > 0L

    /** Length of one pass through the loop, without the pause. */
    fun passLengthMs(startMs: Long, endMs: Long): Long = (endMs - startMs).coerceAtLeast(0L)

    /** A loop range is usable when it lies inside the file and is not shorter than the minimum. */
    fun isValidRange(startMs: Long, endMs: Long, durationMs: Long): Boolean =
        startMs >= 0L && endMs <= durationMs && passLengthMs(startMs, endMs) >= TrimMath.MIN_LENGTH_MS
}
