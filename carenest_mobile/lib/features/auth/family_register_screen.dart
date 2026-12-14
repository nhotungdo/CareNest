import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/auth/caregiver_register_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// UC-01: Đăng ký Gia đình & Người cao tuổi được theo dõi theo đúng thiết kế Figma.
class FamilyRegisterScreen extends StatefulWidget {
  const FamilyRegisterScreen({super.key, this.onSubmitOverride});

  final Future<void> Function(Map<String, dynamic> payload)? onSubmitOverride;

  @override
  State<FamilyRegisterScreen> createState() => _FamilyRegisterScreenState();
}

class _FamilyRegisterScreenState extends State<FamilyRegisterScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();

  // Thông tin người quản lý (Thành viên gia đình)
  final TextEditingController _familyMemberNameCtrl = TextEditingController();
  final TextEditingController _familyMemberPhoneCtrl = TextEditingController();
  final TextEditingController _passwordCtrl = TextEditingController();

  // Thông tin Người cao tuổi được theo dõi
  final TextEditingController _elderFullNameCtrl = TextEditingController();
  final TextEditingController _ageCtrl = TextEditingController();
  final TextEditingController _addressCtrl = TextEditingController();

  bool _submitting = false;

  String _inferElderGender(String rawName) {
    final String lower = rawName.trim().toLowerCase();
    return lower.startsWith('ông ') ? 'MALE' : 'FEMALE';
  }

  @override
  void dispose() {
    _familyMemberNameCtrl.dispose();
    _familyMemberPhoneCtrl.dispose();
    _passwordCtrl.dispose();
    _elderFullNameCtrl.dispose();
    _ageCtrl.dispose();
    _addressCtrl.dispose();
    super.dispose();
  }

  Future<void> _handleSubmit() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final int parsedAge = int.tryParse(_ageCtrl.text.trim()) ?? 74;
    final String rawElderName = _elderFullNameCtrl.text.trim();
    final String elderGender = _inferElderGender(rawElderName);
    final String formattedElderName = ElderProfileModel.formatHonorificName(
      rawElderName,
      elderGender,
    );

    final String activePhone = _familyMemberPhoneCtrl.text.trim();
    final String familyName = _familyMemberNameCtrl.text.trim();
    const String accountType = 'FAMILY_MEMBER';

    final Map<String, dynamic> payload = <String, dynamic>{
      'fullName': familyName,
      'phone': activePhone,
      'password': _passwordCtrl.text,
      'accountType': accountType,
      'elderFullName': formattedElderName,
      'elderAge': parsedAge,
      'elderGender': elderGender,
      'elderHomeAddress': _addressCtrl.text.trim(),
      'familyMemberName': familyName,
      'relationshipWithFamily': 'Người thân',
      'familyMemberPhone': activePhone,
      'localEmergencyPhone': activePhone,
    };

    setState(() => _submitting = true);
    try {
      if (widget.onSubmitOverride != null) {
        await widget.onSubmitOverride!(payload);
        return;
      }

      // Bước 1: Gửi mã OTP 6 số ngẫu nhiên về Terminal Visual Studio Code (Vai trò: User)
      await CareNestSession.instance.sendRegisterOtp(
        phone: activePhone,
        accountType: accountType,
      );
      if (!mounted) return;

      const String destinationRoute = AppRoutes.home;
      const String successMessage =
          'Đăng ký tài khoản Gia đình & Người cao tuổi thành công!';

      // Bước 2: Mở màn hình xác minh OTP 6 số
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (BuildContext pinContext) => SecurityPinScreen(
            phoneNumber: activePhone,
            helperHint: 'Mã OTP đã được gửi ',
            onVerify: (String pin) async {
              await CareNestSession.instance.registerMobile(<String, dynamic>{
                ...payload,
                'otpCode': pin,
              });
              if (!pinContext.mounted) return;
              ScaffoldMessenger.of(pinContext)
                ..hideCurrentSnackBar()
                ..showSnackBar(
                  const SnackBar(
                    content: Text(successMessage),
                    behavior: SnackBarBehavior.floating,
                  ),
                );
              Navigator.of(
                pinContext,
              ).pushNamedAndRemoveUntil(destinationRoute, (_) => false);
            },
            onResend: () async {
              await CareNestSession.instance.sendRegisterOtp(
                phone: activePhone,
                accountType: accountType,
              );
              if (!pinContext.mounted) return;
              ScaffoldMessenger.of(pinContext)
                ..hideCurrentSnackBar()
                ..showSnackBar(
                  const SnackBar(
                    content: Text('Đã gửi mã OTP.'),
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
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 7),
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
            height: 36,
            fit: BoxFit.contain,
            semanticLabel: 'CareNest',
          ),
        ),
        const SizedBox(width: 40),
      ],
    );
  }

  Widget _buildSectionCard({required List<Widget> children}) {
    return Container(
      padding: const EdgeInsets.all(17),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: AppColors.cardBorder, width: 1),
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
        children: children,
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
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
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
                        'Tài khoản người dùng',
                        style: TextStyle(
                          fontSize: 13,
                          fontWeight: FontWeight.w700,
                          color: AppColors.primary,
                        ),
                      ),
                      const SizedBox(height: 4),
                      const Text(
                        'Đăng ký Gia đình',
                        style: AppTextStyles.heading1,
                      ),
                      const SizedBox(height: 4),
                      const Text(
                        'Theo dõi Camera AI, đồng hồ sức khỏe và duyệt dịch vụ cho người thân.',
                        style: AppTextStyles.subtitle,
                      ),
                      const SizedBox(height: 16),
                      _buildSectionCard(
                        children: [
                          const AuthFieldLabel('Họ và tên người quản lý'),
                          const SizedBox(height: 6),
                          TextFormField(
                            key: const ValueKey<String>('family-name-field'),
                            controller: _familyMemberNameCtrl,
                            textInputAction: TextInputAction.next,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: 'Nguyễn Minh Anh',
                              prefixIcon: Icons.person_outline_rounded,
                              borderRadius: 14,
                            ),
                            validator: (String? v) => validateVietnameseName(
                              v,
                              label: 'họ tên người quản lý',
                            ),
                          ),
                          const SizedBox(height: 12),
                          const AuthFieldLabel('Số điện thoại (nhận OTP)'),
                          const SizedBox(height: 6),
                          AuthPhoneField(
                            key: const ValueKey<String>('family-phone-field'),
                            controller: _familyMemberPhoneCtrl,
                            hintText: '0912 345 678',
                            borderRadius: 14,
                          ),
                          const SizedBox(height: 12),
                          const AuthFieldLabel('Mật khẩu'),
                          const SizedBox(height: 6),
                          AuthPasswordField(
                            key: const ValueKey<String>('family-password-field'),
                            controller: _passwordCtrl,
                            hintText: '12345678',
                            borderRadius: 14,
                            textInputAction: TextInputAction.next,
                          ),
                        ],
                      ),
                      const SizedBox(height: 14),
                      _buildSectionCard(
                        children: [
                          const Text(
                            'Người cao tuổi được theo dõi',
                            style: AppTextStyles.heading2,
                          ),
                          const SizedBox(height: 12),
                          Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Expanded(
                                flex: 7,
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    const AuthFieldLabel('Họ tên Bác'),
                                    const SizedBox(height: 6),
                                    TextFormField(
                                      key: const ValueKey<String>(
                                        'elder-name-field',
                                      ),
                                      controller: _elderFullNameCtrl,
                                      textInputAction: TextInputAction.next,
                                      style: AppTextStyles.inputText,
                                      decoration: buildAuthInputDecoration(
                                        context: context,
                                        hintText: 'Bác Nguyễn Thị Lan',
                                        borderRadius: 14,
                                      ),
                                      validator: (String? v) =>
                                          validateVietnameseName(
                                            v,
                                            label: 'họ tên Bác',
                                          ),
                                    ),
                                  ],
                                ),
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                flex: 4,
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    const AuthFieldLabel('Tuổi'),
                                    const SizedBox(height: 6),
                                    TextFormField(
                                      key: const ValueKey<String>(
                                        'elder-age-field',
                                      ),
                                      controller: _ageCtrl,
                                      keyboardType: TextInputType.number,
                                      textInputAction: TextInputAction.next,
                                      inputFormatters: [
                                        FilteringTextInputFormatter.digitsOnly,
                                        LengthLimitingTextInputFormatter(3),
                                      ],
                                      style: AppTextStyles.inputText,
                                      decoration: buildAuthInputDecoration(
                                        context: context,
                                        hintText: '74',
                                        borderRadius: 14,
                                      ),
                                      validator: (String? v) {
                                        final int? age = int.tryParse(
                                          (v ?? '').trim(),
                                        );
                                        if (age == null ||
                                            age < 40 ||
                                            age > 125) {
                                          return 'Tuổi 40–125';
                                        }
                                        return null;
                                      },
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 12),
                          const AuthFieldLabel(
                            'Địa chỉ lắp Camera & nhận dịch vụ',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            key: const ValueKey<String>('elder-address-field'),
                            controller: _addressCtrl,
                            textInputAction: TextInputAction.done,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: '128 Võ Văn Tần, Quận 3, TP.HCM',
                              borderRadius: 14,
                            ),
                            validator: (String? v) =>
                                (v == null || v.trim().isEmpty)
                                ? 'Vui lòng nhập địa chỉ nhận dịch vụ'
                                : null,
                          ),
                        ],
                      ),
                      const SizedBox(height: 16),
                      SizedBox(
                        width: double.infinity,
                        height: 52,
                        child: ElevatedButton(
                          onPressed: _submitting ? () {} : _handleSubmit,
                          style: ElevatedButton.styleFrom(
                            backgroundColor: AppColors.primary,
                            foregroundColor: Colors.white,
                            elevation: 0,
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(16),
                            ),
                            textStyle: AppTextStyles.button,
                          ),
                          child: Text(
                            _submitting
                                ? 'Đang gửi mã OTP...'
                                : 'Tạo tài khoản Gia đình',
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
                                  'Đã có tài khoản? ',
                                  style: TextStyle(
                                    fontSize: 13.5,
                                    color: AppColors.textSecondary,
                                  ),
                                ),
                                GestureDetector(
                                  onTap: () => Navigator.of(
                                    context,
                                  ).popUntil((Route<dynamic> r) => r.isFirst),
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
                                        const CaregiverRegisterScreen(),
                                  ),
                                );
                              },
                              child: const Text(
                                'Bạn là Người chăm sóc muốn nhận việc? Đăng ký tại đây',
                                textAlign: TextAlign.center,
                                style: TextStyle(
                                  fontSize: 13,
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
