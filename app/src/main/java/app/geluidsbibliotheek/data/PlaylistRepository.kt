package app.geluidsbibliotheek.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Playlists. Deleting a playlist removes only its entries; the sounds themselves stay in the library.
 */
class PlaylistRepository(private val dao: PlaylistDao) {
    val summaries = dao.observeSummaries()

    /** Up to four sound ids per playlist, for its cover mosaic. */
    val coverIds = dao.observeAllItems().map { items ->
        items.groupBy({ it.playlistId }, { it.soundId }).mapValues { it.value.take(4) }
    }

    fun observe(id: Long) = dao.observeById(id)

    fun entries(id: Long) = dao.observeEntries(id)

    fun playlistIdsFor(soundId: Long) = dao.observePlaylistIdsForSound(soundId)

    suspend fun create(name: String): Long = withContext(Dispatchers.IO) {
        dao.insertPlaylist(PlaylistEntity(naam = name.trim().ifBlank { "Afspeellijst" }, aangemaaktOp = System.currentTimeMillis()))
    }

    suspend fun rename(id: Long, name: String) = withContext(Dispatchers.IO) {
        dao.renamePlaylist(id, name.trim().ifBlank { return@withContext })
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteItemsOfPlaylist(id)
        dao.deletePlaylist(id)
    }

    /** Adds a sound at the end of the playlist, unless it is already there. */
    suspend fun addSound(playlistId: Long, soundId: Long) = withContext(Dispatchers.IO) {
        if (dao.countItemFor(playlistId, soundId) > 0) return@withContext
        val position = dao.maxPosition(playlistId) + 1
        dao.insertItem(PlaylistItemEntity(playlistId = playlistId, soundId = soundId, positie = position))
    }

    suspend fun removeSound(playlistId: Long, soundId: Long) = withContext(Dispatchers.IO) {
        dao.deleteItemFor(playlistId, soundId)
    }

    suspend fun removeEntry(itemId: Long) = withContext(Dispatchers.IO) {
        dao.deleteItem(itemId)
    }

    /** Stores the new order: the first item id gets position 0, and so on. */
    suspend fun reorder(itemIdsInOrder: List<Long>) = withContext(Dispatchers.IO) {
        itemIdsInOrder.forEachIndexed { index, itemId -> dao.setPosition(itemId, index) }
    }

    suspend fun soundsInOrder(playlistId: Long): List<SoundEntity> = withContext(Dispatchers.IO) {
        dao.soundsInOrder(playlistId)
    }
}
