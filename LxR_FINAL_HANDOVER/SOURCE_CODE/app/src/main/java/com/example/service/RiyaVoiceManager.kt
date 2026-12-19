package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.data.LxrTimingConfig
import com.example.data.RiyaState
import com.example.data.Store
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

object RiyaVoiceManager {
  private const val TAG = "LxrVoiceManager"
  const val ALLOW_ANDROID_SYSTEM_TTS_FALLBACK = false
  private const val SECONDARY_CLOUD_TTS_MODEL_ID = "gemini-2.5-flash-preview-tts"
  const val TTS_LOCALE_CODE = "bn-BD"
  const val TTS_AUDIO_ENCODING = "LINEAR16"
  const val TTS_DEFAULT_PITCH = 0
  const val TTS_DEFAULT_RATE = 1.0f
  const val DEFAULT_WARM_STYLE_INSTRUCTION_EN =
    "Read aloud in a warm, welcoming tone. Speak calmly, warmly, and at a slightly slower, unhurried pace with crystal-clear Bengali pronunciation."

  @Volatile private var appCtx: Context? = null
  @Volatile private var currentRate = Store.DEFAULT_VOICE_SPEED
  @Volatile private var voiceEnabled = true
  @Volatile private var activeAudioTrack: AudioTrack? = null
  @Volatile var onBeforeLocalTtsPlay: (() -> Unit)? = null
  @Volatile var isLiveAudioActivelyPlaying: (() -> Boolean)? = null

  private val cloudExec = Executors.newSingleThreadExecutor()
  private val speechSeq = AtomicInteger(0)
  private val trackLock = Any()

  private val ttsHttpClient =
    OkHttpClient.Builder()
      .connectionPool(okhttp3.ConnectionPool(4, 2, TimeUnit.MINUTES))
      .connectTimeout(LxrTimingConfig.TTS_CONNECT_MS, TimeUnit.MILLISECONDS)
      .readTimeout(LxrTimingConfig.TTS_READ_MS, TimeUnit.MILLISECONDS)
      .writeTimeout(LxrTimingConfig.TTS_WRITE_MS, TimeUnit.MILLISECONDS)
      .callTimeout(LxrTimingConfig.TTS_CALL_MS, TimeUnit.MILLISECONDS)
      .retryOnConnectionFailure(true)
      .build()

  @Volatile private var speakingStartedAtMs = 0L

  private val _isSpeaking = MutableStateFlow(false)
  val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

  fun isActivelySpeaking(): Boolean {
    if (!_isSpeaking.value) return false
    val elapsed = System.currentTimeMillis() - speakingStartedAtMs
    if (speakingStartedAtMs > 0L && elapsed > LxrTimingConfig.TTS_CONTINUOUS_SPEECH_LIMIT_MS) {
      _isSpeaking.value = false
      return false
    }
    return true
  }

  private val _lastSpoken = MutableStateFlow("")
  val lastSpoken: StateFlow<String> = _lastSpoken.asStateFlow()

  private val _ttsStatusLabel = MutableStateFlow("LXR ভয়েস প্রস্তুত...")
  val ttsStatusLabel: StateFlow<String> = _ttsStatusLabel.asStateFlow()

  private val _lastTtsError = MutableStateFlow<String?>(null)
  val lastTtsError: StateFlow<String?> = _lastTtsError.asStateFlow()

  fun initialize(context: Context) {
    val ctx = context.applicationContext
    appCtx = ctx
    currentRate = Store.voiceSpeed(ctx)
    updateActiveStatusLabel(ctx)
  }

  private fun updateActiveStatusLabel(ctx: Context) {
    val voiceOpt = Store.voiceOption(ctx)
    val apiKeyPresent = Store.apiKey(ctx).isNotBlank()
    val useCloud = Store.ttsCloudEnabled(ctx) && apiKeyPresent
    _ttsStatusLabel.value =
      if (useCloud) {
        "${Store.TTS_MODEL_LABEL} • ${voiceOpt.displayName} (${voiceOpt.gender.labelBn}, bn-BD)"
      } else {
        "শুধু LXR ভয়েস (${voiceOpt.displayName}) — ফোন TTS বন্ধ ✓"
      }
  }

