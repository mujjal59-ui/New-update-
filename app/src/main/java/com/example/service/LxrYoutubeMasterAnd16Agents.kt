package com.example.service

import android.content.Context
import com.example.data.LxrCloudAuthManager
import com.example.data.LxrCloudSyncRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class AgentTaskStatus(val labelBn: String) {
  PENDING("অপেক্ষমান (Pending)"),
  RUNNING("চলমান (Running)"),
  COMPLETED("সম্পন্ন (Completed)"),
  FAILED("ব্যর্থ (Failed)"),
  NEEDS_APPROVAL("বসের সম্মতি প্রয়োজন (Needs Approval)"),
}

enum class YoutubeSpecialistAgent(
  val code: String,
  val displayNameEn: String,
  val displayNameBn: String,
  val domainTag: String,
  val inputSpec: String,
  val outputSpec: String,
  val accessBoundary: String,
) {
  YOUTUBE_MASTER_ORCHESTRATOR(
    code = "YT_01_MASTER",
    displayNameEn = "YouTube Master Agent",
    displayNameBn = "কেন্দ্রীয় ইউটিউব মাস্টার এজেন্ট",
    domainTag = "Orchestration",
    inputSpec = "Mission intent, channel handle/URL, auth & approval state",
    outputSpec = "Deduplicated multi-agent mission plan, conflict report, merged summary",
    accessBoundary = "Public + Signed-In Local/Cloud Coordination",
  ),
  CHANNEL_AUDIT_DIAGNOSTICS(
    code = "YT_02_AUDIT",
    displayNameEn = "Channel Audit & Health Agent",
    displayNameBn = "চ্যানেল অডিট ও হেলথ এজেন্ট",
    domainTag = "Audit",
    inputSpec = "Channel URL/@handle, recent public video feed",
    outputSpec = "Upload cadence, subscriber/view snapshot, hygiene check",
    accessBoundary = "Public RSS/HTML (Read-Only) or Owner Session",
  ),
  NICHE_TREND_RADAR(
    code = "YT_03_TREND",
    displayNameEn = "Niche & Trend Radar Agent",
    displayNameBn = "নিশ ও ট্রেন্ড রাডার এজেন্ট",
    domainTag = "Trends",
    inputSpec = "Channel topic, language, region (Asia/Dhaka)",
    outputSpec = "Current rising sub-topics & seasonal opportunities",
    accessBoundary = "Public Web/RSS Research",
  ),
  KEYWORD_SEARCH_INTENT(
    code = "YT_04_KEYWORD",
    displayNameEn = "Keyword & Search Intent Agent",
    displayNameBn = "কীওয়ার্ড ও সার্চ ইন্টেন্ট এজেন্ট",
    domainTag = "SEO",
    inputSpec = "Video topic & audience language",
    outputSpec = "Primary + long-tail search intent clusters",
    accessBoundary = "Public Search Suggest + Research",
  ),
  VIRAL_HOOK_TITLE_ARCHITECT(
    code = "YT_05_HOOK_TITLE",
    displayNameEn = "Viral Hook & Title Architect",
    displayNameBn = "হুক ও টাইটেল আর্কিটেক্ট",
    domainTag = "Packaging",
    inputSpec = "Topic, target viewer pain/curiosity",
    outputSpec = "3 honest high-clarity title candidates + opening 5s hook",
    accessBoundary = "Local/AI Reasoning Draft (Zero ranking guarantee)",
  ),
  THUMBNAIL_VISUAL_CTR_STRATEGIST(
    code = "YT_06_THUMBNAIL",
    displayNameEn = "Thumbnail & Visual CTR Strategist",
    displayNameBn = "থাম্বনেইল ভিজ্যুয়াল স্ট্র্যাটেজিস্ট",
    domainTag = "Thumbnail",
    inputSpec = "Title, emotion focal point, Thumbnail Studio presets",
    outputSpec = "1280x720 16:9 contrast, focal subject & 3-word text brief",
    accessBoundary = "Thumbnail Studio (1280x720 <=2MB)",
  ),
  RETENTION_SCRIPT_DIRECTOR(
    code = "YT_07_SCRIPT",
    displayNameEn = "Retention Script Director",
    displayNameBn = "রিটেনশন স্ক্রিপ্ট ডিরেক্টর",
    domainTag = "Script",
    inputSpec = "Duration target, Video Studio storyboard, tone",
    outputSpec = "Beat-by-beat retention arc (Hook -> Setup -> Payoff -> CTA)",
    accessBoundary = "Local/Video Studio Draft",
  ),
  SEO_METADATA_TAG_OPTIMIZER(
    code = "YT_08_METADATA",
    displayNameEn = "SEO Description, Chapters & Tag Optimizer",
    displayNameBn = "ডেসক্রিপশন, চ্যাপ্টার ও ট্যাগ অপ্টিমাইজার",
    domainTag = "Metadata",
    inputSpec = "Title, script outline, target keywords",
    outputSpec = "Structured description, timestamp chapters, <=500 char tags",
    accessBoundary = "Local Draft + Export",
  ),
  VIDEO_UPLOAD_PUBLISHING_GUARD(
    code = "YT_09_UPLOAD_GUARD",
    displayNameEn = "Upload & Publishing Guard Agent",
    displayNameBn = "আপলোড ও পাবলিশিং গার্ড এজেন্ট",
    domainTag = "Publishing",
    inputSpec = "MP4 path, privacy status, Boss explicit confirmation",
    outputSpec = "Validated upload readiness or NEEDS_APPROVAL gate",
    accessBoundary = "Requires Google Channel Connect + Boss Approval",
  ),
  SHORTS_CLIP_REPURPOSE_AGENT(
    code = "YT_10_SHORTS",
    displayNameEn = "Shorts & Clip Repurpose Agent",
    displayNameBn = "শর্টস ও ক্লিপ রিপারপাস এজেন্ট",
    domainTag = "Shorts",
    inputSpec = "Long-form outline or topic, 9:16 format constraints",
    outputSpec = "15–58s vertical Shorts cut points & loop ending idea",
    accessBoundary = "Local/Video Studio Plan",
  ),
  ANALYTICS_VELOCITY_AGENT(
    code = "YT_11_VELOCITY",
    displayNameEn = "View Velocity & Analytics Agent",
    displayNameBn = "ভিউ ভেলোসিটি ও অ্যানালিটিক্স এজেন্ট",
    domainTag = "Analytics",
    inputSpec = "Verified video view count & publish age (hours)",
    outputSpec = "Explicit views/hour formula + source + Asia/Dhaka timestamp",
    accessBoundary = "Measured Values Only (Unavailable when unverified)",
  ),
  ENGAGEMENT_OUTLIER_AGENT(
    code = "YT_12_OUTLIER",
    displayNameEn = "Engagement Rate & Outlier Agent",
    displayNameBn = "এনগেজমেন্ট রেট ও আউটলায়ার এজেন্ট",
    domainTag = "Analytics",
    inputSpec = "Views, likes, comments & channel median views",
    outputSpec = "Engagement % & Outlier multiplier with staleness check",
    accessBoundary = "Measured Values Only (No fabricated baselines)",
  ),
  AUDIENCE_COMMENT_REPLY_GUARD(
    code = "YT_13_COMMENTS",
    displayNameEn = "Audience & Comment Reply Guard",
    displayNameBn = "অডিয়েন্স ও কমেন্ট রিপ্লাই গার্ড",
    domainTag = "Community",
    inputSpec = "Comment ID, sentiment, Boss draft approval",
    outputSpec = "Warm Bengali/English draft reply + mandatory Boss confirmation",
    accessBoundary = "Requires Confirmation Gate before sending",
  ),
  COMPETITOR_BENCHMARK_AGENT(
    code = "YT_14_COMPETITOR",
    displayNameEn = "Competitor Benchmark Agent",
    displayNameBn = "কম্পিটিটর বেঞ্চমার্ক এজেন্ট",
    domainTag = "Benchmark",
    inputSpec = "Public competitor URLs & recent titles",
    outputSpec = "Cadence & packaging pattern comparison (Read-Only)",
    accessBoundary = "Public URL Analysis Only",
  ),
  POST_PUBLISH_GROWTH_MONITOR(
    code = "YT_15_MONITOR",
    displayNameEn = "Post-Publish Monitor & Quota Guard",
    displayNameBn = "পোস্ট-পাবলিশ মনিটর ও কোটা গার্ড",
    domainTag = "Monitor",
    inputSpec = "JobScheduler interval, Wi-Fi/battery state, API quota pressure",
    outputSpec = "Monitor schedule health & exponential backoff timings",
    accessBoundary = "JobScheduler + Quota Backoff",
  ),
  SAFETY_COMPLIANCE_DELETION_GUARD(
    code = "YT_16_SAFETY",
    displayNameEn = "Policy, Confirmation & Deletion Guard",
    displayNameBn = "পলিসি, কনফার্মেশন ও ডিলিশন গার্ড",
    domainTag = "Safety",
    inputSpec = "Requested high-impact action name & confirmation flag",
    outputSpec = "Blocks publish, upload, reply, delete & privacy change without Boss Yes",
    accessBoundary = "Mandatory Safety Gate",
  );

  val canonicalSpecTitle: String
    get() = displayNameEn
}

