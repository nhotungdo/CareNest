package com.carenest.carenest_watch

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class PendingVitalRow(
    val id: Long,
    val clientSampleId: String,
    val smartwatchId: String,
    val heartRate: Int,
    val spo2: Int,
    val batteryPercent: Int,
    val measuredAt: String,
    val severity: String,
    val isRecheck: Boolean,
)

data class PendingSosRow(
    val id: Long,
    val clientEventId: String,
    val elderId: String,
    val triggerSource: String,
    val description: String,
    val triggeredAt: String,
    val retryCount: Int,
)

/**
 * Hàng đợi SQLite bền vững trên đồng hồ Wear OS để lưu sinh tồn theo lô & SOS khi mất mạng.
 * Tồn tại qua tắt máy / khởi động lại cho tới khi đồng bộ thành công lên Backend.
 */
class WatchLocalDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "carenest_watch_outbox.db"
        private const val DB_VERSION = 1

        private const val TABLE_VITALS = "vital_outbox"
        private const val TABLE_SOS = "sos_outbox"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_VITALS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                client_sample_id TEXT NOT NULL UNIQUE,
                smartwatch_id TEXT NOT NULL,
                heart_rate INTEGER NOT NULL,
                spo2 INTEGER NOT NULL,
                battery_percent INTEGER NOT NULL,
                measured_at TEXT NOT NULL,
                severity TEXT NOT NULL,
                is_recheck INTEGER NOT NULL DEFAULT 0,
                synced INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_vital_outbox_synced ON $TABLE_VITALS(synced, id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SOS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                client_event_id TEXT NOT NULL UNIQUE,
                elder_id TEXT NOT NULL,
                trigger_source TEXT NOT NULL,
                description TEXT NOT NULL,
                triggered_at TEXT NOT NULL,
                retry_count INTEGER NOT NULL DEFAULT 0,
                synced INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sos_outbox_synced ON $TABLE_SOS(synced, id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Giữ nguyên dữ liệu outbox khi nâng cấp schema nhỏ
    }

    fun enqueueVital(
        clientSampleId: String,
        smartwatchId: String,
        heartRate: Int,
        spo2: Int,
        batteryPercent: Int,
        measuredAt: String,
        severity: String,
        isRecheck: Boolean,
    ) {
        val values = ContentValues().apply {
            put("client_sample_id", clientSampleId)
            put("smartwatch_id", smartwatchId)
            put("heart_rate", heartRate)
            put("spo2", spo2)
            put("battery_percent", batteryPercent)
            put("measured_at", measuredAt)
            put("severity", severity)
            put("is_recheck", if (isRecheck) 1 else 0)
            put("synced", 0)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_VITALS, null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun listPendingVitals(limit: Int = 100): List<PendingVitalRow> {
        val out = mutableListOf<PendingVitalRow>()
        val cursor = readableDatabase.rawQuery(
            "SELECT id, client_sample_id, smartwatch_id, heart_rate, spo2, battery_percent, measured_at, severity, is_recheck " +
                "FROM $TABLE_VITALS WHERE synced = 0 ORDER BY id ASC LIMIT ?",
            arrayOf(limit.toString()),
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                out.add(
                    PendingVitalRow(
                        id = c.getLong(0),
                        clientSampleId = c.getString(1),
                        smartwatchId = c.getString(2),
                        heartRate = c.getInt(3),
                        spo2 = c.getInt(4),
                        batteryPercent = c.getInt(5),
                        measuredAt = c.getString(6),
                        severity = c.getString(7),
                        isRecheck = c.getInt(8) == 1,
                    )
                )
            }
        }
        return out
    }

    fun markVitalsSynced(clientSampleIds: List<String>) {
        if (clientSampleIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("synced", 1) }
            for (cid in clientSampleIds) {
                db.update(TABLE_VITALS, cv, "client_sample_id = ?", arrayOf(cid))
            }
            val cutoff = System.currentTimeMillis() - 7L * 24L * 3600L * 1000L
            db.delete(TABLE_VITALS, "synced = 1 AND created_at < ?", arrayOf(cutoff.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun enqueueSos(
        clientEventId: String,
        elderId: String,
        triggerSource: String,
        description: String,
        triggeredAt: String,
    ) {
        val values = ContentValues().apply {
            put("client_event_id", clientEventId)
            put("elder_id", elderId)
            put("trigger_source", triggerSource)
            put("description", description)
            put("triggered_at", triggeredAt)
            put("retry_count", 0)
            put("synced", 0)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_SOS, null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun listPendingSos(limit: Int = 50): List<PendingSosRow> {
        val out = mutableListOf<PendingSosRow>()
        val cursor = readableDatabase.rawQuery(
            "SELECT id, client_event_id, elder_id, trigger_source, description, triggered_at, retry_count " +
                "FROM $TABLE_SOS WHERE synced = 0 ORDER BY id ASC LIMIT ?",
            arrayOf(limit.toString()),
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                out.add(
                    PendingSosRow(
                        id = c.getLong(0),
                        clientEventId = c.getString(1),
                        elderId = c.getString(2),
                        triggerSource = c.getString(3),
                        description = c.getString(4),
                        triggeredAt = c.getString(5),
                        retryCount = c.getInt(6),
                    )
                )
            }
        }
        return out
    }

    fun markSosSynced(clientEventId: String) {
        val cv = ContentValues().apply { put("synced", 1) }
        writableDatabase.update(TABLE_SOS, cv, "client_event_id = ?", arrayOf(clientEventId))
    }

    fun incrementSosRetry(clientEventId: String) {
        writableDatabase.execSQL(
            "UPDATE $TABLE_SOS SET retry_count = retry_count + 1 WHERE client_event_id = ?",
            arrayOf(clientEventId),
        )
    }

    fun countPendingVitals(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_VITALS WHERE synced = 0", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun countPendingSos(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_SOS WHERE synced = 0", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }
}
