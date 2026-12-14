package com.example.service

import android.content.Context
import android.os.SystemClock
import com.example.data.LxrStructuredMemoryManager
import com.example.data.LxrTimingConfig
import com.example.data.ReplyDelayOption
import com.example.data.Store
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class BrainPipelineStage {
  UNDERSTAND,
  CLARIFY,
  REASON,
  PLAN,
  DECIDE,
  EXECUTE,
  VERIFY,
  IMPROVE,
  RESPOND,
}

enum class VoiceStartMode(val labelBn: String) {
  COLD_START("Cold Start"),
  WARM_SESSION("Warm Session / Reuse"),
  RECONNECT("Reconnect"),
  MODEL_SWITCH("Model Switch"),
  APP_RESUME("App Resume"),
}

enum class ActivationClassification(val labelBn: String) {
  FIRST_EVER_ACTIVATION("প্রথমবার সক্রিয়করণ"),
  CONTEXT_CONTINUATION("পূর্ববর্তী কাজের ধারাবাহিকতা"),
  RECENT_RETURN("স্বল্প বিরতির পর ফেরা"),
  LONG_GAP_RETURN("দীর্ঘ বিরতির পর ফেরা"),
  POST_APP_RESTART("অ্যাপ রিস্টার্টের পর পুনরায় চালু"),
  UNKNOWN_CONTEXT("নতুন সাধারণ সক্রিয়করণ"),
}

data class OpeningPolicyDecision(
  val classification: ActivationClassification,
  val shouldSpeakOpeningGreeting: Boolean,
  val greetingTextBn: String,
  val markFirstEverCompleted: Boolean,
  val silentMicReadyImmediately: Boolean,
  val contextDirectiveHintBn: String,
  val cancellableByBossSpeech: Boolean = true,
)

enum class LxrCognitiveTaskState(val labelBn: String) {
  RECEIVED("গৃহীত"),
  UNDERSTANDING("বিশ্লেষণ চলছে"),
  CLARIFICATION_REQUIRED("স্পষ্টীকরণ প্রয়োজন"),
  READY("প্রস্তুত"),
  RUNNING("চলমান"),
  WAITING_EXTERNAL("বাহ্যিক অনুমোদন/প্রতিক্রিয়ার অপেক্ষায়"),
  PAUSED("বিরতিতে"),
  RETRYING("পুনঃচেষ্টা চলছে"),
  COMPLETED("যাচাইকৃত সম্পন্ন"),
  FAILED("ব্যর্থ"),
  CANCELLED("বাতিল"),
}

enum class LxrBlockerCategory(val labelBn: String, val suggestionBn: String) {
  NONE("কোনো বাধা নেই", ""),
  NETWORK("ইন্টারনেট/নেটওয়ার্ক সমস্যা", "Wi-Fi বা মোবাইল ডাটা সংযোগ যাচাই করে আবার চেষ্টা করবো।"),
  PERMISSION("অনুমতি/পারমিশন বন্ধ", "সংশ্লিষ্ট সিস্টেম অনুমতি চালু করলে কাজটি এগোবে।"),
  API_AUTH_OR_QUOTA("API Key বা অনুমোদন সীমা", "API Key বা Google চ্যানেল সংযোগ পরীক্ষা করা প্রয়োজন।"),
  MISSING_INPUT("প্রয়োজনীয় তথ্য অসম্পূর্ণ", "অসম্পূর্ণ তথ্যটি বললেই বাকি ধাপ চালাবো।"),
  RATE_LIMIT("সার্ভার রেট লিমিট", "কয়েক সেকেন্ড অপেক্ষা করে নিরাপদভাবে রিট্রাই করবো।"),
  OS_RESTRICTION("অ্যান্ড্রয়েড OS সীমাবদ্ধতা", "OS নিরাপত্তা সীমাবদ্ধতার কারণে বিকল্প বা ম্যানুয়াল ধাপ লাগবে।"),
  TIMEOUT("রেসপন্স টাইমআউট", "সংযোগ পরীক্ষা করে রিট্রাই করা যাবে।"),
  UNKNOWN("অজানা কারিগরি ত্রুটি", "বিস্তারিত লগ যাচাই করে পরবর্তী ধাপ ঠিক করবো।"),
}

enum class CognitiveRouteAction {
  DIRECT_EXECUTE,
  ASK_ONE_CLARIFICATION,
  RESUME_TASK,
  DELEGATE_BY_BOSS_CHOICE,
  NOISE_RETRY,
  CONFLICT_RESOLUTION,
}

data class CognitiveUnderstandingResult(
  val rawInput: String,
  val pipelineTrace: List<BrainPipelineStage>,
  val routeAction: CognitiveRouteAction,
  val domainPool: AgentDomainPool,
  val needsClarification: Boolean,
  val clarificationQuestionBn: String?,
  val inferredAssumptionsBn: String?,
  val missingInputs: List<String>,
  val resumableTask: LxrActivityRecord?,
  val timelineAnswerHintBn: String?,
  val promptAugmentationBn: String,
)

