import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/care_job_screen.dart'
    show careMental, carePhysical;
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

String careStatusLabel(Object? status) => switch (status) {
  'ASSIGNED' => 'Đã phân công',
  'IN_PROGRESS' => 'Đang chăm sóc',
  'COMPLETED' => 'Hoàn thành',
  'CANCELLED' => 'Đã hủy',
  'NOT_PERFORMED' => 'Không thực hiện',
  'MATCHING_FAILED' => 'Điều phối thất bại',
  _ => 'Đang chờ phân công',
};

class CareStatusChip extends StatelessWidget {
  const CareStatusChip({super.key, required this.status});

  final Object? status;

  @override
  Widget build(BuildContext context) {
    final (icon, background, foreground) = switch (status) {
      'COMPLETED' => (
        Icons.check_circle_outline,
        AppColors.primaryLight,
        AppColors.primary,
      ),
      'IN_PROGRESS' => (
        Icons.timelapse,
        AppColors.primaryLight,
        AppColors.primary,
      ),
      'CANCELLED' || 'NOT_PERFORMED' || 'MATCHING_FAILED' => (
        Icons.info_outline,
        AppColors.dangerLight,
        const Color(0xFF991B1B),
      ),
      _ => (Icons.schedule, AppColors.background, AppColors.textSecondary),
    };
    return Align(
      alignment: Alignment.centerLeft,
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: background,
          borderRadius: BorderRadius.circular(12),
        ),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 5),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(icon, size: 15, color: foreground),
              const SizedBox(width: 6),
              Flexible(
                child: Text(
                  careStatusLabel(status),
                  style: AppTextStyles.fieldLabel.copyWith(color: foreground),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

String _date(Object? value, {bool withTime = true}) {
  final date = DateTime.tryParse(value?.toString() ?? '');
  if (date == null) return 'Chưa xác định';
  String two(int number) => number.toString().padLeft(2, '0');
  final day = '${two(date.day)}/${two(date.month)}/${date.year}';
  return withTime ? '$day · ${two(date.hour)}:${two(date.minute)}' : day;
}

class JobHistoryScreen extends StatelessWidget {
  const JobHistoryScreen({
    super.key,
    required this.client,
    this.family = false,
  });

  final ApiClient client;
  final bool family;

  @override
  Widget build(BuildContext context) => _PagedCareScreen(
    title: 'Lịch sử chăm sóc',
    load: (page) => client.get('/job-history?page=$page'),
    items: (data) => data,
    empty: 'Chưa có ca trong lịch sử.',
    item: (context, job) => AuthCard(
      padding: const EdgeInsets.symmetric(horizontal: 12),
      child: Material(
        type: MaterialType.transparency,
        child: ListTile(
          title: Text(
            job['serviceName'] as String,
            style: AppTextStyles.fieldLabel,
          ),
          contentPadding: const EdgeInsets.symmetric(
            horizontal: 6,
            vertical: 8,
          ),
          subtitle: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 6,
            children: [
              Text(_date(job['startsAt']), style: AppTextStyles.caption),
              CareStatusChip(status: job['status']),
            ],
          ),
          trailing: const Icon(Icons.chevron_right, color: AppColors.primary),
          onTap: () => Navigator.of(context).push(
            MaterialPageRoute<void>(
              builder: (_) =>
                  _HistoryDetail(client: client, family: family, job: job),
            ),
          ),
        ),
      ),
    ),
  );
}

class CaregiverReviewsScreen extends StatelessWidget {
  const CaregiverReviewsScreen({
    super.key,
    required this.client,
    required this.caregiverId,
  });

  final ApiClient client;
  final String caregiverId;

  @override
  Widget build(BuildContext context) => _PagedCareScreen(
    title: 'Hồ sơ người chăm sóc',
    load: (page) => client.get(
      '/caregiver-reviews/${Uri.encodeComponent(caregiverId)}?page=$page',
    ),
    items: (data) => data['reviews'] as Map<String, dynamic>,
    empty: 'Chưa có đánh giá',
    header: (data) {
      final average = data['average'] as num?;
      final score = average?.toStringAsFixed(1).replaceAll('.', ',');
      final summary = score == null ? null : '$score/5 sao';
      return AuthCard(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: 8,
          children: [
            Text(
              data['caregiverName'] as String,
              style: AppTextStyles.heading2,
            ),
            if (summary != null)
              Row(
                children: [
                  const Icon(Icons.star_rounded, color: AppColors.warning),
                  const SizedBox(width: 6),
                  Expanded(
                    child: Text(summary, style: AppTextStyles.fieldLabel),
                  ),
                ],
              ),
          ],
        ),
      );
    },
    item: (_, review) => AuthCard(
      padding: const EdgeInsets.all(16),
      child: _ReviewStars(stars: review['stars']),
    ),
  );
}

class _PagedCareScreen extends StatefulWidget {
  const _PagedCareScreen({
    required this.title,
    required this.load,
    required this.items,
    required this.empty,
    required this.item,
    this.header,
  });

