package com.example.skills

/**
 * Core data models for L.X.R Pro v2.70.5 Seven Advanced GitHub Agent Skills Integration.
 * Strictly follows zero-placeholder rules and honest lifecycle states.
 */
enum class SkillModuleId(
  val displayName: String,
  val repoSlug: String,
  val repoUrl: String,
  val license: String,
  val runtimeRequirement: String,
  val androidCompatibility: String,
  val requiresExternalBackend: Boolean,
  val defaultBackendHint: String,
  val architectureSummary: String,
) {
  BROWSER_USE(
    displayName = "Browser Use",
    repoSlug = "browser-use/browser-use",
    repoUrl = "https://github.com/browser-use/browser-use",
    license = "MIT",
    runtimeRequirement = "Python + Chromium (CDP) / Remote Cloud Backend",
    androidCompatibility = "Remote HTTPS controller only (no Chromium/Python in APK)",
    requiresExternalBackend = true,
    defaultBackendHint = "https://your-browser-use-backend.example/api/v1",
    architectureSummary = "Authenticated remote browser automation controller with mandatory pre/post page-state verification.",
  ),
  AGENT_MEMORY(
    displayName = "AgentMemory",
    repoSlug = "rohitg00/agentmemory",
    repoUrl = "https://github.com/rohitg00/agentmemory",
    license = "Apache-2.0",
    runtimeRequirement = "Local Kotlin store (on-device) + Optional Node.js >=20/iii-engine REST :3111",
    androidCompatibility = "Native Kotlin A-F store + optional HTTPS REST connector (no Node.js in APK)",
    requiresExternalBackend = false,
    defaultBackendHint = "https://your-agentmemory-host.example:3111",
    architectureSummary = "Persistent Categories A-F local-first memory with secret scrubbing, deduplication, and provenance.",
  ),
  SCIENTIFIC_SKILLS(
    displayName = "Scientific Agent Skills",
    repoSlug = "K-Dense-AI/scientific-agent-skills",
    repoUrl = "https://github.com/K-Dense-AI/scientific-agent-skills",
    license = "MIT",
    runtimeRequirement = "On-demand skill catalog (SKILL.md metadata pattern; no bulk install)",
    androidCompatibility = "100% Native Kotlin lazy loader + structured evidence synthesizer",
    requiresExternalBackend = false,
    defaultBackendHint = "",
    architectureSummary = "On-demand research skill catalog separating verified evidence, hypotheses, conflicts, and high-stakes cautions.",
  ),
  DIAGRAM_DESIGN(
    displayName = "Diagram Design",
    repoSlug = "cathrynlavery/diagram-design",
    repoUrl = "https://github.com/cathrynlavery/diagram-design",
    license = "MIT",
    runtimeRequirement = "Self-contained HTML + SVG (zero build step)",
    androidCompatibility = "100% Native Kotlin HTML+SVG renderer & file exporter",
    requiresExternalBackend = false,
    defaultBackendHint = "",
    architectureSummary = "Generates real LxR architecture, workflow, flowchart, sequence, and data-flow diagrams (4px grid, 1 accent, XSS-safe).",
  ),
  CYBERSECURITY_SKILLS(
    displayName = "Anthropic Cybersecurity Skills",
    repoSlug = "mukul975/Anthropic-Cybersecurity-Skills",
    repoUrl = "https://github.com/mukul975/Anthropic-Cybersecurity-Skills",
    license = "Apache-2.0",
    runtimeRequirement = "Defensive audit rule specs (zero untrusted code execution)",
    androidCompatibility = "100% Native Kotlin defensive Android/config/secret audit engine",
    requiresExternalBackend = false,
    defaultBackendHint = "",
    architectureSummary = "Explicit-authorization defensive audit of manifest permissions, exported flags, HTTPS rules, and secret patterns.",
  ),
  HARNESS_ENGINEERING(
    displayName = "Awesome Harness Engineering",
    repoSlug = "walkinglabs/awesome-harness-engineering",
    repoUrl = "https://github.com/walkinglabs/awesome-harness-engineering",
    license = "CC0-1.0",
    runtimeRequirement = "Curated architecture patterns (not a standalone runtime)",
    androidCompatibility = "100% Native Kotlin reliability, retry, dedup & verification harness",
    requiresExternalBackend = false,
    defaultBackendHint = "",
    architectureSummary = "Tracks TASK ID, status, agent, skill, execution result, verification result, errors, retries, and final response.",
  ),
  OPENVIKING(
    displayName = "OpenViking",
    repoSlug = "volcengine/OpenViking",
    repoUrl = "https://github.com/volcengine/OpenViking",
    license = "AGPL-3.0 (clean-room Kotlin adapter; zero AGPL source copied)",
    runtimeRequirement = "Local viking:// L0/L1/L2 index + Optional external OpenViking HTTP API",
    androidCompatibility = "Clean-room Kotlin URI/tiered loader + optional HTTPS REST connector",
    requiresExternalBackend = false,
    defaultBackendHint = "https://your-openviking-host.example/api/v1",
    architectureSummary = "Virtual viking:// URI hierarchy loading L0 abstract -> L1 overview -> L2 detail on demand with single-owner memory coordination.",
  ),
}

