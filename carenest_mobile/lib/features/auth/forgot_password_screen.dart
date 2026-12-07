import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình quên mật khẩu để nhập số điện thoại nhận mã xác minh SMS.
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

  void _handleSubmit() {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final String phone = _phoneController.text.trim();
    if (widget.onSubmit != null) {
      widget.onSubmit!(phone);
      return;
    }

    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => SecurityPinScreen(phoneNumber: phone),
      ),
    );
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
              text: 'Nhập số điện thoại đã đăng ký, chúng tôi sẽ gửi mã xác minh ',
            ),
            TextSpan(
              text: 'gồm 6 số',
              style: TextStyle(
                fontWeight: FontWeight.w600,
                color: AppColors.textPrimary,
              ),
            ),
            TextSpan(text: ' qua tin nhắn SMS.'),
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
              label: 'Gửi mã xác minh',
              onPressed: _handleSubmit,
            ),
          ],
        ),
      ),
    );
  }
}
