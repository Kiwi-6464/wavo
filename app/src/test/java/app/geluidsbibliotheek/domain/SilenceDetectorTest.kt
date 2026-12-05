package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SilenceDetectorTest {

    @Test
    fun synthetic_wav_silence_sound_silence_trims_tail_at_2050ms() {
        // Stilte (1 s), geluid (1 s), stilte (1 s). The loud part ends at 2000 ms, plus a 50 ms tail.
        val wav = WavFixtures.toWav(WavFixtures.silenceSoundSilence())
        val (samples, rate) = WavReader.read(wav)

        val start = SilenceDetector.trailingSilenceStartMs(samples, rate, thresholdDbfs = -40f)

        assertEquals(2_050L, start)
    }

    @Test
    fun sound_without_trailing_silence_returns_null() {
        val samples = WavFixtures.tone(ms = 1_000, amplitude = 16_000) + WavFixtures.tone(ms = 500, amplitude = 16_000)

        assertNull(SilenceDetector.trailingSilenceStartMs(samples, WavFixtures.SAMPLE_RATE, -40f))
    }

    @Test
    fun completely_silent_file_is_never_trimmed_to_nothing() {
        val samples = WavFixtures.tone(ms = 2_000, amplitude = 0)

        assertNull(SilenceDetector.trailingSilenceStartMs(samples, WavFixtures.SAMPLE_RATE, -40f))
    }

    @Test
    fun threshold_decides_what_counts_as_silence() {
        // Amplitude 146 is about -50 dBFS: quiet, so silent at -40 dBFS but loud at -60 dBFS.
        val quietTail = WavFixtures.tone(ms = 1_000, amplitude = 16_000) + WavFixtures.tone(ms = 1_000, amplitude = 146)

        assertEquals(1_050L, SilenceDetector.trailingSilenceStartMs(quietTail, WavFixtures.SAMPLE_RATE, -40f))
        assertNull(SilenceDetector.trailingSilenceStartMs(quietTail, WavFixtures.SAMPLE_RATE, -60f))
    }

    @Test
    fun empty_input_returns_null() {
        assertNull(SilenceDetector.trailingSilenceStartMs(ShortArray(0), WavFixtures.SAMPLE_RATE, -40f))
    }
}
