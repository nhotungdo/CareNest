import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';

/// Mở BottomSheet xem chi tiết báo cáo & timeline xử lý của 1 sự cố (dùng chung cho EmergencyScreen & IncidentReportScreen).
/// Mở Bottom Sheet hiển thị đầy đủ báo cáo sự cố 6 phần cho Người giám hộ (UC-20).
Future<void> showIncidentDetailSheet(
  BuildContext context, {
  required EmergencyAlertResult alert,
  required EmergencyService service,
  String? elderId,
  String? elderName,
}) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    backgroundColor: AppColors.card,
    shape: const RoundedRectangleBorder(
      borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
    ),
    builder: (BuildContext ctx) => _IncidentDetailSheet(
      alertId: alert.id,
      initialAlert: alert,
      service: service,
      fallbackElderId: elderId,
      fallbackElderName: elderName,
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
    if (item.isDangerousOutcome) return AppColors.danger;
    if (item.alertStatus == 'RESOLVED') return AppColors.success;
    if (item.alertStatus == 'NEW') return AppColors.danger;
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
                                                            : item.isDangerousOutcome
                                                                ? Icons.gpp_maybe_rounded
                                                                : item.alertStatus == 'RESOLVED'
                                                                    ? (item.latestActionTaken == 'FALSE_ALARM'
                                                                        ? Icons.flag_rounded
                                                                        : Icons.check_circle_rounded)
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
    this.fallbackElderId,
    this.fallbackElderName,
  });

  final String alertId;
  final EmergencyAlertResult initialAlert;
  final EmergencyService service;
  final String? fallbackElderId;
  final String? fallbackElderName;

  @override
  State<_IncidentDetailSheet> createState() => _IncidentDetailSheetState();
}

class _IncidentDetailSheetState extends State<_IncidentDetailSheet> {
  IncidentReportDetail? _detail;
  bool _loading = true;
  bool _refreshing = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load({bool isRefresh = false}) async {
    if (isRefresh && mounted) {
      setState(() {
        _refreshing = true;
        _error = null;
      });
    }
    try {
      final IncidentReportDetail d =
          await widget.service.fetchIncidentDetail(widget.alertId);
      if (!mounted) return;
      setState(() => _detail = d);
    } catch (_) {
      if (!mounted) return;
      setState(() => _error = 'Không tải được chi tiết báo cáo sự cố.');
    } finally {
      if (mounted) {
        setState(() {
          _loading = false;
          _refreshing = false;
        });
      }
    }
  }

  String _formatDateTime(String? raw) {
    if (raw == null || raw.trim().isEmpty) return '—';
    final String cleaned = raw.trim().replaceFirst('T', ' ').split('.').first;
    final List<String> parts = cleaned.split(' ');
    if (parts.length == 2) {
      final List<String> d = parts[0].split('-');
      final String hm =
          parts[1].length >= 5 ? parts[1].substring(0, 5) : parts[1];
      if (d.length == 3) {
        return '$hm · ${d[2]}/${d[1]}/${d[0]}';
      }
    }
    return cleaned;
  }

  String _sourceLabel(String source) {
    switch (source) {
      case 'WATCH_SOS':
        return 'Nút SOS Đồng hồ';
      case 'NO_RESPONSE':
        return 'Không phản hồi';
      case 'CAMERA_STROKE':
        return 'Camera AI phát hiện bất thường';
      case 'WATCH_VITAL_VIOLATION':
      case 'WATCH_VITAL':
      case 'VITAL_ABNORMAL':
        return 'Chỉ số sinh tồn bất thường';
      default:
        return source;
    }
  }

  String _severityLabel(String severity) {
    switch (severity.toUpperCase()) {
      case 'CRITICAL':
        return 'Khẩn cấp';
      case 'HIGH':
        return 'Mức độ cao';
      case 'MEDIUM':
        return 'Trung bình';
      case 'LOW':
        return 'Thấp';
      default:
        return severity;
    }
  }

  Color _severityColor(String severity) {
    switch (severity.toUpperCase()) {
      case 'CRITICAL':
        return AppColors.danger;
      case 'HIGH':
        return AppColors.warning;
      case 'MEDIUM':
        return const Color(0xFF0284C7);
      default:
        return AppColors.primary;
    }
  }

  String _actionLabel(String? action, String? status) {
    switch (action?.toUpperCase()) {
      case 'VERIFYING':
        return status?.toUpperCase() == 'RESOLVED'
            ? 'Đã xác minh & đóng sự cố an toàn'
            : 'Tiếp nhận & đang xác minh tình trạng';
      case 'VOICE_VERIFY':
      case 'VOICE_VERIFICATION':
        return 'Gửi câu hỏi xác minh qua Đồng hồ';
      case 'DISPATCH_AMBULANCE':
        return 'Nguy hiểm — Điều phối xe cấp cứu 115';
      case 'FIRST_AID_GUIDE':
        return 'Nguy hiểm — Hướng dẫn sơ cứu khẩn cấp';
      case 'DANGEROUS_CONFIRMED':
        return 'Xác nhận trường hợp nguy hiểm / khẩn cấp';
      case 'CALL_FAMILY':
      case 'CONTACT_FAMILY':
        return 'Liên hệ thông báo người nhà';
      case 'FALSE_ALARM':
        return 'Xác nhận báo động giả & đóng';
      case 'RESOLVED_SAFE':
      case 'SAFE_CONFIRMED':
        return 'Xác nhận người cao tuổi an toàn';
      case 'MONITORING':
      case 'WATCH_CLOSELY':
        return 'Tiếp tục theo dõi sát';
      case 'REMEASURE_VITALS':
        return 'Yêu cầu đo lại sinh tồn';
      default:
        return _solvingStatusLabel(status);
    }
  }

