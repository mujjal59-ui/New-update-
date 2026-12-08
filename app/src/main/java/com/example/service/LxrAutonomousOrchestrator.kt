package com.example.service

import android.content.Context
import com.example.data.Store
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

enum class TaskComplexityTier(val labelBn: String) {
  FAST_SINGLE("একক দ্রুত রুট"),
  SPECIALIZED("বিশেষজ্ঞ এজেন্ট"),
  MULTI_AGENT_PARALLEL("সমান্তরাল মাল্টি-এজেন্ট"),
}

data class AutonomousTaskReport(
  val prompt: String,
  val tier: TaskComplexityTier,
  val selectedAgentIds: List<String>,
  val agentOutputs: List<AgentExecutionOutput>,
  val verificationGate: AgentExecutionOutput,
  val finalSummaryBn: String,
  val totalLatencyMs: Long,
)

enum class TaskRoutingDomain(val labelBn: String) {
  GENERAL_ONLY("১৫টি জেনারেল এজেন্ট পুল"),
  YOUTUBE_ONLY("১৬টি ইউটিউব চ্যানেল এজেন্ট পুল"),
  AMBIGUOUS_ASK_ONE_QUESTION("দ্বিমুখী অনুরোধ — বসের ১টি স্পষ্টীকরণ প্রয়োজন"),
}

data class TaskRoutingDecision(
  val domain: TaskRoutingDomain,
  val delegatePool: AgentDomainPool?,
  val youtubeSignals: List<String>,
  val generalSignals: List<String>,
  val clarificationQuestionBn: String? = null,
)

/**
 * Central Autonomous Task Orchestrator.
 * Classifies task complexity, selects matching specialist agents from [LxrSpecialistRegistry],
 * executes independent agents concurrently under SupervisorJob with hard timeout, and validates
 * the merged output through [VerificationCritiqueGateAgent] + [DocumentationSummaryAgent].
 */
object LxrAutonomousOrchestrator {
  private val YOUTUBE_DOMAIN_KEYWORDS =
    listOf(
      "youtube", "ইউটিউব", "channel", "চ্যানেল", "thumbnail", "থাম্বনেইল",
      "ctr", "outlier", "watch time", "subscriber", "সাবস্ক্রাইব",
      "playlist", "প্লেলিস্ট", "comment reply", "shorts", "শর্টস", "monetization",
    )

  private val GENERAL_DOMAIN_KEYWORDS =
    listOf(
      "whatsapp", "imo", "messenger", "loan", "হাওলাত", "mess", "মেস", "bazar", "বাজার",
      "alarm", "অ্যালার্ম", "python", "kotlin", "android", "java", "typescript", "javascript",
      "osint", "math", "সমীকরণ", "wifi", "bluetooth", "gps", "termux", "hardware", "হার্ডওয়্যার",
    )

  fun routeTaskDomain(prompt: String): TaskRoutingDecision {
    val clean = prompt.trim().lowercase(Locale.ROOT)
    val ytHits = YOUTUBE_DOMAIN_KEYWORDS.filter { matchesKeyword(clean, it) }
    val genHits = GENERAL_DOMAIN_KEYWORDS.filter { matchesKeyword(clean, it) }
    return when {
      ytHits.isNotEmpty() && genHits.isNotEmpty() ->
        TaskRoutingDecision(
          domain = TaskRoutingDomain.AMBIGUOUS_ASK_ONE_QUESTION,
          delegatePool = null,
          youtubeSignals = ytHits,
          generalSignals = genHits,
          clarificationQuestionBn =
            "বস, এই কাজে সাধারণ ফোন/কোডিং এজেন্ট নাকি ১৬টি YouTube চ্যানেল এজেন্ট আগে চালাবো?",
        )
      ytHits.isNotEmpty() ->
        TaskRoutingDecision(
          domain = TaskRoutingDomain.YOUTUBE_ONLY,
          delegatePool = AgentDomainPool.YOUTUBE_16,
          youtubeSignals = ytHits,
          generalSignals = emptyList(),
        )
      else ->
        TaskRoutingDecision(
          domain = TaskRoutingDomain.GENERAL_ONLY,
          delegatePool = AgentDomainPool.GENERAL_15,
          youtubeSignals = emptyList(),
          generalSignals = genHits,
        )
    }
  }

