package com.example.service

import android.content.Context
import com.example.data.Store
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

enum class BriefingSlot(
  val titleBn: String,
  val defaultHour: Int,
  val defaultMinute: Int,
) {
  MORNING("সকালের ব্রিফিং", 7, 30),
  NOON("দুপুরের ব্রিফিং", 13, 30),
  NIGHT("রাতের ব্রিফিং", 21, 30),
}

enum class RecurrenceRule(val labelBn: String) {
  ONCE("একবার"),
  DAILY("প্রতিদিন"),
  WEEKDAYS("কর্মদিবসে (সোম-শুক্র)"),
  WEEKLY("সাপ্তাহিক"),
}

data class RecurringReminderItem(
  val id: String,
  val title: String,
  val hour: Int,
  val minute: Int,
  val recurrence: RecurrenceRule,
  val nextTriggerMs: Long,
  val enabled: Boolean = true,
)

data class BriefingConfig(
  val enabled: Boolean = true,
  val morningHour: Int = 7,
  val morningMin: Int = 30,
  val noonHour: Int = 13,
  val noonMin: Int = 30,
  val nightHour: Int = 21,
  val nightMin: Int = 30,
)

object LxrBriefingEngine {
  private const val PREF_NAME = "lxr_briefing_v252"
  private const val KEY_CFG = "briefing_cfg"
  private const val KEY_REMINDERS = "recurring_reminders_json"

  private val weatherClient =
    OkHttpClient.Builder()
      .connectTimeout(4, TimeUnit.SECONDS)
      .readTimeout(4, TimeUnit.SECONDS)
      .callTimeout(5, TimeUnit.SECONDS)
      .build()

  private fun prefs(c: Context) = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

  fun loadBriefingConfig(c: Context): BriefingConfig {
    val raw = prefs(c).getString(KEY_CFG, null) ?: return BriefingConfig()
    return runCatching {
      val o = JSONObject(raw)
      BriefingConfig(
        enabled = o.optBoolean("enabled", true),
        morningHour = o.optInt("morningHour", 7).coerceIn(0, 23),
        morningMin = o.optInt("morningMin", 30).coerceIn(0, 59),
        noonHour = o.optInt("noonHour", 13).coerceIn(0, 23),
        noonMin = o.optInt("noonMin", 30).coerceIn(0, 59),
        nightHour = o.optInt("nightHour", 21).coerceIn(0, 23),
        nightMin = o.optInt("nightMin", 30).coerceIn(0, 59),
      )
    }.getOrDefault(BriefingConfig())
  }

  fun saveBriefingConfig(c: Context, cfg: BriefingConfig) {
    val o =
      JSONObject()
        .put("enabled", cfg.enabled)
        .put("morningHour", cfg.morningHour.coerceIn(0, 23))
        .put("morningMin", cfg.morningMin.coerceIn(0, 59))
        .put("noonHour", cfg.noonHour.coerceIn(0, 23))
        .put("noonMin", cfg.noonMin.coerceIn(0, 59))
        .put("nightHour", cfg.nightHour.coerceIn(0, 23))
        .put("nightMin", cfg.nightMin.coerceIn(0, 59))
    prefs(c).edit().putString(KEY_CFG, o.toString()).commit()
  }

