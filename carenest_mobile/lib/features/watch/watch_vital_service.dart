import 'dart:async';
import 'dart:math';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/network/api_client.dart';

/// Bản ghi chỉ số nhịp tim & SpO2 trên đồng hồ Wear OS.
class WatchVitalEntry {
  const WatchVitalEntry({
    required this.heartRate,
    required this.spo2,
    required this.isViolated,
    required this.measuredAt,
    this.syncedToBackend = false,
    this.isSimulated = true,
    this.emergencyAlertId,
  });

  final int heartRate;
  final int spo2;
  final bool isViolated;
  final DateTime measuredAt;
  final bool syncedToBackend;
  final bool isSimulated;
  final String? emergencyAlertId;
}

/// Mẫu đo hợp lệ được lưu tạm khi đồng hồ mất kết nối hoặc API gián đoạn.
class WatchPendingSample {
  const WatchPendingSample({
    required this.heartRate,
    required this.spo2,
    required this.measuredAt,
    required this.isSimulated,
  });

  final int heartRate;
  final int spo2;
  final DateTime measuredAt;
  final bool isSimulated;
}

/// Quản lý đo nhịp tim/SpO2, đối chiếu ngưỡng từ Backend và đồng bộ định kỳ (UC-12).
class WatchVitalController extends ChangeNotifier {
  WatchVitalController({
    ApiClient? apiClient,
    this.elderTitle = 'Chỉ số của bà',
    this.onViolationAlertCreated,
  }) : _apiClient = apiClient ?? ApiClient.instance;

  static const int defaultBatteryPercent = 100;
  static const Duration _apiTimeout = Duration(seconds: 6);
  static const MethodChannel _sensorChannel =
      MethodChannel('carenest.watch/sensors');

  final ApiClient _apiClient;
  final String elderTitle;
  final VoidCallback? onViolationAlertCreated;
  final Random _random = Random();

  String? elderId;
  String? smartwatchId;
  String serialNumber = 'WATCH-AI-HN-001';

  int heartRate = 76;
  int spo2 = 97;
  int minHeartRate = 55;
  int maxHeartRate = 110;
  int minSpo2 = 94;

  int _batteryPercent = defaultBatteryPercent;
  int get batteryPercent => _batteryPercent;
  bool isSimulatedData = true;
  bool hasHardwareHeartRate = false;
  bool spo2SensorAvailable = false;
  bool isMeasuringSensor = false;
  bool _capabilitiesProbed = false;
  bool isConnected = true;
  bool isListening = false;
  bool backgroundSyncEnabled = false;
  bool isSyncing = false;
  bool isLoading = false;
  bool pendingViolationPrompt = false;
  String? lastAlertId;
  String statusMessage = 'Sẵn sàng đo & đồng bộ';
  bool statusIsError = false;

  final List<WatchVitalEntry> history = <WatchVitalEntry>[];
  final List<WatchPendingSample> _offlineQueue = <WatchPendingSample>[];
  Timer? _syncTimer;

  int get pendingQueueCount => _offlineQueue.length;

  /// Kiểm tra chất lượng dữ liệu cảm biến trước khi gửi lên Backend hoặc lưu tạm.
  bool isValidReading(int hr, int sp) =>
      hr > 0 && hr <= 300 && sp > 0 && sp <= 100;

  /// Đánh giá vi phạm theo ngưỡng hiện hành của đồng hồ.
  bool isReadingViolated(int hr, int sp) =>
      hr < minHeartRate || hr > maxHeartRate || sp < minSpo2;

  bool get isViolated =>
      isValidReading(heartRate, spo2) && isReadingViolated(heartRate, spo2);

