import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/emergency/incident_report_screen.dart';

/// Trung tâm Cảnh báo & Báo cáo Sự cố dành riêng cho vai trò Người nhà (Family Member) trên điện thoại.
/// Tập trung theo dõi trạng thái an toàn, tiến trình Staff xử lý, xem Camera trực tiếp và lịch sử sự cố (UC-20).
class EmergencyScreen extends StatefulWidget {
  const EmergencyScreen({
    super.key,
    EmergencyService? emergencyService,
  }) : _emergencyService = emergencyService;

  final EmergencyService? _emergencyService;

  @override
  State<EmergencyScreen> createState() => _EmergencyScreenState();
}

class _EmergencyScreenState extends State<EmergencyScreen> {
  late final EmergencyService _service =
      widget._emergencyService ?? EmergencyService();

  bool _loading = true;
  bool _refreshing = false;
  String? _error;
  String _filter = 'ALL'; // ALL | OPEN | RESOLVED
  DateTime? _lastSyncedAt;

  List<ElderSummary> _elders = <ElderSummary>[];
  ElderSummary? _selectedElder;
  List<EmergencyAlertResult> _incidents = <EmergencyAlertResult>[];
  PendingVerification? _pendingVerification;
  List<EmergencyDispatchSummary> _dispatchLogs = <EmergencyDispatchSummary>[];

  Timer? _pollTimer;

  @override
  void initState() {
    super.initState();
    _loadInitial();
    _pollTimer = Timer.periodic(
      const Duration(seconds: 5),
      (_) => _refreshSilently(),
    );
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    super.dispose();
  }

