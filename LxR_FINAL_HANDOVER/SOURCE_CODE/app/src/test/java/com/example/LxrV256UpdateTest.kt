package com.example

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ai.AppCheckFailureCategory
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.ai.classifyAppCheckException
import com.example.ai.inspectLocalAppCheckState
import com.example.ai.isAppCheckErrorMessage
import com.example.ai.verifyAppCheckTokenOnce
import com.example.data.LxrOptionType
import com.example.data.LxrStructuredMemoryManager
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AgentDomainPool
import com.example.service.ChannelMonitorConfig
import com.example.service.DiscoveredYoutubeChannel
import com.example.service.LxrAgentCode
import com.example.service.LxrAgentSeparationRegistry
import com.example.service.LxrAutonomousOrchestrator
import com.example.service.LxrResearchEngine
import com.example.service.LxrYoutubeChannelEngine
import com.example.service.MonitorMode
import com.example.service.MonitorRunState
import com.example.service.OAuthTokenStore
import com.example.service.TaskRoutingDomain
import com.example.service.YouTubeMasterAgent
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.KeyPage
import com.example.ui.LxrVoiceModelPopupDialog
import com.example.ui.RiyaChatDialog
import com.example.video.ProductionSettings
import com.example.video.SampledFrameStats
import com.example.video.ThumbnailEngineChoice
import com.example.video.ThumbnailExportFormat
import com.example.video.ThumbnailGeneratorEngine
import com.example.video.ThumbnailStylePreset
import com.example.video.VideoProductionMode
import com.example.video.VideoTaxonomyCategory
import com.example.video.VideoType
import com.example.video.VideoUnderstandingAnalyzer
import java.io.File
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
class LxrV256UpdateTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    OAuthTokenStore.clear(ctx)
    LxrStructuredMemoryManager.clearStructuredStorage(ctx)
    Store.clear(ctx)
    YouTubeMasterAgent.resetMissionCacheForTest()
    RiyaState.jarvisModeActive.value = false
    RiyaState.thinkingModeEnabled.value = false
    RiyaState.liveModelId.value = Store.DEFAULT_LIVE_MODEL
    RiyaState.extraCriticalModelId.value = Store.DEFAULT_EXTRA_CRITICAL_MODEL
    RiyaState.currentSelectionId.value = Store.DEFAULT_LIVE_MODEL
    File(ctx.filesDir, "last_crash.txt").delete()
  }

  @Test
  fun version256_metadataAndAppCheckDiagnosticSeparation() {
    assertEquals(80, BuildConfig.VERSION_CODE)
    assertEquals("2.62.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.60.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.60.0"))

    // Verify Firebase App Check diagnostics are strictly separated from YouTube OAuth
    assertTrue(isAppCheckErrorMessage("App Check token is invalid (403)"))
    assertTrue(isAppCheckErrorMessage("X-Firebase-AppCheck attestation failed"))
    assertFalse(isAppCheckErrorMessage("YouTube OAuth invalid_grant expired token"))

    assertEquals(
      AppCheckFailureCategory.INVALID_OR_UNREGISTERED_TOKEN,
      classifyAppCheckException(IllegalStateException("Error returned from API. code: 403 App attestation failed")),
    )
    assertEquals(
      AppCheckFailureCategory.NETWORK_OR_TIMEOUT,
      classifyAppCheckException(IllegalStateException("Request timed out unable to resolve host")),
    )
    assertEquals(
      AppCheckFailureCategory.PROVIDER_NOT_INSTALLED,
      classifyAppCheckException(IllegalStateException("No AppCheckProvider installed")),
    )

    val localDiag = inspectLocalAppCheckState(ctx)
    if (!localDiag.hasPlayServicesOrGoogleConfig) {
      assertEquals(AppCheckFailureCategory.MISSING_APP_CONFIG, localDiag.failureCategory)
      assertTrue(localDiag.userMessageBn.contains("YouTube চ্যানেল সংযোগ সমস্যা নয়"))
      assertFalse(localDiag.userMessageBn.contains("OAuth", ignoreCase = true))
    }

    runBlocking {
      val preflight = verifyAppCheckTokenOnce(ctx)
      if (!preflight.isValid) {
        assertTrue(preflight.userMessageBn.contains("YouTube চ্যানেল সংযোগ সমস্যা নয়"))
        assertFalse(preflight.userMessageBn.contains("OAuth", ignoreCase = true))
      }
    }
  }

  @Test
  fun aboutPage_crashRecoveryCardRendersAndClearsLastCrashFile() {
    val crashFile = File(ctx.filesDir, "last_crash.txt")
    crashFile.writeText("Sample crash stacktrace line 1\nNullPointerException at Test:42")
    assertTrue(crashFile.exists())

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.onNodeWithText("Version\n2.62.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_last_crash_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_clear_crash_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertFalse(crashFile.exists())
  }

  @Test
  fun agentSeparationRegistry_strict15GeneralVs16YoutubeAndRouting() {
    val sep = LxrAgentSeparationRegistry.validateNoCollisionsAndSeparation()
    assertTrue(sep.summaryBn, sep.valid)
    assertEquals(15, sep.generalCount)
    assertEquals(16, sep.youtubeCount)
    assertEquals(0, sep.collidingCodes.size)
    assertEquals(15, LxrAgentCode.entries.size)
    assertEquals(16, YoutubeSpecialistAgent.entries.size)

    // Ambiguous 16th/orchestration verification
    val ytSep = YouTubeMasterAgent.verifySeparationFromGeneralAgents()
    assertTrue(ytSep)

    // Domain routing: General-only vs YouTube-only vs Ambiguous (1 clarification)
    val genDecision = LxrAutonomousOrchestrator.routeTaskDomain("Kotlin Compose স্ক্রিন বাগ ফিক্স করো")
    assertEquals(TaskRoutingDomain.GENERAL_ONLY, genDecision.domain)
    assertEquals(AgentDomainPool.GENERAL_15, genDecision.delegatePool)
    assertNull(genDecision.clarificationQuestionBn)

    val ytDecision = LxrAutonomousOrchestrator.routeTaskDomain("YouTube চ্যানেলের CTR ও Thumbnail অ্যানালাইসিস করো")
    assertEquals(TaskRoutingDomain.YOUTUBE_ONLY, ytDecision.domain)
    assertEquals(AgentDomainPool.YOUTUBE_16, ytDecision.delegatePool)
    assertNull(ytDecision.clarificationQuestionBn)

    val ambDecision = LxrAutonomousOrchestrator.routeTaskDomain("YouTube channel নিয়ে Python স্ক্রিপ্ট বানাও")
    assertEquals(TaskRoutingDomain.AMBIGUOUS_ASK_ONE_QUESTION, ambDecision.domain)
    assertNotNull(ambDecision.clarificationQuestionBn)
  }

  @Test
  fun youtubeOAuthMultiChannelTruthMatrix_confirmGuards_andHonestMonitor() {
    // 1. Disconnected Truth Matrix has 9 explicit rows and non-null disabled reasons
    val disconnectedMatrix = LxrYoutubeChannelEngine.buildConnectionTruthMatrix(ctx)
    assertEquals(9, disconnectedMatrix.rows.size)
    assertFalse(disconnectedMatrix.rows.first { it.id == "youtube_oauth" }.granted)
    assertTrue(disconnectedMatrix.rows.first { it.id == "public_rss" }.granted)
    assertTrue(
      disconnectedMatrix.rows.first { it.id == "firebase_app_check" }.statusTextBn.contains("YouTube সংযোগ")
    )

    val disconnectedReasons = LxrYoutubeChannelEngine.evaluateActionDisabledReasons(ctx, "")
    assertNotNull(disconnectedReasons.uploadDisabledReasonBn)
    assertNotNull(disconnectedReasons.analyticsDisabledReasonBn)
    assertNotNull(disconnectedReasons.replyDisabledReasonBn)
    assertNotNull(disconnectedReasons.metadataDisabledReasonBn)

    // 2. Honest Monitor: PRIVATE_OWNER_MONITOR without OAuth must stay PAUSED_AUTH_REQUIRED
    val monitorDenied =
      LxrYoutubeChannelEngine.configureChannelMonitor(
        ctx,
        ChannelMonitorConfig(
          enabled = true,
          runState = MonitorRunState.RUNNING,
          mode = MonitorMode.PRIVATE_OWNER_MONITOR,
          intervalMinutes = 60,
        ),
      )
    assertEquals(MonitorRunState.PAUSED_AUTH_REQUIRED, monitorDenied.runState)
    assertFalse(monitorDenied.realJobScheduled)

    // 3. Multi-channel OAuth discovery & cache invalidation on channel switch
    OAuthTokenStore.saveTokens(
      context = ctx,
      accessToken = "ya29.test_access_token",
      refreshToken = "1//test_refresh_token",
      expiresInSec = 3600L,
      scopes = LxrYoutubeChannelEngine.LEAST_PRIVILEGE_SCOPES,
      channelId = "UC_CH_A",
      channelTitle = "Tech Bangla A",
    )
    OAuthTokenStore.saveDiscoveredChannels(
      ctx,
      listOf(
        DiscoveredYoutubeChannel("UC_CH_A", "Tech Bangla A", "@techbanglaA", "12000"),
        DiscoveredYoutubeChannel("UC_CH_B", "Motion Graphics B", "@motiongraphicsB", "45000"),
      ),
    )
    val discovered = OAuthTokenStore.getDiscoveredChannels(ctx)
    assertEquals(2, discovered.size)
    val verBefore = OAuthTokenStore.getChannelCacheVersion(ctx)
    val switched = OAuthTokenStore.selectActiveChannel(ctx, "UC_CH_B")
    assertNotNull(switched)
    assertEquals("Motion Graphics B", switched?.title)
    assertTrue(OAuthTokenStore.getChannelCacheVersion(ctx) > verBefore)
    assertEquals("UC_CH_B", OAuthTokenStore.getStatus(ctx).channelId)

    // 4. Studio-only unsupported disclosures & confirmation + channel mismatch guards
    assertTrue(LxrYoutubeChannelEngine.UNSUPPORTED_STUDIO_ONLY_FEATURES_BN.size >= 3)
    runBlocking {
      val noConfirmMeta =
        LxrYoutubeChannelEngine.updateVideoMetadataAndPrivacy(
          context = ctx,
          videoId = "vid123",
          title = "Test",
          description = "Desc",
          tags = listOf("lxr"),
          privacyStatus = "private",
          confirmedByUser = false,
          expectedChannelId = "UC_CH_B",
        )
      assertFalse(noConfirmMeta.succeeded)

      val mismatchReply =
        LxrYoutubeChannelEngine.replyToComment(
          context = ctx,
          parentCommentId = "cmt1",
          replyText = "Thanks!",
          confirmedByUser = true,
          expectedChannelId = "UC_DIFFERENT_CHANNEL",
        )
      assertFalse(mismatchReply.succeeded)
      assertTrue(mismatchReply.messageBn.contains("অমিল"))
    }
  }

  @Test
  fun videoUnderstanding_detectsNonHumanInfographic_guardsBlankFrames_andGroundsThumbnailAndSeo() {
    // 1. Non-human motion graphics infographic metrics (faceCount = 0)
    val infographicRes =
      VideoUnderstandingAnalyzer.analyzeSampledFramesMetrics(
        SampledFrameStats(
          frameCount = 5,
          blankOrUniformCount = 0,
          faceCount = 0,
          chartOrBarDensity = 0.84f,
          textBlockDensity = 0.72f,
          geometricEdgeDensity = 0.76f,
          backgroundUniformity = 0.68f,
        ),
        topicHint = "Bangladesh GDP Chart Motion Graphics Explainer",
      )
    assertEquals(VideoTaxonomyCategory.ANIMATED_INFOGRAPHIC, infographicRes.category)
    assertTrue(infographicRes.isNonHumanInfographic)
    assertEquals(0, infographicRes.humanFacesDetected)
    assertFalse(infographicRes.needsUserReview)

    // 2. Prompt/settings classification for EXPLAINER / MOTION_GRAPHICS
    val promptRes =
      VideoUnderstandingAnalyzer.classifyFromPromptAndSettings(
        prompt = "AI Statistics Chart Animation Infographic",
        videoType = VideoType.MOTION_GRAPHICS,
        settings = ProductionSettings(productionMode = VideoProductionMode.MOTION_GRAPHICS),
      )
    assertEquals(VideoTaxonomyCategory.ANIMATED_INFOGRAPHIC, promptRes.category)
    assertTrue(promptRes.isNonHumanInfographic)

    // 3. Blank frame guard triggers NEEDS_USER_REVIEW rather than hallucinating
    val blankRes =
      VideoUnderstandingAnalyzer.analyzeSampledFramesMetrics(
        SampledFrameStats(frameCount = 4, blankOrUniformCount = 4)
      )
    assertEquals(VideoTaxonomyCategory.NEEDS_USER_REVIEW, blankRes.category)
    assertTrue(blankRes.needsUserReview)

    // 4. Local Thumbnail generation in non-human infographic mode suppresses faces & produces 1280x720 <=2MB
    runBlocking {
      val batch =
        ThumbnailGeneratorEngine.generateThreeThumbnails(
          context = ctx,
          topicOrTitle = "ডাটা চার্ট ইনফোগ্রাফিক অ্যানিমেশন",
          stylePreset = ThumbnailStylePreset.EDUCATIONAL_CLEAN,
          engineChoice = ThumbnailEngineChoice.LOCAL_STUDIO_COMPOSER,
          exportFormat = ThumbnailExportFormat.JPEG,
          nonHumanInfographicMode = true,
        )
      assertTrue(batch.succeeded)
      assertEquals(3, batch.concepts.size)
      batch.concepts.forEach { concept ->
        assertEquals(1280, concept.width)
        assertEquals(720, concept.height)
        assertTrue(concept.youtubeCompliant)
        assertTrue(
          concept.visualPrompt.contains("ZERO human faces", ignoreCase = true) ||
            concept.visualPrompt.contains("NO human face", ignoreCase = true)
        )
      }
    }

    // 5. YouTube SEO honors nonHumanInfographic without hallucinating presenter portrait prompts
    val seo =
      LxrResearchEngine.generateYoutubeSeoPackage(
        context = ctx,
        topic = "ডাটা চার্ট ইনফোগ্রাফিক এক্সপ্লেইনার",
        videoAnalysisContext = infographicRes.toDisplaySummaryBn(),
        nonHumanInfographic = true,
      )
    assertTrue(seo.searchIntentBn.contains("মানব মুখ ছাড়াই"))
    assertTrue(seo.thumbnailPrompt.contains("NO human face", ignoreCase = true))
  }

  @Test
  fun jarvisMode_dualModelRouting_andImmediateResetOnStandardModelSelection() {
    // Verify 5 options exist in LXR_OPTIONS including jarvis-mode
    assertEquals(5, Store.LXR_OPTIONS.size)
    val jarvisOpt = Store.LXR_OPTIONS.first { it.id == Store.JARVIS_OPTION_ID }
    assertEquals(LxrOptionType.JARVIS_DUAL, jarvisOpt.type)
    assertEquals("gemini-3.8-live", jarvisOpt.liveModelId)
    assertEquals("gemini-3.8-flash", jarvisOpt.heavyModelId)

    // Activate JARVIS Mode
    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    assertTrue(Store.isJarvisModeActive(ctx))
    assertTrue(RiyaState.jarvisModeActive.value)

    val voiceCfg = Store.resolveExecutionConfig(ctx, taskType = "voice")
    assertTrue(voiceCfg.jarvisModeActive)
    assertEquals("gemini-3.8-live", voiceCfg.liveVoiceModelId)
    assertTrue(voiceCfg.activeSystemPrompt.contains("JARVIS"))

    for (heavyTask in listOf("code", "reasoning", "risk-check", "architecture", "planning")) {
      val cfg = Store.resolveExecutionConfig(ctx, taskType = heavyTask)
      assertTrue("Heavy task $heavyTask should keep JARVIS active", cfg.jarvisModeActive)
      assertEquals("gemini-3.8-flash", cfg.heavyTaskModelId)
    }

    val repo = RiyaAiRepository()
    val jarvisChain = repo.resolveActiveModelChain(ctx, preferFastLowNet = false)
    assertEquals("gemini-3.8-flash", jarvisChain.first())

    // Switching to ANY standard option MUST immediately reset jarvisModeActive = false
    val standardTargets = listOf(
      "gemini-3.8-live",
      "gemini-3.1-flash-live-preview",
      "gemini-2.5-flash-native-audio-preview-12-2025",
      "gemini-3.8-flash",
    )
    for (target in standardTargets) {
      Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
      assertTrue(Store.isJarvisModeActive(ctx))

      val resetCfg = Store.setLxRSelection(ctx, target)
      assertFalse("Target $target must clear jarvisModeActive", Store.isJarvisModeActive(ctx))
      assertFalse(RiyaState.jarvisModeActive.value)
      assertFalse(resetCfg.jarvisModeActive)
      assertEquals("", resetCfg.activeSystemPrompt)
    }

    // Also test Voice Model Popup Dialog UI selection + immediate reset on clicking a standard row
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LxrVoiceModelPopupDialog(
          activeModelId = Store.model(ctx),
          onSelectModel = {},
          onDismiss = {},
        )
      }
    }
    composeTestRule.onNodeWithTag("voice_model_jarvis_option").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(Store.isJarvisModeActive(ctx))

    composeTestRule.onNodeWithTag("voice_model_option_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertFalse(Store.isJarvisModeActive(ctx))
    assertEquals("gemini-3.1-flash-live-preview", Store.model(ctx))
  }

  @Test
  fun keyPage_jarvisChipTogglesAndResetsOnThinking() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        KeyPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.onNodeWithTag("key_jarvis_mode_chip").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(Store.isJarvisModeActive(ctx))

    composeTestRule.onNodeWithTag("key_38_thinking_chip").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertFalse(Store.isJarvisModeActive(ctx))
  }

  @Test
  fun chatDialog_jarvisChipTogglesAndResetsOnStandardModel() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaChatDialog(close = {})
      }
    }
    composeTestRule.onNodeWithTag("chat_jarvis_mode_chip").performClick()
    composeTestRule.waitForIdle()
    assertTrue(Store.isJarvisModeActive(ctx))
    assertEquals(1, composeTestRule.onAllNodesWithTag("chat_jarvis_mode_chip").fetchSemanticsNodes().size)

    composeTestRule.onNodeWithText("3.1 Live").performClick()
    composeTestRule.waitForIdle()
    assertFalse(Store.isJarvisModeActive(ctx))
  }
}
