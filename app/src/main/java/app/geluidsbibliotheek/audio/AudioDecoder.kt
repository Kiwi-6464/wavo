package app.geluidsbibliotheek.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Mono 16-bit PCM audio, decoded from a file. */
class Pcm(val samples: ShortArray, val sampleRate: Int) {
    val durationMs: Long get() = samples.size * 1000L / sampleRate
}

/**
 * Decodes the first audio track of a file to PCM. Used for waveforms, silence detection and WAV export.
 * Call this from Dispatchers.Default, never from the main thread.
 */
object AudioDecoder {
    private const val TAG = "GB.AudioDecoder"
    private const val TIMEOUT_US = 10_000L

    fun decodeMono(file: File): Pcm = decode(file).let { toMono(it.bytes, it.channels, it.sampleRate) }

    /** Mono PCM of only [lengthMs] from about [startMs]; [Raw.startMs] says where it really starts. */
    fun decodeMonoWindow(file: File, startMs: Long, lengthMs: Long): Pair<Pcm, Long> =
        decode(file, startMs, lengthMs).let { toMono(it.bytes, it.channels, it.sampleRate) to it.startMs }

    /** Interleaved 16-bit little-endian PCM with its channel count and sample rate. */
    class Raw(val bytes: ByteArray, val channels: Int, val sampleRate: Int, val startMs: Long = 0)

    fun decode(file: File, startMs: Long = 0, lengthMs: Long = Long.MAX_VALUE / 2_000): Raw {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IllegalArgumentException("No audio track in ${file.name}")
            extractor.selectTrack(trackIndex)
            if (startMs > 0) extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val realStartUs = extractor.sampleTime.coerceAtLeast(0L)
            val endUs = realStartUs + lengthMs * 1000
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IllegalArgumentException("No MIME type")

            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            val pcmBytes = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val buffer = decoder.getInputBuffer(inputIndex) ?: continue
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0 || extractor.sampleTime > endUs) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                when (val outputIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val changed = decoder.outputFormat
                        sampleRate = changed.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = changed.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    else -> if (outputIndex >= 0) {
                        val buffer = decoder.getOutputBuffer(outputIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            buffer.get(chunk)
                            pcmBytes.write(chunk)
                        }
                        decoder.releaseOutputBuffer(outputIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            return Raw(pcmBytes.toByteArray(), channels, sampleRate, realStartUs / 1000)
        } catch (e: Exception) {
            Log.e(TAG, "Could not decode ${file.name}", e)
            throw e
        } finally {
            codec?.let {
                runCatching { it.stop() }
                it.release()
            }
            extractor.release()
        }
    }

    /** Averages the channels of little-endian 16-bit PCM into one mono channel. */
    fun toMono(pcm: ByteArray, channels: Int, sampleRate: Int): Pcm {
        val shorts = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val channelCount = channels.coerceAtLeast(1)
        val frames = shorts.limit() / channelCount
        val mono = ShortArray(frames) { frame ->
            var sum = 0
            for (c in 0 until channelCount) sum += shorts.get(frame * channelCount + c)
            (sum / channelCount).toShort()
        }
        return Pcm(mono, sampleRate)
    }
}
