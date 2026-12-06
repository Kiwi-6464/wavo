package app.geluidsbibliotheek.domain

/**
 * Decides whether a TikTok song is worth looking up on Spotify, and whether a Spotify result is
 * close enough to offer. Pure logic, so it is unit-tested.
 */
object SpotifyMatch {
    /** TikTok's names for a sound someone recorded themselves; those are never on Spotify. */
    private val originalSound = listOf(
        "original sound", "origineel geluid", "originele audio", "sonido original", "son original",
        "som original", "suono originale", "originalton", "original audio",
    )

    fun shouldSearch(title: String?): Boolean {
        val t = title?.lowercase()?.trim().orEmpty()
        return t.isNotEmpty() && originalSound.none { t.contains(it) }
    }

    /** Spotify search text for a song. */
    fun query(title: String, artist: String?): String =
        if (artist.isNullOrBlank()) "track:${clean(title)}" else "track:${clean(title)} artist:${firstArtist(artist)}"

    /** Searches to try in order: the exact field search first, then a plain one that tolerates odd TikTok names. */
    fun queries(title: String, artist: String?): List<String> =
        listOf(query(title, artist), listOfNotNull(clean(title), artist?.let(::firstArtist)).joinToString(" ")).distinct()

    /**
     * True when the found song has the same title, or a near title plus (if we know it) a matching
     * artist. "(sped up)", "[Remix]", "feat. X" and punctuation are ignored.
     */
    fun isSimilar(wantedTitle: String, wantedArtist: String?, foundTitle: String, foundArtists: List<String>): Boolean {
        val a = normalize(wantedTitle)
        val b = normalize(foundTitle)
        if (a.length < 2 || b.length < 2) return false
        if (!(a.contains(b) || b.contains(a))) return false
        if (wantedArtist.isNullOrBlank() || a == b) return true // same title: TikTok's artist name is often off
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
