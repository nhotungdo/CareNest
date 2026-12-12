import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_preferred_jobs_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_work_home.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _PreferencesClient extends ApiClient {
  List<String> jobs = [];

  @override
  Future<Map<String, dynamic>> get(String path) async {
    expect(path, CaregiverPreferredJobsScreen.path);
    return {
      'desiredJobs': jobs,
      'services': [
        {
          'code': 'BATHING',
          'name': 'Hỗ trợ vệ sinh cá nhân',
          'serviceGroup': 'PERSONAL_CARE',
        },
        {
          'code': 'LAUNDRY',
          'name': 'Hỗ trợ giặt giũ quần áo',
          'serviceGroup': 'DAILY_LIVING',
        },
      ],
    };
  }

  @override
  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    jobs = List<String>.from(body!['desiredJobs'] as List);
    return get(path);
  }
}

void main() {
  testWidgets('Approved caregiver sees the reminder until a job is saved', (
    tester,
  ) async {
    final client = _PreferencesClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: CaregiverWorkHome(
          fullName: 'Caregiver Test',
          phone: null,
          onLogout: () {},
          client: client,
        ),
      ),
    );
    await tester.pumpAndSettle();

    final reminder = find.text('Chọn loại việc mong muốn');
    await tester.tap(reminder);
    await tester.pumpAndSettle();
    expect(find.byType(CaregiverPreferredJobsScreen), findsOneWidget);
    await tester.pageBack();
    await tester.pumpAndSettle();
    expect(reminder, findsOneWidget);

    await tester.tap(reminder);
    await tester.pumpAndSettle();
    expect(find.text('Hỗ trợ sinh hoạt'), findsOneWidget);
    final service = find.widgetWithText(
      CheckboxListTile,
      'Hỗ trợ giặt giũ quần áo',
    );
    expect(tester.widget<CheckboxListTile>(service).value, isFalse);
    await tester.tap(service);
    await tester.pumpAndSettle();
    final save = find.text('Lưu lựa chọn');
    await tester.scrollUntilVisible(save, 200);
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(find.byType(CaregiverPreferredJobsScreen), findsNothing);

    expect(client.jobs, ['LAUNDRY']);
    expect(reminder, findsNothing);
    expect(find.text('Hỗ trợ giặt giũ quần áo'), findsOneWidget);
    expect(find.text('Chỉnh sửa'), findsOneWidget);
  });
}
