import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/booking/draft_requests_screen.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/features/emergency/emergency_alert_popup.dart';
import 'package:carenest_mobile/features/emergency/emergency_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/features/medication/medication_screen.dart';
import 'package:carenest_mobile/features/notifications/notification_screen.dart';
import 'package:carenest_mobile/features/profile/profile_screen.dart';
import 'package:carenest_mobile/features/watch/companion_settings_screen.dart';
import 'package:carenest_mobile/shared/widgets/bottom_nav_bar.dart';

/// Màn hình chính CareNest Mobile chuẩn Figma gốc (78:1804) với 4 tab: Trang chủ · Chỉ số · Cảnh báo · Hồ sơ.
class HomeScreen extends StatefulWidget {
  const HomeScreen({
    super.key,
    this.emergencyService,
  });

  final EmergencyService? emergencyService;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> with WidgetsBindingObserver {
  int _currentIndex = 0;
  List<ElderProfileModel> _elders = <ElderProfileModel>[];
  ElderProfileModel? _activeElder;
  bool _hasCameraAlert = false;
  int _openAlertCount = 0;
  int? _latestHeartRate;
  int? _latestSpo2;
  bool _hrViolated = false;
  bool _spo2Violated = false;
  Timer? _alertTimer;

  bool _isCheckingAlerts = false;
  bool _isAlertPopupOpen = false;
  final Set<String> _dismissedAlertSignatures = <String>{};

  late final EmergencyService _emergencyService =
      widget.emergencyService ?? EmergencyService();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _loadActiveElder();
    if (CareNestSession.instance.isAuthenticated ||
        widget.emergencyService != null) {
      _alertTimer = Timer.periodic(
        const Duration(seconds: 5),
        (_) {
          _checkOpenAlerts();
          _loadLatestVitals();
        },
      );
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _alertTimer?.cancel();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      unawaited(_checkOpenAlerts());
    }
  }

  Future<void> _loadActiveElder() async {
    if (!CareNestSession.instance.isAuthenticated &&
        widget.emergencyService == null) {
      return;
    }
    try {
      if (CareNestSession.instance.isAuthenticated) {
        final List<ElderProfileModel> list =
            await CareNestSession.instance.listElders();
        if (mounted && list.isNotEmpty) {
          final String? preferredId = CareNestSession.instance.currentElderId;
          final ElderProfileModel chosen = preferredId != null
              ? list.firstWhere(
                  (ElderProfileModel e) => e.id == preferredId,
                  orElse: () => list.first,
                )
              : list.first;
          CareNestSession.instance.currentElderId = chosen.id;
          setState(() {
            _elders = list;
            _activeElder = chosen;
          });
          unawaited(_loadLatestVitals());
        }
      }
    } catch (_) {
      // Fallback gracefully to default Figma display when offline
    }
    unawaited(_checkOpenAlerts());
  }

  int _alertPriority(EmergencyAlertResult alert) {
    if (alert.isDispatched115) return 4;
    if (alert.severity.toUpperCase() == 'CRITICAL' ||
        alert.triggerSource == 'WATCH_SOS' ||
        alert.triggerSource == 'CAMERA_STROKE') {
      return 3;
    }
    if (alert.severity.toUpperCase() == 'HIGH') return 2;
    return 1;
  }

  DateTime _alertTime(EmergencyAlertResult alert) {
    final String? raw = alert.lastTriggeredAt ?? alert.createdAt;
    if (raw == null || raw.isEmpty) {
      return DateTime.fromMillisecondsSinceEpoch(0);
    }
    return DateTime.tryParse(raw) ?? DateTime.fromMillisecondsSinceEpoch(0);
  }

  /// Chữ ký chống bật lặp popup: chỉ đổi khi có sự cố mới, tăng số lần kích hoạt,
  /// hoặc leo thang điều phối cấp cứu 115 — KHÔNG bật lại khi Staff chỉ tiếp nhận (NEW -> PROCESSING)
  /// hay khi một sự cố khác trong cùng danh sách đang mở được đóng.
  String _alertSignature(EmergencyAlertResult alert) =>
      '${alert.id}:${alert.isDispatched115 ? '115' : 'OPEN'}:${alert.occurrenceCount}';

