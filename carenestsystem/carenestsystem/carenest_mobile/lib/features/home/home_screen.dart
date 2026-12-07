import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/features/booking/booking_screen.dart';
import 'package:carenest_mobile/features/camera/camera_screen.dart';
import 'package:carenest_mobile/features/emergency/emergency_screen.dart';
import 'package:carenest_mobile/features/health/health_screen.dart';
import 'package:carenest_mobile/features/profile/profile_screen.dart';
import 'package:carenest_mobile/features/watch/companion_settings_screen.dart';
import 'package:carenest_mobile/features/watch/watch_simulator_screen.dart';
import 'package:carenest_mobile/shared/widgets/bottom_nav_bar.dart';
import 'package:carenest_mobile/shared/widgets/service_card.dart';
import 'package:carenest_mobile/shared/widgets/sos_button.dart';

/// Màn hình chính tích hợp điều hướng 5 tab của CareNest.
class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  int _currentIndex = 0;

  static const List<Widget> _tabs = <Widget>[
    _HomeDashboardTab(),
    HealthScreen(),
    CameraScreen(),
    BookingScreen(),
    ProfileScreen(),
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(child: _tabs[_currentIndex]),
      bottomNavigationBar: CareNestBottomNavBar(
        currentIndex: _currentIndex,
        onTap: (int index) => setState(() => _currentIndex = index),
      ),
    );
  }
}

class _HomeDashboardTab extends StatelessWidget {
  const _HomeDashboardTab();

  @override
  Widget build(BuildContext context) {
    return SingleChildScrollView(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Text('Tổng quan chăm sóc', style: AppTextStyles.heading1),
          const SizedBox(height: 6),
          const Text(
            'Theo dõi tình trạng người thân theo thời gian thực',
            style: AppTextStyles.subtitle,
          ),
          const SizedBox(height: 16),
          SosButton(
            onPressed: () {
              Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (_) => const EmergencyScreen(),
                ),
              );
            },
          ),
          const SizedBox(height: 16),
          Row(
            children: [
              Expanded(
                child: FilledButton.icon(
                  style: FilledButton.styleFrom(
                    backgroundColor: AppColors.primary,
                    padding: const EdgeInsets.symmetric(vertical: 12),
                  ),
                  onPressed: () {
                    Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => const WatchSimulatorScreen(),
                      ),
                    );
                  },
                  icon: const Icon(Icons.watch_rounded, size: 18),
                  label: const Text('Đồng hồ AI (UC-22)'),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: OutlinedButton.icon(
                  style: OutlinedButton.styleFrom(
                    foregroundColor: AppColors.primary,
                    padding: const EdgeInsets.symmetric(vertical: 12),
                  ),
                  onPressed: () {
                    Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => const CompanionSettingsScreen(),
                      ),
                    );
                  },
                  icon: const Icon(Icons.tune_rounded, size: 18),
                  label: const Text('Cài đặt AI (UC-21)'),
                ),
              ),
            ],
          ),
          const SizedBox(height: 20),
          const Text('Dịch vụ nổi bật', style: AppTextStyles.heading2),
          const SizedBox(height: 12),
          const ServiceCard(
            title: 'Tắm rửa & vệ sinh cá nhân',
            description: 'Hỗ trợ sinh hoạt an toàn tại nhà',
            priceLabel: '180.000đ/giờ',
            icon: Icons.clean_hands_outlined,
          ),
          const SizedBox(height: 12),
          const ServiceCard(
            title: 'Theo dõi thuốc & chỉ số',
            description: 'Nhắc lịch uống thuốc và đo huyết áp',
            priceLabel: '150.000đ/giờ',
            icon: Icons.medication_outlined,
          ),
        ],
      ),
    );
  }
}
