package app.geluidsbibliotheek.domain

import org.json.JSONObject

/** The sound of a TikTok post as its public web page describes it. */
data class TikTokSound(val audioUrl: String, val title: String?, val author: String?, val original: Boolean, val coverUrl: String?)

/**
 * Reads the sound from the HTML of a TikTok video or photo post. The page embeds the post as JSON,
 * including a direct link to the sound, so no video has to be downloaded. Works for photo posts
 * (slideshows), which yt-dlp does not support.
 */
object TikTokPage {
    private val data = Regex("""<script[^>]*id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)

    fun isTikTok(url: String): Boolean =
        Regex("""^https?://([a-z0-9-]+\.)*tiktok\.com/""", RegexOption.IGNORE_CASE).containsMatchIn(url.trim())

    fun parseSound(html: String): TikTokSound? {
        val root = data.find(html)?.groupValues?.get(1)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        val scope = root.optJSONObject("__DEFAULT_SCOPE__") ?: root
        // Video pages use "webapp.video-detail"; photo posts (and the mobile site) "webapp.reflow.video.detail".
        val item = listOf("webapp.video-detail", "webapp.reflow.video.detail").firstNotNullOfOrNull {
            scope.optJSONObject(it)?.optJSONObject("itemInfo")?.optJSONObject("itemStruct")?.takeIf { s -> s.has("music") }
        } ?: return null
        val music = item.optJSONObject("music") ?: return null
        val audio = music.optString("playUrl").takeIf { it.startsWith("https://") } ?: return null
        val cover = item.optJSONObject("video")?.optString("cover")?.takeIf { it.startsWith("https://") }
            ?: item.optJSONObject("imagePost")?.optJSONArray("images")?.optJSONObject(0)
                ?.optJSONObject("imageURL")?.optJSONArray("urlList")?.optString(0)?.takeIf { it.startsWith("https://") }
            ?: music.optString("coverLarge").takeIf { it.startsWith("https://") }
        return TikTokSound(
            audioUrl = audio,
            title = music.optString("title").takeIf { it.isNotBlank() },
            author = music.optString("authorName").takeIf { it.isNotBlank() },
            original = music.optBoolean("original"),
            coverUrl = cover,
        )
    }
}
