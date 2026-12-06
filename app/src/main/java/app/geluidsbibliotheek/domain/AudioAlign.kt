package app.geluidsbibliotheek.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Finds where a clip sits inside a full song. Both are turned into onset curves (where the sound gets
 * louder, per 25 ms) in three bands, bass, mids and highs, which a different encode, volume or an
 * added intro do not change. The clip is slid along the song; the average Pearson correlation of the
 * bands is the score. Only a clear, unique peak counts ([Match.clear]).
 */
object AudioAlign {
    const val HOP_MS = 25
    private const val UNIQUE_FRAMES = 40 // another peak must be over 1 s away to count as a rival
    private const val MAX_CLIP_FRAMES = 2_400 // 60 s of clip is plenty

    data class Match(val offsetMs: Long, val score: Double, val margin: Double) {
        /** A clear, unique peak; anything else is safer left to the person. */
        val clear: Boolean get() = score >= MIN_SCORE && margin >= MIN_MARGIN
    }

    private const val MIN_SCORE = 0.4
    private const val MIN_MARGIN = 0.08

    /** Onset curves for the bass (<200 Hz), mid (200-2000 Hz) and high (>2000 Hz) band. */
    fun features(samples: ShortArray, sampleRate: Int): Array<FloatArray> {
        val hop = (sampleRate * HOP_MS / 1000).coerceAtLeast(1)
        val frames = samples.size / hop
        val aLow = exp(-2 * PI * 200 / sampleRate)
        val aMid = exp(-2 * PI * 2000 / sampleRate)
        var low = 0.0
        var lowMid = 0.0
        val energy = Array(3) { DoubleArray(frames) }
        for (i in 0 until frames) {
            var eL = 0.0
            var eM = 0.0
            var eH = 0.0
            for (j in i * hop until (i + 1) * hop) {
                val x = samples[j].toDouble()
                low = (1 - aLow) * x + aLow * low
                lowMid = (1 - aMid) * x + aMid * lowMid
                val mid = lowMid - low
                val high = x - lowMid
                eL += low * low
                eM += mid * mid
                eH += high * high
            }
            energy[0][i] = ln(1.0 + eL / hop)
            energy[1][i] = ln(1.0 + eM / hop)
            energy[2][i] = ln(1.0 + eH / hop)
        }
        // Onset = rise in loudness since the previous frame, smoothed over two frames.
        return Array(3) { b ->
            val e = energy[b]
            FloatArray(frames) { i ->
                val rise = if (i == 0) 0.0 else (e[i] - e[i - 1]).coerceAtLeast(0.0)
                val prev = if (i < 2) 0.0 else (e[i - 1] - e[i - 2]).coerceAtLeast(0.0)
                ((rise + prev) / 2).toFloat()
            }
        }
    }

    /** Best position of [clip] inside [song], or null when either is too short to compare. */
    fun align(clip: Array<FloatArray>, song: Array<FloatArray>): Match? {
        val m = minOf(clip[0].size, MAX_CLIP_FRAMES)
        val n = song[0].size
        if (m < 2 * UNIQUE_FRAMES || n < m) return null
        val scores = DoubleArray(n - m + 1)
        var bands = 0
        for (b in clip.indices) {
            val band = correlate(clip[b].copyOf(m), song[b]) ?: continue
            for (i in scores.indices) scores[i] += band[i]
            bands++
        }
        if (bands == 0) return null
        for (i in scores.indices) scores[i] /= bands
        val best = scores.indices.maxBy { scores[it] }
        val rival = scores.indices.filter { abs(it - best) > UNIQUE_FRAMES }.maxOfOrNull { scores[it] } ?: -1.0
        return Match(best.toLong() * HOP_MS, scores[best], scores[best] - rival)
    }

    /** Pearson correlation of [clip] with every window of [song]; null for a flat (silent) clip band. */
    private fun correlate(clip: FloatArray, song: FloatArray): DoubleArray? {
        val m = clip.size
        val mean = clip.average()
        val std = sqrt(clip.sumOf { (it - mean) * (it - mean) } / m).takeIf { it > 1e-9 } ?: return null
        val a = DoubleArray(m) { (clip[it] - mean) / std }
        val p1 = DoubleArray(song.size + 1).also { p -> for (i in song.indices) p[i + 1] = p[i] + song[i] }
        val p2 = DoubleArray(song.size + 1).also { p -> for (i in song.indices) p[i + 1] = p[i] + song[i].toDouble() * song[i] }
        return DoubleArray(song.size - m + 1) { lag ->
            val wMean = (p1[lag + m] - p1[lag]) / m
            val wVar = (p2[lag + m] - p2[lag]) / m - wMean * wMean
            if (wVar <= 1e-12) return@DoubleArray 0.0
            var dot = 0.0
            for (k in 0 until m) dot += a[k] * song[lag + k]
            dot / (m * sqrt(wVar)) // a has mean 0, so this is the Pearson correlation
        }
    }
}
