import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/watch/watch_audio_player.dart';
import 'package:carenest_mobile/features/watch/watch_service.dart';

/// Màn hình Mobile: AI Companion Settings (UC-21).
class CompanionSettingsScreen extends StatefulWidget {
  const CompanionSettingsScreen({
    super.key,
    this.service,
    this.speaker,
  });

  final WatchCompanionService? service;
  final WatchVoiceSpeaker? speaker;

  @override
  State<CompanionSettingsScreen> createState() =>
      _CompanionSettingsScreenState();
}

class _CompanionSettingsScreenState extends State<CompanionSettingsScreen> {
  late final WatchCompanionService _service;
  late final WatchVoiceSpeaker _speaker;
  final TextEditingController _nameController =
      TextEditingController(text: 'An Nhiên');
  final TextEditingController _honorificController =
      TextEditingController(text: 'Bố');
  final TextEditingController _pronounController =
      TextEditingController(text: 'Con');
  final TextEditingController _instructionsController = TextEditingController();

  static const List<Map<String, String>> _fallbackVoices =
      <Map<String, String>>[
    <String, String>{
      'id': '50000000-0000-0000-0000-000000000001',
      'displayName': 'Mai Linh (Nữ Miền Bắc - Ấm áp)',
    },
    <String, String>{
      'id': '50000000-0000-0000-0000-000000000002',
      'displayName': 'Thảo Vy (Nữ Miền Nam - Ngọt ngào)',
    },
  ];

