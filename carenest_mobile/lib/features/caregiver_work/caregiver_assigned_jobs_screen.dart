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
        final scheduled = caregiverJobItems(snapshot.data, 'scheduled');
        return RefreshIndicator(
          onRefresh: _reload,
          child: ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            children: [
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  OutlinedButton.icon(
                    icon: const Icon(Icons.history),
                    label: const Text('Lịch sử chăm sóc'),
                    onPressed: () => Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => JobHistoryScreen(client: widget.client),
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 16),
              Text('Lời mời chờ phản hồi', style: AppTextStyles.heading2),
              if (offers.isEmpty)
                const ListTile(title: Text('Chưa có lời mời')),
              for (final job in offers) _tile(job, offer: true),
              const SizedBox(height: 16),
              Text('Lịch đã nhận', style: AppTextStyles.heading2),
              if (scheduled.isEmpty)
                const ListTile(title: Text('Chưa có ca đã nhận')),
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

  Widget _tile(Map<String, dynamic> job, {required bool offer}) {
    final payout = job['caregiverPayoutVnd'] ?? job['priceVnd'];
    return Card(
      color: AppColors.card,
      elevation: 0,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(14),
        side: const BorderSide(color: AppColors.cardBorder),
      ),
      child: ListTile(
        title: Text(_name(job), style: AppTextStyles.fieldLabel),
        subtitle: Text(
          payout != null
              ? '${_time(job['startsAt'])}\nTiền dịch vụ: ${formatCaregiverVnd(payout)}'
              : _time(job['startsAt']),
          style: AppTextStyles.caption,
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
                  if (job['caregiverPayoutVnd'] != null)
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
