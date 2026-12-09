package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Rect
import android.location.Address
import android.location.Location
import android.location.LocationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.Store
import com.example.service.BossAppCommandGuard
import com.example.service.LxrAgentCode
import com.example.service.LxrCapabilityInspector
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.MessageAgent
import com.example.service.ScreenNodeInfo
import com.example.service.UniversalSendButtonFinder
import com.example.ui.AboutPage
import java.util.Locale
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
class LxrV251UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun version251_preservesBaselineArchitectureAndEnforcesCleanCapabilities() {
    assertEquals(75, BuildConfig.VERSION_CODE)
    assertEquals("2.57.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.51.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.51.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("STEPS 0.1"))

    // Core counts preserved
    assertEquals(3, Store.LIVE_VOICE_MODEL_OPTIONS.size)
    assertEquals(11, Store.VOICE_OPTIONS.size)
    assertEquals(5, Store.EXTRA_CRITICAL_MODEL_OPTIONS.size)
    assertEquals(15, LxrAgentCode.entries.size)

    // Spoken capabilities mention Gemini/ChatGPT ↑ arrow & GPS lock-then-off cleanly without banned words
    val caps = RiyaPersona.CAPABILITIES_A_TO_Z_BN
    assertTrue(caps.contains("Gemini"))
    assertTrue(caps.contains("ChatGPT"))
    assertTrue(caps.contains("অ্যারো"))
    assertTrue(caps.contains("GPS অফ"))
    listOf("*", "Priya", "Riya", "আপনি", "আপনার", "আপনাকে", "বলুন", "করুন", "স্যার", "সংরক্ষিত পিন", "সংরক্ষিত পাসওয়ার্ড")
      .forEach { banned -> assertFalse("Forbidden token leaked: $banned", caps.contains(banned)) }

    // Capability Inspector includes Gemini/ChatGPT ↑ arrow + GPS flow
    val liveReport = LxrCapabilityInspector.buildLiveCapabilityReportBn(ctx)
    assertTrue(liveReport.contains("Gemini"))
    assertTrue(liveReport.contains("ChatGPT"))
    assertTrue(liveReport.contains("অ্যারো"))

    // App resolution intact
    assertEquals("com.google.android.apps.bard", MessageAgent.find("Gemini")?.pkg)
    assertEquals("com.openai.chatgpt", MessageAgent.find("ChatGPT")?.pkg)

    // UI AboutPage renders Version 2.51.0
    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.57.0").assertIsDisplayed()
  }

