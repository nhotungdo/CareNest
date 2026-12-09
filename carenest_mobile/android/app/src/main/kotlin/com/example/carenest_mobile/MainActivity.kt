package com.example.carenest_mobile

import android.content.Context
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    companion object {
        private const val CHANNEL = "carenest/session_cache"
        private const val PREFS_NAME = "carenest_mobile_account_cache"
        private const val KEY_SESSION_JSON = "cached_session_json"
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "readSession" -> result.success(prefs.getString(KEY_SESSION_JSON, null))
                    "writeSession" -> {
                        val payload = call.argument<String>("json")
                        prefs.edit().putString(KEY_SESSION_JSON, payload).apply()
                        result.success(true)
                    }
                    "clearSession" -> {
                        prefs.edit().remove(KEY_SESSION_JSON).apply()
                        result.success(true)
                    }
                    else -> result.notImplemented()
                }
            }
    }
}
