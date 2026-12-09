import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// Lưu cache thông tin phiên đăng nhập trên thiết bị Mobile
/// (Android SharedPreferences qua MethodChannel + fallback file cho Desktop/Test)
/// để sau lần đăng nhập đầu tiên, mở lại ứng dụng không cần đăng nhập lại nếu chưa đăng xuất.
class MobileSessionCache {
  MobileSessionCache._();

  static final MobileSessionCache instance = MobileSessionCache._();

  static const MethodChannel _channel = MethodChannel('carenest/session_cache');

  @visibleForTesting
  static bool useInMemoryOnlyForTests = false;

  String? _memoryJson;

  Future<Map<String, dynamic>?> read() async {
    String? raw;
    if (useInMemoryOnlyForTests) {
      raw = _memoryJson;
    } else {
      try {
        raw = await _channel.invokeMethod<String>('readSession');
      } on MissingPluginException {
        raw = await _readFallbackFile();
      } on PlatformException {
        raw = await _readFallbackFile();
      }
    }

    if (raw == null || raw.trim().isEmpty) {
      return null;
    }
    try {
      final Object? decoded = jsonDecode(raw);
      return decoded is Map<String, dynamic> ? decoded : null;
    } catch (_) {
      return null;
    }
  }

  Future<void> write(Map<String, dynamic> sessionData) async {
    final String encoded = jsonEncode(sessionData);
    _memoryJson = encoded;
    if (useInMemoryOnlyForTests) {
      return;
    }
    try {
      await _channel.invokeMethod<bool>(
        'writeSession',
        <String, dynamic>{'json': encoded},
      );
    } on MissingPluginException {
      await _writeFallbackFile(encoded);
    } on PlatformException {
      await _writeFallbackFile(encoded);
    }
  }

  Future<void> clear() async {
    _memoryJson = null;
    if (useInMemoryOnlyForTests) {
      return;
    }
    try {
      await _channel.invokeMethod<bool>('clearSession');
    } on MissingPluginException {
      await _clearFallbackFile();
    } on PlatformException {
      await _clearFallbackFile();
    }
  }

  File _resolveFallbackFile() {
    final String baseDir = Platform.environment['USERPROFILE'] ??
        Platform.environment['HOME'] ??
        Directory.systemTemp.path;
    return File('$baseDir${Platform.pathSeparator}.carenest_mobile_cache.json');
  }

  Future<String?> _readFallbackFile() async {
    if (kIsWeb) return _memoryJson;
    try {
      final File file = _resolveFallbackFile();
      if (await file.exists()) {
        return await file.readAsString();
      }
    } catch (_) {
      // Ignore filesystem errors in restricted test sandboxes
    }
    return _memoryJson;
  }

  Future<void> _writeFallbackFile(String content) async {
    if (kIsWeb) return;
    try {
      final File file = _resolveFallbackFile();
      await file.writeAsString(content, flush: true);
    } catch (_) {
      // Ignore filesystem errors
    }
  }

  Future<void> _clearFallbackFile() async {
    if (kIsWeb) return;
    try {
      final File file = _resolveFallbackFile();
      if (await file.exists()) {
        await file.delete();
      }
    } catch (_) {
      // Ignore filesystem errors
    }
  }
}
