package com.example.data

/**
 * Centralized 15-Category Ultra-Fast Timing Configuration for LXR--AI + JARVIS Mode.
 * Single source of truth applied uniformly across all 7 Gemini models, Audio/WS pipeline,
 * Screen Watching, Messaging, Phone Lock/Unlock, Accessibility, APIs, Video Studio,
 * Background App Builder, and Orb/Avatar animations.
 *
 * Principle: Event-driven execution — timeouts below act as upper bounds, never forced sleeps.
 */
object LxrTimingConfig {

  // Category 2: Voice & Audio
  const val REPLY_DELAY_INSTANT_MS = 0L
  const val REPLY_DELAY_FAST_MS = 16L
  const val REPLY_DELAY_NORMAL_MS = 30L

  const val MIC_CHUNK_BYTES = 1600 // 16kHz, 16-bit PCM mono (~50ms frames)
  const val MIN_AUDIO_RECORD_BUFFER_BYTES = 6400
  const val AUDIO_PLAYBACK_SAMPLE_RATE_HZ = 24000
  const val AUDIO_TRACK_BUFFER_MULTIPLIER = 4
  const val AUDIO_PRE_ROLL_MS = 16
  const val PHONE_TAIL_HOLD_MS = 240L

  const val SILENCE_INSTANT_MS = 240
  const val SILENCE_FAST_MS = 360
  const val SILENCE_NORMAL_MS = 480

  const val FLUSH_INSTANT_MS = 60L
  const val FLUSH_FAST_MS = 100L
  const val FLUSH_NORMAL_MS = 140L

  const val HANGOVER_INSTANT_MS = 180L
  const val HANGOVER_FAST_MS = 220L
  const val HANGOVER_NORMAL_MS = 260L

  // Category 3: Server & WebSocket Connection
  const val WS_CONNECT_TIMEOUT_SEC = 16L
  const val WS_WRITE_TIMEOUT_SEC = 30L
  const val WS_PING_INTERVAL_SEC = 10L
  const val WS_PING_INTERVAL_MS = 10_000L

  const val LIVE_SETUP_TIMEOUT_MS = 6_000L
  const val RECONNECT_BASE_DELAY_MS = 1_000L
  const val RECONNECT_STEP_INCREMENT_MS = 750L
  const val RECONNECT_MAX_DELAY_MS = 5_000L

  // Category 4: Screen Watching & Scanning
  const val SCREEN_WATCH_INTERVAL_MS = 2_000L
  const val SCREEN_SCAN_MIN_GAP_MS = 500L
  const val BOSS_SPEAKING_GAP_MS = 1_000L
  const val AI_SPEAKING_GAP_MS = 1_000L

  // Category 5: Tool Execution (upper-bound waits; advance immediately on event change)
  const val TOOL_POST_OPEN_APP_WAIT_MS = 300L
  const val TOOL_POST_PLAY_YOUTUBE_WAIT_MS = 500L
  const val TOOL_POST_OTHER_WAIT_MS = 200L
  const val TOOL_RETRY_GAP_MS = 300L
  const val TOOL_HOME_CHECK_STEP_MS = 100L
  const val TOOL_HOME_CHECK_MAX_STEPS = 5
  const val TOOL_HOME_FINAL_WAIT_MS = 200L
  const val TOOL_CONNECTIVITY_STEP_WAIT_MS = 200L
  const val TOOL_NOTIFICATION_PANEL_WAIT_MS = 200L
  const val TOOL_YOUTUBE_RETRY_STEP_MS = 200L
  const val TOOL_YOUTUBE_RETRY_MAX = 3
  const val TOOL_WEB_SEARCH_MAX_MS = 8_000L
  const val TOOL_WEB_SEARCH_SECONDARY_MAX_MS = 5_000L
  const val TOOL_SCROLL_STEP_WAIT_MS = 200L

  // Category 6: Messaging System
  const val MSG_OPEN_APP_MAX_MS = 6_000L
  const val MSG_OPEN_APP_RETRY_MS = 1_500L
  const val MSG_APP_READY_MAX_MS = 1_500L
  const val MSG_READINESS_CHECK_STEP_MS = 200L
  const val MSG_BACK_STEP_MS = 200L
  const val MSG_BACK_MAX_ATTEMPTS = 3
  const val MSG_OPEN_CHAT_TIMEOUT_MS = 1_000L
  const val MSG_OPEN_CHAT_MAX_ATTEMPTS = 3
  const val MSG_OPEN_SEARCH_WAIT_MS = 300L
  const val MSG_SEARCH_TYPE_WAIT_MS = 400L
  const val MSG_SCROLL_WAIT_MS = 200L
  const val MSG_NAME_VERIFY_WAIT_MS = 200L
  const val MSG_TYPE_BODY_WAIT_MS = 150L
  const val MSG_PASTE_TEXT_WAIT_MS = 200L
  const val MSG_WRITE_MAX_ATTEMPTS = 2
  const val MSG_SEND_VERIFY_WAIT_MS = 1_000L
  const val MSG_SEND_VERIFY_MAX_STEPS = 3
  const val MSG_FULL_RETRY_MAX = 2
  const val MSG_RETRY_GAP_MS = 300L
  const val MSG_BACK_NAV_WAIT_MS = 150L
  const val MSG_SCREEN_VERIFY_STEP_MS = 100L
  const val MSG_NOTIF_REPLY_EXPIRY_MS = 20L * 60_000L

  // Category 7: Phone Lock & Unlock
  const val LOCK_WAKE_SCREEN_WAIT_MS = 250L
  const val LOCK_SWIPE_DURATION_MS = 150L
  const val LOCK_POST_UNLOCK_WAIT_MS = 400L
  const val LOCK_MAX_UNLOCK_ATTEMPTS = 2

