package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TrimMathTest {

    @Test
    fun normalize_keeps_a_valid_range() {
        assertEquals(1_000L to 4_000L, TrimMath.normalize(1_000, 4_000, durationMs = 5_000))
    }

    @Test
    fun normalize_clamps_to_the_file_length() {
        assertEquals(1_000L to 5_000L, TrimMath.normalize(1_000, 9_000, durationMs = 5_000))
    }

    @Test
    fun normalize_falls_back_to_the_full_file_when_too_short_or_inverted() {
        assertEquals(0L to 5_000L, TrimMath.normalize(2_000, 2_050, durationMs = 5_000))
        assertEquals(0L to 5_000L, TrimMath.normalize(4_000, 1_000, durationMs = 5_000))
    }

    @Test
    fun clampStart_cannot_pass_the_end_handle_minus_minimum() {
        assertEquals(3_900L, TrimMath.clampStart(startMs = 4_500, endMs = 4_000))
        assertEquals(0L, TrimMath.clampStart(startMs = -50, endMs = 4_000))
    }

    @Test
    fun clampEnd_cannot_pass_the_start_handle_plus_minimum_or_the_file() {
        assertEquals(1_100L, TrimMath.clampEnd(endMs = 500, startMs = 1_000, durationMs = 5_000))
        assertEquals(5_000L, TrimMath.clampEnd(endMs = 9_000, startMs = 1_000, durationMs = 5_000))
    }

    @Test
    fun fractionToMs_maps_the_waveform_to_time() {
        assertEquals(2_500L, TrimMath.fractionToMs(0.5f, durationMs = 5_000))
        assertEquals(5_000L, TrimMath.fractionToMs(1.7f, durationMs = 5_000))
    }

    @Test
    fun removing_silence_keeps_the_start_and_moves_the_end_while_restore_gives_the_full_file() {
        val duration = 3_000L
        val silenceStart = SilenceDetector.trailingSilenceStartMs(
            WavReader.read(WavFixtures.toWav(WavFixtures.silenceSoundSilence())).first,
            WavFixtures.SAMPLE_RATE,
            -40f,
        )
        assertEquals(2_050L, silenceStart)
        // Stored trim after removing silence: start unchanged, end at the detected silence start.
        assertEquals(0L to 2_050L, TrimMath.normalize(0, silenceStart!!, duration))
        // Restoring the original sets the full range again.
        assertEquals(0L to duration, TrimMath.normalize(0, duration, duration))
    }
}
