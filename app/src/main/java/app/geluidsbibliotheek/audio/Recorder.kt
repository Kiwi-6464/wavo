package app.geluidsbibliotheek.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File

/** Records from the microphone into a file in the app cache. The caller checks the permission first. */
class Recorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    val isRecording: Boolean get() = recorder != null

    /** Starts recording. [maxDurationMs] is the hard limit that the system enforces as well. */
    fun start(maxDurationMs: Int): Boolean {
        val target = File(context.cacheDir, "opname-${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioSamplingRate(44_100)
            mediaRecorder.setAudioEncodingBitRate(96_000)
            mediaRecorder.setMaxDuration(maxDurationMs)
            mediaRecorder.setOutputFile(target.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()
            recorder = mediaRecorder
            file = target
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not start recording", e)
            mediaRecorder.release()
            target.delete()
            false
        }
    }

    /** Stops recording and returns the file, or null when the recording was too short or failed. */
    fun stop(): File? {
        val mediaRecorder = recorder ?: return null
        val result = file
        recorder = null
        file = null
        return try {
            mediaRecorder.stop()
            result
        } catch (e: RuntimeException) {
            // Stopping right after start throws when no audio was captured yet.
            Log.w(TAG, "Recording stopped too early", e)
            result?.delete()
            null
        } finally {
            mediaRecorder.release()
        }
    }

    private companion object {
        const val TAG = "GB.Recorder"
    }
}
