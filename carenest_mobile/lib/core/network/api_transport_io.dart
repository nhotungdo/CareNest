import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:carenest_mobile/core/network/api_transport.dart';

String resolvePlatformDefaultBaseUrl({
  required String envBaseUrl,
  required String careNestApiUrl,
}) {
  if (envBaseUrl.isNotEmpty) return envBaseUrl;
  if (careNestApiUrl.isNotEmpty) return careNestApiUrl;
  if (Platform.isAndroid) {
    // 10.0.2.2 trỏ thẳng về localhost:8080 trên máy tính chạy Android / Wear OS Emulator.
    return 'http://10.0.2.2:8080/api/v1';
  }
  return 'http://localhost:8080/api/v1';
}

bool get isAndroidPlatform => Platform.isAndroid;

ApiTransport createApiTransport({Object? httpClient}) {
  final HttpClient client = httpClient is HttpClient
      ? httpClient
      : (HttpClient()..connectionTimeout = const Duration(seconds: 8));
  return _IoApiTransport(client);
}

class _IoApiTransport implements ApiTransport {
  _IoApiTransport(this._httpClient);

  final HttpClient _httpClient;

  @override
  Future<RawHttpResponse> send({
    required String method,
    required Uri uri,
    required Map<String, String> headers,
    String? textBody,
    List<int>? binaryBody,
    bool expectBinary = false,
  }) async {
    try {
      final HttpClientRequest request = await _httpClient.openUrl(method, uri);
      request.headers.set('ngrok-skip-browser-warning', 'true');
      headers.forEach((String key, String value) {
        request.headers.set(key, value);
      });

      if (binaryBody != null) {
        request.add(binaryBody);
      } else if (textBody != null) {
        request.add(utf8.encode(textBody));
      }

      final HttpClientResponse response = await request.close();
      if (expectBinary &&
          response.statusCode >= 200 &&
          response.statusCode < 300) {
        final BytesBuilder bytes = BytesBuilder(copy: false);
        await for (final List<int> chunk in response) {
          bytes.add(chunk);
        }
        return RawHttpResponse(
          statusCode: response.statusCode,
          bodyBytes: bytes.takeBytes(),
        );
      }

      final String rawBody = await response.transform(utf8.decoder).join();
      return RawHttpResponse(
        statusCode: response.statusCode,
        bodyText: rawBody,
      );
    } on SocketException catch (e) {
      throw ApiTransportConnectionException(e.toString());
    }
  }

  @override
  void close() => _httpClient.close(force: true);
}