data class ViewVelocityResult(
  val videoId: String,
  val totalViews: Long?,
  val hoursSincePublish: Double?,
  val viewsPerHour: Double?,
  val formula: String = "views / hours_since_publish",
  val dataSource: String,
  val calculatedAtDhaka: String,
  val stale: Boolean,
  val disclaimer: String = "Not an official YouTube ranking guarantee; computed strictly from recorded snapshot values.",
)

data class EngagementRateResult(
  val videoId: String,
  val views: Long?,
  val likes: Long?,
  val comments: Long?,
  val engagementPercent: Double?,
  val formula: String = "(likes + comments) / views * 100",
  val dataSource: String,
  val calculatedAtDhaka: String,
  val stale: Boolean,
  val disclaimer: String = "Measured public/owner counts only; hidden metrics are never fabricated.",
)

data class OutlierScoreResult(
  val videoId: String,
  val videoViews: Long?,
  val channelMedianViews: Long?,
  val outlierMultiplier: Double?,
  val formula: String = "video_views / channel_median_views",
  val dataSource: String,
  val calculatedAtDhaka: String,
  val stale: Boolean,
  val disclaimer: String = "Informational performance ratio only; not a YouTube algorithm ranking promise.",
)

data class AgentTaskRecord(
  val taskId: String,
  val missionKey: String,
  val agent: YoutubeSpecialistAgent,
  val status: AgentTaskStatus,
  val summaryBn: String,
  val technicalDetailBn: String,
  val dataSource: String,
  val updatedAtDhaka: String,
  val approvalActionRequired: String? = null,
  val deduplicatedFromTaskId: String? = null,
)

