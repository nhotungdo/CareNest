import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/booking/booking_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';

class _VitalPoint {
  const _VitalPoint({
    required this.measuredAt,
    required this.heartRate,
    required this.spo2,
    this.systolic,
    this.diastolic,
    this.isAbnormal = false,
  });

  final DateTime measuredAt;
  final int? heartRate;
  final int? spo2;
  final int? systolic;
  final int? diastolic;
  final bool isAbnormal;
}

/// Màn hình Chi tiết Đồng hồ AI (Tab "Chỉ số" & màn hình chi tiết) + UC-14 Lịch sử & Biểu đồ.
class HealthScreen extends StatefulWidget {
  const HealthScreen({
    super.key,
    this.elderId,
    this.elderName = 'Bà Nguyễn Thị Lan',
    this.isSoloElder = false,
    this.onBackToHome,
  });

  final String? elderId;
  final String elderName;
  final bool isSoloElder;
  final VoidCallback? onBackToHome;

  @override
  State<HealthScreen> createState() => _HealthScreenState();
}

class _HealthScreenState extends State<HealthScreen> {
  String _range = 'today'; // today | 7d | 30d
  bool _loading = false;
  String? _error;
  String? _resolvedElderId;
  List<_VitalPoint> _records = const <_VitalPoint>[];
  int? _batteryLevel;
  String? _watchStatus;
  int _hrLow = 50;
  int _hrHigh = 120;
  int _spo2Min = 92;
  Timer? _pollTimer;

  bool get _isAuthed => CareNestSession.instance.isAuthenticated;

  @override
  void initState() {
    super.initState();
    if (_isAuthed) {
      _loadVitals();
      _pollTimer = Timer.periodic(
        const Duration(seconds: 5),
        (_) => _loadVitals(silent: true),
      );
    }
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    super.dispose();
  }

  String _isoLocal(DateTime dt) =>
      dt.toIso8601String().split('.').first;

  Future<void> _loadVitals({bool silent = false}) async {
    if (!_isAuthed) return;
    if (!silent) {
      setState(() {
        _loading = true;
        _error = null;
      });
    }
    try {
      String? elderId = widget.elderId ?? _resolvedElderId;
      if (elderId == null || elderId.isEmpty) {
        final List<ElderProfileModel> elders =
            await CareNestSession.instance.listElders();
        if (elders.isNotEmpty) {
          elderId = elders.first.id;
        }
      }
      if (elderId == null || elderId.isEmpty) {
        if (!mounted) return;
        setState(() {
          _loading = false;
          _records = const <_VitalPoint>[];
        });
        return;
      }
      _resolvedElderId = elderId;

      final DateTime now = DateTime.now();
      final DateTime from = switch (_range) {
        '7d' => now.subtract(const Duration(days: 7)),
        '30d' => now.subtract(const Duration(days: 30)),
        _ => DateTime(now.year, now.month, now.day),
      };

      final Map<String, dynamic> vitalRes = await CareNestSession
          .instance.apiClient
          .get(
        '/vital-records?elderId=$elderId&from=${_isoLocal(from)}&to=${_isoLocal(now)}&page=0&size=100',
      );
      final dynamic pageObj = vitalRes['data'] ?? vitalRes;
      final List<dynamic> items = (pageObj is Map<String, dynamic>
              ? pageObj['items'] as List<dynamic>?
              : null) ??
          <dynamic>[];

      final List<_VitalPoint> parsed = <_VitalPoint>[];
      for (final dynamic raw in items) {
        if (raw is! Map<String, dynamic>) continue;
        final DateTime? ts = DateTime.tryParse(
          (raw['measuredAt'] ?? raw['createdAt'] ?? '').toString(),
        );
        if (ts == null) continue;
        final int? hr = (raw['heartRate'] as num?)?.toInt();
        final int? spo2 = (raw['spo2'] as num?)?.toInt();
        final int? sys = (raw['bloodPressureSystolic'] as num?)?.toInt();
        final int? dia = (raw['bloodPressureDiastolic'] as num?)?.toInt();
        final bool abnormal =
            (raw['isViolated'] as bool?) ?? (raw['isAbnormal'] as bool?) ?? false;
        parsed.add(
          _VitalPoint(
            measuredAt: ts,
            heartRate: hr,
            spo2: spo2,
            systolic: sys,
            diastolic: dia,
            isAbnormal: abnormal,
          ),
        );
      }

      int? battery;
      String? watchStatus;
      int hrLow = _hrLow;
      int hrHigh = _hrHigh;
      int spo2Min = _spo2Min;
      try {
        final Map<String, dynamic> watchRes = await CareNestSession
            .instance.apiClient
            .get('/smartwatches?elderId=$elderId&page=0&size=10');
        final dynamic watchPage = watchRes['data'] ?? watchRes;
        final List<dynamic> watches = (watchPage is Map<String, dynamic>
                ? watchPage['items'] as List<dynamic>?
                : null) ??
            <dynamic>[];
        if (watches.isNotEmpty && watches.first is Map<String, dynamic>) {
          final Map<String, dynamic> w = watches.first as Map<String, dynamic>;
          battery = (w['batteryPercent'] as num?)?.toInt() ??
              (w['batteryLevel'] as num?)?.toInt();
          final bool? isConn = w['isConnected'] as bool?;
          watchStatus = isConn == null
              ? w['status']?.toString()
              : (isConn ? 'ONLINE' : 'OFFLINE');
          hrLow = (w['minHeartRateSetup'] as num?)?.toInt() ??
              (w['hrLowThreshold'] as num?)?.toInt() ??
              hrLow;
          hrHigh = (w['maxHeartRateSetup'] as num?)?.toInt() ??
              (w['hrHighThreshold'] as num?)?.toInt() ??
              hrHigh;
          spo2Min = (w['minSpo2Setup'] as num?)?.toInt() ??
              (w['spo2MinThreshold'] as num?)?.toInt() ??
              spo2Min;
        }
      } catch (_) {
        // Ignore smartwatch metadata failure
      }

      if (!mounted) return;
      setState(() {
        _records = parsed;
        _batteryLevel = battery;
        _watchStatus = watchStatus;
        _hrLow = hrLow;
        _hrHigh = hrHigh;
        _spo2Min = spo2Min;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = e.toString();
      });
    }
  }

