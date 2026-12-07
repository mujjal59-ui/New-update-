package com.example.service

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.PersistableBundle
import com.example.data.Store
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

enum class ChannelAccessMode(val labelBn: String, val badgeEn: String) {
  PUBLIC_URL_ANALYSIS("Public URL বিশ্লেষণ (Read-Only)", "PUBLIC ANALYSIS"),
  OWNER_OAUTH_AUTHORIZED("Owner-Authorized OAuth (Channel Manage)", "OWNER OAUTH"),
}

enum class MonitorRunState(val labelBn: String) {
  STOPPED("বন্ধ (Stopped)"),
  RUNNING("সক্রিয় (Running)"),
  PAUSED("বিরতিতে (Paused)"),
}

data class PublicChannelVideoSummary(
  val videoId: String,
  val title: String,
  val publishedIso: String,
  val url: String,
  val thumbnailUrl: String,
  val viewCountLabel: String = "Unavailable publicly",
)

data class PublicChannelAnalysisResult(
  val inputUrl: String,
  val resolvedChannelId: String,
  val handleOrSlug: String,
  val channelTitle: String,
  val descriptionSnippet: String,
  val subscriberCountLabel: String,
  val totalViewsLabel: String,
  val videoCountLabel: String,
  val uploadCadenceLabel: String,
  val recentVideos: List<PublicChannelVideoSummary>,
  val mode: ChannelAccessMode = ChannelAccessMode.PUBLIC_URL_ANALYSIS,
  val checkedAtDhaka: String,
  val statusMessageBn: String,
  val succeeded: Boolean,
)

data class OwnerAnalyticsReport(
  val channelId: String,
  val channelTitle: String,
  val periodLabel: String,
  val views: String,
  val watchTimeMinutes: String,
  val subscribersGained: String,
  val estimatedRevenue: String,
  val avgViewDurationSec: String,
  val statusBn: String,
  val succeeded: Boolean,
)

data class NextVideoPlanDraft(
  val channelTitle: String,
  val suggestedTopicBn: String,
  val suggestedTitleBn: String,
  val outlinePointsBn: List<String>,
  val seoKeywords: List<String>,
  val thumbnailHookBn: String,
  val targetUploadWindowBn: String,
  val isDraftOnly: Boolean = true,
)

data class OAuthConnectionStatus(
  val connected: Boolean,
  val accessMode: ChannelAccessMode,
  val channelId: String,
  val channelTitle: String,
  val grantedScopes: List<String>,
  val expiresAtMs: Long,
  val hasRefreshToken: Boolean,
  val clientIdConfigured: Boolean,
)

data class ChannelMonitorConfig(
  val enabled: Boolean = false,
  val runState: MonitorRunState = MonitorRunState.STOPPED,
  val intervalMinutes: Int = 60,
  val wifiOnly: Boolean = true,
  val batteryGuard: Boolean = true,
  val lastCheckAtDhaka: String = "এখনও চালানো হয়নি",
  val lastCheckSummaryBn: String = "প্রস্তুত",
)

data class YoutubeActionResult(
  val succeeded: Boolean,
  val actionLabel: String,
  val resourceId: String = "",
  val messageBn: String,
)

/**
 * Stores OAuth 2.0 PKCE tokens & active channel metadata locally per device.
 */
object OAuthTokenStore {
  private const val PREF_NAME = "lxr_yt_oauth_tokens"
  private const val KEY_ACCESS = "access_token"
  private const val KEY_REFRESH = "refresh_token"
  private const val KEY_EXPIRES_AT = "expires_at_ms"
  private const val KEY_SCOPES = "granted_scopes"
  private const val KEY_CHANNEL_ID = "channel_id"
  private const val KEY_CHANNEL_TITLE = "channel_title"
  private const val KEY_PKCE_VERIFIER = "pkce_verifier"
  private const val KEY_STATE = "oauth_state"

  private fun prefs(context: Context): SharedPreferences =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

  fun savePkceSession(context: Context, verifier: String, state: String) {
    prefs(context).edit()
      .putString(KEY_PKCE_VERIFIER, verifier)
      .putString(KEY_STATE, state)
      .apply()
  }

  fun readPkceVerifier(context: Context): String = prefs(context).getString(KEY_PKCE_VERIFIER, "").orEmpty()

  fun readOAuthState(context: Context): String = prefs(context).getString(KEY_STATE, "").orEmpty()

