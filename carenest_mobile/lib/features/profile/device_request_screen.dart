import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình gửi Yêu cầu thiết bị (báo hỏng / lỗi / hỗ trợ kỹ thuật) cho Người giám hộ.
class DeviceRequestScreen extends StatefulWidget {
  const DeviceRequestScreen({
    super.key,
    this.activeElder,
    this.onSubmitOverride,
  });

  final ElderProfileModel? activeElder;
  final Future<void> Function(Map<String, dynamic> payload)? onSubmitOverride;

  @override
  State<DeviceRequestScreen> createState() => _DeviceRequestScreenState();
}

class _DeviceRequestScreenState extends State<DeviceRequestScreen> {
  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();
  final TextEditingController _summaryCtrl = TextEditingController();
  final TextEditingController _descriptionCtrl = TextEditingController();
  late final TextEditingController _phoneCtrl;

  List<ElderProfileModel> _elders = <ElderProfileModel>[];
  String? _selectedElderId;
  String _deviceType = 'CAMERA';
  bool _submitting = false;
  List<Map<String, dynamic>> _myRequests = <Map<String, dynamic>>[];

  static const List<({String code, String label, IconData icon})> _deviceOptions =
      <({String code, String label, IconData icon})>[
    (code: 'CAMERA', label: 'Camera AI', icon: Icons.videocam_outlined),
    (code: 'SMARTWATCH', label: 'Đồng hồ AI', icon: Icons.watch_outlined),
    (code: 'BOTH', label: 'Cả 2 thiết bị', icon: Icons.devices_other_rounded),
    (code: 'OTHER', label: 'Khác', icon: Icons.build_circle_outlined),
  ];

  static const List<String> _quickIssues = <String>[
    'Thiết bị hỏng / không lên nguồn',
    'Mất kết nối mạng / offline',
    'Hình ảnh / âm thanh bị lỗi',
    'Cần kiểm tra hoặc thay mới thiết bị',
  ];

  @override
  void initState() {
    super.initState();
    _phoneCtrl = TextEditingController(
      text: CareNestSession.instance.phone ??
          widget.activeElder?.localEmergencyPhone ??
          '',
    );
    if (widget.activeElder != null && widget.activeElder!.id.isNotEmpty) {
      _elders = <ElderProfileModel>[widget.activeElder!];
      _selectedElderId = widget.activeElder!.id;
    }
    if (widget.onSubmitOverride == null) {
      _loadInitialData();
    }
  }

