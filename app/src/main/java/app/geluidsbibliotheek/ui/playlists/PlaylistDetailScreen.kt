package app.geluidsbibliotheek.ui.playlists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.data.PlaylistEntry
import app.geluidsbibliotheek.ui.ConfirmDialog
import app.geluidsbibliotheek.ui.EmptyState
import app.geluidsbibliotheek.ui.NameDialog
import app.geluidsbibliotheek.ui.PlaylistDetailViewModel
import app.geluidsbibliotheek.ui.formatDuration
import app.geluidsbibliotheek.ui.PlaylistCover
import app.geluidsbibliotheek.ui.SoundCover
import app.geluidsbibliotheek.ui.glass
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

private val RowHeight = 64.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    container: AppContainer,
    playlistId: Long,
    onBack: () -> Unit,
    onOpenSound: (Long) -> Unit,
) {
    val viewModel: PlaylistDetailViewModel = viewModel(
        key = "playlist-$playlistId",
        factory = viewModelFactory {
            initializer { PlaylistDetailViewModel(playlistId, container.playlists, container.player) }
        },
    )
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val repeatAll by viewModel.repeatAll.collectAsStateWithLifecycle()
    val shuffle by viewModel.shuffle.collectAsStateWithLifecycle()
    var showRename by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (playlist != null) {
                        IconButton(onClick = { showRename = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.playlist_rename))
                        }
                        IconButton(onClick = { showDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.playlist_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    PlaylistCover(entries.take(4).map { it.soundId }.let { if (it.size < 4) it.take(1) else it }, 188.dp)
                    Text(
                        playlist?.naam.orEmpty(),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp).semantics { heading() },
                    )
                    Text(
                        pluralStringResource(R.plurals.playlist_sound_count, entries.size, entries.size) +
                            if (entries.isNotEmpty()) " · " + formatDuration(entries.sumOf { it.duurMs }) else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (entries.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                        ) {
                            IconToggleButton(
                                checked = shuffle,
                                onCheckedChange = viewModel::setShuffle,
                                modifier = Modifier.size(52.dp).glass(CircleShape),
                            ) {
                                Icon(
                                    Icons.Filled.Shuffle,
                                    contentDescription = stringResource(R.string.playlist_shuffle),
                                    tint = if (shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                )
                            }
                            FilledIconButton(onClick = { viewModel.playAll() }, modifier = Modifier.size(72.dp)) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.playlist_play_all),
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                            IconToggleButton(
                                checked = repeatAll,
                                onCheckedChange = viewModel::setRepeatAll,
                                modifier = Modifier.size(52.dp).glass(CircleShape),
                            ) {
                                Icon(
                                    Icons.Filled.Repeat,
                                    contentDescription = stringResource(R.string.playlist_repeat),
                                    tint = if (repeatAll) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                )
                            }
                        }
                    }
                }
            }
            if (entries.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.playlist_empty_title),
                        body = stringResource(R.string.playlist_empty_body),
                    )
                }
            } else {
                item {
                    Text(
                        stringResource(R.string.playlist_reorder_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
                itemsIndexed(entries, key = { _, it -> it.itemId }) { index, entry ->
                    PlaylistRow(
                        entry = entry,
                        isFirst = index == 0,
                        isLast = index == entries.lastIndex,
                        onNudge = { delta ->
                            viewModel.nudge(entry.itemId, delta)
                            viewModel.saveOrder()
                        },
                        onDragNudge = { delta -> viewModel.nudge(entry.itemId, delta) },
                        onDragEnd = { viewModel.saveOrder() },
                        onRemove = { viewModel.removeEntry(entry.itemId) },
                        onOpen = { onOpenSound(entry.soundId) },
                    )
                }
            }
        }
    }

    if (showRename && playlist != null) {
        NameDialog(
            title = stringResource(R.string.playlist_rename),
            initial = playlist?.naam.orEmpty(),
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
            title = stringResource(R.string.playlist_delete_title),
            text = stringResource(R.string.playlist_delete_body),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                showDelete = false
                viewModel.delete(onDone = onBack)
            },
            onDismiss = { showDelete = false },
        )
    }
}

/** One sound in the playlist: drag handle, cover, name, and a menu to move or remove it. */
@Composable
private fun PlaylistRow(
    entry: PlaylistEntry,
    isFirst: Boolean,
    isLast: Boolean,
    onNudge: (Int) -> Unit,
    onDragNudge: (Int) -> Unit,
    onDragEnd: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
) {
    val density = LocalDensity.current
    val rowPx = with(density) { (RowHeight + 8.dp).toPx() }
    var accumulated by remember { mutableFloatStateOf(0f) }
    val currentNudge by rememberUpdatedState(onDragNudge)
    val currentDragEnd by rememberUpdatedState(onDragEnd)
    var menu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .height(RowHeight)
            .glass(MaterialTheme.shapes.medium)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Drag handle: drag up or down to move the sound. Up/down buttons do the same for TalkBack.
        Icon(
            imageVector = Icons.Filled.DragHandle,
            contentDescription = stringResource(R.string.cd_drag_handle),
            modifier = Modifier
                .size(48.dp)
                .padding(12.dp)
                .pointerInput(entry.itemId) {
                    detectDragGestures(
                        onDragStart = { accumulated = 0f },
                        onDrag = { change, drag ->
                            change.consume()
                            accumulated += drag.y
                            if (accumulated > rowPx) {
                                currentNudge(1)
                                accumulated -= rowPx
                            } else if (accumulated < -rowPx) {
                                currentNudge(-1)
                                accumulated += rowPx
                            }
                        },
                        onDragEnd = { currentDragEnd() },
                        onDragCancel = { currentDragEnd() },
                    )
                },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(onClick = onOpen)
                .semantics(mergeDescendants = true) {},
        ) {
            SoundCover(entry.soundId, 44.dp)
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(entry.naam, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    formatDuration(entry.duurMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_more_options, entry.naam))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (!isFirst) DropdownMenuItem(
                    text = { Text(stringResource(R.string.cd_move_up)) },
                    leadingIcon = { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null) },
                    onClick = { menu = false; onNudge(-1) },
                )
                if (!isLast) DropdownMenuItem(
                    text = { Text(stringResource(R.string.cd_move_down)) },
                    leadingIcon = { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null) },
                    onClick = { menu = false; onNudge(1) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.cd_remove_from_playlist)) },
                    leadingIcon = { Icon(Icons.Filled.Clear, contentDescription = null) },
                    onClick = { menu = false; onRemove() },
                )
            }
        }
    }
}
