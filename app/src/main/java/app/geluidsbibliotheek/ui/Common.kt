package app.geluidsbibliotheek.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.audio.PlaybackUi
import app.geluidsbibliotheek.data.SoundEntity
import app.geluidsbibliotheek.data.SoundSource
import app.geluidsbibliotheek.ui.theme.coverBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import android.graphics.BitmapFactory
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.geluidsbibliotheek.data.coverFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Formats milliseconds as m:ss. */
fun formatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

@Composable
fun sourceLabel(sound: SoundEntity): String = when (SoundSource.fromKey(sound.bron)) {
    SoundSource.SHARE -> stringResource(R.string.source_share)
    SoundSource.FILE -> stringResource(R.string.source_file)
    SoundSource.RECORDING -> stringResource(R.string.source_recording)
    SoundSource.LINK -> sound.makerNaam?.let { stringResource(R.string.source_link_by, it) }
        ?: stringResource(R.string.source_link)
}

/** The message for an import that failed, in the person's language. */
fun importErrorText(error: app.geluidsbibliotheek.data.ImportError): Int = when (error) {
    app.geluidsbibliotheek.data.ImportError.UNSUPPORTED -> R.string.error_unsupported
    app.geluidsbibliotheek.data.ImportError.TOO_LARGE -> R.string.error_too_large
    app.geluidsbibliotheek.data.ImportError.TOO_LONG -> R.string.error_too_long
    app.geluidsbibliotheek.data.ImportError.UNREADABLE -> R.string.error_unreadable
    app.geluidsbibliotheek.data.ImportError.NO_AUDIO -> R.string.error_no_audio
    app.geluidsbibliotheek.data.ImportError.DOWNLOAD -> R.string.error_download
}

/** A friendly empty state with one clear next step. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction, modifier = Modifier.height(48.dp)) { Text(actionLabel) }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.name_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Decoded cover pictures, so scrolling does not read and decode the same files again. */
private object CoverCache {
    private val cache = object : android.util.LruCache<Long, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: ImageBitmap) = value.width * value.height * 2
    }

    // shortcut: keyed by sound id; a deleted sound's id that SQLite reuses could briefly show a stale cover.
    fun get(context: android.content.Context, id: Long): ImageBitmap? =
        cache.get(id)?.takeIf { coverFile(context, id).exists() }

    fun load(context: android.content.Context, id: Long): ImageBitmap? {
        val file = coverFile(context, id).takeIf { it.exists() } ?: return null
        // RGB_565: half the memory of ARGB, and covers have no transparency.
        val options = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
        return BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()?.also { cache.put(id, it) }
    }
}

/**
 * The sound's picture: the downloaded video cover when there is one, otherwise a grey square with
 * a sound icon in the sound's own shade. Decoration only.
 */
@Composable
fun SoundCover(id: Long, size: Dp, modifier: Modifier = Modifier, rounded: Boolean = true) {
    val context = LocalContext.current
    val picture by produceState(CoverCache.get(context, id), id) {
        // Always reload for a new id: keeping the old value showed the previous song's cover.
        value = CoverCache.get(context, id) ?: withContext(Dispatchers.IO) { CoverCache.load(context, id) }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(if (rounded) RoundedCornerShape(size / 4) else androidx.compose.ui.graphics.RectangleShape)
            .background(coverBrush(id)),
        contentAlignment = Alignment.Center,
    ) {
        val image = picture
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        } else {
            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(size / 2))
        }
    }
}

/** A playlist's picture: its first sound's cover, or a 2×2 mosaic of its first four. Decoration only. */
@Composable
fun PlaylistCover(soundIds: List<Long>, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size / 8))
            .background(app.geluidsbibliotheek.ui.theme.LogoGradient),
        contentAlignment = Alignment.Center,
    ) {
        when {
            soundIds.isEmpty() -> Icon(
                androidx.compose.material.icons.Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size / 3),
            )
            soundIds.size < 4 -> SoundCover(soundIds.first(), size, rounded = false)
            else -> Column {
                for (row in 0..1) Row {
                    for (col in 0..1) SoundCover(soundIds[row * 2 + col], size / 2, rounded = false)
                }
            }
        }
    }
}

/**
 * One sound in a list: tap the row to open it, tap the round button to play it straight away.
 * TalkBack reads the row as one item, and the play button separately with the sound's name.
 */
@Composable
fun SoundRow(
    sound: SoundEntity,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .glass(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        SoundCover(sound.id, 52.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp)
                .semantics(mergeDescendants = true) {},
        ) {
            Text(
                sound.naam,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${formatDuration(sound.trimEndMs - sound.trimStartMs)} · ${sourceLabel(sound)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FilledTonalIconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(
                    if (isPlaying) R.string.cd_pause_sound else R.string.cd_play_sound,
                    sound.naam,
                ),
            )
        }
    }
}

/** Floating player at the bottom of the screen. Tapping it opens the sound. */
@Composable
fun MiniPlayer(
    playback: PlaybackUi,
    onOpen: (Long) -> Unit,
    onToggle: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        shape = MaterialTheme.shapes.medium,
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = if (isDarkTheme()) 0.14f else 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = playback.soundId != null) { playback.soundId?.let(onOpen) },
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            ) {
                SoundCover(playback.soundId ?: 0L, 44.dp)
                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        playback.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "${formatDuration(playback.positionMs)} / ${formatDuration(playback.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledIconButton(onClick = onToggle, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (playback.isPlaying) R.string.cd_pause else R.string.cd_play,
                        ),
                    )
                }
            }
            LinearProgressIndicator(
                progress = {
                    if (playback.durationMs > 0) (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f) else 0f
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp).height(3.dp),
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

/** Shows a short message that stays until the person taps it away. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().widthIn(max = 720.dp),
    ) {
        Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
