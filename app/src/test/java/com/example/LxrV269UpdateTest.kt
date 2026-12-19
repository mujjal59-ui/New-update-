package com.example

import android.content.Context
import android.graphics.Rect
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.data.HomeTheme
import com.example.data.LxrCapabilityRegistry
import com.example.data.LxrPersonalityMode
import com.example.data.LxrStructuredMemoryManager
import com.example.data.LxrTimingConfig
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.WifeSubPersonality
import com.example.service.LiveVadConfig
import com.example.service.LxrCognitiveBrain
import com.example.service.LxrLipSyncEngine
import com.example.service.RiyaAccessibilityService
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV269UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    LxrLipSyncEngine.resetToRest()
    RiyaState.jarvisModeActive.value = false
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = ""
    RiyaState.running.value = false
    RiyaState.micMuted.value = false
  }

  @After
  fun tearDown() {
    LxrLipSyncEngine.resetToRest()
    Store.clear(ctx)
    RiyaState.jarvisModeActive.value = false
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = ""
    RiyaState.running.value = false
    RiyaState.micMuted.value = false
  }

  @Test
  fun v269_metadataAboutPageAndLayerFreeTheme04VideoRenderCleanly() {
    assertEquals(93, BuildConfig.VERSION_CODE)
    assertEquals("2.70.5", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.70.5"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.5"))
    assertTrue(RiyaPersona.TEXT.contains("v2.51.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.3"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.51.0"))

    // Deleted lip-sync asset must stay absent
    assertEquals(0, ctx.resources.getIdentifier("gf_live_lips", "drawable", ctx.packageName))

    // Theme 04 displays smooth video without live lip-sync layer or floating overlays
    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    RiyaState.running.value = true

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaHomeScreen(
          status = "Speaking",
          running = true,
          camOn = false,
          accessibilityOn = true,
          notifListenerOn = true,
          onMenu = {},
          onMic = {},
          onCam = {},
          onChat = {},
          onSettings = {},
          onFixAccessibility = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("gf_live_video_avatar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_live_rig_avatar").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gf_waveform_visualizer").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gf_live_caption_pill").assertDoesNotExist()
  }

  @Test
  fun aboutPage_displaysVersion269AndCleanSmoothGirlfriendDescription() {
    val cap = LxrCapabilityRegistry.buildAllCapabilities(ctx).first { it.id == "core_personality_modes" }
    assertTrue(cap.titleBn.contains("60fps"))
    assertTrue(cap.titleBn.contains("লিপ-সিঙ্ক লেয়ার ছাড়া"))

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Version 2.70.5 (build 93)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Moods & 4 Live Themes").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun strictIsolation_allTwelveModesAndFiveWifeSubPersonalities_isolateMemoryAndPrompts() {
    assertEquals(13, LxrPersonalityMode.entries.size)
    assertEquals(5, WifeSubPersonality.entries.size)

    // Each Wife sub-personality produces a distinct active scope ID
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.EXTRA_CARING)
    val wifeScopes =
      WifeSubPersonality.entries.map { sub ->
        Store.setWifeSubPersonality(ctx, sub)
        Store.activePersonalityScopeId(ctx)
      }
    assertEquals(5, wifeScopes.distinct().size)
    assertEquals("extra_caring_sweet_caring", wifeScopes[0])
    assertEquals("extra_caring_protective", wifeScopes[4])

    // Write isolated memories into different Wife sub-scopes and Friend / Girlfriend scopes
    Store.rememberForScope(ctx, "SweetWife: চা বানিয়ে রেখেছি জান", "extra_caring_sweet_caring")
    Store.rememberForScope(ctx, "OvimaniWife: কথা বলবো না যাও!", "extra_caring_ovimani")
    Store.rememberForScope(ctx, "Friend: আরে বন্ধু কফি খাবি?", LxrPersonalityMode.FRIEND.id)
    Store.rememberForScope(ctx, "Girlfriend: জান আজ কী প্ল্যান?", LxrPersonalityMode.GIRLFRIEND.id)
    Store.rememberForScope(ctx, "Legacy: বস আজ মিটিং আছে", "care")

    // Legacy "বস" / other mode memories must NOT leak into FRIEND or Ovimani Wife digest/recent
    val friendRecent = Store.recentForScope(ctx, LxrPersonalityMode.FRIEND.id)
    assertTrue(friendRecent.contains("কফি"))
    assertFalse(friendRecent.contains("বস আজ মিটিং"))
    assertFalse(friendRecent.contains("চা বানিয়ে"))

    val friendDigest = Store.build180DayDigest(ctx, activeScope = LxrPersonalityMode.FRIEND.id)
    assertTrue(friendDigest.contains("কফি"))
    assertFalse(friendDigest.contains("বস আজ মিটিং"))
    assertFalse(friendDigest.contains("কথা বলবো না"))

    val ovimaniDigest = Store.build180DayDigest(ctx, activeScope = "extra_caring_ovimani")
    assertTrue(ovimaniDigest.contains("কথা বলবো না"))
    assertFalse(ovimaniDigest.contains("চা বানিয়ে"))
    assertFalse(ovimaniDigest.contains("আরে বন্ধু"))

    // LxrStructuredMemoryManager timeline strictly honors activeScope isolation
    LxrStructuredMemoryManager.appendConversationTurn(
      context = ctx,
      speaker = "USER",
      text = "বন্ধু আজ ক্রিকেট ম্যাচ দেখবো",
      conversationId = "conv_friend",
      sessionId = "sess_1",
      personalityScope = LxrPersonalityMode.FRIEND.id,
    )
    LxrStructuredMemoryManager.appendConversationTurn(
      context = ctx,
      speaker = "USER",
      text = "জান ডিনার রেডি তো?",
      conversationId = "conv_gf",
      sessionId = "sess_2",
      personalityScope = LxrPersonalityMode.GIRLFRIEND.id,
    )

    val friendTimeline = LxrStructuredMemoryManager.queryLatestConversationTimeline(ctx, activeScope = LxrPersonalityMode.FRIEND.id)
    assertTrue(friendTimeline.contains("ক্রিকেট ম্যাচ"))
    assertFalse(friendTimeline.contains("ডিনার রেডি"))

    // Build effective text system instructions: zero "বস" leakage in FRIEND, transparent AI in GIRLFRIEND
    val friendSys =
      RiyaAiRepository.buildEffectiveSystemInstruction(
        jarvisActive = false,
        activeMode = LxrPersonalityMode.FRIEND,
        ownerNickname = "বন্ধু",
      )
    assertTrue(friendSys.contains("বন্ধু"))
    assertFalse(friendSys.contains("সবসময় \"বস\""))
    assertFalse(friendSys.contains("আমি মানুষ"))

    val gfSys =
      RiyaAiRepository.buildEffectiveSystemInstruction(
        jarvisActive = false,
        activeMode = LxrPersonalityMode.GIRLFRIEND,
        ownerNickname = "জান",
      )
    assertTrue(gfSys.contains("AI Companion"))
    assertTrue(gfSys.contains("জান"))
    assertNotEquals(friendSys, gfSys)
  }

  @Test
  fun ultraFastTimings_youtubeSecondSongFilter_andFirstVoiceActivationWorkCleanly() {
    assertEquals("END_SENSITIVITY_HIGH", LiveVadConfig.END_SENSITIVITY)
    assertEquals(0L, LxrTimingConfig.REPLY_DELAY_INSTANT_MS)
    assertEquals(16L, LxrTimingConfig.REPLY_DELAY_FAST_MS)
    assertEquals(30L, LxrTimingConfig.REPLY_DELAY_NORMAL_MS)
    assertEquals(1600, LxrTimingConfig.MIC_CHUNK_BYTES)
    assertEquals(10L, LxrTimingConfig.WS_PING_INTERVAL_SEC)
    assertEquals(200L, LxrTimingConfig.TOOL_YOUTUBE_RETRY_STEP_MS)

    // YouTube 2nd song selector skips ad & previously played song
    val candidates =
      listOf(
        RiyaAccessibilityService.Companion.YoutubeVideoCandidate(
          index = 0,
          description = "Sponsored Game Ad - 30 seconds",
          bounds = Rect(0, 200, 1080, 500),
        ),
        RiyaAccessibilityService.Companion.YoutubeVideoCandidate(
          index = 1,
          description = "Arijit Singh Best Song - 4 minutes",
          bounds = Rect(0, 520, 1080, 900),
        ),
        RiyaAccessibilityService.Companion.YoutubeVideoCandidate(
          index = 2,
          description = "Bangla Romantic Song New - 3 minutes",
          bounds = Rect(0, 920, 1080, 1300),
        ),
      )
    val secondIdx =
      RiyaAccessibilityService.selectBestYoutubeVideoIndex(
        candidates = candidates,
        query = "Bangla song",
        excludeTitle = "Arijit Singh Best Song - 4 minutes",
        screenH = 2400,
      )
    assertEquals(2, secondIdx)

    // First Voice Activation speaks greeting once
    Store.setCompletedFirstEverVoiceGreeting(ctx, false)
    val firstDecision = LxrCognitiveBrain.classifyActivationAndOpening(ctx)
    assertTrue(firstDecision.shouldSpeakOpeningGreeting)
    assertEquals(Store.MIC_TAP_GREETING_BN, firstDecision.greetingTextBn)
  }
}
