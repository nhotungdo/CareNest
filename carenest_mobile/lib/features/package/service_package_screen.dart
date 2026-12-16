import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/package/qr_payment_screen.dart';
import 'package:carenest_mobile/features/package/service_package_model.dart';
import 'package:carenest_mobile/features/package/service_package_service.dart';

/// Màn hình Gói dịch vụ & Thanh toán trên Trang hồ sơ của Family Member (M1 → M4).
/// Người cao tuổi (ELDER) không có quyền truy cập màn hình này.
class ServicePackageScreen extends StatefulWidget {
  const ServicePackageScreen({
    super.key,
    this.initialElderId,
    this.service,
  });

  final String? initialElderId;
  final ServicePackageService? service;

  @override
  State<ServicePackageScreen> createState() => _ServicePackageScreenState();
}

class _ServicePackageScreenState extends State<ServicePackageScreen> {
  late final ServicePackageService _service;
  List<ElderPackageStatus> _elders = <ElderPackageStatus>[];
  int _selectedElderIdx = 0;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? ServicePackageService();
    _loadData();
  }

  Future<void> _loadData() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final List<ElderPackageStatus> list = await _service.loadElderPackages();
      if (!mounted) return;
      int idx = 0;
      if (widget.initialElderId != null) {
        final int found = list.indexWhere((e) => e.elderId == widget.initialElderId);
        if (found >= 0) idx = found;
      }
      setState(() {
        _elders = list;
        _selectedElderIdx = idx;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = 'Không tải được thông tin gói dịch vụ: $e');
    } finally {
      if (mounted) {
        setState(() => _loading = false);
      }
    }
  }

  ElderPackageStatus? get _activeElder =>
      _elders.isEmpty ? null : _elders[_selectedElderIdx.clamp(0, _elders.length - 1)];

  Future<void> _startCheckout(ServicePackagePlan plan) async {
    final ElderPackageStatus? elder = _activeElder;
    if (elder == null) {
      _showSnack('Vui lòng tạo hồ sơ người cao tuổi trước khi đăng ký gói.');
      return;
    }
    if (elder.hasActiveDevices) {
      _showSnack('${elder.elderName} đã có gói thiết bị đang hoạt động.');
      return;
    }
    final bool? completed = await Navigator.of(context).push<bool>(
      MaterialPageRoute<bool>(
        builder: (_) => _PackageCheckoutFlowScreen(
          plan: plan,
          elder: elder,
          service: _service,
        ),
      ),
    );
    if (completed == true) {
      await _loadData();
    }
  }

  Future<void> _openReturnDeviceDialog(ElderPackageStatus elder) async {
    const ServicePackagePlan trial = ServicePackagePlan.trial3m;
    final int refund = trial.refundBeforeDeduction(monthsUsed: 3);
    final int fee = trial.depreciationFee(monthsUsed: 3);

    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext ctx) => AlertDialog(
        title: const Text('Yêu cầu trả thiết bị & hoàn tiền'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Người sử dụng: ${elder.elderName}'),
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: const Color(0xFFF0FDF4),
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: const Color(0xFF86EFAC)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Hoàn dự kiến (70%): ${formatVnd(refund)}',
                    style: const TextStyle(
                      fontWeight: FontWeight.w800,
                      color: Color(0xFF15803D),
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'Phí khấu hao (30%): ${formatVnd(fee)}',
                    style: const TextStyle(fontSize: 13),
                  ),
                  const SizedBox(height: 4),
                  const Text(
                    'Serial Camera & Smartwatch sẽ được gỡ ghép đôi và trả về kho CareNest.',
                    style: TextStyle(fontSize: 12, color: AppColors.textSecondary),
                  ),
                ],
              ),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: const Color(0xFFC82323)),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Xác nhận trả thiết bị'),
          ),
        ],
      ),
    );

    if (confirmed == true) {
      try {
        await _service.returnDevicesAndCancelPackage(elder.elderId);
        if (!mounted) return;
        _showSnack('Đã thu hồi mã Serial thiết bị về kho & tạo yêu cầu hoàn ${formatVnd(refund)}.');
        await _loadData();
      } catch (e) {
        _showSnack('Không thể hủy gói: $e');
      }
    }
  }

  Future<void> _callManagerHotline() async {
    const ManagerHotlineInfo hotline = ManagerHotlineInfo.defaultHotline;
    final bool opened = await _service.dialPhoneNumber(hotline.phone);
    if (!opened && mounted) {
      await Clipboard.setData(ClipboardData(text: hotline.phone));
      _showSnack('Đã sao chép SĐT Tổng đài Manager: ${hotline.phone}');
    }
  }

  Future<void> _openLongTermCancelDialog(ElderPackageStatus elder) async {
    const ManagerHotlineInfo hotline = ManagerHotlineInfo.defaultHotline;
    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext ctx) => AlertDialog(
        title: const Text('Hủy gói dài hạn & Liên hệ Manager'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Người sử dụng: ${elder.elderName}',
              style: const TextStyle(fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 8),
            const Text(
              'Gói Cơ bản 24 tháng là gói cam kết dài hạn. Để hủy đăng ký, thanh lý hợp đồng và thu hồi thiết bị Camera/Smartwatch, vui lòng liên hệ trực tiếp Tổng đài CareNest (Role Manager):',
              style: TextStyle(fontSize: 13, height: 1.35),
            ),
            const SizedBox(height: 12),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: const Color(0xFFECFDF5),
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: const Color(0xFF6EE7B7)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      const Icon(
                        Icons.support_agent_rounded,
                        size: 20,
                        color: AppColors.primary,
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          hotline.roleLabel,
                          style: const TextStyle(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w800,
                            color: AppColors.primary,
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Text(
                    'Quản lý phụ trách: ${hotline.name}',
                    style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'SĐT Tổng đài Manager: ${hotline.phone}',
                    style: const TextStyle(
                      fontSize: 15,
                      fontWeight: FontWeight.w800,
                      color: Color(0xFF065F46),
                    ),
                  ),
                  const SizedBox(height: 10),
                  Row(
                    children: [
                      Expanded(
                        child: FilledButton.icon(
                          style: FilledButton.styleFrom(
                            backgroundColor: AppColors.primary,
                            padding: const EdgeInsets.symmetric(vertical: 10),
                          ),
                          onPressed: _callManagerHotline,
                          icon: const Icon(Icons.call_rounded, size: 18),
                          label: const Text('Gọi Manager ngay'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      IconButton.outlined(
                        tooltip: 'Sao chép SĐT Manager',
                        onPressed: () async {
                          await Clipboard.setData(
                            ClipboardData(text: hotline.phone),
                          );
                          if (mounted) {
                            _showSnack('Đã sao chép SĐT Manager: ${hotline.phone}');
                          }
                        },
                        icon: const Icon(Icons.copy_rounded, size: 18),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Đóng'),
          ),
          FilledButton(
            style: FilledButton.styleFrom(
              backgroundColor: const Color(0xFFC82323),
            ),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Xác nhận hủy gói'),
          ),
        ],
      ),
    );

    if (confirmed == true) {
      try {
        await _service.returnDevicesAndCancelPackage(elder.elderId);
        if (!mounted) return;
        _showSnack(
          'Đã gửi yêu cầu hủy gói dài hạn & thu hồi Serial về kho. Tổng đài Manager (${hotline.phone}) sẽ liên hệ hoàn tất.',
        );
        await _loadData();
      } catch (e) {
        _showSnack('Không thể hủy gói: $e');
      }
    }
  }

  void _showSnack(String msg) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
  }

  @override
  Widget build(BuildContext context) {
    // T06: Chặn hoàn toàn tài khoản Người cao tuổi (ELDER)
    if (CareNestSession.instance.isSoloElder) {
      return Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(title: const Text('Đăng ký & Thanh toán')),
        body: const Center(
          child: Padding(
            padding: EdgeInsets.all(24),
            child: Text(
              'Mục Đăng ký & Thanh toán chỉ dành cho tài khoản Gia đình (Người thanh toán chính).',
              textAlign: TextAlign.center,
            ),
          ),
        ),
      );
    }

    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        foregroundColor: AppColors.textPrimary,
        elevation: 0,
        title: const Text(
          'Đăng ký & Thanh toán',
          style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700),
        ),
        actions: [
          IconButton(
            onPressed: _loadData,
            icon: const Icon(Icons.refresh_rounded),
          ),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(
                  child: Padding(
                    padding: const EdgeInsets.all(20),
                    child: Text(_error!, textAlign: TextAlign.center),
                  ),
                )
              : RefreshIndicator(
                  onRefresh: _loadData,
                  child: SingleChildScrollView(
                    physics: const AlwaysScrollableScrollPhysics(),
                    padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
                    child: Center(
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 440),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            if (_elders.length > 1) ...[
                              _buildElderSelector(),
                              const SizedBox(height: 14),
                            ],
                            if (_activeElder == null)
                              const Text(
                                'Chưa có hồ sơ người cao tuổi nào. Hãy thêm hồ sơ người cao tuổi trước khi mua gói.',
                                textAlign: TextAlign.center,
                              )
                            else if (_activeElder!.hasActiveDevices)
                              _buildActivePackageView(_activeElder!)
                            else
                              _buildPackageCatalogView(_activeElder!),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
    );
  }

  Widget _buildElderSelector() {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: DropdownButtonHideUnderline(
        child: DropdownButton<int>(
          value: _selectedElderIdx,
          isExpanded: true,
          items: List<DropdownMenuItem<int>>.generate(
            _elders.length,
            (int i) => DropdownMenuItem<int>(
              value: i,
              child: Text('Người thụ hưởng: ${_elders[i].elderName}'),
            ),
          ),
          onChanged: (int? idx) {
            if (idx != null) setState(() => _selectedElderIdx = idx);
          },
        ),
      ),
    );
  }

  /// M1 (khi đã có gói): Hiển thị gói hiện tại + Mã Serial Camera & Smartwatch gắn liền hồ sơ.
  Widget _buildActivePackageView(ElderPackageStatus elder) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(18),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: const Color(0xFF6EE7B7), width: 1.5),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Expanded(
                    child: Text(
                      elder.packageName ?? 'Gói đang hoạt động',
                      style: const TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                        color: AppColors.textPrimary,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Container(
                    padding:
                        const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                    decoration: BoxDecoration(
                      color: const Color(0xFFDCFCE7),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const Text(
                      'ACTIVE',
                      style: TextStyle(
                        fontSize: 11.5,
                        fontWeight: FontWeight.w800,
                        color: Color(0xFF15803D),
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              Text(
                'Người được theo dõi: ${elder.elderName}',
                style: const TextStyle(
                  fontSize: 14,
                  fontWeight: FontWeight.w600,
                  color: AppColors.primary,
                ),
              ),
              Text(
                'ID hồ sơ: ${elder.elderId}',
                style: const TextStyle(
                  fontSize: 11.5,
                  color: AppColors.textSecondary,
                ),
              ),
              const SizedBox(height: 14),
              const Text(
                'Thiết bị đã cấp mã Serial & đồng bộ Staff Camera',
                style: TextStyle(
                  fontSize: 13.5,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 8),
              for (final LinkedDeviceInfo cam in elder.cameras)
                _LinkedDeviceRow(
                  icon: Icons.videocam_rounded,
                  device: cam,
                ),
              if (elder.smartwatch != null)
                _LinkedDeviceRow(
                  icon: Icons.watch_rounded,
                  device: elder.smartwatch!,
                ),
              const SizedBox(height: 12),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: const Color(0xFFF0FDF4),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: const Text(
                  'Mỗi thiết bị có ID & mã Serial riêng gắn trực tiếp vào hồ sơ người cao tuổi. Khi Staff trực Camera xem luồng video sẽ lấy đầy đủ họ tên, địa chỉ, tiền sử bệnh, SĐT khẩn cấp và chỉ số sinh tồn.',
                  style: TextStyle(fontSize: 12, color: Color(0xFF166534)),
                ),
              ),
              const SizedBox(height: 12),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: const Color(0xFFF8FAFC),
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: AppColors.cardBorder),
                ),
                child: Row(
                  children: [
                    const Icon(
                      Icons.support_agent_rounded,
                      color: AppColors.primary,
                      size: 22,
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: const [
                          Text(
                            'Tổng đài CareNest (Role Manager)',
                            style: TextStyle(
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                              color: AppColors.textPrimary,
                            ),
                          ),
                          Text(
                            'Lê Thu Quản Lý · 0903 000 333',
                            style: TextStyle(
                              fontSize: 12.5,
                              fontWeight: FontWeight.w600,
                              color: AppColors.primary,
                            ),
                          ),
                        ],
                      ),
                    ),
                    TextButton.icon(
                      onPressed: _callManagerHotline,
                      icon: const Icon(Icons.call_rounded, size: 16),
                      label: const Text('Gọi'),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 14),
              if (elder.isLongTermPlan)
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton.icon(
                    style: OutlinedButton.styleFrom(
                      foregroundColor: const Color(0xFFC82323),
                      side: const BorderSide(color: Color(0xFFFCA5A5)),
                      padding: const EdgeInsets.symmetric(vertical: 12),
                    ),
                    onPressed: () => _openLongTermCancelDialog(elder),
                    icon: const Icon(Icons.phone_in_talk_rounded, size: 18),
                    label: const Text('Hủy gói dài hạn (Liên hệ Manager)'),
                  ),
                )
              else if (elder.isTrialPlan)
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton.icon(
                    style: OutlinedButton.styleFrom(
                      foregroundColor: const Color(0xFFC82323),
                      side: const BorderSide(color: Color(0xFFFCA5A5)),
                      padding: const EdgeInsets.symmetric(vertical: 12),
                    ),
                    onPressed: () => _openReturnDeviceDialog(elder),
                    icon: const Icon(Icons.assignment_return_rounded, size: 18),
                    label: const Text('Hủy đăng ký & Trả thiết bị (Hoàn 70%)'),
                  ),
                )
              else
                Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    OutlinedButton.icon(
                      style: OutlinedButton.styleFrom(
                        foregroundColor: const Color(0xFFC82323),
                        side: const BorderSide(color: Color(0xFFFCA5A5)),
                        padding: const EdgeInsets.symmetric(vertical: 12),
                      ),
                      onPressed: () => _openReturnDeviceDialog(elder),
                      icon: const Icon(Icons.assignment_return_rounded, size: 18),
                      label: const Text('Hủy gói Dùng thử & Trả thiết bị (Hoàn 70%)'),
                    ),
                    const SizedBox(height: 8),
                    OutlinedButton.icon(
                      style: OutlinedButton.styleFrom(
                        foregroundColor: AppColors.primary,
                        side: const BorderSide(color: AppColors.primary),
                        padding: const EdgeInsets.symmetric(vertical: 12),
                      ),
                      onPressed: () => _openLongTermCancelDialog(elder),
                      icon: const Icon(Icons.phone_in_talk_rounded, size: 18),
                      label: const Text('Hủy gói Dài hạn (Liên hệ Tổng đài Manager)'),
                    ),
                  ],
                ),
            ],
          ),
        ),
      ],
    );
  }

  /// M1 (chưa có gói): Hai thẻ gói Cơ bản & Dùng thử 3 tháng.
  Widget _buildPackageCatalogView(ElderPackageStatus elder) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: const Color(0xFFECFDF5),
            borderRadius: BorderRadius.circular(14),
            border: Border.all(color: const Color(0xFFA7F3D0)),
          ),
          child: Text(
            'Đăng ký gói cho: ${elder.elderName}\nMỗi gói cấp 1 Camera AI + 1 Smartwatch AI có mã Serial riêng gắn liền hồ sơ để Staff trực Camera theo dõi an toàn 24/7.',
            style: const TextStyle(
              fontSize: 13,
              color: Color(0xFF065F46),
              height: 1.35,
            ),
          ),
        ),
        const SizedBox(height: 16),
        for (final ServicePackagePlan plan in ServicePackagePlan.all) ...[
          _PackagePlanCard(
            plan: plan,
            onSelect: () => _startCheckout(plan),
          ),
          const SizedBox(height: 14),
        ],
      ],
    );
  }
}

