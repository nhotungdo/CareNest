import 'package:flutter/material.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/profile/caregiver_profile_screen.dart';

import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/auth/caregiver_profile_step_screen.dart';
import 'package:carenest_mobile/features/auth/caregiver_register_screen.dart';
import 'package:carenest_mobile/features/auth/family_register_screen.dart';
import 'package:carenest_mobile/features/auth/forgot_password_screen.dart';
import 'package:carenest_mobile/features/auth/login_screen.dart';
import 'package:carenest_mobile/features/auth/new_password_screen.dart';
import 'package:carenest_mobile/features/auth/register_role_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/auth/server_connect_screen.dart';
import 'package:carenest_mobile/features/booking/draft_requests_screen.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/elder/elder_list_screen.dart';
import 'package:carenest_mobile/features/elder/medical_record_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_screen.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/features/home/caregiver_home_screen.dart';
import 'package:carenest_mobile/features/home/home_screen.dart';
import 'package:carenest_mobile/features/home/solo_elder_home_screen.dart';
import 'package:carenest_mobile/features/medication/medication_screen.dart';
import 'package:carenest_mobile/features/notifications/notification_screen.dart';
import 'package:carenest_mobile/features/package/service_package_screen.dart';
import 'package:carenest_mobile/features/package/transaction_history_screen.dart';
import 'package:carenest_mobile/features/profile/profile_screen.dart';
import 'package:carenest_mobile/features/watch/companion_settings_screen.dart';
import 'package:carenest_mobile/features/watch/watch_sos_screen.dart';

/// Định nghĩa tên route và bộ điều hướng tập trung của CareNest.
abstract final class AppRoutes {
  static const String serverConnect = '/server-connect';
  static const String login = '/login';
  static const String registerRole = '/register-role';
  static const String registerFamily = '/register-family';
  static const String registerCaregiver = '/register-caregiver';
  static const String caregiverSubmitProfile = '/caregiver-submit-profile';
  static const String caregiverHome = '/caregiver-home';
  static String caregiverEntry(CareNestSession session) =>
      session.isApprovedCaregiver ? caregiverHome : caregiverProfile;
  static const String forgotPassword = '/forgot-password';
  static const String securityPin = '/security-pin';
  static const String newPassword = '/new-password';
  static const String home = '/home';
  static const String soloElderHome = '/solo-elder-home';
  static const String elders = '/elders';
  static const String medicalRecords = '/medical-records';
  static const String health = '/health';
  static const String camera = '/camera';
  static const String booking = '/booking';
  static const String medication = '/medication';
  static const String emergency = '/emergency';
  static const String watchSos = '/watch-sos';
  static const String notifications = '/notifications';
  static const String servicePackage = '/service-package';
  static const String transactionHistory = '/transaction-history';
  static const String profile = '/profile';
  static const String companionSettings = '/companion-settings';
  static const String caregiverProfile = '/caregiver/profile';
  static const String caregiverRegistrationDocuments =
      '/register/caregiver/documents';

