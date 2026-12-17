import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:latlong2/latlong.dart';
import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/utils/local_file_reader.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/auth/caregiver_register_screen.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// UC-01: Đăng ký Người giám hộ & Người cao tuổi được theo dõi (hỗ trợ thêm Người giám hộ thứ 2).
class FamilyRegisterScreen extends StatefulWidget {
  const FamilyRegisterScreen({super.key, this.onSubmitOverride});

  final Future<void> Function(Map<String, dynamic> payload)? onSubmitOverride;

  @override
  State<FamilyRegisterScreen> createState() => _FamilyRegisterScreenState();
}

class _FamilyRegisterScreenState extends State<FamilyRegisterScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();

  // Thông tin Người giám hộ chính
  final TextEditingController _familyMemberNameCtrl = TextEditingController();
  final TextEditingController _familyMemberPhoneCtrl = TextEditingController();
  final TextEditingController _passwordCtrl = TextEditingController();

  // Thông tin Người giám hộ thứ 2 (tuỳ chọn)
  bool _addSecondaryGuardian = false;
  final TextEditingController _secondaryNameCtrl = TextEditingController();
  final TextEditingController _secondaryPhoneCtrl = TextEditingController();
  final TextEditingController _secondaryRelCtrl = TextEditingController(text: 'Người giám hộ');
  final TextEditingController _secondaryPasswordCtrl = TextEditingController();

  // Thông tin Người cao tuổi được theo dõi
  final TextEditingController _elderFullNameCtrl = TextEditingController();
  final TextEditingController _dobCtrl = TextEditingController(
    text: '1950-05-15',
  );
  final TextEditingController _relationshipCtrl = TextEditingController();
  final TextEditingController _addressCtrl = TextEditingController();
  LatLng? _homePoint;
  final TextEditingController _elderPhoneCtrl = TextEditingController();
  String _elderGender = 'FEMALE';

  final GlobalKey<FormFieldState<String>> _genderFieldKey =
      GlobalKey<FormFieldState<String>>();

  // Hồ sơ bệnh án nộp kèm khi đăng ký (không bắt buộc)
  String? _pickedMedicalFileName;
  List<int>? _pickedMedicalBytes;
  bool _parsingMedicalFile = false;
  String? _medicalPreviewSummary;
  String? _extractedMedicalHistoryNotes;

  bool _submitting = false;

  DateTime? _parseDob(String raw) {
    final String trimmed = raw.trim();
    final DateTime? iso = DateTime.tryParse(trimmed);
    if (iso != null) return iso;
    final RegExpMatch? m =
        RegExp(r'^(\d{1,2})[/-](\d{1,2})[/-](\d{4})$').firstMatch(trimmed);
    if (m == null) return null;
    final int day = int.parse(m.group(1)!);
    final int month = int.parse(m.group(2)!);
    final int year = int.parse(m.group(3)!);
    final DateTime candidate = DateTime(year, month, day);
    if (candidate.year != year ||
        candidate.month != month ||
        candidate.day != day) {
      return null;
    }
    return candidate;
  }

  String _formatIsoDate(DateTime d) =>
      '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

  int _computeAgeFromDob(String dobText) {
    final DateTime? parsed = _parseDob(dobText);
    if (parsed == null) return 75;
    final DateTime now = DateTime.now();
    int age = now.year - parsed.year;
    if (now.month < parsed.month ||
        (now.month == parsed.month && now.day < parsed.day)) {
      age -= 1;
    }
    return age.clamp(1, 130);
  }

  Future<void> _pickDob() async {
    final DateTime initial =
        _parseDob(_dobCtrl.text) ?? DateTime(1950, 5, 15);
    final DateTime? picked = await showDatePicker(
      context: context,
      initialDate: initial,
      firstDate: DateTime(1900),
      lastDate: DateTime.now(),
    );
    if (picked != null) {
      setState(() => _dobCtrl.text = _formatIsoDate(picked));
    }
  }

  Future<void> _pickMedicalRecord() async {
    final FilePickerResult? result = await FilePicker.platform.pickFiles(
      type: FileType.custom,
      allowedExtensions: <String>['pdf', 'jpg', 'jpeg', 'png'],
      withData: true,
    );
    if (result == null || result.files.isEmpty) {
      return;
    }
    final PlatformFile picked = result.files.first;
    List<int>? bytes = picked.bytes;
    if (bytes == null && picked.path != null) {
      bytes = await readLocalFileBytes(picked.path!);
    }
    if (bytes == null || bytes.isEmpty) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Không thể đọc tệp hồ sơ bệnh án đã chọn.'),
          behavior: SnackBarBehavior.floating,
        ),
      );
      return;
    }
    if (bytes.length > 10 * 1024 * 1024) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Tệp vượt quá giới hạn 10 MB.'),
          behavior: SnackBarBehavior.floating,
        ),
      );
      return;
    }
    setState(() {
      _pickedMedicalFileName = picked.name;
      _pickedMedicalBytes = bytes;
      _parsingMedicalFile = true;
      _medicalPreviewSummary = null;
      _extractedMedicalHistoryNotes = null;
    });

    await _autofillFromMedicalRecord(picked.name, bytes);
  }

  Future<void> _autofillFromMedicalRecord(
    String fileName,
    List<int> bytes,
  ) async {
    try {
      final Map<String, dynamic> preview =
          await ApiClient.instance.postMultipart(
        '/auth/medical-record/preview',
        fileName: fileName,
        fileContentType: _guessContentType(fileName),
        fileBytes: bytes,
        includeAuth: false,
      );
      if (!mounted) return;

      final String cleanName =
          (preview['cleanPatientName'] ?? preview['patientName'] ?? '')
              .toString()
              .trim();
      final String rawDob =
          (preview['dateOfBirth'] ?? '').toString().trim();
      final dynamic rawBirthYear = preview['birthYear'];
      final String rawGender =
          (preview['gender'] ?? '').toString().trim().toUpperCase();
      final String rawAddress =
          (preview['address'] ?? '').toString().trim();
      final String diagnosis =
          (preview['diagnosis'] ?? '').toString().trim();
      final String cardioNote =
          (preview['cardiovascularNote'] ?? '').toString().trim();
      final dynamic spo2 = preview['spo2'];
      final dynamic avgHr = preview['averageHeartRate'];

      bool anyFilled = false;
      setState(() {
        _parsingMedicalFile = false;
        if (cleanName.isNotEmpty) {
          _elderFullNameCtrl.text = cleanName;
          anyFilled = true;
        }
        if (rawDob.isNotEmpty && _parseDob(rawDob) != null) {
          _dobCtrl.text = rawDob;
          anyFilled = true;
        } else if (rawBirthYear != null) {
          final int? yr = int.tryParse(rawBirthYear.toString());
          if (yr != null && yr >= 1900 && yr <= DateTime.now().year) {
            _dobCtrl.text = '$yr-01-01';
            anyFilled = true;
          }
        }
        if (rawGender == 'MALE' || rawGender == 'FEMALE') {
          _elderGender = rawGender;
          anyFilled = true;
        }
        if (rawAddress.isNotEmpty) {
          if (_addressCtrl.text.trim() != rawAddress) _homePoint = null;
          _addressCtrl.text = rawAddress;
          anyFilled = true;
        }
        final List<String> noteParts = <String>[
          if (diagnosis.isNotEmpty) diagnosis,
          if (cardioNote.isNotEmpty) cardioNote,
        ];
        if (noteParts.isNotEmpty) {
          _extractedMedicalHistoryNotes = noteParts.join(' · ');
        }

        final List<String> summaryParts = <String>[
          if (cleanName.isNotEmpty) cleanName,
          if (rawGender == 'MALE') 'Nam' else if (rawGender == 'FEMALE') 'Nữ',
          if (_dobCtrl.text.isNotEmpty && anyFilled) _dobCtrl.text,
          if (spo2 != null) 'SpO2 $spo2%',
          if (avgHr != null) 'Nhịp tim $avgHr bpm',
        ];
        if (summaryParts.isNotEmpty) {
          _medicalPreviewSummary =
              'Đã tự động điền từ bệnh án: ${summaryParts.join(' · ')}';
        } else {
          _medicalPreviewSummary =
              'Đã chọn tệp bệnh án (không trích xuất được chữ, bạn có thể nhập tay thông tin phía trên).';
        }
      });

      if (rawGender == 'MALE' || rawGender == 'FEMALE') {
        _genderFieldKey.currentState?.didChange(rawGender);
      }

      if (anyFilled && mounted) {
        ScaffoldMessenger.of(context)
          ..hideCurrentSnackBar()
          ..showSnackBar(
            const SnackBar(
              content: Text(
                'Đã tự động điền họ tên, ngày sinh, giới tính và địa chỉ từ hồ sơ bệnh án!',
              ),
              behavior: SnackBarBehavior.floating,
            ),
          );
      }
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _parsingMedicalFile = false;
        _medicalPreviewSummary =
            'Đã lưu tệp để nộp sau khi đăng ký (chưa kết nối được máy chủ đọc tự động).';
      });
    }
  }

  String _guessContentType(String? fileName) {
    final String lower = (fileName ?? '').toLowerCase();
    if (lower.endsWith('.pdf')) return 'application/pdf';
    if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg';
    if (lower.endsWith('.png')) return 'image/png';
    return 'application/octet-stream';
  }

  Future<bool?> _showMismatchDialog(
    BuildContext dialogParentContext,
    List<Map<String, dynamic>> mismatches,
  ) {
    return showDialog<bool>(
      context: dialogParentContext,
      barrierDismissible: false,
      builder: (BuildContext dialogContext) {
        return AlertDialog(
          title: const Text(
            'Hồ sơ bệnh án không khớp',
            style: TextStyle(fontWeight: FontWeight.w700),
          ),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  'Thông tin trích xuất từ bệnh án khác với hồ sơ Người cao tuổi vừa đăng ký:',
                  style: TextStyle(fontSize: 13.5),
                ),
                const SizedBox(height: 10),
                ...mismatches.map((Map<String, dynamic> item) {
                  final String label =
                      (item['label'] ?? item['field'] ?? '').toString();
                  final String reg = (item['registeredValue'] ?? '').toString();
                  final String ext = (item['extractedValue'] ?? '').toString();
                  return Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: Text('$label: $reg → $ext'),
                  );
                }),
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(dialogContext).pop(false),
              child: const Text('Không nộp hồ sơ bệnh án nữa'),
            ),
            ElevatedButton(
              onPressed: () => Navigator.of(dialogContext).pop(true),
              style: ElevatedButton.styleFrom(
                backgroundColor: AppColors.primary,
                foregroundColor: Colors.white,
              ),
              child: const Text('Nộp & sửa thông tin theo hồ sơ'),
            ),
          ],
        );
      },
    );
  }

  Future<String?> _uploadOptionalMedicalRecord(BuildContext pinContext) async {
    if (_pickedMedicalBytes == null || _pickedMedicalFileName == null) {
      return null;
    }
    try {
      final List<ElderProfileModel> elders =
          await CareNestSession.instance.listElders();
      if (elders.isEmpty) {
        return 'Đăng ký thành công, nhưng chưa tìm thấy hồ sơ để tải bệnh án. Bạn có thể nộp sau trong mục Hồ sơ.';
      }
      final String elderId = elders.first.id;
      try {
        await ApiClient.instance.postMultipart(
          '/elders/$elderId/medical-records',
          fields: <String, String>{'title': _pickedMedicalFileName!},
          fileName: _pickedMedicalFileName,
          fileContentType: _guessContentType(_pickedMedicalFileName),
          fileBytes: _pickedMedicalBytes,
        );
        return null;
      } on ApiException catch (e) {
        final dynamic rawData = e.data;
        if (e.statusCode == 409 &&
            rawData is Map<String, dynamic> &&
            rawData['code'] == 'ELDER_PROFILE_MISMATCH' &&
            pinContext.mounted) {
          final List<Map<String, dynamic>> mismatches =
              ((rawData['mismatches'] as List<dynamic>?) ?? <dynamic>[])
                  .whereType<Map<String, dynamic>>()
                  .toList();
          final bool? confirmSync =
              await _showMismatchDialog(pinContext, mismatches);
          if (confirmSync == true) {
            await ApiClient.instance.postMultipart(
              '/elders/$elderId/medical-records',
              fields: <String, String>{
                'title': _pickedMedicalFileName!,
                'conflictAction': 'SYNC_ELDER_AND_UPLOAD',
              },
              fileName: _pickedMedicalFileName,
              fileContentType: _guessContentType(_pickedMedicalFileName),
              fileBytes: _pickedMedicalBytes,
            );
            return null;
          }
          return 'Đã tạo tài khoản thành công (bỏ qua nộp hồ sơ bệnh án).';
        }
        return 'Đăng ký thành công, nhưng chưa nộp được bệnh án (${e.message}). Bạn có thể nộp sau trong mục Hồ sơ.';
      }
    } catch (_) {
      return 'Đăng ký thành công, nhưng chưa tải được bệnh án lên máy chủ. Bạn có thể nộp sau trong mục Hồ sơ.';
    }
  }

  @override
  void dispose() {
    _familyMemberNameCtrl.dispose();
    _familyMemberPhoneCtrl.dispose();
    _passwordCtrl.dispose();
    _secondaryNameCtrl.dispose();
    _secondaryPhoneCtrl.dispose();
    _secondaryRelCtrl.dispose();
    _secondaryPasswordCtrl.dispose();
    _elderFullNameCtrl.dispose();
    _dobCtrl.dispose();
    _relationshipCtrl.dispose();
    _addressCtrl.dispose();
    _elderPhoneCtrl.dispose();
    super.dispose();
  }

  Future<void> _handleSubmit() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final DateTime parsedDob =
        _parseDob(_dobCtrl.text) ?? DateTime(1950, 5, 15);
    final String dobText = _formatIsoDate(parsedDob);
    final int computedAge = _computeAgeFromDob(dobText);
    final String rawElderName = _elderFullNameCtrl.text.trim();
    final String elderGender = _elderGender;
    final String formattedElderName = ElderProfileModel.formatHonorificName(
      rawElderName,
      elderGender,
    );
    final String relationship = _relationshipCtrl.text.trim().isEmpty
        ? 'Người giám hộ'
        : _relationshipCtrl.text.trim();

    final String activePhone = _familyMemberPhoneCtrl.text.trim();
    if (_addSecondaryGuardian &&
        _secondaryPhoneCtrl.text.trim() == activePhone) {
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          const SnackBar(
            content: Text(
              'Số điện thoại Người giám hộ thứ 2 không được trùng với Người giám hộ chính.',
            ),
            behavior: SnackBarBehavior.floating,
          ),
        );
      return;
    }
    final String familyName = _familyMemberNameCtrl.text.trim();
    final String cleanElderPhone =
        _elderPhoneCtrl.text.replaceAll(RegExp(r'\s+'), '').trim();
    const String accountType = 'FAMILY_MEMBER';

    final Map<String, dynamic> payload = <String, dynamic>{
      'fullName': familyName,
      'phone': activePhone,
      'password': _passwordCtrl.text,
      'accountType': accountType,
      'elderFullName': formattedElderName,
      'elderDateOfBirth': dobText,
      'elderAge': computedAge,
      'elderGender': elderGender,
      'elderHomeAddress': _addressCtrl.text.trim(),
      if (_homePoint case final point?) 'elderHomePoint': carePointJson(point),
      if (cleanElderPhone.isNotEmpty) 'elderPhone': cleanElderPhone,
      'familyMemberName': familyName,
      'relationshipWithFamily': relationship,
      'familyMemberPhone': activePhone,
      'localEmergencyPhone': activePhone,
      if (_addSecondaryGuardian) ...<String, dynamic>{
        'secondaryGuardianName': _secondaryNameCtrl.text.trim(),
        'secondaryGuardianPhone': _secondaryPhoneCtrl.text.trim(),
        'secondaryGuardianPassword': _secondaryPasswordCtrl.text,
        'secondaryGuardianRelationship': _secondaryRelCtrl.text.trim().isEmpty
            ? 'Người giám hộ'
            : _secondaryRelCtrl.text.trim(),
      },
      if (_extractedMedicalHistoryNotes != null &&
          _extractedMedicalHistoryNotes!.isNotEmpty)
        'elderMedicalHistoryNotes': _extractedMedicalHistoryNotes,
      if (_pickedMedicalFileName != null)
        'medicalRecordFileName': _pickedMedicalFileName,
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
          'Đăng ký tài khoản Người giám hộ & Người cao tuổi thành công!';

      // Bước 2: Mở màn hình xác minh OTP 6 số
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (BuildContext pinContext) => SecurityPinScreen(
            phoneNumber: activePhone,
            helperHint: 'Mã OTP đã được gửi ',
            onVerify: (String pin) async {
              final Map<String, dynamic> cleanPayload =
                  Map<String, dynamic>.from(payload)
                    ..remove('medicalRecordFileName');
              await CareNestSession.instance.registerMobile(<String, dynamic>{
                ...cleanPayload,
                'otpCode': pin,
              });
              if (!pinContext.mounted) return;
              final String? uploadWarning =
                  await _uploadOptionalMedicalRecord(pinContext);
              if (!pinContext.mounted) return;
              final String finalMsg = uploadWarning ??
                  (_pickedMedicalFileName != null
                      ? 'Đăng ký tài khoản & nộp hồ sơ bệnh án thành công!'
                      : successMessage);
              ScaffoldMessenger.of(pinContext)
                ..hideCurrentSnackBar()
                ..showSnackBar(
                  SnackBar(
                    content: Text(finalMsg),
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
                        'Đăng ký Người giám hộ',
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
                          const AuthFieldLabel('Họ và tên Người giám hộ'),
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
                              label: 'họ tên Người giám hộ',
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
                          const AuthFieldLabel('Họ và tên Người cao tuổi'),
                          const SizedBox(height: 6),
                          TextFormField(
                            key: const ValueKey<String>('elder-name-field'),
                            controller: _elderFullNameCtrl,
                            textInputAction: TextInputAction.next,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: _elderGender == 'MALE'
                                  ? 'Nguyễn Văn An'
                                  : 'Nguyễn Thị Lan',
                              borderRadius: 14,
                            ),
                            validator: (String? v) => validateVietnameseName(
                              v,
                              label: 'họ tên Người cao tuổi',
                            ),
                          ),
                          const SizedBox(height: 12),
                          Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Expanded(
                                flex: 6,
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    const AuthFieldLabel('Ngày tháng năm sinh'),
                                    const SizedBox(height: 6),
                                    TextFormField(
                                      key: const ValueKey<String>(
                                        'elder-dob-field',
                                      ),
                                      controller: _dobCtrl,
                                      keyboardType: TextInputType.datetime,
                                      textInputAction: TextInputAction.next,
                                      onChanged: (_) => setState(() {}),
                                      style: AppTextStyles.inputText,
                                      decoration: buildAuthInputDecoration(
                                        context: context,
                                        hintText: 'YYYY-MM-DD',
                                        borderRadius: 14,
                                      ).copyWith(
                                        suffixIcon: IconButton(
                                          tooltip: 'Chọn ngày sinh',
                                          icon: const Icon(
                                            Icons.calendar_today_outlined,
                                            size: 18,
                                            color: AppColors.primary,
                                          ),
                                          onPressed: _pickDob,
                                        ),
                                      ),
                                      validator: (String? v) {
                                        final DateTime? d = _parseDob(v ?? '');
                                        if (d == null ||
                                            d.year < 1900 ||
                                            d.isAfter(DateTime.now())) {
                                          return 'Nhập YYYY-MM-DD';
                                        }
                                        return null;
                                      },
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      'Tuổi hiện tại: ${_computeAgeFromDob(_dobCtrl.text)} tuổi',
                                      style: const TextStyle(
                                        fontSize: 11.5,
                                        color: AppColors.primary,
                                        fontWeight: FontWeight.w600,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                flex: 5,
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    const AuthFieldLabel('Giới tính'),
                                    const SizedBox(height: 6),
                                    KeyedSubtree(
                                      key: const ValueKey<String>(
                                        'elder-gender-field',
                                      ),
                                      child: DropdownButtonFormField<String>(
                                        key: _genderFieldKey,
                                        initialValue: _elderGender,
                                        isExpanded: true,
                                        decoration: buildAuthInputDecoration(
                                          context: context,
                                          hintText: 'Nữ (Bà)',
                                          borderRadius: 14,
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
                                        onChanged: (String? value) {
                                          if (value != null) {
                                            setState(() => _elderGender = value);
                                          }
                                        },
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 12),
                          const AuthFieldLabel(
                            'Mối quan hệ với Người cao tuổi',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            key: const ValueKey<String>(
                              'elder-relationship-field',
                            ),
                            controller: _relationshipCtrl,
                            textInputAction: TextInputAction.next,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: 'VD: Con trai, Con gái, Cháu nội...',
                              prefixIcon: Icons.family_restroom_outlined,
                              borderRadius: 14,
                            ),
                            validator: (String? v) =>
                                (v == null || v.trim().isEmpty)
                                    ? 'Vui lòng nhập mối quan hệ với Người cao tuổi'
                                    : null,
                          ),
                          const SizedBox(height: 12),
                          const AuthFieldLabel(
                            'Địa chỉ lắp Camera & nhận dịch vụ',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            key: const ValueKey<String>('elder-address-field'),
                            controller: _addressCtrl,
                            onChanged: (_) {
                              if (_homePoint != null) {
                                setState(() => _homePoint = null);
                              }
                            },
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
                          CareLocationButton(
                            address: _addressCtrl,
                            point: _homePoint,
                            onConfirmed: (point) =>
                                setState(() => _homePoint = point),
                          ),
                          const SizedBox(height: 12),
                          const AuthFieldLabel(
                            'SĐT Người cao tuổi (đăng nhập đồng hồ — không bắt buộc)',
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            key: const ValueKey<String>('elder-phone-field'),
                            controller: _elderPhoneCtrl,
                            keyboardType: TextInputType.phone,
                            textInputAction: TextInputAction.done,
                            style: AppTextStyles.inputText,
                            decoration: buildAuthInputDecoration(
                              context: context,
                              hintText: '0918800001 (để trống nếu dùng SĐT người thân)',
                              prefixIcon: Icons.watch_outlined,
                              borderRadius: 14,
                            ),
                            validator: (String? v) {
                              final String clean =
                                  (v ?? '').replaceAll(RegExp(r'\s+'), '').trim();
                              if (clean.isEmpty) return null;
                              if (!RegExp(r'^0\d{9}$').hasMatch(clean)) {
                                return 'SĐT phải gồm 10 chữ số bắt đầu bằng 0';
                              }
                              return null;
                            },
                          ),
                          const SizedBox(height: 14),
                          const AuthFieldLabel(
                            'Hồ sơ bệnh án (không bắt buộc — có thể nộp sau)',
                          ),
                          const SizedBox(height: 6),
                          Row(
                            children: [
                              Expanded(
                                child: OutlinedButton.icon(
                                  key: const ValueKey<String>(
                                    'pick-medical-record-register-btn',
                                  ),
                                  onPressed: (_submitting || _parsingMedicalFile)
                                      ? null
                                      : _pickMedicalRecord,
                                  icon: const Icon(
                                    Icons.upload_file_outlined,
                                    size: 19,
                                  ),
                                  label: Text(
                                    _pickedMedicalFileName ?? 'Nộp hồ sơ bệnh án',
                                    overflow: TextOverflow.ellipsis,
                                  ),
                                  style: OutlinedButton.styleFrom(
                                    foregroundColor: AppColors.primary,
                                    side: const BorderSide(
                                      color: AppColors.primary,
                                    ),
                                    padding: const EdgeInsets.symmetric(
                                      vertical: 13,
                                      horizontal: 14,
                                    ),
                                    shape: RoundedRectangleBorder(
                                      borderRadius: BorderRadius.circular(14),
                                    ),
                                  ),
                                ),
                              ),
                              if (_pickedMedicalFileName != null) ...[
                                const SizedBox(width: 6),
                                IconButton(
                                  tooltip: 'Bỏ chọn tệp',
                                  onPressed: () => setState(() {
                                    _pickedMedicalFileName = null;
                                    _pickedMedicalBytes = null;
                                    _parsingMedicalFile = false;
                                    _medicalPreviewSummary = null;
                                    _extractedMedicalHistoryNotes = null;
                                  }),
                                  icon: const Icon(
                                    Icons.close_rounded,
                                    color: AppColors.danger,
                                  ),
                                ),
                              ],
                            ],
                          ),
                          if (_parsingMedicalFile) ...[
                            const SizedBox(height: 8),
                            const LinearProgressIndicator(minHeight: 2.5),
                            const SizedBox(height: 4),
                            Text(
                              'Đang đọc bệnh án để tự động điền thông tin...',
                              style: AppTextStyles.caption.copyWith(
                                color: AppColors.primary,
                              ),
                            ),
                          ] else if (_medicalPreviewSummary != null) ...[
                            const SizedBox(height: 8),
                            Container(
                              width: double.infinity,
                              padding: const EdgeInsets.symmetric(
                                horizontal: 10,
                                vertical: 8,
                              ),
                              decoration: BoxDecoration(
                                color: AppColors.primaryLight,
                                borderRadius: BorderRadius.circular(10),
                                border: Border.all(
                                  color: AppColors.primary.withValues(
                                    alpha: 0.25,
                                  ),
                                ),
                              ),
                              child: Text(
                                _medicalPreviewSummary!,
                                style: AppTextStyles.caption.copyWith(
                                  color: AppColors.primary,
                                  fontWeight: FontWeight.w500,
                                ),
                              ),
                            ),
                          ],
                        ],
                      ),
                      const SizedBox(height: 14),
                      _buildSectionCard(
                        children: [
                          Material(
                            color: Colors.transparent,
                            child: SwitchListTile(
                              key: const ValueKey<String>(
                                'toggle-secondary-guardian',
                              ),
                              contentPadding: EdgeInsets.zero,
                              value: _addSecondaryGuardian,
                              activeThumbColor: AppColors.primary,
                              title: const Text(
                                'Thêm tài khoản Người giám hộ thứ 2 (tuỳ chọn)',
                                style: TextStyle(
                                  fontSize: 14.5,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                              subtitle: const Text(
                                'Cả 2 tài khoản sẽ cùng liên kết với Người cao tuổi này.',
                                style: AppTextStyles.caption,
                              ),
                              onChanged: (bool value) =>
                                  setState(() => _addSecondaryGuardian = value),
                            ),
                          ),
                          if (_addSecondaryGuardian) ...[
                            const SizedBox(height: 10),
                            const AuthFieldLabel('Họ và tên Người giám hộ 2'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'secondary-guardian-name-field',
                              ),
                              controller: _secondaryNameCtrl,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: 'Nguyễn Minh Tuấn',
                                prefixIcon: Icons.person_add_alt_1_outlined,
                                borderRadius: 14,
                              ),
                              validator: (String? v) => _addSecondaryGuardian
                                  ? validateVietnameseName(
                                      v,
                                      label: 'họ tên Người giám hộ 2',
                                    )
                                  : null,
                            ),
                            const SizedBox(height: 12),
                            const AuthFieldLabel(
                              'Số điện thoại Người giám hộ 2',
                            ),
                            const SizedBox(height: 6),
                            AuthPhoneField(
                              key: const ValueKey<String>(
                                'secondary-guardian-phone-field',
                              ),
                              controller: _secondaryPhoneCtrl,
                              hintText: '0909888777',
                              borderRadius: 14,
                            ),
                            const SizedBox(height: 12),
                            const AuthFieldLabel('Mối quan hệ với Người cao tuổi'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'secondary-guardian-relationship-field',
                              ),
                              controller: _secondaryRelCtrl,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: 'Con trai / Con dâu / Người giám hộ',
                                prefixIcon: Icons.family_restroom_outlined,
                                borderRadius: 14,
                              ),
                            ),
                            const SizedBox(height: 12),
                            const AuthFieldLabel('Mật khẩu Người giám hộ 2'),
                            const SizedBox(height: 6),
                            AuthPasswordField(
                              key: const ValueKey<String>(
                                'secondary-guardian-password-field',
                              ),
                              controller: _secondaryPasswordCtrl,
                              hintText: 'Ít nhất 8 ký tự',
                              borderRadius: 14,
                              textInputAction: TextInputAction.done,
                            ),
                          ],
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
                                : 'Tạo tài khoản Người giám hộ',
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
