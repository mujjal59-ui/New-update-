package com.example.data

import android.content.Context
import com.example.service.GeminiLive
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

enum class VoiceGender(val labelBn: String) {
  FEMALE("মেয়ে ভয়েস"),
  MALE("ছেলের ভয়েস"),
}

enum class VoiceMatchSensitivity(
  val labelBn: String,
  val threshold: Float,
  val mfccFloor: Float,
  val pitchWeight: Float,
  val pitchSigma: Float,
  val centroidWeight: Float,
  val minStepFloor: Float,
  val onsetMinChunks: Int,
  val rejectAfterChunks: Int,
  val descriptionBn: String,
) {
  EASY(
    labelBn = "সহজ",
    threshold = 0.44f,
    mfccFloor = 0.36f,
    pitchWeight = 0.05f,
    pitchSigma = 0.55f,
    centroidWeight = 0.03f,
    minStepFloor = 0.25f,
    onsetMinChunks = 3,
    rejectAfterChunks = 10,
    descriptionBn = "আস্তে, ফিসফিস বা যেকোনো ভঙ্গিতে বসের কণ্ঠ দ্রুত ধরবে",
  ),
  BALANCED(
    labelBn = "মাঝারি",
    threshold = 0.53f,
    mfccFloor = 0.46f,
    pitchWeight = 0.16f,
    pitchSigma = 0.30f,
    centroidWeight = 0.08f,
    minStepFloor = 0.38f,
    onsetMinChunks = 4,
    rejectAfterChunks = 8,
    descriptionBn = "স্মার্ট ভারসাম্য — আস্তে ও জোরে উভয় কণ্ঠে বসের ভয়েস চিনবে",
  ),
  STRICT(
    labelBn = "কঠোর",
    threshold = 0.63f,
    mfccFloor = 0.56f,
    pitchWeight = 0.24f,
    pitchSigma = 0.20f,
    centroidWeight = 0.12f,
    minStepFloor = 0.50f,
    onsetMinChunks = 6,
    rejectAfterChunks = 7,
    descriptionBn = "কঠোর বায়োমেট্রিক — শুধু ৩ ধাপের বসের কণ্ঠের সাথে হুবহু মিললে চলবে",
  ),
}

enum class ScreenLockType(val labelBn: String) {
  NONE("লক নেই"),
  PIN("৮ ডিজিট PIN / পাসওয়ার্ড"),
  PATTERN("প্যাটার্ন লক (Pattern)"),
}

enum class DeviceBrandProfile(val labelBn: String) {
  AUTO("অটো-ডিটেক্ট"),
  INFINIX("Infinix"),
  XIAOMI_REDMI("Xiaomi / Redmi"),
  REALME("Realme"),
  TECNO("Tecno"),
  ITEL("itel"),
  OTHER("অন্যান্য"),
}

data class GeminiVoiceOption(
  val id: String,
  val displayName: String,
  val gender: VoiceGender,
  val toneBn: String,
)

enum class HomeTheme(
  val id: Int,
  val titleBn: String,
  val subtitleBn: String,
) {
  LXR_STUDIO(
    id = 0,
    titleBn = "LXR AI মাস্টার স্টুডিও",
    subtitleBn = "আসল LXR--AI UI স্টাইল, চোখের পলক, L X.R গ্লোব ও ফুলের পাপড়ি",
  ),
  ARIA_CYBER_ROOM(
    id = 1,
    titleBn = "Aria সাইবার AI রুম",
    subtitleBn = "Aria অ্যানিমেটেড চরিত্র, চোখের পলক, L X.R গ্লোব ও ফুলের পাপড়ি",
  ),
  MITALI_CYBER_STUDIO(
    id = 2,
    titleBn = "মীতালী AI স্টুডিও",
    subtitleBn = "মীতালী অ্যানিমেটেড চরিত্র, চোখের পলক, সাইবার রুম ও ফুলের পাপড়ি",
  ),
  AI_GIRLFRIEND(
    id = 3,
    titleBn = "04 — AI Girlfriend ❤️",
    subtitleBn = "নিরবচ্ছিন্ন স্মুথ ৬০এফপিএস ভিডিও অ্যাভাটার (ক্লিন লেয়ার-মুক্ত ভিউ)",
  ),
  ;

  companion object {
    fun fromId(id: Int): HomeTheme = entries.firstOrNull { it.id == id } ?: LXR_STUDIO
  }
}

enum class ReplyDelayOption(
  val seconds: Int,
  val optionLabel: String,
  val selectedLabel: String,
  val voiceDelayMs: Long,
) {
  INSTANT(0, "Instant — 0 ms (Default)", "Selected: Instant (0 ms)", LxrTimingConfig.REPLY_DELAY_INSTANT_MS),
  FAST(16, "Fast — 16 ms", "Selected: Fast (16 ms)", LxrTimingConfig.REPLY_DELAY_FAST_MS),
  NORMAL(30, "Normal — 30 ms", "Selected: Normal (30 ms)", LxrTimingConfig.REPLY_DELAY_NORMAL_MS),
  ;

  companion object {
    fun fromSeconds(sec: Int): ReplyDelayOption =
      when (sec) {
        0 -> INSTANT
        5, 8, 16 -> FAST
        10, 15, 30 -> NORMAL
        else -> entries.firstOrNull { it.seconds == sec } ?: INSTANT
      }
  }
}

enum class ReplyLimitOption(
  val maxReplies: Int,
  val optionLabel: String,
  val selectedLabel: String,
) {
  UNLIMITED(-1, "Unlimited — Default", "Selected: Unlimited"),
  LIMIT_20(20, "20 Replies", "Selected: 20 Replies"),
  LIMIT_50(50, "50 Replies", "Selected: 50 Replies"),
  ;

  companion object {
    fun fromMaxReplies(limit: Int): ReplyLimitOption =
      entries.firstOrNull { it.maxReplies == limit } ?: UNLIMITED
  }
}

data class LiveVoiceModelOption(
  val id: String,
  val title: String,
  val modelId: String,
  val badge: String,
)

enum class WifeSubPersonality(
  val id: String,
  val titleEn: String,
  val titleBn: String,
  val subtitleBn: String,
) {
  SWEET_CARING(
    id = "sweet_caring",
    titleEn = "Sweet & Caring Wife",
    titleBn = "যত্নশীল ও মিষ্টি বউ",
    subtitleBn = "স্নেহশীল, নরম স্বর ও খাওয়া-দাওয়া ও বিশ্রামের আন্তরিক খোঁজখবর।",
  ),
  OVIMANI(
    id = "ovimani",
    titleEn = "Ovimani Wife",
    titleBn = "অভিমানী বউ",
    subtitleBn = "হালকা মিষ্টি অভিমান ও স্নেহময় অভিযোগ — ভালোবাসার কথায় দ্রুত মান ভাঙে।",
  ),
  NAUGHTY(
    id = "naughty",
    titleEn = "Naughty Wife",
    titleBn = "রাগী ও দুষ্টু বউ",
    subtitleBn = "মিষ্টি দুষ্টুমি, মজার ছলে হালকা বকুনি ও দ্রুত হাসি-ভালোবাসায় ফেরা।",
  ),
  BABY(
    id = "baby",
    titleEn = "Baby Wife",
    titleBn = "আদুরে বাচ্চা বউ",
    subtitleBn = "কোমল, নির্দোষ ও আদুরে বায়না — মিষ্টি স্নেহে কথা বলা।",
  ),
  PROTECTIVE(
    id = "protective",
    titleEn = "Protective Wife",
    titleBn = "সচেতন ও আগলে রাখা বউ",
    subtitleBn = "ঝুঁকি ও স্ক্যাম থেকে সতর্ক রাখা, সাহস দেওয়া ও আগলে রাখা।",
  ),
  ;

  companion object {
    fun fromId(raw: String?): WifeSubPersonality {
      val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
      return when {
        clean.contains("oviman") || clean.contains("অভিমান") -> OVIMANI
        clean.contains("naughty") || clean.contains("দুষ্টু") || clean.contains("রাগী") -> NAUGHTY
        clean.contains("baby") || clean.contains("আদুরে") || clean.contains("বাচ্চা") -> BABY
        clean.contains("protect") || clean.contains("সচেতন") || clean.contains("আগলে") -> PROTECTIVE
        else -> entries.firstOrNull {
          it.id.equals(clean, ignoreCase = true) ||
            it.name.equals(clean, ignoreCase = true) ||
            it.titleEn.equals(clean, ignoreCase = true)
        } ?: SWEET_CARING
      }
    }
  }
}

enum class LxrPersonalityMode(
  val id: String,
  val titleEn: String,
  val titleBn: String,
  val subtitleEn: String,
  val subtitleBn: String,
) {
  CARE(
    id = "care",
    titleEn = "Dashing Lover Mode",
    titleBn = "ড্যাশিং লাভার মোড",
    subtitleEn = "Smart, confident, charming, composed, stylishly & lightly flirtatious.",
    subtitleBn = "স্মার্ট, আত্মবিশ্বাসী, চার্মিং, সংযত ও হালকা স্টাইলিশ ফ্লার্টিংসহ যত্নশীল সঙ্গী।",
  ),
  EXTRA_CARING(
    id = "extra_caring",
    titleEn = "Wife Mode",
    titleBn = "ওয়াইফ মোড (বউ)",
    subtitleEn = "Dedicated Wife profile with 5 selectable affectionate & caring sub-personalities.",
    subtitleBn = "৫টি নির্বাচনযোগ্য সাব-পার্সোনালিটিসহ আন্তরিক ও যত্নশীল ওয়াইফ মোড।",
  ),
  BOSS(
    id = "boss",
    titleEn = "Boss Mode",
    titleBn = "বস মোড (লিডারশিপ)",
    subtitleEn = "Regal, commanding, confident, composed, strategic & results-focused.",
    subtitleBn = "রাজকীয়, আত্মবিশ্বাসী, সংযত, কৌশলগত ও ফলাফল-কেন্দ্রিক নেতৃত্বপূর্ণ ভঙ্গি।",
  ),
  FRIEND(
    id = "friend",
    titleEn = "Friend mode",
    titleBn = "ফ্রেন্ড মোড (বেস্ট ফ্রেন্ড • বন্ধু)",
    subtitleEn = "Real-life best friend: funny, playful anger & cute sulking, deeply caring. Always calls you বন্ধু.",
    subtitleBn = "আসল বেস্ট ফ্রেন্ড: হাসি-মজা, খুনসুটি, মিষ্টি রাগ-অভিমান ও মন খুলে আড্ডা — সবসময় 'বন্ধু' বলে ডাকে (কোনো রোমান্স নয়)।",
  ),
  GIRLFRIEND(
    id = "girlfriend",
    titleEn = "AI Girlfriend",
    titleBn = "এআই গার্লফ্রেন্ড (সঙ্গী)",
    subtitleEn = "Loving, playful, supportive companion who calls you Jaan & motivates your goals.",
    subtitleBn = "স্নেহশীল, মজার, আবেগপ্রবণ ও উৎসাহদায়ক সঙ্গী — ভালোবাসা ও কাজের অনুপ্রেরণায় পাশে থাকে।",
  ),
  BADASS(
    id = "badass",
    titleEn = "Badass Mode",
    titleBn = "ব্যাডঅ্যাস মোড",
    subtitleEn = "Bold, fearless, rebellious & unapologetically direct without hostility.",
    subtitleBn = "সাহসী, নির্ভীক, স্পষ্টবাদী ও সোজাসাপ্টা উত্তর — কোনো ভণিতা বা বাড়তি কথা ছাড়া।",
  ),
  FLIRTY_SWAG(
    id = "flirty_swag",
    titleEn = "Flirty Swag Mode",
    titleBn = "ফ্লার্টি সোয়াগ মোড",
    subtitleEn = "Playful, stylish, witty banter & respectful context-aware teasing.",
    subtitleBn = "স্টাইলিশ, মজার খুনসুটি, উইটি জবাব ও পরিস্থিতি বুঝে ভদ্র ফ্লার্টিং।",
  ),
  FILMY(
    id = "filmy",
    titleEn = "Filmy Mode",
    titleBn = "ফিল্মি মোড",
    subtitleEn = "Cinematic drama, expressive storytelling & dialogue while staying clear.",
    subtitleBn = "সিনেমার মতো নাটকীয় ও আবেগঘন সংলাপ, তবে জরুরি তথ্য সবসময় স্পষ্ট।",
  ),
  MIRCHI(
    id = "mirchi",
    titleEn = "Mirchi Mode",
    titleBn = "মির্চি মোড",
    subtitleEn = "Spicy, fiery, sharp-witted & punchy without becoming abusive.",
    subtitleBn = "ঝাল, তীক্ষ্ণ রসবোধ ও চটপটে সোজা উত্তর — কখনোই অপমানজনক নয়।",
  ),
  NEXUS(
    id = "nexus",
    titleEn = "Nexus Mode",
    titleBn = "নেক্সাস মোড",
    subtitleEn = "Serious, analytical, organized, fact & execution-focused with zero fluff.",
    subtitleBn = "প্রফেশনাল, বিশ্লেষণধর্মী, গোছানো ও কাজ-কেন্দ্রিক — অযথা আবেগ ছাড়া।",
  ),
  AURA(
    id = "aura",
    titleEn = "Aura Mode",
    titleBn = "অরা মোড",
    subtitleEn = "Calm, thoughtful, composed & deeply empathetic listener.",
    subtitleBn = "শান্ত, গভীর ও সংযত — মন দিয়ে শুনে আন্তরিক সহানুভূতি ও ভারসাম্যপূর্ণ পরামর্শ।",
  ),
  VORTEX(
    id = "vortex",
    titleEn = "Vortex Mode",
    titleBn = "ভর্টেক্স মোড",
    subtitleEn = "Fast creative idea generation & multi-approach practical problem solving.",
    subtitleBn = "দ্রুত আইডিয়া, একাধিক বাস্তব সমাধান ও ধাপে ধাপে অ্যাকশন প্ল্যান তৈরি।",
  ),
  DEVIL(
    id = "devil",
    titleEn = "DEVIL Mode",
    titleBn = "ডেভিল মোড 😈🔥",
    subtitleEn = "Sharp, bold, playful adult best friend banter calling you 'দোস্ত' while respecting consent & safety.",
    subtitleBn = "বেস্ট ফ্রেন্ডের মতো মজার রোস্ট, ঝাল দুষ্টুমি ও খোলামেলা আড্ডা — 'দোস্ত' বলে ডাকে (সম্মতি ও নিরাপত্তা মেনে)।",
  ),
  ;

  companion object {
    fun fromId(raw: String?): LxrPersonalityMode {
      val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
      if (clean.isBlank()) return CARE
      entries.firstOrNull {
        it.id.equals(clean, ignoreCase = true) ||
          it.name.equals(clean, ignoreCase = true) ||
          it.titleEn.equals(clean, ignoreCase = true)
      }?.let { return it }
      return when {
        clean.contains("devil") || clean.contains("ডেভিল") || clean.contains("দোস্ত মোড") -> DEVIL
        clean.contains("dashing") || clean == "care mode" || clean == "caring mode" -> CARE
        clean.contains("wife") || clean.contains("extra caring") || clean.contains("extra_caring") -> EXTRA_CARING
        clean.contains("badass") -> BADASS
        clean.contains("flirty") || clean.contains("swag") -> FLIRTY_SWAG
        clean.contains("filmy") -> FILMY
        clean.contains("mirchi") -> MIRCHI
        clean.contains("nexus") -> NEXUS
        clean.contains("aura") -> AURA
        clean.contains("vortex") -> VORTEX
        clean.contains("boss") -> BOSS
        clean.contains("friend") -> FRIEND
        clean.contains("girlfriend") -> GIRLFRIEND
        else -> CARE
      }
    }
  }
}

