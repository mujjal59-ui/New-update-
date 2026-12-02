package com.example.service

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object RiyaRuntimeBridge {
  private val _isAccessibilityServiceConnected = MutableStateFlow(false)
  val isAccessibilityServiceConnected: StateFlow<Boolean> =
    _isAccessibilityServiceConnected.asStateFlow()

  private val _isNotificationListenerConnected = MutableStateFlow(false)
  val isNotificationListenerConnected: StateFlow<Boolean> =
    _isNotificationListenerConnected.asStateFlow()

  private val _latestScreenSnapshot = MutableStateFlow(ScreenSnapshot())
  val latestScreenSnapshot: StateFlow<ScreenSnapshot> = _latestScreenSnapshot.asStateFlow()

  private val _pendingMessages = MutableStateFlow<List<IncomingMessageEvent>>(emptyList())
  val pendingMessages: StateFlow<List<IncomingMessageEvent>> = _pendingMessages.asStateFlow()

  private val _lastImoDiagnostic = MutableStateFlow<ImoSendDiagnostic?>(null)
  val lastImoDiagnostic: StateFlow<ImoSendDiagnostic?> = _lastImoDiagnostic.asStateFlow()

  private val _lastAutomationBanner = MutableStateFlow<String?>(null)
  val lastAutomationBanner: StateFlow<String?> = _lastAutomationBanner.asStateFlow()

  private val _requestedUiPage = MutableStateFlow<String?>(null)
  val requestedUiPage: StateFlow<String?> = _requestedUiPage.asStateFlow()

  private val replyPayloads = ConcurrentHashMap<String, PendingReplyPayload>()
  private val lastSenderReplyTime = ConcurrentHashMap<String, Long>()
  private val recentNotificationHashes = ConcurrentHashMap<String, Long>()
  private val recentHandledIncomingSignatures = ConcurrentHashMap<String, Long>()
  private val recentVoiceCallSignatures = ConcurrentHashMap<String, Long>()

  data class IncomingVoiceCallEvent(
    val callKey: String,
    val appLabel: String,
    val callerName: String,
    val summaryBn: String,
    val timestampMs: Long = System.currentTimeMillis(),
  )

  private val _detectedVoiceCalls = MutableStateFlow<List<IncomingVoiceCallEvent>>(emptyList())
  val detectedVoiceCalls: StateFlow<List<IncomingVoiceCallEvent>> = _detectedVoiceCalls.asStateFlow()

  fun setServiceConnected(connected: Boolean) {
    _isAccessibilityServiceConnected.value = connected
  }

  fun setNotificationListenerConnected(connected: Boolean) {
    _isNotificationListenerConnected.value = connected
  }

  fun updateScreenSnapshot(snapshot: ScreenSnapshot) {
    _latestScreenSnapshot.value = snapshot
  }

  fun updateImoDiagnostic(diagnostic: ImoSendDiagnostic) {
    _lastImoDiagnostic.value = diagnostic
  }

  fun postAutomationBanner(message: String?) {
    _lastAutomationBanner.value = message
  }

  fun requestUiPage(pageKey: String?) {
    _requestedUiPage.value = pageKey
  }

  private fun normSig(s: String): String =
    s.trim().lowercase().replace(Regex("\\s+"), " ")

  fun isDuplicateNotification(signature: String, windowMs: Long = 120_000L): Boolean {
    val normKey = normSig(signature)
    val now = System.currentTimeMillis()
    val previous = recentNotificationHashes[normKey]
    if (previous != null && (now - previous) < windowMs) {
      return true
    }
    recentNotificationHashes[normKey] = now
    if (recentNotificationHashes.size > 150) {
      recentNotificationHashes.entries.removeIf { now - it.value > 15 * 60_000L }
    }
    return false
  }

  fun hasRecentlyHandledIncomingMessage(
    appLabel: String,
    senderName: String,
    messageText: String,
    windowMs: Long = 10 * 60_000L,
  ): Boolean {
    val key = "${normSig(appLabel)}|${normSig(senderName)}|${normSig(messageText)}"
    val prev = recentHandledIncomingSignatures[key] ?: return false
    return (System.currentTimeMillis() - prev) < windowMs
  }

  fun markIncomingMessageHandled(appLabel: String, senderName: String, messageText: String) {
    val now = System.currentTimeMillis()
    val key = "${normSig(appLabel)}|${normSig(senderName)}|${normSig(messageText)}"
    recentHandledIncomingSignatures[key] = now
    if (recentHandledIncomingSignatures.size > 150) {
      recentHandledIncomingSignatures.entries.removeIf { now - it.value > 30 * 60_000L }
    }
  }

  fun canAutoReplyToSender(senderKey: String, cooldownMs: Long = 45_000L): Boolean {
    val now = System.currentTimeMillis()
    val last = lastSenderReplyTime[normSig(senderKey)] ?: 0L
    return (now - last) >= cooldownMs
  }

  fun markSenderReplied(senderKey: String) {
    lastSenderReplyTime[normSig(senderKey)] = System.currentTimeMillis()
  }

  /**
   * Records a missed or incoming voice/video call cleanly, returning the newly recorded event
   * or null if this exact caller + app call alert was already recorded recently.
   */
  fun recordDetectedVoiceCall(
    appLabel: String,
    callerName: String,
    summaryBn: String,
    dedupWindowMs: Long = 3 * 60_000L,
  ): IncomingVoiceCallEvent? {
    val cleanCaller = callerName.trim().ifBlank { "কন্টাক্ট" }
    val cleanApp = appLabel.trim().ifBlank { "Messaging" }
    val sig = "${normSig(cleanApp)}|${normSig(cleanCaller)}|${normSig(summaryBn)}"
    val now = System.currentTimeMillis()
    val prev = recentVoiceCallSignatures[sig]
    if (prev != null && (now - prev) < dedupWindowMs) {
      return null
    }
    recentVoiceCallSignatures[sig] = now
    if (recentVoiceCallSignatures.size > 80) {
      recentVoiceCallSignatures.entries.removeIf { now - it.value > 30 * 60_000L }
    }
    val ev =
      IncomingVoiceCallEvent(
        callKey = "${cleanApp}_${now}_${cleanCaller.hashCode()}",
        appLabel = cleanApp,
        callerName = cleanCaller,
        summaryBn = summaryBn,
        timestampMs = now,
      )
    _detectedVoiceCalls.update { current -> (listOf(ev) + current).take(15) }
    return ev
  }

  fun dhakaTodayStartMs(nowMs: Long = System.currentTimeMillis()): Long {
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Dhaka")).apply {
      timeInMillis = nowMs
      set(java.util.Calendar.HOUR_OF_DAY, 0)
      set(java.util.Calendar.MINUTE, 0)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
  }

  fun isTodayInDhaka(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
    val start = dhakaTodayStartMs(nowMs)
    return timestampMs in start..(start + 86_400_000L)
  }

  fun formatDhakaClockTime(timestampMs: Long): String {
    val fmt = java.text.SimpleDateFormat("hh:mm a (dd MMM)", java.util.Locale.US)
    fmt.timeZone = java.util.TimeZone.getTimeZone("Asia/Dhaka")
    return fmt.format(java.util.Date(timestampMs))
  }

  fun getRecentVoiceCalls(
    withinMs: Long = 24 * 60 * 60_000L,
    todayOnly: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
  ): List<IncomingVoiceCallEvent> {
    val cutoff = nowMs - withinMs
    return _detectedVoiceCalls.value.filter { ev ->
      val recent = ev.timestampMs >= cutoff
      if (todayOnly) recent && isTodayInDhaka(ev.timestampMs, nowMs) else recent
    }
  }

  fun getTodayPendingOrRecentMessages(
    appFilter: String = "",
    todayOnly: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
  ): List<IncomingMessageEvent> {
    val cleanApp = appFilter.trim().lowercase()
    return _pendingMessages.value.filter { ev ->
      val appOk = cleanApp.isBlank() || ev.appLabel.lowercase().contains(cleanApp)
      val dayOk = !todayOnly || isTodayInDhaka(ev.timestamp, nowMs)
      appOk && dayOk
    }
  }

  fun formatRecentActivityReportBn(
    appFilter: String = "",
    todayOnly: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
  ): String {
    val msgs = getTodayPendingOrRecentMessages(appFilter, todayOnly, nowMs)
    val calls = getRecentVoiceCalls(todayOnly = todayOnly, nowMs = nowMs).filter { c ->
      appFilter.isBlank() || c.appLabel.lowercase().contains(appFilter.trim().lowercase())
    }
    val scopeLabel = if (todayOnly) "আজকের (Asia/Dhaka)" else "সাম্প্রতিক"
    return buildString {
      if (msgs.isEmpty() && calls.isEmpty()) {
        append("$scopeLabel কোনো নতুন WhatsApp/imo/Messenger মেসেজ বা ইন-অ্যাপ কল পাওয়া যায়নি বস।")
      } else {
        if (msgs.isNotEmpty()) {
          appendLine("📩 $scopeLabel মেসেজ (${msgs.size}টি):")
          msgs.take(10).forEachIndexed { idx, m ->
            appendLine("${idx + 1}. [${m.appLabel}] ${m.senderName} (${formatDhakaClockTime(m.timestamp)}): \"${m.messageText}\" [স্ট্যাটাস: ${m.status.name}]")
          }
        }
        if (calls.isNotEmpty()) {
          appendLine("📞 $scopeLabel ভয়েস/ভিডিও কল (${calls.size}টি):")
          calls.take(8).forEachIndexed { idx, c ->
            appendLine("${idx + 1}. [${c.appLabel}] ${c.callerName} (${formatDhakaClockTime(c.timestampMs)}): ${c.summaryBn}")
          }
        }
      }
    }.trim()
  }

  fun registerIncomingMessage(event: IncomingMessageEvent, payload: PendingReplyPayload?) {
    if (payload != null) {
      replyPayloads[event.eventKey] = payload
    }
    _pendingMessages.update { current ->
      (listOf(event) + current.filterNot { it.eventKey == event.eventKey }).take(20)
    }
  }

  fun updateIncomingMessageReplyText(eventKey: String, newReply: String) {
    _pendingMessages.update { list ->
      list.map { item ->
        if (item.eventKey == eventKey) item.copy(suggestedReply = newReply) else item
      }
    }
  }

  fun updateIncomingMessageStatus(eventKey: String, status: IncomingReplyStatus) {
    _pendingMessages.update { list ->
      list.map { item -> if (item.eventKey == eventKey) item.copy(status = status) else item }
    }
    if (status == IncomingReplyStatus.SENT ||
      status == IncomingReplyStatus.AUTO_SENT ||
      status == IncomingReplyStatus.DISMISSED
    ) {
      replyPayloads.remove(eventKey)
    }
  }

  const val MESSAGE_REPLY_TTL_MS = 20 * 60_000L

  fun pruneExpiredPendingMessages(nowMs: Long = System.currentTimeMillis()) {
    val expiredKeys = mutableListOf<String>()
    _pendingMessages.update { list ->
      list.map { item ->
        if (item.status == IncomingReplyStatus.PENDING_PERMISSION && (nowMs - item.timestamp) > MESSAGE_REPLY_TTL_MS) {
          expiredKeys.add(item.eventKey)
          item.copy(status = IncomingReplyStatus.DISMISSED)
        } else {
          item
        }
      }
    }
    expiredKeys.forEach { replyPayloads.remove(it) }
  }

  fun getPendingMessage(eventKey: String): IncomingMessageEvent? {
    pruneExpiredPendingMessages()
    return _pendingMessages.value.firstOrNull { it.eventKey == eventKey }
  }

  fun getReplyPayload(eventKey: String): PendingReplyPayload? = replyPayloads[eventKey]

  data class OutgoingMessageRecord(
    val appLabel: String,
    val recipientName: String,
    val messageText: String,
    val timestampMs: Long = System.currentTimeMillis(),
  )

  private val _outgoingSentMessages = MutableStateFlow<List<OutgoingMessageRecord>>(emptyList())
  val outgoingSentMessages: StateFlow<List<OutgoingMessageRecord>> = _outgoingSentMessages.asStateFlow()

  fun recordOutgoingMessage(appLabel: String, recipientName: String, messageText: String) {
    val cleanMsg = messageText.trim()
    if (cleanMsg.isEmpty()) return
    val record = OutgoingMessageRecord(
      appLabel = appLabel.ifBlank { "Messaging" },
      recipientName = recipientName.ifBlank { "অন্য প্রান্ত" },
      messageText = cleanMsg,
      timestampMs = System.currentTimeMillis(),
    )
    _outgoingSentMessages.update { current ->
      (listOf(record) + current).take(30)
    }
  }

  fun getRecentOutgoingMessages(withinMs: Long = 10 * 60_000L): List<OutgoingMessageRecord> {
    val cutoff = System.currentTimeMillis() - withinMs
    return _outgoingSentMessages.value.filter { it.timestampMs >= cutoff }
  }

  fun isDuplicateOutgoingToRecipient(
    appLabel: String,
    recipientName: String,
    messageText: String,
    windowMs: Long = 90_000L,
  ): Boolean {
    val normMsg = normSig(messageText)
    val normRec = normSig(recipientName)
    if (normMsg.isEmpty()) return false
    val cutoff = System.currentTimeMillis() - windowMs
    return _outgoingSentMessages.value.any { rec ->
      rec.timestampMs >= cutoff &&
        normSig(rec.messageText) == normMsg &&
        (appLabel.isBlank() || rec.appLabel.equals(appLabel, ignoreCase = true)) &&
        (normRec.isBlank() || normSig(rec.recipientName) == normRec || rec.recipientName.equals("অন্য প্রান্ত"))
    }
  }

  fun isDuplicateOutgoingEcho(appLabel: String, text: String, windowMs: Long = 90_000L): Boolean {
    val norm = normSig(text)
    if (norm.isEmpty()) return false
    val cutoff = System.currentTimeMillis() - windowMs
    return _outgoingSentMessages.value.any { rec ->
      rec.timestampMs >= cutoff &&
        normSig(rec.messageText) == norm &&
        (appLabel.isBlank() || rec.appLabel.equals(appLabel, ignoreCase = true))
    }
  }

  fun clearDismissedMessages() {
    _pendingMessages.update { list ->
      list.filter { it.status == IncomingReplyStatus.PENDING_PERMISSION || it.status == IncomingReplyStatus.SENDING }
    }
  }
}

