import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

String formatCaregiverVnd(Object? raw) {
  final num? value = raw is num ? raw : num.tryParse(raw?.toString() ?? '');
  final int rounded = (value ?? 0).round();
  final String formatted = rounded.abs().toString().replaceAllMapped(
    RegExp(r'\B(?=(\d{3})+(?!\d))'),
    (_) => '.',
  );
  return '${rounded < 0 ? '-' : ''}$formatted ₫';
}

class CaregiverWalletScreen extends StatefulWidget {
  const CaregiverWalletScreen({super.key, required this.client});

  static const String walletPath = '/caregiver-work-settings/me/wallet';

  final ApiClient client;

  @override
  State<CaregiverWalletScreen> createState() => _CaregiverWalletScreenState();
}

class _CaregiverWalletScreenState extends State<CaregiverWalletScreen> {
  Map<String, dynamic>? _wallet;
  bool _loading = true;
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final res = await widget.client.get(CaregiverWalletScreen.walletPath);
      final data = res['data'] is Map<String, dynamic>
          ? res['data'] as Map<String, dynamic>
          : res;
      if (!mounted) return;
      setState(() {
        _wallet = data;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _error = 'Không tải được thông tin ví. Vui lòng thử lại.';
        _loading = false;
      });
    }
  }

  Future<void> _showTopUpDialog() async {
    final wallet = _wallet;
    if (wallet == null || _busy) return;
    final int minRequired = (wallet['minRequiredWalletVnd'] as num?)?.round() ?? 100000;
    final int balance = (wallet['walletBalanceVnd'] as num?)?.round() ?? 0;
    final int needed = (minRequired - balance) > 0 ? (minRequired - balance) : 100000;

    final int? amount = await showDialog<int>(
      context: context,
      builder: (ctx) => _TopUpDialog(
        initialAmount: needed,
      ),
    );
    if (!mounted || amount == null || amount <= 0) return;

    final Map<String, dynamic>? updatedWallet =
        await Navigator.of(context).push<Map<String, dynamic>>(
      MaterialPageRoute<Map<String, dynamic>>(
        builder: (_) => _TopUpQrScreen(
          client: widget.client,
          amountVnd: amount,
        ),
      ),
    );
    if (!mounted || updatedWallet == null) return;
    setState(() {
      _wallet = updatedWallet;
    });
  }

  Future<void> _showWithdrawDialog() async {
    final wallet = _wallet;
    if (wallet == null || _busy) return;
    final int balance = (wallet['walletBalanceVnd'] as num?)?.round() ?? 0;
    final int available = (wallet['withdrawableAvailableVnd'] as num?)?.round() ?? 0;
    final int minRequired = (wallet['minRequiredWalletVnd'] as num?)?.round() ?? 100000;
    if (balance <= 0) {
      _showMessage('Số dư ví hiện tại đang là 0 ₫.');
      return;
    }

    final Map<String, dynamic>? payload = await showDialog<Map<String, dynamic>>(
      context: context,
      builder: (ctx) => _WithdrawDialog(
        balance: balance,
        available: available,
        minRequired: minRequired,
      ),
    );
    if (!mounted || payload == null) return;

    await _submitAction(
      () => widget.client.post(
        '${CaregiverWalletScreen.walletPath}/withdraw',
        body: payload,
      ),
      successMessage: payload['mode'] == 'FULL_LOCK'
          ? 'Đã rút toàn bộ ví. Hãy nạp lại ${formatCaregiverVnd(minRequired)} khi muốn nhận đơn trở lại.'
          : 'Đã rút tiền thành công.',
    );
  }

  Future<void> _submitAction(
    Future<Map<String, dynamic>> Function() request, {
    required String successMessage,
  }) async {
    setState(() => _busy = true);
    try {
      final res = await request();
      final data = res['data'] is Map<String, dynamic>
          ? res['data'] as Map<String, dynamic>
          : res;
      if (!mounted) return;
      setState(() {
        _wallet = data;
        _busy = false;
      });
      _showMessage(successMessage);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _busy = false);
      _showMessage(e.message, isError: true);
    } catch (_) {
      if (!mounted) return;
      setState(() => _busy = false);
      _showMessage('Không thực hiện được giao dịch. Vui lòng thử lại.', isError: true);
    }
  }

  void _showMessage(String message, {bool isError = false}) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text(message),
          backgroundColor: isError ? AppColors.danger : AppColors.primary,
          behavior: SnackBarBehavior.floating,
        ),
      );
  }

  @override
  Widget build(BuildContext context) {
    final wallet = _wallet;
    final bool eligible = wallet?['eligibleForJobs'] == true;
    final List<Map<String, dynamic>> txs = (wallet?['transactions'] as List? ?? const [])
        .whereType<Map<String, dynamic>>()
        .toList();

    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        titleTextStyle: AppTextStyles.heading2,
        title: const Text('Ví CareNest'),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(_error!, textAlign: TextAlign.center),
                      const SizedBox(height: 8),
                      OutlinedButton(onPressed: _load, child: const Text('Tải lại')),
                    ],
                  ),
                )
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView(
                    padding: const EdgeInsets.all(16),
                    children: [
                      Container(
                        padding: const EdgeInsets.all(16),
                        decoration: BoxDecoration(
                          color: AppColors.primary,
                          borderRadius: BorderRadius.circular(20),
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                const Text(
                                  'Số dư ví hiện tại',
                                  style: TextStyle(color: AppColors.primaryLight),
                                ),
                                Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                                  decoration: BoxDecoration(
                                    color: eligible ? const Color(0xFFDCFCE7) : const Color(0xFFFFEADC),
                                    borderRadius: BorderRadius.circular(20),
                                  ),
                                  child: Text(
                                    eligible ? 'Đang mở nhận đơn' : 'Khóa nhận đơn',
                                    style: TextStyle(
                                      fontSize: 12,
                                      fontWeight: FontWeight.w700,
                                      color: eligible ? const Color(0xFF166534) : const Color(0xFF9A3412),
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 6),
                            Text(
                              formatCaregiverVnd(wallet?['walletBalanceVnd']),
                              style: const TextStyle(
                                fontSize: 28,
                                fontWeight: FontWeight.w800,
                                color: Colors.white,
                              ),
                            ),
                            const SizedBox(height: 14),
                            Row(
                              children: [
                                Expanded(
                                  child: FilledButton.icon(
                                    style: FilledButton.styleFrom(
                                      backgroundColor: Colors.white,
                                      foregroundColor: AppColors.primary,
                                    ),
                                    onPressed: _busy ? null : _showTopUpDialog,
                                    icon: const Icon(Icons.add_circle_outline),
                                    label: const Text('Nạp ký quỹ'),
                                  ),
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: OutlinedButton.icon(
                                    style: OutlinedButton.styleFrom(
                                      foregroundColor: Colors.white,
                                      side: const BorderSide(color: Colors.white70),
                                    ),
                                    onPressed: _busy ? null : _showWithdrawDialog,
                                    icon: const Icon(Icons.account_balance_wallet_outlined),
                                    label: const Text('Rút tiền'),
                                  ),
                                ),
                              ],
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 16),
                      const Text('Lịch sử ví & Thu nhập ca', style: AppTextStyles.heading2),
                      const SizedBox(height: 8),
                      if (txs.isEmpty)
                        const AuthCard(
                          padding: EdgeInsets.all(16),
                          child: Text('Chưa có giao dịch ví nào. Hãy nạp ký quỹ 100.000 ₫ để bắt đầu nhận đơn.'),
                        )
                      else
                        for (final tx in txs) ...[
                          AuthCard(
                            padding: const EdgeInsets.all(14),
                            child: Row(
                              children: [
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Text(tx['title']?.toString() ?? 'Giao dịch', style: AppTextStyles.fieldLabel),
                                      const SizedBox(height: 2),
                                      if (tx['note'] != null)
                                        Text(tx['note'].toString(), style: AppTextStyles.caption),
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 8),
                                Text(
                                  '${tx['direction'] == 'OUTFLOW' ? '-' : '+'}${formatCaregiverVnd(tx['netAmountVnd'])}',
                                  style: TextStyle(
                                    fontWeight: FontWeight.w700,
                                    color: tx['direction'] == 'OUTFLOW' ? AppColors.danger : AppColors.primary,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(height: 8),
                        ],
                    ],
                  ),
                ),
    );
  }
}

class _TopUpDialog extends StatefulWidget {
  const _TopUpDialog({
    required this.initialAmount,
  });

  final int initialAmount;

  @override
  State<_TopUpDialog> createState() => _TopUpDialogState();
}

class _TopUpDialogState extends State<_TopUpDialog> {
  late final TextEditingController _controller = TextEditingController(
    text: '${widget.initialAmount}',
  );
  String? _errorText;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _submit() {
    final parsed = int.tryParse(_controller.text.replaceAll(RegExp(r'\D'), ''));
    if (parsed == null || parsed <= 0) {
      setState(() => _errorText = 'Vui lòng nhập số tiền lớn hơn 0.');
      return;
    }
    FocusScope.of(context).unfocus();
    Navigator.of(context).pop(parsed);
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Nạp tiền'),
      content: SingleChildScrollView(
        child: TextField(
          controller: _controller,
          keyboardType: TextInputType.number,
          onChanged: (_) {
            if (_errorText != null) {
              setState(() => _errorText = null);
            }
          },
          decoration: InputDecoration(
            labelText: 'Số tiền nạp (VNĐ)',
            errorText: _errorText,
            border: const OutlineInputBorder(),
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () {
            FocusScope.of(context).unfocus();
            Navigator.of(context).pop();
          },
          child: const Text('Hủy'),
        ),
        FilledButton(
          onPressed: _submit,
          child: const Text('Xác nhận nạp'),
        ),
      ],
    );
  }
}

class _TopUpQrScreen extends StatefulWidget {
  const _TopUpQrScreen({
    required this.client,
    required this.amountVnd,
  });

  final ApiClient client;
  final int amountVnd;

  @override
  State<_TopUpQrScreen> createState() => _TopUpQrScreenState();
}

class _TopUpQrScreenState extends State<_TopUpQrScreen> {
  bool _submitting = false;
  String? _error;
  Map<String, dynamic>? _updatedWallet;

  Future<void> _confirmTopUp() async {
    if (_submitting || _updatedWallet != null) return;
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      final res = await widget.client.post(
        '${CaregiverWalletScreen.walletPath}/topup',
        body: {'amountVnd': widget.amountVnd},
      );
      final data = res['data'] is Map<String, dynamic>
          ? res['data'] as Map<String, dynamic>
          : res;
      if (!mounted) return;
      setState(() {
        _updatedWallet = data;
        _submitting = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _submitting = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _error = 'Không thể xác nhận nạp tiền. Vui lòng thử lại.';
        _submitting = false;
      });
    }
  }

  void _closeScreen() {
    if (_submitting) return;
    Navigator.of(context).pop(_updatedWallet);
  }

  @override
  Widget build(BuildContext context) {
    final bool succeeded = _updatedWallet != null;
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && !_submitting) {
          Navigator.of(context).pop(_updatedWallet);
        }
      },
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.card,
          titleTextStyle: AppTextStyles.heading2,
          leading: IconButton(
            icon: const Icon(Icons.arrow_back),
            onPressed: _submitting ? null : _closeScreen,
          ),
          title: Text(succeeded ? 'Nạp tiền thành công' : 'Quét mã QR nạp tiền'),
        ),
        body: SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 440),
              child: succeeded ? _buildSuccessView() : _buildQrView(),
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildQrView() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        AuthCard(
          padding: const EdgeInsets.all(20),
          child: Column(
            children: [
              const Text(
                'Nạp tiền vào Ví CareNest',
                style: TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w700,
                  color: AppColors.primary,
                ),
              ),
              const SizedBox(height: 4),
              const Text(
                'Quét mã QR bên dưới rồi bấm Xác nhận để hoàn tất nạp tiền',
                textAlign: TextAlign.center,
                style: AppTextStyles.caption,
              ),
              const SizedBox(height: 16),
              Container(
                width: 210,
                height: 210,
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(16),
                  border: Border.all(color: AppColors.cardBorder, width: 1.5),
                ),
                child: Image.asset(
                  'assets/images/carenest_payment_demo_qr.png',
                  fit: BoxFit.contain,
                  filterQuality: FilterQuality.none,
                  errorBuilder: (_, _, _) => const Icon(
                    Icons.qr_code_2_rounded,
                    size: 160,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              const SizedBox(height: 16),
              const Text('Số tiền cần chuyển', style: AppTextStyles.caption),
              const SizedBox(height: 4),
              Text(
                formatCaregiverVnd(widget.amountVnd),
                style: const TextStyle(
                  fontSize: 28,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimary,
                ),
              ),
              const Divider(height: 24),
              const _DetailRow(
                label: 'Nội dung chuyển khoản',
                value: 'CN-NAPVI',
                valueColor: AppColors.primary,
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        if (_error != null) ...[
          Container(
            padding: const EdgeInsets.all(12),
            margin: const EdgeInsets.only(bottom: 12),
            decoration: BoxDecoration(
              color: const Color(0xFFFEF2F2),
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: const Color(0xFFFCA5A5)),
            ),
            child: Text(
              _error!,
              style: const TextStyle(
                fontSize: 13,
                color: AppColors.danger,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
        FilledButton.icon(
          style: FilledButton.styleFrom(
            backgroundColor: AppColors.primary,
            padding: const EdgeInsets.symmetric(vertical: 15),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
            ),
          ),
          onPressed: _submitting ? null : _confirmTopUp,
          icon: _submitting
              ? const SizedBox(
                  width: 18,
                  height: 18,
                  child: CircularProgressIndicator(
                    strokeWidth: 2.2,
                    color: Colors.white,
                  ),
                )
              : const Icon(Icons.check_circle_outline_rounded),
          label: Text(
            _submitting ? 'Đang xử lý...' : 'Xác nhận',
            style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
          ),
        ),
        const SizedBox(height: 10),
        OutlinedButton(
          style: OutlinedButton.styleFrom(
            padding: const EdgeInsets.symmetric(vertical: 14),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
            ),
          ),
          onPressed: _submitting ? null : _closeScreen,
          child: const Text('Hủy'),
        ),
      ],
    );
  }

  Widget _buildSuccessView() {
    final wallet = _updatedWallet!;
    final bool eligible = wallet['eligibleForJobs'] == true;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(22),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: const Color(0xFF6EE7B7), width: 1.5),
          ),
          child: Column(
            children: [
              Container(
                width: 64,
                height: 64,
                decoration: const BoxDecoration(
                  color: Color(0xFFDCFCE7),
                  shape: BoxShape.circle,
                ),
                child: const Icon(
                  Icons.verified_rounded,
                  size: 38,
                  color: Color(0xFF15803D),
                ),
              ),
              const SizedBox(height: 14),
              const Text(
                'Nạp tiền thành công!',
                style: TextStyle(
                  fontSize: 20,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                '+${formatCaregiverVnd(widget.amountVnd)}',
                style: const TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w800,
                  color: AppColors.primary,
                ),
              ),
              const SizedBox(height: 16),
              const Divider(),
              const SizedBox(height: 8),
              _DetailRow(
                label: 'Hình thức',
                value: 'Chuyển khoản QR',
              ),
              _DetailRow(
                label: 'Số tiền đã nạp',
                value: formatCaregiverVnd(widget.amountVnd),
              ),
              _DetailRow(
                label: 'Số dư ví mới',
                value: formatCaregiverVnd(wallet['walletBalanceVnd']),
              ),
              _DetailRow(
                label: 'Trạng thái nhận đơn',
                value: eligible ? 'Đang mở nhận đơn' : 'Khóa nhận đơn',
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        FilledButton(
          style: FilledButton.styleFrom(
            backgroundColor: AppColors.primary,
            padding: const EdgeInsets.symmetric(vertical: 15),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
            ),
          ),
          onPressed: _closeScreen,
          child: const Text(
            'Quay lại Ví CareNest',
            style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
          ),
        ),
      ],
    );
  }
}

