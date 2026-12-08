package com.carenest.carenest_watch

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Base64
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : FlutterActivity(), TextToSpeech.OnInitListener {
    companion object {
        private const val CHANNEL = "carenest.watch/audio"
        private const val REQ_RECORD_AUDIO = 2041
        private const val REQ_SPEECH_INTENT = 2042
    }

    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var pendingSpeech: Triple<String, Float, Float>? = null
    private var mediaPlayer: MediaPlayer? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var pendingListenResult: MethodChannel.Result? = null
    private var latestPartialTranscript: String = ""
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            val viLocale = Locale.Builder().setLanguage("vi").setRegion("VN").build()
            val langResult = engine.setLanguage(viLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.getDefault())
            }
            ttsReady = true
            pendingSpeech?.let { (text, rate, vol) ->
                pendingSpeech = null
                speakWithTts(text, rate, vol)
            }
        } else {
            ttsReady = false
            if (pendingSpeech != null) {
                pendingSpeech = null
                playTone("greeting")
            }
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "speak" -> {
                        val text = call.argument<String>("text") ?: ""
                        val rate = (call.argument<Double>("speechRate") ?: 0.9).toFloat()
                        val volume = (call.argument<Double>("volume") ?: 0.9).toFloat().coerceIn(0.1f, 1.0f)
                        val audioBase64 = call.argument<String>("audioBase64") ?: ""
                        result.success(handleSpeak(text, rate, volume, audioBase64))
                    }
                    "playChime" -> {
                        val kind = call.argument<String>("kind") ?: "greeting"
                        playTone(kind)
                        result.success(true)
                    }
                    "startListening" -> {
                        handleStartListening(result)
                    }
                    "stopListening" -> {
                        try {
                            speechRecognizer?.stopListening()
                        } catch (_: Exception) {
                        }
                        result.success(true)
                    }
                    "stopAudio" -> {
                        stopAllAudio()
                        result.success(true)
                    }
                    else -> result.notImplemented()
                }
            }
    }

    private fun handleSpeak(text: String, rate: Float, volume: Float, audioBase64: String): String {
        if (audioBase64.isNotBlank()) {
            try {
                playMp3Base64(audioBase64, volume)
                return "mp3"
            } catch (_: Exception) {
            }
        }
        if (text.isBlank()) return "empty"
        if (ttsReady) {
            if (speakWithTts(text, rate, volume)) {
                return "tts"
            }
        } else if (tts != null) {
            pendingSpeech = Triple(text, rate, volume)
            playTone("greeting")
            return "queued"
        }
        playTone("greeting")
        return "tone"
    }

    private fun speakWithTts(text: String, rate: Float, volume: Float): Boolean {
        val engine = tts ?: return false
        return try {
            engine.setSpeechRate(rate.coerceIn(0.6f, 1.4f))
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
            }
            val code = engine.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                params,
                "carenest_${System.currentTimeMillis()}"
            )
            code == TextToSpeech.SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    private fun playMp3Base64(audioBase64: String, volume: Float) {
        val bytes = Base64.decode(audioBase64, Base64.DEFAULT)
        val tempFile = File(cacheDir, "watch_tts.mp3")
        FileOutputStream(tempFile).use { it.write(bytes) }
        mediaPlayer?.release()
        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setDataSource(tempFile.absolutePath)
            setVolume(volume, volume)
            setOnCompletionListener { mp -> mp.release() }
            prepare()
            start()
        }
    }

    private fun playTone(kind: String) {
        try {
            val toneType = when (kind) {
                "sos" -> ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
                "listen" -> ToneGenerator.TONE_PROP_BEEP
                else -> ToneGenerator.TONE_PROP_ACK
            }
            val durationMs = when (kind) {
                "sos" -> 550
                "listen" -> 160
                else -> 220
            }
            val generator = ToneGenerator(AudioManager.STREAM_MUSIC, 95)
            generator.startTone(toneType, durationMs)
            mainHandler.postDelayed({ generator.release() }, (durationMs + 150).toLong())
        } catch (_: Exception) {
        }
    }

    private fun handleStartListening(result: MethodChannel.Result) {
        pendingListenResult?.let { prev ->
            pendingListenResult = null
            prev.success("")
        }
        pendingListenResult = result
        latestPartialTranscript = ""

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            return
        }
        beginSpeechCapture()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                beginSpeechCapture()
            } else {
                finishListen("PERMISSION_DENIED")
            }
        }
    }

    private fun beginSpeechCapture() {
        mainHandler.post {
            try {
                if (SpeechRecognizer.isRecognitionAvailable(this)) {
                    speechRecognizer?.destroy()
                    val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                    speechRecognizer = recognizer

                    recognizer.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {}
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                            if (!partial.isNullOrEmpty()) {
                                latestPartialTranscript = partial
                            }
                        }

                        override fun onError(error: Int) {
                            if (latestPartialTranscript.isNotEmpty()) {
                                finishListen(latestPartialTranscript)
                            } else {
                                launchSystemSpeechIntentOrFallback()
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val text = matches?.firstOrNull()?.trim() ?: latestPartialTranscript
                            finishListen(text)
                        }
                    })

                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                    }
                    recognizer.startListening(intent)
                    mainHandler.postDelayed({
                        if (pendingListenResult != null) {
                            finishListen(latestPartialTranscript)
                        }
                    }, 7000L)
                } else {
                    launchSystemSpeechIntentOrFallback()
                }
            } catch (_: Exception) {
                launchSystemSpeechIntentOrFallback()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun launchSystemSpeechIntentOrFallback() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói với CareNest AI")
            }
            if (intent.resolveActivity(packageManager) != null) {
                startActivityForResult(intent, REQ_SPEECH_INTENT)
            } else {
                finishListen("UNAVAILABLE")
            }
        } catch (_: Exception) {
            finishListen("UNAVAILABLE")
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SPEECH_INTENT) {
            if (resultCode == Activity.RESULT_OK) {
                val matches = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                finishListen(matches?.firstOrNull()?.trim() ?: "")
            } else {
                finishListen("")
            }
        }
    }

    private fun finishListen(value: String) {
        val pending = pendingListenResult ?: return
        pendingListenResult = null
        latestPartialTranscript = ""
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        pending.success(value)
    }

    private fun stopAllAudio() {
        pendingSpeech = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {
        }
        finishListen("")
    }

    override fun onDestroy() {
        stopAllAudio()
        try {
            tts?.shutdown()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}
