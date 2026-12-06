package app.geluidsbibliotheek.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.audio.PlaybackUi
import app.geluidsbibliotheek.data.SoundEntity
import app.geluidsbibliotheek.data.SpotifyIds
import app.geluidsbibliotheek.domain.Lyrics
import app.geluidsbibliotheek.domain.LyricsParser
import app.geluidsbibliotheek.domain.SpotifyMatch
import kotlin.math.abs

/** A sound counts as the whole song when it is this close to the song's length: then lyrics sync by themselves. */
private const val FULL_SONG_TOLERANCE_MS = 1_500L

/** Spotify-like lyrics panel: always white text on a dark coloured card, in light and dark theme. */
private val PanelBrush = Brush.verticalGradient(listOf(Color(0xFF3B3B47), Color(0xFF1B1B22)))

/**
 * Lyrics like Spotify: big lines, the line being sung bright and the rest dimmed, scrolling along.
 * A full song syncs by itself. A TikTok sound is only a piece of the song: Wavo compares it once with the
 * original song to find where it starts. When that is not clear (sped up, edited), one tap on the line
 * you hear sets it; a tap always means "this line is playing now", so a mistake is fixed by tapping again.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LyricsCard(container: AppContainer, sound: SoundEntity, playback: PlaybackUi, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("lyrics", Context.MODE_PRIVATE) }
    // v2: offsets from before always-compare could be ~3 s off; start clean.
    val offsetKey = "offset2_${sound.id}"
    val triedKey = "auto3_${sound.id}" // v3: new comparison, earlier failures get another try
    val knownSpotifyId = remember(sound.id) { SpotifyIds.get(context, sound.id) }
    if (!SpotifyMatch.shouldSearch(sound.liedTitel) && knownSpotifyId == null) return

    var loaded by remember(sound.id) { mutableStateOf(false) }
    var lyrics by remember(sound.id) { mutableStateOf<Lyrics?>(null) }
    var song by remember(sound.id) { mutableStateOf<Pair<String, String?>?>(null) }
    var savedOffset by remember(sound.id) { mutableStateOf(if (prefs.contains(offsetKey)) prefs.getLong(offsetKey, 0L) else null) }
    var syncing by remember(sound.id) { mutableStateOf(false) }
    var autoFailed by remember(sound.id) { mutableStateOf(prefs.getBoolean(triedKey, false)) }

    LaunchedEffect(sound.id) {
        // Title and artist: the exact Spotify track when known, otherwise the song info TikTok gave.
        val named = knownSpotifyId?.let { container.spotify.trackById(it) }?.let { it.title to it.artists.firstOrNull() }
            ?: sound.liedTitel?.let { it to sound.liedArtiest }
        song = named
        lyrics = named?.let { (title, artist) -> container.lyrics.find(title, artist) }
        loaded = true
    }

    val l = lyrics
    val fullSong = l != null && l.synced && abs(sound.duurMs - l.songDurationMs) <= FULL_SONG_TOLERANCE_MS
    // Song time = position in the file + offset. A same-length file can still have another intro
    // (seen: ~3 s), so even a full song is compared first; 0 is only the fallback.
    val offset = savedOffset ?: if (fullSong && (autoFailed || syncing)) 0L else null

    LaunchedEffect(sound.id, l) {
        val named = song
        if (l == null || !l.synced || savedOffset != null || autoFailed || named == null) return@LaunchedEffect
        syncing = true
        val found = container.lyrics.autoSync(container.scope, sound, l, named.first, named.second)
        syncing = false
        if (found != null) {
            prefs.edit().putLong(offsetKey, found).apply()
            savedOffset = found
        } else {
            prefs.edit().putBoolean(triedKey, true).apply() // the download is heavy: try once per sound
            autoFailed = true
        }
    }

    val playingThis = playback.soundId == sound.id && playback.hasItem
    val filePosition = sound.trimStartMs + playback.positionMs
    val current = if (l != null && l.synced && offset != null && playingThis) LyricsParser.current(l.lines, filePosition + offset) else -1

    val list = rememberLazyListState()
    LaunchedEffect(current) { if (current >= 0) list.animateScrollToItem((current - 1).coerceAtLeast(0)) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .background(PanelBrush, RoundedCornerShape(20.dp))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.lyrics_title),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
            if (syncing) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.lyrics_syncing), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
            }
        }
        when {
            !loaded -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.lyrics_loading), color = Color.White, modifier = Modifier.padding(start = 10.dp))
            }
            l == null -> Text(stringResource(R.string.lyrics_none), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
            else -> {
                val live = l.synced && offset != null && playingThis
                LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                ) {
                    itemsIndexed(l.lines) { i, line ->
                        val target = when {
                            !live -> Color.White.copy(alpha = 0.85f)
                            i == current -> Color.White
                            i < current -> Color.White.copy(alpha = 0.5f)
                            else -> Color.White.copy(alpha = 0.3f)
                        }
                        val color by animateColorAsState(target, label = "lyric")
                        Text(
                            line.text,
                            color = color,
                            fontSize = if (live && i == current) 26.sp else 22.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    enabled = line.timeMs != null && playingThis,
                                    onLongClick = {
                                        // Always "this line is playing now": the manual fix, also for full songs.
                                        val o = (line.timeMs ?: return@combinedClickable) - filePosition
                                        prefs.edit().putLong(offsetKey, o).apply()
                                        savedOffset = o
                                    },
                                ) {
                                    val t = line.timeMs ?: return@combinedClickable
                                    if (fullSong && offset != null) {
                                        // Whole song: jump to that line, like Spotify.
                                        val clipPosition = t - offset - sound.trimStartMs
                                        if (clipPosition in 0..playback.durationMs) container.player.seekTo(clipPosition)
                                    } else {
                                        // A piece of the song: "this line is playing now". Tapping again corrects it.
                                        val o = t - filePosition
                                        prefs.edit().putLong(offsetKey, o).apply()
                                        savedOffset = o
                                    }
                                },
                        )
                    }
                }
                if (l.synced && offset == null && !syncing) {
                    Text(stringResource(R.string.lyrics_sync_hint), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.lyrics_source),
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (savedOffset != null) {
                        TextButton(onClick = { prefs.edit().remove(offsetKey).apply(); savedOffset = null }, modifier = Modifier.height(48.dp)) {
                            Text(stringResource(R.string.lyrics_resync), color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