  static Route<dynamic> onGenerateRoute(RouteSettings settings) {
    switch (settings.name) {
      case serverConnect:
        return MaterialPageRoute<void>(
          builder: (_) => const _AdaptiveWatchGuard(
            child: ServerConnectScreen(),
          ),
          settings: settings,
        );
      case login:
        return MaterialPageRoute<void>(
          builder: (_) => const _AdaptiveEntryScreen(),
          settings: settings,
        );
      case watchSos:
        return MaterialPageRoute<void>(
          builder: (_) => const WatchSosScreen(),
          settings: settings,
        );
      case registerRole:
        return MaterialPageRoute<void>(
          builder: (_) => const RegisterRoleScreen(),
          settings: settings,
        );
      case registerFamily:
        return MaterialPageRoute<void>(
          builder: (_) => const FamilyRegisterScreen(),
          settings: settings,
        );
      case registerCaregiver:
        return MaterialPageRoute<void>(
          builder: (_) => const CaregiverRegisterScreen(),
          settings: settings,
        );
      case caregiverSubmitProfile:
        final CareNestSession session = CareNestSession.instance;
        return MaterialPageRoute<void>(
          builder: (_) => _AdaptiveWatchGuard(
            child: CaregiverProfileStepScreen(
              fullName: session.fullName ?? 'Người chăm sóc',
              phone: session.phone ?? '',
            ),
          ),
          settings: settings,
        );
      case caregiverHome:
        return MaterialPageRoute<void>(
          builder: (_) => const _AdaptiveWatchGuard(
            child: CaregiverHomeScreen(),
          ),
          settings: settings,
        );
      case forgotPassword:
        final String? initialPhone = settings.arguments as String?;
        return MaterialPageRoute<void>(
          builder: (_) => ForgotPasswordScreen(initialPhone: initialPhone),
          settings: settings,
        );
      case securityPin:
        final String phoneNumber =
            (settings.arguments as String?) ?? '0912345678';
        return MaterialPageRoute<void>(
          builder: (_) => SecurityPinScreen(phoneNumber: phoneNumber),
          settings: settings,
        );
      case newPassword:
        return MaterialPageRoute<void>(
          builder: (_) => const NewPasswordScreen(),
          settings: settings,
        );
      case home:
        return MaterialPageRoute<void>(
          builder: (_) => const _AdaptiveHomeScreen(),
          settings: settings,
        );
      case soloElderHome:
        return MaterialPageRoute<void>(
          builder: (_) => const _AdaptiveWatchGuard(
            child: SoloElderHomeScreen(),
          ),
          settings: settings,
        );
      case elders:
        return MaterialPageRoute<void>(
          builder: (_) => const ElderListScreen(),
          settings: settings,
        );
      case medicalRecords:
        return MaterialPageRoute<void>(
          builder: (_) => const MedicalRecordScreen(),
          settings: settings,
        );
      case health:
        return MaterialPageRoute<void>(
          builder: (_) => const HealthScreen(),
          settings: settings,
        );
      case camera:
        return MaterialPageRoute<void>(
          builder: (_) => const CameraScreen(),
          settings: settings,
        );
      case booking:
        return MaterialPageRoute<void>(
          builder: (_) => const DraftRequestsScreen(),
          settings: settings,
        );
      case medication:
        return MaterialPageRoute<void>(
          builder: (_) => const MedicationScreen(),
          settings: settings,
        );
      case emergency:
        return MaterialPageRoute<void>(
          builder: (_) => const EmergencyScreen(),
          settings: settings,
        );
      case notifications:
        return MaterialPageRoute<void>(
          builder: (_) => const NotificationScreen(),
          settings: settings,
        );
      case servicePackage:
        return MaterialPageRoute<void>(
          builder: (_) => const ServicePackageScreen(),
          settings: settings,
        );
      case caregiverProfile:
      case caregiverRegistrationDocuments:
        final client = settings.arguments ?? CareNestSession.instance.apiClient;
        return MaterialPageRoute<void>(
          builder: (_) => client is ApiClient
              ? CaregiverProfileScreen(
                  client: client,
                  fromRegistration:
                      settings.name == caregiverRegistrationDocuments,
                )
              : const LoginScreen(),
          settings: settings,
        );
      case transactionHistory:
        return MaterialPageRoute<void>(
          builder: (_) => const TransactionHistoryScreen(),
          settings: settings,
        );
      case profile:
        return MaterialPageRoute<void>(
          builder: (_) => const ProfileScreen(),
          settings: settings,
        );
      case companionSettings:
        return MaterialPageRoute<void>(
          builder: (_) => const CompanionSettingsScreen(),
          settings: settings,
        );
      default:
        return MaterialPageRoute<void>(
          builder: (_) => const _AdaptiveEntryScreen(),
          settings: settings,
        );
    }
  }
}

/// Tự động nhận diện kích thước màn hình:
/// - Wear OS Small Round / Đồng hồ thông minh (màn gần vuông, cạnh ngắn <= 340dp) → mở WatchSosScreen.
/// - Điện thoại bình thường → mở LoginScreen.
class _AdaptiveEntryScreen extends StatelessWidget {
  const _AdaptiveEntryScreen();

  @override
  Widget build(BuildContext context) {
    if (_isWearWatchViewport(context)) {
      return const WatchSosScreen();
    }
    return const LoginScreen();
  }
}

class _AdaptiveHomeScreen extends StatelessWidget {
  const _AdaptiveHomeScreen();

  @override
  Widget build(BuildContext context) {
    if (_isWearWatchViewport(context)) {
      return const WatchSosScreen();
    }
    return const HomeScreen();
  }
}

class _AdaptiveWatchGuard extends StatelessWidget {
  const _AdaptiveWatchGuard({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    if (_isWearWatchViewport(context)) {
      return const WatchSosScreen();
    }
    return child;
  }
}

bool _isWearWatchViewport(BuildContext context) {
  final Size size = MediaQuery.sizeOf(context);
  final double shortest = size.shortestSide;
  final double longest = size.longestSide;
  return shortest > 0 && shortest <= 360 && (longest / shortest) <= 1.25;
}
