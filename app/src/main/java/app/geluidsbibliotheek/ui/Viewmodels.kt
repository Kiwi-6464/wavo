package app.geluidsbibliotheek.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.geluidsbibliotheek.audio.PlaybackUi
import app.geluidsbibliotheek.audio.PlayerConnection
import app.geluidsbibliotheek.audio.Recorder
import app.geluidsbibliotheek.data.PlaylistEntity
import app.geluidsbibliotheek.data.PlaylistEntry
import app.geluidsbibliotheek.data.PlaylistRepository
import app.geluidsbibliotheek.data.PlaylistSummary
import app.geluidsbibliotheek.data.SettingsRepository
import app.geluidsbibliotheek.data.SoundEntity
import app.geluidsbibliotheek.data.SoundRepository
import app.geluidsbibliotheek.data.SoundSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.util.Log

private const val TAG = "GB.ViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

/** Maximum length of an own recording. */
const val MAX_RECORDING_MS = 60_000L

// ---------- Library ----------

enum class SortMode { NAME, ADDED, DURATION }

enum class SourceFilter { ALL, SHARE, FILE, RECORDING }

/** The blocks of the home screen: where a sound came from. Order = order on screen. */
enum class SoundGroup { TIKTOK, INSTAGRAM, SPOTIFY, LINKS, FILES, RECORDINGS }

data class LibraryUi(
    val items: List<SoundEntity> = emptyList(),
    val totalCount: Int = 0,
    val query: String = "",
    val sort: SortMode = SortMode.ADDED,
    val filter: SourceFilter = SourceFilter.ALL,
    val loaded: Boolean = false,
    /** [items] split by origin, each block in the chosen sort order; empty blocks are left out. */
    val groups: List<Pair<SoundGroup, List<SoundEntity>>> = emptyList(),
)

class LibraryViewModel(private val sounds: SoundRepository, private val originOf: (Long) -> String?) : ViewModel() {
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(SortMode.ADDED)
    private val filter = MutableStateFlow(SourceFilter.ALL)

    val ui: StateFlow<LibraryUi> = combine(sounds.all, query, sort, filter) { all, q, s, f ->
        val filtered = all.filter { sound ->
            val sourceOk = when (f) {
                SourceFilter.ALL -> true
                // Shared links are shares too, the app just downloaded the file itself.
                SourceFilter.SHARE -> SoundSource.fromKey(sound.bron).let { it == SoundSource.SHARE || it == SoundSource.LINK }
                SourceFilter.FILE -> SoundSource.fromKey(sound.bron) == SoundSource.FILE
                SourceFilter.RECORDING -> SoundSource.fromKey(sound.bron) == SoundSource.RECORDING
            }
            sourceOk && (q.isBlank() || sound.naam.contains(q.trim(), ignoreCase = true))
        }
        val sorted = when (s) {
            SortMode.NAME -> filtered.sortedBy { it.naam.lowercase() }
            SortMode.ADDED -> filtered.sortedByDescending { it.toegevoegdOp }
            SortMode.DURATION -> filtered.sortedByDescending { it.duurMs }
        }
        val groups = sorted.groupBy { groupOf(it) }.toList().sortedBy { it.first.ordinal }
        LibraryUi(sorted, all.size, q, s, f, loaded = true, groups = groups)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LibraryUi())