  String _formatTime(DateTime dt) {
    final String hh = dt.hour.toString().padLeft(2, '0');
    final String mm = dt.minute.toString().padLeft(2, '0');
    final String dd = dt.day.toString().padLeft(2, '0');
    final String mo = dt.month.toString().padLeft(2, '0');
    return '$hh:$mm $dd/$mo';
  }

  @override
  Widget build(BuildContext context) {
    final String elderName = widget.elderName;
    final bool isSoloElder = widget.isSoloElder;
    final VoidCallback? onBackToHome = widget.onBackToHome;

    final _VitalPoint? latest = _records.isNotEmpty ? _records.first : null;
    final String hrText = latest?.heartRate?.toString() ?? (_isAuthed ? '--' : '76');
    final String spo2Text = latest?.spo2 != null
        ? '${latest!.spo2}%'
        : (_isAuthed ? '--' : '98%');

    final bool hrOut = latest?.heartRate != null &&
        (latest!.heartRate! < _hrLow || latest.heartRate! > _hrHigh);
    final bool spo2Out = latest?.spo2 != null && latest!.spo2! < _spo2Min;
    final bool anyAbnormal = (latest?.isAbnormal ?? false) || hrOut || spo2Out;

    final String pinText = _batteryLevel != null ? 'Pin $_batteryLevel%' : 'Pin 84%';
    final String watchSubtitle = latest != null
        ? 'Đo lúc ${_formatTime(latest.measuredAt)}'
        : (_isAuthed ? 'Chưa có dữ liệu trong khoảng này' : 'Đo liên tục · 19:02 hôm nay');
    final String watchStateLabel = _watchStatus == 'OFFLINE'
        ? 'CareWatch · Ngoại tuyến'
        : 'CareWatch · Đang đeo';
    final Widget content = Column(
      children: [
        Container(
          padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
          decoration: const BoxDecoration(
            color: AppColors.card,
            border: Border(
              bottom: BorderSide(color: Color(0x66BDC9C6)),
            ),
          ),
          child: Row(
            children: [
              InkWell(
                onTap: () {
                  if (onBackToHome != null) {
                    onBackToHome!();
                  } else {
                    Navigator.of(context).maybePop();
                  }
                },
                customBorder: const CircleBorder(),
                child: Container(
                  width: 42,
                  height: 42,
                  decoration: const BoxDecoration(
                    color: Color(0xFFF1F4F3),
                    shape: BoxShape.circle,
                  ),
                  child: const Icon(
                    Icons.arrow_back_rounded,
                    size: 20,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      isSoloElder ? 'Đồng hồ của tôi' : 'Chi tiết Đồng hồ',
                      style: const TextStyle(
                        fontSize: 20,
                        fontWeight: FontWeight.w700,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      elderName,
                      style: const TextStyle(
                        fontSize: 12.5,
                        fontWeight: FontWeight.w500,
                        color: AppColors.textSecondary,
                      ),
                    ),
                  ],
                ),
              ),
              if (_isAuthed)
                IconButton(
                  onPressed: _loading ? null : _loadVitals,
                  tooltip: 'Làm mới chỉ số',
                  icon: _loading
                      ? const SizedBox(
                          width: 18,
                          height: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.refresh_rounded, size: 20),
                ),
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 5,
                ),
                decoration: BoxDecoration(
                  color: const Color(0xFFDCFCE7),
                  borderRadius: BorderRadius.circular(99),
                ),
                child: Text(
                  pinText,
                  style: const TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w700,
                    color: Color(0xFF15803D),
                  ),
                ),
              ),
            ],
          ),
        ),
        Expanded(
          child: RefreshIndicator(
            onRefresh: _loadVitals,
            child: SingleChildScrollView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(16),
              child: Center(
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 440),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      // 1. CareWatch AI Status Card
                      Container(
                        padding: const EdgeInsets.all(17),
                        decoration: BoxDecoration(
                          color: AppColors.card,
                          borderRadius: BorderRadius.circular(20),
                          border: Border.all(color: AppColors.cardBorder),
                        ),
                        child: Column(
                          children: [
                            Row(
                              children: [
                                Container(
                                  width: 48,
                                  height: 48,
                                  decoration: BoxDecoration(
                                    color: AppColors.mintBadge,
                                    borderRadius: BorderRadius.circular(16),
                                  ),
                                  child: const Icon(
                                    Icons.watch_rounded,
                                    color: AppColors.primary,
                                    size: 24,
                                  ),
                                ),
                                const SizedBox(width: 12),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        watchStateLabel,
                                        style: const TextStyle(
                                          fontSize: 15.5,
                                          fontWeight: FontWeight.w700,
                                          color: AppColors.textPrimary,
                                        ),
                                      ),
                                      const SizedBox(height: 3),
                                      Text(
                                        watchSubtitle,
                                        style: const TextStyle(
                                          fontSize: 12.5,
                                          color: AppColors.textSecondary,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 10,
                                    vertical: 4,
                                  ),
                                  decoration: BoxDecoration(
                                    color: anyAbnormal
                                        ? const Color(0xFFFEE2E2)
                                        : const Color(0xFFDCFCE7),
                                    borderRadius: BorderRadius.circular(99),
                                  ),
                                  child: Text(
                                    anyAbnormal ? 'Vượt ngưỡng' : 'Ổn định',
                                    style: TextStyle(
                                      fontSize: 12,
                                      fontWeight: FontWeight.w700,
                                      color: anyAbnormal
                                          ? const Color(0xFFDC2626)
                                          : const Color(0xFF15803D),
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 12),
                            Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 12,
                                vertical: 10,
                              ),
                              decoration: BoxDecoration(
                                color: const Color(0xFFF1F4F3),
                                borderRadius: BorderRadius.circular(14),
                              ),
                              child: const Row(
                                children: [
                                  Icon(
                                    Icons.verified_user_outlined,
                                    size: 18,
                                    color: AppColors.primary,
                                  ),
                                  SizedBox(width: 8),
                                  Expanded(
                                    child: Text(
                                      'Tự động báo Staff trực camera khi chỉ số vượt ngưỡng an toàn.',
                                      style: TextStyle(
                                        fontSize: 12.5,
                                        fontWeight: FontWeight.w500,
                                        color: AppColors.textSecondary,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 18),

                      // 2. 4 Health Vitals Grid
                      const Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          Expanded(
                            child: Text(
                              'Chỉ số sức khỏe',
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                fontSize: 17,
                                fontWeight: FontWeight.w700,
                                color: AppColors.textPrimary,
                              ),
                            ),
                          ),
                          SizedBox(width: 8),
                          Text(
                            'Cập nhật vừa xong',
                            style: TextStyle(
                              fontSize: 12.5,
                              fontWeight: FontWeight.w600,
                              color: AppColors.primary,
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      GridView(
                        shrinkWrap: true,
                        physics: const NeverScrollableScrollPhysics(),
                        gridDelegate:
                            const SliverGridDelegateWithFixedCrossAxisCount(
                          crossAxisCount: 2,
                          mainAxisSpacing: 12,
                          crossAxisSpacing: 12,
                          mainAxisExtent: 124,
                        ),
                        children: [
                          _VitalCard(
                            title: 'Nhịp tim',
                            icon: Icons.favorite_rounded,
                            iconColor: const Color(0xFFDC2626),
                            value: hrText,
                            unit: 'bpm',
                            status: hrOut ? 'Vượt ngưỡng' : 'Bình thường',
                            statusColor: hrOut
                                ? const Color(0xFFDC2626)
                                : const Color(0xFF15803D),
                          ),
                          _VitalCard(
                            title: 'Oxy máu',
                            icon: Icons.water_drop_outlined,
                            iconColor: AppColors.primary,
                            value: spo2Text,
                            status: spo2Out ? 'SpO2 · Thấp' : 'SpO2 · Tốt',
                            statusColor: spo2Out
                                ? const Color(0xFFDC2626)
                                : AppColors.textSecondary,
                          ),
                        ],
                      ),
                      const SizedBox(height: 18),

                      if (_isAuthed) ...[
                        _VitalHistorySection(
                          range: _range,
                          loading: _loading,
                          error: _error,
                          records: _records,
                          hrLow: _hrLow,
                          hrHigh: _hrHigh,
                          spo2Min: _spo2Min,
                          formatTime: _formatTime,
                          onSelectRange: (String r) {
                            if (_range == r) return;
                            setState(() => _range = r);
                            _loadVitals();
                          },
                        ),
                        const SizedBox(height: 18),
                      ],

                    // 3. AI Companion & Voice Activity on Watch
                    Container(
                      padding: const EdgeInsets.all(17),
                      decoration: BoxDecoration(
                        color: AppColors.card,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: AppColors.cardBorder),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Row(
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              const Expanded(
                                child: Text(
                                  'Hoạt động Trợ lý AI',
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    fontSize: 16,
                                    fontWeight: FontWeight.w700,
                                    color: AppColors.textPrimary,
                                  ),
                                ),
                              ),
                              const SizedBox(width: 8),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                  vertical: 4,
                                ),
                                decoration: BoxDecoration(
                                  color: AppColors.mintBadge,
                                  borderRadius: BorderRadius.circular(99),
                                ),
                                child: const Text(
                                  'Giọng nói',
                                  style: TextStyle(
                                    fontSize: 12,
                                    fontWeight: FontWeight.w700,
                                    color: AppColors.primary,
                                  ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 12),
                          Container(
                            padding: const EdgeInsets.all(13),
                            decoration: BoxDecoration(
                              color: const Color(0xFFF1F4F3),
                              borderRadius: BorderRadius.circular(16),
                            ),
                            child: Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                const Icon(
                                  Icons.record_voice_over_outlined,
                                  size: 20,
                                  color: AppColors.primary,
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      const Text(
                                        '08:30 · AI nhắc uống thuốc & tâm sự',
                                        style: TextStyle(
                                          fontSize: 13.5,
                                          fontWeight: FontWeight.w700,
                                          color: AppColors.textPrimary,
                                        ),
                                      ),
                                      const SizedBox(height: 4),
                                      Text(
                                        isSoloElder
                                            ? 'Bạn đã xác nhận uống thuốc huyết áp buổi sáng qua đồng hồ.'
                                            : 'Bà Lan đã xác nhận uống thuốc huyết áp buổi sáng.',
                                        style: const TextStyle(
                                          fontSize: 13,
                                          color: AppColors.textSecondary,
                                          height: 1.35,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(height: 10),
                          InkWell(
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => BookingScreen(
                                    elderName: elderName,
                                    isSoloElder: isSoloElder,
                                  ),
                                ),
                              );
                            },
                            borderRadius: BorderRadius.circular(16),
                            child: Container(
                              padding: const EdgeInsets.all(13),
                              decoration: BoxDecoration(
                                color: isSoloElder
                                    ? const Color(0xFFF0FDFA)
                                    : const Color(0xFFFFF8F3),
                                borderRadius: BorderRadius.circular(16),
                                border: Border.all(
                                  color: isSoloElder
                                      ? const Color(0xFF99F6E4)
                                      : const Color(0xFFFED7AA),
                                ),
                              ),
                              child: Row(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Icon(
                                    Icons.mic_none_rounded,
                                    size: 20,
                                    color: isSoloElder
                                        ? AppColors.primary
                                        : const Color(0xFFC2410C),
                                  ),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          isSoloElder
                                              ? '14:15 · Đặt dịch vụ trực tiếp bằng giọng nói'
                                              : '14:15 · Yêu cầu đặt dịch vụ bằng giọng nói',
                                          style: const TextStyle(
                                            fontSize: 13.5,
                                            fontWeight: FontWeight.w700,
                                            color: AppColors.textPrimary,
                                          ),
                                        ),
                                        const SizedBox(height: 4),
                                        Text(
                                          isSoloElder
                                              ? '“Nhờ người tắm rửa chiều mai 14:00” · Đã tự động đặt lịch (không cần chờ duyệt).'
                                              : '“Nhờ người tắm rửa chiều mai 14:00” · Đã gửi Gia đình duyệt.',
                                          style: const TextStyle(
                                            fontSize: 13,
                                            color: AppColors.textSecondary,
                                            height: 1.35,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
          ),
        ),
      ],
    );

    if (onBackToHome != null) {
      return content;
    }

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(child: content),
    );
  }
}

class _VitalCard extends StatelessWidget {
  const _VitalCard({
    required this.title,
    required this.icon,
    required this.iconColor,
    required this.value,
    this.unit,
    required this.status,
    required this.statusColor,
  });

  final String title;
  final IconData icon;
  final Color iconColor;
  final String value;
  final String? unit;
  final String status;
  final Color statusColor;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Expanded(
                child: Text(
                  title,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    fontSize: 13.5,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textSecondary,
                  ),
                ),
              ),
              const SizedBox(width: 4),
              Icon(icon, size: 20, color: iconColor),
            ],
          ),
          Row(
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              Text(
                value,
                style: const TextStyle(
                  fontSize: 25,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimary,
                ),
              ),
              if (unit != null) ...[
                const SizedBox(width: 4),
                Text(
                  unit!,
                  style: const TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textSecondary,
                  ),
                ),
              ],
            ],
          ),
          Text(
            status,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              fontSize: 12.5,
              fontWeight: FontWeight.w600,
              color: statusColor,
            ),
          ),
        ],
      ),
    );
  }
}

class _VitalHistorySection extends StatelessWidget {
  const _VitalHistorySection({
    required this.range,
    required this.loading,
    required this.error,
    required this.records,
    required this.hrLow,
    required this.hrHigh,
    required this.spo2Min,
    required this.formatTime,
    required this.onSelectRange,
  });

  final String range;
  final bool loading;
  final String? error;
  final List<_VitalPoint> records;
  final int hrLow;
  final int hrHigh;
  final int spo2Min;
  final String Function(DateTime) formatTime;
  final ValueChanged<String> onSelectRange;

  @override
  Widget build(BuildContext context) {
    final List<int> hrs = records
        .map((r) => r.heartRate)
        .whereType<int>()
        .toList();
    final List<int> spo2s = records
        .map((r) => r.spo2)
        .whereType<int>()
        .toList();

    final String hrAvg = hrs.isNotEmpty
        ? (hrs.reduce((a, b) => a + b) / hrs.length).round().toString()
        : '--';
    final String hrMinMax = hrs.isNotEmpty
        ? '${hrs.reduce(math.min)}–${hrs.reduce(math.max)}'
        : '--';
    final String spo2Avg = spo2s.isNotEmpty
        ? '${(spo2s.reduce((a, b) => a + b) / spo2s.length).round()}%'
        : '--';

    return Container(
      padding: const EdgeInsets.all(17),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              const Expanded(
                child: Text(
                  'Lịch sử chỉ số & Biểu đồ',
                  style: TextStyle(
                    fontSize: 16,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              Text(
                '${records.length} lần đo',
                style: const TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  color: AppColors.textSecondary,
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              _RangeChip(
                label: 'Hôm nay',
                selected: range == 'today',
                onTap: () => onSelectRange('today'),
              ),
              const SizedBox(width: 8),
              _RangeChip(
                label: '7 ngày',
                selected: range == '7d',
                onTap: () => onSelectRange('7d'),
              ),
              const SizedBox(width: 8),
              _RangeChip(
                label: '30 ngày',
                selected: range == '30d',
                onTap: () => onSelectRange('30d'),
              ),
            ],
          ),
          const SizedBox(height: 12),
          if (loading)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 20),
              child: Center(child: CircularProgressIndicator()),
            )
          else if (error != null)
            Text(
              'Không tải được lịch sử: $error',
              style: const TextStyle(
                fontSize: 12.5,
                color: Color(0xFFDC2626),
              ),
            )
          else if (records.isEmpty)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 14),
              child: Text(
                'Chưa có bản ghi sinh hiệu trong khoảng thời gian này.',
                style: TextStyle(
                  fontSize: 13,
                  color: AppColors.textSecondary,
                ),
              ),
            )
          else ...[
            Row(
              children: [
                Expanded(
                  child: _MiniStat(
                    label: 'TB Nhịp tim',
                    value: '$hrAvg bpm',
                    sub: 'Dao động $hrMinMax',
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _MiniStat(
                    label: 'TB SpO2',
                    value: spo2Avg,
                    sub: 'Ngưỡng ≥ $spo2Min%',
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            const _LegendDot(
              color: Color(0xFFDC2626),
              label: 'Nhịp tim (bpm)',
            ),
            const SizedBox(height: 6),
            SizedBox(
              height: 135,
              child: CustomPaint(
                painter: _VitalChartPainter(
                  values: records.reversed
                      .map((p) => p.heartRate?.toDouble())
                      .toList(),
                  minVal: 0,
                  maxVal: 150,
                  ticks: const <int>[0, 30, 60, 90, 120, 150],
                  color: const Color(0xFFDC2626),
                ),
                child: Container(),
              ),
            ),
            const SizedBox(height: 14),
            const _LegendDot(
              color: AppColors.primary,
              label: 'Oxy máu · SpO2 (%)',
            ),
            const SizedBox(height: 6),
            SizedBox(
              height: 115,
              child: CustomPaint(
                painter: _VitalChartPainter(
                  values: records.reversed
                      .map((p) => p.spo2?.toDouble())
                      .toList(),
                  minVal: 70,
                  maxVal: 100,
                  ticks: const <int>[70, 80, 90, 100],
                  color: AppColors.primary,
                ),
                child: Container(),
              ),
            ),
            const SizedBox(height: 12),
            const Divider(height: 1),
            const SizedBox(height: 8),
            ...records.take(6).map((r) {
              final bool hrWarn = r.heartRate != null &&
                  (r.heartRate! < hrLow || r.heartRate! > hrHigh);
              final bool spo2Warn = r.spo2 != null && r.spo2! < spo2Min;
              final bool warn = r.isAbnormal || hrWarn || spo2Warn;
              return Padding(
                padding: const EdgeInsets.symmetric(vertical: 5),
                child: Row(
                  children: [
                    Icon(
                      warn ? Icons.warning_amber_rounded : Icons.check_circle_outline,
                      size: 16,
                      color: warn
                          ? const Color(0xFFDC2626)
                          : const Color(0xFF15803D),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        formatTime(r.measuredAt),
                        style: const TextStyle(
                          fontSize: 12.5,
                          color: AppColors.textSecondary,
                        ),
                      ),
                    ),
                    Text(
                      '${r.heartRate ?? "--"} bpm · ${r.spo2 ?? "--"}%',
                      style: TextStyle(
                        fontSize: 13,
                        fontWeight: FontWeight.w700,
                        color: warn
                            ? const Color(0xFFDC2626)
                            : AppColors.textPrimary,
                      ),
                    ),
                  ],
                ),
              );
            }),
          ],
        ],
      ),
    );
  }
}

class _RangeChip extends StatelessWidget {
  const _RangeChip({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(99),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        decoration: BoxDecoration(
          color: selected ? AppColors.primary : const Color(0xFFF1F4F3),
          borderRadius: BorderRadius.circular(99),
        ),
        child: Text(
          label,
          style: TextStyle(
            fontSize: 12,
            fontWeight: FontWeight.w700,
            color: selected ? Colors.white : AppColors.textSecondary,
          ),
        ),
      ),
    );
  }
}

class _MiniStat extends StatelessWidget {
  const _MiniStat({
    required this.label,
    required this.value,
    required this.sub,
  });

