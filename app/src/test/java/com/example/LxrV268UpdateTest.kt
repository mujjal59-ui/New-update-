package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import android.view.View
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
import com.example.service.AvatarConversationState
import com.example.service.LxrLipSyncEngine
import com.example.service.LxrVoiceModeSwitchGuard
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.LxrGirlfriendLiveAvatarView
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
  fun v268_newVideoAndLipsAssetsPresent_andLegacyGirlfriendAssetsDeleted() {
    assertEquals(86, BuildConfig.VERSION_CODE)
    assertEquals("2.68.0", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.68.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.68.0"))

    // New 60fps reference video (>1 MB) + frame-0 poster (720x1280) + cropped transparent lips (480x240)
    val videoBytes = ctx.resources.openRawResource(R.raw.ai_girlfriend_avatar).use { it.available() }
    assertTrue("New 60fps AI Girlfriend video must exist (>1 MB)", videoBytes > 1_000_000)

    val posterBmp = BitmapFactory.decodeResource(ctx.resources, R.drawable.ai_girlfriend_first_frame)
    assertNotNull(posterBmp)
    assertEquals(720, posterBmp.width)
    assertEquals(1280, posterBmp.height)
    posterBmp.recycle()

    val lipsBmp = BitmapFactory.decodeResource(ctx.resources, R.drawable.gf_live_lips)
    assertNotNull(lipsBmp)
    assertEquals(480, lipsBmp.width)
    assertEquals(240, lipsBmp.height)
    lipsBmp.recycle()

    // Verify all legacy AI Girlfriend static & backdrop drawables were cleanly deleted
    val legacyDrawables =
      listOf(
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
    legacyDrawables.forEach { name ->
      val id = ctx.resources.getIdentifier(name, "drawable", ctx.packageName)
      assertEquals("Legacy drawable $name must be deleted", 0, id)
    }
  }

  @Test
  fun mouthTracker_interpolatesAllAnglesCyclically_andFeathersHollowLipsCleanly() {
    val pose0 = LxrGirlfriendLiveAvatarView.interpolateMouthPose(0L)
    val pose2500 = LxrGirlfriendLiveAvatarView.interpolateMouthPose(2500L)
    val pose4000 = LxrGirlfriendLiveAvatarView.interpolateMouthPose(4000L)
    val pose6500 = LxrGirlfriendLiveAvatarView.interpolateMouthPose(6500L)
    val pose9750 = LxrGirlfriendLiveAvatarView.interpolateMouthPose(9750L)

    assertEquals(-5.0f, pose0.angleDeg, 0.05f)
    assertTrue("Head turn at 2500ms tracks +20° angle", pose2500.angleDeg >= 19.5f)
    assertTrue("Head turn at 2500ms shifts mouth left (nx < 0.47)", pose2500.nx < 0.47f)
    assertTrue("Head turn at 4000ms tilts -6°", pose4000.angleDeg <= -5.5f)
    assertTrue("Head turn at 6500ms tracks +19°", pose6500.angleDeg >= 18.5f)
    // Cyclic wrap 9750ms -> 0ms
    assertEquals(pose0.nx, pose9750.nx, 0.001f)
    assertEquals(pose0.ny, pose9750.ny, 0.001f)
    assertEquals(pose0.angleDeg, pose9750.angleDeg, 0.05f)

    // Seam curve follows pixel-calibrated mouth curve cleanly
    assertTrue(LxrGirlfriendLiveAvatarView.seamVAtU(0.50f) in 0.43f..0.47f)
    assertTrue(LxrGirlfriendLiveAvatarView.seamVAtU(0.90f) < LxrGirlfriendLiveAvatarView.seamVAtU(0.20f))

    // prepareFeatheredHollowLips punches clean center slit without distorting dimensions
    val rawLips = BitmapFactory.decodeResource(ctx.resources, R.drawable.gf_live_lips)
    assertNotNull(rawLips)
    val hollow = LxrGirlfriendLiveAvatarView.prepareFeatheredHollowLips(rawLips)
    assertEquals(rawLips.width, hollow.width)
    assertEquals(rawLips.height, hollow.height)
    val midX = hollow.width / 2
    val seamY = (hollow.height * LxrGirlfriendLiveAvatarView.seamVAtU(0.5f)).roundToInt()
    val slitAlpha = (hollow.getPixel(midX, seamY) ushr 24) and 0xFF
    assertTrue("Inner lip slit center alpha must be hollowed ($slitAlpha)", slitAlpha < 20)
    rawLips.recycle()
    hollow.recycle()

    // Measure, layout & draw LxrGirlfriendLiveAvatarView across silent & speaking states without error
    val avatarView = LxrGirlfriendLiveAvatarView(ctx)
    avatarView.videoPositionProvider = { 2500 }
    val wSpec = View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
    val hSpec = View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY)
    avatarView.measure(wSpec, hSpec)
    avatarView.layout(0, 0, 720, 1280)

    val outBmp = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBmp)

    // Silent IDLE draw (should stay completely transparent)
    avatarView.updateState(LxrLipSyncEngine.resolveVisibleFrame(), AvatarConversationState.IDLE)
    avatarView.draw(canvas)

    // Speaking draw at head tilt t=2500ms
    val pcm = ByteBuffer.allocate(960).order(ByteOrder.LITTLE_ENDIAN).apply {
      for (n in 0 until 480) {
        val sample = (sin(2.0 * PI * 210.0 * n / 24000.0) * 14500.0).roundToInt().toShort()
        putShort(sample)
      }
    }.array()
    val speakingFrame =
      LxrLipSyncEngine.onOutgoingPcmFrame(
        pcm = pcm,
        sampleRateHz = 24000,
        recentTranscriptHint = "ভালো আছি জান",
        nowMs = System.currentTimeMillis(),
      )
    avatarView.updateState(speakingFrame, AvatarConversationState.SPEAKING)
    avatarView.draw(canvas)
    avatarView.release()
    outBmp.recycle()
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
    composeTestRule.onNodeWithTag("gf_live_rig_avatar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("avatar_state_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_waveform_visualizer").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gf_live_caption_pill").assertDoesNotExist()
  }

  @Test
  fun twelvePersonalities_fiveWifeSubModes_singleIntroAndNoAutoSwitchGuard() {
    assertEquals(12, LxrPersonalityMode.entries.size)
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
    assertEquals(12, directives.distinct().size)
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
    assertTrue(cap.titleEn.contains("12 Personality Modes"))
    assertTrue(cap.titleEn.contains("5 Wife Sub-Personalities"))
    assertTrue(abs(cap.titleBn.length) > 20)

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version 2.68.0 (build 86)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Moods & 4 Live Themes").performScrollTo().assertIsDisplayed()
  }
}
