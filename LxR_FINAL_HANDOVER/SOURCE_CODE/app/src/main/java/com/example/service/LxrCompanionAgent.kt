package com.example.service

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import com.example.data.RiyaState
import com.example.data.Store
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveObservationSnapshot(
  val foregroundPackage: String = "",
  val openChatName: String? = null,
  val lockPhase: LivePhoneLockPhase = LivePhoneLockPhase.UNLOCKED,
  val isLocked: Boolean = false,
  val lockSummaryBn: String = "",
  val accessibilityOn: Boolean = false,
  val notificationListenerOn: Boolean = false,
  val batteryPct: Int = -1,
  val isCharging: Boolean = false,
  val wifiOn: Boolean = false,
  val bluetoothOn: Boolean = false,
  val locationEnabled: Boolean = false,
  val soundModeLabel: String = "NORMAL",
  val flashlightOn: Boolean = false,
  val dhakaTimeBn: String = "",
  val dhakaDateBn: String = "",
  val dhakaDayBn: String = "",
  val pendingMessagesCount: Int = 0,
  val recentVoiceCallAlert: String? = null,
  val observedAtMs: Long = 0L,
) {
  fun toCompactContextBn(): String =
    buildString {
      append("অ্যাপ: ${foregroundPackage.ifBlank { "অজানা" }}")
      if (!openChatName.isNullOrBlank()) append(" | খোলা চ্যাট: $openChatName")
      if (isLocked) append(" | লক অবস্থা: ${lockPhase.name}")
      append(" | ব্যাটারি: ${if (batteryPct >= 0) "$batteryPct%" else "N/A"}${if (isCharging) "(Charging)" else ""}")
      append(" | Wi-Fi: ${if (wifiOn) "ON" else "OFF"}")
      append(" | BT: ${if (bluetoothOn) "ON" else "OFF"}")
      append(" | GPS: ${if (locationEnabled) "ON" else "OFF"}")
      append(" | Sound: $soundModeLabel")
      append(" | Accessibility: ${if (accessibilityOn) "ON" else "OFF"}")
      append(" | বাংলাদেশ সময়: $dhakaDayBn, $dhakaDateBn, $dhakaTimeBn")
      if (!recentVoiceCallAlert.isNullOrBlank()) {
        append(" | কল অ্যালার্ট: $recentVoiceCallAlert")
      }
    }
}

data class ContactLookupMatch(
  val displayName: String,
  val phoneNumber: String,
  val score: Int,
  val matchedByFirstWord: Boolean,
)

object NetworkStabilityGuard {
  fun hasValidatedInternet(cm: ConnectivityManager): Boolean {
    return try {
      val active = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(active) ?: return false
      val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      val validated =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
          true
        }
      hasInternet && validated
    } catch (_: Throwable) {
      false
    }
  }

  /** Only report offline disconnect if the phone has no other validated internet interface left. */
  fun shouldTreatNetworkLossAsOffline(hasRemainingValidatedInternet: Boolean): Boolean =
    !hasRemainingValidatedInternet

  /** Prevents false "পুনরায় সংযোগ হচ্ছে…" interruptions on healthy idle or thinking WebSockets. */
  fun shouldWatchdogReconnect(
    waitingServerReply: Boolean,
    bossTurnElapsedMs: Long,
    serverSilenceMs: Long,
    queueBytes: Long,
  ): Boolean {
    if (queueBytes > 1_200_000L) return true
    return waitingServerReply && bossTurnElapsedMs > 45_000L && serverSilenceMs > 35_000L
  }

  /** Prevents sending empty audioStreamEnd flushes when Voice Match discarded ambient noise or short blips. */
  fun shouldIgnoreEmptyTurnFlush(sentSpeechChunksThisTurn: Int): Boolean =
    sentSpeechChunksThisTurn < 2
}

object UnlockPolicyGuard {
  private val PASSIVE_OR_READONLY_TOOLS =
    setOf(
      "current_time",
      "remember",
      "search_memory",
      "web_search",
      "deep_research",
      "get_today_news_and_trending",
      "get_battery_level",
      "get_capabilities_a_to_z",
      "prepare_app_requirements",
      "build_android_app",
      "check_termux_build_status",
      "show_wake_orb",
      "lock_phone",
      "unlock_phone",
      "search_contact",
      "set_sound_mode",
      "media_control",
      "toggle_flashlight",
      "delete_memory_entry",
      "get_device_hardware_info",
      "get_live_location",
      "get_contacts_summary",
      "get_call_log_summary",
      "inspect_form_fields",
      "diagnose_and_fix_self",
      "critical_task_solve",
      "switch_camera_lens",
      "get_activity_monitor",
      "run_background_task",
      "schedule_exact_reminder",
      "dismiss_alarm",
      "list_scheduled_alarms",
      "verify_owner_identity",
      "reset_owner_verification",
    )

