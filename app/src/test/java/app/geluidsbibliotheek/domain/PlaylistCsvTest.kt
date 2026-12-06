package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistCsvTest {
    @Test
    fun reads_an_exportify_file() {
        val csv = "\uFEFF\"Track URI\",\"Track Name\",\"Artist URI(s)\",\"Artist Name(s)\",\"Album Name\"\r\n" +
            "\"spotify:track:2qSkIjg1o9h3YT9RAgYN75\",\"Espresso\",\"spotify:artist:x\",\"Sabrina Carpenter\",\"Short n' Sweet\"\r\n" +
            "\"spotify:track:7ne4VBA60CxGM75vw0EYad\",\"Die With A Smile\",\"a,b\",\"Lady Gaga,Bruno Mars\",\"x\"\r\n" +
            "\"spotify:track:0000000000000000000000\",\"Say \"\"Hi\"\"\",\"\",\"\",\"\"\r\n"
        val c = PlaylistCsv.parse(csv, "Mijn lijst")!!
        assertEquals("Mijn lijst", c.name)
        assertEquals(listOf("Espresso", "Die With A Smile", "Say \"Hi\""), c.songs.map { it.title })
        assertEquals("Lady Gaga,Bruno Mars", c.songs[1].artist)
        assertNull(c.songs[2].artist)
        assertEquals("2qSkIjg1o9h3YT9RAgYN75", c.songs[0].spotifyId)
    }

    @Test
    fun reads_other_exporters_with_semicolons() {
        val c = PlaylistCsv.parse("Title;Artist;Album\nBlinding Lights;The Weeknd;After Hours\n\nLevitating;Dua Lipa;x\n", "Export")!!
        assertEquals(listOf("Blinding Lights", "Levitating"), c.songs.map { it.title })
        assertEquals("Dua Lipa", c.songs[1].artist)
    }

    @Test
    fun not_a_playlist() {
        assertNull(PlaylistCsv.parse("a,b,c\n1,2,3\n", "x"))
        assertNull(PlaylistCsv.parse("", "x"))
    }

    @Test
    fun more_than_100_songs_are_all_kept() {
        val csv = "Track Name,Artist Name(s)\n" + (1..250).joinToString("\n") { "Song $it,Artist $it" }
        assertEquals(250, PlaylistCsv.parse(csv, "Big")!!.songs.size)
    }
}
