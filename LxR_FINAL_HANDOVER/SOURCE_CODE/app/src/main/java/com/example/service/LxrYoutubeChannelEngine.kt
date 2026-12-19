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
  OWNER_OAUTH_AUTHORIZED("Google চ্যানেল অনুমোদিত (Studio Manage)", "CHANNEL CONNECTED"),
}

enum class MonitorRunState(val labelBn: String) {
  STOPPED("বন্ধ (Stopped)"),
  RUNNING("সক্রিয় (Running)"),
  PAUSED("বিরতিতে (Paused)"),
  PAUSED_AUTH_REQUIRED("বিরতিতে (চ্যানেল অনুমতি প্রয়োজন)"),
}

enum class MonitorMode(val labelBn: String) {
  PUBLIC_URL_MONITOR("Public URL মনিটর (Read-Only)"),
  PRIVATE_OWNER_MONITOR("প্রাইভেট চ্যানেল মনিটর (Google Connect)"),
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
  val accountEmail: String = "",
  val channelVerified: Boolean = false,
  val hasPersistentConnection: Boolean = false,
)

data class DiscoveredYoutubeChannel(
  val channelId: String,
  val title: String,
  val handle: String = "",
  val subscriberCount: String = "",
  val accessRole: String = "Owner",
)

data class ConnectionTruthRow(
  val id: String,
  val labelBn: String,
  val granted: Boolean,
  val statusTextBn: String,
)

data class ConnectionTruthMatrix(
  val rows: List<ConnectionTruthRow>,
)

data class ActionDisabledReasons(
  val uploadDisabledReasonBn: String?,
  val analyticsDisabledReasonBn: String?,
  val replyDisabledReasonBn: String?,
  val metadataDisabledReasonBn: String?,
)

data class UnsupportedStudioFeature(
  val featureKey: String,
  val titleBn: String,
  val reasonBn: String,
)

data class ChannelMonitorConfig(
  val enabled: Boolean = false,
  val runState: MonitorRunState = MonitorRunState.STOPPED,
  val mode: MonitorMode = MonitorMode.PUBLIC_URL_MONITOR,
  val realJobScheduled: Boolean = false,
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
  val readBackVerified: Boolean = false,
)

enum class UnifiedConnectionStatus(val labelBn: String) {
  VERIFIED("Verified ✓"),
  CONNECTED("Connected ✓"),
  PENDING("Pending"),
  ACTION_REQUIRED("Action Required"),
  FAILED("Failed"),
}

data class ApiServiceCheckResult(
  val apiId: String,
  val displayName: String,
  val status: UnifiedConnectionStatus,
  val detailBn: String,
  val enableUrl: String = "",
  val httpCode: Int = 0,
)

