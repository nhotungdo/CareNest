import 'dart:typed_data';

import 'package:video_player/video_player.dart';

import 'camera_stream_helper_io.dart'
    if (dart.library.js_interop) 'camera_stream_helper_web.dart' as platform;

class PreparedVideoSource {
  const PreparedVideoSource({
    required this.controller,
    required this.cleanup,
  });

  final VideoPlayerController controller;
  final Future<void> Function() cleanup;
}

Future<void> consumeLiveCameraStream({
  required String baseUrl,
  required String serial,
  required String token,
  required bool Function() shouldContinue,
  required void Function(Uint8List jpeg) onFrame,
  required void Function(String hint) onError,
}) =>
    platform.consumeLiveCameraStream(
      baseUrl: baseUrl,
      serial: serial,
      token: token,
      shouldContinue: shouldContinue,
      onFrame: onFrame,
      onError: onError,
    );

Future<PreparedVideoSource> loadRecordedVideoSource({
  required String baseUrl,
  required String serial,
  required String recId,
  required String token,
}) =>
    platform.loadRecordedVideoSource(
      baseUrl: baseUrl,
      serial: serial,
      recId: recId,
      token: token,
    );