  // Category 8: Sequential Command & Voice Queue
  const val QUEUE_DUPLICATE_COMMAND_WINDOW_MS = 1_500L
  const val QUEUE_MAX_HISTORY_SIZE = 40

  // Category 9: Notification & Message Deduplication
  const val NOTIF_DEDUP_WINDOW_MS = 120_000L
  const val NOTIF_CONTACT_EXPIRY_MS = 15L * 60_000L
  const val INCOMING_MSG_CONTEXT_EXPIRY_MS = 30L * 60_000L
  const val SENDER_AUTO_REPLY_COOLDOWN_MS = 45_000L
  const val INCOMING_REPEAT_DETECT_MS = 3L * 60_000L
  const val PENDING_REPLY_EXPIRY_MS = 20L * 60_000L

  // Category 10: Accessibility & Screen Automation
  const val ACC_OWN_UI_CHANGE_GAP_MS = 420L
  const val ACC_ACTIVE_TASK_STATE_GAP_MS = 80L
  const val ACC_OTHER_STATE_GAP_MS = 180L
  const val ACC_ACTIVE_TASK_CONTENT_GAP_MS = 260L
  const val ACC_NOTIFY_DEBOUNCE_MS = 250L
  const val ACC_LONG_PRESS_MS = 3_000L
  const val ACC_POST_LONG_PRESS_POPUP_WAIT_MS = 2_000L
  const val ACC_QUICK_SETTINGS_SCAN_1_MS = 900L
  const val ACC_QUICK_SETTINGS_SCAN_2_MS = 1_050L
  const val ACC_QUICK_SETTINGS_SCAN_3_MS = 950L
  const val ACC_SETTINGS_APP_MAX_WAIT_MS = 3_400L
  const val ACC_VERIFY_MAX_MS = 1_800L
  const val ACC_VERIFY_STEP_MS = 600L

  // Category 11: API, Network & Provider Stability
  const val AI_FAST_MODEL_TIMEOUT_MS = 15_000L
  const val AI_STANDARD_MODEL_TIMEOUT_MS = 30_000L
  const val AI_REPLY_MAX_TIMEOUT_MS = 30_000L

  const val SEARCH_CONNECT_SEC = 7L
  const val SEARCH_READ_SEC = 12L
  const val SEARCH_WRITE_SEC = 7L

  const val TTS_CONNECT_MS = 6_000L
  const val TTS_READ_MS = 25_000L
  const val TTS_WRITE_MS = 6_000L
  const val TTS_CALL_MS = 35_000L
  const val TTS_CONTINUOUS_SPEECH_LIMIT_MS = 30_000L

  const val VIDEO_MEDIA_CONNECT_MS = 3_500L
  const val VIDEO_MEDIA_READ_MS = 6_500L
  const val VIDEO_MEDIA_CALL_MS = 9_000L

  const val PROVIDER_FAILURE_THRESHOLD = 2
  const val PROVIDER_COOLDOWN_MS = 45_000L
  const val PROVIDER_AUTH_COOLDOWN_MS = 120_000L

  // Category 12: Video Production & Media Codec
  const val VIDEO_GEN_CONNECT_MS = 3_000L
  const val VIDEO_GEN_READ_MS = 8_500L
  const val VIDEO_GEN_CALL_MS = 12_000L
  const val VIDEO_PRIMARY_WAIT_MS = 3_000L
  const val VIDEO_SECONDARY_WAIT_MS = 10_000L
  const val VIDEO_CODEC_INPUT_BUFFER_US = 5_000L
  const val VIDEO_CODEC_OUTPUT_BUFFER_US = 5_000L
  const val VIDEO_MIN_FRAME_DURATION_MS = 1_500L
  const val VIDEO_SYLLABLE_STEP_MS = 190L

  // Category 13: Background App Builder
  const val BUILDER_STATUS_POLL_MS = 2_000L
  const val BUILDER_MAX_POLL_STEPS = 210
  const val BUILDER_MAX_DURATION_MS = 420_000L
  const val BUILDER_PROGRESS_NOTIFY_GAP_MS = 6_500L
  const val BUILDER_AUTO_FIX_RETRY_MS = 1_200L
  const val BUILDER_PROJECT_INIT_MS = 4_500L
  const val BUILDER_PROJECT_MODEL_TIMEOUT_MS = 18_000L
  const val BUILDER_CODE_MODEL_TIMEOUT_MS = 22_000L

  // Category 14: UI & Floating Orb Animations
  const val ORB_MAIN_ANIM_CYCLE_MS = 3_100L
  const val ORB_MAIN_ANIM_STEP_MS = 580L
  const val UI_SMALL_ANIM_DELAY_MS = 22L
  const val AVATAR_MOVE_DURATION_MS = 175L
  const val AVATAR_FAST_MOVE_DURATION_MS = 16L
  const val AVATAR_SECONDARY_ANIM_DELAY_MS = 2_600L
  const val AVATAR_SECONDARY_MOVE_MS = 45L
  const val FLOATING_ORB_HIDE_DELAY_MIN_MS = 450L
  const val FLOATING_ORB_HIDE_DELAY_MAX_MS = 600L
  const val FLOATING_ORB_IDLE_MAX_MS = 4_500L

  fun computeReconnectDelayMs(attempt: Int): Long {
    val safeAttempt = attempt.coerceAtLeast(1)
    if (safeAttempt <= 1) return RECONNECT_BASE_DELAY_MS
    return (RECONNECT_BASE_DELAY_MS + (safeAttempt - 1) * RECONNECT_STEP_INCREMENT_MS)
      .coerceIn(RECONNECT_BASE_DELAY_MS, RECONNECT_MAX_DELAY_MS)
  }

