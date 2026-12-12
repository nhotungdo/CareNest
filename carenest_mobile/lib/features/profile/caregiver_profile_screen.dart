import 'dart:async';
import 'dart:convert';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_job_labels.dart';

class CaregiverProfileScreen extends StatefulWidget {
  const CaregiverProfileScreen({
    super.key,
    required this.client,
    this.fromRegistration = false,
    this.redirectApprovedToHome = true,
  });

  final ApiClient client;
  final bool fromRegistration;
  final bool redirectApprovedToHome;

  @override
  State<CaregiverProfileScreen> createState() => _CaregiverProfileScreenState();
}

class _CaregiverProfileScreenState extends State<CaregiverProfileScreen>
    with WidgetsBindingObserver {
  static const _path = '/caregiver-profiles/me';
  static const _documents = {
    'CERTIFICATE': 'Chứng chỉ chuyên môn',
    'CRIMINAL_RECORD': 'Lý lịch tư pháp',
    'CV': 'CV',
    'LABOR_CONTRACT': 'Hợp đồng lao động',
  };
  final _bio = TextEditingController();
  final _years = TextEditingController();
  final _skills = TextEditingController();
  Map<String, List<String>> _workAreas = const {};
  String? _province;
  String? _ward;
  String _previousWorkArea = '';
  final _specialtyGroups = <String>{};
  Map<String, dynamic>? _profile;
  bool _busy = false;
  String? _message;
  Timer? _reviewTimer;
  bool _checkingReview = false;
  bool _openingHome = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _load();
    _reviewTimer = Timer.periodic(
      const Duration(seconds: 30),
      (_) => _checkReview(),
    );
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _reviewTimer?.cancel();
    _bio.dispose();
    _years.dispose();
    _skills.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _checkReview();
  }

  Future<bool> _openHomeIfApproved(Map<String, dynamic> profile) async {
    final session = CareNestSession.instance;
    if (!widget.redirectApprovedToHome ||
        profile['recruitmentStatus'] != 'APPROVED' ||
        !session.isCaregiver ||
        !identical(widget.client, session.apiClient)) {
      return false;
    }
    if (_openingHome) return true;
    _openingHome = true;
    await session.confirmCaregiverApproval(profile);
    if (mounted && session.isAuthenticated) {
      Navigator.of(
        context,
      ).pushNamedAndRemoveUntil(AppRoutes.caregiverHome, (_) => false);
    }
    return true;
  }

  Map<String, dynamic> _unwrapProfile(Map<String, dynamic> result) {
    final data = result['data'];
    return data is Map<String, dynamic> ? data : result;
  }

  Future<void> _checkReview() async {
    final previous = _profile;
    if (_busy ||
        _checkingReview ||
        previous?['recruitmentStatus'] != 'PENDING' ||
        previous?['submittedAt'] == null) {
      return;
    }
    _checkingReview = true;
    try {
      final result = await widget.client.get(_path);
      if (!mounted || _busy || _profile != previous) return;
      final profile = _unwrapProfile(result);
      if (await _openHomeIfApproved(profile) || !mounted) return;
      setState(() => _profile = profile);
    } catch (_) {
      // Leave the displayed status in place and retry at the next check.
    } finally {
      _checkingReview = false;
    }
  }

  Future<void> _run(Future<void> Function() action) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _message = null;
    });
    try {
      await action();
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _message = error is ApiException
            ? error.message
            : 'Không thể hoàn tất thao tác. Vui lòng thử lại.';
      });
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _load() => _run(() async {
    final result = await widget.client.get(_path);
    if (!mounted) return;
    final data = _unwrapProfile(result);
    if (await _openHomeIfApproved(data) || !mounted) return;
    final catalog = await rootBundle.load('assets/vietnam_work_areas.json');
    if (!mounted) return;
    _bio.text = data['personalBio'] as String? ?? '';
    _years.text = data['experienceYears']?.toString() ?? '';
    final catalogJson = utf8.decode(
      catalog.buffer.asUint8List(catalog.offsetInBytes, catalog.lengthInBytes),
    );
    _workAreas = (jsonDecode(catalogJson) as Map<String, dynamic>).map(
      (province, wards) => MapEntry(province, List<String>.from(wards as List)),
    );
    _previousWorkArea = data['preferredWorkArea'] as String? ?? '';
    final parts = _previousWorkArea.split(', ');
    if (parts.length == 2 &&
        (_workAreas[parts.last]?.contains(parts.first) ?? false)) {
      _province = parts.last;
      _ward = parts.first;
      _previousWorkArea = '';
    }
    final skills = data['skills'];
    _skills.text = skills is List ? skills.whereType<String>().join('\n') : '';
    final groups = data['specialtyGroups'];
    _specialtyGroups
      ..clear()
      ..addAll(groups is List ? groups.whereType<String>() : const []);
    _profile = data;
  });

  Future<void> _submit() => _run(() async {
    if (_province == null || _ward == null) {
      _message = 'Chọn đủ tỉnh/thành phố và phường/xã muốn nhận việc.';
      return;
    }
    final years = int.tryParse(_years.text.trim());
    final skills = _skills.text
        .split('\n')
        .map((skill) => skill.trim())
        .where((skill) => skill.isNotEmpty)
        .toSet()
        .toList();
    if (years == null ||
        years < 0 ||
        years > 100 ||
        skills.isEmpty ||
        skills.length > 50 ||
        skills.any((skill) => skill.length > 120)) {
      _message =
          'Nhập số năm kinh nghiệm từ 0 đến 100 và từ 1 đến 50 kỹ năng (tối đa 120 ký tự mỗi kỹ năng).';
      return;
    }
    final uploaded = _profile?['documents'] as List? ?? [];
    if (!_documents.keys.every(uploaded.contains)) {
      _message = 'Tải đủ bốn loại giấy tờ trước khi nộp.';
      return;
    }
    final submission = await widget.client.post(
      '$_path/submit',
      body: {
        'fullName': _profile?['fullName'],
        'personalBio': _bio.text.trim(),
        'experienceYears': years,
        'skills': skills,
        'specialtyGroups': _specialtyGroups.toList(),
        'preferredWorkArea': '$_ward, $_province',
      },
    );
    if (!mounted) return;
    _profile = _unwrapProfile(submission);
    _message = 'Đã nộp hồ sơ.';
  });

  Future<void> _upload(String type) => _run(() async {
    final result = await FilePicker.platform.pickFiles(
      type: FileType.custom,
      allowedExtensions: ['pdf', 'jpg', 'jpeg', 'png'],
    );
    if (result == null || !mounted) return;
    final file = result.xFiles.single;
    final size = await file.length();
    if (size == 0 || size > 10 * 1024 * 1024) {
      _message = 'Chọn tệp PDF, JPEG hoặc PNG có dung lượng tối đa 10 MB.';
      return;
    }
    final response = await widget.client.uploadFile(
      '$_path/documents/$type',
      await file.readAsBytes(),
    );
    if (!mounted) return;
    _profile = _unwrapProfile(response);
    _message = 'Đã tải ${_documents[type]}.';
  });

  InputDecoration _field(String label, IconData icon) => InputDecoration(
    labelText: label,
    prefixIcon: Icon(icon, size: 19),
    isDense: true,
    border: OutlineInputBorder(borderRadius: BorderRadius.circular(13)),
  );

  Widget _section(List<Widget> children) => Container(
    padding: const EdgeInsets.all(14),
    margin: const EdgeInsets.only(bottom: 12),
    decoration: BoxDecoration(
      color: AppColors.card,
      borderRadius: BorderRadius.circular(16),
      border: Border.all(color: AppColors.cardBorder),
    ),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 10,
      children: children,
    ),
  );

  @override
  Widget build(BuildContext context) {
    final profile = _profile;
    final status = profile?['recruitmentStatus'];
    final firstSubmission =
        status == 'PENDING' && profile?['submittedAt'] == null;
    final editable =
        status == 'REJECTED' || (firstSubmission && widget.fromRegistration);
    final rejectionReason = profile?['rejectionReason'] as String?;
    final uploaded = profile?['documents'] as List? ?? [];
    final label = switch (status) {
      'APPROVED' => 'Đã duyệt',
      'REJECTED' => 'Bị từ chối',
      _ => firstSubmission ? 'Chưa nộp' : 'Đang chờ duyệt',
    };
    final canEdit = editable && !_busy;
    final theme = Theme.of(context);
    final heading = theme.textTheme.titleSmall;
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        centerTitle: true,
        actions: [
          if (CareNestSession.instance.isCaregiver)
            IconButton(
              tooltip: 'Đăng xuất',
              icon: const Icon(Icons.logout_rounded),
              onPressed: () async {
                await CareNestSession.instance.logout();
                if (!context.mounted) return;
                Navigator.of(
                  context,
                ).pushNamedAndRemoveUntil(AppRoutes.login, (_) => false);
              },
            ),
        ],
        title: DecoratedBox(
          decoration: BoxDecoration(
            color: AppColors.card,
            border: Border.all(color: AppColors.cardBorder),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
            child: Image.asset(
              'assets/images/carenest_logo.png',
              height: 26,
              width: 66,
            ),
          ),
        ),
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text('Hồ sơ Hộ lý', style: theme.textTheme.headlineSmall),
          const Text(
            'Nộp hồ sơ để Manager xét duyệt trước khi nhận việc chăm sóc.',
          ),
          const SizedBox(height: 12),
          if (_busy) const LinearProgressIndicator(),
          if (_message case final message?) Text(message),
          if (profile == null && !_busy)
            OutlinedButton(onPressed: _load, child: const Text('Tải lại')),
          if (profile != null) ...[
            Text(label, style: Theme.of(context).textTheme.titleMedium),
            if (firstSubmission && !widget.fromRegistration)
              OutlinedButton(
                onPressed: _busy
                    ? null
                    : () => Navigator.of(context).pushReplacementNamed(
                        AppRoutes.caregiverRegistrationDocuments,
                        arguments: widget.client,
                      ),
                child: const Text('Hoàn tất hồ sơ'),
              ),
            if (rejectionReason != null)
              Semantics(
                liveRegion: true,
                child: Text(
                  status == 'REJECTED'
                      ? 'Manager đã từ chối hồ sơ. Lý do: $rejectionReason'
                      : 'Lý do từ chối lần trước: $rejectionReason',
                ),
              ),
            const SizedBox(height: 12),
            _section([
              Text('Kỹ năng và kinh nghiệm', style: heading),
              TextField(
                controller: _years,
                keyboardType: TextInputType.number,
                enabled: canEdit,
                decoration: _field('Số năm kinh nghiệm', Icons.work_outline),
              ),
              TextField(
                controller: _skills,
                maxLines: 3,
                enabled: canEdit,
                decoration: _field(
                  'Kỹ năng (mỗi dòng một kỹ năng)',
                  Icons.checklist,
                ),
              ),
              TextField(
                controller: _bio,
                maxLength: 4000,
                maxLines: 2,
                enabled: canEdit,
                decoration: _field(
                  'Giới thiệu (tùy chọn)',
                  Icons.notes,
                ).copyWith(counterText: ''),
              ),
            ]),
            _section([
              Material(
                type: MaterialType.transparency,
                child: Column(
                  children: [
                    Text('Nhóm chuyên môn', style: heading),
                    for (final group in caregiverSpecialtyGroups)
                      CheckboxListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text(group.label),
                        value: _specialtyGroups.contains(group.code),
                        onChanged: canEdit
                            ? (selected) => setState(() {
                                if (selected == true) {
                                  _specialtyGroups.add(group.code);
                                } else {
                                  _specialtyGroups.remove(group.code);
                                }
                              })
                            : null,
                      ),
                  ],
                ),
              ),
            ]),
            _section([
              Text('Khu vực muốn nhận việc (bắt buộc)', style: heading),
              if (_previousWorkArea.isNotEmpty)
                Text('Khu vực đã lưu: $_previousWorkArea'),
              InputDecorator(
                decoration: _field('Tỉnh/thành phố', Icons.location_city),
                child: DropdownButtonHideUnderline(
                  child: DropdownButton<String>(
                    key: const ValueKey('work-area-province'),
                    value: _province,
                    hint: const Text('Chọn tỉnh/thành phố'),
                    isExpanded: true,
                    items: [
                      for (final province in _workAreas.keys)
                        DropdownMenuItem(
                          value: province,
                          child: Text(province),
                        ),
                    ],
                    onChanged: canEdit
                        ? (value) => setState(() {
                            _province = value;
                            _ward = null;
                            _previousWorkArea = '';
                          })
                        : null,
                  ),
                ),
              ),
              InputDecorator(
                decoration: _field('Phường/xã', Icons.location_on_outlined),
                child: DropdownButtonHideUnderline(
                  child: DropdownButton<String>(
                    key: const ValueKey('work-area-ward'),
                    value: _ward,
                    hint: Text(
                      _province == null
                          ? 'Chọn tỉnh/thành phố trước'
                          : 'Chọn phường/xã',
                    ),
                    isExpanded: true,
                    items: [
                      for (final ward
                          in _workAreas[_province] ?? const <String>[])
                        DropdownMenuItem(value: ward, child: Text(ward)),
                    ],
                    onChanged: canEdit && _province != null
                        ? (value) => setState(() => _ward = value)
                        : null,
                  ),
                ),
              ),
            ]),
            _section([
              Text('Giấy tờ xác minh bắt buộc', style: heading),
              const Text(
                'Manager sẽ kiểm tra trước khi kích hoạt quyền nhận việc.',
              ),
              for (final entry in _documents.entries)
                Material(
                  color: AppColors.background,
                  borderRadius: BorderRadius.circular(14),
                  child: ListTile(
                    dense: true,
                    leading: const Icon(
                      Icons.description_outlined,
                      color: AppColors.primary,
                    ),
                    title: Text(entry.value),
                    subtitle: Text(
                      uploaded.contains(entry.key) ? 'Đã tải' : 'Chưa tải',
                    ),
                    trailing: editable
                        ? FilledButton(
                            onPressed: canEdit
                                ? () => _upload(entry.key)
                                : null,
                            child: Text(
                              uploaded.contains(entry.key)
                                  ? 'Thay tệp'
                                  : 'Tải tệp',
                            ),
                          )
                        : null,
                  ),
                ),
            ]),
            if (editable)
              FilledButton(
                onPressed: canEdit ? _submit : null,
                child: Text(
                  status == 'REJECTED' ? 'Nộp lại hồ sơ' : 'Gửi hồ sơ đăng ký',
                ),
              )
            else if (!firstSubmission)
              OutlinedButton(
                onPressed: _busy ? null : _load,
                child: const Text('Cập nhật trạng thái'),
              ),
          ],
        ],
      ),
    );
  }
}
