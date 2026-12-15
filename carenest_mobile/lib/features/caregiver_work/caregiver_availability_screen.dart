import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

String _twoDigits(int value) => value.toString().padLeft(2, '0');

String _dateLabel(DateTime date) =>
    '${_twoDigits(date.day)}/${_twoDigits(date.month)}/${date.year}';

String _timeLabel(TimeOfDay time) =>
    '${_twoDigits(time.hour)}:${_twoDigits(time.minute)}';

Widget _vietnamesePicker(BuildContext context, Widget? child) =>
    Localizations.override(
      context: context,
      locale: const Locale('vi'),
      delegates: const [
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ],
      child: MediaQuery(
        data: MediaQuery.of(context).copyWith(alwaysUse24HourFormat: true),
        child: child!,
      ),
    );

class CaregiverAvailabilityScreen extends StatefulWidget {
  const CaregiverAvailabilityScreen({super.key, this.client});

  final ApiClient? client;

  @override
  State<CaregiverAvailabilityScreen> createState() =>
      _CaregiverAvailabilityScreenState();
}

class _AvailabilitySlot {
  _AvailabilitySlot(Map<String, dynamic> json)
    : id = json['id'] as String,
      start = DateTime.parse("${json['startsAt']}Z"),
      end = DateTime.parse("${json['endsAt']}Z");

  final String id;
  final DateTime start;
  final DateTime end;
}

