package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AlarmAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.service.BriefingSlot
import com.example.service.LxrBriefingEngine
import com.example.service.RecurrenceRule
import com.example.service.RiyaVoiceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersBriefingsPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  BackHandler(onBack = back)

  var cfg by remember { mutableStateOf(LxrBriefingEngine.loadBriefingConfig(ctx)) }
  var selectedSlot by remember { mutableStateOf(BriefingSlot.MORNING) }
  var previewText by remember { mutableStateOf("") }
  var loadingPreview by remember { mutableStateOf(false) }

  var reminders by remember { mutableStateOf(LxrBriefingEngine.loadRecurringReminders(ctx)) }
  var titleInput by remember { mutableStateOf("") }
  var hourInput by remember { mutableStateOf("7") }
  var minInput by remember { mutableStateOf("30") }
  var ruleInput by remember { mutableStateOf(RecurrenceRule.DAILY) }

  fun reloadReminders() {
    reminders = LxrBriefingEngine.loadRecurringReminders(ctx)
  }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("reminders_briefings_page")
        .background(FULL_BG_GRADIENT)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      SubPageTopBar(
        title = "রিমাইন্ডার ও দৈনিক ব্রিফিং",
        icon = Icons.Filled.WbSunny,
        iconColors = listOf(CYBER_CYAN, CYBER_AMBER),
        onBack = back,
        onNavigate = onNavigate,
      )
    }

    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(16.dp))
            .border(1.dp, CYBER_CYAN.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("দৈনিক ব্রিফিং (সকাল / দুপুর / রাত)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("আবহাওয়া, আজকের কাজ ও আন্তরিক শুভেচ্ছা", color = Color(0xFFB7C4E0), fontSize = 12.sp)
          }
          LxrGlossySwitch(
            checked = cfg.enabled,
            onCheckedChange = {
              cfg = cfg.copy(enabled = it)
              LxrBriefingEngine.saveBriefingConfig(ctx, cfg)
            },
          )
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BriefingSlot.entries.forEach { slot ->
            FilterChip(
              selected = selectedSlot == slot,
              onClick = { selectedSlot = slot },
              label = { Text(slot.titleBn, fontSize = 12.sp) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = CYBER_CYAN,
                  selectedLabelColor = Color.Black,
                  labelColor = Color.White,
                ),
            )
          }
        }

        Button(
          onClick = {
            if (loadingPreview) return@Button
            loadingPreview = true
            scope.launch {
              val txt =
                withContext(Dispatchers.IO) {
                  LxrBriefingEngine.generateDailyBriefingBn(ctx, selectedSlot, includeLiveWeather = true)
                }
              previewText = txt
              loadingPreview = false
              RiyaVoiceManager.initialize(ctx)
              RiyaVoiceManager.speakUrgent(ctx, txt)
            }
          },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("briefing_preview_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_BLUE),
        ) {
          Text(
            if (loadingPreview) "আবহাওয়া ও ব্রিফিং লোড হচ্ছে..." else "ব্রিফিং প্রিভিউ দেখুন ও শুনুন",
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
        }

        if (previewText.isNotBlank()) {
          Text(
            text = previewText,
            color = Color(0xFFE0F2FE),
            fontSize = 13.sp,
            modifier =
              Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A192F), RoundedCornerShape(10.dp))
                .padding(10.dp),
          )
        }
      }
    }

    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(16.dp))
            .border(1.dp, CYBER_PURPLE.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("পুনরাবৃত্তিমূলক অ্যালার্ম / রিমাইন্ডার", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        OutlinedTextField(
          value = titleInput,
          onValueChange = { titleInput = it },
          label = { Text("রিমাইন্ডারের নাম (যেমন: ওষুধ খাওয়া)", color = Color(0xFFB7C4E0)) },
          modifier = Modifier.fillMaxWidth().testTag("reminder_title_input"),
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = CYBER_CYAN,
              unfocusedBorderColor = Color(0xFF475073),
            ),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = hourInput,
            onValueChange = { hourInput = it },
            label = { Text("ঘণ্টা (0-23)", color = Color(0xFFB7C4E0)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = CYBER_CYAN,
                unfocusedBorderColor = Color(0xFF475073),
              ),
          )
          OutlinedTextField(
            value = minInput,
            onValueChange = { minInput = it },
            label = { Text("মিনিট (0-59)", color = Color(0xFFB7C4E0)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = CYBER_CYAN,
                unfocusedBorderColor = Color(0xFF475073),
              ),
          )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RecurrenceRule.entries.forEach { r ->
            FilterChip(
              selected = ruleInput == r,
              onClick = { ruleInput = r },
              label = { Text(r.labelBn, fontSize = 11.sp) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = CYBER_PURPLE,
                  selectedLabelColor = Color.White,
                  labelColor = Color(0xFFCBD5E1),
                ),
            )
          }
        }
        Button(
          onClick = {
            val h = hourInput.trim().toIntOrNull()?.coerceIn(0, 23) ?: 7
            val m = minInput.trim().toIntOrNull()?.coerceIn(0, 59) ?: 0
            if (titleInput.isBlank()) {
              Toast.makeText(ctx, "রিমাইন্ডারের শিরোনাম লিখুন বস", Toast.LENGTH_SHORT).show()
              return@Button
            }
            LxrBriefingEngine.addRecurringReminder(ctx, titleInput, h, m, ruleInput)
            titleInput = ""
            reloadReminders()
          },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reminder_add_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_GREEN),
        ) {
          Icon(Icons.Filled.AlarmAdd, contentDescription = null, tint = Color.Black)
          Spacer(Modifier.width(6.dp))
          Text("রিমাইন্ডার সেট করুন", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    }

    items(reminders, key = { it.id }) { rem ->
      val timeStr =
        "${rem.hour.toString().padStart(2, '0')}:${rem.minute.toString().padStart(2, '0')}"
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(rem.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("$timeStr • ${rem.recurrence.labelBn}", color = CYBER_CYAN, fontSize = 12.sp)
        }
        LxrGlossySwitch(
          checked = rem.enabled,
          onCheckedChange = {
            LxrBriefingEngine.toggleRecurringReminder(ctx, rem.id, it)
            reloadReminders()
          },
        )
        IconButton(
          onClick = {
            LxrBriefingEngine.deleteRecurringReminder(ctx, rem.id)
            reloadReminders()
          },
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = CYBER_RED)
        }
      }
    }
  }
}
