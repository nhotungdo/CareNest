import 'dart:async';
import 'dart:io';
import 'dart:typed_data';

import 'package:video_player/video_player.dart';

import 'package:carenest_mobile/features/camera/camera_stream_helper.dart';

int _findJpegMarker(List<int> bytes, int secondByte, int start) {
  final int limit = bytes.length - 1;
  for (int i = start; i < limit; i++) {
    if (bytes[i] == 0xFF && bytes[i + 1] == secondByte) {
      return i;
    }
  }
  return -1;
}

Future<void> consumeLiveCameraStream({
  required String baseUrl,
  required String serial,
  required String token,
  required bool Function() shouldContinue,
  required void Function(Uint8List jpeg) onFrame,
  required void Function(String hint) onError,
}) async {
  final HttpClient client = HttpClient()
    ..connectionTimeout = const Duration(seconds: 4);
  try {
    final Uri uri = Uri.parse(
      '$baseUrl/camera-streams/${Uri.encodeComponent(serial)}/mjpeg',
    );
    final HttpClientRequest req = await client.getUrl(uri);
    req.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
    req.headers.set('ngrok-skip-browser-warning', 'true');
    final HttpClientResponse res =
        await req.close().timeout(const Duration(seconds: 5));

    if (res.statusCode == 200) {
      final List<int> buffer = <int>[];
      int soiIndex = -1;
      await for (final List<int> chunk in res) {
        if (!shouldContinue()) {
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
          latestJpeg = Uint8List.fromList(buffer.sublist(0, eoiIndex + 2));
          buffer.removeRange(0, eoiIndex + 2);
          soiIndex = -1;
        }
        if (latestJpeg != null && latestJpeg.isNotEmpty && shouldContinue()) {
          onFrame(latestJpeg);
        }
      }
    } else {
      await res.drain<void>();
      onError('Lỗi luồng cam HTTP ${res.statusCode}');
      await Future<void>.delayed(const Duration(milliseconds: 400));
    }
  } catch (e) {
    onError('Mất kết nối tới máy chủ ($e)');
    await Future<void>.delayed(const Duration(milliseconds: 400));
  } finally {
    client.close(force: true);
  }
}

Future<PreparedVideoSource> loadRecordedVideoSource({
  required String baseUrl,
  required String serial,
  required String recId,
  required String token,
}) async {
  final String url =
      '$baseUrl/camera-streams/${Uri.encodeComponent(serial)}/recordings/${Uri.encodeComponent(recId)}/video';
  final HttpClient client = HttpClient()
    ..connectionTimeout = const Duration(seconds: 8);
  try {
    final HttpClientRequest req = await client.getUrl(Uri.parse(url));
    req.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
    req.headers.set('ngrok-skip-browser-warning', 'true');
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
    final VideoPlayerController ctrl = VideoPlayerController.file(temp);
    return PreparedVideoSource(
      controller: ctrl,
      cleanup: () async {
        await temp.delete().catchError((_) => temp);
      },
    );
  } finally {
    client.close(force: true);
  }
}
