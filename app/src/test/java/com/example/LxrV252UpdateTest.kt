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
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.AutomationControlState
import com.example.data.CameraPillConfig
import com.example.data.CameraPillPosition
import com.example.data.EdgeGlowConfig
import com.example.data.LxrPersonalityMode
import com.example.data.OverlayDisplayMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.WakeSensitivity
import com.example.service.AccessibilityStatusMonitor
import com.example.service.ConversationReplyState
import com.example.service.DailyBriefingSlot
import com.example.service.DailyBriefingSlotConfig
import com.example.service.LoanDirection
import com.example.service.LxrAutoReplySafetyGuard
import com.example.service.LxrBriefingEngine
import com.example.service.LxrClipboardAndRootHelper
import com.example.service.LxrLoanTrackerStore
import com.example.service.LxrMessBazarStore
import com.example.service.LxrWakePhraseTrainer
import com.example.service.ReminderRepeatMode
import com.example.ui.AboutPage
import com.example.ui.AutomationConsoleScreen
import com.example.ui.LoanTrackerScreen
import com.example.ui.MessBazarScreen
import com.example.ui.PersonalityAndProfileScreen
import com.example.ui.RemindersAndBriefingsScreen
import com.example.ui.RiyaChatDialog
import com.example.ui.RiyaThreeLineMenuDialog
import com.example.ui.VisualOverlaysScreen
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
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
@Config(sdk = [36])
class LxrV252UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_loans_v1", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_mess_bazar_v1", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ar_guard_v1", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_alarm_repeat_v1", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_daily_briefing_v1", Context.MODE_PRIVATE).edit().clear().commit()
    RiyaState.log.value = emptyList()
    LxrLoanTrackerStore.refresh(ctx)
    LxrMessBazarStore.refresh(ctx)
    LxrAutoReplySafetyGuard.refresh(ctx)
  }

  @After
  fun tearDown() {
    RiyaState.log.value = emptyList()
  }

  @Test
  fun version252_preservesIdentityAndPersistsNewPreferences() {
    assertEquals(70, BuildConfig.VERSION_CODE)
    assertEquals("2.52.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertEquals("মোঃ উজ্জল হোসেন (MD UJJAL HOSSAIN)", Store.CREATOR_LOCKED_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.52.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.52.0"))

    // Personality Mode persistence + persona directive injection
    Store.setPersonalityMode(ctx, LxrPersonalityMode.CARE)
    assertEquals(LxrPersonalityMode.CARE, Store.personalityMode(ctx))
    assertTrue(
      RiyaPersona.buildPersonalityDirectiveBn(
        mode = LxrPersonalityMode.CARE,
        ownerDisplayName = "উজ্জল",
        aiSpokenName = "LxR",
        isSleeping = false,
      ).contains("যত্নশীল"),
    )

    Store.setPersonalityMode(ctx, LxrPersonalityMode.BOSS)
    assertEquals(LxrPersonalityMode.BOSS, Store.personalityMode(ctx))

    // Voice pitch clamping
    Store.setVoicePitch(ctx, 2.5f)
    assertEquals(Store.MAX_VOICE_PITCH, Store.voicePitch(ctx), 0.001f)
    Store.setVoicePitch(ctx, 0.2f)
    assertEquals(Store.MIN_VOICE_PITCH, Store.voicePitch(ctx), 0.001f)
    Store.setVoicePitch(ctx, 1.15f)
    assertEquals(1.15f, Store.voicePitch(ctx), 0.001f)

    // Sleep state
    assertFalse(Store.isSleeping(ctx))
    Store.setSleeping(ctx, true)
    assertTrue(Store.isSleeping(ctx))

    // EdgeGlow & CameraPill JSON round-trip
    val edge = EdgeGlowConfig(enabled = true, mode = OverlayDisplayMode.TALKING, colorIndex = 2, rainbow = true, brightnessPercent = 88, thicknessDp = 12, speed = 4)
    Store.setEdgeGlowConfig(ctx, edge)
    assertEquals(edge, Store.edgeGlowConfig(ctx))

    val pill = CameraPillConfig(enabled = true, mode = OverlayDisplayMode.ALWAYS, position = CameraPillPosition.OVER_CAMERA, sizePercent = 120, topMarginDp = 16)
    Store.setCameraPillConfig(ctx, pill)
    assertEquals(pill, Store.cameraPillConfig(ctx))

    // Sensitivity & profile limits
    Store.setWakeSensitivity(ctx, WakeSensitivity.STRICT)
    assertEquals(WakeSensitivity.STRICT, Store.wakeSensitivity(ctx))
    Store.setAutoReplySendDelaySec(ctx, 99)
    assertEquals(5, Store.autoReplySendDelaySec(ctx))

    // AboutPage displays Version 2.52.0
    composeTestRule.setContent { AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME) }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.52.0").assertIsDisplayed()
  }

  @Test
  fun loanTracker_normalizesBdPhone_computesNetBalance_settlesAndBuildsWhatsAppUri() {
    assertEquals("+8801712345678", LxrLoanTrackerStore.normalizeBdPhone("01712345678"))
    assertEquals("+8801811223344", LxrLoanTrackerStore.normalizeBdPhone("8801811223344"))
    assertEquals("+8801911223344", LxrLoanTrackerStore.normalizeBdPhone("+8801911223344"))

    val lent = LxrLoanTrackerStore.addLoan(ctx, "সাকিব", "01712345678", LoanDirection.I_LENT, 1500.0, note = "রাতের খাবার")
    val borrowed = LxrLoanTrackerStore.addLoan(ctx, "নাহিদ", "01812345678", LoanDirection.I_BORROWED, 500.0)

    var snap = LxrLoanTrackerStore.summary.value
    assertEquals(1500.0, snap.theyOweMe, 0.01)
    assertEquals(500.0, snap.iOwe, 0.01)
    assertEquals(1000.0, snap.netBalance, 0.01)

    val waUri = LxrLoanTrackerStore.buildWhatsAppReminderUri(lent)
    assertNotNull(waUri)
    assertTrue(waUri.toString().startsWith("https://wa.me/8801712345678?text="))

    snap = LxrLoanTrackerStore.recordPayment(ctx, lent.id, 500.0)
    assertEquals(1000.0, snap.theyOweMe, 0.01)
    assertEquals(500.0, snap.netBalance, 0.01)

    snap = LxrLoanTrackerStore.settleFull(ctx, lent.id)
    assertEquals(0.0, snap.theyOweMe, 0.01)
    assertEquals(-500.0, snap.netBalance, 0.01)

    snap = LxrLoanTrackerStore.deleteLoan(ctx, borrowed.id)
    assertEquals(0.0, snap.iOwe, 0.01)
  }

  @Test
  fun messBazar_computesExactAverageAndZeroResidualSettlements() {
    LxrMessBazarStore.addMember(ctx, "উজ্জল")
    LxrMessBazarStore.addMember(ctx, "রাকিব")
    LxrMessBazarStore.addMember(ctx, "হাসান")

    LxrMessBazarStore.addExpense(ctx, "উজ্জল", "চাল ও মাছ", 900.0)
    val exp = LxrMessBazarStore.summary.value.expenses.first()
    LxrMessBazarStore.addExpense(ctx, "রাকিব", "সবজি", 300.0)

    val snap = LxrMessBazarStore.summary.value
    assertEquals(1200.0, snap.totalSpent, 0.01)
    assertEquals(3, snap.memberCount)
    assertEquals(400.0, snap.averageEach, 0.01)

    // Uzzal spent 900 (+500), Rakib spent 300 (-100), Hasan spent 0 (-400)
    val totalTransfers = snap.settlements.sumOf { it.amount }
    assertEquals(500.0, totalTransfers, 0.01)
    assertTrue(snap.settlements.all { it.toName == "উজ্জল" })
    val report = LxrMessBazarStore.buildShareReportText(snap)
    assertTrue(report.contains("১২০০") || report.contains("1200"))

    // Delete single expense and verify recalculation
    val afterDelete = LxrMessBazarStore.deleteExpense(ctx, exp.id)
    assertEquals(300.0, afterDelete.totalSpent, 0.01)
    assertEquals(100.0, afterDelete.averageEach, 0.01)

    // Clear expenses preserves members
    val afterClear = LxrMessBazarStore.clearExpensesOnly(ctx)
    assertEquals(3, afterClear.memberCount)
    assertEquals(0.0, afterClear.totalSpent, 0.01)
    assertTrue(abs(afterClear.settlements.sumOf { it.amount }) < 0.01)
  }

  @Test
  fun autoReplySafetyGuard_blocksOtpAndLinksWith24hQuiet_honorsPauseStopAndSanitizesSecrets() {
    assertTrue(LxrAutoReplySafetyGuard.isSensitiveOtpOrLinkMessage("Your bKash OTP is 458210"))
    assertTrue(LxrAutoReplySafetyGuard.isSensitiveOtpOrLinkMessage("Verify here: https://example.com/auth"))
    assertFalse(LxrAutoReplySafetyGuard.isSensitiveOtpOrLinkMessage("ভাই কেমন আছেন? কখন দেখা হবে?"))

    val now = 1_700_000_000_000L
    val otpBlock = LxrAutoReplySafetyGuard.checkIncomingSafety(ctx, "wa:karim", "WhatsApp", "করিম", "Your OTP is 982341", now)
    assertFalse(otpBlock.allowed)
    assertTrue(otpBlock.trigger24hQuietHold)

    // Subsequent message from same sender within 24h stays blocked
    val holdCheck = LxrAutoReplySafetyGuard.checkIncomingSafety(ctx, "wa:karim", "WhatsApp", "করিম", "হ্যালো ভাই", now + 3_600_000L)
    assertFalse(holdCheck.allowed)

    // After 24h expires, normal message becomes allowed again
    val after24h = LxrAutoReplySafetyGuard.checkIncomingSafety(ctx, "wa:karim", "WhatsApp", "করিম", "এখন ফ্রি?", now + 25L * 3_600_000L)
    assertTrue(after24h.allowed)

    // Global PAUSED / STOPPED state blocks incoming replies cleanly
    Store.setAutomationControlState(ctx, AutomationControlState.PAUSED)
    assertFalse(LxrAutoReplySafetyGuard.checkIncomingSafety(ctx, "wa:salim", "WhatsApp", "সালিম", "হাই", now).allowed)
    Store.setAutomationControlState(ctx, AutomationControlState.ACTIVE)

    // Manual owner reply pauses individual conversation & resumeAllPaused restores it
    LxrAutoReplySafetyGuard.markOwnerManualReplyDetected(ctx, "wa:salim", "WhatsApp", "সালিম")
    assertEquals(ConversationReplyState.PAUSED, LxrAutoReplySafetyGuard.conversations.value.first { it.chatKey == "wa:salim" }.state)
    LxrAutoReplySafetyGuard.resumeAllPaused(ctx)
    assertEquals(ConversationReplyState.ACTIVE, LxrAutoReplySafetyGuard.conversations.value.first { it.chatKey == "wa:salim" }.state)

    // Privacy sanitizer redacts secrets and other contact names
    val sanitized = LxrAutoReplySafetyGuard.sanitizeReplyForPrivacy(
      "আমার কী AIzaSyAbCdEfGhIjKlMnOpQr এবং রফিক বলেছে",
      bannedContactNames = listOf("রফিক"),
    )
    assertFalse(sanitized.contains("AIzaSy"))
    assertFalse(sanitized.contains("রফিক"))
    assertTrue(sanitized.contains("[গোপন]"))
  }

  @Test
  fun briefingEngine_computesDailyWeekdaysWeeklyAndWakeSamplesWork() {
    val tz = TimeZone.getTimeZone("Asia/Dhaka")
    val thuCal = Calendar.getInstance(tz).apply {
      set(2026, Calendar.DECEMBER, 3, 9, 0, 0) // Thursday
      set(Calendar.MILLISECOND, 0)
    }
    val base = thuCal.timeInMillis

    assertNull(LxrBriefingEngine.computeNextRecurringTriggerMs(base, ReminderRepeatMode.NONE, base))

    val nextDaily = LxrBriefingEngine.computeNextRecurringTriggerMs(base, ReminderRepeatMode.DAILY, base)!!
    assertEquals(24L * 3_600_000L, nextDaily - base)

    val nextWeekly = LxrBriefingEngine.computeNextRecurringTriggerMs(base, ReminderRepeatMode.WEEKLY, base)!!
    assertEquals(7L * 24L * 3_600_000L, nextWeekly - base)

    // Thursday -> WEEKDAYS skips Friday & Saturday and lands on Sunday
    val nextWeekday = LxrBriefingEngine.computeNextRecurringTriggerMs(base, ReminderRepeatMode.WEEKDAYS, base)!!
    val resCal = Calendar.getInstance(tz).apply { timeInMillis = nextWeekday }
    assertEquals(Calendar.SUNDAY, resCal.get(Calendar.DAY_OF_WEEK))

    // Briefing slot persistence + report fallback offline-safe
    LxrBriefingEngine.setCity(ctx, "Chattogram")
    assertEquals("Chattogram", LxrBriefingEngine.getCity(ctx))
    LxrBriefingEngine.saveSlotConfig(ctx, DailyBriefingSlotConfig(DailyBriefingSlot.MORNING, true, 7, 30))
    assertTrue(LxrBriefingEngine.getSlotConfig(ctx, DailyBriefingSlot.MORNING).enabled)

    // Clipboard + Wake phrase helpers
    assertTrue(LxrWakePhraseTrainer.isSleepCommand("Sleep LxR"))
    assertTrue(LxrWakePhraseTrainer.isWakeCommand("Hey LxR"))
    assertEquals(1, LxrWakePhraseTrainer.recordSignatureSample(ctx, "Hey LxR", 0.7f))
    LxrClipboardAndRootHelper.writeClipboard(ctx, "test", "বসের নোট")
    assertEquals("বসের নোট", LxrClipboardAndRootHelper.readClipboard(ctx))
    LxrClipboardAndRootHelper.clearClipboard(ctx)
  }

  @Test
  fun composeLoanTracker_addsEntryAndUpdatesScreen() {
    composeTestRule.setContent { LoanTrackerScreen(back = {}) }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("loan_tracker_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("loan_add_button").performClick()
    composeTestRule.onNodeWithTag("loan_name_input").performTextInput("তামিম")
    composeTestRule.onNodeWithTag("loan_amount_input").performTextInput("750")
    composeTestRule.onNodeWithTag("loan_save_confirm_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("তামিম").assertIsDisplayed()
  }

  @Test
  fun composeMenu_listsAllV252Screens() {
    composeTestRule.setContent {
      RiyaThreeLineMenuDialog(
        health = AccessibilityStatusMonitor.refreshNow(ctx, speakIfTurnedOff = false),
        onNavigate = {},
        onDismiss = {},
      )
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("menu_loans").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_mess_bazar").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_reminders").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_automation").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_overlays").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_profile").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun composeChatDialog_showsOnlineBadgePhotoModelSwitcherAndClear() {
    RiyaState.addLog("বস: টেস্ট")
    composeTestRule.setContent { RiyaChatDialog(close = {}) }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("ONLINE").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_photo_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_model_switch_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_clear_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(RiyaState.log.value.isEmpty())
  }

  @Test
  fun composeSecondaryScreens_messBazarBriefingsAutomationOverlaysAndProfileRender() {
    val activeTab = androidx.compose.runtime.mutableStateOf("mess_bazar")
    composeTestRule.setContent {
      when (activeTab.value) {
        "mess_bazar" -> MessBazarScreen(back = {})
        "reminders" -> RemindersAndBriefingsScreen(back = {})
        "automation" -> AutomationConsoleScreen(back = {})
        "overlays" -> VisualOverlaysScreen(back = {})
        else -> PersonalityAndProfileScreen(back = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("mess_bazar_screen").assertIsDisplayed()

    composeTestRule.runOnUiThread { activeTab.value = "reminders" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("reminders_briefings_screen").assertIsDisplayed()

    composeTestRule.runOnUiThread { activeTab.value = "automation" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("automation_console_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("auto_pause_resume_btn").performClick()
    assertEquals(AutomationControlState.PAUSED, Store.automationControlState(ctx))

    composeTestRule.runOnUiThread { activeTab.value = "overlays" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("visual_overlays_screen").assertIsDisplayed()

    composeTestRule.runOnUiThread { activeTab.value = "profile" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("profile_personality_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_personality_screen").performScrollToNode(hasTestTag("wake_record_sample_btn"))
    composeTestRule.onNodeWithTag("wake_record_sample_btn").performClick()
    assertTrue(LxrWakePhraseTrainer.getSavedSampleCount(ctx) >= 1)
  }
}
