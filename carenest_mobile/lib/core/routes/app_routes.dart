import 'package:flutter/material.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/profile/caregiver_profile_screen.dart';

import 'package:carenest_mobile/features/auth/forgot_password_screen.dart';
import 'package:carenest_mobile/features/auth/login_screen.dart';
import 'package:carenest_mobile/features/auth/new_password_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/booking/booking_screen.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_screen.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/features/home/home_screen.dart';
import 'package:carenest_mobile/features/medication/medication_screen.dart';
import 'package:carenest_mobile/features/profile/profile_screen.dart';

/// Định nghĩa tên route và bộ điều hướng tập trung của CareNest.
abstract final class AppRoutes {
  static const String login = '/login';
  static const String forgotPassword = '/forgot-password';
  static const String securityPin = '/security-pin';
  static const String newPassword = '/new-password';
  static const String home = '/home';
  static const String health = '/health';
  static const String camera = '/camera';
  static const String booking = '/booking';
  static const String medication = '/medication';
  static const String emergency = '/emergency';
  static const String profile = '/profile';
  static const String caregiverProfile = '/caregiver/profile';
  static const String caregiverRegistrationDocuments =
      '/register/caregiver/documents';

  static Route<dynamic> onGenerateRoute(RouteSettings settings) {
    switch (settings.name) {
      case login:
        return MaterialPageRoute<void>(
          builder: (_) => const LoginScreen(),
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
            (settings.arguments as String?) ?? '0912 345 678';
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
          builder: (_) => const HomeScreen(),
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
          builder: (_) => const BookingScreen(),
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
      case caregiverProfile:
      case caregiverRegistrationDocuments:
        final client = settings.arguments;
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
      case profile:
        return MaterialPageRoute<void>(
          builder: (_) => const ProfileScreen(),
          settings: settings,
        );
      default:
        return MaterialPageRoute<void>(
          builder: (_) => const LoginScreen(),
          settings: settings,
        );
    }
  }
}
