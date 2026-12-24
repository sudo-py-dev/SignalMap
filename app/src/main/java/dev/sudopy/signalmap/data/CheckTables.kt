package dev.sudopy.signalmap.data

import android.database.sqlite.SQLiteDatabase

internal const val CHECK_TABLES_VERSION = 7

internal fun createCheckTables(db: SQLiteDatabase) {
    db.execSQL("CREATE TABLE checks (id INTEGER PRIMARY KEY, survey INTEGER NOT NULL, result TEXT NOT NULL, at_ms INTEGER NOT NULL, lat REAL, lon REAL, accuracy REAL, rssi_dbm INTEGER, long_range INTEGER NOT NULL DEFAULT 0, project_id INTEGER NOT NULL DEFAULT $DEFAULT_PROJECT_ID, map_point INTEGER NOT NULL DEFAULT 0)")
    createProjects(db)
    addRawRssi(db)
    addRadioMeasurements(db)
    addStation(db)
}

/** Every version people installed can still be opened. Add a step here, and never change an old one. */
internal fun upgradeCheckTables(db: SQLiteDatabase, oldVersion: Int) {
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
