package com.example.service

import android.content.Context
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

enum class ReminderRepeatMode(val id: String, val labelBn: String) {
  NONE("none", "একবার (Once)"),
  DAILY("daily", "প্রতিদিন (Daily)"),
  WEEKDAYS("weekdays", "কর্মদিবস (সোম–শুক্র / রবি–বৃহঃ)"),
  WEEKLY("weekly", "সাপ্তাহিক (Weekly)");

  companion object {
    fun fromId(raw: String?): ReminderRepeatMode =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) || it.name.equals(raw?.trim(), ignoreCase = true) }
        ?: NONE
  }
}

enum class DailyBriefingSlot(val id: String, val titleBn: String, val defaultHour: Int, val defaultMinute: Int) {
  MORNING("morning", "সকালের ব্রিফিং", 8, 0),
  NOON("noon", "দুপুরের ব্রিফিং", 13, 30),
  NIGHT("night", "রাতের ব্রিফিং", 22, 0),
}

data class DailyBriefingSlotConfig(
  val slot: DailyBriefingSlot,
  val enabled: Boolean,
  val hour: Int,
  val minute: Int,
)

data class CityWeatherResult(
  val cityName: String,
  val tempC: Double,
  val feelsLikeC: Double,
  val humidityPercent: Int,
  val conditionBn: String,
  val windKmh: Double,
)

object LxrBriefingEngine {
  private const val PREF_REPEAT = "lxr_alarm_repeat_v1"
  private const val PREF_BRIEFING = "lxr_daily_briefing_v1"

  private val weatherClient =
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(8, TimeUnit.SECONDS)
      .build()