  fun saveTokens(
    context: Context,
    accessToken: String,
    refreshToken: String,
    expiresInSec: Long,
    scopes: List<String>,
    channelId: String = "",
    channelTitle: String = "",
  ) {
    val existingRefresh = prefs(context).getString(KEY_REFRESH, "").orEmpty()
    prefs(context).edit()
      .putString(KEY_ACCESS, accessToken)
      .putString(KEY_REFRESH, refreshToken.ifBlank { existingRefresh })
      .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + (expiresInSec.coerceAtLeast(60L) * 1000L))
      .putString(KEY_SCOPES, scopes.joinToString(" "))
      .apply {
        if (channelId.isNotBlank()) putString(KEY_CHANNEL_ID, channelId)
        if (channelTitle.isNotBlank()) putString(KEY_CHANNEL_TITLE, channelTitle)
      }
      .apply()
  }

  fun getValidAccessToken(context: Context): String? {
    val p = prefs(context)
    val tok = p.getString(KEY_ACCESS, "").orEmpty()
    val exp = p.getLong(KEY_EXPIRES_AT, 0L)
    return if (tok.isNotBlank() && System.currentTimeMillis() + 30_000L < exp) tok else null
  }

  fun getRefreshToken(context: Context): String = prefs(context).getString(KEY_REFRESH, "").orEmpty()

  fun getStatus(context: Context): OAuthConnectionStatus {
    val p = prefs(context)
    val access = p.getString(KEY_ACCESS, "").orEmpty()
    val refresh = p.getString(KEY_REFRESH, "").orEmpty()
    val exp = p.getLong(KEY_EXPIRES_AT, 0L)
    val scopes = p.getString(KEY_SCOPES, "").orEmpty().split(' ').filter { it.isNotBlank() }
    val chId = p.getString(KEY_CHANNEL_ID, "").orEmpty()
    val chTitle = p.getString(KEY_CHANNEL_TITLE, "").orEmpty()
    val clientId = Store.googleOAuthClientId(context).isNotBlank()
    val active = access.isNotBlank() && (System.currentTimeMillis() < exp || refresh.isNotBlank())
    return OAuthConnectionStatus(
      connected = active,
      accessMode = if (active) ChannelAccessMode.OWNER_OAUTH_AUTHORIZED else ChannelAccessMode.PUBLIC_URL_ANALYSIS,
      channelId = chId,
      channelTitle = chTitle,
      grantedScopes = scopes,
      expiresAtMs = exp,
      hasRefreshToken = refresh.isNotBlank(),
      clientIdConfigured = clientId,
    )
  }

  fun clear(context: Context) {
    prefs(context).edit().clear().apply()
  }
}

/**
 * Real YouTube Channel Analyzer (Public URL + RSS + Data API v3),
 * Google OAuth 2.0 PKCE Manager, Draft Planner, Resumable Upload & Management,
 * and JobScheduler Channel Monitor for LxR YouTube Channel Studio.
 */
object LxrYoutubeChannelEngine {

  const val OAUTH_REDIRECT_URI = "com.aistudio.riyaai.krmxvp:/oauth2redirect"
  const val CHANNEL_MONITOR_JOB_ID = 88920
  private const val MON_PREF = "lxr_yt_channel_monitor_prefs"

  val LEAST_PRIVILEGE_SCOPES = listOf(
    "https://www.googleapis.com/auth/youtube.readonly",
    "https://www.googleapis.com/auth/youtube.upload",
    "https://www.googleapis.com/auth/youtube",
    "https://www.googleapis.com/auth/yt-analytics.readonly",
  )

