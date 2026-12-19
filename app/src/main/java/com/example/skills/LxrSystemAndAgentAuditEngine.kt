package com.example.skills

import android.content.Context
import com.example.builder.AppBuilderProject
import com.example.builder.GateStatus
import com.example.builder.InternalRuntimeSelfTestReport
import com.example.builder.LxrAppEngineeringQualityGate
import com.example.builder.LxrInternalRuntimeExecutor
import com.example.service.LxrAgentCode

/**
 * L.X.R PRO v2.70.6 — Unified 22-Agent Audit, False-Success Guard & Real System Audit Engine.
 *
 * Strictly inventories:
 * - All 15 existing LxrAgentCode specialist agents
 * - All 7 SkillModuleId GitHub skill modules
 * Total: 22 distinct entries with honest capability classification.
 *
 * Never marks cloud-text-only advisors as direct APK builders or device testers.
 * Detects false-success claims such as "APK Ready" or "Build Success" without verified evidence.
 */
object LxrSystemAndAgentAuditEngine {

  enum class AgentPool(val label: String) {
    EXISTING_15("EXISTING_15"),
    NEW_SKILL_7("NEW_SKILL_7"),
  }

  enum class CapabilityClass(val label: String) {
    LOCAL_DETERMINISTIC("LOCAL_DETERMINISTIC"),
    CLOUD_REASONING_ONLY("CLOUD_REASONING_ONLY"),
    REMOTE_BACKEND_REQUIRED("REMOTE_BACKEND_REQUIRED"),
  }

  data class AgentCapabilityAuditEntry(
    val id: String,
    val name: String,
    val role: String,
    val pool: AgentPool,
    val capabilityClass: CapabilityClass,
    val hasSourceAccess: Boolean,
    val hasInternalTerminalAccess: Boolean,
    val hasBuildCapability: Boolean,
    val hasTestingCapability: Boolean,
    val status: GateStatus,
    val evidence: String,
    val limitation: String,
  )

  data class FalseSuccessCheckResult(
    val isFalseClaim: Boolean,
    val violations: List<String>,
  )

  data class FullSystemAuditReport(
    val internalRuntimeReport: InternalRuntimeSelfTestReport,
    val agents: List<AgentCapabilityAuditEntry>,
    val qualityGateReport: LxrAppEngineeringQualityGate.QualityGateReport?,
    val securitySummary: String,
    val summaryText: String,
    val checkedAtMs: Long = System.currentTimeMillis(),
  ) {
    val existingCount: Int get() = agents.count { it.pool == AgentPool.EXISTING_15 }
    val newSkillCount: Int get() = agents.count { it.pool == AgentPool.NEW_SKILL_7 }
  }

