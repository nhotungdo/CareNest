import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/medication/medication_model.dart';

/// Dịch vụ quản lý lịch uống thuốc qua `/api/v1/medication-schedules`.
class MedicationService {
  MedicationService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient();

  final ApiClient _apiClient;

  Future<List<MedicationModel>> getMedications() async {
    final Map<String, dynamic> response =
        await _apiClient.get('/medication-schedules');
    final List<dynamic> items = (response['data'] as List<dynamic>?) ?? const [];
    return items
        .map((dynamic e) => MedicationModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<void> markAsTaken(int scheduleId) async {
    await _apiClient.patch('/medication-schedules/$scheduleId/taken');
  }
}
