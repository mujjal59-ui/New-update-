package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import com.example.data.AutomationControlState
import com.example.data.Store
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------------------
// 1. Loan Tracker (হাওলাতের হিসাব)
// ---------------------------------------------------------------------------

enum class LoanDirection(val labelBn: String) {
  I_LENT("আমি দিয়েছি (পাওনা)"),
  I_BORROWED("আমি নিয়েছি (দেনা)"),
}

data class LoanEntry(
  val id: String,
  val personName: String,
  val phoneRaw: String,
  val phoneNormalized: String,
  val direction: LoanDirection,
  val amount: Double,
  val settledAmount: Double = 0.0,
  val dueEpochMs: Long = 0L,
  val note: String = "",
  val createdAtMs: Long = System.currentTimeMillis(),
) {
  val remaining: Double get() = (amount - settledAmount).coerceAtLeast(0.0)
  val isSettled: Boolean get() = remaining <= 0.01
}

data class LoanSummary(
  val theyOweMe: Double,
  val iOwe: Double,
  val netBalance: Double,
  val entries: List<LoanEntry>,
)

object LxrLoanTrackerStore {
  private const val PREF_NAME = "lxr_loans_v1"
  private const val KEY_JSON = "loans_json"

  private val _summary = MutableStateFlow(LoanSummary(0.0, 0.0, 0.0, emptyList()))
  val summary: StateFlow<LoanSummary> = _summary.asStateFlow()

