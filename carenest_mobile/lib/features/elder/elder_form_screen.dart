import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Biểu mẫu Tạo mới / Chỉnh sửa Hồ sơ Người cao tuổi & SĐT Khẩn cấp (UC-05).
/// Hỗ trợ cả ngữ cảnh Thành viên Gia đình (`isSoloElder == false`) và Người cao tuổi tự sử dụng (`isSoloElder == true`).
class ElderFormScreen extends StatefulWidget {
  const ElderFormScreen({
    super.key,
    this.existing,
    this.isSoloElder = false,
    this.onSubmitOverride,
  });

  final ElderProfileModel? existing;
  final bool isSoloElder;
  final Future<void> Function(Map<String, dynamic> payload)? onSubmitOverride;

  @override
  State<ElderFormScreen> createState() => _ElderFormScreenState();
}

class _ElderFormScreenState extends State<ElderFormScreen> {
  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();

  late final TextEditingController _fullNameCtrl;
  late final TextEditingController _dobCtrl;
  late final TextEditingController _relationshipCtrl;
  late final TextEditingController _addressCtrl;
  late final TextEditingController _emergencyPhoneCtrl;
  late final TextEditingController _medicalNotesCtrl;
  late String _gender;

  bool _saving = false;

  bool get _isEditing => widget.existing != null;
  bool get _soloMode =>
      widget.isSoloElder || CareNestSession.instance.isSoloElder;

  @override
  void initState() {
    super.initState();
    final ElderProfileModel? e = widget.existing;
    _fullNameCtrl = TextEditingController(text: e?.fullName ?? '');
    _dobCtrl = TextEditingController(text: e?.dateOfBirth ?? '1950-05-15');
    _gender = e?.gender ?? 'FEMALE';
    _relationshipCtrl = TextEditingController(
      text: _soloMode ? '' : (e?.relationshipWithFamily ?? 'Mẹ ruột'),
    );
    _addressCtrl = TextEditingController(text: e?.homeAddress ?? '');
    _emergencyPhoneCtrl = TextEditingController(
      text: e?.localEmergencyPhone ??
          e?.phone ??
          CareNestSession.instance.phone ??
          '',
    );
    _medicalNotesCtrl =
        TextEditingController(text: e?.medicalHistoryNotes ?? '');
  }

  @override
  void dispose() {
    _fullNameCtrl.dispose();
    _dobCtrl.dispose();
    _relationshipCtrl.dispose();
    _addressCtrl.dispose();
    _emergencyPhoneCtrl.dispose();
    _medicalNotesCtrl.dispose();
    super.dispose();
  }

  Future<void> _pickDob() async {
    final DateTime initial =
        DateTime.tryParse(_dobCtrl.text) ?? DateTime(1950, 5, 15);
    final DateTime? picked = await showDatePicker(
      context: context,
      initialDate: initial,
      firstDate: DateTime(1920),
      lastDate: DateTime.now(),
    );
    if (picked != null) {
      final String formatted =
          '${picked.year.toString().padLeft(4, '0')}-${picked.month.toString().padLeft(2, '0')}-${picked.day.toString().padLeft(2, '0')}';
      setState(() => _dobCtrl.text = formatted);
    }
  }

  Future<void> _handleSave() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final String formattedName = ElderProfileModel.formatHonorificName(
      _fullNameCtrl.text.trim(),
      _gender,
    );

    final Map<String, dynamic> payload = <String, dynamic>{
      'fullName': formattedName,
      'dateOfBirth': _dobCtrl.text.trim(),
      'gender': _gender,
      'relationshipWithFamily': _soloMode
          ? null
          : (_relationshipCtrl.text.trim().isEmpty
              ? null
              : _relationshipCtrl.text.trim()),
      'homeAddress': _addressCtrl.text.trim(),
      'localEmergencyPhone':
          _emergencyPhoneCtrl.text.replaceAll(RegExp(r'\s+'), '').trim(),
      'medicalHistoryNotes': _medicalNotesCtrl.text.trim().isEmpty
          ? null
          : _medicalNotesCtrl.text.trim(),
    };

