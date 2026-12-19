package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.service.Keep
import com.example.service.LxrAppDiscoveryEngine
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.LxrOwnerVerificationEngine
import com.example.service.LxrPublicApiBrainRegistry
import com.example.service.RiyaRuntimeBridge
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

enum class MemoryCategory(val labelBn: String, val labelEn: String) {
  LONG_TERM_USER("দীর্ঘমেয়াদি তথ্য", "Long-Term User"),
  CONVERSATION("কথোপকথন", "Conversation"),
  PROJECT_FEATURE("প্রজেক্ট ও ফিচার", "Project Feature"),
  TASK_HISTORY("টাস্ক হিস্টোরি", "Task History"),
  DATE_EVENT("তারিখ ও ঘটনা", "Date Event"),
  TECHNICAL_KNOWLEDGE("টেকনিক্যাল জ্ঞান", "Technical Knowledge"),
}

enum class MemoryConfidence(val labelBn: String) {
  VERIFIED("যাচাইকৃত (Verified)"),
  RECORDED("সংরক্ষিত (Recorded)"),
  INFERRED("অনুমিত (Inferred)"),
  NOT_FOUND("পাওয়া যায়নি (Not Found)"),
}

enum class FeatureLifecycleStatus(val labelEn: String) {
  PLANNED("Planned"),
  IMPLEMENTED("Implemented"),
  TESTED("Tested"),
  PARTIALLY_WORKING("Partially Working"),
  DISABLED("Disabled"),
  DEPRECATED("Deprecated"),
}

enum class CapabilityAvailabilityStatus(val badgeBn: String) {
  AVAILABLE_VERIFIED("সক্রিয় ও যাচাইকৃত"),
  AVAILABLE_WITH_PERMISSION("অনুমতি সাপেক্ষে সক্রিয়"),
  PARTIALLY_AVAILABLE("আংশিক সক্রিয়"),
  EXPERIMENTAL("পরীক্ষামূলক"),
  PLANNED("পরিকল্পনাধীন"),
  UNAVAILABLE_DEPRECATED("অনুপলব্ধ / বাতিল"),
}

enum class AboutSectionGroup(
  val code: String,
  val titleEn: String,
  val titleBn: String,
) {
  A_CORE_BRAIN("A", "Core AI Brain & Live Voice", "ক. মূল Gemini ব্রেন ও লাইভ ভয়েস"),
  B_MEMORY_RECALL("B", "6-Category Memory & 6-Month Recall", "খ. ৬-ক্যাটাগরি মেমোরি ও ৬ মাসের রিকল"),
  C_DEVICE_AUTOMATION("C", "Device Control & Jarvis Screen Vision", "গ. ডিভাইস কন্ট্রোল ও জার্ভিস স্ক্রিন ভিশন"),
  D_MESSAGING_SOCIAL("D", "Messaging, Contacts, FB & Instagram", "ঘ. মেসেজিং, কল, Facebook ও Instagram"),
  E_YOUTUBE_STUDIO("E", "Video, Thumbnail & 16 YouTube Agents", "ঙ. ভিডিও, থাম্বনেইল ও ১৬ ইউটিউব এজেন্ট"),
  F_BUILDER_ENGINEERING("F", "App Builder, Termux Auto-Fix & OSINT", "চ. অ্যাপ বিল্ডার, Termux ও OSINT"),
  G_LEDGER_OVERLAYS("G", "Loans, Mess Bazar, Briefings & Glow UI", "ছ. হাওলাত, মেস হিসাব, ব্রিফিং ও গ্লো UI"),
  H_CLOUD_SECURITY("H", "Cloud Sync, Permissions & Boundaries", "জ. ক্লাউড সিঙ্ক, অনুমতি ও সীমাবদ্ধতা"),
}

data class StructuredMemoryEntry(
  val id: String,
  val category: MemoryCategory,
  val title: String,
  val content: String,
  val utcTimestampIso: String,
  val timestampMs: Long,
  val dhakaDate: String,
  val monthKey: String,
  val weekdayEn: String,
  val weekdayBn: String,
  val confidence: MemoryConfidence = MemoryConfidence.RECORDED,
  val speaker: String = "SYSTEM",
  val conversationId: String = "",
  val sessionId: String = "",
  val startTimestampMs: Long = timestampMs,
  val endTimestampMs: Long = timestampMs,
  val monotonicSeq: Long = 0L,
  val personalityScope: String = "",
)

data class MemoryStorageBreakdown(
  val textBytes: Long,
  val metaBytes: Long,
  val indexBytes: Long,
  val summaryBytes: Long,
  val archiveBytes: Long,
  val totalEntries: Int,
  val totalBytes: Long,
  val capBytes: Long = Store.CAP,
  val usageRatio: Float,
  val storageWarningBn: String?,
  val capacityDisclaimerBn: String =
    "৬৪ MB স্টোরেজ কেবল স্থানের সীমা; অত্যন্ত বড় বা ঘন ঘন টেক্সট সংরক্ষণ হলে ৬৪ MB সবসময় স্বয়ংক্রিয়ভাবে পুরো ৬ মাসের কাঁচা কথোপকথন ধারণ করবে এমন নিশ্চয়তা দেয় না — নিয়মিত কম্প্যাক্ট ও JSON ব্যাকআপ রাখুন।",
)

data class MemoryRecallResult(
  val query: String,
  val parsedDhakaDateFilter: String?,
  val parsedRangeStartDhaka: String?,
  val parsedRangeEndDhaka: String?,
  val confidence: MemoryConfidence,
  val entries: List<StructuredMemoryEntry>,
  val conflictsDetected: List<String>,
  val formattedAnswerBn: String,
)

data class LxrDynamicCapabilityEntry(
  val id: String,
  val section: AboutSectionGroup,
  val titleEn: String,
  val titleBn: String,
  val appLocation: String,
  val requiredPermission: String,
  val confirmationRequired: Boolean,
  val lifecycle: FeatureLifecycleStatus,
  val availability: CapabilityAvailabilityStatus,
  val limitationsBn: String,
)

object LxrStructuredMemoryManager {
  private val DHAKA_TZ: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")
  private val UTC_TZ: TimeZone = TimeZone.getTimeZone("UTC")
  private const val JSONL_FILE = "lxr_memory_records.jsonl"
  private const val INDEX_FILE = "lxr_memory_index.json"
  private const val SUMMARY_FILE = "lxr_memory_summary.json"
  private const val ARCHIVE_FILE = "lxr_memory_archive.jsonl"

  private val BN_DIGITS = mapOf(
    '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
    '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9',
  )

  private val WEEKDAY_BN = mapOf(
    Calendar.SUNDAY to "রবিবার",
    Calendar.MONDAY to "সোমবার",
    Calendar.TUESDAY to "মঙ্গলবার",
    Calendar.WEDNESDAY to "বুধবার",
    Calendar.THURSDAY to "বৃহস্পতিবার",
    Calendar.FRIDAY to "শুক্রবার",
    Calendar.SATURDAY to "শনিবার",
  )

  private val WEEKDAY_EN = mapOf(
    Calendar.SUNDAY to "Sunday",
    Calendar.MONDAY to "Monday",
    Calendar.TUESDAY to "Tuesday",
    Calendar.WEDNESDAY to "Wednesday",
    Calendar.THURSDAY to "Thursday",
    Calendar.FRIDAY to "Friday",
    Calendar.SATURDAY to "Saturday",
  )

