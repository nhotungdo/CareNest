import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';

/// Hành động người nhà chọn trên màn hình Popup Cảnh báo Tức thời.
enum EmergencyAlertPopupAction {
  viewDetails,
  openCamera,
  dismiss,
}

/// Hiển thị màn hình Popup Cảnh báo Tức thời nổi trên cùng khi mở app hoặc có sự cố mới.
/// Hiển thị Popup cảnh báo khẩn cấp tức thời ngay khi Người giám hộ mở/quay lại app (UC-20).
Future<EmergencyAlertPopupAction?> showEmergencyAlertPopup({
  required BuildContext context,
  required EmergencyAlertResult alert,
  required String elderName,
  int additionalOpenCount = 0,
}) {
  HapticFeedback.heavyImpact();
  return showGeneralDialog<EmergencyAlertPopupAction>(
    context: context,
    barrierDismissible: true,
    barrierLabel: 'Cảnh báo khẩn cấp',
    barrierColor: const Color(0x99000000),
    transitionDuration: const Duration(milliseconds: 240),
    pageBuilder: (
      BuildContext dialogContext,
      Animation<double> animation,
      Animation<double> secondaryAnimation,
    ) {
      return SafeArea(
        child: Center(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 20),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: EmergencyAlertPopup(
                alert: alert,
                elderName: elderName,
                additionalOpenCount: additionalOpenCount,
                onViewDetails: () => Navigator.of(dialogContext).pop(
                  EmergencyAlertPopupAction.viewDetails,
                ),
                onOpenCamera: () => Navigator.of(dialogContext).pop(
                  EmergencyAlertPopupAction.openCamera,
                ),
                onDismiss: () => Navigator.of(dialogContext).pop(
                  EmergencyAlertPopupAction.dismiss,
                ),
              ),
            ),
          ),
        ),
      );
    },
    transitionBuilder: (
      BuildContext context,
      Animation<double> animation,
      Animation<double> secondaryAnimation,
      Widget child,
    ) {
      final CurvedAnimation curved = CurvedAnimation(
        parent: animation,
        curve: Curves.easeOutBack,
        reverseCurve: Curves.easeIn,
      );
      return FadeTransition(
        opacity: animation,
        child: ScaleTransition(
          scale: Tween<double>(begin: 0.9, end: 1.0).animate(curved),
          child: child,
        ),
      );
    },
  );
}

/// Nội dung card Popup Cảnh báo Tức thời cho Người nhà (Family Member).
class EmergencyAlertPopup extends StatefulWidget {
  const EmergencyAlertPopup({
    super.key,
    required this.alert,
    required this.elderName,
    this.additionalOpenCount = 0,
    required this.onViewDetails,
    required this.onOpenCamera,
    required this.onDismiss,
  });

  final EmergencyAlertResult alert;
  final String elderName;
  final int additionalOpenCount;
  final VoidCallback onViewDetails;
  final VoidCallback onOpenCamera;
  final VoidCallback onDismiss;

  @override
  State<EmergencyAlertPopup> createState() => _EmergencyAlertPopupState();
}