  String _solvingStatusLabel(String? status) {
    switch (status?.toUpperCase()) {
      case 'RESOLVED':
      case 'COMPLETED':
        return 'Đã hoàn tất xử lý';
      case 'IN_PROGRESS':
      case 'PROCESSING':
        return 'Đang xử lý sự cố';
      case 'ESCALATED':
        return 'Đã chuyển cấp khẩn cấp';
      case 'PENDING':
        return 'Đang chờ xác minh';
      default:
        return 'Ghi nhận xử lý';
    }
  }

  String _verificationStatusLabel(String? status) {
    switch (status?.toUpperCase()) {
      case 'PENDING':
        return 'Đang chờ bác trả lời trên Đồng hồ';
      case 'REPLIED_SAFE':
        return 'Bác xác nhận vẫn ổn';
      case 'REPLIED_NEED_HELP':
        return 'Bác báo cần trợ giúp ngay';
      case 'NO_REPLY':
      case 'NO_RESPONSE':
      case 'TIMEOUT':
        return 'Hết thời gian chờ — chưa có phản hồi';
      default:
        return status ?? 'Đã gửi xác minh';
    }
  }

  Color _verificationStatusColor(String? status) {
    switch (status?.toUpperCase()) {
      case 'REPLIED_SAFE':
        return AppColors.success;
      case 'REPLIED_NEED_HELP':
      case 'NO_REPLY':
      case 'NO_RESPONSE':
      case 'TIMEOUT':
        return AppColors.danger;
      default:
        return AppColors.warning;
    }
  }

  String _dispatchStatusLabel(String status) {
    switch (status.toUpperCase()) {
      case 'DISPATCHED':
        return 'Đã điều phối xe cấp cứu';
      case 'ARRIVED':
        return 'Xe cấp cứu đã tới nơi';
      case 'COMPLETED':
        return 'Hoàn tất cấp cứu';
      case 'CANCELLED':
        return 'Đã hủy điều phối';
      default:
        return status;
    }
  }

  Color _actionColor(String? action) {
    switch (action?.toUpperCase()) {
      case 'DISPATCH_AMBULANCE':
      case 'FIRST_AID_GUIDE':
      case 'DANGEROUS_CONFIRMED':
        return AppColors.danger;
      case 'FALSE_ALARM':
        return const Color(0xFF64748B);
      case 'RESOLVED_SAFE':
      case 'SAFE_CONFIRMED':
        return AppColors.success;
      default:
        return AppColors.primary;
    }
  }

  String? _effectiveVerificationStatus(
    IncidentReportDetail detail,
    PendingVerification? activeVer,
  ) {
    if (activeVer != null && activeVer.verificationStatus.trim().isNotEmpty) {
      return activeVer.verificationStatus.trim().toUpperCase();
    }
    for (final ProblemSolvingEntry ps in detail.problemSolvings) {
      if (ps.verificationStatus != null &&
          ps.verificationStatus!.trim().isNotEmpty) {
        return ps.verificationStatus!.trim().toUpperCase();
      }
    }
    return null;
  }

  String _watchConfirmationText(
    EmergencyAlertResult alert,
    IncidentReportDetail detail,
    PendingVerification? activeVer,
  ) {
    final String? verStatus = _effectiveVerificationStatus(detail, activeVer);
    switch (verStatus) {
      case 'PENDING':
        return 'Đã gửi câu hỏi — đang chờ bác trả lời trên đồng hồ';
      case 'REPLIED_NEED_HELP':
        return 'Bác phản hồi CẦN TRỢ GIÚP khẩn cấp trên đồng hồ';
      case 'NO_REPLY':
      case 'NO_RESPONSE':
      case 'TIMEOUT':
        return 'Hết thời gian chờ — chưa nhận được phản hồi từ đồng hồ';
      case 'REPLIED_SAFE':
        if (alert.isClosed &&
            !alert.isDangerousOutcome &&
            alert.latestActionTaken != 'FALSE_ALARM') {
          return 'Bác đã phản hồi an toàn trên đồng hồ';
        }
        return 'Bác báo vẫn ổn trên đồng hồ — đang chờ Staff chốt đóng sự cố';
    }
    if (alert.isClosed &&
        !alert.isDangerousOutcome &&
        alert.latestActionTaken != 'FALSE_ALARM' &&
        detail.elderRespondedOnWatch == true) {
      return 'Bác đã phản hồi an toàn trên đồng hồ';
    }
    if (detail.watchVoiceAsked) {
      return 'Đã gửi câu hỏi — chưa ghi nhận phản hồi';
    }
    if (!alert.isClosed) {
      return 'Sự cố chưa đóng — đang chờ Staff xác minh qua đồng hồ';
    }
    return 'Không phát sinh hỏi giọng nói qua đồng hồ';
  }