  fun normalizeBdPhone(raw: String, defaultCountryCode: String = "880"): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    val digits = trimmed.filter { it.isDigit() }
    if (digits.isEmpty()) return ""
    val cc = defaultCountryCode.filter { it.isDigit() }.ifBlank { "880" }
    return when {
      trimmed.startsWith("+") -> "+$digits"
      digits.startsWith(cc) -> "+$digits"
      digits.startsWith("0") && digits.length >= 10 -> "+$cc${digits.drop(1)}"
      digits.length == 10 && digits.startsWith("1") -> "+$cc$digits"
      else -> "+$digits"
    }
  }

  @Synchronized
  fun refresh(ctx: Context): LoanSummary {
    val entries = loadLocked(ctx)
    return publishLocked(entries)
  }

  @Synchronized
  fun addLoan(
    ctx: Context,
    personName: String,
    phoneRaw: String,
    direction: LoanDirection,
    amount: Double,
    dueEpochMs: Long = 0L,
    note: String = "",
  ): LoanEntry {
    val cleanName = personName.trim().ifBlank { "অজানা ব্যক্তি" }
    val cleanAmount = amount.coerceAtLeast(0.0)
    val cc = Store.bdCountryCode(ctx)
    val normalized = normalizeBdPhone(phoneRaw, cc)
    val id = "loan_${System.currentTimeMillis()}_${(cleanName.hashCode() and 0xFFF)}"
    val entry =
      LoanEntry(
        id = id,
        personName = cleanName,
        phoneRaw = phoneRaw.trim(),
        phoneNormalized = normalized,
        direction = direction,
        amount = cleanAmount,
        settledAmount = 0.0,
        dueEpochMs = dueEpochMs.coerceAtLeast(0L),
        note = note.trim(),
      )
    val list = loadLocked(ctx).toMutableList()
    list.add(0, entry)
    saveLocked(ctx, list)
    publishLocked(list)

    if (dueEpochMs > System.currentTimeMillis() + 5_000L) {
      val delaySec = ((dueEpochMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(10L)
      val msgTitle =
        if (direction == LoanDirection.I_LENT) "$cleanName-এর কাছে ${cleanAmount.toLong()} টাকা পাওনা মনে করিয়ে দাও"
        else "$cleanName-কে ${cleanAmount.toLong()} টাকা পরিশোধ করার সময়"
      runCatching {
        LxrDeviceAndHardwareEngine.scheduleExactReminder(
          ctx = ctx,
          title = msgTitle,
          delaySeconds = delaySec,
          mode = "reminder",
        )
      }
    }
    return entry
  }

  @Synchronized
  fun recordPayment(ctx: Context, loanId: String, paidAmount: Double): LoanSummary {
    val delta = paidAmount.coerceAtLeast(0.0)
    val list =
      loadLocked(ctx).map { e ->
        if (e.id == loanId) {
          e.copy(settledAmount = (e.settledAmount + delta).coerceAtMost(e.amount))
        } else e
      }
    saveLocked(ctx, list)
    return publishLocked(list)
  }

  @Synchronized
  fun settleFull(ctx: Context, loanId: String): LoanSummary {
    val list =
      loadLocked(ctx).map { e ->
        if (e.id == loanId) e.copy(settledAmount = e.amount) else e
      }
    saveLocked(ctx, list)
    return publishLocked(list)
  }

  @Synchronized
  fun deleteLoan(ctx: Context, loanId: String): LoanSummary {
    val list = loadLocked(ctx).filterNot { it.id == loanId }
    saveLocked(ctx, list)
    return publishLocked(list)
  }

  fun buildWhatsAppReminderUri(entry: LoanEntry): Uri? {
    val digits = entry.phoneNormalized.filter { it.isDigit() }
    if (digits.length < 8) return null
    val rem = entry.remaining.toLong()
    val text =
      "আসসালামু আলাইকুম ${entry.personName}, সুবিধামতো সময়ে আমাদের ${rem} টাকার হিসাবটি একটু দেখে নিলে ভালো হতো। ধন্যবাদ।"
    return Uri.parse("https://wa.me/$digits?text=${Uri.encode(text)}")
  }

  private fun publishLocked(entries: List<LoanEntry>): LoanSummary {
    val theyOwe = entries.filter { it.direction == LoanDirection.I_LENT }.sumOf { it.remaining }
    val iOwe = entries.filter { it.direction == LoanDirection.I_BORROWED }.sumOf { it.remaining }
    val snap = LoanSummary(theyOweMe = theyOwe, iOwe = iOwe, netBalance = theyOwe - iOwe, entries = entries)
    _summary.value = snap
    return snap
  }

  private fun loadLocked(ctx: Context): List<LoanEntry> {
    val raw = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_JSON, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        LoanEntry(
          id = o.optString("id"),
          personName = o.optString("personName"),
          phoneRaw = o.optString("phoneRaw"),
          phoneNormalized = o.optString("phoneNormalized"),
          direction =
            if (o.optString("direction") == LoanDirection.I_BORROWED.name) LoanDirection.I_BORROWED
            else LoanDirection.I_LENT,
          amount = o.optDouble("amount", 0.0),
          settledAmount = o.optDouble("settledAmount", 0.0),
          dueEpochMs = o.optLong("dueEpochMs", 0L),
          note = o.optString("note"),
          createdAtMs = o.optLong("createdAtMs", 0L),
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun saveLocked(ctx: Context, list: List<LoanEntry>) {
    val arr = JSONArray()
    list.forEach { e ->
      arr.put(
        JSONObject()
          .put("id", e.id)
          .put("personName", e.personName)
          .put("phoneRaw", e.phoneRaw)
          .put("phoneNormalized", e.phoneNormalized)
          .put("direction", e.direction.name)
          .put("amount", e.amount)
          .put("settledAmount", e.settledAmount)
          .put("dueEpochMs", e.dueEpochMs)
          .put("note", e.note)
          .put("createdAtMs", e.createdAtMs)
      )
    }
    ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_JSON, arr.toString()).commit()
  }
}

// ---------------------------------------------------------------------------
// 2. Mess Bazar Split Calculator (মেসের বাজারের হিসাব)
// ---------------------------------------------------------------------------

data class MessMember(
  val id: String,
  val name: String,
  val phone: String = "",
)

data class MessExpense(
  val id: String,
  val memberName: String,
  val itemNote: String,
  val amount: Double,
  val createdAtMs: Long = System.currentTimeMillis(),
)

data class MessMemberBalance(
  val member: MessMember,
  val spent: Double,
  val netDiff: Double, // positive = gets money back, negative = needs to pay
)

data class MessTransfer(
  val fromName: String,
  val toName: String,
  val amount: Double,
)

data class MessBazarSummary(
  val members: List<MessMember>,
  val expenses: List<MessExpense>,
  val totalSpent: Double,
  val memberCount: Int,
  val averageEach: Double,
  val balances: List<MessMemberBalance>,
  val settlements: List<MessTransfer>,
)

object LxrMessBazarStore {
  private const val PREF_NAME = "lxr_mess_bazar_v1"
  private const val KEY_MEMBERS = "members_json"
  private const val KEY_EXPENSES = "expenses_json"

  private val _summary =
    MutableStateFlow(MessBazarSummary(emptyList(), emptyList(), 0.0, 0, 0.0, emptyList(), emptyList()))
  val summary: StateFlow<MessBazarSummary> = _summary.asStateFlow()

  fun computeSettlements(balances: List<MessMemberBalance>): List<MessTransfer> {
    data class Node(val name: String, var amount: Double)
    val debtors = balances.filter { it.netDiff < -0.01 }.map { Node(it.member.name, -it.netDiff) }.sortedByDescending { it.amount }.toMutableList()
    val creditors = balances.filter { it.netDiff > 0.01 }.map { Node(it.member.name, it.netDiff) }.sortedByDescending { it.amount }.toMutableList()
    val transfers = mutableListOf<MessTransfer>()
    var i = 0
    var j = 0
    while (i < debtors.size && j < creditors.size) {
      val d = debtors[i]
      val c = creditors[j]
      val pay = min(d.amount, c.amount)
      if (pay >= 0.5) {
        transfers.add(MessTransfer(fromName = d.name, toName = c.name, amount = kotlin.math.round(pay * 100.0) / 100.0))
      }
      d.amount -= pay
      c.amount -= pay
      if (d.amount <= 0.01) i++
      if (c.amount <= 0.01) j++
    }
    return transfers
  }

  @Synchronized
  fun refresh(ctx: Context): MessBazarSummary {
    val members = loadMembersLocked(ctx)
    val expenses = loadExpensesLocked(ctx)
    return publishLocked(members, expenses)
  }

  @Synchronized
  fun addMember(ctx: Context, name: String, phoneRaw: String = ""): MessBazarSummary {
    val cleanName = name.trim()
    val members = loadMembersLocked(ctx).toMutableList()
    if (cleanName.isNotBlank() && members.none { it.name.equals(cleanName, ignoreCase = true) }) {
      val cc = Store.bdCountryCode(ctx)
      val norm = LxrLoanTrackerStore.normalizeBdPhone(phoneRaw, cc)
      members.add(MessMember("mem_${System.currentTimeMillis()}_${members.size}", cleanName, norm))
      saveMembersLocked(ctx, members)
    }
    return publishLocked(members, loadExpensesLocked(ctx))
  }

  @Synchronized
  fun removeMember(ctx: Context, memberId: String): MessBazarSummary {
    val members = loadMembersLocked(ctx).filterNot { it.id == memberId }
    saveMembersLocked(ctx, members)
    return publishLocked(members, loadExpensesLocked(ctx))
  }

  @Synchronized
  fun addExpense(ctx: Context, memberName: String, itemNote: String, amount: Double): MessBazarSummary {
    val cleanMember = memberName.trim()
    val cleanAmt = amount.coerceAtLeast(0.0)
    if (cleanMember.isBlank() || cleanAmt <= 0.0) return refresh(ctx)

    val members = loadMembersLocked(ctx).toMutableList()
    if (members.none { it.name.equals(cleanMember, ignoreCase = true) }) {
      members.add(MessMember("mem_${System.currentTimeMillis()}_${members.size}", cleanMember, ""))
      saveMembersLocked(ctx, members)
    }

    val expenses = loadExpensesLocked(ctx).toMutableList()
    expenses.add(
      0,
      MessExpense(
        id = "exp_${System.currentTimeMillis()}_${expenses.size}",
        memberName = cleanMember,
        itemNote = itemNote.trim().ifBlank { "বাজার" },
        amount = cleanAmt,
      ),
    )
    saveExpensesLocked(ctx, expenses)
    return publishLocked(members, expenses)
  }

  @Synchronized
  fun deleteExpense(ctx: Context, expenseId: String): MessBazarSummary {
    val expenses = loadExpensesLocked(ctx).filterNot { it.id == expenseId }
    saveExpensesLocked(ctx, expenses)
    return publishLocked(loadMembersLocked(ctx), expenses)
  }

  @Synchronized
  fun clearExpensesOnly(ctx: Context): MessBazarSummary {
    saveExpensesLocked(ctx, emptyList())
    return publishLocked(loadMembersLocked(ctx), emptyList())
  }

  fun buildShareReportText(summary: MessBazarSummary): String = buildString {
    appendLine("মেসের বাজারের হিসাব রিপোর্ট")
    appendLine("মোট বাজার: ${summary.totalSpent.toLong()} টাকা | সদস্য: ${summary.memberCount} জন | গড় মাথাপিছু: ${"%.1f".format(Locale.US, summary.averageEach)} টাকা")
    appendLine()
    summary.balances.forEach { b ->
      val diffLong = kotlin.math.round(b.netDiff).toLong()
      val tag = if (diffLong >= 0) "+$diffLong (পাবে)" else "$diffLong (দেবে)"
      appendLine("• ${b.member.name}: খরচ ${b.spent.toLong()} টাকা | $tag")
    }
    if (summary.settlements.isNotEmpty()) {
      appendLine()
      appendLine("কে কাকে কত টাকা দেবে:")
      summary.settlements.forEach { t ->
        appendLine("→ ${t.fromName} ➔ ${t.toName}: ${kotlin.math.round(t.amount).toLong()} টাকা")
      }
    }
  }.trim()

  private fun publishLocked(members: List<MessMember>, expenses: List<MessExpense>): MessBazarSummary {
    val total = expenses.sumOf { it.amount }
    val count = members.size
    val avg = if (count > 0) total / count.toDouble() else 0.0
    val balances =
      members.map { m ->
        val spent = expenses.filter { it.memberName.equals(m.name, ignoreCase = true) }.sumOf { it.amount }
        MessMemberBalance(member = m, spent = spent, netDiff = spent - avg)
      }
    val settlements = computeSettlements(balances)
    val snap = MessBazarSummary(members, expenses, total, count, avg, balances, settlements)
    _summary.value = snap
    return snap
  }

  private fun loadMembersLocked(ctx: Context): List<MessMember> {
    val raw = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_MEMBERS, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        MessMember(o.optString("id"), o.optString("name"), o.optString("phone"))
      }
    }.getOrDefault(emptyList())
  }

  private fun saveMembersLocked(ctx: Context, list: List<MessMember>) {
    val arr = JSONArray()
    list.forEach { m -> arr.put(JSONObject().put("id", m.id).put("name", m.name).put("phone", m.phone)) }
    ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_MEMBERS, arr.toString()).commit()
  }

  private fun loadExpensesLocked(ctx: Context): List<MessExpense> {
    val raw = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_EXPENSES, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        MessExpense(
          id = o.optString("id"),
          memberName = o.optString("memberName"),
          itemNote = o.optString("itemNote"),
          amount = o.optDouble("amount", 0.0),
          createdAtMs = o.optLong("createdAtMs", 0L),
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun saveExpensesLocked(ctx: Context, list: List<MessExpense>) {
    val arr = JSONArray()
    list.forEach { e ->
      arr.put(
        JSONObject()
          .put("id", e.id)
          .put("memberName", e.memberName)
          .put("itemNote", e.itemNote)
          .put("amount", e.amount)
          .put("createdAtMs", e.createdAtMs)
      )
    }
    ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_EXPENSES, arr.toString()).commit()
  }
}