  fun computeNextRecurringTriggerMs(
    lastTriggerMs: Long,
    repeatMode: ReminderRepeatMode,
    nowMs: Long = System.currentTimeMillis(),
  ): Long? {
    if (repeatMode == ReminderRepeatMode.NONE) return null
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply { timeInMillis = lastTriggerMs }
    val stepLimit = 30
    var steps = 0
    while ((cal.timeInMillis <= nowMs + 5_000L || steps == 0) && steps < stepLimit) {
      when (repeatMode) {
        ReminderRepeatMode.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
        ReminderRepeatMode.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
        ReminderRepeatMode.WEEKDAYS -> {
          do {
            cal.add(Calendar.DAY_OF_YEAR, 1)
          } while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY)
        }
        ReminderRepeatMode.NONE -> return null
      }
      steps++
    }
    return cal.timeInMillis
  }

  fun setAlarmRepeatMode(ctx: Context, alarmTitleOrId: String, mode: ReminderRepeatMode) {
    if (alarmTitleOrId.isBlank()) return
    ctx.getSharedPreferences(PREF_REPEAT, Context.MODE_PRIVATE).edit().putString(alarmTitleOrId, mode.id).apply()
  }

  fun getAlarmRepeatMode(ctx: Context, alarmTitleOrId: String): ReminderRepeatMode {
    val raw = ctx.getSharedPreferences(PREF_REPEAT, Context.MODE_PRIVATE).getString(alarmTitleOrId, ReminderRepeatMode.NONE.id)
    return ReminderRepeatMode.fromId(raw)
  }

  fun handleAlarmFiredRecurrence(ctx: Context, alarmId: String, title: String) {
    val mode =
      getAlarmRepeatMode(ctx, alarmId).takeIf { it != ReminderRepeatMode.NONE }
        ?: getAlarmRepeatMode(ctx, title)
    if (mode == ReminderRepeatMode.NONE) return
    val existing = LxrDeviceAndHardwareEngine.listPersistedAlarms(ctx).firstOrNull { it.id == alarmId }
    val baseMs = existing?.triggerAtEpochMs ?: System.currentTimeMillis()
    val nextMs = computeNextRecurringTriggerMs(baseMs, mode) ?: return
    val delaySec = ((nextMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(60L)
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply { timeInMillis = nextMs }
    LxrDeviceAndHardwareEngine.scheduleExactReminder(
      ctx = ctx,
      title = title,
      delaySeconds = delaySec,
      hour = cal.get(Calendar.HOUR_OF_DAY),
      minute = cal.get(Calendar.MINUTE),
      mode = "alarm",
    )
    setAlarmRepeatMode(ctx, title, mode)
  }

  fun getCity(ctx: Context): String =
    ctx.getSharedPreferences(PREF_BRIEFING, Context.MODE_PRIVATE).getString("city", "Dhaka")?.trim()?.ifBlank { "Dhaka" }
      ?: "Dhaka"

  fun setCity(ctx: Context, city: String) {
    val clean = city.trim().ifBlank { "Dhaka" }.take(60)
    ctx.getSharedPreferences(PREF_BRIEFING, Context.MODE_PRIVATE).edit().putString("city", clean).commit()
  }

  fun getSlotConfig(ctx: Context, slot: DailyBriefingSlot): DailyBriefingSlotConfig {
    val sp = ctx.getSharedPreferences(PREF_BRIEFING, Context.MODE_PRIVATE)
    return DailyBriefingSlotConfig(
      slot = slot,
      enabled = sp.getBoolean("en_${slot.id}", false),
      hour = sp.getInt("hr_${slot.id}", slot.defaultHour).coerceIn(0, 23),
      minute = sp.getInt("min_${slot.id}", slot.defaultMinute).coerceIn(0, 59),
    )
  }

  fun saveSlotConfig(ctx: Context, cfg: DailyBriefingSlotConfig): String {
    ctx.getSharedPreferences(PREF_BRIEFING, Context.MODE_PRIVATE).edit()
      .putBoolean("en_${cfg.slot.id}", cfg.enabled)
      .putInt("hr_${cfg.slot.id}", cfg.hour.coerceIn(0, 23))
      .putInt("min_${cfg.slot.id}", cfg.minute.coerceIn(0, 59))
      .commit()

    val briefingTitle = "ডেইলি ব্রিফিং (${cfg.slot.titleBn})"
    return if (cfg.enabled) {
      setAlarmRepeatMode(ctx, briefingTitle, ReminderRepeatMode.DAILY)
      LxrDeviceAndHardwareEngine.scheduleExactReminder(
        ctx = ctx,
        title = briefingTitle,
        hour = cfg.hour.coerceIn(0, 23),
        minute = cfg.minute.coerceIn(0, 59),
        mode = "reminder",
      )
    } else {
      LxrDeviceAndHardwareEngine.dismissOrCancelAlarm(ctx = ctx, acc = null, titleQuery = briefingTitle, dismissAll = false)
    }
  }

  fun fetchCityWeatherBn(city: String): Result<CityWeatherResult> {
    return runCatching {
      val geoUrl =
        "https://geocoding-api.open-meteo.com/v1/search?name=${android.net.Uri.encode(city.trim())}&count=1&language=en&format=json"
      val geoReq = Request.Builder().url(geoUrl).build()
      val geoBody = weatherClient.newCall(geoReq).execute().use { it.body?.string().orEmpty() }
      val geoJson = JSONObject(geoBody)
      val results = geoJson.optJSONArray("results") ?: JSONArray()
      if (results.length() == 0) error("শহর খুঁজে পাওয়া যায়নি: $city")
      val top = results.getJSONObject(0)
      val resolvedName = top.optString("name", city)
      val lat = top.getDouble("latitude")
      val lon = top.getDouble("longitude")

      val fcUrl =
        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=Asia%2FDhaka"
      val fcReq = Request.Builder().url(fcUrl).build()
      val fcBody = weatherClient.newCall(fcReq).execute().use { it.body?.string().orEmpty() }
      val current = JSONObject(fcBody).getJSONObject("current")
      val wmo = current.optInt("weather_code", 0)
      CityWeatherResult(
        cityName = resolvedName,
        tempC = current.optDouble("temperature_2m", 0.0),
        feelsLikeC = current.optDouble("apparent_temperature", 0.0),
        humidityPercent = current.optInt("relative_humidity_2m", 0),
        conditionBn = mapWmoToBengali(wmo),
        windKmh = current.optDouble("wind_speed_10m", 0.0),
      )
    }
  }

  fun buildDailyBriefingSummaryBn(ctx: Context, slot: DailyBriefingSlot = DailyBriefingSlot.MORNING): String {
    val city = getCity(ctx)
    val weather = fetchCityWeatherBn(city).getOrNull()
    val activeReminders =
      LxrDeviceAndHardwareEngine.listPersistedAlarms(ctx).filter { it.status == "SCHEDULED" }
    val thoughts =
      mapOf(
        DailyBriefingSlot.MORNING to "বস, নতুন দিন মানেই নতুন সুযোগ — আজকের সবচেয়ে জরুরি কাজ দিয়ে শুরু করো!",
        DailyBriefingSlot.NOON to "বস, কাজের মাঝে একটু পানি খাও এবং কয়েক মিনিট চোখকে বিশ্রাম দাও।",
        DailyBriefingSlot.NIGHT to "বস, সারাদিনের কাজের জন্য ধন্যবাদ। শান্তিতে বিশ্রাম নাও, কাল আরও চমৎকার হবে।",
      )
    return buildString {
      appendLine("${slot.titleBn} — $city")
      if (weather != null) {
        appendLine(
          "• আবহাওয়া: ${weather.conditionBn}, ${"%.1f".format(Locale.US, weather.tempC)}°C (অনুভূত ${"%.1f".format(Locale.US, weather.feelsLikeC)}°C), আর্দ্রতা ${weather.humidityPercent}%, বাতাস ${"%.1f".format(Locale.US, weather.windKmh)} km/h"
        )
      } else {
        appendLine("• আবহাওয়া: অনলাইন ডাটা এখন পাওয়া যায়নি (নেটওয়ার্ক চেক করো)।")
      }
      appendLine("• নির্ধারিত রিমাইন্ডার/অ্যালার্ম: ${activeReminders.size}টি সক্রিয়")
      activeReminders.take(3).forEach { r ->
        appendLine("  - ${r.title} (${String.format(Locale.US, "%02d:%02d", r.hour, r.minute)})")
      }
      append("• বার্তা: ${thoughts[slot].orEmpty()}")
    }.trim()
  }

  private fun mapWmoToBengali(code: Int): String =
    when (code) {
      0 -> "পরিষ্কার আকাশ"
      1, 2 -> "আংশিক মেঘলা"
      3 -> "মেঘলা আকাশ"
      45, 48 -> "কুয়াশাচ্ছন্ন"
      51, 53, 55 -> "গুঁড়ি গুঁড়ি বৃষ্টি"
      61, 63, 65 -> "বৃষ্টি"
      80, 81, 82 -> "দমকা বৃষ্টি"
      95, 96, 99 -> "বজ্রসহ বৃষ্টি"
      else -> "স্বাভাবিক আবহাওয়া"
    }
}
