import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';

/// Mở BottomSheet xem chi tiết báo cáo & timeline xử lý của 1 sự cố (dùng chung cho EmergencyScreen & IncidentReportScreen).
Future<void> showIncidentDetailSheet(
  BuildContext context, {
  required EmergencyAlertResult alert,
  required EmergencyService service,
}) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    backgroundColor: AppColors.card,
    shape: const RoundedRectangleBorder(
      borderRadius: BorderRadius.vertical(top: Radius.circular(22)),
    ),
    builder: (BuildContext ctx) => _IncidentDetailSheet(
      alertId: alert.id,
      initialAlert: alert,
      service: service,
    ),
  );
}

/// UC-20: Màn hình Báo cáo & Lịch sử xử lý sự cố chuẩn thiết kế CareNest Mobile.
class IncidentReportScreen extends StatefulWidget {
  const IncidentReportScreen({
    super.key,
    required this.elder,
    EmergencyService? emergencyService,
  }) : _emergencyService = emergencyService;

  final ElderSummary elder;
  final EmergencyService? _emergencyService;

  @override
  State<IncidentReportScreen> createState() => _IncidentReportScreenState();
}

class _IncidentReportScreenState extends State<IncidentReportScreen> {
  late final EmergencyService _service =
      widget._emergencyService ?? EmergencyService();

  bool _loading = true;
  String? _error;
  String _filter = 'ALL'; // ALL | OPEN | RESOLVED
  List<EmergencyAlertResult> _incidents = <EmergencyAlertResult>[];

  @override
  void initState() {
    super.initState();
    _loadHistory();
  }