// ---------------------------------------------------------------------------
// 3. Auto-Reply Safety Guard + Conversation State + Event Log
// ---------------------------------------------------------------------------

enum class ConversationReplyState(val labelBn: String) {
  ACTIVE("সক্রিয় (Active)"),
  PAUSED("বিরতি (Paused)"),
  STOPPED_BY_OWNER("বন্ধ করা হয়েছে"),
  BLOCKED("ব্লকড (Blocked)"),
  QUIET_24H("২৪ ঘণ্টা নীরব (OTP/লিংক)"),
}

data class MonitoredConversation(
  val chatKey: String,
  val senderName: String,
  val appLabel: String,
  val state: ConversationReplyState,
  val updatedAtMs: Long,
  val quietUntilMs: Long = 0L,
)

data class AutoReplyAuditEvent(
  val id: String,
  val timestampLabel: String,
  val appLabel: String,
  val senderName: String,
  val status: String,
  val summary: String,
)

data class SafetyCheckResult(
  val allowed: Boolean,
  val blockReasonBn: String = "",
  val trigger24hQuietHold: Boolean = false,
)

object LxrAutoReplySafetyGuard {
  private const val PREF_NAME = "lxr_ar_guard_v1"
  private const val KEY_CHATS = "chats_json"
  private const val KEY_EVENTS = "events_json"
  private const val QUIET_24H_MS = 24L * 60L * 60L * 1000L