enum class SkillLifecycleState(val label: String, val isOperational: Boolean) {
  NOT_INSTALLED("NOT INSTALLED", false),
  DISCOVERED("DISCOVERED", false),
  COMPATIBILITY_CHECKED("COMPATIBILITY CHECKED", false),
  CONFIGURED("CONFIGURED", false),
  CONNECTED("CONNECTED", true),
  TESTING("TESTING", false),
  VERIFIED("VERIFIED", true),
  FAILED("FAILED", false),
  DISABLED("DISABLED", false),
}

enum class PermissionLevel(
  val level: Int,
  val label: String,
  val requiresExplicitApproval: Boolean,
  val description: String,
) {
  LEVEL_1_READ_ONLY(1, "READ ONLY", false, "Information retrieval, inspection, and non-mutating analysis."),
  LEVEL_2_REVERSIBLE(2, "REVERSIBLE", false, "Local actions that can be safely undone or deleted."),
  LEVEL_3_SENSITIVE(3, "SENSITIVE", true, "Account changes, messages, external submissions, security audits, or private-data access."),
  LEVEL_4_DESTRUCTIVE(4, "DESTRUCTIVE", true, "Permanent deletion, financial transactions, or irreversible system changes."),
}

enum class AgentMemoryCategory(
  val code: String,
  val title: String,
  val ownerLayer: String,
  val ttlHours: Long,
) {
  A_USER_PREFERENCES("A", "User-approved persistent preferences", "OPENVIKING_CANONICAL_WITH_AGENTMEMORY_INDEX", 0L),
  B_PROJECT_ARCHITECTURE("B", "Project architecture and configuration", "OPENVIKING_CANONICAL", 0L),
  C_TASKS_AND_DECISIONS("C", "Previous tasks and decisions", "AGENT_MEMORY_CANONICAL", 0L),
  D_VERIFIED_SOLUTIONS("D", "Verified solutions", "OPENVIKING_CANONICAL_WITH_AGENTMEMORY_INDEX", 0L),
  E_FAILED_ATTEMPTS_LESSONS("E", "Failed attempts and lessons", "AGENT_MEMORY_CANONICAL", 0L),
  F_TEMPORARY_TASK_CONTEXT("F", "Temporary task context", "AGENT_MEMORY_EPHEMERAL", 24L),
}

enum class OrchestratorPhase {
  THINK,
  UNDERSTAND,
  ANALYZE,
  SELECT_SKILL,
  DECIDE,
  EXECUTE,
  VERIFY,
  RESPOND,
}

data class SkillModuleStatus(
  val id: SkillModuleId,
  val lifecycleState: SkillLifecycleState,
  val backendConfigured: Boolean,
  val backendReachable: Boolean,
  val lastVerifiedMs: Long,
  val lastError: String,
  val testSummary: String,
  val activationEnabled: Boolean = true,
)

data class HarnessTaskRecord(
  val taskId: String,
  val status: String, // PENDING, RUNNING, AWAITING_APPROVAL, VERIFIED_DONE, UNVERIFIED, FAILED, DUPLICATE_SKIPPED
  val selectedAgent: String,
  val selectedSkill: SkillModuleId?,
  val executionResult: String,
  val verificationResult: String,
  val errorDetails: String,
  val finalResponse: String,
  val permissionLevel: PermissionLevel,
  val attempts: Int,
  val maxRetries: Int,
  val phasesCompleted: List<OrchestratorPhase>,
  val timestampMs: Long,
  val degradedCapabilityNote: String = "",
)

data class BackendConnectorConfig(
  val browserUseUrl: String = "",
  val browserUseApiKey: String = "",
  val agentMemoryUrl: String = "",
  val agentMemoryApiKey: String = "",
  val openVikingUrl: String = "",
  val openVikingApiKey: String = "",
)

object LxrSkillPolicyCatalog {
  val MEMORY_OWNERSHIP_POLICY_TABLE: Map<AgentMemoryCategory, String> =
    AgentMemoryCategory.entries.associateWith { it.ownerLayer }

  fun inspectRepoSummaryText(): String =
    SkillModuleId.entries.joinToString("\n") { m ->
      "${m.displayName} (${m.repoSlug}) | License: ${m.license} | ExternalBackendRequired: ${m.requiresExternalBackend} | ${m.androidCompatibility}"
    }
}