  final String label;
  final String value;
  final String sub;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(
        color: const Color(0xFFF8FAFC),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: const TextStyle(
              fontSize: 11.5,
              color: AppColors.textSecondary,
            ),
          ),
          const SizedBox(height: 2),
          Text(
            value,
            style: const TextStyle(
              fontSize: 15,
              fontWeight: FontWeight.w800,
              color: AppColors.textPrimary,
            ),
          ),
          Text(
            sub,
            style: const TextStyle(
              fontSize: 11,
              color: AppColors.textSecondary,
            ),
          ),
        ],
      ),
    );
  }
}

class _LegendDot extends StatelessWidget {
  const _LegendDot({required this.color, required this.label});

  final Color color;
  final String label;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: 8,
          height: 8,
          decoration: BoxDecoration(color: color, shape: BoxShape.circle),
        ),
        const SizedBox(width: 5),
        Text(
          label,
          style: const TextStyle(fontSize: 11.5, color: AppColors.textSecondary),
        ),
      ],
    );
  }
}

class _VitalChartPainter extends CustomPainter {
  _VitalChartPainter({
    required this.values,
    required this.minVal,
    required this.maxVal,
    required this.ticks,
    required this.color,
  });

  final List<double?> values;
  final double minVal;
  final double maxVal;
  final List<int> ticks;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    const double leftGutter = 32;
    const double topPad = 8;
    const double bottomPad = 8;
    final double plotW = size.width - leftGutter - 6;
    final double plotH = size.height - topPad - bottomPad;

