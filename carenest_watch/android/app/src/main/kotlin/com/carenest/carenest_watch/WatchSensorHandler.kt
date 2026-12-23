package com.carenest.carenest_watch

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Lõi đo cảm biến dùng chung cho cả MainActivity và Background ForegroundService.
 * Tối ưu cho cảm biến quang học BioActive trên Samsung Galaxy Watch 4:
 *  - Chờ ổn định mạch tối thiểu 6 giây (bỏ 2 giây đầu hiệu chỉnh LED).
 *  - Đọc song song Accelerometer để phát hiện rung lắc cổ tay (Motion Artifact).
 *  - Loại bỏ ngoại lai và tính Trung vị (Median) thay vì lấy 1 mẫu cuối.
 */
class WatchVitalMeasurementCore(context: Context) {
    companion object {
        private const val TAG = "WatchVitalCore"
        const val PERM_HEALTH_HEART_RATE = "android.permission.health.READ_HEART_RATE"
        const val PERM_HEALTH_SPO2 = "android.permission.health.READ_OXYGEN_SATURATION"
        private const val WARMUP_WINDOW_MS = 2_000L
        private const val SETTLE_WINDOW_MS = 6_000L
        private const val FALLBACK_LOW_ACC_MS = 9_500L
        private const val MOTION_HIGH_THRESHOLD = 1.6f
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sensorManager: SensorManager? =
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private var activeListener: SensorEventListener? = null
    private var timeoutRunnable: Runnable? = null
    private var activeCallback: ((Map<String, Any?>) -> Unit)? = null

    fun isPermissionAvailable(permission: String): Boolean {
        return try {
            appContext.packageManager.getPermissionInfo(permission, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun usesGranularHealthPermissions(): Boolean {
        return Build.VERSION.SDK_INT >= 36 && isPermissionAvailable(PERM_HEALTH_HEART_RATE)
    }

    fun hasBodySensorsPermission(): Boolean {
        if (usesGranularHealthPermissions()) {
            return ContextCompat.checkSelfPermission(
                appContext,
                PERM_HEALTH_HEART_RATE
            ) == PackageManager.PERMISSION_GRANTED
        }
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BODY_SENSORS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildRequiredPermissions(): Array<String> {
        val list = mutableListOf<String>()
        if (usesGranularHealthPermissions()) {
            list.add(PERM_HEALTH_HEART_RATE)
            if (isPermissionAvailable(PERM_HEALTH_SPO2)) {
                list.add(PERM_HEALTH_SPO2)
            }
        } else {
            list.add(Manifest.permission.BODY_SENSORS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            list.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        return list.toTypedArray()
    }

    fun findHeartRateSensor(manager: SensorManager): Sensor? =
        manager.getDefaultSensor(Sensor.TYPE_HEART_RATE)

    fun findVendorSpo2Sensor(manager: SensorManager): Sensor? {
        return manager.getSensorList(Sensor.TYPE_ALL).firstOrNull { sensor ->
            val typeStr = sensor.stringType.orEmpty().lowercase()
            val nameStr = sensor.name.orEmpty().lowercase()
            val matchesKeyword = typeStr.contains("spo2") ||
                typeStr.contains("oxygen") ||
                typeStr.contains("oximeter") ||
                nameStr.contains("spo2") ||
                nameStr.contains("blood oxygen") ||
                nameStr.contains("oxygen")
            matchesKeyword && !nameStr.contains("heart rate")
        }
    }

    fun getBatteryPercent(): Int {
        return try {
            val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (pct in 0..100) pct else 100
        } catch (_: Exception) {
            100
        }
    }

    fun buildCapabilities(): Map<String, Any?> {
        val manager = sensorManager
        val hrSensor = manager?.let { findHeartRateSensor(it) }
        val spo2Sensor = manager?.let { findVendorSpo2Sensor(it) }
        return mapOf(
            "hasHeartRateSensor" to (hrSensor != null),
            "hasSpo2Sensor" to (spo2Sensor != null),
            "heartRateSensorName" to hrSensor?.name,
            "spo2SensorName" to spo2Sensor?.name,
            "bodySensorsGranted" to hasBodySensorsPermission(),
            "batteryPercent" to getBatteryPercent(),
            "deviceModel" to Build.MODEL,
        )
    }

    fun startMeasurement(timeoutMs: Long, onDone: (Map<String, Any?>) -> Unit) {
        cancelMeasurement("REPLACED")
        val manager = sensorManager ?: run {
            onDone(buildPayload(null, null, "SENSOR_MANAGER_UNAVAILABLE", isMoving = false, accuracyLevel = 0))
            return
        }
        if (!hasBodySensorsPermission()) {
            onDone(buildPayload(null, null, "PERMISSION_DENIED", isMoving = false, accuracyLevel = 0))
            return
        }
        val hrSensor = findHeartRateSensor(manager)
        val spo2Sensor = findVendorSpo2Sensor(manager)
        if (hrSensor == null && spo2Sensor == null) {
            onDone(buildPayload(null, null, "NO_HEALTH_SENSOR", isMoving = false, accuracyLevel = 0))
            return
        }
        val accelSensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        activeCallback = onDone
        val startedAtMs = System.currentTimeMillis()
        val stableHrSamples = mutableListOf<Int>()
        val fallbackHrSamples = mutableListOf<Int>()
        val spo2Samples = mutableListOf<Int>()
        var lastAccuracy = SensorManager.SENSOR_STATUS_UNRELIABLE

        var prevAccelMag: Float? = null
        var motionSum = 0f
        var motionCount = 0

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val ev = event ?: return
                val elapsed = System.currentTimeMillis() - startedAtMs

                if (accelSensor != null && ev.sensor.type == Sensor.TYPE_ACCELEROMETER && ev.values.size >= 3) {
                    val x = ev.values[0]
                    val y = ev.values[1]
                    val z = ev.values[2]
                    val mag = sqrt(x * x + y * y + z * z)
                    prevAccelMag?.let { prev ->
                        motionSum += abs(mag - prev)
                        motionCount++
                    }
                    prevAccelMag = mag
                    return
                }

                val raw = ev.values.firstOrNull() ?: return
                val rounded = raw.roundToInt()

                if (ev.sensor.type == Sensor.TYPE_HEART_RATE) {
                    lastAccuracy = ev.accuracy
                    if (ev.accuracy == SensorManager.SENSOR_STATUS_NO_CONTACT) {
                        Log.d(TAG, "Watch off-body (NO_CONTACT)")
                        return
                    }
                    if (rounded in 30..220 && elapsed >= WARMUP_WINDOW_MS) {
                        fallbackHrSamples.add(rounded)
                        if (ev.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) {
                            stableHrSamples.add(rounded)
                        }
                        Log.d(TAG, "Watch4 HR sample=$rounded acc=${ev.accuracy} elapsed=${elapsed}ms")
                    }
                } else if (spo2Sensor != null && ev.sensor.type == spo2Sensor.type) {
                    if (rounded in 70..100 && elapsed >= WARMUP_WINDOW_MS) {
                        spo2Samples.add(rounded)
                    }
                }

                val avgMotion = if (motionCount > 0) motionSum / motionCount else 0f
                val isMoving = avgMotion > MOTION_HIGH_THRESHOLD

                val enoughStable = stableHrSamples.size >= 5 ||
                    (stableHrSamples.size >= 3 && elapsed >= SETTLE_WINDOW_MS && !isMoving)
                val fallbackReady = stableHrSamples.isEmpty() &&
                    fallbackHrSamples.size >= 4 &&
                    elapsed >= FALLBACK_LOW_ACC_MS &&
                    lastAccuracy >= SensorManager.SENSOR_STATUS_ACCURACY_LOW
                val spo2Ready = spo2Sensor == null || spo2Samples.isNotEmpty() || elapsed >= SETTLE_WINDOW_MS

                if ((enoughStable || fallbackReady) && spo2Ready && elapsed >= SETTLE_WINDOW_MS) {
                    val chosenHr = computeFilteredMedian(
                        if (stableHrSamples.isNotEmpty()) stableHrSamples else fallbackHrSamples
                    )
                    val chosenSpo2 = computeFilteredMedian(spo2Samples)
                    finishMeasurement(
                        heartRate = chosenHr,
                        spo2 = chosenSpo2,
                        error = null,
                        isMoving = isMoving,
                        accuracyLevel = lastAccuracy,
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (sensor?.type == Sensor.TYPE_HEART_RATE) {
                    lastAccuracy = accuracy
                }
            }
        }

        activeListener = listener
        val hrReg = hrSensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) } ?: false
        val spo2Reg = spo2Sensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) } ?: false
        accelSensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) }

        if (!hrReg && !spo2Reg) {
            finishMeasurement(null, null, "PERMISSION_DENIED", isMoving = false, accuracyLevel = 0)
            return
        }

        val task = Runnable {
            val avgMotion = if (motionCount > 0) motionSum / motionCount else 0f
            val isMoving = avgMotion > MOTION_HIGH_THRESHOLD
            val hrSource = if (stableHrSamples.isNotEmpty()) stableHrSamples else fallbackHrSamples
            val measuredHr = computeFilteredMedian(hrSource)
            val measuredSpo2 = computeFilteredMedian(spo2Samples)
            val err = if (measuredHr == null && measuredSpo2 == null) {
                if (lastAccuracy == SensorManager.SENSOR_STATUS_NO_CONTACT) "NO_CONTACT" else "SENSOR_TIMEOUT"
            } else {
                null
            }
            finishMeasurement(measuredHr, measuredSpo2, err, isMoving, lastAccuracy)
        }
        timeoutRunnable = task
        mainHandler.postDelayed(task, timeoutMs)
    }

    fun cancelMeasurement(errorCode: String?) {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        activeListener?.let { listener ->
            try {
                sensorManager?.unregisterListener(listener)
            } catch (_: Exception) {
            }
        }
        activeListener = null
        val cb = activeCallback ?: return
        activeCallback = null
        if (errorCode != null) {
            cb(buildPayload(null, null, errorCode, isMoving = false, accuracyLevel = 0))
        }
    }

    private fun finishMeasurement(
        heartRate: Int?,
        spo2: Int?,
        error: String?,
        isMoving: Boolean,
        accuracyLevel: Int,
    ) {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        activeListener?.let { listener ->
            try {
                sensorManager?.unregisterListener(listener)
            } catch (_: Exception) {
            }
        }
        activeListener = null
        val cb = activeCallback ?: return
        activeCallback = null
        cb(buildPayload(heartRate, spo2, error, isMoving, accuracyLevel))
    }

    private fun computeFilteredMedian(samples: List<Int>): Int? {
        if (samples.isEmpty()) return null
        if (samples.size <= 2) return samples.sorted()[samples.size / 2]
        val sorted = samples.sorted()
        val initialMedian = sorted[sorted.size / 2]
        val filtered = sorted.filter { abs(it - initialMedian) <= 25 }
        val pool = if (filtered.isNotEmpty()) filtered else sorted
        return pool[pool.size / 2]
    }

    private fun buildPayload(
        heartRate: Int?,
        spo2: Int?,
        error: String?,
        isMoving: Boolean,
        accuracyLevel: Int,
    ): Map<String, Any?> {
        val manager = sensorManager
        val hrSensor = manager?.let { findHeartRateSensor(it) }
        val spo2Sensor = manager?.let { findVendorSpo2Sensor(it) }
        return mapOf(
            "heartRate" to heartRate,
            "spo2" to spo2,
            "batteryPercent" to getBatteryPercent(),
            "hasHeartRateSensor" to (hrSensor != null),
            "spo2Available" to (spo2Sensor != null),
            "sensorName" to hrSensor?.name,
            "deviceModel" to Build.MODEL,
            "isMoving" to isMoving,
            "accuracyLevel" to accuracyLevel,
            "error" to error,
        )
    }
}

class WatchSensorHandler(private val activity: Activity) {
    companion object {
        const val CHANNEL = "carenest.watch/sensors"
        const val REQ_BODY_SENSORS = 2042
        private const val DEFAULT_TIMEOUT_MS = 15_000L
    }

