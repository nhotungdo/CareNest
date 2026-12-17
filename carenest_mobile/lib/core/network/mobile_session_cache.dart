import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/network/session_storage.dart';

/// Lưu cache thông tin phiên đăng nhập trên thiết bị Mobile
/// (Android SharedPreferences qua MethodChannel, localStorage trên Web, và file cho Desktop/Test)
/// để sau lần đăng nhập đầu tiên, mở lại ứng dụng không cần đăng nhập lại nếu chưa đăng xuất.
class MobileSessionCache {
  MobileSessionCache._();

  static final MobileSessionCache instance = MobileSessionCache._();

  static const MethodChannel _channel = MethodChannel('carenest/session_cache');

  @visibleForTesting
  static bool useInMemoryOnlyForTests = false;

  String? _memoryJson;
  String? _memoryServerUrl;

  Future<String?> readServerUrl() async {
    if (useInMemoryOnlyForTests) return _memoryServerUrl;
    if (kIsWeb) return _memoryServerUrl;
    try {
      final String? url = await _channel.invokeMethod<String>('readServerUrl');
      final String trimmed = (url ?? '').trim();
      return trimmed.isEmpty ? _memoryServerUrl : trimmed;
    } on MissingPluginException {
      return _memoryServerUrl;
    } on PlatformException {
      return _memoryServerUrl;
    }
  }

  Future<void> writeServerUrl(String? url) async {
    final String trimmed = (url ?? '').trim();
    _memoryServerUrl = trimmed.isEmpty ? null : trimmed;
    if (useInMemoryOnlyForTests || kIsWeb) {
      return;
    }
    try {
      await _channel.invokeMethod<bool>(
        'writeServerUrl',
        <String, dynamic>{'url': trimmed},
      );
    } on MissingPluginException {
      // ignore in non-Android test environments
    } on PlatformException {
      // ignore
    }
  }

  Future<Map<String, dynamic>?> read() async {
    String? raw;
    if (useInMemoryOnlyForTests) {
      raw = _memoryJson;
    } else if (kIsWeb) {
      raw = await readFallbackSession() ?? _memoryJson;
    } else {
      try {
        raw = await _channel.invokeMethod<String>('readSession');
      } on MissingPluginException {
        raw = await readFallbackSession() ?? _memoryJson;
      } on PlatformException {
        raw = await readFallbackSession() ?? _memoryJson;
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
    if (kIsWeb) {
      await writeFallbackSession(encoded);
      return;
    }
    try {
      await _channel.invokeMethod<bool>(
        'writeSession',
        <String, dynamic>{'json': encoded},
      );
    } on MissingPluginException {
      await writeFallbackSession(encoded);
    } on PlatformException {
      await writeFallbackSession(encoded);
    }
  }

  Future<void> clear() async {
    _memoryJson = null;
    if (useInMemoryOnlyForTests) {
      return;
    }
    if (kIsWeb) {
      await clearFallbackSession();
      return;
    }
    try {
      await _channel.invokeMethod<bool>('clearSession');
    } on MissingPluginException {
      await clearFallbackSession();
    } on PlatformException {
      await clearFallbackSession();
    }
  }
}
