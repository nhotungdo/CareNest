import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/draft_requests_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _DraftClient extends ApiClient {
  _DraftClient({this.completed = false});

  final bool completed;
  int version = 0;
  final submittedVersions = <int>[];

  Map<String, dynamic> get draft => {
    'id': 'request-1',
    'serviceName': version == 0 ? 'Hỗ trợ ăn uống' : 'Chuẩn bị bữa ăn',
    'elderName': 'Người cao tuổi mẫu',
    'requestedTime': '2026-12-20T09:00:00',
    'status': completed ? 'COMPLETED' : 'DRAFT_WAITING_FAMILY',
    if (completed) 'reviewable': true,
    'version': version,
  };

  @override
  Future<Map<String, dynamic>> get(String path) async {
    if (path.endsWith('/booking/review')) return {'review': null};
    if (path.endsWith('/booking')) {
      return {
        ...draft,
        'startsAt': '2026-12-20T09:00:00',
        'address': 'Địa chỉ thử nghiệm',
        'demoEnabled': true,
        'confirmed': completed,
        if (completed) ...{
          'paidAt': '2026-12-20T08:30:00',
          'checkedOutAt': '2026-12-20T10:00:00',
          'careReport': {'summary': 'Đã hoàn thành'},
        },
      };
    }
    return path.contains('?')
        ? {
            'items': [draft],
            'totalPages': 1,
          }
        : draft;
  }

  @override
  Future<ApiHttpResult> getResult(String path) async => const ApiHttpResult(
    statusCode: 200,
    data: [
      {
        'id': 'meal-prep',
        'name': 'Chuẩn bị bữa ăn',
        'priceVnd': 90000,
        'durationMinutes': 60,
      },
    ],
  );

  @override
  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    expect(path, '/service-requests/request-1/decision');
    expect(body!['decision'], 'APPROVE');
    final submitted = body['version'] as int;
    submittedVersions.add(submitted);
    if (submitted != version) {
      throw const ApiException(statusCode: 409, message: 'Stale');
    }
    return {...draft, 'status': 'FAMILY_APPROVED'};
  }
}

void main() {
  testWidgets('opens the booking at the rating form for a reviewable request', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(320, 640);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final client = _DraftClient(completed: true);
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: DraftRequestsScreen(client: client)),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Hỗ trợ ăn uống'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Đánh giá dịch vụ'));
    await tester.pumpAndSettle();
    expect(find.text('Chi tiết booking'), findsOneWidget);
    expect(find.byTooltip('5 sao').hitTestable(), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'reloads a stale draft before approving and hands off after save',
    (tester) async {
      final client = _DraftClient();
      addTearDown(client.close);
      await tester.pumpWidget(
        MaterialApp(home: DraftRequestsScreen(client: client)),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('Hỗ trợ ăn uống'));
      await tester.pumpAndSettle();
      client.version = 1;
      await tester.tap(find.text('Duyệt yêu cầu'));
      await tester.pumpAndSettle();
      expect(find.text('Chuẩn bị bữa ăn'), findsOneWidget);
      expect(
        find.text('Yêu cầu đã thay đổi. Vui lòng xem lại nội dung mới.'),
        findsOneWidget,
      );
      expect(find.text('Xác nhận đặt dịch vụ'), findsNothing);
      await tester.tap(find.text('Duyệt yêu cầu'));
      await tester.pumpAndSettle();
      expect(client.submittedVersions, [0, 1]);
      expect(find.text('Xác nhận đặt dịch vụ'), findsOneWidget);
      expect(find.text('Đã duyệt yêu cầu'), findsOneWidget);
    },
  );
}
