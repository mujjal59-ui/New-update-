package com.example

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Looper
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
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AvatarConversationState
import com.example.service.LipViseme
import com.example.service.LxrFloatingOverlayManager
import com.example.service.LxrGirlfriendVideoSyncController
import com.example.service.LxrLipSyncEngine
import com.example.service.LxrLipSyncFrame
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV265UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    LxrFloatingOverlayManager.hide(ctx)
    shadowOf(Looper.getMainLooper()).idle()
    LxrLipSyncEngine.resetToRest()
    RiyaState.jarvisModeActive.value = false
    RiyaState.running.value = false
    RiyaState.waitingForReply.value = false
    RiyaState.liveReplyCaption.value = ""
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
  }

  @After
  fun tearDown() {
    LxrFloatingOverlayManager.hide(ctx)
    shadowOf(Looper.getMainLooper()).idle()
    LxrLipSyncEngine.resetToRest()
    Store.clear(ctx)
  }

  @Test
  fun version265_assetsBundledWithAlphaTransparency_andOldGlobeRemoved() {
    assertTrue(BuildConfig.VERSION_CODE >= 83)
    assertTrue(BuildConfig.VERSION_NAME.startsWith("2.6"))
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.65.0"))

    // 1. Old rotating globe asset MUST be removed completely
    val oldGlobeId = ctx.resources.getIdentifier("lxr_globe_avatar", "drawable", ctx.packageName)
    assertEquals("Legacy lxr_globe_avatar drawable must be completely removed", 0, oldGlobeId)

    // 2. Uploaded AI Girlfriend reference video resource MUST exist and be non-empty
    val rawVideoBytes = ctx.resources.openRawResource(R.raw.ai_girlfriend_avatar).use { it.available() }
    assertTrue("AI Girlfriend video resource must exist", rawVideoBytes > 1024)

    // 3. New Floating Live Avatar PNG preserves original 1:1 proportions & 100% transparent alpha corners
    val orbOpts = BitmapFactory.Options().apply {
      inSampleSize = 4
      inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
    }
    val orbBmp = BitmapFactory.decodeResource(ctx.resources, R.drawable.lxr_floating_avatar_orb, orbOpts)
    assertNotNull("lxr_floating_avatar_orb bitmap must decode", orbBmp)
    assertEquals("New Orb PNG must stay exact 1:1 square proportion", orbBmp!!.width, orbBmp.height)

    val orbRealImg = ctx.resources.openRawResource(R.drawable.lxr_floating_avatar_orb).use { javax.imageio.ImageIO.read(it) }
    assertNotNull("Real PNG resource must decode via ImageIO", orbRealImg)
    assertEquals(1280, orbRealImg.width)
    assertEquals(1280, orbRealImg.height)
    assertTrue("New Orb PNG must preserve alpha channel", orbRealImg.colorModel.hasAlpha())
    assertEquals("Outer corner must remain 100% transparent", 0, (orbRealImg.getRGB(0, 0) ushr 24) and 0xFF)
    assertTrue("Center face portrait must be opaque", ((orbRealImg.getRGB(640, 640) ushr 24) and 0xFF) > 240)

    val standRealImg =
      ctx.resources.openRawResource(R.drawable.lxr_avatar_standing_transparent).use { javax.imageio.ImageIO.read(it) }
    assertNotNull("lxr_avatar_standing_transparent bitmap must decode", standRealImg)
    assertTrue(standRealImg.colorModel.hasAlpha())
    assertEquals(0, (standRealImg.getRGB(0, 0) ushr 24) and 0xFF)
  }

  @Test
  fun videoSyncController_drivesAudioCoupledSpeakingAndInstantInterruptionReset() {
    val activeSpeechFrame =
      LxrLipSyncFrame(
        isSpeakingActive = true,
        jawOpen = 0.72f,
        rmsNormalized = 0.85f,
        viseme = LipViseme.OPEN_VOWEL,
        updatedAtMs = 5000L,
      )

    // IDLE stays inside calm closed-mouth smile window at gentle breathing pace
    val idlePlan =
      LxrGirlfriendVideoSyncController.computePlan(
        previousState = AvatarConversationState.IDLE,
        currentState = AvatarConversationState.IDLE,
        currentPositionMs = 10_050,
        lipFrame = LxrLipSyncFrame.REST,
      )
    assertEquals(LxrGirlfriendVideoSyncController.CALM_SMILE_START_MS, idlePlan.windowStartMs)
    assertEquals(0.42f, idlePlan.playbackSpeed, 0.01f)
    assertFalse(idlePlan.stateChangedToIdleOrListening)

    // LISTENING scales gently with user mic level inside calm smile window
    val listenPlan =
      LxrGirlfriendVideoSyncController.computePlan(
        previousState = AvatarConversationState.LISTENING,
        currentState = AvatarConversationState.LISTENING,
        currentPositionMs = 9900,
        lipFrame = LxrLipSyncFrame(userMicLevel = 0.8f),
      )
    assertTrue(listenPlan.playbackSpeed in 0.70f..0.85f)

    // Transitioning from IDLE -> SPEAKING seeks into speaking segment and couples rate to speech energy
    val speakPlan =
      LxrGirlfriendVideoSyncController.computePlan(
        previousState = AvatarConversationState.IDLE,
        currentState = AvatarConversationState.SPEAKING,
        currentPositionMs = 10_000,
        lipFrame = activeSpeechFrame,
      )
    assertEquals(LxrGirlfriendVideoSyncController.SPEAK_WINDOW_START_MS, speakPlan.seekTargetMs)
    assertTrue(speakPlan.playbackSpeed >= 1.15f)

    // Real-time user interruption (SPEAKING -> LISTENING): snaps video immediately to calm listening window & resets jaw
    val interruptPlan =
      LxrGirlfriendVideoSyncController.computePlan(
        previousState = AvatarConversationState.SPEAKING,
        currentState = AvatarConversationState.LISTENING,
        currentPositionMs = 3400,
        lipFrame = LxrLipSyncFrame.REST,
      )
    assertTrue(interruptPlan.stateChangedToIdleOrListening)
    assertEquals(LxrGirlfriendVideoSyncController.CALM_SMILE_START_MS, interruptPlan.seekTargetMs)
  }

  @Test
  fun floatingAvatarOverlay_appearsOnBackground_staysVisible_andCleansUpOnReturnToForeground() {
    Store.setFloatingOrbEnabled(ctx, true)
    ShadowSettings.setCanDrawOverlays(true)
    RiyaState.running.value = true

    // Leaving L.X.R to background spawns pinned floating transparent avatar immediately
    assertTrue(LxrFloatingOverlayManager.showForBackground(ctx))
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue(LxrFloatingOverlayManager.isShowing)
    assertTrue(LxrFloatingOverlayManager.isPinnedForBackground)
    assertEquals(1, LxrFloatingOverlayManager.activeAttachedViewCount())

    // Stays visible across idle duration while user interacts with other apps
    shadowOf(Looper.getMainLooper()).runToEndOfTasks()
    assertTrue("Background floating avatar must remain visible over other apps", LxrFloatingOverlayManager.isShowing)
    assertEquals(1, LxrFloatingOverlayManager.activeAttachedViewCount())

    // Speaking PCM audio drives real-time lip-sync while floating, and resetToRest interrupts cleanly
    val pcm = synthSinePcm(220.0, 14000.0, 480, 24000)
    val speaking = LxrLipSyncEngine.onOutgoingPcmFrame(pcm, sampleRateHz = 24000, recentTranscriptHint = "আ", nowMs = 9000L)
    assertTrue(speaking.isSpeakingActive && speaking.jawOpen > 0.15f)
    LxrLipSyncEngine.resetToRest(nowMs = 9050L)
    assertEquals(LipViseme.REST, LxrLipSyncEngine.frame.value.viseme)

    // Returning to MainActivity hides background overlay cleanly
    LxrFloatingOverlayManager.onAppReturnedToForeground(ctx)
    shadowOf(Looper.getMainLooper()).idle()
    assertFalse(LxrFloatingOverlayManager.isPinnedForBackground)
    assertFalse(LxrFloatingOverlayManager.isShowing)
    assertEquals(0, LxrFloatingOverlayManager.activeAttachedViewCount())
  }

  @Test
  fun uiSurfaces_renderVideoAvatarTagAndUpdatedFloatingAvatarSettings() {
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
    composeTestRule.onNodeWithTag("mic_button").assertIsDisplayed()
  }

  @Test
  fun settingsPage_displaysTransparentFloatingLiveAvatarCard() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        SettingsPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lxr_wake_orb_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("LxR ফ্লোটিং লাইভ অ্যাভাটার (স্বচ্ছ PNG)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_orb_toggle").performScrollTo().assertIsDisplayed()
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
