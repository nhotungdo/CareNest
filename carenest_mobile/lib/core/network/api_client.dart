import 'dart:async';
import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

import 'package:flutter/foundation.dart';

import 'package:carenest_mobile/core/network/api_transport.dart';
import 'package:carenest_mobile/core/network/mobile_session_cache.dart';
import 'package:carenest_mobile/core/network/server_discovery.dart';

/// Ngoại lệ chuẩn hóa khi gọi API thất bại.
class ApiException implements Exception {
  const ApiException({required this.message, this.statusCode, this.data});

  final String message;
  final int? statusCode;
  final dynamic data;

  @override
  String toString() => message;
}

/// Kết quả trả về kèm mã HTTP để phân biệt 201 (tạo mới) và 200 (gộp trùng 120s).
class ApiHttpResult {
  const ApiHttpResult({
    required this.statusCode,
    required this.data,
    this.message,
  });

  final int statusCode;
  final dynamic data;
  final String? message;
}

/// Client HTTP dùng chung (Singleton) kết nối trực tiếp Spring Boot (:8080/api/v1).
/// Hỗ trợ cả Android / Desktop (`dart:io`) và Flutter Web (`fetch`).
class ApiClient {
  ApiClient({String? baseUrl, Object? httpClient})
    : _baseUrl = baseUrl ?? _resolveDefaultBaseUrl(),
      _autoDiscoveryEnabled = baseUrl == null && httpClient == null && !kIsWeb,
      _transport = createApiTransport(httpClient: httpClient) {
    baseUrlNotifier = ValueNotifier<String>(_baseUrl);
  }

  /// Phiên bản dùng chung toàn app để giữ JWT token sau khi đăng nhập.
  static final ApiClient instance = ApiClient();

  /// Alias trỏ về cùng singleton [instance] để dùng thống nhất giữa Watch, Companion & Session.
  static ApiClient get shared => instance;

