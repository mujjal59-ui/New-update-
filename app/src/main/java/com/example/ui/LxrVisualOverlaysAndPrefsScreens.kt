package com.example.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RecordVoiceOver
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CameraPillPosition
import com.example.data.HomeTheme
import com.example.data.LxrPersonalityMode
import com.example.data.OverlayDisplayMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.WakeSensitivity
import com.example.service.LxrEdgeGlowAndPillOverlay
import com.example.service.LxrWakePhraseTrainer
import com.example.service.RiyaVoiceManager
import java.util.Locale

@Composable
fun VisualOverlaysScreen(
  back: () -> Unit,
  onNavigate: (String) -> Unit = {},
) {
  val ctx = LocalContext.current
  var edgeCfg by remember { mutableStateOf(Store.edgeGlowConfig(ctx)) }
  var pillCfg by remember { mutableStateOf(Store.cameraPillConfig(ctx)) }
  val overlayOk = LxrEdgeGlowAndPillOverlay.canDrawOverlays(ctx)

  LaunchedEffect(Unit) {
    edgeCfg = Store.edgeGlowConfig(ctx)
    pillCfg = Store.cameraPillConfig(ctx)
  }

  fun updateEdge(next: com.example.data.EdgeGlowConfig) {
    edgeCfg = next
    Store.setEdgeGlowConfig(ctx, next)
    LxrEdgeGlowAndPillOverlay.sync(ctx, RiyaVoiceManager.isSpeaking.value)
  }

  fun updatePill(next: com.example.data.CameraPillConfig) {
    pillCfg = next
    Store.setCameraPillConfig(ctx, next)
    LxrEdgeGlowAndPillOverlay.sync(ctx, RiyaVoiceManager.isSpeaking.value)
  }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(FULL_BG_GRADIENT)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp)
        .testTag("visual_overlays_screen"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরুন", tint = Color.White)
        }
        PremiumIconBadge(Icons.Filled.AutoAwesome, "Visual Overlays", listOf(CYBER_CYAN, CYBER_PURPLE), 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("এজ গ্লো ও ক্যামেরা পিল স্টুডিও", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          Text("স্ক্রিনের চারপাশে নিয়োন গ্লো ও নচ অ্যানিমেশন", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        }
      }
    }

    if (!overlayOk) {
      item {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(Color(0xFF3A0B1B), RoundedCornerShape(14.dp))
              .border(1.dp, CYBER_RED, RoundedCornerShape(14.dp))
              .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Display over other apps অনুমতি চালু নেই।", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
          Button(
            onClick = {
              runCatching {
                ctx.startActivity(
                  Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = CYBER_RED),
          ) {
            Text("অনুমতি দিন", color = Color.White, fontSize = 11.sp)
          }
        }
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("এজ গ্লো (Screen Edge Glow)", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
          Switch(checked = edgeCfg.enabled, onCheckedChange = { updateEdge(edgeCfg.copy(enabled = it)) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OverlayDisplayMode.entries.forEach { m ->
            FilterChip(
              selected = edgeCfg.mode == m,
              onClick = { updateEdge(edgeCfg.copy(mode = m)) },
              label = { Text(m.labelBn, fontSize = 10.sp) },
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LxrEdgeGlowAndPillOverlay.EDGE_COLORS.forEachIndexed { idx, argb ->
            Box(
              modifier =
                Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(Color(argb))
                  .border(
                    width = if (!edgeCfg.rainbow && edgeCfg.colorIndex == idx) 3.dp else 1.dp,
                    color = Color.White,
                    shape = CircleShape,
                  )
                  .clickable { updateEdge(edgeCfg.copy(colorIndex = idx, rainbow = false)) },
            )
          }
          FilterChip(
            selected = edgeCfg.rainbow,
            onClick = { updateEdge(edgeCfg.copy(rainbow = !edgeCfg.rainbow)) },
            label = { Text("Rainbow", fontSize = 10.sp) },
          )
        }
        Text("Brightness: ${edgeCfg.brightnessPercent}% | Thickness: ${edgeCfg.thicknessDp}dp | Speed: ${edgeCfg.speed}", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        Slider(
          value = edgeCfg.brightnessPercent.toFloat(),
          onValueChange = { updateEdge(edgeCfg.copy(brightnessPercent = it.toInt())) },
          valueRange = 10f..100f,
        )
        Slider(
          value = edgeCfg.thicknessDp.toFloat(),
          onValueChange = { updateEdge(edgeCfg.copy(thicknessDp = it.toInt())) },
          valueRange = 2f..24f,
        )
        Button(
          onClick = {
            if (!overlayOk) Toast.makeText(ctx, "আগে Overlay অনুমতি চালু করুন", Toast.LENGTH_SHORT).show()
            else LxrEdgeGlowAndPillOverlay.testEdgeGlow5s(ctx)
          },
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
          modifier = Modifier.fillMaxWidth().height(46.dp).testTag("edge_glow_test_btn"),
        ) {
          Text("Test Edge Glow (5s)", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("ক্যামেরা পিল (Top Camera Pill)", color = CYBER_PURPLE, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
          Switch(checked = pillCfg.enabled, onCheckedChange = { updatePill(pillCfg.copy(enabled = it)) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CameraPillPosition.entries.forEach { pos ->
            FilterChip(
              selected = pillCfg.position == pos,
              onClick = { updatePill(pillCfg.copy(position = pos)) },
              label = { Text(pos.labelBn, fontSize = 10.sp) },
            )
          }
        }
        Text("Size: ${pillCfg.sizePercent}% | Top Margin: ${pillCfg.topMarginDp}dp", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        Slider(
          value = pillCfg.sizePercent.toFloat(),
          onValueChange = { updatePill(pillCfg.copy(sizePercent = it.toInt())) },
          valueRange = 60f..160f,
        )
        Button(
          onClick = {
            if (!overlayOk) Toast.makeText(ctx, "আগে Overlay অনুমতি চালু করুন", Toast.LENGTH_SHORT).show()
            else LxrEdgeGlowAndPillOverlay.testCameraPill6s(ctx)
          },
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_PURPLE),
          modifier = Modifier.fillMaxWidth().height(46.dp).testTag("camera_pill_test_btn"),
        ) {
          Text("Test Camera Pill (6s)", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    }

    item {
      OutlinedButton(
        onClick = {
          LxrEdgeGlowAndPillOverlay.hideAll()
          updateEdge(com.example.data.EdgeGlowConfig())
          updatePill(com.example.data.CameraPillConfig())
        },
        modifier = Modifier.fillMaxWidth().height(46.dp),
      ) {
        Text("সব ওভারলে বন্ধ ও রিসেট করুন", color = CYBER_RED, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
fun PersonalityAndProfileScreen(
  back: () -> Unit,
  onNavigate: (String) -> Unit = {},
) {
  val ctx = LocalContext.current
  val themeIdx by RiyaState.homeThemeIndex.collectAsState()
  var personality by remember { mutableStateOf(Store.personalityMode(ctx)) }
  var pitch by remember { mutableStateOf(Store.voicePitch(ctx)) }
  var sleeping by remember { mutableStateOf(Store.isSleeping(ctx)) }
  var ownerName by remember { mutableStateOf(Store.ownerDisplayName(ctx)) }
  var aiName by remember { mutableStateOf(Store.aiSpokenName(ctx)) }
  var countryCode by remember { mutableStateOf(Store.bdCountryCode(ctx)) }
  var notifyArrival by remember { mutableStateOf(Store.notifyOnIncomingMsg(ctx)) }
  var wakeSens by remember { mutableStateOf(Store.wakeSensitivity(ctx)) }
  var wakeSampleCount by remember { mutableStateOf(LxrWakePhraseTrainer.getSavedSampleCount(ctx)) }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(FULL_BG_GRADIENT)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp)
        .testTag("profile_personality_screen"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরুন", tint = Color.White)
        }
        PremiumIconBadge(Icons.Filled.Face, "Profile", listOf(CYBER_RED, CYBER_PURPLE), 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("পার্সোনালিটি, ভয়েস পিচ ও প্রোফাইল", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
          Text("Care / Boss / Friend মোড, পিচ, স্লিপ/ওয়েক ও পরিচয়", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        }
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("ক্যারেক্টার ও হোম থিম", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          HomeTheme.entries.forEach { t ->
            FilterChip(
              selected = themeIdx == t.id,
              onClick = { Store.setHomeTheme(ctx, t) },
              label = { Text(t.titleBn.take(14), fontSize = 10.sp) },
            )
          }
        }
        Text("পার্সোনালিটি মোড:", color = CYBER_AMBER, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        LxrPersonalityMode.entries.forEach { mode ->
          FilterChip(
            selected = personality == mode,
            onClick = {
              personality = mode
              Store.setPersonalityMode(ctx, mode)
            },
            label = { Text("${mode.titleBn} — ${mode.subtitleBn}", fontSize = 11.sp) },
            modifier = Modifier.fillMaxWidth().testTag("personality_chip_${mode.id}"),
          )
        }
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("ভয়েস পিচ (Voice Pitch: ${String.format(Locale.US, "%.2fx", pitch)})", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Slider(
          value = pitch,
          onValueChange = {
            pitch = it
            Store.setVoicePitch(ctx, it)
            RiyaVoiceManager.setVoicePitch(it)
            RiyaState.live?.updateVoicePitch(it)
          },
          valueRange = Store.MIN_VOICE_PITCH..Store.MAX_VOICE_PITCH,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(onClick = {
            val p = (pitch - 0.1f).coerceAtLeast(Store.MIN_VOICE_PITCH)
            pitch = p; Store.setVoicePitch(ctx, p); RiyaVoiceManager.setVoicePitch(p)
          }) { Text("Lower", color = Color.White, fontSize = 11.sp) }
          OutlinedButton(onClick = {
            pitch = 1.0f; Store.setVoicePitch(ctx, 1.0f); RiyaVoiceManager.setVoicePitch(1.0f)
          }) { Text("Reset", color = CYBER_CYAN, fontSize = 11.sp) }
          OutlinedButton(onClick = {
            val p = (pitch + 0.1f).coerceAtMost(Store.MAX_VOICE_PITCH)
            pitch = p; Store.setVoicePitch(ctx, p); RiyaVoiceManager.setVoicePitch(p)
          }) { Text("Higher", color = Color.White, fontSize = 11.sp) }
          Spacer(Modifier.weight(1f))
          Button(
            onClick = {
              RiyaVoiceManager.initialize(ctx)
              RiyaVoiceManager.speakUrgent(ctx, "বস, এখন আমার কণ্ঠস্বর ও পিচ কেমন শোনাচ্ছে?")
            },
            colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
          ) {
            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("টেস্ট", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
          }
        }
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("ঘুম মোড (Sleep LxR / Hey LxR)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(if (sleeping) "এখন ঘুমাচ্ছে — Hey LxR বললে জাগবে" else "এখন জাগ্রত", color = CYBER_AMBER, fontSize = 11.sp)
          }
          Switch(checked = sleeping, onCheckedChange = { sleeping = it; Store.setSleeping(ctx, it) })
        }
        Text("ওয়েক-ওয়ার্ড ট্রেনিং স্যাম্পল: $wakeSampleCount/${LxrWakePhraseTrainer.TARGET_SAMPLES}", color = CYBER_CYAN, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          WakeSensitivity.entries.forEach { s ->
            FilterChip(
              selected = wakeSens == s,
              onClick = { wakeSens = s; Store.setWakeSensitivity(ctx, s) },
              label = { Text(s.labelBn.take(8), fontSize = 10.sp) },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              wakeSampleCount = LxrWakePhraseTrainer.recordSignatureSample(ctx, "Hey LxR", 0.72f)
              Toast.makeText(ctx, "ওয়েক স্যাম্পল $wakeSampleCount/${LxrWakePhraseTrainer.TARGET_SAMPLES} সংরক্ষিত ✓", Toast.LENGTH_SHORT).show()
            },
            colors = ButtonDefaults.buttonColors(containerColor = CYBER_GREEN),
            modifier = Modifier.weight(1f).testTag("wake_record_sample_btn"),
          ) {
            Text("স্যাম্পল রেকর্ড", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = {
              LxrWakePhraseTrainer.clearSamples(ctx)
              wakeSampleCount = 0
            },
            modifier = Modifier.weight(1f),
          ) {
            Text("রিসেট", color = CYBER_RED, fontSize = 12.sp)
          }
        }
      }
    }

    item {
      Column(
        modifier = Modifier.fillMaxWidth().background(CYBER_CARD, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("বস ও এল এক্স আর প্রোফাইল", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        OutlinedTextField(
          value = ownerName,
          onValueChange = { ownerName = it },
          label = { Text("বসের প্রদর্শন নাম") },
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = aiName,
          onValueChange = { aiName = it },
          label = { Text("অ্যাসিস্ট্যান্ট স্পোকেন নাম (ডিফল্ট LxR)") },
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = countryCode,
          onValueChange = { countryCode = it },
          label = { Text("ডিফল্ট কান্ট্রি কোড (যেমন 880)") },
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("নতুন মেসেজে ভয়েস ঘোষণা", color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
          Switch(checked = notifyArrival, onCheckedChange = { notifyArrival = it; Store.setNotifyOnIncomingMsg(ctx, it) })
        }
        Button(
          onClick = {
            Store.setOwnerDisplayName(ctx, ownerName)
            Store.setAiSpokenName(ctx, aiName)
            Store.setBdCountryCode(ctx, countryCode)
            Toast.makeText(ctx, "প্রোফাইল সেভ হয়েছে ✓", Toast.LENGTH_SHORT).show()
          },
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
          modifier = Modifier.fillMaxWidth().height(46.dp).testTag("save_profile_btn"),
        ) {
          Text("সেভ করুন", color = Color.Black, fontWeight = FontWeight.Bold)
        }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(Color(0xFF140D2C), RoundedCornerShape(10.dp))
              .border(1.dp, CYBER_AMBER.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
              .padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Filled.Lock, contentDescription = "Locked Creator", tint = CYBER_AMBER, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(8.dp))
          Text("Creator (স্থায়ী): ${Store.CREATOR_LOCKED_NAME}", color = CYBER_AMBER, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}
