import 'dart:async';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/emergency/emergency_service.dart';

/// Màn hình Camera & Sự cố chuẩn Figma gốc (79:2710) + kết nối API thật (UC-10).
class CameraScreen extends StatefulWidget {
  const CameraScreen({
    super.key,
    this.elderId,
    this.elderName = 'Bà Nguyễn Thị Lan',
    this.isSoloElder = false,
  });

  final String? elderId;
  final String elderName;
  final bool isSoloElder;

  @override
  State<CameraScreen> createState() => _CameraScreenState();
}

class _CameraScreenState extends State<CameraScreen> {
  int _scenarioIndex = 0; // 0: Bình thường, 1: Nghi đột quỵ, 2: SOS Không phản hồi
  bool _loadingLive = false;
  List<Map<String, dynamic>> _liveCameras = <Map<String, dynamic>>[];
  int _selectedCameraIndex = 0;
  HttpClient? _frameClient;
  Timer? _cameraListTimer;
  Uint8List? _liveFrameBytes;
  String? _streamHint;
  String? _openAlertDesc;
  String? _openAlertStatus;
  final ValueNotifier<Uint8List?> _liveFrameNotifier =
      ValueNotifier<Uint8List?>(null);
  bool _streamLoopActive = false;
  int _streamEpoch = 0;

  Map<String, dynamic>? get _activeCamera =>
      _liveCameras.isNotEmpty && _selectedCameraIndex < _liveCameras.length
          ? _liveCameras[_selectedCameraIndex]
          : null;

  String? get _liveSerial => _activeCamera?['serialNumber'] as String?;
  String? get _liveRoom => _activeCamera?['roomName'] as String?;
  String get _liveStatus => (_activeCamera?['status'] as String?) ?? 'ONLINE';
  bool get _sendToMobileEnabled =>
      (_activeCamera?['sendToMobileEnabled'] as bool?) ?? true;

  @override
  void initState() {
    super.initState();
    if (ApiClient.instance.isAuthenticated) {
      _frameClient = HttpClient()
        ..connectionTimeout = const Duration(seconds: 4)
        ..idleTimeout = const Duration(seconds: 5);
      _streamLoopActive = true;
      _loadLiveCameraData();
      _cameraListTimer = Timer.periodic(
        const Duration(seconds: 5),
        (_) => _loadLiveCameraData(silent: true),
      );
      _runLiveFrameLoop();
    }
  }

  @override
  void dispose() {
    _streamLoopActive = false;
    _cameraListTimer?.cancel();
    _frameClient?.close(force: true);
    _liveFrameNotifier.dispose();
    SystemChrome.setPreferredOrientations(const <DeviceOrientation>[]);
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }

  Future<void> _loadLiveCameraData({bool silent = false}) async {
    if (!silent && mounted) {
      setState(() => _loadingLive = true);
    }
    try {
      String? targetElderId = widget.elderId ?? ApiClient.instance.currentElderId;
      if (targetElderId == null || targetElderId.isEmpty) {
        final List<ElderSummary> elders = await EmergencyService().fetchMyElders();
        if (elders.isNotEmpty) {
          targetElderId = elders.first.id;
        }
      }
      if (targetElderId == null || targetElderId.isEmpty) return;

      final Map<String, dynamic> camRes = await ApiClient.instance
          .get('/cameras?elderId=$targetElderId&page=0&size=20');
      final List<Map<String, dynamic>> camItems =
          _extractList(camRes).whereType<Map<String, dynamic>>().toList();

      String? alertDesc;
      String? alertStatus;
      try {
        final Map<String, dynamic> alertRes = await ApiClient.instance.get(
          '/emergency-alerts?elderId=$targetElderId&triggerSource=CAMERA_STROKE&page=0&size=5',
        );
        final List<Map<String, dynamic>> openAlerts = _extractList(alertRes)
            .whereType<Map<String, dynamic>>()
            .where((a) =>
                a['triggerSource'] == 'CAMERA_STROKE' &&
                (a['alertStatus'] == 'NEW' ||
                    a['alertStatus'] == 'PROCESSING') &&
                (a['latestActionTaken'] == 'DISPATCH_AMBULANCE' ||
                    a['latestActionTaken'] == 'FIRST_AID_GUIDE'))
            .toList();
        if (openAlerts.isNotEmpty) {
          alertDesc = (openAlerts.first['description'] as String?) ??
              'Staff trực camera vừa phát hiện dấu hiệu bất thường.';
          alertStatus = openAlerts.first['alertStatus'] as String?;
        }
      } catch (_) {
        // Bỏ qua nếu chưa có quyền đọc cảnh báo hoặc tạm mất mạng
      }

      if (!mounted) return;
      setState(() {
        _liveCameras = camItems;
        _openAlertDesc = alertDesc;
        _openAlertStatus = alertStatus;
        if (_selectedCameraIndex >= _liveCameras.length) {
          _selectedCameraIndex = 0;
        }
        if (camItems.isEmpty) {
          _streamHint = 'Tài khoản này chưa được gán Camera';
        }
      });
    } catch (e) {
      if (!silent && mounted) {
        setState(() => _streamHint = 'Không tải được danh sách cam ($e)');
      }
    } finally {
      if (!silent && mounted) setState(() => _loadingLive = false);
    }
  }

