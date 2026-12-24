package dev.sudopy.signalmap

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.CHECK_CSV_HEADER
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID
import dev.sudopy.signalmap.data.EXTENDED_CHECK_CSV_HEADER
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.SurveyProject
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.data.readCheckCsv
import dev.sudopy.signalmap.data.signalLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CheckStoreTest {
    @Test fun v5ProjectsUpgradeAndFourRadioValuesSurviveReopenAndCsv() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "radio-upgrade-${UUID.randomUUID()}.db"
        try {
            val projectId = 20L
            val historic = Check(0, 1, Result.GOOD, 123, mapPoint(32.1, 34.7), longRange = true, rawRssi = 172)
            context.openOrCreateDatabase(name, 0, null).use { legacy ->
                legacy.execSQL("CREATE TABLE projects (id INTEGER PRIMARY KEY, name TEXT COLLATE NOCASE UNIQUE)")
                legacy.execSQL("INSERT INTO projects VALUES ($projectId, 'Existing survey')")
                legacy.execSQL(
                    "CREATE TABLE checks (id INTEGER PRIMARY KEY, survey INTEGER NOT NULL, result TEXT NOT NULL, at_ms INTEGER NOT NULL, " +
                        "lat REAL, lon REAL, accuracy REAL, rssi_dbm INTEGER, long_range INTEGER NOT NULL DEFAULT 0, " +
                        "project_id INTEGER NOT NULL, map_point INTEGER NOT NULL DEFAULT 0, rssi_raw INTEGER)",
                )
                legacy.execSQL("CREATE INDEX checks_project_history ON checks (project_id, id)")
                legacy.execSQL("INSERT INTO checks VALUES (1, 1, 'GOOD', 123, 32.1, 34.7, NULL, NULL, 1, $projectId, 1, 172)")
                legacy.version = 5
            }
            val added = Check(0, 2, Result.MEDIUM, 456, null, longRange = null, rawRssi = -108, snrDb = -3.25, frequencyMhz = 433.92, station = "Test, Station")
            CheckStore(context, name).use { migrated ->
                assertEquals(historic, migrated.load(projectId).single().copy(id = 0))
                val legacy = StringBuilder().also { migrated.writeCsv(it, projectId) }
                assertEquals(CHECK_CSV_HEADER, legacy.lineSequence().first())
                migrated.save(added, projectId)
            }
            CheckStore(context, name).use { reopened ->
                assertEquals(listOf(historic, added), reopened.load(projectId).map { it.copy(id = 0) })
                val exported = StringBuilder().also { reopened.writeCsv(it, projectId) }
                assertEquals(EXTENDED_CHECK_CSV_HEADER, exported.lineSequence().first())
                val read = readCheckCsv(exported.toString().reader())
                assertEquals(listOf(historic, added), read)
                val target = reopened.createProject("Round trip")
                assertEquals(2, reopened.mergeCsvChecks(read, target.id))
                assertEquals(0, reopened.mergeCsvChecks(read, target.id))
                assertEquals(read, reopened.load(target.id).map { it.copy(id = 0) })
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun importsIntoSelectedProjectWithoutDuplicatingExistingChecks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "checks-import-test-${UUID.randomUUID()}.db"
        try {
            CheckStore(context, name).use { store ->
                val target = store.createProject("Imported survey")
                val pinned = Check(0, 1, Result.GOOD, 123, mapPoint(32.1, 34.7))
                val unpinned = Check(0, 1, Result.WEAK, 456, null)
                val original = store.save(pinned)
                store.save(pinned, target.id)
                val rows = listOf(pinned, unpinned, pinned)
                assertEquals(2, store.mergeCsvChecks(rows, target.id))
                assertEquals(0, store.mergeCsvChecks(rows, target.id))
                val imported = store.load(target.id)
                assertEquals(rows, imported.map { it.copy(id = 0) })
                assertEquals(listOf(imported.last(), imported.first()), store.latestPins(10, target.id))
                assertEquals(listOf(original), store.load())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun rollsBackTheWholeImportWhenOneInsertFails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "checks-import-rollback-${UUID.randomUUID()}.db"
        try {
            CheckStore(context, name).use { store ->
                val original = store.save(Check(0, 1, Result.GOOD, 123, null))
                store.writableDatabase.execSQL(
                    "CREATE TRIGGER fail_weak BEFORE INSERT ON checks WHEN NEW.result = 'WEAK' " +
                        "BEGIN SELECT RAISE(ABORT, 'test failure'); END",
                )
                val rows = listOf(Check(0, 2, Result.GOOD, 456, null), Check(0, 2, Result.WEAK, 789, null))
                assertThrows(SQLiteConstraintException::class.java) { store.mergeCsvChecks(rows, DEFAULT_PROJECT_ID) }
                assertEquals(listOf(original), store.load())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun importRejectsMissingProjectAndRollsBackCancellation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "checks-import-cancel-${UUID.randomUUID()}.db"
        try {
            CheckStore(context, name).use { store ->
                val rows = listOf(Check(0, 1, Result.GOOD, 123, null), Check(0, 2, Result.WEAK, 456, null))
                assertThrows(IllegalArgumentException::class.java) { store.mergeCsvChecks(rows, Long.MAX_VALUE) }
                assertTrue(store.load(Long.MAX_VALUE).isEmpty())
                var checks = 0
                assertThrows(java.util.concurrent.CancellationException::class.java) {
                    store.mergeCsvChecks(rows, DEFAULT_PROJECT_ID) {
                        if (++checks == 2) throw java.util.concurrent.CancellationException()
                    }
                }
                assertTrue(store.load().isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migratesOlderChecksAndKeepsProjectQueriesSeparate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "checks-v2-test-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, 0, null).use { db ->
                db.execSQL(
                    "CREATE TABLE checks (id INTEGER PRIMARY KEY, survey INTEGER NOT NULL, result TEXT NOT NULL, at_ms INTEGER NOT NULL, lat REAL, lon REAL, accuracy REAL, rssi_dbm INTEGER, long_range INTEGER NOT NULL DEFAULT 0)",
                )
                db.execSQL("INSERT INTO checks (id, survey, result, at_ms, rssi_dbm, long_range) VALUES (7, 100, 'WEAK', 123, -105, 1)")
                db.version = 2
            }
            CheckStore(context, name).use { store ->
                assertEquals(listOf(SurveyProject(DEFAULT_PROJECT_ID, null)), store.projects())
                val site = store.createProject("  North ridge ")
                assertEquals("North ridge", site.name)
                val legacy = store.load().single()
                assertEquals(context.getString(R.string.rssi_value, -105), legacy.signalLabel(context))
                val saved = store.save(Check(0, 100, Result.GOOD, 456, GpsFix(0.001, 0.002, 9f, 0), longRange = true, rawRssi = 172), site.id)
                assertEquals(context.getString(R.string.raw_rssi_value, 172), saved.signalLabel(context))
                assertEquals(listOf(7L), store.history(null, 10).map(Check::id))
                assertEquals(listOf(saved), store.history(null, 10, site.id))
                assertEquals(listOf(saved), store.latestPins(10, site.id))
                assertEquals(emptyList<Check>(), store.latestPins(10))
                assertEquals(1, store.unpinnedCount())
                assertEquals(0, store.unpinnedCount(site.id))
                assertEquals(1, store.surveyCount(100, site.id))
                assertEquals(listOf(saved), store.load(site.id))
                val csv = StringBuilder().also { store.writeCsv(it, site.id) }.toString()
                assertTrue("GOOD" in csv)
                assertTrue("long,,172" in csv)
                assertFalse("WEAK" in csv)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun pointsPickedOnTheMapKeepTheirSourceAndHaveNoAccuracy() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "checks-map-point-test-${UUID.randomUUID()}.db"
        try {
            CheckStore(context, name).use { store ->
                val picked = store.save(Check(0, 1, Result.WEAK, 100, mapPoint(32.1, 34.7)))
                val gps = store.save(Check(0, 1, Result.GOOD, 200, GpsFix(32.2, 34.8, 6f, 0)))
                assertEquals(listOf(gps, picked), store.latestPins(10))
                val csv = StringBuilder().also(store::writeCsv).toString()
                assertTrue("WEAK,32.1,34.7,,map_point" in csv)
                assertTrue("GOOD,32.2,34.8,6.0,fixed" in csv)
                val other = store.createProject("Other")
                assertFalse(store.deleteCheck(picked, other.id))
                assertFalse(store.deleteCheck(picked.copy(checkedAtMs = 101), DEFAULT_PROJECT_ID))
                assertTrue(store.deleteCheck(picked, DEFAULT_PROJECT_ID))
                assertFalse(store.deleteCheck(picked, DEFAULT_PROJECT_ID))
                assertEquals(listOf(gps), store.latestPins(10))
                assertEquals(listOf(gps), store.history(null, 10))
                assertEquals(1, store.surveyCount(1))
                assertFalse("WEAK" in StringBuilder().also(store::writeCsv).toString())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun pagesRemainStableAcrossInsertsAndExportsIncludeOlderRows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "checks-test-${UUID.randomUUID()}.db"
        try {
            CheckStore(context, name).use { store ->
                val fix = GpsFix(32.1, 34.7, 8f, 0)
                val original = Check(0, 10, Result.GOOD, 100, fix, -105, true)
                val oldest = store.save(original)
                val unpinned = store.save(original.copy(fix = null))
                val newest = store.save(original.copy(surveyId = 20))
                val firstPage = store.history(null, 2)

                val inserted = store.save(original.copy(surveyId = 20, result = Result.WEAK))
                assertEquals(original.copy(id = oldest.id), oldest)
                assertEquals(listOf(newest, unpinned), firstPage)
                assertEquals(listOf(oldest), store.history(firstPage.last().id, 2))
                assertEquals(listOf(inserted, newest), store.latestPins(2))
                assertEquals(1, store.unpinnedCount())
                assertEquals(2, store.surveyCount(20))

                val csv = StringBuilder().also(store::writeCsv).lines()
                assertEquals(listOf("10", "10", "20", "20"), csv.drop(1).filter(String::isNotEmpty).map { it.substringBefore(',') })
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
