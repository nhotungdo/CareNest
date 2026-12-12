import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_tts/flutter_tts.dart';
import 'package:speech_to_text/speech_to_text.dart';

/// Trình phát giọng nói tiếng Việt trên thiết bị cho Smartwatch (đợi phát xong để không vọng vào micro).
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
        await tts.awaitSpeakCompletion(true);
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
    int volumeLevel = 100,
  }) async {
    final String trimmed = text.trim();
    if (trimmed.isEmpty) return;
    try {
      await _ensureInitialized();
      final FlutterTts? tts = _tts;
      if (tts == null) return;
      await tts.stop();
      await tts.setSpeechRate((speechRate * 0.52).clamp(0.35, 0.85));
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

/// Trình nhận dạng giọng nói tiếng Việt rảnh tay từ micro đồng hồ.
class WatchVoiceListener {
  WatchVoiceListener();

  static final WatchVoiceListener shared = WatchVoiceListener();

  SpeechToText? _speech;
  bool _initialized = false;
  void Function(String status)? _statusHandler;
  VoidCallback? _errorHandler;

  bool get isListening => _speech?.isListening ?? false;

  Future<bool> _init() async {
    if (_initialized) return _speech != null;
    _initialized = true;
    try {
      final SpeechToText stt = SpeechToText();
      final bool available = await stt.initialize(
        onStatus: (String status) => _statusHandler?.call(status),
        onError: (_) => _errorHandler?.call(),
      );
      if (available) {
        _speech = stt;
      }
      return available;
    } catch (_) {
      return false;
    }
  }

  Future<bool> listen({
    required void Function(String text) onResult,
    required VoidCallback onError,
    void Function(String partial)? onPartial,
    VoidCallback? onDone,
    Duration listenFor = const Duration(seconds: 15),
    Duration pauseFor = const Duration(milliseconds: 2400),
  }) async {
    final bool available = await _init();
    if (!available || _speech == null) {
      onError();
      return false;
    }

    bool emittedFinal = false;
    String lastWords = '';

    _errorHandler = () {
      if (!emittedFinal) {
        onError();
      }
    };
    _statusHandler = (String status) {
      if ((status == 'done' || status == 'notListening') && !emittedFinal) {
        if (lastWords.trim().isNotEmpty) {
          emittedFinal = true;
          onResult(lastWords.trim());
        } else {
          onDone?.call();
        }
      }
    };

    try {
      if (_speech!.isListening) {
        await _speech!.stop();
      }
      await _speech!.listen(
        listenOptions: SpeechListenOptions(
          localeId: 'vi_VN',
          listenFor: listenFor,
          pauseFor: pauseFor,
          partialResults: true,
          cancelOnError: false,
        ),
        onResult: (result) {
          final String words = result.recognizedWords.trim();
          if (words.isEmpty) return;
          lastWords = words;
          onPartial?.call(words);
          if (result.finalResult && !emittedFinal) {
            emittedFinal = true;
            onResult(words);
          }
        },
      );
      return true;
    } catch (_) {
      onError();
      return false;
    }
  }

  Future<void> stop() async {
    _statusHandler = null;
    _errorHandler = null;
    try {
      await _speech?.stop();
    } catch (_) {}
  }
}

/// Trình phát trực tiếp giọng nói thật của Staff (WAV bytes) & âm báo bíp qua Android native.
class WatchAudioClipPlayer {
  WatchAudioClipPlayer();

  static final WatchAudioClipPlayer shared = WatchAudioClipPlayer();
  static const MethodChannel _channel = MethodChannel('carenest/watch_audio');

  /// Phát âm thanh WAV và đợi cho đến khi phát xong hoàn toàn (tránh vọng vào micro).
  Future<bool> playBytes(Uint8List bytes) async {
    if (bytes.isEmpty) return false;
    try {
      final bool? ok = await _channel.invokeMethod<bool>(
        'playAudioBytes',
        <String, dynamic>{'bytes': bytes},
      );
      return ok == true;
    } catch (_) {
      return false;
    }
  }

  /// Phát tiếng bíp ngắn báo hiệu đã đến lượt người cao tuổi nói.
  Future<void> playBeep() async {
    try {
      await _channel.invokeMethod<void>('playBeep');
    } catch (_) {}
  }

  Future<void> stop() async {
    try {
      await _channel.invokeMethod<void>('stopAudio');
    } catch (_) {}
  }
}
