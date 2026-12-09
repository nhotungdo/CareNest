import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/app.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/auth/forgot_password_screen.dart';
import 'package:carenest_mobile/features/auth/login_screen.dart';
import 'package:carenest_mobile/features/auth/new_password_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/home/home_screen.dart';
import 'package:carenest_mobile/features/watch/watch_sos_screen.dart';

class _FakeVerificationEmergencyService extends EmergencyService {
  _FakeVerificationEmergencyService();

  String? lastOutcome;

  @override
  Future<List<ElderSummary>> fetchMyElders() async => const <ElderSummary>[
        ElderSummary(
          id: 'e0000000-0000-0000-0000-000000000001',
          fullName: 'Nguyễn Văn An',
        ),
      ];

  @override
  Future<EmergencyAlertResult?> fetchLatestAlert(String elderId) async =>
      const EmergencyAlertResult(
        id: '90000000-0000-0000-0000-000000000010',
        elderId: 'e0000000-0000-0000-0000-000000000001',
        triggerSource: 'WATCH_SOS',
        alertStatus: 'PROCESSING',
        severity: 'CRITICAL',
        occurrenceCount: 1,
        deduplicated: false,
        httpStatusCode: 200,
        acknowledgedByStaffName: 'Trần Minh Trực',
      );

  @override
  Future<PendingVerification?> fetchPendingVerification(String elderId) async {
    if (lastOutcome != null) return null;
    return const PendingVerification(
      alertId: '90000000-0000-0000-0000-000000000010',
      elderId: 'e0000000-0000-0000-0000-000000000001',
      questions: <String>[
        'Bác có đang tỉnh táo và nghe rõ không?',
        'Bác có bị té ngã hay đau ở đâu không?',
      ],
      verificationStatus: 'PENDING',
      staffName: 'Trần Minh Trực',
    );
  }

  @override
  Future<PendingVerification> replyVoiceVerification({
    required String alertId,
    required String outcome,
    String? replyText,
  }) async {
    lastOutcome = outcome;
    return PendingVerification(
      alertId: alertId,
      elderId: 'e0000000-0000-0000-0000-000000000001',
      questions: const <String>['Bác có đang tỉnh táo và nghe rõ không?'],
      verificationStatus:
          outcome == 'SAFE' ? 'REPLIED_SAFE' : 'REPLIED_NEED_HELP',
      elderConfirmReply: replyText,
    );
  }
}

