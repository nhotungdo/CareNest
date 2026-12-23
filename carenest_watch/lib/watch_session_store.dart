import 'dart:convert';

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
    this.intervalSeconds = 1800,
  });

  final bool enabled;
  final int intervalSeconds;
}

/// Cấu hình giám sát động theo từng Bệnh viện & Bệnh nhân tải từ Backend (không hardcode).
class WatchMonitoringConfig {
  const WatchMonitoringConfig({
    this.hospitalCode = 'DEFAULT',
    this.hospitalName = 'CareNest',
    this.shortLabel = 'CareNest',
    this.hotline = '115',
    this.wakeKeywords = const <String>[],
    this.commonSosKeywords = const <String>['cuu toi', 'cap cuu', 'sos'],
    this.effectiveSosKeywords = const <String>['cuu toi', 'cap cuu', 'sos'],
    this.sosAckSpeech = 'Đã gửi tín hiệu khẩn cấp tới nhân viên y tế trực!',
    this.measureMode = 'MILESTONES',
    this.intervalMinutes = 30,
    this.milestones = const <String>['07:00', '12:00', '18:00', '21:00'],
    this.recheckDelaySec = 20,
    this.warningMinHr,
    this.warningMaxHr = 100,
    this.warningMinSpo2 = 91,
    this.criticalMinHr = 45,
    this.criticalMaxHr = 130,
    this.criticalMinSpo2 = 90,
  });

  final String hospitalCode;
  final String hospitalName;
  final String shortLabel;
  final String hotline;
  final List<String> wakeKeywords;
  final List<String> commonSosKeywords;
  final List<String> effectiveSosKeywords;
  final String sosAckSpeech;
  final String measureMode;
  final int intervalMinutes;
  final List<String> milestones;
  final int recheckDelaySec;
  final int? warningMinHr;
  final int warningMaxHr;
  final int warningMinSpo2;
  final int criticalMinHr;
  final int criticalMaxHr;
  final int criticalMinSpo2;

  String classifyTier(int heartRate, int spo2) {
    if (heartRate < criticalMinHr ||
        heartRate > criticalMaxHr ||
        spo2 <= criticalMinSpo2) {
      return 'RED';
    }
    final bool warnHr =
        (warningMinHr != null && heartRate < warningMinHr!) ||
        heartRate > warningMaxHr;
    final bool warnSpo2 = spo2 <= warningMinSpo2 + 2;
    if (warnHr || warnSpo2) {
      return 'YELLOW';
    }
    return 'GREEN';
  }

  String scheduleSummaryLabel() {
    if (measureMode == 'INTERVAL') {
      return 'Đo mỗi ${intervalMinutes}p';
    }
    if (milestones.isEmpty) {
      return 'Đo theo mốc';
    }
    return 'Mốc: ${milestones.take(2).join(' · ')}';
  }

  Map<String, dynamic> toJson() => <String, dynamic>{
    'hospitalCode': hospitalCode,
    'hospitalName': hospitalName,
    'shortLabel': shortLabel,
    'hotline': hotline,
    'wakeKeywords': wakeKeywords,
    'commonSosKeywords': commonSosKeywords,
    'effectiveSosKeywords': effectiveSosKeywords,
    'sosAckSpeech': sosAckSpeech,
    'measureMode': measureMode,
    'intervalMinutes': intervalMinutes,
    'milestones': milestones,
    'recheckDelaySec': recheckDelaySec,
    'warningRange': <String, dynamic>{
      'minHr': warningMinHr,
      'maxHr': warningMaxHr,
      'minSpo2': warningMinSpo2,
    },
    'criticalRange': <String, dynamic>{
      'minHr': criticalMinHr,
      'maxHr': criticalMaxHr,
      'minSpo2': criticalMinSpo2,
    },
  };