  Future<void> _checkOpenAlerts() async {
    if (_isCheckingAlerts) return;
    if (!CareNestSession.instance.isAuthenticated &&
        widget.emergencyService == null) {
      return;
    }
    _isCheckingAlerts = true;
    try {
      final List<({String id, String name})> targetElders =
          <({String id, String name})>[];
      if (_elders.isNotEmpty) {
        for (final ElderProfileModel e in _elders) {
          if (e.id.isNotEmpty) {
            targetElders.add((id: e.id, name: e.displayName));
          }
        }
      } else {
        final List<ElderSummary> summaries =
            await _emergencyService.fetchMyElders();
        for (final ElderSummary s in summaries) {
          if (s.id.isNotEmpty) {
            targetElders.add((id: s.id, name: s.fullName));
          }
        }
      }
      if (targetElders.isEmpty) return;

      final List<({EmergencyAlertResult alert, String elderName})> openAlerts =
          <({EmergencyAlertResult alert, String elderName})>[];

      for (final ({String id, String name}) elder in targetElders) {
        try {
          final List<EmergencyAlertResult> history =
              await _emergencyService.fetchIncidentHistory(elder.id);
          for (final EmergencyAlertResult a in history) {
            if (a.alertStatus == 'NEW' || a.alertStatus == 'PROCESSING') {
              openAlerts.add((alert: a, elderName: elder.name));
            }
          }
        } catch (_) {
          // Ignore per-elder transient errors
        }
      }

      final bool cameraActive = openAlerts.any(
        (({EmergencyAlertResult alert, String elderName}) entry) =>
            entry.alert.triggerSource == 'CAMERA_STROKE' &&
            (entry.alert.latestActionTaken == 'DISPATCH_AMBULANCE' ||
                entry.alert.latestActionTaken == 'FIRST_AID_GUIDE'),
      );

      if (mounted &&
          (cameraActive != _hasCameraAlert ||
              openAlerts.length != _openAlertCount)) {
        setState(() {
          _hasCameraAlert = cameraActive;
          _openAlertCount = openAlerts.length;
        });
      }

      if (!mounted || openAlerts.isEmpty || _isAlertPopupOpen) return;

      final List<({EmergencyAlertResult alert, String elderName})> unseenAlerts =
          openAlerts
              .where(
                (({EmergencyAlertResult alert, String elderName}) entry) =>
                    !_dismissedAlertSignatures.contains(
                  _alertSignature(entry.alert),
                ),
              )
              .toList();
      if (unseenAlerts.isEmpty) return;

      unseenAlerts.sort(
        (
          ({EmergencyAlertResult alert, String elderName}) a,
          ({EmergencyAlertResult alert, String elderName}) b,
        ) {
          final int pDiff =
              _alertPriority(b.alert).compareTo(_alertPriority(a.alert));
          if (pDiff != 0) return pDiff;
          return _alertTime(b.alert).compareTo(_alertTime(a.alert));
        },
      );

      final ({EmergencyAlertResult alert, String elderName}) top =
          unseenAlerts.first;
      // Khi người nhà đóng popup (đã hiển thị tổng số cảnh báo đang mở), đánh dấu toàn bộ
      // cảnh báo đang mở trong đợt này là đã xem để tránh việc đóng sự cố A lại làm bật lại sự cố B cũ.
      final List<String> acknowledgedSignatures = openAlerts
          .map((({EmergencyAlertResult alert, String elderName}) e) =>
              _alertSignature(e.alert))
          .toList();

      await _presentAlertPopup(
        alert: top.alert,
        elderName: top.elderName,
        acknowledgedSignatures: acknowledgedSignatures,
        additionalOpenCount: openAlerts.length - 1,
      );
    } catch (_) {
      // Ignore transient network errors during background poll
    } finally {
      _isCheckingAlerts = false;
    }
  }