  /// Tải thông tin đồng hồ, ngưỡng (UC-13) và lịch sử đo gần nhất từ Backend.
  Future<void> loadForElder(String nextElderId) async {
    elderId = nextElderId;
    isLoading = true;
    statusIsError = false;
    notifyListeners();

    try {
      final Map<String, dynamic> watchRes = await _apiClient
          .get('/smartwatches?elderId=$nextElderId&page=0&size=5')
          .timeout(_apiTimeout);
      final List<dynamic> watchItems = _extractItems(watchRes);

      if (watchItems.isEmpty) {
        smartwatchId = null;
        statusIsError = true;
        statusMessage = 'Hồ sơ chưa liên kết đồng hồ';
        return;
      }

      final Map<String, dynamic> watch =
          watchItems.first as Map<String, dynamic>;
      smartwatchId = watch['id'] as String?;
      serialNumber = (watch['serialNumber'] as String?) ?? serialNumber;
      minHeartRate =
          (watch['minHeartRateSetup'] as num?)?.toInt() ?? minHeartRate;
      maxHeartRate =
          (watch['maxHeartRateSetup'] as num?)?.toInt() ?? maxHeartRate;
      minSpo2 = (watch['minSpo2Setup'] as num?)?.toInt() ?? minSpo2;
      if (watch['isConnected'] is bool) {
        isConnected = watch['isConnected'] as bool;
      }

      final Map<String, dynamic> vitalRes = await _apiClient
          .get('/vital-records?elderId=$nextElderId&page=0&size=15')
          .timeout(_apiTimeout);
      final List<dynamic> vitalItems = _extractItems(vitalRes);

      history
        ..clear()
        ..addAll(
          vitalItems.whereType<Map<String, dynamic>>().map((
            Map<String, dynamic> item,
          ) {
            final int hr = (item['heartRate'] as num?)?.toInt() ?? 76;
            final int sp = (item['spo2'] as num?)?.toInt() ?? 97;
            final bool violated = (item['isViolated'] as bool?) ?? false;
            final String? measuredRaw = item['measuredAt'] as String?;
            final DateTime measuredAt = measuredRaw != null
                ? (DateTime.tryParse(measuredRaw) ?? DateTime.now())
                : DateTime.now();
            return WatchVitalEntry(
              heartRate: hr,
              spo2: sp,
              isViolated: violated,
              measuredAt: measuredAt,
              syncedToBackend: true,
              isSimulated: true,
            );
          }),
        );

      if (history.isNotEmpty) {
        heartRate = history.first.heartRate;
        spo2 = history.first.spo2;
      } else {
        heartRate = 76;
        spo2 = 97;
      }

      statusIsError = !isConnected;
      statusMessage = isConnected
          ? 'Đã tải ngưỡng $minHeartRate–$maxHeartRate / ≥$minSpo2%'
          : 'Đồng hồ đang ngắt kết nối trên hệ thống';
    } on ApiException catch (e) {
      statusIsError = true;
      statusMessage = e.message;
    } catch (_) {
      statusIsError = true;
      statusMessage = 'Không tải được dữ liệu đồng hồ từ :8080';
    } finally {
      isLoading = false;
      notifyListeners();
    }
  }

  void toggleListening() {
    isListening = !isListening;
    statusMessage = isListening
        ? 'Đang nghe: Hãy nói "Tôi khó chịu"...'
        : 'Đã tắt micro lắng nghe';
    statusIsError = false;
    notifyListeners();
  }

  void applyPreset({required int nextHr, required int nextSpo2}) {
    heartRate = nextHr;
    spo2 = nextSpo2;
    statusMessage = 'Đã chọn mẫu: $heartRate bpm · $spo2%';
    statusIsError = false;
    notifyListeners();
  }

  void respondElderOk() {
    pendingViolationPrompt = false;
    statusIsError = false;
    statusMessage = 'Bác đã xác nhận ổn · Tiếp tục theo dõi';
    notifyListeners();
  }

  Future<bool> remeasureAndSync() {
    pendingViolationPrompt = false;
    notifyListeners();
    return syncNow();
  }

  void toggleConnection() {
    isConnected = !isConnected;
    statusIsError = !isConnected;
    statusMessage = isConnected
        ? 'Đồng hồ đã kết nối lại'
        : 'Mất kết nối mạng / thiết bị';
    if (!isConnected && backgroundSyncEnabled) {
      _stopBackgroundTimer();
    }
    notifyListeners();
    if (isConnected && _offlineQueue.isNotEmpty) {
      unawaited(flushPendingQueue());
    }
  }

