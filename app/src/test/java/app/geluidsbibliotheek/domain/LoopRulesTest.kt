package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopRulesTest {

    @Test
    fun pause_is_clamped_between_zero_and_the_maximum() {
        assertEquals(0L, LoopRules.clampPause(-500))
        assertEquals(1_500L, LoopRules.clampPause(1_500))
        assertEquals(LoopRules.MAX_PAUSE_MS, LoopRules.clampPause(60_000))
    }

    @Test
    fun no_pause_means_repeats_run_straight_on() {
        assertFalse(LoopRules.hasPause(0))
        assertFalse(LoopRules.hasPause(-1))
        assertTrue(LoopRules.hasPause(250))
    }

    @Test
    fun pass_length_is_the_trimmed_range() {
        assertEquals(1_200L, LoopRules.passLengthMs(startMs = 800, endMs = 2_000))
        assertEquals(0L, LoopRules.passLengthMs(startMs = 2_000, endMs = 800))
    }

    @Test
    fun loop_range_must_lie_inside_the_file_and_be_long_enough() {
        assertTrue(LoopRules.isValidRange(startMs = 0, endMs = 5_000, durationMs = 5_000))
        assertFalse(LoopRules.isValidRange(startMs = 0, endMs = 5_001, durationMs = 5_000))
        assertFalse(LoopRules.isValidRange(startMs = 1_000, endMs = 1_050, durationMs = 5_000))
    }
}
