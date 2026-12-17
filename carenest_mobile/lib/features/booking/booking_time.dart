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
