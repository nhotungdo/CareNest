import 'package:flutter/foundation.dart';
import 'package:flutter_tts/flutter_tts.dart';
import 'package:speech_to_text/speech_to_text.dart';

/// Trình phát giọng nói tiếng Việt trên thiết bị cho Watch Simulator & UC-21.
class WatchVoiceSpeaker {
  WatchVoiceSpeaker();

  static final WatchVoiceSpeaker shared = WatchVoiceSpeaker();

  FlutterTts? _tts;
  bool _initialized = false;

  Future<void> _ensureInitialized() async {
    if (_initialized) return;
    _initialized = true;
    try {
      final FlutterTts tts = FlutterTts();
      _tts = tts;
      if (!kIsWeb) {
        await tts.awaitSpeakCompletion(false);
      }
      await tts.setLanguage('vi-VN');
      await tts.setPitch(1.0);
    } catch (_) {
      // Bỏ qua trong môi trường test không có platform channel.
    }
  }

  Future<void> speak(
    String text, {
    double speechRate = 0.90,
    int volumeLevel = 85,
  }) async {
    final String trimmed = text.trim();
    if (trimmed.isEmpty) return;
    try {
      await _ensureInitialized();
      final FlutterTts? tts = _tts;
      if (tts == null) return;
      await tts.stop();
      await tts.setSpeechRate((speechRate * 0.52).clamp(0.3, 0.85));
      await tts.setVolume((volumeLevel / 100.0).clamp(0.1, 1.0));
      await tts.speak(trimmed);
    } catch (_) {
      // Không chặn luồng UI nếu thiết bị chưa cài engine TTS.
    }
  }

  Future<void> stop() async {
    try {
      await _tts?.stop();
    } catch (_) {}
  }
}

/// Trình nhận dạng giọng nói tiếng Việt từ micro thiết bị cho Watch.
class WatchVoiceListener {
  WatchVoiceListener();

  static final WatchVoiceListener shared = WatchVoiceListener();

  SpeechToText? _speech;
  bool _initialized = false;

  Future<bool> _init() async {
    if (_initialized) return _speech != null;
    _initialized = true;
    try {
      final SpeechToText stt = SpeechToText();
      final bool available = await stt.initialize();
      if (available) {
        _speech = stt;
      }
      return available;
    } catch (_) {
      return false;
    }
  }

  Future<void> listen({
    required void Function(String text) onResult,
    required VoidCallback onError,
  }) async {
    final bool available = await _init();
    if (!available || _speech == null) {
      onError();
      return;
    }
    try {
      await _speech!.listen(
        listenOptions: SpeechListenOptions(
          localeId: 'vi_VN',
        ),
        onResult: (result) {
          if (result.recognizedWords.isNotEmpty) {
            onResult(result.recognizedWords);
          }
        },
      );
    } catch (_) {
      onError();
    }
  }

  Future<void> stop() async {
    try {
      await _speech?.stop();
    } catch (_) {}
  }
}
