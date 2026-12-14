import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';

final RegExp _vietnameseNameRegExp = RegExp(
  r'^[\p{L}]+(?:\s+[\p{L}]+)*$',
  unicode: true,
);

/// Kiểm tra họ tên theo chuẩn tiếng Việt (chỉ chữ cái và khoảng trắng).
String? validateVietnameseName(String? value, {String label = 'Họ và tên'}) {
  final String normalized = (value ?? '').trim().replaceAll(RegExp(r'\s+'), ' ');
  if (normalized.isEmpty) {
    return 'Vui lòng nhập $label';
  }
  if (normalized.length < 2 || normalized.length > 120) {
    return '$label phải từ 2 đến 120 ký tự';
  }
  if (!_vietnameseNameRegExp.hasMatch(normalized)) {
    return '$label chỉ được chứa chữ cái tiếng Việt và khoảng trắng';
  }
  return null;
}

/// Tạo [InputDecoration] chuẩn cho các trường nhập liệu xác thực.
InputDecoration buildAuthInputDecoration({
  required BuildContext context,
  required String hintText,
  IconData? prefixIcon,
  Widget? suffixIcon,
  double borderRadius = 10,
}) {
  final BorderRadius radius = BorderRadius.all(Radius.circular(borderRadius));
  final Color errorColor = Theme.of(context).colorScheme.error;

  return InputDecoration(
    hintText: hintText,
    hintStyle: AppTextStyles.inputHint,
    filled: true,
    fillColor: AppColors.card,
    isDense: true,
    contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
    prefixIcon: prefixIcon == null
        ? null
        : Padding(
            padding: const EdgeInsets.only(left: 14, right: 10),
            child: Icon(
              prefixIcon,
              size: 20,
              color: AppColors.textSecondary,
            ),
          ),
    prefixIconConstraints: prefixIcon == null
        ? null
        : const BoxConstraints(
            minWidth: 44,
            minHeight: 48,
          ),
    suffixIcon: suffixIcon,
    suffixIconConstraints: const BoxConstraints(
      minWidth: 44,
      minHeight: 48,
    ),
    border: OutlineInputBorder(
      borderRadius: radius,
      borderSide: const BorderSide(color: AppColors.inputBorder, width: 1),
    ),
    enabledBorder: OutlineInputBorder(
      borderRadius: radius,
      borderSide: const BorderSide(color: AppColors.inputBorder, width: 1),
    ),
    focusedBorder: OutlineInputBorder(
      borderRadius: radius,
      borderSide: const BorderSide(color: AppColors.primary, width: 1.5),
    ),
    errorBorder: OutlineInputBorder(
      borderRadius: radius,
      borderSide: BorderSide(color: errorColor, width: 1),
    ),
    focusedErrorBorder: OutlineInputBorder(
      borderRadius: radius,
      borderSide: BorderSide(color: errorColor, width: 1.5),
    ),
  );
}

/// Nhãn trường nhập liệu trong thẻ form.
class AuthFieldLabel extends StatelessWidget {
  const AuthFieldLabel(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) {
    return Text(text, style: AppTextStyles.fieldLabel);
  }
}

/// Thẻ nền trắng có viền mảnh và bóng nhẹ cho biểu mẫu xác thực.
class AuthCard extends StatelessWidget {
  const AuthCard({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.fromLTRB(20, 22, 20, 22),
  });

  final Widget child;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: padding,
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppColors.cardBorder, width: 1),
        boxShadow: const [
          BoxShadow(
            color: AppColors.shadow,
            blurRadius: 12,
            offset: Offset(0, 4),
          ),
        ],
      ),
      child: child,
    );
  }
}

/// Nút quay lại hình tròn màu trắng ở góc trên bên trái.
class AuthBackButton extends StatelessWidget {
  const AuthBackButton({
    super.key,
    this.onPressed,
  });

  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppColors.card,
      shape: const CircleBorder(
        side: BorderSide(color: AppColors.cardBorder, width: 1),
      ),
      elevation: 0,
      child: InkWell(
        onTap: onPressed ?? () => Navigator.of(context).maybePop(),
        customBorder: const CircleBorder(),
        child: Container(
          width: 40,
          height: 40,
          decoration: const BoxDecoration(
            shape: BoxShape.circle,
            boxShadow: [
              BoxShadow(
                color: AppColors.shadow,
                blurRadius: 8,
                offset: Offset(0, 2),
              ),
            ],
          ),
          alignment: Alignment.center,
          child: const Icon(
            Icons.arrow_back_rounded,
            size: 20,
            color: AppColors.textPrimary,
          ),
        ),
      ),
    );
  }
}

/// Ô biểu tượng nền xanh bạc hà bo góc ở phần đầu trang.
class AuthIconBadge extends StatelessWidget {
  const AuthIconBadge({
    super.key,
    required this.icon,
  });

  final IconData icon;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 52,
      height: 52,
      decoration: BoxDecoration(
        color: AppColors.mintBadge,
        borderRadius: BorderRadius.circular(14),
      ),
      alignment: Alignment.center,
      child: Icon(
        icon,
        size: 26,
        color: AppColors.primary,
      ),
    );
  }
}

/// Nút hành động chính toàn chiều rộng.
class AuthPrimaryButton extends StatelessWidget {
  const AuthPrimaryButton({
    super.key,
    required this.label,
    required this.onPressed,
  });

