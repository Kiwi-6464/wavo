package app.geluidsbibliotheek.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import app.geluidsbibliotheek.audio.AudioDecoder
import app.geluidsbibliotheek.audio.AudioTrackExtractor
import app.geluidsbibliotheek.domain.ImportRules
import app.geluidsbibliotheek.domain.SilenceDetector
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
    suspend fun importFromLink(url: String): Long = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "download-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val output = try {
                ensureDownloaderReady()
                val request = YoutubeDLRequest(url)
                    .addOption("--no-playlist")
                    .addOption("--playlist-items", "1") // a TikTok sound page is a list of videos: take one
                    .addOption("-f", "ba[ext=m4a]/ba/b")
                    .addOption("--max-filesize", "50M")
                    .addOption("-o", "${dir.absolutePath}/audio.%(ext)s")
                    .addOption("--no-simulate")
                    .addOption("--print", "after_move:%(title)s")
                    .addOption("--print", "after_move:%(uploader,creator,channel)s")
                    .addOption("--print", "after_move:%(track)s")
                    .addOption("--print", "after_move:%(artist,artists)s")
                    .addOption("--print", "after_move:%(thumbnail)s")
                YoutubeDL.getInstance().execute(request).out
            } catch (e: Exception) {
                Log.e(TAG, "Download failed for a shared link", e)
                throw ImportException(ImportError.DOWNLOAD)
            }
            val file = dir.listFiles()?.firstOrNull { !it.name.endsWith(".part") && it.length() > 0 }
                ?: throw ImportException(ImportError.DOWNLOAD) // e.g. skipped by --max-filesize
            val lines = output.lines().map { it.trim() }
            val field = { i: Int -> lines.getOrNull(i)?.takeIf { it.isNotBlank() && it != "NA" } }
            val title = field(0)
            val maker = field(1)
            val id = addFile(
                file,
                isVideo = file.extension.lowercase() in setOf("mp4", "mov"),
                extension = file.extension.lowercase(),
                name = title?.take(MAX_NAME_LENGTH),
                source = SoundSource.LINK,
                maker = maker,
                songTitle = field(2),
                songArtist = field(3),
            )
            field(4)?.takeIf { it.startsWith("https://") }?.let { saveCover(id, it) }
            id
        } finally {
            dir.deleteRecursively()
        }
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
