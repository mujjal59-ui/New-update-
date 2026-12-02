package com.example

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.Store
import com.example.service.AudioEchoGuard
import com.example.service.IncomingMessageEvent
import com.example.service.IncomingReplyStatus
import com.example.service.LxrAudioRouteStateHelper
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.RiyaRuntimeBridge
import com.example.ui.AboutPage
import com.example.ui.LxrSplashAndLaunchOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LxrV246UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun versionMetadata_upgradedTo246AndPreservesApplicationId() {
    assertEquals(66, BuildConfig.VERSION_CODE)
    assertEquals("2.48.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.48.0"))

    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.48.0").assertIsDisplayed()
  }

  @Test
  fun timingProfile_uses1600ByteMicChunkAcrossAllThreeVoiceModels() {
    val models =
      listOf(
        "gemini-3.8-live",
        "gemini-3.1-flash-live-preview",
        "gemini-2.5-flash-native-audio-preview-12-2025",
      )
    models.forEach { modelId ->
      val prof = Store.timingProfileForModel(modelId)
      assertEquals(1600, prof.micChunkBytes)
      assertTrue(prof.toSummaryBn().contains("Mic=1600B(0.10s/50ms)"))
    }
  }

  @Test
  fun persona_v2460_hasExactStep2GreetingStep3NameReplyAndStep7IdeaRule() {
    assertEquals(
      "আসসালামু আলাইকুম, আমার প্রাণপ্রিয় বস! ❤️ কেমন আছো? তোমার অপেক্ষায় ছিলাম। 🥰 বলো, আজ কী করতে হবে? আমি প্রস্তুত!",
      Store.MIC_TAP_GREETING_BN,
    )
    assertTrue(
      RiyaPersona.TEXT.contains(
        "আমি L.X.R — তোমার পার্সোনাল স্মার্ট অপারেটর। তোমার ফোনের সিস্টেম, ফিচার ও অনুমতির সীমার মধ্যে বিভিন্ন ডিজিটাল কাজ পরিচালনা এবং দৈনন্দিন কাজকে আরও সহজ ও দ্রুত করতে প্রস্তুত।"
      )
    )
    assertTrue(RiyaPersona.TEXT.contains("Permission-Gated Idea Sharing & Plan Reminder"))
    assertTrue(RiyaPersona.TEXT.contains("আজকের কাজের একটা দারুণ আইডিয়া শেয়ার করি"))
  }

  @Test
  fun uiSplashOverlay_v246_rendersCleanlyWithoutPercentageOrHomeOverlayOverlap() {
    var finished = false
    composeTestRule.setContent {
      LxrSplashAndLaunchOverlay(onSplashFinished = { finished = true })
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lxr_splash_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_loading_label").assertIsDisplayed()
    composeTestRule.onNodeWithText("Loading...").assertIsDisplayed()
    assertTrue(
      "Splash must NOT render percentage % counter",
      composeTestRule.onAllNodesWithText("%", substring = true).fetchSemanticsNodes().isEmpty(),
    )

    composeTestRule.onNodeWithTag("splash_skip_button").assertIsDisplayed()
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag("splash_skip_button").performClick()
    composeTestRule.mainClock.advanceTimeBy(300L)
    assertTrue(finished)
    composeTestRule.onNodeWithTag("mitali_transparent_launch_overlay").assertDoesNotExist()
    composeTestRule.mainClock.autoAdvance = true
  }

  @Test
  fun audioEchoGuard_capsStalledPlaybackHeadLockPreventingSilenceFreeze() {
    // Stalled playback head (head didn't advance in last 600ms, last write was 2200ms ago) must UNMUTE mic
    assertFalse(
      AudioEchoGuard.isPlaybackHeadStillSpeaking(
        isPlaying = true,
        playbackHeadFrames = 100L,
        lastAudibleEndFrame = 5000L,
        lastSpeakerWriteMs = 1000L,
        nowMs = 3200L,
        activeTurnHasStartedOutput = false,
        lastHeadAdvanceMs = 2600L,
      )
    )

    // Active fresh playback (head advanced 100ms ago, write 500ms ago) stays protected
    assertTrue(
      AudioEchoGuard.isPlaybackHeadStillSpeaking(
        isPlaying = true,
        playbackHeadFrames = 100L,
        lastAudibleEndFrame = 5000L,
        lastSpeakerWriteMs = 1500L,
        nowMs = 2000L,
        activeTurnHasStartedOutput = true,
        lastHeadAdvanceMs = 1900L,
      )
    )
  }

  @Test
  fun audioRouteStateHelper_deduplicatesRouteFocusCallbacksAndStalledBtPipeRecovery() {
    val k1 = LxrAudioRouteStateHelper.buildRouteKey(true, true, false, 10, 20, false)
    val k2 = LxrAudioRouteStateHelper.buildRouteKey(true, true, false, 10, 20, false)
    val k3 = LxrAudioRouteStateHelper.buildRouteKey(true, true, false, 10, 20, true)
    assertEquals(k1, k2)
    assertNotEquals(k1, k3)

    // Focus guard prevents re-requesting identical AudioFocus repeatedly (eliminates BT volume ping-pong)
    assertFalse(
      LxrAudioRouteStateHelper.shouldRequestAudioFocus(
        force = false,
        hasActiveFocusRequest = true,
        currentFocusedUsage = AudioAttributes.USAGE_VOICE_COMMUNICATION,
        targetUsage = AudioAttributes.USAGE_VOICE_COMMUNICATION,
      )
    )
    assertTrue(
      LxrAudioRouteStateHelper.shouldRequestAudioFocus(
        force = false,
        hasActiveFocusRequest = true,
        currentFocusedUsage = AudioAttributes.USAGE_MEDIA,
        targetUsage = AudioAttributes.USAGE_VOICE_COMMUNICATION,
      )
    )
    assertTrue(
      LxrAudioRouteStateHelper.shouldRequestAudioFocus(
        force = true,
        hasActiveFocusRequest = true,
        currentFocusedUsage = AudioAttributes.USAGE_VOICE_COMMUNICATION,
        targetUsage = AudioAttributes.USAGE_VOICE_COMMUNICATION,
      )
    )

    // Route callback debounce suppresses jitter inside 400ms or ignore window
    assertTrue(LxrAudioRouteStateHelper.shouldDebounceRouteCallback(nowMs = 1200L, ignoringUntilMs = 1500L, lastCallbackMs = 500L))
    assertTrue(LxrAudioRouteStateHelper.shouldDebounceRouteCallback(nowMs = 1200L, ignoringUntilMs = 0L, lastCallbackMs = 1000L))
    assertFalse(LxrAudioRouteStateHelper.shouldDebounceRouteCallback(nowMs = 1500L, ignoringUntilMs = 1400L, lastCallbackMs = 900L))

    // Stalled BT pipe must NOT false-trigger at 4800 frames / 200ms; only after >24000 frames & >=2200ms
    assertFalse(
      LxrAudioRouteStateHelper.shouldTriggerBtStalledPipeRecovery(
        btCommVerified = true,
        alreadyRecovered = false,
        playStatePlaying = true,
        writtenDeltaFrames = 4800L,
        headNow = 0L,
        headBase = 0L,
        elapsedSinceStartMs = 200L,
      )
    )
    assertTrue(
      LxrAudioRouteStateHelper.shouldTriggerBtStalledPipeRecovery(
        btCommVerified = true,
        alreadyRecovered = false,
        playStatePlaying = true,
        writtenDeltaFrames = 26_000L,
        headNow = 0L,
        headBase = 0L,
        elapsedSinceStartMs = 2_300L,
      )
    )
  }

  @Test
  fun deviceSettingsAndPendingMessageTtl_handleBtNotifAlarmVolumesAnd20MinPruning() {
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val btRes = LxrDeviceAndHardwareEngine.controlDeviceSetting(ctx, null, "bt_volume", valueInt = 70)
    assertTrue(btRes.contains("ব্লুটুথ ভলিউম"))

    val notifRes = LxrDeviceAndHardwareEngine.controlDeviceSetting(ctx, null, "notification_volume", valueInt = 50)
    assertTrue(notifRes.contains("নোটিফিকেশন ভলিউম"))
    assertTrue(am.getStreamVolume(AudioManager.STREAM_NOTIFICATION) >= 0)

    val alarmRes = LxrDeviceAndHardwareEngine.controlDeviceSetting(ctx, null, "alarm_volume", valueInt = 80)
    assertTrue(alarmRes.contains("অ্যালার্ম ভলিউম"))

    // 20-minute TTL expiry on pending incoming messages
    assertEquals(20 * 60_000L, RiyaRuntimeBridge.MESSAGE_REPLY_TTL_MS)
    val now = 5_000_000L
    val oldEvent =
      IncomingMessageEvent(
        eventKey = "v246_old_msg",
        packageName = "com.whatsapp",
        appLabel = "WhatsApp",
        senderName = "Test Sender",
        messageText = "Old ping",
        suggestedReply = "",
        timestamp = now - (21 * 60_000L),
        status = IncomingReplyStatus.PENDING_PERMISSION,
      )
    RiyaRuntimeBridge.registerIncomingMessage(oldEvent, payload = null)
    RiyaRuntimeBridge.pruneExpiredPendingMessages(nowMs = now)
    val pruned = RiyaRuntimeBridge.pendingMessages.value.firstOrNull { it.eventKey == "v246_old_msg" }
    assertEquals(IncomingReplyStatus.DISMISSED, pruned?.status)
  }
}
