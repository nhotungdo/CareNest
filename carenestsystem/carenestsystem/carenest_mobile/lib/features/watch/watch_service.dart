import 'dart:convert';
import 'dart:io';

import 'package:carenest_mobile/core/network/api_client.dart';

/// Service gọi API Spring Boot cho M06 - AI Voice Companion (UC-21 & UC-22).
class WatchCompanionService {
  WatchCompanionService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient();

  final ApiClient _apiClient;

  /// ID mẫu đồng bộ với Seed Data trong schema_mysql.sql (Nguyễn Văn An).
  static const String demoElderId = 'e0000000-0000-0000-0000-000000000001';
  static const String demoWatchId = '10000000-0000-0000-0000-000000000001';

  Future<Map<String, dynamic>> getCompanionSettings({
    String elderId = demoElderId,
  }) async {
    final res = await _apiClient.get('/companion/elders/$elderId/settings');
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<Map<String, dynamic>> getCompanionOptions({
    String elderId = demoElderId,
  }) async {
    final res = await _apiClient.get('/companion/elders/$elderId/options');
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<Map<String, dynamic>> updateCompanionSettings({
    String elderId = demoElderId,
    required Map<String, dynamic> payload,
  }) async {
    final res = await _apiClient.put(
      '/companion/elders/$elderId/settings',
      body: payload,
    );
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<String> startWatchSession({
    String elderId = demoElderId,
    String smartwatchId = demoWatchId,
    String triggerType = 'MANUAL_PTT',
  }) async {
    final res = await _apiClient.post(
      '/watch/companion/sessions?elderId=$elderId&smartwatchId=$smartwatchId&triggerType=$triggerType',
    );
    final data = (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
    return (data['id'] as String?) ?? '';
  }

  /// Gửi câu nói giả lập từ Watch tới Spring Boot (`POST /turns/voice` multipart).
  Future<Map<String, dynamic>> sendWatchTurn({
    required String sessionId,
    required String textOverride,
  }) async {
    final Uri uri = Uri.parse(
      '${_apiClient.baseUrl}/watch/companion/sessions/$sessionId/turns/voice',
    );
    final String boundary =
        '----CareNestWatch${DateTime.now().millisecondsSinceEpoch}';
    final HttpClient client = HttpClient();
    final HttpClientRequest req = await client.postUrl(uri);
    req.headers.set(
      HttpHeaders.contentTypeHeader,
      'multipart/form-data; boundary=$boundary',
    );

    final String body =
        '--$boundary\r\n'
        'Content-Disposition: form-data; name="textOverride"\r\n\r\n'
        '$textOverride\r\n'
        '--$boundary--\r\n';
    req.add(utf8.encode(body));

    final HttpClientResponse res = await req.close();
    final String raw = await res.transform(utf8.decoder).join();
    final Map<String, dynamic> decoded =
        raw.isEmpty ? <String, dynamic>{} : jsonDecode(raw) as Map<String, dynamic>;
    if (res.statusCode < 200 || res.statusCode >= 300) {
      throw ApiException(
        statusCode: res.statusCode,
        message: (decoded['message'] as String?) ?? 'Lỗi gửi hội thoại Watch',
      );
    }
    return (decoded['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<void> endWatchSession(String sessionId) async {
    await _apiClient.post('/watch/companion/sessions/$sessionId/end');
  }
}
