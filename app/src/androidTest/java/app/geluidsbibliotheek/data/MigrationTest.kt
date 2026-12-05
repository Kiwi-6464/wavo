package app.geluidsbibliotheek.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks that a version 1 database still opens with the current code, once migrations are added.
 * This is an instrumented test: it needs a device or emulator, so it was NOT run in this build.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val databaseName = "migration-test.db"
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun version1_database_opens_and_keeps_its_rows() {
        val raw = helper.createDatabase(databaseName, 1)
        raw.execSQL(
            "INSERT INTO sound (naam, bestandspad, duurMs, trimStartMs, trimEndMs, stilteVerwijderd, " +
                "toegevoegdOp, bron, makerNaam) VALUES ('test', '/tmp/test.m4a', 1000, 0, 1000, 0, 1, 'bestand', NULL)",
        )
        raw.close()

        // Runs 1 -> 2 and checks the result against the exported version 2 schema.
        helper.runMigrationsAndValidate(databaseName, 2, true, *AppDatabase.MIGRATIONS).close()
        val database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(*AppDatabase.MIGRATIONS)
            .build()
        val sound = runBlocking { database.soundDao().getById(1) }
        database.close()

        assertEquals("test", sound?.naam)
        assertEquals(null, sound?.liedTitel)
    }
}
