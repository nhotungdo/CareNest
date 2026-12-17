import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/booking/booking_screen.dart';
import 'package:carenest_mobile/features/booking/draft_requests_screen.dart';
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

class _VitalBucket30m {
  const _VitalBucket30m({
    required this.slotStart,
    required this.slotEnd,
    required this.avgHr,
    required this.minHr,
    required this.maxHr,
    required this.avgSpo2,
    required this.minSpo2,
    required this.maxSpo2,
    required this.count,
    required this.warn,
  });

  final DateTime slotStart;
  final DateTime slotEnd;
  final int? avgHr;
  final int? minHr;
  final int? maxHr;
  final int? avgSpo2;
  final int? minSpo2;
  final int? maxSpo2;
  final int count;
  final bool warn;
}

List<_VitalBucket30m> _build30mBuckets(
  List<_VitalPoint> records, {
  required int hrLow,
  required int hrHigh,
  required int spo2Min,
}) {
  final Map<DateTime, List<_VitalPoint>> groups = <DateTime, List<_VitalPoint>>{};
  for (final _VitalPoint r in records) {
    final DateTime dt = r.measuredAt.toLocal();
    final int slotMin = dt.minute < 30 ? 0 : 30;
    final DateTime slotStart =
        DateTime(dt.year, dt.month, dt.day, dt.hour, slotMin);
    groups.putIfAbsent(slotStart, () => <_VitalPoint>[]).add(r);
  }

  final List<DateTime> keys = groups.keys.toList()
    ..sort((DateTime a, DateTime b) => b.compareTo(a));

  return keys.map((DateTime slotStart) {
    final List<_VitalPoint> items = groups[slotStart]!;
    final List<int> hrs =
        items.map((e) => e.heartRate).whereType<int>().where((v) => v > 0).toList();
    final List<int> spo2s =
        items.map((e) => e.spo2).whereType<int>().where((v) => v > 0).toList();

    final int? avgHr = hrs.isNotEmpty
        ? (hrs.reduce((a, b) => a + b) / hrs.length).round()
        : null;
    final int? minHr = hrs.isNotEmpty ? hrs.reduce(math.min) : null;
    final int? maxHr = hrs.isNotEmpty ? hrs.reduce(math.max) : null;

    final int? avgSpo2 = spo2s.isNotEmpty
        ? (spo2s.reduce((a, b) => a + b) / spo2s.length).round()
        : null;
    final int? minSpo2 = spo2s.isNotEmpty ? spo2s.reduce(math.min) : null;
    final int? maxSpo2 = spo2s.isNotEmpty ? spo2s.reduce(math.max) : null;

    final bool anyWarn = items.any((e) {
      final bool hOut =
          e.heartRate != null && (e.heartRate! < hrLow || e.heartRate! > hrHigh);
      final bool sOut = e.spo2 != null && e.spo2! < spo2Min;
      return e.isAbnormal || hOut || sOut;
    });
    final bool avgWarn = (avgHr != null && (avgHr < hrLow || avgHr > hrHigh)) ||
        (avgSpo2 != null && avgSpo2 < spo2Min);

    return _VitalBucket30m(
      slotStart: slotStart,
      slotEnd: slotStart.add(const Duration(minutes: 30)),
      avgHr: avgHr,
      minHr: minHr,
      maxHr: maxHr,
      avgSpo2: avgSpo2,
      minSpo2: minSpo2,
      maxSpo2: maxSpo2,
      count: items.length,
      warn: anyWarn || avgWarn,
    );
  }).toList();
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
      final DateTime todayStart = DateTime(now.year, now.month, now.day);
      final DateTime from = switch (_range) {
        '7d' => todayStart.subtract(const Duration(days: 6)),
        '30d' => todayStart.subtract(const Duration(days: 29)),
        _ => todayStart,
      };

      final List<dynamic> items = <dynamic>[];
      int page = 0;
      int totalPages = 1;
      while (page < totalPages && page < 10) {
        final Map<String, dynamic> vitalRes = await CareNestSession
            .instance.apiClient
            .get(
          '/vital-records?elderId=$elderId&from=${_isoLocal(from)}&to=${_isoLocal(now)}&page=$page&size=100',
        );
        final dynamic pageObj = vitalRes['data'] ?? vitalRes;
        final List<dynamic> pageItems = (pageObj is Map<String, dynamic>
                ? pageObj['items'] as List<dynamic>?
                : null) ??
            <dynamic>[];
        items.addAll(pageItems);
        totalPages = (pageObj is Map<String, dynamic>
                ? (pageObj['totalPages'] as num?)?.toInt()
                : null) ??
            1;
        page++;
      }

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
                    onBackToHome();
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
                      isSoloElder ? 'Đồng hồ của tôi' : 'Chỉ Số Sức Khỏe',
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
                                      const Text(
                                        'Bà Lan đã xác nhận uống thuốc huyết áp buổi sáng.',
                                        style: TextStyle(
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
                                  builder: (_) => widget.isSoloElder
                                      ? BookingScreen(elderName: elderName)
                                      : DraftRequestsScreen(
                                          initialElderId: widget.elderId,
                                        ),
                                ),
                              );
                            },
                            borderRadius: BorderRadius.circular(16),
                            child: Container(
                              padding: const EdgeInsets.all(13),
                              decoration: BoxDecoration(
                                color: const Color(0xFFFFF8F3),
                                borderRadius: BorderRadius.circular(16),
                                border: Border.all(
                                  color: const Color(0xFFFED7AA),
                                ),
                              ),
                              child: Row(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  const Icon(
                                    Icons.mic_none_rounded,
                                    size: 20,
                                    color: Color(0xFFC2410C),
                                  ),
                                  const SizedBox(width: 10),
                                  const Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          '14:15 · Yêu cầu đặt dịch vụ bằng giọng nói',
                                          style: TextStyle(
                                            fontSize: 13.5,
                                            fontWeight: FontWeight.w700,
                                            color: AppColors.textPrimary,
                                          ),
                                        ),
                                        SizedBox(height: 4),
                                        Text(
                                          '“Nhờ người tắm rửa chiều mai 14:00” · Đã gửi Gia đình duyệt.',
                                          style: TextStyle(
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
    final List<_VitalBucket30m> buckets = _build30mBuckets(
      records,
      hrLow: _hrLowSafe(hrLow),
      hrHigh: hrHigh,
      spo2Min: spo2Min,
    );
    final List<int> hrs = buckets
        .map((b) => b.avgHr)
        .whereType<int>()
        .toList();
    final List<int> spo2s = buckets
        .map((b) => b.avgSpo2)
        .whereType<int>()
        .toList();

    final String hrAvg = hrs.isNotEmpty
        ? (hrs.reduce((a, b) => a + b) / hrs.length).round().toString()
        : '--';
    final List<int> allMinHrs =
        buckets.map((b) => b.minHr).whereType<int>().toList();
    final List<int> allMaxHrs =
        buckets.map((b) => b.maxHr).whereType<int>().toList();
    final String hrMinMax = allMinHrs.isNotEmpty && allMaxHrs.isNotEmpty
        ? '${allMinHrs.reduce(math.min)}–${allMaxHrs.reduce(math.max)}'
        : '--';
    final String spo2Avg = spo2s.isNotEmpty
        ? '${(spo2s.reduce((a, b) => a + b) / spo2s.length).round()}%'
        : '--';

    final DateTime now = DateTime.now();
    final DateTime todayStart = DateTime(now.year, now.month, now.day);
    final DateTime axisStart = switch (range) {
      '7d' => todayStart.subtract(const Duration(days: 6)),
      '30d' => todayStart.subtract(const Duration(days: 29)),
      _ => todayStart,
    };
    final DateTime axisEnd = todayStart.add(const Duration(days: 1));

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
          const Text(
            'Lịch sử chỉ số & Biểu đồ',
            style: TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.w700,
              color: AppColors.textPrimary,
            ),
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
            Wrap(
              spacing: 10,
              runSpacing: 4,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                const _LegendDot(
                  color: Color(0xFFDC2626),
                  label: 'Nhịp tim TB mỗi 30 phút (bpm)',
                ),
                _LegendLine(
                  color: const Color(0xFFF97316),
                  label: 'Ngưỡng $hrLow–$hrHigh',
                ),
              ],
            ),
            const SizedBox(height: 6),
            _InteractiveVitalChart(
              height: 165,
              buckets: buckets,
              useHeartRate: true,
              axisStart: axisStart,
              axisEnd: axisEnd,
              range: range,
              minVal: 0,
              maxVal: math.max(150, (hrHigh + 10).toDouble()),
              ticks: const <int>[0, 30, 60, 90, 120, 150],
              color: const Color(0xFFDC2626),
              thresholdLow: hrLow.toDouble(),
              thresholdHigh: hrHigh.toDouble(),
            ),
            const SizedBox(height: 14),
            Wrap(
              spacing: 10,
              runSpacing: 4,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                const _LegendDot(
                  color: AppColors.primary,
                  label: 'Oxy máu TB mỗi 30 phút · SpO2 (%)',
                ),
                _LegendLine(
                  color: const Color(0xFFF97316),
                  label: 'Ngưỡng ≥ $spo2Min%',
                ),
              ],
            ),
            const SizedBox(height: 6),
            _InteractiveVitalChart(
              height: 140,
              buckets: buckets,
              useHeartRate: false,
              axisStart: axisStart,
              axisEnd: axisEnd,
              range: range,
              minVal: 70,
              maxVal: 100,
              ticks: const <int>[70, 80, 90, 100],
              color: AppColors.primary,
              thresholdHigh: spo2Min.toDouble(),
            ),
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

class _LegendLine extends StatelessWidget {
  const _LegendLine({required this.color, required this.label});

  final Color color;
  final String label;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: 14,
          height: 2,
          decoration: BoxDecoration(
            color: color,
            borderRadius: BorderRadius.circular(2),
          ),
        ),
        const SizedBox(width: 5),
        Text(
          label,
          style: TextStyle(
            fontSize: 11.5,
            fontWeight: FontWeight.w600,
            color: color,
          ),
        ),
      ],
    );
  }
}

