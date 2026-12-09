import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';

/// Màn hình Đặt & Duyệt dịch vụ chuẩn Figma gốc (77:569).
class BookingScreen extends StatefulWidget {
  const BookingScreen({
    super.key,
    this.elderName = 'Bà Nguyễn Thị Lan',
    this.isSoloElder = false,
  });

  final String elderName;
  final bool isSoloElder;

  @override
  State<BookingScreen> createState() => _BookingScreenState();
}

class _BookingScreenState extends State<BookingScreen> {
  static const List<_ServiceOption> _services = <_ServiceOption>[
    _ServiceOption(
      title: 'Tắm rửa & Vệ sinh',
      subtitle: 'Hỗ trợ tắm gội an toàn',
      price: '250.000đ',
      icon: Icons.shower_outlined,
      iconBg: Color(0xFFCCFBF1),
      iconColor: AppColors.primary,
    ),
    _ServiceOption(
      title: 'Dọn dẹp nhà cửa',
      subtitle: 'Lau dọn phòng, giặt giũ',
      price: '220.000đ',
      icon: Icons.cleaning_services_outlined,
      iconBg: Color(0xFFDCFCE7),
      iconColor: Color(0xFF15803D),
    ),
    _ServiceOption(
      title: 'Hỗ trợ ăn uống',
      subtitle: 'Nấu ăn, chuẩn bị bữa',
      price: '200.000đ',
      icon: Icons.restaurant_outlined,
      iconBg: Color(0xFFFFEDE3),
      iconColor: Color(0xFFD97706),
    ),
    _ServiceOption(
      title: 'Chăm sóc vận động',
      subtitle: 'Tập đi, đưa đi khám',
      price: '300.000đ',
      icon: Icons.directions_walk_rounded,
      iconBg: Color(0xFFEDE9FE),
      iconColor: Color(0xFF7C3AED),
    ),
  ];

  static const List<String> _days = <String>[
    'Hôm nay',
    'Ngày mai',
    'Thứ 5 (05/12)',
  ];

  static const List<String> _times = <String>[
    '08:30',
    '14:00',
    '16:30',
    '19:00',
  ];

  int _selectedService = 0;
  int _selectedDay = 1;
  int _selectedTime = 1;
  int _selectedCaregiver = 0;
  final TextEditingController _noteCtrl = TextEditingController();

  @override
  void dispose() {
    _noteCtrl.dispose();
    super.dispose();
  }

