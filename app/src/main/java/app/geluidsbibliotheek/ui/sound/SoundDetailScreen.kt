package app.geluidsbibliotheek.ui.sound

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.ui.ConfirmDialog
import app.geluidsbibliotheek.ui.NameDialog
import app.geluidsbibliotheek.ui.SoundCover
import app.geluidsbibliotheek.ui.glass
import app.geluidsbibliotheek.ui.sheetColor
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import app.geluidsbibliotheek.ui.theme.coverColor
import androidx.compose.foundation.background
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.geluidsbibliotheek.ui.SoundNotice
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import app.geluidsbibliotheek.ui.SoundViewModel
import app.geluidsbibliotheek.ui.formatDuration
import app.geluidsbibliotheek.ui.sourceLabel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundDetailScreen(
    container: AppContainer,
    soundId: Long,
    onBack: () -> Unit,
) {
    val viewModel: SoundViewModel = viewModel(
        key = "sound-$soundId",
        factory = viewModelFactory {
            initializer {
                SoundViewModel(soundId, container.sounds, container.playlists, container.settings, container.player)
            }
        },
    )
    val sound by viewModel.sound.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val waveform by viewModel.waveform.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val loop by viewModel.loop.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val playlistIds by viewModel.playlistIds.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    var showRename by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showPlaylists by rememberSaveable { mutableStateOf(false) }
    var showNewPlaylist by rememberSaveable { mutableStateOf(false) }

    val noticeText = when (notice) {
        SoundNotice.SILENCE_REMOVED -> stringResource(R.string.detail_silence_removed)
        SoundNotice.NO_SILENCE -> stringResource(R.string.detail_no_silence)
        SoundNotice.SILENCE_FAILED -> stringResource(R.string.detail_silence_failed)
        SoundNotice.RESTORED -> stringResource(R.string.detail_restored)
        SoundNotice.RENAMED -> stringResource(R.string.detail_renamed)
        null -> null
    }
    LaunchedEffect(notice) {
        if (noticeText != null) {
            snackbar.showSnackbar(noticeText)
            viewModel.consumeNotice()
        }
    }

    val current = sound
    // A soft wash of the sound's own colour behind the whole screen.
    val backdrop = Brush.verticalGradient(
        listOf(coverColor(soundId).copy(alpha = 0.45f), Color.Transparent),
        endY = 1400f,
    )
    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.background(backdrop),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (current != null) {
                        IconButton(onClick = { showRename = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.detail_rename))
                        }
                        IconButton(onClick = { showDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.detail_delete))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (current == null) return@Scaffold
        val start = draft?.first ?: current.trimStartMs
        val end = draft?.second ?: current.trimEndMs
        val clipLength = (end - start).coerceAtLeast(0L)
        val playingThis = playback.soundId == soundId && playback.hasItem
        val playhead = if (playingThis) start + playback.positionMs else null
        val trimmed = current.trimStartMs != 0L || current.trimEndMs != current.duurMs
        val positionDescription = stringResource(R.string.detail_position, formatDuration(playback.positionMs))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Cover: grows a little while this sound plays, and fades in (the prompt's fade + scale).
            val playingNow = playingThis && playback.isPlaying
            val coverScale by animateFloatAsState(if (playingNow) 1f else 0.9f, label = "coverScale")
            val coverAlpha by animateFloatAsState(if (playingNow) 1f else 0.85f, label = "coverAlpha")
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SoundCover(
                    id = current.id,
                    size = 240.dp,
                    modifier = Modifier.graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                        alpha = coverAlpha
                    },
                )
            }
            Text(
                current.naam,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.detail_info, formatDuration(current.duurMs), sourceLabel(current)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            WaveformEditor(
                peaks = waveform,
                durationMs = current.duurMs,
                startMs = start,
                endMs = end,
                playheadMs = playhead,
                onChange = { s, e -> viewModel.setDraft(s, e) },
                onCommit = { viewModel.commitDraft() },
                description = stringResource(R.string.detail_waveform_description, formatDuration(start), formatDuration(end)),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.detail_trimmed_length, formatDuration(clipLength)),
                style = MaterialTheme.typography.bodySmall,
            )

            // Playback controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { viewModel.seekBy(-10_000L) },
                    modifier = Modifier.size(48.dp),
                ) { Icon(Icons.Filled.Replay10, contentDescription = stringResource(R.string.cd_seek_back)) }
                FilledIconButton(
                    onClick = { viewModel.togglePlay() },
                    modifier = Modifier.size(76.dp),
                ) {
                    Icon(
                        imageVector = if (playingThis && playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (playingThis && playback.isPlaying) R.string.cd_pause else R.string.cd_play,
                        ),
                    )
                }
                IconButton(
                    onClick = { viewModel.seekBy(10_000L) },
                    modifier = Modifier.size(48.dp),
                ) { Icon(Icons.Filled.Forward10, contentDescription = stringResource(R.string.cd_seek_forward)) }
            }
            Slider(
                value = if (playingThis && playback.durationMs > 0) {
                    (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
                } else {
                    0f
                },
                onValueChange = { fraction ->
                    if (playingThis) viewModel.seekTo((fraction * playback.durationMs).toLong())
                },
                modifier = Modifier.height(48.dp).semantics {
                    contentDescription = positionDescription
                },
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    formatDuration(if (playingThis) playback.positionMs else 0L),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatDuration(clipLength),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Lyrics right under the player, scrolling along with the music.
            app.geluidsbibliotheek.ui.LyricsCard(container, current, playback)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.detail_loop), style = MaterialTheme.typography.titleSmall)
                Switch(
                    checked = loop,
                    onCheckedChange = { viewModel.setLoop(it) },
                )
            }

            Text(
                stringResource(R.string.detail_volume, (playback.volume * 100).roundToInt()),
                style = MaterialTheme.typography.titleSmall,
            )
            Slider(
                value = playback.volume,
                onValueChange = { viewModel.setVolume(it) },
                valueRange = 0f..1f,
                modifier = Modifier.height(48.dp),
            )

            // Trimming and silence
            Text(stringResource(R.string.detail_edit_header), style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { viewModel.removeSilence() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                }
                Text(stringResource(R.string.detail_remove_silence))
            }
            OutlinedButton(
                onClick = { viewModel.restoreOriginal() },
                enabled = trimmed,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(stringResource(R.string.detail_restore_original)) }
            Text(stringResource(R.string.detail_original_note), style = MaterialTheme.typography.bodySmall)
            app.geluidsbibliotheek.ui.SaveWavButton(container, current)

            // Playlists
            // Playlists: one clear button that opens a sheet with big rows.
            val inCount = playlistIds.size
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .glass(MaterialTheme.shapes.medium)
                    .clickable { showPlaylists = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(stringResource(R.string.detail_add_to_playlist), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (inCount == 0) stringResource(R.string.detail_in_no_playlist)
                        else pluralStringResource(R.plurals.detail_in_playlists, inCount, inCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
    }

    if (showPlaylists) {
        ModalBottomSheet(
            onDismissRequest = { showPlaylists = false },
            containerColor = sheetColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            PlaylistPicker(
                playlists = allPlaylists.map { it.id to it.naam },
                selected = playlistIds.toSet(),
                onToggle = { id, include -> viewModel.setInPlaylist(id, include) },
                onNew = { showNewPlaylist = true },
            )
        }
    }
    if (showNewPlaylist) {
        NameDialog(
            title = stringResource(R.string.playlist_new_title),
            initial = "",
            confirmLabel = stringResource(R.string.save),
            onConfirm = {
                viewModel.createPlaylistWithSound(it)
                showNewPlaylist = false
            },
            onDismiss = { showNewPlaylist = false },
        )
    }

    if (showRename && current != null) {
        NameDialog(
            title = stringResource(R.string.detail_rename),
            initial = current.naam,
            confirmLabel = stringResource(R.string.save),
            onConfirm = {
                viewModel.rename(it)
                showRename = false
            },
            onDismiss = { showRename = false },
        )
    }
    if (showDelete) {
        ConfirmDialog(
            title = stringResource(R.string.detail_delete_title),
            text = stringResource(R.string.detail_delete_body),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                showDelete = false
                viewModel.delete(onDone = onBack)
            },
            onDismiss = { showDelete = false },
        )
    }
}

/**
 * Big rows you tick on or off; the tick changes at once (it does not wait for the database),
 * so nothing jumps. TalkBack reads each row as one checkbox with its name.
 */
@Composable
private fun PlaylistPicker(
    playlists: List<Pair<Long, String>>,
    selected: Set<Long>,
    onToggle: (Long, Boolean) -> Unit,
    onNew: () -> Unit,
) {
    var local by remember(selected) { mutableStateOf(selected) }
    Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
        Text(
            stringResource(R.string.detail_add_to_playlist),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onNew)
                .padding(horizontal = 8.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.playlists_new),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
        playlists.forEach { (id, name) ->
            val checked = id in local
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .toggleable(value = checked, role = Role.Checkbox) { include ->
                        local = if (include) local + id else local - id
                        onToggle(id, include)
                    }
                    .padding(horizontal = 8.dp),
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp))
            }
        }
    }
}
