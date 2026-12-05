package app.geluidsbibliotheek.domain

/** Checks for files that the person hands to the app. */
object ImportRules {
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
