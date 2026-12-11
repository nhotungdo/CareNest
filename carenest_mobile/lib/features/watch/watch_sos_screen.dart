import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/auth/auth_service.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';
import 'package:carenest_mobile/features/watch/watch_vital_service.dart';
import 'package:carenest_mobile/features/watch/watch_vitals_face.dart';

/// Giao diện Đồng hồ CareNest responsive chuẩn hình vuông nội tiếp cho Wear OS Small Round.
/// Hỗ trợ đầy đủ: SOS 1 chạm, Hỏi thăm 10s, nhận & phản hồi câu hỏi xác minh 1 lần từ Staff Web,
/// và hiển thị cảnh báo đã điều phối cấp cứu 115.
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

  final TextEditingController _phoneCtrl =
      TextEditingController(text: '0912345678');
  final TextEditingController _passwordCtrl =
      TextEditingController(text: '12345678');

  bool _connecting = false;
  bool _sendingSos = false;
  bool _refreshing = false;
  bool _replyingVerification = false;
  bool _callingVoiceSupport = false;
  String? _errorText;
  String? _infoText;

  List<ElderSummary> _elders = <ElderSummary>[];
  ElderSummary? _selectedElder;
  EmergencyAlertResult? _lastAlert;
  PendingVerification? _pendingVerification;
  VoiceSupportSessionModel? _activeVoiceSupport;

  late final WatchVitalController _vitalController = WatchVitalController(
    onViolationAlertCreated: () => unawaited(_refreshStatus()),
  );
  final PageController _pageController = PageController(initialPage: 0);
  int _pageIndex = 0;

  Timer? _checkTimer;
  Timer? _pollTimer;
  int? _checkSecondsLeft;

  @override
  void initState() {
    super.initState();
    if (ApiClient.instance.isAuthenticated) {
      _loadEldersAndLatest();
    }
  }

  @override
  void dispose() {
    _checkTimer?.cancel();
    _pollTimer?.cancel();
    _pageController.dispose();
    _vitalController.dispose();
    _phoneCtrl.dispose();
    _passwordCtrl.dispose();
    super.dispose();
  }

  void _startPolling() {
    _pollTimer?.cancel();
    if (!widget.enablePolling) return;
    _pollTimer = Timer.periodic(const Duration(seconds: 3), (_) {
      if (!mounted || _selectedElder == null || _replyingVerification) return;
      _pollSilently();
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
      if (pending != null && _pageIndex != 2) {
        _goToPage(2);
      }
    } catch (_) {
      // Bỏ qua lỗi mạng tạm thời trong vòng polling nền
    }
  }

  Future<void> _connectWatch() async {
    FocusScope.of(context).unfocus();
    setState(() {
      _connecting = true;
      _errorText = null;
      _infoText = null;
    });
    try {
      await _authService.login(
        phone: _phoneCtrl.text.trim(),
        password: _passwordCtrl.text,
      );
      await _loadEldersAndLatest();
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorText = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(
        () => _errorText = 'Không nối được Backend (:8080).',
      );
    } finally {
      if (mounted) setState(() => _connecting = false);
    }
  }

  Future<void> _loadEldersAndLatest() async {
    final List<ElderSummary> list = await _emergencyService.fetchMyElders();
    if (!mounted) return;
    if (list.isEmpty) {
      setState(() {
        _elders = <ElderSummary>[];
        _selectedElder = null;
        _pendingVerification = null;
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
    try {
      latest = await _emergencyService.fetchLatestAlert(chosen.id);
    } catch (_) {}
    try {
      pending = await _emergencyService.fetchPendingVerification(chosen.id);
    } catch (_) {}
    if (!mounted) return;
    setState(() {
      _elders = list;
      _selectedElder = chosen;
      _lastAlert = latest;
      _pendingVerification = pending;
      _errorText = null;
    });
    _startPolling();
    unawaited(_vitalController.loadForElder(chosen.id));
    if (pending != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _goToPage(2);
      });
    }
  }

  Future<void> _sendSos({
    String triggerSource = 'WATCH_SOS',
    bool watchVoiceAsked = false,
  }) async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null || _sendingSos) return;

    setState(() {
      _sendingSos = true;
      _errorText = null;
      _infoText = null;
    });
    try {
      final EmergencyAlertResult res = await _emergencyService.triggerSosAlert(
        elderId: elder.id,
        triggerSource: triggerSource,
        watchVoiceAsked: watchVoiceAsked,
        elderRespondedOnWatch: false,
      );
      if (!mounted) return;
      setState(() {
        _lastAlert = res;
        if (res.deduplicated) {
          _infoText = 'Gộp ×${res.occurrenceCount} (120s)';
        } else if (triggerSource == 'NO_RESPONSE') {
          _infoText = 'Đã gửi: Không phản hồi';
        } else {
          _infoText = 'Đã phát SOS tới Staff!';
        }
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorText = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Lỗi mạng khi gửi SOS.');
    } finally {
      if (mounted) setState(() => _sendingSos = false);
    }
  }

  Future<void> _replyVerification(String outcome) async {
    final PendingVerification? pending = _pendingVerification;
    if (pending == null || _replyingVerification) return;

    setState(() {
      _replyingVerification = true;
      _errorText = null;
    });
    try {
      await _emergencyService.replyVoiceVerification(
        alertId: pending.alertId,
        outcome: outcome,
        replyText: outcome == 'SAFE'
            ? 'Tôi ổn (bấm từ Đồng hồ Wear OS)'
            : 'Tôi cần giúp đỡ khẩn cấp! (bấm từ Đồng hồ Wear OS)',
      );
      if (!mounted) return;
      setState(() {
        _pendingVerification = null;
        _infoText = outcome == 'SAFE'
            ? 'Đã gửi: TÔI ỔN'
            : 'Đã gửi: CẦN GIÚP KHẨN CẤP!';
      });
      await _pollSilently();
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorText = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không gửi được phản hồi.');
    } finally {
      if (mounted) setState(() => _replyingVerification = false);
    }
  }

  Future<void> _refreshStatus() async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null || _refreshing) return;
    setState(() {
      _refreshing = true;
      _errorText = null;
    });
    try {
      final EmergencyAlertResult? latest =
          await _emergencyService.fetchLatestAlert(elder.id);
      final PendingVerification? pending =
          await _emergencyService.fetchPendingVerification(elder.id);
      if (!mounted) return;
      setState(() {
        _lastAlert = latest;
        _pendingVerification = pending;
        _infoText = pending != null
            ? 'Staff gửi câu hỏi xác minh!'
            : (latest == null ? 'Chưa có cảnh báo.' : latest.statusLabelVi);
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorText = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không tải được trạng thái.');
    } finally {
      if (mounted) setState(() => _refreshing = false);
    }
  }

  /// UC-23: Người cao tuổi chủ động gọi hỗ trợ giọng nói tới nhân viên trực.
  Future<void> _requestVoiceSupport() async {
    final ElderSummary? elder = _selectedElder;
    if (elder == null || _callingVoiceSupport) return;
    setState(() {
      _callingVoiceSupport = true;
      _errorText = null;
    });
    try {
      final VoiceSupportSessionModel session =
          await _emergencyService.requestVoiceSupport(
        elderId: elder.id,
        requestReason: 'Bác cần nói chuyện hỗ trợ với nhân viên trực từ Đồng hồ.',
      );
      if (!mounted) return;
      setState(() {
        _activeVoiceSupport = session;
        _infoText = session.statusLabelVi;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorText = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không gọi được hỗ trợ giọng nói.');
    } finally {
      if (mounted) setState(() => _callingVoiceSupport = false);
    }
  }

  Future<void> _sendWatchVoiceReply(String text) async {
    final VoiceSupportSessionModel? session = _activeVoiceSupport;
    if (session == null || _callingVoiceSupport) return;
    setState(() {
      _callingVoiceSupport = true;
      _errorText = null;
    });
    try {
      final VoiceSupportSessionModel updated =
          await _emergencyService.sendVoiceSupportMessage(
        sessionId: session.id,
        messageText: text,
      );
      if (!mounted) return;
      setState(() {
        _activeVoiceSupport = updated;
        _infoText = 'Đã gửi lời thoại tới Staff.';
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không gửi được lời thoại.');
    } finally {
      if (mounted) setState(() => _callingVoiceSupport = false);
    }
  }

  Future<void> _endWatchVoiceSupport() async {
    final VoiceSupportSessionModel? session = _activeVoiceSupport;
    if (session == null || _callingVoiceSupport) return;
    setState(() {
      _callingVoiceSupport = true;
      _errorText = null;
    });
    try {
      await _emergencyService.endVoiceSupport(
        sessionId: session.id,
        cancelled: session.isRequested,
        summaryNote: session.isRequested
            ? 'Người cao tuổi hủy gọi từ Đồng hồ.'
            : 'Người cao tuổi kết thúc cuộc gọi hỗ trợ.',
      );
      if (!mounted) return;
      setState(() {
        _activeVoiceSupport = null;
        _infoText = 'Đã kết thúc gọi hỗ trợ Staff.';
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không kết thúc được phiên hỗ trợ.');
    } finally {
      if (mounted) setState(() => _callingVoiceSupport = false);
    }
  }

  void _startVoiceCheckCountdown() {
    _checkTimer?.cancel();
    setState(() {
      _checkSecondsLeft = 10;
      _errorText = null;
      _infoText = 'Bấm "TÔI ỔN" để hủy';
    });
    _checkTimer = Timer.periodic(const Duration(seconds: 1), (Timer t) {
      if (!mounted) {
        t.cancel();
        return;
      }
      final int left = (_checkSecondsLeft ?? 1) - 1;
      if (left <= 0) {
        t.cancel();
        setState(() => _checkSecondsLeft = null);
        _sendSos(triggerSource: 'NO_RESPONSE', watchVoiceAsked: true);
      } else {
        setState(() => _checkSecondsLeft = left);
      }
    });
  }

  void _confirmImOkay() {
    _checkTimer?.cancel();
    setState(() {
      _checkSecondsLeft = null;
      _infoText = 'Đã xác nhận an toàn';
    });
  }

  void _logout() {
    _checkTimer?.cancel();
    _pollTimer?.cancel();
    _vitalController.reset();
    _authService.logout();
    setState(() {
      _elders = <ElderSummary>[];
      _selectedElder = null;
      _lastAlert = null;
      _pendingVerification = null;
      _checkSecondsLeft = null;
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

  Future<void> _triggerDistressFromVitals() async {
    _goToPage(2);
    await _sendSos();
  }

  @override
  Widget build(BuildContext context) {
    final bool connected =
        ApiClient.instance.isAuthenticated && _selectedElder != null;

    return MediaQuery(
      // Giữ tỉ lệ chữ ổn định trên đồng hồ tròn nhỏ để không tràn khung
      data: MediaQuery.of(context).copyWith(textScaler: TextScaler.noScaling),
      child: Scaffold(
        backgroundColor: const Color(0xFF0B1315),
        body: SafeArea(
          child: LayoutBuilder(
            builder: (BuildContext context, BoxConstraints constraints) {
              final double diameter =
                  math.min(constraints.maxWidth, constraints.maxHeight);
              // Vùng an toàn hình vuông nội tiếp đường tròn: (1 - 1/√2)/2 ≈ 14.6% đường kính
              final double safeInset = (diameter * 0.146).clamp(14.0, 34.0);
              final double safeSide = math.max(110.0, diameter - safeInset * 2);
              final bool compact = diameter <= 215;

              if (!connected) {
                return SingleChildScrollView(
                  physics: const BouncingScrollPhysics(),
                  padding: EdgeInsets.symmetric(
                    horizontal: safeInset,
                    vertical: safeInset,
                  ),
                  child: ConstrainedBox(
                    constraints: BoxConstraints(
                      minWidth: safeSide,
                      minHeight: safeSide,
                    ),
                    child: Center(
                      child: _buildWatchLoginFace(safeSide, compact),
                    ),
                  ),
                );
              }

              return Stack(
                children: <Widget>[
                  Positioned.fill(
                    child: PageView(
                      controller: _pageController,
                      onPageChanged: (int idx) {
                        setState(() => _pageIndex = idx);
                      },
                      children: <Widget>[
                        WatchVitalsFace(
                          controller: _vitalController,
                          diameter: diameter,
                          onOpenSyncControls: () => _goToPage(1),
                          onTriggerSos: () =>
                              unawaited(_triggerDistressFromVitals()),
                        ),
                        WatchVitalSyncFace(
                          controller: _vitalController,
                          diameter: diameter,
                          onRefreshWatch: () {
                            final ElderSummary? elder = _selectedElder;
                            if (elder != null) {
                              unawaited(_vitalController.loadForElder(elder.id));
                            }
                          },
                        ),
                        SingleChildScrollView(
                          physics: const BouncingScrollPhysics(),
                          padding: EdgeInsets.symmetric(
                            horizontal: safeInset,
                            vertical: safeInset,
                          ),
                          child: ConstrainedBox(
                            constraints: BoxConstraints(
                              minWidth: safeSide,
                              minHeight: safeSide,
                            ),
                            child: Center(
                              child: _buildWatchSosFace(safeSide, compact),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                  Positioned(
                    top: 6,
                    left: 0,
                    right: 0,
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: List<Widget>.generate(3, (int idx) {
                        final bool active = idx == _pageIndex;
                        return GestureDetector(
                          onTap: () => _goToPage(idx),
                          child: Container(
                            margin: const EdgeInsets.symmetric(horizontal: 3),
                            width: active ? 10 : 5,
                            height: 4.5,
                            decoration: BoxDecoration(
                              color: active
                                  ? const Color(0xFF7AE5D3)
                                  : Colors.white24,
                              borderRadius: BorderRadius.circular(99),
                            ),
                          ),
                        );
                      }),
                    ),
                  ),
                ],
              );
            },
          ),
        ),
      ),
    );
  }

  Widget _buildWatchLoginFace(double safeSide, bool compact) {
    final double gap = compact ? 5 : 8;
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(
          Icons.watch_rounded,
          color: const Color(0xFF2DD4BF),
          size: compact ? 18 : 22,
        ),
        SizedBox(height: compact ? 2 : 4),
        FittedBox(
          fit: BoxFit.scaleDown,
          child: Text(
            'CareNest Watch',
            style: TextStyle(
              color: Colors.white,
              fontSize: compact ? 11.5 : 13,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
        SizedBox(height: gap),
        SizedBox(
          height: compact ? 28 : 32,
          child: TextField(
            controller: _phoneCtrl,
            keyboardType: TextInputType.phone,
            style: TextStyle(
              color: Colors.white,
              fontSize: compact ? 10.5 : 11.5,
            ),
            textAlign: TextAlign.center,
            decoration: InputDecoration(
              isDense: true,
              contentPadding: EdgeInsets.symmetric(
                horizontal: 8,
                vertical: compact ? 5 : 6,
              ),
              hintText: 'Số điện thoại',
              hintStyle: const TextStyle(color: Colors.white54, fontSize: 10),
              filled: true,
              fillColor: const Color(0xFF17252A),
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(14),
                borderSide: const BorderSide(color: Color(0xFF2DD4BF)),
              ),
              enabledBorder: OutlineInputBorder(
                borderRadius: BorderRadius.circular(14),
                borderSide: const BorderSide(color: Color(0xFF2DD4BF)),
              ),
            ),
          ),
        ),
        SizedBox(height: gap),
        SizedBox(
          width: double.infinity,
          height: compact ? 30 : 34,
          child: ElevatedButton(
            onPressed: _connecting ? null : _connectWatch,
            style: ElevatedButton.styleFrom(
              backgroundColor: AppColors.primary,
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
                        fontSize: compact ? 10.5 : 11.5,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
          ),
        ),
        if (_errorText != null) ...[
          const SizedBox(height: 5),
          Text(
            _errorText!,
            textAlign: TextAlign.center,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(color: Color(0xFFFCA5A5), fontSize: 9.5),
          ),
        ],
      ],
    );
  }

  /// Khối xác minh 1 lần hiển thị gọn trong hình vuông nội tiếp đồng hồ tròn nhỏ.
  Widget _buildVerificationPrompt(PendingVerification pending, bool compact) {
    final String mainQuestion = pending.questions.isNotEmpty
        ? pending.questions.first
        : 'Bác có đang ổn không?';
    return Container(
      width: double.infinity,
      padding: EdgeInsets.all(compact ? 6 : 8),
      decoration: BoxDecoration(
        color: const Color(0xFF1E293B),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: const Color(0xFFF59E0B), width: 1.4),
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(
                Icons.record_voice_over_rounded,
                color: Color(0xFFFDE68A),
                size: 13,
              ),
              const SizedBox(width: 4),
              Flexible(
                child: Text(
                  'Staff xác minh',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: const Color(0xFFFDE68A),
                    fontSize: compact ? 9.5 : 10.5,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 4),
          Text(
            mainQuestion,
            textAlign: TextAlign.center,
            maxLines: 3,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: Colors.white,
              fontSize: compact ? 9.5 : 10.5,
              fontWeight: FontWeight.w600,
              height: 1.25,
            ),
          ),
          if (pending.questions.length > 1) ...[
            const SizedBox(height: 2),
            Text(
              pending.questions[1],
              textAlign: TextAlign.center,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: const TextStyle(
                color: Color(0xFFCBD5E1),
                fontSize: 8.5,
              ),
            ),
          ],
          const SizedBox(height: 6),
          Row(
            children: [
              Expanded(
                child: SizedBox(
                  height: compact ? 28 : 32,
                  child: ElevatedButton(
                    onPressed: _replyingVerification
                        ? null
                        : () => _replyVerification('SAFE'),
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
                        style: TextStyle(
                          fontSize: 9.5,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 5),
              Expanded(
                child: SizedBox(
                  height: compact ? 28 : 32,
                  child: ElevatedButton(
                    onPressed: _replyingVerification
                        ? null
                        : () => _replyVerification('NEED_HELP'),
                    style: ElevatedButton.styleFrom(
                      backgroundColor: AppColors.danger,
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(horizontal: 4),
                      shape: const StadiumBorder(),
                    ),
                    child: const FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text(
                        'CẦN GIÚP',
                        style: TextStyle(
                          fontSize: 9.5,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildWatchSosFace(double safeSide, bool compact) {
    final ElderSummary elder = _selectedElder!;
    final EmergencyAlertResult? alert = _lastAlert;
    final PendingVerification? pending = _pendingVerification;
    final String? handlerName =
        alert?.acknowledgedByStaffName ?? alert?.assignedStaffName;
    final double sosDiameter = (safeSide * 0.50).clamp(58.0, 86.0);

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        // Hàng trên cùng: chấm online + tên người cao tuổi
        Row(
          mainAxisAlignment: MainAxisAlignment.center,
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 6,
              height: 6,
              decoration: const BoxDecoration(
                color: Color(0xFF22C55E),
                shape: BoxShape.circle,
              ),
            ),
            const SizedBox(width: 4),
            Flexible(
              child: Text(
                elder.fullName,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: Colors.white,
                  fontSize: compact ? 10 : 11.5,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ],
        ),
        SizedBox(height: compact ? 6 : 8),

        // Ưu tiên 1: Staff gửi câu hỏi xác minh 1 lần tới đồng hồ
        if (pending != null) ...[
          _buildVerificationPrompt(pending, compact),
        ] else if (_activeVoiceSupport != null) ...[
          _buildVoiceSupportCard(_activeVoiceSupport!, compact),
        ] else if (_checkSecondsLeft != null) ...[
          Text(
            'Bạn ổn không? (${_checkSecondsLeft}s)',
            textAlign: TextAlign.center,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(
              color: Color(0xFFFDE68A),
              fontSize: 10,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 6),
          SizedBox(
            width: sosDiameter,
            height: sosDiameter,
            child: ElevatedButton(
              onPressed: _confirmImOkay,
              style: ElevatedButton.styleFrom(
                backgroundColor: const Color(0xFF16A34A),
                foregroundColor: Colors.white,
                padding: EdgeInsets.zero,
                shape: const CircleBorder(),
                elevation: 4,
              ),
              child: FittedBox(
                fit: BoxFit.scaleDown,
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Icon(Icons.check_rounded, size: compact ? 20 : 24),
                    Text(
                      'TÔI ỔN',
                      style: TextStyle(
                        fontSize: compact ? 10 : 11.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ] else ...[
          SizedBox(
            width: sosDiameter,
            height: sosDiameter,
            child: ElevatedButton(
              onPressed: _sendingSos ? null : () => _sendSos(),
              style: ElevatedButton.styleFrom(
                backgroundColor: AppColors.danger,
                foregroundColor: Colors.white,
                padding: EdgeInsets.zero,
                shape: const CircleBorder(),
                elevation: 6,
                shadowColor: const Color(0x88C62323),
              ),
              child: _sendingSos
                  ? const SizedBox(
                      width: 20,
                      height: 20,
                      child: CircularProgressIndicator(
                        strokeWidth: 2.2,
                        color: Colors.white,
                      ),
                    )
                  : FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Icon(
                            Icons.emergency_rounded,
                            size: compact ? 20 : 24,
                          ),
                          Text(
                            'SOS',
                            style: TextStyle(
                              fontSize: compact ? 13 : 15,
                              fontWeight: FontWeight.w900,
                              letterSpacing: 0.8,
                            ),
                          ),
                        ],
                      ),
                    ),
            ),
          ),
        ],

        if (_infoText != null) ...[
          const SizedBox(height: 5),
          Text(
            _infoText!,
            textAlign: TextAlign.center,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(
              color: Color(0xFF5EEAD4),
              fontSize: 9.5,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],

        if (_errorText != null) ...[
          const SizedBox(height: 4),
          Text(
            _errorText!,
            textAlign: TextAlign.center,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(color: Color(0xFFFCA5A5), fontSize: 9.5),
          ),
        ],

        if (alert != null) ...[
          const SizedBox(height: 6),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
            decoration: BoxDecoration(
              color: alert.isDispatched115
                  ? const Color(0xFF450A0A)
                  : const Color(0xFF17252A),
              borderRadius: BorderRadius.circular(10),
              border: Border.all(
                color: alert.isDispatched115
                    ? AppColors.danger
                    : alert.alertStatus == 'RESOLVED'
                        ? const Color(0xFF22C55E)
                        : alert.alertStatus == 'PROCESSING'
                            ? const Color(0xFFF59E0B)
                            : AppColors.danger,
              ),
            ),
            child: Column(
              children: [
                Text(
                  alert.statusLabelVi,
                  textAlign: TextAlign.center,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 9.5,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                if (handlerName != null && handlerName.isNotEmpty)
                  Text(
                    'Staff: $handlerName',
                    textAlign: TextAlign.center,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      color: Color(0xFFCBD5E1),
                      fontSize: 9,
                    ),
                  ),
                if (alert.occurrenceCount > 1)
                  Text(
                    'Gộp ×${alert.occurrenceCount} (120s)',
                    style: const TextStyle(
                      color: Color(0xFFFDE68A),
                      fontSize: 9,
                    ),
                  ),
              ],
            ),
          ),
        ],

        const SizedBox(height: 8),

        SizedBox(
          width: double.infinity,
          height: 28,
          child: OutlinedButton.icon(
            onPressed: _callingVoiceSupport || _activeVoiceSupport != null
                ? null
                : _requestVoiceSupport,
            style: OutlinedButton.styleFrom(
              foregroundColor: const Color(0xFF93C5FD),
              side: const BorderSide(color: Color(0xFF3B82F6)),
              padding: const EdgeInsets.symmetric(horizontal: 6),
              shape: const StadiumBorder(),
            ),
            icon: const Icon(Icons.support_agent_rounded, size: 12),
            label: FittedBox(
              fit: BoxFit.scaleDown,
              child: Text(
                _callingVoiceSupport ? 'Đang kết nối...' : 'Gọi Staff hỗ trợ',
                style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w600),
              ),
            ),
          ),
        ),
        const SizedBox(height: 5),
        SizedBox(
          width: double.infinity,
          height: 28,
          child: OutlinedButton.icon(
            onPressed:
                _checkSecondsLeft != null ? null : _startVoiceCheckCountdown,
            style: OutlinedButton.styleFrom(
              foregroundColor: const Color(0xFFFDE68A),
              side: const BorderSide(color: Color(0xFFF59E0B)),
              padding: const EdgeInsets.symmetric(horizontal: 6),
              shape: const StadiumBorder(),
            ),
            icon: const Icon(Icons.timer_outlined, size: 12),
            label: const FittedBox(
              fit: BoxFit.scaleDown,
              child: Text(
                'Hỏi thăm 10s',
                style: TextStyle(fontSize: 10, fontWeight: FontWeight.w600),
              ),
            ),
          ),
        ),
        const SizedBox(height: 5),
        SizedBox(
          width: double.infinity,
          height: 28,
          child: OutlinedButton.icon(
            onPressed: _refreshing ? null : _refreshStatus,
            style: OutlinedButton.styleFrom(
              foregroundColor: const Color(0xFF5EEAD4),
              side: const BorderSide(color: Color(0xFF2DD4BF)),
              padding: const EdgeInsets.symmetric(horizontal: 6),
              shape: const StadiumBorder(),
            ),
            icon: const Icon(Icons.refresh_rounded, size: 12),
            label: FittedBox(
              fit: BoxFit.scaleDown,
              child: Text(
                _refreshing ? 'Đang tải...' : 'Cập nhật',
                style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w600),
              ),
            ),
          ),
        ),
        if (_elders.length > 1) ...[
          const SizedBox(height: 4),
          TextButton(
            onPressed: () {
              final int idx = _elders.indexWhere((e) => e.id == elder.id);
              final ElderSummary next = _elders[(idx + 1) % _elders.length];
              setState(() {
                _selectedElder = next;
                _lastAlert = null;
                _pendingVerification = null;
              });
              _refreshStatus();
              unawaited(_vitalController.loadForElder(next.id));
            },
            style: TextButton.styleFrom(
              minimumSize: const Size(0, 24),
              padding: const EdgeInsets.symmetric(horizontal: 6),
            ),
            child: const Text(
              'Đổi người cao tuổi',
              style: TextStyle(color: Colors.white70, fontSize: 9.5),
            ),
          ),
        ],
        TextButton(
          onPressed: _logout,
          style: TextButton.styleFrom(
            minimumSize: const Size(0, 24),
            padding: const EdgeInsets.symmetric(horizontal: 6),
          ),
          child: const Text(
            'Đăng xuất',
            style: TextStyle(color: Colors.white54, fontSize: 9.5),
          ),
        ),
      ],
    );
  }

  /// UC-23: Thẻ phiên hỗ trợ giọng nói đang mở trên mặt đồng hồ Wear OS.
  Widget _buildVoiceSupportCard(VoiceSupportSessionModel session, bool compact) {
    final Iterable<VoiceSupportMessageModel> staffMsgs = session.messages
        .where((VoiceSupportMessageModel m) => m.senderRole == 'STAFF');
    final String latestStaffText = staffMsgs.isNotEmpty
        ? staffMsgs.last.messageText
        : (session.isConnected
            ? 'Staff đã nối máy, bác có thể nhắn hoặc nói.'
            : 'Đang chờ Staff trực nghe máy...');

    return Container(
      width: double.infinity,
      padding: EdgeInsets.all(compact ? 6 : 8),
      decoration: BoxDecoration(
        color: const Color(0xFF172554),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: const Color(0xFF3B82F6), width: 1.4),
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            session.statusLabelVi,
            textAlign: TextAlign.center,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: const Color(0xFF93C5FD),
              fontSize: compact ? 9 : 10,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            latestStaffText,
            textAlign: TextAlign.center,
            maxLines: 3,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: Colors.white,
              fontSize: compact ? 9.5 : 10.5,
              height: 1.25,
            ),
          ),
          const SizedBox(height: 6),
          Row(
            children: [
              Expanded(
                child: SizedBox(
                  height: 26,
                  child: ElevatedButton(
                    onPressed: _callingVoiceSupport
                        ? null
                        : () => _sendWatchVoiceReply('Bác cần hỗ trợ thêm ạ.'),
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFF2563EB),
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(horizontal: 4),
                      shape: const StadiumBorder(),
                    ),
                    child: const FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text('Cần hỗ trợ', style: TextStyle(fontSize: 9)),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 4),
              Expanded(
                child: SizedBox(
                  height: 26,
                  child: ElevatedButton(
                    onPressed: _callingVoiceSupport
                        ? null
                        : _endWatchVoiceSupport,
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFF475569),
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(horizontal: 4),
                      shape: const StadiumBorder(),
                    ),
                    child: const FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text('Kết thúc', style: TextStyle(fontSize: 9)),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
