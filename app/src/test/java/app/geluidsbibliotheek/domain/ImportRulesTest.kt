package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportRulesTest {

    @Test
    fun files_over_50_mb_are_too_large() {
        assertFalse(ImportRules.isTooLarge(ImportRules.MAX_BYTES))
        assertTrue(ImportRules.isTooLarge(ImportRules.MAX_BYTES + 1))
    }

    @Test
    fun sounds_longer_than_15_minutes_are_refused() {
        assertFalse(ImportRules.isTooLong(ImportRules.MAX_DURATION_MS))
        assertTrue(ImportRules.isTooLong(ImportRules.MAX_DURATION_MS + 1))
    }

    @Test
    fun only_audio_and_video_types_are_accepted() {
        assertTrue(ImportRules.isSupportedMime("audio/mpeg"))
        assertTrue(ImportRules.isSupportedMime("video/mp4"))
        assertFalse(ImportRules.isSupportedMime("text/plain"))
        assertFalse(ImportRules.isSupportedMime(null))
    }

    @Test
    fun link_is_picked_out_of_shared_text() {
        assertEquals(
            "https://vm.tiktok.com/ZMabc123/",
            ImportRules.findUrl("Bekijk dit! https://vm.tiktok.com/ZMabc123/ #fyp"),
        )
        assertEquals(
            "https://www.tiktok.com/@maker/video/123?is_from_webapp=1",
            ImportRules.findUrl("https://www.tiktok.com/@maker/video/123?is_from_webapp=1."),
        )
        assertEquals("http://example.com/a", ImportRules.findUrl("(zie http://example.com/a)"))
    }

    @Test
    fun text_without_link_gives_null() {
        assertNull(ImportRules.findUrl("gewoon wat tekst"))
        assertNull(ImportRules.findUrl(""))
        assertNull(ImportRules.findUrl(null))
    }

    @Test
    fun source_site_follows_the_link() {
        assertEquals("tiktok", ImportRules.sourceSite("https://vm.tiktok.com/ZGabc/"))
        assertEquals("tiktok", ImportRules.sourceSite("https://www.tiktok.com/@a/photo/1"))
        assertEquals("instagram", ImportRules.sourceSite("https://www.instagram.com/reel/abc/"))
        assertEquals("spotify", ImportRules.sourceSite("https://open.spotify.com/track/abc?si=1"))
        assertNull(ImportRules.sourceSite("https://www.youtube.com/watch?v=1"))
        assertNull(ImportRules.sourceSite("https://eviltiktok.com.example/x"))
    }
}