  fun auditAll22Agents(ctx: Context? = null): List<AgentCapabilityAuditEntry> {
    val entries = mutableListOf<AgentCapabilityAuditEntry>()

    // Pool 1: All 15 existing LxrAgentCode specialist agents
    val backendCfg = ctx?.let { LxrMasterSkillOrchestrator.loadBackendConfig(it) } ?: BackendConnectorConfig()

    LxrAgentCode.entries.forEach { code ->
      val (capClass, hasSrc, hasTerm, hasBuild, hasTest, status, evidence, limit) =
        when (code) {
          LxrAgentCode.PLANNING ->
            Octet(
              CapabilityClass.LOCAL_DETERMINISTIC,
              false, false, false, false,
              GateStatus.VERIFIED,
              "IntentAndPlannerAgent executes deterministic keyword domain routing locally (usesSharedCloudModel=false).",
              "Plans/classifies domains only; does not write source or run Gradle directly.",
            )
          LxrAgentCode.MATH_LOGIC ->
            Octet(
              CapabilityClass.LOCAL_DETERMINISTIC,
              false, false, false, false,
              GateStatus.VERIFIED,
              "ReasoningAndMathAgent solves local arithmetic/algebra expressions deterministically without network.",
              "Deterministic solver covers standard arithmetic/percentage/linear logic; complex proofs use cloud text.",
            )
          LxrAgentCode.KOTLIN_ANDROID ->
            Octet(
              CapabilityClass.CLOUD_REASONING_ONLY,
              false, false, false, false,
              GateStatus.NOT_VERIFIED,
              "Delegates to LxrProviderGateway cloud reasoning for Kotlin/Android guidance.",
              "Advisory text only; actual APK compilation requires AppBuilder/Termux Gradle pipeline.",
            )
          LxrAgentCode.CODE_SECURITY ->
            Octet(
              CapabilityClass.CLOUD_REASONING_ONLY,
              false, false, false, false,
              GateStatus.NOT_VERIFIED,
              "Uses LxrProviderGateway for security review prose; deterministic scanning handled by LxrCybersecurityAuditEngine & QualityGate.",
              "Cloud review alone cannot execute SAST/DAST or verify signing keys.",
            )
          LxrAgentCode.QA_AGENT ->
            Octet(
              CapabilityClass.CLOUD_REASONING_ONLY,
              false, false, false, false,
              GateStatus.NOT_VERIFIED,
              "Advisory QA checklist via LxrProviderGateway; deterministic gating handled by LxrAppEngineeringQualityGate.",
              "Cannot launch APK on physical device or verify UI interactions autonomously.",
            )
          LxrAgentCode.ORCHESTRATOR ->
            Octet(
              CapabilityClass.CLOUD_REASONING_ONLY,
              false, false, false, false,
              GateStatus.NOT_VERIFIED,
              "Coordinates LxrSpecialistAgent calls via LxrAutonomousOrchestrator; delegates text reasoning to provider gateway.",
              "Does not hold direct ADB/device-install/release-signing capability.",
            )
          else ->
            Octet(
              CapabilityClass.CLOUD_REASONING_ONLY,
              false, false, false, false,
              GateStatus.NOT_VERIFIED,
              "Registered in LxrAgentCode (${code.legacyAgentId}); routes task reasoning through LxrProviderGateway.",
              "Cloud text advisor only — no direct filesystem, internal shell, build, or device-test execution.",
            )
        }
      entries +=
        AgentCapabilityAuditEntry(
          id = code.legacyAgentId,
          name = code.name,
          role = code.titleBn,
          pool = AgentPool.EXISTING_15,
          capabilityClass = capClass,
          hasSourceAccess = hasSrc,
          hasInternalTerminalAccess = hasTerm,
          hasBuildCapability = hasBuild,
          hasTestingCapability = hasTest,
          status = status,
          evidence = evidence,
          limitation = limit,
        )
    }

    // Pool 2: All 7 new SkillModuleId integrations
    SkillModuleId.entries.forEach { mod ->
      val (capClass, status, evidence, limit) =
        when (mod) {
          SkillModuleId.AGENT_MEMORY ->
            Quad(
              CapabilityClass.LOCAL_DETERMINISTIC,
              GateStatus.VERIFIED,
              "On-device Kotlin A-F memory store with secret scrubbing, deduplication, and provenance.",
              "Optional external Node.js :3111 connector is ${if (backendCfg.agentMemoryUrl.isNotBlank()) "configured (unprobed)" else "not configured"}.",
            )
          SkillModuleId.OPENVIKING ->
            Quad(
              CapabilityClass.LOCAL_DETERMINISTIC,
              GateStatus.VERIFIED,
              "Clean-room Kotlin viking:// L0/L1/L2 URI resolver and tiered local loader.",
              "Optional external OpenViking HTTP API is ${if (backendCfg.openVikingUrl.isNotBlank()) "configured (unprobed)" else "not configured"}.",
            )
          SkillModuleId.SCIENTIFIC_SKILLS ->
            Quad(
              CapabilityClass.LOCAL_DETERMINISTIC,
              GateStatus.VERIFIED,
              "On-demand local skill metadata catalog & structured evidence synthesizer.",
              "Does not execute external Python scientific notebooks inside APK.",
            )
          SkillModuleId.DIAGRAM_DESIGN ->
            Quad(
              CapabilityClass.LOCAL_DETERMINISTIC,
              GateStatus.VERIFIED,
              "Self-contained HTML+SVG renderer and file exporter inside app storage.",
              "Exports diagrams cleanly; browser/viewer rendering depends on host viewer.",
            )
          SkillModuleId.CYBERSECURITY_SKILLS ->
            Quad(
              CapabilityClass.LOCAL_DETERMINISTIC,
              GateStatus.VERIFIED,
              "Authorized read-only PackageManager, HTTPS config, and secret-leak defensive audit.",
              "Read-only defensive checks only; no offensive exploitation or external pentesting.",
            )
          SkillModuleId.HARNESS_ENGINEERING ->
            Quad(
              CapabilityClass.LOCAL_DETERMINISTIC,
              GateStatus.VERIFIED,
              "Tracks task IDs, retries, deduplication, approval gates, and verification status.",
              "Framework/coordinator only — does not substitute for device runtime tests.",
            )
          SkillModuleId.BROWSER_USE ->
            Quad(
              CapabilityClass.REMOTE_BACKEND_REQUIRED,
              if (backendCfg.browserUseUrl.isNotBlank()) GateStatus.NOT_VERIFIED else GateStatus.FAILED_BLOCKED,
              if (backendCfg.browserUseUrl.isNotBlank()) "Remote HTTPS endpoint configured; live CDP probe required."
              else "Remote HTTPS Browser Use backend URL not configured (no Chromium/Python in APK).",
              "Requires external authenticated Python/Chromium CDP server.",
            )
        }
      entries +=
        AgentCapabilityAuditEntry(
          id = mod.name.lowercase(),
          name = mod.displayName,
          role = mod.repoSlug,
          pool = AgentPool.NEW_SKILL_7,
          capabilityClass = capClass,
          hasSourceAccess = mod == SkillModuleId.CYBERSECURITY_SKILLS || mod == SkillModuleId.DIAGRAM_DESIGN,
          hasInternalTerminalAccess = false,
          hasBuildCapability = false,
          hasTestingCapability = mod == SkillModuleId.HARNESS_ENGINEERING || mod == SkillModuleId.CYBERSECURITY_SKILLS,
          status = status,
          evidence = evidence,
          limitation = limit,
        )
    }

    return entries
  }

