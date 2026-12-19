package com.example.service

import android.content.Context
import com.example.data.Store
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

enum class ProviderCircuitState {
  CLOSED,
  OPEN,
  HALF_OPEN,
}

enum class GatewayFailureKind(val retryableSameRoute: Boolean, val shouldFailover: Boolean, val labelBn: String) {
  AUTH_INVALID(false, true, "API Key অনুমোদিত নয় বা সীমিত (401/403)"),
  QUOTA_OR_BILLING(false, true, "প্ল্যান কোটা বা বিলিং সীমা (402)"),
  RATE_LIMITED(true, true, "রেট লিমিট বা কোটা পূর্ণ (429)"),
  MODEL_NOT_FOUND(false, true, "মডেল পাওয়া যায়নি বা নিষ্ক্রিয় (404)"),
  SERVER_ERROR(true, true, "সার্ভার সাময়িক ব্যস্ত (5xx)"),
  TIMEOUT_OR_NETWORK(true, true, "নেটওয়ার্ক টাইমআউট বা সংযোগ বিচ্ছিন্ন"),
  BAD_RESPONSE(false, true, "অসম্পূর্ণ বা অগ্রহণযোগ্য রেসপন্স"),
  CIRCUIT_OPEN(false, true, "সার্কিট ব্রেকার কুলডাউনে আছে"),
}

data class FallbackHistoryEntry(
  val fromProviderId: String,
  val toProviderId: String,
  val reasonBn: String,
  val httpCode: Int,
  val timestampMs: Long,
)

data class ModelAvailabilityReport(
  val reachable: Boolean,
  val httpCode: Int,
  val discoveredModels: List<String>,
  val generateContentModels: List<String>,
  val latencyMs: Long,
  val summaryBn: String,
)

data class ProviderConnectionTestResult(
  val providerKey: String,
  val configured: Boolean,
  val connected: Boolean,
  val httpCode: Int,
  val latencyMs: Long,
  val messageBn: String,
)

data class ProviderHealthMetrics(
  val providerId: String,
  val circuitState: ProviderCircuitState = ProviderCircuitState.CLOSED,
  val successCount: Int = 0,
  val failureCount: Int = 0,
  val consecutiveFailures: Int = 0,
  val avgLatencyMs: Long = 0L,
  val lastErrorBn: String? = null,
  val lastUpdatedMs: Long = 0L,
  val lastHttpCode: Int = 0,
)

data class GatewayHttpResponse(
  val code: Int,
  val body: String,
  val errorMessage: String? = null,
  val exception: Throwable? = null,
  val retryAfterMs: Long = 0L,
)

data class GatewayRouteCandidate(
  val providerId: String,
  val providerKind: String, // "gemini", "perplexity", "openai_compat"
  val modelId: String,
  val endpointUrl: String,
  val apiKey: String,
  val priorityTier: Int,
)

data class GatewayCallResult(
  val succeeded: Boolean,
  val providerId: String,
  val modelId: String,
  val text: String,
  val formattedBn: String,
  val attempts: Int,
  val tokenUsage: Long? = null,
  val failureSummaryBn: String? = null,
)

interface LxrGatewayTransport {
  fun executePost(
    url: String,
    headers: Map<String, String>,
    jsonBody: String,
  ): GatewayHttpResponse
}