data class VoiceStartupTraceSnapshot(
  val sessionTag: String,
  val startMode: VoiceStartMode,
  val t0MicTapMs: Long,
  val t1AudioRouteMs: Long,
  val t2WsSetupCompleteMs: Long,
  val t3MicStartedMs: Long,
  val t4FirstMicFrameMs: Long,
  val t5FirstWsAudioSendMs: Long,
  val t6FirstModelRespMs: Long,
  val t7QueueEndMs: Long,
  val t8FirstAudiblePlaybackMs: Long,
  val replyDelayConfiguredMs: Long,
  val pingIntervalSec: Long,
  val micChunkBytes: Int,
  val audioRecordMinBytes: Int,
  val audioTrackMultiplier: Int,
  val reconnectDelayMs: Long,
) {
  val tapToWsReadyMs: Long
    get() = if (t2WsSetupCompleteMs >= t0MicTapMs && t0MicTapMs > 0L) t2WsSetupCompleteMs - t0MicTapMs else -1L

  val tapToMicListeningMs: Long
    get() = if (t3MicStartedMs >= t0MicTapMs && t0MicTapMs > 0L) t3MicStartedMs - t0MicTapMs else -1L

  val tapToFirstAudioSentMs: Long
    get() = if (t5FirstWsAudioSendMs >= t0MicTapMs && t0MicTapMs > 0L) t5FirstWsAudioSendMs - t0MicTapMs else -1L

  val tapToFirstModelRespMs: Long
    get() = if (t6FirstModelRespMs >= t0MicTapMs && t0MicTapMs > 0L) t6FirstModelRespMs - t0MicTapMs else -1L

  val tapToFirstAudibleMs: Long
    get() = if (t8FirstAudiblePlaybackMs >= t0MicTapMs && t0MicTapMs > 0L) t8FirstAudiblePlaybackMs - t0MicTapMs else -1L

  fun isPriyaTimingCompliant(): Boolean = isUltraFastTimingCompliant()

  fun isUltraFastTimingCompliant(): Boolean =
    pingIntervalSec == LxrTimingConfig.WS_PING_INTERVAL_SEC &&
      micChunkBytes == LxrTimingConfig.MIC_CHUNK_BYTES &&
      audioRecordMinBytes >= LxrTimingConfig.MIN_AUDIO_RECORD_BUFFER_BYTES &&
      audioTrackMultiplier == LxrTimingConfig.AUDIO_TRACK_BUFFER_MULTIPLIER &&
      reconnectDelayMs == LxrTimingConfig.RECONNECT_BASE_DELAY_MS

  fun toReportBn(): String =
    buildString {
      append("ভয়েস স্টার্টআপ টাইমলাইন (${startMode.labelBn}): ")
      append("অডিও রুট=${delta(t1AudioRouteMs)}ms, ")
      append("লাইভ সংযোগ=${delta(t2WsSetupCompleteMs)}ms, ")
      append("মাইক চালু=${delta(t3MicStartedMs)}ms, ")
      append("প্রথম অডিও ফ্রেম=${delta(t4FirstMicFrameMs)}ms, ")
      append("প্রথম আপলিঙ্ক=${delta(t5FirstWsAudioSendMs)}ms, ")
      append("মডেল উত্তর=${delta(t6FirstModelRespMs)}ms, ")
      append("প্লেব্যাক শুরু=${delta(t8FirstAudiblePlaybackMs)}ms। ")
      append("রিপ্লাই ডিলে=${replyDelayConfiguredMs}ms, পিং=${pingIntervalSec}s, চাংক=${micChunkBytes}B।")
    }

  private fun delta(markMs: Long): Long =
    if (t0MicTapMs > 0L && markMs >= t0MicTapMs) markMs - t0MicTapMs else -1L
}

/**
 * High-precision monotonic T0..T8 latency instrumentation for LXR--AI Live Voice pipeline.
 * Tracks Cold Start, Warm Reuse, Reconnect, Model Switch, and App Resume without synthetic placeholders.
 */
object LxrVoiceStartupTracer {
  @Volatile var clockProvider: () -> Long = { SystemClock.elapsedRealtime() }

  private val lock = Any()
  @Volatile private var currentTag = ""
  @Volatile private var startMode = VoiceStartMode.COLD_START
  @Volatile private var t0 = 0L
  @Volatile private var t1 = 0L
  @Volatile private var t2 = 0L
  @Volatile private var t3 = 0L
  @Volatile private var t4 = 0L
  @Volatile private var t5 = 0L
  @Volatile private var t6 = 0L
  @Volatile private var t7 = 0L
  @Volatile private var t8 = 0L
  @Volatile private var replyDelayMs = 0L
  @Volatile private var pingSec = LxrTimingConfig.WS_PING_INTERVAL_SEC
  @Volatile private var micChunkBytes = LxrTimingConfig.MIC_CHUNK_BYTES
  @Volatile private var audioRecMin = LxrTimingConfig.MIN_AUDIO_RECORD_BUFFER_BYTES
  @Volatile private var trackMult = LxrTimingConfig.AUDIO_TRACK_BUFFER_MULTIPLIER
  @Volatile private var reconnectMs = LxrTimingConfig.RECONNECT_BASE_DELAY_MS
  private val history = ArrayDeque<VoiceStartupTraceSnapshot>()

  fun resetForTesting() {
    synchronized(lock) {
      currentTag = ""
      t0 = 0L; t1 = 0L; t2 = 0L; t3 = 0L; t4 = 0L; t5 = 0L; t6 = 0L; t7 = 0L; t8 = 0L
      history.clear()
    }
  }