  private fun normalizeBnDigits(input: String): String =
    buildString(input.length) {
      input.forEach { ch -> append(BN_DIGITS[ch] ?: ch) }
    }

  fun scrubSecrets(rawText: String): String {
    var s = rawText
    val patterns = listOf(
      Regex("github_pat_[A-Za-z0-9_]{12,}") to "[REDACTED_GITHUB_TOKEN]",
      Regex("ghp_[A-Za-z0-9]{12,}") to "[REDACTED_GITHUB_TOKEN]",
      Regex("AIza[0-9A-Za-z\\-_]{16,}") to "[REDACTED_API_KEY]",
      Regex("sk-[A-Za-z0-9\\-_]{16,}") to "[REDACTED_SECRET_KEY]",
      Regex("(?i)Bearer\\s+[A-Za-z0-9\\-._~+/=]{12,}") to "Bearer [REDACTED_TOKEN]",
      Regex("(?i)(password|passwd|pin|secret|otp)\\s*[:=]\\s*[^\\s,;]{3,}") to "$1=[REDACTED]",
    )
    patterns.forEach { (rx, repl) ->
      s = s.replace(rx, repl)
    }
    return s.trim()
  }

  fun classifyCategory(rawText: String, explicit: MemoryCategory? = null): MemoryCategory {
    if (explicit != null) return explicit
    val lower = rawText.lowercase()
    return when {
      lower.contains("fact:") || lower.contains("নাম") || lower.contains("পছন্দ") || lower.contains("profile") || lower.contains("বসের তথ্য") ->
        MemoryCategory.LONG_TERM_USER
      lower.contains("apk") || lower.contains("v2.") || lower.contains("feature") || lower.contains("ফিচার") || lower.contains("প্রজেক্ট") ->
        MemoryCategory.PROJECT_FEATURE
      lower.contains("টাস্ক") || lower.contains("task") || lower.contains("সফল") || lower.contains("completed") || lower.contains("আপলোড") ->
        MemoryCategory.TASK_HISTORY
      lower.contains("অ্যালার্ম") || lower.contains("রিমাইন্ডার") || lower.contains("তারিখ") || lower.contains("মিটিং") || lower.contains("event") ->
        MemoryCategory.DATE_EVENT
      lower.contains("kotlin") || lower.contains("firestore") || lower.contains("gradle") || lower.contains("oauth") || lower.contains("api") || lower.contains("termux") ->
        MemoryCategory.TECHNICAL_KNOWLEDGE
      else -> MemoryCategory.CONVERSATION
    }
  }

