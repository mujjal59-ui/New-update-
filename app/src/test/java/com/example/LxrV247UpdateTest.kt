package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.Store
import com.example.service.AudioEchoGuard
import com.example.service.LxrAppDiscoveryEngine
import com.example.service.LxrAudioRouteStateHelper
import com.example.service.LxrBackgroundTaskManager
import com.example.service.LxrBackgroundTaskStatus
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.LxrReferenceVoiceAnalyzer
import com.example.service.LxrTaskCompletionNotification
import com.example.ui.AboutPage
import com.example.ui.KeyPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LxrV247UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
  }

  @After
  fun tearDown() {
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
  }

  @Test
  fun versionMetadata_upgradedTo247AndPreservesApplicationId() {
    assertEquals(65, BuildConfig.VERSION_CODE)
    assertEquals("2.47.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.47.0"))

    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.47.0").assertIsDisplayed()
  }

  @Test
  fun persona_v2470_includesStep4AdvancedCapabilitiesAndZeroLegacyLeaks() {
    val cap = RiyaPersona.CAPABILITIES_A_TO_Z_BN
    assertTrue(cap.contains("L.X.R — Advanced System Capabilities"))
    assertTrue(cap.contains("[STRICT SYSTEM INSTRUCTION]"))
    listOf("১.", "৫.", "১০.", "১৫.").forEach { marker ->
      assertTrue("Missing Step 4 capability marker $marker", cap.contains(marker))
    }
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("ASYNC TASK COMPLETION REPORT — MANDATORY ZERO-FORGET RULE"))
    assertEquals(
      "আসসালামু আলাইকুম, আমার প্রাণপ্রিয় বস! ❤️ কেমন আছো? তোমার অপেক্ষায় ছিলাম। 🥰 বলো, আজ কী করতে হবে? আমি প্রস্তুত!",
      Store.MIC_TAP_GREETING_BN,
    )
    assertFalse(cap.contains("Priya"))
    assertFalse(cap.contains("Riya"))
    assertFalse(cap.contains("আপনি"))
    assertFalse(cap.contains("আপনার"))
    assertFalse(cap.contains("স্যার"))
  }

  @Test
  fun backgroundTaskManager_neverForgetsAsyncCompletionReportAndDeduplicates() {
    val delivered = mutableListOf<LxrTaskCompletionNotification>()
    LxrBackgroundTaskManager.setCompletionListener { delivered.add(it) }

    val record =
      LxrBackgroundTaskManager.enqueueBackgroundTask(
        ctx = ctx,
        targetApp = "Termux APK Build",
        command = "debug apk",
        operation = "কিছুক্ষণ পরে সম্পন্ন হলে জানাচ্ছি",
        scheduleOsJob = false,
      )

    // Finalizing an enqueued async task must automatically notify the listener without caller remembering a flag
    LxrBackgroundTaskManager.finalizeVerified(
      ctx = ctx,
      taskId = record.taskId,
      rawOutput = "বস, APK বিল্ড সফলভাবে সম্পন্ন হয়েছে।",
    )
    assertEquals(1, delivered.size)
    assertEquals(record.taskId, delivered.first().taskId)
    assertTrue(delivered.first().headlineBn.contains("APK বিল্ড সফলভাবে সম্পন্ন হয়েছে"))

    // Duplicate finalization or external emission for same taskId must be ignored
    val dupEmitted =
      LxrBackgroundTaskManager.emitExternalCompletionNotice(
        ctx = ctx,
        taskId = record.taskId,
        targetApp = "Termux APK Build",
        command = "debug apk",
        status = LxrBackgroundTaskStatus.COMPLETED,
        headlineBn = "ডুপ্লিকেট টেস্ট",
        detailBn = "ডুপ্লিকেট টেস্ট",
      )
    assertFalse(dupEmitted)
    assertEquals(1, delivered.size)

    // When listener is absent (e.g. Live reconnecting), external notice queues cleanly & drains once
    LxrBackgroundTaskManager.setCompletionListener(null)
    val queuedEmitted =
      LxrBackgroundTaskManager.emitExternalCompletionNotice(
        ctx = ctx,
        taskId = "ext_task_v247_2",
        targetApp = "Screen Action",
        command = "report result",
        status = LxrBackgroundTaskStatus.COMPLETED,
        headlineBn = "বস, স্ক্রিনের কাজ সম্পন্ন হয়েছে",
        detailBn = "ব্যাকগ্রাউন্ড কাজ সম্পন্ন হয়েছে",
      )
    assertTrue(queuedEmitted)
    assertEquals(1, LxrBackgroundTaskManager.pendingCompletionNoticeCount())
    val drained = LxrBackgroundTaskManager.drainPendingCompletionNotices()
    assertEquals(1, drained.size)
    assertEquals(0, LxrBackgroundTaskManager.pendingCompletionNoticeCount())

    LxrBackgroundTaskManager.requeueCompletionNotice(drained.first())
    assertEquals(1, LxrBackgroundTaskManager.pendingCompletionNoticeCount())
  }

  @Test
  fun audioEchoGuardAndBtRouteHelper_preventMissedSecondUtteranceAndBtVolumeChurn() {
    // Step 9: After turnComplete (activeTurnHasStartedOutput=false), stalled HAL (>850ms since write & >280ms since head advance) MUST unmute promptly
    assertFalse(
      AudioEchoGuard.isPlaybackHeadStillSpeaking(
        isPlaying = true,
        playbackHeadFrames = 100L,
        lastAudibleEndFrame = 5000L,
        lastSpeakerWriteMs = 1000L,
        nowMs = 1900L,
        activeTurnHasStartedOutput = false,
        lastHeadAdvanceMs = 1500L,
      )
    )

    // Step 17: Active output track must NOT be torn down mid-speech when BT connection state hasn't changed
    assertTrue(
      LxrAudioRouteStateHelper.shouldPreserveActiveOutputTrack(
        isActivelyPlaying = true,
        btConnectedChanged = false,
      )
    )
    assertFalse(
      LxrAudioRouteStateHelper.shouldPreserveActiveOutputTrack(
        isActivelyPlaying = true,
        btConnectedChanged = true,
      )
    )
  }

  @Test
  fun displayRefreshHelper_selectsResolutionMatched120HzActiveAnd60HzIdle() {
    val current = LxrDisplayRefreshHelper.DisplayModeInfo(modeId = 1, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 60f)
    val modes =
      listOf(
        current,
        LxrDisplayRefreshHelper.DisplayModeInfo(modeId = 2, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 90f),
        LxrDisplayRefreshHelper.DisplayModeInfo(modeId = 3, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 120f),
        LxrDisplayRefreshHelper.DisplayModeInfo(modeId = 4, physicalWidth = 720, physicalHeight = 1600, refreshRate = 144f),
      )

    val active = LxrDisplayRefreshHelper.selectTargetDisplayMode(modes, current, highRefreshActive = true)
    assertEquals(3, active?.modeId)
    assertEquals(120f, active?.refreshRate ?: 0f, 0.1f)

    val idle = LxrDisplayRefreshHelper.selectTargetDisplayMode(modes, current, highRefreshActive = false)
    assertEquals(1, idle?.modeId)
    assertEquals(60f, idle?.refreshRate ?: 0f, 0.1f)
  }

  @Test
  fun appDiscoveryAndLocation_coverStep18AliasesAndStep22GpsPermissionGuard() {
    assertTrue(LxrAppDiscoveryEngine.expandSearchTerms("assistant").contains("google assistant"))
    assertTrue(LxrAppDiscoveryEngine.expandSearchTerms("files by google").contains("nbu.files"))
    assertTrue(LxrAppDiscoveryEngine.expandSearchTerms("android system key verifier").contains("keyverifier"))
    assertTrue(LxrAppDiscoveryEngine.expandSearchTerms("phone services").contains("android.phone"))

    val locReport = LxrDeviceAndHardwareEngine.getLiveLocationReport(ctx, allowAutoEnableGps = false)
    assertTrue(locReport.contains("Location") || locReport.contains("GPS"))
  }

  @Test
  fun voiceEqualizerAndAnalyzer_displayVoiceEnergySpeechRhythmAndSpectrumMetrics() {
    val analysis = LxrReferenceVoiceAnalyzer.analyzeReferenceVoice(ctx)
    assertTrue(analysis.voiceEnergyPercent in 25..99)
    assertTrue(analysis.speechRhythmScore in 55..98)
    assertTrue(analysis.speechRhythmLabelBn.isNotBlank())
    assertTrue(analysis.summaryBn().contains("Energy ${analysis.voiceEnergyPercent}%"))
    assertTrue(analysis.summaryBn().contains("Rhythm ${analysis.speechRhythmScore}%"))

    composeTestRule.setContent {
      KeyPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("voice_equalizer_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_reference_pitch_graph").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_spectrum_metrics_row").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_energy_rhythm_row").performScrollTo().assertIsDisplayed()
  }
}
