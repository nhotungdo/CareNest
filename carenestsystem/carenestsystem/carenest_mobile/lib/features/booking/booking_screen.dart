import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/shared/widgets/service_card.dart';

/// Màn hình đặt lịch dịch vụ chăm sóc tại nhà.
class BookingScreen extends StatelessWidget {
  const BookingScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: const [
          Text('Đặt lịch chăm sóc', style: AppTextStyles.heading1),
          SizedBox(height: 6),
          Text(
            'Chọn dịch vụ và người chăm sóc phù hợp cho người thân',
            style: AppTextStyles.subtitle,
          ),
          SizedBox(height: 16),
          ServiceCard(
            title: 'Chăm sóc sinh hoạt cá nhân',
            description: 'Tắm rửa, vệ sinh, hỗ trợ ăn uống',
            priceLabel: '180.000đ/giờ',
            icon: Icons.volunteer_activism_outlined,
          ),
          SizedBox(height: 12),
          ServiceCard(
            title: 'Đồng hành khám bệnh',
            description: 'Đưa đón và hỗ trợ làm thủ tục y tế',
            priceLabel: '220.000đ/giờ',
            icon: Icons.local_hospital_outlined,
          ),
        ],
      ),
    );
  }
}
