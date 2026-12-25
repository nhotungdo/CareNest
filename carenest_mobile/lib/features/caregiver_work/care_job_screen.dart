import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';

import '../../core/constants/app_colors.dart';
import '../../core/constants/app_text_styles.dart';
import '../../core/network/api_client.dart';
import '../../shared/widgets/auth_ui.dart';
import 'caregiver_wallet_screen.dart';

const carePhysical = {
  'STABLE': 'Ổn định',
  'TIRED': 'Mệt mỏi',
  'ABNORMAL': 'Bất thường',
  'NOT_ASSESSED': 'Không đánh giá được',
};
const careMental = {
  'HAPPY': 'Vui vẻ',
  'NORMAL': 'Bình thường',
  'ANXIOUS': 'Lo lắng',
  'SAD': 'Buồn bã',
  'NOT_ASSESSED': 'Không đánh giá được',
};

class CareJobScreen extends StatefulWidget {
  const CareJobScreen({super.key, required this.client, required this.id});

  final ApiClient client;
  final String id;

  @override
  State<CareJobScreen> createState() => _CareJobScreenState();
}

class _CareJobScreenState extends State<CareJobScreen> {
  final _progress = TextEditingController();
  final _reason = TextEditingController();
  final _summary = TextEditingController();
  final _incidentDescription = TextEditingController();
  final _familyNotes = TextEditingController();
  final _form = GlobalKey<FormState>();
  Map<String, dynamic>? _job;
  Stopwatch? _elapsed;
  StreamIterator<Position>? _checkInPositions;
  String? _physical;
  String? _mental;
  bool? _incident;
  bool _busy = false;
  bool _report = false;
  String? _error;

