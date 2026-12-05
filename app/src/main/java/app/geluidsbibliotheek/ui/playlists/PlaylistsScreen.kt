package app.geluidsbibliotheek.ui.playlists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.ui.EmptyState
import app.geluidsbibliotheek.ui.NameDialog
import app.geluidsbibliotheek.ui.PlaylistCover
import app.geluidsbibliotheek.ui.PlaylistsViewModel
import app.geluidsbibliotheek.ui.glass

/** Playlists as a grid of covers, with a "new playlist" tile first. */
@Composable
fun PlaylistsScreen(
    container: AppContainer,
    onOpen: (Long) -> Unit,
) {
    val viewModel: PlaylistsViewModel = viewModel(
        factory = viewModelFactory { initializer { PlaylistsViewModel(container.playlists) } },
    )
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val covers by viewModel.coverIds.collectAsStateWithLifecycle()
    var showNew by rememberSaveable { mutableStateOf(false) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                stringResource(R.string.playlists_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 2.dp).semantics { heading() },
            )
        }
        if (summaries.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = stringResource(R.string.playlists_empty_title),
                    body = stringResource(R.string.playlists_empty_body),
                    actionLabel = stringResource(R.string.playlists_new),
                    onAction = { showNew = true },
                )
            }
        } else {
            item(key = "new") { NewTile(onClick = { showNew = true }) }
            items(summaries, key = { it.id }) { playlist ->
                Column(
                    modifier = Modifier
                        .clickable(role = Role.Button, onClickLabel = playlist.naam) { onOpen(playlist.id) }
                        .semantics(mergeDescendants = true) {},
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        PlaylistCover(covers[playlist.id].orEmpty(), maxWidth)
                    }
                    Text(
                        playlist.naam,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        pluralStringResource(R.plurals.playlist_sound_count, playlist.aantal, playlist.aantal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showNew) {
        NameDialog(
            title = stringResource(R.string.playlist_new_title),
            initial = "",
            confirmLabel = stringResource(R.string.create),
            onConfirm = {
                viewModel.create(it)
                showNew = false
            },
            onDismiss = { showNew = false },
        )
    }
}

@Composable
private fun NewTile(onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).glass(MaterialTheme.shapes.large),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp).glass(CircleShape)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }
        Text(
            stringResource(R.string.playlists_new),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
