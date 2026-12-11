package app.geluidsbibliotheek.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.ui.importing.ImportJobState
import app.geluidsbibliotheek.data.SoundOrigins
import app.geluidsbibliotheek.ui.SoundGroup
import app.geluidsbibliotheek.data.SpotifyIds
import app.geluidsbibliotheek.ui.importing.ImportJobViewModel
import app.geluidsbibliotheek.ui.importing.ImportOptions
import app.geluidsbibliotheek.ui.importing.ImportStatus
import app.geluidsbibliotheek.ui.importing.togglePlay
import app.geluidsbibliotheek.ui.sheetColor
import app.geluidsbibliotheek.ui.glass
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.domain.ImportRules
import app.geluidsbibliotheek.ui.EmptyState
import app.geluidsbibliotheek.ui.LibraryViewModel
import app.geluidsbibliotheek.ui.SortMode
import app.geluidsbibliotheek.ui.SourceFilter
import app.geluidsbibliotheek.ui.SoundRow
import app.geluidsbibliotheek.ui.theme.LogoGradient
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.text.style.TextOverflow
import app.geluidsbibliotheek.data.SoundEntity
import app.geluidsbibliotheek.ui.SoundCover

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenSound: (Long) -> Unit,
    onRecord: () -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    val viewModel: LibraryViewModel = viewModel(
        factory = viewModelFactory { initializer { LibraryViewModel(container.sounds) { SoundOrigins.get(appContext, it) ?: if (SpotifyIds.fromSpotify(appContext, it)) "spotify" else null } } },
    )
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val playback by container.player.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val noLinkText = stringResource(R.string.paste_no_link)
    val context = LocalContext.current
    val importJob: ImportJobViewModel = viewModel(
        factory = viewModelFactory { initializer { ImportJobViewModel(context.applicationContext, container) } },
    )
    val importState by importJob.state.collectAsStateWithLifecycle()
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    // Blocks with more than 5 sounds show 5; "show all" opens one block (names joined by commas, so it survives rotation).
    var openedBlocks by rememberSaveable { mutableStateOf("") }

    // A pasted link is downloaded the same way as a shared one, with its progress in the sheet.
    val pasteLink: () -> Unit = {
        val url = ImportRules.findUrl(clipboard.getText()?.text)
        if (url != null) {
            importJob.start(emptyList(), url)
            sheetOpen = true
        } else {
            scope.launch { snackbar.showSnackbar(noLinkText) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) importJob.start(uris, null)
    }
    val openSheet = {
        importJob.reset()
        sheetOpen = true
    }

    if (sheetOpen) {
        DisposableEffect(Unit) {
            importJob.visible = true
            onDispose { importJob.visible = false }
        }
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = sheetColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
                if (importState == ImportJobState.Idle) {
                    ImportOptions(
                        onPaste = pasteLink,
                        onPickFile = { picker.launch(arrayOf("audio/*", "video/*", "text/csv", "text/comma-separated-values", "application/csv", "text/plain")) },
                        onRecord = {
                            sheetOpen = false
                            onRecord()
                        },
                        onLink = { importJob.start(emptyList(), it) },
                    )
                } else {
                    ImportStatus(
                        state = importState,
                        playback = playback,
                        onPlay = container::togglePlay,
                        onClose = { sheetOpen = false },
                        onAnother = importJob::reset,
                        onAddSongs = importJob::importSongs,
                                below = {
                            app.geluidsbibliotheek.ui.SaveWavButton(container, it)
                        },
                    )
                }
            }
        }
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = openSheet,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.import_button)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 96.dp), // clear of the floating button
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                ) {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    if (ui.totalCount > 0) SortButton(current = ui.sort, onSelect = viewModel::setSort)
                }
            }
            item { PasteCard(onPaste = pasteLink) }

            if (ui.totalCount > 0) {
                item {
                    TextField(
                        value = ui.query,
                        onValueChange = viewModel::setQuery,
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = { Text(stringResource(R.string.library_search)) },
                        shape = CircleShape,
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).glass(CircleShape),
                    )
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(SourceFilter.entries) { filter ->
                            FilterChip(
                                selected = ui.filter == filter,
                                onClick = { viewModel.setFilter(filter) },
                                label = { Text(stringResource(filterLabel(filter))) },
                                modifier = Modifier.height(40.dp),
                            )
                        }
                    }
                }
            }

            // Recently added, as big covers: only on the plain view, not while searching or filtering.
            val showRecent = ui.query.isBlank() && ui.filter == SourceFilter.ALL && ui.items.size >= 3
            if (showRecent) {
                item { SectionTitle(stringResource(R.string.library_recent)) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(ui.items.sortedByDescending { it.toegevoegdOp }.take(8), key = { "recent-${it.id}" }) { sound ->
                            val isThis = playback.soundId == sound.id && playback.hasItem
                            RecentTile(
                                sound = sound,
                                isPlaying = isThis && playback.isPlaying,
                                onOpen = { onOpenSound(sound.id) },
                                onPlay = { container.togglePlay(sound) },
                            )
                        }
                    }
                }
                item { SectionTitle(stringResource(R.string.library_all_sounds)) }
            }

            when {
                !ui.loaded -> Unit
                ui.totalCount == 0 -> item {
                    EmptyState(
                        title = stringResource(R.string.library_empty_title),
                        body = stringResource(R.string.library_empty_body),
                        actionLabel = stringResource(R.string.library_empty_action),
                        onAction = openSheet,
                    )
                }
                ui.items.isEmpty() -> item {
                    EmptyState(
                        title = stringResource(R.string.library_no_results_title),
                        body = stringResource(R.string.library_no_results_body),
                    )
                }
                // One block per origin (TikTok, Instagram, Spotify, ...), newest first inside each block.
                else -> ui.groups.forEach { (group, sounds) ->
                    val searching = ui.query.isNotBlank() // a search shows every match
                    val open = searching || group.name in openedBlocks.split(',')
                    val collapsible = sounds.size > COLLAPSED_COUNT && !searching
                    item(key = "group-${group.name}") { SectionTitle("${stringResource(groupLabel(group))} · ${sounds.size}") }
                    items(if (open) sounds else sounds.take(COLLAPSED_COUNT), key = { it.id }) { sound ->
                        val isThis = playback.soundId == sound.id && playback.hasItem
                        SoundRow(
                            sound = sound,
                            isPlaying = isThis && playback.isPlaying,
                            onClick = { onOpenSound(sound.id) },
                            onPlay = { container.togglePlay(sound) },
                        )
                    }
                    if (collapsible) {
                        item(key = "more-${group.name}") {
                            TextButton(
                                onClick = {
                                    val names = openedBlocks.split(',').filter { it.isNotEmpty() }
                                    openedBlocks = (if (group.name in names) names - group.name else names + group.name).joinToString(",")
                                },
                                modifier = Modifier.padding(horizontal = 12.dp).height(48.dp),
                            ) {
                                Text(if (open) stringResource(R.string.group_show_less) else stringResource(R.string.group_show_all, sounds.size))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val COLLAPSED_COUNT = 5

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** A compact cover with a small play button on it; the title underneath. */
@Composable
private fun RecentTile(sound: SoundEntity, isPlaying: Boolean, onOpen: () -> Unit, onPlay: () -> Unit) {
    Column(modifier = Modifier.width(104.dp).clickable(onClickLabel = sound.naam, onClick = onOpen)) {
        Box {
            SoundCover(id = sound.id, size = 104.dp)
            FilledIconButton(
                onClick = onPlay,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF111114),
                ),
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(40.dp),
            ) {
                Icon(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.cd_pause_sound else R.string.cd_play_sound,
                        sound.naam,
                    ),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            sound.naam,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** The quickest way in: copy a TikTok link, tap once, done. One slim row, so the list starts high. */
@Composable
private fun PasteCard(onPaste: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.background(LogoGradient).padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    stringResource(R.string.library_paste_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(
                    stringResource(R.string.library_paste_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onPaste,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF111114), // 18:1 on white
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.paste_short), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun SortButton(current: SortMode, onSelect: (SortMode) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.sort_label))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SortMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(stringResource(sortLabel(mode))) },
                    leadingIcon = { RadioButton(selected = mode == current, onClick = null) },
                    onClick = {
                        onSelect(mode)
                        open = false
                    },
                )
            }
        }
    }
}

private fun filterLabel(filter: SourceFilter): Int = when (filter) {
    SourceFilter.ALL -> R.string.filter_all
    SourceFilter.SHARE -> R.string.source_share
    SourceFilter.FILE -> R.string.source_file
    SourceFilter.RECORDING -> R.string.source_recording
}

private fun groupLabel(group: SoundGroup): Int = when (group) {
    SoundGroup.TIKTOK -> R.string.filter_tiktok
    SoundGroup.INSTAGRAM -> R.string.filter_instagram
    SoundGroup.SPOTIFY -> R.string.group_spotify
    SoundGroup.LINKS -> R.string.group_links
    SoundGroup.FILES -> R.string.group_files
    SoundGroup.RECORDINGS -> R.string.group_recordings
}

private fun sortLabel(mode: SortMode): Int = when (mode) {
    SortMode.NAME -> R.string.sort_name
    SortMode.ADDED -> R.string.sort_added
    SortMode.DURATION -> R.string.sort_duration
}
