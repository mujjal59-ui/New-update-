package com.example.service

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.util.Base64
import com.example.data.LxrCloudAuthManager
import com.example.data.Store
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class DesignatedAccountStatus(
  val designatedEmail: String = LxrGmailInboxEngine.DESIGNATED_GMAIL,
  val activeSignedInEmail: String = "",
  val matchesDesignated: Boolean = false,
  val gmailInboxAuthorized: Boolean = false,
  val channelVerified: Boolean = false,
  val setupNeeded: Boolean = true,
  val statusSummaryBn: String = "",
)

data class GmailAttachmentMeta(
  val attachmentId: String,
  val fileName: String,
  val mimeType: String,
  val sizeBytes: Long,
)

data class YoutubeInvitationDetails(
  val detected: Boolean = false,
  val channelTitle: String = "",
  val channelId: String = "",
  val inviterLabel: String = "",
  val roleLabel: String = "",
  val acceptUrl: String = "",
  val summaryBn: String = "",
)

data class GoogleTokenInfo(
  val valid: Boolean = false,
  val email: String = "",
  val expiresInSec: Long = 0L,
  val scopes: List<String> = emptyList(),
  val errorReason: String = "",
)

data class GoogleApiErrorAnalysis(
  val httpCode: Int,
  val reasonCode: String,
  val isApiNotEnabled: Boolean,
  val isAuthExpired: Boolean,
  val isMissingScope: Boolean,
  val projectIdOrNumber: String,
  val enableUrl: String,
  val userFriendlyBn: String,
)

data class GmailMessageSummary(
  val id: String,
  val threadId: String,
  val subject: String,
  val from: String,
  val date: String,
  val snippet: String,
  val isUnread: Boolean,
  val hasAttachments: Boolean,
  val invitation: YoutubeInvitationDetails = YoutubeInvitationDetails(),
)

data class GmailMessageDetail(
  val id: String,
  val threadId: String,
  val subject: String,
  val from: String,
  val to: String,
  val date: String,
  val messageIdHeader: String,
  val snippet: String,
  val bodyText: String,
  val isUnread: Boolean,
  val attachments: List<GmailAttachmentMeta>,
  val invitation: YoutubeInvitationDetails,
)

sealed class GoogleAccessLaunchOutcome {
  data class AlreadyAuthorized(
    val email: String,
    val discoveredChannels: List<DiscoveredYoutubeChannel>,
    val messageBn: String,
  ) : GoogleAccessLaunchOutcome()

  data class NeedsConsentSheet(
    val intentSender: IntentSender,
  ) : GoogleAccessLaunchOutcome()

  data class Failed(
    val messageBn: String,
  ) : GoogleAccessLaunchOutcome()
}

data class GmailInboxLoadResult(
  val succeeded: Boolean,
  val accountEmail: String,
  val messages: List<GmailMessageSummary>,
  val statusMessageBn: String,
)

/**
 * Real Gmail REST API v1 + Google AuthorizationClient Engine for LxR Gmail Inbox &
 * YouTube Studio Manager Invitation handling (Zero mock/demo emails, zero fake creation).
 */
object LxrGmailInboxEngine {

  const val DESIGNATED_GMAIL = "Lxrai306611@gmail.com"
  const val GOOGLE_SIGNUP_URL = "https://accounts.google.com/signup"

  val COMBINED_GOOGLE_SCOPES = listOf(
    "https://www.googleapis.com/auth/userinfo.email",
    "https://www.googleapis.com/auth/gmail.readonly",
    "https://www.googleapis.com/auth/gmail.modify",
    "https://www.googleapis.com/auth/gmail.send",
    "https://www.googleapis.com/auth/youtube.readonly",
    "https://www.googleapis.com/auth/youtube",
    "https://www.googleapis.com/auth/youtube.upload",
    "https://www.googleapis.com/auth/yt-analytics.readonly",
  )

