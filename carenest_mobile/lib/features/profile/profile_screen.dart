import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/features/booking/draft_requests_screen.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/elder/elder_list_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/features/feedback/feedback_screen.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/features/medication/medication_screen.dart';
import 'package:carenest_mobile/features/notifications/notification_screen.dart';
import 'package:carenest_mobile/features/package/service_package_screen.dart';
import 'package:carenest_mobile/features/package/transaction_history_screen.dart';
import 'package:carenest_mobile/features/profile/device_request_screen.dart';

/// Màn hình Hồ sơ & Thiết bị (Tab "Hồ sơ") chuẩn Figma gốc (78:1440),
/// tích hợp quản lý Hồ sơ Người cao tuổi & SĐT khẩn cấp (UC-05) và Đăng xuất (UC-02).
class ProfileScreen extends StatelessWidget {
  const ProfileScreen({
    super.key,
    this.activeElder,
    this.onReloadElders,
    this.onNavigateTab,
  });

  final ElderProfileModel? activeElder;
  final VoidCallback? onReloadElders;
  final ValueChanged<int>? onNavigateTab;

  int _computeAge(String? dob) {
    if (dob == null || dob.isEmpty) return 76;
    final DateTime? parsed = DateTime.tryParse(dob);
    if (parsed == null) return 76;
    final DateTime now = DateTime.now();
    int diff = now.year - parsed.year;
    if (now.month < parsed.month ||
        (now.month == parsed.month && now.day < parsed.day)) {
      diff -= 1;
    }
    return diff > 0 ? diff : 76;
  }

