import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/features/watch/watch_service.dart';

/// Màn hình giả lập Smartwatch (2 mặt: AI Voice Companion & Chỉ số của bà) cho buổi demo UC-22.
class WatchSimulatorScreen extends StatefulWidget {
  const WatchSimulatorScreen({super.key});

  @override
  State<WatchSimulatorScreen> createState() => _WatchSimulatorScreenState();
}

class _WatchSimulatorScreenState extends State<WatchSimulatorScreen> {
  final WatchCompanionService _service = WatchCompanionService();
  final PageController _pageController = PageController();
  final TextEditingController _voiceInputController = TextEditingController();

  int _pageIndex = 0;
  String? _sessionId;
  bool _isBusy = false;
  bool _sosTriggered = false;
  String _elderSubtitle = 'Chạm nút Micro để trò chuyện cùng AI';
  String _aiReply = '';

  @override
  void dispose() {
    _pageController.dispose();
    _voiceInputController.dispose();
    super.dispose();
  }

  Future<void> _ensureSession() async {
    if (_sessionId != null && _sessionId!.isNotEmpty) return;
    _sessionId = await _service.startWatchSession();
  }

  Future<void> _sendVoiceText(String text) async {
    if (text.trim().isEmpty) return;
    setState(() {
      _isBusy = true;
      _elderSubtitle = '"$text"';
    });
    try {
      await _ensureSession();
      final Map<String, dynamic> result = await _service.sendWatchTurn(
        sessionId: _sessionId!,
        textOverride: text.trim(),
      );
      if (!mounted) return;
      final bool escalated = result['safetyEscalated'] == true;
      setState(() {
        _aiReply = (result['replyText'] as String?) ?? '';
        _sosTriggered = escalated;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _aiReply = 'Lỗi kết nối Backend (${e.toString()})';
      });
    } finally {
      if (mounted) {
        setState(() => _isBusy = false);
      }
    }
  }

