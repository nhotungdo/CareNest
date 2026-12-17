import 'dart:js_interop';
import 'dart:js_interop_unsafe';

const String _storageKey = 'carenest_mobile_session_cache';

JSObject? _localStorage() {
  try {
    final JSAny? storage = globalContext.getProperty('localStorage'.toJS);
    return storage.isA<JSObject>() ? storage as JSObject : null;
  } catch (_) {
    return null;
  }
}

Future<String?> readFallbackSession() async {
  try {
    final JSObject? storage = _localStorage();
    if (storage == null) return null;
    final JSAny? val = storage.callMethod<JSAny?>('getItem'.toJS, _storageKey.toJS);
    return val.isA<JSString>() ? (val as JSString).toDart : null;
  } catch (_) {
    return null;
  }
}

Future<void> writeFallbackSession(String content) async {
  try {
    final JSObject? storage = _localStorage();
    storage?.callMethod<JSAny?>('setItem'.toJS, _storageKey.toJS, content.toJS);
  } catch (_) {
    // Ignore browser storage quota/privacy mode errors
  }
}

Future<void> clearFallbackSession() async {
  try {
    final JSObject? storage = _localStorage();
    storage?.callMethod<JSAny?>('removeItem'.toJS, _storageKey.toJS);
  } catch (_) {
    // Ignore browser storage errors
  }
}
