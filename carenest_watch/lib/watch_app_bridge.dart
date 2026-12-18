import 'package:flutter/services.dart';

/// Bridge điều khiển giữ màn hình sáng và thoát ứng dụng có chủ đích trên Wear OS.
class WatchAppBridge {
  const WatchAppBridge();

  static const MethodChannel _channel = MethodChannel('carenest.watch/app');

  Future<void> setKeepScreenOn(bool enabled) async {
    try {
      await _channel.invokeMethod<void>(
        'setKeepScreenOn',
        <String, dynamic>{'enabled': enabled},
      );
    } catch (_) {
      // Bỏ qua trong môi trường widget test không có kênh Android.
    }
  }

  Future<void> exitApp() async {
    try {
      await _channel.invokeMethod<void>('exitApp');
    } catch (_) {
      // Bỏ qua trong môi trường widget test không có kênh Android.
    }
  }
}
