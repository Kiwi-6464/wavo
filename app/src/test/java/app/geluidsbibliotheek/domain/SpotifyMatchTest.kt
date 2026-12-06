package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyMatchTest {

    @Test
    fun original_sounds_are_not_searched() {
        assertFalse(SpotifyMatch.shouldSearch("original sound - maker123"))
        assertFalse(SpotifyMatch.shouldSearch("origineel geluid"))
        assertFalse(SpotifyMatch.shouldSearch(null))
        assertFalse(SpotifyMatch.shouldSearch("  "))
        assertTrue(SpotifyMatch.shouldSearch("Espresso"))
    }

    @Test
    fun same_song_with_extras_matches() {
        assertTrue(SpotifyMatch.isSimilar("Espresso (Sped Up)", "Sabrina Carpenter", "Espresso", listOf("Sabrina Carpenter")))
        assertTrue(SpotifyMatch.isSimilar("Die With A Smile", "Lady Gaga, Bruno Mars", "Die With A Smile", listOf("Bruno Mars", "Lady Gaga")))
        assertTrue(SpotifyMatch.isSimilar("APT.", null, "APT.", listOf("ROSÉ", "Bruno Mars")))
    }

    @Test
    fun different_song_or_artist_does_not_match() {
        assertFalse(SpotifyMatch.isSimilar("Espresso", "Sabrina Carpenter", "Please Please Please", listOf("Sabrina Carpenter")))
        assertFalse(SpotifyMatch.isSimilar("Espresso", "Sabrina Carpenter", "Espresso", listOf("Some Cover Band")))
        // An uploader's name as artist must not let any song with that title through.
        assertFalse(SpotifyMatch.isSimilar("Green Street Hooligans", "'whyarentyouapain 'god", "The Green Street Hooligans", listOf("Formula2beats")))
        assertFalse(SpotifyMatch.isSimilar("a", null, "abc", listOf("x")))
    }

    @Test
    fun deezer_queries_use_quoted_fields_then_plain_text() {
        assertEquals(
            listOf("artist:\"Sabrina Carpenter\" track:\"Espresso\"", "Espresso Sabrina Carpenter"),
            SpotifyMatch.deezerQueries("Espresso (Sped Up)", "Sabrina Carpenter"),
        )
        assertEquals(
            "artist:\"Superorganism\" track:\"Something For Your M.I.N.D.\"",
            SpotifyMatch.deezerQueries("Something For Your M.I.N.D.", "Superorganism").first(),
        )
        assertFalse(SpotifyMatch.shouldSearch("оригинальный звук"))
    }

}