  /**
   * Blocks exaggerated or unverified completion claims.
   */
  fun detectFalseSuccessClaim(
    claimText: String,
    hasBuildArtifact: Boolean,
    hasDeviceTestEvidence: Boolean,
    internalRuntimeUsed: Boolean,
    isReleaseKeySigned: Boolean = false,
  ): FalseSuccessCheckResult {
    val low = claimText.lowercase()
    val violations = mutableListOf<String>()

    if (!hasBuildArtifact && (low.contains("apk ready") || low.contains("apk প্রস্তুত") || low.contains("build success") || low.contains("বিল্ড সফল"))) {
      violations += "Claimed APK/build success without a verified APK artifact."
    }
    if (!hasDeviceTestEvidence && (low.contains("device tested") || low.contains("runtime verified") || low.contains("fully tested") || low.contains("ডিভাইসে টেস্ট সম্পন্ন"))) {
      violations += "Claimed device/runtime testing completed without real device or emulator evidence."
    }
    if (!internalRuntimeUsed && (low.contains("internal runtime verified") || low.contains("internal terminal ok"))) {
      violations += "Claimed internal runtime verified while internal runtime was not executed."
    }
    if (!isReleaseKeySigned && (low.contains("signed release apk") || low.contains("production release ready") || low.contains("play store ready"))) {
      violations += "Claimed production/signed release APK when artifact is debug-signed or unverified."
    }

    return FalseSuccessCheckResult(
      isFalseClaim = violations.isNotEmpty(),
      violations = violations,
    )
  }

  /**
   * Real `system_audit` execution used by GeminiLive `run_background_task` and the Skills Hub UI.
   */
  fun runFullSystemAudit(
    ctx: Context,
    activeProject: AppBuilderProject? = null,
    securityAuditApproved: Boolean = false,
  ): FullSystemAuditReport {
    val rtReport = LxrInternalRuntimeExecutor.runInternalRuntimeSelfTest(ctx)
    val agents = auditAll22Agents(ctx)
    val gateReport = activeProject?.let { LxrAppEngineeringQualityGate.evaluateProject(it) }
    val secReport =
      LxrCybersecurityAuditEngine.runDefensiveAudit(
        ctx = ctx,
        backendConfig = LxrMasterSkillOrchestrator.loadBackendConfig(ctx),
        explicitUserApproved = securityAuditApproved,
      )

    val verifiedAgents = agents.count { it.status == GateStatus.VERIFIED }
    val notVerifiedAgents = agents.count { it.status == GateStatus.NOT_VERIFIED }
    val blockedAgents = agents.count { it.status == GateStatus.FAILED_BLOCKED }

    val summary =
      buildString {
        appendLine("=== L.X.R PRO v2.70.6 REAL SYSTEM AUDIT ===")
        appendLine(rtReport.summaryText)
        appendLine()
        appendLine("22-Agent Matrix: Total=${agents.size} (Existing=${agents.count { it.pool == AgentPool.EXISTING_15 }}, NewSkills=${agents.count { it.pool == AgentPool.NEW_SKILL_7 }})")
        appendLine("Status Counts: VERIFIED=$verifiedAgents | NOT VERIFIED=$notVerifiedAgents | FAILED/BLOCKED=$blockedAgents")
        if (gateReport != null) {
          appendLine()
          appendLine(gateReport.summaryText)
        } else {
          appendLine()
          appendLine("App Builder Quality Gate: NOT VERIFIED (no active project loaded)")
        }
        appendLine()
        appendLine("Security Audit: ${if (secReport.authorized) "High/Critical=${secReport.highOrCriticalCount}, ScannedPerms=${secReport.scannedPermissionsCount}" else "NOT VERIFIED (explicit user authorization required)"}")
        appendLine("Device Install / Runtime Launch Smoke Test: NOT VERIFIED (requires physical device or emulator)")
      }.trim()

    return FullSystemAuditReport(
      internalRuntimeReport = rtReport,
      agents = agents,
      qualityGateReport = gateReport,
      securitySummary = secReport.summaryText,
      summaryText = summary,
    )
  }

  private data class Octet<A, B, C, D, E, F, G, H>(
    val a: A, val b: B, val c: C, val d: D, val e: E, val f: F, val g: G, val h: H,
  )

  private data class Quad<A, B, C, D>(
    val a: A, val b: B, val c: C, val d: D,
  )
}
