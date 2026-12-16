import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/utils/local_file_reader.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình nộp tệp hồ sơ bệnh án đơn giản.
class MedicalRecordScreen extends StatefulWidget {
  const MedicalRecordScreen({super.key, this.initialElderId});

  final String? initialElderId;

  @override
  State<MedicalRecordScreen> createState() => _MedicalRecordScreenState();
}

class _MedicalRecordScreenState extends State<MedicalRecordScreen> {
  List<ElderProfileModel> _elders = <ElderProfileModel>[];
  String? _selectedElderId;
  List<Map<String, dynamic>> _records = <Map<String, dynamic>>[];

  String? _pickedFileName;
  List<int>? _pickedBytes;

  bool _loading = true;
  bool _submitting = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadInitial();
  }

  Future<void> _loadInitial() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final List<ElderProfileModel> elders =
          await CareNestSession.instance.listElders();
      String? targetId = widget.initialElderId ??
          ApiClient.instance.currentElderId ??
          (elders.isNotEmpty ? elders.first.id : null);
      if (targetId != null &&
          elders.isNotEmpty &&
          !elders.any((ElderProfileModel e) => e.id == targetId)) {
        targetId = elders.first.id;
      }
      List<Map<String, dynamic>> records = <Map<String, dynamic>>[];
      if (targetId != null) {
        records = await _fetchRecords(targetId);
      }
      if (!mounted) return;
      setState(() {
        _elders = elders;
        _selectedElderId = targetId;
        _records = records;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } finally {
      if (mounted) {
        setState(() => _loading = false);
      }
    }
  }

  Future<List<Map<String, dynamic>>> _fetchRecords(String elderId) async {
    final Map<String, dynamic> res =
        await ApiClient.instance.get('/elders/$elderId/medical-records');
    final dynamic data = res['data'];
    if (data is List) {
      return data.whereType<Map<String, dynamic>>().toList();
    }
    return <Map<String, dynamic>>[];
  }

  Future<void> _pickFile() async {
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
          content: Text('Không thể đọc tệp đã chọn.'),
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
      _pickedFileName = picked.name;
      _pickedBytes = bytes;
    });
  }

  String _guessContentType(String? fileName) {
    final String lower = (fileName ?? '').toLowerCase();
    if (lower.endsWith('.pdf')) return 'application/pdf';
    if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg';
    if (lower.endsWith('.png')) return 'image/png';
    return 'application/octet-stream';
  }

  Future<void> _sendMultipartUpload({String? conflictAction}) async {
    await ApiClient.instance.postMultipart(
      '/elders/$_selectedElderId/medical-records',
      fields: <String, String>{
        'title': _pickedFileName!,
        if (conflictAction != null) 'conflictAction': conflictAction,
      },
      fileName: _pickedFileName,
      fileContentType: _guessContentType(_pickedFileName),
      fileBytes: _pickedBytes,
    );
  }

  Future<bool?> _showMismatchDialog(List<Map<String, dynamic>> mismatches) {
    return showDialog<bool>(
      context: context,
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
                  'Thông tin trích xuất từ bệnh án khác với hồ sơ Người cao tuổi đã đăng ký:',
                  style: TextStyle(fontSize: 13.5),
                ),
                const SizedBox(height: 10),
                ...mismatches.map((Map<String, dynamic> item) {
                  final String label = (item['label'] ?? item['field'] ?? '').toString();
                  final String reg = (item['registeredValue'] ?? '').toString();
                  final String ext = (item['extractedValue'] ?? '').toString();
                  return Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: Container(
                      padding: const EdgeInsets.all(10),
                      decoration: BoxDecoration(
                        color: const Color(0xFFFFF7ED),
                        borderRadius: BorderRadius.circular(10),
                        border: Border.all(color: const Color(0xFFFDBA74)),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            label,
                            style: const TextStyle(
                              fontWeight: FontWeight.w700,
                              fontSize: 13,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text('• Đã đăng ký: $reg', style: const TextStyle(fontSize: 12.5)),
                          Text('• Trong bệnh án: $ext', style: const TextStyle(fontSize: 12.5)),
                        ],
                      ),
                    ),
                  );
                }),
                const SizedBox(height: 4),
                const Text(
                  'Vui lòng chọn một trong hai phương án:',
                  style: TextStyle(fontWeight: FontWeight.w600, fontSize: 13),
                ),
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

  Future<void> _submit() async {
    if (_selectedElderId == null) return;
    if (_pickedBytes == null || _pickedFileName == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Vui lòng chọn tệp hồ sơ bệnh án.'),
          behavior: SnackBarBehavior.floating,
        ),
      );
      return;
    }
    setState(() => _submitting = true);
    try {
      await _sendMultipartUpload();
      final List<Map<String, dynamic>> updated =
          await _fetchRecords(_selectedElderId!);
      if (!mounted) return;
      setState(() {
        _records = updated;
        _pickedFileName = null;
        _pickedBytes = null;
      });
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          const SnackBar(
            content: Text('Đã gửi hồ sơ bệnh án thành công.'),
            behavior: SnackBarBehavior.floating,
          ),
        );
    } on ApiException catch (e) {
      if (!mounted) return;
      final dynamic rawData = e.data;
      if (e.statusCode == 409 &&
          rawData is Map<String, dynamic> &&
          rawData['code'] == 'ELDER_PROFILE_MISMATCH') {
        final List<Map<String, dynamic>> mismatches =
            ((rawData['mismatches'] as List<dynamic>?) ?? <dynamic>[])
                .whereType<Map<String, dynamic>>()
                .toList();
        final bool? confirmSync = await _showMismatchDialog(mismatches);
        if (!mounted) return;
        if (confirmSync == true) {
          try {
            await _sendMultipartUpload(conflictAction: 'SYNC_ELDER_AND_UPLOAD');
            final List<ElderProfileModel> refreshedElders =
                await CareNestSession.instance.listElders();
            final List<Map<String, dynamic>> updated =
                await _fetchRecords(_selectedElderId!);
            if (!mounted) return;
            for (final ElderProfileModel el in refreshedElders) {
              if (el.id == _selectedElderId) {
                ApiClient.instance.currentElderName = el.displayName;
                break;
              }
            }
            setState(() {
              _elders = refreshedElders;
              _records = updated;
              _pickedFileName = null;
              _pickedBytes = null;
            });
            ScaffoldMessenger.of(context)
              ..hideCurrentSnackBar()
              ..showSnackBar(
                const SnackBar(
                  content: Text(
                    'Đã cập nhật thông tin Người cao tuổi theo hồ sơ và gửi bệnh án thành công.',
                  ),
                  behavior: SnackBarBehavior.floating,
                ),
              );
          } on ApiException catch (syncErr) {
            if (!mounted) return;
            ScaffoldMessenger.of(context)
              ..hideCurrentSnackBar()
              ..showSnackBar(
                SnackBar(
                  content: Text(syncErr.message),
                  behavior: SnackBarBehavior.floating,
                ),
              );
          }
        } else {
          setState(() {
            _pickedFileName = null;
            _pickedBytes = null;
          });
          ScaffoldMessenger.of(context)
            ..hideCurrentSnackBar()
            ..showSnackBar(
              const SnackBar(
                content: Text('Đã hủy nộp hồ sơ bệnh án.'),
                behavior: SnackBarBehavior.floating,
              ),
            );
        }
        return;
      }

      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(content: Text(e.message), behavior: SnackBarBehavior.floating),
        );
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
  }

  Future<void> _deleteRecord(String recordId) async {
    if (_selectedElderId == null) return;
    try {
      await ApiClient.instance
          .delete('/elders/$_selectedElderId/medical-records/$recordId');
      final List<Map<String, dynamic>> updated =
          await _fetchRecords(_selectedElderId!);
      if (!mounted) return;
      setState(() => _records = updated);
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(e.message), behavior: SnackBarBehavior.floating),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        surfaceTintColor: Colors.transparent,
        title: const Text(
          'Nộp hồ sơ bệnh án',
          style: AppTextStyles.heading2,
        ),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(
                  child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(_error!, textAlign: TextAlign.center),
                        const SizedBox(height: 12),
                        ElevatedButton(
                          onPressed: _loadInitial,
                          child: const Text('Thử lại'),
                        ),
                      ],
                    ),
                  ),
                )
              : _elders.isEmpty
                  ? const Center(
                      child: Padding(
                        padding: EdgeInsets.all(24),
                        child: Text(
                          'Chưa có hồ sơ Người cao tuổi.',
                          textAlign: TextAlign.center,
                          style: AppTextStyles.subtitle,
                        ),
                      ),
                    )
                  : SingleChildScrollView(
                      padding: const EdgeInsets.all(16),
                      child: Center(
                        child: ConstrainedBox(
                          constraints: const BoxConstraints(maxWidth: 440),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              if (_elders.length > 1) ...[
                                AuthCard(
                                  child: DropdownButtonFormField<String>(
                                    initialValue: _selectedElderId,
                                    decoration: buildAuthInputDecoration(
                                      context: context,
                                      hintText: 'Chọn Người cao tuổi',
                                      prefixIcon: Icons.elderly_rounded,
                                    ),
                                    items: _elders
                                        .map(
                                          (ElderProfileModel e) =>
                                              DropdownMenuItem<String>(
                                            value: e.id,
                                            child: Text(e.displayName),
                                          ),
                                        )
                                        .toList(),
                                    onChanged: (String? id) async {
                                      if (id == null) return;
                                      setState(() => _selectedElderId = id);
                                      final List<Map<String, dynamic>> list =
                                          await _fetchRecords(id);
                                      if (mounted) {
                                        setState(() => _records = list);
                                      }
                                    },
                                  ),
                                ),
                                const SizedBox(height: 14),
                              ],
                              AuthCard(
                                child: Column(
                                  crossAxisAlignment:
                                      CrossAxisAlignment.stretch,
                                  children: [
                                    OutlinedButton.icon(
                                      onPressed: _pickFile,
                                      icon: const Icon(
                                          Icons.upload_file_rounded),
                                      label: Text(
                                        _pickedFileName ?? 'Chọn tệp gửi lên',
                                      ),
                                      style: OutlinedButton.styleFrom(
                                        foregroundColor: AppColors.primary,
                                        side: const BorderSide(
                                            color: AppColors.cardBorder),
                                        padding: const EdgeInsets.symmetric(
                                            vertical: 14, horizontal: 14),
                                        shape: RoundedRectangleBorder(
                                          borderRadius:
                                              BorderRadius.circular(14),
                                        ),
                                      ),
                                    ),
                                    const SizedBox(height: 14),
                                    AuthPrimaryButton(
                                      label: _submitting
                                          ? 'Đang gửi...'
                                          : 'Gửi hồ sơ',
                                      onPressed:
                                          _submitting ? () {} : _submit,
                                    ),
                                  ],
                                ),
                              ),
                              if (_records.isNotEmpty) ...[
                                const SizedBox(height: 16),
                                ..._records.map((Map<String, dynamic> r) {
                                  final String label =
                                      (r['fileName'] ?? r['title'] ?? '')
                                          .toString();
                                  final dynamic spo2 = r['extractedSpo2'];
                                  final dynamic hr = r['extractedHeartRate'];
                                  final dynamic pulse = r['extractedPulse'];
                                  final String vitalsText =
                                      'SpO2: ${spo2 != null ? '$spo2%' : '--'} · '
                                      'Nhịp tim: ${hr != null ? '$hr l/p' : '--'} · '
                                      'Mạch: ${pulse != null ? '$pulse l/p' : '--'}';
                                  return Padding(
                                    padding: const EdgeInsets.only(bottom: 8),
                                    child: AuthCard(
                                      child: Row(
                                        children: [
                                          const Icon(
                                            Icons.insert_drive_file_outlined,
                                            size: 20,
                                            color: AppColors.primary,
                                          ),
                                          const SizedBox(width: 10),
                                          Expanded(
                                            child: Column(
                                              crossAxisAlignment:
                                                  CrossAxisAlignment.start,
                                              children: [
                                                Text(
                                                  label,
                                                  style: const TextStyle(
                                                    fontSize: 14,
                                                    fontWeight: FontWeight.w600,
                                                    color:
                                                        AppColors.textPrimary,
                                                  ),
                                                ),
                                                const SizedBox(height: 3),
                                                Text(
                                                  vitalsText,
                                                  style: const TextStyle(
                                                    fontSize: 12,
                                                    color: AppColors.primary,
                                                    fontWeight: FontWeight.w600,
                                                  ),
                                                ),
                                              ],
                                            ),
                                          ),
                                          IconButton(
                                            onPressed: () => _deleteRecord(
                                              (r['id'] ?? '').toString(),
                                            ),
                                            icon: const Icon(
                                              Icons.delete_outline,
                                              color: Color(0xFFC82323),
                                              size: 20,
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  );
                                }),
                              ],
                            ],
                          ),
                        ),
                      ),
                    ),
    );
  }
}
