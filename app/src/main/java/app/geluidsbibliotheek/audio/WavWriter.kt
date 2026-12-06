package app.geluidsbibliotheek.audio

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes 16-bit little-endian PCM as a standard WAV file. */
object WavWriter {
    fun write(out: OutputStream, pcm: ByteArray, offset: Int, length: Int, channels: Int, sampleRate: Int) {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + length); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(channels.toShort())
            putInt(sampleRate); putInt(sampleRate * channels * 2); putShort((channels * 2).toShort()); putShort(16)
            put("data".toByteArray()); putInt(length)
        }
        out.write(header.array())
        out.write(pcm, offset, length)
    }
}