  Future<void> _presentAlertPopup({
    required EmergencyAlertResult alert,
    required String elderName,
    required List<String> acknowledgedSignatures,
    required int additionalOpenCount,
  }) async {
    if (!mounted || _isAlertPopupOpen) return;
    _isAlertPopupOpen = true;
    try {
      final EmergencyAlertPopupAction? action = await showEmergencyAlertPopup(
        context: context,
        alert: alert,
        elderName: elderName,
        additionalOpenCount: additionalOpenCount,
      );
      _dismissedAlertSignatures.addAll(acknowledgedSignatures);
      if (!mounted) return;
      if (action == EmergencyAlertPopupAction.viewDetails) {
        _switchTab(2);
      } else if (action == EmergencyAlertPopupAction.openCamera) {
        await Navigator.of(context).push(
          MaterialPageRoute<void>(
            builder: (_) => CameraScreen(
              elderId: alert.elderId,
              elderName: elderName,
            ),
          ),
        );
        unawaited(_checkOpenAlerts());
      }
    } finally {
      _isAlertPopupOpen = false;
    }
  }

  void _selectActiveElder(ElderProfileModel elder) {
    CareNestSession.instance.selectElder(elder.id);
    setState(() => _activeElder = elder);
    unawaited(_loadLatestVitals());
  }

  Future<void> _loadLatestVitals() async {
    final String? elderId = _activeElder?.id;
    if (!CareNestSession.instance.isAuthenticated ||
        elderId == null ||
        elderId.isEmpty) {
      return;
    }
    try {
      final Map<String, dynamic> vitalRes = await ApiClient.instance.get(
        '/vital-records?elderId=$elderId&page=0&size=1',
      );
      final dynamic data = vitalRes['data'] ?? vitalRes;
      final List<dynamic> items = data is Map<String, dynamic>
          ? ((data['items'] ?? const <dynamic>[]) as List<dynamic>)
          : const <dynamic>[];
      int? hr;
      int? spo2;
      if (items.isNotEmpty && items.first is Map<String, dynamic>) {
        final Map<String, dynamic> first = items.first as Map<String, dynamic>;
        hr = (first['heartRate'] as num?)?.toInt();
        spo2 = (first['spo2'] as num?)?.toInt();
      }
      int hrLow = 50;
      int hrHigh = 120;
      int spo2Min = 92;
      try {
        final Map<String, dynamic> watchRes = await ApiClient.instance.get(
          '/smartwatches?elderId=$elderId&page=0&size=5',
        );
        final dynamic wData = watchRes['data'] ?? watchRes;
        final List<dynamic> wItems = wData is Map<String, dynamic>
            ? ((wData['items'] ?? const <dynamic>[]) as List<dynamic>)
            : const <dynamic>[];
        if (wItems.isNotEmpty && wItems.first is Map<String, dynamic>) {
          final Map<String, dynamic> w = wItems.first as Map<String, dynamic>;
          hrLow = (w['minHeartRateSetup'] as num?)?.toInt() ?? hrLow;
          hrHigh = (w['maxHeartRateSetup'] as num?)?.toInt() ?? hrHigh;
          spo2Min = (w['minSpo2Setup'] as num?)?.toInt() ?? spo2Min;
        }
      } catch (_) {}
      if (!mounted) return;
      setState(() {
        _latestHeartRate = hr;
        _latestSpo2 = spo2;
        _hrViolated = hr != null && (hr < hrLow || hr > hrHigh);
        _spo2Violated = spo2 != null && spo2 < spo2Min;
      });
    } catch (_) {
      // Ignore transient network errors during background poll
    }
  }
  void _switchTab(int index) {
    setState(() => _currentIndex = index);
  }

  @override
  Widget build(BuildContext context) {
    final String elderName = _activeElder?.displayName ?? 'Bà Nguyễn Thị Lan';

    final List<Widget> tabs = <Widget>[
      _HomeDashboardTab(
        elderName: elderName,
        hasCameraAlert: _hasCameraAlert,
        latestHeartRate: _latestHeartRate,
        latestSpo2: _latestSpo2,
        hrViolated: _hrViolated,
        spo2Violated: _spo2Violated,
        onReturnFromCamera: _checkOpenAlerts,
        elders: _elders,
        activeElder: _activeElder,
        onSelectElder: _selectActiveElder,
        onNavigateTab: _switchTab,
      ),
      HealthScreen(
        elderName: elderName,
        onBackToHome: () => _switchTab(0),
      ),
      const EmergencyScreen(),
      ProfileScreen(
        activeElder: _activeElder,
        onReloadElders: _loadActiveElder,
        onNavigateTab: _switchTab,
      ),
    ];

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(child: tabs[_currentIndex]),
      bottomNavigationBar: CareNestBottomNavBar(
        currentIndex: _currentIndex,
        alertBadgeCount: _openAlertCount,
        onTap: _switchTab,
      ),
    );
  }
}

