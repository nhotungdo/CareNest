import 'session_storage_io.dart'
    if (dart.library.js_interop) 'session_storage_web.dart' as platform;

Future<String?> readFallbackSession() => platform.readFallbackSession();

Future<void> writeFallbackSession(String content) =>
    platform.writeFallbackSession(content);

Future<void> clearFallbackSession() => platform.clearFallbackSession();
