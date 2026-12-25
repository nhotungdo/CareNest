import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/job_history_screen.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

import 'care_job_screen.dart';
import 'caregiver_wallet_screen.dart';

const caregiverJobsPath = '/caregiver-work-settings/me/jobs';

List<Map<String, dynamic>> caregiverJobItems(
  Map<String, dynamic>? data,
  String key,
) => (data?[key] as List? ?? const [])
    .whereType<Map<String, dynamic>>()
    .toList();

String _time(Object? value) {
  final time = DateTime.tryParse(value?.toString() ?? '');
  if (time == null) return 'Chưa xác định';
  String two(int number) => number.toString().padLeft(2, '0');
  return '${two(time.hour)}:${two(time.minute)} · ${two(time.day)}/${two(time.month)}/${time.year}';
}

String _name(Map<String, dynamic> job) =>
    job['serviceName']?.toString() ?? 'Ca chăm sóc';

class CaregiverAssignedJobsScreen extends StatefulWidget {
  const CaregiverAssignedJobsScreen({
    super.key,
    required this.client,
    this.embedded = false,
    this.onOfferCountChanged,
  });

  final ApiClient client;
  final bool embedded;
  final ValueChanged<int>? onOfferCountChanged;

  @override
  State<CaregiverAssignedJobsScreen> createState() =>
      _CaregiverAssignedJobsScreenState();
}