  final String title;
  final Future<Map<String, dynamic>> Function(int) load;
  final Map<String, dynamic> Function(Map<String, dynamic>) items;
  final String empty;
  final Widget Function(BuildContext, Map<String, dynamic>) item;
  final Widget Function(Map<String, dynamic>)? header;

  @override
  State<_PagedCareScreen> createState() => _PagedCareScreenState();
}

class _PagedCareScreenState extends State<_PagedCareScreen> {
  int _page = 0;
  late Future<Map<String, dynamic>> _data = widget.load(_page);

  Future<void> _load(int page) async {
    setState(() {
      _page = page;
      _data = widget.load(page);
    });
    try {
      await _data;
    } catch (_) {
      // FutureBuilder shows the retry action.
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: AppColors.background,
    appBar: _careBar(widget.title),
    body: FutureBuilder<Map<String, dynamic>>(
      future: _data,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return Center(
            child: TextButton(
              onPressed: () => _load(_page),
              child: const Text('Không tải được dữ liệu. Thử lại'),
            ),
          );
        }
        final data = snapshot.requireData;
        final page = widget.items(data);
        final items = (page['items'] as List).whereType<Map<String, dynamic>>();
        final totalPages = page['totalPages'] as int;
        return RefreshIndicator(
          onRefresh: () => _load(0),
          child: ListView(
            key: ValueKey(_page),
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            children: [
              if (widget.header case final header?) ...[
                header(data),
                const SizedBox(height: 12),
              ],
              if (items.isEmpty)
                AuthCard(child: Text(widget.empty, style: AppTextStyles.body)),
              for (final item in items)
                Padding(
                  padding: const EdgeInsets.only(bottom: 10),
                  child: widget.item(context, item),
                ),
              if (totalPages > 1 || _page > 0)
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    IconButton(
                      tooltip: 'Trang trước',
                      icon: const Icon(Icons.chevron_left),
                      onPressed: _page > 0 ? () => _load(_page - 1) : null,
                    ),
                    Text('Trang ${_page + 1}'),
                    IconButton(
                      tooltip: 'Trang sau',
                      icon: const Icon(Icons.chevron_right),
                      onPressed: _page + 1 < totalPages
                          ? () => _load(_page + 1)
                          : null,
                    ),
                  ],
                ),
            ],
          ),
        );
      },
    ),
  );
}

AppBar _careBar(String title) => AppBar(
  title: Text(title),
  backgroundColor: AppColors.card,
  titleTextStyle: AppTextStyles.heading2,
);

class _HistoryDetail extends StatelessWidget {
  const _HistoryDetail({
    required this.client,
    required this.family,
    required this.job,
  });

  final ApiClient client;
  final bool family;
  final Map<String, dynamic> job;

