import 'package:carenest_mobile/core/network/api_client.dart';

/// Service gọi API Spring Boot cho M06 - AI Voice Companion (UC-21 & UC-22).
class WatchCompanionService {
  WatchCompanionService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient.shared;

  final ApiClient _apiClient;

  /// ID mẫu đồng bộ với Seed Data trong schema_mysql.sql (Nguyễn Văn An).
  static const String demoElderId = 'e0000000-0000-0000-0000-000000000001';
  static const String defaultTemplateId =
      '40000000-0000-0000-0000-000000000001';
  static const String defaultVoiceProfileId =
      '50000000-0000-0000-0000-000000000001';

  String get activeElderId => _apiClient.currentElderId ?? demoElderId;

  String get activeElderName => _apiClient.currentElderName ?? 'Nguyễn Văn An';

  bool get isAuthenticated => _apiClient.hasToken;

  Future<Map<String, dynamic>> getCompanionOptions({String? elderId}) async {
    final String targetElderId = elderId ?? activeElderId;
    final Map<String, dynamic> res =
        await _apiClient.get('/companion/elders/$targetElderId/options');
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<Map<String, dynamic>> getCompanionSettings({String? elderId}) async {
    final String targetElderId = elderId ?? activeElderId;
    final Map<String, dynamic> res =
        await _apiClient.get('/companion/elders/$targetElderId/settings');
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<Map<String, dynamic>> updateCompanionSettings({
    String? elderId,
    required Map<String, dynamic> payload,
  }) async {
    final String targetElderId = elderId ?? activeElderId;
    final Map<String, dynamic> res = await _apiClient.put(
      '/companion/elders/$targetElderId/settings',
      body: payload,
    );
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<Map<String, dynamic>> previewVoice({String? elderId}) async {
    final String targetElderId = elderId ?? activeElderId;
    final Map<String, dynamic> res = await _apiClient.post(
      '/companion/elders/$targetElderId/settings/preview',
    );
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<Map<String, dynamic>?> getLatestVitalRecord({String? elderId}) async {
    final String targetElderId = elderId ?? activeElderId;
    final Map<String, dynamic> res = await _apiClient.get(
      '/vital-records?elderId=$targetElderId&page=0&size=1',
    );
    final dynamic rawData = res['data'];
    if (rawData is Map<String, dynamic>) {
      final List<dynamic> items =
          (rawData['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (items.isNotEmpty && items.first is Map<String, dynamic>) {
        return items.first as Map<String, dynamic>;
      }
      if (rawData.containsKey('heartRate') || rawData.containsKey('spo2')) {
        return rawData;
      }
    } else if (rawData is List<dynamic> && rawData.isNotEmpty) {
      if (rawData.first is Map<String, dynamic>) {
        return rawData.first as Map<String, dynamic>;
      }
    }
    return null;
  }

  Future<String> startWatchSession({
    String? elderId,
    String? smartwatchId,
    String triggerType = 'MANUAL_PTT',
  }) async {
    final String targetElderId = elderId ?? activeElderId;
    final String watchParam = (smartwatchId != null && smartwatchId.isNotEmpty)
        ? '&smartwatchId=$smartwatchId'
        : '';
    final Map<String, dynamic> res = await _apiClient.post(
      '/watch/companion/sessions?elderId=$targetElderId$watchParam&triggerType=$triggerType',
    );
    final Map<String, dynamic> data =
        (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
    return (data['id'] as String?) ?? '';
  }

  /// Gửi câu nói giả lập từ Watch tới Spring Boot (`POST /turns/voice` multipart) kèm JWT Bearer token.
  Future<Map<String, dynamic>> sendWatchTurn({
    required String sessionId,
    required String textOverride,
    bool forceSos = false,
  }) async {
    if (sessionId.isEmpty) {
      throw const ApiException(message: 'Mã phiên đồng hồ không hợp lệ.');
    }
    final Map<String, dynamic> decoded = await _apiClient.postMultipart(
      '/watch/companion/sessions/$sessionId/turns/voice',
      fields: <String, String>{
        'textOverride': textOverride,
        'forceSos': forceSos.toString(),
      },
    );
    return (decoded['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<void> endWatchSession(String sessionId) async {
    if (sessionId.isEmpty) return;
    await _apiClient.post('/watch/companion/sessions/$sessionId/end');
  }
}
