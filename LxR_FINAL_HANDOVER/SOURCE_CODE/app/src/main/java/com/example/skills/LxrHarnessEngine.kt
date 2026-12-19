package com.example.skills

import android.content.Context
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reliability & Execution Control Harness inspired by walkinglabs/awesome-harness-engineering (CC0-1.0).
 * Enforces:
 * - THINK -> UNDERSTAND -> ANALYZE -> SELECT SKILL -> DECIDE -> EXECUTE -> VERIFY -> RESPOND
 * - Bounded retry control
 * - Duplicate-task guard
 * - Explicit verification gate (never reports an unverified operation as completed)
 * - Persistent capped execution history (last 50 records)
 */
object LxrHarnessEngine {
  private const val PREFS_NAME = "lxr_harness_history_v275"
  private const val KEY_RECORDS = "records_json"
  private const val MAX_RECORDS = 50
  private const val DEFAULT_DEDUP_WINDOW_MS = 10_000L

  private val recentFingerprints = ConcurrentHashMap<String, Long>()
  private val memoryRecords = CopyOnWriteArrayList<HarnessTaskRecord>()
  @Volatile private var loadedFromPrefs = false

  data class ExecutionOutcome(
    val ok: Boolean,
    val verified: Boolean,
    val executionResult: String,
    val verificationResult: String,
    val finalResponse: String,
    val errorDetails: String = "",
    val degradedCapabilityNote: String = "",
  )

  fun fingerprintTask(agent: String, skill: SkillModuleId?, action: String): String {
    val raw = "${agent.trim().lowercase()}|${skill?.name ?: "NONE"}|${action.trim().lowercase()}"
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.take(8).joinToString("") { "%02x".format(it) }
  }

  /**
   * Executes an operation through the full Harness lifecycle with duplicate prevention,
   * Level 1-4 approval checking, bounded retries, and mandatory verification gate.
   */
  fun runWithHarness(
    ctx: Context?,
    selectedAgent: String,
    selectedSkill: SkillModuleId?,
    actionName: String,
    explicitUserApproved: Boolean = false,
    maxRetries: Int = 1,
    dedupWindowMs: Long = DEFAULT_DEDUP_WINDOW_MS,
    nowMs: Long = System.currentTimeMillis(),
    block: (attempt: Int) -> ExecutionOutcome,
  ): HarnessTaskRecord {
    ensureLoaded(ctx)
    val taskId = "LXR-${UUID.randomUUID().toString().take(8).uppercase()}"
    val phases = mutableListOf(OrchestratorPhase.THINK, OrchestratorPhase.UNDERSTAND, OrchestratorPhase.ANALYZE, OrchestratorPhase.SELECT_SKILL, OrchestratorPhase.DECIDE)
    val permCheck = LxrSecurityApprovalGuard.checkApproval(actionName, explicitUserApproved)

    if (!permCheck.allowed) {
      val rec =
        HarnessTaskRecord(
          taskId = taskId,
          status = "AWAITING_APPROVAL",
          selectedAgent = selectedAgent,
          selectedSkill = selectedSkill,
          executionResult = "BLOCKED_BEFORE_EXECUTION",
          verificationResult = "NOT_EXECUTED",
          errorDetails = permCheck.reason,
          finalResponse = "Approval required before running '${actionName}' (${permCheck.level.label}).",
          permissionLevel = permCheck.level,
          attempts = 0,
          maxRetries = maxRetries.coerceIn(0, 3),
          phasesCompleted = phases + OrchestratorPhase.RESPOND,
          timestampMs = nowMs,
        )
      record(ctx, rec)
      return rec
    }

    val fp = fingerprintTask(selectedAgent, selectedSkill, actionName)
    if (dedupWindowMs > 0L) {
      val prevTs = recentFingerprints[fp]
      if (prevTs != null && (nowMs - prevTs) in 0 until dedupWindowMs) {
        val rec =
          HarnessTaskRecord(
            taskId = taskId,
            status = "DUPLICATE_SKIPPED",
            selectedAgent = selectedAgent,
            selectedSkill = selectedSkill,
            executionResult = "SKIPPED_DUPLICATE_WITHIN_${dedupWindowMs}MS",
            verificationResult = "SKIPPED",
            errorDetails = "Duplicate task fingerprint $fp suppressed to prevent redundant execution.",
            finalResponse = "Skipped duplicate request '$actionName' within cooldown window.",
            permissionLevel = permCheck.level,
            attempts = 0,
            maxRetries = maxRetries.coerceIn(0, 3),
            phasesCompleted = phases + OrchestratorPhase.RESPOND,
            timestampMs = nowMs,
          )
        record(ctx, rec)
        return rec
      }
      recentFingerprints[fp] = nowMs
    }

    val boundedRetries = maxRetries.coerceIn(0, 3)
    var attempt = 0
    var lastOutcome: ExecutionOutcome? = null
    var lastErr = ""

    phases.add(OrchestratorPhase.EXECUTE)
    while (attempt <= boundedRetries) {
      attempt++
      try {
        val outcome = block(attempt)
        lastOutcome = outcome
        lastErr = outcome.errorDetails
        if (outcome.ok) break
      } catch (e: Exception) {
        lastErr = "${e.javaClass.simpleName}: ${e.message ?: "unknown error"}"
        lastOutcome =
          ExecutionOutcome(
            ok = false,
            verified = false,
            executionResult = "EXCEPTION",
            verificationResult = "FAILED",
            finalResponse = "Execution failed: ${LxrSecurityApprovalGuard.redactSecrets(lastErr)}",
            errorDetails = LxrSecurityApprovalGuard.redactSecrets(lastErr),
          )
      }
    }

    phases.add(OrchestratorPhase.VERIFY)
    phases.add(OrchestratorPhase.RESPOND)
    val finalOut =
      lastOutcome ?: ExecutionOutcome(
        ok = false,
        verified = false,
        executionResult = "NO_RESULT",
        verificationResult = "FAILED",
        finalResponse = "No execution outcome produced.",
        errorDetails = lastErr.ifBlank { "No outcome" },
      )

    // Strict Harness Rule: never mark an unverified operation as completed.
    val status =
      when {
        finalOut.ok && finalOut.verified -> "VERIFIED_DONE"
        finalOut.ok && !finalOut.verified -> "UNVERIFIED"
        else -> "FAILED"
      }

    val rec =
      HarnessTaskRecord(
        taskId = taskId,
        status = status,
        selectedAgent = selectedAgent,
        selectedSkill = selectedSkill,
        executionResult = LxrSecurityApprovalGuard.redactSecrets(finalOut.executionResult),
        verificationResult = LxrSecurityApprovalGuard.redactSecrets(finalOut.verificationResult),
        errorDetails = LxrSecurityApprovalGuard.redactSecrets(finalOut.errorDetails),
        finalResponse = LxrSecurityApprovalGuard.redactSecrets(finalOut.finalResponse),
        permissionLevel = permCheck.level,
        attempts = attempt,
        maxRetries = boundedRetries,
        phasesCompleted = phases,
        timestampMs = nowMs,
        degradedCapabilityNote = finalOut.degradedCapabilityNote,
      )
    record(ctx, rec)
    return rec
  }