  fun classifyComplexity(prompt: String): TaskComplexityTier {
    val clean = prompt.trim().lowercase(Locale.ROOT)
    val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    val matchedDomains = countMatchedDomains(clean)
    return when {
      matchedDomains >= 2 || words.size >= 14 || clean.contains("এবং") || clean.contains(" and ") ->
        TaskComplexityTier.MULTI_AGENT_PARALLEL
      matchedDomains == 1 || words.size >= 5 ->
        TaskComplexityTier.SPECIALIZED
      else ->
        TaskComplexityTier.FAST_SINGLE
    }
  }

  fun selectAgents(prompt: String, tier: TaskComplexityTier = classifyComplexity(prompt)): List<LxrSpecialistAgent> {
    val lower = prompt.lowercase(Locale.ROOT)
    val scored =
      LxrSpecialistRegistry.ALL_AGENTS.mapNotNull { agent ->
        if (agent.id == "intent_planner" || agent.id == "verification_critique" || agent.id == "documentation_summary") {
          return@mapNotNull null
        }
        val hits = agent.keywords.count { kw -> matchesKeyword(lower, kw) }
        if (hits > 0) agent to hits else null
      }.sortedByDescending { it.second }.map { it.first }.toMutableList()

    if (ReasoningAndMathAgent.extractMathCandidate(prompt) != null) {
      LxrSpecialistRegistry.findById("reasoning_math")?.let { mathAgent ->
        if (scored.none { it.id == mathAgent.id }) scored.add(0, mathAgent)
      }
    }
    if (scored.isEmpty()) {
      LxrSpecialistRegistry.findById("extra_critical_reasoning")?.let { scored.add(it) }
    }
    return when (tier) {
      TaskComplexityTier.FAST_SINGLE -> scored.take(1)
      TaskComplexityTier.SPECIALIZED -> scored.take(2)
      TaskComplexityTier.MULTI_AGENT_PARALLEL -> {
        val planner = LxrSpecialistRegistry.findById("intent_planner")
        (listOfNotNull(planner) + scored).distinctBy { it.id }.take(4)
      }
    }
  }

  fun executeAutonomousTask(
    ctx: Context,
    prompt: String,
    screenContext: String = "",
    recordInMonitor: Boolean = false,
  ): AutonomousTaskReport {
    val startMs = System.currentTimeMillis()
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isBlank()) {
      val emptyGate =
        AgentExecutionOutput(
          agentId = "verification_critique",
          agentNameBn = "ভেরিফিকেশন গেট",
          succeeded = false,
          summaryBn = "কোনো কাজের নির্দেশনা দেওয়া হয়নি বস।",
        )
      return AutonomousTaskReport(
        prompt = "",
        tier = TaskComplexityTier.FAST_SINGLE,
        selectedAgentIds = emptyList(),
        agentOutputs = emptyList(),
        verificationGate = emptyGate,
        finalSummaryBn = "কোনো কাজের নির্দেশনা দেওয়া হয়নি বস।",
        totalLatencyMs = 0L,
      )
    }

    val tier = classifyComplexity(cleanPrompt)
    val agents = selectAgents(cleanPrompt, tier)
    val (matchedApiCategory, matchedApis) = LxrPublicApiBrainRegistry.selectRelevantApis(cleanPrompt, maxResults = 3)
    val apiBrainHint =
      if (matchedApis.isNotEmpty()) {
        "Brain 51-Category API Match: ${matchedApiCategory.titleEn} -> ${matchedApis.joinToString(", ") { "${it.name} [${it.authType.labelEn}]" }}"
      } else ""
    val enrichedScreenContext =
      listOfNotNull(screenContext.takeIf { it.isNotBlank() }, apiBrainHint.takeIf { it.isNotBlank() })
        .joinToString("\n")
    val taskId = "task_" + java.util.UUID.randomUUID().toString().take(8)
    val selectedCodes = agents.mapNotNull { LxrSpecialistRegistry.codeForAgentId(it.id) }

    LxrSpecialistRegistry.markAgentRunning(LxrAgentCode.ORCHESTRATOR, cleanPrompt)
    LxrCriticalTaskCheckpointStore.saveCheckpoint(
      ctx,
      CriticalTaskCheckpoint(
        taskId = taskId,
        prompt = cleanPrompt,
        stepLabel = "ORCHESTRATOR_ROUTING",
        completedAgents = listOf(LxrAgentCode.ORCHESTRATOR.name),
        pendingAgents = agents.map { it.id },
        partialSummary = "নির্বাচিত এজেন্ট: ${agents.joinToString(", ") { it.id }} | ${apiBrainHint.ifBlank { "Native Route" }}",
        status = TaskExecutionStatus.ROUTING.name,
        updatedAtMs = System.currentTimeMillis(),
      ),
    )

