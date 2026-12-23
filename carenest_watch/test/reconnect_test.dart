import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_app_bridge.dart';
import 'package:carenest_watch/watch_audio_bridge.dart';
import 'package:carenest_watch/watch_home_screen.dart';
import 'package:carenest_watch/watch_login_screen.dart';
import 'package:carenest_watch/watch_sensor_bridge.dart';
import 'package:carenest_watch/watch_server_discovery.dart';
import 'package:carenest_watch/watch_session_store.dart';

class _InMemorySessionStore extends WatchSessionStore {
  WatchStoredSession? saved;
  String? savedServerUrl;
  WatchAutoVitalsConfig savedVitalsConfig = const WatchAutoVitalsConfig();

  @override
  Future<WatchStoredSession?> load() async => saved;

  @override
  Future<void> save(WatchStoredSession session) async {
    saved = session;
  }

  @override
  Future<void> clear() async {
    saved = null;
  }

  @override
  Future<String?> loadServerUrl() async => savedServerUrl;

  @override
  Future<void> saveServerUrl(String serverUrl) async {
    final String trimmed = serverUrl.trim();
    savedServerUrl = trimmed.isEmpty ? null : trimmed;
  }

  @override
  Future<WatchAutoVitalsConfig> loadAutoVitalsConfig() async =>
      savedVitalsConfig;

  @override
  Future<void> saveAutoVitalsConfig(WatchAutoVitalsConfig config) async {
    savedVitalsConfig = config;
  }
}

class _FakeWatchAppBridge extends WatchAppBridge {
  bool keepScreenOn = false;
  int exitCalls = 0;

  @override
  Future<void> setKeepScreenOn(bool enabled) async {
    keepScreenOn = enabled;
  }

  @override
  Future<void> exitApp() async {
    exitCalls++;
  }
}

class _FakeSensorBridge extends WatchSensorBridge {
  int measureCalls = 0;

  @override
  Future<WatchSensorCapabilities?> getCapabilities() async {
    return const WatchSensorCapabilities(
      hasHeartRateSensor: true,
      hasSpo2Sensor: true,
      bodySensorsGranted: true,
      batteryPercent: 92,
    );
  }

  @override
  Future<WatchSensorReading> measureVitals({
    Duration timeout = const Duration(seconds: 10),
  }) async {
    measureCalls++;
    return WatchSensorReading(
      heartRate: 74 + measureCalls,
      spo2: 98,
      batteryPercent: 92,
      hasHeartRateSensor: true,
      spo2Available: true,
    );
  }
}

class _FakeToggleBackendApiClient extends WatchApiClient {
  _FakeToggleBackendApiClient({super.sessionStore});

  bool backendOnline = false;
  int settingsCalls = 0;
  List<Map<String, dynamic>> rejectionsToReturn = const <Map<String, dynamic>>[];
  final List<String> ackedRejectionIds = <String>[];
  WatchLanDiscoveryResult discoveryResult = const WatchLanDiscoveryResult();

  WatchMonitoringConfig monitoringConfigToReturn = const WatchMonitoringConfig();

  @override
  Future<WatchMonitoringConfig> fetchMonitoringConfig() async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return monitoringConfigToReturn;
  }

  @override
  Future<String?> resolveSmartwatchId({bool forceRefresh = false}) async {
    if (!backendOnline) return null;
    return 'watch-fake-1';
  }

  @override
  Future<Map<String, dynamic>?> syncVitalRecord({
    required int heartRate,
    required int spo2,
    int? batteryPercent,
    String? measuredAt,
    String? clientSampleId,
    bool? isRecheck,
  }) async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return <String, dynamic>{'violated': false, 'triageLevel': 'GREEN'};
  }

  @override
  Future<Map<String, dynamic>?> syncVitalBatch({
    required String smartwatchId,
    required List<Map<String, dynamic>> samples,
    int? batteryPercent,
  }) async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return <String, dynamic>{'acceptedCount': samples.length};
  }

  @override
  Future<WatchLanDiscoveryResult> discoverLanServer() async => discoveryResult;

  @override
  String get elderName => 'Nguyễn Văn An';

  @override
  Future<bool> ensurePairedSession() async => true;

  @override
  Future<Map<String, dynamic>> getCompanionSettings() async {
    settingsCalls++;
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return <String, dynamic>{
      'aiSelfPronoun': 'Con',
      'elderHonorific': 'Bác',
      'speechRate': 0.90,
      'volumeLevel': 90,
    };
  }

  @override
  Future<Map<String, dynamic>?> getLatestVitalRecord() async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return <String, dynamic>{'heartRate': 76, 'spo2': 98};
  }

  @override
  Future<List<Map<String, dynamic>>> getDueReminders() async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return const <Map<String, dynamic>>[];
  }

  @override
  Future<List<Map<String, dynamic>>> getCareRequestRejections() async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return rejectionsToReturn;
  }

  @override
  Future<void> acknowledgeCareRequestRejection(
    String id, {
    String? noticeType,
  }) async {
    ackedRejectionIds.add(id);
  }

  @override
  Future<Map<String, dynamic>?> getPendingVerification() async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return null;
  }

  @override
  Future<Map<String, dynamic>?> getActiveVoiceSupport() async {
    if (!backendOnline) {
      throw const WatchApiException(message: 'Backend offline', statusCode: 503);
    }
    return null;
  }
}

