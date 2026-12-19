package com.example.skills

import android.content.Context
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Clean-room Kotlin adapter for unified context & knowledge hierarchy inspired by OpenViking concepts.
 * NOTE: Zero AGPL-3.0 source code is copied or bundled from volcengine/OpenViking.
 *
 * Implements:
 * - Virtual viking:// URI routing (resources/, user/{id}/memories/, skills/, docs/, tasks/, solutions/)
 * - Tiered lazy context loading: L0 (abstract ~256 chars) -> L1 (overview ~4000 chars) -> L2 (full source)
 * - Optional authenticated HTTPS REST probe/fetch against a user-hosted OpenViking server.
 */
object LxrOpenVikingEngine {
  private const val STORE_FILE = "lxr_openviking_context_v275.json"

  enum class ContextTier { L0_ABSTRACT, L1_OVERVIEW, L2_FULL }

  enum class ContextDomain(val uriPrefix: String, val label: String) {
    PROJECT_KNOWLEDGE("viking://resources/project/", "Project Knowledge"),
    USER_MEMORIES("viking://user/owner/memories/", "User-approved Memories"),
    AGENT_SKILLS("viking://skills/", "Agent Skills"),
    PROJECT_DOCS("viking://docs/", "Project Documentation"),
    TASK_HISTORY("viking://tasks/", "Task History"),
    VERIFIED_SOLUTIONS("viking://solutions/", "Verified Solutions"),
  }

