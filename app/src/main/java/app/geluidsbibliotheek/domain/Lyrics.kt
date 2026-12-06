package app.geluidsbibliotheek.domain

/** One lyric line; [timeMs] is where it starts in the song, null for lyrics without timing. */
data class LyricLine(val timeMs: Long?, val text: String)

data class Lyrics(val lines: List<LyricLine>, val songDurationMs: Long) {
    val synced: Boolean get() = lines.any { it.timeMs != null }
}

/** Turns LRCLIB's lyrics ("[01:02.34] text" lines, or plain text) into lines, and finds the line playing now. */
object LyricsParser {
    private val tag = Regex("""^\[(\d+):(\d+(?:\.\d+)?)]\s?(.*)$""")

    fun parse(synced: String?, plain: String?, durationSec: Double): Lyrics? {
        val duration = (durationSec * 1000).toLong()
        val timed = synced.orEmpty().lines().mapNotNull { line ->
            tag.find(line.trim())?.destructured?.let { (m, s, text) ->
                LyricLine(m.toLong() * 60_000 + (s.toDouble() * 1000).toLong(), text.trim().ifEmpty { "♪" })
            }
        }
        if (timed.isNotEmpty()) return Lyrics(timed, duration)
        val lines = plain.orEmpty().trim().lines().map { LyricLine(null, it.trim()) }.filter { it.text.isNotEmpty() }
        return if (lines.isEmpty()) null else Lyrics(lines, duration)
    }

    /** Index of the line sung at [songTimeMs] (the last one that has started), or -1 before the first. */
    fun current(lines: List<LyricLine>, songTimeMs: Long): Int = lines.indexOfLast { it.timeMs != null && it.timeMs <= songTimeMs }
}
