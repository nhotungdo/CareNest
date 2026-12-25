import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/draft_requests_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _DraftClient extends ApiClient {
  int version = 0;
  bool? awaitingPayment;
  DateTime requestedTime = DateTime.now().add(const Duration(days: 3));
  String? changedStart;
  final submittedVersions = <int>[];

  Map<String, dynamic> get draft => {
    'id': 'request-1',
    'serviceName': version == 0 ? 'Hỗ trợ ăn uống' : 'Chuẩn bị bữa ăn',
    'elderName': 'Người cao tuổi mẫu',
    'requestedTime': requestedTime.toIso8601String(),
    'durationMinutes': 120,
    'status': awaitingPayment == null
        ? 'DRAFT_WAITING_FAMILY'
        : 'FAMILY_APPROVED',
    'awaitingPayment': awaitingPayment ?? false,
    'version': version,
  };

  @override
  Future<Map<String, dynamic>> get(String path) async {
    if (path.endsWith('/booking')) {
      return {
        ...draft,
        'startsAt': requestedTime.toIso8601String(),
        'address': 'Địa chỉ thử nghiệm',
        'demoEnabled': true,
        'confirmed': false,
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
    changedStart = body['startsAt'] as String?;
    if (changedStart != null) requestedTime = DateTime.parse(changedStart!);
    return {...draft, 'status': 'FAMILY_APPROVED'};
  }
}

void main() {
  testWidgets('payment badge opens booking and disappears after payment', (
    tester,
  ) async {
    final client = _DraftClient()..awaitingPayment = true;
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: DraftRequestsScreen(client: client)),
    );
    await tester.pumpAndSettle();
    expect(find.text('Đã duyệt'), findsOneWidget);
    await tester.tap(find.text('Chưa thanh toán'));
    await tester.pumpAndSettle();
    expect(find.text('Xác nhận đặt dịch vụ'), findsWidgets);
    await tester.pageBack();
    await tester.pumpAndSettle();
    await tester.tap(find.text('Chưa thanh toán'));
    await tester.pumpAndSettle();
    client.awaitingPayment = false;
    await tester.pageBack();
    await tester.pumpAndSettle();
    expect(find.text('Đã duyệt'), findsOneWidget);
    expect(find.text('Chưa thanh toán'), findsNothing);
  });

  testWidgets('both draft actions fit on one line on a narrow phone', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(380, 640));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final client = _DraftClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: DraftRequestsScreen(client: client)),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Hỗ trợ ăn uống'));
    await tester.pumpAndSettle();
    for (final label in ['Để xem sau', 'Duyệt yêu cầu']) {
      expect(tester.getSize(find.text(label)).height, lessThan(32));
    }
    expect(tester.takeException(), isNull);
  });

  testWidgets('short-notice draft needs a new time before approval', (
    tester,
  ) async {
    final client = _DraftClient()
      ..requestedTime = DateTime.now().subtract(const Duration(hours: 1));
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: DraftRequestsScreen(client: client)),
    );
    await tester.pumpAndSettle();
    expect(find.text('Đã quá hạn xác nhận'), findsOneWidget);
    await tester.tap(find.text('Hỗ trợ ăn uống'));
    await tester.pumpAndSettle();

    final approve = find.widgetWithText(FilledButton, 'Duyệt yêu cầu');
    expect(tester.widget<FilledButton>(approve).onPressed, isNull);
    expect(find.text('Đổi giờ để hoàn tất.'), findsOneWidget);
    await tester.tap(find.text('Để xem sau'));
    await tester.pumpAndSettle();
    expect(client.submittedVersions, isEmpty);
    expect(find.text('Đã quá hạn xác nhận'), findsOneWidget);
    await tester.tap(find.text('Hỗ trợ ăn uống'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Đổi giờ'));
    await tester.pumpAndSettle();
    final dateContext = tester.element(find.byType(DatePickerDialog));
    await tester.tap(
      find.text(MaterialLocalizations.of(dateContext).okButtonLabel).last,
    );
    await tester.pumpAndSettle();
    final timeContext = tester.element(find.byType(TimePickerDialog));
    await tester.tap(
      find.text(MaterialLocalizations.of(timeContext).okButtonLabel).last,
    );
    await tester.pumpAndSettle();

    expect(tester.widget<FilledButton>(approve).onPressed, isNotNull);
    await tester.tap(approve);
    await tester.pumpAndSettle();
    expect(client.changedStart, isNotNull);
    expect(find.text('Xác nhận đặt dịch vụ'), findsOneWidget);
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
