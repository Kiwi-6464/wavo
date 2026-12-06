package app.geluidsbibliotheek.domain

import app.geluidsbibliotheek.audio.WavWriter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavWriterTest {
    @Test
    fun header_describes_the_data() {
        val out = ByteArrayOutputStream()
        WavWriter.write(out, ByteArray(10) { it.toByte() }, offset = 2, length = 8, channels = 2, sampleRate = 44100)
        val b = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(52, out.size())
        assertEquals("RIFF", String(out.toByteArray(), 0, 4))
        assertEquals(44, b.getInt(4))
        assertEquals(2, b.getShort(22).toInt())
        assertEquals(44100, b.getInt(24))
        assertEquals(176400, b.getInt(28))
        assertEquals(8, b.getInt(40))
        assertEquals(2.toByte(), out.toByteArray()[44])
    }
}
