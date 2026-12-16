import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:video_player/video_player.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/camera/camera_stream_helper.dart';

Future<void> consumeLiveCameraStream({
  required String baseUrl,
  required String serial,
  required String token,
  required bool Function() shouldContinue,
  required void Function(Uint8List jpeg) onFrame,
  required void Function(String hint) onError,
}) async {
  try {
    final Uint8List bytes = await ApiClient.instance.getBytes(
      '/camera-streams/${Uri.encodeComponent(serial)}/frame',
    );
    if (bytes.isNotEmpty && shouldContinue()) {
      onFrame(bytes);
    }
    await Future<void>.delayed(const Duration(milliseconds: 250));
  } catch (e) {
    onError('Mất kết nối tới máy chủ ($e)');
    await Future<void>.delayed(const Duration(milliseconds: 500));
  }
}

Future<PreparedVideoSource> loadRecordedVideoSource({
  required String baseUrl,
  required String serial,
  required String recId,
  required String token,
}) async {
  final Uint8List bytes = await ApiClient.instance.getBytes(
    '/camera-streams/${Uri.encodeComponent(serial)}/recordings/${Uri.encodeComponent(recId)}/video',
  );
  final String dataUri = 'data:video/webm;base64,${base64Encode(bytes)}';
  final VideoPlayerController ctrl =
      VideoPlayerController.networkUrl(Uri.parse(dataUri));
  return PreparedVideoSource(
    controller: ctrl,
    cleanup: () async {},
  );
}