    val outputs =
      runBlocking(Dispatchers.IO + SupervisorJob()) {
        agents.map { agent ->
          async {
            val mappedCode = LxrSpecialistRegistry.codeForAgentId(agent.id)
            if (mappedCode != null) LxrSpecialistRegistry.markAgentRunning(mappedCode, cleanPrompt)
            val out =
              withTimeoutOrNull(18_000L) {
                runCatching { agent.execute(ctx, cleanPrompt, enrichedScreenContext) }
                  .getOrElse { t ->
                    AgentExecutionOutput(
                      agentId = agent.id,
                      agentNameBn = agent.displayNameBn,
                      succeeded = false,
                      summaryBn = "এজেন্ট ত্রুটি (${agent.id}): ${LxrSecretRedactor.redactSecrets(t.message.orEmpty())}",
                    )
                  }
              } ?: AgentExecutionOutput(
                agentId = agent.id,
                agentNameBn = agent.displayNameBn,
                succeeded = false,
                summaryBn = "${agent.displayNameBn} সময়সীমা অতিক্রম করেছে (Timeout)।",
              )
            if (mappedCode != null) LxrSpecialistRegistry.recordExecution(mappedCode, cleanPrompt, out)
            out
          }
        }.awaitAll()
      }

    LxrSpecialistRegistry.recordExecution(
      LxrAgentCode.ORCHESTRATOR,
      cleanPrompt,
      AgentExecutionOutput(
        agentId = "autonomous_orchestrator",
        agentNameBn = LxrAgentCode.ORCHESTRATOR.titleBn,
        succeeded = outputs.any { it.succeeded },
        summaryBn = "সমন্বিত এজেন্ট (${agents.size}টি): ${agents.joinToString(", ") { it.id }} | API রুট: ${matchedApiCategory.titleEn}",
        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
      ),
    )

    val combinedRaw =
      buildString {
        appendLine("🧭 অরকেস্ট্রেশন স্তর: ${tier.labelBn} (${agents.size}টি এজেন্ট)")
        if (apiBrainHint.isNotBlank()) appendLine("🌐 $apiBrainHint")
        outputs.forEach { out ->
          appendLine()
          appendLine("【${out.agentNameBn}】 (${if (out.succeeded) "সফল" else "সতর্কতা"} • ${out.latencyMs}ms)")
          appendLine(out.summaryBn)
        }
      }.trim()

    val critiqueAgent = VerificationCritiqueGateAgent()
    LxrSpecialistRegistry.markAgentRunning(LxrAgentCode.QA_AGENT, cleanPrompt)
    val gateResult = critiqueAgent.execute(ctx, cleanPrompt, combinedRaw)
    LxrSpecialistRegistry.recordExecution(LxrAgentCode.QA_AGENT, cleanPrompt, gateResult)

    val docAgent = DocumentationSummaryAgent()
    val docInput =
      if (gateResult.findings.isEmpty()) combinedRaw
      else "$combinedRaw\n\n🛡️ ${gateResult.summaryBn}"
    LxrSpecialistRegistry.markAgentRunning(LxrAgentCode.TECH_DOCS, cleanPrompt)
    val finalDoc = docAgent.execute(ctx, cleanPrompt, docInput)
    LxrSpecialistRegistry.recordExecution(LxrAgentCode.TECH_DOCS, cleanPrompt, finalDoc)
    val totalMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

    val finalCheckpointStatus =
      when {
        outputs.isEmpty() -> TaskExecutionStatus.FAILED.name
        gateResult.succeeded && outputs.all { it.succeeded } -> TaskExecutionStatus.COMPLETED.name
        outputs.any { it.succeeded } -> TaskExecutionStatus.PARTIALLY_COMPLETED.name
        else -> TaskExecutionStatus.FAILED.name
      }
    LxrCriticalTaskCheckpointStore.saveCheckpoint(
      ctx,
      CriticalTaskCheckpoint(
        taskId = taskId,
        prompt = cleanPrompt,
        stepLabel = "QA_VERIFIED_DONE",
        completedAgents = (selectedCodes.map { it.name } + listOf(LxrAgentCode.QA_AGENT.name, LxrAgentCode.TECH_DOCS.name)).distinct(),
        pendingAgents = emptyList(),
        partialSummary = finalDoc.summaryBn.take(400),
        status = finalCheckpointStatus,
        updatedAtMs = System.currentTimeMillis(),
      ),
    )