  /**
   * Unlocks the phone ONLY when:
   * 1) Phone main screen is genuinely locked, AND
   * 2) Either Boss gave an explicit physical UI/action/screen/messaging command (open_app, send_message,
   *    inspect_contact_chat, check_notifications, read_screen, current_screen, call_contact, etc.)
   *    OR Boss explicitly called `unlock_phone` with explicit=true.
   * Casual conversation and pure non-UI background API tools NEVER auto-unlock the phone.
   */
  fun shouldAttemptAutoUnlockBeforeTool(
    toolName: String,
    genuinelyLocked: Boolean,
    explicitUnlockArg: Boolean = false,
  ): Boolean {
    if (!genuinelyLocked) return false
    if (toolName == "unlock_phone") return explicitUnlockArg
    return toolName !in PASSIVE_OR_READONLY_TOOLS
  }
}

object LxrSpeechTranscriptSanitizer {
  private val SOUND_NOISE_TAGS =
    setOf(
      "<noise>",
      "[noise]",
      "[inaudible]",
      "[music]",
      "[silence]",
      "noise",
      "inaudible",
      "music",
      "silence",
      "hmm",
      "uh",
      "um",
      "ah",
      "eh",
      "mm",
      "উম",
      "হুম",
      "আহ",
    )

  /**
   * Flags ultra-short noise bursts or garbled fragments so LxR asks Boss clearly
   * instead of guessing or running random commands.
   */
  fun isAmbiguousNoiseFragment(transcript: String): Boolean {
    val rawLower = transcript.trim().lowercase()
    if (rawLower.isEmpty()) return true
    if (rawLower in SOUND_NOISE_TAGS) return true
    val clean =
      rawLower
        .replace(Regex("[.,!?।\\-_~`'\"()\\[\\]{}<>\\s]+"), " ")
        .trim()
    if (clean.isEmpty()) return true
    if (clean in SOUND_NOISE_TAGS) return true
    if (LxrFloatingOverlayManager.containsWakeWord(clean)) return false
    val tokens = clean.split(' ').filter { it.isNotBlank() }
    if (tokens.isEmpty()) return true
    if (tokens.size == 1 && tokens.first().length <= 1) return true
    if (tokens.all { it in SOUND_NOISE_TAGS || it.length <= 1 }) return true
    return false
  }
}

data class BossAppCommandDecision(
  val allowed: Boolean,
  val reasonBn: String,
)

/**
 * Enforces Boss's strict rule: NEVER open or launch any app unless Boss explicitly commanded it
 * in the current live turn (rejects proactive/ambient/noise/capability-question hallucinated calls).
 */
object BossAppCommandGuard {
  private val NEGATION_CUES =
    listOf(
      "খুলবে না",
      "খুলো না",
      "খুলিস না",
      "ওপেন করো না",
      "ওপেন করবে না",
      "বন্ধ করো",
      "কেন খুল",
      "খোলার দরকার নেই",
      "don't open",
      "do not open",
      "stop opening",
      "close it",
    )

  private val CAPABILITY_QUESTION_CUES =
    listOf(
      "কী কী করতে পারো",
      "কি কি করতে পারো",
      "কোন কোন অ্যাপ",
      "কোন অ্যাপ পরিচালনা",
      "what can you do",
      "which apps",
      "what apps",
      "capabilities",
    )

  private val ABILITY_QUESTION_CUES =
    listOf(
      "খুলতে পারো",
      "খুলতে পারবেন",
      "খুলতে পারিস",
      "ওপেন করতে পারো",
      "ওপেন করতে পারবেন",
      "চালু করতে পারো",
      "চালাতে পারো",
      "can you open",
      "can you launch",
      "can you use",
      "are you able to open",
      "do you know how to open",
    )

  private val ACTION_LAUNCH_CUES =
    listOf(
      "খোল",
      "খুল",
      "খুলে",
      "ওপেন",
      "চালু",
      "চালা",
      "যাও",
      "দেখা",
      "দেখি",
      "বাজা",
      "প্লে",
      "open",
      "launch",
      "start",
      "go to",
      "show",
      "play",
      "run",
      "watch",
      "listen",
      "search on",
    )