  Future<void> _runLiveFrameLoop() async {
    while (_streamLoopActive && mounted) {
      final String? serial = _liveSerial;
      final String? token = ApiClient.instance.authToken;
      if (!ApiClient.instance.isAuthenticated ||
          token == null ||
          token.isEmpty ||
          serial == null ||
          serial.isEmpty ||
          _liveStatus != 'ONLINE' ||
          !_sendToMobileEnabled) {
        if (_liveFrameBytes != null && mounted) {
          _liveFrameNotifier.value = null;
          setState(() {
            _liveFrameBytes = null;
          });
        }
        await Future<void>.delayed(const Duration(milliseconds: 300));
        continue;
      }

      final int activeEpoch = _streamEpoch;
      final HttpClient client = HttpClient()
        ..connectionTimeout = const Duration(seconds: 4);
      try {
        final Uri uri = Uri.parse(
          '${ApiClient.instance.baseUrl}/camera-streams/${Uri.encodeComponent(serial)}/mjpeg',
        );
        final HttpClientRequest req = await client.getUrl(uri);
        req.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
        final HttpClientResponse res =
            await req.close().timeout(const Duration(seconds: 5));

        if (res.statusCode == 200) {
          final List<int> buffer = <int>[];
          int soiIndex = -1;
          await for (final List<int> chunk in res) {
            if (!_streamLoopActive ||
                !mounted ||
                _streamEpoch != activeEpoch ||
                _liveSerial != serial) {
              break;
            }
            buffer.addAll(chunk);
            Uint8List? latestJpeg;
            while (true) {
              if (soiIndex < 0) {
                soiIndex = _findJpegMarker(buffer, 0xD8, 0);
                if (soiIndex < 0) {
                  if (buffer.length > 64) {
                    buffer.removeRange(0, buffer.length - 2);
                  }
                  break;
                }
                if (soiIndex > 0) {
                  buffer.removeRange(0, soiIndex);
                  soiIndex = 0;
                }
              }
              final int eoiIndex = _findJpegMarker(buffer, 0xD9, 2);
              if (eoiIndex < 0) {
                if (buffer.length > 400000) {
                  buffer.clear();
                  soiIndex = -1;
                }
                break;
              }
              latestJpeg = Uint8List.fromList(
                buffer.sublist(0, eoiIndex + 2),
              );
              buffer.removeRange(0, eoiIndex + 2);
              soiIndex = -1;
            }
            if (latestJpeg != null &&
                latestJpeg.isNotEmpty &&
                mounted &&
                _streamEpoch == activeEpoch) {
              _liveFrameNotifier.value = latestJpeg;
              if (_liveFrameBytes == null || _streamHint != null) {
                setState(() {
                  _liveFrameBytes = latestJpeg;
                  _streamHint = null;
                });
              } else {
                _liveFrameBytes = latestJpeg;
              }
            }
          }
        } else {
          await res.drain<void>();
          if (mounted && _liveFrameBytes == null) {
            setState(() => _streamHint = 'Lỗi luồng cam HTTP ${res.statusCode}');
          }
          await Future<void>.delayed(const Duration(milliseconds: 400));
        }
      } catch (e) {
        if (mounted && _liveFrameBytes == null) {
          setState(() => _streamHint = 'Mất kết nối tới máy chủ ($e)');
        }
        await Future<void>.delayed(const Duration(milliseconds: 400));
      } finally {
        client.close(force: true);
      }
    }
  }

  static int _findJpegMarker(List<int> bytes, int secondByte, int start) {
    final int limit = bytes.length - 1;
    for (int i = start; i < limit; i++) {
      if (bytes[i] == 0xFF && bytes[i + 1] == secondByte) {
        return i;
      }
    }
    return -1;
  }

  List<dynamic> _extractList(Map<String, dynamic> res) {
    if (res['items'] is List<dynamic>) return res['items'] as List<dynamic>;
    if (res['data'] is Map<String, dynamic>) {
      final Map<String, dynamic> inner = res['data'] as Map<String, dynamic>;
      if (inner['items'] is List<dynamic>) return inner['items'] as List<dynamic>;
    }
    return const <dynamic>[];
  }

