import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_assigned_jobs_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_work_home.dart';

class _JobsClient extends ApiClient {
  bool declined = false;
  List<Map<String, dynamic>> scheduled = [];

  @override
  Future<Map<String, dynamic>> get(String path) async {
    if (path == '/caregiver-work-settings/me/preferred-jobs') return {};
    if (path == caregiverJobsPath) {
      return {
        'scheduled': scheduled,
        'offers': [
          if (!declined) {'id': 'offer-1', 'serviceName': 'Dọn dẹp'},
        ],
      };
    }
    expect(path, '$caregiverJobsPath/offers/offer-1');
    return {
      'serviceName': 'Dọn dẹp',
      'startsAt': '2030-01-01T08:00:00',
      'endsAt': '2030-01-01T10:00:00',
      'expiresAt': '2030-01-01T07:00:00',
      'state': 'PENDING',
      'priceVnd': 180000,
      'platformFeeVnd': 18000,
      'commissionPercent': 10,
      'caregiverPayoutVnd': 162000,
      'elderName': 'Ông Bình',
      'address': '12 Đường Mẫu',
      'contactPhone': '0900000030',
    };
  }

  @override
  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    expect(path, '$caregiverJobsPath/offers/offer-1/response');
    expect(body, {'accept': false});
    declined = true;
    return {'serviceName': 'Dọn dẹp', 'state': 'REJECTED'};
  }
}

void main() {
  testWidgets('scheduled jobs show latest date and time first', (tester) async {
    final client = _JobsClient()
      ..declined = true
      ..scheduled = [
        {'serviceName': 'Ca cũ', 'startsAt': '2026-12-18T19:03:00'},
        {'serviceName': 'Ca sáng', 'startsAt': '2026-12-23T08:00:00'},
        {'serviceName': 'Ca tối', 'startsAt': '2026-12-23T19:00:00'},
      ];
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: CaregiverAssignedJobsScreen(client: client)),
    );
    await tester.pumpAndSettle();
    double top(String name) => tester.getTopLeft(find.text(name)).dy;
    expect(top('Ca tối'), lessThan(top('Ca sáng')));
    expect(top('Ca sáng'), lessThan(top('Ca cũ')));
  });

  testWidgets('assigned jobs offer history without a reviews shortcut', (
    tester,
  ) async {
    final client = _JobsClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: CaregiverAssignedJobsScreen(client: client)),
    );
    await tester.pumpAndSettle();
    expect(find.byIcon(Icons.history), findsOneWidget);
    expect(find.byIcon(Icons.star_outline), findsNothing);
  });

  testWidgets(
    'scheduled job shows Vietnamese action at large text on a narrow phone',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(320, 640);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final client = _JobsClient();
      addTearDown(client.close);
      await tester.pumpWidget(
        MaterialApp(
          builder: (context, child) => MediaQuery(
            data: MediaQuery.of(
              context,
            ).copyWith(textScaler: const TextScaler.linear(1.4)),
            child: child!,
          ),
          home: CaregiverJobDetailScreen(
            client: client,
            scheduledJob: const {
              'id': 'booking-1',
              'state': 'ACCEPTED',
              'serviceName': 'Chăm sóc người cao tuổi tại nhà',
              'address':
                  '120 Nguyễn Thị Minh Khai, Phường Bàn Cờ, TP. Hồ Chí Minh',
            },
          ),
        ),
      );
      await tester.pumpAndSettle();
      final action = find.text('Thực hiện ca chăm sóc');
      await tester.scrollUntilVisible(action, 120);
      expect(action, findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('shows the job badge alongside the profile tab', (tester) async {
    final client = _JobsClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: CaregiverWorkHome(
          fullName: 'Caregiver',
          phone: null,
          onLogout: () {},
          client: client,
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('1'), findsOneWidget);
    expect(find.text('Hồ sơ'), findsOneWidget);
    await tester.tap(find.text('Ca chăm sóc'));
    await tester.pumpAndSettle();
    expect(find.text('Lời mời chờ phản hồi'), findsOneWidget);
    await tester.tap(find.text('Dọn dẹp'));
    await tester.pumpAndSettle();
    final decline = find.text('Từ chối');
    await tester.scrollUntilVisible(decline.hitTestable(), 100);
    await tester.pumpAndSettle();
    await tester.tap(decline);
    await tester.pumpAndSettle();
    await tester.pageBack();
    await tester.pumpAndSettle();
    expect(find.text('1'), findsNothing);
    expect(find.text('Chưa có lời mời'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets(
    'shows job details before declining and hides contact after refusal',
    (tester) async {
      final client = _JobsClient();
      addTearDown(client.close);
      await tester.pumpWidget(
        MaterialApp(
          home: CaregiverJobDetailScreen(client: client, offerId: 'offer-1'),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('Khách thanh toán'), findsNothing);
      expect(find.textContaining('Phí nền tảng'), findsNothing);
      expect(find.text('Tiền dịch vụ'), findsOneWidget);
      expect(find.text('+162.000 ₫'), findsOneWidget);
      final decline = find.text('Từ chối');
      final contact = find.text('0900000030');
      await tester.scrollUntilVisible(contact, 100);
      expect(contact, findsOneWidget);
      await tester.scrollUntilVisible(decline.hitTestable(), 100);
      await tester.pumpAndSettle();
      await tester.tap(decline);
      await tester.pumpAndSettle();
      expect(client.declined, isTrue);
      expect(find.text('Đã từ chối'), findsOneWidget);
      expect(contact, findsNothing);
      expect(find.text('Chấp nhận'), findsNothing);
    },
  );
}