  factory WatchMonitoringConfig.fromJson(Map<String, dynamic> json) {
    final Map<String, dynamic> warn =
        (json['warningRange'] as Map<String, dynamic>?) ?? const <String, dynamic>{};
    final Map<String, dynamic> crit =
        (json['criticalRange'] as Map<String, dynamic>?) ?? const <String, dynamic>{};
    final List<String> wake = _stringList(json['wakeKeywords']);
    final List<String> common = _stringList(json['commonSosKeywords']);
    final List<String> effective = _stringList(json['effectiveSosKeywords']);
    return WatchMonitoringConfig(
      hospitalCode: (json['hospitalCode'] as String?)?.trim() ?? 'DEFAULT',
      hospitalName: (json['hospitalName'] as String?)?.trim() ?? 'CareNest',
      shortLabel: (json['shortLabel'] as String?)?.trim() ??
          (json['hospitalName'] as String?)?.trim() ??
          'CareNest',
      hotline: (json['hotline'] as String?)?.trim() ?? '115',
      wakeKeywords: wake,
      commonSosKeywords: common.isNotEmpty
          ? common
          : const <String>['cuu toi', 'cap cuu', 'sos'],
      effectiveSosKeywords: effective.isNotEmpty
          ? effective
          : <String>{...wake, ...common, 'cuu toi', 'cap cuu', 'sos'}.toList(),
      sosAckSpeech: (json['sosAckSpeech'] as String?)?.trim() ??
          'Đã gửi tín hiệu khẩn cấp tới nhân viên y tế trực!',
      measureMode: ((json['measureMode'] as String?) ?? 'MILESTONES')
          .trim()
          .toUpperCase(),
      intervalMinutes: ((json['intervalMinutes'] as num?)?.toInt() ?? 30)
          .clamp(1, 1440),
      milestones: _stringList(json['milestones']).isNotEmpty
          ? _stringList(json['milestones'])
          : const <String>['07:00', '12:00', '18:00', '21:00'],
      recheckDelaySec: ((json['recheckDelaySec'] as num?)?.toInt() ?? 20)
          .clamp(5, 120),
      warningMinHr: (warn['minHr'] as num?)?.toInt(),
      warningMaxHr: (warn['maxHr'] as num?)?.toInt() ?? 100,
      warningMinSpo2: (warn['minSpo2'] as num?)?.toInt() ?? 91,
      criticalMinHr: (crit['minHr'] as num?)?.toInt() ?? 45,
      criticalMaxHr: (crit['maxHr'] as num?)?.toInt() ?? 130,
      criticalMinSpo2: (crit['minSpo2'] as num?)?.toInt() ?? 90,
    );
  }

  static List<String> _stringList(dynamic raw) {
    if (raw is! List) return const <String>[];
    return raw
        .map((dynamic e) => e?.toString().trim() ?? '')
        .where((String s) => s.isNotEmpty)
        .toList(growable: false);
  }
}