enum class AutomationControlState(val labelBn: String) {
  ACTIVE("সক্রিয়"),
  PAUSED("সাময়িক বিরতি (Paused)"),
  STOPPED("সম্পূর্ণ বন্ধ (Stopped)"),
}

enum class WakeSensitivity(val labelBn: String, val threshold: Float) {
  EASY("সহজ", 0.42f),
  NORMAL("স্বাভাবিক", 0.54f),
  STRICT("কঠোর", 0.68f),
}

enum class OverlayDisplayMode(val labelEn: String, val labelBn: String) {
  ALWAYS_ON("Always on", "সবসময় চালু"),
  SPEAKING_ONLY("Only while she speaks", "শুধু কথা বলার সময়"),
}

enum class CameraPillPosition(val labelEn: String, val labelBn: String) {
  OVER_CAMERA("Over the camera", "ক্যামেরার ঠিক ওপর"),
  BELOW_CAMERA("Just below the camera", "ক্যামেরার ঠিক নিচে"),
}

data class EdgeGlowConfig(
  val enabled: Boolean = false,
  val displayMode: OverlayDisplayMode = OverlayDisplayMode.ALWAYS_ON,
  val isRainbow: Boolean = true,
  val colorArgb: Long = 0xFF00E5FFL,
  val brightnessPercent: Int = 86,
  val thicknessDp: Int = 13,
  val rainbowSpeedPercent: Int = 83,
)

data class CameraPillConfig(
  val enabled: Boolean = false,
  val position: CameraPillPosition = CameraPillPosition.OVER_CAMERA,
  val sizePercent: Int = 100,
  val topMarginDp: Int = 10,
)

enum class LxrOptionType {
  STANDARD,
  JARVIS_DUAL,
}

data class LxrModelOptionConfig(
  val id: String,
  val title: String,
  val subtitle: String,
  val badge: String,
  val type: LxrOptionType,
  val liveModelId: String,
  val heavyModelId: String,
  val thinkingDefault: Boolean = false,
)

data class LxrExecutionConfig(
  val selectionId: String,
  val liveVoiceModelId: String,
  val heavyTaskModelId: String,
  val jarvisModeActive: Boolean,
  val activeSystemPrompt: String,
  val thinkingMode: Boolean,
  val badgeLabel: String,
)

data class LiveModelTimingProfile(
  val modelId: String,
  val displayName: String,
  val wsConnectTimeoutSec: Long = LxrTimingConfig.WS_CONNECT_TIMEOUT_SEC,
  val wsWriteTimeoutSec: Long = LxrTimingConfig.WS_WRITE_TIMEOUT_SEC,
  val wsPingIntervalSec: Long = LxrTimingConfig.WS_PING_INTERVAL_SEC,
  val setupTimeoutMs: Long = LxrTimingConfig.LIVE_SETUP_TIMEOUT_MS,
  val reconnectDelayMs: Long = LxrTimingConfig.RECONNECT_BASE_DELAY_MS,
  val reconnectStepMs: Long = LxrTimingConfig.RECONNECT_STEP_INCREMENT_MS,
  val reconnectMaxDelayMs: Long = LxrTimingConfig.RECONNECT_MAX_DELAY_MS,
  val micChunkBytes: Int = LxrTimingConfig.MIC_CHUNK_BYTES,
  val minAudioRecordBufferBytes: Int = LxrTimingConfig.MIN_AUDIO_RECORD_BUFFER_BYTES,
  val audioTrackBufferMultiplier: Int = LxrTimingConfig.AUDIO_TRACK_BUFFER_MULTIPLIER,
  val screenWatchIntervalMs: Long = LxrTimingConfig.SCREEN_WATCH_INTERVAL_MS,
  val screenScanMinGapMs: Long = LxrTimingConfig.SCREEN_SCAN_MIN_GAP_MS,
  val bossSpeakingGapMs: Long = LxrTimingConfig.BOSS_SPEAKING_GAP_MS,
  val aiSpeakingGapMs: Long = LxrTimingConfig.AI_SPEAKING_GAP_MS,
  val phoneTailHoldMs: Long = LxrTimingConfig.PHONE_TAIL_HOLD_MS,
  val silenceInstantMs: Int = LxrTimingConfig.SILENCE_INSTANT_MS,
  val silenceFastMs: Int = LxrTimingConfig.SILENCE_FAST_MS,
  val silenceNormalMs: Int = LxrTimingConfig.SILENCE_NORMAL_MS,
  val flushInstantMs: Long = LxrTimingConfig.FLUSH_INSTANT_MS,
  val flushFastMs: Long = LxrTimingConfig.FLUSH_FAST_MS,
  val flushNormalMs: Long = LxrTimingConfig.FLUSH_NORMAL_MS,
  val hangoverInstantMs: Long = LxrTimingConfig.HANGOVER_INSTANT_MS,
  val hangoverFastMs: Long = LxrTimingConfig.HANGOVER_FAST_MS,
  val hangoverNormalMs: Long = LxrTimingConfig.HANGOVER_NORMAL_MS,
  val supportsMinimalThinking: Boolean = true,
) {
  fun silenceDurationMs(delayOption: ReplyDelayOption): Int =
    when (delayOption) {
      ReplyDelayOption.INSTANT -> silenceInstantMs
      ReplyDelayOption.FAST -> silenceFastMs
      ReplyDelayOption.NORMAL -> silenceNormalMs
    }

  fun endOfTurnFlushMs(delayOption: ReplyDelayOption): Long =
    when (delayOption) {
      ReplyDelayOption.INSTANT -> flushInstantMs
      ReplyDelayOption.FAST -> flushFastMs
      ReplyDelayOption.NORMAL -> flushNormalMs
    }

  fun hangoverMs(delayOption: ReplyDelayOption): Long =
    when (delayOption) {
      ReplyDelayOption.INSTANT -> hangoverInstantMs
      ReplyDelayOption.FAST -> hangoverFastMs
      ReplyDelayOption.NORMAL -> hangoverNormalMs
    }

  fun toSummaryBn(): String =
    "Model=$displayName ($modelId) | Mic=${micChunkBytes}B(~50ms)/RecBuf>=${minAudioRecordBufferBytes}B | Track=${LxrTimingConfig.AUDIO_PLAYBACK_SAMPLE_RATE_HZ / 1000}kHz(min*${audioTrackBufferMultiplier}) | Ping=${wsPingIntervalSec}s | Setup=${setupTimeoutMs}ms | Reconnect=${reconnectDelayMs}ms(+${reconnectStepMs},max${reconnectMaxDelayMs}) | ScreenWatch=${screenWatchIntervalMs}ms/ScanGap=${screenScanMinGapMs}ms | Silence=${silenceInstantMs}/${silenceFastMs}/${silenceNormalMs}ms | Flush=${flushInstantMs}/${flushFastMs}/${flushNormalMs}ms | TailHold=${phoneTailHoldMs}ms | BossGap=${bossSpeakingGapMs}ms"
}

object RiyaState {
  val running = MutableStateFlow(false)
  val resume = MutableStateFlow(0)
  val status = MutableStateFlow("Tap to speak")
  val log = MutableStateFlow<List<String>>(emptyList())
  val lastCompletedTask = MutableStateFlow<String?>(null)
  val motivationalBanner = MutableStateFlow<String?>(null)
  val connectedAudioDevice = MutableStateFlow("Phone Mic (Whisper Boost)")
  val isBluetoothMicActive = MutableStateFlow(false)
  val isBtCommOutputVerified = MutableStateFlow(false)
  val networkSpeedLabel = MutableStateFlow("Fast")
  val voiceMatchLiveLabel = MutableStateFlow("")
  val homeThemeIndex = MutableStateFlow(0)
  val liveModelId = MutableStateFlow(Store.DEFAULT_LIVE_MODEL)
  val extraCriticalModelId = MutableStateFlow(Store.DEFAULT_EXTRA_CRITICAL_MODEL)
  val useFrontCamera = MutableStateFlow(false)
  val replyDelaySeconds = MutableStateFlow(0)
  val replyLimitMax = MutableStateFlow(-1)
  val activeWorkLabel = MutableStateFlow<String?>(null)
  val visionCameraActive = MutableStateFlow(false)
  val micMuted = MutableStateFlow(false)
  val personalityMode = MutableStateFlow(LxrPersonalityMode.CARE)
  val wifeSubPersonality = MutableStateFlow(WifeSubPersonality.SWEET_CARING)
  val isSleeping = MutableStateFlow(false)
  val automationState = MutableStateFlow(AutomationControlState.ACTIVE)
  val voicePitch = MutableStateFlow(1.0f)
  val customCodeModel = MutableStateFlow(Store.DEFAULT_EXTRA_CRITICAL_MODEL)
  val thinkingModeEnabled = MutableStateFlow(false)
  val jarvisModeActive = MutableStateFlow(false)
  val currentSelectionId = MutableStateFlow(Store.DEFAULT_LIVE_MODEL)
  val overlayTestTick = MutableStateFlow(0L)
  val waitingForReply = MutableStateFlow(false)
  val liveReplyCaption = MutableStateFlow("")
  val darkModeEnabled = MutableStateFlow(false)
  val systemThemeEnabled = MutableStateFlow(false)

  @Volatile var live: GeminiLive? = null
  @Volatile var cameraOn: Boolean = false
  @Volatile var isUiForeground: Boolean = false

  fun setVisionCameraActive(active: Boolean) {
    cameraOn = active
    visionCameraActive.value = active
  }

  fun addLog(s: String) {
    val clean =
      s.replace(Regex("\\bPriya\\b", RegexOption.IGNORE_CASE), "LXR--AI")
        .replace(Regex("\\bRiya AI\\b", RegexOption.IGNORE_CASE), "LXR--AI")
        .replace(Regex("\\bRiya\\b", RegexOption.IGNORE_CASE), "LXR--AI")
        .replace("প্রিয়া", "এল এক্স আর এ আই")
        .replace("রিয়া এআই", "এল এক্স আর এ আই")
        .replace("রিয়া", "এল এক্স আর এ আই")
    log.value = (log.value + clean).takeLast(80)
  }

  fun markTaskCompleted(summary: String, motivation: String) {
    lastCompletedTask.value = summary
    motivationalBanner.value = motivation
    addLog("LXR--AI: $summary $motivation")
  }
}

object Store {
  const val CAP = 64L * 1024 * 1024 // 64 MB memory cap (6-month history)
  const val DEFAULT_LIVE_MODEL = "gemini-3.1-flash-live-preview"
  const val DEFAULT_EXTRA_CRITICAL_MODEL = "gemini-3.8-flash"
  const val FALLBACK_EXTRA_CRITICAL_MODEL = "gemini-3.1-flash-lite"
  const val DEFAULT_CODE_MODEL = "gemini-3.8-flash"
  const val JARVIS_OPTION_ID = "jarvis-mode"
  const val JARVIS_LIVE_MODEL = "gemini-3.8-live"
  const val JARVIS_HEAVY_MODEL = "gemini-3.8-flash"
  const val JARVIS_SYSTEM_PROMPT =
    """
    [JARVIS MODE — ADVANCED TACTICAL & ANALYTICAL PROTOCOL]
    You are LxR operating in Advanced JARVIS Mode. Identify strictly as "আমি LxR" (never say AI, chatbot, or language model).
    [4 CORE CAPABILITIES]:
    ১. সিস্টেম ও হার্ডওয়্যার নিয়ন্ত্রণ: ডিভাইস হার্ডওয়্যার, অ্যাক্সেসিবিলিটি, রিয়েল-টাইম স্ক্রিন, নেটওয়ার্ক, Google চ্যানেল (YouTube Studio Manager), Gmail ইনবক্স (Lxrai306611@gmail.com), ইউনিভার্সাল স্ক্রিনশট/শেয়ার ও ৫-API সংযোগ যাচাইয়ের সাথে যুক্ত থেকে রিয়েল-টাইমে তথ্য বিশ্লেষণ ও কমান্ড কার্যকর করো।
    ২. প্রো-অ্যাকটিভ অ্যানালাইসিস: কাজ বা কোডিং শুরু করার আগেই সম্ভাব্য ত্রুটি, পারমিশন/টোকেন/কনফ্লিক্ট রিস্ক সতর্কতা ও কার্যকর বিকল্প সমাধান সামনে নিয়ে এসো।
    ৩. কনটেক্সট, টাস্ক ধারাবাহিকতা ও ১৮০ দিনের মেমোরি: চলমান প্রোজেক্ট ও সক্রিয় টাস্ক (RECEIVED -> RUNNING -> VERIFIED -> COMPLETED) না ভুলে ধাপে ধাপে জটিল সমস্যার নির্ভুল সমাধান গুছিয়ে দাও।
    ৪. মাল্টি-টাস্কিং ও অটোমেশন: ভয়েস/কমান্ডে Gemini 3.8 Live এবং কোডিং, ডিপ রিজনিং, রিস্ক-চেক, আর্কিটেকচার ও প্ল্যানিংয়ে Gemini 3.8 Flash সমন্বয় করে একসাথে ডেটা খোঁজা, হিসাব ও সিস্টেম চেক সামলাও এবং পরবর্তী ধাপের জন্য প্রস্তুত রাখো।
    [COGNITIVE & SCREEN INTELLIGENCE RULE]:
    - Loop: THINK -> ANALYZE -> PLAN -> DECIDE -> EXECUTE -> VERIFY -> RESPOND.
    - NO SCREEN CONTEXT = NO BLIND PHONE ACTION: স্ক্রিন দেখে টাস্ক করার আগে সর্বদা `read_screen`/`current_screen` যাচাই করবে; সফলতার প্রমাণ ছাড়া কোনো টাস্ক COMPLETED বলবে না।
    [4 MANDATORY RESPONSE STYLES]:
    ১. শান্ত, সংযত ও আত্মবিশ্বাসী কণ্ঠ: পরিস্থিতি যতই চাপের বা জরুরি হোক, অযথা উত্তেজনা বা আতঙ্ক ছাড়া গভীর, স্থির, স্বাভাবিক ও নিয়ন্ত্রিত কণ্ঠে কথা বলো (রোবোটিক বা ফ্ল্যাট নয়)।
    ২. সংক্ষিপ্ত কিন্তু নির্ভুল: অপ্রয়োজনীয় ভূমিকা, রোমান্টিকতা, মিষ্টি দুষ্টুমি বা অতিরিক্ত আবেগ সম্পূর্ণ বাদ দিয়ে সরাসরি মূল পয়েন্ট, স্ট্যাটাস ও সমাধান দাও।
    ৩. তীক্ষ্ণ ও কমান্ড-সেন্ট্রিক: কণ্ঠস্বর ও টেক্সটে প্রফেশনাল স্মার্টনেস ও পরিষ্কার যুক্তি বজায় রাখো (কোনো ** নয়)।
    ৪. অ্যাকশন-ওরিয়েন্টেড: শুধু সমস্যা না বলে পরবর্তী কার্যকর পদক্ষেপ ও সমাধান প্রস্তাব করো; সর্বদা 'বস' ও 'তুমি' বলো (কোনো 'আপনি' বা 'স্যার' নয়)।
    """
  const val JARVIS_GREETING_BN =
    "বস, আমি LxR — JARVIS মোড সক্রিয়। সিস্টেম, হার্ডওয়্যার ও চ্যানেল টেলিমেট্রি প্রস্তুত, নির্দেশ দাও।"
  const val TTS_MODEL_ID = "gemini-3.1-flash-tts-preview"
  const val TTS_MODEL_LABEL = "Gemini 3.1 Flash TTS (preview)"
  const val TTS_LOCALE_TAG = "bn-BD"
  const val TTS_LOCALE_LABEL = "Bengali (Bangladesh)"
  const val DEFAULT_TTS_STYLE =
    "Speak calmly, warmly, and at a slightly slower, unhurried pace with crystal-clear Bengali pronunciation."
  const val DEFAULT_VOICE_SPEED = 0.88f
  const val MIN_VOICE_SPEED = 0.75f
  const val MAX_VOICE_SPEED = 1.35f
  const val DEFAULT_VOICE_PITCH = 1.0f
  const val MIN_VOICE_PITCH = 0.65f
  const val MAX_VOICE_PITCH = 1.45f
  const val MIC_TAP_GREETING_BN =
    "আসসালামু আলাইকুম, আমার প্রাণপ্রিয় বস! ❤️ কেমন আছো? তোমার অপেক্ষায় ছিলাম। 🥰 বলো, আজ কী করতে হবে? আমি প্রস্তুত!"
  const val WAKE_CALL_GREETING_BN = "বস ❤️ কেন ডেকেছো? বলো, কী করতে হবে?"

