import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/features/watch/companion_settings_screen.dart';
import 'package:carenest_mobile/features/watch/watch_audio_player.dart';
import 'package:carenest_mobile/features/watch/watch_service.dart';

class _FakeWatchVoiceSpeaker extends WatchVoiceSpeaker {
  final List<String> spoken = <String>[];

  @override
  Future<void> speak(
    String text, {
    double speechRate = 0.90,
    int volumeLevel = 85,
  }) async {
    spoken.add(text);
  }

  @override
  Future<void> stop() async {}
}

class _FakeWatchCompanionService extends WatchCompanionService {
  Map<String, dynamic>? savedPayload;

  @override
  String get activeElderName => 'Nguyễn Văn An';

  @override
  Future<Map<String, dynamic>> getCompanionOptions({String? elderId}) async {
    return <String, dynamic>{
      'voices': <Map<String, dynamic>>[
        <String, dynamic>{
          'id': '50000000-0000-0000-0000-000000000001',
          'displayName': 'Mai Linh (Nữ Miền Bắc - Ấm áp)',
        },
        <String, dynamic>{
          'id': '50000000-0000-0000-0000-000000000002',
          'displayName': 'Thảo Vy (Nữ Miền Nam - Ngọt ngào)',
        },
      ],
    };
  }

  @override
  Future<Map<String, dynamic>> getCompanionSettings({String? elderId}) async {
    return <String, dynamic>{
      'promptTemplateId': '40000000-0000-0000-0000-000000000001',
      'voiceProfileId': '50000000-0000-0000-0000-000000000001',
      'companionName': 'An Nhiên',
      'elderHonorific': 'Bố',
      'aiSelfPronoun': 'Con',
      'speechRate': 0.90,
      'volumeLevel': 85,
      'micSensitivity': 'HIGH',
      'wakeWordEnabled': true,
      'customFamilyInstructions': 'Nhắc uống thuốc 8h sáng',
      'autoEscalateDistress': true,
    };
  }

  @override
  Future<Map<String, dynamic>> updateCompanionSettings({
    String? elderId,
    required Map<String, dynamic> payload,
  }) async {
    savedPayload = payload;
    return payload;
  }

  @override
  Future<Map<String, dynamic>> previewVoice({String? elderId}) async {
    return <String, dynamic>{
      'greetingText': 'Con chào Bố, hôm nay Bố thấy trong người thế nào ạ?',
      'audioBase64': '',
    };
  }
}

void main() {
  testWidgets('UC-21 CompanionSettingsScreen loads, previews voice, and saves payload', (
    WidgetTester tester,
  ) async {
    final _FakeWatchCompanionService fake = _FakeWatchCompanionService();
    final _FakeWatchVoiceSpeaker speaker = _FakeWatchVoiceSpeaker();

    await tester.pumpWidget(
      MaterialApp(home: CompanionSettingsScreen(service: fake, speaker: speaker)),
    );
    await tester.pumpAndSettle();

    expect(find.text('Hồ sơ theo dõi: Nguyễn Văn An'), findsOneWidget);
    expect(find.text('Nhắc uống thuốc 8h sáng'), findsOneWidget);

    final Finder listScrollable = find.byType(Scrollable).first;
    final Finder previewBtn = find.text('Nghe thử câu chào');
    await tester.scrollUntilVisible(
      previewBtn,
      200,
      scrollable: listScrollable,
    );
    await tester.tap(previewBtn);
    await tester.pumpAndSettle();
    expect(find.textContaining('Con chào Bố'), findsOneWidget);
    expect(speaker.spoken.any((String s) => s.contains('Con chào Bố')), isTrue);

    final Finder saveBtn = find.text('Lưu cấu hình & Đồng bộ Đồng hồ');
    await tester.scrollUntilVisible(
      saveBtn,
      200,
      scrollable: listScrollable,
    );
    await tester.tap(saveBtn);
    await tester.pumpAndSettle();

    expect(fake.savedPayload, isNotNull);
    expect(fake.savedPayload!['companionName'], 'An Nhiên');
    expect(fake.savedPayload!['volumeLevel'], 85);
    expect(fake.savedPayload!['micSensitivity'], 'HIGH');
  });
}