void main() {
  testWidgets('LoginScreen renders all UI sections matching design', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(const CareNestApp());

    expect(find.byType(Image), findsOneWidget);
    expect(find.bySemanticsLabel('CareNest'), findsOneWidget);
    expect(find.byIcon(Icons.favorite_border_rounded), findsOneWidget);
    expect(
      find.text('Theo dõi sức khỏe và chăm sóc người thân từ xa'),
      findsOneWidget,
    );
    expect(find.text('Số điện thoại'), findsOneWidget);
    expect(find.text('Mật khẩu'), findsOneWidget);
    expect(find.text('Quên mật khẩu?'), findsOneWidget);
    expect(find.text('0912 345 678'), findsOneWidget);
    expect(find.text('12345678'), findsOneWidget);
    expect(find.text('Đăng nhập'), findsNWidgets(2));
    expect(find.text('Chưa có tài khoản? '), findsOneWidget);
    expect(find.text('Đăng ký bằng SĐT'), findsOneWidget);
  });

  testWidgets('Password visibility toggle updates obscureText', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(const CareNestApp());

    expect(find.byIcon(Icons.visibility_outlined), findsOneWidget);
    expect(find.byIcon(Icons.visibility_off_outlined), findsNothing);

    final Finder passwordEditable = find.byType(EditableText).last;
    expect(tester.widget<EditableText>(passwordEditable).obscureText, isTrue);

    await tester.tap(find.byIcon(Icons.visibility_outlined));
    await tester.pump();

    expect(find.byIcon(Icons.visibility_off_outlined), findsOneWidget);
    expect(tester.widget<EditableText>(passwordEditable).obscureText, isFalse);
  });

  testWidgets('LoginScreen validation and callbacks behave correctly', (
    WidgetTester tester,
  ) async {
    String? submittedPhone;
    String? submittedPassword;
    bool forgotTapped = false;
    bool registerTapped = false;

    await tester.pumpWidget(
      MaterialApp(
        home: LoginScreen(
          onLogin: (String phone, String password) {
            submittedPhone = phone;
            submittedPassword = password;
          },
          onForgotPassword: () => forgotTapped = true,
          onRegister: () => registerTapped = true,
        ),
      ),
    );

    final Finder loginButton = find.widgetWithText(ElevatedButton, 'Đăng nhập');
    await tester.ensureVisible(loginButton);
    await tester.tap(loginButton);
    await tester.pump();

    expect(find.text('Vui lòng nhập số điện thoại'), findsOneWidget);
    expect(find.text('Vui lòng nhập mật khẩu'), findsOneWidget);
    expect(submittedPhone, isNull);

    await tester.enterText(
      find.byType(TextFormField).first,
      '0912 345 678',
    );
    await tester.enterText(
      find.byType(TextFormField).last,
      '12345678',
    );

    await tester.ensureVisible(loginButton);
    await tester.tap(loginButton);
    await tester.pump();

    expect(submittedPhone, '0912 345 678');
    expect(submittedPassword, '12345678');

    final Finder forgotButton = find.text('Quên mật khẩu?');
    await tester.ensureVisible(forgotButton);
    await tester.tap(forgotButton);
    final Finder registerButton = find.text('Đăng ký bằng SĐT');
    await tester.ensureVisible(registerButton);
    await tester.tap(registerButton);
    expect(forgotTapped, isTrue);
    expect(registerTapped, isTrue);
  });

  testWidgets('ForgotPasswordScreen renders and validates phone number', (
    WidgetTester tester,
  ) async {
    String? submittedPhone;

    await tester.pumpWidget(
      MaterialApp(
        home: ForgotPasswordScreen(
          onSubmit: (String phone) => submittedPhone = phone,
        ),
      ),
    );

    expect(find.byIcon(Icons.sms_outlined), findsOneWidget);
    expect(find.text('Quên mật khẩu'), findsOneWidget);
    expect(find.text('Số điện thoại nhận mã'), findsOneWidget);
    expect(find.text('Gửi mã xác minh'), findsOneWidget);

    await tester.tap(find.widgetWithText(ElevatedButton, 'Gửi mã xác minh'));
    await tester.pump();
    expect(find.text('Vui lòng nhập số điện thoại'), findsOneWidget);
    expect(submittedPhone, isNull);

    await tester.enterText(find.byType(TextFormField), '0912 345 678');
    await tester.tap(find.widgetWithText(ElevatedButton, 'Gửi mã xác minh'));
    await tester.pump();
    expect(submittedPhone, '0912 345 678');
  });

  testWidgets('SecurityPinScreen handles 6-digit PIN, resend countdown, and validation', (
    WidgetTester tester,
  ) async {
    String? verifiedPin;
    bool resent = false;

    await tester.pumpWidget(
      MaterialApp(
        home: SecurityPinScreen(
          phoneNumber: '0912 345 678',
          initialCountdownSeconds: 2,
          onVerify: (String pin) => verifiedPin = pin,
          onResend: () => resent = true,
        ),
      ),
    );

    expect(find.byIcon(Icons.pin_outlined), findsOneWidget);
    expect(find.text('Nhập mã xác minh'), findsOneWidget);
    expect(find.byType(TextField), findsNWidgets(6));
    expect(find.text('Gửi lại sau 2s'), findsOneWidget);

    await tester.tap(find.widgetWithText(ElevatedButton, 'Xác nhận mã'));
    await tester.pump();
    expect(find.text('Vui lòng nhập đủ 6 chữ số xác minh'), findsOneWidget);
    expect(verifiedPin, isNull);

    await tester.enterText(find.byType(TextField).first, '482910');
    await tester.pump();
    await tester.tap(find.widgetWithText(ElevatedButton, 'Xác nhận mã'));
    await tester.pump();
    expect(verifiedPin, '482910');

    await tester.pump(const Duration(seconds: 2));
    expect(find.text('Gửi lại mã'), findsOneWidget);
    await tester.tap(find.text('Gửi lại mã'));
    await tester.pump();
    expect(resent, isTrue);
    expect(find.text('Gửi lại sau 2s'), findsOneWidget);
  });

  testWidgets('NewPasswordScreen validates matching passwords and saves', (
    WidgetTester tester,
  ) async {
    String? savedPassword;

    await tester.pumpWidget(
      MaterialApp(
        home: NewPasswordScreen(
          onSave: (String password) => savedPassword = password,
        ),
      ),
    );

    expect(find.byIcon(Icons.lock_reset_rounded), findsOneWidget);
    expect(find.text('Tạo mật khẩu mới'), findsOneWidget);
    expect(find.text('Mật khẩu mới'), findsOneWidget);
    expect(find.text('Nhập lại mật khẩu'), findsOneWidget);
    expect(find.text('Lưu mật khẩu mới'), findsOneWidget);

    await tester.enterText(find.byType(TextFormField).first, '12345678');
    await tester.enterText(find.byType(TextFormField).last, '87654321');
    await tester.tap(find.widgetWithText(ElevatedButton, 'Lưu mật khẩu mới'));
    await tester.pump();
    expect(find.text('Mật khẩu nhập lại không khớp'), findsOneWidget);
    expect(savedPassword, isNull);

    await tester.enterText(find.byType(TextFormField).last, '12345678');
    await tester.tap(find.widgetWithText(ElevatedButton, 'Lưu mật khẩu mới'));
    await tester.pump();
    expect(savedPassword, '12345678');
  });

  testWidgets('Full forgot password navigation flow returns to LoginScreen', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(const CareNestApp());

    final Finder forgotLink = find.text('Quên mật khẩu?');
    await tester.ensureVisible(forgotLink);
    await tester.tap(forgotLink);
    await tester.pumpAndSettle();

    expect(find.byType(ForgotPasswordScreen), findsOneWidget);
    await tester.enterText(find.byType(TextFormField), '0912 345 678');
    await tester.tap(find.widgetWithText(ElevatedButton, 'Gửi mã xác minh'));
    await tester.pumpAndSettle();

    expect(find.byType(SecurityPinScreen), findsOneWidget);
    await tester.enterText(find.byType(TextField).first, '482910');
    await tester.pump();
    await tester.tap(find.widgetWithText(ElevatedButton, 'Xác nhận mã'));
    await tester.pumpAndSettle();

    expect(find.byType(NewPasswordScreen), findsOneWidget);
    await tester.enterText(find.byType(TextFormField).first, '12345678');
    await tester.enterText(find.byType(TextFormField).last, '12345678');
    await tester.tap(find.widgetWithText(ElevatedButton, 'Lưu mật khẩu mới'));
    await tester.pumpAndSettle();

    expect(find.byType(LoginScreen), findsOneWidget);
    expect(find.text('Đã cập nhật mật khẩu mới thành công.'), findsOneWidget);
  });

  testWidgets('HomeScreen switches tabs via CareNestBottomNavBar', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(const MaterialApp(home: HomeScreen()));

    expect(find.text('Tổng quan chăm sóc'), findsOneWidget);

    await tester.tap(find.text('Sức khỏe'));
    await tester.pump();
    expect(find.text('Chỉ số sức khỏe'), findsOneWidget);

    await tester.tap(find.text('Camera'));
    await tester.pump();
    expect(find.text('Camera giám sát'), findsOneWidget);

    await tester.tap(find.text('Đặt lịch'));
    await tester.pump();
    expect(find.text('Đặt lịch chăm sóc'), findsOneWidget);

    await tester.tap(find.text('Cá nhân'));
    await tester.pump();
    expect(find.text('Hồ sơ cá nhân'), findsOneWidget);
  });

  testWidgets('Wear OS Small Round (192x192) opens WatchSosScreen without overflow', (
    WidgetTester tester,
  ) async {
    tester.view.physicalSize = const Size(384, 384);
    tester.view.devicePixelRatio = 2.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(const CareNestApp());
    await tester.pumpAndSettle();

    expect(find.byType(WatchSosScreen), findsOneWidget);
    expect(find.text('CareNest Watch'), findsOneWidget);
    expect(find.text('Kết nối Đồng hồ'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('Compact mobile phone (320x568) renders LoginScreen & HomeScreen without overflow', (
    WidgetTester tester,
  ) async {
    tester.view.physicalSize = const Size(320, 568);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(const CareNestApp());
    await tester.pumpAndSettle();
    expect(find.byType(LoginScreen), findsOneWidget);
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(const MaterialApp(home: HomeScreen()));
    await tester.pumpAndSettle();
    expect(find.text('Tổng quan chăm sóc'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('Wear OS Small Round displays UC-17 voice verification prompt without overflow', (
    WidgetTester tester,
  ) async {
    tester.view.physicalSize = const Size(384, 384);
    tester.view.devicePixelRatio = 2.0;
    addTearDown(tester.view.reset);

    ApiClient.instance.setAuthToken(
      'test-token',
      phone: '0912345678',
    );
    addTearDown(ApiClient.instance.clearSession);

    final _FakeVerificationEmergencyService fakeService =
        _FakeVerificationEmergencyService();

    await tester.pumpWidget(
      MaterialApp(
        home: WatchSosScreen(
          emergencyService: fakeService,
          enablePolling: false,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Staff xác minh'), findsOneWidget);
    expect(find.text('TÔI ỔN'), findsOneWidget);
    expect(find.text('CẦN GIÚP'), findsOneWidget);
    expect(tester.takeException(), isNull);

    await tester.tap(find.text('TÔI ỔN'));
    await tester.pumpAndSettle();
    expect(fakeService.lastOutcome, 'SAFE');
    expect(find.text('Đã gửi: TÔI ỔN'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
