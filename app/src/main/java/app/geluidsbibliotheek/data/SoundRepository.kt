package app.geluidsbibliotheek.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import app.geluidsbibliotheek.audio.AudioDecoder
import app.geluidsbibliotheek.audio.AudioTrackExtractor
import app.geluidsbibliotheek.audio.WavWriter
import app.geluidsbibliotheek.domain.ImportRules
import app.geluidsbibliotheek.domain.SilenceDetector
import app.geluidsbibliotheek.domain.SpotifyCollection
import app.geluidsbibliotheek.domain.SpotifyLink
import app.geluidsbibliotheek.domain.SpotifySong
import app.geluidsbibliotheek.domain.TikTokPage
import app.geluidsbibliotheek.domain.TrimMath
import app.geluidsbibliotheek.domain.Waveform
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** The sound's picture (a downloaded video cover). Missing for files and recordings. */
fun coverFile(context: Context, id: Long): File = File(context.filesDir, "covers/$id.jpg")

/** Why an import failed. The screens turn this into a message in the right language. */
enum class ImportError { UNSUPPORTED, TOO_LARGE, TOO_LONG, UNREADABLE, NO_AUDIO, DOWNLOAD }

class ImportException(val error: ImportError) : Exception(error.name)

/**
 * Sounds: importing (copy into app storage), trimming, silence removal, waveform cache and deleting.
 * Heavy work runs in withContext(Dispatchers.Default) or Dispatchers.IO, never on the main thread.
 */
