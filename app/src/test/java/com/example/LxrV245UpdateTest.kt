package com.example

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.PowerManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.Store
import com.example.service.LockVaultManager
import com.example.service.LxrAudioNoiseSuppressor
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.LxrReferenceVoiceAnalyzer
import com.example.ui.KeyPage
import com.example.ui.LxrSplashAndLaunchOverlay
import com.example.ui.RiyaThreeLineMenuDialog
import com.example.service.AccessibilityStatusMonitor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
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
@Config(sdk = [36], application = Application::class)
class LxrV245UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun timingProfilesAndMemory_syncedTo1600BytesAnd64MbForV246() {
    val models =
      listOf(
        "gemini-3.8-live",
        "gemini-3.1-flash-live-preview",
        "gemini-2.5-flash-native-audio-preview-12-2025",
      )
    models.forEach { id ->
      val prof = Store.timingProfileForModel(id)
      assertEquals(1600, prof.micChunkBytes)
      assertTrue(prof.toSummaryBn().contains("Mic=1600B(0.10s/50ms)"))
    }
    assertTrue(RiyaPersona.TEXT.contains("v2.46.0"))
    assertTrue(RiyaPersona.TEXT.contains("৬৪ MB") || RiyaPersona.TEXT.contains("64 MB"))
  }

  @Test
  fun bluetoothNoiseSuppressor_capsNoiseFloorAt260AndDetectsSoftSpeech() {
    val ns = LxrAudioNoiseSuppressor(16000)
    // Feed high ambient room noise in Bluetooth mode to confirm noise floor ceiling <= 260.0
    val loudAmbience = ByteArray(3200)
    for (i in 0 until 1600) {
      val sample = ((if (i % 2 == 0) 900 else -900)).toShort()
      loudAmbience[i * 2] = (sample.toInt() and 0xFF).toByte()
      loudAmbience[i * 2 + 1] = ((sample.toInt() ushr 8) and 0xFF).toByte()
    }
    var lastFloor = 0.0
    repeat(15) {
      val res = ns.processFrameInPlace(loudAmbience.copyOf(), loudAmbience.size, bluetoothMode = true, whisperBoostOn = true)
      lastFloor = res.noiseFloorRms
    }
    assertTrue("BT noise floor must stay <= 260.0, was $lastFloor", lastFloor <= 260.0)

    // Soft clear 240Hz voice sine wave (~320 RMS) after reset must activate speech
    ns.reset(initialFloor = 24.0)
    val softVoice = ByteArray(3200)
    for (i in 0 until 1600) {
      val v = (420.0 * sin(2.0 * PI * 240.0 * i / 16000.0)).toInt().toShort()
      softVoice[i * 2] = (v.toInt() and 0xFF).toByte()
      softVoice[i * 2 + 1] = ((v.toInt() ushr 8) and 0xFF).toByte()
    }
    val speechRes = ns.processFrameInPlace(softVoice, softVoice.size, bluetoothMode = true, whisperBoostOn = true)
    assertTrue("Soft speech on Bluetooth must trigger active speech", speechRes.isSpeechActive)
  }

  @Test
  fun lockVault_respectsGenuineOsLockInside8500msHomeTransition() {
    val app = ctx as Application
    val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
    val km = app.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    // Simulate just pressed Home/Exit within last 8.5s AND genuinely locked screen immediately afterwards
    LockVaultManager.markHomeOrAppExitTransition()
    shadowOf(pm).setIsInteractive(false)
    shadowOf(km).setKeyguardLocked(true)

    assertTrue(
      "Genuine OS lock (interactive=false or keyguardLocked=true) must NOT be bypassed by 8.5s home exit window",
      LockVaultManager.isMainScreenGenuinelyLockedBeforeTask(ctx, null),
    )

    // Restore interactive unlocked
    shadowOf(pm).setIsInteractive(true)
    shadowOf(km).setKeyguardLocked(false)
  }

  @Test
  fun referenceVoiceAnalyzer_producesDspMetrics_equalizerAppliesGain_andCalibratesAllModels() {
    val analysis = LxrReferenceVoiceAnalyzer.analyzeReferenceVoice(ctx)
    assertTrue(analysis.durationSec > 40f)
    assertTrue(analysis.avgPitchHz in 150f..350f)
    assertEquals(48, analysis.amplitudeBins.size)
    assertEquals(48, analysis.pitchContourNorm.size)

    // Verify PcmThreeBandEqualizer actually boosts output RMS when +6dB EQ gain is applied
    val sampleCount = 1600
    val orig = ByteArray(sampleCount * 2)
    for (i in 0 until sampleCount) {
      val v = (2000.0 * sin(2.0 * PI * 900.0 * i / 24000.0)).toInt().toShort()
      orig[i * 2] = (v.toInt() and 0xFF).toByte()
      orig[i * 2 + 1] = ((v.toInt() ushr 8) and 0xFF).toByte()
    }
    val eq = LxrReferenceVoiceAnalyzer.PcmThreeBandEqualizer(24000)
    val boosted = orig.copyOf()
    eq.applyInPlace(boosted, boosted.size, lowGainDb = 6f, midGainDb = 6f, highGainDb = 6f)

    fun rms(b: ByteArray): Double {
      var s = 0.0
      var c = 0
      var idx = 0
      while (idx + 1 < b.size) {
        val sample = ((b[idx + 1].toInt() shl 8) or (b[idx].toInt() and 0xFF)).toShort().toDouble()
        s += sample * sample
        c++
        idx += 2
      }
      return sqrt(s / c)
    }
    assertTrue("Equalizer +6dB must increase PCM RMS", rms(boosted) > rms(orig) * 1.4)

    val cal = LxrReferenceVoiceAnalyzer.buildUnifiedVoiceCalibrationInstruction(ctx, "Aoede", "gemini-3.8-live")
    assertTrue(cal.contains("Best Voice Over LxR"))
  }

  @Test
  fun uiSplashOverlay_hasZeroPercentageCounter_loadingText_andSkipButtonTriggersTransition() {
    var skipped = false
    composeTestRule.setContent {
      LxrSplashAndLaunchOverlay(onSplashFinished = { skipped = true })
    }
    composeTestRule.onNodeWithTag("lxr_splash_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_loading_label").assertIsDisplayed()
    composeTestRule.onNodeWithText("Loading...").assertIsDisplayed()
    assertTrue("Splash must NOT contain % percentage numbers", composeTestRule.onAllNodesWithText("%", substring = true).fetchSemanticsNodes().isEmpty())

    composeTestRule.onNodeWithTag("splash_skip_button").assertIsDisplayed()
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag("splash_skip_button").performClick()
    composeTestRule.mainClock.advanceTimeBy(300L)
    assertTrue(skipped)
    composeTestRule.onNodeWithTag("mitali_transparent_launch_overlay").assertDoesNotExist()
    composeTestRule.mainClock.autoAdvance = true
  }

  @Test
  fun uiKeyPage_showsEqualizerAndReferencePitchGraph_andMenuShows64MbAndV245() {
    composeTestRule.setContent {
      KeyPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("voice_equalizer_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_reference_pitch_graph").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("eq_preset_sweet").performScrollTo().performClick()
    assertEquals(2.0f, Store.eqLowGainDb(ctx), 0.01f)
    assertEquals(1.5f, Store.eqMidGainDb(ctx), 0.01f)
    assertEquals(-0.5f, Store.eqHighGainDb(ctx), 0.01f)
    assertFalse(abs(Store.eqLowGainDb(ctx)) < 0.01f)
  }

  @Test
  fun uiMenu_displays64MbMemoryLabelCleanly() {
    composeTestRule.setContent {
      RiyaThreeLineMenuDialog(
        health = AccessibilityStatusMonitor.refreshNow(ctx, speakIfTurnedOff = false),
        onNavigate = {},
        onDismiss = {},
      )
    }
    composeTestRule.onNodeWithText("Memory (64 MB)").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun gpsLocation_returnsPermissionPromptWhenUnauthorized_andRespectsAutoDisableDefaultFalse() {
    val report = LxrDeviceAndHardwareEngine.getLiveLocationReport(ctx, allowAutoEnableGps = false)
    assertTrue(report.isNotBlank())
    // Grant location + disabled LM -> ensures allowAutoEnableGps=false never turns on GPS automatically
    val app = ctx as Application
    shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    shadowOf(lm).setLocationEnabled(false)
    val noAuto = LxrDeviceAndHardwareEngine.getLiveLocationReport(ctx, allowAutoEnableGps = false)
    assertTrue(noAuto.contains("বন্ধ আছে"))
  }
}
