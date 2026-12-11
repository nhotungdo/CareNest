import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';

/// Màn hình mở hồ sơ Người chăm sóc sau khi đăng ký hoặc mở lại ứng dụng.
class CaregiverProfileStepScreen extends StatelessWidget {
  const CaregiverProfileStepScreen({
    super.key,
    this.fullName = '',
    this.phone = '',
    this.onSubmitProfile,
  });

  final String fullName;
  final String phone;
  final VoidCallback? onSubmitProfile;

  Future<void> _handleSignOut(BuildContext context) async {
    await CareNestSession.instance.logout();
    if (!context.mounted) return;
    Navigator.of(context).pushNamedAndRemoveUntil(
      AppRoutes.login,
      (_) => false,
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        child: Stack(
          children: [
            Positioned(
              top: 12,
              right: 12,
              child: IconButton(
                key: const ValueKey<String>('caregiver-submit-logout-icon'),
                tooltip: 'Đăng xuất',
                onPressed: () => _handleSignOut(context),
                icon: const Icon(
                  Icons.logout_rounded,
                  color: AppColors.textSecondary,
                  size: 22,
                ),
              ),
            ),
            Center(
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 24),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 360),
                  child: SizedBox(
                    width: double.infinity,
                    height: 54,
                    child: ElevatedButton(
                      key: const ValueKey<String>('caregiver-submit-profile-btn'),
                      onPressed: () {
                        if (onSubmitProfile != null) {
                          onSubmitProfile!();
                          return;
                        }
                        Navigator.of(context).pushNamed(
                          AppRoutes.caregiverRegistrationDocuments,
                          arguments: CareNestSession.instance.apiClient,
                        );
                      },
                      style: ElevatedButton.styleFrom(
                        backgroundColor: AppColors.primary,
                        foregroundColor: Colors.white,
                        elevation: 0,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(16),
                        ),
                        textStyle: AppTextStyles.button,
                      ),
                      child: const Text('Nộp hồ sơ'),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
