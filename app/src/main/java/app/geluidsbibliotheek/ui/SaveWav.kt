package app.geluidsbibliotheek.ui

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.data.SoundEntity
import kotlinx.coroutines.launch

/** "Save as WAV": writes the sound to Music/Wavo so any other app (editors, DAWs) can use it. */
@Composable
fun SaveWavButton(container: AppContainer, sound: SoundEntity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(sound.id) { mutableStateOf(false) }
    OutlinedButton(
        onClick = {
            busy = true
            scope.launch {
                val text = try {
                    context.getString(R.string.wav_saved, container.sounds.exportWav(sound))
                } catch (e: Exception) {
                    Log.e("GB.Wav", "WAV export failed", e)
                    context.getString(R.string.wav_failed)
                }
                busy = false
                Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().height(48.dp),
    ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        else Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.wav_save), modifier = Modifier.padding(start = 8.dp))
    }
}