  List<Map<String, String>> _voices =
      List<Map<String, String>>.from(_fallbackVoices);
  String _promptTemplateId = WatchCompanionService.defaultTemplateId;
  String _voiceProfileId = WatchCompanionService.defaultVoiceProfileId;
  double _speechRate = 0.90;
  double _volumeLevel = 85;
  String _micSensitivity = 'HIGH';
  bool _wakeWordEnabled = true;
  bool _autoEscalate = true;
  bool _loading = false;
  String? _previewGreeting;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? WatchCompanionService();
    _speaker = widget.speaker ?? WatchVoiceSpeaker.shared;
    _loadCurrentSettings();
  }

  @override
  void dispose() {
    _nameController.dispose();
    _honorificController.dispose();
    _pronounController.dispose();
    _instructionsController.dispose();
    super.dispose();
  }

  Future<void> _loadCurrentSettings() async {
    setState(() => _loading = true);
    try {
      final Map<String, dynamic> options =
          await _service.getCompanionOptions();
      final List<dynamic> rawVoices =
          (options['voices'] as List<dynamic>?) ?? const <dynamic>[];
      final List<Map<String, String>> loadedVoices = rawVoices
          .whereType<Map<String, dynamic>>()
          .map(
            (Map<String, dynamic> v) => <String, String>{
              'id': (v['id'] as String?) ?? '',
              'displayName': (v['displayName'] as String?) ?? '',
            },
          )
          .where((Map<String, String> v) => v['id']!.isNotEmpty)
          .toList();

      final Map<String, dynamic> data = await _service.getCompanionSettings();
      if (!mounted) return;
      setState(() {
        if (loadedVoices.isNotEmpty) {
          _voices = loadedVoices;
        }
        if (data.isNotEmpty) {
          _promptTemplateId =
              (data['promptTemplateId'] as String?) ?? _promptTemplateId;
          final String incomingVoice =
              (data['voiceProfileId'] as String?) ?? _voiceProfileId;
          if (_voices.any((Map<String, String> v) => v['id'] == incomingVoice)) {
            _voiceProfileId = incomingVoice;
          } else {
            _voiceProfileId = _voices.first['id']!;
          }
          _nameController.text =
              (data['companionName'] as String?) ?? _nameController.text;
          _honorificController.text =
              (data['elderHonorific'] as String?) ?? _honorificController.text;
          _pronounController.text =
              (data['aiSelfPronoun'] as String?) ?? _pronounController.text;
          _instructionsController.text =
              (data['customFamilyInstructions'] as String?) ?? '';
          _speechRate =
              ((data['speechRate'] as num?) ?? 0.90).toDouble().clamp(0.75, 1.2);
          _volumeLevel =
              ((data['volumeLevel'] as num?) ?? 85).toDouble().clamp(0, 100);
          final String mic = (data['micSensitivity'] as String?) ?? 'HIGH';
          if (<String>['LOW', 'MEDIUM', 'HIGH'].contains(mic)) {
            _micSensitivity = mic;
          }
          _wakeWordEnabled = (data['wakeWordEnabled'] as bool?) ?? true;
          _autoEscalate = (data['autoEscalateDistress'] as bool?) ?? true;
        }
      });
    } catch (_) {
      // Giữ giá trị mặc định nếu chưa đăng nhập hoặc chưa kết nối được Backend.
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _save() async {
    setState(() => _loading = true);
    try {
      await _service.updateCompanionSettings(
        payload: <String, dynamic>{
          'promptTemplateId': _promptTemplateId,
          'voiceProfileId': _voiceProfileId,
          'companionName': _nameController.text.trim(),
          'elderHonorific': _honorificController.text.trim(),
          'aiSelfPronoun': _pronounController.text.trim(),
          'speechRate': double.parse(_speechRate.toStringAsFixed(2)),
          'volumeLevel': _volumeLevel.round(),
          'micSensitivity': _micSensitivity,
          'wakeWordEnabled': _wakeWordEnabled,
          'customFamilyInstructions': _instructionsController.text.trim(),
          'autoEscalateDistress': _autoEscalate,
        },
      );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Đã lưu cài đặt & đồng bộ xuống Smartwatch!'),
        ),
      );
    } on ApiException catch (e) {
      if (!mounted) return;
      final String msg = (e.statusCode == 401 || e.statusCode == 403)
          ? 'Vui lòng đăng nhập tài khoản Người giám hộ để lưu cấu hình (${e.statusCode}).'
          : 'Không lưu được: ${e.message}';
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Không lưu được: $e')),
      );
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _preview() async {
    setState(() => _loading = true);
    String greeting = '';
    try {
      final Map<String, dynamic> res = await _service.previewVoice();
      greeting = (res['greetingText'] as String?) ?? '';
    } catch (_) {
      final String pronoun = _pronounController.text.trim().isEmpty
          ? 'Con'
          : _pronounController.text.trim();
      final String honorific = _honorificController.text.trim().isEmpty
          ? 'Bố'
          : _honorificController.text.trim();
      greeting =
          '$pronoun chào $honorific, hôm nay $honorific thấy trong người thế nào ạ?';
    }
    if (!mounted) return;
    setState(() {
      _previewGreeting = greeting;
      _loading = false;
    });
    await _speaker.speak(
      greeting,
      speechRate: _speechRate,
      volumeLevel: _volumeLevel.round(),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: const Text('Cài đặt AI Bạn đồng hành',
            style: AppTextStyles.heading2),
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text(
            'Hồ sơ theo dõi: ${_service.activeElderName}',
            style: AppTextStyles.subtitle,
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _nameController,
            decoration: const InputDecoration(
              labelText: 'Tên gọi trợ lý AI',
              border: OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _honorificController,
                  decoration: const InputDecoration(
                    labelText: 'Gọi người thân là',
                    hintText: 'Bố / Mẹ / Bà',
                    border: OutlineInputBorder(),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: TextField(
                  controller: _pronounController,
                  decoration: const InputDecoration(
                    labelText: 'AI tự xưng là',
                    hintText: 'Con / Cháu',
                    border: OutlineInputBorder(),
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          DropdownButtonFormField<String>(
            initialValue: _voiceProfileId,
            decoration: const InputDecoration(
              labelText: 'Giọng đọc (Google Cloud TTS)',
              border: OutlineInputBorder(),
            ),
            items: _voices
                .map(
                  (Map<String, String> v) => DropdownMenuItem<String>(
                    value: v['id'],
                    child: Text(v['displayName'] ?? ''),
                  ),
                )
                .toList(),
            onChanged: (String? v) {
              if (v != null) setState(() => _voiceProfileId = v);
            },
          ),
          const SizedBox(height: 16),
          Text('Tốc độ nói: ${_speechRate.toStringAsFixed(2)}x',
              style: AppTextStyles.fieldLabel),
          Slider(
            value: _speechRate,
            min: 0.75,
            max: 1.20,
            divisions: 9,
            activeColor: AppColors.primary,
            onChanged: (double v) => setState(() => _speechRate = v),
          ),
          Text('Âm lượng loa đồng hồ: ${_volumeLevel.round()}%',
              style: AppTextStyles.fieldLabel),
          Slider(
            value: _volumeLevel,
            min: 20,
            max: 100,
            divisions: 8,
            activeColor: AppColors.primary,
            onChanged: (double v) => setState(() => _volumeLevel = v),
          ),
          DropdownButtonFormField<String>(
            initialValue: _micSensitivity,
            decoration: const InputDecoration(
              labelText: 'Độ nhạy Micro đồng hồ',
              border: OutlineInputBorder(),
            ),
            items: const <DropdownMenuItem<String>>[
              DropdownMenuItem(value: 'LOW', child: Text('Thấp (LOW)')),
              DropdownMenuItem(
                  value: 'MEDIUM', child: Text('Trung bình (MEDIUM)')),
              DropdownMenuItem(value: 'HIGH', child: Text('Cao (HIGH)')),
            ],
            onChanged: (String? v) {
              if (v != null) setState(() => _micSensitivity = v);
            },
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _instructionsController,
            maxLines: 3,
            decoration: const InputDecoration(
              labelText: 'Lời dặn & thói quen gia đình',
              hintText: 'VD: Nhắc bố uống thuốc huyết áp lúc 8h sáng...',
              border: OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 8),
          SwitchListTile(
            value: _wakeWordEnabled,
            activeThumbColor: AppColors.primary,
            title: const Text('Bật đánh thức bằng giọng nói (Wake Word)'),
            onChanged: (bool v) => setState(() => _wakeWordEnabled = v),
          ),
          SwitchListTile(
            value: _autoEscalate,
            activeThumbColor: AppColors.primary,
            title: const Text('Tự động gửi SOS khi phát hiện câu nói nguy hiểm'),
            onChanged: (bool v) => setState(() => _autoEscalate = v),
          ),
          if (_previewGreeting != null && _previewGreeting!.isNotEmpty) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: AppColors.primaryLight,
                borderRadius: BorderRadius.circular(10),
              ),
              child: Text(
                'Câu chào mẫu: "$_previewGreeting"',
                style: const TextStyle(fontWeight: FontWeight.w500),
              ),
            ),
          ],
          const SizedBox(height: 12),
          OutlinedButton.icon(
            onPressed: _loading ? null : _preview,
            style: OutlinedButton.styleFrom(
              foregroundColor: AppColors.primary,
              minimumSize: const Size.fromHeight(44),
            ),
            icon: const Icon(Icons.record_voice_over_outlined),
            label: const Text('Nghe thử câu chào'),
          ),
          const SizedBox(height: 10),
          FilledButton.icon(
            onPressed: _loading ? null : _save,
            style: FilledButton.styleFrom(
              backgroundColor: AppColors.primary,
              minimumSize: const Size.fromHeight(48),
            ),
            icon: _loading
                ? const SizedBox(
                    width: 18,
                    height: 18,
                    child: CircularProgressIndicator(
                        strokeWidth: 2, color: Colors.white),
                  )
                : const Icon(Icons.save_rounded),
            label: const Text('Lưu cấu hình & Đồng bộ Đồng hồ'),
          ),
        ],
      ),
    );
  }
}
