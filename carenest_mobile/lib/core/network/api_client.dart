import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:flutter/foundation.dart';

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
class ApiClient {
  ApiClient({String? baseUrl, HttpClient? httpClient})
    : baseUrl = baseUrl ?? _resolveDefaultBaseUrl(),
      _httpClient = httpClient ?? HttpClient() {
    _httpClient.connectionTimeout = const Duration(seconds: 8);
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

  static String _resolveDefaultBaseUrl() {
    if (_envBaseUrl.isNotEmpty) return _envBaseUrl;
    if (_careNestApiUrl.isNotEmpty) return _careNestApiUrl;
    if (Platform.isAndroid) {
      // 10.0.2.2 trỏ thẳng về localhost:8080 trên máy tính chạy Android / Wear OS Emulator.
      return 'http://10.0.2.2:8080/api/v1';
    }
    return 'http://localhost:8080/api/v1';
  }

  final String baseUrl;
  final HttpClient _httpClient;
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
  void close() => _httpClient.close(force: true);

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
    final Uri uri = Uri.parse('$baseUrl$path');
    final String boundary =
        '----CareNestMultipart${DateTime.now().millisecondsSinceEpoch}';
    final HttpClientRequest request = await _httpClient.postUrl(uri);
    request.headers.set(
      HttpHeaders.contentTypeHeader,
      'multipart/form-data; boundary=$boundary',
    );
    request.headers.set(HttpHeaders.acceptHeader, 'application/json');
    if (includeAuth) {
      _applyAuthHeader(request);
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
    request.add(builder.takeBytes());

    final ApiHttpResult result = await _decodeResponse(await request.close());
    return _asMap(result.data);
  }

  void _applyAuthHeader(HttpClientRequest request) {
    if (_authToken != null && _authToken!.isNotEmpty) {
      request.headers.set(
        HttpHeaders.authorizationHeader,
        'Bearer $_authToken',
      );
    }
  }

  Map<String, dynamic> _asMap(dynamic value) {
    if (value is Map<String, dynamic>) return value;
    return <String, dynamic>{'data': value};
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
        baseUrl,
        method,
        path,
        body: body,
        includeAuth: includeAuth,
        file: file,
        binary: binary,
      );
    } on SocketException catch (e) {
      // Dự phòng cho máy thật Android cắm cáp chạy `adb reverse tcp:8080 tcp:8080`
      if (Platform.isAndroid && baseUrl.contains('10.0.2.2')) {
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
          // Fall through to report standard connection message
        }
      }
      debugPrint('[CareNest API] Loi ket noi ($baseUrl$path): $e');
      throw const ApiException(
        message:
            'Không thể kết nối tới máy chủ CareNest (:8080). Vui lòng kiểm tra Spring Boot Backend đã chạy.',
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
    final HttpClientRequest request = await _httpClient.openUrl(method, uri);
    request.headers.contentType = ContentType.json;
    request.headers.set(
      HttpHeaders.acceptHeader,
      binary
          ? 'application/octet-stream, application/json'
          : 'application/json',
    );

    if (includeAuth) {
      _applyAuthHeader(request);
    }

    if (body != null) {
      request.write(jsonEncode(body));
    }
    if (file != null) {
      final boundary = 'carenest-${DateTime.now().microsecondsSinceEpoch}';
      request.headers.contentType = ContentType(
        'multipart',
        'form-data',
        parameters: {'boundary': boundary},
      );
      request.add(
        ascii.encode(
          '--$boundary\r\n'
          'Content-Disposition: form-data; name="file"; filename="document"\r\n'
          'Content-Type: application/octet-stream\r\n\r\n',
        ),
      );
      request.add(file);
      request.add(ascii.encode('\r\n--$boundary--\r\n'));
    }

    final response = await request.close();
    if (binary && response.statusCode >= 200 && response.statusCode < 300) {
      final bytes = BytesBuilder(copy: false);
      await for (final chunk in response) {
        bytes.add(chunk);
      }
      return ApiHttpResult(
        statusCode: response.statusCode,
        data: bytes.takeBytes(),
      );
    }
    return _decodeResponse(response);
  }

  Future<ApiHttpResult> _decodeResponse(HttpClientResponse response) async {
    final String rawBody = await response.transform(utf8.decoder).join();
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
