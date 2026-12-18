import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_preferred_jobs_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_work_home.dart';
import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';
import 'package:flutter/material.dart';
import 'package:latlong2/latlong.dart';
import 'package:flutter_test/flutter_test.dart';

class _PreferencesClient extends ApiClient {
  List<String> jobs = [];
  String area = 'Khu vực cũ';
  Map<String, dynamic>? savedLocation;
  Map<String, dynamic> get profile => {
    'data': {
      'fullName': 'Caregiver Test',
      'phone': '0900000000',
      'recruitmentStatus': 'APPROVED',
      'personalBio': 'Chăm sóc tại nhà',
      'experienceYears': 3,
      'skills': ['Hỗ trợ vận động'],
      'specialtyGroups': ['PERSONAL_CARE'],
      'preferredWorkArea': area,
      ...?savedLocation,
      'documents': ['CERTIFICATE'],
    },
  };

  @override
  Future<Map<String, dynamic>> get(String path) async {
    if (path == '/caregiver-profiles/me') return profile;
    if (path == '/caregiver-work-settings/me/jobs') {
      return {'offers': [], 'scheduled': []};
    }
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
    if (path == '/caregiver-profiles/me/work-area') {
      area = body!['preferredWorkArea'] as String;
      savedLocation = body;
      return profile;
    }
    jobs = List<String>.from(body!['desiredJobs'] as List);
    return get(path);
  }
}

void main() {
  testWidgets('the profile tab opens the read-only profile summary', (
    tester,
  ) async {
    final client = _PreferencesClient()..jobs = ['LAUNDRY'];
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

    await tester.tap(find.text('Hồ sơ'));
    await tester.pumpAndSettle();
    expect(find.text('Hồ sơ của tôi'), findsOneWidget);
    expect(find.text('Caregiver Test'), findsOneWidget);
    expect(find.text('3 năm kinh nghiệm'), findsOneWidget);
    await tester.scrollUntilVisible(find.text('Chứng chỉ chuyên môn'), 200);
    expect(find.text('Đã nộp'), findsOneWidget);
    expect(find.byType(TextField), findsNothing);
    expect(find.text('Gửi hồ sơ đăng ký'), findsNothing);

    await tester.pageBack();
    await tester.pumpAndSettle();
    expect(find.text('Hồ sơ & Giấy tờ'), findsNothing);
    expect(find.text('Xem hồ sơ đã nộp'), findsNothing);
  });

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
    expect(find.text('Chỉnh sửa'), findsNWidgets(2));
  });

  testWidgets('work area appears below preferred jobs and updates after save', (
    tester,
  ) async {
    final client = _PreferencesClient()..jobs = ['LAUNDRY'];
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
    final heading = find.text('Khu vực nhận việc');
    final y = tester.getTopLeft(heading).dy;
    expect(
      y,
      greaterThan(tester.getTopLeft(find.text('Loại việc mong muốn')).dy),
    );
    expect(y, lessThan(tester.getTopLeft(find.text('Lịch rảnh')).dy));
    expect(find.text('Khu vực cũ'), findsOneWidget);
    await tester.tap(find.text('Chỉnh sửa').last);
    await tester.pumpAndSettle();
    final province = find.byKey(const ValueKey('work-area-province'));
    final ward = find.byKey(const ValueKey('work-area-ward'));
    tester.widget<DropdownButton<String>>(province).onChanged!(
      'Thành phố Hồ Chí Minh',
    );
    await tester.pumpAndSettle();
    tester.widget<DropdownButton<String>>(ward).onChanged!('Phường Bến Thành');
    await tester.pumpAndSettle();
    final address = find.byKey(const ValueKey('caregiver-work-address'));
    final map = find.byType(CareLocationButton);
    final save = find.widgetWithText(FilledButton, 'Lưu khu vực nhận việc');
    expect(tester.widget<FilledButton>(save).onPressed, isNull);
    await tester.enterText(address, '12 Le Loi');
    await tester.pumpAndSettle();
    expect(
      tester.widget<CareLocationButton>(map).lookupAddress!(),
      '12 Le Loi, ' +
          tester.widget<DropdownButton<String>>(ward).value! +
          ', ' +
          tester.widget<DropdownButton<String>>(province).value!,
    );
    tester.widget<CareLocationButton>(map).onConfirmed!(
      const LatLng(10.77, 106.69),
    );
    await tester.pumpAndSettle();
    await tester.enterText(address, '20 Le Loi');
    await tester.pumpAndSettle();
    expect(tester.widget<CareLocationButton>(map).point, isNull);
    expect(tester.widget<FilledButton>(save).onPressed, isNull);
    tester.widget<CareLocationButton>(map).onConfirmed!(
      const LatLng(10.78, 106.70),
    );
    await tester.pumpAndSettle();
    await tester.ensureVisible(save);
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(
      find.text('Phường Bến Thành, Thành phố Hồ Chí Minh'),
      findsOneWidget,
    );
    expect(find.text('Khu vực cũ'), findsNothing);
    expect(client.savedLocation?['workAddressDetail'], '20 Le Loi');
    expect(client.savedLocation?['workPoint'], {
      'latitude': 10.78,
      'longitude': 106.70,
    });
    await tester.tap(find.text('Chỉnh sửa').last);
    await tester.pumpAndSettle();
    expect(tester.widget<TextField>(address).controller!.text, '20 Le Loi');
    expect(
      tester.widget<CareLocationButton>(map).point,
      const LatLng(10.78, 106.70),
    );
  });
}
