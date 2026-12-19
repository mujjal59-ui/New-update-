package com.example.skills

import android.content.Context
import com.example.service.LxrAutonomousOrchestrator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single unified Master Skill Orchestrator bridging the 7 GitHub Agent Skill modules
 * into L.X.R Pro v2.70.5's EXISTING Master Brain and 15 General / 16 YouTube agents.
 *
 * Strictly preserves:
 * - Zero duplicate agent identities.
 * - Personality-independent capability execution.
 * - Honest lifecycle statuses (NEVER hardcodes VERIFIED for unconfigured remote services).
 * - User-entered remote backend URLs/API keys stored locally in app-private SharedPreferences.
 */
object LxrMasterSkillOrchestrator {
  private const val PREFS_CFG = "lxr_seven_skills_config_v275"
  private const val KEY_BU_URL = "browser_use_url"
  private const val KEY_BU_KEY = "browser_use_api_key"
  private const val KEY_AM_URL = "agent_memory_url"
  private const val KEY_AM_KEY = "agent_memory_api_key"
  private const val KEY_OV_URL = "open_viking_url"
  private const val KEY_OV_KEY = "open_viking_api_key"

  private val _statuses = MutableStateFlow(initialStatuses())
  val statuses: StateFlow<Map<SkillModuleId, SkillModuleStatus>> = _statuses.asStateFlow()

  private val _lastDiagnosticSummary = MutableStateFlow("Not run yet in this session.")
  val lastDiagnosticSummary: StateFlow<String> = _lastDiagnosticSummary.asStateFlow()

  private fun initialStatuses(): Map<SkillModuleId, SkillModuleStatus> =
    SkillModuleId.entries.associateWith { id ->
      SkillModuleStatus(
        id = id,
        lifecycleState =
          if (id.requiresExternalBackend) SkillLifecycleState.NOT_INSTALLED
          else SkillLifecycleState.COMPATIBILITY_CHECKED,
        backendConfigured = false,
        backendReachable = false,
        lastVerifiedMs = 0L,
        lastError = "",
        testSummary = "Awaiting live verification.",
      )
    }

  fun loadBackendConfig(ctx: Context): BackendConnectorConfig {
    val sp = ctx.getSharedPreferences(PREFS_CFG, Context.MODE_PRIVATE)
    return BackendConnectorConfig(
      browserUseUrl = sp.getString(KEY_BU_URL, "").orEmpty(),
      browserUseApiKey = sp.getString(KEY_BU_KEY, "").orEmpty(),
      agentMemoryUrl = sp.getString(KEY_AM_URL, "").orEmpty(),
      agentMemoryApiKey = sp.getString(KEY_AM_KEY, "").orEmpty(),
      openVikingUrl = sp.getString(KEY_OV_URL, "").orEmpty(),
      openVikingApiKey = sp.getString(KEY_OV_KEY, "").orEmpty(),
    )
  }

  fun saveBackendConfig(ctx: Context, cfg: BackendConnectorConfig) {
    ctx.getSharedPreferences(PREFS_CFG, Context.MODE_PRIVATE).edit()
      .putString(KEY_BU_URL, cfg.browserUseUrl.trim())
      .putString(KEY_BU_KEY, cfg.browserUseApiKey.trim())
      .putString(KEY_AM_URL, cfg.agentMemoryUrl.trim())
      .putString(KEY_AM_KEY, cfg.agentMemoryApiKey.trim())
      .putString(KEY_OV_URL, cfg.openVikingUrl.trim())
      .putString(KEY_OV_KEY, cfg.openVikingApiKey.trim())
      .apply()
    refreshConfiguredFlags(cfg)
  }

  private fun refreshConfiguredFlags(cfg: BackendConnectorConfig) {
    val map = _statuses.value.toMutableMap()
    val buSet = cfg.browserUseUrl.isNotBlank()
    map[SkillModuleId.BROWSER_USE] =
      map[SkillModuleId.BROWSER_USE]!!.copy(
        backendConfigured = buSet,
        lifecycleState = if (buSet) SkillLifecycleState.CONFIGURED else SkillLifecycleState.NOT_INSTALLED,
      )
    val amSet = cfg.agentMemoryUrl.isNotBlank()
    map[SkillModuleId.AGENT_MEMORY] = map[SkillModuleId.AGENT_MEMORY]!!.copy(backendConfigured = amSet)
    val ovSet = cfg.openVikingUrl.isNotBlank()
    map[SkillModuleId.OPENVIKING] = map[SkillModuleId.OPENVIKING]!!.copy(backendConfigured = ovSet)
    _statuses.value = map
  }

