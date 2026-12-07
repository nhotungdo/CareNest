import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/features/watch/watch_service.dart';

/// Màn hình Mobile: AI Companion Settings (UC-21).
class CompanionSettingsScreen extends StatefulWidget {
  const CompanionSettingsScreen({super.key});

  @override
  State<CompanionSettingsScreen> createState() =>
      _CompanionSettingsScreenState();
}

class _CompanionSettingsScreenState extends State<CompanionSettingsScreen> {
  final WatchCompanionService _service = WatchCompanionService();
  final TextEditingController _nameController =
      TextEditingController(text: 'An Nhiên');
  final TextEditingController _honorificController =
      TextEditingController(text: 'Bố');
  final TextEditingController _pronounController =
      TextEditingController(text: 'Con');
  final TextEditingController _instructionsController = TextEditingController();

  String _promptTemplateId = 'p0000000-0000-0000-0000-000000000001';
  String _voiceProfileId = 'v0000000-0000-0000-0000-000000000001';
  double _speechRate = 0.90;
  bool _autoEscalate = true;
  bool _loading = false;

  @override
  void initState() {
    super.initState();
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
      final data = await _service.getCompanionSettings();
      if (!mounted || data.isEmpty) return;
      setState(() {
        _promptTemplateId =
            (data['promptTemplateId'] as String?) ?? _promptTemplateId;
        _voiceProfileId =
            (data['voiceProfileId'] as String?) ?? _voiceProfileId;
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
        _autoEscalate = (data['autoEscalateDistress'] as bool?) ?? true;
      });
    } catch (_) {
      // Giữ giá trị mặc định nếu chưa kết nối được Backend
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
          'volumeLevel': 85,
          'micSensitivity': 'HIGH',
          'wakeWordEnabled': true,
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
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Không lưu được: $e')),
      );
    } finally {
      if (mounted) setState(() => _loading = false);
    }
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
            items: const [
              DropdownMenuItem(
                value: 'v0000000-0000-0000-0000-000000000001',
                child: Text('Mai Linh (Nữ Miền Bắc - Ấm áp)'),
              ),
              DropdownMenuItem(
                value: 'v0000000-0000-0000-0000-000000000002',
                child: Text('Thảo Vy (Nữ Miền Nam - Ngọt ngào)'),
              ),
            ],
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
            value: _autoEscalate,
            activeThumbColor: AppColors.primary,
            title: const Text('Tự động gửi SOS khi phát hiện câu nói nguy hiểm'),
            onChanged: (bool v) => setState(() => _autoEscalate = v),
          ),
          const SizedBox(height: 16),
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