  fun isAppLaunchAuthorizedByBoss(
    requestedTarget: String,
    latestBossUtterance: String?,
    utteranceAgeMs: Long,
    isSystemPromptTurn: Boolean,
    maxCommandAgeMs: Long = 45_000L,
  ): BossAppCommandDecision {
    val cleanTarget = requestedTarget.trim()
    if (cleanTarget.isBlank()) {
      return BossAppCommandDecision(false, "কোন অ্যাপ খুলবে তার নাম স্পষ্ট নয়।")
    }
    if (isSystemPromptTurn) {
      return BossAppCommandDecision(false, "সিস্টেম/স্বয়ংক্রিয় প্রম্পট থেকে বসের নির্দেশ ছাড়া অ্যাপ ওপেন করা সম্পূর্ণ নিষিদ্ধ।")
    }
    val rawUtterance = latestBossUtterance?.trim().orEmpty()
    if (rawUtterance.isBlank() || utteranceAgeMs > maxCommandAgeMs) {
      return BossAppCommandDecision(false, "বসের সাম্প্রতিক কোনো কমান্ড পাওয়া যায়নি, তাই স্বয়ংক্রিয়ভাবে '$cleanTarget' খোলা হলো না।")
    }
    if (LxrSpeechTranscriptSanitizer.isAmbiguousNoiseFragment(rawUtterance)) {
      return BossAppCommandDecision(false, "অস্পষ্ট নয়েজ বা অসম্পূর্ণ শব্দের ওপর ভিত্তি করে অ্যাপ খোলা বন্ধ করা হয়েছে।")
    }
    val lowU = rawUtterance.lowercase()
    if (NEGATION_CUES.any { lowU.contains(it) }) {
      return BossAppCommandDecision(false, "বস অ্যাপটি খুলতে বারণ বা বন্ধ করতে বলেছেন — তাই খোলা হয়নি।")
    }
    if (ABILITY_QUESTION_CUES.any { lowU.contains(it) }) {
      return BossAppCommandDecision(false, "বস সক্ষমতা জানতে চেয়েছেন, '$cleanTarget' এখনই খুলতে বলেননি।")
    }
    val hasActionVerb = ACTION_LAUNCH_CUES.any { lowU.contains(it) }
    if (CAPABILITY_QUESTION_CUES.any { lowU.contains(it) } && !hasActionVerb) {
      return BossAppCommandDecision(false, "বস সক্ষমতা বা অ্যাপের তালিকা সম্পর্কে জানতে চেয়েছেন, কোনো অ্যাপ খুলতে বলেননি।")
    }
    val hasQuestionCue =
      lowU.contains("?") ||
        lowU.contains("কোন ") ||
        lowU.contains("কী ") ||
        lowU.contains("কিভাবে") ||
        lowU.contains("কেন") ||
        lowU.contains("কি এটা") ||
        lowU.contains("what is ") ||
        lowU.contains("which ")
    if (hasQuestionCue && !hasActionVerb) {
      return BossAppCommandDecision(false, "বস প্রশ্ন করেছেন, কোনো অ্যাপ খোলার নির্দেশ দেননি — তাই '$cleanTarget' খোলা হলো না।")
    }
    val targetLow = cleanTarget.lowercase()
    val targetTokens =
      LxrAppDiscoveryEngine.expandSearchTerms(cleanTarget)
        .filter { it.length >= 2 }
    val mentionsTarget =
      lowU.contains(targetLow) || targetTokens.any { lowU.contains(it) }
    return if (hasActionVerb || mentionsTarget) {
      BossAppCommandDecision(true, "বসের স্পষ্ট কমান্ড যাচাই হয়েছে।")
    } else {
      BossAppCommandDecision(false, "বসের কথায় '$cleanTarget' খোলার স্পষ্ট নির্দেশ মেলেনি।")
    }
  }
}

object ContactFirstWordMatcher {
  val HONORIFIC_TOKENS =
    setOf(
      "md", "md.", "mr", "mr.", "ms", "mrs", "dr", "dr.",
      "vai", "vaiya", "bhai", "boss", "sir", "manager", "sr", "sr.", "em", "fr", "helper",
      "মোঃ", "মোহাম্মদ", "ভাই", "ভাইয়া", "আপু", "স্যার", "বস", "ম্যানেজার", "হেল্পার", "ডাঃ", "ডাক্তার",
    )

