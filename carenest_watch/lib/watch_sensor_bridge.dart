import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

class WatchSensorCapabilities {
  const WatchSensorCapabilities({
    required this.hasHeartRateSensor,
    required this.hasSpo2Sensor,
    required this.bodySensorsGranted,
    required this.batteryPercent,
    this.heartRateSensorName,
    this.spo2SensorName,
    this.deviceModel,
  });

  final bool hasHeartRateSensor;
  final bool hasSpo2Sensor;
  final bool bodySensorsGranted;
  final int batteryPercent;
  final String? heartRateSensorName;
  final String? spo2SensorName;
  final String? deviceModel;

  factory WatchSensorCapabilities.fromMap(Map<Object?, Object?> raw) {
    return WatchSensorCapabilities(
      hasHeartRateSensor: raw['hasHeartRateSensor'] == true,
      hasSpo2Sensor: raw['hasSpo2Sensor'] == true,
      bodySensorsGranted: raw['bodySensorsGranted'] == true,
      batteryPercent: (raw['batteryPercent'] as num?)?.toInt() ?? 100,
      heartRateSensorName: raw['heartRateSensorName'] as String?,
      spo2SensorName: raw['spo2SensorName'] as String?,
      deviceModel: raw['deviceModel'] as String?,
    );
  }
}

class WatchSensorReading {
  const WatchSensorReading({
    required this.batteryPercent,
    required this.hasHeartRateSensor,
    required this.spo2Available,
    this.heartRate,
    this.spo2,
    this.sensorName,
    this.deviceModel,
    this.isMoving = false,
    this.accuracyLevel = 0,
    this.error,
  });

  final int? heartRate;
  final int? spo2;
  final int batteryPercent;
  final bool hasHeartRateSensor;
  final bool spo2Available;
  final String? sensorName;
  final String? deviceModel;
  final bool isMoving;
  final int accuracyLevel;
  final String? error;

  bool get hasHeartRate => heartRate != null && heartRate! > 0;
  bool get hasSpo2 => spo2 != null && spo2! > 0;

  factory WatchSensorReading.fromMap(Map<Object?, Object?> raw) {
    return WatchSensorReading(
      heartRate: (raw['heartRate'] as num?)?.toInt(),
      spo2: (raw['spo2'] as num?)?.toInt(),
      batteryPercent: (raw['batteryPercent'] as num?)?.toInt() ?? 100,
      hasHeartRateSensor: raw['hasHeartRateSensor'] == true,
      spo2Available: raw['spo2Available'] == true,
      sensorName: raw['sensorName'] as String?,
      deviceModel: raw['deviceModel'] as String?,
      isMoving: raw['isMoving'] == true,
      accuracyLevel: (raw['accuracyLevel'] as num?)?.toInt() ?? 0,
      error: raw['error'] as String?,
    );
  }
}

/// Bridge đọc cảm biến nhịp tim quang học (PPG) & pin thực trên Wear OS / Galaxy Watch 4.
class WatchSensorBridge {
  static const MethodChannel _channel = MethodChannel('carenest.watch/sensors');

  Future<WatchSensorCapabilities?> getCapabilities() async {
    try {
      final Object? res = await _channel.invokeMethod<Object?>('getCapabilities');
      if (res is Map<Object?, Object?>) {
        return WatchSensorCapabilities.fromMap(res);
      }
    } catch (err) {
      debugPrint('[WatchSensor] getCapabilities error: $err');
    }
    return null;
  }

  Future<bool> requestPermissions() async {
    try {
      final bool? granted =
          await _channel.invokeMethod<bool>('requestPermissions');
      return granted ?? false;
    } catch (err) {
      debugPrint('[WatchSensor] requestPermissions error: $err');
      return false;
    }
  }

  Future<WatchSensorReading> measureVitals({
    Duration timeout = const Duration(seconds: 10),
  }) async {
    try {
      final Object? res = await _channel.invokeMethod<Object?>(
        'measureVitals',
        <String, dynamic>{'timeoutMs': timeout.inMilliseconds},
      );
      if (res is Map<Object?, Object?>) {
        return WatchSensorReading.fromMap(res);
      }
      return const WatchSensorReading(
        batteryPercent: 100,
        hasHeartRateSensor: false,
        spo2Available: false,
        error: 'INVALID_RESPONSE',
      );
    } on MissingPluginException {
      return const WatchSensorReading(
        batteryPercent: 100,
        hasHeartRateSensor: false,
        spo2Available: false,
        error: 'UNSUPPORTED_PLATFORM',
      );
    } catch (err) {
      debugPrint('[WatchSensor] measureVitals error: $err');
      return WatchSensorReading(
        batteryPercent: 100,
        hasHeartRateSensor: false,
        spo2Available: false,
        error: 'CHANNEL_ERROR',
      );
    }
  }

  Future<void> stopMeasurement() async {
    try {
      await _channel.invokeMethod<bool>('stopMeasurement');
    } catch (_) {}
  }
}
