import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/package/service_package_model.dart';
import 'package:carenest_mobile/features/package/service_package_service.dart';
import 'package:carenest_mobile/features/package/transaction_history_screen.dart';

enum _PaymentStage { created, submitted, confirmed, failed }

/// Màn hình Thanh toán QR giả lập (Mục 5.3 — CareNest v1.0).
/// Sau khi xác nhận (chế độ demo AUTO 10s), tự động gọi Backend cấp ID + Serial
/// Camera & Smartwatch gắn trực tiếp với hồ sơ người cao tuổi.
class QrPaymentScreen extends StatefulWidget {
  const QrPaymentScreen({
    super.key,
    required this.draft,
    this.service,
    this.autoConfirmSeconds = 10,
  });

  final ServiceOrderDraft draft;
  final ServicePackageService? service;
  final int autoConfirmSeconds;

  @override
  State<QrPaymentScreen> createState() => _QrPaymentScreenState();
}

class _QrPaymentScreenState extends State<QrPaymentScreen> {
  late final ServicePackageService _service;
  _PaymentStage _stage = _PaymentStage.created;
  late Duration _remainingOrderTime;
  int _confirmCountdown = 10;
  Timer? _orderTimer;
  Timer? _autoConfirmTimer;
  bool _submittingBackend = false;
  String? _errorMessage;
  PackagePurchaseReceipt? _receipt;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? ServicePackageService();
    _confirmCountdown = widget.autoConfirmSeconds;
    _remainingOrderTime = widget.draft.expiresAt.difference(DateTime.now());
    if (_remainingOrderTime.isNegative) {
      _remainingOrderTime = const Duration(hours: 24);
    }
    _orderTimer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      if (_stage != _PaymentStage.created && _stage != _PaymentStage.submitted) return;
      setState(() {
        final Duration next = _remainingOrderTime - const Duration(seconds: 1);
        _remainingOrderTime = next.isNegative ? Duration.zero : next;
      });
    });
    // Tự động đếm ngược ngay khi mở trang thanh toán QR (sau 10s tự động thành công & lưu lịch sử)
    _startAutoConfirmCountdown();
  }

  @override
  void dispose() {
    _orderTimer?.cancel();
    _autoConfirmTimer?.cancel();
    super.dispose();
  }

  void _copyText(String value, String label) {
    Clipboard.setData(ClipboardData(text: value));
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text('Đã sao chép $label: $value')),
    );
  }

  void _startAutoConfirmCountdown() {
    if (_stage == _PaymentStage.confirmed || _submittingBackend) {
      return;
    }
    _stage = _PaymentStage.submitted;
    _errorMessage = null;
    _confirmCountdown = widget.autoConfirmSeconds;

    _autoConfirmTimer?.cancel();
    _autoConfirmTimer = Timer.periodic(const Duration(seconds: 1), (Timer t) {
      if (!mounted) {
        t.cancel();
        return;
      }
      if (_confirmCountdown <= 1) {
        t.cancel();
        _finalizePayment();
      } else {
        setState(() => _confirmCountdown -= 1);
      }
    });
  }

  void _handleUserTransferred() {
    if (_stage != _PaymentStage.created && _stage != _PaymentStage.failed) {
      return;
    }
    setState(() {
      _startAutoConfirmCountdown();
    });
  }

  Future<void> _finalizePayment() async {
    if (_submittingBackend) return;
    _autoConfirmTimer?.cancel();
    setState(() {
      _submittingBackend = true;
      _confirmCountdown = 0;
    });
    try {
      final PackagePurchaseReceipt receipt =
          await _service.confirmSimulatedPaymentAndProvision(widget.draft);
      if (!mounted) return;
      setState(() {
        _receipt = receipt;
        _stage = _PaymentStage.confirmed;
        _submittingBackend = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _stage = _PaymentStage.failed;
        _errorMessage = e.message;
        _submittingBackend = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _stage = _PaymentStage.failed;
        _errorMessage = 'Không thể xác nhận đơn hàng: $e';
        _submittingBackend = false;
      });
    }
  }

  String _formatDuration(Duration d) {
    final int h = d.inHours;
    final int m = d.inMinutes.remainder(60);
    final int s = d.inSeconds.remainder(60);
    return '${h.toString().padLeft(2, '0')}:${m.toString().padLeft(2, '0')}:${s.toString().padLeft(2, '0')}';
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        foregroundColor: AppColors.textPrimary,
        elevation: 0,
        title: const Text(
          'Thanh toán QR giả lập',
          style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700),
        ),
      ),
      body: Column(
        children: [
          // Dải cảnh báo cố định ở đầu màn hình (Mục 5.3)
          Container(
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
            color: const Color(0xFFFEF3C7),
            child: const Row(
              children: [
                Icon(Icons.info_outline_rounded,
                    size: 18, color: Color(0xFFB45309)),
                SizedBox(width: 8),
                Expanded(
                  child: Text(
                    'Chế độ giả lập: không có tiền thật được chuyển',
                    style: TextStyle(
                      fontSize: 13,
                      fontWeight: FontWeight.w700,
                      color: Color(0xFF92400E),
                    ),
                  ),
                ),
              ],
            ),
          ),
          Expanded(
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: Center(
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 440),
                  child: _stage == _PaymentStage.confirmed && _receipt != null
                      ? _buildReceiptView(_receipt!)
                      : _buildQrPaymentView(),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildQrPaymentView() {
    final ServiceOrderDraft draft = widget.draft;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        // Hạn thanh toán 24 giờ
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(color: AppColors.cardBorder),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              const Row(
                children: [
                  Icon(Icons.timer_outlined,
                      size: 18, color: AppColors.primary),
                  SizedBox(width: 6),
                  Text(
                    'Hạn thanh toán đơn',
                    style: TextStyle(
                      fontSize: 13.5,
                      fontWeight: FontWeight.w600,
                      color: AppColors.textSecondary,
                    ),
                  ),
                ],
              ),
              Text(
                _formatDuration(_remainingOrderTime),
                style: const TextStyle(
                  fontSize: 15,
                  fontWeight: FontWeight.w800,
                  color: Color(0xFFB45309),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),

        // Khung QR + Số tiền + Nội dung chuyển khoản
        Container(
          padding: const EdgeInsets.all(18),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: AppColors.cardBorder),
          ),
          child: Column(
            children: [
              Text(
                draft.plan.name,
                style: const TextStyle(
                  fontSize: 15,
                  fontWeight: FontWeight.w700,
                  color: AppColors.primary,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                'Người thụ hưởng: ${draft.elderName}',
                style: const TextStyle(
                  fontSize: 13,
                  color: AppColors.textSecondary,
                ),
              ),
              const SizedBox(height: 14),

              // Ảnh QR từ asset (nếu chưa thêm ảnh thì hiện khung QR giả lập đẹp)
              Container(
                width: 210,
                height: 210,
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(16),
                  border: Border.all(color: const Color(0xFFD5E2DF), width: 1.5),
                ),
                child: Image.asset(
                  'assets/images/payment_qr.png',
                  fit: BoxFit.contain,
                  errorBuilder: (_, __, ___) => _FallbackQrVisual(
                    code: draft.transferContent,
                  ),
                ),
              ),
              const SizedBox(height: 14),

              // Số tiền cỡ chữ lớn
              const Text(
                'Số tiền cần chuyển',
                style: TextStyle(fontSize: 12.5, color: AppColors.textSecondary),
              ),
              const SizedBox(height: 2),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Text(
                    formatVnd(draft.amountDue),
                    style: const TextStyle(
                      fontSize: 28,
                      fontWeight: FontWeight.w800,
                      color: AppColors.textPrimary,
                    ),
                  ),
                  IconButton(
                    tooltip: 'Sao chép số tiền',
                    onPressed: () =>
                        _copyText('${draft.amountDue}', 'số tiền'),
                    icon: const Icon(Icons.copy_rounded,
                        size: 18, color: AppColors.primary),
                  ),
                ],
              ),
              const Divider(height: 20),

              // Nội dung chuyển khoản CN-<mã đơn>
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  const Text(
                    'Nội dung chuyển khoản',
                    style: TextStyle(
                      fontSize: 13,
                      color: AppColors.textSecondary,
                    ),
                  ),
                  Row(
                    children: [
                      Text(
                        draft.transferContent,
                        style: const TextStyle(
                          fontSize: 15,
                          fontWeight: FontWeight.w800,
                          color: AppColors.primary,
                        ),
                      ),
                      const SizedBox(width: 4),
                      InkWell(
                        onTap: () => _copyText(
                          draft.transferContent,
                          'nội dung chuyển khoản',
                        ),
                        child: const Padding(
                          padding: EdgeInsets.all(4),
                          child: Icon(Icons.copy_rounded,
                              size: 18, color: AppColors.primary),
                        ),
                      ),
                    ],
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'Thiết bị cấp kèm',
                    style: TextStyle(
                      fontSize: 13,
                      color: AppColors.textSecondary,
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Text(
                      '1 Camera AI (${draft.roomName}) + 1 Smartwatch',
                      textAlign: TextAlign.right,
                      style: const TextStyle(
                        fontSize: 12.5,
                        fontWeight: FontWeight.w600,
                        color: AppColors.textPrimary,
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),

        if (_stage == _PaymentStage.submitted) ...[
          Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: const Color(0xFFECFDF5),
              borderRadius: BorderRadius.circular(16),
              border: Border.all(color: const Color(0xFF6EE7B7)),
            ),
            child: Column(
              children: [
                const SizedBox(
                  width: 28,
                  height: 28,
                  child: CircularProgressIndicator(
                    strokeWidth: 3,
                    color: AppColors.primary,
                  ),
                ),
                const SizedBox(height: 10),
                Text(
                  _submittingBackend
                      ? 'Đang cấp mã Serial & lưu lịch sử giao dịch...'
                      : 'Đang chờ xác nhận giao dịch (${_confirmCountdown}s)...',
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    fontSize: 14,
                    fontWeight: FontWeight.w700,
                    color: Color(0xFF065F46),
                  ),
                ),
                if (!_submittingBackend) ...[
                  const SizedBox(height: 8),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      TextButton(
                        onPressed: _finalizePayment,
                        child: const Text('Xác nhận ngay (Demo)'),
                      ),
                      const SizedBox(width: 8),
                      TextButton(
                        onPressed: () {
                          _autoConfirmTimer?.cancel();
                          Navigator.of(context).pop(false);
                        },
                        child: const Text('Hủy'),
                      ),
                    ],
                  ),
                ],
              ],
            ),
          ),
        ] else ...[
          if (_stage == _PaymentStage.failed && _errorMessage != null) ...[
            Container(
              padding: const EdgeInsets.all(12),
              margin: const EdgeInsets.only(bottom: 12),
              decoration: BoxDecoration(
                color: const Color(0xFFFEF2F2),
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: const Color(0xFFFCA5A5)),
              ),
              child: Text(
                _errorMessage!,
                style: const TextStyle(
                  fontSize: 13,
                  color: Color(0xFFB91C1C),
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
            onPressed: _handleUserTransferred,
            icon: const Icon(Icons.check_circle_outline_rounded),
            label: Text(
              _stage == _PaymentStage.failed
                  ? 'Thử xác nhận lại'
                  : 'Tôi đã chuyển khoản',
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
            onPressed: () => Navigator.of(context).pop(false),
            child: const Text('Để sau (giữ đơn 24 giờ)'),
          ),
        ],
      ],
    );
  }

  Widget _buildReceiptView(PackagePurchaseReceipt receipt) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(20),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: const Color(0xFF6EE7B7), width: 1.5),
          ),
          child: Column(
            children: [
              Container(
                width: 60,
                height: 60,
                decoration: const BoxDecoration(
                  color: Color(0xFFDCFCE7),
                  shape: BoxShape.circle,
                ),
                child: const Icon(
                  Icons.verified_rounded,
                  size: 36,
                  color: Color(0xFF15803D),
                ),
              ),
              const SizedBox(height: 12),
              const Text(
                'Thanh toán thành công!',
                style: TextStyle(
                  fontSize: 20,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                'Biên nhận ${receipt.orderNo} · ${formatVnd(receipt.amountPaid)}',
                style: const TextStyle(
                  fontSize: 14,
                  fontWeight: FontWeight.w600,
                  color: AppColors.primary,
                ),
              ),
              const SizedBox(height: 14),
              const Divider(),
              const SizedBox(height: 8),
              _ReceiptRow(label: 'Gói đăng ký', value: receipt.packageName),
              _ReceiptRow(label: 'Người được theo dõi', value: receipt.elderName),
              _ReceiptRow(label: 'ID người sử dụng', value: receipt.elderId),
              const SizedBox(height: 12),
              const Align(
                alignment: Alignment.centerLeft,
                child: Text(
                  'Thiết bị đã cấp mã Serial & gắn trực tiếp hồ sơ:',
                  style: TextStyle(
                    fontSize: 13.5,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              const SizedBox(height: 8),
              for (final LinkedDeviceInfo cam in receipt.cameras)
                _SerialChipCard(
                  icon: Icons.videocam_rounded,
                  title: '${cam.label} (${cam.roomName ?? 'Phòng khách'})',
                  serial: cam.serialNumber,
                  deviceId: cam.id,
                  note: 'Staff trực Camera sẽ xem được toàn bộ hồ sơ của ${receipt.elderName}',
                ),
              if (receipt.smartwatch != null)
                _SerialChipCard(
                  icon: Icons.watch_rounded,
                  title: receipt.smartwatch!.label,
                  serial: receipt.smartwatch!.serialNumber,
                  deviceId: receipt.smartwatch!.id,
                  note: 'Đồng bộ nhịp tim, SpO2, nhắc thuốc & SOS cho ${receipt.elderName}',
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
          onPressed: () => Navigator.of(context).pop(true),
          child: const Text(
            'Hoàn tất & Xem đăng ký',
            style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
          ),
        ),
        const SizedBox(height: 10),
        OutlinedButton.icon(
          style: OutlinedButton.styleFrom(
            padding: const EdgeInsets.symmetric(vertical: 14),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
            ),
          ),
          onPressed: () {
            Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => const TransactionHistoryScreen(),
              ),
            );
          },
          icon: const Icon(Icons.receipt_long_rounded),
          label: const Text(
            'Xem lịch sử giao dịch',
            style: TextStyle(fontSize: 14.5, fontWeight: FontWeight.w600),
          ),
        ),
      ],
    );
  }
}