  void toggleBackgroundSync() {
    if (backgroundSyncEnabled) {
      _stopBackgroundTimer();
      statusMessage = 'Đã dừng đồng bộ định kỳ';
      statusIsError = false;
      notifyListeners();
      return;
    }
    if (!isConnected) {
      statusMessage = 'Mất kết nối: Không thể bật sync khi ngoại tuyến';
      statusIsError = true;
      notifyListeners();
      return;
    }

    backgroundSyncEnabled = true;
    statusIsError = false;
    notifyListeners();
    unawaited(_startBackgroundSensorOrFallbackLoop());
  }

  Future<void> _startBackgroundSensorOrFallbackLoop() async {
    if (!_capabilitiesProbed) {
      await probeHardwareSensors();
    }
    if (!backgroundSyncEnabled) return;

    if (hasHardwareHeartRate) {
      statusMessage = 'Đang đo & đồng bộ cảm biến Watch 4 (10s/lần)';
      statusIsError = false;
      notifyListeners();
      unawaited(measureFromWatchSensor(syncAfterMeasure: true));
      _syncTimer?.cancel();
      _syncTimer = Timer.periodic(const Duration(seconds: 10), (_) {
        if (!isMeasuringSensor && !isSyncing) {
          unawaited(measureFromWatchSensor(syncAfterMeasure: true));
        }
      });
      return;
    }

    statusMessage = 'Đang đồng bộ định kỳ (5s/lần)';
    statusIsError = false;
    notifyListeners();
    _syncTimer?.cancel();
    _syncTimer = Timer.periodic(const Duration(seconds: 5), (_) {
      final int delta = _random.nextInt(5) - 2;
      heartRate = (heartRate + delta).clamp(48, 138);
      unawaited(syncNow());
    });
  }

  /// Kiểm tra phần cứng cảm biến thực trên Samsung Galaxy Watch 4 / Wear OS.
  Future<void> probeHardwareSensors() async {
    try {
      final Object? raw =
          await _sensorChannel.invokeMethod<Object?>('getCapabilities');
      _capabilitiesProbed = true;
      if (raw is Map<Object?, Object?>) {
        hasHardwareHeartRate = raw['hasHeartRateSensor'] == true;
        spo2SensorAvailable = raw['hasSpo2Sensor'] == true;
        final int? pct = (raw['batteryPercent'] as num?)?.toInt();
        if (pct != null && pct >= 0 && pct <= 100) {
          _batteryPercent = pct;
        }
        if (hasHardwareHeartRate) {
          isSimulatedData = false;
        }
        notifyListeners();
      }
    } catch (_) {
      _capabilitiesProbed = true;
    }
  }

  /// Đo trực tiếp nhịp tim (và SpO2 nếu firmware hỗ trợ) từ cảm biến Galaxy Watch 4.
  Future<bool> measureFromWatchSensor({bool syncAfterMeasure = true}) async {
    if (isMeasuringSensor) {
      return false;
    }
    isMeasuringSensor = true;
    statusIsError = false;
    statusMessage = 'Đang đo nhịp tim thực từ Samsung Watch 4...';
    notifyListeners();

    try {
      final Object? raw = await _sensorChannel.invokeMethod<Object?>(
        'measureVitals',
        const <String, dynamic>{'timeoutMs': 10000},
      );
      if (raw is! Map<Object?, Object?>) {
        statusIsError = true;
        statusMessage = 'Không nhận được dữ liệu từ cảm biến đồng hồ';
        return false;
      }

      hasHardwareHeartRate = raw['hasHeartRateSensor'] == true;
      spo2SensorAvailable = raw['spo2Available'] == true;
      final int? pct = (raw['batteryPercent'] as num?)?.toInt();
      if (pct != null && pct >= 0 && pct <= 100) {
        _batteryPercent = pct;
      }

      final int? measuredHr = (raw['heartRate'] as num?)?.toInt();
      final int? measuredSpo2 = (raw['spo2'] as num?)?.toInt();
      final String? errorCode = raw['error'] as String?;

      if (measuredHr == null || measuredHr <= 0) {
        statusIsError = true;
        statusMessage = switch (errorCode) {
          'PERMISSION_DENIED' => 'Hãy cấp quyền Cảm biến cơ thể trên đồng hồ',
          'NO_CONTACT' => 'Hãy đeo sát đồng hồ lên cổ tay rồi đo lại',
          'NO_HEALTH_SENSOR' => 'Thiết bị này không có cảm biến nhịp tim',
          'SENSOR_TIMEOUT' => 'Chưa bắt được mạch Watch 4, giữ yên cổ tay',
          _ => 'Không đọc được nhịp tim từ đồng hồ',
        };
        return false;
      }

      heartRate = measuredHr;
      if (measuredSpo2 != null && measuredSpo2 > 0) {
        spo2 = measuredSpo2;
      }
      isSimulatedData = false;
      statusIsError = false;
      statusMessage = (measuredSpo2 != null && measuredSpo2 > 0)
          ? 'Watch 4 thực: $heartRate bpm · SpO2 $spo2%'
          : 'Watch 4 thực: $heartRate bpm (SpO2 nền $spo2%)';
      notifyListeners();

      if (syncAfterMeasure) {
        return await syncNow();
      }
      return true;
    } on MissingPluginException {
      statusIsError = true;
      statusMessage = 'Thiết bị không hỗ trợ kênh cảm biến Wear OS';
      return false;
    } catch (_) {
      statusIsError = true;
      statusMessage = 'Lỗi khi đọc cảm biến đồng hồ';
      return false;
    } finally {
      isMeasuringSensor = false;
      notifyListeners();
    }
  }

