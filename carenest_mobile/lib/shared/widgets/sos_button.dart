import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';

/// Nút gọi khẩn cấp SOS dùng chung cho người cao tuổi và người thân.
class SosButton extends StatelessWidget {
  const SosButton({
    super.key,
    required this.onPressed,
    this.label = 'SOS Khẩn cấp',
  });

  final VoidCallback onPressed;
  final String label;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      height: 52,
      child: ElevatedButton.icon(
        onPressed: onPressed,
        style: ElevatedButton.styleFrom(
          backgroundColor: AppColors.danger,
          foregroundColor: Colors.white,
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(12),
          ),
          textStyle: const TextStyle(
            fontSize: 15.5,
            fontWeight: FontWeight.w700,
          ),
        ),
        icon: const Icon(Icons.emergency_rounded, size: 22),
        label: Text(label),
      ),
    );
  }
}
