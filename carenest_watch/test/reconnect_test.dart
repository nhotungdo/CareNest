import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_audio_bridge.dart';
import 'package:carenest_watch/watch_home_screen.dart';
import 'package:carenest_watch/watch_login_screen.dart';
import 'package:carenest_watch/watch_session_store.dart';

class _InMemorySessionStore extends WatchSessionStore {
  WatchStoredSession? saved;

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
}

class _FakeToggleBackendApiClient extends WatchApiClient {
  bool backendOnline = false;
  int settingsCalls = 0;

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
    return const <Map<String, dynamic>>[];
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
  const _SilentAudioBridge();

  @override
  Future<String> speak(
    String text, {
    double speechRate = 0.90,
    int volumeLevel = 90,
    String audioBase64 = '',
  }) async =>
      'tts';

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
}
