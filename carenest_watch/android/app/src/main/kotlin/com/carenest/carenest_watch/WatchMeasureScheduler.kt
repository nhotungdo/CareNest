package com.carenest.carenest_watch

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import org.json.JSONObject
import java.util.Calendar

/**
 * Lập lịch đo sinh tồn tự động ở tầng Android Native (AlarmManager) theo cấu hình của Bệnh viện:
 *  - MILESTONES: Đặt báo thức chính xác cho mốc giờ tiếp theo (07:00, 12:00, 18:00, 21:00...).
 *  - INTERVAL: Đặt chu kỳ đo mỗi N phút.
 *  - Hỗ trợ hẹn đo lại mức Vàng sau recheckDelaySec (vd 20s) và đo đối chiếu mức Đỏ (vd 6s).
 */
object WatchMeasureScheduler {
    private const val TAG = "WatchMeasureScheduler"
    private const val PREFS_NAME = "carenest_watch_session"
    private const val KEY_CONFIG_JSON = "monitoringConfigJson"
    private const val KEY_SMARTWATCH_ID = "smartwatchId"

    const val ACTION_SCHEDULED_MEASURE = "com.carenest.carenest_watch.ACTION_SCHEDULED_MEASURE"
    const val ACTION_RECHECK_YELLOW = "com.carenest.carenest_watch.ACTION_RECHECK_YELLOW"
    const val ACTION_CONTRAST_RED = "com.carenest.carenest_watch.ACTION_CONTRAST_RED"
    const val ACTION_FLUSH_OUTBOX = "com.carenest.carenest_watch.ACTION_FLUSH_OUTBOX"

    private const val REQ_PERIODIC = 4101
    private const val REQ_RECHECK = 4102
    private const val REQ_CONTRAST = 4103
    private const val REQ_FLUSH = 4104

    fun saveMonitoringConfigJson(context: Context, json: String, smartwatchId: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString(KEY_CONFIG_JSON, json)
            if (!smartwatchId.isNullOrBlank()) {
                putString(KEY_SMARTWATCH_ID, smartwatchId.trim())
            }
            apply()
        }
    }

    fun loadMonitoringConfigJson(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CONFIG_JSON, null)
    }

    fun loadSmartwatchId(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SMARTWATCH_ID, null)?.takeIf { it.isNotBlank() }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun scheduleNextRoutineMeasurement(context: Context) {
        val appCtx = context.applicationContext
        val rawJson = loadMonitoringConfigJson(appCtx) ?: return
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val token = prefs.getString("token", "") ?: ""
        if (token.isBlank()) return

        val triggerAtMs = try {
            computeNextTriggerTimeMs(JSONObject(rawJson), System.currentTimeMillis())
        } catch (ex: Exception) {
            Log.w(TAG, "Invalid monitoringConfigJson: ${ex.message}")
            null
        } ?: return

        scheduleExactOrFallback(appCtx, REQ_PERIODIC, ACTION_SCHEDULED_MEASURE, triggerAtMs)
        Log.i(TAG, "Scheduled next routine vital measurement in ${(triggerAtMs - System.currentTimeMillis()) / 1000}s")
    }

    fun scheduleYellowRecheck(context: Context, delaySeconds: Int) {
        val triggerAtMs = System.currentTimeMillis() + delaySeconds.coerceIn(5, 120) * 1000L
        scheduleExactOrFallback(context.applicationContext, REQ_RECHECK, ACTION_RECHECK_YELLOW, triggerAtMs)
    }

    fun scheduleRedContrastMeasure(context: Context, delaySeconds: Int = 6) {
        val triggerAtMs = System.currentTimeMillis() + delaySeconds.coerceIn(3, 30) * 1000L
        scheduleExactOrFallback(context.applicationContext, REQ_CONTRAST, ACTION_CONTRAST_RED, triggerAtMs)
    }

    fun scheduleOutboxFlush(context: Context, delaySeconds: Int = 10) {
        val triggerAtMs = System.currentTimeMillis() + delaySeconds.coerceIn(2, 300) * 1000L
        scheduleExactOrFallback(context.applicationContext, REQ_FLUSH, ACTION_FLUSH_OUTBOX, triggerAtMs)
    }

    fun cancelAll(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for ((req, action) in listOf(
            REQ_PERIODIC to ACTION_SCHEDULED_MEASURE,
            REQ_RECHECK to ACTION_RECHECK_YELLOW,
            REQ_CONTRAST to ACTION_CONTRAST_RED,
            REQ_FLUSH to ACTION_FLUSH_OUTBOX,
        )) {
            val pi = buildPendingIntent(context.applicationContext, req, action)
            am.cancel(pi)
        }
    }

    private fun scheduleExactOrFallback(
        context: Context,
        requestCode: Int,
        action: String,
        triggerAtMs: Long,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(context, requestCode, action)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } catch (se: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun buildPendingIntent(context: Context, requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, WatchMeasureReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun computeNextTriggerTimeMs(cfg: JSONObject, nowMs: Long): Long? {
        val mode = cfg.optString("measureMode", "MILESTONES").uppercase()
        if (mode == "INTERVAL") {
            val minutes = cfg.optInt("intervalMinutes", 30).coerceIn(1, 1440)
            return nowMs + minutes * 60_000L
        }
        val milestonesArr = cfg.optJSONArray("milestones")
        if (milestonesArr == null || milestonesArr.length() == 0) {
            return nowMs + 30 * 60_000L
        }
        var bestMs: Long? = null
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        for (i in 0 until milestonesArr.length()) {
            val raw = milestonesArr.optString(i, "").trim()
            val parts = raw.split(":")
            if (parts.size != 2) continue
            val h = parts[0].toIntOrNull() ?: continue
            val m = parts[1].toIntOrNull() ?: continue
            if (h !in 0..23 || m !in 0..59) continue

            val candidate = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMs + 5_000L) {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
            }
            val t = candidate.timeInMillis
            if (bestMs == null || t < bestMs) {
                bestMs = t
            }
        }
        return bestMs ?: (nowMs + 30 * 60_000L)
    }
}
