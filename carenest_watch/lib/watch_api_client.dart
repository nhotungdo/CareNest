import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:carenest_watch/watch_server_discovery.dart';
import 'package:carenest_watch/watch_session_store.dart';

class WatchApiException implements Exception {
  const WatchApiException({required this.message, this.statusCode});

  final String message;
  final int? statusCode;

  @override
  String toString() => 'WatchApiException($statusCode): $message';
}

/// Client HTTP kết nối Smartwatch độc lập tới CareNest Spring Boot Backend (`/api/v1`).
class WatchApiClient {
  WatchApiClient({
    String? baseUrl,
    this.pairedIdentifier = const String.fromEnvironment(
      'WATCH_PAIRED_IDENTIFIER',
      defaultValue: '0912345678',
    ),
    this.pairedPassword = const String.fromEnvironment(
      'WATCH_PAIRED_PASSWORD',
      defaultValue: '12345678',
    ),
    HttpClient? httpClient,
    WatchSessionStore? sessionStore,
  })  : _hasCustomConstructorBaseUrl = baseUrl != null && baseUrl.trim().isNotEmpty,
        defaultBaseUrl = _compiledBaseUrl,
        _baseUrl = (baseUrl != null && baseUrl.trim().isNotEmpty)
            ? normalizeBaseUrl(baseUrl)
            : _compiledBaseUrl,
        _httpClient = httpClient ?? HttpClient(),
        _sessionStore = sessionStore ?? const WatchSessionStore() {
    _httpClient.connectionTimeout = const Duration(seconds: 5);
    _httpClient.idleTimeout = const Duration(seconds: 2);
  }