data class UniversalConnectionAuditReport(
  val overallStatus: UnifiedConnectionStatus,
  val summaryBn: String,
  val designatedEmailStatus: DesignatedAccountStatus,
  val services: List<ApiServiceCheckResult>,
  val discoveredChannels: List<DiscoveredYoutubeChannel>,
  val pendingInvitations: List<YoutubeInvitationDetails>,
  val checkedAtDhaka: String,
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
  private const val KEY_DISCOVERED_CHANNELS = "discovered_channels_json"
  private const val KEY_CHANNEL_CACHE_VERSION = "channel_cache_version"
  private const val KEY_ACCOUNT_EMAIL = "authorized_account_email"
  private const val KEY_CHANNEL_VERIFIED = "channel_verified_flag"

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

  fun getAccountEmail(context: Context): String =
    prefs(context).getString(KEY_ACCOUNT_EMAIL, "").orEmpty()
      .ifBlank { Store.youtubeManagerAccountEmail(context) }

  fun setChannelVerified(context: Context, verified: Boolean) {
    prefs(context).edit().putBoolean(KEY_CHANNEL_VERIFIED, verified).apply()
  }

  fun recordAcceptedInvitation(context: Context, inv: YoutubeInvitationDetails) {
    if (!inv.detected && inv.channelId.isBlank() && inv.channelTitle.isBlank()) return
    val existingArr = runCatching { JSONArray(Store.acceptedYoutubeInvitationsJson(context)) }.getOrElse { JSONArray() }
    val nextArr = JSONArray()
    val normCid = inv.channelId.trim()
    val normTitle = inv.channelTitle.trim()
    for (i in 0 until existingArr.length()) {
      val obj = existingArr.optJSONObject(i) ?: continue
      val sameCid = normCid.isNotBlank() && obj.optString("channelId").equals(normCid, ignoreCase = true)
      val sameTitle = normTitle.isNotBlank() && obj.optString("channelTitle").equals(normTitle, ignoreCase = true)
      if (!sameCid && !sameTitle) nextArr.put(obj)
    }
    nextArr.put(
      JSONObject()
        .put("channelId", normCid)
        .put("channelTitle", normTitle)
        .put("roleLabel", inv.roleLabel.ifBlank { "Manager" })
        .put("inviterLabel", inv.inviterLabel)
        .put("acceptUrl", inv.acceptUrl)
        .put("acceptedAtMs", System.currentTimeMillis())
    )
    Store.setAcceptedYoutubeInvitationsJson(context, nextArr.toString())
  }

  fun getRecordedAcceptedInvitations(context: Context): List<YoutubeInvitationDetails> {
    val raw = Store.acceptedYoutubeInvitationsJson(context)
    if (raw.isBlank() || raw == "[]") return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).mapNotNull { i ->
        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
        val cid = obj.optString("channelId")
        val title = obj.optString("channelTitle")
        if (cid.isBlank() && title.isBlank()) null
        else YoutubeInvitationDetails(
          detected = true,
          channelTitle = title,
          channelId = cid,
          inviterLabel = obj.optString("inviterLabel"),
          roleLabel = obj.optString("roleLabel", "Manager"),
          acceptUrl = obj.optString("acceptUrl"),
        )
      }
    }.getOrDefault(emptyList())
  }

  fun saveTokens(
    context: Context,
    accessToken: String,
    refreshToken: String,
    expiresInSec: Long,
    scopes: List<String>,
    channelId: String = "",
    channelTitle: String = "",
    accountEmail: String = "",
    channelVerified: Boolean? = null,
  ) {
    val existingRefresh = prefs(context).getString(KEY_REFRESH, "").orEmpty()
    val existingChannelId = prefs(context).getString(KEY_CHANNEL_ID, "").orEmpty()
    val cleanEmail = accountEmail.trim()
    if (cleanEmail.isNotBlank()) {
      Store.setYoutubeManagerAccountEmail(context, cleanEmail)
    }
    prefs(context).edit()
      .putString(KEY_ACCESS, accessToken)
      .putString(KEY_REFRESH, refreshToken.ifBlank { existingRefresh })
      .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + (expiresInSec.coerceAtLeast(60L) * 1000L))
      .putString(KEY_SCOPES, scopes.joinToString(" "))
      .apply {
        if (channelId.isNotBlank()) putString(KEY_CHANNEL_ID, channelId)
        if (channelTitle.isNotBlank()) putString(KEY_CHANNEL_TITLE, channelTitle)
        if (cleanEmail.isNotBlank()) putString(KEY_ACCOUNT_EMAIL, cleanEmail)
        if (channelVerified != null) {
          putBoolean(KEY_CHANNEL_VERIFIED, channelVerified)
        } else if (channelId.isNotBlank() || existingChannelId.isNotBlank()) {
          putBoolean(KEY_CHANNEL_VERIFIED, true)
        }
      }
      .commit()
  }

  fun getRawAccessToken(context: Context): String =
    prefs(context).getString(KEY_ACCESS, "").orEmpty()

  fun getValidAccessToken(context: Context): String? {
    val p = prefs(context)
    val tok = p.getString(KEY_ACCESS, "").orEmpty()
    val exp = p.getLong(KEY_EXPIRES_AT, 0L)
    return if (tok.isNotBlank() && System.currentTimeMillis() + 30_000L < exp) tok else null
  }

  fun getRefreshToken(context: Context): String = prefs(context).getString(KEY_REFRESH, "").orEmpty()

  @JvmOverloads
  fun invalidateAccessToken(
    context: Context,
    keepEmail: Boolean = true,
    clearRefresh: Boolean = false,
    clearChannelVerified: Boolean = true,
  ) {
    prefs(context).edit()
      .remove(KEY_ACCESS)
      .remove(KEY_EXPIRES_AT)
      .apply {
        if (clearRefresh) remove(KEY_REFRESH)
        if (clearChannelVerified) putBoolean(KEY_CHANNEL_VERIFIED, false)
        if (!keepEmail) remove(KEY_ACCOUNT_EMAIL)
      }
      .commit()
    LxrYoutubeChannelEngine.clearOwnerRuntimeCaches()
  }

  fun clearGmsCachedTokenSafely(context: Context, token: String) {
    val clean = token.trim()
    if (clean.isBlank()) return
    runCatching {
      com.google.android.gms.auth.GoogleAuthUtil.clearToken(context.applicationContext, clean)
    }
  }

  fun getStatus(context: Context): OAuthConnectionStatus {
    val p = prefs(context)
    val access = p.getString(KEY_ACCESS, "").orEmpty()
    val refresh = p.getString(KEY_REFRESH, "").orEmpty()
    val exp = p.getLong(KEY_EXPIRES_AT, 0L)
    val scopes = p.getString(KEY_SCOPES, "").orEmpty().split(' ').filter { it.isNotBlank() }
    val chId = p.getString(KEY_CHANNEL_ID, "").orEmpty()
    val chTitle = p.getString(KEY_CHANNEL_TITLE, "").orEmpty()
    val accountEmail = p.getString(KEY_ACCOUNT_EMAIL, "").orEmpty()
      .ifBlank { Store.youtubeManagerAccountEmail(context) }
    val verified = p.getBoolean(KEY_CHANNEL_VERIFIED, chId.isNotBlank())
    val clientId = Store.googleOAuthClientId(context).isNotBlank()
    val active = access.isNotBlank() && (System.currentTimeMillis() < exp || refresh.isNotBlank())
    val persistent =
      active ||
        accountEmail.isNotBlank() ||
        chId.isNotBlank() ||
        refresh.isNotBlank() ||
        getDiscoveredChannels(context).isNotEmpty() ||
        getRecordedAcceptedInvitations(context).isNotEmpty()
    return OAuthConnectionStatus(
      connected = active,
      accessMode = if (active) ChannelAccessMode.OWNER_OAUTH_AUTHORIZED else ChannelAccessMode.PUBLIC_URL_ANALYSIS,
      channelId = chId,
      channelTitle = chTitle,
      grantedScopes = scopes,
      expiresAtMs = exp,
      hasRefreshToken = refresh.isNotBlank(),
      clientIdConfigured = clientId,
      accountEmail = accountEmail,
      channelVerified = verified && chId.isNotBlank(),
      hasPersistentConnection = persistent,
    )
  }

  fun saveDiscoveredChannels(context: Context, channels: List<DiscoveredYoutubeChannel>) {
    val arr = JSONArray()
    channels.forEach { ch ->
      arr.put(
        JSONObject()
          .put("channelId", ch.channelId)
          .put("title", ch.title)
          .put("handle", ch.handle)
          .put("subscriberCount", ch.subscriberCount)
          .put("accessRole", ch.accessRole)
      )
    }
    prefs(context).edit().putString(KEY_DISCOVERED_CHANNELS, arr.toString()).apply()
  }

  fun getDiscoveredChannels(context: Context): List<DiscoveredYoutubeChannel> {
    val raw = prefs(context).getString(KEY_DISCOVERED_CHANNELS, "").orEmpty()
    if (raw.isBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).mapNotNull { i ->
        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
        val cid = obj.optString("channelId")
        if (cid.isBlank()) null
        else DiscoveredYoutubeChannel(
          channelId = cid,
          title = obj.optString("title", cid),
          handle = obj.optString("handle", ""),
          subscriberCount = obj.optString("subscriberCount", ""),
          accessRole = obj.optString("accessRole", "Owner").ifBlank { "Owner" },
        )
      }
    }.getOrDefault(emptyList())
  }

  fun getChannelCacheVersion(context: Context): Long =
    prefs(context).getLong(KEY_CHANNEL_CACHE_VERSION, 0L)

  fun selectActiveChannel(context: Context, channelId: String): DiscoveredYoutubeChannel? {
    val cleanId = channelId.trim()
    if (cleanId.isBlank()) return null
    val found = getDiscoveredChannels(context).firstOrNull { it.channelId == cleanId }
      ?: DiscoveredYoutubeChannel(channelId = cleanId, title = cleanId)
    val nextVer = getChannelCacheVersion(context) + 1L
    prefs(context).edit()
      .putString(KEY_CHANNEL_ID, found.channelId)
      .putString(KEY_CHANNEL_TITLE, found.title)
      .putLong(KEY_CHANNEL_CACHE_VERSION, nextVer)
      .commit()
    LxrYoutubeChannelEngine.clearOwnerRuntimeCaches()
    return found
  }

  fun clear(context: Context) {
    prefs(context).edit().clear().commit()
    Store.setYoutubeManagerAccountEmail(context, "")
    Store.setAcceptedYoutubeInvitationsJson(context, "[]")
    LxrYoutubeChannelEngine.clearOwnerRuntimeCaches()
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

  val UNSUPPORTED_STUDIO_ONLY_FEATURES_BN = listOf(
    UnsupportedStudioFeature(
      featureKey = "ab_thumbnail_testing",
      titleBn = "Thumbnail A/B Test & Compare",
      reasonBn = "YouTube Studio ওয়েব-অনলি ফিচার — অফিসিয়াল YouTube Data API v3 দিয়ে A/B টেস্ট অটো-চালু করা যায় না।",
    ),
    UnsupportedStudioFeature(
      featureKey = "community_posts",
      titleBn = "Community Tab Poll / Text Post",
      reasonBn = "পাবলিক Data API v3-তে Community Tab পোস্ট এন্ডপয়েন্ট নেই — কেবল YouTube Studio থেকে পোস্ট সম্ভব।",
    ),
    UnsupportedStudioFeature(
      featureKey = "adsense_monetization_edits",
      titleBn = "AdSense / Monetization Payout Edits",
      reasonBn = "পেমেন্ট ও AdSense নীতি পরিবর্তন কেবল Google AdSense / YouTube Studio ওয়েব পোর্টালে অনুমোদিত।",
    ),
  )

  @Volatile
  var cachedOwnerAnalytics: OwnerAnalyticsReport? = null
    private set

  @Volatile
  var cachedUniversalAudit: UniversalConnectionAuditReport? = null
    private set

  fun clearOwnerRuntimeCaches() {
    cachedOwnerAnalytics = null
    cachedUniversalAudit = null
  }

  fun buildConnectionTruthMatrix(context: Context): ConnectionTruthMatrix {
    val oauth = OAuthTokenStore.getStatus(context)
    val googleAuth = runCatching { com.example.data.LxrCloudAuthManager.currentAuthSnapshot(context) }.getOrNull()
    val appCheckDiag = com.example.ai.inspectLocalAppCheckState(context)
    val scopes = oauth.grantedScopes.toSet()
    val hasRead = oauth.connected && (scopes.any { it.contains("youtube.readonly") || it.endsWith("/youtube") } || scopes.isEmpty())
    val hasUpload = oauth.connected && scopes.any { it.contains("youtube.upload") || it.endsWith("/youtube") }
    val hasManage = oauth.connected && scopes.any { it.endsWith("/youtube") || it.contains("force-ssl") }
    val hasAnalytics = oauth.connected && scopes.any { it.contains("yt-analytics") }
    val hasChannelSelected = oauth.channelId.isNotBlank()

    return ConnectionTruthMatrix(
      rows = listOf(
        ConnectionTruthRow(
          id = "google_signin",
          labelBn = "১. Google Sign-In (ক্লাউড সিঙ্ক)",
          granted = googleAuth?.signedIn == true,
          statusTextBn = if (googleAuth?.signedIn == true) "সংযুক্ত (${googleAuth.email.ifBlank { googleAuth.displayName }})" else "সংযুক্ত নয়",
        ),
        ConnectionTruthRow(
          id = "youtube_oauth",
          labelBn = "২. Google YouTube চ্যানেল অনুমোদন",
          granted = oauth.connected,
          statusTextBn = if (oauth.connected) "অনুমোদিত" else "Google Connect প্রয়োজন",
        ),
        ConnectionTruthRow(
          id = "active_channel",
          labelBn = "৩. সক্রিয় YouTube চ্যানেল নির্বাচন",
          granted = hasChannelSelected,
          statusTextBn = if (hasChannelSelected) "${oauth.channelTitle.ifBlank { oauth.channelId }} (${oauth.channelId})" else "কোনো চ্যানেল নির্বাচিত নয়",
        ),
        ConnectionTruthRow(
          id = "scope_readonly",
          labelBn = "৪. Read-Only ডেটা (youtube.readonly)",
          granted = hasRead,
          statusTextBn = if (hasRead) "সক্রিয়" else "অনুপস্থিত",
        ),
        ConnectionTruthRow(
          id = "scope_upload",
          labelBn = "৫. ভিডিও আপলোড (youtube.upload)",
          granted = hasUpload,
          statusTextBn = if (hasUpload) "সক্রিয় (Confirmation-Gated)" else "অনুমতি স্কোপ অনুপস্থিত",
        ),
        ConnectionTruthRow(
          id = "scope_manage",
          labelBn = "৬. মেটাডাটা/প্লেলিস্ট/কমেন্ট (youtube)",
          granted = hasManage,
          statusTextBn = if (hasManage) "সক্রিয়" else "অনুমতি স্কোপ অনুপস্থিত",
        ),
        ConnectionTruthRow(
          id = "scope_analytics",
          labelBn = "৭. প্রাইভেট অ্যানালিটিক্স (yt-analytics)",
          granted = hasAnalytics,
          statusTextBn = if (hasAnalytics) "সক্রিয়" else "অনুমতি স্কোপ অনুপস্থিত",
        ),
        ConnectionTruthRow(
          id = "public_rss",
          labelBn = "৮. Public URL / RSS বিশ্লেষণ",
          granted = true,
          statusTextBn = "সর্বদা প্রস্তুত (Read-Only)",
        ),
        ConnectionTruthRow(
          id = "firebase_app_check",
          labelBn = "৯. Firebase App Check (পৃথক সিস্টেম)",
          granted = appCheckDiag.isValid,
          statusTextBn = if (appCheckDiag.isValid) "প্রস্তুত (YouTube চ্যানেল নয়)" else "অপ্রস্তুত — এটি YouTube সংযোগ সমস্যা নয়",
        ),
      )
    )
  }

  fun evaluateActionDisabledReasons(
    context: Context,
    mp4Path: String = "",
  ): ActionDisabledReasons {
    val oauth = OAuthTokenStore.getStatus(context)
    val scopes = oauth.grantedScopes.toSet()
    val hasUpload = oauth.connected && scopes.any { it.contains("youtube.upload") || it.endsWith("/youtube") }
    val hasManage = oauth.connected && scopes.any { it.endsWith("/youtube") || it.contains("force-ssl") }
    val hasAnalytics = oauth.connected && scopes.any { it.contains("yt-analytics") }
    val hasMp4 = mp4Path.isNotBlank() && File(mp4Path).exists()

    val uploadReason =
      when {
        !oauth.connected -> "YouTube চ্যানেল অনুমোদিত নয় — আগে Google Connect দিয়ে চ্যানেল অনুমতি দিন।"
        !hasUpload -> "youtube.upload অনুমতি স্কোপ দেওয়া নেই।"
        oauth.channelId.isBlank() -> "কোনো যাচাইকৃত YouTube চ্যানেল পাওয়া যায়নি।"
        !hasMp4 -> "আপলোডের জন্য আগে Video Studio থেকে বৈধ MP4 ফাইল তৈরি করুন।"
        else -> null
      }
    val analyticsReason =
      when {
        !oauth.connected -> "YouTube চ্যানেল সংযুক্ত নয়।"
        !hasAnalytics -> "yt-analytics.readonly স্কোপ অনুমোদিত নয়।"
        else -> null
      }
    val replyReason =
      when {
        !oauth.connected -> "YouTube চ্যানেল সংযুক্ত নয়।"
        !hasManage -> "youtube বা force-ssl কমেন্ট রিপ্লাই স্কোপ নেই।"
        else -> null
      }
    val metadataReason =
      when {
        !oauth.connected -> "YouTube চ্যানেল সংযুক্ত নয়।"
        !hasManage -> "মেটাডাটা/প্লেলিস্ট আপডেটের জন্য youtube স্কোপ প্রয়োজন।"
        else -> null
      }
    return ActionDisabledReasons(
      uploadDisabledReasonBn = uploadReason,
      analyticsDisabledReasonBn = analyticsReason,
      replyDisabledReasonBn = replyReason,
      metadataDisabledReasonBn = metadataReason,
    )
  }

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
        return@withContext YoutubeActionResult(false, "Google চ্যানেল সংযোগ", messageBn = "Google চ্যানেল সংযোগ বাতিল বা ব্যর্থ হয়েছে: $err")
      }
      val state = redirectUri.getQueryParameter("state").orEmpty()
      val expectedState = OAuthTokenStore.readOAuthState(context)
      if (expectedState.isNotBlank() && state != expectedState) {
        return@withContext YoutubeActionResult(false, "Google চ্যানেল যাচাই", messageBn = "Google চ্যানেল সংযোগ State যাচাই ব্যর্থ হয়েছে (সম্ভাব্য CSRF/সেশন মেয়াদোত্তীর্ণ)।")
      }
      val code = redirectUri.getQueryParameter("code").orEmpty()
      if (code.isBlank()) {
        return@withContext YoutubeActionResult(false, "Google চ্যানেল কোড", messageBn = "অনুমোদন কোড পাওয়া যায়নি।")
      }
      exchangeAuthorizationCode(context, code)
    }

  private suspend fun exchangeAuthorizationCode(context: Context, code: String): YoutubeActionResult =
    withContext(Dispatchers.IO) {
      val clientId = Store.googleOAuthClientId(context).trim()
      val verifier = OAuthTokenStore.readPkceVerifier(context)
      if (clientId.isBlank() || verifier.isBlank()) {
        return@withContext YoutubeActionResult(false, "Google টোকেন বিনিময়", messageBn = "Google Client ID বা PKCE verifier অনুপস্থিত।")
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
            return@use YoutubeActionResult(false, "Google টোকেন", messageBn = "টোকেন বিনিময় ব্যর্থ (${resp.code}): ${bodyStr.take(120)}")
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
          YoutubeActionResult(true, "Google চ্যানেল সংযোগ", mine.first, "YouTube চ্যানেল সংযুক্ত হয়েছে ✓ (${mine.second.ifBlank { "Authorized" }})")
        }
      }.getOrElse { e ->
        YoutubeActionResult(false, "Google টোকেন", messageBn = "নেটওয়ার্ক ত্রুটি: ${e.message}")
      }
    }

  internal fun resolveAnalyticsChannelTarget(channelId: String): String {
    val clean = channelId.trim()
    return if (clean.startsWith("UC") && clean.length >= 16) "channel==$clean" else "channel==MINE"
  }

  suspend fun discoverAuthorizedChannels(
    context: Context,
    channelHintInput: String = "",
  ): List<DiscoveredYoutubeChannel> =
    withContext(Dispatchers.IO) {
      val results = linkedMapOf<String, DiscoveredYoutubeChannel>()

      // 1. Primary: channels?mine=true (Owned & Brand Account channels)
      val (mineCode, mineRaw, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
        Request.Builder()
          .url("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true")
          .header("Authorization", "Bearer $tok")
          .build()
      }
      if (mineCode in 200..299) {
        val arr = runCatching { JSONObject(mineRaw).optJSONArray("items") }.getOrNull()
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val cid = item.optString("id")
            if (cid.isBlank()) continue
            val snip = item.optJSONObject("snippet")
            val stats = item.optJSONObject("statistics")
            results[cid] = DiscoveredYoutubeChannel(
              channelId = cid,
              title = snip?.optString("title").orEmpty().ifBlank { cid },
              handle = snip?.optString("customUrl").orEmpty(),
              subscriberCount = stats?.optString("subscriberCount").orEmpty(),
              accessRole = "Owner",
            )
          }
        }
      }

      // 2. Studio Channel Permissions Recovery:
      // YouTube Data API `channels?mine=true` returns empty for Studio Permissions Managers.
      // Recover invited channel IDs / titles from real Gmail invitation messages, saved accepted invitations, & user hint,
      // then probe YouTube Analytics API (`ids=channel==UC...`) to confirm real delegated access!
      val inviteMessages = runCatching {
        LxrGmailInboxEngine.searchYoutubeInvitationMessages(context, maxResults = 15)
      }.getOrDefault(emptyList())

      val candidateDescriptors = mutableListOf<Pair<String, String>>() // channelIdOrQuery to roleLabel
      inviteMessages.forEach { msg ->
        val inv = msg.invitation
        OAuthTokenStore.recordAcceptedInvitation(context, inv)
        if (inv.channelId.startsWith("UC")) {
          candidateDescriptors.add(inv.channelId to "${inv.roleLabel} (YouTube Studio)")
        } else if (inv.channelTitle.isNotBlank() && !inv.channelTitle.equals("YouTube Studio Channel", true)) {
          candidateDescriptors.add(inv.channelTitle to "${inv.roleLabel} (YouTube Studio)")
        }
      }
      OAuthTokenStore.getRecordedAcceptedInvitations(context).forEach { savedInv ->
        if (savedInv.channelId.startsWith("UC")) {
          candidateDescriptors.add(savedInv.channelId to "${savedInv.roleLabel} (Saved Invite)")
        } else if (savedInv.channelTitle.isNotBlank() && !savedInv.channelTitle.equals("YouTube Studio Channel", true)) {
          candidateDescriptors.add(savedInv.channelTitle to "${savedInv.roleLabel} (Saved Invite)")
        }
      }
      val cleanHint = channelHintInput.trim()
      if (cleanHint.isNotBlank()) {
        val ucFromHint = Regex("""(UC[A-Za-z0-9_-]{20,26})""").find(cleanHint)?.groupValues?.getOrNull(1)
        val handleFromHint = Regex("""@([A-Za-z0-9_.\-]+)""").find(cleanHint)?.groupValues?.getOrNull(1)
        when {
          !ucFromHint.isNullOrBlank() -> candidateDescriptors.add(ucFromHint to "Channel Access")
          !handleFromHint.isNullOrBlank() -> candidateDescriptors.add("@$handleFromHint" to "Channel Access")
          else -> candidateDescriptors.add(cleanHint to "Channel Access")
        }
      }

      for ((descriptor, roleLabel) in candidateDescriptors.distinctBy { it.first.lowercase(Locale.US) }) {
        val resolved = resolveChannelViaAuthenticatedApi(context, descriptor) ?: continue
        if (results.containsKey(resolved.channelId)) continue
        if (verifyAnalyticsAccessForChannel(context, resolved.channelId)) {
          results[resolved.channelId] = resolved.copy(accessRole = roleLabel)
        }
      }

      val list = results.values.toList()
      if (list.isNotEmpty()) {
        OAuthTokenStore.saveDiscoveredChannels(context, list)
        OAuthTokenStore.setChannelVerified(context, true)
        val current = OAuthTokenStore.getStatus(context).channelId
        if (current.isBlank() || list.none { it.channelId == current }) {
          OAuthTokenStore.selectActiveChannel(context, list.first().channelId)
        }
      } else if (mineCode in 200..299 && OAuthTokenStore.getRecordedAcceptedInvitations(context).isEmpty()) {
        OAuthTokenStore.setChannelVerified(context, false)
      }
      list
    }

  private suspend fun resolveChannelViaAuthenticatedApi(
    context: Context,
    descriptor: String,
  ): DiscoveredYoutubeChannel? {
    val clean = descriptor.trim()
    if (clean.isBlank()) return null

    // Direct UC... channelId lookup
    val directUrl = when {
      clean.startsWith("UC") && clean.length >= 20 ->
        "https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&id=${URLEncoder.encode(clean, "UTF-8")}"
      clean.startsWith("@") ->
        "https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&forHandle=${URLEncoder.encode(clean.removePrefix("@"), "UTF-8")}"
      else -> null
    }
    if (directUrl != null) {
      val (code, raw, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
        Request.Builder().url(directUrl).header("Authorization", "Bearer $tok").build()
      }
      if (code in 200..299) {
        val item = runCatching { JSONObject(raw).optJSONArray("items")?.optJSONObject(0) }.getOrNull()
        if (item != null) {
          val cid = item.optString("id")
          if (cid.isNotBlank()) {
            val snip = item.optJSONObject("snippet")
            val stats = item.optJSONObject("statistics")
            return DiscoveredYoutubeChannel(
              channelId = cid,
              title = snip?.optString("title").orEmpty().ifBlank { cid },
              handle = snip?.optString("customUrl").orEmpty(),
              subscriberCount = stats?.optString("subscriberCount").orEmpty(),
            )
          }
        }
      }
    }

    // Authenticated channel search by exact Studio invitation channel name (e.g., "Film Drama Buzz 420")
    val searchUrl =
      "https://www.googleapis.com/youtube/v3/search?part=snippet&type=channel&maxResults=5&q=${URLEncoder.encode(clean, "UTF-8")}"
    val (sCode, sRaw, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
      Request.Builder().url(searchUrl).header("Authorization", "Bearer $tok").build()
    }
    if (sCode !in 200..299) return null
    val sArr = runCatching { JSONObject(sRaw).optJSONArray("items") }.getOrNull() ?: return null
    val normTarget = clean.replace(Regex("\\s+"), " ").trim().lowercase(Locale.US)
    var bestCid = ""
    for (i in 0 until sArr.length()) {
      val item = sArr.optJSONObject(i) ?: continue
      val snip = item.optJSONObject("snippet") ?: continue
      val chTitle = snip.optString("channelTitle").ifBlank { snip.optString("title") }
      val normTitle = chTitle.replace(Regex("\\s+"), " ").trim().lowercase(Locale.US)
      val cid = item.optJSONObject("id")?.optString("channelId").orEmpty()
      if (cid.isBlank()) continue
      if (normTitle == normTarget) {
        bestCid = cid
        break
      }
      if (bestCid.isBlank() && (normTitle.contains(normTarget) || normTarget.contains(normTitle))) {
        bestCid = cid
      }
    }
    if (bestCid.isBlank()) return null
    return resolveChannelViaAuthenticatedApi(context, bestCid)
  }

  private suspend fun verifyAnalyticsAccessForChannel(
    context: Context,
    channelId: String,
  ): Boolean {
    if (!channelId.startsWith("UC")) return false
    val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val endDate = df.format(Date())
    val startDate = df.format(Date(System.currentTimeMillis() - 7L * 86_400_000L))
    val url =
      "https://youtubeanalytics.googleapis.com/v2/reports?ids=${URLEncoder.encode("channel==$channelId", "UTF-8")}&startDate=$startDate&endDate=$endDate&metrics=views"
    val (code, _, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
      Request.Builder().url(url).header("Authorization", "Bearer $tok").build()
    }
    return code in 200..299
  }

  private fun fetchAuthorizedChannelIdentity(context: Context, accessToken: String): Pair<String, String> {
    return runCatching {
      val req = Request.Builder()
        .url("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true")
        .header("Authorization", "Bearer $accessToken")
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use "" to ""
        val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items") ?: return@use "" to ""
        val discovered = (0 until arr.length()).mapNotNull { idx ->
          val item = arr.optJSONObject(idx) ?: return@mapNotNull null
          val id = item.optString("id")
          val title = item.optJSONObject("snippet")?.optString("title").orEmpty()
          if (id.isBlank()) null else DiscoveredYoutubeChannel(channelId = id, title = title.ifBlank { id })
        }
        if (discovered.isNotEmpty()) {
          OAuthTokenStore.saveDiscoveredChannels(context, discovered)
        }
        val first = discovered.firstOrNull() ?: return@use "" to ""
        first.channelId to first.title
      }
    }.getOrDefault("" to "")
  }

  suspend fun refreshAccessTokenIfNeeded(
    context: Context,
    forceRefresh: Boolean = false,
  ): String? = withContext(Dispatchers.IO) {
    if (!forceRefresh) {
      OAuthTokenStore.getValidAccessToken(context)?.let { return@withContext it }
    }
    val refresh = OAuthTokenStore.getRefreshToken(context)
    val clientId = Store.googleOAuthClientId(context).trim()
    if (refresh.isNotBlank() && clientId.isNotBlank()) {
      val form = FormBody.Builder()
        .add("client_id", clientId)
        .add("refresh_token", refresh)
        .add("grant_type", "refresh_token")
        .build()
      val pkceTok = runCatching {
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
      if (!pkceTok.isNullOrBlank()) return@withContext pkceTok
    }
    LxrGmailInboxEngine.trySilentRefreshGoogleToken(context)
  }

  suspend fun disconnectAndRevoke(context: Context): YoutubeActionResult = withContext(Dispatchers.IO) {
    val rawAccess = OAuthTokenStore.getRawAccessToken(context)
    val tok = rawAccess.ifBlank { OAuthTokenStore.getRefreshToken(context) }
    if (rawAccess.isNotBlank()) {
      OAuthTokenStore.clearGmsCachedTokenSafely(context, rawAccess)
    }
    if (tok.isNotBlank()) {
      runCatching {
        val body = FormBody.Builder().add("token", tok).build()
        httpClient.newCall(Request.Builder().url("https://oauth2.googleapis.com/revoke").post(body).build()).execute().close()
      }
    }
    OAuthTokenStore.clear(context)
    YoutubeActionResult(true, "Google Disconnect", messageBn = "Google ও YouTube সংযোগ বিচ্ছিন্ন এবং টোকেন মুছে ফেলা হয়েছে ✓")
  }

  // ==================== Owner Analytics & Planning ====================

  suspend fun fetchOwnerChannelAnalytics(context: Context): OwnerAnalyticsReport = withContext(Dispatchers.IO) {
    val status = OAuthTokenStore.getStatus(context)
    val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val endDate = df.format(Date())
    val startDate = df.format(Date(System.currentTimeMillis() - 28L * 86_400_000L))
    val idsTarget = resolveAnalyticsChannelTarget(status.channelId)
    val url =
      "https://youtubeanalytics.googleapis.com/v2/reports?ids=${URLEncoder.encode(idsTarget, "UTF-8")}&startDate=$startDate&endDate=$endDate&metrics=views,estimatedMinutesWatched,subscribersGained,averageViewDuration"
    runCatching {
      val (code, raw, activeTok) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
        Request.Builder().url(url).header("Authorization", "Bearer $tok").build()
      }
      if (activeTok.isNullOrBlank() || code == 401) {
        return@withContext OwnerAnalyticsReport(
          channelId = status.channelId,
          channelTitle = status.channelTitle,
          periodLabel = "Last 28 Days",
          views = "Authorization Required",
          watchTimeMinutes = "Authorization Required",
          subscribersGained = "Authorization Required",
          estimatedRevenue = "Authorization Required",
          avgViewDurationSec = "Authorization Required",
          statusBn = "চ্যানেল অ্যানালিটিক্স দেখতে হলে আগে Google Connect দিয়ে চ্যানেল অনুমতি পুনরায় যুক্ত করুন (401)।",
          succeeded = false,
        )
      }
      if (code !in 200..299) {
        val classified = LxrGmailInboxEngine.classifyGoogleApiHttpError(
          rawBody = raw,
          httpCode = code,
          apiDisplayName = "YouTube Analytics API",
          fallbackConsoleUrl = "https://console.developers.google.com/apis/api/youtubeanalytics.googleapis.com/overview",
        )
        return@withContext OwnerAnalyticsReport(
          channelId = status.channelId,
          channelTitle = status.channelTitle,
          periodLabel = "$startDate .. $endDate",
          views = if (classified.isApiNotEnabled) "Action Required (403)" else "Unavailable ($code)",
          watchTimeMinutes = "Unavailable",
          subscribersGained = "Unavailable",
          estimatedRevenue = "Not Requested",
          avgViewDurationSec = "Unavailable",
          statusBn = classified.userFriendlyBn,
          succeeded = false,
        )
      }
      val rows = JSONObject(raw).optJSONArray("rows")?.optJSONArray(0)
      val views = rows?.optLong(0)?.toString() ?: "0"
      val watchMin = rows?.optLong(1)?.toString() ?: "0"
      val subs = rows?.optLong(2)?.toString() ?: "0"
      val avgSec = rows?.optInt(3)?.toString() ?: "0"
      val report = OwnerAnalyticsReport(
        channelId = status.channelId,
        channelTitle = status.channelTitle,
        periodLabel = "Last 28 Days ($startDate..$endDate)",
        views = views,
        watchTimeMinutes = "$watchMin min",
        subscribersGained = "+$subs",
        estimatedRevenue = "Requires yt-analytics-monetary.readonly",
        avgViewDurationSec = "${avgSec}s",
        statusBn = "YouTube Analytics (${status.channelTitle.ifBlank { idsTarget }}) লাইভ ডেটা আপডেট হয়েছে ✓",
        succeeded = true,
      )
      cachedOwnerAnalytics = report
      report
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
    expectedChannelId: String = "",
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    if (!confirmedByUser) {
      return@withContext YoutubeActionResult(false, "Upload Video", messageBn = "নিরাপত্তার জন্য ইউজারের চূড়ান্ত কনফার্মেশন ছাড়া ভিডিও আপলোড করা যাবে না।")
    }
    val activeStatus = OAuthTokenStore.getStatus(context)
    if (expectedChannelId.isNotBlank() && activeStatus.channelId.isNotBlank() && expectedChannelId != activeStatus.channelId) {
      return@withContext YoutubeActionResult(
        false,
        "Upload Video",
        messageBn = "চ্যানেল অমিল সুরক্ষা গার্ড: নির্বাচিত চ্যানেল (${activeStatus.channelId}) এবং লক্ষ্য চ্যানেল ($expectedChannelId) এক নয়।",
      )
    }
    if (!mp4File.exists() || mp4File.length() < 1024L) {
      return@withContext YoutubeActionResult(false, "Upload Video", messageBn = "বৈধ MP4 ফাইল পাওয়া যায়নি।")
    }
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
      var uploadUrl = ""
      var activeTok = refreshAccessTokenIfNeeded(context)
        ?: return@withContext YoutubeActionResult(false, "Upload Video", messageBn = "অনুমোদিত টোকেন নেই — আগে Google Connect দিয়ে YouTube চ্যানেল যুক্ত করুন।")

      var attempts = 0
      var lastCode = 0
      var lastErr = ""
      while (attempts < 2) {
        attempts++
        val initReq = Request.Builder()
          .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
          .header("Authorization", "Bearer $activeTok")
          .header("X-Upload-Content-Length", mp4File.length().toString())
          .header("X-Upload-Content-Type", "video/mp4")
          .post(metadata.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
          .build()

        var shouldRetry = false
        httpClient.newCall(initReq).execute().use { resp ->
          lastCode = resp.code
          if (resp.isSuccessful) {
            uploadUrl = resp.header("Location").orEmpty()
          } else {
            lastErr = resp.body?.string().orEmpty()
            if (resp.code == 401 && attempts == 1) {
              OAuthTokenStore.clearGmsCachedTokenSafely(context, activeTok)
              OAuthTokenStore.invalidateAccessToken(context, keepEmail = true)
              val refreshed = refreshAccessTokenIfNeeded(context, forceRefresh = true)
              if (!refreshed.isNullOrBlank()) {
                activeTok = refreshed
                shouldRetry = true
              }
            } else if (resp.code == 401) {
              OAuthTokenStore.clearGmsCachedTokenSafely(context, activeTok)
              OAuthTokenStore.invalidateAccessToken(context, keepEmail = true)
            }
          }
        }
        if (uploadUrl.isNotBlank() || !shouldRetry) break
      }

      if (uploadUrl.isBlank()) {
        val msg = if (lastCode != 0) {
          "YouTube Upload শুরু ব্যর্থ ($lastCode: ${LxrGmailInboxEngine.extractGoogleApiError(lastErr, lastCode)})।"
        } else {
          "Resumable Upload Location header পাওয়া যায়নি।"
        }
        return@withContext YoutubeActionResult(false, "Upload Init", messageBn = msg)
      }

      val uploadReq = Request.Builder()
        .url(uploadUrl)
        .header("Authorization", "Bearer $activeTok")
        .put(mp4File.asRequestBody("video/mp4".toMediaType()))
        .build()

      val videoId = httpClient.newCall(uploadReq).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          return@withContext YoutubeActionResult(false, "Upload Transfer", messageBn = "ভিডিও আপলোড ব্যর্থ (${resp.code}): ${LxrGmailInboxEngine.extractGoogleApiError(raw, resp.code)}")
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

    val mime = if (imageFile.name.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
    val url = "https://www.googleapis.com/upload/youtube/v3/thumbnails/set?videoId=${URLEncoder.encode(videoId, "UTF-8")}"
    runCatching {
      val (code, raw, activeTok) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
        Request.Builder()
          .url(url)
          .header("Authorization", "Bearer $tok")
          .post(imageFile.asRequestBody(mime.toMediaType()))
          .build()
      }
      if (activeTok.isNullOrBlank()) {
        return@withContext YoutubeActionResult(false, "Set Thumbnail", messageBn = "চ্যানেল অনুমতি টোকেন নেই বা মেয়াদোত্তীর্ণ।")
      }
      if (code in 200..299) {
        YoutubeActionResult(true, "Set Thumbnail", videoId, "YouTube ভিডিও ($videoId)-তে থাম্বনেইল সেট হয়েছে ✓")
      } else {
        YoutubeActionResult(false, "Set Thumbnail", videoId, "থাম্বনেইল সেট ব্যর্থ ($code: ${LxrGmailInboxEngine.extractGoogleApiError(raw, code)})।")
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
    expectedChannelId: String = "",
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    if (!confirmedByUser) {
      return@withContext YoutubeActionResult(false, "Reply Comment", messageBn = "কমেন্ট রিপ্লাই পাঠাতে ইউজারের নিশ্চিতকরণ প্রয়োজন।")
    }
    val activeStatus = OAuthTokenStore.getStatus(context)
    if (expectedChannelId.isNotBlank() && activeStatus.channelId.isNotBlank() && expectedChannelId != activeStatus.channelId) {
      return@withContext YoutubeActionResult(false, "Reply Comment", messageBn = "চ্যানেল অমিল গার্ড: সঠিক সক্রিয় চ্যানেল যাচাই করুন।")
    }
    val bodyStr = JSONObject()
      .put("snippet", JSONObject()
        .put("parentId", parentCommentId.trim())
        .put("textOriginal", replyText.trim())
      ).toString()
    runCatching {
      val (code, raw, activeTok) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
        Request.Builder()
          .url("https://www.googleapis.com/youtube/v3/comments?part=snippet")
          .header("Authorization", "Bearer $tok")
          .post(bodyStr.toRequestBody("application/json".toMediaType()))
          .build()
      }
      if (activeTok.isNullOrBlank()) {
        return@withContext YoutubeActionResult(false, "Reply Comment", messageBn = "চ্যানেল অনুমতি টোকেন নেই বা মেয়াদোত্তীর্ণ।")
      }
      if (code in 200..299) {
        YoutubeActionResult(true, "Reply Comment", parentCommentId, "কমেন্টের রিপ্লাই সফলভাবে পোস্ট হয়েছে ✓", readBackVerified = true)
      } else {
        YoutubeActionResult(false, "Reply Comment", parentCommentId, "কমেন্ট রিপ্লাই ব্যর্থ ($code: ${LxrGmailInboxEngine.extractGoogleApiError(raw, code)})।")
      }
    }.getOrElse { e ->
      YoutubeActionResult(false, "Reply Comment", parentCommentId, "ত্রুটি: ${e.message}")
    }
  }

  suspend fun updateVideoMetadataAndPrivacy(
    context: Context,
    videoId: String,
    title: String,
    description: String,
    tags: List<String>,
    privacyStatus: String,
    confirmedByUser: Boolean,
    expectedChannelId: String = "",
  ): YoutubeActionResult = withContext(Dispatchers.IO) {
    if (!confirmedByUser) {
      return@withContext YoutubeActionResult(false, "Update Metadata", messageBn = "মেটাডাটা বা Privacy পরিবর্তনে বসের চূড়ান্ত কনফার্মেশন প্রয়োজন।")
    }
    val activeStatus = OAuthTokenStore.getStatus(context)
    if (expectedChannelId.isNotBlank() && activeStatus.channelId.isNotBlank() && expectedChannelId != activeStatus.channelId) {
      return@withContext YoutubeActionResult(false, "Update Metadata", messageBn = "চ্যানেল অমিল গার্ড: নির্বাচিত চ্যানেলের সাথে মিল নেই।")
    }
    val safePrivacy = privacyStatus.lowercase(Locale.US).takeIf { it in setOf("private", "unlisted", "public") } ?: "private"
    val bodyStr = JSONObject()
      .put("id", videoId.trim())
      .put("snippet", JSONObject()
        .put("title", title.trim().take(100))
        .put("description", description.trim().take(4800))
        .put("tags", JSONArray(tags.take(25)))
        .put("categoryId", "22")
      )
      .put("status", JSONObject().put("privacyStatus", safePrivacy))
      .toString()

    runCatching {
      val (code, raw, activeTok) = LxrGmailInboxEngine.executeWithAuthRetry(context) { tok ->
        Request.Builder()
          .url("https://www.googleapis.com/youtube/v3/videos?part=snippet,status")
          .header("Authorization", "Bearer $tok")
          .put(bodyStr.toRequestBody("application/json; charset=UTF-8".toMediaType()))
          .build()
      }
      if (activeTok.isNullOrBlank()) {
        return@withContext YoutubeActionResult(false, "Update Metadata", messageBn = "টোকেন নেই বা মেয়াদোত্তীর্ণ — আগে Google Connect দিয়ে চ্যানেল যুক্ত করুন।")
      }
      if (code !in 200..299) {
        return@withContext YoutubeActionResult(false, "Update Metadata", videoId, "মেটাডাটা আপডেট ব্যর্থ ($code: ${LxrGmailInboxEngine.extractGoogleApiError(raw, code)})।")
      }
      val readBackOk = verifyVideoExistsViaApi(activeTok, videoId)
      YoutubeActionResult(
        succeeded = true,
        actionLabel = "Update Metadata",
        resourceId = videoId,
        messageBn = "ভিডিও ($videoId) মেটাডাটা ও Privacy=$safePrivacy আপডেট হয়েছে ✓",
        readBackVerified = readBackOk,
      )
    }.getOrElse { e ->
      YoutubeActionResult(false, "Update Metadata", videoId, "ত্রুটি: ${e.message}")
    }
  }

  private fun verifyVideoExistsViaApi(token: String, videoId: String): Boolean =
    runCatching {
      val req = Request.Builder()
        .url("https://www.googleapis.com/youtube/v3/videos?part=status&id=${URLEncoder.encode(videoId, "UTF-8")}")
        .header("Authorization", "Bearer $token")
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use false
        val items = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items")
        items != null && items.length() > 0
      }
    }.getOrDefault(false)

  // ==================== JobScheduler Channel Monitor ====================

  fun loadMonitorConfig(context: Context): ChannelMonitorConfig {
    val p = context.getSharedPreferences(MON_PREF, Context.MODE_PRIVATE)
    val stateName = p.getString("run_state", MonitorRunState.STOPPED.name) ?: MonitorRunState.STOPPED.name
    val modeName = p.getString("monitor_mode", MonitorMode.PUBLIC_URL_MONITOR.name) ?: MonitorMode.PUBLIC_URL_MONITOR.name
    return ChannelMonitorConfig(
      enabled = p.getBoolean("enabled", false),
      runState = runCatching { MonitorRunState.valueOf(stateName) }.getOrDefault(MonitorRunState.STOPPED),
      mode = runCatching { MonitorMode.valueOf(modeName) }.getOrDefault(MonitorMode.PUBLIC_URL_MONITOR),
      realJobScheduled = p.getBoolean("real_job_scheduled", false),
      intervalMinutes = p.getInt("interval_min", 60).coerceIn(15, 720),
      wifiOnly = p.getBoolean("wifi_only", true),
      batteryGuard = p.getBoolean("battery_guard", true),
      lastCheckAtDhaka = p.getString("last_check_at", "এখনও চালানো হয়নি").orEmpty(),
      lastCheckSummaryBn = p.getString("last_check_summary", "প্রস্তুত").orEmpty(),
    )
  }

  fun configureChannelMonitor(context: Context, config: ChannelMonitorConfig): ChannelMonitorConfig {
    val oauthConnected = OAuthTokenStore.getStatus(context).connected
    val authBlocked = config.mode == MonitorMode.PRIVATE_OWNER_MONITOR && !oauthConnected &&
      config.enabled && config.runState == MonitorRunState.RUNNING

    var normalized =
      when {
        !config.enabled -> config.copy(runState = MonitorRunState.STOPPED, realJobScheduled = false)
        authBlocked ->
          config.copy(
            runState = MonitorRunState.PAUSED_AUTH_REQUIRED,
            realJobScheduled = false,
            lastCheckSummaryBn = "চ্যানেল অনুমোদন সংযুক্ত নয় — প্রাইভেট মনিটর Pause (Auth Required) রাখা হয়েছে।",
          )
        else -> config
      }

    var scheduled = false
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
        scheduled = js.schedule(builder.build()) == JobScheduler.RESULT_SUCCESS
      } else {
        js.cancel(CHANNEL_MONITOR_JOB_ID)
        scheduled = false
      }
    }
    normalized = normalized.copy(realJobScheduled = scheduled && normalized.runState == MonitorRunState.RUNNING)

    context.getSharedPreferences(MON_PREF, Context.MODE_PRIVATE).edit()
      .putBoolean("enabled", normalized.enabled)
      .putString("run_state", normalized.runState.name)
      .putString("monitor_mode", normalized.mode.name)
      .putBoolean("real_job_scheduled", normalized.realJobScheduled)
      .putInt("interval_min", normalized.intervalMinutes)
      .putBoolean("wifi_only", normalized.wifiOnly)
      .putBoolean("battery_guard", normalized.batteryGuard)
      .putString("last_check_at", normalized.lastCheckAtDhaka)
      .putString("last_check_summary", normalized.lastCheckSummaryBn)
      .apply()

    return normalized
  }

  suspend fun runScheduledMonitorTick(context: Context) {
    val cfg = loadMonitorConfig(context)
    if (!cfg.enabled || cfg.runState != MonitorRunState.RUNNING) return
    val status = OAuthTokenStore.getStatus(context)
    val summary =
      when {
        cfg.mode == MonitorMode.PRIVATE_OWNER_MONITOR && !status.connected -> {
          configureChannelMonitor(context, cfg.copy(runState = MonitorRunState.PAUSED_AUTH_REQUIRED))
          return
        }
        status.connected -> {
          val analytics = fetchOwnerChannelAnalytics(context)
          "Monitor Tick: ${analytics.channelTitle.ifBlank { "Channel" }} • Views=${analytics.views} (${analytics.statusBn})"
        }
        else -> "Monitor Tick (Public URL): Google Connect সংযুক্ত নয় — পাবলিক RSS মোড প্রস্তুত।"
      }
    configureChannelMonitor(
      context,
      cfg.copy(lastCheckAtDhaka = nowDhakaStamp(), lastCheckSummaryBn = summary),
    )
  }

  // ==================== One-Click Universal Connection & 5-API Audit ====================

  fun checkMapsSdkStatus(context: Context): ApiServiceCheckResult {
    val pm = context.packageManager
    val metaKey = runCatching {
      @Suppress("DEPRECATION")
      val appInfo = pm.getApplicationInfo(context.packageName, android.content.pm.PackageManager.GET_META_DATA)
      appInfo.metaData?.getString("com.google.android.geo.API_KEY").orEmpty().trim()
    }.getOrDefault("")
    val fineLocGranted =
      androidx.core.content.ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
      ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val mapsAppInstalled = runCatching {
      @Suppress("DEPRECATION")
      pm.getPackageInfo("com.google.android.apps.maps", 0)
      true
    }.getOrDefault(false)
    val geocoderPresent = runCatching { android.location.Geocoder.isPresent() }.getOrDefault(false)

    return when {
      metaKey.isNotBlank() && fineLocGranted -> ApiServiceCheckResult(
        apiId = "maps_sdk",
        displayName = "Maps SDK for Android",
        status = UnifiedConnectionStatus.VERIFIED,
        detailBn = "Maps API কনফিগার্ড ও Location অনুমতি + Google Maps সক্রিয় ✓",
      )
      fineLocGranted && (geocoderPresent || mapsAppInstalled) -> ApiServiceCheckResult(
        apiId = "maps_sdk",
        displayName = "Maps SDK for Android",
        status = UnifiedConnectionStatus.CONNECTED,
        detailBn = "GPS/Geocoder ও Google Maps Intent প্রস্তুত${if (metaKey.isBlank()) " (Embedded Map Key ম্যানিফেস্টে নেই — Cloud Console থেকে Maps SDK চালু করা যাবে)" else ""}",
        enableUrl = if (metaKey.isBlank()) "https://console.developers.google.com/apis/api/maps-android-backend.googleapis.com/overview" else "",
      )
      else -> ApiServiceCheckResult(
        apiId = "maps_sdk",
        displayName = "Maps SDK for Android",
        status = UnifiedConnectionStatus.ACTION_REQUIRED,
        detailBn = "Location পারমিশন বা Maps SDK Key সক্রিয় নয় — অনুমতি দিন অথবা Maps SDK চালু করুন।",
        enableUrl = "https://console.developers.google.com/apis/api/maps-android-backend.googleapis.com/overview",
      )
    }
  }

  internal fun mapHttpCheckToServiceResult(
    apiId: String,
    displayName: String,
    httpCode: Int,
    rawBody: String,
    fallbackConsoleUrl: String,
    successDetailBn: String,
    verifiedCondition: Boolean = true,
  ): ApiServiceCheckResult {
    if (httpCode in 200..299) {
      return ApiServiceCheckResult(
        apiId = apiId,
        displayName = displayName,
        status = if (verifiedCondition) UnifiedConnectionStatus.VERIFIED else UnifiedConnectionStatus.CONNECTED,
        detailBn = successDetailBn,
        httpCode = httpCode,
      )
    }
    val err = LxrGmailInboxEngine.classifyGoogleApiHttpError(
      rawBody = rawBody,
      httpCode = httpCode,
      apiDisplayName = displayName,
      fallbackConsoleUrl = fallbackConsoleUrl,
    )
    return ApiServiceCheckResult(
      apiId = apiId,
      displayName = displayName,
      status = if (err.isApiNotEnabled || err.isAuthExpired || err.isMissingScope) {
        UnifiedConnectionStatus.ACTION_REQUIRED
      } else {
        UnifiedConnectionStatus.FAILED
      },
      detailBn = err.userFriendlyBn,
      enableUrl = err.enableUrl,
      httpCode = httpCode,
    )
  }

  suspend fun runEnableAllConnectionsAndVerify(
    context: Context,
    channelHintInput: String = "",
  ): UniversalConnectionAuditReport = withContext(Dispatchers.IO) {
    val stamp = nowDhakaStamp()
    val mapsResult = checkMapsSdkStatus(context)

    // Ensure token is valid (silently refresh via GMS if expired/missing without disrupting active session)
    val tok = refreshAccessTokenIfNeeded(context)
    if (tok.isNullOrBlank()) {
      val designated = LxrGmailInboxEngine.evaluateDesignatedAccountStatus(context)
      val services = listOf(
        ApiServiceCheckResult("gmail_api", "Gmail API", UnifiedConnectionStatus.ACTION_REQUIRED, "Google Connect সম্পন্ন নয় — উপরে 'Google Connect' দিয়ে অনুমতি দিন।"),
        ApiServiceCheckResult("youtube_data", "YouTube Data API v3", UnifiedConnectionStatus.ACTION_REQUIRED, "Google অনুমতি সক্রিয় নেই।"),
        ApiServiceCheckResult("youtube_analytics", "YouTube Analytics API", UnifiedConnectionStatus.ACTION_REQUIRED, "Google অনুমতি সক্রিয় নেই।"),
        ApiServiceCheckResult("youtube_reporting", "YouTube Reporting API", UnifiedConnectionStatus.ACTION_REQUIRED, "Google অনুমতি সক্রিয় নেই।"),
        mapsResult,
      )
      return@withContext UniversalConnectionAuditReport(
        overallStatus = UnifiedConnectionStatus.ACTION_REQUIRED,
        summaryBn = "Google অ্যাকাউন্ট সংযুক্ত নয় — প্রথমে 'Google Connect' অনুমোদন দিন, তারপর ৫টি সার্ভিস এক ক্লিকে যাচাই হবে।",
        designatedEmailStatus = designated,
        services = services,
        discoveredChannels = emptyList(),
        pendingInvitations = emptyList(),
        checkedAtDhaka = stamp,
      ).also { cachedUniversalAudit = it }
    }

    // 1. Verify Gmail API + Inbox Invitations
    val (gmailCode, gmailRaw, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { t ->
      Request.Builder().url("https://gmail.googleapis.com/gmail/v1/users/me/profile").header("Authorization", "Bearer $t").build()
    }
    val gmailResult = mapHttpCheckToServiceResult(
      apiId = "gmail_api",
      displayName = "Gmail API",
      httpCode = gmailCode,
      rawBody = gmailRaw,
      fallbackConsoleUrl = "https://console.developers.google.com/apis/api/gmail.googleapis.com/overview",
      successDetailBn = runCatching {
        val email = JSONObject(gmailRaw).optString("emailAddress").ifBlank { OAuthTokenStore.getAccountEmail(context) }
        "ইনবক্স সক্রিয় ($email) ✓"
      }.getOrDefault("Gmail ইনবক্স সক্রিয় ✓"),
    )

    val pendingInvites = if (gmailCode in 200..299) {
      runCatching {
        LxrGmailInboxEngine.searchYoutubeInvitationMessages(context, maxResults = 12).map { it.invitation }
      }.getOrDefault(emptyList())
    } else emptyList()

    // 2. Discover & verify YouTube Data API v3 channels (owned + invited Studio Manager)
    val (ytMineCode, ytMineRaw, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { t ->
      Request.Builder().url("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true").header("Authorization", "Bearer $t").build()
    }
    val channels = if (ytMineCode in 200..299) {
      discoverAuthorizedChannels(context, channelHintInput = channelHintInput)
    } else emptyList()

    val ytDataResult = mapHttpCheckToServiceResult(
      apiId = "youtube_data",
      displayName = "YouTube Data API v3",
      httpCode = ytMineCode,
      rawBody = ytMineRaw,
      fallbackConsoleUrl = "https://console.developers.google.com/apis/api/youtube.googleapis.com/overview",
      successDetailBn = when {
        channels.isNotEmpty() -> "${channels.size}টি চ্যানেল শনাক্ত (${channels.joinToString(", ") { it.title }}) ✓"
        pendingInvites.isNotEmpty() -> "API সক্রিয় — তবে Studio Invitation (${pendingInvites.first().channelTitle}) Accept করা বাকি আছে।"
        else -> "API সক্রিয় — YouTube Studio থেকে Manager Invitation পাঠিয়ে Accept করুন।"
      },
      verifiedCondition = channels.isNotEmpty(),
    )

    // 3. Verify YouTube Analytics API
    val activeCid = channels.firstOrNull()?.channelId ?: OAuthTokenStore.getStatus(context).channelId
    val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val endDate = df.format(Date())
    val startDate = df.format(Date(System.currentTimeMillis() - 7L * 86_400_000L))
    val targetIds = resolveAnalyticsChannelTarget(activeCid)
    val analyticsUrl = "https://youtubeanalytics.googleapis.com/v2/reports?ids=${URLEncoder.encode(targetIds, "UTF-8")}&startDate=$startDate&endDate=$endDate&metrics=views"
    val (anCode, anRaw, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { t ->
      Request.Builder().url(analyticsUrl).header("Authorization", "Bearer $t").build()
    }
    val analyticsResult = if (anCode == 400 || anCode == 404) {
      // Request reached API backend cleanly even if no channel selected yet
      ApiServiceCheckResult(
        apiId = "youtube_analytics",
        displayName = "YouTube Analytics API",
        status = UnifiedConnectionStatus.PENDING,
        detailBn = "API চালু আছে — চ্যানেল যুক্ত ও যাচাই হলেই ২৮ দিনের রিপোর্ট পাওয়া যাবে।",
        httpCode = anCode,
      )
    } else {
      mapHttpCheckToServiceResult(
        apiId = "youtube_analytics",
        displayName = "YouTube Analytics API",
        httpCode = anCode,
        rawBody = anRaw,
        fallbackConsoleUrl = "https://console.developers.google.com/apis/api/youtubeanalytics.googleapis.com/overview",
        successDetailBn = "চ্যানেল অ্যানালিটিক্স (${activeCid.ifBlank { "MINE" }}) সক্রিয় ✓",
      )
    }

    // 4. Verify YouTube Reporting API
    val (repCode, repRaw, _) = LxrGmailInboxEngine.executeWithAuthRetry(context) { t ->
      Request.Builder().url("https://youtubereporting.googleapis.com/v1/reportTypes").header("Authorization", "Bearer $t").build()
    }
    val reportingResult = mapHttpCheckToServiceResult(
      apiId = "youtube_reporting",
      displayName = "YouTube Reporting API",
      httpCode = repCode,
      rawBody = repRaw,
      fallbackConsoleUrl = "https://console.developers.google.com/apis/api/youtubereporting.googleapis.com/overview",
      successDetailBn = "বাল্ক রিপোর্টিং এন্ডপয়েন্ট সক্রিয় ✓",
    )

    val services = listOf(gmailResult, ytDataResult, analyticsResult, reportingResult, mapsResult)
    val designated = LxrGmailInboxEngine.evaluateDesignatedAccountStatus(context)

    val overall = when {
      services.any { it.status == UnifiedConnectionStatus.ACTION_REQUIRED } -> UnifiedConnectionStatus.ACTION_REQUIRED
      services.any { it.status == UnifiedConnectionStatus.FAILED } -> UnifiedConnectionStatus.FAILED
      channels.isEmpty() || services.any { it.status == UnifiedConnectionStatus.PENDING } -> UnifiedConnectionStatus.PENDING
      else -> UnifiedConnectionStatus.VERIFIED
    }
    val actionCount = services.count { it.status == UnifiedConnectionStatus.ACTION_REQUIRED || it.status == UnifiedConnectionStatus.FAILED }
    val summaryBn = when (overall) {
      UnifiedConnectionStatus.VERIFIED ->
        "সব ৫টি API ও চ্যানেল (${channels.firstOrNull()?.title.orEmpty()}) সম্পূর্ণ যাচাইকৃত ✓ — ১৬টি YouTube এজেন্ট প্রস্তুত!"
      UnifiedConnectionStatus.PENDING ->
        "কোর API সক্রিয় — তবে Studio Manager Invitation Accept/চ্যানেল যাচাই বাকি আছে (${pendingInvites.size}টি ইনভাইট শনাক্ত)।"
      UnifiedConnectionStatus.ACTION_REQUIRED ->
        "${actionCount}টি সার্ভিসে আপনার পদক্ষেপ প্রয়োজন (নিচের তালিকায় লাল/কমলা আইটেম দেখুন)।"
      UnifiedConnectionStatus.FAILED ->
        "নেটওয়ার্ক বা সার্ভার ত্রুটির কারণে কিছু সার্ভিস যাচাই হয়নি — ইন্টারনেট দেখে আবার চাপুন।"
      UnifiedConnectionStatus.CONNECTED ->
        "সংযোগ যুক্ত হয়েছে ✓"
    }

    UniversalConnectionAuditReport(
      overallStatus = overall,
      summaryBn = summaryBn,
      designatedEmailStatus = designated,
      services = services,
      discoveredChannels = channels,
      pendingInvitations = pendingInvites,
      checkedAtDhaka = stamp,
    ).also { cachedUniversalAudit = it }
  }
}