  private val httpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .build()
  }

  fun evaluateDesignatedAccountStatus(context: Context): DesignatedAccountStatus {
    val oauth = OAuthTokenStore.getStatus(context)
    val cloud = runCatching { LxrCloudAuthManager.currentAuthSnapshot(context) }.getOrNull()
    val storedEmail = OAuthTokenStore.getAccountEmail(context).trim()
    val effectiveEmail = storedEmail.ifBlank { cloud?.email.orEmpty().trim() }
    val matches = effectiveEmail.equals(DESIGNATED_GMAIL, ignoreCase = true)
    val hasGmailScope = oauth.grantedScopes.any { it.contains("gmail.") }
    val gmailAuthorized = oauth.connected && (hasGmailScope || oauth.grantedScopes.isEmpty())
    val verified = oauth.connected && oauth.channelVerified && oauth.channelId.isNotBlank()

    val summaryBn = when {
      effectiveEmail.isBlank() ->
        "নির্ধারিত LxR Gmail ($DESIGNATED_GMAIL) এখনও ডিভাইসে যুক্ত হয়নি। অ্যাকাউন্ট তৈরি না থাকলে Google-এ তৈরি করে নিচের Google Connect দিয়ে যুক্ত করুন।"
      !oauth.connected && oauth.channelId.isNotBlank() ->
        "$effectiveEmail ও চ্যানেল (${oauth.channelTitle.ifBlank { oauth.channelId }}) সংরক্ষিত আছে — সেশন রিনিউ করতে রিফ্রেশ বা 'Google Connect' চাপুন।"
      !oauth.connected ->
        "$effectiveEmail সেশনের অনুমতি মেয়াদোত্তীর্ণ বা সংযোগ বিচ্ছিন্ন — 'Google Connect' দিয়ে পুনরায় অনুমতি দিন।"
      !matches && verified ->
        "সতর্কতা: বর্তমানে যুক্ত অ্যাকাউন্ট '$effectiveEmail' (নির্ধারিত '$DESIGNATED_GMAIL' নয়), তবে YouTube চ্যানেল (${oauth.channelTitle.ifBlank { oauth.channelId }}) সক্রিয় ✓"
      !matches ->
        "সতর্কতা: বর্তমানে যুক্ত অ্যাকাউন্ট '$effectiveEmail' — নির্ধারিত '$DESIGNATED_GMAIL' নয়। চাইলে এই অ্যাকাউন্ট ব্যবহার করতে পারেন অথবা '$DESIGNATED_GMAIL' দিয়ে Connect করুন।"
      gmailAuthorized && verified ->
        "প্রকৃত যাচাইকৃত: $DESIGNATED_GMAIL সংযুক্ত ও YouTube চ্যানেল (${oauth.channelTitle.ifBlank { oauth.channelId }}) সক্রিয় ✓"
      gmailAuthorized ->
        "$DESIGNATED_GMAIL ইনবক্স সংযুক্ত ✓ — এখনও কোনো YouTube চ্যানেল অনুমোদিত পাওয়া যায়নি; Boss ইনভাইট পাঠালে Inbox থেকে Accept করে 'চ্যানেল খুঁজুন' চাপুন।"
      else ->
        "$effectiveEmail সাইন-ইন আছে — Inbox ও YouTube Studio অনুমতি দিতে 'Google Connect' চাপুন।"
    }
    return DesignatedAccountStatus(
      designatedEmail = DESIGNATED_GMAIL,
      activeSignedInEmail = effectiveEmail,
      matchesDesignated = matches,
      gmailInboxAuthorized = gmailAuthorized,
      channelVerified = verified,
      setupNeeded = !gmailAuthorized,
      statusSummaryBn = summaryBn,
    )
  }

  internal fun resolvePreferredGoogleAccount(context: Context, explicitEmail: String = ""): Account? {
    val targetEmail = explicitEmail.trim()
      .ifBlank { OAuthTokenStore.getAccountEmail(context).trim() }
      .ifBlank { DESIGNATED_GMAIL }
    val deviceAccounts = runCatching {
      AccountManager.get(context.applicationContext).getAccountsByType("com.google").toList()
    }.getOrDefault(emptyList())
    val matched = deviceAccounts.firstOrNull { it.name.equals(targetEmail, ignoreCase = true) }
    if (matched != null) return matched
    val storedOnly = OAuthTokenStore.getAccountEmail(context).trim()
    return if (storedOnly.contains("@")) Account(storedOnly, "com.google") else null
  }

  internal fun parseTokenInfoJson(rawJson: String, httpOk: Boolean = true): GoogleTokenInfo {
    if (rawJson.isBlank()) return GoogleTokenInfo(valid = false, errorReason = "Empty token validation response")
    return runCatching {
      val json = JSONObject(rawJson)
      val err = json.optString("error_description").ifBlank { json.optString("error") }
      if (!httpOk || err.isNotBlank()) {
        return@runCatching GoogleTokenInfo(valid = false, errorReason = err.ifBlank { "Invalid token" })
      }
      val email = json.optString("email").trim()
      val exp = json.optString("expires_in").toLongOrNull() ?: json.optLong("expires_in", 3500L)
      val scopes = json.optString("scope").split(' ').map { it.trim() }.filter { it.isNotBlank() }
      GoogleTokenInfo(
        valid = exp > 0L || email.isNotBlank() || scopes.isNotEmpty(),
        email = email,
        expiresInSec = exp.coerceAtLeast(60L),
        scopes = scopes,
      )
    }.getOrElse {
      GoogleTokenInfo(valid = false, errorReason = "Malformed token info")
    }
  }

  internal fun fetchTokenInfo(accessToken: String): GoogleTokenInfo {
    if (accessToken.isBlank()) return GoogleTokenInfo(valid = false, errorReason = "Blank access token")
    return runCatching {
      val url = "https://oauth2.googleapis.com/tokeninfo?access_token=${URLEncoder.encode(accessToken, "UTF-8")}"
      val req = Request.Builder().url(url).build()
      httpClient.newCall(req).execute().use { resp ->
        parseTokenInfoJson(resp.body?.string().orEmpty(), httpOk = resp.isSuccessful)
      }
    }.getOrElse { err ->
      GoogleTokenInfo(valid = false, errorReason = err.localizedMessage ?: "Token verification network error")
    }
  }

  internal fun extractGoogleApiError(rawBody: String, httpCode: Int): String {
    if (rawBody.isBlank()) return "HTTP $httpCode"
    return runCatching {
      val root = JSONObject(rawBody)
      val errObj = root.optJSONObject("error")
      if (errObj != null) {
        val msg = errObj.optString("message").trim()
        val reason = errObj.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty().trim()
        listOfNotNull(
          msg.takeIf { it.isNotBlank() },
          reason.takeIf { it.isNotBlank() }?.let { "[$it]" },
        ).joinToString(" ").ifBlank { "HTTP $httpCode" }
      } else {
        val desc = root.optString("error_description").ifBlank { root.optString("error") }.trim()
        desc.ifBlank { "HTTP $httpCode" }
      }
    }.getOrElse { "HTTP $httpCode" }
      .replace(Regex("\\bOAuth\\b", RegexOption.IGNORE_CASE), "Google অনুমতি")
  }

  internal fun classifyGoogleApiHttpError(
    rawBody: String,
    httpCode: Int,
    apiDisplayName: String,
    fallbackConsoleUrl: String = "",
  ): GoogleApiErrorAnalysis {
    val cleanMsg = extractGoogleApiError(rawBody, httpCode)
    val lower = rawBody.lowercase(Locale.US)
    val parsedReason = runCatching {
      val errObj = JSONObject(rawBody).optJSONObject("error")
      errObj?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty()
    }.getOrDefault("")

    val urlMatch = Regex("""https://console\.developers\.google\.com/[^\s"'\\]+""", RegexOption.IGNORE_CASE)
      .find(rawBody)?.value.orEmpty()
      .ifBlank {
        Regex("""https://console\.cloud\.google\.com/[^\s"'\\]+""", RegexOption.IGNORE_CASE)
          .find(rawBody)?.value.orEmpty()
      }
    val projectNum = Regex("""project[=/](\d{6,16})""", RegexOption.IGNORE_CASE)
      .find(urlMatch.ifBlank { rawBody })?.groupValues?.getOrNull(1)
      ?: Regex("""project\s+(\d{6,16})""", RegexOption.IGNORE_CASE)
        .find(rawBody)?.groupValues?.getOrNull(1)
        .orEmpty()

    val isDisabled = httpCode == 403 && (
      parsedReason.equals("accessNotConfigured", ignoreCase = true) ||
        lower.contains("accessnotconfigured") ||
        lower.contains("has not been used in project") ||
        lower.contains("it is disabled") ||
        lower.contains("service_disabled")
      )
    val isMissingScope = httpCode == 403 && !isDisabled && (
      parsedReason.equals("insufficientPermissions", ignoreCase = true) ||
        lower.contains("insufficient") ||
        lower.contains("scope")
      )
    val isExpired = httpCode == 401 || parsedReason.equals("authError", ignoreCase = true)

    val enableUrl = if (isDisabled) {
      urlMatch.ifBlank {
        if (fallbackConsoleUrl.isNotBlank() && projectNum.isNotBlank()) {
          val sep = if (fallbackConsoleUrl.contains("?")) "&" else "?"
          "${fallbackConsoleUrl}${sep}project=$projectNum"
        } else {
          fallbackConsoleUrl
        }
      }
    } else ""

    val friendlyBn = when {
      isDisabled -> {
        val projTag = if (projectNum.isNotBlank()) "প্রজেক্ট $projectNum" else "Google Cloud প্রজেক্ট"
        "Action Required: $projTag-এ $apiDisplayName চালু করা নেই (403) — ব্রাউজারে Enable করে অ্যাপে ফিরলেই অটো যাচাই হবে।"
      }
      isExpired ->
        "$apiDisplayName অনুমতি মেয়াদোত্তীর্ণ (401) — 'Enable All Connections & Verify' বা 'Google Connect' চাপুন।"
      isMissingScope ->
        "$apiDisplayName-এর প্রয়োজনীয় স্কোপ অনুমোদিত নয় (403) — পুনরায় 'Enable All Connections & Verify' দিন।"
      else -> "$apiDisplayName ত্রুটি ($httpCode: $cleanMsg)।"
    }

    return GoogleApiErrorAnalysis(
      httpCode = httpCode,
      reasonCode = parsedReason.ifBlank { "HTTP_$httpCode" },
      isApiNotEnabled = isDisabled,
      isAuthExpired = isExpired,
      isMissingScope = isMissingScope,
      projectIdOrNumber = projectNum,
      enableUrl = enableUrl,
      userFriendlyBn = friendlyBn,
    )
  }

  suspend fun trySilentRefreshGoogleToken(context: Context): String? = withContext(Dispatchers.IO) {
    val appCtx = context.applicationContext
    val oldTok = OAuthTokenStore.getRawAccessToken(appCtx)
    if (oldTok.isNotBlank()) {
      OAuthTokenStore.clearGmsCachedTokenSafely(appCtx, oldTok)
    }
    runCatching {
      val builder = AuthorizationRequest.builder()
        .setRequestedScopes(COMBINED_GOOGLE_SCOPES.map { Scope(it) })
      resolvePreferredGoogleAccount(appCtx)?.let { builder.setAccount(it) }
      val authResult = Identity.getAuthorizationClient(appCtx)
        .authorize(builder.build())
        .await()
      if (authResult.hasResolution()) return@runCatching null
      val newToken = authResult.accessToken.orEmpty().trim()
      if (newToken.isBlank()) return@runCatching null
      val info = fetchTokenInfo(newToken)
      if (!info.valid) {
        OAuthTokenStore.clearGmsCachedTokenSafely(appCtx, newToken)
        return@runCatching null
      }
      val resolvedEmail = info.email.ifBlank { fetchGoogleAccountEmail(newToken) }
      val resolvedScopes = info.scopes.ifEmpty { authResult.grantedScopes }.ifEmpty { COMBINED_GOOGLE_SCOPES }
      OAuthTokenStore.saveTokens(
        context = appCtx,
        accessToken = newToken,
        refreshToken = OAuthTokenStore.getRefreshToken(appCtx),
        expiresInSec = info.expiresInSec,
        scopes = resolvedScopes,
        accountEmail = resolvedEmail,
      )
      newToken
    }.getOrNull()
  }

  suspend fun requestUnifiedGoogleAuthorization(activity: Activity): GoogleAccessLaunchOutcome {
    return runCatching {
      val prevTok = OAuthTokenStore.getRawAccessToken(activity.applicationContext)
      if (prevTok.isNotBlank()) {
        withContext(Dispatchers.IO) {
          OAuthTokenStore.clearGmsCachedTokenSafely(activity.applicationContext, prevTok)
        }
      }
      val builder = AuthorizationRequest.builder()
        .setRequestedScopes(COMBINED_GOOGLE_SCOPES.map { Scope(it) })
      val storedEmail = OAuthTokenStore.getAccountEmail(activity.applicationContext).trim()
      if (storedEmail.equals(DESIGNATED_GMAIL, ignoreCase = true)) {
        resolvePreferredGoogleAccount(activity.applicationContext, DESIGNATED_GMAIL)?.let {
          builder.setAccount(it)
        }
      }
      val authResult = Identity.getAuthorizationClient(activity)
        .authorize(builder.build())
        .await()

      if (authResult.hasResolution()) {
        val pending = authResult.pendingIntent
          ?: return GoogleAccessLaunchOutcome.Failed("Google অনুমতি পপ-আপ তৈরি করা যায়নি।")
        GoogleAccessLaunchOutcome.NeedsConsentSheet(pending.intentSender)
      } else {
        finalizeAuthorizationResult(activity, authResult)
      }
    }.getOrElse { err ->
      GoogleAccessLaunchOutcome.Failed(
        "Google অনুমতি শুরু করা যায়নি: ${err.localizedMessage ?: err.javaClass.simpleName}",
      )
    }
  }

  suspend fun handleConsentActivityResult(
    activity: Activity,
    data: Intent?,
  ): GoogleAccessLaunchOutcome {
    if (data == null) {
      return GoogleAccessLaunchOutcome.Failed("Google অনুমতি বাতিল করা হয়েছে বা কোনো তথ্য পাওয়া যায়নি।")
    }
    return runCatching {
      val authResult = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
      finalizeAuthorizationResult(activity, authResult)
    }.getOrElse { err ->
      GoogleAccessLaunchOutcome.Failed(
        "Google অনুমতি সম্পন্ন হয়নি: ${err.localizedMessage ?: err.javaClass.simpleName}",
      )
    }
  }

  private suspend fun finalizeAuthorizationResult(
    context: Context,
    authResult: AuthorizationResult,
  ): GoogleAccessLaunchOutcome = withContext(Dispatchers.IO) {
    val accessToken = authResult.accessToken.orEmpty().trim()
    if (accessToken.isBlank()) {
      return@withContext GoogleAccessLaunchOutcome.Failed("Google অনুমতির অ্যাক্সেস টোকেন পাওয়া যায়নি।")
    }
    val tokenInfo = fetchTokenInfo(accessToken)
    if (!tokenInfo.valid) {
      OAuthTokenStore.clearGmsCachedTokenSafely(context, accessToken)
      OAuthTokenStore.invalidateAccessToken(context, keepEmail = true)
      return@withContext GoogleAccessLaunchOutcome.Failed(
        "Google টোকেন যাচাই হয়নি (${tokenInfo.errorReason.ifBlank { "Expired/Invalid" }}) — পুনরায় Google Connect দিন।",
      )
    }

    val userEmail = tokenInfo.email.ifBlank { fetchGoogleAccountEmail(accessToken) }
    val granted = tokenInfo.scopes.ifEmpty { authResult.grantedScopes }.ifEmpty { COMBINED_GOOGLE_SCOPES }

    OAuthTokenStore.saveTokens(
      context = context,
      accessToken = accessToken,
      refreshToken = "",
      expiresInSec = tokenInfo.expiresInSec,
      scopes = granted,
      accountEmail = userEmail,
      channelVerified = false,
    )

    val channels = LxrYoutubeChannelEngine.discoverAuthorizedChannels(context)
    val channelVerified = channels.isNotEmpty()
    OAuthTokenStore.setChannelVerified(context, channelVerified)

    val emailLabel = userEmail.ifBlank { "Google Account" }
    val msg = if (channelVerified) {
      "$emailLabel যুক্ত ও ${channels.size}টি YouTube চ্যানেল যাচাই সম্পন্ন ✓"
    } else {
      "$emailLabel ইনবক্স যুক্ত হয়েছে ✓ — এখনও কোনো অনুমোদিত YouTube চ্যানেল পাওয়া যায়নি; Inbox থেকে Studio ইনভাইট Accept করে 'চ্যানেল খুঁজুন' চাপুন।"
    }
    GoogleAccessLaunchOutcome.AlreadyAuthorized(
      email = userEmail,
      discoveredChannels = channels,
      messageBn = msg,
    )
  }

  private fun fetchGoogleAccountEmail(accessToken: String): String {
    return runCatching {
      val req = Request.Builder()
        .url("https://www.googleapis.com/oauth2/v2/userinfo")
        .header("Authorization", "Bearer $accessToken")
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use ""
        JSONObject(resp.body?.string().orEmpty()).optString("email").trim()
      }
    }.getOrDefault("")
  }

  /**
   * Executes an authenticated HTTP request with automatic 401 token purge + silent GMS refresh + 1 retry.
   */
  internal suspend fun executeWithAuthRetry(
    context: Context,
    buildRequest: (token: String) -> Request,
  ): Triple<Int, String, String?> = withContext(Dispatchers.IO) {
    var tok: String = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context)
      ?.takeIf { it.isNotBlank() }
      ?: return@withContext Triple(401, "", null)
    var attempt = 0
    while (attempt < 2) {
      val req = buildRequest(tok)
      val (code, body) = httpClient.newCall(req).execute().use { resp ->
        resp.code to resp.body?.string().orEmpty()
      }
      if (code != 401) {
        return@withContext Triple(code, body, tok)
      }
      OAuthTokenStore.clearGmsCachedTokenSafely(context, tok)
      OAuthTokenStore.invalidateAccessToken(context, keepEmail = true)
      if (attempt == 1) {
        return@withContext Triple(401, body, null)
      }
      val refreshed = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context, forceRefresh = true)
      if (refreshed.isNullOrBlank()) {
        return@withContext Triple(401, body, null)
      }
      tok = refreshed
      attempt++
    }
    Triple(401, "", null)
  }

  // ==================== Real Gmail REST API v1 ====================

  suspend fun listInboxMessages(
    context: Context,
    query: String = "",
    maxResults: Int = 20,
    includeAllMail: Boolean = false,
  ): GmailInboxLoadResult = withContext(Dispatchers.IO) {
    runCatching {
      val encodedQ = if (query.isNotBlank()) "&q=${URLEncoder.encode(query.trim(), "UTF-8")}" else ""
      val labelParam = if (includeAllMail || query.contains("youtube", ignoreCase = true) || query.contains("invitation", ignoreCase = true)) {
        ""
      } else {
        "labelIds=INBOX&"
      }
      val listUrl =
        "https://gmail.googleapis.com/gmail/v1/users/me/messages?${labelParam}maxResults=${maxResults.coerceIn(1, 35)}$encodedQ"

      val (code, raw, activeTok) = executeWithAuthRetry(context) { tok ->
        Request.Builder().url(listUrl).header("Authorization", "Bearer $tok").build()
      }
      val email = OAuthTokenStore.getAccountEmail(context)
      if (code !in 200..299 || activeTok.isNullOrBlank()) {
        val classified = classifyGoogleApiHttpError(
          rawBody = raw,
          httpCode = code,
          apiDisplayName = "Gmail API",
          fallbackConsoleUrl = "https://console.developers.google.com/apis/api/gmail.googleapis.com/overview",
        )
        return@withContext GmailInboxLoadResult(false, email, emptyList(), classified.userFriendlyBn)
      }

      val arr = JSONObject(raw).optJSONArray("messages") ?: JSONArray()
      val ids = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() } }

      if (ids.isEmpty()) {
        return@withContext GmailInboxLoadResult(
          succeeded = true,
          accountEmail = email,
          messages = emptyList(),
          statusMessageBn = if (query.isBlank()) "ইনবক্স ফাঁকা — কোনো মেসেজ পাওয়া যায়নি।" else "'$query' দিয়ে কোনো মেইল পাওয়া যায়নি।",
        )
      }

      val summaries = ids.map { msgId ->
        async { fetchMessageSummary(activeTok, msgId) }
      }.awaitAll().filterNotNull()

      if (query.isBlank()) {
        saveCachedInboxMessages(context, summaries)
      }

      GmailInboxLoadResult(
        succeeded = true,
        accountEmail = email,
        messages = summaries,
        statusMessageBn = "${summaries.size}টি প্রকৃত ইমেইল লোড হয়েছে ✓",
      )
    }.getOrElse { err ->
      val email = OAuthTokenStore.getAccountEmail(context)
      GmailInboxLoadResult(false, email, emptyList(), "ইনবক্স নেটওয়ার্ক ত্রুটি: ${err.message}")
    }
  }

  fun serializeInboxMessagesJson(messages: List<GmailMessageSummary>): String {
    val arr = JSONArray()
    messages.take(35).forEach { m ->
      val invObj =
        JSONObject()
          .put("detected", m.invitation.detected)
          .put("channelTitle", m.invitation.channelTitle)
          .put("channelId", m.invitation.channelId)
          .put("inviterLabel", m.invitation.inviterLabel)
          .put("roleLabel", m.invitation.roleLabel)
          .put("acceptUrl", m.invitation.acceptUrl)
          .put("summaryBn", m.invitation.summaryBn)
      arr.put(
        JSONObject()
          .put("id", m.id)
          .put("threadId", m.threadId)
          .put("subject", m.subject)
          .put("from", m.from)
          .put("date", m.date)
          .put("snippet", m.snippet)
          .put("isUnread", m.isUnread)
          .put("hasAttachments", m.hasAttachments)
          .put("invitation", invObj)
      )
    }
    return arr.toString()
  }

  fun deserializeInboxMessagesJson(rawJson: String): List<GmailMessageSummary> {
    if (rawJson.isBlank() || rawJson == "[]") return emptyList()
    return runCatching {
      val arr = JSONArray(rawJson)
      (0 until arr.length()).mapNotNull { i ->
        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
        val id = obj.optString("id")
        if (id.isBlank()) return@mapNotNull null
        val invObj = obj.optJSONObject("invitation")
        val inv =
          if (invObj != null) {
            YoutubeInvitationDetails(
              detected = invObj.optBoolean("detected", false),
              channelTitle = invObj.optString("channelTitle"),
              channelId = invObj.optString("channelId"),
              inviterLabel = invObj.optString("inviterLabel"),
              roleLabel = invObj.optString("roleLabel"),
              acceptUrl = invObj.optString("acceptUrl"),
              summaryBn = invObj.optString("summaryBn"),
            )
          } else {
            YoutubeInvitationDetails()
          }
        GmailMessageSummary(
          id = id,
          threadId = obj.optString("threadId"),
          subject = obj.optString("subject"),
          from = obj.optString("from"),
          date = obj.optString("date"),
          snippet = obj.optString("snippet"),
          isUnread = obj.optBoolean("isUnread", false),
          hasAttachments = obj.optBoolean("hasAttachments", false),
          invitation = inv,
        )
      }
    }.getOrDefault(emptyList())
  }

  fun saveCachedInboxMessages(context: Context, messages: List<GmailMessageSummary>) {
    Store.setCachedGmailInboxJson(context, serializeInboxMessagesJson(messages))
  }

  fun loadCachedInboxMessages(context: Context): List<GmailMessageSummary> =
    deserializeInboxMessagesJson(Store.cachedGmailInboxJson(context))

  /**
   * Searches all Gmail folders (Inbox + Archived/Accepted) for YouTube Studio channel permission invitations.
   */
  suspend fun searchYoutubeInvitationMessages(
    context: Context,
    maxResults: Int = 15,
  ): List<GmailMessageSummary> {
    val q = "(subject:(\"Invitation to access the channel\") OR from:youtube.com OR \"access the channel\")"
    val res = listInboxMessages(
      context = context,
      query = q,
      maxResults = maxResults,
      includeAllMail = true,
    )
    return res.messages.filter { it.invitation.detected }
  }

  private fun fetchMessageSummary(token: String, messageId: String): GmailMessageSummary? {
    return runCatching {
      val req = Request.Builder()
        .url("https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}?format=full")
        .header("Authorization", "Bearer $token")
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val json = JSONObject(resp.body?.string().orEmpty())
        val detail = parseMessageDetailJson(json)
        GmailMessageSummary(
          id = detail.id,
          threadId = detail.threadId,
          subject = detail.subject,
          from = detail.from,
          date = detail.date,
          snippet = detail.snippet,
          isUnread = detail.isUnread,
          hasAttachments = detail.attachments.isNotEmpty(),
          invitation = detail.invitation,
        )
      }
    }.getOrNull()
  }

  suspend fun getMessageDetail(context: Context, messageId: String): Result<GmailMessageDetail> =
    withContext(Dispatchers.IO) {
      runCatching {
        val url = "https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}?format=full"
        val (code, raw, _) = executeWithAuthRetry(context) { tok ->
          Request.Builder().url(url).header("Authorization", "Bearer $tok").build()
        }
        if (code !in 200..299) {
          error("মেইল পড়া যায়নি (HTTP $code: ${extractGoogleApiError(raw, code)})")
        }
        parseMessageDetailJson(JSONObject(raw))
      }
    }

  internal fun parseMessageDetailJson(json: JSONObject): GmailMessageDetail {
    val id = json.optString("id")
    val threadId = json.optString("threadId")
    val snippet = decodeHtmlEntities(json.optString("snippet"))
    val labelsArr = json.optJSONArray("labelIds") ?: JSONArray()
    val labels = (0 until labelsArr.length()).mapNotNull { labelsArr.optString(it) }
    val isUnread = "UNREAD" in labels

    val payload = json.optJSONObject("payload") ?: JSONObject()
    val headersArr = payload.optJSONArray("headers") ?: JSONArray()
    val headers = mutableMapOf<String, String>()
    for (i in 0 until headersArr.length()) {
      val h = headersArr.optJSONObject(i) ?: continue
      val k = h.optString("name").lowercase(Locale.US)
      if (k.isNotBlank()) headers[k] = h.optString("value")
    }

    val plainBuf = StringBuilder()
    val htmlBuf = StringBuilder()
    val attachments = mutableListOf<GmailAttachmentMeta>()
    extractMimeParts(payload, plainBuf, htmlBuf, attachments)

    val rawHtml = htmlBuf.toString()
    val cleanPlain = plainBuf.toString().trim().ifBlank { stripHtmlToText(rawHtml) }.ifBlank { snippet }
    val subject = headers["subject"].orEmpty().ifBlank { "(শিরোনামহীন ইমেইল)" }
    val from = headers["from"].orEmpty()
    val to = headers["to"].orEmpty()
    val date = headers["date"].orEmpty()
    val messageIdHeader = headers["message-id"].orEmpty()
    val invitation = detectYoutubeInvitation(subject, from, cleanPlain, rawHtml)

    return GmailMessageDetail(
      id = id,
      threadId = threadId,
      subject = subject,
      from = from,
      to = to,
      date = date,
      messageIdHeader = messageIdHeader,
      snippet = snippet,
      bodyText = cleanPlain,
      isUnread = isUnread,
      attachments = attachments,
      invitation = invitation,
    )
  }

  private fun extractMimeParts(
    part: JSONObject,
    plainOut: StringBuilder,
    htmlOut: StringBuilder,
    attachmentsOut: MutableList<GmailAttachmentMeta>,
  ) {
    val mime = part.optString("mimeType").lowercase(Locale.US)
    val filename = part.optString("filename").trim()
    val body = part.optJSONObject("body")
    val attId = body?.optString("attachmentId").orEmpty()
    val sizeBytes = body?.optLong("size", 0L) ?: 0L
    val data = body?.optString("data").orEmpty()

    if (filename.isNotBlank() && attId.isNotBlank()) {
      attachmentsOut.add(
        GmailAttachmentMeta(
          attachmentId = attId,
          fileName = filename,
          mimeType = mime.ifBlank { "application/octet-stream" },
          sizeBytes = sizeBytes,
        )
      )
    } else if (data.isNotBlank()) {
      val decoded = decodeBase64UrlToString(data)
      when {
        mime.startsWith("text/plain") -> plainOut.appendLine(decoded)
        mime.startsWith("text/html") -> htmlOut.appendLine(decoded)
      }
    }

    val nested = part.optJSONArray("parts") ?: return
    for (i in 0 until nested.length()) {
      nested.optJSONObject(i)?.let { child ->
        extractMimeParts(child, plainOut, htmlOut, attachmentsOut)
      }
    }
  }

  fun decodeBase64UrlToBytes(encoded: String): ByteArray {
    if (encoded.isBlank()) return ByteArray(0)
    val normalized = encoded.replace('-', '+').replace('_', '/')
    val pad = (4 - (normalized.length % 4)) % 4
    val padded = normalized + "=".repeat(pad)
    return runCatching { Base64.decode(padded, Base64.DEFAULT) }
      .getOrElse { ByteArray(0) }
  }

  fun decodeBase64UrlToString(encoded: String): String {
    val bytes = decodeBase64UrlToBytes(encoded)
    return if (bytes.isEmpty()) "" else String(bytes, StandardCharsets.UTF_8)
  }

  private fun encodeBytesToBase64Url(bytes: ByteArray): String =
    Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

  suspend fun downloadAttachment(
    context: Context,
    messageId: String,
    attachment: GmailAttachmentMeta,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val url =
        "https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}/attachments/${URLEncoder.encode(attachment.attachmentId, "UTF-8")}"
      val (code, raw, _) = executeWithAuthRetry(context) { tok ->
        Request.Builder().url(url).header("Authorization", "Bearer $tok").build()
      }
      if (code !in 200..299) error("Attachment ডাউনলোড ব্যর্থ ($code: ${extractGoogleApiError(raw, code)})")
      val data = JSONObject(raw).optString("data")
      val bytes = decodeBase64UrlToBytes(data)
      if (bytes.isEmpty()) error("ফাইল ডেটা খালি।")
      val dir = File(context.cacheDir, "lxr_gmail_attachments").apply { mkdirs() }
      val safeName = attachment.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "attachment.bin" }
      val out = File(dir, safeName)
      out.writeBytes(bytes)
      out
    }
  }

  suspend fun setReadState(context: Context, messageId: String, markAsRead: Boolean): YoutubeActionResult =
    modifyLabels(
      context = context,
      messageId = messageId,
      addLabels = if (markAsRead) emptyList() else listOf("UNREAD"),
      removeLabels = if (markAsRead) listOf("UNREAD") else emptyList(),
      actionLabel = if (markAsRead) "Mark Read" else "Mark Unread",
      successBn = if (markAsRead) "মেইল পড়া হয়েছে হিসেবে চিহ্নিত ✓" else "মেইল অপঠিত (Unread) করা হয়েছে ✓",
    )

  suspend fun archiveMessage(context: Context, messageId: String): YoutubeActionResult =
    modifyLabels(
      context = context,
      messageId = messageId,
      addLabels = emptyList(),
      removeLabels = listOf("INBOX"),
      actionLabel = "Archive Mail",
      successBn = "ইমেইল আর্কাইভ করা হয়েছে ✓",
    )

  private suspend fun modifyLabels(
    context: Context,
    messageId: String,
    addLabels: List<String>,
    removeLabels: List<String>,
    actionLabel: String,
    successBn: String,
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    val json = JSONObject().apply {
      if (addLabels.isNotEmpty()) put("addLabelIds", JSONArray(addLabels))
      if (removeLabels.isNotEmpty()) put("removeLabelIds", JSONArray(removeLabels))
    }
    val payloadStr = json.toString()
    val url = "https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}/modify"
    runCatching {
      val (code, raw, _) = executeWithAuthRetry(context) { tok ->
        Request.Builder()
          .url(url)
          .header("Authorization", "Bearer $tok")
          .post(payloadStr.toRequestBody("application/json; charset=UTF-8".toMediaType()))
          .build()
      }
      if (code in 200..299) YoutubeActionResult(true, actionLabel, messageId, successBn)
      else YoutubeActionResult(false, actionLabel, messageId, "অ্যাকশন ব্যর্থ ($code: ${extractGoogleApiError(raw, code)})")
    }.getOrElse { e ->
      YoutubeActionResult(false, actionLabel, messageId, "ত্রুটি: ${e.message}")
    }
  }

  suspend fun deleteMessage(context: Context, messageId: String): YoutubeActionResult =
    withContext(Dispatchers.IO) {
      val url = "https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}/trash"
      runCatching {
        val (code, raw, _) = executeWithAuthRetry(context) { tok ->
          Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $tok")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        }
        if (code in 200..299) YoutubeActionResult(true, "Delete Mail", messageId, "ইমেইল Trash-এ পাঠানো হয়েছে ✓")
        else YoutubeActionResult(false, "Delete Mail", messageId, "মুছতে ব্যর্থ ($code: ${extractGoogleApiError(raw, code)})")
      }.getOrElse { e ->
        YoutubeActionResult(false, "Delete Mail", messageId, "ত্রুটি: ${e.message}")
      }
    }

  suspend fun replyToMessage(
    context: Context,
    original: GmailMessageDetail,
    replyBody: String,
  ): YoutubeActionResult {
    val recipient = extractEmailAddress(original.from)
    if (recipient.isBlank() || replyBody.isBlank()) {
      return YoutubeActionResult(false, "Reply Mail", original.id, "প্রাপকের ঠিকানা বা উত্তর ফাঁকা।")
    }
    val subj = if (original.subject.startsWith("Re:", ignoreCase = true)) original.subject else "Re: ${original.subject}"
    val headers = buildString {
      appendLine("To: $recipient")
      appendLine("Subject: $subj")
      if (original.messageIdHeader.isNotBlank()) {
        appendLine("In-Reply-To: ${original.messageIdHeader}")
        appendLine("References: ${original.messageIdHeader}")
      }
      appendLine("Content-Type: text/plain; charset=UTF-8")
      appendLine()
      append(replyBody.trim())
    }
    return sendRawMimeEmail(context, headers, original.threadId, "Reply Mail", "রিপ্লাই পাঠানো হয়েছে ✓ ($recipient)")
  }

  suspend fun forwardMessage(
    context: Context,
    original: GmailMessageDetail,
    toEmail: String,
    note: String,
  ): YoutubeActionResult {
    val cleanTo = toEmail.trim()
    if (!cleanTo.contains("@")) {
      return YoutubeActionResult(false, "Forward Mail", original.id, "সঠিক ফরওয়ার্ড ইমেইল ঠিকানা দিন।")
    }
    val subj = if (original.subject.startsWith("Fwd:", ignoreCase = true)) original.subject else "Fwd: ${original.subject}"
    val headers = buildString {
      appendLine("To: $cleanTo")
      appendLine("Subject: $subj")
      appendLine("Content-Type: text/plain; charset=UTF-8")
      appendLine()
      if (note.isNotBlank()) {
        appendLine(note.trim())
        appendLine()
      }
      appendLine("---------- Forwarded message ----------")
      appendLine("From: ${original.from}")
      appendLine("Date: ${original.date}")
      appendLine("Subject: ${original.subject}")
      appendLine()
      append(original.bodyText)
    }
    return sendRawMimeEmail(context, headers, "", "Forward Mail", "ইমেইল ফরওয়ার্ড করা হয়েছে ✓ ($cleanTo)")
  }

  private suspend fun sendRawMimeEmail(
    context: Context,
    rawMime: String,
    threadId: String,
    actionLabel: String,
    successBn: String,
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    val encoded = encodeBytesToBase64Url(rawMime.toByteArray(StandardCharsets.UTF_8))
    val payload = JSONObject().put("raw", encoded).apply {
      if (threadId.isNotBlank()) put("threadId", threadId)
    }.toString()
    runCatching {
      val (code, raw, _) = executeWithAuthRetry(context) { tok ->
        Request.Builder()
          .url("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")
          .header("Authorization", "Bearer $tok")
          .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
          .build()
      }
      if (code in 200..299) {
        val sentId = JSONObject(raw).optString("id")
        YoutubeActionResult(true, actionLabel, sentId, successBn)
      } else {
        YoutubeActionResult(false, actionLabel, messageBn = "ইমেইল পাঠানো ব্যর্থ ($code: ${extractGoogleApiError(raw, code)})।")
      }
    }.getOrElse { e ->
      YoutubeActionResult(false, actionLabel, messageBn = "ত্রুটি: ${e.message}")
    }
  }

  // ==================== YouTube Studio Invitation Detection & Acceptance ====================

  fun detectYoutubeInvitation(
    subject: String,
    from: String,
    bodyText: String,
    htmlText: String = "",
  ): YoutubeInvitationDetails {
    val combined = "$subject\n$from\n$bodyText"
    val lower = combined.lowercase(Locale.US)
    val senderCue = from.contains("youtube.com", true) || from.contains("google.com", true)
    val contentCue = (lower.contains("studio.youtube.com") || lower.contains("youtube")) &&
      (lower.contains("invit") || lower.contains("permission") || lower.contains("manager") ||
        lower.contains("editor") || lower.contains("access") || lower.contains("ইনভাইট") || lower.contains("ম্যানেজার"))

    if (!contentCue && !(senderCue && lower.contains("channel"))) {
      return YoutubeInvitationDetails(detected = false)
    }

    val linkSource = "$htmlText\n$bodyText"
    val urlMatches = Regex("""https://[^\s"'<>]+""", RegexOption.IGNORE_CASE).findAll(linkSource)
      .map { decodeHtmlEntities(it.value.trimEnd('.', ',', ';', ')', '"', '\'')) }
      .toList()

    val expandedUrls = urlMatches.flatMap { rawUrl ->
      val decodedRedirect = if (rawUrl.contains("google.com/url?", ignoreCase = true)) {
        val qParam = Regex("""[?&](?:q|url)=([^&]+)""").find(rawUrl)?.groupValues?.getOrNull(1)
        if (!qParam.isNullOrBlank()) runCatching { URLDecoder.decode(qParam, "UTF-8") }.getOrNull() else null
      } else null
      listOfNotNull(decodedRedirect, rawUrl)
    }

    val preferredAcceptUrl = expandedUrls.firstOrNull { u ->
      u.contains("studio.youtube.com", true) && (u.contains("invite", true) || u.contains("permission", true) || u.contains("accept", true) || u.contains("channel", true))
    } ?: expandedUrls.firstOrNull { u ->
      u.contains("studio.youtube.com", true) || u.contains("youtube.com/channel", true) || (u.contains("google.com", true) && u.contains("invite", true))
    } ?: urlMatches.firstOrNull { u -> u.contains("youtube", true) }.orEmpty()

    val extractedChannelId = expandedUrls.firstNotNullOfOrNull { u ->
      Regex("""(?:channelId=|/channel/)(UC[A-Za-z0-9_-]{20,26})""").find(u)?.groupValues?.getOrNull(1)
    } ?: Regex("""\b(UC[A-Za-z0-9_-]{20,26})\b""").find(linkSource)?.groupValues?.getOrNull(1).orEmpty()

    val roleLabel = when {
      lower.contains("manager") || lower.contains("ম্যানেজার") -> "Manager"
      lower.contains("editor") -> "Editor"
      lower.contains("viewer") -> "Viewer"
      lower.contains("owner") -> "Owner"
      else -> "Channel Manager / Access"
    }

    val rawTitleCandidate =
      Regex("""access\s+(?:the\s+)?channel\s+[“"']?([^\n\r“"']{2,64})""", RegexOption.IGNORE_CASE)
        .find(combined)?.groupValues?.getOrNull(1)
        ?: Regex("""(?:channel|চ্যানেল)\s*[:“"']?\s*([^\n\r“"']{2,64})""", RegexOption.IGNORE_CASE)
          .find(combined)?.groupValues?.getOrNull(1)
        ?: ""
    val cleanChannelTitle = rawTitleCandidate
      .replace(Regex("""\s+(?:on\s+YouTube.*|as\s+(?:a|an)\s+(?:Manager|Editor|Viewer|Owner).*|হিসেবে.*)$""", RegexOption.IGNORE_CASE), "")
      .trim(' ', '.', ':', '"', '\'', '“', '”', ',')

    val inviter = from.ifBlank { "YouTube / Channel Owner" }

    return YoutubeInvitationDetails(
      detected = true,
      channelTitle = cleanChannelTitle.ifBlank { "YouTube Studio Channel" },
      channelId = extractedChannelId,
      inviterLabel = inviter,
      roleLabel = roleLabel,
      acceptUrl = preferredAcceptUrl,
      summaryBn = "YouTube Studio ইনভাইট (${cleanChannelTitle.ifBlank { "Channel" }} • $roleLabel) — Accept করার পর 'চ্যানেল খুঁজুন' চাপলে যাচাইকৃত চ্যানেল যুক্ত হবে।",
    )
  }

  fun openInvitationAcceptLink(context: Context, acceptUrl: String): Result<Unit> {
    val clean = acceptUrl.trim()
    if (!clean.startsWith("https://", ignoreCase = true)) {
      return Result.failure(IllegalArgumentException("বৈধ YouTube Invitation লিংক পাওয়া যায়নি।"))
    }
    return runCatching {
      context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  private fun extractEmailAddress(rawHeader: String): String {
    val bracketed = Regex("""<([^<>\s]+@[^<>\s]+)>""").find(rawHeader)?.groupValues?.getOrNull(1)
    if (!bracketed.isNullOrBlank()) return bracketed.trim()
    return Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""").find(rawHeader)?.value?.trim().orEmpty()
  }

  private fun stripHtmlToText(html: String): String {
    if (html.isBlank()) return ""
    val withoutScripts = html
      .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), " ")
      .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), " ")
      .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
      .replace(Regex("""</p>|</div>|</tr>|</li>""", RegexOption.IGNORE_CASE), "\n")
      .replace(Regex("""<[^>]+>"""), " ")
    return decodeHtmlEntities(withoutScripts)
      .replace(Regex("""[ \t]+\n"""), "\n")
      .replace(Regex("""\n{3,}"""), "\n\n")
      .trim()
  }

  private fun decodeHtmlEntities(text: String): String =
    text
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&nbsp;", " ")
}