  final String label;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      height: 50,
      child: ElevatedButton(
        onPressed: onPressed,
        style: ElevatedButton.styleFrom(
          backgroundColor: AppColors.primary,
          foregroundColor: Colors.white,
          elevation: 0,
          shadowColor: Colors.transparent,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(10),
          ),
          textStyle: AppTextStyles.button,
        ),
        child: Text(label),
      ),
    );
  }
}

/// Trường nhập số điện thoại chuẩn với icon và kiểm tra hợp lệ.
class AuthPhoneField extends StatelessWidget {
  const AuthPhoneField({
    super.key,
    required this.controller,
    this.hintText = '0912345678',
    this.borderRadius = 10,
    this.textInputAction = TextInputAction.next,
    this.onFieldSubmitted,
  });

  final TextEditingController controller;
  final String hintText;
  final double borderRadius;
  final TextInputAction textInputAction;
  final ValueChanged<String>? onFieldSubmitted;

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: controller,
      keyboardType: TextInputType.phone,
      textInputAction: textInputAction,
      autofillHints: const [AutofillHints.telephoneNumber],
      onFieldSubmitted: onFieldSubmitted,
      inputFormatters: [
        TextInputFormatter.withFunction((
          TextEditingValue oldValue,
          TextEditingValue newValue,
        ) {
          final String digits = newValue.text.replaceAll(RegExp(r'\D'), '');
          final String capped =
              digits.length > 10 ? digits.substring(0, 10) : digits;
          return TextEditingValue(
            text: capped,
            selection: TextSelection.collapsed(offset: capped.length),
          );
        }),
      ],
      style: AppTextStyles.inputText,
      decoration: buildAuthInputDecoration(
        context: context,
        hintText: hintText,
        prefixIcon: Icons.phone_outlined,
        borderRadius: borderRadius,
      ),
      validator: (String? value) {
        final String digits = (value ?? '').trim();
        if (digits.isEmpty) {
          return 'Vui lòng nhập số điện thoại';
        }
        if (!RegExp(r'^0\d{9}$').hasMatch(digits)) {
          return 'Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số';
        }
        return null;
      },
    );
  }
}

/// Trường nhập mật khẩu có nút ẩn/hiện độc lập.
class AuthPasswordField extends StatefulWidget {
  const AuthPasswordField({
    super.key,
    required this.controller,
    this.hintText = '12345678',
    this.borderRadius = 10,
    this.textInputAction = TextInputAction.done,
    this.autofillHints = const [AutofillHints.password],
    this.onFieldSubmitted,
    this.validator,
  });

  final TextEditingController controller;
  final String hintText;
  final double borderRadius;
  final TextInputAction textInputAction;
  final Iterable<String>? autofillHints;
  final ValueChanged<String>? onFieldSubmitted;
  final FormFieldValidator<String>? validator;

  @override
  State<AuthPasswordField> createState() => _AuthPasswordFieldState();
}

class _AuthPasswordFieldState extends State<AuthPasswordField> {
  bool _obscureText = true;

  void _toggleVisibility() {
    setState(() {
      _obscureText = !_obscureText;
    });
  }

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: widget.controller,
      obscureText: _obscureText,
      textInputAction: widget.textInputAction,
      autofillHints: widget.autofillHints,
      onFieldSubmitted: widget.onFieldSubmitted,
      style: AppTextStyles.inputText,
      decoration: buildAuthInputDecoration(
        context: context,
        hintText: widget.hintText,
        prefixIcon: Icons.lock_outline_rounded,
        borderRadius: widget.borderRadius,
        suffixIcon: IconButton(
          onPressed: _toggleVisibility,
          tooltip: _obscureText ? 'Hiện mật khẩu' : 'Ẩn mật khẩu',
          splashRadius: 20,
          icon: Icon(
            _obscureText
                ? Icons.visibility_outlined
                : Icons.visibility_off_outlined,
            size: 20,
            color: AppColors.textSecondary,
          ),
        ),
      ),
      validator: widget.validator ??
          (String? value) {
            if (value == null || value.isEmpty) {
              return 'Vui lòng nhập mật khẩu';
            }
            if (value.length < 8) {
              return 'Mật khẩu phải có ít nhất 8 ký tự';
            }
            return null;
          },
    );
  }
}

/// Khung bố cục chuẩn cho các màn hình khôi phục mật khẩu.
class AuthFlowScaffold extends StatelessWidget {
  const AuthFlowScaffold({
    super.key,
    required this.badgeIcon,
    required this.title,
    required this.subtitle,
    required this.cardChild,
    this.onBack,
  });

  final IconData badgeIcon;
  final String title;
  final Widget subtitle;
  final Widget cardChild;
  final VoidCallback? onBack;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        body: SafeArea(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 440),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    AuthBackButton(onPressed: onBack),
                    const SizedBox(height: 22),
                    AuthIconBadge(icon: badgeIcon),
                    const SizedBox(height: 18),
                    Text(title, style: AppTextStyles.heading1),
                    const SizedBox(height: 8),
                    DefaultTextStyle(
                      style: AppTextStyles.subtitle,
                      child: subtitle,
                    ),
                    const SizedBox(height: 24),
                    AuthCard(child: cardChild),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