class _EmergencyAlertPopupState extends State<EmergencyAlertPopup>
    with SingleTickerProviderStateMixin {
  late final AnimationController _pulseController;
  late final Animation<double> _pulseScale;

  @override
  void initState() {
    super.initState();
    _pulseController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 950),
    )..repeat(reverse: true);
    _pulseScale = Tween<double>(begin: 0.94, end: 1.08).animate(
      CurvedAnimation(parent: _pulseController, curve: Curves.easeInOut),
    );
  }

  @override
  void dispose() {
    _pulseController.dispose();
    super.dispose();
  }

  bool get _isCriticalStyle {
    final EmergencyAlertResult a = widget.alert;
    return a.isDispatched115 ||
        a.severity.toUpperCase() == 'CRITICAL' ||
        a.triggerSource == 'WATCH_SOS' ||
        a.triggerSource == 'CAMERA_STROKE' ||
        a.triggerSource == 'NO_RESPONSE';
  }

  Color get _accentColor =>
      _isCriticalStyle ? const Color(0xFFDC2626) : const Color(0xFFD97706);

  Color get _softBg =>
      _isCriticalStyle ? const Color(0xFFFEF2F2) : const Color(0xFFFFFBEB);

  Color get _softBorder =>
      _isCriticalStyle ? const Color(0xFFFECACA) : const Color(0xFFFDE68A);

  IconData get _headerIcon {
    if (widget.alert.isDispatched115) return Icons.local_hospital_rounded;
    switch (widget.alert.triggerSource) {
      case 'CAMERA_STROKE':
        return Icons.videocam_rounded;
      case 'WATCH_VITAL':
        return Icons.monitor_heart_rounded;
      case 'NO_RESPONSE':
        return Icons.hearing_disabled_rounded;
      case 'WATCH_SOS':
      default:
        return Icons.sos_rounded;
    }
  }

  String get _headerBadgeText {
    if (widget.alert.isDispatched115) {
      return 'ĐÃ ĐIỀU PHỐI CẤP CỨU 115';
    }
    switch (widget.alert.triggerSource) {
      case 'CAMERA_STROKE':
        return 'CAMERA AI PHÁT HIỆN BẤT THƯỜNG';
      case 'WATCH_VITAL':
        return 'CẢNH BÁO CHỈ SỐ SINH TỒN';
      case 'NO_RESPONSE':
        return 'NGƯỜI CAO TUỔI KHÔNG PHẢN HỒI';
      case 'WATCH_SOS':
      default:
        return 'SOS KHẨN CẤP TỪ ĐỒNG HỒ';
    }
  }

  String _formatRelativeTime(String? rawIso) {
    if (rawIso == null || rawIso.trim().isEmpty) return 'Vừa phát sinh';
    final DateTime? parsed = DateTime.tryParse(rawIso.trim());
    if (parsed == null) return 'Vừa phát sinh';
    final Duration diff = DateTime.now().difference(parsed.toLocal());
    if (diff.inSeconds < 60) return 'Vừa xong';
    if (diff.inMinutes < 60) return '${diff.inMinutes} phút trước';
    if (diff.inHours < 24) return '${diff.inHours} giờ trước';
    return '${diff.inDays} ngày trước';
  }

  String get _staffStatusText {
    final EmergencyAlertResult a = widget.alert;
    final String? staff = a.acknowledgedByStaffName ?? a.assignedStaffName;
    if (a.isDispatched115) {
      return staff != null && staff.isNotEmpty
          ? 'Staff $staff đã điều phối cấp cứu 115'
          : 'Trạm trực CareNest đã điều phối cấp cứu 115';
    }
    if (a.alertStatus == 'PROCESSING') {
      return staff != null && staff.isNotEmpty
          ? 'Staff $staff đã tiếp nhận & đang xử lý'
          : 'Staff trực đang tiếp nhận & xử lý';
    }
    return 'Đang gửi tới trạm trực Staff để tiếp nhận ngay';
  }

  @override
  Widget build(BuildContext context) {
    final EmergencyAlertResult alert = widget.alert;
    final String displayElder =
        (alert.elderFullName != null && alert.elderFullName!.trim().isNotEmpty)
            ? alert.elderFullName!.trim()
            : widget.elderName;
    final String timeLabel =
        _formatRelativeTime(alert.lastTriggeredAt ?? alert.createdAt);
    final String desc = (alert.description != null &&
            alert.description!.trim().isNotEmpty)
        ? alert.description!.trim()
        : 'Hệ thống phát hiện tình huống cần kiểm tra khẩn cấp cho $displayElder.';

    return Material(
      color: Colors.transparent,
      child: Container(
        decoration: BoxDecoration(
          color: AppColors.card,
          borderRadius: BorderRadius.circular(24),
          border: Border.all(color: _accentColor, width: 2),
          boxShadow: const <BoxShadow>[
            BoxShadow(
              color: Color(0x40000000),
              blurRadius: 24,
              offset: Offset(0, 10),
            ),
          ],
        ),
        clipBehavior: Clip.antiAlias,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: <Widget>[
              // Header khẩn cấp
              Container(
                color: _accentColor,
                padding: const EdgeInsets.fromLTRB(18, 16, 14, 16),
                child: Row(
                  children: <Widget>[
                    ScaleTransition(
                      scale: _pulseScale,
                      child: Container(
                        width: 44,
                        height: 44,
                        decoration: BoxDecoration(
                          color: Colors.white.withValues(alpha: 0.2),
                          shape: BoxShape.circle,
                        ),
                        child: Icon(_headerIcon, color: Colors.white, size: 24),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: <Widget>[
                          Text(
                            _headerBadgeText,
                            style: const TextStyle(
                              fontSize: 12,
                              fontWeight: FontWeight.w800,
                              letterSpacing: 0.4,
                              color: Colors.white,
                            ),
                          ),
                          const SizedBox(height: 3),
                          Row(
                            children: <Widget>[
                              const Icon(
                                Icons.schedule_rounded,
                                size: 13,
                                color: Colors.white70,
                              ),
                              const SizedBox(width: 4),
                              Flexible(
                                child: Text(
                                  timeLabel,
                                  style: const TextStyle(
                                    fontSize: 12,
                                    fontWeight: FontWeight.w500,
                                    color: Colors.white70,
                                  ),
                                  overflow: TextOverflow.ellipsis,
                                ),
                              ),
                              if (alert.occurrenceCount > 1) ...<Widget>[
                                const SizedBox(width: 8),
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 7,
                                    vertical: 2,
                                  ),
                                  decoration: BoxDecoration(
                                    color: Colors.white.withValues(alpha: 0.22),
                                    borderRadius: BorderRadius.circular(10),
                                  ),
                                  child: Text(
                                    '×${alert.occurrenceCount} lần',
                                    style: const TextStyle(
                                      fontSize: 11,
                                      fontWeight: FontWeight.w700,
                                      color: Colors.white,
                                    ),
                                  ),
                                ),
                              ],
                            ],
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      key: const ValueKey<String>('alert-popup-close-icon'),
                      onPressed: widget.onDismiss,
                      tooltip: 'Đóng',
                      icon: const Icon(Icons.close_rounded, color: Colors.white),
                    ),
                  ],
                ),
              ),

              // Thân nội dung
              Padding(
                padding: const EdgeInsets.fromLTRB(18, 16, 18, 18),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: <Widget>[
                    Text(
                      displayElder,
                      style: const TextStyle(
                        fontSize: 20,
                        fontWeight: FontWeight.w800,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Text(
                      desc,
                      style: const TextStyle(
                        fontSize: 14,
                        height: 1.45,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 14),

                    // Hộp trạng thái Staff xử lý realtime
                    Container(
                      padding: const EdgeInsets.all(12),
                      decoration: BoxDecoration(
                        color: _softBg,
                        borderRadius: BorderRadius.circular(14),
                        border: Border.all(color: _softBorder),
                      ),
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: <Widget>[
                          Icon(
                            alert.alertStatus == 'PROCESSING' ||
                                    alert.isDispatched115
                                ? Icons.support_agent_rounded
                                : Icons.notifications_active_rounded,
                            size: 20,
                            color: _accentColor,
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: <Widget>[
                                Text(
                                  alert.statusLabelVi,
                                  style: TextStyle(
                                    fontSize: 13,
                                    fontWeight: FontWeight.w700,
                                    color: _accentColor,
                                  ),
                                ),
                                const SizedBox(height: 2),
                                Text(
                                  _staffStatusText,
                                  style: const TextStyle(
                                    fontSize: 12.5,
                                    color: AppColors.textSecondary,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),

                    if (widget.additionalOpenCount > 0) ...<Widget>[
                      const SizedBox(height: 10),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 8,
                        ),
                        decoration: BoxDecoration(
                          color: const Color(0xFFF3F4F6),
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Row(
                          children: <Widget>[
                            const Icon(
                              Icons.layers_outlined,
                              size: 16,
                              color: AppColors.textSecondary,
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                'Ngoài ra còn +${widget.additionalOpenCount} cảnh báo khác đang mở',
                                style: const TextStyle(
                                  fontSize: 12.5,
                                  fontWeight: FontWeight.w600,
                                  color: AppColors.textSecondary,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],

                    const SizedBox(height: 16),

                    // Nút chính: Xem chi tiết & Tiến trình
                    SizedBox(
                      height: 48,
                      child: ElevatedButton.icon(
                        key: const ValueKey<String>('alert-popup-view-details'),
                        onPressed: widget.onViewDetails,
                        icon: const Icon(Icons.timeline_rounded, size: 20),
                        label: const Text('Xem chi tiết & Tiến trình'),
                        style: ElevatedButton.styleFrom(
                          backgroundColor: _accentColor,
                          foregroundColor: Colors.white,
                          elevation: 0,
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                          textStyle: const TextStyle(
                            fontSize: 14.5,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 10),

                    // Nút phụ: Xem Camera trực tiếp
                    SizedBox(
                      height: 46,
                      child: OutlinedButton.icon(
                        key: const ValueKey<String>('alert-popup-open-camera'),
                        onPressed: widget.onOpenCamera,
                        icon: const Icon(Icons.videocam_outlined, size: 20),
                        label: const Text('Xem Camera trực tiếp'),
                        style: OutlinedButton.styleFrom(
                          foregroundColor: AppColors.primary,
                          side: const BorderSide(
                            color: AppColors.primary,
                            width: 1.4,
                          ),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                          textStyle: const TextStyle(
                            fontSize: 14,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 6),

                    // Nút đóng nhẹ
                    TextButton(
                      key: const ValueKey<String>('alert-popup-dismiss'),
                      onPressed: widget.onDismiss,
                      child: const Text(
                        'Đã nắm thông tin · Đóng',
                        style: TextStyle(
                          fontSize: 13.5,
                          fontWeight: FontWeight.w600,
                          color: AppColors.textSecondary,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