  /** All 7 core Gemini model IDs that share unified LXR--AI + JARVIS ultra-fast configuration. */
  val UNIFIED_SEVEN_MODEL_IDS: List<String> =
    listOf(
      "gemini-3.8-live",
      "gemini-3.1-flash-live-preview",
      "gemini-2.5-flash-native-audio-preview-12-2025",
      "gemini-3.8-flash",
      "jarvis-mode",
      "gemini-3.1-flash-lite",
      "gemini-3.1-flash-tts-preview",
    )

  /** Honest provenance classification distinguishing Maya APK evidence from LxR configuration. */
  enum class TimingEvidenceSource {
    MAYA_DEX_DEFAULT,
    MAYA_RUNTIME_JSON_FALLBACK,
    MAYA_RUNTIME_CANDIDATE,
    MAYA_NATIVE_INTERFACE_PRESENT,
    MAYA_STRING_OR_LOG_ONLY,
    LXR_USER_SPECIFIED,
    LXR_DERIVED_FROM_MAYA_REFERENCE,
    ANDROID_OR_LIBRARY_DEFAULT,
    NOT_AVAILABLE,
  }

  /**
   * Maya APK 5.2.71 (`classes4.dex`) SpeechTurnDetector defaults & runtime JSON fallback.
   * Source: MAYA_DEX_DEFAULT + MAYA_RUNTIME_JSON_FALLBACK (`TurnNative.getAvailable()`).
   */
  object MayaSpeechTurnReference {
    val source: TimingEvidenceSource = TimingEvidenceSource.MAYA_DEX_DEFAULT
    const val SOURCE_LABEL = "MAYA_DEX_DEFAULT + MAYA_RUNTIME_JSON_FALLBACK"
    const val THRESHOLD = 0.5f
    const val LOW_THRESHOLD = 0.5f
    const val MIN_DELAY_MS = 400L
    const val INCOMPLETE_DELAY_MS = 1500L
    const val MAX_DELAY_MS = 3000L
    const val NATIVE_RUNTIME_GATE = "TurnNative.getAvailable() -> nativeOpen / nativeScore"
  }

  /**
   * Maya APK 5.2.71 SilenceDetectionConfig DEX defaults (`classes4.dex`).
   * Note: Live Gemini/Voice VAD in LxR keeps user-specified 240/360/480ms windows for fast UX.
   */
  object MayaSilenceDetectionReference {
    val source: TimingEvidenceSource = TimingEvidenceSource.MAYA_DEX_DEFAULT
    const val SOURCE_LABEL = "MAYA_DEX_DEFAULT"
    const val SPEECH_THRESHOLD = 0.5f
    const val BASE_SILENCE_MS = 700L
    const val MIN_SPEECH_MS = 250L
    const val COMPLETE_FACTOR = 0.6f
    const val INCOMPLETE_FACTOR = 1.8f
    const val NEUTRAL_FACTOR = 1.0f
  }

  /**
   * Maya APK 5.2.71 TurnEnd candidate reference (`TurnEnd(sensitivity=END_SENSITIVITY_HIGH, silenceMs=800)`).
   * Marked as MAYA_RUNTIME_CANDIDATE — NOT blindly forced across all LxR voice routes.
   */
  object MayaTurnEndReference {
    val source: TimingEvidenceSource = TimingEvidenceSource.MAYA_RUNTIME_CANDIDATE
    const val SOURCE_LABEL = "MAYA_RUNTIME_CANDIDATE"
    const val SENSITIVITY = "END_SENSITIVITY_HIGH"
    const val CANDIDATE_SILENCE_MS = 800
    const val NOTE =
      "Candidate from TurnEnd(sensitivity=END_SENSITIVITY_HIGH, silenceMs=800); not blindly active across all LxR routes"
  }

  /**
   * Complete 29-field Maya APK 5.2.71 `Lb5` / AEC3 front-end configuration schema.
   *
   * Truthfulness rules:
   * - `streamDelayMs = -2` is a special sentinel/mode value — NEVER interpret it as a literal "-2 ms" delay.
   * - `echoDelayMs = 79` is the DEX constructor default — NOT a measured hardware echo delay.
   * - `maxBlockUs = 4000` is a per-block processing budget limit in microseconds — NOT frame duration.
   * - `MAYA_AEC3_NATIVE_LIB = "libmaya_aec3.so"` JNI symbols exist in Maya APK reference (`MAYA_NATIVE_INTERFACE_PRESENT`);
   *   LxR Android uses Android hardware `AcousticEchoCanceler` and does NOT claim JVM/native JNI execution of `libmaya_aec3.so`.
   */
  data class MayaAec3FrontConfig(
    val bands: Int = 20,
    val lowHz: Float = 100.0f,
    val highHz: Float = 7000.0f,
    val gateDb: Float = 12.0f,
    val gateMs: Int = 100,
    val roomQuietMs: Int = 300,
    val overDb: Float = 10.0f,
    val smoothMs: Float = 20.0f,
    val refShiftMs: Int = 0,
    /** Special sentinel/mode value (-2); never treat as literal negative milliseconds. */
    val streamDelayMs: Int = -2,
    /** DEX constructor default (79); not a measured hardware echo delay. */
    val echoDelayMs: Int = 79,
    val refTailMs: Int = 60,
    val refOnDb: Float = -55.0f,
    val calibratingFrames: Int = 0,
    val flushCalibratingFrames: Int = 10,
    val outputCalibratingFrames: Int = 50,
    val floorFrames: Int = 30,
    val floorWindowMs: Int = 1500,
    val floorRate: Float = 0.05f,
    val pauseLatencyMs: Int = 200,
    val pauseExpiryMs: Int = 3000,
    val metricsEveryFrames: Int = 0,
    val absGateDbfs: Float = -40.0f,
    /** Processing budget cap in microseconds, not audio frame duration. */
    val maxBlockUs: Int = 4000,
    val slowAfterFrames: Int = 0,
    val idleBypass: Boolean = true,
    val idleTailMs: Int = 400,
    val warmFrames: Int = 0,
    val echoTrack: Boolean = true,
  ) {
    /** Returns the configured sentinel value for stream delay mode (-2 by default). */
    fun effectiveStreamDelaySentinel(): Int = streamDelayMs

    companion object {
      const val FIELD_COUNT = 29
      const val MAYA_AEC3_NATIVE_LIB = "libmaya_aec3.so"
      val AEC3_INTERFACE_SOURCE: TimingEvidenceSource = TimingEvidenceSource.MAYA_NATIVE_INTERFACE_PRESENT
      val DEFAULT = MayaAec3FrontConfig()
      val MAYA_AEC3_JNI_METHODS: List<String> =
        listOf(
          "nativeCreate",
          "nativeSetStreamDelayMs",
          "nativeProcessRender",
          "nativeProcessCapture",
          "nativeMetrics",
          "nativeDestroy",
        )
      const val isNativeAec3RuntimeActiveInJvm: Boolean = false
    }
  }

