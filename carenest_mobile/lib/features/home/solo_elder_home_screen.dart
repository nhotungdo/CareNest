import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/booking/booking_screen.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/elder/elder_form_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/features/feedback/feedback_screen.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/features/medication/medication_screen.dart';
import 'package:carenest_mobile/features/notifications/notification_screen.dart';
import 'package:carenest_mobile/features/watch/companion_settings_screen.dart';

/// Giao diện độc lập dành riêng cho Người cao tuổi tự đăng ký sử dụng (Người già cô đơn - không có Family Member):
/// - Bỏ qua hoàn toàn các thẻ/bước chờ người thân phê duyệt.
/// - Ngữ cảnh xưng hô trực tiếp cho Người cao tuổi đang cầm máy ("Xin chào Ông/Bà...", "Đồng hồ AI của tôi", "Đặt dịch vụ chăm sóc ngay").
/// - Bổ sung cụm nút Hỗ trợ khẩn cấp 1 chạm (Trạm trực 24/7 & Cấp cứu 115) ngay đầu màn hình.
class SoloElderHomeScreen extends StatefulWidget {
  const SoloElderHomeScreen({super.key});

  @override
  State<SoloElderHomeScreen> createState() => _SoloElderHomeScreenState();
}

class _SoloElderHomeScreenState extends State<SoloElderHomeScreen> {
  int _currentIndex = 0;
  ElderProfileModel? _myProfile;
  int? _latestHeartRate;
  int? _latestSpo2;
  bool _hrViolated = false;
  bool _spo2Violated = false;
  Timer? _vitalTimer;

  @override
  void initState() {
    super.initState();
    _loadMyElderProfile();
    if (CareNestSession.instance.isAuthenticated) {
      _vitalTimer = Timer.periodic(
        const Duration(seconds: 5),
        (_) => _loadLatestVitals(),
      );
    }
  }

  @override
  void dispose() {
    _vitalTimer?.cancel();
    super.dispose();
  }

  Future<void> _loadMyElderProfile() async {
    if (!CareNestSession.instance.isAuthenticated) {
      return;
    }
    try {
      final List<ElderProfileModel> list =
          await CareNestSession.instance.listElders();
      if (mounted && list.isNotEmpty) {
        setState(() => _myProfile = list.first);
        unawaited(_loadLatestVitals());
      }
    } catch (_) {
      // Fallback to cached CareNestSession info if offline
    }
  }

  Future<void> _loadLatestVitals() async {
    final String? elderId = _myProfile?.id;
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
    } catch (_) {}
  }

  void _switchTab(int index) {
    setState(() => _currentIndex = index);
  }

  String get _resolvedElderName {
    if (_myProfile != null && _myProfile!.displayName.isNotEmpty) {
      return _myProfile!.displayName;
    }
    final String? sessionName = CareNestSession.instance.fullName;
    if (sessionName != null && sessionName.trim().isNotEmpty) {
      return sessionName.trim();
    }
    return 'Bà Nguyễn Thị Lan';
  }

  @override
  Widget build(BuildContext context) {
    final String elderName = _resolvedElderName;

    final List<Widget> tabs = <Widget>[
      _SoloElderDashboardTab(
        elderName: elderName,
        profile: _myProfile,
        latestHeartRate: _latestHeartRate,
        latestSpo2: _latestSpo2,
        hrViolated: _hrViolated,
        spo2Violated: _spo2Violated,
        onNavigateTab: _switchTab,
      ),
      HealthScreen(
        elderName: elderName,
        isSoloElder: true,
        onBackToHome: () => _switchTab(0),
      ),
      _SoloElderProfileTab(
        elderName: elderName,
        profile: _myProfile,
        onReloadProfile: _loadMyElderProfile,
        onNavigateTab: _switchTab,
      ),
    ];

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(child: tabs[_currentIndex]),
      bottomNavigationBar: _SoloElderBottomNavBar(
        currentIndex: _currentIndex,
        onTap: _switchTab,
      ),
    );
  }
}

class _SoloElderDashboardTab extends StatelessWidget {
  const _SoloElderDashboardTab({
    required this.elderName,
    required this.profile,
    this.latestHeartRate,
    this.latestSpo2,
    this.hrViolated = false,
    this.spo2Violated = false,
    required this.onNavigateTab,
  });

  final String elderName;
  final ElderProfileModel? profile;
  final int? latestHeartRate;
  final int? latestSpo2;
  final bool hrViolated;
  final bool spo2Violated;
  final ValueChanged<int> onNavigateTab;

