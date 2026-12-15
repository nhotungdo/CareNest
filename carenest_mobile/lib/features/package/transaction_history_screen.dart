import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';

/// Màn hình Lịch sử giao dịch của Family Member:
/// - Hiển thị các giao dịch mua gói thiết bị, đặt lịch chăm sóc và hoàn trả/khấu hao.
class TransactionHistoryScreen extends StatefulWidget {
  const TransactionHistoryScreen({
    super.key,
    this.apiClient,
  });

  final ApiClient? apiClient;

  @override
  State<TransactionHistoryScreen> createState() =>
      _TransactionHistoryScreenState();
}

class _TransactionHistoryScreenState extends State<TransactionHistoryScreen> {
  late final ApiClient _apiClient;
  List<Map<String, dynamic>> _items = <Map<String, dynamic>>[];
  String _filter = 'ALL';
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _apiClient = widget.apiClient ?? CareNestSession.instance.apiClient;
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final Map<String, dynamic> res =
          await _apiClient.get('/transactions/my');
      final dynamic data = res['data'];
      final List<Map<String, dynamic>> parsed = data is List
          ? data.whereType<Map<String, dynamic>>().toList()
          : <Map<String, dynamic>>[];
      if (!mounted) return;
      setState(() => _items = parsed);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = 'Không tải được lịch sử giao dịch: $e');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  List<Map<String, dynamic>> get _filtered {
    if (_filter == 'ALL') return _items;
    return _items.where((t) => t['category'] == _filter).toList();
  }

  String _formatVnd(num? value) {
    final int n = (value ?? 0).round();
    final String s = n.abs().toString();
    final StringBuffer buf = StringBuffer();
    for (int i = 0; i < s.length; i++) {
      if (i > 0 && (s.length - i) % 3 == 0) buf.write('.');
      buf.write(s[i]);
    }
    return '${n < 0 ? '-' : ''}${buf.toString()}đ';
  }

  String _formatDate(dynamic raw) {
    if (raw == null) return '—';
    final DateTime? dt = DateTime.tryParse(raw.toString());
    if (dt == null) return raw.toString();
    String two(int v) => v.toString().padLeft(2, '0');
    return '${two(dt.day)}/${two(dt.month)}/${dt.year} ${two(dt.hour)}:${two(dt.minute)}';
  }

  @override
  Widget build(BuildContext context) {
    final int totalPaid = _items
        .where((t) =>
            t['direction'] == 'INFLOW' && t['status'] == 'COMPLETED')
        .fold<int>(0, (sum, t) => sum + ((t['netAmountVnd'] as num?)?.round() ?? 0));
    final int totalRefunded = _items
        .where((t) =>
            t['direction'] == 'REFUND' && t['status'] == 'REFUNDED')
        .fold<int>(0, (sum, t) => sum + ((t['netAmountVnd'] as num?)?.round() ?? 0));

    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        title: const Text('Lịch sử giao dịch'),
        backgroundColor: AppColors.card,
        foregroundColor: AppColors.textPrimary,
        elevation: 0,
      ),
      body: RefreshIndicator(
        onRefresh: _load,
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: <Widget>[
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                gradient: const LinearGradient(
                  colors: <Color>[Color(0xFF0F766E), Color(0xFF14B8A6)],
                  begin: Alignment.topLeft,
                  end: Alignment.bottomRight,
                ),
                borderRadius: BorderRadius.circular(18),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  const Text(
                    'Tổng quan thanh toán gia đình',
                    style: TextStyle(
                      color: Colors.white70,
                      fontSize: 13,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    _formatVnd(totalPaid),
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 24,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: <Widget>[
                      Text(
                        'Đã hoàn trả: ${_formatVnd(totalRefunded)}',
                        style: const TextStyle(color: Colors.white, fontSize: 13),
                      ),
                      Text(
                        '${_items.length} giao dịch',
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 13,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: <Widget>[
                  _chip('ALL', 'Tất cả'),
                  const SizedBox(width: 8),
                  _chip('DEVICE_PACKAGE', 'Gói thiết bị'),
                  const SizedBox(width: 8),
                  _chip('CARE_BOOKING', 'Đặt lịch chăm sóc'),
                  const SizedBox(width: 8),
                  _chip('TRIAL_RETURN_REFUND', 'Hoàn trả & Khấu hao'),
                ],
              ),
            ),
            const SizedBox(height: 14),
            if (_loading)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 48),
                child: Center(child: CircularProgressIndicator()),
              )
            else if (_error != null)
              Container(
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: const Color(0xFFFEE2E2),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Text(
                  _error!,
                  style: const TextStyle(color: Color(0xFFB91C1C)),
                ),
              )
            else if (_filtered.isEmpty)
              Container(
                padding: const EdgeInsets.all(28),
                decoration: BoxDecoration(
                  color: AppColors.card,
                  borderRadius: BorderRadius.circular(16),
                ),
                child: const Column(
                  children: <Widget>[
                    Icon(Icons.receipt_long_outlined,
                        size: 42, color: AppColors.hint),
                    SizedBox(height: 10),
                    Text(
                      'Chưa có giao dịch nào phù hợp.',
                      style: TextStyle(
                        color: AppColors.textSecondary,
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                  ],
                ),
              )
            else
              ..._filtered.map(_buildCard),
          ],
        ),
      ),
    );
  }

  Widget _chip(String key, String label) {
    final bool selected = _filter == key;
    return ChoiceChip(
      label: Text(label),
      selected: selected,
      onSelected: (_) => setState(() => _filter = key),
      selectedColor: AppColors.primary.withValues(alpha: 0.18),
      labelStyle: TextStyle(
        color: selected ? AppColors.primary : AppColors.textSecondary,
        fontWeight: selected ? FontWeight.w600 : FontWeight.w500,
      ),
    );
  }

  Widget _buildCard(Map<String, dynamic> tx) {
    final bool isRefund = tx['direction'] == 'REFUND';
    final String status = (tx['status'] ?? 'COMPLETED').toString();
    final Color statusColor = switch (status) {
      'COMPLETED' => const Color(0xFF047857),
      'REFUNDED' => const Color(0xFF0369A1),
      'CANCELLED' => const Color(0xFFB91C1C),
      _ => const Color(0xFFB45309),
    };
    final String statusLabel = switch (status) {
      'COMPLETED' => 'Thành công',
      'REFUNDED' => 'Đã hoàn tiền',
      'CANCELLED' => 'Đã hủy',
      _ => 'Chờ xử lý',
    };

    final int depreciation = (tx['depreciationAmountVnd'] as num?)?.round() ?? 0;
    final int damage = (tx['damageDeductionVnd'] as num?)?.round() ?? 0;
    final int accessory = (tx['accessoryDeductionVnd'] as num?)?.round() ?? 0;

    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Row(
            children: <Widget>[
              Container(
                padding: const EdgeInsets.all(8),
                decoration: BoxDecoration(
                  color: isRefund
                      ? const Color(0xFFE0F2FE)
                      : const Color(0xFFCCFBF1),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Icon(
                  isRefund
                      ? Icons.assignment_return_rounded
                      : Icons.payments_rounded,
                  color: isRefund
                      ? const Color(0xFF0369A1)
                      : const Color(0xFF0F766E),
                  size: 20,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: <Widget>[
                    Text(
                      (tx['title'] ?? 'Giao dịch CareNest').toString(),
                      style: const TextStyle(
                        fontWeight: FontWeight.w600,
                        fontSize: 15,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      '${tx['transactionCode'] ?? '—'} · ${_formatDate(tx['createdAt'])}',
                      style: const TextStyle(
                        fontSize: 12,
                        color: AppColors.hint,
                      ),
                    ),
                  ],
                ),
              ),
              Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                decoration: BoxDecoration(
                  color: statusColor.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(8),
                ),
                child: Text(
                  statusLabel,
                  style: TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w600,
                    color: statusColor,
                  ),
                ),
              ),
            ],
          ),
          if (tx['elderName'] != null &&
              tx['elderName'].toString().isNotEmpty) ...<Widget>[
            const SizedBox(height: 8),
            Text(
              'Hồ sơ: ${tx['elderName']}',
              style: const TextStyle(
                fontSize: 13,
                color: AppColors.textSecondary,
              ),
            ),
          ],
          if (isRefund && (depreciation > 0 || damage > 0 || accessory > 0)) ...<Widget>[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(
                color: const Color(0xFFF8FAFC),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  Text(
                    'Giá trị gốc: ${_formatVnd(tx['grossAmountVnd'] as num?)}',
                    style: const TextStyle(fontSize: 12, color: AppColors.textSecondary),
                  ),
                  if (depreciation > 0)
                    Text(
                      'Khấu hao sử dụng: -${_formatVnd(depreciation)}',
                      style: const TextStyle(fontSize: 12, color: Color(0xFFB45309)),
                    ),
                  if (damage > 0)
                    Text(
                      'Khấu trừ hư hại (Loại ${tx['conditionGrade'] ?? 'A'}): -${_formatVnd(damage)}',
                      style: const TextStyle(fontSize: 12, color: Color(0xFFB91C1C)),
                    ),
                  if (accessory > 0)
                    Text(
                      'Thiếu phụ kiện (${tx['missingAccessories'] ?? 0} món): -${_formatVnd(accessory)}',
                      style: const TextStyle(fontSize: 12, color: Color(0xFFB91C1C)),
                    ),
                ],
              ),
            ),
          ],
          const Divider(height: 18),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: <Widget>[
              Text(
                isRefund ? 'Số tiền hoàn thực nhận' : 'Số tiền thanh toán',
                style: const TextStyle(
                  fontSize: 13,
                  color: AppColors.textSecondary,
                ),
              ),
              Text(
                '${isRefund ? '+' : ''}${_formatVnd(tx['netAmountVnd'] as num?)}',
                style: TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w700,
                  color: isRefund
                      ? const Color(0xFF0369A1)
                      : AppColors.textPrimary,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
