import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';

/// Root widget cấu hình theme và tự động điều hướng theo vai trò phiên tài khoản trong Cache:
/// - CAREGIVER -> Trang chủ sau duyệt hoặc hồ sơ tuyển dụng
/// - ELDER (Người già cô đơn, không có family member) -> Giao diện riêng của Người cao tuổi
/// - FAMILY_MEMBER (Có thành viên gia đình) -> Giao diện Gia đình chuẩn Figma gốc
class CareNestApp extends StatelessWidget {
  const CareNestApp({
    super.key,
    this.requireServerConnectFirst = false,
  });

  /// Khi chạy app thực tế (`main.dart`), mở màn hình cấu hình/kết nối IP Backend trước khi vào Đăng nhập.
  final bool requireServerConnectFirst;

  @override
  Widget build(BuildContext context) {
    final CareNestSession session = CareNestSession.instance;
    final String startRoute = !session.isAuthenticated
        ? (requireServerConnectFirst
            ? AppRoutes.serverConnect
            : AppRoutes.login)
        : session.isCaregiver
            ? AppRoutes.caregiverEntry(session)
            : session.isSoloElder
                ? AppRoutes.soloElderHome
                : AppRoutes.home;

    return MaterialApp(
      title: 'CareNest',
      debugShowCheckedModeBanner: false,
      locale: const Locale('vi', 'VN'),
      supportedLocales: const <Locale>[
        Locale('vi', 'VN'),
        Locale('en', 'US'),
      ],
      localizationsDelegates: const <LocalizationsDelegate<dynamic>>[
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
      ],
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(
          seedColor: AppColors.primary,
        ),
        scaffoldBackgroundColor: AppColors.background,
        useMaterial3: true,
      ),
      initialRoute: startRoute,
      onGenerateRoute: AppRoutes.onGenerateRoute,
    );
  }
}