class _PackagePlanCard extends StatelessWidget {
  const _PackagePlanCard({
    required this.plan,
    required this.onSelect,
  });

  final ServicePackagePlan plan;
  final VoidCallback onSelect;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(
          color: plan.isTrial ? AppColors.primary : AppColors.cardBorder,
          width: plan.isTrial ? 1.8 : 1,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Expanded(
                child: Text(
                  plan.name,
                  style: const TextStyle(
                    fontSize: 17,
                    fontWeight: FontWeight.w800,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                decoration: BoxDecoration(
                  color: plan.isTrial
                      ? AppColors.mintBadge
                      : const Color(0xFFFEF3C7),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Text(
                  plan.badge,
                  style: TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                    color: plan.isTrial
                        ? AppColors.primary
                        : const Color(0xFF92400E),
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Row(
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              Text(
                formatVnd(plan.initialPayment),
                style: const TextStyle(
                  fontSize: 24,
                  fontWeight: FontWeight.w800,
                  color: AppColors.primary,
                ),
              ),
              const SizedBox(width: 6),
              Flexible(
                child: Text(
                  plan.isTrial ? 'thanh toán lần đầu (0đ/tháng × 3)' : 'lần đầu (gồm tháng 1)',
                  style: const TextStyle(
                    fontSize: 12,
                    color: AppColors.textSecondary,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(
            plan.summary,
            style: const TextStyle(
              fontSize: 13,
              color: AppColors.textSecondary,
              height: 1.35,
            ),
          ),
          const SizedBox(height: 10),
          for (final String line in plan.highlights)
            Padding(
              padding: const EdgeInsets.only(bottom: 4),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Icon(Icons.check_circle_rounded,
                      size: 16, color: AppColors.primary),
                  const SizedBox(width: 6),
                  Expanded(
                    child: Text(
                      line,
                      style: const TextStyle(
                        fontSize: 12.5,
                        color: AppColors.textPrimary,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          const SizedBox(height: 12),
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.primary,
                padding: const EdgeInsets.symmetric(vertical: 13),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
              ),
              onPressed: onSelect,
              child: const Text(
                'Xem báo giá & Đăng ký',
                style: TextStyle(fontSize: 14.5, fontWeight: FontWeight.w700),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _LinkedDeviceRow extends StatelessWidget {
  const _LinkedDeviceRow({required this.icon, required this.device});

  final IconData icon;
  final LinkedDeviceInfo device;

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(bottom: 8),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: const Color(0xFFF6FAF9),
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Row(
        children: [
          Icon(icon, color: AppColors.primary, size: 22),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  device.roomName != null
                      ? '${device.label} · ${device.roomName}'
                      : device.label,
                  style: const TextStyle(
                    fontSize: 13.5,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textPrimary,
                  ),
                ),
                Text(
                  'Serial: ${device.serialNumber}',
                  style: const TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                    color: AppColors.primary,
                  ),
                ),
                Text(
                  'ID: ${device.id}',
                  style: const TextStyle(
                    fontSize: 11,
                    color: AppColors.textSecondary,
                  ),
                ),
              ],
            ),
          ),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
            decoration: BoxDecoration(
              color: const Color(0xFFDCFCE7),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Text(
              device.status,
              style: const TextStyle(
                fontSize: 11,
                fontWeight: FontWeight.w700,
                color: Color(0xFF15803D),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Luồng M2 (Báo giá & Điều khoản) → M3 (Thông tin lắp đặt) → M4 (Xác nhận đơn) → Thanh toán QR.
class _PackageCheckoutFlowScreen extends StatefulWidget {
  const _PackageCheckoutFlowScreen({
    required this.plan,
    required this.elder,
    required this.service,
  });

  final ServicePackagePlan plan;
  final ElderPackageStatus elder;
  final ServicePackageService service;

  @override
  State<_PackageCheckoutFlowScreen> createState() =>
      _PackageCheckoutFlowScreenState();
}

class _PackageCheckoutFlowScreenState
    extends State<_PackageCheckoutFlowScreen> {
  late final TextEditingController _addressCtrl;
  late final TextEditingController _phoneCtrl;
  final TextEditingController _roomCtrl =
      TextEditingController(text: 'Phòng khách');
  final TextEditingController _noteCtrl = TextEditingController();

  bool _agreedTerms = false;
  late DateTime _preferredDate;
  String _preferredSlot = 'Sáng';
  bool _openingPayment = false;
  ServiceOrderDraft? _createdDraft;

  @override
  void initState() {
    super.initState();
    _addressCtrl = TextEditingController(
      text: widget.elder.homeAddress.isNotEmpty
          ? widget.elder.homeAddress
          : 'Số 12 Nguyễn Trãi, Thanh Xuân, Hà Nội',
    );
    _phoneCtrl = TextEditingController(
      text: widget.elder.contactPhone.isNotEmpty
          ? widget.elder.contactPhone
          : (CareNestSession.instance.phone ?? '0912345678'),
    );
    // Quy tắc M3: ngày mong muốn cách hôm nay ít nhất 2 ngày
    _preferredDate = DateTime.now().add(const Duration(days: 2));
  }

  @override
  void dispose() {
    _addressCtrl.dispose();
    _phoneCtrl.dispose();
    _roomCtrl.dispose();
    _noteCtrl.dispose();
    super.dispose();
  }

  Future<void> _pickDate() async {
    final DateTime minDate = DateTime.now().add(const Duration(days: 2));
    final DateTime? picked = await showDatePicker(
      context: context,
      initialDate: _preferredDate.isBefore(minDate) ? minDate : _preferredDate,
      firstDate: minDate,
      lastDate: DateTime.now().add(const Duration(days: 60)),
    );
    if (picked != null) {
      setState(() => _preferredDate = picked);
    }
  }

  Future<void> _proceedToQrPayment() async {
    if (_openingPayment) return;
    if (!_agreedTerms) {
      _showSnack('Vui lòng tích đồng ý Điều khoản dịch vụ & chính sách khấu hao.');
      return;
    }
    if (_addressCtrl.text.trim().isEmpty) {
      _showSnack('Vui lòng nhập địa chỉ lắp đặt.');
      return;
    }
    final String phone = _phoneCtrl.text.trim();
    if (!RegExp(r'^0\d{9,10}$').hasMatch(phone)) {
      _showSnack('Số điện thoại liên hệ không hợp lệ (gồm 10–11 chữ số, bắt đầu bằng 0).');
      return;
    }

    setState(() => _openingPayment = true);
    try {
      // Idempotency: bấm 2 lần vẫn dùng đúng 1 đơn đã tạo (T03)
      final DateTime now = DateTime.now();
      _createdDraft ??= ServiceOrderDraft(
        orderNo: 'CN-${100000 + Random().nextInt(899999)}',
        idempotencyKey:
            '${widget.elder.elderId}-${widget.plan.codeName}-${now.millisecondsSinceEpoch}',
        plan: widget.plan,
        elderId: widget.elder.elderId,
        elderName: widget.elder.elderName,
        installAddress: _addressCtrl.text.trim(),
        contactPhone: phone,
        preferredDate: _preferredDate,
        preferredSlot: _preferredSlot,
        roomName: _roomCtrl.text.trim().isEmpty
            ? 'Phòng khách'
            : _roomCtrl.text.trim(),
        installNote: _noteCtrl.text.trim(),
        termsVersion: 'v1.0',
        consentedAt: now,
        expiresAt: now.add(const Duration(hours: 24)),
      );

      final bool? paid = await Navigator.of(context).push<bool>(
        MaterialPageRoute<bool>(
          builder: (_) => QrPaymentScreen(
            draft: _createdDraft!,
            service: widget.service,
          ),
        ),
      );
      if (paid == true && mounted) {
        Navigator.of(context).pop(true);
      }
    } finally {
      if (mounted) {
        setState(() => _openingPayment = false);
      }
    }
  }

  void _showSnack(String msg) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
  }

  @override
  Widget build(BuildContext context) {
    final ServicePackagePlan plan = widget.plan;
    final String dateStr =
        '${_preferredDate.day.toString().padLeft(2, '0')}/${_preferredDate.month.toString().padLeft(2, '0')}/${_preferredDate.year}';

    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        foregroundColor: AppColors.textPrimary,
        elevation: 0,
        title: Text(
          'Đăng ký ${plan.name}',
          style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w700),
        ),
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 440),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                // M2: Báo giá & Khung nổi cho gói Dùng thử
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: AppColors.card,
                    borderRadius: BorderRadius.circular(18),
                    border: Border.all(color: AppColors.cardBorder),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        '1. Báo giá & Chính sách thiết bị',
                        style: TextStyle(
                          fontSize: 15,
                          fontWeight: FontWeight.w800,
                          color: AppColors.textPrimary,
                        ),
                      ),
                      const SizedBox(height: 10),
                      _PriceLine(
                        label: 'Tiền thiết bị (Smartwatch + Camera, lắp đặt miễn phí)',
                        value: formatVnd(plan.devicePrice),
                      ),
                      _PriceLine(
                        label: plan.isTrial
                            ? 'Phí dịch vụ 3 tháng dùng thử'
                            : 'Phí dịch vụ tháng đầu',
                        value: plan.isTrial ? '0đ' : formatVnd(plan.monthlyFee),
                      ),
                      const Divider(height: 18),
                      _PriceLine(
                        label: 'Thanh toán ngay',
                        value: formatVnd(plan.initialPayment),
                        bold: true,
                      ),
                      if (plan.isTrial) ...[
                        const SizedBox(height: 10),
                        Container(
                          padding: const EdgeInsets.all(12),
                          decoration: BoxDecoration(
                            color: const Color(0xFFFFFBEB),
                            borderRadius: BorderRadius.circular(12),
                            border: Border.all(color: const Color(0xFFFCD34D)),
                          ),
                          child: const Text(
                            'Trả 6.000.000đ. Sau 3 tháng gia hạn, hoặc trả thiết bị nhận lại 4.200.000đ (70%); phí khấu hao 1.800.000đ (30%).',
                            style: TextStyle(
                              fontSize: 13.5,
                              fontWeight: FontWeight.w700,
                              color: Color(0xFF92400E),
                              height: 1.35,
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 14),

                // M3: Thông tin người cao tuổi & lắp đặt
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: AppColors.card,
                    borderRadius: BorderRadius.circular(18),
                    border: Border.all(color: AppColors.cardBorder),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        '2. Thông tin người thụ hưởng & lắp đặt',
                        style: TextStyle(
                          fontSize: 15,
                          fontWeight: FontWeight.w800,
                          color: AppColors.textPrimary,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Text(
                        'Người cao tuổi: ${widget.elder.elderName}',
                        style: const TextStyle(
                          fontSize: 14,
                          fontWeight: FontWeight.w700,
                          color: AppColors.primary,
                        ),
                      ),
                      const SizedBox(height: 10),
                      TextField(
                        controller: _addressCtrl,
                        decoration: const InputDecoration(
                          labelText: 'Địa chỉ lắp đặt',
                          border: OutlineInputBorder(),
                          isDense: true,
                        ),
                      ),
                      const SizedBox(height: 10),
                      TextField(
                        controller: _phoneCtrl,
                        keyboardType: TextInputType.phone,
                        decoration: const InputDecoration(
                          labelText: 'Số điện thoại liên hệ lắp đặt',
                          border: OutlineInputBorder(),
                          isDense: true,
                        ),
                      ),
                      const SizedBox(height: 10),
                      TextField(
                        controller: _roomCtrl,
                        decoration: const InputDecoration(
                          labelText: 'Vị trí lắp Camera (VD: Phòng khách, Phòng ngủ)',
                          border: OutlineInputBorder(),
                          isDense: true,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          Expanded(
                            child: OutlinedButton.icon(
                              onPressed: _pickDate,
                              icon: const Icon(Icons.calendar_today_rounded,
                                  size: 16),
                              label: Text('Ngày lắp: $dateStr'),
                            ),
                          ),
                          const SizedBox(width: 8),
                          ChoiceChip(
                            label: const Text('Sáng'),
                            selected: _preferredSlot == 'Sáng',
                            onSelected: (_) =>
                                setState(() => _preferredSlot = 'Sáng'),
                          ),
                          const SizedBox(width: 6),
                          ChoiceChip(
                            label: const Text('Chiều'),
                            selected: _preferredSlot == 'Chiều',
                            onSelected: (_) =>
                                setState(() => _preferredSlot = 'Chiều'),
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      TextField(
                        controller: _noteCtrl,
                        decoration: const InputDecoration(
                          labelText: 'Ghi chú (tầng, hướng dẫn vào nhà...)',
                          border: OutlineInputBorder(),
                          isDense: true,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),

                // Điều khoản bắt buộc (M2)
                CheckboxListTile(
                  value: _agreedTerms,
                  onChanged: (bool? v) =>
                      setState(() => _agreedTerms = v ?? false),
                  contentPadding: EdgeInsets.zero,
                  controlAffinity: ListTileControlAffinity.leading,
                  title: const Text(
                    'Tôi đồng ý với Điều khoản dịch vụ CareNest v1.0, chính sách khấu hao thiết bị và gắn mã Serial thiết bị với hồ sơ người cao tuổi.',
                    style: TextStyle(fontSize: 12.5),
                  ),
                ),
                const SizedBox(height: 8),

                // M4: Nút tiếp tục thanh toán
                FilledButton.icon(
                  style: FilledButton.styleFrom(
                    backgroundColor: AppColors.primary,
                    padding: const EdgeInsets.symmetric(vertical: 15),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                    ),
                  ),
                  onPressed: _openingPayment ? null : _proceedToQrPayment,
                  icon: const Icon(Icons.qr_code_rounded),
                  label: Text(
                    'Tiếp tục thanh toán · ${formatVnd(plan.initialPayment)}',
                    style: const TextStyle(
                      fontSize: 15,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _PriceLine extends StatelessWidget {
  const _PriceLine({
    required this.label,
    required this.value,
    this.bold = false,
  });

  final String label;
  final String value;
  final bool bold;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        children: [
          Expanded(
            child: Text(
              label,
              style: TextStyle(
                fontSize: bold ? 14 : 13,
                fontWeight: bold ? FontWeight.w700 : FontWeight.w500,
                color: bold ? AppColors.textPrimary : AppColors.textSecondary,
              ),
            ),
          ),
          const SizedBox(width: 8),
          Text(
            value,
            style: TextStyle(
              fontSize: bold ? 17 : 13.5,
              fontWeight: bold ? FontWeight.w800 : FontWeight.w600,
              color: bold ? AppColors.primary : AppColors.textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}
