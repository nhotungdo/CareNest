import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_wallet_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _WalletTestClient extends ApiClient {
  int topUpCalls = 0;
  int? lastTopUpAmount;

  @override
  Future<Map<String, dynamic>> get(String path) async => {
    'walletBalanceVnd': 100000,
    'minRequiredWalletVnd': 100000,
    'withdrawableAvailableVnd': 0,
    'eligibleForJobs': true,
    'transactions': <Map<String, dynamic>>[],
  };

  @override
  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) async {
    expect(path, '/caregiver-work-settings/me/wallet/topup');
    topUpCalls += 1;
    lastTopUpAmount = body?['amountVnd'] as int?;
    final int added = lastTopUpAmount ?? 0;
    return {
      'walletBalanceVnd': 100000 + added,
      'minRequiredWalletVnd': 100000,
      'withdrawableAvailableVnd': added,
      'eligibleForJobs': true,
      'transactions': <Map<String, dynamic>>[
        {
          'title': 'Nạp ký quỹ ví Caregiver',
          'direction': 'INFLOW',
          'netAmountVnd': added,
          'note': 'Chuyển khoản QR',
        },
      ],
    };
  }
}

void main() {
  testWidgets(
    'hides summary metrics card and runs top-up -> QR -> success flow',
    (tester) async {
      final client = _WalletTestClient();
      addTearDown(client.close);

      await tester.pumpWidget(
        MaterialApp(
          home: CaregiverWalletScreen(client: client),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Ví CareNest'), findsOneWidget);
      expect(find.text('100.000 ₫'), findsOneWidget);
      expect(find.text('Đơn hoàn thành'), findsNothing);
      expect(find.text('Tổng đã nhận'), findsNothing);
      expect(find.text('Đã rút'), findsNothing);

      await tester.tap(find.text('Nạp ký quỹ'));
      await tester.pumpAndSettle();

      expect(find.text('Nạp tiền'), findsOneWidget);
      await tester.enterText(find.byType(TextField), '200000');
      await tester.tap(find.text('Xác nhận nạp'));
      await tester.pumpAndSettle();

      expect(find.text('Quét mã QR nạp tiền'), findsOneWidget);
      expect(find.text('200.000 ₫'), findsOneWidget);
      expect(client.topUpCalls, 0);

      await tester.tap(find.text('Xác nhận'));
      await tester.pumpAndSettle();

      expect(client.topUpCalls, 1);
      expect(client.lastTopUpAmount, 200000);
      expect(find.text('Nạp tiền thành công!'), findsOneWidget);
      expect(find.text('+200.000 ₫'), findsOneWidget);
      expect(find.text('300.000 ₫'), findsOneWidget);

      await tester.tap(find.text('Quay lại Ví CareNest'));
      await tester.pumpAndSettle();

      expect(find.text('Ví CareNest'), findsOneWidget);
      expect(find.text('300.000 ₫'), findsOneWidget);
    },
  );
}
