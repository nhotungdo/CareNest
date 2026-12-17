import 'server_discovery_io.dart'
    if (dart.library.js_interop) 'server_discovery_web.dart' as platform;

/// Tự động dò tìm địa chỉ CareNest Spring Boot Backend (:8080) qua:
/// 1) URL đã lưu trước đó hoặc `--dart-define=API_BASE_URL`
/// 2) Cáp USB (`127.0.0.1:8080` qua `adb reverse`) / Android Emulator (`10.0.2.2:8080`)
/// 3) UDP LAN broadcast (`CARENEST_DISCOVER` -> cổng 48080)
/// 4) Quét nhanh toàn bộ dải Wi-Fi LAN `/24` hiện tại trên cổng 8080
Future<String?> discoverCareNestServerBaseUrl({
  String? cachedUrl,
  String? envUrl,
  String? publicUrl,
  int port = 8080,
}) =>
    platform.discoverCareNestServerBaseUrl(
      cachedUrl: cachedUrl,
      envUrl: envUrl,
      publicUrl: publicUrl,
      port: port,
    );

/// Kiểm tra một địa chỉ `baseUrl` có phải CareNest Backend đang chạy hay không.
Future<bool> verifyCareNestServerBaseUrl(String baseUrl) =>
    platform.verifyCareNestServerBaseUrl(baseUrl);

bool _isIpv4OrLocalHost(String host) {
  if (host == 'localhost') return true;
  return RegExp(r'^\d{1,3}(\.\d{1,3}){3}$').hasMatch(host);
}

/// Chuẩn hóa chuỗi người dùng nhập (VD: `192.168.1.5`, `10.33.87.228:8080` hoặc `https://xxxx.ngrok-free.app`)
/// thành URL API hợp lệ có hậu tố `/api/v1`.
String? normalizeServerBaseUrlInput(String rawInput, {int defaultPort = 8080}) {
  final String trimmed = rawInput.trim();
  if (trimmed.isEmpty) return null;

  final bool explicitScheme =
      trimmed.startsWith('http://') || trimmed.startsWith('https://');
  String candidate = trimmed;
  if (!explicitScheme) {
    final String firstSegment = trimmed.split('/').first.split(':').first;
    final bool looksPublicDomain = !_isIpv4OrLocalHost(firstSegment) &&
        firstSegment.contains('.') &&
        !trimmed.contains(':$defaultPort');
    candidate = looksPublicDomain ? 'https://$trimmed' : 'http://$trimmed';
  }

  final Uri? parsed = Uri.tryParse(candidate);
  if (parsed == null || parsed.host.trim().isEmpty) {
    return null;
  }

  final String scheme = parsed.scheme.isEmpty ? 'http' : parsed.scheme;
  String path = parsed.path.trim();
  while (path.endsWith('/')) {
    path = path.substring(0, path.length - 1);
  }
  if (path.isEmpty) {
    path = '/api/v1';
  } else if (!path.endsWith('/api/v1')) {
    path = '$path/api/v1';
  }

  final int? effectivePort =
      parsed.hasPort ? parsed.port : (scheme == 'https' ? null : defaultPort);

  return Uri(
    scheme: scheme,
    host: parsed.host,
    port: effectivePort,
    path: path,
  ).toString();
}
