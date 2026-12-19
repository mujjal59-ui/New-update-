package com.example

import android.content.Context
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AccessibilityKeepAliveService
import com.example.service.GmailMessageSummary
import com.example.service.LxrAppDiscoveryEngine
import com.example.service.LxrApiAuthType
import com.example.service.LxrBackgroundExecutionPolicy
import com.example.service.LxrBlockerCategory
import com.example.service.LxrCognitiveBrain
import com.example.service.LxrGmailInboxEngine
import com.example.service.LxrSocialAndBrowserAgent
import com.example.service.MessageAgent
import com.example.service.OAuthTokenStore
import com.example.service.RiyaAccessibilityService
import com.example.service.RiyaVoiceManager
import com.example.service.YoutubeInvitationDetails
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.YoutubeChannelManagerTabContent
import java.util.concurrent.atomic.AtomicBoolean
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
class LxrV262UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    runCatching {
      val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
      field.isAccessible = true
      (field.get(null) as? MutableMap<*, *>)?.clear()
    }
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_yt_oauth_tokens", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    OAuthTokenStore.clear(ctx)
    RiyaState.jarvisModeActive.value = false
    RiyaState.running.value = false
    RiyaState.isUiForeground = false
  }

  @After
  fun tearDown() {
    OAuthTokenStore.clear(ctx)
    Store.clear(ctx)
  }

  @Test
  fun version262_metadata_andAboutPageHeaderAndBackButtonWorkCleanly() {
    assertEquals(80, BuildConfig.VERSION_CODE)
    assertEquals("2.62.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.62.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.62.0"))

    val backPressed = AtomicBoolean(false)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = { backPressed.set(true) }, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("about_back_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("About L.X.R").assertIsDisplayed()
    composeTestRule.onNodeWithText("v2.62.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_poster_image").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_version_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("Version\n2.62.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("about_back_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(backPressed.get())
  }

  @Test
  fun closedAppAndAccessibilityOff_silenceBackgroundExecutionAndKeepAliveGuard() {
    // 1. When Boss swipes away / closes app -> background automation & keepalive guard stop immediately
    Store.setAppClosedByUser(ctx, true)
    assertTrue(Store.appClosedByUser(ctx))
    assertFalse(LxrBackgroundExecutionPolicy.canRunBackgroundTasks(ctx))
    assertFalse(
      LxrBackgroundExecutionPolicy.canRunBackgroundAutomation(
        accessibilityActive = true,
        appOrServiceRunning = true,
        appClosedByUser = true,
      )
    )
    assertFalse(AccessibilityKeepAliveService.shouldGuardBeActive(ctx))

    // 2. When appClosedByUser is false but neither UI nor foreground service is active -> background tasks blocked
    Store.setAppClosedByUser(ctx, false)
    RiyaState.isUiForeground = false
    RiyaState.running.value = false
    assertFalse(LxrBackgroundExecutionPolicy.canRunBackgroundTasks(ctx))

    // 3. Both Accessibility active and app/service active and not closed -> allowed
    assertTrue(
      LxrBackgroundExecutionPolicy.canRunBackgroundAutomation(
        accessibilityActive = true,
        appOrServiceRunning = true,
        appClosedByUser = false,
      )
    )
  }

  @Test
  fun gmailInboxCache_persistsAcrossSessions_andZeroUserFacingOAuthText() {
    val inv = YoutubeInvitationDetails(
      detected = true,
      channelTitle = "Film Drama Buzz 420",
      channelId = "UCv262FilmDramaBuzz420",
      inviterLabel = "Md Uzzal",
      roleLabel = "Manager",
      acceptUrl = "https://studio.youtube.com/channel/UCv262FilmDramaBuzz420/permissions",
    )
    val sampleMail = GmailMessageSummary(
      id = "msg_v262_01",
      threadId = "thr_v262_01",
      subject = "Invitation to access the channel Film Drama Buzz 420 on YouTube",
      from = "YouTube <no-reply@youtube.com>",
      date = "Thu, 11 Dec 2026 10:00:00 +0600",
      snippet = "Md Uzzal invited you as Manager",
      isUnread = true,
      hasAttachments = false,
      invitation = inv,
    )
    LxrGmailInboxEngine.saveCachedInboxMessages(ctx, listOf(sampleMail))
    val loaded = LxrGmailInboxEngine.loadCachedInboxMessages(ctx)
    assertEquals(1, loaded.size)
    assertEquals("msg_v262_01", loaded.first().id)
    assertTrue(loaded.first().invitation.detected)
    assertEquals("Film Drama Buzz 420", loaded.first().invitation.channelTitle)

    // Token invalidation keeps refresh token, email, channel ID & accepted invitations
    OAuthTokenStore.saveTokens(
      context = ctx,
      accessToken = "ya29.temp_access",
      refreshToken = "1//persistent_refresh_token",
      expiresInSec = 3600L,
      scopes = LxrGmailInboxEngine.COMBINED_GOOGLE_SCOPES,
      channelId = inv.channelId,
      channelTitle = inv.channelTitle,
      accountEmail = LxrGmailInboxEngine.DESIGNATED_GMAIL,
      channelVerified = true,
    )
    OAuthTokenStore.recordAcceptedInvitation(ctx, inv)
    OAuthTokenStore.invalidateAccessToken(ctx, keepEmail = true)
    val status = OAuthTokenStore.getStatus(ctx)
    assertEquals(LxrGmailInboxEngine.DESIGNATED_GMAIL, status.accountEmail)
    assertEquals(inv.channelId, status.channelId)
    assertTrue(status.hasRefreshToken)
    assertEquals(1, OAuthTokenStore.getRecordedAcceptedInvitations(ctx).size)

    // User-facing strings avoid OAuth jargon
    assertFalse(LxrBlockerCategory.API_AUTH_OR_QUOTA.suggestionBn.contains("OAuth", ignoreCase = true))
    assertFalse(LxrApiAuthType.OAUTH.labelEn.contains("OAuth", ignoreCase = true))
    assertFalse(
      YoutubeSpecialistAgent.VIDEO_UPLOAD_PUBLISHING_GUARD.accessBoundary.contains("OAuth", ignoreCase = true)
    )

    // UI renders cached inbox and zero "OAuth" strings
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          YoutubeChannelManagerTabContent(handoff = null)
        }
      }
    }
    composeTestRule.waitForIdle()
    assertTrue(
      composeTestRule.onAllNodesWithText("OAuth", substring = true, ignoreCase = true)
        .fetchSemanticsNodes()
        .isEmpty()
    )
    composeTestRule.onNodeWithTag("yt_subtab_inbox").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Film Drama Buzz 420", substring = true).assertIsDisplayed()
  }

  @Test
  fun facebook9RowBlacklist_andInstagramThirdClickConfirmationGate() {
    val blacklistedRows = listOf(
      "Post audience",
      "Who can comment",
      "Scheduling options",
      "Share to story",
      "Share to groups",
      "Add product",
      "Monetization",
      "Add AI label",
      "Stars",
    )
    blacklistedRows.forEach { label ->
      assertTrue("Expected row '$label' to be blacklisted", RiyaAccessibilityService.isBlacklistedFacebookPostSettingsRow(label))
    }
    assertFalse(RiyaAccessibilityService.isBlacklistedFacebookPostSettingsRow("SHARE"))

    val fakeTopRightBlacklisted = RiyaAccessibilityService.AnalyzedUiControl(
      label = "Share to story",
      bounds = Rect(800, 120, 1020, 200),
      region = RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT,
      isClickable = true,
      isEditable = false,
    )
    val realShare = RiyaAccessibilityService.AnalyzedUiControl(
      label = "SHARE",
      bounds = Rect(870, 110, 1050, 200),
      region = RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT,
      isClickable = true,
      isEditable = false,
    )
    val selected = RiyaAccessibilityService.selectBestStrictTopRightControl(
      controls = listOf(fakeTopRightBlacklisted, realShare),
      labels = listOf("SHARE", "Share"),
      screenW = 1080,
      screenH = 2400,
    )
    assertEquals(realShare, selected)

    // Instagram Create bottom sheet 3rd-click safety gate
    val (allowedBeforeConfirm, promptBn) = LxrSocialAndBrowserAgent.evaluateInstagramThirdClickGate(
      createSheetOptionsVisible = true,
      targetOption = "Post",
      thirdClickConfirmed = false,
    )
    assertFalse(allowedBeforeConfirm)
    assertTrue(promptBn.contains("তৃতীয় ক্লিক করার আগে কনফার্মেশন"))
    assertTrue(promptBn.contains("Post"))

    val (allowedAfterConfirm, emptyPrompt) = LxrSocialAndBrowserAgent.evaluateInstagramThirdClickGate(
      createSheetOptionsVisible = true,
      targetOption = "Post",
      thirdClickConfirmed = true,
    )
    assertTrue(allowedAfterConfirm)
    assertEquals("", emptyPrompt)
  }

  @Test
  fun expanded291PlusAppsCatalog_closeAppFallback_andMessageAgentHonorificStripping() {
    assertTrue(
      "Expected >= 291 recognized app entries, got ${LxrAppDiscoveryEngine.recognizedAppCount()}",
      LxrAppDiscoveryEngine.recognizedAppCount() >= 291,
    )
    listOf("Microsoft Copilot", "Notion", "VLC", "Proton VPN", "PyDroid 3", "ইলেভেন ল্যাব").forEach { appName ->
      val terms = LxrAppDiscoveryEngine.expandSearchTerms(appName)
      assertNotNull(terms)
      assertTrue("Expected expanded terms for $appName", terms.size >= 2)
    }

    val closeMsg = LxrAppDiscoveryEngine.closeTargetApp(ctx, null, "Notion")
    assertTrue(closeMsg.contains("Accessibility"))

    // MessageAgent strips English & Bengali honorifics cleanly
    assertTrue(MessageAgent.matchesContactName("Md Karim Boss Sir", "Karim"))
    assertTrue(MessageAgent.matchesContactName("Rahim Helper Sr", "রহিম"))
    assertTrue(MessageAgent.matchesContactName("রহিম ভাই বস স্যার", "Rahim"))
  }

  @Test
  fun midSpeechIncompleteTailDetection_andStageTagSanitization_verified() {
    assertTrue(LxrCognitiveBrain.isIncompleteSpeechTail("বস তোমার ইউটিউব চ্যানেলের রিপোর্ট তৈরি করছি এবং"))
    assertTrue(LxrCognitiveBrain.isIncompleteSpeechTail("অপেক্ষা করো বস..."))
    assertTrue(LxrCognitiveBrain.isIncompleteSpeechTail("প্রথম ধাপ শেষ হয়েছে,"))
    assertFalse(LxrCognitiveBrain.isIncompleteSpeechTail("সব কাজ সফলভাবে সম্পন্ন হয়েছে বস।"))
    assertFalse(LxrCognitiveBrain.isIncompleteSpeechTail("আমি কি এখন পাঠাবো?"))
    assertFalse(LxrCognitiveBrain.isIncompleteSpeechTail("হয়ে গেছে!"))

    val cleaned = RiyaVoiceManager.validateAndNormalizeSpeechOutput(
      "[whispering] বস তোমার স্ক্রিন [sighs] পরীক্ষা করে দিয়েছি।"
    )
    assertFalse(cleaned.contains("whispering", ignoreCase = true))
    assertFalse(cleaned.contains("sighs", ignoreCase = true))
    assertTrue(cleaned.contains("বস তোমার স্ক্রিন") && cleaned.contains("পরীক্ষা করে দিয়েছি।"))
  }
}
