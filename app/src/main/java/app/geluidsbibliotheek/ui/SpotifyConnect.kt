package app.geluidsbibliotheek.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.spotify.sdk.android.auth.AuthorizationClient
import java.security.MessageDigest
import kotlinx.coroutines.launch

private val CLIENT_ID = Regex("""\b[0-9a-fA-F]{32}\b""")

/**
 * "Connect Spotify": always tappable. It switches to the Spotify app (already logged in) to ask
 * "Allow Wavo?", or to the consent page in a browser when Spotify is not installed. That only works
 * for a registered app, so when this build has no Client ID yet, it first
 * walks the person through registering one (once, about a minute) and then goes straight on.
 */
@Composable
fun SpotifyConnectButton(spotify: SpotifyRepository, modifier: Modifier = Modifier) {
    val clientId by spotify.clientId.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var setup by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val response = AuthorizationClient.getResponse(result.resultCode, result.data)
        scope.launch {
            val ok = spotify.finishLogin(response)
            Toast.makeText(context, if (ok) R.string.spotify_connected_toast else R.string.spotify_login_failed, Toast.LENGTH_LONG).show()
        }
    }
    fun start() {
        val activity = context.findActivity() ?: return
        val request = spotify.loginRequest() ?: return
        login.launch(AuthorizationClient.createLoginActivityIntent(activity, request))
    }
    Button(
        onClick = { if (clientId.isBlank()) setup = true else start() },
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
                start()
            },
            onDismiss = { setup = false },
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
                Text(stringResource(R.string.spotify_setup_android), style = MaterialTheme.typography.bodyMedium)
                for (value in listOf(context.packageName, signingSha1(context))) {
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(value)) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(value, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp))
                    }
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

/** SHA1 of the certificate this APK is signed with, as Spotify's dashboard wants it (AA:BB:...). */
@Suppress("DEPRECATION")
private fun signingSha1(context: Context): String {
    val pm = context.packageManager
    val cert = if (Build.VERSION.SDK_INT >= 28) {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.firstOrNull()
    } else {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
    } ?: return ""
    return MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString(":") { "%02X".format(it) }
}
