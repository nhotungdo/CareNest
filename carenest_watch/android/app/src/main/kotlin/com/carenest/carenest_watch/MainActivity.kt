package com.carenest.carenest_watch

import android.Manifest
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
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : FlutterActivity(), TextToSpeech.OnInitListener {
    companion object {
        private const val TAG = "CareNestWatchVoice"
        private const val CHANNEL = "carenest.watch/audio"
        private const val REQ_RECORD_AUDIO = 2041
    }

    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var pendingSpeech: Triple<String, Float, Float>? = null
    private var pendingSpeakResult: MethodChannel.Result? = null
    private var pendingSpeakUtteranceId: String? = null
    private var speakTimeoutRunnable: Runnable? = null
    private var mediaPlayer: MediaPlayer? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var pendingListenResult: MethodChannel.Result? = null
    private var latestPartialTranscript: String = ""
    private var heardAnySpeech: Boolean = false
    private var listenTimeoutRunnable: Runnable? = null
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
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        if (utteranceId == pendingSpeakUtteranceId) {
                            finishSpeak("tts")
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post {
                        if (utteranceId == pendingSpeakUtteranceId) {
                            finishSpeak("error")
                        }
                    }
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post {
                        if (utteranceId == pendingSpeakUtteranceId) {
                            finishSpeak("error")
                        }
                    }
                }
            })
            ttsReady = true
            pendingSpeech?.let { (text, rate, vol) ->
                pendingSpeech = null
                if (!speakWithTts(text, rate, vol)) {
                    finishSpeak("tone")
                }
            }
        } else {
            ttsReady = false
            if (pendingSpeech != null) {
                pendingSpeech = null
                playTone("greeting")
                finishSpeak("tone")
            }
        }
    }

    private var sensorHandler: WatchSensorHandler? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val handler = WatchSensorHandler(this)
        sensorHandler = handler
        handler.attach(flutterEngine.dartExecutor.binaryMessenger)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "speak" -> {
                        val text = call.argument<String>("text") ?: ""
                        val rate = (call.argument<Double>("speechRate") ?: 0.9).toFloat()
                        val volume = (call.argument<Double>("volume") ?: 0.9).toFloat().coerceIn(0.1f, 1.0f)
                        val audioBase64 = call.argument<String>("audioBase64") ?: ""
                        handleSpeak(text, rate, volume, audioBase64, result)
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

    private fun handleSpeak(
        text: String,
        rate: Float,
        volume: Float,
        audioBase64: String,
        result: MethodChannel.Result
    ) {
        finishSpeak("interrupted")
        if (audioBase64.isNotBlank()) {
            try {
                playMp3Base64(audioBase64, volume)
                result.success("mp3")
                return
            } catch (_: Exception) {
            }
        }
        if (text.isBlank()) {
            result.success("empty")
            return
        }
        pendingSpeakResult = result
        if (ttsReady) {
            if (!speakWithTts(text, rate, volume)) {
                playTone("greeting")
                finishSpeak("tone")
            }
            return
        }
        if (tts != null) {
            pendingSpeech = Triple(text, rate, volume)
            val fallback = Runnable { finishSpeak("queued_timeout") }
            speakTimeoutRunnable = fallback
            mainHandler.postDelayed(fallback, 5000L)
            return
        }
        playTone("greeting")
        finishSpeak("tone")
    }

    private fun cancelSpeakTimeout() {
        speakTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        speakTimeoutRunnable = null
    }

    private fun finishSpeak(mode: String) {
        cancelSpeakTimeout()
        pendingSpeakUtteranceId = null
        val pending = pendingSpeakResult ?: return
        pendingSpeakResult = null
        pending.success(mode)
    }

    private fun speakWithTts(text: String, rate: Float, volume: Float): Boolean {
        val engine = tts ?: return false
        return try {
            engine.setSpeechRate(rate.coerceIn(0.6f, 1.4f))
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
            }
            val utteranceId = "carenest_${System.currentTimeMillis()}"
            pendingSpeakUtteranceId = utteranceId
            val estimatedMs = maxOf(5000L, text.length * 160L)
            cancelSpeakTimeout()
            val timeoutTask = Runnable {
                if (pendingSpeakUtteranceId == utteranceId) {
                    finishSpeak("tts_timeout")
                }
            }
            speakTimeoutRunnable = timeoutTask
            mainHandler.postDelayed(timeoutTask, estimatedMs)
            val code = engine.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                params,
                utteranceId
            )
            if (code != TextToSpeech.SUCCESS) {
                cancelSpeakTimeout()
                pendingSpeakUtteranceId = null
                false
            } else {
                true
            }
        } catch (_: Exception) {
            cancelSpeakTimeout()
            pendingSpeakUtteranceId = null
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
        stopPlaybackOnly()
        cancelListenTimeout()
        pendingListenResult?.let { prev ->
            pendingListenResult = null
            prev.success("")
        }
        pendingListenResult = result
        latestPartialTranscript = ""
        heardAnySpeech = false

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
        if (sensorHandler?.onRequestPermissionsResult(requestCode, grantResults) == true) {
            return
        }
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
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    Log.w(TAG, "SpeechRecognizer is not available on this device")
                    finishListen("UNAVAILABLE")
                    return@post
                }

                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        Log.d(TAG, "Ready for speech")
                    }

                    override fun onBeginningOfSpeech() {
                        heardAnySpeech = true
                        Log.d(TAG, "Beginning of speech detected")
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        if (rmsdB > 2.5f) {
                            heardAnySpeech = true
                        }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        Log.d(TAG, "End of speech")
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                        if (!partial.isNullOrEmpty()) {
                            latestPartialTranscript = partial
                            heardAnySpeech = true
                            Log.d(TAG, "Partial transcript: $partial")
                        }
                    }

                    override fun onError(error: Int) {
                        Log.w(TAG, "SpeechRecognizer error=$error, partial='$latestPartialTranscript', heardAnySpeech=$heardAnySpeech")
                        if (latestPartialTranscript.isNotEmpty()) {
                            finishListen(latestPartialTranscript)
                            return
                        }
                        val code = when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "PERMISSION_DENIED"
                            SpeechRecognizer.ERROR_AUDIO -> "MIC_ERROR"
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            SpeechRecognizer.ERROR_SERVER -> "NETWORK_ERROR"
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "NO_SPEECH"
                            else -> "NO_SPEECH"
                        }
                        finishListen(code)
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim() ?: latestPartialTranscript
                        Log.d(TAG, "Final transcript: $text")
                        finishListen(if (text.isNotEmpty()) text else "NO_SPEECH")
                    }
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
                    putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                }

                recognizer.startListening(intent)

                val timeoutTask = Runnable {
                    if (pendingListenResult != null) {
                        Log.w(TAG, "SpeechRecognizer timeout after 10s, partial='$latestPartialTranscript'")
                        finishListen(if (latestPartialTranscript.isNotEmpty()) latestPartialTranscript else "NO_SPEECH")
                    }
                }
                listenTimeoutRunnable = timeoutTask
                mainHandler.postDelayed(timeoutTask, 10000L)
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", ex)
                finishListen("UNAVAILABLE")
            }
        }
    }

    private fun cancelListenTimeout() {
        listenTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        listenTimeoutRunnable = null
    }

    private fun finishListen(value: String) {
        cancelListenTimeout()
        val pending = pendingListenResult ?: return
        pendingListenResult = null
        latestPartialTranscript = ""
        heardAnySpeech = false
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        pending.success(value)
    }

    private fun stopPlaybackOnly() {
        pendingSpeech = null
        finishSpeak("stopped")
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
    }

    private fun stopAllAudio() {
        stopPlaybackOnly()
        finishListen("")
    }

    override fun onDestroy() {
        sensorHandler?.cleanup()
        stopAllAudio()
        try {
            tts?.shutdown()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}
