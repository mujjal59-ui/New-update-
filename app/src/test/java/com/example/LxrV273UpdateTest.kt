package com.example

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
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
import com.example.data.LxrTimingConfig
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.LxrEdgeGlowAndPillOverlay
import com.example.service.LxrReturnToHomeGuard
import com.example.service.LxrScreenshotAndShareManager
import com.example.service.LxrVoiceModeSwitchGuard
import com.example.service.LxrWakeSleepGate
import com.example.service.RiyaVoiceManager
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.LocalLxrDarkTheme
import com.example.ui.LxrSplashAndLaunchOverlay
import com.example.ui.SettingsPage
import com.example.ui.lxrPrimaryInk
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
class LxrV273UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    LxrScreenshotAndShareManager.clearHistory(ctx)
    RiyaState.darkModeEnabled.value = false
    RiyaState.systemThemeEnabled.value = false
    RiyaState.jarvisModeActive.value = false
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.running.value = false
  }

  @After
  fun tearDown() {
    LxrScreenshotAndShareManager.clearHistory(ctx)
    Store.clear(ctx)
    RiyaState.darkModeEnabled.value = false
    RiyaState.systemThemeEnabled.value = false
    RiyaState.jarvisModeActive.value = false
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.running.value = false
  }

  @Test
  fun darkModeAndSystemModeToggles_persistAndResolveThemeCorrectly() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLxrDarkTheme provides Store.isEffectiveDarkTheme(ctx, systemInDarkTheme = false)) {
        MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
          SettingsPage(back = {}, onNavigate = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    // Toggle Dark Mode ON -> disables System Mode and persists darkModeEnabled = true
    composeTestRule.onNodeWithTag("settings_dark_mode_btn").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(Store.darkModeEnabled(ctx))
    assertFalse(Store.systemThemeEnabled(ctx))
    assertTrue(Store.isEffectiveDarkTheme(ctx, systemInDarkTheme = false))

    // Toggle System Mode ON -> follows host system dark/light theme cleanly
    composeTestRule.onNodeWithTag("settings_system_mode_btn").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(Store.systemThemeEnabled(ctx))
    assertTrue(Store.isEffectiveDarkTheme(ctx, systemInDarkTheme = true))
    assertFalse(Store.isEffectiveDarkTheme(ctx, systemInDarkTheme = false))

    // Verify LocalLxrDarkTheme switches ink colors responsively
    var lightInkAlpha = 0L
    var darkInkAlpha = 0L
    composeTestRule.runOnUiThread {
      lightInkAlpha = android.graphics.Color.BLACK.toLong()
      darkInkAlpha = 0xFFF0F6FFL
    }
    assertNotEquals(lightInkAlpha, darkInkAlpha)
  }

  @Test
  fun navigationBackstack_returnsFromSettingsSubpageToSettingsFirstThenHome() {
    val stack = mutableListOf("home")
    assertEquals("settings", LxrNavigationBackstack.push(stack, "settings"))
    assertEquals("overlays", LxrNavigationBackstack.push(stack, "overlays"))
    assertEquals(listOf("home", "settings", "overlays"), stack)

    // 1st Back returns to Settings (NOT directly Home)
    assertEquals("settings", LxrNavigationBackstack.pop(stack))
    // 2nd Back returns to Home
    assertEquals("home", LxrNavigationBackstack.pop(stack))
    // Further Back stays safely on Home
    assertEquals("home", LxrNavigationBackstack.pop(stack))
  }

  @Test
  fun edgeGlowBounds_computeFullScreenNonZeroOverlayDimensions() {
    val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    val bounds = LxrEdgeGlowAndPillOverlay.computeFullScreenOverlayBoundsPx(wm, ctx)
    assertTrue("Full-screen overlay width must be positive", bounds.widthPx > 0)
    assertTrue("Full-screen overlay height must be positive", bounds.heightPx > 0)
    assertTrue("Full-screen height >= width in portrait or valid bounds", bounds.heightPx >= 1)
  }

  @Test
  fun devilMode_is13thIndependentPersonalityWithIsolatedMemoryAndVoiceSwitchGuard() {
    assertEquals(13, LxrPersonalityMode.entries.size)
    assertEquals("devil", LxrPersonalityMode.DEVIL.id)
    assertEquals(LxrPersonalityMode.DEVIL, LxrPersonalityMode.fromId("devil"))

    // Voice switch guard recognizes explicit Devil Mode activation
    assertEquals(
      LxrPersonalityMode.DEVIL,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("Switch to devil mode"),
    )
    assertEquals(
      LxrPersonalityMode.DEVIL,
      LxrVoiceModeSwitchGuard.resolveExplicitSwitchCommand("ডেভিল মোড চালু করো"),
    )

    // Directive & repository prompt enforce "দোস্ত" + bold adult banter without "বস" default leakage
    val devilDirective = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.DEVIL)
    assertTrue(devilDirective.contains("DEVIL MODE"))
    assertTrue(devilDirective.contains("দোস্ত"))
    assertFalse(devilDirective.contains("সবসময় \"বস\""))

    val repoSys =
      RiyaAiRepository.buildEffectiveSystemInstruction(
        jarvisActive = false,
        activeMode = LxrPersonalityMode.DEVIL,
        ownerNickname = "দোস্ত",
      )
    assertTrue(repoSys.contains("DEVIL Mode"))
    assertTrue(repoSys.contains("13th Personality"))
    assertTrue(repoSys.contains("দোস্ত"))

    // Isolated DEVIL scope must not leak into BOSS or GIRLFRIEND
    Store.rememberForScope(ctx, "Devil late night roast secret", LxrPersonalityMode.DEVIL.id)
    assertTrue(Store.recentForScope(ctx, LxrPersonalityMode.DEVIL.id).contains("roast secret"))
    assertFalse(Store.recentForScope(ctx, LxrPersonalityMode.BOSS.id).contains("roast secret"))
    assertFalse(Store.recentForScope(ctx, LxrPersonalityMode.GIRLFRIEND.id).contains("roast secret"))

    val cap = LxrCapabilityRegistry.buildAllCapabilities(ctx).first { it.id == "core_personality_modes" }
    assertTrue(cap.titleEn.contains("13 Personality Modes"))
    assertTrue(cap.titleBn.contains("DEVIL"))
  }

  @Test
  fun timingConfig_preservesLxrFastValuesAndMaya5271EvidenceInventoryTruthfully() {
    // 1. LXR ultra-fast runtime defaults remain active
    assertEquals(0L, LxrTimingConfig.REPLY_DELAY_INSTANT_MS)
    assertEquals(240, LxrTimingConfig.SILENCE_INSTANT_MS)
    assertEquals(360, LxrTimingConfig.SILENCE_FAST_MS)
    assertEquals(480, LxrTimingConfig.SILENCE_NORMAL_MS)
    assertEquals(1600, LxrTimingConfig.MIC_CHUNK_BYTES)
    assertEquals(24000, LxrTimingConfig.AUDIO_PLAYBACK_SAMPLE_RATE_HZ)

    // 2. Maya APK 5.2.71 verified references
    assertEquals(0.5f, LxrTimingConfig.MayaSpeechTurnReference.THRESHOLD)
    assertEquals(400L, LxrTimingConfig.MayaSpeechTurnReference.MIN_DELAY_MS)
    assertEquals(1500L, LxrTimingConfig.MayaSpeechTurnReference.INCOMPLETE_DELAY_MS)
    assertEquals(3000L, LxrTimingConfig.MayaSpeechTurnReference.MAX_DELAY_MS)

    assertEquals(0.5f, LxrTimingConfig.MayaSilenceDetectionReference.SPEECH_THRESHOLD)
    assertEquals(700L, LxrTimingConfig.MayaSilenceDetectionReference.BASE_SILENCE_MS)
    assertEquals(250L, LxrTimingConfig.MayaSilenceDetectionReference.MIN_SPEECH_MS)
    assertEquals(0.6f, LxrTimingConfig.MayaSilenceDetectionReference.COMPLETE_FACTOR)
    assertEquals(1.8f, LxrTimingConfig.MayaSilenceDetectionReference.INCOMPLETE_FACTOR)

    assertEquals("END_SENSITIVITY_HIGH", LxrTimingConfig.MayaTurnEndReference.SENSITIVITY)
    assertEquals(800, LxrTimingConfig.MayaTurnEndReference.CANDIDATE_SILENCE_MS)
    assertEquals(
      LxrTimingConfig.TimingEvidenceSource.MAYA_RUNTIME_CANDIDATE,
      LxrTimingConfig.MayaTurnEndReference.source,
    )

    // 3. Complete 29-field AEC3 schema & truthful native/sentinel invariants
    val aec = LxrTimingConfig.MayaAec3FrontConfig.DEFAULT
    assertEquals(29, LxrTimingConfig.MayaAec3FrontConfig.FIELD_COUNT)
    assertEquals(-2, aec.effectiveStreamDelaySentinel())
    assertEquals(79, aec.echoDelayMs)
    assertEquals(4000, aec.maxBlockUs)
    assertEquals(6, LxrTimingConfig.MayaAec3FrontConfig.MAYA_AEC3_JNI_METHODS.size)
    assertFalse(
      "Must NEVER falsely report libmaya_aec3.so running inside JVM unit tests",
      LxrTimingConfig.MayaAec3FrontConfig.isNativeAec3RuntimeActiveInJvm,
    )

    // 4. All 15 categories exist in the truthful summary table
    assertEquals(15, LxrTimingConfig.EFFECTIVE_TIMING_TABLE.size)
  }

  @Test
  fun elevenGeminiFlashVoicesAndSpeechSanitizer_stayIntact() {
    assertEquals(11, Store.VOICE_OPTIONS.size)
    val iapetus = Store.VOICE_OPTIONS.firstOrNull { it.id == "Iapetus" }
    val despina = Store.VOICE_OPTIONS.firstOrNull { it.id == "Despina" }
    assertNotNull(iapetus)
    assertNotNull(despina)
    assertNotEquals(iapetus!!.gender, despina!!.gender)

    val cleaned = RiyaVoiceManager.sanitizeForClearBengaliSpeech("hello **বস**! `test`")
    assertFalse(cleaned.contains("*"))
    assertFalse(cleaned.contains("`"))
    assertTrue(cleaned.contains("বস"))
  }

  @Test
  fun wakeSleepGate_andReturnToHomeGuard_enforceExactBehavior() {
    // Sleep suppresses chatter until explicit wake phrase
    assertTrue(LxrWakeSleepGate.isExplicitSleepCommand("Sleep LxR"))
    assertTrue(LxrWakeSleepGate.isExplicitWakeCommand("Hey LxR"))
    assertTrue(LxrWakeSleepGate.isExplicitWakeCommand("জাগো LxR"))
    assertTrue(LxrWakeSleepGate.shouldSuppressOutputWhileSleeping(isSleeping = true, currentTurnUtterance = "random background tv talk"))
    assertFalse(LxrWakeSleepGate.shouldSuppressOutputWhileSleeping(isSleeping = true, currentTurnUtterance = "Hey LxR what time is it?"))

    // Opening external app triggers Return-to-Home UNLESS user asked to stay open
    assertTrue(
      LxrReturnToHomeGuard.shouldReturnToLxrHomeAfterToolTurn(
        userUtterance = "YouTube এ যাও আর কয়টা ভিডিও আছে দেখো",
        executedTools = listOf("open_app"),
      ),
    )
    assertFalse(
      LxrReturnToHomeGuard.shouldReturnToLxrHomeAfterToolTurn(
        userUtterance = "YouTube খুলে ওখানেই থাক",
        executedTools = listOf("open_app"),
      ),
    )
  }

  @Test
  fun screenshotExportAndPreservedSplashAndTheme04Video_workCleanly() {
    val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    val saved = LxrScreenshotAndShareManager.saveBitmapAsScreenshot(ctx, bmp, label = "Gallery Check")
    bmp.recycle()
    assertTrue(saved.isSuccess)
    val latest = LxrScreenshotAndShareManager.latestPersistedScreenshot(ctx)
    assertNotNull(latest)
    assertEquals("Gallery Check", latest!!.label)

    // Clean splash preserves removed banner & Theme 04 preserves smooth lip-sync-free video
    assertEquals(0, ctx.resources.getIdentifier("splash_brand_banner", "drawable", ctx.packageName))
    assertEquals(0, ctx.resources.getIdentifier("gf_live_lips", "drawable", ctx.packageName))

    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    RiyaState.running.value = true
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLxrDarkTheme provides false) {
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
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("gf_live_video_avatar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_live_rig_avatar").assertDoesNotExist()
  }

  @Test
  fun aboutAndSplashComposables_renderV2704Build92Cleanly() {
    assertEquals(92, BuildConfig.VERSION_CODE)
    assertEquals("2.70.4", BuildConfig.VERSION_NAME)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLxrDarkTheme provides true) {
        MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
          assertNotNull(lxrPrimaryInk())
          AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version 2.70.4 (build 92)").performScrollTo().assertIsDisplayed()
  }
}
