package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutomationControlState
import com.example.data.Store
import com.example.service.LxrUtilitiesRepository
import kotlin.math.roundToInt

@Composable
fun AutomationConsolePage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  BackHandler(onBack = back)

  var controlState by remember { mutableStateOf(Store.automationControlState(ctx)) }
  var delaySec by remember { mutableFloatStateOf(Store.autoReplySendDelaySec(ctx).toFloat()) }
  var bdCode by remember { mutableStateOf(Store.bdCountryCode(ctx)) }
  var notifyIncoming by remember { mutableStateOf(Store.notifyOnIncomingMsg(ctx)) }
  var bio by remember { mutableStateOf(Store.personalProfileBio(ctx)) }
  var holdCount by remember { mutableStateOf(LxrUtilitiesRepository.activeSafetyHoldCount(ctx)) }
  var auditLogs by remember { mutableStateOf(LxrUtilitiesRepository.loadAutomationEvents(ctx)) }
  var clipboardPreview by remember { mutableStateOf("") }
  var rootReport by remember { mutableStateOf<String?>(null) }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("automation_console_page")
        .background(FULL_BG_GRADIENT)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      SubPageTopBar(
        title = "অটোমেশন ও সেফটি কনসোল",
        icon = Icons.Filled.Shield,
        iconColors = listOf(CYBER_GREEN, CYBER_BLUE),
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          "বর্তমান অবস্থা: ${controlState.labelBn}",
          color =
            when (controlState) {
              AutomationControlState.ACTIVE -> LXR_FROST_GREEN_TEXT
              AutomationControlState.PAUSED -> LXR_FROST_AMBER_TEXT
              AutomationControlState.STOPPED -> LXR_FROST_RED_TEXT
            },
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LxrGlossyPillButton(
            text = if (controlState == AutomationControlState.PAUSED) "Resume" else "Pause",
            onClick = {
              val next =
                if (controlState == AutomationControlState.PAUSED) AutomationControlState.ACTIVE
                else AutomationControlState.PAUSED
              Store.setAutomationControlState(ctx, next)
              controlState = next
              LxrUtilitiesRepository.logAutomationEvent(ctx, "অটোমেশন অবস্থা: ${next.labelBn}")
              auditLogs = LxrUtilitiesRepository.loadAutomationEvents(ctx)
            },
            modifier = Modifier.weight(1f).testTag("automation_pause_btn"),
            colors = listOf(Color(0xFFF59E0B), Color(0xFFD97706)),
            leadingContent = {
              Icon(
                if (controlState == AutomationControlState.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
              )
            },
          )

          LxrGlossyPillButton(
            text = if (controlState == AutomationControlState.STOPPED) "Restart All" else "Stop All",
            onClick = {
              val next =
                if (controlState == AutomationControlState.STOPPED) AutomationControlState.ACTIVE
                else AutomationControlState.STOPPED
              Store.setAutomationControlState(ctx, next)
              controlState = next
              LxrUtilitiesRepository.logAutomationEvent(ctx, "জরুরি Stop All অবস্থা: ${next.labelBn}")
              auditLogs = LxrUtilitiesRepository.loadAutomationEvents(ctx)
            },
            modifier = Modifier.weight(1f).testTag("automation_stop_btn"),
            colors = listOf(Color(0xFFF43F5E), Color(0xFFE11D48)),
            leadingContent = {
              Icon(Icons.Filled.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            },
          )
        }
      }
    }

    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 20.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "স্বাভাবিক মানবিক রিপ্লাই ডিলে: ${delaySec.roundToInt()} সেকেন্ড (২–৫ সেকেন্ড)",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.SemiBold,
          fontSize = 14.sp,
        )
        Slider(
          value = delaySec,
          onValueChange = { v ->
            val rounded = v.roundToInt().coerceIn(2, 5)
            delaySec = rounded.toFloat()
            Store.setAutoReplySendDelaySec(ctx, rounded)
          },
          valueRange = 2f..5f,
          steps = 2,
          colors = SliderDefaults.colors(thumbColor = LXR_GLOW_BLUE, activeTrackColor = LXR_GLOW_BLUE, inactiveTrackColor = LXR_FROST_BLUE),
        )

        OutlinedTextField(
          value = bdCode,
          onValueChange = {
            bdCode = it.filter { ch -> ch.isDigit() }
            Store.setBdCountryCode(ctx, bdCode)
          },
          label = { Text("দেশের ডায়াল কোড (ডিফল্ট BD: 880)") },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = Color.White,
              unfocusedContainerColor = Color.White.copy(alpha = 0.92f),
              focusedTextColor = LXR_FROST_NAVY,
              unfocusedTextColor = LXR_FROST_NAVY,
              focusedBorderColor = LXR_GLOW_BLUE,
              unfocusedBorderColor = LXR_FROST_BLUE,
              focusedLabelColor = LXR_FROST_ACCENT_TEXT,
              unfocusedLabelColor = LXR_FROST_SUBTEXT,
            ),
        )

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("ইনকামিং মেসেজ নোটিফিকেশন", color = LXR_FROST_NAVY, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("সেফটি হোল্ডে থাকা চ্যাট (২৪ ঘণ্টা): $holdCount টি", color = LXR_FROST_SUBTEXT, fontSize = 12.sp)
          }
          LxrGlossySwitch(
            checked = notifyIncoming,
            onCheckedChange = {
              notifyIncoming = it
              Store.setNotifyOnIncomingMsg(ctx, it)
            },
          )
        }
        if (holdCount > 0) {
          LxrGlossyOutlinedButton(
            text = "২৪ ঘণ্টার সেফটি হোল্ড রিসেট করুন",
            onClick = {
              LxrUtilitiesRepository.clearAllSafetyHolds(ctx)
              holdCount = 0
            },
            modifier = Modifier.fillMaxWidth(),
            accentColor = LXR_FROST_ACCENT_TEXT,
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
        Text(
          "বসের ব্যক্তিগত প্রোফাইল বায়ো (${bio.length}/3000 অক্ষর)",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
        )
        Text(
          "LxR আপনার পছন্দ-অপছন্দ, কাজ ও পরিচিতজন মনে রাখতে এটি ব্যবহার করবে।",
          color = LXR_FROST_SUBTEXT,
          fontSize = 12.sp,
        )
        OutlinedTextField(
          value = bio,
          onValueChange = {
            bio = it.take(3000)
            Store.setPersonalProfileBio(ctx, bio)
          },
          modifier = Modifier.fillMaxWidth().testTag("personal_bio_input"),
          shape = RoundedCornerShape(16.dp),
          minLines = 3,
          maxLines = 6,
          placeholder = { Text("তোমার পছন্দ, পেশা বা জরুরি তথ্য লিখে রাখো বস...", color = LXR_FROST_SUBTEXT) },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = Color.White,
              unfocusedContainerColor = Color.White.copy(alpha = 0.92f),
              focusedTextColor = LXR_FROST_NAVY,
              unfocusedTextColor = LXR_FROST_NAVY,
              focusedBorderColor = LXR_GLOW_BLUE,
              unfocusedBorderColor = LXR_FROST_BLUE,
            ),
        )
      }
    }

    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 20.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LxrGlossyOutlinedButton(
            text = "ক্লিপবোর্ড পড়ুন",
            onClick = {
              clipboardPreview =
                LxrUtilitiesRepository.getClipboardText(ctx).ifBlank { "(ক্লিপবোর্ড খালি)" }
            },
            modifier = Modifier.weight(1f),
            accentColor = LXR_FROST_ACCENT_TEXT,
            leadingContent = {
              Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
            },
          )
          LxrGlossyOutlinedButton(
            text = "Root স্ট্যাটাস চেক",
            onClick = {
              val res = LxrUtilitiesRepository.checkRootAccessReadOnly()
              rootReport = res.detailBn
              Toast.makeText(ctx, res.detailBn, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.weight(1f).testTag("root_check_btn"),
            accentColor = LXR_FROST_AMBER_TEXT,
            leadingContent = {
              Icon(Icons.Filled.Security, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
            },
          )
        }
        if (clipboardPreview.isNotBlank()) {
          Text("ক্লিপবোর্ড: $clipboardPreview", color = LXR_FROST_NAVY, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        rootReport?.let { rep ->
          Text(rep, color = LXR_FROST_AMBER_TEXT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }

    if (auditLogs.isNotEmpty()) {
      item {
        Text("সেফটি ও অটোমেশন অডিট লগ", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
      items(auditLogs) { entry ->
        Text(
          text = entry,
          color = LXR_FROST_NAVY,
          fontSize = 12.sp,
          modifier =
            Modifier
              .fillMaxWidth()
              .lxrFrostedCard(cornerRadius = 14.dp)
              .padding(12.dp),
        )
      }
    }
  }
}
