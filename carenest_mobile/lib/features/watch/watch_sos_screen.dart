import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/core/network/mobile_session_cache.dart';
import 'package:carenest_mobile/features/auth/auth_service.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/watch/watch_audio_player.dart';
import 'package:carenest_mobile/features/watch/watch_vital_service.dart';
import 'package:carenest_mobile/features/watch/watch_vitals_face.dart';
import 'package:carenest_mobile/features/watch/watch_voice_intent.dart';

/// Các trạng thái Half-Duplex của đồng hồ (chống vọng giữa Loa và Micro).
enum _WatchVoiceState {
  idleListening,
  speakingFeedback,
  speakingVerify,
  listeningVerify,
  playingStaffVoice,
  listeningStaffReply,
}

/// Giao diện Đồng hồ CareNest theo phong cách nhánh Hung (vòng tròn, Trái tim Hồng & Trái tim Xanh lá),
/// tích hợp đầy đủ Đăng nhập + các tính năng Iteration 1, 2, 3 của Tùng:
/// - UC-15: Phát SOS bằng giọng nói ("Cứu tôi") hoặc 1 chạm + Hỏi thăm 10s Không phản hồi (NO_RESPONSE)
/// - UC-17: Xác minh 1 lần (tự đọc câu hỏi TTS + tự nghe trả lời giọng nói + nút TÔI ỔN / CẦN GIÚP)
/// - UC-18: Hiển thị trạng thái điều phối cấp cứu 115
/// - UC-23: Tự động phát giọng nói thật (WAV) của Staff từ Website + tự nghe bác trả lời
class WatchSosScreen extends StatefulWidget {
  const WatchSosScreen({
    super.key,
    AuthService? authService,
    EmergencyService? emergencyService,
    this.enablePolling = true,
  })  : _authService = authService,
        _emergencyService = emergencyService;

  final AuthService? _authService;
  final EmergencyService? _emergencyService;
  final bool enablePolling;

  @override
  State<WatchSosScreen> createState() => _WatchSosScreenState();
}

class _WatchSosScreenState extends State<WatchSosScreen> {
  late final AuthService _authService = widget._authService ?? AuthService();
  late final EmergencyService _emergencyService =
      widget._emergencyService ?? EmergencyService();

  final TextEditingController _phoneCtrl = TextEditingController();

  bool _connecting = false;
  bool _sendingSos = false;
  bool _replyingVerification = false;
  _WatchVoiceState _voiceState = _WatchVoiceState.idleListening;

  String? _errorText;
  String? _infoText;
  String _headlineText = 'Đang nghe...';
  String _subText = 'Nói "Cứu tôi" hoặc chạm trái tim để báo SOS';
  String _liveTranscript = '';

  List<ElderSummary> _elders = <ElderSummary>[];
  ElderSummary? _selectedElder;
  EmergencyAlertResult? _lastAlert;
  PendingVerification? _pendingVerification;
  VoiceSupportSessionModel? _activeVoiceSupport;

  final Set<String> _playedVoiceMessageIds = <String>{};
  final Set<String> _spokenVerificationKeys = <String>{};

  late final WatchVitalController _vitalController = WatchVitalController(
    onViolationAlertCreated: () => unawaited(_pollSilently()),
  );
  // Page 0: Đồng hồ + Trái tim Hồng (SOS; chỉ hiện nút Xác nhận TÔI ỔN khi Staff đang hỏi)
  // Page 1: Xác minh 1x & Thoại 2 chiều với Staff + Trái tim Xanh lá
  // Page 2: Vitals
  final PageController _pageController = PageController(initialPage: 0);
  int _pageIndex = 0;

  Timer? _pollTimer;
  Timer? _idleRestartTimer;
  Timer? _verifyCountdownTimer;
  int? _verifySecondsLeft;
  int _staffVoicePlaySeq = 0;
  bool _disposed = false;
  bool _micUnavailable = false;

  bool get _isAudioBusy =>
      _voiceState == _WatchVoiceState.speakingFeedback ||
      _voiceState == _WatchVoiceState.speakingVerify ||
      _voiceState == _WatchVoiceState.listeningVerify ||
      _voiceState == _WatchVoiceState.playingStaffVoice ||
      _voiceState == _WatchVoiceState.listeningStaffReply;

  @override
  void initState() {
    super.initState();
    if (ApiClient.instance.isAuthenticated) {
      final String? cachedRole =
          ApiClient.instance.currentAccountType ?? CareNestSession.instance.role;
      if (widget.enablePolling && cachedRole != null && cachedRole != 'ELDER') {
        _authService.logout();
        unawaited(MobileSessionCache.instance.clear());
        return;
      }
      unawaited(_loadEldersAndLatest());
    }
  }

  @override
  void dispose() {
    _disposed = true;
    _pollTimer?.cancel();
    _idleRestartTimer?.cancel();
    _verifyCountdownTimer?.cancel();
    unawaited(WatchVoiceListener.shared.stop());
    unawaited(WatchAudioClipPlayer.shared.stop());
    unawaited(WatchVoiceSpeaker.shared.stop());
    _pageController.dispose();
    _vitalController.dispose();
    _phoneCtrl.dispose();
    super.dispose();
  }