  @Test
  fun universalSendButtonFinder_detectsBottomRightUpArrowInGeminiAndChatGptWhileExcludingMicAndKeyboard() {
    // 1. Gemini multiline composer layout (EditText spans full width; [+], [Mic], [↑ Send] sit BELOW EditText)
    val geminiEditBox =
      ScreenNodeInfo(
        text = "বস, আমি টেস্ট করছি",
        contentDescription = "",
        viewId = "com.google.android.apps.bard:id/input_box",
        className = "android.widget.EditText",
        isClickable = true,
        isEditable = true,
        isScrollable = false,
        bounds = Rect(60, 920, 1020, 1330),
      )
    val geminiPlusBtn =
      ScreenNodeInfo(
        text = "",
        contentDescription = "Add attachment",
        viewId = "",
        className = "android.widget.ImageButton",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(80, 1360, 180, 1450),
      )
    val geminiMicBtn =
      ScreenNodeInfo(
        text = "",
        contentDescription = "Use microphone",
        viewId = "",
        className = "android.widget.ImageButton",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(740, 1360, 840, 1450),
      )
    val geminiUpArrowUnlabeled =
      ScreenNodeInfo(
        text = "",
        contentDescription = "",
        viewId = "",
        className = "android.view.View",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(875, 1355, 985, 1455),
      )
    val gboardEnter =
      ScreenNodeInfo(
        text = "",
        contentDescription = "Enter",
        viewId = "key_pos_ime_action",
        className = "android.widget.FrameLayout",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(895, 2100, 1065, 2275),
      )

    val pickedGeminiUnlabeled =
      UniversalSendButtonFinder.findBestSendNode(
        nodes = listOf(geminiEditBox, geminiPlusBtn, geminiMicBtn, geminiUpArrowUnlabeled, gboardEnter),
        inputBox = geminiEditBox,
        screenHeight = 2400,
        imeTop = 1480,
      )
    assertNotNull("Gemini unlabeled bottom-right ↑ button must be detected", pickedGeminiUnlabeled)
    assertEquals(geminiUpArrowUnlabeled.bounds, pickedGeminiUnlabeled!!.bounds)

    // 2. ChatGPT composer with explicit "Send prompt" / "Voice mode"
    val chatGptEdit =
      ScreenNodeInfo(
        text = "Hello ChatGPT",
        contentDescription = "",
        viewId = "",
        className = "android.widget.EditText",
        isClickable = true,
        isEditable = true,
        isScrollable = false,
        bounds = Rect(55, 970, 1025, 1275),
      )
    val chatGptPlus =
      ScreenNodeInfo(
        text = "",
        contentDescription = "Attach file",
        viewId = "",
        className = "android.widget.Button",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(65, 1300, 160, 1390),
      )
    val chatGptVoiceMode =
      ScreenNodeInfo(
        text = "",
        contentDescription = "Voice mode",
        viewId = "",
        className = "android.widget.Button",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(790, 1300, 885, 1390),
      )
    val chatGptSendArrow =
      ScreenNodeInfo(
        text = "",
        contentDescription = "Send prompt",
        viewId = "",
        className = "android.widget.Button",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(910, 1295, 1010, 1395),
      )
    val pickedChatGpt =
      UniversalSendButtonFinder.findBestSendNode(
        nodes = listOf(chatGptEdit, chatGptPlus, chatGptVoiceMode, chatGptSendArrow),
        inputBox = chatGptEdit,
        screenHeight = 2400,
        imeTop = 1440,
      )
    assertNotNull("ChatGPT bottom-right ↑ Send prompt button must be detected", pickedChatGpt)
    assertEquals(chatGptSendArrow.bounds, pickedChatGpt!!.bounds)

    // 3. Classic inline messaging row (floating emoji above inputBox + emoji/mic beside it must be excluded)
    val inlineEdit =
      ScreenNodeInfo(
        text = "Hi boss",
        contentDescription = "",
        viewId = "input",
        className = "android.widget.EditText",
        isClickable = true,
        isEditable = true,
        isScrollable = false,
        bounds = Rect(120, 2100, 860, 2220),
      )
    val floatingReactionAbove =
      ScreenNodeInfo(
        text = "❤️",
        contentDescription = "heart reaction",
        viewId = "",
        className = "android.widget.ImageButton",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(880, 1950, 980, 2040),
      )
    val inlineSendBtn =
      ScreenNodeInfo(
        text = "",
        contentDescription = "",
        viewId = "btn_action",
        className = "android.widget.ImageButton",
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        bounds = Rect(900, 2110, 1020, 2210),
      )
    val pickedInline =
      UniversalSendButtonFinder.findBestSendNode(
        nodes = listOf(floatingReactionAbove, inlineEdit, inlineSendBtn),
        inputBox = inlineEdit,
        screenHeight = 2400,
      )
    assertNotNull(pickedInline)
    assertEquals(inlineSendBtn.bounds, pickedInline!!.bounds)

    // 4. Send/arrow intent detection for click_text
    assertTrue(UniversalSendButtonFinder.isSendOrArrowIntent("send"))
    assertTrue(UniversalSendButtonFinder.isSendOrArrowIntent("সেন্ড বাটন"))
    assertTrue(UniversalSendButtonFinder.isSendOrArrowIntent("up arrow"))
    assertTrue(UniversalSendButtonFinder.isSendOrArrowIntent("↑"))
    assertFalse(UniversalSendButtonFinder.isSendOrArrowIntent("Microphone"))
  }

