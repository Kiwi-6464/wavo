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
        assertFalse(SpotifyMatch.isSimilar("Espresso Remix Edit", "Sabrina Carpenter", "Espresso", listOf("Some Cover Band")))
        assertFalse(SpotifyMatch.isSimilar("a", null, "abc", listOf("x")))
    }

    @Test
    fun same_title_matches_even_when_tiktok_artist_is_off() {
        assertTrue(SpotifyMatch.isSimilar("Espresso", "sabrinacarpenterfan", "Espresso", listOf("Sabrina Carpenter")))
    }

    @Test
    fun fallback_query_is_plain_text() {
        assertEquals(listOf("track:espresso artist:sabrina carpenter", "espresso sabrina carpenter"), SpotifyMatch.queries("Espresso", "Sabrina Carpenter"))
        assertEquals(listOf("track:espresso", "espresso"), SpotifyMatch.queries("Espresso", null))
    }

    @Test
    fun query_uses_title_and_first_artist() {
        assertEquals("track:die with a smile artist:lady gaga", SpotifyMatch.query("Die With A Smile", "Lady Gaga, Bruno Mars"))
        assertEquals("track:espresso", SpotifyMatch.query("Espresso (Sped Up)", null))
    }
}
