package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsParserTest {
    @Test
    fun synced_lines_get_their_times() {
        val l = LyricsParser.parse("[00:01.50] Now he's thinkin'\n[00:04.00]\n[01:02.25] That's that me", "ignored", 175.0)!!
        assertTrue(l.synced)
        assertEquals(listOf(1_500L, 4_000L, 62_250L), l.lines.map { it.timeMs })
        assertEquals("♪", l.lines[1].text)
        assertEquals(175_000L, l.songDurationMs)
    }

    @Test
    fun plain_lyrics_without_timing() {
        val l = LyricsParser.parse(null, "Line one\n\nLine two\n", 0.0)!!
        assertFalse(l.synced)
        assertEquals(listOf("Line one", "Line two"), l.lines.map { it.text })
        assertNull(LyricsParser.parse("", " ", 0.0))
    }

    @Test
    fun current_line_is_the_last_started_one() {
        val lines = listOf(LyricLine(1_000, "a"), LyricLine(5_000, "b"), LyricLine(9_000, "c"))
        assertEquals(-1, LyricsParser.current(lines, 500))
        assertEquals(0, LyricsParser.current(lines, 1_000))
        assertEquals(1, LyricsParser.current(lines, 8_999))
        assertEquals(2, LyricsParser.current(lines, 60_000))
    }
}
