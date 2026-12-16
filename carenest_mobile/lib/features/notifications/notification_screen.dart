import 'dart:async';

import 'package:flutter/material.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/care_booking_screen.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/shared/widgets/bottom_nav_bar.dart';

/// Màn hình Thông báo chuẩn Figma gốc (79:2191).
class NotificationScreen extends StatefulWidget {
  const NotificationScreen({
    super.key,
    this.elderName = 'Bà Nguyễn Thị Lan',
    this.isSoloElder = false,
    this.onNavigateTab,
  });

  final String elderName;
  final bool isSoloElder;
  final ValueChanged<int>? onNavigateTab;

  @override
  State<NotificationScreen> createState() => _NotificationScreenState();
}

class _NotificationScreenState extends State<NotificationScreen> {
  String _filter = 'all'; // all | emergency | vital | payment
  bool _allRead = false;

  List<Map<String, dynamic>> _matchingNotices = [];
  Timer? _matchingRefresh;
  bool _loadingNotices = false;
  bool _matchingLoadFailed = false;

  @override
  void initState() {
    super.initState();
    _loadMatchingNotices();
    _matchingRefresh = Timer.periodic(
      const Duration(seconds: 15),
      (_) => _loadMatchingNotices(),
    );
  }

  @override
  void dispose() {
    _matchingRefresh?.cancel();
    super.dispose();
  }

  Future<void> _loadMatchingNotices() async {
    if (_loadingNotices) return;
    _loadingNotices = true;
    try {
      final result = await ApiClient.instance.getResult(
        '/service-requests/matching-notices',
      );
      final notices = (result.data as List).whereType<Map<String, dynamic>>();
      if (!mounted) return;
      setState(() {
        _matchingLoadFailed = false;
        _matchingNotices =
            [
              for (final booking in notices)
                for (final key in ['failedAt', 'warnedAt'])
                  if (booking[key] != null)
                    <String, dynamic>{
                      ...booking,
                      'failed': key == 'failedAt',
                      'sentAt': booking[key],
                    },
            ]..sort(
              (a, b) =>
                  b['sentAt'].toString().compareTo(a['sentAt'].toString()),
            );
      });
    } catch (_) {
      if (mounted) setState(() => _matchingLoadFailed = true);
    } finally {
      _loadingNotices = false;
    }
  }

  Widget _matchingNotice(Map<String, dynamic> notice) {
    final failed = notice['failed'] == true;
    final start = DateTime.tryParse(notice['startsAt'].toString());
    final time = start == null
        ? ''
        : ' · ${start.hour.toString().padLeft(2, '0')}:${start.minute.toString().padLeft(2, '0')} ${start.day}/${start.month}/${start.year}';
    return Card(
      child: ListTile(
        leading: Icon(
          failed ? Icons.event_busy : Icons.schedule,
          color: failed ? AppColors.danger : AppColors.primary,
        ),
        title: Text(
          failed
              ? 'Đã hết hạn tìm người chăm sóc'
              : 'Chưa tìm được người chăm sóc',
        ),
        subtitle: Text("${notice['serviceName']}$time"),
        onTap: () => Navigator.of(context).push(
          MaterialPageRoute<void>(
            builder: (_) =>
                CareBookingScreen(requestId: notice['bookingId'] as String),
          ),
        ),
      ),
    );
  }

  void _jumpToTab(int tabIndex) {
    Navigator.of(context).maybePop();
    widget.onNavigateTab?.call(tabIndex);
  }

