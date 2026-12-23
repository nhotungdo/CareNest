import 'dart:async';
import 'dart:typed_data';

import 'package:flutter/material.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_app_bridge.dart';
import 'package:carenest_watch/watch_audio_bridge.dart';
import 'package:carenest_watch/watch_emergency_voice_intent.dart';
import 'package:carenest_watch/watch_login_screen.dart';
import 'package:carenest_watch/watch_sensor_bridge.dart';
import 'package:carenest_watch/watch_server_config_dialog.dart';
import 'package:carenest_watch/watch_session_store.dart';

/// Màn hình chính của thiết bị Smartwatch độc lập (Wear OS Round / UC-22).
class WatchHomeScreen extends StatefulWidget {
  const WatchHomeScreen({
    super.key,
    this.apiClient,
    this.audioBridge,
    this.sensorBridge,
    this.appBridge,
    this.sessionStore,
  });

  final WatchApiClient? apiClient;
  final WatchAudioBridge? audioBridge;
  final WatchSensorBridge? sensorBridge;
  final WatchAppBridge? appBridge;
  final WatchSessionStore? sessionStore;

  @override
  State<WatchHomeScreen> createState() => _WatchHomeScreenState();
}

class _WatchHomeScreenState extends State<WatchHomeScreen>
    with WidgetsBindingObserver {
  static const List<int> _autoMeasureIntervalsSec = <int>[10, 15, 20, 30];

  late final WatchApiClient _api;
  late final WatchAudioBridge _audio;
  late final WatchSensorBridge _sensors;
  late final WatchAppBridge _appBridge;
  late final WatchSessionStore _sessionStore;
  final PageController _pageController = PageController();

  int _pageIndex = 0;
  String? _sessionId;
  bool _connected = false;
  bool _bootstrapped = false;
  bool _isRefreshingBootstrap = false;
  bool _isHoldingHeart = false;
  bool _isListening = false;
  bool _isBusy = false;
  Future<Uint8List?>? _holdRecordFuture;
  bool _holdCancelled = false;
  bool _isMeasuringVitals = false;
  bool _sosTriggered = false;
  bool _didInitialWearMeasure = false;
  bool _hasHeartRateSensor = false;
  bool _autoMeasureEnabled = true;
  int _autoMeasureIntervalSec = 15;
  int _batteryPercent = 100;
  String _vitalStatus = 'Đang kết nối cảm biến...';
  WatchMonitoringConfig _monitoringConfig = const WatchMonitoringConfig();
  int _pendingVitalOutboxCount = 0;
  int _pendingSosOutboxCount = 0;
  Timer? _yellowRecheckTimer;
  Timer? _redContrastTimer;
  Timer? _reminderTimer;
  Timer? _careNoticeTimer;
  Timer? _emergencyVoiceTimer;
  Timer? _autoVitalsTimer;
  bool _isPollingCareNotices = false;
  Map<String, dynamic>? _activeReminder;
  final Set<String> _deliveredReminderIds = <String>{};
  final Set<String> _spokenCareNoticeIds = <String>{};

  // Đồng bộ phạm vi Tùng (UC-17 & UC-23): ưu tiên âm thanh Mức 1 (ngắt AI/Reminder khi Staff xác minh hoặc nói trực tiếp).
  bool _isEmergencyVoiceActive = false;
  String _emergencyVoiceTitle = '';
  String _emergencyVoiceText = '';
  final Set<String> _handledVerifyKeys = <String>{};
  final Set<String> _playedStaffVoiceMsgIds = <String>{};
  bool _emergencyVoiceBaselineSynced = false;
  String? _activeStaffVoiceSessionId;
  String? _activeVerifyAlertId;
  bool _verifyAnsweredByTap = false;

  String _pronoun = 'Con';
  String _honorific = 'Bác';
  double _speechRate = 0.90;
  int _volumeLevel = 90;

  String _statusText = 'Chạm hoặc giữ ♥ để nói';
  String _lastElderText = '';
  String _lastAiReply = '';
  String _heartRate = '--';
  String _spo2 = '--';

  /// Suy luận danh xưng dự phòng khi chưa tải được bootstrap từ backend.
  String _fallbackHonorificFromName(String fullName) {
    final String lower = fullName.trim().toLowerCase();
    if (lower.startsWith('bà ') || lower.contains(' thị ')) {
      return 'Mẹ';
    }
    if (lower.startsWith('ông ') || lower.contains(' văn ')) {
      return 'Bố';
    }
    return 'Bác';
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _api = widget.apiClient ?? WatchApiClient();
    _audio = widget.audioBridge ?? const WatchAudioBridge();
    _honorific = _fallbackHonorificFromName(_api.elderName);
    _sensors = widget.sensorBridge ?? WatchSensorBridge();
    _appBridge = widget.appBridge ?? const WatchAppBridge();
    _sessionStore = widget.sessionStore ?? const WatchSessionStore();
    // Không giữ màn hình sáng 24/7 để tiết kiệm pin; lịch AlarmManager Native vẫn đo khi màn hình tắt.
    unawaited(_appBridge.setKeepScreenOn(false));
    unawaited(_loadCachedMonitoringConfig());
    unawaited(_loadAutoMeasureConfig());
    _bootstrapWatch();
    _reminderTimer = Timer.periodic(
      const Duration(seconds: 15),
      (_) => unawaited(_pollDueReminders()),
    );
    _careNoticeTimer = Timer.periodic(
      const Duration(seconds: 5),
      (_) => unawaited(_pollCareRequestRejections()),
    );
    _emergencyVoiceTimer = Timer.periodic(
      const Duration(seconds: 3),
      (_) => unawaited(_pollEmergencyVoice()),
    );
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed && mounted) {
      unawaited(_flushOutboxesAndRefreshCounts());
      unawaited(_pollEmergencyVoice());
      unawaited(_pollCareRequestRejections());
      unawaited(_pollDueReminders());
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _yellowRecheckTimer?.cancel();
    _redContrastTimer?.cancel();
    _reminderTimer?.cancel();
    _careNoticeTimer?.cancel();
    _emergencyVoiceTimer?.cancel();
    _autoVitalsTimer?.cancel();
    final String? sid = _sessionId;
    if (sid != null && sid.isNotEmpty) {
      unawaited(_api.endWatchSession(sid).catchError((_) {}));
    }
    unawaited(_sensors.stopMeasurement());
    unawaited(_audio.stopAudio());
    _pageController.dispose();
    super.dispose();
  }

  String _idleStatusText() {
    return (_activeStaffVoiceSessionId != null &&
            _activeStaffVoiceSessionId!.isNotEmpty)
        ? 'Đang nối Staff · Chạm ♥ để nói với Staff'
        : 'Chạm hoặc giữ ♥ để nói';
  }

  void _restoreIdleStatusIfDisconnected() {
    if (!_isBusy &&
        !_isListening &&
        (_statusText == 'Chưa kết nối Backend' ||
            _statusText == 'Đang chờ kết nối Backend...')) {
      _statusText = _idleStatusText();
    }
  }

  void _applyCompanionSettings(Map<String, dynamic> settings) {
    final String fallbackHonorific = _fallbackHonorificFromName(_api.elderName);
    final String pronoun =
        ((settings['aiSelfPronoun'] as String?) ?? 'Con').trim();
    final String honorific =
        ((settings['elderHonorific'] as String?) ?? fallbackHonorific).trim();
    final double rate = ((settings['speechRate'] as num?) ?? 0.90).toDouble();
    final int volume = ((settings['volumeLevel'] as num?) ?? 90).round();
    setState(() {
      _connected = true;
      _bootstrapped = true;
      _pronoun = pronoun.isNotEmpty ? pronoun : 'Con';
      _honorific = honorific.isNotEmpty ? honorific : fallbackHonorific;
      _speechRate = rate.clamp(0.75, 1.2);
      _volumeLevel = volume.clamp(30, 100);
      _restoreIdleStatusIfDisconnected();
    });
  }

  void _markConnectionState(bool connected) {
    if (!mounted) return;
    if (connected) {
      final bool needsUiRestore = !_connected ||
          _statusText == 'Chưa kết nối Backend' ||
          _statusText == 'Đang chờ kết nối Backend...';
      if (needsUiRestore) {
        setState(() {
          _connected = true;
          _restoreIdleStatusIfDisconnected();
        });
      }
      if (!_bootstrapped) {
        unawaited(_retryBootstrapSilently());
      }
      return;
    }

    if (_connected || _statusText == 'Chạm hoặc giữ ♥ để nói') {
      setState(() {
        _connected = false;
        if (!_isBusy &&
            !_isListening &&
            _activeStaffVoiceSessionId == null &&
            _statusText == 'Chạm hoặc giữ ♥ để nói') {
          _statusText = 'Chưa kết nối Backend';
        }
      });
    }
  }

  Future<void> _retryBootstrapSilently() async {
    if (_isRefreshingBootstrap || !mounted) return;
    _isRefreshingBootstrap = true;
    try {
      final Map<String, dynamic> settings = await _api.getCompanionSettings();
      if (!mounted) return;
      _applyCompanionSettings(settings);
      await _refreshHospitalMonitoringConfig();
      await _flushOutboxesAndRefreshCounts();
      unawaited(_loadVitals());
    } catch (_) {
      // Sẽ thử lại ở chu kỳ polling tiếp theo khi backend ổn định.
    } finally {
      _isRefreshingBootstrap = false;
    }
  }

  Future<void> _loadCachedMonitoringConfig() async {
    final (WatchMonitoringConfig cfg, _) =
        await _sessionStore.loadMonitoringConfig();
    final (int pVitals, int pSos) = await _sessionStore.getPendingCounts();
    if (!mounted) return;
    setState(() {
      _monitoringConfig = cfg;
      _pendingVitalOutboxCount = pVitals;
      _pendingSosOutboxCount = pSos;
    });
  }

  Future<void> _refreshHospitalMonitoringConfig() async {
    try {
      final WatchMonitoringConfig cfg = await _api.fetchMonitoringConfig();
      final String? watchId = await _api.resolveSmartwatchId();
      await _sessionStore.saveMonitoringConfig(cfg, smartwatchId: watchId);
      if (!mounted) return;
      setState(() {
        _monitoringConfig = cfg;
      });
    } catch (_) {
      // Giữ cấu hình cache offline trong SharedPreferences nếu tạm mất mạng.
    }
  }

  Future<void> _flushOutboxesAndRefreshCounts() async {
    try {
      final List<Map<String, dynamic>> pendingSos =
          await _sessionStore.listPendingSos();
      for (final Map<String, dynamic> sos in pendingSos) {
        final String eventId = (sos['clientEventId'] as String?) ?? '';
        try {
          await _api.triggerVoiceSos(
            (sos['description'] as String?) ?? 'SOS offline từ đồng hồ',
            triggerSource: (sos['triggerSource'] as String?) ?? 'WATCH_SOS',
            clientEventId: eventId,
            triggeredAt: sos['triggeredAt'] as String?,
          );
          await _sessionStore.markSosSynced(eventId);
        } catch (_) {
          break;
        }
      }

      final List<Map<String, dynamic>> pendingVitals =
          await _sessionStore.listPendingVitals();
      if (pendingVitals.isNotEmpty) {
        final String? watchId = await _api.resolveSmartwatchId();
        if (watchId != null && watchId.isNotEmpty) {
          final List<Map<String, dynamic>> samples = pendingVitals
              .map(
                (Map<String, dynamic> r) => <String, dynamic>{
                  'clientSampleId': r['clientSampleId'],
                  'heartRate': r['heartRate'],
                  'spo2': r['spo2'],
                  'batteryPercent': r['batteryPercent'],
                  'measuredAt': r['measuredAt'],
                  'isRecheck': r['isRecheck'] == true,
                },
              )
              .toList(growable: false);
          await _api.syncVitalBatch(
            smartwatchId: watchId,
            samples: samples,
            batteryPercent: _batteryPercent,
          );
          final List<String> ids = pendingVitals
              .map((Map<String, dynamic> r) =>
                  (r['clientSampleId'] as String?) ?? '')
              .where((String s) => s.isNotEmpty)
              .toList(growable: false);
          await _sessionStore.markVitalsSynced(ids);
        }
      }
    } catch (_) {
      // Thử lại khi mạng ổn định
    } finally {
      final (int pVitals, int pSos) = await _sessionStore.getPendingCounts();
      if (mounted) {
        setState(() {
          _pendingVitalOutboxCount = pVitals;
          _pendingSosOutboxCount = pSos;
        });
      }
    }
  }

  String _isoNowLocal() {
    final DateTime now = DateTime.now();
    String two(int n) => n.toString().padLeft(2, '0');
    return '${now.year}-${two(now.month)}-${two(now.day)}T'
        '${two(now.hour)}:${two(now.minute)}:${two(now.second)}';
  }

  String _newUuidLikeId(String prefix) {
    final int us = DateTime.now().microsecondsSinceEpoch;
    return '$prefix-$us';
  }

  Future<void> _pollDueReminders() async {
    if (!mounted ||
        _isEmergencyVoiceActive ||
        _isBusy ||
        _isListening ||
        _activeReminder != null) {
      return;
    }
    try {
      final List<Map<String, dynamic>> due = await _api.getDueReminders();
      if (!mounted) return;
      _markConnectionState(true);
      for (final Map<String, dynamic> item in due) {
        final String id = (item['id'] ?? '').toString();
        final bool manual = item['triggeredManually'] == true;
        if (id.isEmpty || (!manual && _deliveredReminderIds.contains(id))) {
          continue;
        }
        _deliveredReminderIds.add(id);
        final String prompt = (item['voicePromptText'] as String?) ??
            (item['reminderTitle'] as String?) ??
            'Đến giờ uống thuốc rồi ạ.';
        final String audioB64 = (item['audioBase64'] as String?) ?? '';
        setState(() {
          _connected = true;
          _activeReminder = item;
        });
        unawaited(_api.acknowledgeReminder(id).catchError((_) {}));
        await _audio.playChime('greeting');
        if (!mounted) return;
        await _audio.speak(
          prompt,
          speechRate: _speechRate,
          volumeLevel: _volumeLevel,
          audioBase64: audioB64,
        );
        return;
      }
      await _pollCareRequestRejections();
    } catch (_) {
      _markConnectionState(false);
    }
  }

  Future<void> _pollCareRequestRejections() async {
    if (_isPollingCareNotices ||
        !mounted ||
        _isEmergencyVoiceActive ||
        _isBusy ||
        _isListening) {
      return;
    }
    if (_activeReminder != null &&
        _activeReminder!['careRequestRejectionId'] == null) {
      return;
    }
    _isPollingCareNotices = true;
    try {
      final notices = await _api.getCareRequestRejections();
      if (!mounted ||
          notices.isEmpty ||
          _isEmergencyVoiceActive ||
          _isBusy ||
          _isListening) {
        return;
      }
      if (_activeReminder != null &&
          _activeReminder!['careRequestRejectionId'] == null) {
        return;
      }

      String keyOf(Map<String, dynamic> item) =>
          '${item['id'] ?? ''}|${item['noticeType'] ?? ''}';

      Map<String, dynamic>? chosen;
      for (final item in notices) {
        if (item['noticeType'] == 'CAREGIVER_ASSIGNED' &&
            !_spokenCareNoticeIds.contains(keyOf(item))) {
          chosen = item;
          break;
        }
      }
      chosen ??= notices.cast<Map<String, dynamic>?>().firstWhere(
        (item) => item != null && !_spokenCareNoticeIds.contains(keyOf(item)),
        orElse: () => null,
      );
      final Map<String, dynamic> notice = chosen ?? notices.first;
      final String noticeId = (notice['id'] ?? '').toString();
      final String noticeType = (notice['noticeType'] ?? '').toString();
      final String spokenKey = '$noticeId|$noticeType';
      final String activeKey = _activeReminder != null
          ? "${_activeReminder!['careRequestRejectionId'] ?? ''}|${_activeReminder!['noticeType'] ?? ''}"
          : '';
      if (_activeReminder != null &&
          (activeKey == spokenKey || _spokenCareNoticeIds.contains(spokenKey))) {
        return;
      }

      final bool isStaffBusy = noticeType == 'STAFF_BUSY_REBOOK';
      final bool isBookingPaid = noticeType == 'BOOKING_PAID';
      final bool isCaregiverAssigned = noticeType == 'CAREGIVER_ASSIGNED';
      final bool hasAssistantNotice =
          isStaffBusy || isBookingPaid || isCaregiverAssigned;
      final String title = switch (noticeType) {
        'STAFF_BUSY_REBOOK' =>
          (notice['title'] as String?) ?? 'Thông báo lịch chăm sóc',
        'BOOKING_PAID' =>
          (notice['title'] as String?) ?? 'Đã thanh toán dịch vụ',
        'CAREGIVER_ASSIGNED' =>
          (notice['title'] as String?) ?? 'Đã có người chăm sóc nhận ca',
        _ => 'Gia đình đã từ chối',
      };
      final String badge = switch (noticeType) {
        'STAFF_BUSY_REBOOK' => 'TRỢ LÝ CARENEST',
        'BOOKING_PAID' => 'ĐÃ THANH TOÁN',
        'CAREGIVER_ASSIGNED' => 'ĐÃ CÓ NHÂN VIÊN',
        _ => 'YÊU CẦU CHĂM SÓC',
      };
      final String voicePrompt =
          ((notice['voicePromptText'] as String?) ?? '').trim();
      final String displayPrompt = hasAssistantNotice
          ? (voicePrompt.isNotEmpty
              ? voicePrompt
              : (notice['reason']?.toString() ?? ''))
          : "${notice['serviceName']}\nLý do: ${notice['reason']}";
      final String speakText = voicePrompt.isNotEmpty
          ? voicePrompt
          : (hasAssistantNotice
              ? displayPrompt
              : 'Gia đình đã từ chối dịch vụ ${notice['serviceName']}, lý do: ${notice['reason']}');
      final String audioB64 = (notice['audioBase64'] as String?) ?? '';

      setState(() {
        _activeReminder = {
          'careRequestRejectionId': noticeId,
          'noticeType': noticeType,
          'noticeBadge': badge,
          'reminderTitle': title,
          'voicePromptText': displayPrompt,
        };
        if (hasAssistantNotice && speakText.isNotEmpty) {
          _lastAiReply = speakText;
        }
      });

      if (noticeId.isNotEmpty && !_spokenCareNoticeIds.contains(spokenKey)) {
        _spokenCareNoticeIds.add(spokenKey);
        await _audio.playChime('greeting');
        if (!mounted) return;
        await _audio.speak(
          speakText,
          speechRate: _speechRate,
          volumeLevel: _volumeLevel,
          audioBase64: audioB64,
        );
      }
    } catch (_) {
      // Thử lại ở chu kỳ polling tiếp theo.
    } finally {
      _isPollingCareNotices = false;
    }
  }

  /// Đồng bộ Tùng (UC-17 & UC-23): Kiểm tra xác minh 1x & giọng nói trực tiếp từ Staff (Mức ưu tiên 1, không cần chạm).
  Future<void> _pollEmergencyVoice() async {
    if (!mounted || _isEmergencyVoiceActive) return;
    try {
      final Map<String, dynamic>? pending = await _api.getPendingVerification();
      if (!mounted) return;
      if (pending != null && (pending['alertId'] ?? '').toString().isNotEmpty) {
        final String alertId = pending['alertId'].toString();
        final String psId = (pending['problemSolvingId'] ?? '').toString();
        final String key = '$alertId|$psId';
        if (!_handledVerifyKeys.contains(key)) {
          _handledVerifyKeys.add(key);
          await _handleHandsFreeVerificationOnWatch(pending);
          return;
        }
      }

      final Map<String, dynamic>? session = await _api.getActiveVoiceSupport();
      if (!mounted) return;
      _markConnectionState(true);
      final List<dynamic> rawMsgs = session != null
          ? ((session['messages'] as List<dynamic>?) ?? const <dynamic>[])
          : const <dynamic>[];
      final List<Map<String, dynamic>> allMsgs =
          rawMsgs.whereType<Map<String, dynamic>>().toList();

      // Chỉ chuyển hướng nút ♥ sang Staff nếu kênh Staff mới có hoạt động trong vòng 5 phút gần nhất,
      // tránh phiên Staff cũ chưa đóng làm kẹt tính năng trò chuyện với AI trên đồng hồ.
      bool isRecentStaffChannel = false;
      if (session != null) {
        final String lastTsRaw = allMsgs.isNotEmpty
            ? (allMsgs.last['createdAt'] ?? '').toString()
            : ((session['acceptedAt'] ?? session['requestedAt'] ?? '')
                .toString());
        final DateTime? lastTs = DateTime.tryParse(lastTsRaw);
        isRecentStaffChannel = lastTs != null &&
            DateTime.now().difference(lastTs).inMinutes.abs() <= 5;
      }

      final String? openSid =
          (session != null && isRecentStaffChannel)
              ? (session['id'] ?? '').toString()
              : null;
      if (openSid != _activeStaffVoiceSessionId) {
        setState(() {
          _activeStaffVoiceSessionId =
              (openSid != null && openSid.isNotEmpty) ? openSid : null;
          if (_activeStaffVoiceSessionId != null && !_isListening && !_isBusy) {
            _statusText = 'Đang nối Staff · Chạm ♥ để nói với Staff';
          } else if (_activeStaffVoiceSessionId == null &&
              _statusText.contains('Staff')) {
            _statusText = 'Chạm hoặc giữ ♥ để nói';
          }
        });
      }
      if (session == null) {
        _emergencyVoiceBaselineSynced = true;
        return;
      }
      final List<Map<String, dynamic>> staffMsgs = allMsgs
          .where((Map<String, dynamic> m) => m['senderRole'] == 'STAFF')
          .toList();

      // Lần đồng bộ đầu tiên khi vừa mở app: bỏ qua các tin nhắn Staff cũ từ trước để không tự bật overlay.
      if (!_emergencyVoiceBaselineSynced) {
        _emergencyVoiceBaselineSynced = true;
        final DateTime now = DateTime.now();
        for (int i = 0; i < staffMsgs.length; i++) {
          final Map<String, dynamic> m = staffMsgs[i];
          final String id = (m['id'] ?? '').toString();
          if (id.isEmpty) continue;
          final bool isLast = i == staffMsgs.length - 1;
          final DateTime? createdAt =
              DateTime.tryParse((m['createdAt'] ?? '').toString());
          final bool isJustSent = createdAt != null &&
              now.difference(createdAt).inSeconds.abs() <= 15;
          if (!isLast || !isJustSent) {
            _playedStaffVoiceMsgIds.add(id);
          }
        }
      }

      if (staffMsgs.isEmpty) return;
      final Map<String, dynamic> latest = staffMsgs.last;
      final String msgId = (latest['id'] ?? '').toString();
      if (msgId.isEmpty || _playedStaffVoiceMsgIds.contains(msgId)) return;
      _playedStaffVoiceMsgIds.add(msgId);
      await _handleHandsFreeStaffVoiceOnWatch(session, latest);
    } catch (_) {
      _markConnectionState(false);
    }
  }

  bool _isSpeechSentinel(String s) {
    final String v = s.trim();
    return v.isEmpty ||
        v == 'UNAVAILABLE' ||
        v == 'PERMISSION_REQUESTED' ||
        v == 'PERMISSION_DENIED' ||
        v == 'MIC_ERROR' ||
        v == 'NETWORK_ERROR' ||
        v == 'NO_SPEECH';
  }

  /// Nghe giọng nói qua SpeechRecognizer; nếu thiết bị không có RecognitionService
  /// thì ghi âm WAV trực tiếp từ micro đồng hồ và chuyển văn bản qua Backend.
  Future<String> _listenTextWithAudioFallback() async {
    final String direct = (await _audio
            .startListening()
            .timeout(const Duration(seconds: 12), onTimeout: () => ''))
        .trim();
    if (direct != 'UNAVAILABLE') {
      return direct;
    }
    final Uint8List? wavBytes = await _audio.recordAudioWav();
    if (wavBytes == null) {
      return 'UNAVAILABLE';
    }
    if (wavBytes.isEmpty) {
      return 'NO_SPEECH';
    }
    try {
      final String transcript = await _api.transcribeWatchAudio(wavBytes);
      return transcript.isEmpty ? 'NO_SPEECH' : transcript;
    } catch (_) {
      return 'NETWORK_ERROR';
    }
  }

  Future<void> _tapVerificationOutcome(String outcome) async {
    final String? alertId = _activeVerifyAlertId;
    if (alertId == null || alertId.isEmpty) return;
    _verifyAnsweredByTap = true;
    await _audio.stopListening();
    await _audio.stopAudio();
    try {
      await _api.replyVoiceVerification(
        alertId: alertId,
        outcome: outcome,
        replyText: outcome == 'SAFE'
            ? 'Người cao tuổi bấm TÔI ỔN trên đồng hồ.'
            : 'Người cao tuổi bấm CẦN GIÚP trên đồng hồ!',
      );
      await _audio.speak(
        outcome == 'SAFE'
            ? 'Đã báo nhân viên trực là bác đang ổn.'
            : 'Đã báo khẩn cấp, nhân viên trực sẽ hỗ trợ bác ngay!',
        speechRate: _speechRate,
        volumeLevel: 100,
      );
    } catch (_) {
    } finally {
      if (mounted) {
        setState(() {
          _activeVerifyAlertId = null;
          _isEmergencyVoiceActive = false;
        });
      }
    }
  }

  Future<void> _handleHandsFreeVerificationOnWatch(
    Map<String, dynamic> pending,
  ) async {
    final String alertId = pending['alertId'].toString();
    final List<String> questions = ((pending['questions'] as List<dynamic>?) ??
            const <dynamic>[])
        .map((dynamic e) => e.toString().trim())
        .where((String q) => q.isNotEmpty)
        .toList();
    final String spoken = questions.isNotEmpty
        ? questions.join('. ')
        : 'Bác có đang ổn không? Hãy nói Tôi ổn hoặc Cần giúp.';

    await _audio.stopAudio();
    await _audio.stopListening();
    if (!mounted) return;
    _verifyAnsweredByTap = false;
    setState(() {
      _isEmergencyVoiceActive = true;
      _activeVerifyAlertId = alertId;
      _activeReminder = null;
      _emergencyVoiceTitle = 'Staff xác minh 1 lần';
      _emergencyVoiceText = spoken;
    });

    try {
      await _audio.playChime('sos');
      await Future<void>.delayed(const Duration(milliseconds: 500));
      if (!mounted || _verifyAnsweredByTap) return;
      await _audio.speak(
        spoken,
        speechRate: _speechRate,
        volumeLevel: 100,
      );
      if (!mounted || _verifyAnsweredByTap) return;
      setState(() {
        _emergencyVoiceTitle = 'Mời bác trả lời...';
        _emergencyVoiceText = 'Nói "Tôi ổn" hoặc "Cần giúp"';
      });
      await _audio.playChime('listen');
      await Future<void>.delayed(const Duration(milliseconds: 220));
      if (!mounted || _verifyAnsweredByTap) return;
      final String reply = await _listenTextWithAudioFallback();
      if (!mounted || _verifyAnsweredByTap) return;

      if (_isSpeechSentinel(reply)) {
        await _api.replyVoiceVerification(
          alertId: alertId,
          outcome: 'NO_REPLY',
          replyText: 'Người cao tuổi không phản hồi qua giọng nói trên đồng hồ.',
        );
      } else {
        final EmergencyVerifyIntent intent =
            WatchEmergencyVoiceIntent.classifyVerificationReply(reply);
        final String outcome =
            intent == EmergencyVerifyIntent.safe ? 'SAFE' : 'NEED_HELP';
        await _api.replyVoiceVerification(
          alertId: alertId,
          outcome: outcome,
          replyText: reply,
        );
        await _audio.speak(
          outcome == 'SAFE'
              ? 'Đã báo nhân viên trực là bác đang ổn.'
              : 'Đã báo khẩn cấp, nhân viên trực sẽ nói chuyện với bác ngay!',
          speechRate: _speechRate,
          volumeLevel: 100,
        );
      }
    } catch (_) {
      // Đảm bảo luôn nhả cờ ưu tiên kể cả khi mất mạng
    } finally {
      if (mounted) {
        setState(() {
          _activeVerifyAlertId = null;
          _isEmergencyVoiceActive = false;
        });
      }
    }
  }

  Future<void> _handleHandsFreeStaffVoiceOnWatch(
    Map<String, dynamic> session,
    Map<String, dynamic> latestMsg,
  ) async {
    final String sessionId = (session['id'] ?? '').toString();
    final String msgText = (latestMsg['messageText'] ?? '').toString().trim();
    if (msgText.isEmpty) return;

    await _audio.stopAudio();
    await _audio.stopListening();
    if (!mounted) return;
    setState(() {
      _isEmergencyVoiceActive = true;
      _activeReminder = null;
      _emergencyVoiceTitle = 'Staff đang nói...';
      _emergencyVoiceText = msgText;
    });

    try {
      // Backend lưu text-only trong MySQL → đồng hồ phát trực tiếp 1 giọng hệ thống TTS tiếng Việt.
      await _audio.speak(
        msgText,
        speechRate: _speechRate,
        volumeLevel: 100,
      );
      if (!mounted) return;
      setState(() {
        _emergencyVoiceTitle = 'Mời bác nói lại với Staff...';
        _emergencyVoiceText = 'Nói tự nhiên, đồng hồ sẽ tự gửi';
      });
      await _audio.playChime('listen');
      await Future<void>.delayed(const Duration(milliseconds: 220));
      final String elderReply = await _listenTextWithAudioFallback();
      if (!mounted) return;
      if (!_isSpeechSentinel(elderReply) && sessionId.isNotEmpty) {
        await _api.sendVoiceSupportMessage(
          sessionId: sessionId,
          messageText: elderReply,
        );
        if (WatchEmergencyVoiceIntent.isEndVoiceSupportPhrase(elderReply)) {
          await _api.endVoiceSupport(
            sessionId: sessionId,
            summaryNote: 'Người cao tuổi nói kết thúc: "$elderReply"',
          );
        }
      }
    } catch (_) {
      // Nhả cờ ưu tiên khi xong
    } finally {
      if (mounted) {
        setState(() => _isEmergencyVoiceActive = false);
      }
    }
  }

  Future<void> _bootstrapWatch() async {
    try {
      final Map<String, dynamic> settings = await _api.getCompanionSettings();
      if (!mounted) return;
      _applyCompanionSettings(settings);
      unawaited(
        _refreshHospitalMonitoringConfig().then((_) {
          if (mounted) {
            return _flushOutboxesAndRefreshCounts();
          }
          return Future<void>.value();
        }),
      );
    } catch (_) {
      _markConnectionState(false);
    }

    unawaited(_loadVitals());

    if (!mounted) return;
    final String greeting =
        '$_pronoun chào $_honorific, hôm nay $_honorific thấy trong người thế nào ạ?';
    setState(() {
      if (_lastAiReply.isEmpty) {
        _lastAiReply = greeting;
      }
    });
    await _audio.speak(
      greeting,
      speechRate: _speechRate,
      volumeLevel: _volumeLevel,
    );
    if (!mounted) return;
    unawaited(_pollCareRequestRejections().catchError((_) {}));
  }

  int _parseSpo2Baseline() {
    final String digits = _spo2.replaceAll(RegExp(r'[^0-9]'), '');
    final int? parsed = int.tryParse(digits);
    if (parsed != null && parsed >= 70 && parsed <= 100) {
      return parsed;
    }
    return 97;
  }

  String _formatSensorError(String? errorCode) {
    switch (errorCode) {
      case 'PERMISSION_DENIED':
        return 'Cần cấp quyền cảm biến cơ thể';
      case 'NO_CONTACT':
        return 'Đeo sát đồng hồ lên cổ tay';
      case 'NO_HEALTH_SENSOR':
      case 'SENSOR_MANAGER_UNAVAILABLE':
      case 'UNSUPPORTED_PLATFORM':
        return 'Không có cảm biến nhịp tim';
      case 'SENSOR_TIMEOUT':
        return 'Chưa bắt được mạch, giữ yên tay';
      default:
        return 'Không đọc được cảm biến';
    }
  }

  Future<void> _measureAndSyncFromWatch({
    required bool userInitiated,
    bool simulateAbnormal = false,
    bool isYellowRecheck = false,
    bool isRedContrast = false,
  }) async {
    if (_isMeasuringVitals) return;

    if (!userInitiated && !simulateAbnormal && _didInitialWearMeasure) {
      final WatchSensorCapabilities? caps = await _sensors.getCapabilities();
      if (!mounted) return;
      if (caps == null || !caps.hasHeartRateSensor || !caps.bodySensorsGranted) {
        return;
      }
    }

    setState(() {
      _isMeasuringVitals = true;
      _vitalStatus = simulateAbnormal
          ? 'Đang gửi ngưỡng cảnh báo...'
          : (isYellowRecheck
                ? 'Đang đo xác minh lại...'
                : 'Đang đo chuẩn Watch 4...');
    });

    int? measuredHr;
    int measuredSpo2 = _parseSpo2Baseline();
    int batteryPct = _batteryPercent;
    bool spo2FromSensor = false;
    bool isMoving = false;

    if (simulateAbnormal) {
      await Future<void>.delayed(const Duration(milliseconds: 350));
      if (!mounted) return;
      measuredHr = 136;
      measuredSpo2 = 86;
      spo2FromSensor = true;
    } else {
      final WatchSensorReading reading = await _sensors.measureVitals(
        timeout: const Duration(seconds: 15),
      );
      if (!mounted) return;
      batteryPct = reading.batteryPercent;
      isMoving = reading.isMoving;
      if (!reading.hasHeartRate) {
        final String errMsg = _formatSensorError(reading.error);
        setState(() {
          _batteryPercent = batteryPct;
          _vitalStatus = errMsg;
          if (userInitiated) {
            _statusText = errMsg;
          }
          _isMeasuringVitals = false;
        });
        return;
      }
      measuredHr = reading.heartRate;
      if (reading.hasSpo2) {
        measuredSpo2 = reading.spo2!;
        spo2FromSensor = true;
      }
    }

    final String tier = _monitoringConfig.classifyTier(measuredHr!, measuredSpo2);
    final String measuredAtIso = _isoNowLocal();
    final String sampleId = _newUuidLikeId('vs');
    final String? watchId = await _api.resolveSmartwatchId().catchError((_) => null);

    bool violated = false;
    bool synced = false;
    String statusSummary = '';

    if (tier == 'RED' || isRedContrast || simulateAbnormal) {
      // Mức ĐỎ: gửi ngay, đồng thời đo lại để bác sĩ đối chiếu
      try {
        final Map<String, dynamic>? syncRes = await _api.syncVitalRecord(
          heartRate: measuredHr,
          spo2: measuredSpo2,
          batteryPercent: batteryPct,
          measuredAt: measuredAtIso,
          clientSampleId: sampleId,
          isRecheck: isRedContrast,
        );
        synced = true;
        violated = (syncRes?['violated'] as bool?) ??
            (syncRes?['isViolated'] as bool?) ??
            true;
        statusSummary = isRedContrast
            ? 'Đã gửi mẫu đối chiếu · Pin $batteryPct%'
            : 'MỨC ĐỎ! Đã báo ${_monitoringConfig.shortLabel}';
      } catch (_) {
        if (watchId != null && watchId.isNotEmpty) {
          await _sessionStore.enqueueVitalSample(
            clientSampleId: sampleId,
            smartwatchId: watchId,
            heartRate: measuredHr,
            spo2: measuredSpo2,
            batteryPercent: batteryPct,
            measuredAt: measuredAtIso,
            severity: 'RED',
            isRecheck: isRedContrast,
          );
        }
        statusSummary = 'MỨC ĐỎ (Mất mạng · Đã lưu chờ gửi)';
      }
      if (tier == 'RED' && !isRedContrast && !simulateAbnormal) {
        _redContrastTimer?.cancel();
        _redContrastTimer = Timer(const Duration(seconds: 6), () {
          if (mounted) {
            unawaited(
              _measureAndSyncFromWatch(
                userInitiated: false,
                isRedContrast: true,
              ),
            );
          }
        });
      }
    } else if (tier == 'YELLOW' && !isYellowRecheck) {
      // Mức VÀNG lần đầu: hẹn đo lại sau recheckDelaySec (vd 20s) để loại nhiễu
      if (watchId != null && watchId.isNotEmpty) {
        await _sessionStore.enqueueVitalSample(
          clientSampleId: sampleId,
          smartwatchId: watchId,
          heartRate: measuredHr,
          spo2: measuredSpo2,
          batteryPercent: batteryPct,
          measuredAt: measuredAtIso,
          severity: 'GREEN',
          isRecheck: false,
        );
      }
      _yellowRecheckTimer?.cancel();
      final int delaySec = _monitoringConfig.recheckDelaySec;
      _yellowRecheckTimer = Timer(Duration(seconds: delaySec), () {
        if (mounted) {
          unawaited(
            _measureAndSyncFromWatch(
              userInitiated: false,
              isYellowRecheck: true,
            ),
          );
        }
      });
      statusSummary = isMoving
          ? 'Tay cử động · Xác minh sau ${delaySec}s'
          : 'Dao động nhẹ · Xác minh sau ${delaySec}s';
    } else if (isYellowRecheck) {
      if (tier == 'GREEN') {
        // Hết bất thường: chỉ lưu hàng đợi lô, không báo động
        if (watchId != null && watchId.isNotEmpty) {
          await _sessionStore.enqueueVitalSample(
            clientSampleId: sampleId,
            smartwatchId: watchId,
            heartRate: measuredHr,
            spo2: measuredSpo2,
            batteryPercent: batteryPct,
            measuredAt: measuredAtIso,
            severity: 'GREEN',
            isRecheck: true,
          );
        }
        statusSummary = 'Đã ổn định ($measuredHr bpm) · Lưu lô';
      } else {
        // Vẫn Vàng: đẩy ngay để Backend đếm 3 lần liên tiếp
        try {
          await _api.syncVitalRecord(
            heartRate: measuredHr,
            spo2: measuredSpo2,
            batteryPercent: batteryPct,
            measuredAt: measuredAtIso,
            clientSampleId: sampleId,
            isRecheck: true,
          );
          synced = true;
          violated = true;
          statusSummary = 'Xác nhận dao động · Đã gửi theo dõi';
        } catch (_) {
          if (watchId != null && watchId.isNotEmpty) {
            await _sessionStore.enqueueVitalSample(
              clientSampleId: sampleId,
              smartwatchId: watchId,
              heartRate: measuredHr,
              spo2: measuredSpo2,
              batteryPercent: batteryPct,
              measuredAt: measuredAtIso,
              severity: tier,
              isRecheck: true,
            );
          }
          statusSummary = 'Mất mạng · Đã lưu chờ gửi';
        }
      }
    } else {
      // Mức XANH: lưu hàng đợi SQLite và gửi theo lô
      if (watchId != null && watchId.isNotEmpty) {
        await _sessionStore.enqueueVitalSample(
          clientSampleId: sampleId,
          smartwatchId: watchId,
          heartRate: measuredHr,
          spo2: measuredSpo2,
          batteryPercent: batteryPct,
          measuredAt: measuredAtIso,
          severity: 'GREEN',
          isRecheck: false,
        );
      }
      final (int pendingCount, _) = await _sessionStore.getPendingCounts();
      if (userInitiated || pendingCount >= 3) {
        await _flushOutboxesAndRefreshCounts();
        synced = true;
      }
      statusSummary = isMoving
          ? 'Tay cử động · $measuredHr bpm (Pin $batteryPct%)'
          : '${_monitoringConfig.scheduleSummaryLabel()} · Pin $batteryPct%';
    }

    final (int pVitals, int pSos) = await _sessionStore.getPendingCounts();
    if (!mounted) return;
    final String spo2Label = spo2FromSensor ? '$measuredSpo2%' : '$measuredSpo2%*';
    setState(() {
      _connected = synced || _connected;
      _batteryPercent = batteryPct;
      _heartRate = '$measuredHr';
      _spo2 = spo2Label;
      _pendingVitalOutboxCount = pVitals;
      _pendingSosOutboxCount = pSos;
      _vitalStatus = statusSummary;
      if (violated && tier == 'RED') {
        _statusText = 'MỨC ĐỎ! Đã báo ${_monitoringConfig.shortLabel}';
      } else if (userInitiated) {
        _statusText = 'Đã đo $measuredHr bpm · Pin $batteryPct%';
      }
      _isMeasuringVitals = false;
    });
  }

  int _normalizeAutoInterval(int raw) {
    int closest = _autoMeasureIntervalsSec.first;
    int bestDist = (raw - closest).abs();
    for (final int option in _autoMeasureIntervalsSec) {
      final int dist = (raw - option).abs();
      if (dist < bestDist) {
        closest = option;
        bestDist = dist;
      }
    }
    return closest;
  }

  Future<void> _loadAutoMeasureConfig() async {
    final WatchAutoVitalsConfig config =
        await _sessionStore.loadAutoVitalsConfig();
    if (!mounted) return;
    setState(() {
      _autoMeasureEnabled = config.enabled;
      _autoMeasureIntervalSec = _normalizeAutoInterval(config.intervalSeconds);
    });
    _restartAutoVitalsTimer();
  }

  void _restartAutoVitalsTimer() {
    _autoVitalsTimer?.cancel();
    _autoVitalsTimer = null;
    if (!_autoMeasureEnabled || !_hasHeartRateSensor) {
      return;
    }
    final int intervalSec = _monitoringConfig.measureMode == 'INTERVAL'
        ? (_monitoringConfig.intervalMinutes * 60).clamp(60, 86400)
        : 1800;
    _autoVitalsTimer = Timer.periodic(
      Duration(seconds: intervalSec),
      (_) => unawaited(_measureAndSyncFromWatch(userInitiated: false)),
    );
  }

  Future<void> _loadVitals({
    bool manualRemeasure = false,
    bool simulateAbnormal = false,
  }) async {
    if (manualRemeasure) {
      _didInitialWearMeasure = true;
      await _measureAndSyncFromWatch(
        userInitiated: true,
        simulateAbnormal: simulateAbnormal,
      );
      return;
    }

    WatchSensorCapabilities? caps;
    try {
      caps = await _sensors.getCapabilities();
    } catch (_) {}
    if (!mounted) return;
    if (caps != null) {
      setState(() {
        _batteryPercent = caps!.batteryPercent;
        _hasHeartRateSensor = caps.hasHeartRateSensor;
      });
    }

    try {
      final Map<String, dynamic>? latest = await _api.getLatestVitalRecord();
      if (!mounted) return;
      if (latest != null && latest['heartRate'] != null) {
        final String rawSpo2 =
            latest['spo2']?.toString().replaceAll('%', '') ?? '97';
        setState(() {
          _connected = true;
          _heartRate = '${latest['heartRate']}';
          _spo2 = '$rawSpo2%';
          if (!_isMeasuringVitals) {
            _vitalStatus = caps?.hasHeartRateSensor == true
                ? (_autoMeasureEnabled
                      ? 'Tự đo ${_autoMeasureIntervalSec}s · Pin $_batteryPercent%'
                      : 'Đang theo dõi · Pin $_batteryPercent%')
                : 'Dữ liệu gần nhất · Pin $_batteryPercent%';
          }
        });
      } else if (caps?.hasHeartRateSensor != true) {
        setState(() {
          _vitalStatus = 'Chưa có cảm biến HR trên thiết bị';
        });
      }
    } catch (_) {
      if (!mounted) return;
      if (caps?.hasHeartRateSensor == true && !_isMeasuringVitals) {
        setState(
          () => _vitalStatus = _autoMeasureEnabled
              ? 'Tự đo ${_autoMeasureIntervalSec}s · Pin $_batteryPercent%'
              : 'Đang theo dõi · Pin $_batteryPercent%',
        );
      }
    }

    if (caps?.hasHeartRateSensor == true) {
      _restartAutoVitalsTimer();
      if (!_didInitialWearMeasure && caps!.bodySensorsGranted) {
        _didInitialWearMeasure = true;
        unawaited(_measureAndSyncFromWatch(userInitiated: false));
      }
    }
  }

  Future<void> _ensureSession() async {
    if (_sessionId != null && _sessionId!.isNotEmpty) return;
    final String sid = await _api.startWatchSession();
    if (sid.isEmpty) {
      throw const WatchApiException(message: 'Không mở được phiên đồng hồ');
    }
    _sessionId = sid;
  }

  void _onHeartHoldStart() {
    if (_isBusy || _isListening || _isHoldingHeart) return;
    _holdCancelled = false;
    setState(() {
      _isHoldingHeart = true;
      _statusText = 'Đang giữ ♥... Nói rồi thả';
    });
    unawaited(_audio.playChime('listen'));
    unawaited(_ensureSession().catchError((_) {}));
    _holdRecordFuture = _audio.recordAudioWav(holdToTalk: true);
  }

  void _onHeartHoldCancel() {
    if (!_isHoldingHeart) return;
    _holdCancelled = true;
    _holdRecordFuture = null;
    setState(() {
      _isHoldingHeart = false;
      _statusText = _idleStatusText();
    });
    unawaited(_audio.stopListening());
  }

  Future<void> _onHeartHoldEnd() async {
    if (!_isHoldingHeart) return;
    final Future<Uint8List?>? pendingRecord = _holdRecordFuture;
    _holdRecordFuture = null;
    setState(() {
      _isHoldingHeart = false;
      _isListening = true;
      _statusText = 'Đang xử lý giọng nói...';
    });
    await _audio.stopListening();
    final Uint8List? recordedWav =
        pendingRecord == null ? null : await pendingRecord;
    if (!mounted) return;
    setState(() => _isListening = false);

    if (_holdCancelled) {
      setState(() => _statusText = _idleStatusText());
      return;
    }

    if (recordedWav == null) {
      await _onHeartInteract(fromHold: true);
      return;
    }

    if (recordedWav.isEmpty) {
      setState(() => _statusText = 'Chưa nghe rõ, giữ ♥ nói lại');
      return;
    }

    await _handleRecordedWav(recordedWav);
  }

  Future<void> _handleRecordedWav(Uint8List recordedWav) async {
    if (_activeStaffVoiceSessionId != null &&
        _activeStaffVoiceSessionId!.isNotEmpty) {
      setState(() {
        _isBusy = true;
        _statusText = 'Đang gửi tới Staff...';
      });
      try {
        final String transcript =
            await _api.transcribeWatchAudio(recordedWav);
        if (!mounted) return;
        if (transcript.isEmpty) {
          setState(() => _statusText = 'Chưa nghe rõ, chạm ♥ nói lại');
          return;
        }
        setState(() => _lastElderText = transcript);
        await _api.sendVoiceSupportMessage(
          sessionId: _activeStaffVoiceSessionId!,
          messageText: transcript,
        );
        if (mounted) {
          setState(() => _statusText = 'Đã gửi Staff: "$transcript"');
        }
      } catch (_) {
        if (mounted) {
          setState(() => _statusText = 'Lỗi gửi tới Staff, thử lại');
        }
      } finally {
        if (mounted) setState(() => _isBusy = false);
      }
      return;
    }
    await _sendAudioQuestion(recordedWav);
  }

  Future<void> _onHeartInteract({bool fromHold = false}) async {
    if (_isBusy) return;
    if (_isListening) {
      await _audio.stopListening();
      return;
    }
    setState(() {
      _isHoldingHeart = false;
      _isListening = true;
      _statusText = 'Đang nghe bạn nói...';
    });
    if (!fromHold) {
      await _audio.playChime('listen');
      await Future<void>.delayed(const Duration(milliseconds: 220));
      if (!mounted) return;
    }

    String spoken = await _audio.startListening();
    Uint8List? recordedWav;
    if (spoken == 'UNAVAILABLE') {
      recordedWav = await _audio.recordAudioWav();
    }
    if (!mounted) return;
    setState(() => _isListening = false);

    if (spoken == 'UNAVAILABLE' && recordedWav != null) {
      if (recordedWav.isEmpty) {
        setState(() => _statusText = 'Chưa nghe rõ, chạm ♥ nói lại');
        return;
      }
      await _handleRecordedWav(recordedWav);
      return;
    }

    if (spoken == 'PERMISSION_DENIED') {
      setState(() => _statusText = 'Cần cấp quyền Micro để nói');
      return;
    }

    if (spoken == 'MIC_ERROR') {
      setState(() => _statusText = 'Lỗi Micro, hãy bật Mic máy ảo');
      return;
    }

    if (spoken == 'NETWORK_ERROR') {
      setState(() => _statusText = 'Lỗi mạng khi nhận giọng nói');
      return;
    }

    if (spoken == 'NO_SPEECH' || spoken.isEmpty) {
      setState(() => _statusText = 'Chưa nghe rõ, chạm ♥ nói lại');
      return;
    }

    if (spoken != 'UNAVAILABLE') {
      // Nếu đang có kênh thoại mở với Staff, gửi thẳng lời nói của bác tới Web Staff!
      if (_activeStaffVoiceSessionId != null &&
          _activeStaffVoiceSessionId!.isNotEmpty) {
        setState(() {
          _isBusy = true;
          _lastElderText = spoken;
          _statusText = 'Đang gửi tới Staff...';
        });
        try {
          await _api.sendVoiceSupportMessage(
            sessionId: _activeStaffVoiceSessionId!,
            messageText: spoken,
          );
          if (mounted) {
            setState(() => _statusText = 'Đã gửi Staff: "$spoken"');
          }
        } catch (_) {
          if (mounted) {
            setState(() => _statusText = 'Lỗi gửi tới Staff, thử lại');
          }
        } finally {
          if (mounted) setState(() => _isBusy = false);
        }
        return;
      }
      if (WatchEmergencyVoiceIntent.matchesDynamicSosKeyword(
        spoken,
        _monitoringConfig.effectiveSosKeywords,
      )) {
        await _triggerDirectSos(
          description: 'Từ khóa khẩn cấp trên Đồng hồ: "$spoken"',
          spokenText: spoken,
        );
        return;
      }
      await _sendQuestion(spoken);
      return;
    }

    // Nếu thiết bị không hỗ trợ SpeechRecognizer, mở bảng chọn câu nói nhanh (không có bàn phím).
    setState(() => _statusText = 'Chọn câu nói nhanh');
    await _openQuickAskSheet();
  }

  /// Gửi trực tiếp SOS (nút bấm hoặc từ khóa cấu hình theo bệnh viện), lưu SQLite khi mất mạng.
  Future<void> _triggerDirectSos({
    required String description,
    String? spokenText,
  }) async {
    if (_isBusy) return;
    final String eventId = _newUuidLikeId('sos');
    final String triggeredAt = _isoNowLocal();
    unawaited(_audio.playChime('sos'));
    setState(() {
      _isBusy = true;
      if (spokenText != null && spokenText.isNotEmpty) {
        _lastElderText = spokenText;
      }
      _statusText = 'Đang gửi SOS tới ${_monitoringConfig.shortLabel}...';
    });

    try {
      await _api.triggerVoiceSos(
        description,
        triggerSource: 'WATCH_SOS',
        clientEventId: eventId,
        triggeredAt: triggeredAt,
      );
      if (!mounted) return;
      final String ack = _monitoringConfig.sosAckSpeech;
      setState(() {
        _connected = true;
        _sosTriggered = true;
        _lastAiReply = ack;
        _statusText = 'ĐÃ GỬI SOS (${_monitoringConfig.shortLabel})!';
      });
      await _audio.speak(
        ack,
        speechRate: _speechRate,
        volumeLevel: _volumeLevel,
      );
    } catch (_) {
      await _sessionStore.enqueueSosEvent(
        clientEventId: eventId,
        elderId: _api.elderId,
        triggerSource: 'WATCH_SOS',
        description: description,
        triggeredAt: triggeredAt,
      );
      final (int pVitals, int pSos) = await _sessionStore.getPendingCounts();
      if (!mounted) return;
      final String offlineMsg =
          '$_honorific ơi bình tĩnh nhé! Hiện đang mất mạng, đồng hồ đã lưu SOS và sẽ tự gửi ngay cho ${_monitoringConfig.shortLabel} khi có mạng lại.';
      setState(() {
        _connected = false;
        _sosTriggered = true;
        _pendingVitalOutboxCount = pVitals;
        _pendingSosOutboxCount = pSos;
        _lastAiReply = offlineMsg;
        _statusText = 'Mất mạng · Đã lưu SOS chờ gửi';
      });
      await _audio.speak(
        offlineMsg,
        speechRate: _speechRate,
        volumeLevel: _volumeLevel,
      );
    } finally {
      if (mounted) setState(() => _isBusy = false);
    }
  }

  Future<void> _sendAudioQuestion(Uint8List audioBytes) async {
    await _executeWatchTurn(
      busyStatus: 'Đang nhận dạng & trả lời...',
      runTurn: (String sessionId) => _api.sendWatchAudioTurn(
        sessionId: sessionId,
        audioBytes: audioBytes,
      ),
      handleEmptyTranscript: true,
    );
  }

  Future<void> _sendQuestion(String text, {bool forceSos = false}) async {
    final String trimmed = text.trim();
    if (trimmed.isEmpty && !forceSos) return;
    final String spoken = trimmed.isNotEmpty ? trimmed : 'Tôi khó chịu';
    if (forceSos) {
      unawaited(_audio.playChime('sos'));
    }
    await _executeWatchTurn(
      initialElderText: spoken,
      busyStatus: forceSos ? 'Đang gửi SOS...' : 'AI đang trả lời...',
      forceSos: forceSos,
      runTurn: (String sessionId) => _api.sendWatchTurn(
        sessionId: sessionId,
        textOverride: spoken,
        forceSos: forceSos,
      ),
    );
  }

  Future<void> _executeWatchTurn({
    required String busyStatus,
    required Future<Map<String, dynamic>> Function(String sessionId) runTurn,
    String? initialElderText,
    bool forceSos = false,
    bool handleEmptyTranscript = false,
  }) async {
    setState(() {
      _isBusy = true;
      if (initialElderText != null) {
        _lastElderText = initialElderText;
      }
      _statusText = busyStatus;
    });

    try {
      await _ensureSession();
      late Map<String, dynamic> res;
      try {
        res = await runTurn(_sessionId!);
      } on WatchApiException catch (e) {
        if (e.statusCode == 400 || e.statusCode == 404) {
          _sessionId = null;
          await _ensureSession();
          res = await runTurn(_sessionId!);
        } else {
          rethrow;
        }
      }
      if (!mounted) return;
      final String elderText = ((res['elderText'] as String?) ??
              (res['transcript'] as String?) ??
              initialElderText ??
              '')
          .trim();
      final bool escalated = res['safetyEscalated'] == true || forceSos;
      final String reply = (res['replyText'] as String?) ??
          'Dạ $_pronoun đã ghi nhận rồi ạ.';
      final String audioB64 = (res['audioBase64'] as String?) ?? '';
      if (handleEmptyTranscript && elderText.isEmpty) {
        setState(() {
          _connected = true;
          _statusText = 'Chưa nghe rõ, chạm ♥ nói lại';
        });
        await _audio.speak(
          reply,
          speechRate: _speechRate,
          volumeLevel: _volumeLevel,
          audioBase64: audioB64,
        );
        return;
      }
      setState(() {
        _connected = true;
        if (elderText.isNotEmpty) {
          _lastElderText = elderText;
        }
        _sosTriggered = escalated;
        _lastAiReply = reply;
        _statusText =
            escalated ? 'ĐÃ GỬI SOS VỀ STAFF!' : 'Chạm hoặc giữ ♥ để nói';
      });
      await _audio.speak(
        reply,
        speechRate: _speechRate,
        volumeLevel: _volumeLevel,
        audioBase64: audioB64,
      );
      if (mounted && _pageController.hasClients) {
        unawaited(
          _pageController.animateToPage(
            1,
            duration: const Duration(milliseconds: 240),
            curve: Curves.easeOut,
          ),
        );
      }
    } catch (e) {
      if (!mounted) return;
      final String fallbackReply = forceSos
          ? '$_honorific ơi bình tĩnh nhé! Đồng hồ chưa nối được BE (cổng 8080).'
          : 'Không kết nối được Backend (8080): $e';
      setState(() {
        _connected = false;
        _sosTriggered = forceSos;
        _lastAiReply = fallbackReply;
        _statusText = 'Chưa kết nối Backend';
      });
      await _audio.speak(
        fallbackReply,
        speechRate: _speechRate,
        volumeLevel: _volumeLevel,
      );
    } finally {
      if (mounted) {
        setState(() => _isBusy = false);
      }
    }
  }

  Future<void> _openQuickAskSheet() async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: const Color(0xFF131A19),
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
      ),
      builder: (BuildContext ctx) {
        return SafeArea(
          child: Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: 16,
              vertical: 12,
            ),
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Text(
                    'Nói với AI CareNest',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: Color(0xFF81D4C3),
                      fontWeight: FontWeight.w700,
                      fontSize: 13,
                    ),
                  ),
                  const SizedBox(height: 8),
                  _WatchQuickButton(
                    label: 'Hôm nay tôi thấy khỏe',
                    onTap: () {
                      Navigator.pop(ctx);
                      _sendQuestion('Hôm nay tôi thấy khỏe');
                    },
                  ),
                  const SizedBox(height: 6),
                  _WatchQuickButton(
                    label: 'Nhịp tim của tôi sao rồi?',
                    onTap: () {
                      Navigator.pop(ctx);
                      _sendQuestion('Nhịp tim của tôi sao rồi?');
                    },
                  ),
                  const SizedBox(height: 6),
                  _WatchQuickButton(
                    label: 'Tôi khó chịu, đau ngực (SOS)',
                    danger: true,
                    onTap: () {
                      Navigator.pop(ctx);
                      _sendQuestion('Tôi khó chịu, đau ngực quá',
                          forceSos: true);
                    },
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }

  void _goToPage(int index) {
    if (_pageController.hasClients) {
      _pageController.animateToPage(
        index,
        duration: const Duration(milliseconds: 220),
        curve: Curves.easeOut,
      );
    }
    if (index == 2) {
      _loadVitals();
    }
  }

  String _clockNow() {
    final DateTime now = DateTime.now();
    return '${now.hour.toString().padLeft(2, '0')}:${now.minute.toString().padLeft(2, '0')}';
  }

  @override
  Widget build(BuildContext context) {
    final Color ringColor = _sosTriggered
        ? const Color(0xFFDC2626)
        : (_isHoldingHeart || _isListening
            ? const Color(0xFFF43F5E)
            : const Color(0xFF2D6A62));

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (bool didPop, Object? result) {
        if (didPop) return;
        if (_activeReminder != null) {
          setState(() => _activeReminder = null);
          return;
        }
        if (_pageIndex > 0) {
          _goToPage(_pageIndex - 1);
        }
      },
      child: Scaffold(
        backgroundColor: const Color(0xFF080C0B),
      body: LayoutBuilder(
        builder: (BuildContext context, BoxConstraints constraints) {
          final double side = constraints.biggest.shortestSide;
          final bool compact = side < 240;

          return Center(
            child: Container(
              width: side,
              height: side,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: const Color(0xFF0E1413),
                border: Border.all(color: ringColor, width: compact ? 3 : 4),
              ),
              child: ClipOval(
                child: Stack(
                  children: [
                    PageView(
                      controller: _pageController,
                      physics: const PageScrollPhysics(
                        parent: BouncingScrollPhysics(),
                      ),
                      onPageChanged: (int idx) {
                        setState(() => _pageIndex = idx);
                        if (idx == 2) {
                          _loadVitals();
                        }
                      },
                      children: [
                        _buildHeartFace(compact),
                        _buildConversationFace(compact),
                        _buildVitalsFace(compact),
                      ],
                    ),
                    Positioned(
                      bottom: compact ? 5 : 10,
                      left: 0,
                      right: 0,
                      child: Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: List<Widget>.generate(
                          3,
                          (int i) => GestureDetector(
                            onTap: () => _goToPage(i),
                            behavior: HitTestBehavior.opaque,
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 5,
                                vertical: 4,
                              ),
                              child: Container(
                                width: _pageIndex == i ? 12 : 6,
                                height: 6,
                                decoration: BoxDecoration(
                                  color: _pageIndex == i
                                      ? const Color(0xFF81D4C3)
                                      : const Color(0xFF33413F),
                                  borderRadius: BorderRadius.circular(3),
                                ),
                              ),
                            ),
                          ),
                        ),
                      ),
                    ),
                    if (_activeReminder != null)
                      _buildReminderOverlay(compact, _activeReminder!),
                    if (_isEmergencyVoiceActive)
                      _buildEmergencyVoiceOverlay(compact),
                  ],
                ),
              ),
            ),
          );
        },
      ),
      ),
    );
  }

  /// Overlay ưu tiên cao (Mức 1 — Tùng UC-17/23): hiển thị trạng thái giọng nói rảnh tay không cần bấm.
  Widget _buildEmergencyVoiceOverlay(bool compact) {
    return Positioned.fill(
      child: Container(
        color: const Color(0xF80B1315),
        padding: EdgeInsets.symmetric(
          horizontal: compact ? 18 : 26,
          vertical: compact ? 18 : 24,
        ),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Container(
              width: compact ? 46 : 56,
              height: compact ? 46 : 56,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: const Color(0xFF2DD4BF).withValues(alpha: 0.2),
                border: Border.all(color: const Color(0xFF2DD4BF), width: 2),
              ),
              child: Icon(
                Icons.graphic_eq_rounded,
                color: const Color(0xFF2DD4BF),
                size: compact ? 24 : 30,
              ),
            ),
            const SizedBox(height: 10),
            Text(
              _emergencyVoiceTitle,
              textAlign: TextAlign.center,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: const Color(0xFF5EEAD4),
                fontSize: compact ? 11.5 : 13.5,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              _emergencyVoiceText,
              textAlign: TextAlign.center,
              maxLines: 4,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: Colors.white,
                fontSize: compact ? 10 : 12,
                height: 1.3,
              ),
            ),
            if (_activeVerifyAlertId != null) ...[
              const SizedBox(height: 10),
              Row(
                children: [
                  Expanded(
                    child: SizedBox(
                      height: compact ? 28 : 32,
                      child: ElevatedButton(
                        onPressed: () => unawaited(_tapVerificationOutcome('SAFE')),
                        style: ElevatedButton.styleFrom(
                          backgroundColor: const Color(0xFF16A34A),
                          foregroundColor: Colors.white,
                          padding: const EdgeInsets.symmetric(horizontal: 6),
                          shape: const StadiumBorder(),
                        ),
                        child: const Text(
                          'TÔI ỔN',
                          style: TextStyle(fontSize: 10, fontWeight: FontWeight.w800),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 6),
                  Expanded(
                    child: SizedBox(
                      height: compact ? 28 : 32,
                      child: ElevatedButton(
                        onPressed: () =>
                            unawaited(_tapVerificationOutcome('NEED_HELP')),
                        style: ElevatedButton.styleFrom(
                          backgroundColor: const Color(0xFFDC2626),
                          foregroundColor: Colors.white,
                          padding: const EdgeInsets.symmetric(horizontal: 6),
                          shape: const StadiumBorder(),
                        ),
                        child: const Text(
                          'CẦN GIÚP',
                          style: TextStyle(fontSize: 10, fontWeight: FontWeight.w800),
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }

  Widget _buildReminderOverlay(bool compact, Map<String, dynamic> reminder) {
    final rejectionId = reminder['careRequestRejectionId'] as String?;
    final noticeType = reminder['noticeType'] as String?;
    final String noticeBadge =
        (reminder['noticeBadge'] as String?) ?? 'YÊU CẦU CHĂM SÓC';
    final String time = (reminder['remindTime'] as String?) ?? '';
    final String title =
        (reminder['reminderTitle'] as String?) ?? 'Nhắc uống thuốc';
    final String prompt = (reminder['voicePromptText'] as String?) ?? '';

    return Positioned.fill(
      child: Container(
        color: const Color(0xF50B1615),
        padding: EdgeInsets.symmetric(
          horizontal: compact ? 18 : 26,
          vertical: compact ? 16 : 22,
        ),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Icon(
                  Icons.alarm_rounded,
                  color: const Color(0xFFFBBF24),
                  size: compact ? 16 : 20,
                ),
                const SizedBox(width: 4),
                Text(
                  rejectionId != null
                      ? noticeBadge
                      : time.isNotEmpty
                      ? 'NHẮC $time'
                      : 'NHẮC LỊCH',
                  style: TextStyle(
                    color: const Color(0xFFFBBF24),
                    fontWeight: FontWeight.w800,
                    fontSize: compact ? 11 : 13,
                  ),
                ),
              ],
            ),
            Expanded(
              child: Center(
                child: SingleChildScrollView(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        title,
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: const Color(0xFF81D4C3),
                          fontWeight: FontWeight.w700,
                          fontSize: compact ? 12 : 14,
                        ),
                      ),
                      if (prompt.isNotEmpty) ...[
                        const SizedBox(height: 6),
                        Text(
                          prompt,
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            color: Colors.white,
                            fontSize: compact ? 11 : 13,
                            height: 1.25,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ),
            GestureDetector(
              key: const ValueKey<String>('watch-reminder-dismiss-button'),
              onTap: () {
                unawaited(_audio.stopAudio());
                if (rejectionId != null) {
                  unawaited(
                    _api
                        .acknowledgeCareRequestRejection(
                          rejectionId,
                          noticeType: noticeType,
                        )
                        .catchError((_) {}),
                  );
                }
                setState(() => _activeReminder = null);
              },
              child: Container(
                padding: EdgeInsets.symmetric(
                  horizontal: compact ? 16 : 22,
                  vertical: compact ? 6 : 8,
                ),
                decoration: BoxDecoration(
                  color: const Color(0xFF0F766E),
                  borderRadius: BorderRadius.circular(18),
                ),
                child: Text(
                  'Đã nghe',
                  style: TextStyle(
                    color: Colors.white,
                    fontWeight: FontWeight.w700,
                    fontSize: compact ? 11 : 13,
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  /// Cho phép đổi IP Hotspot / URL Tunnel ngay trên đồng hồ rồi tự động kết nối lại Backend.
  Future<void> _openServerConfig() async {
    final bool saved = await showWatchServerConfigDialog(context, _api);
    if (!saved || !mounted) return;
    setState(() {
      _connected = false;
      _bootstrapped = false;
      _statusText = 'Đang chờ kết nối Backend...';
    });
    if (!_api.isPaired && _api.hasSavedPhone) {
      await _api.tryAutoRelogin();
    }
    await _retryBootstrapSilently();
    if (!mounted) return;
    unawaited(_pollEmergencyVoice());
    unawaited(_pollDueReminders());
  }

  /// Hiển thị hộp thoại xác nhận và đăng xuất khỏi đồng hồ, quay về màn hình đăng nhập.
  Future<void> _confirmAndLogout() async {
    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext ctx) => AlertDialog(
        backgroundColor: const Color(0xFF13201E),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        contentPadding: const EdgeInsets.fromLTRB(14, 14, 14, 8),
        actionsPadding: const EdgeInsets.fromLTRB(10, 0, 10, 10),
        content: const Text(
          'Đăng xuất khỏi đồng hồ?',
          textAlign: TextAlign.center,
          style: TextStyle(
            color: Colors.white,
            fontSize: 12,
            fontWeight: FontWeight.w700,
          ),
        ),
        actionsAlignment: MainAxisAlignment.center,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Hủy', style: TextStyle(fontSize: 11)),
          ),
          FilledButton(
            style: FilledButton.styleFrom(
              backgroundColor: const Color(0xFFDC2626),
              foregroundColor: Colors.white,
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
              minimumSize: const Size(0, 28),
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Đăng xuất', style: TextStyle(fontSize: 11)),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;

    _reminderTimer?.cancel();
    _emergencyVoiceTimer?.cancel();
    _autoVitalsTimer?.cancel();
    await _audio.stopListening();
    await _audio.stopAudio();
    await _api.logout();
    if (!mounted) return;
    await Navigator.of(context).pushReplacement(
      MaterialPageRoute<void>(
        builder: (_) => WatchLoginScreen(appBridge: _appBridge),
      ),
    );
  }

  /// Yêu cầu xác nhận rõ ràng trước khi cho phép thoát ứng dụng đồng hồ.
  Future<void> _confirmAndExitApp() async {
    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext ctx) => AlertDialog(
        backgroundColor: const Color(0xFF13201E),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        contentPadding: const EdgeInsets.fromLTRB(14, 14, 14, 8),
        actionsPadding: const EdgeInsets.fromLTRB(10, 0, 10, 10),
        content: const Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              'Thoát ứng dụng CareNest?',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: Colors.white,
                fontSize: 12,
                fontWeight: FontWeight.w700,
              ),
            ),
            SizedBox(height: 4),
            Text(
              'Đồng hồ sẽ ngừng giữ màn hình và đóng app.',
              textAlign: TextAlign.center,
              style: TextStyle(color: Colors.white60, fontSize: 9.5),
            ),
          ],
        ),
        actionsAlignment: MainAxisAlignment.center,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Ở lại', style: TextStyle(fontSize: 11)),
          ),
          FilledButton(
            key: const ValueKey<String>('watch-confirm-exit-app'),
            style: FilledButton.styleFrom(
              backgroundColor: const Color(0xFFDC2626),
              foregroundColor: Colors.white,
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
              minimumSize: const Size(0, 28),
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Thoát app', style: TextStyle(fontSize: 11)),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;

    _reminderTimer?.cancel();
    _careNoticeTimer?.cancel();
    _emergencyVoiceTimer?.cancel();
    _autoVitalsTimer?.cancel();
    unawaited(_sensors.stopMeasurement());
    unawaited(_audio.stopListening());
    unawaited(_audio.stopAudio());
    await _appBridge.exitApp();
  }

  Widget _buildHeartFace(bool compact) {
    final double heartSize = compact
        ? (_isHoldingHeart || _isListening ? 66 : 58)
        : (_isHoldingHeart || _isListening ? 84 : 74);

    return Padding(
      padding: EdgeInsets.symmetric(
        horizontal: compact ? 18 : 26,
        vertical: compact ? 12 : 18,
      ),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Container(
                    width: 6,
                    height: 6,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: _sosTriggered
                          ? const Color(0xFFEF4444)
                          : (_connected
                              ? const Color(0xFF22C55E)
                              : const Color(0xFFF59E0B)),
                    ),
                  ),
                  const SizedBox(width: 4),
                  Text(
                    _monitoringConfig.shortLabel,
                    style: TextStyle(
                      color: const Color(0xFF81D4C3),
                      fontWeight: FontWeight.w700,
                      fontSize: compact ? 10 : 13,
                    ),
                  ),
                ],
              ),
              Text(
                _clockNow(),
                style: TextStyle(
                  color: Colors.white,
                  fontWeight: FontWeight.w800,
                  fontSize: compact ? 20 : 28,
                  height: 1.05,
                ),
              ),
            ],
          ),
          GestureDetector(
            key: const ValueKey<String>('watch-heart-button'),
            onTap: _isBusy ? null : () => _onHeartInteract(fromHold: false),
            onLongPressStart: _isBusy ? null : (_) => _onHeartHoldStart(),
            onLongPressEnd: _isBusy ? null : (_) => _onHeartHoldEnd(),
            onLongPressCancel: _isBusy ? null : _onHeartHoldCancel,
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 140),
              width: heartSize,
              height: heartSize,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: _isHoldingHeart || _isListening
                    ? const Color(0xFF5A1624)
                    : const Color(0xFF2B171C),
                border: Border.all(
                  color: const Color(0xFFF43F5E),
                  width: _isHoldingHeart || _isListening ? 3 : 2,
                ),
                boxShadow: [
                  BoxShadow(
                    color: _isHoldingHeart || _isListening
                        ? const Color(0x88F43F5E)
                        : const Color(0x44F43F5E),
                    blurRadius: _isHoldingHeart || _isListening ? 18 : 10,
                    spreadRadius: _isHoldingHeart || _isListening ? 3 : 1,
                  ),
                ],
              ),
              child: _isBusy
                  ? const Padding(
                      padding: EdgeInsets.all(16),
                      child: CircularProgressIndicator(
                        strokeWidth: 2.5,
                        color: Color(0xFFFCA5A5),
                      ),
                    )
                  : Icon(
                      _isListening
                          ? Icons.graphic_eq_rounded
                          : Icons.favorite_rounded,
                      color: const Color(0xFFF43F5E),
                      size: compact ? 28 : 36,
                    ),
            ),
          ),
          Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              GestureDetector(
                key: const ValueKey<String>('watch-status-server-trigger'),
                onTap: _statusText == 'Chưa kết nối Backend'
                    ? _openServerConfig
                    : null,
                child: Text(
                  _statusText,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  textAlign: TextAlign.center,
                  style: TextStyle(
                    color: _statusText == 'Chưa kết nối Backend'
                        ? const Color(0xFFFBBF24)
                        : const Color(0xFFB5CEC9),
                    fontSize: compact ? 9 : 11,
                    decoration: _statusText == 'Chưa kết nối Backend'
                        ? TextDecoration.underline
                        : TextDecoration.none,
                    decorationColor: const Color(0xFFFBBF24),
                  ),
                ),
              ),
              const SizedBox(height: 4),
              GestureDetector(
                key: const ValueKey<String>('watch-sos-button'),
                onTap: _isBusy
                    ? null
                    : () => unawaited(
                        _triggerDirectSos(
                          description: 'Người cao tuổi bấm nút SOS trên Đồng hồ',
                        ),
                      ),
                child: Container(
                  padding: EdgeInsets.symmetric(
                    horizontal: compact ? 12 : 16,
                    vertical: compact ? 4 : 6,
                  ),
                  decoration: BoxDecoration(
                    color: const Color(0xFFDC2626),
                    borderRadius: BorderRadius.circular(18),
                  ),
                  child: Text(
                    _monitoringConfig.shortLabel == 'CareNest'
                        ? 'SOS · Khẩn cấp'
                        : 'SOS · ${_monitoringConfig.shortLabel}',
                    style: TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.w700,
                      fontSize: compact ? 10 : 12,
                    ),
                  ),
                ),
              ),
              SizedBox(height: compact ? 4 : 6),
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildConversationFace(bool compact) {
    final double greenHeartSize = compact
        ? (_isHoldingHeart || _isListening ? 48 : 42)
        : (_isHoldingHeart || _isListening ? 56 : 48);

    return Padding(
      padding: EdgeInsets.fromLTRB(
        compact ? 18 : 24,
        compact ? 12 : 18,
        compact ? 18 : 24,
        compact ? 18 : 24,
      ),
      child: Column(
        children: [
          Text(
            _sosTriggered ? 'CẢNH BÁO SOS' : 'AI CareNest',
            style: TextStyle(
              color: _sosTriggered
                  ? const Color(0xFFFCA5A5)
                  : const Color(0xFF81D4C3),
              fontWeight: FontWeight.w800,
              fontSize: compact ? 11 : 13,
            ),
          ),
          const SizedBox(height: 4),
          Expanded(
            child: SingleChildScrollView(
              child: Column(
                children: [
                  if (_lastElderText.isNotEmpty) ...[
                    Text(
                      '"$_lastElderText"',
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        color: const Color(0xFF9FB4B0),
                        fontStyle: FontStyle.italic,
                        fontSize: compact ? 10 : 12,
                      ),
                    ),
                    const SizedBox(height: 4),
                  ],
                  Text(
                    _isListening
                        ? 'Đang nghe bạn nói...'
                        : (_lastAiReply.isEmpty
                            ? 'Chạm trái tim xanh bên dưới để nói chuyện cùng AI.'
                            : _lastAiReply),
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: Colors.white,
                      fontSize: compact ? 11 : 13,
                      height: 1.25,
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 6),
          GestureDetector(
            key: const ValueKey<String>('watch-page2-heart-button'),
            onTap: _isBusy ? null : () => _onHeartInteract(fromHold: false),
            onLongPressStart: _isBusy ? null : (_) => _onHeartHoldStart(),
            onLongPressEnd:
                _isBusy ? null : (_) => _onHeartInteract(fromHold: true),
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 140),
              width: greenHeartSize,
              height: greenHeartSize,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: _isHoldingHeart || _isListening
                    ? const Color(0xFF065F46)
                    : const Color(0xFF10372E),
                border: Border.all(
                  color: const Color(0xFF22C55E),
                  width: _isHoldingHeart || _isListening ? 3 : 2,
                ),
                boxShadow: [
                  BoxShadow(
                    color: _isHoldingHeart || _isListening
                        ? const Color(0x8822C55E)
                        : const Color(0x4422C55E),
                    blurRadius: _isHoldingHeart || _isListening ? 14 : 8,
                    spreadRadius: _isHoldingHeart || _isListening ? 2 : 1,
                  ),
                ],
              ),
              child: _isBusy
                  ? const Padding(
                      padding: EdgeInsets.all(11),
                      child: CircularProgressIndicator(
                        strokeWidth: 2,
                        color: Color(0xFF86EFAC),
                      ),
                    )
                  : Icon(
                      _isListening
                          ? Icons.graphic_eq_rounded
                          : Icons.favorite_rounded,
                      color: const Color(0xFF22C55E),
                      size: compact ? 22 : 26,
                    ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildVitalsFace(bool compact) {
    return LayoutBuilder(
      builder: (BuildContext context, BoxConstraints constraints) {
        return SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(
            compact ? 20 : 26,
            compact ? 12 : 18,
            compact ? 20 : 26,
            compact ? 20 : 26,
          ),
          child: ConstrainedBox(
            constraints: BoxConstraints(
              minHeight: (constraints.maxHeight - (compact ? 32 : 44))
                  .clamp(0.0, double.infinity),
            ),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      _api.elderName,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: const Color(0xFF81D4C3),
                        fontWeight: FontWeight.w700,
                        fontSize: compact ? 11 : 13,
                      ),
                    ),
                    Text(
                      _vitalStatus,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        color: Colors.white60,
                        fontSize: compact ? 8.5 : 9.5,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Column(
                  children: [
                    _VitalRow(
                      icon: Icons.favorite_rounded,
                      color: const Color(0xFFFCA5A5),
                      label: 'Nhịp tim',
                      value: _isMeasuringVitals ? '...' : '$_heartRate bpm',
                      compact: compact,
                    ),
                    const SizedBox(height: 6),
                    _VitalRow(
                      icon: Icons.water_drop_rounded,
                      color: const Color(0xFF7CC0F8),
                      label: 'SpO2',
                      value: _isMeasuringVitals ? '...' : _spo2,
                      compact: compact,
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Wrap(
                  alignment: WrapAlignment.center,
                  spacing: 5,
                  runSpacing: 5,
                  children: [
                    _MiniWatchAction(
                      label: _isMeasuringVitals ? 'Đang đo...' : 'Đo lại',
                      compact: compact,
                      onTap: () => _loadVitals(manualRemeasure: true),
                      onLongPress: () => _loadVitals(
                        manualRemeasure: true,
                        simulateAbnormal: true,
                      ),
                    ),
                    _MiniWatchAction(
                      key: const ValueKey<String>('watch-auto-measure-toggle'),
                      label: _pendingSosOutboxCount + _pendingVitalOutboxCount > 0
                          ? '${_monitoringConfig.scheduleSummaryLabel()} (Chờ ${_pendingSosOutboxCount + _pendingVitalOutboxCount})'
                          : _monitoringConfig.scheduleSummaryLabel(),
                      compact: compact,
                      onTap: () => unawaited(_flushOutboxesAndRefreshCounts()),
                    ),
                    _MiniWatchAction(
                      key: const ValueKey<String>(
                        'watch-home-server-config-button',
                      ),
                      label: 'Đổi IP',
                      compact: compact,
                      onTap: _openServerConfig,
                    ),
                    GestureDetector(
                      key: const ValueKey<String>('watch-logout-button'),
                      onTap: _confirmAndLogout,
                      child: Container(
                        padding: EdgeInsets.symmetric(
                          horizontal: compact ? 8 : 10,
                          vertical: compact ? 4 : 5,
                        ),
                        decoration: BoxDecoration(
                          color: const Color(0xFF2B171C),
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(color: const Color(0xFF7F1D1D)),
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              Icons.logout_rounded,
                              size: compact ? 10 : 12,
                              color: const Color(0xFFFCA5A5),
                            ),
                            const SizedBox(width: 3),
                            Text(
                              'Đăng xuất',
                              style: TextStyle(
                                color: const Color(0xFFFCA5A5),
                                fontSize: compact ? 9 : 10.5,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                    GestureDetector(
                      key: const ValueKey<String>('watch-exit-app-button'),
                      onTap: _confirmAndExitApp,
                      child: Container(
                        padding: EdgeInsets.symmetric(
                          horizontal: compact ? 8 : 10,
                          vertical: compact ? 4 : 5,
                        ),
                        decoration: BoxDecoration(
                          color: const Color(0xFF1A1F24),
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(color: Colors.white24),
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              Icons.power_settings_new_rounded,
                              size: compact ? 10 : 12,
                              color: Colors.white70,
                            ),
                            const SizedBox(width: 3),
                            Text(
                              'Thoát',
                              style: TextStyle(
                                color: Colors.white70,
                                fontSize: compact ? 9 : 10.5,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

class _WatchQuickButton extends StatelessWidget {
  const _WatchQuickButton({
    required this.label,
    required this.onTap,
    this.danger = false,
  });

  final String label;
  final VoidCallback onTap;
  final bool danger;

  @override
  Widget build(BuildContext context) {
    return FilledButton(
      style: FilledButton.styleFrom(
        backgroundColor:
            danger ? const Color(0xFFDC2626) : const Color(0xFF1F3330),
        foregroundColor: Colors.white,
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
        minimumSize: const Size(0, 34),
      ),
      onPressed: onTap,
      child: Text(
        label,
        textAlign: TextAlign.center,
        style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600),
      ),
    );
  }
}

class _MiniWatchAction extends StatelessWidget {
  const _MiniWatchAction({
    super.key,
    required this.label,
    required this.compact,
    required this.onTap,
    this.onLongPress,
  });

  final String label;
  final bool compact;
  final VoidCallback onTap;
  final VoidCallback? onLongPress;

  @override
  Widget build(BuildContext context) {
    const Color accent = Color(0xFF81D4C3);
    return GestureDetector(
      onTap: onTap,
      onLongPress: onLongPress,
      child: Container(
        padding: EdgeInsets.symmetric(
          horizontal: compact ? 9 : 11,
          vertical: compact ? 4 : 5,
        ),
        decoration: BoxDecoration(
          color: const Color(0xFF1A2524),
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: accent.withValues(alpha: 0.45)),
        ),
        child: Text(
          label,
          style: TextStyle(
            color: Colors.white,
            fontSize: compact ? 9.5 : 11,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}

class _VitalRow extends StatelessWidget {
  const _VitalRow({
    required this.icon,
    required this.color,
    required this.label,
    required this.value,
    required this.compact,
  });

  final IconData icon;
  final Color color;
  final String label;
  final String value;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: EdgeInsets.symmetric(
        horizontal: compact ? 8 : 11,
        vertical: compact ? 5 : 7,
      ),
      decoration: BoxDecoration(
        color: const Color(0xFF1A2322),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          Icon(icon, color: color, size: compact ? 13 : 16),
          const SizedBox(width: 5),
          Expanded(
            child: Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: Colors.white70,
                fontSize: compact ? 10 : 12,
              ),
            ),
          ),
          const SizedBox(width: 4),
          Text(
            value,
            style: TextStyle(
              color: color,
              fontWeight: FontWeight.w800,
              fontSize: compact ? 11 : 14,
            ),
          ),
        ],
      ),
    );
  }
}