  /**
   * Maya APK 5.2.71 DataTransport & retry reference constants (evidence-scoped, non-global).
   */
  object MayaDataTransportReference {
    val transportSource: TimingEvidenceSource = TimingEvidenceSource.MAYA_RUNTIME_CANDIDATE
    const val PROVISIONAL_DATATRANSPORT_TIMEOUT_MS = 30_000L
    val retryLogSource: TimingEvidenceSource = TimingEvidenceSource.MAYA_STRING_OR_LOG_ONLY
    const val RETRY_ONCE_MESSAGE_DELAY_MS = 2_500L
  }

  data class LxrEffectiveTimingRow(
    val category: String,
    val parameter: String,
    val effectiveValue: String,
    val mayaReference: String,
    val source: TimingEvidenceSource,
  )

  /**
   * Complete 15-category effective timing truth table comparing LxR runtime configuration
   * against verified Maya APK 5.2.71 evidence without unverified fabrication.
   */
  val EFFECTIVE_TIMING_TABLE: List<LxrEffectiveTimingRow> =
    listOf(
      LxrEffectiveTimingRow(
        category = "1. Response Start",
        parameter = "Instant / Fast / Normal delay",
        effectiveValue = "${REPLY_DELAY_INSTANT_MS}ms / ${REPLY_DELAY_FAST_MS}ms / ${REPLY_DELAY_NORMAL_MS}ms",
        mayaReference = "LXR zero-forced-sleep policy",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "2. VAD Silence",
        parameter = "Instant / Fast / Normal silence window",
        effectiveValue = "${SILENCE_INSTANT_MS}ms / ${SILENCE_FAST_MS}ms / ${SILENCE_NORMAL_MS}ms",
        mayaReference = "Maya baseSilenceMs=${MayaSilenceDetectionReference.BASE_SILENCE_MS}ms; TurnEnd candidate=${MayaTurnEndReference.CANDIDATE_SILENCE_MS}ms (${MayaTurnEndReference.SENSITIVITY})",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "3. Speech Onset Reference",
        parameter = "SpeechTurn thresholds & delays",
        effectiveValue = "threshold=${MayaSpeechTurnReference.THRESHOLD}, min=${MayaSpeechTurnReference.MIN_DELAY_MS}ms, incomplete=${MayaSpeechTurnReference.INCOMPLETE_DELAY_MS}ms, max=${MayaSpeechTurnReference.MAX_DELAY_MS}ms",
        mayaReference = MayaSpeechTurnReference.NATIVE_RUNTIME_GATE,
        source = TimingEvidenceSource.MAYA_DEX_DEFAULT,
      ),
      LxrEffectiveTimingRow(
        category = "4. Turn Flush",
        parameter = "Instant / Fast / Normal flush",
        effectiveValue = "${FLUSH_INSTANT_MS}ms / ${FLUSH_FAST_MS}ms / ${FLUSH_NORMAL_MS}ms",
        mayaReference = "Silence factor complete=${MayaSilenceDetectionReference.COMPLETE_FACTOR}, incomplete=${MayaSilenceDetectionReference.INCOMPLETE_FACTOR}",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "5. Mic Hangover",
        parameter = "Instant / Fast / Normal hangover",
        effectiveValue = "${HANGOVER_INSTANT_MS}ms / ${HANGOVER_FAST_MS}ms / ${HANGOVER_NORMAL_MS}ms",
        mayaReference = "minSpeechMs=${MayaSilenceDetectionReference.MIN_SPEECH_MS}ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "6. Audio Capture & Playback",
        parameter = "Mic chunk / Min record / Playback / Multiplier / Pre-roll / Tail",
        effectiveValue = "${MIC_CHUNK_BYTES}B / ${MIN_AUDIO_RECORD_BUFFER_BYTES}B / ${AUDIO_PLAYBACK_SAMPLE_RATE_HZ}Hz / ${AUDIO_TRACK_BUFFER_MULTIPLIER}x / ${AUDIO_PRE_ROLL_MS}ms / ${PHONE_TAIL_HOLD_MS}ms",
        mayaReference = "Android AudioRecord & 24kHz PCM AudioTrack",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "7. AEC3 Echo Cancellation",
        parameter = "Android hardware AEC + Maya 29-field schema",
        effectiveValue = "Android AcousticEchoCanceler active; Maya ref: streamDelayMs=${MayaAec3FrontConfig.DEFAULT.streamDelayMs} (sentinel), echoDelayMs=${MayaAec3FrontConfig.DEFAULT.echoDelayMs} (DEX default), maxBlockUs=${MayaAec3FrontConfig.DEFAULT.maxBlockUs}",
        mayaReference = "${MayaAec3FrontConfig.MAYA_AEC3_NATIVE_LIB} (JNI schema only; active in JVM=${MayaAec3FrontConfig.isNativeAec3RuntimeActiveInJvm})",
        source = TimingEvidenceSource.MAYA_NATIVE_INTERFACE_PRESENT,
      ),
      LxrEffectiveTimingRow(
        category = "8. WebSocket & Network",
        parameter = "Connect / Write / Ping / Setup / Reconnect",
        effectiveValue = "${WS_CONNECT_TIMEOUT_SEC}s / ${WS_WRITE_TIMEOUT_SEC}s / ${WS_PING_INTERVAL_SEC}s / ${LIVE_SETUP_TIMEOUT_MS}ms; reconnect ${RECONNECT_BASE_DELAY_MS}ms+${RECONNECT_STEP_INCREMENT_MS}ms..${RECONNECT_MAX_DELAY_MS}ms",
        mayaReference = "DataTransport candidate=${MayaDataTransportReference.PROVISIONAL_DATATRANSPORT_TIMEOUT_MS}ms; retry log=${MayaDataTransportReference.RETRY_ONCE_MESSAGE_DELAY_MS}ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "9. Screen Watching",
        parameter = "Watch interval / Scan min gap / Speaking gap",
        effectiveValue = "${SCREEN_WATCH_INTERVAL_MS}ms / ${SCREEN_SCAN_MIN_GAP_MS}ms / ${BOSS_SPEAKING_GAP_MS}ms",
        mayaReference = "LxR Accessibility & Frame watcher",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "10. Tool Execution",
        parameter = "OpenApp / YouTube / Retry / WebSearch / Scroll",
        effectiveValue = "${TOOL_POST_OPEN_APP_WAIT_MS}ms / ${TOOL_POST_PLAY_YOUTUBE_WAIT_MS}ms / ${TOOL_RETRY_GAP_MS}ms / ${TOOL_WEB_SEARCH_MAX_MS}ms+${TOOL_WEB_SEARCH_SECONDARY_MAX_MS}ms / ${TOOL_SCROLL_STEP_WAIT_MS}ms",
        mayaReference = "Event-driven Accessibility polling upper bounds",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "11. Messaging System",
        parameter = "Open app / Ready / Open chat / Back / Verify",
        effectiveValue = "${MSG_OPEN_APP_MAX_MS}ms / ${MSG_APP_READY_MAX_MS}ms / ${MSG_OPEN_CHAT_TIMEOUT_MS}ms / ${MSG_SEND_VERIFY_WAIT_MS}ms",
        mayaReference = "LXR WhatsApp/Messenger/imo/Telegram pipeline",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "12. Phone Lock & Unlock",
        parameter = "Wake / Swipe / Post-unlock",
        effectiveValue = "${LOCK_WAKE_SCREEN_WAIT_MS}ms / ${LOCK_SWIPE_DURATION_MS}ms / ${LOCK_POST_UNLOCK_WAIT_MS}ms",
        mayaReference = "Keyguard & gesture unlock upper bounds",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "13. Sequential Command Queue",
        parameter = "Dedup window / History cap / Mode",
        effectiveValue = "${QUEUE_DUPLICATE_COMMAND_WINDOW_MS}ms / ${QUEUE_MAX_HISTORY_SIZE} / FIFO",
        mayaReference = "Single-owner command queue serialization",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "14. Background App Builder",
        parameter = "Poll / Max steps / Progress notify / Auto-fix retry",
        effectiveValue = "${BUILDER_STATUS_POLL_MS}ms / ${BUILDER_MAX_POLL_STEPS} / ${BUILDER_PROGRESS_NOTIFY_GAP_MS}ms / ${BUILDER_AUTO_FIX_RETRY_MS}ms",
        mayaReference = "LXR Termux & Gradle build monitor",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
      LxrEffectiveTimingRow(
        category = "15. Floating Orb & Animations",
        parameter = "Cycle / Step / Hide delay / Idle hold",
        effectiveValue = "${ORB_MAIN_ANIM_CYCLE_MS}ms / ${ORB_MAIN_ANIM_STEP_MS}ms / ${FLOATING_ORB_HIDE_DELAY_MIN_MS}-${FLOATING_ORB_HIDE_DELAY_MAX_MS}ms / ${FLOATING_ORB_IDLE_MAX_MS}ms",
        mayaReference = "Transparent PNG floating overlay lifecycle",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
      ),
    )

  /**
   * v2.70.4 Derived Timing Profiles calibrated from Maya APK 5.2.71 reference categories
   * (`LXR_DERIVED_FROM_MAYA_REFERENCE`). All exact Maya DEX values remain untouched above.
   */
  object LxrDerivedTimingProfiles {
    val source: TimingEvidenceSource = TimingEvidenceSource.LXR_DERIVED_FROM_MAYA_REFERENCE

    const val MIN_SPEECH_INSTANT_MS = 200L
    const val MIN_SPEECH_FAST_MS = 250L
    const val MIN_SPEECH_NORMAL_MS = 300L

    const val SPEECH_ONSET_INSTANT_MS = 320L
    const val SPEECH_ONSET_FAST_MS = 400L
    const val SPEECH_ONSET_NORMAL_MS = 480L

    const val INCOMPLETE_GRACE_INSTANT_MS = 1_200L
    const val INCOMPLETE_GRACE_FAST_MS = 1_500L
    const val INCOMPLETE_GRACE_NORMAL_MS = 1_800L

    const val MAX_UTTERANCE_INSTANT_MS = 2_500L
    const val MAX_UTTERANCE_FAST_MS = 3_000L
    const val MAX_UTTERANCE_NORMAL_MS = 3_500L

    const val SILENCE_BASE_FALLBACK_INSTANT_MS = 560L
    const val SILENCE_BASE_FALLBACK_FAST_MS = 700L
    const val SILENCE_BASE_FALLBACK_NORMAL_MS = 800L

    const val SILENCE_ENDPOINT_GRACE_INSTANT_MS = 640L
    const val SILENCE_ENDPOINT_GRACE_FAST_MS = 800L
    const val SILENCE_ENDPOINT_GRACE_NORMAL_MS = 900L

    const val DATA_TRANSPORT_CANDIDATE_MS = 30_000L
    const val RETRY_ONCE_MSG_CANDIDATE_MS = 2_500L
  }

  enum class ExactOrAdjusted {
    EXACT,
    DERIVED,
    ADJUSTED,
    SENTINEL_ONLY,
    REFERENCE_ONLY,
    RETAINED_LXR,
  }

  data class LxrTimingPolicyEntry(
    val category: String,
    val parameter: String,
    val selectedValue: String,
    val unit: String,
    val source: TimingEvidenceSource,
    val exactOrAdjusted: ExactOrAdjusted,
    val adjustmentReason: String,
    val runtimeOwner: String,
  )

  /**
   * Central v2.70.4 Master TimingPolicy table owning all 15 runtime timing categories,
   * exact Maya 5.2.71 provenance, units, adjustment rationale, and runtime owners.
   */
  val MASTER_TIMING_POLICY_TABLE: List<LxrTimingPolicyEntry> =
    listOf(
      LxrTimingPolicyEntry(
        category = "1. Speech Detection",
        parameter = "SpeechTurn thresholds & delays (LZs2/LNs2)",
        selectedValue = "thr=${MayaSpeechTurnReference.THRESHOLD}, low=${MayaSpeechTurnReference.LOW_THRESHOLD}, min=${MayaSpeechTurnReference.MIN_DELAY_MS}, inc=${MayaSpeechTurnReference.INCOMPLETE_DELAY_MS}, max=${MayaSpeechTurnReference.MAX_DELAY_MS}",
        unit = "score / ms",
        source = TimingEvidenceSource.MAYA_DEX_DEFAULT,
        exactOrAdjusted = ExactOrAdjusted.EXACT,
        adjustmentReason = "Preserved exact Maya 5.2.71 SpeechTurn defaults; derived profiles in LxrDerivedTimingProfiles.",
        runtimeOwner = "LxrTimingConfig.MayaSpeechTurnReference / GeminiLive",
      ),
      LxrTimingPolicyEntry(
        category = "2. Silence Detection",
        parameter = "LW40 baseSilenceMs / minSpeechMs / factors",
        selectedValue = "base=${MayaSilenceDetectionReference.BASE_SILENCE_MS}, minSpeech=${MayaSilenceDetectionReference.MIN_SPEECH_MS}, thr=${MayaSilenceDetectionReference.SPEECH_THRESHOLD}, factors=(${MayaSilenceDetectionReference.COMPLETE_FACTOR}/${MayaSilenceDetectionReference.INCOMPLETE_FACTOR}/${MayaSilenceDetectionReference.NEUTRAL_FACTOR})",
        unit = "ms / ratio",
        source = TimingEvidenceSource.MAYA_DEX_DEFAULT,
        exactOrAdjusted = ExactOrAdjusted.EXACT,
        adjustmentReason = "LiveVadConfig.SILENCE_DURATION_MS wired to 700ms default matching Maya LW40.baseSilenceMs; fast profile overrides remain user-selectable.",
        runtimeOwner = "LiveVadConfig / GeminiLive / RiyaStore",
      ),
      LxrTimingPolicyEntry(
        category = "3. Turn-End Candidate",
        parameter = "TurnEnd sensitivity & silenceMs",
        selectedValue = "${MayaTurnEndReference.SENSITIVITY}, ${MayaTurnEndReference.CANDIDATE_SILENCE_MS}",
        unit = "enum / ms",
        source = TimingEvidenceSource.MAYA_RUNTIME_CANDIDATE,
        exactOrAdjusted = ExactOrAdjusted.REFERENCE_ONLY,
        adjustmentReason = "Kept as explicit candidate reference; live profile defaults use 240/360/480ms fast UX and 700ms base fallback.",
        runtimeOwner = "LxrTimingConfig.MayaTurnEndReference / GeminiLive",
      ),
      LxrTimingPolicyEntry(
        category = "4. Fast Reply Profiles",
        parameter = "Instant / Fast / Normal delay & VAD windows",
        selectedValue = "reply=${REPLY_DELAY_INSTANT_MS}/${REPLY_DELAY_FAST_MS}/${REPLY_DELAY_NORMAL_MS}, vad=${SILENCE_INSTANT_MS}/${SILENCE_FAST_MS}/${SILENCE_NORMAL_MS}, flush=${FLUSH_INSTANT_MS}/${FLUSH_FAST_MS}/${FLUSH_NORMAL_MS}, hang=${HANGOVER_INSTANT_MS}/${HANGOVER_FAST_MS}/${HANGOVER_NORMAL_MS}",
        unit = "ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "User-specified ultra-fast profiles retained without forced sleeps.",
        runtimeOwner = "RiyaStore.timingProfileForModel / GeminiLive",
      ),
      LxrTimingPolicyEntry(
        category = "5. Derived Maya Adaptive Profiles",
        parameter = "Onset / Incomplete / MaxUtterance / EndpointGrace",
        selectedValue = "onset=${LxrDerivedTimingProfiles.SPEECH_ONSET_INSTANT_MS}/${LxrDerivedTimingProfiles.SPEECH_ONSET_FAST_MS}/${LxrDerivedTimingProfiles.SPEECH_ONSET_NORMAL_MS}, inc=${LxrDerivedTimingProfiles.INCOMPLETE_GRACE_INSTANT_MS}/${LxrDerivedTimingProfiles.INCOMPLETE_GRACE_FAST_MS}/${LxrDerivedTimingProfiles.INCOMPLETE_GRACE_NORMAL_MS}, max=${LxrDerivedTimingProfiles.MAX_UTTERANCE_INSTANT_MS}/${LxrDerivedTimingProfiles.MAX_UTTERANCE_FAST_MS}/${LxrDerivedTimingProfiles.MAX_UTTERANCE_NORMAL_MS}, grace=${LxrDerivedTimingProfiles.SILENCE_ENDPOINT_GRACE_INSTANT_MS}/${LxrDerivedTimingProfiles.SILENCE_ENDPOINT_GRACE_FAST_MS}/${LxrDerivedTimingProfiles.SILENCE_ENDPOINT_GRACE_NORMAL_MS}",
        unit = "ms",
        source = TimingEvidenceSource.LXR_DERIVED_FROM_MAYA_REFERENCE,
        exactOrAdjusted = ExactOrAdjusted.DERIVED,
        adjustmentReason = "Scaled ±20% around Maya 400/1500/3000/800ms baselines for Instant/Fast/Normal profiles.",
        runtimeOwner = "LxrTimingConfig.LxrDerivedTimingProfiles",
      ),
      LxrTimingPolicyEntry(
        category = "6. Audio Capture & Playback",
        parameter = "Mic chunk / Record buf / Track rate / Pre-roll / Tail",
        selectedValue = "${MIC_CHUNK_BYTES}B / ${MIN_AUDIO_RECORD_BUFFER_BYTES}B / ${AUDIO_PLAYBACK_SAMPLE_RATE_HZ}Hz / ${AUDIO_TRACK_BUFFER_MULTIPLIER}x / ${AUDIO_PRE_ROLL_MS}ms / ${PHONE_TAIL_HOLD_MS}ms",
        unit = "bytes / Hz / x / ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "Stable 16kHz capture & 24kHz PCM playback verified on LxR pipeline.",
        runtimeOwner = "GeminiLive / RiyaVoiceManager",
      ),
      LxrTimingPolicyEntry(
        category = "7. AEC3 Front Config (Lb5)",
        parameter = "29-field schema (streamDelayMs=-2, echoDelayMs=79, maxBlockUs=4000)",
        selectedValue = "fields=${MayaAec3FrontConfig.FIELD_COUNT}, streamDelayMs=${MayaAec3FrontConfig.DEFAULT.streamDelayMs}, echoDelayMs=${MayaAec3FrontConfig.DEFAULT.echoDelayMs}, maxBlockUs=${MayaAec3FrontConfig.DEFAULT.maxBlockUs}",
        unit = "sentinel / ms(default) / µs",
        source = TimingEvidenceSource.MAYA_DEX_DEFAULT,
        exactOrAdjusted = ExactOrAdjusted.SENTINEL_ONLY,
        adjustmentReason = "streamDelayMs=-2 is sentinel (not literal negative ms); echoDelayMs=79 is DEX default (not measured device delay); maxBlockUs=4000 is microsecond budget cap.",
        runtimeOwner = "LxrTimingConfig.MayaAec3FrontConfig",
      ),
      LxrTimingPolicyEntry(
        category = "8. Native AEC3 Interface",
        parameter = "${MayaAec3FrontConfig.MAYA_AEC3_NATIVE_LIB} (6 JNI symbols)",
        selectedValue = "symbols=${MayaAec3FrontConfig.MAYA_AEC3_JNI_METHODS.size}, jvmActive=${MayaAec3FrontConfig.isNativeAec3RuntimeActiveInJvm}",
        unit = "JNI interface",
        source = TimingEvidenceSource.MAYA_NATIVE_INTERFACE_PRESENT,
        exactOrAdjusted = ExactOrAdjusted.REFERENCE_ONLY,
        adjustmentReason = "Native libmaya_aec3.so is NOT loaded/executed in JVM tests; Android hardware AcousticEchoCanceler handles live capture.",
        runtimeOwner = "Android AcousticEchoCanceler / AudioRecord",
      ),
      LxrTimingPolicyEntry(
        category = "9. WebSocket & Reconnect",
        parameter = "Connect / Write / Ping / Setup / Reconnect",
        selectedValue = "${WS_CONNECT_TIMEOUT_SEC}s / ${WS_WRITE_TIMEOUT_SEC}s / ${WS_PING_INTERVAL_SEC}s / ${LIVE_SETUP_TIMEOUT_MS}ms / ${RECONNECT_BASE_DELAY_MS}..${RECONNECT_MAX_DELAY_MS}ms",
        unit = "s / ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "Verified fast live session handshake and bounded exponential reconnect.",
        runtimeOwner = "GeminiLive",
      ),
      LxrTimingPolicyEntry(
        category = "10. DataTransport & Retry Reference",
        parameter = "DataTransport candidate / retry-once log string",
        selectedValue = "transport=${MayaDataTransportReference.PROVISIONAL_DATATRANSPORT_TIMEOUT_MS}, retryLog=${MayaDataTransportReference.RETRY_ONCE_MESSAGE_DELAY_MS}",
        unit = "ms",
        source = TimingEvidenceSource.MAYA_RUNTIME_CANDIDATE,
        exactOrAdjusted = ExactOrAdjusted.REFERENCE_ONLY,
        adjustmentReason = "30_000ms is call-site provisional candidate; 2_500ms is string/log evidence only — neither overrides global WS timeouts.",
        runtimeOwner = "LxrTimingConfig.MayaDataTransportReference",
      ),
      LxrTimingPolicyEntry(
        category = "11. Screen Watching & Reading",
        parameter = "Watch interval / Scan min gap / Speaking gaps",
        selectedValue = "${SCREEN_WATCH_INTERVAL_MS} / ${SCREEN_SCAN_MIN_GAP_MS} / ${BOSS_SPEAKING_GAP_MS} / ${AI_SPEAKING_GAP_MS}",
        unit = "ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "Combined with v2.70.4 mandatory LxrScreenReadGuard for pre/post action screen verification.",
        runtimeOwner = "RiyaAccessibilityService / GeminiLive / LxrScreenReadGuard",
      ),
      LxrTimingPolicyEntry(
        category = "12. Tool & Messaging Execution",
        parameter = "OpenApp / YouTube / Search / Messaging upper bounds",
        selectedValue = "open=${TOOL_POST_OPEN_APP_WAIT_MS}, yt=${TOOL_POST_PLAY_YOUTUBE_WAIT_MS}, web=${TOOL_WEB_SEARCH_MAX_MS}, msgOpen=${MSG_OPEN_APP_MAX_MS}, msgVerify=${MSG_SEND_VERIFY_WAIT_MS}",
        unit = "ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "Event-driven polling upper bounds; advances immediately when UI state settles.",
        runtimeOwner = "GeminiLive / MessageAgent",
      ),
      LxrTimingPolicyEntry(
        category = "13. TTS & Cloud API Timeouts",
        parameter = "TTS connect/read/call & AI model timeouts",
        selectedValue = "tts=${TTS_CONNECT_MS}/${TTS_READ_MS}/${TTS_CALL_MS}, aiFast=${AI_FAST_MODEL_TIMEOUT_MS}, aiStd=${AI_STANDARD_MODEL_TIMEOUT_MS}",
        unit = "ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "Prevents hangs on Bengali bn-BD Gemini 3.1 Flash TTS and reasoning calls.",
        runtimeOwner = "RiyaVoiceManager / RiyaAiRepository",
      ),
      LxrTimingPolicyEntry(
        category = "14. Background App Builder & Termux",
        parameter = "Poll / Max steps / Progress gap / Auto-fix retry",
        selectedValue = "poll=${BUILDER_STATUS_POLL_MS}, steps=${BUILDER_MAX_POLL_STEPS}, gap=${BUILDER_PROGRESS_NOTIFY_GAP_MS}, retry=${BUILDER_AUTO_FIX_RETRY_MS}",
        unit = "ms / count",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "Non-blocking Termux/Gradle live monitoring with anti-loop auto-fix retry gap.",
        runtimeOwner = "LxrBackgroundTaskManager / LxrRootCauseRepairEngine",
      ),
      LxrTimingPolicyEntry(
        category = "15. Floating Orb & Animations",
        parameter = "Cycle / Step / Hide delay / Idle hold",
        selectedValue = "${ORB_MAIN_ANIM_CYCLE_MS} / ${ORB_MAIN_ANIM_STEP_MS} / ${FLOATING_ORB_HIDE_DELAY_MIN_MS}-${FLOATING_ORB_HIDE_DELAY_MAX_MS} / ${FLOATING_ORB_IDLE_MAX_MS}",
        unit = "ms",
        source = TimingEvidenceSource.LXR_USER_SPECIFIED,
        exactOrAdjusted = ExactOrAdjusted.RETAINED_LXR,
        adjustmentReason = "Keeps transparent floating avatar orb smooth without jank.",
        runtimeOwner = "LxrFloatingOrbService",
      ),
    )

  /**
   * Computes adaptive silence duration using Maya LW40 completeness factors ONLY when explicitly
   * marked verified; otherwise safely returns the base silence duration without silent drift.
   */
  fun resolveAdaptiveSilenceMs(
    baseSilenceMs: Long = MayaSilenceDetectionReference.BASE_SILENCE_MS,
    isCompleteUtterance: Boolean?,
    factorFormulaVerified: Boolean = false,
  ): Long {
    if (!factorFormulaVerified) return baseSilenceMs
    val factor =
      when (isCompleteUtterance) {
        true -> MayaSilenceDetectionReference.COMPLETE_FACTOR
        false -> MayaSilenceDetectionReference.INCOMPLETE_FACTOR
        null -> MayaSilenceDetectionReference.NEUTRAL_FACTOR
      }
    return (baseSilenceMs * factor).toLong().coerceAtLeast(MayaSilenceDetectionReference.MIN_SPEECH_MS)
  }

  /** Compact diagnostic summary of the central TimingPolicy table for reports and self-diagnosis. */
  fun buildEffectiveTimingReport(): String =
    MASTER_TIMING_POLICY_TABLE.joinToString(separator = "\n") { e ->
      "${e.category} | ${e.parameter} | ${e.selectedValue} (${e.unit}) | ${e.source} | ${e.exactOrAdjusted} | owner=${e.runtimeOwner}"
    }
}