    if (recordInMonitor) {
      runCatching {
        LxrBackgroundTaskManager.enqueueBackgroundTask(
          ctx = ctx,
          command = "autonomous_orchestration",
          targetApp = agents.joinToString(",") { it.id },
          operation = "স্বয়ংক্রিয় মাল্টি-এজেন্ট কাজ (${tier.labelBn})",
          scheduleOsJob = false,
          requiresCompletionReport = false,
        ) {
          finalDoc.summaryBn to outputs.flatMap { it.files }
        }
      }
    }

    return AutonomousTaskReport(
      prompt = cleanPrompt,
      tier = tier,
      selectedAgentIds = agents.map { it.id },
      agentOutputs = outputs,
      verificationGate = gateResult,
      finalSummaryBn = finalDoc.summaryBn,
      totalLatencyMs = totalMs,
    )
  }

  fun executeSingleSpecialistAgent(
    ctx: Context,
    code: LxrAgentCode,
    prompt: String,
    sharedContext: String = "",
  ): AgentExecutionOutput {
    val cleanPrompt = prompt.trim().ifBlank { "${code.name}: সেলফ-ডায়াগনস্টিক ও সক্ষমতা পরীক্ষা করো" }
    val recvMs = System.currentTimeMillis()
    val out = LxrSpecialistRegistry.executeByCode(ctx, code, cleanPrompt, sharedContext)
    val status = if (out.succeeded) TaskExecutionStatus.COMPLETED else TaskExecutionStatus.FAILED
    LxrExecutionMonitor.record(
      LxrExecutionTelemetryRecord(
        taskId = "agent_${code.name.lowercase(Locale.ROOT)}_" + java.util.UUID.randomUUID().toString().take(6),
        receivedTimeMs = recvMs,
        startTimeMs = recvMs,
        selectedAgents = listOf(code),
        selectedProvider = LxrProviderGateway.activeProviderDisplayId,
        selectedModel = Store.extraCriticalModel(ctx),
        status = status,
        verificationResult = out.summaryBn.take(160),
        totalDurationMs = out.latencyMs.coerceAtLeast(1L),
        failureReason = if (!out.succeeded) out.summaryBn.take(140) else null,
      )
    )
    return out
  }

  private fun matchesKeyword(lower: String, kw: String): Boolean {
    if (kw.length <= 4 && kw.all { it.isLetter() && it.code < 128 }) {
      return Regex("""\b${Regex.escape(kw)}\b""").containsMatchIn(lower)
    }
    return lower.contains(kw)
  }

  private fun countMatchedDomains(lower: String): Int {
    var count = 0
    for (agent in LxrSpecialistRegistry.ALL_AGENTS) {
      if (agent.id == "intent_planner" || agent.id == "verification_critique" || agent.id == "documentation_summary") {
        continue
      }
      if (agent.keywords.any { matchesKeyword(lower, it) }) {
        count += 1
      }
    }
    return count
  }
}

data class CriticalTaskCheckpoint(
  val taskId: String,
  val prompt: String,
  val stepLabel: String,
  val completedAgents: List<String>,
  val pendingAgents: List<String>,
  val partialSummary: String,
  val status: String,
  val updatedAtMs: Long,
)

object LxrCriticalTaskCheckpointStore {
  private const val FILE_NAME = "lxr_critical_tasks.json"
  private val lock = Any()

  private fun fileFor(ctx: Context): java.io.File = java.io.File(ctx.filesDir, FILE_NAME)

  fun saveCheckpoint(ctx: Context, cp: CriticalTaskCheckpoint) {
    synchronized(lock) {
      runCatching {
        val current = loadCheckpoints(ctx).filterNot { it.taskId == cp.taskId }.toMutableList()
        current.add(0, cp)
        val capped = current.take(20)
        val arr = org.json.JSONArray()
        capped.forEach { item ->
          arr.put(
            org.json.JSONObject()
              .put("taskId", item.taskId)
              .put("prompt", item.prompt)
              .put("stepLabel", item.stepLabel)
              .put("completedAgents", org.json.JSONArray(item.completedAgents))
              .put("pendingAgents", org.json.JSONArray(item.pendingAgents))
              .put("partialSummary", LxrSecretRedactor.redactSecrets(item.partialSummary))
              .put("status", item.status)
              .put("updatedAtMs", item.updatedAtMs)
          )
        }
        fileFor(ctx).writeText(arr.toString(), Charsets.UTF_8)
      }
    }
  }

