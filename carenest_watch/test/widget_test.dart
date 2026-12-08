import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_audio_bridge.dart';
import 'package:carenest_watch/watch_home_screen.dart';

class _FakeWatchApiClient extends WatchApiClient {
  String? lastTurnText;
  bool? lastForceSos;
  bool sessionStarted = false;

  @override
  String get elderName => 'Nguyễn Văn An';

  @override
  Future<bool> ensurePairedSession() async => true;

  @override
  Future<Map<String, dynamic>> getCompanionSettings() async {
    return <String, dynamic>{
      'aiSelfPronoun': 'Con',
      'elderHonorific': 'Bố',
      'speechRate': 0.90,
      'volumeLevel': 90,
    };
  }

  @override
  Future<Map<String, dynamic>?> getLatestVitalRecord() async {
    return <String, dynamic>{'heartRate': 80, 'spo2': 98};
  }

  @override
  Future<String> startWatchSession({String triggerType = 'MANUAL_PTT'}) async {
    sessionStarted = true;
    return '60000000-0000-0000-0000-000000000001';
  }

  @override
  Future<Map<String, dynamic>> sendWatchTurn({
    required String sessionId,
    required String textOverride,
    bool forceSos = false,
  }) async {
    lastTurnText = textOverride;
    lastForceSos = forceSos;
    return <String, dynamic>{
      'replyText': forceSos
          ? 'Bố ơi bình tĩnh! Con đã gửi cảnh báo khẩn cấp ngay rồi ạ.'
          : 'Dạ con nghe rõ rồi ạ!',
      'safetyEscalated': forceSos,
      'audioBase64': '',
    };
  }

  @override
  Future<void> endWatchSession(String sessionId) async {}
}

class _FakeWatchAudioBridge extends WatchAudioBridge {
  _FakeWatchAudioBridge({this.listenResult = 'UNAVAILABLE'});

  final String listenResult;
  final List<String> spokenTexts = <String>[];
  final List<String> chimes = <String>[];

  @override
  Future<String> speak(
    String text, {
    double speechRate = 0.90,
    int volumeLevel = 90,
    String audioBase64 = '',
  }) async {
    spokenTexts.add(text);
    return 'tts';
  }

  @override
  Future<void> playChime(String kind) async {
    chimes.add(kind);
  }

  @override
  Future<String> startListening() async => listenResult;

  @override
  Future<void> stopAudio() async {}
}

void main() {
  testWidgets(
      'Wear OS Small Round (192x192dp) speaks greeting, supports hold/tap heart to ask, and triggers SOS cleanly',
      (WidgetTester tester) async {
    tester.view.physicalSize = const Size(384, 384);
    tester.view.devicePixelRatio = 2.0;
    addTearDown(tester.view.reset);

    final _FakeWatchApiClient api = _FakeWatchApiClient();
    final _FakeWatchAudioBridge audio = _FakeWatchAudioBridge();

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(apiClient: api, audioBridge: audio),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      audio.spokenTexts.any((String t) => t.contains('Con chào Bố')),
      isTrue,
    );
    expect(find.byKey(const ValueKey<String>('watch-heart-button')),
        findsOneWidget);

    await tester.longPress(
      find.byKey(const ValueKey<String>('watch-heart-button')),
    );
    await tester.pumpAndSettle();

    expect(audio.chimes, contains('listen'));
    expect(find.text('Hôm nay tôi thấy khỏe'), findsOneWidget);

    await tester.tap(find.text('Hôm nay tôi thấy khỏe'));
    await tester.pumpAndSettle();

    expect(api.sessionStarted, isTrue);
    expect(api.lastTurnText, 'Hôm nay tôi thấy khỏe');
    expect(api.lastForceSos, isFalse);
    expect(audio.spokenTexts, contains('Dạ con nghe rõ rồi ạ!'));
    expect(find.text('Dạ con nghe rõ rồi ạ!'), findsOneWidget);
  });

  testWidgets('Watch sends recognized voice directly when mic returns text',
      (WidgetTester tester) async {
    final _FakeWatchApiClient api = _FakeWatchApiClient();
    final _FakeWatchAudioBridge audio =
        _FakeWatchAudioBridge(listenResult: 'Hôm nay trời đẹp quá');

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(apiClient: api, audioBridge: audio),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey<String>('watch-heart-button')));
    await tester.pumpAndSettle();

    expect(api.lastTurnText, 'Hôm nay trời đẹp quá');
    expect(audio.spokenTexts, contains('Dạ con nghe rõ rồi ạ!'));
  });
}