  private val URL_REGEX = Regex("""(https?://\S+|www\.\S+\.[a-z]{2,}|\b(?:bit\.ly|tinyurl\.com|t\.co|wa\.me|goo\.gl)/\S*)""", RegexOption.IGNORE_CASE)
  private val OTP_KEYWORD_REGEX =
    Regex("""\b(otp|pin|verification\s*code|passcode|security\s*code|cvv|2fa|auth\s*code)\b|ওটিপি|পিন\s*কোড|ভেরিফিকেশন\s*কোড|গোপন\s*কোড""", RegexOption.IGNORE_CASE)
  private val CODE_DIGITS_REGEX = Regex("""\b\d{4,8}\b""")
  private val SECRET_KEY_REGEX = Regex("""(AIza[0-9A-Za-z\-_]{16,}|sk-[A-Za-z0-9]{16,}|github_pat_[A-Za-z0-9_]{16,})""")

  private val _conversations = MutableStateFlow<List<MonitoredConversation>>(emptyList())
  val conversations: StateFlow<List<MonitoredConversation>> = _conversations.asStateFlow()

  private val _events = MutableStateFlow<List<AutoReplyAuditEvent>>(emptyList())
  val events: StateFlow<List<AutoReplyAuditEvent>> = _events.asStateFlow()

