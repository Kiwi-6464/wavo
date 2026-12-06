package app.geluidsbibliotheek.domain

/** A song as Spotify's public track page names it. */
data class SpotifySong(val title: String, val artist: String?, val coverUrl: String?)

/**
 * Reads title and artist of a shared Spotify track from its embed page. Spotify's audio itself is encrypted,
 * so Wavo finds the same song elsewhere (YouTube) by these names. No Spotify login needed.
 */
object SpotifyLink {
    private val host = Regex("""^https?://(open\.spotify\.com|spotify\.link|[a-z0-9-]+\.app\.link)/""", RegexOption.IGNORE_CASE)

    fun isSpotify(url: String): Boolean = host.containsMatchIn(url.trim()) && "spotify" in url.lowercase()

    private val trackId = Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?track/([A-Za-z0-9]+)""")
    private val nextData = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)

    /** The track id in a Spotify link, or null for short links that still have to be opened. */
    fun trackId(url: String): String? = trackId.find(url)?.groupValues?.get(1)

    /** The embed page, which (unlike the main page) always carries the song's data. */
    fun embedUrl(id: String) = "https://open.spotify.com/embed/track/$id"

    /** Reads title, artists and cover from the embed page's data. */
    fun parseEmbed(html: String): SpotifySong? {
        val json = nextData.find(html)?.groupValues?.get(1) ?: return null
        val entity = runCatching {
            org.json.JSONObject(json).getJSONObject("props").getJSONObject("pageProps")
                .getJSONObject("state").getJSONObject("data").getJSONObject("entity")
        }.getOrNull() ?: return null
        val title = entity.optString("name").ifBlank { entity.optString("title") }.trim().ifEmpty { return null }
        val artists = entity.optJSONArray("artists")
            ?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank) } }
            .orEmpty()
        val cover = entity.optJSONObject("visualIdentity")?.optJSONArray("image")?.optJSONObject(0)?.optString("url")
            ?.takeIf { it.startsWith("https://") }
        return SpotifySong(title, artists.joinToString(", ").ifEmpty { null }, cover)
    }

    /** YouTube search for the song, as yt-dlp understands it. */
    fun searchQuery(song: SpotifySong): String =
        "ytsearch1:" + listOfNotNull(song.artist, song.title).joinToString(" - ") + " audio"
}
