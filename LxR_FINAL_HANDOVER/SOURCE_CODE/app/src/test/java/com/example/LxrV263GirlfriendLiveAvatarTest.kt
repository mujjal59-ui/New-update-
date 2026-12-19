package com.example

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.HomeTheme
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AvatarConversationState
import com.example.service.LipViseme
import com.example.service.LxrLipSyncEngine
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.SettingsPage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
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
class LxrV263GirlfriendLiveAvatarTest {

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
    RiyaState.activeWorkLabel.value = null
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
    RiyaState.activeWorkLabel.value = null
  }

  @Test
  fun fourThemesPresent_andReversiblePersonalitySyncPreservesOriginalModes() {
    assertEquals(4, HomeTheme.entries.size)
    assertEquals("LXR AI মাস্টার স্টুডিও", HomeTheme.LXR_STUDIO.titleBn)
    assertEquals("Aria সাইবার AI রুম", HomeTheme.ARIA_CYBER_ROOM.titleBn)
    assertEquals("মীতালী AI স্টুডিও", HomeTheme.MITALI_CYBER_STUDIO.titleBn)
    assertEquals("04 — AI Girlfriend ❤️", HomeTheme.AI_GIRLFRIEND.titleBn)
    assertEquals(3, HomeTheme.AI_GIRLFRIEND.id)

    // Start in BOSS personality + LXR_STUDIO theme, switch to 04 — AI Girlfriend, then switch back
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.BOSS)
    assertEquals(LxrPersonalityMode.BOSS, Store.personalityMode(ctx))
    assertEquals(HomeTheme.LXR_STUDIO, Store.homeTheme(ctx))

    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    assertEquals(HomeTheme.AI_GIRLFRIEND, Store.homeTheme(ctx))
    assertEquals(HomeTheme.AI_GIRLFRIEND.id, RiyaState.homeThemeIndex.value)
    assertEquals(LxrPersonalityMode.GIRLFRIEND, Store.personalityMode(ctx))
    assertEquals(LxrPersonalityMode.GIRLFRIEND, RiyaState.personalityMode.value)
    assertFalse(Store.isJarvisModeActive(ctx))

    // Switching back to an existing non-girlfriend theme restores BOSS personality
    Store.setHomeTheme(ctx, HomeTheme.ARIA_CYBER_ROOM)
    assertEquals(HomeTheme.ARIA_CYBER_ROOM, Store.homeTheme(ctx))
    assertEquals(LxrPersonalityMode.BOSS, Store.personalityMode(ctx))
    assertEquals(LxrPersonalityMode.BOSS, RiyaState.personalityMode.value)

    // Switching personality directly to GIRLFRIEND activates AI_GIRLFRIEND theme & deactivates JARVIS
    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    assertTrue(Store.isJarvisModeActive(ctx))
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.GIRLFRIEND)
    assertFalse(Store.isJarvisModeActive(ctx))
    assertEquals(HomeTheme.AI_GIRLFRIEND, Store.homeTheme(ctx))

    // Switching personality back to FRIEND restores prior non-girlfriend theme
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.FRIEND)
    assertEquals(LxrPersonalityMode.FRIEND, Store.personalityMode(ctx))
    assertEquals(HomeTheme.ARIA_CYBER_ROOM, Store.homeTheme(ctx))

    // Re-activating JARVIS from GIRLFRIEND restores prior non-girlfriend theme cleanly
    Store.setHomeTheme(ctx, HomeTheme.MITALI_CYBER_STUDIO)
    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    assertEquals(LxrPersonalityMode.GIRLFRIEND, Store.personalityMode(ctx))
    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    assertTrue(Store.isJarvisModeActive(ctx))
    assertEquals(HomeTheme.MITALI_CYBER_STUDIO, Store.homeTheme(ctx))
  }

  @Test
  fun lipSyncEngine_drivesVisemesFromAudioAndReturnsImmediatelyToRestWhenSilent() {
    val baseNow = 100_000L

    // Silent zero PCM must stay strictly in LipViseme.REST with jawOpen == 0f
    val silencePcm = ByteArray(960)
    val restFrame = LxrLipSyncEngine.onOutgoingPcmFrame(silencePcm, sampleRateHz = 24000, nowMs = baseNow)
    assertFalse(restFrame.isSpeakingActive)
    assertEquals(LipViseme.REST, restFrame.viseme)
    assertEquals(0f, restFrame.jawOpen, 0.001f)

    // Low-ZCR voiced vowel sine wave (~200 Hz, loud) drives open vowel articulation
    val vowelPcm = synthSinePcm(freqHz = 200.0, amplitude = 14000.0, samples = 480, sampleRateHz = 24000)
    val vowelFrame =
      LxrLipSyncEngine.onOutgoingPcmFrame(
        pcm = vowelPcm,
        sampleRateHz = 24000,
        recentTranscriptHint = "হ্যালো জান",
        nowMs = baseNow + 20L,
      )
    assertTrue(vowelFrame.isSpeakingActive)
    assertTrue(vowelFrame.jawOpen > 0.15f)
    assertEquals(LipViseme.OPEN_VOWEL, vowelFrame.viseme)

    // High-ZCR sibilant energy (~4500 Hz) drives NARROW consonant viseme
    val sibilantPcm = synthSinePcm(freqHz = 4500.0, amplitude = 9500.0, samples = 480, sampleRateHz = 24000)
    val sibilantFrame =
      LxrLipSyncEngine.onOutgoingPcmFrame(
        pcm = sibilantPcm,
        sampleRateHz = 24000,
        recentTranscriptHint = "স",
        nowMs = baseNow + 40L,
      )
    assertTrue(sibilantFrame.isSpeakingActive)
    assertEquals(LipViseme.CONSONANT_NARROW, sibilantFrame.viseme)

    // Stale frame watchdog (> 175ms without audio) drops straight back to REST
    val expired = LxrLipSyncEngine.resolveVisibleFrame(nowMs = baseNow + 300L)
    assertFalse(expired.isSpeakingActive)
    assertEquals(LipViseme.REST, expired.viseme)
    assertEquals(0f, expired.jawOpen, 0.001f)

    // Reset immediately clears articulation
    LxrLipSyncEngine.onOutgoingPcmFrame(vowelPcm, sampleRateHz = 24000, nowMs = baseNow + 320L)
    assertTrue(LxrLipSyncEngine.frame.value.isSpeakingActive)
    LxrLipSyncEngine.resetToRest(nowMs = baseNow + 330L)
    assertFalse(LxrLipSyncEngine.frame.value.isSpeakingActive)
    assertEquals(LipViseme.REST, LxrLipSyncEngine.frame.value.viseme)
    assertEquals(0f, LxrLipSyncEngine.frame.value.jawOpen, 0.001f)

    // State mapping covers IDLE, LISTENING, THINKING, SPEAKING cleanly
    assertEquals(
      AvatarConversationState.IDLE,
      LxrLipSyncEngine.resolveConversationState(false, false, false, null, false, false),
    )
    assertEquals(
      AvatarConversationState.LISTENING,
      LxrLipSyncEngine.resolveConversationState(true, false, false, null, false, false),
    )
    assertEquals(
      AvatarConversationState.THINKING,
      LxrLipSyncEngine.resolveConversationState(true, false, true, null, false, false),
    )
    assertEquals(
      AvatarConversationState.SPEAKING,
      LxrLipSyncEngine.resolveConversationState(true, false, false, null, true, false),
    )
  }

  @Test
  fun settingsThemePicker_showsFourThemesAndSelectsGirlfriendAvatar() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        SettingsPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_extra_themes_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_theme_option_0").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_theme_option_1").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_theme_option_2").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_theme_option_3").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("04 — AI Girlfriend ❤️").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_theme_option_3").performClick()
    composeTestRule.waitForIdle()

    assertEquals(HomeTheme.AI_GIRLFRIEND, Store.homeTheme(ctx))
    assertEquals(LxrPersonalityMode.GIRLFRIEND, Store.personalityMode(ctx))
    assertEquals(HomeTheme.AI_GIRLFRIEND.id, RiyaState.homeThemeIndex.value)
  }

  @Test
  fun homeScreen_girlfriendThemeRendersLiveAvatarAndConversationStatesCleanly() {
    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    val runningState = mutableStateOf(false)

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        val waiting by RiyaState.waitingForReply.collectAsState()
        val statusLabel =
          if (!runningState.value) "Ready"
          else if (waiting) "Thinking"
          else "Listening"
        RiyaHomeScreen(
          status = statusLabel,
          running = runningState.value,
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

    // Core controls and avatar state pill remain rendered & intact
    composeTestRule.onNodeWithTag("avatar_state_pill").assertIsDisplayed()
    composeTestRule.onNodeWithText("AI Girlfriend • Idle").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mic_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mic_mute_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cam_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_button").assertIsDisplayed()

    // Listening state (clean UI without floating waveform overlay)
    runningState.value = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("AI Girlfriend • Listening").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_waveform_visualizer").assertDoesNotExist()

    // Thinking state
    RiyaState.waitingForReply.value = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("AI Girlfriend • Thinking").assertIsDisplayed()

    // Speaking state with active PCM audio frame (clean UI without floating waveform or live caption box)
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = "আমি আছি তোমার পাশে, জান।"
    val vowelPcm = synthSinePcm(freqHz = 220.0, amplitude = 15000.0, samples = 480, sampleRateHz = 24000)
    LxrLipSyncEngine.onOutgoingPcmFrame(vowelPcm, sampleRateHz = 24000, recentTranscriptHint = "আ", nowMs = System.currentTimeMillis())
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("AI Girlfriend • Speaking").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_live_caption_pill").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gf_waveform_visualizer").assertDoesNotExist()

    // Audio silence / reset restores non-speaking listening state cleanly
    LxrLipSyncEngine.resetToRest()
    RiyaState.liveReplyCaption.value = ""
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("AI Girlfriend • Listening").assertIsDisplayed()
  }

  private fun synthSinePcm(freqHz: Double, amplitude: Double, samples: Int, sampleRateHz: Int): ByteArray {
    val buf = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (n in 0 until samples) {
      val s = (sin(2.0 * PI * freqHz * n / sampleRateHz) * amplitude).roundToInt().coerceIn(-32767, 32767)
      buf.putShort(s.toShort())
    }
    return buf.array()
  }
}
