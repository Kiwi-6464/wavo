package app.geluidsbibliotheek.ui.settings

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.domain.LoopRules
import app.geluidsbibliotheek.ui.SettingsViewModel
import kotlin.math.roundToInt
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.geluidsbibliotheek.ui.SpotifyChangeAppButton
import app.geluidsbibliotheek.ui.SpotifyConnectButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onPrivacy: () -> Unit,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(container.settings) } },
    )
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { TopAppBar(colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent), title = { Text(stringResource(R.string.settings_title)) }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            SectionTitle(stringResource(R.string.settings_theme))
            ChoiceRow(stringResource(R.string.theme_system), settings.theme == "system") { viewModel.setTheme("system") }
            ChoiceRow(stringResource(R.string.theme_light), settings.theme == "light") { viewModel.setTheme("light") }
            ChoiceRow(stringResource(R.string.theme_dark), settings.theme == "dark") { viewModel.setTheme("dark") }

            SectionTitle(stringResource(R.string.settings_language))
            ChoiceRow(stringResource(R.string.lang_system), settings.language == "system") {
                viewModel.setLanguage("system") { activity?.recreate() }
            }
            ChoiceRow(stringResource(R.string.lang_nl), settings.language == "nl") {
                viewModel.setLanguage("nl") { activity?.recreate() }
            }
            ChoiceRow(stringResource(R.string.lang_en), settings.language == "en") {
                viewModel.setLanguage("en") { activity?.recreate() }
            }

            SectionTitle(stringResource(R.string.settings_threshold))
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    stringResource(R.string.settings_threshold_value, settings.silenceThresholdDb.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.silenceThresholdDb,
                    onValueChange = { viewModel.setSilenceThreshold(it.roundToInt().toFloat()) },
                    valueRange = -60f..-20f,
                    steps = 39,
                )
                Text(stringResource(R.string.settings_threshold_hint), style = MaterialTheme.typography.bodySmall)
            }

            SectionTitle(stringResource(R.string.settings_loop))
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.settings_loop_default))
                Switch(checked = settings.loopDefault, onCheckedChange = { viewModel.setLoopDefault(it) })
            }
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    stringResource(R.string.settings_loop_pause_value, settings.loopPauseMs / 1000.0),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.loopPauseMs.toFloat(),
                    onValueChange = { viewModel.setLoopPause((it / 500f).roundToInt() * 500L) },
                    valueRange = 0f..LoopRules.MAX_PAUSE_MS.toFloat(),
                    steps = 19,
                )
            }

            SectionTitle(stringResource(R.string.spotify))
            SpotifySettings(container)

            SectionTitle(stringResource(R.string.settings_privacy_header))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clickable(onClick = onPrivacy)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.settings_privacy))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
            HorizontalDivider()
        }
    }
}

/** Connect or disconnect Spotify. */
@Composable
private fun SpotifySettings(container: AppContainer) {
    val spotify = container.spotify
    val connected by spotify.connected.collectAsStateWithLifecycle()
    Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.spotify_settings_intro), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(if (connected) R.string.spotify_status_connected else R.string.spotify_status_not_connected),
            style = MaterialTheme.typography.titleSmall,
        )
        if (connected) {
            OutlinedButton(onClick = spotify::disconnect, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(stringResource(R.string.spotify_disconnect))
            }
        } else {
            SpotifyConnectButton(spotify)
        }
        SpotifyChangeAppButton(spotify)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onSelect)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                title = { Text(stringResource(R.string.privacy_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.privacy_body_local), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.privacy_body_links), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.privacy_body_mic), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.privacy_body_no_analytics), style = MaterialTheme.typography.bodyLarge)
            // Placeholder: replace with the real privacy statement before release.
            Text(stringResource(R.string.privacy_todo), style = MaterialTheme.typography.bodySmall)
        }
    }
}