enum class TemporalRecencyCategory {
  TODAY,
  YESTERDAY,
  OLDER,
}

data class TemporalContextSnapshot(
  val todayLabelBn: String,
  val yesterdayLabelBn: String,
  val previousDayLabelBn: String,
  val todayDayEn: String,
  val todayDayBn: String,
  val yesterdayDayEn: String,
  val yesterdayDayBn: String,
  val currentDateIso: String,
  val currentTimeFormatted: String,
  val localTimeZoneId: String,
  val allDaysOfWeekEn: List<String>,
  val allDaysOfWeekBn: List<String>,
  val summaryLineBn: String,
)

object LxrTemporalContextHelper {
  val ALL_DAYS_EN =
    listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

  val ALL_DAYS_BN =
    listOf("রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার")

  private val DHAKA_TZ: java.util.TimeZone = java.util.TimeZone.getTimeZone("Asia/Dhaka")

  fun dayNameBnForCalendarDay(dayOfWeek: Int): String =
    when (dayOfWeek) {
      java.util.Calendar.SUNDAY -> "রবিবার"
      java.util.Calendar.MONDAY -> "সোমবার"
      java.util.Calendar.TUESDAY -> "মঙ্গলবার"
      java.util.Calendar.WEDNESDAY -> "বুধবার"
      java.util.Calendar.THURSDAY -> "বৃহস্পতিবার"
      java.util.Calendar.FRIDAY -> "শুক্রবার"
      java.util.Calendar.SATURDAY -> "শনিবার"
      else -> "আজ"
    }

