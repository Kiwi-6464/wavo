package app.geluidsbibliotheek.data

import app.geluidsbibliotheek.domain.SpotifyLink
import app.geluidsbibliotheek.domain.SpotifyMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SpotifyTrack(val uri: String, val title: String, val artists: List<String>, val imageUrl: String?)

/**
 * Names songs without any account or API key: Spotify's public embed page for a known track, and
 * Deezer's free search to find the real artist of a song. Used to look up lyrics.
 */
class SpotifyRepository {
    /** The song with this title (and artist, when known) on Deezer, or null. */
    suspend fun findFree(title: String, artist: String?): SpotifyTrack? = withContext(Dispatchers.IO) {
        for (q in SpotifyMatch.deezerQueries(title, artist)) {
            val conn = (URL("https://api.deezer.com/search?limit=5&q=" + URLEncoder.encode(q, "UTF-8")).openConnection() as HttpURLConnection)
                .apply { connectTimeout = 10_000; readTimeout = 15_000 }
            val items = try {
                if (conn.responseCode !in 200..299) throw SpotifyException(conn.responseCode)
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data")
            } finally {
                conn.disconnect()
            } ?: continue
            for (i in 0 until items.length()) {
                val t = items.getJSONObject(i)
                val name = t.optString("title")
                val by = t.optJSONObject("artist")?.optString("name").orEmpty()
                if (SpotifyMatch.isSimilar(title, artist, name, listOf(by))) {
                    return@withContext SpotifyTrack(t.optString("link"), name, listOf(by), t.optJSONObject("album")?.optString("cover_medium"))
                }
            }
        }
        null
    }

    /** The exact Spotify track for an id, read from its public embed page. */
    suspend fun trackById(id: String): SpotifyTrack? = withContext(Dispatchers.IO) {
        val conn = (URL(SpotifyLink.embedUrl(id)).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val song = SpotifyLink.parseEmbed(conn.inputStream.bufferedReader().use { it.readText() }) ?: return@withContext null
            SpotifyTrack("spotify:track:$id", song.title, listOfNotNull(song.artist), song.coverUrl)
        } finally {
            conn.disconnect()
        }
    }
}

class SpotifyException(val code: Int) : Exception("HTTP $code")
