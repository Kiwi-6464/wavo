package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokPageTest {
    private fun page(item: String) =
        """<html><script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">""" +
            """{"__DEFAULT_SCOPE__":{"webapp.video-detail":{"itemInfo":{"itemStruct":$item}}}}</script></html>"""

    @Test
    fun photo_post_gives_its_sound_and_first_picture() {
        val s = TikTokPage.parseSound(
            page(
                """{"imagePost":{"images":[{"imageURL":{"urlList":["https://p.example/1.jpg"]}}]},""" +
                    """"music":{"title":"Espresso","authorName":"Sabrina Carpenter","original":false,"playUrl":"https://m.example/a.mp3"}}""",
            ),
        )!!
        assertEquals("https://m.example/a.mp3", s.audioUrl)
        assertEquals("https://p.example/1.jpg", s.coverUrl)
        assertEquals("Espresso", s.title)
        assertEquals("Sabrina Carpenter", s.author)
        assertFalse(s.original!!)
    }

    @Test
    fun missing_original_flag_is_unknown_and_spotify_link_is_read() {
        val s = TikTokPage.parseSound(
            page(
                """{"music":{"title":"Espresso","authorName":"Sabrina Carpenter","playUrl":"https://m.example/a.mp3",""" +
                    """"tt2dsp":{"tt_to_dsp_song_infos":[{"platform":1,"song_id":"1739659134"},{"platform":3,"song_id":"2qSkIjg1o9h3YT9RAgYN75"}]}}}""",
            ),
        )!!
        assertNull(s.original)
        assertEquals("2qSkIjg1o9h3YT9RAgYN75", s.spotifyId)
    }

    @Test
    fun mobile_photo_page_layout_is_read_too() {
        val html = """<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">""" +
            """{"__DEFAULT_SCOPE__":{"webapp.reflow.video.detail":{"itemInfo":{"itemStruct":""" +
            """{"music":{"title":"Green Street","authorName":"x","playUrl":"https://m.example/b.mp3"}}}}}}</script>"""
        assertEquals("https://m.example/b.mp3", TikTokPage.parseSound(html)!!.audioUrl)
    }

    @Test
    fun page_without_sound_link_gives_null() {
        assertNull(TikTokPage.parseSound(page("""{"music":{"title":"x","playUrl":""}}""")))
        assertNull(TikTokPage.parseSound("<html>captcha</html>"))
    }

    @Test
    fun recognises_tiktok_links() {
        assertTrue(TikTokPage.isTikTok("https://vm.tiktok.com/ZGabc/"))
        assertTrue(TikTokPage.isTikTok("https://www.tiktok.com/@a/photo/1"))
        assertFalse(TikTokPage.isTikTok("https://www.youtube.com/watch?v=1"))
        assertFalse(TikTokPage.isTikTok("https://eviltiktok.com.example/x"))
    }
}
