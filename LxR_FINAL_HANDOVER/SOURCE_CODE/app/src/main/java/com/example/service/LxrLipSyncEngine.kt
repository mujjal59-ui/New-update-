package com.example.service

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AvatarConversationState(
  val labelEn: String,
  val labelBn: String,
) {
  IDLE("Idle", "Idle • প্রস্তুত"),
  LISTENING("Listening", "Listening • শুনছি..."),
  THINKING("Thinking", "Thinking • ভাবছি..."),
  SPEAKING("Speaking", "Speaking • কথা বলছি..."),
}

enum class LipViseme {
  REST,
  BILABIAL_CLOSED, // m / p / b / ম / প / ব
  CONSONANT_NARROW, // s / z / t / ch / স / ত / চ
  WIDE_SMILE, // i / e / ই / এ
  OPEN_VOWEL, // a / aa / অ / আ
  ROUND_VOWEL, // o / u / ও / উ
}

enum class AvatarExpressionMood(val labelEn: String) {
  NEUTRAL("Neutral"),
  LISTENING("Listening"),
  HAPPY("Happy"),
  LOVING("Loving"),
  LAUGHING("Laughing"),
  SERIOUS("Serious"),
}

data class LxrLipSyncFrame(
  val isSpeakingActive: Boolean = false,
  val jawOpen: Float = 0f,
  val lipWidth: Float = 1f,
  val lipRound: Float = 0f,
  val smileLift: Float = 0f,
  val cheekLift: Float = 0f,
  val headNodOffset: Float = 0f,
  val userMicLevel: Float = 0f,
  val rmsNormalized: Float = 0f,
  val viseme: LipViseme = LipViseme.REST,
  val updatedAtMs: Long = 0L,
  val upperLipLift: Float = 0f,
  val teethVisibility: Float = 0f,
  val eyebrowLift: Float = 0f,
  val mood: AvatarExpressionMood = AvatarExpressionMood.NEUTRAL,
  val highDiffRatio: Float = 0f,
) {
  companion object {
    val REST = LxrLipSyncFrame()
  }
}

/**
 * Real-time acoustic & phoneme lip-sync engine driven strictly by actual outgoing speech audio
 * (PCM RMS, Zero-Crossing Rate & active output transcript characters) and real user mic RMS.
 * Never produces idle/random mouth motion when silent; returns immediately to [LipViseme.REST].
 */
object LxrLipSyncEngine {
  private const val SILENCE_THRESHOLD_RMS = 32.0
  private const val STALE_SILENCE_MS = 175L
  const val DEFAULT_PCM_SLICE_BYTES_24K_40MS = 1920

  fun sliceLengthBytesForSampleRate(sampleRateHz: Int, targetMs: Int = 40): Int {
    val raw = ((sampleRateHz.coerceIn(8000, 48000) * targetMs.coerceIn(10, 100)) / 1000) * 2
    return (raw and 0x7FFFFFFE).coerceAtLeast(320)
  }

  private val stateLock = Any()
  private val _frame = MutableStateFlow(LxrLipSyncFrame.REST)
  val frame: StateFlow<LxrLipSyncFrame> = _frame.asStateFlow()

  @Volatile private var smoothJaw = 0f
  @Volatile private var smoothWidth = 1f
  @Volatile private var smoothRound = 0f
  @Volatile private var smoothSmile = 0f
  @Volatile private var smoothCheek = 0f
  @Volatile private var smoothUpperLip = 0f
  @Volatile private var smoothTeeth = 0f
  @Volatile private var smoothEyebrow = 0f
  @Volatile private var smoothMic = 0f
  @Volatile private var lastAudibleSpeechMs = 0L
  @Volatile private var phaseRad = 0f
  @Volatile private var currentMood = AvatarExpressionMood.NEUTRAL