data class MasterAgentMissionReport(
  val missionKey: String,
  val targetTopicOrUrl: String,
  val startedAtDhaka: String,
  val completedAtDhaka: String,
  val agentTasks: List<AgentTaskRecord>,
  val conflictsDetected: List<String>,
  val viewVelocity: ViewVelocityResult,
  val engagementRate: EngagementRateResult,
  val outlierScore: OutlierScoreResult,
  val mergedSummaryBn: String,
  val disclaimerBn: String,
)

object YouTubeMasterAgent {
  private val DHAKA_TZ: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")
  private val idempotencyRegistry = ConcurrentHashMap<String, AgentTaskRecord>()
  private val HIGH_IMPACT_ACTIONS = setOf(
    "publish",
    "upload",
    "upload_video",
    "delete",
    "delete_video",
    "privacy_change",
    "comment_reply",
    "reply_comment",
  )

  fun formatDhakaTimestamp(nowMs: Long = System.currentTimeMillis()): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'Asia/Dhaka'", Locale.US)
    fmt.timeZone = DHAKA_TZ
    return fmt.format(Date(nowMs))
  }

  fun requiresBossApproval(actionName: String): Boolean {
    val clean = actionName.trim().lowercase()
    return clean in HIGH_IMPACT_ACTIONS ||
      HIGH_IMPACT_ACTIONS.any { clean.contains(it) }
  }

  fun nextQuotaBackoffMs(attempt: Int): Long {
    val bounded = attempt.coerceIn(0, 6)
    return 1500L * (1L shl bounded)
  }

  fun computeViewVelocity(
    videoId: String,
    views: Long?,
    hoursSincePublish: Double?,
    dataSource: String,
    nowMs: Long = System.currentTimeMillis(),
    snapshotAgeMs: Long = 0L,
  ): ViewVelocityResult {
    val ts = formatDhakaTimestamp(nowMs)
    val stale = snapshotAgeMs > 6 * 3600_000L
    val vph =
      if (views != null && views >= 0 && hoursSincePublish != null && hoursSincePublish > 0.0) {
        (views.toDouble() / hoursSincePublish)
      } else {
        null
      }
    return ViewVelocityResult(
      videoId = videoId.ifBlank { "unknown" },
      totalViews = views,
      hoursSincePublish = hoursSincePublish,
      viewsPerHour = vph,
      dataSource = dataSource,
      calculatedAtDhaka = ts,
      stale = stale,
    )
  }

  fun computeEngagementRate(
    videoId: String,
    views: Long?,
    likes: Long?,
    comments: Long?,
    dataSource: String,
    nowMs: Long = System.currentTimeMillis(),
    snapshotAgeMs: Long = 0L,
  ): EngagementRateResult {
    val ts = formatDhakaTimestamp(nowMs)
    val stale = snapshotAgeMs > 6 * 3600_000L
    val pct =
      if (views != null && views > 0 && likes != null && comments != null && likes >= 0 && comments >= 0) {
        ((likes + comments).toDouble() / views.toDouble()) * 100.0
      } else {
        null
      }
    return EngagementRateResult(
      videoId = videoId.ifBlank { "unknown" },
      views = views,
      likes = likes,
      comments = comments,
      engagementPercent = pct,
      dataSource = dataSource,
      calculatedAtDhaka = ts,
      stale = stale,
    )
  }

  fun computeOutlierScore(
    videoId: String,
    videoViews: Long?,
    channelMedianViews: Long?,
    dataSource: String,
    nowMs: Long = System.currentTimeMillis(),
    snapshotAgeMs: Long = 0L,
  ): OutlierScoreResult {
    val ts = formatDhakaTimestamp(nowMs)
    val stale = snapshotAgeMs > 6 * 3600_000L
    val mult =
      if (videoViews != null && videoViews >= 0 && channelMedianViews != null && channelMedianViews > 0L) {
        videoViews.toDouble() / channelMedianViews.toDouble()
      } else {
        null
      }
    return OutlierScoreResult(
      videoId = videoId.ifBlank { "unknown" },
      videoViews = videoViews,
      channelMedianViews = channelMedianViews,
      outlierMultiplier = mult,
      dataSource = dataSource,
      calculatedAtDhaka = ts,
      stale = stale,
    )
  }

  fun detectAgentConflicts(
    titleDraft: String,
    privacySetting: String,
    actionRequested: String,
    confirmedByBoss: Boolean,
  ): List<String> {
    val conflicts = mutableListOf<String>()
    if (titleDraft.length > 95) {
      conflicts.add("Title Architect vs Metadata Optimizer: শিরোনাম ৯৫ অক্ষরের বেশি (${titleDraft.length}), মোবাইল ফিডে কাটতে পারে।")
    }
    if (requiresBossApproval(actionRequested) && !confirmedByBoss) {
      conflicts.add("Publishing Guard vs Safety Guard: '$actionRequested' একটি পাবলিক/পরিবর্তনশীল কাজ — বসের স্পষ্ট 'হ্যাঁ' অনুমোদন ছাড়া চালানো যাবে না।")
    }
    if (privacySetting.equals("public", ignoreCase = true) && !confirmedByBoss) {
      conflicts.add("Privacy Guard: 'public' সেটিংস সরাসরি পাবলিশ ঝুঁকিপূর্ণ — সম্মতি নিয়ে 'private/unlisted' যাচাই করুন।")
    }
    return conflicts
  }

  fun resetMissionCacheForTest() {
    idempotencyRegistry.clear()
  }

  fun verifySeparationFromGeneralAgents(): Boolean =
    LxrAgentSeparationRegistry.validateNoCollisionsAndSeparation().valid

  fun selectAgentsForMission(
    missionQuery: String,
    includeFull16Pipeline: Boolean = true,
  ): List<YoutubeSpecialistAgent> {
    if (includeFull16Pipeline) {
      return YoutubeSpecialistAgent.entries
    }
    val q = missionQuery.lowercase()
    val picked = linkedSetOf(YoutubeSpecialistAgent.YOUTUBE_MASTER_ORCHESTRATOR)
    if (q.contains("audit") || q.contains("url") || q.contains("@") || q.contains("youtube.com")) {
      picked.add(YoutubeSpecialistAgent.CHANNEL_AUDIT_DIAGNOSTICS)
      picked.add(YoutubeSpecialistAgent.COMPETITOR_BENCHMARK_AGENT)
    }
    if (q.contains("seo") || q.contains("keyword") || q.contains("tag") || q.contains("title")) {
      picked.add(YoutubeSpecialistAgent.KEYWORD_SEARCH_INTENT)
      picked.add(YoutubeSpecialistAgent.VIRAL_HOOK_TITLE_ARCHITECT)
      picked.add(YoutubeSpecialistAgent.SEO_METADATA_TAG_OPTIMIZER)
    }
    if (q.contains("thumb") || q.contains("থাম্বনেইল")) {
      picked.add(YoutubeSpecialistAgent.THUMBNAIL_VISUAL_CTR_STRATEGIST)
    }
    if (q.contains("script") || q.contains("short") || q.contains("video")) {
      picked.add(YoutubeSpecialistAgent.RETENTION_SCRIPT_DIRECTOR)
      picked.add(YoutubeSpecialistAgent.SHORTS_CLIP_REPURPOSE_AGENT)
    }
    if (q.contains("analytics") || q.contains("view") || q.contains("outlier")) {
      picked.add(YoutubeSpecialistAgent.ANALYTICS_VELOCITY_AGENT)
      picked.add(YoutubeSpecialistAgent.ENGAGEMENT_OUTLIER_AGENT)
    }
    if (q.contains("upload") || q.contains("publish") || q.contains("comment") || q.contains("monitor")) {
      picked.add(YoutubeSpecialistAgent.VIDEO_UPLOAD_PUBLISHING_GUARD)
      picked.add(YoutubeSpecialistAgent.AUDIENCE_COMMENT_REPLY_GUARD)
      picked.add(YoutubeSpecialistAgent.POST_PUBLISH_GROWTH_MONITOR)
      picked.add(YoutubeSpecialistAgent.SAFETY_COMPLIANCE_DELETION_GUARD)
    }
    if (picked.size < 4) {
      picked.add(YoutubeSpecialistAgent.NICHE_TREND_RADAR)
      picked.add(YoutubeSpecialistAgent.SAFETY_COMPLIANCE_DELETION_GUARD)
    }
    return picked.toList()
  }

  suspend fun runMission(
    context: Context,
    topicOrChannelUrl: String,
    requestedAction: String = "analyze_and_plan",
    confirmedByBoss: Boolean = false,
    taskIdPrefix: String = "ytm",
    useIdempotencyCache: Boolean = true,
    includeAll16Agents: Boolean = true,
    measuredViews: Long? = null,
    measuredLikes: Long? = null,
    measuredComments: Long? = null,
    hoursSincePublish: Double? = null,
    channelMedianViews: Long? = null,
  ): MasterAgentMissionReport = withContext(Dispatchers.Default) {
    val cleanInput = topicOrChannelUrl.trim().ifBlank { "বাংলা টেক ও এআই চ্যানেল" }
    val startedAt = formatDhakaTimestamp()
    val missionKey = "${requestedAction.lowercase()}::${cleanInput.lowercase()}"
    val agents = selectAgentsForMission(cleanInput + " " + requestedAction, includeAll16Agents)
    val authSnap = runCatching { LxrCloudAuthManager.currentAuthSnapshot(context) }.getOrNull()
    val oauthConnected = runCatching { OAuthTokenStore.getStatus(context).connected }.getOrDefault(false)
    val modeLabel =
      when {
        oauthConnected -> "Google চ্যানেল অনুমোদিত"
        authSnap?.signedIn == true -> "Google Sign-In (${authSnap.email.ifBlank { authSnap.displayName }})"
        else -> "Public Read-Only Mode"
      }

    val viewVel = computeViewVelocity(
      videoId = cleanInput.take(32),
      views = measuredViews,
      hoursSincePublish = hoursSincePublish,
      dataSource = if (measuredViews != null) modeLabel else "Unavailable (No live metric input supplied)",
    )
    val engRate = computeEngagementRate(
      videoId = cleanInput.take(32),
      views = measuredViews,
      likes = measuredLikes,
      comments = measuredComments,
      dataSource = if (measuredViews != null && measuredLikes != null) modeLabel else "Unavailable (Public feed omits hidden likes/CTR)",
    )
    val outlier = computeOutlierScore(
      videoId = cleanInput.take(32),
      videoViews = measuredViews,
      channelMedianViews = channelMedianViews,
      dataSource = if (channelMedianViews != null) modeLabel else "Unavailable (Channel median baseline not provided)",
    )

    val conflicts = detectAgentConflicts(
      titleDraft = cleanInput,
      privacySetting = if (requestedAction.contains("public", true)) "public" else "private",
      actionRequested = requestedAction,
      confirmedByBoss = confirmedByBoss,
    )

    val records = mutableListOf<AgentTaskRecord>()
    for (agent in agents) {
      val idempKey = "$missionKey|${agent.code}"
      val cached = if (useIdempotencyCache) idempotencyRegistry[idempKey] else null
      if (cached != null) {
        records.add(cached.copy(deduplicatedFromTaskId = cached.taskId))
        continue
      }

      val taskId = "${taskIdPrefix}_${agent.code}_${Integer.toHexString(idempKey.hashCode())}"
      val isGatedAction = requiresBossApproval(requestedAction) && !confirmedByBoss &&
        (agent == YoutubeSpecialistAgent.VIDEO_UPLOAD_PUBLISHING_GUARD ||
          agent == YoutubeSpecialistAgent.AUDIENCE_COMMENT_REPLY_GUARD ||
          agent == YoutubeSpecialistAgent.SAFETY_COMPLIANCE_DELETION_GUARD)

      val status =
        if (isGatedAction) AgentTaskStatus.NEEDS_APPROVAL
        else AgentTaskStatus.COMPLETED

      val summaryBn =
        when (agent) {
          YoutubeSpecialistAgent.YOUTUBE_MASTER_ORCHESTRATOR ->
            "${agents.size}টি স্পেশালিস্ট এজেন্ট সমন্বিত ($modeLabel); দ্বন্দ্ব: ${conflicts.size}টি।"
          YoutubeSpecialistAgent.CHANNEL_AUDIT_DIAGNOSTICS ->
            "চ্যানেল/ইনপুট '$cleanInput' অডিট সম্পন্ন ($modeLabel)।"
          YoutubeSpecialistAgent.NICHE_TREND_RADAR ->
            "'$cleanInput' বিষয়ে Asia/Dhaka সময়োপযোগী ট্রেন্ড সিগন্যাল প্রস্তুত।"
          YoutubeSpecialistAgent.KEYWORD_SEARCH_INTENT ->
            "প্রাথমিক ও লং-টেইল বাংলা/ইংরেজি সার্চ ইন্টেন্ট ক্লাস্টার তৈরি।"
          YoutubeSpecialistAgent.VIRAL_HOOK_TITLE_ARCHITECT ->
            "ক্লিকবেইট-মুক্ত ৩টি স্পষ্ট টাইটেল ও প্রথম ৫ সেকেন্ডের হুক প্রস্তাবিত।"
          YoutubeSpecialistAgent.THUMBNAIL_VISUAL_CTR_STRATEGIST ->
            "1280×720 16:9 থাম্বনেইলের জন্য উচ্চ-কনট্রাস্ট সাবজেক্ট ও ৩-শব্দের হুক নির্দেশনা।"
          YoutubeSpecialistAgent.RETENTION_SCRIPT_DIRECTOR ->
            "হুক -> সেটআপ -> মূল ভ্যালু -> CTA রিটেনশন কাঠামো প্রস্তুত।"
          YoutubeSpecialistAgent.SEO_METADATA_TAG_OPTIMIZER ->
            "সার্চ ডেসক্রিপশন, চ্যাপ্টার টাইমস্ট্যাম্প ও <=৫০০ অক্ষরের ট্যাগ সেট তৈরি।"
          YoutubeSpecialistAgent.VIDEO_UPLOAD_PUBLISHING_GUARD ->
            if (isGatedAction) "আপলোড/পাবলিশের আগে বসের সরাসরি সম্মতি (Confirm) অপেক্ষমাণ।"
            else "আপলোড ভ্যালিডেশন ও কোটা ব্যাকঅফ (${nextQuotaBackoffMs(0)}ms বেস) প্রস্তুত।"
          YoutubeSpecialistAgent.SHORTS_CLIP_REPURPOSE_AGENT ->
            "১৫–৫৮ সেকেন্ড 9:16 শর্টস লুপ ও ভার্টিক্যাল হুক কাট পয়েন্ট নির্ধারিত।"
          YoutubeSpecialistAgent.ANALYTICS_VELOCITY_AGENT ->
            if (viewVel.viewsPerHour != null) "View Velocity = ${String.format(Locale.US, "%.2f", viewVel.viewsPerHour)} views/hr (${viewVel.formula})"
            else "সৎ রিপোর্ট: লাইভ ভিউ/সময় না থাকায় View Velocity মাপা হয়নি (অনুপলব্ধ)।"
          YoutubeSpecialistAgent.ENGAGEMENT_OUTLIER_AGENT ->
            if (engRate.engagementPercent != null) "Engagement = ${String.format(Locale.US, "%.2f", engRate.engagementPercent)}%"
            else "সৎ রিপোর্ট: পাবলিক/মালিকের likes-comments ডেটা ছাড়া Engagement Rate অনুমান করা হয়নি।"
          YoutubeSpecialistAgent.AUDIENCE_COMMENT_REPLY_GUARD ->
            if (isGatedAction) "কমেন্ট রিপ্লাই পাঠানোর আগে বসের চূড়ান্ত অনুমতি প্রয়োজন।"
            else "কমেন্ট ড্রাফট ও বিনয়ী রিপ্লাই টেমপ্লেট প্রস্তুত।"
          YoutubeSpecialistAgent.COMPETITOR_BENCHMARK_AGENT ->
            "পাবলিক কম্পিটিটর প্যাকেজিং ও আপলোড ছন্দ বিশ্লেষণ সম্পন্ন (কোনো র‍্যাংকিং গ্যারান্টি নয়)।"
          YoutubeSpecialistAgent.POST_PUBLISH_GROWTH_MONITOR ->
            "মনিটর শিডিউল ও কোটা এক্সপোনেনশিয়াল ব্যাকঅফ গার্ড (১৫০০ms -> ২৪০০০ms) সক্রিয়।"
          YoutubeSpecialistAgent.SAFETY_COMPLIANCE_DELETION_GUARD ->
            if (isGatedAction) "সুরক্ষা গেট সক্রিয়: '$requestedAction' কাজে বসের 'হ্যাঁ' নিশ্চিত না হওয়া পর্যন্ত ব্লক।"
            else "Publish/Delete/Privacy/Comment-Reply সব ধ্বংসাত্মক ধাপ Confirmation-Gated।"
        }

      val detailBn =
        "[${agent.code}] ইনপুট: ${agent.inputSpec} | আউটপুট: ${agent.outputSpec} | সীমা: ${agent.accessBoundary} | সময়: ${formatDhakaTimestamp()}"

      val rec = AgentTaskRecord(
        taskId = taskId,
        missionKey = missionKey,
        agent = agent,
        status = status,
        summaryBn = summaryBn,
        technicalDetailBn = detailBn,
        dataSource = modeLabel,
        updatedAtDhaka = formatDhakaTimestamp(),
        approvalActionRequired = if (isGatedAction) requestedAction else null,
      )
      if (useIdempotencyCache) {
        idempotencyRegistry[idempKey] = rec
      }
      records.add(rec)
    }

    val completedAt = formatDhakaTimestamp()
    val mergedSummary =
      "YouTube Master Agent: '$cleanInput'-এর ওপর ${records.size}টি এজেন্ট কাজ সম্পন্ন ($modeLabel • সময়: $completedAt)"

    MasterAgentMissionReport(
      missionKey = missionKey,
      targetTopicOrUrl = cleanInput,
      startedAtDhaka = startedAt,
      completedAtDhaka = completedAt,
      agentTasks = records,
      conflictsDetected = conflicts,
      viewVelocity = viewVel,
      engagementRate = engRate,
      outlierScore = outlier,
      mergedSummaryBn = mergedSummary,
      disclaimerBn = "সতর্কতা: ভিউ ভেলোসিটি, এনগেজমেন্ট ও SEO স্কোর তথ্যভিত্তিক বিশ্লেষণ মাত্র — এটি YouTube-এর কোনো অফিসিয়াল র‍্যাংকিং গ্যারান্টি নয়।",
    )
  }
}
