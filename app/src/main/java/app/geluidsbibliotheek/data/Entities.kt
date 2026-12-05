package app.geluidsbibliotheek.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Where a sound came from. Stored as its [key]. */
enum class SoundSource(val key: String) {
    SHARE("share"),
    FILE("bestand"),
    RECORDING("opname"),
    LINK("link");

    companion object {
        fun fromKey(key: String): SoundSource = entries.firstOrNull { it.key == key } ?: FILE
    }
}

/**
 * One sound in the library. The file at [bestandspad] is never changed by trimming:
 * only [trimStartMs] and [trimEndMs] are stored, so restoring the original always works.
 */
@Entity(tableName = "sound")
data class SoundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val naam: String,
    val bestandspad: String,
    val duurMs: Long,
    val trimStartMs: Long = 0,
    val trimEndMs: Long,
    val stilteVerwijderd: Boolean = false,
    val toegevoegdOp: Long,
    val bron: String,
    /** The uploader of a sound downloaded from a link, otherwise null. */
    val makerNaam: String? = null,
    /** Song title as the source site names it (TikTok's "music"), used to look it up on Spotify. Version 2. */
    val liedTitel: String? = null,
    /** Artist of that song. Version 2. */
    val liedArtiest: String? = null,
)

@Entity(tableName = "playlist")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val naam: String,
    val aangemaaktOp: Long,
)

/** One place of a sound in a playlist. A sound can be in several playlists. */
@Entity(tableName = "playlist_item")
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val soundId: Long,
    val positie: Int,
)
