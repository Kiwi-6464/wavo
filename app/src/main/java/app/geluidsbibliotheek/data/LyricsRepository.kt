package app.geluidsbibliotheek.data

import android.content.Context
import android.util.Log
import app.geluidsbibliotheek.audio.AudioDecoder
import app.geluidsbibliotheek.domain.AudioAlign
import java.io.File
import kotlin.math.abs
import app.geluidsbibliotheek.domain.Lyrics
import app.geluidsbibliotheek.domain.LyricsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Song lyrics from LRCLIB (lrclib.net): free, open, no account or key, usually with line timing.
 * TikTok's artist field is often the uploader, so when the exact lookup misses, Deezer's free search
 * supplies the real artist first.
 */
class LyricsRepository(private val context: Context, private val spotify: SpotifyRepository, private val sounds: SoundRepository) {
    /** The lyrics (timed when LRCLIB has timing), or null when none are known or the song is instrumental. */
    suspend fun find(title: String, artist: String?): Lyrics? = withContext(Dispatchers.IO) {
        try {
            artist?.let { exact(title, it) }
                ?: spotify.findFree(title, artist)?.let { exact(it.title, it.artists.firstOrNull() ?: return@let null) }
        } catch (e: Exception) {
            Log.w(TAG, "Lyrics lookup failed", e)
            null
        }
    }

    private val syncJobs = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Deferred<Long?>>()

    /**
     * Where in the song [sound] starts (ms), found by comparing it with the album version downloaded
     * once (YouTube Music). Runs in the app scope, so leaving the screen does not stop it; opening the
     * screen again waits for the same job. Null when no clear match was found.
     */
    suspend fun autoSync(scope: kotlinx.coroutines.CoroutineScope, sound: SoundEntity, lyrics: Lyrics, title: String, artist: String?): Long? =
        syncJobs.getOrPut(sound.id) {
            scope.async(Dispatchers.Default) { compare(sound, lyrics, title, artist) }
                .also { job -> job.invokeOnCompletion { syncJobs.remove(sound.id) } }
        }.await()

    private suspend fun compare(sound: SoundEntity, lyrics: Lyrics, title: String, artist: String?): Long? {
        val dir = File(context.cacheDir, "align-${sound.id}").apply { mkdirs() }
        try {
            val started = System.currentTimeMillis()
            // A piece from the middle of a long file: its start may be an intro the album lacks (or the other way round).
            val wantStart = if (sound.duurMs > 90_000) 30_000L else 0L
            val (piece, pieceStart) = AudioDecoder.decodeMonoWindow(File(sound.bestandspad), wantStart, WINDOW_MS)
            val reference = withContext(Dispatchers.IO) { sounds.downloadReference(artist, title, dir) } ?: return null
            val song = AudioDecoder.decodeMono(reference)
            if (lyrics.songDurationMs > 0 && abs(song.durationMs - lyrics.songDurationMs) > REFERENCE_TOLERANCE_MS) {
                Log.i(TAG, "Reference ${song.durationMs} ms vs lyrics ${lyrics.songDurationMs} ms: other version, no auto sync")
                return null
            }
            val match = AudioAlign.align(AudioAlign.features(piece.samples, piece.sampleRate), AudioAlign.features(song.samples, song.sampleRate))
            Log.i(
                TAG,
                "Auto sync '$title': $match clear=${match?.clear}, piece from $pieceStart ms (file ${sound.duurMs} ms, " +
                    "album ${song.durationMs} ms, lyrics ${lyrics.songDurationMs} ms) in ${System.currentTimeMillis() - started} ms",
            )
            return match?.takeIf { it.clear }?.let { it.offsetMs - pieceStart } // song time = file time + offset
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) { // OutOfMemoryError included: a failed sync must not crash the app
            Log.w(TAG, "Auto sync failed", e)
            return null
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun exact(title: String, artist: String): Lyrics? =
        fetch("https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}")?.let { parse(JSONObject(it)) }

    private fun parse(o: JSONObject): Lyrics? {
        if (o.optBoolean("instrumental")) return null
        val field = { k: String -> o.optString(k).takeIf { it.isNotBlank() && it != "null" } }
        return LyricsParser.parse(field("syncedLyrics"), field("plainLyrics"), o.optDouble("duration", 0.0))
    }

    /** Body of a GET, or null on 404 (no lyrics known). */
    private fun fetch(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            // LRCLIB asks clients to name themselves.
            setRequestProperty("User-Agent", "Wavo/0.3")
        }
        try {
            if (conn.responseCode == 404) return null
            if (conn.responseCode !in 200..299) throw java.io.IOException("LRCLIB HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private companion object {
        const val TAG = "GB.Lyrics"
        const val REFERENCE_TOLERANCE_MS = 1_500L
        const val WINDOW_MS = 40_000L
    }
}
