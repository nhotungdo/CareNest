import 'dart:convert';
import 'dart:io';

/// Ngoại lệ chuẩn hóa khi gọi API thất bại.
class ApiException implements Exception {
  const ApiException({
    required this.message,
    this.statusCode,
  });

  final String message;
  final int? statusCode;

  @override
  String toString() => 'ApiException($statusCode): $message';
}

/// Client HTTP nhẹ dùng [HttpClient] mặc định của Dart để giao tiếp backend Spring Boot.
class ApiClient {
  ApiClient({
    this.baseUrl = 'http://10.0.2.2:8080/api/v1',
    HttpClient? httpClient,
  }) : _httpClient = httpClient ?? HttpClient();

  /// Phiên dùng chung giữa các màn hình sau khi đăng nhập.
  static final ApiClient shared = ApiClient();

  final String baseUrl;
  final HttpClient _httpClient;
  String? _authToken;
  String? currentAccountType;
  String? currentElderId;
  String? currentElderName;

  bool get hasToken => _authToken != null && _authToken!.isNotEmpty;

  /// Cập nhật JWT token sau khi đăng nhập thành công.
  void setAuthToken(String? token) {
    _authToken = token;
  }

  void clearSession() {
    _authToken = null;
    currentAccountType = null;
    currentElderId = null;
    currentElderName = null;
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

  Future<Map<String, dynamic>> postMultipart(
    String path, {
    Map<String, String> fields = const <String, String>{},
  }) async {
    final Uri uri = Uri.parse('$baseUrl$path');
    final String boundary =
        '----CareNestWatch${DateTime.now().millisecondsSinceEpoch}';
    final HttpClientRequest request = await _httpClient.postUrl(uri);
    request.headers.set(
      HttpHeaders.contentTypeHeader,
      'multipart/form-data; boundary=$boundary',
    );
    request.headers.set(HttpHeaders.acceptHeader, 'application/json');
    _applyAuthHeader(request);

    final StringBuffer buffer = StringBuffer();
    for (final MapEntry<String, String> entry in fields.entries) {
      buffer
        ..write('--$boundary\r\n')
        ..write('Content-Disposition: form-data; name="${entry.key}"\r\n\r\n')
        ..write('${entry.value}\r\n');
    }
    buffer.write('--$boundary--\r\n');
    request.add(utf8.encode(buffer.toString()));

    return _decodeResponse(await request.close());
  }

  void _applyAuthHeader(HttpClientRequest request) {
    if (_authToken != null && _authToken!.isNotEmpty) {
      request.headers.set(
        HttpHeaders.authorizationHeader,
        'Bearer $_authToken',
      );
    }
  }

  Future<Map<String, dynamic>> _send(
    String method,
    String path, {
    Map<String, dynamic>? body,
  }) async {
    final Uri uri = Uri.parse('$baseUrl$path');
    final HttpClientRequest request = await _httpClient.openUrl(method, uri);
    request.headers.contentType = ContentType.json;
    request.headers.set(HttpHeaders.acceptHeader, 'application/json');
    _applyAuthHeader(request);

    if (body != null) {
      request.write(jsonEncode(body));
    }

    return _decodeResponse(await request.close());
  }

  Future<Map<String, dynamic>> _decodeResponse(
    HttpClientResponse response,
  ) async {
    final String rawBody = await response.transform(utf8.decoder).join();
    final Map<String, dynamic> decoded = rawBody.isEmpty
        ? <String, dynamic>{}
        : (jsonDecode(rawBody) as Map<String, dynamic>);

    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw ApiException(
        statusCode: response.statusCode,
        message: (decoded['message'] as String?) ?? 'Lỗi kết nối máy chủ',
      );
    }

    return decoded;
  }
}