  Future<void> _openElderManager(BuildContext context) async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => const ElderListScreen(),
      ),
    );
    onReloadElders?.call();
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
    final String elderName = activeElder?.displayName ?? 'Bà Nguyễn Thị Lan';
    final int elderAge = _computeAge(activeElder?.dateOfBirth);
    final String familyLine;
    if (activeElder != null) {
      if (activeElder!.guardians.isNotEmpty) {
        final String rep = activeElder!.guardians
            .map((GuardianLinkModel g) => g.fullName)
            .where((String s) => s.isNotEmpty)
            .join(', ');
        familyLine =
            'Người giám hộ: $rep (${activeElder!.relationshipWithFamily ?? 'Người giám hộ'})';
      } else {
        final String rep = activeElder!.familyMemberName ??
            session.fullName ??
            'Nguyễn Minh Anh';
        familyLine =
            'Người giám hộ: $rep (${activeElder!.relationshipWithFamily ?? 'Người giám hộ'})';
      }
    } else if (session.fullName != null && session.fullName!.isNotEmpty) {
      familyLine = 'Người giám hộ: ${session.fullName!} (Con gái)';
    } else {
      familyLine = 'Người giám hộ: Nguyễn Minh Anh (Con gái)';
    }

    return Column(
      children: [
        // Top Header (Figma 78:1441)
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
              const Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'CareNest · Người giám hộ',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: AppColors.primary,
                      letterSpacing: 0.25,
                    ),
                  ),
                  SizedBox(height: 2),
                  Text(
                    'Hồ sơ & Thiết bị',
                    style: TextStyle(
                      fontSize: 23,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textPrimary,
                      letterSpacing: -0.25,
                    ),
                  ),
                ],
              ),
              InkWell(
                onTap: () {
                  Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => NotificationScreen(
                        elderName: elderName,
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

        // Main Content (Figma 78:1451)
        Expanded(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 440),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    // Elder Summary Card (tappable -> UC-05 Manage Elderly Profiles & Emergency Contact)
                    Material(
                      color: AppColors.card,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(20),
                        side: const BorderSide(color: AppColors.cardBorder),
                      ),
                      child: InkWell(
                        onTap: () => _openElderManager(context),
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
                                        fontSize: 18,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.textPrimary,
                                      ),
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      '$elderAge tuổi · Người được theo dõi',
                                      style: const TextStyle(
                                        fontSize: 14,
                                        fontWeight: FontWeight.w500,
                                        color: AppColors.textSecondary,
                                      ),
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      familyLine,
                                      style: const TextStyle(
                                        fontSize: 12.5,
                                        fontWeight: FontWeight.w600,
                                        color: AppColors.primary,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                              const Icon(
                                Icons.chevron_right_rounded,
                                color: AppColors.textSecondary,
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 16),

                    // Gói dịch vụ & Thanh toán QR (chỉ hiển thị cho Family Member, ẩn hoàn toàn với Người cao tuổi)
                    if (!session.isSoloElder) ...[
                      Material(
                        color: AppColors.card,
                        clipBehavior: Clip.antiAlias,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(20),
                          side: const BorderSide(
                            color: AppColors.primary,
                            width: 1.2,
                          ),
                        ),
                        child: _DeviceLinkRow(
                          iconBg: const Color(0xFFFEF3C7),
                          iconColor: const Color(0xFFB45309),
                          icon: Icons.workspace_premium_rounded,
                          title: 'Đăng ký & Thanh toán',
                          subtitle:
                              'Gói Cơ bản / Dùng thử 3 tháng · Cấp mã Serial thiết bị',
                          onTap: () async {
                            await Navigator.of(context).push(
                              MaterialPageRoute<void>(
                                builder: (_) => ServicePackageScreen(
                                  initialElderId: activeElder?.id,
                                ),
                              ),
                            );
                            onReloadElders?.call();
                          },
                        ),
                      ),
                      const SizedBox(height: 10),
                      Material(
                        color: AppColors.card,
                        clipBehavior: Clip.antiAlias,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(20),
                          side: const BorderSide(color: AppColors.cardBorder),
                        ),
                        child: _DeviceLinkRow(
                          iconBg: const Color(0xFFE0F2FE),
                          iconColor: const Color(0xFF0369A1),
                          icon: Icons.receipt_long_rounded,
                          title: 'Lịch sử giao dịch',
                          subtitle:
                              'Xem các khoản thanh toán gói, đặt lịch & hoàn trả',
                          onTap: () async {
                            await Navigator.of(context).push(
                              MaterialPageRoute<void>(
                                builder: (_) => const TransactionHistoryScreen(),
                              ),
                            );
                          },
                        ),
                      ),
                      const SizedBox(height: 16),
                    ],

                    // Section 1: Thiết bị AI giám sát
                    const Text(
                      'Thiết bị AI giám sát',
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
                          _DeviceLinkRow(
                            iconBg: const Color(0xFFDCFCE7),
                            iconColor: const Color(0xFF15803D),
                            icon: Icons.videocam_outlined,
                            title: 'Camera AI Phòng khách',
                            subtitle: 'Đang bật · Phát hiện ngã & đột quỵ',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) =>
                                      CameraScreen(elderName: elderName),
                                ),
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _DeviceLinkRow(
                            iconBg: AppColors.mintBadge,
                            iconColor: AppColors.primary,
                            icon: Icons.watch_outlined,
                            title: 'Đồng hồ AI (CareWatch)',
                            subtitle: 'Pin 84% · Tự động báo Staff trực',
                            onTap: () {
                              if (onNavigateTab != null) {
                                onNavigateTab!(1);
                              } else {
                                Navigator.of(context).push(
                                  MaterialPageRoute<void>(
                                    builder: (_) =>
                                        HealthScreen(elderName: elderName),
                                  ),
                                );
                              }
                            },
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    // Section 2: Dịch vụ & Đánh giá
                    const Text(
                      'Dịch vụ & Đánh giá',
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
                          _SimpleMenuRow(
                            icon: Icons.volunteer_activism_outlined,
                            iconColor: AppColors.primary,
                            title: 'Đặt dịch vụ ngoài & Duyệt lịch',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => DraftRequestsScreen(
                                    initialElderId: activeElder?.id,
                                  ),
                                ),
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SimpleMenuRow(
                            icon: Icons.event_note_outlined,
                            iconColor: const Color(0xFF7C3AED),
                            title: 'Lịch AI tự nhắc uống thuốc',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => const MedicationScreen(),
                                ),
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SimpleMenuRow(
                            icon: Icons.medical_information_outlined,
                            iconColor: AppColors.primary,
                            title: 'Nộp hồ sơ bệnh án',
                            onTap: () {
                              Navigator.of(context).pushNamed(
                                AppRoutes.medicalRecords,
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SimpleMenuRow(
                            icon: Icons.star_outline_rounded,
                            iconColor: const Color(0xFFD97706),
                            title: 'Đánh giá Sản phẩm AI & Người chăm sóc',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => const FeedbackScreen(),
                                ),
                              );
                            },
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SimpleMenuRow(
                            icon: Icons.build_circle_outlined,
                            iconColor: AppColors.primary,
                            title: 'Yêu cầu thiết bị',
                            onTap: () {
                              Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => DeviceRequestScreen(
                                    activeElder: activeElder,
                                  ),
                                ),
                              );
                            },
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),

                    // Section 3: Cài đặt hệ thống
                    const Text(
                      'Cài đặt hệ thống',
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
                          _SimpleMenuRow(
                            icon: Icons.alarm_outlined,
                            iconColor: AppColors.textPrimary,
                            title: 'Ngưỡng cảnh báo & Khẩn cấp',
                            onTap: () => _openElderManager(context),
                          ),
                          const Divider(height: 1, color: Color(0x4DBDC9C6)),
                          _SimpleMenuRow(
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

class _DeviceLinkRow extends StatelessWidget {
  const _DeviceLinkRow({
    required this.iconBg,
    required this.iconColor,
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.onTap,
  });

  final Color iconBg;
  final Color iconColor;
  final IconData icon;
  final String title;
  final String subtitle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 13),
        child: Row(
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: iconBg,
                borderRadius: BorderRadius.circular(16),
              ),
              child: Icon(icon, size: 23, color: iconColor),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: const TextStyle(
                      fontSize: 15.5,
                      fontWeight: FontWeight.w600,
                      color: AppColors.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    subtitle,
                    style: const TextStyle(
                      fontSize: 13.5,
                      color: AppColors.textSecondary,
                    ),
                  ),
                ],
              ),
            ),
            const Icon(
              Icons.chevron_right_rounded,
              color: AppColors.textSecondary,
            ),
          ],
        ),
      ),
    );
  }
}

class _SimpleMenuRow extends StatelessWidget {
  const _SimpleMenuRow({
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
                  fontWeight: FontWeight.w500,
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