  fun refreshVoicePreferences(context: Context) {
    val ctx = context.applicationContext
    appCtx = ctx
    currentRate = Store.voiceSpeed(ctx)
    updateActiveStatusLabel(ctx)
    val pitch = Store.voicePitch(ctx)
    synchronized(trackLock) {
      val t = activeAudioTrack
      if (t != null && t.state == AudioTrack.STATE_INITIALIZED) {
        try {
          t.playbackParams = PlaybackParams().setSpeed(currentRate).setPitch(pitch)
        } catch (_: Throwable) {}
      }
    }
  }

  fun setVoiceEnabled(enabled: Boolean) {
    voiceEnabled = enabled
    if (!enabled) stopSpeaking()
  }

  fun setSpeechRate(rate: Float) {
    currentRate = rate.coerceIn(Store.MIN_VOICE_SPEED, Store.MAX_VOICE_SPEED)
    val pitch = appCtx?.let { Store.voicePitch(it) } ?: Store.DEFAULT_VOICE_PITCH
    synchronized(trackLock) {
      val t = activeAudioTrack
      if (t != null && t.state == AudioTrack.STATE_INITIALIZED) {
        try {
          t.playbackParams = PlaybackParams().setSpeed(currentRate).setPitch(pitch)
        } catch (_: Throwable) {}
      }
    }
  }

  fun speakUrgent(
    context: Context,
    rawText: String,
    allowWhenMicMuted: Boolean = false,
  ) {
    initialize(context)
    speak(
      rawText = rawText,
      interrupt = true,
      forceSpeak = true,
      allowWhenMicMuted = allowWhenMicMuted,
    )
  }

  @Volatile private var activeMediaPlayer: android.media.MediaPlayer? = null

  fun speak(
    rawText: String,
    interrupt: Boolean = true,
    forceSpeak: Boolean = false,
    allowWhenMicMuted: Boolean = false,
  ) {
    if (RiyaState.micMuted.value && !allowWhenMicMuted) {
      stopSpeaking()
      return
    }
    if (!voiceEnabled && !forceSpeak) return
    val ctx = appCtx
    val preserveAiTransparency =
      ctx != null &&
        !Store.isJarvisModeActive(ctx) &&
        Store.personalityMode(ctx) == com.example.data.LxrPersonalityMode.GIRLFRIEND
    val cleanText = sanitizeForClearBengaliSpeech(rawText, preserveAiTransparency = preserveAiTransparency)
    if (cleanText.isBlank()) return
    _lastSpoken.value = cleanText
    _lastTtsError.value = null

    if (ctx == null) return
    val useElevenLabs =
      Store.ttsProviderId(ctx) == "elevenlabs" || Store.elevenLabsEnabled(ctx)
    val elevenKey = Store.elevenLabsApiKey(ctx).trim()
    val apiKey = Store.apiKey(ctx).trim()
    val useGeminiTts = Store.ttsCloudEnabled(ctx) && apiKey.isNotBlank()
    if (!useElevenLabs && !useGeminiTts) {
      return
    }
    if (!forceSpeak && isLiveAudioActivelyPlaying?.invoke() == true) {
      return
    }

    val seq = speechSeq.incrementAndGet()
    if (interrupt) {
      stopActivePlaybackOnly()
    }
    if (interrupt || forceSpeak) {
      try {
        onBeforeLocalTtsPlay?.invoke()
      } catch (_: Throwable) {}
    }

    currentRate = Store.voiceSpeed(ctx)
    val voiceName = Store.voice(ctx)
    val stylePrompt = Store.effectiveTtsStyleInstruction(ctx)
    cloudExec.execute {
      if (seq != speechSeq.get() || (RiyaState.micMuted.value && !allowWhenMicMuted)) return@execute
      var played = false
      if (useElevenLabs) {
        if (elevenKey.isBlank()) {
          _lastTtsError.value = "ElevenLabs API Key অনুপস্থিত।"
          _ttsStatusLabel.value = "ElevenLabs API Key অনুপস্থিত"
        } else {
          played = trySpeakWithElevenLabsTts(ctx, elevenKey, cleanText, seq, allowWhenMicMuted)
        }
      }
      if (!played && useGeminiTts && seq == speechSeq.get()) {
        played = trySpeakWithGeminiFlashTts(apiKey, voiceName, stylePrompt, cleanText, seq, allowWhenMicMuted)
      }
      if (!played && seq == speechSeq.get()) {
        _isSpeaking.value = false
      }
    }
  }

