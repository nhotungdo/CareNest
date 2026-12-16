import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';

import 'package:carenest_mobile/features/watch/watch_vital_service.dart';

/// Mặt đồng hồ chính Figma: "CareNest — Đồng hồ (Đo Nhịp tim & SpO2)".
class WatchVitalsFace extends StatelessWidget {
  const WatchVitalsFace({
    super.key,
    required this.controller,
    required this.diameter,
    required this.onOpenSyncControls,
    required this.onTriggerSos,
  });

  static const Color _watchBg = Color(0xFF111415);
  static const Color _cardBg = Color(0xFF1C2021);
  static const Color _tealAccent = Color(0xFF7AE5D3);
  static const Color _pinkHr = Color(0xFFFCA5A5);
  static const Color _skySpo2 = Color(0xFF7DD3FC);
  static const Color _sosRed = Color(0xFFC62828);

  final WatchVitalController controller;
  final double diameter;
  final VoidCallback onOpenSyncControls;
  final VoidCallback onTriggerSos;

  @override
  Widget build(BuildContext context) {
    final double scale = (diameter / 227.0).clamp(0.80, 1.15);
    return AnimatedBuilder(
      animation: controller,
      builder: (BuildContext context, _) {
        final bool violated = controller.isViolated;
        return Container(
          color: _watchBg,
          child: Stack(
            children: <Widget>[
              Padding(
                padding: EdgeInsets.fromLTRB(
                  20 * scale,
                  18 * scale,
                  20 * scale,
                  12 * scale,
                ),
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: <Widget>[
                    Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: <Widget>[
                        Container(
                          width: 18 * scale,
                          height: 18 * scale,
                          padding: EdgeInsets.all(2 * scale),
                          decoration: const BoxDecoration(
                            color: Colors.white,
                            shape: BoxShape.circle,
                          ),
                          child: Image.asset(
                            'assets/images/carenest_watch_icon.png',
                            fit: BoxFit.contain,
                          ),
                        ),
                        SizedBox(width: 5 * scale),
                        Flexible(
                          child: Text(
                            controller.elderTitle,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: Colors.white,
                              fontSize: 12.5 * scale,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                        SizedBox(width: 4 * scale),
                        Container(
                          width: 6 * scale,
                          height: 6 * scale,
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            color: controller.isConnected
                                ? const Color(0xFF22C55E)
                                : const Color(0xFFEF4444),
                          ),
                        ),
                      ],
                    ),
                    Column(
                      mainAxisSize: MainAxisSize.min,
                      children: <Widget>[
                        _buildVitalTile(
                          scale: scale,
                          leading: Icon(
                            Icons.favorite_rounded,
                            color: _pinkHr,
                            size: 16 * scale,
                          ),
                          label: 'Nhịp tim',
                          value: '${controller.heartRate}',
                          unit: ' bpm',
                          valueColor:
                              violated ? const Color(0xFFF87171) : _pinkHr,
                          onTap: onOpenSyncControls,
                        ),
                        SizedBox(height: 6 * scale),
                        _buildVitalTile(
                          scale: scale,
                          leading: _buildSpo2Icon(scale),
                          label: 'SpO2',
                          value: '${controller.spo2}%',
                          unit: '',
                          valueColor:
                              violated ? const Color(0xFFF87171) : _skySpo2,
                          onTap: onOpenSyncControls,
                        ),
                      ],
                    ),
                    Column(
                      mainAxisSize: MainAxisSize.min,
                      children: <Widget>[
                        GestureDetector(
                          onTap: controller.toggleListening,
                          child: Row(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: <Widget>[
                              _buildMiniWaveBars(scale, mirror: true),
                              SizedBox(width: 3 * scale),
                              Icon(
                                controller.isListening
                                    ? Icons.mic_rounded
                                    : Icons.mic_none_rounded,
                                color: _tealAccent,
                                size: 12.5 * scale,
                              ),
                              SizedBox(width: 3 * scale),
                              _buildMiniWaveBars(scale, mirror: false),
                              SizedBox(width: 4 * scale),
                              Flexible(
                                child: Text(
                                  controller.isListening
                                      ? 'Đang lắng nghe...'
                                      : 'Nói "Tôi khó chịu"',
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    color: _tealAccent,
                                    fontSize: 9 * scale,
                                    fontWeight: FontWeight.w500,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                        SizedBox(height: 4 * scale),
                        _buildSosPill(scale),
                      ],
                    ),
                  ],
                ),
              ),
              if (controller.pendingViolationPrompt)
                _buildViolationPromptOverlay(scale),
            ],
          ),
        );
      },
    );
  }

  Widget _buildVitalTile({
    required double scale,
    required Widget leading,
    required String label,
    required String value,
    required String unit,
    required Color valueColor,
    required VoidCallback onTap,
  }) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: EdgeInsets.symmetric(
          horizontal: 11 * scale,
          vertical: 7 * scale,
        ),
        decoration: BoxDecoration(
          color: _cardBg,
          borderRadius: BorderRadius.circular(13 * scale),
        ),
        child: Row(
          children: <Widget>[
            leading,
            SizedBox(width: 6 * scale),
            Expanded(
              child: Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: Colors.white,
                  fontSize: 11.5 * scale,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
            Text(
              value,
              style: TextStyle(
                color: valueColor,
                fontSize: 18 * scale,
                fontWeight: FontWeight.w700,
                height: 1.0,
              ),
            ),
            if (unit.isNotEmpty)
              Text(
                unit,
                style: TextStyle(
                  color: Colors.white70,
                  fontSize: 9.5 * scale,
                  fontWeight: FontWeight.w500,
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildSpo2Icon(double scale) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.end,
      children: <Widget>[
        Icon(
          Icons.water_drop_outlined,
          color: _skySpo2,
          size: 14 * scale,
        ),
        Text(
          'O₂',
          style: TextStyle(
            color: _skySpo2,
            fontSize: 7.5 * scale,
            fontWeight: FontWeight.w700,
            height: 1.0,
          ),
        ),
      ],
    );
  }

  Widget _buildMiniWaveBars(double scale, {required bool mirror}) {
    final List<double> heights = <double>[5.5, 9.0];
    final List<double> ordered = mirror ? heights : heights.reversed.toList();
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: ordered.map((double h) {
        return Container(
          width: 2 * scale,
          height: h * scale,
          margin: EdgeInsets.symmetric(horizontal: 1 * scale),
          decoration: BoxDecoration(
            color: _tealAccent.withValues(alpha: 0.78),
            borderRadius: BorderRadius.circular(99),
          ),
        );
      }).toList(),
    );
  }

  Widget _buildSosPill(double scale) {
    return GestureDetector(
      onTap: onTriggerSos,
      child: Container(
        padding: EdgeInsets.symmetric(
          horizontal: 12 * scale,
          vertical: 4.5 * scale,
        ),
        decoration: BoxDecoration(
          color: _sosRed,
          borderRadius: BorderRadius.circular(99),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: <Widget>[
            Icon(
              Icons.error_rounded,
              color: Colors.white,
              size: 11.5 * scale,
            ),
            SizedBox(width: 4 * scale),
            Text(
              'Báo khó chịu',
              style: TextStyle(
                color: Colors.white,
                fontSize: 9.5 * scale,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildViolationPromptOverlay(double scale) {
    return Container(
      color: _watchBg.withValues(alpha: 0.94),
      padding: EdgeInsets.symmetric(
        horizontal: 20 * scale,
        vertical: 18 * scale,
      ),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: <Widget>[
          Icon(
            Icons.notifications_active_rounded,
            color: _pinkHr,
            size: 20 * scale,
          ),
          SizedBox(height: 4 * scale),
          Text(
            'Cảnh báo vượt ngưỡng',
            textAlign: TextAlign.center,
            style: TextStyle(
              color: _pinkHr,
              fontSize: 12 * scale,
              fontWeight: FontWeight.w700,
            ),
          ),
          SizedBox(height: 3 * scale),
          Text(
            'Đã gửi cảnh báo · ${controller.heartRate} bpm · ${controller.spo2}%',
            textAlign: TextAlign.center,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(color: Colors.white70, fontSize: 9 * scale),
          ),
          SizedBox(height: 6 * scale),
          Text(
            'Bác có đang ổn không?',
            style: TextStyle(
              color: Colors.white,
              fontSize: 10.5 * scale,
              fontWeight: FontWeight.w600,
            ),
          ),
          SizedBox(height: 8 * scale),
          Wrap(
            alignment: WrapAlignment.center,
            spacing: 4 * scale,
            runSpacing: 4 * scale,
            children: <Widget>[
              _pillChip(
                scale: scale,
                label: 'Tôi ổn',
                color: const Color(0xFF005C55),
                onTap: controller.respondElderOk,
              ),
              _pillChip(
                scale: scale,
                label: 'Đo lại',
                color: _cardBg,
                onTap: () => unawaited(controller.remeasureAndSync()),
              ),
              _pillChip(
                scale: scale,
                label: 'Hỗ trợ',
                color: _sosRed,
                onTap: () {
                  controller.respondElderOk();
                  onTriggerSos();
                },
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _pillChip({
    required double scale,
    required String label,
    required Color color,
    VoidCallback? onTap,
  }) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: EdgeInsets.symmetric(
          horizontal: 8 * scale,
          vertical: 4.5 * scale,
        ),
        decoration: BoxDecoration(
          color: color,
          borderRadius: BorderRadius.circular(99),
          border: Border.all(color: Colors.white12),
        ),
        child: Text(
          label,
          style: TextStyle(
            color: Colors.white,
            fontSize: 9 * scale,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}

/// Mặt 2: Điều khiển Background Vital Sync, kiểm thử ngưỡng & lịch sử đo thực từ Backend.
class WatchVitalSyncFace extends StatelessWidget {
  const WatchVitalSyncFace({
    super.key,
    required this.controller,
    required this.diameter,
    required this.onRefreshWatch,
  });

  static const Color _watchBg = Color(0xFF111415);
  static const Color _cardBg = Color(0xFF1C2021);
  static const Color _tealAccent = Color(0xFF7AE5D3);
  static const Color _pinkHr = Color(0xFFFCA5A5);
  static const Color _sosRed = Color(0xFFC62828);

  final WatchVitalController controller;
  final double diameter;
  final VoidCallback onRefreshWatch;

  @override
  Widget build(BuildContext context) {
    final double scale = (diameter / 227.0).clamp(0.80, 1.15);
    final double safeInset = (diameter * 0.146).clamp(14.0, 30.0);

    return AnimatedBuilder(
      animation: controller,
      builder: (BuildContext context, _) {
        final List<WatchVitalEntry> recent =
            controller.history.take(5).toList();
        return Container(
          color: _watchBg,
          child: SingleChildScrollView(
            physics: const BouncingScrollPhysics(),
            padding: EdgeInsets.fromLTRB(
              safeInset,
              math.max(18.0, safeInset * 0.8),
              safeInset,
              safeInset,
            ),
            child: Column(
              children: <Widget>[
                Text(
                  controller.isConnected ? 'Đồng bộ Sinh tồn' : 'Mất kết nối',
                  style: TextStyle(
                    color: controller.isConnected ? _tealAccent : _pinkHr,
                    fontSize: 11 * scale,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                SizedBox(height: 2 * scale),
                Text(
                  '${controller.serialNumber} · Ngưỡng ${controller.minHeartRate}–${controller.maxHeartRate} / ≥${controller.minSpo2}%',
                  textAlign: TextAlign.center,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(color: Colors.white60, fontSize: 8 * scale),
                ),
                SizedBox(height: 4 * scale),
                Wrap(
                  alignment: WrapAlignment.center,
                  spacing: 4 * scale,
                  runSpacing: 2 * scale,
                  children: <Widget>[
                    _badge(
                      label: controller.isSimulatedData
                          ? 'Dữ liệu mô phỏng'
                          : 'Cảm biến thực',
                      color: const Color(0xFF1F2937),
                      textColor: _tealAccent,
                      scale: scale,
                    ),
                    _badge(
                      label: 'Pin ${controller.batteryPercent}%',
                      color: const Color(0xFF1F2937),
                      textColor: Colors.white70,
                      scale: scale,
                    ),
                    if (controller.pendingQueueCount > 0)
                      _badge(
                        label: 'Chờ gửi: ${controller.pendingQueueCount}',
                        color: const Color(0xFF78350F),
                        textColor: const Color(0xFFFDE68A),
                        scale: scale,
                      ),
                  ],
                ),
                SizedBox(height: 4 * scale),
                Text(
                  controller.statusMessage,
                  textAlign: TextAlign.center,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: controller.statusIsError ? _pinkHr : Colors.white70,
                    fontSize: 8.8 * scale,
                  ),
                ),
                SizedBox(height: 6 * scale),
                Wrap(
                  alignment: WrapAlignment.center,
                  spacing: 5 * scale,
                  runSpacing: 4 * scale,
                  children: <Widget>[
                    _chip(
                      scale: scale,
                      label: controller.isMeasuringSensor
                          ? 'Đang đo Watch 4...'
                          : 'Đo từ Watch 4',
                      color: const Color(0xFF0F766E),
                      onTap: (controller.isMeasuringSensor || controller.isSyncing)
                          ? null
                          : () => unawaited(controller.measureFromWatchSensor()),
                    ),
                    _chip(
                      scale: scale,
                      label: controller.isSyncing ? 'Đang gửi...' : 'Sync ngay',
                      color: const Color(0xFF005C55),
                      onTap: (controller.isSyncing || controller.isMeasuringSensor)
                          ? null
                          : () => unawaited(controller.syncNow()),
                    ),
                    _chip(
                      scale: scale,
                      label: controller.backgroundSyncEnabled
                          ? 'Dừng đo'
                          : 'Tự động',
                      color: controller.backgroundSyncEnabled
                          ? _sosRed
                          : const Color(0xFF283233),
                      onTap: controller.toggleBackgroundSync,
                    ),
                  ],
                ),
                SizedBox(height: 5 * scale),
                Wrap(
                  alignment: WrapAlignment.center,
                  spacing: 4 * scale,
                  runSpacing: 4 * scale,
                  children: <Widget>[
                    _chip(
                      scale: scale,
                      label: '76/98%',
                      color: _cardBg,
                      onTap: () =>
                          controller.applyPreset(nextHr: 76, nextSpo2: 98),
                    ),
                    _chip(
                      scale: scale,
                      label: '128/91%',
                      color: const Color(0xFF4C1D24),
                      onTap: () =>
                          controller.applyPreset(nextHr: 128, nextSpo2: 91),
                    ),
                    _chip(
                      scale: scale,
                      label: '45/96%',
                      color: const Color(0xFF4C1D24),
                      onTap: () =>
                          controller.applyPreset(nextHr: 45, nextSpo2: 96),
                    ),
                    _chip(
                      scale: scale,
                      label: '350 bpm',
                      color: _cardBg,
                      onTap: () =>
                          controller.applyPreset(nextHr: 350, nextSpo2: 105),
                    ),
                  ],
                ),
                SizedBox(height: 5 * scale),
                Wrap(
                  alignment: WrapAlignment.center,
                  spacing: 5 * scale,
                  runSpacing: 4 * scale,
                  children: <Widget>[
                    _chip(
                      scale: scale,
                      label: controller.isConnected
                          ? 'Ngắt mạng'
                          : 'Kết nối lại',
                      color: _cardBg,
                      onTap: controller.toggleConnection,
                    ),
                    _chip(
                      scale: scale,
                      label: controller.isLoading ? 'Đang tải...' : 'Tải ngưỡng',
                      color: const Color(0xFF0369A1),
                      onTap: controller.isLoading ? null : onRefreshWatch,
                    ),
                  ],
                ),
                if (recent.isNotEmpty) ...<Widget>[
                  SizedBox(height: 8 * scale),
                  Align(
                    alignment: Alignment.centerLeft,
                    child: Text(
                      'Lịch sử gần nhất (${controller.history.length})',
                      style: TextStyle(
                        color: Colors.white60,
                        fontSize: 8.5 * scale,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                  SizedBox(height: 4 * scale),
                  ...recent.map((WatchVitalEntry item) {
                    final String hh =
                        item.measuredAt.hour.toString().padLeft(2, '0');
                    final String mm =
                        item.measuredAt.minute.toString().padLeft(2, '0');
                    return Container(
                      margin: EdgeInsets.only(bottom: 3 * scale),
                      padding: EdgeInsets.symmetric(
                        horizontal: 8 * scale,
                        vertical: 4 * scale,
                      ),
                      decoration: BoxDecoration(
                        color: _cardBg,
                        borderRadius: BorderRadius.circular(8),
                      ),
                      child: Row(
                        children: <Widget>[
                          Text(
                            '$hh:$mm',
                            style: TextStyle(
                              color: Colors.white54,
                              fontSize: 8 * scale,
                            ),
                          ),
                          SizedBox(width: 5 * scale),
                          Expanded(
                            child: Text(
                              '${item.heartRate} bpm · ${item.spo2}%',
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: item.isViolated ? _pinkHr : Colors.white,
                                fontSize: 8.8 * scale,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ),
                          _badge(
                            label: item.isViolated ? 'Vượt' : 'Ổn',
                            color: item.isViolated
                                ? const Color(0xFF7F1D1D)
                                : const Color(0xFF064E3B),
                            textColor: Colors.white,
                            scale: scale,
                          ),
                        ],
                      ),
                    );
                  }),
                ],
                SizedBox(height: 5 * scale),
                Text(
                  'Dữ liệu mô phỏng · Không thay thế chẩn đoán y tế',
                  textAlign: TextAlign.center,
                  style: TextStyle(color: Colors.white38, fontSize: 7.5 * scale),
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _badge({
    required String label,
    required Color color,
    required Color textColor,
    required double scale,
  }) {
    return Container(
      padding: EdgeInsets.symmetric(horizontal: 6 * scale, vertical: 2 * scale),
      decoration: BoxDecoration(
        color: color,
        borderRadius: BorderRadius.circular(99),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: textColor,
          fontSize: 7.8 * scale,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }

  Widget _chip({
    required double scale,
    required String label,
    required Color color,
    VoidCallback? onTap,
  }) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: EdgeInsets.symmetric(
          horizontal: 8 * scale,
          vertical: 4.5 * scale,
        ),
        decoration: BoxDecoration(
          color: color,
          borderRadius: BorderRadius.circular(99),
          border: Border.all(color: Colors.white12),
        ),
        child: Text(
          label,
          style: TextStyle(
            color: Colors.white,
            fontSize: 8.8 * scale,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}
