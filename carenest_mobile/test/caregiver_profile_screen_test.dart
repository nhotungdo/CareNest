import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/profile/caregiver_profile_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';

class _ProfileClient extends ApiClient {
  _ProfileClient({this.firstSubmission = false, this.awaitingReview = false});

  final bool firstSubmission;
  final bool awaitingReview;
  Map<String, dynamic>? saved;
  String? submittedPath;

  @override
  Future<Map<String, dynamic>> get(String path) async => {
    'data': {
      'fullName': 'Caregiver Test',
      'phone': '0900000000',
      'experienceYears': 2,
      'skills': ['Chăm sóc'],
      'recruitmentStatus':
          firstSubmission || awaitingReview || submittedPath != null
          ? 'PENDING'
          : 'REJECTED',
      'submittedAt': firstSubmission && submittedPath == null
          ? null
          : '2025-01-01T00:00:00',
      if (!firstSubmission && !awaitingReview) 'rejectionReason': 'Cập nhật CV',
      'documents': ['CERTIFICATE', 'CRIMINAL_RECORD', 'CV', 'LABOR_CONTRACT'],
      ...?saved,
    },
  };

  @override
  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) async {
    saved = body;
    submittedPath = path;
    return get(path);
  }
}

Future<void> _selectWorkPin(WidgetTester tester, Finder scrollable) async {
  final address = find.byKey(const ValueKey('caregiver-work-address'));
  await tester.scrollUntilVisible(address, 110, scrollable: scrollable);
  await tester.enterText(address, '12 Lê Lợi');
  final map = find.byType(CareLocationButton);
  await tester.scrollUntilVisible(map, 90, scrollable: scrollable);
  final button = tester.widget<CareLocationButton>(map);
  expect(
    button.lookupAddress?.call(),
    '12 Lê Lợi, Phường Bến Thành, Thành phố Hồ Chí Minh',
  );
  button.onConfirmed!(const LatLng(10.77, 106.69));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('submitted profile locks location choices', (tester) async {
    final client = _ProfileClient(awaitingReview: true);
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: CaregiverProfileScreen(client: client)),
    );
    await tester.pumpAndSettle();
    final scrollable = find.byType(Scrollable).first;
    final province = find.byKey(const ValueKey('work-area-province'));
    final ward = find.byKey(const ValueKey('work-area-ward'));
    await tester.scrollUntilVisible(province, 150, scrollable: scrollable);
    expect(tester.widget<DropdownButton<String>>(province).onChanged, isNull);
    expect(tester.widget<DropdownButton<String>>(ward).onChanged, isNull);
    expect(find.text('L?u khu v?c nh?n vi?c'), findsNothing);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets(
    'rejected profile can save skills and experience before resubmission',
    (tester) async {
      final client = _ProfileClient();
      addTearDown(client.close);
      final scrollable = find.byType(Scrollable).first;
      await tester.pumpWidget(
        MaterialApp(home: CaregiverProfileScreen(client: client)),
      );
      await tester.pumpAndSettle();
      expect(find.text('Caregiver Test'), findsNothing);
      expect(find.text('0900000000'), findsNothing);
      expect(find.textContaining('Cập nhật CV'), findsOneWidget);

      final bathing = find.text('Chăm sóc cá nhân');
      await tester.scrollUntilVisible(bathing, 180, scrollable: scrollable);
      await tester.tap(bathing);
      await tester.pumpAndSettle();
      final cleaning = find.text('Hỗ trợ sinh hoạt');
      await tester.scrollUntilVisible(cleaning, 100, scrollable: scrollable);
      await tester.tap(cleaning);
      await tester.pumpAndSettle();

      final save = find.text('Nộp lại hồ sơ');
      await tester.scrollUntilVisible(save, 220, scrollable: scrollable);
      await tester.ensureVisible(save);
      await tester.pumpAndSettle();
      await tester.tap(save);
      await tester.pumpAndSettle();
      expect(client.saved, isNull);
      expect(client.submittedPath, isNull);
      final province = find.byKey(const ValueKey('work-area-province'));
      final ward = find.byKey(const ValueKey('work-area-ward'));
      await tester.scrollUntilVisible(province, -180, scrollable: scrollable);
      tester.widget<DropdownButton<String>>(province).onChanged!(
        'Thành phố Hồ Chí Minh',
      );
      await tester.pumpAndSettle();
      await tester.scrollUntilVisible(ward, 150, scrollable: scrollable);
      tester.widget<DropdownButton<String>>(ward).onChanged!(
        'Phường Bến Thành',
      );
      await tester.pumpAndSettle();
      await _selectWorkPin(tester, scrollable);
      await tester.scrollUntilVisible(save, 220, scrollable: scrollable);
      await tester.ensureVisible(save);
      await tester.pumpAndSettle();
      await tester.tap(save);
      await tester.pumpAndSettle();

      expect(
        client.saved?.keys,
        unorderedEquals([
          'fullName',
          'personalBio',
          'experienceYears',
          'skills',
          'specialtyGroups',
          'preferredWorkArea',
          'workAddressDetail',
          'workPoint',
        ]),
      );
      expect(client.saved?['experienceYears'], 2);
      expect(client.saved?['skills'], ['Chăm sóc']);
      expect(client.saved?['specialtyGroups'], [
        'PERSONAL_CARE',
        'DAILY_LIVING',
      ]);
      expect(client.submittedPath, '/caregiver-profiles/me/submit');
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );

  testWidgets('registration hands its session to the initial submission', (
    tester,
  ) async {
    final client = _ProfileClient(firstSubmission: true);
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        onGenerateRoute: AppRoutes.onGenerateRoute,
        home: Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () => Navigator.of(context).pushNamed<void>(
                AppRoutes.caregiverRegistrationDocuments,
                arguments: client,
              ),
              child: const Text('Tiếp tục'),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('Tiếp tục'));
    await tester.pumpAndSettle();
    expect(find.text('Họ và tên'), findsNothing);
    expect(find.text('Số điện thoại'), findsNothing);
    final scrollable = find.byType(Scrollable).first;
    final companionship = find.text('Chăm sóc tinh thần');
    await tester.scrollUntilVisible(companionship, 180, scrollable: scrollable);
    await tester.ensureVisible(companionship);
    await tester.pumpAndSettle();
    await tester.tap(companionship);
    await tester.pumpAndSettle();
    final outsideSupport = find.text('Hỗ trợ bên ngoài');
    await tester.scrollUntilVisible(
      outsideSupport,
      100,
      scrollable: scrollable,
    );
    await tester.tap(outsideSupport);
    await tester.pumpAndSettle();
    final province = find.byKey(const ValueKey('work-area-province'));
    final ward = find.byKey(const ValueKey('work-area-ward'));
    await tester.scrollUntilVisible(province, 150, scrollable: scrollable);
    expect(tester.widget<DropdownButton<String>>(ward).onChanged, isNull);
    tester.widget<DropdownButton<String>>(province).onChanged!(
      'Thành phố Hà Nội',
    );
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<DropdownButton<String>>(ward)
          .items!
          .map((item) => item.value),
      isNot(contains('Phường Bến Thành')),
    );
    tester.widget<DropdownButton<String>>(ward).onChanged!('Phường Ba Đình');
    tester.widget<DropdownButton<String>>(province).onChanged!(
      'Thành phố Hồ Chí Minh',
    );
    await tester.pumpAndSettle();
    expect(tester.widget<DropdownButton<String>>(ward).value, isNull);
    await tester.scrollUntilVisible(ward, 100, scrollable: scrollable);
    tester.widget<DropdownButton<String>>(ward).onChanged!('Phường Bến Thành');
    await tester.pumpAndSettle();
    await _selectWorkPin(tester, scrollable);
    final send = find.text('Gửi hồ sơ đăng ký');
    await tester.scrollUntilVisible(
      send,
      220,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(send);
    await tester.pumpAndSettle();
    await tester.tap(send);
    await tester.pumpAndSettle();
    expect(client.saved?['fullName'], 'Caregiver Test');
    expect(client.saved?['workAddressDetail'], '12 Lê Lợi');
    expect(client.saved?['workPoint'], {
      'latitude': 10.77,
      'longitude': 106.69,
    });
    expect(client.saved?['specialtyGroups'], [
      'EMOTIONAL_SUPPORT',
      'OUTSIDE_SUPPORT',
    ]);
    expect(
      client.saved?['preferredWorkArea'],
      'Phường Bến Thành, Thành phố Hồ Chí Minh',
    );
    expect(client.saved?['experienceYears'], 2);
    expect(client.submittedPath, '/caregiver-profiles/me/submit');
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
