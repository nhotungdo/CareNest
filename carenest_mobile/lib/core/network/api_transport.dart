import 'dart:typed_data';

import 'api_transport_io.dart'
    if (dart.library.js_interop) 'api_transport_web.dart' as platform;

/// Kết quả HTTP thô trả về từ tầng truyền tải (IO hoặc Web).
class RawHttpResponse {
  const RawHttpResponse({
    required this.statusCode,
    this.bodyText = '',
    this.bodyBytes,
  });

  final int statusCode;
  final String bodyText;
  final Uint8List? bodyBytes;
}

/// Ngoại lệ mức kết nối mạng từ tầng truyền tải.
class ApiTransportConnectionException implements Exception {
  const ApiTransportConnectionException(this.detail);

  final String detail;

  @override
  String toString() => detail;
}

/// Giao diện trừu tượng cho HTTP client chạy trên cả Native (`dart:io`) và Flutter Web.
abstract class ApiTransport {
  Future<RawHttpResponse> send({
    required String method,
    required Uri uri,
    required Map<String, String> headers,
    String? textBody,
    List<int>? binaryBody,
    bool expectBinary = false,
  });

  void close();
}

String resolvePlatformDefaultBaseUrl({
  required String envBaseUrl,
  required String careNestApiUrl,
}) =>
    platform.resolvePlatformDefaultBaseUrl(
      envBaseUrl: envBaseUrl,
      careNestApiUrl: careNestApiUrl,
    );

bool get isAndroidPlatform => platform.isAndroidPlatform;

ApiTransport createApiTransport({Object? httpClient}) =>
    platform.createApiTransport(httpClient: httpClient);
