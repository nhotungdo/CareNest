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

/// UC-01: Đăng ký Người cao tuổi:
/// - Nếu KHÔNG có thành viên gia đình (_hasFamilyMember == false): Người già tự nhập SĐT của mình,
///   tạo tài khoản ELDER trực tiếp trong bảng `elders` (relationship_with_family = null) và chuyển vào giao diện riêng của Người cao tuổi.
/// - Nếu CÓ thành viên gia đình (_hasFamilyMember == true): Ẩn vùng nhập SĐT của Người cao tuổi,
///   chỉ nhập SĐT của thành viên gia đình, tạo tài khoản FAMILY_MEMBER và giữ nguyên giao diện Gia đình sau đăng nhập.
/// - Tự động thêm tiền tố "Ông " (Nam) hoặc "Bà " (Nữ) trước họ tên Người cao tuổi.
class FamilyRegisterScreen extends StatefulWidget {
  const FamilyRegisterScreen({
    super.key,
    this.onSubmitOverride,
  });

  final Future<void> Function(Map<String, dynamic> payload)? onSubmitOverride;

  @override
  State<FamilyRegisterScreen> createState() => _FamilyRegisterScreenState();
}

class _FamilyRegisterScreenState extends State<FamilyRegisterScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();

  // Thông tin Người cao tuổi
  final TextEditingController _elderFullNameCtrl = TextEditingController();
  final TextEditingController _elderPhoneCtrl = TextEditingController();
  final TextEditingController _passwordCtrl = TextEditingController();
  final TextEditingController _confirmPasswordCtrl = TextEditingController();
  final TextEditingController _ageCtrl = TextEditingController(text: '74');
  String _elderGender = 'FEMALE';
  final TextEditingController _addressCtrl = TextEditingController();

  // Tùy chọn thêm thành viên gia đình (mặc định tắt để Người cao tuổi tự đăng ký)
  bool _hasFamilyMember = false;
  final TextEditingController _familyMemberNameCtrl = TextEditingController();
  final TextEditingController _relationshipCtrl =
      TextEditingController(text: 'Con ruột');
  final TextEditingController _familyMemberPhoneCtrl = TextEditingController();

  bool _submitting = false;

  String get _honorificPrefix => _elderGender == 'MALE' ? 'Ông' : 'Bà';

  @override
  void dispose() {
    _elderFullNameCtrl.dispose();
    _elderPhoneCtrl.dispose();
    _passwordCtrl.dispose();
    _confirmPasswordCtrl.dispose();
    _ageCtrl.dispose();
    _addressCtrl.dispose();
    _familyMemberNameCtrl.dispose();
    _relationshipCtrl.dispose();
    _familyMemberPhoneCtrl.dispose();
    super.dispose();
  }

  Future<void> _handleSubmit() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final int parsedAge = int.tryParse(_ageCtrl.text.trim()) ?? 74;
    final String formattedElderName = ElderProfileModel.formatHonorificName(
      _elderFullNameCtrl.text.trim(),
      _elderGender,
    );

    final String activePhone = _hasFamilyMember
        ? _familyMemberPhoneCtrl.text.trim()
        : _elderPhoneCtrl.text.trim();
    final String accountType = _hasFamilyMember ? 'FAMILY_MEMBER' : 'ELDER';

    final Map<String, dynamic> payload = <String, dynamic>{
      'fullName': _hasFamilyMember
          ? _familyMemberNameCtrl.text.trim()
          : formattedElderName,
      'phone': activePhone,
      'password': _passwordCtrl.text,
      'accountType': accountType,
      'elderFullName': formattedElderName,
      'elderAge': parsedAge,
      'elderGender': _elderGender,
      'elderHomeAddress': _addressCtrl.text.trim(),
      'hasFamilyMember': _hasFamilyMember,
      if (_hasFamilyMember) ...<String, dynamic>{
        'familyMemberName': _familyMemberNameCtrl.text.trim(),
        'relationshipWithFamily': _relationshipCtrl.text.trim().isEmpty
            ? 'Người thân'
            : _relationshipCtrl.text.trim(),
        'familyMemberPhone': activePhone,
        'localEmergencyPhone': activePhone,
      } else ...<String, dynamic>{
        'relationshipWithFamily': null,
        'localEmergencyPhone': activePhone,
      },
    };

    setState(() => _submitting = true);
    try {
      if (widget.onSubmitOverride != null) {
        await widget.onSubmitOverride!(payload);
        return;
      }

      // Bước 1: Gửi mã OTP 6 số ngẫu nhiên về Terminal Visual Studio Code (Vai tro: User)
      await CareNestSession.instance.sendRegisterOtp(
        phone: activePhone,
        accountType: accountType,
      );
      if (!mounted) return;

      final String destinationRoute =
          _hasFamilyMember ? AppRoutes.home : AppRoutes.soloElderHome;
      final String successMessage = _hasFamilyMember
          ? 'Đăng ký tài khoản Gia đình & Người cao tuổi thành công!'
          : 'Chào mừng $formattedElderName! Đăng ký tài khoản thành công.';

      // Bước 2: Mở màn hình xác minh OTP 6 số
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (BuildContext pinContext) => SecurityPinScreen(
            phoneNumber: activePhone,
            helperHint:
                'Mã OTP 6 số ngẫu nhiên đã được gửi về Terminal trên Visual Studio Code.',
            onVerify: (String pin) async {
              await CareNestSession.instance.registerMobile(
                <String, dynamic>{...payload, 'otpCode': pin},
              );
              if (!pinContext.mounted) return;
              ScaffoldMessenger.of(pinContext)
                ..hideCurrentSnackBar()
                ..showSnackBar(
                  SnackBar(
                    content: Text(successMessage),
                    behavior: SnackBarBehavior.floating,
                  ),
                );
              Navigator.of(pinContext).pushNamedAndRemoveUntil(
                destinationRoute,
                (_) => false,
              );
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
                        'Tài khoản người dùng',
                        style: TextStyle(
                          fontSize: 13,
                          fontWeight: FontWeight.w700,
                          color: AppColors.primary,
                        ),
                      ),
                      const SizedBox(height: 4),
                      const Text(
                        'Đăng ký Người cao tuổi',
                        style: AppTextStyles.heading1,
                      ),
                      const SizedBox(height: 4),
                      Text(
                        _hasFamilyMember
                            ? 'Đăng ký kèm Thành viên gia đình theo dõi (đăng nhập bằng SĐT của người thân).'
                            : 'Người cao tuổi tự đăng ký chăm sóc độc lập bằng số điện thoại cá nhân.',
                        style: AppTextStyles.subtitle,
                      ),
                      const SizedBox(height: 16),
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
                              'Thông tin Người cao tuổi & Tài khoản',
                              style: AppTextStyles.heading2,
                            ),
                            const SizedBox(height: 12),
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                const Expanded(
                                  child: AuthFieldLabel(
                                    'Họ và tên Người cao tuổi',
                                  ),
                                ),
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 9,
                                    vertical: 3,
                                  ),
                                  decoration: BoxDecoration(
                                    color: AppColors.mintBadge,
                                    borderRadius: BorderRadius.circular(99),
                                  ),
                                  child: Text(
                                    'Tự động thêm "$_honorificPrefix"',
                                    style: const TextStyle(
                                      fontSize: 11.5,
                                      fontWeight: FontWeight.w700,
                                      color: AppColors.primary,
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>('elder-name-field'),
                              controller: _elderFullNameCtrl,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: _elderGender == 'MALE'
                                    ? 'Nguyễn Văn Hùng (sẽ lưu Ông ...)'
                                    : 'Nguyễn Thị Lan (sẽ lưu Bà ...)',
                                prefixIcon: Icons.person_outline_rounded,
                              ),
                              validator: (String? v) =>
                                  (v == null || v.trim().isEmpty)
                                      ? 'Vui lòng nhập họ tên Người cao tuổi'
                                      : null,
                            ),

                            // Khi KHÔNG có thành viên gia đình -> hiển thị ô nhập SĐT Người cao tuổi.
                            // Khi CÓ thành viên gia đình -> ẩn ô SĐT Người cao tuổi (chỉ nhập SĐT người thân bên dưới).
                            if (!_hasFamilyMember) ...[
                              const SizedBox(height: 12),
                              const AuthFieldLabel('Số điện thoại Người cao tuổi'),
                              const SizedBox(height: 6),
                              AuthPhoneField(
                                key: const ValueKey<String>('elder-phone-field'),
                                controller: _elderPhoneCtrl,
                              ),
                            ],

                            const SizedBox(height: 12),
                            const AuthFieldLabel('Mật khẩu'),
                            const SizedBox(height: 6),
                            AuthPasswordField(
                              controller: _passwordCtrl,
                              textInputAction: TextInputAction.next,
                            ),
                            const SizedBox(height: 12),
                            const AuthFieldLabel('Nhập lại mật khẩu'),
                            const SizedBox(height: 6),
                            AuthPasswordField(
                              controller: _confirmPasswordCtrl,
                              textInputAction: TextInputAction.next,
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
                            const SizedBox(height: 12),
                            Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                SizedBox(
                                  width: 112,
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      const AuthFieldLabel('Tuổi'),
                                      const SizedBox(height: 6),
                                      TextFormField(
                                        controller: _ageCtrl,
                                        keyboardType: TextInputType.number,
                                        textInputAction: TextInputAction.next,
                                        inputFormatters: [
                                          FilteringTextInputFormatter
                                              .digitsOnly,
                                        ],
                                        style: AppTextStyles.inputText,
                                        decoration: buildAuthInputDecoration(
                                          context: context,
                                          hintText: '74',
                                          prefixIcon: Icons.cake_outlined,
                                        ),
                                        validator: (String? v) {
                                          final int? age =
                                              int.tryParse((v ?? '').trim());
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
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      const AuthFieldLabel('Giới tính'),
                                      const SizedBox(height: 6),
                                      DropdownButtonFormField<String>(
                                        key: const ValueKey<String>(
                                          'elder-gender-dropdown',
                                        ),
                                        initialValue: _elderGender,
                                        isExpanded: true,
                                        decoration: buildAuthInputDecoration(
                                          context: context,
                                          hintText: 'Nữ (Bà)',
                                          prefixIcon: Icons.wc_rounded,
                                        ),
                                        items: const [
                                          DropdownMenuItem<String>(
                                            value: 'FEMALE',
                                            child: Text(
                                              'Nữ (Bà)',
                                              overflow: TextOverflow.ellipsis,
                                            ),
                                          ),
                                          DropdownMenuItem<String>(
                                            value: 'MALE',
                                            child: Text(
                                              'Nam (Ông)',
                                              overflow: TextOverflow.ellipsis,
                                            ),
                                          ),
                                        ],
                                        onChanged: (String? v) {
                                          if (v != null) {
                                            setState(() => _elderGender = v);
                                          }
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
                                prefixIcon: Icons.home_work_outlined,
                              ),
                              validator: (String? v) =>
                                  (v == null || v.trim().isEmpty)
                                      ? 'Vui lòng nhập địa chỉ nhận dịch vụ'
                                      : null,
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 16),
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
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                const Expanded(
                                  child: Text(
                                    'Thành viên gia đình (Tùy chọn)',
                                    style: AppTextStyles.heading2,
                                  ),
                                ),
                                Switch(
                                  key: const ValueKey<String>(
                                    'optional-family-switch',
                                  ),
                                  value: _hasFamilyMember,
                                  activeThumbColor: AppColors.primary,
                                  onChanged: (bool val) =>
                                      setState(() => _hasFamilyMember = val),
                                ),
                              ],
                            ),
                            Text(
                              _hasFamilyMember
                                  ? 'Đã bật: Tài khoản đăng nhập sẽ dùng SĐT của thành viên gia đình bên dưới (ẩn SĐT Người cao tuổi).'
                                  : 'Đang tắt: Người cao tuổi sống độc lập / tự sử dụng ứng dụng bằng SĐT cá nhân của mình.',
                              style: AppTextStyles.caption,
                            ),
                            if (_hasFamilyMember) ...[
                              const SizedBox(height: 12),
                              const AuthFieldLabel(
                                'Họ và tên thành viên gia đình',
                              ),
                              const SizedBox(height: 6),
                              TextFormField(
                                key: const ValueKey<String>('family-name-field'),
                                controller: _familyMemberNameCtrl,
                                textInputAction: TextInputAction.next,
                                style: AppTextStyles.inputText,
                                decoration: buildAuthInputDecoration(
                                  context: context,
                                  hintText: 'Nguyễn Minh Anh',
                                  prefixIcon: Icons.family_restroom_rounded,
                                ),
                                validator: (String? v) {
                                  if (!_hasFamilyMember) return null;
                                  return (v == null || v.trim().isEmpty)
                                      ? 'Vui lòng nhập họ tên thành viên gia đình'
                                      : null;
                                },
                              ),
                              const SizedBox(height: 12),
                              const AuthFieldLabel(
                                'Mối quan hệ với Người cao tuổi',
                              ),
                              const SizedBox(height: 6),
                              TextFormField(
                                controller: _relationshipCtrl,
                                textInputAction: TextInputAction.next,
                                style: AppTextStyles.inputText,
                                decoration: buildAuthInputDecoration(
                                  context: context,
                                  hintText: 'Con gái / Con trai',
                                  prefixIcon: Icons.people_outline_rounded,
                                ),
                                validator: (String? v) {
                                  if (!_hasFamilyMember) return null;
                                  return (v == null || v.trim().isEmpty)
                                      ? 'Vui lòng nhập mối quan hệ'
                                      : null;
                                },
                              ),
                              const SizedBox(height: 12),
                              const AuthFieldLabel(
                                'Số điện thoại thành viên gia đình',
                              ),
                              const SizedBox(height: 6),
                              AuthPhoneField(
                                key: const ValueKey<String>('family-phone-field'),
                                controller: _familyMemberPhoneCtrl,
                              ),
                            ],
                          ],
                        ),
                      ),
                      const SizedBox(height: 18),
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
                                : (_hasFamilyMember
                                    ? 'Tạo tài khoản Gia đình & Người cao tuổi'
                                    : 'Tạo tài khoản Người cao tuổi'),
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
                                        const CaregiverRegisterScreen(),
                                  ),
                                );
                              },
                              child: const Text(
                                'Bạn là Người chăm sóc muốn nhận việc? Đăng ký tại đây',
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