  Future<void> _connectWatch() async {
    FocusScope.of(context).unfocus();
    final String phone = _phoneCtrl.text.replaceAll(RegExp(r'\s+'), '').trim();
    if (!RegExp(r'^0\d{9}$').hasMatch(phone)) {
      setState(() => _errorText = 'Nhập đúng SĐT 10 số bắt đầu bằng 0.');
      return;
    }
    setState(() {
      _connecting = true;
      _errorText = null;
      _infoText = null;
    });
    try {
      final AuthSession authSession = await _authService.watchLoginByPhone(
        phone: phone,
      );
      await MobileSessionCache.instance.write(<String, dynamic>{
        'accessToken': authSession.accessToken,
        'phone': authSession.phone,
        'role': 'ELDER',
        'accountType': 'ELDER',
      });
      await _loadEldersAndLatest();
    } on ApiException catch (e) {
      if (!mounted) return;
      final bool isAuthFail = e.statusCode == 401 || e.statusCode == 403;
      setState(
        () => _errorText = isAuthFail
            ? 'Không tìm thấy tài khoản Người cao tuổi với SĐT này.'
            : e.message,
      );
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không nối được Backend (:8080).');
    } finally {
      if (mounted) setState(() => _connecting = false);
    }
  }

  Future<void> _loadEldersAndLatest() async {
    try {
      final List<ElderSummary> list = await _emergencyService.fetchMyElders();
      if (!mounted) return;
      if (list.isEmpty) {
        setState(() {
          _elders = <ElderSummary>[];
          _selectedElder = null;
          _pendingVerification = null;
          _activeVoiceSupport = null;
          _errorText = 'Chưa có hồ sơ người cao tuổi.';
        });
        return;
      }
      final ElderSummary chosen = _selectedElder != null &&
              list.any((ElderSummary e) => e.id == _selectedElder!.id)
          ? list.firstWhere((ElderSummary e) => e.id == _selectedElder!.id)
          : list.first;
      EmergencyAlertResult? latest;
      PendingVerification? pending;
      VoiceSupportSessionModel? voiceSession;
      try {
        latest = await _emergencyService.fetchLatestAlert(chosen.id);
      } catch (_) {}
      try {
        pending = await _emergencyService.fetchPendingVerification(chosen.id);
      } catch (_) {}
      try {
        voiceSession = await _emergencyService.fetchActiveVoiceSupport(chosen.id);
      } catch (_) {}
      if (!mounted) return;
      setState(() {
        _elders = list;
        _selectedElder = chosen;
        _lastAlert = latest;
        _pendingVerification = pending;
        _activeVoiceSupport = voiceSession;
        _errorText = null;
      });
      unawaited(_vitalController.loadForElder(chosen.id));
      _startPolling();

      if (pending != null) {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (mounted) _goToPage(1);
        });
        unawaited(_handleHandsFreeVerification(pending));
      } else if (voiceSession != null && _hasUnplayedStaffMessage(voiceSession)) {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (mounted) _goToPage(1);
        });
        unawaited(_handleStaffVoiceMessageIfNew(voiceSession));
      } else {
        _enterIdleListening();
      }
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không tải được hồ sơ người cao tuổi.');
    }
  }

  void _startPolling() {
    _pollTimer?.cancel();
    if (!widget.enablePolling) return;
    _pollTimer = Timer.periodic(const Duration(seconds: 2), (_) {
      if (_disposed || _selectedElder == null || _replyingVerification) return;
      unawaited(_pollSilently());
    });
  }

  Future<void> _pollSilently() async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null) return;
    try {
      final PendingVerification? pending =
          await _emergencyService.fetchPendingVerification(elder.id);
      final EmergencyAlertResult? latest =
          await _emergencyService.fetchLatestAlert(elder.id);
      VoiceSupportSessionModel? voiceSession;
      try {
        voiceSession = await _emergencyService.fetchActiveVoiceSupport(elder.id);
      } catch (_) {}
      if (!mounted) return;
      setState(() {
        _pendingVerification = pending;
        _activeVoiceSupport = voiceSession;
        if (latest != null) _lastAlert = latest;
      });

      // Ưu tiên 1: Staff gửi câu hỏi xác minh 1 lần (UC-17)
      if (pending != null) {
        final String key = _verificationKey(pending);
        if (!_spokenVerificationKeys.contains(key) && !_isAudioBusy) {
          _goToPage(1);
          unawaited(_handleHandsFreeVerification(pending));
        }
        return;
      }

      // Ưu tiên 2: Staff nói trực tiếp từ Website (UC-23)
      // Cho phép ngắt trạng thái đang chờ mic trả lời (listeningStaffReply) để phát ngay giọng nói mới nhất của Staff.
      final bool canPlayIncomingStaffVoice = !_isAudioBusy ||
          _voiceState == _WatchVoiceState.listeningStaffReply;
      if (voiceSession != null && canPlayIncomingStaffVoice) {
        if (_hasUnplayedStaffMessage(voiceSession)) {
          _goToPage(1);
          unawaited(_handleStaffVoiceMessageIfNew(voiceSession));
        }
      }
    } catch (_) {
      // Bỏ qua lỗi mạng tạm thời
    }
  }

  String _verificationKey(PendingVerification pending) =>
      '${pending.alertId}|${pending.problemSolvingId ?? pending.questions.join('|')}';

  bool _hasUnplayedStaffMessage(VoiceSupportSessionModel session) {
    final List<VoiceSupportMessageModel> staffMsgs = session.messages
        .where((VoiceSupportMessageModel m) => m.senderRole == 'STAFF')
        .toList();
    if (staffMsgs.isEmpty) return false;
    final VoiceSupportMessageModel latest = staffMsgs.last;
    return latest.id.isNotEmpty && !_playedVoiceMessageIds.contains(latest.id);
  }

  void _enterIdleListening() {
    if (_disposed || !mounted) return;
    _idleRestartTimer?.cancel();
    _verifyCountdownTimer?.cancel();
    setState(() {
      _voiceState = _WatchVoiceState.idleListening;
      _verifySecondsLeft = null;
      _liveTranscript = '';
      _headlineText = _micUnavailable ? 'Sẵn sàng SOS' : 'Đang nghe...';
      _subText = _micUnavailable
          ? 'Chạm trái tim đỏ để phát SOS khẩn cấp'
          : 'Nói "Cứu tôi" hoặc chạm trái tim để báo SOS';
    });

    if (!widget.enablePolling || _micUnavailable) return;
    unawaited(_startIdleKeywordListen());
  }

  Future<void> _startIdleKeywordListen() async {
    if (_disposed || _voiceState != _WatchVoiceState.idleListening) return;
    final bool started = await WatchVoiceListener.shared.listen(
      listenFor: const Duration(seconds: 20),
      pauseFor: const Duration(milliseconds: 2200),
      onPartial: (String partial) {
        if (!mounted || _voiceState != _WatchVoiceState.idleListening) return;
        setState(() => _liveTranscript = partial);
        if (WatchVoiceIntent.detectSosCommand(partial)) {
          unawaited(_sendSos(spokenText: partial));
        }
      },
      onResult: (String finalText) {
        if (!mounted || _voiceState != _WatchVoiceState.idleListening) return;
        if (WatchVoiceIntent.detectSosCommand(finalText)) {
          unawaited(_sendSos(spokenText: finalText));
        } else {
          _scheduleIdleRestart();
        }
      },
      onDone: _scheduleIdleRestart,
      onError: () {
        if (!mounted) return;
        _scheduleIdleRestart(delayMs: 1400);
      },
    );
    if (!started && mounted) {
      setState(() {
        _micUnavailable = true;
        _headlineText = 'Sẵn sàng SOS';
        _subText = 'Chạm trái tim đỏ để phát SOS khẩn cấp';
      });
    }
  }

  void _scheduleIdleRestart({int delayMs = 700}) {
    if (_disposed || !widget.enablePolling) return;
    if (_voiceState != _WatchVoiceState.idleListening) return;
    _idleRestartTimer?.cancel();
    _idleRestartTimer = Timer(Duration(milliseconds: delayMs), () {
      if (!_disposed && _voiceState == _WatchVoiceState.idleListening) {
        unawaited(_startIdleKeywordListen());
      }
    });
  }

  /// UC-15: Gửi cảnh báo SOS hoặc Không phản hồi (bằng giọng nói hoặc chạm 1 lần).
  Future<void> _sendSos({
    String triggerSource = 'WATCH_SOS',
    bool watchVoiceAsked = false,
    String? spokenText,
  }) async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null || _sendingSos) return;

    await WatchVoiceListener.shared.stop();
    if (!mounted) return;
    setState(() {
      _sendingSos = true;
      _voiceState = _WatchVoiceState.speakingFeedback;
      _errorText = null;
      _infoText = null;
      _headlineText = triggerSource == 'NO_RESPONSE'
          ? 'KHÔNG PHẢN HỒI'
          : 'ĐANG PHÁT SOS...';
      _subText = spokenText != null
          ? 'Bác nói: "$spokenText"'
          : 'Đang gửi tín hiệu khẩn cấp tới Staff...';
    });
    // Phát ngay giọng nói trấn an song song với việc gửi cảnh báo SOS tới Staff & Người thân.
    final Future<void> speakFuture = WatchVoiceSpeaker.shared.speak(
      triggerSource == 'NO_RESPONSE'
          ? 'Chưa thấy phản hồi, đã gửi cảnh báo tới nhân viên trực và người thân!'
          : 'Đã gửi tín hiệu cấp cứu tới nhân viên trực và người thân, bác giữ bình tĩnh nhé!',
    );
    try {
      final EmergencyAlertResult res = await _emergencyService.triggerSosAlert(
        elderId: elder.id,
        triggerSource: triggerSource,
        watchVoiceAsked: watchVoiceAsked,
        elderRespondedOnWatch: false,
        description: spokenText != null
            ? 'Người cao tuổi kêu cứu bằng giọng nói trên Đồng hồ: "$spokenText"'
            : null,
      );
      if (!mounted) return;
      setState(() {
        _lastAlert = res;
        _infoText = triggerSource == 'NO_RESPONSE'
            ? 'Đã gửi: Không phản hồi'
            : 'Đã phát SOS tới Staff & Người thân!';
      });
      await speakFuture;
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorText = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Lỗi mạng khi gửi SOS.');
    } finally {
      if (mounted) setState(() => _sendingSos = false);
      _enterIdleListening();
    }
  }

  /// UC-17: Xác minh 1 lần — tự đọc câu hỏi bằng TTS -> bíp -> tự mở Micro nghe trả lời (vẫn cho bấm nút dự phòng).
  Future<void> _handleHandsFreeVerification(
    PendingVerification pending, {
    int attempt = 1,
  }) async {
    final String key = _verificationKey(pending);
    _spokenVerificationKeys.add(key);

    await WatchVoiceListener.shared.stop();
    _idleRestartTimer?.cancel();
    if (!mounted) return;

    final String spokenQuestions = pending.questions.isNotEmpty
        ? pending.questions.join('. ')
        : 'Bác có đang ổn không? Hãy nói Tôi ổn hoặc Cần giúp.';

    setState(() {
      _voiceState = _WatchVoiceState.speakingVerify;
      _headlineText = 'Staff xác minh';
      _subText = spokenQuestions;
      _liveTranscript = '';
    });

    await WatchVoiceSpeaker.shared.speak(
      attempt == 1
          ? spokenQuestions
          : 'Bác nói rõ hơn giúp cháu, bác đang ổn hay cần giúp đỡ ạ?',
    );
    if (_disposed || !mounted) return;
    if (_pendingVerification == null) {
      _enterIdleListening();
      return;
    }

    await WatchAudioClipPlayer.shared.playBeep();
    await Future<void>.delayed(const Duration(milliseconds: 350));
    if (_disposed || !mounted) return;
    if (_pendingVerification == null) {
      _enterIdleListening();
      return;
    }

    const int listenSeconds = 15;
    setState(() {
      _voiceState = _WatchVoiceState.listeningVerify;
      _verifySecondsLeft = listenSeconds;
      _headlineText = 'Mời bác trả lời...';
      _subText = spokenQuestions;
    });

    final Completer<String?> replyCompleter = Completer<String?>();
    _verifyCountdownTimer?.cancel();
    _verifyCountdownTimer = Timer.periodic(const Duration(seconds: 1), (Timer t) {
      if (_disposed || !mounted || _pendingVerification == null) {
        t.cancel();
        if (!replyCompleter.isCompleted) replyCompleter.complete(null);
        return;
      }
      final int next = (_verifySecondsLeft ?? 1) - 1;
      if (next <= 0) {
        t.cancel();
        if (!replyCompleter.isCompleted) replyCompleter.complete(null);
      } else {
        setState(() => _verifySecondsLeft = next);
      }
    });

    final bool started = await WatchVoiceListener.shared.listen(
      listenFor: const Duration(seconds: listenSeconds),
      pauseFor: const Duration(milliseconds: 2500),
      onPartial: (String partial) {
        if (!mounted) return;
        setState(() => _liveTranscript = partial);
        final WatchVerifyIntent quick =
            WatchVoiceIntent.classifyVerificationReply(partial);
        if (quick != WatchVerifyIntent.unknown && !replyCompleter.isCompleted) {
          replyCompleter.complete(partial);
        }
      },
      onResult: (String finalText) {
        if (!replyCompleter.isCompleted) replyCompleter.complete(finalText);
      },
      onDone: () {
        if (!replyCompleter.isCompleted) {
          replyCompleter.complete(_liveTranscript.isNotEmpty ? _liveTranscript : null);
        }
      },
      onError: () {
        if (!replyCompleter.isCompleted) replyCompleter.complete(null);
      },
    );

    if (!started) {
      _verifyCountdownTimer?.cancel();
      if (mounted) {
        setState(() {
          _verifySecondsLeft = null;
          _voiceState = _WatchVoiceState.idleListening;
          _headlineText = 'Staff xác minh';
        });
      }
      return;
    }

    final String? replyText = await replyCompleter.future.timeout(
      const Duration(seconds: listenSeconds + 2),
      onTimeout: () => _liveTranscript.isNotEmpty ? _liveTranscript : null,
    );
    _verifyCountdownTimer?.cancel();
    await WatchVoiceListener.shared.stop();
    if (_disposed || !mounted) return;
    if (_pendingVerification == null) {
      _enterIdleListening();
      return;
    }

    if (replyText == null || replyText.trim().isEmpty) {
      if (attempt == 1) {
        await _handleHandsFreeVerification(pending, attempt: 2);
        return;
      }
      await _replyVerification(
        'NO_REPLY',
        customReplyText: 'Người cao tuổi không phản hồi qua giọng nói trên đồng hồ.',
      );
      return;
    }

    final WatchVerifyIntent intent =
        WatchVoiceIntent.classifyVerificationReply(replyText);
    if (intent == WatchVerifyIntent.safe) {
      await _replyVerification(
        'SAFE',
        customReplyText: 'Bác trả lời bằng giọng nói: "$replyText"',
      );
    } else if (intent == WatchVerifyIntent.needHelp) {
      await _replyVerification(
        'NEED_HELP',
        customReplyText: 'Bác kêu cứu bằng giọng nói: "$replyText"',
      );
    } else if (attempt == 1) {
      await _handleHandsFreeVerification(pending, attempt: 2);
    } else {
      await _replyVerification(
        'NEED_HELP',
        customReplyText: 'Bác phản hồi chưa rõ trên đồng hồ: "$replyText"',
      );
    }
  }

  Future<void> _replyVerification(
    String outcome, {
    String? customReplyText,
  }) async {
    final PendingVerification? pending = _pendingVerification;
    if (pending == null || _replyingVerification) return;

    _verifyCountdownTimer?.cancel();
    await WatchVoiceListener.shared.stop();
    await WatchVoiceSpeaker.shared.stop();
    if (!mounted) return;

    setState(() {
      _replyingVerification = true;
      _verifySecondsLeft = null;
      _errorText = null;
      _voiceState = _WatchVoiceState.speakingFeedback;
    });
    try {
      await _emergencyService.replyVoiceVerification(
        alertId: pending.alertId,
        outcome: outcome,
        replyText: customReplyText ??
            (outcome == 'SAFE'
                ? 'Tôi ổn (xác nhận từ Đồng hồ CareNest)'
                : outcome == 'NO_REPLY'
                    ? 'Không phản hồi trên đồng hồ'
                    : 'Tôi cần giúp đỡ khẩn cấp! (từ Đồng hồ CareNest)'),
      );
      if (!mounted) return;
      setState(() {
        _pendingVerification = null;
        _infoText = outcome == 'SAFE'
            ? 'Đã gửi: TÔI ỔN'
            : outcome == 'NO_REPLY'
                ? 'Đã báo: Không phản hồi'
                : 'Đã gửi: CẦN GIÚP KHẨN CẤP!';
      });
      await WatchVoiceSpeaker.shared.speak(
        outcome == 'SAFE'
            ? 'Đã báo với nhân viên trực là bác đang ổn.'
            : 'Đã báo khẩn cấp, nhân viên trực sẽ hỗ trợ bác ngay!',
      );
      await _pollSilently();
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorText = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không gửi được phản hồi.');
    } finally {
      if (mounted) setState(() => _replyingVerification = false);
      _enterIdleListening();
    }
  }

  /// UC-23: Tự động phát duy nhất giọng đọc của hệ thống (TTS) cho lời Staff -> Đợi đọc xong -> Bíp -> Tự mở Micro thu lời bác trả lời.
  Future<void> _handleStaffVoiceMessageIfNew(
    VoiceSupportSessionModel session,
  ) async {
    final List<VoiceSupportMessageModel> staffMsgs = session.messages
        .where((VoiceSupportMessageModel m) => m.senderRole == 'STAFF')
        .toList();
    if (staffMsgs.isEmpty) return;
    final VoiceSupportMessageModel latest = staffMsgs.last;
    if (latest.id.isEmpty || _playedVoiceMessageIds.contains(latest.id)) return;
    _playedVoiceMessageIds.add(latest.id);

    final int seq = ++_staffVoicePlaySeq;
    try {
      await WatchVoiceListener.shared.stop();
      await WatchAudioClipPlayer.shared.stop();
      await WatchVoiceSpeaker.shared.stop();
      _idleRestartTimer?.cancel();
      if (_disposed || !mounted || seq != _staffVoicePlaySeq) return;

      setState(() {
        _voiceState = _WatchVoiceState.playingStaffVoice;
        _headlineText = 'Staff đang nói...';
        _subText = latest.messageText;
        _liveTranscript = '';
      });

      // Chỉ phát duy nhất 1 giọng đọc của hệ thống (TTS), không phát chồng file ghi âm WAV.
      if (latest.messageText.trim().isNotEmpty) {
        await WatchVoiceSpeaker.shared.speak(latest.messageText.trim());
      }
      if (_disposed || !mounted || seq != _staffVoicePlaySeq) return;

      await WatchAudioClipPlayer.shared.playBeep();
      await Future<void>.delayed(const Duration(milliseconds: 350));
      if (_disposed || !mounted || seq != _staffVoicePlaySeq) return;

      setState(() {
        _voiceState = _WatchVoiceState.listeningStaffReply;
        _headlineText = 'Mời bác nói lại...';
        _subText = 'Nói tự nhiên, đồng hồ sẽ tự gửi cho Staff';
        _liveTranscript = '';
      });

      final Completer<String?> replyCompleter = Completer<String?>();
      final bool started = await WatchVoiceListener.shared.listen(
        listenFor: const Duration(seconds: 15),
        pauseFor: const Duration(milliseconds: 2500),
        onPartial: (String partial) {
          if (!mounted) return;
          setState(() => _liveTranscript = partial);
        },
        onResult: (String finalText) {
          if (!replyCompleter.isCompleted) replyCompleter.complete(finalText);
        },
        onDone: () {
          if (!replyCompleter.isCompleted) {
            replyCompleter.complete(_liveTranscript.isNotEmpty ? _liveTranscript : null);
          }
        },
        onError: () {
          if (!replyCompleter.isCompleted) replyCompleter.complete(null);
        },
      );

      if (started) {
        final String? elderReply = await replyCompleter.future.timeout(
          const Duration(seconds: 16),
          onTimeout: () => _liveTranscript.isNotEmpty ? _liveTranscript : null,
        );
        await WatchVoiceListener.shared.stop();
        if (_disposed || !mounted) return;
        if (elderReply != null && elderReply.trim().isNotEmpty) {
          try {
            await _emergencyService.sendVoiceSupportMessage(
              sessionId: session.id,
              messageText: elderReply.trim(),
            );
            if (WatchVoiceIntent.isEndVoiceSupportPhrase(elderReply)) {
              await _emergencyService.endVoiceSupport(
                sessionId: session.id,
                summaryNote: 'Người cao tuổi nói kết thúc: "$elderReply"',
              );
              if (mounted) setState(() => _activeVoiceSupport = null);
            }
          } catch (_) {}
        }
      }
    } finally {
      if (!_disposed && mounted && seq == _staffVoicePlaySeq) {
        _enterIdleListening();
      }
    }
  }

  void _logout() {
    _pollTimer?.cancel();
    _idleRestartTimer?.cancel();
    _verifyCountdownTimer?.cancel();
    unawaited(WatchVoiceListener.shared.stop());
    unawaited(WatchAudioClipPlayer.shared.stop());
    unawaited(WatchVoiceSpeaker.shared.stop());
    _vitalController.reset();
    _authService.logout();
    unawaited(MobileSessionCache.instance.clear());
    setState(() {
      _elders = <ElderSummary>[];
      _selectedElder = null;
      _lastAlert = null;
      _pendingVerification = null;
      _activeVoiceSupport = null;
      _verifySecondsLeft = null;
      _infoText = null;
      _errorText = null;
      _pageIndex = 0;
    });
  }

  void _goToPage(int index) {
    if (_pageController.hasClients) {
      _pageController.animateToPage(
        index,
        duration: const Duration(milliseconds: 220),
        curve: Curves.easeOut,
      );
    }
  }

  String _clockNow() {
    final DateTime now = DateTime.now();
    return '${now.hour.toString().padLeft(2, '0')}:${now.minute.toString().padLeft(2, '0')}';
  }

  @override
  Widget build(BuildContext context) {
    final bool connected =
        ApiClient.instance.isAuthenticated && _selectedElder != null;
    final bool isSosActive = (_lastAlert?.isDispatched115 ?? false) ||
        _pendingVerification != null ||
        _voiceState == _WatchVoiceState.speakingFeedback ||
        _voiceState == _WatchVoiceState.listeningVerify;
    final Color ringColor = !connected
        ? const Color(0xFF2D6A62)
        : isSosActive
            ? const Color(0xFFDC2626)
            : (_isAudioBusy
                ? const Color(0xFFF43F5E)
                : const Color(0xFF2D6A62));

    return PopScope(
      canPop: false,
      child: MediaQuery(
        data: MediaQuery.of(context).copyWith(textScaler: TextScaler.noScaling),
        child: Scaffold(
        backgroundColor: const Color(0xFF080C0B),
        body: LayoutBuilder(
          builder: (BuildContext context, BoxConstraints constraints) {
            final double side = constraints.biggest.shortestSide;
            final bool compact = side < 240;
            // Hình vuông nội tiếp hình tròn: (1 - 1/√2)/2 ≈ 14.6% → dùng 15.5% để chữ không bao giờ bị cắt ở viền cong.
            final double safeInset = (side * 0.155).clamp(24.0, 44.0);
            final double safeSide = (side - safeInset * 2).clamp(110.0, 320.0);

            return Center(
              child: Container(
                width: side,
                height: side,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: const Color(0xFF0E1413),
                  border: Border.all(color: ringColor, width: compact ? 2.5 : 3.5),
                ),
                child: ClipOval(
                  child: !connected
                      ? _buildHungStyleLoginFace(compact, safeInset)
                      : Stack(
                          children: <Widget>[
                            PageView(
                              controller: _pageController,
                              physics: const ClampingScrollPhysics(),
                              onPageChanged: (int idx) {
                                setState(() => _pageIndex = idx);
                              },
                              children: <Widget>[
                                _buildHungStyleHeartFace(compact, safeInset, safeSide),
                                _buildHungStyleConversationFace(compact, safeInset, safeSide),
                                WatchVitalsFace(
                                  controller: _vitalController,
                                  diameter: side,
                                  onOpenSyncControls: () {
                                    final ElderSummary? elder = _selectedElder;
                                    if (elder != null) {
                                      unawaited(_vitalController.loadForElder(elder.id));
                                    }
                                  },
                                  onTriggerSos: () => unawaited(_sendSos()),
                                ),
                                _buildLogoutFace(compact, safeInset, safeSide),
                              ],
                            ),
                            Positioned(
                              bottom: compact ? 6 : 10,
                              left: 0,
                              right: 0,
                              child: Row(
                                mainAxisAlignment: MainAxisAlignment.center,
                                children: List<Widget>.generate(
                                  4,
                                  (int i) => GestureDetector(
                                    onTap: () => _goToPage(i),
                                    behavior: HitTestBehavior.opaque,
                                    child: Padding(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 4,
                                        vertical: 3,
                                      ),
                                      child: Container(
                                        width: _pageIndex == i ? 10 : 5,
                                        height: 5,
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
                          ],
                        ),
                ),
              ),
            );
          },
        ),
      ),
    ),
    );
  }

  /// Màn hình Đăng nhập Đồng hồ nằm gọn trong hình vuông an toàn nội tiếp mặt tròn.
  Widget _buildHungStyleLoginFace(bool compact, double safeInset) {
    return Padding(
      padding: EdgeInsets.all(safeInset),
      child: Center(
        child: SingleChildScrollView(
          physics: const BouncingScrollPhysics(),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: <Widget>[
              Icon(
                Icons.favorite_rounded,
                color: const Color(0xFFF43F5E),
                size: compact ? 18 : 24,
              ),
              const SizedBox(height: 3),
              FittedBox(
                fit: BoxFit.scaleDown,
                child: Text(
                  'CareNest Watch · Người cao tuổi',
                  style: TextStyle(
                    color: const Color(0xFF81D4C3),
                    fontWeight: FontWeight.w800,
                    fontSize: compact ? 9.5 : 11.5,
                  ),
                ),
              ),
              SizedBox(height: compact ? 5 : 7),
              SizedBox(
                height: compact ? 28 : 32,
                child: TextField(
                  controller: _phoneCtrl,
                  keyboardType: TextInputType.phone,
                  textAlign: TextAlign.center,
                  style: TextStyle(
                    color: Colors.white,
                    fontSize: compact ? 10 : 11.5,
                  ),
                  decoration: InputDecoration(
                    isDense: true,
                    contentPadding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 5,
                    ),
                    hintText: 'SĐT Người cao tuổi',
                    hintStyle: const TextStyle(color: Colors.white54, fontSize: 9.5),
                    filled: true,
                    fillColor: const Color(0xFF1A2524),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(14),
                      borderSide: const BorderSide(color: Color(0xFF2D6A62)),
                    ),
                    enabledBorder: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(14),
                      borderSide: const BorderSide(color: Color(0xFF2D6A62)),
                    ),
                  ),
                ),
              ),
              SizedBox(height: compact ? 5 : 7),
              SizedBox(
                width: double.infinity,
                height: compact ? 28 : 32,
                child: ElevatedButton(
                  onPressed: _connecting ? null : _connectWatch,
                  style: ElevatedButton.styleFrom(
                    backgroundColor: const Color(0xFF0F766E),
                    foregroundColor: Colors.white,
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    shape: const StadiumBorder(),
                  ),
                  child: _connecting
                      ? const SizedBox(
                          width: 13,
                          height: 13,
                          child: CircularProgressIndicator(
                            strokeWidth: 2,
                            color: Colors.white,
                          ),
                        )
                      : FittedBox(
                          fit: BoxFit.scaleDown,
                          child: Text(
                            'Kết nối Đồng hồ',
                            style: TextStyle(
                              fontSize: compact ? 10 : 11.5,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                ),
              ),
              if (_errorText != null) ...<Widget>[
                const SizedBox(height: 4),
                Text(
                  _errorText!,
                  textAlign: TextAlign.center,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(color: Color(0xFFFCA5A5), fontSize: 9),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  /// Page 0 — Mặt chính chuẩn nhánh Hung nằm gọn trong hình vuông an toàn nội tiếp (0 tràn, 0 cắt chữ).
  Widget _buildHungStyleHeartFace(
    bool compact,
    double safeInset,
    double safeSide,
  ) {
    final bool isDispatched = _lastAlert?.isDispatched115 ?? false;
    final bool isProcessing =
        !isDispatched && _lastAlert?.alertStatus == 'PROCESSING';
    final String? ackStaffName =
        _lastAlert?.acknowledgedByStaffName ?? _lastAlert?.assignedStaffName;
    final bool activeWave = _isAudioBusy;
    final double heartSize = (safeSide * (activeWave ? 0.38 : 0.34)).clamp(42.0, 66.0);

    return Padding(
      padding: EdgeInsets.fromLTRB(
        safeInset,
        safeInset * 0.85,
        safeInset,
        safeInset * 0.95,
      ),
      child: Center(
        child: SingleChildScrollView(
          physics: const BouncingScrollPhysics(),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: <Widget>[
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                mainAxisSize: MainAxisSize.min,
                children: <Widget>[
                  Container(
                    width: 6,
                    height: 6,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: isDispatched
                          ? const Color(0xFFEF4444)
                          : const Color(0xFF22C55E),
                    ),
                  ),
                  const SizedBox(width: 4),
                  Flexible(
                    child: GestureDetector(
                      onLongPress: _logout,
                      onTap: _elders.length > 1
                          ? () {
                              final int idx = _elders.indexWhere(
                                (ElderSummary e) => e.id == _selectedElder?.id,
                              );
                              final ElderSummary next =
                                  _elders[(idx + 1) % _elders.length];
                              setState(() {
                                _selectedElder = next;
                                _lastAlert = null;
                                _pendingVerification = null;
                                _activeVoiceSupport = null;
                              });
                              unawaited(_pollSilently());
                              unawaited(_vitalController.loadForElder(next.id));
                            }
                          : null,
                      child: Text(
                        _selectedElder?.fullName ?? 'CareNest',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: const Color(0xFF81D4C3),
                          fontWeight: FontWeight.w700,
                          fontSize: compact ? 9 : 11,
                        ),
                      ),
                    ),
                  ),
                ],
              ),
              Text(
                _clockNow(),
                style: TextStyle(
                  color: Colors.white,
                  fontWeight: FontWeight.w800,
                  fontSize: compact ? 15 : 21,
                  height: 1.1,
                ),
              ),
              SizedBox(height: compact ? 5 : 7),

              // Trái tim Hồng (chạm SOS; đồng thời luôn nghe giọng nói "Cứu tôi")
              GestureDetector(
                onTap: _sendingSos ? null : () => unawaited(_sendSos()),
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 140),
                  width: heartSize,
                  height: heartSize,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: activeWave
                        ? const Color(0xFF5A1624)
                        : const Color(0xFF2B171C),
                    border: Border.all(
                      color: const Color(0xFFF43F5E),
                      width: activeWave ? 2.5 : 2,
                    ),
                    boxShadow: <BoxShadow>[
                      BoxShadow(
                        color: activeWave
                            ? const Color(0x88F43F5E)
                            : const Color(0x44F43F5E),
                        blurRadius: activeWave ? 12 : 8,
                        spreadRadius: 1,
                      ),
                    ],
                  ),
                  child: Center(
                    child: _sendingSos
                        ? const SizedBox(
                            width: 16,
                            height: 16,
                            child: CircularProgressIndicator(
                              strokeWidth: 2,
                              color: Color(0xFFFCA5A5),
                            ),
                          )
                        : FittedBox(
                            fit: BoxFit.scaleDown,
                            child: Column(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: <Widget>[
                                Icon(
                                  activeWave
                                      ? Icons.graphic_eq_rounded
                                      : Icons.favorite_rounded,
                                  color: const Color(0xFFF43F5E),
                                  size: compact ? 18 : 24,
                                ),
                                Text(
                                  'SOS',
                                  style: TextStyle(
                                    color: Colors.white,
                                    fontWeight: FontWeight.w900,
                                    fontSize: compact ? 8.5 : 10,
                                  ),
                                ),
                              ],
                            ),
                          ),
                  ),
                ),
              ),
              SizedBox(height: compact ? 4 : 6),

              Text(
                _errorText ??
                    _infoText ??
                    (isDispatched
                        ? 'Đã gọi cấp cứu 115!'
                        : isProcessing
                            ? (ackStaffName != null && ackStaffName.isNotEmpty
                                ? '$ackStaffName đã tiếp nhận'
                                : 'Nhân viên trực đã tiếp nhận')
                            : _headlineText),
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: isDispatched || _errorText != null
                      ? const Color(0xFFFCA5A5)
                      : isProcessing
                          ? const Color(0xFF86EFAC)
                          : const Color(0xFFB5CEC9),
                  fontWeight: (isDispatched || isProcessing)
                      ? FontWeight.w700
                      : FontWeight.w500,
                  fontSize: compact ? 8.5 : 10,
                ),
              ),
              if (_pendingVerification != null) ...<Widget>[
                const SizedBox(height: 5),
                GestureDetector(
                  onTap: _replyingVerification
                      ? null
                      : () => unawaited(_replyVerification('SAFE')),
                  child: Container(
                    padding: EdgeInsets.symmetric(
                      horizontal: compact ? 10 : 14,
                      vertical: compact ? 3 : 4,
                    ),
                    decoration: BoxDecoration(
                      color: const Color(0xFF14532D),
                      borderRadius: BorderRadius.circular(14),
                      border: Border.all(color: const Color(0xFF22C55E)),
                    ),
                    child: FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text(
                        _verifySecondsLeft != null
                            ? 'TÔI ỔN (${_verifySecondsLeft}s)'
                            : 'Xác nhận TÔI ỔN',
                        style: TextStyle(
                          color: const Color(0xFF86EFAC),
                          fontWeight: FontWeight.w800,
                          fontSize: compact ? 8.5 : 9.5,
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  /// Page 3 — Màn hình Đăng xuất riêng biệt, chỉ hiển thị nút icon đăng xuất ở giữa mặt đồng hồ.
  Widget _buildLogoutFace(
    bool compact,
    double safeInset,
    double safeSide,
  ) {
    final double btnSize = (safeSide * 0.44).clamp(48.0, 74.0);
    return Padding(
      padding: EdgeInsets.all(safeInset),
      child: Center(
        child: GestureDetector(
          onTap: _logout,
          child: Tooltip(
            message: 'Đăng xuất',
            child: Container(
              width: btnSize,
              height: btnSize,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: const Color(0xFF2A1418),
                border: Border.all(color: const Color(0xFFF43F5E), width: 2),
                boxShadow: const <BoxShadow>[
                  BoxShadow(
                    color: Color(0x44F43F5E),
                    blurRadius: 10,
                    spreadRadius: 1,
                  ),
                ],
              ),
              child: Icon(
                Icons.logout_rounded,
                color: const Color(0xFFFCA5A5),
                size: compact ? 22 : 30,
              ),
            ),
          ),
        ),
      ),
    );
  }

  /// Page 1 — Mặt Xác minh 1x (UC-17) & Thoại 2 chiều với Staff (UC-23) nằm gọn trong hình vuông an toàn nội tiếp.
  Widget _buildHungStyleConversationFace(
    bool compact,
    double safeInset,
    double safeSide,
  ) {
    final PendingVerification? pending = _pendingVerification;
    final VoiceSupportSessionModel? voice = _activeVoiceSupport;
    final bool isUrgent = pending != null ||
        _voiceState == _WatchVoiceState.speakingFeedback ||
        _voiceState == _WatchVoiceState.listeningVerify;
    final bool activeWave = _isAudioBusy;
    final double greenHeartSize = (safeSide * 0.28).clamp(32.0, 48.0);

    final String title = pending != null
        ? 'Staff xác minh'
        : (voice != null ? _headlineText : 'CareNest Thoại');
    final String bodyText = pending != null
        ? (pending.questions.isNotEmpty
            ? pending.questions.join('\n')
            : 'Bác có đang ổn không?')
        : _subText;

    return Padding(
      padding: EdgeInsets.fromLTRB(
        safeInset,
        safeInset * 0.85,
        safeInset,
        safeInset * 0.95,
      ),
      child: Column(
        children: <Widget>[
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(
              title,
              maxLines: 1,
              style: TextStyle(
                color: isUrgent
                    ? const Color(0xFFFDE68A)
                    : const Color(0xFF81D4C3),
                fontWeight: FontWeight.w800,
                fontSize: compact ? 10 : 12,
              ),
            ),
          ),
          const SizedBox(height: 4),
          Expanded(
            child: SingleChildScrollView(
              physics: const BouncingScrollPhysics(),
              child: Column(
                children: <Widget>[
                  if (_liveTranscript.isNotEmpty) ...<Widget>[
                    Text(
                      '"$_liveTranscript"',
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        color: const Color(0xFF9FB4B0),
                        fontStyle: FontStyle.italic,
                        fontSize: compact ? 8.5 : 10.5,
                      ),
                    ),
                    const SizedBox(height: 3),
                  ],
                  Text(
                    bodyText,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: Colors.white,
                      fontSize: compact ? 9.5 : 11.5,
                      height: 1.25,
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 5),
          if (pending != null)
            Row(
              children: <Widget>[
                Expanded(
                  child: SizedBox(
                    height: compact ? 24 : 28,
                    child: ElevatedButton(
                      onPressed: _replyingVerification
                          ? null
                          : () => unawaited(_replyVerification('SAFE')),
                      style: ElevatedButton.styleFrom(
                        backgroundColor: const Color(0xFF16A34A),
                        foregroundColor: Colors.white,
                        padding: const EdgeInsets.symmetric(horizontal: 4),
                        shape: const StadiumBorder(),
                      ),
                      child: const FittedBox(
                        fit: BoxFit.scaleDown,
                        child: Text(
                          'TÔI ỔN',
                          style: TextStyle(fontSize: 9, fontWeight: FontWeight.w800),
                        ),
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 4),
                Expanded(
                  child: SizedBox(
                    height: compact ? 24 : 28,
                    child: ElevatedButton(
                      onPressed: _replyingVerification
                          ? null
                          : () => unawaited(_replyVerification('NEED_HELP')),
                      style: ElevatedButton.styleFrom(
                        backgroundColor: const Color(0xFFDC2626),
                        foregroundColor: Colors.white,
                        padding: const EdgeInsets.symmetric(horizontal: 4),
                        shape: const StadiumBorder(),
                      ),
                      child: const FittedBox(
                        fit: BoxFit.scaleDown,
                        child: Text(
                          'CẦN GIÚP',
                          style: TextStyle(fontSize: 9, fontWeight: FontWeight.w800),
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            )
          else
            AnimatedContainer(
              duration: const Duration(milliseconds: 140),
              width: greenHeartSize,
              height: greenHeartSize,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: activeWave
                    ? const Color(0xFF065F46)
                    : const Color(0xFF10372E),
                border: Border.all(
                  color: const Color(0xFF22C55E),
                  width: activeWave ? 2.5 : 2,
                ),
                boxShadow: <BoxShadow>[
                  BoxShadow(
                    color: activeWave
                        ? const Color(0x8822C55E)
                        : const Color(0x4422C55E),
                    blurRadius: activeWave ? 12 : 6,
                    spreadRadius: 1,
                  ),
                ],
              ),
              child: Center(
                child: _verifySecondsLeft != null
                    ? Text(
                        '${_verifySecondsLeft}s',
                        style: TextStyle(
                          color: Colors.white,
                          fontWeight: FontWeight.w800,
                          fontSize: compact ? 9.5 : 12,
                        ),
                      )
                    : Icon(
                        activeWave
                            ? Icons.graphic_eq_rounded
                            : Icons.favorite_rounded,
                        color: const Color(0xFF22C55E),
                        size: compact ? 16 : 22,
                      ),
              ),
            ),
        ],
      ),
    );
  }
}
