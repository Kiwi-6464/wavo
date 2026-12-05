package app.geluidsbibliotheek.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.data.SpotifyRepository

private val CLIENT_ID = Regex("""\b[0-9a-fA-F]{32}\b""")

/**
 * "Connect Spotify": always tappable. It opens Spotify's own consent page in the browser. Spotify
 * only shows that page for a registered app, so when this build has no Client ID yet, it first
 * walks the person through registering one (once, about a minute) and then goes straight on.
 */
@Composable
fun SpotifyConnectButton(spotify: SpotifyRepository, modifier: Modifier = Modifier) {
    val clientId by spotify.clientId.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var setup by rememberSaveable { mutableStateOf(false) }
    Button(
        onClick = { if (clientId.isBlank()) setup = true else spotify.startLogin(context) },
        modifier = modifier.fillMaxWidth().height(52.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.spotify_connect), modifier = Modifier.padding(start = 8.dp))
    }
    if (setup) {
        SpotifySetupDialog(
            initial = clientId,
            onDone = { id ->
                spotify.setClientId(id)
                setup = false
                spotify.startLogin(context)
            },
            onDismiss = { setup = false },
        )
    }
}

/** Small text button to change the Client ID later. Hidden when the app has one built in. */
@Composable
fun SpotifyChangeAppButton(spotify: SpotifyRepository) {
    if (spotify.builtInClientId) return
    val clientId by spotify.clientId.collectAsStateWithLifecycle()
    var setup by rememberSaveable { mutableStateOf(false) }
    if (clientId.isNotBlank()) {
        TextButton(onClick = { setup = true }, modifier = Modifier.height(48.dp)) {
            Text(stringResource(R.string.spotify_change_app))
        }
    }
    if (setup) {
        SpotifySetupDialog(initial = clientId, onDone = { spotify.setClientId(it); setup = false }, onDismiss = { setup = false })
    }
}

@Composable
private fun SpotifySetupDialog(initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var id by rememberSaveable { mutableStateOf(initial) }
    val valid = CLIENT_ID.matches(id.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.spotify_setup_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(R.string.spotify_setup_why), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.spotify_setup_step1), style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard/create"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.spotify_setup_open), modifier = Modifier.padding(start = 8.dp))
                }
                Text(stringResource(R.string.spotify_setup_step2), style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = { clipboard.setText(AnnotatedString(SpotifyRepository.REDIRECT_URI)) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(SpotifyRepository.REDIRECT_URI, modifier = Modifier.padding(start = 8.dp))
                }
                Text(stringResource(R.string.spotify_setup_step3), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = id,
                    onValueChange = { id = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.spotify_client_id)) },
                    isError = id.isNotBlank() && !valid,
                    trailingIcon = {
                        androidx.compose.material3.IconButton(onClick = {
                            CLIENT_ID.find(clipboard.getText()?.text.orEmpty())?.let { id = it.value }
                        }) { Icon(Icons.Filled.ContentPaste, contentDescription = stringResource(R.string.paste_short)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(id.trim()) }, enabled = valid) { Text(stringResource(R.string.spotify_setup_continue)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
