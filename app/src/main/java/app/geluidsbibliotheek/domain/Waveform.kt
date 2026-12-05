package app.geluidsbibliotheek.domain

import kotlin.math.abs

/** Turns audio samples into a small list of peak heights for drawing a waveform. */
object Waveform {
    /** Returns [buckets] values between 0.0 and 1.0, each the loudest sample in that slice. */
    fun peaks(samples: ShortArray, buckets: Int): FloatArray {
        if (buckets <= 0) return FloatArray(0)
        val result = FloatArray(buckets)
        if (samples.isEmpty()) return result
        val perBucket = samples.size.toDouble() / buckets
        for (bucket in 0 until buckets) {
            val from = (bucket * perBucket).toInt()
            val to = minOf(samples.size, ((bucket + 1) * perBucket).toInt().coerceAtLeast(from + 1))
            var peak = 0
            for (i in from until to) {
                val value = abs(samples[i].toInt())
                if (value > peak) peak = value
            }
            result[bucket] = peak / 32768f
        }
        return result
    }
}