class _CaregiverAssignedJobsScreenState
    extends State<CaregiverAssignedJobsScreen> {
  late Future<Map<String, dynamic>> _jobs = _loadJobs();

  Future<Map<String, dynamic>> _loadJobs() async {
    final jobs = await widget.client.get(caregiverJobsPath);
    if (mounted) {
      widget.onOfferCountChanged?.call(
        caregiverJobItems(jobs, 'offers').length,
      );
    }
    return jobs;
  }

  Future<void> _reload() async {
    setState(() {
      _jobs = _loadJobs();
    });
    try {
      await _jobs;
    } catch (_) {
      // The list shows its retry state.
    }
  }

  Future<void> _open(Map<String, dynamic> job, {required bool offer}) async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CaregiverJobDetailScreen(
          client: widget.client,
          offerId: offer ? job['id'] as String : null,
          scheduledJob: offer ? null : job,
        ),
      ),
    );
    if (mounted) await _reload();
  }

  @override
  Widget build(BuildContext context) {
    final content = FutureBuilder<Map<String, dynamic>>(
      future: _jobs,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return Center(
            child: TextButton(
              onPressed: _reload,
              child: const Text('Không tải được công việc. Thử lại'),
            ),
          );
        }
        final offers = caregiverJobItems(snapshot.data, 'offers');
        final scheduled = caregiverJobItems(snapshot.data, 'scheduled')
          ..sort((a, b) {
            final first = DateTime.tryParse(a['startsAt']?.toString() ?? '');
            final second = DateTime.tryParse(b['startsAt']?.toString() ?? '');
            if (first == null) return second == null ? 0 : 1;
            if (second == null) return -1;
            return second.compareTo(first);
          });
        return RefreshIndicator(
          onRefresh: _reload,
          child: ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            children: [
              Material(
                color: AppColors.primaryLight,
                borderRadius: BorderRadius.circular(16),
                clipBehavior: Clip.antiAlias,
                child: ListTile(
                  leading: const Icon(Icons.history, color: AppColors.primary),
                  title: Text(
                    'Lịch sử chăm sóc',
                    style: AppTextStyles.inputText.copyWith(
                      color: AppColors.primary,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  trailing: const Icon(
                    Icons.arrow_forward_rounded,
                    size: 20,
                    color: AppColors.primary,
                  ),
                  onTap: () => Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => JobHistoryScreen(client: widget.client),
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 24),
              _sectionTitle('Lời mời chờ phản hồi', offers.length),
              if (offers.isEmpty)
                _empty(Icons.inbox_outlined, 'Chưa có lời mời'),
              for (final job in offers) _tile(job, offer: true),
              const SizedBox(height: 14),
              _sectionTitle('Lịch đã nhận', scheduled.length),
              if (scheduled.isEmpty)
                _empty(Icons.event_available_outlined, 'Chưa có ca đã nhận'),
              for (final job in scheduled) _tile(job, offer: false),
            ],
          ),
        );
      },
    );
    if (widget.embedded) return content;
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        titleTextStyle: AppTextStyles.heading2,
        title: const Text('Công việc chăm sóc'),
      ),
      body: content,
    );
  }

  Widget _sectionTitle(String title, int count) => Padding(
    padding: const EdgeInsets.only(bottom: 10),
    child: Row(
      children: [
        Flexible(child: Text(title, style: AppTextStyles.heading2)),
        const SizedBox(width: 8),
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 3),
          decoration: BoxDecoration(
            color: count == 0 ? AppColors.cardBorder : AppColors.mintBadge,
            borderRadius: BorderRadius.circular(16),
          ),
          child: Text(
            '$count',
            style: AppTextStyles.fieldLabel.copyWith(
              color: count == 0 ? AppColors.textSecondary : AppColors.primary,
            ),
          ),
        ),
      ],
    ),
  );

  Widget _card(Widget child) => Card(
    margin: const EdgeInsets.only(bottom: 10),
    color: AppColors.card,
    elevation: 0,
    clipBehavior: Clip.antiAlias,
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(16),
      side: const BorderSide(color: AppColors.cardBorder),
    ),
    child: child,
  );

  Widget _empty(IconData icon, String message) => _card(
    Padding(
      padding: const EdgeInsets.all(20),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Icon(icon, size: 22, color: AppColors.primary),
          const SizedBox(width: 10),
          Flexible(child: Text(message, style: AppTextStyles.subtitle)),
        ],
      ),
    ),
  );

  Widget _tile(Map<String, dynamic> job, {required bool offer}) {
    final payout = job['caregiverPayoutVnd'] ?? job['priceVnd'];
    final payLater = job['paymentMethod'] == 'PAY_LATER';
    final awaitingPaymentConfirm =
        payLater && job['status'] == 'COMPLETED' && job['payoutSettledAt'] == null;
    final String subtitleText = payLater
        ? '${_time(job['startsAt'])}\nThanh toán sau · Thu từ khách: ${formatCaregiverVnd(job['priceVnd'])} (Hoa hồng -${formatCaregiverVnd(job['platformFeeVnd'])})'
        : (payout != null
            ? '${_time(job['startsAt'])}\nTiền dịch vụ: ${formatCaregiverVnd(payout)}'
            : _time(job['startsAt']));
    return _card(
      ListTile(
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
        horizontalTitleGap: 12,
        leading: Container(
          padding: const EdgeInsets.all(10),
          decoration: BoxDecoration(
            color: offer ? AppColors.primary : AppColors.primaryLight,
            borderRadius: BorderRadius.circular(12),
          ),
          child: Icon(
            offer ? Icons.mail_outline_rounded : Icons.event_available_rounded,
            color: offer ? AppColors.card : AppColors.primary,
            size: 22,
          ),
        ),
        title: Text(
          _name(job),
          style: AppTextStyles.inputText.copyWith(fontWeight: FontWeight.w600),
        ),
        subtitle: Padding(
          padding: const EdgeInsets.only(top: 4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(subtitleText, style: AppTextStyles.subtitle),
              if (awaitingPaymentConfirm) ...[
                const SizedBox(height: 6),
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                  decoration: BoxDecoration(
                    color: const Color(0xFFFEF3C7),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: const Text(
                    'Chờ xác nhận đã nhận tiền',
                    style: TextStyle(
                      fontSize: 11.5,
                      fontWeight: FontWeight.w700,
                      color: Color(0xFF92400E),
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
        trailing: const Icon(Icons.chevron_right, color: AppColors.primary),
        onTap: () => _open(job, offer: offer),
      ),
    );
  }
}

class CaregiverJobDetailScreen extends StatefulWidget {
  const CaregiverJobDetailScreen({
    super.key,
    required this.client,
    this.offerId,
    this.scheduledJob,
  }) : assert((offerId == null) != (scheduledJob == null));

  final ApiClient client;
  final String? offerId;
  final Map<String, dynamic>? scheduledJob;

  @override
  State<CaregiverJobDetailScreen> createState() =>
      _CaregiverJobDetailScreenState();
}

class _CaregiverJobDetailScreenState extends State<CaregiverJobDetailScreen> {
  late Future<Map<String, dynamic>> _detail = widget.offerId == null
      ? Future.value(widget.scheduledJob!)
      : widget.client.get(_path);
  bool _submitting = false;

  String get _path =>
      '$caregiverJobsPath/offers/${Uri.encodeComponent(widget.offerId!)}';

  Future<void> _respond(bool accept) async {
    if (_submitting) return;
    setState(() => _submitting = true);
    try {
      final result = await widget.client.put(
        '$_path/response',
        body: {'accept': accept},
      );
      if (mounted) {
        setState(() {
          _detail = Future.value(result);
        });
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(e.message),
            backgroundColor: AppColors.danger,
          ),
        );
        setState(() {
          _detail = widget.client.get(_path);
        });
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Không xác nhận được kết quả. Đang tải lại lời mời.'),
          ),
        );
        setState(() {
          _detail = widget.client.get(_path);
        });
      }
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: AppColors.background,
    appBar: AppBar(
      backgroundColor: AppColors.card,
      titleTextStyle: AppTextStyles.heading2,
      title: const Text('Chi tiết ca chăm sóc'),
    ),
    body: FutureBuilder<Map<String, dynamic>>(
      future: _detail,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return Center(
            child: TextButton(
              onPressed: () => setState(() {
                _detail = widget.client.get(_path);
              }),
              child: const Text('Không tải được chi tiết. Thử lại'),
            ),
          );
        }
        final job = snapshot.requireData;
        final state = job['state'];
        final status = switch (state) {
          'PENDING' => 'Chờ phản hồi',
          'ACCEPTED' => 'Đã nhận ca',
          'REJECTED' => 'Đã từ chối',
          'EXPIRED' => 'Lời mời đã hết hạn',
          _ => 'Ca không còn khả dụng',
        };
        return ListView(
          padding: const EdgeInsets.all(16),
          children: [
            AuthCard(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: 12,
                children: [
                  Text(_name(job), style: AppTextStyles.heading2),
                  Chip(
                    label: Text(status, style: AppTextStyles.fieldLabel),
                    backgroundColor: AppColors.primaryLight,
                    side: BorderSide.none,
                  ),
                  const Divider(height: 1, color: AppColors.cardBorder),
                  _info('Bắt đầu', _time(job['startsAt'])),
                  _info('Kết thúc', _time(job['endsAt'])),
                  if (job['paymentMethod'] == 'PAY_LATER') ...[
                    _info('Hình thức thanh toán', 'Thanh toán sau (Thu trực tiếp từ khách)'),
                    if (job['priceVnd'] != null)
                      _info('Số tiền thu từ khách', formatCaregiverVnd(job['priceVnd'])),
                    if (job['platformFeeVnd'] != null)
                      _info(
                        'Hoa hồng hệ thống (${job['commissionPercent'] ?? 10}%)',
                        '-${formatCaregiverVnd(job['platformFeeVnd'])} (trừ ví sau khi nhận đủ)',
                      ),
                    if (job['caregiverPayoutVnd'] != null)
                      _info('Thực nhận của bạn', '+${formatCaregiverVnd(job['caregiverPayoutVnd'])}'),
                  ] else if (job['caregiverPayoutVnd'] != null)
                    _info(
                      'Tiền dịch vụ',
                      '+${formatCaregiverVnd(job['caregiverPayoutVnd'])}',
                    ),
                  if (state == 'PENDING')
                    _info('Hạn phản hồi', _time(job['expiresAt'])),
                ],
              ),
            ),
            if (job['elderName'] is String ||
                job['address'] is String ||
                job['contactPhone'] is String) ...[
              const SizedBox(height: 12),
              AuthCard(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 12,
                  children: [
                    const Text(
                      'Thông tin liên hệ',
                      style: AppTextStyles.heading2,
                    ),
                    if (job['elderName'] case final String name)
                      _info('Người cao tuổi', name),
                    if (job['address'] case final String address)
                      _info('Địa chỉ', address),
                    if (job['contactPhone'] case final String phone)
                      _info('Điện thoại liên hệ', phone),
                  ],
                ),
              ),
            ],
            const SizedBox(height: 16),
            if (widget.scheduledJob != null)
              FilledButton(
                onPressed: () async {
                  await Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => CareJobScreen(
                        client: widget.client,
                        id: job['id'] as String,
                      ),
                    ),
                  );
                  if (context.mounted) Navigator.of(context).pop();
                },
                child: const Text('Thực hiện ca chăm sóc'),
              ),
            if (state == 'PENDING') ...[
              FilledButton(
                onPressed: _submitting ? null : () => _respond(true),
                child: const Text('Chấp nhận'),
              ),
              const SizedBox(height: 8),
              OutlinedButton(
                onPressed: _submitting ? null : () => _respond(false),
                child: const Text('Từ chối'),
              ),
            ],
          ],
        );
      },
    ),
  );

  Widget _info(String label, String value) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Text(label, style: AppTextStyles.caption),
      Text(value, style: AppTextStyles.body),
    ],
  );
}
