package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AgentDomainPool
import com.example.service.DiscoveredYoutubeChannel
import com.example.service.LxrAgentCode
import com.example.service.LxrAgentSeparationRegistry
import com.example.service.LxrGmailInboxEngine
import com.example.service.LxrUniversalShareManager
import com.example.service.LxrYoutubeChannelEngine
import com.example.service.OAuthTokenStore
import com.example.service.YouTubeMasterAgent
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.LockVaultPage
import com.example.ui.RiyaChatDialog
import com.example.ui.SettingsPage
import com.example.ui.YoutubeChannelManagerTabContent
import org.junit.After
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
class LxrV258UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    OAuthTokenStore.clear(ctx)
    Store.clear(ctx)
    YouTubeMasterAgent.resetMissionCacheForTest()
    LxrUniversalShareManager.clearAll(ctx)
    RiyaState.jarvisModeActive.value = false
    RiyaState.thinkingModeEnabled.value = false
  }

  @After
  fun tearDown() {
    LxrUniversalShareManager.clearAll(ctx)
    OAuthTokenStore.clear(ctx)
    Store.clear(ctx)
  }

  @Test
  fun version258_metadata_preservesApplicationId_andAgentSeparation() {
    assertEquals(77, BuildConfig.VERSION_CODE)
    assertEquals("2.59.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertEquals("2.59.0", LxrAgentSeparationRegistry.REGISTRY_VERSION)
    assertTrue(RiyaPersona.TEXT.contains("v2.59.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.59.0"))

    // 15 General Agents vs 16 YouTube Agents strictly separated
    val sep = LxrAgentSeparationRegistry.validateNoCollisionsAndSeparation()
    assertTrue(sep.valid)
    assertEquals(15, LxrAgentCode.entries.size)
    assertEquals(16, YoutubeSpecialistAgent.entries.size)
    assertTrue(LxrAgentSeparationRegistry.generalAgents().all { it.pool == AgentDomainPool.GENERAL_15 })
    assertTrue(LxrAgentSeparationRegistry.youtubeAgents().all { it.pool == AgentDomainPool.YOUTUBE_16 })
  }

  @Test
  fun tokenInfoParser_andGoogleApiErrorFormatter_handleValidExpiredAndNoOAuthLeak() {
    // Valid tokeninfo response
    val validInfo = LxrGmailInboxEngine.parseTokenInfoJson(
      """
      {
        "azp": "client-123",
        "aud": "client-123",
        "scope": "https://www.googleapis.com/auth/gmail.readonly https://www.googleapis.com/auth/youtube",
        "exp": "1899999999",
        "expires_in": "3420",
        "email": "Lxrai306611@gmail.com"
      }
      """.trimIndent(),
      httpOk = true,
    )
    assertTrue(validInfo.valid)
    assertEquals("Lxrai306611@gmail.com", validInfo.email)
    assertEquals(3420L, validInfo.expiresInSec)
    assertEquals(2, validInfo.scopes.size)

    // Invalid / expired 400 tokeninfo response
    val invalidInfo = LxrGmailInboxEngine.parseTokenInfoJson(
      """{"error": "invalid_token", "error_description": "Invalid Value"}""",
      httpOk = false,
    )
    assertFalse(invalidInfo.valid)
    assertEquals("Invalid Value", invalidInfo.errorReason)

    // Extract Google API error & strip "OAuth" jargon
    val formattedErr = LxrGmailInboxEngine.extractGoogleApiError(
      """
      {
        "error": {
          "code": 401,
          "message": "Invalid Credentials for OAuth bearer token",
          "errors": [{"reason": "authError"}]
        }
      }
      """.trimIndent(),
      httpCode = 401,
    )
    assertFalse("Formatted API error leaked OAuth: $formattedErr", formattedErr.contains("OAuth", ignoreCase = true))
    assertTrue(formattedErr.contains("Invalid Credentials"))
    assertTrue(formattedErr.contains("[authError]"))
  }

  @Test
  fun invalidateAccessToken_honestlyMarksDisconnected_andZeroOAuthText() {
    OAuthTokenStore.saveTokens(
      context = ctx,
      accessToken = "ya29.fake_expired_token",
      refreshToken = "1//refresh_fake",
      expiresInSec = 3600L,
      scopes = LxrGmailInboxEngine.COMBINED_GOOGLE_SCOPES,
      channelId = "UC_FILM_DRAMA_BUZZ_420_ID",
      channelTitle = "Film Drama Buzz 420",
      accountEmail = LxrGmailInboxEngine.DESIGNATED_GMAIL,
      channelVerified = true,
    )
    assertTrue(OAuthTokenStore.getStatus(ctx).connected)
    assertTrue(LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx).gmailInboxAuthorized)

    // Simulate unrecoverable 401 -> invalidate token keeping email
    OAuthTokenStore.invalidateAccessToken(ctx, keepEmail = true)
    val afterStatus = OAuthTokenStore.getStatus(ctx)
    assertFalse("Must mark disconnected after 401 invalidation", afterStatus.connected)
    assertFalse("Must clear channelVerified after 401 invalidation", afterStatus.channelVerified)
    assertEquals(LxrGmailInboxEngine.DESIGNATED_GMAIL, afterStatus.accountEmail)

    val designated = LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx)
    assertTrue(designated.setupNeeded)
    assertFalse(designated.gmailInboxAuthorized)
    assertFalse(designated.channelVerified)
    assertFalse(designated.statusSummaryBn.contains("OAuth", ignoreCase = true))

    val matrix = LxrYoutubeChannelEngine.buildConnectionTruthMatrix(ctx)
    matrix.rows.forEach { row ->
      assertFalse(row.labelBn.contains("OAuth", ignoreCase = true))
      assertFalse(row.statusTextBn.contains("OAuth", ignoreCase = true))
    }
  }

  @Test
  fun invitationDetector_extractsFilmDramaBuzz420_channelId_andManagerRole() {
    val googleRedirect =
      "https://www.google.com/url?q=https%3A%2F%2Fstudio.youtube.com%2Fchannel%2FUCabc1234567890123456789%2Fpermissions%2Faccept%3Ftoken%3Dxyz&sa=D"
    val invite = LxrGmailInboxEngine.detectYoutubeInvitation(
      subject = "Invitation to access the channel Film Drama Buzz 420 on YouTube",
      from = "YouTube <no-reply@youtube.com>",
      bodyText = "Md Uzzal invited you to access the channel Film Drama Buzz 420 on YouTube as a Manager.",
      htmlText = "<a href=\"$googleRedirect\">ACCEPT INVITATION</a>",
    )
    assertTrue(invite.detected)
    assertEquals("Film Drama Buzz 420", invite.channelTitle)
    assertEquals("Manager", invite.roleLabel)
    assertEquals("UCabc1234567890123456789", invite.channelId)
    assertEquals(
      "https://studio.youtube.com/channel/UCabc1234567890123456789/permissions/accept?token=xyz",
      invite.acceptUrl,
    )

    // Analytics target uses explicit UC... channelId for Manager channels (not channel==MINE alone)
    assertEquals(
      "channel==UCabc1234567890123456789",
      LxrYoutubeChannelEngine.resolveAnalyticsChannelTarget("UCabc1234567890123456789"),
    )
    assertEquals("channel==MINE", LxrYoutubeChannelEngine.resolveAnalyticsChannelTarget(""))

    // DiscoveredYoutubeChannel accessRole persists cleanly
    OAuthTokenStore.saveDiscoveredChannels(
      ctx,
      listOf(
        DiscoveredYoutubeChannel(
          channelId = "UCabc1234567890123456789",
          title = "Film Drama Buzz 420",
          accessRole = "Manager (YouTube Studio)",
        )
      ),
    )
    val loaded = OAuthTokenStore.getDiscoveredChannels(ctx)
    assertEquals(1, loaded.size)
    assertEquals("Film Drama Buzz 420", loaded.first().title)
    assertEquals("Manager (YouTube Studio)", loaded.first().accessRole)
  }

  @Test
  fun jarvisMode_all4Capabilities_and4ResponseStyles_andCleanCareModeSwitch() {
    val prompt = Store.JARVIS_SYSTEM_PROMPT
    assertTrue(prompt.contains("[4 CORE CAPABILITIES]"))
    assertTrue(prompt.contains("[4 MANDATORY RESPONSE STYLES]"))
    assertTrue(prompt.contains("আমি LxR"))
    assertTrue(prompt.contains("প্রো-অ্যাকটিভ অ্যানালাইসিস"))
    assertTrue(prompt.contains("১৮০ দিনের মেমোরি"))
    assertTrue(prompt.contains("Gemini 3.8 Live"))
    assertTrue(prompt.contains("Gemini 3.8 Flash"))
    assertTrue(prompt.contains("শান্ত, সংযত ও আত্মবিশ্বাসী"))
    assertTrue(prompt.contains("অ্যাকশন-ওরিয়েন্টেড"))
    assertTrue(prompt.contains("বস") && prompt.contains("তুমি"))
    assertFalse(prompt.contains("OAuth", ignoreCase = true))

    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    val liveCfg = Store.resolveExecutionConfig(ctx, taskType = "voice")
    assertTrue(liveCfg.jarvisModeActive)
    assertEquals(Store.JARVIS_LIVE_MODEL, liveCfg.liveVoiceModelId)
    assertEquals(Store.JARVIS_HEAVY_MODEL, liveCfg.heavyTaskModelId)
    assertTrue(liveCfg.badgeLabel.contains("JARVIS"))

    val repo = RiyaAiRepository()
    val extraCareDir = RiyaPersona.buildPersonalityDirectiveBn(
      mode = LxrPersonalityMode.EXTRA_CARING,
      ownerDisplayName = "বস",
      aiSpokenName = "LxR",
      personalBio = "",
    )
    val jarvisPrompt = repo.buildChatPromptText(
      userPrompt = "YouTube 401 ফিক্স যাচাই করো",
      screenSummary = "",
      accessibilityActive = true,
      memoryContext = "",
      sharedInboxContext = "",
      jarvisActive = true,
      jarvisSystemPrompt = Store.JARVIS_SYSTEM_PROMPT,
      personalityDirective = extraCareDir,
      activeModeLabel = "Extra Caring",
    )
    assertFalse(jarvisPrompt.contains("ডিজিটাল জীবনসঙ্গী"))
    assertFalse(jarvisPrompt.contains("[MANDATORY ACTIVE PERSONALITY]"))

    // Switch back to standard Care Mode cleanly
    Store.setLxRSelection(ctx, Store.DEFAULT_LIVE_MODEL)
    assertFalse(Store.isJarvisModeActive(ctx))
    val normalCfg = Store.resolveExecutionConfig(ctx, taskType = "voice")
    assertFalse(normalCfg.jarvisModeActive)
  }

  @Test
  fun aboutPage_rendersV258_withoutCrash() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.59.0").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("about_dynamic_sections_card").fetchSemanticsNodes().size)
  }

  @Test
  fun youtubeStudioAndInboxTabs_renderWithoutCrash() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          YoutubeChannelManagerTabContent(handoff = null)
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("yt_google_connect_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("yt_discover_channels_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("yt_subtab_inbox").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("yt_inbox_refresh_btn").assertIsDisplayed()
  }

  @Test
  fun settingsPage_rendersWithoutCrash() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        SettingsPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_gps_tile").assertIsDisplayed()
  }

  @Test
  fun lockVaultPage_rendersWithoutCrash() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LockVaultPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun chatDialog_rendersWithoutCrash() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaChatDialog(close = {})
      }
    }
    composeTestRule.waitForIdle()
  }
}
