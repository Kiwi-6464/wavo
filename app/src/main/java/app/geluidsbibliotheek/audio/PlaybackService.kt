package app.geluidsbibliotheek.audio

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.geluidsbibliotheek.domain.LoopRules

/**
 * Plays audio in the background and exposes it as a MediaSession, so the lock screen,
 * the notification and headset buttons control it.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pendingResume: Runnable? = null

    /** Set just before our own pause for a loop pause, so that pause is not mistaken for the person's. */
    private var ignoreNextPauseEvent = false

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    cancelPendingResume()
                    return
                }
                // The player repeats the clipped range itself. Here we only add the optional pause between repeats.
                val pauseMs = LoopRules.clampPause(
                    mediaItem?.mediaMetadata?.extras?.getLong(PlaybackKeys.EXTRA_PAUSE_MS, 0L) ?: 0L,
                )
                if (!LoopRules.hasPause(pauseMs)) return
                cancelPendingResume()
                ignoreNextPauseEvent = true
                player.pause()
                val resume = Runnable {
                    pendingResume = null
                    player.play()
                }
                pendingResume = resume
                handler.postDelayed(resume, pauseMs)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) {
                    // The person pressed play during a loop pause: play now, no need to wait.
                    cancelPendingResume()
                } else if (ignoreNextPauseEvent) {
                    ignoreNextPauseEvent = false
                } else {
                    cancelPendingResume()
                }
            }
        })

        session = MediaSession.Builder(this, player).build()
    }

    private fun cancelPendingResume() {
        pendingResume?.let(handler::removeCallbacks)
        pendingResume = null
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        cancelPendingResume()
        session?.player?.release()
        session?.release()
        session = null
        super.onDestroy()
    }
}
