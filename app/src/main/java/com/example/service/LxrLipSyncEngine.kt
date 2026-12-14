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

  private val stateLock = Any()
  private val _frame = MutableStateFlow(LxrLipSyncFrame.REST)
  val frame: StateFlow<LxrLipSyncFrame> = _frame.asStateFlow()

  @Volatile private var smoothJaw = 0f
  @Volatile private var smoothWidth = 1f
  @Volatile private var smoothRound = 0f
  @Volatile private var smoothSmile = 0f
  @Volatile private var smoothCheek = 0f
  @Volatile private var smoothMic = 0f
  @Volatile private var lastAudibleSpeechMs = 0L
  @Volatile private var phaseRad = 0f

  fun onOutgoingPcmFrame(
    pcm: ByteArray,
    byteLength: Int = pcm.size,
    sampleRateHz: Int = 24000,
    recentTranscriptHint: String = "",
    nowMs: Long = System.currentTimeMillis(),
  ): LxrLipSyncFrame {
    val usableBytes = minOf(byteLength, pcm.size) and 0x7FFFFFFE
    if (usableBytes < 2) {
      return decayTowardRest(nowMs)
    }

    var sumSq = 0.0
    var zeroCrossings = 0
    var prevSample = 0
    val sampleCount = usableBytes / 2
    var i = 0
    while (i + 1 < usableBytes) {
      val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toInt()
      sumSq += s.toDouble() * s.toDouble()
      if (i > 0 && ((prevSample >= 0 && s < 0) || (prevSample < 0 && s >= 0))) {
        zeroCrossings++
      }
      prevSample = s
      i += 2
    }

    val rms = if (sampleCount > 0) sqrt(sumSq / sampleCount) else 0.0
    val zcrRate = if (sampleCount > 1) zeroCrossings.toFloat() / (sampleCount - 1).toFloat() else 0f
    return applyAcousticMetrics(
      rms = rms,
      zcrRate = zcrRate,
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
      lastAudibleSpeechMs = 0L
      phaseRad = 0f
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

  private fun applyAcousticMetrics(
    rms: Double,
    zcrRate: Float,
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

      val viseme =
        when {
          loudness < 0.14f && hintBias == LipViseme.BILABIAL_CLOSED -> LipViseme.BILABIAL_CLOSED
          zcrRate >= 0.22f -> LipViseme.CONSONANT_NARROW
          hintBias == LipViseme.BILABIAL_CLOSED && loudness < 0.28f -> LipViseme.BILABIAL_CLOSED
          hintBias == LipViseme.ROUND_VOWEL && zcrRate < 0.14f -> LipViseme.ROUND_VOWEL
          hintBias == LipViseme.WIDE_SMILE && zcrRate < 0.18f -> LipViseme.WIDE_SMILE
          zcrRate <= 0.11f && loudness >= 0.25f -> LipViseme.OPEN_VOWEL
          else -> hintBias ?: LipViseme.OPEN_VOWEL
        }

      val (targetJaw, targetWidth, targetRound, targetSmile) =
        when (viseme) {
          LipViseme.REST -> Quad(0f, 1f, 0f, 0f)
          LipViseme.BILABIAL_CLOSED -> Quad(0.06f, 0.96f, 0.08f, 0.05f)
          LipViseme.CONSONANT_NARROW -> Quad((0.20f + loudness * 0.20f).coerceIn(0.18f, 0.44f), 1.03f, 0.05f, 0.12f)
          LipViseme.WIDE_SMILE -> Quad((0.26f + loudness * 0.34f).coerceIn(0.24f, 0.64f), 1.09f, 0.0f, 0.35f)
          LipViseme.OPEN_VOWEL -> Quad((0.38f + loudness * 0.60f).coerceIn(0.32f, 0.96f), 1.01f, 0.12f, 0.18f)
          LipViseme.ROUND_VOWEL -> Quad((0.32f + loudness * 0.50f).coerceIn(0.28f, 0.84f), 0.87f, 0.72f, 0.08f)
        }

      val attack = 0.54f
      smoothJaw = smoothJaw * (1f - attack) + targetJaw * attack
      smoothWidth = smoothWidth * (1f - attack) + targetWidth * attack
      smoothRound = smoothRound * (1f - attack) + targetRound * attack
      smoothSmile = smoothSmile * (1f - attack) + targetSmile * attack
      smoothCheek = (smoothJaw * 0.42f + smoothSmile * 0.35f).coerceIn(0f, 1f)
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
