package app.geluidsbibliotheek.domain

/**
 * Decides whether a TikTok song is worth looking up on Spotify, and whether a Spotify result is
 * close enough to offer. Pure logic, so it is unit-tested.
 */
object SpotifyMatch {
    /** TikTok's names for a sound someone recorded themselves; those are never on Spotify. */
    private val originalSound = listOf(
        "original sound", "origineel geluid", "originele audio", "sonido original", "son original",
        "som original", "suono originale", "originalton", "original audio", "suara asli", "orijinal ses",
        "оригинальный звук", "dźwięk oryginalny", "الصوت الأصلي", "オリジナル楽曲", "오리지널 사운드", "原声", "nguyên âm",
    )

    fun shouldSearch(title: String?): Boolean {
        val t = title?.lowercase()?.trim().orEmpty()
        return t.isNotEmpty() && originalSound.none { t.contains(it) }
    }

    /**
     * Searches for Deezer's free search API: the exact field search first, then plain text. Titles keep
     * their punctuation ("M.I.N.D."): Deezer finds nothing for "m i n d".
     */
    fun deezerQueries(title: String, artist: String?): List<String> {
        val t = searchText(title)
        val a = artist?.let { searchText(splitArtists(it).first()) }?.ifBlank { null }
        return listOf(
            if (a == null) "track:\"$t\"" else "artist:\"$a\" track:\"$t\"",
            listOfNotNull(t, a).joinToString(" "),
        ).distinct()
    }

    /** The name without "(sped up)", "[Remix]" or "feat. X", punctuation kept. */
    private fun searchText(s: String): String = s
        .replace(Regex("""[(\[].*?[)\]]"""), " ")
        .replace(Regex("""\b(feat|ft|featuring)\b.*""", RegexOption.IGNORE_CASE), " ")
        .replace("\"", " ")
        .trim()
        .replace(Regex("""\s+"""), " ")
        .ifBlank { s.trim() }

    /**
     * True when the found song has (nearly) the same title and, if we know the artist, a matching
     * artist. A title alone is not enough: that suggested random songs with the same name. "(sped up)", "[Remix]", "feat. X" and punctuation are ignored.
     */
    fun isSimilar(wantedTitle: String, wantedArtist: String?, foundTitle: String, foundArtists: List<String>): Boolean {
        val a = normalize(wantedTitle)
        val b = normalize(foundTitle)
        if (a.length < 2 || b.length < 2) return false
        if (!(a.contains(b) || b.contains(a))) return false
        if (wantedArtist.isNullOrBlank()) return true
        val wanted = splitArtists(wantedArtist).map(::normalize).filter { it.isNotEmpty() }
        val found = foundArtists.map(::normalize).filter { it.isNotEmpty() }
        return wanted.any { w -> found.any { f -> f.contains(w) || w.contains(f) } }
    }

    fun normalize(s: String): String = s.lowercase()
        .replace(Regex("""[(\[].*?[)\]]"""), " ")
        .replace(Regex("""\b(feat|ft|featuring)\b.*"""), " ")
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
        .trim()
        .replace(Regex("""\s+"""), " ")

    private fun clean(s: String) = normalize(s).ifBlank { s.trim() }

    private fun firstArtist(artist: String) = clean(splitArtists(artist).first())

    private fun splitArtists(artist: String): List<String> =
        artist.split(Regex("""\s*(,|&| x | and |feat\.?|ft\.?)\s*""", RegexOption.IGNORE_CASE)).filter { it.isNotBlank() }
            .ifEmpty { listOf(artist) }
}
