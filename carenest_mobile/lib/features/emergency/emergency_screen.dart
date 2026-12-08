import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/shared/widgets/sos_button.dart';

/// Màn hình cảnh báo và hỗ trợ khẩn cấp SOS (kết nối trực tiếp POST /api/v1/emergency-alerts/sos).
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
  String? _error;
  List<ElderSummary> _elders = <ElderSummary>[];
  ElderSummary? _selectedElder;
  EmergencyAlertResult? _lastAlert;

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
      if (first != null) {
        try {
          latest = await _service.fetchLatestAlert(first.id);
        } catch (_) {}
      }
      if (!mounted) return;
      setState(() {
        _elders = list;
        _selectedElder = first;
        _lastAlert = latest;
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

  Future<void> _refreshLatest() async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null) return;
    try {
      final EmergencyAlertResult? latest =
          await _service.fetchLatestAlert(elder.id);
      if (!mounted) return;
      setState(() => _lastAlert = latest);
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
              'Phát tín hiệu khẩn cấp SOS trực tiếp tới Trạm trực Staff (Realtime SSE) và người thân.',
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
              const SizedBox(height: 18),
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
            if (_lastAlert != null) ...[
              const SizedBox(height: 18),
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
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