  fun onOutgoingPcmFrame(
    pcm: ByteArray,
    byteLength: Int = pcm.size,
    sampleRateHz: Int = 24000,
    recentTranscriptHint: String = "",
    nowMs: Long = System.currentTimeMillis(),
    byteOffset: Int = 0,
  ): LxrLipSyncFrame {
    val start = byteOffset.coerceIn(0, pcm.size)
    val end = (start + byteLength.coerceAtLeast(0)).coerceAtMost(pcm.size)
    val usableBytes = (end - start) and 0x7FFFFFFE
    if (usableBytes < 2) {
      return decayTowardRest(nowMs)
    }

    var sumSq = 0.0
    var diffSumSq = 0.0
    var zeroCrossings = 0
    var prevSample = 0
    val sampleCount = usableBytes / 2
    var i = start
    var idx = 0
    while (i + 1 < start + usableBytes) {
      val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toInt()
      sumSq += s.toDouble() * s.toDouble()
      if (idx > 0) {
        val diff = (s - prevSample).toDouble()
        diffSumSq += diff * diff
        if ((prevSample >= 0 && s < 0) || (prevSample < 0 && s >= 0)) {
          zeroCrossings++
        }
      }
      prevSample = s
      i += 2
      idx++
    }

    val rms = if (sampleCount > 0) sqrt(sumSq / sampleCount) else 0.0
    val zcrRate = if (sampleCount > 1) zeroCrossings.toFloat() / (sampleCount - 1).toFloat() else 0f
    val highDiffRatio =
      if (sumSq > 1.0 && sampleCount > 1) {
        sqrt(diffSumSq / (sampleCount - 1).toDouble()).toFloat() / rms.toFloat().coerceAtLeast(1f)
      } else {
        0f
      }
    return applyAcousticMetrics(
      rms = rms,
      zcrRate = zcrRate,
      highDiffRatio = highDiffRatio.coerceIn(0f, 2f),
      recentTranscriptHint = recentTranscriptHint,
      durationSec = sampleCount.toFloat() / sampleRateHz.coerceIn(8000, 48000).toFloat(),
      nowMs = nowMs,
    )
  }

  /**
   * Drives lip-sync when playback occurs through MediaPlayer Visualizer waveform bytes (unsigned 8-bit centered at 128).
   */
  fun onVisualizerWaveformFrame(
    waveform: ByteArray,
    recentTranscriptHint: String = "",
    nowMs: Long = System.currentTimeMillis(),
  ): LxrLipSyncFrame {
    if (waveform.isEmpty()) return decayTowardRest(nowMs)
    var sumSq = 0.0
    var zeroCrossings = 0
    var prev = 0
    for (idx in waveform.indices) {
      val centered = ((waveform[idx].toInt() and 0xFF) - 128) * 256
      sumSq += centered.toDouble() * centered.toDouble()
      if (idx > 0 && ((prev >= 0 && centered < 0) || (prev < 0 && centered >= 0))) {
        zeroCrossings++
      }
      prev = centered
    }
    val rms = sqrt(sumSq / waveform.size)
    val zcrRate = if (waveform.size > 1) zeroCrossings.toFloat() / (waveform.size - 1).toFloat() else 0f
    return applyAcousticMetrics(
      rms = rms,
      zcrRate = zcrRate,
      highDiffRatio = (zcrRate * 3.2f).coerceIn(0f, 1.5f),
      recentTranscriptHint = recentTranscriptHint,
      durationSec = 0.04f,
      nowMs = nowMs,
    )
  }

  fun onUserMicRms(rawRms: Double, micMuted: Boolean, nowMs: Long = System.currentTimeMillis()) {
    val norm =
      if (micMuted || rawRms < 60.0) 0f
      else ((ln(rawRms / 60.0) / ln(65.0)).toFloat()).coerceIn(0f, 1f)
    synchronized(stateLock) {
      smoothMic = smoothMic * 0.65f + norm * 0.35f
      val cur = resolveVisibleFrameLocked(nowMs)
      if (!cur.isSpeakingActive) {
        _frame.value = LxrLipSyncFrame(
          isSpeakingActive = false,
          userMicLevel = smoothMic,
          viseme = LipViseme.REST,
          mood = if (!micMuted && smoothMic > 0.05f) AvatarExpressionMood.LISTENING else AvatarExpressionMood.NEUTRAL,
          updatedAtMs = nowMs,
        )
      } else {
        _frame.value = cur.copy(userMicLevel = smoothMic)
      }
    }
  }