  private val httpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(8, TimeUnit.SECONDS)
      .readTimeout(16, TimeUnit.SECONDS)
      .writeTimeout(25, TimeUnit.SECONDS)
      .build()
  }

  data class ParsedChannelRef(
    val canonicalInput: String,
    val channelId: String = "",
    val handle: String = "",
    val customSlug: String = "",
    val legacyUser: String = "",
    val videoId: String = "",
  )

  fun parseYoutubeChannelUrl(rawInput: String): ParsedChannelRef {
    val trimmed = rawInput.trim()
    if (trimmed.isBlank()) return ParsedChannelRef("")
    if (trimmed.startsWith("@") && !trimmed.contains("/")) {
      return ParsedChannelRef(
        canonicalInput = "https://www.youtube.com/$trimmed",
        handle = trimmed.removePrefix("@"),
      )
    }
    if (trimmed.startsWith("UC") && trimmed.length in 20..28 && !trimmed.contains("/")) {
      return ParsedChannelRef(
        canonicalInput = "https://www.youtube.com/channel/$trimmed",
        channelId = trimmed,
      )
    }
    val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
    val uri = runCatching { Uri.parse(normalized) }.getOrNull() ?: return ParsedChannelRef(normalized)
    val segs = uri.pathSegments.orEmpty()
    val host = uri.host.orEmpty().lowercase(Locale.US)
    if (host.contains("youtu.be") && segs.isNotEmpty()) {
      return ParsedChannelRef(normalized, videoId = segs.first())
    }
    val watchV = uri.getQueryParameter("v").orEmpty()
    if (watchV.isNotBlank()) return ParsedChannelRef(normalized, videoId = watchV)

    val first = segs.firstOrNull().orEmpty()
    return when {
      first.startsWith("@") -> ParsedChannelRef(normalized, handle = first.removePrefix("@"))
      first == "channel" && segs.size >= 2 -> ParsedChannelRef(normalized, channelId = segs[1])
      first == "c" && segs.size >= 2 -> ParsedChannelRef(normalized, customSlug = segs[1])
      first == "user" && segs.size >= 2 -> ParsedChannelRef(normalized, legacyUser = segs[1])
      first == "shorts" && segs.size >= 2 -> ParsedChannelRef(normalized, videoId = segs[1])
      segs.size == 1 && first.isNotBlank() -> ParsedChannelRef(normalized, handle = first.removePrefix("@"))
      else -> ParsedChannelRef(normalized)
    }
  }

  private fun nowDhakaStamp(): String =
    SimpleDateFormat("yyyy-MM-dd hh:mm a 'BST'", Locale.US)
      .apply { timeZone = TimeZone.getTimeZone("Asia/Dhaka") }
      .format(Date())

  suspend fun analyzePublicChannel(
    context: Context,
    urlOrHandle: String,
  ): PublicChannelAnalysisResult = withContext(Dispatchers.IO) {
    val parsed = parseYoutubeChannelUrl(urlOrHandle)
    val stamp = nowDhakaStamp()
    if (parsed.canonicalInput.isBlank()) {
      return@withContext PublicChannelAnalysisResult(
        inputUrl = urlOrHandle,
        resolvedChannelId = "",
        handleOrSlug = "",
        channelTitle = "",
        descriptionSnippet = "",
        subscriberCountLabel = "Unavailable publicly",
        totalViewsLabel = "Unavailable publicly",
        videoCountLabel = "Unavailable publicly",
        uploadCadenceLabel = "Unavailable publicly",
        recentVideos = emptyList(),
        checkedAtDhaka = stamp,
        statusMessageBn = "অনুগ্রহ করে বৈধ YouTube Channel URL বা @handle দিন।",
        succeeded = false,
      )
    }

    var resolvedId = parsed.channelId
    var channelTitle = ""
    var description = ""
    var subCountLabel = "Unavailable publicly"
    var viewCountLabel = "Unavailable publicly"
    var vidCountLabel = "Unavailable publicly"

    // 1. Try YouTube Data API v3 if API Key or OAuth token is configured
    val ytKey = Store.youtubeDataApiKey(context).trim()
    val oauthTok = OAuthTokenStore.getValidAccessToken(context).orEmpty()
    if (ytKey.isNotBlank() || oauthTok.isNotBlank()) {
      val apiParam = when {
        resolvedId.isNotBlank() -> "id=${URLEncoder.encode(resolvedId, "UTF-8")}"
        parsed.handle.isNotBlank() -> "forHandle=${URLEncoder.encode("@" + parsed.handle, "UTF-8")}"
        parsed.legacyUser.isNotBlank() -> "forUsername=${URLEncoder.encode(parsed.legacyUser, "UTF-8")}"
        else -> ""
      }
      if (apiParam.isNotBlank()) {
        val url = buildString {
          append("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&$apiParam")
          if (ytKey.isNotBlank() && oauthTok.isBlank()) append("&key=${URLEncoder.encode(ytKey, "UTF-8")}")
        }
        runCatching {
          val req = Request.Builder().url(url).apply {
            if (oauthTok.isNotBlank()) header("Authorization", "Bearer $oauthTok")
          }.build()
          httpClient.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) {
              val item = JSONObject(resp.body?.string().orEmpty())
                .optJSONArray("items")?.optJSONObject(0)
              if (item != null) {
                resolvedId = item.optString("id", resolvedId)
                val snip = item.optJSONObject("snippet")
                val stats = item.optJSONObject("statistics")
                channelTitle = snip?.optString("title", "").orEmpty()
                description = snip?.optString("description", "").orEmpty().take(240)
                if (stats != null) {
                  val hiddenSubs = stats.optBoolean("hiddenSubscriberCount", false)
                  subCountLabel = if (hiddenSubs) "Unavailable publicly (Hidden)" else stats.optString("subscriberCount", "Unavailable publicly")
                  viewCountLabel = stats.optString("viewCount", "Unavailable publicly")
                  vidCountLabel = stats.optString("videoCount", "Unavailable publicly")
                }
              }
            }
          }
        }
      }
    }

    // 2. Public Channel Page metadata scrape (for channelId, title, description without fabricating)
    if (resolvedId.isBlank() || channelTitle.isBlank()) {
      runCatching {
        val req = Request.Builder()
          .url(parsed.canonicalInput)
          .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
          .build()
        httpClient.newCall(req).execute().use { resp ->
          if (resp.isSuccessful) {
            val html = resp.body?.string().orEmpty()
            if (resolvedId.isBlank()) {
              resolvedId = Regex("""channelId["']?\s*[:=]\s*["'](UC[A-Za-z0-9_-]{18,28})["']""")
                .find(html)?.groupValues?.getOrNull(1)
                ?: Regex("""https://www\.youtube\.com/channel/(UC[A-Za-z0-9_-]{18,28})""")
                  .find(html)?.groupValues?.getOrNull(1).orEmpty()
            }
            if (channelTitle.isBlank()) {
              channelTitle = extractMetaContent(html, "og:title")
                .ifBlank { extractMetaContent(html, "twitter:title") }
            }
            if (description.isBlank()) {
              description = extractMetaContent(html, "og:description").take(240)
            }
          }
        }
      }
    }

    // 3. Public YouTube Atom RSS feed for recent uploads
    val recentVideos = if (resolvedId.startsWith("UC")) {
      fetchPublicChannelRss(resolvedId).also { vids ->
        if (channelTitle.isBlank() && vids.isNotEmpty()) {
          channelTitle = parsed.handle.ifBlank { resolvedId }
        }
      }
    } else emptyList()

    val cadence = estimateUploadCadence(recentVideos)
    val ok = channelTitle.isNotBlank() || resolvedId.isNotBlank() || recentVideos.isNotEmpty()
    PublicChannelAnalysisResult(
      inputUrl = parsed.canonicalInput,
      resolvedChannelId = resolvedId,
      handleOrSlug = parsed.handle.ifBlank { parsed.customSlug.ifBlank { parsed.legacyUser } },
      channelTitle = channelTitle.ifBlank { "অজানা চ্যানেল" },
      descriptionSnippet = description.ifBlank { "Unavailable publicly" },
      subscriberCountLabel = subCountLabel,
      totalViewsLabel = viewCountLabel,
      videoCountLabel = if (vidCountLabel != "Unavailable publicly") vidCountLabel else if (recentVideos.isNotEmpty()) "${recentVideos.size}+ সাম্প্রতিক (RSS)" else "Unavailable publicly",
      uploadCadenceLabel = cadence,
      recentVideos = recentVideos,
      mode = ChannelAccessMode.PUBLIC_URL_ANALYSIS,
      checkedAtDhaka = stamp,
      statusMessageBn = if (ok) {
        "Public URL বিশ্লেষণ সম্পন্ন — ${recentVideos.size}টি সাম্প্রতিক ভিডিও পাওয়া গেছে ✓"
      } else {
        "চ্যানেল তথ্য সংগ্রহ করা যায়নি — ইন্টারনেট বা সঠিক @handle/URL যাচাই করুন।"
      },
      succeeded = ok,
    )
  }

  private fun extractMetaContent(html: String, propertyName: String): String {
    val rx = Regex(
      """<meta[^>]+(?:property|name)=["']${Regex.escape(propertyName)}["'][^>]+content=["']([^"']+)["']""",
      RegexOption.IGNORE_CASE,
    )
    return rx.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
  }

  private fun fetchPublicChannelRss(channelId: String): List<PublicChannelVideoSummary> {
    return runCatching {
      val req = Request.Builder()
        .url("https://www.youtube.com/feeds/videos.xml?channel_id=${URLEncoder.encode(channelId, "UTF-8")}")
        .header("User-Agent", "LXR-YouTubeStudio/2.54")
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use emptyList()
        val xml = resp.body?.string().orEmpty()
        parseYoutubeAtomFeed(xml)
      }
    }.getOrDefault(emptyList())
  }

  fun parseYoutubeAtomFeed(xml: String): List<PublicChannelVideoSummary> {
    if (xml.isBlank()) return emptyList()
    val entries = Regex("<entry>([\\s\\S]*?)</entry>", RegexOption.IGNORE_CASE).findAll(xml)
    return entries.take(10).mapNotNull { m ->
      val block = m.groupValues[1]
      val vid = Regex("<yt:videoId>([^<]+)</yt:videoId>").find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
      val title = Regex("<title>([^<]+)</title>").find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
      val pub = Regex("<published>([^<]+)</published>").find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
      if (vid.isBlank() || title.isBlank()) null
      else PublicChannelVideoSummary(
        videoId = vid,
        title = title,
        publishedIso = pub,
        url = "https://www.youtube.com/watch?v=$vid",
        thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
      )
    }.toList()
  }

  private fun estimateUploadCadence(videos: List<PublicChannelVideoSummary>): String {
    if (videos.size < 2) return "Unavailable publicly"
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val times = videos.mapNotNull { v -> runCatching { fmt.parse(v.publishedIso.take(19))?.time }.getOrNull() }.sortedDescending()
    if (times.size < 2) return "${videos.size} সাম্প্রতিক ভিডিও পাওয়া গেছে"
    val spanDays = ((times.first() - times.last()).coerceAtLeast(86_400_000L)) / 86_400_000.0
    val avgDays = spanDays / (times.size - 1)
    return String.format(Locale.US, "প্রতি %.1f দিনে ~১টি ভিডিও (সাম্প্রতিক %dটি অনুযায়ী)", avgDays, times.size)
  }

  // ==================== Google OAuth 2.0 PKCE ====================

  fun generatePkceVerifier(): String {
    val bytes = ByteArray(48)
    SecureRandom().nextBytes(bytes)
    return android.util.Base64.encodeToString(
      bytes,
      android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
    )
  }

  fun computeS256CodeChallenge(verifier: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
    return android.util.Base64.encodeToString(
      digest,
      android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
    )
  }

  fun buildOAuthAuthorizationUrl(context: Context, customClientId: String = ""): Result<String> {
    val clientId = customClientId.trim().ifBlank { Store.googleOAuthClientId(context).trim() }
    if (clientId.isBlank()) {
      return Result.failure(IllegalStateException("Google OAuth Client ID সেট করা নেই — Settings > API Key বা Channel Settings-এ Client ID দিন।"))
    }
    val verifier = generatePkceVerifier()
    val challenge = computeS256CodeChallenge(verifier)
    val state = "lxr_${System.currentTimeMillis() % 100000L}"
    OAuthTokenStore.savePkceSession(context, verifier, state)

    val scopeStr = LEAST_PRIVILEGE_SCOPES.joinToString(" ")
    val authUrl = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
      .appendQueryParameter("client_id", clientId)
      .appendQueryParameter("redirect_uri", OAUTH_REDIRECT_URI)
      .appendQueryParameter("response_type", "code")
      .appendQueryParameter("scope", scopeStr)
      .appendQueryParameter("code_challenge", challenge)
      .appendQueryParameter("code_challenge_method", "S256")
      .appendQueryParameter("access_type", "offline")
      .appendQueryParameter("prompt", "consent")
      .appendQueryParameter("state", state)
      .build()
      .toString()
    return Result.success(authUrl)
  }

  suspend fun handleOAuthRedirectUri(context: Context, redirectUri: Uri): YoutubeActionResult =
    withContext(Dispatchers.IO) {
      val err = redirectUri.getQueryParameter("error")
      if (!err.isNullOrBlank()) {
        return@withContext YoutubeActionResult(false, "OAuth Authorize", messageBn = "Google OAuth বাতিল বা ব্যর্থ হয়েছে: $err")
      }
      val state = redirectUri.getQueryParameter("state").orEmpty()
      val expectedState = OAuthTokenStore.readOAuthState(context)
      if (expectedState.isNotBlank() && state != expectedState) {
        return@withContext YoutubeActionResult(false, "OAuth Verify", messageBn = "OAuth State যাচাই ব্যর্থ হয়েছে (সম্ভাব্য CSRF/সেশন মেয়াদোত্তীর্ণ)।")
      }
      val code = redirectUri.getQueryParameter("code").orEmpty()
      if (code.isBlank()) {
        return@withContext YoutubeActionResult(false, "OAuth Code", messageBn = "Authorization code পাওয়া যায়নি।")
      }
      exchangeAuthorizationCode(context, code)
    }

  private suspend fun exchangeAuthorizationCode(context: Context, code: String): YoutubeActionResult =
    withContext(Dispatchers.IO) {
      val clientId = Store.googleOAuthClientId(context).trim()
      val verifier = OAuthTokenStore.readPkceVerifier(context)
      if (clientId.isBlank() || verifier.isBlank()) {
        return@withContext YoutubeActionResult(false, "OAuth Token Exchange", messageBn = "OAuth Client ID বা PKCE verifier অনুপস্থিত।")
      }
      val form = FormBody.Builder()
        .add("code", code)
        .add("client_id", clientId)
        .add("redirect_uri", OAUTH_REDIRECT_URI)
        .add("grant_type", "authorization_code")
        .add("code_verifier", verifier)
        .build()
      runCatching {
        val req = Request.Builder().url("https://oauth2.googleapis.com/token").post(form).build()
        httpClient.newCall(req).execute().use { resp ->
          val bodyStr = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            return@use YoutubeActionResult(false, "OAuth Token", messageBn = "Token exchange ব্যর্থ (${resp.code}): ${bodyStr.take(120)}")
          }
          val json = JSONObject(bodyStr)
          val access = json.optString("access_token")
          val refresh = json.optString("refresh_token")
          val expSec = json.optLong("expires_in", 3600L)
          val scopes = json.optString("scope").split(' ').filter { it.isNotBlank() }.ifEmpty { LEAST_PRIVILEGE_SCOPES }
          OAuthTokenStore.saveTokens(context, access, refresh, expSec, scopes)
          val mine = fetchAuthorizedChannelIdentity(context, access)
          if (mine.first.isNotBlank()) {
            OAuthTokenStore.saveTokens(context, access, refresh, expSec, scopes, mine.first, mine.second)
          }
          YoutubeActionResult(true, "OAuth Connect", mine.first, "YouTube চ্যানেল সংযুক্ত হয়েছে ✓ (${mine.second.ifBlank { "Authorized" }})")
        }
      }.getOrElse { e ->
        YoutubeActionResult(false, "OAuth Token", messageBn = "নেটওয়ার্ক ত্রুটি: ${e.message}")
      }
    }

  private fun fetchAuthorizedChannelIdentity(context: Context, accessToken: String): Pair<String, String> {
    return runCatching {
      val req = Request.Builder()
        .url("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true")
        .header("Authorization", "Bearer $accessToken")
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use "" to ""
        val item = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items")?.optJSONObject(0) ?: return@use "" to ""
        val id = item.optString("id")
        val title = item.optJSONObject("snippet")?.optString("title").orEmpty()
        id to title
      }
    }.getOrDefault("" to "")
  }

  suspend fun refreshAccessTokenIfNeeded(context: Context): String? = withContext(Dispatchers.IO) {
    OAuthTokenStore.getValidAccessToken(context)?.let { return@withContext it }
    val refresh = OAuthTokenStore.getRefreshToken(context)
    val clientId = Store.googleOAuthClientId(context).trim()
    if (refresh.isBlank() || clientId.isBlank()) return@withContext null
    val form = FormBody.Builder()
      .add("client_id", clientId)
      .add("refresh_token", refresh)
      .add("grant_type", "refresh_token")
      .build()
    runCatching {
      val req = Request.Builder().url("https://oauth2.googleapis.com/token").post(form).build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val json = JSONObject(resp.body?.string().orEmpty())
        val access = json.optString("access_token").takeIf { it.isNotBlank() } ?: return@use null
        val exp = json.optLong("expires_in", 3600L)
        val scopes = json.optString("scope").split(' ').filter { it.isNotBlank() }
        OAuthTokenStore.saveTokens(context, access, refresh, exp, scopes)
        access
      }
    }.getOrNull()
  }

  suspend fun disconnectAndRevoke(context: Context): YoutubeActionResult = withContext(Dispatchers.IO) {
    val tok = OAuthTokenStore.getValidAccessToken(context) ?: OAuthTokenStore.getRefreshToken(context)
    if (tok.isNotBlank()) {
      runCatching {
        val body = FormBody.Builder().add("token", tok).build()
        httpClient.newCall(Request.Builder().url("https://oauth2.googleapis.com/revoke").post(body).build()).execute().close()
      }
    }
    OAuthTokenStore.clear(context)
    YoutubeActionResult(true, "OAuth Disconnect", messageBn = "YouTube OAuth সংযোগ বিচ্ছিন্ন ও টোকেন মুছে ফেলা হয়েছে ✓")
  }

  // ==================== Owner Analytics & Planning ====================

  suspend fun fetchOwnerChannelAnalytics(context: Context): OwnerAnalyticsReport = withContext(Dispatchers.IO) {
    val status = OAuthTokenStore.getStatus(context)
    val token = refreshAccessTokenIfNeeded(context)
    if (!status.connected || token.isNullOrBlank()) {
      return@withContext OwnerAnalyticsReport(
        channelId = status.channelId,
        channelTitle = status.channelTitle,
        periodLabel = "Last 28 Days",
        views = "Authorization Required",
        watchTimeMinutes = "Authorization Required",
        subscribersGained = "Authorization Required",
        estimatedRevenue = "Authorization Required",
        avgViewDurationSec = "Authorization Required",
        statusBn = "চ্যানেল অ্যানালিটিক্স দেখতে হলে আগে Owner Google OAuth কানেক্ট করুন।",
        succeeded = false,
      )
    }
    val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val endDate = df.format(Date())
    val startDate = df.format(Date(System.currentTimeMillis() - 28L * 86_400_000L))
    val url = "https://youtubeanalytics.googleapis.com/v2/reports?ids=channel==MINE&startDate=$startDate&endDate=$endDate&metrics=views,estimatedMinutesWatched,subscribersGained,averageViewDuration"
    runCatching {
      val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
      httpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          return@use OwnerAnalyticsReport(
            channelId = status.channelId,
            channelTitle = status.channelTitle,
            periodLabel = "$startDate .. $endDate",
            views = "Unavailable (${resp.code})",
            watchTimeMinutes = "Unavailable",
            subscribersGained = "Unavailable",
            estimatedRevenue = "Not Requested",
            avgViewDurationSec = "Unavailable",
            statusBn = "YouTube Analytics API উত্তর দেয়নি (${resp.code})।",
            succeeded = false,
          )
        }
        val rows = JSONObject(raw).optJSONArray("rows")?.optJSONArray(0)
        val views = rows?.optLong(0)?.toString() ?: "0"
        val watchMin = rows?.optLong(1)?.toString() ?: "0"
        val subs = rows?.optLong(2)?.toString() ?: "0"
        val avgSec = rows?.optInt(3)?.toString() ?: "0"
        OwnerAnalyticsReport(
          channelId = status.channelId,
          channelTitle = status.channelTitle,
          periodLabel = "Last 28 Days ($startDate..$endDate)",
          views = views,
          watchTimeMinutes = "$watchMin min",
          subscribersGained = "+$subs",
          estimatedRevenue = "Requires yt-analytics-monetary.readonly",
          avgViewDurationSec = "${avgSec}s",
          statusBn = "YouTube Analytics (MINE) লাইভ ডেটা আপডেট হয়েছে ✓",
          succeeded = true,
        )
      }
    }.getOrElse { e ->
      OwnerAnalyticsReport(
        channelId = status.channelId,
        channelTitle = status.channelTitle,
        periodLabel = "$startDate .. $endDate",
        views = "Error",
        watchTimeMinutes = "Error",
        subscribersGained = "Error",
        estimatedRevenue = "Error",
        avgViewDurationSec = "Error",
        statusBn = "Analytics ত্রুটি: ${e.message}",
        succeeded = false,
      )
    }
  }

  fun buildNextVideoContentPlanDraft(
    topicInput: String,
    channelTitle: String = "LxR YouTube Channel",
    recentVideos: List<PublicChannelVideoSummary> = emptyList(),
  ): NextVideoPlanDraft {
    val cleanTopic = topicInput.trim().ifBlank { "বাংলা ৩ডি কার্টুন ও টেক টিউটোরিয়াল" }
    val recentHint = recentVideos.firstOrNull()?.title?.take(30).orEmpty()
    val hook = if (cleanTopic.any { it in '\u0980'..'\u09FF' }) "নতুন চমক আজই দেখুন!" else "Watch Before Next Update!"
    return NextVideoPlanDraft(
      channelTitle = channelTitle.ifBlank { "LxR YouTube Channel" },
      suggestedTopicBn = cleanTopic,
      suggestedTitleBn = "$cleanTopic | সম্পূর্ণ বাংলা গাইড ২০২৬",
      outlinePointsBn = listOf(
        "১. হুক ও প্রশ্ন (০:০০–০:২০): দর্শকের মূল সমস্যা উপস্থাপন",
        "২. মূল গল্প / ডেমো (০:২০–২:৩০): ${if (recentHint.isNotBlank()) "আগের '$recentHint' পর্বের ধারাবাহিকতায়" else "বাস্তব উদাহরণ ও ৩ডি ভিজ্যুয়াল"}",
        "৩. গুরুত্বপূর্ণ টিপস ও সাবস্ক্রাইব কল-টু-অ্যাকশন (শেষ অংশ)",
      ),
      seoKeywords = listOf(cleanTopic, "$cleanTopic bangla", "bangla tutorial 2026", "lxr creator studio"),
      thumbnailHookBn = hook,
      targetUploadWindowBn = "সন্ধ্যা ৭:৩০ – রাত ৯:০০ (Asia/Dhaka • Draft Only)",
      isDraftOnly = true,
    )
  }

  // ==================== Confirmation-Gated Channel Management ====================

  suspend fun uploadVideoResumable(
    context: Context,
    mp4File: File,
    title: String,
    description: String,
    tags: List<String>,
    privacyStatus: String,
    confirmedByUser: Boolean,
    thumbnailFile: File? = null,
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    if (!confirmedByUser) {
      return@withContext YoutubeActionResult(false, "Upload Video", messageBn = "নিরাপত্তার জন্য ইউজারের চূড়ান্ত কনফার্মেশন ছাড়া ভিডিও আপলোড করা যাবে না।")
    }
    if (!mp4File.exists() || mp4File.length() < 1024L) {
      return@withContext YoutubeActionResult(false, "Upload Video", messageBn = "বৈধ MP4 ফাইল পাওয়া যায়নি।")
    }
    val token = refreshAccessTokenIfNeeded(context)
      ?: return@withContext YoutubeActionResult(false, "Upload Video", messageBn = "OAuth টোকেন নেই — আগে YouTube চ্যানেল Connect করুন।")

    val safePrivacy = privacyStatus.lowercase(Locale.US).takeIf { it in setOf("private", "unlisted", "public") } ?: "private"
    val metadata = JSONObject()
      .put("snippet", JSONObject()
        .put("title", title.trim().take(100))
        .put("description", description.trim().take(4800))
        .put("tags", JSONArray(tags.take(25)))
        .put("defaultLanguage", "bn")
      )
      .put("status", JSONObject().put("privacyStatus", safePrivacy))

    runCatching {
      val initReq = Request.Builder()
        .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
        .header("Authorization", "Bearer $token")
        .header("X-Upload-Content-Length", mp4File.length().toString())
        .header("X-Upload-Content-Type", "video/mp4")
        .post(metadata.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
        .build()

      val uploadUrl = httpClient.newCall(initReq).execute().use { resp ->
        if (!resp.isSuccessful) {
          return@withContext YoutubeActionResult(false, "Upload Init", messageBn = "YouTube Upload শুরু ব্যর্থ (${resp.code})।")
        }
        resp.header("Location").orEmpty()
      }
      if (uploadUrl.isBlank()) {
        return@withContext YoutubeActionResult(false, "Upload Init", messageBn = "Resumable Upload Location header পাওয়া যায়নি।")
      }

      val uploadReq = Request.Builder()
        .url(uploadUrl)
        .header("Authorization", "Bearer $token")
        .put(mp4File.asRequestBody("video/mp4".toMediaType()))
        .build()

      val videoId = httpClient.newCall(uploadReq).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          return@withContext YoutubeActionResult(false, "Upload Transfer", messageBn = "ভিডিও আপলোড ব্যর্থ (${resp.code}): ${raw.take(120)}")
        }
        JSONObject(raw).optString("id")
      }

      if (thumbnailFile != null && thumbnailFile.exists() && thumbnailFile.length() <= 2L * 1024L * 1024L && videoId.isNotBlank()) {
        setVideoThumbnail(context, videoId, thumbnailFile, confirmedByUser = true)
      }

      YoutubeActionResult(
        succeeded = videoId.isNotBlank(),
        actionLabel = "Resumable Upload",
        resourceId = videoId,
        messageBn = "ভিডিও YouTube-এ সফলভাবে আপলোড হয়েছে ✓ (ID: $videoId • Privacy: $safePrivacy)",
      )
    }.getOrElse { e ->
      YoutubeActionResult(false, "Upload Video", messageBn = "আপলোড ত্রুটি: ${e.message}")
    }
  }

  suspend fun setVideoThumbnail(
    context: Context,
    videoId: String,
    imageFile: File,
    confirmedByUser: Boolean,
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    if (!confirmedByUser) {
      return@withContext YoutubeActionResult(false, "Set Thumbnail", messageBn = "থাম্বনেইল সেট করার জন্য ইউজার কনফার্মেশন প্রয়োজন।")
    }
    if (!imageFile.exists() || imageFile.length() > 2L * 1024L * 1024L) {
      return@withContext YoutubeActionResult(false, "Set Thumbnail", messageBn = "থাম্বনেইল ফাইল অনুপস্থিত বা ২MB এর বেশি।")
    }
    val token = refreshAccessTokenIfNeeded(context)
      ?: return@withContext YoutubeActionResult(false, "Set Thumbnail", messageBn = "OAuth টোকেন নেই।")

    val mime = if (imageFile.name.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
    runCatching {
      val req = Request.Builder()
        .url("https://www.googleapis.com/upload/youtube/v3/thumbnails/set?videoId=${URLEncoder.encode(videoId, "UTF-8")}")
        .header("Authorization", "Bearer $token")
        .post(imageFile.asRequestBody(mime.toMediaType()))
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) {
          YoutubeActionResult(true, "Set Thumbnail", videoId, "YouTube ভিডিও ($videoId)-তে থাম্বনেইল সেট হয়েছে ✓")
        } else {
          YoutubeActionResult(false, "Set Thumbnail", videoId, "থাম্বনেইল সেট ব্যর্থ (${resp.code})।")
        }
      }
    }.getOrElse { e ->
      YoutubeActionResult(false, "Set Thumbnail", videoId, "ত্রুটি: ${e.message}")
    }
  }

  suspend fun replyToComment(
    context: Context,
    parentCommentId: String,
    replyText: String,
    confirmedByUser: Boolean,
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    if (!confirmedByUser) {
      return@withContext YoutubeActionResult(false, "Reply Comment", messageBn = "কমেন্ট রিপ্লাই পাঠাতে ইউজারের নিশ্চিতকরণ প্রয়োজন।")
    }
    val token = refreshAccessTokenIfNeeded(context)
      ?: return@withContext YoutubeActionResult(false, "Reply Comment", messageBn = "OAuth টোকেন নেই।")
    val bodyJson = JSONObject()
      .put("snippet", JSONObject()
        .put("parentId", parentCommentId.trim())
        .put("textOriginal", replyText.trim())
      )
    runCatching {
      val req = Request.Builder()
        .url("https://www.googleapis.com/youtube/v3/comments?part=snippet")
        .header("Authorization", "Bearer $token")
        .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) {
          YoutubeActionResult(true, "Reply Comment", parentCommentId, "কমেন্টের রিপ্লাই সফলভাবে পোস্ট হয়েছে ✓")
        } else {
          YoutubeActionResult(false, "Reply Comment", parentCommentId, "কমেন্ট রিপ্লাই ব্যর্থ (${resp.code})।")
        }
      }
    }.getOrElse { e ->
      YoutubeActionResult(false, "Reply Comment", parentCommentId, "ত্রুটি: ${e.message}")
    }
  }

  // ==================== JobScheduler Channel Monitor ====================

  fun loadMonitorConfig(context: Context): ChannelMonitorConfig {
    val p = context.getSharedPreferences(MON_PREF, Context.MODE_PRIVATE)
    val stateName = p.getString("run_state", MonitorRunState.STOPPED.name) ?: MonitorRunState.STOPPED.name
    return ChannelMonitorConfig(
      enabled = p.getBoolean("enabled", false),
      runState = runCatching { MonitorRunState.valueOf(stateName) }.getOrDefault(MonitorRunState.STOPPED),
      intervalMinutes = p.getInt("interval_min", 60).coerceIn(15, 720),
      wifiOnly = p.getBoolean("wifi_only", true),
      batteryGuard = p.getBoolean("battery_guard", true),
      lastCheckAtDhaka = p.getString("last_check_at", "এখনও চালানো হয়নি").orEmpty(),
      lastCheckSummaryBn = p.getString("last_check_summary", "প্রস্তুত").orEmpty(),
    )
  }

  fun configureChannelMonitor(context: Context, config: ChannelMonitorConfig): ChannelMonitorConfig {
    val normalized = if (!config.enabled) config.copy(runState = MonitorRunState.STOPPED) else config
    context.getSharedPreferences(MON_PREF, Context.MODE_PRIVATE).edit()
      .putBoolean("enabled", normalized.enabled)
      .putString("run_state", normalized.runState.name)
      .putInt("interval_min", normalized.intervalMinutes)
      .putBoolean("wifi_only", normalized.wifiOnly)
      .putBoolean("battery_guard", normalized.batteryGuard)
      .putString("last_check_at", normalized.lastCheckAtDhaka)
      .putString("last_check_summary", normalized.lastCheckSummaryBn)
      .apply()

    runCatching {
      val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return@runCatching
      if (normalized.runState == MonitorRunState.RUNNING && normalized.enabled) {
        val extras = PersistableBundle().apply { putString("taskId", "yt_channel_monitor") }
        val periodMs = normalized.intervalMinutes.coerceAtLeast(15) * 60_000L
        val builder = JobInfo.Builder(CHANNEL_MONITOR_JOB_ID, ComponentName(context, LxrBackgroundJobService::class.java))
          .setPeriodic(periodMs)
          .setRequiredNetworkType(if (normalized.wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
          .setRequiresBatteryNotLow(normalized.batteryGuard)
          .setExtras(extras)
        js.schedule(builder.build())
      } else {
        js.cancel(CHANNEL_MONITOR_JOB_ID)
      }
    }
    return normalized
  }

  suspend fun runScheduledMonitorTick(context: Context) {
    val cfg = loadMonitorConfig(context)
    if (!cfg.enabled || cfg.runState != MonitorRunState.RUNNING) return
    val status = OAuthTokenStore.getStatus(context)
    val summary = if (status.connected) {
      val analytics = fetchOwnerChannelAnalytics(context)
      "Monitor Tick: ${analytics.channelTitle.ifBlank { "Channel" }} • Views=${analytics.views} (${analytics.statusBn})"
    } else {
      "Monitor Tick: OAuth সংযুক্ত নয় — পাবলিক স্ট্যাটাস অপেক্ষমাণ।"
    }
    configureChannelMonitor(
      context,
      cfg.copy(lastCheckAtDhaka = nowDhakaStamp(), lastCheckSummaryBn = summary),
    )
  }
}
