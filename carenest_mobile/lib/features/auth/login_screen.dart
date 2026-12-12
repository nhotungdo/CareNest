import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/auth/auth_service.dart';
import 'package:carenest_mobile/features/auth/forgot_password_screen.dart';
import 'package:carenest_mobile/features/auth/register_role_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình đăng nhập bằng số điện thoại 10 số + mật khẩu + OTP ngẫu nhiên về Terminal VS Code (UC-02 · Figma 46:121).
class LoginScreen extends StatefulWidget {
  const LoginScreen({
    super.key,
    this.onLogin,
    this.onForgotPassword,
    this.onRegister,
  });

  /// Callback khi người dùng nhấn nút Đăng nhập và biểu mẫu hợp lệ.
  final void Function(String phone, String password)? onLogin;

  /// Callback khi người dùng nhấn "Quên mật khẩu?".
  final VoidCallback? onForgotPassword;

  /// Callback khi người dùng nhấn "Đăng ký bằng SĐT".
  final VoidCallback? onRegister;

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();
  final TextEditingController _phoneController = TextEditingController();
  final TextEditingController _passwordController = TextEditingController();
  bool _isLoading = false;
  bool _caregiver = false;
  bool _signingIn = false;

  Future<void> _loginCaregiver(String phone, String password) async {
    if (_signingIn) return;
    setState(() => _signingIn = true);
    final session = CareNestSession.instance;
    final client = session.apiClient;
    try {
      await AuthService(apiClient: client).authenticate(
        identifier: phone,
        password: password,
        accountType: 'CAREGIVER',
      );
      await session.signInCaregiver(token: client.authToken!, identifier: phone);
      if (!mounted) return;
      if (!session.isAuthenticated) {
        throw const ApiException(message: 'Phiên đăng nhập không hợp lệ.');
      }
      _passwordController.clear();
      const previewRegistration =
          kDebugMode && bool.fromEnvironment('CARENEST_TEST_UC06_REGISTRATION');
      if (previewRegistration && !session.isApprovedCaregiver) {
        await Navigator.of(context).pushNamed<void>(
          AppRoutes.caregiverRegistrationDocuments,
          arguments: client,
        );
      } else {
        Navigator.of(context).pushNamedAndRemoveUntil(
          AppRoutes.caregiverEntry(session),
          (_) => false,
        );
      }
    } catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            error is ApiException
                ? error.message
                : 'Không thể kết nối máy chủ.',
          ),
        ),
      );
    } finally {
      client.close();
      if (mounted) setState(() => _signingIn = false);
    }
  }

  @override
  void dispose() {
    _phoneController.dispose();
    _passwordController.dispose();
    super.dispose();
  }

  Future<void> _handleSubmit() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final String phone = _phoneController.text.trim();
    final String password = _passwordController.text;

    if (widget.onLogin != null) {
      widget.onLogin!(phone, password);
      return;
    }

    if (_caregiver) {
      await _loginCaregiver(phone, password);
      return;
    }

    if (_isLoading) return;
    setState(() => _isLoading = true);
    try {
      await CareNestSession.instance.requestMobileLoginOtp(
        phone: phone,
        password: password,
      );
      if (!mounted) return;
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (BuildContext pinContext) => SecurityPinScreen(
            phoneNumber: phone,
            helperHint:
                'Mã OTP 6 số ngẫu nhiên đã được gửi về Terminal trên Visual Studio Code.',
            onVerify: (String pin) async {
              await CareNestSession.instance.verifyMobileLoginOtp(
                phone: phone,
                otpCode: pin,
              );
              if (!pinContext.mounted) return;
              final CareNestSession s = CareNestSession.instance;
              final String targetRoute = s.isCaregiver
                  ? AppRoutes.caregiverEntry(s)
                  : s.isSoloElder
                      ? AppRoutes.soloElderHome
                      : AppRoutes.home;
              Navigator.of(pinContext).pushNamedAndRemoveUntil(
                targetRoute,
                (_) => false,
              );
            },
            onResend: () async {
              await CareNestSession.instance.requestMobileLoginOtp(
                phone: phone,
                password: password,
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
            backgroundColor: AppColors.danger,
            behavior: SnackBarBehavior.floating,
          ),
        );
    } finally {
      if (mounted) {
        setState(() => _isLoading = false);
      }
    }
  }

  void _handleForgotPassword() {
    if (widget.onForgotPassword != null) {
      widget.onForgotPassword!();
      return;
    }

    final String currentPhone = _phoneController.text.trim();
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => ForgotPasswordScreen(
          initialPhone: currentPhone.isNotEmpty ? currentPhone : null,
        ),
      ),
    );
  }

  void _handleRegister() {
    if (widget.onRegister != null) {
      widget.onRegister!();
      return;
    }

    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => const RegisterRoleScreen(),
      ),
    );
  }

  Widget _buildBrandLogoCard() {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 26, vertical: 20),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: AppColors.cardBorder, width: 1),
        boxShadow: const [
          BoxShadow(
            color: AppColors.shadow,
            blurRadius: 12,
            offset: Offset(0, 4),
          ),
        ],
      ),
      child: Image.asset(
        _logoAssetPath,
        height: 44,
        fit: BoxFit.contain,
        semanticLabel: 'CareNest',
      ),
    );
  }

  Widget _buildHeader() {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: 64,
          height: 64,
          decoration: BoxDecoration(
            color: AppColors.primary,
            borderRadius: BorderRadius.circular(16),
          ),
          alignment: Alignment.center,
          child: const Icon(
            Icons.favorite_border_rounded,
            size: 32,
            color: Colors.white,
          ),
        ),
        const SizedBox(height: 18),
        const Text(
          'Đăng nhập',
          textAlign: TextAlign.center,
          style: AppTextStyles.heading1,
        ),
        const SizedBox(height: 8),
        const Text(
          'Theo dõi sức khỏe và chăm sóc người thân từ xa',
          textAlign: TextAlign.center,
          style: AppTextStyles.subtitle,
        ),
      ],
    );
  }

  Widget _buildLoginCard() {
    return AuthCard(
      child: Form(
        key: _formKey,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            const AuthFieldLabel('Số điện thoại'),
            const SizedBox(height: 8),
            AuthPhoneField(controller: _phoneController),
            const SizedBox(height: 18),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              crossAxisAlignment: CrossAxisAlignment.center,
              children: [
                const Flexible(
                  child: AuthFieldLabel('Mật khẩu'),
                ),
                const SizedBox(width: 8),
                Flexible(
                  fit: FlexFit.loose,
                  child: GestureDetector(
                    onTap: _handleForgotPassword,
                    behavior: HitTestBehavior.opaque,
                    child: const Padding(
                      padding: EdgeInsets.symmetric(vertical: 2),
                      child: Text(
                        'Quên mật khẩu?',
                        style: AppTextStyles.link,
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
            AuthPasswordField(
              controller: _passwordController,
              onFieldSubmitted: (_) => _handleSubmit(),
            ),
            const SizedBox(height: 18),
            if (widget.onLogin == null)
              Material(
                type: MaterialType.transparency,
                child: CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Đăng nhập với vai trò người chăm sóc'),
                  value: _caregiver,
                  onChanged: _signingIn
                      ? null
                      : (selected) {
                          setState(() => _caregiver = selected ?? false);
                        },
                ),
              ),
            AuthPrimaryButton(
              label: _signingIn
                  ? 'Đang đăng nhập…'
                  : _isLoading
                      ? 'Đang gửi mã OTP...'
                      : 'Đăng nhập',
              onPressed: (_isLoading || _signingIn) ? () {} : _handleSubmit,
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildFooter() {
    return Padding(
      padding: const EdgeInsets.only(top: 20, bottom: 20),
      child: Wrap(
        alignment: WrapAlignment.center,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          const Text(
            'Chưa có tài khoản? ',
            style: TextStyle(
              fontSize: 14,
              fontWeight: FontWeight.w400,
              color: AppColors.textSecondary,
            ),
          ),
          GestureDetector(
            onTap: _handleRegister,
            behavior: HitTestBehavior.opaque,
            child: const Padding(
              padding: EdgeInsets.symmetric(vertical: 2),
              child: Text(
                'Đăng ký bằng SĐT',
                style: TextStyle(
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                  color: AppColors.primary,
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        body: SafeArea(
          child: LayoutBuilder(
            builder: (BuildContext context, BoxConstraints constraints) {
              return SingleChildScrollView(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: Center(
                  child: ConstrainedBox(
                    constraints: BoxConstraints(
                      maxWidth: 440,
                      minHeight: constraints.maxHeight,
                    ),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            const SizedBox(height: 16),
                            _buildBrandLogoCard(),
                            const SizedBox(height: 20),
                          ],
                        ),
                        Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            _buildHeader(),
                            const SizedBox(height: 24),
                            _buildLoginCard(),
                          ],
                        ),
                        _buildFooter(),
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        ),
      ),
    );
  }
}
