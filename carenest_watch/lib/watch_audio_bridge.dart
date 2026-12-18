import 'package:flutter/services.dart';

/// Cầu nối âm thanh & nhận diện giọng nói gốc trên Wear OS / Android (không cần plugin ngoài).
class WatchAudioBridge {
  const WatchAudioBridge();

  static const MethodChannel _channel = MethodChannel('carenest.watch/audio');

  Future<String> speak(
    String text, {
    double speechRate = 0.90,
    int volumeLevel = 90,
    String audioBase64 = '',
  }) async {
    try {
      final String? mode = await _channel.invokeMethod<String>(
        'speak',
        <String, dynamic>{
          'text': text,
          'speechRate': speechRate,
          'volume': (volumeLevel / 100.0).clamp(0.1, 1.0),
          'audioBase64': audioBase64,
        },
      );
      return mode ?? 'none';
    } catch (_) {
      return 'none';
    }
  }

  Future<void> playChime(String kind) async {
    try {
      await _channel.invokeMethod<void>('playChime', <String, dynamic>{
        'kind': kind,
      });
    } catch (_) {}
  }

  /// Trả về transcript nếu Wear OS có SpeechRecognizer, hoặc `'UNAVAILABLE'` / `'PERMISSION_REQUESTED'` / `''`.
  Future<String> startListening() async {
    try {
      final String? text =
          await _channel.invokeMethod<String>('startListening');
      return text ?? '';
    } catch (_) {
      return 'UNAVAILABLE';
    }
  }

  /// Ghi âm WAV 16kHz trực tiếp từ micro đồng hồ.
  /// Khi [holdToTalk] là `true`, giữ ghi âm liên tục cho tới khi gọi [stopListening].
  /// Trả về `null` nếu thiết bị/test không hỗ trợ ghi âm, mảng rỗng nếu im lặng.
  Future<Uint8List?> recordAudioWav({bool holdToTalk = false}) async {
    try {
      return await _channel.invokeMethod<Uint8List>(
        'recordAudio',
        <String, dynamic>{'holdToTalk': holdToTalk},
      );
    } catch (_) {
      return null;
    }
  }

  Future<void> stopListening() async {
    try {
      await _channel.invokeMethod<void>('stopListening');
    } catch (_) {}
  }

  Future<void> stopAudio() async {
    try {
      await _channel.invokeMethod<void>('stopAudio');
    } catch (_) {}
  }
}
