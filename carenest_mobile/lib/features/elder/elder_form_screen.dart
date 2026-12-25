import 'package:flutter/material.dart';
import 'package:latlong2/latlong.dart';
import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Biểu mẫu Tạo mới / Chỉnh sửa Hồ sơ Người cao tuổi & SĐT Khẩn cấp (UC-05).
class ElderFormScreen extends StatefulWidget {
  const ElderFormScreen({
    super.key,
    this.existing,
    this.onSubmitOverride,
  });

  final ElderProfileModel? existing;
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
  LatLng? _homePoint;
  bool _homePointChanged = false;
  late final TextEditingController _emergencyPhoneCtrl;
  late final TextEditingController _elderPhoneCtrl;
  late final TextEditingController _medicalNotesCtrl;
  final TextEditingController _coGuardianPhonesCtrl = TextEditingController();
  final TextEditingController _newGuardianPhoneCtrl = TextEditingController();
  late String _gender;
  late List<GuardianLinkModel> _linkedGuardians;

  bool _saving = false;
  bool _guardianBusy = false;

  bool get _isEditing => widget.existing != null;
  bool get _isSoloElder => CareNestSession.instance.isSoloElder;

  @override
  void initState() {
    super.initState();
    final ElderProfileModel? e = widget.existing;
    _fullNameCtrl = TextEditingController(text: e?.fullName ?? '');
    _dobCtrl = TextEditingController(text: e?.dateOfBirth ?? '1950-05-15');
    _gender = e?.gender ?? 'FEMALE';
    _relationshipCtrl = TextEditingController(
      text: e?.relationshipWithFamily ?? 'Mẹ ruột',
    );
    _addressCtrl = TextEditingController(text: e?.homeAddress ?? '');
    _homePoint = carePointFromJson(e?.homePoint);
    _emergencyPhoneCtrl = TextEditingController(
      text: e?.localEmergencyPhone ??
          e?.phone ??
          CareNestSession.instance.phone ??
          '',
    );
    _elderPhoneCtrl = TextEditingController(text: e?.phone ?? '');
    _medicalNotesCtrl =
        TextEditingController(text: e?.medicalHistoryNotes ?? '');
    _linkedGuardians = List<GuardianLinkModel>.from(
      e?.guardians ?? const <GuardianLinkModel>[],
    );
  }