  fun dayNameEnForCalendarDay(dayOfWeek: Int): String =
    when (dayOfWeek) {
      java.util.Calendar.SUNDAY -> "Sunday"
      java.util.Calendar.MONDAY -> "Monday"
      java.util.Calendar.TUESDAY -> "Tuesday"
      java.util.Calendar.WEDNESDAY -> "Wednesday"
      java.util.Calendar.THURSDAY -> "Thursday"
      java.util.Calendar.FRIDAY -> "Friday"
      java.util.Calendar.SATURDAY -> "Saturday"
      else -> "Today"
    }

  fun capture(
    nowMs: Long = System.currentTimeMillis(),
    timeZone: java.util.TimeZone = DHAKA_TZ,
  ): TemporalContextSnapshot {
    val todayCal = java.util.Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
    val yesterdayCal = java.util.Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMs
      add(java.util.Calendar.DAY_OF_YEAR, -1)
    }
    val prevCal = java.util.Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMs
      add(java.util.Calendar.DAY_OF_YEAR, -2)
    }
    val todayEn = dayNameEnForCalendarDay(todayCal.get(java.util.Calendar.DAY_OF_WEEK))
    val todayBn = dayNameBnForCalendarDay(todayCal.get(java.util.Calendar.DAY_OF_WEEK))
    val yestEn = dayNameEnForCalendarDay(yesterdayCal.get(java.util.Calendar.DAY_OF_WEEK))
    val yestBn = dayNameBnForCalendarDay(yesterdayCal.get(java.util.Calendar.DAY_OF_WEEK))
    val prevEn = dayNameEnForCalendarDay(prevCal.get(java.util.Calendar.DAY_OF_WEEK))
    val prevBn = dayNameBnForCalendarDay(prevCal.get(java.util.Calendar.DAY_OF_WEEK))

    val dateIsoFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { this.timeZone = timeZone }
    val timeFmt = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.US).apply { this.timeZone = timeZone }
    val dateIso = dateIsoFmt.format(java.util.Date(nowMs))
    val timeStr = timeFmt.format(java.util.Date(nowMs))
    val localTz = java.util.TimeZone.getDefault().id
    val summary =
      "আজ (Today): $todayBn / $todayEn ($dateIso, $timeStr, ${timeZone.id} | LocalTZ: $localTz) | গতকাল (Yesterday): $yestBn / $yestEn | পূর্বের দিন (Previous Day): $prevBn / $prevEn"
    return TemporalContextSnapshot(
      todayLabelBn = "আজ ($todayBn / $todayEn)",
      yesterdayLabelBn = "গতকাল ($yestBn / $yestEn)",
      previousDayLabelBn = "পূর্বের দিন ($prevBn / $prevEn)",
      todayDayEn = todayEn,
      todayDayBn = todayBn,
      yesterdayDayEn = yestEn,
      yesterdayDayBn = yestBn,
      currentDateIso = dateIso,
      currentTimeFormatted = timeStr,
      localTimeZoneId = localTz,
      allDaysOfWeekEn = ALL_DAYS_EN,
      allDaysOfWeekBn = ALL_DAYS_BN,
      summaryLineBn = summary,
    )
  }

  fun classifyTimestamp(
    timestampMs: Long,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: java.util.TimeZone = DHAKA_TZ,
  ): TemporalRecencyCategory {
    val calNow = java.util.Calendar.getInstance(timeZone).apply {
      timeInMillis = nowMs
      set(java.util.Calendar.HOUR_OF_DAY, 0)
      set(java.util.Calendar.MINUTE, 0)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val todayStart = calNow.timeInMillis
    val tomorrowStart = todayStart + 86_400_000L
    val yesterdayStart = todayStart - 86_400_000L
    return when {
      timestampMs in todayStart until tomorrowStart -> TemporalRecencyCategory.TODAY
      timestampMs in yesterdayStart until todayStart -> TemporalRecencyCategory.YESTERDAY
      else -> TemporalRecencyCategory.OLDER
    }
  }

  fun filterMessagesForBossQuery(
    events: List<IncomingMessageEvent>,
    includePreviousDays: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
  ): List<IncomingMessageEvent> {
    if (includePreviousDays) return events
    return events.filter { classifyTimestamp(it.timestamp, nowMs) == TemporalRecencyCategory.TODAY }
  }

  fun buildCompactSystemPromptLine(nowMs: Long = System.currentTimeMillis()): String =
    capture(nowMs).summaryLineBn
}

