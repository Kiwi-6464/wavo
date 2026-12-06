package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AudioAlignTest {
    private val rate = 8_000

    /** Noise whose loudness changes every 60-250 ms, like beats and syllables. */
    private fun song(seconds: Int, seed: Int): ShortArray {
        val r = Random(seed)
        val out = ShortArray(seconds * rate)
        var i = 0
        while (i < out.size) {
            val len = rate * r.nextInt(60, 250) / 1000
            val amp = r.nextDouble(200.0, 9_000.0)
            for (j in i until minOf(i + len, out.size)) out[j] = (r.nextDouble(-1.0, 1.0) * amp).toInt().toShort()
            i += len
        }
        return out
    }

    @Test
    fun finds_the_clip_inside_the_song() {
        val full = song(120, seed = 1)
        val start = (30.5 * rate).toInt()
        val noise = Random(9)
        // A quieter copy with some noise, like a re-encoded TikTok sound.
        val clip = ShortArray(20 * rate) { k -> (full[start + k] * 0.5 + noise.nextDouble(-150.0, 150.0)).toInt().toShort() }
        val match = AudioAlign.align(AudioAlign.features(clip, rate), AudioAlign.features(full, rate))
        assertNotNull(match)
        assertTrue("score ${match!!.score} margin ${match.margin}", match.clear)
        assertEquals(30_500.0, match.offsetMs.toDouble(), AudioAlign.HOP_MS.toDouble())
    }

    @Test
    fun a_different_song_is_rejected() {
        val clip = song(20, seed = 2)
        val match = AudioAlign.align(AudioAlign.features(clip, rate), AudioAlign.features(song(120, seed = 3), rate))
        assertFalse("score ${match?.score} margin ${match?.margin}", match?.clear == true)
    }
}
