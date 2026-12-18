import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/job_history_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _JobHistoryClient extends ApiClient {
  static const _reviewPath = '/service-requests/job/booking/review';
  Map<String, dynamic>? submitted;

  @override
  Future<Map<String, dynamic>> get(String path) async {
    if (path == _reviewPath) return {'review': null};
    if (path == '/job-history?page=0') {
      return {
        'totalPages': 1,
        'items': [
          {
            'id': 'job',
            'serviceName': 'Ca chăm sóc và hỗ trợ sinh hoạt tại nhà',
            'startsAt': '2026-12-15T14:00:00',
            'status': 'MATCHING_FAILED',
          },
        ],
      };
    }
    expect(path, '/caregiver-reviews/caregiver?page=0');
    return {
      'caregiverName': 'Nguyễn Văn An',
      'average': 4.5,
      'total': 1,
      'reviews': {
        'totalPages': 1,
        'items': [
          {
            'stars': 4,
            'comment': 'Chu đáo',
            'reviewedAt': '2026-12-15T14:00:00',
          },
        ],
      },
    };
  }

  @override
  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) async {
    expect(path, _reviewPath);
    submitted = body;
    return {...body!, 'reviewedAt': '2026-12-15T14:00:00'};
  }
}

void main() {
  testWidgets('history status and long titles fit on a narrow screen', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(320, 640);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final client = _JobHistoryClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        builder: (context, child) => MediaQuery(
          data: MediaQuery.of(
            context,
          ).copyWith(textScaler: const TextScaler.linear(1.4)),
          child: child!,
        ),
        home: JobHistoryScreen(client: client, family: true),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Điều phối thất bại'), findsOneWidget);
    await tester.tap(find.text('Ca chăm sóc và hỗ trợ sinh hoạt tại nhà'));
    await tester.pumpAndSettle();
    expect(find.text('Chi tiết ca chăm sóc'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('requires stars and shows the saved rating as read-only', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(320, 640);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final client = _JobHistoryClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: BookingRatingCard(client: client, bookingId: 'job'),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final submit = find.widgetWithText(FilledButton, 'Gửi đánh giá');
    expect(tester.widget<FilledButton>(submit).onPressed, isNull);
    await tester.tap(find.byTooltip('5 sao'));
    await tester.enterText(find.byType(TextField), 'Chu đáo');
    await tester.tap(submit);
    await tester.pumpAndSettle();
    expect(client.submitted, {'stars': 5, 'comment': 'Chu đáo'});
    expect(find.text('Đánh giá đã gửi'), findsOneWidget);
    expect(find.byType(TextField), findsNothing);
  });

  testWidgets('family caregiver profiles show stars and hide family comments', (
    tester,
  ) async {
    final client = _JobHistoryClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: CaregiverReviewsScreen(client: client, caregiverId: 'caregiver'),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('4,5/5 sao'), findsOneWidget);
    expect(find.text('4/5 sao'), findsOneWidget);
    expect(find.text('Khách hàng ẩn danh'), findsNothing);
    expect(find.text('Chu đáo'), findsNothing);
  });
}
