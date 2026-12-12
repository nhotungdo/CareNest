import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/app.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/network/mobile_session_cache.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/auth/caregiver_profile_step_screen.dart';
import 'package:carenest_mobile/features/auth/caregiver_register_screen.dart';
import 'package:carenest_mobile/features/auth/family_register_screen.dart';
import 'package:carenest_mobile/features/auth/forgot_password_screen.dart';
import 'package:carenest_mobile/features/auth/login_screen.dart';
import 'package:carenest_mobile/features/auth/new_password_screen.dart';
import 'package:carenest_mobile/features/auth/register_role_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/elder/elder_form_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/home/caregiver_home_screen.dart';
import 'package:carenest_mobile/features/home/home_screen.dart';
import 'package:carenest_mobile/features/home/solo_elder_home_screen.dart';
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
  setUp(() async {
    MobileSessionCache.useInMemoryOnlyForTests = true;
    await CareNestSession.instance.clearLocalSession();
  });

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
    expect(find.text('0912345678'), findsOneWidget);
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

  testWidgets('LoginScreen enforces strict 10-digit phone starting with 0 and 8-char password', (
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
      '8491234567',
    );
    await tester.enterText(
      find.byType(TextFormField).last,
      '12345678',
    );
    await tester.tap(loginButton);
    await tester.pump();
    expect(
      find.text('Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số'),
      findsOneWidget,
    );

    await tester.enterText(
      find.byType(TextFormField).first,
      '091234567899',
    );
    await tester.enterText(
      find.byType(TextFormField).last,
      '123456',
    );
    await tester.tap(loginButton);
    await tester.pump();
    expect(find.text('Mật khẩu phải có ít nhất 8 ký tự'), findsOneWidget);

    await tester.enterText(
      find.byType(TextFormField).last,
      '12345678',
    );

    await tester.ensureVisible(loginButton);
    await tester.tap(loginButton);
    await tester.pump();

    expect(submittedPhone, '0912345678');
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

  testWidgets('ForgotPasswordScreen renders and validates 10-digit phone number', (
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

    await tester.enterText(find.byType(TextFormField), '0912345678');
    await tester.tap(find.widgetWithText(ElevatedButton, 'Gửi mã xác minh'));
    await tester.pump();
    expect(submittedPhone, '0912345678');
  });

  testWidgets('SecurityPinScreen handles 6-digit PIN, resend countdown, and validation', (
    WidgetTester tester,
  ) async {
    String? verifiedPin;
    bool resent = false;

    await tester.pumpWidget(
      MaterialApp(
        home: SecurityPinScreen(
          phoneNumber: '0912345678',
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

  testWidgets('Family Member HomeScreen preserves all 6 original Figma screens unchanged', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(const MaterialApp(home: HomeScreen()));

    // 1. Screen 1: Trang chủ Gia đình (Figma 78:1804)
    expect(find.text('CareNest · Gia đình'), findsOneWidget);
    expect(find.text('Bà Nguyễn Thị Lan'), findsOneWidget);
    expect(find.text('An toàn tại phòng khách'), findsOneWidget);
    expect(find.text('Xem Camera trực tiếp'), findsOneWidget);
    expect(find.text('Đồng hồ AI của Mẹ'), findsOneWidget);
    expect(find.text('Yêu cầu từ Bác cần duyệt'), findsOneWidget);
    expect(find.text('Duyệt lịch'), findsOneWidget);
    expect(find.text('Dịch vụ hỗ trợ thêm'), findsOneWidget);
    expect(find.text('Lịch AI tự nhắc'), findsOneWidget);

    // 2. Screen 3: Đặt & Duyệt dịch vụ (Figma 77:569)
    final Finder approveBtn = find.text('Duyệt lịch');
    await tester.ensureVisible(approveBtn);
    await tester.tap(approveBtn);
    await tester.pumpAndSettle();
    expect(find.text('Đặt & Duyệt dịch vụ'), findsOneWidget);
    expect(find.text('Lịch nháp từ Đồng hồ AI'), findsOneWidget);
    expect(find.text('Người chăm sóc Nguyễn Hoa'), findsOneWidget);
    expect(find.text('Phê duyệt lịch · 250.000đ'), findsOneWidget);
    await tester.tap(find.byIcon(Icons.arrow_back_rounded));
    await tester.pumpAndSettle();

    // 3. Screen 4 & 5: Chỉ số & Hồ sơ
    await tester.tap(find.text('Chỉ số'));
    await tester.pumpAndSettle();
    expect(find.text('Chi tiết Đồng hồ AI'), findsOneWidget);

    await tester.tap(find.text('Hồ sơ'));
    await tester.pumpAndSettle();
    expect(find.text('Hồ sơ & Thiết bị'), findsOneWidget);
    expect(find.text('Đánh giá Sản phẩm AI & Người chăm sóc'), findsOneWidget);
  });

  testWidgets('SoloElderHomeScreen separates UI for solo elder, skips approval, and uses elder context', (
    WidgetTester tester,
  ) async {
    await CareNestSession.instance.seedCachedSessionForTest(
      token: 'solo-elder-jwt-token',
      accountId: 'ff1ebae2-935a-46ae-89eb-1918ac0868a4',
      role: 'ELDER',
      fullName: 'Ông Nguyễn Văn Hùng',
      phone: '0918889999',
    );
    await CareNestSession.instance.restoreFromCache(verifyWithServer: false);

    // Launching CareNestApp routes directly to SoloElderHomeScreen for role ELDER
    await tester.pumpWidget(const CareNestApp());
    await tester.pumpAndSettle();

    expect(find.byType(SoloElderHomeScreen), findsOneWidget);
    expect(find.byType(HomeScreen), findsNothing);

    // First-person Elder context & Ông prefix
    expect(find.text('CareNest · Chăm sóc cá nhân'), findsOneWidget);
    expect(find.text('Xin chào, Ông Nguyễn Văn Hùng'), findsOneWidget);
    expect(find.text('Cần trợ giúp khẩn cấp 24/7'), findsOneWidget);
    expect(find.text('Đồng hồ AI của tôi'), findsOneWidget);
    expect(find.text('Đặt Người chăm sóc tại nhà'), findsOneWidget);
    expect(find.text('Xác nhận lịch trực tiếp · Không cần chờ duyệt'), findsOneWidget);

    // Family approval UI is completely absent for Solo Elder!
    expect(find.text('Yêu cầu từ Bác cần duyệt'), findsNothing);
    expect(find.text('Duyệt lịch'), findsNothing);
    expect(find.text('Đồng hồ AI của Mẹ'), findsNothing);

    // Direct booking flow skips approval draft and confirms immediately
    final Finder bookNowBtn =
        find.byKey(const ValueKey<String>('solo-direct-booking-btn'));
    await tester.ensureVisible(bookNowBtn);
    await tester.tap(bookNowBtn);
    await tester.pumpAndSettle();

    expect(find.text('Đặt dịch vụ tại nhà'), findsOneWidget);
    expect(find.text('Đặt lịch trực tiếp · Không cần chờ duyệt'), findsOneWidget);
    expect(find.text('Xác nhận đặt dịch vụ · 250.000đ'), findsOneWidget);
    expect(find.text('Lịch nháp từ Đồng hồ AI'), findsNothing);
    expect(find.text('Phê duyệt lịch · 250.000đ'), findsNothing);

    await tester.tap(find.byIcon(Icons.arrow_back_rounded));
    await tester.pumpAndSettle();

    // Health tab in Solo Elder context
    await tester.tap(find.text('Sức khỏe'));
    await tester.pumpAndSettle();
    expect(find.text('Đồng hồ AI của tôi'), findsOneWidget);
    expect(
      find.text('14:15 · Đặt dịch vụ trực tiếp bằng giọng nói'),
      findsOneWidget,
    );

    // Personal tab in Solo Elder context
    await tester.tap(find.text('Cá nhân'));
    await tester.pumpAndSettle();
    expect(find.text('Hồ sơ của tôi'), findsOneWidget);
    expect(find.textContaining('Tự đăng ký sử dụng độc lập'), findsOneWidget);
  });

  testWidgets('UC-01 RegisterRoleScreen dropdown routes to Elderly and Người chăm sóc forms', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(const MaterialApp(home: RegisterRoleScreen()));

    expect(find.text('Bước 1 · Chọn vai trò'), findsOneWidget);
    final Finder continueBtn = find.text('Tiếp tục đăng ký');
    await tester.ensureVisible(continueBtn);
    await tester.tap(continueBtn);
    await tester.pumpAndSettle();
    expect(find.byType(FamilyRegisterScreen), findsOneWidget);

    await tester.tap(find.byIcon(Icons.arrow_back_rounded));
    await tester.pumpAndSettle();

    final Finder roleDropdown = find.byKey(const ValueKey<String>('role-dropdown'));
    await tester.ensureVisible(roleDropdown);
    await tester.tap(roleDropdown);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Đối tác Người chăm sóc (Nhận việc)').last);
    await tester.pumpAndSettle();

    await tester.ensureVisible(continueBtn);
    await tester.tap(continueBtn);
    await tester.pumpAndSettle();
    expect(find.byType(CaregiverRegisterScreen), findsOneWidget);
  });

  testWidgets('UC-01 Elderly registration adds Ông/Bà prefix and hides Elder phone when Family Member is enabled', (
    WidgetTester tester,
  ) async {
    Map<String, dynamic>? capturedPayload;

    await tester.pumpWidget(
      MaterialApp(
        home: FamilyRegisterScreen(
          onSubmitOverride: (Map<String, dynamic> payload) async {
            capturedPayload = payload;
          },
        ),
      ),
    );

    // 1. Default: Solo Elder (_hasFamilyMember == false) -> Elder phone field IS visible
    expect(
      find.byKey(const ValueKey<String>('elder-phone-field')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey<String>('family-phone-field')),
      findsNothing,
    );

    // Select Male gender -> should automatically prepend "Ông "
    final Finder genderDropdown =
        find.byKey(const ValueKey<String>('elder-gender-dropdown'));
    await tester.ensureVisible(genderDropdown);
    await tester.pumpAndSettle();
    await tester.tap(genderDropdown);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Nam (Ông)').last);
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-name-field')),
      'Nguyễn Văn Hùng',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-phone-field')),
      '0901112222',
    );
    await tester.enterText(find.byType(TextFormField).at(2), '12345678');
    await tester.enterText(find.byType(TextFormField).at(3), '12345678');
    final Finder addressField =
        find.byKey(const ValueKey<String>('elder-address-field'));
    await tester.ensureVisible(addressField);
    await tester.enterText(addressField, '18 Cầu Giấy, Hà Nội');

    final Finder soloSubmitBtn =
        find.widgetWithText(ElevatedButton, 'Tạo tài khoản Người cao tuổi');
    await tester.ensureVisible(soloSubmitBtn);
    await tester.pumpAndSettle();
    await tester.tap(soloSubmitBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload, isNotNull);
    expect(capturedPayload!['accountType'], 'ELDER');
    expect(capturedPayload!['fullName'], 'Ông Nguyễn Văn Hùng');
    expect(capturedPayload!['elderFullName'], 'Ông Nguyễn Văn Hùng');
    expect(capturedPayload!['phone'], '0901112222');
    expect(capturedPayload!['hasFamilyMember'], isFalse);
    expect(capturedPayload!['relationshipWithFamily'], isNull);

    // 2. Toggle Family Member ON -> Elder phone field MUST BE HIDDEN, only Family Member phone is entered!
    final Finder familySwitch =
        find.byKey(const ValueKey<String>('optional-family-switch'));
    await tester.ensureVisible(familySwitch);
    await tester.pumpAndSettle();
    await tester.tap(familySwitch);
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey<String>('elder-phone-field')),
      findsNothing,
    );
    expect(
      find.byKey(const ValueKey<String>('family-phone-field')),
      findsOneWidget,
    );

    // Switch gender back to Female -> should automatically turn name into "Bà Nguyễn Thị Lan"
    await tester.ensureVisible(genderDropdown);
    await tester.pumpAndSettle();
    await tester.tap(genderDropdown);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Nữ (Bà)').last);
    await tester.pumpAndSettle();

    final Finder elderNameField =
        find.byKey(const ValueKey<String>('elder-name-field'));
    await tester.ensureVisible(elderNameField);
    await tester.enterText(elderNameField, 'Nguyễn Thị Lan');

    final Finder familyNameField =
        find.byKey(const ValueKey<String>('family-name-field'));
    await tester.ensureVisible(familyNameField);
    await tester.enterText(familyNameField, 'Nguyễn Minh Anh');

    final Finder familyPhoneField =
        find.byKey(const ValueKey<String>('family-phone-field'));
    await tester.ensureVisible(familyPhoneField);
    await tester.enterText(familyPhoneField, '0905556666');

    final Finder familySubmitBtn = find.widgetWithText(
      ElevatedButton,
      'Tạo tài khoản Gia đình & Người cao tuổi',
    );
    await tester.drag(find.byType(SingleChildScrollView), const Offset(0, -350));
    await tester.pumpAndSettle();
    await tester.ensureVisible(familySubmitBtn);
    await tester.pumpAndSettle();
    await tester.tap(familySubmitBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload!['accountType'], 'FAMILY_MEMBER');
    expect(capturedPayload!['hasFamilyMember'], isTrue);
    expect(capturedPayload!['elderFullName'], 'Bà Nguyễn Thị Lan');
    expect(capturedPayload!['familyMemberName'], 'Nguyễn Minh Anh');
    expect(capturedPayload!['phone'], '0905556666');
    expect(capturedPayload!['familyMemberPhone'], '0905556666');
  });

  testWidgets('Caregiver can open the submission form after registration', (
    WidgetTester tester,
  ) async {
    Map<String, dynamic>? capturedPayload;
    RouteSettings? profileRoute;

    await tester.pumpWidget(
      MaterialApp(
        onGenerateRoute: (settings) {
          profileRoute = settings;
          return MaterialPageRoute<void>(
            builder: (_) => const Scaffold(),
          );
        },
        home: CaregiverRegisterScreen(
          onSubmitOverride: (Map<String, dynamic> payload) async {
            capturedPayload = payload;
          },
        ),
      ),
    );

    await tester.enterText(find.byType(TextFormField).at(0), 'Nguyễn Thị Hoa');
    await tester.enterText(find.byType(TextFormField).at(1), '0978234567');
    await tester.enterText(find.byType(TextFormField).at(2), '12345678');
    await tester.enterText(find.byType(TextFormField).at(3), '12345678');

    final Finder nextBtn = find.text('Tiếp tục');
    await tester.ensureVisible(nextBtn);
    await tester.tap(nextBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload!['accountType'], 'CAREGIVER');
    expect(find.byType(CaregiverProfileStepScreen), findsOneWidget);
    expect(find.byType(ElevatedButton), findsOneWidget);
    await tester.tap(find.widgetWithText(ElevatedButton, 'Nộp hồ sơ'));
    await tester.pumpAndSettle();

    expect(profileRoute?.name, AppRoutes.caregiverRegistrationDocuments);
    expect(profileRoute?.arguments, same(CareNestSession.instance.apiClient));
  });

  testWidgets('An approved caregiver starts at Home with both work settings', (
    WidgetTester tester,
  ) async {
    final session = CareNestSession.instance;
    await session.seedCachedSessionForTest(
      token: 'cached-caregiver-jwt',
      accountId: '96c79a18-9ced-4a6f-8826-d45a923dcfac',
      role: 'CAREGIVER',
      fullName: 'Nguyễn Thị Hoa',
      phone: '0901112222',
    );
    await session.restoreFromCache(verifyWithServer: false);
    await session.confirmCaregiverApproval({'recruitmentStatus': 'APPROVED'});
    await session.restoreFromCache(verifyWithServer: false);

    await tester.pumpWidget(const CareNestApp());
    await tester.pumpAndSettle();

    expect(find.byType(CaregiverHomeScreen), findsOneWidget);
    expect(find.byType(CaregiverProfileStepScreen), findsNothing);
    expect(find.text('Lịch rảnh'), findsOneWidget);
    expect(find.text('Loại việc mong muốn'), findsOneWidget);
  });

  testWidgets('Mobile session cache restores Family Member account to HomeScreen across launches', (
    WidgetTester tester,
  ) async {
    await CareNestSession.instance.seedCachedSessionForTest(
      token: 'cached-jwt-token',
      accountId: '96c79a18-9ced-4a6f-8826-d45a923dcfac',
      role: 'FAMILY_MEMBER',
      fullName: 'Nguyễn Minh Anh',
      phone: '0901112222',
    );
    await CareNestSession.instance.restoreFromCache(verifyWithServer: false);

    await tester.pumpWidget(const CareNestApp());
    await tester.pumpAndSettle();

    expect(find.byType(HomeScreen), findsOneWidget);
    expect(find.byType(SoloElderHomeScreen), findsNothing);
    expect(find.byType(LoginScreen), findsNothing);
  });

  testWidgets('UC-05 ElderFormScreen formats Ông/Bà honorific and submits elderly profile', (
    WidgetTester tester,
  ) async {
    Map<String, dynamic>? submittedPayload;

    await tester.pumpWidget(
      MaterialApp(
        home: ElderFormScreen(
          onSubmitOverride: (Map<String, dynamic> payload) async {
            submittedPayload = payload;
          },
        ),
      ),
    );

    expect(find.text('Tạo mới Hồ sơ Người cao tuổi'), findsOneWidget);

    await tester.enterText(
      find.byType(TextFormField).at(0),
      'Nguyễn Thị Lan',
    );
    await tester.enterText(
      find.byType(TextFormField).at(3),
      '128 Nguyễn Thị Minh Khai, Quận 3',
    );
    await tester.enterText(
      find.byType(TextFormField).at(4),
      '0912345678',
    );

    final Finder saveBtn =
        find.widgetWithText(ElevatedButton, 'Tạo hồ sơ Người cao tuổi');
    await tester.ensureVisible(saveBtn);
    await tester.tap(saveBtn);
    await tester.pumpAndSettle();

    expect(submittedPayload, isNotNull);
    expect(submittedPayload!['fullName'], 'Bà Nguyễn Thị Lan');
    expect(submittedPayload!['localEmergencyPhone'], '0912345678');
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
    expect(find.text('CareNest · Gia đình'), findsOneWidget);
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
