package dev.sudopy.signalmap

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal class CheckStore(context: Context) : SQLiteOpenHelper(context, "checks.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE checks (id INTEGER PRIMARY KEY, survey INTEGER NOT NULL, result TEXT NOT NULL, at_ms INTEGER NOT NULL, lat REAL, lon REAL, accuracy REAL, rssi_dbm INTEGER, long_range INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE checks ADD COLUMN rssi_dbm INTEGER")
            db.execSQL("ALTER TABLE checks ADD COLUMN long_range INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun save(check: Check) {
        val values = ContentValues().apply {
            put("survey", check.surveyId)
            put("result", check.result.name)
            put("at_ms", check.checkedAtMs)
            put("rssi_dbm", check.rssiDbm)
            put("long_range", if (check.longRange) 1 else 0)
            check.fix?.let { put("lat", it.latitude); put("lon", it.longitude); put("accuracy", it.accuracyM) }
        }
        writableDatabase.insertOrThrow("checks", null, values)
    }

    fun load(): List<Check> = readableDatabase.rawQuery(
        "SELECT id, survey, result, at_ms, lat, lon, accuracy, rssi_dbm, long_range FROM checks ORDER BY id", null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(Check(cursor.getLong(0), cursor.getLong(1),
                Result.valueOf(cursor.getString(2)), cursor.getLong(3),
                if (cursor.isNull(4)) null else GpsFix(cursor.getDouble(4), cursor.getDouble(5), cursor.getFloat(6), 0),
                if (cursor.isNull(7)) null else cursor.getInt(7), cursor.getInt(8) != 0))
        }
    }
}
