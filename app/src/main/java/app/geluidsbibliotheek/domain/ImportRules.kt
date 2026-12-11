package app.geluidsbibliotheek.domain

/** Checks for files that the person hands to the app. */
object ImportRules {
    /** The site a shared link comes from ("tiktok", "instagram", "spotify"), to group the home screen; null for other sites. */
    fun sourceSite(url: String): String? = when {
        Regex("""^https?://(open\.spotify\.com|spotify\.link|[a-z0-9-]+\.app\.link)/""", RegexOption.IGNORE_CASE).containsMatchIn(url.trim()) -> "spotify"
        Regex("""^https?://([a-z0-9-]+\.)*tiktok\.com/""", RegexOption.IGNORE_CASE).containsMatchIn(url.trim()) -> "tiktok"
        Regex("""^https?://([a-z0-9-]+\.)*(instagram\.com|instagr\.am)/""", RegexOption.IGNORE_CASE).containsMatchIn(url.trim()) -> "instagram"
        else -> null
    }

    /** Largest file the app accepts. */
    const val MAX_BYTES = 50L * 1024 * 1024

    /**
     * Longest sound the app accepts. Waveforms and silence detection decode the whole sound into memory,
     * so long audio is refused instead of risking an out-of-memory crash.
     */
    const val MAX_DURATION_MS = 15L * 60 * 1000

    fun isTooLarge(bytes: Long): Boolean = bytes > MAX_BYTES

    fun isTooLong(durationMs: Long): Boolean = durationMs > MAX_DURATION_MS

    fun isSupportedMime(mime: String?): Boolean =
        mime != null && (mime.startsWith("audio/") || mime.startsWith("video/"))

    private val urlPattern = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

    /**
     * The first web link in shared text. Apps like TikTok send "Check this out! https://vm.tiktok.com/xyz/ #fyp",
     * so the link is picked out of the surrounding words. Returns null when there is no link.
     */
    fun findUrl(text: String?): String? =
        text?.let { urlPattern.find(it)?.value?.trimEnd('.', ',', ')', '!', '?', ';', ':') }
}