    private val core = WatchVitalMeasurementCore(activity)
    private var pendingMeasureResult: MethodChannel.Result? = null
    private var pendingMeasureTimeoutMs: Long = DEFAULT_TIMEOUT_MS
    private var pendingPermissionResult: MethodChannel.Result? = null
    private var measureStartedAfterPermission = false

    fun attach(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "getCapabilities" -> result.success(core.buildCapabilities())
                "requestPermissions" -> handleRequestPermissions(result)
                "measureVitals" -> {
                    val timeoutArg = call.argument<Int>("timeoutMs")?.toLong() ?: DEFAULT_TIMEOUT_MS
                    handleMeasureVitals(result, timeoutArg.coerceIn(5_000L, 25_000L))
                }
                "stopMeasurement" -> {
                    core.cancelMeasurement("CANCELLED")
                    result.success(true)
                }
                else -> result.notImplemented()
            }
        }
    }

    fun onRequestPermissionsResult(requestCode: Int, grantResults: IntArray): Boolean {
        if (requestCode != REQ_BODY_SENSORS) return false
        val bodyGranted = core.hasBodySensorsPermission() ||
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED

        pendingPermissionResult?.let { permResult ->
            pendingPermissionResult = null
            permResult.success(bodyGranted)
            return true
        }

        val measureResult = pendingMeasureResult
        if (measureStartedAfterPermission && measureResult != null) {
            measureStartedAfterPermission = false
            pendingMeasureResult = null
            if (bodyGranted) {
                core.startMeasurement(pendingMeasureTimeoutMs) { payload ->
                    measureResult.success(payload)
                }
            } else {
                measureResult.success(
                    mapOf(
                        "heartRate" to null,
                        "spo2" to null,
                        "batteryPercent" to core.getBatteryPercent(),
                        "hasHeartRateSensor" to false,
                        "spo2Available" to false,
                        "error" to "PERMISSION_DENIED",
                    )
                )
            }
        }
        return true
    }

    fun cleanup() {
        core.cancelMeasurement(null)
        pendingPermissionResult = null
        pendingMeasureResult = null
    }

    private fun handleRequestPermissions(result: MethodChannel.Result) {
        if (core.hasBodySensorsPermission()) {
            result.success(true)
            return
        }
        pendingPermissionResult = result
        ActivityCompat.requestPermissions(activity, core.buildRequiredPermissions(), REQ_BODY_SENSORS)
    }

    private fun handleMeasureVitals(result: MethodChannel.Result, timeoutMs: Long) {
        if (!core.hasBodySensorsPermission()) {
            pendingMeasureResult = result
            pendingMeasureTimeoutMs = timeoutMs
            measureStartedAfterPermission = true
            ActivityCompat.requestPermissions(activity, core.buildRequiredPermissions(), REQ_BODY_SENSORS)
            return
        }
        core.startMeasurement(timeoutMs) { payload ->
            result.success(payload)
        }
    }
}