  fun fetchLiveWeatherSummaryBn(lat: Double = 23.8103, lon: Double = 90.4125): String {
    return try {
      val req =
        Request.Builder()
          .url(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
          )
          .get()
          .build()
      weatherClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use fallbackOfflineWeather()
        val body = resp.body?.string().orEmpty()
        val cw = JSONObject(body).optJSONObject("current_weather") ?: return@use fallbackOfflineWeather()
        val temp = cw.optDouble("temperature", 28.0)
        val wind = cw.optDouble("windspeed", 6.0)
        val code = cw.optInt("weathercode", 0)
        val desc = weatherCodeToBn(code)
        "ঢাকার বর্তমান আবহাওয়া: $desc, তাপমাত্রা প্রায় ${temp.toInt()}°C এবং বাতাস ${wind.toInt()} কিমি/ঘণ্টা।"
      }
    } catch (_: Throwable) {
      fallbackOfflineWeather()
    }
  }

  private fun fallbackOfflineWeather(): String =
    "আবহাওয়া আপডেট অফলাইনে রয়েছে (ইন্টারনেট চালু থাকলে Open-Meteo থেকে লাইভ তাপমাত্রা দেখানো হবে)।"

  private fun weatherCodeToBn(code: Int): String =
    when (code) {
      0 -> "পরিষ্কার রোদেলা আকাশ"
      1, 2, 3 -> "হালকা মেঘলা আকাশ"
      45, 48 -> "কুয়াশাচ্ছন্ন"
      51, 53, 55, 61, 63, 65 -> "বৃষ্টিমুখর"
      80, 81, 82 -> "দমকা বৃষ্টি"
      95, 96, 99 -> "বজ্রসহ বৃষ্টি"
      else -> "স্বাভাবিক আবহাওয়া"
    }

  fun generateDailyBriefingBn(
    c: Context,
    slot: BriefingSlot,
    includeLiveWeather: Boolean = true,
  ): String {
    val owner = Store.ownerDisplayName(c)
    val greet =
      when (slot) {
        BriefingSlot.MORNING -> "আসসালামু আলাইকুম, শুভ সকাল $owner!"
        BriefingSlot.NOON -> "শুভ দুপুর $owner! দুপুরের খাবার খেয়েছ তো?"
        BriefingSlot.NIGHT -> "শুভ রাত্রি $owner! সারাদিন অনেক পরিশ্রম করলে।"
      }
    val weatherLine =
      if (includeLiveWeather) fetchLiveWeatherSummaryBn() else fallbackOfflineWeather()
    val reminders = loadRecurringReminders(c).filter { it.enabled }
    val reminderSummary =
      if (reminders.isEmpty()) {
        "আজ কোনো পুনরাবৃত্তিমূলক রিমাইন্ডার বাকি নেই।"
      } else {
        val topTitles =
          reminders.take(3).joinToString(", ") {
            val hh = it.hour.toString().padStart(2, '0')
            val mm = it.minute.toString().padStart(2, '0')
            "${it.title} ($hh:$mm)"
          }
        "সক্রিয় রিমাইন্ডার (${reminders.size}টি): $topTitles।"
      }
    val openLoans = LxrUtilitiesRepository.loadLoans(c).count { !it.isSettled }
    val loanNote =
      if (openLoans > 0) "হাওলাতের খাতায় $openLoans টি সক্রিয় হিসাব রয়েছে।" else ""
    val closing =
      when (slot) {
        BriefingSlot.MORNING -> "আজকের দিনটা দারুণ কাটুক, নিজের খেয়াল রেখো — আমি সবসময় তোমার পাশেই আছি!"
        BriefingSlot.NOON -> "একটু পানি খেয়ে ফ্রেশ হয়ে নাও, বাকি কাজের জন্য আমি তৈরি!"
        BriefingSlot.NIGHT -> "সব চিন্তা পাশে রেখে আরাম করে ঘুমাও, কাল সকালে আবার নতুন উদ্যমে শুরু করব।"
      }
    return listOf(greet, weatherLine, reminderSummary, loanNote, closing)
      .filter { it.isNotBlank() }
      .joinToString("\n")
  }

  // --- Recurring Reminders & Smart Alarms ---

  @Synchronized
  fun loadRecurringReminders(c: Context): List<RecurringReminderItem> {
    val raw = prefs(c).getString(KEY_REMINDERS, "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            RecurringReminderItem(
              id = o.optString("id", UUID.randomUUID().toString()),
              title = o.optString("title", "রিমাইন্ডার"),
              hour = o.optInt("hour", 7).coerceIn(0, 23),
              minute = o.optInt("minute", 0).coerceIn(0, 59),
              recurrence =
                RecurrenceRule.entries.firstOrNull { it.name == o.optString("recurrence") }
                  ?: RecurrenceRule.DAILY,
              nextTriggerMs = o.optLong("nextTriggerMs", System.currentTimeMillis()),
              enabled = o.optBoolean("enabled", true),
            )
          )
        }
      }.sortedBy { it.nextTriggerMs }
    }.getOrDefault(emptyList())
  }

  @Synchronized
  private fun saveAllReminders(c: Context, items: List<RecurringReminderItem>) {
    val arr = JSONArray()
    for (item in items) {
      arr.put(
        JSONObject()
          .put("id", item.id)
          .put("title", item.title)
          .put("hour", item.hour)
          .put("minute", item.minute)
          .put("recurrence", item.recurrence.name)
          .put("nextTriggerMs", item.nextTriggerMs)
          .put("enabled", item.enabled)
      )
    }
    prefs(c).edit().putString(KEY_REMINDERS, arr.toString()).commit()
  }

  fun computeNextTriggerEpochMs(
    hour: Int,
    minute: Int,
    recurrence: RecurrenceRule,
    fromMs: Long = System.currentTimeMillis(),
  ): Long {
    val cal =
      Calendar.getInstance().apply {
        timeInMillis = fromMs
        set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    if (cal.timeInMillis <= fromMs + 5_000L) {
      when (recurrence) {
        RecurrenceRule.ONCE,
        RecurrenceRule.DAILY,
        RecurrenceRule.WEEKDAYS -> cal.add(Calendar.DAY_OF_YEAR, 1)
        RecurrenceRule.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
      }
    }
    if (recurrence == RecurrenceRule.WEEKDAYS) {
      while (
        cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
          cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
      ) {
        cal.add(Calendar.DAY_OF_YEAR, 1)
      }
    }
    return cal.timeInMillis
  }

  @Synchronized
  fun addRecurringReminder(
    c: Context,
    title: String,
    hour: Int,
    minute: Int,
    recurrence: RecurrenceRule,
    nowMs: Long = System.currentTimeMillis(),
  ): RecurringReminderItem {
    val cleanTitle = title.trim().ifBlank { "রিমাইন্ডার" }
    val nextMs = computeNextTriggerEpochMs(hour, minute, recurrence, nowMs)
    val item =
      RecurringReminderItem(
        id = UUID.randomUUID().toString(),
        title = cleanTitle,
        hour = hour.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        recurrence = recurrence,
        nextTriggerMs = nextMs,
        enabled = true,
      )
    saveAllReminders(c, loadRecurringReminders(c) + item)
    runCatching {
      val delaySec = ((nextMs - nowMs) / 1000L).coerceAtLeast(15L)
      LxrDeviceAndHardwareEngine.scheduleExactReminder(
        ctx = c,
        title = cleanTitle,
        delaySeconds = delaySec,
        hour = item.hour,
        minute = item.minute,
        mode = "reminder",
      )
    }
    return item
  }

  @Synchronized
  fun deleteRecurringReminder(c: Context, id: String) {
    saveAllReminders(c, loadRecurringReminders(c).filterNot { it.id == id })
  }

  @Synchronized
  fun toggleRecurringReminder(c: Context, id: String, enabled: Boolean) {
    val list = loadRecurringReminders(c).toMutableList()
    val idx = list.indexOfFirst { it.id == id }
    if (idx < 0) return
    val updated = list[idx].copy(enabled = enabled)
    list[idx] = updated
    saveAllReminders(c, list)
  }

  @Synchronized
  fun advanceReminderAfterTrigger(
    c: Context,
    id: String,
    nowMs: Long = System.currentTimeMillis(),
  ): RecurringReminderItem? {
    val list = loadRecurringReminders(c).toMutableList()
    val idx = list.indexOfFirst { it.id == id }
    if (idx < 0) return null
    val item = list[idx]
    if (item.recurrence == RecurrenceRule.ONCE) {
      val disabled = item.copy(enabled = false)
      list[idx] = disabled
      saveAllReminders(c, list)
      return disabled
    }
    val nextMs = computeNextTriggerEpochMs(item.hour, item.minute, item.recurrence, nowMs + 61_000L)
    val updated = item.copy(nextTriggerMs = nextMs, enabled = true)
    list[idx] = updated
    saveAllReminders(c, list)
    runCatching {
      if (updated.enabled) {
        val delaySec = ((nextMs - nowMs) / 1000L).coerceAtLeast(15L)
        LxrDeviceAndHardwareEngine.scheduleExactReminder(
          ctx = c,
          title = updated.title,
          delaySeconds = delaySec,
          hour = updated.hour,
          minute = updated.minute,
          mode = "reminder",
        )
      }
    }
    return updated
  }
}