  fun isSensitiveOtpOrLinkMessage(text: String): Boolean {
    val clean = text.trim()
    if (clean.isEmpty()) return false
    if (URL_REGEX.containsMatchIn(clean)) return true
    if (OTP_KEYWORD_REGEX.containsMatchIn(clean)) return true
    val lower = clean.lowercase()
    if (CODE_DIGITS_REGEX.containsMatchIn(clean) &&
      (lower.contains("code") || lower.contains("bkash") || lower.contains("nagad") || lower.contains("bank") || lower.contains("verify") || lower.contains("কোড"))
    ) {
      return true
    }
    return false
  }

  fun sanitizeReplyForPrivacy(reply: String, bannedContactNames: List<String> = emptyList()): String {
    var clean = SECRET_KEY_REGEX.replace(reply, "[গোপন]")
    bannedContactNames.filter { it.length >= 3 }.forEach { otherName ->
      clean = clean.replace(otherName, "অন্য একজন", ignoreCase = true)
    }
    return clean.trim()
  }

  @Synchronized
  fun refresh(ctx: Context) {
    _conversations.value = loadChatsLocked(ctx)
    _events.value = loadEventsLocked(ctx)
  }

  @Synchronized
  fun checkIncomingSafety(
    ctx: Context,
    chatKey: String,
    appLabel: String,
    senderName: String,
    messageText: String,
    nowMs: Long = System.currentTimeMillis(),
  ): SafetyCheckResult {
    val globalState = Store.automationControlState(ctx)
    if (globalState != AutomationControlState.ACTIVE) {
      return SafetyCheckResult(false, "অটো-রিপ্লাই এখন ${globalState.labelBn} অবস্থায় আছে।")
    }

    if (isSensitiveOtpOrLinkMessage(messageText)) {
      setConversationState(ctx, chatKey, appLabel, senderName, ConversationReplyState.QUIET_24H, nowMs + QUIET_24H_MS)
      recordEvent(ctx, appLabel, senderName, "BLOCKED_OTP_LINK", "OTP/লিঙ্ক থাকায় ২৪ ঘণ্টা নীরব হোল্ড চালু")
      return SafetyCheckResult(
        allowed = false,
        blockReasonBn = "নিরাপত্তা গার্ড: OTP/PIN/লিঙ্ক শনাক্ত হওয়ায় অটো-রিপ্লাই বন্ধ ও ২৪ ঘণ্টা নীরব রাখা হয়েছে।",
        trigger24hQuietHold = true,
      )
    }

    val chats = loadChatsLocked(ctx)
    val existing = chats.firstOrNull { it.chatKey == chatKey }
    if (existing != null) {
      when (existing.state) {
        ConversationReplyState.BLOCKED ->
          return SafetyCheckResult(false, "$senderName অটো-রিপ্লাই থেকে ব্লকড।")
        ConversationReplyState.STOPPED_BY_OWNER ->
          return SafetyCheckResult(false, "$senderName-এর জন্য অটো-রিপ্লাই বন্ধ রয়েছে।")
        ConversationReplyState.PAUSED ->
          return SafetyCheckResult(false, "$senderName-এর চ্যাট এখন Pause অবস্থায় আছে।")
        ConversationReplyState.QUIET_24H ->
          if (nowMs < existing.quietUntilMs) {
            return SafetyCheckResult(false, "২৪ ঘণ্টার নিরাপত্তা নীরব হোল্ড সক্রিয় আছে।")
          } else {
            setConversationState(ctx, chatKey, appLabel, senderName, ConversationReplyState.ACTIVE, 0L)
          }
        ConversationReplyState.ACTIVE -> Unit
      }
    } else {
      setConversationState(ctx, chatKey, appLabel, senderName, ConversationReplyState.ACTIVE, 0L)
    }

    return SafetyCheckResult(allowed = true)
  }

