package app.geluidsbibliotheek

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import app.geluidsbibliotheek.data.SettingsRepository
import app.geluidsbibliotheek.ui.AppRoot
import java.util.Locale

/** The app itself. Shares from other apps open [ShareActivity] instead, on top of the sharing app. */
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withSavedLocale())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as GeluidsApp).container
        setContent {
            AppRoot(container)
        }
    }
}

/** Applies the language chosen in the settings before any screen is drawn. */
fun Context.withSavedLocale(): Context {
    val tag = getSharedPreferences(SettingsRepository.LOCALE_CACHE, Context.MODE_PRIVATE)
        .getString("language", "system") ?: "system"
    if (tag == "system") return this
    val config = android.content.res.Configuration(resources.configuration)
    config.setLocale(Locale.forLanguageTag(tag))
    return createConfigurationContext(config)
}