  fun beginSession(
    tag: String,
    mode: VoiceStartMode,
    replyDelayConfiguredMs: Long = 0L,
    pingIntervalSec: Long = LxrTimingConfig.WS_PING_INTERVAL_SEC,
    chunkBytes: Int = LxrTimingConfig.MIC_CHUNK_BYTES,
    recMinBytes: Int = LxrTimingConfig.MIN_AUDIO_RECORD_BUFFER_BYTES,
    trackMultiplier: Int = LxrTimingConfig.AUDIO_TRACK_BUFFER_MULTIPLIER,
    reconnectDelayMs: Long = LxrTimingConfig.RECONNECT_BASE_DELAY_MS,
  ) {
    val now = clockProvider()
    synchronized(lock) {
      if (t0 > 0L) {
        archiveLocked()
      }
      currentTag = tag
      startMode = mode
      t0 = now
      t1 = 0L; t2 = 0L; t3 = 0L; t4 = 0L; t5 = 0L; t6 = 0L; t7 = 0L; t8 = 0L
      replyDelayMs = replyDelayConfiguredMs.coerceAtLeast(0L)
      pingSec = pingIntervalSec
      micChunkBytes = chunkBytes
      audioRecMin = recMinBytes
      trackMult = trackMultiplier
      reconnectMs = reconnectDelayMs
    }
  }

  fun markT0IfUnset(tag: String, mode: VoiceStartMode = VoiceStartMode.COLD_START) {
    val now = clockProvider()
    synchronized(lock) {
      if (t0 == 0L || (now - t0) > 25_000L) {
        currentTag = tag
        startMode = mode
        t0 = now
        t1 = 0L; t2 = 0L; t3 = 0L; t4 = 0L; t5 = 0L; t6 = 0L; t7 = 0L; t8 = 0L
      }
    }
  }

  fun markT1AudioRouteReady() { synchronized(lock) { if (t0 > 0L && t1 == 0L) t1 = clockProvider() } }
  fun markT2WsSetupComplete() { synchronized(lock) { if (t0 > 0L && t2 == 0L) t2 = clockProvider() } }
  fun markT3MicStarted() { synchronized(lock) { if (t0 > 0L && t3 == 0L) t3 = clockProvider() } }
  fun markT4FirstMicFrame() { synchronized(lock) { if (t0 > 0L && t4 == 0L) t4 = clockProvider() } }
  fun markT5FirstWsAudioSent() { synchronized(lock) { if (t0 > 0L && t5 == 0L) t5 = clockProvider() } }
  fun markT6FirstModelResponse() { synchronized(lock) { if (t0 > 0L && t6 == 0L) t6 = clockProvider() } }
  fun markT7QueueEnd() { synchronized(lock) { if (t0 > 0L && t7 == 0L) t7 = clockProvider() } }
  fun markT8FirstAudiblePlayback() {
    synchronized(lock) {
      if (t0 > 0L && t8 == 0L) {
        t8 = clockProvider()
        archiveLocked()
      }
    }
  }

  private fun archiveLocked() {
    if (t0 <= 0L) return
    val snap = snapshotLocked()
    history.addFirst(snap)
    while (history.size > 15) history.removeLast()
  }

  private fun snapshotLocked(): VoiceStartupTraceSnapshot =
    VoiceStartupTraceSnapshot(
      sessionTag = currentTag,
      startMode = startMode,
      t0MicTapMs = t0,
      t1AudioRouteMs = t1,
      t2WsSetupCompleteMs = t2,
      t3MicStartedMs = t3,
      t4FirstMicFrameMs = t4,
      t5FirstWsAudioSendMs = t5,
      t6FirstModelRespMs = t6,
      t7QueueEndMs = t7,
      t8FirstAudiblePlaybackMs = t8,
      replyDelayConfiguredMs = replyDelayMs,
      pingIntervalSec = pingSec,
      micChunkBytes = micChunkBytes,
      audioRecordMinBytes = audioRecMin,
      audioTrackMultiplier = trackMult,
      reconnectDelayMs = reconnectMs,
    )

  fun latestSnapshot(): VoiceStartupTraceSnapshot = synchronized(lock) { snapshotLocked() }

  fun recentHistory(limit: Int = 5): List<VoiceStartupTraceSnapshot> =
    synchronized(lock) { history.take(limit.coerceIn(1, 15)) }
}

/**
 * Prevents blind duplicate side-effects (double WhatsApp/imo message, duplicate social post, duplicate call)
 * across retries and network hiccups.
 */
object LxrIdempotencyGuard {
  private val receipts = ConcurrentHashMap<String, Pair<Long, String>>()
  private const val DEFAULT_DEDUP_WINDOW_MS = LxrTimingConfig.QUEUE_DUPLICATE_COMMAND_WINDOW_MS

  fun buildActionKey(actionType: String, target: String, payload: String): String =
    "${actionType.lowercase(Locale.ROOT).trim()}|${target.lowercase(Locale.ROOT).trim()}|${payload.trim().take(120)}"

  fun findRecentDuplicate(
    actionKey: String,
    windowMs: Long = DEFAULT_DEDUP_WINDOW_MS,
    nowMs: Long = System.currentTimeMillis(),
  ): String? {
    val rec = receipts[actionKey] ?: return null
    return if ((nowMs - rec.first).coerceIn(0L, Long.MAX_VALUE) <= windowMs) rec.second else null
  }

