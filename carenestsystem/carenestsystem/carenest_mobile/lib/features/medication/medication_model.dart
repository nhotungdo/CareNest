/// Mô hình lịch uống thuốc tương ứng bảng `medication_schedules`.
class MedicationModel {
  const MedicationModel({
    required this.id,
    required this.medicationName,
    required this.dosage,
    required this.scheduleTime,
    required this.frequency,
    this.instructions,
    this.isTakenToday = false,
  });

  final int id;
  final String medicationName;
  final String dosage;
  final String scheduleTime;
  final String frequency;
  final String? instructions;
  final bool isTakenToday;

  factory MedicationModel.fromJson(Map<String, dynamic> json) {
    return MedicationModel(
      id: (json['id'] as num).toInt(),
      medicationName: (json['medication_name'] as String?) ??
          (json['medicationName'] as String?) ??
          '',
      dosage: (json['dosage'] as String?) ?? '',
      scheduleTime: (json['schedule_time'] as String?) ??
          (json['scheduleTime'] as String?) ??
          '',
      frequency: (json['frequency'] as String?) ?? 'Hàng ngày',
      instructions: json['instructions'] as String?,
      isTakenToday: (json['is_taken_today'] as bool?) ??
          (json['isTakenToday'] as bool?) ??
          false,
    );
  }
}
