package com.carenest.carenest_watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * ForegroundService ngắn hạn chạy nền khi màn hình tắt:
 *  - Đo nhịp tim/SpO2 theo lịch cấu hình (AlarmManager)
 *  - Phân tầng Đỏ / Vàng / Xanh tại thiết bị, hẹn đo lại mức Vàng hoặc gửi ngay mức Đỏ
 *  - Đồng bộ hàng đợi SQLite (sos_outbox ưu tiên trước, sau đó vital_outbox theo lô)
 */
class WatchMeasureService : Service() {
    companion object {
        private const val TAG = "WatchMeasureService"
        private const val CHANNEL_ID = "carenest_watch_health_monitor"
        private const val NOTIF_ID = 4101
        private const val PREFS_NAME = "carenest_watch_session"
    }

    private lateinit var sensorCore: WatchVitalMeasurementCore
    private lateinit var localDb: WatchLocalDatabase
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        sensorCore = WatchVitalMeasurementCore(this)
        localDb = WatchLocalDatabase(this)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: WatchMeasureScheduler.ACTION_SCHEDULED_MEASURE
        val notif = buildNotification("Đang kiểm tra chỉ số sức khỏe...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        acquireWakeLock()

        when (action) {
            WatchMeasureScheduler.ACTION_FLUSH_OUTBOX -> {
                Thread {
                    try {
                        flushAllOutboxes()
                    } finally {
                        finishWork(startId)
                    }
                }.start()
            }
            WatchMeasureScheduler.ACTION_RECHECK_YELLOW -> {
                runMeasurementCycle(isYellowRecheck = true, isRedContrast = false, startId = startId)
            }
            WatchMeasureScheduler.ACTION_CONTRAST_RED -> {
                runMeasurementCycle(isYellowRecheck = false, isRedContrast = true, startId = startId)
            }
            else -> {
                WatchMeasureScheduler.scheduleNextRoutineMeasurement(this)
                runMeasurementCycle(isYellowRecheck = false, isRedContrast = false, startId = startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun runMeasurementCycle(isYellowRecheck: Boolean, isRedContrast: Boolean, startId: Int) {
        sensorCore.startMeasurement(15_000L) { payload ->
            Thread {
                try {
                    val hr = (payload["heartRate"] as? Number)?.toInt()
                    val spo2 = (payload["spo2"] as? Number)?.toInt() ?: 97
                    val battery = (payload["batteryPercent"] as? Number)?.toInt() ?: 100
                    if (hr != null && hr > 0) {
                        handleMeasuredSample(hr, spo2, battery, isYellowRecheck, isRedContrast)
                    }
                    flushAllOutboxes()
                } catch (ex: Exception) {
                    Log.w(TAG, "Background measurement error: ${ex.message}")
                } finally {
                    finishWork(startId)
                }
            }.start()
        }
    }

    private fun handleMeasuredSample(
        hr: Int,
        spo2: Int,
        battery: Int,
        isYellowRecheck: Boolean,
        isRedContrast: Boolean,
    ) {
        val watchId = WatchMeasureScheduler.loadSmartwatchId(this) ?: return
        val cfgRaw = WatchMeasureScheduler.loadMonitoringConfigJson(this)
        val cfg = if (cfgRaw != null) JSONObject(cfgRaw) else JSONObject()
        val tier = classifyTier(cfg, hr, spo2)
        val nowIso = isoNowLocal()
        val sampleId = UUID.randomUUID().toString()

        if (isRedContrast) {
            localDb.enqueueVital(sampleId, watchId, hr, spo2, battery, nowIso, tier, true)
            return
        }

        if (isYellowRecheck) {
            if (tier == "GREEN") {
                // Hết bất thường -> lưu log thường vào lô
                localDb.enqueueVital(sampleId, watchId, hr, spo2, battery, nowIso, "GREEN", true)
            } else {
                // Vẫn Vàng hoặc lên Đỏ -> ghi và đẩy ngay để Backend đếm liên tiếp
                localDb.enqueueVital(sampleId, watchId, hr, spo2, battery, nowIso, tier, true)
            }
            return
        }

        when (tier) {
            "RED" -> {
                localDb.enqueueVital(sampleId, watchId, hr, spo2, battery, nowIso, "RED", false)
                WatchMeasureScheduler.scheduleRedContrastMeasure(this, 6)
            }
            "YELLOW" -> {
                val delaySec = cfg.optInt("recheckDelaySec", 20).coerceIn(5, 120)
                localDb.enqueueVital(sampleId, watchId, hr, spo2, battery, nowIso, "GREEN", false)
                WatchMeasureScheduler.scheduleYellowRecheck(this, delaySec)
            }
            else -> {
                localDb.enqueueVital(sampleId, watchId, hr, spo2, battery, nowIso, "GREEN", false)
            }
        }
    }

    private fun classifyTier(cfg: JSONObject, hr: Int, spo2: Int): String {
        val crit = cfg.optJSONObject("criticalRange")
        val critMinHr = crit?.optInt("minHr", 45) ?: 45
        val critMaxHr = crit?.optInt("maxHr", 130) ?: 130
        val critMinSpo2 = crit?.optInt("minSpo2", 90) ?: 90
        if (hr < critMinHr || hr > critMaxHr || spo2 <= critMinSpo2) {
            return "RED"
        }
        val warn = cfg.optJSONObject("warningRange")
        val warnMinHr = if (warn != null && !warn.isNull("minHr")) warn.optInt("minHr") else null
        val warnMaxHr = warn?.optInt("maxHr", 100) ?: 100
        val warnMinSpo2 = warn?.optInt("minSpo2", 91) ?: 91
        if ((warnMinHr != null && hr < warnMinHr) || hr > warnMaxHr || spo2 <= warnMinSpo2 + 2) {
            return "YELLOW"
        }
        return "GREEN"
    }

    private fun flushAllOutboxes() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val baseUrl = (prefs.getString("serverUrl", "") ?: "").ifBlank { "http://10.0.2.2:8080/api/v1" }
        val token = prefs.getString("token", "") ?: ""
        if (token.isBlank()) return

        // 1. Ưu tiên SOS outbox trước
        val pendingSos = localDb.listPendingSos(20)
        for (sos in pendingSos) {
            val body = JSONObject().apply {
                put("elderId", sos.elderId)
                put("triggerSource", sos.triggerSource)
                put("isSimulated", false)
                put("watchVoiceAsked", false)
                put("elderRespondedOnWatch", false)
                put("description", sos.description)
                put("clientEventId", sos.clientEventId)
                put("triggeredAt", sos.triggeredAt)
            }
            val code = postJson("$baseUrl/emergency-alerts/sos", token, body.toString())
            if (code in 200..299) {
                localDb.markSosSynced(sos.clientEventId)
            } else {
                localDb.incrementSosRetry(sos.clientEventId)
                WatchMeasureScheduler.scheduleOutboxFlush(this, 30)
                return
            }
        }

        // 2. Chỉ gửi vital_outbox khi có mẫu RED/YELLOW hoặc đã gom đủ >= 5 mẫu GREEN hoặc theo lịch
        val pendingVitals = localDb.listPendingVitals(100)
        if (pendingVitals.isEmpty()) return

        val hasUrgent = pendingVitals.any { it.severity == "RED" || (it.severity == "YELLOW" && it.isRecheck) }
        if (!hasUrgent && pendingVitals.size < 3) {
            return
        }

        val watchId = pendingVitals.first().smartwatchId
        val samplesArr = JSONArray()
        for (row in pendingVitals) {
            samplesArr.put(
                JSONObject().apply {
                    put("clientSampleId", row.clientSampleId)
                    put("heartRate", row.heartRate)
                    put("spo2", row.spo2)
                    put("batteryPercent", row.batteryPercent)
                    put("measuredAt", row.measuredAt)
                    put("isRecheck", row.isRecheck)
                }
            )
        }
        val batchBody = JSONObject().apply {
            put("smartwatchId", watchId)
            put("batteryPercent", pendingVitals.last().batteryPercent)
            put("samples", samplesArr)
        }
        val code = postJson("$baseUrl/vital-records/batch", token, batchBody.toString())
        if (code in 200..299) {
            localDb.markVitalsSynced(pendingVitals.map { it.clientSampleId })
        } else {
            WatchMeasureScheduler.scheduleOutboxFlush(this, 45)
        }
    }

    private fun postJson(urlStr: String, token: String, jsonBody: String): Int {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            stream?.let { BufferedReader(InputStreamReader(it)).readText() }
            code
        } catch (_: Exception) {
            -1
        } finally {
            conn?.disconnect()
        }
    }

    private fun isoNowLocal(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CareNest:WatchMeasure")?.apply {
                acquire(25_000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun finishWork(startId: Int) {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf(startId)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "CareNest Health Monitoring",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("CareNest")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
