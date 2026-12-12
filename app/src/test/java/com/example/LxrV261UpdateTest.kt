package com.example

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.LxrTimingConfig
import com.example.data.ReplyDelayOption
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AgentDomainPool
import com.example.service.CognitiveRouteAction
import com.example.service.LivePhoneLockPhase
import com.example.service.LivePhoneStateReport
import com.example.service.LockVaultManager
import com.example.service.LxrAgentCode
import com.example.service.LxrAgentSeparationRegistry
import com.example.service.LxrBackgroundExecutionPolicy
import com.example.service.LxrCognitiveBrain
import com.example.service.LxrGmailInboxEngine
import com.example.service.LxrSocialAndBrowserAgent
import com.example.service.LxrVoiceStartupTracer
import com.example.service.OAuthTokenStore
import com.example.service.RiyaAccessibilityService
import com.example.service.RiyaVoiceManager
import com.example.service.SmartLockExecutionMode
import com.example.service.VoiceStartMode
import com.example.service.YoutubeInvitationDetails
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.YoutubeChannelManagerTabContent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV261UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    runCatching {
      val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
      field.isAccessible = true
      (field.get(null) as? MutableMap<*, *>)?.clear()
    }
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_yt_oauth_tokens", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    LxrVoiceStartupTracer.resetForTesting()
    RiyaState.jarvisModeActive.value = false
    RiyaState.running.value = false
    RiyaState.isUiForeground = false
  }

  @After
  fun tearDown() {
    LxrVoiceStartupTracer.clockProvider = { android.os.SystemClock.elapsedRealtime() }
    LxrVoiceStartupTracer.resetForTesting()
    OAuthTokenStore.clear(ctx)
    Store.clear(ctx)
  }

  @Test
  fun version261_metadataPreservesAppIdAndAgentSeparation_andAboutPageRendersCleanly() {
    assertEquals(80, BuildConfig.VERSION_CODE)
    assertEquals("2.62.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertEquals(64L * 1024L * 1024L, Store.CAP)
    assertEquals(180, Store.RETENTION_DAYS)

    val sep = LxrAgentSeparationRegistry.validateNoCollisionsAndSeparation()
    assertTrue(sep.valid)
    assertEquals(15, LxrAgentCode.entries.size)
    assertEquals(16, YoutubeSpecialistAgent.entries.size)
    assertTrue(LxrAgentSeparationRegistry.generalAgents().all { it.pool == AgentDomainPool.GENERAL_15 })
    assertTrue(LxrAgentSeparationRegistry.youtubeAgents().all { it.pool == AgentDomainPool.YOUTUBE_16 })

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.62.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("What this app can do, A to Z").assertIsDisplayed()
  }

  @Test
  fun ultraFast15CategoryTimingConfig_unifiedAcrossAll7ModelsAndReconnectCurve() {
    // Reply delay presets: Instant=0ms, Fast=16ms, Normal=30ms
    assertEquals(0L, LxrTimingConfig.REPLY_DELAY_INSTANT_MS)
    assertEquals(16L, LxrTimingConfig.REPLY_DELAY_FAST_MS)
    assertEquals(30L, LxrTimingConfig.REPLY_DELAY_NORMAL_MS)
    assertEquals(0L, ReplyDelayOption.INSTANT.voiceDelayMs)
    assertEquals(16L, ReplyDelayOption.FAST.voiceDelayMs)
    assertEquals(30L, ReplyDelayOption.NORMAL.voiceDelayMs)

    // Legacy ReplyDelayOption integer migration
    assertEquals(ReplyDelayOption.INSTANT, ReplyDelayOption.fromSeconds(0))
    assertEquals(ReplyDelayOption.FAST, ReplyDelayOption.fromSeconds(5))
    assertEquals(ReplyDelayOption.FAST, ReplyDelayOption.fromSeconds(8))
    assertEquals(ReplyDelayOption.FAST, ReplyDelayOption.fromSeconds(16))
    assertEquals(ReplyDelayOption.NORMAL, ReplyDelayOption.fromSeconds(10))
    assertEquals(ReplyDelayOption.NORMAL, ReplyDelayOption.fromSeconds(15))
    assertEquals(ReplyDelayOption.NORMAL, ReplyDelayOption.fromSeconds(30))

    // Audio / WS / Screen Watching / Event-Driven Bounds
    assertEquals(1600, LxrTimingConfig.MIC_CHUNK_BYTES)
    assertEquals(6400, LxrTimingConfig.MIN_AUDIO_RECORD_BUFFER_BYTES)
    assertEquals(4, LxrTimingConfig.AUDIO_TRACK_BUFFER_MULTIPLIER)
    assertEquals(10L, LxrTimingConfig.WS_PING_INTERVAL_SEC)
    assertEquals(6_000L, LxrTimingConfig.LIVE_SETUP_TIMEOUT_MS)
    assertEquals(2_000L, LxrTimingConfig.SCREEN_WATCH_INTERVAL_MS)
    assertEquals(500L, LxrTimingConfig.SCREEN_SCAN_MIN_GAP_MS)
    assertEquals(1_000L, LxrTimingConfig.BOSS_SPEAKING_GAP_MS)
    assertEquals(1_000L, LxrTimingConfig.AI_SPEAKING_GAP_MS)

    // Reconnect curve: 1000ms -> 1750ms -> 2500ms -> ... capped at 5000ms
    assertEquals(1_000L, LxrTimingConfig.computeReconnectDelayMs(1))
    assertEquals(1_750L, LxrTimingConfig.computeReconnectDelayMs(2))
    assertEquals(2_500L, LxrTimingConfig.computeReconnectDelayMs(3))
    assertEquals(5_000L, LxrTimingConfig.computeReconnectDelayMs(10))

    // All 7 models share unified timing profile
    assertEquals(7, LxrTimingConfig.UNIFIED_SEVEN_MODEL_IDS.size)
    LxrTimingConfig.UNIFIED_SEVEN_MODEL_IDS.forEach { modelId ->
      val p = Store.timingProfileForModel(modelId)
      assertEquals(1600, p.micChunkBytes)
      assertEquals(10L, p.wsPingIntervalSec)
      assertEquals(6_000L, p.setupTimeoutMs)
      assertEquals(1_000L, p.reconnectDelayMs)
      assertEquals(2_000L, p.screenWatchIntervalMs)
      assertEquals(500L, p.screenScanMinGapMs)
    }

    LxrVoiceStartupTracer.beginSession(
      tag = "v261_ultra_fast",
      mode = VoiceStartMode.COLD_START,
    )
    assertTrue(LxrVoiceStartupTracer.latestSnapshot().isUltraFastTimingCompliant())
  }

  @Test
  fun midSpeechInterruptionCheckpoint_persistsRecoversAndClearsCleanly() {
    val interruptedLine = "বস, তোমার ইউটিউব চ্যানেলের শেষ ভিডিওর সিটিআর ছিল ৬.৮ শতাংশ এবং আজ সন্ধ্যায়"
    Store.setLastInterruptedSpeech(ctx, interruptedLine, tsMs = System.currentTimeMillis() - 3_000L)
    assertEquals(interruptedLine, Store.lastInterruptedSpeechText(ctx))

    assertTrue(LxrCognitiveBrain.isMidSpeechResumeQuery("কী বলতেছিলে?"))
    assertTrue(LxrCognitiveBrain.isMidSpeechResumeQuery("আবার বলো"))

    val cog = LxrCognitiveBrain.analyzeRequest(ctx, "কী বলতেছিলে?")
    assertEquals(CognitiveRouteAction.RESUME_TASK, cog.routeAction)
    assertFalse(cog.needsClarification)
    assertTrue(cog.promptAugmentationBn.contains(interruptedLine.take(30)))
    assertTrue(cog.promptAugmentationBn.contains("MID-SPEECH INTERRUPTED RECOVERY"))

    Store.clearLastInterruptedSpeech(ctx)
    assertEquals("", Store.lastInterruptedSpeechText(ctx))
  }

  @Test
  fun backgroundExecutionPolicy_pausesWhenAccessibilityOffOrAppClosed_andRunsOnlyWhenBothActive() {
    // 1. Accessibility OFF + App running -> background automation MUST be blocked
    assertFalse(
      LxrBackgroundExecutionPolicy.canRunBackgroundAutomation(
        accessibilityActive = false,
        appOrServiceRunning = true,
      )
    )
    // 2. Accessibility ON + App & Service closed -> background automation MUST be blocked
    assertFalse(
      LxrBackgroundExecutionPolicy.canRunBackgroundAutomation(
        accessibilityActive = true,
        appOrServiceRunning = false,
      )
    )
    // 3. Both OFF -> blocked
    assertFalse(
      LxrBackgroundExecutionPolicy.canRunBackgroundAutomation(
        accessibilityActive = false,
        appOrServiceRunning = false,
      )
    )
    // 4. Both ON -> resumes cleanly
    assertTrue(
      LxrBackgroundExecutionPolicy.canRunBackgroundAutomation(
        accessibilityActive = true,
        appOrServiceRunning = true,
      )
    )
  }

  @Test
  fun lockVaultSmartGuard_neverSwipesUnlockedScreen_andHonestsAccessibilityOffState() {
    val unlockedState = LivePhoneStateReport(
      phase = LivePhoneLockPhase.UNLOCKED,
      isLocked = false,
      activePackage = "com.whatsapp",
      summaryBn = "স্ক্রিন আনলক অবস্থায় আছে।",
    )
    val plan = LockVaultManager.evaluateSmartLockExecutionDecision(
      phoneState = unlockedState,
      requiresForegroundUi = true,
      autoUnlockEnabled = true,
      hasSavedCredentials = true,
      isDeviceSecure = true,
    )
    assertEquals(SmartLockExecutionMode.UNLOCKED_DIRECT_EXECUTION, plan.mode)
    assertFalse(plan.shouldWakeScreen)
    assertFalse(plan.shouldSwipeKeyguard)
    assertFalse(plan.shouldRelockAfterFinish)

    // Without Accessibility live service, bottom-edge unlocked swipe blocker remains intact
    assertTrue(
      LockVaultManager.shouldBlockBottomEdgeSwipe(
        isUnlocked = true,
        inHomeOrExitTransition = false,
        startY = 2300f,
        endY = 1100f,
        screenHeight = 2400f,
      )
    )
    assertFalse(LxrBackgroundExecutionPolicy.canRunBackgroundTasks(ctx))
  }

  @Test
  fun youtubeManagerAccountAndAcceptedInvitations_persistAcrossExpiryAndClearZeroOAuthText() {
    val inv = YoutubeInvitationDetails(
      detected = true,
      channelTitle = "LxR Gaming BD",
      channelId = "UCv261PersistTestChannel",
      inviterLabel = "Creator Boss",
      roleLabel = "Manager",
      acceptUrl = "https://studio.youtube.com/channel/UCv261PersistTestChannel/permissions",
    )
    OAuthTokenStore.recordAcceptedInvitation(ctx, inv)
    OAuthTokenStore.saveTokens(
      context = ctx,
      accessToken = "ya29.initial_token",
      refreshToken = "",
      expiresInSec = 3600L,
      scopes = listOf("https://www.googleapis.com/auth/youtube.readonly"),
      channelId = inv.channelId,
      channelTitle = inv.channelTitle,
      accountEmail = "Lxrai306611@gmail.com",
      channelVerified = true,
    )

    assertEquals("Lxrai306611@gmail.com", Store.youtubeManagerAccountEmail(ctx))
    assertEquals(1, OAuthTokenStore.getRecordedAcceptedInvitations(ctx).size)

    // Simulate 1h+ access token invalidation while keeping account email & invitation record
    OAuthTokenStore.invalidateAccessToken(ctx, keepEmail = true)
    val statusAfterExpiry = OAuthTokenStore.getStatus(ctx)
    assertFalse(statusAfterExpiry.connected)
    assertTrue(statusAfterExpiry.hasPersistentConnection)
    assertEquals("Lxrai306611@gmail.com", statusAfterExpiry.accountEmail)
    assertEquals(1, OAuthTokenStore.getRecordedAcceptedInvitations(ctx).size)

    val designated = LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx)
    assertEquals("Lxrai306611@gmail.com", designated.activeSignedInEmail)
    assertTrue(designated.matchesDesignated)

    // UI renders without any visible "OAuth" jargon
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          YoutubeChannelManagerTabContent(handoff = null)
        }
      }
    }
    composeTestRule.waitForIdle()
    assertTrue(
      "UI must not display raw OAuth text",
      composeTestRule.onAllNodesWithText("OAuth", substring = true, ignoreCase = true)
        .fetchSemanticsNodes()
        .isEmpty(),
    )

    // Explicit disconnect clears persistent state cleanly
    OAuthTokenStore.clear(ctx)
    val statusAfterClear = OAuthTokenStore.getStatus(ctx)
    assertFalse(statusAfterClear.hasPersistentConnection)
    assertEquals("", Store.youtubeManagerAccountEmail(ctx))
    assertTrue(OAuthTokenStore.getRecordedAcceptedInvitations(ctx).isEmpty())
  }

  @Test
  fun all11BnBdVoices_stageTagSanitization_andSocialPostPlans_verified() {
    assertEquals(11, Store.VOICE_OPTIONS.size)
    val cleaned = RiyaVoiceManager.validateAndNormalizeSpeechOutput(
      "[whispering] বস শোনো! [থেমে] কাজটা শেষ হয়েছে [laughs] এবং সব ঠিক আছে।"
    )
    assertFalse(cleaned.contains("whispering", ignoreCase = true))
    assertFalse(cleaned.contains("থেমে"))
    assertFalse(cleaned.contains("laughs", ignoreCase = true))
    assertTrue(cleaned.contains("বস শোনো") && cleaned.contains("কাজটা শেষ হয়েছে"))

    // Facebook Post settings top-right SHARE flow
    val fbPlan = LxrSocialAndBrowserAgent.buildFacebookPostPlan(
      action = "post",
      hasMediaAttachment = false,
      caption = "LXR--AI v2.61.0 Update",
    )
    assertEquals("post_settings_share", fbPlan[fbPlan.size - 2].actionKey)
    assertEquals(RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT, fbPlan[fbPlan.size - 2].targetRegion)
    assertEquals("verify_feed_just_now", fbPlan.last().actionKey)

    // Instagram Profile -> top-left '+' -> Post/Reel -> Next -> Next -> Caption & Share
    val igPlan = LxrSocialAndBrowserAgent.buildInstagramPostPlan(
      action = "reel",
      caption = "Demo Reel",
    )
    assertEquals(6, igPlan.size)
    assertEquals("open_profile_tab", igPlan[0].actionKey)
    assertEquals("tap_top_left_plus", igPlan[1].actionKey)
    assertEquals(RiyaAccessibilityService.ScreenControlRegion.TOP_LEFT, igPlan[1].targetRegion)
    assertEquals("select_reel", igPlan[2].actionKey)
    assertEquals("media_select_next", igPlan[3].actionKey)
    assertEquals("editor_next", igPlan[4].actionKey)
    assertEquals("caption_and_share", igPlan[5].actionKey)
  }
}
