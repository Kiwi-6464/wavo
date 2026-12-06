package app.geluidsbibliotheek

import app.geluidsbibliotheek.ui.SpotifyCard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.geluidsbibliotheek.data.AppSettings
import app.geluidsbibliotheek.ui.importing.ImportJobViewModel
import app.geluidsbibliotheek.ui.importing.ImportStatus
import app.geluidsbibliotheek.ui.importing.togglePlay
import app.geluidsbibliotheek.ui.sheetColor
import app.geluidsbibliotheek.ui.theme.GeluidsTheme

/**
 * Opens on top of the app that shared (TikTok, Instagram, ...) as a small card, so the person can
 * keep scrolling there. The rest of Wavo only opens when they ask for it.
 */
class ShareActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withSavedLocale())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as GeluidsApp).container
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)

        setContent {
            val settings by produceState<AppSettings?>(null) { container.settings.settings.collect { value = it } }
            val viewModel: ImportJobViewModel = viewModel(
                factory = viewModelFactory {
                    // Started once here: a rotation keeps the same ViewModel and does not import twice.
                    initializer { ImportJobViewModel(applicationContext, container).also { it.start(uris, text) } }
                },
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            val playback by container.player.state.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            GeluidsTheme(themeMode = current.theme) {
                // Tapping the dimmed area closes the card; the import keeps going.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = ::finish),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = sheetColor(),
                        // sheetColor() is see-through, so Surface cannot pick the text colour itself: it fell back to black.
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .clickable(remember { MutableInteractionSource() }, indication = null) {},
                    ) {
                        Column(modifier = Modifier.navigationBarsPadding().padding(24.dp)) {
                            Box(
                                Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(bottom = 16.dp)
                                    .size(width = 36.dp, height = 4.dp)
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
                            )
                            ImportStatus(
                                state = state,
                                playback = playback,
                                onPlay = container::togglePlay,
                                onClose = ::finish,
                                onOpenApp = {
                                    startActivity(Intent(this@ShareActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    finish()
                                },
                                below = {
                                    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                                        app.geluidsbibliotheek.ui.SaveWavButton(container, it)
                                        SpotifyCard(container, it)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
