package app.geluidsbibliotheek.domain

/** A song as Spotify's public track page names it. */
data class SpotifySong(val title: String, val artist: String?, val coverUrl: String?, val spotifyId: String? = null)

/** A playlist or album with its songs. [capped]: Spotify's embed page stopped at its 100-song limit. */
data class SpotifyCollection(val name: String, val songs: List<SpotifySong>, val capped: Boolean = false)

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

    private val collection = Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?(playlist|album)/([A-Za-z0-9]+)""")

    /** "playlist/ID" or "album/ID" for a playlist or album link, else null. */
    fun collectionPath(url: String): String? = collection.find(url)?.let { "${it.groupValues[1]}/${it.groupValues[2]}" }

    fun embedUrlFor(path: String) = "https://open.spotify.com/embed/$path"

    /** Reads title, artists and cover from the embed page's data. */
    fun parseEmbed(html: String): SpotifySong? {
        val entity = entity(html) ?: return null
        val title = entity.optString("name").ifBlank { entity.optString("title") }.trim().ifEmpty { return null }
        val artists = entity.optJSONArray("artists")
            ?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank) } }
            .orEmpty()
        return SpotifySong(title, artists.joinToString(", ").ifEmpty { null }, cover(entity), entity.optString("id").ifBlank { null })
    }

    /** Reads the name and songs of a playlist or album embed page. */
    fun parseCollection(html: String): SpotifyCollection? {
        val entity = entity(html) ?: return null
        val list = entity.optJSONArray("trackList") ?: return null
        val albumCover = if (entity.optString("type") == "album") cover(entity) else null
        val songs = (0 until list.length()).mapNotNull { i ->
            val t = list.optJSONObject(i) ?: return@mapNotNull null
            val title = t.optString("title").trim().ifEmpty { return@mapNotNull null }
            SpotifySong(title, t.optString("subtitle").trim().ifEmpty { null }, albumCover, t.optString("uri").removePrefix("spotify:track:").ifBlank { null })
        }
        if (songs.isEmpty()) return null
        return SpotifyCollection(entity.optString("name").ifBlank { entity.optString("title") }.ifBlank { "Spotify" }, songs, capped = songs.size >= 100)
    }

    private fun entity(html: String): org.json.JSONObject? {
        val json = nextData.find(html)?.groupValues?.get(1) ?: return null
        return runCatching {
            org.json.JSONObject(json).getJSONObject("props").getJSONObject("pageProps")
                .getJSONObject("state").getJSONObject("data").getJSONObject("entity")
        }.getOrNull()
    }

    private fun cover(entity: org.json.JSONObject): String? =
        entity.optJSONObject("visualIdentity")?.optJSONArray("image")?.optJSONObject(0)?.optString("url")?.takeIf { it.startsWith("https://") }

    /** YouTube Music's song search: its first hit is the album version, whose timing matches the lyrics. */
    fun musicSearchUrl(song: SpotifySong): String =
        "https://music.youtube.com/search?q=" + java.net.URLEncoder.encode(listOfNotNull(song.artist, song.title).joinToString(" "), "UTF-8") + "#songs"

    /** YouTube search for the song, as yt-dlp understands it. */
    fun searchQuery(song: SpotifySong): String =
        "ytsearch1:" + listOfNotNull(song.artist, song.title).joinToString(" - ") + " audio"
}
