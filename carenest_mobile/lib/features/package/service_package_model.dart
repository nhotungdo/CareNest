import 'dart:math' as math;

/// Định dạng tiền tệ VND (ví dụ: 6.500.000đ).
String formatVnd(int amount) {
  final String digits = amount.abs().toString();
  final StringBuffer buf = StringBuffer();
  for (int i = 0; i < digits.length; i++) {
    final int reverseIndex = digits.length - i;
    buf.write(digits[i]);
    if (reverseIndex > 1 && reverseIndex % 3 == 1) {
      buf.write('.');
    }
  }
  return '${amount < 0 ? '-' : ''}${buf.toString()}đ';
}

/// Thông tin tổng đài Manager hỗ trợ hủy gói dài hạn.
class ManagerHotlineInfo {
  const ManagerHotlineInfo({
    required this.name,
    required this.roleLabel,
    required this.phone,
  });

  final String name;
  final String roleLabel;
  final String phone;

  static const ManagerHotlineInfo defaultHotline = ManagerHotlineInfo(
    name: 'Lê Thu Quản Lý',
    roleLabel: 'Tổng đài CareNest (Role Manager)',
    phone: '0903000333',
  );
}

/// Mã gói dịch vụ theo tài liệu CareNest v1.0.
enum ServicePackageCode {
  basic24m,
  trial3m,
}

/// Định nghĩa gói dịch vụ (Cơ bản 24 tháng / Dùng thử 3 tháng).
class ServicePackagePlan {
  const ServicePackagePlan({
    required this.code,
    required this.codeName,
    required this.name,
    required this.badge,
    required this.termMonths,
    required this.trialMonths,
    required this.devicePrice,
    required this.monthlyFee,
    required this.initialPayment,
    required this.total24MonthCost,
    required this.refundRateTrial,
    required this.graceDays,
    required this.fundRate,
    required this.trialReturnFundShare,
    required this.summary,
    required this.highlights,
  });

  final ServicePackageCode code;
  final String codeName;
  final String name;
  final String badge;
  final int termMonths;
  final int trialMonths;
  final int devicePrice;
  final int monthlyFee;
  final int initialPayment;
  final int total24MonthCost;
  final double refundRateTrial;
  final int graceDays;
  final double fundRate;
  final int trialReturnFundShare;
  final String summary;
  final List<String> highlights;

  bool get isTrial => code == ServicePackageCode.trial3m;

  /// Số tiền hoàn trước khấu trừ nếu trả thiết bị ở tháng [monthsUsed] (công thức mục 4.4).
  int refundBeforeDeduction({int monthsUsed = 3}) {
    final double factor;
    if (isTrial && monthsUsed <= trialMonths) {
      factor = refundRateTrial; // cố định 70% trong cửa sổ dùng thử
    } else {
      final int m = monthsUsed < 1 ? 1 : monthsUsed;
      factor = math.pow(refundRateTrial, m / 3.0).toDouble();
    }
    return ((devicePrice * factor) / 1000).round() * 1000;
  }

  int depreciationFee({int monthsUsed = 3}) =>
      devicePrice - refundBeforeDeduction(monthsUsed: monthsUsed);

  static const ServicePackagePlan basic24m = ServicePackagePlan(
    code: ServicePackageCode.basic24m,
    codeName: 'BASIC_24M',
    name: 'Gói Cơ bản 24 tháng',
    badge: 'Phổ biến · Trọn gói',
    termMonths: 24,
    trialMonths: 0,
    devicePrice: 6000000,
    monthlyFee: 500000,
    initialPayment: 6500000, // 6.000.000đ thiết bị + 500.000đ tháng đầu
    total24MonthCost: 18000000,
    refundRateTrial: 0.70,
    graceDays: 7,
    fundRate: 0.20,
    trialReturnFundShare: 400000,
    summary:
        '1 Smartwatch AI + 1 Camera AI (cấp mã Serial riêng gắn trực tiếp hồ sơ), lắp đặt miễn phí tại nhà.',
    highlights: <String>[
      'Tiền thiết bị: 6.000.000đ (trả 1 lần khi đặt đơn)',
      'Phí dịch vụ: 500.000đ/tháng (tháng đầu thu cùng đơn = 6.500.000đ)',
      'Tích lũy quỹ nâng cấp thiết bị 20% phí dịch vụ (100.000đ/tháng)',
      'Tổng chi phí 24 tháng: 18.000.000đ (trung bình 750.000đ/tháng)',
      'Hủy đăng ký dài hạn: liên hệ Tổng đài Manager (0903 000 333) để hỗ trợ thanh lý',
    ],
  );