  fun loadCheckpoints(ctx: Context): List<CriticalTaskCheckpoint> {
    synchronized(lock) {
      return runCatching {
        val f = fileFor(ctx)
        if (!f.exists()) return@runCatching emptyList()
        val arr = org.json.JSONArray(f.readText(Charsets.UTF_8))
        (0 until arr.length()).mapNotNull { idx ->
          val o = arr.optJSONObject(idx) ?: return@mapNotNull null
          fun listOfStrings(key: String): List<String> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf { it.isNotBlank() } }
          }
          CriticalTaskCheckpoint(
            taskId = o.optString("taskId"),
            prompt = o.optString("prompt"),
            stepLabel = o.optString("stepLabel"),
            completedAgents = listOfStrings("completedAgents"),
            pendingAgents = listOfStrings("pendingAgents"),
            partialSummary = o.optString("partialSummary"),
            status = o.optString("status"),
            updatedAtMs = o.optLong("updatedAtMs"),
          )
        }
      }.getOrDefault(emptyList())
    }
  }

  fun resumeInterruptedTask(ctx: Context, taskId: String): CriticalNetworkResult? {
    val cp = loadCheckpoints(ctx).firstOrNull { it.taskId == taskId } ?: return null
    return LxrCriticalNetworkEngine.executeWithCriticalNetwork(ctx, cp.prompt)
  }

  fun clearForTest(ctx: Context) {
    synchronized(lock) {
      runCatching { fileFor(ctx).delete() }
    }
  }
}

/**
 * 10-State Execution Lifecycle (Master Critical Network Specification)
 */
enum class TaskExecutionStatus(val labelBn: String) {
  QUEUED("কিউতে আছে"),
  ANALYZING("ইনটেন্ট বিশ্লেষণ চলছে"),
  ROUTING("এজেন্ট ও নেটওয়ার্ক রুট নির্বাচন"),
  EXECUTING("এজেন্ট কাজ করছে"),
  RETRYING("অটো রিট্রাই ও রুট বদল চলছে"),
  VERIFYING("QA গেট ও যাচাই চলছে"),
  WAITING_FOR_PERMISSION("অনুমতির অপেক্ষায়"),
  COMPLETED("যাচাইকৃত সম্পন্ন"),
  PARTIALLY_COMPLETED("আংশিক সম্পন্ন"),
  FAILED("ব্যর্থ"),
}

data class LxrExecutionTelemetryRecord(
  val taskId: String,
  val receivedTimeMs: Long,
  val startTimeMs: Long,
  val selectedAgents: List<LxrAgentCode>,
  val selectedProvider: String,
  val selectedModel: String,
  val status: TaskExecutionStatus,
  val verificationResult: String,
  val totalDurationMs: Long,
  val failureReason: String? = null,
)

object LxrExecutionMonitor {
  private val records = java.util.concurrent.CopyOnWriteArrayList<LxrExecutionTelemetryRecord>()

  fun record(entry: LxrExecutionTelemetryRecord) {
    records.add(0, entry)
    while (records.size > 40) {
      runCatching { records.removeAt(records.lastIndex) }
    }
  }

  fun recent(limit: Int = 10): List<LxrExecutionTelemetryRecord> =
    records.take(limit.coerceIn(1, 40))

  fun formatSummaryBn(limit: Int = 5): String {
    val list = recent(limit)
    if (list.isEmpty()) return ""
    val fmt = java.text.SimpleDateFormat("hh:mm:ss a", Locale("bn", "BD"))
    return buildString {
      appendLine("🧠 LXR Critical Network টেলিমেট্রি (${list.size}টি):")
      list.forEachIndexed { idx, r ->
        val agentList = r.selectedAgents.joinToString("+") { it.name }
        appendLine(
          "${idx + 1}. [${r.status.name}] $agentList | ${r.selectedProvider}/${r.selectedModel} | ${r.totalDurationMs}ms | ${fmt.format(java.util.Date(r.receivedTimeMs))}",
        )
        if (r.verificationResult.isNotBlank()) {
          appendLine("   QA: ${r.verificationResult.take(140)}")
        }
        if (!r.failureReason.isNullOrBlank()) {
          appendLine("   ত্রুটি: ${LxrSecretRedactor.redactSecrets(r.failureReason).take(120)}")
        }
      }
    }.trim()
  }

  fun clearForTest() {
    records.clear()
  }
}