class _HomeDashboardTab extends StatefulWidget {
  const _HomeDashboardTab({
    required this.elderName,
    required this.hasCameraAlert,
    this.latestHeartRate,
    this.latestSpo2,
    this.hrViolated = false,
    this.spo2Violated = false,
    required this.onReturnFromCamera,
    this.elders = const <ElderProfileModel>[],
    this.activeElder,
    this.onSelectElder,
    required this.onNavigateTab,
  });

  final String elderName;
  final bool hasCameraAlert;
  final int? latestHeartRate;
  final int? latestSpo2;
  final bool hrViolated;
  final bool spo2Violated;
  final Future<void> Function() onReturnFromCamera;
  final List<ElderProfileModel> elders;
  final ElderProfileModel? activeElder;
  final ValueChanged<ElderProfileModel>? onSelectElder;
  final ValueChanged<int> onNavigateTab;

  @override
  State<_HomeDashboardTab> createState() => _HomeDashboardTabState();
}

class _HomeDashboardTabState extends State<_HomeDashboardTab> {


  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        // Top Header (Figma 78:1805)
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
                    const Text(
                      'CareNest · Người giám hộ',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                        color: AppColors.primary,
                        letterSpacing: 0.25,
                      ),
                    ),
                    const SizedBox(height: 2),
                    if (widget.elders.length > 1 &&
                        widget.onSelectElder != null)
                      PopupMenuButton<ElderProfileModel>(
                        onSelected: widget.onSelectElder,
                        itemBuilder: (BuildContext ctx) => widget.elders
                            .map(
                              (ElderProfileModel e) =>
                                  PopupMenuItem<ElderProfileModel>(
                                value: e,
                                child: Text(e.displayName),
                              ),
                            )
                            .toList(),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Flexible(
                              child: Text(
                                widget.elderName,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(
                                  fontSize: 22,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                  letterSpacing: -0.25,
                                ),
                              ),
                            ),
                            const SizedBox(width: 4),
                            const Icon(
                              Icons.keyboard_arrow_down_rounded,
                              color: AppColors.primary,
                            ),
                          ],
                        ),
                      )
                    else
                      Text(
                        widget.elderName,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          fontSize: 22,
                          fontWeight: FontWeight.w700,
                          color: AppColors.textPrimary,
                          letterSpacing: -0.25,
                        ),
                      ),
                  ],
                ),
              ),
              InkWell(
                key: const ValueKey<String>('home-bell-button'),
                onTap: () {
                  Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => NotificationScreen(
                        elderName: widget.elderName,
                        onNavigateTab: widget.onNavigateTab,
                      ),
                    ),
                  );
                },
                customBorder: const CircleBorder(),
                child: Container(
                  width: 48,
                  height: 48,
                  decoration: const BoxDecoration(
                    color: Color(0xFFF1F4F3),
                    shape: BoxShape.circle,
                  ),
                  child: Stack(
                    alignment: Alignment.center,
                    children: [
                      const Icon(
                        Icons.notifications_none_rounded,
                        size: 24,
                        color: AppColors.textPrimary,
                      ),
                      Positioned(
                        top: 12,
                        right: 12,
                        child: Container(
                          width: 10,
                          height: 10,
                          decoration: const BoxDecoration(
                            color: Color(0xFFC82323),
                            shape: BoxShape.circle,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),

        // Main Scrollable Body (Figma 78:1815)
        Expanded(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 440),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    // 1. Nút mở Camera trực tiếp (viền đỏ nổi bật khi có cảnh báo Camera từ Staff)
                    Container(
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: widget.hasCameraAlert
                            ? const Color(0xFFFEF2F2)
                            : AppColors.card,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(
                          color: widget.hasCameraAlert
                              ? const Color(0xFFC82323)
                              : AppColors.cardBorder,
                          width: widget.hasCameraAlert ? 2.2 : 1,
                        ),
                      ),
                      child: SizedBox(
                        height: 50,
                        child: ElevatedButton.icon(
                          onPressed: () async {
                            await Navigator.of(context).push(
                              MaterialPageRoute<void>(
                                builder: (_) => CameraScreen(
                                  elderName: widget.elderName,
                                ),
                              ),
                            );
                            await widget.onReturnFromCamera();
                          },
                          icon: const Icon(
                            Icons.videocam_outlined,
                            size: 20,
                          ),
                          label: const Text('Xem Camera trực tiếp'),
                          style: ElevatedButton.styleFrom(
                            backgroundColor: AppColors.primary,
                            foregroundColor: Colors.white,
                            elevation: 0,
                            side: widget.hasCameraAlert
                                ? const BorderSide(
                                    color: Color(0xFFC82323),
                                    width: 2,
                                  )
                                : null,
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(14),
                            ),
                            textStyle: AppTextStyles.button,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 20),

                    // 2. Đồng hồ AI của Mẹ
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Expanded(
                          child: Text(
                            widget.elderName.trim().toLowerCase().startsWith('ông ')
                                ? 'Đồng hồ AI của tôi'
                                : 'Đồng hồ AI của Mẹ',
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(
                              fontSize: 18,
                              fontWeight: FontWeight.w700,
                              color: AppColors.textPrimary,
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        GestureDetector(
                          onTap: () => widget.onNavigateTab(1),
                          behavior: HitTestBehavior.opaque,
                          child: const Text(
                            'Chi tiết',
                            style: TextStyle(
                              fontSize: 13.5,
                              fontWeight: FontWeight.w700,
                              color: AppColors.primary,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 10),
                    Row(
                      children: [
                        Expanded(
                          child: _HomeVitalTile(
                            icon: Icons.favorite_rounded,
                            iconColor: widget.hrViolated
                                ? const Color(0xFFDC2626)
                                : const Color(0xFF15803D),
                            label: 'Nhịp tim',
                            value: widget.latestHeartRate?.toString() ?? '76',
                            sub: widget.hrViolated
                                ? 'lần/phút · Vượt ngưỡng'
                                : 'lần/phút · Tốt',
                          ),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: _HomeVitalTile(
                            icon: Icons.water_drop_outlined,
                            iconColor: widget.spo2Violated
                                ? const Color(0xFFDC2626)
                                : AppColors.primary,
                            label: 'Oxy máu',
                            value: widget.latestSpo2 != null
                                ? '${widget.latestSpo2}%'
                                : '98%',
                            sub: widget.spo2Violated
                                ? 'SpO2 · Vượt ngưỡng'
                                : 'SpO2 · Ổn định',
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Container(
                      padding: const EdgeInsets.all(15),
                      decoration: BoxDecoration(
                        color: AppColors.card,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: AppColors.cardBorder),
                      ),
                      child: Row(
                        children: [
                          Container(
                            width: 46,
                            height: 46,
                            decoration: BoxDecoration(
                              color: AppColors.mintBadge,
                              borderRadius: BorderRadius.circular(15),
                            ),
                            child: const Icon(
                              Icons.graphic_eq_rounded,
                              color: AppColors.primary,
                              size: 24,
                            ),
                          ),
                          const SizedBox(width: 12),
                          const Expanded(
                            child: Text(
                              'AI Đồng hồ đã trò chuyện và nhắc Bác uống thuốc sáng lúc 08:30.',
                              style: TextStyle(
                                fontSize: 14,
                                fontWeight: FontWeight.w500,
                                color: AppColors.textPrimary,
                                height: 1.4,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    Container(
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: const Color(0xFFFFF8F3),
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: const Color(0xFFFED7AA)),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Yêu cầu từ Bác cần duyệt',
                            style: TextStyle(
                              fontSize: 15.5,
                              fontWeight: FontWeight.w700,
                              color: Color(0xFF7C2D12),
                            ),
                          ),
                          const SizedBox(height: 12),
                          FilledButton(
                            onPressed: () => Navigator.of(context).push(
                              MaterialPageRoute<void>(
                                builder: (_) => const DraftRequestsScreen(),
                              ),
                            ),
                            child: const Text('Duyệt lịch'),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    // 4. Dịch vụ hỗ trợ thêm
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
                            children: [
                              Container(
                                width: 46,
                                height: 46,
                                decoration: BoxDecoration(
                                  color: AppColors.mintBadge,
                                  borderRadius: BorderRadius.circular(15),
                                ),
                                child: const Icon(
                                  Icons.cleaning_services_outlined,
                                  color: AppColors.primary,
                                ),
                              ),
                              const SizedBox(width: 12),
                              const Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      'Dịch vụ hỗ trợ thêm',
                                      style: TextStyle(
                                        fontSize: 16,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.textPrimary,
                                      ),
                                    ),
                                    SizedBox(height: 3),
                                    Text(
                                      'Tắm rửa, dọn dẹp nhà cửa, hỗ trợ ăn uống',
                                      style: TextStyle(
                                        fontSize: 13,
                                        color: AppColors.textSecondary,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 14),
                          InkWell(
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => const DraftRequestsScreen(),
                                ),
                              );
                            },
                            borderRadius: BorderRadius.circular(14),
                            child: Container(
                              height: 48,
                              decoration: BoxDecoration(
                                color: AppColors.mintBadge,
                                borderRadius: BorderRadius.circular(14),
                              ),
                              child: const Row(
                                mainAxisAlignment: MainAxisAlignment.center,
                                children: [
                                  Icon(
                                    Icons.add_circle_outline_rounded,
                                    size: 20,
                                    color: AppColors.primary,
                                  ),
                                  SizedBox(width: 8),
                                  Flexible(
                                    child: Text(
                                      'Xem yêu cầu chăm sóc',
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: TextStyle(
                                        fontSize: 14.5,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.primary,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    // 5. Lịch AI tự nhắc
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
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              const Expanded(
                                child: Text(
                                  'Lịch AI tự nhắc',
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    fontSize: 16,
                                    fontWeight: FontWeight.w700,
                                    color: AppColors.textPrimary,
                                  ),
                                ),
                              ),
                              const SizedBox(width: 8),
                              GestureDetector(
                                onTap: () {
                                  Navigator.of(context).push(
                                    MaterialPageRoute<void>(
                                      builder: (_) => const MedicationScreen(),
                                    ),
                                  );
                                },
                                child: const Text(
                                  'Cài đặt lịch',
                                  style: TextStyle(
                                    fontSize: 13,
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
                              children: [
                                Container(
                                  width: 44,
                                  height: 44,
                                  decoration: BoxDecoration(
                                    color: const Color(0xFFEDE9FE),
                                    borderRadius: BorderRadius.circular(14),
                                  ),
                                  child: const Icon(
                                    Icons.event_note_rounded,
                                    color: Color(0xFF7C3AED),
                                  ),
                                ),
                                const SizedBox(width: 12),
                                const Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        '18:00 · Uống thuốc huyết áp',
                                        style: TextStyle(
                                          fontSize: 14.5,
                                          fontWeight: FontWeight.w700,
                                          color: AppColors.textPrimary,
                                        ),
                                      ),
                                      SizedBox(height: 3),
                                      Text(
                                        'Đồng hồ AI tự phát giọng nói nhắc Bác',
                                        style: TextStyle(
                                          fontSize: 12.5,
                                          color: AppColors.textSecondary,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),
                    SizedBox(
                      width: double.infinity,
                      child: FilledButton.icon(
                        style: FilledButton.styleFrom(
                          backgroundColor: AppColors.primary,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 13,
                          ),
                        ),
                        onPressed: () {
                          Navigator.of(context).push(
                            MaterialPageRoute<void>(
                              builder: (_) => const CompanionSettingsScreen(),
                            ),
                          );
                        },
                        icon: const Icon(Icons.tune_rounded, size: 18),
                        label: const Text(
                          'Cài đặt AI Bạn đồng hành',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _HomeVitalTile extends StatelessWidget {
  const _HomeVitalTile({
    required this.icon,
    required this.iconColor,
    required this.label,
    required this.value,
    required this.sub,
  });

  final IconData icon;
  final Color iconColor;
  final String label;
  final String value;
  final String sub;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(icon, size: 19, color: iconColor),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  label,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    fontSize: 13.5,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Text(
            value,
            style: const TextStyle(
              fontSize: 27,
              fontWeight: FontWeight.w800,
              color: AppColors.textPrimary,
            ),
          ),
          const SizedBox(height: 3),
          Text(
            sub,
            style: const TextStyle(
              fontSize: 12.5,
              color: AppColors.textSecondary,
            ),
          ),
        ],
      ),
    );
  }
}
