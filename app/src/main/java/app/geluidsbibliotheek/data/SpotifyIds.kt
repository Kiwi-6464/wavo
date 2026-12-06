package app.geluidsbibliotheek.data

import android.content.Context

/**
 * The exact Spotify track behind a sound, when known (TikTok's own link, or a song imported from Spotify).
 * shortcut: kept in SharedPreferences instead of a database column, so no migration; move into
 * SoundEntity when the database changes for another reason.
 */
object SpotifyIds {
    private fun prefs(context: Context) = context.getSharedPreferences("spotify_ids", Context.MODE_PRIVATE)

    /** [fromSpotify]: the sound itself came from Spotify, so suggesting it on Spotify is pointless. */
    fun save(context: Context, soundId: Long, spotifyId: String, fromSpotify: Boolean = false) = prefs(context).edit()
        .putString(soundId.toString(), spotifyId)
        .putBoolean("from_spotify_$soundId", fromSpotify)
        .apply()

    fun fromSpotify(context: Context, soundId: Long): Boolean = prefs(context).getBoolean("from_spotify_$soundId", false)

    fun get(context: Context, soundId: Long): String? = prefs(context).getString(soundId.toString(), null)
}
