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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutomationControlState
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.ConversationReplyState
import com.example.service.LxrAutoReplySafetyGuard
import com.example.service.LxrClipboardAndRootHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AutomationConsoleScreen(
  back: () -> Unit,
  onNavigate: (String) -> Unit = {},
) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val controlState by RiyaState.automationControlState.collectAsState()
  val conversations by LxrAutoReplySafetyGuard.conversations.collectAsState()
  val events by LxrAutoReplySafetyGuard.events.collectAsState()

  var waOn by remember { mutableStateOf(Store.autoReplyWhatsApp(ctx)) }
  var imoOn by remember { mutableStateOf(Store.autoReplyImo(ctx)) }
  var msgOn by remember { mutableStateOf(Store.autoReplyMessenger(ctx)) }
  var sendDelaySec by remember { mutableStateOf(Store.autoReplySendDelaySec(ctx)) }
  var personalBio by remember { mutableStateOf(Store.personalProfileBio(ctx)) }
  var rootReport by remember { mutableStateOf("রুট পরীক্ষা করতে 'Root যাচাই' চাপুন") }

  LaunchedEffect(Unit) {
    Store.automationControlState(ctx)
    LxrAutoReplySafetyGuard.refresh(ctx)
  }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(FULL_BG_GRADIENT)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp)
        .testTag("automation_console_screen"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরুন", tint = Color.White)
        }
        PremiumIconBadge(Icons.Filled.Security, "Automation", listOf(CYBER_GREEN, CYBER_BLUE), 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("অটো-রিপ্লাই কনসোল ও গার্ড", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          Text("২৪ ঘণ্টা OTP/লিংক সুরক্ষা, Pause/Stop ও প্রোফাইল কনটেক্সট", color = Color(0xFFAAB4D0), fontSize = 11.sp)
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
        Text("সিস্টেম অবস্থা: ${controlState.labelBn}", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = {
              val next =
                if (controlState == AutomationControlState.ACTIVE) AutomationControlState.PAUSED
                else {
                  LxrAutoReplySafetyGuard.resumeAllPaused(ctx)
                  AutomationControlState.ACTIVE
                }
              Store.setAutomationControlState(ctx, next)
            },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (controlState == AutomationControlState.ACTIVE) CYBER_AMBER else CYBER_GREEN,
              ),
            modifier = Modifier.weight(1f).height(48.dp).testTag("auto_pause_resume_btn"),
          ) {
            Text(
              if (controlState == AutomationControlState.ACTIVE) "Pause করুন" else "Resume করুন",
              color = Color.Black,
              fontWeight = FontWeight.Bold,
            )
          }
          Button(
            onClick = { Store.setAutomationControlState(ctx, AutomationControlState.STOPPED) },
            colors = ButtonDefaults.buttonColors(containerColor = CYBER_RED),
            modifier = Modifier.weight(1f).height(48.dp).testTag("auto_stop_all_btn"),
          ) {
            Text("Stop All", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              scope.launch {
                val rep = withContext(Dispatchers.IO) { LxrClipboardAndRootHelper.probeRootReadOnly() }
                rootReport = rep.summaryBn
              }
            },
            modifier = Modifier.height(44.dp).testTag("auto_root_check_btn"),
          ) {
            Icon(Icons.Filled.Shield, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Root যাচাই (Read-Only)", color = CYBER_CYAN, fontSize = 11.sp)
          }
        }
        Text(rootReport, color = Color(0xFFAAB4D0), fontSize = 11.sp)
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text("অ্যাপ ও নিরাপত্তা সেটিংস", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text("• OTP / PIN / http লিংক এলে অটো-রিপ্লাই ব্লক + ২৪ ঘণ্টা নীরব হোল্ড (সর্বদা চালু ✓)", color = CYBER_GREEN, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("WhatsApp অটো-রিপ্লাই", color = Color.White, modifier = Modifier.weight(1f))
          Switch(checked = waOn, onCheckedChange = { waOn = it; Store.setAutoReplyWhatsApp(ctx, it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("imo অটো-রিপ্লাই", color = Color.White, modifier = Modifier.weight(1f))
          Switch(checked = imoOn, onCheckedChange = { imoOn = it; Store.setAutoReplyImo(ctx, it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Messenger অটো-রিপ্লাই", color = Color.White, modifier = Modifier.weight(1f))
          Switch(checked = msgOn, onCheckedChange = { msgOn = it; Store.setAutoReplyMessenger(ctx, it) })
        }
        Text("সেন্ড-এর আগে নিরাপদ বিলম্ব: ${sendDelaySec} সেকেন্ড (২–৫s)", color = CYBER_CYAN, fontSize = 12.sp)
        Slider(
          value = sendDelaySec.toFloat(),
          onValueChange = {
            val s = it.toInt().coerceIn(2, 5)
            sendDelaySec = s
            Store.setAutoReplySendDelaySec(ctx, s)
          },
          valueRange = 2f..5f,
          steps = 2,
        )
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("পার্সোনাল প্রোফাইল (অটো-রিপ্লাই কনটেক্সট)", color = CYBER_AMBER, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
          Text("${personalBio.length}/3000", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        }
        OutlinedTextField(
          value = personalBio,
          onValueChange = { if (it.length <= 3000) personalBio = it },
          placeholder = { Text("যেমন: অফিস সময় সকাল ১০টা-৬টা, ব্যস্ত থাকলে পরে কল ব্যাক করবেন...", color = Color.Gray) },
          minLines = 3,
          maxLines = 5,
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth().testTag("personal_bio_input"),
        )
        Button(
          onClick = {
            Store.setPersonalProfileBio(ctx, personalBio)
            Toast.makeText(ctx, "পার্সোনাল প্রোফাইল সেভ হয়েছে ✓", Toast.LENGTH_SHORT).show()
          },
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
          modifier = Modifier.fillMaxWidth().height(44.dp).testTag("personal_bio_save_btn"),
        ) {
          Text("প্রোফাইল সেভ করুন", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    }

    if (conversations.isNotEmpty()) {
      item { Text("মনিটরকৃত চ্যাট (${conversations.size})", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
      items(conversations, key = { it.chatKey }) { conv ->
        Row(
          modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(12.dp)).padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text("${conv.appLabel} • ${conv.senderName}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(conv.state.labelBn, color = CYBER_AMBER, fontSize = 11.sp)
          }
          FilterChip(
            selected = conv.state == ConversationReplyState.ACTIVE,
            onClick = {
              val next =
                if (conv.state == ConversationReplyState.ACTIVE) ConversationReplyState.PAUSED
                else ConversationReplyState.ACTIVE
              LxrAutoReplySafetyGuard.setConversationState(ctx, conv.chatKey, conv.appLabel, conv.senderName, next)
            },
            label = { Text(if (conv.state == ConversationReplyState.ACTIVE) "Pause" else "Activate", fontSize = 10.sp) },
          )
        }
      }
    }

    item {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("অটো-রিপ্লাই ইভেন্ট লগ (${events.size})", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
        TextButton(
          onClick = { LxrAutoReplySafetyGuard.clearEvents(ctx) },
          modifier = Modifier.testTag("auto_clear_log_btn"),
        ) {
          Text("Clear Log", color = CYBER_RED, fontWeight = FontWeight.Bold)
        }
      }
    }

    items(events, key = { it.id }) { ev ->
      Column(
        modifier = Modifier.fillMaxWidth().background(Color(0xFF130B2A), RoundedCornerShape(10.dp)).padding(10.dp),
      ) {
        Text("${ev.timestampLabel} • ${ev.appLabel} (${ev.senderName}) [${ev.status}]", color = CYBER_CYAN, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(ev.summary, color = Color.White, fontSize = 12.sp)
      }
    }
  }
}