  fun normalizeTokenText(raw: String): String =
    raw.lowercase()
      .replace(Regex("[.,_\\-]+"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()

  fun stripHonorifics(query: String): List<String> {
    val tokens = normalizeTokenText(query).split(" ").filter { it.isNotBlank() }
    val stripped = tokens.filter { it !in HONORIFIC_TOKENS && it.length >= 2 }
    return if (stripped.isNotEmpty()) stripped else tokens
  }

  fun latinWordToBengaliApprox(word: String): String {
    val w = word.lowercase().trim()
    if (w.isEmpty() || w.any { it in '\u0980'..'\u09FF' }) return w
    val dict =
      mapOf(
        "karim" to "করিম",
        "rahim" to "রহিম",
        "ujjal" to "উজ্জ্বল",
        "uzzal" to "উজ্জ্বল",
        "hasan" to "হাসান",
        "hossain" to "হোসেন",
        "hosen" to "হোসেন",
        "sakib" to "সাকিব",
        "shakib" to "সাকিব",
        "rakib" to "রাকিব",
        "faruk" to "ফারুক",
        "sumon" to "সুমন",
        "sujon" to "সুজন",
        "kamrul" to "কামরুল",
        "tariq" to "তারেক",
        "tareq" to "তারেক",
        "jamal" to "জামাল",
        "kamal" to "কামাল",
        "mamun" to "মামুন",
        "rasel" to "রাসেল",
        "rubel" to "রুবেল",
        "sohel" to "সোহেল",
        "arif" to "আরিফ",
        "asif" to "আসিফ",
        "imran" to "ইমরান",
        "alamin" to "আল-আমিন",
        "babu" to "বাবু",
        "rana" to "রানা",
        "shanto" to "শান্ত",
        "mehedi" to "মেহেদী",
        "mahmud" to "মাহমুদ",
        "tanvir" to "তানভীর",
        "nusrat" to "নুসরাত",
        "sadia" to "সাদিয়া",
        "mim" to "মিম",
        "jannat" to "জান্নাত",
        "ammu" to "আম্মু",
        "abbu" to "আব্বু",
      )
    dict[w]?.let { return it }
    val pairs =
      listOf(
        "sh" to "শ", "ch" to "চ", "kh" to "খ", "gh" to "ঘ", "bh" to "ভ",
        "ph" to "ফ", "th" to "থ", "dh" to "ধ", "ng" to "ং", "oo" to "ু", "ee" to "ী",
      )
    var rem = w
    val sb = StringBuilder()
    while (rem.isNotEmpty()) {
      val pair = pairs.firstOrNull { rem.startsWith(it.first) }
      if (pair != null) {
        sb.append(pair.second)
        rem = rem.drop(pair.first.length)
        continue
      }
      val ch = rem.first()
      rem = rem.drop(1)
      val atStart = sb.isEmpty()
      val mapped =
        when (ch) {
          'a' -> if (atStart) "আ" else "া"
          'e' -> if (atStart) "এ" else "ে"
          'i' -> if (atStart) "ই" else "ি"
          'o' -> if (atStart) "ও" else "ো"
          'u' -> if (atStart) "উ" else "ু"
          'k', 'q' -> "ক"
          'g' -> "গ"
          'c' -> "স"
          'j', 'z' -> "জ"
          't' -> "ত"
          'd' -> "দ"
          'n' -> "ন"
          'p' -> "প"
          'f' -> "ফ"
          'b', 'v' -> "ব"
          'm' -> "ম"
          'r' -> "র"
          'l' -> "ল"
          's' -> "স"
          'h' -> "হ"
          'y' -> "য়"
          else -> ch.toString()
        }
      sb.append(mapped)
    }
    return sb.toString()
  }

  /** Step 1.2: Always searches English/root primary token first, then Bengali fallback. */
  fun buildSearchQuerySequence(query: String): List<String> {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return emptyList()
    val stripped = stripHonorifics(cleanQuery)
    val primary = stripped.firstOrNull().orEmpty()
    val joinedStripped = stripped.joinToString(" ")
    val out = LinkedHashSet<String>()
    if (joinedStripped.isNotBlank()) out.add(joinedStripped)
    if (primary.isNotBlank()) out.add(primary)
    if (primary.isNotBlank() && primary.none { it in '\u0980'..'\u09FF' }) {
      val bn = latinWordToBengaliApprox(primary)
      if (bn.isNotBlank() && bn != primary) out.add(bn)
    }
    out.add(cleanQuery)
    return out.toList()
  }

  fun extractSearchKeywords(query: String): Pair<String, String> {
    val tokens = normalizeTokenText(query).split(" ").filter { it.isNotBlank() }
    if (tokens.isEmpty()) return "" to ""
    val firstRaw = tokens.first()
    val primaryToken =
      tokens.firstOrNull { it !in HONORIFIC_TOKENS && it.length >= 2 } ?: firstRaw
    return firstRaw to primaryToken
  }

  fun scoreCandidate(query: String, displayName: String, phoneNumber: String): Int {
    val cleanQuery = normalizeTokenText(query)
    val cleanName = normalizeTokenText(displayName)
    if (cleanQuery.isBlank() || cleanName.isBlank()) return 0

    val qCompact = cleanQuery.replace(" ", "")
    val nCompact = cleanName.replace(" ", "")
    val qDigits = query.filter { it.isDigit() }
    val nDigits = phoneNumber.filter { it.isDigit() }
    val (firstRaw, primaryFirst) = extractSearchKeywords(query)
    val nameWords = cleanName.split(" ").filter { it.isNotBlank() }
    val namePrimaryFirst = nameWords.firstOrNull { it !in HONORIFIC_TOKENS } ?: nameWords.firstOrNull().orEmpty()

    return when {
      nCompact == qCompact -> 120
      qDigits.length >= 5 && nDigits.contains(qDigits) -> 110
      cleanName.startsWith(cleanQuery) -> 100
      primaryFirst.isNotBlank() && namePrimaryFirst == primaryFirst -> 94
      primaryFirst.isNotBlank() && nameWords.firstOrNull()?.startsWith(primaryFirst) == true -> 90
      primaryFirst.isNotBlank() && namePrimaryFirst.startsWith(primaryFirst) -> 88
      firstRaw.isNotBlank() && nameWords.any { it.startsWith(firstRaw) } -> 80
      cleanName.contains(cleanQuery) -> 70
      primaryFirst.length >= 2 && cleanName.contains(primaryFirst) -> 62
      qCompact.length >= 3 && qCompact.contains(nCompact) -> 50
      else -> 0
    }
  }

  fun rankMatches(query: String, entries: List<Pair<String, String>>, maxResults: Int = 8): List<ContactLookupMatch> {
    val (_, primaryFirst) = extractSearchKeywords(query)
    return entries
      .mapNotNull { (name, num) ->
        val score = scoreCandidate(query, name, num)
        if (score > 0) {
          val nLow = normalizeTokenText(name)
          ContactLookupMatch(
            displayName = name.trim(),
            phoneNumber = num.trim(),
            score = score,
            matchedByFirstWord = primaryFirst.isNotBlank() && nLow.split(" ").any { it.startsWith(primaryFirst) },
          )
        } else {
          null
        }
      }
      .distinctBy { "${it.displayName.lowercase()}|${it.phoneNumber.filter { ch -> ch.isDigit() }}" }
      .sortedWith(compareByDescending<ContactLookupMatch> { it.score }.thenBy { it.displayName.length })
      .take(maxResults)
  }

  fun buildReadBackConfirmationPrompt(query: String, matches: List<ContactLookupMatch>, actionLabelBn: String = "কল"): String {
    if (matches.isEmpty()) {
      return "কন্টাক্ট লিস্টে '$query' নামের মূল অংশ দিয়ে (ইংরেজি ও বাংলা সার্চে) কোনো নম্বর পাওয়া যায়নি বস।"
    }
    val (_, firstWord) = extractSearchKeywords(query)
    val dupNote =
      if (matches.size > 1) "এই নামে মোট ${matches.size}টি ম্যাচ পাওয়া গেছে (ডুপ্লিকেট বা একই নাম যাচাই প্রয়োজন):"
      else "১টি কন্টাক্ট ম্যাচ পাওয়া গেছে:"
    val lines =
      matches.mapIndexed { idx, m ->
        "${idx + 1}. ${m.displayName} (${m.phoneNumber})"
      }.joinToString("\n")
    val confirmQuestion =
      if (matches.size > 1) {
        "বসকে মোট ${matches.size}টি নাম-নম্বর পড়ে শোনাও এবং কোন জনকে $actionLabelBn করবে জানতে চাও (তারপর বসের 'হ্যাঁ / ঠিক আছে' সম্মতি পেলে তবেই confirmed=true দিয়ে $actionLabelBn করবে)।"
      } else {
        "বসকে সঠিক নাম ও নম্বরটি পড়ে শোনাও এবং জিজ্ঞেস করো: \"আমি ${matches.first().displayName} (${matches.first().phoneNumber})-কে $actionLabelBn করবো কি? হ্যাঁ বা ঠিক আছে বলো।\" — বসের স্পষ্ট 'হ্যাঁ / ঠিক আছে' সম্মতি পাওয়ার পরই confirmed=true দিয়ে $actionLabelBn করবে।"
      }
    return "সার্চ কীওয়ার্ড '${firstWord.ifBlank { query }}' অনুযায়ী $dupNote\n$lines\n$confirmQuestion"
  }
}

/** Step 1.1: Mandatory screen-reading & action verification helper (never operates blind). */
object ScreenUnderstandingVerifier {
  data class ScreenVerificationResult(
    val screenVerified: Boolean,
    val packageName: String,
    val readableNodesCount: Int,
    val hasVisibleText: Boolean,
    val screenChangedAfterAction: Boolean,
    val summaryLine: String,
    val errorReasonBn: String? = null,
  )

  fun verifyScreen(
    packageName: String,
    rawText: String,
    nodeCount: Int,
    screenChangedAfterAction: Boolean = false,
  ): ScreenVerificationResult {
    val cleanPkg = packageName.trim()
    val cleanText = rawText.trim()
    val hasText = cleanText.isNotEmpty() && !cleanText.startsWith("(দৃশ্যমান টেক্সট কম বা খালি)")
    val verified = cleanPkg.isNotBlank() && cleanPkg != "unknown" && (nodeCount > 0 || hasText)
    val err =
      if (!verified) "বর্তমান স্ক্রিন বা অ্যাপ পরিষ্কারভাবে পড়া যাচ্ছে না — অ্যাক্সেসিবিলিটি বা ফোরগ্রাউন্ড উইন্ডো অনুপলব্ধ।"
      else null
    val preview = cleanText.replace('\n', ' ').take(180)
    return ScreenVerificationResult(
      screenVerified = verified,
      packageName = cleanPkg.ifBlank { "unknown" },
      readableNodesCount = nodeCount,
      hasVisibleText = hasText,
      screenChangedAfterAction = screenChangedAfterAction,
      summaryLine = if (verified) "[$cleanPkg | ${nodeCount}টি এলিমেন্ট] $preview" else err.orEmpty(),
      errorReasonBn = err,
    )
  }

  fun verifyTransition(
    beforeSummary: String,
    afterSummary: String,
    afterPkg: String,
    expectedTargetPkg: String? = null,
  ): Boolean {
    if (!expectedTargetPkg.isNullOrBlank() && afterPkg.equals(expectedTargetPkg, ignoreCase = true)) {
      return true
    }
    return afterSummary.trim().isNotBlank() && afterSummary.trim() != beforeSummary.trim()
  }
}

/** Step 1.3: Temporal (Today / Yesterday / Previous Day + 7 Weekdays) & message tone/intent context analyzer. */
object LxrTemporalContextHelper {
  private val BD_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")

  enum class TemporalBucket(val labelBn: String) {
    TODAY("Today (আজ)"),
    YESTERDAY("Yesterday (গতকাল)"),
    PREVIOUS_DAY("Previous Day (পূর্বের দিন)"),
    FUTURE("ভবিষ্যৎ"),
  }

  data class MessageContextAnalysis(
    val isIncoming: Boolean,
    val temporalBucket: TemporalBucket,
    val weekdayEn: String,
    val intentBn: String,
    val toneBn: String,
    val urgencyLabel: String,
    val isTodayPriority: Boolean,
  )

  private fun localDayKey(tsMs: Long): Int {
    val cal = java.util.Calendar.getInstance(BD_ZONE).apply { timeInMillis = tsMs }
    return cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR)
  }

  fun classifyTimestamp(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): TemporalBucket {
    val targetDay = localDayKey(timestampMs)
    val today = localDayKey(nowMs)
    val yesterday = localDayKey(nowMs - 24L * 60L * 60L * 1000L)
    return when {
      targetDay == today -> TemporalBucket.TODAY
      targetDay == yesterday -> TemporalBucket.YESTERDAY
      targetDay > today -> TemporalBucket.FUTURE
      else -> TemporalBucket.PREVIOUS_DAY
    }
  }

  fun weekdayNameEn(timestampMs: Long): String {
    val cal = java.util.Calendar.getInstance(BD_ZONE).apply { timeInMillis = timestampMs }
    return when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
      java.util.Calendar.SUNDAY -> "Sunday"
      java.util.Calendar.MONDAY -> "Monday"
      java.util.Calendar.TUESDAY -> "Tuesday"
      java.util.Calendar.WEDNESDAY -> "Wednesday"
      java.util.Calendar.THURSDAY -> "Thursday"
      java.util.Calendar.FRIDAY -> "Friday"
      java.util.Calendar.SATURDAY -> "Saturday"
      else -> "Unknown"
    }
  }