  fun resetToRest(nowMs: Long = System.currentTimeMillis()) {
    synchronized(stateLock) {
      smoothJaw = 0f
      smoothWidth = 1f
      smoothRound = 0f
      smoothSmile = 0f
      smoothCheek = 0f
      smoothUpperLip = 0f
      smoothTeeth = 0f
      smoothEyebrow = 0f
      lastAudibleSpeechMs = 0L
      phaseRad = 0f
      currentMood = AvatarExpressionMood.NEUTRAL
      _frame.value = LxrLipSyncFrame(
        isSpeakingActive = false,
        userMicLevel = smoothMic,
        viseme = LipViseme.REST,
        updatedAtMs = nowMs,
      )
    }
  }

  fun resolveVisibleFrame(nowMs: Long = System.currentTimeMillis()): LxrLipSyncFrame =
    synchronized(stateLock) { resolveVisibleFrameLocked(nowMs) }

  fun resolveConversationState(
    isRunning: Boolean,
    isMicMuted: Boolean,
    isWaitingReply: Boolean,
    activeWorkLabel: String?,
    isLipSyncSpeaking: Boolean,
    isTtsSpeaking: Boolean,
  ): AvatarConversationState =
    when {
      isLipSyncSpeaking || isTtsSpeaking -> AvatarConversationState.SPEAKING
      isRunning && (isWaitingReply || !activeWorkLabel.isNullOrBlank()) -> AvatarConversationState.THINKING
      isRunning && !isMicMuted -> AvatarConversationState.LISTENING
      else -> AvatarConversationState.IDLE
    }

  fun classifyExpressionMood(text: String): AvatarExpressionMood {
    val clean = text.trim()
    if (clean.isEmpty()) return AvatarExpressionMood.NEUTRAL
    val low = clean.lowercase(Locale.US)
    return when {
      low.contains("😂") || low.contains("🤣") || low.contains("😄") || low.contains("haha") || low.contains("lol") ||
        low.contains("হাহা") || low.contains("হা হা") || low.contains("মজা") -> AvatarExpressionMood.LAUGHING
      low.contains("❤") || low.contains("💕") || low.contains("😍") || low.contains("🥰") ||
        low.contains("জান") || low.contains("jaan") || low.contains("ভালোবাসি") || low.contains("love") ||
        low.contains("সোনার") || low.contains("আদর") -> AvatarExpressionMood.LOVING
      low.contains("⚠") || low.contains("error") || low.contains("সতর্ক") || low.contains("দুঃখিত") ||
        low.contains("কষ্ট") || low.contains("সমস্যা") || low.contains("মন খারাপ") -> AvatarExpressionMood.SERIOUS
      low.contains("😊") || low.contains("বাহ") || low.contains("দারুণ") || low.contains("খুশি") ||
        low.contains("happy") || low.contains("great") || low.contains("nice") -> AvatarExpressionMood.HAPPY
      else -> AvatarExpressionMood.HAPPY
    }
  }

