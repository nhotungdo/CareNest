import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:flutter/material.dart';

import 'job_history_screen.dart';

class CareBookingScreen extends StatefulWidget {
  const CareBookingScreen({
    super.key,
    this.requestId,
    this.client,
    this.focusRating = false,
  });

  final String? requestId;
  final ApiClient? client;
  final bool focusRating;

  @override
  State<CareBookingScreen> createState() => _CareBookingScreenState();
}

class _CareBookingScreenState extends State<CareBookingScreen> {
  final _formKey = GlobalKey<FormState>();
  final _address = TextEditingController();
  final _money = RegExp(r'\B(?=(\d{3})+(?!\d))');
  Map<String, dynamic>? _booking;
  List<Map<String, dynamic>> _catalog = [];
  String? _serviceId;
  String? _elderId;
  String? _requestId;
  List<Map<String, dynamic>> _elders = [];
  DateTime? _starts;
  bool _busy = false;
  String? _error;

  ApiClient get _api => widget.client ?? ApiClient.instance;
  String get _path =>
      '/service-requests/${Uri.encodeComponent(_requestId!)}/booking';
  bool get _creating => _requestId == null;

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
      if (elders.length == 1) _selectElder(elders.single['id'] as String);
      return {};
    }
    final booking = await _api.get(_path);
    if (mounted && booking['confirmed'] != true) {
      final service = booking['service'] as Map<String, dynamic>?;
      _catalog = service == null ? [] : [service];
      _serviceId = service?['id'] as String?;
      _starts = DateTime.tryParse(booking['startsAt']?.toString() ?? '');
      _address.text = booking['address']?.toString() ?? '';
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
    } catch (_) {
      if (mounted) setState(() => _error = 'Không tải được thông tin booking.');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  String _formatMoney(Object? amount) =>
      "${amount.toString().replaceAllMapped(_money, (_) => '.')} ₫";

  String _formatTime(Object? value) {
    final date = value is DateTime
        ? value
        : DateTime.tryParse(value?.toString() ?? '');
    if (date == null) return 'Chưa chọn';
    String two(int n) => n.toString().padLeft(2, '0');
    return '${two(date.hour)}:${two(date.minute)} · ${two(date.day)}/${two(date.month)}/${date.year}';
  }

  Future<void> _pickTime() async {
    final now = DateTime.now();
    final first = DateTime(now.year, now.month, now.day);
    final selected = _starts;
    final last = first.add(const Duration(days: 365));
    final initial =
        selected != null && !selected.isBefore(first) && !selected.isAfter(last)
        ? selected
        : first;
    final day = await showDatePicker(
      context: context,
      firstDate: first,
      lastDate: last,
      initialDate: initial,
    );
    if (day == null || !mounted) return;
    final time = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(selected ?? now),
    );
    if (time == null || !mounted) return;
    setState(
      () => _starts = DateTime(
        day.year,
        day.month,
        day.day,
        time.hour,
        time.minute,
      ),
    );
  }

  Map<String, dynamic>? get _service =>
      _catalog.where((item) => item['id'] == _serviceId).firstOrNull;

  void _selectElder(String? id) {
    _elderId = id;
    final elder = _elders.where((item) => item['id'] == id).firstOrNull;
    _address.text = elder?['homeAddress']?.toString() ?? '';
  }

  void _confirm(Map<String, dynamic> booking) {
    final service = _service;
    final starts = _starts;
    if (!_formKey.currentState!.validate() || service == null) return;
    if (starts == null) {
      setState(() => _error = 'Chọn thời gian thực hiện.');
      return;
    }
    final body = <String, dynamic>{
      'catalogServiceId': service['id'],
      'version': booking['version'] ?? 0,
      'priceVnd': service['priceVnd'],
      'durationMinutes': service['durationMinutes'],
      'startsAt': starts.toIso8601String(),
      'address': _address.text.trim(),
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
    final canRate =
        paid &&
        booking?['status'] == 'COMPLETED' &&
        booking?['checkedOutAt'] != null &&
        booking?['careReport'] is Map<String, dynamic>;
    final rating = canRate
        ? Padding(
            padding: const EdgeInsets.only(bottom: 12),
            child: BookingRatingCard(
              key: ValueKey(booking?['id']),
              client: _api,
              bookingId: booking!['id'] as String,
            ),
          )
        : null;
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        title: Text(
          paid
              ? (booking?['status'] == null ? 'Biên nhận' : 'Chi tiết booking')
              : confirmed
              ? 'Thanh toán'
              : _creating
              ? 'Đặt dịch vụ mới'
              : 'Xác nhận đặt dịch vụ',
        ),
        backgroundColor: AppColors.card,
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
            if (booking != null) ...[
              if (paid) ...[
                if (widget.focusRating && rating != null) rating,
                if (booking['status'] != null) _bookingSummary(booking),
                if (booking['status'] != null) _progressCard(booking),
                if (booking['careReport']
                    case final Map<String, dynamic> report)
                  _card([CareReportBody(report: report)]),
                if (!widget.focusRating && rating != null) rating,
                _receipt(booking),
              ] else if (confirmed)
                _payment(booking)
              else
                _confirmation(booking),
            ],
          ],
        ),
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
            DropdownButtonFormField<String>(
              initialValue: _elderId,
              isExpanded: true,
              decoration: const InputDecoration(labelText: 'Người cao tuổi'),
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
            const SizedBox(height: 12),
            DropdownButtonFormField<String>(
              key: ValueKey(_serviceId),
              initialValue: _serviceId,
              isExpanded: true,
              decoration: const InputDecoration(labelText: 'Dịch vụ'),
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
          const SizedBox(height: 12),
          TextFormField(
            controller: _address,
            enabled: !_busy,
            readOnly: !_creating,
            maxLength: 500,
            maxLines: 2,
            decoration: const InputDecoration(labelText: 'Địa chỉ thực hiện'),
            validator: (value) =>
                (value ?? '').trim().isEmpty ? 'Nhập địa chỉ thực hiện.' : null,
          ),
          if (_creating)
            OutlinedButton.icon(
              onPressed: _busy ? null : _pickTime,
              icon: const Icon(Icons.calendar_month_outlined),
              label: Text(_formatTime(_starts)),
            )
          else
            Text('Giờ thực hiện · ${_formatTime(_starts)}'),
          if (service != null) ...[
            const SizedBox(height: 12),
            _card([
              Text("Thời lượng · ${service['durationMinutes']} phút"),
              Text('Tổng thanh toán · ${_formatMoney(service['priceVnd'])}'),
            ]),
          ],
          const SizedBox(height: 16),
          if (!_creating && service == null)
            const Text(
              'Dịch vụ không còn khả dụng. Bạn có thể đặt dịch vụ mới.',
            )
          else if (_creating || booking['demoEnabled'] == true)
            FilledButton(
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
    final amount = _formatMoney(booking['priceVnd']);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _card([
          Text(
            booking['serviceName'] as String,
            style: const TextStyle(fontWeight: FontWeight.bold),
          ),
          Text('Tổng thanh toán · $amount'),
          const Text('Chờ thanh toán'),
        ]),
        if (demo && pending) ...[
          const SizedBox(height: 16),
          const Center(child: Text('QR demo — không chuyển tiền')),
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
            child: const Text('Giả lập thành công'),
          ),
          OutlinedButton(
            onPressed: _busy ? null : () => _resolve(attempt!, 'FAILURE'),
            child: const Text('Giả lập thất bại'),
          ),
          TextButton(
            onPressed: _busy ? null : _load,
            child: const Text('Kiểm tra trạng thái'),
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
    final attempt = booking['payment'] as Map<String, dynamic>?;
    return _card([
      const Text('Thanh toán', style: AppTextStyles.heading2),
      _progressRow(
        Icons.check_circle_outline,
        'Đã thanh toán',
        _formatMoney(booking['priceVnd']),
      ),
      Text(
        'Thời điểm thanh toán · ${_formatTime(booking['paidAt'])}',
        style: AppTextStyles.body,
      ),
      Text("Mã booking · ${booking['id']}", style: AppTextStyles.caption),
      if (attempt != null)
        Text(
          "Mã giao dịch demo · ${attempt['id']}",
          style: AppTextStyles.caption,
        ),
    ]);
  }

  Widget _bookingSummary(Map<String, dynamic> booking) {
    final caregiverId = booking['caregiverId'] as String?;
    return _card([
      Text(booking['serviceName'] as String, style: AppTextStyles.heading2),
      CareStatusChip(status: booking['status']),
      if (booking['elderName'] case final String name)
        _progressRow(Icons.person_outline, 'Người cao tuổi', name),
      _progressRow(
        Icons.event_outlined,
        'Giờ đặt lịch',
        '${_formatTime(booking['startsAt'])} – ${_formatTime(booking['endsAt'])}',
      ),
      if (caregiverId != null)
        OutlinedButton.icon(
          icon: const Icon(Icons.person_search_outlined),
          onPressed: () => Navigator.of(context).push(
            MaterialPageRoute<void>(
              builder: (_) => CaregiverReviewsScreen(
                client: _api,
                caregiverId: caregiverId,
              ),
            ),
          ),
          label: Text(
            booking['caregiverName'] as String? ?? 'Hồ sơ người chăm sóc',
          ),
        ),
    ]);
  }

  Widget _progressCard(Map<String, dynamic> booking) {
    final progress = booking['careProgress'] as String?;
    return _card([
      const Text('Tiến độ chăm sóc', style: AppTextStyles.heading2),
      if (booking['checkedInAt'] != null)
        _progressRow(
          Icons.login,
          'Check-in thực tế',
          _formatTime(booking['checkedInAt']),
        ),
      if (booking['checkedInAt'] == null)
        const Text('Chưa ghi nhận check-in.', style: AppTextStyles.body),
      if (progress != null && progress.isNotEmpty)
        _progressRow(Icons.notes, 'Ghi chú tiến độ', progress)
      else if (booking['status'] == 'IN_PROGRESS')
        const Text('Caregiver chưa cập nhật ghi chú tiến độ.'),
      if (booking['checkedOutAt'] != null)
        _progressRow(
          Icons.logout,
          'Check-out thực tế',
          _formatTime(booking['checkedOutAt']),
        ),
      if (booking['status'] == 'ASSIGNED' ||
          booking['status'] == 'IN_PROGRESS' ||
          booking['status'] == 'FAMILY_APPROVED')
        TextButton.icon(
          onPressed: _busy ? null : _load,
          icon: const Icon(Icons.refresh),
          label: const Text('Cập nhật tiến độ'),
        ),
    ]);
  }

  Widget _progressRow(IconData icon, String label, String value) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 3),
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, color: AppColors.primary, size: 19),
        const SizedBox(width: 8),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(label, style: AppTextStyles.fieldLabel),
              Text(value, style: AppTextStyles.body),
            ],
          ),
        ),
      ],
    ),
  );

  Widget _card(List<Widget> children) => Card(
    color: AppColors.card,
    elevation: 0,
    margin: const EdgeInsets.only(bottom: 12),
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(16),
      side: const BorderSide(color: AppColors.cardBorder),
    ),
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
