import 'dart:js_interop';
import 'dart:js_interop_unsafe';
import 'dart:typed_data';

import 'package:carenest_mobile/core/network/api_transport.dart';

String resolvePlatformDefaultBaseUrl({
  required String envBaseUrl,
  required String careNestApiUrl,
}) {
  if (envBaseUrl.isNotEmpty) return envBaseUrl;
  if (careNestApiUrl.isNotEmpty) return careNestApiUrl;
  return 'http://localhost:8080/api/v1';
}

bool get isAndroidPlatform => false;

ApiTransport createApiTransport({Object? httpClient}) => _WebApiTransport();

@JS('fetch')
external JSPromise<JSObject> _jsFetch(JSString url, JSObject init);

class _WebApiTransport implements ApiTransport {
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
      final JSObject jsHeaders = JSObject();
      headers.forEach((String key, String value) {
        jsHeaders.setProperty(key.toJS, value.toJS);
      });

      final JSObject init = JSObject();
      init.setProperty('method'.toJS, method.toJS);
      init.setProperty('headers'.toJS, jsHeaders);

      if (binaryBody != null) {
        final Uint8List bytes = binaryBody is Uint8List
            ? binaryBody
            : Uint8List.fromList(binaryBody);
        init.setProperty('body'.toJS, bytes.toJS);
      } else if (textBody != null) {
        init.setProperty('body'.toJS, textBody.toJS);
      }

      final JSObject response = await _jsFetch(uri.toString().toJS, init)
          .toDart
          .timeout(const Duration(seconds: 15));

      final JSAny? rawStatus = response.getProperty('status'.toJS);
      final int statusCode = (rawStatus as JSNumber?)?.toDartInt ?? 0;

      if (expectBinary && statusCode >= 200 && statusCode < 300) {
        final JSPromise<JSArrayBuffer> bufPromise =
            response.callMethod<JSPromise<JSArrayBuffer>>('arrayBuffer'.toJS);
        final JSArrayBuffer arrayBuffer = await bufPromise.toDart;
        return RawHttpResponse(
          statusCode: statusCode,
          bodyBytes: arrayBuffer.toDart.asUint8List(),
        );
      }

      final JSPromise<JSString> textPromise =
          response.callMethod<JSPromise<JSString>>('text'.toJS);
      final String bodyText = (await textPromise.toDart).toDart;
      return RawHttpResponse(
        statusCode: statusCode,
        bodyText: bodyText,
      );
    } catch (e) {
      throw ApiTransportConnectionException(e.toString());
    }
  }

  @override
  void close() {}
}
