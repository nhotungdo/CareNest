import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/medication/medication_model.dart';

/// Dịch vụ quản lý lịch uống thuốc & nhắc sinh hoạt hằng ngày qua `/api/v1/reminders` (UC-25 & UC-26).
class MedicationService {
  MedicationService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient.shared;

  static const String fallbackElderId = 'e0000000-0000-0000-0000-000000000001';

  final ApiClient _apiClient;

  Future<String> resolveElderId() async {
    final String? cached = _apiClient.currentElderId;
    if (cached != null && cached.isNotEmpty) {
      return cached;
    }
    try {
      final Map<String, dynamic> res =
          await _apiClient.get('/elders?page=0&size=5');
      final Map<String, dynamic> data =
          (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
      final List<dynamic> items =
          (data['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (items.isNotEmpty && items.first is Map<String, dynamic>) {
        final Map<String, dynamic> elder = items.first as Map<String, dynamic>;
        final String id = (elder['id'] ?? '').toString();
        if (id.isNotEmpty) {
          _apiClient.currentElderId = id;
          _apiClient.currentElderName = elder['fullName']?.toString();
          return id;
        }
      }
    } catch (_) {}
    return fallbackElderId;
  }

  Future<List<MedicationModel>> getReminders({String? elderId}) async {
    final String resolvedElderId = elderId ?? await resolveElderId();
    final Map<String, dynamic> response = await _apiClient.get(
      '/reminders?elderId=$resolvedElderId&page=0&size=50',
    );
    final dynamic rawData = response['data'];
    final List<dynamic> items = rawData is Map<String, dynamic>
        ? ((rawData['items'] as List<dynamic>?) ?? const <dynamic>[])
        : (rawData is List<dynamic> ? rawData : const <dynamic>[]);
    return items
        .map((dynamic e) => MedicationModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<MedicationModel> createReminder({
    required String reminderTitle,
    required String voicePromptText,
    required String remindTime,
    bool isDailyFixed = true,
    bool isActive = true,
    String? elderId,
  }) async {
    final String resolvedElderId = elderId ?? await resolveElderId();
    final Map<String, dynamic> response = await _apiClient.post(
      '/reminders',
      body: <String, dynamic>{
        'elderId': resolvedElderId,
        'reminderTitle': reminderTitle.trim(),
        'voicePromptText': voicePromptText.trim(),
        'remindTime': remindTime.trim(),
        'isDailyFixed': isDailyFixed,
        'isActive': isActive,
      },
    );
    final Map<String, dynamic> data =
        (response['data'] as Map<String, dynamic>?) ?? response;
    return MedicationModel.fromJson(data);
  }

  Future<MedicationModel> updateReminder({
    required String id,
    required String elderId,
    required String reminderTitle,
    required String voicePromptText,
    required String remindTime,
    required bool isDailyFixed,
    required bool isActive,
    String? smartwatchId,
  }) async {
    final Map<String, dynamic> response = await _apiClient.put(
      '/reminders/$id',
      body: <String, dynamic>{
        'elderId': elderId,
        if (smartwatchId != null && smartwatchId.isNotEmpty)
          'smartwatchId': smartwatchId,
        'reminderTitle': reminderTitle.trim(),
        'voicePromptText': voicePromptText.trim(),
        'remindTime': remindTime.trim(),
        'isDailyFixed': isDailyFixed,
        'isActive': isActive,
      },
    );
    final Map<String, dynamic> data =
        (response['data'] as Map<String, dynamic>?) ?? response;
    return MedicationModel.fromJson(data);
  }

  Future<MedicationModel> toggleReminder(String id, bool active) async {
    final Map<String, dynamic> response =
        await _apiClient.patch('/reminders/$id/toggle?active=$active');
    final Map<String, dynamic> data =
        (response['data'] as Map<String, dynamic>?) ?? response;
    return MedicationModel.fromJson(data);
  }

  Future<void> deleteReminder(String id) async {
    await _apiClient.delete('/reminders/$id');
  }

  Future<void> triggerNow(String id) async {
    await _apiClient.post('/reminders/$id/trigger-now');
  }
}
