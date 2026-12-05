package app.geluidsbibliotheek.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SoundDao {
    @Query("SELECT * FROM sound")
    fun observeAll(): Flow<List<SoundEntity>>

    @Query("SELECT * FROM sound WHERE id = :id")
    fun observeById(id: Long): Flow<SoundEntity?>

    @Query("SELECT * FROM sound WHERE id = :id")
    suspend fun getById(id: Long): SoundEntity?

    @Insert
    suspend fun insert(sound: SoundEntity): Long

    @Update
    suspend fun update(sound: SoundEntity)

    @Query("DELETE FROM sound WHERE id = :id")
    suspend fun delete(id: Long)
}

/** A playlist with the number of sounds in it. */
data class PlaylistSummary(
    val id: Long,
    val naam: String,
    val aangemaaktOp: Long,
    val aantal: Int,
)

/** One row of a playlist, in playlist order. [itemId] is the playlist_item id, used for reordering. */
data class PlaylistEntry(
    val itemId: Long,
    val soundId: Long,
    val naam: String,
    val duurMs: Long,
    val positie: Int,
)

@Dao
interface PlaylistDao {
    @Query(
        "SELECT p.id AS id, p.naam AS naam, p.aangemaaktOp AS aangemaaktOp, COUNT(pi.id) AS aantal " +
            "FROM playlist p LEFT JOIN playlist_item pi ON pi.playlistId = p.id " +
            "GROUP BY p.id ORDER BY p.naam COLLATE NOCASE",
    )
    fun observeSummaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlist WHERE id = :id")
    fun observeById(id: Long): Flow<PlaylistEntity?>

    @Query(
        "SELECT pi.id AS itemId, s.id AS soundId, s.naam AS naam, s.duurMs AS duurMs, pi.positie AS positie " +
            "FROM playlist_item pi INNER JOIN sound s ON s.id = pi.soundId " +
            "WHERE pi.playlistId = :playlistId ORDER BY pi.positie",
    )
    fun observeEntries(playlistId: Long): Flow<List<PlaylistEntry>>

    @Query(
        "SELECT s.* FROM sound s INNER JOIN playlist_item pi ON pi.soundId = s.id " +
            "WHERE pi.playlistId = :playlistId ORDER BY pi.positie",
    )
    suspend fun soundsInOrder(playlistId: Long): List<SoundEntity>

    /** Every playlist entry, in order: used to draw the cover mosaic of each playlist. */
    @Query("SELECT * FROM playlist_item ORDER BY playlistId, positie")
    fun observeAllItems(): Flow<List<PlaylistItemEntity>>

    @Query("SELECT playlistId FROM playlist_item WHERE soundId = :soundId")
    fun observePlaylistIdsForSound(soundId: Long): Flow<List<Long>>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlist SET naam = :naam WHERE id = :id")
    suspend fun renamePlaylist(id: Long, naam: String)

    @Query("DELETE FROM playlist WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_item WHERE playlistId = :playlistId")
    suspend fun deleteItemsOfPlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_item WHERE soundId = :soundId")
    suspend fun deleteItemsOfSound(soundId: Long)

    @Query("DELETE FROM playlist_item WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)

    @Query("DELETE FROM playlist_item WHERE playlistId = :playlistId AND soundId = :soundId")
    suspend fun deleteItemFor(playlistId: Long, soundId: Long)

    @Query("SELECT COUNT(*) FROM playlist_item WHERE playlistId = :playlistId AND soundId = :soundId")
    suspend fun countItemFor(playlistId: Long, soundId: Long): Int

    @Query("SELECT COALESCE(MAX(positie), -1) FROM playlist_item WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int

    @Insert
    suspend fun insertItem(item: PlaylistItemEntity): Long

    @Query("UPDATE playlist_item SET positie = :positie WHERE id = :itemId")
    suspend fun setPosition(itemId: Long, positie: Int)
}
