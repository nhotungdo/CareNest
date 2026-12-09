import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';

/// Màn hình Camera AI & Sự cố chuẩn Figma gốc (79:2710).
class CameraScreen extends StatefulWidget {
  const CameraScreen({
    super.key,
    this.elderName = 'Bà Nguyễn Thị Lan',
    this.isSoloElder = false,
  });

  final String elderName;
  final bool isSoloElder;

  @override
  State<CameraScreen> createState() => _CameraScreenState();
}

class _CameraScreenState extends State<CameraScreen> {
  int _scenarioIndex = 0; // 0: Bình thường, 1: Nghi đột quỵ, 2: SOS Không phản hồi

  void _showActionFeedback(String text) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text(text),
          behavior: SnackBarBehavior.floating,
        ),
      );
  }

  @override
  Widget build(BuildContext context) {
    final bool isNormal = _scenarioIndex == 0;
    final bool isStrokeWarning = _scenarioIndex == 1;

    final String bannerTitle = isNormal
        ? 'An toàn · Không có bất thường'
        : isStrokeWarning
            ? 'Cảnh báo · Nghi ngờ choáng / đột quỵ'
            : 'KHẨN CẤP · SOS Không phản hồi';
    final String bannerDesc = isNormal
        ? 'Camera AI đang theo dõi dấu hiệu té ngã và đột quỵ 24/7.'
        : isStrokeWarning
            ? 'Camera AI phát hiện dáng đi loạng choạng bất thường tại phòng khách.'
            : 'Nằm bất động quá 25 giây, Đồng hồ AI hỏi thăm chưa có tiếng trả lời!';
    final Color bannerColor = isNormal
        ? const Color(0xFF15803D)
        : isStrokeWarning
            ? const Color(0xFFD97706)
            : const Color(0xFFC82323);
    final Color bannerBg = isNormal
        ? const Color(0xFFDCFCE7)
        : isStrokeWarning
            ? const Color(0xFFFFEDE3)
            : const Color(0xFFFEE2E2);

    final List<String> steps = isNormal
        ? const <String>[
            '1. Camera AI: Đang giám sát tư thế & chuyển động.',
            '2. Đồng hồ AI: Sẵn sàng phát giọng nói hỏi thăm.',
            '3. Staff trực camera: Tiếp nhận khi không có phản hồi.',
          ]
        : isStrokeWarning
            ? <String>[
                '1. Camera AI: Phát hiện dáng đứng bất thường (89%).',
                widget.isSoloElder
                    ? '2. Đồng hồ AI: Đang phát giọng nói hỏi thăm sức khỏe của bạn.'
                    : '2. Đồng hồ AI: Đang phát giọng nói hỏi thăm Bác.',
                '3. Staff trực camera: Đang mở luồng trực tiếp để theo dõi.',
              ]
            : const <String>[
                '1. Camera AI: Xác nhận ngã nằm bất động tại phòng khách.',
                '2. Đồng hồ AI: Hỏi thăm 2 lần không nhận được phản hồi.',
                '3. Staff trực camera: Đã nhận SOS đỏ & gọi SĐT khẩn cấp!',
              ];

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        child: Column(
          children: [
            Container(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
              decoration: const BoxDecoration(
                color: AppColors.card,
                border: Border(
                  bottom: BorderSide(color: Color(0x66BDC9C6)),
                ),
              ),
              child: Row(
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
                          widget.isSoloElder
                              ? 'Camera AI bảo vệ tại nhà'
                              : 'Camera AI & Sự cố',
                          style: const TextStyle(
                            fontSize: 20,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          widget.elderName,
                          style: const TextStyle(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w500,
                            color: AppColors.textSecondary,
                          ),
                        ),
                      ],
                    ),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    decoration: BoxDecoration(
                      color: const Color(0xFFDCFCE7),
                      borderRadius: BorderRadius.circular(99),
                    ),
                    child: const Text(
                      'AI Đang bật',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: Color(0xFF15803D),
                      ),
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
                        // 1. Live Camera Feed Card
                        Container(
                          clipBehavior: Clip.antiAlias,
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: Column(
                            children: [
                              Container(
                                height: 220,
                                width: double.infinity,
                                decoration: const BoxDecoration(
                                  gradient: LinearGradient(
                                    begin: Alignment.topCenter,
                                    end: Alignment.bottomCenter,
                                    colors: [
                                      Color(0xFF2D3333),
                                      Color(0xFF1E2222),
                                    ],
                                  ),
                                ),
                                child: Stack(
                                  children: [
                                    const Center(
                                      child: Icon(
                                        Icons.videocam_rounded,
                                        size: 48,
                                        color: Color(0x44FFFFFF),
                                      ),
                                    ),
                                    Positioned(
                                      left: 12,
                                      right: 12,
                                      bottom: 10,
                                      child: Row(
                                        mainAxisAlignment:
                                            MainAxisAlignment.spaceBetween,
                                        children: [
                                          Expanded(
                                            child: Row(
                                              children: [
                                                Container(
                                                  width: 9,
                                                  height: 9,
                                                  decoration:
                                                      const BoxDecoration(
                                                    color: Color(0xFFEF4444),
                                                    shape: BoxShape.circle,
                                                  ),
                                                ),
                                                const SizedBox(width: 6),
                                                const Flexible(
                                                  child: Text(
                                                    'Phòng khách · Trực tiếp',
                                                    overflow:
                                                        TextOverflow.ellipsis,
                                                    style: TextStyle(
                                                      fontSize: 12.5,
                                                      fontWeight:
                                                          FontWeight.w600,
                                                      color: Colors.white,
                                                    ),
                                                  ),
                                                ),
                                              ],
                                            ),
                                          ),
                                          const SizedBox(width: 8),
                                          const Text(
                                            '19:02 · 02/12',
                                            style: TextStyle(
                                              fontSize: 12,
                                              fontWeight: FontWeight.w500,
                                              color: Color(0xCCFFFFFF),
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                              Padding(
                                padding: const EdgeInsets.all(16),
                                child: Row(
                                  children: [
                                    Container(
                                      width: 34,
                                      height: 34,
                                      decoration: BoxDecoration(
                                        color: bannerBg,
                                        shape: BoxShape.circle,
                                      ),
                                      child: Icon(
                                        isNormal
                                            ? Icons.check_circle_rounded
                                            : Icons.warning_amber_rounded,
                                        size: 20,
                                        color: bannerColor,
                                      ),
                                    ),
                                    const SizedBox(width: 12),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Text(
                                            bannerTitle,
                                            style: const TextStyle(
                                              fontSize: 15,
                                              fontWeight: FontWeight.w700,
                                              color: AppColors.textPrimary,
                                            ),
                                          ),
                                          const SizedBox(height: 3),
                                          Text(
                                            bannerDesc,
                                            style: AppTextStyles.subtitle,
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 16),

                        // 2. AI Simulation Switcher Card
                        Container(
                          padding: const EdgeInsets.all(17),
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              const Row(
                                mainAxisAlignment:
                                    MainAxisAlignment.spaceBetween,
                                children: [
                                  Expanded(
                                    child: Text(
                                      'Mô phỏng luồng xử lý AI',
                                      overflow: TextOverflow.ellipsis,
                                      style: TextStyle(
                                        fontSize: 16,
                                        fontWeight: FontWeight.w700,
                                        color: AppColors.textPrimary,
                                      ),
                                    ),
                                  ),
                                  SizedBox(width: 8),
                                  Text(
                                    'Thử nghiệm',
                                    style: TextStyle(
                                      fontSize: 12.5,
                                      fontWeight: FontWeight.w600,
                                      color: AppColors.textSecondary,
                                    ),
                                  ),
                                ],
                              ),
                              const SizedBox(height: 14),
                              Row(
                                children: [
                                  _ScenarioTile(
                                    label: 'Bình thường',
                                    icon: Icons.check_circle_outline_rounded,
                                    activeColor: AppColors.primary,
                                    activeBg: const Color(0xFFEAFBF7),
                                    selected: _scenarioIndex == 0,
                                    onTap: () =>
                                        setState(() => _scenarioIndex = 0),
                                  ),
                                  const SizedBox(width: 8),
                                  _ScenarioTile(
                                    label: 'Nghi đột quỵ',
                                    icon: Icons.warning_amber_rounded,
                                    activeColor: const Color(0xFFD97706),
                                    activeBg: const Color(0xFFFFF7ED),
                                    selected: _scenarioIndex == 1,
                                    onTap: () =>
                                        setState(() => _scenarioIndex = 1),
                                  ),
                                  const SizedBox(width: 8),
                                  _ScenarioTile(
                                    label: 'Không phản hồi',
                                    badgeText: 'SOS',
                                    activeColor: const Color(0xFFC82323),
                                    activeBg: const Color(0xFFFEF2F2),
                                    selected: _scenarioIndex == 2,
                                    onTap: () =>
                                        setState(() => _scenarioIndex = 2),
                                  ),
                                ],
                              ),
                              const SizedBox(height: 14),
                              Container(
                                padding: const EdgeInsets.all(14),
                                decoration: BoxDecoration(
                                  color: const Color(0xFFF1F4F3),
                                  borderRadius: BorderRadius.circular(16),
                                ),
                                child: Column(
                                  children: steps.map((String step) {
                                    return Padding(
                                      padding: const EdgeInsets.symmetric(
                                        vertical: 5,
                                      ),
                                      child: Row(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Container(
                                            margin:
                                                const EdgeInsets.only(top: 5),
                                            width: 8,
                                            height: 8,
                                            decoration: BoxDecoration(
                                              color: bannerColor,
                                              shape: BoxShape.circle,
                                            ),
                                          ),
                                          const SizedBox(width: 10),
                                          Expanded(
                                            child: Text(
                                              step,
                                              style: const TextStyle(
                                                fontSize: 13.5,
                                                fontWeight: FontWeight.w500,
                                                color: AppColors.textPrimary,
                                                height: 1.35,
                                              ),
                                            ),
                                          ),
                                        ],
                                      ),
                                    );
                                  }).toList(),
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 16),

                        // 3. Emergency Actions Card
                        Container(
                          padding: const EdgeInsets.all(17),
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              const Text(
                                'Liên hệ & Xử lý khẩn cấp',
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                              const SizedBox(height: 14),
                              _EmergencyActionBtn(
                                bgColor: AppColors.primary,
                                fgColor: Colors.white,
                                icon: Icons.volume_up_rounded,
                                label: 'Nói chuyện qua Camera',
                                trailingText: 'Phòng khách',
                                trailingBg: const Color(0x26FFFFFF),
                                onTap: () => _showActionFeedback(
                                  'Đang mở đàm thoại 2 chiều qua Camera Phòng khách...',
                                ),
                              ),
                              const SizedBox(height: 10),
                              _EmergencyActionBtn(
                                bgColor: AppColors.mintBadge,
                                fgColor: AppColors.primary,
                                icon: Icons.support_agent_rounded,
                                label: 'Gọi Staff trực camera',
                                trailingText: 'Trực 24/7',
                                onTap: () => _showActionFeedback(
                                  'Đang kết nối tới trạm Staff trực camera 24/7...',
                                ),
                              ),
                              const SizedBox(height: 10),
                              _EmergencyActionBtn(
                                bgColor: const Color(0xFFC82323),
                                fgColor: Colors.white,
                                icon: Icons.emergency_rounded,
                                label: 'Gọi cấp cứu 115',
                                trailingText: 'Khẩn cấp',
                                trailingBg: const Color(0x26FFFFFF),
                                onTap: () => _showActionFeedback(
                                  'Đang quay số khẩn cấp 115...',
                                ),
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
        ),
      ),
    );
  }
}

class _ScenarioTile extends StatelessWidget {
  const _ScenarioTile({
    required this.label,
    this.icon,
    this.badgeText,
    required this.activeColor,
    required this.activeBg,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final IconData? icon;
  final String? badgeText;
  final Color activeColor;
  final Color activeBg;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(14),
        child: Container(
          constraints: const BoxConstraints(minHeight: 84),
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 8),
          decoration: BoxDecoration(
            color: selected ? activeBg : const Color(0xFFF7FAF8),
            borderRadius: BorderRadius.circular(14),
            border: Border.all(
              color: selected ? activeColor : AppColors.cardBorder,
              width: selected ? 1.5 : 1,
            ),
          ),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              if (badgeText != null)
                Text(
                  badgeText!,
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                    color: activeColor,
                  ),
                )
              else
                Icon(icon, size: 21, color: activeColor),
              const SizedBox(height: 5),
              Text(
                label,
                textAlign: TextAlign.center,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  fontSize: 11.5,
                  fontWeight: FontWeight.w700,
                  color: selected ? activeColor : AppColors.textPrimary,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _EmergencyActionBtn extends StatelessWidget {
  const _EmergencyActionBtn({
    required this.bgColor,
    required this.fgColor,
    required this.icon,
    required this.label,
    required this.trailingText,
    this.trailingBg,
    required this.onTap,
  });

  final Color bgColor;
  final Color fgColor;
  final IconData icon;
  final String label;
  final String trailingText;
  final Color? trailingBg;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: bgColor,
      borderRadius: BorderRadius.circular(14),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(14),
        child: Container(
          height: 52,
          padding: const EdgeInsets.symmetric(horizontal: 14),
          child: Row(
            children: [
              Icon(icon, size: 20, color: fgColor),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  label,
                  style: TextStyle(
                    fontSize: 14.5,
                    fontWeight: FontWeight.w700,
                    color: fgColor,
                  ),
                ),
              ),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                decoration: BoxDecoration(
                  color: trailingBg ?? Colors.transparent,
                  borderRadius: BorderRadius.circular(99),
                ),
                child: Text(
                  trailingText,
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    color: fgColor,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
