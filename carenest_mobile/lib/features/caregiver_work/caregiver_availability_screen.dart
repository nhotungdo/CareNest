import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/network/api_client.dart';

class CaregiverAvailabilityScreen extends StatefulWidget {
  const CaregiverAvailabilityScreen({super.key});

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
  final _client = ApiClient.instance;
  DateTime _day = _vietnamToday();
  List<_AvailabilitySlot> _slots = [];
  bool _busy = false;
  String? _error;

  static DateTime _vietnamToday() {
    final now = DateTime.now().toUtc().add(const Duration(hours: 7));
    return DateTime.utc(now.year, now.month, now.day);
  }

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
      final date = day ?? _day;
      if (!mounted) return;
      setState(() {
        if (_day != date || mutation != null) _slots = [];
        _day = date;
      });
      final next = date.add(const Duration(days: 1));
      final result = await _client.getResult(
        '$_path?from=${_dateParam(date)}&to=${_dateParam(next)}',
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
      initialDate: _day,
      firstDate: DateTime(today.year - 1),
      lastDate: DateTime(today.year + 5),
    );
    if (picked == null || !mounted) return;
    await _load(DateTime.utc(picked.year, picked.month, picked.day));
  }

  Future<void> _edit([_AvailabilitySlot? slot]) async {
    final input = await showDialog<_SlotDraft>(
      context: context,
      builder: (_) => _SlotDialog(day: _day, slot: slot),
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
        title: const Text('Xóa khung giờ rảnh?'),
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

  String _time(DateTime time) => MaterialLocalizations.of(
    context,
  ).formatTimeOfDay(TimeOfDay.fromDateTime(time), alwaysUse24HourFormat: true);

  @override
  Widget build(BuildContext context) {
    final material = MaterialLocalizations.of(context);
    final canAdd = !_busy && !_day.isBefore(_vietnamToday());
    return Scaffold(
      appBar: AppBar(title: const Text('Lịch rảnh')),
      floatingActionButton: canAdd
          ? FloatingActionButton.extended(
              onPressed: () => _edit(),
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
            OutlinedButton.icon(
              onPressed: _busy ? null : _chooseDay,
              icon: const Icon(Icons.calendar_month_outlined),
              label: Text(material.formatFullDate(_day)),
            ),
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 8),
              child: Text('Giờ Việt Nam (UTC+7)'),
            ),
            if (_busy) const LinearProgressIndicator(),
            if (_error != null)
              ListTile(
                title: Text(_error!),
                trailing: TextButton(
                  onPressed: _busy ? null : () => _load(),
                  child: const Text('Tải lại'),
                ),
              ),
            if (!_busy && _error == null && _slots.isEmpty)
              const ListTile(title: Text('Chưa có khung giờ rảnh trong ngày.')),
            for (final slot in _slots)
              Card(
                child: ListTile(
                  title: Text(
                    '${_time(slot.start)} – '
                    '${slot.end.day == slot.start.day ? _time(slot.end) : '24:00'}',
                  ),
                  trailing: Wrap(
                    children: [
                      IconButton(
                        tooltip: 'Sửa khung giờ',
                        onPressed: canAdd ? () => _edit(slot) : null,
                        icon: const Icon(Icons.edit_outlined),
                      ),
                      IconButton(
                        tooltip: 'Xóa khung giờ',
                        onPressed: _busy ? null : () => _delete(slot),
                        icon: const Icon(Icons.delete_outline),
                      ),
                    ],
                  ),
                ),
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
      title: Text(widget.slot == null ? 'Thêm khung giờ' : 'Sửa khung giờ'),
      scrollable: true,
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          OutlinedButton(
            onPressed: _pickDay,
            child: Text(
              MaterialLocalizations.of(context).formatMediumDate(_day),
            ),
          ),
          OutlinedButton(
            onPressed: () => _pickTime(start: true),
            child: Text('Bắt đầu · ${_start.format(context)}'),
          ),
          OutlinedButton(
            onPressed: _untilMidnight ? null : () => _pickTime(start: false),
            child: Text(
              'Kết thúc · ${_untilMidnight ? '24:00' : _end.format(context)}',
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