  @Synchronized
  fun markOwnerManualReplyDetected(ctx: Context, chatKey: String, appLabel: String, senderName: String) {
    setConversationState(ctx, chatKey, appLabel, senderName, ConversationReplyState.PAUSED, 0L)
    recordEvent(ctx, appLabel, senderName, "PAUSED_MANUAL", "বস নিজে রিপ্লাই দেওয়ায় চ্যাট অটো-পজ হয়েছে")
  }

  @Synchronized
  fun setConversationState(
    ctx: Context,
    chatKey: String,
    appLabel: String,
    senderName: String,
    newState: ConversationReplyState,
    quietUntilMs: Long = 0L,
  ) {
    val now = System.currentTimeMillis()
    val list = loadChatsLocked(ctx).filterNot { it.chatKey == chatKey }.toMutableList()
    list.add(0, MonitoredConversation(chatKey, senderName, appLabel, newState, now, quietUntilMs))
    val trimmed = list.take(60)
    saveChatsLocked(ctx, trimmed)
    _conversations.value = trimmed
  }

  @Synchronized
  fun resumeAllPaused(ctx: Context) {
    val list =
      loadChatsLocked(ctx).map { c ->
        if (c.state == ConversationReplyState.PAUSED) c.copy(state = ConversationReplyState.ACTIVE, quietUntilMs = 0L)
        else c
      }
    saveChatsLocked(ctx, list)
    _conversations.value = list
  }

