package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.ReplyDelayOption
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.FreeFirstProviderRouter
import com.example.service.GatewayHttpResponse
import com.example.service.LiveSessionConfigBuilder
import com.example.service.LiveVadConfig
import com.example.service.LxrAgentCode
import com.example.service.LxrBackgroundTaskManager
import com.example.service.LxrCriticalNetworkEngine
import com.example.service.LxrExecutionMonitor
import com.example.service.LxrGatewayTransport
import com.example.service.LxrModelRegistry
import com.example.service.LxrProviderGateway
import com.example.service.LxrProviderRegistry
import com.example.service.LxrSpecialistRegistry
import com.example.service.LxrTermuxFrameworkAdapters
import com.example.service.ProviderCircuitBreaker
import com.example.service.ProviderCircuitState
import com.example.service.ProviderHealthMonitor
import com.example.service.RiyaVoiceManager
import com.example.service.TaskExecutionStatus
import com.example.ui.AboutPage
import com.example.ui.KeyPage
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
class LxrV244UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
    LxrExecutionMonitor.clearForTest()
    RiyaState.micMuted.value = false
    Store.setApiKey(ctx, "")
    Store.setElevenLabsApiKey(ctx, "")
    Store.setElevenLabsEnabled(ctx, false)
    Store.setElevenLabsVoiceId(ctx, "")
    Store.setFreeLlmApiBaseUrl(ctx, "")
    Store.setFreeLlmApiKey(ctx, "")
    Store.setOmniRouteBaseUrl(ctx, "")
    Store.setOmniRouteApiKey(ctx, "")
    Store.setPhindApiKey(ctx, "")
    LxrProviderGateway.resetForTest()
  }

  @After
  fun tearDown() {
    RiyaState.micMuted.value = false
    LxrExecutionMonitor.clearForTest()
    LxrProviderGateway.resetForTest()
  }

  @Test
  fun versionMetadata_upgradedTo244AndPreservesApplicationId() {
    assertEquals(62, BuildConfig.VERSION_CODE)
    assertEquals("2.44.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.44.0"))
  }

  @Test
  fun elevenLabs24x7LowQuota_defaultsFormatsTrimmingAndMuteGateWork() {
    assertEquals("eleven_flash_v2_5", Store.DEFAULT_ELEVENLABS_MODEL_ID)
    assertEquals("eleven_turbo_v2_5", Store.ELEVENLABS_FALLBACK_MODEL_ID)
    assertEquals("eleven_multilingual_v2", Store.ELEVENLABS_MULTILINGUAL_MODEL_ID)
    assertEquals("mp3_44100_128", Store.DEFAULT_ELEVENLABS_FORMAT)
    assertEquals("mp3_44100_128", Store.elevenLabsPreferredFormat(ctx))

    // Cached preferred mp3_44100_128 must prioritize low-quota MP3 formats first
    val preferredOrder = RiyaVoiceManager.resolveElevenLabsFormatOrder("mp3_44100_128")
    assertEquals("mp3_44100_128", preferredOrder.first())
    assertTrue(preferredOrder.contains("pcm_16000"))

    // Long text is trimmed at natural sentence boundary within 520 chars to save 24/7 quota
    val longSentence = "হ্যালো বস, সব কাজ একদম ঠিকঠাক সম্পন্ন হয়েছে এবং সিস্টেম সচল আছে। ".repeat(14)
    val optimized = RiyaVoiceManager.optimizeTextForElevenLabsQuota(longSentence, maxChars = 520)
    assertTrue("Expected optimized length <= 520, got ${optimized.length}", optimized.length <= 520)
    assertTrue(optimized.endsWith("।") || optimized.endsWith(".") || optimized.endsWith("!") || optimized.endsWith("?"))

    // Mute blocks unsolicited ElevenLabs / VoiceManager speech immediately
    RiyaState.micMuted.value = true
    Store.setElevenLabsApiKey(ctx, "xi_test_dummy")
    Store.setElevenLabsEnabled(ctx, true)
    RiyaVoiceManager.speak("হ্যালো বস", allowWhenMicMuted = false)
    assertFalse(RiyaVoiceManager.isSpeaking.value)
  }

  @Test
  fun allFourVoiceModels_haveDistinctOrVerifiedTimingAndProtocolProfiles() {
    assertEquals(4, Store.ALL_VOICE_MODEL_OPTIONS.size)
    val expectedModelIds =
      listOf(
        "gemini-3.8-live",
        "gemini-3.1-flash-live-preview",
        "gemini-2.5-flash-native-audio-preview-12-2025",
        Store.ELEVENLABS_LIVE_MODEL_ID,
      )
    expectedModelIds.forEach { modelId ->
      assertTrue(Store.ALL_VOICE_MODEL_OPTIONS.any { it.modelId == modelId })
      val profile = Store.timingProfileForModel(modelId)
      val silenceFast = LiveVadConfig.effectiveSilenceDurationMs(ReplyDelayOption.FAST, modelId)
      val flushFast = LiveVadConfig.effectiveEndOfTurnFlushMs(ReplyDelayOption.FAST, modelId)
      val hangoverFast = LiveVadConfig.effectiveHangoverMs(ReplyDelayOption.FAST, modelId)
      assertTrue("Silence duration must be positive for $modelId", silenceFast > 0)
      assertTrue("Flush must be positive for $modelId", flushFast > 0L)
      assertTrue("Hangover must be positive for $modelId", hangoverFast > 0L)
      assertEquals(profile.silenceDurationMs(ReplyDelayOption.FAST), silenceFast)
    }

    // ElevenLabs voice mode resolves back to live audio model & keeps AUDIO modality (avoids WS 1007)
    val resolvedEleven = Store.resolveLiveTransportModelId(Store.ELEVENLABS_LIVE_MODEL_ID)
    assertFalse(resolvedEleven == Store.ELEVENLABS_LIVE_MODEL_ID)
    val modalities = LiveSessionConfigBuilder.buildResponseModalities(isElevenMode = true)
    assertEquals(1, modalities.length())
    assertEquals("AUDIO", modalities.getString(0))
  }

  @Test
  fun specialistAgents_all15RequiredRolesExistExecuteAndDescribeAutonomously() {
    val expectedNames =
      listOf(
        "ORCHESTRATOR",
        "EXTRA_CRITICAL",
        "ADVANCED_CODING",
        "PYTHON_ENG",
        "JAVA_ENG",
        "KOTLIN_ANDROID",
        "JS_TS_ENG",
        "EDUCATION",
        "MATH_LOGIC",
        "DEEP_RESEARCH",
        "TECH_DOCS",
        "CODE_SECURITY",
        "NETWORK_INTEL",
        "PLANNING",
        "QA_AGENT",
      )
    assertEquals(15, LxrAgentCode.entries.size)
    expectedNames.forEach { name ->
      val code = LxrAgentCode.valueOf(name)
      assertNotNull(LxrSpecialistRegistry.findByCode(code))
    }

    val desc = LxrSpecialistRegistry.describeAll15AgentsBn()
    expectedNames.forEach { name ->
      assertTrue("Missing $name in describeAll15AgentsBn()", desc.contains(name))
      assertTrue("Missing $name in RiyaPersona.TEXT", RiyaPersona.TEXT.contains(name))
    }

    // Verify deterministic execution of MATH_LOGIC and CODE_SECURITY via executeByCode
    val mathOut = LxrSpecialistRegistry.executeByCode(ctx, LxrAgentCode.MATH_LOGIC, "calculate 25 * 4")
    assertTrue(mathOut.succeeded)
    assertTrue(mathOut.summaryBn.contains("100"))

    val secOut =
      LxrSpecialistRegistry.executeByCode(
        ctx,
        LxrAgentCode.CODE_SECURITY,
        "audit api_key = \"AIzaSyDummySecretKey123456789012345\"",
      )
    assertTrue(secOut.succeeded)
    assertFalse(secOut.summaryBn.contains("AIzaSyDummySecretKey123456789012345"))

    val capSummary = com.example.service.LxrCapabilityInspector.buildLiveCapabilityReportBn(ctx)
    expectedNames.forEach { name ->
      assertTrue("Missing $name in live capability report", capSummary.contains(name))
    }
    assertTrue(capSummary.contains("eleven_flash_v2_5"))
  }

  @Test
  fun criticalNetworkEngine_and10StateExecutionMonitorWorkEndToEnd() {
    assertEquals(10, TaskExecutionStatus.entries.size)
    assertTrue(LxrCriticalNetworkEngine.shouldActivateCriticalNetwork("Design a secure Kotlin architecture and calculate 12 * 12"))

    val result =
      LxrCriticalNetworkEngine.executeWithCriticalNetwork(
        ctx = ctx,
        prompt = "calculate 15 * 6 and prepare a technical roadmap plan",
      )
    assertTrue(result.activatedCriticalNetwork)
    assertTrue(result.selectedAgents.contains(LxrAgentCode.ORCHESTRATOR))
    assertTrue(result.selectedAgents.contains(LxrAgentCode.QA_AGENT))
    assertTrue(
      result.status == TaskExecutionStatus.COMPLETED ||
        result.status == TaskExecutionStatus.PARTIALLY_COMPLETED,
    )

    val telemetry = LxrExecutionMonitor.recent(5)
    assertTrue(telemetry.isNotEmpty())
    val summary = LxrExecutionMonitor.formatSummaryBn(3)
    assertTrue(summary.contains("ORCHESTRATOR"))
  }

  @Test
  fun providerGateway_supportsAutoModelsFreeLlmOmniRouteCircuitBreakerAndAdapters() {
    assertTrue(LxrModelRegistry.AUTO_FREE_FIRST_GEMINI_MODELS.contains("gemini-3.8-flash"))
    assertTrue(LxrModelRegistry.AUTO_FREE_FIRST_GEMINI_MODELS.contains("gemini-3.1-flash-lite"))

    val cb = ProviderCircuitBreaker(failureThreshold = 2, cooldownMs = 45_000L, authCooldownMs = 120_000L)
    val healthMonitor = ProviderHealthMonitor(cb)
    val transport =
      object : LxrGatewayTransport {
        override fun executePost(
          url: String,
          headers: Map<String, String>,
          jsonBody: String,
        ): GatewayHttpResponse =
          if (url.contains("apifreellm")) {
            GatewayHttpResponse(429, """{"error":{"message":"rate limit"}}""")
          } else {
            GatewayHttpResponse(200, """{"choices":[{"message":{"content":"OmniRoute success output"}}]}""")
          }
      }
    val router =
      FreeFirstProviderRouter(
        breaker = cb,
        healthMonitor = healthMonitor,
        transport = transport,
        sleeper = { _ -> },
      )

    val candidates =
      router.buildCandidates(
        geminiKey = "",
        preferredGeminiModel = "auto",
        freeLlmBaseUrl = "https://apifreellm.com/api/v1",
        freeLlmApiKey = "free-test-key",
        freeLlmModel = "auto",
        omniRouteBaseUrl = "https://omni.example.com/v1",
        omniRouteApiKey = "omni-test-key",
        omniRouteModel = "auto",
      )
    assertEquals(2, candidates.size)
    assertEquals("freellmapi:auto", candidates[0].providerId)
    assertEquals("omniroute:auto", candidates[1].providerId)

    val res = router.execute(candidates, "test prompt", maxRetriesPerRoute = 1)
    assertTrue(res.succeeded)
    assertEquals("omniroute:auto", res.providerId)
    assertTrue(res.text.contains("OmniRoute success output"))

    // Circuit breaker opens after 2 failures and enters HALF_OPEN after 45s
    assertTrue(cb.allowRequest("p1", nowMs = 1_000L))
    cb.recordFailure("p1", nowMs = 1_000L, isAuthFailure = false)
    assertEquals(ProviderCircuitState.CLOSED, cb.stateOf("p1", nowMs = 1_000L))
    cb.recordFailure("p1", nowMs = 2_000L, isAuthFailure = false)
    assertEquals(ProviderCircuitState.OPEN, cb.stateOf("p1", nowMs = 2_000L))
    assertFalse(cb.allowRequest("p1", nowMs = 20_000L))
    assertTrue(cb.allowRequest("p1", nowMs = 48_000L))
    assertEquals(ProviderCircuitState.HALF_OPEN, cb.stateOf("p1", nowMs = 48_000L))

    // Framework adapter selector picks domain-relevant adapters
    val codeAdapters = LxrTermuxFrameworkAdapters.selectAdaptersForTask("audit security vulnerability and refactor python workflow")
    assertTrue(codeAdapters.contains("semgrep"))
    assertTrue(codeAdapters.contains("aider"))
    assertTrue(codeAdapters.contains("langgraph"))

    // Provider registry lists FreeLLMAPI, OmniRoute, Phind Search
    val healthList = LxrProviderRegistry.inspectProviders(ctx)
    assertTrue(healthList.any { it.id == "freellmapi" })
    assertTrue(healthList.any { it.id == "omniroute" })
    assertTrue(healthList.any { it.id == "phind_search" })
  }

  @Test
  fun uiKeyPage_persistsNewGatewayAndSearchKeysAndShowsLowQuotaElevenLabsLabel() {
    Store.setElevenLabsApiKey(ctx, "xi_demo_key")
    Store.setElevenLabsEnabled(ctx, true)
    composeTestRule.setContent {
      KeyPage(back = {}, onNavigate = {})
    }

    composeTestRule.onNodeWithTag("phind_api_key_input").performScrollTo().performTextReplacement("phind_demo_123")
    composeTestRule.onNodeWithTag("gateway_optional_toggle").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("freellmapi_key_input").performScrollTo().performTextReplacement("free_demo_456")
    composeTestRule.onNodeWithTag("omniroute_url_input").performScrollTo().performTextReplacement("https://omni.test/v1")
    composeTestRule.onNodeWithTag("omniroute_key_input").performScrollTo().performTextReplacement("omni_demo_789")
    composeTestRule.onNodeWithTag("elevenlabs_api_key_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("save_key_voice_button").performScrollTo().performClick()

    assertEquals("phind_demo_123", Store.phindApiKey(ctx))
    assertEquals("free_demo_456", Store.freeLlmApiKey(ctx))
    assertEquals("https://omni.test/v1", Store.omniRouteBaseUrl(ctx))
    assertEquals("omni_demo_789", Store.omniRouteApiKey(ctx))
  }

  @Test
  fun uiAboutPage_displaysVersion244() {
    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.onNodeWithText("Version\n2.44.0").assertIsDisplayed()
  }
}
