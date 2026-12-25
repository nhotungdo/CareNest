import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';
import 'package:flutter/material.dart';
import 'package:latlong2/latlong.dart';
import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';

import 'booking_time.dart';
import 'job_history_screen.dart';

class CareBookingScreen extends StatefulWidget {
  const CareBookingScreen({
    super.key,
    this.requestId,
    this.client,
    this.initialElderId,
  });

  final String? requestId;
  final String? initialElderId;
  final ApiClient? client;

  @override
  State<CareBookingScreen> createState() => _CareBookingScreenState();
}

class _CareBookingScreenState extends State<CareBookingScreen> {
  final _formKey = GlobalKey<FormState>();
  final _address = TextEditingController();
  LatLng? _servicePoint;
  final _money = RegExp(r'\B(?=(\d{3})+(?!\d))');
  Map<String, dynamic>? _booking;
  List<Map<String, dynamic>> _catalog = [];
  String? _serviceId;
  String? _elderId;
  String? _requestId;
  List<Map<String, dynamic>> _elders = [];
  DateTime? _starts;
  DateTime? _ends;
  String _paymentMode = 'PAY_NOW';
  bool _busy = false;
  String? _error;

  ApiClient get _api => widget.client ?? ApiClient.instance;
  String get _path =>
      '/service-requests/${Uri.encodeComponent(_requestId!)}/booking';
  bool get _creating => _requestId == null;
  bool get _usesDraftHomePoint =>
      !_creating && _booking?['servicePoint'] != null;

  @override
  void initState() {
    super.initState();
    _requestId = widget.requestId;
    _load();
  }

  @override
  void dispose() {
    _address.dispose();
    super.dispose();
  }

  Future<void> _load() => _request(() async {
    if (_creating) {
      final catalog = await _api.getResult('/service-requests/booking-catalog');
      final elders = <Map<String, dynamic>>[];
      int page = 0;
      int totalPages;
      do {
        final result = await _api.get('/elders?page=$page&size=50');
        elders.addAll(
          (result['items'] as List).whereType<Map<String, dynamic>>(),
        );
        totalPages = (result['totalPages'] as num?)?.toInt() ?? 1;
        page++;
      } while (page < totalPages);
      if (!mounted) return {};
      _catalog = (catalog.data as List)
          .whereType<Map<String, dynamic>>()
          .toList();
      _elders = elders;
      if (elders.isNotEmpty) {
        final initial = elders
            .where((elder) => elder['id'] == widget.initialElderId)
            .firstOrNull;
        _selectElder((initial ?? elders.first)['id'] as String);
      }
      return {};
    }
    final booking = await _api.get(_path);
    if (mounted && booking['confirmed'] != true) {
      final service = booking['service'] as Map<String, dynamic>?;
      _catalog = service == null ? [] : [service];
      _serviceId = service?['id'] as String?;
      _starts = DateTime.tryParse(booking['startsAt']?.toString() ?? '');
      _ends = DateTime.tryParse(booking['endsAt']?.toString() ?? '');
      _address.text = booking['address']?.toString() ?? '';
      _servicePoint = carePointFromJson(booking['servicePoint']);
      final mode = booking['paymentMethod']?.toString();
      if (mode == 'PAY_NOW' || mode == 'PAY_LATER') {
        _paymentMode = mode!;
      }
    }
    return booking;
  });