class SoundRepository(
    private val context: Context,
    private val sounds: SoundDao,
    private val playlists: PlaylistDao,
) {
    private val soundDir: File get() = File(context.filesDir, "sounds").apply { mkdirs() }
    private val waveformDir: File get() = File(context.filesDir, "waveforms").apply { mkdirs() }

    val all: kotlinx.coroutines.flow.Flow<List<SoundEntity>> = sounds.observeAll()

    fun observe(id: Long) = sounds.observeById(id)

    suspend fun get(id: Long): SoundEntity? = sounds.getById(id)

    /**
     * Copies a file the person chose or shared into app storage and adds it to the library.
     * Video files keep only their audio track.
     */
    suspend fun importUri(uri: Uri, source: SoundSource): Long = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)
        if (!ImportRules.isSupportedMime(mime)) throw ImportException(ImportError.UNSUPPORTED)

        val (displayName, size) = queryNameAndSize(uri)
        if (size != null && ImportRules.isTooLarge(size)) throw ImportException(ImportError.TOO_LARGE)

        val sourceFile = File(soundDir, "${UUID.randomUUID()}.src")
        try {
            resolver.openInputStream(uri)?.use { input ->
                sourceFile.outputStream().use { input.copyTo(it) }
            } ?: throw ImportException(ImportError.UNREADABLE)
            addFile(
                sourceFile,
                isVideo = mime?.startsWith("video/") == true,
                extension = extensionFor(displayName, mime),
                name = displayName?.substringBeforeLast('.'),
                source = source,
                maker = null,
            )
        } finally {
            sourceFile.delete()
        }
    }

    /**
     * Downloads the sound behind a link someone shared (TikTok, Instagram, YouTube, ...) with yt-dlp
     * and adds it to the library like any other file, so it plays offline afterwards.
     */
    suspend fun importFromLink(url: String, known: SpotifySong? = null): Long =
        downloadLink(url, known).also { id ->
            // Remembered so the home screen can group sounds by where they came from.
            (if (known != null) "spotify" else ImportRules.sourceSite(url))?.let { SoundOrigins.save(context, id, it) }
        }

    private suspend fun downloadLink(url: String, known: SpotifySong?): Long = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "download-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            // Spotify: its audio is encrypted, so find the same song on YouTube by title and artist.
            // [known]: a song from a Spotify playlist, already named, so no page has to be read.
            val song = known ?: if (SpotifyLink.isSpotify(url)) spotifySong(url) ?: throw ImportException(ImportError.DOWNLOAD) else null
            // Fast route for TikTok: the sound straight from the post page (also photo posts).
            if (TikTokPage.isTikTok(url)) fromTikTokPage(url, dir)?.let { return@withContext it }
            // A named song: YouTube Music first (album version), then plain YouTube search.
            val targets = song?.let { listOf(SpotifyLink.musicSearchUrl(it), SpotifyLink.searchQuery(it)) } ?: listOf(url)
            val output = try {
                ensureDownloaderReady()
                try {
                    downloadFirst(targets, dir)
                } catch (e: Exception) {
                    if (e.message.orEmpty().contains("Unsupported URL")) throw e // an update won't help
                    // TikTok changes often; an outdated yt-dlp is the usual cause. Update once and retry.
                    Log.w(TAG, "Download failed, updating yt-dlp and retrying", e)
                    dir.listFiles()?.forEach { it.delete() }
                    updateDownloader()
                    downloadFirst(targets, dir)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Download failed for a shared link", e)
                throw ImportException(ImportError.DOWNLOAD)
            }
            val file = dir.listFiles()?.firstOrNull { !it.name.endsWith(".part") && it.length() > 0 }
                ?: throw ImportException(ImportError.DOWNLOAD) // e.g. skipped by --max-filesize
            val lines = output.lines().map { it.trim() }
            val field = { i: Int -> lines.getOrNull(i)?.takeIf { it.isNotBlank() && it != "NA" } }
            val title = song?.title ?: field(0)
            val maker = song?.artist ?: field(1)
            val id = addFile(
                file,
                isVideo = file.extension.lowercase() in setOf("mp4", "mov"),
                extension = file.extension.lowercase(),
                name = title?.take(MAX_NAME_LENGTH),
                source = SoundSource.LINK,
                maker = maker,
                // yt-dlp cannot tell a real song from a renamed TikTok upload, so no song info for TikTok there.
                songTitle = song?.title ?: field(2).takeUnless { TikTokPage.isTikTok(url) },
                songArtist = song?.artist ?: field(3).takeUnless { TikTokPage.isTikTok(url) },
            )
            song?.spotifyId?.let { SpotifyIds.save(context, id, it, fromSpotify = true) }
            (song?.coverUrl ?: field(4))?.takeIf { it.startsWith("https://") }?.let { saveCover(id, it) }
            id
        } finally {
            dir.deleteRecursively()
        }
    }

    /** The songs of a shared Spotify playlist or album, or null when the link is something else. */
    suspend fun spotifyCollection(url: String): SpotifyCollection? = withContext(Dispatchers.IO) {
        try {
            val path = SpotifyLink.collectionPath(url)
                ?: if (SpotifyLink.trackId(url) == null) SpotifyLink.collectionPath(finalUrl(url)) else null
            path?.let { SpotifyLink.parseCollection(get(SpotifyLink.embedUrlFor(it), desktop = true).use { s -> s.readBytes().toString(Charsets.UTF_8) }) }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the Spotify playlist", e)
            null
        }
    }

    /** Where a short link (spotify.link) ends up. */
    private fun finalUrl(url: String): String {
        val conn = open(url, desktop = true)
        try {
            conn.inputStream.use { it.readBytes() }
            return conn.url.toString()
        } finally {
            conn.disconnect()
        }
    }

    /** Title and artist of a shared Spotify track (short links are opened first). Null when unknown. */
    private fun spotifySong(url: String): SpotifySong? = try {
        val id = SpotifyLink.trackId(url) ?: SpotifyLink.trackId(finalUrl(url))
        id?.let { SpotifyLink.parseEmbed(get(SpotifyLink.embedUrl(it), desktop = true).use { s -> s.readBytes().toString(Charsets.UTF_8) }) }
            .also { if (it == null) Log.w(TAG, "No song data for Spotify link (track id: $id)") }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read the Spotify page", e)
        null
    }

    /**
     * Saves the sound (its trimmed part) as a WAV file in Music/Wavo, so other apps can use it.
     * Returns the file name.
     */
    suspend fun exportWav(sound: SoundEntity): String = withContext(Dispatchers.Default) {
        val raw = AudioDecoder.decode(File(sound.bestandspad))
        val frame = raw.channels * 2
        val toByte = { ms: Long -> ((ms * raw.sampleRate / 1000) * frame).coerceIn(0L, raw.bytes.size.toLong()).toInt() }
        val start = toByte(sound.trimStartMs)
        val end = toByte(sound.trimEndMs).let { if (it <= start) raw.bytes.size else it }
        val name = sound.naam.replace(Regex("""[\\/:*?"<>|]"""), "_").take(MAX_NAME_LENGTH) + ".wav"
        val write = { out: java.io.OutputStream -> WavWriter.write(out, raw.bytes, start, end - start, raw.channels, raw.sampleRate) }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "audio/wav")
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Music/Wavo")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw java.io.IOException("MediaStore refused the file")
            try {
                resolver.openOutputStream(uri)!!.use(write)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            // shortcut: Android 7 and older get the app's own Music folder (no storage permission); upgrade if anyone asks.
            val dirOut = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC) ?: context.filesDir
            File(dirOut, name).outputStream().use(write)
        }
        name
    }

    /** Imports the sound of a TikTok post via its web page, or returns null so yt-dlp can try. */
    private suspend fun fromTikTokPage(url: String, dir: File): Long? {
        val (file, sound) = try {
            val html = get(url).use { it.readBytes().toString(Charsets.UTF_8) }
            val mobile = TikTokPage.parseSound(html) ?: return null.also { Log.w(TAG, "No sound data in the TikTok page") }
            // The desktop page (videos only) also says whether the sound is a real song, and links it to Spotify.
            val desktop = if (mobile.original == null) {
                runCatching { TikTokPage.parseSound(get(url, desktop = true).use { it.readBytes().toString(Charsets.UTF_8) }) }.getOrNull()
            } else null
            val sound = mobile.copy(original = desktop?.original ?: mobile.original, spotifyId = mobile.spotifyId ?: desktop?.spotifyId)
            Log.i(TAG, "TikTok sound '${sound.title}' by '${sound.author}': original=${sound.original} spotify=${sound.spotifyId}")
            val conn = open(sound.audioUrl)
            val ext = if (conn.contentType.orEmpty().contains("mp4")) "m4a" else "mp3"
            val file = File(dir, "audio.$ext")
            try {
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
            } finally {
                conn.disconnect()
            }
            if (file.length() == 0L) return null
            file to sound
        } catch (e: Exception) {
            Log.w(TAG, "TikTok page route failed, trying yt-dlp", e)
            return null
        }
        val id = addFile(
            file,
            isVideo = false,
            extension = file.extension,
            name = sound.title?.take(MAX_NAME_LENGTH),
            source = SoundSource.LINK,
            maker = sound.author,
            // Only a sound TikTok marks as a real song gets song info: renamed uploads gave random Spotify matches.
            songTitle = sound.title.takeIf { sound.original == false },
            songArtist = sound.author.takeIf { sound.original == false },
        )
        sound.spotifyId?.let { SpotifyIds.save(context, id, it) }
        sound.coverUrl?.let { saveCover(id, it) }
        return id
    }

    private fun open(url: String, desktop: Boolean = false) = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        // TikTok gives a phone browser the post data (also for photo posts); Spotify sends a phone to its
        // app instead of the page, so it gets a desktop browser.
        setRequestProperty(
            "User-Agent",
            if (desktop) "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
            else "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36",
        )
        setRequestProperty("Referer", "https://www.tiktok.com/")
        setRequestProperty("Accept-Language", "en-US,en;q=0.9")
    }

    private fun get(url: String, desktop: Boolean = false): java.io.InputStream {
        val conn = open(url, desktop)
        if (conn.responseCode !in 200..299) throw java.io.IOException("HTTP ${conn.responseCode}")
        return conn.inputStream
    }

    /** The first target that downloads; the last error when none does. */
    private fun downloadFirst(targets: List<String>, dir: File): String {
        var last: Exception? = null
        for (target in targets) {
            try {
                dir.listFiles()?.forEach { it.delete() }
                return download(target, dir)
            } catch (e: Exception) {
                Log.w(TAG, "Download from ${target.substringBefore('?')} failed", e)
                last = e
            }
        }
        throw last ?: IllegalArgumentException("Nothing to download")
    }

    /** Downloads a song only to compare against (lyrics sync); it is never added to the library. */
    fun downloadReference(artist: String?, title: String, dir: File): File? = try {
        ensureDownloaderReady()
        val song = SpotifySong(title, artist, null)
        downloadFirst(listOf(SpotifyLink.musicSearchUrl(song), SpotifyLink.searchQuery(song)), dir)
        dir.listFiles()?.firstOrNull { !it.name.endsWith(".part") && it.length() > 0 }
    } catch (e: Exception) {
        Log.w(TAG, "Could not download a reference song", e)
        null
    }

    private fun download(url: String, dir: File): String {
        val request = YoutubeDLRequest(url)
            .addOption("--no-playlist")
            .addOption("--lazy-playlist") // a TikTok sound page is a list of videos: don't fetch it all first
            .addOption("--playlist-items", "1")
            // Audio only where the site has it (YouTube); TikTok has none: then the smallest video with sound.
            .addOption("-f", "ba[ext=m4a]/ba/w")
            .addOption("--max-filesize", "50M")
            .addOption("--extractor-retries", "3")
            .addOption("--retries", "3")
            .addOption("--socket-timeout", "15")
            .addOption("-o", "${dir.absolutePath}/audio.%(ext)s")
            .addOption("--no-simulate")
            .addOption("--print", "after_move:%(title)s")
            .addOption("--print", "after_move:%(uploader,creator,channel)s")
            .addOption("--print", "after_move:%(track)s")
            .addOption("--print", "after_move:%(artist,artists)s")
            .addOption("--print", "after_move:%(thumbnail)s")
        return YoutubeDL.getInstance().execute(request).out
    }

    /** Stores the video's cover picture as the sound's picture. Optional: a failure only leaves the drawn cover. */
    private fun saveCover(id: Long, url: String) {
        try {
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            try {
                if (conn.responseCode !in 200..299) return
                val bytes = conn.inputStream.use { it.readBytes() }
                val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
                // Square crop and downscale, so covers stay small and load fast in lists.
                val side = minOf(bitmap.width, bitmap.height)
                val square = android.graphics.Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
                val scaled = android.graphics.Bitmap.createScaledBitmap(square, minOf(side, 480), minOf(side, 480), true)
                val out = coverFile(context, id)
                out.parentFile?.mkdirs()
                out.outputStream().use { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not save cover picture", e)
        }
    }

    /** Fetches the newest yt-dlp, because sites like TikTok change often. Failures are only logged. */
    fun updateDownloader(): Boolean = try {
        ensureDownloaderReady()
        val status = YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        Log.i(TAG, "yt-dlp update: $status")
        true
    } catch (e: Exception) {
        Log.w(TAG, "Could not update yt-dlp", e)
        false
    }

    /** The first start unpacks Python and yt-dlp, which takes a few seconds: never call this on the main thread. */
    @Synchronized
    private fun ensureDownloaderReady() {
        if (!downloaderReady) {
            YoutubeDL.getInstance().init(context.applicationContext)
            downloaderReady = true
        }
    }

    /**
     * Moves a file into the library: checks it, keeps only the audio of a video, reads the length
     * and stores the sound. The caller removes [sourceFile] afterwards.
     */
    private suspend fun addFile(
        sourceFile: File,
        isVideo: Boolean,
        extension: String,
        name: String?,
        source: SoundSource,
        maker: String?,
        songTitle: String? = null,
        songArtist: String? = null,
    ): Long {
        if (sourceFile.length() == 0L) throw ImportException(ImportError.UNREADABLE)
        if (ImportRules.isTooLarge(sourceFile.length())) throw ImportException(ImportError.TOO_LARGE)
        val target = File(soundDir, "${UUID.randomUUID()}.${if (isVideo) "m4a" else extension}")
        try {
            if (isVideo) {
                val hasAudio = try {
                    AudioTrackExtractor.extractAudio(sourceFile, target)
                } catch (e: Exception) {
                    Log.e(TAG, "Could not read the audio of a video", e)
                    throw ImportException(ImportError.UNREADABLE)
                }
                if (!hasAudio) throw ImportException(ImportError.NO_AUDIO)
            } else if (!sourceFile.renameTo(target)) {
                sourceFile.copyTo(target, overwrite = true)
            }
            val duration = durationMs(target)
            if (ImportRules.isTooLong(duration)) throw ImportException(ImportError.TOO_LONG)
            val finalName = name?.takeIf { it.isNotBlank() } ?: "${defaultName()} ${System.currentTimeMillis() / 1000}"
            return sounds.insert(
                newSound(finalName, target, duration, source, maker).copy(liedTitel = songTitle, liedArtiest = songArtist),
            )
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    private fun defaultName() = context.getString(app.geluidsbibliotheek.R.string.default_sound_name)

    /** Adds a finished recording from the cache folder to the library. */
    suspend fun importRecording(file: File): Long = withContext(Dispatchers.IO) {
        val target = File(soundDir, "${UUID.randomUUID()}.m4a")
        try {
            file.copyTo(target)
            val duration = durationMs(target)
            val name = "${context.getString(app.geluidsbibliotheek.R.string.source_recording)} ${System.currentTimeMillis() / 1000}"
            sounds.insert(newSound(name, target, duration, SoundSource.RECORDING, maker = null))
        } catch (e: Exception) {
            target.delete()
            throw ImportException(ImportError.UNREADABLE)
        } finally {
            file.delete()
        }
    }

    suspend fun rename(id: Long, name: String) = withContext(Dispatchers.IO) {
        val sound = sounds.getById(id) ?: return@withContext
        sounds.update(sound.copy(naam = name.trim().ifBlank { sound.naam }))
    }

    /** Sets the trim range. Positions are clamped to the file, so the original stays untouched. */
    suspend fun setTrim(id: Long, startMs: Long, endMs: Long, silenceRemoved: Boolean) = withContext(Dispatchers.IO) {
        val sound = sounds.getById(id) ?: return@withContext
        val (start, end) = TrimMath.normalize(startMs, endMs, sound.duurMs)
        sounds.update(sound.copy(trimStartMs = start, trimEndMs = end, stilteVerwijderd = silenceRemoved))
    }

    /** Restores the original: the whole file plays again. Nothing on disk changes. */
    suspend fun restoreOriginal(id: Long) = withContext(Dispatchers.IO) {
        val sound = sounds.getById(id) ?: return@withContext
        sounds.update(sound.copy(trimStartMs = 0L, trimEndMs = sound.duurMs, stilteVerwijderd = false))
    }

    /**
     * Finds the silent tail of the original file and sets the end to where the sound stops.
     * Returns false when there is no silent tail to remove.
     */
    suspend fun removeTrailingSilence(id: Long, thresholdDb: Float): Boolean = withContext(Dispatchers.Default) {
        val sound = sounds.getById(id) ?: return@withContext false
        val pcm = AudioDecoder.decodeMono(File(sound.bestandspad))
        val silenceStart = SilenceDetector.trailingSilenceStartMs(pcm.samples, pcm.sampleRate, thresholdDb)
            ?: return@withContext false
        val end = silenceStart.coerceAtMost(sound.duurMs)
        sounds.update(sound.copy(trimEndMs = end, stilteVerwijderd = true))
        true
    }

    /** Waveform peaks for drawing. Computed once from the audio and cached in a file. */
    suspend fun waveform(id: Long, buckets: Int = 200): FloatArray = withContext(Dispatchers.Default) {
        val sound = sounds.getById(id) ?: return@withContext FloatArray(0)
        val cache = File(waveformDir, "$id-$buckets.txt")
        if (cache.exists()) {
            val cached = cache.readText().split(',').mapNotNull { it.toFloatOrNull() }
            if (cached.size == buckets) return@withContext cached.toFloatArray()
        }
        val peaks = Waveform.peaks(AudioDecoder.decodeMono(File(sound.bestandspad)).samples, buckets)
        cache.writeText(peaks.joinToString(","))
        peaks
    }

    /** Deletes the sound, its file and its waveform cache. Removes it from every playlist first. */
    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        val sound = sounds.getById(id) ?: return@withContext
        playlists.deleteItemsOfSound(id)
        sounds.delete(id)
        File(sound.bestandspad).delete()
        coverFile(context, id).delete()
        waveformDir.listFiles { file -> file.name.startsWith("$id-") }?.forEach { it.delete() }
    }

    private fun newSound(name: String, file: File, durationMs: Long, source: SoundSource, maker: String?) = SoundEntity(
        naam = name,
        bestandspad = file.absolutePath,
        duurMs = durationMs,
        trimStartMs = 0L,
        trimEndMs = durationMs,
        toegevoegdOp = System.currentTimeMillis(),
        bron = source.key,
        makerNaam = maker,
    )

    /** Length in ms, or throws UNREADABLE when the file has no readable duration. */
    private fun durationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (duration == null || duration <= 0L) throw ImportException(ImportError.UNREADABLE)
            return duration
        } catch (e: ImportException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the duration of ${file.name}", e)
            throw ImportException(ImportError.UNREADABLE)
        } finally {
            retriever.release()
        }
    }

    private fun queryNameAndSize(uri: Uri): Pair<String?, Long?> {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }
                        ?.let { cursor.getString(it) }
                    val size = cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                        ?.let { cursor.getLong(it) }
                    return name to size
                }
            }
        return null to null
    }

    private fun extensionFor(name: String?, mime: String?): String {
        val fromName = name?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= 5 }
        if (fromName != null) return fromName.lowercase()
        return when (mime) {
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            else -> "audio"
        }
    }

    @Volatile
    private var downloaderReady = false

    private companion object {
        const val TAG = "GB.Sounds"
        const val MAX_NAME_LENGTH = 80
    }
}