  String get _path =>
      '/caregiver-work-settings/me/jobs/${Uri.encodeComponent(widget.id)}/care';

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    unawaited(_checkInPositions?.cancel());
    for (final controller in [
      _progress,
      _reason,
      _summary,
      _incidentDescription,
      _familyNotes,
    ]) {
      controller.dispose();
    }
    super.dispose();
  }

  DateTime? _localTime(Object? raw) {
    if (raw is! String) return null;
    return DateTime.tryParse('${raw}Z');
  }

  DateTime? get _serverTime =>
      _localTime(_job?['serverTime'])?.add(_elapsed?.elapsed ?? Duration.zero);

  bool get _afterStart {
    final start = _localTime(_job?['startsAt']);
    return start != null && (_serverTime?.isAfter(start) ?? false);
  }

  Future<void> _load() => _run(() => widget.client.get(_path));

  Future<void> _run(Future<Map<String, dynamic>> Function() request) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final result = await request();
      if (!mounted) return;
      setState(() {
        _job = result;
        _elapsed = Stopwatch()..start();
        _progress.text = result['progress'] as String? ?? '';
        if (result['status'] == 'COMPLETED') _report = false;
      });
    } on ApiException catch (error) {
      if (mounted) setState(() => _error = error.message);
    } catch (_) {
      if (mounted) {
        setState(
          () => _error = 'Không tải được thông tin ca. Vui lòng thử lại.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _checkIn() async {
    await _load();
    if (!mounted || _error != null || _job?['status'] != 'ASSIGNED') return;
    final late = _afterStart;
    if (late) {
      _reason.clear();
      final accepted = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Lý do check-in muộn'),
          content: TextField(controller: _reason, maxLength: 500),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text('Hủy'),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Check-in'),
            ),
          ],
        ),
      );
      if (!mounted || accepted != true) return;
      if (_reason.text.trim().isEmpty) {
        setState(() => _error = 'Nhập lý do check-in muộn.');
        return;
      }
    }
    final reason = _reason.text.trim();
    await _run(() async {
      final position = await _currentCheckInPosition();
      if (!mounted) {
        return <String, dynamic>{};
      }
      return widget.client.put(
        '$_path/check-in',
        body: {
          if (late) 'reason': reason,
          'location': {
            'latitude': position.latitude,
            'longitude': position.longitude,
            'capturedAt': position.timestamp.toUtc().toIso8601String(),
          },
        },
      );
    });
  }

  Future<Position> _currentCheckInPosition() async {
    try {
      if (!await Geolocator.isLocationServiceEnabled()) {
        throw const ApiException(
          message: 'Hãy bật định vị trên thiết bị để check-in.',
        );
      }
      var permission = await Geolocator.checkPermission();
      if (permission == LocationPermission.denied) {
        permission = await Geolocator.requestPermission();
      }
      if (permission == LocationPermission.deniedForever) {
        throw const ApiException(
          message: 'Hãy mở Cài đặt và cấp quyền vị trí chính xác cho CareNest.',
        );
      }
      if (permission != LocationPermission.whileInUse &&
          permission != LocationPermission.always) {
        throw const ApiException(message: 'Cần cấp quyền vị trí để check-in.');
      }
      if (!mounted) {
        throw const ApiException(message: 'Đã hủy lấy vị trí.');
      }
      return await _waitForFreshPosition();
    } on ApiException {
      rethrow;
    } on TimeoutException {
      throw const ApiException(
        message: 'Hết thời gian lấy vị trí. Hãy thử lại ở nơi thoáng.',
      );
    } catch (_) {
      throw const ApiException(
        message: 'Không lấy được vị trí. Hãy kiểm tra định vị và thử lại.',
      );
    }
  }

  Future<Position> _waitForFreshPosition() async {
    const maxWait = Duration(seconds: 20);
    final settings = defaultTargetPlatform == TargetPlatform.android
        ? AndroidSettings(
            accuracy: LocationAccuracy.high,
            intervalDuration: const Duration(seconds: 1),
          )
        : const LocationSettings(accuracy: LocationAccuracy.high);

    Position? bestSample;
    try {
      final quick = await Geolocator.getCurrentPosition(
        locationSettings: settings,
      ).timeout(const Duration(seconds: 8));
      final age = DateTime.now().difference(quick.timestamp);
      if (age <= const Duration(seconds: 25) &&
          age >= const Duration(seconds: -5)) {
        if (quick.accuracy <= 80) {
          return quick;
        }
        bestSample = quick;
      }
    } catch (_) {
      // Fall back to stream sampling below.
    }

    final positions = StreamIterator(
      Geolocator.getPositionStream(locationSettings: settings),
    );
    _checkInPositions = positions;
    final elapsed = Stopwatch()..start();
    try {
      while (elapsed.elapsed < maxWait) {
        final Duration waitStep = bestSample != null
            ? const Duration(seconds: 3)
            : maxWait - elapsed.elapsed;
        final bool hasNext;
        try {
          hasNext = await positions.moveNext().timeout(waitStep);
        } on TimeoutException {
          if (bestSample != null) {
            return bestSample;
          }
          rethrow;
        }
        if (!hasNext) break;
        final sample = positions.current;
        final age = DateTime.now().difference(sample.timestamp);
        if (age <= const Duration(seconds: 25) &&
            age >= const Duration(seconds: -5)) {
          if (bestSample == null || sample.accuracy < bestSample.accuracy) {
            bestSample = sample;
          }
          if (sample.accuracy <= 80 ||
              elapsed.elapsed >= const Duration(seconds: 5)) {
            return bestSample;
          }
        }
      }
      if (bestSample != null) {
        return bestSample;
      }
    } finally {
      _checkInPositions = null;
      await positions.cancel();
    }
    throw const ApiException(
      message: 'Chưa có mẫu vị trí mới. Hãy thử lại ở nơi thoáng.',
    );
  }

  void _checkout() {
    if (!(_form.currentState?.validate() ?? false)) return;
    final reason = _reason.text.trim();
    if (_afterStart && reason.isEmpty) {
      setState(() => _error = 'Nhập lý do check-out sau giờ bắt đầu dịch vụ.');
      return;
    }
    _run(
      () => widget.client.put(
        '$_path/check-out',
        body: {
          'physical': _physical,
          'mental': _mental,
          'summary': _summary.text.trim(),
          'incident': _incident,
          if (_incident == true)
            'incidentDescription': _incidentDescription.text.trim(),
          'familyNotes': _familyNotes.text.trim(),
          if (reason.isNotEmpty) 'reason': reason,
        },
      ),
    );
  }

  Future<void> _confirmPayLaterPayment(Map<String, dynamic> job) async {
    if (_busy) return;
    final String grossText = formatCaregiverVnd(job['bookedPriceVnd']);
    final String feeText = formatCaregiverVnd(job['platformFeeVnd']);
    final bool? accepted = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Xác nhận đã nhận đủ thanh toán'),
        content: Text(
          'Bạn xác nhận đã nhận đủ $grossText từ khách hàng?\n\nHệ thống sẽ tự động trừ $feeText hoa hồng (10%) trong Ví Caregiver của bạn.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Chưa nhận đủ'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Xác nhận nhận đủ'),
          ),
        ],
      ),
    );
    if (!mounted || accepted != true) return;
    await _run(() => widget.client.put('$_path/confirm-payment'));
  }

  String _date(Object? value) =>
      value?.toString().replaceFirst('T', ' ').split('.').first ?? '—';

  @override
  Widget build(BuildContext context) {
    final job = _job;
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        titleTextStyle: AppTextStyles.heading2,
        title: Text(_report ? 'Báo cáo chăm sóc' : 'Thực hiện ca chăm sóc'),
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (_busy) const LinearProgressIndicator(),
          if (_error != null)
            Text(
              _error!,
              style: AppTextStyles.body.copyWith(color: AppColors.danger),
            ),
          if (job == null && !_busy)
            TextButton(onPressed: _load, child: const Text('Tải lại')),
          if (job != null) ...[
            AuthCard(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: 10,
                children: [
                  Container(
                    padding: const EdgeInsets.all(16),
                    decoration: BoxDecoration(
                      color: AppColors.primary,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Row(
                      children: [
                        const CircleAvatar(
                          backgroundColor: AppColors.primaryLight,
                          foregroundColor: AppColors.primary,
                          child: Icon(Icons.elderly_rounded),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const Text(
                                'Người cao tuổi',
                                style: TextStyle(
                                  color: AppColors.mintBadge,
                                  fontSize: 13,
                                ),
                              ),
                              Text(
                                job['elderName']?.toString() ?? '—',
                                style: AppTextStyles.heading2.copyWith(
                                  color: Colors.white,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (job['status'] == 'IN_PROGRESS')
                    const Row(
                      children: [
                        Icon(Icons.circle, size: 9, color: AppColors.success),
                        SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            'Đang chăm sóc',
                            style: TextStyle(
                              color: AppColors.primary,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ),
                      ],
                    ),
                  _detail(Icons.badge_outlined, 'Hộ lý', job['caregiverName']),
                  const Divider(height: 6, color: AppColors.cardBorder),
                  _detail(
                    Icons.calendar_today_outlined,
                    'Ngày chăm sóc',
                    _localTime(job['startsAt']) == null
                        ? null
                        : _date(job['startsAt']).split(' ').first,
                  ),
                  _detail(
                    Icons.schedule_rounded,
                    'Giờ đặt lịch',
                    '${_date(job['startsAt'])} – ${_date(job['endsAt'])}',
                  ),
                  if (job['checkedInAt'] != null)
                    _detail(
                      Icons.check_circle_outline,
                      'Check-in thực tế',
                      _date(job['checkedInAt']),
                    ),
                  if (job['paymentMethod'] == 'PAY_LATER') ...[
                    _detail(
                      Icons.payments_outlined,
                      'Hình thức thanh toán',
                      'Thanh toán sau · Khách trả cho Caregiver',
                    ),
                    if (job['bookedPriceVnd'] != null)
                      _detail(
                        Icons.attach_money_rounded,
                        'Thu trực tiếp từ khách',
                        formatCaregiverVnd(job['bookedPriceVnd']),
                      ),
                    if (job['platformFeeVnd'] != null)
                      _detail(
                        Icons.percent_rounded,
                        'Hoa hồng trừ ví (10%)',
                        '-${formatCaregiverVnd(job['platformFeeVnd'])}',
                      ),
                    if (job['caregiverPayoutVnd'] != null)
                      _detail(
                        Icons.account_balance_wallet_outlined,
                        'Thực nhận của bạn',
                        '+${formatCaregiverVnd(job['caregiverPayoutVnd'])}',
                      ),
                  ] else if (job['caregiverPayoutVnd'] != null)
                    _detail(
                      Icons.payments_outlined,
                      'Tiền dịch vụ',
                      '+${formatCaregiverVnd(job['caregiverPayoutVnd'])}',
                    ),
                  if (job['status'] == 'COMPLETED' &&
                      job['paymentMethod'] == 'PAY_LATER' &&
                      job['payoutSettledAt'] == null)
                    Container(
                      padding: const EdgeInsets.all(12),
                      decoration: BoxDecoration(
                        color: const Color(0xFFFEF3C7),
                        borderRadius: BorderRadius.circular(12),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        spacing: 10,
                        children: [
                          Text(
                            'Khách hàng thanh toán trực tiếp ${formatCaregiverVnd(job['bookedPriceVnd'])}. Sau khi nhận đủ tiền, hãy bấm xác nhận bên dưới để hệ thống trừ ${formatCaregiverVnd(job['platformFeeVnd'])} hoa hồng trong Ví Caregiver.',
                            style: const TextStyle(
                              color: Color(0xFF92400E),
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          FilledButton.icon(
                            onPressed: _busy ? null : () => _confirmPayLaterPayment(job),
                            icon: const Icon(Icons.check_circle_outline_rounded),
                            label: const Text('Xác nhận đã nhận đủ thanh toán'),
                          ),
                        ],
                      ),
                    )
                  else if (job['status'] == 'COMPLETED' && job['payoutSettledAt'] != null)
                    Container(
                      padding: const EdgeInsets.all(10),
                      decoration: BoxDecoration(
                        color: const Color(0xFFDCFCE7),
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: Text(
                        job['paymentMethod'] == 'PAY_LATER'
                            ? 'Đã xác nhận nhận đủ ${formatCaregiverVnd(job['bookedPriceVnd'])} · Đã trừ ${formatCaregiverVnd(job['platformFeeVnd'])} hoa hồng từ Ví Caregiver.'
                            : 'Đã hoàn thành đơn · Đã cộng +${formatCaregiverVnd(job['caregiverPayoutVnd'])} vào Ví Caregiver.',
                        style: const TextStyle(
                          color: Color(0xFF166534),
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  const Divider(height: 6, color: AppColors.cardBorder),
                  _detail(Icons.tag, 'Mã booking', job['id'], subtle: true),
                ],
              ),
            ),
            const SizedBox(height: 16),
            if (job['status'] == 'ASSIGNED')
              FilledButton(
                onPressed: _busy ? null : _checkIn,
                child: const Text('Check-in'),
              ),
            if (job['status'] == 'IN_PROGRESS' && !_report) ...[
              AuthCard(
                padding: const EdgeInsets.all(16),
                child: _field('Tiến độ chăm sóc', _progress, max: 1000),
              ),
              const SizedBox(height: 8),
              OutlinedButton.icon(
                icon: const Icon(Icons.save_outlined),
                style: OutlinedButton.styleFrom(
                  minimumSize: const Size(0, 48),
                  side: const BorderSide(color: AppColors.primary),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                  ),
                ),
                onPressed: _busy
                    ? null
                    : () {
                        if (_progress.text.trim().isEmpty) {
                          setState(() => _error = 'Nhập tiến độ chăm sóc.');
                          return;
                        }
                        _run(
                          () => widget.client.put(
                            '$_path/progress',
                            body: {'notes': _progress.text.trim()},
                          ),
                        );
                      },
                label: const Text('Lưu tiến độ'),
              ),
              const SizedBox(height: 12),
              FilledButton.icon(
                icon: const Icon(Icons.task_alt_rounded),
                style: FilledButton.styleFrom(
                  minimumSize: const Size(0, 48),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                  ),
                ),
                onPressed: _busy
                    ? null
                    : () {
                        if ((job['progress'] as String? ?? '').trim().isEmpty ||
                            _progress.text.trim() != job['progress']) {
                          setState(
                            () => _error =
                                'Lưu tiến độ chăm sóc trước khi tiếp tục.',
                          );
                          return;
                        }
                        _reason.clear();
                        setState(() {
                          _report = true;
                          _error = null;
                        });
                      },
                label: const Text('Kết thúc chăm sóc'),
              ),
            ],
            if (_report)
              AuthCard(padding: const EdgeInsets.all(16), child: _reportForm()),
            if (job['status'] == 'COMPLETED')
              Text('Đã gửi báo cáo · Check-out ${_date(job['checkedOutAt'])}'),
          ],
        ],
      ),
    );
  }

  Widget _detail(
    IconData icon,
    String label,
    Object? value, {
    bool subtle = false,
  }) => Row(
    children: [
      Icon(icon, size: 20, color: AppColors.primary),
      const SizedBox(width: 12),
      Expanded(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(label, style: AppTextStyles.caption),
            Text(
              value?.toString() ?? '—',
              style: subtle
                  ? AppTextStyles.caption
                  : AppTextStyles.body.copyWith(fontWeight: FontWeight.w600),
            ),
          ],
        ),
      ),
    ],
  );

  InputDecoration _decoration(String label) => InputDecoration(
    labelText: label,
    labelStyle: AppTextStyles.fieldLabel,
    filled: true,
    fillColor: AppColors.background,
    border: const OutlineInputBorder(
      borderRadius: BorderRadius.all(Radius.circular(10)),
    ),
    enabledBorder: const OutlineInputBorder(
      borderRadius: BorderRadius.all(Radius.circular(10)),
      borderSide: BorderSide(color: AppColors.inputBorder),
    ),
  );

  Widget _reportForm() => Form(
    key: _form,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 14,
      children: [
        _select(
          'Tình trạng thể chất *',
          carePhysical,
          (value) => _physical = value,
        ),
        _select(
          'Tình trạng tinh thần *',
          careMental,
          (value) => _mental = value,
        ),
        _field(
          'Tổng kết buổi chăm sóc *',
          _summary,
          max: 1000,
          requiredField: true,
        ),
        DropdownButtonFormField<bool>(
          decoration: _decoration('Sự cố bất thường *'),
          style: AppTextStyles.inputText,
          isExpanded: true,
          items: const [
            DropdownMenuItem(value: false, child: Text('Không')),
            DropdownMenuItem(value: true, child: Text('Có')),
          ],
          validator: (value) => value == null ? 'Chọn một mục.' : null,
          onChanged: _busy
              ? null
              : (value) => setState(() => _incident = value),
        ),
        if (_incident == true)
          _field(
            'Mô tả sự cố *',
            _incidentDescription,
            max: 1000,
            requiredField: true,
          ),
        _field('Lưu ý cho gia đình', _familyNotes, max: 500),
        _field(
          _afterStart ? 'Lý do check-out *' : 'Lý do check-out',
          _reason,
          max: 10000,
          requiredField: _afterStart,
        ),
        FilledButton(
          onPressed: _busy ? null : _checkout,
          child: const Text('Gửi báo cáo và Check-out'),
        ),
      ],
    ),
  );

  Widget _select(
    String label,
    Map<String, String> options,
    ValueChanged<String?> onChanged,
  ) => DropdownButtonFormField<String>(
    decoration: _decoration(label),
    style: AppTextStyles.inputText,
    isExpanded: true,
    items: options.entries
        .map(
          (entry) =>
              DropdownMenuItem(value: entry.key, child: Text(entry.value)),
        )
        .toList(),
    validator: (value) => value == null ? 'Chọn một mục.' : null,
    onChanged: _busy ? null : onChanged,
  );

  Widget _field(
    String label,
    TextEditingController controller, {
    int? max,
    bool requiredField = false,
  }) => TextFormField(
    controller: controller,
    enabled: !_busy,
    maxLines: 3,
    maxLength: max,
    decoration: controller == _progress
        ? _decoration(label).copyWith(
            floatingLabelBehavior: FloatingLabelBehavior.always,
            hintText: 'Ghi lại hoạt động và tình trạng của người cao tuổi…',
            hintMaxLines: 3,
            alignLabelWithHint: true,
          )
        : _decoration(label),
    style: AppTextStyles.inputText,
    validator: (value) => requiredField && (value?.trim().isEmpty ?? true)
        ? 'Nhập nội dung.'
        : null,
  );
}