/// Lưu và khôi phục phiên đăng nhập, cấu hình động và hàng đợi SQLite offline qua Android Native.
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
      await _channel.invokeMethod<void>('cancelSchedule');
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
            ((raw['intervalSeconds'] as num?)?.toInt() ?? 1800).clamp(10, 86400);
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
          'intervalSeconds': config.intervalSeconds.clamp(10, 86400),
        },
      );
    } catch (_) {}
  }

  Future<void> saveMonitoringConfig(
    WatchMonitoringConfig config, {
    String? smartwatchId,
  }) async {
    try {
      await _channel.invokeMethod<void>(
        'saveMonitoringConfig',
        <String, dynamic>{
          'configJson': jsonEncode(config.toJson()),
          'smartwatchId': smartwatchId ?? '',
        },
      );
    } catch (_) {}
  }

  Future<(WatchMonitoringConfig, String?)> loadMonitoringConfig() async {
    try {
      final Object? raw =
          await _channel.invokeMethod<Object?>('loadMonitoringConfig');
      if (raw is Map<Object?, Object?>) {
        final String jsonStr = (raw['configJson'] as String?)?.trim() ?? '';
        final String watchId = (raw['smartwatchId'] as String?)?.trim() ?? '';
        if (jsonStr.isNotEmpty) {
          final dynamic decoded = jsonDecode(jsonStr);
          if (decoded is Map<String, dynamic>) {
            return (
              WatchMonitoringConfig.fromJson(decoded),
              watchId.isEmpty ? null : watchId,
            );
          }
        }
        return (const WatchMonitoringConfig(), watchId.isEmpty ? null : watchId);
      }
    } catch (_) {}
    return (const WatchMonitoringConfig(), null);
  }

  Future<void> enqueueVitalSample({
    required String clientSampleId,
    required String smartwatchId,
    required int heartRate,
    required int spo2,
    required int batteryPercent,
    required String measuredAt,
    required String severity,
    required bool isRecheck,
  }) async {
    try {
      await _channel.invokeMethod<void>(
        'enqueueVitalSample',
        <String, dynamic>{
          'clientSampleId': clientSampleId,
          'smartwatchId': smartwatchId,
          'heartRate': heartRate,
          'spo2': spo2,
          'batteryPercent': batteryPercent,
          'measuredAt': measuredAt,
          'severity': severity,
          'isRecheck': isRecheck,
        },
      );
    } catch (_) {}
  }

  Future<List<Map<String, dynamic>>> listPendingVitals() async {
    try {
      final Object? raw =
          await _channel.invokeMethod<Object?>('listPendingVitals');
      if (raw is List) {
        return raw
            .whereType<Map<Object?, Object?>>()
            .map((Map<Object?, Object?> m) => m.map(
                (Object? k, Object? v) => MapEntry(k.toString(), v)))
            .toList(growable: false);
      }
    } catch (_) {}
    return const <Map<String, dynamic>>[];
  }

  Future<void> markVitalsSynced(List<String> clientSampleIds) async {
    if (clientSampleIds.isEmpty) return;
    try {
      await _channel.invokeMethod<void>(
        'markVitalsSynced',
        <String, dynamic>{'clientSampleIds': clientSampleIds},
      );
    } catch (_) {}
  }

  Future<void> enqueueSosEvent({
    required String clientEventId,
    required String elderId,
    required String triggerSource,
    required String description,
    required String triggeredAt,
  }) async {
    try {
      await _channel.invokeMethod<void>(
        'enqueueSosEvent',
        <String, dynamic>{
          'clientEventId': clientEventId,
          'elderId': elderId,
          'triggerSource': triggerSource,
          'description': description,
          'triggeredAt': triggeredAt,
        },
      );
    } catch (_) {}
  }

  Future<List<Map<String, dynamic>>> listPendingSos() async {
    try {
      final Object? raw =
          await _channel.invokeMethod<Object?>('listPendingSos');
      if (raw is List) {
        return raw
            .whereType<Map<Object?, Object?>>()
            .map((Map<Object?, Object?> m) => m.map(
                (Object? k, Object? v) => MapEntry(k.toString(), v)))
            .toList(growable: false);
      }
    } catch (_) {}
    return const <Map<String, dynamic>>[];
  }

  Future<void> markSosSynced(String clientEventId) async {
    if (clientEventId.isEmpty) return;
    try {
      await _channel.invokeMethod<void>(
        'markSosSynced',
        <String, dynamic>{'clientEventId': clientEventId},
      );
    } catch (_) {}
  }

  Future<(int, int)> getPendingCounts() async {
    try {
      final Object? raw =
          await _channel.invokeMethod<Object?>('getPendingCounts');
      if (raw is Map<Object?, Object?>) {
        return (
          (raw['pendingVitals'] as num?)?.toInt() ?? 0,
          (raw['pendingSos'] as num?)?.toInt() ?? 0,
        );
      }
    } catch (_) {}
    return (0, 0);
  }
}