  /// Đồng bộ ngay 1 phép đo lên Backend (`POST /api/v1/vital-records/sync`).
  Future<bool> syncNow() async {
    if (isSyncing) {
      return false;
    }
    if (!isValidReading(heartRate, spo2)) {
      statusMessage = 'Dữ liệu cảm biến không hợp lệ (1–300 bpm, 1–100%)';
      statusIsError = true;
      notifyListeners();
      return false;
    }
    if (!isConnected) {
      _enqueuePending(
        WatchPendingSample(
          heartRate: heartRate,
          spo2: spo2,
          measuredAt: DateTime.now(),
          isSimulated: isSimulatedData,
        ),
      );
      statusMessage = 'Mất kết nối · Đã lưu tạm (${_offlineQueue.length})';
      statusIsError = true;
      notifyListeners();
      return false;
    }
    if (smartwatchId == null || smartwatchId!.isEmpty) {
      statusMessage = 'Chưa liên kết đồng hồ cho hồ sơ này';
      statusIsError = true;
      notifyListeners();
      return false;
    }

    isSyncing = true;
    notifyListeners();
    try {
      final Map<String, dynamic> raw = await _apiClient
          .post(
            '/vital-records/sync',
            body: <String, dynamic>{
              'smartwatchId': smartwatchId,
              'heartRate': heartRate,
              'spo2': spo2,
              'batteryPercent': _batteryPercent,
            },
          )
          .timeout(_apiTimeout);

      final Map<String, dynamic> data =
          raw['data'] is Map<String, dynamic>
              ? raw['data'] as Map<String, dynamic>
              : raw;
      final bool violated =
          (data['isViolated'] as bool?) ?? isReadingViolated(heartRate, spo2);
      final String? alertId = data['emergencyAlertId'] as String?;

      final DateTime now = DateTime.now();
      _recordHistory(
        WatchVitalEntry(
          heartRate: heartRate,
          spo2: spo2,
          isViolated: violated,
          measuredAt: now,
          syncedToBackend: true,
          isSimulated: isSimulatedData,
          emergencyAlertId: alertId,
        ),
      );

      if (violated) {
        lastAlertId = alertId;
        pendingViolationPrompt = true;
        statusIsError = true;
        statusMessage =
            'Vượt ngưỡng ($heartRate bpm · $spo2%) · Đã gửi cảnh báo';
        onViolationAlertCreated?.call();
      } else {
        pendingViolationPrompt = false;
        statusIsError = false;
        statusMessage = 'Đã đồng bộ MySQL: $heartRate bpm · $spo2%';
      }
      return true;
    } on ApiException catch (e) {
      if (e.statusCode == 400) {
        statusIsError = true;
        statusMessage = e.message;
      } else {
        _enqueuePending(
          WatchPendingSample(
            heartRate: heartRate,
            spo2: spo2,
            measuredAt: DateTime.now(),
            isSimulated: isSimulatedData,
          ),
        );
        statusIsError = true;
        statusMessage =
            'Lỗi kết nối API · Đã lưu tạm (${_offlineQueue.length})';
      }
      return false;
    } catch (_) {
      _enqueuePending(
        WatchPendingSample(
          heartRate: heartRate,
          spo2: spo2,
          measuredAt: DateTime.now(),
          isSimulated: isSimulatedData,
        ),
      );
      statusIsError = true;
      statusMessage =
          'Lỗi kết nối API · Đã lưu tạm (${_offlineQueue.length})';
      return false;
    } finally {
      isSyncing = false;
      notifyListeners();
    }
  }