  private fun applyAcousticMetrics(
    rms: Double,
    zcrRate: Float,
    highDiffRatio: Float,
    recentTranscriptHint: String,
    durationSec: Float,
    nowMs: Long,
  ): LxrLipSyncFrame =
    synchronized(stateLock) {
      if (rms < SILENCE_THRESHOLD_RMS) {
        return decayTowardRestLocked(nowMs)
      }

      lastAudibleSpeechMs = nowMs
      val loudness = (ln(rms / SILENCE_THRESHOLD_RMS) / ln(220.0)).toFloat().coerceIn(0.08f, 1f)
      val hintBias = classifyTranscriptHint(recentTranscriptHint)
      currentMood = classifyExpressionMood(recentTranscriptHint)

      val viseme =
        when {
          loudness < 0.14f && hintBias == LipViseme.BILABIAL_CLOSED -> LipViseme.BILABIAL_CLOSED
          zcrRate >= 0.22f || highDiffRatio >= 1.15f -> LipViseme.CONSONANT_NARROW
          hintBias == LipViseme.BILABIAL_CLOSED && loudness < 0.28f -> LipViseme.BILABIAL_CLOSED
          hintBias == LipViseme.ROUND_VOWEL && zcrRate < 0.14f -> LipViseme.ROUND_VOWEL
          hintBias == LipViseme.WIDE_SMILE && zcrRate < 0.18f -> LipViseme.WIDE_SMILE
          zcrRate <= 0.11f && loudness >= 0.25f -> LipViseme.OPEN_VOWEL
          else -> hintBias ?: LipViseme.OPEN_VOWEL
        }

      val (targetJaw, targetWidth, targetRound, targetSmile) =
        when (viseme) {
          LipViseme.REST -> Quad(0f, 1f, 0f, 0f)
          LipViseme.BILABIAL_CLOSED -> Quad(0.05f, 0.96f, 0.08f, 0.05f)
          LipViseme.CONSONANT_NARROW -> Quad((0.20f + loudness * 0.20f).coerceIn(0.18f, 0.44f), 1.03f, 0.05f, 0.14f)
          LipViseme.WIDE_SMILE -> Quad((0.28f + loudness * 0.34f).coerceIn(0.24f, 0.64f), 1.09f, 0.0f, 0.38f)
          LipViseme.OPEN_VOWEL -> Quad((0.38f + loudness * 0.60f).coerceIn(0.32f, 0.96f), 1.01f, 0.12f, 0.18f)
          LipViseme.ROUND_VOWEL -> Quad((0.32f + loudness * 0.50f).coerceIn(0.28f, 0.84f), 0.87f, 0.72f, 0.08f)
        }

      val targetUpperLip =
        when (viseme) {
          LipViseme.BILABIAL_CLOSED, LipViseme.REST -> 0.02f
          LipViseme.WIDE_SMILE -> (0.28f + loudness * 0.38f).coerceIn(0f, 0.85f)
          LipViseme.OPEN_VOWEL -> (0.20f + loudness * 0.45f).coerceIn(0f, 0.85f)
          else -> (0.14f + loudness * 0.30f).coerceIn(0f, 0.65f)
        }
      val targetTeeth =
        when (viseme) {
          LipViseme.BILABIAL_CLOSED, LipViseme.ROUND_VOWEL, LipViseme.REST -> (targetJaw * 0.25f).coerceIn(0f, 0.3f)
          LipViseme.WIDE_SMILE, LipViseme.CONSONANT_NARROW -> (0.45f + targetJaw * 0.55f).coerceIn(0f, 1f)
          LipViseme.OPEN_VOWEL -> (0.35f + targetJaw * 0.65f).coerceIn(0f, 1f)
        }
      val moodEyebrow =
        when (currentMood) {
          AvatarExpressionMood.LOVING, AvatarExpressionMood.HAPPY -> 0.36f
          AvatarExpressionMood.LAUGHING -> 0.52f
          AvatarExpressionMood.SERIOUS -> -0.18f
          else -> (loudness * 0.28f).coerceIn(0f, 0.45f)
        }

      val attack = 0.56f
      smoothJaw = smoothJaw * (1f - attack) + targetJaw * attack
      smoothWidth = smoothWidth * (1f - attack) + targetWidth * attack
      smoothRound = smoothRound * (1f - attack) + targetRound * attack
      smoothSmile = smoothSmile * (1f - attack) + targetSmile * attack
      smoothCheek = (smoothJaw * 0.42f + smoothSmile * 0.35f).coerceIn(0f, 1f)
      smoothUpperLip = smoothUpperLip * (1f - attack) + targetUpperLip * attack
      smoothTeeth = smoothTeeth * (1f - attack) + targetTeeth * attack
      smoothEyebrow = smoothEyebrow * 0.72f + moodEyebrow * 0.28f
      phaseRad = (phaseRad + (durationSec * 9.5f).coerceIn(0.15f, 1.2f)) % (2f * PI.toFloat())
      val headNod = (sin(phaseRad) * 0.45f + loudness * 0.35f).coerceIn(-1f, 1f)

      val out = LxrLipSyncFrame(
        isSpeakingActive = true,
        jawOpen = smoothJaw.coerceIn(0f, 1f),
        lipWidth = smoothWidth.coerceIn(0.82f, 1.14f),
        lipRound = smoothRound.coerceIn(0f, 1f),
        smileLift = smoothSmile.coerceIn(0f, 1f),
        cheekLift = smoothCheek,
        headNodOffset = headNod,
        userMicLevel = smoothMic,
        rmsNormalized = loudness,
        viseme = viseme,
        updatedAtMs = nowMs,
        upperLipLift = smoothUpperLip.coerceIn(0f, 1f),
        teethVisibility = smoothTeeth.coerceIn(0f, 1f),
        eyebrowLift = smoothEyebrow.coerceIn(-0.4f, 0.8f),
        mood = currentMood,
        highDiffRatio = highDiffRatio,
      )
      _frame.value = out
      return out
    }