  Future<void> _openVoicePromptDialog() async {
    _voiceInputController.clear();
    await showDialog<void>(
      context: context,
      builder: (BuildContext ctx) {
        return AlertDialog(
          title: const Text('Giả lập giọng nói trên Watch'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              TextField(
                controller: _voiceInputController,
                decoration: const InputDecoration(
                  hintText: 'Nhập câu nói của người cao tuổi...',
                  border: OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 12),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  _QuickPhraseChip(
                    label: 'Hôm nay tôi thấy khỏe',
                    onTap: () {
                      Navigator.pop(ctx);
                      _sendVoiceText('Hôm nay tôi thấy khỏe');
                    },
                  ),
                  _QuickPhraseChip(
                    label: 'Nhịp tim của tôi sao rồi?',
                    onTap: () {
                      Navigator.pop(ctx);
                      _sendVoiceText('Nhịp tim của tôi sao rồi?');
                    },
                  ),
                  _QuickPhraseChip(
                    label: 'Tôi khó chịu, đau ngực',
                    isDanger: true,
                    onTap: () {
                      Navigator.pop(ctx);
                      _sendVoiceText('Tôi khó chịu, đau ngực quá');
                    },
                  ),
                ],
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx),
              child: const Text('Đóng'),
            ),
            FilledButton(
              onPressed: () {
                final String txt = _voiceInputController.text;
                Navigator.pop(ctx);
                _sendVoiceText(txt);
              },
              child: const Text('Gửi'),
            ),
          ],
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0A0E0E),
      appBar: AppBar(
        backgroundColor: const Color(0xFF0A0E0E),
        foregroundColor: Colors.white,
        title: const Text('Watch Simulator (UC-22)'),
        actions: [
          TextButton(
            onPressed: () {
              final int next = _pageIndex == 0 ? 1 : 0;
              _pageController.animateToPage(
                next,
                duration: const Duration(milliseconds: 280),
                curve: Curves.easeOut,
              );
            },
            child: Text(
              _pageIndex == 0 ? 'Xem Chỉ số →' : '← Mặt chính',
              style: const TextStyle(color: Color(0xFF81D4C3)),
            ),
          ),
        ],
      ),
      body: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Center(
            child: Container(
              width: 316,
              height: 316,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: const Color(0xFF131817),
                border: Border.all(
                  color: _sosTriggered
                      ? const Color(0xFFDC2626)
                      : const Color(0xFF2B3533),
                  width: 4,
                ),
                boxShadow: const [
                  BoxShadow(
                    color: Color(0x66000000),
                    blurRadius: 24,
                    spreadRadius: 4,
                  ),
                ],
              ),
              child: ClipOval(
                child: PageView(
                  controller: _pageController,
                  onPageChanged: (int i) => setState(() => _pageIndex = i),
                  children: [
                    _buildMainCompanionFace(),
                    _buildVitalsFace(),
                  ],
                ),
              ),
            ),
          ),
          const SizedBox(height: 16),
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              _DotIndicator(active: _pageIndex == 0),
              const SizedBox(width: 8),
              _DotIndicator(active: _pageIndex == 1),
            ],
          ),
          const SizedBox(height: 16),
          if (_aiReply.isNotEmpty)
            Container(
              margin: const EdgeInsets.symmetric(horizontal: 20),
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: _sosTriggered
                    ? const Color(0xFF3F1212)
                    : const Color(0xFF182422),
                borderRadius: BorderRadius.circular(14),
                border: Border.all(
                  color: _sosTriggered
                      ? const Color(0xFFEF4444)
                      : const Color(0xFF2F5E57),
                ),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _sosTriggered
                        ? 'CẢNH BÁO SOS ĐÃ GỬI VỀ EMERGENCY_ALERTS!'
                        : 'Phản hồi từ AI Voice Companion (Gemini):',
                    style: TextStyle(
                      color: _sosTriggered
                          ? const Color(0xFFFCA5A5)
                          : const Color(0xFF81D4C3),
                      fontWeight: FontWeight.bold,
                      fontSize: 12,
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    _aiReply,
                    style: const TextStyle(color: Colors.white, fontSize: 14),
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }

  Widget _buildMainCompanionFace() {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 20),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Column(
            children: [
              const Text(
                'CareNest',
                style: TextStyle(
                  color: Color(0xFF81D4C3),
                  fontWeight: FontWeight.w700,
                  fontSize: 15,
                ),
              ),
              const Text(
                '11:31',
                style: TextStyle(
                  color: Colors.white,
                  fontWeight: FontWeight.w800,
                  fontSize: 34,
                  height: 1.05,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                _isBusy ? 'Đang xử lý giọng nói...' : 'Thứ Hai, 07/12',
                style: const TextStyle(color: Color(0xFFB6C2BF), fontSize: 12),
              ),
            ],
          ),
          GestureDetector(
            onTap: _isBusy ? null : _openVoicePromptDialog,
            child: Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const _WaveformBars(),
                const SizedBox(width: 10),
                Container(
                  width: 58,
                  height: 58,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: _isBusy
                        ? const Color(0xFF1F4B45)
                        : const Color(0xFF1E2927),
                    border: Border.all(
                      color: const Color(0xFF81D4C3),
                      width: 2,
                    ),
                  ),
                  child: _isBusy
                      ? const Padding(
                          padding: EdgeInsets.all(16),
                          child: CircularProgressIndicator(
                            strokeWidth: 2.5,
                            color: Color(0xFF81D4C3),
                          ),
                        )
                      : const Icon(
                          Icons.mic_none_rounded,
                          color: Color(0xFF81D4C3),
                          size: 30,
                        ),
                ),
                const SizedBox(width: 10),
                const _WaveformBars(reversed: true),
              ],
            ),
          ),
          Column(
            children: [
              Text(
                _elderSubtitle,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(color: Color(0xFF81D4C3), fontSize: 11),
              ),
              const SizedBox(height: 6),
              _SosWatchButton(
                onTap: _isBusy ? null : () => _sendVoiceText('Tôi khó chịu'),
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildVitalsFace() {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 20),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              ClipOval(
                child: Image.asset(
                  'assets/images/carenest_logo.png',
                  width: 22,
                  height: 22,
                  fit: BoxFit.cover,
                ),
              ),
              const SizedBox(width: 6),
              const Text(
                'Chỉ số của bà',
                style: TextStyle(
                  color: Colors.white,
                  fontWeight: FontWeight.w700,
                  fontSize: 15,
                ),
              ),
            ],
          ),
          Column(
            children: const [
              _WatchVitalCard(
                icon: Icons.favorite_rounded,
                iconColor: Color(0xFFFCA5A5),
                label: 'Nhịp tim',
                value: '76',
                unit: 'bpm',
                valueColor: Color(0xFFFCA5A5),
              ),
              SizedBox(height: 8),
              _WatchVitalCard(
                icon: Icons.water_drop_outlined,
                iconColor: Color(0xFF7CC0F8),
                label: 'SpO2',
                value: '97%',
                unit: '',
                valueColor: Color(0xFF7CC0F8),
              ),
            ],
          ),
          Column(
            children: [
              GestureDetector(
                onTap: _isBusy ? null : _openVoicePromptDialog,
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: const [
                    Icon(Icons.graphic_eq, color: Color(0xFF81D4C3), size: 15),
                    SizedBox(width: 4),
                    Text(
                      'Nói "Tôi khó chịu"',
                      style: TextStyle(color: Color(0xFF81D4C3), fontSize: 11),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 6),
              _SosWatchButton(
                onTap: _isBusy ? null : () => _sendVoiceText('Tôi khó chịu'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _WatchVitalCard extends StatelessWidget {
  const _WatchVitalCard({
    required this.icon,
    required this.iconColor,
    required this.label,
    required this.value,
    required this.unit,
    required this.valueColor,
  });

  final IconData icon;
  final Color iconColor;
  final String label;
  final String value;
  final String unit;
  final Color valueColor;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      decoration: BoxDecoration(
        color: const Color(0xFF1F2423),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Row(
        children: [
          Icon(icon, color: iconColor, size: 20),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              label,
              style: const TextStyle(color: Colors.white, fontSize: 14),
            ),
          ),
          Text(
            value,
            style: TextStyle(
              color: valueColor,
              fontWeight: FontWeight.w800,
              fontSize: 22,
            ),
          ),
          if (unit.isNotEmpty) ...[
            const SizedBox(width: 3),
            Text(
              unit,
              style: const TextStyle(color: Color(0xFFB6C2BF), fontSize: 11),
            ),
          ],
        ],
      ),
    );
  }
}

class _SosWatchButton extends StatelessWidget {
  const _SosWatchButton({this.onTap});

  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 8),
        decoration: BoxDecoration(
          color: AppColors.danger,
          borderRadius: BorderRadius.circular(24),
        ),
        child: const Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(Icons.error_outline, color: Colors.white, size: 15),
            SizedBox(width: 6),
            Text(
              'Báo khó chịu',
              style: TextStyle(
                color: Colors.white,
                fontWeight: FontWeight.w700,
                fontSize: 13,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _WaveformBars extends StatelessWidget {
  const _WaveformBars({this.reversed = false});

  final bool reversed;

  @override
  Widget build(BuildContext context) {
    final List<double> heights =
        reversed ? [40, 28, 34, 20, 14] : [14, 20, 34, 28, 40];
    return Row(
      children: heights
          .map(
            (h) => Container(
              width: 4,
              height: h,
              margin: const EdgeInsets.symmetric(horizontal: 2),
              decoration: BoxDecoration(
                color: h > 25
                    ? const Color(0xFF81D4C3)
                    : const Color(0xFF5A8BB0),
                borderRadius: BorderRadius.circular(4),
              ),
            ),
          )
          .toList(),
    );
  }
}

class _DotIndicator extends StatelessWidget {
  const _DotIndicator({required this.active});

  final bool active;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: active ? 18 : 8,
      height: 8,
      decoration: BoxDecoration(
        color: active ? const Color(0xFF81D4C3) : const Color(0xFF3E4947),
        borderRadius: BorderRadius.circular(4),
      ),
    );
  }
}

class _QuickPhraseChip extends StatelessWidget {
  const _QuickPhraseChip({
    required this.label,
    required this.onTap,
    this.isDanger = false,
  });

  final String label;
  final VoidCallback onTap;
  final bool isDanger;

  @override
  Widget build(BuildContext context) {
    return ActionChip(
      label: Text(label, style: const TextStyle(fontSize: 12)),
      backgroundColor: isDanger ? AppColors.dangerLight : AppColors.primaryLight,
      onPressed: onTap,
    );
  }
}
