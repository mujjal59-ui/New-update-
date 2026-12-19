package com.example.skills

import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Remote Browser Automation Controller for browser-use/browser-use (MIT).
 * Chromium + Python CDP cannot run inside an Android APK; this client connects to a
 * user-configured authenticated HTTPS Browser Use backend and enforces:
 * - Pre-action page-state capture
 * - Post-action page-state verification (NEVER assumes clicking a button succeeded)
 * - Prompt-injection sanitization of extracted page content
 * - Honest DISABLED / NOT_INSTALLED state when no remote endpoint is configured.
 */
object LxrBrowserUseEngine {

  data class PageStateSnapshot(
    val url: String,
    val title: String,
    val domDigest: String,
    val visibleTextSnippet: String,
  )

  data class BrowserActionVerification(
    val verified: Boolean,
    val reason: String,
    val preState: PageStateSnapshot,
    val postState: PageStateSnapshot?,
  )

  data class RemoteBrowserResponse(
    val ok: Boolean,
    val verified: Boolean,
    val statusLabel: String,
    val message: String,
    val sanitizedExtractedData: String = "",
    val httpCode: Int = 0,
  )

  private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .build()
  }

  /**
   * Independent page-state verifier: compares pre-action and post-action snapshots.
   * Never reports success merely because a click request returned HTTP 200.
   */
  fun verifyPageStateTransition(
    preState: PageStateSnapshot,
    postState: PageStateSnapshot?,
    expectedUrlFragment: String? = null,
    expectedTextFragment: String? = null,
  ): BrowserActionVerification {
    if (postState == null) {
      return BrowserActionVerification(
        verified = false,
        reason = "Post-action page state missing; action cannot be verified.",
        preState = preState,
        postState = null,
      )
    }
    if (!expectedUrlFragment.isNullOrBlank() && !postState.url.contains(expectedUrlFragment, ignoreCase = true)) {
      return BrowserActionVerification(
        verified = false,
        reason = "URL did not navigate to expected target containing '$expectedUrlFragment' (actual='${postState.url}').",
        preState = preState,
        postState = postState,
      )
    }
    if (!expectedTextFragment.isNullOrBlank() && !postState.visibleTextSnippet.contains(expectedTextFragment, ignoreCase = true)) {
      return BrowserActionVerification(
        verified = false,
        reason = "Expected text '$expectedTextFragment' was not found on resulting page.",
        preState = preState,
        postState = postState,
      )
    }
    val stateChanged =
      postState.url != preState.url ||
        postState.title != preState.title ||
        postState.domDigest != preState.domDigest ||
        !expectedTextFragment.isNullOrBlank()
    return if (stateChanged) {
      BrowserActionVerification(true, "Post-action page state verified changed/matched expectations.", preState, postState)
    } else {
      BrowserActionVerification(false, "Page state unchanged after action (URL, title, and DOM digest identical).", preState, postState)
    }
  }

  fun probeRemoteBackend(baseUrl: String, apiKey: String): RemoteBrowserResponse {
    if (baseUrl.isBlank()) {
      return RemoteBrowserResponse(
        ok = false,
        verified = false,
        statusLabel = SkillLifecycleState.NOT_INSTALLED.label,
        message = "No remote Browser Use backend configured. Python/Chromium runs externally via authenticated HTTPS API.",
      )
    }
    if (!LxrSecurityApprovalGuard.isValidBackendUrl(baseUrl)) {
      return RemoteBrowserResponse(
        ok = false,
        verified = false,
        statusLabel = SkillLifecycleState.FAILED.label,
        message = "Invalid Browser Use endpoint URL: HTTPS is strictly required.",
      )
    }
    if (apiKey.isBlank()) {
      return RemoteBrowserResponse(
        ok = false,
        verified = false,
        statusLabel = SkillLifecycleState.CONFIGURED.label,
        message = "Endpoint URL set, but authentication API key is missing.",
      )
    }
    return try {
      val req =
        Request.Builder()
          .url("${baseUrl.trimEnd('/')}/health")
          .header("Authorization", "Bearer ${apiKey.trim()}")
          .get()
          .build()
      httpClient.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) {
          RemoteBrowserResponse(true, true, SkillLifecycleState.CONNECTED.label, "Remote Browser Use backend reachable (HTTP ${resp.code}).", httpCode = resp.code)
        } else {
          RemoteBrowserResponse(false, false, SkillLifecycleState.FAILED.label, "Remote Browser Use backend returned HTTP ${resp.code}.", httpCode = resp.code)
        }
      }
    } catch (e: Exception) {
      RemoteBrowserResponse(false, false, SkillLifecycleState.FAILED.label, "Remote Browser Use unreachable: ${e.javaClass.simpleName}: ${e.message ?: "error"}")
    }
  }

  /**
   * Executes a remote browser task via authenticated HTTPS API and verifies returned pre/post page states.
   */
  fun executeRemoteTask(
    baseUrl: String,
    apiKey: String,
    instruction: String,
    targetUrl: String,
    explicitUserApproved: Boolean,
    expectedTextFragment: String? = null,
  ): RemoteBrowserResponse {
    val approval = LxrSecurityApprovalGuard.checkApproval("remote_browser_act", explicitUserApproved)
    if (!approval.allowed) {
      return RemoteBrowserResponse(false, false, "AWAITING_APPROVAL", approval.reason)
    }
    if (baseUrl.isBlank() || apiKey.isBlank()) {
      return RemoteBrowserResponse(
        ok = false,
        verified = false,
        statusLabel = SkillLifecycleState.DISABLED.label,
        message = "Remote Browser Use backend is not configured (URL and API key required). No simulated execution performed.",
      )
    }
    if (!LxrSecurityApprovalGuard.isValidBackendUrl(baseUrl) || !LxrSecurityApprovalGuard.isValidBackendUrl(targetUrl)) {
      return RemoteBrowserResponse(false, false, SkillLifecycleState.FAILED.label, "Both backend URL and target URL must be valid HTTPS URLs.")
    }
    val payload =
      JSONObject().apply {
        put("instruction", instruction.trim())
        put("target_url", targetUrl.trim())
        put("capture_pre_post_state", true)
      }
    return try {
      val req =
        Request.Builder()
          .url("${baseUrl.trimEnd('/')}/tasks")
          .header("Authorization", "Bearer ${apiKey.trim()}")
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
      httpClient.newCall(req).execute().use { resp ->
        val rawBody = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          return RemoteBrowserResponse(false, false, SkillLifecycleState.FAILED.label, "Remote task failed with HTTP ${resp.code}.", httpCode = resp.code)
        }
        val json = JSONObject(rawBody)
        val preObj = json.optJSONObject("pre_state")
        val postObj = json.optJSONObject("post_state")
        if (preObj == null || postObj == null) {
          return RemoteBrowserResponse(
            ok = true,
            verified = false,
            statusLabel = "UNVERIFIED",
            message = "Remote backend responded HTTP ${resp.code}, but pre_state/post_state snapshots were missing.",
            sanitizedExtractedData = LxrSecurityApprovalGuard.sanitizeUntrustedContent(json.optString("result"), targetUrl),
            httpCode = resp.code,
          )
        }
        val pre = PageStateSnapshot(preObj.optString("url"), preObj.optString("title"), preObj.optString("dom_digest"), preObj.optString("text"))
        val post = PageStateSnapshot(postObj.optString("url"), postObj.optString("title"), postObj.optString("dom_digest"), postObj.optString("text"))
        val ver = verifyPageStateTransition(pre, post, expectedTextFragment = expectedTextFragment)
        RemoteBrowserResponse(
          ok = true,
          verified = ver.verified,
          statusLabel = if (ver.verified) SkillLifecycleState.VERIFIED.label else "UNVERIFIED",
          message = ver.reason,
          sanitizedExtractedData = LxrSecurityApprovalGuard.sanitizeUntrustedContent(json.optString("result"), post.url),
          httpCode = resp.code,
        )
      }
    } catch (e: Exception) {
      RemoteBrowserResponse(false, false, SkillLifecycleState.FAILED.label, "Remote task error: ${e.javaClass.simpleName}: ${e.message ?: "error"}")
    }
  }
}