class _CaregiverAvailabilityScreenState
    extends State<CaregiverAvailabilityScreen> {
  static const _path = '/caregiver-work-settings/me/availability';
  static const _weekLength = Duration(days: 7);
  static const _weekdays = [
    'Thứ Hai',
    'Thứ Ba',
    'Thứ Tư',
    'Thứ Năm',
    'Thứ Sáu',
    'Thứ Bảy',
    'Chủ nhật',
  ];
  ApiClient get _client => widget.client ?? ApiClient.instance;
  DateTime _week = _monday(_vietnamToday());
  List<_AvailabilitySlot> _slots = [];
  bool _busy = false;
  String? _error;

  static DateTime _vietnamToday() {
    final now = DateTime.now().toUtc().add(const Duration(hours: 7));
    return DateTime.utc(now.year, now.month, now.day);
  }

  static DateTime _monday(DateTime date) =>
      date.subtract(Duration(days: date.weekday - DateTime.monday));

  @override
  void initState() {
    super.initState();
    _load();
  }

  String _dateParam(DateTime day) => day.toIso8601String().substring(0, 10);

  Future<void> _load([DateTime? day, Future<void> Function()? mutation]) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await mutation?.call();
      final week = day == null ? _week : _monday(day);
      if (!mounted) return;
      setState(() {
        if (_week != week || mutation != null) _slots = [];
        _week = week;
      });
      final next = week.add(_weekLength);
      final result = await _client.getResult(
        '$_path?from=${_dateParam(week)}&to=${_dateParam(next)}',
      );
      final slots = (result.data as List)
          .cast<Map<String, dynamic>>()
          .map(_AvailabilitySlot.new)
          .toList();
      if (mounted) setState(() => _slots = slots);
    } catch (error) {
      if (mounted) {
        setState(
          () => _error = error is ApiException
              ? error.message
              : 'Không thể tải lịch rảnh. Vui lòng thử lại.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _chooseDay() async {
    final today = _vietnamToday();
    final picked = await showDatePicker(
      context: context,
      initialDate: _week,
      firstDate: DateTime(today.year - 1),
      lastDate: DateTime(today.year + 5),
      builder: _vietnamesePicker,
    );
    if (picked == null || !mounted) return;
    await _load(DateTime.utc(picked.year, picked.month, picked.day));
  }

  Future<void> _edit(DateTime day, [_AvailabilitySlot? slot]) async {
    final input = await showDialog<_SlotDraft>(
      context: context,
      builder: (_) => _SlotDialog(day: day, slot: slot),
    );
    if (input == null || !mounted) return;
    final body = {
      'startsAt': input.start.toIso8601String().substring(0, 19),
      'endsAt': input.end.toIso8601String().substring(0, 19),
    };
    await _load(input.day, () async {
      if (slot == null) {
        await _client.post(_path, body: body);
      } else {
        await _client.put('$_path/${slot.id}', body: body);
      }
    });
  }

  Future<void> _delete(_AvailabilitySlot slot) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        backgroundColor: AppColors.card,
        title: const Text('Xóa khung giờ rảnh?', style: AppTextStyles.heading2),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Xóa'),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;
    await _load(null, () async {
      await _client.delete('$_path/${slot.id}');
    });
  }

  String _time(DateTime time) => _timeLabel(TimeOfDay.fromDateTime(time));

  @override
  Widget build(BuildContext context) {
    final today = _vietnamToday();
    final sunday = _week.add(const Duration(days: 6));
    final canAdd = !_busy && !sunday.isBefore(today);
    final defaultDay = _week.isBefore(today) ? today : _week;
    final slotsByDate = <String, List<_AvailabilitySlot>>{};
    for (final slot in _slots) {
      (slotsByDate[_dateParam(slot.start)] ??= []).add(slot);
    }
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        titleTextStyle: AppTextStyles.heading2,
        title: const Text('Lịch rảnh'),
      ),
      floatingActionButton: canAdd
          ? FloatingActionButton.extended(
              onPressed: () => _edit(defaultDay),
              backgroundColor: AppColors.primary,
              foregroundColor: AppColors.card,
              icon: const Icon(Icons.add),
              label: const Text('Thêm khung giờ'),
            )
          : null,
      body: RefreshIndicator(
        onRefresh: () => _load(),
        child: ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 96),
          children: [
            AuthCard(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: 8,
                children: [
                  Row(
                    children: [
                      IconButton(
                        tooltip: 'Tuần trước',
                        onPressed: _busy
                            ? null
                            : () => _load(_week.subtract(_weekLength)),
                        icon: const Icon(Icons.chevron_left),
                      ),
                      Expanded(
                        child: TextButton.icon(
                          onPressed: _busy ? null : _chooseDay,
                          icon: const Icon(Icons.calendar_month_outlined),
                          label: Text(
                            '${_dateLabel(_week)} – ${_dateLabel(sunday)}',
                            textAlign: TextAlign.center,
                          ),
                        ),
                      ),
                      IconButton(
                        tooltip: 'Tuần sau',
                        onPressed: _busy
                            ? null
                            : () => _load(_week.add(_weekLength)),
                        icon: const Icon(Icons.chevron_right),
                      ),
                    ],
                  ),
                  if (_week != _monday(today))
                    TextButton(
                      onPressed: _busy ? null : () => _load(today),
                      child: const Text('Về tuần này'),
                    ),
                  const Text(
                    'Giờ Việt Nam (UTC+7)',
                    style: AppTextStyles.caption,
                  ),
                ],
              ),
            ),
            const SizedBox(height: 12),
            if (_busy) const LinearProgressIndicator(),
            if (_error != null)
              ListTile(
                title: Text(_error!, style: AppTextStyles.body),
                trailing: TextButton(
                  onPressed: _busy ? null : () => _load(),
                  child: const Text('Tải lại'),
                ),
              ),
            if (!_busy && (_error == null || _slots.isNotEmpty))
              for (var offset = 0; offset < 7; offset++)
                _dayCard(_week.add(Duration(days: offset)), today, slotsByDate),
          ],
        ),
      ),
    );
  }

  Widget _dayCard(
    DateTime day,
    DateTime today,
    Map<String, List<_AvailabilitySlot>> slotsByDate,
  ) {
    final slots = slotsByDate[_dateParam(day)] ?? const [];
    final editable = !day.isBefore(today);
    final label = '${_weekdays[day.weekday - 1]} · ${_dateLabel(day)}';
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: AuthCard(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(
                    day == today ? '$label · Hôm nay' : label,
                    style: AppTextStyles.fieldLabel.copyWith(
                      color: day == today
                          ? AppColors.primary
                          : AppColors.textPrimary,
                    ),
                  ),
                ),
                if (editable)
                  IconButton(
                    tooltip: 'Thêm khung giờ ngày ${_dateLabel(day)}',
                    onPressed: () => _edit(day),
                    icon: const Icon(
                      Icons.add_circle_outline,
                      color: AppColors.primary,
                    ),
                  ),
              ],
            ),
            if (slots.isEmpty)
              const Text(
                'Chưa có khung giờ rảnh',
                style: AppTextStyles.caption,
              ),
            for (final slot in slots)
              Row(
                children: [
                  Expanded(
                    child: Text(
                      '${_time(slot.start)} – ${slot.end.day == slot.start.day ? _time(slot.end) : '24:00'}',
                      style: AppTextStyles.body,
                    ),
                  ),
                  if (editable)
                    IconButton(
                      tooltip: 'Sửa khung giờ',
                      onPressed: () => _edit(day, slot),
                      icon: const Icon(Icons.edit_outlined),
                    ),
                  IconButton(
                    tooltip: 'Xóa khung giờ',
                    onPressed: () => _delete(slot),
                    icon: const Icon(Icons.delete_outline),
                  ),
                ],
              ),
          ],
        ),
      ),
    );
  }
}

