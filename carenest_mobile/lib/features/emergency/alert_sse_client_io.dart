import 'dart:async';
import 'dart:convert';
import 'dart:io';

/// Kết nối SSE tới `GET /api/v1/emergency-alerts/stream` cho Android/Desktop (Guardian nhận SOS tức thời).
void Function() subscribeAlertSse({
  required String baseUrl,
  required String token,
  required void Function(String eventType) onEvent,
}) {
  bool closed = false;
  HttpClient? client;
  StreamSubscription<String>? lineSub;
  Timer? reconnectTimer;

  late void Function() scheduleReconnect;

  Future<void> connect() async {
    if (closed) return;
    client?.close(force: true);
    client = HttpClient()..connectionTimeout = const Duration(seconds: 10);
    try {
      final Uri uri = Uri.parse('$baseUrl/emergency-alerts/stream');
      final HttpClientRequest req = await client!.getUrl(uri);
      req.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
      req.headers.set(HttpHeaders.acceptHeader, 'text/event-stream');
      final HttpClientResponse res = await req.close();
      if (closed || res.statusCode != 200) {
        scheduleReconnect();
        return;
      }
      String? currentEvent;
      lineSub = res
          .transform(utf8.decoder)
          .transform(const LineSplitter())
          .listen(
            (String line) {
              if (closed) return;
              if (line.startsWith('event:')) {
                currentEvent = line.substring(6).trim();
              } else if (line.isEmpty) {
                if (currentEvent != null && currentEvent!.startsWith('alert.')) {
                  onEvent(currentEvent!);
                }
                currentEvent = null;
              }
            },
            onError: (_) => scheduleReconnect(),
            onDone: () => scheduleReconnect(),
            cancelOnError: true,
          );
    } catch (_) {
      scheduleReconnect();
    }
  }

  scheduleReconnect = () {
    if (closed) return;
    reconnectTimer?.cancel();
    reconnectTimer = Timer(const Duration(seconds: 4), () {
      if (!closed) unawaited(connect());
    });
  };

  unawaited(connect());

  return () {
    closed = true;
    reconnectTimer?.cancel();
    unawaited(lineSub?.cancel());
    client?.close(force: true);
  };
}
