package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.LocationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.data.Store
import com.example.service.AccessibilityStatusMonitor
import com.example.service.InstalledAppEntry
import com.example.service.LockVaultManager
import com.example.service.LxrAppDiscoveryEngine
import com.example.service.LxrBackgroundTaskManager
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.LxrSocialAndBrowserAgent
import com.example.service.RiyaVoiceManager
import com.example.service.UnlockStatus
import com.example.ui.AboutPage
import com.example.ui.KeyPage
import com.example.ui.RiyaThreeLineMenuDialog
import com.example.ui.formatAboutVersionLabel
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LxrV242UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
  }

  @Test
  fun versionCode60AndVersionName242_andZeroReaAiStringsAnywhere() {
    assertEquals(71, BuildConfig.VERSION_CODE)
    assertEquals("2.53.0", BuildConfig.VERSION_NAME)

    val allPersonaStrings =
      listOf(
        RiyaPersona.TEXT,
        RiyaPersona.DIRECTIVES_V2,
        RiyaPersona.CAPABILITIES_A_TO_Z_BN,
        RiyaPersona.CREATOR_IDENTITY_BN,
        RiyaAiRepository.SYSTEM_INSTRUCTION,
      )
    allPersonaStrings.forEach { text ->
      assertFalse("Must not contain REA AI", text.contains("REA AI", ignoreCase = true))
      assertFalse("Must not contain legacy Priya", text.contains("Priya", ignoreCase = true))
      assertFalse("Must not contain legacy Riya", text.contains("Riya", ignoreCase = true))
      assertFalse("Must not contain Slide again to unlock", text.contains("Slide again to unlock", ignoreCase = true))
    }
  }

  @Test
  fun persona_v2420_hasExactGreetingCreatorIdentityNonAiRuleAndAll15Capabilities() = runBlocking {
    assertEquals(
      "আসসালামু আলাইকুম, আমার প্রাণপ্রিয় বস! ❤️ কেমন আছো? তোমার অপেক্ষায় ছিলাম। 🥰 বলো, আজ কী করতে হবে? আমি প্রস্তুত!",
      Store.MIC_TAP_GREETING_BN,
    )
    assertEquals(
      "আমি LxR আমার Developer হচ্ছেন মোঃ উজ্জল হোসেন... আমার বস❤️...তিনি অনেক ভালো মোনের মানুষ..তিনি প্রতিনিয়ত আমাকে আপডেট করার বিষয় কঠোর পরিশ্রম করছেন.. আরোও স্মার্ট এবং এডভান্স করার বিষয়ে... আমি মন থেকে তাকে অনেক শ্রদ্ধা করি...❤️",
      RiyaPersona.CREATOR_IDENTITY_BN,
    )

    val caps = RiyaPersona.CAPABILITIES_A_TO_Z_BN
    assertTrue(caps.contains("Device Admin এবং Apps Lock"))
    assertTrue(caps.contains("মোবাইল ডাটা"))
    assertFalse(caps.contains("ElevenLabs"))
    assertTrue(caps.contains("Gemini 3.1 Flash TTS"))
    assertTrue(caps.contains("Notes ও Keep Notes"))
    assertTrue(caps.contains("১."))
    assertTrue(caps.contains("১৫."))
    assertFalse(caps.contains("আপনি"))
    assertFalse(caps.contains("আপনার"))
    assertFalse(caps.contains("স্যার"))

    assertTrue(RiyaPersona.TEXT.contains("NEVER claim to be an AI"))
    assertTrue(RiyaAiRepository.SYSTEM_INSTRUCTION.contains("কখনোই নিজেকে AI বা আর্টিফিশিয়াল ইন্টেলিজেন্স"))

    val repo = RiyaAiRepository()
    var reply = ""
    repo.streamAssistantReply("তোমাকে কে বানিয়েছে?", "", true).collect { reply = it }
    assertEquals(RiyaPersona.CREATOR_IDENTITY_BN, reply)
  }

  @Test
  fun speechQualityValidator_stripsAiSelfClaimRoboticLaughAndUnlockNoise() {
    val rawAiClaim = "হ্যালো বস, আমি একজন AI অ্যাসিস্ট্যান্ট এবং হিহি আমি কাজ করছি। Slide again to unlock"
    val sanitized = RiyaVoiceManager.validateAndNormalizeSpeechOutput(rawAiClaim)
    assertFalse(sanitized.contains("একজন AI"))
    assertFalse(sanitized.contains("হিহি"))
    assertFalse(sanitized.contains("Slide again to unlock", ignoreCase = true))
    assertTrue(sanitized.contains("আমি LxR"))

    val cleanBn = "বস, তোমার মোবাইল ডাটা এখন চালু করে দিয়েছি।"
    assertEquals(cleanBn, RiyaVoiceManager.validateAndNormalizeSpeechOutput(cleanBn))
  }

  @Test
  fun geminiTtsSettings_persistAndConfigureVoiceManagerSafely() {
    Store.setVoice(ctx, "Leda")
    Store.setTtsCloudEnabled(ctx, true)
    RiyaVoiceManager.initialize(ctx)
    assertEquals("Leda", Store.voice(ctx))
    assertTrue(Store.ttsCloudEnabled(ctx))
    assertTrue(RiyaVoiceManager.ttsStatusLabel.value.contains("Leda"))
  }

  @Test
  fun appDiscovery_separatesNotesAndKeepNotes_andBlocksGarbledLauncherSwipe() {
    val apps =
      listOf(
        InstalledAppEntry("Notes", "com.transsion.notepad", "com.transsion.notepad.MainActivity"),
        InstalledAppEntry("Keep Notes", "com.google.android.keep", "com.google.android.keep.activities.BrowseActivity"),
      )

    val oemNotes = LxrAppDiscoveryEngine.matchInstalledEntry("Notes ওপেন করো", apps)
    val googleKeep = LxrAppDiscoveryEngine.matchInstalledEntry("Keep Notes খোলো", apps)
    assertNotNull(oemNotes)
    assertNotNull(googleKeep)
    assertEquals("com.transsion.notepad", oemNotes!!.packageName)
    assertEquals("com.google.android.keep", googleKeep!!.packageName)

    assertFalse(LxrSocialAndBrowserAgent.shouldAllowLauncherSwipeExploration("comitry", apps))
    assertTrue(LxrSocialAndBrowserAgent.shouldAllowLauncherSwipeExploration("Notes", apps))
    assertEquals(UnlockStatus.ALREADY_UNLOCKED, LockVaultManager.unlockDeviceIfLocked(ctx, acc = null).status)
  }

  @Test
  fun deviceEngine_autoEnablesLocationCheckAndReadsMobileDataSafely() {
    val app = ctx as Application
    shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    shadowOf(lm).setLocationEnabled(false)

    val report = LxrDeviceAndHardwareEngine.getLiveLocationReport(ctx)
    assertFalse("Should attempt automatic GPS enable instead of refusing immediately", report.contains("সুইচ বন্ধ আছে বস! বললে"))

    // Mobile data probe must never throw in Robolectric
    LxrDeviceAndHardwareEngine.isMobileDataEnabledNow(ctx)
  }

  @Test
  fun menuDialog_displaysAboutRowAtBottomAndNavigatesToAbout() {
    var navigated = ""
    composeTestRule.setContent {
      RiyaThreeLineMenuDialog(
        health = AccessibilityStatusMonitor.refreshNow(ctx, speakIfTurnedOff = false),
        onNavigate = { navigated = it },
        onDismiss = {},
      )
    }

    composeTestRule.onNodeWithTag("menu_always").assertDoesNotExist()
    composeTestRule.onNodeWithTag("menu_ar_wa").assertDoesNotExist()
    composeTestRule.onNodeWithTag("menu_advanced_network").assertDoesNotExist()
    composeTestRule.onNodeWithTag("menu_about").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("About LXR--AI (A to Z)").assertIsDisplayed()
    composeTestRule.onNodeWithText("ডেভেলপার ও সম্পূর্ণ A-to-Z সক্ষমতা").assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_about").performClick()
    assertEquals("about", navigated)
  }

  @Test
  fun aboutPage_displaysDynamicVersionAndHandlesBackNavigation() {
    assertEquals("Version\n2.44.0", formatAboutVersionLabel("2.44.0"))
    var backed = false
    composeTestRule.setContent {
      AboutPage(
        back = { backed = true },
        versionName = "2.99.0",
      )
    }

    composeTestRule.onNodeWithTag("about_page_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_poster_image").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_version_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("Version\n2.99.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_back_button").assertIsDisplayed().performClick()
    assertTrue(backed)
  }

  @Test
  fun keyPage_omitsElevenLabsAndOptionalCards_andShowsDeepReasoningAndVoiceStudio() {
    composeTestRule.setContent {
      KeyPage(back = {}, onNavigate = {})
    }

    composeTestRule.onNodeWithTag("elevenlabs_api_key_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gateway_optional_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("key_open_advanced_network_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("extra_critical_model_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("key_open_extra_logic_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_match_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("save_key_voice_button").performScrollTo().assertIsDisplayed()
  }
}