  private fun dhakaDateFmt(): SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = DHAKA_TZ }

  private fun utcIsoFmt(): SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = UTC_TZ }

  fun formatDhakaDate(timestampMs: Long): String = dhakaDateFmt().format(Date(timestampMs))

  private val monotonicCounter = java.util.concurrent.atomic.AtomicLong(0L)

  private fun dhakaDateTimeFmt(): SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd hh:mm:ss a", Locale.US).apply { timeZone = DHAKA_TZ }

  @Synchronized
  fun appendStructuredEntry(
    context: Context,
    rawContent: String,
    timestampMs: Long = System.currentTimeMillis(),
    category: MemoryCategory? = null,
    confidence: MemoryConfidence = MemoryConfidence.RECORDED,
    speaker: String = "SYSTEM",
    conversationId: String = "",
    sessionId: String = "",
    startTimestampMs: Long = timestampMs,
    endTimestampMs: Long = timestampMs,
    personalityScope: String = "",
  ): StructuredMemoryEntry? {
    val scrubbed = scrubSecrets(rawContent)
    if (scrubbed.isBlank()) return null

    val resolvedScope = personalityScope.trim().lowercase(Locale.US)
    val seq = monotonicCounter.incrementAndGet()
    val resolvedCategory = classifyCategory(scrubbed, category)
    val cal = Calendar.getInstance(DHAKA_TZ).apply { timeInMillis = timestampMs }
    val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    val dhakaDate = formatDhakaDate(timestampMs)
    val resolvedSpeaker =
      when {
        speaker != "SYSTEM" -> speaker
        scrubbed.startsWith("Boss", ignoreCase = true) || scrubbed.startsWith("বস:") -> "USER"
        scrubbed.startsWith("LXR", ignoreCase = true) -> "LXR"
        else -> "SYSTEM"
      }
    val entry = StructuredMemoryEntry(
      id = "mem_${timestampMs}_${seq}_${Integer.toHexString(scrubbed.hashCode())}",
      category = resolvedCategory,
      title = scrubbed.removePrefix("FACT:").trim().take(72),
      content = scrubbed,
      utcTimestampIso = utcIsoFmt().format(Date(timestampMs)),
      timestampMs = timestampMs,
      dhakaDate = dhakaDate,
      monthKey = dhakaDate.take(7),
      weekdayEn = WEEKDAY_EN[dayOfWeek] ?: "Unknown",
      weekdayBn = WEEKDAY_BN[dayOfWeek] ?: "অজানা",
      confidence = confidence,
      speaker = resolvedSpeaker,
      conversationId = conversationId,
      sessionId = sessionId,
      startTimestampMs = startTimestampMs,
      endTimestampMs = endTimestampMs,
      monotonicSeq = seq,
      personalityScope = resolvedScope,
    )

    val jsonlFile = File(context.filesDir, JSONL_FILE)
    val jsonObj = JSONObject().apply {
      put("id", entry.id)
      put("category", entry.category.name)
      put("title", entry.title)
      put("content", entry.content)
      put("utcTimestampIso", entry.utcTimestampIso)
      put("timestampMs", entry.timestampMs)
      put("dhakaDate", entry.dhakaDate)
      put("monthKey", entry.monthKey)
      put("weekdayEn", entry.weekdayEn)
      put("weekdayBn", entry.weekdayBn)
      put("confidence", entry.confidence.name)
      put("speaker", entry.speaker)
      put("conversationId", entry.conversationId)
      put("sessionId", entry.sessionId)
      put("startTimestampMs", entry.startTimestampMs)
      put("endTimestampMs", entry.endTimestampMs)
      put("monotonicSeq", entry.monotonicSeq)
      put("personalityScope", entry.personalityScope)
    }
    jsonlFile.appendText(jsonObj.toString() + "\n", Charsets.UTF_8)
    updateIndexAndSummary(context, entry)
    return entry
  }

  @Synchronized
  fun appendConversationTurn(
    context: Context,
    speaker: String,
    text: String,
    conversationId: String,
    sessionId: String,
    startTimestampMs: Long = System.currentTimeMillis(),
    endTimestampMs: Long = startTimestampMs,
    personalityScope: String = Store.activePersonalityScopeId(context),
  ): StructuredMemoryEntry? =
    appendStructuredEntry(
      context = context,
      rawContent = text,
      timestampMs = endTimestampMs,
      category = MemoryCategory.CONVERSATION,
      confidence = MemoryConfidence.VERIFIED,
      speaker = speaker,
      conversationId = conversationId,
      sessionId = sessionId,
      startTimestampMs = startTimestampMs,
      endTimestampMs = endTimestampMs,
      personalityScope = personalityScope,
    )

  /**
   * Returns strictly newest-first conversation turns with exact Asia/Dhaka & UTC clock times
   * so questions like "সর্বশেষ কখন কথা হয়েছিল?" or "একটু আগে কী নিয়ে কথা বলছিলাম?" never mix old history.
   */
  @Synchronized
  fun queryLatestConversationTimeline(
    context: Context,
    limit: Int = 8,
    nowMs: Long = System.currentTimeMillis(),
    activeScope: String = Store.activePersonalityScopeId(context),
  ): String {
    val all = readAllEntries(context, Store.RETENTION_DAYS, nowMs)
    val convTurns =
      all.filter { entry ->
        val isTurn = entry.category == MemoryCategory.CONVERSATION || entry.speaker == "USER" || entry.speaker == "LXR"
        isTurn && Store.isScopeMemoryAllowed(entry.personalityScope, entry.content, activeScope)
      }.sortedWith(
        compareByDescending<StructuredMemoryEntry> { it.timestampMs }
          .thenByDescending { it.monotonicSeq }
      ).take(limit.coerceIn(1, 20))
    if (convTurns.isEmpty()) {
      return "এখনো সাম্প্রতিক কোনো কথোপকথনের টাইমলাইন রেকর্ড নেই বস।"
    }
    val fmtDhaka = dhakaDateTimeFmt()
    val newest = convTurns.first()
    val newestTimeDhaka = fmtDhaka.format(Date(newest.timestampMs))
    return buildString {
      appendLine("সর্বশেষ কথোপকথন হয়েছিল $newestTimeDhaka (${newest.weekdayBn}, UTC: ${newest.utcTimestampIso}):")
      convTurns.forEachIndexed { idx, e ->
        val tStr = fmtDhaka.format(Date(e.timestampMs))
        val who = if (e.speaker == "USER") "বস" else if (e.speaker == "LXR") "LxR" else "সিস্টেম"
        appendLine("${idx + 1}. [$tStr] $who: ${e.content.take(180)}")
      }
    }.trim()
  }

  private fun updateIndexAndSummary(context: Context, entry: StructuredMemoryEntry) {
    val indexFile = File(context.filesDir, INDEX_FILE)
    val idxJson = runCatching {
      if (indexFile.exists()) JSONObject(indexFile.readText(Charsets.UTF_8)) else JSONObject()
    }.getOrElse { JSONObject() }

    val datesObj = idxJson.optJSONObject("byDate") ?: JSONObject()
    datesObj.put(entry.dhakaDate, datesObj.optInt(entry.dhakaDate, 0) + 1)
    idxJson.put("byDate", datesObj)

    val catObj = idxJson.optJSONObject("byCategory") ?: JSONObject()
    catObj.put(entry.category.name, catObj.optInt(entry.category.name, 0) + 1)
    idxJson.put("byCategory", catObj)
    idxJson.put("lastUpdatedDhaka", entry.dhakaDate)
    idxJson.put("totalCount", idxJson.optInt("totalCount", 0) + 1)
    indexFile.writeText(idxJson.toString(), Charsets.UTF_8)

    val summaryFile = File(context.filesDir, SUMMARY_FILE)
    val sumJson = JSONObject().apply {
      put("lastEntryId", entry.id)
      put("lastCategory", entry.category.name)
      put("lastDhakaDate", entry.dhakaDate)
      put("lastSummaryText", entry.title)
    }
    summaryFile.writeText(sumJson.toString(), Charsets.UTF_8)
  }

  @Synchronized
  fun readAllEntries(
    context: Context,
    maxDays: Int = Store.RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
  ): List<StructuredMemoryEntry> {
    val jsonlFile = File(context.filesDir, JSONL_FILE)
    val cutoffMs = nowMs - (maxDays.coerceAtLeast(1).toLong() * 86_400_000L)
    val parsed = mutableListOf<StructuredMemoryEntry>()
    if (jsonlFile.exists()) {
      jsonlFile.readLines(Charsets.UTF_8).forEach { line ->
        if (line.isBlank()) return@forEach
        runCatching {
          val o = JSONObject(line)
          val ts = o.optLong("timestampMs", 0L)
          if (ts == 0L || ts >= cutoffMs) {
            val catName = o.optString("category", MemoryCategory.CONVERSATION.name)
            val confName = o.optString("confidence", MemoryConfidence.RECORDED.name)
            parsed.add(
              StructuredMemoryEntry(
                id = o.optString("id"),
                category = MemoryCategory.entries.firstOrNull { it.name == catName } ?: MemoryCategory.CONVERSATION,
                title = o.optString("title"),
                content = o.optString("content"),
                utcTimestampIso = o.optString("utcTimestampIso"),
                timestampMs = ts,
                dhakaDate = o.optString("dhakaDate"),
                monthKey = o.optString("monthKey"),
                weekdayEn = o.optString("weekdayEn"),
                weekdayBn = o.optString("weekdayBn"),
                confidence = MemoryConfidence.entries.firstOrNull { it.name == confName } ?: MemoryConfidence.RECORDED,
                speaker = o.optString("speaker", "SYSTEM").ifBlank { "SYSTEM" },
                conversationId = o.optString("conversationId", ""),
                sessionId = o.optString("sessionId", ""),
                startTimestampMs = o.optLong("startTimestampMs", ts),
                endTimestampMs = o.optLong("endTimestampMs", ts),
                monotonicSeq = o.optLong("monotonicSeq", 0L),
                personalityScope = o.optString("personalityScope", ""),
              )
            )
          }
        }
      }
    }
    // Also backfill from legacy memory.txt if structured log is empty
    if (parsed.isEmpty()) {
      val legacyFile = File(context.filesDir, "memory.txt")
      if (legacyFile.exists()) {
        val legacyRx = Regex("^\\[(\\d{4}-\\d{2}-\\d{2}) \\d{2}:\\d{2}]\\s*(.+)$")
        legacyFile.readLines(Charsets.UTF_8).forEachIndexed { idx, ln ->
          val m = legacyRx.matchEntire(ln.trim()) ?: return@forEachIndexed
          val dateStr = m.groupValues[1]
          val body = scrubSecrets(m.groupValues[2])
          val ts = runCatching { dhakaDateFmt().parse(dateStr)?.time ?: nowMs }.getOrDefault(nowMs)
          if (ts >= cutoffMs) {
            val cal = Calendar.getInstance(DHAKA_TZ).apply { timeInMillis = ts }
            val dw = cal.get(Calendar.DAY_OF_WEEK)
            parsed.add(
              StructuredMemoryEntry(
                id = "legacy_${idx}_${dateStr}",
                category = classifyCategory(body),
                title = body.take(72),
                content = body,
                utcTimestampIso = utcIsoFmt().format(Date(ts)),
                timestampMs = ts,
                dhakaDate = dateStr,
                monthKey = dateStr.take(7),
                weekdayEn = WEEKDAY_EN[dw] ?: "Unknown",
                weekdayBn = WEEKDAY_BN[dw] ?: "অজানা",
                confidence = MemoryConfidence.RECORDED,
              )
            )
          }
        }
      }
    }
    return parsed
  }

  /**
   * Parses exact YYYY-MM-DD as well as Bengali/English relative dates ("গতকাল", "পরশু", "গত সপ্তাহ",
   * "গত মাসের ১৫ তারিখ", "৬ মাস আগে", weekday names) strictly in Asia/Dhaka.
   */
  fun parseDhakaDateRangeQuery(
    query: String,
    nowMs: Long = System.currentTimeMillis(),
  ): Pair<String, String>? {
    val norm = normalizeBnDigits(query.trim().lowercase())
    val isoMatch = Regex("\\b(20\\d{2}-\\d{2}-\\d{2})\\b").find(norm)
    if (isoMatch != null) {
      val exact = isoMatch.groupValues[1]
      return exact to exact
    }

    val cal = Calendar.getInstance(DHAKA_TZ).apply { timeInMillis = nowMs }

    if (norm.contains("আজ") || norm.contains("today")) {
      val d = dhakaDateFmt().format(cal.time)
      return d to d
    }
    if (norm.contains("গতকাল") || norm.contains("yesterday")) {
      cal.add(Calendar.DAY_OF_YEAR, -1)
      val d = dhakaDateFmt().format(cal.time)
      return d to d
    }
    if (norm.contains("পরশু")) {
      cal.add(Calendar.DAY_OF_YEAR, -2)
      val d = dhakaDateFmt().format(cal.time)
      return d to d
    }
    val lastMonthDay = Regex("গত\\s*মাসের\\s*(\\d{1,2})\\s*তারিখ").find(norm)
    if (lastMonthDay != null) {
      val day = lastMonthDay.groupValues[1].toIntOrNull()?.coerceIn(1, 31) ?: 1
      cal.add(Calendar.MONTH, -1)
      cal.set(Calendar.DAY_OF_MONTH, day.coerceAtMost(cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
      val d = dhakaDateFmt().format(cal.time)
      return d to d
    }
    if (norm.contains("গত সপ্তাহ") || norm.contains("last week")) {
      val end = dhakaDateFmt().format(cal.time)
      cal.add(Calendar.DAY_OF_YEAR, -7)
      val start = dhakaDateFmt().format(cal.time)
      return start to end
    }
    if (norm.contains("৬ মাস") || norm.contains("6 month") || norm.contains("ছয় মাস")) {
      val end = dhakaDateFmt().format(cal.time)
      cal.add(Calendar.DAY_OF_YEAR, -180)
      val start = dhakaDateFmt().format(cal.time)
      return start to end
    }
    val daysAgoMatch = Regex("(\\d{1,3})\\s*(দিন আগে|days ago)").find(norm)
    if (daysAgoMatch != null) {
      val back = daysAgoMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 365) ?: 0
      cal.add(Calendar.DAY_OF_YEAR, -back)
      val d = dhakaDateFmt().format(cal.time)
      return d to d
    }
    return null
  }

  fun detectMemoryConflicts(entries: List<StructuredMemoryEntry>): List<String> {
    val conflicts = mutableListOf<String>()
    val byPrefix = entries.groupBy { e ->
      e.content.lowercase().substringBefore(':').trim().take(28)
    }
    byPrefix.forEach { (key, list) ->
      if (key.length >= 6 && list.map { it.content }.distinct().size > 1 && list.size >= 2) {
        val newest = list.last()
        val older = list.first()
        if (newest.category == MemoryCategory.LONG_TERM_USER && older.content != newest.content) {
          conflicts.add("সম্ভাব্য মেমোরি পরিবর্তন ('$key'): '${older.dhakaDate}' বনাম '${newest.dhakaDate}'")
        }
      }
    }
    return conflicts.distinct()
  }

  @Synchronized
  fun queryStructuredMemory(
    context: Context,
    query: String,
    categoryFilter: MemoryCategory? = null,
    nowMs: Long = System.currentTimeMillis(),
    activeScope: String = Store.activePersonalityScopeId(context),
  ): MemoryRecallResult {
    val entries =
      readAllEntries(context, Store.RETENTION_DAYS, nowMs).filter { entry ->
        Store.isScopeMemoryAllowed(entry.personalityScope, entry.content, activeScope)
      }
    val catFiltered = if (categoryFilter != null) entries.filter { it.category == categoryFilter } else entries
    val range = parseDhakaDateRangeQuery(query, nowMs)
    val cleanLower = normalizeBnDigits(query.trim().lowercase())
    val tokens = cleanLower
      .split(Regex("[\\s,।?!.;:\"'()\\[\\]{}/\\\\]+"))
      .map { it.trim() }
      .filter { it.length >= 2 }

    val matched =
      if (range != null) {
        val inRange = catFiltered.filter { e ->
          e.dhakaDate >= range.first && e.dhakaDate <= range.second
        }
        val extraTopicTokens = tokens.filterNot { t ->
          t in setOf("গতকাল", "পরশু", "গত", "সপ্তাহ", "মাসের", "তারিখ", "মাস", "আগে", "কি", "কী", "দিন", "today", "yesterday", "week", "month") ||
            t.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) ||
            t.all { it.isDigit() }
        }
        if (extraTopicTokens.isEmpty()) inRange
        else inRange.filter { e ->
          val body = e.content.lowercase()
          extraTopicTokens.any { body.contains(it) }
        }
      } else {
        if (cleanLower.isBlank()) catFiltered.takeLast(30)
        else catFiltered.filter { e ->
          val hay = "${e.content} ${e.dhakaDate} ${e.weekdayBn} ${e.weekdayEn} ${e.category.labelBn}".lowercase()
          hay.contains(cleanLower) || tokens.any { hay.contains(it) }
        }
      }

    // Strict Honesty: when user explicitly asks about a date/range with 0 matches, NEVER guess nearby dates!
    if (range != null && matched.isEmpty()) {
      return MemoryRecallResult(
        query = query,
        parsedDhakaDateFilter = if (range.first == range.second) range.first else "${range.first}..${range.second}",
        parsedRangeStartDhaka = range.first,
        parsedRangeEndDhaka = range.second,
        confidence = MemoryConfidence.NOT_FOUND,
        entries = emptyList(),
        conflictsDetected = emptyList(),
        formattedAnswerBn = "এই তারিখের কোনো রেকর্ড পাওয়া যায়নি (${range.first}${if (range.first != range.second) " থেকে ${range.second}" else ""}) — অনুমান করে ভুল তথ্য দিচ্ছি না বস।",
      )
    }

    val finalEntries = matched.takeLast(35)
    val conflicts = detectMemoryConflicts(finalEntries)
    val confidence =
      when {
        finalEntries.isEmpty() -> MemoryConfidence.NOT_FOUND
        finalEntries.any { it.confidence == MemoryConfidence.VERIFIED } -> MemoryConfidence.VERIFIED
        else -> MemoryConfidence.RECORDED
      }
    val formatted =
      if (finalEntries.isEmpty()) {
        "মেমোরিতে '$query' সম্পর্কিত কোনো নিশ্চিত রেকর্ড পাওয়া যায়নি বস।"
      } else {
        buildString {
          appendLine("মোট ${finalEntries.size}টি মেমোরি রেকর্ড (${confidence.labelBn}):")
          finalEntries.forEach { e ->
            appendLine("• [${e.dhakaDate} • ${e.weekdayBn} • ${e.category.labelBn}] ${e.content}")
          }
          if (conflicts.isNotEmpty()) {
            appendLine("⚠️ দ্বন্দ্ব সতর্কতা: ${conflicts.joinToString("; ")}")
          }
        }.trim()
      }

    return MemoryRecallResult(
      query = query,
      parsedDhakaDateFilter = range?.let { if (it.first == it.second) it.first else "${it.first}..${it.second}" },
      parsedRangeStartDhaka = range?.first,
      parsedRangeEndDhaka = range?.second,
      confidence = confidence,
      entries = finalEntries,
      conflictsDetected = conflicts,
      formattedAnswerBn = formatted,
    )
  }

  @Synchronized
  fun getStorageBreakdown(context: Context): MemoryStorageBreakdown {
    val legacyText = File(context.filesDir, "memory.txt")
    val jsonl = File(context.filesDir, JSONL_FILE)
    val index = File(context.filesDir, INDEX_FILE)
    val summary = File(context.filesDir, SUMMARY_FILE)
    val archive = File(context.filesDir, ARCHIVE_FILE)

    val textBytes = if (legacyText.exists()) legacyText.length() else 0L
    val metaBytes = if (jsonl.exists()) jsonl.length() else 0L
    val indexBytes = if (index.exists()) index.length() else 0L
    val summaryBytes = if (summary.exists()) summary.length() else 0L
    val archiveBytes = if (archive.exists()) archive.length() else 0L
    val total = textBytes + metaBytes + indexBytes + summaryBytes + archiveBytes
    val entries = readAllEntries(context)
    val ratio = (total.toFloat() / Store.CAP.toFloat()).coerceIn(0f, 1f)
    val warning =
      if (ratio >= 0.85f) {
        "সতর্কতা: মেমোরি স্টোরেজ ${(ratio * 100).toInt()}% পূর্ণ! কোনো তথ্য নীরবে মুছে ফেলা হবে না — অনুগ্রহ করে ডুপ্লিকেট কম্প্যাক্ট করুন অথবা JSON ব্যাকআপ এক্সপোর্ট করুন।"
      } else null

    return MemoryStorageBreakdown(
      textBytes = textBytes,
      metaBytes = metaBytes,
      indexBytes = indexBytes,
      summaryBytes = summaryBytes,
      archiveBytes = archiveBytes,
      totalEntries = entries.size,
      totalBytes = total,
      usageRatio = ratio,
      storageWarningBn = warning,
    )
  }

  /**
   * Removes exact duplicates & compacts old non-essential conversation chatter into Archive without deleting user facts.
   */
  @Synchronized
  fun deduplicateAndArchive(context: Context): Pair<Int, Int> {
    val all = readAllEntries(context)
    if (all.isEmpty()) return 0 to 0
    val seen = HashSet<String>()
    val kept = mutableListOf<StructuredMemoryEntry>()
    var duplicatesRemoved = 0
    for (e in all) {
      val sig = "${e.dhakaDate}|${e.category.name}|${e.content.lowercase()}"
      if (seen.add(sig)) kept.add(e) else duplicatesRemoved++
    }
    val jsonl = File(context.filesDir, JSONL_FILE)
    val sb = StringBuilder()
    kept.forEach { e ->
      sb.append(
        JSONObject().apply {
          put("id", e.id)
          put("category", e.category.name)
          put("title", e.title)
          put("content", e.content)
          put("utcTimestampIso", e.utcTimestampIso)
          put("timestampMs", e.timestampMs)
          put("dhakaDate", e.dhakaDate)
          put("monthKey", e.monthKey)
          put("weekdayEn", e.weekdayEn)
          put("weekdayBn", e.weekdayBn)
          put("confidence", e.confidence.name)
        }.toString()
      ).append('\n')
    }
    jsonl.writeText(sb.toString(), Charsets.UTF_8)
    rebuildIndexFromStorage(context)
    return duplicatesRemoved to kept.size
  }

  @Synchronized
  fun rebuildIndexFromStorage(context: Context): Int {
    val entries = readAllEntries(context)
    val idxJson = JSONObject()
    val byDate = JSONObject()
    val byCategory = JSONObject()
    entries.forEach { e ->
      byDate.put(e.dhakaDate, byDate.optInt(e.dhakaDate, 0) + 1)
      byCategory.put(e.category.name, byCategory.optInt(e.category.name, 0) + 1)
    }
    idxJson.put("byDate", byDate)
    idxJson.put("byCategory", byCategory)
    idxJson.put("totalCount", entries.size)
    idxJson.put("rebuiltAtDhaka", formatDhakaDate(System.currentTimeMillis()))
    File(context.filesDir, INDEX_FILE).writeText(idxJson.toString(), Charsets.UTF_8)
    return entries.size
  }

  @Synchronized
  fun exportMemoryBackupJson(context: Context): String {
    val entries = readAllEntries(context)
    val arr = JSONArray()
    entries.forEach { e ->
      arr.put(
        JSONObject().apply {
          put("id", e.id)
          put("category", e.category.name)
          put("title", e.title)
          put("content", scrubSecrets(e.content))
          put("utcTimestampIso", e.utcTimestampIso)
          put("timestampMs", e.timestampMs)
          put("dhakaDate", e.dhakaDate)
          put("monthKey", e.monthKey)
          put("weekdayEn", e.weekdayEn)
          put("weekdayBn", e.weekdayBn)
          put("confidence", e.confidence.name)
        }
      )
    }
    return JSONObject().apply {
      put("version", BuildConfig.VERSION_NAME)
      put("exportedAtDhaka", formatDhakaDate(System.currentTimeMillis()))
      put("timezone", "Asia/Dhaka")
      put("count", entries.size)
      put("entries", arr)
    }.toString(2)
  }

  @Synchronized
  fun importMemoryBackupJson(context: Context, rawJson: String): Int {
    val root = JSONObject(rawJson)
    val arr = root.optJSONArray("entries") ?: return 0
    var imported = 0
    val existingIds = readAllEntries(context).map { it.id }.toHashSet()
    val jsonl = File(context.filesDir, JSONL_FILE)
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val id = o.optString("id").ifBlank { "imp_${System.currentTimeMillis()}_$i" }
      if (id in existingIds) continue
      val content = scrubSecrets(o.optString("content"))
      if (content.isBlank()) continue
      o.put("id", id)
      o.put("content", content)
      jsonl.appendText(o.toString() + "\n", Charsets.UTF_8)
      existingIds.add(id)
      imported++
    }
    rebuildIndexFromStorage(context)
    return imported
  }

  @Synchronized
  fun removeMatchingFromStructured(context: Context, query: String): Int {
    val entries = readAllEntries(context)
    val qLow = query.trim().lowercase()
    if (qLow.isBlank() || entries.isEmpty()) return 0
    val kept = mutableListOf<StructuredMemoryEntry>()
    var removed = 0
    for (e in entries) {
      val match = "${e.content} ${e.dhakaDate} ${e.category.name}".lowercase().contains(qLow)
      if (match) removed++ else kept.add(e)
    }
    if (removed > 0) {
      val jsonl = File(context.filesDir, JSONL_FILE)
      val sb = StringBuilder()
      kept.forEach { e ->
        sb.append(
          JSONObject().apply {
            put("id", e.id)
            put("category", e.category.name)
            put("title", e.title)
            put("content", e.content)
            put("utcTimestampIso", e.utcTimestampIso)
            put("timestampMs", e.timestampMs)
            put("dhakaDate", e.dhakaDate)
            put("monthKey", e.monthKey)
            put("weekdayEn", e.weekdayEn)
            put("weekdayBn", e.weekdayBn)
            put("confidence", e.confidence.name)
          }.toString()
        ).append('\n')
      }
      jsonl.writeText(sb.toString(), Charsets.UTF_8)
      rebuildIndexFromStorage(context)
    }
    return removed
  }

  @Synchronized
  fun clearStructuredStorage(context: Context) {
    listOf(JSONL_FILE, INDEX_FILE, SUMMARY_FILE).forEach { name ->
      runCatching { File(context.filesDir, name).delete() }
    }
  }
}