  Color _watchConfirmationColor(
    EmergencyAlertResult alert,
    IncidentReportDetail detail,
    PendingVerification? activeVer,
  ) {
    final String? verStatus = _effectiveVerificationStatus(detail, activeVer);
    switch (verStatus) {
      case 'REPLIED_NEED_HELP':
      case 'NO_REPLY':
      case 'NO_RESPONSE':
      case 'TIMEOUT':
        return AppColors.danger;
      case 'PENDING':
        return AppColors.warning;
      case 'REPLIED_SAFE':
        return (alert.isClosed && !alert.isDangerousOutcome)
            ? AppColors.success
            : AppColors.primary;
    }
    if (alert.isClosed &&
        !alert.isDangerousOutcome &&
        alert.latestActionTaken != 'FALSE_ALARM' &&
        detail.elderRespondedOnWatch == true) {
      return AppColors.success;
    }
    return alert.isClosed ? AppColors.textSecondary : AppColors.warning;
  }

  Widget _buildResolutionStatusBanner(
    EmergencyAlertResult alert,
    IncidentReportDetail? detail,
  ) {
    final bool hasDispatch =
        alert.isDispatched115 || (detail?.dispatchLogs.isNotEmpty ?? false);
    late final Color fg;
    late final Color bg;
    late final IconData icon;
    late final String title;
    late final String subtitle;

    if (!alert.isClosed) {
      if (alert.alertStatus == 'NEW') {
        fg = AppColors.danger;
        bg = AppColors.dangerLight;
        icon = Icons.notifications_active_rounded;
        title = 'Sự cố chưa đóng — Đang chờ Staff tiếp nhận';
        subtitle =
            'Nhân viên trực chưa xác nhận kết luận cuối cùng. Vui lòng theo dõi trực tiếp hoặc liên hệ người thân.';
      } else if (hasDispatch) {
        fg = AppColors.danger;
        bg = AppColors.dangerLight;
        icon = Icons.local_hospital_rounded;
        title = 'Sự cố đang xử lý — Đã điều phối cấp cứu 115';
        subtitle =
            'Nhân viên trực đã gọi cấp cứu và đang tiếp tục theo dõi sát, chưa chốt đóng sự cố.';
      } else {
        fg = AppColors.warning;
        bg = const Color(0xFFFEF3C7);
        icon = Icons.pending_actions_rounded;
        title = 'Sự cố chưa đóng — Staff đang kiểm tra & xác minh';
        subtitle =
            'Nhân viên trực đang tiếp nhận xử lý, chưa có kết luận an toàn hay đóng sự cố.';
      }
    } else if (alert.latestActionTaken == 'FALSE_ALARM') {
      fg = const Color(0xFF475569);
      bg = const Color(0xFFF1F5F9);
      icon = Icons.flag_rounded;
      title = 'Staff đã đóng sự cố — Báo động giả';
      subtitle = 'Nhân viên trực đã xác minh cảnh báo là báo động giả.';
    } else if (alert.isDangerousOutcome) {
      fg = AppColors.danger;
      bg = AppColors.dangerLight;
      icon = Icons.gpp_maybe_rounded;
      title = 'Staff đã đóng sự cố — Kết luận: Trường hợp nguy hiểm';
      subtitle = alert.latestActionTaken == 'DISPATCH_AMBULANCE'
          ? 'Đã điều phối cấp cứu 115 và lưu biên bản xử lý khẩn cấp.'
          : (alert.latestActionTaken == 'FIRST_AID_GUIDE'
              ? 'Đã hướng dẫn sơ cứu khẩn cấp tại chỗ và ghi nhận báo cáo.'
              : 'Nhân viên trực xác nhận đây là tình huống nguy hiểm cần theo dõi đặc biệt.');
    } else {
      fg = AppColors.success;
      bg = const Color(0xFFDCFCE7);
      icon = Icons.verified_user_rounded;
      title = 'Staff đã đóng sự cố — Bác an toàn';
      subtitle =
          'Nhân viên trực đã kiểm tra, xác nhận tình trạng người cao tuổi ổn định và hoàn tất đóng sự cố.';
    }

    return Container(
      width: double.infinity,
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(13),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: fg.withValues(alpha: 0.35)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, size: 22, color: fg),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: TextStyle(
                    fontSize: 13.5,
                    fontWeight: FontWeight.w800,
                    color: fg,
                  ),
                ),
                const SizedBox(height: 3),
                Text(
                  subtitle,
                  style: const TextStyle(
                    fontSize: 12.4,
                    height: 1.38,
                    color: AppColors.textPrimary,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  void _openCamera(String? elderId, String elderName) {
    Navigator.of(context).pop();
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CameraScreen(
          elderId: elderId,
          elderName: elderName,
        ),
      ),
    );
  }

