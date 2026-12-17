import 'dart:async';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/care_booking_screen.dart';

import 'booking_time.dart';
import 'package:flutter/material.dart';

const _path = '/service-requests';
const _pending = 'DRAFT_WAITING_FAMILY';

String _status(Object? status) => switch (status) {
  _pending => 'Chờ gia đình duyệt',
  'FAMILY_APPROVED' => 'Đã duyệt',
  'FAMILY_REJECTED' => 'Đã từ chối',
  'ASSIGNED' => 'Đã phân công',
  'IN_PROGRESS' => 'Đang chăm sóc',
  'COMPLETED' => 'Đã hoàn thành',
  _ => 'Đang cập nhật',
};

String _time(Object? value) {
  final time = DateTime.tryParse(value?.toString() ?? '');
  if (time == null) return 'Chưa xác định';
  String two(int n) => n.toString().padLeft(2, '0');
  return '${two(time.hour)}:${two(time.minute)} · ${two(time.day)}/${two(time.month)}/${time.year}';
}

String _serviceDetails(Map<String, dynamic> request) {
  final price = request['priceVnd'];
  final duration = request['durationMinutes'];
  if (price == null || duration == null) return 'Chưa có giá và thời lượng';
  final amount = price.toString().replaceAllMapped(
    RegExp(r'\B(?=(\d{3})+(?!\d))'),
    (_) => '.',
  );
  return '$amount ₫ · $duration phút';
}

class DraftRequestsScreen extends StatefulWidget {
  const DraftRequestsScreen({super.key, this.client, this.initialElderId});
  final ApiClient? client;
  final String? initialElderId;

  @override
  State<DraftRequestsScreen> createState() => _DraftRequestsScreenState();
}

class _DraftRequestsScreenState extends State<DraftRequestsScreen> {
  late Future<Map<String, dynamic>> _data = _fetch();
  int _page = 0;

  ApiClient get _client => widget.client ?? ApiClient.instance;

  Future<Map<String, dynamic>> _fetch() =>
      _client.get('$_path?page=$_page&size=20');

  void _reload([int? page]) {
    setState(() {
      _page = page ?? _page;
      _data = _fetch();
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        title: const Text('Yêu cầu chăm sóc'),
        backgroundColor: AppColors.card,
      ),
      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.all(16),
        child: FilledButton.icon(
          icon: const Icon(Icons.add),
          label: const Text('Đặt dịch vụ mới'),
          onPressed: () async {
            await Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => CareBookingScreen(
                  client: _client,
                  initialElderId: widget.initialElderId,
                ),
              ),
            );
            if (mounted) _reload(0);
          },
        ),
      ),
      body: FutureBuilder<Map<String, dynamic>>(
        future: _data,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            return Center(
              child: TextButton(
                onPressed: _reload,
                child: const Text('Không tải được yêu cầu. Thử lại'),
              ),
            );
          }
          final data = snapshot.requireData;
          final items = (data['items'] as List? ?? const [])
              .whereType<Map<String, dynamic>>();
          if (items.isEmpty) {
            return Center(
              child: TextButton(
                onPressed: () => _reload(_page > 0 ? _page - 1 : 0),
                child: Text(
                  _page > 0 ? 'Trang trước' : 'Chưa có yêu cầu. Tải lại',
                ),
              ),
            );
          }
          final totalPages = (data['totalPages'] as num?)?.toInt() ?? 1;
          return RefreshIndicator(
            onRefresh: () async {
              _reload();
              try {
                await _data;
              } catch (_) {
                // FutureBuilder displays the retry state.
              }
            },
            child: ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(16),
              children: [
                for (final item in items)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 12),
                    child: _RequestCard(
                      request: item,
                      onTap: () async {
                        await Navigator.of(context).push(
                          MaterialPageRoute<void>(
                            builder: (_) => _DraftDetail(
                              id: item['id'] as String,
                              client: _client,
                            ),
                          ),
                        );
                        if (mounted) _reload();
                      },
                    ),
                  ),
                if (totalPages > 1)
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      IconButton(
                        tooltip: 'Trang trước',
                        icon: const Icon(Icons.chevron_left),
                        onPressed: _page > 0 ? () => _reload(_page - 1) : null,
                      ),
                      Text('Trang ${_page + 1}/$totalPages'),
                      IconButton(
                        tooltip: 'Trang sau',
                        icon: const Icon(Icons.chevron_right),
                        onPressed: _page + 1 < totalPages
                            ? () => _reload(_page + 1)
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
}

class _DraftDetail extends StatefulWidget {
  const _DraftDetail({required this.id, required this.client});
  final String id;
  final ApiClient client;

  @override
  State<_DraftDetail> createState() => _DraftDetailState();
}