  /// Đồng bộ bù toàn bộ mẫu đã lưu tạm khi kết nối mạng khôi phục.
  Future<int> flushPendingQueue() async {
    if (!isConnected ||
        _offlineQueue.isEmpty ||
        isSyncing ||
        smartwatchId == null ||
        smartwatchId!.isEmpty) {
      return 0;
    }

    isSyncing = true;
    notifyListeners();

    int flushed = 0;
    final List<WatchPendingSample> snapshot =
        List<WatchPendingSample>.from(_offlineQueue);
    try {
      for (final WatchPendingSample sample in snapshot) {
        if (!isConnected) break;
        final Map<String, dynamic> raw = await _apiClient
            .post(
              '/vital-records/sync',
              body: <String, dynamic>{
                'smartwatchId': smartwatchId,
                'heartRate': sample.heartRate,
                'spo2': sample.spo2,
                'batteryPercent': _batteryPercent,
              },
            )
            .timeout(_apiTimeout);

        final Map<String, dynamic> data =
            raw['data'] is Map<String, dynamic>
                ? raw['data'] as Map<String, dynamic>
                : raw;
        final bool violated = (data['isViolated'] as bool?) ??
            isReadingViolated(sample.heartRate, sample.spo2);
        final String? alertId = data['emergencyAlertId'] as String?;

        _recordHistory(
          WatchVitalEntry(
            heartRate: sample.heartRate,
            spo2: sample.spo2,
            isViolated: violated,
            measuredAt: sample.measuredAt,
            syncedToBackend: true,
            isSimulated: sample.isSimulated,
            emergencyAlertId: alertId,
          ),
        );
        if (violated) {
          lastAlertId = alertId;
          pendingViolationPrompt = true;
          onViolationAlertCreated?.call();
        }
        _offlineQueue.remove(sample);
        flushed++;
      }

      if (flushed > 0) {
        statusIsError = false;
        statusMessage = 'Đã đồng bộ bù $flushed bản ghi tạm';
      }
      return flushed;
    } catch (_) {
      statusIsError = true;
      statusMessage =
          'Chưa gửi hết hàng đợi (${_offlineQueue.length} bản ghi chờ)';
      return flushed;
    } finally {
      isSyncing = false;
      notifyListeners();
    }
  }

  void reset() {
    _stopBackgroundTimer();
    elderId = null;
    smartwatchId = null;
    heartRate = 76;
    spo2 = 97;
    isConnected = true;
    isListening = false;
    pendingViolationPrompt = false;
    lastAlertId = null;
    statusMessage = 'Sẵn sàng đo & đồng bộ';
    statusIsError = false;
    history.clear();
    _offlineQueue.clear();
    notifyListeners();
  }

  List<dynamic> _extractItems(Map<String, dynamic> res) {
    if (res['items'] is List<dynamic>) {
      return res['items'] as List<dynamic>;
    }
    if (res['data'] is Map<String, dynamic>) {
      final Map<String, dynamic> inner = res['data'] as Map<String, dynamic>;
      if (inner['items'] is List<dynamic>) {
        return inner['items'] as List<dynamic>;
      }
    }
    return const <dynamic>[];
  }

  void _enqueuePending(WatchPendingSample sample) {
    if (_offlineQueue.length >= 10) {
      _offlineQueue.removeAt(0);
    }
    _offlineQueue.add(sample);
  }

  void _recordHistory(WatchVitalEntry entry) {
    history.insert(0, entry);
    if (history.length > 20) {
      history.removeLast();
    }
  }

  void _stopBackgroundTimer() {
    _syncTimer?.cancel();
    _syncTimer = null;
    backgroundSyncEnabled = false;
  }

  @override
  void dispose() {
    _stopBackgroundTimer();
    super.dispose();
  }
}