    setState(() => _saving = true);
    try {
      if (widget.onSubmitOverride != null) {
        await widget.onSubmitOverride!(payload);
      } else if (_isEditing) {
        await CareNestSession.instance
            .updateElder(widget.existing!.id, payload);
      } else {
        await CareNestSession.instance.createElder(payload);
      }

      if (!mounted) return;
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            content: Text(
              _soloMode
                  ? 'Đã cập nhật thông tin cá nhân của bạn thành công.'
                  : (_isEditing
                      ? 'Đã cập nhật hồ sơ Người cao tuổi thành công.'
                      : 'Đã tạo mới hồ sơ Người cao tuổi thành công.'),
            ),
            behavior: SnackBarBehavior.floating,
          ),
        );
      Navigator.of(context).pop(true);
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(content: Text(e.message), behavior: SnackBarBehavior.floating),
        );
    } finally {
      if (mounted) {
        setState(() => _saving = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final String honorific = _gender == 'MALE' ? 'Ông' : 'Bà';

    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.card,
          surfaceTintColor: Colors.transparent,
          title: Text(
            _soloMode
                ? 'Thông tin cá nhân & Cấp cứu của tôi'
                : (_isEditing
                    ? 'Chỉnh sửa Hồ sơ Người cao tuổi'
                    : 'Tạo mới Hồ sơ Người cao tuổi'),
            style: AppTextStyles.heading2,
          ),
        ),
        body: SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 460),
              child: Form(
                key: _formKey,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    AuthCard(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Text(
                            _soloMode
                                ? 'Thông tin của tôi (tự thêm "$honorific")'
                                : 'Thông tin cá nhân Người cao tuổi',
                            style: AppTextStyles.heading2,
                          ),
                          const SizedBox(height: 14),
                          AuthFieldLabel(
                            _soloMode
                                ? 'Họ và tên của tôi *'
                                : 'Họ và tên Người cao tuổi *',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _fullNameCtrl,
                            textInputAction: TextInputAction.next,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: _gender == 'MALE'
                                  ? 'Ông Nguyễn Văn Hùng'
                                  : 'Bà Nguyễn Thị Lan',
                              prefixIcon: Icons.elderly_rounded,
                            ),
                            validator: (String? v) =>
                                (v == null || v.trim().isEmpty)
                                    ? 'Vui lòng nhập họ tên'
                                    : null,
                          ),
                          const SizedBox(height: 14),
                          Row(
                            children: [
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    const AuthFieldLabel('Ngày sinh *'),
                                    const SizedBox(height: 6),
                                    TextFormField(
                                      controller: _dobCtrl,
                                      readOnly: true,
                                      onTap: _pickDob,
                                      style: AppTextStyles.inputText,
                                      decoration: buildAuthInputDecoration(
                                        context: context,
                                        hintText: '1950-05-15',
                                        prefixIcon:
                                            Icons.calendar_month_outlined,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    const AuthFieldLabel('Giới tính *'),
                                    const SizedBox(height: 6),
                                    DropdownButtonFormField<String>(
                                      initialValue: _gender,
                                      isExpanded: true,
                                      decoration: buildAuthInputDecoration(
                                        context: context,
                                        hintText: 'Nữ (Bà)',
                                        prefixIcon: Icons.wc_rounded,
                                      ),
                                      items: const [
                                        DropdownMenuItem(
                                          value: 'FEMALE',
                                          child: Text(
                                            'Nữ (Bà)',
                                            overflow: TextOverflow.ellipsis,
                                          ),
                                        ),
                                        DropdownMenuItem(
                                          value: 'MALE',
                                          child: Text(
                                            'Nam (Ông)',
                                            overflow: TextOverflow.ellipsis,
                                          ),
                                        ),
                                      ],
                                      onChanged: (String? v) {
                                        if (v != null) {
                                          setState(() => _gender = v);
                                        }
                                      },
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                          if (!_soloMode) ...[
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Mối quan hệ với bạn *'),
                            const SizedBox(height: 6),
                            TextFormField(
                              controller: _relationshipCtrl,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: 'Mẹ ruột / Bố ruột / Bà ngoại...',
                                prefixIcon: Icons.family_restroom_rounded,
                              ),
                              validator: (String? v) =>
                                  (v == null || v.trim().isEmpty)
                                      ? 'Vui lòng nhập mối quan hệ'
                                      : null,
                            ),
                          ],
                          const SizedBox(height: 14),
                          AuthFieldLabel(
                            _soloMode
                                ? 'Địa chỉ nhà của tôi *'
                                : 'Địa chỉ nơi ở & lắp thiết bị *',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _addressCtrl,
                            textInputAction: TextInputAction.next,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: '128 Nguyễn Thị Minh Khai, Quận 3',
                              prefixIcon: Icons.home_work_outlined,
                            ),
                            validator: (String? v) =>
                                (v == null || v.trim().isEmpty)
                                    ? 'Vui lòng nhập địa chỉ nhà'
                                    : null,
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),
                    AuthCard(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          const Text(
                            'Liên hệ khẩn cấp & Tiền sử bệnh lý',
                            style: AppTextStyles.heading2,
                          ),
                          const SizedBox(height: 4),
                          Text(
                            _soloMode
                                ? 'Khi có cảnh báo SOS, Staff trực Camera sẽ gọi tới SĐT này hoặc điều phối cấp cứu 115 tới nhà bạn.'
                                : 'Monitoring Staff trực Camera sẽ gọi SĐT khẩn cấp này đầu tiên khi phát hiện té ngã hoặc cảnh báo SOS.',
                            style: AppTextStyles.caption,
                          ),
                          const SizedBox(height: 14),
                          const AuthFieldLabel(
                            'SĐT Liên hệ khẩn cấp / Trạm y tế gần nhà *',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _emergencyPhoneCtrl,
                            keyboardType: TextInputType.phone,
                            textInputAction: TextInputAction.next,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: '0912345678 hoặc 115',
                              prefixIcon: Icons.emergency_rounded,
                            ),
                            validator: (String? v) =>
                                (v == null || v.trim().isEmpty)
                                    ? 'Vui lòng nhập SĐT liên hệ khẩn cấp'
                                    : null,
                          ),
                          const SizedBox(height: 14),
                          const AuthFieldLabel('Tiền sử bệnh lý / Lưu ý cấp cứu'),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _medicalNotesCtrl,
                            maxLines: 3,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText:
                                  'VD: Tăng huyết áp, tiểu đường tuýp 2, dị ứng kháng sinh...',
                              prefixIcon: Icons.medical_information_outlined,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 20),
                    AuthPrimaryButton(
                      label: _saving
                          ? 'Đang lưu hồ sơ...'
                          : (_soloMode
                              ? 'Lưu thông tin của tôi'
                              : (_isEditing
                                  ? 'Lưu cập nhật hồ sơ'
                                  : 'Tạo hồ sơ Người cao tuổi')),
                      onPressed: _saving ? () {} : _handleSave,
                    ),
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