  fun formatContextualTimeBn(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val bucket = classifyTimestamp(timestampMs, nowMs)
    val dayEn = weekdayNameEn(timestampMs)
    val clockFmt = SimpleDateFormat("hh:mm a, dd MMM", Locale.US).apply { timeZone = BD_ZONE }
    return "${bucket.labelBn} • $dayEn • ${clockFmt.format(Date(timestampMs))}"
  }

  fun analyzeIncomingMessageContext(
    text: String,
    timestampMs: Long = System.currentTimeMillis(),
    isIncoming: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
  ): MessageContextAnalysis {
    val low = text.lowercase()
    val bucket = classifyTimestamp(timestampMs, nowMs)
    val urgent =
      listOf("urgent", "asap", "emergency", "now", "জরুরি", "এখনই", "দ্রুত", "call me", "কল দাও").any { low.contains(it) }
    val question =
      text.contains("?") || text.contains("কী") || text.contains("কি") || listOf("when", "where", "how", "কবে", "কোথায়", "কখন").any { low.contains(it) }
    val greeting =
      listOf("salam", "assalamu", "সালাম", "কেমন আছ", "good morning", "hi", "hello").any { low.contains(it) }
    val request =
      listOf("send", "please", "দাও", "পাঠাও", "লাগবে", "দরকার", "করো").any { low.contains(it) }

    val intentBn =
      when {
        urgent -> "জরুরি অনুরোধ / তাৎক্ষণিক সাড়া প্রত্যাশা"
        question -> "প্রশ্ন / তথ্য জানতে চাওয়া"
        request -> "কাজ বা ফাইল/তথ্যের অনুরোধ"
        greeting -> "শুভেচ্ছা ও কুশল বিনিময়"
        else -> "সাধারণ কথোপকথন"
      }
    val toneBn =
      when {
        urgent -> "জরুরি ও তাগিদপূর্ণ"
        listOf("sorry", "দুঃখিত", "ভুল").any { low.contains(it) } -> "বিনয়ী / ক্ষমাপ্রার্থী"
        listOf("thanks", "ধন্যবাদ", "❤️", "love").any { low.contains(it) } -> "আন্তরিক ও ইতিবাচক"
        else -> "স্বাভাবিক ও শান্ত"
      }
    return MessageContextAnalysis(
      isIncoming = isIncoming,
      temporalBucket = bucket,
      weekdayEn = weekdayNameEn(timestampMs),
      intentBn = intentBn,
      toneBn = toneBn,
      urgencyLabel = if (urgent) "HIGH" else "NORMAL",
      isTodayPriority = bucket == TemporalBucket.TODAY,
    )
  }
}