  fun recordExecution(
    actionKey: String,
    outcomeSummary: String,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    receipts[actionKey] = nowMs to outcomeSummary
    if (receipts.size > 80) {
      val cutoff = nowMs - 120_000L
      receipts.entries.removeIf { it.value.first < cutoff }
    }
  }

  fun clearForTesting() {
    receipts.clear()
  }
}

/**
 * Central LxR Advanced Cognitive Brain (V2):
 * Understands Boss's intent, resolves context & newest timeline before asking, asks at most 1 smart
 * clarification when critical input is missing, coordinates persistent tasks & blockers, and enforces
 * clean, speakable Bengali output rules.
 */
object LxrCognitiveBrain {
  private val YOUTUBE_HINTS =
    listOf(
      "youtube", "ইউটিউব", "থাম্বনেইল", "thumbnail", "চ্যানেল", "channel",
      "ভিডিও স্টুডিও", "ctr", "watch time", "সাবস্ক্রাইব", "shorts", "শর্টস", "seo",
    )

  private val DELEGATE_CHOICE_HINTS =
    listOf(
      "তুমি নিজেই সিদ্ধান্ত নাও", "নিজেই সিদ্ধান্ত নাও", "তুমি ঠিক করো", "যেকোনো একটা ভালো করে",
      "নিজের মতো করে", "তুমি যেটা ভালো মনে করো", "decide yourself", "choose best", "your choice",
    )

  private val RESUME_OR_STATUS_HINTS =
    listOf(
      "কী হলো", "কি হলো", "আগের কাজটা", "কাজটা শেষ হয়েছে", "কাজটা শেষ হয়েছে",
      "চালিয়ে যাও", "চালিয়ে যাও", "কতদূর হলো", "কেন আটকে", "কি বাকি আছে",
      "কী বাকি আছে", "what happened", "resume task", "previous task", "continue task",
    )

  private val MID_SPEECH_RESUME_HINTS =
    listOf(
      "কী বলতেছিলে", "কি বলতেছিলে", "কী বলছিলে", "কি বলছিলে", "কথা থেমে",
      "কথা বন্ধ হলো কেন", "থেমে গেলে কেন", "বলতে গিয়ে থামলে", "বলতে গিয়ে থামলে",
      "আবার বলো", "বাকি কথাটুকু বলো", "শেষ করো", "continue speaking", "what were you saying",
      "finish your sentence",
    )

  private val TIMELINE_QUESTION_HINTS =
    listOf(
      "সর্বশেষ কখন", "কখন কথা হয়েছিল", "কখন কথা হয়েছিল", "একটু আগে কী নিয়ে",
      "একটু আগে কি নিয়ে", "লাস্ট কী বলেছিলাম", "শেষবার কখন", "last conversation", "when did we talk",
    )

  fun isMidSpeechResumeQuery(raw: String): Boolean {
    val low = raw.trim().lowercase(Locale.ROOT)
    return low.isNotEmpty() && MID_SPEECH_RESUME_HINTS.any { low.contains(it) }
  }

  /**
   * Detects when LxR's spoken turn ended mid-sentence (without terminal punctuation or ending on a
   * comma/conjunction/ellipsis) so mid-speech continuity recovery can resume smoothly on the next turn.
   */
  fun isIncompleteSpeechTail(raw: String): Boolean {
    val clean = raw.trim()
    if (clean.length < 4) return false
    if (clean.endsWith("...") || clean.endsWith("…")) return true
    val lastChar = clean.last()
    if (lastChar in listOf(',', ';', ':', '-', '—')) return true
    return lastChar !in listOf('।', '?', '!', '.', '✓')
  }

  fun buildInterruptedSpeechRecoveryHintBn(ctx: Context): String {
    val interrupted = Store.lastInterruptedSpeechText(ctx)
    if (interrupted.isBlank()) return ""
    val atMs = Store.lastInterruptedSpeechAtMs(ctx)
    val ageSec = if (atMs > 0L) ((System.currentTimeMillis() - atMs).coerceAtLeast(0L) / 1000L) else 0L
    return "[MID-SPEECH INTERRUPTED RECOVERY]: একটু আগে (${ageSec} সেকেন্ড আগে) তুমি বসের সাথে এই কথা বলতে গিয়ে মাঝপথে থেমে গিয়েছিলে: \"${interrupted.take(400)}\" — বস 'কী বলতেছিলে?' বা চালিয়ে যেতে বললে বা কথা থেমে গেলে কখনোই 'কী বলো না' বলবে না, বরং ঠিক এই অসমাপ্ত কথাটির পর থেকেই স্বাভাবিক ও সাবলীলভাবে সম্পূর্ণ করে বলবে।"
  }

  private val GREETING_TRIGGERS = listOf("হ্যালো", "আসসালামু আলাইকুম", "কেমন আছো", "কেমন আছ", "hi", "hello")

  fun mapToCognitiveState(status: LxrBackgroundTaskStatus): LxrCognitiveTaskState =
    when (status) {
      LxrBackgroundTaskStatus.PENDING -> LxrCognitiveTaskState.READY
      LxrBackgroundTaskStatus.RUNNING -> LxrCognitiveTaskState.RUNNING
      LxrBackgroundTaskStatus.WAITING_FOR_SYSTEM -> LxrCognitiveTaskState.WAITING_EXTERNAL
      LxrBackgroundTaskStatus.COMPLETED -> LxrCognitiveTaskState.COMPLETED
      LxrBackgroundTaskStatus.FAILED -> LxrCognitiveTaskState.FAILED
      LxrBackgroundTaskStatus.PARTIALLY_COMPLETED -> LxrCognitiveTaskState.PAUSED
      LxrBackgroundTaskStatus.VERIFICATION_REQUIRED -> LxrCognitiveTaskState.CLARIFICATION_REQUIRED
    }

