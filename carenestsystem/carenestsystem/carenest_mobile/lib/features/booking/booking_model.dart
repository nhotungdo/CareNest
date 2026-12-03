/// Mô hình lịch đặt dịch vụ chăm sóc tương ứng bảng `bookings`.
class BookingModel {
  const BookingModel({
    required this.id,
    required this.serviceId,
    required this.serviceName,
    required this.scheduledAt,
    required this.durationMinutes,
    required this.totalPrice,
    required this.status,
    required this.address,
    this.notes,
  });

  final int id;
  final int serviceId;
  final String serviceName;
  final DateTime scheduledAt;
  final int durationMinutes;
  final double totalPrice;
  final String status;
  final String address;
  final String? notes;

  factory BookingModel.fromJson(Map<String, dynamic> json) {
    return BookingModel(
      id: (json['id'] as num).toInt(),
      serviceId: ((json['service_id'] ?? json['serviceId']) as num).toInt(),
      serviceName: (json['service_name'] as String?) ??
          (json['serviceName'] as String?) ??
          'Dịch vụ chăm sóc',
      scheduledAt: DateTime.parse(
        (json['scheduled_at'] ?? json['scheduledAt']) as String,
      ),
      durationMinutes:
          ((json['duration_minutes'] ?? json['durationMinutes'] ?? 60) as num)
              .toInt(),
      totalPrice:
          ((json['total_price'] ?? json['totalPrice'] ?? 0) as num).toDouble(),
      status: (json['status'] as String?) ?? 'pending',
      address: (json['address'] as String?) ?? '',
      notes: json['notes'] as String?,
    );
  }
}
