import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';

/// Ngoại lệ chuẩn hóa khi gọi API thất bại.
class ApiException implements Exception {
  const ApiException({
    required this.message,
    this.statusCode,
  });

  final String message;
  final int? statusCode;

  @override
  String toString() => message;
}

/// Client HTTP nhẹ dùng [HttpClient] mặc định của Dart để giao tiếp backend Spring Boot (:8080).
class ApiClient {
  ApiClient({
    String? baseUrl,
    HttpClient? httpClient,
  })  : baseUrl = baseUrl ?? _resolveDefaultBaseUrl(),
        _httpClient = httpClient ?? HttpClient() {
    _httpClient.connectionTimeout = const Duration(seconds: 8);
  }

  static String _resolveDefaultBaseUrl() {
    const String envUrl = String.fromEnvironment('API_BASE_URL');
    if (envUrl.isNotEmpty) {
      return envUrl;
    }
    if (Platform.isAndroid) {
      return 'http://10.0.2.2:8080/api/v1';
    }
    return 'http://localhost:8080/api/v1';
  }

  final String baseUrl;
  final HttpClient _httpClient;
  String? _authToken;

  String? get authToken => _authToken;

  /// Cập nhật JWT token sau khi đăng nhập thành công.
  void setAuthToken(String? token) {
    _authToken = token;
  }

  Future<Map<String, dynamic>> get(String path) => _send('GET', path);

  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
  }) =>
      _send('POST', path, body: body);

  Future<Map<String, dynamic>> put(
    String path, {
    Map<String, dynamic>? body,
  }) =>
      _send('PUT', path, body: body);

  Future<Map<String, dynamic>> patch(
    String path, {
    Map<String, dynamic>? body,
  }) =>
      _send('PATCH', path, body: body);

  Future<Map<String, dynamic>> delete(String path) => _send('DELETE', path);

  Future<Map<String, dynamic>> _send(
    String method,
    String path, {
    Map<String, dynamic>? body,
  }) async {
    try {
      return await _executeRequest(baseUrl, method, path, body: body);
    } on SocketException catch (e) {
      // Dự phòng cho máy thật Android cắm cáp chạy `adb reverse tcp:8080 tcp:8080`
      if (Platform.isAndroid && baseUrl.contains('10.0.2.2')) {
        try {
          return await _executeRequest(
            'http://127.0.0.1:8080/api/v1',
            method,
            path,
            body: body,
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

  Future<Map<String, dynamic>> _executeRequest(
    String targetBaseUrl,
    String method,
    String path, {
    Map<String, dynamic>? body,
  }) async {
    final Uri uri = Uri.parse('$targetBaseUrl$path');
    final HttpClientRequest request = await _httpClient.openUrl(method, uri);
    request.headers.contentType = ContentType.json;
    request.headers.set(HttpHeaders.acceptHeader, 'application/json');

    if (_authToken != null && _authToken!.isNotEmpty) {
      request.headers
          .set(HttpHeaders.authorizationHeader, 'Bearer $_authToken');
    }

    if (body != null) {
      request.write(jsonEncode(body));
    }

    final HttpClientResponse response = await request.close();
    final String rawBody = await response.transform(utf8.decoder).join();
    final Map<String, dynamic> decoded = rawBody.isEmpty
        ? <String, dynamic>{}
        : (jsonDecode(rawBody) as Map<String, dynamic>);

    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw ApiException(
        statusCode: response.statusCode,
        message: _friendlyMessage(response.statusCode, decoded),
      );
    }

    return decoded;
  }

  String _friendlyMessage(int status, Map<String, dynamic> decoded) {
    if (status == 401) {
      return 'Thông tin đăng nhập không chính xác hoặc tài khoản đang bị khóa.';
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
      return 'Số điện thoại hoặc email này đã được đăng ký.';
    }
    if (status == 400) {
      return 'Thông tin nhập không hợp lệ, vui lòng kiểm tra lại.';
    }
    return (decoded['message'] as String?) ?? 'Lỗi xử lý từ máy chủ ($status).';
  }
}
