package com.example.ui

import android.app.Activity
import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.HomeTheme
import com.example.data.ReplyDelayOption
import com.example.data.ReplyLimitOption
import com.example.data.RiyaPreferences
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.VoiceGender
import com.example.data.VoiceMatchSensitivity
import com.example.service.AccessibilityStatusMonitor
import com.example.service.Keep
import com.example.service.LxrCompanionAgent
import com.example.service.LxrDeviceAndHardwareEngine
import com.example.service.LxrReferenceVoiceAnalyzer
import com.example.service.ReplyPolicyScheduler
import com.example.service.RiyaAccessibilityService
import com.example.service.RiyaVoiceManager
import com.example.service.VoiceMatchManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun hasPerm(c: Context, p: String): Boolean =
  ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

@Composable
fun SubPageTopBar(
  title: String,
  icon: ImageVector,
  iconColors: List<Color>,
  onBack: () -> Unit,
  onNavigate: (String) -> Unit,
) {
  val ctx = LocalContext.current
  val isDark = LocalLxrDarkTheme.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .shadow(12.dp, RoundedCornerShape(28.dp), spotColor = LXR_GLOW_SKY.copy(alpha = if (isDark) 0.50f else 0.35f))
        .clip(RoundedCornerShape(28.dp))
        .background(lxrHeaderBrush())
        .border(
          1.4.dp,
          if (isDark) Color(0xFF38BDF8).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.92f),
          RoundedCornerShape(28.dp),
        )
        .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
      onClick = onBack,
      modifier =
        Modifier
          .size(48.dp)
          .shadow(6.dp, CircleShape, spotColor = LXR_GLOW_BLUE.copy(alpha = 0.25f))
          .clip(CircleShape)
          .background(lxrCardBrush())
          .border(
            1.dp,
            if (isDark) Color(0xFF38BDF8).copy(alpha = 0.75f) else Color.White,
            CircleShape,
          ),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = "Back",
        tint = lxrPrimaryInk(),
      )
    }
    Spacer(Modifier.width(8.dp))
    PremiumIconBadge(icon = icon, contentDescription = title, colors = iconColors, sizeDp = 34)
    Spacer(Modifier.width(10.dp))
    Text(
      text = title,
      fontSize = 17.5.sp,
      color = lxrPrimaryInk(),
      fontWeight = FontWeight.ExtraBold,
      modifier = Modifier.weight(1f),
    )
    PremiumThreeDotButton(
      onNavigate = onNavigate,
      onRunVoiceTest = {
        RiyaVoiceManager.speakUrgent(
          ctx,
          "বস, আমি LXR--AI। সব সিস্টেম এবং ভয়েস স্পষ্টভাবে কাজ করছে।",
        )
      },
    )
  }
}

private data class PermItem(
  val name: String,
  val why: String,
  val icon: ImageVector,
  val colors: List<Color>,
  val ok: Boolean,
  val go: () -> Unit,
  val hint: String? = null,
  val hintLabel: String = "",
  val hintGo: (() -> Unit)? = null,
)

private class SpItem(val id: String, val ok: Boolean, val go: () -> Unit)

