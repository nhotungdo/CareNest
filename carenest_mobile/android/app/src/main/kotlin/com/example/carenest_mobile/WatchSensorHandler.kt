package com.example.carenest_mobile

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
import kotlin.math.roundToInt

class WatchSensorHandler(private val activity: Activity) {
    companion object {
        private const val TAG = "WatchSensorHandler"
        const val CHANNEL = "carenest.watch/sensors"
        const val REQ_BODY_SENSORS = 2042
        private const val PERM_HEALTH_HEART_RATE = "android.permission.health.READ_HEART_RATE"
        private const val PERM_HEALTH_SPO2 = "android.permission.health.READ_OXYGEN_SATURATION"
        private const val DEFAULT_TIMEOUT_MS = 10_000L
        private const val SETTLE_WINDOW_MS = 2_400L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sensorManager: SensorManager? =
        activity.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private var activeListener: SensorEventListener? = null
    private var timeoutRunnable: Runnable? = null
    private var pendingMeasureResult: MethodChannel.Result? = null
    private var pendingPermissionResult: MethodChannel.Result? = null
    private var measureStartedAfterPermission = false

    fun attach(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "getCapabilities" -> result.success(buildCapabilities())
                "requestPermissions" -> handleRequestPermissions(result)
                "measureVitals" -> {
                    val timeoutArg = call.argument<Int>("timeoutMs")?.toLong() ?: DEFAULT_TIMEOUT_MS
                    handleMeasureVitals(result, timeoutArg.coerceIn(3_000L, 20_000L))
                }
                "stopMeasurement" -> {
                    cancelMeasurement("CANCELLED")
                    result.success(true)
                }
                else -> result.notImplemented()
            }
        }
    }

    fun onRequestPermissionsResult(
        requestCode: Int,
        grantResults: IntArray,
    ): Boolean {
        if (requestCode != REQ_BODY_SENSORS) return false
        val bodyGranted = hasBodySensorsPermission() ||
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED

        pendingPermissionResult?.let { permResult ->
            pendingPermissionResult = null
            permResult.success(bodyGranted)
            return true
        }

        val measureResult = pendingMeasureResult
        if (measureStartedAfterPermission && measureResult != null) {
            measureStartedAfterPermission = false
            if (bodyGranted) {
                startSensorSession(measureResult, DEFAULT_TIMEOUT_MS)
            } else {
                pendingMeasureResult = null
                measureResult.success(
                    buildPayload(
                        heartRate = null,
                        spo2 = null,
                        error = "PERMISSION_DENIED",
                    )
                )
            }
        }
        return true
    }

    fun cleanup() {
        cancelMeasurement(null)
        pendingPermissionResult = null
    }

    private fun isPermissionAvailable(permission: String): Boolean {
        return try {
            activity.packageManager.getPermissionInfo(permission, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun usesGranularHealthPermissions(): Boolean {
        return Build.VERSION.SDK_INT >= 36 && isPermissionAvailable(PERM_HEALTH_HEART_RATE)
    }

    private fun hasBodySensorsPermission(): Boolean {
        if (usesGranularHealthPermissions()) {
            return ContextCompat.checkSelfPermission(
                activity,
                PERM_HEALTH_HEART_RATE
            ) == PackageManager.PERMISSION_GRANTED
        }
        return ContextCompat.checkSelfPermission(
            activity,
            Manifest.permission.BODY_SENSORS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun buildRequiredPermissions(): Array<String> {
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

    private fun handleRequestPermissions(result: MethodChannel.Result) {
        if (hasBodySensorsPermission()) {
            result.success(true)
            return
        }
        pendingPermissionResult = result
        ActivityCompat.requestPermissions(activity, buildRequiredPermissions(), REQ_BODY_SENSORS)
    }

    private fun handleMeasureVitals(result: MethodChannel.Result, timeoutMs: Long) {
        if (pendingMeasureResult != null) {
            cancelMeasurement("REPLACED")
        }

        val manager = sensorManager
        if (manager == null) {
            result.success(buildPayload(null, null, "SENSOR_MANAGER_UNAVAILABLE"))
            return
        }

        if (!hasBodySensorsPermission()) {
            pendingMeasureResult = result
            measureStartedAfterPermission = true
            ActivityCompat.requestPermissions(activity, buildRequiredPermissions(), REQ_BODY_SENSORS)
            return
        }

        startSensorSession(result, timeoutMs)
    }

    private fun findHeartRateSensor(manager: SensorManager): Sensor? {
        return manager.getDefaultSensor(Sensor.TYPE_HEART_RATE)
    }

    private fun findVendorSpo2Sensor(manager: SensorManager): Sensor? {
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

    private fun getBatteryPercent(): Int {
        return try {
            val bm = activity.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (pct in 0..100) pct else 100
        } catch (_: Exception) {
            100
        }
    }

    private fun buildCapabilities(): Map<String, Any?> {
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

    private fun startSensorSession(result: MethodChannel.Result, timeoutMs: Long) {
        val manager = sensorManager ?: run {
            result.success(buildPayload(null, null, "SENSOR_MANAGER_UNAVAILABLE"))
            return
        }

        val hrSensor = findHeartRateSensor(manager)
        val spo2Sensor = findVendorSpo2Sensor(manager)
        if (hrSensor == null && spo2Sensor == null) {
            result.success(buildPayload(null, null, "NO_HEALTH_SENSOR"))
            return
        }

        pendingMeasureResult = result
        val startedAtMs = System.currentTimeMillis()
        val hrSamples = mutableListOf<Int>()
        val spo2Samples = mutableListOf<Int>()
        var lastAccuracy = SensorManager.SENSOR_STATUS_UNRELIABLE

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val ev = event ?: return
                val raw = ev.values.firstOrNull() ?: return
                val rounded = raw.roundToInt()

                if (ev.sensor.type == Sensor.TYPE_HEART_RATE) {
                    lastAccuracy = ev.accuracy
                    if (ev.accuracy == SensorManager.SENSOR_STATUS_NO_CONTACT) {
                        Log.d(TAG, "HR no contact yet")
                        return
                    }
                    if (rounded in 30..220) {
                        hrSamples.add(rounded)
                        Log.d(TAG, "Watch4 HR sample: $rounded bpm (acc=${ev.accuracy})")
                    }
                } else if (spo2Sensor != null && ev.sensor.type == spo2Sensor.type) {
                    if (rounded in 70..100) {
                        spo2Samples.add(rounded)
                        Log.d(TAG, "Watch4 SpO2 sample: $rounded%")
                    }
                }

                val elapsed = System.currentTimeMillis() - startedAtMs
                val hrReady = hrSamples.size >= 2 ||
                    (hrSamples.isNotEmpty() &&
                        elapsed >= SETTLE_WINDOW_MS &&
                        lastAccuracy >= SensorManager.SENSOR_STATUS_ACCURACY_LOW)
                val spo2Ready = spo2Sensor == null || spo2Samples.isNotEmpty() || elapsed >= SETTLE_WINDOW_MS

                if (hrReady && spo2Ready && elapsed >= SETTLE_WINDOW_MS) {
                    finishMeasurement(
                        heartRate = hrSamples.lastOrNull(),
                        spo2 = spo2Samples.lastOrNull(),
                        error = null,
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
        val hrRegistered = hrSensor?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
        } ?: false
        val spo2Registered = spo2Sensor?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
        } ?: false
        if (!hrRegistered && !spo2Registered) {
            finishMeasurement(null, null, "PERMISSION_DENIED")
            return
        }

        val task = Runnable {
            val measuredHr = hrSamples.lastOrNull()
            val measuredSpo2 = spo2Samples.lastOrNull()
            val err = if (measuredHr == null && measuredSpo2 == null) {
                if (lastAccuracy == SensorManager.SENSOR_STATUS_NO_CONTACT) {
                    "NO_CONTACT"
                } else {
                    "SENSOR_TIMEOUT"
                }
            } else {
                null
            }
            finishMeasurement(measuredHr, measuredSpo2, err)
        }
        timeoutRunnable = task
        mainHandler.postDelayed(task, timeoutMs)
    }

    private fun finishMeasurement(heartRate: Int?, spo2: Int?, error: String?) {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        activeListener?.let { listener ->
            try {
                sensorManager?.unregisterListener(listener)
            } catch (_: Exception) {
            }
        }
        activeListener = null

        val pending = pendingMeasureResult ?: return
        pendingMeasureResult = null
        pending.success(buildPayload(heartRate, spo2, error))
    }

    private fun cancelMeasurement(errorCode: String?) {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        activeListener?.let { listener ->
            try {
                sensorManager?.unregisterListener(listener)
            } catch (_: Exception) {
            }
        }
        activeListener = null
        measureStartedAfterPermission = false

        val pending = pendingMeasureResult ?: return
        pendingMeasureResult = null
        if (errorCode != null) {
            pending.success(buildPayload(null, null, errorCode))
        }
    }

    private fun buildPayload(
        heartRate: Int?,
        spo2: Int?,
        error: String?,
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
            "error" to error,
        )
    }
}