data class MessageUnderstandingAnalysis(
  val language: String,
  val intent: String,
  val tone: String,
  val isUrgent: Boolean,
  val summaryBn: String,
)

object LxrMessageUnderstandingHelper {
  fun analyzeIncomingMessage(senderName: String, messageText: String): MessageUnderstandingAnalysis {
    val clean = messageText.trim()
    val hasBn = clean.any { it in '\u0980'..'\u09FF' }
    val hasEn = clean.any { it in 'a'..'z' || it in 'A'..'Z' }
    val lang =
      when {
        hasBn && hasEn -> "mixed"
        hasBn -> "bn"
        else -> "en"
      }
    val low = clean.lowercase()
    val isUrgent =
      listOf("urgent", "asap", "fast", "quick", "now", "জরুরি", "তাড়াতাড়ি", "এখনই", "দ্রুত", "কল", "call").any {
        low.contains(it)
      }
    val intent =
      when {
        clean.contains("?") || listOf("কী", "কি", "কেন", "কখন", "কোথায়", "what", "when", "where", "why", "how", "kemon").any { low.contains(it) } ->
          "question"
        isUrgent || listOf("please", "দাও", "করো", "পাঠাও", "বলো", "need", "help", "সাহায্য").any { low.contains(it) } ->
          "request"
        listOf("assalamu", "সালাম", "hello", "hi", "hey", "কেমন", "হ্যালো").any { low.contains(it) } ->
          "greeting"
        else -> "info"
      }
    val tone =
      when {
        isUrgent -> "urgent"
        listOf("please", "দয়া", "ধন্যবাদ", "thanks", "thank you", "আপনি", "ভাই").any { low.contains(it) } -> "polite"
        else -> "casual"
      }
    val summary =
      "${senderName.ifBlank { "প্রেরক" }} ($lang/$tone/$intent): \"${clean.take(120)}\""
    return MessageUnderstandingAnalysis(
      language = lang,
      intent = intent,
      tone = tone,
      isUrgent = isUrgent,
      summaryBn = summary,
    )
  }
}
