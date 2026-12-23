import 'package:flutter/material.dart';

const minimumBookingNotice = Duration(hours: 2);
const bookingNoticeMessage =
    'Vui lòng chọn giờ bắt đầu cách hiện tại ít nhất 2 giờ để tiếp tục thanh toán.';

bool canConfirmBookingAt(DateTime? startsAt) =>
    startsAt != null &&
    !startsAt.isBefore(DateTime.now().add(minimumBookingNotice));

Future<DateTime?> pickBookingTime(
  BuildContext context,
  DateTime? selected,
) async {
  final threshold = DateTime.now().add(minimumBookingNotice);
  final minute = DateTime(
    threshold.year,
    threshold.month,
    threshold.day,
    threshold.hour,
    threshold.minute,
  );
  final earliest = threshold.isAfter(minute)
      ? minute.add(const Duration(minutes: 1))
      : minute;
  final first = DateUtils.dateOnly(earliest);
  final last = first.add(const Duration(days: 365));
  final initial =
      selected != null &&
          !selected.isBefore(earliest) &&
          !DateUtils.dateOnly(selected).isAfter(last)
      ? selected
      : earliest;
  final day = await showDatePicker(
    context: context,
    firstDate: first,
    lastDate: last,
    initialDate: initial,
  );
  if (day == null || !context.mounted) return null;
  final time = await showTimePicker(
    context: context,
    initialTime: TimeOfDay.fromDateTime(initial),
  );
  if (time == null) return null;
  return DateTime(day.year, day.month, day.day, time.hour, time.minute);
}

Future<DateTime?> pickBookingEndTime(
  BuildContext context, {
  required DateTime start,
  DateTime? selectedEnd,
  int fallbackMinutes = 60,
}) async {
  final initial = selectedEnd != null && selectedEnd.isAfter(start)
      ? selectedEnd
      : start.add(Duration(minutes: fallbackMinutes > 0 ? fallbackMinutes : 60));
  final sameDayInitial =
      initial.year == start.year &&
          initial.month == start.month &&
          initial.day == start.day
      ? initial
      : DateTime(start.year, start.month, start.day, 23, 59);
  final time = await showTimePicker(
    context: context,
    initialTime: TimeOfDay.fromDateTime(sameDayInitial),
  );
  if (time == null) return null;
  return DateTime(start.year, start.month, start.day, time.hour, time.minute);
}

int calculateCarePriceVnd(
  int basePriceVnd,
  int baseDurationMinutes,
  int selectedMinutes,
) {
  final safeBaseMinutes = baseDurationMinutes < 1 ? 1 : baseDurationMinutes;
  if (selectedMinutes == safeBaseMinutes) {
    return basePriceVnd;
  }
  final double raw = basePriceVnd * (selectedMinutes / safeBaseMinutes);
  final int rounded = (raw / 1000.0).round() * 1000;
  return rounded < 1000 ? 1000 : rounded;
}
