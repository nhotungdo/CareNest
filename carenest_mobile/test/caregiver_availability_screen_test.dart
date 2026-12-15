import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_availability_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _AvailabilityClient extends ApiClient {
  final weeks = <DateTime>[];

  @override
  Future<ApiHttpResult> getResult(String path) async {
    final range = Uri.parse(path).queryParameters;
    final monday = DateTime.parse(range['from']!);
    final nextMonday = DateTime.parse(range['to']!);
    expect(monday.weekday, DateTime.monday);
    expect(nextMonday.difference(monday).inDays, 7);
    weeks.add(monday);
    String date(int offset) =>
        monday.add(Duration(days: offset)).toIso8601String().split('T').first;
    return ApiHttpResult(
      statusCode: 200,
      data: [
        {
          'id': 'slot',
          'startsAt': '${date(0)}T17:00:00',
          'endsAt': '${date(1)}T00:00:00',
        },
      ],
    );
  }
}

void main() {
  testWidgets('uses Vietnamese pickers and 24-hour labels on a narrow phone', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(320, 640);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final client = _AvailabilityClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: CaregiverAvailabilityScreen(client: client)),
    );
    await tester.pumpAndSettle();
    expect(find.text('17:00 – 24:00'), findsOneWidget);
    expect(find.textContaining('Thứ Hai'), findsOneWidget);
    final thisWeek = client.weeks.single;
    await tester.tap(find.byTooltip('Tuần sau'));
    await tester.pumpAndSettle();
    expect(client.weeks.last, thisWeek.add(const Duration(days: 7)));
    await tester.tap(find.text('Về tuần này'));
    await tester.pumpAndSettle();
    expect(client.weeks.last, thisWeek);

    await tester.tap(find.byIcon(Icons.calendar_month_outlined));
    await tester.pumpAndSettle();
    final calendar = tester.element(find.byType(DatePickerDialog));
    expect(Localizations.localeOf(calendar).languageCode, 'vi');
    await tester.tap(
      find.text(MaterialLocalizations.of(calendar).cancelButtonLabel),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('Thêm khung giờ'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bắt đầu · 08:00'));
    await tester.pumpAndSettle();
    final picker = tester.element(find.byType(TimePickerDialog));
    expect(Localizations.localeOf(picker).languageCode, 'vi');
    expect(MediaQuery.alwaysUse24HourFormatOf(picker), isTrue);
    expect(tester.takeException(), isNull);
  });
}
