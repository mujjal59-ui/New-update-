package com.example.service

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.media.audiofx.AcousticEchoCanceler
import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.util.Base64
import com.example.MainActivity
import com.example.ai.RiyaPersona
import com.example.builder.AppBuilderRuntimeBridge
import com.example.data.LiveModelTimingProfile
import com.example.data.LxrStructuredMemoryManager
import com.example.data.LxrTimingConfig
import com.example.data.ReplyDelayOption
import com.example.data.RiyaState
import com.example.data.Store
import com.example.osint.LxrOsintOrchestrator
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sqrt
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject

data class PendingIncomingMessage(
  val appType: String,
  val appNameBn: String,
  val senderName: String,
  val messageText: String,
  val packageName: String,
  val suggestedDraft: String = "",
)

object LiveVadConfig {
  const val START_SENSITIVITY = "START_SENSITIVITY_HIGH"
  const val END_SENSITIVITY = "END_SENSITIVITY_HIGH"
  const val PREFIX_PADDING_MS = 16
  // Base silence wired to Maya 5.2.71 LW40.baseSilenceMs = 700ms (user-selectable fast profiles: 240/360/480ms)
  const val SILENCE_DURATION_MS = LxrTimingConfig.MayaSilenceDetectionReference.BASE_SILENCE_MS.toInt()
  const val MIC_HANGOVER_MS = 260L
  const val END_OF_TURN_FLUSH_MS = 140L

  @JvmOverloads
  fun effectiveSilenceDurationMs(
    delayOption: ReplyDelayOption,
    modelId: String = Store.DEFAULT_LIVE_MODEL,
  ): Int = Store.timingProfileForModel(modelId).silenceDurationMs(delayOption)

  @JvmOverloads
  fun effectiveEndOfTurnFlushMs(
    delayOption: ReplyDelayOption,
    modelId: String = Store.DEFAULT_LIVE_MODEL,
  ): Long = Store.timingProfileForModel(modelId).endOfTurnFlushMs(delayOption)

  @JvmOverloads
  fun effectiveHangoverMs(
    delayOption: ReplyDelayOption,
    modelId: String = Store.DEFAULT_LIVE_MODEL,
  ): Long = Store.timingProfileForModel(modelId).hangoverMs(delayOption)

  fun buildRealtimeInputConfigJson(silenceMs: Int = SILENCE_DURATION_MS): JSONObject =
    JSONObject().put(
      "automaticActivityDetection",
      JSONObject()
        .put("disabled", false)
        .put("startOfSpeechSensitivity", START_SENSITIVITY)
        .put("endOfSpeechSensitivity", END_SENSITIVITY)
        .put("prefixPaddingMs", PREFIX_PADDING_MS)
        .put("silenceDurationMs", silenceMs),
    )
}

/**
 * Pure testable guard (v2.70.4) enforcing mandatory pre-action and post-action screen reading
 * on UI/action tools across ALL Gemini models even if the optional passive watcher toggle is OFF.
 */
object LxrScreenReadGuard {
  val MANDATORY_SCREEN_READ_TOOLS: Set<String> =
    setOf(
      "open_app",
      "close_app",
      "find_and_open_item",
      "click_text",
      "type_text",
      "global_action",
      "scroll",
      "play_youtube",
      "call_contact",
      "control_wifi",
      "control_bluetooth",
      "control_device_setting",
      "fill_form_fields",
      "facebook_action",
      "instagram_action",
      "open_navigation_directions",
      "share_or_post_media",
      "send_message",
      "inspect_contact_chat",
    )

  fun shouldForceScreenRead(
    toolName: String,
    screenWatchEnabled: Boolean,
    accessibilityAvailable: Boolean,
  ): Boolean = accessibilityAvailable && (screenWatchEnabled || toolName in MANDATORY_SCREEN_READ_TOOLS)

  fun missingAccessibilityWarningBn(toolName: String): String =
    "[স্ক্রিন পড়ার সীমাবদ্ধতা]: Accessibility সার্ভিস বন্ধ থাকায় '$toolName' কাজের আগে/পরে স্ক্রিন সরাসরি পড়া যায়নি — অনুমান করে কিছু বলা হবে না।"
}

/**
 * Shared Live session configuration & routing helpers (directly testable in Robolectric).
 */
object LiveSessionConfigBuilder {
  fun buildResponseModalities(): JSONArray {
    // Gemini Live native-audio models reject TEXT-only modality with WS 1007/1008.
    return JSONArray().put("AUDIO")
  }

  fun shouldIncludeOutputAudioTranscription(transcriptionCompatFallback: Boolean): Boolean =
    !transcriptionCompatFallback

  fun resolveOutputAudioUsage(
    usingBtAudio: Boolean,
    isBtCommOutputVerified: Boolean,
    hasWiredOrA2dpHeadset: Boolean,
  ): Int {
    return if (usingBtAudio && isBtCommOutputVerified && !hasWiredOrA2dpHeadset) {
      AudioAttributes.USAGE_VOICE_COMMUNICATION
    } else if (usingBtAudio && isBtCommOutputVerified) {
      AudioAttributes.USAGE_VOICE_COMMUNICATION
    } else {
      AudioAttributes.USAGE_MEDIA
    }
  }

  fun shouldAcceptOutputPlayback(
    micMuted: Boolean,
    blockedByLimit: Boolean,
    suppressingStale: Boolean,
  ): Boolean = !micMuted && !blockedByLimit && !suppressingStale
}

object LxrVoiceListeningController {
  const val MUTED_STATUS_BN = "মাইক মিউট (Mute)"
  const val LISTENING_STATUS_BN = "শুনছি বস..."

  fun shouldCaptureMicAudio(micMuted: Boolean, stopped: Boolean): Boolean = !micMuted && !stopped

  fun shouldSendKeepaliveSilenceWhenMuted(): Boolean = false

  fun shouldExecuteToolCall(micMuted: Boolean, stopped: Boolean): Boolean = !micMuted && !stopped

  fun statusTextForState(
    micMuted: Boolean,
    ready: Boolean,
    defaultConnectedStatus: String = LISTENING_STATUS_BN,
  ): String =
    when {
      micMuted -> MUTED_STATUS_BN
      ready -> defaultConnectedStatus
      else -> "Connecting…"
    }

  fun staleSuppressionDeadlineOnMute(micMuted: Boolean, nowMs: Long = System.currentTimeMillis()): Long =
    if (micMuted) Long.MAX_VALUE else 0L
}

/**
 * Classifies non-screen background tools so multiple independent tools in a single toolCall batch
 * execute concurrently via parallelToolExec while screen/UI tools stay strictly serialized.
 */
object LxrParallelToolPlanner {
  val PARALLEL_SAFE_TOOLS =
    setOf(
      "current_time",
      "remember",
      "search_memory",
      "delete_memory_entry",
      "web_search",
      "deep_research",
      "get_today_news_and_trending",
      "get_battery_level",
      "get_capabilities_a_to_z",
      "run_background_task",
      "get_live_location",
      "get_contacts_summary",
      "get_call_log_summary",
      "get_device_hardware_info",
      "list_installed_apps",
      "schedule_exact_reminder",
      "dismiss_alarm",
      "list_scheduled_alarms",
      "critical_task_solve",
      "run_autonomous_task",
      "prepare_app_requirements",
      "check_termux_build_status",
      "inspect_termux_frameworks",
      "run_osint_investigation",
      "list_osint_reports",
      "query_public_api",
      "organize_downloads_files",
      "analyze_youtube_url_seo",
      "search_github_open_source",
      "get_voice_latency_report",
      "resume_pending_task",
    )

  fun isParallelSafeTool(toolName: String): Boolean = toolName in PARALLEL_SAFE_TOOLS

  fun canRunBatchInParallel(toolNames: List<String>): Boolean =
    toolNames.size > 1 && toolNames.any { isParallelSafeTool(it) }
}

/** Compact Bengali indicator for the in-app status pill & floating LxR Orb while LXR--AI executes a task. */
object LxrToolWorkDescriber {
  private val SCREEN_READING_TOOLS =
    setOf(
      "read_screen",
      "analyze_screen_buttons",
      "current_screen",
      "inspect_contact_chat",
      "inspect_form_fields",
      "open_app",
      "close_app",
      "send_message",
      "click_text",
      "find_and_open_item",
      "type_text",
      "scroll",
      "facebook_action",
      "instagram_action",
      "check_notifications",
      "global_action",
      "fill_form_fields",
      "capture_and_share_screenshot",
    )

  fun isScreenReadingTool(toolName: String): Boolean = toolName in SCREEN_READING_TOOLS

  fun describeBn(toolName: String, args: JSONObject = JSONObject()): String {
    val task =
      when (toolName) {
        "open_app" -> "${args.optString("app_name").ifBlank { "অ্যাপ" }} খোলা হচ্ছে..."
        "close_app" -> "${args.optString("app_name").ifBlank { "অ্যাপ" }} বন্ধ করা হচ্ছে..."
        "send_message" -> "${args.optString("app_name").ifBlank { "মেসেজ" }} পাঠানো হচ্ছে..."
        "inspect_contact_chat" -> "${args.optString("contact_name").ifBlank { "চ্যাট" }} দেখা হচ্ছে..."
        "read_screen", "current_screen" -> "স্ক্রিন পড়া হচ্ছে..."
        "analyze_screen_buttons" -> "স্ক্রিনের বাটন ও অবস্থান বিশ্লেষণ..."
        "click_text", "find_and_open_item" -> "${args.optString("text", args.optString("name")).ifBlank { "বাটন" }} ট্যাপ..."
        "type_text" -> "লেখা টাইপ হচ্ছে..."
        "global_action" ->
          when (args.optString("action").lowercase()) {
            "home" -> "হোম স্ক্রিনে যাওয়া..."
            "back" -> "পেছনে ফেরা..."
            "notifications" -> "নোটিফিকেশন দেখা..."
            else -> "নেভিগেশন চলছে..."
          }
        "scroll" -> "স্ক্রিন স্ক্রল..."
        "control_device_setting" ->
          when (args.optString("setting_name").lowercase()) {
            "location", "gps", "লোকেশন", "জিপিএস" -> "GPS / Location..."
            "wifi", "ওয়াইফাই" -> "Wi-Fi..."
            "bluetooth", "ব্লুটুথ" -> "Bluetooth..."
            "flashlight", "torch" -> "ফ্ল্যাশলাইট..."
            else -> "সেটিংস নিয়ন্ত্রণ..."
          }
        "control_wifi" -> "Wi-Fi..."
        "control_bluetooth" -> "Bluetooth..."
        "toggle_flashlight" -> "ফ্ল্যাশলাইট..."
        "get_live_location", "open_navigation_directions" -> "লাইভ GPS লোকেশন..."
        "call_contact" -> "${args.optString("name").ifBlank { "কন্টাক্ট" }} কল..."
        "search_contact", "get_contacts_summary", "get_call_log_summary" -> "কন্টাক্ট ও কল লগ..."
        "check_notifications", "reply_to_incoming_message" -> "মেসেজ ও কল দেখা..."
        "diagnose_and_fix_self" -> "নিজের সমস্যা পরীক্ষা..."
        "critical_task_solve" -> "ক্রিটিক্যাল এআই চিন্তা..."
        "run_autonomous_task" -> "স্বয়ংক্রিয় মাল্টি-এজেন্ট কাজ..."
        "inspect_camera_vision" -> "ক্যামেরা ভিশন দেখা..."
        "switch_camera_lens" -> "ক্যামেরা লেন্স পরিবর্তন..."
        "build_android_app", "prepare_app_requirements", "check_termux_build_status", "run_termux_command", "inspect_termux_frameworks", "run_termux_framework" ->
          "অ্যাপ বিল্ড ও Termux..."
        "web_search", "deep_research" -> "ওয়েব রিসার্চ..."
        "get_today_news_and_trending" -> "আজকের টেক ও বাংলাদেশের ট্রেন্ডিং..."
        "search_memory", "remember", "delete_memory_entry" -> "স্মৃতি প্রসেস..."
        "inspect_form_fields", "fill_form_fields" -> "ফর্ম পূরণ..."
        "facebook_action" -> "Facebook কাজ..."
        "instagram_action" -> "Instagram কাজ..."
        "play_youtube", "media_control" -> "YouTube / মিডিয়া..."
        "unlock_phone", "unlock_locked_app", "lock_phone" -> "স্ক্রিন লক প্রসেস..."
        "list_installed_apps" -> "ইনস্টল করা অ্যাপ খোঁজা..."
        "schedule_exact_reminder" -> "ফোনের অ্যালার্ম / রিমাইন্ডার সেট..."
        "dismiss_alarm" -> "ফোনের অ্যালার্ম বন্ধ..."
        "list_scheduled_alarms" -> "অ্যালার্ম ও রিমাইন্ডার তালিকা..."
        "get_capabilities_a_to_z" -> "সক্ষমতা ও অনুমতি যাচাই..."
        "run_background_task" -> "ব্যাকগ্রাউন্ড টাস্ক কিউ..."
        "run_osint_investigation" -> "OSINT তদন্ত (${args.optString("target").take(20)})..."
        "list_osint_reports" -> "সংরক্ষিত OSINT রিপোর্ট..."
        "query_public_api" -> "Public API Brain রিসার্চ..."
        "organize_downloads_files" -> "Download ফাইল অর্গানাইজ..."
        "analyze_youtube_url_seo" -> "YouTube URL SEO বিশ্লেষণ..."
        "search_github_open_source" -> "GitHub ওপেন-সোর্স সার্চ..."
        "capture_and_share_screenshot" -> "স্ক্রিনশট ও শেয়ার..."
        "manage_youtube_channel" -> "৫টি API ও YouTube চ্যানেল যাচাই..."
        "get_voice_latency_report" -> "ভয়েস ল্যাটেন্সি ও কগনিটিভ অবস্থা..."
        "resume_pending_task" -> "চলমান বা আগের কাজ পুনরুদ্ধার..."
        else -> "${toolName.replace('_', ' ')}..."
      }
    return "কাজ করছে: $task"
  }
}

/**
 * Detects natural Bengali & English mid-speech interrupt cues ("শোনো", "থামো", "স্টপ", "বাই", "দাঁড়াও", "stop", "wait", "bye")
 * so LXR stops speaking immediately and listens to Boss with zero friction.
 */
object LxrSpeechInterruptGuard {
  private val EXACT_TOKENS =
    setOf(
      "শোনো",
      "শোন",
      "শোনেন",
      "থামো",
      "থাম",
      "থামেন",
      "চুপ",
      "দাঁড়াও",
      "দাঁড়া",
      "স্টপ",
      "বাই",
      "stop",
      "wait",
      "listen",
      "pause",
      "bye",
    )

  private val PHRASE_ROOTS =
    listOf(
      "শোনো",
      "থামো",
      "দাঁড়াও",
      "দাঁড়া",
      "একটু শোন",
      "এই শোন",
      "একটু থামো",
      "থামো তো",
      "এক মিনিট",
      "চুপ কর",
      "চুপ করো",
      "অপেক্ষা কর",
      "বাই বাই",
      "hold on",
      "shut up",
    )

  fun containsInterruptCommand(rawText: String): Boolean {
    val clean = rawText.trim().lowercase().replace(Regex("\\s+"), " ")
    if (clean.isBlank()) return false
    val tokens = clean.split(Regex("[\\s,।?!.;:\"'()\\[\\]{}]+")).filter { it.isNotBlank() }
    if (tokens.any { it in EXACT_TOKENS }) return true
    return PHRASE_ROOTS.any { phrase -> clean.contains(phrase) }
  }
}

/**
 * Strict mode-switch guard: ensures LxR NEVER automatically switches personality/theme modes
 * from casual mentions (e.g. "আমার গার্লফ্রেন্ড", "ai girlfriend ভিডিও", "boss কেমন আছো?")
 * or unprompted LLM tool calls. Only switches when the user explicitly commands a mode switch.
 */
object LxrVoiceModeSwitchGuard {
  private val NEGATIVE_OR_REFUSAL =
    listOf(
      "don't switch",
      "do not switch",
      "dont switch",
      "never switch",
      "not switch",
      "stop switching",
      "no switch",
      "auto switch",
      "automatic switch",
      "অটোমেটিক সুইচ",
      "সুইচ করবে না",
      "সুইচ করবি না",
      "সুইচ করো না",
      "সুইচ করতে হবে না",
      "মোড বদলাবে না",
      "বদলাবে না",
      "বদলাবি না",
      "পরিবর্তন করবে না",
      "which mode",
      "what mode",
      "কোন মোড",
      "কি মোড",
      "কী মোড",
    )

  private val ENGLISH_SWITCH_VERB_REGEX =
    Regex("\\b(switch|change|activate|enable|turn\\s+on|go\\s+to|move\\s+to|enter|set|put\\s+on|mode\\s+on)\\b")

  private val BENGALI_SWITCH_INTENTS =
    listOf(
      "সুইচ",
      "পরিবর্তন",
      "বদল",
      "বদলাও",
      "বদলে",
      "চেঞ্জ",
      "চালু",
      "অন কর",
      "অন করো",
      "অন দাও",
      "on কর",
      "on করো",
      "সেট কর",
      "সেট করো",
      "অ্যাক্টিভেট",
      "মোডে যা",
      "মোডে যাও",
      "মোডে নিয়ে যা",
      "মোডে নিয়ে যাও",
      "মোড দাও",
      "মোডে দাও",
      "মোড অন",
      "মোড চালু",
      "মোড সেট",
      "ফিরে যা",
      "ফিরে যাও",
      "ফিরিয়ে",
    )

  fun hasExplicitSwitchIntent(rawUtterance: String): Boolean {
    val clean = rawUtterance.trim().lowercase(java.util.Locale.US).replace(Regex("\\s+"), " ")
    if (clean.isBlank()) return false
    if (NEGATIVE_OR_REFUSAL.any { clean.contains(it) }) return false
    return ENGLISH_SWITCH_VERB_REGEX.containsMatchIn(clean) || BENGALI_SWITCH_INTENTS.any { clean.contains(it) }
  }

  fun resolveWifeSubPersonalityCommand(rawUtterance: String): com.example.data.WifeSubPersonality? {
    val clean = rawUtterance.trim().lowercase(java.util.Locale.US).replace(Regex("\\s+"), " ")
    if (!hasExplicitSwitchIntent(clean)) return null
    return when {
      clean.contains("ovimani") || clean.contains("অভিমান") -> com.example.data.WifeSubPersonality.OVIMANI
      clean.contains("naughty") || clean.contains("দুষ্টু") || clean.contains("রাগী") -> com.example.data.WifeSubPersonality.NAUGHTY
      clean.contains("baby wife") || clean.contains("আদুরে") || clean.contains("বাচ্চা বউ") -> com.example.data.WifeSubPersonality.BABY
      clean.contains("protective") || clean.contains("সচেতন") || clean.contains("আগলে রাখা") -> com.example.data.WifeSubPersonality.PROTECTIVE
      clean.contains("sweet & caring") || clean.contains("sweet and caring") || clean.contains("sweet caring") ||
        clean.contains("মিষ্টি বউ") || (clean.contains("যত্নশীল") && clean.contains("বউ")) -> com.example.data.WifeSubPersonality.SWEET_CARING
      else -> null
    }
  }

  fun resolveExplicitSwitchCommand(rawUtterance: String): com.example.data.LxrPersonalityMode? {
    val clean = rawUtterance.trim().lowercase(java.util.Locale.US).replace(Regex("\\s+"), " ")
    if (!hasExplicitSwitchIntent(clean)) return null
    val mentionsModeWord = clean.contains("mode") || clean.contains("মোড") || clean.contains("মোডে")
    return when {
      clean.contains("flirty swag") || clean.contains("flirty_swag") || clean.contains("ফ্লার্টি সোয়াগ") ->
        com.example.data.LxrPersonalityMode.FLIRTY_SWAG
      clean.contains("dashing lover") || clean.contains("ড্যাশিং লাভার") ||
        clean.contains("care mode") || clean.contains("কেয়ার মোড") || clean.contains("কেয়ার মোড") || clean.contains("কেয়ার মোডে") || clean.contains("কেয়ার মোডে") || clean.contains("normal mode") ->
        com.example.data.LxrPersonalityMode.CARE
      clean.contains("wife mode") || clean.contains("ওয়াইফ মোড") || clean.contains("ওয়াইফ মোড") || clean.contains("বউ মোড") ||
        clean.contains("extra caring") || clean.contains("extra_caring") || clean.contains("এক্সট্রা কেয়ারিং") || clean.contains("এক্সট্রা কেয়ারিং") ||
        resolveWifeSubPersonalityCommand(clean) != null ->
        com.example.data.LxrPersonalityMode.EXTRA_CARING
      clean.contains("badass mode") || clean.contains("ব্যাডঅ্যাস মোড") || (clean.contains("badass") && mentionsModeWord) ->
        com.example.data.LxrPersonalityMode.BADASS
      clean.contains("filmy mode") || clean.contains("ফিল্মি মোড") || (clean.contains("filmy") && mentionsModeWord) ->
        com.example.data.LxrPersonalityMode.FILMY
      clean.contains("mirchi mode") || clean.contains("মির্চি মোড") || (clean.contains("mirchi") && mentionsModeWord) ->
        com.example.data.LxrPersonalityMode.MIRCHI
      clean.contains("nexus mode") || clean.contains("নেক্সাস মোড") || (clean.contains("nexus") && mentionsModeWord) ->
        com.example.data.LxrPersonalityMode.NEXUS
      clean.contains("aura mode") || clean.contains("অরা মোড") || (clean.contains("aura") && mentionsModeWord) ->
        com.example.data.LxrPersonalityMode.AURA
      clean.contains("vortex mode") || clean.contains("ভর্টেক্স মোড") || (clean.contains("vortex") && mentionsModeWord) ->
        com.example.data.LxrPersonalityMode.VORTEX
      clean.contains("girlfriend mode") ||
        clean.contains("companion mode") ||
        clean.contains("গার্লফ্রেন্ড মোড") ||
        clean.contains("গার্লফ্রেন্ড মোডে") ||
        ((clean.contains("girlfriend") || clean.contains("গার্লফ্রেন্ড")) && (mentionsModeWord || clean.contains("সুইচ") || ENGLISH_SWITCH_VERB_REGEX.containsMatchIn(clean))) ->
        com.example.data.LxrPersonalityMode.GIRLFRIEND
      clean.contains("boss mode") || clean.contains("বস মোড") || clean.contains("বস মোডে") || clean.contains("professional mode") || clean.contains("প্রফেশনাল মোড") ->
        com.example.data.LxrPersonalityMode.BOSS
      clean.contains("friend mode") || clean.contains("ফ্রেন্ড মোড") || clean.contains("ফ্রেন্ড মোডে") || clean.contains("বন্ধু মোড") || clean.contains("বন্ধু মোডে") ->
        com.example.data.LxrPersonalityMode.FRIEND
      clean.contains("devil mode") || clean.contains("ডেভিল মোড") || clean.contains("ডেভিল মোডে") ||
        (clean.contains("devil") && mentionsModeWord) || clean.contains("দোস্ত মোড") ->
        com.example.data.LxrPersonalityMode.DEVIL
      else -> null
    }
  }

  fun shouldAllowToolModeSwitch(
    targetMode: com.example.data.LxrPersonalityMode,
    currentTurnUtterance: String,
    lastBossUtterance: String,
    lastBossUtteranceAgeMs: Long,
    wasSyntheticPrompt: Boolean,
  ): Boolean {
    if (wasSyntheticPrompt) return false
    val currentRequested = resolveExplicitSwitchCommand(currentTurnUtterance)
    if (currentRequested != null) return currentRequested == targetMode
    if (lastBossUtteranceAgeMs in 0L..25_000L) {
      val recentRequested = resolveExplicitSwitchCommand(lastBossUtterance)
      if (recentRequested != null) return recentRequested == targetMode
    }
    return false
  }
}

object LxrReturnToHomeGuard {
  private val EXTERNAL_APP_ENTRY_TOOLS =
    setOf(
      "open_app",
      "find_and_open_item",
      "open_navigation_directions",
      "inspect_contact_chat",
      "facebook_action",
      "instagram_action",
    )

  private val STAY_PHRASES =
    listOf(
      "থাক",
      "এখানেই থাক",
      "ওখানেই থাক",
      "এটা খোলা রাখ",
      "খোলা রাখ",
      "মিনিমাইজ করিও না",
      "ফিরো না",
      "ফিরে এসো না",
      "stay",
      "keep open",
      "leave it open",
      "don't come back",
      "do not return",
    )

  fun wantsToStayInExternalApp(userUtterance: String): Boolean {
    val clean = userUtterance.trim().lowercase(java.util.Locale.US)
    if (clean.isBlank()) return false
    return STAY_PHRASES.any { clean.contains(it) }
  }

  fun updatePendingOnToolBatch(
    currentPending: Boolean,
    userUtterance: String,
    executedTools: List<String>,
  ): Boolean {
    if (wantsToStayInExternalApp(userUtterance)) return false
    if (executedTools.any { it == "close_app" || it == "global_action" }) return false
    return currentPending || executedTools.any { it in EXTERNAL_APP_ENTRY_TOOLS }
  }

  fun shouldReturnToLxrHomeAfterToolTurn(
    userUtterance: String,
    executedTools: List<String>,
    alreadyReturnedHome: Boolean = false,
  ): Boolean {
    if (alreadyReturnedHome || wantsToStayInExternalApp(userUtterance)) return false
    if (executedTools.any { it == "close_app" || it == "global_action" }) return false
    return executedTools.any { it in EXTERNAL_APP_ENTRY_TOOLS }
  }
}

object LxrWakeSleepGate {
  private val WAKE_TOKENS =
    listOf(
      "hey lxr",
      "wake up",
      "hey lax",
      "জাগো",
      "উঠো",
      "lxr উঠো",
      "lxr ওঠো",
      "ওঠো lxr",
    )

  private val SLEEP_TOKENS =
    listOf(
      "sleep lxr",
      "go to sleep",
      "ঘুমাও lxr",
      "ঘুমিয়ে যাও",
      "ঘুমিয়ে যাও",
      "স্লিপ মোড",
    )

  fun isExplicitWakeCommand(text: String): Boolean {
    val clean = text.trim().lowercase(java.util.Locale.US)
    if (clean.isBlank()) return false
    if (LxrFloatingOverlayManager.isPureWakeCall(text)) return true
    return WAKE_TOKENS.any { clean.contains(it) }
  }

  fun isExplicitSleepCommand(text: String): Boolean {
    val clean = text.trim().lowercase(java.util.Locale.US)
    if (clean.isBlank()) return false
    return SLEEP_TOKENS.any { clean.contains(it) }
  }

  fun shouldSuppressOutputWhileSleeping(
    isSleeping: Boolean,
    currentTurnUtterance: String,
  ): Boolean = isSleeping && !isExplicitWakeCommand(currentTurnUtterance)
}

/**
 * Proactive check-in policy: lets LXR--AI naturally ask Boss caring questions or check on Boss
 * during unlocked, quiet interactive sessions without nagging when locked, dark, or busy.
 */
object LxrProactiveCheckInPolicy {
  const val INITIAL_IDLE_MS = 35_000L
  const val COOLDOWN_MS = 120_000L
  const val MAX_PER_QUIET_STRETCH = 3

  fun shouldTriggerProactiveCheckIn(
    ready: Boolean,
    stopped: Boolean,
    isExecutingTool: Boolean,
    waitingServerReply: Boolean,
    activeTurnStarted: Boolean,
    isAiSpeaking: Boolean,
    isBossSpeaking: Boolean,
    isInteractive: Boolean,
    isPhoneLocked: Boolean,
    nowMs: Long,
    sessionStartMs: Long,
    lastBossActivityMs: Long,
    lastProactiveAtMs: Long,
    proactiveCountInStretch: Int,
  ): Boolean {
    if (!ready || stopped || isExecutingTool || waitingServerReply || activeTurnStarted) return false
    if (isAiSpeaking || isBossSpeaking || !isInteractive || isPhoneLocked) return false
    if (proactiveCountInStretch >= MAX_PER_QUIET_STRETCH) return false
    val anchorMs = maxOf(sessionStartMs, lastBossActivityMs)
    if (anchorMs <= 0L || (nowMs - anchorMs) < INITIAL_IDLE_MS) return false
    if (lastProactiveAtMs > 0L && (nowMs - lastProactiveAtMs) < COOLDOWN_MS) return false
    return true
  }
}

/**
 * Prevents LXR--AI from ever hearing its own Phone Speaker output (looping/repeating itself),
 * regardless of whether Voice Match is ON or OFF or speaker volume RMS is high.
 */
object AudioEchoGuard {
  fun shouldMuteMic(
    usingBtAudio: Boolean,
    nowMs: Long,
    micMuteUntilMs: Long,
    hasPendingSpeakerFrames: Boolean,
    ttsIsSpeaking: Boolean,
    lastSpeakerSoundingMs: Long,
    rawRms: Double,
    phoneTailHoldMs: Long = 700L,
  ): Boolean {
    if (!usingBtAudio) {
      return nowMs < micMuteUntilMs ||
        hasPendingSpeakerFrames ||
        ttsIsSpeaking ||
        (lastSpeakerSoundingMs > 0L && (nowMs - lastSpeakerSoundingMs) < phoneTailHoldMs)
    }
    return nowMs < micMuteUntilMs ||
      ttsIsSpeaking ||
      (lastSpeakerSoundingMs > 0L && (nowMs - lastSpeakerSoundingMs) < 300L && rawRms < 950.0)
  }

  /**
   * Smart Phone Speaker + Bluetooth barge-in guard:
   * - Unmutes automatically during brief silent pauses between sentences/A-to-Z list items.
   * - Allows Boss to interrupt mid-sentence via Voice Match OR close-talk speech ("শোনো", "থামো").
   */
  fun shouldMuteMicWithBargeIn(
    usingBtAudio: Boolean,
    nowMs: Long,
    micMuteUntilMs: Long,
    isSpeakerAudiblyPlayingNow: Boolean,
    ttsIsSpeaking: Boolean,
    lastAudibleStopMs: Long,
    rawRms: Double,
    lastSpeakerOutputRms: Double,
    voiceMatchBargeIn: Boolean,
    consecutiveLoudChunks: Int,
    phoneTailHoldMs: Long = 140L,
    minDirectBargeInRms: Double = 8500.0,
    directRatio: Double = 2.1,
  ): Boolean {
    if (nowMs < micMuteUntilMs) return !voiceMatchBargeIn
    if (ttsIsSpeaking) return !voiceMatchBargeIn
    if (voiceMatchBargeIn) return false
    val loudDirectBossBargeIn =
      consecutiveLoudChunks >= 2 && rawRms >= maxOf(minDirectBargeInRms, lastSpeakerOutputRms * directRatio)
    if (loudDirectBossBargeIn) return false
    if (usingBtAudio) {
      return isSpeakerAudiblyPlayingNow ||
        (lastAudibleStopMs > 0L && (nowMs - lastAudibleStopMs) < 140L && rawRms < 950.0)
    }
    return isSpeakerAudiblyPlayingNow ||
      (lastAudibleStopMs > 0L && (nowMs - lastAudibleStopMs) < phoneTailHoldMs)
  }

  /**
   * Accurate hardware playback-head guard: protects LXR's speaker output for as long as the
   * AudioTrack playback head has NOT reached [lastAudibleEndFrame], while releasing promptly
   * after `turnComplete` (`activeTurnHasStartedOutput == false`) so locked-screen HAL lag
   * never blocks Boss's very next follow-up sentence.
   */
  fun isPlaybackHeadStillSpeaking(
    isPlaying: Boolean,
    playbackHeadFrames: Long,
    lastAudibleEndFrame: Long,
    lastSpeakerWriteMs: Long,
    nowMs: Long,
    activeTurnHasStartedOutput: Boolean,
    lastHeadAdvanceMs: Long = nowMs,
  ): Boolean {
    if (isPlaying && lastAudibleEndFrame > 0L && playbackHeadFrames < lastAudibleEndFrame) {
      val sinceWriteMs = if (lastSpeakerWriteMs > 0L) (nowMs - lastSpeakerWriteMs).coerceAtLeast(0L) else Long.MAX_VALUE
      val sinceHeadMoveMs = if (lastHeadAdvanceMs > 0L) (nowMs - lastHeadAdvanceMs).coerceAtLeast(0L) else 0L
      val maxWriteGuard = if (activeTurnHasStartedOutput) 1_600L else 360L
      val maxHeadStallGuard = if (activeTurnHasStartedOutput) 420L else 180L
      if (sinceWriteMs <= maxWriteGuard || (sinceHeadMoveMs <= maxHeadStallGuard && sinceWriteMs <= 6_000L)) {
        return true
      }
    }
    val tailWindowMs = if (activeTurnHasStartedOutput) 720L else 240L
    return activeTurnHasStartedOutput && lastSpeakerWriteMs > 0L && (nowMs - lastSpeakerWriteMs) in 0L..tailWindowMs
  }
}

object LxrAudioRouteStateHelper {
  fun buildRouteKey(
    btConnected: Boolean,
    commOutputVerified: Boolean,
    wiredOrA2dpPresent: Boolean,
    btInputId: Int,
    btOutId: Int,
    btMicFallbackToPhoneMic: Boolean,
  ): String = "$btConnected|$commOutputVerified|$wiredOrA2dpPresent|$btInputId|$btOutId|$btMicFallbackToPhoneMic"

  fun shouldRequestAudioFocus(
    force: Boolean,
    hasActiveFocusRequest: Boolean,
    currentFocusedUsage: Int,
    targetUsage: Int,
  ): Boolean = force || !hasActiveFocusRequest || currentFocusedUsage != targetUsage

  fun shouldDebounceRouteCallback(
    nowMs: Long,
    ignoringUntilMs: Long,
    lastCallbackMs: Long,
    debounceWindowMs: Long = 400L,
  ): Boolean = nowMs < ignoringUntilMs || (nowMs - lastCallbackMs) < debounceWindowMs

  fun shouldTriggerBtStalledPipeRecovery(
    btCommVerified: Boolean,
    alreadyRecovered: Boolean,
    playStatePlaying: Boolean,
    writtenDeltaFrames: Long,
    headNow: Long,
    headBase: Long,
    elapsedSinceStartMs: Long,
  ): Boolean {
    if (!btCommVerified || alreadyRecovered) return false
    if (!playStatePlaying) return elapsedSinceStartMs >= 900L
    return writtenDeltaFrames > 24_000L && elapsedSinceStartMs >= 2_200L && headNow <= headBase
  }

  fun shouldPreserveActiveOutputTrack(
    isActivelyPlaying: Boolean,
    btConnectedChanged: Boolean,
  ): Boolean = isActivelyPlaying && !btConnectedChanged
}

object LxrAsyncNoticeDeliveryGuard {
  const val SESSION_SETTLE_MS = 8_000L
  const val NOTICE_COOLDOWN_MS = 12_000L

  fun shouldDeferNotice(
    nowMs: Long,
    sessionStartedAtMs: Long,
    lastNoticeDeliveredAtMs: Long,
    isAiSpeaking: Boolean,
    isBossSpeaking: Boolean,
    isExecutingTool: Boolean,
    activeTurnHasStartedOutput: Boolean,
  ): Boolean {
    if (isExecutingTool || activeTurnHasStartedOutput || isAiSpeaking || isBossSpeaking) return true
    if (sessionStartedAtMs > 0L && (nowMs - sessionStartedAtMs) < SESSION_SETTLE_MS) return true
    if (lastNoticeDeliveredAtMs > 0L && (nowMs - lastNoticeDeliveredAtMs) < NOTICE_COOLDOWN_MS) return true
    return false
  }

  fun coalesceFreshNotices(
    notices: List<LxrTaskCompletionNotification>,
    nowMs: Long = System.currentTimeMillis(),
    maxAgeMs: Long = LxrBackgroundTaskManager.STALE_NOTICE_AGE_MS,
  ): List<LxrTaskCompletionNotification> =
    notices
      .filter { (nowMs - it.timestampMs).coerceAtLeast(0L) <= maxAgeMs }
      .distinctBy { it.taskId }
}

@SuppressLint("MissingPermission")
class GeminiLive(private val ctx: Context) {
  private val client =
    OkHttpClient.Builder()
      .dispatcher(
        Dispatcher().apply {
          maxRequests = 24
          maxRequestsPerHost = 12
        }
      )
      .connectionPool(ConnectionPool(6, 3, TimeUnit.MINUTES))
      .connectTimeout(LxrTimingConfig.WS_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
      .readTimeout(0, TimeUnit.SECONDS)
      .writeTimeout(LxrTimingConfig.WS_WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
      .pingInterval(LxrTimingConfig.WS_PING_INTERVAL_SEC, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
  private val main = Handler(Looper.getMainLooper())
  private val playExec = Executors.newSingleThreadExecutor()
  private val toolExec =
    Executors.newFixedThreadPool(4) { r ->
      Thread(r, "LxrToolExec").apply { isDaemon = true }
    }
  private val parallelToolExec =
    Executors.newCachedThreadPool { r ->
      Thread(r, "LxrParallelTool").apply { isDaemon = true }
    }
  private val uiToolLock = Any()
  private val obsExec = Executors.newSingleThreadExecutor { r ->
    Thread(r, "LxrLiveScreenObs").apply { isDaemon = true }
  }

  private fun activeTimingProfile(): LiveModelTimingProfile =
    Store.timingProfileForModel(modelOverride ?: Store.model(ctx))
  private var ws: WebSocket? = null
  private var rec: AudioRecord? = null
  @Volatile private var track: AudioTrack? = null
  @Volatile private var audioFocusRequest: AudioFocusRequest? = null
  private val am: AudioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  @Volatile private var ready = false
  @Volatile private var stopped = false
  private val trackLock = Any()
  private val recLock = Any()
  private var recThread: Thread? = null
  private val uText = StringBuilder()
  private val pText = StringBuilder()

  @Volatile private var searchOn = false
  @Volatile private var lastErr = ""
  @Volatile private var failCount = 0
  @Volatile private var pending = false
  @Volatile private var modelOverride: String? = null
  @Volatile private var isTorchOn = false
  @Volatile private var greetedThisSession = false
  @Volatile private var micMuteUntilMs = 0L
  @Volatile private var transcriptionCompatFallback = false
  @Volatile private var vadConfigCompatFallback = false
  @Volatile private var thinkingConfigCompatFallback = false
  @Volatile private var slowNetworkCached = false
  @Volatile private var summonedOrbToolOnly = false
  @Volatile private var currentTurnInterruptedByBoss = false
  @Volatile private var pendingReturnToLxrHome = false

  private fun saveInterruptedSpeechCheckpoint(reasonTag: String = "") {
    val raw = RiyaVoiceManager.validateAndNormalizeSpeechOutput(pText.toString().trim())
    if (raw.length >= 4) {
      Store.setLastInterruptedSpeech(ctx, raw)
      lastCompletedReplySnippet = raw.take(180)
    }
  }

  fun isReady(): Boolean = ready && !stopped

  fun setMicMuted(muted: Boolean) {
    RiyaState.micMuted.value = muted
    if (muted) {
      saveInterruptedSpeechCheckpoint("mic_muted")
      turnGeneration.incrementAndGet()
      audioPlaybackEpoch.incrementAndGet()
      waitingServerReply = false
      RiyaState.waitingForReply.value = false
      RiyaState.liveReplyCaption.value = ""
      LxrLipSyncEngine.resetToRest()
      pendingVoiceDelayUntilMs = 0L
      suppressStaleUntilMs = Long.MAX_VALUE
      activeTurnHasStartedOutput = false
      currentTurnReceivedFirstChunk = false
      currentTurnEntry = null
      activeTurnProducedVoiceReply = false
      pendingAudioChunks.set(0)
      lastObservedPlaybackHeadFrames = 0L
      lastObservedPlaybackHeadMoveMs = 0L
      uText.setLength(0)
      pText.setLength(0)
      synchronized(recLock) {
        val r = rec
        if (r != null && r.state == AudioRecord.STATE_INITIALIZED && r.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
          runCatching { r.stop() }
        }
      }
      pauseTrackForMuteLocked()
      RiyaVoiceManager.stopSpeaking()
      if (!stopped) RiyaState.status.value = LxrVoiceListeningController.MUTED_STATUS_BN
    } else {
      suppressStaleUntilMs = 0L
      micMuteUntilMs = 0L
      waitingServerReply = false
      RiyaState.waitingForReply.value = false
      LxrLipSyncEngine.resetToRest()
      activeTurnHasStartedOutput = false
      currentTurnReceivedFirstChunk = false
      activeTurnProducedVoiceReply = false
      lastSpeakerWriteMs = 0L
      lastSpeakerSoundingMs = 0L
      lastAudibleStopMs = 0L
      lastSpeakerOutputRms = 0.0
      lastObservedPlaybackHeadFrames = 0L
      lastObservedPlaybackHeadMoveMs = 0L
      pendingAudioChunks.set(0)
      uText.setLength(0)
      pText.setLength(0)
      micNoiseSuppressor.reset(initialFloor = 38.0)
      micUnmuteEpoch.incrementAndGet()
      synchronized(recLock) {
        val r = rec
        if (!stopped && r != null && r.state == AudioRecord.STATE_INITIALIZED && r.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
          runCatching { r.startRecording() }
        }
      }
      synchronized(trackLock) {
        val t = track
        if (!stopped && t != null && t.state == AudioTrack.STATE_INITIALIZED) {
          runCatching {
            t.flush()
            t.play()
          }
        }
      }
      if (!stopped) {
        RiyaState.status.value = LxrVoiceListeningController.statusTextForState(micMuted = false, ready = ready, defaultConnectedStatus = activeListeningStatusText())
      }
    }
  }

  fun switchModelAndReconnect(newModelId: String) {
    LockVaultManager.markHomeOrAppExitTransition()
    Store.setModel(ctx, newModelId)
    modelOverride = null
    failCount = 0
    ready = false
    pending = false
    waitingServerReply = false
    activeTurnHasStartedOutput = false
    turnGeneration.incrementAndGet()
    thinkingConfigCompatFallback = false
    vadConfigCompatFallback = false
    transcriptionCompatFallback = false
    if (RiyaState.micMuted.value) {
      interruptSpeakerForBoss()
      RiyaVoiceManager.stopSpeaking()
    }
    try {
      ws?.cancel()
    } catch (_: Exception) {}
    ws = null
    if (!stopped) {
      LxrVoiceStartupTracer.beginSession(
        tag = "model_switch_${System.currentTimeMillis()}",
        mode = VoiceStartMode.MODEL_SWITCH,
        replyDelayConfiguredMs = ReplyDelayOption.fromSeconds(Store.replyDelaySeconds(ctx)).voiceDelayMs,
      )
      main.post { if (!stopped) connect() }
    }
  }

  /**
   * Reconnects the active Gemini Live WebSocket while preserving conversation memory and
   * suppressing duplicate startup hello greetings so live Personality/Voice/Thinking changes
   * take effect immediately mid-conversation.
   */
  fun reconnectPreservingMemory(reasonBn: String = "") {
    LockVaultManager.markHomeOrAppExitTransition()
    failCount = 0
    ready = false
    pending = false
    waitingServerReply = false
    activeTurnHasStartedOutput = false
    greetedThisSession = true
    turnGeneration.incrementAndGet()
    if (reasonBn.isNotBlank()) {
      RiyaState.addLog("🔄 $reasonBn")
    }
    try {
      ws?.cancel()
    } catch (_: Exception) {}
    ws = null
    if (!stopped) {
      LxrVoiceStartupTracer.beginSession(
        tag = "reconnect_${System.currentTimeMillis()}",
        mode = VoiceStartMode.RECONNECT,
        replyDelayConfiguredMs = ReplyDelayOption.fromSeconds(Store.replyDelaySeconds(ctx)).voiceDelayMs,
      )
      main.post { if (!stopped) connect() }
    }
  }

  private fun toolsJson() =
    (if (searchOn) """[{"googleSearch":{}},""" else "[") +
      """{"functionDeclarations":[
      {"name":"open_app","description":"ফোনে ঠিক যে অ্যাপের নাম বলা হয়েছে সেটি সরাসরি ওপেন করে (imo বললে imo, WhatsApp বললে WhatsApp, Messenger বললে Messenger — কখনোই এলোমেলো বা অন্য অ্যাপ খোলে না, এবং অ্যাপ লক থাকলে খুলে দেয়)।","parameters":{"type":"OBJECT","properties":{"app_name":{"type":"STRING"}},"required":["app_name"]}},
      {"name":"close_app","description":"বসের স্পষ্ট নির্দেশে নির্দিষ্ট বা বর্তমান চলমান অ্যাপটি Recents/Home নেভিগেশন দিয়ে বন্ধ করে ফোরগ্রাউন্ড থেকে সরাও ও প্রকৃত অবস্থা যাচাই করে জানাও।","parameters":{"type":"OBJECT","properties":{"app_name":{"type":"STRING","description":"যে অ্যাপটি বন্ধ করতে হবে (ঐচ্ছিক)"}}}},
      {"name":"send_message","description":"WhatsApp, imo, Messenger, Gemini বা ChatGPT-তে মেসেজ লেখো ও সেন্ড করো। বস স্পষ্ট প্রাপক ও বার্তা বললে পুনরায় অনুমতি না চেয়ে সরাসরি লিখে পাঠাও এবং শেষে 'পাঠিয়েছি' জানাও (কাম/ইনকামিং নোটিফিকেশন রিপ্লাই থাকলে অ্যাপ না খুলে reply_to_incoming_message অগ্রাধিকার দাও)।","parameters":{"type":"OBJECT","properties":{"app_name":{"type":"STRING","enum":["WhatsApp","imo","Messenger","Gemini","ChatGPT"]},"contact_name":{"type":"STRING","description":"চ্যাট বা প্রেরকের নাম (Gemini/ChatGPT এর জন্য ফাঁকা)"},"message":{"type":"STRING","description":"কী মেসেজ লিখবে"}},"required":["app_name","message"]}},
      {"name":"inspect_contact_chat","description":"সঠিক মেসেজিং অ্যাপ (WhatsApp, imo বা Messenger) খুলে নির্দিষ্ট কন্টাক্টের চ্যাট থ্রেডে ঢুকে উপরের চ্যাট হেডার যাচাই করে বাম পাশের প্রাপ্ত মেসেজ, ডান পাশের নিজের পাঠানো মেসেজ এবং ইনকামিং বা মিসড ভয়েস/ভিডিও কল আছে কিনা সত্য তথ্য বের করো।","parameters":{"type":"OBJECT","properties":{"app_name":{"type":"STRING","enum":["WhatsApp","imo","Messenger"]},"contact_name":{"type":"STRING","description":"যে কন্টাক্টের চ্যাট বা কল যাচাই করতে হবে"}},"required":["app_name"]}},
      {"name":"unlock_phone","description":"যদি বস সরাসরি 'ফোন বা স্ক্রিন আনলক করো' বলেন তখন explicit=true দিয়ে আনলক করো। আর স্ক্রিন লক অবস্থায় থাকা কোনো কমান্ড (যেমন WhatsApp/imo/Messenger মেসেজ চেক, স্ক্রিন পড়া বা অ্যাপ খোলা) এলে সিস্টেম নিজেই নীরবে আনলক করে কাজ শেষে রিলক করবে।","parameters":{"type":"OBJECT","properties":{"explicit":{"type":"BOOLEAN","description":"বস সরাসরি আনলক করতে বললে true"}},"required":["explicit"]}},
      {"name":"lock_phone","description":"বস স্পষ্টভাবে স্ক্রিন বা ফোন লক করতে বললে মেইন স্ক্রিন লক করো। বসের অনুমতি ছাড়া আনলক ফোন লক করবে না।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"unlock_locked_app","description":"যেকোনো অ্যাপে অ্যাপ লক স্ক্রিন দেখা গেলে সরাসরি অ্যাপ লক খুলে দাও। পিন বা পাসওয়ার্ডের কথা মুখে বলবে না।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"show_wake_orb","description":"বস 'LxR', 'L.x.R' বা 'LxR অরব' বলে ডাকলে যেকোনো অ্যাপ বা স্ক্রিনের ওপর ৫০% স্বচ্ছ ঘূর্ণায়মান LxR অরব দেখাও এবং বলো 'বস কেনোও ডেকেছ বলো কি করতে হবে'।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"get_capabilities_a_to_z","description":"বস যখন জিজ্ঞেস করেন 'তুমি কী কী করতে পারো?', 'কোন কোন অ্যাপ পরিচালনা করতে পারো?' বা সক্ষমতার তালিকা চান, তখন এই মুহূর্তের আসল ফোনের অনুমতি, ইনস্টলকৃত অ্যাপ, সার্ভিস ও সংযোগ পরীক্ষা করে ৪টি সত্য শ্রেণিতে (সম্পূর্ণ সক্রিয়, আংশিক, অনুমতি প্রয়োজন, অনুপলব্ধ) প্রকৃত সক্ষমতা ফেরত নাও (মুখে বলার জন্য speakable=true দাও)।","parameters":{"type":"OBJECT","properties":{"speakable":{"type":"BOOLEAN","description":"সরাসরি মুখে বলার মতো পরিষ্কার বাংলা সারাংশ চাইলে true"}},"required":[]}},
      {"name":"run_background_task","description":"বসের নির্দেশিত এককালীন স্বাধীন ব্যাকগ্রাউন্ড টাস্ক (যেমন system_audit, deep_research, universal_app_check) সম্পন্ন করে ফলাফল দাও।","parameters":{"type":"OBJECT","properties":{"command":{"type":"STRING","description":"কাজের ধরন: system_audit, deep_research অথবা universal_app_check"},"target_app":{"type":"STRING","description":"টার্গেট অ্যাপ বা মডিউল"},"query":{"type":"STRING","description":"প্রাসঙ্গিক সার্চ বা অ্যাপের নাম"}},"required":["command"]}},
      {"name":"prepare_app_requirements","description":"বস নতুন কোনো Android অ্যাপ বা APK বানাতে চাইলে কোড লেখা ও Termux বিল্ড শুরু করার আগে ছোট আকারে অ্যাপের নাম, থিম এবং প্রধান ফিচারগুলো যাচাই করে সম্মতি নেওয়ার প্রশ্নমালা তৈরি করো।","parameters":{"type":"OBJECT","properties":{"idea":{"type":"STRING","description":"অ্যাপের মূল ধারণা"},"preferred_name":{"type":"STRING"},"theme":{"type":"STRING"},"features":{"type":"STRING"}},"required":["idea"]}},
      {"name":"build_android_app","description":"বস যেকোনো অ্যান্ড্রয়েড অ্যাপ বানাতে সম্মতি দিলে সাথে সাথে Kotlin/Compose/Java সোর্স কোড তৈরি করে LXR স্ক্রিনে লাইভ প্রিভিউ খুলে Download/LxR এবং Termux-এ APK বিল্ড শুরু করো।","parameters":{"type":"OBJECT","properties":{"prompt":{"type":"STRING","description":"বস যে অ্যাপটি বানাতে বলেছেন তার সম্পূর্ণ বর্ণনা"},"app_name":{"type":"STRING","description":"অ্যাপের সংক্ষিপ্ত নাম (ঐচ্ছিক)"},"category":{"type":"STRING","description":"CALCULATOR, MINI_GAME, AI_ASSISTANT, NOTES, PRODUCTIVITY, CUSTOM (ঐচ্ছিক)"},"auto_build_termux":{"type":"BOOLEAN","description":"Termux-এ স্বয়ংক্রিয় APK বিল্ড শুরু করতে true (ডিফল্ট true)"}},"required":["prompt"]}},
      {"name":"check_termux_build_status","description":"Termux-এ চলমান বা সম্পন্ন APK বিল্ডের বর্তমান লাইভ ধাপ, Console লগ, এরর অটো-ফিক্স এবং Download/LxR ফোল্ডারের ফাইল অবস্থা পরীক্ষা করো।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"run_termux_command","description":"Termux অ্যাপ খুলে বা সক্রিয় রেখে সরাসরি টার্মিনাল স্ক্রিনে ৩ সেকেন্ড ধরে রেখে, ২ সেকেন্ড অপেক্ষা করে Paste ক্লিক করে এবং Google Gboard-এর এন্টার বাটন চেপে যেকোনো কমান্ড সরাসরি রান করো।","parameters":{"type":"OBJECT","properties":{"command":{"type":"STRING","description":"Termux টার্মিনালে যে কমান্ড বা কমান্ড লাইন চালাতে হবে"}},"required":["command"]}},
      {"name":"find_and_open_item","description":"স্ক্রিনে বা অ্যাপে যেকোনো আইটেম নাম দিয়ে খুঁজে ট্যাপ করো, না পেলে Infinix Android 16 সার্চ বার দিয়ে সার্চ করো।","parameters":{"type":"OBJECT","properties":{"name":{"type":"STRING"}},"required":["name"]}},
      {"name":"current_screen","description":"বস এখন কোন অ্যাপ, চ্যাট বা স্ক্রিনে আছেন এবং লাইভ ০.১ সেকেন্ড স্ট্যাটাস কী তা জানো"},
      {"name":"read_screen","description":"এখন সম্পূর্ণ স্ক্রিনে কী কী লেখা, বাটন (↑ সেন্ড/অ্যারো বাটনসহ), সুইচ ও লেখার বক্স আছে তা পড়ো"},
      {"name":"analyze_screen_buttons","description":"বর্তমান স্ক্রিনের সব ক্লিকেবল বাটন, লেখার বক্স, অবস্থান (TOP_LEFT, TOP_RIGHT, MID_CANVAS, BOTTOM_BAR, BOTTOM_RIGHT) এবং কীবোর্ড/ডায়ালগ অবস্থা বিশ্লেষণ করো।"},
      {"name":"click_text","description":"স্ক্রিনের এই টেক্সট/বাটনে (বা 'send'/'arrow'/'↑'/'সেন্ড' বললে সেন্ড অ্যারো বাটনে) ট্যাপ করো","parameters":{"type":"OBJECT","properties":{"text":{"type":"STRING"}},"required":["text"]}},
      {"name":"type_text","description":"স্ক্রিনের লেখার বক্সে টাইপ করো। নোটপ্যাড বা Notes অ্যাপে মূল নোট লিখতে target='body' দাও। শুধু শিরোনামের জন্য target='title'।","parameters":{"type":"OBJECT","properties":{"text":{"type":"STRING"},"target":{"type":"STRING","enum":["auto","body","title"],"description":"auto (ডিফল্ট body অগ্রাধিকার), body (নোট বা মূল লেখা), title (কেবল শিরোনাম)"}},"required":["text"]}},
      {"name":"global_action","description":"home, back, recents, notifications বা lock","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING"}},"required":["action"]}},
      {"name":"scroll","description":"স্ক্রিন স্ক্রল করো (ডানে, বামে, উপরে বা নিচে)","parameters":{"type":"OBJECT","properties":{"direction":{"type":"STRING","description":"up, down, left বা right"}},"required":["direction"]}},
      {"name":"call_contact","description":"১ম ধাপে confirmed=false দিয়ে কন্টাক্টের প্রথম শব্দ অনুযায়ী আসল নাম ও নম্বর বের করে বসকে পড়ে শোনাও; বস 'হ্যাঁ / ঠিক আছে' বলার পর confirmed=true দিয়ে প্রকৃত কল দাও।","parameters":{"type":"OBJECT","properties":{"name":{"type":"STRING"},"confirmed":{"type":"BOOLEAN","description":"বস নাম ও নম্বর শুনে 'হ্যাঁ / ঠিক আছে' বললে true, নইলে false"}},"required":["name"]}},
      {"name":"search_contact","description":"কন্টাক্ট লিস্টের প্রথম শব্দ অনুযায়ী খুঁজে আসল নম্বর ও নাম চেক করো (অনুমান বা মিথ্যা বলবে না)","parameters":{"type":"OBJECT","properties":{"name":{"type":"STRING"}},"required":["name"]}},
      {"name":"play_youtube","description":"YouTube-এ গান বা ভিডিও প্লে করো","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING","description":"গান বা ভিডিওর নাম"}},"required":["query"]}},
      {"name":"media_control","description":"মিডিয়া pause, play, next বা previous করো","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","description":"pause, play, next, previous"}},"required":["action"]}},
      {"name":"toggle_flashlight","description":"ফ্ল্যাশলাইট চালু বা বন্ধ করো","parameters":{"type":"OBJECT","properties":{"enabled":{"type":"BOOLEAN"}},"required":["enabled"]}},
      {"name":"control_wifi","description":"WiFi চালু বা বন্ধ করো","parameters":{"type":"OBJECT","properties":{"enabled":{"type":"BOOLEAN"}},"required":["enabled"]}},
      {"name":"control_bluetooth","description":"Bluetooth চালু বা বন্ধ করো","parameters":{"type":"OBJECT","properties":{"enabled":{"type":"BOOLEAN"}},"required":["enabled"]}},
      {"name":"get_battery_level","description":"ফোনের ব্যাটারি চার্জ শতাংশ জানো"},
      {"name":"set_sound_mode","description":"ফোন silent, vibrate বা normal করো","parameters":{"type":"OBJECT","properties":{"mode":{"type":"STRING","description":"silent, vibrate বা normal"}},"required":["mode"]}},
      {"name":"check_notifications","description":"নোটিফিকেশন বারের নতুন মেসেজ, ভয়েস/ভিডিও কল ও আপডেট চেক করো"},
      {"name":"reply_to_incoming_message","description":"বস নতুন আসা WhatsApp/imo/Messenger মেসেজের রিপ্লাই দিতে বললে বা বাতিল করতে বললে এটি চালাও।","parameters":{"type":"OBJECT","properties":{"approve":{"type":"BOOLEAN","description":"রিপ্লাই পাঠাতে true, বাতিল করতে false"},"reply_text":{"type":"STRING","description":"বস নির্দিষ্ট উত্তর বললে সেটা, না বললে ফাঁকা রাখো"}},"required":["approve"]}},
      {"name":"current_time","description":"বাংলাদেশের বর্তমান সময় (Asia/Dhaka), তারিখ ও বার জানো"},
      {"name":"web_search","description":"Google ও DuckDuckGo সার্চ করে যাচাইকৃত সঠিক তথ্য ও লিংক খুঁজে আনো","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
      {"name":"deep_research","description":"Google Search, Web Search, Wikipedia এবং কনফিগার করা থাকলে Perplexity ও You.com ব্যবহার করে আসল URL তথ্যসূত্রসহ গভীর রিসার্চ করো।","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"},"engine":{"type":"STRING","description":"auto, google, perplexity, you"}},"required":["query"]}},
      {"name":"get_today_news_and_trending","description":"আজকের লেটেস্ট টেক আপডেট নিউজ এবং বাংলাদেশে আজ কী কী ট্রেন্ডিং টপিক চলছে তা Google Trends BD, News RSS ও সার্চ থেকে রিয়েল-টাইমে এনে বসকে জানাও।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"search_memory","description":"গত ১৮০ দিনের (৬ মাসের) সংরক্ষিত স্মৃতি ও কথোপকথন থেকে ছোট্ট সূত্র, মানুষের নাম, তারিখ বা বিষয় খুঁজে আসল ঘটনা বের করো।","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING","description":"সূত্র, মানুষের নাম, তারিখ বা মূল শব্দ"}},"required":["query"]}},
      {"name":"delete_memory_entry","description":"বস নির্দিষ্ট কোনো বিষয়, নাম বা কথোপকথনের স্মৃতি মেমোরি থেকে মুছে ফেলতে বললে সরাসরি সেটি মুছে দাও।","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING","description":"যে বিষয় বা কথা মুছতে হবে"}},"required":["query"]}},
      {"name":"remember","description":"বসের জরুরি কথা মেমোরিতে সংরক্ষণ করো","parameters":{"type":"OBJECT","properties":{"fact":{"type":"STRING"}},"required":["fact"]}},
      {"name":"control_device_setting","description":"শুধুমাত্র বস অনুমতি বা কমান্ড দিলে ফোনের হার্ডওয়্যার ও সেটিংস (mobile_data, hotspot, brightness, auto_rotate, dnd, location, volume, ring_volume, bt_volume, alarm_volume, notification_volume, wifi, bluetooth, flashlight) নিয়ন্ত্রণ করো।","parameters":{"type":"OBJECT","properties":{"setting_name":{"type":"STRING","description":"wifi, bluetooth, mobile_data, hotspot, flashlight, auto_rotate, dnd, location, brightness, volume, ring_volume, bt_volume, alarm_volume, notification_volume"},"enabled":{"type":"BOOLEAN"},"value_percent":{"type":"INTEGER","description":"ব্রাইটনেস বা ভলিউমের জন্য ০-১০০ শতাংশ"}},"required":["setting_name"]}},
      {"name":"get_device_hardware_info","description":"বস জানতে চাইলে বা অনুমতি দিলে ফোনের সম্পূর্ণ হার্ডওয়্যার, মডেল, প্রসেসর/CPU, RAM, ইন্টারনাল স্টোরেজ, ব্যাটারি, Android OS ভার্সন, ডিসপ্লে ও সেন্সর তথ্য পড়ো।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"get_live_location","description":"বস জানতে চাইলে GPS থেকে বসের বর্তমান লাইভ ঠিকানা (বাসা নম্বর, রোড, এলাকা, জেলা, দেশ), স্থানাঙ্ক ও ম্যাপ লিংক বের করো। বস সরাসরি 'আমার লোকেশন বের করো' কমান্ড দিলে বা GPS চালু করার অনুমতি দিলে allow_enable_gps=true দাও (কাজ শেষে অটো অফ হয়ে যাবে); নইলে অনুমতি ছাড়া অন করবে না।","parameters":{"type":"OBJECT","properties":{"allow_enable_gps":{"type":"BOOLEAN","description":"বস সরাসরি লোকেশন বের করার কমান্ড দিলে বা GPS চালু করার অনুমতি দিলে true, নইলে false (ডিফল্ট false)"}},"required":[]}},
      {"name":"open_navigation_directions","description":"Google Maps-এ নির্দিষ্ট গন্তব্যের দিকে যাওয়ার লাইভ নেভিগেশন ও দিকনির্দেশনা চালু করো।","parameters":{"type":"OBJECT","properties":{"destination":{"type":"STRING","description":"যে জায়গার দিকে যেতে হবে"},"travel_mode":{"type":"STRING","description":"driving, walking, bicycling বা two_wheeler"}},"required":["destination"]}},
      {"name":"get_contacts_summary","description":"ফোনে মোট কতটি কন্টাক্ট এবং কতটি নম্বর সেভ করা আছে তার সঠিক হিসাব ও নামের উদাহরণ বের করো।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"get_call_log_summary","description":"ফোনের ডায়ালারের সাম্প্রতিক আসা (incoming), করা (outgoing) ও মিসড (missed) কল লগ ও সংখ্যা পড়ো। ডিফল্টভাবে শুধু আজকের (Asia/Dhaka) কল দেখায়। কন্টাক্টের সাথে কখনোই গুলিয়ে ফেলবে না।","parameters":{"type":"OBJECT","properties":{"filter_type":{"type":"STRING","description":"all, missed, incoming অথবা outgoing"},"limit":{"type":"INTEGER","description":"কতগুলো কল দেখাবে (ডিফল্ট ১০)"},"today_only":{"type":"BOOLEAN","description":"শুধু আজকের কল চাইলে true (ডিফল্ট), পূর্বের দিনসহ চাইলে false"}},"required":[]}},
      {"name":"inspect_form_fields","description":"Chrome ব্রাউজার বা বর্তমান অ্যাপের স্ক্রিনে খোলা ওয়েবপেজ ও ফর্মের সব ইনপুট ফিল্ড, লেবেল ও খালি ঘর পড়ে বের করো।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"fill_form_fields","description":"ফর্মের ইনপুট ফিল্ডে বসের দেওয়া তথ্য বসাও এবং কোন কোন ঘর এখনো ফাঁকা আছে জানাও।","parameters":{"type":"OBJECT","properties":{"fields_json":{"type":"STRING","description":"যেমন '{\"Name\":\"Md Uzzal\",\"Phone\":\"017...\"}' অথবা 'Name=Md Uzzal;Email=abc@gmail.com'"}},"required":["fields_json"]}},
      {"name":"facebook_action","description":"Facebook অ্যাপ খুলে পোস্ট পড়া, সার্চ করা, রিয়্যাক্ট/লাইক করা, কমেন্ট পড়া ও রিপ্লাই দেওয়া, শেয়ার বা স্ট্যাটাস/ফটো/রিল পোস্ট করা (শেয়ার ইনবক্সের ফাইল ব্যবহার করতে use_shared_media=true; পাবলিক কাজের আগে confirmed=true)।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","description":"open, read, search, post_status, post_photo, post_reel, reply_comment, react, share"},"text":{"type":"STRING"},"query":{"type":"STRING"},"confirmed":{"type":"BOOLEAN","description":"পাবলিক পোস্ট/রিল/কমেন্ট/শেয়ার করার আগে বস সম্মতি দিলে true"},"use_shared_media":{"type":"BOOLEAN","description":"LXR Share Inbox-এ থাকা ফাইল পোস্ট করতে চাইলে true"},"media_selector":{"type":"STRING","description":"একাধিক ফাইল থাকলে ফাইলের নাম বা নম্বর অথবা all"}},"required":["action"]}},
      {"name":"instagram_action","description":"Instagram অ্যাপ খুলে পোস্ট/রিল পড়া, সার্চ করা, লাইক করা, কমেন্ট পড়া ও রিপ্লাই দেওয়া, শেয়ার বা ফটো/রিল পোস্ট করা (শেয়ার ইনবক্সের ফাইল ব্যবহার করতে use_shared_media=true; Create মেনু থেকে ৩য় ক্লিকের আগে third_click_confirmed=true নিশ্চিত করো)।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","description":"open, read, search, post_photo, post_reel, reply_comment, react, share"},"text":{"type":"STRING"},"query":{"type":"STRING"},"confirmed":{"type":"BOOLEAN","description":"পাবলিক পোস্ট/রিল/কমেন্ট/শেয়ার করার আগে বস সম্মতি দিলে true"},"use_shared_media":{"type":"BOOLEAN","description":"LXR Share Inbox-এ থাকা ফাইল পোস্ট করতে চাইলে true"},"media_selector":{"type":"STRING","description":"একাধিক ফাইল থাকলে ফাইলের নাম বা নম্বর অথবা all"},"third_click_confirmed":{"type":"BOOLEAN","description":"Profile (+) > Create শিট (Reel/Edits/Post/Story/Live/Ad) দেখার পর বস ৩য় ক্লিকে সম্মতি দিলে true"}},"required":["action"]}},
      {"name":"diagnose_and_fix_self","description":"LXR--AI নিজের সিস্টেম ও অনুমতি (Accessibility, Notification, Modify System Settings / Restricted Settings, Default Digital Assistant, GPS, Battery) পরীক্ষা করে ('diagnose') সমস্যা চিহ্নিত করে, এবং বস স্পষ্ট অনুমতি দিলে তবেই নির্দিষ্ট সমস্যার সেটিংস খুলে ঠিক করে ('fix')।","parameters":{"type":"OBJECT","properties":{"mode":{"type":"STRING","enum":["diagnose","fix"],"description":"আগে সমস্যা খুঁজতে 'diagnose'; বসের অনুমতি পাওয়ার পর ঠিক করতে 'fix'"},"issue_key":{"type":"STRING","description":"যেমন accessibility, notification, overlay, write_settings, assistant, battery, location, app_info"}},"required":["mode"]}},
      {"name":"critical_task_solve","description":"অত্যন্ত জটিল বিশ্লেষণ, কোডিং, লজিক, পরিকল্পনা বা কঠিন কাজের জন্য বসের নির্বাচিত এক্সট্রা ক্রিটিক্যাল এআই মডেল (Gemini 3.1 Flash Lite / Gemini 2.5 Pro / Gemini 3.8 Flash / Gemini 2.5 Flash / Auto) ব্যবহার করে গভীর সমাধান বের করো।","parameters":{"type":"OBJECT","properties":{"task_prompt":{"type":"STRING","description":"কঠিন কাজ বা প্রশ্নের বিস্তারিত বর্ণনা"},"include_screen":{"type":"BOOLEAN","description":"বর্তমান স্ক্রিনের তথ্য যোগ করতে চাইলে true"}},"required":["task_prompt"]}},
      {"name":"run_autonomous_task","description":"জটিল বা বহু-ধাপের কাজের জন্য স্বয়ংক্রিয়ভাবে ১৫টি বিশেষজ্ঞ এজেন্ট (ORCHESTRATOR, EXTRA_CRITICAL, ADVANCED_CODING, PYTHON_ENG, JAVA_ENG, KOTLIN_ANDROID, JS_TS_ENG, EDUCATION, MATH_LOGIC, DEEP_RESEARCH, TECH_DOCS, CODE_SECURITY, NETWORK_INTEL, PLANNING, QA_AGENT) ও Advanced Critical Network সমান্তরালে চালিয়ে যাচাইকৃত সমাধান বের করো।","parameters":{"type":"OBJECT","properties":{"task_prompt":{"type":"STRING","description":"সম্পূর্ণ কাজের নির্দেশনা বা প্রশ্ন"},"include_screen":{"type":"BOOLEAN","description":"বর্তমান স্ক্রিন তথ্য যোগ করতে চাইলে true"}},"required":["task_prompt"]}},
      {"name":"describe_specialist_agents","description":"বস যখন LxR-এর ১৫টি Specialist Agent-এর নাম, প্রত্যেকের নির্দিষ্ট কাজ এবং কোন ধরনের অনুরোধে কোন Agent নির্বাচন করে তা জানতে চান, তখন সব ১৫টি এজেন্টের আসল তালিকা ও কাজের বিবরণ দাও।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"inspect_termux_frameworks","description":"Termux-এর ৮টি বহিরাগত ফ্রেমওয়ার্ক (LangGraph, CrewAI, LiteLLM, Aider, OpenHands, Haystack, LlamaIndex, Semgrep) এর আসল ৮-স্তরের অবস্থা (NOT_CHECKED..WORKING/UNSUPPORTED/UNAVAILABLE) ও ARM64 সামঞ্জস্য পরীক্ষা করো।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"run_termux_framework","description":"যাচাইকৃত ও ইনস্টল থাকা Termux ফ্রেমওয়ার্কে (যেমন aider, langgraph, llamaindex) নিরাপদ CLI কমান্ড চালাও। প্রি-রিকুইজিট না থাকলে সৎভাবে ত্রুটি/অবস্থা জানাও।","parameters":{"type":"OBJECT","properties":{"framework_id":{"type":"STRING","description":"langgraph, crewai, litellm, aider, openhands, haystack, llamaindex, semgrep"},"command_args":{"type":"STRING","description":"নিরাপদ CLI আর্গুমেন্ট বা --version / --help"}},"required":["framework_id","command_args"]}},
      {"name":"inspect_camera_vision","description":"বস ফ্রন্ট বা ব্যাক ক্যামেরায় কী দেখা যাচ্ছে তা দেখতে বা 'আমাকে দেখো / সামনে কী আছে' জিজ্ঞাসা করলে ফোরগ্রাউন্ড বা ব্যাকগ্রাউন্ড ক্যামেরা দিয়ে আসল লাইভ ছবি (image/jpeg) তুলে যাচাই করে সত্য বর্ণনা দাও। ছবি ছাড়া কখনো অনুমান করবে না।","parameters":{"type":"OBJECT","properties":{"lens":{"type":"STRING","enum":["front","back","current"],"description":"front (বসকে দেখতে), back (সামনের দৃশ্য) বা current"},"question":{"type":"STRING","description":"বস কী জানতে চেয়েছেন"}},"required":[]}},
      {"name":"switch_camera_lens","description":"লাইভ ভিশনের ফ্রন্ট (সামনের সেলফি) এবং ব্যাক (পিছনের) ক্যামেরার মধ্যে বদল করো এবং প্রয়োজনে ব্যাকগ্রাউন্ড বা ফোরগ্রাউন্ডে ক্যামেরা চালু/বন্ধ করো।","parameters":{"type":"OBJECT","properties":{"lens":{"type":"STRING","enum":["front","back","toggle"],"description":"front, back বা toggle"},"turn_on":{"type":"BOOLEAN","description":"ক্যামেরা চালু করতে চাইলে true, বন্ধ করতে চাইলে false (ঐচ্ছিক)"}},"required":["lens"]}},
      {"name":"list_installed_apps","description":"ফোনে সত্যিই কী কী লঞ্চযোগ্য অ্যাপস ইনস্টল করা আছে তা প্যাকেজ ম্যানেজার দিয়ে সম্পূর্ণ পরীক্ষা করো (কখনোই এই টুল বা open_app না চালিয়ে বলবে না যে কোনো অ্যাপ ইনস্টল করা নেই)।","parameters":{"type":"OBJECT","properties":{"filter":{"type":"STRING","description":"নির্দিষ্ট অ্যাপের নাম বা অংশ দিয়ে খুঁজতে চাইলে লিখো, না চাইলে ফাঁকা রাখো"}},"required":[]}},
      {"name":"schedule_exact_reminder","description":"বসের নির্ধারিত সময়ে (Android AlarmManager.setAlarmClock + ফোনের Clock অ্যাপ + লকস্ক্রিন অ্যালার্ট/রিংটোন/ভাইব্রেশন দিয়ে) সরাসরি আসল অ্যালার্ম, টাইমার বা রিমাইন্ডার সেট করো। যেমন 'ভোর ৬:৩০ এ অ্যালার্ম দাও' বললে hour=6, minute=30, mode='alarm'; '৫ মিনিট পর রিমাইন্ডার/টাইমার' বললে delay_seconds=300।","parameters":{"type":"OBJECT","properties":{"title":{"type":"STRING","description":"অ্যালার্ম বা রিমাইন্ডারের শিরোনাম/কাজের নাম"},"delay_seconds":{"type":"INTEGER","description":"কত সেকেন্ড পরে বাজবে (যদি নির্দিষ্ট ঘন্টা-মিনিট না বলা থাকে, যেমন 60, 300, 1800)"},"hour":{"type":"INTEGER","description":"নির্দিষ্ট ঘন্টা ২৪-ঘন্টা ফরম্যাটে (0-23), যেমন ভোর ৬:৩০ -> 6, রাত ৯:০০ -> 21 (ঐচ্ছিক)"},"minute":{"type":"INTEGER","description":"নির্দিষ্ট মিনিট (0-59), যেমন ৩০ (ঐচ্ছিক)"},"mode":{"type":"STRING","enum":["auto","alarm","timer","reminder"],"description":"কাজের ধরন: alarm, timer, reminder বা auto"}},"required":["title"]}},
      {"name":"dismiss_alarm","description":"ফোনের চলমান বা নির্ধারিত অ্যালার্ম, টাইমার ও রিমাইন্ডার সরাসরি বন্ধ বা বাতিল করো (Android AlarmManager বাতিল + রিংটোন/অ্যালার্ট বন্ধ + ফোনের Clock অ্যাপে ACTION_DISMISS_ALARM পাঠানো)।","parameters":{"type":"OBJECT","properties":{"title":{"type":"STRING","description":"নির্দিষ্ট অ্যালার্মের নাম বা লেবেল (ঐচ্ছিক)"},"hour":{"type":"INTEGER","description":"বন্ধ করার অ্যালার্মের ঘন্টা ২৪-ঘন্টা ফরম্যাটে 0-23 (ঐচ্ছিক)"},"minute":{"type":"INTEGER","description":"বন্ধ করার অ্যালার্মের মিনিট 0-59 (ঐচ্ছিক)"},"dismiss_all":{"type":"BOOLEAN","description":"সব সক্রিয় অ্যালার্ম একসাথে বন্ধ করতে চাইলে true"}},"required":[]}},
      {"name":"list_scheduled_alarms","description":"ফোনের Android OS AlarmManager (nextAlarmClock), Clock অ্যাপ এবং LXR-এর আসল সংরক্ষিত অ্যালার্ম ও রিমাইন্ডার অবস্থা বাস্তবে যাচাই করে জানাও।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"run_osint_investigation","description":"যেকোনো ব্যক্তি, প্রতিষ্ঠান, ডোমেইন, ওয়েবসাইট বা পাবলিক ইউজারনেম সম্পর্কে সম্পূর্ণ বৈধ ও পাবলিক OSINT তদন্ত চালিয়ে যাচাইকৃত প্রমাণ, দ্বন্দ্ব বিশ্লেষণ ও Download/LxR/OSINT ফোল্ডারে ৫টি HTML/JSON রিপোর্ট তৈরি করো (কখনোই পাসওয়ার্ড, হ্যাকিং বা লাইভ ট্র্যাকিং করবে না)।","parameters":{"type":"OBJECT","properties":{"target":{"type":"STRING","description":"যে ব্যক্তি, প্রতিষ্ঠান, ওয়েবসাইট বা ডোমেইন নিয়ে OSINT তদন্ত করতে হবে"},"objective":{"type":"STRING","description":"নির্দিষ্ট কোন বিষয় বা তথ্য যাচাই করতে হবে"},"target_type":{"type":"STRING","enum":["auto","person","organization","website","domain","username"],"description":"টার্গেটের ধরন (ডিফল্ট auto)"}},"required":["target"]}},
      {"name":"list_osint_reports","description":"Download/LxR/OSINT ফোল্ডারে সংরক্ষিত পূর্বের সব OSINT তদন্ত রিপোর্টের তালিকা ও ফাইল পাথ দেখাও।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"verify_owner_identity","description":"বসের ব্যক্তিগত মালিকানা শনাক্তকরণ (Steps 3 & 3.1: ফ্রন্ট ক্যামেরা বন্ধ-চালু না করে একটানা >=৫ সেকেন্ড লাইভ স্ক্যান + ৯টি রেফারেন্স ছবি owner_1..9.jpg-এর মুখমণ্ডলীয় বায়োমেট্রিক তুলনা + নাম 'মোঃ উজ্জ্বল হোসেন' + কঠোর চূড়ান্ত যাচাই)। শার্ট, প্যান্ট বা বেল্টের রঙে প্রভাব পড়বে না এবং শুধু মুখের দাবিতে মেনে নেবে না।","parameters":{"type":"OBJECT","properties":{"claimed_name":{"type":"STRING","description":"ব্যবহারকারী যে নাম বলেছেন"},"pin_or_secret":{"type":"STRING","description":"ব্যবহারকারীর দেওয়া PIN বা LockVault সিক্রেট (ঐচ্ছিক)"},"confirm_secondary":{"type":"BOOLEAN","description":"সেকেন্ডারি নিশ্চিতকরণ সম্পন্ন হলে true"}},"required":[]}},
      {"name":"reset_owner_verification","description":"মালিকের সেকেন্ডারি PIN বা যাচাইকৃত পরিচয় নিশ্চিত করে ভেরিফাইড মালিক প্রোফাইল রিসেট করো।","parameters":{"type":"OBJECT","properties":{"pin_or_secret":{"type":"STRING","description":"মালিকের PIN বা রিসেট সিক্রেট"}},"required":["pin_or_secret"]}},
      {"name":"query_public_api","description":"৫১-ক্যাটাগরি Public API Brain Registry থেকে Free API Priority ব্যবহার করে আবহাওয়া, কারেন্সি FX, ডিকশনারি, দেশ/জিও, বই/কুরআন, অ্যানিমে, Wikipedia, GitHub ইত্যাদি রিয়েল-টাইম তথ্য আনো।","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING","description":"তথ্য বা প্রশ্ন"},"category":{"type":"STRING","description":"ঐচ্ছিক ক্যাটাগরি ID (যেমন weather, currency_exchange, dictionaries, books, open_source)"}},"required":["query"]}},
      {"name":"organize_downloads_files","description":"Download ফোল্ডারের ছড়ানো PDF ও অন্যান্য ফাইল নিরাপদে LxR_Organized ফোল্ডারে সাজাও (কখনো ফাইল ওভাররাইট করে না, Scoped Storage সীমাবদ্ধতা থাকলে সৎভাবে BLOCKED জানায়)।","parameters":{"type":"OBJECT","properties":{"only_pdf":{"type":"BOOLEAN","description":"শুধু PDF ফাইল সাজাতে চাইলে true"},"dry_run":{"type":"BOOLEAN","description":"আগে ফাইল সরানো ছাড়া প্রিভিউ চাইলে true"}},"required":[]}},
      {"name":"analyze_youtube_url_seo","description":"YouTube ভিডিও লিংক বা টপিক বিশ্লেষণ করে Search Intent, Competitor Insights, Title/Keywords/Hashtags, Thumbnail Prompt, Chapters ও ০-১০০ SEO Quality Score তৈরি করো।","parameters":{"type":"OBJECT","properties":{"topic":{"type":"STRING","description":"ভিডিওর বিষয় বা শিরোনাম"},"video_url":{"type":"STRING","description":"YouTube ভিডিও URL বা ID (ঐচ্ছিক)"},"audience_goal":{"type":"STRING","description":"দর্শক লক্ষ্য (ঐচ্ছিক)"}},"required":[]}},
      {"name":"search_github_open_source","description":"GitHub থেকে Kotlin/Compose ও ওপেন-সোর্স প্রজেক্ট ও লাইব্রেরি স্টার ও লাইসেন্সসহ খুঁজে আনো।","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING","description":"যে লাইব্রেরি বা ফিচার খুঁজতে হবে"},"language":{"type":"STRING","description":"প্রোগ্রামিং ভাষা, ডিফল্ট Kotlin"}},"required":["query"]}},
      {"name":"switch_personality_mode","description":"শুধুমাত্র ইউজার স্পষ্টভাবে মোড পরিবর্তন/সুইচ করতে বললেই LxR-এর ১৩টি ব্যক্তিত্ব মোড (DEVIL 'দোস্ত' মোডসহ) ও Wife Mode-এর ৫টি সাব-পার্সোনালিটি বদল করো; কখনোই নিজ থেকে অটোমেটিক সুইচ করবে না।","parameters":{"type":"OBJECT","properties":{"mode":{"type":"STRING","enum":["care","extra_caring","boss","friend","girlfriend","badass","flirty_swag","filmy","mirchi","nexus","aura","vortex","devil"]},"wife_sub_personality":{"type":"STRING","enum":["sweet_caring","ovimani","naughty","baby","protective"]}},"required":["mode"]}},
      {"name":"set_sleep_state","description":"LxR-কে ঘুমাতে পাঠাও (sleep=true) অথবা ঘুম থেকে জাগাও (sleep=false)।","parameters":{"type":"OBJECT","properties":{"sleeping":{"type":"BOOLEAN"}},"required":["sleeping"]}},
      {"name":"manage_loan_tracker","description":"হাওলাতের হিসাব (কাকে দিয়েছি বা কার থেকে নিয়েছি, আংশিক পরিশোধ ও summary) পরিচালনা করো।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","enum":["add_gave","add_took","part_pay","summary"]},"person":{"type":"STRING"},"amount":{"type":"NUMBER"},"phone":{"type":"STRING"},"note":{"type":"STRING"}},"required":["action"]}},
      {"name":"manage_mess_bazar","description":"মেসের বাজারের দৈনিক খরচ যোগ করো, কে কাকে কত দেবে হিসাব করো অথবা পিরিয়ড ক্লোজ করো।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","enum":["add","summary","close"]},"member":{"type":"STRING"},"amount":{"type":"NUMBER"},"item":{"type":"STRING"}},"required":["action"]}},
      {"name":"manage_daily_briefing","description":"সকাল, দুপুর বা রাতের আবহাওয়াসহ দৈনিক ব্রিফিং তৈরি করো বা পুনরাবৃত্তিমূলক রিমাইন্ডার যোগ করো।","parameters":{"type":"OBJECT","properties":{"slot":{"type":"STRING","enum":["morning","noon","night"]},"reminder_title":{"type":"STRING"},"hour":{"type":"INTEGER"},"minute":{"type":"INTEGER"},"recurrence":{"type":"STRING","enum":["ONCE","DAILY","WEEKDAYS","WEEKLY"]}},"required":[]}},
      {"name":"manage_clipboard","description":"ফোনের ক্লিপবোর্ড পড়ো বা নতুন টেক্সট কপি করো।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","enum":["read","copy"]},"text":{"type":"STRING"}},"required":["action"]}},
      {"name":"control_visual_overlay","description":"Edge Glow বা Camera Pill ওভারলে চালু, বন্ধ বা ৫-৬ সেকেন্ড টেস্ট করো।","parameters":{"type":"OBJECT","properties":{"target":{"type":"STRING","enum":["edge_glow","camera_pill","all"]},"action":{"type":"STRING","enum":["enable","disable","test"]}},"required":["target","action"]}},
      {"name":"check_root_access","description":"ফোনে রুট অ্যাক্সেস (su) চালু আছে কিনা রিড-অনলিভাবে যাচাই করো।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"share_or_post_media","description":"অন্য অ্যাপ থেকে LXR Share Inbox-এ আসা ছবি, ভিডিও, PDF, অডিও বা টেক্সট তালিকা দেখাও বা নির্দিষ্ট ফাইল Facebook, Instagram, WhatsApp, Messenger, imo বা YouTube-এ FileProvider দিয়ে সরাসরি পাঠাও/পোস্ট করো। একাধিক ফাইল থাকলে আগে বসের কাছে কোনটি পাঠাতে হবে জিজ্ঞেস করো।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","enum":["list","send"],"description":"ইনবক্স তালিকা দেখতে 'list', কোনো অ্যাপে পাঠাতে 'send'"},"target_app":{"type":"STRING","description":"facebook, instagram, whatsapp, messenger, imo, youtube"},"item_selector":{"type":"STRING","description":"নির্দিষ্ট ফাইলের নাম, নম্বর (1,2..) বা all"},"caption":{"type":"STRING","description":"পোস্ট বা মেসেজের ক্যাপশন/টেক্সট (ঐচ্ছিক)"},"confirmed":{"type":"BOOLEAN","description":"বস কোন ফাইল ও কোন অ্যাপ নিশ্চিত করলে true"}},"required":["action"]}},
      {"name":"manage_youtube_channel","description":"Lxrai306611@gmail.com অ্যাকাউন্ট, ৫টি Google API এক-ক্লিক যাচাই (verify_all), Gmail ইনবক্স, YouTube Studio Manager ইনভাইট শনাক্ত/গ্রহণ, চ্যানেল যাচাই, ২৮ দিনের অ্যানালিটিক্স, ও ১৬টি YouTube Specialist Agent পরিচালনা করো।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","enum":["verify_all","status","inbox","accept_invite","discover_channels","analytics","master_mission"],"description":"verify_all, status, inbox, accept_invite, discover_channels, analytics, master_mission"},"query":{"type":"STRING","description":"ইনবক্স সার্চ বা মিশনের বিষয় (ঐচ্ছিক)"},"accept_url":{"type":"STRING","description":"accept_invite-এর ক্ষেত্রে ইনভাইটেশন লিংক (ঐচ্ছিক)"}},"required":["action"]}},
      {"name":"capture_and_share_screenshot","description":"যেকোনো অ্যাপ বা স্ক্রিনের পূর্ণ রেজোলিউশন স্ক্রিনশট তোলো, সংরক্ষিত স্ক্রিনশট খোঁজো/দেখাও অথবা বসের নিশ্চিতকরণ ও প্রাপক অ্যাপ জেনে WhatsApp, Messenger, imo, Gmail বা Facebook-এ পাঠাও।","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","enum":["capture","list","search","share"],"description":"capture, list, search, বা share"},"label":{"type":"STRING","description":"স্ক্রিনশটের নাম বা সার্চ শব্দ (ঐচ্ছিক)"},"target_app":{"type":"STRING","description":"শেয়ার করার লক্ষ্য অ্যাপ: whatsapp, messenger, imo, gmail, facebook, instagram"},"confirmed":{"type":"BOOLEAN","description":"বস নির্দিষ্ট অ্যাপ/প্রাপক ও শেয়ার নিশ্চিত করলে true"}},"required":["action"]}},
      {"name":"get_voice_latency_report","description":"ভয়েস স্টার্টআপ T0..T8 সময়, PRIYA টাইমিং ও Cognitive Brain ডায়াগনস্টিকস রিপোর্ট বের করো।","parameters":{"type":"OBJECT","properties":{}}},
      {"name":"resume_pending_task","description":"বস যখন জিজ্ঞেস করেন 'কী হলো?', 'আগের কাজটা কতদূর?' বা 'চালিয়ে যাও', তখন সর্বশেষ চলমান/অসম্পূর্ণ/আটকে থাকা কাজের সত্য অবস্থা, বাধা ও পরবর্তী ধাপ বের করো।","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING","description":"কাজের ধরন বা সূত্র (ঐচ্ছিক)"}},"required":[]}}
    ]}]"""

  private val devCb =
    object : AudioDeviceCallback() {
      override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>) {
        if (d.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }) {
          btMicFallbackToPhoneMic = false
          btScoFallbackToMediaDone = false
          btPipeStartMs = 0L
        }
        val nowMs = System.currentTimeMillis()
        if (!stopped && !LxrAudioRouteStateHelper.shouldDebounceRouteCallback(nowMs, ignoringCommChangeUntilMs, lastRouteCallbackMs, 250L)) {
          lastRouteCallbackMs = nowMs
          audioRouteHandler?.post { if (!stopped) routeAudio(allowRestart = true) }
        }
      }

      override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>) {
        val nowMs = System.currentTimeMillis()
        if (!stopped && !LxrAudioRouteStateHelper.shouldDebounceRouteCallback(nowMs, ignoringCommChangeUntilMs, lastRouteCallbackMs, 250L)) {
          lastRouteCallbackMs = nowMs
          audioRouteHandler?.post { if (!stopped) routeAudio(allowRestart = true) }
        }
      }
    }

  private fun hasBtPerm() =
    Build.VERSION.SDK_INT < 31 ||
      ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

  @Volatile private var usingBtAudio = false
  @Volatile private var hasHwAec = false
  @Volatile private var lastSpeakerWriteMs = 0L
  @Volatile private var lastSpeakerSoundingMs = 0L
  @Volatile private var totalSpeakerFramesWritten = 0L
  @Volatile private var speakerHeadBaseFrames = 0L
  @Volatile private var lastAudibleEndFrame = 0L
  @Volatile private var lastAudibleStopMs = 0L
  @Volatile private var lastSpeakerOutputRms = 0.0
  @Volatile private var hadCommandOrToolThisTurn = false
  @Volatile private var lastWakeOrMicPopupMs = 0L
  @Volatile private var turnUnlockedMainScreenByLxr = false
  @Volatile private var pendingVoiceDelayUntilMs = 0L
  @Volatile private var activeTurnProducedVoiceReply = false
  @Volatile private var activeTurnBlockedByLimit = false
  @Volatile private var notifiedReplyLimitExhausted = false
  @Volatile private var currentTurnReceivedFirstChunk = false
  @Volatile private var currentTurnEntry: VoiceCommandEntry? = null
  @Volatile private var playbackSpeed: Float = Store.voiceSpeed(ctx)
  @Volatile private var lastToolCallSignature = ""
  @Volatile private var consecutiveSameToolCount = 0
  private val toolGuardLock = Any()
  private val micUnmuteEpoch = AtomicInteger(0)
  private var audioRouteThread: HandlerThread? = null
  private var audioRouteHandler: Handler? = null
  @Volatile private var scoReceiverRegistered = false
  @Volatile private var lastObservedPlaybackHeadFrames = 0L
  @Volatile private var lastObservedPlaybackHeadMoveMs = 0L
  @Volatile private var lastRoutedStateKey = ""
  @Volatile private var lastFocusedUsage = -1
  @Volatile private var lastRouteCallbackMs = 0L
  @Volatile private var ignoringCommChangeUntilMs = 0L
  @Volatile private var btScoFallbackToMediaDone = false
  @Volatile private var btMicFallbackToPhoneMic = false
  @Volatile private var phoneMicFallbackDone = false
  @Volatile private var btPipeStartMs = 0L
  private val turnGeneration = java.util.concurrent.atomic.AtomicLong(0L)
  private val scoAudioReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (stopped || intent?.action != AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED) return
        val state = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)
        if (state == AudioManager.SCO_AUDIO_STATE_CONNECTED || state == AudioManager.SCO_AUDIO_STATE_DISCONNECTED) {
          val nowMs = System.currentTimeMillis()
          if (!LxrAudioRouteStateHelper.shouldDebounceRouteCallback(nowMs, ignoringCommChangeUntilMs, lastRouteCallbackMs, 350L)) {
            lastRouteCallbackMs = nowMs
            audioRouteHandler?.post { if (!stopped) routeAudio(allowRestart = true) }
          }
        }
      }
    }
  @Volatile private var netCallback: NetworkCallback? = null
  @Volatile private var pendingNetworkLostRunnable: Runnable? = null
  @Volatile private var lastServerActivityMs = 0L
  @Volatile private var lastBossTurnAtMs = 0L
  @Volatile private var lastTurnSpeechChunks = 0
  @Volatile private var waitingServerReply = false
  @Volatile private var suppressStaleUntilMs = 0L
  @Volatile private var activeTurnHasStartedOutput = false
  @Volatile private var activeWorkStartedAtMs = 0L
  @Volatile private var lastBossSpeechDetectedMs = 0L
  @Volatile private var sessionStartedAtMs = 0L
  @Volatile private var lastProactiveCheckInAtMs = 0L
  @Volatile private var proactiveCountInStretch = 0
  @Volatile private var lastAsyncNoticeDeliveredAtMs = 0L
  @Volatile private var lastExplicitBossUtterance = ""
  @Volatile private var lastExplicitBossUtteranceAtMs = 0L
  @Volatile private var lastTurnWasSyntheticPrompt = false
  @Volatile private var lastCompletedReplySnippet = ""
  @Volatile private var activeSessionId = ""
  @Volatile private var activeConversationId = ""
  @Volatile private var firstMicFrameCapturedThisSession = false
  @Volatile private var currentBossTurnStartedAtMs = 0L
  @Volatile private var currentLxrTurnStartedAtMs = 0L
  private val audioPlaybackEpoch = java.util.concurrent.atomic.AtomicLong(0L)
  private val pendingAudioChunks = java.util.concurrent.atomic.AtomicInteger(0)
  private val micNoiseSuppressor = LxrAudioNoiseSuppressor(16000)
  private val outEqualizer = LxrReferenceVoiceAnalyzer.PcmThreeBandEqualizer(24000)
  private val voiceQueue = LxrVoiceCommandQueue()
  @Volatile private var commDeviceChangedListener: Any? = null

  private fun isSuppressingStaleAudio(): Boolean = System.currentTimeMillis() < suppressStaleUntilMs

  private val audioFocusListener =
    AudioManager.OnAudioFocusChangeListener { /* Keep live voice session active across brief transient hints */ }

  fun onReplyDelayOptionChanged() {
    // Preserve any already-queued/in-flight command's captured delay; new setting applies only to future commands.
  }

  fun onReplyLimitChanged() {
    notifiedReplyLimitExhausted = false
  }

  fun updatePlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(Store.MIN_VOICE_SPEED, Store.MAX_VOICE_SPEED)
    playbackSpeed = clamped
    val pitch = Store.effectiveVoicePitch(ctx)
    synchronized(trackLock) {
      val t = track
      if (t != null && t.state == AudioTrack.STATE_INITIALIZED) {
        try {
          t.playbackParams = PlaybackParams().setSpeed(clamped).setPitch(pitch)
        } catch (_: Throwable) {}
      }
    }
  }

  private fun findBuiltInMicDevice(): AudioDeviceInfo? {
    val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
    return inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
  }

  private fun hasWiredOrA2dpOutputDevice(): Boolean {
    return runCatching {
      val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
      outs.any {
        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
          it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
          it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
          it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
      }
    }.getOrDefault(false)
  }

  private fun routeAudio(allowRestart: Boolean = true) {
    try {
      val btInput = findBluetoothInputDevice()
      val btLabel = btInput?.productName?.toString()?.takeIf { it.isNotBlank() }
      val wiredOrA2dpPresent = hasWiredOrA2dpOutputDevice()
      val prevBt = usingBtAudio
      val prevCommVerified = RiyaState.isBtCommOutputVerified.value

      val btConnected: Boolean
      var commOutputVerified = false
      var selectedBtOut: AudioDeviceInfo? = null
      if (Build.VERSION.SDK_INT >= 31) {
        val devs = am.availableCommunicationDevices
        val btOut =
          if (hasBtPerm()) {
            devs.firstOrNull {
              val n = it.productName?.toString().orEmpty()
              (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) && n.contains("lxr", ignoreCase = true)
            } ?: devs.firstOrNull {
              it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
          } else null
        selectedBtOut = btOut
        btConnected = btOut != null || btInput != null
        val useCommMode = btConnected && btOut != null && !btScoFallbackToMediaDone
        if (useCommMode && btOut != null) {
          if (am.mode != AudioManager.MODE_IN_COMMUNICATION) {
            ignoringCommChangeUntilMs = System.currentTimeMillis() + 1_100L
            am.mode = AudioManager.MODE_IN_COMMUNICATION
          }
          val curDev = runCatching { am.communicationDevice }.getOrNull()
          val setOk =
            if (curDev?.id == btOut.id) true
            else {
              ignoringCommChangeUntilMs = System.currentTimeMillis() + 1_100L
              runCatching { am.setCommunicationDevice(btOut) }.getOrDefault(false)
            }
          val curType = runCatching { am.communicationDevice?.type }.getOrNull()
          commOutputVerified =
            setOk ||
              curType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
              curType == AudioDeviceInfo.TYPE_BLE_HEADSET
          if (!commOutputVerified) {
            ignoringCommChangeUntilMs = System.currentTimeMillis() + 1_100L
            runCatching { am.clearCommunicationDevice() }
            if (am.mode != AudioManager.MODE_NORMAL) am.mode = AudioManager.MODE_NORMAL
          }
        } else {
          val curComm = runCatching { am.communicationDevice }.getOrNull()
          if (curComm != null) {
            ignoringCommChangeUntilMs = System.currentTimeMillis() + 1_100L
            runCatching { am.clearCommunicationDevice() }
          }
          if (am.mode != AudioManager.MODE_NORMAL) am.mode = AudioManager.MODE_NORMAL
          @Suppress("DEPRECATION")
          run { am.isSpeakerphoneOn = !wiredOrA2dpPresent && !btConnected }
        }
        val activeName = btLabel ?: btOut?.productName?.toString()?.takeIf { it.isNotBlank() }
        RiyaState.isBluetoothMicActive.value = btConnected
        RiyaState.isBtCommOutputVerified.value = commOutputVerified
        RiyaState.connectedAudioDevice.value =
          when {
            btConnected && btMicFallbackToPhoneMic -> "Phone Mic + BT Audio"
            btConnected -> activeName ?: "LxR Wireless Bluetooth"
            wiredOrA2dpPresent -> "Headset / Earphone"
            else -> "Phone Mic (Direct Clear)"
          }
      } else {
        @Suppress("DEPRECATION")
        val btOn =
          hasBtPerm() &&
            !btScoFallbackToMediaDone &&
            am.isBluetoothScoAvailableOffCall &&
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
              it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
        btConnected = btOn || btInput != null
        @Suppress("DEPRECATION")
        if (btConnected && btOn) {
          if (am.mode != AudioManager.MODE_IN_COMMUNICATION) {
            ignoringCommChangeUntilMs = System.currentTimeMillis() + 1_100L
            am.mode = AudioManager.MODE_IN_COMMUNICATION
          }
          if (!am.isBluetoothScoOn) {
            ignoringCommChangeUntilMs = System.currentTimeMillis() + 1_100L
            am.startBluetoothSco()
            am.isBluetoothScoOn = true
          }
          am.isSpeakerphoneOn = false
          commOutputVerified = am.isBluetoothScoOn
          RiyaState.isBluetoothMicActive.value = true
          RiyaState.isBtCommOutputVerified.value = commOutputVerified
          RiyaState.connectedAudioDevice.value =
            if (btMicFallbackToPhoneMic) "Phone Mic + BT Audio"
            else btLabel ?: "LxR Wireless Bluetooth"
        } else {
          if (am.isBluetoothScoOn) {
            ignoringCommChangeUntilMs = System.currentTimeMillis() + 1_100L
            am.stopBluetoothSco()
            am.isBluetoothScoOn = false
          }
          if (am.mode != AudioManager.MODE_NORMAL) am.mode = AudioManager.MODE_NORMAL
          am.isSpeakerphoneOn = !wiredOrA2dpPresent && !btConnected
          RiyaState.isBluetoothMicActive.value = btConnected
          RiyaState.isBtCommOutputVerified.value = false
          RiyaState.connectedAudioDevice.value =
            when {
              btConnected && btMicFallbackToPhoneMic -> "Phone Mic + BT Audio"
              btConnected -> btLabel ?: "LxR Wireless Bluetooth"
              wiredOrA2dpPresent -> "Headset / Earphone"
              else -> "Phone Mic (Direct Clear)"
            }
        }
      }

      val routeKey =
        LxrAudioRouteStateHelper.buildRouteKey(
          btConnected = btConnected,
          commOutputVerified = commOutputVerified,
          wiredOrA2dpPresent = wiredOrA2dpPresent,
          btInputId = btInput?.id ?: -1,
          btOutId = selectedBtOut?.id ?: -1,
          btMicFallbackToPhoneMic = btMicFallbackToPhoneMic,
        )
      val routeChanged = routeKey != lastRoutedStateKey
      lastRoutedStateKey = routeKey

      if (btConnected && btInput != null && !btMicFallbackToPhoneMic) {
        rec?.setPreferredDevice(btInput)
      } else {
        findBuiltInMicDevice()?.let { rec?.setPreferredDevice(it) }
      }

      usingBtAudio = btConnected
      requestLiveAudioFocus(force = false)
      if (!routeChanged) return
      val isPlayingNow = activeTurnHasStartedOutput || pendingAudioChunks.get() > 0 || isAiSpeakingRecently()
      if (
        allowRestart &&
          rec != null &&
          !stopped &&
          !LxrAudioRouteStateHelper.shouldPreserveActiveOutputTrack(isPlayingNow, btConnected != prevBt)
      ) {
        if (btConnected != prevBt) {
          restartAudioForRouteChange()
        } else if (commOutputVerified != prevCommVerified && track != null) {
          if (Build.VERSION.SDK_INT >= 23 && commOutputVerified && selectedBtOut != null) {
            runCatching { track?.setPreferredDevice(selectedBtOut) }
          } else if (!isPlayingNow) {
            rebuildWritableTrackLocked()
          }
        }
      }
    } catch (_: Exception) {}
  }

  private fun restartAudioForRouteChange() {
    synchronized(recLock) {
      rec?.let { r ->
        try {
          if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) r.stop()
        } catch (_: Throwable) {}
      }
    }
    try {
      recThread?.join(180)
    } catch (_: Throwable) {}
    recThread = null
    synchronized(recLock) {
      try {
        rec?.release()
      } catch (_: Throwable) {}
      rec = null
    }
    synchronized(trackLock) {
      track?.let { t ->
        try {
          t.pause()
          t.flush()
          t.stop()
          t.release()
        } catch (_: Throwable) {}
      }
      track = null
    }
    if (!stopped) {
      initTrack()
      startMic()
    }
  }

  private fun findBluetoothInputDevice(): AudioDeviceInfo? {
    if (!hasBtPerm()) return null
    val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
    return inputs.firstOrNull {
      val name = it.productName?.toString().orEmpty()
      (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) && name.contains("lxr", ignoreCase = true)
    } ?: inputs.firstOrNull {
      it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }
  }

  private fun findBluetoothOutputDevice(): AudioDeviceInfo? {
    if (!hasBtPerm()) return null
    val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    return outputs.firstOrNull {
      val name = it.productName?.toString().orEmpty()
      (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) && name.contains("lxr", ignoreCase = true)
    } ?: outputs.firstOrNull {
      it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }
  }

  private fun refreshSlowNetworkState(): Boolean {
    return try {
      val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      val net = cm.activeNetwork
      val caps = if (net != null) cm.getNetworkCapabilities(net) else null
      val downKbps = caps?.linkDownstreamBandwidthKbps ?: 0
      val upKbps = caps?.linkUpstreamBandwidthKbps ?: 0
      val slow =
        if (caps == null) false
        else (downKbps in 1..1500) || (upKbps in 1..400)
      slowNetworkCached = slow
      val speedTxt =
        when {
          downKbps >= 1024 -> String.format(java.util.Locale.US, "%.1f Mbps", downKbps / 1024f)
          downKbps > 0 -> "$downKbps Kbps"
          else -> ""
        }
      RiyaState.networkSpeedLabel.value =
        when {
          slow && speedTxt.isNotBlank() -> "Low-Net Turbo ($speedTxt)"
          slow -> "Low-Net Turbo"
          speedTxt.isNotBlank() -> "Fast ($speedTxt)"
          else -> "Fast"
        }
      slow
    } catch (_: Exception) {
      slowNetworkCached = false
      false
    }
  }

  private fun isSlowNetwork(): Boolean = slowNetworkCached

  private var lastShot = 0
  private var watchdogTick = 0
  @Volatile private var lastObservedPhoneStateKey = ""
  @Volatile private var lastWatchScreenSentAtMs = 0L
  private val screenLoop =
    object : Runnable {
      override fun run() {
        if (stopped) return
        if (!obsExec.isShutdown) {
          obsExec.execute {
            if (stopped) return@execute
            try {
              observeLiveLockAndScreen1s()
              val profile = activeTimingProfile()
              val watchIntervalMs =
                if (slowNetworkCached && Store.lowNetFastMode(ctx)) {
                  maxOf(profile.screenWatchIntervalMs, 6_000L)
                } else {
                  profile.screenWatchIntervalMs
                }
              val nowLoopMs = System.currentTimeMillis()
              if ((nowLoopMs - lastWatchScreenSentAtMs) >= watchIntervalMs) {
                watchScreen()
              }
            } catch (_: Exception) {}
          }
        }
        main.postDelayed(this, 1000L)
      }
    }

  private val watchdogLoop =
    object : Runnable {
      override fun run() {
        if (stopped) return
        if (!obsExec.isShutdown) {
          obsExec.execute {
            if (stopped) return@execute
            try {
              watchdogTick++
              if (watchdogTick % 5 == 0) refreshSlowNetworkState()
              val now = System.currentTimeMillis()
              if (
                waitingServerReply &&
                  (lastSpeakerWriteMs > lastBossTurnAtMs ||
                    activeTurnHasStartedOutput ||
                    isAiSpeakingRecently() ||
                    lastServerActivityMs > lastBossTurnAtMs + 1500L)
              ) {
                waitingServerReply = false
                RiyaState.waitingForReply.value = false
              }
              if (
                !stopped &&
                  !RiyaState.micMuted.value &&
                  !activeTurnHasStartedOutput &&
                  pendingAudioChunks.get() <= 0 &&
                  !RiyaVoiceManager.isActivelySpeaking() &&
                  (lastSpeakerWriteMs == 0L || (now - lastSpeakerWriteMs) > 1500L) &&
                  RiyaState.status.value == "LXR--AI কথা বলছে..."
              ) {
                LxrFloatingOverlayManager.setSpeakingBoost(false)
                RiyaState.status.value = LxrVoiceListeningController.statusTextForState(micMuted = false, ready = ready)
              }
              if (watchdogTick % 2 == 0) {
                flushPendingAsyncCompletionNotices()
              }
              if (!isExecutingTool || (activeWorkStartedAtMs > 0L && (now - activeWorkStartedAtMs) > 15_000L)) {
                if (RiyaState.activeWorkLabel.value != null || LxrFloatingOverlayManager.orbBadgeState.value.taskLabel != null || LxrFloatingOverlayManager.orbBadgeState.value.isReadingScreen) {
                  activeWorkStartedAtMs = 0L
                  RiyaState.activeWorkLabel.value = null
                  LxrFloatingOverlayManager.completeTaskAndScheduleHide(
                    ctx,
                    hideDelayMs = 650L,
                    keepShowingForWake = false,
                  )
                }
              }
              val qBytes = ws?.queueSize() ?: 0L
              val bossTurnElapsed = if (lastBossTurnAtMs > 0L) now - lastBossTurnAtMs else 0L
              val serverSilence = if (lastServerActivityMs > 0L) now - lastServerActivityMs else 0L
              // Clear waitingServerReply silently if triggered by a brief ambient blip rather than killing a healthy socket
              if (waitingServerReply && lastTurnSpeechChunks < 6 && bossTurnElapsed > 16_000L && qBytes == 0L) {
                waitingServerReply = false
                RiyaState.waitingForReply.value = false
              }
              if (ready && !isExecutingTool && !RiyaState.micMuted.value && !RiyaVoiceManager.isActivelySpeaking()) {
                if (
                  NetworkStabilityGuard.shouldWatchdogReconnect(
                    waitingServerReply = waitingServerReply,
                    bossTurnElapsedMs = bossTurnElapsed,
                    serverSilenceMs = serverSilence,
                    queueBytes = qBytes,
                  )
                ) {
                  val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                  if (!NetworkStabilityGuard.hasValidatedInternet(cm)) {
                    RiyaState.status.value = "ইন্টারনেট সংযোগের অপেক্ষায়…"
                  } else {
                    waitingServerReply = false
                    RiyaState.waitingForReply.value = false
                    fail("সার্ভারের উত্তর বিলম্বিত বা বাফার জমে গেছে — পুনরায় সংযোগ হচ্ছে…")
                  }
                } else {
                  val pm = ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                  val phoneState = LockVaultManager.describeLivePhoneState(ctx, RiyaAccessibilityService.instance)
                  if (
                    !Store.isJarvisModeActive(ctx) &&
                      !RiyaState.micMuted.value &&
                      LxrProactiveCheckInPolicy.shouldTriggerProactiveCheckIn(
                        ready = ready,
                        stopped = stopped,
                        isExecutingTool = isExecutingTool,
                        waitingServerReply = waitingServerReply,
                        activeTurnStarted = activeTurnHasStartedOutput,
                        isAiSpeaking = isAiSpeakingRecently() || RiyaVoiceManager.isActivelySpeaking(),
                        isBossSpeaking = isBossSpeakingRecently(),
                        isInteractive = pm.isInteractive,
                        isPhoneLocked = phoneState.isLocked,
                        nowMs = now,
                        sessionStartMs = sessionStartedAtMs,
                        lastBossActivityMs = maxOf(lastBossTurnAtMs, lastBossSpeechDetectedMs),
                        lastProactiveAtMs = lastProactiveCheckInAtMs,
                        proactiveCountInStretch = proactiveCountInStretch,
                      )
                  ) {
                    lastProactiveCheckInAtMs = now
                    proactiveCountInStretch++
                    val camSnap = LxrCameraVisionEngine.latestSnapshot()
                    val camEval = LxrCameraVisionGuard.evaluateFrameUsability(camSnap, nowMs = now)
                    if (
                      RiyaState.visionCameraActive.value &&
                        RiyaState.useFrontCamera.value &&
                        camEval.hasFreshFrame &&
                        camEval.isFaceVisibleNow &&
                        camEval.isReadableBrightness
                    ) {
                      notifyCameraActive(
                        active = true,
                        isFrontCamera = true,
                        proactiveCuriosity = true,
                        faceDetected = true,
                      )
                    } else {
                      val checkPrompt =
                        "[নিজস্ব কৌতূহল ও যত্নশীল প্রশ্ন]: বস কিছুক্ষণ চুপ করে আছেন এবং ফোনের স্ক্রিন খোলা আছে। এখন প্রিয় মানুষের মতো মৃদু দুষ্টুমি, মায়া বা কৌতূহল নিয়ে বসকে ছোট্ট একটা নতুন প্রশ্ন করো (যেমন: কী ভাবছো বস, নাকি আমার কোনো সাহায্য লাগবে, বা দিনটা কেমন যাচ্ছে — সর্বদা 'তুমি' বলবে, ১-২ লাইনের বেশি লম্বা করবে না, কোনো অ্যাপ খুলবে না ও আগের কথা পুনরাবৃত্তি করবে না)।"
                      runCatching {
                        lastTurnWasSyntheticPrompt = true
                        val payload =
                          JSONObject()
                            .put(
                              "clientContent",
                              JSONObject()
                                .put(
                                  "turns",
                                  JSONArray()
                                    .put(
                                      JSONObject()
                                        .put("role", "user")
                                        .put("parts", JSONArray().put(JSONObject().put("text", checkPrompt)))
                                    ),
                                )
                                .put("turnComplete", true),
                            )
                        ws?.send(payload.toString())
                      }
                    }
                  }
                }
              }
            } catch (_: Throwable) {}
          }
        }
        if (!stopped) main.postDelayed(this, 4000L)
      }
    }

  @Volatile private var isExecutingTool = false
  @Volatile private var lastUserScreenAt = 0L

  fun onIncomingMessageReceived(
    msg: PendingIncomingMessage,
    autoSentReply: String? = null,
  ): Boolean {
    if (!ready || stopped || RiyaState.micMuted.value) return false
    val draftPart =
      if (msg.suggestedDraft.isNotBlank()) " আমি উত্তর হিসেবে লিখে ঠিক করেছি: \"${msg.suggestedDraft}\"।"
      else ""
    val prompt =
      if (!autoSentReply.isNullOrBlank()) {
        "নতুন মেসেজ এসেছে: ${msg.appNameBn}-এ ${msg.senderName} লিখেছেন: \"${msg.messageText}\"। আমি অটো রিপ্লাই হিসেবে ${msg.senderName}-কে হুবহু এই লেখাটি পাঠিয়েছি: \"$autoSentReply\"। এখনই বসকে শান্ত ও স্পষ্ট বাংলায় জানিয়ে দাও যে কোন লেখাটি পাঠানো হয়েছে।"
      } else {
        "নতুন মেসেজ এসেছে: ${msg.appNameBn}-এ ${msg.senderName} মেসেজ পাঠিয়েছেন: \"${msg.messageText}\"।$draftPart এখনই বসকে শান্ত, স্পষ্ট ও বিনয়ী বাংলায় মেসেজটা পড়ে শোনাও এবং বসের অনুমতি চাও আমি কি এই উত্তরটা পাঠাবো, নাকি বসের বলা অন্য উত্তর পাঠাবো?"
      }
    val fallbackText =
      if (!autoSentReply.isNullOrBlank()) {
        "বস, ${msg.appNameBn}-এ ${msg.senderName} লিখেছেন: ${msg.messageText}। আমি অটো রিপ্লাই হিসেবে পাঠিয়েছি: \"$autoSentReply\"।"
      } else {
        val draftSpeak =
          if (msg.suggestedDraft.isNotBlank()) " আমি উত্তর লিখেছি: \"${msg.suggestedDraft}\"।"
          else ""
        "বস, ${msg.appNameBn}-এ ${msg.senderName} মেসেজ পাঠিয়েছেন: ${msg.messageText}।$draftSpeak আমি কি রিপ্লাইটা পাঠিয়ে দেবো? বলো বস।"
      }
    return try {
      val speakerMark = lastSpeakerWriteMs
      val turnEpoch = audioPlaybackEpoch.get()
      suppressStaleUntilMs = 0L
      // Briefly mute upstream mic so server VAD does not swallow incoming message prompt
      micMuteUntilMs = System.currentTimeMillis() + 700L
      lastTurnWasSyntheticPrompt = true
      val turnPayload =
        JSONObject()
          .put(
            "clientContent",
            JSONObject()
              .put(
                "turns",
                JSONArray()
                  .put(
                    JSONObject()
                      .put("role", "user")
                      .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                  ),
              )
              .put("turnComplete", true),
          )
      val sent = ws?.send(turnPayload.toString()) == true
      if (sent) {
        main.postDelayed(
          {
            if (!stopped &&
              ready &&
              lastSpeakerWriteMs == speakerMark &&
              !activeTurnHasStartedOutput &&
              !isAiSpeakingRecently() &&
              audioPlaybackEpoch.get() == turnEpoch
            ) {
              RiyaVoiceManager.speakUrgent(ctx, fallbackText)
            }
          },
          4200L,
        )
      }
      sent
    } catch (_: Throwable) {
      false
    }
  }

  fun onVoiceCallAlert(appLabel: String, callerName: String, callSummaryBn: String): Boolean {
    if (!ready || stopped || RiyaState.micMuted.value) return false
    val prompt =
      "[জরুরি ভয়েস/ভিডিও কল অ্যালার্ট]: $callSummaryBn। এখনই শান্ত ও স্পষ্ট বাংলায় বসকে সংক্ষেপে জানিয়ে দাও যে $appLabel-এ $callerName-এর কাছ থেকে এই কলটি এসেছে/মিস হয়েছে।"
    val fallbackText = "বস, $callSummaryBn।"
    return try {
      val speakerMark = lastSpeakerWriteMs
      val turnEpoch = audioPlaybackEpoch.get()
      suppressStaleUntilMs = 0L
      micMuteUntilMs = System.currentTimeMillis() + 550L
      lastTurnWasSyntheticPrompt = true
      val turnPayload =
        JSONObject()
          .put(
            "clientContent",
            JSONObject()
              .put(
                "turns",
                JSONArray()
                  .put(
                    JSONObject()
                      .put("role", "user")
                      .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                  ),
              )
              .put("turnComplete", true),
          )
      val sent = ws?.send(turnPayload.toString()) == true
      if (sent) {
        main.postDelayed(
          {
            if (!stopped &&
              ready &&
              lastSpeakerWriteMs == speakerMark &&
              !activeTurnHasStartedOutput &&
              !isAiSpeakingRecently() &&
              audioPlaybackEpoch.get() == turnEpoch
            ) {
              RiyaVoiceManager.speakUrgent(ctx, fallbackText)
            }
          },
          4200L,
        )
      }
      sent
    } catch (_: Throwable) {
      false
    }
  }

  fun announceSentReply(appLabel: String, senderName: String, replyText: String) {
    if (!ready || stopped || RiyaState.micMuted.value) return
    val prompt =
      "বস অনুমতি দেওয়ায় $appLabel-এ $senderName-কে ঠিক এই উত্তরটি লিখে পাঠানো সম্পন্ন হয়েছে: \"$replyText\"। এখন শান্ত ও স্পষ্ট বাংলায় বসকে জানিয়ে দাও যে কোন লেখাটি পাঠানো হয়েছে।"
    try {
      suppressStaleUntilMs = 0L
      micMuteUntilMs = System.currentTimeMillis() + 450L
      lastTurnWasSyntheticPrompt = true
      val turnPayload =
        JSONObject()
          .put(
            "clientContent",
            JSONObject()
              .put(
                "turns",
                JSONArray()
                  .put(
                    JSONObject()
                      .put("role", "user")
                      .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                  ),
              )
              .put("turnComplete", true),
          )
      ws?.send(turnPayload.toString())
    } catch (_: Throwable) {}
  }

  fun onAsyncTaskCompleted(notice: LxrTaskCompletionNotification, recordLog: Boolean = true) {
    val nowMs = System.currentTimeMillis()
    val ageMs = (nowMs - notice.timestampMs).coerceAtLeast(0L)
    if (ageMs > LxrBackgroundTaskManager.STALE_NOTICE_AGE_MS) {
      LxrBackgroundTaskManager.markReportedToBoss(ctx, notice.taskId)
      return
    }
    if (recordLog) {
      RiyaState.addLog("✓ ${notice.headlineBn}")
    }
    if (stopped || RiyaState.micMuted.value) {
      LxrBackgroundTaskManager.requeueCompletionNotice(notice)
      return
    }
    if (
      LxrAsyncNoticeDeliveryGuard.shouldDeferNotice(
        nowMs = nowMs,
        sessionStartedAtMs = sessionStartedAtMs,
        lastNoticeDeliveredAtMs = lastAsyncNoticeDeliveredAtMs,
        isAiSpeaking = isAiSpeakingRecently() || RiyaVoiceManager.isActivelySpeaking(),
        isBossSpeaking = isBossSpeakingRecently(),
        isExecutingTool = isExecutingTool,
        activeTurnHasStartedOutput = activeTurnHasStartedOutput,
      )
    ) {
      LxrBackgroundTaskManager.requeueCompletionNotice(notice)
      return
    }
    if (!ready) {
      LxrBackgroundTaskManager.markReportedToBoss(ctx, notice.taskId)
      lastAsyncNoticeDeliveredAtMs = nowMs
      RiyaVoiceManager.speakUrgent(ctx, notice.headlineBn)
      return
    }
    val prompt =
      "[সম্পন্ন কাজের রিপোর্ট — একবারই সংক্ষেপে বসকে জানাও] বস যে কাজটির ফলাফলের অপেক্ষায় ছিলেন (${notice.targetApp} → ${notice.command}), সেটি ${notice.status.labelBn} হয়েছে। শান্ত ও স্পষ্ট বাংলায় একবার মূল ফলাফল জানিয়ে দাও: ${notice.headlineBn}\nবিস্তারিত: ${notice.detailBn.take(360)}"
    try {
      LxrBackgroundTaskManager.markReportedToBoss(ctx, notice.taskId)
      suppressStaleUntilMs = 0L
      micMuteUntilMs = nowMs + 450L
      lastTurnWasSyntheticPrompt = true
      val turnPayload =
        JSONObject()
          .put(
            "clientContent",
            JSONObject()
              .put(
                "turns",
                JSONArray()
                  .put(
                    JSONObject()
                      .put("role", "user")
                      .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                  ),
              )
              .put("turnComplete", true),
          )
      val sent = ws?.send(turnPayload.toString()) == true
      lastAsyncNoticeDeliveredAtMs = nowMs
      if (!sent && !RiyaState.micMuted.value) {
        RiyaVoiceManager.speakUrgent(ctx, notice.headlineBn)
      }
    } catch (_: Throwable) {
      if (!RiyaState.micMuted.value) {
        lastAsyncNoticeDeliveredAtMs = System.currentTimeMillis()
        RiyaVoiceManager.speakUrgent(ctx, notice.headlineBn)
      }
    }
  }

  fun flushPendingAsyncCompletionNotices() {
    val nowMs = System.currentTimeMillis()
    if (stopped || RiyaState.micMuted.value) return
    if (
      LxrAsyncNoticeDeliveryGuard.shouldDeferNotice(
        nowMs = nowMs,
        sessionStartedAtMs = sessionStartedAtMs,
        lastNoticeDeliveredAtMs = lastAsyncNoticeDeliveredAtMs,
        isAiSpeaking = isAiSpeakingRecently() || RiyaVoiceManager.isActivelySpeaking(),
        isBossSpeaking = isBossSpeakingRecently(),
        isExecutingTool = isExecutingTool,
        activeTurnHasStartedOutput = activeTurnHasStartedOutput,
      )
    ) {
      return
    }
    val drained = LxrBackgroundTaskManager.drainPendingCompletionNotices()
    if (drained.isEmpty()) return
    val fresh = LxrAsyncNoticeDeliveryGuard.coalesceFreshNotices(drained, nowMs)
    val freshIds = fresh.map { it.taskId }.toSet()
    drained.filter { it.taskId !in freshIds }.forEach { stale ->
      LxrBackgroundTaskManager.markReportedToBoss(ctx, stale.taskId)
    }
    if (fresh.isEmpty()) return
    onAsyncTaskCompleted(fresh.first(), recordLog = false)
    fresh.drop(1).forEach { LxrBackgroundTaskManager.requeueCompletionNotice(it) }
  }

  private fun isAiSpeakingRecently(): Boolean =
    (System.currentTimeMillis() - lastSpeakerWriteMs) < activeTimingProfile().aiSpeakingGapMs

  private fun isBossSpeakingRecently(): Boolean =
    (System.currentTimeMillis() - lastBossSpeechDetectedMs) < activeTimingProfile().bossSpeakingGapMs

  private fun sendScreenNow() {
    if (!ready || !Store.screenWatch(ctx) || RiyaState.cameraOn || isAiSpeakingRecently() || isBossSpeakingRecently() || waitingServerReply) return
    if ((ws?.queueSize() ?: 0L) > 1_500L) return
    val acc = RiyaAccessibilityService.instance ?: return
    if (acc.rootInActiveWindow?.packageName?.toString() == ctx.packageName) return
    val lowNet = Store.lowNetFastMode(ctx) && isSlowNetwork()
    acc.screenshotJpeg(maxDim = if (lowNet) 300 else 380, quality = if (lowNet) 22 else 30) { jpg ->
      if (jpg != null) {
        lastWatchScreenSentAtMs = System.currentTimeMillis()
        lastShot = jpg.contentHashCode()
        sendImage(jpg)
      }
    }
  }

  private fun observeLiveLockAndScreen1s() {
    val obs = LxrCompanionAgent.sampleNow(ctx)
    val acc = RiyaAccessibilityService.instance
    val openChat = obs.openChatName?.let { " | খোলা চ্যাট: $it" }.orEmpty()
    val stateKey = "${obs.lockPhase}:${obs.foregroundPackage}:$openChat"

    if (stateKey != lastObservedPhoneStateKey) {
      lastObservedPhoneStateKey = stateKey
    }

    // Proactively detect incoming/missed voice or video calls visible on screen inside messaging apps (e.g. imo, WhatsApp, Messenger)
    if (!obs.isLocked && acc != null && ChatScreenGeometryParser.isMessagingPackage(obs.foregroundPackage)) {
      val snapshot = RiyaRuntimeBridge.latestScreenSnapshot.value
      if (snapshot.nodes.isNotEmpty() && snapshot.packageName == obs.foregroundPackage) {
        val dm = ctx.resources.displayMetrics
        val visibleCalls =
          ChatScreenGeometryParser.extractVisibleVoiceCalls(
            nodes = snapshot.nodes,
            pkg = obs.foregroundPackage,
            screenWidth = dm.widthPixels.coerceAtLeast(720),
            screenHeight = dm.heightPixels.coerceAtLeast(1280),
            openChatName = obs.openChatName,
          )
        for (vc in visibleCalls) {
          val rec = RiyaRuntimeBridge.recordDetectedVoiceCall(vc.appLabel, vc.callerName, vc.callSummaryBn)
          if (rec != null) {
            Store.remember(ctx, "[কল অ্যালার্ট][${rec.appLabel}] ${rec.summaryBn}")
            RiyaState.addLog("📞 ${rec.summaryBn}")
            val sentToLive = ready && !stopped && onVoiceCallAlert(rec.appLabel, rec.callerName, rec.summaryBn)
            if (!sentToLive && !RiyaState.micMuted.value) {
              RiyaVoiceManager.speakUrgent(ctx, "বস, ${rec.summaryBn}।")
            }
          }
        }
      }
    }
  }

  private fun watchScreen() {
    if (!ready || !Store.screenWatch(ctx) || RiyaState.cameraOn || isExecutingTool || activeTurnHasStartedOutput || isAiSpeakingRecently() || isBossSpeakingRecently() || waitingServerReply) return
    if ((ws?.queueSize() ?: 0L) > 500L) return
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    if (!pm.isInteractive) return
    val acc = RiyaAccessibilityService.instance ?: return
    if (acc.rootInActiveWindow?.packageName?.toString() == ctx.packageName) return
    if (LockVaultManager.describeLivePhoneState(ctx, acc).isLocked) return
    lastWatchScreenSentAtMs = System.currentTimeMillis()
    val lowNet = Store.lowNetFastMode(ctx) && isSlowNetwork()
    acc.screenshotJpeg(maxDim = if (lowNet) 300 else 380, quality = if (lowNet) 22 else 30) { jpg ->
      if (jpg != null) {
        val h = jpg.contentHashCode()
        if (h != lastShot) {
          lastShot = h
          sendImage(jpg)
        }
      }
    }
  }

  fun start() {
    searchOn = false
    lastErr = ""
    failCount = 0
    pending = false
    modelOverride = null
    greetedThisSession = false
    micMuteUntilMs = 0L
    lastSpeakerWriteMs = 0L
    lastSpeakerSoundingMs = 0L
    totalSpeakerFramesWritten = 0L
    speakerHeadBaseFrames = 0L
    lastAudibleEndFrame = 0L
    lastAudibleStopMs = 0L
    lastSpeakerOutputRms = 0.0
    hadCommandOrToolThisTurn = false
    pendingReturnToLxrHome = false
    summonedOrbToolOnly = false
    lastWakeOrMicPopupMs = System.currentTimeMillis()
    lastServerActivityMs = System.currentTimeMillis()
    lastBossTurnAtMs = 0L
    lastBossSpeechDetectedMs = 0L
    sessionStartedAtMs = System.currentTimeMillis()
    lastProactiveCheckInAtMs = 0L
    proactiveCountInStretch = 0
    lastAsyncNoticeDeliveredAtMs = 0L
    waitingServerReply = false
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = ""
    LxrLipSyncEngine.resetToRest()
    suppressStaleUntilMs = 0L
    activeTurnHasStartedOutput = false
    activeTurnProducedVoiceReply = false
    activeTurnBlockedByLimit = false
    notifiedReplyLimitExhausted = false
    pendingVoiceDelayUntilMs = 0L
    activeWorkStartedAtMs = 0L
    turnUnlockedMainScreenByLxr = false
    thinkingConfigCompatFallback = false
    activeSessionId = "live_${System.currentTimeMillis()}"
    activeConversationId =
      Store.activeConversationId(ctx).ifBlank {
        "conv_${System.currentTimeMillis()}".also { Store.setActiveConversationId(ctx, it) }
      }
    firstMicFrameCapturedThisSession = false
    currentBossTurnStartedAtMs = 0L
    currentLxrTurnStartedAtMs = 0L
    LxrVoiceStartupTracer.markT0IfUnset("live_start_$activeSessionId", VoiceStartMode.COLD_START)
    LxrAppDiscoveryEngine.prewarmInstalledAppsCacheAsync(ctx, maxNames = 72)
    lastRoutedStateKey = ""
    lastFocusedUsage = -1
    lastRouteCallbackMs = 0L
    ignoringCommChangeUntilMs = 0L
    btScoFallbackToMediaDone = false
    btMicFallbackToPhoneMic = false
    phoneMicFallbackDone = false
    btPipeStartMs = 0L
    lastObservedPlaybackHeadFrames = 0L
    lastObservedPlaybackHeadMoveMs = 0L
    turnGeneration.incrementAndGet()
    stopped = false
    RiyaState.micMuted.value = false
    ReplyPolicyScheduler.syncFromStore(ctx, force = true)
    RiyaState.replyDelaySeconds.value = Store.replyDelaySeconds(ctx)
    RiyaState.replyLimitMax.value = Store.replyLimitMax(ctx)
    micNoiseSuppressor.reset()
    LxrCompanionAgent.start(ctx)
    LxrFloatingOverlayManager.onInterruptSpeakRequest = { interruptSpeakerForBoss() }
    RiyaVoiceManager.onBeforeLocalTtsPlay = { interruptSpeakerForBoss() }
    RiyaVoiceManager.isLiveAudioActivelyPlaying = { isAiSpeakingRecently() || activeTurnHasStartedOutput }
    LxrBackgroundTaskManager.setCompletionListener { notice -> onAsyncTaskCompleted(notice) }

    if (!obsExec.isShutdown) {
      obsExec.execute {
        if (stopped) return@execute
        try {
          // Kick off WebSocket TLS + Gemini Live setup concurrently with audio routing/hardware init (zero 8-10s waterfall!)
          if (!toolExec.isShutdown) {
            toolExec.execute { if (!stopped) connect() }
          } else {
            connect()
          }
          refreshSlowNetworkState()
          try {
            audioRouteThread?.quitSafely()
          } catch (_: Throwable) {}
          val routeThread = HandlerThread("LxrAudioRoute").apply { start() }
          audioRouteThread = routeThread
          val routeHandler = Handler(routeThread.looper)
          audioRouteHandler = routeHandler
          routeAudio(allowRestart = false)
          LxrVoiceStartupTracer.markT1AudioRouteReady()
          if (stopped) return@execute
          am.registerAudioDeviceCallback(devCb, routeHandler)
          if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
              val listener =
                AudioManager.OnCommunicationDeviceChangedListener { _ ->
                  val nowCb = System.currentTimeMillis()
                  if (!stopped && !LxrAudioRouteStateHelper.shouldDebounceRouteCallback(nowCb, ignoringCommChangeUntilMs, lastRouteCallbackMs, 450L)) {
                    lastRouteCallbackMs = nowCb
                    audioRouteHandler?.post { if (!stopped) routeAudio(allowRestart = true) }
                  }
                }
              commDeviceChangedListener = listener
              am.addOnCommunicationDeviceChangedListener(ctx.mainExecutor, listener)
            }
          }
          try {
            ctx.registerReceiver(scoAudioReceiver, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED))
            scoReceiverRegistered = true
          } catch (_: Throwable) {}
          registerNetworkCallbackSafe()
          initTrack()
          startMic()
          if (!stopped) {
            main.post(screenLoop)
            main.postDelayed(watchdogLoop, 4000L)
          }
        } catch (_: Throwable) {}
      }
    }
  }

  private fun requestLiveAudioFocus(force: Boolean = false) {
    try {
      val usage =
        LiveSessionConfigBuilder.resolveOutputAudioUsage(
          usingBtAudio = usingBtAudio,
          isBtCommOutputVerified = RiyaState.isBtCommOutputVerified.value,
          hasWiredOrA2dpHeadset = hasWiredOrA2dpOutputDevice(),
        )
      if (!LxrAudioRouteStateHelper.shouldRequestAudioFocus(force, audioFocusRequest != null, lastFocusedUsage, usage)) {
        return
      }
      lastFocusedUsage = usage
      val focusStream =
        if (usage == AudioAttributes.USAGE_VOICE_COMMUNICATION) AudioManager.STREAM_VOICE_CALL
        else AudioManager.STREAM_MUSIC
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        audioFocusRequest?.let { oldReq -> runCatching { am.abandonAudioFocusRequest(oldReq) } }
        val attrs =
          AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(audioFocusListener)
            .setWillPauseWhenDucked(false)
            .build()
        audioFocusRequest = req
        am.requestAudioFocus(req)
      } else {
        @Suppress("DEPRECATION")
        am.requestAudioFocus(
          audioFocusListener,
          focusStream,
          AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
        )
      }
    } catch (_: Throwable) {}
  }

  private fun abandonLiveAudioFocus() {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        audioFocusRequest?.let { req -> am.abandonAudioFocusRequest(req) }
        audioFocusRequest = null
      } else {
        @Suppress("DEPRECATION")
        am.abandonAudioFocus(audioFocusListener)
      }
    } catch (_: Throwable) {}
  }

  private fun registerNetworkCallbackSafe() {
    try {
      val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      netCallback?.let { old -> runCatching { cm.unregisterNetworkCallback(old) } }
      val cb =
        object : NetworkCallback() {
          override fun onAvailable(network: Network) {
            if (stopped) return
            main.post {
              pendingNetworkLostRunnable?.let { main.removeCallbacks(it) }
              pendingNetworkLostRunnable = null
            }
            refreshSlowNetworkState()
            main.post {
              if (!stopped && !ready && !pending) {
                connect()
              }
            }
          }

          override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (!stopped) refreshSlowNetworkState()
          }

          override fun onLost(network: Network) {
            if (stopped) return
            main.post {
              pendingNetworkLostRunnable?.let { main.removeCallbacks(it) }
              val checkLost =
                Runnable {
                  pendingNetworkLostRunnable = null
                  if (!stopped && ready) {
                    val cmCheck = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                    if (
                      NetworkStabilityGuard.shouldTreatNetworkLossAsOffline(
                        NetworkStabilityGuard.hasValidatedInternet(cmCheck)
                      )
                    ) {
                      fail("ইন্টারনেট সংযোগ বিচ্ছিন্ন হয়েছে — পুনরায় সংযোগ হচ্ছে...")
                    }
                  }
                }
              pendingNetworkLostRunnable = checkLost
              // 2.5s debounce absorbs brief 4G <-> 4.5G carrier handoffs without false reconnect alerts
              main.postDelayed(checkLost, 2500L)
            }
          }
        }
      netCallback = cb
      val req =
        NetworkRequest.Builder()
          .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
          .build()
      cm.registerNetworkCallback(req, cb)
    } catch (_: Throwable) {}
  }

  fun stop() {
    stopped = true
    ready = false
    runCatching { Store.setLastVoiceSessionEndedAtMs(ctx, System.currentTimeMillis()) }
    RiyaState.micMuted.value = false
    waitingServerReply = false
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = ""
    pendingReturnToLxrHome = false
    LxrLipSyncEngine.resetToRest()
    pendingNetworkLostRunnable = null
    activeWorkStartedAtMs = 0L
    lastFocusedUsage = -1
    btPipeStartMs = 0L
    turnGeneration.incrementAndGet()
    audioPlaybackEpoch.incrementAndGet()
    LxrBackgroundTaskManager.setCompletionListener(null)
    RiyaVoiceManager.onBeforeLocalTtsPlay = null
    RiyaVoiceManager.isLiveAudioActivelyPlaying = null
    try {
      main.removeCallbacksAndMessages(null)
    } catch (_: Throwable) {}
    try {
      netCallback?.let { cb ->
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.unregisterNetworkCallback(cb)
      }
      netCallback = null
    } catch (_: Throwable) {}
    try {
      ws?.close(1000, "bye")
    } catch (_: Throwable) {}
    try {
      ws?.cancel()
    } catch (_: Throwable) {}
    ws = null

    try {
      playExec.shutdownNow()
    } catch (_: Throwable) {}
    try {
      toolExec.shutdownNow()
    } catch (_: Throwable) {}
    try {
      parallelToolExec.shutdownNow()
    } catch (_: Throwable) {}
    try {
      obsExec.shutdownNow()
    } catch (_: Throwable) {}

    synchronized(recLock) {
      rec?.let { r ->
        try {
          if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) r.stop()
        } catch (_: Throwable) {}
      }
    }
    try {
      recThread?.join(180)
    } catch (_: Throwable) {}
    recThread = null
    synchronized(recLock) {
      rec?.let { r ->
        try {
          r.release()
        } catch (_: Throwable) {}
      }
      rec = null
    }

    synchronized(trackLock) {
      track?.let { t ->
        try {
          t.pause()
          t.flush()
          t.stop()
        } catch (_: Throwable) {}
        try {
          t.release()
        } catch (_: Throwable) {}
      }
      track = null
    }

    abandonLiveAudioFocus()
    if (Build.VERSION.SDK_INT >= 31) {
      runCatching {
        (commDeviceChangedListener as? AudioManager.OnCommunicationDeviceChangedListener)?.let {
          am.removeOnCommunicationDeviceChangedListener(it)
        }
      }
      commDeviceChangedListener = null
    }
    try {
      am.unregisterAudioDeviceCallback(devCb)
    } catch (_: Throwable) {}
    if (scoReceiverRegistered) {
      try {
        ctx.unregisterReceiver(scoAudioReceiver)
      } catch (_: Throwable) {}
      scoReceiverRegistered = false
    }
    try {
      audioRouteThread?.quitSafely()
    } catch (_: Throwable) {}
    audioRouteThread = null
    audioRouteHandler = null
    try {
      if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice()
      else {
        @Suppress("DEPRECATION") am.stopBluetoothSco()
      }
    } catch (_: Throwable) {}
    try {
      am.mode = AudioManager.MODE_NORMAL
      @Suppress("DEPRECATION") run { am.isSpeakerphoneOn = false }
    } catch (_: Throwable) {}
    LxrFloatingOverlayManager.onInterruptSpeakRequest = null
    LxrFloatingOverlayManager.setSpeakingBoost(false)
    LxrFloatingOverlayManager.hide(ctx)
    RiyaState.activeWorkLabel.value = null
    RiyaState.voiceMatchLiveLabel.value = ""
  }

  private fun pauseTrackForMuteLocked() {
    turnGeneration.incrementAndGet()
    audioPlaybackEpoch.incrementAndGet()
    voiceQueue.cancelPendingOnInterrupt()
    currentTurnReceivedFirstChunk = false
    currentTurnEntry = null
    lastObservedPlaybackHeadFrames = 0L
    lastObservedPlaybackHeadMoveMs = 0L
    btPipeStartMs = 0L
    synchronized(trackLock) {
      val t = track
      if (t != null && t.state == AudioTrack.STATE_INITIALIZED) {
        try {
          t.pause()
          t.flush()
          speakerHeadBaseFrames = (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL)
          totalSpeakerFramesWritten = speakerHeadBaseFrames
          lastAudibleEndFrame = speakerHeadBaseFrames
          lastAudibleStopMs = 0L
          lastSpeakerOutputRms = 0.0
        } catch (_: Throwable) {}
      }
    }
    micMuteUntilMs = 0L
    LxrFloatingOverlayManager.setSpeakingBoost(false)
  }

  fun interruptSpeakerForBoss() {
    if (RiyaState.micMuted.value) {
      pauseTrackForMuteLocked()
      if (!stopped) RiyaState.status.value = "মাইক মিউট (Mute)"
      return
    }
    turnGeneration.incrementAndGet()
    audioPlaybackEpoch.incrementAndGet()
    voiceQueue.cancelPendingOnInterrupt()
    currentTurnReceivedFirstChunk = false
    currentTurnEntry = null
    lastObservedPlaybackHeadFrames = 0L
    lastObservedPlaybackHeadMoveMs = 0L
    btPipeStartMs = 0L
    synchronized(trackLock) {
      val t = track
      if (!stopped && t != null && t.state == AudioTrack.STATE_INITIALIZED) {
        try {
          t.pause()
          t.flush()
          t.play()
          speakerHeadBaseFrames = (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL)
          totalSpeakerFramesWritten = speakerHeadBaseFrames
          lastAudibleEndFrame = speakerHeadBaseFrames
          lastAudibleStopMs = 0L
          lastSpeakerOutputRms = 0.0
        } catch (_: Throwable) {}
      }
    }
    micMuteUntilMs = 0L
    LxrFloatingOverlayManager.setSpeakingBoost(false)
    LxrLipSyncEngine.resetToRest()
    RiyaState.liveReplyCaption.value = ""
    if (!stopped) {
      RiyaState.status.value = if (RiyaState.micMuted.value) "মাইক মিউট (Mute)" else activeListeningStatusText()
    }
  }

  private fun activeListeningStatusText(): String =
    when {
      Store.isJarvisModeActive(ctx) -> "শুনছি বস..."
      Store.personalityMode(ctx) == com.example.data.LxrPersonalityMode.DEVIL -> "শুনছি দোস্ত..."
      Store.personalityMode(ctx) == com.example.data.LxrPersonalityMode.GIRLFRIEND -> "শুনছি জান..."
      Store.personalityMode(ctx) == com.example.data.LxrPersonalityMode.FRIEND -> "শুনছি বন্ধু..."
      else -> {
        val nick = Store.personalityUserNickname(ctx, Store.personalityMode(ctx)).ifBlank { "বস" }
        "শুনছি $nick..."
      }
    }

  @Synchronized
  private fun connect() {
    val key = Store.apiKey(ctx)
    if (key.isBlank()) {
      RiyaState.status.value = "Menu থেকে API Key দিন"
      return
    }
    waitingServerReply = false
    suppressStaleUntilMs = if (RiyaState.micMuted.value) Long.MAX_VALUE else 0L
    activeTurnHasStartedOutput = false
    activeTurnProducedVoiceReply = false
    activeTurnBlockedByLimit = false
    turnGeneration.incrementAndGet()
    audioPlaybackEpoch.incrementAndGet()
    try {
      ws?.cancel()
    } catch (_: Exception) {}
    if (RiyaState.micMuted.value) {
      RiyaState.status.value = LxrVoiceListeningController.MUTED_STATUS_BN
    } else if (failCount == 0) {
      RiyaState.status.value = "Connecting…"
    }
    val url =
      "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$key"
    val timingProfile = activeTimingProfile()
    val timedClient =
      client.newBuilder()
        .connectTimeout(timingProfile.wsConnectTimeoutSec, TimeUnit.SECONDS)
        .writeTimeout(timingProfile.wsWriteTimeoutSec, TimeUnit.SECONDS)
        .pingInterval(timingProfile.wsPingIntervalSec, TimeUnit.SECONDS)
        .build()
    var me: WebSocket? = null
    me =
      timedClient.newWebSocket(
        Request.Builder().url(url).build(),
        object : WebSocketListener() {
          override fun onOpen(w: WebSocket, r: Response) {
            if (w !== ws) return
            try {
              w.send(setup().toString())
            } catch (e: Exception) {
              fail("Setup fail: ${e.message?.take(40)}")
            }
          }

          override fun onMessage(w: WebSocket, text: String) {
            if (w !== ws) return
            handle(text)
          }

          override fun onMessage(w: WebSocket, bytes: ByteString) {
            if (w !== ws) return
            handle(bytes.utf8())
          }

          override fun onClosing(w: WebSocket, code: Int, reason: String) {
            if (w !== ws) return
            w.close(1000, null)
          }

          override fun onFailure(w: WebSocket, t: Throwable, r: Response?) {
            if (w !== ws) return
            fail("Error: " + t.javaClass.simpleName + " " + (t.message ?: "").take(70))
          }

          override fun onClosed(w: WebSocket, code: Int, reason: String) {
            if (w !== ws) return
            if (!ready && code == 1007) {
              if (!thinkingConfigCompatFallback) {
                thinkingConfigCompatFallback = true
              } else if (!vadConfigCompatFallback) {
                vadConfigCompatFallback = true
              } else if (!transcriptionCompatFallback) {
                transcriptionCompatFallback = true
              }
            }
            if (
              !ready &&
                code != 1000 &&
                (code == 1011 ||
                  code == 1008 ||
                  code == 1007 ||
                  reason.contains("not found", true) ||
                  reason.contains("not supported", true) ||
                  reason.contains("quota", true))
            ) {
              val curModel = modelOverride ?: Store.model(ctx)
              modelOverride =
                when {
                  curModel != Store.DEFAULT_LIVE_MODEL && curModel.contains("3.8") -> Store.DEFAULT_LIVE_MODEL
                  curModel != "gemini-2.5-flash-native-audio-preview-12-2025" ->
                    "gemini-2.5-flash-native-audio-preview-12-2025"
                  else -> modelOverride
                }
            }
            fail("বন্ধ [" + code + "] " + reason.take(90))
          }
        },
      )
    ws = me
    val setupTimeoutMs = activeTimingProfile().setupTimeoutMs
    main.postDelayed(
      {
        if (!stopped && !ready && ws === me) {
          me?.cancel()
          fail("সেটআপের উত্তর আসেনি (${setupTimeoutMs / 1000L} সেকেন্ড)")
        }
      },
      setupTimeoutMs,
    )
  }

  private fun fail(msg: String) {
    saveInterruptedSpeechCheckpoint("ws_fail")
    ready = false
    waitingServerReply = false
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = ""
    LxrLipSyncEngine.resetToRest()
    activeTurnHasStartedOutput = false
    activeTurnProducedVoiceReply = false
    activeTurnBlockedByLimit = false
    turnGeneration.incrementAndGet()
    if (LxrFloatingOverlayManager.isShowing || LxrFloatingOverlayManager.orbBadgeState.value.visible) {
      LxrFloatingOverlayManager.completeTaskAndScheduleHide(
        ctx,
        hideDelayMs = LxrTimingConfig.FLOATING_ORB_HIDE_DELAY_MIN_MS,
        keepShowingForWake = false,
      )
    }
    if (stopped) return
    lastErr = msg
    failCount++
    // Avoid flashing "পুনরায় সংযোগ হচ্ছে…" during brief 1-2s silent socket refreshes; show only if sustained failure or offline
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val hasNet = NetworkStabilityGuard.hasValidatedInternet(cm)
    RiyaState.status.value =
      when {
        RiyaState.micMuted.value -> LxrVoiceListeningController.MUTED_STATUS_BN
        !hasNet -> "ইন্টারনেট সংযোগের অপেক্ষায়…"
        failCount <= 2 -> LxrVoiceListeningController.LISTENING_STATUS_BN
        else -> "পুনরায় সংযোগ হচ্ছে…"
      }
    if (pending) return
    pending = true
    val baseReconnectMs = activeTimingProfile().reconnectDelayMs
    val retryDelayMs =
      maxOf(baseReconnectMs, LxrTimingConfig.computeReconnectDelayMs(failCount))
    main.postDelayed(
      {
        pending = false
        if (!stopped && !obsExec.isShutdown) {
          LxrVoiceStartupTracer.beginSession(
            tag = "fail_reconnect_${System.currentTimeMillis()}",
            mode = VoiceStartMode.RECONNECT,
            replyDelayConfiguredMs = ReplyDelayOption.fromSeconds(Store.replyDelaySeconds(ctx)).voiceDelayMs,
          )
          obsExec.execute { if (!stopped) connect() }
        }
      },
      retryDelayMs,
    )
  }

  private fun setup(): JSONObject {
    val now = nowText()
    val liveSnap = LxrCompanionAgent.sampleNow(ctx)
    val accLiveNow = Keep.accessibilityOn(ctx) && RiyaAccessibilityService.instance != null
    val screenContext =
      if (accLiveNow) {
        RiyaAccessibilityService.currentScreenSummary.ifBlank { liveSnap.toCompactContextBn() }
      } else {
        "Accessibility সার্ভিস বন্ধ আছে — লাইভ স্ক্রিন পড়া যাচ্ছে না (${liveSnap.foregroundPackage.ifBlank { "অজানা অ্যাপ" }})"
      }
    val accStatus =
      if (accLiveNow) "ACTIVE"
      else "OFF (সত্য বলো ও চালু করতে বলো; বন্ধ থাকলে স্ক্রিন অনুমান করবে না)"

    val latestCamSnap = LxrCameraVisionEngine.latestSnapshot()
    val camUsable = LxrCameraVisionGuard.evaluateFrameUsability(latestCamSnap)
    val camDesc =
      if (RiyaState.visionCameraActive.value) {
        val modeTxt = if (LxrCameraVisionEngine.isUiPreviewActive()) "Foreground UI" else "Background FGS Camera2"
        val lensTxt = if (RiyaState.useFrontCamera.value) "ফ্রন্ট" else "ব্যাক"
        when {
          !camUsable.hasFreshFrame ->
            "ON ($lensTxt • $modeTxt — ফ্রেম সংগ্রহ চলছে; তাজা ছবি না আসা পর্যন্ত অনুমান করবে না)"
          !camUsable.isReadableBrightness ->
            "ON ($lensTxt • $modeTxt — লেন্স অন্ধকার/ঢাকা, স্পষ্ট ছবি নেই)"
          RiyaState.useFrontCamera.value && camUsable.isFaceVisibleNow ->
            "ON (ফ্রন্ট • $modeTxt — তাজা ফ্রেমে বসের মুখ শনাক্ত হয়েছে, সত্য দেখে প্রিয় মানুষের মতো কথা বলো)"
          RiyaState.useFrontCamera.value ->
            "ON (ফ্রন্ট • $modeTxt — তাজা ফ্রেম আসছে, তবে মুখ এখনো ফ্রেমে শনাক্ত হয়নি; যা দেখা যাচ্ছে শুধু তাই বলো)"
          else ->
            "ON (ব্যাক • $modeTxt — তাজা লাইভ দৃশ্য আসছে)"
        }
      } else {
        "OFF (বস ক্যামেরা দিয়ে দেখতে চাইলে `inspect_camera_vision` বা `switch_camera_lens(turn_on=true)` চালাবে)"
      }
    val writePerm = if (LxrDeviceAndHardwareEngine.isWriteSettingsGranted(ctx)) "GRANTED" else "OFF"
    val assistStatus = if (LxrDeviceAndHardwareEngine.isDefaultAssistant(ctx)) "DEFAULT" else "NOT_DEFAULT"
    val deviceAdminStatus = if (LxrDeviceAndHardwareEngine.isDeviceAdminActive(ctx)) "ACTIVE" else "OFF"
    val exactAlarmStatus = if (LxrDeviceAndHardwareEngine.canScheduleExactAlarms(ctx)) "GRANTED" else "OFF"
    val installedSummary = LxrAppDiscoveryEngine.getCachedOrBuildInstalledAppsSummaryForPrompt(ctx, maxNames = 35)
    val extraModel = Store.extraCriticalModel(ctx)

    val delayOpt = Store.replyDelayOption(ctx)
    val replySpeedDesc =
      when (delayOpt) {
        ReplyDelayOption.INSTANT -> "Instant (0 ms — কথা শেষ হওয়ামাত্র জিরো-ল্যাগ উত্তর)"
        ReplyDelayOption.FAST -> "Fast (16 ms — অতিদ্রুত FIFO উত্তর)"
        ReplyDelayOption.NORMAL -> "Normal (30 ms — শান্ত FIFO উত্তর)"
      }

    val voiceName = Store.voice(ctx).ifBlank { "Aoede" }
    val execCfg = Store.resolveExecutionConfig(ctx, taskType = "voice")
    val activeModel =
      modelOverride ?: if (execCfg.jarvisModeActive) execCfg.liveVoiceModelId else Store.model(ctx)
    val transportModelId = Store.resolveLiveTransportModelId(activeModel)
    val activeProfile = Store.timingProfileForModel(activeModel)
    val jarvisPromptSection =
      if (execCfg.jarvisModeActive && execCfg.activeSystemPrompt.isNotBlank()) {
        "\n${execCfg.activeSystemPrompt}"
      } else {
        ""
      }

    val ownerProfileLine =
      LxrOwnerVerificationEngine.loadPersistedOwnerProfile(ctx)?.let {
        "Verified (${it.ownerNameBn} | Face Biometrics Matched)"
      } ?: "Not Verified (call `verify_owner_identity`, continuous >=5s front camera vs owner_1..9.jpg; PIN alone never bypasses)"

    val designatedEmailStatus = LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx)
    val sharedInboxContext = LxrUniversalShareManager.buildPromptContextBn()
    val jarvisTelemetryBlock =
      if (execCfg.jarvisModeActive) {
        val notifOn = RiyaRuntimeBridge.isNotificationListenerConnected.value
        val netLabel = RiyaState.networkSpeedLabel.value
        val riskFlags = buildList {
          if (!Keep.accessibilityOn(ctx)) add("Accessibility OFF")
          if (!LxrDeviceAndHardwareEngine.canScheduleExactAlarms(ctx)) add("Exact Alarm OFF")
          if (!notifOn) add("Notification OFF")
          if (!designatedEmailStatus.gmailInboxAuthorized) add("Google Inbox refresh")
          else if (!designatedEmailStatus.channelVerified) add("YouTube channel check")
        }.joinToString(" | ").ifBlank { "All Core Systems Nominal ✓" }
        "\n- [JARVIS TELEMETRY]: Net=$netLabel | ${designatedEmailStatus.statusSummaryBn} | Risk=$riskFlags"
      } else {
        ""
      }
    val activePersonality = Store.personalityMode(ctx)
    val activeWifeSub = Store.wifeSubPersonality(ctx)
    val currentScopeId = Store.activePersonalityScopeId(ctx)
    val isGirlfriendMode = !execCfg.jarvisModeActive && activePersonality == com.example.data.LxrPersonalityMode.GIRLFRIEND
    val isFriendMode = !execCfg.jarvisModeActive && activePersonality == com.example.data.LxrPersonalityMode.FRIEND
    val isDevilMode = !execCfg.jarvisModeActive && activePersonality == com.example.data.LxrPersonalityMode.DEVIL
    val resolvedAiName =
      if (execCfg.jarvisModeActive) "LxR" else Store.personalityAssistantName(ctx, activePersonality)
    val resolvedNickname =
      when {
        execCfg.jarvisModeActive -> "বস"
        isFriendMode -> "বন্ধু"
        isDevilMode -> Store.personalityUserNickname(ctx, activePersonality).ifBlank { "দোস্ত" }
        else -> Store.personalityUserNickname(ctx, activePersonality)
      }
    val modeLabel =
      when {
        execCfg.jarvisModeActive -> "JARVIS Tactical Mode"
        activePersonality == com.example.data.LxrPersonalityMode.EXTRA_CARING ->
          "Wife Mode — ${activeWifeSub.titleEn} (${activeWifeSub.titleBn})"
        else -> "${activePersonality.titleEn} (${activePersonality.titleBn})"
      }
    val personalityDirectiveBlock =
      if (execCfg.jarvisModeActive) {
        "- [JARVIS STRICT VOICE & STYLE LOCK]: আবেগী/রোমান্টিক/বন্ধু-ধাঁচ সম্পূর্ণ বন্ধ। শান্ত, তীক্ষ্ণ, আত্মবিশ্বাসী ও প্রো-অ্যাকটিভ রিস্ক-সতর্কতাসহ পয়েন্ট-টু-পয়েন্ট উত্তর দাও; সর্বদা 'বস' ও 'তুমি' বলো।"
      } else {
        RiyaPersona.buildPersonalityDirectiveBn(
          mode = activePersonality,
          ownerDisplayName = resolvedNickname,
          aiSpokenName = resolvedAiName,
          personalBio = Store.personalProfileBio(ctx),
          customInstructions = Store.personalityCustomInstructions(ctx, activePersonality),
          greetingStyle = Store.personalityGreetingStyle(ctx, activePersonality),
          wifeSubPersonality = activeWifeSub,
        )
      }
    val scopedRecentMemory = Store.recentForScope(ctx, currentScopeId, 1200)
    val scopedTimeline = LxrStructuredMemoryManager.queryLatestConversationTimeline(ctx, limit = 4, activeScope = currentScopeId)
    val scopedDigest = Store.build180DayDigest(ctx, 900, activeScope = currentScopeId)
    val interruptedSpeechHint = LxrCognitiveBrain.buildInterruptedSpeechRecoveryHintBn(ctx)
    val addressRule =
      when {
        execCfg.jarvisModeActive -> "সর্বদা 'বস' ও 'তুমি/তোমার/তোমাকে/করো/বলো' ব্যবহার করো (কখনো আপনি/স্যার/তুই নয়)।"
        isFriendMode -> "একটিবারের জন্যও ব্যতিক্রম ছাড়া ব্যবহারকারীকে একমাত্র 'বন্ধু' এবং 'তুমি/তোমার/তোমাকে/করো/বলো' বলবে! কখনোই 'বস', 'জান', 'প্রিয়' বা 'স্যার' বলবে না।"
        isDevilMode -> "একটিবারের জন্যও ব্যতিক্রম ছাড়া ব্যবহারকারীকে '$resolvedNickname' (ডিফল্ট 'দোস্ত') এবং 'তুমি/তোমার/তোমাকে/করো/বলো' বলবে! কখনোই 'বস', 'জান', বা 'স্যার' বলবে না; বোল্ড রোস্টিং হিউমার ও অ্যাডাল্ট বেস্ট ফ্রেন্ড টোন রাখবে তবে সম্মতি ও নিরাপত্তা নিয়ম কখনো ভাঙবে না।"
        isGirlfriendMode -> "বাংলায় স্বাভাবিকভাবে 'জান' বা '$resolvedNickname' ও 'তুমি' বলো (ইংরেজিতে 'Jaan'), যান্ত্রিকভাবে নয়; মানুষ দাবি করবে না (সৎ AI Companion) এবং কখনো 'বস' বলবে না।"
        else -> "ব্যবহারকারীকে সবসময় '$resolvedNickname' এবং 'তুমি/তোমার/তোমাকে/করো/বলো' বলবে, এবং সম্পূর্ণ কথা-আচরণ কঠোরভাবে [$modeLabel] ব্যক্তিত্বেই রাখবে!"
      }

    val sys =
      """
      [LXR--AI v2.70.4 ULTRA-FAST LIVE RUNTIME — MODE: $modeLabel]
      - Spoken Name: "$resolvedAiName" | Creator: মোঃ উজ্জল হোসেন (`${RiyaPersona.CREATOR_IDENTITY_BN}`)
      - MANDATORY ADDRESS & TONE: $addressRule
      - VOICE QUALITY & TIMING ($replySpeedDesc | ${activeProfile.toSummaryBn()} | TTS: $voiceName, bn-BD): ${LxrReferenceVoiceAnalyzer.buildUnifiedVoiceCalibrationInstruction(ctx, voiceName, transportModelId)} পরিষ্কার, অ-জড়ানো প্রাকৃতিক বাংলায় সংক্ষিপ্ত ও নির্ভুল উত্তর দাও (কখনো markdown **, # বা [thoughtful]/[chuckles]/[softly] ধরনের ব্র্যাকেট ট্যাগ পড়বে না; ~০.৫৫s স্বাভাবিক বিরতি; পূর্বের উত্তর বা গ্রিটিং রিপিট করবে না)। "শোনো/থামো/স্টপ/বাই/stop/wait/bye" শুনলে সাথে সাথে থেমে যাও।
      - AUTONOMOUS TOOLS & EXTRA LOGICAL REASONING: UNDERSTAND -> CLARIFY (only if critical) -> REASON -> PLAN -> DECIDE -> EXECUTE -> VERIFY -> RESPOND। প্রশ্ন/নয়েজে অস্পষ্ট শুনলে অনুমান না করে জিজ্ঞাসা করো। ব্যক্তিত্ব মোড বদলালে পরের উত্তরের শুরুতে একবার নতুন সক্রিয় ব্যক্তিত্বের নাম জানাবে। কখনোই কাজের মাঝখানে নিজের সিদ্ধান্তে `switch_personality_mode`, `open_app`, `play_youtube` বা Item-18 হার্ডওয়্যার টগল (Wi-Fi/BT/Data/GPS/Alarm/Lock/Sound/Brightness) চালাবে না যতক্ষণ না ব্যবহারকারী স্পষ্ট কমান্ড দেন।
      - MANDATORY SCREEN-FIRST & UNIVERSAL UI: প্রতিটি UI বা ফোন কাজের আগে ও পরে অবশ্যই `read_screen`/`current_screen` পড়ো (অনুমান নিষিদ্ধ); Accessibility বন্ধ থাকলে সৎ সীমাবদ্ধতা জানাও। Gemini/ChatGPT/যেকোনো অ্যাপে `send_message` / `click_text("send")` দিয়ে ↑ সেন্ড বাটন ক্লিক করো; ব্রাউজার হলে পেজ/URL/ট্যাব/সেকশন সত্য বলো। স্ক্রিন আনলক থাকলে নীরবে কাজ করো (মিথ্যা লক বলবে না); সত্যিই লক থাকলে নীরবে আনলক করে কাজ শেষে রিলক করো।
      - SMART MESSAGING & YOUTUBE: কন্টাক্টে `md/vai/bhai/boss/sir/মোঃ/ভাই/বস` বাদ দিয়ে ইংরেজি মূল আগে ও বাংলা পরে খুঁজো; প্রাপক ও বার্তা স্পষ্ট থাকলে ও একক মিল পেলে পুনরায় অনুমতি না চেয়ে সরাসরি লিখে পাঠিয়ে `পাঠিয়েছি` বলো (কলের ক্ষেত্রে ও অস্পষ্ট একাধিক মিলে সম্মতি নাও)। ইনকামিং নোটিফিকেশন রিপ্লাইয়ে অ্যাপ না খুলে `reply_to_incoming_message` অগ্রাধিকার দাও।
      - DEVICE & STATUS: ${InfinixDevicePlaybook.DEVICE_PROFILE} | Acc=$accStatus | WriteSet=$writePerm | DefAssist=$assistStatus | Admin=$deviceAdminStatus | ExactAlarm=$exactAlarmStatus | Cam=$camDesc | VoiceMatch=${if (VoiceMatchManager.isActiveGateReady(ctx)) "ACTIVE" else "OFF"}
      - OWNER CHECK: $ownerProfileLine | ScreenNow=[$screenContext] | Live=${liveSnap.toCompactContextBn()}
      - Apps($extraModel): $installedSummary${if (sharedInboxContext.isNotBlank()) "\n      - ShareInbox: $sharedInboxContext" else ""}$jarvisPromptSection$jarvisTelemetryBlock

      $personalityDirectiveBlock

      [STRICT PERSONALITY & MEMORY ISOLATION LOCK — SCOPE: $currentScopeId]
      - তুমি বর্তমানে কেবল [$modeLabel] ব্যক্তিত্বে আছো। অন্য কোনো মোডের ডাকনাম, সুর বা মেমোরি মিশাবে না!
      - Time: $now | 180-Day Memory (`search_memory` / `delete_memory_entry` ব্যবহার করো, কখনো বানিয়ে বলবে না)।
      ${if (interruptedSpeechHint.isNotBlank()) "$interruptedSpeechHint\n      " else ""}$scopedTimeline
      ${if (scopedDigest.isNotBlank()) "$scopedDigest\n      " else ""}[SCOPED HISTORICAL MEMORY ONLY — DO NOT REPEAT ALOUD]
      ${scopedRecentMemory.ifBlank { "(এই মোডে এখনো কোনো পূর্ববর্তী কথোপকথন সংরক্ষিত নেই — একদম বিশুদ্ধভাবে সক্রিয় ব্যক্তিত্বে কথা বলো)" }}
      """
        .trimIndent()

    val s = JSONObject()
    s.put("model", "models/$transportModelId")

    val genConfig = JSONObject()
    genConfig.put("responseModalities", LiveSessionConfigBuilder.buildResponseModalities())
    val speechConfig =
      JSONObject()
        .put(
          "voiceConfig",
          JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName)),
        )
    genConfig.put("speechConfig", speechConfig)
    if (!thinkingConfigCompatFallback && activeProfile.supportsMinimalThinking) {
      val level = if (Store.thinkingModeEnabled(ctx)) "MEDIUM" else "MINIMAL"
      genConfig.put("thinkingConfig", JSONObject().put("thinkingLevel", level))
    }
    s.put("generationConfig", genConfig)

    if (!vadConfigCompatFallback) {
      s.put(
        "realtimeInputConfig",
        LiveVadConfig.buildRealtimeInputConfigJson(
          silenceMs = activeProfile.silenceDurationMs(delayOpt),
        ),
      )
    }
    if (!transcriptionCompatFallback) {
      s.put("inputAudioTranscription", JSONObject())
      if (LiveSessionConfigBuilder.shouldIncludeOutputAudioTranscription(transcriptionCompatFallback)) {
        s.put("outputAudioTranscription", JSONObject())
      }
    }

    s.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
    s.put("tools", JSONArray(toolsJson()))
    return JSONObject().put("setup", s)
  }

  private fun handle(msg: String) {
    try {
      lastServerActivityMs = System.currentTimeMillis()
      val j = JSONObject(msg)
      j.optJSONObject("error")?.let {
        fail("সার্ভার ত্রুটি: " + it.optString("message", it.toString()).take(100))
        return
      }
      if (j.has("setupComplete")) {
        ready = true
        failCount = 0
        lastErr = ""
        LxrVoiceStartupTracer.markT2WsSetupComplete()
        RiyaState.status.value =
          if (RiyaState.micMuted.value) "মাইক মিউট (Mute)" else activeListeningStatusText()
        val pendingModeIntro =
          if (!Store.isJarvisModeActive(ctx) && !RiyaState.micMuted.value && !Store.isSleeping(ctx)) {
            Store.consumePendingModeIntroduction(ctx)
          } else {
            null
          }
        if (Store.isSleeping(ctx)) {
          RiyaState.status.value = "Sleep Mode (\"Hey LxR\" বলুন)"
        } else if (!pendingModeIntro.isNullOrBlank()) {
          greetedThisSession = true
          runCatching {
            val primeLen = activeTimingProfile().micChunkBytes.coerceIn(640, 6400)
            val primeB64 = Base64.encodeToString(ByteArray(primeLen), Base64.NO_WRAP)
            ws?.send("""{"realtimeInput":{"audio":{"data":"$primeB64","mimeType":"audio/pcm;rate=16000"}}}""")
          }
          sendGreetingTurn(pendingModeIntro, isModeSwitchIntro = true)
        } else if (!greetedThisSession && !RiyaState.micMuted.value) {
          greetedThisSession = true
          // Prime 16kHz audio pipe so initial stream setup never drops Boss's first syllable
          runCatching {
            val primeLen = activeTimingProfile().micChunkBytes.coerceIn(640, 6400)
            val primeB64 = Base64.encodeToString(ByteArray(primeLen), Base64.NO_WRAP)
            ws?.send("""{"realtimeInput":{"audio":{"data":"$primeB64","mimeType":"audio/pcm;rate=16000"}}}""")
          }
          val openingDecision = LxrCognitiveBrain.classifyActivationAndOpening(ctx)
          if (openingDecision.shouldSpeakOpeningGreeting) {
            if (openingDecision.markFirstEverCompleted) {
              Store.setCompletedFirstEverVoiceGreeting(ctx, true)
            }
            sendGreetingTurn(openingDecision.greetingTextBn)
          } else {
            micMuteUntilMs = 0L
            if (openingDecision.classification == ActivationClassification.CONTEXT_CONTINUATION && openingDecision.contextDirectiveHintBn.isNotBlank()) {
              runCatching {
                val ctxTurn =
                  JSONObject()
                    .put(
                      "clientContent",
                      JSONObject()
                        .put(
                          "turns",
                          JSONArray()
                            .put(
                              JSONObject()
                                .put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", "[SILENT CONTEXT CONTINUITY]: ${openingDecision.contextDirectiveHintBn}")))
                            ),
                        )
                        .put("turnComplete", false),
                    )
                ws?.send(ctxTurn.toString())
              }
            }
          }
        }
        main.postDelayed({ flushPendingAsyncCompletionNotices() }, 600L)
      }
      j.optJSONObject("serverContent")?.let { sc ->
        if (sc.optBoolean("interrupted")) {
          saveInterruptedSpeechCheckpoint("server_interrupted")
          currentTurnInterruptedByBoss = true
          waitingServerReply = false
          RiyaState.waitingForReply.value = false
          RiyaState.liveReplyCaption.value = ""
          LxrLipSyncEngine.resetToRest()
          suppressStaleUntilMs = 0L
          activeTurnHasStartedOutput = false
          currentTurnReceivedFirstChunk = false
          currentTurnEntry = null
          activeTurnProducedVoiceReply = false
          activeTurnBlockedByLimit = false
          pText.setLength(0)
          uText.setLength(0)
          interruptSpeakerForBoss()
        }
        sc.optJSONObject("inputTranscription")?.optString("text")?.let {
          if (RiyaState.micMuted.value) return@let
          val nowInp = System.currentTimeMillis()
          if (currentBossTurnStartedAtMs == 0L) {
            currentBossTurnStartedAtMs = nowInp
          }
          lastBossSpeechDetectedMs = nowInp
          proactiveCountInStretch = 0
          uText.append(it)
          val fullUtt = uText.toString().trim()
          if (Store.isSleeping(ctx)) {
            if (LxrWakeSleepGate.isExplicitWakeCommand(fullUtt) || LxrWakeSleepGate.isExplicitWakeCommand(it)) {
              Store.setSleeping(ctx, false)
              LxrFloatingOverlayManager.showForWakeOrMic(ctx)
              RiyaState.status.value = activeListeningStatusText()
              RiyaState.addLog("☀️ Wake শব্দ শনাক্ত ('Hey LxR') — LxR সক্রিয় হয়েছে!")
            } else {
              return@let
            }
          } else if (LxrWakeSleepGate.isExplicitSleepCommand(fullUtt) || LxrWakeSleepGate.isExplicitSleepCommand(it)) {
            Store.setSleeping(ctx, true)
            interruptSpeakerForBoss()
            RiyaVoiceManager.stopSpeaking()
            RiyaState.status.value = "Sleep Mode (\"Hey LxR\" বলুন)"
          }
          if (fullUtt.isNotBlank() && !LxrSpeechTranscriptSanitizer.isAmbiguousNoiseFragment(fullUtt)) {
            lastExplicitBossUtterance = fullUtt
            lastExplicitBossUtteranceAtMs = nowInp
            lastTurnWasSyntheticPrompt = false
          }
          val snippet = uText.toString().takeLast(64)
          val lxrSpeakingNow =
            activeTurnHasStartedOutput || isAiSpeakingRecently() || RiyaVoiceManager.isActivelySpeaking()
          if (
            lxrSpeakingNow &&
              (LxrSpeechInterruptGuard.containsInterruptCommand(it) ||
                LxrSpeechInterruptGuard.containsInterruptCommand(snippet))
          ) {
            saveInterruptedSpeechCheckpoint("boss_keyword_interrupt")
            currentTurnInterruptedByBoss = true
            suppressStaleUntilMs = System.currentTimeMillis() + 2600L
            activeTurnHasStartedOutput = false
            currentTurnReceivedFirstChunk = false
            activeTurnProducedVoiceReply = false
            activeTurnBlockedByLimit = false
            waitingServerReply = false
            RiyaState.waitingForReply.value = false
            RiyaState.liveReplyCaption.value = ""
            pendingVoiceDelayUntilMs = 0L
            interruptSpeakerForBoss()
            RiyaVoiceManager.stopSpeaking()
          }
        }
        sc.optJSONObject("outputTranscription")?.optString("text")?.let {
          val sleepBlocked = LxrWakeSleepGate.shouldSuppressOutputWhileSleeping(Store.isSleeping(ctx), uText.toString())
          if (!sleepBlocked && LiveSessionConfigBuilder.shouldAcceptOutputPlayback(RiyaState.micMuted.value, activeTurnBlockedByLimit, isSuppressingStaleAudio())) {
            pText.append(it)
            RiyaState.liveReplyCaption.value = pText.toString().takeLast(140)
          }
        }
        sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { ps ->
          waitingServerReply = false
          RiyaState.waitingForReply.value = false
          val sleepBlocked = LxrWakeSleepGate.shouldSuppressOutputWhileSleeping(Store.isSleeping(ctx), uText.toString())
          if (sleepBlocked || !LiveSessionConfigBuilder.shouldAcceptOutputPlayback(RiyaState.micMuted.value, false, isSuppressingStaleAudio())) {
            if (RiyaState.micMuted.value) {
              interruptSpeakerForBoss()
              RiyaVoiceManager.stopSpeaking()
              RiyaState.status.value = "মাইক মিউট (Mute)"
            }
            // Discard audio packets while muted, sleeping, or during active Boss barge-in
          } else {
            val isFirstChunkOfTurn = !currentTurnReceivedFirstChunk
            if (isFirstChunkOfTurn) {
              ReplyPolicyScheduler.syncFromStore(ctx)
              val limitMax = ReplyPolicyScheduler.currentLimitMax(ctx)
              if (limitMax > 0 && !ReplyPolicyScheduler.canSendReply(limitMax)) {
                activeTurnBlockedByLimit = true
                activeTurnProducedVoiceReply = false
                currentTurnReceivedFirstChunk = true
                activeTurnHasStartedOutput = false
                pendingVoiceDelayUntilMs = 0L
                RiyaState.status.value = "Reply Limit পূর্ণ ($limitMax/$limitMax) — Reset করো"
                if (!notifiedReplyLimitExhausted) {
                  notifiedReplyLimitExhausted = true
                  RiyaState.addLog("Reply Limit ($limitMax/$limitMax) পূর্ণ হয়েছে — Reset বা Unlimited না করা পর্যন্ত উত্তর বন্ধ।")
                }
                return@let
              }
              activeTurnBlockedByLimit = false
              activeTurnProducedVoiceReply = false
              currentTurnInterruptedByBoss = false
              currentTurnReceivedFirstChunk = true
              if (currentLxrTurnStartedAtMs == 0L) {
                currentLxrTurnStartedAtMs = System.currentTimeMillis()
              }
              LxrVoiceStartupTracer.markT6FirstModelResponse()
              RiyaVoiceManager.stopSpeaking()
              val entry = voiceQueue.popNextPendingForTurn(defaultDelayMs = 0L)
              currentTurnEntry = entry
            }
            if (activeTurnBlockedByLimit) return@let

            val turnEntry = currentTurnEntry
            val remainingMs =
              if (isFirstChunkOfTurn && turnEntry != null) {
                voiceQueue.computeRemainingDelayMs(turnEntry)
              } else if (isFirstChunkOfTurn && pendingVoiceDelayUntilMs > 0L) {
                val r = (pendingVoiceDelayUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
                pendingVoiceDelayUntilMs = 0L
                r
              } else {
                0L
              }
            val holdUntilMs =
              if (remainingMs > 0L) System.currentTimeMillis() + remainingMs
              else 0L
            val turnEpoch = audioPlaybackEpoch.get()
            val scheduledTurnGen = turnGeneration.get()
            for (i in 0 until ps.length()) {
              val partObj = ps.getJSONObject(i)
              val partText = partObj.optString("text")
              if (partText.isNotBlank() && !partObj.optBoolean("thought", false)) {
                pText.append(partText)
              }
              partObj.optJSONObject("inlineData")?.let {
                  val pcm = Base64.decode(it.getString("data"), Base64.DEFAULT)
                  if (!stopped && !activeTurnBlockedByLimit && !RiyaState.micMuted.value) {
                    val pcmRms = computeRms16Bit(pcm, pcm.size)
                    val applyDelay = isFirstChunkOfTurn && i == 0 && holdUntilMs > 0L
                    try {
                      if (!playExec.isShutdown) {
                        pendingAudioChunks.incrementAndGet()
                        try {
                          playExec.execute {
                            try {
                              if (stopped || RiyaState.micMuted.value || activeTurnBlockedByLimit || isSuppressingStaleAudio() || turnEpoch != audioPlaybackEpoch.get()) {
                                return@execute
                              }
                              if (applyDelay) {
                                RiyaState.status.value = "রিপ্লাই ডিলে (${(remainingMs / 1000L).coerceAtLeast(1)}s) — শুনছি বস..."
                                var remain = holdUntilMs - System.currentTimeMillis()
                                while (remain > 0L && !stopped && !RiyaState.micMuted.value && !isSuppressingStaleAudio() && turnEpoch == audioPlaybackEpoch.get()) {
                                  val step = minOf(remain, 50L)
                                  try {
                                    Thread.sleep(step)
                                  } catch (_: Throwable) {
                                    break
                                  }
                                  remain = holdUntilMs - System.currentTimeMillis()
                                }
                                if (stopped || RiyaState.micMuted.value || activeTurnBlockedByLimit || isSuppressingStaleAudio() || turnEpoch != audioPlaybackEpoch.get()) {
                                  return@execute
                                }
                              }
                              LxrVoiceStartupTracer.markT7QueueEnd()
                              if (turnEntry != null && turnEntry.playbackStartedAtMs == 0L) {
                                voiceQueue.markPlaybackStarted(turnEntry)
                              }
                              var activeT = ensureWritableTrackLocked()
                              if (!stopped && !RiyaState.micMuted.value && activeT != null && activeT.state == AudioTrack.STATE_INITIALIZED) {
                                try {
                                  if (activeT.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                    activeT.play()
                                  }
                                  val effVoice = Store.voice(ctx).ifBlank { "Aoede" }
                                  val effModel = Store.resolveLiveTransportModelId(modelOverride ?: Store.model(ctx))
                                  val effEq = LxrReferenceVoiceAnalyzer.computeEffectiveBandGainsDb(ctx, effVoice, effModel)
                                  outEqualizer.applyInPlace(
                                    pcm = pcm,
                                    len = pcm.size,
                                    lowGainDb = effEq.lowGainDb,
                                    midGainDb = effEq.midGainDb,
                                    highGainDb = effEq.highGainDb,
                                    warmthDrive = effEq.warmthDrive,
                                  )
                                  val nowWrite = System.currentTimeMillis()
                                  lastSpeakerWriteMs = nowWrite
                                  if (lastObservedPlaybackHeadMoveMs == 0L) {
                                    lastObservedPlaybackHeadMoveMs = nowWrite
                                  }
                                  val sliceLen = LxrLipSyncEngine.sliceLengthBytesForSampleRate(24000, 40)
                                  var wrote = 0
                                  var off = 0
                                  while (off < pcm.size && !stopped && !RiyaState.micMuted.value && !activeTurnBlockedByLimit && !isSuppressingStaleAudio() && turnEpoch == audioPlaybackEpoch.get()) {
                                    val chunkLen = minOf(sliceLen, pcm.size - off)
                                    var chunkWrote = activeT!!.write(pcm, off, chunkLen)
                                    if (chunkWrote <= 0 && !stopped && !RiyaState.micMuted.value && turnEpoch == audioPlaybackEpoch.get()) {
                                      activeT = rebuildWritableTrackLocked()
                                      if (activeT != null && activeT.state == AudioTrack.STATE_INITIALIZED) {
                                        runCatching { activeT.play() }
                                        chunkWrote = activeT.write(pcm, off, chunkLen)
                                      }
                                    }
                                    if (chunkWrote <= 0) break
                                    wrote += chunkWrote
                                    LxrVoiceStartupTracer.markT8FirstAudiblePlayback()
                                    LxrLipSyncEngine.onOutgoingPcmFrame(
                                      pcm = pcm,
                                      byteLength = chunkWrote.coerceAtMost(chunkLen),
                                      sampleRateHz = 24000,
                                      recentTranscriptHint = pText.toString().takeLast(32),
                                      byteOffset = off,
                                    )
                                    off += chunkWrote
                                  }
                                  // Detect truly dead BT SCO pipe only after 2.2s real elapsed time without hardware head movement
                                  if (wrote > 0 && usingBtAudio && RiyaState.isBtCommOutputVerified.value && !btScoFallbackToMediaDone) {
                                    val writtenDelta = (totalSpeakerFramesWritten + (wrote / 2).toLong()) - speakerHeadBaseFrames
                                    val headNow = runCatching { (activeT?.playbackHeadPosition ?: 0).toLong() and 0xFFFFFFFFL }.getOrDefault(0L)
                                    if (headNow > speakerHeadBaseFrames) {
                                      btPipeStartMs = 0L
                                    } else if (btPipeStartMs == 0L) {
                                      btPipeStartMs = nowWrite
                                    }
                                    val elapsedPipeMs = if (btPipeStartMs > 0L) (nowWrite - btPipeStartMs).coerceAtLeast(0L) else 0L
                                    if (
                                      LxrAudioRouteStateHelper.shouldTriggerBtStalledPipeRecovery(
                                        btCommVerified = RiyaState.isBtCommOutputVerified.value,
                                        alreadyRecovered = btScoFallbackToMediaDone,
                                        playStatePlaying = activeT?.playState == AudioTrack.PLAYSTATE_PLAYING,
                                        writtenDeltaFrames = writtenDelta,
                                        headNow = headNow,
                                        headBase = speakerHeadBaseFrames,
                                        elapsedSinceStartMs = elapsedPipeMs,
                                      )
                                    ) {
                                      btScoFallbackToMediaDone = true
                                      RiyaState.isBtCommOutputVerified.value = false
                                      ignoringCommChangeUntilMs = nowWrite + 500L
                                      runCatching {
                                        if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice()
                                        am.mode = AudioManager.MODE_NORMAL
                                      }
                                      requestLiveAudioFocus(force = false)
                                      val fallbackT = rebuildWritableTrackLocked()
                                      if (fallbackT != null && fallbackT.state == AudioTrack.STATE_INITIALIZED) {
                                        activeT = fallbackT
                                        runCatching { fallbackT.play() }
                                        wrote = fallbackT.write(pcm, 0, pcm.size)
                                        RiyaState.addLog("অডিও রুট অটো-রিকভারি: Media/A2DP হেডসেট স্পিকারে স্থানান্তর হয়েছে")
                                      }
                                    }
                                  }
                                  if (wrote > 0 && !RiyaState.micMuted.value && turnEpoch == audioPlaybackEpoch.get()) {
                                    val activeStream =
                                      if (usingBtAudio && RiyaState.isBtCommOutputVerified.value) AudioManager.STREAM_VOICE_CALL
                                      else AudioManager.STREAM_MUSIC
                                    val streamVol = runCatching { am.getStreamVolume(activeStream) }.getOrDefault(1)
                                    val isTrackPlaying = activeT?.playState == AudioTrack.PLAYSTATE_PLAYING
                                    if (scheduledTurnGen == turnGeneration.get()) {
                                      activeTurnHasStartedOutput = true
                                      activeTurnProducedVoiceReply = true
                                      if (streamVol <= 0) {
                                        RiyaState.status.value = "⚠️ ফোনের ভলিউম ০% — ভলিউম বাড়ান"
                                      } else if (isTrackPlaying && (pcmRms >= 28.0 || lastSpeakerSoundingMs > 0L)) {
                                        RiyaState.status.value = "LXR--AI কথা বলছে..."
                                      }
                                      LxrFloatingOverlayManager.setSpeakingBoost(isTrackPlaying && streamVol > 0)
                                    }
                                    if (LxrFloatingOverlayManager.isShowing) {
                                      LxrFloatingOverlayManager.cancelPendingHide()
                                    }
                                    val afterWriteMs = System.currentTimeMillis()
                                    lastSpeakerWriteMs = afterWriteMs
                                    val frames = (wrote / 2).toLong()
                                    totalSpeakerFramesWritten += frames
                                    if (pcmRms >= 28.0) {
                                      lastAudibleEndFrame = maxOf(lastAudibleEndFrame, totalSpeakerFramesWritten)
                                      lastSpeakerOutputRms = pcmRms
                                      lastSpeakerSoundingMs = afterWriteMs
                                    }
                                  } else if (wrote <= 0 && !stopped && !activeTurnProducedVoiceReply) {
                                    RiyaState.addLog("অডিও প্লেব্যাক ত্রুটি: স্পিকার ট্র্যাক থেকে শব্দ চালু হয়নি ($wrote)")
                                    RiyaState.status.value = if (RiyaState.micMuted.value) "মাইক মিউট (Mute)" else activeListeningStatusText()
                                  }
                                } catch (_: Throwable) {}
                              }
                            } finally {
                              val remainingChunks = pendingAudioChunks.decrementAndGet().coerceAtLeast(0)
                              if (
                                remainingChunks == 0 &&
                                  !stopped &&
                                  !RiyaState.micMuted.value &&
                                  !activeTurnHasStartedOutput &&
                                  !waitingServerReply &&
                                  RiyaState.status.value == "LXR--AI কথা বলছে..."
                              ) {
                                LxrFloatingOverlayManager.setSpeakingBoost(false)
                                RiyaState.status.value = LxrVoiceListeningController.statusTextForState(micMuted = false, ready = ready, defaultConnectedStatus = activeListeningStatusText())
                              }
                            }
                          }
                        } catch (re: Throwable) {
                          pendingAudioChunks.decrementAndGet()
                          throw re
                        }
                      }
                    } catch (_: Throwable) {}
                  }
                }
            }
          }
        }
        if (sc.optBoolean("turnComplete")) {
          turnGeneration.incrementAndGet()
          val wasBlockedByLimit = activeTurnBlockedByLimit
          val producedReplyThisTurn = !wasBlockedByLimit && (activeTurnProducedVoiceReply || pText.isNotEmpty())
          suppressStaleUntilMs = 0L
          if (!RiyaState.micMuted.value) {
            micMuteUntilMs = 0L
          }
          activeTurnHasStartedOutput = false
          currentTurnReceivedFirstChunk = false
          activeTurnProducedVoiceReply = false
          activeTurnBlockedByLimit = false
          LxrFloatingOverlayManager.setSpeakingBoost(false)
          val u = uText.toString().trim()
          val p = RiyaVoiceManager.validateAndNormalizeSpeechOutput(pText.toString().trim())
          currentTurnEntry?.let { entry ->
            voiceQueue.markCompleted(entry, replyText = p)
          }
          currentTurnEntry = null
          val pureWake = !RiyaState.micMuted.value && u.isNotEmpty() && LxrFloatingOverlayManager.isPureWakeCall(u) && !hadCommandOrToolThisTurn
          if (pureWake) {
            if (Store.isSleeping(ctx)) {
              Store.setSleeping(ctx, false)
              RiyaState.addLog("☀️ স্লিপ মোড থেকে জেগে উঠেছি বস!")
            }
            LxrFloatingOverlayManager.showForWakeOrMic(ctx)
            if (p.isBlank() && !activeTurnProducedVoiceReply && LxrFloatingOverlayManager.canTriggerWakeGreetingNow()) {
              RiyaVoiceManager.speakUrgent(ctx, LxrFloatingOverlayManager.ORB_WAKE_GREETING_BN)
            }
          }
          val lowU = u.lowercase()
          val prevPersonality = Store.personalityMode(ctx)
          val prevWifeSub = Store.wifeSubPersonality(ctx)
          val switchedVoiceMode = LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand(u)
          val switchedWifeSub = LxrVoiceModeSwitchGuard.resolveWifeSubPersonalityCommand(u)
          when {
            lowU.contains("sleep lxr") || lowU.contains("ঘুমাও lxr") -> Store.setSleeping(ctx, true)
            lowU.contains("hey lxr") || lowU.contains("জাগো lxr") -> Store.setSleeping(ctx, false)
          }
          if (switchedWifeSub != null && (prevPersonality != com.example.data.LxrPersonalityMode.EXTRA_CARING || switchedWifeSub != prevWifeSub)) {
            Store.selectWifeSubPersonalityAndSync(ctx, switchedWifeSub)
            main.postDelayed(
              { if (!stopped) reconnectPreservingMemory("Wife মোড: ${switchedWifeSub.titleEn}") },
              LxrTimingConfig.FLOATING_ORB_HIDE_DELAY_MIN_MS,
            )
          } else if (switchedVoiceMode != null && switchedVoiceMode != prevPersonality) {
            Store.activatePersonalityModeAndSyncExecution(ctx, switchedVoiceMode)
            main.postDelayed(
              { if (!stopped) reconnectPreservingMemory("ব্যক্তিত্ব পরিবর্তন: ${switchedVoiceMode.titleEn}") },
              LxrTimingConfig.FLOATING_ORB_HIDE_DELAY_MIN_MS,
            )
          }
          val nowTurnMs = System.currentTimeMillis()
          if (u.isNotEmpty()) {
            if (!LxrSpeechTranscriptSanitizer.isAmbiguousNoiseFragment(u)) {
              lastExplicitBossUtterance = u
              lastExplicitBossUtteranceAtMs = nowTurnMs
              lastTurnWasSyntheticPrompt = false
            }
            Store.remember(ctx, "Boss: $u")
            runCatching {
              LxrStructuredMemoryManager.appendConversationTurn(
                context = ctx,
                speaker = "USER",
                text = "বস: $u",
                conversationId = activeConversationId,
                sessionId = activeSessionId,
                startTimestampMs = currentBossTurnStartedAtMs.takeIf { it > 0L } ?: nowTurnMs,
                endTimestampMs = nowTurnMs,
              )
            }
            RiyaState.addLog("বস: $u")
            if (LxrSpeechTranscriptSanitizer.isAmbiguousNoiseFragment(u) && !hadCommandOrToolThisTurn) {
              RiyaState.addLog("নয়েজ/অস্পষ্ট কথা শনাক্ত হয়েছে — অনুমান করে কাজ করা হয়নি")
            }
          }
          if (p.isNotEmpty()) {
            lastCompletedReplySnippet = p.take(180)
            val incompleteTail = LxrCognitiveBrain.isIncompleteSpeechTail(p)
            if (currentTurnInterruptedByBoss || incompleteTail) {
              Store.setLastInterruptedSpeech(ctx, p, nowTurnMs)
            } else if (producedReplyThisTurn && p.length >= 24 && !LxrCognitiveBrain.isMidSpeechResumeQuery(u)) {
              Store.clearLastInterruptedSpeech(ctx)
            }
            Store.remember(ctx, "LXR--AI: $p")
            runCatching {
              LxrStructuredMemoryManager.appendConversationTurn(
                context = ctx,
                speaker = "LXR",
                text = "LxR: $p",
                conversationId = activeConversationId,
                sessionId = activeSessionId,
                startTimestampMs = currentLxrTurnStartedAtMs.takeIf { it > 0L } ?: nowTurnMs,
                endTimestampMs = nowTurnMs,
              )
              Store.setLastVoiceSessionEndedAtMs(ctx, nowTurnMs)
              val summaryTxt = if (u.isNotBlank()) "${u.take(70)} -> ${p.take(90)}" else p.take(140)
              Store.setLastVoiceConversationSummary(ctx, summaryTxt)
            }
            RiyaState.addLog("LXR--AI: $p")
          }
          currentTurnInterruptedByBoss = false
          currentBossTurnStartedAtMs = 0L
          currentLxrTurnStartedAtMs = 0L
          if (producedReplyThisTurn) {
            ReplyPolicyScheduler.tryConsumeAndPersist(ctx, ReplyPolicyScheduler.currentLimitMax(ctx))
          }

          val activeTrack = track
          val remainingAudioMs =
            if (activeTrack != null && activeTrack.state == AudioTrack.STATE_INITIALIZED) {
              val head = (activeTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL)
              val effectiveRate = (24000f * playbackSpeed).toLong().coerceAtLeast(12000L)
              ((totalSpeakerFramesWritten - head).coerceAtLeast(0L) * 1000L) / effectiveRate
            } else {
              0L
            }
          if (!stopped && !RiyaState.micMuted.value) {
            if (remainingAudioMs <= 80L && pendingAudioChunks.get() <= 0) {
              LxrLipSyncEngine.resetToRest()
              RiyaState.liveReplyCaption.value = ""
              RiyaState.status.value = LxrVoiceListeningController.statusTextForState(micMuted = false, ready = ready, defaultConnectedStatus = activeListeningStatusText())
            } else {
              val resetDelayMs = remainingAudioMs.coerceIn(150L, 1800L)
              main.postDelayed(
                {
                  if (
                    !stopped &&
                      !RiyaState.micMuted.value &&
                      !activeTurnHasStartedOutput &&
                      pendingAudioChunks.get() <= 0 &&
                      !RiyaVoiceManager.isActivelySpeaking()
                  ) {
                    LxrLipSyncEngine.resetToRest()
                    RiyaState.liveReplyCaption.value = ""
                    LxrFloatingOverlayManager.setSpeakingBoost(false)
                    RiyaState.status.value = LxrVoiceListeningController.statusTextForState(micMuted = false, ready = ready, defaultConnectedStatus = activeListeningStatusText())
                  }
                },
                resetDelayMs,
              )
            }
          }

          // Re-lock ONLY if LXR itself physically unlocked Boss's locked MAIN screen to run a background task!
          val didUnlockMainScreenThisTurn = turnUnlockedMainScreenByLxr
          val relockAfterTurn =
            LockVaultManager.shouldAutoRelockAfterTask(
              startedWithLockedScreen = didUnlockMainScreenThisTurn,
              autoUnlockEnabled = Store.autoUnlockEnabled(ctx),
            )
          if (relockAfterTurn && hadCommandOrToolThisTurn) {
            val relockDelay = (remainingAudioMs + 700L).coerceIn(900L, 4500L)
            main.postDelayed(
              {
                if (!stopped && didUnlockMainScreenThisTurn) {
                  val lockedOk = LockVaultManager.relockScreen(ctx, RiyaAccessibilityService.instance)
                  if (lockedOk) {
                    RiyaState.addLog("LXR--AI: মেইন স্ক্রিন লক ছিল — কাজ শেষে আবার স্ক্রিন লক করা হয়েছে ✓")
                    if (!ready && !RiyaState.micMuted.value) {
                      RiyaVoiceManager.speakUrgent(
                        ctx,
                        "বস, তোমার ফোনের মেইন স্ক্রিন আগে লক অবস্থায় ছিল, তাই কাজ শেষ করে আবার লক করে দিয়েছি।",
                      )
                    }
                  }
                }
              },
              relockDelay,
            )
          }

          if (LxrFloatingOverlayManager.isShowing || LxrFloatingOverlayManager.orbBadgeState.value.visible) {
            val hideDelay =
              if (summonedOrbToolOnly) 4000L
              else (remainingAudioMs + 950L).coerceIn(850L, 4600L)
            LxrFloatingOverlayManager.completeTaskAndScheduleHide(
              ctx,
              hideDelayMs = hideDelay,
              keepShowingForWake = false,
            )
          }

          val shouldReturnHomeNow = pendingReturnToLxrHome && !LxrReturnToHomeGuard.wantsToStayInExternalApp(u)
          pendingReturnToLxrHome = false
          if (shouldReturnHomeNow && !stopped) {
            val returnDelayMs = (remainingAudioMs + 350L).coerceIn(320L, 4200L)
            main.postDelayed(
              {
                if (!stopped && !isExecutingTool) {
                  bringRiyaBack()
                }
              },
              returnDelayMs,
            )
          }

          waitingServerReply = false
          RiyaState.waitingForReply.value = false
          hadCommandOrToolThisTurn = false
          summonedOrbToolOnly = false
          turnUnlockedMainScreenByLxr = false
          synchronized(toolGuardLock) {
            lastToolCallSignature = ""
            consecutiveSameToolCount = 0
          }
          uText.setLength(0)
          pText.setLength(0)
          if (!isExecutingTool && RiyaState.activeWorkLabel.value != null) {
            RiyaState.activeWorkLabel.value = null
            LxrFloatingOverlayManager.updateActiveWorkBanner(ctx, null)
          }
          val restoreStatusText = if (RiyaState.micMuted.value) "মাইক মিউট (Mute)" else activeListeningStatusText()
          if (RiyaState.micMuted.value) {
            pauseTrackForMuteLocked()
            RiyaVoiceManager.stopSpeaking()
            RiyaState.status.value = "মাইক মিউট (Mute)"
          } else {
            val restoreEpoch = audioPlaybackEpoch.get()
            val statusRestoreDelay = if (remainingAudioMs > 180L) (remainingAudioMs + 150L).coerceIn(180L, 5000L) else 0L
            if (statusRestoreDelay == 0L) {
              RiyaState.status.value = restoreStatusText
            } else {
              main.postDelayed(
                {
                  if (!stopped && ready && !activeTurnHasStartedOutput && audioPlaybackEpoch.get() == restoreEpoch) {
                    RiyaState.status.value = if (RiyaState.micMuted.value) "মাইক মিউট (Mute)" else activeListeningStatusText()
                  }
                },
                statusRestoreDelay,
              )
            }
            main.postDelayed({ flushPendingAsyncCompletionNotices() }, 300L)
          }
        }
      }
      j.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { fc ->
        if (!LxrVoiceListeningController.shouldExecuteToolCall(RiyaState.micMuted.value, stopped)) {
          interruptSpeakerForBoss()
          RiyaVoiceManager.stopSpeaking()
          if (!stopped && RiyaState.micMuted.value) {
            RiyaState.status.value = LxrVoiceListeningController.MUTED_STATUS_BN
          }
          return@let
        }
        hadCommandOrToolThisTurn = true
        waitingServerReply = false
        suppressStaleUntilMs = 0L
        summonedOrbToolOnly =
          fc.length() == 1 && fc.getJSONObject(0).optString("name") == "show_wake_orb"
        LxrFloatingOverlayManager.cancelPendingHide()
        toolExec.execute {
          try {
            if (!LxrVoiceListeningController.shouldExecuteToolCall(RiyaState.micMuted.value, stopped)) {
              return@execute
            }
            isExecutingTool = true
            activeWorkStartedAtMs = System.currentTimeMillis()
            val count = fc.length()
            val results = arrayOfNulls<JSONObject>(count)
            val callNames = (0 until count).map { idx -> fc.getJSONObject(idx).optString("name") }
            val currentUtteranceForReturn = uText.toString().ifBlank { lastExplicitBossUtterance }
            pendingReturnToLxrHome =
              LxrReturnToHomeGuard.updatePendingOnToolBatch(
                currentPending = pendingReturnToLxrHome,
                userUtterance = currentUtteranceForReturn,
                executedTools = callNames,
              )
            val useParallel = LxrParallelToolPlanner.canRunBatchInParallel(callNames)
            if (useParallel) {
              val firstCall = fc.getJSONObject(0)
              val firstName = firstCall.optString("name")
              val firstArgs = firstCall.optJSONObject("args") ?: JSONObject()
              val firstBanner = LxrToolWorkDescriber.describeBn(firstName, firstArgs)
              RiyaState.activeWorkLabel.value = firstBanner
              LxrFloatingOverlayManager.showForTask(
                ctx,
                firstBanner,
                isReadingScreen = callNames.any { LxrToolWorkDescriber.isScreenReadingTool(it) },
              )
              val latch = CountDownLatch(count)
              for (i in 0 until count) {
                val c = fc.getJSONObject(i)
                val callId = c.optString("id")
                val nm = c.optString("name")
                val argsObj = c.optJSONObject("args") ?: JSONObject()
                parallelToolExec.execute {
                  try {
                    val r =
                      try {
                        runToolWithLoopGuard(nm, argsObj)
                      } catch (e: Throwable) {
                        "টুল ত্রুটি: ${e.message ?: "unknown error"}"
                      }
                    results[i] =
                      JSONObject()
                        .put("id", callId)
                        .put("name", nm)
                        .put("response", JSONObject().put("result", r))
                  } finally {
                    latch.countDown()
                  }
                }
              }
              latch.await(45, TimeUnit.SECONDS)
            } else {
              for (i in 0 until count) {
                val c = fc.getJSONObject(i)
                val callId = c.optString("id")
                val nm = c.optString("name")
                val argsObj = c.optJSONObject("args") ?: JSONObject()
                val workBanner = LxrToolWorkDescriber.describeBn(nm, argsObj)
                val isReadingScreen = LxrToolWorkDescriber.isScreenReadingTool(nm)
                RiyaState.activeWorkLabel.value = workBanner
                LxrFloatingOverlayManager.showForTask(ctx, workBanner, isReadingScreen = isReadingScreen)
                val r =
                  try {
                    runToolWithLoopGuard(nm, argsObj)
                  } catch (e: Throwable) {
                    "টুল ত্রুটি: ${e.message ?: "unknown error"}"
                  }
                results[i] =
                  JSONObject()
                    .put("id", callId)
                    .put("name", nm)
                    .put("response", JSONObject().put("result", r))
              }
            }
            if (!LxrVoiceListeningController.shouldExecuteToolCall(RiyaState.micMuted.value, stopped)) {
              return@execute
            }
            // Enforce Smart Lock rule: when LxR unlocked Boss's locked main screen for this task,
            // RE-LOCK BEFORE transmitting final toolResponse so Boss receives the report with screen already locked!
            if (
              turnUnlockedMainScreenByLxr &&
                Store.autoUnlockEnabled(ctx) &&
                !callNames.contains("unlock_phone") &&
                !callNames.contains("lock_phone")
            ) {
              val lockedBeforeReport = LockVaultManager.relockScreen(ctx, RiyaAccessibilityService.instance)
              if (lockedBeforeReport) {
                turnUnlockedMainScreenByLxr = false
                RiyaState.addLog("LXR--AI: কাজ সম্পন্ন — তথ্য জানানোর আগেই মেইন স্ক্রিন রিলক করা হয়েছে ✓")
              }
            }
            val out = JSONArray()
            for (i in 0 until count) {
              val item = results[i] ?: continue
              out.put(item)
            }
            ws?.send(
              JSONObject().put("toolResponse", JSONObject().put("functionResponses", out)).toString()
            )
            lastServerActivityMs = System.currentTimeMillis()
          } catch (_: Throwable) {
          } finally {
            isExecutingTool = false
            activeWorkStartedAtMs = 0L
            RiyaState.activeWorkLabel.value = null
            LxrFloatingOverlayManager.setScreenReading(ctx, false, taskLabelOverride = null)
            if (!stopped && !summonedOrbToolOnly) {
              LxrFloatingOverlayManager.scheduleIdleFailsafeHide(
                ctx,
                delayMs = LxrTimingConfig.FLOATING_ORB_IDLE_MAX_MS,
              )
            }
            if (!stopped && ready && !activeTurnHasStartedOutput) {
              RiyaState.status.value = if (RiyaState.micMuted.value) "মাইক মিউট (Mute)" else activeListeningStatusText()
            }
          }
        }
      }
    } catch (_: Exception) {}
  }

  private val actionTools =
    setOf(
      "open_app",
      "close_app",
      "find_and_open_item",
      "click_text",
      "type_text",
      "global_action",
      "scroll",
      "play_youtube",
      "call_contact",
      "control_wifi",
      "control_bluetooth",
      "control_device_setting",
      "fill_form_fields",
      "facebook_action",
      "instagram_action",
      "open_navigation_directions",
      "share_or_post_media",
    )
  private val needsFind = setOf("find_and_open_item", "click_text")

  private fun screenSnapshot(): String {
    if (!Keep.accessibilityOn(ctx)) {
      return "Accessibility সার্ভিস বন্ধ আছে বস — লাইভ স্ক্রিন পড়া সম্ভব নয়।"
    }
    val acc = RiyaAccessibilityService.instance
      ?: return "Accessibility সার্ভিস সংযুক্ত নয় বস — লাইভ স্ক্রিন পড়া সম্ভব নয়।"
    LxrFloatingOverlayManager.setScreenReading(ctx, true)
    val s = acc.readScreen()
    val existingSummary = RiyaAccessibilityService.currentScreenSummary
    if (!existingSummary.contains("[ব্রাউজার তথ্য]")) {
      val openChat = MessageAgent.extractOpenChatName(acc)?.let { " | খোলা চ্যাট: $it" }.orEmpty()
      RiyaAccessibilityService.currentScreenSummary =
        "বর্তমান অ্যাপ: ${RiyaAccessibilityService.currentApp}$openChat | স্ক্রিন দৃশ্য: " +
          s.replace('\n', ',').take(300)
    }
    return s.take(2500)
  }

  private fun waitForPostActionScreenSettle(
    acc: RiyaAccessibilityService?,
    beforeText: String,
    maxWaitMs: Long,
  ) {
    if (acc == null || maxWaitMs <= 0L) return
    val deadline = System.currentTimeMillis() + maxWaitMs
    while (System.currentTimeMillis() < deadline) {
      val step = minOf(80L, (deadline - System.currentTimeMillis()).coerceAtLeast(1L))
      Thread.sleep(step)
      val snapNow = acc.readScreen()
      if (snapNow.isNotBlank() && snapNow != beforeText) {
        return
      }
    }
  }

  private fun normalizeToolSignature(name: String, argsObj: JSONObject): String {
    val sortedKeys = argsObj.keys().asSequence().toList().sorted()
    val normArgs = sortedKeys.joinToString("&") { k -> "$k=${argsObj.opt(k)?.toString()?.trim().orEmpty()}" }
    return "$name|$normArgs"
  }

  private fun runToolWithLoopGuard(nm: String, argsObj: JSONObject): String {
    val sig = normalizeToolSignature(nm, argsObj)
    val blocked =
      synchronized(toolGuardLock) {
        if (sig == lastToolCallSignature) {
          consecutiveSameToolCount++
        } else {
          lastToolCallSignature = sig
          consecutiveSameToolCount = 1
        }
        consecutiveSameToolCount >= 3
      }
    if (blocked) {
      return "একই কাজ ($nm) পরপর ৩ বারের বেশি চালানো বন্ধ করা হয়েছে — বিকল্প পথ নিন বা বসের স্পষ্ট নির্দেশ দিন।"
    }
    return runTool(nm, argsObj)
  }

  private fun runTool(name: String, a: JSONObject): String {
    val requiresUiForGpsUnlock =
      name == "get_live_location" &&
        a.optBoolean("allow_enable_gps", false) &&
        !LxrDeviceAndHardwareEngine.isLocationEnabledNow(ctx)
    if (!requiresUiForGpsUnlock && LxrParallelToolPlanner.isParallelSafeTool(name)) {
      return LxrBackgroundTaskManager.recordAndVerifyToolExecution(
        ctx = ctx,
        toolName = name,
        args = a,
        executionMode = "BACKGROUND",
      ) {
        runToolRaw(name, a)
      }
    }
    return synchronized(uiToolLock) {
      runToolUiSynchronized(name, a)
    }
  }

  private fun runToolUiSynchronized(name: String, a: JSONObject): String {
    var acc = RiyaAccessibilityService.instance
    val explicitUnlock = a.optBoolean("explicit", false)
    val skipAutoUnlockForGlobalNav =
      name == "global_action" &&
        a.optString("action").trim().lowercase() in setOf("lock", "home", "back", "recents", "notifications")
    val livePm = ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
    val liveKm = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
    val liveKeyguardLocked =
      (livePm?.isInteractive == false) ||
        (liveKm?.isKeyguardLocked == true) ||
        (if (Build.VERSION.SDK_INT >= 22) liveKm?.isDeviceLocked == true else false)
    val skipAutoUnlockForHomeExit =
      !liveKeyguardLocked &&
        LockVaultManager.isInHomeOrAppExitTransition() &&
        !(name == "unlock_phone" && explicitUnlock)
    val genuinelyLocked =
      if (skipAutoUnlockForGlobalNav || skipAutoUnlockForHomeExit) false
      else LockVaultManager.isMainScreenGenuinelyLockedBeforeTask(ctx, acc)
    val shouldAutoUnlock =
      UnlockPolicyGuard.shouldAttemptAutoUnlockBeforeTool(
        toolName = name,
        genuinelyLocked = genuinelyLocked,
        explicitUnlockArg = explicitUnlock,
      )
    if (shouldAutoUnlock) {
      val unlockRes = LockVaultManager.unlockDeviceIfLocked(ctx, acc)
      if (unlockRes.status == UnlockStatus.UNLOCKED_SUCCESSFULLY) {
        turnUnlockedMainScreenByLxr = true
        // Wait briefly for keyguard dismissal and refresh screen tree so tools read live UI immediately
        val settleDeadline = System.currentTimeMillis() + 550L
        while (System.currentTimeMillis() < settleDeadline) {
          acc = RiyaAccessibilityService.instance
          if (LockVaultManager.isScreenUnlockedNow(ctx, acc)) break
          Thread.sleep(90L)
        }
        acc?.readEntireScreenTree(includeAllWindows = true)
      } else if (unlockRes.status != UnlockStatus.ALREADY_UNLOCKED) {
        return unlockRes.messageBn
      }
    }

    // Autonomous App Lock detection BEFORE running physical messaging/app tools when already unlocked
    if (
      acc != null &&
        name in setOf("open_app", "send_message", "inspect_contact_chat", "unlock_locked_app", "play_youtube") &&
        LockVaultManager.isAppLockScreenShowing(acc)
    ) {
      LockVaultManager.unlockAppLockIfPresent(ctx, acc)
      Thread.sleep(160L)
    }

    val accReady = acc != null && Keep.accessibilityOn(ctx)
    val watch =
      LxrScreenReadGuard.shouldForceScreenRead(
        toolName = name,
        screenWatchEnabled = Store.screenWatch(ctx),
        accessibilityAvailable = accReady,
      )
    if (!watch || name !in actionTools) {
      val r =
        LxrBackgroundTaskManager.recordAndVerifyToolExecution(
          ctx = ctx,
          toolName = name,
          args = a,
          executionMode = if (acc != null) "FOREGROUND" else "BACKGROUND",
        ) { runToolRaw(name, a) }
      if (
        acc != null &&
          (name == "open_app" || name == "send_message" || name == "inspect_contact_chat") &&
          LockVaultManager.isAppLockScreenShowing(acc)
      ) {
        LockVaultManager.unlockAppLockIfPresent(ctx, acc)
        Thread.sleep(180L)
      }
      if (!accReady && name in LxrScreenReadGuard.MANDATORY_SCREEN_READ_TOOLS && name !in setOf("open_app", "play_youtube")) {
        return "$r\n${LxrScreenReadGuard.missingAccessibilityWarningBn(name)}"
      }
      return if (watch && name == "current_screen") r + "\n[স্ক্রিন এখন]:\n" + screenSnapshot() else r
    }
    RiyaState.status.value = "স্ক্রিন দেখছি বস…"
    val before = screenSnapshot()
    if (name in needsFind) {
      val target = a.optString(if (name == "click_text") "text" else "name")
      try {
        acc?.scrollUntilFound(target)
      } catch (_: Exception) {}
    }
    val r =
      LxrBackgroundTaskManager.recordAndVerifyToolExecution(
        ctx = ctx,
        toolName = name,
        args = a,
        executionMode = "FOREGROUND",
      ) { runToolRaw(name, a) }
    val postWaitMax =
      when (name) {
        "open_app" -> LxrTimingConfig.TOOL_POST_OPEN_APP_WAIT_MS
        "play_youtube" -> LxrTimingConfig.TOOL_POST_PLAY_YOUTUBE_WAIT_MS
        else -> LxrTimingConfig.TOOL_POST_OTHER_WAIT_MS
      }
    waitForPostActionScreenSettle(acc, before, postWaitMax)
    if (
      (name == "open_app" || name == "send_message" || name == "inspect_contact_chat" || name == "play_youtube") &&
        LockVaultManager.isAppLockScreenShowing(acc)
    ) {
      LockVaultManager.unlockAppLockIfPresent(ctx, acc)
      Thread.sleep(160L)
    }
    var after = screenSnapshot()
    if (name in needsFind && (r.contains("খুঁজে পাওয়া যায়নি") || r.contains("সার্চ বাটন চাপতে পারিনি"))) {
      val r2 =
        LxrBackgroundTaskManager.recordAndVerifyToolExecution(
          ctx = ctx,
          toolName = name,
          args = a,
          executionMode = "FOREGROUND",
        ) { runToolRaw(name, a) }
      waitForPostActionScreenSettle(acc, after, LxrTimingConfig.TOOL_RETRY_GAP_MS)
      after = screenSnapshot()
      return "$r2\n[আগের স্ক্রিন]:\n${before.take(800)}\n[এখনকার স্ক্রিন]:\n$after"
    }
    return "$r\n[এখনকার স্ক্রিন]:\n$after"
  }

  private fun runToolRaw(name: String, a: JSONObject): String =
    try {
      val acc = if (Keep.accessibilityOn(ctx)) RiyaAccessibilityService.instance else null
      val noAcc = "Accessibility সার্ভিস বন্ধ আছে বস! দয়া করে LXR--AI Accessibility চালু করে দিন।"
      when (name) {
        "open_app" -> openApp(a.optString("app_name"))
        "close_app" -> closeApp(a.optString("app_name"))
        "send_message" -> messageSend(a)
        "inspect_contact_chat" -> {
          if (acc == null) noAcc
          else MessageAgent.inspectContactChat(ctx, acc, a.optString("app_name"), a.optString("contact_name"))
        }
        "unlock_phone" -> {
          val explicit = a.optBoolean("explicit", false)
          val genuinelyLocked = LockVaultManager.isMainScreenGenuinelyLockedBeforeTask(ctx, acc)
          val appLocked = LockVaultManager.isAppLockScreenShowing(acc)
          when {
            turnUnlockedMainScreenByLxr && !appLocked -> {
              turnUnlockedMainScreenByLxr = false
              "ফোনের স্ক্রিন আনলক সম্পন্ন হয়েছে।"
            }
            !genuinelyLocked && !appLocked -> {
              if (!turnUnlockedMainScreenByLxr) turnUnlockedMainScreenByLxr = false
              "ফোনের স্ক্রিন আগে থেকেই খোলা আছে (অযথা আনলক করার দরকার নেই)।"
            }
            !explicit ->
              "বসের স্পষ্ট 'আনলক করো' নির্দেশ না থাকায় স্বয়ংক্রিয় আনলক করা হয়নি।"
            else -> {
              turnUnlockedMainScreenByLxr = false
              val devRes = LockVaultManager.unlockDeviceIfLocked(ctx, acc)
              if (
                (devRes.status == UnlockStatus.ALREADY_UNLOCKED ||
                  devRes.status == UnlockStatus.UNLOCKED_SUCCESSFULLY) &&
                  LockVaultManager.isAppLockScreenShowing(acc)
              ) {
                val appRes = LockVaultManager.unlockAppLockWithResult(ctx, acc)
                "${devRes.messageBn} এবং ${appRes.messageBn}"
              } else {
                devRes.messageBn
              }
            }
          }
        }
        "lock_phone" -> {
          if (LockVaultManager.relockScreen(ctx, acc)) {
            turnUnlockedMainScreenByLxr = false
            "হয়েছে, বস! কাজ শেষ — ফোনের মেইন স্ক্রিন লক করে দিয়েছি।"
          } else {
            "স্ক্রিন লক করা যায়নি বস, Device Admin বা Accessibility পারমিশন যাচাই করো।"
          }
        }
        "unlock_locked_app" -> LockVaultManager.unlockAppLockWithResult(ctx, acc).messageBn
        "show_wake_orb" -> {
          lastWakeOrMicPopupMs = System.currentTimeMillis()
          val shown = LxrFloatingOverlayManager.showForWakeOrMic(ctx)
          if (shown) {
            LxrFloatingOverlayManager.ORB_WAKE_GREETING_BN
          } else if (!Store.floatingOrbEnabled(ctx)) {
            "LxR ভাসমান অরব সেটিংস থেকে বন্ধ করা আছে বস। ${LxrFloatingOverlayManager.ORB_WAKE_GREETING_BN}"
          } else {
            "অন্য অ্যাপের ওপর LxR অরব দেখাতে 'Display over other apps' অনুমতি চালু করো বস। ${LxrFloatingOverlayManager.ORB_WAKE_GREETING_BN}"
          }
        }
        "get_capabilities_a_to_z" ->
          if (a.optBoolean("speakable", false)) {
            LxrCapabilityInspector.buildSpeakableCapabilitySummaryBn(ctx)
          } else {
            LxrCapabilityInspector.buildLiveCapabilityReportBn(ctx)
          }
        "run_background_task" -> {
          val cmd = a.optString("command").ifBlank { "system_audit" }
          val target = a.optString("target_app").ifBlank { "LXR--AI" }
          val q = a.optString("query")
          val rec =
            LxrBackgroundTaskManager.enqueueBackgroundTask(
              ctx = ctx,
              command = cmd,
              targetApp = target,
              operation = "এককালীন টাস্ক: $cmd",
              scheduleOsJob = false,
            ) {
              val output =
                when (cmd.lowercase()) {
                  "deep_research" ->
                    if (q.isNotBlank()) LxrResearchEngine.research(ctx, q, "auto").summaryBn
                    else "রিসার্চের জন্য কোনো বিষয় দেওয়া হয়নি।"
                  "universal_app_check" -> {
                    val plan = LxrUniversalAppController.planAction(ctx, q.ifBlank { target }, cmd)
                    "অ্যাপ: ${plan.resolvedAppLabel} | ইনস্টল: ${if (plan.isInstalled) "হ্যাঁ (${plan.resolvedPackage})" else "না"} | পথ: ${plan.recommendedMethod}" +
                      (plan.restrictionWarningBn?.let { " | নোট: $it" } ?: "")
                  }
                  "system_audit" -> {
                    val audit =
                      com.example.skills.LxrSystemAndAgentAuditEngine.runFullSystemAudit(
                        ctx = ctx,
                        activeProject = AppBuilderRuntimeBridge.snapshot.value.activeProject,
                        securityAuditApproved = false,
                      )
                    audit.summaryText
                  }
                  else -> LxrCapabilityInspector.buildLiveCapabilityReportBn(ctx)
                }
              output to emptyList()
            }
          "হয়েছে, বস! টাস্ক '${rec.command}' এককালীনভাবে সম্পন্ন হচ্ছে (ID: ${rec.taskId}, অবস্থা: ${rec.status.labelBn})।"
        }
        "prepare_app_requirements" -> {
          val idea = a.optString("idea").ifBlank { "Custom Android App" }
          val appName = a.optString("preferred_name").ifBlank { "কাস্টম নাম" }
          val theme = a.optString("theme").ifBlank { "Dark / Light / Cyber" }
          val features = a.optString("features").ifBlank { "হোম স্ক্রিন, ডেটা স্টোরেজ ও প্রধান ফিচার" }
          "নতুন অ্যাপ '$idea' বানানোর আগে বসের কাছে সংক্ষেপে এই ৩টি বিষয় নিশ্চিত করো:\n" +
            "১) অ্যাপের নাম: '$appName' নাকি অন্য কোনো নাম দেবো?\n" +
            "২) কালার থিম ও ডিজাইন: Dark Neon, Cyber Blue নাকি Light Elegant?\n" +
            "৩) মূল ফিচার: $features — এর সাথে আর কিছু যোগ করতে হবে কি?\n" +
            "বস 'হ্যাঁ / ঠিক আছে' বললেই `build_android_app` দিয়ে কোড তৈরি ও Termux APK বিল্ড শুরু করো।"
        }
        "build_android_app" ->
          AppBuilderRuntimeBridge.startVoiceAppBuild(
            context = ctx,
            prompt = a.optString("prompt").ifBlank { "Smart Android App" },
            requestedName = a.optString("app_name").ifBlank { null },
            requestedCategory = a.optString("category").ifBlank { null },
            shouldAutoBuildTermux = a.optBoolean("auto_build_termux", true),
          )
        "check_termux_build_status" -> AppBuilderRuntimeBridge.readLiveStatusSummaryForAi(ctx)
        "run_termux_command" -> {
          val rawCmd = a.optString("command").trim()
          val lowCmd = rawCmd.lowercase()
          val forceExternalTermux =
            lowCmd.startsWith("termux:") ||
              lowCmd.startsWith("external:") ||
              lowCmd.startsWith("pkg install") ||
              lowCmd.startsWith("pkg update") ||
              rawCmd.contains("lxr_termux_build.sh")
          if (forceExternalTermux) {
            val extCmd =
              if (lowCmd.startsWith("termux:") || lowCmd.startsWith("external:")) rawCmd.substringAfter(':').trim()
              else rawCmd
            "[OPTIONAL EXTERNAL TERMUX] " +
              (acc?.executeTermuxCommandViaUi(ctx, extCmd)
                ?: com.example.builder.TermuxBuildBridge.dispatchCommandToTermux(
                  context = ctx,
                  commandLine = extCmd,
                  requestId = "lxr_termux_terminal",
                ).getOrElse { noAcc })
          } else {
            val exec = com.example.builder.LxrInternalRuntimeExecutor.execute(ctx, rawCmd)
            buildString {
              appendLine(exec.toTelemetryHeader())
              if (exec.stdout.isNotBlank()) appendLine(exec.stdout.take(1500))
              if (exec.stderr.isNotBlank()) appendLine("STDERR: ${exec.stderr.take(800)}")
            }.trim()
          }
        }
        "find_and_open_item" -> {
          val rawItemName = a.optString("name")
          if (lastTurnWasSyntheticPrompt) {
            "[ব্লকড — বসের কমান্ড নেই]: স্বয়ংক্রিয়/সিস্টেম টার্নে '$rawItemName' খোলা বা ট্যাপ করা বন্ধ করা হয়েছে।"
          } else if (acc == null) {
            noAcc
          } else {
            var res = acc.clickText(rawItemName)
            if (!res.contains("ট্যাপ") && !res.contains("সম্পন্ন") && !res.contains("হয়েছে")) {
              val fallbacks = LxrAppDiscoveryEngine.buildBilingualSearchQueries(rawItemName)
              for (fb in fallbacks) {
                if (fb.equals(rawItemName, ignoreCase = true)) continue
                val tryRes = acc.clickText(fb)
                if (tryRes.contains("ট্যাপ") || tryRes.contains("সম্পন্ন") || tryRes.contains("হয়েছে")) {
                  res = tryRes
                  break
                }
              }
            }
            res
          }
        }
        "current_screen" -> {
          LxrFloatingOverlayManager.setScreenReading(ctx, true)
          val liveSnap = LxrCompanionAgent.sampleNow(ctx)
          if (RiyaState.visionCameraActive.value) {
            val camLabel = if (RiyaState.useFrontCamera.value) "ফ্রন্ট" else "ব্যাক"
            val snap = LxrCameraVisionEngine.latestSnapshot()
            val check = LxrCameraVisionGuard.evaluateFrameUsability(snap)
            "লাইভ $camLabel ক্যামেরা চালু (${check.statusReasonBn})। ${liveSnap.toCompactContextBn()}"
          } else {
            liveSnap.toCompactContextBn()
          }
        }
        "read_screen" -> {
          val wantCamera = a.optString("source").equals("camera", ignoreCase = true)
          if (wantCamera) {
            inspectCameraVision(requestedLens = "current", userQuestion = a.optString("question"))
          } else {
            LxrFloatingOverlayManager.setScreenReading(ctx, true)
            if (!Keep.accessibilityOn(ctx) || acc == null) {
              noAcc
            } else {
              acc.readScreen()
            }
          }
        }
        "analyze_screen_buttons" -> {
          LxrFloatingOverlayManager.setScreenReading(ctx, true)
          if (!Keep.accessibilityOn(ctx) || acc == null) noAcc else acc.formatButtonAnalysisReport()
        }
        "click_text" -> acc?.clickText(a.optString("text")) ?: noAcc
        "type_text" ->
          acc?.typeText(
            t = a.optString("text"),
            target = a.optString("target", "auto").ifBlank { "auto" },
          ) ?: noAcc
        "global_action" -> acc?.global(a.optString("action")) ?: noAcc
        "scroll" -> acc?.scroll(a.optString("direction")) ?: noAcc
        "call_contact" -> callContact(a.optString("name"), a.optBoolean("confirmed", false))
        "search_contact" -> searchContact(a.optString("name"))
        "play_youtube" -> playYoutube(a.optString("query"))
        "media_control" -> mediaControl(a.optString("action"))
        "toggle_flashlight" -> setFlashlight(a.optBoolean("enabled"))
        "control_wifi" -> toggleWifi(a.optBoolean("enabled"))
        "control_bluetooth" -> toggleBluetooth(a.optBoolean("enabled"))
        "get_battery_level" -> getBatteryLevel()
        "set_sound_mode" -> setSoundMode(a.optString("mode"))
        "check_notifications" -> checkNotificationBar()
        "reply_to_incoming_message" ->
          replyToIncomingMessage(
            approve = a.optBoolean("approve", true),
            customReply = a.optString("reply_text").ifBlank { null },
          )
        "current_time" -> nowText()
        "web_search" -> webSearch(a.optString("query"))
        "deep_research" -> {
          val report =
            LxrResearchEngine.research(
              context = ctx,
              query = a.optString("query"),
              preferredEngine = a.optString("engine", "auto").ifBlank { "auto" },
            )
          "${report.summaryBn}\n[ইঞ্জিন স্ট্যাটাস]: ${report.engineStatuses.joinToString(", ")}"
        }
        "get_today_news_and_trending" -> {
          val report = LxrResearchEngine.fetchTodayTechAndBangladeshTrending(ctx)
          "${report.summaryBn}\n[ফিড স্ট্যাটাস]: ${report.engineStatuses.joinToString(", ")}"
        }
        "search_memory" -> Store.searchMemory(ctx, a.optString("query"), maxDays = Store.RETENTION_DAYS)
        "delete_memory_entry" -> {
          val q = a.optString("query").trim()
          val (removed, _) = Store.deleteMemoryEntries(ctx, q)
          if (removed > 0) {
            "হয়েছে, বস! '$q' সম্পর্কিত $removed টি স্মৃতি এন্ট্রি মেমোরি থেকে চিরতরে মুছে ফেলেছি।"
          } else {
            "বস, '$q' সম্পর্কিত কোনো পুরনো সংরক্ষিত স্মৃতি মেমোরিতে পাওয়া যায়নি (তবে ভবিষ্যতেও মনে রাখবো না)।"
          }
        }
        "remember" -> {
          Store.remember(ctx, "FACT: " + a.optString("fact"))
          "হয়েছে, বস! কথাটা মেমোরিতে সেভ করে রেখেছি।"
        }
        "control_device_setting" -> {
          val setting = a.optString("setting_name")
          val sLow = setting.trim().lowercase()
          when {
            sLow == "wifi" -> toggleWifi(a.optBoolean("enabled", true))
            sLow == "bluetooth" -> toggleBluetooth(a.optBoolean("enabled", true))
            sLow == "flashlight" -> setFlashlight(a.optBoolean("enabled", true))
            else ->
              LxrDeviceAndHardwareEngine.controlDeviceSetting(
                ctx = ctx,
                acc = acc,
                settingName = setting,
                enabled = if (a.has("enabled")) a.optBoolean("enabled") else null,
                valueInt = if (a.has("value_percent")) a.optInt("value_percent") else null,
              )
          }
        }
        "get_device_hardware_info" -> LxrDeviceAndHardwareEngine.getHardwareAndSystemDiagnostics(ctx)
        "get_live_location" ->
          LxrDeviceAndHardwareEngine.getLiveLocationReport(
            ctx = ctx,
            allowAutoEnableGps = a.optBoolean("allow_enable_gps", false),
          )
        "open_navigation_directions" ->
          LxrDeviceAndHardwareEngine.openNavigationDirections(
            ctx = ctx,
            destination = a.optString("destination"),
            travelMode = a.optString("travel_mode", "driving"),
          )
        "get_contacts_summary" -> LxrDeviceAndHardwareEngine.getContactsSummary(ctx)
        "get_call_log_summary" ->
          LxrDeviceAndHardwareEngine.getCallLogSummary(
            ctx = ctx,
            filterType = a.optString("filter_type", "all"),
            limit = a.optInt("limit", 10).coerceIn(1, 25),
            todayOnly = a.optBoolean("today_only", true),
          )
        "inspect_form_fields" -> {
          if (acc == null) noAcc
          else LxrSocialAndBrowserAgent.collectFormFields(acc).second
        }
        "fill_form_fields" -> {
          if (acc == null) noAcc
          else LxrSocialAndBrowserAgent.fillFormFields(acc, parseFieldPairs(a.optString("fields_json")))
        }
        "facebook_action" ->
          LxrSocialAndBrowserAgent.performFacebookAction(
            ctx = ctx,
            acc = acc,
            action = a.optString("action"),
            text = a.optString("text"),
            query = a.optString("query"),
            confirmed = a.optBoolean("confirmed", false),
            useSharedMedia = a.optBoolean("use_shared_media", false),
            mediaSelector = a.optString("media_selector"),
          )
        "instagram_action" ->
          LxrSocialAndBrowserAgent.performInstagramAction(
            ctx = ctx,
            acc = acc,
            action = a.optString("action"),
            text = a.optString("text"),
            query = a.optString("query"),
            confirmed = a.optBoolean("confirmed", false),
            useSharedMedia = a.optBoolean("use_shared_media", false),
            mediaSelector = a.optString("media_selector"),
            thirdClickConfirmed = a.optBoolean("third_click_confirmed", false),
          )
        "diagnose_and_fix_self" -> {
          val mode = a.optString("mode", "diagnose").trim().lowercase()
          val issueKey = a.optString("issue_key").trim()
          if (mode == "fix" && issueKey.isNotBlank()) {
            LxrDeviceAndHardwareEngine.repairIssueWithBossPermission(ctx, issueKey)
          } else {
            LxrDeviceAndHardwareEngine.diagnoseSelfHealth(ctx).summaryBn
          }
        }
        "critical_task_solve" -> {
          val taskPrompt = a.optString("task_prompt").trim()
          val includeScreen = a.optBoolean("include_screen", true)
          val scr = if (includeScreen) screenSnapshot() else ""
          LxrDeviceAndHardwareEngine.solveCriticalTaskWithExtraModel(ctx, taskPrompt, scr)
        }
        "run_autonomous_task" -> {
          val taskPrompt = a.optString("task_prompt").trim()
          val includeScreen = a.optBoolean("include_screen", true)
          val scr = if (includeScreen) screenSnapshot() else ""
          LxrCriticalNetworkEngine.executeWithCriticalNetwork(
            ctx = ctx,
            prompt = taskPrompt,
            screenContext = scr,
          ).summaryBn
        }
        "describe_specialist_agents" -> LxrSpecialistRegistry.describeAll15AgentsBn()
        "inspect_termux_frameworks" -> LxrTermuxFrameworkAdapters.formatAllStatusesBn(ctx)
        "run_termux_framework" -> {
          val fwId = a.optString("framework_id").trim()
          val args = a.optString("command_args").trim()
          LxrTermuxFrameworkAdapters.executeViaTermux(ctx, fwId, args).messageBn
        }
        "inspect_camera_vision" ->
          inspectCameraVision(
            requestedLens = a.optString("lens", "current"),
            userQuestion = a.optString("question"),
          )
        "switch_camera_lens" -> {
          val lens = a.optString("lens", "toggle").trim().lowercase()
          val turnOnArg = if (a.has("turn_on")) a.optBoolean("turn_on", true) else null
          val nextFront =
            when (lens) {
              "front", "selfie", "সামনে" -> true
              "back", "rear", "পিছনে" -> false
              else -> !RiyaState.useFrontCamera.value
            }
          val lensLabel = if (nextFront) "ফ্রন্ট (সামনের)" else "ব্যাক (পিছনের)"
          if (turnOnArg == false) {
            RiyaState.useFrontCamera.value = nextFront
            RiyaState.setVisionCameraActive(false)
            LxrCameraVisionEngine.clearSnapshot()
            RiyaService.syncCameraState(ctx)
            notifyCameraActive(false, isFrontCamera = nextFront)
            "হয়েছে, বস! ক্যামেরা বন্ধ করা হয়েছে।"
          } else if (turnOnArg == true || RiyaState.visionCameraActive.value) {
            if (!LxrCameraVisionEngine.hasCameraPermission(ctx)) {
              "ক্যামেরা পারমিশন (CAMERA) চালু নেই বস! অনুমতি দিলে $lensLabel ক্যামেরা চালু করতে পারবো।"
            } else {
              RiyaState.useFrontCamera.value = nextFront
              RiyaState.setVisionCameraActive(true)
              LxrCameraVisionEngine.clearSnapshot()
              RiyaService.syncCameraState(ctx)
              val snap =
                LxrCameraVisionEngine.captureOrAwaitFreshFrame(
                  ctx = ctx,
                  requestedFrontLens = nextFront,
                  timeoutMs = 1900L,
                )
              val ver = LxrCameraVisionGuard.evaluateFrameUsability(snap)
              val jpeg = snap?.jpegBytes
              if (ver.hasFreshFrame && jpeg != null && jpeg.isNotEmpty()) {
                val prompt = LxrCameraVisionGuard.buildHonestVisionPrompt(snap, userQuestion = null)
                sendCameraInlineSnapshot(jpeg, prompt, triggerReply = false)
                "হয়েছে, বস! $lensLabel ক্যামেরা চালু হয়েছে এবং তাজা ছবি পাওয়া গেছে (${ver.statusReasonBn})। ছবিতে যা স্পষ্ট দেখছো কেবল সেটাই বলো (না দেখলে বানিয়ে বলবে না)।"
              } else {
                val err = LxrCameraVisionEngine.lastErrorMessageBn()?.let { " ($it)" }.orEmpty()
                "বস, $lensLabel ক্যামেরা চালু করা হয়েছে কিন্তু এখনো পরিষ্কার লাইভ ফ্রেম আসেনি$err — তাই না দেখে কিছু অনুমান করবে না।"
              }
            }
          } else {
            RiyaState.useFrontCamera.value = nextFront
            "হয়েছে, বস! ক্যামেরা লেন্স $lensLabel সেট করেছি। চাইলে এখনই ক্যামেরা চালু করে দেখে দিতে পারি।"
          }
        }
        "list_installed_apps" ->
          LxrAppDiscoveryEngine.listInstalledAppsReport(ctx, a.optString("filter"))
        "schedule_exact_reminder" ->
          LxrDeviceAndHardwareEngine.scheduleExactReminder(
            ctx = ctx,
            title = a.optString("title"),
            delaySeconds = a.optLong("delay_seconds", 60L),
            hour = if (a.has("hour") && !a.isNull("hour")) a.optInt("hour", -1).takeIf { it in 0..23 } else null,
            minute = if (a.has("minute") && !a.isNull("minute")) a.optInt("minute", -1).takeIf { it in 0..59 } else null,
            mode = a.optString("mode", "auto").ifBlank { "auto" },
          )
        "dismiss_alarm" ->
          LxrDeviceAndHardwareEngine.dismissOrCancelAlarm(
            ctx = ctx,
            acc = acc,
            titleQuery = a.optString("title"),
            hour = if (a.has("hour") && !a.isNull("hour")) a.optInt("hour", -1).takeIf { it in 0..23 } else null,
            minute = if (a.has("minute") && !a.isNull("minute")) a.optInt("minute", -1).takeIf { it in 0..59 } else null,
            dismissAll = a.optBoolean("dismiss_all", false),
          )
        "list_scheduled_alarms" ->
          LxrDeviceAndHardwareEngine.listScheduledAlarmsReport(ctx)
        "run_osint_investigation" -> {
          val targetStr = a.optString("target").trim()
          if (targetStr.isBlank()) {
            "বস, OSINT তদন্ত শুরু করতে টার্গেটের নাম, প্রতিষ্ঠান, ডোমেইন বা ইউজারনেম দাও।"
          } else {
            val report =
              LxrOsintOrchestrator.runInvestigation(
                context = ctx,
                target = targetStr,
                objective = a.optString("objective"),
                targetTypeHint = a.optString("target_type"),
              )
            buildString {
              appendLine(report.conciseVoiceSummaryBn)
              report.deliverables?.let { del ->
                appendLine("ফোল্ডার: ${del.directoryPath}")
              }
            }.trim()
          }
        }
        "list_osint_reports" -> {
          val list = LxrOsintOrchestrator.refreshSavedInvestigations(ctx)
          if (list.isEmpty()) {
            "বস, Download/LxR/OSINT ফোল্ডারে এখনো কোনো সংরক্ষিত OSINT রিপোর্ট নেই।"
          } else {
            buildString {
              appendLine("বস, সংরক্ষিত OSINT রিপোর্ট (${list.size}টি):")
              list.take(8).forEachIndexed { idx, r ->
                appendLine("${idx + 1}. ${r.displayTitle} [${r.investigationId}] — ${r.finalReportPath}")
              }
            }.trim()
          }
        }
        "verify_owner_identity" -> {
          val claimed = a.optString("claimed_name")
          val secret = a.optString("pin_or_secret").takeIf { it.isNotBlank() }
          val outcome =
            LxrOwnerVerificationEngine.runLiveOwnerVerification(
              ctx = ctx,
              suppliedName = claimed,
              secondaryPin = secret,
              requireFaceCheckNow = true,
            )
          outcome.responseMessageBn
        }
        "reset_owner_verification" -> {
          val secret = a.optString("pin_or_secret")
          val (ok, msg) = LxrOwnerVerificationEngine.resetVerifiedOwnerProfile(ctx, secret)
          msg
        }
        "query_public_api" -> {
          val q = a.optString("query")
          val cat = a.optString("category")
          val res = LxrUniversalApiClient.executeQuery(query = q, preferredCategory = cat)
          buildString {
            appendLine("[${res.status}] ক্যাটাগরি: ${res.selectedCategory.titleEn} (${res.selectedApi?.name ?: "Auto"})")
            appendLine(res.summaryBn)
            if (res.sourceUrls.isNotEmpty()) {
              appendLine("সূত্র: ${res.sourceUrls.take(3).joinToString(" | ")}")
            }
          }.trim()
        }
        "organize_downloads_files" -> {
          val onlyPdf = a.optBoolean("only_pdf", false)
          val dryRun = a.optBoolean("dry_run", false)
          val rep =
            LxrDownloadFileOrganizer.organizeDownloads(
              context = ctx,
              options = DownloadOrganizeOptions(dryRun = dryRun, onlyPdf = onlyPdf),
            )
          rep.summaryBn
        }
        "analyze_youtube_url_seo" -> {
          val t = a.optString("topic")
          val vUrl = a.optString("video_url")
          val aud = a.optString("audience_goal").ifBlank { "সাধারণ দর্শক ও সার্চ ট্রাফিক" }
          val pkg =
            LxrResearchEngine.generateYoutubeSeoPackage(
              context = ctx,
              topic = t,
              audienceGoal = aud,
              sourceVideoUrl = vUrl,
            )
          buildString {
            appendLine("বস, YouTube SEO বিশ্লেষণ সম্পন্ন (Quality Score: ${pkg.seoQualityScore}/100 | ${pkg.providerLabel}):")
            appendLine("শীর্ষ টাইটেল: ${pkg.titles.firstOrNull().orEmpty()}")
            if (pkg.searchIntentBn.isNotBlank()) appendLine(pkg.searchIntentBn)
            appendLine("হ্যাশট্যাগ: ${pkg.hashtags.joinToString(" ")}")
            appendLine("থাম্বনেইল হুক: ${pkg.thumbnailTextIdea}")
          }.trim()
        }
        "search_github_open_source" -> {
          val q = a.optString("query")
          val lang = a.optString("language").ifBlank { "Kotlin" }
          val reposRes = LxrUniversalApiClient.searchGitHubOpenSource(query = q, languageFilter = lang, limit = 5)
          reposRes.fold(
            onSuccess = { repos ->
              if (repos.isEmpty()) "GitHub-এ '$q' নিয়ে কোনো পাবলিক রিপো পাওয়া যায়নি বস।"
              else {
                buildString {
                  appendLine("GitHub থেকে '${q}'-এর সেরা ${repos.size}টি ওপেন-সোর্স রিপো:")
                  repos.forEachIndexed { idx, r ->
                    appendLine("${idx + 1}. ${r.fullName} (★${r.stars}, ${r.licenseName}) — ${r.description.take(80)} | ${r.htmlUrl}")
                  }
                }.trim()
              }
            },
            onFailure = { e -> "GitHub সার্চ ব্যর্থ: ${e.message ?: "নেটওয়ার্ক ত্রুটি"}" },
          )
        }
        "switch_personality_mode" -> {
          val targetMode = com.example.data.LxrPersonalityMode.fromId(a.optString("mode"))
          val requestedWifeSubRaw = a.optString("wife_sub_personality").trim()
          val utteranceWifeSub =
            LxrVoiceModeSwitchGuard.resolveWifeSubPersonalityCommand(uText.toString())
              ?: LxrVoiceModeSwitchGuard.resolveWifeSubPersonalityCommand(lastExplicitBossUtterance)
          val resolvedWifeSub =
            if (requestedWifeSubRaw.isNotBlank()) com.example.data.WifeSubPersonality.fromId(requestedWifeSubRaw)
            else utteranceWifeSub
          val ageMs =
            if (lastExplicitBossUtteranceAtMs > 0L) (System.currentTimeMillis() - lastExplicitBossUtteranceAtMs).coerceAtLeast(0L)
            else Long.MAX_VALUE
          val allowed =
            LxrVoiceModeSwitchGuard.shouldAllowToolModeSwitch(
              targetMode = targetMode,
              currentTurnUtterance = uText.toString(),
              lastBossUtterance = lastExplicitBossUtterance,
              lastBossUtteranceAgeMs = ageMs,
              wasSyntheticPrompt = lastTurnWasSyntheticPrompt,
            ) || (resolvedWifeSub != null && !lastTurnWasSyntheticPrompt && LxrVoiceModeSwitchGuard.hasExplicitSwitchIntent(uText.toString()))
          if (!allowed) {
            "ইউজার এখনো স্পষ্টভাবে মোড সুইচ করতে বলেননি, তাই বর্তমান ব্যক্তিত্ব মোড অপরিবর্তিত রাখা হয়েছে।"
          } else {
            if (targetMode == com.example.data.LxrPersonalityMode.EXTRA_CARING && resolvedWifeSub != null) {
              Store.selectWifeSubPersonalityAndSync(ctx, resolvedWifeSub)
            } else {
              Store.activatePersonalityModeAndSyncExecution(ctx, targetMode)
            }
            main.postDelayed(
              { if (!stopped) reconnectPreservingMemory("ব্যক্তিত্ব পরিবর্তন: ${targetMode.titleEn}") },
              120L,
            )
            "মোড সুইচ সম্পন্ন হচ্ছে — ${targetMode.titleEn} সক্রিয়।"
          }
        }
        "set_sleep_state" -> {
          val sleeping = a.optBoolean("sleeping", true)
          Store.setSleeping(ctx, sleeping)
          if (sleeping) "ঠিক আছে বস, আমি স্লিপ মোডে গেলাম। আবার ডাকলেই জেগে উঠব!"
          else "উঠে গেছি বস! বলো কী সাহায্য করতে পারি?"
        }
        "manage_loan_tracker" -> {
          val act = a.optString("action").lowercase()
          val person = a.optString("person").trim()
          val amt = a.optDouble("amount", 0.0)
          val phone = a.optString("phone").trim()
          val note = a.optString("note").trim()
          when (act) {
            "add_gave" -> {
              val rec = LxrUtilitiesRepository.addLoan(ctx, person, LoanDirection.GAVE, amt, phone = phone, note = note)
              "হিসাব যুক্ত হয়েছে বস: ${rec.person}-কে ${LxrUtilitiesRepository.formatTaka(rec.amountTaka)} টাকা দিয়েছ। ${LxrUtilitiesRepository.getLoanSummaryBn(ctx)}"
            }
            "add_took" -> {
              val rec = LxrUtilitiesRepository.addLoan(ctx, person, LoanDirection.TOOK, amt, phone = phone, note = note)
              "হিসাব যুক্ত হয়েছে বস: ${rec.person}-এর কাছ থেকে ${LxrUtilitiesRepository.formatTaka(rec.amountTaka)} টাকা নিয়েছ। ${LxrUtilitiesRepository.getLoanSummaryBn(ctx)}"
            }
            "part_pay" -> {
              val match = LxrUtilitiesRepository.loadLoans(ctx).firstOrNull { !it.isSettled && it.person.contains(person, ignoreCase = true) }
              if (match == null) "বস, '$person' নামে কোনো বকেয়া হাওলাত খুঁজে পাওয়া যায়নি।"
              else {
                val updated = LxrUtilitiesRepository.recordLoanPartPayment(ctx, match.id, amt)
                "হিসাব আপডেট হয়েছে বস! ${updated?.person}: বাকি ${LxrUtilitiesRepository.formatTaka(updated?.remainingTaka ?: 0.0)} টাকা।"
              }
            }
            else -> LxrUtilitiesRepository.getLoanSummaryBn(ctx)
          }
        }
        "manage_mess_bazar" -> {
          val act = a.optString("action").lowercase()
          when (act) {
            "add" -> {
              val member = a.optString("member").ifBlank { Store.ownerDisplayName(ctx) }
              val amt = a.optDouble("amount", 0.0)
              val item = a.optString("item").ifBlank { "বাজার" }
              LxrUtilitiesRepository.addMessExpense(ctx, member, item, amt)
              "মেসের বাজার যুক্ত হয়েছে: $member — $item (${LxrUtilitiesRepository.formatTaka(amt)} টাকা)।"
            }
            "close" -> LxrUtilitiesRepository.closeAndSettleMessPeriod(ctx)
            else -> LxrUtilitiesRepository.formatMessSummaryShareText(LxrUtilitiesRepository.loadMessExpenses(ctx))
          }
        }
        "manage_daily_briefing" -> {
          val title = a.optString("reminder_title").trim()
          if (title.isNotBlank()) {
            val h = a.optInt("hour", 7).coerceIn(0, 23)
            val m = a.optInt("minute", 0).coerceIn(0, 59)
            val rule = RecurrenceRule.entries.firstOrNull { it.name.equals(a.optString("recurrence"), true) } ?: RecurrenceRule.DAILY
            val added = LxrBriefingEngine.addRecurringReminder(ctx, title, h, m, rule)
            "রিমাইন্ডার সেট হয়েছে বস: ${added.title} (${added.hour}:${added.minute.toString().padStart(2, '0')} • ${added.recurrence.labelBn})।"
          } else {
            val slot = when (a.optString("slot").lowercase()) {
              "noon" -> BriefingSlot.NOON
              "night" -> BriefingSlot.NIGHT
              else -> BriefingSlot.MORNING
            }
            LxrBriefingEngine.generateDailyBriefingBn(ctx, slot, includeLiveWeather = true)
          }
        }
        "manage_clipboard" -> {
          if (a.optString("action").equals("copy", true)) {
            val txt = a.optString("text")
            if (LxrUtilitiesRepository.copyToClipboard(ctx, "LXR--AI", txt)) "ক্লিপবোর্ডে কপি করা হয়েছে বস।" else "ক্লিপবোর্ড অ্যাক্সেস ব্যর্থ হয়েছে বস।"
          } else {
            val txt = LxrUtilitiesRepository.getClipboardText(ctx)
            if (txt.isBlank()) "ক্লিপবোর্ড এখন খালি আছে বস।" else "ক্লিপবোর্ডে আছে: $txt"
          }
        }
        "control_visual_overlay" -> {
          val tgt = a.optString("target").lowercase()
          val act = a.optString("action").lowercase()
          when {
            act == "test" && tgt == "edge_glow" -> {
              LxrEdgeGlowAndPillOverlay.testEdgeGlowForSeconds(ctx, 5)
              "Edge Glow ৫ সেকেন্ডের জন্য টেস্ট করা হচ্ছে বস।"
            }
            act == "test" && tgt == "camera_pill" -> {
              LxrEdgeGlowAndPillOverlay.testPillForSeconds(ctx, 6)
              "Camera Pill ৬ সেকেন্ডের জন্য টেস্ট করা হচ্ছে বস।"
            }
            else -> {
              if (tgt == "edge_glow" || tgt == "all") {
                val cfg = Store.edgeGlowConfig(ctx).copy(enabled = act == "enable")
                Store.setEdgeGlowConfig(ctx, cfg)
              }
              if (tgt == "camera_pill" || tgt == "all") {
                val cfg = Store.cameraPillConfig(ctx).copy(enabled = act == "enable")
                Store.setCameraPillConfig(ctx, cfg)
              }
              LxrEdgeGlowAndPillOverlay.updateLiveOverlays(ctx)
              "ভিজ্যুয়াল ওভারলে সেটিংস আপডেট হয়েছে বস।"
            }
          }
        }
        "check_root_access" -> LxrUtilitiesRepository.checkRootAccessReadOnly().detailBn
        "share_or_post_media" -> {
          val act = a.optString("action", "list").trim().lowercase()
          if (act == "list") {
            LxrUniversalShareManager.buildPromptContextBn().ifBlank {
              "শেয়ার ইনবক্স এখন খালি আছে বস।"
            }
          } else {
            LxrUniversalShareManager.dispatchSharedMediaToApp(
              context = ctx,
              acc = acc,
              targetApp = a.optString("target_app"),
              caption = a.optString("caption"),
              itemSelector = a.optString("item_selector"),
              confirmed = a.optBoolean("confirmed", false),
            )
          }
        }
        "manage_youtube_channel" -> {
          val act = a.optString("action", "status").trim().lowercase()
          val q = a.optString("query")
          kotlinx.coroutines.runBlocking {
            when (act) {
              "verify_all" -> {
                val audit = LxrYoutubeChannelEngine.runEnableAllConnectionsAndVerify(ctx, channelHintInput = q)
                audit.summaryBn
              }
              "inbox" -> {
                val res = LxrGmailInboxEngine.listInboxMessages(ctx, query = q, maxResults = 10)
                if (!res.succeeded) {
                  res.statusMessageBn
                } else if (res.messages.isEmpty()) {
                  "ইনবক্সে (${res.accountEmail}) কোনো মেইল পাওয়া যায়নি।"
                } else {
                  res.messages.take(6).joinToString("\n") { m ->
                    val invTag = if (m.invitation.detected) " [YT INVITE: ${m.invitation.acceptUrl}]" else ""
                    "• ${m.subject} (${m.from})$invTag"
                  }
                }
              }
              "accept_invite" -> {
                val explicitUrl = a.optString("accept_url").trim()
                val targetUrl =
                  if (explicitUrl.startsWith("https://")) explicitUrl
                  else {
                    LxrGmailInboxEngine.listInboxMessages(ctx, query = "YouTube", maxResults = 10)
                      .messages
                      .firstOrNull { it.invitation.detected && it.invitation.acceptUrl.isNotBlank() }
                      ?.invitation
                      ?.acceptUrl
                      .orEmpty()
                  }
                if (targetUrl.isBlank()) {
                  "ইনবক্সে সক্রিয় YouTube Studio ইনভাইটেশন লিংক পাওয়া যায়নি বস।"
                } else {
                  LxrGmailInboxEngine.openInvitationAcceptLink(ctx, targetUrl).fold(
                    onSuccess = { "YouTube Studio ইনভাইটেশন লিংক ব্রাউজারে খোলা হয়েছে বস — অনুমোদন দেওয়ার পর চ্যানেল যাচাই চালান।" },
                    onFailure = { err -> "ইনভাইটেশন খোলা যায়নি: ${err.message}" },
                  )
                }
              }
              "discover_channels" -> {
                val list = LxrYoutubeChannelEngine.discoverAuthorizedChannels(ctx, channelHintInput = q)
                if (list.isEmpty()) {
                  "এখনো কোনো যাচাইকৃত YouTube চ্যানেল পাওয়া যায়নি বস।"
                } else {
                  "${list.size}টি যাচাইকৃত চ্যানেল: ${list.joinToString(", ") { "${it.title} (${it.accessRole})" }}"
                }
              }
              "analytics" -> {
                val rep = LxrYoutubeChannelEngine.fetchOwnerChannelAnalytics(ctx)
                if (rep.succeeded) {
                  "${rep.channelTitle} (${rep.periodLabel}): ভিউ=${rep.views}, ওয়াচ-টাইম=${rep.watchTimeMinutes}, সাবস্ক্রাইবার=${rep.subscribersGained}, গড়=${rep.avgViewDurationSec} | ${rep.statusBn}"
                } else {
                  rep.statusBn
                }
              }
              "master_mission" -> {
                YouTubeMasterAgent.runMission(
                  context = ctx,
                  topicOrChannelUrl = q.ifBlank { OAuthTokenStore.getStatus(ctx).channelTitle.ifBlank { "YouTube Channel" } },
                  requestedAction = "analyze_and_plan",
                  confirmedByBoss = false,
                  includeAll16Agents = true,
                ).mergedSummaryBn
              }
              else -> LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx).statusSummaryBn
            }
          }
        }
        "capture_and_share_screenshot" -> {
          val act = a.optString("action", "capture").trim().lowercase()
          val lbl = a.optString("label")
          when (act) {
            "list", "search" -> {
              val found = LxrScreenshotAndShareManager.findScreenshots(ctx, lbl)
              if (found.isEmpty()) {
                "সংরক্ষিত কোনো স্ক্রিনশট পাওয়া যায়নি বস।"
              } else {
                found.take(6).joinToString("\n") { s ->
                  "• ${s.label} (${s.fileName}, ${s.width}x${s.height}, ${s.formattedTimeBn()})"
                }
              }
            }
            "share" -> {
              LxrScreenshotAndShareManager.shareScreenshotToTarget(
                context = ctx,
                acc = acc,
                targetApp = a.optString("target_app"),
                selector = lbl,
                caption = lbl,
                confirmed = a.optBoolean("confirmed", false),
              )
            }
            else -> {
              val out = LxrScreenshotAndShareManager.captureCurrentScreen(
                context = ctx,
                acc = acc,
                labelHint = lbl,
              )
              out.messageBn
            }
          }
        }
        "get_voice_latency_report" -> LxrCognitiveBrain.buildCognitiveDiagnosticsBn(ctx)
        "resume_pending_task" -> {
          val q = a.optString("query")
          val task = LxrCognitiveBrain.findMostRelevantResumableTask(ctx, q)
          if (task == null) {
            val timeline = LxrStructuredMemoryManager.queryLatestConversationTimeline(ctx, limit = 4)
            "বস, এখন কোনো অসম্পূর্ণ বা বিরতিতে থাকা ব্যাকগ্রাউন্ড টাস্ক নেই। $timeline"
          } else {
            val cogState = LxrCognitiveBrain.mapToCognitiveState(task.status)
            val blocker = LxrCognitiveBrain.classifyBlocker(task.errorDetails.orEmpty() + " " + task.verificationNote)
            val nextStep = task.pendingSteps.firstOrNull() ?: if (blocker != LxrBlockerCategory.NONE) blocker.suggestionBn else "কাজটি সম্পন্ন করা"
            "বস, চলমান/আগের কাজটি হলো '${task.command}' (${task.targetApp}): অবস্থা=${cogState.labelBn} (${task.progressPercent}%), শেষ ধাপ='${task.currentOperation}', প্রাপ্ত তথ্য='${task.retrievedInfo.take(160)}', পরবর্তী ধাপ='$nextStep'।"
          }
        }
        else -> "unknown tool"
      }
    } catch (e: Exception) {
      "error: ${e.message}"
    }

  private fun inspectCameraVision(requestedLens: String, userQuestion: String?): String {
    if (!LxrCameraVisionEngine.hasCameraPermission(ctx)) {
      return "ক্যামেরা পারমিশন (CAMERA) বন্ধ আছে বস! অনুমতি ছাড়া আমি ক্যামেরা দিয়ে দেখতে পারছি না (অনুমতি চাইলে `diagnose_and_fix_self` ব্যবহার করো)।"
    }
    val wantFront: Boolean? =
      when (requestedLens.trim().lowercase()) {
        "front", "selfie", "সামনে" -> true
        "back", "rear", "পিছনে" -> false
        else -> null
      }
    val snap =
      LxrCameraVisionEngine.captureOrAwaitFreshFrame(
        ctx = ctx,
        requestedFrontLens = wantFront,
        timeoutMs = 2000L,
      )
    val ver = LxrCameraVisionGuard.evaluateFrameUsability(snap)
    val jpeg = snap?.jpegBytes
    if (!ver.hasFreshFrame || jpeg == null || jpeg.isEmpty()) {
      val err = LxrCameraVisionEngine.lastErrorMessageBn() ?: ver.statusReasonBn
      return "বসকে সত্য বলো: এই মুহূর্তে ক্যামেরা থেকে তাজা লাইভ ছবি পাওয়া যাচ্ছে না ($err) — তাই না দেখে কোনো মিথ্যা বর্ণনা দেবে না।"
    }
    val honestPrompt = LxrCameraVisionGuard.buildHonestVisionPrompt(snap, userQuestion)
    sendCameraInlineSnapshot(jpeg, honestPrompt, triggerReply = false)
    return if (!ver.isReadableBrightness) {
      "সতর্কতা: ক্যামেরার ফ্রেম অত্যন্ত অন্ধকার বা ঢাকা (${ver.averageLuma}/255)। সংযুক্ত ছবিটি দেখে সত্য বলো যে পরিষ্কার দেখা যাচ্ছে না।"
    } else {
      val modeTxt = if (snap.sourceMode == "background") "ব্যাকগ্রাউন্ড ক্যামেরা" else "লাইভ ক্যামেরা"
      "$modeTxt থেকে এই মুহূর্তের আসল image/jpeg ফ্রেম পাঠানো হয়েছে (${ver.statusReasonBn})। $honestPrompt"
    }
  }

  private fun goHomeAndVerify(acc: RiyaAccessibilityService?) {
    LockVaultManager.markHomeOrAppExitTransition()
    val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    if (acc != null) {
      val res = acc.global("home")
      Thread.sleep(250L)
      val launchers = acc.resolveHomeLauncherPackages()
      val cur = LockVaultManager.resolveBestForegroundPackage(acc)
      if (res == "সম্পন্ন" || cur in launchers || cur.contains("launcher", true)) return
    }
    if (LockVaultManager.isMainScreenGenuinelyLockedBeforeTask(ctx, acc)) return
    try {
      val fallbackIntent =
        Intent(homeIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      acc?.resolveHomeLauncherPackages()?.firstOrNull()?.let { fallbackIntent.`package` = it }
      LxrAppDiscoveryEngine.launchActivitySafely(ctx, acc, fallbackIntent)
      Thread.sleep(500L)
    } catch (_: Throwable) {}
  }

  private fun sendGreetingTurn(
    greetingOverride: String? = null,
    isModeSwitchIntro: Boolean = false,
  ) {
    if (stopped || RiyaState.micMuted.value) return
    val prevWriteMs = lastSpeakerWriteMs
    // Keep Boss mic unmuted (0ms guard) so Boss can speak or barge in immediately without waiting
    micMuteUntilMs = 0L
    lastTurnWasSyntheticPrompt = true
    val isJarvis = Store.isJarvisModeActive(ctx)
    val greeting = greetingOverride ?: if (isJarvis) Store.JARVIS_GREETING_BN else Store.MIC_TAP_GREETING_BN
    val prompt =
      when {
        isModeSwitchIntro ->
          "[MODE SWITCH SELF-INTRODUCTION - SPEAK ONCE]: ব্যবহারকারী এইমাত্র ব্যক্তিত্ব মোড পরিবর্তন করেছেন। অন্য কোনো পুরনো ভূমিকা, অতিরিক্ত filler বা পূর্বের মোডের কথা না বলে ঠিক এই নতুন মোডের পরিচয়টি একবার স্বাভাবিক ও স্পষ্টভাবে বলো: \"$greeting\""
        isJarvis ->
          "[SESSION START GREETING - JARVIS MODE] বস মাইক সক্রিয় করেছেন। অযথা আবেগ বা ভূমিকা ছাড়াই শান্ত, আত্মবিশ্বাসী ও জার্ভিস-স্টাইলে ঠিক এই অভ্যর্থনাটি বলো (পুনরাবৃত্তি বা অযাচিত খবর ছাড়া): \"$greeting\""
        else ->
          "[SESSION START GREETING - MANDATORY] বস এইমাত্র মাইক অন করেছেন। সাথে সাথে কোনো দেরি না করে ঠিক এই মধুর অভ্যর্থনাটি বাংলায় স্পষ্টভাবে বলো (সেশনের মাঝখানে আর পুনরাবৃত্তি করবে না এবং নিজের থেকে কোনো খবর বা ট্রেন্ডিং শুরু করবে না): \"$greeting\""
      }
    try {
      val turnPayload =
        JSONObject()
          .put(
            "clientContent",
            JSONObject()
              .put(
                "turns",
                JSONArray()
                  .put(
                    JSONObject()
                      .put("role", "user")
                      .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                  ),
              )
              .put("turnComplete", true),
          )
      val ok = ws?.send(turnPayload.toString()) == true
      if (!ok) {
        if (!RiyaState.micMuted.value) RiyaVoiceManager.speakUrgent(ctx, greeting)
      } else {
        main.postDelayed(
          {
            val missingOutput =
              lastSpeakerWriteMs == prevWriteMs &&
                !activeTurnHasStartedOutput &&
                pendingAudioChunks.get() <= 0 &&
                !RiyaVoiceManager.isActivelySpeaking()
            if (!stopped && !RiyaState.micMuted.value && missingOutput) {
              RiyaVoiceManager.speakUrgent(ctx, greeting)
            }
          },
          2600L,
        )
      }
    } catch (_: Throwable) {
      if (!RiyaState.micMuted.value) RiyaVoiceManager.speakUrgent(ctx, greeting)
    }
  }

  private fun resolveKnownPackages(rawName: String): Pair<String, List<String>>? {
    MessageAgent.find(rawName)?.let { spec ->
      return spec.label to (listOf(spec.pkg) + spec.fallbackPkgs)
    }
    val cleaned =
      LxrAppDiscoveryEngine.normalizeUnicode(rawName)
        .lowercase()
        .replace(
          Regex("(অ্যাপস|অ্যাপ্স|অ্যাপটি|অ্যাপ|সফটওয়্যার|সফ্টওয়্যার|খোলো|খুলে|ওপেন|করো|চালু|দাও|\\bapps\\b|\\bapp\\b|\\bopen\\b)"),
          " ",
        )
        .replace(Regex("\\s+"), " ")
        .trim()
    val tokens = cleaned.split(Regex("[\\s.,:/\\-_]+")).filter { it.isNotEmpty() }
    val known =
      listOf(
        Triple("YouTube", listOf("youtube", "ইউটিউব"), listOf("com.google.android.youtube")),
        Triple("Settings", listOf("settings", "সেটিংস", "সেটিং"), listOf("com.android.settings")),
        Triple("Facebook", listOf("facebook", "ফেসবুক", "fb"), listOf("com.facebook.katana", "com.facebook.lite")),
        Triple("Chrome", listOf("chrome", "ক্রোম"), listOf("com.android.chrome")),
        Triple("Play Store", listOf("play store", "playstore", "প্লে স্টোর"), listOf("com.android.vending")),
        Triple(
          "Contacts",
          listOf("contacts", "contact", "কন্টাক্ট", "কনট্যাক্ট", "কন্টাক্টস", "ফোনবুক"),
          listOf("com.google.android.contacts", "com.transsion.contacts", "com.infinix.contacts", "com.android.contacts"),
        ),
        Triple(
          "Phone",
          listOf("phone", "dialer", "ডায়ালার", "ফোন", "কল"),
          listOf("com.google.android.dialer", "com.transsion.dialer", "com.sh.smart.caller", "com.android.dialer"),
        ),
        Triple(
          "Messages",
          listOf("messages", "messaging", "sms", "মেসেজ", "মেসেজেস", "এসএমএস"),
          listOf("com.google.android.apps.messaging", "com.android.mms"),
        ),
        Triple(
          "Camera",
          listOf("camera", "ক্যামেরা"),
          listOf("com.transsion.camera", "com.android.camera", "com.google.android.GoogleCamera"),
        ),
        Triple(
          "Gallery",
          listOf("gallery", "photos", "গ্যালারি", "ছবি"),
          listOf("com.transsion.camera.gallery", "com.transsion.gallery", "com.google.android.apps.photos"),
        ),
        Triple(
          "Calculator",
          listOf("calculator", "calc", "ক্যালকুলেটর"),
          listOf("com.transsion.calculator", "com.google.android.calculator", "com.android.calculator2"),
        ),
        Triple(
          "Keep Notes",
          listOf("keep notes", "google keep", "keep", "কিপ", "কিপ নোটস"),
          listOf("com.google.android.keep"),
        ),
        Triple(
          "Notes",
          listOf("notes", "notepad", "note", "নোট", "নোটস", "নোটপ্যাড"),
          listOf("com.transsion.notepad", "com.android.notes", "com.miui.notes", "com.samsung.android.app.notes"),
        ),
        Triple("bKash", listOf("bkash", "বিকাশ"), listOf("com.bKash.customerapp")),
        Triple("Nagad", listOf("nagad", "নগদ"), listOf("com.konasl.nagad")),
        Triple("TikTok", listOf("tiktok", "টিকটক"), listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
      )
    known.firstOrNull { (_, aliases, _) ->
      aliases.any { al -> cleaned == al || al in tokens || (al.length >= 2 && cleaned.contains(al)) }
    }?.let { (label, _, pkgs) ->
      return label to pkgs
    }
    return null
  }

  private fun openApp(n: String): String {
    val acc = RiyaAccessibilityService.instance
    val query = LxrAppDiscoveryEngine.normalizeUnicode(n).trim()
    if (query.isBlank()) return "কোন অ্যাপ খুলবো বলোনি বস।"
    if (LxrSpeechTranscriptSanitizer.isAmbiguousNoiseFragment(query)) {
      return "কথাটা স্পষ্ট শোনা যায়নি বস, কোন অ্যাপ খুলবো আরেকবার বলো?"
    }
    val nowMs = System.currentTimeMillis()
    val ageMs =
      if (lastExplicitBossUtteranceAtMs > 0L) (nowMs - lastExplicitBossUtteranceAtMs).coerceAtLeast(0L)
      else Long.MAX_VALUE
    val appGate =
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = query,
        latestBossUtterance = lastExplicitBossUtterance,
        utteranceAgeMs = ageMs,
        isSystemPromptTurn = lastTurnWasSyntheticPrompt,
      )
    if (!appGate.allowed) {
      RiyaState.addLog("🛡️ অ্যাপ খোলা ব্লকড ($query): ${appGate.reasonBn}")
      return "[ব্লকড — বসের কমান্ড ছাড়া অ্যাপ খোলা নিষিদ্ধ]: ${appGate.reasonBn} (কোনো অ্যাপ খুলবে না, বস স্পষ্ট কমান্ড দিলে তবেই খুলবে)।"
    }
    val pm = ctx.packageManager
    val li = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    var targetLabel = query
    var targetPkgs: List<String> = emptyList()
    var launchIntent: Intent? = null

    // 1. Strict alias & known-app package resolution (prevents WhatsApp <-> imo <-> Messenger mixups!)
    val msgSpec = MessageAgent.find(query)
    val known = resolveKnownPackages(query)
    if (msgSpec != null) {
      targetLabel = msgSpec.label
      targetPkgs = listOf(msgSpec.pkg) + msgSpec.fallbackPkgs
      launchIntent = MessageAgent.launchIntentFor(ctx, msgSpec)
    } else if (known != null) {
      targetLabel = known.first
      targetPkgs = known.second
      launchIntent =
        targetPkgs.firstNotNullOfOrNull { pkg -> runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() }
          ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      if (launchIntent == null) {
        val allowedSet = targetPkgs.map { it.lowercase() }.toSet()
        val queriedActs =
          runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
              pm.queryIntentActivities(li, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
            } else {
              @Suppress("DEPRECATION")
              pm.queryIntentActivities(li, PackageManager.MATCH_ALL)
            }
          }.getOrDefault(emptyList())
        val matchAct = queriedActs.firstOrNull { it.activityInfo.packageName.lowercase() in allowedSet }
        if (matchAct != null) {
          launchIntent =
            Intent(li)
              .setClassName(matchAct.activityInfo.packageName, matchAct.activityInfo.name)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      }
    }

    // 2. Full-device PackageManager discovery (runs EVEN if known != null had OEM package difference, e.g. Transsion/Infinix!)
    if (launchIntent == null) {
      val allInstalled = LxrAppDiscoveryEngine.queryAllLaunchableApps(ctx)
      val matchedEntry = LxrAppDiscoveryEngine.matchInstalledEntry(query, allInstalled)
      if (matchedEntry != null) {
        targetLabel = matchedEntry.label
        targetPkgs = listOf(matchedEntry.packageName)
        launchIntent = LxrAppDiscoveryEngine.buildLaunchIntent(ctx, matchedEntry)
      }
    }

    // 2.5 Standard Android System Category Intent resolver (Dialer / Contacts / Messages / Gallery / Calculator / Calendar)
    if (launchIntent == null) {
      LxrAppDiscoveryEngine.resolveSystemCategoryIntent(ctx, query)?.let { (sysLabel, sysIntent) ->
        targetLabel = sysLabel
        targetPkgs = listOfNotNull(sysIntent.`package` ?: sysIntent.component?.packageName)
        launchIntent = sysIntent
      }
    }

    if (launchIntent != null) {
      val curBefore = acc?.rootInActiveWindow?.packageName?.toString().orEmpty()
      val alreadyOpen = curBefore.isNotBlank() && curBefore in targetPkgs
      if (!alreadyOpen) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        LxrAppDiscoveryEngine.launchActivitySafely(ctx, acc, launchIntent)
        val deadline = System.currentTimeMillis() + 4500L
        while (System.currentTimeMillis() < deadline) {
          Thread.sleep(200)
          if (LockVaultManager.isAppLockScreenShowing(acc)) {
            LockVaultManager.unlockAppLockIfPresent(ctx, acc)
            Thread.sleep(360)
          }
          val curPkg = acc?.rootInActiveWindow?.packageName?.toString().orEmpty()
          if (curPkg in targetPkgs || RiyaAccessibilityService.currentApp in targetPkgs) {
            Thread.sleep(360)
            break
          }
        }
      } else if (LockVaultManager.isAppLockScreenShowing(acc)) {
        LockVaultManager.unlockAppLockIfPresent(ctx, acc)
        Thread.sleep(320)
      }
      val fullScreen = acc?.readScreen().orEmpty()
      val activePkg = acc?.rootInActiveWindow?.packageName?.toString().orEmpty()
      val verifiedOpen =
        targetPkgs.isEmpty() || activePkg in targetPkgs || RiyaAccessibilityService.currentApp in targetPkgs
      RiyaState.markTaskCompleted(
        "$targetLabel অ্যাপ খোলা হয়েছে।",
        "",
      )
      return buildString {
        append(
          if (verifiedOpen) "$targetLabel ($activePkg) অ্যাপটি সঠিকভাবে ওপেন হয়েছে।"
          else "$targetLabel ওপেন করা হয়েছে (বর্তমান উইন্ডো: $activePkg)।"
        )
        if (fullScreen.isNotBlank()) {
          append("\n[সম্পূর্ণ স্ক্রিন ১০১% রিড]:\n")
          append(fullScreen.take(2200))
        }
      }
    }

    // 3. Exhaustive smart launcher + home screen + app drawer + Infinix search bar discovery (always runs before ever concluding missing!)
    return LxrSocialAndBrowserAgent.discoverAndLaunchFromLauncher(
      ctx = ctx,
      acc = acc,
      rawQuery = query,
      goHomeFn = { goHomeAndVerify(acc) },
    )
  }

  private fun closeApp(appName: String): String {
    val clean = LxrAppDiscoveryEngine.normalizeUnicode(appName).trim()
    val nowMs = System.currentTimeMillis()
    val ageMs =
      if (lastExplicitBossUtteranceAtMs > 0L) (nowMs - lastExplicitBossUtteranceAtMs).coerceAtLeast(0L)
      else Long.MAX_VALUE
    val appGate =
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = clean.ifBlank { "app" },
        latestBossUtterance = lastExplicitBossUtterance,
        utteranceAgeMs = ageMs,
        isSystemPromptTurn = lastTurnWasSyntheticPrompt,
      )
    if (!appGate.allowed && lastTurnWasSyntheticPrompt) {
      return "[ব্লকড — বসের কমান্ড নেই]: স্বয়ংক্রিয় টার্নে কোনো অ্যাপ বন্ধ করা যাবে না।"
    }
    return LxrAppDiscoveryEngine.closeTargetApp(ctx, RiyaAccessibilityService.instance, clean)
  }

  private fun parseFieldPairs(raw: String): List<Pair<String, String>> {
    val clean = raw.trim()
    if (clean.isBlank()) return emptyList()
    if (clean.startsWith("{")) {
      runCatching {
        val obj = JSONObject(clean)
        val out = mutableListOf<Pair<String, String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          out.add(k to obj.optString(k))
        }
        return out
      }
    }
    if (clean.startsWith("[")) {
      runCatching {
        val arr = JSONArray(clean)
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val k = o.optString("field").ifBlank { o.optString("name") }
          val v = o.optString("value")
          if (k.isNotBlank()) out.add(k to v)
        }
        return out
      }
    }
    return clean.split(';', '\n').mapNotNull { part ->
      val idx = part.indexOf('=')
      if (idx <= 0) null
      else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
    }
  }

  private fun messageSend(a: JSONObject): String {
    if (!Keep.accessibilityOn(ctx)) {
      return "Accessibility সার্ভিস বন্ধ আছে বস! মেসেজ পাঠাতে অ্যাক্সেসিবিলিটি চালু করো।"
    }
    val acc =
      RiyaAccessibilityService.instance
        ?: return "Accessibility সার্ভিস সংযুক্ত নয় বস, দয়া করে চালু করো।"
    val appName = a.optString("app_name")
    val contactName = a.optString("contact_name")
    val msgText = a.optString("message")
    val dedupKey = LxrIdempotencyGuard.buildActionKey("send_message", "$appName|$contactName", msgText)
    LxrIdempotencyGuard.findRecentDuplicate(dedupKey)?.let { prev ->
      return "বস, একই মেসেজ একটু আগেই সফলভাবে পাঠানো হয়েছে — পুনরায় ডুপ্লিকেট পাঠানো থামালাম ($prev)।"
    }
    val res = messageWithAgent(acc, appName, contactName, msgText)
    if (!res.contains("ব্যর্থ") && !res.contains("বন্ধ") && !res.contains("সংযুক্ত নয়")) {
      LxrIdempotencyGuard.recordExecution(dedupKey, res.take(100))
    }
    return res
  }

  private fun bringRiyaBack() {
    try {
      LockVaultManager.markHomeOrAppExitTransition()
      LxrAppDiscoveryEngine.launchActivitySafely(
        ctx,
        RiyaAccessibilityService.instance,
        Intent(ctx, MainActivity::class.java)
          .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
              Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
              Intent.FLAG_ACTIVITY_SINGLE_TOP
          ),
      )
    } catch (_: Exception) {}
  }

  private fun messageWithAgent(
    acc: RiyaAccessibilityService,
    app: String,
    contact: String,
    msg: String,
  ): String {
    val watching = AtomicBoolean(true)
    val watcher =
      Thread {
        while (watching.get() && !stopped) {
          try {
            if (LockVaultManager.isAppLockScreenShowing(acc)) {
              LockVaultManager.unlockAppLockIfPresent(ctx, acc)
            }
            Thread.sleep(240L)
          } catch (_: InterruptedException) {
            break
          } catch (_: Throwable) {}
        }
      }.apply {
        isDaemon = true
        start()
      }
    return try {
      MessageAgent.run(ctx, acc, app, contact, msg)
    } finally {
      watching.set(false)
      try {
        watcher.interrupt()
      } catch (_: Throwable) {}
      val isAiApp = MessageAgent.find(app)?.isAi == true
      if (!isAiApp) {
        bringRiyaBack()
      }
    }
  }

  private fun loadPhoneContactEntries(): Pair<Int, List<Pair<String, String>>> {
    val entries = mutableListOf<Pair<String, String>>()
    var scanned = 0
    try {
      val cursor =
        ctx.contentResolver.query(
          ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
          arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
          ),
          null,
          null,
          null,
        )
      cursor?.use { c ->
        while (c.moveToNext()) {
          scanned++
          val name = c.getString(0)?.trim() ?: continue
          val num = c.getString(1)?.trim().orEmpty()
          if (name.isNotBlank() && num.isNotBlank()) {
            entries.add(name to num)
          }
        }
      }
    } catch (_: Exception) {}
    return scanned to entries
  }

  private fun searchContact(n: String): String {
    val q = n.trim()
    if (q.isBlank()) return "কোন কন্টাক্ট চেক করবো বলোনি বস।"
    val (scanned, entries) = loadPhoneContactEntries()
    val seq = ContactFirstWordMatcher.buildSearchQuerySequence(q).ifEmpty { listOf(q) }
    val combined =
      seq
        .flatMap { subQ -> ContactFirstWordMatcher.rankMatches(subQ, entries, maxResults = 8) }
        .distinctBy { "${it.displayName.lowercase()}|${it.phoneNumber.filter { ch -> ch.isDigit() }}" }
        .take(8)
    return if (combined.isNotEmpty()) {
      "কন্টাক্ট তালিকার $scanned টি নম্বর যাচাই করে ইংরেজি ও বাংলা সার্চে মোট ${combined.size}টি ম্যাচ পাওয়া গেছে:\n" +
        combined.mapIndexed { idx, m -> "${idx + 1}. ${m.displayName}: ${m.phoneNumber}" }.joinToString("\n")
    } else {
      "কন্টাক্ট তালিকার $scanned টি নম্বর ইংরেজি ও বাংলা সার্চে পুরোটা চেক করেছি বস, '$q' নামে বা নম্বরে কিছু পাইনি।"
    }
  }

  private fun callContact(n: String, confirmed: Boolean = false): String {
    val clean = n.trim()
    if (clean.isBlank()) return "কাকে কল দেবো বলোনি বস।"
    val (_, entries) = loadPhoneContactEntries()
    val seq = ContactFirstWordMatcher.buildSearchQuerySequence(clean).ifEmpty { listOf(clean) }
    val matches =
      seq
        .flatMap { subQ -> ContactFirstWordMatcher.rankMatches(subQ, entries, maxResults = 8) }
        .distinctBy { "${it.displayName.lowercase()}|${it.phoneNumber.filter { ch -> ch.isDigit() }}" }
        .take(8)
    if (matches.isEmpty()) {
      return "কন্টাক্ট তালিকায় '$clean' নামের মূল অংশ দিয়ে (ইংরেজি ও বাংলা সার্চে) খুঁজেও কোনো কল নম্বর পাইনি বস।"
    }
    if (!confirmed) {
      return ContactFirstWordMatcher.buildReadBackConfirmationPrompt(clean, matches, "কল")
    }
    val chosen = matches.first()
    LxrAppDiscoveryEngine.launchActivitySafely(
      ctx,
      RiyaAccessibilityService.instance,
      Intent(Intent.ACTION_CALL, Uri.parse("tel:${chosen.phoneNumber}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    RiyaState.markTaskCompleted(
      "${chosen.displayName} (${chosen.phoneNumber}) কে কল লাগানো হয়েছে।",
      "",
    )
    return "${chosen.displayName} (${chosen.phoneNumber})-কে কল লাগিয়েছি বস।"
  }

  private fun setFlashlight(on: Boolean): String {
    if (RiyaState.cameraOn) {
      return "ক্যামেরা ভিউ চালু আছে বলে ফ্ল্যাশলাইট জ্বালানো যাচ্ছে না বস। আগে ক্যামেরা বন্ধ করো।"
    }
    var hardwareSucceeded = false
    try {
      val cam = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
      val flashIds =
        cam.cameraIdList
          .filter { cid ->
            try {
              cam.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } catch (_: Exception) {
              false
            }
          }
          .sortedByDescending { cid ->
            try {
              cam.getCameraCharacteristics(cid).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
            } catch (_: Exception) {
              false
            }
          }

      var anyNoThrow = false
      for (cid in flashIds) {
        val latch = CountDownLatch(1)
        val confirmed = AtomicBoolean(false)
        val cb =
          object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
              if (cameraId == cid && enabled == on) {
                confirmed.set(true)
                latch.countDown()
              }
            }
          }
        try {
          cam.registerTorchCallback(cb, main)
          cam.setTorchMode(cid, on)
          anyNoThrow = true
          latch.await(420L, TimeUnit.MILLISECONDS)
          if (confirmed.get()) {
            hardwareSucceeded = true
            break
          }
        } catch (_: Exception) {
          // Try next camera ID with flash
        } finally {
          try {
            cam.unregisterTorchCallback(cb)
          } catch (_: Exception) {}
        }
      }
      if (!hardwareSucceeded && anyNoThrow) {
        hardwareSucceeded = true
      }
    } catch (_: Exception) {}

    if (!hardwareSucceeded) {
      val acc = RiyaAccessibilityService.instance
      val tileRes =
        acc?.toggleQuickSettingTile(
          enable = on,
          labels = listOf("flashlight", "torch", "ফ্ল্যাশলাইট", "টর্চ"),
          hardwareStateKnown = isTorchOn,
        )
      if (tileRes == "OK" || tileRes == "ALREADY") {
        hardwareSucceeded = true
      }
    }

    if (hardwareSucceeded) {
      isTorchOn = on
      LxrCompanionAgent.notifyTorchState(on)
      val msg =
        if (on) "ফ্ল্যাশলাইট জ্বালিয়ে দিয়েছি বস।"
        else "ফ্ল্যাশলাইট বন্ধ করে দিয়েছি বস।"
      RiyaState.markTaskCompleted(msg, "")
      return msg
    }
    return "এই ফোনে ফ্ল্যাশলাইট চালু/বন্ধ করা গেল না বস।"
  }

  private fun getBatteryLevel(): String {
    val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    val bat = ctx.registerReceiver(null, filter)
    val lvl = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val pct = if (lvl >= 0 && scale > 0) (lvl * 100 / scale) else -1
    val st = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val plugged = (bat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    val tail =
      when {
        st == BatteryManager.BATTERY_STATUS_FULL -> ", চার্জ পুরো ফুল।"
        st == BatteryManager.BATTERY_STATUS_CHARGING || plugged -> ", আর চার্জ হচ্ছে।"
        else -> "।"
      }
    return "ফোনে এখন $pct% চার্জ আছে বস$tail"
  }

  private fun setSoundMode(mode: String): String {
    return try {
      val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val m = mode.lowercase()
      val wantSilent = m == "silent" || m == "সাইলেন্ট"
      if (wantSilent && !nm.isNotificationPolicyAccessGranted) {
        LxrAppDiscoveryEngine.launchActivitySafely(
          ctx,
          RiyaAccessibilityService.instance,
          Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return "সাইলেন্ট করতে Do Not Disturb অ্যাক্সেস লাগবে। সেটিংস খুলেছি বস, LXR--AI কে অনুমতি দিয়ে আবার বলো।"
      }
      when {
        wantSilent -> {
          am.ringerMode = AudioManager.RINGER_MODE_SILENT
          "হয়েছে, বস! কাজ শেষ — ফোন সাইলেন্ট করে দিয়েছি।"
        }
        m == "vibrate" || m == "ভাইব্রেট" -> {
          am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
          "হয়েছে, বস! কাজ শেষ — ফোন ভাইব্রেট মোডে দিয়েছি।"
        }
        else -> {
          am.ringerMode = AudioManager.RINGER_MODE_NORMAL
          "হয়েছে, বস! কাজ শেষ — ফোন নরমাল রিং মোডে দিয়েছি।"
        }
      }
    } catch (_: SecurityException) {
      LxrAppDiscoveryEngine.launchActivitySafely(
        ctx,
        RiyaAccessibilityService.instance,
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
      )
      "সাউন্ড বদলাতে Do Not Disturb অ্যাক্সেস লাগবে বস, সেটিংস খুলেছি।"
    } catch (e: Exception) {
      "সাউন্ড মোড বদলানো গেল না: ${e.message}"
    }
  }

  private fun waitForSettingsPackage(acc: RiyaAccessibilityService?, timeoutMs: Long = 3400L) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      val pkg = acc?.rootInActiveWindow?.packageName?.toString().orEmpty()
      if (pkg == "com.android.settings" || pkg == "com.android.systemui") {
        Thread.sleep(240)
        return
      }
      Thread.sleep(180)
    }
  }

  private fun pollCondition(timeoutMs: Long = 1800L, stepMs: Long = 600L, predicate: () -> Boolean): Boolean {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      if (predicate()) return true
      Thread.sleep(stepMs)
    }
    return predicate()
  }

  @Suppress("DEPRECATION")
  private fun toggleWifi(enable: Boolean): String {
    val word = if (enable) "চালু" else "বন্ধ"
    return try {
      val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
      if (wm.isWifiEnabled == enable) return "ওয়াইফাই আগেই $word আছে বস।"
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && wm.setWifiEnabled(enable)) {
        RiyaState.markTaskCompleted("ওয়াইফাই $word করেছি।", "")
        return "ওয়াইফাই $word করে দিয়েছি বস।"
      }

      val acc = if (Keep.accessibilityOn(ctx)) RiyaAccessibilityService.instance else null
      if (acc != null) {
        // 1. Primary path on Android 12–16 / Infinix XOS: Quick Settings tile (doesn't mis-click Mobile Data!)
        val qsRes =
          acc.toggleQuickSettingTile(
            enable = enable,
            labels = listOf("wi-fi", "wifi", "wlan", "internet", "ওয়াইফাই"),
            excludeLabels = listOf("calling", "hotspot", "tethering", "scanning"),
            hardwareStateKnown = wm.isWifiEnabled,
          )
        if ((qsRes == "OK" || qsRes == "ALREADY") && pollCondition(1800L, stepMs = 600L) { wm.isWifiEnabled == enable }) {
          RiyaState.markTaskCompleted("ওয়াইফাই $word করা হয়েছে।", "")
          return "ওয়াইফাই $word করে দিয়েছি বস।"
        }
      }

      // 2. Fallback: open full Wi-Fi Settings screen and toggle the exact Wi-Fi switch
      LxrAppDiscoveryEngine.launchActivitySafely(
        ctx,
        acc,
        Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
      )
      waitForSettingsPackage(acc)
      val res =
        acc?.setSwitch(
          enable = enable,
          labels = listOf("use wi-fi", "wi-fi", "wifi", "wlan", "ওয়াই"),
          excludeLabels = listOf("calling", "hotspot", "tethering", "scanning", "assistant", "notify"),
        )
      if ((res == "OK" || res == "CLICKED") && pollCondition(1800L, stepMs = 600L) { wm.isWifiEnabled == enable }) {
        acc.global("back")
        RiyaState.markTaskCompleted("ওয়াইফাই $word করা হয়েছে।", "")
        return "ওয়াইফাই $word করে দিয়েছি বস।"
      }
      finishSwitch(res, "ওয়াইফাই", word)
    } catch (e: Exception) {
      "ওয়াইফাই টগল করা যায়নি: ${e.message}"
    }
  }

  @Suppress("DEPRECATION")
  private fun toggleBluetooth(enable: Boolean): String {
    val word = if (enable) "চালু" else "বন্ধ"
    return try {
      val bt =
        (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
          ?: return "ফোনে ব্লুটুথ পাওয়া যায়নি"
      if (enable == bt.isEnabled) return "ব্লুটুথ আগেই $word আছে বস।"
      if (Build.VERSION.SDK_INT < 33 && hasBtPerm()) {
        val ok = if (enable) bt.enable() else bt.disable()
        if (ok && pollCondition(1800L, stepMs = 600L) { bt.isEnabled == enable }) {
          RiyaState.markTaskCompleted("ব্লুটুথ $word করা হয়েছে।", "")
          return "ব্লুটুথ $word করে দিয়েছি বস।"
        }
      }

      val acc = if (Keep.accessibilityOn(ctx)) RiyaAccessibilityService.instance else null
      if (acc != null) {
        // 1. Primary path on Android 13–16 / Infinix XOS: Quick Settings Bluetooth tile
        val qsRes =
          acc.toggleQuickSettingTile(
            enable = enable,
            labels = listOf("bluetooth", "ব্লুটুথ"),
            excludeLabels = listOf("tethering", "scanning"),
            hardwareStateKnown = bt.isEnabled,
          )
        if ((qsRes == "OK" || qsRes == "ALREADY") && pollCondition(1800L, stepMs = 600L) { bt.isEnabled == enable }) {
          RiyaState.markTaskCompleted("ব্লুটুথ $word করা হয়েছে।", "")
          return "ব্লুটুথ $word করে দিয়েছি বস।"
        }
      }

      // 2. Fallback: open full Bluetooth Settings screen and toggle Bluetooth switch
      LxrAppDiscoveryEngine.launchActivitySafely(
        ctx,
        acc,
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
      )
      waitForSettingsPackage(acc)
      val res =
        acc?.setSwitch(
          enable = enable,
          labels = listOf("use bluetooth", "bluetooth", "ব্লুটুথ"),
          excludeLabels = listOf("tethering", "scanning"),
        )
      if ((res == "OK" || res == "CLICKED") && pollCondition(1800L, stepMs = 600L) { bt.isEnabled == enable }) {
        acc.global("back")
        RiyaState.markTaskCompleted("ব্লুটুথ $word করা হয়েছে।", "")
        return "ব্লুটুথ $word করে দিয়েছি বস।"
      }
      finishSwitch(res, "ব্লুটুথ", word)
    } catch (e: Exception) {
      "ব্লুটুথ বদলানো গেল না: ${e.message}"
    }
  }

  private fun finishSwitch(res: String?, name: String, word: String): String {
    val acc = RiyaAccessibilityService.instance
    return when (res) {
      null ->
        "$name স্ক্রিন খুলেছি বস, কিন্তু Accessibility চালু নেই বলে ট্যাপ করতে পারিনি। দয়া করে LXR--AI Accessibility চালু করুন।"
      "OK" -> {
        acc?.global("back")
        RiyaState.markTaskCompleted("$name $word করা হয়েছে।", "")
        "$name $word করে দিয়েছি বস।"
      }
      "ALREADY" -> {
        acc?.global("back")
        "$name আগেই $word ছিল বস।"
      }
      "CLICKED" ->
        "$name এর সুইচে ট্যাপ করেছি বস, অনুগ্রহ করে এক নজর দেখে নিন।"
      else -> "$name এর সুইচ খুঁজে পাইনি বস, স্ক্রিন খোলা আছে।"
    }
  }

  private fun checkNotificationBar(): String {
    val todayReport = RiyaRuntimeBridge.formatRecentActivityReportBn(todayOnly = true)
    val recentCalls = RiyaRuntimeBridge.getRecentVoiceCalls(withinMs = 24 * 60 * 60_000L, todayOnly = true).take(5)
    val callsNote =
      if (recentCalls.isNotEmpty()) {
        "\n[আজকের ভয়েস/ভিডিও কল অ্যালার্ট (Asia/Dhaka)]:\n" +
          recentCalls.joinToString("\n") {
            "- [${it.appLabel}] ${it.callerName} (${RiyaRuntimeBridge.formatDhakaClockTime(it.timestampMs)}): ${it.summaryBn}"
          }
      } else ""
    val recentSent =
      RiyaRuntimeBridge.getRecentOutgoingMessages(withinMs = 24 * 60 * 60_000L)
        .filter { RiyaRuntimeBridge.isTodayInDhaka(it.timestampMs) }
        .take(4)
    val sentNote =
      if (recentSent.isNotEmpty()) {
        "\n[আজকের পাঠানো উত্তর (আমি/বস পাঠিয়েছি — ইনকামিং নয়)]:\n" +
          recentSent.joinToString("\n") {
            "- [${it.appLabel}] ${it.recipientName}-কে (${RiyaRuntimeBridge.formatDhakaClockTime(it.timestampMs)}): \"${it.messageText}\""
          }
      } else ""
    val todayMsgs = RiyaRuntimeBridge.getTodayPendingOrRecentMessages(todayOnly = true)
    if (todayMsgs.isNotEmpty()) {
      return "$todayReport$sentNote"
    }
    val acc = RiyaAccessibilityService.instance
      ?: return if (callsNote.isNotBlank() || sentNote.isNotBlank()) "$todayReport$sentNote" else "Accessibility চালু নেই বস"
    acc.global("notifications")
    Thread.sleep(500L)
    val notes = acc.readScreen()
    acc.global("back")
    return if (notes.isNotBlank() && !notes.startsWith("স্ক্রিনে পড়ার মতো")) {
      "আজকের নোটিফিকেশন বারে যা পাওয়া গেছে:$callsNote\n$notes$sentNote"
    } else {
      "$todayReport$sentNote"
    }
  }

  private fun replyToIncomingMessage(approve: Boolean, customReply: String?): String {
    RiyaRuntimeBridge.pruneExpiredPendingMessages()
    val pending =
      RiyaRuntimeBridge.pendingMessages.value.firstOrNull {
        it.status == IncomingReplyStatus.PENDING_PERMISSION
      } ?: return "এই মুহূর্তে রিপ্লাই দেওয়ার মতো কোনো অপেক্ষমাণ মেসেজ নেই বস।"

    if (!approve) {
      RiyaRuntimeBridge.updateIncomingMessageStatus(pending.eventKey, IncomingReplyStatus.DISMISSED)
      return "ঠিক আছে বস, ${pending.appLabel}-এর মেসেজটির রিপ্লাই বাতিল করা হয়েছে।"
    }
    ReplyPolicyScheduler.syncFromStore(ctx)
    val limitMax = ReplyPolicyScheduler.currentLimitMax(ctx)
    if (!ReplyPolicyScheduler.canSendReply(limitMax)) {
      return "বস, তোমার নির্ধারিত Reply Limit ($limitMax/$limitMax) পূর্ণ হয়েছে — Reset বা Unlimited না করলে উত্তর পাঠানো যাবে না।"
    }
    val sentText = (customReply ?: pending.suggestedReply).trim()
    val ok =
      RiyaNotificationListenerService.sendApprovedReply(
        ctx,
        pending.eventKey,
        sentText,
      )
    if (ok) {
      ReplyPolicyScheduler.tryConsumeAndPersist(ctx, limitMax)
    }
    return if (ok) {
      "${pending.appLabel}-এ ${pending.senderName}-কে আমি ঠিক এই মেসেজটি লিখে পাঠিয়েছি: \"$sentText\"। বসকে হুবহু বলে দাও যে কী লিখে পাঠিয়েছো।"
    } else {
      "${pending.appLabel}-এ ${pending.senderName}-কে উত্তর পাঠানো যায়নি বস, অ্যাক্সেসিবিলিটি বা অ্যাপ স্ক্রিন পরীক্ষা করো।"
    }
  }

  private fun nowText(): String = LxrCompanionAgent.formatBangladeshFullClock()

  private fun webSearch(q: String): String {
    if (q.isBlank()) return "কী সার্চ করবো বুঝলাম না"
    RiyaState.status.value = "সার্চ করছি বস…"
    val report = LxrResearchEngine.research(ctx, q, preferredEngine = "auto")
    return if (report.sources.isNotEmpty() || !report.summaryBn.startsWith("দুঃখিত")) {
      report.summaryBn
    } else {
      RiyaState.addLog("সার্চ ব্যর্থ: ${report.engineStatuses.joinToString(", ")}")
      report.summaryBn
    }
  }

  private fun ddgSearch(q: String): String {
    return try {
      val req =
        Request.Builder()
          .url("https://html.duckduckgo.com/html/?q=" + Uri.encode(q))
          .header(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36",
          )
          .build()
      val http = client.newBuilder().readTimeout(10, TimeUnit.SECONDS).build()
      val html = http.newCall(req).execute().use { it.body?.string() ?: "" }
      val re =
        Regex(
          """class="result__a"[^>]*>(.*?)</a>[\s\S]*?class="result__snippet"[^>]*>(.*?)</a>""",
          RegexOption.DOT_MATCHES_ALL,
        )
      fun clean(x: String) =
        x.replace(Regex("<[^>]+>"), "")
          .replace("&amp;", "&")
          .replace("&quot;", "\"")
          .replace("&#x27;", "'")
          .replace("&nbsp;", " ")
          .trim()
      val items =
        re.findAll(html).take(5).map { clean(it.groupValues[1]) + " — " + clean(it.groupValues[2]) }.toList()
      if (items.isEmpty()) "" else items.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n")
    } catch (_: Exception) {
      ""
    }
  }

  private fun playYoutube(q: String): String {
    val cleanQ = q.trim()
    val nowMs = System.currentTimeMillis()
    val ageMs =
      if (lastExplicitBossUtteranceAtMs > 0L) (nowMs - lastExplicitBossUtteranceAtMs).coerceAtLeast(0L)
      else Long.MAX_VALUE
    val ytGate =
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = if (cleanQ.isNotBlank()) "YouTube $cleanQ" else "YouTube",
        latestBossUtterance = lastExplicitBossUtterance,
        utteranceAgeMs = ageMs,
        isSystemPromptTurn = lastTurnWasSyntheticPrompt,
      )
    if (!ytGate.allowed) {
      RiyaState.addLog("🛡️ YouTube খোলা ব্লকড ($cleanQ): ${ytGate.reasonBn}")
      return "[ব্লকড — বসের কমান্ড ছাড়া YouTube খোলা নিষিদ্ধ]: ${ytGate.reasonBn}"
    }
    val acc = RiyaAccessibilityService.instance ?: return "Accessibility চালু নেই বস"
    // If YouTube is already open (e.g., playing 1st song), navigate back from active player before firing 2nd search
    if (acc.rootInActiveWindow?.packageName?.toString() == "com.google.android.youtube") {
      acc.global("back")
      Thread.sleep(LxrTimingConfig.TOOL_YOUTUBE_RETRY_STEP_MS)
    }
    val i =
      Intent(Intent.ACTION_SEARCH)
        .setPackage("com.google.android.youtube")
        .putExtra("query", q)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val launchedNative = LxrAppDiscoveryEngine.launchActivitySafely(ctx, acc, i)
    if (!launchedNative) {
      LxrAppDiscoveryEngine.launchActivitySafely(
        ctx,
        acc,
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)),
          )
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
      )
    }
    // Event-driven fast settle wait instead of fixed 3.5s sleep
    repeat(8) {
      Thread.sleep(LxrTimingConfig.TOOL_YOUTUBE_RETRY_STEP_MS)
      if (acc.rootInActiveWindow?.packageName?.toString() == "com.google.android.youtube") {
        if (LockVaultManager.isAppLockScreenShowing(acc)) {
          LockVaultManager.unlockAppLockIfPresent(ctx, acc)
          Thread.sleep(LxrTimingConfig.TOOL_POST_OPEN_APP_WAIT_MS)
        }
        if (acc.clickFirstVideo(query = q)) {
          RiyaState.markTaskCompleted("YouTube-এ '$q' চালু করা হয়েছে।", "")
          return "YouTube-এ '$q' প্লে করে দিয়েছি বস।"
        }
      }
    }
    repeat(6) {
      if (acc.clickFirstVideo(query = q)) {
        RiyaState.markTaskCompleted(
          "YouTube-এ '$q' চালু করা হয়েছে।",
          "",
        )
        return "YouTube-এ '$q' প্লে করে দিয়েছি বস।"
      }
      Thread.sleep(LxrTimingConfig.TOOL_YOUTUBE_RETRY_STEP_MS)
    }
    acc.tapFallback()
    return "'$q' চালানো হচ্ছে বস"
  }

  private fun mediaControl(a: String): String {
    val code =
      when (a) {
        "pause" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
        "play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
        "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
        "previous" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
        else -> return "unknown"
      }
    am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
    return "হয়েছে, বস! মিডিয়া কমান্ড সম্পন্ন।"
  }

  private fun createAudioTrackInstance(): AudioTrack? =
    try {
      val usage =
        LiveSessionConfigBuilder.resolveOutputAudioUsage(
          usingBtAudio = usingBtAudio,
          isBtCommOutputVerified = RiyaState.isBtCommOutputVerified.value,
          hasWiredOrA2dpHeadset = hasWiredOrA2dpOutputDevice(),
        )
      val minAudioBuf =
        AudioTrack.getMinBufferSize(
          24000,
          AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        )
      playbackSpeed = Store.voiceSpeed(ctx)
      val bufMultiplier = activeTimingProfile().audioTrackBufferMultiplier.coerceAtLeast(4)
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setSampleRate(24000)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(maxOf(minAudioBuf * bufMultiplier, 32_768))
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
        .also {
          if (usage == AudioAttributes.USAGE_VOICE_COMMUNICATION && Build.VERSION.SDK_INT >= 23) {
            findBluetoothOutputDevice()?.let { btOut -> runCatching { it.setPreferredDevice(btOut) } }
          }
          try {
            it.setVolume(AudioTrack.getMaxVolume())
          } catch (_: Throwable) {}
          try {
            val pitch = Store.effectiveVoicePitch(ctx)
            it.playbackParams = PlaybackParams().setSpeed(playbackSpeed).setPitch(pitch)
          } catch (_: Throwable) {}
          try {
            it.play()
          } catch (_: Throwable) {}
        }
    } catch (_: Throwable) {
      null
    }

  private fun ensureWritableTrackLocked(): AudioTrack? =
    synchronized(trackLock) {
      val cur = track
      if (cur != null && cur.state == AudioTrack.STATE_INITIALIZED) {
        cur
      } else {
        runCatching { cur?.release() }
        val fresh = createAudioTrackInstance()
        track = fresh
        fresh
      }
    }

  private fun rebuildWritableTrackLocked(): AudioTrack? =
    synchronized(trackLock) {
      runCatching { track?.pause() }
      runCatching { track?.flush() }
      runCatching { track?.stop() }
      runCatching { track?.release() }
      track = null
      totalSpeakerFramesWritten = 0L
      speakerHeadBaseFrames = 0L
      lastAudibleEndFrame = 0L
      val fresh = createAudioTrackInstance()
      track = fresh
      fresh
    }

  private fun initTrack() {
    val t = createAudioTrackInstance()
    synchronized(trackLock) {
      totalSpeakerFramesWritten = 0L
      speakerHeadBaseFrames = 0L
      lastAudibleEndFrame = 0L
      track = t
    }
  }

  private fun createBestAudioRecord(minBuf: Int): AudioRecord {
    val minRecBytes = activeTimingProfile().minAudioRecordBufferBytes
    val sources =
      if (usingBtAudio) {
        listOf(MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.MIC)
      } else {
        // VOICE_RECOGNITION disables Infinix/MediaTek VoIP close-talk attenuation on built-in Phone Mic!
        listOf(
          MediaRecorder.AudioSource.VOICE_RECOGNITION,
          MediaRecorder.AudioSource.MIC,
          MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        )
      }
    var lastCreated: AudioRecord? = null
    for (src in sources) {
      try {
        val candidate =
          AudioRecord(
            src,
            16000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, minRecBytes),
          )
        if (candidate.state == AudioRecord.STATE_INITIALIZED) {
          return candidate
        }
        candidate.release()
      } catch (_: Throwable) {}
    }
    return lastCreated
      ?: AudioRecord(
        MediaRecorder.AudioSource.MIC,
        16000,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        maxOf(minBuf, minRecBytes),
      )
  }

  private fun startMic() {
    val min =
      AudioRecord.getMinBufferSize(
        16000,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    val r = createBestAudioRecord(min)
    if (usingBtAudio && !btMicFallbackToPhoneMic) {
      findBluetoothInputDevice()?.let { r.setPreferredDevice(it) }
    } else {
      findBuiltInMicDevice()?.let { r.setPreferredDevice(it) }
    }
    hasHwAec = false
    if (AcousticEchoCanceler.isAvailable()) {
      try {
        val aec = AcousticEchoCanceler.create(r.audioSessionId)
        if (aec != null) {
          aec.enabled = true
          hasHwAec = aec.enabled
        }
      } catch (_: Throwable) {}
    }
    // Skip platform NoiseSuppressor & AGC on BT audio: LxrAudioNoiseSuppressor preserves faint headset speech without pumping/attenuation.
    synchronized(recLock) {
      rec = r
    }
    micNoiseSuppressor.reset()
    try {
      r.startRecording()
      if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        Thread.sleep(40L)
        r.startRecording()
      }
      if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
        LxrVoiceStartupTracer.markT3MicStarted()
      }
    } catch (_: Throwable) {}
    val t =
      Thread {
        try {
          val initProfile = activeTimingProfile()
          val chunkBytes = initProfile.micChunkBytes.coerceIn(640, 6400)
          val buf = ByteArray(chunkBytes) // 1600B (~50ms @ 16kHz PCM-16 mono) matching unified ultra-fast config
          val zeroSilence = ByteArray(chunkBytes)
          var lastVoiceMs = 0L
          var silentFrameCounter = 0
          var consecutiveLoudMicChunks = 0
          var bossActiveSpeechThisTurn = false
          var sentSpeechChunksThisTurn = 0
          val preRollRing = ArrayDeque<ByteArray>(5)
          val bargeVerifyStream = java.io.ByteArrayOutputStream()

          // Voice Match 3-step speaker gate state: 0=IDLE, 1=COLLECTING_ONSET, 2=ALLOWED_BOSS, 3=REJECTED_OTHER
          var gateState = 0
          val onsetChunks = ArrayList<ByteArray>(24)
          val rejectedRing = ArrayDeque<ByteArray>(8)
          val verifyStream = java.io.ByteArrayOutputStream()
          var consecutiveRejects = 0
          var rejectedSpeechChunks = 0
          var lastBossVerifiedAtMs = 0L
          var lastVmRefreshAt = 0L
          var voiceMatchActive = VoiceMatchManager.isActiveGateReady(ctx)
          var vmProfile = if (voiceMatchActive) VoiceMatchManager.loadProfile(ctx) else null
          var vmSensitivity = Store.voiceMatchSensitivity(ctx)
          if (voiceMatchActive) {
            RiyaState.voiceMatchLiveLabel.value = "🔒 শুধু বসের কণ্ঠ শুনছে"
          } else {
            RiyaState.voiceMatchLiveLabel.value = ""
          }

          fun sendAudioPcm(chunk: ByteArray, len: Int, countAsSpeech: Boolean = false) {
            if (countAsSpeech) {
              sentSpeechChunksThisTurn++
              LxrVoiceStartupTracer.markT5FirstWsAudioSent()
            }
            val d = Base64.encodeToString(chunk, 0, len, Base64.NO_WRAP)
            ws?.send("""{"realtimeInput":{"audio":{"data":"$d","mimeType":"audio/pcm;rate=16000"}}}""")
          }

          // Smooth non-blocking turn enqueue: captures Reply Delay immutably per command in FIFO order
          fun markSmoothTurnBoundary(delayOpt: ReplyDelayOption) {
            val d = delayOpt.voiceDelayMs
            val nowBoundary = System.currentTimeMillis()
            pendingVoiceDelayUntilMs = if (d > 0L) nowBoundary + d else 0L
            voiceQueue.enqueueCommand(
              rawText = "[VOICE_TURN]",
              source = "VOICE",
              capturedDelayMs = d,
              speechEndedAtMs = nowBoundary,
            )
            suppressStaleUntilMs = 0L
          }

          var recReadFailures = 0
          var btDeadReadCount = 0
          var wasMicMutedInLoop = RiyaState.micMuted.value
          var lastSeenUnmuteEpoch = micUnmuteEpoch.get()
          while (!stopped) {
            val activeRec = synchronized(recLock) { rec } ?: break
            if (!LxrVoiceListeningController.shouldCaptureMicAudio(RiyaState.micMuted.value, stopped)) {
              wasMicMutedInLoop = true
              btDeadReadCount = 0
              if (activeRec.state == AudioRecord.STATE_INITIALIZED && activeRec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { activeRec.stop() }
              }
              buf.fill(0)
              lastVoiceMs = 0L
              bossActiveSpeechThisTurn = false
              sentSpeechChunksThisTurn = 0
              consecutiveLoudMicChunks = 0
              lastBossVerifiedAtMs = 0L
              preRollRing.clear()
              bargeVerifyStream.reset()
              if (gateState != 0) {
                gateState = 0
                onsetChunks.clear()
                rejectedRing.clear()
                verifyStream.reset()
                consecutiveRejects = 0
                rejectedSpeechChunks = 0
              }
              if (RiyaState.status.value != LxrVoiceListeningController.MUTED_STATUS_BN) {
                RiyaState.status.value = LxrVoiceListeningController.MUTED_STATUS_BN
              }
              Thread.sleep(60L)
              continue
            }
            val currentUnmuteEpoch = micUnmuteEpoch.get()
            if (wasMicMutedInLoop || currentUnmuteEpoch != lastSeenUnmuteEpoch) {
              wasMicMutedInLoop = false
              btDeadReadCount = 0
              lastSeenUnmuteEpoch = currentUnmuteEpoch
              lastVoiceMs = 0L
              silentFrameCounter = 0
              consecutiveLoudMicChunks = 0
              bossActiveSpeechThisTurn = false
              sentSpeechChunksThisTurn = 0
              lastBossVerifiedAtMs = 0L
              gateState = 0
              onsetChunks.clear()
              rejectedRing.clear()
              preRollRing.clear()
              bargeVerifyStream.reset()
              verifyStream.reset()
              consecutiveRejects = 0
              rejectedSpeechChunks = 0
              micNoiseSuppressor.reset(initialFloor = 38.0)
              if (activeRec.state == AudioRecord.STATE_INITIALIZED) {
                if (activeRec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                  runCatching { activeRec.startRecording() }
                }
                if (usingBtAudio) findBluetoothInputDevice()?.let { activeRec.setPreferredDevice(it) }
                else findBuiltInMicDevice()?.let { activeRec.setPreferredDevice(it) }
                // Drain 1 residual buffer so hardware click/pop after unmuting does not block Boss speech
                runCatching { activeRec.read(buf, 0, buf.size) }
              }
            }
            if (activeRec.state == AudioRecord.STATE_INITIALIZED && activeRec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
              runCatching { activeRec.startRecording() }
            }
            val n =
              try {
                if (activeRec.state == AudioRecord.STATE_INITIALIZED) activeRec.read(buf, 0, buf.size)
                else -1
              } catch (_: Throwable) {
                -1
              }
            if (n < 0) {
              if (stopped) break
              recReadFailures++
              if (recReadFailures > 5) break
              Thread.sleep(180L)
              try {
                val old = synchronized(recLock) { rec }
                runCatching { old?.stop() }
                runCatching { old?.release() }
                val fresh = createBestAudioRecord(min)
                if (usingBtAudio && !btMicFallbackToPhoneMic) findBluetoothInputDevice()?.let { fresh.setPreferredDevice(it) }
                else findBuiltInMicDevice()?.let { fresh.setPreferredDevice(it) }
                if (!RiyaState.micMuted.value) fresh.startRecording()
                synchronized(recLock) { rec = fresh }
              } catch (_: Throwable) {}
              continue
            }
            recReadFailures = 0
            if (n > 0 && !firstMicFrameCapturedThisSession) {
              firstMicFrameCapturedThisSession = true
              LxrVoiceStartupTracer.markT4FirstMicFrame()
            }
            // Detect silent/dead BT SCO mic or stalled Phone mic input and fall back cleanly without breaking BT speaker audio
            if (!RiyaState.micMuted.value) {
              val probeRms = if (n > 0) computeRms16Bit(buf, n) else 0.0
              if (usingBtAudio && !btMicFallbackToPhoneMic) {
                val btDeadThreshold = maxOf(10, 1200 / maxOf(1, chunkBytes / 32))
                if (n == 0 || probeRms < 0.05) {
                  btDeadReadCount++
                  if (btDeadReadCount >= btDeadThreshold) {
                    btDeadReadCount = 0
                    btMicFallbackToPhoneMic = true
                    RiyaState.addLog("ব্লুটুথ মাইক ইনপুট সাড়া দিচ্ছে না — ফোনের মাইকে রিকভার হচ্ছে (ব্লুটুথ সাউন্ড চালু থাকবে)...")
                    runCatching {
                      val old = synchronized(recLock) { rec }
                      runCatching { old?.stop() }
                      runCatching { old?.release() }
                      val fallbackRec =
                        AudioRecord(
                          MediaRecorder.AudioSource.VOICE_RECOGNITION,
                          16000,
                          AudioFormat.CHANNEL_IN_MONO,
                          AudioFormat.ENCODING_PCM_16BIT,
                          maxOf(min, initProfile.minAudioRecordBufferBytes),
                        )
                      findBuiltInMicDevice()?.let { fallbackRec.setPreferredDevice(it) }
                      fallbackRec.startRecording()
                      synchronized(recLock) { rec = fallbackRec }
                      RiyaState.connectedAudioDevice.value = "Phone Mic + BT Audio"
                    }
                    continue
                  }
                } else {
                  btDeadReadCount = 0
                }
              } else if (!usingBtAudio && !phoneMicFallbackDone) {
                if (n == 0 || probeRms < 0.001) {
                  btDeadReadCount++
                  if (btDeadReadCount >= 15) {
                    btDeadReadCount = 0
                    phoneMicFallbackDone = true
                    runCatching {
                      val old = synchronized(recLock) { rec }
                      runCatching { old?.stop() }
                      runCatching { old?.release() }
                      val fallbackRec =
                        AudioRecord(
                          MediaRecorder.AudioSource.MIC,
                          16000,
                          AudioFormat.CHANNEL_IN_MONO,
                          AudioFormat.ENCODING_PCM_16BIT,
                          maxOf(min, initProfile.minAudioRecordBufferBytes),
                        )
                      findBuiltInMicDevice()?.let { fallbackRec.setPreferredDevice(it) }
                      fallbackRec.startRecording()
                      synchronized(recLock) { rec = fallbackRec }
                    }
                    continue
                  }
                } else {
                  btDeadReadCount = 0
                }
              } else {
                btDeadReadCount = 0
              }
            } else {
              btDeadReadCount = 0
            }
            if (n > 0 && ready && !stopped && (ws?.queueSize() ?: 0L) < 48_000L) {
              val now = System.currentTimeMillis()
              if (now - lastVmRefreshAt > 400L) {
                lastVmRefreshAt = now
                val newActive = VoiceMatchManager.isActiveGateReady(ctx)
                if (newActive != voiceMatchActive) {
                  voiceMatchActive = newActive
                  gateState = 0
                  onsetChunks.clear()
                  verifyStream.reset()
                  consecutiveRejects = 0
                  rejectedSpeechChunks = 0
                  RiyaState.voiceMatchLiveLabel.value =
                    if (newActive) "🔒 শুধু বসের কণ্ঠ শুনছে" else ""
                }
                if (voiceMatchActive) {
                  vmProfile = VoiceMatchManager.loadProfile(ctx)
                  vmSensitivity = Store.voiceMatchSensitivity(ctx)
                }
              }

              val rawRms = computeRms16Bit(buf, n)
              LxrLipSyncEngine.onUserMicRms(rawRms, RiyaState.micMuted.value, now)
              val whisperBoostOn = Store.whisperBoost(ctx)

              val activeTrack = track
              val head =
                if (activeTrack != null && activeTrack.state == AudioTrack.STATE_INITIALIZED) {
                  runCatching { activeTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(0L)
                } else {
                  0L
                }
              if (head != lastObservedPlaybackHeadFrames || lastObservedPlaybackHeadMoveMs == 0L) {
                lastObservedPlaybackHeadFrames = head
                lastObservedPlaybackHeadMoveMs = now
              }
              val trackPlaying =
                activeTrack != null &&
                  activeTrack.state == AudioTrack.STATE_INITIALIZED &&
                  activeTrack.playState == AudioTrack.PLAYSTATE_PLAYING
              val speakerSpeakingGuardNow =
                AudioEchoGuard.isPlaybackHeadStillSpeaking(
                  isPlaying = trackPlaying,
                  playbackHeadFrames = head,
                  lastAudibleEndFrame = lastAudibleEndFrame,
                  lastSpeakerWriteMs = lastSpeakerWriteMs,
                  nowMs = now,
                  activeTurnHasStartedOutput = activeTurnHasStartedOutput,
                  lastHeadAdvanceMs = lastObservedPlaybackHeadMoveMs,
                ) || pendingAudioChunks.get() > 0
              val ttsSpeakingNow = RiyaVoiceManager.isActivelySpeaking()
              if (speakerSpeakingGuardNow || ttsSpeakingNow) {
                lastAudibleStopMs = now
              } else if (rawRms < 6000.0) {
                lastSpeakerOutputRms *= 0.85
              }

              val directThreshold =
                if (usingBtAudio) maxOf(4200.0, lastSpeakerOutputRms * 1.85)
                else maxOf(7800.0, lastSpeakerOutputRms * 1.95)
              val directRatioNow = if (usingBtAudio) 1.85 else 1.95
              val requiredLoudChunks = if (usingBtAudio) 5 else 4
              if ((speakerSpeakingGuardNow || ttsSpeakingNow) && rawRms >= directThreshold) {
                consecutiveLoudMicChunks++
              } else {
                consecutiveLoudMicChunks = 0
              }

              // Fast Voice Match barge-in check so Boss's true voice interrupts cleanly while speaker echo cannot
              var voiceMatchBargeInNow = false
              if (
                (speakerSpeakingGuardNow || ttsSpeakingNow) &&
                  voiceMatchActive &&
                  vmProfile != null &&
                  vmProfile.isComplete &&
                  rawRms >= maxOf(1600.0, lastSpeakerOutputRms * 1.15)
              ) {
                bargeVerifyStream.write(buf, 0, n)
                if (bargeVerifyStream.size() >= 2560) {
                  val res = VoiceMatchEngine.verifyPcmChunk(vmProfile, bargeVerifyStream.toByteArray(), vmSensitivity)
                  if (res?.matched == true) {
                    voiceMatchBargeInNow = true
                    bargeVerifyStream.reset()
                  } else if (bargeVerifyStream.size() >= 5120) {
                    bargeVerifyStream.reset()
                  }
                }
              } else {
                if (bargeVerifyStream.size() > 0) bargeVerifyStream.reset()
              }

              val directLoudBargeIn =
                !voiceMatchActive &&
                  consecutiveLoudMicChunks >= requiredLoudChunks &&
                  rawRms >= directThreshold

              val activeModelProfile = activeTimingProfile()
              val isSoftMuted =
                AudioEchoGuard.shouldMuteMicWithBargeIn(
                  usingBtAudio = usingBtAudio,
                  nowMs = now,
                  micMuteUntilMs = micMuteUntilMs,
                  isSpeakerAudiblyPlayingNow = speakerSpeakingGuardNow,
                  ttsIsSpeaking = ttsSpeakingNow,
                  lastAudibleStopMs = lastAudibleStopMs,
                  rawRms = rawRms,
                  lastSpeakerOutputRms = lastSpeakerOutputRms,
                  voiceMatchBargeIn = voiceMatchBargeInNow,
                  consecutiveLoudChunks = if (directLoudBargeIn) consecutiveLoudMicChunks else 0,
                  phoneTailHoldMs = activeModelProfile.phoneTailHoldMs,
                  minDirectBargeInRms = directThreshold,
                  directRatio = directRatioNow,
                )

              if (
                !isSoftMuted &&
                  (speakerSpeakingGuardNow || ttsSpeakingNow) &&
                  (voiceMatchBargeInNow || directLoudBargeIn)
              ) {
                // Genuine Boss interruption mid-speech: flush playback cleanly so LxR listens immediately
                saveInterruptedSpeechCheckpoint("barge_in")
                currentTurnInterruptedByBoss = true
                sentSpeechChunksThisTurn = 0
                suppressStaleUntilMs = now + 2200L
                activeTurnHasStartedOutput = false
                pendingVoiceDelayUntilMs = 0L
                interruptSpeakerForBoss()
                RiyaVoiceManager.stopSpeaking()
              }

              // Capture raw voice frame BEFORE DSP filtering so VoiceMatch compares natural mic timbre
              val vmSampleChunk = if (voiceMatchActive && !isSoftMuted) buf.copyOf(n) else null

              // Apply real-time software DSP Noise Cancellation on BOTH Bluetooth and Phone Mic!
              val dspResult =
                if (isSoftMuted) {
                  val clearPreRollForActiveAudio = speakerSpeakingGuardNow || ttsSpeakingNow || now < micMuteUntilMs
                  buf.fill(0, 0, n)
                  lastVoiceMs = 0L
                  bossActiveSpeechThisTurn = false
                  sentSpeechChunksThisTurn = 0
                  if (clearPreRollForActiveAudio) {
                    preRollRing.clear()
                  }
                  LxrAudioNoiseSuppressor.FrameResult(0.0, 45.0, false)
                } else {
                  micNoiseSuppressor.processFrameInPlace(
                    pcm = buf,
                    len = n,
                    bluetoothMode = usingBtAudio,
                    whisperBoostOn = whisperBoostOn,
                  )
                }

              val hasSpeech = !isSoftMuted && dspResult.isSpeechActive
              val isTurnOnset = hasSpeech && !bossActiveSpeechThisTurn
              if (hasSpeech) {
                bossActiveSpeechThisTurn = true
                lastVoiceMs = now
                lastBossTurnAtMs = now
                lastBossSpeechDetectedMs = now
                proactiveCountInStretch = 0
              } else if (!isSoftMuted && !bossActiveSpeechThisTurn) {
                if (preRollRing.size >= 5) preRollRing.removeFirst()
                preRollRing.addLast(buf.copyOf(n))
              }

              val delayOpt = ReplyDelayOption.fromSeconds(RiyaState.replyDelaySeconds.value)
              val currentFlushMs = activeModelProfile.endOfTurnFlushMs(delayOpt)
              val currentHangoverMs = activeModelProfile.hangoverMs(delayOpt)
              val turnSilenceWindowMs = maxOf(currentHangoverMs + 140L, currentFlushMs)
              val withinHangover = !isSoftMuted && lastVoiceMs > 0L && (now - lastVoiceMs) <= currentHangoverMs
              val withinEndOfTurnSilence =
                !isSoftMuted && bossActiveSpeechThisTurn && !withinHangover && lastVoiceMs > 0L && (now - lastVoiceMs) <= turnSilenceWindowMs
              val withinVmPauseGrace =
                voiceMatchActive && gateState == 1 && !isSoftMuted && lastVoiceMs > 0L && (now - lastVoiceMs) <= 650L
              silentFrameCounter = if (isSoftMuted || !withinHangover) (silentFrameCounter + 1) else 0
              val lowNet = Store.lowNetFastMode(ctx) && isSlowNetwork()

              // Smooth continuous 40ms PCM streaming like Riya-AI v1.0.0 (never drops clock or kills VAD with audioStreamEnd:true)
              val justEndedTurn =
                !isSoftMuted && bossActiveSpeechThisTurn && lastVoiceMs > 0L && (now - lastVoiceMs) > turnSilenceWindowMs

              val activeProfile = vmProfile
              if (!voiceMatchActive || activeProfile == null || !activeProfile.isComplete) {
                if (justEndedTurn) {
                  bossActiveSpeechThisTurn = false
                  silentFrameCounter = 1
                  lastTurnSpeechChunks = sentSpeechChunksThisTurn
                  if (!NetworkStabilityGuard.shouldIgnoreEmptyTurnFlush(sentSpeechChunksThisTurn)) {
                    markSmoothTurnBoundary(delayOpt)
                    waitingServerReply = true
                    RiyaState.waitingForReply.value = true
                    lastBossTurnAtMs = now
                  }
                  sentSpeechChunksThisTurn = 0
                  sendAudioPcm(zeroSilence, n.coerceAtMost(zeroSilence.size))
                } else if (withinHangover) {
                  if (isTurnOnset && preRollRing.isNotEmpty()) {
                    for (pre in preRollRing) sendAudioPcm(pre, pre.size, countAsSpeech = true)
                    preRollRing.clear()
                  }
                  sendAudioPcm(buf, n, countAsSpeech = true)
                } else if (!lowNet || withinEndOfTurnSilence || silentFrameCounter % 3 == 0) {
                  // Stream continuous silence frames like Riya-AI v1.0.0 so server VAD clock advances smoothly at 1.0x
                  sendAudioPcm(zeroSilence, n.coerceAtMost(zeroSilence.size))
                }
              } else {
                if (justEndedTurn) {
                  if (gateState == 1 && onsetChunks.isNotEmpty() && verifyStream.size() >= 1920) {
                    val quickRes = VoiceMatchEngine.verifyPcmChunk(activeProfile, verifyStream.toByteArray(), vmSensitivity)
                    if (quickRes != null && quickRes.matched) {
                      lastBossVerifiedAtMs = now
                      for (pendingChunk in onsetChunks) {
                        sendAudioPcm(pendingChunk, pendingChunk.size, countAsSpeech = true)
                      }
                    }
                  }
                  bossActiveSpeechThisTurn = false
                  silentFrameCounter = 1
                  lastTurnSpeechChunks = sentSpeechChunksThisTurn
                  if (!NetworkStabilityGuard.shouldIgnoreEmptyTurnFlush(sentSpeechChunksThisTurn)) {
                    markSmoothTurnBoundary(delayOpt)
                    waitingServerReply = true
                    RiyaState.waitingForReply.value = true
                    lastBossTurnAtMs = now
                  }
                  sentSpeechChunksThisTurn = 0
                  sendAudioPcm(zeroSilence, n.coerceAtMost(zeroSilence.size))
                  if (gateState != 0) {
                    gateState = 0
                    onsetChunks.clear()
                    rejectedRing.clear()
                    verifyStream.reset()
                    consecutiveRejects = 0
                    rejectedSpeechChunks = 0
                    RiyaState.voiceMatchLiveLabel.value = "🔒 শুধু বসের কণ্ঠ শুনছে"
                  }
                } else if (isSoftMuted || (!withinHangover && !withinVmPauseGrace)) {
                  if (gateState == 1 && !isSoftMuted && onsetChunks.isNotEmpty() && verifyStream.size() >= 1920) {
                    val quickRes = VoiceMatchEngine.verifyPcmChunk(activeProfile, verifyStream.toByteArray(), vmSensitivity)
                    if (quickRes != null && quickRes.matched) {
                      lastBossVerifiedAtMs = now
                      for (pendingChunk in onsetChunks) {
                        sendAudioPcm(pendingChunk, pendingChunk.size, countAsSpeech = true)
                      }
                    }
                  }
                  if (gateState != 0) {
                    gateState = 0
                    onsetChunks.clear()
                    rejectedRing.clear()
                    verifyStream.reset()
                    consecutiveRejects = 0
                    rejectedSpeechChunks = 0
                    RiyaState.voiceMatchLiveLabel.value = "🔒 শুধু বসের কণ্ঠ শুনছে"
                  }
                  if (!lowNet || withinEndOfTurnSilence || silentFrameCounter % 3 == 0) {
                    sendAudioPcm(zeroSilence, n.coerceAtMost(zeroSilence.size))
                  }
                } else if (!withinHangover && withinVmPauseGrace) {
                  // Keep gateState == 1 intact across short intra-word pauses so slow speech isn't dropped
                  if (!lowNet || silentFrameCounter % 2 == 0) {
                    sendAudioPcm(zeroSilence, n.coerceAtMost(zeroSilence.size))
                  }
                } else {
                  val sendChunk = buf.copyOf(n)
                  val minOnset =
                    if (delayOpt == ReplyDelayOption.INSTANT) 2
                    else vmSensitivity.onsetMinChunks
                  val rejectAt = vmSensitivity.rejectAfterChunks
                  val bossGraceMs =
                    if (delayOpt == ReplyDelayOption.INSTANT) 20_000L
                    else 12_000L
                  // Boss session grace window: follow-up words pass smoothly without re-stalling
                  if (gateState == 0 && lastBossVerifiedAtMs > 0L && (now - lastBossVerifiedAtMs) <= bossGraceMs) {
                    gateState = 2
                    consecutiveRejects = 0
                    verifyStream.reset()
                  }
                  when (gateState) {
                    0, 1 -> {
                      gateState = 1
                      onsetChunks.add(sendChunk)
                      if (vmSampleChunk != null && hasSpeech) {
                        verifyStream.write(vmSampleChunk)
                      }
                      if (onsetChunks.size >= minOnset && verifyStream.size() >= 2400) {
                        val res =
                          VoiceMatchEngine.verifyPcmChunk(
                            activeProfile,
                            verifyStream.toByteArray(),
                            vmSensitivity,
                          )
                        if (res != null && res.matched) {
                          gateState = 2
                          lastBossVerifiedAtMs = now
                          consecutiveRejects = 0
                          verifyStream.reset()
                          RiyaState.voiceMatchLiveLabel.value =
                            "🔓 বস ভয়েস মিলেছে (${res.confidencePercent}%)"
                          for (pendingChunk in onsetChunks) {
                            sendAudioPcm(pendingChunk, pendingChunk.size, countAsSpeech = true)
                          }
                          onsetChunks.clear()
                        } else if (res != null && !res.matched && onsetChunks.size >= rejectAt) {
                          gateState = 3
                          lastBossVerifiedAtMs = 0L
                          rejectedSpeechChunks = 0
                          rejectedRing.clear()
                          onsetChunks.clear()
                          verifyStream.reset()
                          RiyaState.voiceMatchLiveLabel.value =
                            "🔇 অন্য কণ্ঠ এভোয়েড (${res.confidencePercent}%)"
                        } else if (onsetChunks.size >= 24) {
                          gateState = 0
                          onsetChunks.clear()
                          verifyStream.reset()
                        }
                      } else if (onsetChunks.size >= 24) {
                        gateState = 0
                        onsetChunks.clear()
                        verifyStream.reset()
                      }
                    }
                    2 -> {
                      lastBossVerifiedAtMs = now
                      sendAudioPcm(sendChunk, sendChunk.size, countAsSpeech = true)
                      if (vmSampleChunk != null && hasSpeech) {
                        verifyStream.write(vmSampleChunk)
                      }
                      if (verifyStream.size() >= 25600) {
                        val res =
                          VoiceMatchEngine.verifyPcmChunk(
                            activeProfile,
                            verifyStream.toByteArray(),
                            vmSensitivity,
                          )
                        verifyStream.reset()
                        if (res != null && !res.matched) {
                          consecutiveRejects++
                          if (consecutiveRejects >= 3) {
                            gateState = 3
                            lastBossVerifiedAtMs = 0L
                            rejectedSpeechChunks = 0
                            rejectedRing.clear()
                            RiyaState.voiceMatchLiveLabel.value =
                              "🔇 অন্য কণ্ঠ এভোয়েড (${res.confidencePercent}%)"
                          }
                        } else if (res != null && res.matched) {
                          consecutiveRejects = 0
                          RiyaState.voiceMatchLiveLabel.value =
                            "🔓 বস ভয়েস মিলেছে (${res.confidencePercent}%)"
                        }
                      }
                    }
                    else -> {
                      if (silentFrameCounter % 10 == 0) {
                        sendAudioPcm(zeroSilence, n.coerceAtMost(zeroSilence.size))
                      }
                      if (hasSpeech) {
                        if (rejectedRing.size >= 6) rejectedRing.removeFirst()
                        rejectedRing.addLast(sendChunk)
                      }
                      if (vmSampleChunk != null && hasSpeech) {
                        verifyStream.write(vmSampleChunk)
                        rejectedSpeechChunks++
                      }
                      val retryChunks = (rejectAt - 2).coerceIn(4, 8)
                      if (rejectedSpeechChunks >= retryChunks) {
                        val res =
                          VoiceMatchEngine.verifyPcmChunk(
                            activeProfile,
                            verifyStream.toByteArray(),
                            vmSensitivity,
                          )
                        verifyStream.reset()
                        rejectedSpeechChunks = 0
                        if (res != null && res.matched) {
                          gateState = 2
                          lastBossVerifiedAtMs = now
                          consecutiveRejects = 0
                          RiyaState.voiceMatchLiveLabel.value =
                            "🔓 বস ভয়েস মিলেছে (${res.confidencePercent}%)"
                          for (buffered in rejectedRing) {
                            sendAudioPcm(buffered, buffered.size, countAsSpeech = true)
                          }
                          rejectedRing.clear()
                        } else {
                          rejectedRing.clear()
                          if (res != null) {
                            RiyaState.voiceMatchLiveLabel.value =
                              "🔇 অন্য কণ্ঠ এভোয়েড (${res.confidencePercent}%)"
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        } catch (_: Throwable) {}
      }
    recThread = t
    t.start()
  }

  private fun computeRms16Bit(buf: ByteArray, len: Int): Double {
    var sumSq = 0.0
    var count = 0
    var i = 0
    while (i + 1 < len) {
      val sample = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toDouble()
      sumSq += sample * sample
      count++
      i += 2
    }
    return if (count > 0) sqrt(sumSq / count) else 0.0
  }

  private fun scaleBuffer(buf: ByteArray, len: Int, factor: Double) {
    var i = 0
    while (i + 1 < len) {
      val raw = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toDouble()
      val scaled = (raw * factor).toInt().coerceIn(-32768, 32767)
      buf[i] = (scaled and 0xFF).toByte()
      buf[i + 1] = ((scaled ushr 8) and 0xFF).toByte()
      i += 2
    }
  }


  fun sendText(t: String) {
    if (stopped) return
    val delayMs = ReplyDelayOption.fromSeconds(RiyaState.replyDelaySeconds.value).voiceDelayMs
    val nowMs = System.currentTimeMillis()
    val enq =
      voiceQueue.enqueueCommand(
        rawText = t,
        source = "TEXT",
        capturedDelayMs = delayMs,
        speechEndedAtMs = nowMs,
      )
    if (!enq.accepted) return
    suppressStaleUntilMs = 0L
    lastBossTurnAtMs = nowMs
    proactiveCountInStretch = 0
    if (t.isNotBlank() && !LxrSpeechTranscriptSanitizer.isAmbiguousNoiseFragment(t)) {
      lastExplicitBossUtterance = t.trim()
      lastExplicitBossUtteranceAtMs = nowMs
      lastTurnWasSyntheticPrompt = false
    }
    pendingVoiceDelayUntilMs = if (delayMs > 0L) nowMs + delayMs else 0L
    RiyaState.addLog("বস: $t")
    Store.remember(ctx, "Boss(text): $t")
    try {
      val payload =
        JSONObject()
          .put(
            "clientContent",
            JSONObject()
              .put(
                "turns",
                JSONArray()
                  .put(
                    JSONObject()
                      .put("role", "user")
                      .put("parts", JSONArray().put(JSONObject().put("text", t)))
                  ),
              )
              .put("turnComplete", true),
          )
      ws?.send(payload.toString())
    } catch (_: Throwable) {}
  }

  fun sendCameraInlineSnapshot(
    jpeg: ByteArray,
    instructionPrompt: String,
    triggerReply: Boolean = false,
  ): Boolean {
    if (!ready || stopped || jpeg.isEmpty()) return false
    return try {
      val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
      val parts =
        JSONArray()
          .put(
            JSONObject()
              .put(
                "inlineData",
                JSONObject()
                  .put("mimeType", "image/jpeg")
                  .put("data", b64),
              )
          )
          .put(JSONObject().put("text", instructionPrompt))
      val payload =
        JSONObject()
          .put(
            "clientContent",
            JSONObject()
              .put(
                "turns",
                JSONArray()
                  .put(
                    JSONObject()
                      .put("role", "user")
                      .put("parts", parts),
                  ),
              )
              .put("turnComplete", triggerReply),
          )
      ws?.send(payload.toString()) == true
    } catch (_: Throwable) {
      false
    }
  }

  fun notifyCameraActive(
    active: Boolean,
    isFrontCamera: Boolean = RiyaState.useFrontCamera.value,
    proactiveCuriosity: Boolean = false,
    faceDetected: Boolean = false,
  ) {
    if (!ready || stopped) return
    suppressStaleUntilMs = 0L
    if (!active) {
      try {
        val payload =
          JSONObject()
            .put(
              "clientContent",
              JSONObject()
                .put(
                  "turns",
                  JSONArray()
                    .put(
                      JSONObject()
                        .put("role", "user")
                        .put(
                          "parts",
                          JSONArray()
                            .put(
                              JSONObject()
                                .put("text", "[সিস্টেম ভিশন ক্যামেরা বন্ধ]: ক্যামেরা বন্ধ করা হয়েছে, এখন ২৪/৭ স্ক্রিন পর্যবেক্ষণ মোডে থাকো।")
                            ),
                        ),
                    ),
                )
                .put("turnComplete", false),
            )
        ws?.send(payload.toString())
      } catch (_: Throwable) {}
      return
    }

    val snap = LxrCameraVisionEngine.latestSnapshot()
    val ver = LxrCameraVisionGuard.evaluateFrameUsability(snap)
    val jpeg = snap?.jpegBytes
    if (!ver.hasFreshFrame || jpeg == null || jpeg.isEmpty()) {
      // Never tell Gemini "you see Boss" when no verified real JPEG frame has arrived yet!
      return
    }

    val realFace = isFrontCamera && faceDetected && ver.isFaceVisibleNow && ver.isReadableBrightness
    val hint =
      when {
        !ver.isReadableBrightness ->
          "[সিস্টেম ক্যামেরা — অন্ধকার/ঢাকা ফ্রেম]: সংযুক্ত image/jpeg ছবিটি খুব অন্ধকার (${ver.averageLuma}/255)। পরিষ্কার কিছু না দেখলে অনুমান করে কিছু বানাবে না, সত্য বলো।"
        realFace && proactiveCuriosity ->
          "[সিস্টেম ফ্রন্ট ক্যামেরা আসল ছবি নিশ্চিত]: সংযুক্ত image/jpeg ফ্রেমে সত্যিই বসের মুখ শনাক্ত হয়েছে। ছবিটি সরাসরি দেখে চিনে প্রিয় মানুষের মতো মায়া ও কৌতূহল নিয়ে বসের মুড বা ভালো-মন্দ নিয়ে একটি ছোট, আন্তরিক প্রশ্ন করো! ছবিতে যা সত্যিই দেখা যাচ্ছে কেবল সেটাই বলো।"
        isFrontCamera ->
          "[সিস্টেম ফ্রন্ট ক্যামেরা আসল ছবি]: ফ্রন্ট ক্যামেরার তাজা image/jpeg ছবি পাঠানো হলো, তবে স্পষ্ট মুখ ফ্রেমে নিশ্চিত হয়নি। কেবল ছবিতে যা সত্যিই দেখা যাচ্ছে তাই বলো — না দেখে বানিয়ে কিছু বলবে না।"
        else ->
          "[সিস্টেম ব্যাক ক্যামেরা আসল ছবি]: ব্যাক ক্যামেরার তাজা image/jpeg ছবি পাঠানো হলো। কেবল ছবিতে যা সত্যিই দেখা যাচ্ছে তাই বলো।"
      }
    if (realFace && proactiveCuriosity) {
      lastTurnWasSyntheticPrompt = true
    }
    sendCameraInlineSnapshot(
      jpeg = jpeg,
      instructionPrompt = hint,
      triggerReply = realFace && proactiveCuriosity,
    )
  }

  fun sendCameraFrame(jpeg: ByteArray) {
    if (!ready || stopped || jpeg.isEmpty()) return
    if ((ws?.queueSize() ?: 0) > 220_000) return
    try {
      val activeModel = modelOverride ?: Store.model(ctx)
      ws?.send(LxrCameraVisionGuard.buildRealtimeVideoChunkJson(activeModel, jpeg))
    } catch (_: Throwable) {}
  }

  fun sendImage(jpeg: ByteArray) {
    if (!ready || stopped || jpeg.isEmpty()) return
    if ((ws?.queueSize() ?: 0L) > 12_000L) return
    try {
      val activeModel = modelOverride ?: Store.model(ctx)
      ws?.send(LxrCameraVisionGuard.buildRealtimeVideoChunkJson(activeModel, jpeg))
    } catch (_: Throwable) {}
  }
}