  Future<void> _openFullscreenZoom() async {
    await SystemChrome.setPreferredOrientations(const <DeviceOrientation>[
      DeviceOrientation.landscapeLeft,
      DeviceOrientation.landscapeRight,
    ]);
    await SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
    if (!mounted) return;
    try {
      await showDialog<void>(
        context: context,
        barrierColor: Colors.black,
        builder: (BuildContext ctx) {
          return Dialog.fullscreen(
            backgroundColor: Colors.black,
            child: SafeArea(
              child: Stack(
                children: [
                  Positioned.fill(
                    child: InteractiveViewer(
                      minScale: 1.0,
                      maxScale: 4.0,
                      child: Center(
                        child: ValueListenableBuilder<Uint8List?>(
                          valueListenable: _liveFrameNotifier,
                          builder: (_, Uint8List? bytes, __) {
                            if (bytes != null &&
                                _liveStatus == 'ONLINE' &&
                                _sendToMobileEnabled) {
                              return Image.memory(
                                bytes,
                                width: double.infinity,
                                height: double.infinity,
                                fit: BoxFit.contain,
                                gaplessPlayback: true,
                              );
                            }
                        return const Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              Icons.videocam_rounded,
                              size: 64,
                              color: Color(0x66FFFFFF),
                            ),
                            SizedBox(height: 12),
                            Text(
                              'Đang chờ tín hiệu Camera...',
                              style: TextStyle(color: Colors.white70),
                            ),
                          ],
                        );
                      },
                    ),
                  ),
                ),
                ),
                Positioned(
                  top: 12,
                  left: 16,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 6,
                    ),
                    decoration: BoxDecoration(
                      color: const Color(0x88000000),
                      borderRadius: BorderRadius.circular(99),
                    ),
                    child: Text(
                      '${_liveRoom ?? "Phòng khách"}${_liveSerial != null ? " ($_liveSerial)" : ""}',
                      style: const TextStyle(
                        color: Colors.white,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ),
                Positioned(
                  top: 8,
                  right: 12,
                  child: IconButton(
                    onPressed: () => Navigator.of(ctx).pop(),
                    icon: const Icon(
                      Icons.fullscreen_exit_rounded,
                      color: Colors.white,
                      size: 30,
                    ),
                    style: IconButton.styleFrom(
                      backgroundColor: const Color(0x88000000),
                    ),
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
    } finally {
      await SystemChrome.setPreferredOrientations(const <DeviceOrientation>[
        DeviceOrientation.portraitUp,
      ]);
      await SystemChrome.setPreferredOrientations(const <DeviceOrientation>[]);
      await SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    }
  }

  Future<void> _openRecordingsSheet() async {
    final String? serial = _liveSerial;
    final String? token = ApiClient.instance.authToken;
    if (serial == null || serial.isEmpty || token == null || token.isEmpty) {
      _showActionFeedback('Chưa có Camera để xem lại video.');
      return;
    }
    final DateTime now = DateTime.now();
    final DateTime today = DateTime(now.year, now.month, now.day);
    String two(int v) => v.toString().padLeft(2, '0');
    final String dateKey = '${today.year}-${two(today.month)}-${two(today.day)}';
    List<Map<String, dynamic>> items = <Map<String, dynamic>>[];
    try {
      final Map<String, dynamic> res = await ApiClient.instance.get(
        '/camera-streams/${Uri.encodeComponent(serial)}/recordings?date=$dateKey&limit=500',
      );
      final dynamic raw = res['data'] ?? res;
      if (raw is List<dynamic>) {
        items = raw.whereType<Map<String, dynamic>>().toList();
      }
    } catch (e) {
      _showActionFeedback('Không tải được video ($e)');
      return;
    }
    if (!mounted) return;
    items.sort((Map<String, dynamic> a, Map<String, dynamic> b) {
      final DateTime ta =
          DateTime.tryParse((a['recordedAt'] ?? '').toString()) ??
              DateTime.fromMillisecondsSinceEpoch(0);
      final DateTime tb =
          DateTime.tryParse((b['recordedAt'] ?? '').toString()) ??
              DateTime.fromMillisecondsSinceEpoch(0);
      return ta.compareTo(tb);
    });
    await showDialog<void>(
      context: context,
      barrierColor: Colors.black87,
      builder: (_) => _RecordedVideoPlayerDialog(
        title: '${_liveRoom ?? "Phòng khách"} ($serial)',
        baseUrl: ApiClient.instance.baseUrl,
        serial: serial,
        token: token,
        initialDate: today,
        clips: items,
      ),
    );
  }

  String _formatRecTime(String iso) {
    final DateTime? parsed = DateTime.tryParse(iso)?.toLocal();
    if (parsed == null) return iso;
    String two(int v) => v.toString().padLeft(2, '0');
    return '${two(parsed.hour)}:${two(parsed.minute)}:${two(parsed.second)} · ${two(parsed.day)}/${two(parsed.month)}';
  }

  void _showActionFeedback(String text) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text(text),
          behavior: SnackBarBehavior.floating,
        ),
      );
  }

  @override
  Widget build(BuildContext context) {
    final bool isNormal = _scenarioIndex == 0;
    final bool isStrokeWarning = _scenarioIndex == 1;

    final String bannerTitle = isNormal
        ? 'An toàn · Không có bất thường'
        : isStrokeWarning
            ? 'Cảnh báo · Nghi ngờ choáng / đột quỵ'
            : 'KHẨN CẤP · SOS Không phản hồi';
    final String bannerDesc = isNormal
        ? 'Camera AI đang theo dõi dấu hiệu té ngã và đột quỵ 24/7.'
        : isStrokeWarning
            ? 'Camera AI phát hiện dáng đi loạng choạng bất thường tại phòng khách.'
            : 'Nằm bất động quá 25 giây, Đồng hồ AI hỏi thăm chưa có tiếng trả lời!';
    final Color bannerColor = isNormal
        ? const Color(0xFF15803D)
        : isStrokeWarning
            ? const Color(0xFFD97706)
            : const Color(0xFFC82323);
    final Color bannerBg = isNormal
        ? const Color(0xFFDCFCE7)
        : isStrokeWarning
            ? const Color(0xFFFFEDE3)
            : const Color(0xFFFEE2E2);

    final List<String> steps = isNormal
        ? const <String>[
            '1. Camera AI: Đang giám sát tư thế & chuyển động.',
            '2. Đồng hồ AI: Sẵn sàng phát giọng nói hỏi thăm.',
            '3. Staff trực camera: Tiếp nhận khi không có phản hồi.',
          ]
        : isStrokeWarning
            ? <String>[
                '1. Camera AI: Phát hiện dáng đứng bất thường (89%).',
                widget.isSoloElder
                    ? '2. Đồng hồ AI: Đang phát giọng nói hỏi thăm sức khỏe của bạn.'
                    : '2. Đồng hồ AI: Đang phát giọng nói hỏi thăm Bác.',
                '3. Staff trực camera: Đang mở luồng trực tiếp để theo dõi.',
              ]
            : const <String>[
                '1. Camera AI: Xác nhận ngã nằm bất động tại phòng khách.',
                '2. Đồng hồ AI: Hỏi thăm 2 lần không nhận được phản hồi.',
                '3. Staff trực camera: Đã nhận SOS đỏ & gọi SĐT khẩn cấp!',
              ];

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        child: Column(
          children: [
            Container(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
              decoration: const BoxDecoration(
                color: AppColors.card,
                border: Border(
                  bottom: BorderSide(color: Color(0x66BDC9C6)),
                ),
              ),
              child: Row(
                children: [
                  InkWell(
                    onTap: () => Navigator.of(context).maybePop(),
                    customBorder: const CircleBorder(),
                    child: Container(
                      width: 42,
                      height: 42,
                      decoration: const BoxDecoration(
                        color: Color(0xFFF1F4F3),
                        shape: BoxShape.circle,
                      ),
                      child: const Icon(
                        Icons.arrow_back_rounded,
                        size: 20,
                        color: AppColors.textPrimary,
                      ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          widget.isSoloElder
                              ? 'Camera tại nhà'
                              : 'Camera trực tiếp',
                          style: const TextStyle(
                            fontSize: 20,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          widget.elderName,
                          style: const TextStyle(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w500,
                            color: AppColors.textSecondary,
                          ),
                        ),
                      ],
                    ),
                  ),
                  IconButton(
                    onPressed: _loadingLive ? null : _loadLiveCameraData,
                    tooltip: 'Tải lại danh sách camera',
                    icon: const Icon(
                      Icons.refresh_rounded,
                      size: 21,
                      color: AppColors.textPrimary,
                    ),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    decoration: BoxDecoration(
                      color: const Color(0xFFDCFCE7),
                      borderRadius: BorderRadius.circular(99),
                    ),
                    child: const Text(
                      'Đang bật',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: Color(0xFF15803D),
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
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        if (_liveCameras.length > 1) ...[
                          SingleChildScrollView(
                            scrollDirection: Axis.horizontal,
                            child: Row(
                              children: List<Widget>.generate(
                                _liveCameras.length,
                                (int index) {
                                  final Map<String, dynamic> cam =
                                      _liveCameras[index];
                                  final String room =
                                      (cam['roomName'] as String?) ?? '';
                                  final String serial =
                                      (cam['serialNumber'] as String?) ?? '';
                                  final String label = room.isNotEmpty &&
                                          serial.isNotEmpty
                                      ? '$room · $serial'
                                      : (room.isNotEmpty
                                          ? room
                                          : (serial.isNotEmpty
                                              ? serial
                                              : 'Camera ${index + 1}'));
                                  return Padding(
                                    padding: const EdgeInsets.only(right: 8),
                                    child: ChoiceChip(
                                      label: Text(label),
                                      selected: _selectedCameraIndex == index,
                                      onSelected: (bool selected) {
                                        if (!selected) return;
                                        setState(() {
                                          _selectedCameraIndex = index;
                                          _liveFrameBytes = null;
                                          _streamHint = null;
                                          _streamEpoch++;
                                        });
                                      },
                                    ),
                                  );
                                },
                              ),
                            ),
                          ),
                          const SizedBox(height: 12),
                        ],
                        // 1. Live Camera Feed Card
                        if (_openAlertDesc != null) ...[
                          Container(
                            padding: const EdgeInsets.all(14),
                            decoration: BoxDecoration(
                              color: const Color(0xFFFEE2E2),
                              borderRadius: BorderRadius.circular(16),
                              border: Border.all(
                                color: const Color(0xFFFCA5A5),
                              ),
                            ),
                            child: Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                const Icon(
                                  Icons.warning_amber_rounded,
                                  color: Color(0xFFC82323),
                                  size: 22,
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        _openAlertStatus == 'PROCESSING'
                                            ? 'Staff đang xử lý cảnh báo Camera'
                                            : 'Cảnh báo khẩn cấp từ Camera',
                                        style: const TextStyle(
                                          fontSize: 14,
                                          fontWeight: FontWeight.w700,
                                          color: Color(0xFF991B1B),
                                        ),
                                      ),
                                      const SizedBox(height: 3),
                                      Text(
                                        _openAlertDesc!,
                                        style: const TextStyle(
                                          fontSize: 13,
                                          color: Color(0xFF7F1D1D),
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(height: 12),
                        ],
                        Container(
                          clipBehavior: Clip.antiAlias,
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: Column(
                            children: [
                              Container(
                                height: 220,
                                width: double.infinity,
                                decoration: const BoxDecoration(
                                  gradient: LinearGradient(
                                    begin: Alignment.topCenter,
                                    end: Alignment.bottomCenter,
                                    colors: [
                                      Color(0xFF2D3333),
                                      Color(0xFF1E2222),
                                    ],
                                  ),
                                ),
                                child: Stack(
                                  children: [
                                    Positioned.fill(
                                      child: GestureDetector(
                                        onTap: _openFullscreenZoom,
                                        child: ValueListenableBuilder<Uint8List?>(
                                          valueListenable: _liveFrameNotifier,
                                          builder: (_, Uint8List? bytes, __) {
                                            if (bytes != null &&
                                                _liveStatus == 'ONLINE' &&
                                                _sendToMobileEnabled) {
                                              return Image.memory(
                                                bytes,
                                                fit: BoxFit.cover,
                                                gaplessPlayback: true,
                                              );
                                            }
                                            return Column(
                                              mainAxisAlignment:
                                                  MainAxisAlignment.center,
                                              children: [
                                                const Icon(
                                                  Icons.videocam_rounded,
                                                  size: 48,
                                                  color: Color(0x44FFFFFF),
                                                ),
                                                if (_streamHint != null) ...[
                                                  const SizedBox(height: 8),
                                                  Padding(
                                                    padding: const EdgeInsets
                                                        .symmetric(
                                                      horizontal: 16,
                                                    ),
                                                    child: Text(
                                                      _streamHint!,
                                                      textAlign:
                                                          TextAlign.center,
                                                      style: const TextStyle(
                                                        fontSize: 12,
                                                        color:
                                                            Color(0xCCFFFFFF),
                                                      ),
                                                    ),
                                                  ),
                                                ],
                                              ],
                                            );
                                          },
                                        ),
                                      ),
                                    ),
                                    Positioned(
                                      top: 10,
                                      right: 10,
                                      child: InkWell(
                                        onTap: _openFullscreenZoom,
                                        borderRadius: BorderRadius.circular(10),
                                        child: Container(
                                          padding: const EdgeInsets.all(6),
                                          decoration: BoxDecoration(
                                            color: const Color(0x88000000),
                                            borderRadius:
                                                BorderRadius.circular(10),
                                          ),
                                          child: const Icon(
                                            Icons.fullscreen_rounded,
                                            size: 20,
                                            color: Colors.white,
                                          ),
                                        ),
                                      ),
                                    ),
                                    Positioned(
                                      left: 12,
                                      right: 12,
                                      bottom: 10,
                                      child: Row(
                                        mainAxisAlignment:
                                            MainAxisAlignment.spaceBetween,
                                        children: [
                                          Expanded(
                                            child: Row(
                                              children: [
                                                Container(
                                                  width: 9,
                                                  height: 9,
                                                  decoration:
                                                      const BoxDecoration(
                                                    color: Color(0xFFEF4444),
                                                    shape: BoxShape.circle,
                                                  ),
                                                ),
                                                const SizedBox(width: 6),
                                                Flexible(
                                                  child: Text(
                                                    '${_liveRoom ?? "Phòng khách"}${_liveSerial != null ? " ($_liveSerial)" : ""} · ${_liveStatus == "MAINTENANCE" ? "Đang bảo trì" : !_sendToMobileEnabled ? "Tắt luồng App" : _loadingLive ? "Đang tải..." : "Trực tiếp"}',
                                                    overflow:
                                                        TextOverflow.ellipsis,
                                                    style: const TextStyle(
                                                      fontSize: 12.5,
                                                      fontWeight:
                                                          FontWeight.w600,
                                                      color: Colors.white,
                                                    ),
                                                  ),
                                                ),
                                              ],
                                            ),
                                          ),
                                          const SizedBox(width: 8),
                                          const Text(
                                            '19:02 · 02/12',
                                            style: TextStyle(
                                              fontSize: 12,
                                              fontWeight: FontWeight.w500,
                                              color: Color(0xCCFFFFFF),
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 16),

                        // Xem lại video tự động ghi hình (30 ngày)
                        Container(
                          padding: const EdgeInsets.all(14),
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(18),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: SizedBox(
                            height: 48,
                            child: OutlinedButton.icon(
                              onPressed: _openRecordingsSheet,
                              icon: const Icon(
                                Icons.history_rounded,
                                size: 20,
                              ),
                              label: const Text('Xem lại'),
                              style: OutlinedButton.styleFrom(
                                foregroundColor: AppColors.primary,
                                side: const BorderSide(color: AppColors.primary),
                                shape: RoundedRectangleBorder(
                                  borderRadius: BorderRadius.circular(14),
                                ),
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(height: 16),

                        // 2. Emergency Actions Card
                        Container(
                          padding: const EdgeInsets.all(17),
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              const Text(
                                'Liên hệ & Xử lý khẩn cấp',
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                              const SizedBox(height: 14),
                              _EmergencyActionBtn(
                                bgColor: AppColors.primary,
                                fgColor: Colors.white,
                                icon: Icons.volume_up_rounded,
                                label: 'Nói chuyện qua Camera',
                                trailingText: 'Phòng khách',
                                trailingBg: const Color(0x26FFFFFF),
                                onTap: () => _showActionFeedback(
                                  'Đang mở đàm thoại 2 chiều qua Camera Phòng khách...',
                                ),
                              ),
                              const SizedBox(height: 10),
                              _EmergencyActionBtn(
                                bgColor: AppColors.mintBadge,
                                fgColor: AppColors.primary,
                                icon: Icons.support_agent_rounded,
                                label: 'Gọi Staff trực camera',
                                trailingText: 'Trực 24/7',
                                onTap: () => _showActionFeedback(
                                  'Đang kết nối tới trạm Staff trực camera 24/7...',
                                ),
                              ),
                              const SizedBox(height: 10),
                              _EmergencyActionBtn(
                                bgColor: const Color(0xFFC82323),
                                fgColor: Colors.white,
                                icon: Icons.emergency_rounded,
                                label: 'Gọi cấp cứu 115',
                                trailingText: 'Khẩn cấp',
                                trailingBg: const Color(0x26FFFFFF),
                                onTap: () => _showActionFeedback(
                                  'Đang quay số khẩn cấp 115...',
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _RecordedVideoPlayerDialog extends StatefulWidget {
  const _RecordedVideoPlayerDialog({
    required this.title,
    required this.baseUrl,
    required this.serial,
    required this.token,
    required this.initialDate,
    required this.clips,
  });

  final String title;
  final String baseUrl;
  final String serial;
  final String token;
  final DateTime initialDate;
  final List<Map<String, dynamic>> clips;

  @override
  State<_RecordedVideoPlayerDialog> createState() =>
      _RecordedVideoPlayerDialogState();
}

class _RecordedVideoPlayerDialogState
    extends State<_RecordedVideoPlayerDialog> {
  VideoPlayerController? _controller;
  File? _tempFile;
  bool _loading = true;
  String? _error;
  int _activeIndex = 0;
  double _currentDaySec = 0;
  bool _advancing = false;
  bool _noDataGap = false;
  DateTime _selectedDate = DateTime.now();
  List<Map<String, dynamic>> _clips = <Map<String, dynamic>>[];
  List<double> _dayStarts = <double>[];
  List<double> _dayEnds = <double>[];
  List<double> _clipDurations = <double>[];

  @override
  void initState() {
    super.initState();
    _selectedDate = widget.initialDate;
    _applyClips(widget.clips);
  }

  void _applyClips(List<Map<String, dynamic>> rawClips) {
    final DateTime dayStart =
        DateTime(_selectedDate.year, _selectedDate.month, _selectedDate.day);
    final DateTime dayEnd = dayStart.add(const Duration(days: 1));
    _clips = rawClips.where((Map<String, dynamic> c) {
      final DateTime? dt = DateTime.tryParse((c['recordedAt'] ?? '').toString())?.toLocal();
      if (dt == null) return false;
      return !dt.isBefore(dayStart) && dt.isBefore(dayEnd);
    }).toList()
      ..sort((Map<String, dynamic> a, Map<String, dynamic> b) {
        final DateTime ta =
            DateTime.tryParse((a['recordedAt'] ?? '').toString()) ??
                DateTime.fromMillisecondsSinceEpoch(0);
        final DateTime tb =
            DateTime.tryParse((b['recordedAt'] ?? '').toString()) ??
                DateTime.fromMillisecondsSinceEpoch(0);
        return ta.compareTo(tb);
      });
    _dayStarts = <double>[];
    _dayEnds = <double>[];
    _clipDurations = <double>[];
    for (final Map<String, dynamic> c in _clips) {
      final double dur =
          ((c['durationSeconds'] as num?)?.toDouble() ?? 15.0).clamp(1.0, 300.0);
      final DateTime end =
          (DateTime.tryParse((c['recordedAt'] ?? '').toString()) ?? dayStart)
              .toLocal();
      final DateTime start =
          end.subtract(Duration(milliseconds: (dur * 1000).round()));
      final double sSec =
          (start.difference(dayStart).inMilliseconds / 1000.0).clamp(0.0, 86399.0);
      final double eSec =
          (end.difference(dayStart).inMilliseconds / 1000.0).clamp(sSec + 1.0, 86400.0);
      _dayStarts.add(sSec);
      _dayEnds.add(eSec);
      _clipDurations.add(dur);
    }
    if (_clips.isNotEmpty) {
      _activeIndex = 0;
      _currentDaySec = _dayStarts.first;
      _noDataGap = false;
      unawaited(_loadClip(0));
    } else {
      _controller?.dispose();
      _controller = null;
      _loading = false;
      _error = null;
      _currentDaySec = 0;
      _noDataGap = true;
    }
  }

  Future<void> _pickDateAndReload() async {
    final DateTime now = DateTime.now();
    final DateTime today = DateTime(now.year, now.month, now.day);
    final DateTime? picked = await showDatePicker(
      context: context,
      initialDate: _selectedDate,
      firstDate: today.subtract(const Duration(days: 30)),
      lastDate: today,
    );
    if (picked == null || !mounted) return;
    setState(() {
      _selectedDate = picked;
      _loading = true;
      _error = null;
    });
    String two(int v) => v.toString().padLeft(2, '0');
    final String dateKey = '${picked.year}-${two(picked.month)}-${two(picked.day)}';
    try {
      final Map<String, dynamic> res = await ApiClient.instance.get(
        '/camera-streams/${Uri.encodeComponent(widget.serial)}/recordings?date=$dateKey&limit=500',
      );
      final dynamic raw = res['data'] ?? res;
      final List<Map<String, dynamic>> items = raw is List<dynamic>
          ? raw.whereType<Map<String, dynamic>>().toList()
          : <Map<String, dynamic>>[];
      if (!mounted) return;
      setState(() => _applyClips(items));
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = 'Không tải được video ($e)';
      });
    }
  }

  Future<void> _loadClip(int index, {double seekOffset = 0}) async {
    if (index < 0 || index >= _clips.length) return;
    _advancing = false;
    final VideoPlayerController? prevCtrl = _controller;
    _controller = null;
    if (mounted) {
      setState(() {
        _activeIndex = index;
        _loading = true;
        _error = null;
      });
    }
    await prevCtrl?.dispose();
    final File? prevFile = _tempFile;
    _tempFile = null;
    if (prevFile != null) {
      unawaited(prevFile.delete().catchError((_) => prevFile));
    }

    final String recId = (_clips[index]['id'] ?? '').toString();
    final String url =
        '${widget.baseUrl}/camera-streams/${Uri.encodeComponent(widget.serial)}/recordings/${Uri.encodeComponent(recId)}/video';
    final HttpClient client = HttpClient()
      ..connectionTimeout = const Duration(seconds: 8);
    try {
      final HttpClientRequest req = await client.getUrl(Uri.parse(url));
      req.headers.set(HttpHeaders.authorizationHeader, 'Bearer ${widget.token}');
      final HttpClientResponse res =
          await req.close().timeout(const Duration(seconds: 15));
      if (res.statusCode != 200) {
        await res.drain<void>();
        throw HttpException('HTTP ${res.statusCode}');
      }
      final BytesBuilder builder = BytesBuilder(copy: false);
      await for (final List<int> chunk in res) {
        builder.add(chunk);
      }
      final File temp = File(
        '${Directory.systemTemp.path}/carenest_rec_${DateTime.now().millisecondsSinceEpoch}.webm',
      );
      await temp.writeAsBytes(builder.takeBytes(), flush: true);
      if (!mounted) {
        unawaited(temp.delete().catchError((_) => temp));
        return;
      }
      _tempFile = temp;
      final VideoPlayerController ctrl = VideoPlayerController.file(temp);
      _controller = ctrl;
      await ctrl.initialize();
      if (seekOffset > 0 && seekOffset < ctrl.value.duration.inSeconds) {
        await ctrl.seekTo(Duration(milliseconds: (seekOffset * 1000).round()));
      }
      ctrl.addListener(() {
        if (!mounted || _controller != ctrl) return;
        final double pos = ctrl.value.position.inMilliseconds / 1000.0;
        final double dur = ctrl.value.duration.inMilliseconds / 1000.0;
        setState(() {
          _currentDaySec = (_dayStarts[index] + pos).clamp(0.0, 86400.0);
        });
        if (!_advancing &&
            ctrl.value.isInitialized &&
            !ctrl.value.isPlaying &&
            dur > 0 &&
            pos >= dur - 0.15 &&
            index + 1 < _clips.length) {
          _advancing = true;
          unawaited(_loadClip(index + 1));
        }
      });
      await ctrl.play();
      if (mounted) {
        setState(() => _loading = false);
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _loading = false;
          _error = 'Không phát được video ($e)';
        });
      }
    } finally {
      client.close(force: true);
    }
  }

  String _dayClockText(double sec) {
    final int total = sec.round().clamp(0, 86399);
    String two(int v) => v.toString().padLeft(2, '0');
    final int hh = total ~/ 3600;
    final int mm = (total % 3600) ~/ 60;
    final int ss = total % 60;
    return '${two(hh)}:${two(mm)}:${two(ss)} · ${two(_selectedDate.day)}/${two(_selectedDate.month)}';
  }

  String _fmtClock(String iso) {
    final DateTime? parsed = DateTime.tryParse(iso)?.toLocal();
    if (parsed == null) return iso;
    String two(int v) => v.toString().padLeft(2, '0');
    return '${two(parsed.hour)}:${two(parsed.minute)}:${two(parsed.second)} · ${two(parsed.day)}/${two(parsed.month)}';
  }

  @override
  void dispose() {
    _controller?.dispose();
    final File? f = _tempFile;
    if (f != null) {
      unawaited(f.delete().catchError((_) => f));
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    String two(int v) => v.toString().padLeft(2, '0');
    final String dateBadge = '${two(_selectedDate.day)}/${two(_selectedDate.month)}';
    final String liveClock = _dayClockText(_currentDaySec);
    final String startClock = (_clips.isNotEmpty && _dayStarts.isNotEmpty)
        ? _dayClockText(_dayStarts.first)
        : '00:00:00';
    final String endClock = _clips.isNotEmpty
        ? _fmtClock((_clips.last['recordedAt'] ?? '').toString())
        : '24:00:00';
    return Dialog(
      backgroundColor: const Color(0xFF0F172A),
      insetPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 24),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        widget.title,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 14.5,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        'Đang xem: $liveClock',
                        style: const TextStyle(
                          color: Color(0xFF94A3B8),
                          fontSize: 12,
                        ),
                      ),
                    ],
                  ),
                ),
                InkWell(
                  onTap: _pickDateAndReload,
                  borderRadius: BorderRadius.circular(10),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                    decoration: BoxDecoration(
                      color: const Color(0xFF1E293B),
                      borderRadius: BorderRadius.circular(10),
                      border: Border.all(color: const Color(0xFF334155)),
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.calendar_today_rounded, size: 14, color: Colors.white),
                        const SizedBox(width: 5),
                        Text(
                          dateBadge,
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 12,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
                IconButton(
                  onPressed: () => Navigator.of(context).pop(),
                  icon: const Icon(Icons.close_rounded, color: Colors.white),
                ),
              ],
            ),
            const SizedBox(height: 8),
            if (_error != null || _noDataGap || _clips.isEmpty)
              ClipRRect(
                borderRadius: BorderRadius.circular(14),
                child: AspectRatio(
                  aspectRatio: 16 / 9,
                  child: Container(
                    color: Colors.black,
                    alignment: Alignment.center,
                    child: const Text(
                      'Không có dữ liệu',
                      style: TextStyle(
                        color: Color(0xFFCBD5E1),
                        fontSize: 15,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ),
              )
            else if (_loading || _controller == null)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 48),
                child: Center(
                  child: CircularProgressIndicator(color: Colors.white),
                ),
              )
            else
              ClipRRect(
                borderRadius: BorderRadius.circular(14),
                child: AspectRatio(
                  aspectRatio: _controller!.value.aspectRatio > 0
                      ? _controller!.value.aspectRatio
                      : 16 / 9,
                  child: VideoPlayer(_controller!),
                ),
              ),
            const SizedBox(height: 10),
            SizedBox(
              height: 30,
              child: Stack(
                alignment: Alignment.center,
                children: [
                  Positioned.fill(
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
                      child: CustomPaint(
                        painter: _DayTimelinePainter(
                          clips: _clips,
                          dayStarts: _dayStarts,
                          dayEnds: _dayEnds,
                        ),
                      ),
                    ),
                  ),
                  SliderTheme(
                    data: SliderTheme.of(context).copyWith(
                      activeTrackColor: Colors.transparent,
                      inactiveTrackColor: Colors.transparent,
                      thumbColor: const Color(0xFFEF4444),
                      overlayColor: const Color(0x33EF4444),
                      trackHeight: 6,
                    ),
                    child: Slider(
                      min: 0,
                      max: 86400,
                      value: _currentDaySec.clamp(0.0, 86400.0),
                      onChanged: (double targetSec) {
                        setState(() => _currentDaySec = targetSec);
                      },
                      onChangeEnd: (double targetSec) async {
                        if (_clips.isEmpty) {
                          setState(() => _noDataGap = true);
                          return;
                        }
                        int targetIdx = -1;
                        for (int i = 0; i < _clips.length; i++) {
                          if (targetSec >= _dayStarts[i] && targetSec <= _dayEnds[i]) {
                            targetIdx = i;
                            break;
                          }
                        }
                        if (targetIdx == -1) {
                          await _controller?.pause();
                          if (mounted) {
                            setState(() {
                              _noDataGap = true;
                              _currentDaySec = targetSec;
                            });
                          }
                          return;
                        }
                        final double offsetInClip =
                            (targetSec - _dayStarts[targetIdx]).clamp(0.0, _clipDurations[targetIdx]);
                        setState(() {
                          _noDataGap = false;
                          _currentDaySec = _dayStarts[targetIdx] + offsetInClip;
                        });
                        if (targetIdx == _activeIndex && _controller != null) {
                          await _controller!.seekTo(
                            Duration(milliseconds: (offsetInClip * 1000).round()),
                          );
                          await _controller!.play();
                        } else {
                          await _loadClip(targetIdx, seekOffset: offsetInClip);
                        }
                      },
                    ),
                  ),
                ],
              ),
            ),
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 10),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Text('00h', style: TextStyle(color: Color(0xFF94A3B8), fontSize: 10)),
                  Text('04h', style: TextStyle(color: Color(0xFF94A3B8), fontSize: 10)),
                  Text('08h', style: TextStyle(color: Color(0xFF94A3B8), fontSize: 10)),
                  Text('12h', style: TextStyle(color: Color(0xFF94A3B8), fontSize: 10)),
                  Text('16h', style: TextStyle(color: Color(0xFF94A3B8), fontSize: 10)),
                  Text('20h', style: TextStyle(color: Color(0xFF94A3B8), fontSize: 10)),
                  Text('24h', style: TextStyle(color: Color(0xFF94A3B8), fontSize: 10)),
                ],
              ),
            ),
            const SizedBox(height: 6),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        liveClock,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 13,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        'Khoảng ghi: $startClock → $endClock',
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white70,
                          fontSize: 11.5,
                        ),
                      ),
                    ],
                  ),
                ),
                IconButton(
                  onPressed: _controller == null
                      ? null
                      : () {
                          setState(() {
                            if (_controller!.value.isPlaying) {
                              _controller!.pause();
                            } else {
                              _controller!.play();
                            }
                          });
                        },
                  icon: Icon(
                    (_controller?.value.isPlaying ?? false)
                        ? Icons.pause_circle_filled_rounded
                        : Icons.play_circle_fill_rounded,
                    color: Colors.white,
                    size: 38,
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _ScenarioTile extends StatelessWidget {
  const _ScenarioTile({
    required this.label,
    this.icon,
    this.badgeText,
    required this.activeColor,
    required this.activeBg,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final IconData? icon;
  final String? badgeText;
  final Color activeColor;
  final Color activeBg;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(14),
        child: Container(
          constraints: const BoxConstraints(minHeight: 84),
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 8),
          decoration: BoxDecoration(
            color: selected ? activeBg : const Color(0xFFF7FAF8),
            borderRadius: BorderRadius.circular(14),
            border: Border.all(
              color: selected ? activeColor : AppColors.cardBorder,
              width: selected ? 1.5 : 1,
            ),
          ),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              if (badgeText != null)
                Text(
                  badgeText!,
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                    color: activeColor,
                  ),
                )
              else
                Icon(icon, size: 21, color: activeColor),
              const SizedBox(height: 5),
              Text(
                label,
                textAlign: TextAlign.center,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  fontSize: 11.5,
                  fontWeight: FontWeight.w700,
                  color: selected ? activeColor : AppColors.textPrimary,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _EmergencyActionBtn extends StatelessWidget {
  const _EmergencyActionBtn({
    required this.bgColor,
    required this.fgColor,
    required this.icon,
    required this.label,
    required this.trailingText,
    this.trailingBg,
    required this.onTap,
  });

  final Color bgColor;
  final Color fgColor;
  final IconData icon;
  final String label;
  final String trailingText;
  final Color? trailingBg;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: bgColor,
      borderRadius: BorderRadius.circular(14),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(14),
        child: Container(
          height: 52,
          padding: const EdgeInsets.symmetric(horizontal: 14),
          child: Row(
            children: [
              Icon(icon, size: 20, color: fgColor),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  label,
                  style: TextStyle(
                    fontSize: 14.5,
                    fontWeight: FontWeight.w700,
                    color: fgColor,
                  ),
                ),
              ),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                decoration: BoxDecoration(
                  color: trailingBg ?? Colors.transparent,
                  borderRadius: BorderRadius.circular(99),
                ),
                child: Text(
                  trailingText,
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    color: fgColor,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _DayTimelinePainter extends CustomPainter {
  _DayTimelinePainter({
    required this.clips,
    required this.dayStarts,
    required this.dayEnds,
  });

  final List<Map<String, dynamic>> clips;
  final List<double> dayStarts;
  final List<double> dayEnds;

  @override
  void paint(Canvas canvas, Size size) {
    final RRect trackRect = RRect.fromRectAndRadius(
      Rect.fromLTWH(0, 0, size.width, size.height),
      const Radius.circular(99),
    );
    canvas.drawRRect(
      trackRect,
      Paint()..color = const Color(0xFF334155),
    );

    final int count = clips.length;
    for (int i = 0; i < count && i < dayStarts.length && i < dayEnds.length; i++) {
      final double startX = (dayStarts[i] / 86400.0) * size.width;
      final double rawW = ((dayEnds[i] - dayStarts[i]) / 86400.0) * size.width;
      final double width = rawW < 3.0 ? 3.0 : rawW;
      final bool isAlert = clips[i]['triggerType'] == 'ALERT';
      final Paint segPaint = Paint()
        ..color = isAlert ? const Color(0xFFEF4444) : const Color(0xFF14B8A6);
      canvas.drawRRect(
        RRect.fromRectAndRadius(
          Rect.fromLTWH(
            startX.clamp(0.0, size.width - width),
            0,
            width,
            size.height,
          ),
          const Radius.circular(4),
        ),
        segPaint,
      );
    }
  }

  @override
  bool shouldRepaint(covariant _DayTimelinePainter oldDelegate) =>
      oldDelegate.clips != clips ||
      oldDelegate.dayStarts != dayStarts ||
      oldDelegate.dayEnds != dayEnds;
}
