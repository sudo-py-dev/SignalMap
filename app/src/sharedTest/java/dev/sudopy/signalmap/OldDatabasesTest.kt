package dev.sudopy.signalmap

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID
import dev.sudopy.signalmap.data.Result
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The tables exactly as each released version made them. */
@RunWith(AndroidJUnit4::class)
class OldDatabasesTest {
    private val steps = listOf(
        listOf("CREATE TABLE checks (id INTEGER PRIMARY KEY, survey INTEGER NOT NULL, result TEXT NOT NULL, at_ms INTEGER NOT NULL, lat REAL, lon REAL, accuracy REAL)"),
        listOf("ALTER TABLE checks ADD COLUMN rssi_dbm INTEGER", "ALTER TABLE checks ADD COLUMN long_range INTEGER NOT NULL DEFAULT 0"),
        listOf(
            "ALTER TABLE checks ADD COLUMN project_id INTEGER NOT NULL DEFAULT $DEFAULT_PROJECT_ID",
            "CREATE TABLE projects (id INTEGER PRIMARY KEY, name TEXT COLLATE NOCASE UNIQUE)",
            "INSERT INTO projects (id) VALUES ($DEFAULT_PROJECT_ID)",
            "CREATE INDEX checks_project_history ON checks (project_id, id)",
        ),
        listOf("ALTER TABLE checks ADD COLUMN map_point INTEGER NOT NULL DEFAULT 0"),
        listOf("ALTER TABLE checks ADD COLUMN rssi_raw INTEGER"),
        listOf("ALTER TABLE checks ADD COLUMN snr_db REAL", "ALTER TABLE checks ADD COLUMN frequency_mhz REAL"),
        listOf("ALTER TABLE checks ADD COLUMN station_name TEXT"),
    )

    @Test fun checksFromEveryOlderVersionAreStillThere() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (version in 1..steps.size) {
            val name = "old-$version.db"
            context.deleteDatabase(name)
            context.openOrCreateDatabase(name, 0, null).use { old: SQLiteDatabase ->
                steps.take(version).flatten().forEach(old::execSQL)
                old.execSQL("INSERT INTO checks (id, survey, result, at_ms, lat, lon, accuracy) VALUES (3, 5, 'WEAK', 123, 32.1, 34.7, 8)")
                old.version = version
            }
            try {
                CheckStore(context, name).use { store ->
                    val saved = store.load().single()
                    assertEquals("version $version", listOf(3L, 5L, Result.WEAK, 123L), listOf(saved.id, saved.surveyId, saved.result, saved.checkedAtMs))
                    assertEquals("version $version", 32.1, requireNotNull(saved.fix).latitude, 0.0)
                    val added = store.save(Check(0, 6, Result.GOOD, 456, null, longRange = null, snrDb = 3.5, station = "North"))
                    assertEquals("version $version", listOf(saved, added), store.load())
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
    }
}
