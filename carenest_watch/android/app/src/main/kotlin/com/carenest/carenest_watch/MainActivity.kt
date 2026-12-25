package com.carenest.carenest_watch

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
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
import android.view.WindowManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.sqrt

class MainActivity : FlutterActivity(), TextToSpeech.OnInitListener {
    companion object {
        private const val TAG = "CareNestWatchVoice"
        private const val CHANNEL = "carenest.watch/audio"
        private const val STORAGE_CHANNEL = "carenest.watch/storage"
        private const val APP_CHANNEL = "carenest.watch/app"
        private const val PREFS_NAME = "carenest_watch_session"
        private const val REQ_RECORD_AUDIO = 2041
    }

    private var keepScreenOnEnabled: Boolean = false
    private var localDb: WatchLocalDatabase? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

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
    private var pendingRecordResult: MethodChannel.Result? = null
    private var pendingAudioAction: String? = null
    @Volatile
    private var recordStopRequested: Boolean = false
    @Volatile
    private var holdToTalkRecording: Boolean = false
    @Volatile
    private var activeRecordingId: Long = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        localDb = WatchLocalDatabase(applicationContext)
        applyKeepScreenOn(keepScreenOnEnabled)
        tts = TextToSpeech(applicationContext, this)
        registerNetworkFlushCallback()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val decor = window.decorView
            decor.viewTreeObserver.addOnGlobalLayoutListener {
                if (decor.width > 0 && decor.height > 0) {
                    decor.systemGestureExclusionRects = listOf(Rect(0, 0, decor.width, decor.height))
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyKeepScreenOn(keepScreenOnEnabled)
    }

    private fun applyKeepScreenOn(enabled: Boolean) {
        keepScreenOnEnabled = enabled
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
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
                    "recordAudio" -> {
                        val holdToTalk = call.argument<Boolean>("holdToTalk") ?: false
                        handleStartRecording(result, holdToTalk)
                    }
                    "stopListening" -> {
                        recordStopRequested = true
                        activeRecordingId++
                        Log.d(TAG, "stopListening requested (nextRecordingId=$activeRecordingId)")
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

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, STORAGE_CHANNEL)
            .setMethodCallHandler { call, result ->
                val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                when (call.method) {
                    "loadSession" -> {
                        result.success(
                            mapOf(
                                "token" to (prefs.getString("token", "") ?: ""),
                                "elderId" to (prefs.getString("elderId", "") ?: ""),
                                "elderName" to (prefs.getString("elderName", "") ?: ""),
                                "elderPhone" to (prefs.getString("elderPhone", "") ?: "")
                            )
                        )
                    }
                    "saveSession" -> {
                        prefs.edit()
                            .putString("token", call.argument<String>("token") ?: "")
                            .putString("elderId", call.argument<String>("elderId") ?: "")
                            .putString("elderName", call.argument<String>("elderName") ?: "")
                            .putString("elderPhone", call.argument<String>("elderPhone") ?: "")
                            .apply()
                        result.success(true)
                    }
                    "clearSession" -> {
                        prefs.edit()
                            .remove("token")
                            .remove("elderId")
                            .remove("elderName")
                            .remove("elderPhone")
                            .apply()
                        result.success(true)
                    }
                    "loadServerUrl" -> {
                        result.success(prefs.getString("serverUrl", "") ?: "")
                    }
                    "saveServerUrl" -> {
                        val serverUrl = call.argument<String>("serverUrl")?.trim() ?: ""
                        val editor = prefs.edit()
                        if (serverUrl.isEmpty()) {
                            editor.remove("serverUrl")
                        } else {
                            editor.putString("serverUrl", serverUrl)
                        }
                        editor.apply()
                        result.success(true)
                    }
                    "loadAutoVitalsConfig" -> {
                        result.success(
                            mapOf(
                                "enabled" to prefs.getBoolean("autoVitalsEnabled", true),
                                "intervalSeconds" to prefs.getInt("autoVitalsIntervalSeconds", 15)
                            )
                        )
                    }
                    "saveAutoVitalsConfig" -> {
                        val enabled = call.argument<Boolean>("enabled") ?: true
                        val intervalSeconds = (call.argument<Int>("intervalSeconds") ?: 15).coerceIn(10, 3600)
                        prefs.edit()
                            .putBoolean("autoVitalsEnabled", enabled)
                            .putInt("autoVitalsIntervalSeconds", intervalSeconds)
                            .apply()
                        result.success(true)
                    }
                    "saveMonitoringConfig" -> {
                        val json = call.argument<String>("configJson") ?: ""
                        val smartwatchId = call.argument<String>("smartwatchId")
                        WatchMeasureScheduler.saveMonitoringConfigJson(applicationContext, json, smartwatchId)
                        WatchMeasureScheduler.scheduleNextRoutineMeasurement(applicationContext)
                        result.success(true)
                    }
                    "loadMonitoringConfig" -> {
                        result.success(
                            mapOf(
                                "configJson" to (WatchMeasureScheduler.loadMonitoringConfigJson(applicationContext) ?: ""),
                                "smartwatchId" to (WatchMeasureScheduler.loadSmartwatchId(applicationContext) ?: ""),
                            )
                        )
                    }
                    "enqueueVitalSample" -> {
                        val db = localDb ?: WatchLocalDatabase(applicationContext).also { localDb = it }
                        db.enqueueVital(
                            clientSampleId = call.argument<String>("clientSampleId") ?: "",
                            smartwatchId = call.argument<String>("smartwatchId") ?: "",
                            heartRate = call.argument<Int>("heartRate") ?: 0,
                            spo2 = call.argument<Int>("spo2") ?: 97,
                            batteryPercent = call.argument<Int>("batteryPercent") ?: 100,
                            measuredAt = call.argument<String>("measuredAt") ?: "",
                            severity = call.argument<String>("severity") ?: "GREEN",
                            isRecheck = call.argument<Boolean>("isRecheck") ?: false,
                        )
                        result.success(true)
                    }
                    "listPendingVitals" -> {
                        val db = localDb ?: WatchLocalDatabase(applicationContext).also { localDb = it }
                        val rows = db.listPendingVitals(100).map { row ->
                            mapOf(
                                "clientSampleId" to row.clientSampleId,
                                "smartwatchId" to row.smartwatchId,
                                "heartRate" to row.heartRate,
                                "spo2" to row.spo2,
                                "batteryPercent" to row.batteryPercent,
                                "measuredAt" to row.measuredAt,
                                "severity" to row.severity,
                                "isRecheck" to row.isRecheck,
                            )
                        }
                        result.success(rows)
                    }
                    "markVitalsSynced" -> {
                        val db = localDb ?: WatchLocalDatabase(applicationContext).also { localDb = it }
                        val ids = call.argument<List<String>>("clientSampleIds") ?: emptyList()
                        db.markVitalsSynced(ids)
                        result.success(true)
                    }
                    "enqueueSosEvent" -> {
                        val db = localDb ?: WatchLocalDatabase(applicationContext).also { localDb = it }
                        db.enqueueSos(
                            clientEventId = call.argument<String>("clientEventId") ?: "",
                            elderId = call.argument<String>("elderId") ?: "",
                            triggerSource = call.argument<String>("triggerSource") ?: "WATCH_SOS",
                            description = call.argument<String>("description") ?: "",
                            triggeredAt = call.argument<String>("triggeredAt") ?: "",
                        )
                        WatchMeasureScheduler.scheduleOutboxFlush(applicationContext, 10)
                        result.success(true)
                    }
                    "listPendingSos" -> {
                        val db = localDb ?: WatchLocalDatabase(applicationContext).also { localDb = it }
                        val rows = db.listPendingSos(50).map { row ->
                            mapOf(
                                "clientEventId" to row.clientEventId,
                                "elderId" to row.elderId,
                                "triggerSource" to row.triggerSource,
                                "description" to row.description,
                                "triggeredAt" to row.triggeredAt,
                            )
                        }
                        result.success(rows)
                    }
                    "markSosSynced" -> {
                        val db = localDb ?: WatchLocalDatabase(applicationContext).also { localDb = it }
                        val id = call.argument<String>("clientEventId") ?: ""
                        db.markSosSynced(id)
                        result.success(true)
                    }
                    "getPendingCounts" -> {
                        val db = localDb ?: WatchLocalDatabase(applicationContext).also { localDb = it }
                        result.success(
                            mapOf(
                                "pendingVitals" to db.countPendingVitals(),
                                "pendingSos" to db.countPendingSos(),
                            )
                        )
                    }
                    "cancelSchedule" -> {
                        WatchMeasureScheduler.cancelAll(applicationContext)
                        result.success(true)
                    }
                    else -> result.notImplemented()
                }
            }

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, APP_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "setKeepScreenOn" -> {
                        val enabled = call.argument<Boolean>("enabled") ?: true
                        applyKeepScreenOn(enabled)
                        result.success(true)
                    }
                    "exitApp" -> {
                        applyKeepScreenOn(false)
                        result.success(true)
                        mainHandler.post {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                finishAndRemoveTask()
                            } else {
                                finish()
                            }
                        }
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
            pendingSpeakResult = result
            if (playAudioBase64(audioBase64, volume)) {
                return
            }
            pendingSpeakResult = null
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

    private fun playAudioBase64(audioBase64: String, volume: Float): Boolean {
        return try {
            val bytes = Base64.decode(audioBase64, Base64.DEFAULT)
            if (bytes.isEmpty()) return false
            val isWav = bytes.size >= 4 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte()
            val tempFile = File(cacheDir, if (isWav) "watch_voice.wav" else "watch_tts.mp3")
            FileOutputStream(tempFile).use { it.write(bytes) }
            mediaPlayer?.release()
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                setVolume(volume, volume)
                setOnCompletionListener { player ->
                    try { player.release() } catch (_: Exception) {}
                    if (mediaPlayer === player) mediaPlayer = null
                    mainHandler.post { finishSpeak("audio") }
                }
                setOnErrorListener { player, _, _ ->
                    try { player.release() } catch (_: Exception) {}
                    if (mediaPlayer === player) mediaPlayer = null
                    mainHandler.post { finishSpeak("audio_error") }
                    true
                }
                prepare()
            }
            mediaPlayer = mp
            val timeoutMs = maxOf(5000L, (if (mp.duration > 0) mp.duration.toLong() else 15000L) + 3000L)
            Log.d(TAG, "Playing ${if (isWav) "WAV" else "MP3"} audio: ${bytes.size} bytes, duration=${mp.duration}ms")
            cancelSpeakTimeout()
            val timeoutTask = Runnable { finishSpeak("audio_timeout") }
            speakTimeoutRunnable = timeoutTask
            mainHandler.postDelayed(timeoutTask, timeoutMs)
            mp.start()
            true
        } catch (ex: Exception) {
            Log.w(TAG, "playAudioBase64 failed: ${ex.message}")
            false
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
            pendingAudioAction = "speech"
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            return
        }
        beginSpeechCapture()
    }

    private fun handleStartRecording(result: MethodChannel.Result, holdToTalk: Boolean) {
        stopPlaybackOnly()
        pendingRecordResult?.let { prev ->
            pendingRecordResult = null
            prev.success(ByteArray(0))
        }
        pendingRecordResult = result
        recordStopRequested = false
        holdToTalkRecording = holdToTalk
        val recordingId = ++activeRecordingId
        Log.d(TAG, "handleStartRecording(hold=$holdToTalk, id=$recordingId)")

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAudioAction = "record"
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            return
        }
        beginWavRecording(holdToTalk, recordingId)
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
            val action = pendingAudioAction
            pendingAudioAction = null
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (action == "record") {
                    beginWavRecording(holdToTalkRecording, activeRecordingId)
                } else {
                    beginSpeechCapture()
                }
            } else {
                if (action == "record") {
                    finishRecord(null)
                } else {
                    finishListen("PERMISSION_DENIED")
                }
            }
        }
    }

    private fun beginWavRecording(holdToTalk: Boolean, recordingId: Long) {
        Thread {
            val sampleRate = 16000
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferBytes = maxOf(if (minBuffer > 0) minBuffer * 2 else 4096, 4096)
            var recorder: AudioRecord? = null
            try {
                recorder = createAudioRecorder(sampleRate, bufferBytes)
                if (recorder == null) {
                    Log.w(TAG, "AudioRecord initialization failed")
                    finishRecord(null)
                    return@Thread
                }
                recorder.startRecording()
                val chunk = ShortArray(1600) // 100ms @ 16kHz
                val pcmOut = ByteArrayOutputStream()
                var heardSpeech = false
                var speechChunks = 0
                var silentChunks = 0
                var maxRms = 0.0
                var noiseFloorSum = 0.0
                var noiseSamples = 0
                val maxChunks = 200 // 20s max cho câu nói dài

                for (i in 0 until maxChunks) {
                    if (recordStopRequested || activeRecordingId != recordingId) break
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read <= 0) continue

                    var sumSq = 0.0
                    val bb = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (j in 0 until read) {
                        val s = chunk[j]
                        sumSq += s.toDouble() * s.toDouble()
                        bb.putShort(s)
                    }
                    pcmOut.write(bb.array())

                    val rms = sqrt(sumSq / read)
                    if (rms > maxRms) maxRms = rms
                    if (!heardSpeech && noiseSamples < 3 && rms < 350.0) {
                        noiseFloorSum += rms
                        noiseSamples++
                    }
                    val avgNoise = if (noiseSamples > 0) noiseFloorSum / noiseSamples else 60.0
                    val threshold = maxOf(100.0, avgNoise * 1.9).coerceAtMost(240.0)

                    if (rms > threshold) {
                        heardSpeech = true
                        speechChunks++
                        silentChunks = 0
                    } else if (!holdToTalk && heardSpeech) {
                        silentChunks++
                        val requiredSilence = if (speechChunks < 12) 28 else 22
                        if (silentChunks >= requiredSilence) {
                            break
                        }
                    }
                }

                val pcmBytes = pcmOut.toByteArray()
                val capturedSpeech = if (holdToTalk) {
                    pcmBytes.size >= 6400 && maxRms > 15.0
                } else {
                    (heardSpeech || maxRms > 70.0) && pcmBytes.size >= 3200
                }
                if (!capturedSpeech) {
                    Log.d(TAG, "WAV record finished with silence (hold=$holdToTalk, maxRms=$maxRms, bytes=${pcmBytes.size})")
                    finishRecord(ByteArray(0))
                } else {
                    val wavBytes = wrapPcmAsWav(pcmBytes, sampleRate, 1, 16)
                    Log.d(TAG, "WAV record captured ${wavBytes.size} bytes (hold=$holdToTalk, maxRms=$maxRms, speechChunks=$speechChunks)")
                    finishRecord(wavBytes)
                }
            } catch (ex: Exception) {
                Log.e(TAG, "AudioRecord capture error", ex)
                finishRecord(null)
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    private fun createAudioRecorder(sampleRate: Int, bufferBytes: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        )
        for (source in sources) {
            try {
                val candidate = AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                    return candidate
                }
                candidate.release()
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcm.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort())
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcm.size)
        }.array()
        return header + pcm
    }

    private fun finishRecord(wavBytes: ByteArray?) {
        mainHandler.post {
            val pending = pendingRecordResult ?: return@post
            pendingRecordResult = null
            recordStopRequested = false
            pending.success(wavBytes)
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
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    "UNAVAILABLE"
                                } else {
                                    "PERMISSION_DENIED"
                                }
                            SpeechRecognizer.ERROR_AUDIO -> "MIC_ERROR"
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            SpeechRecognizer.ERROR_SERVER -> "NETWORK_ERROR"
                            SpeechRecognizer.ERROR_CLIENT,
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                            11, // ERROR_SERVER_DISCONNECTED
                            12, // ERROR_LANGUAGE_NOT_SUPPORTED
                            13 -> "UNAVAILABLE"
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "NO_SPEECH"
                            else -> "UNAVAILABLE"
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
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2800L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2800L)
                }

                recognizer.startListening(intent)

                val timeoutTask = Runnable {
                    if (pendingListenResult != null) {
                        Log.w(TAG, "SpeechRecognizer timeout after 20s, partial='$latestPartialTranscript'")
                        finishListen(if (latestPartialTranscript.isNotEmpty()) latestPartialTranscript else "NO_SPEECH")
                    }
                }
                listenTimeoutRunnable = timeoutTask
                mainHandler.postDelayed(timeoutTask, 20000L)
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
        recordStopRequested = true
        stopPlaybackOnly()
        finishListen("")
        finishRecord(ByteArray(0))
    }

    override fun onDestroy() {
        unregisterNetworkFlushCallback()
        sensorHandler?.cleanup()
        stopAllAudio()
        try {
            tts?.shutdown()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun registerNetworkFlushCallback() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val db = localDb ?: return
                    if (db.countPendingSos() > 0 || db.countPendingVitals() > 0) {
                        WatchMeasureScheduler.scheduleOutboxFlush(applicationContext, 3)
                    }
                }
            }
            networkCallback = cb
            cm.registerNetworkCallback(req, cb)
        } catch (_: Exception) {
        }
    }

    private fun unregisterNetworkFlushCallback() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            networkCallback?.let { cm.unregisterNetworkCallback(it) }
            networkCallback = null
        } catch (_: Exception) {
        }
    }
}