class OkHttpGatewayTransport(
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .dispatcher(
        okhttp3.Dispatcher().apply {
          maxRequests = 24
          maxRequestsPerHost = 12
        }
      )
      .connectionPool(okhttp3.ConnectionPool(6, 3, TimeUnit.MINUTES))
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(28, TimeUnit.SECONDS)
      .writeTimeout(12, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build(),
) : LxrGatewayTransport {
  override fun executePost(
    url: String,
    headers: Map<String, String>,
    jsonBody: String,
  ): GatewayHttpResponse {
    return try {
      val builder =
        Request.Builder()
          .url(url)
          .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
      for ((k, v) in headers) {
        builder.header(k, v)
      }
      client.newCall(builder.build()).execute().use { resp ->
        val retryHdr = resp.header("Retry-After")?.trim()
        val retryAfterMs =
          (retryHdr?.toLongOrNull()?.coerceIn(1L, 120L) ?: 0L) * 1000L
        GatewayHttpResponse(
          code = resp.code,
          body = resp.body?.string().orEmpty(),
          retryAfterMs = retryAfterMs,
        )
      }
    } catch (t: Throwable) {
      GatewayHttpResponse(
        code = -1,
        body = "",
        errorMessage = LxrSecretRedactor.redactSecrets(t.message.orEmpty()),
        exception = t,
      )
    }
  }
}

object LxrModelRegistry {
  val VERIFIED_GEMINI_CRITICAL_MODELS =
    listOf(
      "gemini-3.8-flash",
      "gemini-3.1-flash-lite",
      "gemini-2.5-pro",
      "gemini-2.5-flash",
      "gemini-flash-latest",
    )

  val AUTO_FREE_FIRST_GEMINI_MODELS =
    listOf(
      "gemini-3.8-flash",
      "gemini-3.1-flash-lite",
      "gemini-2.5-flash",
      "gemini-2.5-pro",
      "gemini-flash-latest",
    )

  @Volatile private var cachedAvailableModels: Set<String> = emptySet()
  @Volatile private var cachedGenerateContentModels: Set<String> = emptySet()
  @Volatile private var cacheFetchedAtMs: Long = 0L

  fun isComplexDeepPrompt(taskPrompt: String): Boolean {
    val lower = taskPrompt.trim().lowercase()
    if (lower.isBlank()) return false
    val words = lower.split(Regex("\\s+")).filter { it.isNotBlank() }
    val markers =
      listOf(
        "architecture", "refactor", "debug", "algorithm", "gradle", "kotlin", "compose",
        "android", "security", "audit", "multi-step", "deep", "analysis", "script",
        "story", "series", "seo", "youtube", "code", "আর্কিটেকচার", "কোডিং", "জটিল",
        "গভীর", "পরিকল্পনা", "বিশ্লেষণ", "যাচাই", "রিফ্যাক্টর", "প্রজেক্ট",
      )
    return words.size >= 16 || markers.any { lower.contains(it) }
  }

  fun normalizeVerifiedGeminiModel(preferred: String, taskPrompt: String = ""): String {
    val clean = preferred.trim()
    return when {
      clean.isBlank() || clean.equals("auto", ignoreCase = true) ->
        if (isComplexDeepPrompt(taskPrompt)) "gemini-2.5-pro" else "gemini-3.8-flash"
      clean.equals("gemini-2.5-pro", ignoreCase = true) -> "gemini-2.5-pro"
      clean.equals("gemini-2.5-flash", ignoreCase = true) -> "gemini-2.5-flash"
      clean.equals("gemini-2.5-flash-lite", ignoreCase = true) -> "gemini-3.1-flash-lite"
      clean.contains("2.0-flash", ignoreCase = true) -> "gemini-3.8-flash"
      clean.contains("1.5", ignoreCase = true) -> "gemini-3.8-flash"
      clean in VERIFIED_GEMINI_CRITICAL_MODELS -> clean
      clean in AUTO_FREE_FIRST_GEMINI_MODELS -> clean
      clean.startsWith("gemini-3.", ignoreCase = true) ||
        clean.startsWith("gemini-2.5-", ignoreCase = true) ||
        clean.startsWith("gemini-flash", ignoreCase = true) -> clean
      else -> "gemini-3.8-flash"
    }
  }

  fun orderedGeminiModels(preferred: String, taskPrompt: String = ""): List<String> {
    val first = normalizeVerifiedGeminiModel(preferred, taskPrompt)
    val autoOrder =
      if (preferred.trim().equals("auto", ignoreCase = true) && isComplexDeepPrompt(taskPrompt)) {
        listOf("gemini-2.5-pro", "gemini-3.8-flash", "gemini-2.5-flash", "gemini-3.1-flash-lite", "gemini-flash-latest")
      } else {
        AUTO_FREE_FIRST_GEMINI_MODELS
      }
    val baseOrder = (listOf(first) + autoOrder).distinct()
    val genCapable = cachedGenerateContentModels
    val discovered = cachedAvailableModels
    return when {
      genCapable.isNotEmpty() -> {
        val supported = baseOrder.filter { it in genCapable }
        if (supported.isNotEmpty()) (supported + baseOrder).distinct() else baseOrder
      }
      discovered.isNotEmpty() -> {
        val known = baseOrder.filter { it in discovered || it in VERIFIED_GEMINI_CRITICAL_MODELS }
        if (known.isNotEmpty()) known else baseOrder
      }
      else -> baseOrder
    }
  }

  fun discoveredGenerateContentModels(): Set<String> = cachedGenerateContentModels

  fun updateDiscoveredModelsCache(
    models: Set<String>,
    generateContentModels: Set<String> = models,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    cachedAvailableModels = models
    cachedGenerateContentModels = generateContentModels
    cacheFetchedAtMs = nowMs
  }

  fun refreshDiscoveredModelsIfStale(apiKey: String, nowMs: Long = System.currentTimeMillis()) {
    if (apiKey.isBlank() || (cachedAvailableModels.isNotEmpty() && nowMs - cacheFetchedAtMs < 600_000L)) return
    verifyModelsAvailability(apiKey, nowMs = nowMs)
  }

  fun verifyModelsAvailability(
    apiKey: String,
    nowMs: Long = System.currentTimeMillis(),
  ): ModelAvailabilityReport {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return ModelAvailabilityReport(
        reachable = false,
        httpCode = 0,
        discoveredModels = emptyList(),
        generateContentModels = emptyList(),
        latencyMs = 0L,
        summaryBn = "Gemini API Key সেট করা নেই — তাই মডেল যাচাই করা যায়নি।",
      )
    }
    val startMs = System.currentTimeMillis()
    return runCatching {
      val client =
        OkHttpClient.Builder()
          .connectTimeout(6, TimeUnit.SECONDS)
          .readTimeout(8, TimeUnit.SECONDS)
          .build()
      val req =
        Request.Builder()
          .url("https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey")
          .build()
      client.newCall(req).execute().use { resp ->
        val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          val kind = FailureClassifier.classify(GatewayHttpResponse(resp.code, raw))
          return@use ModelAvailabilityReport(
            reachable = false,
            httpCode = resp.code,
            discoveredModels = emptyList(),
            generateContentModels = emptyList(),
            latencyMs = lat,
            summaryBn = "মডেল যাচাই ব্যর্থ (HTTP ${resp.code}): ${kind.labelBn}",
          )
        }
        val arr = JSONObject(raw).optJSONArray("models")
        val allNames = mutableSetOf<String>()
        val genNames = mutableSetOf<String>()
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawName = obj.optString("name").removePrefix("models/").trim()
            if (rawName.isBlank()) continue
            allNames.add(rawName)
            val methods = obj.optJSONArray("supportedGenerationMethods")
            if (methods != null) {
              for (j in 0 until methods.length()) {
                if (methods.optString(j).equals("generateContent", ignoreCase = true)) {
                  genNames.add(rawName)
                  break
                }
              }
            }
          }
        }
        if (allNames.isNotEmpty()) {
          updateDiscoveredModelsCache(allNames, genNames, nowMs)
        }
        ModelAvailabilityReport(
          reachable = true,
          httpCode = resp.code,
          discoveredModels = allNames.sorted(),
          generateContentModels = genNames.sorted(),
          latencyMs = lat,
          summaryBn = "সফল (${lat}ms): মোট ${allNames.size}টি মডেল, ${genNames.size}টি generateContent সমর্থিত ✓",
        )
      }
    }.getOrElse { t ->
      val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
      ModelAvailabilityReport(
        reachable = false,
        httpCode = -1,
        discoveredModels = emptyList(),
        generateContentModels = emptyList(),
        latencyMs = lat,
        summaryBn = "মডেল এন্ডপয়েন্ট সংযোগ ত্রুটি: ${LxrSecretRedactor.redactSecrets(t.message ?: "timeout")}",
      )
    }
  }
}

