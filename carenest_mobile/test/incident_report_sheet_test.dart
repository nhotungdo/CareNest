import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/emergency/incident_report_screen.dart';

class _StubIncidentService extends EmergencyService {
  _StubIncidentService(this._detailJson);

  final Map<String, dynamic> _detailJson;

  @override
  Future<IncidentReportDetail> fetchIncidentDetail(String alertId) async {
    return IncidentReportDetail.fromJson(_detailJson);
  }
}

void main() {
  Future<void> openSheet(
    WidgetTester tester, {
    required EmergencyAlertResult initialAlert,
    required Map<String, dynamic> detailJson,
  }) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Builder(
            builder: (BuildContext ctx) => ElevatedButton(
              onPressed: () => showIncidentDetailSheet(
                ctx,
                alert: initialAlert,
                service: _StubIncidentService(detailJson),
              ),
              child: const Text('Mở báo cáo'),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('Mở báo cáo'));
    await tester.pumpAndSettle();
  }

  testWidgets(
    'Unclosed alert does NOT show hardcoded "Bác đã phản hồi trên đồng hồ"',
    (WidgetTester tester) async {
      const EmergencyAlertResult initial = EmergencyAlertResult(
        id: 'alert-open-1',
        elderId: 'elder-1',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'PROCESSING',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        acknowledgedByStaffName: 'Trần Minh Trực',
      );
      await openSheet(
        tester,
        initialAlert: initial,
        detailJson: <String, dynamic>{
          'id': 'alert-open-1',
          'triggerSource': 'WATCH_SOS',
          'severity': 'CRITICAL',
          'alertStatus': 'PROCESSING',
          'watchVoiceAsked': false,
          'elderRespondedOnWatch': false,
          'acknowledgedByStaffName': 'Trần Minh Trực',
          'elder': <String, dynamic>{
            'id': 'elder-1',
            'fullName': 'Bà Bùi Thị Lan',
          },
          'solvingHistory': <Map<String, dynamic>>[],
          'dispatchLogs': <Map<String, dynamic>>[],
        },
      );

      expect(find.text('Bác đã phản hồi trên đồng hồ'), findsNothing);
      expect(find.text('Bác đã phản hồi an toàn trên đồng hồ'), findsNothing);
      expect(
        find.text('Sự cố chưa đóng — Staff đang kiểm tra & xác minh'),
        findsOneWidget,
      );
      expect(
        find.text('Sự cố chưa đóng — đang chờ Staff xác minh qua đồng hồ'),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'Closed safe alert with REPLIED_SAFE shows safe banner and watch confirmation',
    (WidgetTester tester) async {
      const EmergencyAlertResult initial = EmergencyAlertResult(
        id: 'alert-safe-1',
        elderId: 'elder-1',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'RESOLVED',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        latestActionTaken: 'SAFE_CONFIRMED',
      );
      await openSheet(
        tester,
        initialAlert: initial,
        detailJson: <String, dynamic>{
          'id': 'alert-safe-1',
          'triggerSource': 'WATCH_SOS',
          'severity': 'CRITICAL',
          'alertStatus': 'RESOLVED',
          'latestActionTaken': 'SAFE_CONFIRMED',
          'watchVoiceAsked': true,
          'elderRespondedOnWatch': true,
          'acknowledgedByStaffName': 'Trần Minh Trực',
          'elder': <String, dynamic>{
            'id': 'elder-1',
            'fullName': 'Bà Bùi Thị Lan',
          },
          'activeVerification': <String, dynamic>{
            'alertId': 'alert-safe-1',
            'elderId': 'elder-1',
            'verificationStatus': 'REPLIED_SAFE',
            'questions': <String>['Bà có ổn không?'],
            'elderConfirmReply': 'Tôi ổn',
          },
          'solvingHistory': <Map<String, dynamic>>[
            <String, dynamic>{
              'id': 'ps-safe',
              'staffName': 'Trần Minh Trực',
              'actionTaken': 'SAFE_CONFIRMED',
              'solvingStatus': 'RESOLVED',
              'verificationStatus': 'REPLIED_SAFE',
              'resolutionNote': 'Bà bấm nhầm, đã xác nhận an toàn.',
            },
          ],
          'dispatchLogs': <Map<String, dynamic>>[],
        },
      );

      expect(find.text('Staff đã đóng sự cố — Bác an toàn'), findsOneWidget);
      expect(find.text('Bác đã phản hồi an toàn trên đồng hồ'), findsOneWidget);
    },
  );

  testWidgets(
    'Closed dangerous alert shows dangerous conclusion banner',
    (WidgetTester tester) async {
      const EmergencyAlertResult initial = EmergencyAlertResult(
        id: 'alert-danger-1',
        elderId: 'elder-1',
        elderFullName: 'Bà Bùi Thị Lan',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'RESOLVED',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        latestActionTaken: 'DANGEROUS_CONFIRMED',
      );
      await openSheet(
        tester,
        initialAlert: initial,
        detailJson: <String, dynamic>{
          'id': 'alert-danger-1',
          'triggerSource': 'WATCH_SOS',
          'severity': 'CRITICAL',
          'alertStatus': 'RESOLVED',
          'latestActionTaken': 'DANGEROUS_CONFIRMED',
          'watchVoiceAsked': true,
          'elderRespondedOnWatch': true,
          'acknowledgedByStaffName': 'Trần Minh Trực',
          'elder': <String, dynamic>{
            'id': 'elder-1',
            'fullName': 'Bà Bùi Thị Lan',
          },
          'activeVerification': <String, dynamic>{
            'alertId': 'alert-danger-1',
            'elderId': 'elder-1',
            'verificationStatus': 'REPLIED_NEED_HELP',
            'questions': <String>['Bà có đau ngực không?'],
            'elderConfirmReply': 'Tôi rất chóng mặt, cần giúp ngay',
          },
          'solvingHistory': <Map<String, dynamic>>[
            <String, dynamic>{
              'id': 'ps-danger',
              'staffName': 'Trần Minh Trực',
              'actionTaken': 'DANGEROUS_CONFIRMED',
              'solvingStatus': 'RESOLVED',
              'verificationStatus': 'REPLIED_NEED_HELP',
              'resolutionNote': 'Gia đình đã đưa bà đi bệnh viện.',
            },
          ],
          'dispatchLogs': <Map<String, dynamic>>[],
        },
      );

      expect(
        find.text('Staff đã đóng sự cố — Kết luận: Trường hợp nguy hiểm'),
        findsOneWidget,
      );
      expect(
        find.text('Bác phản hồi CẦN TRỢ GIÚP khẩn cấp trên đồng hồ'),
        findsOneWidget,
      );
    },
  );
}
