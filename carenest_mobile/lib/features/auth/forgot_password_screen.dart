import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/auth/new_password_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình quên mật khẩu để nhập số điện thoại nhận mã xác minh OTP.
class ForgotPasswordScreen extends StatefulWidget {
  const ForgotPasswordScreen({
    super.key,
    this.initialPhone,
    this.onSubmit,
  });

  /// Số điện thoại điền sẵn (nếu có).
  final String? initialPhone;

  /// Callback khi người dùng nhấn "Gửi mã xác minh" và số điện thoại hợp lệ.
  final void Function(String phone)? onSubmit;

  @override
  State<ForgotPasswordScreen> createState() => _ForgotPasswordScreenState();
}

class _ForgotPasswordScreenState extends State<ForgotPasswordScreen> {
  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();
  late final TextEditingController _phoneController;
  bool _sending = false;

  @override
  void initState() {
    super.initState();
    _phoneController = TextEditingController(text: widget.initialPhone ?? '');
  }

  @override
  void dispose() {
    _phoneController.dispose();
    super.dispose();
  }

  Future<void> _handleSubmit() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final String phone = _phoneController.text.trim();
    if (widget.onSubmit != null) {
      widget.onSubmit!(phone);
      return;
    }

    if (_sending) return;
    setState(() => _sending = true);
    try {
      await CareNestSession.instance.sendForgotPasswordOtp(phone);
      if (!mounted) return;
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (BuildContext pinContext) => SecurityPinScreen(
            phoneNumber: phone,
            helperHint:
                'Mã OTP 6 số ngẫu nhiên đã được gửi về Terminal trên Visual Studio Code.',
            onVerify: (String pin) async {
              await CareNestSession.instance.verifyForgotPasswordOtp(
                phone: phone,
                otpCode: pin,
              );
              if (!pinContext.mounted) return;
              Navigator.of(pinContext).push(
                MaterialPageRoute<void>(
                  builder: (_) => NewPasswordScreen(
                    phone: phone,
                    otpCode: pin,
                  ),
                ),
              );
            },
            onResend: () async {
              await CareNestSession.instance.sendForgotPasswordOtp(phone);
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
          SnackBar(content: Text(e.message), behavior: SnackBarBehavior.floating),
        );
    } finally {
      if (mounted) {
        setState(() => _sending = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return AuthFlowScaffold(
      badgeIcon: Icons.sms_outlined,
      title: 'Quên mật khẩu',
      subtitle: const Text.rich(
        TextSpan(
          children: [
            TextSpan(
              text: 'Nhập số điện thoại đã đăng ký, hệ thống sẽ gửi mã OTP ',
            ),
            TextSpan(
              text: 'gồm 6 số',
              style: TextStyle(
                fontWeight: FontWeight.w600,
                color: AppColors.textPrimary,
              ),
            ),
            TextSpan(text: ' về Terminal.'),
          ],
        ),
      ),
      cardChild: Form(
        key: _formKey,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            const AuthFieldLabel('Số điện thoại nhận mã'),
            const SizedBox(height: 8),
            AuthPhoneField(
              controller: _phoneController,
              textInputAction: TextInputAction.done,
              onFieldSubmitted: (_) => _handleSubmit(),
            ),
            const SizedBox(height: 18),
            AuthPrimaryButton(
              label: _sending ? 'Đang gửi mã OTP...' : 'Gửi mã xác minh',
              onPressed: _sending ? () {} : _handleSubmit,
            ),
          ],
        ),
      ),
    );
  }
}