  @override
  Widget build(BuildContext context) {
    final report = job['careReport'] as Map<String, dynamic>?;
    final review = family ? job['review'] as Map<String, dynamic>? : null;
    return Scaffold(
      appBar: _careBar('Chi tiết ca chăm sóc'),
      backgroundColor: AppColors.background,
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          AuthCard(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: 8,
              children: [
                Text(
                  job['serviceName'] as String,
                  style: AppTextStyles.heading2,
                ),
                CareStatusChip(status: job['status']),
                Text(
                  'Lịch hẹn · ${_date(job['startsAt'])}',
                  style: AppTextStyles.body,
                ),
                if (job['checkedInAt'] != null)
                  Text(
                    'Check-in · ${_date(job['checkedInAt'])}',
                    style: AppTextStyles.body,
                  ),
                if (job['checkedOutAt'] != null)
                  Text(
                    'Check-out · ${_date(job['checkedOutAt'])}',
                    style: AppTextStyles.body,
                  ),
              ],
            ),
          ),
          if (family && job['careProgress'] is String)
            CareProgressCard(notes: job['careProgress'] as String),
          if (report != null) ...[
            const SizedBox(height: 12),
            AuthCard(
              padding: const EdgeInsets.all(16),
              child: CareReportBody(report: report),
            ),
          ],
          if (job['caregiverId'] case final String caregiverId when family)
            TextButton(
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (_) => CaregiverReviewsScreen(
                    client: client,
                    caregiverId: caregiverId,
                  ),
                ),
              ),
              child: Text(
                job['caregiverName'] as String? ?? 'Hồ sơ người chăm sóc',
              ),
            ),
          if (family &&
              job['status'] == 'COMPLETED' &&
              report != null &&
              job['checkedOutAt'] != null)
            BookingRatingCard(client: client, bookingId: job['id'] as String)
          else if (review != null)
            AuthCard(
              padding: const EdgeInsets.all(16),
              child: _ReviewBody(review: review),
            ),
        ],
      ),
    );
  }
}

class CareProgressCard extends StatelessWidget {
  const CareProgressCard({super.key, required this.notes});

  final String notes;

  @override
  Widget build(BuildContext context) {
    if (notes.trim().isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: 12),
      child: AuthCard(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: 10,
          children: [
            const Row(
              children: [
                Icon(Icons.notes_rounded, color: AppColors.primary),
                SizedBox(width: 8),
                Expanded(
                  child: Text(
                    'Tiến độ chăm sóc',
                    style: AppTextStyles.heading2,
                  ),
                ),
              ],
            ),
            Text(notes, style: AppTextStyles.body),
          ],
        ),
      ),
    );
  }
}

class CareReportBody extends StatelessWidget {
  const CareReportBody({super.key, required this.report});

  final Map<String, dynamic> report;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    spacing: 9,
    children: [
      const Text('Báo cáo chăm sóc', style: AppTextStyles.heading2),
      _detail('Thể chất', carePhysical[report['physical']] ?? '—'),
      _detail('Tinh thần', careMental[report['mental']] ?? '—'),
      _detail('Tổng kết', report['summary'] ?? '—'),
      _detail(
        'Sự cố',
        report['incident'] == true
            ? report['incidentDescription'] ?? '—'
            : 'Không',
      ),
      if (report['familyNotes'] != null)
        _detail('Lưu ý', report['familyNotes']),
      if (report['checkoutReason'] case final String reason)
        _detail('Lý do check-out', reason),
    ],
  );

  Widget _detail(String label, Object value) => Text.rich(
    TextSpan(
      children: [
        TextSpan(
          text: '$label · ',
          style: const TextStyle(fontWeight: FontWeight.w600),
        ),
        TextSpan(text: value.toString()),
      ],
    ),
    style: AppTextStyles.body,
  );
}

class BookingRatingCard extends StatefulWidget {
  const BookingRatingCard({
    super.key,
    required this.client,
    required this.bookingId,
  });

  final ApiClient client;
  final String bookingId;

