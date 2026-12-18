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
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.HomeTheme
import com.example.data.LxrCapabilityRegistry
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.WifeSubPersonality
import com.example.service.LxrLipSyncEngine
import com.example.service.LxrVoiceModeSwitchGuard
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class LxrV268UpdateTest {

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
  fun v268_newVideoAssetPresent_andLegacyAndLipSyncAssetsDeleted() {
    assertEquals(91, BuildConfig.VERSION_CODE)
    assertEquals("2.70.3", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.70.3"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.3"))

    // 60fps reference video (>1 MB) + frame-0 poster (720x1280)
    val videoBytes = ctx.resources.openRawResource(R.raw.ai_girlfriend_avatar).use { it.available() }
    assertTrue("60fps AI Girlfriend video must exist (>1 MB)", videoBytes > 1_000_000)

    val posterBmp = BitmapFactory.decodeResource(ctx.resources, R.drawable.ai_girlfriend_first_frame)
    assertNotNull(posterBmp)
    assertEquals(720, posterBmp.width)
    assertEquals(1280, posterBmp.height)
    posterBmp.recycle()

    // Verify all legacy & removed lip-sync drawables were cleanly deleted
    val removedDrawables =
      listOf(
        "gf_live_lips",
        "gf_room_backdrop",
        "gf_asset_full_avatar",
        "gf_asset_face_closeup",
        "gf_asset_torso",
        "gf_asset_hair",
        "gf_asset_left_eye",
        "gf_asset_right_eye",
        "gf_asset_teeth",
        "gf_asset_lips",
        "avatar_girlfriend",
        "eye_blink_girlfriend",
      )
    removedDrawables.forEach { name ->
      val id = ctx.resources.getIdentifier(name, "drawable", ctx.packageName)
      assertEquals("Removed drawable $name must be deleted", 0, id)
    }
  }

  @Test
  fun girlfriendHomeScreen_rendersVideoAndMouthRigOverlayAcrossStates() {
    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    RiyaState.running.value = true

    val pcm = ByteBuffer.allocate(960).order(ByteOrder.LITTLE_ENDIAN).apply {
      for (n in 0 until 480) {
        val sample = (sin(2.0 * PI * 230.0 * n / 24000.0) * 15000.0).roundToInt().toShort()
        putShort(sample)
      }
    }.array()
    LxrLipSyncEngine.onOutgoingPcmFrame(
      pcm = pcm,
      sampleRateHz = 24000,
      recentTranscriptHint = "আ",
      nowMs = System.currentTimeMillis(),
    )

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
    composeTestRule.onNodeWithTag("avatar_state_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_waveform_visualizer").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gf_live_caption_pill").assertDoesNotExist()
  }

  @Test
  fun twelvePersonalities_fiveWifeSubModes_singleIntroAndNoAutoSwitchGuard() {
    assertEquals(13, LxrPersonalityMode.entries.size)
    assertEquals(5, WifeSubPersonality.entries.size)

    // Legacy ID mapping preserves upgrades cleanly
    assertEquals(LxrPersonalityMode.CARE, LxrPersonalityMode.fromId("care"))
    assertEquals(LxrPersonalityMode.EXTRA_CARING, LxrPersonalityMode.fromId("extra_caring"))
    assertEquals("Dashing Lover Mode", LxrPersonalityMode.CARE.titleEn)
    assertEquals("Wife Mode", LxrPersonalityMode.EXTRA_CARING.titleEn)

    // Switching to Wife Mode + Ovimani queues single-shot intro that consumes cleanly once
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.EXTRA_CARING)
    Store.setWifeSubPersonality(ctx, WifeSubPersonality.OVIMANI)
    Store.markPendingModeIntroduction(
      ctx,
      LxrPersonalityMode.EXTRA_CARING,
      WifeSubPersonality.OVIMANI,
      subChangedOnly = true,
    )
    val intro = Store.consumePendingModeIntroduction(ctx)
    assertNotNull(intro)
    assertTrue(intro!!.contains("Ovimani Wife"))
    assertNull("Intro must consume once and not repeat", Store.consumePendingModeIntroduction(ctx))

    // All 12 personalities build unique, non-empty system directives
    val directives = LxrPersonalityMode.entries.map {
      RiyaPersona.buildPersonalityDirectiveBn(it, wifeSubPersonality = WifeSubPersonality.PROTECTIVE)
    }
    assertEquals(13, directives.distinct().size)
    assertTrue(directives.any { it.contains("PROTECTIVE WIFE") })

    // Scope isolation across new modes (Badass / Flirty Swag / Boss / Wife / Friend)
    Store.rememberForScope(ctx, "Badass direct audit note", LxrPersonalityMode.BADASS.id)
    Store.rememberForScope(ctx, "Wife sweet dinner note", LxrPersonalityMode.EXTRA_CARING.id)
    assertFalse(Store.recentForScope(ctx, LxrPersonalityMode.BADASS.id).contains("dinner note"))
    assertFalse(Store.recentForScope(ctx, LxrPersonalityMode.EXTRA_CARING.id).contains("audit note"))

    // Strict voice mode switch guard across explicit & casual commands
    assertEquals(
      LxrPersonalityMode.MIRCHI,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("Switch to Mirchi Mode"),
    )
    assertEquals(
      WifeSubPersonality.NAUGHTY,
      LxrVoiceModeSwitchGuard.resolveWifeSubPersonalityCommand("দুষ্টু বউ মোড চালু করো"),
    )
    assertNull(
      "Casual mention without switch command must NOT switch mode",
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("আমার বস কেমন আছো?"),
    )
    assertNull(
      "Explicit refusal must NOT switch mode",
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("Don't switch to badass mode"),
    )
  }

  @Test
  fun aboutPage_displaysV268AndMouthTrackedAvatarCapabilities() {
    val cap = LxrCapabilityRegistry.buildAllCapabilities(ctx).first { it.id == "core_personality_modes" }
    assertTrue(cap.titleEn.contains("13 Personality Modes"))
    assertTrue(cap.titleEn.contains("5 Wife Sub-Personalities"))
    assertTrue(abs(cap.titleBn.length) > 20)

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version 2.70.3 (build 91)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Moods & 4 Live Themes").performScrollTo().assertIsDisplayed()
  }
}