    final Paint gridPaint = Paint()
      ..color = const Color(0xFFE2E8F0)
      ..strokeWidth = 1;

    double yFor(double v) {
      final double norm = ((v - minVal) / (maxVal - minVal)).clamp(0.0, 1.0);
      return topPad + plotH - norm * plotH;
    }

    for (final int tick in ticks) {
      final double y = yFor(tick.toDouble());
      canvas.drawLine(
        Offset(leftGutter, y),
        Offset(leftGutter + plotW, y),
        gridPaint,
      );
      final TextPainter tp = TextPainter(
        text: TextSpan(
          text: '$tick',
          style: const TextStyle(
            fontSize: 10,
            color: AppColors.textSecondary,
            fontWeight: FontWeight.w500,
          ),
        ),
        textDirection: TextDirection.ltr,
      )..layout();
      tp.paint(
        canvas,
        Offset(leftGutter - tp.width - 6, y - tp.height / 2),
      );
    }

    if (values.isEmpty) return;

    final Paint linePaint = Paint()
      ..color = color
      ..strokeWidth = 2.2
      ..style = PaintingStyle.stroke;
    final Paint dotPaint = Paint()
      ..color = color
      ..style = PaintingStyle.fill;

    final Path path = Path();
    bool started = false;
    final int n = values.length;
    for (int i = 0; i < n; i++) {
      final double? v = values[i];
      if (v == null) continue;
      final double x =
          leftGutter + (n == 1 ? plotW / 2 : (i / (n - 1)) * plotW);
      final double y = yFor(v);
      if (!started) {
        path.moveTo(x, y);
        started = true;
      } else {
        path.lineTo(x, y);
      }
      canvas.drawCircle(Offset(x, y), 3.0, dotPaint);
    }
    if (started) {
      canvas.drawPath(path, linePaint);
    }
  }

  @override
  bool shouldRepaint(covariant _VitalChartPainter oldDelegate) =>
      oldDelegate.values != values || oldDelegate.color != color;
}
