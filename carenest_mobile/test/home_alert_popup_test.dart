import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/features/emergency/emergency_alert_popup.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/home/home_screen.dart';

class _MutableFakeEmergencyService extends EmergencyService {
  _MutableFakeEmergencyService(this.incidents);

  List<EmergencyAlertResult> incidents;

  @override
  Future<List<ElderSummary>> fetchMyElders() async {
    return const <ElderSummary>[
      ElderSummary(
        id: 'e0000000-0000-0000-0000-000000000017',
        fullName: 'Bà Bùi Thị Lan',
      ),
    ];
  }

  @override
  Future<List<EmergencyAlertResult>> fetchIncidentHistory(
    String elderId, {
    String? status,
    int size = 30,
  }) async {
    return incidents;
  }
}

void main() {
  testWidgets(
    'Closing top open alert or acknowledging existing open alert does NOT re-trigger EmergencyAlertPopup',
    (WidgetTester tester) async {
      const EmergencyAlertResult alert1 = EmergencyAlertResult(
        id: 'alert-1',
        elderId: 'e0000000-0000-0000-0000-000000000017',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'PROCESSING',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        latestActionTaken: 'VERIFYING',
        description: 'Sự cố 1',
        lastTriggeredAt: '2026-12-16T11:20:00',
      );
      const EmergencyAlertResult alert2New = EmergencyAlertResult(
        id: 'alert-2',
        elderId: 'e0000000-0000-0000-0000-000000000017',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'NEW',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        description: 'Sự cố 2',
        lastTriggeredAt: '2026-12-16T11:10:00',
      );

      final _MutableFakeEmergencyService fakeService =
          _MutableFakeEmergencyService(<EmergencyAlertResult>[alert1, alert2New]);

      await tester.pumpWidget(
        MaterialApp(
          home: HomeScreen(emergencyService: fakeService),
        ),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 300));

      // Initial popup appears for alert1 (+1 other open alert)
      expect(find.byType(EmergencyAlertPopup), findsOneWidget);
      expect(find.text('Sự cố 1'), findsOneWidget);

      // User dismisses popup
      await tester.tap(find.byKey(const ValueKey<String>('alert-popup-dismiss')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 300));
      expect(find.byType(EmergencyAlertPopup), findsNothing);

      // 1) Staff closes alert1 (RESOLVED) -> alert2 becomes the only open alert.
      // Popup MUST NOT re-open for the already-known alert2!
      const EmergencyAlertResult alert1Resolved = EmergencyAlertResult(
        id: 'alert-1',
        elderId: 'e0000000-0000-0000-0000-000000000017',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'RESOLVED',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        latestActionTaken: 'SAFE_CONFIRMED',
        description: 'Sự cố 1',
        lastTriggeredAt: '2026-12-16T11:20:00',
      );
      fakeService.incidents = <EmergencyAlertResult>[alert1Resolved, alert2New];
      await tester.pump(const Duration(seconds: 5));
      await tester.pump(const Duration(milliseconds: 300));
      expect(find.byType(EmergencyAlertPopup), findsNothing);

      // 2) Staff acknowledges alert2 (NEW -> PROCESSING) -> Popup MUST NOT re-open.
      const EmergencyAlertResult alert2Processing = EmergencyAlertResult(
        id: 'alert-2',
        elderId: 'e0000000-0000-0000-0000-000000000017',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'PROCESSING',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        latestActionTaken: 'VERIFYING',
        description: 'Sự cố 2',
        lastTriggeredAt: '2026-12-16T11:10:00',
      );
      fakeService.incidents = <EmergencyAlertResult>[
        alert1Resolved,
        alert2Processing,
      ];
      await tester.pump(const Duration(seconds: 5));
      await tester.pump(const Duration(milliseconds: 300));
      expect(find.byType(EmergencyAlertPopup), findsNothing);

      // 3) Brand-new alert3 arrives -> Popup MUST open for alert3!
      const EmergencyAlertResult alert3New = EmergencyAlertResult(
        id: 'alert-3',
        elderId: 'e0000000-0000-0000-0000-000000000017',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'NEW',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        description: 'Sự cố mới 3',
        lastTriggeredAt: '2026-12-16T11:25:00',
      );
      fakeService.incidents = <EmergencyAlertResult>[
        alert3New,
        alert1Resolved,
        alert2Processing,
      ];
      await tester.pump(const Duration(seconds: 5));
      await tester.pump(const Duration(milliseconds: 300));
      expect(find.byType(EmergencyAlertPopup), findsOneWidget);
      expect(find.text('Sự cố mới 3'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
}
