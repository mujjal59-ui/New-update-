package com.example.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.util.Base64
import com.example.data.LxrCloudAuthManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.File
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
  val inviterLabel: String = "",
  val roleLabel: String = "",
  val acceptUrl: String = "",
  val summaryBn: String = "",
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
    val verified = oauth.channelVerified && oauth.channelId.isNotBlank()

    val summaryBn = when {
      effectiveEmail.isBlank() ->
        "নির্ধারিত LxR Gmail ($DESIGNATED_GMAIL) এখনও ডিভাইসে যুক্ত হয়নি। অ্যাকাউন্ট তৈরি না থাকলে Google-এ তৈরি করে নিচের Google Connect দিয়ে যুক্ত করুন।"
      !matches ->
        "সতর্কতা: বর্তমানে যুক্ত অ্যাকাউন্ট '$effectiveEmail' — নির্ধারিত '$DESIGNATED_GMAIL' নয়। চাইলে এই অ্যাকাউন্ট ব্যবহার করতে পারেন অথবা '$DESIGNATED_GMAIL' দিয়ে Connect করুন।"
      gmailAuthorized && verified ->
        "প্রকৃত যাচাইকৃত: $DESIGNATED_GMAIL সংযুক্ত ও YouTube চ্যানেল (${oauth.channelTitle.ifBlank { oauth.channelId }}) সক্রিয় ✓"
      gmailAuthorized ->
        "$DESIGNATED_GMAIL ইনবক্স সংযুক্ত ✓ — এখনও কোনো YouTube চ্যানেল অনুমোদিত পাওয়া যায়নি; Boss ইনভাইট পাঠালে Inbox থেকে Accept করুন।"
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

  private fun resolveServerClientId(context: Context): String {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId != 0) {
      val v = runCatching { context.getString(resId) }.getOrNull().orEmpty().trim()
      if (v.isNotBlank()) return v
    }
    return ""
  }

  suspend fun requestUnifiedGoogleAuthorization(activity: Activity): GoogleAccessLaunchOutcome {
    return runCatching {
      val serverClientId = resolveServerClientId(activity)
      val builder = AuthorizationRequest.builder()
        .setRequestedScopes(COMBINED_GOOGLE_SCOPES.map { Scope(it) })
      if (serverClientId.isNotBlank()) {
        builder.requestOfflineAccess(serverClientId)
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
    val granted = authResult.grantedScopes.ifEmpty { COMBINED_GOOGLE_SCOPES }
    val userEmail = fetchGoogleAccountEmail(accessToken)
      .ifBlank { LxrCloudAuthManager.currentAuthSnapshot(context).email }

    OAuthTokenStore.saveTokens(
      context = context,
      accessToken = accessToken,
      refreshToken = "",
      expiresInSec = 3500L,
      scopes = granted,
      accountEmail = userEmail,
      channelVerified = false,
    )

    val channels = LxrYoutubeChannelEngine.discoverAuthorizedChannels(context)
    val channelVerified = channels.isNotEmpty()
    OAuthTokenStore.setChannelVerified(context, channelVerified)

    val msg = if (channelVerified) {
      "${userEmail.ifBlank { "Google Account" }} যুক্ত ও ${channels.size}টি YouTube চ্যানেল যাচাই সম্পন্ন ✓"
    } else {
      "${userEmail.ifBlank { "Google Account" }} ইনবক্স যুক্ত হয়েছে ✓ — এখনও কোনো অনুমোদিত YouTube চ্যানেল পাওয়া যায়নি।"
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

  // ==================== Real Gmail REST API v1 ====================

  suspend fun listInboxMessages(
    context: Context,
    query: String = "",
    maxResults: Int = 20,
  ): GmailInboxLoadResult = withContext(Dispatchers.IO) {
    val token = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context)
    val email = OAuthTokenStore.getAccountEmail(context)
    if (token.isNullOrBlank()) {
      return@withContext GmailInboxLoadResult(
        succeeded = false,
        accountEmail = email,
        messages = emptyList(),
        statusMessageBn = "ইনবক্স দেখতে আগে Google Connect দিয়ে $DESIGNATED_GMAIL অনুমতি দিন।",
      )
    }

    runCatching {
      val encodedQ = if (query.isNotBlank()) "&q=${URLEncoder.encode(query.trim(), "UTF-8")}" else ""
      val listUrl =
        "https://gmail.googleapis.com/gmail/v1/users/me/messages?labelIds=INBOX&maxResults=${maxResults.coerceIn(1, 35)}$encodedQ"
      val listReq = Request.Builder().url(listUrl).header("Authorization", "Bearer $token").build()
      val ids = httpClient.newCall(listReq).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          val reason = if (resp.code == 401 || resp.code == 403) {
            "Gmail অনুমতি মেয়াদোত্তীর্ণ বা অপ্রতুল (${resp.code}) — পুনরায় Google Connect দিন।"
          } else {
            "Gmail ইনবক্স লোড ব্যর্থ (${resp.code})।"
          }
          return@withContext GmailInboxLoadResult(false, email, emptyList(), reason)
        }
        val arr = JSONObject(raw).optJSONArray("messages") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() } }
      }

      if (ids.isEmpty()) {
        return@withContext GmailInboxLoadResult(
          succeeded = true,
          accountEmail = email,
          messages = emptyList(),
          statusMessageBn = if (query.isBlank()) "ইনবক্স ফাঁকা — কোনো মেসেজ পাওয়া যায়নি।" else "'$query' দিয়ে কোনো মেইল পাওয়া যায়নি।",
        )
      }

      val summaries = ids.map { msgId ->
        async { fetchMessageSummary(token, msgId) }
      }.awaitAll().filterNotNull()

      GmailInboxLoadResult(
        succeeded = true,
        accountEmail = email,
        messages = summaries,
        statusMessageBn = "${summaries.size}টি প্রকৃত ইমেইল লোড হয়েছে ✓",
      )
    }.getOrElse { err ->
      GmailInboxLoadResult(false, email, emptyList(), "ইনবক্স নেটওয়ার্ক ত্রুটি: ${err.message}")
    }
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
      val token = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context)
        ?: return@withContext Result.failure(IllegalStateException("Google অনুমতি নেই।"))
      runCatching {
        val req = Request.Builder()
          .url("https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}?format=full")
          .header("Authorization", "Bearer $token")
          .build()
        httpClient.newCall(req).execute().use { resp ->
          val raw = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            error("মেইল পড়া যায়নি (HTTP ${resp.code})")
          }
          parseMessageDetailJson(JSONObject(raw))
        }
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
    val token = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context)
      ?: return@withContext Result.failure(IllegalStateException("Google অনুমতি নেই।"))
    runCatching {
      val url =
        "https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}/attachments/${URLEncoder.encode(attachment.attachmentId, "UTF-8")}"
      val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) error("Attachment ডাউনলোড ব্যর্থ (${resp.code})")
        val data = JSONObject(resp.body?.string().orEmpty()).optString("data")
        val bytes = decodeBase64UrlToBytes(data)
        if (bytes.isEmpty()) error("ফাইল ডেটা খালি।")
        val dir = File(context.cacheDir, "lxr_gmail_attachments").apply { mkdirs() }
        val safeName = attachment.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "attachment.bin" }
        val out = File(dir, safeName)
        out.writeBytes(bytes)
        out
      }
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
    val token = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context)
      ?: return@withContext YoutubeActionResult(false, actionLabel, messageId, "আগে Google Connect দিন।")
    val json = JSONObject().apply {
      if (addLabels.isNotEmpty()) put("addLabelIds", JSONArray(addLabels))
      if (removeLabels.isNotEmpty()) put("removeLabelIds", JSONArray(removeLabels))
    }
    runCatching {
      val req = Request.Builder()
        .url("https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}/modify")
        .header("Authorization", "Bearer $token")
        .post(json.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) YoutubeActionResult(true, actionLabel, messageId, successBn)
        else YoutubeActionResult(false, actionLabel, messageId, "অ্যাকশন ব্যর্থ (${resp.code})")
      }
    }.getOrElse { e ->
      YoutubeActionResult(false, actionLabel, messageId, "ত্রুটি: ${e.message}")
    }
  }

  suspend fun deleteMessage(context: Context, messageId: String): YoutubeActionResult =
    withContext(Dispatchers.IO) {
      val token = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context)
        ?: return@withContext YoutubeActionResult(false, "Delete Mail", messageId, "আগে Google Connect দিন।")
      runCatching {
        val req = Request.Builder()
          .url("https://gmail.googleapis.com/gmail/v1/users/me/messages/${URLEncoder.encode(messageId, "UTF-8")}/trash")
          .header("Authorization", "Bearer $token")
          .post("{}".toRequestBody("application/json".toMediaType()))
          .build()
        httpClient.newCall(req).execute().use { resp ->
          if (resp.isSuccessful) YoutubeActionResult(true, "Delete Mail", messageId, "ইমেইল Trash-এ পাঠানো হয়েছে ✓")
          else YoutubeActionResult(false, "Delete Mail", messageId, "মুছতে ব্যর্থ (${resp.code})")
        }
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
    val token = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(context)
      ?: return@withContext YoutubeActionResult(false, actionLabel, messageBn = "আগে Google Connect দিন।")
    val encoded = encodeBytesToBase64Url(rawMime.toByteArray(StandardCharsets.UTF_8))
    val payload = JSONObject().put("raw", encoded).apply {
      if (threadId.isNotBlank()) put("threadId", threadId)
    }
    runCatching {
      val req = Request.Builder()
        .url("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")
        .header("Authorization", "Bearer $token")
        .post(payload.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) {
          val sentId = JSONObject(resp.body?.string().orEmpty()).optString("id")
          YoutubeActionResult(true, actionLabel, sentId, successBn)
        } else {
          YoutubeActionResult(false, actionLabel, messageBn = "ইমেইল পাঠানো ব্যর্থ (${resp.code})।")
        }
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

    val preferredAcceptUrl = urlMatches.firstOrNull { u ->
      u.contains("studio.youtube.com", true) && (u.contains("invite", true) || u.contains("permission", true) || u.contains("accept", true) || u.contains("channel", true))
    } ?: urlMatches.firstOrNull { u ->
      u.contains("studio.youtube.com", true) || u.contains("youtube.com/channel", true) || (u.contains("google.com", true) && u.contains("invite", true))
    }.orEmpty()

    val roleLabel = when {
      lower.contains("manager") || lower.contains("ম্যানেজার") -> "Manager"
      lower.contains("editor") -> "Editor"
      lower.contains("viewer") -> "Viewer"
      lower.contains("owner") -> "Owner"
      else -> "Channel Manager / Access"
    }

    val chMatch = Regex("""(?:channel|চ্যানেল)\s*[:“"']?\s*([A-Za-z0-9\u0980-\u09FF ._-]{2,48})""", RegexOption.IGNORE_CASE)
      .find(combined)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    val inviter = from.ifBlank { "YouTube / Channel Owner" }

    return YoutubeInvitationDetails(
      detected = true,
      channelTitle = chMatch.ifBlank { "YouTube Studio Channel" },
      inviterLabel = inviter,
      roleLabel = roleLabel,
      acceptUrl = preferredAcceptUrl,
      summaryBn = "YouTube Studio ইনভাইট পাওয়া গেছে ($roleLabel) — Accept করার পর 'চ্যানেল খুঁজুন' চাপলে যাচাইকৃত চ্যানেল যুক্ত হবে।",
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
