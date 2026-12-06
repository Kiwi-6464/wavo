package app.geluidsbibliotheek.data

import android.content.Context
import android.util.Base64
import android.util.Log
import app.geluidsbibliotheek.BuildConfig
import com.spotify.sdk.android.auth.AuthorizationRequest
import com.spotify.sdk.android.auth.AuthorizationResponse
import com.spotify.sdk.android.auth.PKCEInformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

data class SpotifyTrack(val uri: String, val title: String, val artists: List<String>, val imageUrl: String?)

data class SpotifyPlaylist(val id: String, val name: String)

/**
 * Talks to the Spotify Web API for one person: log in (through the Spotify app, PKCE, so no secret
 * lives in the app), search a song, list their playlists and add a song to one.
 * The Client ID comes from the person's own app on developer.spotify.com and is set in Settings.
 */
class SpotifyRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("spotify", Context.MODE_PRIVATE)

    private val _connected = MutableStateFlow(prefs.getString(KEY_REFRESH, null) != null)
    val connected: StateFlow<Boolean> = _connected

    /** Built into the app when the developer set one; then nobody has to type a Client ID. */
    val builtInClientId: Boolean = BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank()

    private val _clientId = MutableStateFlow(prefs.getString(KEY_CLIENT_ID, null).orEmpty().ifBlank { BuildConfig.SPOTIFY_CLIENT_ID })
    val clientId: StateFlow<String> = _clientId

    fun setClientId(id: String) {
        val clean = id.trim().ifBlank { BuildConfig.SPOTIFY_CLIENT_ID }
        if (clean != _clientId.value) disconnect() // tokens belong to the old app
        prefs.edit().putString(KEY_CLIENT_ID, clean).apply()
        _clientId.value = clean
    }

    /**
     * The login request for Spotify's auth library. With the Spotify app installed it switches to the
     * app, where the person is already logged in, and asks "Allow Wavo?". Without the app it falls
     * back to the consent page in a browser tab. The library exchanges the code itself (PKCE).
     */
    fun loginRequest(): AuthorizationRequest? {
        val id = _clientId.value.ifBlank { return null }
        // Our own PKCE pair: without it Spotify returns a code that cannot be exchanged without a secret.
        val verifier = randomString()
        prefs.edit().putString(KEY_VERIFIER, verifier).commit()
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        return AuthorizationRequest.Builder(id, AuthorizationResponse.Type.CODE, REDIRECT_URI)
            .setScopes(SCOPES.split(" ").toTypedArray())
            .setPkceInformation(PKCEInformation.sha256(verifier, challenge))
            .build()
    }

    /** Stores the tokens from the auth library, exchanging the code ourselves when it did not. */
    suspend fun finishLogin(response: AuthorizationResponse): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!response.accessToken.isNullOrEmpty() && !response.refreshToken.isNullOrEmpty()) {
                prefs.edit()
                    .putString(KEY_ACCESS, response.accessToken)
                    .putString(KEY_REFRESH, response.refreshToken)
                    .putLong(KEY_EXPIRES, System.currentTimeMillis() + response.expiresIn.coerceAtLeast(60) * 1000L)
                    .commit()
            } else {
                val code = response.code
                val verifier = prefs.getString(KEY_VERIFIER, null)
                if (code.isNullOrEmpty() || verifier == null) {
                    Log.e(TAG, "Spotify login failed: ${response.type} ${response.error}")
                    return@withContext false
                }
                saveTokens(
                    tokenRequest(
                        "grant_type" to "authorization_code",
                        "code" to code,
                        "redirect_uri" to REDIRECT_URI,
                        "client_id" to _clientId.value,
                        "code_verifier" to verifier,
                    ),
                )
            }
            prefs.edit().remove(KEY_VERIFIER).apply()
            _connected.value = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "Spotify login failed", e)
            false
        }
    }

    private fun randomString(): String {
        val bytes = ByteArray(64).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun disconnect() {
        prefs.edit().remove(KEY_ACCESS).remove(KEY_REFRESH).remove(KEY_EXPIRES).apply()
        _connected.value = false
    }

    /** First Spotify result for the query, or null. Throws when Spotify cannot be reached. */
    suspend fun searchTrack(query: String): SpotifyTrack? = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val items = api("GET", "https://api.spotify.com/v1/search?type=track&limit=5&q=$q")
            .getJSONObject("tracks").getJSONArray("items")
        if (items.length() == 0) return@withContext null
        val t = items.getJSONObject(0)
        val artists = t.getJSONArray("artists").let { a -> List(a.length()) { a.getJSONObject(it).getString("name") } }
        val images = t.optJSONObject("album")?.optJSONArray("images")
        SpotifyTrack(
            uri = t.getString("uri"),
            title = t.getString("name"),
            artists = artists,
            imageUrl = images?.takeIf { it.length() > 0 }?.getJSONObject(0)?.optString("url"),
        )
    }

    /** Playlists the person owns or may edit. */
    suspend fun myPlaylists(): List<SpotifyPlaylist> = withContext(Dispatchers.IO) {
        val me = api("GET", "https://api.spotify.com/v1/me").getString("id")
        val items = api("GET", "https://api.spotify.com/v1/me/playlists?limit=50").getJSONArray("items")
        (0 until items.length()).map { items.getJSONObject(it) }
            .filter { it.optJSONObject("owner")?.optString("id") == me || it.optBoolean("collaborative") }
            .map { SpotifyPlaylist(it.getString("id"), it.getString("name")) }
    }

    suspend fun addToPlaylist(playlistId: String, trackUri: String) = withContext(Dispatchers.IO) {
        api(
            "POST",
            "https://api.spotify.com/v1/playlists/$playlistId/tracks",
            JSONObject().put("uris", JSONArray().put(trackUri)).toString(),
        )
        Unit
    }

    private fun api(method: String, url: String, body: String? = null): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer ${accessToken()}")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toByteArray()) }
            }
        }
        try {
            val code = conn.responseCode
            if (code == 401) disconnect()
            if (code !in 200..299) {
                val reason = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.e(TAG, "Spotify API $method ${url.substringBefore('?')} -> $code $reason")
                throw SpotifyException(code)
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    /** A valid access token, refreshed when it is (almost) expired. */
    @Synchronized
    private fun accessToken(): String {
        val refresh = prefs.getString(KEY_REFRESH, null) ?: throw SpotifyException(401)
        val expires = prefs.getLong(KEY_EXPIRES, 0L)
        prefs.getString(KEY_ACCESS, null)?.takeIf { System.currentTimeMillis() < expires - 60_000 }?.let { return it }
        val json = try {
            tokenRequest("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to _clientId.value)
        } catch (e: SpotifyException) {
            if (e.code == 400 || e.code == 401) disconnect() // refresh token revoked
            throw e
        }
        saveTokens(json)
        return json.getString("access_token")
    }

    private fun tokenRequest(vararg fields: Pair<String, String>): JSONObject {
        val body = fields.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val conn = (URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            if (conn.responseCode !in 200..299) throw SpotifyException(conn.responseCode)
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private fun saveTokens(json: JSONObject) {
        val editor = prefs.edit()
            .putString(KEY_ACCESS, json.getString("access_token"))
            .putLong(KEY_EXPIRES, System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000)
        // Spotify may or may not send a new refresh token; keep the old one otherwise.
        json.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { editor.putString(KEY_REFRESH, it) }
        editor.commit() // synchronous: the next request right after reads these values
    }

    companion object {
        const val REDIRECT_URI = "wavo://spotify-callback"
        private const val SCOPES = "playlist-read-private playlist-read-collaborative playlist-modify-public playlist-modify-private"
        private const val KEY_CLIENT_ID = "client_id"
        private const val KEY_ACCESS = "access"
        private const val KEY_REFRESH = "refresh"
        private const val KEY_EXPIRES = "expires"
        private const val KEY_VERIFIER = "verifier"
        private const val TAG = "GB.Spotify"
    }
}

class SpotifyException(val code: Int) : Exception("Spotify HTTP $code")
