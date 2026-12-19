package com.example.skills

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent local-first AgentMemory Engine inspired by rohitg00/agentmemory (Apache-2.0).
 * - Zero Node.js / iii-engine bundled into Android APK.
 * - Coordinates with OpenViking using single-ownership policy per Category A..F (NO duplicate storage).
 * - Does NOT silently overwrite existing LxR Store / LxrStructuredMemoryManager records.
 * - Enforces secret refusal, deduplication, provenance, confidence tracking, and deletion lifecycle.
 * - Includes optional authenticated HTTPS REST probe to an external agentmemory server (default port 3111).
 */
object LxrAgentMemoryEngine {
  private const val STORE_FILE = "lxr_agent_memory_v275.json"

  enum class FactStatus { VERIFIED, UNVERIFIED_OBSERVATION }

  data class MemoryRecord(
    val id: String,
    val contentHash: String,
    val category: AgentMemoryCategory,
    val ownerLayer: String,
    val title: String,
    val body: String,
    val sourceRef: String,
    val agentId: String,
    val factStatus: FactStatus,
    val confidence: Double,
    val openVikingUri: String? = null,
    val createdAtMs: Long,
    val expiresAtMs: Long = 0L,
  )

  data class StoreResult(
    val stored: Boolean,
    val deduplicated: Boolean,
    val rejectedReason: String = "",
    val record: MemoryRecord? = null,
  )