  fun classifyBlocker(rawErrorOrStatus: String): LxrBlockerCategory {
    val low = rawErrorOrStatus.lowercase(Locale.ROOT)
    return when {
      low.isBlank() -> LxrBlockerCategory.NONE
      low.contains("401") || low.contains("token") || low.contains("api key") || low.contains("oauth") ->
        LxrBlockerCategory.API_AUTH_OR_QUOTA
      low.contains("offline") || low.contains("network") || low.contains("নেটওয়ার্ক") || low.contains("ইন্টারনেট") ->
        LxrBlockerCategory.NETWORK
      low.contains("permission") || low.contains("পারমিশন") || low.contains("অনুমতি") || low.contains("accessibility") ->
        LxrBlockerCategory.PERMISSION
      low.contains("rate limit") || low.contains("429") || low.contains("quota") ->
        LxrBlockerCategory.RATE_LIMIT
      low.contains("scoped storage") || low.contains("flag_secure") || low.contains("os নীতিমালা") ->
        LxrBlockerCategory.OS_RESTRICTION
      low.contains("timeout") || low.contains("timed out") ->
        LxrBlockerCategory.TIMEOUT
      low.contains("স্পষ্টীকরণ") || low.contains("missing") || low.contains("কোথায়") || low.contains("টপিক") ->
        LxrCognitiveTaskState.CLARIFICATION_REQUIRED.let { LxrBlockerCategory.MISSING_INPUT }
      else -> LxrBlockerCategory.UNKNOWN
    }
  }

  /**
   * Determines Voice Activation Opening Policy:
   * - FIRST_EVER_ACTIVATION speaks the canonical welcome greeting once (per brand/JARVIS mode).
   * - Subsequent mic taps NEVER replay the initial greeting or mute the user's voice;
   *   they open directly at 0ms listening while passing silent context continuity to LxR.
   */
  fun classifyActivationAndOpening(
    ctx: Context,
    nowMs: Long = System.currentTimeMillis(),
    appProcessRestarted: Boolean = false,
  ): OpeningPolicyDecision {
    val firstDone = Store.hasCompletedFirstEverVoiceGreeting(ctx)
    val jarvisActive = Store.isJarvisModeActive(ctx)
    val lastEndedMs = Store.lastVoiceSessionEndedAtMs(ctx)
    val lastSummary = Store.lastVoiceConversationSummary(ctx)
    val activeTask = runCatching { LxrBackgroundTaskManager.findBestResumableTask(ctx, onlyUnfinished = true) }.getOrNull()

    if (!firstDone) {
      val mode = Store.personalityMode(ctx)
      val greeting =
        when {
          jarvisActive -> Store.JARVIS_GREETING_BN
          mode == com.example.data.LxrPersonalityMode.GIRLFRIEND ||
            mode == com.example.data.LxrPersonalityMode.FRIEND -> Store.buildFormattedGreeting(ctx, mode)
          else -> Store.MIC_TAP_GREETING_BN
        }
      return OpeningPolicyDecision(
        classification = ActivationClassification.FIRST_EVER_ACTIVATION,
        shouldSpeakOpeningGreeting = true,
        greetingTextBn = greeting,
        markFirstEverCompleted = true,
        silentMicReadyImmediately = false,
        contextDirectiveHintBn = "এটি প্রথমবারের মতো ভয়েস শুরু।",
      )
    }

    val gapMs = if (lastEndedMs > 0L) (nowMs - lastEndedMs).coerceAtLeast(0L) else -1L
    val classification =
      when {
        activeTask != null -> ActivationClassification.CONTEXT_CONTINUATION
        appProcessRestarted && (lastEndedMs > 0L || lastSummary.isNotBlank()) -> ActivationClassification.POST_APP_RESTART
        gapMs in 0L..(2 * 3_600_000L) -> ActivationClassification.RECENT_RETURN
        gapMs > (2 * 3_600_000L) -> ActivationClassification.LONG_GAP_RETURN
        else -> ActivationClassification.UNKNOWN_CONTEXT
      }

    val hint =
      buildString {
        append("সক্রিয়করণ শ্রেণি: ${classification.labelBn}। ")
        append("এটি প্রথমবার চালু নয় — তাই পুরনো 'আসসালামু আলাইকুম... কেমন আছো?' অভ্যর্থনা বা অযাচিত খবর আর বলবে না, সরাসরি শুনতে থাকো। ")
        if (activeTask != null) {
          append("চলমান/বাকি কাজ: '${activeTask.command}' (${activeTask.targetApp}, অবস্থা: ${activeTask.status.labelBn})। ")
        } else if (lastSummary.isNotBlank()) {
          append("সর্বশেষ কথোপকথন প্রসঙ্গ: ${lastSummary.take(180)}। ")
        }
      }.trim()

    return OpeningPolicyDecision(
      classification = classification,
      shouldSpeakOpeningGreeting = false,
      greetingTextBn = "",
      markFirstEverCompleted = false,
      silentMicReadyImmediately = true,
      contextDirectiveHintBn = hint,
      cancellableByBossSpeech = true,
    )
  }

