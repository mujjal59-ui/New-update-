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
            .lxrFrostedCard(cornerRadius = 20.dp, glowColor = LXR_GLOW_SKY)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("দৈনিক ব্রিফিং (সকাল / দুপুর / রাত)", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("আবহাওয়া, আজকের কাজ ও আন্তরিক শুভেচ্ছা", color = LXR_FROST_SUBTEXT, fontSize = 12.sp)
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
              label = { Text(slot.titleBn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
              colors =
                FilterChipDefaults.filterChipColors(
                  containerColor = LXR_FROST_CHIP_BG,
                  labelColor = LXR_FROST_NAVY,
                  selectedContainerColor = Color(0xFF2563EB),
                  selectedLabelColor = Color.White,
                ),
            )
          }
        }

        LxrGlossyPillButton(
          text = if (loadingPreview) "আবহাওয়া ও ব্রিফিং লোড হচ্ছে..." else "ব্রিফিং প্রিভিউ দেখুন ও শুনুন",
          onClick = {
            if (loadingPreview) return@LxrGlossyPillButton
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
          modifier = Modifier.fillMaxWidth().testTag("briefing_preview_btn"),
          colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB)),
        )

        if (previewText.isNotBlank()) {
          Text(
            text = previewText,
            color = LXR_FROST_NAVY,
            fontSize = 13.sp,
            modifier =
              Modifier
                .fillMaxWidth()
                .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(14.dp))
                .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(14.dp))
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
            .lxrFrostedCard(cornerRadius = 20.dp, glowColor = CYBER_PURPLE)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("পুনরাবৃত্তিমূলক অ্যালার্ম / রিমাইন্ডার", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        val lightFieldColors =
          OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White.copy(alpha = 0.92f),
            focusedTextColor = LXR_FROST_NAVY,
            unfocusedTextColor = LXR_FROST_NAVY,
            focusedBorderColor = LXR_GLOW_BLUE,
            unfocusedBorderColor = LXR_FROST_BLUE,
            focusedLabelColor = LXR_FROST_ACCENT_TEXT,
            unfocusedLabelColor = LXR_FROST_SUBTEXT,
          )
        OutlinedTextField(
          value = titleInput,
          onValueChange = { titleInput = it },
          label = { Text("রিমাইন্ডারের নাম (যেমন: ওষুধ খাওয়া)") },
          modifier = Modifier.fillMaxWidth().testTag("reminder_title_input"),
          shape = RoundedCornerShape(16.dp),
          singleLine = true,
          colors = lightFieldColors,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = hourInput,
            onValueChange = { hourInput = it },
            label = { Text("ঘণ্টা (0-23)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            colors = lightFieldColors,
          )
          OutlinedTextField(
            value = minInput,
            onValueChange = { minInput = it },
            label = { Text("মিনিট (0-59)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            colors = lightFieldColors,
          )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RecurrenceRule.entries.forEach { r ->
            FilterChip(
              selected = ruleInput == r,
              onClick = { ruleInput = r },
              label = { Text(r.labelBn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
              colors =
                FilterChipDefaults.filterChipColors(
                  containerColor = LXR_FROST_CHIP_BG,
                  labelColor = LXR_FROST_NAVY,
                  selectedContainerColor = Color(0xFF7C3AED),
                  selectedLabelColor = Color.White,
                ),
            )
          }
        }
        LxrGlossyPillButton(
          text = "রিমাইন্ডার সেট করুন",
          onClick = {
            val h = hourInput.trim().toIntOrNull()?.coerceIn(0, 23) ?: 7
            val m = minInput.trim().toIntOrNull()?.coerceIn(0, 59) ?: 0
            if (titleInput.isBlank()) {
              Toast.makeText(ctx, "রিমাইন্ডারের শিরোনাম লিখুন বস", Toast.LENGTH_SHORT).show()
              return@LxrGlossyPillButton
            }
            LxrBriefingEngine.addRecurringReminder(ctx, titleInput, h, m, ruleInput)
            titleInput = ""
            reloadReminders()
          },
          modifier = Modifier.fillMaxWidth().testTag("reminder_add_btn"),
          colors = listOf(Color(0xFF10B981), Color(0xFF047857)),
          leadingContent = {
            Icon(Icons.Filled.AlarmAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          },
        )
      }
    }

    items(reminders, key = { it.id }) { rem ->
      val timeStr =
        "${rem.hour.toString().padStart(2, '0')}:${rem.minute.toString().padStart(2, '0')}"
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 18.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(rem.title, color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("$timeStr • ${rem.recurrence.labelBn}", color = LXR_FROST_ACCENT_TEXT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
          Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = LXR_FROST_RED_TEXT)
        }
      }
    }
  }
}
