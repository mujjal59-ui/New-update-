package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AgentDomainPool
import com.example.service.LxrAgentCode
import com.example.service.LxrAgentSeparationRegistry
import com.example.service.LxrGmailInboxEngine
import com.example.service.LxrUniversalShareManager
import com.example.service.LxrYoutubeChannelEngine
import com.example.service.OAuthTokenStore
import com.example.service.SharedInboundItem
import com.example.service.YouTubeMasterAgent
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.RiyaChatDialog
import com.example.ui.YoutubeChannelManagerTabContent
import java.io.File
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
@Config(sdk = [36])
class LxrV257UpdateTest {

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
  fun version257_metadata_agentSeparation_andZeroOAuthStringsInUserMessages() {
    assertEquals(78, BuildConfig.VERSION_CODE)
    assertEquals("2.60.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertEquals("2.60.0", LxrAgentSeparationRegistry.REGISTRY_VERSION)
    assertTrue(RiyaPersona.TEXT.contains("v2.60.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.60.0"))

    // 15 General + 16 YouTube strict separation intact
    val sep = LxrAgentSeparationRegistry.validateNoCollisionsAndSeparation()
    assertTrue(sep.valid)
    assertEquals(15, LxrAgentCode.entries.size)
    assertEquals(16, YoutubeSpecialistAgent.entries.size)
    assertTrue(LxrAgentSeparationRegistry.generalAgents().all { it.pool == AgentDomainPool.GENERAL_15 })
    assertTrue(LxrAgentSeparationRegistry.youtubeAgents().all { it.pool == AgentDomainPool.YOUTUBE_16 })

    // User-facing Truth Matrix and Disabled Reasons must never expose OAuth jargon
    val matrix = LxrYoutubeChannelEngine.buildConnectionTruthMatrix(ctx)
    matrix.rows.forEach { row ->
      assertFalse("Row label leaked OAuth: ${row.labelBn}", row.labelBn.contains("OAuth", ignoreCase = true))
      assertFalse("Row status leaked OAuth: ${row.statusTextBn}", row.statusTextBn.contains("OAuth", ignoreCase = true))
    }
    val disabled = LxrYoutubeChannelEngine.evaluateActionDisabledReasons(ctx, "")
    listOfNotNull(
      disabled.uploadDisabledReasonBn,
      disabled.analyticsDisabledReasonBn,
      disabled.replyDisabledReasonBn,
      disabled.metadataDisabledReasonBn,
    ).forEach { msg ->
      assertFalse("Disabled reason leaked OAuth: $msg", msg.contains("OAuth", ignoreCase = true))
    }
  }

  @Test
  fun jarvisMode_tactical4Plus4Protocol_suppressesWarmFiller_andResetsCleanly() {
    assertTrue(Store.JARVIS_SYSTEM_PROMPT.contains("আমি LxR"))
    assertTrue(Store.JARVIS_SYSTEM_PROMPT.contains("প্রো-অ্যাকটিভ"))
    assertTrue(Store.JARVIS_SYSTEM_PROMPT.contains("১৮০ দিনের মেমোরি"))
    assertTrue(Store.JARVIS_SYSTEM_PROMPT.contains("Gemini 3.8 Live"))
    assertTrue(Store.JARVIS_SYSTEM_PROMPT.contains("Gemini 3.8 Flash"))
    assertFalse(Store.JARVIS_SYSTEM_PROMPT.contains("OAuth", ignoreCase = true))
    assertTrue(Store.JARVIS_GREETING_BN.contains("বস") && Store.JARVIS_GREETING_BN.contains("LxR"))

    val repo = RiyaAiRepository()
    val careDir = RiyaPersona.buildPersonalityDirectiveBn(
      mode = LxrPersonalityMode.EXTRA_CARING,
      ownerDisplayName = "বস",
      aiSpokenName = "LxR",
      personalBio = "",
    )
    // Under JARVIS Mode, romantic/playful CARE / EXTRA_CARING directives MUST NOT be included
    val jarvisPrompt = repo.buildChatPromptText(
      userPrompt = "কোড অডিট করো",
      screenSummary = "",
      accessibilityActive = true,
      memoryContext = "",
      sharedInboxContext = "",
      jarvisActive = true,
      jarvisSystemPrompt = Store.JARVIS_SYSTEM_PROMPT,
      personalityDirective = careDir,
      activeModeLabel = "Extra Caring",
    )
    assertTrue(jarvisPrompt.contains("JARVIS"))
    assertTrue(jarvisPrompt.contains("বস"))
    assertFalse("JARVIS must suppress EXTRA_CARING filler", jarvisPrompt.contains("ডিজিটাল জীবনসঙ্গী"))
    assertFalse("JARVIS must suppress CARE active label", jarvisPrompt.contains("[MANDATORY ACTIVE PERSONALITY]"))

    // Under normal mode, personality directive stays intact
    val normalPrompt = repo.buildChatPromptText(
      userPrompt = "কেমন আছো?",
      screenSummary = "",
      accessibilityActive = true,
      memoryContext = "",
      sharedInboxContext = "",
      jarvisActive = false,
      jarvisSystemPrompt = "",
      personalityDirective = careDir,
      activeModeLabel = "Extra Caring",
    )
    assertTrue(normalPrompt.contains("[MANDATORY ACTIVE PERSONALITY]"))
    assertTrue(normalPrompt.contains("যত্নশীল"))

    // Selecting JARVIS then selecting standard model immediately clears jarvisModeActive
    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    assertTrue(Store.isJarvisModeActive(ctx))
    Store.setLxRSelection(ctx, Store.DEFAULT_LIVE_MODEL)
    assertFalse(Store.isJarvisModeActive(ctx))
  }

  @Test
  fun gmailInbox_designatedAccountTruthfulness_andYoutubeStudioInvitationParser() {
    assertEquals("Lxrai306611@gmail.com", LxrGmailInboxEngine.DESIGNATED_GMAIL)

    // Before sign-in/connect, status is strictly setupNeeded=true, channelVerified=false (zero fake email or fake connection)
    val initialStatus = LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx)
    assertEquals("Lxrai306611@gmail.com", initialStatus.designatedEmail)
    assertTrue(initialStatus.setupNeeded)
    assertFalse(initialStatus.channelVerified)
    assertFalse(initialStatus.gmailInboxAuthorized)

    // Real YouTube Studio Manager Invitation parser
    val invite = LxrGmailInboxEngine.detectYoutubeInvitation(
      from = "YouTube <no-reply@youtube.com>",
      subject = "Md Uzzal invited you to manage LxR Tech Studio",
      bodyText = "You have been invited as Manager to channel: LxR Tech Studio. Accept below:",
      htmlText = "<a href=\"https://studio.youtube.com/channel/UC123/permissions/accept?token=abc99\">Accept invitation</a>",
    )
    assertTrue(invite.detected)
    assertEquals("Manager", invite.roleLabel)
    assertEquals("https://studio.youtube.com/channel/UC123/permissions/accept?token=abc99", invite.acceptUrl)

    // Unrelated mail must NOT falsely trigger invitation banner
    val normalMail = LxrGmailInboxEngine.detectYoutubeInvitation(
      from = "GitHub <noreply@github.com>",
      subject = "Security alert",
      bodyText = "New sign-in detected on your account.",
      htmlText = "",
    )
    assertFalse(normalMail.detected)
  }

