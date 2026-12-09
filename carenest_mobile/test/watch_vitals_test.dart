import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/watch/watch_vital_service.dart';
import 'package:carenest_mobile/features/watch/watch_vitals_face.dart';

class _FakeVitalApiClient extends ApiClient {
  _FakeVitalApiClient() : super(baseUrl: 'http://fake.local/api/v1');

  int syncCalls = 0;
  String? lastSyncPath;
  Map<String, dynamic>? lastSyncBody;
  bool shouldFailSync = false;

  @override
  Future<Map<String, dynamic>> get(String path) async {
    if (path.startsWith('/smartwatches')) {
      return <String, dynamic>{
        'items': <Map<String, dynamic>>[
          <String, dynamic>{
            'id': '10000000-0000-0000-0000-000000000001',
            'serialNumber': 'WATCH-AI-HN-001',
            'minHeartRateSetup': 50,
            'maxHeartRateSetup': 105,
            'minSpo2Setup': 95,
            'isConnected': true,
          },
        ],
      };
    }
    if (path.startsWith('/vital-records')) {
      return <String, dynamic>{
        'items': <Map<String, dynamic>>[
          <String, dynamic>{
            'heartRate': 76,
            'spo2': 97,
            'isViolated': false,
            'measuredAt': '2026-12-09T10:00:00',
          },
        ],
      };
    }
    return <String, dynamic>{};
  }

  @override
  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) async {
    syncCalls++;
    lastSyncPath = path;
    lastSyncBody = body;
    if (shouldFailSync) {
      throw const ApiException(
        statusCode: 503,
        message: 'Service Unavailable',
      );
    }
    final int hr = (body?['heartRate'] as int?) ?? 76;
    final int sp = (body?['spo2'] as int?) ?? 97;
    final bool violated = hr < 50 || hr > 105 || sp < 95;
    return <String, dynamic>{
      'isViolated': violated,
      'alertTriggered': violated,
      'emergencyAlertId': violated ? 'alert-vital-001' : null,
    };
  }
}

void main() {
  testWidgets(
    'WatchVitalsFace matches Figma layout on Large Round (454x454) & Small Round (384x384)',
    (WidgetTester tester) async {
      final _FakeVitalApiClient fakeApi = _FakeVitalApiClient();
      final WatchVitalController controller =
          WatchVitalController(apiClient: fakeApi);
      addTearDown(controller.dispose);
      await controller.loadForElder('e0000000-0000-0000-0000-000000000001');

      bool sosTapped = false;
      for (final Size physical in const <Size>[
        Size(454, 454),
        Size(384, 384),
      ]) {
        tester.view.physicalSize = physical;
        tester.view.devicePixelRatio = 2.0;
        addTearDown(tester.view.reset);

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: WatchVitalsFace(
                controller: controller,
                diameter: physical.width / 2.0,
                onOpenSyncControls: () {},
                onTriggerSos: () => sosTapped = true,
              ),
            ),
          ),
        );
        await tester.pump();

        expect(find.text('Chỉ số của bà'), findsOneWidget);
        expect(find.text('Nhịp tim'), findsOneWidget);
        expect(find.text('76'), findsOneWidget);
        expect(find.text('SpO2'), findsOneWidget);
        expect(find.text('97%'), findsOneWidget);
        expect(find.text('Nói "Tôi khó chịu"'), findsOneWidget);
        expect(find.text('Báo khó chịu'), findsOneWidget);
        expect(tester.takeException(), isNull);
      }

      await tester.tap(find.text('Báo khó chịu'));
      await tester.pump();
      expect(sosTapped, isTrue);

      // Threshold violation triggers non-blocking prompt overlay
      controller.applyPreset(nextHr: 128, nextSpo2: 91);
      expect(await controller.syncNow(), isTrue);
      await tester.pump();
      expect(find.text('Cảnh báo vượt ngưỡng'), findsOneWidget);

      await tester.tap(find.text('Tôi ổn'));
      await tester.pump();
      expect(find.text('Cảnh báo vượt ngưỡng'), findsNothing);
    },
  );

  testWidgets(
    'WatchVitalSyncFace displays simulated marker, presets, and history cleanly',
    (WidgetTester tester) async {
      final _FakeVitalApiClient fakeApi = _FakeVitalApiClient();
      final WatchVitalController controller =
          WatchVitalController(apiClient: fakeApi);
      addTearDown(controller.dispose);
      await controller.loadForElder('e0000000-0000-0000-0000-000000000001');

      tester.view.physicalSize = const Size(384, 384);
      tester.view.devicePixelRatio = 2.0;
      addTearDown(tester.view.reset);

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: WatchVitalSyncFace(
              controller: controller,
              diameter: 192,
              onRefreshWatch: () {},
            ),
          ),
        ),
      );
      await tester.pump();

      expect(find.text('Đồng bộ Sinh tồn'), findsOneWidget);
      expect(find.text('Dữ liệu mô phỏng'), findsOneWidget);
      expect(find.text('Pin 100%'), findsOneWidget);
      expect(find.text('Sync ngay'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  test(
    'WatchVitalController syncs with Backend, rejects invalid values, and queues offline',
    () async {
      final _FakeVitalApiClient fakeApi = _FakeVitalApiClient();
      int violationCallbacks = 0;
      final WatchVitalController controller = WatchVitalController(
        apiClient: fakeApi,
        onViolationAlertCreated: () => violationCallbacks++,
      );
      addTearDown(controller.dispose);

      await controller.loadForElder('e0000000-0000-0000-0000-000000000001');
      expect(controller.smartwatchId, '10000000-0000-0000-0000-000000000001');
      expect(controller.minHeartRate, 50);
      expect(controller.maxHeartRate, 105);
      expect(controller.minSpo2, 95);
      expect(controller.history.length, 1);

      // Normal sync
      controller.applyPreset(nextHr: 80, nextSpo2: 98);
      expect(await controller.syncNow(), isTrue);
      expect(fakeApi.lastSyncPath, '/vital-records/sync');
      expect(fakeApi.lastSyncBody?['batteryPercent'], 100);
      expect(violationCallbacks, 0);

      // Violation triggers alert & prompt
      controller.applyPreset(nextHr: 128, nextSpo2: 91);
      expect(await controller.syncNow(), isTrue);
      expect(violationCallbacks, 1);
      expect(controller.lastAlertId, 'alert-vital-001');
      expect(controller.pendingViolationPrompt, isTrue);

      // Invalid readings rejected before API call
      final int callsBeforeInvalid = fakeApi.syncCalls;
      controller.applyPreset(nextHr: 350, nextSpo2: 105);
      expect(await controller.syncNow(), isFalse);
      expect(fakeApi.syncCalls, callsBeforeInvalid);
      expect(controller.pendingQueueCount, 0);

      // Offline queues reading & reconnect flushes
      controller.applyPreset(nextHr: 85, nextSpo2: 97);
      controller.toggleConnection();
      expect(controller.isConnected, isFalse);
      expect(await controller.syncNow(), isFalse);
      expect(controller.pendingQueueCount, 1);

      controller.toggleConnection();
      await Future<void>.delayed(const Duration(milliseconds: 30));
      expect(controller.isConnected, isTrue);
      expect(controller.pendingQueueCount, 0);
      expect(controller.history.first.heartRate, 85);
    },
  );
}