  /**
   * Routes a task description to the minimum relevant existing agent + skill module.
   * Does not invent duplicate agents; uses LxrAutonomousOrchestrator.routeTaskDomain().
   */
  fun selectSkillForPrompt(prompt: String): Pair<String, SkillModuleId> {
    val p = prompt.trim().lowercase()
    val domain = LxrAutonomousOrchestrator.routeTaskDomain(prompt)
    val agentLabel =
      when (domain.delegatePool) {
        com.example.service.AgentDomainPool.YOUTUBE_16 -> "youtube_master_16"
        else -> "lxr_master_general_15"
      }
    val skill =
      when {
        p.contains("diagram") || p.contains("flowchart") || p.contains("architecture") || p.contains("ডায়াগ্রাম") ->
          SkillModuleId.DIAGRAM_DESIGN
        p.contains("security") || p.contains("audit") || p.contains("vulnerability") || p.contains("অডিট") || p.contains("নিরাপত্তা") ->
          SkillModuleId.CYBERSECURITY_SKILLS
        p.contains("browser") || p.contains("website") || p.contains("form") || p.contains("ব্রাউজার") ->
          SkillModuleId.BROWSER_USE
        p.contains("research") || p.contains("paper") || p.contains("study") || p.contains("medical") || p.contains("গবেষণা") ->
          SkillModuleId.SCIENTIFIC_SKILLS
        p.contains("viking") || p.contains("context") || p.contains("l0") || p.contains("l1") || p.contains("l2") ->
          SkillModuleId.OPENVIKING
        p.contains("memory") || p.contains("remember") || p.contains("স্মৃতি") || p.contains("recall") ->
          SkillModuleId.AGENT_MEMORY
        else ->
          SkillModuleId.HARNESS_ENGINEERING
      }
    return agentLabel to skill
  }