object FailureClassifier {
  fun classify(resp: GatewayHttpResponse): GatewayFailureKind {
    val ex = resp.exception
    if (ex != null) {
      return when (ex) {
        is SocketTimeoutException, is IOException -> GatewayFailureKind.TIMEOUT_OR_NETWORK
        else -> GatewayFailureKind.BAD_RESPONSE
      }
    }
    return when (resp.code) {
      401, 403 -> GatewayFailureKind.AUTH_INVALID
      402 -> GatewayFailureKind.QUOTA_OR_BILLING
      429 -> GatewayFailureKind.RATE_LIMITED
      404 -> GatewayFailureKind.MODEL_NOT_FOUND
      in 500..599 -> GatewayFailureKind.SERVER_ERROR
      in 200..299 -> GatewayFailureKind.BAD_RESPONSE
      else -> GatewayFailureKind.TIMEOUT_OR_NETWORK
    }
  }
}

class ProviderCircuitBreaker(
  private val failureThreshold: Int = 2,
  private val cooldownMs: Long = 45_000L,
  private val authCooldownMs: Long = 120_000L,
) {
  private data class Entry(
    var state: ProviderCircuitState = ProviderCircuitState.CLOSED,
    var consecutiveFailures: Int = 0,
    var openedAtMs: Long = 0L,
    var activeCooldownMs: Long = 0L,
  )

  private val entries = ConcurrentHashMap<String, Entry>()

  @Synchronized
  fun allowRequest(providerId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
    val entry = entries.getOrPut(providerId) { Entry() }
    val effCooldown = if (entry.activeCooldownMs > 0L) entry.activeCooldownMs else cooldownMs
    return when (entry.state) {
      ProviderCircuitState.CLOSED -> true
      ProviderCircuitState.OPEN -> {
        if (nowMs - entry.openedAtMs >= effCooldown) {
          entry.state = ProviderCircuitState.HALF_OPEN
          true
        } else {
          false
        }
      }
      ProviderCircuitState.HALF_OPEN -> true
    }
  }

  @Synchronized
  fun recordSuccess(providerId: String) {
    val entry = entries.getOrPut(providerId) { Entry() }
    entry.state = ProviderCircuitState.CLOSED
    entry.consecutiveFailures = 0
    entry.openedAtMs = 0L
    entry.activeCooldownMs = 0L
  }

  @Synchronized
  fun recordFailure(
    providerId: String,
    nowMs: Long = System.currentTimeMillis(),
    isAuthFailure: Boolean = false,
  ) {
    val entry = entries.getOrPut(providerId) { Entry() }
    entry.consecutiveFailures += 1
    if (isAuthFailure || entry.state == ProviderCircuitState.HALF_OPEN || entry.consecutiveFailures >= failureThreshold) {
      entry.state = ProviderCircuitState.OPEN
      entry.openedAtMs = nowMs
      entry.activeCooldownMs = if (isAuthFailure) authCooldownMs else cooldownMs
    }
  }

  @Synchronized
  fun stateOf(providerId: String, nowMs: Long = System.currentTimeMillis()): ProviderCircuitState {
    val entry = entries[providerId] ?: return ProviderCircuitState.CLOSED
    val effCooldown = if (entry.activeCooldownMs > 0L) entry.activeCooldownMs else cooldownMs
    if (entry.state == ProviderCircuitState.OPEN && nowMs - entry.openedAtMs >= effCooldown) {
      return ProviderCircuitState.HALF_OPEN
    }
    return entry.state
  }

  @Synchronized
  fun consecutiveFailuresOf(providerId: String): Int = entries[providerId]?.consecutiveFailures ?: 0

  @Synchronized
  fun cooldownRemainingMs(providerId: String, nowMs: Long = System.currentTimeMillis()): Long {
    val entry = entries[providerId] ?: return 0L
    if (entry.state != ProviderCircuitState.OPEN) return 0L
    val effCooldown = if (entry.activeCooldownMs > 0L) entry.activeCooldownMs else cooldownMs
    return (effCooldown - (nowMs - entry.openedAtMs)).coerceAtLeast(0L)
  }

  @Synchronized
  fun resetProvider(providerId: String) {
    entries.remove(providerId)
  }

  @Synchronized
  fun forceHalfOpen(providerId: String) {
    val entry = entries.getOrPut(providerId) { Entry() }
    entry.state = ProviderCircuitState.HALF_OPEN
  }

  @Synchronized
  fun reset() {
    entries.clear()
  }
}

