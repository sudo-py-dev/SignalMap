package dev.sudopy.signalmap.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal class CheckStore(context: Context, name: String = "checks.db") : SQLiteOpenHelper(context, name, null, 7) {
    companion object {
        private var instance: CheckStore? = null

        @Synchronized
        fun shared(context: Context): CheckStore = instance ?: CheckStore(context.applicationContext).also { instance = it }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE checks (id INTEGER PRIMARY KEY, survey INTEGER NOT NULL, result TEXT NOT NULL, at_ms INTEGER NOT NULL, lat REAL, lon REAL, accuracy REAL, rssi_dbm INTEGER, long_range INTEGER NOT NULL DEFAULT 0, project_id INTEGER NOT NULL DEFAULT $DEFAULT_PROJECT_ID, map_point INTEGER NOT NULL DEFAULT 0)")
        createProjects(db)
        addRawRssi(db)
        addRadioMeasurements(db)
        addStation(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE checks ADD COLUMN rssi_dbm INTEGER")
            db.execSQL("ALTER TABLE checks ADD COLUMN long_range INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE checks ADD COLUMN project_id INTEGER NOT NULL DEFAULT $DEFAULT_PROJECT_ID")
            createProjects(db)
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE checks ADD COLUMN map_point INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 5) addRawRssi(db)
        if (oldVersion < 6) addRadioMeasurements(db)
        if (oldVersion < 7) addStation(db)
    }

    private fun addRawRssi(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE checks ADD COLUMN rssi_raw INTEGER")
    }

    private fun addRadioMeasurements(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE checks ADD COLUMN snr_db REAL")
        db.execSQL("ALTER TABLE checks ADD COLUMN frequency_mhz REAL")
    }

    private fun addStation(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE checks ADD COLUMN station_name TEXT")
    }

    private fun createProjects(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE projects (id INTEGER PRIMARY KEY, name TEXT COLLATE NOCASE UNIQUE)")
        db.execSQL("INSERT INTO projects (id) VALUES (?)", arrayOf(DEFAULT_PROJECT_ID))
        db.execSQL("CREATE INDEX checks_project_history ON checks (project_id, id)")
    }

    fun projects(): List<SurveyProject> = readableDatabase.rawQuery("SELECT id, name FROM projects ORDER BY id", null).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(SurveyProject(cursor.getLong(0), cursor.getString(1)))
        }
    }

    fun createProject(rawName: String): SurveyProject {
        val name = requireNotNull(projectName(rawName))
        val id = writableDatabase.insertOrThrow("projects", null, ContentValues().apply { put("name", name) })
        return SurveyProject(id, name)
    }

    fun save(check: Check, projectId: Long = DEFAULT_PROJECT_ID): Check {
        val values = ContentValues().apply {
            put("project_id", projectId)
            put("survey", check.surveyId)
            put("result", check.result.name)
            put("at_ms", check.checkedAtMs)
            put("rssi_dbm", check.rssiDbm)
            put("rssi_raw", check.rawRssi)
            put("snr_db", check.snrDb)
            put("frequency_mhz", check.frequencyMhz)
            put("station_name", check.station)
            // The legacy column is NOT NULL, so use -1 for checks without a range choice.
            put(
                "long_range",
                when (check.longRange) {
                    true -> 1
                    false -> 0
                    null -> -1
                },
            )
            check.fix?.let {
                put("lat", it.latitude)
                put("lon", it.longitude)
                if (!it.pickedOnMap) put("accuracy", it.accuracyM)
                put("map_point", if (it.pickedOnMap) 1 else 0)
            }
        }
        val id = writableDatabase.insertOrThrow("checks", null, values)
        return check.copy(id = id)
    }

    fun load(projectId: Long = DEFAULT_PROJECT_ID): List<Check> = query("WHERE project_id = ? ORDER BY id", arrayOf(projectId.toString()))

    fun deleteCheck(check: Check, projectId: Long): Boolean = writableDatabase.delete(
        "checks",
        "project_id = ? AND id = ? AND at_ms = ?",
        arrayOf(projectId.toString(), check.id.toString(), check.checkedAtMs.toString()),
    ) == 1

    fun writeCsv(out: Appendable, projectId: Long = DEFAULT_PROJECT_ID) {
        val args = arrayOf(projectId.toString())
        // Use one cursor snapshot so inspecting the rows and writing them agree.
        select("WHERE project_id = ? ORDER BY id", args).use { cursor ->
            var extended = false
            while (cursor.moveToNext()) {
                if (cursor.getInt(8) == -1 || !cursor.isNull(11) || !cursor.isNull(12) || !cursor.isNull(13)) {
                    extended = true
                    break
                }
            }
            cursor.moveToPosition(-1)
            writeCsvRows(generateSequence { if (cursor.moveToNext()) cursor.readCheck() else null }, out, extended = extended)
        }
    }

    fun mergeCsvChecks(checks: List<Check>, projectId: Long, checkActive: () -> Unit = {}): Int {
        if (checks.isEmpty()) return 0
        val missing = checks.groupingBy { it }.eachCount().toMutableMap()
        val alreadyPresent = mutableMapOf<Check, Int>()
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.rawQuery("SELECT 1 FROM projects WHERE id = ?", arrayOf(projectId.toString())).use { cursor ->
                require(cursor.moveToFirst()) { "CSV destination project no longer exists" }
            }
            select("WHERE project_id = ?", arrayOf(projectId.toString())).use { cursor ->
                while (missing.isNotEmpty() && cursor.moveToNext()) {
                    checkActive()
                    val existing = cursor.readCheck().copy(id = 0)
                    missing.computeIfPresent(existing) { _, count ->
                        alreadyPresent[existing] = alreadyPresent.getOrDefault(existing, 0) + 1
                        (count - 1).takeIf { it > 0 }
                    }
                }
            }
            var imported = 0
            // Walk the original order so the history matches the source export.
            checks.forEach { check ->
                checkActive()
                val matched = alreadyPresent.getOrDefault(check, 0)
                if (matched > 0) {
                    alreadyPresent[check] = matched - 1
                } else {
                    save(check, projectId)
                    imported++
                }
            }
            checkActive()
            db.setTransactionSuccessful()
            return imported
        } finally {
            db.endTransaction()
        }
    }

    fun history(beforeId: Long?, limit: Int, projectId: Long = DEFAULT_PROJECT_ID): List<Check> = if (beforeId == null) {
        query("WHERE project_id = ? ORDER BY id DESC LIMIT ?", arrayOf(projectId.toString(), limit.toString()))
    } else {
        query("WHERE project_id = ? AND id < ? ORDER BY id DESC LIMIT ?", arrayOf(projectId.toString(), beforeId.toString(), limit.toString()))
    }

    fun latestPins(limit: Int, projectId: Long = DEFAULT_PROJECT_ID): List<Check> = query("WHERE project_id = ? AND lat IS NOT NULL ORDER BY id DESC LIMIT ?", arrayOf(projectId.toString(), limit.toString()))

    fun unpinnedCount(projectId: Long = DEFAULT_PROJECT_ID): Int = count("WHERE project_id = ? AND lat IS NULL", arrayOf(projectId.toString()))

    fun surveyCount(surveyId: Long, projectId: Long = DEFAULT_PROJECT_ID): Int = count("WHERE project_id = ? AND survey = ?", arrayOf(projectId.toString(), surveyId.toString()))

    private fun count(clause: String, args: Array<String>? = null): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM checks $clause", args).use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun select(clause: String, args: Array<String>? = null): Cursor = readableDatabase.rawQuery(
        "SELECT id, survey, result, at_ms, lat, lon, accuracy, rssi_dbm, long_range, map_point, rssi_raw, snr_db, frequency_mhz, station_name FROM checks $clause",
        args,
    )

    private fun query(clause: String, args: Array<String>? = null): List<Check> = select(clause, args).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.readCheck())
        }
    }

    private fun Cursor.readCheck() = Check(
        getLong(0),
        getLong(1),
        Result.valueOf(getString(2)),
        getLong(3),
        if (isNull(4)) null else GpsFix(getDouble(4), getDouble(5), getFloat(6), 0, pickedOnMap = getInt(9) != 0),
        if (isNull(7)) null else getInt(7),
        when (getInt(8)) {
            1 -> true
            0 -> false
            else -> null
        },
        if (isNull(10)) null else getInt(10),
        if (isNull(11)) null else getDouble(11),
        if (isNull(12)) null else getDouble(12),
        getString(13),
    )
}
