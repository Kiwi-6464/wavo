package app.geluidsbibliotheek.ui.importing

import kotlinx.coroutines.flow.first
import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.audio.PlaybackUi
import app.geluidsbibliotheek.data.ImportError
import app.geluidsbibliotheek.data.ImportException
import app.geluidsbibliotheek.data.SoundEntity
import app.geluidsbibliotheek.data.SoundSource
import app.geluidsbibliotheek.domain.ImportRules
import app.geluidsbibliotheek.domain.PlaylistCsv
import app.geluidsbibliotheek.domain.SpotifyCollection
import app.geluidsbibliotheek.domain.SpotifyLink
import app.geluidsbibliotheek.domain.SpotifySong
import app.geluidsbibliotheek.importing.BatchJob
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role
import app.geluidsbibliotheek.ui.SoundCover
import app.geluidsbibliotheek.ui.glass
import app.geluidsbibliotheek.ui.importErrorText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Where an import stands. Shared by the share card and the in-app "add" sheet. */
sealed interface ImportJobState {
    data object Idle : ImportJobState
    data class Working(val downloading: Boolean) : ImportJobState
    data class Done(val sound: SoundEntity, val count: Int) : ImportJobState
    data class Failed(val error: ImportError) : ImportJobState
    data object NoLink : ImportJobState
    /** A Spotify playlist or album: the person picks which songs to add. */
    data class Picking(val collection: SpotifyCollection) : ImportJobState
    data class BatchStarted(val count: Int, val name: String) : ImportJobState
}

/**
 * Runs imports in the app scope, so they finish even when the sheet or card is closed.
 * If nothing is showing the result by then, a short toast tells the person.
 */