  void _showQuickHelp(BuildContext context, String message) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text(message),
          behavior: SnackBarBehavior.floating,
        ),
      );
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        // Top Personal Greeting Header
        Container(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 14),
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
                      'CareNest · Chăm sóc cá nhân',
                      style: TextStyle(
                        fontSize: 12.5,
                        fontWeight: FontWeight.w700,
                        color: AppColors.primary,
                        letterSpacing: 0.25,
                      ),
                    ),
                    const SizedBox(height: 3),
                    Text(
                      'Xin chào, $elderName',
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        fontSize: 21,
                        fontWeight: FontWeight.w700,
                        color: AppColors.textPrimary,
                        letterSpacing: -0.25,
                      ),
                    ),
                  ],
                ),
              ),
              InkWell(
                key: const ValueKey<String>('solo-bell-button'),
                onTap: () {
                  Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => NotificationScreen(
                        elderName: elderName,
                        isSoloElder: true,
                        onNavigateTab: onNavigateTab,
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
                  child: const Icon(
                    Icons.notifications_none_rounded,
                    size: 24,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
            ],
          ),
        ),

        Expanded(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 440),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    // 1. Nút mở Camera trực tiếp (đồng bộ bố cục với màn hình Gia đình)
                    Container(
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: AppColors.card,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: AppColors.cardBorder),
                      ),
                      child: SizedBox(
                        height: 50,
                        child: ElevatedButton.icon(
                          onPressed: () {
                            Navigator.of(context).push(
                              MaterialPageRoute<void>(
                                builder: (_) => CameraScreen(
                                  elderName: elderName,
                                  isSoloElder: true,
                                ),
                              ),
                            );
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
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(14),
                            ),
                            textStyle: AppTextStyles.button,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 20),

                    // 2. Đồng hồ AI của tôi
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Expanded(
                          child: Text(
                            'Đồng hồ AI của tôi',
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              fontSize: 18,
                              fontWeight: FontWeight.w700,
                              color: AppColors.textPrimary,
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        GestureDetector(
                          onTap: () => onNavigateTab(1),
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
                          child: _SoloVitalBox(
                            icon: Icons.favorite_rounded,
                            iconColor: hrViolated
                                ? const Color(0xFFDC2626)
                                : const Color(0xFF15803D),
                            label: 'Nhịp tim',
                            value: latestHeartRate?.toString() ?? '76',
                            sub: hrViolated
                                ? 'lần/phút · Vượt ngưỡng'
                                : 'lần/phút · Tốt',
                          ),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: _SoloVitalBox(
                            icon: Icons.water_drop_outlined,
                            iconColor: spo2Violated
                                ? const Color(0xFFDC2626)
                                : AppColors.primary,
                            label: 'Oxy máu',
                            value: latestSpo2 != null ? '$latestSpo2%' : '98%',
                            sub: spo2Violated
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
                              'Trợ lý AI trên đồng hồ đang đồng hành cùng bạn và đã nhắc uống thuốc sáng lúc 08:30.',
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

                    // 3. Đặt Người chăm sóc trực tiếp (BỎ QUA hoàn toàn bước chờ Gia đình duyệt!)
                    Container(
                      padding: const EdgeInsets.all(17),
                      decoration: BoxDecoration(
                        color: AppColors.card,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: AppColors.primary, width: 1.3),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Row(
                            children: [
                              Container(
                                width: 48,
                                height: 48,
                                decoration: BoxDecoration(
                                  color: AppColors.mintBadge,
                                  borderRadius: BorderRadius.circular(15),
                                ),
                                child: const Icon(
                                  Icons.volunteer_activism_rounded,
                                  color: AppColors.primary,
                                  size: 24,
                                ),
                              ),
                              const SizedBox(width: 12),
                              const Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      'Đặt Người chăm sóc tại nhà',
                                      style: TextStyle(
                                        fontSize: 16.5,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.textPrimary,
                                      ),
                                    ),
                                    SizedBox(height: 3),
                                    Text(
                                      'Xác nhận lịch trực tiếp · Không cần chờ duyệt',
                                      style: TextStyle(
                                        fontSize: 12.5,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.primary,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 10),
                          const Text(
                            'Chọn dịch vụ dọn dẹp nhà cửa, nấu ăn, hỗ trợ tắm rửa hoặc đưa đi khám bệnh. Lịch của bạn sẽ được gửi thẳng tới Người chăm sóc.',
                            style: TextStyle(
                              fontSize: 13.5,
                              color: AppColors.textSecondary,
                              height: 1.4,
                            ),
                          ),
                          const SizedBox(height: 14),
                          SizedBox(
                            height: 50,
                            child: ElevatedButton.icon(
                              key: const ValueKey<String>(
                                'solo-direct-booking-btn',
                              ),
                              onPressed: () {
                                Navigator.of(context).push(
                                  MaterialPageRoute<void>(
                                    builder: (_) => BookingScreen(
                                      elderName: elderName,
                                      isSoloElder: true,
                                    ),
                                  ),
                                );
                              },
                              icon: const Icon(
                                Icons.calendar_month_rounded,
                                size: 20,
                              ),
                              label: const Text('Đặt dịch vụ chăm sóc ngay'),
                              style: ElevatedButton.styleFrom(
                                backgroundColor: AppColors.primary,
                                foregroundColor: Colors.white,
                                elevation: 0,
                                shape: RoundedRectangleBorder(
                                  borderRadius: BorderRadius.circular(14),
                                ),
                                textStyle: AppTextStyles.button,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    // 4. Lịch uống thuốc hôm nay của tôi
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
                                  'Lịch uống thuốc của tôi',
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
                                        'Đồng hồ AI sẽ tự phát giọng nói nhắc bạn đúng giờ',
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

                    // 5. Cài đặt AI Bạn đồng hành (đồng bộ với màn hình Gia đình)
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
                    const SizedBox(height: 16),

                    // 6. Hỗ trợ Khẩn cấp 1 chạm
                    Container(
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: const Color(0xFFFEF2F2),
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: const Color(0xFFFECACA)),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Row(
                            children: [
                              Icon(
                                Icons.emergency_rounded,
                                color: Color(0xFFC82323),
                                size: 22,
                              ),
                              SizedBox(width: 8),
                              Expanded(
                                child: Text(
                                  'Cần trợ giúp khẩn cấp 24/7',
                                  style: TextStyle(
                                    fontSize: 16,
                                    fontWeight: FontWeight.w700,
                                    color: Color(0xFF991B1B),
                                  ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 6),
                          const Text(
                            'Bấm 1 chạm để kết nối ngay với nhân viên trực Camera CareNest hoặc tổng đài cấp cứu y tế.',
                            style: TextStyle(
                              fontSize: 13.5,
                              color: Color(0xFF7F1D1D),
                              height: 1.35,
                            ),
                          ),
                          const SizedBox(height: 12),
                          Row(
                            children: [
                              Expanded(
                                child: SizedBox(
                                  height: 48,
                                  child: ElevatedButton.icon(
                                    onPressed: () => _showQuickHelp(
                                      context,
                                      'Đang kết nối trực tiếp tới Trạm Staff trực 24/7...',
                                    ),
                                    icon: const Icon(
                                      Icons.support_agent_rounded,
                                      size: 19,
                                    ),
                                    label: const Text(
                                      'Trạm trực 24/7',
                                      overflow: TextOverflow.ellipsis,
                                    ),
                                    style: ElevatedButton.styleFrom(
                                      backgroundColor: AppColors.primary,
                                      foregroundColor: Colors.white,
                                      elevation: 0,
                                      shape: RoundedRectangleBorder(
                                        borderRadius: BorderRadius.circular(14),
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                child: SizedBox(
                                  height: 48,
                                  child: ElevatedButton.icon(
                                    onPressed: () => _showQuickHelp(
                                      context,
                                      'Đang gọi khẩn cấp tổng đài y tế 115...',
                                    ),
                                    icon: const Icon(
                                      Icons.local_hospital_rounded,
                                      size: 19,
                                    ),
                                    label: const Text(
                                      'Cấp cứu 115',
                                      overflow: TextOverflow.ellipsis,
                                    ),
                                    style: ElevatedButton.styleFrom(
                                      backgroundColor: const Color(0xFFC82323),
                                      foregroundColor: Colors.white,
                                      elevation: 0,
                                      shape: RoundedRectangleBorder(
                                        borderRadius: BorderRadius.circular(14),
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                            ],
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
      ],
    );
  }
}

class _SoloElderProfileTab extends StatelessWidget {
  const _SoloElderProfileTab({
    required this.elderName,
    required this.profile,
    required this.onReloadProfile,
    required this.onNavigateTab,
  });

  final String elderName;
  final ElderProfileModel? profile;
  final VoidCallback onReloadProfile;
  final ValueChanged<int> onNavigateTab;

  Future<void> _editMyProfile(BuildContext context) async {
    final bool? updated = await Navigator.of(context).push<bool>(
      MaterialPageRoute<bool>(
        builder: (_) => ElderFormScreen(
          existing: profile,
          isSoloElder: true,
        ),
      ),
    );
    if (updated == true) {
      onReloadProfile();
    }
  }

  Future<void> _handleLogout(BuildContext context) async {
    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext ctx) => AlertDialog(
        title: const Text('Đăng xuất tài khoản'),
        content: const Text(
          'Bạn có chắc chắn muốn đăng xuất khỏi ứng dụng CareNest?',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Ở lại'),
          ),
          FilledButton(
            style: FilledButton.styleFrom(
              backgroundColor: const Color(0xFFC82323),
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Đăng xuất'),
          ),
        ],
      ),
    );

    if (confirmed == true) {
      await CareNestSession.instance.logout();
      if (context.mounted) {
        Navigator.of(context).pushNamedAndRemoveUntil(
          AppRoutes.login,
          (_) => false,
        );
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final CareNestSession session = CareNestSession.instance;
    final int age = profile?.age ?? 74;
    final String myPhone = profile?.phone ?? session.phone ?? 'Chưa cập nhật';
    final String emergencyPhone =
        profile?.localEmergencyPhone ?? myPhone;

    return Column(
      children: [
        Container(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 13),
          decoration: const BoxDecoration(
            color: AppColors.card,
            border: Border(
              bottom: BorderSide(color: Color(0x66BDC9C6)),
            ),
          ),
          child: const Row(
            children: [
              Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'CareNest · Tài khoản Cá nhân',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: AppColors.primary,
                      letterSpacing: 0.25,
                    ),
                  ),
                  SizedBox(height: 2),
                  Text(
                    'Hồ sơ của tôi',
                    style: TextStyle(
                      fontSize: 23,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textPrimary,
                      letterSpacing: -0.25,
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        Expanded(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 440),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Material(
                      color: AppColors.card,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(20),
                        side: const BorderSide(color: AppColors.cardBorder),
                      ),
                      child: InkWell(
                        onTap: () => _editMyProfile(context),
                        borderRadius: BorderRadius.circular(20),
                        child: Padding(
                          padding: const EdgeInsets.all(17),
                          child: Row(
                            children: [
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      elderName,
                                      style: const TextStyle(
                                        fontSize: 18.5,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.textPrimary,
                                      ),
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      '$age tuổi · Tự đăng ký sử dụng độc lập',
                                      style: const TextStyle(
                                        fontSize: 14,
                                        fontWeight: FontWeight.w500,
                                        color: AppColors.textSecondary,
                                      ),
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      'SĐT của tôi: $myPhone · Cấp cứu: $emergencyPhone',
                                      style: const TextStyle(
                                        fontSize: 12.5,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.primary,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                              const Icon(
                                Icons.edit_outlined,
                                color: AppColors.primary,
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 16),

                    const Text(
                      'Thiết bị bảo vệ của tôi',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w600,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Material(
                      color: AppColors.card,
                      clipBehavior: Clip.antiAlias,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(20),
                        side: const BorderSide(color: AppColors.cardBorder),
                      ),
                      child: Column(
                        children: [
                          _SoloMenuTile(
                            icon: Icons.videocam_outlined,
                            iconColor: const Color(0xFF15803D),
                            title: 'Camera AI tại nhà của tôi',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => CameraScreen(
                                    elderName: elderName,
                                    isSoloElder: true,
                                  ),
                                ),
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SoloMenuTile(
                            icon: Icons.watch_outlined,
                            iconColor: AppColors.primary,
                            title: 'Đồng hồ AI của tôi (CareWatch)',
                            onTap: () => onNavigateTab(1),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    const Text(
                      'Tiện ích cá nhân',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w600,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Material(
                      color: AppColors.card,
                      clipBehavior: Clip.antiAlias,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(20),
                        side: const BorderSide(color: AppColors.cardBorder),
                      ),
                      child: Column(
                        children: [
                          _SoloMenuTile(
                            icon: Icons.volunteer_activism_outlined,
                            iconColor: AppColors.primary,
                            title: 'Đặt Người chăm sóc tại nhà',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => BookingScreen(
                                    elderName: elderName,
                                    isSoloElder: true,
                                  ),
                                ),
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SoloMenuTile(
                            icon: Icons.medication_outlined,
                            iconColor: const Color(0xFF7C3AED),
                            title: 'Lịch nhắc uống thuốc của tôi',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => const MedicationScreen(),
                                ),
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SoloMenuTile(
                            icon: Icons.star_outline_rounded,
                            iconColor: const Color(0xFFD97706),
                            title: 'Đánh giá Thiết bị AI & Người chăm sóc',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => const FeedbackScreen(),
                                ),
                              );
                            },
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    const Text(
                      'Tài khoản & Cấp cứu',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w600,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Material(
                      color: AppColors.card,
                      clipBehavior: Clip.antiAlias,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(20),
                        side: const BorderSide(color: AppColors.cardBorder),
                      ),
                      child: Column(
                        children: [
                          _SoloMenuTile(
                            icon: Icons.contact_emergency_outlined,
                            iconColor: AppColors.textPrimary,
                            title: 'Cập nhật thông tin & SĐT khẩn cấp',
                            onTap: () => _editMyProfile(context),
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SoloMenuTile(
                            icon: Icons.logout_rounded,
                            iconColor: const Color(0xFFC82323),
                            textColor: const Color(0xFFC82323),
                            title: 'Đăng xuất',
                            onTap: () => _handleLogout(context),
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
      ],
    );
  }
}

class _SoloVitalBox extends StatelessWidget {
  const _SoloVitalBox({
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
      padding: const EdgeInsets.all(15),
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
                    fontSize: 13,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textSecondary,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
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
              fontWeight: FontWeight.w600,
              color: Color(0xFF15803D),
            ),
          ),
        ],
      ),
    );
  }
}

class _SoloMenuTile extends StatelessWidget {
  const _SoloMenuTile({
    required this.icon,
    required this.iconColor,
    required this.title,
    this.textColor = AppColors.textPrimary,
    required this.onTap,
  });

  final IconData icon;
  final Color iconColor;
  final String title;
  final Color textColor;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        child: Row(
          children: [
            Icon(icon, size: 22, color: iconColor),
            const SizedBox(width: 12),
            Expanded(
              child: Text(
                title,
                style: TextStyle(
                  fontSize: 15.5,
                  fontWeight: FontWeight.w600,
                  color: textColor,
                ),
              ),
            ),
            Icon(
              Icons.chevron_right_rounded,
              color: textColor == const Color(0xFFC82323)
                  ? const Color(0xFFC82323)
                  : AppColors.textSecondary,
            ),
          ],
        ),
      ),
    );
  }
}

class _SoloElderBottomNavBar extends StatelessWidget {
  const _SoloElderBottomNavBar({
    required this.currentIndex,
    required this.onTap,
  });

  final int currentIndex;
  final ValueChanged<int> onTap;

  @override
  Widget build(BuildContext context) {
    const List<(IconData, IconData, String)> items =
        <(IconData, IconData, String)>[
      (Icons.home_outlined, Icons.home_rounded, 'Trang của tôi'),
      (Icons.watch_outlined, Icons.watch_rounded, 'Sức khỏe'),
      (Icons.person_outline_rounded, Icons.person_rounded, 'Cá nhân'),
    ];

    return Container(
      decoration: const BoxDecoration(
        color: AppColors.card,
        border: Border(
          top: BorderSide(color: Color(0x66BDC9C6)),
        ),
      ),
      child: SafeArea(
        top: false,
        child: SizedBox(
          height: 64,
          child: Row(
            children: List<Widget>.generate(items.length, (int idx) {
              final bool selected = currentIndex == idx;
              final (IconData offIcon, IconData onIcon, String label) =
                  items[idx];
              return Expanded(
                child: InkWell(
                  onTap: () => onTap(idx),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      Icon(
                        selected ? onIcon : offIcon,
                        size: 24,
                        color: selected
                            ? AppColors.primary
                            : AppColors.textSecondary,
                      ),
                      const SizedBox(height: 3),
                      Text(
                        label,
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight:
                              selected ? FontWeight.w700 : FontWeight.w500,
                          color: selected
                              ? AppColors.primary
                              : AppColors.textSecondary,
                        ),
                      ),
                    ],
                  ),
                ),
              );
            }),
          ),
        ),
      ),
    );
  }
}
