import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/care_job_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _CareClient extends ApiClient {
  Map<String, dynamic>? report;

  @override
  Future<Map<String, dynamic>> get(String path) async => {
    'id': 'booking-1',
    'elderName': 'Ông Bình',
    'caregiverName': 'An',
    'status': 'IN_PROGRESS',
    'startsAt': '2030-01-01T08:00:00',
    'endsAt': '2030-01-01T10:00:00',
    'serverTime': '2030-01-01T10:30:00',
    'checkedInAt': '2030-01-01T08:00:00',
    'progress': 'Đã ghi tiến độ',
    'bookedPriceVnd': 90000,
    'platformFeeVnd': 9000,
    'caregiverPayoutVnd': 81000,
  };

  @override
  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    expect(path, '/caregiver-work-settings/me/jobs/booking-1/care/check-out');
    report = body;
    return {
      ...await get(path),
      'status': 'COMPLETED',
      'checkedOutAt': '2030-01-01T10:30:00',
    };
  }
}

void main() {
  testWidgets('checkout after the start submits the reason with the report', (
    tester,
  ) async {
    final client = _CareClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: CareJobScreen(client: client, id: 'booking-1'),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Giá khách thanh toán'), findsNothing);
    expect(find.text('Phí hệ thống'), findsNothing);
    expect(find.text('Caregiver thực nhận'), findsNothing);
    expect(find.text('Tiền dịch vụ'), findsOneWidget);
    expect(find.text('+81.000 ₫'), findsOneWidget);
    final finish = find.text('Kết thúc chăm sóc');
    await tester.scrollUntilVisible(
      finish,
      160,
      scrollable: find.descendant(
        of: find.byType(ListView),
        matching: find.byType(Scrollable),
      ).first,
    );
    await tester.tap(finish);
    await tester.pumpAndSettle();

    Future<void> choose(String label, String option) async {
      final field = find.text(label);
      await tester.ensureVisible(field);
      await tester.tap(field);
      await tester.pumpAndSettle();
      await tester.tap(find.text(option).last);
      await tester.pumpAndSettle();
    }

    await choose('Tình trạng thể chất *', 'Ổn định');
    await choose('Tình trạng tinh thần *', 'Bình thường');
    final summary = find.widgetWithText(
      TextFormField,
      'Tổng kết buổi chăm sóc *',
    );
    await tester.ensureVisible(summary);
    await tester.enterText(summary, 'Buổi chăm sóc ổn định');
    await choose('Sự cố bất thường *', 'Không');
    final reason = find.widgetWithText(TextFormField, 'Lý do check-out *');
    final submit = find.text('Gửi báo cáo và Check-out');
    await tester.ensureVisible(submit);
    await tester.tap(submit);
    await tester.pumpAndSettle();
    expect(client.report, isNull);
    await tester.ensureVisible(reason);
    await tester.enterText(reason, 'Gia đình đón muộn');
    await tester.ensureVisible(submit);
    await tester.tap(submit);
    await tester.pumpAndSettle();

    expect(client.report, {
      'physical': 'STABLE',
      'mental': 'NORMAL',
      'summary': 'Buổi chăm sóc ổn định',
      'incident': false,
      'familyNotes': '',
      'reason': 'Gia đình đón muộn',
    });
    expect(find.textContaining('Đã gửi báo cáo'), findsOneWidget);
  });

  testWidgets('pay-later completed job confirms full payment and calls confirm-payment', (
    tester,
  ) async {
    final client = _PayLaterCareClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: CareJobScreen(client: client, id: 'booking-pay-later'),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('50.000 ₫'), findsOneWidget);
    expect(find.text('-5.000 ₫'), findsOneWidget);
    expect(find.text('+45.000 ₫'), findsOneWidget);
    final btn = find.text('Xác nhận đã nhận đủ thanh toán');
    expect(btn, findsOneWidget);

    await tester.ensureVisible(btn);
    await tester.pumpAndSettle();
    await tester.tap(btn);
    await tester.pumpAndSettle();

    expect(find.text('Xác nhận nhận đủ'), findsOneWidget);
    await tester.tap(find.text('Xác nhận nhận đủ'));
    await tester.pumpAndSettle();

    expect(client.confirmedPayment, isTrue);
    expect(find.textContaining('Đã trừ 5.000 ₫ hoa hồng'), findsOneWidget);
  });
}

class _PayLaterCareClient extends ApiClient {
  bool confirmedPayment = false;

  @override
  Future<Map<String, dynamic>> get(String path) async => {
    'id': 'booking-pay-later',
    'elderName': 'Ông Bình',
    'caregiverName': 'An',
    'status': 'COMPLETED',
    'paymentMethod': 'PAY_LATER',
    'startsAt': '2030-01-01T08:00:00',
    'endsAt': '2030-01-01T09:00:00',
    'serverTime': '2030-01-01T09:10:00',
    'checkedInAt': '2030-01-01T08:00:00',
    'checkedOutAt': '2030-01-01T09:05:00',
    'progress': 'Đã chăm sóc xong',
    'bookedPriceVnd': 50000,
    'platformFeeVnd': 5000,
    'caregiverPayoutVnd': 45000,
    'payoutSettledAt': confirmedPayment ? '2030-01-01T09:11:00' : null,
  };

  @override
  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    expect(path, '/caregiver-work-settings/me/jobs/booking-pay-later/care/confirm-payment');
    confirmedPayment = true;
    return get(path);
  }
}