  /**
   * Runs REAL on-device diagnostics & verification tests for all 7 modules (plus remote health probes
   * when backend URLs are configured). NEVER marks unconfigured remote backends as VERIFIED.
   */
  fun runDiagnosticsAndSelfTests(ctx: Context, nowMs: Long = System.currentTimeMillis()): Map<SkillModuleId, SkillModuleStatus> {
    val cfg = loadBackendConfig(ctx)
    val updated = _statuses.value.toMutableMap()

    // 1. Browser Use (requires remote HTTPS backend)
    val buProbe = LxrBrowserUseEngine.probeRemoteBackend(cfg.browserUseUrl, cfg.browserUseApiKey)
    val buState =
      when {
        buProbe.ok -> SkillLifecycleState.CONNECTED
        cfg.browserUseUrl.isBlank() -> SkillLifecycleState.NOT_INSTALLED
        cfg.browserUseApiKey.isBlank() -> SkillLifecycleState.CONFIGURED
        else -> SkillLifecycleState.FAILED
      }
    updated[SkillModuleId.BROWSER_USE] =
      SkillModuleStatus(
        id = SkillModuleId.BROWSER_USE,
        lifecycleState = buState,
        backendConfigured = cfg.browserUseUrl.isNotBlank(),
        backendReachable = buProbe.ok,
        lastVerifiedMs = if (buProbe.ok) nowMs else 0L,
        lastError = if (buProbe.ok) "" else buProbe.message,
        testSummary = buProbe.message,
      )

    // 2. Harness Engineering (local native)
    val harnessRec =
      LxrHarnessEngine.runWithHarness(
        ctx = ctx,
        selectedAgent = "lxr_master_general_15",
        selectedSkill = SkillModuleId.HARNESS_ENGINEERING,
        actionName = "harness_self_test_${nowMs}",
        dedupWindowMs = 0L,
        nowMs = nowMs,
      ) {
        LxrHarnessEngine.ExecutionOutcome(
          ok = true,
          verified = true,
          executionResult = "HARNESS_OK",
          verificationResult = "PHASES_8_OK",
          finalResponse = "Harness lifecycle verified.",
        )
      }
    val harnessOk = harnessRec.status == "VERIFIED_DONE"
    updated[SkillModuleId.HARNESS_ENGINEERING] =
      SkillModuleStatus(
        id = SkillModuleId.HARNESS_ENGINEERING,
        lifecycleState = if (harnessOk) SkillLifecycleState.VERIFIED else SkillLifecycleState.FAILED,
        backendConfigured = false,
        backendReachable = true,
        lastVerifiedMs = if (harnessOk) nowMs else 0L,
        lastError = if (harnessOk) "" else harnessRec.errorDetails,
        testSummary = if (harnessOk) "Local Harness 8-phase lifecycle & verification gate PASSED." else harnessRec.errorDetails,
      )

    // 3. OpenViking (local viking:// L0/L1/L2 verified + optional remote probe)
    val ovProbe = LxrOpenVikingEngine.probeRemoteBackend(cfg.openVikingUrl, cfg.openVikingApiKey)
    val ovPut =
      LxrOpenVikingEngine.putContext(
        ctx,
        LxrOpenVikingEngine.ContextDomain.AGENT_SKILLS,
        "self_test_v275",
        "OpenViking L0/L1/L2 Check",
        "Tiered context verification body for L.X.R Pro v2.70.5.",
        sourceRef = "self_test",
        nowMs = nowMs,
      )
    val ovUri = ovPut.getOrNull()?.uri
    val ovL0Ok = ovUri != null && !LxrOpenVikingEngine.loadTier(ctx, ovUri, LxrOpenVikingEngine.ContextTier.L0_ABSTRACT).isNullOrBlank()
    if (ovUri != null) LxrOpenVikingEngine.delete(ctx, ovUri)
    updated[SkillModuleId.OPENVIKING] =
      SkillModuleStatus(
        id = SkillModuleId.OPENVIKING,
        lifecycleState = if (ovL0Ok) SkillLifecycleState.VERIFIED else SkillLifecycleState.FAILED,
        backendConfigured = cfg.openVikingUrl.isNotBlank(),
        backendReachable = ovProbe.reachable,
        lastVerifiedMs = if (ovL0Ok) nowMs else 0L,
        lastError = if (!ovL0Ok) "Local L0/L1/L2 verification failed." else if (cfg.openVikingUrl.isNotBlank() && !ovProbe.reachable) ovProbe.message else "",
        testSummary =
          if (ovL0Ok) "Local viking:// L0/L1/L2 PASSED. Remote: ${if (ovProbe.reachable) "CONNECTED" else "not connected"}."
          else "Local viking:// self-test FAILED.",
      )

    // 4. AgentMemory (local A-F store + secret refusal + cleanup + optional remote probe)
    val amProbe = LxrAgentMemoryEngine.probeRemoteBackend(cfg.agentMemoryUrl, cfg.agentMemoryApiKey)
    val secretRefused =
      !LxrAgentMemoryEngine.store(
        ctx,
        AgentMemoryCategory.F_TEMPORARY_TASK_CONTEXT,
        "secret_probe",
        "api_key=AIzaSyTESTFAKE12345678901234567890",
        "self_test",
        "lxr_self_test",
        nowMs = nowMs,
      ).stored
    val storeOk =
      LxrAgentMemoryEngine.store(
        ctx,
        AgentMemoryCategory.F_TEMPORARY_TASK_CONTEXT,
        "am_self_test",
        "AgentMemory v2.70.5 roundtrip check",
        "self_test",
        "lxr_self_test",
        nowMs = nowMs,
      )
    val amId = storeOk.record?.id
    val amFound = LxrAgentMemoryEngine.search(ctx, "roundtrip check", nowMs = nowMs).any { it.id == amId }
    if (amId != null) LxrAgentMemoryEngine.deleteById(ctx, amId, nowMs)
    val amOk = secretRefused && amFound
    updated[SkillModuleId.AGENT_MEMORY] =
      SkillModuleStatus(
        id = SkillModuleId.AGENT_MEMORY,
        lifecycleState = if (amOk) SkillLifecycleState.VERIFIED else SkillLifecycleState.FAILED,
        backendConfigured = cfg.agentMemoryUrl.isNotBlank(),
        backendReachable = amProbe.reachable,
        lastVerifiedMs = if (amOk) nowMs else 0L,
        lastError = if (!amOk) "Secret refusal or roundtrip failed." else if (cfg.agentMemoryUrl.isNotBlank() && !amProbe.reachable) amProbe.message else "",
        testSummary =
          if (amOk) "Local A-F store, secret guard & delete PASSED. Remote :3111: ${if (amProbe.reachable) "CONNECTED" else "not connected"}."
          else "Local AgentMemory self-test FAILED.",
      )

    // 5. Scientific Agent Skills (lazy loader + medical caution check)
    val sciRep = LxrScientificSkillsEngine.buildResearchReport("clinical drug dosage study", emptyList())
    val sciOk = sciRep.loadedSkills.isNotEmpty() && sciRep.highStakesCaution != null && sciRep.verifiedEvidence.isEmpty()
    updated[SkillModuleId.SCIENTIFIC_SKILLS] =
      SkillModuleStatus(
        id = SkillModuleId.SCIENTIFIC_SKILLS,
        lifecycleState = if (sciOk) SkillLifecycleState.VERIFIED else SkillLifecycleState.FAILED,
        backendConfigured = false,
        backendReachable = true,
        lastVerifiedMs = if (sciOk) nowMs else 0L,
        lastError = if (sciOk) "" else "Scientific skill selector/caution check failed.",
        testSummary = if (sciOk) "On-demand loader, evidence separation & high-stakes caution PASSED." else "FAILED.",
      )

    // 6. Diagram Design (HTML + SVG generation + XSS escape check)
    val diag = LxrDiagramDesignEngine.generateLxrDiagram(LxrDiagramDesignEngine.DiagramType.ARCHITECTURE)
    val diagOk = diag.htmlDocument.contains("<svg") && diag.nodeCount >= 6 && !diag.htmlDocument.contains("<script")
    updated[SkillModuleId.DIAGRAM_DESIGN] =
      SkillModuleStatus(
        id = SkillModuleId.DIAGRAM_DESIGN,
        lifecycleState = if (diagOk) SkillLifecycleState.VERIFIED else SkillLifecycleState.FAILED,
        backendConfigured = false,
        backendReachable = true,
        lastVerifiedMs = if (diagOk) nowMs else 0L,
        lastError = if (diagOk) "" else "Diagram SVG generation check failed.",
        testSummary = if (diagOk) "HTML+SVG generator (${diag.nodeCount} nodes, ${diag.edgeCount} edges, XSS-safe) PASSED." else "FAILED.",
      )

    // 7. Cybersecurity Audit (permission gate + authorized read-only check)
    val blocked = LxrCybersecurityAuditEngine.runDefensiveAudit(ctx, cfg, explicitUserApproved = false, nowMs = nowMs)
    val allowed = LxrCybersecurityAuditEngine.runDefensiveAudit(ctx, cfg, explicitUserApproved = true, nowMs = nowMs)
    val secOk = !blocked.authorized && allowed.authorized && allowed.findings.isNotEmpty()
    updated[SkillModuleId.CYBERSECURITY_SKILLS] =
      SkillModuleStatus(
        id = SkillModuleId.CYBERSECURITY_SKILLS,
        lifecycleState = if (secOk) SkillLifecycleState.VERIFIED else SkillLifecycleState.FAILED,
        backendConfigured = false,
        backendReachable = true,
        lastVerifiedMs = if (secOk) nowMs else 0L,
        lastError = if (secOk) "" else "Security authorization gate or inspection failed.",
        testSummary = if (secOk) "Auth gate & defensive scan (${allowed.scannedPermissionsCount} perms) PASSED." else "FAILED.",
      )

    _statuses.value = updated
    val verifiedCount = updated.values.count { it.lifecycleState == SkillLifecycleState.VERIFIED }
    val summary = "Diagnostics: $verifiedCount/7 locally VERIFIED • Browser Use: ${updated[SkillModuleId.BROWSER_USE]?.lifecycleState?.label}"
    _lastDiagnosticSummary.value = summary
    return updated
  }
}