  private fun decayTowardRest(nowMs: Long): LxrLipSyncFrame =
    synchronized(stateLock) { decayTowardRestLocked(nowMs) }

  private fun decayTowardRestLocked(nowMs: Long): LxrLipSyncFrame {
    val ageMs = if (lastAudibleSpeechMs > 0L) (nowMs - lastAudibleSpeechMs).coerceAtLeast(0L) else Long.MAX_VALUE
    if (ageMs >= STALE_SILENCE_MS || smoothJaw < 0.025f) {
      smoothJaw = 0f
      smoothWidth = 1f
      smoothRound = 0f
      smoothSmile = 0f
      smoothCheek = 0f
      val rest = LxrLipSyncFrame(
        isSpeakingActive = false,
        userMicLevel = smoothMic,
        viseme = LipViseme.REST,
        updatedAtMs = nowMs,
      )
      _frame.value = rest
      return rest
    }
    smoothJaw *= 0.45f
    smoothWidth = 1f + (smoothWidth - 1f) * 0.45f
    smoothRound *= 0.45f
    smoothSmile *= 0.45f
    smoothCheek *= 0.45f
    val active = smoothJaw >= 0.025f
    val next = LxrLipSyncFrame(
      isSpeakingActive = active,
      jawOpen = if (active) smoothJaw else 0f,
      lipWidth = if (active) smoothWidth else 1f,
      lipRound = if (active) smoothRound else 0f,
      smileLift = if (active) smoothSmile else 0f,
      cheekLift = if (active) smoothCheek else 0f,
      headNodOffset = 0f,
      userMicLevel = smoothMic,
      rmsNormalized = if (active) smoothJaw * 0.5f else 0f,
      viseme = if (active) _frame.value.viseme else LipViseme.REST,
      updatedAtMs = nowMs,
    )
    _frame.value = next
    return next
  }

  private fun resolveVisibleFrameLocked(nowMs: Long): LxrLipSyncFrame {
    val cur = _frame.value
    if (!cur.isSpeakingActive && cur.jawOpen <= 0.005f) return cur
    val age = if (cur.updatedAtMs > 0L) (nowMs - cur.updatedAtMs).coerceAtLeast(0L) else Long.MAX_VALUE
    return if (age > STALE_SILENCE_MS) {
      smoothJaw = 0f
      smoothWidth = 1f
      smoothRound = 0f
      smoothSmile = 0f
      smoothCheek = 0f
      LxrLipSyncFrame(
        isSpeakingActive = false,
        userMicLevel = smoothMic,
        viseme = LipViseme.REST,
        updatedAtMs = nowMs,
      )
    } else {
      cur
    }
  }

