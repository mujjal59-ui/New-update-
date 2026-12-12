package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.LxrStructuredMemoryManager
import com.example.data.ReplyDelayOption
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.ActivationClassification
import com.example.service.AgentDomainPool
import com.example.service.BrainPipelineStage
import com.example.service.CognitiveRouteAction
import com.example.service.LxrAgentCode
import com.example.service.LxrAgentSeparationRegistry
import com.example.service.LxrAppDiscoveryEngine
import com.example.service.LxrBackgroundTaskManager
import com.example.service.LxrBackgroundTaskStatus
import com.example.service.LxrBlockerCategory
import com.example.service.LxrCapabilityInspector
import com.example.service.LxrCognitiveBrain
import com.example.service.LxrCognitiveTaskState
import com.example.service.LxrIdempotencyGuard
import com.example.service.LxrVoiceStartupTracer
import com.example.service.VoiceStartMode
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import java.io.File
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
@Config(sdk = [android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV260UpdateTest {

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
    File(ctx.filesDir, "memory.txt").delete()
    File(ctx.filesDir, "lxr_memory_records.jsonl").delete()
    File(ctx.filesDir, "lxr_memory_index.json").delete()
    File(ctx.filesDir, "lxr_memory_summary.json").delete()
    File(ctx.filesDir, "lxr_activity_history.json").delete()
    Store.clear(ctx)
    LxrVoiceStartupTracer.resetForTesting()
    LxrIdempotencyGuard.clearForTesting()
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
    RiyaState.jarvisModeActive.value = false
  }

  @After
  fun tearDown() {
    LxrVoiceStartupTracer.clockProvider = { android.os.SystemClock.elapsedRealtime() }
    LxrVoiceStartupTracer.resetForTesting()
    LxrIdempotencyGuard.clearForTesting()
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
    Store.clear(ctx)
  }

  @Test
  fun version260_metadata_preservesApplicationId_andAgentSeparation() {
    assertEquals(80, BuildConfig.VERSION_CODE)
    assertEquals("2.62.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertEquals("2.60.0", LxrAgentSeparationRegistry.REGISTRY_VERSION)
    assertTrue(RiyaPersona.TEXT.contains("v2.60.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.60.0"))

    val sep = LxrAgentSeparationRegistry.validateNoCollisionsAndSeparation()
    assertTrue(sep.valid)
    assertEquals(15, LxrAgentCode.entries.size)
    assertEquals(16, YoutubeSpecialistAgent.entries.size)
    assertEquals(0, sep.collidingCodes.size)
  }

  @Test
  fun voiceStartupTracer_tracksT0ToT8AcrossModes_andEnforcesPriyaTimings() {
    var fakeClock = 10_000L
    LxrVoiceStartupTracer.clockProvider = { fakeClock }

    // Default Instant delay must be strictly 0ms
    assertEquals(0L, ReplyDelayOption.INSTANT.voiceDelayMs)
    assertEquals(ReplyDelayOption.INSTANT, Store.replyDelayOption(ctx))

    for (mode in VoiceStartMode.entries) {
      LxrVoiceStartupTracer.beginSession(
        tag = "test_${mode.name}",
        mode = mode,
        replyDelayConfiguredMs = ReplyDelayOption.INSTANT.voiceDelayMs,
        pingIntervalSec = 10L,
        chunkBytes = 1600,
        recMinBytes = 6400,
        trackMultiplier = 4,
        reconnectDelayMs = 1_000L,
      )
      fakeClock += 35L
      LxrVoiceStartupTracer.markT1AudioRouteReady()
      fakeClock += 120L
      LxrVoiceStartupTracer.markT2WsSetupComplete()
      fakeClock += 15L
      LxrVoiceStartupTracer.markT3MicStarted()
      fakeClock += 90L
      LxrVoiceStartupTracer.markT4FirstMicFrame()
      fakeClock += 10L
      LxrVoiceStartupTracer.markT5FirstWsAudioSent()
      fakeClock += 240L
      LxrVoiceStartupTracer.markT6FirstModelResponse()
      fakeClock += 2L
      LxrVoiceStartupTracer.markT7QueueEnd()
      fakeClock += 18L
      LxrVoiceStartupTracer.markT8FirstAudiblePlayback()
    }

    val latest = LxrVoiceStartupTracer.latestSnapshot()
    assertTrue(latest.isPriyaTimingCompliant())
    assertEquals(35L, latest.t1AudioRouteMs - latest.t0MicTapMs)
    assertEquals(155L, latest.tapToWsReadyMs)
    assertEquals(170L, latest.tapToMicListeningMs)
    assertEquals(270L, latest.tapToFirstAudioSentMs)
    assertEquals(510L, latest.tapToFirstModelRespMs)
    assertEquals(530L, latest.tapToFirstAudibleMs)
    val report = latest.toReportBn()
    assertFalse(report.contains("16ms", ignoreCase = true))
    assertEquals(5, LxrVoiceStartupTracer.recentHistory(5).size)
  }

  @Test
  fun memoryDigestAndAppSummaryCache_stayFastAndPreserve64MiBCap() {
    assertEquals(64L * 1024L * 1024L, Store.CAP)
    assertEquals(180, Store.RETENTION_DAYS)

    val base = 1_765_350_000_000L
    repeat(120) { i ->
      Store.rememberAt(ctx, "Boss: টেস্ট এন্ট্রি নম্বর $i", base + i * 1_000L)
    }
    val digest = Store.build180DayDigest(ctx, maxChars = 600, nowMs = base + 200_000L)
    assertTrue(digest.isNotBlank())
    assertTrue(digest.length <= 700)
    assertTrue(digest.contains("119"))

    val firstApps = LxrAppDiscoveryEngine.getCachedOrBuildInstalledAppsSummaryForPrompt(ctx, maxNames = 72)
    val secondApps = LxrAppDiscoveryEngine.getCachedOrBuildInstalledAppsSummaryForPrompt(ctx, maxNames = 72)
    assertEquals(firstApps, secondApps)
  }

  @Test
  fun openingPolicy_playsGreetingOnceOnFirstEverActivation_andOpensAtZeroMsLater() {
    // 1. First-ever activation
    val first = LxrCognitiveBrain.classifyActivationAndOpening(ctx, nowMs = 1_765_350_000_000L)
    assertEquals(ActivationClassification.FIRST_EVER_ACTIVATION, first.classification)
    assertTrue(first.shouldSpeakOpeningGreeting)
    assertTrue(first.markFirstEverCompleted)
    assertEquals(Store.MIC_TAP_GREETING_BN, first.greetingTextBn)
    assertTrue(first.cancellableByBossSpeech)

    // Persist completion
    Store.setCompletedFirstEverVoiceGreeting(ctx, true)
    val tEnd = 1_765_350_000_000L
    Store.setLastVoiceSessionEndedAtMs(ctx, tEnd)
    Store.setLastVoiceConversationSummary(ctx, "ইউটিউব চ্যানেল স্ট্যাটাস দেখা")

    // 2. Recent return (10 min later) -> NO greeting replay, 0ms instant listen
    val recent = LxrCognitiveBrain.classifyActivationAndOpening(ctx, nowMs = tEnd + 600_000L)
    assertEquals(ActivationClassification.RECENT_RETURN, recent.classification)
    assertFalse(recent.shouldSpeakOpeningGreeting)
    assertTrue(recent.silentMicReadyImmediately)
    assertEquals("", recent.greetingTextBn)

    // 3. Long gap return (5 hours later) -> still NO forced greeting replay
    val longGap = LxrCognitiveBrain.classifyActivationAndOpening(ctx, nowMs = tEnd + 5 * 3_600_000L)
    assertEquals(ActivationClassification.LONG_GAP_RETURN, longGap.classification)
    assertFalse(longGap.shouldSpeakOpeningGreeting)
    assertTrue(longGap.silentMicReadyImmediately)

    // 4. App restart return -> POST_APP_RESTART
    val postRestart = LxrCognitiveBrain.classifyActivationAndOpening(
      ctx,
      nowMs = tEnd + 300_000L,
      appProcessRestarted = true,
    )
    assertEquals(ActivationClassification.POST_APP_RESTART, postRestart.classification)
    assertFalse(postRestart.shouldSpeakOpeningGreeting)

    // 5. Active unfinished task -> CONTEXT_CONTINUATION
    LxrBackgroundTaskManager.enqueueBackgroundTask(
      ctx = ctx,
      command = "ইউটিউব অ্যানালিটিক্স রিপোর্ট",
      targetApp = "YouTube Studio",
      operation = "রিপোর্ট সংগ্রহ",
      scheduleOsJob = false,
    ) { "চলছে" to emptyList() }
    val withTask = LxrCognitiveBrain.classifyActivationAndOpening(ctx, nowMs = tEnd + 30_000L)
    assertEquals(ActivationClassification.CONTEXT_CONTINUATION, withTask.classification)
    assertFalse(withTask.shouldSpeakOpeningGreeting)
    assertTrue(withTask.contextDirectiveHintBn.contains("ইউটিউব অ্যানালিটিক্স"))
  }

  @Test
  fun realtimeConversationTimeline_tracksUtcAndDhaka_andPrioritizesNewestTurn() {
    val olderMs = 1_765_300_000_000L
    val newerMs = olderMs + 3_600_000L
    val eOld =
      LxrStructuredMemoryManager.appendConversationTurn(
        context = ctx,
        speaker = "USER",
        text = "বস: পুরনো কথা নিয়ে আলোচনা হয়েছিল",
        conversationId = "conv_1",
        sessionId = "sess_1",
        startTimestampMs = olderMs - 5_000L,
        endTimestampMs = olderMs,
      )
    val eNew =
      LxrStructuredMemoryManager.appendConversationTurn(
        context = ctx,
        speaker = "USER",
        text = "বস: নতুন টপিক ভয়েস স্পিড ফিক্স",
        conversationId = "conv_2",
        sessionId = "sess_2",
        startTimestampMs = newerMs - 4_000L,
        endTimestampMs = newerMs,
      )
    assertNotNull(eOld)
    assertNotNull(eNew)
    assertEquals("USER", eNew!!.speaker)
    assertTrue(eNew.utcTimestampIso.endsWith("Z"))
    assertTrue(eNew.monotonicSeq > eOld!!.monotonicSeq)

    val timeline = LxrStructuredMemoryManager.queryLatestConversationTimeline(ctx, limit = 5, nowMs = newerMs + 10_000L)
    val idxNew = timeline.indexOf("নতুন টপিক ভয়েস স্পিড ফিক্স")
    val idxOld = timeline.indexOf("পুরনো কথা নিয়ে আলোচনা হয়েছিল")
    assertTrue("Expected newest conversation first", idxNew in 0 until idxOld)

    val cog = LxrCognitiveBrain.analyzeRequest(ctx, "সর্বশেষ কখন কথা হয়েছিল?", nowMs = newerMs + 10_000L)
    assertNotNull(cog.timelineAnswerHintBn)
    assertTrue(cog.timelineAnswerHintBn!!.contains("নতুন টপিক ভয়েস স্পিড ফিক্স"))
  }

  @Test
  fun cognitiveBrainV2_smartClarificationDelegationConflictNoiseResumeAndIdempotency() {
    // 1. Missing thumbnail topic -> 1 clear Bengali question, 16 YouTube pool
    val thumbNoTopic = LxrCognitiveBrain.analyzeRequest(ctx, "ইউটিউবের জন্য একটা থাম্বনেইল বানাও")
    assertTrue(thumbNoTopic.needsClarification)
    assertEquals(CognitiveRouteAction.ASK_ONE_CLARIFICATION, thumbNoTopic.routeAction)
    assertEquals(AgentDomainPool.YOUTUBE_16, thumbNoTopic.domainPool)
    assertTrue(thumbNoTopic.clarificationQuestionBn!!.contains("কোন ভিডিও বা টপিকের"))
    assertFalse(thumbNoTopic.clarificationQuestionBn!!.contains("**"))

    // 2. Same request when context already has video topic -> NO repeat question
    val thumbWithCtx = LxrCognitiveBrain.analyzeRequest(
      ctx = ctx,
      rawInput = "ইউটিউবের জন্য একটা থাম্বনেইল বানাও",
      memoryContext = "আগের কথা: ভিডিও টপিক: অ্যান্ড্রয়েড এআই অ্যাপ টিউটোরিয়াল",
    )
    assertFalse(thumbWithCtx.needsClarification)
    assertEquals(CognitiveRouteAction.DIRECT_EXECUTE, thumbWithCtx.routeAction)

    // 3. Boss says "তুমি নিজেই সিদ্ধান্ত নাও" -> smart assumptions without stalling
    val delegated = LxrCognitiveBrain.analyzeRequest(ctx, "তুমি নিজেই সিদ্ধান্ত নাও, একটা থাম্বনেইল বানাও")
    assertFalse(delegated.needsClarification)
    assertEquals(CognitiveRouteAction.DELEGATE_BY_BOSS_CHOICE, delegated.routeAction)
    assertNotNull(delegated.inferredAssumptionsBn)

    // 4. Ambiguous pronoun message -> 1 clarification, General 15 pool
    val ambigMsg = LxrCognitiveBrain.analyzeRequest(ctx, "ওকে একটা মেসেজ পাঠাও")
    assertTrue(ambigMsg.needsClarification)
    assertEquals(CognitiveRouteAction.ASK_ONE_CLARIFICATION, ambigMsg.routeAction)
    assertEquals(AgentDomainPool.GENERAL_15, ambigMsg.domainPool)

    // 5. Conflicting instruction -> conflict resolution prompt
    val conflict = LxrCognitiveBrain.analyzeRequest(ctx, "চুপ থাকো আর পুরো রিপোর্ট পড়ে শোনাও")
    assertTrue(conflict.needsClarification)
    assertEquals(CognitiveRouteAction.CONFLICT_RESOLUTION, conflict.routeAction)

    // 6. Garbled noise -> ask once politely instead of blind tool firing
    val noisy = LxrCognitiveBrain.analyzeRequest(ctx, "হ... উ...")
    assertTrue(noisy.needsClarification)
    assertEquals(CognitiveRouteAction.NOISE_RETRY, noisy.routeAction)
    assertTrue(noisy.pipelineTrace.contains(BrainPipelineStage.CLARIFY))

    // 7. Task continuity + 11 states + blocker classification
    val rec = LxrBackgroundTaskManager.enqueueBackgroundTask(
      ctx = ctx,
      command = "জিমেইল ইনবক্স স্ক্যান",
      targetApp = "Gmail",
      operation = "ইনভাইট খোঁজা",
      scheduleOsJob = false,
    ) { "৪০১ টোকেন ত্রুটি" to emptyList() }
    LxrBackgroundTaskManager.pauseTaskForClarification(ctx, rec.taskId, "কোন অ্যাকাউন্ট ব্যবহার করবো?")
    val resumeRes = LxrCognitiveBrain.analyzeRequest(ctx, "আগের কাজটা কী হলো?")
    assertEquals(CognitiveRouteAction.RESUME_TASK, resumeRes.routeAction)
    assertNotNull(resumeRes.resumableTask)
    assertTrue(resumeRes.promptAugmentationBn.contains("জিমেইল ইনবক্স স্ক্যান"))
    assertEquals(11, LxrCognitiveTaskState.entries.size)
    assertEquals(LxrBlockerCategory.API_AUTH_OR_QUOTA, LxrCognitiveBrain.classifyBlocker("HTTP 401 token invalid"))
    assertEquals(LxrBlockerCategory.NETWORK, LxrCognitiveBrain.classifyBlocker("Offline network timeout"))
    assertEquals(LxrBlockerCategory.PERMISSION, LxrCognitiveBrain.classifyBlocker("Accessibility permission missing"))
    assertEquals(LxrCognitiveTaskState.COMPLETED, LxrCognitiveBrain.mapToCognitiveState(LxrBackgroundTaskStatus.COMPLETED))

    // 8. Idempotency guard prevents duplicate WhatsApp send within ultra-fast 1.5s window
    val k1 = LxrIdempotencyGuard.buildActionKey("send_message", "WhatsApp|Rahim", "আসসালামু আলাইকুম")
    assertNull(LxrIdempotencyGuard.findRecentDuplicate(k1, nowMs = 50_000L))
    LxrIdempotencyGuard.recordExecution(k1, "পাঠানো হয়েছে", nowMs = 50_000L)
    assertNotNull(LxrIdempotencyGuard.findRecentDuplicate(k1, nowMs = 50_800L))
    assertNull(LxrIdempotencyGuard.findRecentDuplicate(k1, nowMs = 52_000L))
  }

  @Test
  fun speakableCapabilitiesAToZ_cleanBengaliNoMarkdown_andAboutPageDisplays260() {
    val spokenDynamic = LxrCapabilityInspector.buildSpeakableCapabilitySummaryBn(ctx)
    assertTrue(spokenDynamic.contains("L.X.R"))
    assertTrue(spokenDynamic.contains("১৫টি জেনারেল স্পেশালিস্ট এজেন্ট"))
    assertTrue(spokenDynamic.contains("১৬টি ইউটিউব স্পেশালিস্ট এজেন্ট"))
    assertTrue(spokenDynamic.contains("১৮০ দিন"))
    assertFalse("Spoken capability must not contain markdown **", spokenDynamic.contains("**"))
    assertFalse("Spoken capability must not contain markdown ##", spokenDynamic.contains("##"))

    assertFalse(RiyaPersona.SPEAKABLE_CAPABILITIES_SUMMARY_BN.contains("**"))
    assertFalse(RiyaPersona.SPEAKABLE_CAPABILITIES_SUMMARY_BN.contains("##"))

    val diag = LxrCognitiveBrain.buildCognitiveDiagnosticsBn(ctx)
    assertTrue(diag.contains("Cognitive Brain V2"))
    assertTrue(diag.contains("Ping=10s"))

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.62.0").assertIsDisplayed()
  }
}