  @Test
  fun universalShareManager_multiFileClarification_fileProviderUri_andConfirmationGate() {
    val dir = LxrUniversalShareManager.inboxDir(ctx)
    val imgFile = File(dir, "sample_photo.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
    val pdfFile = File(dir, "report.pdf").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }

    // 1. Ingest single ACTION_SEND intent
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "image/jpeg"
      putExtra(Intent.EXTRA_STREAM, Uri.fromFile(imgFile))
      putExtra(Intent.EXTRA_TEXT, "নতুন ছবি")
    }
    val singleRes = LxrUniversalShareManager.ingestIntent(ctx, sendIntent)
    assertEquals(1, singleRes.size)
    assertTrue(singleRes.first().isImage)

    // 2. Multi-file queue injects clarification instruction & prevents blind dispatch
    val item1 = SharedInboundItem("sh_1", "sample_photo.jpg", "image/jpeg", imgFile.absolutePath, "Photo 1", 4L)
    val item2 = SharedInboundItem("sh_2", "report.pdf", "application/pdf", pdfFile.absolutePath, "PDF Doc", 4L)
    LxrUniversalShareManager.setItemsForTest(listOf(item1, item2))

    val promptCtx = LxrUniversalShareManager.buildPromptContextBn()
    assertTrue(promptCtx.contains("2টি"))
    assertTrue(promptCtx.contains("আগে জিজ্ঞাসা করো"))

