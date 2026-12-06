package app.geluidsbibliotheek

import android.content.Context
import androidx.room.Room
import app.geluidsbibliotheek.audio.PlayerConnection
import app.geluidsbibliotheek.audio.Recorder
import app.geluidsbibliotheek.data.AppDatabase
import app.geluidsbibliotheek.data.PlaylistRepository
import app.geluidsbibliotheek.data.SettingsRepository
import app.geluidsbibliotheek.data.SoundRepository
import app.geluidsbibliotheek.data.SpotifyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Creates the app's objects once, so every ViewModel uses the same database and player. */
class AppContainer(context: Context) {
    /** Lives as long as the app, so a download keeps going when the person leaves the import screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val database: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
        .addMigrations(*AppDatabase.MIGRATIONS)
        .build()

    val settings = SettingsRepository(context)
    val sounds = SoundRepository(context, database.soundDao(), database.playlistDao())
    val playlists = PlaylistRepository(database.playlistDao())
    val player = PlayerConnection(context, scope)
    val recorder = Recorder(context)
    val spotify = SpotifyRepository()
    val lyrics = app.geluidsbibliotheek.data.LyricsRepository(context, spotify, sounds)
    /** Spotify playlists waiting for [app.geluidsbibliotheek.importing.BatchImportService]. */
    val batch = app.geluidsbibliotheek.importing.BatchQueue()

    init {
        // At most once a day, and not while the app is still starting: unpacking Python is heavy.
        scope.launch(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("downloader", Context.MODE_PRIVATE)
            if (System.currentTimeMillis() - prefs.getLong("last_update", 0L) < 24 * 60 * 60 * 1000L) return@launch
            delay(15_000)
            if (sounds.updateDownloader()) prefs.edit().putLong("last_update", System.currentTimeMillis()).apply()
        }
    }
}