  @Synchronized
  fun recordEvent(ctx: Context, appLabel: String, senderName: String, status: String, summary: String) {
    val fmt = SimpleDateFormat("dd MMM hh:mm a", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Dhaka") }
    val safeSummary = sanitizeReplyForPrivacy(summary).take(140)
    val item =
      AutoReplyAuditEvent(
        id = "ev_${System.currentTimeMillis()}",
        timestampLabel = fmt.format(Date()),
        appLabel = appLabel,
        senderName = senderName,
        status = status,
        summary = safeSummary,
      )
    val list = (listOf(item) + loadEventsLocked(ctx)).take(80)
    saveEventsLocked(ctx, list)
    _events.value = list
  }

  @Synchronized
  fun clearEvents(ctx: Context) {
    saveEventsLocked(ctx, emptyList())
    _events.value = emptyList()
  }

  private fun loadChatsLocked(ctx: Context): List<MonitoredConversation> {
    val raw = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_CHATS, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val st = ConversationReplyState.entries.firstOrNull { it.name == o.optString("state") } ?: ConversationReplyState.ACTIVE
        MonitoredConversation(
          chatKey = o.optString("chatKey"),
          senderName = o.optString("senderName"),
          appLabel = o.optString("appLabel"),
          state = st,
          updatedAtMs = o.optLong("updatedAtMs", 0L),
          quietUntilMs = o.optLong("quietUntilMs", 0L),
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun saveChatsLocked(ctx: Context, list: List<MonitoredConversation>) {
    val arr = JSONArray()
    list.forEach { c ->
      arr.put(
        JSONObject()
          .put("chatKey", c.chatKey)
          .put("senderName", c.senderName)
          .put("appLabel", c.appLabel)
          .put("state", c.state.name)
          .put("updatedAtMs", c.updatedAtMs)
          .put("quietUntilMs", c.quietUntilMs)
      )
    }
    ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_CHATS, arr.toString()).commit()
  }

  private fun loadEventsLocked(ctx: Context): List<AutoReplyAuditEvent> {
    val raw = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        AutoReplyAuditEvent(
          id = o.optString("id"),
          timestampLabel = o.optString("timestampLabel"),
          appLabel = o.optString("appLabel"),
          senderName = o.optString("senderName"),
          status = o.optString("status"),
          summary = o.optString("summary"),
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun saveEventsLocked(ctx: Context, list: List<AutoReplyAuditEvent>) {
    val arr = JSONArray()
    list.forEach { e ->
      arr.put(
        JSONObject()
          .put("id", e.id)
          .put("timestampLabel", e.timestampLabel)
          .put("appLabel", e.appLabel)
          .put("senderName", e.senderName)
          .put("status", e.status)
          .put("summary", e.summary)
      )
    }
    ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_EVENTS, arr.toString()).commit()
  }
}

// ---------------------------------------------------------------------------
// 4. Clipboard, Read-Only Root Diagnostic & 5-Sample Wake Trainer
// ---------------------------------------------------------------------------

object LxrClipboardAndRootHelper {
  fun readClipboard(ctx: Context): String {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
    val clip = cm.primaryClip ?: return ""
    if (clip.itemCount <= 0) return ""
    return clip.getItemAt(0).coerceToText(ctx)?.toString()?.trim().orEmpty()
  }

  fun writeClipboard(ctx: Context, label: String = "LXR--AI", text: String): Boolean {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    return true
  }

  fun clearClipboard(ctx: Context): Boolean {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      cm.clearPrimaryClip()
      true
    } else {
      cm.setPrimaryClip(ClipData.newPlainText("", ""))
      true
    }
  }

  data class RootCheckReport(
    val isRootAvailable: Boolean,
    val summaryBn: String,
    val uidOutput: String = "",
  )

  fun probeRootReadOnly(): RootCheckReport {
    return try {
      val proc = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
      val finished = proc.waitFor(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
      if (!finished) {
        proc.destroyForcibly()
        RootCheckReport(false, "Non-Root / অনুপলব্ধ (সুপারইউজার অনুমতি পাওয়া যায়নি)")
      } else {
        val out = BufferedReader(InputStreamReader(proc.inputStream)).readText().trim()
        val ok = proc.exitValue() == 0 && out.contains("uid=0")
        if (ok) RootCheckReport(true, "Root সক্রিয় ✓ ($out)", out)
        else RootCheckReport(false, "Non-Root স্ট্যাটাস (অ-রুট ডিভাইস; সাধারণ অনুমতিতেই নিরাপদ মোড চলছে)", out)
      }
    } catch (_: Throwable) {
      RootCheckReport(false, "Non-Root ডিভাইস (su বাইনারি নেই — সাধারণ Android নিরাপদ মোড সক্রিয়)")
    }
  }
}

object LxrWakePhraseTrainer {
  const val TARGET_SAMPLES = 5

  fun isSleepCommand(utterance: String): Boolean {
    val q = utterance.trim().lowercase()
    return q.contains("sleep lxr") || q.contains("lxr sleep") || q == "ঘুমাও" || q.contains("এখন ঘুমাও")
  }

  fun isWakeCommand(utterance: String): Boolean {
    val q = utterance.trim().lowercase()
    return q.contains("hey lxr") ||
      q.contains("wake up lxr") ||
      q.contains("হেই এল এক্স আর") ||
      q.contains("জাগো") ||
      LxrFloatingOverlayManager.containsWakeWord(q)
  }

  fun getSavedSampleCount(ctx: Context): Int {
    val raw = Store.wakeSamplesJson(ctx)
    if (raw.isBlank()) return 0
    return runCatching { JSONArray(raw).length() }.getOrDefault(0).coerceIn(0, TARGET_SAMPLES)
  }

  fun recordSignatureSample(ctx: Context, samplePhrase: String, rmsLevel: Float): Int {
    val arr =
      runCatching {
        val raw = Store.wakeSamplesJson(ctx)
        if (raw.isBlank()) JSONArray() else JSONArray(raw)
      }.getOrDefault(JSONArray())
    val obj =
      JSONObject()
        .put("phrase", samplePhrase.trim().ifBlank { "Hey LxR" })
        .put("rms", rmsLevel.toDouble())
        .put("ts", System.currentTimeMillis())
    val updated = JSONArray()
    val keepFrom = (arr.length() - (TARGET_SAMPLES - 1)).coerceAtLeast(0)
    for (i in keepFrom until arr.length()) updated.put(arr.get(i))
    updated.put(obj)
    Store.setWakeSamplesJson(ctx, updated.toString())
    return updated.length()
  }

  fun clearSamples(ctx: Context) {
    Store.setWakeSamplesJson(ctx, "")
  }
}
