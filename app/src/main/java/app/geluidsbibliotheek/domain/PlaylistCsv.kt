package app.geluidsbibliotheek.domain

/**
 * Reads a playlist exported as CSV (Exportify, TuneMyMusic, Soundiiz, ...), which has no 100-song limit
 * like Spotify's embed page. Columns are found by their header: the track name, the artist and, when
 * present, the Spotify track URI.
 */
object PlaylistCsv {
    fun parse(text: String, name: String): SpotifyCollection? {
        val rows = rows(text.removePrefix("\uFEFF"))
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
        val title = column(header, "track name", "song name", "track", "title", "song", "name") ?: return null
        val artist = column(header, "artist name", "artist")
        val uri = column(header, "track uri", "spotify uri", "uri", "spotify id")
        val songs = rows.drop(1).mapNotNull { row ->
            val t = row.getOrNull(title)?.trim().orEmpty().ifEmpty { return@mapNotNull null }
            val a = artist?.let { row.getOrNull(it) }?.trim()?.replace(";", ", ")?.ifEmpty { null }
            val id = uri?.let { row.getOrNull(it) }?.let { Regex("""(?:spotify:track:|/track/)?([A-Za-z0-9]{22})""").find(it)?.groupValues?.get(1) }
            SpotifySong(t, a, null, id)
        }
        return if (songs.isEmpty()) null else SpotifyCollection(name.ifBlank { "Playlist" }, songs)
    }

    /** First header that equals one of [names], else the first that contains one, in the order given. */
    private fun column(header: List<String>, vararg names: String): Int? =
        names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
            ?: names.firstNotNullOfOrNull { n -> header.indexOfFirst { it.contains(n) }.takeIf { it >= 0 } }

    /** CSV rows: commas or semicolons, quoted fields with "" for a quote, line breaks inside quotes. */
    private fun rows(text: String): List<List<String>> {
        val firstLine = text.substringBefore('\n')
        val sep = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == sep -> { row.add(field.toString()); field.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                    row.add(field.toString()); field.clear()
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        row.add(field.toString())
        if (row.any { it.isNotBlank() }) rows.add(row)
        return rows
    }
}
