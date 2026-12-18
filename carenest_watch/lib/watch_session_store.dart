import 'package:flutter/services.dart';

/// Thông tin phiên đăng nhập đồng hồ được lưu bền vững trên thiết bị Wear OS.
class WatchStoredSession {
  const WatchStoredSession({
    required this.token,
    required this.elderId,
    required this.elderName,
    required this.elderPhone,
  });

  final String token;
  final String elderId;
  final String elderName;
  final String elderPhone;

  bool get hasCredentials => elderPhone.isNotEmpty && token.isNotEmpty;
}

class WatchAutoVitalsConfig {
  const WatchAutoVitalsConfig({
    this.enabled = true,
    this.intervalSeconds = 15,
  });

  final bool enabled;
  final int intervalSeconds;
}

/// Lưu và khôi phục phiên đăng nhập qua Android SharedPreferences (không cần plugin ngoài).
class WatchSessionStore {
  const WatchSessionStore();

  static const MethodChannel _channel = MethodChannel('carenest.watch/storage');

  Future<WatchStoredSession?> load() async {
    try {
      final Object? raw = await _channel.invokeMethod<Object?>('loadSession');
      if (raw is! Map<Object?, Object?>) return null;
      final String token = (raw['token'] as String?)?.trim() ?? '';
      final String elderId = (raw['elderId'] as String?)?.trim() ?? '';
      final String elderName = (raw['elderName'] as String?)?.trim() ?? '';
      final String elderPhone = (raw['elderPhone'] as String?)?.trim() ?? '';
      if (token.isEmpty && elderPhone.isEmpty) return null;
      return WatchStoredSession(
        token: token,
        elderId: elderId,
        elderName: elderName,
        elderPhone: elderPhone,
      );
    } catch (_) {
      return null;
    }
  }

  Future<void> save(WatchStoredSession session) async {
    try {
      await _channel.invokeMethod<void>(
        'saveSession',
        <String, dynamic>{
          'token': session.token,
          'elderId': session.elderId,
          'elderName': session.elderName,
          'elderPhone': session.elderPhone,
        },
      );
    } catch (_) {
      // Bỏ qua khi chạy trong môi trường test không có MethodChannel Android.
    }
  }

  Future<void> clear() async {
    try {
      await _channel.invokeMethod<void>('clearSession');
    } catch (_) {}
  }

  /// Đọc URL Backend đã lưu riêng trên đồng hồ (không bị xóa khi đăng xuất).
  Future<String?> loadServerUrl() async {
    try {
      final Object? raw = await _channel.invokeMethod<Object?>('loadServerUrl');
      if (raw is String) {
        final String trimmed = raw.trim();
        return trimmed.isEmpty ? null : trimmed;
      }
      return null;
    } catch (_) {
      return null;
    }
  }

  /// Lưu URL Backend tùy chỉnh vào SharedPreferences để dùng cho các lần mở app sau.
  Future<void> saveServerUrl(String serverUrl) async {
    try {
      await _channel.invokeMethod<void>(
        'saveServerUrl',
        <String, dynamic>{'serverUrl': serverUrl.trim()},
      );
    } catch (_) {}
  }

  Future<void> clearServerUrl() => saveServerUrl('');

  Future<WatchAutoVitalsConfig> loadAutoVitalsConfig() async {
    try {
      final Object? raw =
          await _channel.invokeMethod<Object?>('loadAutoVitalsConfig');
      if (raw is Map<Object?, Object?>) {
        final bool enabled = raw['enabled'] != false;
        final int interval =
            ((raw['intervalSeconds'] as num?)?.toInt() ?? 15).clamp(10, 30);
        return WatchAutoVitalsConfig(
          enabled: enabled,
          intervalSeconds: interval,
        );
      }
    } catch (_) {}
    return const WatchAutoVitalsConfig();
  }

  Future<void> saveAutoVitalsConfig(WatchAutoVitalsConfig config) async {
    try {
      await _channel.invokeMethod<void>(
        'saveAutoVitalsConfig',
        <String, dynamic>{
          'enabled': config.enabled,
          'intervalSeconds': config.intervalSeconds.clamp(10, 30),
        },
      );
    } catch (_) {}
  }
}
