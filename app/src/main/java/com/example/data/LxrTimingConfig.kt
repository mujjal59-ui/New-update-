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
}