  static const ServicePackagePlan trial3m = ServicePackagePlan(
    code: ServicePackageCode.trial3m,
    codeName: 'TRIAL_3M',
    name: 'Gói Dùng thử 3 tháng',
    badge: 'Hoàn 70% nếu trả',
    termMonths: 3,
    trialMonths: 3,
    devicePrice: 6000000,
    monthlyFee: 500000,
    initialPayment: 6000000, // 0đ phí dịch vụ trong 3 tháng dùng thử (D2)
    total24MonthCost: 16500000, // Nếu gia hạn theo D3: 6tr + 21 x 500k
    refundRateTrial: 0.70,
    graceDays: 7,
    fundRate: 0.20,
    trialReturnFundShare: 400000,
    summary:
        'Trải nghiệm đủ Smartwatch AI + Camera AI trong 3 tháng với 0đ phí dịch vụ; sau 3 tháng chọn gia hạn hoặc trả thiết bị.',
    highlights: <String>[
      'Trả 6.000.000đ tiền thiết bị khi đặt đơn (phí dịch vụ 0đ trong 3 tháng)',
      'Nếu trả thiết bị sau dùng thử: hoàn 4.200.000đ (70%), phí khấu hao 1.800.000đ (30%)',
      'Nếu gia hạn (tính 24 tháng từ ngày dùng thử): còn 21 tháng × 500.000đ = 16.500.000đ tổng',
      'Ân hạn 7 ngày sau dùng thử, cho phép hủy đăng ký & trả thiết bị trực tiếp trên App',
    ],
  );

  static const List<ServicePackagePlan> all = <ServicePackagePlan>[
    trial3m,
    basic24m,
  ];
}

/// Thiết bị đã được cấp phát ID + mã Serial gắn trực tiếp với người cao tuổi.
class LinkedDeviceInfo {
  const LinkedDeviceInfo({
    required this.id,
    required this.serialNumber,
    required this.type,
    required this.label,
    required this.status,
    this.roomName,
    this.batteryPercent,
  });

  final String id;
  final String serialNumber;
  final String type; // CAMERA | SMARTWATCH
  final String label;
  final String status;
  final String? roomName;
  final int? batteryPercent;
}

/// Trạng thái gói & thiết bị hiện tại của một người cao tuổi.
class ElderPackageStatus {
  const ElderPackageStatus({
    required this.elderId,
    required this.elderName,
    required this.homeAddress,
    required this.contactPhone,
    required this.cameras,
    this.smartwatch,
    this.packageName,
    this.packageCode,
    this.hasPendingCancelRequest = false,
    this.pendingCancelRequestCode,
  });

  final String elderId;
  final String elderName;
  final String homeAddress;
  final String contactPhone;
  final List<LinkedDeviceInfo> cameras;
  final LinkedDeviceInfo? smartwatch;
  final String? packageName;
  final ServicePackageCode? packageCode;
  final bool hasPendingCancelRequest;
  final String? pendingCancelRequestCode;

  bool get hasActiveDevices => cameras.isNotEmpty || smartwatch != null;
  bool get isLongTermPlan => packageCode == ServicePackageCode.basic24m;
  bool get isTrialPlan => packageCode == ServicePackageCode.trial3m;
}

/// Đơn hàng tạo ở M4 chuyển sang màn hình thanh toán QR giả lập.
class ServiceOrderDraft {
  const ServiceOrderDraft({
    required this.orderNo,
    required this.idempotencyKey,
    required this.plan,
    required this.elderId,
    required this.elderName,
    required this.installAddress,
    required this.contactPhone,
    required this.preferredDate,
    required this.preferredSlot,
    required this.roomName,
    required this.installNote,
    required this.termsVersion,
    required this.consentedAt,
    required this.expiresAt,
  });

  final String orderNo;
  final String idempotencyKey;
  final ServicePackagePlan plan;
  final String elderId;
  final String elderName;
  final String installAddress;
  final String contactPhone;
  final DateTime preferredDate;
  final String preferredSlot; // Sáng | Chiều
  final String roomName;
  final String installNote;
  final String termsVersion;
  final DateTime consentedAt;
  final DateTime expiresAt;

  int get amountDue => plan.initialPayment;
  String get transferContent => orderNo;
}

/// Kết quả sau khi thanh toán QR giả lập CONFIRMED & Backend cấp Serial thật.
class PackagePurchaseReceipt {
  const PackagePurchaseReceipt({
    required this.orderNo,
    required this.elderId,
    required this.elderName,
    required this.packageName,
    required this.amountPaid,
    required this.confirmedAt,
    required this.cameras,
    this.smartwatch,
  });

  final String orderNo;
  final String elderId;
  final String elderName;
  final String packageName;
  final int amountPaid;
  final DateTime confirmedAt;
  final List<LinkedDeviceInfo> cameras;
  final LinkedDeviceInfo? smartwatch;
}
