import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';

/// Màn hình quản lý lịch uống thuốc hàng ngày.
class MedicationScreen extends StatelessWidget {
  const MedicationScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: const Text('Lịch uống thuốc', style: AppTextStyles.heading2),
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: AppColors.card,
              borderRadius: BorderRadius.circular(16),
              border: Border.all(color: AppColors.cardBorder),
            ),
            child: const Row(
              children: [
                Icon(Icons.medication_rounded, color: AppColors.primary),
                SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text('Amlodipine 5mg', style: AppTextStyles.fieldLabel),
                      SizedBox(height: 4),
                      Text('08:00 • Sau ăn sáng', style: AppTextStyles.caption),
                    ],
                  ),
                ),
                Text('Đã nhắc', style: AppTextStyles.link),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
