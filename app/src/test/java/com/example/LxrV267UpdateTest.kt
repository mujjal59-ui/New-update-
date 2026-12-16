package com.example

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.data.HomeTheme
import com.example.data.LxrCapabilityRegistry
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.LxrCognitiveBrain
import com.example.service.LxrLipSyncEngine
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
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
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV267UpdateTest {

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
  fun version267_metadataAndFirstVideoFramePosterExistCleanly() {
    assertEquals(86, BuildConfig.VERSION_CODE)
    assertEquals("2.68.0", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.68.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.68.0"))

    // 60fps ~11s video resource & matching frame-0 poster drawable both exist cleanly
    val videoBytes = ctx.resources.openRawResource(R.raw.ai_girlfriend_avatar).use { it.available() }
    assertTrue("60fps video asset must exist", videoBytes > 500_000)
    val posterResId = ctx.resources.getIdentifier("ai_girlfriend_first_frame", "drawable", ctx.packageName)
    assertTrue("First video frame poster drawable must exist", posterResId != 0)
    val bmp = BitmapFactory.decodeResource(ctx.resources, posterResId)
    assertNotNull(bmp)
    assertEquals(720, bmp.width)
    assertEquals(1280, bmp.height)
    bmp.recycle()
  }

  @Test
  fun aiGirlfriendUi_removesFloatingWaveformAndCaptionOverlaysCompletely() {
    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    RiyaState.running.value = true
    RiyaState.liveReplyCaption.value = "ঠিক আছে জান। তাহলে বসে গল্প করি?"
    val pcm = ByteBuffer.allocate(480 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
      for (n in 0 until 480) {
        val sample = (sin(2.0 * PI * 220.0 * n / 24000.0) * 14000.0).roundToInt().toShort()
        putShort(sample)
      }
    }.array()
    LxrLipSyncEngine.onOutgoingPcmFrame(pcm, sampleRateHz = 24000, recentTranscriptHint = "জান", nowMs = System.currentTimeMillis())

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

    // Video & essential controls exist; floating waveform & caption overlays are gone
    composeTestRule.onNodeWithTag("gf_live_video_avatar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("avatar_state_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mic_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mic_mute_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cam_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_waveform_visualizer").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gf_live_caption_pill").assertDoesNotExist()
  }

  @Test
  fun friendModeUpgrade_enforcesBondhuAddressingPlayfulSulkingAndPreservesFiveModes() {
    // Upgraded to 12 independent personality modes preserving Friend Mode & AI Girlfriend
    assertEquals(12, LxrPersonalityMode.entries.size)
    assertEquals("Friend mode", LxrPersonalityMode.FRIEND.titleEn)

    // Even if someone tries setting another nickname, Friend mode enforces "বন্ধু"
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.FRIEND)
    assertEquals("বন্ধু", Store.personalityUserNickname(ctx, LxrPersonalityMode.FRIEND))
    val formattedGreeting = Store.buildFormattedGreeting(ctx, LxrPersonalityMode.FRIEND)
    assertTrue(formattedGreeting.contains("বন্ধু"))
    assertFalse(formattedGreeting.contains("বস"))
    assertFalse(formattedGreeting.contains("জান"))

    // Cognitive Brain first-ever opening & noise clarification use "বন্ধু"
    Store.setCompletedFirstEverVoiceGreeting(ctx, false)
    val opening = LxrCognitiveBrain.classifyActivationAndOpening(ctx)
    assertTrue(opening.shouldSpeakOpeningGreeting)
    assertTrue(opening.greetingTextBn.contains("বন্ধু"))
    assertFalse(opening.greetingTextBn.contains("বস"))

    val noisyResult = LxrCognitiveBrain.analyzeRequest(ctx, "...")
    assertTrue(noisyResult.needsClarification)
    assertTrue(noisyResult.clarificationQuestionBn.orEmpty().startsWith("বন্ধু"))

    // Persona directive enforces "বন্ধু", playful anger/sulking (অভিমান), humor & empathy
    val friendDirective = RiyaPersona.buildPersonalityDirectiveBn(
      mode = LxrPersonalityMode.FRIEND,
      ownerDisplayName = "বস",
      aiSpokenName = "LxR",
    )
    assertTrue(friendDirective.contains("FRIEND MODE"))
    assertTrue(friendDirective.contains("বন্ধু"))
    assertTrue(friendDirective.contains("অভিমান"))
    assertTrue(friendDirective.contains("আরে বন্ধু! কী খবর"))
    assertTrue(friendDirective.contains("কখনোই \"বস\", \"জান\", \"প্রিয়\""))

    // Repository prompt builder routes Friend Mode cleanly
    val prompt = RiyaAiRepository().buildChatPromptText(
      userPrompt = "তুমি তো খুব পচা 😂",
      screenSummary = "",
      accessibilityActive = true,
      memoryContext = "",
      sharedInboxContext = "",
      jarvisActive = false,
      jarvisSystemPrompt = "",
      personalityDirective = friendDirective,
      activeModeLabel = "Friend mode",
      isGirlfriendMode = false,
      isFriendMode = true,
      ownerNickname = "বন্ধু",
    )
    assertTrue(prompt.contains("বন্ধুর কথা/নির্দেশ:"))
    assertFalse(prompt.contains("বসের নির্দেশ:"))
    assertTrue(prompt.contains("Friend Mode (Best Friend) প্রোটোকল"))

    // Registry & speakable summary mention upgraded 'বন্ধু' Best Friend mode cleanly
    val cap = LxrCapabilityRegistry.buildAllCapabilities(ctx).firstOrNull { it.id == "core_personality_modes" }
    assertNotNull(cap)
    assertTrue(cap!!.titleBn.contains("বন্ধু"))
    assertTrue(RiyaPersona.SPEAKABLE_CAPABILITIES_SUMMARY_BN.contains("বন্ধু"))
  }

  @Test
  fun aboutPage_displaysVersion267AndBackButtonWorksCleanly() {
    val backCalled = AtomicBoolean(false)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = { backCalled.set(true) }, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("about_page_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_version_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("Version 2.68.0 (build 86)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_back_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(backCalled.get())
  }
}
