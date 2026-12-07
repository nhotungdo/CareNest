import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/shared/widgets/sos_button.dart';

/// Màn hình cảnh báo và hỗ trợ khẩn cấp SOS.
class EmergencyScreen extends StatelessWidget {
  const EmergencyScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: const Text('Cảnh báo khẩn cấp', style: AppTextStyles.heading2),
      ),
      body: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            const Icon(
              Icons.warning_amber_rounded,
              size: 64,
              color: AppColors.danger,
            ),
            const SizedBox(height: 16),
            const Text(
              'Gửi tín hiệu khẩn cấp SOS tới người thân và điều phối viên gần nhất.',
              textAlign: TextAlign.center,
              style: AppTextStyles.body,
            ),
            const SizedBox(height: 24),
            SosButton(
              label: 'Xác nhận phát tín hiệu SOS',
              onPressed: () {
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(
                    content: Text('Đã gửi cảnh báo SOS tới người thân.'),
                  ),
                );
              },
            ),
          ],
        ),
      ),
    );
  }
}