class ImportJobViewModel(private val app: Context, private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<ImportJobState>(ImportJobState.Idle)
    val state: StateFlow<ImportJobState> = _state

    @Volatile
    var visible = true

    /** Starts at most once per job; [uris] are files, [text] may hold a link. */
    fun start(uris: List<Uri>, text: String?) {
        if (_state.value is ImportJobState.Working) return
        // An exported playlist (CSV): the song picker, with every song in the file.
        if (uris.size == 1 && isCsv(uris[0])) {
            _state.value = ImportJobState.Working(downloading = false)
            container.scope.launch {
                _state.value = readCsv(uris[0])?.let { ImportJobState.Picking(it) } ?: ImportJobState.Failed(ImportError.UNREADABLE)
            }
            return
        }
        val url = ImportRules.findUrl(text)
        if (uris.isEmpty() && url == null) {
            _state.value = ImportJobState.NoLink
            return
        }
        _state.value = ImportJobState.Working(downloading = uris.isEmpty())
        container.scope.launch {
            // A shared Spotify playlist or album opens the song picker instead of a single download.
            if (uris.isEmpty() && SpotifyLink.isSpotify(url!!)) {
                container.sounds.spotifyCollection(url)?.let {
                    _state.value = ImportJobState.Picking(it)
                    return@launch
                }
            }
            val result = run(uris, url)
            _state.value = result
            if (!visible) {
                val message = when (result) {
                    is ImportJobState.Done -> app.getString(R.string.share_saved_toast, result.sound.naam)
                    is ImportJobState.Failed -> app.getString(importErrorText(result.error))
                    else -> null
                }
                message?.let { Toast.makeText(app, it, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun displayName(uri: Uri): String = runCatching {
        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

    private fun isCsv(uri: Uri): Boolean =
        app.contentResolver.getType(uri) in setOf("text/csv", "text/comma-separated-values", "application/csv") ||
            displayName(uri).endsWith(".csv", ignoreCase = true)

    private suspend fun readCsv(uri: Uri) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val bytes = app.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(MAX_CSV_BYTES) } ?: return@withContext null
            PlaylistCsv.parse(bytes.toString(Charsets.UTF_8), displayName(uri).substringBeforeLast('.'))
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the playlist file", e)
            null
        }
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < max) {
            val n = read(buf, 0, minOf(buf.size, max - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Downloads the chosen songs in the background into a new Wavo playlist named after the Spotify one. */
    fun importSongs(collection: SpotifyCollection, songs: List<SpotifySong>) {
        if (songs.isEmpty()) return
        container.batch.enqueue(app, BatchJob(collection.name, songs))
        _state.value = ImportJobState.BatchStarted(songs.size, collection.name)
    }

    fun reset() {
        if (_state.value !is ImportJobState.Working) _state.value = ImportJobState.Idle
    }

    private suspend fun run(uris: List<Uri>, url: String?): ImportJobState {
        var firstError: ImportError? = null
        val ids = mutableListOf<Long>()
        val jobs: List<suspend () -> Long> = if (uris.isNotEmpty()) {
            uris.map { uri -> suspend { container.sounds.importUri(uri, SoundSource.SHARE) } }
        } else {
            listOf(suspend { container.sounds.importFromLink(url!!) })
        }
        for (job in jobs) {
            try {
                ids += job()
            } catch (e: ImportException) {
                if (firstError == null) firstError = e.error
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected import failure", e)
                if (firstError == null) firstError = if (uris.isEmpty()) ImportError.DOWNLOAD else ImportError.UNREADABLE
            }
        }
        val last = ids.lastOrNull()?.let { container.sounds.get(it) }
        return if (last != null) ImportJobState.Done(last, ids.size) else ImportJobState.Failed(firstError ?: ImportError.UNREADABLE)
    }

    override fun onCleared() {
        visible = false
    }

    private companion object {
        const val TAG = "GB.Import"
        const val MAX_CSV_BYTES = 10 * 1024 * 1024
    }
}

/** The three ways to add a sound, as big clear rows, plus a field to type a link. */
@Composable
fun ImportOptions(
    onPaste: () -> Unit,
    onPickFile: () -> Unit,
    onRecord: () -> Unit,
    onLink: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.import_sheet_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        OptionRow(Icons.Filled.ContentPaste, stringResource(R.string.paste_link), stringResource(R.string.import_paste_hint), onPaste)
        OptionRow(Icons.Filled.FolderOpen, stringResource(R.string.import_pick_file), stringResource(R.string.import_explain_file), onPickFile)
        OptionRow(Icons.Filled.Mic, stringResource(R.string.import_record), stringResource(R.string.import_explain_record), onRecord)

        var link by rememberSaveable { mutableStateOf("") }
        val url = ImportRules.findUrl(link)
        val submit = { url?.let { onLink(it); link = "" } }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                singleLine = true,
                label = { Text(stringResource(R.string.import_link_label)) },
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                modifier = Modifier.weight(1f),
            )
            FilledIconButton(
                onClick = { submit() },
                enabled = url != null,
                modifier = Modifier.padding(start = 8.dp).size(56.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.import_link_download))
            }
        }
        Text(
            stringResource(R.string.import_explain_limits),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OptionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .glass(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).glass(CircleShape),
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

/**
 * Progress, success or a problem. The play button follows the real player, so it shows pause
 * while this sound plays. [onOpenApp] is only given on the share card.
 */
@Composable
fun ImportStatus(
    state: ImportJobState,
    playback: PlaybackUi,
    onPlay: (SoundEntity) -> Unit,
    onClose: () -> Unit,
    onAnother: (() -> Unit)? = null,
    onOpenApp: (() -> Unit)? = null,
    /** Extra content under a saved sound, such as the Spotify suggestion. */
    below: @Composable (SoundEntity) -> Unit = {},
    onAddSongs: (SpotifyCollection, List<SpotifySong>) -> Unit = { _, _ -> },
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (state) {
            ImportJobState.Idle -> Unit
            is ImportJobState.Working -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(56.dp), strokeWidth = 4.dp)
                    Column(modifier = Modifier.padding(start = 16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                        Text(
                            stringResource(if (state.downloading) R.string.share_working_link else R.string.share_working_file),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            stringResource(R.string.share_working_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(stringResource(R.string.share_hide))
                }
            }
            is ImportJobState.Done -> {
                val sound = state.sound
                val playingThis = playback.soundId == sound.id && playback.hasItem && playback.isPlaying
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SoundCover(sound.id, 72.dp)
                    Column(modifier = Modifier.padding(start = 16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                        Text(
                            if (state.count > 1) pluralStringResource(R.plurals.import_added, state.count, state.count)
                            else stringResource(R.string.share_saved_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(sound.naam, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        sound.makerNaam?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onPlay(sound) }, modifier = Modifier.weight(1f).height(52.dp)) {
                        Icon(if (playingThis) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                        Text(
                            stringResource(if (playingThis) R.string.cd_pause else R.string.cd_play),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    when {
                        onOpenApp != null -> OutlinedButton(onClick = onOpenApp, modifier = Modifier.weight(1f).height(52.dp)) {
                            Text(stringResource(R.string.share_open_app))
                        }
                        onAnother != null -> OutlinedButton(onClick = onAnother, modifier = Modifier.weight(1f).height(52.dp)) {
                            Text(stringResource(R.string.import_another_short))
                        }
                    }
                }
                below(sound)
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(stringResource(R.string.share_done))
                }
            }
            is ImportJobState.Failed -> Problem(stringResource(importErrorText(state.error)), onClose, onAnother)
            ImportJobState.NoLink -> Problem(stringResource(R.string.import_link_only), onClose, onAnother)
            is ImportJobState.Picking -> SongPicker(state.collection, onAdd = { onAddSongs(state.collection, it) }, onClose = onClose)
            is ImportJobState.BatchStarted -> {
                Column(modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(stringResource(R.string.batch_started_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.batch_started_body, state.count, state.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.share_done)) }
            }
        }
    }
}

/** Checkbox list of a Spotify playlist's songs, all ticked; "Add N songs" downloads the ticked ones. */
@Composable
private fun SongPicker(collection: SpotifyCollection, onAdd: (List<SpotifySong>) -> Unit, onClose: () -> Unit) {
    val songs = collection.songs
    var chosen by remember(collection) { mutableStateOf(songs.indices.toSet()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // The progress notification needs permission on Android 13+; the download runs either way.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onAdd(songs.filterIndexed { i, _ -> i in chosen })
    }
    Text(collection.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.picker_selected, chosen.size, songs.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { chosen = if (chosen.size == songs.size) emptySet() else songs.indices.toSet() }) {
            Text(stringResource(if (chosen.size == songs.size) R.string.picker_none else R.string.picker_all))
        }
    }
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
        itemsIndexed(songs) { i, song ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .toggleable(value = i in chosen, role = Role.Checkbox) { on -> chosen = if (on) chosen + i else chosen - i },
            ) {
                Checkbox(checked = i in chosen, onCheckedChange = null)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    song.artist?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    if (collection.capped) {
        Text(stringResource(R.string.picker_limit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(
        onClick = {
            val needsAsk = android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS,
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            if (needsAsk) askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else onAdd(songs.filterIndexed { i, _ -> i in chosen })
        },
        enabled = chosen.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) { Text(pluralStringResource(R.plurals.picker_add, chosen.size, chosen.size)) }
    TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.cancel)) }
}

@Composable
private fun Problem(text: String, onClose: () -> Unit, onAnother: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(40.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onAnother != null) {
            OutlinedButton(onClick = onAnother, modifier = Modifier.weight(1f).height(52.dp)) {
                Text(stringResource(R.string.import_try_again))
            }
        }
        Button(onClick = onClose, modifier = Modifier.weight(1f).height(52.dp)) {
            Text(stringResource(R.string.share_close))
        }
    }
}

/** Plays the sound, or pauses it when it is already playing. */
fun AppContainer.togglePlay(sound: SoundEntity) {
    val now = player.state.value
    if (now.soundId == sound.id && now.hasItem) player.togglePlayPause()
    else scope.launch {
        // Use the "repeat by default" setting, like the sound's own screen does.
        val s = settings.settings.first()
        player.playSound(sound, loop = s.loopDefault, pauseMs = s.loopPauseMs)
    }
}