  fun findMostRelevantResumableTask(ctx: Context, query: String = ""): LxrActivityRecord? =
    runCatching { LxrBackgroundTaskManager.findBestResumableTask(ctx, query) }.getOrNull()

  fun analyzeRequest(
    ctx: Context,
    rawInput: String,
    screenSummary: String = "",
    memoryContext: String = "",
    nowMs: Long = System.currentTimeMillis(),
  ): CognitiveUnderstandingResult {
    val clean = rawInput.trim()
    val low = clean.lowercase(Locale.ROOT)
    val trace = mutableListOf(BrainPipelineStage.UNDERSTAND)

    // 1. Check timeline/last conversation questions first with newest Asia/Dhaka priority
    val asksTimeline = TIMELINE_QUESTION_HINTS.any { low.contains(it) }
    val timelineSummary =
      if (asksTimeline || clean.contains("আগে") || clean.contains("সর্বশেষ")) {
        runCatching { LxrStructuredMemoryManager.queryLatestConversationTimeline(ctx, limit = 6, nowMs = nowMs) }.getOrNull()
      } else null

    // 2. Check noisy / garbled fragment before acting blindly
    if (clean.isBlank() || LxrSpeechTranscriptSanitizer.isAmbiguousNoiseFragment(clean)) {
      trace += listOf(BrainPipelineStage.CLARIFY, BrainPipelineStage.RESPOND)
      val noiseClarifyPrefix =
        when {
          Store.isJarvisModeActive(ctx) -> "বস"
          Store.personalityMode(ctx) == com.example.data.LxrPersonalityMode.FRIEND -> "বন্ধু"
          Store.personalityMode(ctx) == com.example.data.LxrPersonalityMode.GIRLFRIEND -> "জান"
          else -> "বস"
        }
      return CognitiveUnderstandingResult(
        rawInput = clean,
        pipelineTrace = trace,
        routeAction = CognitiveRouteAction.NOISE_RETRY,
        domainPool = AgentDomainPool.GENERAL_15,
        needsClarification = true,
        clarificationQuestionBn = "$noiseClarifyPrefix, কথাটা একটু অস্পষ্ট ছিল — অনুমান করে ভুল কিছু করবো না, আরেকবার পরিষ্কার করে বলবে?",
        inferredAssumptionsBn = null,
        missingInputs = listOf("clear_command"),
        resumableTask = null,
        timelineAnswerHintBn = timelineSummary,
        promptAugmentationBn = "",
      )
    }

    // 3a. Mid-speech interruption / self-recovery ("কী বলতেছিলে?", "কথা থেমে গেল কেন")
    if (isMidSpeechResumeQuery(clean)) {
      val interrupted = Store.lastInterruptedSpeechText(ctx)
      val latestTimeline = runCatching { LxrStructuredMemoryManager.queryLatestConversationTimeline(ctx, limit = 4, nowMs = nowMs) }.getOrNull().orEmpty()
      val aug =
        if (interrupted.isNotBlank()) {
          buildInterruptedSpeechRecoveryHintBn(ctx)
        } else {
          "[MID-SPEECH CONTEXT RECOVERY]: বস আগের অসমাপ্ত কথার প্রসঙ্গ জানতে চেয়েছেন। বসের কাছে মনে করিয়ে দিতে বলবে না — নিচের সর্বশেষ টাইমলাইন থেকে প্রাসঙ্গিক কথা বুঝে নিজেই গুছিয়ে সম্পূর্ণ করো:\n$latestTimeline"
        }
      trace += listOf(BrainPipelineStage.REASON, BrainPipelineStage.PLAN, BrainPipelineStage.DECIDE, BrainPipelineStage.RESPOND)
      return CognitiveUnderstandingResult(
        rawInput = clean,
        pipelineTrace = trace,
        routeAction = CognitiveRouteAction.RESUME_TASK,
        domainPool = AgentDomainPool.GENERAL_15,
        needsClarification = false,
        clarificationQuestionBn = null,
        inferredAssumptionsBn = null,
        missingInputs = emptyList(),
        resumableTask = findMostRelevantResumableTask(ctx, clean),
        timelineAnswerHintBn = timelineSummary,
        promptAugmentationBn = aug,
      )
    }

    // 3b. Task continuity / resume intent ("কী হলো?", "আগের কাজটা")
    val asksResume = RESUME_OR_STATUS_HINTS.any { low.contains(it) }
    if (asksResume) {
      val task = findMostRelevantResumableTask(ctx, clean)
      trace += listOf(BrainPipelineStage.REASON, BrainPipelineStage.PLAN, BrainPipelineStage.DECIDE, BrainPipelineStage.RESPOND)
      val aug =
        if (task != null) {
          val cogState = mapToCognitiveState(task.status)
          val blocker = classifyBlocker(task.errorDetails.orEmpty() + " " + task.verificationNote)
          val nextStep = task.pendingSteps.firstOrNull() ?: if (blocker != LxrBlockerCategory.NONE) blocker.suggestionBn else "পরবর্তী ধাপ চালু করো"
          "[TASK CONTINUITY CONTEXT]: বস '${clean}' বলে আগের কাজের অবস্থা/ধারাবাহিকতা জানতে চেয়েছেন। কখনোই বলবে না 'কোন কাজ?'! আসল টাস্ক: '${task.command}' (${task.targetApp}), অবস্থা=${cogState.labelBn} (${task.status.labelBn}, ${task.progressPercent}%), শেষ অপারেশন='${task.currentOperation}', ফলাফল='${task.retrievedInfo.take(180)}', পরবর্তী ধাপ='$nextStep'।"
        } else {
          val interruptedHint = buildInterruptedSpeechRecoveryHintBn(ctx)
          val latestConv = runCatching { LxrStructuredMemoryManager.queryLatestConversationTimeline(ctx, limit = 4, nowMs = nowMs) }.getOrNull().orEmpty()
          if (interruptedHint.isNotBlank()) interruptedHint
          else "[TASK CONTINUITY CONTEXT]: কোনো অসম্পূর্ণ ব্যাকগ্রাউন্ড টাস্ক বর্তমানে নেই, তবে সাম্প্রতিক কথোপকথন প্রাসঙ্গিক হতে পারে:\n$latestConv"
        }
      return CognitiveUnderstandingResult(
        rawInput = clean,
        pipelineTrace = trace,
        routeAction = CognitiveRouteAction.RESUME_TASK,
        domainPool = AgentDomainPool.GENERAL_15,
        needsClarification = false,
        clarificationQuestionBn = null,
        inferredAssumptionsBn = null,
        missingInputs = emptyList(),
        resumableTask = task,
        timelineAnswerHintBn = timelineSummary,
        promptAugmentationBn = aug,
      )
    }

    // 4. Domain routing separation (15 General vs 16 YouTube)
    val isYoutubeDomain = YOUTUBE_HINTS.any { low.contains(it) }
    val pool = if (isYoutubeDomain) AgentDomainPool.YOUTUBE_16 else AgentDomainPool.GENERAL_15
    val bossDelegated = DELEGATE_CHOICE_HINTS.any { low.contains(it) }

    // 5. Conflicting instructions guard
    val hasConflict =
      (low.contains("চুপ থাকো") || low.contains("কথা বলো না")) &&
        (low.contains("পড়ে শোনাও") || low.contains("পড়ে শোনাও") || low.contains("বিস্তারিত বলো"))
    if (hasConflict) {
      trace += listOf(BrainPipelineStage.CLARIFY, BrainPipelineStage.RESPOND)
      return CognitiveUnderstandingResult(
        rawInput = clean,
        pipelineTrace = trace,
        routeAction = CognitiveRouteAction.CONFLICT_RESOLUTION,
        domainPool = pool,
        needsClarification = true,
        clarificationQuestionBn = "বস, তুমি একইসাথে চুপ থাকতে ও পড়ে শোনাতে বলেছো — উত্তরটা কি এখনই মুখে বলবো নাকি শুধু স্ক্রিনে লিখে রাখবো?",
        inferredAssumptionsBn = null,
        missingInputs = listOf("output_modality_conflict"),
        resumableTask = null,
        timelineAnswerHintBn = timelineSummary,
        promptAugmentationBn = "",
      )
    }

    // 6. Smart Clarification Engine (Only when key info is genuinely missing and NOT already in context/memory)
    val combinedContext = "$screenSummary\n$memoryContext\n${Store.lastVoiceConversationSummary(ctx)}".lowercase(Locale.ROOT)
    val wantsThumbnail = (low.contains("থাম্বনেইল") || low.contains("thumbnail")) &&
      (low.contains("বানা") || low.contains("তৈরি") || low.contains("দাও") || low.contains("make") || low.contains("create"))
    val hasThumbnailTopicInPrompt =
      Regex("(?:উপর|ওপর|নিয়ে|নিয়ে|বিষয়ে|বিষয়ে|topic|about|for)\\s+\\S+").containsMatchIn(low) ||
        clean.split(Regex("\\s+")).size >= 7
    val hasTopicInContext =
      combinedContext.contains("থাম্বনেইল") || combinedContext.contains("ভিডিও টপিক") || combinedContext.contains("বিষয়:")

    if (wantsThumbnail && !bossDelegated && !hasThumbnailTopicInPrompt && !hasTopicInContext) {
      trace += listOf(BrainPipelineStage.CLARIFY, BrainPipelineStage.RESPOND)
      return CognitiveUnderstandingResult(
        rawInput = clean,
        pipelineTrace = trace,
        routeAction = CognitiveRouteAction.ASK_ONE_CLARIFICATION,
        domainPool = AgentDomainPool.YOUTUBE_16,
        needsClarification = true,
        clarificationQuestionBn = "বস, থাম্বনেইলটা কোন ভিডিও বা টপিকের ওপর বানাবো — শুধু বিষয় বা শিরোনামটা বলো, বাকিটা আমি সেরা ডিজাইনে তৈরি করছি।",
        inferredAssumptionsBn = null,
        missingInputs = listOf("video_topic"),
        resumableTask = null,
        timelineAnswerHintBn = timelineSummary,
        promptAugmentationBn = "",
      )
    }

    val wantsMessageSend =
      (low.contains("মেসেজ পাঠা") || low.contains("মেসেজ দাও") || low.contains("পাঠিয়ে দাও") || low.contains("send message")) &&
        !low.contains("check") && !low.contains("দেখো")
    val hasAmbiguousPronoun = low.contains("ওকে ") || low.startsWith("ওকে") || low.contains("তাকে ") || low.contains("পাঠিয়ে দাও")
    val mentionsSpecificAppOrName =
      listOf("whatsapp", "imo", "messenger", "হোয়াটসঅ্যাপ", "ইমো", "মেসেঞ্জার", "ভাই", "আপু", "রহিম", "করিম").any { low.contains(it) } ||
        screenSummary.contains("খোলা চ্যাট:", ignoreCase = true)

    if (wantsMessageSend && hasAmbiguousPronoun && !mentionsSpecificAppOrName && !bossDelegated) {
      trace += listOf(BrainPipelineStage.CLARIFY, BrainPipelineStage.RESPOND)
      return CognitiveUnderstandingResult(
        rawInput = clean,
        pipelineTrace = trace,
        routeAction = CognitiveRouteAction.ASK_ONE_CLARIFICATION,
        domainPool = AgentDomainPool.GENERAL_15,
        needsClarification = true,
        clarificationQuestionBn = "বস, কাকে আর কোন অ্যাপে (WhatsApp, imo নাকি Messenger) কী মেসেজ পাঠাতে হবে একটু পরিষ্কার করে বলো।",
        inferredAssumptionsBn = null,
        missingInputs = listOf("recipient_and_message"),
        resumableTask = null,
        timelineAnswerHintBn = timelineSummary,
        promptAugmentationBn = "",
      )
    }

    if (bossDelegated) {
      trace += listOf(BrainPipelineStage.REASON, BrainPipelineStage.PLAN, BrainPipelineStage.DECIDE, BrainPipelineStage.EXECUTE, BrainPipelineStage.VERIFY, BrainPipelineStage.RESPOND)
      val assumption = "বস সরাসরি সিদ্ধান্ত নেওয়ার দায়িত্ব দিয়েছেন — তাই ডিফল্ট উচ্চ-মানের ফরম্যাট ও নিরাপদ অপশন অনুমান করে সম্পন্ন করছি ও কী অনুমান করলাম তা পরিষ্কার জানাবো।"
      return CognitiveUnderstandingResult(
        rawInput = clean,
        pipelineTrace = trace,
        routeAction = CognitiveRouteAction.DELEGATE_BY_BOSS_CHOICE,
        domainPool = pool,
        needsClarification = false,
        clarificationQuestionBn = null,
        inferredAssumptionsBn = assumption,
        missingInputs = emptyList(),
        resumableTask = null,
        timelineAnswerHintBn = timelineSummary,
        promptAugmentationBn = "[BOSS DELEGATED DECISION]: $assumption",
      )
    }

    // Standard direct execution path
    trace += listOf(BrainPipelineStage.REASON, BrainPipelineStage.PLAN, BrainPipelineStage.DECIDE, BrainPipelineStage.EXECUTE, BrainPipelineStage.VERIFY, BrainPipelineStage.RESPOND)
    val aug =
      buildString {
        if (!timelineSummary.isNullOrBlank()) {
          appendLine("[REALTIME CONVERSATION TIMELINE — NEWEST PRIORITY]:")
          appendLine(timelineSummary)
        }
        val poolLabel = if (pool == AgentDomainPool.YOUTUBE_16) "১৬টি ইউটিউব চ্যানেল এজেন্ট" else "১৫টি জেনারেল এজেন্ট"
        append("[COGNITIVE ROUTING]: $poolLabel | অনুমান না করে যাচাই করে উত্তর দাও ও মার্কডাউন (**) ছাড়া স্পষ্ট বাংলায় বলো।")
      }.trim()

    return CognitiveUnderstandingResult(
      rawInput = clean,
      pipelineTrace = trace,
      routeAction = CognitiveRouteAction.DIRECT_EXECUTE,
      domainPool = pool,
      needsClarification = false,
      clarificationQuestionBn = null,
      inferredAssumptionsBn = null,
      missingInputs = emptyList(),
      resumableTask = null,
      timelineAnswerHintBn = timelineSummary,
      promptAugmentationBn = aug,
    )
  }

