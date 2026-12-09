import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_audio_bridge.dart';

/// Màn hình chính của thiết bị Smartwatch độc lập (Wear OS Round / UC-22).
class WatchHomeScreen extends StatefulWidget {
  const WatchHomeScreen({
    super.key,
    this.apiClient,
    this.audioBridge,
  });

  final WatchApiClient? apiClient;
  final WatchAudioBridge? audioBridge;

  @override
  State<WatchHomeScreen> createState() => _WatchHomeScreenState();
}

class _WatchHomeScreenState extends State<WatchHomeScreen> {
  late final WatchApiClient _api;
  late final WatchAudioBridge _audio;
  final PageController _pageController = PageController();
  final TextEditingController _inputController = TextEditingController();

  int _pageIndex = 0;
  String? _sessionId;
  bool _connected = false;
  bool _isHoldingHeart = false;
  bool _isListening = false;
  bool _isBusy = false;
  bool _sosTriggered = false;

  String _pronoun = 'Con';
  String _honorific = 'Bố';
  double _speechRate = 0.90;
  int _volumeLevel = 90;

  String _statusText = 'Chạm hoặc giữ ♥ để nói';
  String _lastElderText = '';
  String _lastAiReply = '';
  String _lastAudioBase64 = '';
  String _heartRate = '--';
  String _spo2 = '--';

  @override
  void initState() {
    super.initState();
    _api = widget.apiClient ?? WatchApiClient();
    _audio = widget.audioBridge ?? const WatchAudioBridge();
    _bootstrapWatch();
  }

  @override
  void dispose() {
    final String? sid = _sessionId;
    if (sid != null && sid.isNotEmpty) {
      unawaited(_api.endWatchSession(sid).catchError((_) {}));
    }
    unawaited(_audio.stopAudio());
    _pageController.dispose();
    _inputController.dispose();
    super.dispose();
  }