  static const String _envBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: '',
  );
  static const String _careNestApiUrl = String.fromEnvironment(
    'CARENEST_API_URL',
  );
  static const String _publicApiUrl = String.fromEnvironment(
    'PUBLIC_API_URL',
    defaultValue: '',
  );

  static String _resolveDefaultBaseUrl() => resolvePlatformDefaultBaseUrl(
    envBaseUrl: _envBaseUrl,
    careNestApiUrl: _careNestApiUrl,
  );

  String _baseUrl;
  String get baseUrl => _baseUrl;

  final bool _autoDiscoveryEnabled;
  late final ValueNotifier<String> baseUrlNotifier;
  final ValueNotifier<bool> discoveringNotifier = ValueNotifier<bool>(false);
  bool _initializedDiscovery = false;
  Future<String?>? _discoveryInFlight;

  final ApiTransport _transport;
  final String paymentDeviceId =
      'dev-${DateTime.now().microsecondsSinceEpoch}-${Random().nextInt(1 << 20)}';
  String? _authToken;
  String? _currentPhone;
  String? currentAccountType;
  String? currentElderId;
  String? currentElderName;

  String? get authToken => _authToken;
  String? get currentPhone => _currentPhone;
  bool get isAuthenticated => _authToken != null && _authToken!.isNotEmpty;
  bool get hasToken => isAuthenticated;

  /// Cập nhật JWT token sau khi đăng nhập thành công.
  void setAuthToken(String? token, {String? phone}) {
    _authToken = token;
    if (phone != null) {
      _currentPhone = phone;
    }
  }

  /// Xóa phiên đăng nhập hiện tại.
  void clearSession() {
    _authToken = null;
    _currentPhone = null;
    currentAccountType = null;
    currentElderId = null;
    currentElderName = null;
  }

  /// Đóng kết nối HTTP khi hủy client riêng biệt.
  void close() => _transport.close();

  Future<Map<String, dynamic>> get(String path) async {
    final ApiHttpResult res = await getResult(path);
    return _asMap(res.data);
  }

  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) async {
    final ApiHttpResult res = await postResult(
      path,
      body: body,
      includeAuth: includeAuth,
    );
    return _asMap(res.data);
  }

  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    final ApiHttpResult res = await _sendResult('PUT', path, body: body);
    return _asMap(res.data);
  }

  Future<Map<String, dynamic>> patch(
    String path, {
    Map<String, dynamic>? body,
  }) async {
    final ApiHttpResult res = await _sendResult('PATCH', path, body: body);
    return _asMap(res.data);
  }

  Future<Map<String, dynamic>> delete(String path) async {
    final ApiHttpResult res = await _sendResult('DELETE', path);
    return _asMap(res.data);
  }

  Future<Map<String, dynamic>> uploadFile(String path, List<int> bytes) async {
    final ApiHttpResult res = await _sendResult('PUT', path, file: bytes);
    return _asMap(res.data);
  }

  Future<ApiHttpResult> getResult(String path) => _sendResult('GET', path);

  Future<Uint8List> getBytes(String path) async =>
      (await _sendResult('GET', path, binary: true)).data as Uint8List;

  Future<ApiHttpResult> postResult(
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
  }) => _sendResult('POST', path, body: body, includeAuth: includeAuth);

  Future<Map<String, dynamic>> postMultipart(
    String path, {
    Map<String, String> fields = const <String, String>{},
    String fileField = 'file',
    String? fileName,
    String? fileContentType,
    List<int>? fileBytes,
    bool includeAuth = true,
  }) async {
    final String boundary =
        '----CareNestMultipart${DateTime.now().millisecondsSinceEpoch}';
    final Map<String, String> headers = <String, String>{
      'Content-Type': 'multipart/form-data; boundary=$boundary',
      'Accept': 'application/json',
    };
    if (includeAuth) {
      _applyAuthHeader(headers);
    }

    final BytesBuilder builder = BytesBuilder();
    for (final MapEntry<String, String> entry in fields.entries) {
      builder.add(utf8.encode(
        '--$boundary\r\n'
        'Content-Disposition: form-data; name="${entry.key}"\r\n\r\n'
        '${entry.value}\r\n',
      ));
    }
    if (fileBytes != null && fileBytes.isNotEmpty) {
      final String safeName = (fileName ?? 'attachment.bin').replaceAll('"', '');
      final String safeType = fileContentType ?? 'application/octet-stream';
      builder.add(utf8.encode(
        '--$boundary\r\n'
        'Content-Disposition: form-data; name="$fileField"; filename="$safeName"\r\n'
        'Content-Type: $safeType\r\n\r\n',
      ));
      builder.add(fileBytes);
      builder.add(utf8.encode('\r\n'));
    }
    builder.add(utf8.encode('--$boundary--\r\n'));
    final Uint8List payload = builder.takeBytes();

    try {
      final RawHttpResponse response = await _transport.send(
        method: 'POST',
        uri: Uri.parse('$_baseUrl$path'),
        headers: headers,
        binaryBody: payload,
      );
      final ApiHttpResult result = _decodeResponse(response);
      return _asMap(result.data);
    } on ApiTransportConnectionException catch (e) {
      if (_autoDiscoveryEnabled) {
        final String? recoveredUrl =
            await ensureConnectedBaseUrl(forceRescan: true);
        if (recoveredUrl != null && recoveredUrl.isNotEmpty) {
          try {
            final RawHttpResponse retryResponse = await _transport.send(
              method: 'POST',
              uri: Uri.parse('$recoveredUrl$path'),
              headers: headers,
              binaryBody: payload,
            );
            final ApiHttpResult result = _decodeResponse(retryResponse);
            return _asMap(result.data);
          } catch (_) {
            // Fall through
          }
        }
      }
      debugPrint('[CareNest API] Loi ket noi ($_baseUrl$path): $e');
      throw const ApiException(
        message:
            'Không tìm thấy máy chủ CareNest (:8080) trên Wi-Fi hoặc cáp USB. Hãy đảm bảo Backend đang chạy cùng mạng Wi-Fi.',
      );
    }
  }

  void _applyAuthHeader(Map<String, String> headers) {
    if (_authToken != null && _authToken!.isNotEmpty) {
      headers['Authorization'] = 'Bearer $_authToken';
    }
  }

  Map<String, dynamic> _asMap(dynamic value) {
    if (value is Map<String, dynamic>) return value;
    return <String, dynamic>{'data': value};
  }

  /// Chỉ đọc nhanh URL đã lưu từ máy (0ms, không quét mạng) để hiển thị sẵn trên màn hình kết nối.
  Future<String> loadCachedBaseUrl() async {
    if (!_autoDiscoveryEnabled) return _baseUrl;
    final String? cached = await MobileSessionCache.instance.readServerUrl();
    if (cached != null && cached.trim().isNotEmpty) {
      _updateActiveBaseUrl(cached.trim());
    }
    return _baseUrl;
  }

  /// Reset URL về mặc định và xóa override đã lưu.
  Future<void> resetToDefaultBaseUrl() async {
    final String def = _resolveDefaultBaseUrl();
    _updateActiveBaseUrl(def);
    await MobileSessionCache.instance.writeServerUrl(null);
  }

  Future<String?> initializeBaseUrl() async {
    if (!_autoDiscoveryEnabled) return _baseUrl;
    if (_initializedDiscovery) return _baseUrl;
    _initializedDiscovery = true;

    final String? cached = await MobileSessionCache.instance.readServerUrl();
    if (cached != null && cached.isNotEmpty) {
      _updateActiveBaseUrl(cached);
    }
    return ensureConnectedBaseUrl();
  }

  /// Tự động dò Server CareNest (:8080) qua USB (`adb reverse`), UDP broadcast hoặc Wi-Fi LAN `/24`.
  Future<String?> ensureConnectedBaseUrl({bool forceRescan = false}) async {
    if (!_autoDiscoveryEnabled) return _baseUrl;
    if (_discoveryInFlight != null) {
      return _discoveryInFlight;
    }

    final Completer<String?> completer = Completer<String?>();
    _discoveryInFlight = completer.future;
    discoveringNotifier.value = true;

    () async {
      try {
        final String? cached =
            await MobileSessionCache.instance.readServerUrl();
        final String? found = await discoverCareNestServerBaseUrl(
          cachedUrl: forceRescan ? (_baseUrl.contains('10.0.2.2') ? cached : _baseUrl) : (cached ?? _baseUrl),
          envUrl: _envBaseUrl.isNotEmpty ? _envBaseUrl : _careNestApiUrl,
          publicUrl: _publicApiUrl,
        );
        if (found != null && found.isNotEmpty) {
          _updateActiveBaseUrl(found);
          await MobileSessionCache.instance.writeServerUrl(found);
        }
        completer.complete(found);
      } catch (_) {
        completer.complete(null);
      } finally {
        discoveringNotifier.value = false;
        _discoveryInFlight = null;
      }
    }();

    return completer.future;
  }

  /// Cho phép người dùng nhập tay IP/URL khi mạng Wi-Fi công cộng chặn quét LAN.
  Future<({bool ok, String? url, String message})> applyManualServerInput(
    String rawInput,
  ) async {
    final String? normalized = normalizeServerBaseUrlInput(rawInput);
    if (normalized == null) {
      return (
        ok: false,
        url: null,
        message: 'Địa chỉ không hợp lệ (VD: 192.168.1.5 hoặc 10.33.87.228:8080).',
      );
    }

    final bool reachable = await verifyCareNestServerBaseUrl(normalized);
    if (!reachable) {
      return (
        ok: false,
        url: normalized,
        message: 'Không kết nối được CareNest Backend tại $normalized.',
      );
    }

    _updateActiveBaseUrl(normalized);
    await MobileSessionCache.instance.writeServerUrl(normalized);
    return (
      ok: true,
      url: normalized,
      message: 'Đã kết nối thành công tới $normalized',
    );
  }

  void _updateActiveBaseUrl(String newUrl) {
    if (_baseUrl == newUrl) return;
    _baseUrl = newUrl;
    baseUrlNotifier.value = newUrl;
    debugPrint('[CareNest API] Auto-matched Backend URL: $_baseUrl');
  }

  Future<ApiHttpResult> _sendResult(
    String method,
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
    List<int>? file,
    bool binary = false,
  }) async {
    try {
      return await _executeRequest(
        _baseUrl,
        method,
        path,
        body: body,
        includeAuth: includeAuth,
        file: file,
        binary: binary,
      );
    } on ApiTransportConnectionException catch (e) {
      if (_autoDiscoveryEnabled) {
        final String? recoveredUrl =
            await ensureConnectedBaseUrl(forceRescan: true);
        if (recoveredUrl != null && recoveredUrl.isNotEmpty) {
          try {
            return await _executeRequest(
              recoveredUrl,
              method,
              path,
              body: body,
              includeAuth: includeAuth,
              file: file,
              binary: binary,
            );
          } catch (_) {
            // Tiếp tục báo lỗi thân thiện bên dưới nếu retry vẫn không thông.
          }
        }
      } else if (isAndroidPlatform && _baseUrl.contains('10.0.2.2')) {
        try {
          return await _executeRequest(
            'http://127.0.0.1:8080/api/v1',
            method,
            path,
            body: body,
            includeAuth: includeAuth,
            file: file,
            binary: binary,
          );
        } catch (_) {
          // Fall through
        }
      }
      debugPrint('[CareNest API] Loi ket noi ($_baseUrl$path): $e');
      throw const ApiException(
        message:
            'Không tìm thấy máy chủ CareNest (:8080) trên Wi-Fi hoặc cáp USB. Hãy đảm bảo Backend đang chạy cùng mạng Wi-Fi.',
      );
    } on ApiException {
      rethrow;
    } catch (e) {
      debugPrint('[CareNest API] Loi xu ly ($baseUrl$path): $e');
      throw const ApiException(
        message: 'Đã xảy ra lỗi kết nối máy chủ, vui lòng thử lại.',
      );
    }
  }

  Future<ApiHttpResult> _executeRequest(
    String targetBaseUrl,
    String method,
    String path, {
    Map<String, dynamic>? body,
    bool includeAuth = true,
    List<int>? file,
    bool binary = false,
  }) async {
    final Uri uri = Uri.parse('$targetBaseUrl$path');
    final Map<String, String> headers = <String, String>{
      'Accept': binary
          ? 'application/octet-stream, application/json'
          : 'application/json',
      'X-Payment-Device-Id': paymentDeviceId,
    };

    if (includeAuth) {
      _applyAuthHeader(headers);
    }

    String? textBody;
    List<int>? binaryBody;

    if (file != null) {
      final String boundary = 'carenest-${DateTime.now().microsecondsSinceEpoch}';
      headers['Content-Type'] = 'multipart/form-data; boundary=$boundary';
      final BytesBuilder builder = BytesBuilder(copy: false);
      builder.add(
        ascii.encode(
          '--$boundary\r\n'
          'Content-Disposition: form-data; name="file"; filename="document"\r\n'
          'Content-Type: application/octet-stream\r\n\r\n',
        ),
      );
      builder.add(file);
      builder.add(ascii.encode('\r\n--$boundary--\r\n'));
      binaryBody = builder.takeBytes();
    } else if (body != null) {
      headers['Content-Type'] = 'application/json; charset=utf-8';
      textBody = jsonEncode(body);
    } else if (method != 'GET' && method != 'HEAD') {
      headers['Content-Type'] = 'application/json; charset=utf-8';
    }

    final RawHttpResponse response = await _transport.send(
      method: method,
      uri: uri,
      headers: headers,
      textBody: textBody,
      binaryBody: binaryBody,
      expectBinary: binary,
    );
    if (binary && response.statusCode >= 200 && response.statusCode < 300) {
      return ApiHttpResult(
        statusCode: response.statusCode,
        data: response.bodyBytes ?? Uint8List(0),
      );
    }
    return _decodeResponse(response);
  }

  ApiHttpResult _decodeResponse(RawHttpResponse response) {
    final String rawBody = response.bodyText;
    Map<String, dynamic>? decodedMap;
    dynamic decoded;
    if (rawBody.isNotEmpty) {
      try {
        decoded = jsonDecode(rawBody);
        if (decoded is Map<String, dynamic>) {
          decodedMap = decoded;
        }
      } on FormatException {
        // Proxy or server may return a non-JSON payload on error.
      }
    }

    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw ApiException(
        statusCode: response.statusCode,
        message: _friendlyMessage(response.statusCode, decodedMap),
        data: decodedMap?['data'],
      );
    }

    // Tự động mở gói ApiResponse { success, message, data, timestamp } từ Spring Boot.
    if (decodedMap != null &&
        decodedMap.containsKey('success') &&
        decodedMap.containsKey('data')) {
      return ApiHttpResult(
        statusCode: response.statusCode,
        data: decodedMap['data'],
        message: decodedMap['message'] as String?,
      );
    }

    return ApiHttpResult(statusCode: response.statusCode, data: decoded);
  }

  String _friendlyMessage(int status, Map<String, dynamic>? decoded) {
    final String? serverMsg = decoded?['message'] as String?;
    if (status == 401) {
      return serverMsg ??
          'Thông tin đăng nhập không chính xác hoặc tài khoản đang bị khóa.';
    }
    if (status == 429) {
      return 'Tài khoản tạm khóa đăng nhập 15 phút do nhập sai quá 5 lần liên tiếp.';
    }
    if (status == 403) {
      return 'Tài khoản không có quyền thực hiện thao tác này.';
    }
    if (status == 404) {
      return 'Không tìm thấy dữ liệu yêu cầu.';
    }
    if (status == 409) {
      return serverMsg ?? 'Số điện thoại này đã được đăng ký.';
    }
    if (status == 400) {
      return serverMsg ?? 'Thông tin nhập không hợp lệ, vui lòng kiểm tra lại.';
    }
    return serverMsg ?? 'Lỗi xử lý từ máy chủ ($status).';
  }
}
