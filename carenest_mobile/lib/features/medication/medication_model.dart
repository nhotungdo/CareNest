/// Mô hình lịch nhắc uống thuốc & sinh hoạt hằng ngày (tương ứng `/api/v1/reminders`).
class MedicationModel {
  const MedicationModel({
    required this.id,
    required this.elderId,
    required this.reminderTitle,
    required this.voicePromptText,
    required this.remindTime,
    this.smartwatchId,
    this.isDailyFixed = true,
    this.isActive = true,
    this.lastRemindedAt,
  });

  final String id;
  final String elderId;
  final String? smartwatchId;
  final String reminderTitle;
  final String voicePromptText;
  final String remindTime;
  final bool isDailyFixed;
  final bool isActive;
  final String? lastRemindedAt;

  bool get isRemindedToday {
    if (lastRemindedAt == null || lastRemindedAt!.isEmpty) return false;
    final DateTime? parsed = DateTime.tryParse(lastRemindedAt!);
    if (parsed == null) return false;
    final DateTime now = DateTime.now();
    return parsed.year == now.year &&
        parsed.month == now.month &&
        parsed.day == now.day;
  }

  factory MedicationModel.fromJson(Map<String, dynamic> json) {
    return MedicationModel(
      id: (json['id'] ?? '').toString(),
      elderId: (json['elderId'] ?? json['elder_id'] ?? '').toString(),
      smartwatchId:
          (json['smartwatchId'] ?? json['smartwatch_id'])?.toString(),
      reminderTitle: (json['reminderTitle'] as String?) ??
          (json['reminder_title'] as String?) ??
          (json['medicationName'] as String?) ??
          '',
      voicePromptText: (json['voicePromptText'] as String?) ??
          (json['voice_prompt_text'] as String?) ??
          (json['instructions'] as String?) ??
          '',
      remindTime: (json['remindTime'] as String?) ??
          (json['remind_time'] as String?) ??
          (json['scheduleTime'] as String?) ??
          '08:00',
      isDailyFixed: (json['isDailyFixed'] as bool?) ??
          (json['is_daily_fixed'] as bool?) ??
          true,
      isActive:
          (json['isActive'] as bool?) ?? (json['is_active'] as bool?) ?? true,
      lastRemindedAt:
          (json['lastRemindedAt'] ?? json['last_reminded_at'])?.toString(),
    );
  }
}