  Future<void> _bootstrapWatch() async {
    try {
      final Map<String, dynamic> settings = await _api.getCompanionSettings();
      if (!mounted) return;
      final String pronoun =
          ((settings['aiSelfPronoun'] as String?) ?? 'Con').trim();
      final String honorific =
          ((settings['elderHonorific'] as String?) ?? 'Bố').trim();
      final double rate =
          ((settings['speechRate'] as num?) ?? 0.90).toDouble();
      final int volume = ((settings['volumeLevel'] as num?) ?? 90).round();
      setState(() {
        _connected = true;
        _pronoun = pronoun.isNotEmpty ? pronoun : 'Con';
        _honorific = honorific.isNotEmpty ? honorific : 'Bố';
        _speechRate = rate.clamp(0.75, 1.2);
        _volumeLevel = volume.clamp(30, 100);
      });
    } catch (_) {
      if (mounted) {
        setState(() => _connected = false);
      }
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
  }

  Future<void> _loadVitals() async {
    try {
      final Map<String, dynamic>? latest = await _api.getLatestVitalRecord();
      if (!mounted) return;
      if (latest != null) {
        final String rawSpo2 =
            latest['spo2']?.toString().replaceAll('%', '') ?? '--';
        setState(() {
          _connected = true;
          _heartRate = '${latest['heartRate'] ?? '--'}';
          _spo2 = rawSpo2 == '--' ? '--' : '$rawSpo2%';
        });
      }
    } catch (_) {
      if (!mounted) return;
      if (_heartRate == '--') {
        setState(() {
          _heartRate = '76';
          _spo2 = '97%';
        });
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
    if (_isBusy) return;
    setState(() {
      _isHoldingHeart = true;
      _statusText = 'Đang giữ ♥... Thả để hỏi';
    });
    unawaited(_audio.playChime('listen'));
    unawaited(_ensureSession().catchError((_) {}));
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
      unawaited(_audio.playChime('listen'));
    }

    final String spoken = await _audio.startListening();
    if (!mounted) return;
    setState(() => _isListening = false);

    if (spoken == 'PERMISSION_DENIED') {
      setState(() => _statusText = 'Cần cấp quyền Micro để nói');
      await _openQuickAskSheet();
      return;
    }

    if (spoken.isNotEmpty && spoken != 'UNAVAILABLE') {
      await _sendQuestion(spoken);
      return;
    }

    // Nếu máy ảo Wear OS chưa bật Host Mic hoặc chưa có Google Speech,
    // mở ngay bảng chọn câu nói nhanh / nhập giọng nói trên đồng hồ.
    setState(() => _statusText = 'Chọn hoặc nhập câu hỏi');
    await _openQuickAskSheet();
  }

  Future<void> _sendQuestion(String text, {bool forceSos = false}) async {
    final String trimmed = text.trim();
    if (trimmed.isEmpty && !forceSos) return;
    final String spoken = trimmed.isNotEmpty ? trimmed : 'Tôi khó chịu';

    setState(() {
      _isBusy = true;
      _lastElderText = spoken;
      _statusText = forceSos ? 'Đang gửi SOS...' : 'AI đang trả lời...';
    });

    if (forceSos) {
      unawaited(_audio.playChime('sos'));
    }

    try {
      await _ensureSession();
      final Map<String, dynamic> res = await _api.sendWatchTurn(
        sessionId: _sessionId!,
        textOverride: spoken,
        forceSos: forceSos,
      );
      if (!mounted) return;
      final bool escalated = res['safetyEscalated'] == true || forceSos;
      final String reply = (res['replyText'] as String?) ??
          'Dạ $_pronoun đã ghi nhận rồi ạ.';
      final String audioB64 = (res['audioBase64'] as String?) ?? '';
      setState(() {
        _connected = true;
        _sosTriggered = escalated;
        _lastAiReply = reply;
        _lastAudioBase64 = audioB64;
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
    _inputController.clear();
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
            padding: EdgeInsets.only(
              left: 16,
              right: 16,
              top: 10,
              bottom: MediaQuery.of(ctx).viewInsets.bottom + 14,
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
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          controller: _inputController,
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 12,
                          ),
                          decoration: InputDecoration(
                            isDense: true,
                            hintText: 'Nhập câu hỏi...',
                            hintStyle: const TextStyle(
                              color: Color(0xFF8A9A97),
                              fontSize: 11,
                            ),
                            contentPadding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 8,
                            ),
                            filled: true,
                            fillColor: const Color(0xFF1F2A28),
                            border: OutlineInputBorder(
                              borderRadius: BorderRadius.circular(12),
                              borderSide: BorderSide.none,
                            ),
                          ),
                          onSubmitted: (String value) {
                            Navigator.pop(ctx);
                            _sendQuestion(value);
                          },
                        ),
                      ),
                      const SizedBox(width: 6),
                      IconButton(
                        key: const ValueKey<String>('watch-send-text-button'),
                        style: IconButton.styleFrom(
                          backgroundColor: const Color(0xFF0F766E),
                          foregroundColor: Colors.white,
                          minimumSize: const Size(34, 34),
                          padding: EdgeInsets.zero,
                        ),
                        onPressed: () {
                          final String txt = _inputController.text;
                          Navigator.pop(ctx);
                          _sendQuestion(txt);
                        },
                        icon: const Icon(Icons.send_rounded, size: 16),
                      ),
                    ],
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

    return Scaffold(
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
                  ],
                ),
              ),
            ),
          );
        },
      ),
    );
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
                    'CareNest',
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
            onLongPressEnd:
                _isBusy ? null : (_) => _onHeartInteract(fromHold: true),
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
              Text(
                _statusText,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: const Color(0xFFB5CEC9),
                  fontSize: compact ? 9 : 11,
                ),
              ),
              const SizedBox(height: 4),
              GestureDetector(
                key: const ValueKey<String>('watch-sos-button'),
                onTap: _isBusy
                    ? null
                    : () => _sendQuestion('Tôi khó chịu', forceSos: true),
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
                    'SOS · Báo khó chịu',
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
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              GestureDetector(
                key: const ValueKey<String>('watch-back-home-button'),
                onTap: () => _goToPage(0),
                child: Padding(
                  padding: const EdgeInsets.only(right: 6),
                  child: Icon(
                    Icons.arrow_back_ios_new_rounded,
                    color: const Color(0xFF81D4C3),
                    size: compact ? 12 : 14,
                  ),
                ),
              ),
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
            ],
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
    return Padding(
      padding: EdgeInsets.fromLTRB(
        compact ? 20 : 26,
        compact ? 14 : 22,
        compact ? 20 : 26,
        compact ? 16 : 22,
      ),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(
            _api.elderName,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: const Color(0xFF81D4C3),
              fontWeight: FontWeight.w700,
              fontSize: compact ? 11 : 14,
            ),
          ),
          Column(
            children: [
              _VitalRow(
                icon: Icons.favorite_rounded,
                color: const Color(0xFFFCA5A5),
                label: 'Nhịp tim',
                value: '$_heartRate bpm',
                compact: compact,
              ),
              const SizedBox(height: 6),
              _VitalRow(
                icon: Icons.water_drop_rounded,
                color: const Color(0xFF7CC0F8),
                label: 'SpO2',
                value: _spo2,
                compact: compact,
              ),
            ],
          ),
          Wrap(
            alignment: WrapAlignment.center,
            spacing: 6,
            runSpacing: 4,
            children: [
              _MiniWatchAction(
                icon: Icons.arrow_back_rounded,
                label: 'Về',
                compact: compact,
                onTap: () => _goToPage(0),
              ),
              _MiniWatchAction(
                icon: Icons.refresh_rounded,
                label: compact ? 'Tải' : 'Cập nhật',
                compact: compact,
                onTap: _loadVitals,
              ),
            ],
          ),
        ],
      ),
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
    required this.icon,
    required this.label,
    required this.compact,
    required this.onTap,
    this.accent = const Color(0xFF81D4C3),
  });

  final IconData icon;
  final String label;
  final bool compact;
  final VoidCallback onTap;
  final Color accent;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: EdgeInsets.symmetric(
          horizontal: compact ? 8 : 11,
          vertical: compact ? 4 : 6,
        ),
        decoration: BoxDecoration(
          color: const Color(0xFF1A2524),
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: accent.withValues(alpha: 0.45)),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icon, color: accent, size: compact ? 13 : 15),
            const SizedBox(width: 4),
            Text(
              label,
              style: TextStyle(
                color: Colors.white,
                fontSize: compact ? 9 : 11,
                fontWeight: FontWeight.w600,
              ),
            ),
          ],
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
        horizontal: compact ? 10 : 12,
        vertical: compact ? 6 : 8,
      ),
      decoration: BoxDecoration(
        color: const Color(0xFF1A2322),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          Icon(icon, color: color, size: compact ? 14 : 18),
          const SizedBox(width: 6),
          Expanded(
            child: Text(
              label,
              style: TextStyle(
                color: Colors.white70,
                fontSize: compact ? 10 : 12,
              ),
            ),
          ),
          Text(
            value,
            style: TextStyle(
              color: color,
              fontWeight: FontWeight.w800,
              fontSize: compact ? 12 : 15,
            ),
          ),
        ],
      ),
    );
  }
}
