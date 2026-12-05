package app.geluidsbibliotheek.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** App settings. Theme and language are "system", "light"/"dark" and "system", "nl"/"en". */
data class AppSettings(
    val theme: String = "system",
    val language: String = "system",
    val silenceThresholdDb: Float = -40f,
    val loopDefault: Boolean = false,
    val loopPauseMs: Long = 0L,
    val onboardingDone: Boolean = false,
)

class SettingsRepository(private val context: Context) {
    private val store get() = context.settingsStore

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        AppSettings(
            theme = prefs[THEME] ?: "system",
            language = prefs[LANGUAGE] ?: "system",
            silenceThresholdDb = prefs[SILENCE_THRESHOLD] ?: -40f,
            loopDefault = prefs[LOOP_DEFAULT] ?: false,
            loopPauseMs = prefs[LOOP_PAUSE] ?: 0L,
            onboardingDone = prefs[ONBOARDING_DONE] ?: false,
        )
    }

    suspend fun setTheme(value: String) = store.edit { it[THEME] = value }

    suspend fun setLanguage(value: String) {
        store.edit { it[LANGUAGE] = value }
        // The app reads the language before DataStore is ready, when the first screen is drawn.
        // Keep a copy in a small preferences file for that; the DataStore value stays the source of truth.
        context.getSharedPreferences(LOCALE_CACHE, Context.MODE_PRIVATE).edit().putString("language", value).apply()
    }

    suspend fun setSilenceThreshold(value: Float) = store.edit { it[SILENCE_THRESHOLD] = value }

    suspend fun setLoopDefault(value: Boolean) = store.edit { it[LOOP_DEFAULT] = value }

    suspend fun setLoopPause(value: Long) = store.edit { it[LOOP_PAUSE] = value }

    suspend fun setOnboardingDone() = store.edit { it[ONBOARDING_DONE] = true }

    companion object {
        const val LOCALE_CACHE = "locale_cache"
        private val THEME = stringPreferencesKey("theme")
        private val LANGUAGE = stringPreferencesKey("language")
        private val SILENCE_THRESHOLD = floatPreferencesKey("stilte_drempel_db")
        private val LOOP_DEFAULT = booleanPreferencesKey("standaard_loop")
        private val LOOP_PAUSE = longPreferencesKey("standaard_loop_pauze_ms")
        private val ONBOARDING_DONE = booleanPreferencesKey("onboarding_klaar")
    }
}
