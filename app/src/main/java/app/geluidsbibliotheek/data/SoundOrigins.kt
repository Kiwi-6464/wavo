package app.geluidsbibliotheek.data

import android.content.Context

/**
 * Which site a sound was downloaded from ("tiktok", "instagram"), for the filters on the home screen.
 * shortcut: SharedPreferences instead of a database column, so no migration; sounds added before this
 * existed have no origin. Move into SoundEntity when the database changes for another reason.
 */
object SoundOrigins {
    private fun prefs(context: Context) = context.getSharedPreferences("sound_origins", Context.MODE_PRIVATE)

    fun save(context: Context, soundId: Long, site: String) = prefs(context).edit().putString(soundId.toString(), site).apply()

    fun get(context: Context, soundId: Long): String? = prefs(context).getString(soundId.toString(), null)
}