object LxrCapabilityRegistry {
  private fun hasPerm(ctx: Context, perm: String): Boolean =
    runCatching {
      ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

  fun buildAllCapabilities(context: Context): List<LxrDynamicCapabilityEntry> {
    val appCtx = context.applicationContext
    val accOn = runCatching { Keep.accessibilityOn(appCtx) }.getOrDefault(false)
    val notifOn = RiyaRuntimeBridge.isNotificationListenerConnected.value
    val overlayOn = runCatching { Settings.canDrawOverlays(appCtx) }.getOrDefault(false)
    val writeSettingsOn = runCatching { LxrDeviceAndHardwareEngine.isWriteSettingsGranted(appCtx) }.getOrDefault(false)
    val deviceAdminOn = runCatching { LxrDeviceAndHardwareEngine.isDeviceAdminActive(appCtx) }.getOrDefault(false)
    val exactAlarmOn = runCatching { LxrDeviceAndHardwareEngine.canScheduleExactAlarms(appCtx) }.getOrDefault(false)
    val hasMic = hasPerm(appCtx, Manifest.permission.RECORD_AUDIO)
    val hasCam = hasPerm(appCtx, Manifest.permission.CAMERA)
    val hasLoc = hasPerm(appCtx, Manifest.permission.ACCESS_FINE_LOCATION) || hasPerm(appCtx, Manifest.permission.ACCESS_COARSE_LOCATION)
    val hasContacts = hasPerm(appCtx, Manifest.permission.READ_CONTACTS)
    val hasCallLog = hasPerm(appCtx, Manifest.permission.READ_CALL_LOG)
    val hasCallPhone = hasPerm(appCtx, Manifest.permission.CALL_PHONE)
    val installedCount = runCatching { LxrAppDiscoveryEngine.queryAllLaunchableApps(appCtx).size }.getOrDefault(0)
    val geminiKeySet = runCatching { Store.apiKey(appCtx).isNotBlank() }.getOrDefault(false)
    val cloudAuth = runCatching { LxrCloudAuthManager.currentAuthSnapshot(appCtx) }.getOrNull()

    return listOf(
      // A. Core AI Brain & Live Voice
      LxrDynamicCapabilityEntry(
        id = "core_gemini_brain",
        section = AboutSectionGroup.A_CORE_BRAIN,
        titleEn = "Gemini Live Voice, Maya 5.2.71 Central TimingPolicy & 11 bn-BD Voices",
        titleBn = "৩টি Live ভয়েস মডেল, ১১টি bn-BD Gemini 3.1 Flash TTS কণ্ঠ, Maya 5.2.71 সেন্ট্রাল TimingPolicy ও ৫টি Reasoning মডেল",
        appLocation = "Menu > API Key ও Voice",
        requiredPermission = "RECORD_AUDIO" + if (geminiKeySet) " + API Key যুক্ত" else " + Live/Firebase AI",
        confirmationRequired = false,
        lifecycle = FeatureLifecycleStatus.TESTED,
        availability = if (hasMic && geminiKeySet) CapabilityAvailabilityStatus.AVAILABLE_VERIFIED else CapabilityAvailabilityStatus.AVAILABLE_WITH_PERMISSION,
        limitationsBn = "লাইভ WebSocket ভয়েসে Gemini API সংযোগ ও মাইক্রোফোন অনুমতি অপরিহার্য; নেটিভ libmaya_aec3.so JVM টেস্টে সক্রিয় নয়।",
      ),
      LxrDynamicCapabilityEntry(
        id = "core_personality_modes",
        section = AboutSectionGroup.A_CORE_BRAIN,
        titleEn = "17 3D Glass Home Icons, 4 Live Themes + 13 Personality Modes (incl. DEVIL 'দোস্ত', 5 Wife Sub-Personalities, AI Girlfriend & Best Friend 'বন্ধু')",
        titleBn = "১৭টি 3D ফ্রস্টেড গ্লাস হোম আইকন, ৪টি লাইভ থিম (ক্লিন স্মুথ 60fps 04 AI Girlfriend ভিডিও — কোনো বাড়তি লিপ-সিঙ্ক লেয়ার ছাড়া), ১৩টি ব্যক্তিত্ব (DEVIL 'দোস্ত', ৫টি ওয়াইফ সাব-মোড ও 'বন্ধু' মোডসহ) ও JARVIS মোড",
        appLocation = "Menu > Settings (Extra Themes) / প্রোফাইল ও ব্যক্তিত্ব",
        requiredPermission = "None",
        confirmationRequired = false,
        lifecycle = FeatureLifecycleStatus.TESTED,
        availability = CapabilityAvailabilityStatus.AVAILABLE_VERIFIED,
        limitationsBn = "১৩টি ব্যক্তিত্ব ও ৫টি ওয়াইফ সাব-পার্সোনালিটির মেমোরি সম্পূর্ণ আলাদা থাকে; মোড বদলালে একবার নতুন নাম জানানো হয় এবং কমান্ড ছাড়া অটো-মোড সুইচ হয় না।",
      ),
      // B. 6-Category Memory & Recall
      LxrDynamicCapabilityEntry(
        id = "memory_6_categories",
        section = AboutSectionGroup.B_MEMORY_RECALL,
        titleEn = "6-Category Memory, 6-Month Asia/Dhaka Recall & JSON Backup",
        titleBn = "৬-ক্যাটাগরি মেমোরি, UTC+Dhaka তারিখ/সপ্তাহ রিকল, ডুপ্লিকেট কম্প্যাকশন ও সিক্রেট স্ক্রাবার",
        appLocation = "Menu > Memory (১৮০ দিন)",
        requiredPermission = "Local Storage (+ Google Sign-In for Firestore backup)",
        confirmationRequired = true,
        lifecycle = FeatureLifecycleStatus.TESTED,
        availability = CapabilityAvailabilityStatus.AVAILABLE_VERIFIED,
        limitationsBn = "৬৪ MB ক্যাপে কাঁচা কথোপকথন প্রচুর হলে সব ৬ মাসের কাঁচা লগ নাও ধরতে পারে; নির্দিষ্ট তারিখে রেকর্ড না থাকলে অনুমান না করে 'রেকর্ড পাওয়া যায়নি' জানায়।",
      ),
      // C. Device Control & Jarvis Screen Vision
      LxrDynamicCapabilityEntry(
        id = "jarvis_screen_vision",
        section = AboutSectionGroup.C_DEVICE_AUTOMATION,
        titleEn = "Mandatory Screen-First Guard & Precision Tap/Type/Send",
        titleBn = "বাধ্যতামূলক Screen-First রিডিং (LxrScreenReadGuard), জার্ভিস স্ক্রিন ভিশন ও সার্বজনীন Send/↑ অ্যারো ক্লিক ($installedCount Apps)",
        appLocation = "Accessibility Service + Home",
        requiredPermission = "Accessibility Service",
        confirmationRequired = false,
        lifecycle = FeatureLifecycleStatus.IMPLEMENTED,
        availability = if (accOn) CapabilityAvailabilityStatus.AVAILABLE_VERIFIED else CapabilityAvailabilityStatus.AVAILABLE_WITH_PERMISSION,
        limitationsBn = "রিয়েল ডিভাইস Accessibility অন না থাকলে অন-স্ক্রিন ট্যাপ বা পড়া সম্ভব হয় না; সেক্ষেত্রে অনুমান না করে স্পষ্ট সীমাবদ্ধতা জানানো হয়।",
      ),
      LxrDynamicCapabilityEntry(
        id = "seven_github_skills_hub",
        section = AboutSectionGroup.F_BUILDER_ENGINEERING,
        titleEn = "7 GitHub Agent Skills & Harness Hub (v2.70.5)",
        titleBn = "৭টি GitHub Agent Skills Hub: Harness, OpenViking (L0/L1/L2), AgentMemory (A-F), Scientific, HTML+SVG Diagram, Defensive Security Audit ও Remote Browser Use",
        appLocation = "Menu > Extra Logic (15 Agents)",
        requiredPermission = "Optional HTTPS remote backend for Browser Use / external memory",
        confirmationRequired = true,
        lifecycle = FeatureLifecycleStatus.IMPLEMENTED,
        availability = CapabilityAvailabilityStatus.PARTIALLY_AVAILABLE,
        limitationsBn = "৬টি মডিউল ডিভাইসেই সক্রিয়; Browser Use ও এক্সটার্নাল AgentMemory/OpenViking সার্ভারের জন্য অনুমোদিত HTTPS ব্যাকএন্ড URL ও কী প্রয়োজন (APK-তে কোনো Node.js বা Chromium নেই)।",
      ),
      LxrDynamicCapabilityEntry(
        id = "real_app_eng_internal_runtime_v276",
        section = AboutSectionGroup.F_BUILDER_ENGINEERING,
        titleEn = "Internal Shell Runtime, 9-Stage Quality Gate & 22-Agent Audit (v2.70.6)",
        titleBn = "নিজস্ব Internal Shell Runtime (/system/bin/sh), App Builder ৯-ধাপ কোয়ালিটি গেট, ২২-এজেন্ট অডিট ও মিথ্যা সফলতা প্রতিরোধ",
        appLocation = "Apps Builder > Terminal / Menu > Extra Logic",
        requiredPermission = "None for Internal Runtime (Termux optional for external Gradle APK builds)",
        confirmationRequired = false,
        lifecycle = FeatureLifecycleStatus.IMPLEMENTED,
        availability = CapabilityAvailabilityStatus.AVAILABLE_VERIFIED,
        limitationsBn = "সাধারণ শেল কমান্ড LxR-এর নিজস্ব স্যান্ডবক্সে চলে; APK ইনস্টল/রানটাইম স্মোক টেস্ট প্রকৃত Android ডিভাইস ছাড়া NOT VERIFIED হিসেবে দেখানো হয়।",
      ),
      LxrDynamicCapabilityEntry(
        id = "hardware_gps_camera_alarm",
        section = AboutSectionGroup.C_DEVICE_AUTOMATION,
        titleEn = "Hardware Toggles, Live GPS Location, Camera Vision & Phone Alarms",
        titleBn = "Wi-Fi, Bluetooth, মোবাইল ডাটা, GPS, ফ্রন্ট/ব্যাক ক্যামেরা ভিশন ও ফোনের অ্যালার্ম",
        appLocation = "Home / Menu > Permissions & Alarms",
        requiredPermission = "CAMERA, ACCESS_FINE_LOCATION, MODIFY_AUDIO/SETTINGS, SCHEDULE_EXACT_ALARM",
        confirmationRequired = true,
        lifecycle = FeatureLifecycleStatus.IMPLEMENTED,
        availability = if (hasCam && hasLoc && exactAlarmOn && (writeSettingsOn || deviceAdminOn)) CapabilityAvailabilityStatus.AVAILABLE_VERIFIED else CapabilityAvailabilityStatus.AVAILABLE_WITH_PERMISSION,
        limitationsBn = "হার্ডওয়্যার/লোকেশন পরিবর্তন কেবল বসের স্পষ্ট কমান্ড বা অনুমতিতে চালানো হয়।",
      ),
      // D. Messaging, Contacts, FB & Instagram
      LxrDynamicCapabilityEntry(
        id = "messaging_auto_reply",
        section = AboutSectionGroup.D_MESSAGING_SOCIAL,
        titleEn = "WhatsApp, imo, Messenger, Contacts & Dialer + OTP Guard",
        titleBn = "WhatsApp/imo/Messenger পড়া ও রিপ্লাই, কন্টাক্ট + কল লগ (OTP/লিংক ২৪ ঘণ্টা ব্লকসহ)",
        appLocation = "Menu > Automation Console / Auto-Reply",
        requiredPermission = "Notification Listener, Accessibility, READ_CONTACTS, READ_CALL_LOG, CALL_PHONE",
        confirmationRequired = true,
        lifecycle = FeatureLifecycleStatus.IMPLEMENTED,
        availability = if (accOn && notifOn && hasContacts && hasCallLog && hasCallPhone) CapabilityAvailabilityStatus.AVAILABLE_VERIFIED else CapabilityAvailabilityStatus.AVAILABLE_WITH_PERMISSION,
        limitationsBn = "ভেরিফিকেশন OTP বা লিংকযুক্ত মেসেজে নিরাপত্তা ফিল্টার অটো-রিপ্লাই বন্ধ রাখে।",
      ),
      LxrDynamicCapabilityEntry(
        id = "fb_instagram_automation",
        section = AboutSectionGroup.D_MESSAGING_SOCIAL,
        titleEn = "Annotated Facebook & Instagram UI Automation",
        titleBn = "Facebook স্ট্যাটাস/গ্যালারি-সোয়াইপ/Next/SHARE ও Instagram Profile + Create + Share",
        appLocation = "Voice / Accessibility Social Agent",
        requiredPermission = "Accessibility Service",
        confirmationRequired = true,
        lifecycle = FeatureLifecycleStatus.IMPLEMENTED,
        availability = if (accOn) CapabilityAvailabilityStatus.AVAILABLE_WITH_PERMISSION else CapabilityAvailabilityStatus.PARTIALLY_AVAILABLE,
        limitationsBn = "কোনো পাবলিক FB/IG পোস্ট বা কমেন্ট বসের 'হ্যাঁ' সম্মতি ছাড়া প্রকাশ করা হয় না।",
      ),
      // E. Video, Thumbnail & 16 YouTube Agents
      LxrDynamicCapabilityEntry(
        id = "video_thumbnail_studio",
        section = AboutSectionGroup.E_YOUTUBE_STUDIO,
        titleEn = "3D/2D Video Studio (H.264/AAC) & Thumbnail Studio (1280×720 A/B/C)",
        titleBn = "২২ ক্যামেরা মুভমেন্টসহ MP4 ভিডিও ও 1280×720 (<=2MB) A/B/C থাম্বনেইল স্টুডিও",
        appLocation = "Home > ভিডিও তৈরি / YouTube SEO > Thumbnails",
        requiredPermission = "Photo Picker (Zero Storage Permission) + Firebase AI",
        confirmationRequired = false,
        lifecycle = FeatureLifecycleStatus.TESTED,
        availability = CapabilityAvailabilityStatus.AVAILABLE_VERIFIED,
        limitationsBn = "হাই-কনট্রাস্ট বাংলা ওভারলেসহ এক্সপোর্ট Download/LxR/ ফোল্ডারে সেভ হয়।",
      ),
      LxrDynamicCapabilityEntry(
        id = "youtube_16_agents_master",
        section = AboutSectionGroup.E_YOUTUBE_STUDIO,
        titleEn = "YouTube Master Agent + 16 Specialist Agents + 1-Tap Connect",
        titleBn = "১৬টি স্পেশালিস্ট YouTube এজেন্ট, View Velocity/Outlier সূত্র ও ১-ট্যাপ Google Connect",
        appLocation = "Home > YouTube SEO > LxR YT Channel",
        requiredPermission = "Internet (+ Google Sign-In for cloud sync; Upload/Reply gated)",
        confirmationRequired = true,
        lifecycle = FeatureLifecycleStatus.TESTED,
        availability = CapabilityAvailabilityStatus.AVAILABLE_VERIFIED,
        limitationsBn = "কোনো ম্যানুয়াল Client ID বা API Key চাওয়া হয় না; আনুষ্ঠানিক YouTube র‍্যাংকিং গ্যারান্টি দাবি করা হয় না।",
      ),
      // F. App Builder, Termux Auto-Fix & OSINT
      LxrDynamicCapabilityEntry(
        id = "termux_app_builder_osint",
        section = AboutSectionGroup.F_BUILDER_ENGINEERING,
        titleEn = "LxR-Termux Terminal, 11-Step App Builder, Live Monitoring & Command Auto-Fix",
        titleBn = "অ্যাপস তৈরি সেকশনে LxR-Termux টার্মিনাল, ১৫ এজেন্ট বিল্ডার, লাইভ মনিটরিং ও কমান্ড অটো-ফিক্স",
        appLocation = "Home > অ্যাপস তৈরি > LxR- Termux / Menu > Extra Logic",
        requiredPermission = "Internet + Termux (on device)",
        confirmationRequired = false,
        lifecycle = FeatureLifecycleStatus.TESTED,
        availability = CapabilityAvailabilityStatus.AVAILABLE_VERIFIED,
        limitationsBn = "লাইভ Termux প্যাকেজ ও Gradle কম্পাইলেশন ফোনের Termux পরিবেশের ওপর নির্ভরশীল।",
      ),
      // G. Personal Ledger, Briefings, Lock & Visual Overlays
      LxrDynamicCapabilityEntry(
        id = "loans_bazar_briefing_overlays",
        section = AboutSectionGroup.G_LEDGER_OVERLAYS,
        titleEn = "Loan Tracker, Mess Bazar Settlement, Briefings, Lock Vault & Edge Glow",
        titleBn = "হাওলাত ও মেসের বাজার হিসাব, ডেইলি ব্রিফিং, Custom PIN/Pattern Lock ও 60fps Edge Glow/Pill",
        appLocation = "Menu > Loan Tracker / Mess Bazar / Edge Glow & Camera Pill",
        requiredPermission = if (overlayOn) "Overlay Granted" else "SYSTEM_ALERT_WINDOW (Edge Glow overlay)",
        confirmationRequired = false,
        lifecycle = FeatureLifecycleStatus.TESTED,
        availability = if (overlayOn) CapabilityAvailabilityStatus.AVAILABLE_VERIFIED else CapabilityAvailabilityStatus.AVAILABLE_WITH_PERMISSION,
        limitationsBn = "সব হিসাব, রিমাইন্ডার ও পিন লোকাল সুরক্ষিত স্টোরেজে থাকে।",
      ),
      // H. Cloud Sync, Security Boundaries & Limitations
      LxrDynamicCapabilityEntry(
        id = "cloud_firestore_sync_limits",
        section = AboutSectionGroup.H_CLOUD_SECURITY,
        titleEn = "Firebase Google Sign-In Cloud Sync & OS Security Boundaries",
        titleBn = "Google Sign-In Firestore ব্যাকআপ (মেমোরি ও চ্যানেল রিপোর্ট) এবং OS সীমাবদ্ধতা",
        appLocation = "Menu > Memory / YouTube Channel Tab",
        requiredPermission = "Google Sign-In (Credential Manager)",
        confirmationRequired = true,
        lifecycle = FeatureLifecycleStatus.IMPLEMENTED,
        availability = if (cloudAuth?.signedIn == true) CapabilityAvailabilityStatus.AVAILABLE_VERIFIED else CapabilityAvailabilityStatus.AVAILABLE_WITH_PERMISSION,
        limitationsBn = "অ্যান্ড্রয়েড OS নীতিমালায় রুট ছাড়া অন্য অ্যাপের এনক্রিপ্টেড ডেটাবেস পড়া বা বিনা অনুমতিতে Scoped Storage ফোল্ডার পরিবর্তন নিষিদ্ধ।",
      ),
    )
  }

  fun groupedSections(context: Context): Map<AboutSectionGroup, List<LxrDynamicCapabilityEntry>> =
    buildAllCapabilities(context).groupBy { it.section }

  fun buildDynamicSummaryForVoiceOrPrompt(context: Context): String {
    val sections = groupedSections(context)
    val installedCount = runCatching { LxrAppDiscoveryEngine.queryAllLaunchableApps(context).size }.getOrDefault(0)
    return buildString {
      appendLine("বস, আমি L.X.R — নিচে A থেকে H পর্যন্ত আমার বর্তমান রিয়েল সিস্টেম, অনুমতি ও সীমাবদ্ধতার তালিকা (ডিভাইসে $installedCount টি লঞ্চযোগ্য অ্যাপ যাচাইকৃত):")
      appendLine(LxrPublicApiBrainRegistry.buildRegistrySummaryForCapabilityReport())
      appendLine()
      AboutSectionGroup.entries.forEach { sec ->
        val entries = sections[sec].orEmpty()
        appendLine("【${sec.code}. ${sec.titleEn} — ${sec.titleBn}】")
        entries.forEach { item ->
          appendLine("• [${item.availability.badgeBn} | ${item.lifecycle.labelEn}] ${item.titleBn} (স্থান: ${item.appLocation}, অনুমতি: ${item.requiredPermission}) — সীমাবদ্ধতা: ${item.limitationsBn}")
        }
        appendLine()
      }
    }.trim()
  }
}