data class CriticalNetworkResult(
  val taskId: String,
  val activatedCriticalNetwork: Boolean,
  val status: TaskExecutionStatus,
  val selectedAgents: List<LxrAgentCode>,
  val report: AutonomousTaskReport,
  val summaryBn: String,
)

/**
 * Advanced Critical Network Engine:
 * Automatically activates when complexity >= SPECIALIZED/MULTI_AGENT_PARALLEL or coding/security/research/planning
 * domains are detected; coordinates Planning -> Research/Specialists -> Code Security -> QA Gate + Docs;
 * records full 10-field [LxrExecutionMonitor] telemetry.
 */
object LxrCriticalNetworkEngine {
  fun shouldActivateCriticalNetwork(prompt: String): Boolean {
    val lower = prompt.trim().lowercase(Locale.ROOT)
    val tier = LxrAutonomousOrchestrator.classifyComplexity(prompt)
    if (tier != TaskComplexityTier.FAST_SINGLE) return true
    val criticalTriggers =
      listOf(
        "architecture", "debug", "fix", "refactor", "security", "audit", "research",
        "python", "kotlin", "java", "typescript", "javascript", "roadmap", "plan",
        "ব্যাখ্যা", "রিসার্চ", "কোড", "নিরাপত্তা", "জটিল", "পরিকল্পনা",
      )
    return criticalTriggers.any { lower.contains(it) }
  }

  fun selectAgentCodesForPrompt(prompt: String): List<LxrAgentCode> {
    val mapped = LxrAutonomousOrchestrator.selectAgents(prompt)
    val codes = mutableListOf(LxrAgentCode.ORCHESTRATOR)
    mapped.forEach { agent ->
      LxrAgentCode.entries.firstOrNull { it.legacyAgentId == agent.id }?.let { codes.add(it) }
    }
    if (shouldActivateCriticalNetwork(prompt)) {
      if (LxrAgentCode.EXTRA_CRITICAL !in codes && mapped.any { it.usesSharedCloudModel }) {
        codes.add(LxrAgentCode.EXTRA_CRITICAL)
      }
      if (LxrAgentCode.QA_AGENT !in codes) codes.add(LxrAgentCode.QA_AGENT)
    }
    return codes.distinct()
  }

  fun executeWithCriticalNetwork(
    ctx: Context,
    prompt: String,
    screenContext: String = "",
  ): CriticalNetworkResult {
    val taskId = "crit_" + java.util.UUID.randomUUID().toString().take(8)
    val recvMs = System.currentTimeMillis()
    val criticalActive = shouldActivateCriticalNetwork(prompt)
    val selectedCodes = selectAgentCodesForPrompt(prompt)
    val report =
      LxrAutonomousOrchestrator.executeAutonomousTask(
        ctx = ctx,
        prompt = prompt,
        screenContext = screenContext,
        recordInMonitor = true,
      )
    val finalStatus =
      when {
        report.agentOutputs.isEmpty() -> TaskExecutionStatus.FAILED
        report.verificationGate.succeeded && report.agentOutputs.all { it.succeeded } -> TaskExecutionStatus.COMPLETED
        report.agentOutputs.any { it.succeeded } -> TaskExecutionStatus.PARTIALLY_COMPLETED
        else -> TaskExecutionStatus.FAILED
      }
    val gwSnap = LxrProviderGateway.healthMonitor.allSnapshots().values.maxByOrNull { it.lastUpdatedMs }
    val providerUsed = gwSnap?.providerId ?: "local-deterministic"
    val modelUsed = providerUsed.substringAfter(":", com.example.data.Store.extraCriticalModel(ctx))
    val durationMs = (System.currentTimeMillis() - recvMs).coerceAtLeast(1L)

    LxrExecutionMonitor.record(
      LxrExecutionTelemetryRecord(
        taskId = taskId,
        receivedTimeMs = recvMs,
        startTimeMs = recvMs,
        selectedAgents = selectedCodes,
        selectedProvider = providerUsed,
        selectedModel = modelUsed,
        status = finalStatus,
        verificationResult = report.verificationGate.summaryBn,
        totalDurationMs = durationMs,
        failureReason = if (finalStatus == TaskExecutionStatus.FAILED) report.verificationGate.summaryBn else null,
      )
    )
    return CriticalNetworkResult(
      taskId = taskId,
      activatedCriticalNetwork = criticalActive,
      status = finalStatus,
      selectedAgents = selectedCodes,
      report = report,
      summaryBn = report.finalSummaryBn,
    )
  }
}

