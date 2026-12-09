import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';

/// Trang chủ dành cho Đối tác Người chăm sóc (CAREGIVER) sau khi đăng nhập/đăng ký (Figma 78:928).
class CaregiverHomeScreen extends StatelessWidget {
  const CaregiverHomeScreen({super.key});

  Future<void> _confirmLogout(BuildContext context) async {
    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext ctx) => AlertDialog(
        title: const Text('Đăng xuất tài khoản'),
        content: const Text(
          'Bạn có chắc muốn đăng xuất khỏi tài khoản Đối tác Người chăm sóc?',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: AppColors.danger),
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
    final String status = session.recruitmentStatus ?? 'PENDING';
    final bool isApproved = status == 'APPROVED';

    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        surfaceTintColor: Colors.transparent,
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'CareNest · Đối tác Người chăm sóc',
              style: TextStyle(
                fontSize: 12,
                fontWeight: FontWeight.w700,
                color: AppColors.primary,
              ),
            ),
            Text(
              session.fullName ?? 'Đối tác Người chăm sóc',
              style: AppTextStyles.heading2,
            ),
          ],
        ),
        actions: [
          PopupMenuButton<String>(
            tooltip: 'Menu tài khoản',
            icon: const CircleAvatar(
              radius: 18,
              backgroundColor: AppColors.mintBadge,
              child: Icon(Icons.person_rounded, color: AppColors.primary),
            ),
            onSelected: (String value) {
              if (value == 'logout') {
                _confirmLogout(context);
              }
            },
            itemBuilder: (_) => [
              PopupMenuItem<String>(
                enabled: false,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      session.fullName ?? 'Caregiver',
                      style: AppTextStyles.fieldLabel,
                    ),
                    Text(
                      session.phone ?? '',
                      style: AppTextStyles.caption,
                    ),
                  ],
                ),
              ),
              const PopupMenuDivider(),
              const PopupMenuItem<String>(
                value: 'logout',
                child: Row(
                  children: [
                    Icon(Icons.logout_rounded, color: AppColors.danger, size: 19),
                    SizedBox(width: 8),
                    Text(
                      'Đăng xuất',
                      style: TextStyle(
                        color: AppColors.danger,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(width: 8),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: AppColors.card,
              borderRadius: BorderRadius.circular(18),
              border: Border.all(color: AppColors.cardBorder),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(
                      isApproved
                          ? Icons.verified_rounded
                          : Icons.hourglass_top_rounded,
                      color:
                          isApproved ? AppColors.success : AppColors.warning,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        isApproved
                            ? 'Hồ sơ đã được Manager phê duyệt'
                            : 'Hồ sơ đang chờ Manager xét duyệt',
                        style: AppTextStyles.heading2,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Text(
                  isApproved
                      ? 'Bạn đã sẵn sàng nhận các ca hỗ trợ tắm rửa, dọn dẹp và chăm sóc tại nhà.'
                      : 'Manager trên cổng Web CareNest sẽ kiểm tra giấy tờ xác minh và kích hoạt nhận ca cho bạn.',
                  style: AppTextStyles.subtitle,
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          Material(
            color: AppColors.card,
            clipBehavior: Clip.antiAlias,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: const BorderSide(color: AppColors.cardBorder),
            ),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text('Tài khoản & Ca làm việc', style: AppTextStyles.heading2),
                  const SizedBox(height: 10),
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: const Icon(
                      Icons.phone_outlined,
                      color: AppColors.primary,
                    ),
                    title: const Text('Số điện thoại đăng ký'),
                    subtitle: Text(session.phone ?? 'Chưa cập nhật'),
                  ),
                  const Divider(height: 1),
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: const Icon(
                      Icons.logout_rounded,
                      color: AppColors.danger,
                    ),
                    title: const Text(
                      'Đăng xuất tài khoản',
                      style: TextStyle(
                        color: AppColors.danger,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    onTap: () => _confirmLogout(context),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