  data class ContextNode(
    val uri: String,
    val domain: ContextDomain,
    val title: String,
    val l0Abstract: String,
    val l1Overview: String,
    val l2FullDetail: String,
    val sourceRef: String,
    val confidence: String,
    val updatedAtMs: Long,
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

  private fun normalizeSlug(raw: String): String =
    raw.trim().lowercase().replace(Regex("""[^a-z0-9._-]+"""), "_").trim('_').ifBlank { "item" }

  fun buildUri(domain: ContextDomain, key: String): String = "${domain.uriPrefix}${normalizeSlug(key)}"

  fun isValidVikingUri(uri: String): Boolean {
    if (!uri.startsWith("viking://")) return false
    return ContextDomain.entries.any { uri.startsWith(it.uriPrefix) }
  }

  fun putContext(
    ctx: Context,
    domain: ContextDomain,
    key: String,
    title: String,
    fullDetail: String,
    sourceRef: String,
    confidence: String = "VERIFIED",
    nowMs: Long = System.currentTimeMillis(),
  ): Result<ContextNode> {
    if (LxrSecurityApprovalGuard.containsSecret(fullDetail) || LxrSecurityApprovalGuard.containsSecret(title)) {
      return Result.failure(SecurityException("Refused storing secret/credential in OpenViking context node."))
    }
    val safeBody = LxrSecurityApprovalGuard.redactSecrets(fullDetail.trim())
    val uri = buildUri(domain, key)
    val l0 = buildL0Abstract(title, safeBody)
    val l1 = buildL1Overview(title, safeBody)
    val node =
      ContextNode(
        uri = uri,
        domain = domain,
        title = title.trim().take(120),
        l0Abstract = l0,
        l1Overview = l1,
        l2FullDetail = safeBody,
        sourceRef = sourceRef.trim().ifBlank { "local:lxr" },
        confidence = confidence.trim().ifBlank { "RECORDED" },
        updatedAtMs = nowMs,
      )
    val nodes = loadAll(ctx).toMutableMap()
    nodes[uri] = node
    saveAll(ctx, nodes)
    return Result.success(node)
  }

  fun loadTier(ctx: Context, uri: String, tier: ContextTier): String? {
    val node = loadAll(ctx)[uri] ?: return null
    return when (tier) {
      ContextTier.L0_ABSTRACT -> node.l0Abstract
      ContextTier.L1_OVERVIEW -> node.l1Overview
      ContextTier.L2_FULL -> node.l2FullDetail
    }
  }

  fun search(
    ctx: Context,
    query: String,
    domain: ContextDomain? = null,
    tier: ContextTier = ContextTier.L0_ABSTRACT,
    limit: Int = 6,
  ): List<Pair<ContextNode, String>> {
    val tokens = query.lowercase().split(Regex("""\s+""")).filter { it.length >= 2 }.toSet()
    val all = loadAll(ctx).values.filter { domain == null || it.domain == domain }
    val scored =
      all.mapNotNull { n ->
        val hay = "${n.title} ${n.uri} ${n.l0Abstract} ${n.l1Overview}".lowercase()
        val score =
          if (tokens.isEmpty()) 1
          else tokens.count { hay.contains(it) } + if (hay.contains(query.trim().lowercase())) 2 else 0
        if (score > 0) n to score else null
      }.sortedWith(compareByDescending<Pair<ContextNode, Int>> { it.second }.thenByDescending { it.first.updatedAtMs })
        .take(limit.coerceIn(1, 20))
    return scored.map { (n, _) ->
      val content =
        when (tier) {
          ContextTier.L0_ABSTRACT -> n.l0Abstract
          ContextTier.L1_OVERVIEW -> n.l1Overview
          ContextTier.L2_FULL -> n.l2FullDetail
        }
      n to content
    }
  }

  fun delete(ctx: Context, uri: String): Boolean {
    val nodes = loadAll(ctx).toMutableMap()
    val removed = nodes.remove(uri) != null
    if (removed) saveAll(ctx, nodes)
    return removed
  }

  fun countNodes(ctx: Context): Int = loadAll(ctx).size

  fun clearAll(ctx: Context) {
    File(ctx.filesDir, STORE_FILE).delete()
  }

  /**
   * Optional authenticated HTTPS health probe against a user-hosted OpenViking API server.
   * Never fakes connectivity when URL is missing or unreachable.
   */
  fun probeRemoteBackend(baseUrl: String, apiKey: String): RemoteProbeResult {
    if (baseUrl.isBlank()) {
      return RemoteProbeResult(false, 0, "Remote OpenViking server URL not configured (local viking:// index active).")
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
          message = if (resp.isSuccessful) "OpenViking remote server reachable (HTTP ${resp.code})." else "Remote returned HTTP ${resp.code}.",
        )
      }
    } catch (e: Exception) {
      RemoteProbeResult(false, 0, "Remote unreachable: ${e.javaClass.simpleName}: ${e.message ?: "connection error"}")
    }
  }

  private fun buildL0Abstract(title: String, body: String): String {
    val compact = body.replace(Regex("""\s+"""), " ").trim()
    val prefix = if (title.isNotBlank()) "$title: " else ""
    return (prefix + compact).take(256)
  }

  private fun buildL1Overview(title: String, body: String): String {
    val lines = body.lines().map { it.trim() }.filter { it.isNotBlank() }
    val summary = lines.take(24).joinToString("\n")
    return buildString {
      if (title.isNotBlank()) appendLine("# $title")
      append(summary)
    }.take(4000)
  }

  private fun loadAll(ctx: Context): Map<String, ContextNode> {
    val f = File(ctx.filesDir, STORE_FILE)
    if (!f.exists()) return emptyMap()
    return try {
      val arr = JSONArray(f.readText(Charsets.UTF_8))
      val map = linkedMapOf<String, ContextNode>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val uri = o.optString("uri")
        val domain = ContextDomain.entries.firstOrNull { it.name == o.optString("domain") } ?: continue
        if (uri.isNotBlank()) {
          map[uri] =
            ContextNode(
              uri = uri,
              domain = domain,
              title = o.optString("title"),
              l0Abstract = o.optString("l0"),
              l1Overview = o.optString("l1"),
              l2FullDetail = o.optString("l2"),
              sourceRef = o.optString("sourceRef", "local:lxr"),
              confidence = o.optString("confidence", "RECORDED"),
              updatedAtMs = o.optLong("updatedAtMs", 0L),
            )
        }
      }
      map
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun saveAll(ctx: Context, nodes: Map<String, ContextNode>) {
    val arr = JSONArray()
    nodes.values.forEach { n ->
      arr.put(
        JSONObject().apply {
          put("uri", n.uri)
          put("domain", n.domain.name)
          put("title", n.title)
          put("l0", n.l0Abstract)
          put("l1", n.l1Overview)
          put("l2", n.l2FullDetail)
          put("sourceRef", n.sourceRef)
          put("confidence", n.confidence)
          put("updatedAtMs", n.updatedAtMs)
        },
      )
    }
    File(ctx.filesDir, STORE_FILE).writeText(arr.toString(), Charsets.UTF_8)
  }
}