  static const String _compiledBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://10.0.2.2:8080/api/v1',
  );

  static const String fallbackElderId = 'e0000000-0000-0000-0000-000000000001';

  final bool _hasCustomConstructorBaseUrl;
  final String defaultBaseUrl;
  String _baseUrl;
  final String pairedIdentifier;
  final String pairedPassword;
  final HttpClient _httpClient;
  final WatchSessionStore _sessionStore;

  String get baseUrl => _baseUrl;

  String get displayServerHost => formatDisplayHost(_baseUrl);

  static String formatDisplayHost(String baseUrl) {
    final Uri? uri = Uri.tryParse(baseUrl);
    if (uri == null || uri.host.isEmpty) return baseUrl;
    if (uri.hasPort &&
        !((uri.scheme == 'http' && uri.port == 80) ||
            (uri.scheme == 'https' && uri.port == 443))) {
      return '${uri.host}:${uri.port}';
    }
    return uri.host;
  }

  /// Tự động dò IP Backend trên mạng Wi-Fi/LAN mà đồng hồ đang kết nối.
  Future<WatchLanDiscoveryResult> discoverLanServer() {
    return discoverCareNestWatchBackend(currentBaseUrl: _baseUrl);
  }

  /// Chuẩn hóa địa chỉ máy chủ người dùng nhập trên đồng hồ (VD: `192.168.43.5` -> `http://192.168.43.5:8080/api/v1`).
  static String normalizeBaseUrl(String raw) {
    final String trimmed = raw.trim().replaceAll(RegExp(r'\s+'), '');
    if (trimmed.isEmpty) return '';

    String candidate = trimmed;
    final bool hasScheme = RegExp(r'^https?://', caseSensitive: false).hasMatch(candidate);
    if (!hasScheme) {
      final String hostPart = candidate.split('/').first.split(':').first;
      final bool isLocalOrIp = hostPart == 'localhost' ||
          RegExp(r'^\d{1,3}(\.\d{1,3}){3}$').hasMatch(hostPart) ||
          candidate.contains(':');
      candidate = '${isLocalOrIp ? 'http' : 'https'}://$candidate';
    }

    while (candidate.endsWith('/')) {
      candidate = candidate.substring(0, candidate.length - 1);
    }

    Uri? parsed = Uri.tryParse(candidate);
    if (parsed == null || parsed.host.isEmpty) {
      throw const WatchApiException(
        message: 'Địa chỉ máy chủ không hợp lệ.',
        statusCode: 400,
      );
    }

    // Nếu nhập IP thuần như `192.168.43.5` (http, chưa có port, chưa có path) -> mặc định `:8080`.
    final bool isIpOrLocal = parsed.host == 'localhost' ||
        RegExp(r'^\d{1,3}(\.\d{1,3}){3}$').hasMatch(parsed.host);
    if (parsed.scheme == 'http' && !parsed.hasPort && isIpOrLocal && parsed.path.isEmpty) {
      parsed = parsed.replace(port: 8080);
    }

    String path = parsed.path;
    while (path.endsWith('/')) {
      path = path.substring(0, path.length - 1);
    }
    if (!path.endsWith('/api/v1')) {
      path = '$path/api/v1';
    }
    return parsed.replace(path: path, query: null, fragment: null).toString();
  }

  /// Đổi địa chỉ Backend ngay trên đồng hồ và lưu xuống SharedPreferences.
  Future<String> updateServerUrl(String rawInput) async {
    final String normalized = normalizeBaseUrl(rawInput);
    if (normalized.isEmpty) {
      await resetServerUrl();
      return _baseUrl;
    }
    _baseUrl = normalized;
    await _sessionStore.saveServerUrl(normalized);
    return _baseUrl;
  }

  /// Khôi phục địa chỉ Backend mặc định lúc build APK.
  Future<void> resetServerUrl() async {
    _baseUrl = defaultBaseUrl;
    await _sessionStore.clearServerUrl();
  }

  /// Kiểm tra kết nối tới địa chỉ Backend trước khi lưu (mọi HTTP status từ server đều chứng tỏ kết nối thông).
  Future<String> testServerConnection(String rawInput) async {
    final String normalized = normalizeBaseUrl(rawInput);
    if (normalized.isEmpty) {
      throw const WatchApiException(
        message: 'Vui lòng nhập IP hoặc URL máy chủ.',
        statusCode: 400,
      );
    }
    final Uri uri = Uri.parse('$normalized/auth/me');
    try {
      final HttpClientRequest request =
          await _httpClient.getUrl(uri).timeout(const Duration(seconds: 4));
      request.persistentConnection = false;
      final HttpClientResponse response =
          await request.close().timeout(const Duration(seconds: 5));
      await response.drain<void>();
      return normalized;
    } on TimeoutException {
      throw const WatchApiException(
        message: 'Quá thời gian chờ (kiểm tra lại Wi-Fi/4G hoặc cổng 8080).',
      );
    } on SocketException {
      throw const WatchApiException(
        message: 'Không tới được máy chủ (sai IP/URL hoặc đang bị chặn mạng).',
      );
    } on HandshakeException {
      throw const WatchApiException(
        message: 'Lỗi chứng chỉ HTTPS tới máy chủ.',
      );
    } catch (_) {
      throw const WatchApiException(
        message: 'Không kết nối được tới máy chủ này.',
      );
    }
  }

  String? _token;
  String? _elderId;
  String? _cachedSmartwatchId;
  String _elderName = 'Nguyễn Văn An';
  String? _elderPhone;
  Future<bool>? _reloginInFlight;

  bool get isPaired => _token != null && _token!.isNotEmpty;
  bool get hasSavedPhone => _elderPhone != null && _elderPhone!.isNotEmpty;
  String get elderId => _elderId ?? fallbackElderId;
  String get elderName => _elderName;
  String? get elderPhone => _elderPhone;
  String? get cachedSmartwatchId => _cachedSmartwatchId;

  /// Khôi phục phiên đăng nhập đồng hồ và URL máy chủ tùy chỉnh đã lưu trên máy.
  Future<bool> restoreSession() async {
    if (!_hasCustomConstructorBaseUrl) {
      final String? savedUrl = await _sessionStore.loadServerUrl();
      if (savedUrl != null && savedUrl.isNotEmpty) {
        try {
          _baseUrl = normalizeBaseUrl(savedUrl);
        } catch (_) {
          // Bỏ qua URL lỗi nếu dữ liệu cũ không hợp lệ.
        }
      }
    }
    final WatchStoredSession? saved = await _sessionStore.load();
    if (saved == null) return false;
    if (saved.token.isNotEmpty) {
      _token = saved.token;
    }
    if (saved.elderId.isNotEmpty) {
      _elderId = saved.elderId;
    }
    if (saved.elderName.isNotEmpty) {
      _elderName = saved.elderName;
    }
    if (saved.elderPhone.isNotEmpty) {
      _elderPhone = saved.elderPhone;
    }
    return isPaired || hasSavedPhone;
  }

  /// Đăng nhập đồng hồ Wear OS chỉ bằng số điện thoại của người cao tuổi (`/auth/watch-login`).
  Future<void> loginWithElderPhone(String phone) async {
    final String cleanPhone = phone.replaceAll(RegExp(r'\s+'), '').trim();
    if (cleanPhone.isEmpty) {
      throw const WatchApiException(
        message: 'Vui lòng nhập số điện thoại người cao tuổi.',
        statusCode: 400,
      );
    }

    final Map<String, dynamic> loginRes = await _send(
      'POST',
      '/auth/watch-login',
      body: <String, dynamic>{'phone': cleanPhone},
      allowRelogin: false,
    );
    final Map<String, dynamic> data =
        (loginRes['data'] as Map<String, dynamic>?) ?? loginRes;
    final String token = (data['accessToken'] as String?) ?? '';
    if (token.isEmpty) {
      throw const WatchApiException(
        message: 'Không nhận được phiên đăng nhập từ hệ thống.',
        statusCode: 401,
      );
    }
    _token = token;
    _elderId = (data['accountId'] as String?) ?? fallbackElderId;
    final String name = (data['fullName'] as String?)?.trim() ?? '';
    _elderName = name.isNotEmpty ? name : _elderName;
    _elderPhone = (data['identifier'] as String?) ?? cleanPhone;
    await _sessionStore.save(
      WatchStoredSession(
        token: _token!,
        elderId: _elderId!,
        elderName: _elderName,
        elderPhone: _elderPhone!,
      ),
    );
  }

  /// Tự động đăng nhập lại bằng SĐT đã lưu (single-flight để tránh gọi trùng lặp).
  Future<bool> tryAutoRelogin() async {
    final Future<bool>? inFlight = _reloginInFlight;
    if (inFlight != null) return inFlight;

    final String? phone = _elderPhone;
    if (phone == null || phone.trim().isEmpty) return false;

    final Future<bool> future = _performAutoRelogin(phone);
    _reloginInFlight = future;
    try {
      return await future;
    } finally {
      if (identical(_reloginInFlight, future)) {
        _reloginInFlight = null;
      }
    }
  }

  Future<bool> _performAutoRelogin(String phone) async {
    try {
      await loginWithElderPhone(phone);
      return isPaired;
    } catch (_) {
      return false;
    }
  }

  /// Đăng xuất khỏi đồng hồ và xóa token phiên hiện tại.
  Future<void> logout() async {
    if (isPaired) {
      try {
        await _send('POST', '/auth/logout', allowRelogin: false);
      } catch (_) {
        // Bỏ qua lỗi mạng khi đăng xuất để người dùng luôn quay lại được màn hình đăng nhập.
      }
    }
    _token = null;
    _elderId = null;
    _elderPhone = null;
    _elderName = 'Nguyễn Văn An';
    await _sessionStore.clear();
  }

  /// Kiểm tra phiên đăng nhập đồng hồ; nếu mất token nhưng còn SĐT đã lưu thì tự động đăng nhập lại.
  Future<bool> ensurePairedSession() async {
    if (isPaired) return true;
    if (hasSavedPhone && await tryAutoRelogin()) {
      return true;
    }
    throw const WatchApiException(
      message: 'Chưa đăng nhập đồng hồ.',
      statusCode: 401,
    );
  }

  Future<Map<String, dynamic>> getCompanionSettings() async {
    await ensurePairedSession();
    final Map<String, dynamic> res =
        await _send('GET', '/watch/companion/bootstrap?elderId=$elderId');
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  Future<Map<String, dynamic>?> getLatestVitalRecord() async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _send(
      'GET',
      '/vital-records?elderId=$elderId&page=0&size=1',
    );
    final dynamic rawData = res['data'];
    if (rawData is Map<String, dynamic>) {
      final List<dynamic> items =
          (rawData['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (items.isNotEmpty && items.first is Map<String, dynamic>) {
        return items.first as Map<String, dynamic>;
      }
    }
    return null;
  }

  /// Tải cấu hình giám sát động (ngưỡng Đỏ/Vàng, lịch đo, từ khóa bệnh viện) từ Backend.
  Future<WatchMonitoringConfig> fetchMonitoringConfig() async {
    await ensurePairedSession();
    final Map<String, dynamic> res =
        await _send('GET', '/watch/config?elderId=$elderId');
    final Map<String, dynamic> data =
        (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
    return WatchMonitoringConfig.fromJson(data);
  }

  /// Lấy và cache smartwatchId để không phải gọi GET /smartwatches lặp lại mỗi lần sync.
  Future<String?> resolveSmartwatchId({bool forceRefresh = false}) async {
    if (!forceRefresh &&
        _cachedSmartwatchId != null &&
        _cachedSmartwatchId!.isNotEmpty) {
      return _cachedSmartwatchId;
    }
    await ensurePairedSession();
    final Map<String, dynamic> watchRes = await _send(
      'GET',
      '/smartwatches?elderId=$elderId&page=0&size=5',
    );
    final dynamic watchPage = watchRes['data'];
    if (watchPage is Map<String, dynamic>) {
      final List<dynamic> items =
          (watchPage['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (items.isNotEmpty && items.first is Map<String, dynamic>) {
        final String id =
            (items.first as Map<String, dynamic>)['id']?.toString() ?? '';
        if (id.isNotEmpty) {
          _cachedSmartwatchId = id;
          return id;
        }
      }
    }
    return null;
  }

  Future<Map<String, dynamic>?> syncVitalRecord({
    required int heartRate,
    required int spo2,
    int? batteryPercent,
    String? measuredAt,
    String? clientSampleId,
    bool? isRecheck,
  }) async {
    await ensurePairedSession();
    final String? smartwatchId = await resolveSmartwatchId();
    if (smartwatchId == null || smartwatchId.isEmpty) {
      return null;
    }
    final Map<String, dynamic> syncRes = await _send(
      'POST',
      '/vital-records/sync',
      body: <String, dynamic>{
        'smartwatchId': smartwatchId,
        'heartRate': heartRate,
        'spo2': spo2,
        'batteryPercent': ?batteryPercent,
        'measuredAt': ?measuredAt,
        'clientSampleId': ?clientSampleId,
        'isRecheck': ?isRecheck,
      },
    );
    return syncRes['data'] as Map<String, dynamic>?;
  }

  /// Đẩy lô sinh tồn lên Backend kèm clientSampleId để chống trùng khi gửi lại.
  Future<Map<String, dynamic>?> syncVitalBatch({
    required String smartwatchId,
    required List<Map<String, dynamic>> samples,
    int? batteryPercent,
  }) async {
    if (samples.isEmpty) return null;
    await ensurePairedSession();
    final Map<String, dynamic> res = await _send(
      'POST',
      '/vital-records/batch',
      body: <String, dynamic>{
        'smartwatchId': smartwatchId,
        'batteryPercent': ?batteryPercent,
        'samples': samples,
      },
    );
    return res['data'] as Map<String, dynamic>?;
  }

  Future<String> startWatchSession({String triggerType = 'MANUAL_PTT'}) async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _send(
      'POST',
      '/watch/companion/sessions?elderId=$elderId&triggerType=$triggerType',
    );
    final Map<String, dynamic> data =
        (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
    return (data['id'] as String?) ?? '';
  }

  Future<Map<String, dynamic>> sendWatchTurn({
    required String sessionId,
    required String textOverride,
    bool forceSos = false,
  }) async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _postMultipart(
      '/watch/companion/sessions/$sessionId/turns/voice',
      fields: <String, String>{
        'textOverride': textOverride,
        'forceSos': forceSos.toString(),
      },
    );
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  /// Gửi đoạn ghi âm WAV từ micro đồng hồ để Backend nhận dạng giọng nói tiếng Việt và trả lời AI.
  Future<Map<String, dynamic>> sendWatchAudioTurn({
    required String sessionId,
    required Uint8List audioBytes,
    bool forceSos = false,
  }) async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _postMultipart(
      '/watch/companion/sessions/$sessionId/turns/voice',
      fields: <String, String>{
        'forceSos': forceSos.toString(),
      },
      fileField: 'audio',
      fileName: 'watch_voice.wav',
      fileMimeType: 'audio/wav',
      fileBytes: audioBytes,
    );
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  /// Chuyển audio WAV từ micro đồng hồ thành văn bản tiếng Việt qua Backend.
  Future<String> transcribeWatchAudio(Uint8List audioBytes) async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _postMultipart(
      '/watch/companion/transcribe',
      fields: const <String, String>{},
      fileField: 'audio',
      fileName: 'watch_voice.wav',
      fileMimeType: 'audio/wav',
      fileBytes: audioBytes,
    );
    final Map<String, dynamic> data =
        (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
    return ((data['transcript'] as String?) ?? '').trim();
  }

  Future<void> endWatchSession(String sessionId) async {
    if (sessionId.isEmpty || !isPaired) return;
    await _send('POST', '/watch/companion/sessions/$sessionId/end');
  }

  /// UC-26: Lấy các lịch nhắc thuốc / sinh hoạt đang đến giờ để đồng hồ phát giọng nói.
  Future<List<Map<String, dynamic>>> getDueReminders() async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _send(
      'GET',
      '/watch/reminders/due?elderId=$elderId',
    );
    final dynamic rawData = res['data'];
    if (rawData is List<dynamic>) {
      return rawData.whereType<Map<String, dynamic>>().toList(growable: false);
    }
    return const <Map<String, dynamic>>[];
  }

  Future<List<Map<String, dynamic>>> getCareRequestRejections() async {
    await ensurePairedSession();
    final res = await _send('GET', '/service-requests/watch/rejections');
    return (res['data'] as List? ?? const [])
        .whereType<Map<String, dynamic>>()
        .toList(growable: false);
  }

  Future<void> acknowledgeCareRequestRejection(
    String id, {
    String? noticeType,
  }) async {
    await ensurePairedSession();
    final String query = (noticeType != null && noticeType.isNotEmpty)
        ? '?noticeType=${Uri.encodeQueryComponent(noticeType)}'
        : '';
    await _send(
      'PUT',
      '/service-requests/watch/rejections/${Uri.encodeComponent(id)}/ack$query',
    );
  }

  /// UC-26: Xác nhận đồng hồ đã phát nhắc nhở thành công để tránh lặp lại trong ngày.
  Future<void> acknowledgeReminder(String reminderId) async {
    if (reminderId.isEmpty) return;
    await ensurePairedSession();
    await _send('POST', '/watch/reminders/$reminderId/ack');
  }

  /// UC-23: Người cao tuổi chủ động yêu cầu hỗ trợ giọng nói từ Monitoring Staff.
  Future<Map<String, dynamic>> requestVoiceSupport({String? reason}) async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _send(
      'POST',
      '/voice-support/request',
      body: <String, dynamic>{
        'elderId': elderId,
        if (reason != null && reason.trim().isNotEmpty)
          'requestReason': reason.trim(),
      },
    );
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  /// UC-23: Kiểm tra phiên hỗ trợ giọng nói đang mở với Staff trực.
  Future<Map<String, dynamic>?> getActiveVoiceSupport() async {
    await ensurePairedSession();
    final Map<String, dynamic> res =
        await _send('GET', '/voice-support/watch/active?elderId=$elderId');
    final dynamic data = res['data'];
    return data is Map<String, dynamic> ? data : null;
  }

  /// UC-15: Gửi cảnh báo SOS khẩn cấp bằng giọng nói hoặc nút bấm trực tiếp tới Backend.
  Future<Map<String, dynamic>> triggerVoiceSos(
    String spokenText, {
    String triggerSource = 'WATCH_SOS',
    String? clientEventId,
    String? triggeredAt,
  }) async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _send(
      'POST',
      '/emergency-alerts/sos',
      body: <String, dynamic>{
        'elderId': elderId,
        'triggerSource': triggerSource,
        'isSimulated': false,
        'watchVoiceAsked': false,
        'elderRespondedOnWatch': false,
        'description': spokenText.trim().isNotEmpty
            ? spokenText.trim()
            : 'Người cao tuổi kích hoạt SOS trên đồng hồ',
        'clientEventId': ?clientEventId,
        'triggeredAt': ?triggeredAt,
      },
    );
    return (res['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
  }

  /// UC-17: Lấy câu hỏi xác minh 1 lần đang chờ phản hồi từ Staff Web.
  Future<Map<String, dynamic>?> getPendingVerification() async {
    await ensurePairedSession();
    final Map<String, dynamic> res = await _send(
      'GET',
      '/emergency-alerts/watch/pending-verification?elderId=$elderId',
    );
    final dynamic data = res['data'];
    return data is Map<String, dynamic> ? data : null;
  }

  /// UC-17: Gửi kết quả xác minh giọng nói (`SAFE` / `NEED_HELP` / `NO_REPLY`) về Web Staff.
  Future<void> replyVoiceVerification({
    required String alertId,
    required String outcome,
    required String replyText,
  }) async {
    await ensurePairedSession();
    await _send(
      'POST',
      '/emergency-alerts/$alertId/verify-reply',
      body: <String, dynamic>{
        'outcome': outcome,
        'replyText': replyText,
      },
    );
  }

  /// UC-23: Gửi lời thoại của người cao tuổi trả lời Staff trong phiên hỗ trợ giọng nói.
  Future<void> sendVoiceSupportMessage({
    required String sessionId,
    required String messageText,
  }) async {
    await ensurePairedSession();
    await _send(
      'POST',
      '/voice-support/$sessionId/messages',
      body: <String, dynamic>{'messageText': messageText.trim()},
    );
  }

  /// UC-23: Kết thúc phiên hỗ trợ giọng nói khi người cao tuổi nói kết thúc.
  Future<void> endVoiceSupport({
    required String sessionId,
    String? summaryNote,
  }) async {
    await ensurePairedSession();
    await _send(
      'PATCH',
      '/voice-support/$sessionId/end',
      body: <String, dynamic>{
        if (summaryNote != null && summaryNote.trim().isNotEmpty)
          'summaryNote': summaryNote.trim(),
        'cancelled': false,
      },
    );
  }

  /// UC-23: Tải âm thanh giọng nói thật của Staff dưới dạng Base64 để phát qua WatchAudioBridge.
  Future<String> downloadVoiceAudioBase64(
    String messageId, {
    bool allowRelogin = true,
  }) async {
    if (messageId.isEmpty) return '';
    await ensurePairedSession();
    final Uri uri = Uri.parse('$baseUrl/voice-support/messages/$messageId/audio');
    final HttpClientRequest request =
        await _httpClient.getUrl(uri).timeout(const Duration(seconds: 8));
    request.persistentConnection = false;
    if (_token != null && _token!.isNotEmpty) {
      request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $_token');
    }
    final HttpClientResponse response =
        await request.close().timeout(const Duration(seconds: 12));
    if (response.statusCode == 401 && allowRelogin && await tryAutoRelogin()) {
      return downloadVoiceAudioBase64(messageId, allowRelogin: false);
    }
    if (response.statusCode < 200 || response.statusCode >= 300) return '';
    final List<int> bytes = <int>[];
    await for (final List<int> chunk in response) {
      bytes.addAll(chunk);
    }
    return bytes.isEmpty ? '' : base64Encode(bytes);
  }

  Future<Map<String, dynamic>> _send(
    String method,
    String path, {
    Map<String, dynamic>? body,
    bool allowRelogin = true,
  }) async {
    final Uri uri = Uri.parse('$baseUrl$path');
    final HttpClientRequest request =
        await _httpClient.openUrl(method, uri).timeout(const Duration(seconds: 8));
    request.persistentConnection = false;
    request.headers.contentType = ContentType.json;
    request.headers.set(HttpHeaders.acceptHeader, 'application/json');
    if (_token != null && _token!.isNotEmpty) {
      request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $_token');
    }
    if (body != null) {
      request.write(jsonEncode(body));
    }
    try {
      final HttpClientResponse response =
          await request.close().timeout(const Duration(seconds: 15));
      return await _decode(response);
    } on WatchApiException catch (e) {
      if (e.statusCode == 401 && allowRelogin && await tryAutoRelogin()) {
        return _send(method, path, body: body, allowRelogin: false);
      }
      rethrow;
    }
  }

  Future<Map<String, dynamic>> _postMultipart(
    String path, {
    required Map<String, String> fields,
    String? fileField,
    String? fileName,
    String? fileMimeType,
    Uint8List? fileBytes,
    bool allowRelogin = true,
  }) async {
    final Uri uri = Uri.parse('$baseUrl$path');
    final String boundary =
        '----CareNestWatch${DateTime.now().millisecondsSinceEpoch}';
    final HttpClientRequest request =
        await _httpClient.postUrl(uri).timeout(const Duration(seconds: 8));
    request.persistentConnection = false;
    request.headers.set(
      HttpHeaders.contentTypeHeader,
      'multipart/form-data; boundary=$boundary',
    );
    request.headers.set(HttpHeaders.acceptHeader, 'application/json');
    if (_token != null && _token!.isNotEmpty) {
      request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $_token');
    }

    final BytesBuilder payload = BytesBuilder(copy: false);
    for (final MapEntry<String, String> entry in fields.entries) {
      payload.add(utf8.encode(
        '--$boundary\r\n'
        'Content-Disposition: form-data; name="${entry.key}"\r\n\r\n'
        '${entry.value}\r\n',
      ));
    }
    if (fileField != null && fileBytes != null && fileBytes.isNotEmpty) {
      final String name = fileName ?? 'audio.wav';
      final String mime = fileMimeType ?? 'audio/wav';
      payload.add(utf8.encode(
        '--$boundary\r\n'
        'Content-Disposition: form-data; name="$fileField"; filename="$name"\r\n'
        'Content-Type: $mime\r\n\r\n',
      ));
      payload.add(fileBytes);
      payload.add(utf8.encode('\r\n'));
    }
    payload.add(utf8.encode('--$boundary--\r\n'));
    request.add(payload.takeBytes());

    try {
      final HttpClientResponse response =
          await request.close().timeout(const Duration(seconds: 45));
      return await _decode(response);
    } on WatchApiException catch (e) {
      if (e.statusCode == 401 && allowRelogin && await tryAutoRelogin()) {
        return _postMultipart(
          path,
          fields: fields,
          fileField: fileField,
          fileName: fileName,
          fileMimeType: fileMimeType,
          fileBytes: fileBytes,
          allowRelogin: false,
        );
      }
      rethrow;
    }
  }

  Future<Map<String, dynamic>> _decode(HttpClientResponse response) async {
    final String raw = await response.transform(utf8.decoder).join();
    final Map<String, dynamic> decoded = raw.isEmpty
        ? <String, dynamic>{}
        : (jsonDecode(raw) as Map<String, dynamic>);
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw WatchApiException(
        statusCode: response.statusCode,
        message: (decoded['message'] as String?) ?? 'Lỗi máy chủ',
      );
    }
    return decoded;
  }
}
