import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';

/// Màn hình theo dõi chỉ số sức khỏe từ đồng hồ thông minh.
class HealthScreen extends StatelessWidget {
  const HealthScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: const [
          Text('Chỉ số sức khỏe', style: AppTextStyles.heading1),
          SizedBox(height: 6),
          Text(
            'Đồng bộ liên tục từ thiết bị đeo của người thân',
            style: AppTextStyles.subtitle,
          ),
          SizedBox(height: 16),
          _HealthMetricTile(
            label: 'Nhịp tim',
            value: '74 bpm',
            icon: Icons.favorite_outline_rounded,
          ),
          SizedBox(height: 12),
          _HealthMetricTile(
            label: 'Huyết áp',
            value: '122 / 78 mmHg',
            icon: Icons.monitor_heart_outlined,
          ),
          SizedBox(height: 12),
          _HealthMetricTile(
            label: 'SpO₂',
            value: '98%',
            icon: Icons.air_rounded,
          ),
        ],
      ),
    );
  }
}

class _HealthMetricTile extends StatelessWidget {
  const _HealthMetricTile({
    required this.label,
    required this.value,
    required this.icon,
  });

  final String label;
  final String value;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Row(
        children: [
          Container(
            width: 44,
            height: 44,
            decoration: BoxDecoration(
              color: AppColors.mintBadge,
              borderRadius: BorderRadius.circular(12),
            ),
            child: Icon(icon, color: AppColors.primary),
          ),
          const SizedBox(width: 14),
          Expanded(child: Text(label, style: AppTextStyles.fieldLabel)),
          const SizedBox(width: 8),
          Flexible(
            flex: 0,
            child: FittedBox(
              fit: BoxFit.scaleDown,
              child: Text(value, style: AppTextStyles.heading2),
            ),
          ),
        ],
      ),
    );
  }
}