  data class RemoteProbeResult(
    val reachable: Boolean,
    val statusCode: Int,
    val message: String,
  )

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(5, TimeUnit.SECONDS)
      .readTimeout(6, TimeUnit.SECONDS)
      .build()
  }

  private fun hashNormalized(category: AgentMemoryCategory, title: String, body: String): String {
    val norm = "${category.code}|${title.trim().lowercase().replace(Regex("\\s+"), " ")}|${body.trim().lowercase().replace(Regex("\\s+"), " ")}"
    return MessageDigest.getInstance("SHA-256").digest(norm.toByteArray(Charsets.UTF_8)).take(12).joinToString("") { "%02x".format(it) }
  }

  /**
   * Stores or coordinates a memory record according to single-ownership policy:
   * - Categories A, B, D are canonically owned by OpenViking (AgentMemory stores only a lightweight pointer/index).
   * - Categories C, E, F are canonically owned by AgentMemory (never duplicated into OpenViking).
   */
  fun store(
    ctx: Context,
    category: AgentMemoryCategory,
    title: String,
    body: String,
    sourceRef: String,
    agentId: String,
    factStatus: FactStatus = FactStatus.UNVERIFIED_OBSERVATION,
    confidence: Double = 0.75,
    nowMs: Long = System.currentTimeMillis(),
  ): StoreResult {
    if (title.isBlank() || body.isBlank()) {
      return StoreResult(false, false, "Title and body must not be empty.")
    }
    if (LxrSecurityApprovalGuard.containsSecret(title) || LxrSecurityApprovalGuard.containsSecret(body) || LxrSecurityApprovalGuard.containsSecret(sourceRef)) {
      return StoreResult(false, false, "SECURITY_REFUSAL: API keys, passwords, and authentication secrets are never stored in AgentMemory.")
    }

    val safeTitle = title.trim().take(160)
    val safeBody = body.trim().take(8000)
    val contentHash = hashNormalized(category, safeTitle, safeBody)

    val existing = loadAll(ctx, nowMs).toMutableList()
    val dup = existing.firstOrNull { it.contentHash == contentHash }
    if (dup != null) {
      return StoreResult(stored = false, deduplicated = true, rejectedReason = "Duplicate entry suppressed (existing id=${dup.id}).", record = dup)
    }

    val isOpenVikingCanonical =
      category == AgentMemoryCategory.A_USER_PREFERENCES ||
        category == AgentMemoryCategory.B_PROJECT_ARCHITECTURE ||
        category == AgentMemoryCategory.D_VERIFIED_SOLUTIONS

    var vikingUri: String? = null
    val storedBody: String
    if (isOpenVikingCanonical) {
      val domain =
        when (category) {
          AgentMemoryCategory.A_USER_PREFERENCES -> LxrOpenVikingEngine.ContextDomain.USER_MEMORIES
          AgentMemoryCategory.B_PROJECT_ARCHITECTURE -> LxrOpenVikingEngine.ContextDomain.PROJECT_KNOWLEDGE
          else -> LxrOpenVikingEngine.ContextDomain.VERIFIED_SOLUTIONS
        }
      val putRes =
        LxrOpenVikingEngine.putContext(
          ctx = ctx,
          domain = domain,
          key = "${category.code}_$contentHash",
          title = safeTitle,
          fullDetail = safeBody,
          sourceRef = sourceRef,
          confidence = factStatus.name,
          nowMs = nowMs,
        )
      if (putRes.isSuccess) {
        vikingUri = putRes.getOrThrow().uri
        // Store pointer/L0 abstract only in AgentMemory to prevent duplicate full-text storage!
        storedBody = putRes.getOrThrow().l0Abstract
      } else {
        return StoreResult(false, false, putRes.exceptionOrNull()?.message ?: "OpenViking refused record.")
      }
    } else {
      storedBody = safeBody
    }

    val expiresAtMs = if (category.ttlHours > 0L) nowMs + (category.ttlHours * 3600_000L) else 0L
    val rec =
      MemoryRecord(
        id = "AM-${UUID.randomUUID().toString().take(8).uppercase()}",
        contentHash = contentHash,
        category = category,
        ownerLayer = category.ownerLayer,
        title = safeTitle,
        body = storedBody,
        sourceRef = sourceRef.trim().ifBlank { "agent:$agentId" },
        agentId = agentId.trim().ifBlank { "lxr_master" },
        factStatus = factStatus,
        confidence = confidence.coerceIn(0.0, 1.0),
        openVikingUri = vikingUri,
        createdAtMs = nowMs,
        expiresAtMs = expiresAtMs,
      )
    existing.add(0, rec)
    saveAll(ctx, existing.take(400))
    return StoreResult(stored = true, deduplicated = false, record = rec)
  }

  /**
   * Keyword + token-overlap retrieval returning only relevant memories (never dumps entire store).
   * Automatically resolves full L2 text from OpenViking when needed for canonical OpenViking categories.
   */
  fun search(
    ctx: Context,
    query: String,
    category: AgentMemoryCategory? = null,
    limit: Int = 5,
    resolveCanonicalFullBody: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
  ): List<MemoryRecord> {
    val q = query.trim().lowercase()
    val tokens = q.split(Regex("""\s+""")).filter { it.length >= 2 }.toSet()
    val all = loadAll(ctx, nowMs).filter { category == null || it.category == category }
    val matches =
      all.mapNotNull { r ->
        val hay = "${r.title} ${r.body} ${r.agentId} ${r.sourceRef} ${r.category.code}".lowercase()
        val score =
          if (tokens.isEmpty()) 1
          else tokens.count { hay.contains(it) } + if (q.isNotBlank() && hay.contains(q)) 2 else 0
        if (score > 0) r to score else null
      }.sortedWith(
        compareByDescending<Pair<MemoryRecord, Int>> { it.second }
          .thenByDescending { it.first.factStatus == FactStatus.VERIFIED }
          .thenByDescending { it.first.createdAtMs },
      ).take(limit.coerceIn(1, 25))
    return matches.map { (r, _) ->
      if (resolveCanonicalFullBody && !r.openVikingUri.isNullOrBlank()) {
        val full = LxrOpenVikingEngine.loadTier(ctx, r.openVikingUri, LxrOpenVikingEngine.ContextTier.L2_FULL)
        if (full != null) r.copy(body = full) else r
      } else {
        r
      }
    }
  }

  fun deleteById(ctx: Context, id: String, nowMs: Long = System.currentTimeMillis()): Boolean {
    val existing = loadAll(ctx, nowMs).toMutableList()
    val target = existing.firstOrNull { it.id == id } ?: return false
    existing.remove(target)
    if (!target.openVikingUri.isNullOrBlank()) {
      LxrOpenVikingEngine.delete(ctx, target.openVikingUri)
    }
    saveAll(ctx, existing)
    return true
  }

  fun count(ctx: Context, nowMs: Long = System.currentTimeMillis()): Int = loadAll(ctx, nowMs).size

  fun clearAll(ctx: Context) {
    File(ctx.filesDir, STORE_FILE).delete()
  }

  fun probeRemoteBackend(baseUrl: String, apiKey: String): RemoteProbeResult {
    if (baseUrl.isBlank()) {
      return RemoteProbeResult(false, 0, "Remote AgentMemory server (:3111) not configured (local Kotlin A-F engine active).")
    }
    if (!LxrSecurityApprovalGuard.isValidBackendUrl(baseUrl)) {
      return RemoteProbeResult(false, 0, "Invalid remote URL: HTTPS is required.")
    }
    val healthUrl = "${baseUrl.trimEnd('/')}/health"
    return try {
      val rb = Request.Builder().url(healthUrl).get()
      if (apiKey.isNotBlank()) rb.header("Authorization", "Bearer ${apiKey.trim()}")
      httpClient.newCall(rb.build()).execute().use { resp ->
        RemoteProbeResult(
          reachable = resp.isSuccessful,
          statusCode = resp.code,
          message = if (resp.isSuccessful) "AgentMemory REST server reachable (HTTP ${resp.code})." else "Remote returned HTTP ${resp.code}.",
        )
      }
    } catch (e: Exception) {
      RemoteProbeResult(false, 0, "Remote unreachable: ${e.javaClass.simpleName}: ${e.message ?: "connection error"}")
    }
  }

  private fun loadAll(ctx: Context, nowMs: Long): List<MemoryRecord> {
    val f = File(ctx.filesDir, STORE_FILE)
    if (!f.exists()) return emptyList()
    return try {
      val arr = JSONArray(f.readText(Charsets.UTF_8))
      val out = mutableListOf<MemoryRecord>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val cat = AgentMemoryCategory.entries.firstOrNull { it.name == o.optString("category") } ?: continue
        val expires = o.optLong("expiresAtMs", 0L)
        if (expires in 1..nowMs) continue
        val fact = FactStatus.entries.firstOrNull { it.name == o.optString("factStatus") } ?: FactStatus.UNVERIFIED_OBSERVATION
        out.add(
          MemoryRecord(
            id = o.optString("id"),
            contentHash = o.optString("contentHash"),
            category = cat,
            ownerLayer = o.optString("ownerLayer", cat.ownerLayer),
            title = o.optString("title"),
            body = o.optString("body"),
            sourceRef = o.optString("sourceRef"),
            agentId = o.optString("agentId"),
            factStatus = fact,
            confidence = o.optDouble("confidence", 0.75),
            openVikingUri = o.optString("openVikingUri").ifBlank { null },
            createdAtMs = o.optLong("createdAtMs", 0L),
            expiresAtMs = expires,
          ),
        )
      }
      out
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun saveAll(ctx: Context, list: List<MemoryRecord>) {
    val arr = JSONArray()
    list.forEach { r ->
      arr.put(
        JSONObject().apply {
          put("id", r.id)
          put("contentHash", r.contentHash)
          put("category", r.category.name)
          put("ownerLayer", r.ownerLayer)
          put("title", r.title)
          put("body", r.body)
          put("sourceRef", r.sourceRef)
          put("agentId", r.agentId)
          put("factStatus", r.factStatus.name)
          put("confidence", r.confidence)
          put("openVikingUri", r.openVikingUri ?: "")
          put("createdAtMs", r.createdAtMs)
          put("expiresAtMs", r.expiresAtMs)
        },
      )
    }
    File(ctx.filesDir, STORE_FILE).writeText(arr.toString(), Charsets.UTF_8)
  }
}