class _DraftDetailState extends State<_DraftDetail> {
  late Future<Map<String, dynamic>> _data = _fetch();
  bool _saving = false;
  String? _message;
  DateTime? _newStart;
  Timer? _approvalTimer;

  @override
  void dispose() {
    _approvalTimer?.cancel();
    super.dispose();
  }

  Future<Map<String, dynamic>> _fetch() async {
    final draft = await widget.client.get(
      '$_path/${Uri.encodeComponent(widget.id)}',
    );
    if (mounted && draft['status'] == _pending) {
      _watchApprovalDeadline(_startsAt(draft));
    }
    return draft;
  }

  DateTime? _startsAt(Map<String, dynamic> draft) =>
      _newStart ?? DateTime.tryParse(draft['requestedTime']?.toString() ?? '');

  void _watchApprovalDeadline(DateTime? startsAt) {
    _approvalTimer?.cancel();
    if (startsAt == null) return;
    final remaining = startsAt
        .subtract(minimumBookingNotice)
        .difference(DateTime.now());
    if (remaining > Duration.zero) {
      _approvalTimer = Timer(remaining + const Duration(milliseconds: 1), () {
        if (mounted) setState(() {});
      });
    }
  }

  Future<void> _changeTime(Map<String, dynamic> draft) async {
    final selected = await pickBookingTime(context, _startsAt(draft));
    if (selected == null || !mounted) return;
    setState(() {
      _newStart = selected;
      _message = null;
    });
    _watchApprovalDeadline(selected);
  }

