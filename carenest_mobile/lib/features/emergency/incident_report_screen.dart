import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';

/// UC-20: Màn hình Báo cáo & Lịch sử xử lý sự cố dành cho Người giám hộ / Người cao tuổi trên Mobile.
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
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
      ),
      builder: (BuildContext ctx) => _IncidentDetailSheet(
        alertId: item.id,
        initialAlert: item,
        service: _service,
      ),
    );
  }

  String _formatDateTime(String? raw) {
    if (raw == null || raw.isEmpty) return '—';
    return raw.replaceFirst('T', ' ').split('.').first;
  }

  Color _statusColor(EmergencyAlertResult item) {
    if (item.alertStatus == 'RESOLVED' && item.latestActionTaken == 'FALSE_ALARM') {
      return const Color(0xFF64748B);
    }
    if (item.isDispatched115) return AppColors.danger;
    if (item.alertStatus == 'RESOLVED') return const Color(0xFF16A34A);
    return const Color(0xFFD97706);
  }

  @override
  Widget build(BuildContext context) {
    final List<EmergencyAlertResult> list = _filtered;
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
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
            icon: const Icon(Icons.refresh_rounded),
            tooltip: 'Tải lại lịch sử',
          ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
            child: Row(
              children: [
                _buildFilterChip('ALL', 'Tất cả (${_incidents.length})'),
                const SizedBox(width: 8),
                _buildFilterChip(
                  'OPEN',
                  'Đang xử lý (${_incidents.where((e) => e.alertStatus != 'RESOLVED').length})',
                ),
                const SizedBox(width: 8),
                _buildFilterChip(
                  'RESOLVED',
                  'Đã đóng (${_incidents.where((e) => e.alertStatus == 'RESOLVED').length})',
                ),
              ],
            ),
          ),
          Expanded(
            child: _loading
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
                                onPressed: _loadHistory,
                                child: const Text('Thử lại'),
                              ),
                            ],
                          ),
                        ),
                      )
                    : list.isEmpty
                        ? const Center(
                            child: Text(
                              'Chưa có bản ghi sự cố nào trong mục này.',
                              style: TextStyle(color: AppColors.textSecondary),
                            ),
                          )
                        : RefreshIndicator(
                            onRefresh: _loadHistory,
                            child: ListView.separated(
                              padding: const EdgeInsets.all(16),
                              itemCount: list.length,
                              separatorBuilder: (_, _) => const SizedBox(height: 10),
                              itemBuilder: (BuildContext context, int index) {
                                final EmergencyAlertResult item = list[index];
                                final Color color = _statusColor(item);
                                return Card(
                                  shape: RoundedRectangleBorder(
                                    borderRadius: BorderRadius.circular(14),
                                    side: BorderSide(
                                      color: color.withValues(alpha: 0.35),
                                    ),
                                  ),
                                  child: InkWell(
                                    borderRadius: BorderRadius.circular(14),
                                    onTap: () => _openDetail(item),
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
                                                        ? Icons.verified_rounded
                                                        : Icons.warning_amber_rounded,
                                                color: color,
                                                size: 20,
                                              ),
                                              const SizedBox(width: 8),
                                              Expanded(
                                                child: Text(
                                                  item.statusLabelVi,
                                                  style: TextStyle(
                                                    fontWeight: FontWeight.w700,
                                                    color: color,
                                                    fontSize: 14.5,
                                                  ),
                                                ),
                                              ),
                                              Text(
                                                item.triggerSource,
                                                style: const TextStyle(
                                                  fontSize: 11.5,
                                                  fontWeight: FontWeight.w600,
                                                  color: AppColors.textSecondary,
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
                                              style: const TextStyle(fontSize: 13.5),
                                            ),
                                          ],
                                          const SizedBox(height: 8),
                                          Row(
                                            mainAxisAlignment:
                                                MainAxisAlignment.spaceBetween,
                                            children: [
                                              Text(
                                                'Thời gian: ${_formatDateTime(item.lastTriggeredAt ?? item.createdAt)}',
                                                style: const TextStyle(
                                                  fontSize: 12,
                                                  color: AppColors.textSecondary,
                                                ),
                                              ),
                                              const Text(
                                                'Xem báo cáo ›',
                                                style: TextStyle(
                                                  fontSize: 12.5,
                                                  fontWeight: FontWeight.w700,
                                                  color: AppColors.primary,
                                                ),
                                              ),
                                            ],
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

  Widget _buildFilterChip(String key, String label) {
    final bool selected = _filter == key;
    return ChoiceChip(
      label: Text(label, style: const TextStyle(fontSize: 12)),
      selected: selected,
      onSelected: (_) => setState(() => _filter = key),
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
      initialChildSize: 0.72,
      minChildSize: 0.45,
      maxChildSize: 0.92,
      builder: (BuildContext context, ScrollController scrollController) {
        return SingleChildScrollView(
          controller: scrollController,
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Center(
                child: Container(
                  width: 40,
                  height: 4,
                  margin: const EdgeInsets.only(bottom: 14),
                  decoration: BoxDecoration(
                    color: Colors.black26,
                    borderRadius: BorderRadius.circular(99),
                  ),
                ),
              ),
              Text(
                'Báo cáo chi tiết sự cố',
                style: AppTextStyles.heading2,
              ),
              const SizedBox(height: 6),
              Text(
                '${alert.statusLabelVi} · Nguồn: ${alert.triggerSource} · ×${alert.occurrenceCount} lần',
                style: const TextStyle(
                  fontWeight: FontWeight.w600,
                  color: AppColors.primary,
                ),
              ),
              if (alert.description != null && alert.description!.isNotEmpty) ...[
                const SizedBox(height: 8),
                Text(alert.description!),
              ],
              const Divider(height: 24),
              if (_loading)
                const Center(
                  child: Padding(
                    padding: EdgeInsets.all(20),
                    child: CircularProgressIndicator(),
                  ),
                )
              else if (_error != null)
                Text(_error!, style: const TextStyle(color: AppColors.danger))
              else ...[
                if (_detail!.dispatchLogs.isNotEmpty) ...[
                  const Text(
                    'Nhật ký Điều phối Cấp cứu 115',
                    style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15),
                  ),
                  const SizedBox(height: 8),
                  ..._detail!.dispatchLogs.map(
                    (EmergencyDispatchSummary log) => Card(
                      color: const Color(0xFFFEF2F2),
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Đường dây: ${log.dispatchHotline} · ${log.dispatchUnit ?? 'Cấp cứu 115'}',
                              style: const TextStyle(
                                fontWeight: FontWeight.w700,
                                color: AppColors.danger,
                              ),
                            ),
                            if (log.elderAddressSnapshot != null)
                              Text('Địa chỉ: ${log.elderAddressSnapshot}'),
                            if (log.symptomsNote != null &&
                                log.symptomsNote!.isNotEmpty)
                              Text('Triệu chứng: ${log.symptomsNote}'),
                            if (log.staffName != null)
                              Text('Staff điều phối: ${log.staffName}'),
                          ],
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(height: 14),
                ],
                const Text(
                  'Tiến trình xử lý của Nhân viên trực',
                  style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15),
                ),
                const SizedBox(height: 8),
                if (_detail!.problemSolvings.isEmpty)
                  const Text(
                    'Sự cố đang chờ nhân viên trực ghi nhận kết quả xử lý.',
                    style: TextStyle(color: AppColors.textSecondary),
                  )
                else
                  ..._detail!.problemSolvings.map(
                    (ProblemSolvingEntry ps) => Card(
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              '${ps.staffName ?? 'Staff trực'} · ${ps.actionTaken ?? ps.resolutionStatus ?? 'Đang xử lý'}',
                              style: const TextStyle(fontWeight: FontWeight.w700),
                            ),
                            if (ps.verificationStatus != null)
                              Text('Xác minh đồng hồ: ${ps.verificationStatus}'),
                            if (ps.elderConfirmReply != null &&
                                ps.elderConfirmReply!.isNotEmpty)
                              Text('Phản hồi người cao tuổi: ${ps.elderConfirmReply}'),
                            if (ps.falseAlarmReason != null &&
                                ps.falseAlarmReason!.isNotEmpty)
                              Text('Lý do báo động giả: ${ps.falseAlarmReason}'),
                            if (ps.resolutionNotes != null &&
                                ps.resolutionNotes!.isNotEmpty)
                              Text('Ghi chú kết luận: ${ps.resolutionNotes}'),
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            ],
          ),
        );
      },
    );
  }
}
