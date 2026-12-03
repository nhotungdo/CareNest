import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';

/// Thanh điều hướng dưới dùng chung giữa các màn hình chính.
class CareNestBottomNavBar extends StatelessWidget {
  const CareNestBottomNavBar({
    super.key,
    required this.currentIndex,
    required this.onTap,
  });

  final int currentIndex;
  final ValueChanged<int> onTap;

  @override
  Widget build(BuildContext context) {
    return NavigationBar(
      selectedIndex: currentIndex,
      onDestinationSelected: onTap,
      backgroundColor: AppColors.card,
      indicatorColor: AppColors.mintBadge,
      destinations: const [
        NavigationDestination(
          icon: Icon(Icons.home_outlined),
          selectedIcon: Icon(Icons.home_rounded, color: AppColors.primary),
          label: 'Trang chủ',
        ),
        NavigationDestination(
          icon: Icon(Icons.favorite_outline_rounded),
          selectedIcon: Icon(Icons.favorite_rounded, color: AppColors.primary),
          label: 'Sức khỏe',
        ),
        NavigationDestination(
          icon: Icon(Icons.videocam_outlined),
          selectedIcon: Icon(Icons.videocam_rounded, color: AppColors.primary),
          label: 'Camera',
        ),
        NavigationDestination(
          icon: Icon(Icons.calendar_today_outlined),
          selectedIcon: Icon(Icons.calendar_today_rounded, color: AppColors.primary),
          label: 'Đặt lịch',
        ),
        NavigationDestination(
          icon: Icon(Icons.person_outline_rounded),
          selectedIcon: Icon(Icons.person_rounded, color: AppColors.primary),
          label: 'Cá nhân',
        ),
      ],
    );
  }
}
