import 'dart:typed_data';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/profile/caregiver_submitted_profile_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _ProfileClient extends ApiClient {
  String? documentPath;

  @override
  Future<Map<String, dynamic>> get(String path) async {
    expect(path, '/caregiver-profiles/me');
    return {
      'id': 'caregiver-1',
      'fullName': 'Nguyễn Thị An',
      'phone': '0900000034',
      'experienceYears': 3,
      'skills': ['Hỗ trợ sinh hoạt'],
      'documents': ['CV'],
    };
  }

  @override
  Future<Uint8List> getBytes(String path) async {
    documentPath = path;
    throw const ApiException(message: 'Tệp không khả dụng');
  }
}

void main() {
  testWidgets(
    'shows a read-only profile and requests only the selected document',
    (tester) async {
      final client = _ProfileClient();
      addTearDown(client.close);
      await tester.pumpWidget(
        MaterialApp(home: CaregiverSubmittedProfileScreen(client: client)),
      );
      await tester.pumpAndSettle();
      expect(find.text('Nguyễn Thị An'), findsOneWidget);
      expect(find.text('Nộp hồ sơ'), findsNothing);
      expect(find.byType(EditableText), findsNothing);
      final cv = find.text('CV');
      await tester.scrollUntilVisible(cv.hitTestable(), 140);
      await tester.tap(cv);
      await tester.pumpAndSettle();
      expect(
        client.documentPath,
        '/caregiver-profiles/caregiver-1/documents/CV',
      );
      expect(find.text('Không tải được giấy tờ. Thử lại'), findsOneWidget);
    },
  );
}