  private fun classifyTranscriptHint(hint: String): LipViseme? {
    val tail = hint.trim().takeLast(6).lowercase(Locale.US)
    if (tail.isEmpty()) return null
    val ch = tail.lastOrNull { !it.isWhitespace() } ?: return null
    return when (ch) {
      'm', 'p', 'b', 'ম', 'প', 'ব', 'ভ', 'ফ' -> LipViseme.BILABIAL_CLOSED
      'o', 'u', 'w', 'ও', 'উ', 'ঊ', 'ৌ', 'ু', 'ূ', 'ো' -> LipViseme.ROUND_VOWEL
      'i', 'e', 'y', 'ই', 'ঈ', 'এ', 'ঐ', 'ি', 'ী', 'ে', 'ৈ' -> LipViseme.WIDE_SMILE
      's', 'z', 'c', 't', 'd', 'স', 'শ', 'ষ', 'জ', 'চ', 'ত', 'দ', 'ট', 'ড' -> LipViseme.CONSONANT_NARROW
      'a', 'অ', 'আ', 'া' -> LipViseme.OPEN_VOWEL
      else -> null
    }
  }

  private data class Quad(val jaw: Float, val width: Float, val round: Float, val smile: Float)
}

data class GirlfriendVideoSyncPlan(
  val windowStartMs: Int,
  val windowEndMs: Int,
  val playbackSpeed: Float,
  val seekTargetMs: Int?,
  val stateChangedToIdleOrListening: Boolean,
)

/**
 * Computes real-time video segment bounds, audio-coupled playback speed, and seek transitions
 * for the AI Girlfriend video avatar (`R.raw.ai_girlfriend_avatar`), keeping calm smiling
 * segments active during IDLE/LISTENING/THINKING and instantly snapping out of speaking
 * segments upon voice interruption.
 */
object LxrGirlfriendVideoSyncController {
  const val SPEAK_WINDOW_START_MS = 120
  const val SPEAK_WINDOW_END_MS = 9250
  const val THINK_WINDOW_START_MS = 4750
  const val THINK_WINDOW_END_MS = 5850
  const val CALM_SMILE_START_MS = 9700
  const val CALM_SMILE_END_MS = 10720

  fun computePlan(
    previousState: AvatarConversationState,
    currentState: AvatarConversationState,
    currentPositionMs: Int,
    lipFrame: LxrLipSyncFrame,
  ): GirlfriendVideoSyncPlan {
    val (winStart, winEnd, speed) =
      when (currentState) {
        AvatarConversationState.SPEAKING -> {
          val dynamicRate =
            if (lipFrame.isSpeakingActive && lipFrame.rmsNormalized >= 0.08f) {
              (0.86f + lipFrame.rmsNormalized * 0.48f).coerceIn(0.86f, 1.34f)
            } else {
              0.24f
            }
          Triple(SPEAK_WINDOW_START_MS, SPEAK_WINDOW_END_MS, dynamicRate)
        }
        AvatarConversationState.THINKING ->
          Triple(THINK_WINDOW_START_MS, THINK_WINDOW_END_MS, 0.62f)
        AvatarConversationState.LISTENING ->
          Triple(
            CALM_SMILE_START_MS,
            CALM_SMILE_END_MS,
            (0.55f + lipFrame.userMicLevel * 0.25f).coerceIn(0.55f, 0.80f),
          )
        AvatarConversationState.IDLE ->
          Triple(CALM_SMILE_START_MS, CALM_SMILE_END_MS, 0.42f)
      }

    val stateFlipped = previousState != currentState
    val outOfWindow = currentPositionMs < winStart || currentPositionMs >= winEnd
    val seekTarget =
      when {
        previousState == AvatarConversationState.SPEAKING && currentState != AvatarConversationState.SPEAKING -> winStart
        previousState != AvatarConversationState.SPEAKING && currentState == AvatarConversationState.SPEAKING && outOfWindow -> winStart
        stateFlipped && outOfWindow -> winStart
        outOfWindow -> winStart
        else -> null
      }

    return GirlfriendVideoSyncPlan(
      windowStartMs = winStart,
      windowEndMs = winEnd,
      playbackSpeed = speed,
      seekTargetMs = seekTarget,
      stateChangedToIdleOrListening =
        previousState == AvatarConversationState.SPEAKING &&
          (currentState == AvatarConversationState.LISTENING || currentState == AvatarConversationState.IDLE),
    )
  }
}
