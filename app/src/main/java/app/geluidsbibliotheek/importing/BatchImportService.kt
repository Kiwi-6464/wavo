package app.geluidsbibliotheek.importing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.geluidsbibliotheek.GeluidsApp
import app.geluidsbibliotheek.MainActivity
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.domain.SpotifySong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedQueue

/** A Spotify playlist (or the chosen part of it) to download into a new Wavo playlist. */
data class BatchJob(val name: String, val songs: List<SpotifySong>)

class BatchQueue {
    private val jobs = ConcurrentLinkedQueue<BatchJob>()

    fun enqueue(context: Context, job: BatchJob) {
        jobs.add(job)
        ContextCompat.startForegroundService(context, Intent(context, BatchImportService::class.java))
    }

    internal fun poll(): BatchJob? = jobs.poll()
}

/**
 * Downloads the songs of a shared Spotify playlist one by one, in a foreground service so a long list
 * (each song takes 10-20 s) keeps going with the screen off. Progress shows in a notification.
 */
class BatchImportService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var running = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification(getString(R.string.batch_starting), 0, 0, ongoing = true),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        synchronized(lock) {
            if (!running) {
                running = true
                scope.launch { work() }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun work() {
        val container = (application as GeluidsApp).container
        var summary = ""
        while (true) {
            val job = synchronized(lock) {
                container.batch.poll() ?: run { running = false; null }
            } ?: break
            val playlistId = container.playlists.create(job.name)
            var added = 0
            var failedInRow = 0
            var blocked = false
            for ((i, song) in job.songs.withIndex()) {
                notify(getString(R.string.batch_progress, i + 1, job.songs.size, song.title), i, job.songs.size)
                try {
                    val soundId = container.sounds.importFromLink("", song)
                    container.playlists.addSound(playlistId, soundId)
                    added++
                    failedInRow = 0
                } catch (e: Exception) {
                    Log.w(TAG, "Could not add ${song.title}", e)
                    // Many failures in a row: YouTube is blocking for a while. Stop instead of failing the rest one by one.
                    if (++failedInRow >= MAX_FAILURES_IN_ROW) {
                        blocked = true
                        break
                    }
                }
                delay(PAUSE_MS) // be gentle, so YouTube does not start asking "are you a bot?"
            }
            summary = if (blocked) getString(R.string.batch_blocked, added, job.songs.size, job.name)
            else getString(R.string.batch_done, added, job.songs.size, job.name)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(summary, 0, 0, ongoing = false))
        stopSelf()
    }

    private fun notify(text: String, done: Int, total: Int) =
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text, done, total, ongoing = true))

    private fun notification(text: String, done: Int, total: Int, ongoing: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(if (ongoing) android.R.drawable.stat_sys_download else android.R.drawable.stat_sys_download_done)
            .setContentTitle(getString(R.string.batch_channel))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .apply { if (ongoing && total > 0) setProgress(total, done, false) }
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.batch_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "GB.Batch"
        const val CHANNEL = "imports"
        const val NOTIFICATION_ID = 4711
        const val MAX_FAILURES_IN_ROW = 5
        const val PAUSE_MS = 1_500L
    }
}
