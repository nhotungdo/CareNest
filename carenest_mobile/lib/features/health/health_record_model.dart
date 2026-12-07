/// Mô hình bản ghi chỉ số sức khỏe tương ứng bảng `health_records`.
class HealthRecordModel {
  const HealthRecordModel({
    required this.id,
    required this.userId,
    this.deviceId,
    required this.heartRate,
    required this.systolicBp,
    required this.diastolicBp,
    required this.spo2,
    required this.temperature,
    required this.steps,
    required this.recordedAt,
  });

  final int id;
  final int userId;
  final int? deviceId;
  final int heartRate;
  final int systolicBp;
  final int diastolicBp;
  final int spo2;
  final double temperature;
  final int steps;
  final DateTime recordedAt;

  factory HealthRecordModel.fromJson(Map<String, dynamic> json) {
    return HealthRecordModel(
      id: (json['id'] as num).toInt(),
      userId: ((json['user_id'] ?? json['userId']) as num).toInt(),
      deviceId: ((json['device_id'] ?? json['deviceId']) as num?)?.toInt(),
      heartRate: ((json['heart_rate'] ?? json['heartRate']) as num).toInt(),
      systolicBp: ((json['systolic_bp'] ?? json['systolicBp']) as num).toInt(),
      diastolicBp:
          ((json['diastolic_bp'] ?? json['diastolicBp']) as num).toInt(),
      spo2: (json['spo2'] as num).toInt(),
      temperature: (json['temperature'] as num).toDouble(),
      steps: ((json['steps'] ?? 0) as num).toInt(),
      recordedAt: DateTime.parse(
        (json['recorded_at'] ?? json['recordedAt']) as String,
      ),
    );
  }
}