  @override
  Widget build(BuildContext context) {
    final bool showEmergency = _filter == 'all' || _filter == 'emergency';
    final bool showVital = _filter == 'all' || _filter == 'vital';
    final bool showPayment = _filter == 'all' || _filter == 'payment';

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        child: Column(
          children: [
            Container(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 12),
              decoration: const BoxDecoration(
                color: AppColors.card,
                border: Border(bottom: BorderSide(color: Color(0x66BDC9C6))),
              ),
              child: Column(
                children: [
                  Row(
                    children: [
                      InkWell(
                        onTap: () => Navigator.of(context).maybePop(),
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
                              widget.elderName,
                              style: const TextStyle(
                                fontSize: 12,
                                fontWeight: FontWeight.w600,
                                color: AppColors.textSecondary,
                              ),
                            ),
                            const Text(
                              'Thông báo',
                              style: TextStyle(
                                fontSize: 21,
                                fontWeight: FontWeight.w700,
                                color: AppColors.textPrimary,
                              ),
                            ),
                          ],
                        ),
                      ),
                      InkWell(
                        onTap: () => setState(() => _allRead = true),
                        borderRadius: BorderRadius.circular(99),
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 11,
                            vertical: 6,
                          ),
                          decoration: BoxDecoration(
                            color: AppColors.mintBadge,
                            borderRadius: BorderRadius.circular(99),
                          ),
                          child: const Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.done_all_rounded,
                                size: 15,
                                color: AppColors.primary,
                              ),
                              SizedBox(width: 4),
                              Text(
                                'Đọc hết',
                                style: TextStyle(
                                  fontSize: 12,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.primary,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  Container(
                    padding: const EdgeInsets.all(4),
                    decoration: BoxDecoration(
                      color: const Color(0xFFF1F4F3),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Row(
                      children: [
                        _FilterTab(
                          label: 'Tất cả',
                          active: _filter == 'all',
                          onTap: () => setState(() => _filter = 'all'),
                        ),
                        _FilterTab(
                          label: 'Khẩn cấp',
                          active: _filter == 'emergency',
                          onTap: () => setState(() => _filter = 'emergency'),
                        ),
                        _FilterTab(
                          label: 'Chỉ số',
                          active: _filter == 'vital',
                          onTap: () => setState(() => _filter = 'vital'),
                        ),
                        _FilterTab(
                          label: 'Thanh toán',
                          active: _filter == 'payment',
                          onTap: () => setState(() => _filter = 'payment'),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: SingleChildScrollView(
                padding: const EdgeInsets.all(16),
                child: Center(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 440),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        if (_filter == 'all') ...[
                          for (final notice in _matchingNotices)
                            _matchingNotice(notice),
                          if (_matchingLoadFailed)
                            TextButton(
                              onPressed: _loadMatchingNotices,
                              child: const Text('Tải lại thông báo đặt lịch'),
                            ),
                        ],
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            const Expanded(
                              child: Text(
                                'Trong ngày · 02/12',
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                            ),
                            if (!_allRead) ...[
                              const SizedBox(width: 8),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 9,
                                  vertical: 3,
                                ),
                                decoration: BoxDecoration(
                                  color: const Color(0xFFFEE2E2),
                                  borderRadius: BorderRadius.circular(99),
                                ),
                                child: const Text(
                                  '2 mới',
                                  style: TextStyle(
                                    fontSize: 11.5,
                                    fontWeight: FontWeight.w700,
                                    color: Color(0xFFC82323),
                                  ),
                                ),
                              ),
                            ],
                          ],
                        ),
                        const SizedBox(height: 10),

                        if (showEmergency) ...[
                          Container(
                            padding: const EdgeInsets.all(16),
                            decoration: BoxDecoration(
                              color: AppColors.card,
                              borderRadius: BorderRadius.circular(20),
                              border: Border.all(
                                color: const Color(0xFFFECACA),
                              ),
                            ),
                            child: Column(
                              children: [
                                Row(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Container(
                                      width: 44,
                                      height: 44,
                                      decoration: BoxDecoration(
                                        color: const Color(0xFFFEE2E2),
                                        borderRadius: BorderRadius.circular(14),
                                      ),
                                      alignment: Alignment.center,
                                      child: const Text(
                                        'SOS',
                                        style: TextStyle(
                                          fontSize: 13,
                                          fontWeight: FontWeight.w800,
                                          color: Color(0xFFC82323),
                                        ),
                                      ),
                                    ),
                                    const SizedBox(width: 12),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Row(
                                            mainAxisAlignment:
                                                MainAxisAlignment.spaceBetween,
                                            children: [
                                              const Expanded(
                                                child: Text(
                                                  '18:45 · Trường hợp khẩn cấp',
                                                  overflow:
                                                      TextOverflow.ellipsis,
                                                  style: TextStyle(
                                                    fontSize: 12,
                                                    fontWeight: FontWeight.w700,
                                                    color: Color(0xFFC82323),
                                                  ),
                                                ),
                                              ),
                                              if (!_allRead)
                                                Container(
                                                  width: 9,
                                                  height: 9,
                                                  decoration:
                                                      const BoxDecoration(
                                                        color: Color(
                                                          0xFFC82323,
                                                        ),
                                                        shape: BoxShape.circle,
                                                      ),
                                                ),
                                            ],
                                          ),
                                          const SizedBox(height: 4),
                                          const Text(
                                            'Camera AI phát hiện hụt chân',
                                            style: TextStyle(
                                              fontSize: 15.5,
                                              fontWeight: FontWeight.w700,
                                              color: AppColors.textPrimary,
                                            ),
                                          ),
                                          const SizedBox(height: 4),
                                          const Text(
                                            'Đồng hồ AI đã hỏi thăm và Bà Lan xác nhận ổn. Staff trực camera đã ghi nhận an toàn.',
                                            style: TextStyle(
                                              fontSize: 13,
                                              color: AppColors.textSecondary,
                                              height: 1.4,
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 12),
                                InkWell(
                                  onTap: () {
                                    Navigator.of(context).push(
                                      MaterialPageRoute<void>(
                                        builder: (_) => CameraScreen(
                                          elderName: widget.elderName,
                                        ),
                                      ),
                                    );
                                  },
                                  borderRadius: BorderRadius.circular(13),
                                  child: Container(
                                    height: 42,
                                    decoration: BoxDecoration(
                                      color: const Color(0xFFFEE2E2),
                                      borderRadius: BorderRadius.circular(13),
                                    ),
                                    child: const Row(
                                      mainAxisAlignment:
                                          MainAxisAlignment.center,
                                      children: [
                                        Icon(
                                          Icons.videocam_outlined,
                                          size: 18,
                                          color: Color(0xFFC82323),
                                        ),
                                        SizedBox(width: 6),
                                        Text(
                                          'Xem lại Camera AI',
                                          style: TextStyle(
                                            fontSize: 13.5,
                                            fontWeight: FontWeight.w700,
                                            color: Color(0xFFC82323),
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(height: 12),
                        ],

                        if (showVital) ...[
                          Container(
                            padding: const EdgeInsets.all(16),
                            decoration: BoxDecoration(
                              color: AppColors.card,
                              borderRadius: BorderRadius.circular(20),
                              border: Border.all(color: AppColors.cardBorder),
                            ),
                            child: Column(
                              children: [
                                Row(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Container(
                                      width: 44,
                                      height: 44,
                                      decoration: BoxDecoration(
                                        color: const Color(0xFFFFEDE3),
                                        borderRadius: BorderRadius.circular(14),
                                      ),
                                      child: const Icon(
                                        Icons.monitor_heart_outlined,
                                        color: Color(0xFFD97706),
                                      ),
                                    ),
                                    const SizedBox(width: 12),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Row(
                                            mainAxisAlignment:
                                                MainAxisAlignment.spaceBetween,
                                            children: [
                                              const Expanded(
                                                child: Text(
                                                  '16:20 · Chỉ số bất thường',
                                                  overflow:
                                                      TextOverflow.ellipsis,
                                                  style: TextStyle(
                                                    fontSize: 12,
                                                    fontWeight: FontWeight.w700,
                                                    color: Color(0xFFD97706),
                                                  ),
                                                ),
                                              ),
                                              if (!_allRead)
                                                Container(
                                                  width: 9,
                                                  height: 9,
                                                  decoration:
                                                      const BoxDecoration(
                                                        color: Color(
                                                          0xFFD97706,
                                                        ),
                                                        shape: BoxShape.circle,
                                                      ),
                                                ),
                                            ],
                                          ),
                                          const SizedBox(height: 4),
                                          const Text(
                                            'Nhịp tim tăng 112 bpm (vượt 110)',
                                            style: TextStyle(
                                              fontSize: 15.5,
                                              fontWeight: FontWeight.w700,
                                              color: AppColors.textPrimary,
                                            ),
                                          ),
                                          const SizedBox(height: 4),
                                          const Text(
                                            'Đồng hồ AI tự động báo Staff trực theo dõi 5 phút. Hiện nhịp tim đã về mức 76 bpm.',
                                            style: TextStyle(
                                              fontSize: 13,
                                              color: AppColors.textSecondary,
                                              height: 1.4,
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 12),
                                InkWell(
                                  onTap: () {
                                    Navigator.of(context).push(
                                      MaterialPageRoute<void>(
                                        builder: (_) => HealthScreen(
                                          elderName: widget.elderName,
                                        ),
                                      ),
                                    );
                                  },
                                  borderRadius: BorderRadius.circular(13),
                                  child: Container(
                                    height: 42,
                                    decoration: BoxDecoration(
                                      color: const Color(0xFFF1F4F3),
                                      borderRadius: BorderRadius.circular(13),
                                      border: Border.all(
                                        color: AppColors.cardBorder,
                                      ),
                                    ),
                                    child: const Row(
                                      mainAxisAlignment:
                                          MainAxisAlignment.center,
                                      children: [
                                        Icon(
                                          Icons.watch_outlined,
                                          size: 18,
                                          color: AppColors.textPrimary,
                                        ),
                                        SizedBox(width: 6),
                                        Text(
                                          'Xem Chỉ Số Sức Khỏe',
                                          style: TextStyle(
                                            fontSize: 13.5,
                                            fontWeight: FontWeight.w700,
                                            color: AppColors.textPrimary,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(height: 12),
                        ],

                        if (showPayment) ...[
                          _SimpleNoticeCard(
                            icon: Icons.receipt_long_outlined,
                            iconBg: AppColors.mintBadge,
                            iconColor: AppColors.primary,
                            meta: '14:30 · Lịch sử thanh toán',
                            badgeText: 'Thành công',
                            title: '350.000đ · Dịch vụ Tắm rửa',
                            body:
                                'Mã đơn #CN-2412 · Đã thanh toán cho ca hỗ trợ tại nhà đã duyệt.',
                          ),
                          const SizedBox(height: 12),
                        ],

                        if (showVital) ...[
                          _SimpleNoticeCard(
                            icon: Icons.air_rounded,
                            iconBg: const Color(0xFFFFEDE3),
                            iconColor: const Color(0xFFD97706),
                            meta: '10:15 · Chỉ số bất thường',
                            metaColor: const Color(0xFFD97706),
                            title: 'Oxy máu SpO2 giảm nhẹ 93%',
                            body:
                                'Đồng hồ AI đã nhắc Bà Lan ngồi nghỉ và hít thở sâu. Hiện tại SpO2 ổn định 98%.',
                          ),
                          const SizedBox(height: 18),
                        ],

                        if (showPayment) ...[
                          const Text(
                            'Trước đó',
                            style: TextStyle(
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                              color: AppColors.textPrimary,
                            ),
                          ),
                          const SizedBox(height: 10),
                          _SimpleNoticeCard(
                            icon: Icons.credit_card_rounded,
                            iconBg: AppColors.mintBadge,
                            iconColor: AppColors.primary,
                            meta: '01/12 · Thanh toán định kỳ',
                            badgeText: 'Đã thanh toán',
                            title: '490.000đ · Gói AI Giám sát 24/7',
                            body:
                                'Bao gồm Camera AI, Đồng hồ AI và đội Staff trực phản ứng khẩn cấp.',
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
      bottomNavigationBar: CareNestBottomNavBar(
        currentIndex: 0,
        onTap: _jumpToTab,
      ),
    );
  }
}

class _FilterTab extends StatelessWidget {
  const _FilterTab({
    required this.label,
    required this.active,
    required this.onTap,
  });

  final String label;
  final bool active;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(9),
        child: Container(
          height: 30,
          alignment: Alignment.center,
          decoration: BoxDecoration(
            color: active ? AppColors.card : Colors.transparent,
            borderRadius: BorderRadius.circular(9),
          ),
          child: Text(
            label,
            style: TextStyle(
              fontSize: 12,
              fontWeight: active ? FontWeight.w700 : FontWeight.w600,
              color: active ? AppColors.textPrimary : AppColors.textSecondary,
            ),
          ),
        ),
      ),
    );
  }
}

class _SimpleNoticeCard extends StatelessWidget {
  const _SimpleNoticeCard({
    required this.icon,
    required this.iconBg,
    required this.iconColor,
    required this.meta,
    this.metaColor = AppColors.textSecondary,
    this.badgeText,
    required this.title,
    required this.body,
  });

  final IconData icon;
  final Color iconBg;
  final Color iconColor;
  final String meta;
  final Color metaColor;
  final String? badgeText;
  final String title;
  final String body;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 44,
            height: 44,
            decoration: BoxDecoration(
              color: iconBg,
              borderRadius: BorderRadius.circular(14),
            ),
            child: Icon(icon, color: iconColor),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Flexible(
                      child: Text(
                        meta,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                          color: metaColor,
                        ),
                      ),
                    ),
                    if (badgeText != null)
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: const Color(0xFFDCFCE7),
                          borderRadius: BorderRadius.circular(99),
                        ),
                        child: Text(
                          badgeText!,
                          style: const TextStyle(
                            fontSize: 11,
                            fontWeight: FontWeight.w700,
                            color: Color(0xFF15803D),
                          ),
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 4),
                Text(
                  title,
                  style: const TextStyle(
                    fontSize: 15.5,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textPrimary,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  body,
                  style: const TextStyle(
                    fontSize: 13,
                    color: AppColors.textSecondary,
                    height: 1.4,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
