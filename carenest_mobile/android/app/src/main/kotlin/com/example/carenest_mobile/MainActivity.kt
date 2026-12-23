package com.example.carenest_mobile

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.android.RenderMode
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File

class MainActivity : FlutterActivity() {
    override fun getRenderMode(): RenderMode = RenderMode.texture

    companion object {
        private const val CHANNEL = "carenest/session_cache"
        private const val AUDIO_CHANNEL = "carenest/watch_audio"
        private const val PREFS_NAME = "carenest_mobile_account_cache"
        private const val KEY_SESSION_JSON = "cached_session_json"
        private const val KEY_SERVER_URL = "cached_server_url"
    }

    private var voicePlayer: MediaPlayer? = null
    private var pendingAudioResult: MethodChannel.Result? = null

    private fun finishPendingAudio(value: Boolean) {
        val pending = pendingAudioResult
        pendingAudioResult = null
        try {
            pending?.success(value)
        } catch (_: Exception) {
        }
    }

    private fun stopVoicePlayer() {
        try {
            voicePlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            voicePlayer?.release()
        } catch (_: Exception) {
        }
        voicePlayer = null
        finishPendingAudio(false)
    }

    override fun onDestroy() {
        watchSensorHandler?.cleanup()
        stopVoicePlayer()
        super.onDestroy()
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
                    "readServerUrl" -> result.success(prefs.getString(KEY_SERVER_URL, null))
                    "writeServerUrl" -> {
                        val url = call.argument<String>("url")?.trim()
                        if (url.isNullOrEmpty()) {
                            prefs.edit().remove(KEY_SERVER_URL).apply()
                        } else {
                            prefs.edit().putString(KEY_SERVER_URL, url).apply()
                        }
                        result.success(true)
                    }
                    "dialPhone" -> {
                        val raw = call.argument<String>("phone")?.trim() ?: ""
                        if (raw.isEmpty()) {
                            result.success(false)
                        } else {
                            try {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$raw"))
                                startActivity(intent)
                                result.success(true)
                            } catch (_: Exception) {
                                result.success(false)
                            }
                        }
                    }
                    else -> result.notImplemented()
                }
            }

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, AUDIO_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "playAudioBytes" -> {
                        val bytes = call.argument<ByteArray>("bytes")
                        if (bytes == null || bytes.isEmpty()) {
                            result.success(false)
                            return@setMethodCallHandler
                        }
                        try {
                            stopVoicePlayer()
                            val tempFile = File(cacheDir, "staff_voice_${System.currentTimeMillis()}.wav")
                            tempFile.writeBytes(bytes)
                            pendingAudioResult = result
                            val player = MediaPlayer().apply {
                                setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .build()
                                )
                                setDataSource(tempFile.absolutePath)
                                setOnCompletionListener {
                                    tempFile.delete()
                                    val done = pendingAudioResult
                                    pendingAudioResult = null
                                    try {
                                        voicePlayer?.release()
                                    } catch (_: Exception) {
                                    }
                                    voicePlayer = null
                                    try {
                                        done?.success(true)
                                    } catch (_: Exception) {
                                    }
                                }
                                setOnErrorListener { _, _, _ ->
                                    tempFile.delete()
                                    stopVoicePlayer()
                                    true
                                }
                                prepare()
                                start()
                            }
                            voicePlayer = player
                        } catch (_: Exception) {
                            stopVoicePlayer()
                        }
                    }
                    "playBeep" -> {
                        try {
                            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 160)
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                try {
                                    tone.release()
                                } catch (_: Exception) {
                                }
                            }, 240)
                            result.success(true)
                        } catch (_: Exception) {
                            result.success(false)
                        }
                    }
                    "stopAudio" -> {
                        stopVoicePlayer()
                        result.success(true)
                    }
                    else -> result.notImplemented()
                }
            }

        val handler = WatchSensorHandler(this)
        watchSensorHandler = handler
        handler.attach(flutterEngine.dartExecutor.binaryMessenger)
    }

    private var watchSensorHandler: WatchSensorHandler? = null

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        watchSensorHandler?.onRequestPermissionsResult(requestCode, grantResults)
    }
}
