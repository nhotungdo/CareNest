import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/care_booking_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _BookingClient extends ApiClient {
  static const _service = {
    'id': 'meal',
    'name': 'Hỗ trợ ăn uống',
    'priceVnd': 60000,
    'durationMinutes': 30,
  };

  final booking = <String, dynamic>{
    'id': 'request-1',
    'version': 1,
    'serviceName': 'Hỗ trợ ăn uống',
    'elderName': 'Người cao tuổi mẫu',
    'startsAt': '2030-01-01T09:00:00',
    'address': 'Địa chỉ mẫu',
    'demoEnabled': true,
    'confirmed': false,
    'service': _service,
  };

  @override
  Future<Map<String, dynamic>> get(String path) async {
    if (path.startsWith('/elders?')) {
      return {
        'items': [
          {
            'id': 'elder-1',
            'fullName': 'Người cao tuổi mẫu',
            'homeAddress': 'Địa chỉ mẫu',
          },
        ],
        'totalPages': 1,
      };
    }
    return Map.of(booking);
  }

  @override
  Future<ApiHttpResult> getResult(String path) async =>
      const ApiHttpResult(statusCode: 200, data: [_service]);

  Map<String, dynamic> _payment(String id, String status) => {
    'id': id,
    'status': status,
    'expiresAt': '2030-01-01T08:15:00',
  };

  @override
  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    if (path.endsWith('/booking')) {
      expect(body?['catalogServiceId'], 'meal');
      expect(body?['priceVnd'], 60000);
      booking['confirmed'] = true;
      booking['priceVnd'] = 60000;
      booking['payment'] = _payment('attempt-1', 'PENDING');
    } else if (body?['outcome'] == 'FAILURE') {
      expect(path, endsWith('/attempt-1/demo-result'));
      booking['payment'] = _payment('attempt-1', 'FAILED');
    } else {
      expect(path, endsWith('/attempt-2/demo-result'));
      expect(body?['outcome'], 'SUCCESS');
      booking['payment'] = _payment('attempt-2', 'SUCCEEDED');
      booking['paidAt'] = '2029-12-31T08:00:00';
      booking['matchingState'] = 'INVITING';
    }
    return Map.of(booking);
  }

  @override
  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) async {
    expect(path, endsWith('/payment-attempts'));
    booking['payment'] = _payment('attempt-2', 'PENDING');
    return Map.of(booking);
  }
}

void main() {
  testWidgets('new booking lets the family choose a service and time', (
    tester,
  ) async {
    final client = _BookingClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(home: CareBookingScreen(client: client)),
    );
    await tester.pumpAndSettle();

    expect(find.text('Đặt dịch vụ mới'), findsOneWidget);
    expect(find.text('Đã duyệt yêu cầu'), findsNothing);
    expect(find.byType(DropdownButtonFormField<String>), findsNWidgets(2));
    expect(find.text('Người cao tuổi mẫu'), findsOneWidget);
    expect(find.text('Chưa chọn'), findsOneWidget);
  });

  testWidgets('shows demo QR, retries failure and displays server receipt', (
    tester,
  ) async {
    final client = _BookingClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: CareBookingScreen(requestId: 'request-1', client: client),
      ),
    );
    await tester.pumpAndSettle();

    Future<void> press(String label) async {
      final button = find.text(label);
      await tester.ensureVisible(button);
      await tester.tap(button);
      await tester.pumpAndSettle();
    }

    expect(find.byType(DropdownButtonFormField<String>), findsNothing);
    expect(find.text('Giờ thực hiện · 09:00 · 01/01/2030'), findsOneWidget);
    await press('Xác nhận booking');
    expect(find.text('QR demo — không chuyển tiền'), findsOneWidget);
    await press('Giả lập thất bại');
    expect(find.text('Thanh toán thất bại.'), findsOneWidget);
    await press('Thử lại thanh toán');
    await press('Giả lập thành công');
    expect(find.text('Biên nhận'), findsOneWidget);
    expect(find.text('Mã giao dịch demo · attempt-2'), findsOneWidget);
    expect(find.text('Đang tìm người chăm sóc.'), findsOneWidget);

    client.booking['matchingState'] = 'MATCHING_FAILED';
    await press('Cập nhật phân công');
    expect(
      find.text('Đã hết hạn tìm người chăm sóc cho ca này.'),
      findsOneWidget,
    );
  });
}
