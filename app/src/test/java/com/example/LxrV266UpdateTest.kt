package com.example

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.HomeTheme
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.LxrLipSyncEngine
import com.example.service.LxrVoiceModeSwitchGuard
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV266UpdateTest {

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
    RiyaState.running.value = false
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = ""
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
  }

  @After
  fun tearDown() {
    LxrLipSyncEngine.resetToRest()
    Store.clear(ctx)
  }

  @Test
  fun version266_metadataAnd11SecondGirlfriendVideoAssetAreReady() {
    assertTrue(BuildConfig.VERSION_CODE >= 84)
    assertTrue(BuildConfig.VERSION_NAME.startsWith("2.6"))
    assertTrue(RiyaPersona.TEXT.contains("v2.66.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.66.0"))
    val videoBytes = ctx.resources.openRawResource(R.raw.ai_girlfriend_avatar).use { it.available() }
    assertTrue("Uploaded 11-second video asset must exist", videoBytes > 100_000)
    assertEquals(0, ctx.resources.getIdentifier("lxr_globe_avatar", "drawable", ctx.packageName))
  }

  @Test
  fun voiceModeSwitchGuard_neverAutoSwitchesWithoutExplicitUserCommand() {
    // Casual mentions, refusals, or questions MUST NEVER trigger mode switching
    assertNull(LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("আমার গার্লফ্রেন্ড অনেক রাগী"))
    assertNull(LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("AI Girlfriend UI-তে শুধু ভিডিওটা সেট করে দাও"))
    assertNull(LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("যতক্ষণ না ইউজার মোড সুইচ করতে বলবে অটোমেটিক সুইচ করবে না"))
    assertNull(LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("তুমি অনেক কেয়ার করো আমাকে"))
    assertNull(LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("বস কেমন আছো আজকে?"))
    assertNull(LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("কোন মোড এখন চালু আছে?"))
    assertNull(LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("don't switch to boss mode"))

    // Tool switch guard blocks unprompted LLM switch attempts and synthetic check-ins
    assertFalse(
      LxrVoiceModeSwitchGuard.shouldAllowToolModeSwitch(
        targetMode = LxrPersonalityMode.CARE,
        currentTurnUtterance = "কেমন আছো জান, আজকের কাজ কেমন হলো?",
        lastBossUtterance = "আমার মন ভালো নেই",
        lastBossUtteranceAgeMs = 1_500L,
        wasSyntheticPrompt = false,
      )
    )
    assertFalse(
      LxrVoiceModeSwitchGuard.shouldAllowToolModeSwitch(
        targetMode = LxrPersonalityMode.BOSS,
        currentTurnUtterance = "switch to boss mode",
        lastBossUtterance = "switch to boss mode",
        lastBossUtteranceAgeMs = 500L,
        wasSyntheticPrompt = true,
      )
    )

    // Explicit switch commands DO resolve cleanly to the requested mode
    assertEquals(
      LxrPersonalityMode.GIRLFRIEND,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("গার্লফ্রেন্ড মোড চালু করো"),
    )
    assertEquals(
      LxrPersonalityMode.BOSS,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("Please switch to boss mode"),
    )
    assertEquals(
      LxrPersonalityMode.EXTRA_CARING,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("extra caring mode on কর"),
    )
    assertEquals(
      LxrPersonalityMode.CARE,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("কেয়ার মোডে নিয়ে যাও"),
    )
    assertEquals(
      LxrPersonalityMode.FRIEND,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("change to friend mode"),
    )
    assertTrue(
      LxrVoiceModeSwitchGuard.shouldAllowToolModeSwitch(
        targetMode = LxrPersonalityMode.BOSS,
        currentTurnUtterance = "বস মোডে যাও",
        lastBossUtterance = "",
        lastBossUtteranceAgeMs = 1_000L,
        wasSyntheticPrompt = false,
      )
    )
  }

  @Test
  fun aiGirlfriendUi_sets11sVideoCleanlyWithControlsIntact() {
    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaHomeScreen(
          status = "Ready",
          running = false,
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
    composeTestRule.onNodeWithTag("avatar_state_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mic_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cam_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_button").assertIsDisplayed()
  }
}
