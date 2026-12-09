import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/profile/caregiver_profile_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _ProfileClient extends ApiClient {
  _ProfileClient({this.firstSubmission = false});

  final bool firstSubmission;
  Map<String, dynamic>? saved;
  String? submittedPath;

  @override
  Future<Map<String, dynamic>> get(String path) async => {
    'data': {
      'fullName': 'Caregiver Test',
      'phone': '0900000000',
      'experienceYears': 2,
      'skills': ['Chăm sóc'],
      'recruitmentStatus': firstSubmission || submittedPath != null
          ? 'PENDING'
          : 'REJECTED',
      'submittedAt': firstSubmission && submittedPath == null
          ? null
          : '2025-01-01T00:00:00',
      if (!firstSubmission) 'rejectionReason': 'Cập nhật CV',
      'documents': ['CERTIFICATE', 'CRIMINAL_RECORD', 'CV', 'LABOR_CONTRACT'],
      ...?saved,
    },
  };

  @override
  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    saved = body;
    return get(path);
  }

  @override
  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) async {
    submittedPath = path;
    return get(path);
  }
}

void main() {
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

      final bathing = find.text('Tắm rửa người già');
      await tester.scrollUntilVisible(bathing, 180, scrollable: scrollable);
      await tester.tap(bathing);
      await tester.pumpAndSettle();
      final cleaning = find.text('Dọn dẹp nhà cửa');
      await tester.tap(cleaning);
      await tester.pumpAndSettle();

      final save = find.text('Nộp lại hồ sơ');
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
          'desiredJobs',
        ]),
      );
      expect(client.saved?['experienceYears'], 2);
      expect(client.saved?['skills'], ['Chăm sóc']);
      expect(client.saved?['desiredJobs'], ['BATHING', 'HOUSE_CLEANING']);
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
    final companionship = find.text('Tâm sự');
    await tester.scrollUntilVisible(companionship, 180, scrollable: scrollable);
    await tester.ensureVisible(companionship);
    await tester.pumpAndSettle();
    await tester.tap(companionship);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Đưa đi du lịch'));
    await tester.pumpAndSettle();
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
    expect(client.saved?['desiredJobs'], ['COMPANIONSHIP', 'TRAVEL_COMPANION']);
    expect(client.saved?['experienceYears'], 2);
    expect(client.submittedPath, '/caregiver-profiles/me/submit');
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
