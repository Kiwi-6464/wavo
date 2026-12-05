package app.geluidsbibliotheek.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.data.SoundEntity
import app.geluidsbibliotheek.data.SoundSource
import app.geluidsbibliotheek.data.SpotifyPlaylist
import app.geluidsbibliotheek.data.SpotifyTrack
import app.geluidsbibliotheek.domain.SpotifyMatch
import kotlinx.coroutines.launch

private sealed interface Lookup {
    data object Searching : Lookup
    data object NoResult : Lookup
    data object Error : Lookup
    data class Found(val track: SpotifyTrack) : Lookup
}

/**
 * Below a downloaded sound: looks the song up on Spotify and offers to add it to one of the
 * person's playlists. Shows nothing for files and recordings, which have no song name.
 */
@Composable
fun SpotifyCard(container: AppContainer, sound: SoundEntity, modifier: Modifier = Modifier) {
    if (SoundSource.fromKey(sound.bron) != SoundSource.LINK) return
    val spotify = container.spotify
    val connected by spotify.connected.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val searchable = SpotifyMatch.shouldSearch(sound.liedTitel)
    var lookup by remember(sound.id) { mutableStateOf<Lookup>(Lookup.Searching) }
    var playlists by remember(sound.id) { mutableStateOf<List<SpotifyPlaylist>?>(null) }
    var picking by remember(sound.id) { mutableStateOf(false) }
    var addedTo by remember(sound.id) { mutableStateOf<String?>(null) }
    var busy by remember(sound.id) { mutableStateOf(false) }
    var failed by remember(sound.id) { mutableStateOf(false) }

    LaunchedEffect(sound.id, connected, searchable) {
        if (!connected || !searchable) return@LaunchedEffect
        lookup = Lookup.Searching
        lookup = try {
            val title = sound.liedTitel!!
            val track = spotify.searchTrack(SpotifyMatch.query(title, sound.liedArtiest))
            if (track != null && SpotifyMatch.isSimilar(title, sound.liedArtiest, track.title, track.artists)) Lookup.Found(track)
            else Lookup.NoResult
        } catch (e: Exception) {
            Lookup.Error
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.spotify), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
        }
        val live = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        when {
            !searchable -> Text(stringResource(R.string.spotify_no_results), style = MaterialTheme.typography.bodyLarge, modifier = live)
            !connected -> {
                Text(
                    stringResource(R.string.spotify_connect_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SpotifyConnectButton(spotify)
            }
            else -> when (val l = lookup) {
                Lookup.Searching -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.spotify_searching), modifier = Modifier.padding(start = 10.dp).then(live))
                }
                Lookup.NoResult -> Text(stringResource(R.string.spotify_no_results), style = MaterialTheme.typography.bodyLarge, modifier = live)
                Lookup.Error -> Text(stringResource(R.string.spotify_error), style = MaterialTheme.typography.bodyMedium, modifier = live)
                is Lookup.Found -> {
                    Column(modifier = live) {
                        Text(stringResource(R.string.spotify_found), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(l.track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(l.track.artists.joinToString(", "), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val added = addedTo
                    when {
                        added != null -> Row(verticalAlignment = Alignment.CenterVertically, modifier = live) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.spotify_added, added), modifier = Modifier.padding(start = 8.dp))
                        }
                        !picking -> Button(
                            onClick = {
                                picking = true
                                failed = false
                                if (playlists == null) scope.launch {
                                    playlists = try { spotify.myPlaylists() } catch (e: Exception) { failed = true; null }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.spotify_add), modifier = Modifier.padding(start = 8.dp))
                        }
                        failed -> Text(stringResource(R.string.spotify_error), modifier = live)
                        playlists == null || busy -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        playlists!!.isEmpty() -> Text(stringResource(R.string.spotify_no_playlists), modifier = live)
                        else -> {
                            Text(stringResource(R.string.spotify_pick_playlist), style = MaterialTheme.typography.labelLarge)
                            Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                                playlists!!.forEach { p ->
                                    Text(
                                        p.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                busy = true
                                                scope.launch {
                                                    try {
                                                        spotify.addToPlaylist(p.id, l.track.uri)
                                                        addedTo = p.name
                                                    } catch (e: Exception) {
                                                        failed = true
                                                    }
                                                    busy = false
                                                }
                                            }
                                            .padding(vertical = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
