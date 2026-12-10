import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/medication/medication_model.dart';
import 'package:carenest_mobile/features/medication/medication_service.dart';

/// Màn hình quản lý lịch uống thuốc & nhắc sinh hoạt hằng ngày (UC-25 & UC-26).
class MedicationScreen extends StatefulWidget {
  const MedicationScreen({super.key, this.service});

  final MedicationService? service;

  @override
  State<MedicationScreen> createState() => _MedicationScreenState();
}

class _MedicationScreenState extends State<MedicationScreen> {
  late final MedicationService _service;
  List<MedicationModel> _items = <MedicationModel>[];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? MedicationService();
    _loadReminders();
  }

  Future<void> _loadReminders() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final List<MedicationModel> list = await _service.getReminders();
      if (!mounted) return;
      setState(() => _items = list);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = 'Không tải được lịch nhắc: $e');
    } finally {
      if (mounted) {
        setState(() => _loading = false);
      }
    }
  }

  Future<void> _openEditor({MedicationModel? existing}) async {
    final TextEditingController titleCtrl =
        TextEditingController(text: existing?.reminderTitle ?? '');
    final TextEditingController promptCtrl =
        TextEditingController(text: existing?.voicePromptText ?? '');
    TimeOfDay selectedTime = _parseTime(existing?.remindTime ?? '08:00');
    bool isDailyFixed = existing?.isDailyFixed ?? true;

    final bool? saved = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.card,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
      ),
      builder: (BuildContext ctx) {
        return StatefulBuilder(
          builder: (BuildContext ctx, StateSetter setModalState) {
            final String formattedTime = _formatTime(selectedTime);
            return Padding(
              padding: EdgeInsets.only(
                left: 16,
                right: 16,
                top: 16,
                bottom: MediaQuery.of(ctx).viewInsets.bottom + 20,
              ),
              child: SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Text(
                      existing == null
                          ? 'Thêm lịch nhắc mới'
                          : 'Chỉnh sửa lịch nhắc',
                      style: AppTextStyles.heading2,
                    ),
                    const SizedBox(height: 12),
                    TextField(
                      controller: titleCtrl,
                      decoration: const InputDecoration(
                        labelText: 'Tên lịch nhắc (VD: Uống thuốc huyết áp)',
                        border: OutlineInputBorder(),
                      ),
                    ),
                    const SizedBox(height: 12),
                    TextField(
                      controller: promptCtrl,
                      maxLines: 2,
                      decoration: const InputDecoration(
                        labelText: 'Câu đọc giọng nói trên đồng hồ',
                        hintText: 'VD: Bố ơi đến giờ uống thuốc huyết áp rồi ạ',
                        border: OutlineInputBorder(),
                      ),
                    ),
                    const SizedBox(height: 12),
                    Row(
                      children: [
                        Expanded(
                          child: OutlinedButton.icon(
                            onPressed: () async {
                              final TimeOfDay? picked = await showTimePicker(
                                context: ctx,
                                initialTime: selectedTime,
                              );
                              if (picked != null) {
                                setModalState(() => selectedTime = picked);
                              }
                            },
                            icon: const Icon(Icons.access_time_rounded),
                            label: Text('Giờ nhắc: $formattedTime'),
                          ),
                        ),
                      ],
                    ),
                    SwitchListTile(
                      contentPadding: EdgeInsets.zero,
                      title: const Text('Lặp cố định hằng ngày'),
                      value: isDailyFixed,
                      onChanged: (bool v) =>
                          setModalState(() => isDailyFixed = v),
                    ),
                    const SizedBox(height: 8),
                    FilledButton(
                      onPressed: () async {
                        final String title = titleCtrl.text.trim();
                        final String prompt = promptCtrl.text.trim().isNotEmpty
                            ? promptCtrl.text.trim()
                            : 'Đến giờ $title rồi ạ.';
                        if (title.isEmpty) {
                          _showSnack('Vui lòng nhập tên lịch nhắc');
                          return;
                        }
                        try {
                          if (existing == null) {
                            await _service.createReminder(
                              reminderTitle: title,
                              voicePromptText: prompt,
                              remindTime: formattedTime,
                              isDailyFixed: isDailyFixed,
                            );
                          } else {
                            await _service.updateReminder(
                              id: existing.id,
                              elderId: existing.elderId,
                              smartwatchId: existing.smartwatchId,
                              reminderTitle: title,
                              voicePromptText: prompt,
                              remindTime: formattedTime,
                              isDailyFixed: isDailyFixed,
                              isActive: existing.isActive,
                            );
                          }
                          if (ctx.mounted) Navigator.pop(ctx, true);
                        } on ApiException catch (e) {
                          _showSnack(e.message);
                        } catch (e) {
                          _showSnack('Lỗi lưu lịch nhắc: $e');
                        }
                      },
                      child: Text(existing == null ? 'Tạo lịch nhắc' : 'Lưu thay đổi'),
                    ),
                  ],
                ),
              ),
            );
          },
        );
      },
    );

    titleCtrl.dispose();
    promptCtrl.dispose();
    if (saved == true) {
      await _loadReminders();
    }
  }

  Future<void> _toggle(MedicationModel item, bool active) async {
    try {
      await _service.toggleReminder(item.id, active);
      await _loadReminders();
    } catch (e) {
      _showSnack('Không đổi được trạng thái: $e');
    }
  }

  Future<void> _delete(MedicationModel item) async {
    try {
      await _service.deleteReminder(item.id);
      await _loadReminders();
      _showSnack('Đã xóa lịch "${item.reminderTitle}"');
    } catch (e) {
      _showSnack('Không xóa được lịch: $e');
    }
  }

  Future<void> _triggerOnWatch(MedicationModel item) async {
    try {
      await _service.triggerNow(item.id);
      _showSnack('Đã gửi lệnh phát giọng nói xuống đồng hồ!');
    } catch (e) {
      _showSnack('Không gửi được xuống đồng hồ: $e');
    }
  }

  void _showSnack(String msg) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
  }

  TimeOfDay _parseTime(String hhmm) {
    final List<String> parts = hhmm.split(':');
    final int h = parts.isNotEmpty ? (int.tryParse(parts[0]) ?? 8) : 8;
    final int m = parts.length > 1 ? (int.tryParse(parts[1]) ?? 0) : 0;
    return TimeOfDay(hour: h.clamp(0, 23), minute: m.clamp(0, 59));
  }

  String _formatTime(TimeOfDay t) =>
      '${t.hour.toString().padLeft(2, '0')}:${t.minute.toString().padLeft(2, '0')}';

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: const Text('Lịch thuốc & nhắc hằng ngày',
            style: AppTextStyles.heading2),
        actions: [
          IconButton(
            onPressed: _loadReminders,
            icon: const Icon(Icons.refresh_rounded),
          ),
        ],
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => _openEditor(),
        icon: const Icon(Icons.add_alarm_rounded),
        label: const Text('Thêm lịch'),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(
                  child: Padding(
                    padding: const EdgeInsets.all(20),
                    child: Text(_error!, textAlign: TextAlign.center),
                  ),
                )
              : _items.isEmpty
                  ? const Center(
                      child: Text(
                        'Chưa có lịch nhắc nào.\nBấm "Thêm lịch" để tạo lịch thuốc cho người thân.',
                        textAlign: TextAlign.center,
                        style: AppTextStyles.caption,
                      ),
                    )
                  : RefreshIndicator(
                      onRefresh: _loadReminders,
                      child: ListView.separated(
                        padding: const EdgeInsets.fromLTRB(16, 12, 16, 88),
                        itemCount: _items.length,
                        separatorBuilder: (_, __) => const SizedBox(height: 12),
                        itemBuilder: (BuildContext context, int index) {
                          final MedicationModel item = _items[index];
                          return Container(
                            padding: const EdgeInsets.all(14),
                            decoration: BoxDecoration(
                              color: AppColors.card,
                              borderRadius: BorderRadius.circular(16),
                              border: Border.all(color: AppColors.cardBorder),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  children: [
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 10,
                                        vertical: 6,
                                      ),
                                      decoration: BoxDecoration(
                                        color: AppColors.primary
                                            .withValues(alpha: 0.12),
                                        borderRadius: BorderRadius.circular(10),
                                      ),
                                      child: Text(
                                        item.remindTime,
                                        style: AppTextStyles.heading2.copyWith(
                                          color: AppColors.primary,
                                        ),
                                      ),
                                    ),
                                    const SizedBox(width: 12),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Text(
                                            item.reminderTitle,
                                            style: AppTextStyles.fieldLabel,
                                          ),
                                          const SizedBox(height: 2),
                                          Text(
                                            '${item.isDailyFixed ? 'Hằng ngày' : 'Một lần'}'
                                            '${item.isRemindedToday ? ' • Đã nhắc hôm nay' : ''}',
                                            style: AppTextStyles.caption,
                                          ),
                                        ],
                                      ),
                                    ),
                                    Switch(
                                      value: item.isActive,
                                      onChanged: (bool v) => _toggle(item, v),
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 8),
                                Text(
                                  '"${item.voicePromptText}"',
                                  style: AppTextStyles.caption,
                                ),
                                const SizedBox(height: 8),
                                Row(
                                  mainAxisAlignment: MainAxisAlignment.end,
                                  children: [
                                    TextButton.icon(
                                      onPressed: () => _triggerOnWatch(item),
                                      icon: const Icon(
                                        Icons.volume_up_rounded,
                                        size: 18,
                                      ),
                                      label: const Text('Phát thử Watch'),
                                    ),
                                    IconButton(
                                      tooltip: 'Sửa',
                                      onPressed: () =>
                                          _openEditor(existing: item),
                                      icon: const Icon(Icons.edit_outlined,
                                          size: 20),
                                    ),
                                    IconButton(
                                      tooltip: 'Xóa',
                                      onPressed: () => _delete(item),
                                      icon: const Icon(
                                        Icons.delete_outline_rounded,
                                        size: 20,
                                        color: Colors.redAccent,
                                      ),
                                    ),
                                  ],
                                ),
                              ],
                            ),
                          );
                        },
                      ),
                    ),
    );
  }
}