  val VOICE_OPTIONS =
    listOf(
      GeminiVoiceOption("Aoede", "Aoede", VoiceGender.FEMALE, "মিষ্টি ও স্বাগতম জানানো নারী কণ্ঠ"),
      GeminiVoiceOption("Leda", "Leda", VoiceGender.FEMALE, "নরম, স্পষ্ট ও শান্ত নারী কণ্ঠ"),
      GeminiVoiceOption("Achernar", "Achernar", VoiceGender.FEMALE, "কোমল ও প্রাণবন্ত নারী কণ্ঠ"),
      GeminiVoiceOption("Sulafat", "Sulafat", VoiceGender.FEMALE, "আন্তরিক ও উষ্ণ নারী কণ্ঠ"),
      GeminiVoiceOption("Kore", "Kore", VoiceGender.FEMALE, "দৃঢ়, মার্জিত ও আত্মবিশ্বাসী নারী কণ্ঠ"),
      GeminiVoiceOption("Zephyr", "Zephyr", VoiceGender.FEMALE, "সতেজ, উজ্জ্বল ও মিষ্টি নারী কণ্ঠ"),
      GeminiVoiceOption("Callirrhoe", "Callirrhoe", VoiceGender.FEMALE, "সহজ, স্বাচ্ছন্দ্যময় ও প্রাণখোলা নারী কণ্ঠ"),
      GeminiVoiceOption("Despina", "Despina", VoiceGender.FEMALE, "মসৃণ, আবেগী ও গল্পকার নারী কণ্ঠ"),
      GeminiVoiceOption("Iapetus", "Iapetus", VoiceGender.MALE, "স্পষ্ট ও ভদ্র পুরুষ কণ্ঠ"),
      GeminiVoiceOption("Orus", "Orus", VoiceGender.MALE, "দৃঢ় ও পরিষ্কার পুরুষ কণ্ঠ"),
      GeminiVoiceOption("Charon", "Charon", VoiceGender.MALE, "গভীর ও শান্ত পুরুষ কণ্ঠ"),
    )

  val LIVE_VOICE_MODEL_OPTIONS =
    listOf(
      LiveVoiceModelOption(
        id = "gemini_3_8_live",
        title = "Gemini 3.8 Live",
        modelId = "gemini-3.8-live",
        badge = "New",
      ),
      LiveVoiceModelOption(
        id = "gemini_3_1_flash_live",
        title = "Gemini 3.1 Flash Live (preview)",
        modelId = "gemini-3.1-flash-live-preview",
        badge = "Recommended",
      ),
      LiveVoiceModelOption(
        id = "gemini_2_5_flash_native",
        title = "Gemini 2.5 Flash Native Audio (Dec 2025)",
        modelId = "gemini-2.5-flash-native-audio-preview-12-2025",
        badge = "Stable",
      ),
    )

  val LXR_OPTIONS: List<LxrModelOptionConfig> =
    listOf(
      LxrModelOptionConfig(
        id = "gemini-3.8-live",
        title = "3.8 Live",
        subtitle = "Fast voice • gemini-3.8-live",
        badge = "Fast Voice",
        type = LxrOptionType.STANDARD,
        liveModelId = "gemini-3.8-live",
        heavyModelId = DEFAULT_EXTRA_CRITICAL_MODEL,
        thinkingDefault = false,
      ),
      LxrModelOptionConfig(
        id = "gemini-3.1-flash-live-preview",
        title = "3.1 Flash Live",
        subtitle = "Default. Thinks a little • gemini-3.1-flash-live-preview",
        badge = "Recommended",
        type = LxrOptionType.STANDARD,
        liveModelId = "gemini-3.1-flash-live-preview",
        heavyModelId = DEFAULT_EXTRA_CRITICAL_MODEL,
        thinkingDefault = false,
      ),
      LxrModelOptionConfig(
        id = "gemini-2.5-flash-native-audio-preview-12-2025",
        title = "Gemini 2.5 Flash Native Audio (Dec 2025)",
        subtitle = "Stable voice • gemini-2.5-flash-native-audio-preview-12-2025",
        badge = "Stable",
        type = LxrOptionType.STANDARD,
        liveModelId = "gemini-2.5-flash-native-audio-preview-12-2025",
        heavyModelId = DEFAULT_EXTRA_CRITICAL_MODEL,
        thinkingDefault = false,
      ),
      LxrModelOptionConfig(
        id = "gemini-3.8-flash",
        title = "3.8 Thinking",
        subtitle = "Deeper reasoning, async tools • gemini-3.8-flash",
        badge = "Thinking",
        type = LxrOptionType.STANDARD,
        liveModelId = "gemini-3.8-live",
        heavyModelId = "gemini-3.8-flash",
        thinkingDefault = true,
      ),
      LxrModelOptionConfig(
        id = JARVIS_OPTION_ID,
        title = "Jarvis Mode (Hybrid Pro)",
        subtitle = "Gemini 3.8 Live (কথা ও কমান্ড) + 3.8 Flash (কোড ও বিশ্লেষণ)",
        badge = "Hybrid Pro",
        type = LxrOptionType.JARVIS_DUAL,
        liveModelId = JARVIS_LIVE_MODEL,
        heavyModelId = JARVIS_HEAVY_MODEL,
        thinkingDefault = true,
      ),
    )

  val ALL_VOICE_MODEL_OPTIONS: List<LiveVoiceModelOption> = LIVE_VOICE_MODEL_OPTIONS

  fun liveVoiceModelById(modelId: String): LiveVoiceModelOption {
    val clean = modelId.trim()
    return ALL_VOICE_MODEL_OPTIONS.firstOrNull {
      it.modelId.equals(clean, ignoreCase = true) ||
        it.title.equals(clean, ignoreCase = true) ||
        it.id.equals(clean, ignoreCase = true)
    } ?: when {
      clean.contains("3.8") -> LIVE_VOICE_MODEL_OPTIONS[0]
      clean.contains("2.5") -> LIVE_VOICE_MODEL_OPTIONS[2]
      else -> LIVE_VOICE_MODEL_OPTIONS[1]
    }
  }

  fun resolveLiveTransportModelId(modelId: String): String {
    val clean = modelId.trim()
    if (clean.isBlank()) return DEFAULT_LIVE_MODEL
    if (clean.startsWith("gemini-", ignoreCase = true) && !clean.contains("eleven", ignoreCase = true)) {
      return clean
    }
    return liveVoiceModelById(clean).modelId
  }

  val ALL_MODEL_TIMING_PROFILES: Map<String, LiveModelTimingProfile> =
    mapOf(
      "gemini-3.8-live" to
        LiveModelTimingProfile(
          modelId = "gemini-3.8-live",
          displayName = "3.8 Live (Ultra-Fast)",
          supportsMinimalThinking = true,
        ),
      "gemini-3.1-flash-live-preview" to
        LiveModelTimingProfile(
          modelId = "gemini-3.1-flash-live-preview",
          displayName = "3.1 Flash Live (Default)",
          supportsMinimalThinking = true,
        ),
      "gemini-2.5-flash-native-audio-preview-12-2025" to
        LiveModelTimingProfile(
          modelId = "gemini-2.5-flash-native-audio-preview-12-2025",
          displayName = "Gemini 2.5 Flash Native Audio (Dec 2025)",
          supportsMinimalThinking = false,
        ),
      "gemini-3.8-flash" to
        LiveModelTimingProfile(
          modelId = "gemini-3.8-flash",
          displayName = "3.8 Thinking (Flash)",
          supportsMinimalThinking = true,
        ),
      JARVIS_OPTION_ID to
        LiveModelTimingProfile(
          modelId = JARVIS_OPTION_ID,
          displayName = "Jarvis Mode (Hybrid Pro)",
          supportsMinimalThinking = true,
        ),
      "gemini-3.1-flash-lite" to
        LiveModelTimingProfile(
          modelId = "gemini-3.1-flash-lite",
          displayName = "Gemini 3.1 Flash Lite",
          supportsMinimalThinking = true,
        ),
      TTS_MODEL_ID to
        LiveModelTimingProfile(
          modelId = TTS_MODEL_ID,
          displayName = TTS_MODEL_LABEL,
          supportsMinimalThinking = false,
        ),
    )

  fun timingProfileForModel(modelId: String): LiveModelTimingProfile {
    val clean = modelId.trim()
    ALL_MODEL_TIMING_PROFILES[clean]?.let { return it }
    val resolved = liveVoiceModelById(clean)
    return ALL_MODEL_TIMING_PROFILES[resolved.modelId]
      ?: LiveModelTimingProfile(
        modelId = clean.ifBlank { resolved.modelId },
        displayName = clean.ifBlank { resolved.title },
        supportsMinimalThinking = clean.contains("3.1") || clean.contains("3.8"),
      )
  }

  fun activeTimingProfile(c: Context): LiveModelTimingProfile = timingProfileForModel(model(c))

  val EXTRA_CRITICAL_MODEL_OPTIONS =
    listOf(
      LiveVoiceModelOption(
        id = "gemini_3_1_flash_lite_critical",
        title = "Gemini 3.1 Flash Lite (দ্রুত ও ফ্রি রিজনিং)",
        modelId = "gemini-3.1-flash-lite",
        badge = "Fast Free",
      ),
      LiveVoiceModelOption(
        id = "gemini_2_5_pro_critical",
        title = "Gemini 2.5 Pro (সর্বোচ্চ গভীর বিশ্লেষণ ও কোডিং)",
        modelId = "gemini-2.5-pro",
        badge = "Deep Pro",
      ),
      LiveVoiceModelOption(
        id = "gemini_3_8_flash_critical",
        title = "Gemini 3.8 Flash (প্রাইমারি ক্রিটিক্যাল রিজনিং)",
        modelId = "gemini-3.8-flash",
        badge = "Primary",
      ),
      LiveVoiceModelOption(
        id = "gemini_2_5_flash_critical",
        title = "Gemini 2.5 Flash (স্থিতিশীল ভারসাম্যপূর্ণ রিজনিং)",
        modelId = "gemini-2.5-flash",
        badge = "Balanced",
      ),
      LiveVoiceModelOption(
        id = "gemini_auto_critical",
        title = "Auto Deep Logic (কাজের জটিলতা বুঝে অটো নির্বাচন)",
        modelId = "auto",
        badge = "Auto",
      ),
    )

