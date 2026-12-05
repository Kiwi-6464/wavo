package app.geluidsbibliotheek.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 1 is the first release. Add a Migration object here for every schema change
 * (version 2 and up), and list it in [MIGRATIONS]. Schemas are exported to app/schemas.
 */
@Database(
    entities = [SoundEntity::class, PlaylistEntity::class, PlaylistItemEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun soundDao(): SoundDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        const val NAME = "geluidsbibliotheek.db"

        /** Version 2: song title and artist, so a sound can be matched with Spotify. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sound ADD COLUMN liedTitel TEXT")
                db.execSQL("ALTER TABLE sound ADD COLUMN liedArtiest TEXT")
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
    }
}