/**
 * Background 0.1s (100ms) lightweight live state & Bangladesh time observer.
 * Runs exclusively off Android's Main UI thread so Jetpack Compose animations remain buttery smooth.
 */
object LxrCompanionAgent {
  private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
    Thread(r, "Lxr01sObserver").apply { isDaemon = true }
  }
  private val started = AtomicBoolean(false)
  private var tickerFuture: ScheduledFuture<*>? = null

  private val _snapshot = MutableStateFlow(LiveObservationSnapshot())
  val snapshot: StateFlow<LiveObservationSnapshot> = _snapshot.asStateFlow()

  @Volatile private var cachedTorchOn: Boolean = false
  @Volatile private var lastHardwarePollMs: Long = 0L
  @Volatile private var cachedBatteryPct: Int = -1
  @Volatile private var cachedCharging: Boolean = false
  @Volatile private var cachedWifiOn: Boolean = false
  @Volatile private var cachedBtOn: Boolean = false
  @Volatile private var cachedLocationOn: Boolean = false
  @Volatile private var cachedSoundLabel: String = "NORMAL"
  @Volatile private var accDirty: Boolean = true
  @Volatile private var lastAccessibilityPollMs: Long = 0L
  @Volatile private var lastInteractiveState: Boolean = true
  @Volatile private var lastKeyguardState: Boolean = false
  @Volatile private var cachedLockReport =
    LivePhoneStateReport(LivePhoneLockPhase.UNLOCKED, false, "", "স্ক্রিনের অবস্থা: স্বাভাবিক ও প্রস্তুত")
  @Volatile private var cachedOpenChatName: String? = null

  private val bdZone: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")

  fun onAccessibilitySnapshotUpdated() {
    accDirty = true
  }

  fun bangladeshNowSnapshot(nowMs: Long = System.currentTimeMillis()): Triple<String, String, String> {
    val d = Date(nowMs)
    val bnLocale = Locale("bn", "BD")
    val timeFmt = SimpleDateFormat("hh:mm:ss a", bnLocale).apply { timeZone = bdZone }
    val dateFmt = SimpleDateFormat("d MMMM yyyy", bnLocale).apply { timeZone = bdZone }
    val dayFmt = SimpleDateFormat("EEEE", bnLocale).apply { timeZone = bdZone }
    return Triple(timeFmt.format(d), dateFmt.format(d), dayFmt.format(d))
  }

  fun formatBangladeshFullClock(nowMs: Long = System.currentTimeMillis()): String {
    val d = Date(nowMs)
    val bnLocale = Locale("bn", "BD")
    val bn = SimpleDateFormat("EEEE, d MMMM yyyy, hh:mm a", bnLocale).apply { timeZone = bdZone }.format(d)
    val en = SimpleDateFormat("EEEE d MMM yyyy, hh:mm a 'BST'", Locale.US).apply { timeZone = bdZone }.format(d)
    return "বাংলাদেশের বর্তমান সময়: $bn | $en"
  }

  fun notifyTorchState(on: Boolean) {
    cachedTorchOn = on
  }

  fun start(context: Context) {
    val appCtx = context.applicationContext
    if (!started.compareAndSet(false, true)) return
    registerTorchWatcher(appCtx)
    tickerFuture =
      scheduler.scheduleAtFixedRate(
        {
          try {
            sampleOnce(appCtx)
          } catch (_: Throwable) {}
        },
        0L,
        100L, // 0.1 second continuous live background observation
        TimeUnit.MILLISECONDS,
      )
  }

  fun stop() {
    started.set(false)
    tickerFuture?.cancel(false)
    tickerFuture = null
  }

  fun sampleNow(context: Context): LiveObservationSnapshot {
    accDirty = true
    return sampleOnce(context.applicationContext)
  }

  private fun registerTorchWatcher(ctx: Context) {
    try {
      val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
      cm.registerTorchCallback(
        object : CameraManager.TorchCallback() {
          override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            cachedTorchOn = enabled
          }
        },
        null,
      )
    } catch (_: Throwable) {}
  }

  @Suppress("DEPRECATION")
  private fun sampleOnce(ctx: Context): LiveObservationSnapshot {
    val now = System.currentTimeMillis()
    val acc = RiyaAccessibilityService.instance
    val accOk = Keep.accessibilityOn(ctx)
    val pm = runCatching { ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager }.getOrNull()
    val km = runCatching { ctx.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager }.getOrNull()
    val interactive = pm?.isInteractive ?: true
    val keyguardLocked = km?.isKeyguardLocked == true
    if (interactive != lastInteractiveState || keyguardLocked != lastKeyguardState) {
      lastInteractiveState = interactive
      lastKeyguardState = keyguardLocked
      accDirty = true
    }

    if (accDirty || lastAccessibilityPollMs == 0L || (now - lastAccessibilityPollMs) >= 800L) {
      accDirty = false
      lastAccessibilityPollMs = now
      val freshReport = LockVaultManager.describeLivePhoneState(ctx, acc)
      cachedLockReport = freshReport
      val freshPkg = freshReport.activePackage.ifBlank { RiyaAccessibilityService.currentApp }
      val isMessaging = ChatScreenGeometryParser.isMessagingPackage(freshPkg)
      cachedOpenChatName =
        if (!freshReport.isLocked && acc != null && isMessaging) {
          runCatching { MessageAgent.extractOpenChatName(acc) }.getOrNull()
        } else {
          null
        }
    }

    val report = cachedLockReport
    val pkg = report.activePackage.ifBlank { RiyaAccessibilityService.currentApp }
    val openChat = cachedOpenChatName

    // Poll heavier hardware services every 1000ms while preserving 100ms (0.1s) UI/lock/chat awareness
    if (now - lastHardwarePollMs >= 1000L || lastHardwarePollMs == 0L) {
      lastHardwarePollMs = now
      runCatching {
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (lvl >= 0 && scale > 0) cachedBatteryPct = (lvl * 100) / scale
        val st = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plug = (bat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        cachedCharging = st == BatteryManager.BATTERY_STATUS_CHARGING || plug
      }
      runCatching {
        cachedWifiOn = (ctx.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.isWifiEnabled == true
      }
      runCatching {
        cachedBtOn = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
      }
      runCatching {
        cachedLocationOn = LxrDeviceAndHardwareEngine.isLocationEnabledNow(ctx)
      }
      runCatching {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        cachedSoundLabel =
          when (am?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "SILENT"
            AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
            else -> "NORMAL"
          }
      }
    }

    val (tBn, dBn, dayBn) = bangladeshNowSnapshot(now)
    val pendingMsgs = RiyaRuntimeBridge.pendingMessages.value.count { it.status == IncomingReplyStatus.PENDING_PERMISSION }
    val latestCall = RiyaRuntimeBridge.getRecentVoiceCalls(withinMs = 15 * 60_000L).firstOrNull()?.summaryBn

    val snap =
      LiveObservationSnapshot(
        foregroundPackage = pkg,
        openChatName = openChat,
        lockPhase = report.phase,
        isLocked = report.isLocked,
        lockSummaryBn = report.summaryBn,
        accessibilityOn = accOk,
        notificationListenerOn = RiyaRuntimeBridge.isNotificationListenerConnected.value,
        batteryPct = cachedBatteryPct,
        isCharging = cachedCharging,
        wifiOn = cachedWifiOn,
        bluetoothOn = cachedBtOn,
        locationEnabled = cachedLocationOn,
        soundModeLabel = cachedSoundLabel,
        flashlightOn = cachedTorchOn,
        dhakaTimeBn = tBn,
        dhakaDateBn = dBn,
        dhakaDayBn = dayBn,
        pendingMessagesCount = pendingMsgs,
        recentVoiceCallAlert = latestCall,
        observedAtMs = now,
      )
    _snapshot.value = snap

    val liveSnap = RiyaRuntimeBridge.latestScreenSnapshot.value
    val isFreshMatch =
      liveSnap.packageName == pkg && (now - liveSnap.timestamp) in 0L..15_000L
    val bridgeTail =
      if (isFreshMatch && liveSnap.summaryLines.isNotEmpty()) {
        liveSnap.summaryLines.take(18).joinToString(", ").take(380)
      } else {
        null
      }
    val browserSeg =
      if (isFreshMatch) {
        val bCtx = LxrBrowserScreenParser.extractBrowserContext(pkg, liveSnap.nodes)
        if (bCtx.isBrowserScreen) " | ${bCtx.toSummarySegmentBn()}" else ""
      } else {
        ""
      }
    val chatPart = if (!openChat.isNullOrBlank()) " | খোলা চ্যাট: $openChat" else ""
    RiyaAccessibilityService.currentScreenSummary =
      if (report.isLocked) {
        "[লক সতর্কতা: ${report.summaryBn}] | বর্তমান অ্যাপ: $pkg"
      } else if (!bridgeTail.isNullOrEmpty()) {
        "বর্তমান অ্যাপ: $pkg$browserSeg$chatPart | স্ক্রিন দৃশ্য: $bridgeTail"
      } else {
        "বর্তমান অ্যাপ: $pkg$browserSeg$chatPart"
      }
    return snap
  }
}
