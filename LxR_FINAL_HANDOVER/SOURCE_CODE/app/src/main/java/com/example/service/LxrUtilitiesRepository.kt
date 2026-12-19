package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import com.example.data.AutomationControlState
import com.example.data.Store
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min
import org.json.JSONArray
import org.json.JSONObject

enum class LoanDirection(val labelBn: String) {
  GAVE("আমি দিয়েছি (পাবো)"),
  TOOK("আমি নিয়েছি (দিবো)"),
}

data class LoanRecord(
  val id: String,
  val person: String,
  val direction: LoanDirection,
  val amountTaka: Double,
  val paidTaka: Double = 0.0,
  val phone: String = "",
  val dueDateLabel: String = "",
  val note: String = "",
  val createdAtMs: Long = System.currentTimeMillis(),
) {
  val remainingTaka: Double
    get() = (amountTaka - paidTaka).coerceAtLeast(0.0)

  val isSettled: Boolean
    get() = remainingTaka <= 0.01
}

data class MessExpenseItem(
  val id: String,
  val memberName: String,
  val itemNote: String,
  val amountTaka: Double,
  val createdAtMs: Long = System.currentTimeMillis(),
)

data class MessSettlementTransfer(
  val fromMember: String,
  val toMember: String,
  val amountTaka: Double,
)

data class SafetyDecision(
  val allowed: Boolean,
  val reasonBn: String,
  val isSensitive: Boolean = false,
  val holdUntilMs: Long = 0L,
)

data class RootCheckResult(
  val isRooted: Boolean,
  val detailBn: String,
)

data class WakeSample(
  val index: Int,
  val phrase: String,
  val amplitudeScore: Float,
  val recordedAtMs: Long,
)

object LxrUtilitiesRepository {
  private const val PREF_NAME = "lxr_utilities_v252"
  private const val KEY_LOANS = "loans_json"
  private const val KEY_MESS = "mess_expenses_json"
  private const val KEY_AUDIT = "automation_audit_json"
  private const val KEY_HOLD_PREFIX = "safety_hold_"
  private const val HOLD_DURATION_MS = 24L * 60L * 60L * 1000L

  private fun prefs(c: Context) = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

  // --- 1. Loan Tracker (হাওলাতের হিসাব) ---

