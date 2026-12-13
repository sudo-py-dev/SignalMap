package dev.sudopy.signalmap

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal class CheckStore(context: Context, name: String = "checks.db") : SQLiteOpenHelper(context, name, null, 2) {
    companion object {
        private var instance: CheckStore? = null

        @Synchronized
        fun shared(context: Context): CheckStore = instance ?: CheckStore(context.applicationContext).also { instance = it }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE checks (id INTEGER PRIMARY KEY, survey INTEGER NOT NULL, result TEXT NOT NULL, at_ms INTEGER NOT NULL, lat REAL, lon REAL, accuracy REAL, rssi_dbm INTEGER, long_range INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE checks ADD COLUMN rssi_dbm INTEGER")
            db.execSQL("ALTER TABLE checks ADD COLUMN long_range INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun save(check: Check): Check {
        val values = ContentValues().apply {
            put("survey", check.surveyId)
            put("result", check.result.name)
            put("at_ms", check.checkedAtMs)
            put("rssi_dbm", check.rssiDbm)
            put("long_range", if (check.longRange) 1 else 0)
            check.fix?.let {
                put("lat", it.latitude)
                put("lon", it.longitude)
                put("accuracy", it.accuracyM)
            }
        }
        val id = writableDatabase.insertOrThrow("checks", null, values)
        return check.copy(id = id)
    }

    fun load(): List<Check> = query("ORDER BY id")

    fun writeCsv(out: Appendable) {
        select("ORDER BY id").use { cursor ->
            writeCsvRows(generateSequence { if (cursor.moveToNext()) cursor.readCheck() else null }, out)
        }
    }

    fun history(beforeId: Long?, limit: Int): List<Check> = if (beforeId == null) {
        query("ORDER BY id DESC LIMIT ?", arrayOf(limit.toString()))
    } else {
        query("WHERE id < ? ORDER BY id DESC LIMIT ?", arrayOf(beforeId.toString(), limit.toString()))
    }

    fun latestPins(limit: Int): List<Check> = query("WHERE lat IS NOT NULL ORDER BY id DESC LIMIT ?", arrayOf(limit.toString()))

    fun unpinnedCount(): Int = count("WHERE lat IS NULL")

    fun surveyCount(surveyId: Long): Int = count("WHERE survey = ?", arrayOf(surveyId.toString()))

    private fun count(clause: String, args: Array<String>? = null): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM checks $clause", args).use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun select(clause: String, args: Array<String>? = null): Cursor = readableDatabase.rawQuery(
        "SELECT id, survey, result, at_ms, lat, lon, accuracy, rssi_dbm, long_range FROM checks $clause",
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
        if (isNull(4)) null else GpsFix(getDouble(4), getDouble(5), getFloat(6), 0),
        if (isNull(7)) null else getInt(7),
        getInt(8) != 0,
    )
}
