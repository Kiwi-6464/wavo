package app.geluidsbibliotheek.domain

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Finds silence at the end of a sound. Pure Kotlin over mono 16-bit samples, so it can be unit-tested on the JVM.
 */
object SilenceDetector {
    /** Length of one analysis window. */
    const val WINDOW_MS = 20

    /** A short tail is kept after the last loud window so the cut does not sound abrupt. */
    const val TAIL_PADDING_MS = 50L

    /**
     * Returns the position in ms where the trailing silence starts, or null when there is nothing to remove:
     * the sound has no silent tail, or the whole sound is silent (we never trim everything away).
     */
    fun trailingSilenceStartMs(samples: ShortArray, sampleRate: Int, thresholdDbfs: Float): Long? {
        if (samples.isEmpty() || sampleRate <= 0) return null
        val windowSamples = (sampleRate * WINDOW_MS / 1000).coerceAtLeast(1)
        val windowCount = (samples.size + windowSamples - 1) / windowSamples

        var lastLoudWindow = -1
        for (window in 0 until windowCount) {
            if (windowDbfs(samples, window * windowSamples, windowSamples) > thresholdDbfs) {
                lastLoudWindow = window
            }
        }
        if (lastLoudWindow < 0) return null

        val durationMs = samples.size * 1000L / sampleRate
        val loudEndMs = (lastLoudWindow + 1).toLong() * WINDOW_MS
        if (loudEndMs >= durationMs) return null
        return (loudEndMs + TAIL_PADDING_MS).coerceAtMost(durationMs)
    }

    /** Loudness of one window in dBFS (full scale = 0 dB). Digital silence returns -200. */
    fun windowDbfs(samples: ShortArray, from: Int, length: Int): Float {
        val to = minOf(samples.size, from + length)
        val count = (to - from).coerceAtLeast(1)
        var sumOfSquares = 0.0
        for (i in from until to) {
            val value = samples[i].toDouble()
            sumOfSquares += value * value
        }
        val rms = sqrt(sumOfSquares / count)
        return if (rms <= 0.0) -200f else (20 * log10(rms / 32768.0)).toFloat()
    }
}