    private fun groupOf(sound: SoundEntity): SoundGroup = when (originOf(sound.id)) {
        "tiktok" -> SoundGroup.TIKTOK
        "instagram" -> SoundGroup.INSTAGRAM
        "spotify" -> SoundGroup.SPOTIFY
        else -> when (SoundSource.fromKey(sound.bron)) {
            SoundSource.LINK -> SoundGroup.LINKS
            SoundSource.RECORDING -> SoundGroup.RECORDINGS
            else -> SoundGroup.FILES
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun setSort(value: SortMode) {
        sort.value = value
    }

    fun setFilter(value: SourceFilter) {
        filter.value = value
    }
}

// ---------- Sound detail ----------

enum class SoundNotice { SILENCE_REMOVED, NO_SILENCE, SILENCE_FAILED, RESTORED, RENAMED }

class SoundViewModel(
    private val soundId: Long,
    private val sounds: SoundRepository,
    private val playlists: PlaylistRepository,
    private val settings: SettingsRepository,
    private val player: PlayerConnection,
) : ViewModel() {

    val sound: StateFlow<SoundEntity?> = sounds.observe(soundId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val playlistIds: StateFlow<List<Long>> = playlists.playlistIdsFor(soundId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allPlaylists: StateFlow<List<PlaylistSummary>> = playlists.summaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val playback: StateFlow<PlaybackUi> = player.state

    private val _waveform = MutableStateFlow(FloatArray(0))
    val waveform: StateFlow<FloatArray> = _waveform.asStateFlow()

    /** Trim handles while the person drags them; saved when the drag ends. */
    private val _draft = MutableStateFlow<Pair<Long, Long>?>(null)
    val draft: StateFlow<Pair<Long, Long>?> = _draft.asStateFlow()

    private val _loop = MutableStateFlow(false)
    val loop: StateFlow<Boolean> = _loop.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _notice = MutableStateFlow<SoundNotice?>(null)
    val notice: StateFlow<SoundNotice?> = _notice.asStateFlow()

    init {
        viewModelScope.launch {
            _loop.value = settings.settings.first().loopDefault
            _waveform.value = try {
                sounds.waveform(soundId)
            } catch (e: Exception) {
                // An unreadable file still shows its details; only the picture is missing.
                Log.e(TAG, "Could not draw the waveform", e)
                FloatArray(0)
            }
        }
    }

    fun setVolume(volume: Float) = player.setVolume(volume)

    fun setDraft(startMs: Long, endMs: Long) {
        _draft.value = startMs to endMs
    }

    /** Saves the dragged trim handles. Nothing in the file changes. */
    fun commitDraft() {
        val (start, end) = _draft.value ?: return
        val current = sound.value ?: return
        viewModelScope.launch {
            sounds.setTrim(soundId, start, end, silenceRemoved = current.stilteVerwijderd)
            _draft.value = null
        }
    }

    fun removeSilence() {
        viewModelScope.launch {
            _busy.value = true
            try {
                val threshold = settings.settings.first().silenceThresholdDb
                val changed = sounds.removeTrailingSilence(soundId, threshold)
                _notice.value = if (changed) SoundNotice.SILENCE_REMOVED else SoundNotice.NO_SILENCE
            } catch (e: Exception) {
                Log.e(TAG, "Silence removal failed", e)
                _notice.value = SoundNotice.SILENCE_FAILED
            } finally {
                _busy.value = false
            }
        }
    }

    fun restoreOriginal() {
        viewModelScope.launch {
            sounds.restoreOriginal(soundId)
            _notice.value = SoundNotice.RESTORED
        }
    }

    fun rename(name: String) {
        viewModelScope.launch {
            sounds.rename(soundId, name)
            _notice.value = SoundNotice.RENAMED
        }
    }

    fun setLoop(enabled: Boolean) {
        _loop.value = enabled
        if (playback.value.soundId == soundId) player.setLoop(enabled)
    }

    /** Plays this sound, or pauses it when it is already playing. */
    fun togglePlay() {
        val current = sound.value ?: return
        if (playback.value.soundId == soundId && playback.value.hasItem) {
            player.setLoop(_loop.value) // it may have been started elsewhere with other repeat settings
            player.togglePlayPause()
        } else {
            viewModelScope.launch {
                val pause = settings.settings.first().loopPauseMs
                player.playSound(current, loop = _loop.value, pauseMs = pause)
            }
        }
    }

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    fun seekBy(deltaMs: Long) = player.seekBy(deltaMs)

    fun setInPlaylist(playlistId: Long, included: Boolean) {
        viewModelScope.launch {
            if (included) playlists.addSound(playlistId, soundId) else playlists.removeSound(playlistId, soundId)
        }
    }

    /** Makes a new playlist and puts this sound in it straight away. */
    fun createPlaylistWithSound(name: String) {
        viewModelScope.launch { playlists.addSound(playlists.create(name), soundId) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            sounds.delete(soundId)
            onDone()
        }
    }

    fun consumeNotice() {
        _notice.value = null
    }
}

// ---------- Playlists ----------

class PlaylistsViewModel(private val playlists: PlaylistRepository) : ViewModel() {
    val summaries: StateFlow<List<PlaylistSummary>> = playlists.summaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val coverIds: StateFlow<Map<Long, List<Long>>> = playlists.coverIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    fun create(name: String) {
        viewModelScope.launch { playlists.create(name) }
    }
}

class PlaylistDetailViewModel(
    private val playlistId: Long,
    private val playlists: PlaylistRepository,
    private val player: PlayerConnection,
) : ViewModel() {
    val playlist: StateFlow<PlaylistEntity?> = playlists.observe(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val dbEntries = playlists.entries(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    /** The order while a drag is in progress. Null means "use the stored order". */
    private val dragOrder = MutableStateFlow<List<PlaylistEntry>?>(null)

    val entries: StateFlow<List<PlaylistEntry>> = combine(dbEntries, dragOrder) { stored, dragging ->
        dragging ?: stored
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _repeatAll = MutableStateFlow(true)
    val repeatAll: StateFlow<Boolean> = _repeatAll.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    val playback: StateFlow<PlaybackUi> = player.state

    /** Moves one entry up (-1) or down (+1) in the draft order. Used by drag-and-drop and by the buttons. */
    fun nudge(itemId: Long, delta: Int) {
        val current = (dragOrder.value ?: entries.value).toMutableList()
        val from = current.indexOfFirst { it.itemId == itemId }
        val to = from + delta
        if (from < 0 || to !in current.indices) return
        current.add(to, current.removeAt(from))
        dragOrder.value = current
    }

    fun saveOrder() {
        val order = dragOrder.value ?: return
        viewModelScope.launch {
            playlists.reorder(order.map { it.itemId })
            dragOrder.value = null
        }
    }

    fun removeEntry(itemId: Long) {
        viewModelScope.launch { playlists.removeEntry(itemId) }
    }

    fun setRepeatAll(value: Boolean) {
        _repeatAll.value = value
    }

    fun setShuffle(value: Boolean) {
        _shuffle.value = value
    }

    fun playAll() {
        viewModelScope.launch {
            val sounds = playlists.soundsInOrder(playlistId)
            player.playQueue(sounds, repeatAll = _repeatAll.value, shuffle = _shuffle.value)
        }
    }

    fun rename(name: String) {
        viewModelScope.launch { playlists.rename(playlistId, name) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            playlists.delete(playlistId)
            onDone()
        }
    }
}

// ---------- Recording ----------

data class RecordUi(
    val recording: Boolean = false,
    val elapsedMs: Long = 0L,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val failed: Boolean = false,
)

class RecordViewModel(
    private val recorder: Recorder,
    private val sounds: SoundRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(RecordUi())
    val ui: StateFlow<RecordUi> = _ui.asStateFlow()
    private var timer: Job? = null

    /** Call only after the microphone permission is granted. */
    fun start() {
        if (recorder.isRecording) return
        if (!recorder.start(MAX_RECORDING_MS.toInt())) {
            _ui.value = RecordUi(failed = true)
            return
        }
        _ui.value = RecordUi(recording = true)
        val startedAt = System.currentTimeMillis()
        timer = viewModelScope.launch {
            while (true) {
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed >= MAX_RECORDING_MS) {
                    stopAndSave()
                    break
                }
                _ui.value = _ui.value.copy(elapsedMs = elapsed)
                delay(200)
            }
        }
    }

    fun stopAndSave() {
        timer?.cancel()
        timer = null
        viewModelScope.launch {
            _ui.value = _ui.value.copy(recording = false, saving = true)
            val file = recorder.stop()
            if (file == null) {
                _ui.value = RecordUi(failed = true)
                return@launch
            }
            try {
                sounds.importRecording(file)
                _ui.value = RecordUi(saved = true)
            } catch (e: Exception) {
                Log.e(TAG, "Saving the recording failed", e)
                _ui.value = RecordUi(failed = true)
            }
        }
    }

    override fun onCleared() {
        if (recorder.isRecording) recorder.stop()?.delete()
        super.onCleared()
    }
}

// ---------- Settings ----------

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    val state = settings.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        app.geluidsbibliotheek.data.AppSettings(),
    )

    fun setTheme(value: String) = launchSet { settings.setTheme(value) }

    /** Saves the language, then runs [onSaved] (the activity restarts so the new language applies). */
    fun setLanguage(value: String, onSaved: () -> Unit) {
        viewModelScope.launch {
            settings.setLanguage(value)
            onSaved()
        }
    }

    fun setSilenceThreshold(value: Float) = launchSet { settings.setSilenceThreshold(value) }

    fun setLoopDefault(value: Boolean) = launchSet { settings.setLoopDefault(value) }

    fun setLoopPause(value: Long) = launchSet { settings.setLoopPause(value) }

    private fun launchSet(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
