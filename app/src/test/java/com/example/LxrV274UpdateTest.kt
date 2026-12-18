package com.example

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.data.HomeTheme
import com.example.data.LxrPersonalityMode
import com.example.data.LxrTimingConfig
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.WifeSubPersonality
import com.example.service.LiveVadConfig
import com.example.service.LxrScreenReadGuard
import com.example.service.RiyaVoiceManager
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.LocalLxrDarkTheme
import org.junit.After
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
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE], qualifiers = "w411dp-h891dp-xxhdpi")
class LxrV274UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    Store.clear(ctx)
    RiyaState.darkModeEnabled.value = false
    RiyaState.systemThemeEnabled.value = false
    RiyaState.jarvisModeActive.value = false
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.ARIA_CYBER_ROOM.id
    RiyaState.running.value = false
  }

  @After
  fun tearDown() {
    Store.clear(ctx)
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.running.value = false
  }

  @Test
  fun versionMetadataAndAboutPage_reflectV2704Build92() {
    assertEquals(92, BuildConfig.VERSION_CODE)
    assertEquals("2.70.4", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.70.4"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.4"))
    assertTrue(RiyaPersona.SPEAKABLE_CAPABILITIES_SUMMARY_BN.contains("২.৭০.৪"))

    composeTestRule.setContent {
      CompositionLocalProvider(LocalLxrDarkTheme provides true) {
        MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
          AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version 2.70.4 (build 92)").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun seventeenPremiumGlassHomeIcons_areDisplayedAndInteractive() {
    Store.setHomeTheme(ctx, HomeTheme.ARIA_CYBER_ROOM)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLxrDarkTheme provides true) {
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
    }
    composeTestRule.waitForIdle()

    val seventeenTags =
      listOf(
        "menu_button",
        "home_profile_btn",
        "voice_model_button",
        "home_character_btn",
        "mic_mute_button",
        "cam_button",
        "mic_button",
        "chat_button",
        "dock_whatsapp",
        "dock_imo",
        "dock_messenger",
        "dock_youtube",
        "dock_contacts",
        "dock_settings",
        "section_btn_app_builder",
        "section_btn_video_creator",
        "section_btn_seo_studio",
      )
    assertEquals(17, seventeenTags.size)
    seventeenTags.forEach { tag ->
      composeTestRule.onNodeWithTag(tag).assertExists().assertIsDisplayed()
    }
  }

  @Test
  fun centralTimingPolicy_preservesMaya5271ValuesAndSentinelTruthfulness() {
    // Central table covers all 15 categories
    assertEquals(15, LxrTimingConfig.MASTER_TIMING_POLICY_TABLE.size)
    assertEquals(15, LxrTimingConfig.EFFECTIVE_TIMING_TABLE.size)
    assertTrue(LxrTimingConfig.buildEffectiveTimingReport().contains("MAYA_DEX_DEFAULT"))

    // Exact Maya 5.2.71 references preserved
    assertEquals(0.5f, LxrTimingConfig.MayaSpeechTurnReference.THRESHOLD)
    assertEquals(0.5f, LxrTimingConfig.MayaSpeechTurnReference.LOW_THRESHOLD)
    assertEquals(400L, LxrTimingConfig.MayaSpeechTurnReference.MIN_DELAY_MS)
    assertEquals(1500L, LxrTimingConfig.MayaSpeechTurnReference.INCOMPLETE_DELAY_MS)
    assertEquals(3000L, LxrTimingConfig.MayaSpeechTurnReference.MAX_DELAY_MS)

    assertEquals(700L, LxrTimingConfig.MayaSilenceDetectionReference.BASE_SILENCE_MS)
    assertEquals(250L, LxrTimingConfig.MayaSilenceDetectionReference.MIN_SPEECH_MS)
    assertEquals(0.6f, LxrTimingConfig.MayaSilenceDetectionReference.COMPLETE_FACTOR)
    assertEquals(1.8f, LxrTimingConfig.MayaSilenceDetectionReference.INCOMPLETE_FACTOR)
    assertEquals(1.0f, LxrTimingConfig.MayaSilenceDetectionReference.NEUTRAL_FACTOR)

    // Actively wired in LiveVadConfig
    assertEquals(700, LiveVadConfig.SILENCE_DURATION_MS)
    assertEquals(700, LiveVadConfig.buildRealtimeInputConfigJson().getJSONObject("automaticActivityDetection").getInt("silenceDurationMs"))

    // AEC3 29-field schema truthfulness
    val aec = LxrTimingConfig.MayaAec3FrontConfig.DEFAULT
    assertEquals(29, LxrTimingConfig.MayaAec3FrontConfig.FIELD_COUNT)
    assertEquals(-2, aec.streamDelayMs)
    assertEquals(79, aec.echoDelayMs)
    assertEquals(4000, aec.maxBlockUs)
    assertEquals(6, LxrTimingConfig.MayaAec3FrontConfig.MAYA_AEC3_JNI_METHODS.size)
    assertFalse(LxrTimingConfig.MayaAec3FrontConfig.isNativeAec3RuntimeActiveInJvm)

    // Derived profiles
    assertEquals(LxrTimingConfig.TimingEvidenceSource.LXR_DERIVED_FROM_MAYA_REFERENCE, LxrTimingConfig.LxrDerivedTimingProfiles.source)
    assertEquals(400L, LxrTimingConfig.LxrDerivedTimingProfiles.SPEECH_ONSET_FAST_MS)
    assertEquals(1500L, LxrTimingConfig.LxrDerivedTimingProfiles.INCOMPLETE_GRACE_FAST_MS)
    assertEquals(3000L, LxrTimingConfig.LxrDerivedTimingProfiles.MAX_UTTERANCE_FAST_MS)
    assertEquals(800L, LxrTimingConfig.LxrDerivedTimingProfiles.SILENCE_ENDPOINT_GRACE_FAST_MS)

    // Safe adaptive helper defaults to baseSilenceMs unless verified
    assertEquals(700L, LxrTimingConfig.resolveAdaptiveSilenceMs(700L, isCompleteUtterance = true, factorFormulaVerified = false))
    assertEquals(420L, LxrTimingConfig.resolveAdaptiveSilenceMs(700L, isCompleteUtterance = true, factorFormulaVerified = true))
    assertEquals(1260L, LxrTimingConfig.resolveAdaptiveSilenceMs(700L, isCompleteUtterance = false, factorFormulaVerified = true))
  }

  @Test
  fun screenFirstGuardAndReasoningContract_enforcedAcrossAllModes() {
    assertTrue(LxrScreenReadGuard.shouldForceScreenRead("click_text", screenWatchEnabled = false, accessibilityAvailable = true))
    assertTrue(LxrScreenReadGuard.shouldForceScreenRead("send_message", screenWatchEnabled = false, accessibilityAvailable = true))
    assertTrue(LxrScreenReadGuard.shouldForceScreenRead("open_app", screenWatchEnabled = false, accessibilityAvailable = true))
    assertFalse(LxrScreenReadGuard.shouldForceScreenRead("click_text", screenWatchEnabled = true, accessibilityAvailable = false))
    assertTrue(LxrScreenReadGuard.missingAccessibilityWarningBn("click_text").contains("Accessibility"))

    // Every personality mode + Jarvis receives mandatory Screen-First & Reasoning contract
    assertTrue(RiyaAiRepository.buildEffectiveSystemInstruction(jarvisActive = true).contains("MANDATORY SCREEN-FIRST"))
    LxrPersonalityMode.entries.forEach { mode ->
      val sys = RiyaAiRepository.buildEffectiveSystemInstruction(jarvisActive = false, activeMode = mode)
      assertTrue("Missing screen-first rule for ${mode.id}", sys.contains("MANDATORY SCREEN-FIRST"))
      assertTrue("Missing Extra Logical Reasoning for ${mode.id}", sys.contains("Extra Logical Reasoning"))
      val dir = RiyaPersona.buildPersonalityDirectiveBn(mode = mode, wifeSubPersonality = WifeSubPersonality.SWEET_CARING)
      assertTrue("Missing switch announcement for ${mode.id}", dir.contains("PERSONALITY SWITCH ANNOUNCEMENT"))
    }
  }

  @Test
  fun thirteenPersonalitiesAndElevenVoices_preserveIntegrityAndFilterTags() {
    assertEquals(13, LxrPersonalityMode.entries.size)
    assertEquals(5, WifeSubPersonality.entries.size)

    val voices = Store.VOICE_OPTIONS
    assertEquals(11, voices.size)
    val expectedNames =
      setOf("Aoede", "Iapetus", "Leda", "Kore", "Orus", "Achernar", "Charon", "Sulafat", "Zephyr", "Callirrhoe", "Despina")
    assertEquals(expectedNames, voices.map { it.id }.toSet())
    val iapetus = voices.first { it.id == "Iapetus" }
    assertEquals("Iapetus", iapetus.id)
    assertNotEquals("Despina", iapetus.id)

    assertEquals("bn-BD", RiyaVoiceManager.TTS_LOCALE_CODE)
    assertEquals("LINEAR16", RiyaVoiceManager.TTS_AUDIO_ENCODING)
    assertEquals(0, RiyaVoiceManager.TTS_DEFAULT_PITCH)
    assertEquals(1.0f, RiyaVoiceManager.TTS_DEFAULT_RATE)
    assertTrue(RiyaVoiceManager.DEFAULT_WARM_STYLE_INSTRUCTION_EN.contains("warm, welcoming tone"))

    val filtered =
      RiyaVoiceManager.validateAndNormalizeSpeechOutput(
        "[thoughtful] হ্যালো বস [chuckles] সব ঠিক আছে [softly] [short pause] [angry] [excited]!"
      )
    listOf("thoughtful", "chuckles", "softly", "short pause", "angry", "excited").forEach { tag ->
      assertFalse("Bracket tag leaked: $tag in '$filtered'", filtered.contains(tag))
    }
    assertTrue(filtered.contains("হ্যালো বস"))
    assertTrue(filtered.contains("সব ঠিক আছে"))
  }

  @Test
  fun preservedTheme04CleanVideoAndSplashBannerRemoved() {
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
}