  Future<void> _decide(Map<String, dynamic> draft, bool approve) async {
    if (_saving) return;
    if (approve && !canConfirmBookingAt(_startsAt(draft))) {
      setState(() {});
      return;
    }
    String? reason;
    if (!approve) {
      final formKey = GlobalKey<FormState>();
      String input = '';
      reason = await showDialog<String>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Từ chối yêu cầu'),
          content: Form(
            key: formKey,
            child: TextFormField(
              maxLength: 500,
              maxLines: 3,
              onChanged: (value) => input = value,
              decoration: const InputDecoration(labelText: 'Lý do từ chối'),
              validator: (value) =>
                  (value ?? '').trim().isEmpty ? 'Vui lòng nhập lý do.' : null,
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text('Quay lại'),
            ),
            FilledButton(
              onPressed: () {
                if (formKey.currentState!.validate()) {
                  Navigator.pop(context, input.trim());
                }
              },
              child: const Text('Xác nhận từ chối'),
            ),
          ],
        ),
      );
      if (reason == null || !mounted) return;
    }
    setState(() {
      _saving = true;
      _message = null;
    });
    try {
      final result = await widget.client.put(
        '$_path/${Uri.encodeComponent(widget.id)}/decision',
        body: {
          'version': draft['version'],
          'decision': approve ? 'APPROVE' : 'REJECT',
          'reason': ?reason,
          if (approve && _newStart != null)
            'startsAt': _newStart!.toIso8601String(),
        },
      );
      if (!mounted) return;
      if (approve) {
        Navigator.of(context).pushReplacement(
          MaterialPageRoute<void>(
            builder: (_) => CareBookingScreen(
              requestId: result['id'] as String,
              client: widget.client,
            ),
          ),
        );
        return;
      }
      setState(() => _data = Future.value(result));
    } on ApiException catch (error) {
      if (!mounted) return;
      if (error.statusCode == 404) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Yêu cầu không còn khả dụng.')),
        );
        Navigator.of(context).pop();
      } else if (error.statusCode == 409) {
        setState(() {
          _message = 'Yêu cầu đã thay đổi. Vui lòng xem lại nội dung mới.';
          _newStart = null;
          _data = _fetch();
        });
      } else {
        setState(() => _message = error.message);
      }
    } catch (_) {
      if (mounted) {
        setState(
          () => _message = 'Không lưu được quyết định. Vui lòng thử lại.',
        );
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        title: const Text('Chi tiết yêu cầu'),
        backgroundColor: AppColors.card,
      ),
      body: FutureBuilder<Map<String, dynamic>>(
        future: _data,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            final error = snapshot.error;
            final missing = error is ApiException && error.statusCode == 404;
            return Center(
              child: TextButton(
                onPressed: missing
                    ? () => Navigator.pop(context)
                    : () => setState(() => _data = _fetch()),
                child: Text(
                  missing
                      ? 'Yêu cầu không còn khả dụng. Về danh sách'
                      : 'Không tải được yêu cầu. Thử lại',
                ),
              ),
            );
          }
          final draft = snapshot.requireData;
          final pending = draft['status'] == _pending;
          final canApprove = canConfirmBookingAt(_startsAt(draft));
          return Column(
            children: [
              Expanded(
                child: ListView(
                  padding: const EdgeInsets.all(16),
                  children: [
                    _RequestCard(
                      request: {
                        ...draft,
                        if (_newStart != null && pending)
                          'requestedTime': _newStart!.toIso8601String(),
                      },
                    ),
                    if (pending) ...[
                      const SizedBox(height: 12),
                      if (!canApprove)
                        const _ReviewNotice(
                          title: 'Cần đổi giờ thực hiện',
                          message: bookingNoticeMessage,
                          tone: AppColors.warning,
                        ),
                      Align(
                        alignment: Alignment.centerLeft,
                        child: OutlinedButton.icon(
                          onPressed: _saving ? null : () => _changeTime(draft),
                          icon: const Icon(Icons.calendar_month_outlined),
                          label: const Text('Đổi giờ'),
                        ),
                      ),
                    ],
                    if (draft['rejectionReason'] != null)
                      Padding(
                        padding: const EdgeInsets.only(top: 12),
                        child: _ReviewNotice(
                          title: 'Lý do từ chối',
                          message: draft['rejectionReason'] as String,
                          tone: AppColors.danger,
                        ),
                      ),
                    if (_message != null)
                      Padding(
                        padding: const EdgeInsets.only(top: 12),
                        child: _ReviewNotice(
                          title: 'Cập nhật yêu cầu',
                          message: _message!,
                          tone: AppColors.warning,
                        ),
                      ),
                  ],
                ),
              ),
              if ([
                'FAMILY_APPROVED',
                'ASSIGNED',
                'IN_PROGRESS',
                'COMPLETED',
              ].contains(draft['status']))
                SafeArea(
                  top: false,
                  minimum: const EdgeInsets.all(16),
                  child: FilledButton(
                    onPressed: () => Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => CareBookingScreen(
                          requestId: widget.id,
                          client: widget.client,
                        ),
                      ),
                    ),
                    child: const Text('Mở booking'),
                  ),
                ),
              if (draft['status'] == _pending)
                Material(
                  color: AppColors.card,
                  child: SafeArea(
                    top: false,
                    minimum: const EdgeInsets.all(16),
                    child: Row(
                      children: [
                        Expanded(
                          child: OutlinedButton(
                            onPressed: _saving
                                ? null
                                : () => _decide(draft, false),
                            child: const Text('Từ chối'),
                          ),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          flex: 2,
                          child: FilledButton(
                            style: FilledButton.styleFrom(
                              backgroundColor: AppColors.primary,
                            ),
                            onPressed: _saving || !canApprove
                                ? null
                                : () => _decide(draft, true),
                            child: Text(
                              _saving ? 'Đang lưu…' : 'Duyệt yêu cầu',
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}

class _RequestCard extends StatelessWidget {
  const _RequestCard({required this.request, this.onTap});

  final Map<String, dynamic> request;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final status = request['status'];
    final tone = switch (status) {
      _pending => const Color(0xFF92400E),
      'FAMILY_REJECTED' => AppColors.danger,
      _ => AppColors.primary,
    };
    final tint = switch (status) {
      _pending => const Color(0xFFFEF3C7),
      'FAMILY_REJECTED' => AppColors.dangerLight,
      _ => AppColors.primaryLight,
    };
    final theme = Theme.of(context).textTheme;
    return Material(
      color: AppColors.card,
      clipBehavior: Clip.antiAlias,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: const BorderSide(color: AppColors.cardBorder),
      ),
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const CircleAvatar(
                backgroundColor: AppColors.primaryLight,
                foregroundColor: AppColors.primary,
                child: Icon(Icons.volunteer_activism_outlined, size: 20),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      request['serviceName']?.toString() ?? 'Dịch vụ chăm sóc',
                      style: theme.titleMedium?.copyWith(
                        color: AppColors.textPrimary,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      request['elderName']?.toString() ?? 'Người cao tuổi',
                      style: const TextStyle(color: AppColors.textSecondary),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      _time(request['requestedTime']),
                      style: const TextStyle(color: AppColors.textSecondary),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      _serviceDetails(request),
                      style: const TextStyle(color: AppColors.textSecondary),
                    ),
                    const SizedBox(height: 10),
                    DecoratedBox(
                      decoration: BoxDecoration(
                        color: tint,
                        borderRadius: BorderRadius.circular(16),
                      ),
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 5,
                        ),
                        child: Text(
                          _status(status),
                          style: theme.labelMedium?.copyWith(
                            color: tone,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              if (onTap != null)
                const Icon(Icons.chevron_right, color: AppColors.primary),
            ],
          ),
        ),
      ),
    );
  }
}

class _ReviewNotice extends StatelessWidget {
  const _ReviewNotice({
    required this.title,
    required this.message,
    required this.tone,
  });

  final String title;
  final String message;
  final Color tone;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.card,
        border: Border.all(color: AppColors.cardBorder),
        borderRadius: BorderRadius.circular(18),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(color: tone, fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 6),
          Text(message),
        ],
      ),
    );
  }
}