  Future<void> _loadHistory() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final List<EmergencyAlertResult> items =
          await _service.fetchIncidentHistory(widget.elder.id);
      if (!mounted) return;
      setState(() => _incidents = items);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _error = 'Không tải được báo cáo lịch sử sự cố từ máy chủ.');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  List<EmergencyAlertResult> get _filtered {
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

  Future<void> _openDetail(EmergencyAlertResult item) async {
    await showIncidentDetailSheet(
      context,
      alert: item,
      service: _service,
    );
  }

  String _formatDateTime(String? raw) {
    if (raw == null || raw.isEmpty) return '—';
    return raw.replaceFirst('T', ' ').split('.').first;
  }

  String _sourceLabel(String source) {
    switch (source) {
      case 'WATCH_SOS':
        return 'Nút SOS Đồng hồ';
      case 'NO_RESPONSE':
        return 'Không phản hồi';
      case 'CAMERA_STROKE':
        return 'Camera AI';
      case 'VITAL_ABNORMAL':
        return 'Sinh tồn bất thường';
      default:
        return source;
    }
  }

  Color _statusColor(EmergencyAlertResult item) {
    if (item.alertStatus == 'RESOLVED' && item.latestActionTaken == 'FALSE_ALARM') {
      return const Color(0xFF64748B);
    }
    if (item.isDispatched115) return AppColors.danger;
    if (item.alertStatus == 'RESOLVED') return AppColors.success;
    return AppColors.warning;
  }

  @override
  Widget build(BuildContext context) {
    final List<EmergencyAlertResult> list = _filtered;
    final int resolvedCount =
        _incidents.where((EmergencyAlertResult e) => e.alertStatus == 'RESOLVED').length;
    final int dispatchedCount =
        _incidents.where((EmergencyAlertResult e) => e.isDispatched115).length;

    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        surfaceTintColor: Colors.transparent,
        elevation: 0,
        bottom: const PreferredSize(
          preferredSize: Size.fromHeight(1),
          child: Divider(height: 1, color: AppColors.cardBorder),
        ),
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Báo cáo sự cố', style: AppTextStyles.heading2),
            Text(
              widget.elder.fullName,
              style: const TextStyle(fontSize: 12, color: AppColors.textSecondary),
            ),
          ],
        ),
        actions: [
          IconButton(
            onPressed: _loadHistory,
            icon: const Icon(Icons.refresh_rounded, color: AppColors.primary),
            tooltip: 'Tải lại lịch sử',
          ),
        ],
      ),
      body: Column(
        children: [
          // Dải thống kê nhanh đầu trang
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 14, 16, 8),
            child: Row(
              children: [
                _buildStatCard('Tổng sự cố', '${_incidents.length}', AppColors.primary, AppColors.primaryLight),
                const SizedBox(width: 10),
                _buildStatCard('Đã xử lý', '$resolvedCount', AppColors.success, const Color(0xFFDCFCE7)),
                const SizedBox(width: 10),
                _buildStatCard('Gọi 115', '$dispatchedCount', AppColors.danger, AppColors.dangerLight),
              ],
            ),
          ),

          // Bộ lọc Segmented Pill
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 8),
            child: Container(
              padding: const EdgeInsets.all(4),
              decoration: BoxDecoration(
                color: AppColors.card,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: AppColors.cardBorder),
              ),
              child: Row(
                children: [
                  _buildFilterPill('ALL', 'Tất cả (${_incidents.length})'),
                  _buildFilterPill(
                    'OPEN',
                    'Đang xử lý (${_incidents.length - resolvedCount})',
                  ),
                  _buildFilterPill('RESOLVED', 'Đã đóng ($resolvedCount)'),
                ],
              ),
            ),
          ),

          Expanded(
            child: _loading
                ? const Center(child: CircularProgressIndicator(color: AppColors.primary))
                : _error != null
                    ? Center(
                        child: Padding(
                          padding: const EdgeInsets.all(24),
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              const Icon(Icons.cloud_off_rounded, size: 42, color: AppColors.hint),
                              const SizedBox(height: 8),
                              Text(_error!, textAlign: TextAlign.center),
                              const SizedBox(height: 12),
                              ElevatedButton(
                                style: ElevatedButton.styleFrom(
                                  backgroundColor: AppColors.primary,
                                  foregroundColor: Colors.white,
                                ),
                                onPressed: _loadHistory,
                                child: const Text('Thử lại'),
                              ),
                            ],
                          ),
                        ),
                      )
                    : list.isEmpty
                        ? const Center(
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(Icons.verified_user_outlined, size: 48, color: AppColors.primary),
                                SizedBox(height: 10),
                                Text(
                                  'Chưa có bản ghi sự cố nào trong mục này.',
                                  style: TextStyle(color: AppColors.textSecondary),
                                ),
                              ],
                            ),
                          )
                        : RefreshIndicator(
                            color: AppColors.primary,
                            onRefresh: _loadHistory,
                            child: ListView.separated(
                              padding: const EdgeInsets.fromLTRB(16, 6, 16, 20),
                              itemCount: list.length,
                              separatorBuilder: (_, _) => const SizedBox(height: 10),
                              itemBuilder: (BuildContext context, int index) {
                                final EmergencyAlertResult item = list[index];
                                final Color color = _statusColor(item);
                                return Container(
                                  decoration: BoxDecoration(
                                    color: AppColors.card,
                                    borderRadius: BorderRadius.circular(14),
                                    border: Border.all(color: AppColors.cardBorder),
                                  ),
                                  clipBehavior: Clip.antiAlias,
                                  child: InkWell(
                                    onTap: () => _openDetail(item),
                                    child: IntrinsicHeight(
                                      child: Row(
                                        crossAxisAlignment: CrossAxisAlignment.stretch,
                                        children: [
                                          Container(width: 4.5, color: color),
                                          Expanded(
                                            child: Padding(
                                              padding: const EdgeInsets.all(14),
                                              child: Column(
                                                crossAxisAlignment: CrossAxisAlignment.start,
                                                children: [
                                                  Row(
                                                    children: [
                                                      Icon(
                                                        item.isDispatched115
                                                            ? Icons.local_hospital_rounded
                                                            : item.alertStatus == 'RESOLVED'
                                                                ? Icons.check_circle_rounded
                                                                : Icons.warning_amber_rounded,
                                                        color: color,
                                                        size: 18,
                                                      ),
                                                      const SizedBox(width: 6),
                                                      Expanded(
                                                        child: Text(
                                                          item.statusLabelVi,
                                                          style: TextStyle(
                                                            fontWeight: FontWeight.w700,
                                                            color: color,
                                                            fontSize: 14,
                                                          ),
                                                        ),
                                                      ),
                                                      Container(
                                                        padding: const EdgeInsets.symmetric(
                                                          horizontal: 8,
                                                          vertical: 3,
                                                        ),
                                                        decoration: BoxDecoration(
                                                          color: AppColors.primaryLight,
                                                          borderRadius: BorderRadius.circular(99),
                                                        ),
                                                        child: Text(
                                                          _sourceLabel(item.triggerSource),
                                                          style: const TextStyle(
                                                            fontSize: 11,
                                                            fontWeight: FontWeight.w600,
                                                            color: AppColors.primary,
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
                                                        color: AppColors.textPrimary,
                                                      ),
                                                    ),
                                                  ],
                                                  const SizedBox(height: 10),
                                                  Row(
                                                    mainAxisAlignment:
                                                        MainAxisAlignment.spaceBetween,
                                                    children: [
                                                      Row(
                                                        children: [
                                                          const Icon(
                                                            Icons.schedule_rounded,
                                                            size: 14,
                                                            color: AppColors.hint,
                                                          ),
                                                          const SizedBox(width: 4),
                                                          Text(
                                                            _formatDateTime(
                                                              item.lastTriggeredAt ?? item.createdAt,
                                                            ),
                                                            style: const TextStyle(
                                                              fontSize: 12,
                                                              color: AppColors.textSecondary,
                                                            ),
                                                          ),
                                                        ],
                                                      ),
                                                      const Row(
                                                        children: [
                                                          Text(
                                                            'Xem báo cáo',
                                                            style: TextStyle(
                                                              fontSize: 12.5,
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
                              },
                            ),
                          ),
          ),
        ],
      ),
    );
  }

  Widget _buildStatCard(String label, String value, Color fg, Color bg) {
    return Expanded(
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 10),
        decoration: BoxDecoration(
          color: AppColors.card,
          borderRadius: BorderRadius.circular(12),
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
                style: TextStyle(fontSize: 11, fontWeight: FontWeight.w600, color: fg),
              ),
            ),
            const SizedBox(height: 6),
            Text(
              value,
              style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800, color: fg),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildFilterPill(String key, String label) {
    final bool selected = _filter == key;
    return Expanded(
      child: GestureDetector(
        onTap: () => setState(() => _filter = key),
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 160),
          padding: const EdgeInsets.symmetric(vertical: 8),
          decoration: BoxDecoration(
            color: selected ? AppColors.primary : Colors.transparent,
            borderRadius: BorderRadius.circular(9),
          ),
          alignment: Alignment.center,
          child: Text(
            label,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w700,
              color: selected ? Colors.white : AppColors.textSecondary,
            ),
          ),
        ),
      ),
    );
  }
}

class _IncidentDetailSheet extends StatefulWidget {
  const _IncidentDetailSheet({
    required this.alertId,
    required this.initialAlert,
    required this.service,
  });

  final String alertId;
  final EmergencyAlertResult initialAlert;
  final EmergencyService service;

  @override
  State<_IncidentDetailSheet> createState() => _IncidentDetailSheetState();
}

class _IncidentDetailSheetState extends State<_IncidentDetailSheet> {
  IncidentReportDetail? _detail;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final IncidentReportDetail d =
          await widget.service.fetchIncidentDetail(widget.alertId);
      if (!mounted) return;
      setState(() => _detail = d);
    } catch (_) {
      if (!mounted) return;
      setState(() => _error = 'Không tải được chi tiết báo cáo sự cố.');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final EmergencyAlertResult alert = _detail?.alert ?? widget.initialAlert;
    return DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.74,
      minChildSize: 0.45,
      maxChildSize: 0.92,
      builder: (BuildContext context, ScrollController scrollController) {
        return SingleChildScrollView(
          controller: scrollController,
          padding: const EdgeInsets.fromLTRB(20, 14, 20, 28),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Center(
                child: Container(
                  width: 42,
                  height: 4,
                  margin: const EdgeInsets.only(bottom: 16),
                  decoration: BoxDecoration(
                    color: AppColors.inputBorder,
                    borderRadius: BorderRadius.circular(99),
                  ),
                ),
              ),
              Row(
                children: [
                  Container(
                    width: 40,
                    height: 40,
                    decoration: BoxDecoration(
                      color: alert.isDispatched115
                          ? AppColors.dangerLight
                          : AppColors.primaryLight,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Icon(
                      alert.isDispatched115
                          ? Icons.local_hospital_rounded
                          : Icons.assignment_turned_in_rounded,
                      color: alert.isDispatched115 ? AppColors.danger : AppColors.primary,
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('Báo cáo chi tiết sự cố', style: AppTextStyles.heading2),
                        Text(
                          '${alert.statusLabelVi} · ×${alert.occurrenceCount} lần kích hoạt',
                          style: TextStyle(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w700,
                            color: alert.isDispatched115
                                ? AppColors.danger
                                : AppColors.primary,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              if (alert.description != null && alert.description!.isNotEmpty) ...[
                const SizedBox(height: 12),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: AppColors.background,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: AppColors.cardBorder),
                  ),
                  child: Text(alert.description!, style: const TextStyle(fontSize: 13.5)),
                ),
              ],
              const SizedBox(height: 18),
              if (_loading)
                const Center(
                  child: Padding(
                    padding: EdgeInsets.all(24),
                    child: CircularProgressIndicator(color: AppColors.primary),
                  ),
                )
              else if (_error != null)
                Text(_error!, style: const TextStyle(color: AppColors.danger))
              else ...[
                if (_detail!.dispatchLogs.isNotEmpty) ...[
                  const Text(
                    'Nhật ký Điều phối Cấp cứu 115',
                    style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14.5),
                  ),
                  const SizedBox(height: 8),
                  ..._detail!.dispatchLogs.map(
                    (EmergencyDispatchSummary log) => Container(
                      width: double.infinity,
                      margin: const EdgeInsets.only(bottom: 10),
                      padding: const EdgeInsets.all(13),
                      decoration: BoxDecoration(
                        color: AppColors.dangerLight.withValues(alpha: 0.55),
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: AppColors.danger.withValues(alpha: 0.45)),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Hotline ${log.dispatchHotline} · ${log.dispatchUnit ?? 'Trung tâm Cấp cứu 115'}',
                            style: const TextStyle(
                              fontWeight: FontWeight.w800,
                              color: AppColors.danger,
                            ),
                          ),
                          const SizedBox(height: 4),
                          if (log.elderAddressSnapshot != null)
                            Text('Địa chỉ: ${log.elderAddressSnapshot}'),
                          if (log.symptomsNote != null && log.symptomsNote!.isNotEmpty)
                            Text('Triệu chứng: ${log.symptomsNote}'),
                          if (log.staffName != null)
                            Text('Staff điều phối: ${log.staffName}'),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 10),
                ],
                const Text(
                  'Tiến trình xử lý của Nhân viên trực',
                  style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14.5),
                ),
                const SizedBox(height: 10),
                if (_detail!.problemSolvings.isEmpty)
                  const Text(
                    'Sự cố đang chờ nhân viên trực ghi nhận kết quả xử lý.',
                    style: TextStyle(color: AppColors.textSecondary),
                  )
                else
                  ..._detail!.problemSolvings.asMap().entries.map(
                    (MapEntry<int, ProblemSolvingEntry> entry) {
                      final ProblemSolvingEntry ps = entry.value;
                      final bool isLast = entry.key == _detail!.problemSolvings.length - 1;
                      return IntrinsicHeight(
                        child: Row(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            SizedBox(
                              width: 24,
                              child: Column(
                                children: [
                                  Container(
                                    width: 11,
                                    height: 11,
                                    margin: const EdgeInsets.only(top: 5),
                                    decoration: const BoxDecoration(
                                      color: AppColors.primary,
                                      shape: BoxShape.circle,
                                    ),
                                  ),
                                  if (!isLast)
                                    Expanded(
                                      child: Container(
                                        width: 2,
                                        color: AppColors.cardBorder,
                                      ),
                                    ),
                                ],
                              ),
                            ),
                            Expanded(
                              child: Container(
                                margin: const EdgeInsets.only(bottom: 12),
                                padding: const EdgeInsets.all(12),
                                decoration: BoxDecoration(
                                  color: AppColors.background,
                                  borderRadius: BorderRadius.circular(12),
                                  border: Border.all(color: AppColors.cardBorder),
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      '${ps.staffName ?? 'Staff trực'} · ${ps.actionTaken ?? ps.resolutionStatus ?? 'Đang xử lý'}',
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w700,
                                        fontSize: 13.5,
                                      ),
                                    ),
                                    if (ps.verificationStatus != null) ...[
                                      const SizedBox(height: 4),
                                      Text('Xác minh đồng hồ: ${ps.verificationStatus}'),
                                    ],
                                    if (ps.elderConfirmReply != null &&
                                        ps.elderConfirmReply!.isNotEmpty)
                                      Text('Phản hồi người cao tuổi: ${ps.elderConfirmReply}'),
                                    if (ps.falseAlarmReason != null &&
                                        ps.falseAlarmReason!.isNotEmpty)
                                      Text('Lý do báo động giả: ${ps.falseAlarmReason}'),
                                    if (ps.resolutionNotes != null &&
                                        ps.resolutionNotes!.isNotEmpty)
                                      Text('Kết luận: ${ps.resolutionNotes}'),
                                  ],
                                ),
                              ),
                            ),
                          ],
                        ),
                      );
                    },
                  ),
              ],
            ],
          ),
        );
      },
    );
  }
}