class ProviderHealthMonitor(
  private val breaker: ProviderCircuitBreaker,
) {
  private data class Stats(
    var successes: Int = 0,
    var failures: Int = 0,
    var totalLatencyMs: Long = 0L,
    var lastErrorBn: String? = null,
    var lastUpdatedMs: Long = 0L,
    var lastHttpCode: Int = 0,
  )

  private val statsMap = ConcurrentHashMap<String, Stats>()

  @Synchronized
  fun onSuccess(providerId: String, latencyMs: Long, nowMs: Long = System.currentTimeMillis(), httpCode: Int = 200) {
    breaker.recordSuccess(providerId)
    val s = statsMap.getOrPut(providerId) { Stats() }
    s.successes += 1
    s.totalLatencyMs += latencyMs.coerceAtLeast(1L)
    s.lastErrorBn = null
    s.lastUpdatedMs = nowMs
    s.lastHttpCode = httpCode
  }

  @Synchronized
  fun onFailure(
    providerId: String,
    redactedErrorBn: String,
    nowMs: Long = System.currentTimeMillis(),
    isAuthFailure: Boolean = false,
    httpCode: Int = 0,
  ) {
    breaker.recordFailure(providerId, nowMs, isAuthFailure = isAuthFailure)
    val s = statsMap.getOrPut(providerId) { Stats() }
    s.failures += 1
    s.lastErrorBn = LxrSecretRedactor.redactSecrets(redactedErrorBn).take(220)
    s.lastUpdatedMs = nowMs
    s.lastHttpCode = httpCode
  }

  @Synchronized
  fun snapshotFor(providerId: String, nowMs: Long = System.currentTimeMillis()): ProviderHealthMetrics {
    val s = statsMap[providerId]
    val avg = if (s != null && s.successes > 0) s.totalLatencyMs / s.successes else 0L
    return ProviderHealthMetrics(
      providerId = providerId,
      circuitState = breaker.stateOf(providerId, nowMs),
      successCount = s?.successes ?: 0,
      failureCount = s?.failures ?: 0,
      consecutiveFailures = breaker.consecutiveFailuresOf(providerId),
      avgLatencyMs = avg,
      lastErrorBn = s?.lastErrorBn,
      lastUpdatedMs = s?.lastUpdatedMs ?: 0L,
      lastHttpCode = s?.lastHttpCode ?: 0,
    )
  }

  @Synchronized
  fun allSnapshots(nowMs: Long = System.currentTimeMillis()): Map<String, ProviderHealthMetrics> =
    statsMap.keys.associateWith { snapshotFor(it, nowMs) }

  @Synchronized
  fun resetProvider(providerId: String) {
    statsMap.remove(providerId)
    breaker.resetProvider(providerId)
  }

  @Synchronized
  fun reset() {
    statsMap.clear()
    breaker.reset()
  }
}

object ExponentialBackoffRetry {
  fun delayMsForAttempt(
    attemptZeroBased: Int,
    baseDelayMs: Long = 350L,
    maxDelayMs: Long = 4_000L,
  ): Long {
    val shifted = baseDelayMs shl attemptZeroBased.coerceIn(0, 6)
    return shifted.coerceAtMost(maxDelayMs)
  }
}