  @override
  void dispose() {
    _fullNameCtrl.dispose();
    _dobCtrl.dispose();
    _relationshipCtrl.dispose();
    _addressCtrl.dispose();
    _emergencyPhoneCtrl.dispose();
    _elderPhoneCtrl.dispose();
    _medicalNotesCtrl.dispose();
    _coGuardianPhonesCtrl.dispose();
    _newGuardianPhoneCtrl.dispose();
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

    final List<String> coPhones = _coGuardianPhonesCtrl.text
        .split(RegExp(r'[,;\s]+'))
        .map((String s) => s.trim())
        .where((String s) => s.isNotEmpty)
        .toList();

    final String cleanElderPhone =
        _elderPhoneCtrl.text.replaceAll(RegExp(r'\s+'), '').trim();

    final Map<String, dynamic> payload = <String, dynamic>{
      'fullName': formattedName,
      'dateOfBirth': _dobCtrl.text.trim(),
      'gender': _gender,
      if (!_isSoloElder)
        'relationshipWithFamily': _relationshipCtrl.text.trim().isEmpty
            ? 'Người giám hộ'
            : _relationshipCtrl.text.trim(),
      'homeAddress': _addressCtrl.text.trim(),
      if (_homePointChanged && _homePoint != null)
        'homePoint': carePointJson(_homePoint!),
      'localEmergencyPhone': _emergencyPhoneCtrl.text
          .replaceAll(RegExp(r'\s+'), '')
          .trim(),
      if (!_isSoloElder && cleanElderPhone.isNotEmpty)
        'phone': cleanElderPhone
      else if (!_isSoloElder && _isEditing)
        'phone': '',
      'medicalHistoryNotes': _medicalNotesCtrl.text.trim().isEmpty
          ? null
          : _medicalNotesCtrl.text.trim(),
      if (!_isSoloElder && coPhones.isNotEmpty) 'coGuardianPhones': coPhones,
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
              _isEditing
                  ? 'Đã cập nhật hồ sơ Người cao tuổi thành công.'
                  : 'Đã tạo mới hồ sơ Người cao tuổi thành công.',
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

  Future<void> _linkGuardian() async {
    if (widget.existing == null) return;
    final String phone =
        _newGuardianPhoneCtrl.text.replaceAll(RegExp(r'\s+'), '').trim();
    if (!RegExp(r'^0\d{9}$').hasMatch(phone)) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('SĐT Người giám hộ phải gồm 10 chữ số bắt đầu bằng 0.'),
        ),
      );
      return;
    }
    setState(() => _guardianBusy = true);
    try {
      final ElderProfileModel updated =
          await CareNestSession.instance.addElderGuardian(
        widget.existing!.id,
        phone: phone,
      );
      if (!mounted) return;
      setState(() {
        _linkedGuardians = List<GuardianLinkModel>.from(updated.guardians);
        _newGuardianPhoneCtrl.clear();
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(e.message)),
      );
    } finally {
      if (mounted) setState(() => _guardianBusy = false);
    }
  }

  Future<void> _unlinkGuardian(String guardianId) async {
    if (widget.existing == null) return;
    setState(() => _guardianBusy = true);
    try {
      final ElderProfileModel updated = await CareNestSession.instance
          .removeElderGuardian(widget.existing!.id, guardianId);
      if (!mounted) return;
      setState(() {
        _linkedGuardians = List<GuardianLinkModel>.from(updated.guardians);
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(e.message)),
      );
    } finally {
      if (mounted) setState(() => _guardianBusy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.card,
          surfaceTintColor: Colors.transparent,
          title: Text(
            _isEditing
                ? 'Chỉnh sửa Hồ sơ Người cao tuổi'
                : 'Tạo mới Hồ sơ Người cao tuổi',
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
                          const Text(
                            'Thông tin cá nhân Người cao tuổi',
                            style: AppTextStyles.heading2,
                          ),
                          const SizedBox(height: 14),
                          const AuthFieldLabel(
                            'Họ và tên Người cao tuổi *',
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
                            validator: (String? v) => validateVietnameseName(
                              v,
                              label: 'họ tên Người cao tuổi',
                            ),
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
                                        hintText: 'Nữ',
                                        prefixIcon: Icons.wc_rounded,
                                      ),
                                      items: const [
                                        DropdownMenuItem(
                                          value: 'FEMALE',
                                          child: Text(
                                            'Nữ',
                                            overflow: TextOverflow.ellipsis,
                                          ),
                                        ),
                                        DropdownMenuItem(
                                          value: 'MALE',
                                          child: Text(
                                            'Nam',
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
                          if (!_isSoloElder) ...[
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
                          const AuthFieldLabel(
                            'Địa chỉ nơi ở & lắp thiết bị *',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _addressCtrl,
                            onChanged: (_) {
                              if (_homePoint != null) {
                                setState(() => _homePoint = null);
                              }
                            },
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
                          CareLocationButton(
                            address: _addressCtrl,
                            point: _homePoint,
                            onConfirmed: _saving
                                ? null
                                : (point) => setState(() {
                                    _homePoint = point;
                                    _homePointChanged = true;
                                  }),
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
                          const Text(
                            'Monitoring Staff giám sát sẽ gọi SĐT khẩn cấp này đầu tiên khi có cảnh báo SOS hoặc vượt ngưỡng sinh hiệu.',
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
                          if (!_isSoloElder) ...[
                            const SizedBox(height: 14),
                            const AuthFieldLabel(
                              'SĐT Người cao tuổi (đăng nhập đồng hồ — không bắt buộc)',
                            ),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>('elder-phone-field'),
                              controller: _elderPhoneCtrl,
                              keyboardType: TextInputType.phone,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText:
                                    '0918800001 (để trống nếu dùng SĐT người giám hộ)',
                                prefixIcon: Icons.watch_outlined,
                              ),
                              validator: (String? v) {
                                final String clean = (v ?? '')
                                    .replaceAll(RegExp(r'\s+'), '')
                                    .trim();
                                if (clean.isEmpty) return null;
                                if (!RegExp(r'^0\d{9}$').hasMatch(clean)) {
                                  return 'SĐT phải gồm 10 chữ số bắt đầu bằng 0';
                                }
                                return null;
                              },
                            ),
                          ],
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
                          if (!_isEditing && !_isSoloElder) ...[
                            const SizedBox(height: 14),
                            const AuthFieldLabel(
                              'SĐT Người giám hộ liên kết cùng (không bắt buộc)',
                            ),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'co-guardian-phone-field',
                              ),
                              controller: _coGuardianPhonesCtrl,
                              keyboardType: TextInputType.phone,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: 'VD: 0909888777 (nếu có người thân thứ 2)',
                                prefixIcon: Icons.group_add_outlined,
                              ),
                              validator: (String? v) {
                                final String raw = (v ?? '').trim();
                                if (raw.isEmpty) return null;
                                final List<String> parts = raw
                                    .split(RegExp(r'[,;\s]+'))
                                    .where((String s) => s.isNotEmpty)
                                    .toList();
                                for (final String p in parts) {
                                  if (!RegExp(r'^0\d{9}$').hasMatch(p)) {
                                    return 'SĐT $p không hợp lệ (10 số, bắt đầu 0)';
                                  }
                                }
                                return null;
                              },
                            ),
                          ],
                        ],
                      ),
                    ),
                    if (_isEditing && !_isSoloElder) ...[
                      const SizedBox(height: 16),
                      AuthCard(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Text(
                              'Người giám hộ đang liên kết (${_linkedGuardians.length})',
                              style: AppTextStyles.heading2,
                            ),
                            const SizedBox(height: 8),
                            Wrap(
                              spacing: 8,
                              runSpacing: 8,
                              children: _linkedGuardians
                                  .map(
                                    (GuardianLinkModel g) => Chip(
                                      label: Text('${g.fullName} · ${g.phone}'),
                                      onDeleted: _linkedGuardians.length > 1 &&
                                              !_guardianBusy
                                          ? () => _unlinkGuardian(g.id)
                                          : null,
                                    ),
                                  )
                                  .toList(),
                            ),
                            const SizedBox(height: 12),
                            Row(
                              children: [
                                Expanded(
                                  child: TextField(
                                    controller: _newGuardianPhoneCtrl,
                                    keyboardType: TextInputType.phone,
                                    decoration: buildAuthInputDecoration(
                                      context: context,
                                      hintText: 'SĐT Người giám hộ liên kết thêm',
                                      prefixIcon: Icons.person_add_outlined,
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 8),
                                FilledButton(
                                  onPressed: _guardianBusy ? null : _linkGuardian,
                                  child: Text(_guardianBusy ? '...' : 'Thêm'),
                                ),
                              ],
                            ),
                          ],
                        ),
                      ),
                    ],
                    const SizedBox(height: 20),
                    AuthPrimaryButton(
                      label: _saving
                          ? 'Đang lưu hồ sơ...'
                          : (_isEditing
                              ? 'Lưu cập nhật hồ sơ'
                              : 'Tạo hồ sơ Người cao tuổi'),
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