class _DetailRow extends StatelessWidget {
  const _DetailRow({
    required this.label,
    required this.value,
    this.valueColor = AppColors.textPrimary,
  });

  final String label;
  final String value;
  final Color valueColor;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 5),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Text(label, style: AppTextStyles.caption),
          ),
          const SizedBox(width: 12),
          Flexible(
            child: Text(
              value,
              textAlign: TextAlign.right,
              style: TextStyle(
                fontSize: 13.5,
                fontWeight: FontWeight.w700,
                color: valueColor,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _WithdrawDialog extends StatefulWidget {
  const _WithdrawDialog({
    required this.balance,
    required this.available,
    required this.minRequired,
  });

  final int balance;
  final int available;
  final int minRequired;

  @override
  State<_WithdrawDialog> createState() => _WithdrawDialogState();
}

class _WithdrawDialogState extends State<_WithdrawDialog> {
  late String _mode = widget.available > 0 ? 'AVAILABLE_ONLY' : 'FULL_LOCK';
  late final TextEditingController _controller = TextEditingController(
    text: widget.available > 0 ? '${widget.available}' : '${widget.balance}',
  );

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Widget _modeOption({
    required String value,
    required bool enabled,
    required String title,
    required String subtitle,
    required VoidCallback onSelect,
  }) {
    final bool selected = _mode == value;
    return InkWell(
      borderRadius: BorderRadius.circular(12),
      onTap: enabled ? onSelect : null,
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(
              selected ? Icons.radio_button_checked : Icons.radio_button_off,
              color: !enabled
                  ? AppColors.cardBorder
                  : selected
                      ? AppColors.primary
                      : AppColors.textSecondary,
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: AppTextStyles.fieldLabel.copyWith(
                      color: enabled ? AppColors.textPrimary : AppColors.hint,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(subtitle, style: AppTextStyles.caption),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Rút tiền từ ví (Demo)'),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            _modeOption(
              value: 'AVAILABLE_ONLY',
              enabled: widget.available > 0,
              title: 'Rút phần khả dụng',
              subtitle:
                  'Tối đa ${formatCaregiverVnd(widget.available)} (giữ lại ${formatCaregiverVnd(widget.minRequired)} để tiếp tục nhận đơn)',
              onSelect: () => setState(() {
                _mode = 'AVAILABLE_ONLY';
                _controller.text = '${widget.available}';
              }),
            ),
            _modeOption(
              value: 'FULL_LOCK',
              enabled: true,
              title: 'Rút toàn bộ ví & Khóa nhận đơn',
              subtitle:
                  'Rút hết ${formatCaregiverVnd(widget.balance)}. Bạn sẽ không nhận được đơn mới cho tới khi nạp lại tối thiểu ${formatCaregiverVnd(widget.minRequired)}.',
              onSelect: () => setState(() {
                _mode = 'FULL_LOCK';
                _controller.text = '${widget.balance}';
              }),
            ),
            if (_mode == 'AVAILABLE_ONLY') ...[
              const SizedBox(height: 8),
              TextField(
                controller: _controller,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Số tiền muốn rút (VNĐ)',
                  border: OutlineInputBorder(),
                ),
              ),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: () {
            FocusScope.of(context).unfocus();
            Navigator.of(context).pop();
          },
          child: const Text('Hủy'),
        ),
        FilledButton(
          style: FilledButton.styleFrom(
            backgroundColor: _mode == 'FULL_LOCK' ? AppColors.danger : AppColors.primary,
          ),
          onPressed: () {
            FocusScope.of(context).unfocus();
            final amount = int.tryParse(_controller.text.replaceAll(RegExp(r'\D'), ''));
            Navigator.of(context).pop({
              'mode': _mode,
              if (_mode == 'AVAILABLE_ONLY') 'amountVnd': amount ?? widget.available,
            });
          },
          child: Text(_mode == 'FULL_LOCK' ? 'Rút hết & Khóa' : 'Xác nhận rút'),
        ),
      ],
    );
  }
}
