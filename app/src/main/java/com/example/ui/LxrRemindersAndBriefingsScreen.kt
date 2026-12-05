package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.DailyBriefingSlot
import com.example.service.LxrBriefingEngine
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.ReminderRepeatMode
import com.example.service.RiyaVoiceManager
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RemindersAndBriefingsScreen(
  back: () -> Unit,
  onNavigate: (String) -> Unit = {},
) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var city by remember { mutableStateOf(LxrBriefingEngine.getCity(ctx)) }
  var weatherStatus by remember { mutableStateOf("শহরের নাম দিয়ে টেস্ট করুন") }
  var alarms by remember { mutableStateOf(LxrDeviceAndHardwareEngine.listPersistedAlarms(ctx)) }
  var showAddReminder by remember { mutableStateOf(false) }

  var morningCfg by remember { mutableStateOf(LxrBriefingEngine.getSlotConfig(ctx, DailyBriefingSlot.MORNING)) }
  var noonCfg by remember { mutableStateOf(LxrBriefingEngine.getSlotConfig(ctx, DailyBriefingSlot.NOON)) }
  var nightCfg by remember { mutableStateOf(LxrBriefingEngine.getSlotConfig(ctx, DailyBriefingSlot.NIGHT)) }

  fun refreshAlarms() {
    alarms = LxrDeviceAndHardwareEngine.listPersistedAlarms(ctx)
  }

  Scaffold(
    containerColor = Color.Transparent,
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddReminder = true },
        containerColor = CYBER_CYAN,
        contentColor = Color.Black,
        modifier = Modifier.testTag("add_reminder_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "নতুন রিমাইন্ডার")
      }
    },
  ) { innerPad ->
    LazyColumn(
      modifier =
        Modifier
          .fillMaxSize()
          .background(FULL_BG_GRADIENT)
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(innerPad)
          .padding(16.dp)
          .testTag("reminders_briefings_screen"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরুন", tint = Color.White)
          }
          PremiumIconBadge(Icons.Filled.WbSunny, "Briefing", listOf(CYBER_AMBER, CYBER_CYAN), 36)
          Spacer(Modifier.width(10.dp))
          Column(Modifier.weight(1f)) {
            Text("রিমাইন্ডার ও ডেইলি ব্রিফিং", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("লাইভ আবহাওয়া, সকাল/দুপুর/রাত ব্রিফিং ও পৌনঃপুনিক অ্যালার্ম", color = Color(0xFFAAB4D0), fontSize = 11.sp)
          }
        }
      }

      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(CYBER_CARD, RoundedCornerShape(16.dp))
              .border(1.dp, CYBER_CYAN.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
              .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("আবহাওয়া ও ব্রিফিং শহর", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = city,
              onValueChange = { city = it },
              label = { Text("শহর (যেমন Dhaka)") },
              singleLine = true,
              colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
              modifier = Modifier.weight(1f).testTag("briefing_city_input"),
            )
            Button(
              onClick = {
                LxrBriefingEngine.setCity(ctx, city)
                weatherStatus = "আবহাওয়া আনা হচ্ছে..."
                scope.launch {
                  val res = withContext(Dispatchers.IO) { LxrBriefingEngine.fetchCityWeatherBn(city) }
                  weatherStatus =
                    res.fold(
                      onSuccess = { w -> "${w.cityName}: ${w.conditionBn}, ${w.tempC}°C (আর্দ্রতা ${w.humidityPercent}%)" },
                      onFailure = { e -> "ব্যর্থ: ${e.message ?: "নেটওয়ার্ক ত্রুটি"}" },
                    )
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
              modifier = Modifier.height(48.dp).testTag("test_weather_btn"),
            ) {
              Text("টেস্ট", color = Color.Black, fontWeight = FontWeight.Bold)
            }
          }
          Text(weatherStatus, color = Color(0xFFAAB4D0), fontSize = 12.sp)
          OutlinedButton(
            onClick = {
              scope.launch {
                val report = withContext(Dispatchers.IO) { LxrBriefingEngine.buildDailyBriefingSummaryBn(ctx) }
                weatherStatus = report
                RiyaVoiceManager.initialize(ctx)
                RiyaVoiceManager.speakUrgent(ctx, report)
              }
            },
            modifier = Modifier.fillMaxWidth().height(44.dp).testTag("speak_briefing_now_btn"),
          ) {
            Text("এখনই ব্রিফিং শুনুন", color = CYBER_AMBER, fontWeight = FontWeight.Bold)
          }
        }
      }

      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(CYBER_CARD, RoundedCornerShape(16.dp))
              .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("দৈনিক ব্রিফিং শিডিউল", color = CYBER_AMBER, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          listOf(
            morningCfg to { enabled: Boolean ->
              val updated = morningCfg.copy(enabled = enabled)
              morningCfg = updated
              LxrBriefingEngine.saveSlotConfig(ctx, updated)
              refreshAlarms()
            },
            noonCfg to { enabled: Boolean ->
              val updated = noonCfg.copy(enabled = enabled)
              noonCfg = updated
              LxrBriefingEngine.saveSlotConfig(ctx, updated)
              refreshAlarms()
            },
            nightCfg to { enabled: Boolean ->
              val updated = nightCfg.copy(enabled = enabled)
              nightCfg = updated
              LxrBriefingEngine.saveSlotConfig(ctx, updated)
              refreshAlarms()
            },
          ).forEach { (cfg, onToggle) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Column(Modifier.weight(1f)) {
                Text(cfg.slot.titleBn, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                  "প্রতিদিন ${String.format(Locale.US, "%02d:%02d", cfg.hour, cfg.minute)}",
                  color = Color(0xFFAAB4D0),
                  fontSize = 11.sp,
                )
              }
              Switch(checked = cfg.enabled, onCheckedChange = onToggle)
            }
          }
        }
      }

      item {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Icon(Icons.Filled.Alarm, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("সংরক্ষিত রিমাইন্ডার ও অ্যালার্ম (${alarms.size})", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
      }

      items(alarms, key = { it.id }) { item ->
        val repeatMode = LxrBriefingEngine.getAlarmRepeatMode(ctx, item.id).let {
          if (it == ReminderRepeatMode.NONE) LxrBriefingEngine.getAlarmRepeatMode(ctx, item.title) else it
        }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(CYBER_CARD, RoundedCornerShape(12.dp))
              .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
              "${String.format(Locale.US, "%02d:%02d", item.hour, item.minute)} • ${item.status} • ${repeatMode.labelBn}",
              color = Color(0xFFAAB4D0),
              fontSize = 11.sp,
            )
          }
          if (item.status == "SCHEDULED") {
            TextButton(
              onClick = {
                LxrDeviceAndHardwareEngine.dismissOrCancelAlarm(ctx, null, item.title, item.hour, item.minute, false)
                refreshAlarms()
              },
            ) {
              Text("বন্ধ", color = CYBER_RED, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }

  if (showAddReminder) {
    var title by remember { mutableStateOf("") }
    var delayMin by remember { mutableStateOf("10") }
    var repeatMode by remember { mutableStateOf(ReminderRepeatMode.NONE) }

    AlertDialog(
      onDismissRequest = { showAddReminder = false },
      containerColor = CYBER_SURFACE,
      title = { Text("নতুন রিমাইন্ডার / অ্যালার্ম", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("রিমাইন্ডার শিরোনাম") },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
            modifier = Modifier.fillMaxWidth().testTag("reminder_title_input"),
          )
          OutlinedTextField(
            value = delayMin,
            onValueChange = { delayMin = it },
            label = { Text("কত মিনিট পর বাজবে") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
            modifier = Modifier.fillMaxWidth(),
          )
          Text("পৌনঃপুনিক (Repeat):", color = CYBER_CYAN, fontSize = 12.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(ReminderRepeatMode.NONE, ReminderRepeatMode.DAILY, ReminderRepeatMode.WEEKDAYS, ReminderRepeatMode.WEEKLY).forEach { m ->
              FilterChip(
                selected = repeatMode == m,
                onClick = { repeatMode = m },
                label = { Text(m.id.uppercase(), fontSize = 10.sp) },
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val mins = (delayMin.toLongOrNull() ?: 10L).coerceAtLeast(1L)
            val cleanTitle = title.trim().ifBlank { "বসের রিমাইন্ডার" }
            LxrBriefingEngine.setAlarmRepeatMode(ctx, cleanTitle, repeatMode)
            val msg =
              LxrDeviceAndHardwareEngine.scheduleExactReminder(
                ctx = ctx,
                title = cleanTitle,
                delaySeconds = mins * 60L,
                mode = "reminder",
              )
            Toast.makeText(ctx, msg.lines().firstOrNull() ?: "সেট হয়েছে", Toast.LENGTH_SHORT).show()
            refreshAlarms()
            showAddReminder = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
          modifier = Modifier.testTag("reminder_save_btn"),
        ) {
          Text("সেট করুন", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = { TextButton(onClick = { showAddReminder = false }) { Text("বাতিল", color = Color.White) } },
    )
  }
}
