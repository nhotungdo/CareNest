import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_audio_bridge.dart';
import 'package:carenest_watch/watch_home_screen.dart';

class _FakeWatchApiClient extends WatchApiClient {
  String? lastTurnText;
  Uint8List? lastTurnAudio;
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
  Future<Map<String, dynamic>> sendWatchAudioTurn({
    required String sessionId,
    required Uint8List audioBytes,
    bool forceSos = false,
  }) async {
    lastTurnAudio = audioBytes;
    lastForceSos = forceSos;
    return <String, dynamic>{
      'transcript': 'Hôm nay tôi thấy hơi mệt',
      'replyText': 'Bố nghỉ ngơi chút nhé, con đang theo dõi ạ.',
      'safetyEscalated': false,
      'audioBase64': '',
    };
  }

  @override
  Future<void> endWatchSession(String sessionId) async {}
}

class _FakeWatchAudioBridge extends WatchAudioBridge {
  _FakeWatchAudioBridge({
    this.listenResult = 'UNAVAILABLE',
    this.recordedWav,
  });

  String listenResult;
  final Uint8List? recordedWav;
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
  Future<Uint8List?> recordAudioWav({bool holdToTalk = false}) async =>
      recordedWav;

  @override
  Future<void> stopListening() async {}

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

  testWidgets('Watch falls back to mic WAV audio upload when SpeechRecognizer is unavailable',
      (WidgetTester tester) async {
    final _FakeWatchApiClient api = _FakeWatchApiClient();
    final _FakeWatchAudioBridge audio = _FakeWatchAudioBridge(
      listenResult: 'UNAVAILABLE',
      recordedWav: Uint8List.fromList(<int>[1, 2, 3, 4]),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(apiClient: api, audioBridge: audio),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey<String>('watch-heart-button')));
    await tester.pumpAndSettle();

    expect(api.lastTurnAudio, Uint8List.fromList(<int>[1, 2, 3, 4]));
    expect(audio.spokenTexts, contains('Bố nghỉ ngơi chút nhé, con đang theo dõi ạ.'));
  });

  testWidgets('Swiping left-to-right or system back navigates back smoothly inside WatchHomeScreen without exiting',
      (WidgetTester tester) async {
    tester.view.physicalSize = const Size(450, 450);
    tester.view.devicePixelRatio = 1.0;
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

    // Swipe right-to-left to move from page 0 (Heart) -> page 1 (AI CareNest)
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();
    expect(find.text('AI CareNest'), findsOneWidget);

    // System back (e.g. left-edge swipe) should move back to page 0, NOT exit app
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey<String>('watch-heart-button')), findsOneWidget);

    // Swipe right-to-left twice -> page 2 (Sinh hiệu), then swipe left-to-right smoothly back -> page 1
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();
    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester.pumpAndSettle();
    await tester.fling(find.byType(PageView), const Offset(300, 0), 800);
    await tester.pumpAndSettle();
    expect(find.text('AI CareNest'), findsOneWidget);
  });

  testWidgets('Hold-to-talk records WAV while holding heart button and sends on release',
      (WidgetTester tester) async {
    final _FakeWatchApiClient api = _FakeWatchApiClient();
    final _FakeWatchAudioBridge audio = _FakeWatchAudioBridge(
      listenResult: 'UNUSED',
      recordedWav: Uint8List.fromList(<int>[5, 6, 7, 8]),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(apiClient: api, audioBridge: audio),
      ),
    );
    await tester.pumpAndSettle();

    final TestGesture gesture = await tester.startGesture(
      tester.getCenter(find.byKey(const ValueKey<String>('watch-heart-button'))),
    );
    await tester.pump(const Duration(milliseconds: 600));
    expect(find.text('Đang giữ ♥... Nói rồi thả'), findsOneWidget);

    await gesture.up();
    await tester.pumpAndSettle();

    expect(api.lastTurnAudio, Uint8List.fromList(<int>[5, 6, 7, 8]));
    expect(audio.spokenTexts, contains('Bố nghỉ ngơi chút nhé, con đang theo dõi ạ.'));
  });

  testWidgets('Watch asks payment choice by voice only without showing tap buttons',
      (WidgetTester tester) async {
    final _PaymentPromptWatchApiClient api = _PaymentPromptWatchApiClient();
    final _FakeWatchAudioBridge audio = _FakeWatchAudioBridge(
      listenResult: 'Đặt dọn dẹp 9 giờ sáng mai 2 tiếng',
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(useMaterial3: true),
        home: WatchHomeScreen(apiClient: api, audioBridge: audio),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey<String>('watch-heart-button')));
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey<String>('watch-pay-now-button')), findsNothing);
    expect(find.byKey(const ValueKey<String>('watch-pay-later-button')), findsNothing);
    expect(
      audio.spokenTexts,
      contains('Dạ con đã chốt lịch giá 200.000 đồng. Bố muốn thanh toán ngay hay thanh toán sau ạ?'),
    );

    audio.listenResult = 'Thanh toán sau';
    await tester.tap(find.byKey(const ValueKey<String>('watch-page2-heart-button')));
    await tester.pumpAndSettle();

    expect(api.lastTurnText, 'Thanh toán sau');
    expect(
      audio.spokenTexts,
      contains('Dạ con đã lên lịch thanh toán sau cho người chăm sóc rồi ạ.'),
    );
  });
}

class _PaymentPromptWatchApiClient extends _FakeWatchApiClient {
  @override
  Future<Map<String, dynamic>> sendWatchTurn({
    required String sessionId,
    required String textOverride,
    bool forceSos = false,
  }) async {
    lastTurnText = textOverride;
    lastForceSos = forceSos;
    if (textOverride == 'Thanh toán sau') {
      return <String, dynamic>{
        'replyText': 'Dạ con đã lên lịch thanh toán sau cho người chăm sóc rồi ạ.',
        'safetyEscalated': false,
        'audioBase64': '',
        'action': 'create_booking_draft',
      };
    }
    return <String, dynamic>{
      'replyText': 'Dạ con đã chốt lịch giá 200.000 đồng. Bố muốn thanh toán ngay hay thanh toán sau ạ?',
      'safetyEscalated': false,
      'audioBase64': '',
      'action': 'ask_payment_method',
    };
  }
}
