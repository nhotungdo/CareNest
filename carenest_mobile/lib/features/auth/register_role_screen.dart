import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/features/auth/caregiver_register_screen.dart';
import 'package:carenest_mobile/features/auth/elder_register_screen.dart';
import 'package:carenest_mobile/features/auth/family_register_screen.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Bước 1 của UC-01: Chọn vai trò đăng ký (Người cao tuổi vs Đối tác Người chăm sóc) theo Figma 75:2.
class RegisterRoleScreen extends StatefulWidget {
  const RegisterRoleScreen({super.key});

  @override
  State<RegisterRoleScreen> createState() => _RegisterRoleScreenState();
}

class _RegisterRoleScreenState extends State<RegisterRoleScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  String _selectedRole = 'FAMILY_MEMBER';

  void _continueToForm() {
    final Widget destination = switch (_selectedRole) {
      'FAMILY_MEMBER' => const FamilyRegisterScreen(),
      'ELDER' => const ElderRegisterScreen(),
      _ => const CaregiverRegisterScreen(),
    };
    Navigator.of(context).push(
      MaterialPageRoute<void>(builder: (_) => destination),
    );
  }

  Widget _buildTopBar() {
    return Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        const AuthBackButton(),
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: AppColors.cardBorder, width: 1),
            boxShadow: const [
              BoxShadow(
                color: AppColors.shadow,
                blurRadius: 8,
                offset: Offset(0, 2),
              ),
            ],
          ),
          child: Image.asset(
            _logoAssetPath,
            height: 40,
            fit: BoxFit.contain,
            semanticLabel: 'CareNest',
          ),
        ),
        const SizedBox(width: 40),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final bool isFamily = _selectedRole == 'FAMILY_MEMBER';
    final bool isElder = _selectedRole == 'ELDER';
    final IconData dropdownIcon = isFamily
        ? Icons.family_restroom_rounded
        : isElder
            ? Icons.elderly_rounded
            : Icons.volunteer_activism_rounded;
    final IconData previewIcon = isFamily
        ? Icons.favorite_border_rounded
        : isElder
            ? Icons.elderly_rounded
            : Icons.badge_outlined;
    final String previewTitle = isFamily
        ? 'Tài khoản Người giám hộ'
        : isElder
            ? 'Tài khoản Người cao tuổi'
            : 'Tài khoản Đối tác Người chăm sóc';
    final String previewDesc = isFamily
        ? 'Đăng ký tài khoản Người giám hộ để quản lý hồ sơ Người cao tuổi & kết nối Đồng hồ thông minh AI.'
        : isElder
            ? 'Người cao tuổi tự đăng ký tài khoản độc lập, không cần Người giám hộ, theo dõi sức khỏe và đặt lịch chăm sóc trực tiếp.'
            : 'Nhập số điện thoại 10 số, mật khẩu và xác thực OTP, sau đó chuyển sang màn hình nộp hồ sơ.';

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        child: LayoutBuilder(
          builder: (BuildContext context, BoxConstraints constraints) {
            return SingleChildScrollView(
              padding: const EdgeInsets.fromLTRB(16, 20, 16, 20),
              child: Center(
                child: ConstrainedBox(
                  constraints: BoxConstraints(
                    maxWidth: 440,
                    minHeight: constraints.maxHeight - 40,
                  ),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      _buildTopBar(),
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 28),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Text(
                              'Bước 1 · Chọn vai trò',
                              style: TextStyle(
                                fontSize: 13,
                                fontWeight: FontWeight.w700,
                                color: AppColors.primary,
                              ),
                            ),
                            const SizedBox(height: 6),
                            const Text(
                              'Bạn muốn đăng\nký tài khoản nào?',
                              style: AppTextStyles.heading1,
                            ),
                            const SizedBox(height: 6),
                            const Text(
                              'Chọn vai trò phù hợp để mở đúng biểu mẫu đăng ký hồ sơ.',
                              style: AppTextStyles.subtitle,
                            ),
                            const SizedBox(height: 20),
                            Container(
                              padding: const EdgeInsets.all(17),
                              decoration: BoxDecoration(
                                color: AppColors.card,
                                borderRadius: BorderRadius.circular(20),
                                border: Border.all(
                                  color: AppColors.cardBorder,
                                  width: 1,
                                ),
                                boxShadow: const [
                                  BoxShadow(
                                    color: AppColors.shadow,
                                    blurRadius: 10,
                                    offset: Offset(0, 3),
                                  ),
                                ],
                              ),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.stretch,
                                children: [
                                  const Text(
                                    'Vai trò sử dụng',
                                    style: AppTextStyles.fieldLabel,
                                  ),
                                  const SizedBox(height: 8),
                                  DropdownButtonFormField<String>(
                                    key: const ValueKey<String>(
                                      'role-dropdown',
                                    ),
                                    initialValue: _selectedRole,
                                    isExpanded: true,
                                    decoration: buildAuthInputDecoration(
                                      context: context,
                                      hintText: 'Chọn vai trò sử dụng',
                                      prefixIcon: dropdownIcon,
                                    ),
                                    items: const [
                                      DropdownMenuItem<String>(
                                        value: 'FAMILY_MEMBER',
                                        child: Text(
                                          'Người giám hộ (Đăng ký theo dõi Người cao tuổi)',
                                          overflow: TextOverflow.ellipsis,
                                        ),
                                      ),
                                      DropdownMenuItem<String>(
                                        value: 'ELDER',
                                        child: Text(
                                          'Người cao tuổi (Tự đăng ký tài khoản)',
                                          overflow: TextOverflow.ellipsis,
                                        ),
                                      ),
                                      DropdownMenuItem<String>(
                                        value: 'CAREGIVER',
                                        child: Text(
                                          'Đối tác Người chăm sóc (Nhận việc)',
                                          overflow: TextOverflow.ellipsis,
                                        ),
                                      ),
                                    ],
                                    onChanged: (String? value) {
                                      if (value != null) {
                                        setState(() => _selectedRole = value);
                                      }
                                    },
                                  ),
                                  const SizedBox(height: 16),
                                  Container(
                                    padding: const EdgeInsets.all(12),
                                    decoration: BoxDecoration(
                                      color: const Color(0xFFF1F4F3),
                                      borderRadius: BorderRadius.circular(16),
                                    ),
                                    child: Row(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Container(
                                          width: 44,
                                          height: 44,
                                          decoration: BoxDecoration(
                                            color: AppColors.mintBadge,
                                            borderRadius: BorderRadius.circular(
                                              16,
                                            ),
                                          ),
                                          alignment: Alignment.center,
                                          child: Icon(
                                            previewIcon,
                                            color: AppColors.primary,
                                            size: 23,
                                          ),
                                        ),
                                        const SizedBox(width: 12),
                                        Expanded(
                                          child: Column(
                                            crossAxisAlignment:
                                                CrossAxisAlignment.start,
                                            children: [
                                              Text(
                                                previewTitle,
                                                style: AppTextStyles.heading2,
                                              ),
                                              const SizedBox(height: 4),
                                              Text(
                                                previewDesc,
                                                style: AppTextStyles.subtitle,
                                              ),
                                            ],
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                  const SizedBox(height: 16),
                                  SizedBox(
                                    height: 52,
                                    child: ElevatedButton(
                                      onPressed: _continueToForm,
                                      style: ElevatedButton.styleFrom(
                                        backgroundColor: AppColors.primary,
                                        foregroundColor: Colors.white,
                                        elevation: 0,
                                        shape: RoundedRectangleBorder(
                                          borderRadius: BorderRadius.circular(
                                            16,
                                          ),
                                        ),
                                        textStyle: AppTextStyles.button,
                                      ),
                                      child: const Row(
                                        mainAxisAlignment:
                                            MainAxisAlignment.center,
                                        children: [
                                          Text('Tiếp tục đăng ký'),
                                          SizedBox(width: 8),
                                          Icon(
                                            Icons.arrow_forward_rounded,
                                            size: 20,
                                          ),
                                        ],
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                      ),
                      Padding(
                        padding: const EdgeInsets.only(top: 12),
                        child: Wrap(
                          alignment: WrapAlignment.center,
                          crossAxisAlignment: WrapCrossAlignment.center,
                          children: [
                            const Text(
                              'Đã có tài khoản? ',
                              style: TextStyle(
                                fontSize: 14,
                                color: AppColors.textSecondary,
                              ),
                            ),
                            GestureDetector(
                              onTap: () => Navigator.of(context).maybePop(),
                              behavior: HitTestBehavior.opaque,
                              child: const Text(
                                'Đăng nhập',
                                style: TextStyle(
                                  fontSize: 13.5,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.primary,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}
