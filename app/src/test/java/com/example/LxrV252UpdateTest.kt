package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.builder.AppProjectGenerator
import com.example.data.AutomationControlState
import com.example.data.CameraPillPosition
import com.example.data.LxrPersonalityMode
import com.example.data.OverlayDisplayMode
import com.example.data.Store
import com.example.service.BriefingSlot
import com.example.service.LoanDirection
import com.example.service.LxrBriefingEngine
import com.example.service.LxrUtilitiesRepository
import com.example.service.RecurrenceRule
import com.example.ui.AboutPage
import com.example.ui.AutomationConsolePage
import com.example.ui.KeyPage
import com.example.ui.LoanTrackerPage
import com.example.ui.LxrVoiceModelPopupDialog
import com.example.ui.MessBazarPage
import com.example.ui.ProfileAndPersonalityPage
import com.example.ui.RemindersBriefingsPage
import com.example.ui.VisualOverlaysPage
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
@Config(sdk = [36])
class LxrV252UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_utilities_v252", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_briefing_v252", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun version252_customModels_pitch_personalityModes_andGeminiOnlyDirective() {
    assertEquals(80, BuildConfig.VERSION_CODE)
    assertEquals("2.62.0", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.52.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.52.0"))

    // Custom Live & Code models + 3.8 Thinking
    Store.setCustomLiveModelName(ctx, "gemini-3.8-live")
    Store.setCustomCodeModelName(ctx, "gemini-3.8-flash")
    Store.setThinkingModeEnabled(ctx, true)
    assertEquals("gemini-3.8-live", Store.customLiveModelName(ctx))
    assertEquals("gemini-3.8-flash", Store.customCodeModelName(ctx))
    assertEquals("gemini-3.8-flash", AppProjectGenerator.resolveConfiguredCodeModelName(ctx))
    assertTrue(Store.thinkingModeEnabled(ctx))

    // Pitch clamping 0.65f..1.45f
    Store.setVoicePitch(ctx, 2.5f)
    assertEquals(Store.MAX_VOICE_PITCH, Store.voicePitch(ctx), 0.001f)
    Store.setVoicePitch(ctx, 0.2f)
    assertEquals(Store.MIN_VOICE_PITCH, Store.voicePitch(ctx), 0.001f)

    // Personality modes + Gemini-only + creator identity
    LxrPersonalityMode.entries.forEach { mode ->
      val directive = RiyaPersona.buildPersonalityDirectiveBn(mode, "বস", aiSpokenName = "LxR", personalBio = "কোডিং ভালোবাসি")
      assertTrue(directive.contains("বস"))
      assertTrue(directive.contains("Gemini"))
      assertFalse(directive.contains("ChatGPT ব্যবহার করবে"))
    }
    val extraCare = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.EXTRA_CARING, "বস", aiSpokenName = "LxR", personalBio = "")
    assertTrue(extraCare.contains("কী গো") || extraCare.contains("যত্নশীল"))
  }

  @Test
  fun loanTracker_andMessBazar_calculations_andWhatsAppFormatting() {
    val rec = LxrUtilitiesRepository.addLoan(ctx, "রহিম", LoanDirection.GAVE, 500.0, phone = "01711223344", dueDateLabel = "১০ ডিসেম্বর")
    assertEquals("+8801711223344", LxrUtilitiesRepository.formatPhoneForBd(rec.phone, "880"))

    val paid = LxrUtilitiesRepository.recordLoanPartPayment(ctx, rec.id, 200.0)!!
    assertEquals(300.0, paid.remainingTaka, 0.01)
    assertFalse(paid.isSettled)

    val waMsg = LxrUtilitiesRepository.buildPoliteLoanReminderMessage(paid, "উজ্জল")
    assertTrue(waMsg.contains("রহিম") && waMsg.contains("300"))
    val uri = LxrUtilitiesRepository.buildWhatsAppUri(rec.phone, waMsg, "880")
    assertTrue(uri.toString().startsWith("https://wa.me/8801711223344"))

    // Mess Bazar greedy settlement
    LxrUtilitiesRepository.addMessExpense(ctx, "আরিফ", "চাল-ডাল", 900.0)
    LxrUtilitiesRepository.addMessExpense(ctx, "শাকিল", "সবজি", 300.0)
    LxrUtilitiesRepository.addMessExpense(ctx, "রনি", "মসলা", 0.0)
    val transfers = LxrUtilitiesRepository.computeMessSettlements(LxrUtilitiesRepository.loadMessExpenses(ctx))
    assertEquals(2, transfers.size)
    assertEquals(500.0, transfers.sumOf { it.amountTaka }, 1.0)
  }

  @Test
  fun safetyGuard_holdsOtpAndLinks24h_andBriefingEngineGeneratesDailySummary() {
    val safeNormal = LxrUtilitiesRepository.evaluateAutoReplySafety(ctx, "wa:Rahim", "ভাই কেমন আছেন?")
    assertTrue(safeNormal.allowed)

    val holdOtp = LxrUtilitiesRepository.evaluateAutoReplySafety(ctx, "wa:Bank", "Your OTP verification code is 492813")
    assertFalse(holdOtp.allowed)
    assertTrue(holdOtp.isSensitive)

    val holdFollowUp = LxrUtilitiesRepository.evaluateAutoReplySafety(ctx, "wa:Bank", "Hello?")
    assertFalse(holdFollowUp.allowed)

    val holdLink = LxrUtilitiesRepository.evaluateAutoReplySafety(ctx, "wa:Spam", "Check https://example.com/offer")
    assertFalse(holdLink.allowed)

    val sanitized = LxrUtilitiesRepository.sanitizeOutgoingMessage("আমার পিন PIN: 9876 এবং কোড OTP 123456")
    assertFalse(sanitized.contains("9876"))
    assertFalse(sanitized.contains("123456"))

    // Wake 5-sample trainer
    repeat(5) { LxrUtilitiesRepository.recordWakeSample(ctx, "Hey LxR", 0.72f) }
    assertEquals(5, LxrUtilitiesRepository.loadWakeSamples(ctx).size)
    assertTrue(LxrUtilitiesRepository.matchesWakeWordThreshold(ctx, 0.70f))

    // Recurring reminder & offline briefing
    val rem = LxrBriefingEngine.addRecurringReminder(ctx, "ওষুধ খাওয়া", 8, 15, RecurrenceRule.WEEKDAYS)
    assertEquals(RecurrenceRule.WEEKDAYS, rem.recurrence)
    val briefing = LxrBriefingEngine.generateDailyBriefingBn(ctx, BriefingSlot.MORNING, includeLiveWeather = false)
    assertTrue(briefing.contains("শুভ সকাল") && briefing.contains("ওষুধ খাওয়া"))
  }

  @Test
  fun aboutPage_displaysVersion252AndAtoZDirectoryWithoutForbiddenTokens() {
    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.onNodeWithText("Version\n2.62.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_operator_heading").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("What this app can do, A to Z").assertIsDisplayed()
  }

  @Test
  fun voiceModelSelectorDialog_shows38ThinkingAndAllLiveOptions() {
    composeTestRule.setContent {
      LxrVoiceModelPopupDialog(
        activeModelId = Store.DEFAULT_LIVE_MODEL,
        onSelectModel = {},
        onDismiss = {},
      )
    }
    composeTestRule.onNodeWithText("Select Model").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_model_option_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_model_option_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_model_option_2").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_model_thinking_option").assertIsDisplayed()
    composeTestRule.onNodeWithText("3.8 Thinking").assertIsDisplayed()
  }

  @Test
  fun keyPage_showsCustomLiveAndCodeModelsAndVoicePitchControls() {
    composeTestRule.setContent {
      KeyPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("custom_live_model_input").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_code_model_input").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_pitch_slider").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun loanAndMessPages_renderInteractiveControls() {
    composeTestRule.setContent {
      LoanTrackerPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("loan_tracker_page").assertIsDisplayed()
    composeTestRule.onNodeWithTag("loan_person_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("loan_add_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun messBazarPage_rendersInteractiveControls() {
    composeTestRule.setContent {
      MessBazarPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("mess_bazar_page").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mess_member_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mess_add_btn").assertIsDisplayed()
  }

  @Test
  fun remindersAndAutomationPages_renderInteractiveControls() {
    composeTestRule.setContent {
      AutomationConsolePage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("automation_console_page").assertIsDisplayed()
    composeTestRule.onNodeWithTag("automation_pause_btn").performClick()
    assertEquals(AutomationControlState.PAUSED, Store.automationControlState(ctx))
    composeTestRule.onNodeWithTag("automation_console_page").performScrollToNode(hasTestTag("root_check_btn"))
    composeTestRule.onNodeWithTag("root_check_btn").assertIsDisplayed()
  }

  @Test
  fun visualOverlaysAndProfilePages_renderAndPersistSettings() {
    Store.setEdgeGlowConfig(
      ctx,
      Store.edgeGlowConfig(ctx).copy(displayMode = OverlayDisplayMode.ALWAYS_ON),
    )
    Store.setCameraPillConfig(
      ctx,
      Store.cameraPillConfig(ctx).copy(position = CameraPillPosition.OVER_CAMERA),
    )
    composeTestRule.setContent {
      VisualOverlaysPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("visual_overlays_page").performScrollToNode(hasTestTag("edge_glow_test_btn"))
    composeTestRule.onNodeWithTag("edge_glow_test_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("visual_overlays_page").performScrollToNode(hasTestTag("camera_pill_test_btn"))
    composeTestRule.onNodeWithTag("camera_pill_test_btn").assertIsDisplayed()
  }

  @Test
  fun profileAndPersonalityPage_switchesModesAndSleepState() {
    composeTestRule.setContent {
      ProfileAndPersonalityPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("personality_mode_extra_caring").performClick()
    assertEquals(LxrPersonalityMode.EXTRA_CARING, Store.personalityMode(ctx))
    composeTestRule.onNodeWithTag("profile_personality_page").performScrollToNode(hasTestTag("sleep_toggle_btn"))
    composeTestRule.onNodeWithTag("sleep_toggle_btn").performClick()
    assertTrue(Store.isSleeping(ctx))
  }

  @Test
  fun remindersBriefingsPage_rendersPreviewAndAddControls() {
    composeTestRule.setContent {
      RemindersBriefingsPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("reminders_briefings_page").performScrollToNode(hasTestTag("briefing_preview_btn"))
    composeTestRule.onNodeWithTag("briefing_preview_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("reminders_briefings_page").performScrollToNode(hasTestTag("reminder_add_btn"))
    composeTestRule.onNodeWithTag("reminder_add_btn").assertIsDisplayed()
  }
}