int _hrLowSafe(int hrLow) => hrLow > 0 ? hrLow : 50;

class _InteractiveVitalChart extends StatefulWidget {
  const _InteractiveVitalChart({
    required this.height,
    required this.buckets,
    required this.useHeartRate,
    required this.axisStart,
    required this.axisEnd,
    required this.range,
    required this.minVal,
    required this.maxVal,
    required this.ticks,
    required this.color,
    this.thresholdLow,
    this.thresholdHigh,
  });

  final double height;
  final List<_VitalBucket30m> buckets;
  final bool useHeartRate;
  final DateTime axisStart;
  final DateTime axisEnd;
  final String range;
  final double minVal;
  final double maxVal;
  final List<int> ticks;
  final Color color;
  final double? thresholdLow;
  final double? thresholdHigh;

  @override
  State<_InteractiveVitalChart> createState() => _InteractiveVitalChartState();
}

class _InteractiveVitalChartState extends State<_InteractiveVitalChart> {
  DateTime? _selectedSlot;

  void _selectAt(double localX, double width) {
    const double leftPad = 6;
    const double rightGutter = 32;
    final double plotW = width - leftPad - rightGutter;
    final int totalMs = widget.axisEnd.millisecondsSinceEpoch -
        widget.axisStart.millisecondsSinceEpoch;
    if (plotW <= 0 || totalMs <= 0 || widget.buckets.isEmpty) return;

    _VitalBucket30m? nearest;
    double bestDist = double.infinity;
    for (final _VitalBucket30m b in widget.buckets) {
      final int? v = widget.useHeartRate ? b.avgHr : b.avgSpo2;
      if (v == null) continue;
      final DateTime center = b.slotStart.add(const Duration(minutes: 15));
      final double t = (center.millisecondsSinceEpoch -
              widget.axisStart.millisecondsSinceEpoch) /
          totalMs;
      if (t < 0.0 || t > 1.0) continue;
      final double bx = leftPad + t * plotW;
      final double dist = (localX - bx).abs();
      if (dist < bestDist) {
        bestDist = dist;
        nearest = b;
      }
    }
    if (nearest != null) {
      setState(() => _selectedSlot = nearest!.slotStart);
    }
  }