  @Synchronized
  fun loadLoans(c: Context): List<LoanRecord> {
    val raw = prefs(c).getString(KEY_LOANS, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            LoanRecord(
              id = o.optString("id", UUID.randomUUID().toString()),
              person = o.optString("person", "অজানা"),
              direction =
                LoanDirection.entries.firstOrNull { it.name == o.optString("direction") }
                  ?: LoanDirection.GAVE,
              amountTaka = o.optDouble("amountTaka", 0.0).coerceAtLeast(0.0),
              paidTaka = o.optDouble("paidTaka", 0.0).coerceAtLeast(0.0),
              phone = o.optString("phone", ""),
              dueDateLabel = o.optString("dueDateLabel", ""),
              note = o.optString("note", ""),
              createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
            )
          )
        }
      }.sortedByDescending { it.createdAtMs }
    }.getOrDefault(emptyList())
  }

  @Synchronized
  private fun saveLoans(c: Context, items: List<LoanRecord>) {
    val arr = JSONArray()
    for (item in items) {
      arr.put(
        JSONObject()
          .put("id", item.id)
          .put("person", item.person)
          .put("direction", item.direction.name)
          .put("amountTaka", item.amountTaka)
          .put("paidTaka", item.paidTaka)
          .put("phone", item.phone)
          .put("dueDateLabel", item.dueDateLabel)
          .put("note", item.note)
          .put("createdAtMs", item.createdAtMs)
      )
    }
    prefs(c).edit().putString(KEY_LOANS, arr.toString()).commit()
  }

  @Synchronized
  fun addLoan(
    c: Context,
    person: String,
    direction: LoanDirection,
    amountTaka: Double,
    phone: String = "",
    dueDateLabel: String = "",
    note: String = "",
  ): LoanRecord {
    val item =
      LoanRecord(
        id = UUID.randomUUID().toString(),
        person = person.trim().ifBlank { "অজানা ব্যক্তি" },
        direction = direction,
        amountTaka = amountTaka.coerceAtLeast(0.0),
        paidTaka = 0.0,
        phone = phone.trim(),
        dueDateLabel = dueDateLabel.trim(),
        note = note.trim(),
        createdAtMs = System.currentTimeMillis(),
      )
    saveLoans(c, listOf(item) + loadLoans(c))
    return item
  }

  @Synchronized
  fun recordLoanPartPayment(c: Context, loanId: String, amountPaid: Double): LoanRecord? {
    val pay = amountPaid.coerceAtLeast(0.0)
    if (pay <= 0.0) return null
    val list = loadLoans(c).toMutableList()
    val idx = list.indexOfFirst { it.id == loanId }
    if (idx < 0) return null
    val cur = list[idx]
    val updated = cur.copy(paidTaka = (cur.paidTaka + pay).coerceAtMost(cur.amountTaka))
    list[idx] = updated
    saveLoans(c, list)
    return updated
  }

  @Synchronized
  fun deleteLoan(c: Context, loanId: String) {
    saveLoans(c, loadLoans(c).filterNot { it.id == loanId })
  }

  fun formatPhoneForBd(rawPhone: String, countryCode: String = "880"): String {
    val digits = rawPhone.filter { it.isDigit() }
    if (digits.isBlank()) return ""
    val cleanCode = countryCode.filter { it.isDigit() }.ifBlank { "880" }
    return when {
      digits.startsWith(cleanCode) -> "+$digits"
      digits.startsWith("0") && cleanCode == "880" -> "+880${digits.drop(1)}"
      digits.length == 10 && digits.startsWith("1") && cleanCode == "880" -> "+880$digits"
      else -> "+$cleanCode$digits"
    }
  }

  fun buildPoliteLoanReminderMessage(record: LoanRecord, ownerName: String = "আমি"): String {
    val rem = formatTaka(record.remainingTaka)
    val duePart = if (record.dueDateLabel.isNotBlank()) " (নির্ধারিত তারিখ: ${record.dueDateLabel})" else ""
    return if (record.direction == LoanDirection.GAVE) {
      "আসসালামু আলাইকুম ${record.person} ভাই/বন্ধু, কেমন আছেন? আমার কাছ থেকে নেওয়া হাওলাতের বাকি $rem টাকা$duePart সময়মতো পরিশোধ করলে খুব উপকার হতো। ধন্যবাদ — $ownerName"
    } else {
      "আসসালামু আলাইকুম ${record.person} ভাই/বন্ধু, আপনার কাছ থেকে নেওয়া হাওলাতের বাকি $rem টাকা$duePart আমি খুব শীঘ্রই দিয়ে দেব ইনশাআল্লাহ। ধন্যবাদ — $ownerName"
    }
  }

  fun buildWhatsAppUri(rawPhone: String, message: String, countryCode: String = "880"): Uri {
    val intl = formatPhoneForBd(rawPhone, countryCode).removePrefix("+")
    val encoded = Uri.encode(message)
    return if (intl.isNotBlank()) {
      Uri.parse("https://wa.me/$intl?text=$encoded")
    } else {
      Uri.parse("https://wa.me/?text=$encoded")
    }
  }

  fun getLoanSummaryBn(c: Context): String {
    val open = loadLoans(c).filterNot { it.isSettled }
    val receivable = open.filter { it.direction == LoanDirection.GAVE }.sumOf { it.remainingTaka }
    val payable = open.filter { it.direction == LoanDirection.TOOK }.sumOf { it.remainingTaka }
    return "বাকি পাবো: ${formatTaka(receivable)} টাকা • আমাকে দিতে হবে: ${formatTaka(payable)} টাকা (${open.size}টি সক্রিয় হিসাব)"
  }

  // --- 2. Mess Bazar (মেসের বাজারের হিসাব) ---

  @Synchronized
  fun loadMessExpenses(c: Context): List<MessExpenseItem> {
    val raw = prefs(c).getString(KEY_MESS, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            MessExpenseItem(
              id = o.optString("id", UUID.randomUUID().toString()),
              memberName = o.optString("memberName", "সদস্য"),
              itemNote = o.optString("itemNote", "বাজার"),
              amountTaka = o.optDouble("amountTaka", 0.0).coerceAtLeast(0.0),
              createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
            )
          )
        }
      }.sortedByDescending { it.createdAtMs }
    }.getOrDefault(emptyList())
  }

  @Synchronized
  private fun saveMessExpenses(c: Context, items: List<MessExpenseItem>) {
    val arr = JSONArray()
    for (item in items) {
      arr.put(
        JSONObject()
          .put("id", item.id)
          .put("memberName", item.memberName)
          .put("itemNote", item.itemNote)
          .put("amountTaka", item.amountTaka)
          .put("createdAtMs", item.createdAtMs)
      )
    }
    prefs(c).edit().putString(KEY_MESS, arr.toString()).commit()
  }

  @Synchronized
  fun addMessExpense(
    c: Context,
    memberName: String,
    itemNote: String,
    amountTaka: Double,
  ): MessExpenseItem {
    val item =
      MessExpenseItem(
        id = UUID.randomUUID().toString(),
        memberName = memberName.trim().ifBlank { "সদস্য" },
        itemNote = itemNote.trim().ifBlank { "দৈনিক বাজার" },
        amountTaka = amountTaka.coerceAtLeast(0.0),
        createdAtMs = System.currentTimeMillis(),
      )
    saveMessExpenses(c, listOf(item) + loadMessExpenses(c))
    return item
  }

  @Synchronized
  fun deleteMessExpense(c: Context, expenseId: String) {
    saveMessExpenses(c, loadMessExpenses(c).filterNot { it.id == expenseId })
  }

  fun computeMessSettlements(expenses: List<MessExpenseItem>): List<MessSettlementTransfer> {
    if (expenses.isEmpty()) return emptyList()
    val totalsByMember = LinkedHashMap<String, Double>()
    for (e in expenses) {
      val key = e.memberName.trim().ifBlank { "সদস্য" }
      totalsByMember[key] = (totalsByMember[key] ?: 0.0) + e.amountTaka
    }
    if (totalsByMember.size < 2) return emptyList()
    val totalAll = totalsByMember.values.sum()
    val avgPerMember = totalAll / totalsByMember.size.toDouble()

    data class Node(val name: String, var amount: Double)
    val debtors = mutableListOf<Node>()
    val creditors = mutableListOf<Node>()
    for ((member, spent) in totalsByMember) {
      val diff = spent - avgPerMember
      if (diff < -0.5) debtors.add(Node(member, -diff))
      else if (diff > 0.5) creditors.add(Node(member, diff))
    }
    debtors.sortByDescending { it.amount }
    creditors.sortByDescending { it.amount }

    val transfers = mutableListOf<MessSettlementTransfer>()
    var i = 0
    var j = 0
    while (i < debtors.size && j < creditors.size) {
      val pay = min(debtors[i].amount, creditors[j].amount)
      if (pay >= 1.0) {
        transfers.add(
          MessSettlementTransfer(
            fromMember = debtors[i].name,
            toMember = creditors[j].name,
            amountTaka = pay,
          )
        )
      }
      debtors[i].amount -= pay
      creditors[j].amount -= pay
      if (debtors[i].amount < 0.5) i++
      if (creditors[j].amount < 0.5) j++
    }
    return transfers
  }

  fun formatMessSummaryShareText(expenses: List<MessExpenseItem>): String {
    if (expenses.isEmpty()) return "মেসের বাজারের হিসাব এখনো ফাঁকা আছে।"
    val totals = LinkedHashMap<String, Double>()
    for (e in expenses) {
      totals[e.memberName] = (totals[e.memberName] ?: 0.0) + e.amountTaka
    }
    val grandTotal = totals.values.sum()
    val perHead = grandTotal / totals.size.coerceAtLeast(1)
    val transfers = computeMessSettlements(expenses)
    return buildString {
      appendLine("মেসের বাজারের হিসাব (LXR--AI)")
      appendLine("মোট বাজার: ${formatTaka(grandTotal)} টাকা | জনপ্রতি গড়: ${formatTaka(perHead)} টাকা")
      appendLine("--- সদস্যভিত্তিক খরচ ---")
      for ((m, v) in totals) {
        appendLine("• $m: ${formatTaka(v)} টাকা")
      }
      if (transfers.isNotEmpty()) {
        appendLine("--- কে কাকে কত দেবে ---")
        for (t in transfers) {
          appendLine("• ${t.fromMember} ➔ ${t.toMember}: ${formatTaka(t.amountTaka)} টাকা")
        }
      } else {
        appendLine("সবাই সমান খরচ করেছে — কোনো দেনা-পাওনা বাকি নেই।")
      }
    }.trim()
  }

  @Synchronized
  fun closeAndSettleMessPeriod(c: Context): String {
    val cur = loadMessExpenses(c)
    val summary = formatMessSummaryShareText(cur)
    if (cur.isNotEmpty()) {
      Store.remember(c, "[মেস বাজার ক্লোজ]: $summary")
      saveMessExpenses(c, emptyList())
    }
    return summary
  }

  // --- 3. Auto-Reply Safety Guard, Quiet Hold & Privacy Sanitizer ---

  private val SENSITIVE_KEYWORDS =
    listOf(
      "otp",
      "verification code",
      "verify code",
      "one time password",
      "passcode",
      "cvv",
      "mpin",
      "bkash pin",
      "nagad pin",
      "rocket pin",
      "ভেরিফিকেশন কোড",
      "ওটিপি",
      "পিন কোড",
      "সিকিউরিটি কোড",
    )

  private val OTP_REGEX = Regex("\\b\\d{4,8}\\b")
  private val LINK_REGEX = Regex("(https?://|wa\\.me/|bit\\.ly/|t\\.me/)", RegexOption.IGNORE_CASE)
  private val CODE_CONTEXT_REGEX = Regex("\\b(code|otp|pin|passcode|কোড|পিন|ভেরিফিকেশন)\\b", RegexOption.IGNORE_CASE)

  fun containsSensitiveOtpOrLink(text: String): Boolean {
    val low = text.lowercase()
    if (LINK_REGEX.containsMatchIn(low)) return true
    if (SENSITIVE_KEYWORDS.any { low.contains(it) }) return true
    if (CODE_CONTEXT_REGEX.containsMatchIn(low) && OTP_REGEX.containsMatchIn(low)) return true
    return false
  }

  @Synchronized
  fun evaluateAutoReplySafety(
    c: Context,
    threadKey: String,
    incomingText: String,
    nowMs: Long = System.currentTimeMillis(),
  ): SafetyDecision {
    val control = Store.automationControlState(c)
    if (control == AutomationControlState.STOPPED) {
      return SafetyDecision(allowed = false, reasonBn = "অটো-রিপ্লাই সম্পূর্ণ বন্ধ (Stop All) অবস্থায় আছে।")
    }
    if (control == AutomationControlState.PAUSED) {
      return SafetyDecision(allowed = false, reasonBn = "অটো-রিপ্লাই সাময়িক বিরতিতে (Paused) আছে।")
    }
    val holdKey = "$KEY_HOLD_PREFIX${threadKey.lowercase().trim()}"
    val existingHold = prefs(c).getLong(holdKey, 0L)
    if (existingHold > nowMs) {
      return SafetyDecision(
        allowed = false,
        reasonBn = "এই চ্যাট ২৪ ঘণ্টার সেফটি হোল্ডে আছে।",
        isSensitive = true,
        holdUntilMs = existingHold,
      )
    }
    if (containsSensitiveOtpOrLink(incomingText)) {
      val until = nowMs + HOLD_DURATION_MS
      prefs(c).edit().putLong(holdKey, until).commit()
      logAutomationEvent(
        c,
        "🛡️ সেফটি ফিল্টার: '$threadKey' চ্যাটে OTP/PIN বা লিংক পাওয়ায় ২৪ ঘণ্টার জন্য অটো-রিপ্লাই বন্ধ করা হয়েছে।",
      )
      return SafetyDecision(
        allowed = false,
        reasonBn = "OTP, পিন বা সন্দেহজনক লিংক শনাক্ত হয়েছে — চ্যাটটি ২৪ ঘণ্টার জন্য নিরাপদে নীরব রাখা হয়েছে।",
        isSensitive = true,
        holdUntilMs = until,
      )
    }
    return SafetyDecision(allowed = true, reasonBn = "নিরাপদ")
  }

  @Synchronized
  fun recordOwnerManualReply(
    c: Context,
    threadKey: String,
    nowMs: Long = System.currentTimeMillis(),
  ): Long {
    val holdKey = "$KEY_HOLD_PREFIX${threadKey.lowercase().trim()}"
    val until = nowMs + HOLD_DURATION_MS
    prefs(c).edit().putLong(holdKey, until).commit()
    logAutomationEvent(c, "✋ বস নিজেই '$threadKey'-কে উত্তর দিয়েছেন — ২৪ ঘণ্টার জন্য অটো-রিপ্লাই থামানো হলো।")
    return until
  }

  fun clearAllSafetyHolds(c: Context) {
    val sp = prefs(c)
    val ed = sp.edit()
    for (k in sp.all.keys) {
      if (k.startsWith(KEY_HOLD_PREFIX)) ed.remove(k)
    }
    ed.commit()
  }

  fun activeSafetyHoldCount(c: Context, nowMs: Long = System.currentTimeMillis()): Int =
    prefs(c).all.count { (k, v) -> k.startsWith(KEY_HOLD_PREFIX) && (v as? Long ?: 0L) > nowMs }

  fun sanitizeOutgoingMessage(rawText: String): String {
    var out = rawText
    out = out.replace(Regex("(?i)(otp|pin|passcode|cvv|পিন|কোড)\\s*[:\\-]?\\s*\\d{4,8}"), "$1: ****")
    out = out.replace(Regex("\\b\\d{12,19}\\b"), "****-****")
    return out
  }

  @Synchronized
  fun logAutomationEvent(c: Context, message: String) {
    val ts = SimpleDateFormat("HH:mm", Locale.US).format(Date())
    val arr =
      runCatching { JSONArray(prefs(c).getString(KEY_AUDIT, "[]") ?: "[]") }.getOrElse { JSONArray() }
    val next = JSONArray()
    next.put("[$ts] $message")
    for (i in 0 until min(arr.length(), 49)) {
      next.put(arr.optString(i))
    }
    prefs(c).edit().putString(KEY_AUDIT, next.toString()).commit()
  }

  fun loadAutomationEvents(c: Context): List<String> =
    runCatching {
      val arr = JSONArray(prefs(c).getString(KEY_AUDIT, "[]") ?: "[]")
      buildList {
        for (i in 0 until arr.length()) {
          val s = arr.optString(i)
          if (s.isNotBlank()) add(s)
        }
      }
    }.getOrDefault(emptyList())

  fun clearAutomationEvents(c: Context) {
    prefs(c).edit().remove(KEY_AUDIT).commit()
  }

  // --- 4. Clipboard Helper ---

  fun getClipboardText(c: Context): String =
    runCatching {
      val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
      val clip = cm.primaryClip ?: return ""
      if (clip.itemCount <= 0) return ""
      clip.getItemAt(0).coerceToText(c)?.toString()?.trim().orEmpty()
    }.getOrDefault("")

  fun copyToClipboard(c: Context, label: String, text: String): Boolean =
    runCatching {
      val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
      cm.setPrimaryClip(ClipData.newPlainText(label, text))
      true
    }.getOrDefault(false)

  // --- 5. Read-Only Root Status Check ---

  fun checkRootAccessReadOnly(): RootCheckResult {
    val suPaths = listOf("/system/xbin/su", "/system/bin/su", "/sbin/su", "/su/bin/su", "/vendor/bin/su")
    val existingBinary = suPaths.firstOrNull { path -> runCatching { java.io.File(path).exists() }.getOrDefault(false) }
    val procCheck =
      runCatching {
        val proc = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        val finished = proc.waitFor(2, TimeUnit.SECONDS)
        if (!finished) {
          proc.destroyForcibly()
          return@runCatching null
        }
        val output = proc.inputStream.bufferedReader().readText().trim()
        if (proc.exitValue() == 0 && output.contains("uid=0")) output else null
      }.getOrNull()

    return when {
      procCheck != null ->
        RootCheckResult(true, "রুট অ্যাক্সেস সক্রিয় আছে ✓ ($procCheck)")
      existingBinary != null ->
        RootCheckResult(false, "su বাইনারি পাওয়া গেছে ($existingBinary), তবে রুট অনুমতি অনুমোদিত নয় বা Magisk প্রম্পট অপেক্ষমাণ।")
      else ->
        RootCheckResult(false, "ডিভাইসটি রুট করা নয় (স্বাভাবিক নন-রুট মোডে নিরাপদে চলছে)।")
    }
  }

  // --- 6. Wake Word 5-Sample Trainer ---

  fun loadWakeSamples(c: Context): List<WakeSample> =
    runCatching {
      val arr = JSONArray(Store.wakeSamplesJson(c))
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            WakeSample(
              index = o.optInt("index", i + 1),
              phrase = o.optString("phrase", "Hey LxR"),
              amplitudeScore = o.optDouble("amplitudeScore", 0.6).toFloat(),
              recordedAtMs = o.optLong("recordedAtMs", System.currentTimeMillis()),
            )
          )
        }
      }
    }.getOrDefault(emptyList())

  @Synchronized
  fun recordWakeSample(
    c: Context,
    phrase: String = "Hey LxR",
    amplitudeScore: Float = 0.65f,
  ): List<WakeSample> {
    val current = loadWakeSamples(c).toMutableList()
    val nextIdx = (current.size % 5) + 1
    if (current.size >= 5) current.removeAt(0)
    current.add(
      WakeSample(
        index = nextIdx,
        phrase = phrase.trim().ifBlank { "Hey LxR" },
        amplitudeScore = amplitudeScore.coerceIn(0.1f, 1.0f),
        recordedAtMs = System.currentTimeMillis(),
      )
    )
    val arr = JSONArray()
    current.forEachIndexed { idx, s ->
      arr.put(
        JSONObject()
          .put("index", idx + 1)
          .put("phrase", s.phrase)
          .put("amplitudeScore", s.amplitudeScore.toDouble())
          .put("recordedAtMs", s.recordedAtMs)
      )
    }
    Store.setWakeSamplesJson(c, arr.toString())
    return loadWakeSamples(c)
  }

  fun clearWakeSamples(c: Context) {
    Store.setWakeSamplesJson(c, "[]")
  }

  fun matchesWakeWordThreshold(c: Context, sampleScore: Float): Boolean {
    val sens = Store.wakeSensitivity(c)
    val samples = loadWakeSamples(c)
    val calibratedFloor =
      if (samples.isNotEmpty()) {
        val avg = samples.map { it.amplitudeScore }.average().toFloat()
        (avg * 0.72f).coerceIn(0.30f, sens.threshold)
      } else {
        sens.threshold
      }
    return abs(sampleScore) >= calibratedFloor
  }

  fun formatTaka(v: Double): String {
    return if (abs(v - v.toLong().toDouble()) < 0.01) {
      v.toLong().toString()
    } else {
      String.format(Locale.US, "%.2f", v)
    }
  }
}