  @override
  void dispose() {
    _summaryCtrl.dispose();
    _descriptionCtrl.dispose();
    _phoneCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadInitialData() async {
    if (!CareNestSession.instance.isAuthenticated) return;
    try {
      final List<ElderProfileModel> elders =
          await CareNestSession.instance.listElders();
      final List<Map<String, dynamic>> requests =
          await CareNestSession.instance.listDeviceRequests();
      if (!mounted) return;
      setState(() {
        if (elders.isNotEmpty) {
          _elders = elders;
          if (_selectedElderId == null ||
              !elders.any((ElderProfileModel e) => e.id == _selectedElderId)) {
            _selectedElderId = widget.activeElder?.id ?? elders.first.id;
          }
        }
        _myRequests = requests;
      });
    } catch (_) {
      // Ignore transient load error so user can still submit when activeElder exists
    }
  }

  ElderProfileModel? get _selectedElder {
    if (_elders.isEmpty) return widget.activeElder;
    if (_selectedElderId == null) return _elders.first;
    return _elders.firstWhere(
      (ElderProfileModel e) => e.id == _selectedElderId,
      orElse: () => _elders.first,
    );
  }

  Future<void> _submit() async {
    FocusScope.of(context).unfocus();
    if (!(_formKey.currentState?.validate() ?? false)) {
      return;
    }

    final Map<String, dynamic> payload = <String, dynamic>{
      if (_selectedElderId != null && _selectedElderId!.isNotEmpty)
        'elderId': _selectedElderId,
      'deviceType': _deviceType,
      if (_summaryCtrl.text.trim().isNotEmpty)
        'issueSummary': _summaryCtrl.text.trim(),
      'description': _descriptionCtrl.text.trim(),
      if (_phoneCtrl.text.trim().isNotEmpty)
        'contactPhone': _phoneCtrl.text.replaceAll(RegExp(r'\s+'), '').trim(),
    };

    final ScaffoldMessengerState messenger = ScaffoldMessenger.of(context);
    setState(() => _submitting = true);
    try {
      if (widget.onSubmitOverride != null) {
        await widget.onSubmitOverride!(payload);
      } else {
        await CareNestSession.instance.submitDeviceRequest(
          elderId: _selectedElderId,
          deviceType: _deviceType,
          issueSummary: _summaryCtrl.text.trim(),
          description: _descriptionCtrl.text.trim(),
          contactPhone: _phoneCtrl.text.trim(),
        );
      }
      if (!mounted) return;
      _summaryCtrl.clear();
      _descriptionCtrl.clear();
      if (widget.onSubmitOverride == null) {
        await _loadInitialData();
      }
      if (!mounted) return;
      messenger
        ..hideCurrentSnackBar()
        ..showSnackBar(
          const SnackBar(
            content: Text('Đã gửi yêu cầu hỗ trợ thiết bị tới Admin.'),
            behavior: SnackBarBehavior.floating,
          ),
        );
      if (widget.onSubmitOverride == null) {
        Navigator.of(context).pop(true);
      }
    } on ApiException catch (e) {
      if (!mounted) return;
      messenger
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

  String _deviceLabel(String? code) {
    switch (code) {
      case 'CAMERA':
        return 'Camera AI';
      case 'SMARTWATCH':
        return 'Đồng hồ AI';
      case 'BOTH':
        return 'Camera & Đồng hồ';
      default:
        return 'Thiết bị khác';
    }
  }

  @override
  Widget build(BuildContext context) {
    final ElderProfileModel? elder = _selectedElder;

    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.card,
          surfaceTintColor: Colors.transparent,
          title: const Text('Yêu cầu thiết bị', style: AppTextStyles.heading2),
        ),
        body: SafeArea(
          child: SingleChildScrollView(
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
                              'Báo hỏng / sự cố thiết bị',
                              style: AppTextStyles.heading2,
                            ),
                            const SizedBox(height: 4),
                            const Text(
                              'Admin sẽ nhận yêu cầu cùng địa chỉ lắp đặt để kiểm tra và hỗ trợ xử lý kịp thời.',
                              style: AppTextStyles.subtitle,
                            ),
                            const SizedBox(height: 14),
                            if (_elders.length > 1) ...[
                              const AuthFieldLabel('Hồ sơ Người cao tuổi'),
                              const SizedBox(height: 6),
                              DropdownButtonFormField<String>(
                                initialValue: _selectedElderId,
                                isExpanded: true,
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
                                        child: Text(
                                          e.displayName,
                                          overflow: TextOverflow.ellipsis,
                                        ),
                                      ),
                                    )
                                    .toList(),
                                onChanged: (String? v) {
                                  if (v != null) {
                                    setState(() => _selectedElderId = v);
                                  }
                                },
                              ),
                              const SizedBox(height: 12),
                            ],
                            if (elder != null)
                              Container(
                                padding: const EdgeInsets.all(12),
                                decoration: BoxDecoration(
                                  color: AppColors.primaryLight,
                                  borderRadius: BorderRadius.circular(12),
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      'Hồ sơ: ${elder.displayName}',
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.primary,
                                      ),
                                    ),
                                    const SizedBox(height: 2),
                                    Text(
                                      'Địa chỉ: ${elder.homeAddress ?? 'Chưa cập nhật'}',
                                      style: const TextStyle(
                                        fontSize: 13,
                                        color: AppColors.textPrimary,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Thiết bị gặp sự cố'),
                            const SizedBox(height: 8),
                            Wrap(
                              spacing: 8,
                              runSpacing: 8,
                              children: _deviceOptions.map((item) {
                                final bool selected = _deviceType == item.code;
                                return ChoiceChip(
                                  key: ValueKey<String>(
                                    'device-type-${item.code}',
                                  ),
                                  selected: selected,
                                  label: Text(item.label),
                                  avatar: Icon(item.icon, size: 17),
                                  selectedColor: AppColors.mintBadge,
                                  onSelected: (_) =>
                                      setState(() => _deviceType = item.code),
                                );
                              }).toList(),
                            ),
                            const SizedBox(height: 14),
                            const AuthFieldLabel('Tình trạng thường gặp'),
                            const SizedBox(height: 6),
                            Wrap(
                              spacing: 6,
                              runSpacing: 6,
                              children: _quickIssues.map((String issue) {
                                return ActionChip(
                                  label: Text(
                                    issue,
                                    style: const TextStyle(fontSize: 12),
                                  ),
                                  onPressed: () {
                                    setState(() => _summaryCtrl.text = issue);
                                  },
                                );
                              }).toList(),
                            ),
                            const SizedBox(height: 12),
                            const AuthFieldLabel('Tóm tắt vấn đề (tuỳ chọn)'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'device-request-summary-field',
                              ),
                              controller: _summaryCtrl,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: 'VD: Camera phòng khách bị mất kết nối',
                                prefixIcon: Icons.report_problem_outlined,
                              ),
                            ),
                            const SizedBox(height: 12),
                            const AuthFieldLabel('Mô tả chi tiết lỗi / hư hỏng *'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'device-request-description-field',
                              ),
                              controller: _descriptionCtrl,
                              maxLines: 4,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText:
                                    'Mô tả rõ hiện tượng lỗi, đèn báo hoặc thời điểm thiết bị ngừng hoạt động...',
                              ),
                              validator: (String? v) =>
                                  (v == null || v.trim().isEmpty)
                                      ? 'Vui lòng mô tả tình trạng lỗi thiết bị'
                                      : null,
                            ),
                            const SizedBox(height: 12),
                            const AuthFieldLabel('SĐT liên hệ khi Admin hỗ trợ'),
                            const SizedBox(height: 6),
                            TextFormField(
                              key: const ValueKey<String>(
                                'device-request-phone-field',
                              ),
                              controller: _phoneCtrl,
                              keyboardType: TextInputType.phone,
                              style: AppTextStyles.inputText,
                              decoration: buildAuthInputDecoration(
                                context: context,
                                hintText: '0912345678',
                                prefixIcon: Icons.phone_outlined,
                              ),
                            ),
                            const SizedBox(height: 18),
                            AuthPrimaryButton(
                              label: _submitting
                                  ? 'Đang gửi yêu cầu...'
                                  : 'Gửi yêu cầu thiết bị',
                              onPressed: _submitting ? () {} : _submit,
                            ),
                          ],
                        ),
                      ),
                      if (_myRequests.isNotEmpty) ...[
                        const SizedBox(height: 18),
                        const Text(
                          'Yêu cầu đã gửi gần đây',
                          style: AppTextStyles.heading2,
                        ),
                        const SizedBox(height: 8),
                        ..._myRequests.map(
                          (Map<String, dynamic> req) => Container(
                            margin: const EdgeInsets.only(bottom: 10),
                            padding: const EdgeInsets.all(14),
                            decoration: BoxDecoration(
                              color: AppColors.card,
                              borderRadius: BorderRadius.circular(14),
                              border: Border.all(color: AppColors.cardBorder),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  mainAxisAlignment:
                                      MainAxisAlignment.spaceBetween,
                                  children: [
                                    Text(
                                      _deviceLabel(req['deviceType'] as String?),
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.primary,
                                      ),
                                    ),
                                    const Text(
                                      'Đang chờ Admin xử lý',
                                      style: TextStyle(
                                        fontSize: 12,
                                        fontWeight: FontWeight.w600,
                                        color: Color(0xFFD97706),
                                      ),
                                    ),
                                  ],
                                ),
                                if (req['issueSummary'] != null &&
                                    req['issueSummary'].toString().isNotEmpty)
                                  Padding(
                                    padding: const EdgeInsets.only(top: 4),
                                    child: Text(
                                      req['issueSummary'].toString(),
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w600,
                                      ),
                                    ),
                                  ),
                                const SizedBox(height: 4),
                                Text(
                                  (req['description'] ?? '').toString(),
                                  style: AppTextStyles.caption,
                                ),
                              ],
                            ),
                          ),
                        ),
                      ],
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
