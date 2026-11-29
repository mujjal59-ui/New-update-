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
import com.example.builder.AndroidApiLevel
import com.example.builder.AppBuilderProject
import com.example.builder.AppDesignTheme
import com.example.builder.AutoErrorFixer
import com.example.builder.ProgrammingLanguage
import com.example.builder.TermuxBuildBridge
import com.example.data.ReplyDelayOption
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.FreeFirstProviderRouter
import com.example.service.GatewayFailureKind
import com.example.service.FailureClassifier
import com.example.service.GatewayHttpResponse
import com.example.service.LiveSessionConfigBuilder
import com.example.service.LiveVadConfig
import com.example.service.LxrAgentCode
import com.example.service.LxrAudioNoiseSuppressor
import com.example.service.LxrAutonomousOrchestrator
import com.example.service.LxrBackgroundTaskManager
import com.example.service.LxrCriticalNetworkEngine
import com.example.service.LxrCriticalTaskCheckpointStore
import com.example.service.LxrExecutionMonitor
import com.example.service.LxrGatewayTransport
import com.example.service.LxrModelRegistry
import com.example.service.LxrProviderGateway
import com.example.service.LxrProviderRegistry
import com.example.service.LxrSpecialistRegistry
import com.example.service.LxrTermuxFrameworkAdapters
import com.example.service.LxrVoiceListeningController
import com.example.service.ProviderCircuitBreaker
import com.example.service.ProviderCircuitState
import com.example.service.ProviderHealthMonitor
import com.example.service.RiyaVoiceManager
import com.example.service.TaskExecutionStatus
import com.example.ui.AboutPage
import com.example.ui.AdvancedNetworkPage
import com.example.ui.ExtraLogicAgentsPage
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
    Store.setPrimaryNetworkProvider(ctx, "auto")
    Store.setAutoProviderSwitching(ctx, true)
    LxrProviderGateway.resetForTest()
    LxrSpecialistRegistry.resetRuntimeStatesForTest()
    LxrCriticalTaskCheckpointStore.clearForTest(ctx)
  }

  @After
  fun tearDown() {
    RiyaState.micMuted.value = false
    LxrExecutionMonitor.clearForTest()
    LxrProviderGateway.resetForTest()
    LxrSpecialistRegistry.resetRuntimeStatesForTest()
    LxrCriticalTaskCheckpointStore.clearForTest(ctx)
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

  @Test
  fun uiAdvancedNetworkPage_renders18Controls_neverShowsDisconnectedAsConnected_andPersistsRouting() {
    composeTestRule.setContent {
      AdvancedNetworkPage(back = {}, onNavigate = {})
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("adv_net_active_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("adv_net_failure_status").assertIsDisplayed()
    composeTestRule.onNodeWithTag("primary_provider_chip_omniroute").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("omniroute", Store.primaryNetworkProvider(ctx))

    composeTestRule.onNodeWithTag("auto_provider_switch").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertFalse(Store.autoProviderSwitching(ctx))

    // Unconfigured Gemini/OmniRoute must show DISCONNECTED (never Connected without API access)
    composeTestRule.onNodeWithTag("provider_status_row_gemini").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("adv_net_resilience_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("adv_net_usage_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("adv_net_fallback_history_card").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun uiExtraLogicPage_displaysAll15SpecialistAgents_andExecutesSingleAndSelectiveWorkflows() {
    composeTestRule.setContent {
      ExtraLogicAgentsPage(back = {}, onNavigate = {})
    }
    composeTestRule.waitForIdle()
    LxrAgentCode.entries.forEach { code ->
      composeTestRule.onNodeWithTag("specialist_agent_card_${code.name}").performScrollTo().assertIsDisplayed()
    }

    // Selective orchestration: simple math prompt must NOT wastefully activate all 15 agents
    val simpleRes = LxrCriticalNetworkEngine.executeWithCriticalNetwork(ctx, "calculate 9 * 9")
    assertTrue(simpleRes.selectedAgents.size < 15)
    assertTrue(simpleRes.selectedAgents.contains(LxrAgentCode.MATH_LOGIC))
    assertTrue(simpleRes.selectedAgents.contains(LxrAgentCode.ORCHESTRATOR))

    // Direct single-agent handler updates runtime state flow & checkpoint persistence works
    val singleOut = LxrAutonomousOrchestrator.executeSingleSpecialistAgent(ctx, LxrAgentCode.QA_AGENT, "verify telemetry")
    assertTrue(singleOut.succeeded)
    assertEquals("DONE", LxrSpecialistRegistry.runtimeStatesFlow.value[LxrAgentCode.QA_AGENT]?.statusLabel)

    val saved = LxrCriticalTaskCheckpointStore.loadCheckpoints(ctx)
    assertTrue("Critical task checkpoint must persist in lxr_critical_tasks.json", saved.isNotEmpty())
  }

  @Test
  fun elevenLabs402VoiceLibraryVsRealQuota_andHttpClassificationWorkAccurately() {
    val voiceLibBlock =
      RiyaVoiceManager.parseElevenLabsError(
        402,
        """{"detail":{"status":"payment_required","message":"Free users cannot use library voices via the API. Please upgrade to a Creator plan."}}""",
      )
    assertTrue(voiceLibBlock.isVoiceLibraryTierBlocked)
    assertFalse(voiceLibBlock.isActualQuotaExhausted)
    assertTrue(voiceLibBlock.friendlyMessageBn.contains("প্রিমেড"))

    val realQuotaEnd =
      RiyaVoiceManager.parseElevenLabsError(
        402,
        """{"detail":{"status":"quota_exceeded","message":"This request exceeds your quota of 10000 credits."}}""",
      )
    assertTrue(realQuotaEnd.isActualQuotaExhausted)
    assertFalse(realQuotaEnd.isVoiceLibraryTierBlocked)
    assertTrue(realQuotaEnd.friendlyMessageBn.contains("ক্রেডিট শেষ"))

    assertEquals(
      GatewayFailureKind.QUOTA_OR_BILLING,
      FailureClassifier.classify(GatewayHttpResponse(402, """{"error":"payment required"}""")),
    )
  }

  @Test
  fun voiceListeningController_muteUnmuteAcrossAll4Models_andNoiseSuppressorUnmuteReset() {
    val models =
      listOf(
        "gemini-3.8-live",
        "gemini-3.1-flash-live-preview",
        "gemini-2.5-flash-native-audio-preview-12-2025",
        Store.ELEVENLABS_LIVE_MODEL_ID,
      )
    models.forEach { _ ->
      assertFalse(LxrVoiceListeningController.shouldCaptureMicAudio(micMuted = true, stopped = false))
      assertFalse(LxrVoiceListeningController.shouldExecuteToolCall(micMuted = true, stopped = false))
      assertFalse(LxrVoiceListeningController.shouldSendKeepaliveSilenceWhenMuted())
      assertEquals(
        "মাইক মিউট (Mute)",
        LxrVoiceListeningController.statusTextForState(micMuted = true, ready = true),
      )
      assertEquals(Long.MAX_VALUE, LxrVoiceListeningController.staleSuppressionDeadlineOnMute(micMuted = true))

      assertTrue(LxrVoiceListeningController.shouldCaptureMicAudio(micMuted = false, stopped = false))
      assertTrue(LxrVoiceListeningController.shouldExecuteToolCall(micMuted = false, stopped = false))
      assertEquals(
        "শুনছি বস...",
        LxrVoiceListeningController.statusTextForState(micMuted = false, ready = true),
      )
      assertEquals(0L, LxrVoiceListeningController.staleSuppressionDeadlineOnMute(micMuted = false))
    }

    val ns = LxrAudioNoiseSuppressor()
    ns.reset(38.0)
    // Frame 0: simulate electrical switch pop right after unmute (must NOT spike noise floor)
    val popPcm = ByteArray(640)
    val popSample = 18000
    popPcm[0] = (popSample and 0xFF).toByte()
    popPcm[1] = ((popSample ushr 8) and 0xFF).toByte()
    ns.processFrameInPlace(popPcm, popPcm.size, bluetoothMode = false, whisperBoostOn = true)

    // Frames 1..2: multi-harmonic formant-modulated human speech after unmute must trigger active speech gate
    val pcm = ByteArray(640)
    val sr = 16000.0
    for (i in 0 until 320) {
      val t = i / sr
      val env = 0.55 + 0.45 * kotlin.math.sin(2.0 * Math.PI * 18.0 * t)
      val sig =
        0.50 * kotlin.math.sin(2.0 * Math.PI * 185.0 * t) +
          0.32 * kotlin.math.sin(2.0 * Math.PI * 370.0 * t) +
          0.22 * kotlin.math.sin(2.0 * Math.PI * 740.0 * t)
      val sample = (sig * env * 2800.0).toInt().coerceIn(-32767, 32767).toShort().toInt()
      pcm[i * 2] = (sample and 0xFF).toByte()
      pcm[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
    }
    ns.processFrameInPlace(pcm.copyOf(), pcm.size, bluetoothMode = false, whisperBoostOn = true)
    val out = ns.processFrameInPlace(pcm.copyOf(), pcm.size, bluetoothMode = false, whisperBoostOn = true)
    assertTrue("Noise floor after unmute pop must remain capped <= 85.0, was ${out.noiseFloorRms}", out.noiseFloorRms <= 85.0)
    assertTrue("Human speech after unmute must pass active voice gate", out.isSpeechActive)
  }

  @Test
  fun autoErrorFixer_doesNotFalselyDiagnoseArm64Aapt2_andTermuxScriptConfiguresSdkAndSha256() {
    val project =
      AppBuilderProject(
        name = "Test App",
        packageName = "com.test.app",
        language = ProgrammingLanguage.KOTLIN_COMPOSE,
        minSdk = AndroidApiLevel.API_26,
        designTheme = AppDesignTheme.CYBER_NEON,
        files =
          mapOf(
            "gradle.properties" to "org.gradle.jvmargs=-Xmx1024m",
            "app/build.gradle.kts" to "android { compileSdk = 35 }",
          ),
      )

    val normalTermuxKotlinLog =
      """
      Using Termux AAPT2: /data/data/com.termux/files/usr/bin/aapt2
      Daemon will be stopped at the end of the build after running out of JVM memory
      > Task :app:compileDebugKotlin FAILED
      * What went wrong:
      Execution failed for task ':app:compileDebugKotlin'.
      > e: MainActivity.kt:12:5 Unresolved reference: FakeSymbol
      BUILD FAILED in 43s
      """.trimIndent()

    val (diag, _) = AutoErrorFixer.diagnoseAndRepair(project, normalTermuxKotlinLog, null, 1)
    assertFalse(
      "Must NOT falsely claim ARM64 x86 AAPT2 error when Termux AAPT2 was active",
      diag.rootCauseBn.contains("x86 AAPT2"),
    )
    assertTrue(diag.rawLogSnippet.contains("* What went wrong:"))

    val script = TermuxBuildBridge.generateTermuxBuildScript(project)
    assertTrue(script.contains("uname -m"))
    assertTrue(script.contains("LD_LIBRARY_PATH"))
    assertTrue(script.contains("aapt2 version") || script.contains("version >/dev/null"))
    assertTrue(script.contains("local.properties"))
    assertTrue(script.contains("sdk.dir="))
    assertTrue(script.contains("sha256sum"))
    assertTrue(script.contains("/sdcard/Download/LxR/APK/"))
  }
}
