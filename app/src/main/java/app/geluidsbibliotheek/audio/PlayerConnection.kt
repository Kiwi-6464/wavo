package app.geluidsbibliotheek.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.geluidsbibliotheek.data.SoundEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** Keys for the extra data attached to each media item. */
object PlaybackKeys {
    const val EXTRA_PAUSE_MS = "pauseMs"
}

/** What the screens need to show about playback. */
data class PlaybackUi(
    val soundId: Long? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasItem: Boolean = false,
    val loop: Boolean = false,
    val repeatAll: Boolean = false,
    val shuffle: Boolean = false,
    val volume: Float = 1f,
    val queueIndex: Int = 0,
    val queueSize: Int = 0,
)

/**
 * App-side connection to [PlaybackService]. Holds one MediaController and turns its state into a flow.
 * Commands sent before the connection is ready are queued and run once it is.
 */
class PlayerConnection(private val context: Context, scope: CoroutineScope) {
    private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()
    private val _state = MutableStateFlow(PlaybackUi())
    val state: StateFlow<PlaybackUi> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refresh()
        override fun onPlaybackStateChanged(playbackState: Int) = refresh()
        override fun onRepeatModeChanged(repeatMode: Int) = refresh()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refresh()
        override fun onVolumeChanged(volume: Float) = refresh()
    }

    init {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            try {
                val connected = future.get()
                controller = connected
                connected.addListener(listener)
                pending.forEach { it(connected) }
                pending.clear()
                refresh()
            } catch (e: Exception) {
                Log.e(TAG, "Could not connect to the playback service", e)
            }
        }, ContextCompat.getMainExecutor(context))

        // Position changes do not raise a listener event, so poll while something is playing.
        scope.launch {
            while (isActive) {
                delay(250)
                if (controller?.isPlaying == true) refresh()
            }
        }
    }

    fun playSound(sound: SoundEntity, loop: Boolean, pauseMs: Long) = withController { c ->
        c.setMediaItem(buildItem(sound, pauseMs))
        c.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        c.shuffleModeEnabled = false
        c.prepare()
        c.play()
    }

    fun playQueue(sounds: List<SoundEntity>, repeatAll: Boolean, shuffle: Boolean) = withController { c ->
        if (sounds.isEmpty()) return@withController
        c.setMediaItems(sounds.map { buildItem(it, pauseMs = 0L) }, 0, 0L)
        c.repeatMode = if (repeatAll) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        c.shuffleModeEnabled = shuffle
        c.prepare()
        c.play()
    }

    fun togglePlayPause() = withController { c ->
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0L)
            c.play()
        }
    }

    fun seekTo(positionMs: Long) = withController { c -> c.seekTo(positionMs.coerceAtLeast(0L)) }

    fun seekBy(deltaMs: Long) = withController { c ->
        val duration = c.duration.coerceAtLeast(0L)
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0L, duration))
    }

    fun setLoop(enabled: Boolean) = withController { c ->
        c.repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun setVolume(volume: Float) = withController { c -> c.volume = volume.coerceIn(0f, 1f) }

    fun stop() = withController { c ->
        c.stop()
        c.clearMediaItems()
    }

    private fun withController(command: (MediaController) -> Unit) {
        val connected = controller
        if (connected != null) command(connected) else pending.add(command)
    }

    private fun refresh() {
        val c = controller ?: return
        val item = c.currentMediaItem
        val clip = item?.clippingConfiguration
        val clipLength = if (clip != null && clip.endPositionMs > 0L) {
            clip.endPositionMs - clip.startPositionMs
        } else {
            c.duration.coerceAtLeast(0L)
        }
        _state.value = PlaybackUi(
            soundId = item?.mediaId?.toLongOrNull(),
            title = item?.mediaMetadata?.title?.toString().orEmpty(),
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = clipLength.coerceAtLeast(0L),
            hasItem = item != null,
            loop = c.repeatMode == Player.REPEAT_MODE_ONE,
            repeatAll = c.repeatMode == Player.REPEAT_MODE_ALL,
            shuffle = c.shuffleModeEnabled,
            volume = c.volume,
            queueIndex = c.currentMediaItemIndex.coerceAtLeast(0),
            queueSize = c.mediaItemCount,
        )
    }

    companion object {
        private const val TAG = "GB.Player"

        /** A media item that plays only the trimmed part of a sound. */
        fun buildItem(sound: SoundEntity, pauseMs: Long): MediaItem {
            val clip = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(sound.trimStartMs)
                .setEndPositionMs(sound.trimEndMs)
                .build()
            val extras = Bundle().apply { putLong(PlaybackKeys.EXTRA_PAUSE_MS, pauseMs) }
            val metadata = MediaMetadata.Builder()
                .setTitle(sound.naam)
                .setExtras(extras)
                .build()
            return MediaItem.Builder()
                .setMediaId(sound.id.toString())
                .setUri(Uri.fromFile(File(sound.bestandspad)))
                .setClippingConfiguration(clip)
                .setMediaMetadata(metadata)
                .build()
        }
    }
}