  fun testElevenLabsConnection(
    context: Context,
    sampleText: String = "Hi Jaan, voice connection is ready.",
    onResult: (Boolean, String) -> Unit,
  ) {
    val ctx = context.applicationContext
    initialize(ctx)
    val key = Store.elevenLabsApiKey(ctx).trim()
    val voiceId = Store.elevenLabsVoiceId(ctx).trim()
    if (key.isBlank()) {
      onResult(false, "ElevenLabs API Key খালি আছে — আগে Key দিন।")
      return
    }
    if (voiceId.isBlank()) {
      onResult(false, "ElevenLabs Voice ID খালি আছে।")
      return
    }
    val seq = speechSeq.incrementAndGet()
    cloudExec.execute {
      val ok = trySpeakWithElevenLabsTts(ctx, key, sampleText, seq, allowWhenMicMuted = true)
      val err = _lastTtsError.value
      android.os.Handler(android.os.Looper.getMainLooper()).post {
        if (ok) onResult(true, "ElevenLabs ভয়েস সংযোগ ও টেস্ট সফল ✓")
        else onResult(false, err ?: "ElevenLabs connection failed.")
      }
    }
  }

  private fun trySpeakWithElevenLabsTts(
    ctx: Context,
    apiKey: String,
    cleanText: String,
    seq: Int,
    allowWhenMicMuted: Boolean,
  ): Boolean {
    val voiceId = Store.elevenLabsVoiceId(ctx).trim()
    val modelId = Store.elevenLabsModelId(ctx).trim().ifBlank { "eleven_multilingual_v2" }
    val stability = Store.elevenLabsStability(ctx)
    val similarity = Store.elevenLabsSimilarity(ctx)
    val style = Store.elevenLabsStyle(ctx)
    val speed = Store.elevenLabsSpeed(ctx)
    if (voiceId.isBlank()) {
      _lastTtsError.value = "ElevenLabs Voice ID অনুপস্থিত।"
      return false
    }
    return try {
      val payload =
        JSONObject()
          .put("text", cleanText)
          .put("model_id", modelId)
          .put(
            "voice_settings",
            JSONObject()
              .put("stability", stability.toDouble())
              .put("similarity_boost", similarity.toDouble())
              .put("style", style.toDouble())
              .put("speed", speed.toDouble()),
          )
      val req =
        Request.Builder()
          .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
          .addHeader("xi-api-key", apiKey)
          .addHeader("Accept", "audio/mpeg")
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()
      ttsHttpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          _lastTtsError.value = "ElevenLabs connection failed (HTTP ${resp.code})."
          _ttsStatusLabel.value = "ElevenLabs ব্যর্থ (HTTP ${resp.code})"
          return@use false
        }
        val audioBytes = resp.body?.bytes()
        if (audioBytes == null || audioBytes.isEmpty() || seq != speechSeq.get()) return@use false
        _ttsStatusLabel.value = "ElevenLabs TTS • $voiceId"
        playMp3Audio(ctx, audioBytes, seq, allowWhenMicMuted, cleanText)
      }
    } catch (e: Exception) {
      val safeMsg = LxrSecretRedactor.redactSecrets(e.message ?: "নেটওয়ার্ক ত্রুটি")
      _lastTtsError.value = "ElevenLabs connection failed: $safeMsg"
      false
    }
  }

  private fun playMp3Audio(
    ctx: Context,
    mp3Bytes: ByteArray,
    seq: Int,
    allowWhenMicMuted: Boolean,
    spokenTextHint: String = "",
  ): Boolean {
    if (seq != speechSeq.get() || (RiyaState.micMuted.value && !allowWhenMicMuted)) return false
    val tempFile = java.io.File(ctx.cacheDir, "lxr_eleven_${seq}.mp3")
    var visualizer: android.media.audiofx.Visualizer? = null
    return try {
      tempFile.writeBytes(mp3Bytes)
      val doneLatch = java.util.concurrent.CountDownLatch(1)
      val mp = android.media.MediaPlayer()
      synchronized(trackLock) {
        activeMediaPlayer = mp
      }
      mp.setDataSource(tempFile.absolutePath)
      mp.prepare()
      speakingStartedAtMs = System.currentTimeMillis()
      _isSpeaking.value = true
      RiyaState.liveReplyCaption.value = spokenTextHint.takeLast(140)
      LxrEdgeGlowAndPillOverlay.notifySpeakingStateChanged(ctx, true)
      mp.setOnCompletionListener { doneLatch.countDown() }
      mp.setOnErrorListener { _, _, _ ->
        doneLatch.countDown()
        true
      }
      mp.start()
      runCatching {
        val viz = android.media.audiofx.Visualizer(mp.audioSessionId)
        viz.captureSize = android.media.audiofx.Visualizer.getCaptureSizeRange()[1].coerceAtMost(256)
        viz.setDataCaptureListener(
          object : android.media.audiofx.Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(v: android.media.audiofx.Visualizer?, waveform: ByteArray?, samplingRate: Int) {
              if (waveform != null && seq == speechSeq.get() && mp.isPlaying) {
                LxrLipSyncEngine.onVisualizerWaveformFrame(waveform, spokenTextHint.takeLast(24))
              }
            }
            override fun onFftDataCapture(v: android.media.audiofx.Visualizer?, fft: ByteArray?, samplingRate: Int) {}
          },
          android.media.audiofx.Visualizer.getMaxCaptureRate() / 2,
          true,
          false,
        )
        viz.enabled = true
        visualizer = viz
      }
      while (doneLatch.count > 0 && seq == speechSeq.get() && (!RiyaState.micMuted.value || allowWhenMicMuted)) {
        doneLatch.await(150, TimeUnit.MILLISECONDS)
      }
      true
    } catch (e: Throwable) {
      _lastTtsError.value = "ElevenLabs playback error: ${e.message}"
      false
    } finally {
      runCatching {
        visualizer?.enabled = false
        visualizer?.release()
      }
      synchronized(trackLock) {
        runCatching {
          activeMediaPlayer?.stop()
          activeMediaPlayer?.release()
        }
        activeMediaPlayer = null
      }
      runCatching { tempFile.delete() }
      LxrLipSyncEngine.resetToRest()
      RiyaState.liveReplyCaption.value = ""
      _isSpeaking.value = false
      LxrEdgeGlowAndPillOverlay.notifySpeakingStateChanged(ctx, false)
    }
  }

  private fun trySpeakWithGeminiFlashTts(
    apiKey: String,
    voiceName: String,
    styleInstruction: String,
    cleanText: String,
    seq: Int,
    allowWhenMicMuted: Boolean,
  ): Boolean {
    val modelsToTry = listOf(Store.TTS_MODEL_ID, SECONDARY_CLOUD_TTS_MODEL_ID).distinct()
    val paceHint =
      when {
        currentRate <= 0.92f -> "Deliver in a calm, measured, slightly unhurried manner."
        currentRate >= 1.12f -> "Deliver briskly yet clearly."
        else -> "Deliver in a balanced, warm cadence."
      }
    val refCalibration =
      appCtx?.let { LxrReferenceVoiceAnalyzer.buildUnifiedVoiceCalibrationInstruction(it, voiceName, Store.TTS_MODEL_ID) }
        .orEmpty()
    val effectiveStyle = styleInstruction.ifBlank { DEFAULT_WARM_STYLE_INSTRUCTION_EN }
    val promptText =
      "$effectiveStyle $paceHint $refCalibration Match the emotional tone of the content naturally (warm joy and light smile for happy topics, tender caring softness for sad stories, respectful empathy when comforting Boss, expressive rhythm for poems or jokes). Do not read stage directions or bracket tags aloud. Speak in natural Bengali (Bangladesh, $TTS_LOCALE_CODE, encoding=$TTS_AUDIO_ENCODING, pitch=$TTS_DEFAULT_PITCH, rate=$TTS_DEFAULT_RATE): $cleanText"

    val payload =
      JSONObject()
        .put(
          "contents",
          JSONArray()
            .put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", promptText)))),
        )
        .put(
          "generationConfig",
          JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put(
              "speechConfig",
              JSONObject()
                .put(
                  "voiceConfig",
                  JSONObject()
                    .put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName)),
                ),
            ),
        )

    for (modelId in modelsToTry) {
      if (seq != speechSeq.get() || (RiyaState.micMuted.value && !allowWhenMicMuted)) return false
      try {
        val req =
          Request.Builder()
            .url(
              "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
            )
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        ttsHttpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) {
            Log.w(TAG, "LXR Cloud TTS ($modelId) HTTP ${resp.code}")
            return@use
          }
          val bodyStr = resp.body?.string() ?: return@use
          val root = JSONObject(bodyStr)
          val parts =
            root.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
              ?: return@use

          var b64Audio: String? = null
          var mimeType = "audio/L16;rate=24000"
          for (i in 0 until parts.length()) {
            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
            val data = inline.optString("data")
            if (data.isNotBlank()) {
              b64Audio = data
              mimeType = inline.optString("mimeType", mimeType)
              break
            }
          }
          if (b64Audio.isNullOrBlank() || seq != speechSeq.get()) return@use

          val pcmBytes = Base64.decode(b64Audio, Base64.DEFAULT)
          if (pcmBytes.isEmpty()) return@use
          val sampleRate = parseSampleRate(mimeType)
          _ttsStatusLabel.value = "${Store.TTS_MODEL_LABEL} • $voiceName (bn-BD)"
          return playPcmAudio(
            pcm = pcmBytes,
            sampleRate = sampleRate,
            channelCount = 1,
            seq = seq,
            allowWhenMicMuted = allowWhenMicMuted,
            spokenTextHint = cleanText,
          )
        }
      } catch (e: Exception) {
        Log.w(TAG, "LXR Cloud TTS ($modelId) attempt error: ${LxrSecretRedactor.redactSecrets(e.message ?: "")}")
      }
    }
    return false
  }

  private fun parseSampleRate(mimeType: String): Int {
    val m = Regex("rate=(\\d+)").find(mimeType)
    return m?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8000, 48000) ?: 24000
  }

  fun selectOutputAudioUsage(
    isBluetoothMicActive: Boolean,
    isBtCommOutputVerified: Boolean,
  ): Int =
    if (isBluetoothMicActive && isBtCommOutputVerified) AudioAttributes.USAGE_VOICE_COMMUNICATION
    else AudioAttributes.USAGE_MEDIA

  private fun findBluetoothOutputDevice(audioManager: AudioManager?): AudioDeviceInfo? {
    if (audioManager == null || Build.VERSION.SDK_INT < 23) return null
    val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull() ?: return null
    val preferTypes =
      buildList {
        if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
      }
    for (t in preferTypes) {
      outputs.firstOrNull { it.type == t }?.let { return it }
    }
    return null
  }

  private fun playPcmAudio(
    pcm: ByteArray,
    sampleRate: Int,
    channelCount: Int = 1,
    seq: Int,
    allowWhenMicMuted: Boolean = false,
    spokenTextHint: String = "",
  ): Boolean {
    if (seq != speechSeq.get()) return false
    if (RiyaState.micMuted.value && !allowWhenMicMuted) return false
    val ctx = appCtx
    if (ctx != null) {
      val effEq = LxrReferenceVoiceAnalyzer.computeEffectiveBandGainsDb(ctx)
      LxrReferenceVoiceAnalyzer.PcmThreeBandEqualizer(sampleRate).applyInPlace(
        pcm = pcm,
        len = pcm.size,
        lowGainDb = effEq.lowGainDb,
        midGainDb = effEq.midGainDb,
        highGainDb = effEq.highGainDb,
        warmthDrive = effEq.warmthDrive,
      )
    }
    val audioManager = ctx?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val usage =
      selectOutputAudioUsage(
        isBluetoothMicActive = RiyaState.isBluetoothMicActive.value,
        isBtCommOutputVerified = RiyaState.isBtCommOutputVerified.value,
      )
    val streamType =
      if (usage == AudioAttributes.USAGE_VOICE_COMMUNICATION) AudioManager.STREAM_VOICE_CALL
      else AudioManager.STREAM_MUSIC
    val streamVol = runCatching { audioManager?.getStreamVolume(streamType) ?: 1 }.getOrDefault(1)
    if (streamVol == 0) {
      _lastTtsError.value = "ফোনের ভলিউম মিউট (০) আছে বস — ভলিউম বাড়িয়ে নাও!"
      RiyaState.addLog("⚠️ সতর্কতা: অডিও স্ট্রিম ভলিউম ০ — সাউন্ড বাড়িয়ে নাও বস")
    }
    val channelMask =
      if (channelCount >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO

    val attrs =
      AudioAttributes.Builder()
        .setUsage(usage)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    // Preserve live session's continuous AudioFocus while Live is running so BT SCO routing never flickers
    val shouldManageStandaloneFocus = !RiyaState.running.value
    var focusRequest: AudioFocusRequest? = null
    try {
      if (audioManager != null && shouldManageStandaloneFocus) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          val req =
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
              .setAudioAttributes(attrs)
              .build()
          focusRequest = req
          audioManager.requestAudioFocus(req)
        } else {
          @Suppress("DEPRECATION")
          audioManager.requestAudioFocus(null, streamType, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
      }
    } catch (_: Throwable) {}

    var track: AudioTrack? = null
    var wroteAny = false
    try {
      val minBuf =
        AudioTrack.getMinBufferSize(
          sampleRate,
          channelMask,
          AudioFormat.ENCODING_PCM_16BIT,
        )
      if (minBuf <= 0) {
        _lastTtsError.value = "অডিও হার্ডওয়্যার বাফার প্রস্তুত নয়"
        _isSpeaking.value = false
        return false
      }
      track =
        AudioTrack.Builder()
          .setAudioAttributes(attrs)
          .setAudioFormat(
            AudioFormat.Builder()
              .setSampleRate(sampleRate)
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setChannelMask(channelMask)
              .build()
          )
          .setBufferSizeInBytes(maxOf(minBuf * 2, 16384))
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build()
      if (track.state != AudioTrack.STATE_INITIALIZED) {
        _lastTtsError.value = "AudioTrack চালু করা যায়নি"
        try { track.release() } catch (_: Throwable) {}
        _isSpeaking.value = false
        return false
      }

      synchronized(trackLock) {
        activeAudioTrack = track
        if (usage == AudioAttributes.USAGE_VOICE_COMMUNICATION && Build.VERSION.SDK_INT >= 23) {
          findBluetoothOutputDevice(audioManager)?.let { btDev ->
            runCatching { track.setPreferredDevice(btDev) }
          }
        }
        try {
          track.setVolume(AudioTrack.getMaxVolume())
        } catch (_: Throwable) {}
        try {
          val speed = (ctx?.let { Store.voiceSpeed(it) } ?: currentRate)
            .coerceIn(Store.MIN_VOICE_SPEED, Store.MAX_VOICE_SPEED)
          val pitch = ctx?.let { Store.effectiveVoicePitch(it) } ?: Store.DEFAULT_VOICE_PITCH
          track.playbackParams = PlaybackParams().setSpeed(speed).setPitch(pitch)
        } catch (_: Throwable) {}
        track.play()
      }

      if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
        _lastTtsError.value = "AudioTrack প্লেব্যাক শুরু করতে পারেনি"
        _isSpeaking.value = false
        return false
      }

      speakingStartedAtMs = System.currentTimeMillis()
      _isSpeaking.value = true
      if (spokenTextHint.isNotBlank()) {
        RiyaState.liveReplyCaption.value = spokenTextHint.takeLast(140)
      }
      ctx?.let { LxrEdgeGlowAndPillOverlay.notifySpeakingStateChanged(it, true) }

      var offset = 0
      val chunk = 1920
      while (offset < pcm.size && seq == speechSeq.get() && (!RiyaState.micMuted.value || allowWhenMicMuted)) {
        val len = minOf(chunk, pcm.size - offset)
        val written =
          synchronized(trackLock) {
            if (seq != speechSeq.get() || activeAudioTrack !== track || (RiyaState.micMuted.value && !allowWhenMicMuted)) -1
            else {
              try {
                track.write(pcm, offset, len)
              } catch (_: Throwable) {
                -1
              }
            }
          }
        if (written <= 0) break
        val sliceEnd = (offset + written).coerceAtMost(pcm.size)
        if (sliceEnd > offset) {
          val ratio = sliceEnd.toFloat() / pcm.size.toFloat().coerceAtLeast(1f)
          val hintIdx = (spokenTextHint.length * ratio).toInt().coerceIn(0, spokenTextHint.length)
          val hintSub = spokenTextHint.take(hintIdx).takeLast(16)
          LxrLipSyncEngine.onOutgoingPcmFrame(
            pcm = pcm,
            byteLength = sliceEnd - offset,
            sampleRateHz = sampleRate,
            recentTranscriptHint = hintSub,
            byteOffset = offset,
          )
        }
        wroteAny = true
        offset += written
      }
      return wroteAny
    } catch (e: Throwable) {
      Log.e(TAG, "Error playing LXR Cloud voice PCM audio", e)
      _lastTtsError.value = "ভয়েস প্লেব্যাক ত্রুটি: ${e.message}"
      return false
    } finally {
      synchronized(trackLock) {
        if (activeAudioTrack === track) activeAudioTrack = null
        try {
          track?.pause()
          track?.flush()
          track?.stop()
          track?.release()
        } catch (_: Throwable) {}
      }
      try {
        if (audioManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
          audioManager.abandonAudioFocusRequest(focusRequest)
        }
      } catch (_: Throwable) {}
      LxrLipSyncEngine.resetToRest()
      RiyaState.liveReplyCaption.value = ""
      _isSpeaking.value = false
      appCtx?.let { LxrEdgeGlowAndPillOverlay.notifySpeakingStateChanged(it, false) }
    }
  }

  private fun stopActivePlaybackOnly() {
    synchronized(trackLock) {
      try {
        activeAudioTrack?.pause()
        activeAudioTrack?.flush()
      } catch (_: Throwable) {}
      activeAudioTrack = null
      try {
        activeMediaPlayer?.stop()
        activeMediaPlayer?.release()
      } catch (_: Throwable) {}
      activeMediaPlayer = null
    }
  }

  fun stopSpeaking() {
    speechSeq.incrementAndGet()
    stopActivePlaybackOnly()
    LxrLipSyncEngine.resetToRest()
    RiyaState.liveReplyCaption.value = ""
    _isSpeaking.value = false
    appCtx?.let { LxrEdgeGlowAndPillOverlay.notifySpeakingStateChanged(it, false) }
  }

  fun shutdown() {
    speechSeq.incrementAndGet()
    stopActivePlaybackOnly()
    LxrLipSyncEngine.resetToRest()
    RiyaState.liveReplyCaption.value = ""
    _isSpeaking.value = false
    appCtx?.let { LxrEdgeGlowAndPillOverlay.notifySpeakingStateChanged(it, false) }
  }

  /**
   * Ensures LXR never identifies itself as an AI, removes robotic artifacts ("হিহি"),
   * removes accidental "Slide again to unlock" text, and enforces natural complete output.
   */
  fun validateAndNormalizeSpeechOutput(
    input: String,
    preserveAiTransparency: Boolean = false,
  ): String {
    var text = input
    text = text.replace(Regex("Slide\\s+again\\s+to\\s+unlock", RegexOption.IGNORE_CASE), "")
    if (!preserveAiTransparency) {
      text = text.replace(Regex("আমি\\s+(একটি|একজন)\\s+(কৃত্রিম\\s+বুদ্ধিমত্তা|এআই|AI(\\s+অ্যাসিস্ট্যান্ট|\\s+সহকারী)?)", RegexOption.IGNORE_CASE), "আমি LxR")
      text = text.replace(Regex("(?:I\\s+am|I'm)\\s+(?:an?\\s+)?(?:(?:large\\s+)?language\\s+model|AI(?:\\s+(?:assistant|language\\s+model))?|artificial\\s+intelligence)", RegexOption.IGNORE_CASE), "I am LxR")
      text = text.replace(Regex("(?:large\\s+)?language\\s+model", RegexOption.IGNORE_CASE), "LxR")
    }
    text = text.replace(Regex("(হিহি+|হি\\s+হি+|hehe+|he\\s+he+)", RegexOption.IGNORE_CASE), "হাহা")
    text = text.replace(Regex("\\bPriya\\b", RegexOption.IGNORE_CASE), "LXR--AI")
    text = text.replace(Regex("\\bRiya\\s*AI\\b", RegexOption.IGNORE_CASE), "LXR--AI")
    text = text.replace(Regex("\\bRiya\\b", RegexOption.IGNORE_CASE), "LXR--AI")
    text = text.replace("প্রিয়া", "এল এক্স আর")
    text = text.replace("রিয়া এআই", "এল এক্স আর")
    text = text.replace("রিয়া", "এল এক্স আর")
    // Strip Gemini TTS / stage performance cues like [thoughtful], [chuckles], [softly], [থেমে] before punctuation cleanup
    text = text.replace(Regex("\\[[\\p{L}\\p{M}0-9 _\\-:,/]{1,64}]"), " ")
    text = text.replace(Regex("[*#_`~>|\\[\\]{}]"), " ")
    return text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
  }

  /**
   * Normalizes text so Bengali TTS (Gemini 3.1 Flash TTS and Voice Studio) articulates every word clearly.
   */
  fun sanitizeForClearBengaliSpeech(
    input: String,
    preserveAiTransparency: Boolean = false,
  ): String {
    var text = validateAndNormalizeSpeechOutput(input, preserveAiTransparency = preserveAiTransparency)
    text = text.replace(Regex("\\bPriya\\b", RegexOption.IGNORE_CASE), "এল এক্স আর এ আই")
    text = text.replace(Regex("\\bRiya\\s*AI\\b", RegexOption.IGNORE_CASE), "এল এক্স আর এ আই")
    text = text.replace(Regex("\\bRiya\\b", RegexOption.IGNORE_CASE), "এল এক্স আর এ আই")
    text = text.replace("প্রিয়া", "এল এক্স আর এ আই")
    text = text.replace("রিয়া এআই", "এল এক্স আর এ আই")
    text = text.replace("রিয়া", "এল এক্স আর এ আই")

    text = text.replace(Regex("https?://\\S+"), "")
    text = text.replace(Regex("[*#_`~>|\\[\\]{}]"), " ")

    text =
      text.replace(
        Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\u2600-\\u27BF]"),
        " ",
      )

    val replacements =
      listOf(
        Regex("LXR[-\\s]*AI", RegexOption.IGNORE_CASE) to "এল এক্স আর এ আই",
        Regex("\\bLxR\\b", RegexOption.IGNORE_CASE) to "এল এক্স আর",
        Regex("\\bWhatsApp\\b", RegexOption.IGNORE_CASE) to "হোয়াটসঅ্যাপ",
        Regex("\\bimo\\b", RegexOption.IGNORE_CASE) to "ইমো",
        Regex("\\bMessenger\\b", RegexOption.IGNORE_CASE) to "মেসেঞ্জার",
        Regex("\\bInfinix Hot 60 Pro\\+?\\b", RegexOption.IGNORE_CASE) to "ইনফিনিক্স হট সিক্সটি প্রো প্লাস",
        Regex("\\bInfinix\\b", RegexOption.IGNORE_CASE) to "ইনফিনিক্স",
        Regex("\\bAndroid 16\\b", RegexOption.IGNORE_CASE) to "অ্যান্ড্রয়েড ষোলো",
        Regex("\\bAccessibility\\b", RegexOption.IGNORE_CASE) to "অ্যাক্সেসিবিলিটি",
        Regex("\\bNotification\\b", RegexOption.IGNORE_CASE) to "নোটিফিকেশন",
        Regex("\\bAuto[- ]?Reply\\b", RegexOption.IGNORE_CASE) to "অটো রিপ্লাই",
        Regex("\\bTasks?\\b", RegexOption.IGNORE_CASE) to "টাস্ক",
        Regex("\\bSettings\\b", RegexOption.IGNORE_CASE) to "সেটিংস",
        Regex("\\bSearch\\b", RegexOption.IGNORE_CASE) to "সার্চ",
        Regex("\\bSend\\b", RegexOption.IGNORE_CASE) to "সেন্ড",
        Regex("\\bEmoji\\b", RegexOption.IGNORE_CASE) to "ইমোজি",
        Regex("\\bBluetooth\\b", RegexOption.IGNORE_CASE) to "ব্লুটুথ",
        Regex("\\bBoss\\b", RegexOption.IGNORE_CASE) to "বস",
      )
    for ((pattern, replacement) in replacements) {
      text = text.replace(pattern, replacement)
    }

    text = text.replace(Regex("\\s+"), " ").trim()
    return text
  }
}