class FreeFirstProviderRouter(
  private val breaker: ProviderCircuitBreaker,
  private val healthMonitor: ProviderHealthMonitor,
  private val transport: LxrGatewayTransport,
  private val sleeper: (Long) -> Unit = { ms -> if (ms > 0L) Thread.sleep(ms) },
  private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
  fun buildCandidates(
    geminiKey: String,
    preferredGeminiModel: String,
    perplexityKey: String = "",
    openAiCompatBaseUrl: String = "",
    openAiCompatApiKey: String = "",
    openAiCompatModel: String = "",
    freeLlmBaseUrl: String = "",
    freeLlmApiKey: String = "",
    freeLlmModel: String = "auto",
    omniRouteBaseUrl: String = "",
    omniRouteApiKey: String = "",
    omniRouteModel: String = "auto",
    primaryProvider: String = "auto",
    autoSwitching: Boolean = true,
    taskPrompt: String = "",
  ): List<GatewayRouteCandidate> {
    val out = mutableListOf<GatewayRouteCandidate>()
    val cleanGeminiKey = geminiKey.trim()
    if (cleanGeminiKey.isNotBlank()) {
      val models = LxrModelRegistry.orderedGeminiModels(preferredGeminiModel, taskPrompt)
      models.forEachIndexed { idx, modelId ->
        val tier = if (modelId.contains("flash-lite") || modelId.contains("flash")) 0 else 1
        out.add(
          GatewayRouteCandidate(
            providerId = "gemini:$modelId",
            providerKind = "gemini",
            modelId = modelId,
            endpointUrl = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent",
            apiKey = cleanGeminiKey,
            priorityTier = idx.coerceAtMost(tier + idx),
          )
        )
      }
    }
    val cleanFreeUrl = freeLlmBaseUrl.trim().trimEnd('/')
    val cleanFreeKey = freeLlmApiKey.trim()
    val cleanFreeModel = freeLlmModel.trim().ifBlank { "auto" }
    if (cleanFreeUrl.startsWith("https://", ignoreCase = true) || cleanFreeKey.isNotBlank()) {
      val effFreeUrl = (if (cleanFreeUrl.startsWith("https://", true)) cleanFreeUrl else "https://apifreellm.com/api/v1").trimEnd('/')
      out.add(
        GatewayRouteCandidate(
          providerId = "freellmapi:$cleanFreeModel",
          providerKind = "openai_compat",
          modelId = cleanFreeModel,
          endpointUrl = "$effFreeUrl/chat/completions",
          apiKey = cleanFreeKey,
          priorityTier = 8,
        )
      )
    }
    val cleanOmniUrl = omniRouteBaseUrl.trim().trimEnd('/')
    val cleanOmniKey = omniRouteApiKey.trim()
    val cleanOmniModel = omniRouteModel.trim().ifBlank { "auto" }
    if (cleanOmniUrl.startsWith("https://", ignoreCase = true)) {
      out.add(
        GatewayRouteCandidate(
          providerId = "omniroute:$cleanOmniModel",
          providerKind = "openai_compat",
          modelId = cleanOmniModel,
          endpointUrl = "$cleanOmniUrl/chat/completions",
          apiKey = cleanOmniKey,
          priorityTier = 9,
        )
      )
    }
    val cleanCompatUrl = openAiCompatBaseUrl.trim().trimEnd('/')
    val cleanCompatKey = openAiCompatApiKey.trim()
    val cleanCompatModel = openAiCompatModel.trim()
    if (cleanCompatUrl.startsWith("https://", ignoreCase = true) && cleanCompatModel.isNotBlank()) {
      out.add(
        GatewayRouteCandidate(
          providerId = "openai_compat:$cleanCompatModel",
          providerKind = "openai_compat",
          modelId = cleanCompatModel,
          endpointUrl = "$cleanCompatUrl/chat/completions",
          apiKey = cleanCompatKey,
          priorityTier = 10,
        )
      )
    }
    val cleanPplx = perplexityKey.trim()
    if (cleanPplx.isNotBlank()) {
      out.add(
        GatewayRouteCandidate(
          providerId = "perplexity:sonar",
          providerKind = "perplexity",
          modelId = "sonar",
          endpointUrl = "https://api.perplexity.ai/chat/completions",
          apiKey = cleanPplx,
          priorityTier = 12,
        )
      )
    }
    val pref = primaryProvider.trim().lowercase()
    if (pref.isNotBlank() && pref != "auto") {
      val preferredList = out.filter { it.providerId.startsWith("$pref:") || it.providerKind == pref }
      val restList = out.filterNot { it in preferredList }
      if (preferredList.isNotEmpty()) {
        return if (autoSwitching) preferredList + restList else preferredList
      }
    }
    return if (autoSwitching) out else out.take(1)
  }

  fun execute(
    candidates: List<GatewayRouteCandidate>,
    promptBody: String,
    maxRetriesPerRoute: Int = 1,
    onFallback: ((FallbackHistoryEntry) -> Unit)? = null,
  ): GatewayCallResult {
    if (candidates.isEmpty()) {
      return GatewayCallResult(
        succeeded = false,
        providerId = "none",
        modelId = "none",
        text = "",
        formattedBn = "এক্সট্রা এআই মডেল চালানোর জন্য Gemini API Key (অথবা কনফিগার করা প্রোভাইডার Key) প্রয়োজন বস।",
        attempts = 0,
        failureSummaryBn = "No configured AI provider key found",
      )
    }

    var totalAttempts = 0
    val diagnostics = mutableListOf<String>()
    var previousFailedProvider: String? = null
    var previousFailReasonBn = ""
    var previousHttpCode = 0

    for (idx in candidates.indices) {
      val candidate = candidates[idx]
      val now = clockMs()
      if (!breaker.allowRequest(candidate.providerId, now)) {
        val remSec = ((breaker.cooldownRemainingMs(candidate.providerId, now) + 999L) / 1000L).coerceAtLeast(1L)
        diagnostics.add("${candidate.modelId}: সার্কিট ব্রেকার OPEN (${remSec}s কুলডাউন)")
        previousFailedProvider = candidate.providerId
        previousFailReasonBn = "সার্কিট ব্রেকার OPEN (${remSec}s)"
        previousHttpCode = 0
        continue
      }

      if (previousFailedProvider != null && previousFailedProvider != candidate.providerId) {
        onFallback?.invoke(
          FallbackHistoryEntry(
            fromProviderId = previousFailedProvider,
            toProviderId = candidate.providerId,
            reasonBn = previousFailReasonBn.ifBlank { "পূর্ববর্তী রুট ব্যর্থ" },
            httpCode = previousHttpCode,
            timestampMs = now,
          )
        )
      }

      var retryCount = 0
      while (retryCount <= maxRetriesPerRoute) {
        totalAttempts += 1
        val startMs = clockMs()
        val (headers, jsonPayload) = buildRequestPayload(candidate, promptBody)
        val urlWithOptionalKey =
          if (candidate.providerKind == "gemini") {
            "${candidate.endpointUrl}?key=${candidate.apiKey}"
          } else {
            candidate.endpointUrl
          }
        val resp = transport.executePost(urlWithOptionalKey, headers, jsonPayload)
        val latency = (clockMs() - startMs).coerceAtLeast(1L)

        if (resp.code in 200..299 && resp.body.isNotBlank()) {
          val parsed = extractTextAndTokens(candidate.providerKind, resp.body)
          val txt = parsed.first
          val tokens = parsed.second
          if (txt.isNotBlank()) {
            healthMonitor.onSuccess(candidate.providerId, latency, clockMs(), httpCode = resp.code)
            LxrUsageLedger.recordTokenUsage(tokens)
            return GatewayCallResult(
              succeeded = true,
              providerId = candidate.providerId,
              modelId = candidate.modelId,
              text = txt,
              formattedBn = "[${candidate.modelId} ক্রিটিক্যাল মডেল]:\n$txt",
              attempts = totalAttempts,
              tokenUsage = tokens,
            )
          }
        }

        val kind = FailureClassifier.classify(resp)
        val detail =
          LxrSecretRedactor.redactSecrets(
            resp.errorMessage?.takeIf { it.isNotBlank() }
              ?: extractRemoteErrorMessage(resp.body).takeIf { it.isNotBlank() }
              ?: "HTTP ${resp.code}",
          )
        val errLabel = "${candidate.modelId}: ${kind.labelBn} ($detail)"
        diagnostics.add(errLabel)
        healthMonitor.onFailure(
          candidate.providerId,
          errLabel,
          clockMs(),
          isAuthFailure = (kind == GatewayFailureKind.AUTH_INVALID || kind == GatewayFailureKind.QUOTA_OR_BILLING),
          httpCode = resp.code,
        )
        previousFailedProvider = candidate.providerId
        previousFailReasonBn = kind.labelBn
        previousHttpCode = resp.code

        if (kind.retryableSameRoute && retryCount < maxRetriesPerRoute) {
          val backoff =
            maxOf(
              ExponentialBackoffRetry.delayMsForAttempt(retryCount),
              resp.retryAfterMs.coerceAtMost(5_000L),
            )
          sleeper(backoff)
          retryCount += 1
        } else {
          break
        }
      }
    }

    val safeSummary = LxrSecretRedactor.redactSecrets(diagnostics.distinct().take(4).joinToString(" | "))
    return GatewayCallResult(
      succeeded = false,
      providerId = candidates.first().providerId,
      modelId = candidates.first().modelId,
      text = "",
      formattedBn =
        "এক্সট্রা ক্রিটিক্যাল মডেল এই মুহূর্তে সাড়া দিতে পারেনি বস।\n• যাচাইকৃত ত্রুটি: $safeSummary",
      attempts = totalAttempts,
      failureSummaryBn = safeSummary,
    )
  }

  private fun buildRequestPayload(
    candidate: GatewayRouteCandidate,
    promptBody: String,
  ): Pair<Map<String, String>, String> {
    return when (candidate.providerKind) {
      "gemini" -> {
        val body =
          JSONObject()
            .put(
              "contents",
              JSONArray().put(
                JSONObject().put(
                  "parts",
                  JSONArray().put(JSONObject().put("text", promptBody)),
                )
              ),
            )
            .toString()
        mapOf("Content-Type" to "application/json; charset=utf-8") to body
      }
      else -> {
        val body =
          JSONObject()
            .put("model", candidate.modelId)
            .put(
              "messages",
              JSONArray().put(
                JSONObject()
                  .put("role", "user")
                  .put("content", promptBody),
              ),
            )
            .toString()
        val headers =
          buildMap {
            put("Content-Type", "application/json; charset=utf-8")
            if (candidate.apiKey.isNotBlank()) {
              put("Authorization", "Bearer ${candidate.apiKey}")
            }
          }
        headers to body
      }
    }
  }

  private fun extractTextAndTokens(providerKind: String, rawBody: String): Pair<String, Long?> {
    return try {
      val root = JSONObject(rawBody)
      if (providerKind == "gemini") {
        val parts =
          root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) {
          for (i in 0 until parts.length()) {
            sb.append(parts.optJSONObject(i)?.optString("text").orEmpty())
          }
        }
        val usage = root.optJSONObject("usageMetadata")?.optLong("totalTokenCount", 0L)?.takeIf { it > 0L }
        sb.toString().trim() to usage
      } else {
        val content =
          root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
            .trim()
        val usage = root.optJSONObject("usage")?.optLong("total_tokens", 0L)?.takeIf { it > 0L }
        content to usage
      }
    } catch (_: Throwable) {
      "" to null
    }
  }

  private fun extractRemoteErrorMessage(rawBody: String): String {
    if (rawBody.isBlank()) return ""
    return runCatching {
      val j = JSONObject(rawBody)
      j.optJSONObject("error")?.optString("message").orEmpty()
        .ifBlank { j.optString("message") }
        .ifBlank { j.optString("detail") }
    }.getOrDefault("")
  }
}

