import 'dart:convert';
import 'dart:io';

/// Ngoại lệ chuẩn hóa khi gọi API thất bại.
class ApiException implements Exception {
  const ApiException({required this.message, this.statusCode});

  final String message;
  final int? statusCode;

  @override
  String toString() => 'ApiException($statusCode): $message';
}

/// Client HTTP nhẹ dùng [HttpClient] mặc định của Dart để giao tiếp backend.
class ApiClient {
  ApiClient({
    this.baseUrl = 'http://10.0.2.2:3000/api/v1',
    HttpClient? httpClient,
  }) : _httpClient = httpClient ?? HttpClient();

  final String baseUrl;
  final HttpClient _httpClient;
  String? _authToken;

  /// Cập nhật JWT token sau khi đăng nhập thành công.
  void setAuthToken(String? token) {
    _authToken = token;
  }

  void close() => _httpClient.close(force: true);

  Future<Map<String, dynamic>> get(String path) => _send('GET', path);

  Future<Map<String, dynamic>> post(
    String path, {
    Map<String, dynamic>? body,
  }) => _send('POST', path, body: body);

  Future<Map<String, dynamic>> put(String path, {Map<String, dynamic>? body}) =>
      _send('PUT', path, body: body);

  Future<Map<String, dynamic>> patch(
    String path, {
    Map<String, dynamic>? body,
  }) => _send('PATCH', path, body: body);

  Future<Map<String, dynamic>> delete(String path) => _send('DELETE', path);

  Future<Map<String, dynamic>> uploadFile(String path, List<int> bytes) {
    return _send('PUT', path, file: bytes);
  }

  Future<Map<String, dynamic>> _send(
    String method,
    String path, {
    Map<String, dynamic>? body,
    List<int>? file,
  }) async {
    final Uri uri = Uri.parse('$baseUrl$path');
    final HttpClientRequest request = await _httpClient.openUrl(method, uri);
    request.headers.contentType = ContentType.json;
    request.headers.set(HttpHeaders.acceptHeader, 'application/json');

    if (_authToken != null && _authToken!.isNotEmpty) {
      request.headers.set(
        HttpHeaders.authorizationHeader,
        'Bearer $_authToken',
      );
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

    final HttpClientResponse response = await request.close();
    final String rawBody = await response.transform(utf8.decoder).join();
    if (response.statusCode < 200 || response.statusCode >= 300) {
      String? message;
      try {
        final decoded = jsonDecode(rawBody);
        if (decoded is Map<String, dynamic>) {
          message = decoded['message'] as String?;
        }
      } on FormatException {
        // A proxy may return a non-JSON error.
      }
      throw ApiException(
        statusCode: response.statusCode,
        message: message ?? 'Lỗi kết nối máy chủ',
      );
    }

    return rawBody.isEmpty ? {} : jsonDecode(rawBody) as Map<String, dynamic>;
  }
}