class _SlotDraft {
  const _SlotDraft(this.day, this.start, this.end);

  final DateTime day;
  final DateTime start;
  final DateTime end;
}

class _SlotDialog extends StatefulWidget {
  const _SlotDialog({required this.day, this.slot});

  final DateTime day;
  final _AvailabilitySlot? slot;

  @override
  State<_SlotDialog> createState() => _SlotDialogState();
}

class _SlotDialogState extends State<_SlotDialog> {
  late DateTime _day = widget.day;
  late TimeOfDay _start = widget.slot == null
      ? const TimeOfDay(hour: 8, minute: 0)
      : TimeOfDay.fromDateTime(widget.slot!.start);
  late TimeOfDay _end = widget.slot == null
      ? const TimeOfDay(hour: 12, minute: 0)
      : TimeOfDay.fromDateTime(widget.slot!.end);
  late bool _untilMidnight =
      widget.slot != null && widget.slot!.end.day != widget.slot!.start.day;
  String? _error;

  Future<void> _pickDay() async {
    final today = _CaregiverAvailabilityScreenState._vietnamToday();
    final picked = await showDatePicker(
      context: context,
      initialDate: _day.isBefore(today) ? today : _day,
      firstDate: today,
      lastDate: DateTime(today.year + 5),
      builder: _vietnamesePicker,
    );
    if (picked != null && mounted) {
      setState(
        () => _day = DateTime.utc(picked.year, picked.month, picked.day),
      );
    }
  }

  Future<void> _pickTime({required bool start}) async {
    final picked = await showTimePicker(
      context: context,
      initialTime: start ? _start : _end,
      builder: _vietnamesePicker,
    );
    if (picked == null || !mounted) return;
    setState(() {
      if (start) {
        _start = picked;
      } else {
        _end = picked;
      }
    });
  }

  DateTime _at(TimeOfDay time) =>
      _day.add(Duration(hours: time.hour, minutes: time.minute));

  void _submit() {
    final start = _at(_start);
    final end = _untilMidnight ? _day.add(const Duration(days: 1)) : _at(_end);
    final now = DateTime.now().toUtc().add(const Duration(hours: 7));
    if (start.isBefore(now) || !end.isAfter(start)) {
      setState(
        () => _error = 'Giờ bắt đầu phải ở tương lai và trước giờ kết thúc.',
      );
      return;
    }
    Navigator.pop(context, _SlotDraft(_day, start, end));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      backgroundColor: AppColors.card,
      title: Text(
        widget.slot == null ? 'Thêm khung giờ' : 'Sửa khung giờ',
        style: AppTextStyles.heading2,
      ),
      scrollable: true,
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 8,
        children: [
          OutlinedButton(
            onPressed: _pickDay,
            child: Text('Ngày · ${_dateLabel(_day)}'),
          ),
          OutlinedButton(
            onPressed: () => _pickTime(start: true),
            child: Text('Bắt đầu · ${_timeLabel(_start)}'),
          ),
          OutlinedButton(
            onPressed: _untilMidnight ? null : () => _pickTime(start: false),
            child: Text(
              'Kết thúc · ${_untilMidnight ? '24:00' : _timeLabel(_end)}',
            ),
          ),
          CheckboxListTile(
            contentPadding: EdgeInsets.zero,
            title: const Text('Đến hết ngày'),
            value: _untilMidnight,
            onChanged: (value) =>
                setState(() => _untilMidnight = value ?? false),
          ),
          if (_error != null)
            Text(
              _error!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Hủy'),
        ),
        FilledButton(onPressed: _submit, child: const Text('Lưu')),
      ],
    );
  }
}