    val askWhich = LxrUniversalShareManager.dispatchSharedMediaToApp(
      context = ctx,
      acc = null,
      targetApp = "whatsapp",
      itemSelector = "",
      confirmed = false,
    )
    assertTrue(askWhich.contains("একাধিক শেয়ার করা ফাইল আছে"))

    // 3. Selecting #2 asks Boss for confirmation before opening share sheet
    val picked = LxrUniversalShareManager.findMatchingItem("2")
    assertEquals(1, picked.size)
    assertEquals("report.pdf", picked.first().displayName)

    val confirmGate = LxrUniversalShareManager.dispatchSharedMediaToApp(
      context = ctx,
      acc = null,
      targetApp = "whatsapp",
      itemSelector = "2",
      confirmed = false,
    )
    assertTrue(confirmGate.contains("নিশ্চিত হচ্ছি"))

    // 4. Outbound FileProvider intent creation produces valid content:// URI & READ permission flag
    val intentRes = LxrUniversalShareManager.createShareIntentForTarget(
      context = ctx,
      itemsToSend = listOf(item1),
      targetAppQuery = "",
      caption = "টেস্ট ক্যাপশন",
    )
    assertTrue("Expected FileProvider intent success: ${intentRes.exceptionOrNull()}", intentRes.isSuccess)
    val outIntent = intentRes.getOrThrow()
    assertEquals(Intent.ACTION_SEND, outIntent.action)
    assertTrue((outIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    @Suppress("DEPRECATION")
    val outUri = outIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
    assertNotNull(outUri)
    assertEquals("${BuildConfig.APPLICATION_ID}.fileprovider", outUri?.authority)
  }

  @Test
  fun aboutPage_removesDynamicSectionsCard() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.60.0").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("about_dynamic_sections_card").fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithTag("Dynamic System Matrix (Sections A–H)").fetchSemanticsNodes().size)
    composeTestRule.onNodeWithText("LxR YouTube Channel & Inbox").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Universal Share Inbox & Dispatch").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun youtubeStudioTab_containsZeroOAuthText_andTwoTabsWorkWithoutCrash() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          YoutubeChannelManagerTabContent(handoff = null)
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("yt_subtab_studio").assertIsDisplayed()
    composeTestRule.onNodeWithTag("yt_subtab_inbox").assertIsDisplayed()
    composeTestRule.onNodeWithTag("yt_google_connect_btn").performScrollTo().assertIsDisplayed()

    val rootNode = composeTestRule.onRoot().fetchSemanticsNode()
    fun collectTexts(node: androidx.compose.ui.semantics.SemanticsNode, out: MutableList<String>) {
      node.config.getOrNull(SemanticsProperties.Text)?.forEach { out.add(it.text) }
      node.children.forEach { collectTexts(it, out) }
    }
    val allTexts = mutableListOf<String>()
    collectTexts(rootNode, allTexts)
    assertTrue(allTexts.any { it.contains("Lxrai306611@gmail.com") })
    allTexts.forEach { txt ->
      assertFalse("YouTube Studio UI must NOT contain OAuth text: $txt", txt.contains("OAuth", ignoreCase = true))
    }

    // Switch to Inbox tab safely without crash
    composeTestRule.onNodeWithTag("yt_subtab_inbox").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("yt_inbox_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("yt_inbox_refresh_btn").assertIsDisplayed()
  }

  @Test
  fun chatDialog_displaysSharedInboundBannerAndClearsSafely() {
    val tmp = File(LxrUniversalShareManager.inboxDir(ctx), "chat_shared.jpg").apply { writeBytes(byteArrayOf(9, 8, 7)) }
    LxrUniversalShareManager.setItemsForTest(
      listOf(SharedInboundItem("sh_chat", "chat_shared.jpg", "image/jpeg", tmp.absolutePath, "শেয়ার টেস্ট", 3L))
    )

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaChatDialog(close = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_shared_inbound_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_clear_shared_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(LxrUniversalShareManager.items.value.isEmpty())
    assertEquals(0, composeTestRule.onAllNodesWithTag("chat_shared_inbound_banner").fetchSemanticsNodes().size)
  }
}
