import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/auth/caregiver_profile_step_screen.dart';
import 'package:carenest_mobile/features/auth/family_register_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Bước 1 của Đăng ký Người chăm sóc (Khôi · UC-01):
/// Chỉ nhập thông tin tài khoản, số điện thoại 10 số và mật khẩu + xác thực OTP ngẫu nhiên trên Terminal VS Code.
/// Sau khi đăng ký hoàn tất sẽ chuyển sang màn hình mới chỉ có nút "Nộp hồ sơ" (để merge với code UC-06 sau).
class CaregiverRegisterScreen extends StatefulWidget {
  const CaregiverRegisterScreen({
    super.key,
    this.onSubmitOverride,
  });

  final Future<void> Function(Map<String, dynamic> payload)? onSubmitOverride;

  @override
  State<CaregiverRegisterScreen> createState() =>
      _CaregiverRegisterScreenState();
}

class _CaregiverRegisterScreenState extends State<CaregiverRegisterScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();
  final TextEditingController _fullNameCtrl = TextEditingController();
  final TextEditingController _phoneCtrl = TextEditingController();
  final TextEditingController _passwordCtrl = TextEditingController();
  final TextEditingController _confirmPasswordCtrl = TextEditingController();

  bool _submitting = false;

  @override
  void dispose() {
    _fullNameCtrl.dispose();
    _phoneCtrl.dispose();
    _passwordCtrl.dispose();
    _confirmPasswordCtrl.dispose();
    super.dispose();
  }

  Future<void> _handleContinue() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final String fullName = _fullNameCtrl.text.trim();
    final String cleanPhone = _phoneCtrl.text.trim();

    final Map<String, dynamic> payload = <String, dynamic>{
      'fullName': fullName,
      'phone': cleanPhone,
      'password': _passwordCtrl.text,
      'accountType': 'CAREGIVER',
    };

    setState(() => _submitting = true);
    try {
      if (widget.onSubmitOverride != null) {
        await widget.onSubmitOverride!(payload);
        if (!mounted) return;
        Navigator.of(context).pushAndRemoveUntil(
          MaterialPageRoute<void>(
            builder: (_) => CaregiverProfileStepScreen(
              fullName: fullName,
              phone: cleanPhone,
            ),
          ),
          (_) => false,
        );
        return;
      }

      // Bước 1: Gửi mã OTP 6 số ngẫu nhiên về Terminal Visual Studio Code
      await CareNestSession.instance.sendRegisterOtp(
        phone: cleanPhone,
        accountType: 'CAREGIVER',
      );
      if (!mounted) return;

      // Bước 2: Mở màn hình nhập OTP 6 số -> đăng ký & chuyển tới màn hình chỉ có nút "Nộp hồ sơ"
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (BuildContext pinContext) => SecurityPinScreen(
            phoneNumber: cleanPhone,
            helperHint:
                'Mã OTP 6 số ngẫu nhiên đã được gửi về Terminal trên Visual Studio Code.',
            onVerify: (String pin) async {
              await CareNestSession.instance.registerMobile(
                <String, dynamic>{...payload, 'otpCode': pin},
              );
              if (!pinContext.mounted) return;
              Navigator.of(pinContext).pushAndRemoveUntil(
                MaterialPageRoute<void>(
                  builder: (_) => CaregiverProfileStepScreen(
                    fullName: fullName,
                    phone: cleanPhone,
                  ),
                ),
                (_) => false,
              );
            },
            onResend: () async {
              await CareNestSession.instance.sendRegisterOtp(
                phone: cleanPhone,
                accountType: 'CAREGIVER',
              );
              if (!pinContext.mounted) return;
              ScaffoldMessenger.of(pinContext)
                ..hideCurrentSnackBar()
                ..showSnackBar(
                  const SnackBar(
                    content: Text(
                      'Đã gửi mã OTP 6 số mới về Terminal Visual Studio Code.',
                    ),
                    behavior: SnackBarBehavior.floating,
                  ),
                );
            },
          ),
        ),
      );
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            content: Text(e.message),
            behavior: SnackBarBehavior.floating,
          ),
        );
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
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
            height: 38,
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
    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        body: SafeArea(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 20, 16, 24),
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 440),
                child: Form(
                  key: _formKey,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      _buildTopBar(),
                      const SizedBox(height: 16),
                      const Text(
                        'Đối tác Người chăm sóc · Bước 1 · Thông tin tài khoản',
                        style: TextStyle(
                          fontSize: 13,
                          fontWeight: FontWeight.w700,
                          color: AppColors.primary,
                        ),
                      ),
                      const SizedBox(height: 4),
                      const Text(
                        'Đăng ký Người chăm sóc',
                        style: AppTextStyles.heading1,
                      ),
                      const SizedBox(height: 4),
                      const Text(
                        'Nhập số điện thoại 10 số, mật khẩu và thông tin tài khoản. Nhấn Tiếp tục để xác thực OTP và chuyển sang bước nộp hồ sơ.',
                        style: AppTextStyles.subtitle,
                      ),
                      const SizedBox(height: 18),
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
                              '1. Thông tin tài khoản',
                              style: AppTextStyles.heading2,
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Họ và tên'),
                            const SizedBox(height: 6),
                            TextFormField(
                              controller: _fullNameCtrl,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: 'Nguyễn Thị Hoa',
                                prefixIcon: Icons.person_outline_rounded,
                              ),
                              validator: (String? v) =>
                                  (v == null || v.trim().isEmpty)
                                      ? 'Vui lòng nhập họ và tên'
                                      : null,
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Số điện thoại'),
                            const SizedBox(height: 6),
                            AuthPhoneField(controller: _phoneCtrl),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Mật khẩu'),
                            const SizedBox(height: 6),
                            AuthPasswordField(
                              controller: _passwordCtrl,
                              textInputAction: TextInputAction.next,
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Nhập lại mật khẩu'),
                            const SizedBox(height: 6),
                            AuthPasswordField(
                              controller: _confirmPasswordCtrl,
                              onFieldSubmitted: (_) => _handleContinue(),
                              validator: (String? value) {
                                if (value == null || value.isEmpty) {
                                  return 'Vui lòng nhập lại mật khẩu';
                                }
                                if (value != _passwordCtrl.text) {
                                  return 'Mật khẩu nhập lại không khớp';
                                }
                                return null;
                              },
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 18),
                      SizedBox(
                        width: double.infinity,
                        height: 52,
                        child: ElevatedButton(
                          onPressed: _submitting ? () {} : _handleContinue,
                          style: ElevatedButton.styleFrom(
                            backgroundColor: AppColors.primary,
                            foregroundColor: Colors.white,
                            elevation: 0,
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(16),
                            ),
                            textStyle: AppTextStyles.button,
                          ),
                          child: Row(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Text(
                                _submitting
                                    ? 'Đang gửi mã OTP...'
                                    : 'Tiếp tục',
                              ),
                              if (!_submitting) ...[
                                const SizedBox(width: 8),
                                const Icon(
                                  Icons.arrow_forward_rounded,
                                  size: 20,
                                ),
                              ],
                            ],
                          ),
                        ),
                      ),
                      const SizedBox(height: 16),
                      Center(
                        child: Column(
                          children: [
                            Wrap(
                              alignment: WrapAlignment.center,
                              crossAxisAlignment: WrapCrossAlignment.center,
                              children: [
                                const Text(
                                  'Đã có tài khoản Người chăm sóc? ',
                                  style: TextStyle(
                                    fontSize: 14,
                                    color: AppColors.textSecondary,
                                  ),
                                ),
                                GestureDetector(
                                  onTap: () => Navigator.of(context)
                                      .popUntil((Route<dynamic> r) => r.isFirst),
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
                            const SizedBox(height: 8),
                            GestureDetector(
                              onTap: () {
                                Navigator.of(context).pushReplacement(
                                  MaterialPageRoute<void>(
                                    builder: (_) =>
                                        const FamilyRegisterScreen(),
                                  ),
                                );
                              },
                              child: const Text(
                                'Đăng ký tài khoản Người cao tuổi →',
                                textAlign: TextAlign.center,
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
            ),
          ),
        ),
      ),
    );
  }
}