  Future<void> _loadInitial() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final List<ElderSummary> elders = await _service.fetchMyElders();
      if (!mounted) return;
      if (elders.isEmpty) {
        setState(() {
          _elders = <ElderSummary>[];
          _selectedElder = null;
          _incidents = <EmergencyAlertResult>[];
          _pendingVerification = null;
          _dispatchLogs = <EmergencyDispatchSummary>[];
          _loading = false;
        });
        return;
      }
      final ElderSummary chosen = _selectedElder != null &&
              elders.any((ElderSummary e) => e.id == _selectedElder!.id)
          ? elders.firstWhere((ElderSummary e) => e.id == _selectedElder!.id)
          : elders.first;
      setState(() {
        _elders = elders;
        _selectedElder = chosen;
      });
      await _loadDataForElder(chosen, showSpinner: false);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _error = 'Không tải được dữ liệu cảnh báo từ máy chủ.');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _loadDataForElder(
    ElderSummary elder, {
    required bool showSpinner,
  }) async {
    if (showSpinner && mounted) {
      setState(() {
        _refreshing = true;
        _error = null;
      });
    }
    try {
      final List<EmergencyAlertResult> history =
          await _service.fetchIncidentHistory(elder.id);
      PendingVerification? pending;
      try {
        pending = await _service.fetchPendingVerification(elder.id);
      } catch (_) {}

      final EmergencyAlertResult? activeOpen = _findActiveOpenAlert(history);
      List<EmergencyDispatchSummary> dispatches = <EmergencyDispatchSummary>[];
      if (activeOpen != null) {
        try {
          dispatches = await _service.fetchDispatchLogs(activeOpen.id);
        } catch (_) {}
      }

      if (!mounted) return;
      setState(() {
        _incidents = history;
        _pendingVerification = pending;
        _dispatchLogs = dispatches;
        _lastSyncedAt = DateTime.now();
        _error = null;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      if (showSpinner) setState(() => _error = e.message);
    } catch (_) {
      if (!mounted) return;
      if (showSpinner) {
        setState(() => _error = 'Không cập nhật được trạng thái từ Trạm trực.');
      }
    } finally {
      if (mounted && showSpinner) {
        setState(() => _refreshing = false);
      }
    }
  }

  Future<void> _refreshSilently() async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null || _loading || _refreshing) return;
    await _loadDataForElder(elder, showSpinner: false);
  }

  Future<void> _handleManualRefresh() async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null) {
      await _loadInitial();
      return;
    }
    await _loadDataForElder(elder, showSpinner: true);
  }

  EmergencyAlertResult? _findActiveOpenAlert(List<EmergencyAlertResult> list) {
    for (final EmergencyAlertResult item in list) {
      if (item.alertStatus != 'RESOLVED') return item;
    }
    return null;
  }

  List<EmergencyAlertResult> get _filteredIncidents {
    if (_filter == 'OPEN') {
      return _incidents
          .where((EmergencyAlertResult e) => e.alertStatus != 'RESOLVED')
          .toList();
    }
    if (_filter == 'RESOLVED') {
      return _incidents
          .where((EmergencyAlertResult e) => e.alertStatus == 'RESOLVED')
          .toList();
    }
    return _incidents;
  }

  String _formatDateTime(String? raw) {
    if (raw == null || raw.isEmpty) return '—';
    final String cleaned = raw.replaceFirst('T', ' ').split('.').first;
    final List<String> parts = cleaned.split(' ');
    if (parts.length == 2) {
      final List<String> d = parts[0].split('-');
      final String hm = parts[1].length >= 5 ? parts[1].substring(0, 5) : parts[1];
      if (d.length == 3) {
        return '$hm · ${d[2]}/${d[1]}/${d[0]}';
      }
    }
    return cleaned;
  }

  String _formatSyncClock(DateTime? dt) {
    if (dt == null) return 'Đang đồng bộ...';
    final String hh = dt.hour.toString().padLeft(2, '0');
    final String mm = dt.minute.toString().padLeft(2, '0');
    final String ss = dt.second.toString().padLeft(2, '0');
    return 'Cập nhật lúc $hh:$mm:$ss';
  }

  String _sourceLabel(String source) {
    switch (source) {
      case 'WATCH_SOS':
        return 'Nút SOS Đồng hồ';
      case 'NO_RESPONSE':
        return 'Không phản hồi';
      case 'CAMERA_STROKE':
        return 'Camera AI';
      case 'WATCH_VITAL_VIOLATION':
      case 'VITAL_ABNORMAL':
        return 'Sinh tồn bất thường';
      default:
        return source;
    }
  }

  IconData _sourceIcon(String source) {
    switch (source) {
      case 'WATCH_SOS':
        return Icons.sos_rounded;
      case 'CAMERA_STROKE':
        return Icons.videocam_rounded;
      case 'WATCH_VITAL_VIOLATION':
      case 'VITAL_ABNORMAL':
        return Icons.monitor_heart_rounded;
      case 'NO_RESPONSE':
        return Icons.hearing_disabled_rounded;
      default:
        return Icons.warning_amber_rounded;
    }
  }

  Color _statusColor(EmergencyAlertResult item) {
    if (item.alertStatus == 'RESOLVED' &&
        item.latestActionTaken == 'FALSE_ALARM') {
      return const Color(0xFF64748B);
    }
    if (item.isDangerousOutcome) return AppColors.danger;
    if (item.alertStatus == 'RESOLVED') return AppColors.success;
    if (item.alertStatus == 'NEW') return AppColors.danger;
    return AppColors.warning;
  }

  int _activeStepIndex(EmergencyAlertResult alert) {
    if (alert.isDispatched115 || alert.alertStatus == 'RESOLVED') return 3;
    if (_pendingVerification != null) return 2;
    if (alert.alertStatus == 'PROCESSING' ||
        (alert.acknowledgedByStaffName?.isNotEmpty ?? false)) {
      return 1;
    }
    return 0;
  }

  void _openCamera() {
    final String elderName = _selectedElder?.fullName ?? 'Người cao tuổi';
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CameraScreen(elderName: elderName),
      ),
    );
  }

  /// Mở Bottom Sheet xem báo cáo chi tiết 6 phần của một sự cố (UC-20).
  Future<void> _openDetail(EmergencyAlertResult alert) async {
    await showIncidentDetailSheet(
      context,
      alert: alert,
      service: _service,
      elderId: _selectedElder?.id,
      elderName: _selectedElder?.fullName,
    );
  }

  @override
  Widget build(BuildContext context) {
    final EmergencyAlertResult? activeAlert = _findActiveOpenAlert(_incidents);
    final int resolvedCount = _incidents
        .where((EmergencyAlertResult e) => e.alertStatus == 'RESOLVED')
        .length;
    final int openCount = _incidents.length - resolvedCount;
    final int dispatchedCount =
        _incidents.where((EmergencyAlertResult e) => e.isDispatched115).length;
    final List<EmergencyAlertResult> list = _filteredIncidents;

    return Column(
      children: [
        // 1. Header chuẩn CareNest · Gia đình
        Container(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 13),
          decoration: const BoxDecoration(
            color: AppColors.card,
            border: Border(
              bottom: BorderSide(color: Color(0x66BDC9C6)),
            ),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        const Text(
                          'CareNest · Gia đình',
                          style: TextStyle(
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                            color: AppColors.primary,
                            letterSpacing: 0.25,
                          ),
                        ),
                        if (_elders.length == 1 && _selectedElder != null) ...[
                          const Text(
                            ' · ',
                            style: TextStyle(
                              fontSize: 12,
                              color: AppColors.textSecondary,
                            ),
                          ),
                          Flexible(
                            child: Text(
                              _selectedElder!.fullName,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: const TextStyle(
                                fontSize: 12,
                                fontWeight: FontWeight.w600,
                                color: AppColors.textSecondary,
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                    const SizedBox(height: 2),
                    Row(
                      children: [
                        const Text(
                          'Cảnh báo & Sự cố',
                          style: TextStyle(
                            fontSize: 22,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                            letterSpacing: -0.25,
                          ),
                        ),
                        if (activeAlert != null) ...[
                          const SizedBox(width: 8),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 3,
                            ),
                            decoration: BoxDecoration(
                              color: AppColors.dangerLight,
                              borderRadius: BorderRadius.circular(99),
                            ),
                            child: Text(
                              '$openCount đang mở',
                              style: const TextStyle(
                                fontSize: 11,
                                fontWeight: FontWeight.w700,
                                color: AppColors.danger,
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                  ],
                ),
              ),
              Material(
                color: const Color(0xFFF1F5F4),
                shape: const CircleBorder(),
                child: InkWell(
                  customBorder: const CircleBorder(),
                  onTap: _refreshing ? null : _handleManualRefresh,
                  child: SizedBox(
                    width: 42,
                    height: 42,
                    child: Center(
                      child: _refreshing
                          ? const SizedBox(
                              width: 18,
                              height: 18,
                              child: CircularProgressIndicator(
                                strokeWidth: 2.2,
                                color: AppColors.primary,
                              ),
                            )
                          : const Icon(
                              Icons.refresh_rounded,
                              size: 22,
                              color: AppColors.primary,
                            ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),

        // 2. Nội dung chính
        Expanded(
          child: _loading
              ? const Center(
                  child: CircularProgressIndicator(color: AppColors.primary),
                )
              : _selectedElder == null
                  ? _buildNoElderEmpty()
                  : RefreshIndicator(
                      color: AppColors.primary,
                      onRefresh: _handleManualRefresh,
                      child: ListView(
                        physics: const AlwaysScrollableScrollPhysics(),
                        padding: const EdgeInsets.fromLTRB(16, 14, 16, 24),
                        children: [
                          // Dải chọn Người cao tuổi dạng chip (chỉ hiện khi có >= 2 người)
                          if (_elders.length > 1) ...[
                            SizedBox(
                              height: 38,
                              child: ListView.separated(
                                scrollDirection: Axis.horizontal,
                                itemCount: _elders.length,
                                separatorBuilder: (_, _) =>
                                    const SizedBox(width: 8),
                                itemBuilder: (BuildContext context, int index) {
                                  final ElderSummary elder = _elders[index];
                                  final bool selected =
                                      elder.id == _selectedElder?.id;
                                  return ChoiceChip(
                                    label: Text(elder.fullName),
                                    selected: selected,
                                    selectedColor: AppColors.primary,
                                    backgroundColor: AppColors.card,
                                    side: BorderSide(
                                      color: selected
                                          ? AppColors.primary
                                          : AppColors.cardBorder,
                                    ),
                                    labelStyle: TextStyle(
                                      fontSize: 13,
                                      fontWeight: FontWeight.w600,
                                      color: selected
                                          ? Colors.white
                                          : AppColors.textPrimary,
                                    ),
                                    onSelected: (_) {
                                      if (selected) return;
                                      setState(() => _selectedElder = elder);
                                      _loadDataForElder(
                                        elder,
                                        showSpinner: true,
                                      );
                                    },
                                  );
                                },
                              ),
                            ),
                            const SizedBox(height: 14),
                          ],

                          if (_error != null) ...[
                            Container(
                              padding: const EdgeInsets.all(12),
                              margin: const EdgeInsets.only(bottom: 12),
                              decoration: BoxDecoration(
                                color: AppColors.dangerLight,
                                borderRadius: BorderRadius.circular(14),
                                border: Border.all(
                                  color: const Color(0xFFFCA5A5),
                                ),
                              ),
                              child: Row(
                                children: [
                                  const Icon(
                                    Icons.error_outline_rounded,
                                    color: AppColors.danger,
                                    size: 20,
                                  ),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: Text(
                                      _error!,
                                      style: const TextStyle(
                                        fontSize: 13,
                                        color: AppColors.danger,
                                        fontWeight: FontWeight.w500,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ],

                          // Hero Card trạng thái an toàn hoặc sự cố đang diễn ra
                          if (activeAlert == null)
                            _buildSafeHeroCard(_selectedElder!)
                          else
                            _buildActiveAlertHeroCard(activeAlert),

                          const SizedBox(height: 18),

                          // Tiêu đề khối Báo cáo & Lịch sử sự cố (UC-20)
                          Row(
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              const Text(
                                'Báo cáo & Lịch sử sự cố',
                                style: TextStyle(
                                  fontSize: 17,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                              Text(
                                _formatSyncClock(_lastSyncedAt),
                                style: const TextStyle(
                                  fontSize: 11.5,
                                  color: AppColors.textSecondary,
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 10),

                          // 3 thẻ KPI thống kê nhanh
                          Row(
                            children: [
                              _buildKpiCard(
                                'Tổng sự cố',
                                '${_incidents.length}',
                                AppColors.primary,
                                AppColors.mintBadge,
                              ),
                              const SizedBox(width: 10),
                              _buildKpiCard(
                                'Đã xử lý',
                                '$resolvedCount',
                                AppColors.success,
                                const Color(0xFFDCFCE7),
                              ),
                              const SizedBox(width: 10),
                              _buildKpiCard(
                                'Gọi 115',
                                '$dispatchedCount',
                                AppColors.danger,
                                AppColors.dangerLight,
                              ),
                            ],
                          ),
                          const SizedBox(height: 12),

                          // Bộ lọc Segmented Pill
                          Container(
                            padding: const EdgeInsets.all(4),
                            decoration: BoxDecoration(
                              color: AppColors.card,
                              borderRadius: BorderRadius.circular(14),
                              border: Border.all(color: AppColors.cardBorder),
                            ),
                            child: Row(
                              children: [
                                _buildFilterPill(
                                  'ALL',
                                  'Tất cả (${_incidents.length})',
                                ),
                                _buildFilterPill(
                                  'OPEN',
                                  'Đang xử lý ($openCount)',
                                ),
                                _buildFilterPill(
                                  'RESOLVED',
                                  'Đã đóng ($resolvedCount)',
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(height: 12),

                          // Danh sách thẻ sự cố
                          if (list.isEmpty)
                            Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 20,
                                vertical: 30,
                              ),
                              decoration: BoxDecoration(
                                color: AppColors.card,
                                borderRadius: BorderRadius.circular(20),
                                border: Border.all(color: AppColors.cardBorder),
                              ),
                              child: const Column(
                                children: [
                                  Icon(
                                    Icons.verified_user_outlined,
                                    size: 40,
                                    color: AppColors.primary,
                                  ),
                                  SizedBox(height: 10),
                                  Text(
                                    'Chưa có bản ghi sự cố nào trong mục này.',
                                    textAlign: TextAlign.center,
                                    style: TextStyle(
                                      fontSize: 13.5,
                                      color: AppColors.textSecondary,
                                    ),
                                  ),
                                ],
                              ),
                            )
                          else
                            ...list.map(_buildIncidentCard),
                        ],
                      ),
                    ),
        ),
      ],
    );
  }

  Widget _buildNoElderEmpty() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(
              Icons.family_restroom_rounded,
              size: 48,
              color: AppColors.hint,
            ),
            const SizedBox(height: 10),
            Text(
              _error ?? 'Chưa có hồ sơ người cao tuổi nào gắn với tài khoản.',
              textAlign: TextAlign.center,
              style: const TextStyle(color: AppColors.textSecondary),
            ),
            const SizedBox(height: 14),
            ElevatedButton.icon(
              onPressed: _loadInitial,
              style: ElevatedButton.styleFrom(
                backgroundColor: AppColors.primary,
                foregroundColor: Colors.white,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
              ),
              icon: const Icon(Icons.refresh_rounded, size: 18),
              label: const Text('Thử lại'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildSafeHeroCard(ElderSummary elder) {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: const Color(0xFFECFDF5),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: const Color(0xFF86EFAC), width: 1.2),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 46,
                height: 46,
                decoration: BoxDecoration(
                  color: const Color(0xFFDCFCE7),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: const Icon(
                  Icons.verified_user_rounded,
                  color: AppColors.success,
                  size: 26,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '${elder.fullName} đang an toàn',
                      style: const TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                        color: Color(0xFF14532D),
                      ),
                    ),
                    const SizedBox(height: 2),
                    const Text(
                      'Không có cảnh báo khẩn cấp nào đang mở. Trạm trực Staff đang giám sát bình thường.',
                      style: TextStyle(
                        fontSize: 12.8,
                        color: Color(0xFF166534),
                        height: 1.35,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          SizedBox(
            width: double.infinity,
            height: 42,
            child: OutlinedButton.icon(
              onPressed: _openCamera,
              style: OutlinedButton.styleFrom(
                foregroundColor: AppColors.primary,
                backgroundColor: Colors.white,
                side: const BorderSide(color: Color(0xFF86EFAC)),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
              ),
              icon: const Icon(Icons.videocam_outlined, size: 19),
              label: const Text(
                'Xem Camera trực tiếp',
                style: TextStyle(fontWeight: FontWeight.w700),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildActiveAlertHeroCard(EmergencyAlertResult alert) {
    final bool is115 = alert.isDispatched115;
    final bool isNew = alert.alertStatus == 'NEW';
    final Color accent = is115 || isNew ? AppColors.danger : AppColors.warning;
    final Color bg =
        is115 || isNew ? const Color(0xFFFEF2F2) : const Color(0xFFFFFBEB);
    final Color border =
        is115 || isNew ? const Color(0xFFFCA5A5) : const Color(0xFFFCD34D);
    final int currentStep = _activeStepIndex(alert);
    final String staffText = alert.acknowledgedByStaffName ??
        alert.assignedStaffName ??
        'Đang chờ Staff tiếp nhận';

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: border, width: 1.6),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // Dòng trạng thái & nguồn cảnh báo
          Row(
            children: [
              Container(
                width: 42,
                height: 42,
                decoration: BoxDecoration(
                  color: accent.withValues(alpha: 0.14),
                  borderRadius: BorderRadius.circular(13),
                ),
                child: Icon(_sourceIcon(alert.triggerSource), color: accent),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      alert.statusLabelVi,
                      style: TextStyle(
                        fontSize: 15.5,
                        fontWeight: FontWeight.w800,
                        color: accent,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      '${_sourceLabel(alert.triggerSource)} · ${_formatDateTime(alert.lastTriggeredAt ?? alert.createdAt)}',
                      style: const TextStyle(
                        fontSize: 12.2,
                        color: AppColors.textSecondary,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),

          if (alert.description != null && alert.description!.isNotEmpty)
            Text(
              alert.description!,
              style: const TextStyle(
                fontSize: 13.5,
                color: AppColors.textPrimary,
                height: 1.35,
              ),
            ),

          const SizedBox(height: 8),
          Row(
            children: [
              const Icon(
                Icons.support_agent_rounded,
                size: 16,
                color: AppColors.textSecondary,
              ),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  'Nhân viên trực: $staffText',
                  style: const TextStyle(
                    fontSize: 12.8,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
            ],
          ),

          const SizedBox(height: 12),
          // Thanh tiến trình 4 bước xử lý
          _buildProgressStepper(currentStep, accent),

          // Banner chỉ đọc khi Staff đang hỏi xác minh tới đồng hồ
          if (_pendingVerification != null) ...[
            const SizedBox(height: 12),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(14),
                border: Border.all(color: const Color(0xFFFDE68A)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      const Icon(
                        Icons.record_voice_over_rounded,
                        size: 18,
                        color: Color(0xFFD97706),
                      ),
                      const SizedBox(width: 6),
                      Expanded(
                        child: Text(
                          'Staff${_pendingVerification!.staffName != null ? ' (${_pendingVerification!.staffName})' : ''} đang gửi câu hỏi xác minh tới đồng hồ của bác',
                          style: const TextStyle(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w700,
                            color: Color(0xFF92400E),
                          ),
                        ),
                      ),
                    ],
                  ),
                  if (_pendingVerification!.questions.isNotEmpty) ...[
                    const SizedBox(height: 6),
                    ..._pendingVerification!.questions
                        .asMap()
                        .entries
                        .map(
                          (MapEntry<int, String> e) => Padding(
                            padding: const EdgeInsets.only(bottom: 2),
                            child: Text(
                              '${e.key + 1}. ${e.value}',
                              style: const TextStyle(
                                fontSize: 12.2,
                                color: AppColors.textSecondary,
                              ),
                            ),
                          ),
                        ),
                  ],
                ],
              ),
            ),
          ],

          // Khung thông báo Điều phối Cấp cứu 115 (nếu có)
          if (_dispatchLogs.isNotEmpty) ...[
            const SizedBox(height: 12),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(14),
                border: Border.all(color: const Color(0xFFFCA5A5)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Row(
                    children: [
                      Icon(
                        Icons.local_hospital_rounded,
                        size: 18,
                        color: AppColors.danger,
                      ),
                      SizedBox(width: 6),
                      Text(
                        'Đã điều phối Cấp cứu 115',
                        style: TextStyle(
                          fontSize: 13,
                          fontWeight: FontWeight.w800,
                          color: AppColors.danger,
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  ..._dispatchLogs.take(2).map(
                        (EmergencyDispatchSummary d) => Padding(
                          padding: const EdgeInsets.only(bottom: 4),
                          child: Text(
                            '• ${d.dispatchUnit ?? 'Trung tâm 115'} (${d.dispatchHotline})'
                            '${d.dispatchedAt != null ? ' · ${_formatDateTime(d.dispatchedAt)}' : ''}'
                            '${(d.symptomsNote?.isNotEmpty ?? false) ? '\n  Triệu chứng: ${d.symptomsNote}' : ''}',
                            style: const TextStyle(
                              fontSize: 12.2,
                              color: AppColors.textPrimary,
                              height: 1.35,
                            ),
                          ),
                        ),
                      ),
                ],
              ),
            ),
          ],

          const SizedBox(height: 14),
          // 2 nút hành động nhanh cho Người nhà
          Row(
            children: [
              Expanded(
                child: SizedBox(
                  height: 44,
                  child: ElevatedButton.icon(
                    onPressed: _openCamera,
                    style: ElevatedButton.styleFrom(
                      backgroundColor: AppColors.primary,
                      foregroundColor: Colors.white,
                      elevation: 0,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    icon: const Icon(Icons.videocam_outlined, size: 18),
                    label: const Text(
                      'Xem Camera',
                      style: TextStyle(fontWeight: FontWeight.w700),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: SizedBox(
                  height: 44,
                  child: OutlinedButton.icon(
                    onPressed: () => _openDetail(alert),
                    style: OutlinedButton.styleFrom(
                      foregroundColor: accent,
                      backgroundColor: Colors.white,
                      side: BorderSide(color: border),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    icon: const Icon(Icons.assignment_outlined, size: 18),
                    label: const Text(
                      'Chi tiết xử lý',
                      style: TextStyle(fontWeight: FontWeight.w700),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildProgressStepper(int currentStep, Color activeColor) {
    const List<String> labels = <String>[
      'Phát hiện',
      'Staff nhận',
      'Xác minh',
      '115 / Xong',
    ];
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 10),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.85),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Row(
        children: List<Widget>.generate(labels.length, (int i) {
          final bool reached = i <= currentStep;
          return Expanded(
            child: Column(
              children: [
                Row(
                  children: [
                    if (i > 0)
                      Expanded(
                        child: Container(
                          height: 2.5,
                          color: reached
                              ? activeColor
                              : const Color(0xFFE2E8F0),
                        ),
                      ),
                    Container(
                      width: 20,
                      height: 20,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: reached ? activeColor : const Color(0xFFE2E8F0),
                      ),
                      child: Center(
                        child: reached
                            ? const Icon(
                                Icons.check_rounded,
                                size: 13,
                                color: Colors.white,
                              )
                            : Text(
                                '${i + 1}',
                                style: const TextStyle(
                                  fontSize: 10,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textSecondary,
                                ),
                              ),
                      ),
                    ),
                    if (i < labels.length - 1)
                      Expanded(
                        child: Container(
                          height: 2.5,
                          color: i < currentStep
                              ? activeColor
                              : const Color(0xFFE2E8F0),
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 5),
                Text(
                  labels[i],
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontSize: 10.5,
                    fontWeight: reached ? FontWeight.w700 : FontWeight.w500,
                    color: reached ? activeColor : AppColors.textSecondary,
                  ),
                ),
              ],
            ),
          );
        }),
      ),
    );
  }

  Widget _buildKpiCard(String label, String value, Color fg, Color bg) {
    return Expanded(
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 11),
        decoration: BoxDecoration(
          color: AppColors.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: AppColors.cardBorder),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
              decoration: BoxDecoration(
                color: bg,
                borderRadius: BorderRadius.circular(99),
              ),
              child: Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w600,
                  color: fg,
                ),
              ),
            ),
            const SizedBox(height: 6),
            Text(
              value,
              style: TextStyle(
                fontSize: 20,
                fontWeight: FontWeight.w800,
                color: fg,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildFilterPill(String code, String label) {
    final bool active = _filter == code;
    return Expanded(
      child: GestureDetector(
        onTap: () => setState(() => _filter = code),
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 160),
          padding: const EdgeInsets.symmetric(vertical: 8),
          decoration: BoxDecoration(
            color: active ? AppColors.primary : Colors.transparent,
            borderRadius: BorderRadius.circular(10),
          ),
          child: Text(
            label,
            textAlign: TextAlign.center,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w700,
              color: active ? Colors.white : AppColors.textSecondary,
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildIncidentCard(EmergencyAlertResult item) {
    final Color color = _statusColor(item);
    final String staffName =
        item.acknowledgedByStaffName ?? item.assignedStaffName ?? 'Chưa phân công';

    return Container(
      margin: const EdgeInsets.only(bottom: 10),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: AppColors.cardBorder),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => _openDetail(item),
        child: IntrinsicHeight(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Container(width: 5, color: color),
              Expanded(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(13, 12, 13, 12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Icon(
                            _sourceIcon(item.triggerSource),
                            size: 16,
                            color: color,
                          ),
                          const SizedBox(width: 6),
                          Expanded(
                            child: Text(
                              _sourceLabel(item.triggerSource),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: const TextStyle(
                                fontSize: 14,
                                fontWeight: FontWeight.w700,
                                color: AppColors.textPrimary,
                              ),
                            ),
                          ),
                          const SizedBox(width: 6),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 3,
                            ),
                            decoration: BoxDecoration(
                              color: color.withValues(alpha: 0.12),
                              borderRadius: BorderRadius.circular(99),
                            ),
                            child: Text(
                              item.statusLabelVi,
                              style: TextStyle(
                                fontSize: 11,
                                fontWeight: FontWeight.w700,
                                color: color,
                              ),
                            ),
                          ),
                        ],
                      ),
                      if (item.description != null &&
                          item.description!.isNotEmpty) ...[
                        const SizedBox(height: 6),
                        Text(
                          item.description!,
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(
                            fontSize: 13,
                            color: AppColors.textSecondary,
                            height: 1.35,
                          ),
                        ),
                      ],
                      const SizedBox(height: 8),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          Expanded(
                            child: Text(
                              '${_formatDateTime(item.lastTriggeredAt ?? item.createdAt)} · $staffName',
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: const TextStyle(
                                fontSize: 11.8,
                                color: AppColors.hint,
                              ),
                            ),
                          ),
                          const Row(
                            children: [
                              Text(
                                'Xem báo cáo',
                                style: TextStyle(
                                  fontSize: 12,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.primary,
                                ),
                              ),
                              Icon(
                                Icons.chevron_right_rounded,
                                size: 16,
                                color: AppColors.primary,
                              ),
                            ],
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
