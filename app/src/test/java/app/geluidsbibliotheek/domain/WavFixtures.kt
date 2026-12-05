package app.geluidsbibliotheek.domain

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** Builds small synthetic mono 16-bit WAV files for tests, and reads them back. */
object WavFixtures {
    const val SAMPLE_RATE = 8_000

    /** A sine tone of [ms] milliseconds at the given peak amplitude (0 = silence). */
    fun tone(ms: Int, amplitude: Int, sampleRate: Int = SAMPLE_RATE): ShortArray {
        val count = sampleRate * ms / 1000
        return ShortArray(count) { i ->
            if (amplitude == 0) 0 else (amplitude * sin(2 * PI * 440.0 * i / sampleRate)).toInt().toShort()
        }
    }

    /** Silence, then sound, then silence: the layout the silence test uses. */
    fun silenceSoundSilence(): ShortArray =
        tone(1_000, 0) + tone(1_000, 16_000) + tone(1_000, 0)

    fun toWav(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val dataBytes = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + dataBytes)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1) // PCM
        buffer.putShort(1) // mono
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray())
        buffer.putInt(dataBytes)
        samples.forEach { buffer.putShort(it) }
        return buffer.array()
    }
}

/** Reads a mono 16-bit PCM WAV written by [WavFixtures.toWav]. Returns samples and sample rate. */
object WavReader {
    fun read(bytes: ByteArray): Pair<ShortArray, Int> {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WAVE") { "Not a WAV file" }
        var offset = 12
        var sampleRate = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4)
            val size = buffer.getInt(offset + 4)
            val body = offset + 8
            when (id) {
                "fmt " -> sampleRate = buffer.getInt(body + 4)
                "data" -> {
                    val count = size / 2
                    val samples = ShortArray(count) { buffer.getShort(body + it * 2) }
                    return samples to sampleRate
                }
            }
            offset = body + size + (size and 1)
        }
        error("No data chunk in WAV file")
    }
}