  void _approveBooking() {
    final _ServiceOption service = _services[_selectedService];
    final String caregiver =
        _selectedCaregiver == 0 ? 'Người chăm sóc Nguyễn Hoa' : 'Cô Lan Anh';
    final String msg = widget.isSoloElder
        ? 'Đã đặt lịch "${service.title}" (${_days[_selectedDay]} · ${_times[_selectedTime]}) với $caregiver thành công!'
        : 'Đã phê duyệt lịch "${service.title}" (${_days[_selectedDay]} · ${_times[_selectedTime]}) với $caregiver!';
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text(msg),
          behavior: SnackBarBehavior.floating,
        ),
      );
    Navigator.of(context).maybePop();
  }

  @override
  Widget build(BuildContext context) {
    final _ServiceOption currentService = _services[_selectedService];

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
                              ? 'Đặt dịch vụ tại nhà'
                              : 'Đặt & Duyệt dịch vụ',
                          style: const TextStyle(
                            fontSize: 20,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          widget.isSoloElder
                              ? 'Phục vụ trực tiếp cho ${widget.elderName}'
                              : 'Cho ${widget.elderName} (Mẹ)',
                          style: const TextStyle(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w500,
                            color: AppColors.textSecondary,
                          ),
                        ),
                      ],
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
                        // 1. Solo Direct Booking Banner vs Family Approval Draft Banner
                        if (widget.isSoloElder)
                          Container(
                            padding: const EdgeInsets.all(16),
                            decoration: BoxDecoration(
                              color: const Color(0xFFF0FDFA),
                              borderRadius: BorderRadius.circular(20),
                              border: Border.all(color: const Color(0xFF99F6E4)),
                            ),
                            child: const Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  children: [
                                    Icon(
                                      Icons.verified_outlined,
                                      size: 20,
                                      color: AppColors.primary,
                                    ),
                                    SizedBox(width: 8),
                                    Expanded(
                                      child: Text(
                                        'Đặt lịch trực tiếp · Không cần chờ duyệt',
                                        style: TextStyle(
                                          fontSize: 15,
                                          fontWeight: FontWeight.w700,
                                          color: AppColors.primary,
                                        ),
                                      ),
                                    ),
                                  ],
                                ),
                                SizedBox(height: 6),
                                Text(
                                  'Lịch chăm sóc do bạn chọn sẽ được xác nhận ngay lập tức và gửi thẳng tới Người chăm sóc.',
                                  style: TextStyle(
                                    fontSize: 13.5,
                                    color: AppColors.textPrimary,
                                    height: 1.4,
                                  ),
                                ),
                              ],
                            ),
                          )
                        else
                          Container(
                            padding: const EdgeInsets.all(16),
                            decoration: BoxDecoration(
                              color: const Color(0xFFFFF8F3),
                              borderRadius: BorderRadius.circular(20),
                              border: Border.all(color: const Color(0xFFFED7AA)),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  mainAxisAlignment:
                                      MainAxisAlignment.spaceBetween,
                                  children: [
                                    const Expanded(
                                      child: Row(
                                        children: [
                                          Icon(
                                            Icons.mic_none_rounded,
                                            size: 20,
                                            color: Color(0xFFC2410C),
                                          ),
                                          SizedBox(width: 8),
                                          Flexible(
                                            child: Text(
                                              'Lịch nháp từ Đồng hồ AI',
                                              overflow: TextOverflow.ellipsis,
                                              style: TextStyle(
                                                fontSize: 15,
                                                fontWeight: FontWeight.w700,
                                                color: Color(0xFF7C2D12),
                                              ),
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 9,
                                        vertical: 4,
                                      ),
                                      decoration: BoxDecoration(
                                        color: Colors.white,
                                        borderRadius: BorderRadius.circular(99),
                                      ),
                                      child: const Text(
                                        'Chờ duyệt',
                                        style: TextStyle(
                                          fontSize: 11.5,
                                          fontWeight: FontWeight.w700,
                                          color: Color(0xFF9A3412),
                                        ),
                                      ),
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 8),
                                const Text(
                                  'Bác Lan vừa nói qua đồng hồ: “Nhờ người đến hỗ trợ tắm rửa chiều mai lúc 14:00”. Hệ thống đã tạo lịch nháp chờ Gia đình phê duyệt.',
                                  style: TextStyle(
                                    fontSize: 13.5,
                                    color: Color(0xFF431407),
                                    height: 1.4,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        const SizedBox(height: 18),

                        // 2. Service Type 2x2 Grid
                        const Text(
                          'Chọn loại hình dịch vụ',
                          style: TextStyle(
                            fontSize: 16,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),
                        const SizedBox(height: 10),
                        GridView.builder(
                          shrinkWrap: true,
                          physics: const NeverScrollableScrollPhysics(),
                          itemCount: _services.length,
                          gridDelegate:
                              const SliverGridDelegateWithFixedCrossAxisCount(
                            crossAxisCount: 2,
                            mainAxisSpacing: 10,
                            crossAxisSpacing: 10,
                            mainAxisExtent: 122,
                          ),
                          itemBuilder: (BuildContext context, int index) {
                            final _ServiceOption item = _services[index];
                            final bool selected = _selectedService == index;
                            return InkWell(
                              onTap: () =>
                                  setState(() => _selectedService = index),
                              borderRadius: BorderRadius.circular(18),
                              child: Container(
                                padding: const EdgeInsets.all(14),
                                decoration: BoxDecoration(
                                  color: selected
                                      ? const Color(0xFFF2FBF9)
                                      : AppColors.card,
                                  borderRadius: BorderRadius.circular(18),
                                  border: Border.all(
                                    color: selected
                                        ? AppColors.primary
                                        : AppColors.cardBorder,
                                    width: selected ? 1.6 : 1,
                                  ),
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  mainAxisAlignment:
                                      MainAxisAlignment.spaceBetween,
                                  children: [
                                    Container(
                                      width: 42,
                                      height: 42,
                                      decoration: BoxDecoration(
                                        color: item.iconBg,
                                        borderRadius: BorderRadius.circular(13),
                                      ),
                                      child: Icon(
                                        item.icon,
                                        size: 22,
                                        color: item.iconColor,
                                      ),
                                    ),
                                    Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          item.title,
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: const TextStyle(
                                            fontSize: 14,
                                            fontWeight: FontWeight.w700,
                                            color: AppColors.textPrimary,
                                          ),
                                        ),
                                        const SizedBox(height: 2),
                                        Text(
                                          item.subtitle,
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: const TextStyle(
                                            fontSize: 12,
                                            color: AppColors.textSecondary,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ],
                                ),
                              ),
                            );
                          },
                        ),
                        const SizedBox(height: 18),

                        // 3. Date & Time Slot Card
                        Container(
                          padding: const EdgeInsets.all(16),
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const Text(
                                'Ngày và khung giờ',
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                              const SizedBox(height: 12),
                              Row(
                                children: List<Widget>.generate(_days.length, (
                                  int idx,
                                ) {
                                  final bool on = _selectedDay == idx;
                                  return Expanded(
                                    child: Padding(
                                      padding: EdgeInsets.only(
                                        right: idx < _days.length - 1 ? 8 : 0,
                                      ),
                                      child: InkWell(
                                        onTap: () =>
                                            setState(() => _selectedDay = idx),
                                        borderRadius: BorderRadius.circular(12),
                                        child: Container(
                                          height: 36,
                                          alignment: Alignment.center,
                                          decoration: BoxDecoration(
                                            color: on
                                                ? AppColors.mintBadge
                                                : const Color(0xFFF1F4F3),
                                            borderRadius:
                                                BorderRadius.circular(12),
                                            border: Border.all(
                                              color: on
                                                  ? AppColors.primary
                                                  : Colors.transparent,
                                            ),
                                          ),
                                          child: Text(
                                            _days[idx],
                                            overflow: TextOverflow.ellipsis,
                                            style: TextStyle(
                                              fontSize: 12.5,
                                              fontWeight: FontWeight.w700,
                                              color: on
                                                  ? AppColors.primary
                                                  : AppColors.textPrimary,
                                            ),
                                          ),
                                        ),
                                      ),
                                    ),
                                  );
                                }),
                              ),
                              const SizedBox(height: 10),
                              Row(
                                children: List<Widget>.generate(_times.length, (
                                  int idx,
                                ) {
                                  final bool on = _selectedTime == idx;
                                  return Expanded(
                                    child: Padding(
                                      padding: EdgeInsets.only(
                                        right: idx < _times.length - 1 ? 8 : 0,
                                      ),
                                      child: InkWell(
                                        onTap: () =>
                                            setState(() => _selectedTime = idx),
                                        borderRadius: BorderRadius.circular(12),
                                        child: Container(
                                          height: 38,
                                          alignment: Alignment.center,
                                          decoration: BoxDecoration(
                                            color: on
                                                ? AppColors.primary
                                                : const Color(0xFFF1F4F3),
                                            borderRadius:
                                                BorderRadius.circular(12),
                                          ),
                                          child: Text(
                                            _times[idx],
                                            style: TextStyle(
                                              fontSize: 13,
                                              fontWeight: FontWeight.w700,
                                              color: on
                                                  ? Colors.white
                                                  : AppColors.textPrimary,
                                            ),
                                          ),
                                        ),
                                      ),
                                    ),
                                  );
                                }),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 18),

                        // 4. Suggested Caregivers
                        const Text(
                          'Người chăm sóc đề xuất',
                          style: TextStyle(
                            fontSize: 16,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),
                        const SizedBox(height: 10),
                        _CaregiverOptionCard(
                          initials: 'NH',
                          avatarBg: AppColors.mintBadge,
                          avatarFg: AppColors.primary,
                          name: 'Người chăm sóc Nguyễn Hoa',
                          subtitle: '4.9 · Tắm rửa, Dọn dẹp · Đã duyệt hồ sơ',
                          selected: _selectedCaregiver == 0,
                          onTap: () => setState(() => _selectedCaregiver = 0),
                        ),
                        const SizedBox(height: 10),
                        _CaregiverOptionCard(
                          initials: 'LA',
                          avatarBg: const Color(0xFFFFEDE3),
                          avatarFg: const Color(0xFF9A3412),
                          name: 'Cô Lan Anh',
                          subtitle: '4.8 · Dọn dẹp, hỗ trợ ăn uống',
                          selected: _selectedCaregiver == 1,
                          onTap: () => setState(() => _selectedCaregiver = 1),
                        ),
                        const SizedBox(height: 18),

                        // 5. Notes
                        const Text(
                          'Ghi chú cho Người chăm sóc',
                          style: TextStyle(
                            fontSize: 16,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),
                        const SizedBox(height: 8),
                        TextField(
                          controller: _noteCtrl,
                          maxLines: 2,
                          style: AppTextStyles.inputText,
                          decoration: InputDecoration(
                            hintText: widget.isSoloElder
                                ? 'Ví dụ: Nhờ cô bấm chuông cửa và hỗ trợ tôi chuẩn bị bữa ăn...'
                                : 'Ví dụ: Chuẩn bị nước ấm và dọn gọn phòng khách giúp Bác...',
                            hintStyle: AppTextStyles.inputHint,
                            filled: true,
                            fillColor: AppColors.card,
                            contentPadding: const EdgeInsets.all(14),
                            border: OutlineInputBorder(
                              borderRadius: BorderRadius.circular(16),
                              borderSide: const BorderSide(
                                color: AppColors.cardBorder,
                              ),
                            ),
                            enabledBorder: OutlineInputBorder(
                              borderRadius: BorderRadius.circular(16),
                              borderSide: const BorderSide(
                                color: AppColors.cardBorder,
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            Container(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 14),
              decoration: const BoxDecoration(
                color: AppColors.card,
                border: Border(
                  top: BorderSide(color: Color(0x66BDC9C6)),
                ),
              ),
              child: SafeArea(
                top: false,
                child: SizedBox(
                  width: double.infinity,
                  height: 52,
                  child: ElevatedButton(
                    onPressed: _approveBooking,
                    style: ElevatedButton.styleFrom(
                      backgroundColor: AppColors.primary,
                      foregroundColor: Colors.white,
                      elevation: 0,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(16),
                      ),
                      textStyle: AppTextStyles.button,
                    ),
                    child: Text(
                      widget.isSoloElder
                          ? 'Xác nhận đặt dịch vụ · ${currentService.price}'
                          : 'Phê duyệt lịch · ${currentService.price}',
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

class _ServiceOption {
  const _ServiceOption({
    required this.title,
    required this.subtitle,
    required this.price,
    required this.icon,
    required this.iconBg,
    required this.iconColor,
  });

  final String title;
  final String subtitle;
  final String price;
  final IconData icon;
  final Color iconBg;
  final Color iconColor;
}

class _CaregiverOptionCard extends StatelessWidget {
  const _CaregiverOptionCard({
    required this.initials,
    required this.avatarBg,
    required this.avatarFg,
    required this.name,
    required this.subtitle,
    required this.selected,
    required this.onTap,
  });

  final String initials;
  final Color avatarBg;
  final Color avatarFg;
  final String name;
  final String subtitle;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(18),
      child: Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: selected ? const Color(0xFFF2FBF9) : AppColors.card,
          borderRadius: BorderRadius.circular(18),
          border: Border.all(
            color: selected ? AppColors.primary : AppColors.cardBorder,
            width: selected ? 1.6 : 1,
          ),
        ),
        child: Row(
          children: [
            Container(
              width: 46,
              height: 46,
              decoration: BoxDecoration(
                color: avatarBg,
                shape: BoxShape.circle,
              ),
              alignment: Alignment.center,
              child: Text(
                initials,
                style: TextStyle(
                  fontSize: 15,
                  fontWeight: FontWeight.w700,
                  color: avatarFg,
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    name,
                    style: const TextStyle(
                      fontSize: 15,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    subtitle,
                    style: const TextStyle(
                      fontSize: 12.5,
                      color: AppColors.textSecondary,
                    ),
                  ),
                ],
              ),
            ),
            Icon(
              selected
                  ? Icons.check_circle_rounded
                  : Icons.radio_button_unchecked_rounded,
              color: selected ? AppColors.primary : AppColors.inputBorder,
              size: 22,
            ),
          ],
        ),
      ),
    );
  }
}
