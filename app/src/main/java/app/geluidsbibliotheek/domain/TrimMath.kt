package app.geluidsbibliotheek.domain

/**
 * Trim calculations for the start and end handles. Positions are milliseconds in the original file.
 * The original file is never changed; only these numbers are stored.
 */
object TrimMath {
    /** The shortest sound (after trimming) that is still allowed. */
    const val MIN_LENGTH_MS = 100L

    /**
     * Makes a stored trim range valid: inside the file and at least [MIN_LENGTH_MS] long.
     * If the range is not valid, the full file is returned.
     */
    fun normalize(startMs: Long, endMs: Long, durationMs: Long): Pair<Long, Long> {
        val duration = durationMs.coerceAtLeast(0L)
        val start = startMs.coerceIn(0L, duration)
        val end = endMs.coerceIn(0L, duration)
        return if (end - start >= MIN_LENGTH_MS) start to end else 0L to duration
    }

    /** Start handle may move up to the end handle, minus the minimum length. */
    fun clampStart(startMs: Long, endMs: Long): Long =
        startMs.coerceIn(0L, (endMs - MIN_LENGTH_MS).coerceAtLeast(0L))

    /** End handle may move down to the start handle, plus the minimum length, and never past the file. */
    fun clampEnd(endMs: Long, startMs: Long, durationMs: Long): Long {
        val lowest = (startMs + MIN_LENGTH_MS).coerceAtMost(durationMs)
        return endMs.coerceIn(lowest, durationMs)
    }

    /** Converts a position on the waveform (0.0 to 1.0) to milliseconds. */
    fun fractionToMs(fraction: Float, durationMs: Long): Long =
        (fraction.coerceIn(0f, 1f) * durationMs).toLong()
}