  @Test
  fun gpsLiveLocation_turnsGpsOn_waitsForFixAndFullAddress_andOnlyThenTurnsGpsOff() {
    val app = ctx as Application
    shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    shadowOf(lm).setLocationEnabled(false)

    var simulatedGpsOn = false
    val phases = mutableListOf<String>()

    val freshFix =
      Location(LocationManager.GPS_PROVIDER).apply {
        latitude = 23.7925
        longitude = 90.4078
        accuracy = 9.0f
        time = System.currentTimeMillis()
      }
    val fakeAddress =
      Address(Locale("bn", "BD")).apply {
        setAddressLine(0, "House 14, Road 11, Banani, Dhaka 1213, Bangladesh")
        subThoroughfare = "14"
        thoroughfare = "Road 11"
        subLocality = "Banani"
        locality = "Dhaka"
        subAdminArea = "Dhaka"
        postalCode = "1213"
        countryName = "Bangladesh"
      }

    val report =
      LxrDeviceAndHardwareEngine.getLiveLocationReportWithHooks(
        ctx = ctx,
        allowAutoEnableGps = true,
        gpsToggleFn = { enable ->
          simulatedGpsOn = enable
          shadowOf(lm).setLocationEnabled(enable)
          if (enable) "ON" else "OFF"
        },
        isGpsEnabledFn = { simulatedGpsOn },
        activeFixCollector = { _, _, _ ->
          assertTrue("GPS MUST remain ON while acquiring live location fix", simulatedGpsOn)
          listOf(freshFix)
        },
        geocodeFn = { _, _ ->
          assertTrue("GPS MUST remain ON during detailed reverse-geocoding", simulatedGpsOn)
          fakeAddress
        },
        phaseListener = { phases.add(it) },
      )

    assertFalse("GPS MUST be turned back OFF after address & fix complete", simulatedGpsOn)
    assertEquals(
      listOf(
        "GPS_ENABLING",
        "GPS_ENABLED",
        "FIX_SEARCH_START",
        "GEOCODING_START",
        "GEOCODING_DONE",
        "GPS_DISABLING",
        "GPS_DISABLED",
      ),
      phases,
    )
    assertTrue(report.contains("Banani"))
    assertTrue(report.contains("Road 11"))
    assertTrue(report.contains("23.792500, 90.407800"))
    assertTrue(report.contains("~9 মিটার"))

    // Verify GPS also turns back OFF cleanly if no satellite fix could lock
    simulatedGpsOn = false
    phases.clear()
    val noFixReport =
      LxrDeviceAndHardwareEngine.getLiveLocationReportWithHooks(
        ctx = ctx,
        allowAutoEnableGps = true,
        gpsToggleFn = { enable ->
          simulatedGpsOn = enable
          if (enable) "ON" else "OFF"
        },
        isGpsEnabledFn = { simulatedGpsOn },
        activeFixCollector = { _, _, _ ->
          assertTrue("GPS must stay ON through full fix wait", simulatedGpsOn)
          emptyList()
        },
        phaseListener = { phases.add(it) },
      )
    assertFalse("GPS must still turn OFF in finally when no lock is obtained", simulatedGpsOn)
    assertTrue(phases.contains("FIX_NOT_FOUND"))
    assertTrue(phases.last() == "GPS_DISABLED")
    assertTrue(noFixReport.contains("GPS সিগন্যাল লক হয়নি"))
  }

  @Test
  fun bossAppCommandGuard_blocksQuestionsAndAllowsExplicitAiPromptCommands() {
    assertFalse(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "ChatGPT",
        latestBossUtterance = "তুমি কি ChatGPT খুলতে পারো?",
        utteranceAgeMs = 400L,
        isSystemPromptTurn = false,
      ).allowed,
    )
    assertTrue(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "ChatGPT",
        latestBossUtterance = "ChatGPT খোলো",
        utteranceAgeMs = 800L,
        isSystemPromptTurn = false,
      ).allowed,
    )
  }
}
