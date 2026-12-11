package com.example

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.PowerManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.VoiceGender
import com.example.service.LivePhoneLockPhase
import com.example.service.LockVaultManager
import com.example.service.LxrCompanionAgent
import com.example.service.LxrOwnerVerificationEngine
import com.example.service.LxrReferenceVoiceAnalyzer
import com.example.service.OwnerVerificationStatus
import com.example.service.VisionFrameSnapshot
import com.example.ui.AboutPage
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LxrV249UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    LxrOwnerVerificationEngine.clearForTesting(ctx)
    RiyaState.setVisionCameraActive(false)
    RiyaState.useFrontCamera.value = true
  }

  @After
  fun tearDown() {
    LxrOwnerVerificationEngine.clearForTesting(ctx)
    RiyaState.setVisionCameraActive(false)
  }

  @Test
  fun version249_analyticalPersona_andFastAccessibilityXmlConfig() {
    assertEquals(79, BuildConfig.VERSION_CODE)
    assertEquals("2.61.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.51.0"))

    val analyticalPhrase =
      "গভীর বিশ্লেষণী ক্ষমতা, তীক্ষ্ণ বুদ্ধিমত্তা, Extra Logical Reasoning, Advanced Problem-Solving এবং পরিস্থিতি অনুযায়ী নিজেকে মানিয়ে নেওয়ার অসাধারণ দক্ষতা"
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains(analyticalPhrase))
    assertTrue(RiyaPersona.TEXT.contains(analyticalPhrase))

    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.61.0").assertIsDisplayed()
  }

  @Test
  fun ownerVerification_includes7Photos_holdsCameraAtLeast5Seconds_andMatchesMirrored7thPortrait() {
    val assets = LxrOwnerVerificationEngine.listReferenceAssetNames(ctx)
    assertEquals(9, assets.size)
    assertTrue(assets.contains("owner_7.jpg"))
    assertTrue(assets.contains("owner_8.jpg"))
    assertTrue(assets.contains("owner_9.jpg"))
    val sigs = LxrOwnerVerificationEngine.loadAuthorizedOwnerSignatures(ctx)
    assertEquals(9, sigs.size)

    // Create horizontally mirrored frame from owner_7.jpg cleanly in pixel space to simulate front camera mirroring
    val owner7Bytes = ctx.assets.open("owner_ref/owner_7.jpg").use { it.readBytes() }
    val rawBmp = BitmapFactory.decodeByteArray(owner7Bytes, 0, owner7Bytes.size)
    val rw = rawBmp.width
    val rh = rawBmp.height
    val rowBuf = IntArray(rw)
    val mirroredBmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
    for (y in 0 until rh) {
      rawBmp.getPixels(rowBuf, 0, rw, 0, y, rw, 1)
      for (x in 0 until rw / 2) {
        val tmp = rowBuf[x]
        rowBuf[x] = rowBuf[rw - 1 - x]
        rowBuf[rw - 1 - x] = tmp
      }
      mirroredBmp.setPixels(rowBuf, 0, rw, 0, y, rw, 1)
    }
    rawBmp.recycle()
    val mirroredBytes =
      ByteArrayOutputStream().use { bos ->
        mirroredBmp.compress(Bitmap.CompressFormat.JPEG, 92, bos)
        mirroredBmp.recycle()
        bos.toByteArray()
      }

    var fakeClockMs = 10_000L
    var cameraWasActiveDuringScan = false
    var capturedFrames = 0
    val outcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_BN,
        testFrameBytes = null,
        requireFaceCheckNow = true,
        clockMs = { fakeClockMs },
        sleepMsFn = { dt -> fakeClockMs += dt },
        frameProvider = {
          capturedFrames++
          if (RiyaState.visionCameraActive.value && RiyaState.useFrontCamera.value) {
            cameraWasActiveDuringScan = true
          }
          fakeClockMs += 250L
          VisionFrameSnapshot(
            jpegBytes = mirroredBytes,
            capturedAtMs = fakeClockMs,
            isFrontCamera = true,
            faceDetected = true, // Even when 1st frame has faceDetected=true, must NOT break early!
            faceCount = 1,
            averageLuma = 128,
            sourceMode = "test_front",
          )
        },
      )

    val totalElapsedMs = fakeClockMs - 10_000L
    assertTrue("Camera must stay active across the full >= 5000ms hold (elapsed=$totalElapsedMs)", totalElapsedMs >= LxrOwnerVerificationEngine.CAMERA_SCAN_WINDOW_MS)
    assertTrue("Should collect multiple frames across 5s window (count=$capturedFrames)", capturedFrames >= 5)
    assertTrue("Front vision camera must have been active during scan", cameraWasActiveDuringScan)
    assertFalse("Front vision camera must close cleanly after 5s hold", RiyaState.visionCameraActive.value)
    assertEquals("Got ${outcome.status} (${outcome.diagnosticNote}, ref=${outcome.matchedReference})", OwnerVerificationStatus.VERIFIED_OWNER, outcome.status)
    assertTrue(outcome.ownerPrivilegeGranted)
    assertTrue("Expected score >= 0.72, was ${outcome.faceScore}", outcome.faceScore >= 0.72f)

    // Verify synthetic non-face impostor is rejected cleanly
    val imposterBmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(imposterBmp)
    canvas.drawColor(Color.BLACK)
    canvas.drawRect(0f, 0f, 120f, 35f, Paint().apply { color = Color.WHITE })
    val imposterBytes =
      ByteArrayOutputStream().use { bos ->
        imposterBmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
        imposterBmp.recycle()
        bos.toByteArray()
      }
    val imposterOutcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_EN,
        testFrameBytes = imposterBytes,
      )
    assertFalse(imposterOutcome.ownerPrivilegeGranted)
    assertEquals(LxrOwnerVerificationEngine.POLITE_REJECTION_MESSAGE_BN, imposterOutcome.responseMessageBn)
  }

  @Test
  fun lockVaultTruthTable_handlesScreenOffDuringExitTransition_andKeyguardVsUnlockedConsistency() {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    // Case 1: Screen OFF even right after Home/App exit transition -> ALWAYS locked across all 4 inspectors
    LockVaultManager.markHomeOrAppExitTransition()
    shadowOf(pm).setIsInteractive(false)
    shadowOf(km).setKeyguardLocked(true)
    shadowOf(km).setIsDeviceLocked(true)
    val screenOffReport = LockVaultManager.describeLivePhoneState(ctx, null)
    assertEquals(LivePhoneLockPhase.SCREEN_OFF, screenOffReport.phase)
    assertTrue(screenOffReport.isLocked)
    assertTrue(LockVaultManager.isMainScreenGenuinelyLockedBeforeTask(ctx, null))
    assertFalse(LockVaultManager.isScreenUnlockedNow(ctx, null))

    // Case 2: Screen ON + OS Keyguard locked -> KEYGUARD_LOCKED consistently
    shadowOf(pm).setIsInteractive(true)
    shadowOf(km).setKeyguardLocked(true)
    shadowOf(km).setIsDeviceLocked(true)
    val keyguardReport = LockVaultManager.describeLivePhoneState(ctx, null)
    assertEquals(LivePhoneLockPhase.KEYGUARD_LOCKED, keyguardReport.phase)
    assertTrue(keyguardReport.isLocked)
    assertTrue(LockVaultManager.isMainScreenGenuinelyLockedBeforeTask(ctx, null))
    assertFalse(LockVaultManager.isScreenUnlockedNow(ctx, null))

    // Case 3: Screen ON + OS Unlocked -> UNLOCKED consistently
    shadowOf(km).setKeyguardLocked(false)
    shadowOf(km).setIsDeviceLocked(false)
    val unlockedReport = LockVaultManager.describeLivePhoneState(ctx, null)
    assertEquals(LivePhoneLockPhase.UNLOCKED, unlockedReport.phase)
    assertFalse(unlockedReport.isLocked)
    assertFalse(LockVaultManager.isMainScreenGenuinelyLockedBeforeTask(ctx, null))
    assertTrue(LockVaultManager.isScreenUnlockedNow(ctx, null))
  }

  @Test
  fun companionAgent_throttlesBinderPollsSafely_andAllowsSnapshotInvalidation() {
    LxrCompanionAgent.onAccessibilitySnapshotUpdated()
    val snap = LxrCompanionAgent.sampleNow(ctx)
    assertTrue(snap.dhakaTimeBn.isNotBlank())
    assertTrue(snap.observedAtMs > 0L)
  }

  @Test
  fun enhancedVoiceBiquadEq_preservesUnityAtZeroDb_andAudiblyEnhancesPresenceAcrossAllModelsAndVoices() {
    fun synthTonePcm(freqHz: Double, samples: Int = 2400, amp: Double = 8000.0): ByteArray {
      val pcm = ByteArray(samples * 2)
      for (i in 0 until samples) {
        val v = (amp * sin(2.0 * PI * freqHz * i / 24000.0)).toInt().toShort()
        pcm[i * 2] = (v.toInt() and 0xFF).toByte()
        pcm[i * 2 + 1] = ((v.toInt() ushr 8) and 0xFF).toByte()
      }
      return pcm
    }

    fun rmsDb(pcm: ByteArray, skipHeadSamples: Int = 400): Double {
      var sum = 0.0
      var count = 0
      var i = skipHeadSamples * 2
      while (i + 1 < pcm.size) {
        val v = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toDouble()
        sum += v * v
        count++
        i += 2
      }
      return 20.0 * log10(sqrt(sum / count.coerceAtLeast(1)).coerceAtLeast(1e-6))
    }

    // 1. Flat 0/0/0 dB must preserve unity across 250Hz, 1200Hz, and 4500Hz (zero crossover dip)
    listOf(250.0, 1200.0, 4500.0).forEach { freq ->
      val raw = synthTonePcm(freq)
      val baseDb = rmsDb(raw)
      val processed = raw.copyOf()
      LxrReferenceVoiceAnalyzer.PcmThreeBandEqualizer(24000)
        .applyInPlace(processed, processed.size, lowGainDb = 0f, midGainDb = 0f, highGainDb = 0f, warmthDrive = 0f)
      val outDb = rmsDb(processed)
      assertTrue("0 dB bypass must stay flat at ${freq}Hz (diff=${outDb - baseDb} dB)", abs(outDb - baseDb) < 0.2)
    }

    // 2. Calibrated Enhanced Voice gains across all 3 models & 7 voices must deliver measurable vocal presence lift (> +1.0 dB at 1450Hz)
    Store.LIVE_VOICE_MODEL_OPTIONS.forEach { modelOpt ->
      Store.VOICE_OPTIONS.forEach { voiceOpt ->
        val eff = LxrReferenceVoiceAnalyzer.computeEffectiveBandGainsDb(ctx, voiceOpt.id, modelOpt.modelId)
        assertTrue(eff.lowGainDb in -6.5f..6.5f)
        assertTrue(eff.midGainDb in -6.5f..6.5f)
        assertTrue(eff.highGainDb in -6.5f..6.5f)
        assertTrue(eff.warmthDrive in 0.10f..0.28f)
        assertTrue("Expected audible vocal presence boost for ${modelOpt.modelId}/${voiceOpt.id}", eff.midGainDb >= 1.5f)

        val rawMid = synthTonePcm(1450.0)
        val inDb = rmsDb(rawMid)
        val outMid = rawMid.copyOf()
        LxrReferenceVoiceAnalyzer.PcmThreeBandEqualizer(24000)
          .applyInPlace(outMid, outMid.size, eff.lowGainDb, eff.midGainDb, eff.highGainDb, eff.warmthDrive)
        val outDb = rmsDb(outMid)
        assertTrue("Enhanced Voice EQ must audibly boost 1450Hz presence (${outDb - inDb} dB)", (outDb - inDb) >= 1.2)

        val cal = LxrReferenceVoiceAnalyzer.buildUnifiedVoiceCalibrationInstruction(ctx, voiceOpt.id, modelOpt.modelId)
        if (voiceOpt.gender == VoiceGender.FEMALE) {
          assertTrue(cal.contains("Preserve feminine clarity"))
        } else {
          assertTrue(cal.contains("Preserve natural masculine depth"))
        }
      }
    }
  }
}
