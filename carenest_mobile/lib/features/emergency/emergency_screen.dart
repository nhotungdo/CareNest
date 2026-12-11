import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/emergency/incident_report_screen.dart';
import 'package:carenest_mobile/shared/widgets/sos_button.dart';

/// Màn hình cảnh báo và hỗ trợ khẩn cấp SOS dành cho Người giám hộ & Người cao tuổi trên điện thoại.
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
  bool _sending = false;
  bool _replying = false;
  String? _error;
  List<ElderSummary> _elders = <ElderSummary>[];
  ElderSummary? _selectedElder;
  EmergencyAlertResult? _lastAlert;
  PendingVerification? _pendingVerification;
  List<EmergencyDispatchSummary> _dispatchLogs = <EmergencyDispatchSummary>[];

  Timer? _checkTimer;
  int? _checkSecondsLeft;

  @override
  void initState() {
    super.initState();
    _loadElders();
  }

  @override
  void dispose() {
    _checkTimer?.cancel();
    super.dispose();
  }

  Future<void> _loadElders() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final List<ElderSummary> list = await _service.fetchMyElders();
      if (!mounted) return;
      final ElderSummary? first = list.isNotEmpty ? list.first : null;
      EmergencyAlertResult? latest;
      PendingVerification? pending;
      List<EmergencyDispatchSummary> dispatches = <EmergencyDispatchSummary>[];
      if (first != null) {
        try {
          latest = await _service.fetchLatestAlert(first.id);
        } catch (_) {}
        try {
          pending = await _service.fetchPendingVerification(first.id);
        } catch (_) {}
        if (latest != null) {
          try {
            dispatches = await _service.fetchDispatchLogs(latest.id);
          } catch (_) {}
        }
      }
      if (!mounted) return;
      setState(() {
        _elders = list;
        _selectedElder = first;
        _lastAlert = latest;
        _pendingVerification = pending;
        _dispatchLogs = dispatches;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(
        () => _error = 'Không tải được hồ sơ người cao tuổi từ máy chủ.',
      );
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _trigger({
    String triggerSource = 'WATCH_SOS',
    bool watchVoiceAsked = false,
  }) async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null || _sending) return;

    setState(() {
      _sending = true;
      _error = null;
    });
    try {
      final EmergencyAlertResult res = await _service.triggerSosAlert(
        elderId: elder.id,
        triggerSource: triggerSource,
        watchVoiceAsked: watchVoiceAsked,
        elderRespondedOnWatch: false,
      );
      if (!mounted) return;
      setState(() => _lastAlert = res);
      final String msg = res.deduplicated
          ? 'Đã gộp vào cảnh báo đang mở (×${res.occurrenceCount} lần trong 120s).'
          : 'Đã phát tín hiệu khẩn cấp tới Trạm trực Staff!';
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(SnackBar(content: Text(msg)));
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _error = 'Không kết nối được Backend khi gửi SOS.');
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  Future<void> _replyVerification(String outcome) async {
    final PendingVerification? pending = _pendingVerification;
    if (pending == null || _replying) return;

    setState(() {
      _replying = true;
      _error = null;
    });
    try {
      await _service.replyVoiceVerification(
        alertId: pending.alertId,
        outcome: outcome,
        replyText: outcome == 'SAFE'
            ? 'Tôi ổn (xác nhận từ ứng dụng CareNest)'
            : 'Cần hỗ trợ khẩn cấp ngay! (từ ứng dụng CareNest)',
      );
      if (!mounted) return;
      setState(() => _pendingVerification = null);
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            content: Text(
              outcome == 'SAFE'
                  ? 'Đã gửi xác nhận: TÔI ỔN tới Staff.'
                  : 'Đã gửi yêu cầu CẦN GIÚP KHẨN CẤP tới Staff!',
            ),
          ),
        );
      await _refreshLatest();
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _error = 'Không gửi được phản hồi xác minh.');
    } finally {
      if (mounted) setState(() => _replying = false);
    }
  }

  Future<void> _refreshLatest() async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null) return;
    try {
      final EmergencyAlertResult? latest =
          await _service.fetchLatestAlert(elder.id);
      final PendingVerification? pending =
          await _service.fetchPendingVerification(elder.id);
      List<EmergencyDispatchSummary> dispatches = <EmergencyDispatchSummary>[];
      if (latest != null) {
        try {
          dispatches = await _service.fetchDispatchLogs(latest.id);
        } catch (_) {}
      }
      if (!mounted) return;
      setState(() {
        _lastAlert = latest;
        _pendingVerification = pending;
        _dispatchLogs = dispatches;
      });
    } catch (_) {}
  }

  void _startNoResponseCountdown() {
    _checkTimer?.cancel();
    setState(() => _checkSecondsLeft = 10);
    _checkTimer = Timer.periodic(const Duration(seconds: 1), (Timer t) {
      if (!mounted) {
        t.cancel();
        return;
      }
      final int left = (_checkSecondsLeft ?? 1) - 1;
      if (left <= 0) {
        t.cancel();
        setState(() => _checkSecondsLeft = null);
        _trigger(triggerSource: 'NO_RESPONSE', watchVoiceAsked: true);
      } else {
        setState(() => _checkSecondsLeft = left);
      }
    });
  }

  void _cancelNoResponse() {
    _checkTimer?.cancel();
    setState(() => _checkSecondsLeft = null);
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Đã xác nhận "Tôi ổn" — hủy cảnh báo.')),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: const Text('Cảnh báo khẩn cấp', style: AppTextStyles.heading2),
        actions: [
          if (_selectedElder != null)
            IconButton(
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => IncidentReportScreen(
                      elder: _selectedElder!,
                      emergencyService: _service,
                    ),
                  ),
                );
              },
              icon: const Icon(Icons.history_rounded),
              tooltip: 'Báo cáo & Lịch sử sự cố',
            ),
          IconButton(
            onPressed: _refreshLatest,
            icon: const Icon(Icons.refresh_rounded),
            tooltip: 'Cập nhật trạng thái từ Trạm trực',
          ),
        ],
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          children: [
            const Icon(
              Icons.warning_amber_rounded,
              size: 64,
              color: AppColors.danger,
            ),
            const SizedBox(height: 12),
            const Text(
              'Phát tín hiệu khẩn cấp SOS trực tiếp tới Trạm trực Staff (Realtime) và theo dõi điều phối 115.',
              textAlign: TextAlign.center,
              style: AppTextStyles.body,
            ),
            const SizedBox(height: 16),
            if (_loading)
              const Padding(
                padding: EdgeInsets.all(16),
                child: CircularProgressIndicator(),
              )
            else if (_elders.isNotEmpty) ...[
              DropdownButtonFormField<String>(
                initialValue: _selectedElder?.id,
                isExpanded: true,
                decoration: const InputDecoration(
                  labelText: 'Người cao tuổi',
                  border: OutlineInputBorder(),
                ),
                items: _elders
                    .map(
                      (ElderSummary e) => DropdownMenuItem<String>(
                        value: e.id,
                        child: Text(e.fullName),
                      ),
                    )
                    .toList(),
                onChanged: (String? id) {
                  if (id == null) return;
                  final ElderSummary chosen =
                      _elders.firstWhere((ElderSummary e) => e.id == id);
                  setState(() => _selectedElder = chosen);
                  _refreshLatest();
                },
              ),
              const SizedBox(height: 16),

              // Thẻ câu hỏi xác minh đang chờ từ Staff Web
              if (_pendingVerification != null) ...[
                Card(
                  color: const Color(0xFFFFFBEB),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                    side: const BorderSide(color: Color(0xFFF59E0B), width: 1.5),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            const Icon(
                              Icons.record_voice_over_rounded,
                              color: Color(0xFFD97706),
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                'Yêu cầu xác minh từ Staff${_pendingVerification!.staffName != null ? ' (${_pendingVerification!.staffName})' : ''}',
                                style: const TextStyle(
                                  fontWeight: FontWeight.w700,
                                  fontSize: 14,
                                ),
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        ..._pendingVerification!.questions.asMap().entries.map(
                              (MapEntry<int, String> entry) => Padding(
                                padding: const EdgeInsets.only(bottom: 4),
                                child: Text(
                                  '${entry.key + 1}. ${entry.value}',
                                  style: const TextStyle(fontSize: 13.5),
                                ),
                              ),
                            ),
                        const SizedBox(height: 12),
                        Row(
                          children: [
                            Expanded(
                              child: ElevatedButton.icon(
                                onPressed: _replying
                                    ? null
                                    : () => _replyVerification('SAFE'),
                                style: ElevatedButton.styleFrom(
                                  backgroundColor: const Color(0xFF16A34A),
                                  foregroundColor: Colors.white,
                                ),
                                icon: const Icon(Icons.check_rounded, size: 18),
                                label: const Text('TÔI ỔN'),
                              ),
                            ),
                            const SizedBox(width: 10),
                            Expanded(
                              child: ElevatedButton.icon(
                                onPressed: _replying
                                    ? null
                                    : () => _replyVerification('NEED_HELP'),
                                style: ElevatedButton.styleFrom(
                                  backgroundColor: AppColors.danger,
                                  foregroundColor: Colors.white,
                                ),
                                icon: const Icon(Icons.emergency_rounded, size: 18),
                                label: const Text('CẦN GIÚP'),
                              ),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 14),
              ],

              SosButton(
                label: _sending
                    ? 'Đang phát tín hiệu SOS...'
                    : 'Xác nhận phát tín hiệu SOS',
                onPressed: _sending ? () {} : () => _trigger(),
              ),
              const SizedBox(height: 12),
              if (_checkSecondsLeft != null)
                SizedBox(
                  width: double.infinity,
                  height: 48,
                  child: ElevatedButton.icon(
                    onPressed: _cancelNoResponse,
                    style: ElevatedButton.styleFrom(
                      backgroundColor: Colors.green,
                      foregroundColor: Colors.white,
                    ),
                    icon: const Icon(Icons.check_circle_outline),
                    label: Text('Tôi ổn — Hủy đếm ngược (${_checkSecondsLeft}s)'),
                  ),
                )
              else
                SizedBox(
                  width: double.infinity,
                  height: 44,
                  child: OutlinedButton.icon(
                    onPressed: _startNoResponseCountdown,
                    icon: const Icon(Icons.timer_outlined),
                    label: const Text('Hỏi thăm Không phản hồi (10s)'),
                  ),
                ),
            ],
            if (_error != null) ...[
              const SizedBox(height: 14),
              Text(
                _error!,
                textAlign: TextAlign.center,
                style: const TextStyle(color: AppColors.danger),
              ),
            ],
            if (_dispatchLogs.isNotEmpty) ...[
              const SizedBox(height: 16),
              ..._dispatchLogs.map(
                (EmergencyDispatchSummary log) => Card(
                  color: const Color(0xFFFEF2F2),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                    side: const BorderSide(color: AppColors.danger, width: 1.5),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            const Icon(
                              Icons.local_hospital_rounded,
                              color: AppColors.danger,
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                'Đã điều phối cấp cứu ${log.dispatchHotline}',
                                style: const TextStyle(
                                  fontWeight: FontWeight.w800,
                                  color: AppColors.danger,
                                  fontSize: 15,
                                ),
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 6),
                        if (log.dispatchUnit != null)
                          Text('Đơn vị: ${log.dispatchUnit}'),
                        if (log.elderAddressSnapshot != null)
                          Text('Địa chỉ: ${log.elderAddressSnapshot}'),
                        if (log.symptomsNote != null &&
                            log.symptomsNote!.isNotEmpty)
                          Text('Ghi chú: ${log.symptomsNote}'),
                        if (log.staffName != null)
                          Text('Nhân viên điều phối: ${log.staffName}'),
                      ],
                    ),
                  ),
                ),
              ),
            ],
            if (_lastAlert != null) ...[
              const SizedBox(height: 14),
              Card(
                child: ListTile(
                  leading: Icon(
                    Icons.sensors_rounded,
                    color: _lastAlert!.alertStatus == 'RESOLVED'
                        ? Colors.green
                        : AppColors.danger,
                  ),
                  title: Text(_lastAlert!.statusLabelVi),
                  subtitle: Text(
                    'Nguồn: ${_lastAlert!.triggerSource}'
                    ' · Lần kích hoạt: ×${_lastAlert!.occurrenceCount}'
                    '${_lastAlert!.acknowledgedByStaffName != null ? '\nStaff xử lý: ${_lastAlert!.acknowledgedByStaffName}' : (_lastAlert!.assignedStaffName != null ? '\nStaff phụ trách: ${_lastAlert!.assignedStaffName}' : '')}',
                  ),
                  trailing: const Icon(Icons.chevron_right_rounded),
                  onTap: _selectedElder == null
                      ? null
                      : () {
                          Navigator.of(context).push(
                            MaterialPageRoute<void>(
                              builder: (_) => IncidentReportScreen(
                                elder: _selectedElder!,
                                emergencyService: _service,
                              ),
                            ),
                          );
                        },
                ),
              ),
              if (_selectedElder != null) ...[
                const SizedBox(height: 10),
                SizedBox(
                  width: double.infinity,
                  height: 44,
                  child: OutlinedButton.icon(
                    onPressed: () {
                      Navigator.of(context).push(
                        MaterialPageRoute<void>(
                          builder: (_) => IncidentReportScreen(
                            elder: _selectedElder!,
                            emergencyService: _service,
                          ),
                        ),
                      );
                    },
                    icon: const Icon(Icons.assignment_outlined),
                    label: const Text('Xem báo cáo & Lịch sử sự cố'),
                  ),
                ),
              ],
            ],
          ],
        ),
      ),
    );
  }
}