  String _formatSlotWindow(_VitalBucket30m b) {
    final String sH = b.slotStart.hour.toString().padLeft(2, '0');
    final String sM = b.slotStart.minute.toString().padLeft(2, '0');
    final String eH = (b.slotEnd.hour == 0 && b.slotEnd.minute == 0)
        ? '24'
        : b.slotEnd.hour.toString().padLeft(2, '0');
    final String eM = b.slotEnd.minute.toString().padLeft(2, '0');
    if (widget.range == 'today') {
      return '$sH:$sM–$eH:$eM';
    }
    final String dd = b.slotStart.day.toString().padLeft(2, '0');
    final String mo = b.slotStart.month.toString().padLeft(2, '0');
    return '$sH:$sM–$eH:$eM · $dd/$mo';
  }

  @override
  Widget build(BuildContext context) {
    _VitalBucket30m? selected;
    if (_selectedSlot != null) {
      for (final _VitalBucket30m b in widget.buckets) {
        if (b.slotStart == _selectedSlot) {
          final int? v = widget.useHeartRate ? b.avgHr : b.avgSpo2;
          if (v != null) selected = b;
          break;
        }
      }
    }

    return LayoutBuilder(
      builder: (BuildContext context, BoxConstraints constraints) {
        final double width = constraints.maxWidth;
        const double leftPad = 6;
        const double rightGutter = 32;
        final double plotW = width - leftPad - rightGutter;
        final int totalMs = widget.axisEnd.millisecondsSinceEpoch -
            widget.axisStart.millisecondsSinceEpoch;

        double? selectedX;
        if (selected != null && totalMs > 0 && plotW > 0) {
          final DateTime center =
              selected.slotStart.add(const Duration(minutes: 15));
          final double t = (center.millisecondsSinceEpoch -
                  widget.axisStart.millisecondsSinceEpoch) /
              totalMs;
          if (t >= 0.0 && t <= 1.0) {
            selectedX = leftPad + t * plotW;
          }
        }

        const double tooltipW = 142;
        final double tooltipLeft = selectedX != null
            ? (selectedX - tooltipW / 2)
                .clamp(leftPad, math.max(leftPad, width - rightGutter - tooltipW))
            : leftPad;

        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            SizedBox(
              height: 52,
              child: selected == null
                  ? Align(
                      alignment: Alignment.centerLeft,
                      child: Text(
                        'Chạm hoặc kéo trên biểu đồ để xem mức trung bình & giờ đo',
                        style: TextStyle(
                          fontSize: 11.5,
                          color: AppColors.textSecondary.withValues(alpha: 0.85),
                          fontStyle: FontStyle.italic,
                        ),
                      ),
                    )
                  : Stack(
                      children: [
                        Positioned(
                          left: tooltipLeft,
                          top: 0,
                          width: tooltipW,
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 6,
                            ),
                            decoration: BoxDecoration(
                              color: const Color(0xFF1E293B),
                              borderRadius: BorderRadius.circular(12),
                              boxShadow: const [
                                BoxShadow(
                                  color: Color(0x1F0F172A),
                                  blurRadius: 8,
                                  offset: Offset(0, 2),
                                ),
                              ],
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                RichText(
                                  text: TextSpan(
                                    children: [
                                      TextSpan(
                                        text: widget.useHeartRate
                                            ? 'TB ${selected.avgHr ?? "--"} '
                                            : 'TB ${selected.avgSpo2 ?? "--"}',
                                        style: const TextStyle(
                                          fontSize: 15,
                                          fontWeight: FontWeight.w800,
                                          color: Colors.white,
                                        ),
                                      ),
                                      TextSpan(
                                        text: widget.useHeartRate ? 'BPM' : '%',
                                        style: const TextStyle(
                                          fontSize: 11,
                                          fontWeight: FontWeight.w600,
                                          color: Color(0xFFCBD5E1),
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                                const SizedBox(height: 1),
                                Text(
                                  _formatSlotWindow(selected),
                                  style: const TextStyle(
                                    fontSize: 11,
                                    fontWeight: FontWeight.w500,
                                    color: Color(0xFFCBD5E1),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ],
                    ),
            ),
            GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTapDown: (TapDownDetails d) =>
                  _selectAt(d.localPosition.dx, width),
              onHorizontalDragStart: (DragStartDetails d) =>
                  _selectAt(d.localPosition.dx, width),
              onHorizontalDragUpdate: (DragUpdateDetails d) =>
                  _selectAt(d.localPosition.dx, width),
              child: SizedBox(
                height: widget.height,
                width: double.infinity,
                child: CustomPaint(
                  painter: _VitalChartPainter(
                    buckets: widget.buckets,
                    useHeartRate: widget.useHeartRate,
                    axisStart: widget.axisStart,
                    axisEnd: widget.axisEnd,
                    range: widget.range,
                    minVal: widget.minVal,
                    maxVal: widget.maxVal,
                    ticks: widget.ticks,
                    color: widget.color,
                    thresholdLow: widget.thresholdLow,
                    thresholdHigh: widget.thresholdHigh,
                    selectedSlot: selected?.slotStart,
                  ),
                ),
              ),
            ),
          ],
        );
      },
    );
  }
}

class _VitalChartPainter extends CustomPainter {
  _VitalChartPainter({
    required this.buckets,
    required this.useHeartRate,
    required this.axisStart,
    required this.axisEnd,
    required this.range,
    required this.minVal,
    required this.maxVal,
    required this.ticks,
    required this.color,
    this.thresholdLow,
    this.thresholdHigh,
    this.selectedSlot,
  });

  final List<_VitalBucket30m> buckets;
  final bool useHeartRate;
  final DateTime axisStart;
  final DateTime axisEnd;
  final String range;
  final double minVal;
  final double maxVal;
  final List<int> ticks;
  final Color color;
  final double? thresholdLow;
  final double? thresholdHigh;
  final DateTime? selectedSlot;

  @override
  void paint(Canvas canvas, Size size) {
    const double leftPad = 6;
    const double rightGutter = 32;
    const double topPad = 8;
    const double bottomPad = 22;
    final double plotW = size.width - leftPad - rightGutter;
    final double plotH = size.height - topPad - bottomPad;

    final Paint gridPaint = Paint()
      ..color = const Color(0xFFE2E8F0)
      ..strokeWidth = 1;

    final Paint borderPaint = Paint()
      ..color = const Color(0xFFCBD5E1)
      ..strokeWidth = 1
      ..style = PaintingStyle.stroke;

    double yFor(double v) {
      final double norm = ((v - minVal) / (maxVal - minVal)).clamp(0.0, 1.0);
      return topPad + plotH - norm * plotH;
    }

    canvas.drawRect(
      Rect.fromLTWH(leftPad, topPad, plotW, plotH),
      borderPaint,
    );

    for (final int tick in ticks) {
      final double y = yFor(tick.toDouble());
      canvas.drawLine(
        Offset(leftPad, y),
        Offset(leftPad + plotW, y),
        gridPaint,
      );
      final TextPainter tp = TextPainter(
        text: TextSpan(
          text: '$tick',
          style: const TextStyle(
            fontSize: 10.5,
            color: AppColors.textSecondary,
            fontWeight: FontWeight.w500,
          ),
        ),
        textDirection: TextDirection.ltr,
      )..layout();
      tp.paint(
        canvas,
        Offset(leftPad + plotW + 6, y - tp.height / 2),
      );
    }

    // Trục thời gian ở đáy biểu đồ
    final List<(double, String)> xLabels = <(double, String)>[];
    if (range == 'today') {
      const List<(double, String)> dayMarks = <(double, String)>[
        (0.0, '00:00'),
        (0.25, '06:00'),
        (0.5, '12:00'),
        (0.75, '18:00'),
        (1.0, '24:00'),
      ];
      xLabels.addAll(dayMarks);
    } else {
      final DateTime mid = axisStart.add(
        Duration(
          milliseconds:
              ((axisEnd.millisecondsSinceEpoch - axisStart.millisecondsSinceEpoch) / 2)
                  .round(),
        ),
      );
      final DateTime endLabelDt = axisEnd.subtract(const Duration(days: 1));
      String fmtDay(DateTime d) =>
          '${d.day.toString().padLeft(2, '0')}/${d.month.toString().padLeft(2, '0')}';
      xLabels.addAll(<(double, String)>[
        (0.0, fmtDay(axisStart)),
        (0.5, fmtDay(mid)),
        (1.0, fmtDay(endLabelDt)),
      ]);
    }

    for (final (double frac, String label) in xLabels) {
      final double x = leftPad + frac * plotW;
      if (frac > 0 && frac < 1) {
        canvas.drawLine(
          Offset(x, topPad),
          Offset(x, topPad + plotH),
          gridPaint,
        );
      }
      final TextPainter tp = TextPainter(
        text: TextSpan(
          text: label,
          style: const TextStyle(
            fontSize: 10,
            color: AppColors.textSecondary,
            fontWeight: FontWeight.w500,
          ),
        ),
        textDirection: TextDirection.ltr,
      )..layout();
      double dx = x - tp.width / 2;
      if (frac == 0.0) dx = leftPad;
      if (frac == 1.0) dx = leftPad + plotW - tp.width;
      tp.paint(canvas, Offset(dx, topPad + plotH + 5));
    }

    // Đường ngang màu cam biểu thị ngưỡng cấu hình từ Đồng hồ AI
    final Paint thresholdPaint = Paint()
      ..color = const Color(0xFFF97316)
      ..strokeWidth = 1.5;

    void drawHorizontalThreshold(double? val) {
      if (val == null || val < minVal || val > maxVal) return;
      final double y = yFor(val);
      const double dashW = 6;
      const double gapW = 4;
      double curX = leftPad;
      final double endX = leftPad + plotW;
      while (curX < endX) {
        final double nextX = math.min(curX + dashW, endX);
        canvas.drawLine(Offset(curX, y), Offset(nextX, y), thresholdPaint);
        curX += dashW + gapW;
      }
    }

    drawHorizontalThreshold(thresholdHigh);
    drawHorizontalThreshold(thresholdLow);

    final int totalMs =
        axisEnd.millisecondsSinceEpoch - axisStart.millisecondsSinceEpoch;
    if (totalMs <= 0 || buckets.isEmpty) return;

    final double barWidth = switch (range) {
      'today' => math.max(3.4, (plotW / 48) * 0.56),
      '7d' => 2.8,
      _ => 2.2,
    };

    final Paint capsulePaint = Paint()
      ..color = color
      ..strokeWidth = barWidth
      ..strokeCap = StrokeCap.round
      ..style = PaintingStyle.stroke;

    final Paint selectedLinePaint = Paint()
      ..color = const Color(0xFF64748B)
      ..strokeWidth = 1.1;

    final Paint selectedCapsulePaint = Paint()
      ..color = color
      ..strokeWidth = barWidth + 2.0
      ..strokeCap = StrokeCap.round
      ..style = PaintingStyle.stroke;

    for (final _VitalBucket30m b in buckets) {
      final int? vAvg = useHeartRate ? b.avgHr : b.avgSpo2;
      if (vAvg == null) continue;
      final DateTime center = b.slotStart.add(const Duration(minutes: 15));
      final double t =
          (center.millisecondsSinceEpoch - axisStart.millisecondsSinceEpoch) /
              totalMs;
      if (t < 0.0 || t > 1.0) continue;

      final double x = leftPad + t * plotW;
      final bool isSelected =
          selectedSlot != null && b.slotStart == selectedSlot;
      if (isSelected) {
        canvas.drawLine(
          Offset(x, 0),
          Offset(x, topPad + plotH),
          selectedLinePaint,
        );
      }

      final double yAvg = yFor(vAvg.toDouble());
      final Paint paint = isSelected ? selectedCapsulePaint : capsulePaint;
      final int vLow = (useHeartRate ? b.minHr : b.minSpo2) ?? vAvg;
      final int vHigh = (useHeartRate ? b.maxHr : b.maxSpo2) ?? vAvg;
      final double yBottom = yFor(vLow.toDouble());
      final double yTop = yFor(vHigh.toDouble());
      if ((yBottom - yTop).abs() < 1.0) {
        canvas.drawLine(Offset(x, yAvg), Offset(x, yAvg), paint);
      } else {
        canvas.drawLine(Offset(x, yBottom), Offset(x, yTop), paint);
      }
    }
  }

  @override
  bool shouldRepaint(covariant _VitalChartPainter oldDelegate) =>
      oldDelegate.buckets != buckets ||
      oldDelegate.color != color ||
      oldDelegate.range != range ||
      oldDelegate.useHeartRate != useHeartRate ||
      oldDelegate.thresholdLow != thresholdLow ||
      oldDelegate.thresholdHigh != thresholdHigh ||
      oldDelegate.selectedSlot != selectedSlot;
}