  /**
   * Builds compact verification/status report exposing cognitive pipeline, voice startup timing,
   * active unfinished tasks, and separation compliance.
   */
  fun buildCognitiveDiagnosticsBn(ctx: Context): String {
    val trace = LxrVoiceStartupTracer.latestSnapshot()
    val resumable = findMostRelevantResumableTask(ctx)
    val opening = classifyActivationAndOpening(ctx)
    return buildString {
      appendLine("LxR Cognitive Brain V2 ডায়াগনস্টিকস:")
      appendLine("সক্রিয়করণ নীতি: ${opening.classification.labelBn} | প্রথমবারের অভ্যর্থনা সম্পন্ন: ${Store.hasCompletedFirstEverVoiceGreeting(ctx)}")
      appendLine(trace.toReportBn())
      if (resumable != null) {
        appendLine("সক্রিয়/পুনরুদ্ধারযোগ্য কাজ: ${resumable.command} (${resumable.targetApp}) — অবস্থা: ${mapToCognitiveState(resumable.status).labelBn}")
      } else {
        appendLine("বর্তমানে কোনো অসম্পূর্ণ বা আটকে থাকা কাজ নেই।")
      }
      append("টাইমিং নীতি: Ping=${trace.pingIntervalSec}s, MicChunk=${trace.micChunkBytes}B, DefaultDelay=${ReplyDelayOption.fromSeconds(Store.replyDelaySeconds(ctx)).voiceDelayMs}ms।")
    }.trim()
  }
}
