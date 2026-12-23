import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_app_bridge.dart';
import 'package:carenest_watch/watch_audio_bridge.dart';
import 'package:carenest_watch/watch_emergency_voice_intent.dart';
import 'package:carenest_watch/watch_home_screen.dart';
import 'package:carenest_watch/watch_sensor_bridge.dart';
import 'package:carenest_watch/watch_session_store.dart';

class _InMemoryOutboxStore extends WatchSessionStore {
  WatchMonitoringConfig cachedConfig = const WatchMonitoringConfig();
  String? cachedWatchId = '10000000-0000-0000-0000-000000000001';
  final List<Map<String, dynamic>> vitalQueue = <Map<String, dynamic>>[];
  final List<Map<String, dynamic>> sosQueue = <Map<String, dynamic>>[];

  @override
  Future<(WatchMonitoringConfig, String?)> loadMonitoringConfig() async =>
      (cachedConfig, cachedWatchId);

  @override
  Future<void> saveMonitoringConfig(
    WatchMonitoringConfig config, {
    String? smartwatchId,
  }) async {
    cachedConfig = config;
    if (smartwatchId != null && smartwatchId.isNotEmpty) {
      cachedWatchId = smartwatchId;
    }
  }

  @override
  Future<void> enqueueVitalSample({
    required String clientSampleId,
    required String smartwatchId,
    required int heartRate,
    required int spo2,
    required int batteryPercent,
    required String measuredAt,
    required String severity,
    required bool isRecheck,
  }) async {
    vitalQueue.add(<String, dynamic>{
      'clientSampleId': clientSampleId,
      'smartwatchId': smartwatchId,
      'heartRate': heartRate,
      'spo2': spo2,
      'batteryPercent': batteryPercent,
      'measuredAt': measuredAt,
      'severity': severity,
      'isRecheck': isRecheck,
    });
  }

  @override
  Future<List<Map<String, dynamic>>> listPendingVitals() async =>
      List<Map<String, dynamic>>.from(vitalQueue);

  @override
  Future<void> markVitalsSynced(List<String> clientSampleIds) async {
    vitalQueue.removeWhere(
      (Map<String, dynamic> r) => clientSampleIds.contains(r['clientSampleId']),
    );
  }

  @override
  Future<void> enqueueSosEvent({
    required String clientEventId,
    required String elderId,
    required String triggerSource,
    required String description,
    required String triggeredAt,
  }) async {
    sosQueue.add(<String, dynamic>{
      'clientEventId': clientEventId,
      'elderId': elderId,
      'triggerSource': triggerSource,
      'description': description,
      'triggeredAt': triggeredAt,
    });
  }

  @override
  Future<List<Map<String, dynamic>>> listPendingSos() async =>
      List<Map<String, dynamic>>.from(sosQueue);

  @override
  Future<void> markSosSynced(String clientEventId) async {
    sosQueue.removeWhere(
      (Map<String, dynamic> r) => r['clientEventId'] == clientEventId,
    );
  }

  @override
  Future<(int, int)> getPendingCounts() async =>
      (vitalQueue.length, sosQueue.length);
}

class _FakeAudio extends WatchAudioBridge {
  const _FakeAudio();

  @override
  Future<String> speak(
    String text, {
    double speechRate = 0.90,
    int volumeLevel = 90,
    String? audioBase64,
  }) async =>
      'tts';

  @override
  Future<void> playChime(String kind) async {}

  @override
  Future<void> stopAudio() async {}

  @override
  Future<String> startListening() async => 'NO_SPEECH';

  @override
  Future<Uint8List?> recordAudioWav({bool holdToTalk = false}) async => null;

  @override
  Future<void> stopListening() async {}
}

class _FakeAppBridge extends WatchAppBridge {
  const _FakeAppBridge();

  @override
  Future<void> setKeepScreenOn(bool enabled) async {}
}

class _ScriptedSensorBridge extends WatchSensorBridge {
  _ScriptedSensorBridge(this.readings);

  final List<WatchSensorReading> readings;
  int idx = 0;

  @override
  Future<WatchSensorCapabilities?> getCapabilities() async =>
      const WatchSensorCapabilities(
        hasHeartRateSensor: true,
        hasSpo2Sensor: true,
        bodySensorsGranted: true,
        batteryPercent: 85,
      );

  @override
  Future<WatchSensorReading> measureVitals({
    Duration timeout = const Duration(seconds: 10),
  }) async {
    if (idx < readings.length) {
      return readings[idx++];
    }
    return readings.last;
  }
}

class _MockHospitalApiClient extends WatchApiClient {
  _MockHospitalApiClient({required super.sessionStore});

  bool online = true;
  final List<String> sentSosIds = <String>[];
  final List<Map<String, dynamic>> sentBatches = <Map<String, dynamic>>[];

  WatchMonitoringConfig serverConfig = const WatchMonitoringConfig(
    hospitalCode: 'HOSP_X',
    hospitalName: 'Bệnh viện X',
    shortLabel: 'BV X',
    wakeKeywords: <String>['benh vien x oi', 'goi bv x'],
    sosAckSpeech: 'Đã báo tới Bệnh viện X.',
    measureMode: 'MILESTONES',
    milestones: <String>['07:00', '12:00', '18:00'],
    recheckDelaySec: 5,
    warningMinHr: null,
    warningMaxHr: 100,
    warningMinSpo2: 91,
    criticalMinHr: 45,
    criticalMaxHr: 130,
    criticalMinSpo2: 90,
  );

