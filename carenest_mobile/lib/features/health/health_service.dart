import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/health/health_record_model.dart';

/// Dịch vụ lấy và đồng bộ dữ liệu sức khỏe qua `/api/v1/health-records`.
class HealthService {
  HealthService({ApiClient? apiClient}) : _apiClient = apiClient ?? ApiClient();

  final ApiClient _apiClient;

  Future<List<HealthRecordModel>> getHealthRecords({int? userId}) async {
    final String query = userId != null ? '?userId=$userId' : '';
    final Map<String, dynamic> response =
        await _apiClient.get('/health-records$query');
    final List<dynamic> items = (response['data'] as List<dynamic>?) ?? const [];
    return items
        .map((dynamic e) => HealthRecordModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<HealthRecordModel> createHealthRecord(
    Map<String, dynamic> payload,
  ) async {
    final Map<String, dynamic> response =
        await _apiClient.post('/health-records', body: payload);
    return HealthRecordModel.fromJson(
      (response['data'] as Map<String, dynamic>?) ?? response,
    );
  }
}
