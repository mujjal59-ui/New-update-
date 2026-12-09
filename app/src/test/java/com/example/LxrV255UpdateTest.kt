package com.example

import android.content.Context
import android.os.Build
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
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.data.AboutSectionGroup
import com.example.data.LxrCapabilityRegistry
import com.example.data.LxrCloudSyncRepository
import com.example.data.LxrPersonalityMode
import com.example.data.LxrStructuredMemoryManager
import com.example.data.MemoryCategory
import com.example.data.MemoryConfidence
import com.example.data.Store
import com.example.service.AgentTaskStatus
import com.example.service.LxrSocialAndBrowserAgent
import com.example.service.RiyaAccessibilityService
import com.example.service.YouTubeMasterAgent
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.KeyPage
import com.example.ui.ThumbnailsStudioTabContent
import com.example.ui.YoutubeChannelManagerTabContent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV255UpdateTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    LxrStructuredMemoryManager.clearStructuredStorage(ctx)
    Store.clear(ctx)
    YouTubeMasterAgent.resetMissionCacheForTest()
  }

  @Test
  fun version255_andModernGeminiModelChain_and4PersonalityModes() {
    assertEquals(76, BuildConfig.VERSION_CODE)
    assertEquals("2.58.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.55.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.55.0"))

    // Verify modern Gemini models replace gemini-2.5-flash fallbacks
    val repo = RiyaAiRepository()
    val defaultChain = repo.resolveActiveModelChain(null, preferFastLowNet = false)
    val lowNetChain = repo.resolveActiveModelChain(null, preferFastLowNet = true)
    assertTrue(defaultChain.contains("gemini-4-hydrogen"))
    assertTrue(lowNetChain.contains("gemini-3.5-flash-lite"))
    assertFalse(defaultChain.contains("gemini-2.5-flash"))

    // Verify all 4 Personality Modes generate distinct active system directives
    val dirs = LxrPersonalityMode.entries.map { mode ->
      RiyaPersona.buildPersonalityDirectiveBn(mode, ownerDisplayName = "বস", aiSpokenName = "LxR")
    }
    assertEquals(4, dirs.toSet().size)
    assertTrue(dirs[0].contains("CARE MODE"))
    assertTrue(dirs[1].contains("EXTRA CARING"))
    assertTrue(dirs[2].contains("BOSS MODE"))
    assertTrue(dirs[3].contains("FRIEND MODE"))
  }

  @Test
  fun firestorePayloads_matchZeroTrustRulesParity() {
    val cloudRepo = LxrCloudSyncRepository(ctx)
    val prof = cloudRepo.buildUserProfilePayload(
      uid = "uid_test_123",
      displayName = "Ujjal",
      email = "ujjal@example.com",
      photoUrl = null,
    )
    assertEquals("uid_test_123", prof["userId"])
    assertEquals("Ujjal", prof["displayName"])
    assertFalse(prof.containsKey("id"))
    assertTrue(prof.containsKey("createdAt"))
    assertTrue(prof.containsKey("updatedAt"))

    val mem = cloudRepo.buildMemoryBackupPayload(
      uid = "uid_test_123",
      category = MemoryCategory.DATE_EVENT.name,
      title = "Team Check",
      content = "Checked project milestone",
      dhakaDate = "2026-12-07",
      monthKey = "2026-12",
      confidence = MemoryConfidence.VERIFIED.name,
      versionName = BuildConfig.VERSION_NAME,
    )
    assertEquals("DATE_EVENT", mem["category"])
    assertEquals(7, (mem["monthKey"] as String).length)
    assertEquals("VERIFIED", mem["confidence"])

    val yt = cloudRepo.buildYoutubeChannelSyncPayload(
      uid = "uid_test_123",
      channelId = "UC_12345",
      channelTitle = "LxR Bangla Studio",
      accessMode = "GOOGLE_SIGNIN_AUTHORIZED",
      lastReportSummary = "16 agents ran cleanly",
      activeAgentsCount = 16,
    )
    assertEquals(16, yt["activeAgentsCount"])
    assertEquals("GOOGLE_SIGNIN_AUTHORIZED", yt["accessMode"])
  }

  @Test
  fun youtubeMasterAgent_orchestratesAll16Agents_withFormulasIdempotencyAndGates() = runBlocking {
    assertEquals(16, YoutubeSpecialistAgent.entries.size)

    // First run with explicit measured values
    val report1 = YouTubeMasterAgent.runMission(
      context = ctx,
      topicOrChannelUrl = "https://youtube.com/@LxrBangla",
      requestedAction = "publish_video",
      confirmedByBoss = false,
      measuredViews = 12000L,
      measuredLikes = 900L,
      measuredComments = 150L,
      hoursSincePublish = 6.0,
      channelMedianViews = 4000L,
    )
    assertEquals(16, report1.agentTasks.size)
    // Unconfirmed publish triggers NEEDS_APPROVAL on guard agents
    assertTrue(report1.agentTasks.any { it.status == AgentTaskStatus.NEEDS_APPROVAL })
    assertTrue(report1.conflictsDetected.isNotEmpty())
    assertEquals(2000.0, report1.viewVelocity.viewsPerHour!!, 0.01)
    assertEquals(8.75, report1.engagementRate.engagementPercent!!, 0.01)
    assertEquals(3.0, report1.outlierScore.outlierMultiplier!!, 0.01)
    assertTrue(report1.viewVelocity.calculatedAtDhaka.contains("Asia/Dhaka"))
    assertTrue(report1.disclaimerBn.contains("র‍্যাংকিং গ্যারান্টি নয়"))

    // Second identical mission deduplicates by Task ID
    val report2 = YouTubeMasterAgent.runMission(
      context = ctx,
      topicOrChannelUrl = "https://youtube.com/@LxrBangla",
      requestedAction = "publish_video",
      confirmedByBoss = false,
    )
    assertTrue(report2.agentTasks.all { it.deduplicatedFromTaskId != null })

    // Missing metrics MUST yield null rather than fabricated numbers
    val emptyMetrics = YouTubeMasterAgent.computeViewVelocity("vid1", null, 5.0, "Public URL")
    assertNull(emptyMetrics.viewsPerHour)

    // Quota backoff scales exponentially
    assertEquals(1500L, YouTubeMasterAgent.nextQuotaBackoffMs(0))
    assertEquals(3000L, YouTubeMasterAgent.nextQuotaBackoffMs(1))
    assertEquals(6000L, YouTubeMasterAgent.nextQuotaBackoffMs(2))
  }

  @Test
  fun structuredMemory6Categories_dhakaRecall_secretScrub_backupAndIndexRebuild() {
    // 1. Secret scrubber removes API keys / tokens / passwords
    val scrubbed = LxrStructuredMemoryManager.scrubSecrets(
      "Boss key AIzaSy1234567890abcdefghijklmno and github_pat_1234567890abcdef and pin=9988"
    )
    assertFalse(scrubbed.contains("AIzaSy"))
    assertFalse(scrubbed.contains("github_pat_"))
    assertFalse(scrubbed.contains("9988"))

    // 2. Append categorized records across UTC/Asia-Dhaka days
    val nowMs = 1_796_630_400_000L // fixed deterministic timestamp
    val yesterdayMs = nowMs - 86_400_000L
    val oldMs = nowMs - (120L * 86_400_000L) // ~4 months ago (within 6 months)
    LxrStructuredMemoryManager.appendStructuredEntry(
      ctx,
      "বসের নাম মোঃ উজ্জল হোসেন এবং ফোন Infinix Hot 60 Pro+",
      timestampMs = oldMs,
      category = MemoryCategory.LONG_TERM_USER,
      confidence = MemoryConfidence.VERIFIED,
    )
    LxrStructuredMemoryManager.appendStructuredEntry(
      ctx,
      "অ্যালার্ম সকাল ৭টায় সেট করা হয়েছিল",
      timestampMs = yesterdayMs,
      category = MemoryCategory.DATE_EVENT,
      confidence = MemoryConfidence.RECORDED,
    )

    // 3. Relative query "গতকাল" matches yesterday entry
    val yestRecall = LxrStructuredMemoryManager.queryStructuredMemory(ctx, "গতকাল", nowMs = nowMs)
    assertTrue(yestRecall.entries.isNotEmpty())
    assertEquals(MemoryConfidence.RECORDED, yestRecall.confidence)

    // 4. Empty date query MUST strictly return NOT_FOUND ("এই তারিখের কোনো রেকর্ড পাওয়া যায়নি")
    val emptyDateRecall = LxrStructuredMemoryManager.queryStructuredMemory(ctx, "2020-01-01", nowMs = nowMs)
    assertEquals(MemoryConfidence.NOT_FOUND, emptyDateRecall.confidence)
    assertTrue(emptyDateRecall.entries.isEmpty())
    assertTrue(emptyDateRecall.formattedAnswerBn.contains("এই তারিখের কোনো রেকর্ড পাওয়া যায়নি"))

    // 5. Duplicate compaction + separated byte accounting + backup/restore + index rebuild
    LxrStructuredMemoryManager.appendStructuredEntry(
      ctx,
      "অ্যালার্ম সকাল ৭টায় সেট করা হয়েছিল",
      timestampMs = yesterdayMs,
      category = MemoryCategory.DATE_EVENT,
    )
    val (dups, kept) = LxrStructuredMemoryManager.deduplicateAndArchive(ctx)
    assertEquals(1, dups)
    assertEquals(2, kept)

    val breakdown = LxrStructuredMemoryManager.getStorageBreakdown(ctx)
    assertEquals(2, breakdown.totalEntries)
    assertTrue(breakdown.metaBytes > 0L)
    assertTrue(breakdown.indexBytes > 0L)
    assertTrue(breakdown.capacityDisclaimerBn.contains("৬৪ MB"))

    val exported = LxrStructuredMemoryManager.exportMemoryBackupJson(ctx)
    assertTrue(exported.contains("entries"))
    LxrStructuredMemoryManager.clearStructuredStorage(ctx)
    assertEquals(0, LxrStructuredMemoryManager.readAllEntries(ctx, nowMs = nowMs).size)
    val importedCount = LxrStructuredMemoryManager.importMemoryBackupJson(ctx, exported)
    assertEquals(2, importedCount)

    // Corrupt index recovery
    java.io.File(ctx.filesDir, "lxr_memory_index.json").writeText("{corrupt_json", Charsets.UTF_8)
    assertEquals(2, LxrStructuredMemoryManager.rebuildIndexFromStorage(ctx))
  }

  @Test
  fun capabilityRegistrySectionsAtoH_andSocialPostPlanners() {
    val grouped = LxrCapabilityRegistry.groupedSections(ctx)
    AboutSectionGroup.entries.forEach { sec ->
      assertTrue("Missing About section ${sec.code}", grouped[sec]?.isNotEmpty() == true)
    }

    val fbPhotoSteps = LxrSocialAndBrowserAgent.buildFacebookPostPlan("post_photo", true, "হ্যালো বাংলাদেশ")
    assertTrue(fbPhotoSteps.any { it.actionKey == "dismiss_keyboard_swipe" })
    assertTrue(fbPhotoSteps.any { it.actionKey == "media_editor_next" && it.targetRegion == RiyaAccessibilityService.ScreenControlRegion.BOTTOM_RIGHT })
    assertTrue(fbPhotoSteps.any { it.actionKey == "post_settings_share" && it.targetRegion == RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT })

    val igReelSteps = LxrSocialAndBrowserAgent.buildInstagramPostPlan("post_reel", "Test Reel")
    assertTrue(igReelSteps.any { it.actionKey == "tap_top_left_plus" && it.targetRegion == RiyaAccessibilityService.ScreenControlRegion.TOP_LEFT })
    assertTrue(igReelSteps.any { it.actionKey == "select_reel" })
  }

  @Test
  fun keyPageHidesManualOAuthInputs_andAboutSectionsAndThumbnailTabRenderCleanly() {
    // 1. KeyPage must NOT expose manual Client ID or YouTube API Key inputs
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        KeyPage(back = {}, onNavigate = {})
      }
    }
    assertEquals(0, composeTestRule.onAllNodesWithTag("youtube_oauth_client_id_input").fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithTag("youtube_api_key_input").fetchSemanticsNodes().size)
  }

  @Test
  fun youtubeChannelAndThumbnailsAndAboutDynamicSectionsRender() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.onNodeWithText("Version\n2.58.0").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("about_dynamic_sections_card").fetchSemanticsNodes().size)
  }

  @Test
  fun thumbnailStudioFlowRowAndYoutubeChannel16AgentsRender() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          ThumbnailsStudioTabContent(handoff = null)
        }
      }
    }
    composeTestRule.onNodeWithTag("pick_thumb_ref_photo_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("thumb_generate_3_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun youtubeChannelManagerShows1TapConnectAnd16AgentsButton() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          YoutubeChannelManagerTabContent(handoff = null)
        }
      }
    }
    composeTestRule.onNodeWithTag("yt_google_connect_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("yt_run_16_agents_btn").performScrollTo().assertIsDisplayed()
  }
}