  @override
  Future<bool> ensurePairedSession() async => true;

  @override
  Future<String?> resolveSmartwatchId({bool forceRefresh = false}) async =>
      '10000000-0000-0000-0000-000000000001';

  @override
  Future<Map<String, dynamic>> getCompanionSettings() async {
    if (!online) throw const WatchApiException(message: 'Offline');
    return <String, dynamic>{
      'aiSelfPronoun': 'Con',
      'elderHonorific': 'Bác',
      'speechRate': 0.9,
      'volumeLevel': 90,
    };
  }

  @override
  Future<WatchMonitoringConfig> fetchMonitoringConfig() async {
    if (!online) throw const WatchApiException(message: 'Offline');
    return serverConfig;
  }

  @override
  Future<Map<String, dynamic>?> getLatestVitalRecord() async => null;

  @override
  Future<List<Map<String, dynamic>>> getDueReminders() async => const [];

  @override
  Future<List<Map<String, dynamic>>> getCareRequestRejections() async =>
      const [];

  @override
  Future<Map<String, dynamic>?> getPendingVerification() async => null;

  @override
  Future<Map<String, dynamic>?> getActiveVoiceSupport() async => null;

  @override
  Future<Map<String, dynamic>> triggerVoiceSos(
    String spokenText, {
    String triggerSource = 'WATCH_SOS',
    String? clientEventId,
    String? triggeredAt,
  }) async {
    if (!online) throw const WatchApiException(message: 'Offline');
    sentSosIds.add(clientEventId ?? '');
    return <String, dynamic>{'id': 'alert-1'};
  }

  @override
  Future<Map<String, dynamic>?> syncVitalBatch({
    required String smartwatchId,
    required List<Map<String, dynamic>> samples,
    int? batteryPercent,
  }) async {
    if (!online) throw const WatchApiException(message: 'Offline');
    sentBatches.add(<String, dynamic>{
      'smartwatchId': smartwatchId,
      'samples': samples,
    });
    return <String, dynamic>{'savedCount': samples.length};
  }
}

void main() {
  test('WatchMonitoringConfig classifies RED / YELLOW / GREEN accurately', () {
    const WatchMonitoringConfig cfg = WatchMonitoringConfig(
      warningMinHr: null,
      warningMaxHr: 100,
      warningMinSpo2: 91,
      criticalMinHr: 45,
      criticalMaxHr: 130,
      criticalMinSpo2: 90,
    );

    expect(cfg.classifyTier(75, 98), 'GREEN');
    expect(cfg.classifyTier(48, 95), 'GREEN'); // warningMinHr null -> not yellow
    expect(cfg.classifyTier(115, 96), 'YELLOW');
    expect(cfg.classifyTier(80, 92), 'YELLOW');
    expect(cfg.classifyTier(44, 96), 'RED');
    expect(cfg.classifyTier(131, 96), 'RED');
    expect(cfg.classifyTier(80, 90), 'RED');
  });

  test('Dynamic wake keyword matching works for arbitrary hospitals without hardcoding', () {
    expect(
      WatchEmergencyVoiceIntent.matchesDynamicSosKeyword(
        'Bệnh viện X ơi cứu tôi',
        const <String>['benh vien x oi', 'goi bv x'],
      ),
      isTrue,
    );
    expect(
      WatchEmergencyVoiceIntent.matchesDynamicSosKeyword(
        'Hôm nay trời đẹp quá',
        const <String>['benh vien x oi', 'goi bv x'],
      ),
      isFalse,
    );
  });

  testWidgets('Offline SOS saves to SQLite outbox, informs user, and flushes on reconnect',
      (WidgetTester tester) async {
    final _InMemoryOutboxStore store = _InMemoryOutboxStore();
    final _MockHospitalApiClient api = _MockHospitalApiClient(sessionStore: store);
    api.online = false;

    final _ScriptedSensorBridge sensors = _ScriptedSensorBridge(const <WatchSensorReading>[
      WatchSensorReading(
        heartRate: 76,
        spo2: 98,
        batteryPercent: 85,
        hasHeartRateSensor: true,
        spo2Available: true,
      ),
    ]);

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(
          apiClient: api,
          audioBridge: const _FakeAudio(),
          sensorBridge: sensors,
          appBridge: const _FakeAppBridge(),
          sessionStore: store,
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Tap direct SOS while offline
    await tester.tap(find.byKey(const ValueKey<String>('watch-sos-button')));
    await tester.pumpAndSettle();

    expect(store.sosQueue.length, 1);
    expect(find.text('Mất mạng · Đã lưu SOS chờ gửi'), findsOneWidget);

    // Come back online and tap Vitals sync/flush -> SOS outbox flushes with same clientEventId
    api.online = true;
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();

    await tester.ensureVisible(
      find.byKey(const ValueKey<String>('watch-auto-measure-toggle')),
    );
    await tester.tap(
      find.byKey(const ValueKey<String>('watch-auto-measure-toggle')),
    );
    await tester.pumpAndSettle();

    expect(api.sentSosIds.length, 1);
    expect(store.sosQueue, isEmpty);
  });
}