  Widget _buildSectionTitle(IconData icon, String title, {Color? color}) {
    final Color c = color ?? AppColors.textPrimary;
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Row(
        children: [
          Icon(icon, size: 18, color: c),
          const SizedBox(width: 7),
          Expanded(
            child: Text(
              title,
              style: TextStyle(
                fontWeight: FontWeight.w800,
                fontSize: 14.5,
                color: c,
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildInfoRow(String label, String value, {Color? valueColor}) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 128,
            child: Text(
              label,
              style: const TextStyle(
                fontSize: 12.5,
                color: AppColors.textSecondary,
              ),
            ),
          ),
          Expanded(
            child: Text(
              value,
              style: TextStyle(
                fontSize: 12.8,
                fontWeight: FontWeight.w600,
                color: valueColor ?? AppColors.textPrimary,
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildSmallChip(String text, Color fg, Color bg, {IconData? icon}) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(99),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[
            Icon(icon, size: 13, color: fg),
            const SizedBox(width: 4),
          ],
          Text(
            text,
            style: TextStyle(
              fontSize: 11.2,
              fontWeight: FontWeight.w700,
              color: fg,
            ),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final EmergencyAlertResult alert = _detail?.alert ?? widget.initialAlert;
    final IncidentElderInfo? elder = _detail?.elder;
    final IncidentCameraInfo? camera = _detail?.camera;
    final IncidentVitalSnapshot? vitals = _detail?.latestVitals;
    final PendingVerification? activeVer = _detail?.activeVerification;

    final String elderId = (elder?.id.isNotEmpty ?? false)
        ? elder!.id
        : (alert.elderId.isNotEmpty
            ? alert.elderId
            : (widget.fallbackElderId ?? ''));
    final String elderName = (elder?.fullName.isNotEmpty ?? false)
        ? elder!.fullName
        : (alert.elderFullName?.isNotEmpty ?? false)
            ? alert.elderFullName!
            : (widget.fallbackElderName ?? 'Người cao tuổi');

    final Color sevColor = _severityColor(alert.severity);
    final Color statusAccent = alert.alertStatus == 'RESOLVED' &&
            alert.latestActionTaken == 'FALSE_ALARM'
        ? const Color(0xFF64748B)
        : (alert.isDangerousOutcome || alert.alertStatus == 'NEW'
            ? AppColors.danger
            : (alert.alertStatus == 'RESOLVED'
                ? AppColors.success
                : AppColors.warning));

    return DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.84,
      minChildSize: 0.5,
      maxChildSize: 0.95,
      builder: (BuildContext context, ScrollController scrollController) {
        return Column(
          children: [
            // Handle + Header bar
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 10, 12, 10),
              child: Column(
                children: [
                  Center(
                    child: Container(
                      width: 42,
                      height: 4,
                      margin: const EdgeInsets.only(bottom: 12),
                      decoration: BoxDecoration(
                        color: AppColors.inputBorder,
                        borderRadius: BorderRadius.circular(99),
                      ),
                    ),
                  ),
                  Row(
                    children: [
                      Container(
                        width: 42,
                        height: 42,
                        decoration: BoxDecoration(
                          color: statusAccent.withValues(alpha: 0.12),
                          borderRadius: BorderRadius.circular(13),
                        ),
                        child: Icon(
                          alert.isDispatched115
                              ? Icons.local_hospital_rounded
                              : alert.isDangerousOutcome
                                  ? Icons.gpp_maybe_rounded
                                  : alert.alertStatus == 'RESOLVED'
                                      ? Icons.assignment_turned_in_rounded
                                      : Icons.pending_actions_rounded,
                          color: statusAccent,
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              _sourceLabel(alert.triggerSource),
                              style: AppTextStyles.heading2,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            ),
                            const SizedBox(height: 3),
                            Wrap(
                              spacing: 6,
                              runSpacing: 4,
                              children: [
                                _buildSmallChip(
                                  alert.statusLabelVi,
                                  statusAccent,
                                  statusAccent.withValues(alpha: 0.12),
                                ),
                                _buildSmallChip(
                                  _severityLabel(alert.severity),
                                  sevColor,
                                  sevColor.withValues(alpha: 0.12),
                                ),
                                if (alert.occurrenceCount > 1)
                                  _buildSmallChip(
                                    '×${alert.occurrenceCount} lần',
                                    AppColors.textPrimary,
                                    const Color(0xFFE2E8F0),
                                  ),
                              ],
                            ),
                          ],
                        ),
                      ),
                      IconButton(
                        tooltip: 'Làm mới',
                        onPressed:
                            _refreshing ? null : () => _load(isRefresh: true),
                        icon: _refreshing
                            ? const SizedBox(
                                width: 18,
                                height: 18,
                                child: CircularProgressIndicator(
                                  strokeWidth: 2,
                                  color: AppColors.primary,
                                ),
                              )
                            : const Icon(
                                Icons.refresh_rounded,
                                color: AppColors.primary,
                              ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            const Divider(height: 1, color: AppColors.cardBorder),

            // Scrollable body
            Expanded(
              child: SingleChildScrollView(
                controller: scrollController,
                padding: const EdgeInsets.fromLTRB(20, 16, 20, 20),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    // Banner trạng thái đóng / đang xử lý rõ ràng cho Người giám hộ
                    _buildResolutionStatusBanner(alert, _detail),

                    // Khối 1: Tóm tắt sự cố & Mốc thời gian
                    if (alert.description != null &&
                        alert.description!.trim().isNotEmpty) ...[
                      Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(13),
                        decoration: BoxDecoration(
                          color: AppColors.background,
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(color: AppColors.cardBorder),
                        ),
                        child: Text(
                          alert.description!.trim(),
                          style: const TextStyle(
                            fontSize: 13.5,
                            height: 1.4,
                            color: AppColors.textPrimary,
                          ),
                        ),
                      ),
                      const SizedBox(height: 12),
                    ],
                    Container(
                      width: double.infinity,
                      padding: const EdgeInsets.all(13),
                      decoration: BoxDecoration(
                        color: AppColors.card,
                        borderRadius: BorderRadius.circular(14),
                        border: Border.all(color: AppColors.cardBorder),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          _buildInfoRow('Người cao tuổi', elderName),
                          _buildInfoRow(
                            'Phát sinh lúc',
                            _formatDateTime(alert.createdAt),
                          ),
                          if (alert.lastTriggeredAt != null &&
                              alert.lastTriggeredAt != alert.createdAt)
                            _buildInfoRow(
                              'Kích hoạt gần nhất',
                              _formatDateTime(alert.lastTriggeredAt),
                            ),
                          _buildInfoRow(
                            'Staff phụ trách',
                            alert.acknowledgedByStaffName ??
                                alert.assignedStaffName ??
                                'Đang chờ tiếp nhận',
                          ),
                          if (_detail != null)
                            _buildInfoRow(
                              'Đồng hồ xác nhận',
                              _watchConfirmationText(alert, _detail!, activeVer),
                              valueColor:
                                  _watchConfirmationColor(alert, _detail!, activeVer),
                            ),
                        ],
                      ),
                    ),

                    const SizedBox(height: 16),
                    if (_loading)
                      const Center(
                        child: Padding(
                          padding: EdgeInsets.all(28),
                          child: CircularProgressIndicator(
                            color: AppColors.primary,
                          ),
                        ),
                      )
                    else if (_error != null)
                      Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(12),
                        decoration: BoxDecoration(
                          color: AppColors.dangerLight,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Text(
                          _error!,
                          style: const TextStyle(
                            color: AppColors.danger,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      )
                    else ...[
                      // Khối 2: Chỉ số Sinh tồn & Thiết bị lúc xảy ra sự cố
                      if (vitals != null || camera != null || elder != null) ...[
                        _buildSectionTitle(
                          Icons.monitor_heart_outlined,
                          'Chỉ số sinh tồn & Thiết bị giám sát',
                        ),
                        if (vitals != null)
                          Container(
                            width: double.infinity,
                            margin: const EdgeInsets.only(bottom: 10),
                            padding: const EdgeInsets.all(13),
                            decoration: BoxDecoration(
                              color: vitals.isViolated
                                  ? AppColors.dangerLight.withValues(alpha: 0.45)
                                  : AppColors.background,
                              borderRadius: BorderRadius.circular(14),
                              border: Border.all(
                                color: vitals.isViolated
                                    ? AppColors.danger.withValues(alpha: 0.4)
                                    : AppColors.cardBorder,
                              ),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  mainAxisAlignment:
                                      MainAxisAlignment.spaceBetween,
                                  children: [
                                    const Text(
                                      'Đồng hồ AI (CareWatch)',
                                      style: TextStyle(
                                        fontSize: 13,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.textPrimary,
                                      ),
                                    ),
                                    _buildSmallChip(
                                      vitals.isViolated
                                          ? 'Vượt ngưỡng'
                                          : (vitals.isConnected == false
                                              ? 'Mất kết nối'
                                              : 'Đang kết nối'),
                                      vitals.isViolated
                                          ? AppColors.danger
                                          : (vitals.isConnected == false
                                              ? AppColors.warning
                                              : AppColors.success),
                                      Colors.white,
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 10),
                                Row(
                                  children: [
                                    Expanded(
                                      child: _VitalMiniTile(
                                        label: 'Nhịp tim',
                                        value: vitals.heartRate != null
                                            ? '${vitals.heartRate} bpm'
                                            : '—',
                                        highlight: vitals.isViolated,
                                      ),
                                    ),
                                    const SizedBox(width: 8),
                                    Expanded(
                                      child: _VitalMiniTile(
                                        label: 'SpO2',
                                        value: vitals.spo2 != null
                                            ? '${vitals.spo2}%'
                                            : '—',
                                        highlight: vitals.isViolated,
                                      ),
                                    ),
                                    const SizedBox(width: 8),
                                    Expanded(
                                      child: _VitalMiniTile(
                                        label: 'Pin đồng hồ',
                                        value: vitals.batteryPercent != null
                                            ? '${vitals.batteryPercent}%'
                                            : '—',
                                      ),
                                    ),
                                  ],
                                ),
                                if (vitals.measuredAt != null) ...[
                                  const SizedBox(height: 8),
                                  Text(
                                    'Đo gần nhất: ${_formatDateTime(vitals.measuredAt)}',
                                    style: const TextStyle(
                                      fontSize: 11.5,
                                      color: AppColors.textSecondary,
                                    ),
                                  ),
                                ],
                              ],
                            ),
                          ),
                        if (camera != null || elder != null)
                          Container(
                            width: double.infinity,
                            margin: const EdgeInsets.only(bottom: 16),
                            padding: const EdgeInsets.all(13),
                            decoration: BoxDecoration(
                              color: AppColors.background,
                              borderRadius: BorderRadius.circular(14),
                              border: Border.all(color: AppColors.cardBorder),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                if (camera != null) ...[
                                  _buildInfoRow(
                                    'Camera AI',
                                    '${camera.roomName ?? 'Phòng sinh hoạt'} · ${camera.serialNumber ?? '—'}',
                                  ),
                                  _buildInfoRow(
                                    'Trạng thái Cam',
                                    camera.status == 'ONLINE'
                                        ? 'Đang trực tuyến'
                                        : (camera.status ?? '—'),
                                    valueColor: camera.status == 'ONLINE'
                                        ? AppColors.success
                                        : AppColors.warning,
                                  ),
                                ],
                                if (elder?.homeAddress != null &&
                                    elder!.homeAddress!.trim().isNotEmpty)
                                  _buildInfoRow(
                                    'Địa chỉ hộ',
                                    elder.homeAddress!.trim(),
                                  ),
                                if (elder?.localEmergencyPhone != null &&
                                    elder!.localEmergencyPhone!
                                        .trim()
                                        .isNotEmpty)
                                  _buildInfoRow(
                                    'SĐT khẩn cấp',
                                    elder.localEmergencyPhone!.trim(),
                                  ),
                                if (elder?.medicalHistoryNotes != null &&
                                    elder!.medicalHistoryNotes!
                                        .trim()
                                        .isNotEmpty)
                                  _buildInfoRow(
                                    'Tiền sử bệnh lý',
                                    elder.medicalHistoryNotes!.trim(),
                                  ),
                              ],
                            ),
                          ),
                      ],

                      // Khối 3: Xác minh Giọng nói đang hoạt động
                      if (activeVer != null) ...[
                        _buildSectionTitle(
                          Icons.record_voice_over_outlined,
                          'Xác minh giọng nói với Đồng hồ',
                          color: _verificationStatusColor(
                            activeVer.verificationStatus,
                          ),
                        ),
                        Container(
                          width: double.infinity,
                          margin: const EdgeInsets.only(bottom: 16),
                          padding: const EdgeInsets.all(13),
                          decoration: BoxDecoration(
                            color: _verificationStatusColor(
                              activeVer.verificationStatus,
                            ).withValues(alpha: 0.08),
                            borderRadius: BorderRadius.circular(14),
                            border: Border.all(
                              color: _verificationStatusColor(
                                activeVer.verificationStatus,
                              ).withValues(alpha: 0.35),
                            ),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                _verificationStatusLabel(
                                  activeVer.verificationStatus,
                                ),
                                style: TextStyle(
                                  fontWeight: FontWeight.w800,
                                  fontSize: 13.2,
                                  color: _verificationStatusColor(
                                    activeVer.verificationStatus,
                                  ),
                                ),
                              ),
                              if (activeVer.staffName != null &&
                                  activeVer.staffName!.isNotEmpty) ...[
                                const SizedBox(height: 4),
                                Text(
                                  'Nhân viên gửi: ${activeVer.staffName}',
                                  style: const TextStyle(
                                    fontSize: 12.2,
                                    color: AppColors.textSecondary,
                                  ),
                                ),
                              ],
                              if (activeVer.questions.isNotEmpty) ...[
                                const SizedBox(height: 8),
                                const Text(
                                  'Câu hỏi đã phát xuống đồng hồ:',
                                  style: TextStyle(
                                    fontSize: 12,
                                    fontWeight: FontWeight.w700,
                                    color: AppColors.textPrimary,
                                  ),
                                ),
                                const SizedBox(height: 4),
                                ...activeVer.questions.asMap().entries.map(
                                      (MapEntry<int, String> q) => Padding(
                                        padding:
                                            const EdgeInsets.only(bottom: 3),
                                        child: Text(
                                          '${q.key + 1}. ${q.value}',
                                          style: const TextStyle(
                                            fontSize: 12.5,
                                            color: AppColors.textPrimary,
                                            height: 1.35,
                                          ),
                                        ),
                                      ),
                                    ),
                              ],
                              if (activeVer.elderConfirmReply != null &&
                                  activeVer.elderConfirmReply!
                                      .trim()
                                      .isNotEmpty) ...[
                                const SizedBox(height: 8),
                                Container(
                                  width: double.infinity,
                                  padding: const EdgeInsets.all(10),
                                  decoration: BoxDecoration(
                                    color: Colors.white,
                                    borderRadius: BorderRadius.circular(10),
                                  ),
                                  child: Text(
                                    'Phản hồi của bác: "${activeVer.elderConfirmReply!.trim()}"',
                                    style: const TextStyle(
                                      fontSize: 12.8,
                                      fontWeight: FontWeight.w700,
                                      color: AppColors.textPrimary,
                                    ),
                                  ),
                                ),
                              ],
                            ],
                          ),
                        ),
                      ],

                      // Khối 4: Nhật ký Điều phối Cấp cứu 115
                      if (_detail!.dispatchLogs.isNotEmpty) ...[
                        _buildSectionTitle(
                          Icons.local_hospital_rounded,
                          'Nhật ký Điều phối Cấp cứu 115 (${_detail!.dispatchLogs.length})',
                          color: AppColors.danger,
                        ),
                        ..._detail!.dispatchLogs.map(
                          (EmergencyDispatchSummary log) => Container(
                            width: double.infinity,
                            margin: const EdgeInsets.only(bottom: 10),
                            padding: const EdgeInsets.all(13),
                            decoration: BoxDecoration(
                              color:
                                  AppColors.dangerLight.withValues(alpha: 0.5),
                              borderRadius: BorderRadius.circular(14),
                              border: Border.all(
                                color: AppColors.danger.withValues(alpha: 0.45),
                              ),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  mainAxisAlignment:
                                      MainAxisAlignment.spaceBetween,
                                  children: [
                                    Expanded(
                                      child: Text(
                                        'Hotline ${log.dispatchHotline} · ${log.dispatchUnit ?? 'Trung tâm Cấp cứu 115'}',
                                        style: const TextStyle(
                                          fontWeight: FontWeight.w800,
                                          fontSize: 13.5,
                                          color: AppColors.danger,
                                        ),
                                      ),
                                    ),
                                    _buildSmallChip(
                                      _dispatchStatusLabel(log.dispatchStatus),
                                      AppColors.danger,
                                      Colors.white,
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 8),
                                if (log.dispatchedAt != null)
                                  _buildInfoRow(
                                    'Thời điểm gọi',
                                    _formatDateTime(log.dispatchedAt),
                                  ),
                                if (log.staffName != null &&
                                    log.staffName!.isNotEmpty)
                                  _buildInfoRow(
                                    'Staff điều phối',
                                    log.staffName!,
                                  ),
                                if (log.elderAddressSnapshot != null &&
                                    log.elderAddressSnapshot!.isNotEmpty)
                                  _buildInfoRow(
                                    'Địa chỉ gửi 115',
                                    log.elderAddressSnapshot!,
                                  ),
                                if (log.symptomsNote != null &&
                                    log.symptomsNote!.isNotEmpty)
                                  _buildInfoRow(
                                    'Triệu chứng',
                                    log.symptomsNote!,
                                  ),
                                _buildInfoRow(
                                  'Báo người thân',
                                  log.guardianNotified
                                      ? 'Đã báo${(log.guardianName?.isNotEmpty ?? false) ? ' (${log.guardianName}${(log.guardianPhone?.isNotEmpty ?? false) ? ' · ${log.guardianPhone}' : ''})' : ''}'
                                      : 'Chưa ghi nhận',
                                  valueColor: log.guardianNotified
                                      ? AppColors.success
                                      : AppColors.textSecondary,
                                ),
                              ],
                            ),
                          ),
                        ),
                        const SizedBox(height: 6),
                      ],

                      // Khối 5: Timeline Tiến trình Xử lý Chi tiết của Nhân viên trực
                      _buildSectionTitle(
                        Icons.timeline_rounded,
                        'Tiến trình xử lý của Nhân viên trực (${_detail!.problemSolvings.length})',
                      ),
                      if (_detail!.problemSolvings.isEmpty)
                        Container(
                          width: double.infinity,
                          padding: const EdgeInsets.all(14),
                          decoration: BoxDecoration(
                            color: AppColors.background,
                            borderRadius: BorderRadius.circular(14),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: const Text(
                            'Sự cố đang chờ nhân viên trực ghi nhận kết quả xử lý chi tiết.',
                            style: TextStyle(
                              fontSize: 13,
                              color: AppColors.textSecondary,
                            ),
                          ),
                        )
                      else
                        ..._detail!.problemSolvings.asMap().entries.map(
                          (MapEntry<int, ProblemSolvingEntry> entry) {
                            final ProblemSolvingEntry ps = entry.value;
                            final bool isLast =
                                entry.key == _detail!.problemSolvings.length - 1;
                            final Color dotColor = _actionColor(ps.actionTaken);
                            return IntrinsicHeight(
                              child: Row(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  SizedBox(
                                    width: 24,
                                    child: Column(
                                      children: [
                                        Container(
                                          width: 12,
                                          height: 12,
                                          margin: const EdgeInsets.only(top: 5),
                                          decoration: BoxDecoration(
                                            color: dotColor,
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
                                      padding: const EdgeInsets.all(13),
                                      decoration: BoxDecoration(
                                        color: AppColors.background,
                                        borderRadius: BorderRadius.circular(14),
                                        border: Border.all(
                                          color: AppColors.cardBorder,
                                        ),
                                      ),
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Row(
                                            crossAxisAlignment:
                                                CrossAxisAlignment.start,
                                            children: [
                                              Expanded(
                                                child: Text(
                                                  _actionLabel(
                                                    ps.actionTaken,
                                                    ps.resolutionStatus,
                                                  ),
                                                  style: TextStyle(
                                                    fontWeight: FontWeight.w800,
                                                    fontSize: 13.5,
                                                    color: dotColor,
                                                  ),
                                                ),
                                              ),
                                              if (ps.solvedAt != null)
                                                Text(
                                                  _formatDateTime(ps.solvedAt),
                                                  style: const TextStyle(
                                                    fontSize: 11.2,
                                                    color: AppColors.hint,
                                                  ),
                                                ),
                                            ],
                                          ),
                                          const SizedBox(height: 4),
                                          Text(
                                            'Nhân viên: ${ps.staffName ?? 'Staff trực CareNest'} · ${_solvingStatusLabel(ps.resolutionStatus)}',
                                            style: const TextStyle(
                                              fontSize: 12.2,
                                              color: AppColors.textSecondary,
                                              fontWeight: FontWeight.w600,
                                            ),
                                          ),
                                          if (ps.familyContacted ||
                                              ps.emergencyDispatched ||
                                              ps.remeasureRequested) ...[
                                            const SizedBox(height: 8),
                                            Wrap(
                                              spacing: 6,
                                              runSpacing: 6,
                                              children: [
                                                if (ps.familyContacted)
                                                  _buildSmallChip(
                                                    'Đã liên hệ gia đình',
                                                    AppColors.primary,
                                                    AppColors.primaryLight,
                                                    icon: Icons.call_rounded,
                                                  ),
                                                if (ps.emergencyDispatched)
                                                  _buildSmallChip(
                                                    'Đã gọi 115',
                                                    AppColors.danger,
                                                    AppColors.dangerLight,
                                                    icon: Icons
                                                        .local_hospital_rounded,
                                                  ),
                                                if (ps.remeasureRequested)
                                                  _buildSmallChip(
                                                    'Yêu cầu đo lại sinh tồn',
                                                    AppColors.warning,
                                                    const Color(0xFFFEF3C7),
                                                    icon: Icons
                                                        .monitor_heart_outlined,
                                                  ),
                                              ],
                                            ),
                                          ],
                                          if (ps.verificationStatus != null) ...[
                                            const SizedBox(height: 8),
                                            Text(
                                              'Xác minh đồng hồ: ${_verificationStatusLabel(ps.verificationStatus)}',
                                              style: TextStyle(
                                                fontSize: 12.5,
                                                fontWeight: FontWeight.w700,
                                                color: _verificationStatusColor(
                                                  ps.verificationStatus,
                                                ),
                                              ),
                                            ),
                                          ],
                                          if (ps.confirmQuestions
                                              .isNotEmpty) ...[
                                            const SizedBox(height: 6),
                                            ...ps.confirmQuestions
                                                .asMap()
                                                .entries
                                                .map(
                                                  (MapEntry<int, String> q) =>
                                                      Text(
                                                    '  ${q.key + 1}. ${q.value}',
                                                    style: const TextStyle(
                                                      fontSize: 12.2,
                                                      color: AppColors
                                                          .textSecondary,
                                                      height: 1.35,
                                                    ),
                                                  ),
                                                ),
                                          ],
                                          if (ps.elderConfirmReply != null &&
                                              ps.elderConfirmReply!
                                                  .trim()
                                                  .isNotEmpty) ...[
                                            const SizedBox(height: 6),
                                            Text(
                                              'Phản hồi của bác: "${ps.elderConfirmReply!.trim()}"',
                                              style: const TextStyle(
                                                fontSize: 12.6,
                                                fontWeight: FontWeight.w700,
                                                color: AppColors.textPrimary,
                                              ),
                                            ),
                                          ],
                                          if (ps.falseAlarmReason != null &&
                                              ps.falseAlarmReason!
                                                  .trim()
                                                  .isNotEmpty) ...[
                                            const SizedBox(height: 6),
                                            Text(
                                              'Lý do báo động giả: ${ps.falseAlarmReason!.trim()}',
                                              style: const TextStyle(
                                                fontSize: 12.5,
                                                color: AppColors.textPrimary,
                                              ),
                                            ),
                                          ],
                                          if (ps.resolutionNotes != null &&
                                              ps.resolutionNotes!
                                                  .trim()
                                                  .isNotEmpty) ...[
                                            const SizedBox(height: 6),
                                            Container(
                                              width: double.infinity,
                                              padding: const EdgeInsets.all(10),
                                              decoration: BoxDecoration(
                                                color: Colors.white,
                                                borderRadius:
                                                    BorderRadius.circular(10),
                                                border: Border.all(
                                                  color: AppColors.cardBorder,
                                                ),
                                              ),
                                              child: Text(
                                                'Kết luận: ${ps.resolutionNotes!.trim()}',
                                                style: const TextStyle(
                                                  fontSize: 12.6,
                                                  color: AppColors.textPrimary,
                                                  height: 1.38,
                                                ),
                                              ),
                                            ),
                                          ],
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
              ),
            ),

            // Khối 6: Thanh thao tác nhanh ở chân màn hình
            Container(
              padding: const EdgeInsets.fromLTRB(20, 10, 20, 16),
              decoration: const BoxDecoration(
                color: AppColors.card,
                border: Border(
                  top: BorderSide(color: AppColors.cardBorder),
                ),
              ),
              child: SafeArea(
                top: false,
                child: Row(
                  children: [
                    Expanded(
                      child: SizedBox(
                        height: 44,
                        child: ElevatedButton.icon(
                          key: const ValueKey<String>(
                            'incident-detail-open-camera',
                          ),
                          onPressed: () => _openCamera(
                            elderId.isEmpty ? null : elderId,
                            elderName,
                          ),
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
                            'Xem Camera trực tiếp',
                            style: TextStyle(fontWeight: FontWeight.w700),
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    SizedBox(
                      height: 44,
                      child: OutlinedButton(
                        onPressed: () => Navigator.of(context).pop(),
                        style: OutlinedButton.styleFrom(
                          foregroundColor: AppColors.textSecondary,
                          side: const BorderSide(color: AppColors.cardBorder),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(12),
                          ),
                        ),
                        child: const Text(
                          'Đóng',
                          style: TextStyle(fontWeight: FontWeight.w700),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
        );
      },
    );
  }
}

class _VitalMiniTile extends StatelessWidget {
  const _VitalMiniTile({
    required this.label,
    required this.value,
    this.highlight = false,
  });

  final String label;
  final String value;
  final bool highlight;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(
          color: highlight
              ? AppColors.danger.withValues(alpha: 0.4)
              : AppColors.cardBorder,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: const TextStyle(
              fontSize: 11,
              color: AppColors.textSecondary,
            ),
          ),
          const SizedBox(height: 3),
          Text(
            value,
            style: TextStyle(
              fontSize: 14,
              fontWeight: FontWeight.w800,
              color: highlight ? AppColors.danger : AppColors.textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}