  @override
  State<BookingRatingCard> createState() => _BookingRatingCardState();
}

class _BookingRatingCardState extends State<BookingRatingCard> {
  final _comment = TextEditingController();
  int _stars = 0;
  bool _saving = false;
  String? _error;
  late Future<Map<String, dynamic>> _review = widget.client.get(_path);

  String get _path =>
      '/service-requests/${Uri.encodeComponent(widget.bookingId)}/booking/review';

  @override
  void dispose() {
    _comment.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      final result = await widget.client.post(
        _path,
        body: {'stars': _stars, 'comment': _comment.text.trim()},
      );
      if (mounted) {
        setState(() {
          _review = Future.value({'review': result});
        });
      }
    } on ApiException catch (error) {
      if (mounted) {
        setState(() {
          _error = error.message;
          if (error.statusCode == 409) _review = widget.client.get(_path);
        });
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) => AuthCard(
    padding: const EdgeInsets.all(16),
    child: FutureBuilder<Map<String, dynamic>>(
      future: _review,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const LinearProgressIndicator();
        }
        if (snapshot.hasError) {
          return TextButton(
            onPressed: () => setState(() {
              _review = widget.client.get(_path);
            }),
            child: const Text('Tải lại đánh giá'),
          );
        }
        final saved = snapshot.data?['review'] as Map<String, dynamic>?;
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 8,
          children: [
            Text(
              saved == null ? 'Đánh giá người chăm sóc' : 'Đánh giá đã gửi',
              style: AppTextStyles.heading2,
            ),
            if (saved != null)
              _ReviewBody(review: saved)
            else ...[
              Align(
                alignment: Alignment.centerLeft,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: AppColors.background,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Wrap(
                    children: [
                      for (var star = 1; star <= 5; star++)
                        Semantics(
                          selected: star == _stars,
                          child: IconButton(
                            tooltip: '$star sao',
                            onPressed: _saving
                                ? null
                                : () => setState(() => _stars = star),
                            color: AppColors.warning,
                            icon: Icon(
                              star <= _stars
                                  ? Icons.star_rounded
                                  : Icons.star_outline_rounded,
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
              ),
              Text(
                _stars == 0 ? 'Chọn từ 1 đến 5 sao' : 'Đã chọn $_stars/5 sao',
                style: AppTextStyles.caption,
              ),
              TextField(
                controller: _comment,
                enabled: !_saving,
                maxLength: 500,
                maxLines: 3,
                decoration: const InputDecoration(
                  labelText: 'Nhận xét (tùy chọn)',
                  hintText: 'Vui lòng tránh ghi thông tin cá nhân',
                  filled: true,
                  fillColor: AppColors.background,
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.all(Radius.circular(10)),
                  ),
                ),
              ),
              if (_error != null)
                Text(
                  _error!,
                  style: AppTextStyles.body.copyWith(color: AppColors.danger),
                ),
              FilledButton(
                onPressed: _stars == 0 || _saving ? null : _submit,
                child: Text(_saving ? 'Đang gửi…' : 'Gửi đánh giá'),
              ),
            ],
          ],
        );
      },
    ),
  );
}

class _ReviewStars extends StatelessWidget {
  const _ReviewStars({required this.stars});

  final Object? stars;

  @override
  Widget build(BuildContext context) => Row(
    spacing: 6,
    children: [
      const Icon(Icons.star_rounded, color: AppColors.warning),
      Text('$stars/5 sao', style: AppTextStyles.fieldLabel),
    ],
  );
}

class _ReviewBody extends StatelessWidget {
  const _ReviewBody({required this.review});

  final Map<String, dynamic> review;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    spacing: 6,
    children: [
      Text(
        "${review['stars']}/5 sao · ${_date(review['reviewedAt'], withTime: false)}",
        style: AppTextStyles.caption,
      ),
      if (review['comment'] case final String comment)
        Text(comment, style: AppTextStyles.body),
    ],
  );
}