  fun recentHistory(ctx: Context?, limit: Int = 20): List<HarnessTaskRecord> {
    ensureLoaded(ctx)
    return memoryRecords.take(limit.coerceIn(1, MAX_RECORDS))
  }

  fun clearHistory(ctx: Context?) {
    memoryRecords.clear()
    recentFingerprints.clear()
    ctx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.remove(KEY_RECORDS)?.apply()
  }

  private fun record(ctx: Context?, rec: HarnessTaskRecord) {
    memoryRecords.add(0, rec)
    while (memoryRecords.size > MAX_RECORDS) {
      memoryRecords.removeAt(memoryRecords.lastIndex)
    }
    persist(ctx)
  }

  private fun ensureLoaded(ctx: Context?) {
    if (loadedFromPrefs || ctx == null) return
    synchronized(this) {
      if (loadedFromPrefs) return
      try {
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_RECORDS, null)
        if (!raw.isNullOrBlank()) {
          val arr = JSONArray(raw)
          for (i in 0 until arr.length().coerceAtMost(MAX_RECORDS)) {
            val o = arr.getJSONObject(i)
            val skillName = o.optString("selectedSkill", "")
            val skill = SkillModuleId.entries.firstOrNull { it.name == skillName }
            val permName = o.optString("permissionLevel", PermissionLevel.LEVEL_1_READ_ONLY.name)
            val perm = PermissionLevel.entries.firstOrNull { it.name == permName } ?: PermissionLevel.LEVEL_1_READ_ONLY
            memoryRecords.add(
              HarnessTaskRecord(
                taskId = o.optString("taskId"),
                status = o.optString("status"),
                selectedAgent = o.optString("selectedAgent"),
                selectedSkill = skill,
                executionResult = o.optString("executionResult"),
                verificationResult = o.optString("verificationResult"),
                errorDetails = o.optString("errorDetails"),
                finalResponse = o.optString("finalResponse"),
                permissionLevel = perm,
                attempts = o.optInt("attempts", 1),
                maxRetries = o.optInt("maxRetries", 0),
                phasesCompleted =
                  o.optJSONArray("phases")?.let { pa ->
                    (0 until pa.length()).mapNotNull { idx ->
                      OrchestratorPhase.entries.firstOrNull { it.name == pa.optString(idx) }
                    }
                  } ?: emptyList(),
                timestampMs = o.optLong("timestampMs", 0L),
                degradedCapabilityNote = o.optString("degradedCapabilityNote", ""),
              ),
            )
          }
        }
      } catch (_: Exception) {
        // Ignore corrupted history cache cleanly without crashing.
      } finally {
        loadedFromPrefs = true
      }
    }
  }

  private fun persist(ctx: Context?) {
    if (ctx == null) return
    try {
      val arr = JSONArray()
      memoryRecords.take(MAX_RECORDS).forEach { r ->
        arr.put(
          JSONObject().apply {
            put("taskId", r.taskId)
            put("status", r.status)
            put("selectedAgent", r.selectedAgent)
            put("selectedSkill", r.selectedSkill?.name ?: "")
            put("executionResult", r.executionResult.take(600))
            put("verificationResult", r.verificationResult.take(600))
            put("errorDetails", r.errorDetails.take(600))
            put("finalResponse", r.finalResponse.take(800))
            put("permissionLevel", r.permissionLevel.name)
            put("attempts", r.attempts)
            put("maxRetries", r.maxRetries)
            put("timestampMs", r.timestampMs)
            put("degradedCapabilityNote", r.degradedCapabilityNote.take(400))
            put("phases", JSONArray(r.phasesCompleted.map { it.name }))
          },
        )
      }
      ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_RECORDS, arr.toString()).apply()
    } catch (_: Exception) {
      // Non-fatal persistence failure.
    }
  }
}