  Future<void> _request(Future<Map<String, dynamic>> Function() send) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final booking = await send();
      if (mounted) setState(() => _booking = booking);
    } on ApiException catch (error) {
      if (mounted) setState(() => _error = error.message);
      if (error.statusCode == 409 && !_creating && _requestId != null) {
        try {
          final latest = await _api.get(_path);
          if (mounted) setState(() => _booking = latest);
        } catch (_) {}
      }
    } catch (_) {
      if (mounted) setState(() => _error = 'Không tải được thông tin booking.');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  String _formatMoney(Object? amount) =>
      "${amount.toString().replaceAllMapped(_money, (_) => '.')} ₫";

  DateTime? _parseDate(Object? value) => value is DateTime
      ? value
      : DateTime.tryParse(value?.toString() ?? '');

  String _formatClock(DateTime date) {
    String two(int n) => n.toString().padLeft(2, '0');
    return '${two(date.hour)}:${two(date.minute)}';
  }

  String _formatDate(DateTime date) {
    String two(int n) => n.toString().padLeft(2, '0');
    return '${two(date.day)}/${two(date.month)}/${date.year}';
  }

  String _formatTime(Object? value) {
    final date = _parseDate(value);
    if (date == null) return 'Chưa chọn';
    return '${_formatClock(date)} · ${_formatDate(date)}';
  }

  String _formatRange(Object? startsValue, Object? endsValue) {
    final starts = _parseDate(startsValue);
    final ends = _parseDate(endsValue);
    if (starts == null) return 'Chưa chọn';
    if (ends == null || !ends.isAfter(starts)) return _formatTime(starts);
    return '${_formatClock(starts)} – ${_formatClock(ends)} · ${_formatDate(starts)}';
  }

  int get _baseDurationMinutes =>
      (_service?['durationMinutes'] as num?)?.toInt() ?? 0;

  int get _basePriceVnd => (_service?['priceVnd'] as num?)?.toInt() ?? 0;

  int get _effectiveDurationMinutes {
    if (_creating && _starts != null && _ends != null && _ends!.isAfter(_starts!)) {
      return _ends!.difference(_starts!).inMinutes;
    }
    return _baseDurationMinutes;
  }

  int get _effectivePriceVnd {
    if (_service == null) return 0;
    if (_creating && _starts != null && _ends != null && _ends!.isAfter(_starts!)) {
      return calculateCarePriceVnd(
        _basePriceVnd,
        _baseDurationMinutes,
        _effectiveDurationMinutes,
      );
    }
    return _basePriceVnd;
  }

  DateTime _defaultEndForStart(DateTime start, int durationMinutes) {
    final safeMinutes = durationMinutes > 0 ? durationMinutes : 60;
    final candidate = start.add(Duration(minutes: safeMinutes));
    if (candidate.year == start.year &&
        candidate.month == start.month &&
        candidate.day == start.day) {
      return candidate;
    }
    return DateTime(start.year, start.month, start.day, 23, 59);
  }

  Future<void> _pickTime() async {
    final value = await pickBookingTime(context, _starts);
    if (value == null || !mounted) return;
    final previousMinutes =
        _starts != null && _ends != null && _ends!.isAfter(_starts!)
            ? _ends!.difference(_starts!).inMinutes
            : (_baseDurationMinutes > 0 ? _baseDurationMinutes : 60);
    setState(() {
      _starts = value;
      final candidateEnd = _defaultEndForStart(value, previousMinutes);
      _ends = candidateEnd.isAfter(value) ? candidateEnd : null;
      _error = null;
    });
  }

  Future<void> _pickEndTime() async {
    if (_starts == null) {
      await _pickTime();
      if (_starts == null || !mounted) return;
    }
    final picked = await pickBookingEndTime(
      context,
      start: _starts!,
      selectedEnd: _ends,
      fallbackMinutes: _baseDurationMinutes > 0 ? _baseDurationMinutes : 60,
    );
    if (picked == null || !mounted) return;
    if (!picked.isAfter(_starts!)) {
      setState(() => _error = 'Giờ kết thúc phải sau giờ bắt đầu.');
      return;
    }
    setState(() {
      _ends = picked;
      _error = null;
    });
  }

  Map<String, dynamic>? get _service =>
      _catalog.where((item) => item['id'] == _serviceId).firstOrNull;

  void _selectElder(String? id) {
    if (_elderId == id) return;
    _elderId = id;
    final elder = _elders.where((item) => item['id'] == id).firstOrNull;
    _address.text = elder?['homeAddress']?.toString() ?? '';
    _servicePoint = carePointFromJson(elder?['homePoint']);
  }

  void _confirm(Map<String, dynamic> booking) {
    final service = _service;
    final starts = _starts;
    final ends = _ends;
    if (!_formKey.currentState!.validate() || service == null) return;
    if (starts == null) {
      setState(() => _error = 'Chọn thời gian thực hiện.');
      return;
    }
    if (_creating && (ends == null || !ends.isAfter(starts))) {
      setState(() => _error = 'Chọn giờ kết thúc sau giờ bắt đầu.');
      return;
    }
    if (!canConfirmBookingAt(starts)) {
      setState(
        () => _error = 'Vui lòng đặt lịch trước giờ chăm sóc ít nhất 2 giờ.',
      );
      return;
    }
    final point = _servicePoint;
    if (point == null) {
      setState(() => _error = 'Xác nhận vị trí thực hiện trên bản đồ.');
      return;
    }
    final body = <String, dynamic>{
      'catalogServiceId': service['id'],
      'version': booking['version'] ?? 0,
      'priceVnd': _effectivePriceVnd,
      'durationMinutes': _effectiveDurationMinutes,
      'startsAt': starts.toIso8601String(),
      'address': _address.text.trim(),
      'paymentMethod': _paymentMode,
      if (!_usesDraftHomePoint) 'servicePoint': carePointJson(point),
    };
    _request(() async {
      if (!_creating) return _api.put(_path, body: body);
      final elderId = Uri.encodeQueryComponent(_elderId!);
      final created = await _api.post(
        '/service-requests/booking?elderId=$elderId',
        body: body,
      );
      _requestId = created['id'] as String;
      return created;
    });
  }

  @override
  Widget build(BuildContext context) {
    final booking = _booking;
    final paid = booking?['paidAt'] != null;
    final confirmed = booking?['confirmed'] == true;
    final payLater = booking?['paymentMethod'] == 'PAY_LATER';
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        title: Text(
          paid
              ? 'Biên nhận'
              : (confirmed && payLater)
              ? 'Chi tiết lịch hẹn'
              : confirmed
              ? 'Thanh toán'
              : _creating
              ? 'Đặt dịch vụ mới'
              : 'Xác nhận đặt dịch vụ',
        ),
        backgroundColor: AppColors.card,
        titleTextStyle: AppTextStyles.heading2,
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            if (_busy) const LinearProgressIndicator(),
            if (_error != null) ...[
              Text(_error!, style: const TextStyle(color: AppColors.danger)),
              TextButton(
                onPressed: _busy ? null : _load,
                child: const Text('Tải lại thông tin'),
              ),
            ],
            if (booking != null)
              if (paid) ...[
                _receipt(booking),
                if (booking['careProgress'] case final String notes)
                  CareProgressCard(notes: notes),
                if (booking['careReport']
                    case final Map<String, dynamic> report) ...[
                  const SizedBox(height: 12),
                  AuthCard(
                    padding: const EdgeInsets.all(16),
                    child: CareReportBody(report: report),
                  ),
                ],
                if (booking['reviewable'] == true) ...[
                  const SizedBox(height: 12),
                  BookingRatingCard(
                    client: _api,
                    bookingId: booking['id'] as String,
                  ),
                ],
                const SizedBox(height: 12),
                _paymentReceipt(booking),
              ] else if (confirmed && payLater) ...[
                _receipt(booking),
                if (booking['careProgress'] case final String notes)
                  CareProgressCard(notes: notes),
                if (booking['careReport']
                    case final Map<String, dynamic> report) ...[
                  const SizedBox(height: 12),
                  AuthCard(
                    padding: const EdgeInsets.all(16),
                    child: CareReportBody(report: report),
                  ),
                ],
                if (booking['reviewable'] == true) ...[
                  const SizedBox(height: 12),
                  BookingRatingCard(
                    client: _api,
                    bookingId: booking['id'] as String,
                  ),
                ],
                const SizedBox(height: 12),
                _payLaterSummary(booking),
              ] else if (confirmed)
                _payment(booking)
              else
                _confirmation(booking),
          ],
        ),
      ),
    );
  }

  InputDecoration _bookingField(String label, IconData icon) {
    final border = OutlineInputBorder(
      borderRadius: BorderRadius.circular(14),
      borderSide: const BorderSide(color: AppColors.inputBorder),
    );
    return InputDecoration(
      labelText: label,
      prefixIcon: Icon(icon, color: AppColors.primary, size: 21),
      filled: true,
      fillColor: AppColors.card,
      border: border,
      enabledBorder: border,
      focusedBorder: border.copyWith(
        borderSide: const BorderSide(color: AppColors.primary, width: 1.5),
      ),
    );
  }

  Widget _costSummary(Map<String, dynamic> service) {
    Widget line(String label, String value, TextStyle style) => Wrap(
      alignment: WrapAlignment.spaceBetween,
      crossAxisAlignment: WrapCrossAlignment.center,
      spacing: 12,
      runSpacing: 4,
      children: [
        Text(label, style: AppTextStyles.inputText),
        Text(value, style: style),
      ],
    );

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.primaryLight,
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          line(
            'Thời lượng',
            "${service['durationMinutes']} phút",
            AppTextStyles.inputText.copyWith(fontWeight: FontWeight.w600),
          ),
          const Divider(height: 24, color: AppColors.cardBorder),
          line(
            'Tổng thanh toán',
            _formatMoney(service['priceVnd']),
            AppTextStyles.heading2.copyWith(color: AppColors.primary),
          ),
        ],
      ),
    );
  }

  Widget _confirmation(Map<String, dynamic> booking) {
    final service = _service;
    return Form(
      key: _formKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (!_creating) ...[
            _card([
              const Text(
                'Đã duyệt yêu cầu',
                style: TextStyle(
                  color: AppColors.primary,
                  fontWeight: FontWeight.bold,
                ),
              ),
              Text(
                "${booking['elderName']} · ${service?['name'] ?? booking['serviceName']}",
              ),
            ]),
            const SizedBox(height: 14),
          ],
          if (_creating) ...[
            const SizedBox(height: 6),
            DropdownButtonFormField<String>(
              initialValue: _elderId,
              isExpanded: true,
              style: AppTextStyles.inputText,
              decoration: _bookingField(
                'Người cao tuổi',
                Icons.person_outline_rounded,
              ),
              items: [
                for (final elder in _elders)
                  DropdownMenuItem(
                    value: elder['id'] as String,
                    child: Text(elder['fullName'] as String),
                  ),
              ],
              onChanged: _busy
                  ? null
                  : (value) => setState(() => _selectElder(value)),
              validator: (value) =>
                  value == null ? 'Chọn người cao tuổi.' : null,
            ),
            const SizedBox(height: 18),
            DropdownButtonFormField<String>(
              key: ValueKey(_serviceId),
              initialValue: _serviceId,
              isExpanded: true,
              style: AppTextStyles.inputText,
              decoration: _bookingField(
                'Dịch vụ',
                Icons.volunteer_activism_outlined,
              ),
              items: [
                for (final item in _catalog)
                  DropdownMenuItem(
                    value: item['id'] as String,
                    child: Text(item['name'] as String),
                  ),
              ],
              onChanged: _busy
                  ? null
                  : (value) => setState(() => _serviceId = value),
              validator: (value) => value == null
                  ? 'Chọn dịch vụ từ danh mục đang cung cấp.'
                  : null,
            ),
          ],
          SizedBox(height: _creating ? 18 : 12),
          TextFormField(
            controller: _address,
            onChanged: (_) {
              if (_servicePoint != null) setState(() => _servicePoint = null);
            },
            enabled: !_busy,
            readOnly: !_creating,
            maxLength: 500,
            maxLines: 2,
            style: _creating ? AppTextStyles.inputText : null,
            decoration: _creating
                ? _bookingField('Địa chỉ thực hiện', Icons.home_outlined)
                : const InputDecoration(labelText: 'Địa chỉ thực hiện'),
            validator: (value) =>
                (value ?? '').trim().isEmpty ? 'Nhập địa chỉ thực hiện.' : null,
          ),
          if (_usesDraftHomePoint)
            const Text('Dùng vị trí nhà đã xác nhận.')
          else
            OutlinedButtonTheme(
              data: _creating
                  ? OutlinedButtonThemeData(
                      style: OutlinedButton.styleFrom(
                        minimumSize: const Size.fromHeight(46),
                        foregroundColor: AppColors.primary,
                        backgroundColor: AppColors.primaryLight,
                        side: BorderSide.none,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 10,
                        ),
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(12),
                        ),
                      ),
                    )
                  : OutlinedButtonTheme.of(context),
              child: CareLocationButton(
                address: _address,
                point: _servicePoint,
                onConfirmed: _busy
                    ? null
                    : (point) => setState(() => _servicePoint = point),
              ),
            ),
          if (_creating) ...[
            const SizedBox(height: 16),
            OutlinedButton(
              style: OutlinedButton.styleFrom(
                backgroundColor: AppColors.card,
                side: const BorderSide(color: AppColors.inputBorder),
                padding: const EdgeInsets.symmetric(
                  horizontal: 14,
                  vertical: 15,
                ),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
              ),
              onPressed: _busy ? null : _pickTime,
              child: Row(
                children: [
                  const Icon(Icons.calendar_month_outlined, size: 21),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Wrap(
                      alignment: WrapAlignment.spaceBetween,
                      spacing: 8,
                      runSpacing: 4,
                      children: [
                        const Text(
                          'Giờ bắt đầu',
                          style: AppTextStyles.inputText,
                        ),
                        Text(_starts == null ? 'Chưa chọn' : _formatTime(_starts)),
                      ],
                    ),
                  ),
                  const SizedBox(width: 6),
                  const Icon(Icons.chevron_right_rounded, size: 20),
                ],
              ),
            ),
            const SizedBox(height: 8),
            OutlinedButton.icon(
              onPressed: _busy ? null : _pickEndTime,
              icon: const Icon(Icons.schedule_outlined),
              label: Text(
                _ends == null
                    ? 'Chọn giờ kết thúc'
                    : 'Kết thúc · ${_formatTime(_ends)}',
              ),
            ),
          ] else
            Text(
              _ends != null
                  ? 'Giờ thực hiện · ${_formatRange(_starts, _ends)}'
                  : 'Giờ thực hiện · ${_formatTime(_starts)}',
            ),
          if (service != null) ...[
            SizedBox(height: _creating ? 18 : 12),
            _card([
              if (_creating &&
                  _starts != null &&
                  _ends != null &&
                  _ends!.isAfter(_starts!))
                Text('Khung giờ · ${_formatRange(_starts, _ends)}'),
              Text('Thời lượng · $_effectiveDurationMinutes phút'),
              Text('Tổng thanh toán · ${_formatMoney(_effectivePriceVnd)}'),
            ]),
          ],
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: _paymentModeOption(
                  value: 'PAY_NOW',
                  title: 'Thanh toán online (QR)',
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: _paymentModeOption(
                  value: 'PAY_LATER',
                  title: 'Trả trực tiếp Caregiver',
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          if (!_creating && service == null)
            const Text(
              'Dịch vụ không còn khả dụng. Bạn có thể đặt dịch vụ mới.',
            )
          else if (_creating || booking['demoEnabled'] == true)
            FilledButton(
              style: _creating
                  ? FilledButton.styleFrom(
                      minimumSize: const Size.fromHeight(52),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(14),
                      ),
                      textStyle: const TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w600,
                      ),
                    )
                  : null,
              onPressed: _busy ? null : () => _confirm(booking),
              child: const Text('Xác nhận booking'),
            )
          else
            const Text('Thanh toán mô phỏng chưa bật trên backend này.'),
        ],
      ),
    );
  }

  Widget _payment(Map<String, dynamic> booking) {
    final attempt = booking['payment'] as Map<String, dynamic>?;
    final pending = attempt?['status'] == 'PENDING';
    final demo = booking['demoEnabled'] == true;
    final lockedByOther = booking['paymentLockedByOther'] == true;
    final lockedByName = booking['paymentLockedByName']?.toString();
    final lockExpiresAt = booking['paymentLockExpiresAt'];
    final amount = _formatMoney(booking['priceVnd']);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _card([
          Text(
            booking['serviceName'] as String,
            style: const TextStyle(fontWeight: FontWeight.bold),
          ),
          if (booking['startsAt'] != null && booking['endsAt'] != null)
            Text('Khung giờ · ${_formatRange(booking['startsAt'], booking['endsAt'])}'),
          Text('Tổng thanh toán · $amount'),
          const Text('Chờ thanh toán'),
        ]),
        if (booking['matchingState'] == 'MATCHING_FAILED') ...[
          const SizedBox(height: 16),
          const Text(
            'Đã quá thời gian thanh toán để hệ thống kịp tìm người chăm sóc. Vui lòng đặt lại vào ngày mai.',
            style: TextStyle(color: AppColors.danger),
          ),
        ] else if (lockedByOther) ...[
          const SizedBox(height: 16),
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: const Color(0xFFFEF3C7),
              borderRadius: BorderRadius.circular(14),
              border: Border.all(color: const Color(0xFFF59E0B)),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: 6,
              children: [
                const Text(
                  'Đang có thiết bị khác thanh toán',
                  style: TextStyle(
                    color: Color(0xFF92400E),
                    fontWeight: FontWeight.w700,
                  ),
                ),
                Text(
                  '${lockedByName ?? 'Một thiết bị khác'} đang giữ phiên thanh toán cho đơn này. Luồng thanh toán tạm khóa để chỉ một thiết bị thanh toán.',
                  style: const TextStyle(color: Color(0xFF78350F)),
                ),
                if (lockExpiresAt != null)
                  Text(
                    'Khóa phiên đến · ${_formatTime(lockExpiresAt)}',
                    style: const TextStyle(
                      color: Color(0xFF92400E),
                      fontSize: 12.5,
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: 12),
          OutlinedButton.icon(
            onPressed: _busy ? null : _load,
            icon: const Icon(Icons.refresh),
            label: const Text('Cập nhật trạng thái'),
          ),
        ] else if (demo && pending) ...[
          const SizedBox(height: 16),
          const Text(
            'QR demo — không chuyển tiền',
            textAlign: TextAlign.center,
            style: TextStyle(fontWeight: FontWeight.w600),
          ),
          const SizedBox(height: 8),
          Image.asset(
            'assets/images/carenest_payment_demo_qr.png',
            width: 164,
            height: 164,
            semanticLabel: 'Mã QR thanh toán mô phỏng',
            filterQuality: FilterQuality.none,
          ),
          Center(
            child: Text('Hạn phiên · ${_formatTime(attempt?['expiresAt'])}'),
          ),
          const SizedBox(height: 8),
          FilledButton(
            onPressed: _busy ? null : () => _resolve(attempt!, 'SUCCESS'),
            child: const Text('Xác nhận thanh toán'),
          ),
          const SizedBox(height: 6),
          OutlinedButton(
            onPressed: _busy ? null : () => _resolve(attempt!, 'FAILURE'),
            child: const Text('Hủy phiên thanh toán'),
          ),
        ] else if (demo) ...[
          const SizedBox(height: 16),
          Text(switch (attempt?['status']) {
            'FAILED' => 'Thanh toán thất bại.',
            'EXPIRED' => 'Phiên thanh toán đã hết hạn.',
            _ => 'Chưa có phiên thanh toán.',
          }),
          FilledButton(
            onPressed: _busy
                ? null
                : () => _request(() => _api.post('$_path/payment-attempts')),
            child: const Text('Thử lại thanh toán'),
          ),
        ],
        TextButton(
          onPressed: _busy ? null : () => Navigator.pop(context),
          child: const Text('Quay lại'),
        ),
      ],
    );
  }

  void _resolve(Map<String, dynamic> attempt, String outcome) {
    final id = Uri.encodeComponent(attempt['id'] as String);
    _request(
      () => _api.put(
        '$_path/payment-attempts/$id/demo-result',
        body: {'outcome': outcome},
      ),
    );
  }

  Widget _receipt(Map<String, dynamic> booking) {
    final checkedIn = booking['checkedInAt'];
    final checkedOut = booking['checkedOutAt'];
    final status = checkedOut != null
        ? 'COMPLETED'
        : checkedIn != null
        ? 'IN_PROGRESS'
        : null;
    final matchingMessage = switch (booking['matchingState']) {
      'MATCHING_FAILED' => 'Đã hết hạn tìm người chăm sóc cho ca này.',
      'CONFIRMED' => 'Đã phân công người chăm sóc.',
      'RETRY_WAIT' => 'Chưa tìm được người chăm sóc. Hệ thống sẽ tự tìm lại.',
      'INVITING' || 'NOT_STARTED' =>
        booking['matchingWarnedAt'] != null
            ? 'Chưa tìm được người chăm sóc. Hệ thống vẫn đang tìm.'
            : 'Đang tìm người chăm sóc.',
      'NEEDS_MANAGER' => 'Quản lý đang cần xử lý phân công.',
      _ => null,
    };
    return AuthCard(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: 12,
        children: [
          Text(booking['serviceName'] as String, style: AppTextStyles.heading1),
          if (status != null)
            CareStatusChip(status: status)
          else if (matchingMessage != null)
            Text(matchingMessage, style: AppTextStyles.subtitle),
          const Divider(height: 1, color: AppColors.cardBorder),
          _receiptLine(
            Icons.calendar_today_outlined,
            'Lịch hẹn · ${booking['endsAt'] != null ? _formatRange(booking['startsAt'], booking['endsAt']) : _formatTime(booking['startsAt'])}',
          ),
          if (checkedIn != null)
            _receiptLine(
              Icons.login,
              'Check-in thực tế · ${_formatTime(checkedIn)}',
            ),
          if (checkedOut != null)
            _receiptLine(
              Icons.logout,
              'Check-out thực tế · ${_formatTime(checkedOut)}',
            ),
          if (checkedOut == null)
            OutlinedButton.icon(
              onPressed: _busy ? null : _load,
              icon: const Icon(Icons.refresh),
              label: const Text('Cập nhật trạng thái ca'),
            ),
        ],
      ),
    );
  }

  Widget _receiptLine(IconData icon, String text) => Row(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Icon(icon, size: 18, color: AppColors.primary),
      const SizedBox(width: 10),
      Expanded(child: Text(text, style: AppTextStyles.body)),
    ],
  );

  Widget _payLaterSummary(Map<String, dynamic> booking) {
    return AuthCard(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: 8,
        children: [
          const Text(
            'Thanh toán sau cho người chăm sóc',
            style: AppTextStyles.heading2,
          ),
          Text(
            _formatMoney(booking['priceVnd']),
            style: AppTextStyles.heading1.copyWith(color: AppColors.primary),
          ),
          const Text(
            'Khách hàng thanh toán trực tiếp cho Caregiver. Caregiver sẽ xác nhận đã nhận đủ sau khi hoàn thành ca.',
            style: AppTextStyles.body,
          ),
          SelectableText(
            "Mã booking · ${booking['id']}",
            style: AppTextStyles.caption,
          ),
        ],
      ),
    );
  }

  Widget _paymentReceipt(Map<String, dynamic> booking) {
    final attempt = booking['payment'] as Map<String, dynamic>?;
    final payLater = booking['paymentMethod'] == 'PAY_LATER';
    return AuthCard(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: 8,
        children: [
          Text(
            payLater ? 'Đã thanh toán cho Caregiver' : 'Đã thanh toán',
            style: AppTextStyles.heading2,
          ),
          Text(
            _formatMoney(booking['priceVnd']),
            style: AppTextStyles.heading1.copyWith(color: AppColors.primary),
          ),
          Text(
            payLater && booking['paidAt'] == null
                ? 'Khách thanh toán trực tiếp cho Caregiver khi hoàn thành ca.'
                : 'Thời điểm thanh toán · ${_formatTime(booking['paidAt'])}',
            style: AppTextStyles.body,
          ),
          if (payLater)
            const Text(
              'Hình thức · Thanh toán trực tiếp cho Caregiver (đã xác nhận nhận đủ)',
              style: AppTextStyles.body,
            ),
          SelectableText(
            "Mã booking · ${booking['id']}",
            style: AppTextStyles.caption,
          ),
          if (attempt != null)
            Text(
              "Mã giao dịch demo · ${attempt['id']}",
              style: AppTextStyles.caption,
            ),
        ],
      ),
    );
  }

  Widget _paymentModeOption({
    required String value,
    required String title,
  }) {
    final selected = _paymentMode == value;
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: _busy ? null : () => setState(() => _paymentMode = value),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
        decoration: BoxDecoration(
          color: selected ? AppColors.primaryLight : AppColors.card,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(
            color: selected ? AppColors.primary : AppColors.cardBorder,
            width: selected ? 1.5 : 1,
          ),
        ),
        child: Row(
          children: [
            Icon(
              selected ? Icons.radio_button_checked : Icons.radio_button_off,
              color: selected ? AppColors.primary : AppColors.textSecondary,
              size: 18,
            ),
            const SizedBox(width: 6),
            Expanded(
              child: Text(
                title,
                style: TextStyle(
                  fontSize: 12.5,
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
                  color: selected ? AppColors.primary : AppColors.textPrimary,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _card(List<Widget> children) => Card(
    color: AppColors.card,
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 6,
        children: children,
      ),
    ),
  );
}
