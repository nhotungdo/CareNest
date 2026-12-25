import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:latlong2/latlong.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/core/utils/local_file_reader.dart';
import 'package:carenest_mobile/features/auth/security_pin_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';
import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';

/// Đăng ký tài khoản Người cao tuổi độc lập (không cần liên kết Người giám hộ).
class ElderRegisterScreen extends StatefulWidget {
  const ElderRegisterScreen({super.key, this.onSubmitOverride});

  final Future<void> Function(Map<String, dynamic> payload)? onSubmitOverride;

  @override
  State<ElderRegisterScreen> createState() => _ElderRegisterScreenState();
}

class _ElderRegisterScreenState extends State<ElderRegisterScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();

  final TextEditingController _fullNameCtrl = TextEditingController();
  final TextEditingController _phoneCtrl = TextEditingController();
  final TextEditingController _passwordCtrl = TextEditingController();
  final TextEditingController _dobCtrl = TextEditingController(
    text: '1950-05-15',
  );
  final TextEditingController _addressCtrl = TextEditingController();
  final TextEditingController _emergencyPhoneCtrl = TextEditingController();

  LatLng? _homePoint;
  String _gender = 'FEMALE';

  final GlobalKey<FormFieldState<String>> _genderFieldKey =
      GlobalKey<FormFieldState<String>>();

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

  String _guessContentType(String? fileName) {
    final String lower = (fileName ?? '').toLowerCase();
    if (lower.endsWith('.pdf')) return 'application/pdf';
    if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg';
    if (lower.endsWith('.png')) return 'image/png';
    return 'application/octet-stream';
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
          _fullNameCtrl.text = cleanName;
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
          _gender = rawGender;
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
      String? elderId = CareNestSession.instance.accountId;
      if (elderId == null || elderId.isEmpty) {
        final List<ElderProfileModel> elders =
            await CareNestSession.instance.listElders();
        if (elders.isNotEmpty) {
          elderId = elders.first.id;
        }
      }
      if (elderId == null || elderId.isEmpty) {
        return 'Đăng ký thành công, nhưng chưa tìm thấy hồ sơ để tải bệnh án. Bạn có thể nộp sau trong mục Hồ sơ.';
      }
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
    _fullNameCtrl.dispose();
    _phoneCtrl.dispose();
    _passwordCtrl.dispose();
    _dobCtrl.dispose();
    _addressCtrl.dispose();
    _emergencyPhoneCtrl.dispose();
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
    final String rawName = _fullNameCtrl.text.trim();
    final String formattedName = ElderProfileModel.formatHonorificName(
      rawName,
      _gender,
    );
    final String phone = _phoneCtrl.text.trim();
    final String emergencyPhone = _emergencyPhoneCtrl.text.trim().isNotEmpty
        ? _emergencyPhoneCtrl.text.trim()
        : phone;

    const String accountType = 'ELDER';

    final Map<String, dynamic> payload = <String, dynamic>{
      'fullName': formattedName,
      'phone': phone,
      'password': _passwordCtrl.text,
      'accountType': accountType,
      'elderFullName': formattedName,
      'elderDateOfBirth': dobText,
      'elderAge': computedAge,
      'elderGender': _gender,
      'elderHomeAddress': _addressCtrl.text.trim(),
      if (_homePoint case final point?) 'elderHomePoint': carePointJson(point),
      'localEmergencyPhone': emergencyPhone,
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

      await CareNestSession.instance.sendRegisterOtp(
        phone: phone,
        accountType: accountType,
      );
      if (!mounted) return;

      const String destinationRoute = AppRoutes.home;
      const String successMessage =
          'Đăng ký tài khoản Người cao tuổi thành công!';

      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (BuildContext pinContext) => SecurityPinScreen(
            phoneNumber: phone,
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
                phone: phone,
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
            height: 40,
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
    final int currentAge = _computeAgeFromDob(_dobCtrl.text);

    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        body: SafeArea(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 440),
                child: Form(
                  key: _formKey,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      _buildTopBar(),
                      const SizedBox(height: 18),
                      const Text(
                        'Tài khoản người cao tuổi',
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
                      const SizedBox(height: 6),
                      const Text(
                        'Tự theo dõi sức khỏe, kết nối đồng hồ thông minh AI và đặt dịch vụ chăm sóc độc lập.',
                        style: AppTextStyles.subtitle,
                      ),
                      const SizedBox(height: 18),

                      // Card 1: Thông tin đăng nhập
                      AuthCard(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const AuthFieldLabel('Họ và tên Người cao tuổi'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'elder-reg-name-field',
                              ),
                              controller: _fullNameCtrl,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: _gender == 'MALE'
                                    ? 'Nguyễn Văn Hùng'
                                    : 'Nguyễn Thị Lan',
                                prefixIcon: Icons.elderly_rounded,
                              ),
                              validator: (String? v) => validateVietnameseName(
                                v,
                                label: 'họ tên Người cao tuổi',
                              ),
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Số điện thoại (nhận OTP)'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'elder-reg-phone-field',
                              ),
                              controller: _phoneCtrl,
                              keyboardType: TextInputType.phone,
                              textInputAction: TextInputAction.next,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: '0912345678',
                                prefixIcon: Icons.phone_outlined,
                              ),
                              validator: (String? v) {
                                final String raw = (v ?? '').trim();
                                if (!RegExp(r'^0\d{9}$').hasMatch(raw)) {
                                  return 'Số điện thoại phải bắt đầu bằng 0 và gồm đúng 10 chữ số';
                                }
                                return null;
                              },
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Mật khẩu'),
                            const SizedBox(height: 6),
                            AuthPasswordField(
                              key: const ValueKey<String>(
                                'elder-reg-password-field',
                              ),
                              controller: _passwordCtrl,
                              hintText: 'Tối thiểu 8 ký tự',
                              textInputAction: TextInputAction.next,
                              validator: (String? v) {
                                if (v == null || v.length < 8) {
                                  return 'Mật khẩu tối thiểu 8 ký tự';
                                }
                                return null;
                              },
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 14),

                      // Card 2: Thông tin cá nhân, địa chỉ & hồ sơ bệnh án
                      AuthCard(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const Text(
                              'Thông tin cá nhân & Địa chỉ',
                              style: AppTextStyles.heading2,
                            ),
                            const SizedBox(height: 14),
                            Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Expanded(
                                  flex: 3,
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      const AuthFieldLabel(
                                        'Ngày tháng năm sinh',
                                      ),
                                      const SizedBox(height: 6),
                                      TextFormField(
                                        key: const ValueKey<String>(
                                          'elder-reg-dob-field',
                                        ),
                                        controller: _dobCtrl,
                                        readOnly: false,
                                        style: AppTextStyles.inputText,
                                        onChanged: (_) => setState(() {}),
                                        decoration: buildAuthInputDecoration(
                                          context: context,
                                          hintText: 'YYYY-MM-DD',
                                          suffixIcon: IconButton(
                                            tooltip: 'Chọn ngày sinh',
                                            onPressed: _pickDob,
                                            icon: const Icon(
                                              Icons.calendar_today_outlined,
                                              size: 18,
                                              color: AppColors.primary,
                                            ),
                                          ),
                                        ),
                                        validator: (String? v) {
                                          final DateTime? d = _parseDob(
                                            v ?? '',
                                          );
                                          if (d == null) {
                                            return 'Ngày sinh chưa đúng (YYYY-MM-DD)';
                                          }
                                          if (d.isAfter(DateTime.now())) {
                                            return 'Ngày sinh không hợp lệ';
                                          }
                                          return null;
                                        },
                                      ),
                                      const SizedBox(height: 4),
                                      Text(
                                        'Tuổi hiện tại: $currentAge tuổi',
                                        style: const TextStyle(
                                          fontSize: 12,
                                          fontWeight: FontWeight.w600,
                                          color: AppColors.primary,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  flex: 2,
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      const AuthFieldLabel('Giới tính'),
                                      const SizedBox(height: 6),
                                      DropdownButtonFormField<String>(
                                        key: _genderFieldKey,
                                        initialValue: _gender,
                                        isExpanded: true,
                                        decoration: buildAuthInputDecoration(
                                          context: context,
                                          hintText: 'Nữ',
                                        ),
                                        items: const [
                                          DropdownMenuItem<String>(
                                            value: 'FEMALE',
                                            child: Text(
                                              'Nữ',
                                              overflow: TextOverflow.ellipsis,
                                            ),
                                          ),
                                          DropdownMenuItem<String>(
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
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Địa chỉ nơi ở & nhận dịch vụ'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'elder-reg-address-field',
                              ),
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
                                hintText: '128 Võ Văn Tần, Quận 3, TP.HCM',
                                prefixIcon: Icons.home_work_outlined,
                              ),
                              validator: (String? v) {
                                if (v == null || v.trim().isEmpty) {
                                  return 'Vui lòng nhập địa chỉ nhà';
                                }
                                return null;
                              },
                            ),
                            CareLocationButton(
                              address: _addressCtrl,
                              point: _homePoint,
                              onConfirmed: _submitting
                                  ? null
                                  : (point) =>
                                      setState(() => _homePoint = point),
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel(
                              'SĐT Liên hệ khẩn cấp (không bắt buộc)',
                            ),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'elder-reg-emergency-phone-field',
                              ),
                              controller: _emergencyPhoneCtrl,
                              keyboardType: TextInputType.phone,
                              textInputAction: TextInputAction.done,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText:
                                    'VD: 115 hoặc SĐT người quen (mặc định dùng SĐT của bạn)',
                                prefixIcon: Icons.emergency_outlined,
                              ),
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel(
                              'Hồ sơ bệnh án (không bắt buộc — có thể nộp sau)',
                            ),
                            const SizedBox(height: 6),
                            OutlinedButton.icon(
                              onPressed: _parsingMedicalFile
                                  ? null
                                  : _pickMedicalRecord,
                              icon: _parsingMedicalFile
                                  ? const SizedBox(
                                      width: 16,
                                      height: 16,
                                      child: CircularProgressIndicator(
                                        strokeWidth: 2,
                                      ),
                                    )
                                  : const Icon(
                                      Icons.upload_file_rounded,
                                      size: 20,
                                    ),
                              label: Text(
                                _pickedMedicalFileName != null
                                    ? 'Đã chọn: $_pickedMedicalFileName'
                                    : 'Nộp hồ sơ bệnh án',
                                overflow: TextOverflow.ellipsis,
                              ),
                              style: OutlinedButton.styleFrom(
                                foregroundColor: AppColors.primary,
                                side: const BorderSide(
                                  color: AppColors.primary,
                                ),
                                padding: const EdgeInsets.symmetric(
                                  vertical: 12,
                                  horizontal: 14,
                                ),
                                shape: RoundedRectangleBorder(
                                  borderRadius: BorderRadius.circular(14),
                                ),
                              ),
                            ),
                            if (_medicalPreviewSummary != null) ...[
                              const SizedBox(height: 8),
                              Container(
                                padding: const EdgeInsets.all(10),
                                decoration: BoxDecoration(
                                  color: AppColors.primaryLight,
                                  borderRadius: BorderRadius.circular(10),
                                ),
                                child: Text(
                                  _medicalPreviewSummary!,
                                  style: const TextStyle(
                                    fontSize: 12.5,
                                    fontWeight: FontWeight.w600,
                                    color: AppColors.primary,
                                  ),
                                ),
                              ),
                            ],
                          ],
                        ),
                      ),
                      const SizedBox(height: 20),

                      AuthPrimaryButton(
                        label: _submitting
                            ? 'Đang gửi mã OTP...'
                            : 'Tạo tài khoản Người cao tuổi',
                        onPressed: _submitting ? () {} : _handleSubmit,
                      ),
                      const SizedBox(height: 14),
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
                            onTap: () => Navigator.of(context).pushNamedAndRemoveUntil(
                              AppRoutes.login,
                              (_) => false,
                            ),
                            behavior: HitTestBehavior.opaque,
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
