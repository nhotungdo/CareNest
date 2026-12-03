import 'package:carenest_mobile/core/network/api_client.dart';

/// Dịch vụ gửi và xử lý cảnh báo khẩn cấp SOS qua `/api/v1/emergency-alerts`.
class EmergencyService {
  EmergencyService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient();

  final ApiClient _apiClient;

  Future<void> triggerSosAlert({
    required int userId,
    String alertType = 'sos',
    String? locationAddress,
  }) async {
    await _apiClient.post(
      '/emergency-alerts',
      body: <String, dynamic>{
        'userId': userId,
        'alertType': alertType,
        'locationAddress': locationAddress,
      },
    );
  }
}
