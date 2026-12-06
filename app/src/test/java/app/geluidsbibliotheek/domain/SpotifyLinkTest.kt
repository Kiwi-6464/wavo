package app.geluidsbibliotheek.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinkTest {
    @Test
    fun reads_song_from_embed_page() {
        val html = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":""" +
            """{"name":"Something For Your M.I.N.D.","artists":[{"name":"Superorganism"},{"name":"X"}],""" +
            """"visualIdentity":{"image":[{"url":"https://i.example/a.jpg"}]}}}}}}}</script>"""
        val s = SpotifyLink.parseEmbed(html)!!
        assertEquals("Something For Your M.I.N.D.", s.title)
        assertEquals("Superorganism, X", s.artist)
        assertEquals("https://i.example/a.jpg", s.coverUrl)
        assertEquals("ytsearch1:Superorganism, X - Something For Your M.I.N.D. audio", SpotifyLink.searchQuery(s))
        assertNull(SpotifyLink.parseEmbed("<html>Spotify</html>"))
    }

    @Test
    fun finds_track_id_in_shared_links() {
        val shared = "https://open.spotify.com/track/4rCKRVJZKVysScn2piDuOT?si=BZh&utm_source=native-share-menu&sci=spotify%3Acard"
        assertEquals("4rCKRVJZKVysScn2piDuOT", SpotifyLink.trackId(shared))
        assertEquals("abc", SpotifyLink.trackId("https://open.spotify.com/intl-nl/track/abc"))
        assertNull(SpotifyLink.trackId("https://spotify.link/xyz"))
    }

    @Test
    fun reads_playlist_songs() {
        val html = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":""" +
            """{"type":"playlist","name":"Top Hits","trackList":[{"title":"DtMF","subtitle":"Bad Bunny","uri":"spotify:track:3sK8"},{"title":"","subtitle":"x"},""" +
            """{"title":"Espresso","subtitle":"Sabrina Carpenter"}]}}}}}}</script>"""
        val c = SpotifyLink.parseCollection(html)!!
        assertEquals("Top Hits", c.name)
        assertEquals(listOf("DtMF", "Espresso"), c.songs.map { it.title })
        assertEquals("Bad Bunny", c.songs[0].artist)
        assertNull(c.songs[0].coverUrl)
        assertEquals("3sK8", c.songs[0].spotifyId)
    }

    @Test
    fun finds_playlist_and_album_paths() {
        assertEquals("playlist/37i9", SpotifyLink.collectionPath("https://open.spotify.com/playlist/37i9?si=x"))
        assertEquals("album/5r36", SpotifyLink.collectionPath("https://open.spotify.com/intl-nl/album/5r36"))
        assertNull(SpotifyLink.collectionPath("https://open.spotify.com/track/abc"))
    }

    @Test
    fun recognises_links() {
        assertTrue(SpotifyLink.isSpotify("https://open.spotify.com/track/abc?si=1"))
        assertTrue(SpotifyLink.isSpotify("https://spotify.link/xyz"))
        assertFalse(SpotifyLink.isSpotify("https://www.tiktok.com/@a/video/1"))
    }
}