class _SilentAudioBridge extends WatchAudioBridge {
  const _SilentAudioBridge([this.spokenLog]);

  final List<String>? spokenLog;

  @override
  Future<String> speak(
    String text, {
    double speechRate = 0.90,
    int volumeLevel = 90,
    String audioBase64 = '',
  }) async {
    spokenLog?.add(text);
    return 'tts';
  }

  @override
  Future<void> playChime(String kind) async {}

  @override
  Future<void> stopAudio() async {}
}

class _RealHttpOverrides extends HttpOverrides {}

void main() {
  test('WatchApiClient restores session, auto-relogins on 401, and reconnects after backend restart',
      () async {
    await HttpOverrides.runWithHttpOverrides(() async {
    final _InMemorySessionStore store = _InMemorySessionStore();
    String validToken = 'token-v1';
    int loginCalls = 0;

    Future<void> handleRequest(HttpRequest req) async {
      final String path = req.uri.path;
      if (path == '/api/v1/auth/watch-login' && req.method == 'POST') {
        loginCalls++;
        final String raw = await utf8.decoder.bind(req).join();
        final Map<String, dynamic> body = jsonDecode(raw) as Map<String, dynamic>;
        req.response.statusCode = 200;
        req.response.headers.contentType = ContentType.json;
        req.response.write(jsonEncode(<String, dynamic>{
          'data': <String, dynamic>{
            'accessToken': validToken,
            'accountId': 'e0000000-0000-0000-0000-000000000001',
            'fullName': 'Nguyễn Văn An',
            'identifier': body['phone'],
          },
        }));
        await req.response.close();
        return;
      }

      if (path == '/api/v1/watch/companion/bootstrap') {
        final String? auth = req.headers.value(HttpHeaders.authorizationHeader);
        if (auth != 'Bearer $validToken') {
          req.response.statusCode = 401;
          req.response.headers.contentType = ContentType.json;
          req.response.write(jsonEncode(<String, dynamic>{'message': 'Unauthorized'}));
          await req.response.close();
          return;
        }
        req.response.statusCode = 200;
        req.response.headers.contentType = ContentType.json;
        req.response.write(jsonEncode(<String, dynamic>{
          'data': <String, dynamic>{
            'aiSelfPronoun': 'Con',
            'elderHonorific': 'Bố',
          },
        }));
        await req.response.close();
        return;
      }

      req.response.statusCode = 404;
      await req.response.close();
    }

    HttpServer server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final int port = server.port;
    server.listen(handleRequest);

    try {
      final WatchApiClient firstClient = WatchApiClient(
        baseUrl: 'http://127.0.0.1:$port/api/v1',
        sessionStore: store,
      );
      await firstClient.loginWithElderPhone('0918800001');
      expect(store.saved?.token, 'token-v1');
      expect(store.saved?.elderPhone, '0918800001');

      // Tắt backend
      await server.close(force: true);

      // Mở lại app đồng hồ khi backend đang tắt -> khôi phục từ store
      final WatchApiClient restoredClient = WatchApiClient(
        baseUrl: 'http://127.0.0.1:$port/api/v1',
        sessionStore: store,
      );
      expect(await restoredClient.restoreSession(), isTrue);
      await expectLater(
        restoredClient.getCompanionSettings(),
        throwsA(isA<SocketException>()),
      );

      // Bật lại backend với token mới (mô phỏng token cũ trả 401)
      validToken = 'token-v2';
      server = await HttpServer.bind(InternetAddress.loopbackIPv4, port);
      server.listen(handleRequest);

      final Map<String, dynamic> settings = await restoredClient.getCompanionSettings();
      expect(settings['elderHonorific'], 'Bố');
      expect(loginCalls, 2);
      expect(store.saved?.token, 'token-v2');
    } finally {
      await server.close(force: true);
    }
    }, _RealHttpOverrides());
  });

  testWidgets('WatchHomeScreen automatically reconnects when backend comes back online',
      (WidgetTester tester) async {
    final _FakeToggleBackendApiClient api = _FakeToggleBackendApiClient();
    api.backendOnline = false;

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(
          apiClient: api,
          audioBridge: const _SilentAudioBridge(),
        ),
      ),
    );
    await tester.pump();
    await tester.pump();

    expect(find.text('Chưa kết nối Backend'), findsOneWidget);

    // Bật backend trở lại -> chu kỳ polling 3s tự khôi phục trạng thái và re-bootstrap
    api.backendOnline = true;
    await tester.pump(const Duration(seconds: 3));
    await tester.pump();
    await tester.pump();

    expect(find.text('Chạm hoặc giữ ♥ để nói'), findsOneWidget);
    expect(api.settingsCalls, greaterThanOrEqualTo(2));
  });

  testWidgets('WatchLoginScreen automatically restores saved session into WatchHomeScreen',
      (WidgetTester tester) async {
    final _InMemorySessionStore store = _InMemorySessionStore();
    store.saved = const WatchStoredSession(
      token: 'saved-token',
      elderId: 'e0000000-0000-0000-0000-000000000001',
      elderName: 'Nguyễn Văn An',
      elderPhone: '0918800001',
    );
    final WatchApiClient api = WatchApiClient(
      baseUrl: 'http://127.0.0.1:1/api/v1',
      sessionStore: store,
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchLoginScreen(apiClient: api),
      ),
    );
    await tester.pump();
    await tester.pump();

    expect(find.byKey(const ValueKey<String>('watch-heart-button')), findsOneWidget);
  });

  test('WatchApiClient.normalizeBaseUrl formats IP, port, and tunnel domains cleanly', () {
    expect(
      WatchApiClient.normalizeBaseUrl('192.168.43.5'),
      'http://192.168.43.5:8080/api/v1',
    );
    expect(
      WatchApiClient.normalizeBaseUrl('172.20.10.2:8080'),
      'http://172.20.10.2:8080/api/v1',
    );
    expect(
      WatchApiClient.normalizeBaseUrl('demo-abc.trycloudflare.com/'),
      'https://demo-abc.trycloudflare.com/api/v1',
    );
    expect(
      WatchApiClient.normalizeBaseUrl('https://api.carenest.vn/api/v1/'),
      'https://api.carenest.vn/api/v1',
    );
    expect(
      () => WatchApiClient.normalizeBaseUrl('http://'),
      throwsA(isA<WatchApiException>()),
    );
  });

  test('WatchApiClient persists custom serverUrl and keeps it after logout', () async {
    final _InMemorySessionStore store = _InMemorySessionStore();
    final WatchApiClient first = WatchApiClient(sessionStore: store);

    final String savedUrl = await first.updateServerUrl('192.168.43.12');
    expect(savedUrl, 'http://192.168.43.12:8080/api/v1');
    expect(store.savedServerUrl, 'http://192.168.43.12:8080/api/v1');

    await first.logout();
    expect(store.savedServerUrl, 'http://192.168.43.12:8080/api/v1');

    final WatchApiClient reopened = WatchApiClient(sessionStore: store);
    final bool hasSession = await reopened.restoreSession();
    expect(hasSession, isFalse);
    expect(reopened.baseUrl, 'http://192.168.43.12:8080/api/v1');
  });

  testWidgets('WatchLoginScreen allows changing server URL on 192x192 round watch without overflow',
      (WidgetTester tester) async {
    tester.view.physicalSize = const Size(192, 192);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final _InMemorySessionStore store = _InMemorySessionStore();
    final WatchApiClient api = WatchApiClient(sessionStore: store);

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchLoginScreen(apiClient: api),
      ),
    );
    await tester.pumpAndSettle();

    await tester.ensureVisible(
      find.byKey(const ValueKey<String>('watch-server-config-button')),
    );
    await tester.tap(
      find.byKey(const ValueKey<String>('watch-server-config-button')),
    );
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byKey(const ValueKey<String>('watch-server-url-input')),
      '192.168.43.5',
    );
    await tester.tap(
      find.byKey(const ValueKey<String>('watch-server-url-save')),
    );
    await tester.pumpAndSettle();

    expect(api.baseUrl, 'http://192.168.43.5:8080/api/v1');
    expect(store.savedServerUrl, 'http://192.168.43.5:8080/api/v1');
    expect(find.text('192.168.43.5:8080'), findsOneWidget);
  });

  testWidgets('WatchHomeScreen lets disconnected user update server URL and reconnects',
      (WidgetTester tester) async {
    final _InMemorySessionStore store = _InMemorySessionStore();
    final _FakeToggleBackendApiClient api =
        _FakeToggleBackendApiClient(sessionStore: store);
    api.backendOnline = false;

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(
          apiClient: api,
          audioBridge: const _SilentAudioBridge(),
        ),
      ),
    );
    await tester.pump();
    await tester.pump();

    expect(find.text('Chưa kết nối Backend'), findsOneWidget);

    await tester.tap(
      find.byKey(const ValueKey<String>('watch-status-server-trigger')),
    );
    await tester.pumpAndSettle();

    api.backendOnline = true;
    await tester.enterText(
      find.byKey(const ValueKey<String>('watch-server-url-input')),
      '192.168.43.9',
    );
    await tester.tap(
      find.byKey(const ValueKey<String>('watch-server-url-save')),
    );
    await tester.pumpAndSettle();
    await tester.pump();

    expect(api.baseUrl, 'http://192.168.43.9:8080/api/v1');
    expect(store.savedServerUrl, 'http://192.168.43.9:8080/api/v1');
    expect(api.settingsCalls, greaterThanOrEqualTo(2));
    expect(find.text('Chạm hoặc giữ ♥ để nói'), findsOneWidget);
  });

  testWidgets('WatchHomeScreen speaks and displays STAFF_BUSY_REBOOK AI notice on expired booking',
      (WidgetTester tester) async {
    final List<String> spoken = <String>[];
    final _FakeToggleBackendApiClient api = _FakeToggleBackendApiClient();
    api.backendOnline = true;
    api.rejectionsToReturn = <Map<String, dynamic>>[
      <String, dynamic>{
        'id': 'req-expired-1',
        'serviceName': 'Hỗ trợ ăn uống',
        'noticeType': 'STAFF_BUSY_REBOOK',
        'title': 'Thông báo lịch chăm sóc',
        'reason': 'Nhân viên bên CareNest đang bận, mẹ hãy đặt lại vào ngày mai với ạ.',
        'voicePromptText':
            'Dạ mẹ ơi, nhân viên bên CareNest đang bận nên chưa kịp sắp xếp lịch Hỗ trợ ăn uống, mẹ hãy đặt lại vào ngày mai với con nhé ạ.',
        'audioBase64': '',
      },
    ];

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(
          apiClient: api,
          audioBridge: _SilentAudioBridge(spoken),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('TRỢ LÝ CARENEST'), findsOneWidget);
    expect(find.text('Thông báo lịch chăm sóc'), findsOneWidget);
    expect(
      spoken.any((s) => s.contains('nhân viên bên CareNest đang bận') && s.contains('ngày mai')),
      isTrue,
    );

    await tester.tap(
      find.byKey(const ValueKey<String>('watch-reminder-dismiss-button')),
    );
    await tester.pumpAndSettle();

    expect(api.ackedRejectionIds, <String>['req-expired-1']);
  });

  testWidgets('WatchHomeScreen speaks CAREGIVER_ASSIGNED notice even while BOOKING_PAID overlay is open',
      (WidgetTester tester) async {
    final List<String> spoken = <String>[];
    final _FakeToggleBackendApiClient api = _FakeToggleBackendApiClient();
    api.backendOnline = true;
    api.rejectionsToReturn = <Map<String, dynamic>>[
      <String, dynamic>{
        'id': 'req-flow-1',
        'serviceName': 'Dọn dẹp nhà cửa',
        'noticeType': 'BOOKING_PAID',
        'title': 'Đã thanh toán dịch vụ',
        'reason': 'Đã thanh toán.',
        'voicePromptText': 'Dạ mẹ ơi, gia đình đã thanh toán lịch Dọn dẹp nhà cửa rồi ạ.',
        'audioBase64': '',
      },
    ];

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(
          apiClient: api,
          audioBridge: _SilentAudioBridge(spoken),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('ĐÃ THANH TOÁN'), findsOneWidget);
    expect(spoken.any((s) => s.contains('đã thanh toán')), isTrue);

    // Caregiver accepts before elder dismisses BOOKING_PAID card
    api.rejectionsToReturn = <Map<String, dynamic>>[
      <String, dynamic>{
        'id': 'req-flow-1',
        'serviceName': 'Dọn dẹp nhà cửa',
        'noticeType': 'CAREGIVER_ASSIGNED',
        'title': 'Trợ lý AI báo đã có người nhận ca',
        'reason': 'Nhân viên Chị Hoa đã nhận lịch.',
        'voicePromptText': 'Dạ mẹ ơi, cô Chị Hoa đã nhận lịch Dọn dẹp nhà cửa rồi ạ.',
        'audioBase64': '',
      },
    ];

    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();

    expect(find.text('ĐÃ CÓ NHÂN VIÊN'), findsOneWidget);
    expect(spoken.any((s) => s.contains('Chị Hoa đã nhận lịch')), isTrue);
  });

  test('discoverCareNestWatchBackend verifies /auth/ping on local server', () async {
    await HttpOverrides.runWithHttpOverrides(() async {
      final HttpServer server =
          await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
      server.listen((HttpRequest req) async {
        if (req.uri.path == '/api/v1/auth/ping') {
          req.response.statusCode = 200;
          req.response.headers.contentType = ContentType.json;
          req.response.write(jsonEncode(<String, dynamic>{
            'data': <String, dynamic>{'service': 'carenest-backend', 'status': 'UP'},
          }));
        } else {
          req.response.statusCode = 404;
        }
        await req.response.close();
      });

      try {
        final String target = 'http://127.0.0.1:${server.port}/api/v1';
        final WatchLanDiscoveryResult res = await discoverCareNestWatchBackend(
          port: server.port,
          currentBaseUrl: target,
        );
        expect(res.found, isTrue);
        expect(res.foundUrl, target);
      } finally {
        await server.close(force: true);
      }
    }, _RealHttpOverrides());
  });

  testWidgets('WatchServerConfigDialog Discover IP button finds and saves server URL',
      (WidgetTester tester) async {
    final _InMemorySessionStore store = _InMemorySessionStore();
    final _FakeToggleBackendApiClient api =
        _FakeToggleBackendApiClient(sessionStore: store);
    api.discoveryResult = const WatchLanDiscoveryResult(
      foundUrl: 'http://192.168.1.88:8080/api/v1',
      watchIps: <String>['192.168.1.45'],
      scannedSubnets: <String>['192.168.1.x'],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchLoginScreen(apiClient: api),
      ),
    );
    await tester.pumpAndSettle();

    await tester.ensureVisible(
      find.byKey(const ValueKey<String>('watch-server-config-button')),
    );
    await tester.tap(
      find.byKey(const ValueKey<String>('watch-server-config-button')),
    );
    await tester.pumpAndSettle();

    await tester.tap(
      find.byKey(const ValueKey<String>('watch-server-url-discover')),
    );
    await tester.pumpAndSettle();

    expect(find.textContaining('Tìm thấy: 192.168.1.88:8080'), findsOneWidget);

    await tester.tap(
      find.byKey(const ValueKey<String>('watch-server-url-save')),
    );
    await tester.pumpAndSettle();

    expect(api.baseUrl, 'http://192.168.1.88:8080/api/v1');
    expect(store.savedServerUrl, 'http://192.168.1.88:8080/api/v1');
  });

  testWidgets('Watch allows screen sleep, blocks system back, and requires confirmation to exit',
      (WidgetTester tester) async {
    final _FakeToggleBackendApiClient api = _FakeToggleBackendApiClient();
    api.backendOnline = true;
    final _FakeWatchAppBridge appBridge = _FakeWatchAppBridge();

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(
          apiClient: api,
          audioBridge: const _SilentAudioBridge(),
          appBridge: appBridge,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(appBridge.keepScreenOn, isFalse);
    expect(appBridge.exitCalls, 0);

    // System back at page 0 must not exit
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(appBridge.exitCalls, 0);

    // Move to page 2 (Vitals) and tap Exit -> must require explicit confirmation
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();

    await tester.ensureVisible(
      find.byKey(const ValueKey<String>('watch-exit-app-button')),
    );
    await tester.tap(find.byKey(const ValueKey<String>('watch-exit-app-button')));
    await tester.pumpAndSettle();
    expect(appBridge.exitCalls, 0);

    await tester.tap(
      find.byKey(const ValueKey<String>('watch-confirm-exit-app')),
    );
    await tester.pumpAndSettle();
    expect(appBridge.exitCalls, 1);
  });

  testWidgets('Watch loads server monitoring schedule and shows configured milestones on Vitals face',
      (WidgetTester tester) async {
    final _InMemorySessionStore store = _InMemorySessionStore();
    final _FakeToggleBackendApiClient api =
        _FakeToggleBackendApiClient(sessionStore: store);
    api.backendOnline = true;
    final _FakeSensorBridge sensors = _FakeSensorBridge();

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(
          apiClient: api,
          audioBridge: const _SilentAudioBridge(),
          sensorBridge: sensors,
          sessionStore: store,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(sensors.measureCalls, greaterThanOrEqualTo(1));

    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey<String>('watch-auto-measure-toggle')), findsOneWidget);
    expect(find.textContaining('Mốc:'), findsOneWidget);
  });
}