class _ReceiptRow extends StatelessWidget {
  const _ReceiptRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 132,
            child: Text(
              label,
              style: const TextStyle(
                fontSize: 12.5,
                color: AppColors.textSecondary,
              ),
            ),
          ),
          Expanded(
            child: Text(
              value,
              textAlign: TextAlign.right,
              style: const TextStyle(
                fontSize: 13,
                fontWeight: FontWeight.w700,
                color: AppColors.textPrimary,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _SerialChipCard extends StatelessWidget {
  const _SerialChipCard({
    required this.icon,
    required this.title,
    required this.serial,
    required this.deviceId,
    required this.note,
  });

  final IconData icon;
  final String title;
  final String serial;
  final String deviceId;
  final String note;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      margin: const EdgeInsets.only(bottom: 8),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: const Color(0xFFF3F8F7),
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: const Color(0xFFCCE3DF)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: AppColors.primary, size: 22),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: const TextStyle(
                    fontSize: 13.5,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textPrimary,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  'Serial: $serial',
                  style: const TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                    color: AppColors.primary,
                  ),
                ),
                Text(
                  'Device ID: $deviceId',
                  style: const TextStyle(
                    fontSize: 11,
                    color: AppColors.textSecondary,
                  ),
                ),
                const SizedBox(height: 3),
                Text(
                  note,
                  style: const TextStyle(
                    fontSize: 11.5,
                    color: Color(0xFF0F766E),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// Khung QR giả lập trực quan khi admin chưa thêm file `assets/images/payment_qr.png` (T19).
class _FallbackQrVisual extends StatelessWidget {
  const _FallbackQrVisual({required this.code});

  final String code;

  @override
  Widget build(BuildContext context) {
    return Column(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        const Icon(
          Icons.qr_code_2_rounded,
          size: 132,
          color: Color(0xFF0F172A),
        ),
        const SizedBox(height: 4),
        Text(
          'QR DEMO · $code',
          style: const TextStyle(
            fontSize: 11,
            fontWeight: FontWeight.w700,
            color: AppColors.primary,
          ),
        ),
        const Text(
          'Thêm ảnh tại assets/images/payment_qr.png',
          textAlign: TextAlign.center,
          style: TextStyle(fontSize: 9.5, color: AppColors.textSecondary),
        ),
      ],
    );
  }
}
