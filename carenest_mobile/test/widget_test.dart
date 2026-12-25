import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:carenest_mobile/app.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/network/mobile_session_cache.dart';
import 'package:carenest_mobile/core/network/server_discovery.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/auth/caregiver_profile_step_screen.dart';
import 'package:carenest_mobile/features/auth/caregiver_register_screen.dart';
import 'package:carenest_mobile/features/auth/elder_register_screen.dart';
import 'package:carenest_mobile/features/auth/family_register_screen.dart';
import 'package:carenest_mobile/features/auth/forgot_password_screen.dart';
import 'package:carenest_mobile/features/auth/login_screen.dart';
import 'package:carenest_mobile/features/auth/new_password_screen.dart';
import 'package:carenest_mobile/features/auth/register_role_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/auth/server_connect_screen.dart';
import 'package:carenest_mobile/features/elder/elder_form_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_alert_popup.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/emergency/incident_report_screen.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/features/home/caregiver_home_screen.dart';
import 'package:carenest_mobile/features/home/home_screen.dart';
import 'package:carenest_mobile/features/home/solo_elder_home_screen.dart';
import 'package:carenest_mobile/features/profile/device_request_screen.dart';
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
  Future<List<EmergencyAlertResult>> fetchIncidentHistory(
    String elderId, {
    String? status,
    int size = 30,
  }) async =>
      const <EmergencyAlertResult>[
        EmergencyAlertResult(
          id: '90000000-0000-0000-0000-000000000010',
          elderId: 'e0000000-0000-0000-0000-000000000001',
          elderFullName: 'Nguyễn Văn An',
          triggerSource: 'WATCH_SOS',
          alertStatus: 'PROCESSING',
          severity: 'CRITICAL',
          occurrenceCount: 2,
          deduplicated: false,
          httpStatusCode: 200,
          acknowledgedByStaffName: 'Trần Minh Trực',
          description: 'Người cao tuổi bấm nút SOS khẩn cấp trên Đồng hồ CareNest.',
        ),
      ];

  @override
  Future<IncidentReportDetail> fetchIncidentDetail(String alertId) async {
    return IncidentReportDetail.fromJson(<String, dynamic>{
      'id': alertId,
      'elderId': 'e0000000-0000-0000-0000-000000000001',
      'triggerSource': 'WATCH_SOS',
      'severity': 'CRITICAL',
      'alertStatus': 'PROCESSING',
      'occurrenceCount': 2,
      'createdAt': '2026-12-14T10:20:00',
      'lastTriggeredAt': '2026-12-14T10:24:00',
      'description': 'Từ hội thoại AI (khan_cap): Tôi khó chịu',
      'acknowledgedByStaffName': 'Đỗ Văn Huy',
      'watchVoiceAsked': true,
      'elderRespondedOnWatch': true,
      'elder': <String, dynamic>{
        'id': 'e0000000-0000-0000-0000-000000000001',
        'fullName': 'Nguyễn Văn An',
        'homeAddress': '128 Võ Văn Tần, Quận 3',
        'localEmergencyPhone': '0911223344',
        'medicalHistoryNotes': 'Cao huyết áp nhẹ',
      },
      'camera': <String, dynamic>{
        'id': 'cam-1',
        'serialNumber': 'CAM-AI-HN-001',
        'roomName': 'Phòng khách',
        'status': 'ONLINE',
      },
      'latestVitals': <String, dynamic>{
        'smartwatchId': 'watch-1',
        'batteryPercent': 84,
        'isConnected': true,
        'heartRate': 112,
        'spo2': 93,
        'isViolated': true,
        'measuredAt': '2026-12-14T10:23:00',
      },
      'activeVerification': <String, dynamic>{
        'alertId': alertId,
        'elderId': 'e0000000-0000-0000-0000-000000000001',
        'staffName': 'Đỗ Văn Huy',
        'verificationStatus': 'REPLIED_NEED_HELP',
        'questions': <String>['Bác có đang tỉnh táo không?'],
        'elderConfirmReply': 'Tôi hơi chóng mặt, cần hỗ trợ',
      },
      'dispatchLogs': <Map<String, dynamic>>[
        <String, dynamic>{
          'id': 'disp-1',
          'alertId': alertId,
          'staffName': 'Đỗ Văn Huy',
          'dispatchHotline': '115',
          'dispatchUnit': 'Trung tâm 115 Quận 3',
          'elderAddressSnapshot': '128 Võ Văn Tần, Quận 3',
          'symptomsNote': 'Chóng mặt, nhịp tim cao 112 bpm',
          'guardianName': 'Nguyễn Minh Anh',
          'guardianPhone': '0905556666',
          'guardianNotified': true,
          'dispatchStatus': 'DISPATCHED',
          'dispatchedAt': '2026-12-14T10:26:00',
        },
      ],
      'solvingHistory': <Map<String, dynamic>>[
        <String, dynamic>{
          'id': 'ps-1',
          'staffName': 'Đỗ Văn Huy',
          'actionTaken': 'DISPATCH_AMBULANCE',
          'solvingStatus': 'IN_PROGRESS',
          'solvedAt': '2026-12-14T10:26:00',
          'resolutionNote': 'Đã điều phối xe 115 và gọi điện báo người nhà.',
          'familyContacted': true,
          'emergencyDispatched': true,
          'confirmQuestions': <String>['Bác có đang tỉnh táo không?'],
          'elderConfirmReply': 'Tôi hơi chóng mặt, cần hỗ trợ',
          'verificationStatus': 'REPLIED_NEED_HELP',
        },
      ],
    });
  }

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

  testWidgets('Guardian home places the review card beside vitals on desktop', (
    WidgetTester tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(1440, 900));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(const MaterialApp(home: HomeScreen()));
    await tester.pumpAndSettle();

    final vitals = tester.getTopLeft(find.text('Nhịp tim'));
    final review = tester.getTopLeft(find.text('Yêu cầu cần duyệt'));
    expect(review.dx, greaterThan(vitals.dx));
    expect((review.dy - vitals.dy).abs(), lessThan(70));
  });

  testWidgets('Family Member HomeScreen opens draft review and retains family navigation', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(const MaterialApp(home: HomeScreen()));

    // 1. Screen 1: Trang chủ Người giám hộ (Figma 78:1804)
    expect(find.text('CareNest · Người giám hộ'), findsOneWidget);
    expect(find.text('Bà Nguyễn Thị Lan'), findsOneWidget);
    expect(find.text('Xem Camera trực tiếp'), findsNothing);
    expect(find.text('Đồng hồ AI của Mẹ'), findsOneWidget);
    expect(find.text('Yêu cầu cần duyệt'), findsOneWidget);
    expect(find.text('Duyệt lịch'), findsOneWidget);
    expect(find.text('Dịch vụ hỗ trợ thêm'), findsNothing);
    expect(find.text('Lịch AI tự nhắc'), findsNothing);
    expect(find.text('Cài đặt AI Bạn đồng hành'), findsNothing);

    // 2. Screen 3: Đặt & Duyệt dịch vụ (Figma 77:569)
    final Finder approveBtn = find.text('Duyệt lịch');
    await tester.ensureVisible(approveBtn);
    await tester.tap(approveBtn);
    await tester.pumpAndSettle();
    expect(find.text('Yêu cầu chăm sóc'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    // 3. Screen 4 & 5: Chỉ số & Hồ sơ
    await tester.tap(find.text('Chỉ số'));
    await tester.pumpAndSettle();
    expect(find.byType(HealthScreen), findsOneWidget);

    await tester.tap(find.text('Hồ sơ'));
    await tester.pumpAndSettle();
    expect(find.text('Hồ sơ & Thiết bị'), findsOneWidget);
    expect(find.text('Nộp hồ sơ bệnh án'), findsOneWidget);
    expect(find.text('Yêu cầu thiết bị'), findsOneWidget);
    expect(find.text('Đánh giá Sản phẩm AI & Người chăm sóc'), findsOneWidget);
  });

  testWidgets('ELDER account routes to unified HomeScreen matching Family UI with Elder context', (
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

    // Launching CareNestApp routes directly to unified HomeScreen for role ELDER
    await tester.pumpWidget(const CareNestApp());
    await tester.pumpAndSettle();

    expect(find.byType(HomeScreen), findsOneWidget);
    expect(find.text('CareNest · Người cao tuổi'), findsOneWidget);
    expect(find.text('Ông Nguyễn Văn Hùng'), findsOneWidget);

    // Same 4-tab layout as Family Member (Trang chủ · Chỉ số · Cảnh báo · Hồ sơ)
    await tester.tap(find.text('Hồ sơ'));
    await tester.pumpAndSettle();
    expect(find.text('Hồ sơ & Thiết bị'), findsOneWidget);
    expect(
      find.textContaining('Tài khoản Người cao tuổi tự quản lý'),
      findsOneWidget,
    );
    expect(find.text('Đăng ký & Thanh toán'), findsOneWidget);
    expect(find.text('Lịch sử giao dịch'), findsOneWidget);
    expect(find.text('Yêu cầu thiết bị'), findsOneWidget);
  });

  testWidgets('UC-01 RegisterRoleScreen dropdown routes to Family, Elder, and Người chăm sóc forms', (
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
    await tester.tap(find.text('Người cao tuổi (Tự đăng ký tài khoản)').last);
    await tester.pumpAndSettle();

    await tester.ensureVisible(continueBtn);
    await tester.tap(continueBtn);
    await tester.pumpAndSettle();
    expect(find.byType(ElderRegisterScreen), findsOneWidget);

    await tester.tap(find.byIcon(Icons.arrow_back_rounded));
    await tester.pumpAndSettle();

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

  testWidgets('ElderRegisterScreen submits standalone ELDER payload without guardian fields', (
    WidgetTester tester,
  ) async {
    Map<String, dynamic>? capturedPayload;

    await tester.pumpWidget(
      MaterialApp(
        home: ElderRegisterScreen(
          onSubmitOverride: (Map<String, dynamic> payload) async {
            capturedPayload = payload;
          },
        ),
      ),
    );

    expect(find.text('Đăng ký Người cao tuổi'), findsOneWidget);
    expect(
      find.byKey(const ValueKey<String>('family-phone-field')),
      findsNothing,
    );

    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-reg-name-field')),
      'Trần Thị Hoa',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-reg-phone-field')),
      '0917776655',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-reg-password-field')),
      '12345678',
    );
    final Finder addressField =
        find.byKey(const ValueKey<String>('elder-reg-address-field'));
    await tester.ensureVisible(addressField);
    await tester.enterText(addressField, '128 Võ Văn Tần, Quận 3');

    await tester.drag(
      find.byType(SingleChildScrollView),
      const Offset(0, -600),
    );
    await tester.pumpAndSettle();

    final Finder submitBtn = find.widgetWithText(
      ElevatedButton,
      'Tạo tài khoản Người cao tuổi',
    );
    await tester.ensureVisible(submitBtn);
    await tester.pumpAndSettle();
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload, isNotNull);
    expect(capturedPayload!['accountType'], 'ELDER');
    expect(capturedPayload!['fullName'], 'Bà Trần Thị Hoa');
    expect(capturedPayload!['phone'], '0917776655');
    expect(capturedPayload!['elderGender'], 'FEMALE');
    expect(capturedPayload!.containsKey('familyMemberName'), isFalse);
    expect(capturedPayload!.containsKey('familyMemberPhone'), isFalse);
  });

  testWidgets('UC-01 Family registration adds Ông/Bà prefix and uses Family Member phone', (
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

    expect(find.text('Tài khoản người dùng'), findsOneWidget);
    expect(find.text('Đăng ký Người giám hộ'), findsOneWidget);
    expect(find.text('Người cao tuổi được theo dõi'), findsOneWidget);
    expect(
      find.byKey(const ValueKey<String>('elder-phone-field')),
      findsNothing,
    );
    expect(
      find.byKey(const ValueKey<String>('family-phone-field')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey<String>('pick-medical-record-register-btn')),
      findsOneWidget,
    );
    expect(find.text('Nộp hồ sơ bệnh án'), findsOneWidget);

    final Finder familyNameField =
        find.byKey(const ValueKey<String>('family-name-field'));
    await tester.ensureVisible(familyNameField);
    await tester.enterText(familyNameField, 'Nguyễn Minh Anh');

    final Finder familyPhoneField =
        find.byKey(const ValueKey<String>('family-phone-field'));
    await tester.ensureVisible(familyPhoneField);
    await tester.enterText(familyPhoneField, '0905556666');

    final Finder passwordField =
        find.byKey(const ValueKey<String>('family-password-field'));
    await tester.ensureVisible(passwordField);
    await tester.enterText(passwordField, '12345678');

    final Finder elderNameField =
        find.byKey(const ValueKey<String>('elder-name-field'));
    await tester.ensureVisible(elderNameField);
    await tester.enterText(elderNameField, 'Nguyễn Tuấn Hiệp');

    final Finder elderDobField =
        find.byKey(const ValueKey<String>('elder-dob-field'));
    await tester.ensureVisible(elderDobField);
    await tester.enterText(elderDobField, '1957-05-15');

    final Finder genderDropdown =
        find.byKey(const ValueKey<String>('elder-gender-field'));
    await tester.ensureVisible(genderDropdown);
    await tester.tap(genderDropdown);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Nam').last);
    await tester.pumpAndSettle();

    final Finder relationshipField =
        find.byKey(const ValueKey<String>('elder-relationship-field'));
    await tester.ensureVisible(relationshipField);
    await tester.enterText(relationshipField, 'Con trai');

    final Finder addressField =
        find.byKey(const ValueKey<String>('elder-address-field'));
    await tester.ensureVisible(addressField);
    await tester.enterText(addressField, '128 Võ Văn Tần, Quận 3, TP.HCM');

    expect(
      find.byKey(const ValueKey<String>('elder-phone-field')),
      findsNothing,
    );

    final Finder familySubmitBtn = find.widgetWithText(
      ElevatedButton,
      'Tạo tài khoản Người giám hộ',
    );
    await tester.drag(find.byType(SingleChildScrollView), const Offset(0, -450));
    await tester.pumpAndSettle();
    await tester.ensureVisible(familySubmitBtn);
    await tester.pumpAndSettle();
    await tester.tap(familySubmitBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload, isNotNull);
    expect(capturedPayload!['accountType'], 'FAMILY_MEMBER');
    expect(capturedPayload!['elderFullName'], 'Ông Nguyễn Tuấn Hiệp');
    expect(capturedPayload!['elderGender'], 'MALE');
    expect(capturedPayload!['elderDateOfBirth'], '1957-05-15');
    expect(capturedPayload!['relationshipWithFamily'], 'Con trai');
    expect(capturedPayload!['familyMemberName'], 'Nguyễn Minh Anh');
    expect(capturedPayload!['phone'], '0905556666');
    expect(capturedPayload!['familyMemberPhone'], '0905556666');
    expect(capturedPayload!.containsKey('elderPhone'), isFalse);
  });

  testWidgets('UC-01 Register with optional 2nd Guardian includes secondary fields', (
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

    await tester.enterText(
      find.byKey(const ValueKey<String>('family-name-field')),
      'Nguyễn Minh Anh',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('family-phone-field')),
      '0905556666',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('family-password-field')),
      '12345678',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-name-field')),
      'Nguyễn Thị Lan',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-dob-field')),
      '1952-05-10',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-relationship-field')),
      'Con gái',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-address-field')),
      '128 Võ Văn Tần, Quận 3',
    );

    final Finder toggle = find.byKey(
      const ValueKey<String>('toggle-secondary-guardian'),
    );
    await tester.ensureVisible(toggle);
    await tester.tap(toggle);
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byKey(const ValueKey<String>('secondary-guardian-name-field')),
      'Nguyễn Minh Tuấn',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('secondary-guardian-phone-field')),
      '0909888777',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('secondary-guardian-password-field')),
      '12345678',
    );

    final Finder submitBtn = find.widgetWithText(
      ElevatedButton,
      'Tạo tài khoản Người giám hộ',
    );
    await tester.ensureVisible(submitBtn);
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload, isNotNull);
    expect(capturedPayload!['secondaryGuardianName'], 'Nguyễn Minh Tuấn');
    expect(capturedPayload!['secondaryGuardianPhone'], '0909888777');
    expect(capturedPayload!['secondaryGuardianPassword'], '12345678');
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
    await tester.enterText(
      find.byKey(const ValueKey<String>('elder-phone-field')),
      '0918800001',
    );

    final Finder saveBtn =
        find.widgetWithText(ElevatedButton, 'Tạo hồ sơ Người cao tuổi');
    await tester.ensureVisible(saveBtn);
    await tester.tap(saveBtn);
    await tester.pumpAndSettle();

    expect(submittedPayload, isNotNull);
    expect(submittedPayload!['fullName'], 'Bà Nguyễn Thị Lan');
    expect(submittedPayload!['localEmergencyPhone'], '0912345678');
    expect(submittedPayload!['phone'], '0918800001');
  });

  testWidgets('Wear OS Small Round (192x192) opens WatchSosScreen without overflow', (
    WidgetTester tester,
  ) async {
    tester.view.physicalSize = const Size(384, 384);
    tester.view.devicePixelRatio = 2.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(const CareNestApp());
    await tester.pump();

    expect(find.byType(WatchSosScreen), findsOneWidget);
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
    expect(find.text('CareNest · Người giám hộ'), findsOneWidget);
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
    await tester.pumpAndSettle(const Duration(seconds: 2));

    expect(find.byType(WatchSosScreen), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('HomeScreen immediately shows EmergencyAlertPopup on launch when open alert exists', (
    WidgetTester tester,
  ) async {
    final _FakeVerificationEmergencyService fakeService =
        _FakeVerificationEmergencyService();

    await tester.pumpWidget(
      MaterialApp(
        home: HomeScreen(emergencyService: fakeService),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    expect(find.byType(EmergencyAlertPopup), findsOneWidget);
    expect(find.text('SOS KHẨN CẤP TỪ ĐỒNG HỒ'), findsOneWidget);
    expect(find.text('Nguyễn Văn An'), findsOneWidget);
    expect(find.text('×2 lần'), findsOneWidget);
    expect(
      find.byKey(const ValueKey<String>('alert-popup-view-details')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey<String>('alert-popup-open-camera')),
      findsNothing,
    );

    await tester.tap(find.byKey(const ValueKey<String>('alert-popup-dismiss')));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    expect(find.byType(EmergencyAlertPopup), findsNothing);
    // Polling again after 5s must NOT re-open the same dismissed alert
    await tester.pump(const Duration(seconds: 5));
    expect(find.byType(EmergencyAlertPopup), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('IncidentDetailSheet parses solvingHistory and renders all 6 detailed sections', (
    WidgetTester tester,
  ) async {
    final _FakeVerificationEmergencyService fakeService =
        _FakeVerificationEmergencyService();
    const EmergencyAlertResult sampleAlert = EmergencyAlertResult(
      id: '90000000-0000-0000-0000-000000000010',
      elderId: 'e0000000-0000-0000-0000-000000000001',
      elderFullName: 'Nguyễn Văn An',
      triggerSource: 'WATCH_SOS',
      alertStatus: 'PROCESSING',
      severity: 'CRITICAL',
      occurrenceCount: 2,
      deduplicated: false,
      httpStatusCode: 200,
      acknowledgedByStaffName: 'Đỗ Văn Huy',
      description: 'Từ hội thoại AI (khan_cap): Tôi khó chịu',
    );

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Builder(
            builder: (BuildContext context) => ElevatedButton(
              onPressed: () => showIncidentDetailSheet(
                context,
                alert: sampleAlert,
                service: fakeService,
                elderId: sampleAlert.elderId,
                elderName: sampleAlert.elderFullName,
              ),
              child: const Text('Mở chi tiết'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Mở chi tiết'));
    await tester.pumpAndSettle();

    expect(find.text('Chỉ số sinh tồn & Thiết bị giám sát'), findsOneWidget);
    expect(find.text('112 bpm'), findsOneWidget);
    expect(find.text('93%'), findsOneWidget);
    expect(find.text('84%'), findsOneWidget);
    expect(find.text('Phòng khách · CAM-AI-HN-001'), findsNothing);
    expect(find.text('Xác minh giọng nói với Đồng hồ'), findsOneWidget);
    expect(find.text('Nhật ký Điều phối Cấp cứu 115 (1)'), findsOneWidget);
    expect(find.text('Tiến trình xử lý của Nhân viên trực (1)'), findsOneWidget);
    expect(find.text('Đã liên hệ gia đình'), findsOneWidget);
    expect(find.text('Đã gọi 115'), findsOneWidget);
    expect(
      find.byKey(const ValueKey<String>('incident-detail-open-camera')),
      findsNothing,
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('UC-05 Guardian can add a 2nd Elder with coGuardianPhones', (
    WidgetTester tester,
  ) async {
    Map<String, dynamic>? capturedPayload;

    await tester.pumpWidget(
      MaterialApp(
        home: ElderFormScreen(
          onSubmitOverride: (Map<String, dynamic> payload) async {
            capturedPayload = payload;
          },
        ),
      ),
    );

    final List<Finder> textFields = <Finder>[];
    expect(find.byKey(const ValueKey<String>('co-guardian-phone-field')), findsOneWidget);
    final Finder nameField = find.widgetWithText(TextFormField, '');
    await tester.enterText(nameField.first, 'Trần Văn Nam');
    await tester.enterText(
      find.byKey(const ValueKey<String>('co-guardian-phone-field')),
      '0909888777',
    );
    expect(textFields, isEmpty);

    // Fill address & emergency phone by hint texts
    final Finder addrField = find.byWidgetPredicate(
      (Widget w) =>
          w is TextField &&
          w.decoration?.hintText == '128 Nguyễn Thị Minh Khai, Quận 3',
    );
    await tester.enterText(addrField, '45 Lê Lợi, Quận 1');

    final Finder emergField = find.byWidgetPredicate(
      (Widget w) =>
          w is TextField && w.decoration?.hintText == '0912345678 hoặc 115',
    );
    await tester.enterText(emergField, '0912345678');

    final Finder saveBtn = find.text('Tạo hồ sơ Người cao tuổi');
    await tester.ensureVisible(saveBtn);
    await tester.tap(saveBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload, isNotNull);
    expect(capturedPayload!['fullName'], 'Bà Trần Văn Nam');
    expect(capturedPayload!['coGuardianPhones'], <String>['0909888777']);
  });

  testWidgets('Guardian submits DeviceRequestScreen payload for Admin', (
    WidgetTester tester,
  ) async {
    Map<String, dynamic>? capturedPayload;

    await tester.pumpWidget(
      MaterialApp(
        home: DeviceRequestScreen(
          onSubmitOverride: (Map<String, dynamic> payload) async {
            capturedPayload = payload;
          },
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey<String>('device-type-SMARTWATCH')));
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byKey(const ValueKey<String>('device-request-summary-field')),
      'Đồng hồ không sạc được',
    );
    await tester.enterText(
      find.byKey(const ValueKey<String>('device-request-description-field')),
      'Đặt lên đế sạc nhưng màn hình không hiển thị pin.',
    );

    final Finder submitBtn = find.text('Gửi yêu cầu thiết bị');
    await tester.ensureVisible(submitBtn);
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    expect(capturedPayload, isNotNull);
    expect(capturedPayload!['deviceType'], 'SMARTWATCH');
    expect(capturedPayload!['issueSummary'], 'Đồng hồ không sạc được');
    expect(
      capturedPayload!['description'],
      'Đặt lên đế sạc nhưng màn hình không hiển thị pin.',
    );
  });

  testWidgets(
    'CareNestApp opens ServerConnectScreen first when requireServerConnectFirst is true',
    (WidgetTester tester) async {
      await tester.pumpWidget(
        const CareNestApp(requireServerConnectFirst: true),
      );
      await tester.pumpAndSettle();

      expect(find.byType(ServerConnectScreen), findsOneWidget);
      expect(find.text('Kết nối Máy chủ'), findsOneWidget);
      expect(find.text('Địa chỉ Backend'), findsOneWidget);
      expect(find.text('Thử'), findsOneWidget);
      expect(find.text('Tự dò Wi-Fi'), findsOneWidget);
      expect(find.text('Mặc định'), findsOneWidget);
      expect(find.text('Lưu & Vào Đăng nhập'), findsOneWidget);
      expect(find.byType(LoginScreen), findsNothing);
    },
  );

  testWidgets(
    'ServerConnectScreen stays on screen when unreachable and routes to LoginScreen when connected',
    (WidgetTester tester) async {
      final _FakeServerConnectApiClient fakeClient =
          _FakeServerConnectApiClient();

      await tester.pumpWidget(
        MaterialApp(
          home: ServerConnectScreen(apiClient: fakeClient),
          onGenerateRoute: AppRoutes.onGenerateRoute,
        ),
      );
      await tester.pumpAndSettle();

      // 1) Nhập IP không kết nối được -> giữ nguyên màn kết nối & báo lỗi
      fakeClient.shouldConnect = false;
      await tester.enterText(find.byType(TextField), '192.168.43.99');
      final Finder connectBtn = find.text('Lưu & Vào Đăng nhập');
      await tester.ensureVisible(connectBtn);
      await tester.tap(connectBtn);
      await tester.pumpAndSettle();

      expect(find.byType(ServerConnectScreen), findsOneWidget);
      expect(find.byType(LoginScreen), findsNothing);
      expect(find.textContaining('Không kết nối được'), findsOneWidget);

      // 2) Nhập IP kết nối thành công -> chuyển thẳng sang màn Đăng nhập
      fakeClient.shouldConnect = true;
      await tester.enterText(find.byType(TextField), '192.168.43.5');
      await tester.ensureVisible(connectBtn);
      await tester.tap(connectBtn);
      await tester.pumpAndSettle();

      expect(find.byType(LoginScreen), findsOneWidget);
    },
  );

  test('normalizeServerBaseUrlInput handles LAN IPs and HTTPS domains', () {
    expect(
      normalizeServerBaseUrlInput('192.168.43.5'),
      'http://192.168.43.5:8080/api/v1',
    );
    expect(
      normalizeServerBaseUrlInput('192.168.1.2:8080'),
      'http://192.168.1.2:8080/api/v1',
    );
    expect(
      normalizeServerBaseUrlInput('rind-velvet-herbal.ngrok-free.dev'),
      'https://rind-velvet-herbal.ngrok-free.dev/api/v1',
    );
    expect(
      normalizeServerBaseUrlInput('https://demo.trycloudflare.com/'),
      'https://demo.trycloudflare.com/api/v1',
    );
  });
}

class _FakeServerConnectApiClient extends ApiClient {
  _FakeServerConnectApiClient() : super(baseUrl: 'http://10.0.2.2:8080/api/v1');

  bool shouldConnect = true;

  @override
  Future<({bool ok, String? url, String message})> applyManualServerInput(
    String rawInput,
  ) async {
    final String? normalized = normalizeServerBaseUrlInput(rawInput);
    if (normalized == null) {
      return (ok: false, url: null, message: 'Địa chỉ không hợp lệ.');
    }
    if (!shouldConnect) {
      return (
        ok: false,
        url: normalized,
        message: 'Không kết nối được CareNest Backend tại $normalized.',
      );
    }
    return (
      ok: true,
      url: normalized,
      message: 'Đã kết nối thành công tới $normalized',
    );
  }
}