object LxrProviderGateway {
  val circuitBreaker = ProviderCircuitBreaker(failureThreshold = 2, cooldownMs = 45_000L, authCooldownMs = 120_000L)
  val healthMonitor = ProviderHealthMonitor(circuitBreaker)
  private val defaultTransport = OkHttpGatewayTransport()
  private val defaultRouter = FreeFirstProviderRouter(circuitBreaker, healthMonitor, defaultTransport)
  private val fallbackHistory = java.util.concurrent.CopyOnWriteArrayList<FallbackHistoryEntry>()

  @Volatile var activeProviderDisplayId: String = "gemini:gemini-3.8-flash"
    private set

  @Volatile var lastActiveRouteStatusBn: String = "প্রস্তুত (Gemini 3.8 Flash Primary)"
    private set

  fun recordFallback(entry: FallbackHistoryEntry) {
    fallbackHistory.add(0, entry)
    while (fallbackHistory.size > 30) {
      runCatching { fallbackHistory.removeAt(fallbackHistory.lastIndex) }
    }
  }

  fun recentFallbackHistory(limit: Int = 15): List<FallbackHistoryEntry> =
    fallbackHistory.take(limit.coerceIn(1, 30))

  fun executeCriticalReasoning(
    ctx: Context,
    taskPrompt: String,
    screenContext: String = "",
    transport: LxrGatewayTransport? = null,
    sleeper: (Long) -> Unit = { ms -> if (ms > 0L) Thread.sleep(ms) },
  ): GatewayCallResult {
    val geminiKey = Store.apiKey(ctx).trim()
    val execCfg = Store.resolveExecutionConfig(ctx, taskType = "reasoning")
    val preferred =
      if (execCfg.jarvisModeActive) execCfg.heavyTaskModelId
      else Store.extraCriticalModel(ctx)
    val pplxKey = Store.perplexityApiKey(ctx).trim()
    val compatUrl = Store.openAiCompatBaseUrl(ctx).trim()
    val compatKey = Store.openAiCompatApiKey(ctx).trim()
    val compatModel = Store.openAiCompatModel(ctx).trim()
    val freeUrl = Store.freeLlmApiBaseUrl(ctx).trim()
    val freeKey = Store.freeLlmApiKey(ctx).trim()
    val freeModel = Store.freeLlmModel(ctx).trim()
    val omniUrl = Store.omniRouteBaseUrl(ctx).trim()
    val omniKey = Store.omniRouteApiKey(ctx).trim()
    val omniModel = Store.omniRouteModel(ctx).trim()
    val primaryProvider = Store.primaryNetworkProvider(ctx)
    val autoSwitch = Store.autoProviderSwitching(ctx)

    if (transport == null && geminiKey.isNotBlank()) {
      LxrModelRegistry.refreshDiscoveredModelsIfStale(geminiKey)
    }

    val router =
      if (transport == null) defaultRouter
      else FreeFirstProviderRouter(circuitBreaker, healthMonitor, transport, sleeper)

    val candidates =
      router.buildCandidates(
        geminiKey = geminiKey,
        preferredGeminiModel = preferred,
        perplexityKey = pplxKey,
        openAiCompatBaseUrl = compatUrl,
        openAiCompatApiKey = compatKey,
        openAiCompatModel = compatModel,
        freeLlmBaseUrl = freeUrl,
        freeLlmApiKey = freeKey,
        freeLlmModel = freeModel,
        omniRouteBaseUrl = omniUrl,
        omniRouteApiKey = omniKey,
        omniRouteModel = omniModel,
        primaryProvider = primaryProvider,
        autoSwitching = autoSwitch,
        taskPrompt = taskPrompt,
      )
    val promptBody =
      buildString {
        if (execCfg.jarvisModeActive && execCfg.activeSystemPrompt.isNotBlank()) {
          appendLine(execCfg.activeSystemPrompt)
          appendLine("[PROACTIVE JARVIS AUDIT]: সমাধান দেওয়ার আগে সম্ভাব্য ত্রুটি, সিস্টেম সীমাবদ্ধতা, রিস্ক সতর্কতা ও একটি নির্ভরযোগ্য বিকল্প সমাধান তুলে ধরো; এবং সবশেষে সংক্ষিপ্ত পরবর্তী পদক্ষেপ উল্লেখ করো।")
        }
        appendLine("তুমি LXR--AI-এর এক্সট্রা ক্রিটিক্যাল রিজনিং ও টাস্ক ইঞ্জিন। বসের কঠিন বা জটিল কাজের জন্য পরিষ্কার, সঠিক এবং কার্যকর বাংলা সমাধান ও ধাপ দাও।")
        if (screenContext.isNotBlank()) {
          appendLine("বর্তমান স্ক্রিন/সিস্টেম তথ্য: $screenContext")
        }
        appendLine("কাজ/প্রশ্ন: $taskPrompt")
      }
    val res =
      router.execute(
        candidates = candidates,
        promptBody = promptBody,
        onFallback = { ev -> recordFallback(ev) },
      )
    if (res.succeeded) {
      activeProviderDisplayId = res.providerId
      lastActiveRouteStatusBn = "সক্রিয়: ${res.providerId} (${res.attempts} প্রচেষ্টা ✓)"
    } else if (candidates.isNotEmpty()) {
      lastActiveRouteStatusBn = "ব্যর্থ: ${res.failureSummaryBn?.take(90) ?: "অজানা ত্রুটি"}"
    }
    return res
  }