@Composable
fun PermPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  var tick by remember { mutableIntStateOf(0) }
  val resume by RiyaState.resume.collectAsState()
  LaunchedEffect(Unit) {
    while (true) {
      delay(800)
      tick++
    }
  }
  val stamp = tick + resume
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
  val multi =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
  fun rt(p: String) = { launcher.launch(p) }
  fun open(i: Intent) {
    try {
      ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
      Keep.openAppInfo(ctx)
    }
  }

  val pkg = Uri.parse("package:${ctx.packageName}")
  val prefs = ctx.getSharedPreferences("riya_ai", Context.MODE_PRIVATE)
  val accOk = remember(stamp) { Keep.accessibilityOn(ctx) }
  val notifOk = remember(stamp) {
    try {
      NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    } catch (_: Exception) {
      false
    }
  }
  val overlayOk = Settings.canDrawOverlays(ctx)
  val batOk =
    runCatching {
      (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(
        ctx.packageName
      ) == true
    }.getOrDefault(false)
  val dndOk =
    runCatching {
      (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
        ?.isNotificationPolicyAccessGranted == true
    }.getOrDefault(false)
  val writeOk = remember(stamp) { LxrDeviceAndHardwareEngine.isWriteSettingsGranted(ctx) }
  val assistOk = remember(stamp) { LxrDeviceAndHardwareEngine.isDefaultAssistant(ctx) }
  val devAdminOk = remember(stamp) { LxrDeviceAndHardwareEngine.isDeviceAdminActive(ctx) }
  val alarmOk = remember(stamp) { LxrDeviceAndHardwareEngine.canScheduleExactAlarms(ctx) }
  val oemOk = prefs.getBoolean("oemDone", false)
  val accGo = { if (!Keep.ensureAccessibility(ctx)) Keep.openAccessibility(ctx) }
  val notifGo = { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
  val writeGo = { open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg)) }
  val assistGo = {
    try {
      ctx.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Throwable) {
      open(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }
  }
  val devAdminGo = { LxrDeviceAndHardwareEngine.openDeviceAdminSettings(ctx) }
  val alarmGo: () -> Unit = { LxrDeviceAndHardwareEngine.openExactAlarmSettings(ctx) }
  val batGo = { Keep.openBattery(ctx) }
  val oemGo = {
    prefs.edit().putBoolean("oemDone", true).apply()
    Keep.openOemAutostart(ctx)
  }

  val runtime = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
    add(Manifest.permission.CAMERA)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.CALL_PHONE)
    add(Manifest.permission.READ_CALL_LOG)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
  }
  val missingRt = runtime.filter { !hasPerm(ctx, it) }
  val specials =
    listOf(
      SpItem("acc", accOk, accGo),
      SpItem("notif", notifOk, notifGo),
      SpItem("overlay", overlayOk) { open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)) },
      SpItem("write", writeOk, writeGo),
      SpItem("assist", assistOk, assistGo),
      SpItem("dev_admin", devAdminOk, devAdminGo),
      SpItem("alarm", alarmOk, alarmGo),
      SpItem("bat", batOk, batGo),
      SpItem("dnd", dndOk) { open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
      SpItem("oem", oemOk, oemGo),
    )

  var wizard by remember { mutableStateOf(false) }
  var lastActed by remember { mutableIntStateOf(-1) }
  val asked = remember { mutableSetOf<String>() }
  var askedRt by remember { mutableStateOf(false) }
  LaunchedEffect(stamp, wizard) {
    if (!wizard || resume == lastActed) return@LaunchedEffect
    if (!askedRt && missingRt.isNotEmpty()) {
      askedRt = true
      lastActed = resume
      multi.launch(missingRt.toTypedArray())
      return@LaunchedEffect
    }
    val next = specials.firstOrNull { !it.ok && it.id !in asked }
    if (next != null) {
      asked.add(next.id)
      if (next.id == "acc" && Keep.ensureAccessibility(ctx)) {
        lastActed = -1
        return@LaunchedEffect
      }
      lastActed = resume
      next.go()
      return@LaunchedEffect
    }
    wizard = false
    val allOk = missingRt.isEmpty() && specials.all { it.ok || it.id == "oem" }
    Toast.makeText(
        ctx,
        if (allOk) "সব অনুমতি চালু ✓" else "কিছু অনুমতি এখনও বাকি, নিচে দেখুন",
        Toast.LENGTH_LONG,
      )
      .show()
  }

  val list =
    listOf(
      PermItem(
        "Accessibility Service",
        "ফোন নিয়ন্ত্রণ, imo সেন্ড ও সম্পূর্ণ স্ক্রিন রিডিংয়ের জন্য",
        Icons.Filled.AccessibilityNew,
        listOf(CYBER_RED, CYBER_PURPLE),
        accOk,
        accGo,
        hint =
          "সুইচ ধূসর হলে বা চালু না হলে: App info → ⋮ (উপরে ডানে) → Restricted settings অনুমতি দিন, তারপর আবার Allow চাপুন।",
        hintLabel = "App info খুলুন",
        hintGo = { Keep.openAppInfo(ctx) },
      ),
      PermItem(
        "Notification Access",
        "WhatsApp, imo ও Messenger-এ মেসেজ এলে সাথে সাথে বসকে জানাতে",
        Icons.Filled.Notifications,
        listOf(CYBER_GREEN, CYBER_CYAN),
        notifOk,
        notifGo,
      ),
      PermItem(
        "Microphone",
        "স্পষ্ট বাংলা ভয়েস কথা বলার জন্য",
        Icons.Filled.Mic,
        listOf(CYBER_CYAN, CYBER_BLUE),
        hasPerm(ctx, Manifest.permission.RECORD_AUDIO),
        rt(Manifest.permission.RECORD_AUDIO),
      ),
      PermItem(
        "Bluetooth",
        "ব্লুটুথ হেডসেট/TWS কানেক্টের জন্য",
        Icons.Filled.Bluetooth,
        listOf(CYBER_BLUE, CYBER_CYAN),
        Build.VERSION.SDK_INT < 31 || hasPerm(ctx, Manifest.permission.BLUETOOTH_CONNECT),
        if (Build.VERSION.SDK_INT >= 31) rt(Manifest.permission.BLUETOOTH_CONNECT) else ({}),
      ),
      PermItem(
        "Camera",
        "ছবি দেখে কথা বলার জন্য",
        Icons.Filled.PhotoCamera,
        listOf(CYBER_PURPLE, CYBER_RED),
        hasPerm(ctx, Manifest.permission.CAMERA),
        rt(Manifest.permission.CAMERA),
      ),
      PermItem(
        "Display over apps",
        "অন্যান্য অ্যাপের ওপর নির্বিঘ্নে কাজ করতে",
        Icons.Filled.Layers,
        listOf(CYBER_AMBER, CYBER_RED),
        overlayOk,
        specials[2].go,
      ),
      PermItem(
        "Modify System Settings",
        "ব্রাইটনেস, অটো-রোটেট ও সিস্টেম সেটিংস সরাসরি বদলাতে",
        Icons.Filled.Settings,
        listOf(CYBER_CYAN, CYBER_PURPLE),
        writeOk,
        writeGo,
        hint =
          "সুইচ ধূসর (Greyed out) থাকলে: App info খুলুন → উপরে ডানে ⋮ → Allow restricted settings চালু করুন, তারপর এখানে Allow দিন।",
        hintLabel = "App info খুলুন (Restricted settings)",
        hintGo = { Keep.openAppInfo(ctx) },
      ),
      PermItem(
        "Default Digital Assistant",
        "ফোনের ডিফল্ট ডিজিটাল অ্যাসিস্ট্যান্ট ও দ্রুত স্ক্রিন রিডিংয়ের জন্য",
        Icons.Filled.Assistant,
        listOf(CYBER_PURPLE, CYBER_CYAN),
        assistOk,
        assistGo,
        hint = "Android Default digital assistant app তালিকা থেকে LXR--AI নির্বাচন করুন।",
        hintLabel = "Assistant সেটিংস খুলুন",
        hintGo = assistGo,
      ),
      PermItem(
        "Device Admin App",
        "তাৎক্ষণিক স্ক্রিন লক ও ব্যাকগ্রাউন্ড সুরক্ষা নিশ্চিত করতে",
        Icons.Filled.VerifiedUser,
        listOf(CYBER_RED, CYBER_CYAN),
        devAdminOk,
        devAdminGo,
        hint =
          "'Controlled by Restricted Setting' দেখালে App info → উপরে ডানে ⋮ → Allow restricted settings চালু করে Activate দিন।",
        hintLabel = "App info খুলুন (Restricted settings)",
        hintGo = { Keep.openAppInfo(ctx) },
      ),
      PermItem(
        "Alarms & reminders",
        "সঠিক সময়ে রিমাইন্ডার, সরাসরি ফোন অ্যালার্ম ও ২৪/৭ ব্যাকগ্রাউন্ড সচল রাখতে",
        Icons.Filled.Notifications,
        listOf(CYBER_AMBER, CYBER_GREEN),
        alarmOk,
        alarmGo,
        hint =
          "Alarms & reminders তালিকা থেকে LXR--AI এর সুইচ Allow করুন (সুইচ ধূসর বা তালিকায় না দেখালে App info → ⋮ → Allow restricted settings চালু করে আবার চেষ্টা করুন)।",
        hintLabel = "Alarms & reminders খুলুন",
        hintGo = alarmGo,
      ),
      PermItem(
        "Battery optimization OFF",
        "ব্যাকগ্রাউন্ডে LXR--AI ও Accessibility সচল রাখতে",
        Icons.Filled.BatteryChargingFull,
        listOf(CYBER_GREEN, CYBER_BLUE),
        batOk,
        batGo,
      ),
      PermItem(
        "Autostart / Background (Infinix XOS)",
        "Infinix Android 16 যেন LXR--AI বা Accessibility বন্ধ না করে",
        Icons.Filled.RocketLaunch,
        listOf(CYBER_RED, CYBER_AMBER),
        oemOk,
        oemGo,
        hint = "Infinix Phone Master-এ LXR--AI এর Auto-start ও Background চালু রাখুন।",
      ),
      PermItem(
        "Do Not Disturb access",
        "ফোন সাইলেন্ট বা ভাইব্রেট করার জন্য",
        Icons.Filled.DoNotDisturbOn,
        listOf(CYBER_PURPLE, CYBER_BLUE),
        dndOk,
        { open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
      ),
      PermItem(
        "Contacts",
        "নাম দিয়ে সরাসরি কল ও চ্যাট খুঁজতে",
        Icons.Filled.Contacts,
        listOf(CYBER_AMBER, CYBER_CYAN),
        hasPerm(ctx, Manifest.permission.READ_CONTACTS),
        rt(Manifest.permission.READ_CONTACTS),
      ),
      PermItem(
        "Phone calls",
        "কল লাগানোর জন্য",
        Icons.Filled.Call,
        listOf(CYBER_GREEN, CYBER_PURPLE),
        hasPerm(ctx, Manifest.permission.CALL_PHONE),
        rt(Manifest.permission.CALL_PHONE),
      ),
      PermItem(
        "Call Logs",
        "ডায়ালারের আসা, করা ও মিসড কল লগ পড়ে শোনাতে",
        Icons.Filled.History,
        listOf(CYBER_BLUE, CYBER_PURPLE),
        hasPerm(ctx, Manifest.permission.READ_CALL_LOG),
        rt(Manifest.permission.READ_CALL_LOG),
      ),
      PermItem(
        "Location (GPS)",
        "বসের বর্তমান ঠিকানা জানাতে ও ম্যাপ নেভিগেশন চালু করতে",
        Icons.Filled.LocationOn,
        listOf(CYBER_CYAN, CYBER_GREEN),
        hasPerm(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ||
          hasPerm(ctx, Manifest.permission.ACCESS_COARSE_LOCATION),
        rt(Manifest.permission.ACCESS_FINE_LOCATION),
      ),
    )

  Column(
    Modifier.fillMaxSize().lxrPageBackground().statusBarsPadding().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SubPageTopBar(
      title = "Permissions",
      icon = Icons.Filled.AccessibilityNew,
      iconColors = listOf(CYBER_RED, CYBER_PURPLE),
      onBack = back,
      onNavigate = onNavigate,
    )
    Button(
      onClick = {
        asked.clear()
        askedRt = false
        lastActed = -1
        wizard = true
      },
      modifier = Modifier.fillMaxWidth().testTag("enable_all_perms_button"),
      colors = ButtonDefaults.buttonColors(containerColor = CYBER_RED),
    ) {
      Text(if (wizard) "চালু করা হচ্ছে… প্রতিটি পেজে Allow দিন" else "⚡ সব একসাথে চালু করুন")
    }
    Column(
      Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 16.dp, glowColor = LXR_GLOW_SKY)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      val selfHealOn = remember(stamp) { Keep.canSelfEnable(ctx) }
      Text(
        "🛡️ Accessibility অটো-বন্ধ প্রতিরোধ গার্ড",
        color = lxrPrimaryInk(),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 13.5.sp,
      )
      Text(
        if (selfHealOn)
          "অটো-রিপেয়ার সক্রিয় ✓ — OS বন্ধ করলেও LXR--AI নিজেই সাথে সাথে চালু করে নেবে।"
        else
          "ফোন যেন Accessibility বন্ধ না করে সেজন্য Battery Unrestricted + Restricted Settings চালু রাখুন।",
        color = lxrSubInk(),
        fontSize = 11.5.sp,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = batGo,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          colors = lxrNeonOutlinedButtonColors(lxrPrimaryInk()),
        ) {
          Text("Battery", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        OutlinedButton(
          onClick = { Keep.openAppInfo(ctx) },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          colors = lxrNeonOutlinedButtonColors(lxrPrimaryInk()),
        ) {
          Text("Restricted", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        OutlinedButton(
          onClick = oemGo,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          colors = lxrNeonOutlinedButtonColors(lxrPrimaryInk()),
        ) {
          Text("Autostart", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
      }
    }
    LazyColumn(
      modifier = Modifier.testTag("perm_list"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(list) { p ->
        Column(
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = if (p.ok) Color(0xFF10B981) else CYBER_RED)
            .border(
              1.1.dp,
              if (p.ok) Color(0xFF10B981).copy(alpha = 0.45f) else CYBER_RED.copy(alpha = 0.45f),
              RoundedCornerShape(18.dp),
            )
            .padding(14.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIconBadge(p.icon, p.name, p.colors, sizeDp = 38)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
              Text(p.name, color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(p.why, color = lxrSubInk(), fontSize = 12.sp)
            }
            if (p.ok) {
              Text("✓ ON", color = lxrGreenInk(), fontWeight = FontWeight.ExtraBold)
            } else {
              Button(p.go, colors = ButtonDefaults.buttonColors(containerColor = CYBER_RED, contentColor = Color.White)) {
                Text("Allow", fontWeight = FontWeight.Bold)
              }
            }
          }
          if (p.hint != null && !p.ok) {
            Text(p.hint, color = lxrSubInk(), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            if (p.hintGo != null) {
              TextButton(p.hintGo) { Text(p.hintLabel, color = lxrAccentInk(), fontWeight = FontWeight.Bold) }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  var key by remember { mutableStateOf(Store.apiKey(ctx)) }
  var model by remember { mutableStateOf(Store.model(ctx)) }
  var customLiveModel by remember { mutableStateOf(Store.customLiveModelName(ctx)) }
  var customCodeModel by remember { mutableStateOf(Store.customCodeModelName(ctx)) }
  var thinkingMode by remember { mutableStateOf(Store.thinkingModeEnabled(ctx)) }
  var jarvisMode by remember { mutableStateOf(Store.isJarvisModeActive(ctx)) }
  var extraModel by remember { mutableStateOf(Store.extraCriticalModel(ctx)) }
  var voice by remember { mutableStateOf(Store.voice(ctx)) }
  var ttsCloud by remember { mutableStateOf(Store.ttsCloudEnabled(ctx)) }
  var ttsStyle by remember { mutableStateOf(Store.ttsStyleInstruction(ctx)) }
  var ttsProvider by remember { mutableStateOf(Store.ttsProviderId(ctx)) }
  var elevenEnabled by remember { mutableStateOf(Store.elevenLabsEnabled(ctx)) }
  var elevenKey by remember { mutableStateOf(Store.elevenLabsApiKey(ctx)) }
  var elevenVoiceId by remember { mutableStateOf(Store.elevenLabsVoiceId(ctx)) }
  var elevenModelId by remember { mutableStateOf(Store.elevenLabsModelId(ctx)) }
  var elevenStability by remember { mutableFloatStateOf(Store.elevenLabsStability(ctx)) }
  var elevenSimilarity by remember { mutableFloatStateOf(Store.elevenLabsSimilarity(ctx)) }
  var elevenStyle by remember { mutableFloatStateOf(Store.elevenLabsStyle(ctx)) }
  var elevenStatusMsg by remember { mutableStateOf("") }
  val ttsStatus by RiyaVoiceManager.ttsStatusLabel.collectAsState()
  var voiceSpeed by remember { mutableFloatStateOf(Store.voiceSpeed(ctx)) }
  var voicePitch by remember { mutableFloatStateOf(Store.voicePitch(ctx)) }
  var whisperBoost by remember { mutableStateOf(Store.whisperBoost(ctx)) }
  var lowNetFast by remember { mutableStateOf(Store.lowNetFastMode(ctx)) }
  var eqLowDb by remember { mutableFloatStateOf(Store.eqLowGainDb(ctx)) }
  var eqMidDb by remember { mutableFloatStateOf(Store.eqMidGainDb(ctx)) }
  var eqHighDb by remember { mutableFloatStateOf(Store.eqHighGainDb(ctx)) }
  val refVoiceAnalysis = remember { LxrReferenceVoiceAnalyzer.analyzeReferenceVoice(ctx) }
  var genderFilter by remember { mutableStateOf<VoiceGender?>(null) }
  var show by remember { mutableStateOf(false) }
  val voicePrefs = remember { RiyaPreferences(ctx) }
  val voiceScope = rememberCoroutineScope()
  val liveModelFlow by RiyaState.liveModelId.collectAsState()
  val jarvisModeFlow by RiyaState.jarvisModeActive.collectAsState()
  val delaySecState by RiyaState.replyDelaySeconds.collectAsState()
  val limitMaxState by RiyaState.replyLimitMax.collectAsState()
  val dispatchedCount by ReplyPolicyScheduler.dispatchedCount.collectAsState()
  var selectedReplyDelay by remember { mutableStateOf(Store.replyDelayOption(ctx)) }
  var selectedReplyLimit by remember { mutableStateOf(Store.replyLimitOption(ctx)) }

  LaunchedEffect(Unit) {
    val persistedModel = Store.model(ctx)
    model = persistedModel
    extraModel = Store.extraCriticalModel(ctx)
    jarvisMode = Store.isJarvisModeActive(ctx)
    thinkingMode = Store.thinkingModeEnabled(ctx)
    RiyaState.liveModelId.value = persistedModel
    RiyaState.extraCriticalModelId.value = extraModel
    RiyaState.jarvisModeActive.value = jarvisMode
    RiyaState.replyDelaySeconds.value = Store.replyDelaySeconds(ctx)
    RiyaState.replyLimitMax.value = Store.replyLimitMax(ctx)
    selectedReplyDelay = Store.replyDelayOption(ctx)
    selectedReplyLimit = Store.replyLimitOption(ctx)
    ReplyPolicyScheduler.syncFromStore(ctx)
  }
  LaunchedEffect(liveModelFlow) {
    if (liveModelFlow.isNotBlank() && liveModelFlow != model) {
      model = liveModelFlow
    }
  }
  LaunchedEffect(jarvisModeFlow) {
    jarvisMode = jarvisModeFlow
  }
  LaunchedEffect(delaySecState) {
    selectedReplyDelay = ReplyDelayOption.fromSeconds(delaySecState)
  }
  LaunchedEffect(limitMaxState) {
    selectedReplyLimit = ReplyLimitOption.fromMaxReplies(limitMaxState)
  }

  // 3-step Voice Match state inside Gemini API Key & Voice section
  var vmEnabled by remember { mutableStateOf(Store.voiceMatchEnabled(ctx)) }
  var vmSensitivity by remember { mutableStateOf(Store.voiceMatchSensitivity(ctx)) }
  var vmStamp by remember { mutableIntStateOf(0) }
  var recordingStep by remember { mutableIntStateOf(0) }
  var playingAudioStep by remember { mutableIntStateOf(0) }
  var testingMatch by remember { mutableStateOf(false) }
  var vmLevel by remember { mutableFloatStateOf(0f) }
  var vmFeedback by remember { mutableStateOf("") }
  var vmFeedbackPositive by remember { mutableStateOf(true) }
  var pendingVmAction by remember { mutableStateOf<(() -> Unit)?>(null) }

  val vmProfile = remember(vmStamp) { VoiceMatchManager.loadProfile(ctx, forceReload = true) }

  val vmMicPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        pendingVmAction?.invoke()
      } else {
        vmFeedback = "ভয়েস ম্যাচ ব্যবহারের জন্য মাইক্রোফোন অনুমতি দিন বস।"
        vmFeedbackPositive = false
      }
      pendingVmAction = null
    }

  DisposableEffect(Unit) {
    onDispose {
      VoiceMatchManager.cancelActiveCapture()
      VoiceMatchManager.stopStepAudio()
    }
  }

  fun startEnrollStep(stepNumber: Int) {
    val action = {
      playingAudioStep = 0
      VoiceMatchManager.stopStepAudio()
      recordingStep = stepNumber
      testingMatch = false
      vmFeedback = "ধাপ $stepNumber শুনছি ও কথা যাচাই করছি — সঠিক বাক্যটি বলুন..."
      vmFeedbackPositive = true
      VoiceMatchManager.enrollStep(
        ctx = ctx,
        step = stepNumber,
        onLevel = { vmLevel = it },
        onDone = { ok, msg ->
          recordingStep = 0
          vmLevel = 0f
          vmFeedback = msg
          vmFeedbackPositive = ok
          vmStamp++
          vmEnabled = Store.voiceMatchEnabled(ctx)
        },
      )
    }
    if (hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) {
      action()
    } else {
      pendingVmAction = action
      vmMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  fun startTestMatch() {
    val action = {
      playingAudioStep = 0
      VoiceMatchManager.stopStepAudio()
      testingMatch = true
      recordingStep = 0
      vmFeedback = "এখন কথা বলুন — বসের কণ্ঠ মিলিয়ে দেখছি..."
      vmFeedbackPositive = true
      VoiceMatchManager.testLiveMatch(
        ctx = ctx,
        onLevel = { vmLevel = it },
        onDone = { matched, msg ->
          testingMatch = false
          vmLevel = 0f
          vmFeedback = msg
          vmFeedbackPositive = matched
        },
      )
    }
    if (hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) {
      action()
    } else {
      pendingVmAction = action
      vmMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  val fieldColors = lxrNeonTextFieldColors()
  val isDark = LocalLxrDarkTheme.current

  fun applyVoiceSettings() {
    Store.setApiKey(ctx, key)
    val effectiveLive = customLiveModel.trim().ifBlank { model.trim() }.ifBlank { Store.DEFAULT_LIVE_MODEL }
    model = effectiveLive
    if (jarvisMode) {
      Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    } else {
      Store.setCustomLiveModelName(ctx, effectiveLive)
      Store.setCustomCodeModelName(ctx, customCodeModel)
      Store.setThinkingModeEnabled(ctx, thinkingMode)
      Store.setModel(ctx, effectiveLive)
      Store.setExtraCriticalModel(ctx, extraModel)
    }
    Store.setVoice(ctx, voice)
    Store.setTtsCloudEnabled(ctx, ttsCloud)
    Store.setTtsStyleInstruction(ctx, ttsStyle)
    Store.setTtsProviderId(ctx, ttsProvider)
    Store.setElevenLabsEnabled(ctx, elevenEnabled || ttsProvider == "elevenlabs")
    Store.setElevenLabsApiKey(ctx, elevenKey)
    Store.setElevenLabsVoiceId(ctx, elevenVoiceId)
    Store.setElevenLabsModelId(ctx, elevenModelId)
    Store.setElevenLabsStability(ctx, elevenStability)
    Store.setElevenLabsSimilarity(ctx, elevenSimilarity)
    Store.setElevenLabsStyle(ctx, elevenStyle)
    Store.setVoiceSpeed(ctx, voiceSpeed)
    Store.setVoicePitch(ctx, voicePitch)
    Store.setEqBands(ctx, eqLowDb, eqMidDb, eqHighDb)
    Store.setWhisperBoost(ctx, whisperBoost)
    Store.setLowNetFastMode(ctx, lowNetFast)
    Store.setVoiceMatchEnabled(ctx, vmEnabled)
    Store.setVoiceMatchSensitivity(ctx, vmSensitivity)
    RiyaVoiceManager.refreshVoicePreferences(ctx)
    RiyaState.live?.updatePlaybackSpeed(voiceSpeed)
  }

  fun updateSpeed(newRate: Float) {
    val snapped = ((newRate * 20f).toInt() / 20f).coerceIn(Store.MIN_VOICE_SPEED, Store.MAX_VOICE_SPEED)
    voiceSpeed = snapped
    Store.setVoiceSpeed(ctx, snapped)
    RiyaVoiceManager.refreshVoicePreferences(ctx)
    RiyaState.live?.updatePlaybackSpeed(snapped)
  }

  fun updatePitch(newPitch: Float) {
    val snapped = ((newPitch * 20f).toInt() / 20f).coerceIn(Store.MIN_VOICE_PITCH, Store.MAX_VOICE_PITCH)
    voicePitch = snapped
    Store.setVoicePitch(ctx, snapped)
    RiyaVoiceManager.refreshVoicePreferences(ctx)
  }

  Column(
    Modifier
      .fillMaxSize()
      .lxrPageBackground()
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SubPageTopBar(
      title = "Gemini API Key ও Voice",
      icon = Icons.Filled.Key,
      iconColors = listOf(CYBER_AMBER, CYBER_RED),
      onBack = back,
      onNavigate = onNavigate,
    )

    OutlinedTextField(
      value = key,
      onValueChange = { key = it },
      modifier = Modifier.fillMaxWidth().testTag("gemini_api_key_input"),
      label = { Text("Gemini Live & TTS API Key") },
      singleLine = true,
      colors = fieldColors,
      visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
      TextButton({ show = !show }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(if (show) "Hide Key" else "Show Key", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold)
      }
      Text(
        "Google AI Studio ফ্রি কী",
        color = LXR_FROST_SUBTEXT,
        fontSize = 11.5.sp,
      )
    }
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("gemini_api_key_link")
          .lxrFrostedCard(cornerRadius = 14.dp, glowColor = LXR_GLOW_SKY)
          .border(1.dp, LXR_GLOW_BLUE.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
          .clickable {
            try {
              ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/api-keys"))
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              )
            } catch (_: Throwable) {
              Toast.makeText(ctx, "ব্রাউজার খোলা যায়নি", Toast.LENGTH_SHORT).show()
            }
          }
          .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        "Gemini API key সংগ্রহ করুন:",
        color = LXR_FROST_NAVY,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
      )
      Text(
        "https://aistudio.google.com/api-keys",
        color = LXR_FROST_ACCENT_TEXT,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        textDecoration = TextDecoration.Underline,
      )
    }

    // Models Card (Frosted Glass)
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("custom_models_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          "Models",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
        )
        Text(
          when {
            jarvisMode -> "JARVIS Hybrid ON"
            thinkingMode -> "3.8 Thinking ON"
            else -> "Ready ⚡"
          },
          color =
            when {
              jarvisMode -> LXR_FROST_AMBER_TEXT
              thinkingMode -> LXR_FROST_GREEN_TEXT
              else -> LXR_FROST_AMBER_TEXT
            },
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        "Pick the ready models with the ⚡ button at the top. Use the fields below only for a custom name.",
        color = LXR_FROST_AMBER_TEXT,
        fontSize = 12.sp,
        lineHeight = 16.sp,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Store.LIVE_VOICE_MODEL_OPTIONS.forEach { opt ->
          val shortName =
            when (opt.id) {
              "gemini_3_1_flash_live" -> "3.1 Flash Live"
              "gemini_3_8_live" -> "3.8 Live"
              else -> "2.5 Native Audio"
            }
          val active = model.equals(opt.modelId, ignoreCase = true) && !thinkingMode && !jarvisMode
          FilterChip(
            selected = active,
            onClick = {
              jarvisMode = false
              thinkingMode = false
              model = opt.modelId
              customLiveModel = opt.modelId
              Store.setLxRSelection(ctx, opt.modelId)
            },
            label = { Text(shortName, fontSize = 11.sp) },
            colors = lxrNeonChipColors(selectedColor = LXR_GLOW_BLUE),
          )
        }
        FilterChip(
          selected = thinkingMode && !jarvisMode,
          onClick = {
            val next = !(thinkingMode && !jarvisMode)
            jarvisMode = false
            thinkingMode = next
            val cfg = Store.setLxRSelection(ctx, if (next) "gemini-3.8-flash" else model)
            customCodeModel = cfg.heavyTaskModelId
            extraModel = cfg.heavyTaskModelId
          },
          modifier = Modifier.testTag("key_38_thinking_chip"),
          label = { Text("3.8 Thinking", fontSize = 11.sp) },
          colors = lxrNeonChipColors(selectedColor = Color(0xFF059669)),
        )
        FilterChip(
          selected = jarvisMode,
          onClick = {
            val cfg = Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
            jarvisMode = true
            thinkingMode = true
            model = cfg.liveVoiceModelId
            customLiveModel = cfg.liveVoiceModelId
            customCodeModel = cfg.heavyTaskModelId
            extraModel = cfg.heavyTaskModelId
          },
          modifier = Modifier.testTag("key_jarvis_mode_chip"),
          label = { Text("JARVIS Mode", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
          colors = lxrNeonChipColors(selectedColor = Color(0xFFD97706)),
        )
      }
      OutlinedTextField(
        value = customLiveModel,
        onValueChange = {
          customLiveModel = it
          model = it
        },
        modifier = Modifier.fillMaxWidth().testTag("custom_live_model_input"),
        label = { Text("Live model name (custom)") },
        singleLine = true,
        colors = fieldColors,
      )
      OutlinedTextField(
        value = customCodeModel,
        onValueChange = { customCodeModel = it },
        modifier = Modifier.fillMaxWidth().testTag("custom_code_model_input"),
        label = { Text("Code model (writes the apps AI Assistant builds)") },
        singleLine = true,
        colors = fieldColors,
      )
    }

    // Extra Critical-Task Reasoning AI Model selector card
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("extra_critical_model_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_FROST_PURPLE_TEXT)
          .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        "এক্সট্রা ক্রিটিক্যাল টাস্ক AI মডেল (Deep Reasoning)",
        color = LXR_FROST_NAVY,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 13.5.sp,
      )
      Text(
        "জটিল কোডিং, পরিকল্পনা ও গভীর বিশ্লেষণের জন্য লাইভ ভয়েস মডেলের পাশাপাশি অতিরিক্ত শক্তিশালী মডেল",
        color = LXR_FROST_SUBTEXT,
        fontSize = 11.sp,
      )
      Store.EXTRA_CRITICAL_MODEL_OPTIONS.forEach { opt ->
        val selected = extraModel.equals(opt.modelId, ignoreCase = true)
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .lxrPressBounce()
              .testTag("extra_model_option_${opt.id}")
              .clip(RoundedCornerShape(12.dp))
              .background(
                if (selected) Color(0xFF7C3AED).copy(alpha = if (isDark) 0.28f else 0.14f)
                else if (isDark) Color(0xFF132244)
                else Color.White.copy(alpha = 0.85f)
              )
              .border(
                1.2.dp,
                if (selected) Color(0xFFA855F7) else LXR_FROST_BLUE,
                RoundedCornerShape(12.dp),
              )
              .clickable {
                extraModel = opt.modelId
                Store.setExtraCriticalModel(ctx, opt.modelId)
              }
              .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(opt.title, color = if (selected) lxrAccentInk() else lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text("${opt.modelId} • ${opt.badge}", color = lxrAccentInk(), fontSize = 10.5.sp)
          }
          if (selected) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "Selected extra model", tint = lxrGreenInk(), modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 56.dp)
          .lxrPressBounce()
          .testTag("key_open_extra_logic_card")
          .lxrFrostedCard(cornerRadius = 16.dp, glowColor = LXR_FROST_PURPLE_TEXT)
          .clickable { onNavigate("extra_logic") }
          .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PremiumIconBadge(Icons.Filled.Hub, "Extra Logic", listOf(CYBER_PURPLE, CYBER_RED), sizeDp = 34)
      Spacer(Modifier.width(10.dp))
      Column {
        Text("Extra Logic (15 Agents)", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text("স্বয়ংক্রিয় ১৫ স্পেশালিস্ট এজেন্ট প্যানেল খুলুন", color = lxrAccentInk(), fontSize = 11.sp)
      }
    }

    // Google Free Voice Studio (Gemini 3.1 Flash TTS Preview • bn-BD)
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        PremiumIconBadge(Icons.Filled.RecordVoiceOver, "Google Free TTS", listOf(CYBER_CYAN, CYBER_BLUE), sizeDp = 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text(Store.TTS_MODEL_LABEL, color = lxrPrimaryInk(), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
          Text(
            "${Store.TTS_LOCALE_LABEL} (${Store.TTS_LOCALE_TAG}) • ফ্রি ভয়েস ইঞ্জিন",
            color = lxrAccentInk(),
            fontSize = 11.5.sp,
          )
        }
        LxrGlossySwitch(
          checked = ttsCloud,
          onCheckedChange = {
            ttsCloud = it
            Store.setTtsCloudEnabled(ctx, it)
            RiyaVoiceManager.refreshVoicePreferences(ctx)
          },
        )
      }

      Text("সক্রিয় ভয়েস: $ttsStatus", color = lxrPrimaryInk(), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)

      // Gender filter: All / Female / Male
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = genderFilter == null,
          onClick = { genderFilter = null },
          label = { Text("সব (১১টি)") },
          colors = lxrNeonChipColors(selectedColor = LXR_GLOW_BLUE),
        )
        FilterChip(
          selected = genderFilter == VoiceGender.FEMALE,
          onClick = { genderFilter = VoiceGender.FEMALE },
          label = { Text("মেয়ে ভয়েস") },
          colors = lxrNeonChipColors(selectedColor = Color(0xFFDB2777)),
        )
        FilterChip(
          selected = genderFilter == VoiceGender.MALE,
          onClick = { genderFilter = VoiceGender.MALE },
          label = { Text("ছেলের ভয়েস") },
          colors = lxrNeonChipColors(selectedColor = Color(0xFF0284C7)),
        )
      }

      val filteredVoices =
        remember(genderFilter) {
          if (genderFilter == null) Store.VOICE_OPTIONS
          else Store.VOICE_OPTIONS.filter { it.gender == genderFilter }
        }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        filteredVoices.forEach { option ->
          val selected = voice.equals(option.id, ignoreCase = true)
          val accent = if (option.gender == VoiceGender.FEMALE) Color(0xFFF472B6) else lxrAccentInk()
          Column(
            modifier =
              Modifier
                .lxrPressBounce()
                .testTag("voice_option_${option.id.lowercase()}")
                .clip(RoundedCornerShape(14.dp))
                .background(
                  if (selected) accent.copy(alpha = if (isDark) 0.24f else 0.14f)
                  else if (isDark) Color(0xFF132244)
                  else Color.White.copy(alpha = 0.88f)
                )
                .border(
                  1.3.dp,
                  if (selected) accent else LXR_FROST_BLUE,
                  RoundedCornerShape(14.dp),
                )
                .clickable {
                  voice = option.id
                  Store.setVoice(ctx, option.id)
                  RiyaVoiceManager.refreshVoicePreferences(ctx)
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(option.displayName, color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(
                option.gender.labelBn,
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(option.toneBn, color = lxrSubInk(), fontSize = 10.5.sp)
          }
        }
      }

      OutlinedTextField(
        value = ttsStyle,
        onValueChange = { ttsStyle = it },
        modifier = Modifier.fillMaxWidth().testTag("tts_style_input"),
        label = { Text("Style instructions") },
        colors = fieldColors,
      )

      // Optional ElevenLabs Cloud Voice Provider (alongside Gemini 3.1 Flash TTS)
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("elevenlabs_voice_card")
            .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(14.dp))
            .border(1.1.dp, Color(0xFFEC4899).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "Voice Provider (Gemini 3.1 Flash TTS / ElevenLabs)",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = ttsProvider != "elevenlabs" && !elevenEnabled,
            onClick = {
              ttsProvider = "gemini"
              elevenEnabled = false
              Store.setTtsProviderId(ctx, "gemini")
              Store.setElevenLabsEnabled(ctx, false)
              RiyaVoiceManager.refreshVoicePreferences(ctx)
            },
            modifier = Modifier.testTag("tts_provider_gemini_chip"),
            label = { Text("Gemini 3.1 TTS", fontSize = 11.5.sp) },
            colors = lxrNeonChipColors(selectedColor = LXR_GLOW_BLUE),
          )
          FilterChip(
            selected = ttsProvider == "elevenlabs" || elevenEnabled,
            onClick = {
              ttsProvider = "elevenlabs"
              elevenEnabled = true
              Store.setTtsProviderId(ctx, "elevenlabs")
              Store.setElevenLabsEnabled(ctx, true)
              RiyaVoiceManager.refreshVoicePreferences(ctx)
            },
            modifier = Modifier.testTag("tts_provider_elevenlabs_chip"),
            label = { Text("ElevenLabs", fontSize = 11.5.sp) },
            colors = lxrNeonChipColors(selectedColor = Color(0xFFDB2777)),
          )
        }
        if (ttsProvider == "elevenlabs" || elevenEnabled) {
          OutlinedTextField(
            value = elevenKey,
            onValueChange = { elevenKey = it },
            label = { Text("ElevenLabs API Key") },
            modifier = Modifier.fillMaxWidth().testTag("elevenlabs_api_key_input"),
            singleLine = true,
            colors = fieldColors,
            visualTransformation = PasswordVisualTransformation(),
          )
          OutlinedTextField(
            value = elevenVoiceId,
            onValueChange = { elevenVoiceId = it },
            label = { Text("Voice ID (e.g. EXAVITQu4vr4xnSDxMaL)") },
            modifier = Modifier.fillMaxWidth().testTag("elevenlabs_voice_id_input"),
            singleLine = true,
            colors = fieldColors,
          )
          OutlinedTextField(
            value = elevenModelId,
            onValueChange = { elevenModelId = it },
            label = { Text("Model ID (eleven_multilingual_v2)") },
            modifier = Modifier.fillMaxWidth().testTag("elevenlabs_model_id_input"),
            singleLine = true,
            colors = fieldColors,
          )
          Text("Stability: ${String.format(java.util.Locale.US, "%.2f", elevenStability)} | Similarity: ${String.format(java.util.Locale.US, "%.2f", elevenSimilarity)}", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
          Slider(
            value = elevenStability,
            onValueChange = { elevenStability = it; Store.setElevenLabsStability(ctx, it) },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = Color(0xFFDB2777), activeTrackColor = Color(0xFFDB2777), inactiveTrackColor = Color(0xFFCBD5E1)),
          )
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                applyVoiceSettings()
                RiyaVoiceManager.testElevenLabsConnection(ctx) { ok, msg ->
                  elevenStatusMsg = msg
                  Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.weight(1f).height(48.dp).testTag("elevenlabs_test_btn"),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDB2777), contentColor = Color.White),
            ) {
              Text("Save & Test ElevenLabs", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            OutlinedButton(
              onClick = {
                ttsProvider = "gemini"
                elevenEnabled = false
                Store.setTtsProviderId(ctx, "gemini")
                Store.setElevenLabsEnabled(ctx, false)
                elevenStatusMsg = "ElevenLabs বন্ধ করা হয়েছে (Gemini TTS সক্রিয়)"
              },
              modifier = Modifier.height(48.dp).testTag("elevenlabs_disable_btn"),
              colors = lxrNeonOutlinedButtonColors(),
            ) {
              Text("Disable", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
          if (elevenStatusMsg.isNotBlank()) {
            Text(elevenStatusMsg, color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }

      // Dedicated Voice Model Speaking Speed Control (Slow <-> Fast)
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("voice_speed_card")
            .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(14.dp))
            .border(1.1.dp, LXR_FROST_BLUE, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Tune, contentDescription = "কথার গতি", tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(18.dp))
            Text("কথার স্পিড / গতি (কমানো ও বাড়ানো)", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
        }
        Text(
          text = Store.voiceSpeedLabelBn(voiceSpeed),
          color = LXR_FROST_ACCENT_TEXT,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = { updateSpeed(voiceSpeed - 0.05f) },
            modifier = Modifier.size(48.dp).testTag("voice_speed_decrease_btn"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            colors = lxrNeonOutlinedButtonColors(LXR_FROST_NAVY),
          ) {
            Text("−", color = LXR_FROST_NAVY, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          }
          Slider(
            value = voiceSpeed,
            onValueChange = { updateSpeed(it) },
            valueRange = Store.MIN_VOICE_SPEED..Store.MAX_VOICE_SPEED,
            steps = 11,
            modifier = Modifier.weight(1f).testTag("voice_speed_slider"),
            colors =
              SliderDefaults.colors(
                thumbColor = LXR_GLOW_BLUE,
                activeTrackColor = LXR_GLOW_BLUE,
                inactiveTrackColor = Color(0xFFBBD7FA),
              ),
          )
          OutlinedButton(
            onClick = { updateSpeed(voiceSpeed + 0.05f) },
            modifier = Modifier.size(48.dp).testTag("voice_speed_increase_btn"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            colors = lxrNeonOutlinedButtonColors(LXR_FROST_NAVY),
          ) {
            Text("+", color = LXR_FROST_NAVY, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            0.80f to "ধীর (0.80x)",
            0.88f to "শান্ত (0.88x)",
            1.00f to "স্বাভাবিক (1.00x)",
            1.15f to "দ্রুত (1.15x)",
          ).forEach { (presetSpeed, label) ->
            val active = kotlin.math.abs(voiceSpeed - presetSpeed) < 0.03f
            FilterChip(
              selected = active,
              onClick = { updateSpeed(presetSpeed) },
              modifier = Modifier.testTag("voice_speed_preset_${(presetSpeed * 100).toInt()}"),
              label = { Text(label, fontSize = 11.sp) },
              colors = lxrNeonChipColors(selectedColor = LXR_FROST_PURPLE_TEXT),
            )
          }
        }
      }

      // Dedicated Voice Pitch Control (0.65x .. 1.45x)
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("voice_pitch_card")
            .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(14.dp))
            .border(1.1.dp, LXR_FROST_BLUE, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "কণ্ঠের পিচ / টোন (Voice Pitch • 0.65x – 1.45x)",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        )
        Text(
          text = Store.voicePitchLabelBn(voicePitch),
          color = LXR_FROST_ACCENT_TEXT,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = { updatePitch(voicePitch - 0.05f) },
            modifier = Modifier.size(48.dp).testTag("voice_pitch_decrease_btn"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            colors = lxrNeonOutlinedButtonColors(LXR_FROST_NAVY),
          ) {
            Text("−", color = LXR_FROST_NAVY, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          }
          Slider(
            value = voicePitch,
            onValueChange = { updatePitch(it) },
            valueRange = Store.MIN_VOICE_PITCH..Store.MAX_VOICE_PITCH,
            steps = 15,
            modifier = Modifier.weight(1f).testTag("voice_pitch_slider"),
            colors =
              SliderDefaults.colors(
                thumbColor = LXR_GLOW_BLUE,
                activeTrackColor = LXR_GLOW_BLUE,
                inactiveTrackColor = Color(0xFFBBD7FA),
              ),
          )
          OutlinedButton(
            onClick = { updatePitch(voicePitch + 0.05f) },
            modifier = Modifier.size(48.dp).testTag("voice_pitch_increase_btn"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            colors = lxrNeonOutlinedButtonColors(LXR_FROST_NAVY),
          ) {
            Text("+", color = LXR_FROST_NAVY, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      OutlinedButton(
        onClick = {
          applyVoiceSettings()
          val opt = Store.voiceOption(ctx)
          RiyaVoiceManager.speakUrgent(
            ctx,
            "হ্যালো বস, আমি এল এক্স আর। এখন ${opt.displayName} ভয়েসে আপনার নির্ধারিত গতিতে কথা বলছি।",
          )
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("test_voice_button"),
        colors = lxrNeonOutlinedButtonColors(),
      ) {
        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("🔊 টেস্ট ভয়েস শুনুন ($voice)", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold)
      }

      // Voice Equalizer & Reference MP3 Pitch/Amplitude Dual-Wave Graph (R.raw.best_voice_over_lxr)
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("voice_equalizer_card")
            .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(16.dp))
            .border(1.2.dp, LXR_FROST_BLUE, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Filled.GraphicEq, contentDescription = "Voice Equalizer", tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(18.dp))
          Text(
            "ভয়েস ইকুয়ালাইজার ও পিচ গ্রাফ (Best Voice LxR)",
            color = LXR_FROST_NAVY,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
        }
        Text(
          refVoiceAnalysis.summaryBn(),
          color = LXR_FROST_SUBTEXT,
          fontSize = 11.sp,
        )
        Canvas(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(84.dp)
              .testTag("voice_reference_pitch_graph")
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF060B1A))
              .border(1.dp, Color(0xFF1F2A4A), RoundedCornerShape(10.dp)),
        ) {
          val w = size.width
          val h = size.height
          val amps = refVoiceAnalysis.amplitudeBins
          val pitches = refVoiceAnalysis.pitchContourNorm
          val n = minOf(amps.size, pitches.size).coerceAtLeast(1)
          val stepX = w / n.toFloat()
          for (i in 0 until n) {
            val barH = (amps[i].coerceIn(0.05f, 1f)) * (h * 0.72f)
            val x = i * stepX + stepX * 0.18f
            drawRoundRect(
              color = CYBER_CYAN.copy(alpha = 0.55f),
              topLeft = Offset(x, h - barH - 4.dp.toPx()),
              size = Size((stepX * 0.64f).coerceAtLeast(2f), barH),
              cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            )
          }
          if (pitches.size >= 2) {
            val pPath = Path()
            pitches.forEachIndexed { idx, norm ->
              val px = (idx + 0.5f) * stepX
              val py = h - (norm.coerceIn(0.08f, 0.98f) * (h * 0.80f)) - 4.dp.toPx()
              if (idx == 0) pPath.moveTo(px, py) else pPath.lineTo(px, py)
            }
            drawPath(
              path = pPath,
              color = CYBER_PURPLE,
              style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
            )
          }
          // Active EQ-shaped spectral response curve over Low / Mid / High bands
          val eqOffsets = listOf(eqLowDb, eqMidDb, eqHighDb)
          val eqCurvePath = Path()
          for (i in 0 until n) {
            val frac = i.toFloat() / (n - 1).coerceAtLeast(1).toFloat()
            val bandGainDb =
              when {
                frac < 0.35f -> eqOffsets[0]
                frac < 0.72f -> eqOffsets[1]
                else -> eqOffsets[2]
              }
            val eqNorm = (0.5f + bandGainDb / 14f).coerceIn(0.12f, 0.92f)
            val ex = (i + 0.5f) * stepX
            val ey = h - (eqNorm * (h * 0.80f)) - 4.dp.toPx()
            if (i == 0) eqCurvePath.moveTo(ex, ey) else eqCurvePath.lineTo(ex, ey)
          }
          drawPath(
            path = eqCurvePath,
            color = Color(0xFFFFD166).copy(alpha = 0.80f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
          )
        }
        // Step 26: 3-Band Frequency Spectrum Bar (Low / Mid / High) + Voice Energy & Speech Rhythm
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .testTag("voice_spectrum_metrics_row")
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(Color(0xFF141E3A)),
        ) {
          Box(
            Modifier
              .weight(refVoiceAnalysis.lowBandEnergy.coerceAtLeast(0.05f))
              .fillMaxHeight()
              .background(CYBER_BLUE),
          )
          Box(
            Modifier
              .weight(refVoiceAnalysis.midBandEnergy.coerceAtLeast(0.05f))
              .fillMaxHeight()
              .background(CYBER_CYAN),
          )
          Box(
            Modifier
              .weight(refVoiceAnalysis.highBandEnergy.coerceAtLeast(0.05f))
              .fillMaxHeight()
              .background(CYBER_PURPLE),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth().testTag("voice_energy_rhythm_row"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(
            modifier =
              Modifier
                .weight(1f)
                .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
                .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text("Voice Energy", color = LXR_FROST_SUBTEXT, fontSize = 10.sp)
            Text(
              "${refVoiceAnalysis.voiceEnergyPercent}%",
              color = LXR_FROST_ACCENT_TEXT,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            )
          }
          Column(
            modifier =
              Modifier
                .weight(1.4f)
                .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
                .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text("Speech Rhythm (${refVoiceAnalysis.speechRhythmScore}%)", color = LXR_FROST_SUBTEXT, fontSize = 10.sp)
            Text(
              refVoiceAnalysis.speechRhythmLabelBn,
              color = LXR_FROST_NAVY,
              fontWeight = FontWeight.SemiBold,
              fontSize = 11.sp,
              maxLines = 1,
            )
          }
        }
        Text(
          "ক্যালিব্রেশন: ৩ লাইভ মডেল + ৭ ভয়েস Active DSP • Pitch Curve + Amplitude + Low/Mid/High Spectrum",
          color = LXR_FROST_SUBTEXT,
          fontSize = 10.sp,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            Triple("লক্সআর রেফারেন্স", Triple(1.0f, 2.5f, 1.5f), "eq_preset_lxr"),
            Triple("মিষ্টি নরম", Triple(2.0f, 1.5f, -0.5f), "eq_preset_sweet"),
            Triple("সুষম ফ্ল্যাট", Triple(0f, 0f, 0f), "eq_preset_flat"),
          ).forEach { (title, gains, tag) ->
            val selected =
              kotlin.math.abs(eqLowDb - gains.first) < 0.25f &&
                kotlin.math.abs(eqMidDb - gains.second) < 0.25f &&
                kotlin.math.abs(eqHighDb - gains.third) < 0.25f
            FilterChip(
              selected = selected,
              onClick = {
                eqLowDb = gains.first
                eqMidDb = gains.second
                eqHighDb = gains.third
                Store.setEqBands(ctx, eqLowDb, eqMidDb, eqHighDb)
              },
              modifier = Modifier.testTag(tag),
              label = { Text(title, fontSize = 11.sp) },
              colors = lxrNeonChipColors(selectedColor = LXR_GLOW_BLUE),
            )
          }
        }
        val bands =
          listOf(
            Triple("Bass / Low (<350 Hz)", eqLowDb) { v: Float ->
              eqLowDb = v
              Store.setEqBands(ctx, eqLowDb, eqMidDb, eqHighDb)
            },
            Triple("Warmth / Mid (350–2.2k Hz)", eqMidDb) { v: Float ->
              eqMidDb = v
              Store.setEqBands(ctx, eqLowDb, eqMidDb, eqHighDb)
            },
            Triple("Clarity / High (>2.2k Hz)", eqHighDb) { v: Float ->
              eqHighDb = v
              Store.setEqBands(ctx, eqLowDb, eqMidDb, eqHighDb)
            },
          )
        bands.forEachIndexed { idx, (label, value, onUpdate) ->
          Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(label, color = LXR_FROST_NAVY, fontSize = 11.sp, fontWeight = FontWeight.Medium)
              Text("${if (value >= 0f) "+" else ""}${String.format("%.1f", value)} dB", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
              value = value,
              onValueChange = { onUpdate(((it * 2f).toInt() / 2f).coerceIn(-6f, 6f)) },
              valueRange = -6f..6f,
              modifier = Modifier.fillMaxWidth().testTag("eq_band_slider_$idx"),
              colors =
                SliderDefaults.colors(
                  thumbColor = LXR_GLOW_BLUE,
                  activeTrackColor = LXR_GLOW_BLUE,
                  inactiveTrackColor = Color(0xFFCBD5E1),
                ),
            )
          }
        }
      }
    }

    // Soft-Voice Mic + LxR Bluetooth + Low Network Speed controls
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_FROST_GREEN_TEXT)
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        PremiumIconBadge(Icons.Filled.GraphicEq, "Mic Boost", listOf(CYBER_GREEN, CYBER_CYAN), sizeDp = 34)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("LxR Bluetooth ও ফিসফিস মাইক বুস্ট", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
          Text("আস্তে কথা বললেও LxR ব্লুটুথ ও ফোনের মাইক স্পষ্ট শুনবে", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
        }
        LxrGlossySwitch(
          checked = whisperBoost,
          onCheckedChange = { whisperBoost = it },
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        PremiumIconBadge(Icons.Filled.Speed, "Low Net", listOf(CYBER_BLUE, CYBER_PURPLE), sizeDp = 34)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("অল্প নেট স্পিড ফাস্ট রেসপন্স মোড", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
          Text("কম ইন্টারনেট স্পিডেও দ্রুত উত্তর ও হালকা ডেটা ট্রান্সফার", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
        }
        LxrGlossySwitch(
          checked = lowNetFast,
          onCheckedChange = { lowNetFast = it },
        )
      }
    }

    // Voice Section: Reply Delay and Reply Limit (auto-saved; running waits keep old duration)
    ReplyDelayLimitPanel(
      selectedDelay = selectedReplyDelay,
      selectedLimit = selectedReplyLimit,
      dispatchedCount = dispatchedCount,
      onResetCount = {
        ReplyPolicyScheduler.resetCounter(ctx)
        Toast.makeText(ctx, "Reply counter reset ✓", Toast.LENGTH_SHORT).show()
      },
      onSelectDelay = { option ->
        selectedReplyDelay = option
        Store.setReplyDelaySeconds(ctx, option.seconds)
        voiceScope.launch { voicePrefs.updateReplyDelaySeconds(option.seconds) }
      },
      onSelectLimit = { option ->
        selectedReplyLimit = option
        Store.setReplyLimitMax(ctx, option.maxReplies)
        voiceScope.launch { voicePrefs.updateReplyLimitMax(option.maxReplies) }
      },
    )

    // Voice Match Tool (3-Step Speaker Identification & Non-Boss Voice Avoidance)
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("voice_match_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = if (vmProfile.isComplete && vmEnabled) LXR_FROST_PURPLE_TEXT else LXR_FROST_AMBER_TEXT)
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        PremiumIconBadge(
          Icons.Filled.VerifiedUser,
          "Voice Match",
          listOf(CYBER_PURPLE, CYBER_CYAN),
          sizeDp = 36,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("ভয়েস ম্যাচ (Voice Match)", color = LXR_FROST_NAVY, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
          Text(
            if (vmProfile.isComplete && vmEnabled)
              "সক্রিয় ✓ — স্বাভাবিক ও আস্তে বললেও বসের কণ্ঠ চিনবে, অন্যদের এভোয়েড করবে"
            else if (vmProfile.isComplete)
              "বন্ধ আছে — অ্যাপের সব কাজ ও কমান্ড স্বাভাবিকভাবে চলবে"
            else
              "৩ ধাপে কণ্ঠ দিন (${vmProfile.completedSteps}/3) — না দিলেও সব কাজ স্বাভাবিকভাবে চলবে",
            color = if (vmProfile.isComplete && vmEnabled) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
        LxrGlossySwitch(
          checked = vmEnabled,
          onCheckedChange = {
            vmEnabled = it
            Store.setVoiceMatchEnabled(ctx, it)
          },
          modifier = Modifier.testTag("voice_match_toggle"),
        )
      }

      LinearProgressIndicator(
        progress = { vmProfile.completedSteps / 3f },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)),
        color = if (vmProfile.isComplete) LXR_FROST_GREEN_TEXT else LXR_GLOW_BLUE,
        trackColor = Color(0xFFDCEEFF),
      )

      AnimatedVisibility(visible = recordingStep != 0 || testingMatch) {
        val animatedLvl by animateFloatAsState(targetValue = vmLevel, label = "vm_mic_level")
        Column(
          Modifier
            .fillMaxWidth()
            .background(Color(0xFFE0F2FE), RoundedCornerShape(12.dp))
            .border(1.dp, LXR_GLOW_BLUE.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            if (testingMatch) "🎙️ কণ্ঠ মিলিয়ে দেখা হচ্ছে..."
            else "🎙️ ধাপ $recordingStep শুনছি ও কথা যাচাই করছি — সঠিক বাক্যটি বলুন...",
            color = LXR_FROST_ACCENT_TEXT,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
          )
          LinearProgressIndicator(
            progress = { animatedLvl.coerceIn(0.05f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
            color = LXR_FROST_GREEN_TEXT,
            trackColor = Color.White,
          )
        }
      }

      if (vmFeedback.isNotBlank()) {
        Text(
          text = vmFeedback,
          color = if (vmFeedbackPositive) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        )
      }

      val stepTitles = listOf("১- প্রথম ভয়েস সনাক্ত", "২- দ্বিতীয় ভয়েস সনাক্ত", "৩- তৃতীয় ভয়েস সনাক্ত")
      Store.VOICE_MATCH_PHRASES.forEachIndexed { idx, phrase ->
        val stepNum = idx + 1
        val done = vmProfile.isStepDone(stepNum)
        val isRecordingThis = recordingStep == stepNum
        val hasAudioClip = remember(vmStamp, done) { done && VoiceMatchManager.hasStepAudio(ctx, stepNum) }
        val isPlayingThis = playingAudioStep == stepNum
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(
                if (isRecordingThis) Color(0xFFD8EBFF)
                else if (done) Color(0xFFD1FAE5).copy(alpha = 0.65f)
                else Color.White.copy(alpha = 0.88f),
                RoundedCornerShape(14.dp),
              )
              .border(
                1.dp,
                when {
                  isRecordingThis -> LXR_GLOW_BLUE
                  done -> LXR_FROST_GREEN_TEXT.copy(alpha = 0.55f)
                  else -> LXR_FROST_BLUE
                },
                RoundedCornerShape(14.dp),
              )
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (done) {
                  Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Step $stepNum Done",
                    tint = LXR_FROST_GREEN_TEXT,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Text(
                  stepTitles[idx],
                  color = if (done) LXR_FROST_GREEN_TEXT else LXR_FROST_SUBTEXT,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
              Text("“$phrase”", color = LXR_FROST_NAVY, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(8.dp))
            Button(
              onClick = {
                if (isRecordingThis) VoiceMatchManager.cancelActiveCapture()
                else startEnrollStep(stepNum)
              },
              enabled = (recordingStep == 0 || isRecordingThis) && !testingMatch,
              modifier = Modifier.heightIn(min = 48.dp).testTag("voice_match_step_${stepNum}_btn"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (isRecordingThis) CYBER_RED else if (done) LXR_GLOW_BLUE else LXR_FROST_PURPLE_TEXT,
                  contentColor = Color.White,
                ),
            ) {
              Icon(
                imageVector = if (isRecordingThis) Icons.Filled.Stop else Icons.Filled.Mic,
                contentDescription = if (isRecordingThis) "Stop recording" else "Record step $stepNum",
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = if (isRecordingThis) "থামান" else if (done) "আবার" else "বলুন",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          if (hasAudioClip) {
            val durSec = remember(vmStamp, done) { VoiceMatchManager.stepAudioDurationSec(ctx, stepNum) }
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("voice_match_audio_play_${stepNum}")
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (isPlayingThis) Color(0xFFD8EBFF) else Color.White)
                  .border(
                    1.dp,
                    if (isPlayingThis) LXR_GLOW_BLUE else LXR_FROST_GREEN_TEXT.copy(alpha = 0.45f),
                    RoundedCornerShape(10.dp),
                  )
                  .clickable(enabled = recordingStep == 0 && !testingMatch) {
                    if (isPlayingThis) {
                      playingAudioStep = 0
                      VoiceMatchManager.stopStepAudio()
                    } else {
                      playingAudioStep = stepNum
                      VoiceMatchManager.playStepAudio(ctx, stepNum) {
                        if (playingAudioStep == stepNum) playingAudioStep = 0
                      }
                    }
                  }
                  .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (isPlayingThis) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                contentDescription =
                  if (isPlayingThis) "ধাপ $stepNum অডিও থামান" else "ধাপ $stepNum অডিও শুনুন",
                tint = if (isPlayingThis) CYBER_RED else LXR_FROST_ACCENT_TEXT,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = if (isPlayingThis) "আপনার অডিও বাজছে..." else "ধাপ $stepNum — আপনার কণ্ঠ শুনুন",
                color = if (isPlayingThis) LXR_FROST_ACCENT_TEXT else LXR_FROST_NAVY,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "${"%.1f".format(durSec)} সে.",
                color = LXR_FROST_GREEN_TEXT,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }

      Text("সনাক্তকরণ সতর্কতা (Sensitivity / বন্ধ):", color = LXR_FROST_NAVY, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = !vmEnabled,
          onClick = {
            vmEnabled = false
            Store.setVoiceMatchEnabled(ctx, false)
            vmFeedback = "ভয়েস ম্যাচ বন্ধ করা হয়েছে — অ্যাপের সব কাজ ও কমান্ড ১০০% স্বাভাবিকভাবে চলবে।"
            vmFeedbackPositive = true
          },
          modifier = Modifier.testTag("voice_match_mode_off"),
          label = { Text("বন্ধ (কোনটাই না)", fontSize = 11.sp) },
          colors = lxrNeonChipColors(selectedColor = Color(0xFFD97706)),
        )
        VoiceMatchSensitivity.entries.forEach { preset ->
          FilterChip(
            selected = vmEnabled && vmSensitivity == preset,
            onClick = {
              vmSensitivity = preset
              vmEnabled = true
              Store.setVoiceMatchSensitivity(ctx, preset)
              Store.setVoiceMatchEnabled(ctx, true)
            },
            modifier = Modifier.testTag("voice_match_mode_${preset.name.lowercase()}"),
            label = { Text(preset.labelBn, fontSize = 11.sp) },
            colors = lxrNeonChipColors(selectedColor = LXR_FROST_PURPLE_TEXT),
          )
        }
      }

      Text(
        text =
          if (!vmEnabled)
            "ভয়েস ম্যাচ বন্ধ — অ্যাপের সব কাজ ও কমান্ড ১০০% স্বাভাবিকভাবে চলবে এবং ফোনের নিজস্ব স্পিকারের শব্দ কখনোই শুনবে না।"
          else vmSensitivity.descriptionBn,
        color = if (!vmEnabled) LXR_FROST_AMBER_TEXT else LXR_FROST_ACCENT_TEXT,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
      )

      if (vmProfile.isComplete) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = {
              if (testingMatch) VoiceMatchManager.cancelActiveCapture()
              else startTestMatch()
            },
            enabled = recordingStep == 0,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("voice_match_test_btn"),
            colors = lxrNeonOutlinedButtonColors(),
          ) {
            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              if (testingMatch) "শুনছি..." else "টেস্ট ভয়েস ম্যাচ",
              color = LXR_FROST_ACCENT_TEXT,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          OutlinedButton(
            onClick = {
              playingAudioStep = 0
              VoiceMatchManager.resetProfile(ctx)
              vmStamp++
              vmFeedback = "ভয়েস ম্যাচ রিসেট করা হয়েছে। আবার ৩ ধাপে সেট করুন।"
              vmFeedbackPositive = true
            },
            enabled = recordingStep == 0 && !testingMatch,
            modifier = Modifier.heightIn(min = 48.dp).testTag("voice_match_reset_btn"),
            colors = lxrNeonOutlinedButtonColors(CYBER_RED),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, tint = CYBER_RED, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("রিসেট", color = CYBER_RED, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    Button(
      onClick = {
        applyVoiceSettings()
        Toast.makeText(ctx, "হয়েছে, বস! LXR--AI ভয়েস, রিসার্চ ও ভয়েস ম্যাচ সেভ করা হয়েছে।", Toast.LENGTH_SHORT).show()
        back()
      },
      modifier = Modifier.fillMaxWidth().height(50.dp).lxrPressBounce().testTag("save_key_voice_button"),
      colors = ButtonDefaults.buttonColors(containerColor = CYBER_RED, contentColor = Color.White),
    ) {
      Text("Save Settings", fontWeight = FontWeight.Bold)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var refresh by remember { mutableIntStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf<com.example.data.MemoryCategory?>(null) }
  var breakdown by remember { mutableStateOf(com.example.data.LxrStructuredMemoryManager.getStorageBreakdown(ctx)) }
  var used by remember { mutableLongStateOf(0L) }
  var text by remember { mutableStateOf("") }
  var statusNote by remember { mutableStateOf("") }
  var showDeleteConfirm by remember { mutableStateOf(false) }
  var deleteMatchingOnly by remember { mutableStateOf(false) }

  LaunchedEffect(refresh, searchQuery, selectedCategory) {
    val (sz, bd, loaded) =
      withContext(Dispatchers.IO) {
        val u = Store.size(ctx)
        val b = com.example.data.LxrStructuredMemoryManager.getStorageBreakdown(ctx)
        val t =
          if (selectedCategory != null) {
            com.example.data.LxrStructuredMemoryManager.queryStructuredMemory(
              ctx,
              searchQuery,
              categoryFilter = selectedCategory,
            ).formattedAnswerBn
          } else if (searchQuery.isBlank()) {
            Store.recent(ctx, 8000)
          } else {
            Store.searchMemory(ctx, searchQuery, maxDays = Store.RETENTION_DAYS)
          }
        Triple(u, b, t)
      }
    used = sz
    breakdown = bd
    text = loaded
  }

  if (showDeleteConfirm) {
    Dialog(
      onDismissRequest = { showDeleteConfirm = false },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth(0.92f)
            .widthIn(max = 520.dp)
            .testTag("memory_clear_confirm_dialog")
            .lxrNeonGlassDialogFrame(cornerRadius = 28.dp)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          if (deleteMatchingOnly) "'${searchQuery.trim()}' বিষয়ক স্মৃতি মুছবেন?"
          else "সব সংরক্ষিত স্মৃতি মুছে ফেলবেন?",
          color = lxrPrimaryInk(),
          fontSize = 17.sp,
          fontWeight = FontWeight.ExtraBold,
        )
        Text(
          if (deleteMatchingOnly) {
            "সতর্কতা: '${searchQuery.trim()}'-এর সাথে মিলে যাওয়া গত ১৮০ দিনের স্মৃতি স্থায়ীভাবে মুছে যাবে। আপনি কি নিশ্চিত?"
          } else {
            "সতর্কতা: একবার মুছে ফেললে গত ১৮০ দিনের (৬ মাসের) সব সংরক্ষিত কথোপকথন ও স্মৃতি আর ফিরিয়ে আনা যাবে না। আপনি কি নিশ্চিত?"
          },
          color = lxrSubInk(),
          fontSize = 13.5.sp,
          lineHeight = 19.sp,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          LxrGlossyOutlinedButton(
            text = "না, থাকুক",
            onClick = { showDeleteConfirm = false },
            modifier = Modifier.weight(1f).testTag("memory_cancel_delete_button"),
            accentColor = lxrAccentInk(),
          )
          LxrGlossyPillButton(
            text = "হ্যাঁ, মুছে ফেলুন",
            onClick = {
              showDeleteConfirm = false
              val targetQ = searchQuery.trim()
              val matchOnly = deleteMatchingOnly && targetQ.isNotBlank()
              scope.launch(Dispatchers.IO) {
                if (matchOnly) {
                  Store.deleteMemoryEntries(ctx, targetQ)
                } else {
                  Store.clear(ctx)
                }
                withContext(Dispatchers.Main) {
                  refresh++
                  Toast.makeText(
                    ctx,
                    if (matchOnly) "'$targetQ' বিষয়ক স্মৃতি মুছে ফেলা হয়েছে ✓" else "সব স্মৃতি মুছে ফেলা হয়েছে ✓",
                    Toast.LENGTH_SHORT,
                  ).show()
                }
              }
            },
            modifier = Modifier.weight(1f).testTag("memory_confirm_delete_button"),
            colors = listOf(Color(0xFFEF4444), CYBER_RED),
          )
        }
      }
    }
  }

  Column(
    Modifier
      .fillMaxSize()
      .lxrPageBackground()
      .statusBarsPadding()
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SubPageTopBar(
      title = "Memory (১৮০ দিন / ৬ মাস)",
      icon = Icons.Filled.Memory,
      iconColors = listOf(CYBER_BLUE, CYBER_CYAN),
      onBack = back,
      onNavigate = onNavigate,
    )
    Text(
      "৬ ক্যাটাগরি • %.2f MB / 64 MB ব্যবহৃত (মোট ${breakdown.totalEntries} রেকর্ড) • Text:${breakdown.textBytes / 1024}KB | Meta:${breakdown.metaBytes / 1024}KB | Idx:${breakdown.indexBytes / 1024}KB".format(used / 1048576.0),
      color = lxrPrimaryInk(),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
    )
    LinearProgressIndicator(
      progress = { (breakdown.totalBytes.toFloat() / Store.CAP).coerceIn(0f, 1f) },
      modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(6.dp)),
      color = CYBER_RED,
      trackColor = Color.White.copy(alpha = 0.85f),
    )
    if (!breakdown.storageWarningBn.isNullOrBlank()) {
      Text(breakdown.storageWarningBn.orEmpty(), color = LXR_FROST_AMBER_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
    Text(breakdown.capacityDisclaimerBn, color = LXR_FROST_SUBTEXT, fontSize = 10.sp, lineHeight = 13.sp)

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("memory_category_chips"),
    ) {
      FilterChip(
        selected = selectedCategory == null,
        onClick = { selectedCategory = null },
        label = { Text("সব (${breakdown.totalEntries})", fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
        colors = lxrNeonChipColors(selectedColor = LXR_GLOW_BLUE),
      )
      com.example.data.MemoryCategory.entries.forEach { cat ->
        FilterChip(
          selected = selectedCategory == cat,
          onClick = { selectedCategory = cat },
          modifier = Modifier.testTag("mem_cat_${cat.name}"),
          label = { Text(cat.labelBn, fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
          colors = lxrNeonChipColors(selectedColor = LXR_GLOW_BLUE),
        )
      }
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      modifier = Modifier.fillMaxWidth().testTag("memory_search_input"),
      singleLine = true,
      placeholder = { Text("সূত্র, YYYY-MM-DD, গতকাল, গত মাসের ১৫ তারিখ বা সপ্তাহ দিয়ে খুঁজুন…", color = LXR_FROST_SUBTEXT, fontSize = 12.sp) },
      colors = lxrNeonTextFieldColors(),
    )

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = {
          scope.launch(Dispatchers.IO) {
            val (dups, kept) = com.example.data.LxrStructuredMemoryManager.deduplicateAndArchive(ctx)
            withContext(Dispatchers.Main) {
              statusNote = "কম্প্যাক্ট সম্পন্ন: $dups টি ডুপ্লিকেট সরানো হয়েছে, $kept রেকর্ড সুরক্ষিত ✓"
              refresh++
            }
          }
        },
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("memory_compact_btn"),
        colors = lxrNeonOutlinedButtonColors(),
      ) {
        Text("Compact", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = {
          scope.launch(Dispatchers.IO) {
            val json = com.example.data.LxrStructuredMemoryManager.exportMemoryBackupJson(ctx)
            val file = java.io.File(ctx.filesDir, "lxr_memory_backup.json").apply { writeText(json, Charsets.UTF_8) }
            withContext(Dispatchers.Main) {
              statusNote = "JSON ব্যাকআপ সেভ: ${file.name} (${json.length} chars) ✓"
            }
          }
        },
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("memory_export_json_btn"),
        colors = lxrNeonOutlinedButtonColors(LXR_FROST_GREEN_TEXT),
      ) {
        Text("JSON ব্যাকআপ", color = LXR_FROST_GREEN_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = {
          scope.launch {
            val snap = com.example.data.LxrCloudAuthManager.currentAuthSnapshot(ctx)
            if (!snap.signedIn) {
              statusNote = "ক্লাউড সিঙ্কের জন্য YouTube Channel ট্যাব বা প্রোফাইল থেকে Google Connect করুন।"
            } else {
              val json = withContext(Dispatchers.IO) { com.example.data.LxrStructuredMemoryManager.exportMemoryBackupJson(ctx) }
              val dateStr = com.example.data.LxrStructuredMemoryManager.formatDhakaDate(System.currentTimeMillis())
              val res = com.example.data.LxrCloudSyncRepository(ctx).backupMemoryRecord(
                docId = "backup_${dateStr.replace("-", "")}",
                category = "LONG_TERM_USER",
                title = "LXR Memory Snapshot $dateStr",
                content = json.take(11800),
                dhakaDate = dateStr,
                monthKey = dateStr.take(7),
                confidence = "VERIFIED",
                versionName = com.example.BuildConfig.VERSION_NAME,
              )
              statusNote = res.fold(
                onSuccess = { "Firestore ক্লাউডে ব্যাকআপ সেভ হয়েছে ✓ ($it)" },
                onFailure = { "ক্লাউড ব্যাকআপ ব্যর্থ: ${it.message}" },
              )
            }
          }
        },
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("memory_cloud_sync_btn"),
        colors = lxrNeonOutlinedButtonColors(LXR_FROST_AMBER_TEXT),
      ) {
        Text("Cloud Sync", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
    }
    if (statusNote.isNotBlank()) {
      Text(statusNote, color = LXR_FROST_GREEN_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }

    Text(
      if (searchQuery.isBlank()) "সাম্প্রতিক স্মৃতিসমূহ:" else "সূত্র অনুযায়ী পাওয়া স্মৃতি:",
      color = lxrPrimaryInk(),
      fontWeight = FontWeight.Bold,
    )
    Text(
      text.ifBlank { "এখনো কোনো মেমোরি সেভ হয়নি" },
      Modifier
        .weight(1f)
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 16.dp, glowColor = LXR_GLOW_SKY)
        .padding(12.dp)
        .verticalScroll(rememberScrollState()),
      color = lxrPrimaryInk(),
      fontSize = 13.sp,
    )
    if (searchQuery.isNotBlank()) {
      OutlinedButton(
        onClick = {
          deleteMatchingOnly = true
          showDeleteConfirm = true
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("memory_delete_filtered_button"),
        colors = lxrNeonOutlinedButtonColors(LXR_FROST_AMBER_TEXT),
      ) {
        Text("'${searchQuery.trim()}' বিষয়ক স্মৃতি মুছুন", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold)
      }
    }
    OutlinedButton(
      onClick = {
        deleteMatchingOnly = false
        showDeleteConfirm = true
      },
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("memory_clear_button"),
      colors = lxrNeonOutlinedButtonColors(LXR_FROST_RED_TEXT),
    ) {
      Text("সব স্মৃতি মুছে ফেলুন", color = LXR_FROST_RED_TEXT, fontWeight = FontWeight.Bold)
    }
  }
}

private fun openIntent(c: Context, i: Intent) {
  try {
    c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  } catch (_: Exception) {
    Toast.makeText(c, "খোলা যায়নি", Toast.LENGTH_SHORT).show()
  }
}

private fun setTorch(c: Context, on: Boolean): String {
  return try {
    val cam = c.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return "ক্যামেরা সার্ভিস নেই"
    val ids =
      cam.cameraIdList
        .filter { cid ->
          try {
            cam.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
          } catch (_: Exception) {
            false
          }
        }
        .sortedByDescending { cid ->
          try {
            cam.getCameraCharacteristics(cid).get(CameraCharacteristics.LENS_FACING) ==
              CameraCharacteristics.LENS_FACING_BACK
          } catch (_: Exception) {
            false
          }
        }
    if (ids.isEmpty()) return "এই ফোনে ফ্ল্যাশ নেই"
    for (id in ids) {
      try {
        cam.setTorchMode(id, on)
        return if (on) "ফ্ল্যাশলাইট চালু" else "ফ্ল্যাশলাইট বন্ধ"
      } catch (_: Exception) {}
    }
    "ফ্ল্যাশ নিয়ন্ত্রণ করা গেল না"
  } catch (_: Exception) {
    "ফ্ল্যাশ নিয়ন্ত্রণ করা গেল না"
  }
}

private fun setRinger(c: Context, mode: String): String {
  val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return "অডিও সার্ভিস অনুপলব্ধ"
  return try {
    am.ringerMode =
      when (mode) {
        "silent" -> AudioManager.RINGER_MODE_SILENT
        "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
        else -> AudioManager.RINGER_MODE_NORMAL
      }
    "সাউন্ড মোড বদলানো হয়েছে"
  } catch (_: SecurityException) {
    openIntent(c, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    "সাইলেন্ট করতে Do Not Disturb অনুমতি দিন"
  }
}

private fun wifiState(c: Context): Boolean =
  try {
    @Suppress("DEPRECATION")
    (c.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.isWifiEnabled == true
  } catch (_: Exception) {
    false
  }

private fun btState(c: Context): Boolean =
  try {
    (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
  } catch (_: Exception) {
    false
  }

private fun ringerLabel(c: Context): String {
  val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return "NORMAL"
  return when (am.ringerMode) {
    AudioManager.RINGER_MODE_SILENT -> "SILENT"
    AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
    else -> "NORMAL"
  }
}

private fun batteryPct(c: Context): Int {
  val bat = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
  val lvl = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
  val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
  return if (lvl >= 0 && scale > 0) lvl * 100 / scale else -1
}

@Composable
private fun TileIcon(kind: String, color: Color) {
  Canvas(Modifier.size(26.dp)) {
    val w = size.width
    val h = size.height
    val st = Stroke(width = w * 0.12f, cap = StrokeCap.Round)
    when (kind) {
      "wifi" -> {
        for (k in 1..3) {
          val r = w * (0.2f * k)
          drawArc(
            color = color,
            startAngle = 225f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w / 2f - r, h * 0.9f - r),
            size = Size(r * 2f, r * 2f),
            style = st,
          )
        }
        drawCircle(color = color, radius = w * 0.08f, center = Offset(w / 2f, h * 0.9f))
      }
      "bt" -> {
        val p =
          Path().apply {
            moveTo(w * 0.3f, h * 0.3f)
            lineTo(w * 0.7f, h * 0.7f)
            lineTo(w * 0.5f, h * 0.95f)
            lineTo(w * 0.5f, h * 0.05f)
            lineTo(w * 0.7f, h * 0.3f)
            lineTo(w * 0.3f, h * 0.7f)
          }
        drawPath(p, color = color, style = st)
      }
      "torch" -> {
        val p =
          Path().apply {
            moveTo(w * 0.3f, h * 0.08f)
            lineTo(w * 0.7f, h * 0.08f)
            lineTo(w * 0.6f, h * 0.45f)
            lineTo(w * 0.6f, h * 0.92f)
            lineTo(w * 0.4f, h * 0.92f)
            lineTo(w * 0.4f, h * 0.45f)
            close()
          }
        drawPath(p, color = color, style = st)
      }
      "sound" -> {
        val p =
          Path().apply {
            moveTo(w * 0.08f, h * 0.36f)
            lineTo(w * 0.3f, h * 0.36f)
            lineTo(w * 0.55f, h * 0.12f)
            lineTo(w * 0.55f, h * 0.88f)
            lineTo(w * 0.3f, h * 0.64f)
            lineTo(w * 0.08f, h * 0.64f)
            close()
          }
        drawPath(p, color = color, style = st)
        drawArc(
          color = color,
          startAngle = -50f,
          sweepAngle = 100f,
          useCenter = false,
          topLeft = Offset(w * 0.55f, h * 0.28f),
          size = Size(w * 0.4f, h * 0.44f),
          style = st,
        )
      }
      "gps" -> {
        val pin =
          Path().apply {
            moveTo(w * 0.5f, h * 0.94f)
            cubicTo(w * 0.14f, h * 0.56f, w * 0.18f, h * 0.14f, w * 0.5f, h * 0.12f)
            cubicTo(w * 0.82f, h * 0.14f, w * 0.86f, h * 0.56f, w * 0.5f, h * 0.94f)
            close()
          }
        drawPath(pin, color = color, style = st)
        drawCircle(color = color, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.40f))
      }
      else -> {
        drawRoundRect(
          color = color,
          topLeft = Offset(w * 0.05f, h * 0.25f),
          size = Size(w * 0.8f, h * 0.5f),
          cornerRadius = CornerRadius(4f),
          style = st,
        )
        drawRect(
          color = color,
          topLeft = Offset(w * 0.88f, h * 0.4f),
          size = Size(w * 0.07f, h * 0.2f),
        )
      }
    }
  }
}

@Composable
private fun StateTile(
  modifier: Modifier,
  title: String,
  kind: String,
  on: Boolean,
  value: String,
  onClick: () -> Unit,
) {
  val isDark = LocalLxrDarkTheme.current
  val shape = RoundedCornerShape(20.dp)
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val tileScale by animateFloatAsState(
    targetValue = if (pressed) 0.96f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "tile_scale",
  )
  Column(
    modifier
      .scale(tileScale)
      .shadow(if (on) 12.dp else 4.dp, shape, spotColor = if (on) LXR_GLOW_BLUE.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.12f))
      .clip(shape)
      .background(
        when {
          on && isDark -> Brush.verticalGradient(listOf(Color(0xFF1A3668), Color(0xFF102247)))
          on -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD6EAFF)))
          else -> lxrCardBrush()
        }
      )
      .border(
        1.3.dp,
        if (on) Brush.linearGradient(listOf(LXR_GLOW_SKY, LXR_GLOW_BLUE))
        else if (isDark) Brush.linearGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.6f), Color(0xFF2563EB).copy(alpha = 0.55f)))
        else Brush.linearGradient(listOf(Color.White, LXR_FROST_BLUE)),
        shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(46.dp)
          .background(
            if (on) Brush.linearGradient(listOf(LXR_GLOW_SKY, LXR_GLOW_BLUE))
            else if (isDark) Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))
            else Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1))),
            CircleShape,
          )
          .border(1.2.dp, if (isDark) Color(0xFF38BDF8).copy(alpha = 0.55f) else Color.White, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        TileIcon(kind, if (on) Color.White else lxrSubInk())
      }
      Spacer(Modifier.weight(1f))
      Box(
        Modifier
          .background(
            if (on) Brush.horizontalGradient(listOf(LXR_GLOW_SKY, LXR_GLOW_BLUE))
            else if (isDark) Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))
            else Brush.horizontalGradient(listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1))),
            RoundedCornerShape(12.dp),
          )
          .padding(horizontal = 10.dp, vertical = 4.dp)
      ) {
        Text(
          value,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 1.sp,
          color = if (on) Color.White else lxrSubInk(),
        )
      }
    }
    Text(title, color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.3.sp)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  BackHandler(onBack = back)
  val isDark = LocalLxrDarkTheme.current
  val scope = rememberCoroutineScope()
  var tick by remember { mutableIntStateOf(0) }
  var torchOn by remember { mutableStateOf(false) }
  var note by remember { mutableStateOf("") }
  var floatingOrbOn by remember { mutableStateOf(Store.floatingOrbEnabled(ctx)) }
  var alwaysListening by remember { mutableStateOf(Store.always(ctx)) }
  var darkModeOn by remember { mutableStateOf(Store.darkModeEnabled(ctx)) }
  var systemModeOn by remember { mutableStateOf(Store.systemThemeEnabled(ctx)) }
  val liveSnap by LxrCompanionAgent.snapshot.collectAsState()
  val health by AccessibilityStatusMonitor.healthState.collectAsState()
  val audioDevice by RiyaState.connectedAudioDevice.collectAsState()
  val btMicActive by RiyaState.isBluetoothMicActive.collectAsState()
  val netLabel by RiyaState.networkSpeedLabel.collectAsState()

  DisposableEffect(ctx) {
    val cam = ctx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    val cb =
      object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
          torchOn = enabled
          LxrCompanionAgent.notifyTorchState(enabled)
        }
      }
    try {
      cam?.registerTorchCallback(cb, null)
    } catch (_: Exception) {}
    onDispose {
      try {
        cam?.unregisterTorchCallback(cb)
      } catch (_: Exception) {}
    }
  }

  LaunchedEffect(Unit) {
    while (true) {
      withContext(Dispatchers.IO) { LxrCompanionAgent.sampleNow(ctx) }
      delay(1500)
      tick++
    }
  }
  val wifiOn = liveSnap.wifiOn
  val btOn = liveSnap.bluetoothOn
  val gpsOn = liveSnap.locationEnabled
  val mode = liveSnap.soundModeLabel
  val pct = liveSnap.batteryPct
  val isCharging = liveSnap.isCharging

  Column(
    Modifier
      .fillMaxSize()
      .lxrPageBackground()
      .statusBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    SubPageTopBar(
      title = "Settings",
      icon = Icons.Filled.Tune,
      iconColors = listOf(CYBER_CYAN, CYBER_BLUE),
      onBack = back,
      onNavigate = onNavigate,
    )
    if (note.isNotEmpty()) Text(note, color = lxrAccentInk(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

    // Premium Glossy Display Mode Card: Dark Mode ON/OFF & System Mode ON/OFF
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("settings_theme_mode_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
          .lxrAnimatedGlowBorder(
            cornerRadiusDp = 18.dp,
            colors = listOf(CYBER_CYAN, LXR_GLOW_BLUE, CYBER_PURPLE),
            strokeWidthDp = 1.25.dp,
          )
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PremiumIconBadge(Icons.Filled.Tune, "Theme Mode", listOf(CYBER_BLUE, CYBER_PURPLE), sizeDp = 36)
        Column(Modifier.weight(1f)) {
          Text("Display Mode & Neon Theme", color = lxrPrimaryInk(), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
          Text(
            when {
              systemModeOn -> "System Mode সক্রিয় — ফোনের সিস্টেম থিম অনুযায়ী Dark/Light চলবে"
              darkModeOn -> "Dark Mode চালু (ON) — প্রিমিয়াম ডার্ক নিওন গ্লাস সক্রিয়"
              else -> "Light Ice-Blue Mode সক্রিয় (Dark OFF)"
            },
            color = lxrSubInk(),
            fontSize = 11.5.sp,
          )
        }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val darkBtnActive = darkModeOn && !systemModeOn
        LxrGlossyPillButton(
          text = if (darkBtnActive) "Dark mode: ON" else "Dark mode: OFF",
          onClick = {
            systemModeOn = false
            Store.setSystemThemeEnabled(ctx, false)
            val next = !darkModeOn
            darkModeOn = next
            Store.setDarkModeEnabled(ctx, next)
            note = if (next) "Dark mode চালু (ON) করা হয়েছে ✓" else "Dark mode বন্ধ (OFF) করা হয়েছে ✓"
          },
          modifier = Modifier.weight(1f).testTag("settings_dark_mode_btn"),
          colors =
            if (darkBtnActive) listOf(Color(0xFF0EA5E9), Color(0xFF1D4ED8))
            else listOf(Color(0xFF475569), Color(0xFF334155)),
        )
        LxrGlossyPillButton(
          text = if (systemModeOn) "System mode: ON" else "System mode: OFF",
          onClick = {
            val next = !systemModeOn
            systemModeOn = next
            Store.setSystemThemeEnabled(ctx, next)
            note = if (next) "System mode চালু (ON) করা হয়েছে ✓" else "System mode বন্ধ (OFF) করা হয়েছে ✓"
          },
          modifier = Modifier.weight(1f).testTag("settings_system_mode_btn"),
          colors =
            if (systemModeOn) listOf(Color(0xFF38BDF8), Color(0xFF7C3AED))
            else listOf(Color(0xFF475569), Color(0xFF334155)),
        )
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      StateTile(Modifier.weight(1f), "Wi-Fi", "wifi", wifiOn, if (wifiOn) "ON" else "OFF") {
        val acc = com.example.service.RiyaAccessibilityService.instance
        if (acc != null) {
          note = if (!wifiOn) "Wi-Fi চালু করা হচ্ছে..." else "Wi-Fi বন্ধ করা হচ্ছে..."
          scope.launch(Dispatchers.IO) {
            acc.toggleQuickSettingTile(
              enable = !wifiOn,
              labels = listOf("wi-fi", "wifi", "wlan", "internet", "ওয়াইফাই"),
              excludeLabels = listOf("calling", "hotspot", "tethering", "scanning"),
              hardwareStateKnown = wifiOn,
            )
            LxrCompanionAgent.sampleNow(ctx)
            withContext(Dispatchers.Main) { tick++ }
          }
        } else {
          openIntent(ctx, Intent(Settings.ACTION_WIFI_SETTINGS))
          note = "Wi-Fi সেটিংস খোলা হয়েছে"
        }
      }
      StateTile(Modifier.weight(1f), "Bluetooth", "bt", btOn, if (btOn) "ON" else "OFF") {
        val acc = com.example.service.RiyaAccessibilityService.instance
        if (acc != null) {
          note = if (!btOn) "Bluetooth চালু করা হচ্ছে..." else "Bluetooth বন্ধ করা হচ্ছে..."
          scope.launch(Dispatchers.IO) {
            acc.toggleQuickSettingTile(
              enable = !btOn,
              labels = listOf("bluetooth", "ব্লুটুথ"),
              excludeLabels = listOf("tethering", "scanning"),
              hardwareStateKnown = btOn,
            )
            LxrCompanionAgent.sampleNow(ctx)
            withContext(Dispatchers.Main) { tick++ }
          }
        } else {
          openIntent(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
          note = "Bluetooth সেটিংস খোলা হয়েছে"
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      StateTile(Modifier.weight(1f), "Flashlight", "torch", torchOn, if (torchOn) "ON" else "OFF") {
        val next = !torchOn
        torchOn = next
        LxrCompanionAgent.notifyTorchState(next)
        note = setTorch(ctx, next)
      }
      StateTile(Modifier.weight(1f), "Sound mode", "sound", mode == "NORMAL", mode) {
        val next = when (mode) { "NORMAL" -> "vibrate"; "VIBRATE" -> "silent"; else -> "normal" }
        note = setRinger(ctx, next)
        scope.launch(Dispatchers.IO) { LxrCompanionAgent.sampleNow(ctx) }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      StateTile(
        Modifier.weight(1f).testTag("settings_gps_tile"),
        "GPS / Location",
        "gps",
        gpsOn,
        if (gpsOn) "ON" else "OFF",
      ) {
        val acc = RiyaAccessibilityService.instance
        val nextEnable = !gpsOn
        val workMsg =
          if (nextEnable) "⚙️ LXR--AI এখন কাজ করছে: GPS / Location চালু করা হচ্ছে"
          else "⚙️ LXR--AI এখন কাজ করছে: GPS / Location বন্ধ করা হচ্ছে"
        note = if (nextEnable) "ফোনের GPS / Location চালু করা হচ্ছে..." else "ফোনের GPS / Location বন্ধ করা হচ্ছে..."
        RiyaState.activeWorkLabel.value = workMsg
        com.example.service.LxrFloatingOverlayManager.updateActiveWorkBanner(ctx, workMsg)
        scope.launch(Dispatchers.IO) {
          try {
            val msg = LxrDeviceAndHardwareEngine.controlDeviceSetting(ctx, acc, "location", enabled = nextEnable)
            var flipped = LxrDeviceAndHardwareEngine.isLocationEnabledNow(ctx) == nextEnable
            repeat(5) {
              LxrCompanionAgent.sampleNow(ctx)
              if (LxrDeviceAndHardwareEngine.isLocationEnabledNow(ctx) == nextEnable) {
                flipped = true
                return@repeat
              }
              kotlinx.coroutines.delay(240L)
            }
            if (flipped && acc != null) {
              runCatching {
                ctx.startActivity(
                  Intent(ctx, com.example.MainActivity::class.java)
                    .addFlags(
                      Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                )
              }
            }
            LxrCompanionAgent.sampleNow(ctx)
            withContext(Dispatchers.Main) {
              note = msg
              tick++
            }
          } finally {
            RiyaState.activeWorkLabel.value = null
            com.example.service.LxrFloatingOverlayManager.updateActiveWorkBanner(ctx, null)
          }
        }
      }
      StateTile(
        Modifier.weight(1f).testTag("settings_battery_tile"),
        "Battery",
        "battery",
        true,
        if (pct >= 0) "$pct%${if (isCharging) " ⚡" else ""}" else "N/A",
      ) {
        note = "ব্যাটারি: ${if (pct >= 0) "$pct%" else "N/A"} ${if (isCharging) "(চার্জিং চলছে ⚡)" else "(ব্যাটারি মোড)"}"
        openIntent(ctx, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
      }
    }

    // LxR Floating Live Avatar (100% Transparent PNG + Gemini Live Lip-Sync) ON/OFF + preview card
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("lxr_wake_orb_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = if (floatingOrbOn) Color(0xFFDB2777) else LXR_GLOW_SKY)
          .border(
            1.1.dp,
            if (floatingOrbOn) Color(0xFFDB2777).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.9f),
            RoundedCornerShape(18.dp),
          )
          .clickable {
            if (!floatingOrbOn) {
              note = "আগে ডানের সুইচ চালু করে ফ্লোটিং লাইভ অ্যাভাটার ON করুন।"
            } else if (com.example.service.LxrFloatingOverlayManager.isShowing) {
              com.example.service.LxrFloatingOverlayManager.hide(ctx)
              note = "LxR ফ্লোটিং অ্যাভাটার লুকানো হয়েছে — ব্যাকগ্রাউন্ডে গেলে বা 'LxR' বললেই দেখাবে"
            } else {
              val shown = com.example.service.LxrFloatingOverlayManager.show(ctx, openPermissionIfMissing = true)
              note =
                if (shown) "LxR স্বচ্ছ ফ্লোটিং লাইভ অ্যাভাটার প্রিভিউ চালু ✓"
                else "অন্য অ্যাপের ওপর দেখাতে 'Display over other apps' অনুমতি দিন"
            }
          }
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PremiumIconBadge(Icons.Filled.Layers, "LxR Floating Live Avatar", listOf(Color(0xFFFF4D9D), CYBER_CYAN), sizeDp = 40)
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text("LxR ফ্লোটিং লাইভ অ্যাভাটার (স্বচ্ছ PNG)", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
          if (floatingOrbOn) "অন্য অ্যাপে গেলে বা 'LxR' ডাকলে ভাসবে এবং রিয়েল-টাইম কথা বলবে"
          else "ফ্লোটিং অ্যাভাটার বন্ধ আছে (ব্যাকগ্রাউন্ড সচল থাকবে)",
          color = if (floatingOrbOn) Color(0xFFF472B6) else lxrSubInk(),
          fontSize = 11.5.sp,
        )
      }
      Spacer(Modifier.width(8.dp))
      LxrGlossySwitch(
        checked = floatingOrbOn,
        onCheckedChange = { enabled ->
          floatingOrbOn = enabled
          Store.setFloatingOrbEnabled(ctx, enabled)
          if (!enabled) {
            com.example.service.LxrFloatingOverlayManager.hide(ctx)
            note = "ফ্লোটিং লাইভ অ্যাভাটার বন্ধ (OFF) করা হয়েছে ✓"
          } else {
            val hasOverlayPerm = android.provider.Settings.canDrawOverlays(ctx)
            if (!hasOverlayPerm) {
              com.example.service.LxrFloatingOverlayManager.show(ctx, openPermissionIfMissing = true)
              note = "চালু করতে 'Display over other apps' অনুমতি দিন"
            } else {
              note = "ফ্লোটিং লাইভ অ্যাভাটার চালু (ON) করা হয়েছে ✓"
            }
          }
        },
        modifier = Modifier.testTag("floating_orb_toggle"),
      )
    }

    // Extra Themes Selector Card (Master Portrait / Aria Cyber Room / Mitali Cyber Studio / 04 — AI Girlfriend ❤️)
    val stateThemeId by com.example.data.RiyaState.homeThemeIndex.collectAsState()
    var activeThemeId by remember(stateThemeId) { mutableIntStateOf(stateThemeId) }
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("settings_extra_themes_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        PremiumIconBadge(Icons.Filled.Layers, "Extra Themes", listOf(CYBER_PURPLE, CYBER_CYAN), sizeDp = 38)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("হোম স্ক্রিন অ্যানিমেটেড থিম (Extra Themes)", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("সব বাটন ও ফাংশন অপরিবর্তিত রেখে থিম পরিবর্তন করুন", color = lxrSubInk(), fontSize = 11.sp)
        }
      }
      HomeTheme.entries.forEach { theme ->
        val selected = activeThemeId == theme.id
        val itemAccent = if (theme == HomeTheme.AI_GIRLFRIEND) Color(0xFFF472B6) else LXR_GLOW_BLUE
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .lxrPressBounce()
              .testTag("settings_theme_option_${theme.id}")
              .clip(RoundedCornerShape(12.dp))
              .background(
                if (selected) itemAccent.copy(alpha = if (isDark) 0.24f else 0.14f)
                else if (isDark) Color(0xFF132244)
                else Color.White.copy(alpha = 0.88f)
              )
              .border(
                1.2.dp,
                if (selected) itemAccent else LXR_FROST_BLUE,
                RoundedCornerShape(12.dp),
              )
              .clickable {
                val prevMode = Store.personalityMode(ctx)
                activeThemeId = theme.id
                Store.setHomeTheme(ctx, theme)
                val nextMode = Store.personalityMode(ctx)
                if (nextMode != prevMode) {
                  com.example.data.RiyaState.live?.reconnectPreservingMemory("থিম ও ব্যক্তিত্ব: ${theme.titleBn}")
                }
                note = "থিম পরিবর্তন হয়েছে: ${theme.titleBn} ✓"
              }
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(
              theme.titleBn,
              color = if (selected) itemAccent else lxrPrimaryInk(),
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            )
            Text(theme.subtitleBn, color = lxrSubInk(), fontSize = 11.sp)
          }
          if (selected) {
            Icon(
              Icons.Filled.CheckCircle,
              contentDescription = "Selected theme",
              tint = lxrGreenInk(),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    // Always Listening (App খুললেই) Switch Card — lives exclusively in SettingsPage
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("settings_always_listening_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = if (alwaysListening) LXR_FROST_GREEN_TEXT else LXR_GLOW_SKY)
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PremiumIconBadge(Icons.Filled.Hearing, "Always Listening", listOf(CYBER_RED, CYBER_AMBER), sizeDp = 40)
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text("Always Listening (Auto Start)", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
          if (alwaysListening) "সক্রিয় ✓ — অ্যাপ খুললেই সাথে সাথে মাইক শুনবে"
          else "বন্ধ — অ্যাপ খুললে শুধু মাইক ট্যাপে শুনবে",
          color = if (alwaysListening) lxrGreenInk() else lxrSubInk(),
          fontSize = 11.5.sp,
        )
      }
      Spacer(Modifier.width(8.dp))
      LxrGlossySwitch(
        checked = alwaysListening,
        onCheckedChange = { enabled ->
          alwaysListening = enabled
          Store.setAlways(ctx, enabled)
          note = if (enabled) "Always Listening চালু (ON) করা হয়েছে ✓" else "Always Listening বন্ধ (OFF) করা হয়েছে ✓"
        },
        modifier = Modifier.testTag("settings_always_listening_toggle"),
      )
    }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrPressBounce()
          .testTag("settings_extra_logic_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_FROST_PURPLE_TEXT)
          .clickable { onNavigate("extra_logic") }
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PremiumIconBadge(Icons.Filled.Hub, "Extra Logic", listOf(CYBER_PURPLE, CYBER_RED), sizeDp = 40)
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text("Extra Logic / ১৫ Specialist Agents", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
          "ORCHESTRATOR, PLANNING, QA_AGENT, Run প্যানেল ও চেকপয়েন্ট রিকভারি",
          color = lxrSubInk(),
          fontSize = 11.5.sp,
        )
      }
    }

    // Smartphone Screen Lock & App Lock Vault Card
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrPressBounce()
          .testTag("settings_lock_vault_card")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_FROST_PURPLE_TEXT)
          .clickable { onNavigate("lockvault") }
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PremiumIconBadge(Icons.Filled.Lock, "Lock Vault", listOf(CYBER_RED, CYBER_PURPLE), sizeDp = 40)
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text("ফোন ও অ্যাপ লক (PIN / Pattern ভল্ট)", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
          if (Store.hasAnyPhoneLockSaved(ctx) || Store.hasAnyAppLockSaved(ctx))
            "লক সংরক্ষিত ✓ — লক থাকা অবস্থায় কাজ করে পুনরায় লক করবে"
          else "৮ ডিজিট PIN বা প্যাটার্ন লক সেভ করতে ট্যাপ করুন",
          color = lxrAccentInk(),
          fontSize = 11.5.sp,
        )
      }
    }

    // Live LxR Bluetooth & Low-Network Status Card
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrPressBounce()
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = if (btMicActive) LXR_FROST_GREEN_TEXT else LXR_GLOW_BLUE)
          .clickable { onNavigate("key") }
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PremiumIconBadge(
        Icons.Filled.Bluetooth,
        "Audio & Network",
        if (btMicActive) listOf(CYBER_GREEN, CYBER_CYAN) else listOf(CYBER_BLUE, CYBER_CYAN),
        sizeDp = 40,
      )
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text("অডিও: $audioDevice", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text("নেটওয়ার্ক: $netLabel • ভয়েস ও বুস্ট পরিবর্তন করতে ট্যাপ করুন", color = lxrAccentInk(), fontSize = 11.5.sp)
      }
    }

    // Universal Screenshot Capture, Preview & Instant Target Sharing Card
    run {
      val screenshots by com.example.service.LxrScreenshotAndShareManager.history.collectAsState()
      val latestShot = screenshots.firstOrNull()
      LaunchedEffect(Unit) {
        com.example.service.LxrScreenshotAndShareManager.loadHistory(ctx)
      }
      var targetAppChoice by remember { mutableStateOf("WhatsApp") }
      var shotBusy by remember { mutableStateOf(false) }

      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("settings_screenshot_share_card")
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
            .lxrAnimatedGlowBorder(
              cornerRadiusDp = 18.dp,
              colors = listOf(CYBER_CYAN, CYBER_GREEN, CYBER_BLUE),
              strokeWidthDp = 1.25.dp,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          PremiumIconBadge(
            Icons.Filled.PhotoCamera,
            "Universal Screenshot",
            listOf(CYBER_CYAN, CYBER_GREEN),
            sizeDp = 38,
          )
          Column(Modifier.weight(1f)) {
            Text("Universal Screenshot & Instant Share", color = lxrPrimaryInk(), fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
            Text(
              "যেকোনো অ্যাপের স্ক্রিনশট সংরক্ষণ: ${screenshots.size}টি ফাইল",
              color = lxrSubInk(),
              fontSize = 11.5.sp,
            )
          }
        }
        if (latestShot != null) {
          val previewBmp = remember(latestShot.filePath) {
            runCatching {
              android.graphics.BitmapFactory.decodeFile(latestShot.filePath)?.asImageBitmap()
            }.getOrNull()
          }
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(lxrInnerCardBrush())
                .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (previewBmp != null) {
              Image(
                bitmap = previewBmp,
                contentDescription = "সর্বশেষ স্ক্রিনশট প্রিভিউ",
                modifier = Modifier.size(width = 56.dp, height = 74.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
              )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(latestShot.label, color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1)
              Text("${latestShot.width}x${latestShot.height} • ${latestShot.formattedTimeBn()}", color = lxrSubInk(), fontSize = 11.sp)
              Text(latestShot.fileName, color = lxrAccentInk(), fontSize = 10.sp, maxLines = 1)
            }
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("WhatsApp", "Messenger", "imo", "Gmail", "Facebook").forEach { appOpt ->
            val picked = targetAppChoice == appOpt
            FilterChip(
              selected = picked,
              onClick = { targetAppChoice = appOpt },
              label = { Text(appOpt, fontSize = 11.5.sp) },
              colors = lxrNeonChipColors(selectedColor = LXR_GLOW_BLUE),
            )
          }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              if (!shotBusy) {
                shotBusy = true
                scope.launch(Dispatchers.IO) {
                  val out = com.example.service.LxrScreenshotAndShareManager.captureCurrentScreen(
                    context = ctx,
                    acc = com.example.service.RiyaAccessibilityService.instance,
                  )
                  withContext(Dispatchers.Main) {
                    shotBusy = false
                    note = out.messageBn
                    Toast.makeText(ctx, out.messageBn, Toast.LENGTH_SHORT).show()
                  }
                }
              }
            },
            modifier = Modifier.weight(1f).height(48.dp).lxrPressBounce().testTag("settings_capture_screenshot_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
          ) {
            Text(if (shotBusy) "ক্যাপচার হচ্ছে..." else "Screenshot নিন", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          }
          OutlinedButton(
            onClick = {
              val res = com.example.service.LxrScreenshotAndShareManager.shareScreenshotToTarget(
                context = ctx,
                acc = com.example.service.RiyaAccessibilityService.instance,
                targetApp = targetAppChoice,
                confirmed = true,
              )
              note = res
              Toast.makeText(ctx, res.take(90), Toast.LENGTH_SHORT).show()
            },
            enabled = latestShot != null,
            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_share_screenshot_btn"),
            colors = lxrNeonOutlinedButtonColors(if (latestShot != null) LXR_FROST_GREEN_TEXT else LXR_FROST_SUBTEXT),
          ) {
            Text("Share ($targetAppChoice)", color = if (latestShot != null) LXR_FROST_GREEN_TEXT else LXR_FROST_SUBTEXT, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }
      }
    }

    // Live Accessibility Guard Card inside Settings so Boss always sees real status
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrPressBounce()
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = if (health.isAccessibilityTrulyActive) LXR_FROST_GREEN_TEXT else CYBER_RED)
          .border(
            1.1.dp,
            if (health.isAccessibilityTrulyActive) LXR_FROST_GREEN_TEXT.copy(alpha = 0.5f)
            else CYBER_RED.copy(alpha = 0.7f),
            RoundedCornerShape(18.dp),
          )
          .clickable { if (!Keep.ensureAccessibility(ctx)) Keep.openAccessibility(ctx) }
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PremiumIconBadge(
        Icons.Filled.AccessibilityNew,
        "Accessibility",
        if (health.isAccessibilityTrulyActive) listOf(CYBER_GREEN, CYBER_CYAN)
        else listOf(CYBER_RED, CYBER_AMBER),
        sizeDp = 40,
      )
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text(
          if (health.isAccessibilityTrulyActive) "Accessibility: সক্রিয় ✓"
          else "⚠ Accessibility: বন্ধ আছে!",
          color = lxrPrimaryInk(),
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
        )
        Text(
          if (health.isAccessibilityTrulyActive) "পূর্ণ স্ক্রিন রিডিং ও দ্রুত টাস্ক চালু"
          else "ট্যাপ করে এখনই LXR--AI Accessibility চালু করুন",
          color = if (health.isAccessibilityTrulyActive) lxrGreenInk() else lxrRedInk(),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

fun formatAboutVersionLabel(versionName: String): String = "Version\n$versionName"

@Composable
fun AboutPage(
  back: () -> Unit,
  versionName: String = BuildConfig.VERSION_NAME,
) {
  val ctx = LocalContext.current
  BackHandler(onBack = back)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("about_page_root")
        .background(Color(0xFF020236)),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState()),
    ) {
      BoxWithConstraints(
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(842f / 1867f),
      ) {
        Image(
          painter = painterResource(id = R.drawable.lxr_about_poster),
          contentDescription = "LXR--AI About Poster",
          contentScale = ContentScale.FillWidth,
          modifier = Modifier.fillMaxSize().testTag("about_poster_image"),
        )

        val badgeWidth = maxWidth * 0.159f
        val badgeHeight = maxHeight * 0.0375f
        val badgeOffsetX = kotlin.math.round(constraints.maxWidth * 0.810f).toInt()
        val badgeOffsetY = kotlin.math.round(constraints.maxHeight * 0.166f).toInt()
        val versionLabelFont = (maxWidth.value * 0.0225f).coerceIn(7f, 14f).sp
        val versionNumberFont = (maxWidth.value * 0.0315f).coerceIn(9f, 20f).sp

        Box(
          modifier =
            Modifier
              .offset { IntOffset(badgeOffsetX, badgeOffsetY) }
              .size(width = badgeWidth, height = badgeHeight)
              .testTag("about_version_badge")
              .clip(RoundedCornerShape(6.dp))
              .background(Color(0xFF020236)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text =
              buildAnnotatedString {
                withStyle(SpanStyle(color = Color.White, fontSize = versionLabelFont, fontWeight = FontWeight.Medium)) {
                  append("Version\n")
                }
                withStyle(SpanStyle(color = Color(0xFFF3EB12), fontSize = versionNumberFont, fontWeight = FontWeight.Bold)) {
                  append(versionName)
                }
              },
            textAlign = TextAlign.Center,
            lineHeight = (versionNumberFont.value * 1.12f).sp,
            maxLines = 2,
            softWrap = false,
          )
        }
      }

      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrPageBackground()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "About L.X.R AI OPERATOR",
          color = lxrPrimaryInk(),
          fontSize = 22.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.testTag("about_operator_heading"),
        )

        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
              .lxrAnimatedGlowBorder(
                cornerRadiusDp = 18.dp,
                colors = listOf(CYBER_CYAN, CYBER_BLUE, CYBER_PURPLE),
                strokeWidthDp = 1.3.dp,
              )
              .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          LxrBrandIdentityBanner(lightSurface = true)
          Spacer(Modifier.height(2.dp))
          Text("LXR--AI", color = lxrAccentInk(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
          Text(
            "Version $versionName (build ${BuildConfig.VERSION_CODE})",
            color = lxrPrimaryInk(),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            "Developed by মোঃ উজ্জল হোসেন (MD UJJAL HOSSAIN)",
            color = lxrSubInk(),
            fontSize = 13.sp,
          )
          Text(
            "সম্পূর্ণ আনলকড ব্যক্তিগত জেমিনি এআই অপারেটর — সকল ফিচার সরাসরি সক্রিয়",
            color = lxrGreenInk(),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.height(4.dp))
          OutlinedButton(
            onClick = {
              RiyaVoiceManager.initialize(ctx)
              RiyaVoiceManager.speakUrgent(
                ctx,
                "আমি এল এক্স আর, সংস্করণ ২.৭০.৬ — তোমার এ টু জেড ব্যক্তিগত এআই অপারেটর। আমার নির্মাতা মোঃ উজ্জল হোসেন। হোম স্ক্রিনে ১৭টি প্রিমিয়াম থ্রি-ডি গ্লাস আইকন, Maya 5.2.71 সেন্ট্রাল টাইমিং পলিসি, বাধ্যতামূলক স্ক্রিন রিডিং, Extra Logic সেকশনে ৭টি GitHub Agent Skills ও Harness Hub, নিজস্ব Internal Shell Runtime (বাহ্যিক Termux ছাড়াই সাধারণ শেল কমান্ড চলে), App Builder-এ ৯-ধাপের কোয়ালিটি গেট ও ২২-এজেন্ট রিয়েল সিস্টেম অডিট, ১১টি bn-BD Gemini 3.1 Flash TTS কণ্ঠ, গ্লোবাল নিওন গ্লাস থ্রি-ডি ও ডার্ক/সিস্টেম মোড ইন্টারফেস, ৪টি লাইভ থিম, ক্লিন ৬০এফপিএস এআই গার্লফ্রেন্ড ভিডিও অবতার, ১৩টি ব্যক্তিত্ব (৫টি ওয়াইফ সাব-পার্সোনালিটি, 'বন্ধু' বেস্ট ফ্রেন্ড মোড ও ডেভিল মোডসহ), জার্ভিস মোড, ২৯১ প্লাস অ্যাপ কন্ট্রোল ও সব কাজে আমি প্রস্তুত!",
              )
            },
            modifier = Modifier.height(48.dp).testTag("about_read_aloud_btn"),
            colors = lxrNeonOutlinedButtonColors(),
          ) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = lxrAccentInk())
            Spacer(Modifier.width(6.dp))
            Text("পরিচিতি পড়ে শোনাও", color = lxrAccentInk(), fontWeight = FontWeight.Bold)
          }
        }

        val crashFile = remember { java.io.File(ctx.filesDir, "last_crash.txt") }
        var crashReportText by remember {
          mutableStateOf(
            runCatching {
              if (crashFile.exists()) crashFile.readText().trim() else ""
            }.getOrDefault("")
          )
        }
        if (crashReportText.isNotBlank()) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .testTag("about_last_crash_card")
                .border(1.dp, Color(0xFFDC2626).copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .background(
                  if (LocalLxrDarkTheme.current) Color(0xFF2D1219) else Color(0xFFFEF2F2),
                  RoundedCornerShape(16.dp),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              "সর্বশেষ ক্র্যাশ ডায়াগনস্টিক (Recovery Log)",
              color = lxrRedInk(),
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              crashReportText.take(1200),
              color = lxrPrimaryInk(),
              fontSize = 11.sp,
              lineHeight = 15.sp,
            )
            OutlinedButton(
              onClick = {
                runCatching { crashFile.delete() }
                crashReportText = ""
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("about_clear_crash_btn"),
              colors = lxrNeonOutlinedButtonColors(lxrRedInk()),
            ) {
              Text("ক্র্যাশ লগ পরিষ্কার করো", color = lxrRedInk(), fontWeight = FontWeight.Bold)
            }
          }
        }

        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .testTag("about_a_to_z_card")
              .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
              .lxrAnimatedGlowBorder(
                cornerRadiusDp = 18.dp,
                colors = listOf(CYBER_BLUE, CYBER_CYAN, CYBER_PURPLE),
                strokeWidthDp = 1.3.dp,
              )
              .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            "What this app can do, A to Z",
            color = lxrAccentInk(),
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          val aToZItems =
            listOf(
              "Alarms & reminders" to "Say \"remind me at 7 pm\" or \"wake me at 6\". Repeat daily, on weekdays or weekly (Menu > Reminders & Briefings).",
              "API key & AI model" to "Use 7 unified models (3.8 Live, 3.1 Flash Live, 2.5 Native Audio, 3.8 Flash, Jarvis Mode, 3.1 Flash Lite, 3.1 TTS) with 15-category ultra-fast timings: Instant 0ms, Fast 16ms, Normal 30ms & 1600B (~50ms) live audio.",
              "App builder & LxR-Termux Terminal" to "Dedicated LxR-Termux terminal inside অ্যাপস তৈরি for managing files, installing packages, LxR Live Monitoring & command-based self-repair + 11-stage Android APK compiler & Gemini AI auto-fix.",
              "Auto-reply" to "Reads WhatsApp, imo & Messenger notifications and replies naturally when Accessibility & LxR are active, pausing silently when Accessibility is Off or the app is closed.",
              "Briefings" to "Good morning, noon and night Bengali greetings with live Open-Meteo weather, reminders and helpful thoughts (Menu > Reminders & Briefings).",
              "Calls & SMS" to "Search contacts cleanly with BD +880 helper and place calls or read notifications on your command (background automation pauses whenever Accessibility is turned Off).",
              "Camera vision" to "Looks through front or back camera live (image/jpeg) and answers honestly based only on what it actually sees.",
              "Chat memory" to "64 MB / 6-month continuous searchable conversation memory + mid-speech interruption recall (\"কী বলতেছিলে?\") + photo Q&A in Chat.",
              "Clipboard" to "Copy, read and pass clipboard text quickly via voice or Automation Console.",
              "Contacts & WhatsApp" to "Finds saved numbers and sends polite WhatsApp Loan & Mess Bazar updates.",
              "Conversation" to "Always speaks warm, human-like Bengali addressing you as \"বস\" with mid-speech resume continuity and zero raw stage tags.",
              "Custom lock" to "Protect phone/apps with PIN or Pattern vault, smart already-unlocked screen detection, and silent auto-relock after tasks (Menu > Phone & App Lock).",
              "Edge glow & Camera Pill" to "Full-screen 60fps hardware-accelerated Rainbow or 8 solid glow colours around screen edges plus animated equalizer camera pill with cute blinking eyes (Menu > Edge Glow & Camera Pill).",
              "Extra Logic (15 Agents & 51 APIs)" to "15 General Autonomous Agents + 51-category Public API registry + GitHub & OSINT tools.",
              "Loan tracker (হাওলাতের হিসাব)" to "Tracks whom you lent or borrowed money from, partial payments, due dates and one-tap WhatsApp reminders (Menu > Loan Tracker).",
              "LxR YouTube Channel & Inbox" to "1-tap Google Connect, persistent Lxrai306611@gmail.com Gmail Inbox & accepted Studio invitations across restarts, 16 YouTube Agents, analytics, draft plans & confirmation-gated uploads.",
              "Mess Bazar (মেসের বাজারের হিসাব)" to "Shared mess grocery ledger: add expenses by voice or UI, auto-compute who pays whom, share or close period (Menu > Mess Bazar).",
              "Moods & 4 Live Themes" to "4 live themes (Master Studio, Aria, Mitali & 04 — AI Girlfriend ❤️ running smooth layer-free 60fps video with untouched eyes, hands & floating orb) + 13 Personalities (incl. Dashing Lover, Wife Mode with 5 isolated sub-personalities, upgraded 'বন্ধু' Best Friend mode, AI Girlfriend & DEVIL Mode) + JARVIS Mode, with one-time switch intros, strict no-auto-mode-switch & isolated memories.",
              "Phone & System settings" to "Controls brightness, volume, Wi-Fi, Bluetooth, DND, flashlight, Dark/System Neon Glass modes, and reads live screen & hardware specs only when Accessibility/app state is genuinely active.",
              "Profile & Wake by voice" to "Customize per-mode assistant name, nickname, greeting style, custom instructions, personal bio (up to 3000 chars), and Sleep LxR / Hey LxR wake trainer (5 voice samples).",
              "Root tools" to "On a rooted phone runs read-only privilege checks safely when explicitly requested.",
              "Safety filter" to "Auto-reply never answers OTP, verification PIN, or suspicious link messages — pauses that chat safely for 24 hours.",
              "Thumbnail Studio (1280×720 A/B/C)" to "Creates 3 YouTube-compliant 16:9 thumbnails (<=2MB JPEG/PNG) via Firebase AI Logic or Local Studio Composer with Bengali hook headlines.",
              "Universal Share Inbox & Dispatch" to "Receive photos, videos, PDFs, audio or links directly from Android Share Sheet and post to Facebook & Instagram with exact step-by-step confirmation.",
              "Video Studio (Cinema / 2D-3D)" to "Creates 16:9 cinema, 9:16 shorts, episodic 3D cartoons & motion graphics with 22 camera moves, real stock media & clean cinema subtitles without overlay clutter.",
              "Voice pack & Pitch" to "Choose from 11 bn-BD Gemini voices (or optional ElevenLabs TTS), voice speed and 0.65x–1.45x pitch.",
              "291+ App Control & Autonomous UI Navigation" to "Opens, closes, and inspects 291+ Android apps autonomously with on-screen button analysis, strict top-right Facebook Share targeting, and 3rd-click Instagram confirmation guard.",
            )
          aToZItems.forEach { (heading, desc) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(heading, color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(desc, color = lxrSubInk(), fontSize = 12.sp, lineHeight = 17.sp)
            }
          }
        }
      }
    }

    IconButton(
      onClick = back,
      modifier =
        Modifier
          .align(Alignment.TopStart)
          .statusBarsPadding()
          .padding(12.dp)
          .size(48.dp)
          .testTag("about_back_button")
          .clip(CircleShape)
          .background(Color(0xB3091734))
          .border(1.dp, Color(0x8000E5FF), CircleShape),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = "Back",
        tint = Color.White,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}