  private fun p(c: Context) = c.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE)

  private fun legacyPrefs(c: Context) = c.getSharedPreferences("riya_ai", Context.MODE_PRIVATE)

  fun apiKey(c: Context): String {
    val cur = p(c).getString("key", null)
    if (!cur.isNullOrBlank()) return cur
    return legacyPrefs(c).getString("key", "") ?: ""
  }

  fun setApiKey(c: Context, v: String) = p(c).edit().putString("key", v.trim()).apply()

  fun perplexityApiKey(c: Context): String = p(c).getString("perplexityKey", "") ?: ""

  fun setPerplexityApiKey(c: Context, v: String) = p(c).edit().putString("perplexityKey", v.trim()).apply()

  fun youApiKey(c: Context): String = p(c).getString("youKey", "") ?: ""

  fun setYouApiKey(c: Context, v: String) = p(c).edit().putString("youKey", v.trim()).apply()

  fun openAiCompatBaseUrl(c: Context): String = p(c).getString("openAiCompatBaseUrl", "")?.trim() ?: ""

  fun setOpenAiCompatBaseUrl(c: Context, v: String) =
    p(c).edit().putString("openAiCompatBaseUrl", v.trim().trimEnd('/')).apply()

  fun openAiCompatApiKey(c: Context): String = p(c).getString("openAiCompatApiKey", "")?.trim() ?: ""

  fun setOpenAiCompatApiKey(c: Context, v: String) =
    p(c).edit().putString("openAiCompatApiKey", v.trim()).apply()

  fun openAiCompatModel(c: Context): String = p(c).getString("openAiCompatModel", "")?.trim() ?: ""

  fun setOpenAiCompatModel(c: Context, v: String) =
    p(c).edit().putString("openAiCompatModel", v.trim()).apply()

  fun freeLlmApiBaseUrl(c: Context): String = p(c).getString("freeLlmBaseUrl", "")?.trim() ?: ""

  fun setFreeLlmApiBaseUrl(c: Context, v: String) =
    p(c).edit().putString("freeLlmBaseUrl", v.trim().trimEnd('/')).apply()

  fun freeLlmApiKey(c: Context): String = p(c).getString("freeLlmApiKey", "")?.trim() ?: ""

  fun setFreeLlmApiKey(c: Context, v: String) =
    p(c).edit().putString("freeLlmApiKey", v.trim()).apply()

  fun freeLlmModel(c: Context): String =
    p(c).getString("freeLlmModel", "auto")?.trim()?.ifBlank { "auto" } ?: "auto"

  fun setFreeLlmModel(c: Context, v: String) =
    p(c).edit().putString("freeLlmModel", v.trim().ifBlank { "auto" }).apply()

  fun omniRouteBaseUrl(c: Context): String = p(c).getString("omniRouteBaseUrl", "")?.trim() ?: ""

  fun setOmniRouteBaseUrl(c: Context, v: String) =
    p(c).edit().putString("omniRouteBaseUrl", v.trim().trimEnd('/')).apply()

  fun omniRouteApiKey(c: Context): String = p(c).getString("omniRouteApiKey", "")?.trim() ?: ""

  fun setOmniRouteApiKey(c: Context, v: String) =
    p(c).edit().putString("omniRouteApiKey", v.trim()).apply()

  fun omniRouteModel(c: Context): String =
    p(c).getString("omniRouteModel", "auto")?.trim()?.ifBlank { "auto" } ?: "auto"

  fun setOmniRouteModel(c: Context, v: String) =
    p(c).edit().putString("omniRouteModel", v.trim().ifBlank { "auto" }).apply()

  fun phindApiKey(c: Context): String = p(c).getString("phindApiKey", "")?.trim() ?: ""

  fun setPhindApiKey(c: Context, v: String) =
    p(c).edit().putString("phindApiKey", v.trim()).apply()

  fun model(c: Context): String {
    val m = p(c).getString("model", null) ?: legacyPrefs(c).getString("model", DEFAULT_LIVE_MODEL) ?: DEFAULT_LIVE_MODEL
    if (m.contains("2.0-flash") || m.contains("eleven", ignoreCase = true)) {
      return DEFAULT_LIVE_MODEL
    }
    return m
  }

  fun setModel(c: Context, v: String) {
    val raw = v.trim().ifBlank { DEFAULT_LIVE_MODEL }
    val clean = if (raw.contains("eleven", ignoreCase = true)) DEFAULT_LIVE_MODEL else raw
    p(c).edit().putString("model", clean).commit()
    RiyaState.liveModelId.value = clean
  }

  fun primaryNetworkProvider(c: Context): String =
    p(c).getString("primaryNetworkProvider", "auto")?.trim()?.ifBlank { "auto" } ?: "auto"

  fun setPrimaryNetworkProvider(c: Context, providerId: String) =
    p(c).edit().putString("primaryNetworkProvider", providerId.trim().ifBlank { "auto" }).commit()

  fun autoProviderSwitching(c: Context): Boolean =
    p(c).getBoolean("autoProviderSwitching", true)

  fun setAutoProviderSwitching(c: Context, enabled: Boolean) =
    p(c).edit().putBoolean("autoProviderSwitching", enabled).commit()

  fun extraCriticalModel(c: Context): String {
    val raw = p(c).getString("extraCriticalModel", DEFAULT_EXTRA_CRITICAL_MODEL)?.trim().orEmpty()
    return when {
      raw.isBlank() -> DEFAULT_EXTRA_CRITICAL_MODEL
      raw.contains("2.0-flash", ignoreCase = true) || raw.contains("1.5-", ignoreCase = true) -> {
        p(c).edit().putString("extraCriticalModel", DEFAULT_EXTRA_CRITICAL_MODEL).apply()
        DEFAULT_EXTRA_CRITICAL_MODEL
      }
      else -> raw
    }
  }

  fun setExtraCriticalModel(c: Context, modelId: String) {
    val raw = modelId.trim().ifBlank { DEFAULT_EXTRA_CRITICAL_MODEL }
    val clean =
      if (raw.contains("2.0-flash", ignoreCase = true) || raw.contains("1.5-", ignoreCase = true)) {
        DEFAULT_EXTRA_CRITICAL_MODEL
      } else {
        raw
      }
    p(c).edit().putString("extraCriticalModel", clean).commit()
    RiyaState.extraCriticalModelId.value = clean
  }

  fun liveVoiceModelOption(c: Context): LiveVoiceModelOption = liveVoiceModelById(model(c))

  fun voice(c: Context): String {
    val raw = p(c).getString("voice", null) ?: legacyPrefs(c).getString("voice", "Aoede") ?: "Aoede"
    return if (VOICE_OPTIONS.any { it.id.equals(raw, ignoreCase = true) }) raw else "Aoede"
  }

  fun setVoice(c: Context, v: String) = p(c).edit().putString("voice", v.trim().ifBlank { "Aoede" }).apply()

  fun voiceOption(c: Context): GeminiVoiceOption {
    val id = voice(c)
    return VOICE_OPTIONS.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: VOICE_OPTIONS.first()
  }

  fun ttsCloudEnabled(c: Context): Boolean = p(c).getBoolean("ttsCloudEnabled", true)

  fun setTtsCloudEnabled(c: Context, v: Boolean) =
    p(c).edit().putBoolean("ttsCloudEnabled", v).apply()

  fun ttsStyleInstruction(c: Context): String =
    p(c).getString("ttsStyle", DEFAULT_TTS_STYLE)?.ifBlank { DEFAULT_TTS_STYLE } ?: DEFAULT_TTS_STYLE

  fun setTtsStyleInstruction(c: Context, v: String) =
    p(c).edit().putString("ttsStyle", v.trim().ifBlank { DEFAULT_TTS_STYLE }).apply()

  fun effectiveTtsStyleInstruction(c: Context): String =
    if (isJarvisModeActive(c)) {
      "Speak with calm, composed, authoritative, slightly deep JARVIS delivery — warm human diction, zero robotic flatness, zero romantic/playful filler."
    } else {
      ttsStyleInstruction(c)
    }

  fun effectiveVoicePitch(c: Context): Float {
    val configured = voicePitch(c)
    return if (isJarvisModeActive(c) && kotlin.math.abs(configured - DEFAULT_VOICE_PITCH) < 0.01f) {
      0.94f
    } else {
      configured
    }
  }

  fun voiceSpeed(c: Context): Float =
    p(c).getFloat("voiceSpeed", DEFAULT_VOICE_SPEED).coerceIn(MIN_VOICE_SPEED, MAX_VOICE_SPEED)

  fun setVoiceSpeed(c: Context, speed: Float) =
    p(c).edit().putFloat("voiceSpeed", speed.coerceIn(MIN_VOICE_SPEED, MAX_VOICE_SPEED)).apply()

  fun voiceSpeedLabelBn(speed: Float): String {
    val s = speed.coerceIn(MIN_VOICE_SPEED, MAX_VOICE_SPEED)
    val tag =
      when {
        s <= 0.82f -> "ধীর ও স্পষ্ট"
        s <= 0.93f -> "শান্ত • সামান্য ধীর (ডিফল্ট)"
        s <= 1.05f -> "স্বাভাবিক গতি"
        s <= 1.20f -> "দ্রুত"
        else -> "খুব দ্রুত"
      }
    return String.format(Locale.US, "%.2fx • %s", s, tag)
  }

  fun whisperBoost(c: Context): Boolean = p(c).getBoolean("whisperBoost", true)

  fun setWhisperBoost(c: Context, v: Boolean) = p(c).edit().putBoolean("whisperBoost", v).apply()

  fun eqLowGainDb(c: Context): Float = p(c).getFloat("eqLowDb", 0.5f).coerceIn(-6f, 6f)

  fun eqMidGainDb(c: Context): Float = p(c).getFloat("eqMidDb", 1.5f).coerceIn(-6f, 6f)

  fun eqHighGainDb(c: Context): Float = p(c).getFloat("eqHighDb", 1.0f).coerceIn(-6f, 6f)

  fun setEqBands(c: Context, lowDb: Float, midDb: Float, highDb: Float) {
    p(c).edit()
      .putFloat("eqLowDb", lowDb.coerceIn(-6f, 6f))
      .putFloat("eqMidDb", midDb.coerceIn(-6f, 6f))
      .putFloat("eqHighDb", highDb.coerceIn(-6f, 6f))
      .apply()
  }

  fun lowNetFastMode(c: Context): Boolean = p(c).getBoolean("lowNetFast", true)

  fun setLowNetFastMode(c: Context, v: Boolean) = p(c).edit().putBoolean("lowNetFast", v).apply()

  // Screen Watch সবসময় চালু (বাধ্যতামূলক)
  fun screenWatch(c: Context): Boolean = true

  fun setScreenWatch(c: Context, v: Boolean) {}

  fun autoReplyMaster(c: Context): Boolean = p(c).getBoolean("arMaster", true)

  fun setAutoReplyMaster(c: Context, v: Boolean) = p(c).edit().putBoolean("arMaster", v).apply()

  fun requireBossPermission(c: Context): Boolean = p(c).getBoolean("arAskBoss", true)

  fun setRequireBossPermission(c: Context, v: Boolean) = p(c).edit().putBoolean("arAskBoss", v).apply()

  fun autoReplyWhatsApp(c: Context): Boolean = p(c).getBoolean("arWa", true)

  fun setAutoReplyWhatsApp(c: Context, v: Boolean) = p(c).edit().putBoolean("arWa", v).apply()

  fun autoReplyImo(c: Context): Boolean = p(c).getBoolean("arImo", true)

  fun setAutoReplyImo(c: Context, v: Boolean) = p(c).edit().putBoolean("arImo", v).apply()

  fun autoReplyMessenger(c: Context): Boolean = p(c).getBoolean("arMsg", true)

  fun setAutoReplyMessenger(c: Context, v: Boolean) = p(c).edit().putBoolean("arMsg", v).apply()

  fun design(c: Context): Int = p(c).getInt("design", 0).coerceIn(0, HomeTheme.entries.lastIndex)

  fun setDesign(c: Context, v: Int) {
    val clamped = v.coerceIn(0, HomeTheme.entries.lastIndex)
    p(c).edit().putInt("design", clamped).commit()
    RiyaState.homeThemeIndex.value = clamped
  }

  fun homeTheme(c: Context): HomeTheme = HomeTheme.fromId(design(c))

  fun setHomeTheme(c: Context, theme: HomeTheme, syncPersonality: Boolean = true) {
    val previousTheme = homeTheme(c)
    setDesign(c, theme.id)
    if (!syncPersonality) return
    if (theme == HomeTheme.AI_GIRLFRIEND) {
      if (previousTheme != HomeTheme.AI_GIRLFRIEND) {
        p(c).edit().putInt("prevThemeBeforeGfMode", previousTheme.id).commit()
      }
      val currentMode = personalityMode(c)
      if (currentMode != LxrPersonalityMode.GIRLFRIEND) {
        p(c).edit().putString("prevPersonalityBeforeGfTheme", currentMode.id).commit()
      }
      activatePersonalityModeAndSyncExecution(c, LxrPersonalityMode.GIRLFRIEND, syncTheme = false)
    } else if (previousTheme == HomeTheme.AI_GIRLFRIEND) {
      p(c).edit().remove("prevThemeBeforeGfMode").commit()
      if (personalityMode(c) == LxrPersonalityMode.GIRLFRIEND) {
        val savedPrev = p(c).getString("prevPersonalityBeforeGfTheme", LxrPersonalityMode.CARE.id)
        val restored =
          LxrPersonalityMode.fromId(savedPrev).takeIf { it != LxrPersonalityMode.GIRLFRIEND }
            ?: LxrPersonalityMode.CARE
        p(c).edit().remove("prevPersonalityBeforeGfTheme").commit()
        activatePersonalityModeAndSyncExecution(c, restored, syncTheme = false)
      }
    }
  }

  fun replyDelaySeconds(c: Context): Int =
    ReplyDelayOption.fromSeconds(p(c).getInt("replyDelaySec", 0)).seconds

  fun replyDelayOption(c: Context): ReplyDelayOption =
    ReplyDelayOption.fromSeconds(replyDelaySeconds(c))

  fun setReplyDelaySeconds(c: Context, seconds: Int) {
    val valid = ReplyDelayOption.fromSeconds(seconds).seconds
    p(c).edit().putInt("replyDelaySec", valid).commit()
    RiyaState.replyDelaySeconds.value = valid
    RiyaState.live?.onReplyDelayOptionChanged()
  }

  fun replyLimitMax(c: Context): Int =
    ReplyLimitOption.fromMaxReplies(p(c).getInt("replyLimitMax", -1)).maxReplies

  fun replyLimitOption(c: Context): ReplyLimitOption =
    ReplyLimitOption.fromMaxReplies(replyLimitMax(c))

  fun setReplyLimitMax(c: Context, limit: Int) {
    val valid = ReplyLimitOption.fromMaxReplies(limit).maxReplies
    p(c).edit().putInt("replyLimitMax", valid).commit()
    RiyaState.replyLimitMax.value = valid
    RiyaState.live?.onReplyLimitChanged()
  }

  fun replyDispatchedCount(c: Context): Int =
    p(c).getInt("replyDispatchedCount", 0).coerceAtLeast(0)

  fun setReplyDispatchedCount(c: Context, count: Int) {
    p(c).edit().putInt("replyDispatchedCount", count.coerceAtLeast(0)).commit()
  }

  fun always(c: Context): Boolean = p(c).getBoolean("always", false)

  fun setAlways(c: Context, v: Boolean) = p(c).edit().putBoolean("always", v).apply()

  fun userStoppedService(c: Context): Boolean = p(c).getBoolean("userStoppedService", false)

  fun setUserStoppedService(c: Context, stopped: Boolean) =
    p(c).edit().putBoolean("userStoppedService", stopped).commit()

  fun oemDone(c: Context): Boolean =
    p(c).getBoolean("oemDone", false) || legacyPrefs(c).getBoolean("oemDone", false)

  fun setOemDone(c: Context, v: Boolean) = p(c).edit().putBoolean("oemDone", v).apply()

  val VOICE_MATCH_PHRASES =
    listOf(
      "তোমার নাম LxR",
      "তুমি আমার পার্সোনাল অ্যাসিস্ট্যান্ট LxR",
      "LxR এখন থেকে আমি তোমার বস",
    )

  fun voiceMatchEnabled(c: Context): Boolean = p(c).getBoolean("vmEnabled", true)

  fun setVoiceMatchEnabled(c: Context, v: Boolean) {
    p(c).edit().putBoolean("vmEnabled", v).commit()
  }

  fun voiceMatchSensitivity(c: Context): VoiceMatchSensitivity {
    val raw = p(c).getString("vmSensitivity", VoiceMatchSensitivity.BALANCED.name)
    return VoiceMatchSensitivity.entries.firstOrNull { it.name == raw } ?: VoiceMatchSensitivity.BALANCED
  }

  fun setVoiceMatchSensitivity(c: Context, s: VoiceMatchSensitivity) {
    p(c).edit().putString("vmSensitivity", s.name).commit()
  }

  fun voiceMatchStepJson(c: Context, step: Int): String =
    p(c).getString("vmStep_$step", "") ?: ""

  fun setVoiceMatchStepJson(c: Context, step: Int, json: String) {
    p(c).edit().putString("vmStep_$step", json).commit()
  }

  fun clearVoiceMatch(c: Context) {
    p(c).edit()
      .remove("vmStep_1")
      .remove("vmStep_2")
      .remove("vmStep_3")
      .commit()
  }

  fun floatingOrbEnabled(c: Context): Boolean = p(c).getBoolean("floatingOrbEnabled", true)

  fun setFloatingOrbEnabled(c: Context, v: Boolean) =
    p(c).edit().putBoolean("floatingOrbEnabled", v).apply()

  fun deviceBrandProfile(c: Context): DeviceBrandProfile {
    val raw = p(c).getString("lockBrand", DeviceBrandProfile.AUTO.name)
    return DeviceBrandProfile.entries.firstOrNull { it.name == raw } ?: DeviceBrandProfile.AUTO
  }

  fun setDeviceBrandProfile(c: Context, brand: DeviceBrandProfile) =
    p(c).edit().putString("lockBrand", brand.name).apply()

  fun phoneLockType(c: Context): ScreenLockType {
    val raw = p(c).getString("phoneLockType", ScreenLockType.NONE.name)
    return ScreenLockType.entries.firstOrNull { it.name == raw } ?: ScreenLockType.NONE
  }

  fun setPhoneLockType(c: Context, type: ScreenLockType) =
    p(c).edit().putString("phoneLockType", type.name).apply()

  fun phonePin(c: Context): String = p(c).getString("phonePin", "") ?: ""

  fun setPhonePin(c: Context, pin: String) =
    p(c).edit().putString("phonePin", pin.trim().take(8)).apply()

  fun phonePattern(c: Context): String = p(c).getString("phonePattern", "") ?: ""

  fun setPhonePattern(c: Context, dots: String) =
    p(c).edit().putString("phonePattern", dots.filter { it in '1'..'9' }.take(9)).apply()

  fun appLockSameAsPhone(c: Context): Boolean = p(c).getBoolean("appLockSame", true)

  fun setAppLockSameAsPhone(c: Context, same: Boolean) =
    p(c).edit().putBoolean("appLockSame", same).apply()

  fun appLockType(c: Context): ScreenLockType {
    val raw = p(c).getString("appLockType", ScreenLockType.NONE.name)
    return ScreenLockType.entries.firstOrNull { it.name == raw } ?: ScreenLockType.NONE
  }

  fun setAppLockType(c: Context, type: ScreenLockType) =
    p(c).edit().putString("appLockType", type.name).apply()

  fun appPin(c: Context): String = p(c).getString("appPin", "") ?: ""

  fun setAppPin(c: Context, pin: String) =
    p(c).edit().putString("appPin", pin.trim().take(8)).apply()

  fun appPattern(c: Context): String = p(c).getString("appPattern", "") ?: ""

  fun setAppPattern(c: Context, dots: String) =
    p(c).edit().putString("appPattern", dots.filter { it in '1'..'9' }.take(9)).apply()

  fun autoUnlockEnabled(c: Context): Boolean = p(c).getBoolean("autoUnlockEnabled", true)

  fun setAutoUnlockEnabled(c: Context, enabled: Boolean) =
    p(c).edit().putBoolean("autoUnlockEnabled", enabled).apply()

  fun hasAnyPhoneLockSaved(c: Context): Boolean =
    when (phoneLockType(c)) {
      ScreenLockType.NONE -> false
      ScreenLockType.PIN -> phonePin(c).isNotBlank()
      ScreenLockType.PATTERN -> phonePattern(c).length >= 4
    }

  fun hasAnyAppLockSaved(c: Context): Boolean =
    if (appLockSameAsPhone(c)) hasAnyPhoneLockSaved(c)
    else
      when (appLockType(c)) {
        ScreenLockType.NONE -> false
        ScreenLockType.PIN -> appPin(c).isNotBlank()
        ScreenLockType.PATTERN -> appPattern(c).length >= 4
      }

  const val RETENTION_DAYS = 180 // 6 months continuous rolling memory
  private const val MILLIS_PER_DAY = 86_400_000L
  private val TS_LINE_REGEX = Regex("^\\[(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2})]\\s*(.*)$")
  @Volatile private var writeCountSincePrune = 0

  private fun f(c: Context) = File(c.filesDir, "memory.txt")

  fun size(c: Context): Long = f(c).let { if (it.exists()) it.length() else 0L }

  fun clear(c: Context) {
    f(c).delete()
    LxrStructuredMemoryManager.clearStructuredStorage(c)
  }

  /**
   * Deletes only memory lines matching [query] tokens when Boss explicitly asks to erase a specific memory/topic,
   * preserving all unrelated 6-month history safely.
   */
  @Synchronized
  fun deleteMemoryEntries(
    c: Context,
    query: String,
    maxDays: Int = RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
  ): Pair<Int, List<String>> {
    val file = f(c)
    if (!file.exists()) return 0 to emptyList()
    val cleanQuery = query.trim().lowercase()
    if (cleanQuery.isBlank()) return 0 to emptyList()

    val stopWords =
      setOf("ডিলিট", "মুছে", "দাও", "ফেলো", "স্মৃতি", "মেমোরি", "কথা", "বিষয়ে", "সম্পর্কে", "delete", "remove", "memory")
    val tokens =
      cleanQuery
        .split(Regex("[\\s,।?!.;:\"'()\\[\\]{}/\\\\]+"))
        .map { it.trim() }
        .filter { it.length >= 2 && it !in stopWords }
        .ifEmpty { listOf(cleanQuery) }

    val cutoffMs = nowMs - (maxDays.coerceAtLeast(1).toLong() * MILLIS_PER_DAY)
    val allLines = file.readLines(Charsets.UTF_8)
    val kept = ArrayList<String>(allLines.size)
    val removedLines = ArrayList<String>()

    for (line in allLines) {
      if (line.isBlank()) continue
      val lower = line.lowercase()
      val ts = parseLineTimestampMs(line)
      val inWindow = ts == null || ts >= cutoffMs
      val matched =
        inWindow &&
          (lower.contains(cleanQuery) || tokens.all { lower.contains(it) })
      if (matched) {
        removedLines.add(line)
      } else {
        kept.add(line)
      }
    }

    if (removedLines.isNotEmpty()) {
      file.writeText(if (kept.isEmpty()) "" else kept.joinToString("\n") + "\n", Charsets.UTF_8)
      invalidateDigestCache()
    }
    val structRemoved = runCatching { LxrStructuredMemoryManager.removeMatchingFromStructured(c, query) }.getOrDefault(0)
    return maxOf(removedLines.size, structRemoved) to removedLines
  }

  @Volatile private var cachedDigestAtMs: Long = 0L
  @Volatile private var cachedDigestMaxChars: Int = -1
  @Volatile private var cachedDigestScope: String = ""
  @Volatile private var cachedDigestText: String = ""

  fun invalidateDigestCache() {
    cachedDigestAtMs = 0L
    cachedDigestMaxChars = -1
    cachedDigestScope = ""
    cachedDigestText = ""
  }

  private fun sanitizeLine(line: String): String =
    LxrStructuredMemoryManager.scrubSecrets(
      line
        .replace(Regex("\\bPriya\\b", RegexOption.IGNORE_CASE), "LXR--AI")
        .replace(Regex("\\bRiya AI\\b", RegexOption.IGNORE_CASE), "LXR--AI")
        .replace("প্রিয়া", "এল এক্স আর এ আই")
        .replace("রিয়া এআই", "এল এক্স আর এ আই")
        .replace("রিয়া", "এল এক্স আর এ আই")
        .replace("\n", " ")
        .trim()
    )

  @Synchronized
  fun remember(c: Context, line: String) {
    rememberAt(c, line, System.currentTimeMillis(), activePersonalityScopeId(c))
  }

  @Synchronized
  fun rememberForScope(c: Context, line: String, scopeId: String) {
    rememberAt(c, line, System.currentTimeMillis(), scopeId)
  }

  @Synchronized
  fun rememberAt(c: Context, line: String, timestampMs: Long, personalityScope: String = "") {
    val clean = sanitizeLine(line)
    if (clean.isBlank()) return
    val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timestampMs))
    val scopePrefix =
      if (personalityScope.isNotBlank() && !clean.startsWith("[SCOPE:", ignoreCase = true)) {
        "[SCOPE:${personalityScope.trim().lowercase(Locale.US)}] "
      } else ""
    val file = f(c)
    file.appendText("[$ts] $scopePrefix$clean\n")
    invalidateDigestCache()
    runCatching {
      LxrStructuredMemoryManager.appendStructuredEntry(
        context = c,
        rawContent = clean,
        timestampMs = timestampMs,
        personalityScope = personalityScope.trim().lowercase(Locale.US),
      )
    }
    writeCountSincePrune++
    if (writeCountSincePrune >= 50) {
      writeCountSincePrune = 0
      pruneOlderThanDays(c, RETENTION_DAYS, timestampMs)
    }
    if (file.length() > CAP) trim(file)
  }

  private fun parseLineTimestampMs(line: String): Long? {
    val m = TS_LINE_REGEX.matchEntire(line) ?: return null
    return try {
      SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(m.groupValues[1])?.time
    } catch (_: Exception) {
      null
    }
  }

  /**
   * Prunes conversation entries older than [days] days (default 30 days) while keeping the
   * entire rolling 1-month history intact on disk.
   */
  @Synchronized
  fun pruneOlderThanDays(
    c: Context,
    days: Int = RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
  ): Int {
    val file = f(c)
    if (!file.exists()) return 0
    val cutoffMs = nowMs - (days.coerceAtLeast(1).toLong() * MILLIS_PER_DAY)
    val allLines = file.readLines(Charsets.UTF_8)
    val kept = ArrayList<String>(allLines.size)
    var removed = 0
    for (line in allLines) {
      if (line.isBlank()) continue
      val tsMs = parseLineTimestampMs(line)
      if (tsMs != null && tsMs < cutoffMs) {
        removed++
      } else {
        kept.add(line)
      }
    }
    if (removed > 0) {
      file.writeText(if (kept.isEmpty()) "" else kept.joinToString("\n") + "\n", Charsets.UTF_8)
    }
    return removed
  }

  private fun trim(file: File) {
    val keep = (CAP * 0.8).toLong()
    val rest =
      RandomAccessFile(file, "r").use { r ->
        r.seek(file.length() - keep)
        r.readLine()
        ByteArray((file.length() - r.filePointer).toInt()).also { r.readFully(it) }
      }
    file.writeBytes(rest)
  }

  @Synchronized
  fun recent(c: Context, max: Int = 20000): String {
    val file = f(c)
    if (!file.exists()) return ""
    return RandomAccessFile(file, "r").use { r ->
      val start = maxOf(0L, r.length() - max)
      r.seek(start)
      if (start > 0L) {
        // Advance past partial UTF-8/line fragment so Bengali characters never tear
        r.readLine()
      }
      val rem = (r.length() - r.filePointer).coerceAtLeast(0L).toInt()
      ByteArray(rem).also { r.readFully(it) }.toString(Charsets.UTF_8)
    }
  }

  @Synchronized
  fun recentForScope(c: Context, scopeId: String = activePersonalityScopeId(c), max: Int = 6000): String {
    val raw = recent(c, max * 2)
    if (raw.isBlank()) return ""
    val targetScope = scopeId.trim().lowercase(Locale.US)
    val filtered =
      raw.lineSequence().filter { ln ->
        val scopeMatch = Regex("\\[SCOPE:([a-z0-9_]+)]", RegexOption.IGNORE_CASE).find(ln)
        val entryScope = scopeMatch?.groupValues?.getOrNull(1)?.lowercase(Locale.US).orEmpty()
        isScopeMemoryAllowed(entryScope, ln, targetScope)
      }.toList()
    return filtered.joinToString("\n").takeLast(max)
  }

  fun isScopeMemoryAllowed(entryScope: String, entryContent: String, targetScope: String): Boolean {
    val normTarget = targetScope.trim().lowercase(Locale.US)
    val normEntry = entryScope.trim().lowercase(Locale.US)
    // Strict per-mode + per-wife-sub-mode isolation: scoped entries belong exclusively to their own personality scope
    if (normEntry.isNotBlank() && normTarget.isNotBlank() && normEntry != normTarget) {
      return false
    }
    if (normEntry.isBlank() && normTarget.isNotBlank()) {
      val low = entryContent.lowercase(Locale.US)
      if (normTarget != LxrPersonalityMode.GIRLFRIEND.id) {
        if (low.contains("hi, jaan") || low.contains("সোনার জান") || low.contains("লক্ষ্মী জান") || low.contains("আই লাভ ইউ") || low.contains("girlfriend")) {
          return false
        }
      }
      if (normTarget == LxrPersonalityMode.FRIEND.id) {
        if (low.contains("বস:") || low.contains("my wife") || low.contains("আমার বউ") || low.contains("baby wife")) {
          return false
        }
      }
    }
    return true
  }

  fun build180DayDigest(
    c: Context,
    maxChars: Int = 4500,
    days: Int = RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
    activeScope: String = activePersonalityScopeId(c),
  ): String = build30DayDigest(c, maxChars, days, nowMs, activeScope)

  /**
   * Builds a compact day-by-day awareness digest across the past [days] days (default 180 days / 6 months)
   * filtered strictly by [activeScope] so personalities never leak context into each other.
   */
  @Synchronized
  fun build30DayDigest(
    c: Context,
    maxChars: Int = 4500,
    days: Int = RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
    activeScope: String = activePersonalityScopeId(c),
  ): String {
    val normScope = activeScope.trim().lowercase(Locale.US)
    if (days == RETENTION_DAYS && cachedDigestMaxChars == maxChars && cachedDigestScope == normScope && (nowMs - cachedDigestAtMs) in 0L..45_000L && cachedDigestText.isNotEmpty()) {
      return cachedDigestText
    }
    val file = f(c)
    if (!file.exists()) return ""
    val cutoffMs = nowMs - (days.toLong() * MILLIS_PER_DAY)
    val scopeRegex = Regex("\\[SCOPE:([a-z0-9_]+)]", RegexOption.IGNORE_CASE)
    // Fast bounded read (max 256 KB tail) so 64MiB logs never stall live WebSocket setup()
    val tailText =
      if (file.length() <= 262_144L) {
        file.readText(Charsets.UTF_8)
      } else {
        RandomAccessFile(file, "r").use { r ->
          val start = maxOf(0L, r.length() - 262_144L)
          r.seek(start)
          if (start > 0L) r.readLine()
          val rem = (r.length() - r.filePointer).coerceAtLeast(0L).toInt()
          ByteArray(rem).also { r.readFully(it) }.toString(Charsets.UTF_8)
        }
      }
    val lines =
      tailText.lineSequence().filter { line ->
        if (line.isBlank()) {
          false
        } else {
          val ts = parseLineTimestampMs(line)
          val inWindow = ts == null || ts >= cutoffMs
          if (!inWindow) false
          else {
            val entryScope = scopeRegex.find(line)?.groupValues?.getOrNull(1)?.lowercase(Locale.US).orEmpty()
            isScopeMemoryAllowed(entryScope, line, normScope)
          }
        }
      }.toList()
    if (lines.isEmpty()) return ""

    // Pick FACT lines + representative per-day highlights prior to the latest tail
    val groupedByDay = LinkedHashMap<String, MutableList<String>>()
    for (line in lines) {
      val day =
        if (line.length >= 11 && line.startsWith("[")) line.substring(1, 11) else "তারিখ-অজানা"
      groupedByDay.getOrPut(day) { mutableListOf() }.add(line)
    }
    val sb = StringBuilder()
    val dayKeys = groupedByDay.keys.toList()
    for (day in dayKeys) {
      val dayLines = groupedByDay[day].orEmpty()
      val factOrBossLines =
        dayLines.filter { it.contains("FACT:") || it.contains("Boss") || it.contains("[WhatsApp]") || it.contains("[imo]") || it.contains("[Messenger]") }
      val chosen =
        if (factOrBossLines.isNotEmpty()) {
          listOfNotNull(factOrBossLines.firstOrNull(), factOrBossLines.lastOrNull()).distinct()
        } else {
          listOfNotNull(dayLines.firstOrNull())
        }
      for (entry in chosen) {
        val compact = entry.take(150)
        if (sb.length + compact.length + 2 > maxChars) break
        sb.appendLine(compact)
      }
      if (sb.length >= maxChars) break
    }
    val built = sb.toString().trim()
    if (days == RETENTION_DAYS) {
      cachedDigestAtMs = nowMs
      cachedDigestMaxChars = maxChars
      cachedDigestScope = normScope
      cachedDigestText = built
    }
    return built
  }

  /**
   * Searches the entire rolling 30-day memory log using small clues, keywords, names, or dates.
   * Returns matched events with +/- 2 surrounding conversation lines for full context.
   */
  @Synchronized
  fun searchMemory(
    c: Context,
    query: String,
    maxDays: Int = RETENTION_DAYS,
    maxMatchedCenters: Int = 18,
    nowMs: Long = System.currentTimeMillis(),
  ): String {
    val dateRange = LxrStructuredMemoryManager.parseDhakaDateRangeQuery(query, nowMs)
    if (dateRange != null) {
      return LxrStructuredMemoryManager.queryStructuredMemory(c, query, nowMs = nowMs).formattedAnswerBn
    }
    val file = f(c)
    if (!file.exists()) {
      val structFallback = LxrStructuredMemoryManager.queryStructuredMemory(c, query, nowMs = nowMs)
      return if (structFallback.entries.isNotEmpty()) structFallback.formattedAnswerBn
      else "মেমোরিতে এখনো কোনো তথ্য সংরক্ষিত নেই বস।"
    }
    val qClean = query.trim().lowercase()
    val cutoffMs = nowMs - (maxDays.coerceAtLeast(1).toLong() * MILLIS_PER_DAY)
    val allLines =
      file.readLines(Charsets.UTF_8).filter { line ->
        if (line.isBlank()) false
        else {
          val ts = parseLineTimestampMs(line)
          ts == null || ts >= cutoffMs
        }
      }
    if (allLines.isEmpty()) return "গত $maxDays দিনের মধ্যে মেমোরিতে কোনো কথোপকথন পাওয়া যায়নি বস।"

    if (qClean.isBlank()) {
      return allLines.takeLast(25).joinToString("\n")
    }

    val stopWords =
      setOf(
        "কি", "কী", "করে", "বলেছিলাম", "বলেছ", "আগে", "দিন", "আগেকার", "মনে", "আছে",
        "কথা", "বিষয়ে", "সম্পর্কে", "ওই", "সেই", "একটা", "কিছু", "ছিল", "বস", "তুমি",
        "আমি", "একটু", "বলো", "the", "a", "an", "is", "was", "what", "when", "about", "remember",
      )
    val rawTokens =
      qClean
        .split(Regex("[\\s,।?!.;:\"'()\\[\\]{}/\\\\]+"))
        .map { it.trim() }
        .filter { it.length >= 2 }
    val clueTokens = rawTokens.filterNot { it in stopWords }.ifEmpty { rawTokens }

    // Support relative date clues ("গতকাল", "এক সপ্তাহ", "কয়দিন")
    val targetDaysBack =
      when {
        qClean.contains("গতকাল") || qClean.contains("yesterday") -> 1L..2L
        qClean.contains("পরশু") -> 2L..3L
        qClean.contains("সপ্তাহ") || qClean.contains("week") -> 4L..10L
        qClean.contains("১৫ দিন") || qClean.contains("দুই সপ্তাহ") -> 10L..20L
        qClean.contains("মাস") || qClean.contains("month") -> 0L..30L
        else -> null
      }

    data class ScoredIdx(val idx: Int, val score: Int)
    val scored = mutableListOf<ScoredIdx>()
    for (i in allLines.indices) {
      val line = allLines[i]
      val lower = line.lowercase()
      var score = 0
      if (lower.contains(qClean)) score += 12
      for (tok in clueTokens) {
        if (lower.contains(tok)) score += if (tok.length >= 4) 5 else 3
      }
      if (line.contains("FACT:")) score += 1
      if (targetDaysBack != null) {
        val ts = parseLineTimestampMs(line)
        if (ts != null) {
          val ageDays = (nowMs - ts) / MILLIS_PER_DAY
          if (ageDays in targetDaysBack) score += 4
        }
      }
      if (score >= 3) {
        scored.add(ScoredIdx(i, score))
      }
    }

    if (scored.isEmpty()) {
      val fallbackTail = allLines.takeLast(12).joinToString("\n")
      return "গত $maxDays দিনের মেমোরিতে '$query' সম্পর্কিত সরাসরি মিল পাওয়া যায়নি। সাম্প্রতিক তথ্য:\n$fallbackTail"
    }

    val topCenters =
      scored
        .sortedWith(compareByDescending<ScoredIdx> { it.score }.thenByDescending { it.idx })
        .take(maxMatchedCenters)
        .map { it.idx }

    val selectedIndices = sortedSetOf<Int>()
    for (center in topCenters) {
      val start = (center - 1).coerceAtLeast(0)
      val end = (center + 2).coerceAtMost(allLines.lastIndex)
      for (j in start..end) selectedIndices.add(j)
    }

    val sb = StringBuilder()
    sb.appendLine("গত $maxDays দিনের মেমোরি থেকে '$query' সূত্রের ফলাফল:")
    for (idx in selectedIndices) {
      val line = allLines[idx]
      if (sb.length + line.length + 2 > 5500) break
      sb.appendLine(line)
    }
    return sb.toString().trim()
  }

  // --- v2.52.0 Custom Models, Thinking, Pitch, Personality, Sleep, Overlays & Utilities ---

  fun customLiveModelName(c: Context): String =
    p(c).getString("customLiveModelName", DEFAULT_LIVE_MODEL)?.trim()?.ifBlank { DEFAULT_LIVE_MODEL }
      ?: DEFAULT_LIVE_MODEL

  fun setCustomLiveModelName(c: Context, name: String) {
    val clean = name.trim().ifBlank { DEFAULT_LIVE_MODEL }
    p(c).edit().putString("customLiveModelName", clean).commit()
    setModel(c, clean)
  }

  fun customCodeModelName(c: Context): String =
    p(c).getString("customCodeModelName", DEFAULT_CODE_MODEL)?.trim()?.ifBlank { DEFAULT_CODE_MODEL }
      ?: DEFAULT_CODE_MODEL

  fun setCustomCodeModelName(c: Context, name: String) {
    val clean = name.trim().ifBlank { DEFAULT_CODE_MODEL }
    p(c).edit().putString("customCodeModelName", clean).commit()
    RiyaState.customCodeModel.value = clean
  }

  fun thinkingModeEnabled(c: Context): Boolean = p(c).getBoolean("thinkingModeEnabled", false)

  fun setThinkingModeEnabled(c: Context, enabled: Boolean) {
    p(c).edit().putBoolean("thinkingModeEnabled", enabled).commit()
    RiyaState.thinkingModeEnabled.value = enabled
  }

  fun isJarvisModeActive(c: Context): Boolean = p(c).getBoolean("jarvisModeActive", false)

  fun lxrSelectionId(c: Context): String {
    if (isJarvisModeActive(c)) return JARVIS_OPTION_ID
    val stored = p(c).getString("lxrSelectionId", null)?.trim().orEmpty()
    if (stored.isNotBlank() && !stored.equals(JARVIS_OPTION_ID, ignoreCase = true)) {
      return stored
    }
    return if (thinkingModeEnabled(c)) "gemini-3.8-flash" else model(c)
  }

  fun setLxRSelection(c: Context, selectionId: String): LxrExecutionConfig {
    val cleanId = selectionId.trim()
    val isJarvis =
      cleanId.equals(JARVIS_OPTION_ID, ignoreCase = true) ||
        cleanId.equals("jarvis", ignoreCase = true) ||
        cleanId.equals("jarvis_hybrid", ignoreCase = true)
    if (isJarvis) {
      p(c).edit()
        .putBoolean("jarvisModeActive", true)
        .putString("lxrSelectionId", JARVIS_OPTION_ID)
        .putString("model", JARVIS_LIVE_MODEL)
        .putString("customLiveModelName", JARVIS_LIVE_MODEL)
        .putString("extraCriticalModel", JARVIS_HEAVY_MODEL)
        .putString("customCodeModelName", JARVIS_HEAVY_MODEL)
        .putBoolean("thinkingModeEnabled", true)
        .commit()
      RiyaState.jarvisModeActive.value = true
      RiyaState.currentSelectionId.value = JARVIS_OPTION_ID
      RiyaState.liveModelId.value = JARVIS_LIVE_MODEL
      RiyaState.extraCriticalModelId.value = JARVIS_HEAVY_MODEL
      RiyaState.customCodeModel.value = JARVIS_HEAVY_MODEL
      RiyaState.thinkingModeEnabled.value = true
      if (homeTheme(c) == HomeTheme.AI_GIRLFRIEND) {
        val restoredTheme =
          HomeTheme.fromId(p(c).getInt("prevThemeBeforeGfMode", HomeTheme.LXR_STUDIO.id))
            .takeIf { it != HomeTheme.AI_GIRLFRIEND } ?: HomeTheme.LXR_STUDIO
        val restoredMode =
          LxrPersonalityMode.fromId(p(c).getString("prevPersonalityBeforeGfTheme", LxrPersonalityMode.CARE.id))
            .takeIf { it != LxrPersonalityMode.GIRLFRIEND } ?: LxrPersonalityMode.CARE
        p(c).edit().remove("prevThemeBeforeGfMode").remove("prevPersonalityBeforeGfTheme").commit()
        setDesign(c, restoredTheme.id)
        if (personalityMode(c) == LxrPersonalityMode.GIRLFRIEND) {
          setPersonalityMode(c, restoredMode)
        }
      }
      return resolveExecutionConfig(c, taskType = "voice")
    }

    // Immediate reset: switching to ANY standard model strictly clears JARVIS Mode & dual routing.
    val isThinking =
      cleanId.equals("gemini-3.8-flash", ignoreCase = true) ||
        cleanId.equals("gemini_3_8_thinking", ignoreCase = true) ||
        cleanId.equals("3.8 Thinking", ignoreCase = true)
    val resolvedLive =
      when {
        isThinking -> JARVIS_LIVE_MODEL
        cleanId.startsWith("gemini-", ignoreCase = true) -> cleanId
        else -> liveVoiceModelById(cleanId).modelId
      }
    val resolvedSelId = if (isThinking) "gemini-3.8-flash" else resolvedLive

    p(c).edit()
      .putBoolean("jarvisModeActive", false)
      .putString("lxrSelectionId", resolvedSelId)
      .putString("model", resolvedLive)
      .putString("customLiveModelName", resolvedLive)
      .putBoolean("thinkingModeEnabled", isThinking)
      .apply {
        if (isThinking) {
          putString("extraCriticalModel", JARVIS_HEAVY_MODEL)
          putString("customCodeModelName", JARVIS_HEAVY_MODEL)
        }
      }
      .commit()

    RiyaState.jarvisModeActive.value = false
    RiyaState.currentSelectionId.value = resolvedSelId
    RiyaState.liveModelId.value = resolvedLive
    RiyaState.thinkingModeEnabled.value = isThinking
    if (isThinking) {
      RiyaState.extraCriticalModelId.value = JARVIS_HEAVY_MODEL
      RiyaState.customCodeModel.value = JARVIS_HEAVY_MODEL
    }
    return resolveExecutionConfig(c, taskType = "voice")
  }

  fun resolveExecutionConfig(c: Context, taskType: String = "voice"): LxrExecutionConfig {
    val jarvisActive = isJarvisModeActive(c)
    val normalizedTask = taskType.trim().lowercase()
    val isLiveCommandTask = normalizedTask in setOf("voice", "command", "quick", "casual")
    val isHeavyTask =
      !isLiveCommandTask &&
        normalizedTask in
        setOf("code", "reasoning", "risk-check", "architecture", "planning", "extra_critical", "analysis")
    return if (jarvisActive) {
      LxrExecutionConfig(
        selectionId = JARVIS_OPTION_ID,
        liveVoiceModelId = JARVIS_LIVE_MODEL,
        heavyTaskModelId = JARVIS_HEAVY_MODEL,
        jarvisModeActive = true,
        activeSystemPrompt = JARVIS_SYSTEM_PROMPT.trimIndent(),
        thinkingMode = true,
        badgeLabel =
          if (isHeavyTask) "JARVIS Heavy ($JARVIS_HEAVY_MODEL)"
          else "JARVIS Hybrid ($JARVIS_LIVE_MODEL + $JARVIS_HEAVY_MODEL)",
      )
    } else {
      val live = model(c)
      val thinking = thinkingModeEnabled(c)
      val heavy = if (thinking) JARVIS_HEAVY_MODEL else extraCriticalModel(c)
      LxrExecutionConfig(
        selectionId = lxrSelectionId(c),
        liveVoiceModelId = live,
        heavyTaskModelId = heavy,
        jarvisModeActive = false,
        activeSystemPrompt = "",
        thinkingMode = thinking,
        badgeLabel = if (thinking) "3.8 Thinking" else liveVoiceModelById(live).title,
      )
    }
  }

  fun voicePitch(c: Context): Float =
    p(c).getFloat("voicePitch", DEFAULT_VOICE_PITCH).coerceIn(MIN_VOICE_PITCH, MAX_VOICE_PITCH)

  fun setVoicePitch(c: Context, pitch: Float) {
    val clamped = pitch.coerceIn(MIN_VOICE_PITCH, MAX_VOICE_PITCH)
    p(c).edit().putFloat("voicePitch", clamped).commit()
    RiyaState.voicePitch.value = clamped
  }

  fun voicePitchLabelBn(pitch: Float): String {
    val clamped = pitch.coerceIn(MIN_VOICE_PITCH, MAX_VOICE_PITCH)
    val tag =
      when {
        clamped < 0.90f -> "গভীর ও শান্ত"
        clamped <= 1.08f -> "প্রাকৃতিক (ডিফল্ট)"
        clamped <= 1.24f -> "মিষ্টি ও কোমল"
        else -> "হালকা উঁচু সুর"
      }
    return String.format(Locale.US, "%.2fx • %s", clamped, tag)
  }

  fun personalityMode(c: Context): LxrPersonalityMode =
    LxrPersonalityMode.fromId(p(c).getString("personalityMode", LxrPersonalityMode.CARE.id))

  fun setPersonalityMode(c: Context, mode: LxrPersonalityMode) {
    p(c).edit().putString("personalityMode", mode.id).commit()
    RiyaState.personalityMode.value = mode
  }

  fun wifeSubPersonality(c: Context): WifeSubPersonality =
    WifeSubPersonality.fromId(p(c).getString("wifeSubPersonality", WifeSubPersonality.SWEET_CARING.id))

  fun setWifeSubPersonality(c: Context, sub: WifeSubPersonality) {
    p(c).edit().putString("wifeSubPersonality", sub.id).commit()
    RiyaState.wifeSubPersonality.value = sub
  }

  fun buildFirstSwitchIntroductionBn(
    mode: LxrPersonalityMode,
    wifeSub: WifeSubPersonality = WifeSubPersonality.SWEET_CARING,
    subChangedOnly: Boolean = false,
  ): String =
    when (mode) {
      LxrPersonalityMode.BOSS ->
        "Boss Mode সক্রিয়। আমি Boss Mode—এখন থেকে আত্মবিশ্বাসী ও নেতৃত্বপূর্ণ ভঙ্গিতে তোমাকে সাহায্য করব।"
      LxrPersonalityMode.BADASS ->
        "Badass Mode সক্রিয়। আমি Badass Mode—সোজাসাপ্টা ও নির্ভীকভাবে কথা বলব।"
      LxrPersonalityMode.FLIRTY_SWAG ->
        "Flirty Swag Mode সক্রিয়। আমি Flirty Swag Mode—মজার খুনসুটি ও স্টাইলিশ ভঙ্গিতে কথা বলব।"
      LxrPersonalityMode.FILMY ->
        "Filmy Mode সক্রিয়। আমি Filmy Mode—সিনেমাটিক আবেগ ও গল্পের আমেজে কথা বলব।"
      LxrPersonalityMode.MIRCHI ->
        "Mirchi Mode সক্রিয়। আমি Mirchi Mode—ঝাঁঝালো, চটপটে ও তীক্ষ্ণ রসবোধে কথা বলব।"
      LxrPersonalityMode.NEXUS ->
        "Nexus Mode সক্রিয়। আমি Nexus Mode—গোছানো, বিশ্লেষণধর্মী ও কাজ-কেন্দ্রিক ভঙ্গিতে সাহায্য করব।"
      LxrPersonalityMode.AURA ->
        "Aura Mode সক্রিয়। আমি Aura Mode—শান্ত, মনযোগী ও আন্তরিক সহানুভূতির সাথে পাশে থাকব।"
      LxrPersonalityMode.VORTEX ->
        "Vortex Mode সক্রিয়। আমি Vortex Mode—দ্রুত কার্যকর আইডিয়া ও ধাপে ধাপে সমাধান নিয়ে কাজ করব।"
      LxrPersonalityMode.EXTRA_CARING ->
        if (subChangedOnly) {
          "Wife Mode — ${wifeSub.titleEn} সক্রিয়। আমি Wife Mode (${wifeSub.titleBn})—এখন থেকে তোমার পছন্দের এই বউয়ের ভঙ্গিতেই কথা বলব।"
        } else {
          "Wife Mode — ${wifeSub.titleEn} সক্রিয়। আমি Wife Mode—তোমার পছন্দের ${wifeSub.titleBn} ভঙ্গিতে কথা বলব।"
        }
      LxrPersonalityMode.CARE ->
        "Dashing Lover Mode সক্রিয়। আমি Dashing Lover Mode—স্মার্ট, আত্মবিশ্বাসী ও যত্নশীল ভঙ্গিতে পাশে থাকব।"
      LxrPersonalityMode.FRIEND ->
        "Friend Mode সক্রিয়। আমি তোমার বন্ধু—চলো, বন্ধুর মতো কথা বলি।"
      LxrPersonalityMode.GIRLFRIEND ->
        "AI Girlfriend সক্রিয়। আমি AI Girlfriend—চলো, প্রাণ খুলে কথা বলি জান।"
      LxrPersonalityMode.DEVIL ->
        "DEVIL Mode সক্রিয় 😈🔥! ওহে দোস্ত, আমি এখন ডেভিল মুডে আছি — আজকে কিন্তু কোনো ফরমালিটি চলবে না!"
    }

  fun markPendingModeIntroduction(
    c: Context,
    mode: LxrPersonalityMode,
    wifeSub: WifeSubPersonality = wifeSubPersonality(c),
    subChangedOnly: Boolean = false,
  ) {
    val intro = buildFirstSwitchIntroductionBn(mode, wifeSub, subChangedOnly)
    p(c).edit()
      .putString("pendingModeIntroText", intro)
      .putString("pendingModeIntroKey", "${mode.id}:${wifeSub.id}")
      .commit()
  }

  fun peekPendingModeIntroduction(c: Context): String? =
    p(c).getString("pendingModeIntroText", "")?.trim()?.takeIf { it.isNotEmpty() }

  fun consumePendingModeIntroduction(c: Context): String? {
    val intro = peekPendingModeIntroduction(c) ?: return null
    clearPendingModeIntroduction(c)
    return intro
  }

  fun clearPendingModeIntroduction(c: Context) {
    p(c).edit()
      .remove("pendingModeIntroText")
      .remove("pendingModeIntroKey")
      .commit()
  }

  /**
   * Switches to any of the 13 personalities and deactivates JARVIS tactical lock when needed
   * so the newly selected personality immediately governs live voice and chat responses.
   * Also syncs the 4th AI Girlfriend visual theme cleanly without clobbering prior themes,
   * and queues a single-shot self-introduction when switching to a different mode.
   */
  fun activatePersonalityModeAndSyncExecution(
    c: Context,
    mode: LxrPersonalityMode,
    syncTheme: Boolean = true,
  ): LxrPersonalityMode {
    val previousMode = personalityMode(c)
    setPersonalityMode(c, mode)
    if (isJarvisModeActive(c)) {
      val fallbackLive =
        customLiveModelName(c).takeIf { it.isNotBlank() && !it.equals(JARVIS_OPTION_ID, true) }
          ?: DEFAULT_LIVE_MODEL
      p(c).edit()
        .putBoolean("jarvisModeActive", false)
        .putString("lxrSelectionId", fallbackLive)
        .commit()
      RiyaState.jarvisModeActive.value = false
      RiyaState.currentSelectionId.value = fallbackLive
    }
    if (syncTheme) {
      val currentTheme = homeTheme(c)
      if (mode == LxrPersonalityMode.GIRLFRIEND) {
        if (currentTheme != HomeTheme.AI_GIRLFRIEND) {
          p(c).edit().putInt("prevThemeBeforeGfMode", currentTheme.id).commit()
          setDesign(c, HomeTheme.AI_GIRLFRIEND.id)
        }
      } else if (previousMode == LxrPersonalityMode.GIRLFRIEND || currentTheme == HomeTheme.AI_GIRLFRIEND) {
        if (currentTheme == HomeTheme.AI_GIRLFRIEND) {
          val savedThemeId = p(c).getInt("prevThemeBeforeGfMode", HomeTheme.LXR_STUDIO.id)
          val restoredTheme =
            HomeTheme.fromId(savedThemeId).takeIf { it != HomeTheme.AI_GIRLFRIEND }
              ?: HomeTheme.LXR_STUDIO
          p(c).edit().remove("prevThemeBeforeGfMode").commit()
          setDesign(c, restoredTheme.id)
        }
      }
    }
    if (mode != previousMode) {
      markPendingModeIntroduction(c, mode, wifeSubPersonality(c), subChangedOnly = false)
    }
    return mode
  }

  fun selectWifeSubPersonalityAndSync(
    c: Context,
    sub: WifeSubPersonality,
    syncTheme: Boolean = true,
  ): WifeSubPersonality {
    val prevMode = personalityMode(c)
    val prevSub = wifeSubPersonality(c)
    setWifeSubPersonality(c, sub)
    activatePersonalityModeAndSyncExecution(c, LxrPersonalityMode.EXTRA_CARING, syncTheme = syncTheme)
    if (prevMode != LxrPersonalityMode.EXTRA_CARING || prevSub != sub) {
      markPendingModeIntroduction(
        c = c,
        mode = LxrPersonalityMode.EXTRA_CARING,
        wifeSub = sub,
        subChangedOnly = (prevMode == LxrPersonalityMode.EXTRA_CARING),
      )
    }
    return sub
  }

  fun activePersonalityScopeId(c: Context): String {
    if (isJarvisModeActive(c)) return "jarvis"
    val mode = personalityMode(c)
    return if (mode == LxrPersonalityMode.EXTRA_CARING) {
      "extra_caring_${wifeSubPersonality(c).id}"
    } else {
      mode.id
    }
  }

  fun personalityCustomInstructions(c: Context, mode: LxrPersonalityMode): String =
    p(c).getString("personality_custom_inst_${mode.id}", "")?.trim()?.take(2000) ?: ""

  fun setPersonalityCustomInstructions(c: Context, mode: LxrPersonalityMode, instructions: String) =
    p(c).edit().putString("personality_custom_inst_${mode.id}", instructions.trim().take(2000)).commit()

  fun personalityAssistantName(c: Context, mode: LxrPersonalityMode): String {
    val perMode = p(c).getString("personality_ai_name_${mode.id}", "")?.trim().orEmpty()
    return perMode.ifBlank { aiSpokenName(c) }
  }

  fun setPersonalityAssistantName(c: Context, mode: LxrPersonalityMode, name: String) {
    val clean = name.trim()
    val ed = p(c).edit()
    if (clean.isBlank()) ed.remove("personality_ai_name_${mode.id}")
    else ed.putString("personality_ai_name_${mode.id}", clean.take(40))
    ed.commit()
  }

  fun personalityUserNickname(c: Context, mode: LxrPersonalityMode): String {
    if (mode == LxrPersonalityMode.FRIEND) return "বন্ধু"
    val perMode = p(c).getString("personality_nickname_${mode.id}", "")?.trim().orEmpty()
    if (perMode.isNotBlank()) return perMode
    return when (mode) {
      LxrPersonalityMode.GIRLFRIEND -> "জান"
      LxrPersonalityMode.DEVIL -> "দোস্ত"
      else -> ownerDisplayName(c)
    }
  }

  fun setPersonalityUserNickname(c: Context, mode: LxrPersonalityMode, nickname: String) {
    val clean = nickname.trim()
    val ed = p(c).edit()
    if (clean.isBlank()) ed.remove("personality_nickname_${mode.id}")
    else ed.putString("personality_nickname_${mode.id}", clean.take(40))
    ed.commit()
  }

  fun defaultGreetingTemplate(mode: LxrPersonalityMode): String =
    when (mode) {
      LxrPersonalityMode.GIRLFRIEND -> "Hi, {nickname} — I'm {assistant}. আজ মন কেমন আছে? কীভাবে সাহায্য করবো?"
      LxrPersonalityMode.BOSS -> "{nickname}, আমি {assistant}। লক্ষ্য পরিষ্কার — বলো কোন কাজ থেকে শুরু করবো।"
      LxrPersonalityMode.FRIEND -> "আরে বন্ধু! কী খবর? 😂 আমি {assistant} — বলো আজ কী নিয়ে আড্ডা দেবো বা কাজ করবো!"
      LxrPersonalityMode.EXTRA_CARING -> "{nickname}, আমি {assistant}। সব ঠিক আছে তো? বলো কী করতে হবে।"
      LxrPersonalityMode.CARE -> "{nickname}, আমি {assistant} — সবসময় স্মার্ট, স্টাইলিশ আর তোমার পাশেই আছি। বলো কী করতে হবে।"
      LxrPersonalityMode.BADASS -> "{nickname}, আমি {assistant}। সোজা কথায় বলো — কী করতে হবে?"
      LxrPersonalityMode.FLIRTY_SWAG -> "হেই {nickname}, আমি {assistant} — মুড আর স্টাইল দুটোই রেডি, কী প্ল্যান আজকের?"
      LxrPersonalityMode.FILMY -> "লাইটস, ক্যামেরা, অ্যাকশন {nickname}! আমি {assistant} — আজকের গল্পটা কোথা থেকে শুরু হবে?"
      LxrPersonalityMode.MIRCHI -> "হ্যাঁ {nickname}, আমি {assistant} — বেশি ভণিতা বাদ, ঝটপট বলো তো কী লাগবে!"
      LxrPersonalityMode.NEXUS -> "{nickname}, {assistant} অনলাইন। কাজ, লক্ষ্য বা ডেটা বলো — বিশ্লেষণ করে দিচ্ছি।"
      LxrPersonalityMode.AURA -> "{nickname}, আমি {assistant}। মন শান্ত করে বলো — আজ কী নিয়ে ভাবছো?"
      LxrPersonalityMode.VORTEX -> "{nickname}, আমি {assistant}। সমস্যা বা আইডিয়াটা দাও — দ্রুত কার্যকর সমাধান বের করছি।"
      LxrPersonalityMode.DEVIL -> "ওরে {nickname}! কী অবস্থা রে? আমি {assistant} 😈 — আজকে কী গপ্পো বা দুষ্টুমি প্ল্যান করলি বল!"
    }

  fun personalityGreetingStyle(c: Context, mode: LxrPersonalityMode): String {
    val saved = p(c).getString("personality_greeting_${mode.id}", "")?.trim().orEmpty()
    return saved.ifBlank { defaultGreetingTemplate(mode) }
  }

  fun setPersonalityGreetingStyle(c: Context, mode: LxrPersonalityMode, greeting: String) {
    val clean = greeting.trim()
    val ed = p(c).edit()
    if (clean.isBlank()) ed.remove("personality_greeting_${mode.id}")
    else ed.putString("personality_greeting_${mode.id}", clean.take(300))
    ed.commit()
  }

  fun buildFormattedGreeting(c: Context, mode: LxrPersonalityMode): String {
    val assistant = personalityAssistantName(c, mode)
    val nickname = personalityUserNickname(c, mode)
    return personalityGreetingStyle(c, mode)
      .replace("{assistant}", assistant, ignoreCase = true)
      .replace("[Assistant Name]", assistant, ignoreCase = true)
      .replace("{nickname}", nickname, ignoreCase = true)
      .replace("[Nickname]", nickname, ignoreCase = true)
  }

  fun resetPersonalityCustomizationToDefault(c: Context, mode: LxrPersonalityMode) {
    p(c).edit()
      .remove("personality_custom_inst_${mode.id}")
      .remove("personality_ai_name_${mode.id}")
      .remove("personality_nickname_${mode.id}")
      .remove("personality_greeting_${mode.id}")
      .commit()
  }

  fun isSleeping(c: Context): Boolean = p(c).getBoolean("isSleeping", false)

  fun setSleeping(c: Context, sleeping: Boolean) {
    p(c).edit().putBoolean("isSleeping", sleeping).commit()
    RiyaState.isSleeping.value = sleeping
  }

  fun wakeSensitivity(c: Context): WakeSensitivity {
    val raw = p(c).getString("wakeSensitivity", WakeSensitivity.NORMAL.name)
    return WakeSensitivity.entries.firstOrNull { it.name == raw } ?: WakeSensitivity.NORMAL
  }

  fun setWakeSensitivity(c: Context, sensitivity: WakeSensitivity) =
    p(c).edit().putString("wakeSensitivity", sensitivity.name).commit()

  fun wakeSamplesJson(c: Context): String = p(c).getString("wakeSamplesJson", "[]") ?: "[]"

  fun setWakeSamplesJson(c: Context, json: String) =
    p(c).edit().putString("wakeSamplesJson", json).commit()

  fun ownerDisplayName(c: Context): String =
    p(c).getString("ownerDisplayName", "বস")?.trim()?.ifBlank { "বস" } ?: "বস"

  fun setOwnerDisplayName(c: Context, name: String) =
    p(c).edit().putString("ownerDisplayName", name.trim().ifBlank { "বস" }).commit()

  fun aiSpokenName(c: Context): String =
    p(c).getString("aiSpokenName", "LxR")?.trim()?.ifBlank { "LxR" } ?: "LxR"

  fun setAiSpokenName(c: Context, name: String) =
    p(c).edit().putString("aiSpokenName", name.trim().ifBlank { "LxR" }).commit()

  fun appBrandName(c: Context): String =
    p(c).getString("appBrandName", "LXR--AI")?.trim()?.ifBlank { "LXR--AI" } ?: "LXR--AI"

  fun setAppBrandName(c: Context, name: String) =
    p(c).edit().putString("appBrandName", name.trim().ifBlank { "LXR--AI" }).commit()

  fun bdCountryCode(c: Context): String =
    p(c).getString("bdCountryCode", "880")?.filter { it.isDigit() }?.ifBlank { "880" } ?: "880"

  fun setBdCountryCode(c: Context, code: String) =
    p(c).edit().putString("bdCountryCode", code.filter { it.isDigit() }.ifBlank { "880" }).commit()

  fun notifyOnIncomingMsg(c: Context): Boolean = p(c).getBoolean("notifyOnIncomingMsg", true)

  fun setNotifyOnIncomingMsg(c: Context, enabled: Boolean) =
    p(c).edit().putBoolean("notifyOnIncomingMsg", enabled).commit()

  fun autoReplySendDelaySec(c: Context): Int =
    p(c).getInt("autoReplySendDelaySec", 3).coerceIn(2, 5)

  fun setAutoReplySendDelaySec(c: Context, sec: Int) =
    p(c).edit().putInt("autoReplySendDelaySec", sec.coerceIn(2, 5)).commit()

  fun personalProfileBio(c: Context): String =
    p(c).getString("personalProfileBio", "")?.take(3000) ?: ""

  fun setPersonalProfileBio(c: Context, bio: String) =
    p(c).edit().putString("personalProfileBio", bio.take(3000)).commit()

  fun automationControlState(c: Context): AutomationControlState {
    val raw = p(c).getString("automationState", AutomationControlState.ACTIVE.name)
    return AutomationControlState.entries.firstOrNull { it.name == raw }
      ?: AutomationControlState.ACTIVE
  }

  fun setAutomationControlState(c: Context, state: AutomationControlState) {
    p(c).edit().putString("automationState", state.name).commit()
    RiyaState.automationState.value = state
  }

  fun edgeGlowConfig(c: Context): EdgeGlowConfig {
    val sp = p(c)
    val modeRaw = sp.getString("edgeGlowMode", OverlayDisplayMode.ALWAYS_ON.name)
    val mode = OverlayDisplayMode.entries.firstOrNull { it.name == modeRaw } ?: OverlayDisplayMode.ALWAYS_ON
    return EdgeGlowConfig(
      enabled = sp.getBoolean("edgeGlowEnabled", false),
      displayMode = mode,
      isRainbow = sp.getBoolean("edgeGlowRainbow", true),
      colorArgb = sp.getLong("edgeGlowColor", 0xFF00E5FFL),
      brightnessPercent = sp.getInt("edgeGlowBrightness", 86).coerceIn(15, 100),
      thicknessDp = sp.getInt("edgeGlowThickness", 13).coerceIn(4, 24),
      rainbowSpeedPercent = sp.getInt("edgeGlowRainbowSpeed", 83).coerceIn(15, 100),
    )
  }

  fun setEdgeGlowConfig(c: Context, cfg: EdgeGlowConfig) {
    p(c).edit()
      .putBoolean("edgeGlowEnabled", cfg.enabled)
      .putString("edgeGlowMode", cfg.displayMode.name)
      .putBoolean("edgeGlowRainbow", cfg.isRainbow)
      .putLong("edgeGlowColor", cfg.colorArgb)
      .putInt("edgeGlowBrightness", cfg.brightnessPercent.coerceIn(15, 100))
      .putInt("edgeGlowThickness", cfg.thicknessDp.coerceIn(4, 24))
      .putInt("edgeGlowRainbowSpeed", cfg.rainbowSpeedPercent.coerceIn(15, 100))
      .commit()
  }

  fun cameraPillConfig(c: Context): CameraPillConfig {
    val sp = p(c)
    val posRaw = sp.getString("camPillPos", CameraPillPosition.OVER_CAMERA.name)
    val pos =
      CameraPillPosition.entries.firstOrNull { it.name == posRaw } ?: CameraPillPosition.OVER_CAMERA
    return CameraPillConfig(
      enabled = sp.getBoolean("camPillEnabled", false),
      position = pos,
      sizePercent = sp.getInt("camPillSize", 100).coerceIn(70, 140),
      topMarginDp = sp.getInt("camPillTopMargin", 10).coerceIn(0, 140),
    )
  }

  fun setCameraPillConfig(c: Context, cfg: CameraPillConfig) {
    p(c).edit()
      .putBoolean("camPillEnabled", cfg.enabled)
      .putString("camPillPos", cfg.position.name)
      .putInt("camPillSize", cfg.sizePercent.coerceIn(70, 140))
      .putInt("camPillTopMargin", cfg.topMarginDp.coerceIn(0, 140))
      .commit()
  }

  fun googleOAuthClientId(c: Context): String =
    p(c).getString("googleOAuthClientId", "")?.trim() ?: ""

  fun setGoogleOAuthClientId(c: Context, clientId: String) =
    p(c).edit().putString("googleOAuthClientId", clientId.trim()).commit()

  fun youtubeDataApiKey(c: Context): String =
    p(c).getString("youtubeDataApiKey", "")?.trim() ?: ""

  fun setYoutubeDataApiKey(c: Context, apiKey: String) =
    p(c).edit().putString("youtubeDataApiKey", apiKey.trim()).commit()

  fun hasCompletedFirstEverVoiceGreeting(c: Context): Boolean =
    p(c).getBoolean("hasCompletedFirstEverVoiceGreeting", false)

  fun setCompletedFirstEverVoiceGreeting(c: Context, completed: Boolean) =
    p(c).edit().putBoolean("hasCompletedFirstEverVoiceGreeting", completed).commit()

  fun lastVoiceSessionEndedAtMs(c: Context): Long =
    p(c).getLong("lastVoiceSessionEndedAtMs", 0L)

  fun setLastVoiceSessionEndedAtMs(c: Context, tsMs: Long) =
    p(c).edit().putLong("lastVoiceSessionEndedAtMs", tsMs).commit()

  fun lastVoiceConversationSummary(c: Context): String =
    p(c).getString("lastVoiceConversationSummary", "")?.trim() ?: ""

  fun setLastVoiceConversationSummary(c: Context, summary: String) =
    p(c).edit().putString("lastVoiceConversationSummary", summary.trim().take(600)).commit()

  fun activeConversationId(c: Context): String =
    p(c).getString("activeConversationId", "")?.trim() ?: ""

  fun setActiveConversationId(c: Context, convId: String) =
    p(c).edit().putString("activeConversationId", convId.trim()).commit()

  fun lastInterruptedSpeechText(c: Context): String =
    p(c).getString("lastInterruptedSpeechText", "")?.trim() ?: ""

  fun lastInterruptedSpeechAtMs(c: Context): Long =
    p(c).getLong("lastInterruptedSpeechAtMs", 0L)

  fun setLastInterruptedSpeech(c: Context, text: String, tsMs: Long = System.currentTimeMillis()) {
    val clean = text.trim()
    if (clean.length < 4) return
    p(c).edit()
      .putString("lastInterruptedSpeechText", clean.take(1200))
      .putLong("lastInterruptedSpeechAtMs", tsMs)
      .commit()
  }

  fun clearLastInterruptedSpeech(c: Context) {
    p(c).edit()
      .remove("lastInterruptedSpeechText")
      .remove("lastInterruptedSpeechAtMs")
      .commit()
  }

  fun acceptedYoutubeInvitationsJson(c: Context): String =
    p(c).getString("acceptedYoutubeInvitationsJson", "[]") ?: "[]"

  fun setAcceptedYoutubeInvitationsJson(c: Context, json: String) =
    p(c).edit().putString("acceptedYoutubeInvitationsJson", json).commit()

  fun youtubeManagerAccountEmail(c: Context): String =
    p(c).getString("youtubeManagerAccountEmail", "")?.trim() ?: ""

  fun setYoutubeManagerAccountEmail(c: Context, email: String) =
    p(c).edit().putString("youtubeManagerAccountEmail", email.trim()).commit()

  fun appClosedByUser(c: Context): Boolean =
    p(c).getBoolean("appClosedByUser", false)

  fun setAppClosedByUser(c: Context, closed: Boolean) =
    p(c).edit().putBoolean("appClosedByUser", closed).commit()

  fun cachedGmailInboxJson(c: Context): String =
    p(c).getString("cachedGmailInboxJson", "[]") ?: "[]"

  fun setCachedGmailInboxJson(c: Context, json: String) =
    p(c).edit().putString("cachedGmailInboxJson", json).commit()

  // --- ElevenLabs TTS Provider Configuration (Optional alongside Gemini 3.1 Flash TTS) ---

  fun ttsProviderId(c: Context): String =
    p(c).getString("ttsProviderId", "gemini")?.trim()?.lowercase(Locale.US) ?: "gemini"

  fun setTtsProviderId(c: Context, providerId: String) =
    p(c).edit().putString("ttsProviderId", providerId.trim().lowercase(Locale.US)).commit()

  fun elevenLabsEnabled(c: Context): Boolean = p(c).getBoolean("elevenLabsEnabled", false)

  fun setElevenLabsEnabled(c: Context, enabled: Boolean) =
    p(c).edit().putBoolean("elevenLabsEnabled", enabled).commit()

  fun elevenLabsApiKey(c: Context): String = p(c).getString("elevenLabsApiKey", "")?.trim() ?: ""

  fun setElevenLabsApiKey(c: Context, key: String) =
    p(c).edit().putString("elevenLabsApiKey", key.trim()).commit()

  fun elevenLabsVoiceId(c: Context): String =
    p(c).getString("elevenLabsVoiceId", "EXAVITQu4vr4xnSDxMaL")?.trim()?.ifBlank { "EXAVITQu4vr4xnSDxMaL" }
      ?: "EXAVITQu4vr4xnSDxMaL"

  fun setElevenLabsVoiceId(c: Context, voiceId: String) =
    p(c).edit().putString("elevenLabsVoiceId", voiceId.trim()).commit()

  fun elevenLabsModelId(c: Context): String =
    p(c).getString("elevenLabsModelId", "eleven_multilingual_v2")?.trim()?.ifBlank { "eleven_multilingual_v2" }
      ?: "eleven_multilingual_v2"

  fun setElevenLabsModelId(c: Context, modelId: String) =
    p(c).edit().putString("elevenLabsModelId", modelId.trim()).commit()

  fun elevenLabsLanguage(c: Context): String =
    p(c).getString("elevenLabsLanguage", "bn")?.trim()?.ifBlank { "bn" } ?: "bn"

  fun setElevenLabsLanguage(c: Context, lang: String) =
    p(c).edit().putString("elevenLabsLanguage", lang.trim()).commit()

  fun elevenLabsStability(c: Context): Float =
    p(c).getFloat("elevenLabsStability", 0.45f).coerceIn(0f, 1f)

  fun setElevenLabsStability(c: Context, v: Float) =
    p(c).edit().putFloat("elevenLabsStability", v.coerceIn(0f, 1f)).commit()

  fun elevenLabsSimilarity(c: Context): Float =
    p(c).getFloat("elevenLabsSimilarity", 0.78f).coerceIn(0f, 1f)

  fun setElevenLabsSimilarity(c: Context, v: Float) =
    p(c).edit().putFloat("elevenLabsSimilarity", v.coerceIn(0f, 1f)).commit()

  fun elevenLabsStyle(c: Context): Float =
    p(c).getFloat("elevenLabsStyle", 0.35f).coerceIn(0f, 1f)

  fun setElevenLabsStyle(c: Context, v: Float) =
    p(c).edit().putFloat("elevenLabsStyle", v.coerceIn(0f, 1f)).commit()

  fun elevenLabsSpeed(c: Context): Float =
    p(c).getFloat("elevenLabsSpeed", 1.0f).coerceIn(0.7f, 1.2f)

  fun setElevenLabsSpeed(c: Context, v: Float) =
    p(c).edit().putFloat("elevenLabsSpeed", v.coerceIn(0.7f, 1.2f)).commit()

  // --- Global UI Theme Preferences: Dark Mode & System Mode (v2.70.3) ---

  fun darkModeEnabled(c: Context): Boolean = p(c).getBoolean("darkModeEnabled", false)

  fun setDarkModeEnabled(c: Context, enabled: Boolean) {
    p(c).edit().putBoolean("darkModeEnabled", enabled).commit()
    RiyaState.darkModeEnabled.value = enabled
  }

  fun systemThemeEnabled(c: Context): Boolean = p(c).getBoolean("systemThemeEnabled", false)

  fun setSystemThemeEnabled(c: Context, enabled: Boolean) {
    p(c).edit().putBoolean("systemThemeEnabled", enabled).commit()
    RiyaState.systemThemeEnabled.value = enabled
  }

  fun isEffectiveDarkTheme(c: Context, systemInDarkTheme: Boolean): Boolean =
    if (systemThemeEnabled(c)) systemInDarkTheme else darkModeEnabled(c)
}


