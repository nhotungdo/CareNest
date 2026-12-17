import 'dart:io';

File _resolveFallbackFile() {
  final String baseDir = Platform.environment['USERPROFILE'] ??
      Platform.environment['HOME'] ??
      Directory.systemTemp.path;
  return File('$baseDir${Platform.pathSeparator}.carenest_mobile_cache.json');
}

Future<String?> readFallbackSession() async {
  try {
    final File file = _resolveFallbackFile();
    if (await file.exists()) {
      return await file.readAsString();
    }
  } catch (_) {
    // Ignore filesystem errors in restricted test sandboxes
  }
  return null;
}

Future<void> writeFallbackSession(String content) async {
  try {
    final File file = _resolveFallbackFile();
    await file.writeAsString(content, flush: true);
  } catch (_) {
    // Ignore filesystem errors
  }
}

Future<void> clearFallbackSession() async {
  try {
    final File file = _resolveFallbackFile();
    if (await file.exists()) {
      await file.delete();
    }
  } catch (_) {
    // Ignore filesystem errors
  }
}
