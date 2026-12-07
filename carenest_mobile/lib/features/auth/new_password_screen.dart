import 'package:flutter/material.dart';

import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình tạo mật khẩu mới và xác nhận lại mật khẩu.
class NewPasswordScreen extends StatefulWidget {
  const NewPasswordScreen({
    super.key,
    this.onSave,
  });

  /// Callback khi người dùng nhấn "Lưu mật khẩu mới" và mật khẩu hợp lệ.
  final void Function(String newPassword)? onSave;

  @override
  State<NewPasswordScreen> createState() => _NewPasswordScreenState();
}

class _NewPasswordScreenState extends State<NewPasswordScreen> {
  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();
  final TextEditingController _newPasswordController = TextEditingController();
  final TextEditingController _confirmPasswordController =
      TextEditingController();

  @override
  void dispose() {
    _newPasswordController.dispose();
    _confirmPasswordController.dispose();
    super.dispose();
  }

  void _handleSave() {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final String newPassword = _newPasswordController.text;
    if (widget.onSave != null) {
      widget.onSave!(newPassword);
      return;
    }

    final ScaffoldMessengerState messenger = ScaffoldMessenger.of(context);
    Navigator.of(context).popUntil((Route<dynamic> route) => route.isFirst);
    messenger
      ..hideCurrentSnackBar()
      ..showSnackBar(
        const SnackBar(
          content: Text('Đã cập nhật mật khẩu mới thành công.'),
          behavior: SnackBarBehavior.floating,
        ),
      );
  }

  @override
  Widget build(BuildContext context) {
    return AuthFlowScaffold(
      badgeIcon: Icons.lock_reset_rounded,
      title: 'Tạo mật khẩu mới',
      subtitle: const Text(
        'Nhập mật khẩu mới dễ nhớ và xác nhận lại để hoàn tất.',
      ),
      cardChild: Form(
        key: _formKey,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            const AuthFieldLabel('Mật khẩu mới'),
            const SizedBox(height: 8),
            AuthPasswordField(
              controller: _newPasswordController,
              textInputAction: TextInputAction.next,
              autofillHints: const [AutofillHints.newPassword],
            ),
            const SizedBox(height: 18),
            const AuthFieldLabel('Nhập lại mật khẩu'),
            const SizedBox(height: 8),
            AuthPasswordField(
              controller: _confirmPasswordController,
              textInputAction: TextInputAction.done,
              autofillHints: const [AutofillHints.newPassword],
              onFieldSubmitted: (_) => _handleSave(),
              validator: (String? value) {
                if (value == null || value.isEmpty) {
                  return 'Vui lòng nhập lại mật khẩu';
                }
                if (value != _newPasswordController.text) {
                  return 'Mật khẩu nhập lại không khớp';
                }
                return null;
              },
            ),
            const SizedBox(height: 18),
            AuthPrimaryButton(
              label: 'Lưu mật khẩu mới',
              onPressed: _handleSave,
            ),
          ],
        ),
      ),
    );
  }
}