  fun testProviderConnection(
    ctx: Context,
    providerKey: String,
    transport: LxrGatewayTransport? = null,
  ): ProviderConnectionTestResult {
    val startMs = System.currentTimeMillis()
    val tx = transport ?: defaultTransport
    return when (providerKey.lowercase()) {
      "gemini" -> {
        val key = Store.apiKey(ctx).trim()
        if (key.isBlank()) {
          return ProviderConnectionTestResult("gemini", configured = false, connected = false, httpCode = 0, latencyMs = 0L, messageBn = "DISCONNECTED — Gemini API Key ফাঁকা আছে।")
        }
        val model = LxrModelRegistry.normalizeVerifiedGeminiModel(Store.extraCriticalModel(ctx))
        val resp =
          tx.executePost(
            url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key",
            headers = mapOf("Content-Type" to "application/json; charset=utf-8"),
            jsonBody = """{"contents":[{"parts":[{"text":"Reply strictly with OK"}]}]}""",
          )
        val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (resp.code in 200..299 && resp.body.isNotBlank()) {
          healthMonitor.onSuccess("gemini:$model", lat, httpCode = resp.code)
          activeProviderDisplayId = "gemini:$model"
          ProviderConnectionTestResult("gemini", true, true, resp.code, lat, "CONNECTED ($model • ${lat}ms ✓)")
        } else {
          val kind = FailureClassifier.classify(resp)
          healthMonitor.onFailure("gemini:$model", kind.labelBn, isAuthFailure = (kind == GatewayFailureKind.AUTH_INVALID), httpCode = resp.code)
          ProviderConnectionTestResult("gemini", true, false, resp.code, lat, "ব্যর্থ (HTTP ${resp.code}): ${kind.labelBn}")
        }
      }
      "freellmapi" -> {
        val baseUrl = Store.freeLlmApiBaseUrl(ctx).trim().trimEnd('/')
        val key = Store.freeLlmApiKey(ctx).trim()
        if (!baseUrl.startsWith("https://", true) && key.isBlank()) {
          return ProviderConnectionTestResult("freellmapi", configured = false, connected = false, httpCode = 0, latencyMs = 0L, messageBn = "DISCONNECTED — FreeLLMAPI URL বা Key কনফিগার করা নেই।")
        }
        val effUrl = (if (baseUrl.startsWith("https://", true)) baseUrl else "https://apifreellm.com/api/v1").trimEnd('/')
        val model = Store.freeLlmModel(ctx)
        val headers = buildMap {
          put("Content-Type", "application/json; charset=utf-8")
          if (key.isNotBlank()) put("Authorization", "Bearer $key")
        }
        val resp = tx.executePost("$effUrl/chat/completions", headers, """{"model":"$model","messages":[{"role":"user","content":"OK"}]}""")
        val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (resp.code in 200..299) {
          healthMonitor.onSuccess("freellmapi:$model", lat, httpCode = resp.code)
          ProviderConnectionTestResult("freellmapi", true, true, resp.code, lat, "CONNECTED (FreeLLMAPI • ${lat}ms ✓)")
        } else {
          val kind = FailureClassifier.classify(resp)
          healthMonitor.onFailure("freellmapi:$model", kind.labelBn, isAuthFailure = (kind == GatewayFailureKind.AUTH_INVALID), httpCode = resp.code)
          ProviderConnectionTestResult("freellmapi", true, false, resp.code, lat, "ব্যর্থ (HTTP ${resp.code}): ${kind.labelBn}")
        }
      }
      "omniroute" -> {
        val baseUrl = Store.omniRouteBaseUrl(ctx).trim().trimEnd('/')
        val key = Store.omniRouteApiKey(ctx).trim()
        if (!baseUrl.startsWith("https://", true)) {
          return ProviderConnectionTestResult("omniroute", configured = false, connected = false, httpCode = 0, latencyMs = 0L, messageBn = "DISCONNECTED — OmniRoute HTTPS URL দেওয়া নেই।")
        }
        val model = Store.omniRouteModel(ctx)
        val headers = buildMap {
          put("Content-Type", "application/json; charset=utf-8")
          if (key.isNotBlank()) put("Authorization", "Bearer $key")
        }
        val resp = tx.executePost("$baseUrl/chat/completions", headers, """{"model":"$model","messages":[{"role":"user","content":"OK"}]}""")
        val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (resp.code in 200..299) {
          healthMonitor.onSuccess("omniroute:$model", lat, httpCode = resp.code)
          ProviderConnectionTestResult("omniroute", true, true, resp.code, lat, "CONNECTED (OmniRoute • ${lat}ms ✓)")
        } else {
          val kind = FailureClassifier.classify(resp)
          healthMonitor.onFailure("omniroute:$model", kind.labelBn, isAuthFailure = (kind == GatewayFailureKind.AUTH_INVALID), httpCode = resp.code)
          ProviderConnectionTestResult("omniroute", true, false, resp.code, lat, "ব্যর্থ (HTTP ${resp.code}): ${kind.labelBn}")
        }
      }
      "openai_compat" -> {
        val baseUrl = Store.openAiCompatBaseUrl(ctx).trim().trimEnd('/')
        val model = Store.openAiCompatModel(ctx).trim()
        val key = Store.openAiCompatApiKey(ctx).trim()
        if (!baseUrl.startsWith("https://", true) || model.isBlank()) {
          return ProviderConnectionTestResult("openai_compat", configured = false, connected = false, httpCode = 0, latencyMs = 0L, messageBn = "DISCONNECTED — OpenAI-Compat URL ও Model নাম দিন।")
        }
        val headers = buildMap {
          put("Content-Type", "application/json; charset=utf-8")
          if (key.isNotBlank()) put("Authorization", "Bearer $key")
        }
        val resp = tx.executePost("$baseUrl/chat/completions", headers, """{"model":"$model","messages":[{"role":"user","content":"OK"}]}""")
        val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (resp.code in 200..299) {
          healthMonitor.onSuccess("openai_compat:$model", lat, httpCode = resp.code)
          ProviderConnectionTestResult("openai_compat", true, true, resp.code, lat, "CONNECTED ($model • ${lat}ms ✓)")
        } else {
          val kind = FailureClassifier.classify(resp)
          healthMonitor.onFailure("openai_compat:$model", kind.labelBn, isAuthFailure = (kind == GatewayFailureKind.AUTH_INVALID), httpCode = resp.code)
          ProviderConnectionTestResult("openai_compat", true, false, resp.code, lat, "ব্যর্থ (HTTP ${resp.code}): ${kind.labelBn}")
        }
      }
      "perplexity" -> {
        val key = Store.perplexityApiKey(ctx).trim()
        if (key.isBlank()) {
          return ProviderConnectionTestResult("perplexity", configured = false, connected = false, httpCode = 0, latencyMs = 0L, messageBn = "DISCONNECTED — Perplexity API Key দেওয়া নেই।")
        }
        val resp = tx.executePost("https://api.perplexity.ai/chat/completions", mapOf("Content-Type" to "application/json", "Authorization" to "Bearer $key"), """{"model":"sonar","messages":[{"role":"user","content":"OK"}]}""")
        val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (resp.code in 200..299) {
          healthMonitor.onSuccess("perplexity:sonar", lat, httpCode = resp.code)
          ProviderConnectionTestResult("perplexity", true, true, resp.code, lat, "CONNECTED (Sonar • ${lat}ms ✓)")
        } else {
          val kind = FailureClassifier.classify(resp)
          healthMonitor.onFailure("perplexity:sonar", kind.labelBn, isAuthFailure = (kind == GatewayFailureKind.AUTH_INVALID), httpCode = resp.code)
          ProviderConnectionTestResult("perplexity", true, false, resp.code, lat, "ব্যর্থ (HTTP ${resp.code}): ${kind.labelBn}")
        }
      }
      else -> ProviderConnectionTestResult(providerKey, false, false, 0, 0L, "অজানা প্রোভাইডার")
    }
  }

  fun healthSummaryBn(): String {
    val snaps = healthMonitor.allSnapshots()
    if (snaps.isEmpty()) return "সব কনফিগার করা রুট CLOSED ও প্রস্তুত (Active: $activeProviderDisplayId)"
    return snaps.values.joinToString(" | ") { m ->
      "${m.providerId}=${m.circuitState.name} (OK=${m.successCount}, Err=${m.failureCount}, ${m.avgLatencyMs}ms)"
    }
  }

  fun resetForTest() {
    healthMonitor.reset()
    fallbackHistory.clear()
    activeProviderDisplayId = "gemini:gemini-3.8-flash"
    lastActiveRouteStatusBn = "প্রস্তুত (Gemini 3.8 Flash Primary)"
  }
}
