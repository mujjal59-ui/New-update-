package com.example.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.RiyaAiRepository
import com.example.data.RiyaPreferences
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AccessibilityStatusMonitor
import com.example.service.Keep
import com.example.service.RiyaAccessibilityService
import com.example.service.RiyaVoiceManager
import com.example.service.SystemHealthSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val CYBER_RED = Color(0xFFFF0D55)
val CYBER_BLUE = Color(0xFF0051FF)
val CYBER_CYAN = Color(0xFF00E5FF)
val CYBER_PURPLE = Color(0xFF9C27B0)
val CYBER_GREEN = Color(0xFF00E676)
val CYBER_AMBER = Color(0xFFFFB300)
val CYBER_SURFACE = Color(0xFF100A24)
val CYBER_CARD = Color(0xFF181132)

val FULL_BG_GRADIENT =
  Brush.verticalGradient(listOf(Color(0xFF260518), Color(0xFF080E2A), Color(0xFF020410)))

@Composable
fun PremiumIconBadge(
  icon: ImageVector,
  contentDescription: String,
  colors: List<Color>,
  sizeDp: Int = 36,
) {
  Box(
    modifier =
      Modifier
        .size(sizeDp.dp)
        .shadow(6.dp, CircleShape, spotColor = colors.first())
        .background(Brush.linearGradient(colors), CircleShape)
        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = Color.White,
      modifier = Modifier.size((sizeDp * 0.54f).dp),
    )
  }
}

@Composable
fun PremiumThreeDotButton(
  onNavigate: (String) -> Unit,
  onRunVoiceTest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ctx = LocalContext.current
  var expanded by remember { mutableStateOf(false) }

  Box(modifier = modifier) {
    IconButton(
      onClick = { expanded = true },
      modifier =
        Modifier
          .size(48.dp)
          .testTag("three_dot_menu_button")
          .background(Color(0x661C1538), CircleShape)
          .border(1.dp, CYBER_CYAN.copy(alpha = 0.45f), CircleShape),
    ) {
      Icon(
        imageVector = Icons.Filled.MoreVert,
        contentDescription = "Three Dot Menu",
        tint = Color.White,
      )
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier =
        Modifier
          .background(Color(0xFF140D2C))
          .border(1.dp, CYBER_CYAN.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
    ) {
      val items =
        listOf(
          Triple("tasks", "Tasks ও স্ক্রিন রিডার", Pair(Icons.Filled.TaskAlt, listOf(CYBER_CYAN, CYBER_BLUE))),
          Triple(
            "autoreply",
            "অটো রিপ্লাই কন্ট্রোল",
            Pair(Icons.Filled.MarkChatRead, listOf(CYBER_GREEN, CYBER_CYAN)),
          ),
          Triple(
            "perm",
            "Accessibility স্ট্যাটাস ও অনুমতি",
            Pair(Icons.Filled.AccessibilityNew, listOf(CYBER_RED, CYBER_PURPLE)),
          ),
          Triple(
            "playbook",
            "Infinix সার্চ ও imo সেন্ড টেস্ট",
            Pair(Icons.Filled.PhoneAndroid, listOf(CYBER_PURPLE, CYBER_BLUE)),
          ),
          Triple(
            "lockvault",
            "ফোন ও অ্যাপ লক (PIN / Pattern)",
            Pair(Icons.Filled.Lock, listOf(CYBER_RED, CYBER_AMBER)),
          ),
          Triple(
            "extra_logic",
            "Extra Logic (১৫ এজেন্ট)",
            Pair(Icons.Filled.Hub, listOf(CYBER_PURPLE, CYBER_RED)),
          ),
          Triple(
            "loans",
            "হাওলাতের হিসাব",
            Pair(Icons.Filled.AccountBalanceWallet, listOf(CYBER_GREEN, CYBER_CYAN)),
          ),
          Triple(
            "mess_bazar",
            "মেসের বাজারের হিসাব",
            Pair(Icons.Filled.ShoppingCart, listOf(CYBER_AMBER, CYBER_RED)),
          ),
          Triple(
            "reminders",
            "রিমাইন্ডার ও ডেইলি ব্রিফিং",
            Pair(Icons.Filled.WbSunny, listOf(CYBER_AMBER, CYBER_CYAN)),
          ),
          Triple(
            "automation",
            "অটো-রিপ্লাই কনসোল ও গার্ড",
            Pair(Icons.Filled.MarkChatRead, listOf(CYBER_GREEN, CYBER_BLUE)),
          ),
          Triple(
            "overlays",
            "এজ গ্লো ও ক্যামেরা পিল",
            Pair(Icons.Filled.AutoAwesome, listOf(CYBER_CYAN, CYBER_PURPLE)),
          ),
          Triple(
            "profile",
            "পার্সোনালিটি, পিচ ও প্রোফাইল",
            Pair(Icons.Filled.Face, listOf(CYBER_RED, CYBER_PURPLE)),
          ),
          Triple(
            "settings",
            "সিস্টেম কন্ট্রোল Settings",
            Pair(Icons.Filled.Tune, listOf(CYBER_BLUE, CYBER_CYAN)),
          ),
        )
      items.forEach { (route, label, iconPair) ->
        DropdownMenuItem(
          text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              PremiumIconBadge(iconPair.first, label, iconPair.second, sizeDp = 30)
              Spacer(Modifier.width(10.dp))
              Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
          },
          onClick = {
            expanded = false
            onNavigate(route)
          },
        )
      }
      HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
      DropdownMenuItem(
        text = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIconBadge(
              Icons.Filled.RecordVoiceOver,
              "Voice Test",
              listOf(CYBER_AMBER, CYBER_RED),
              sizeDp = 30,
            )
            Spacer(Modifier.width(10.dp))
            Text("স্পষ্ট ভয়েস টেস্ট", color = Color.White, fontSize = 14.sp)
          }
        },
        onClick = {
          expanded = false
          onRunVoiceTest()
        },
      )
      DropdownMenuItem(
        text = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIconBadge(
              Icons.Filled.Refresh,
              "Refresh Health",
              listOf(CYBER_CYAN, CYBER_GREEN),
              sizeDp = 30,
            )
            Spacer(Modifier.width(10.dp))
            Text("Accessibility রি-চেক", color = Color.White, fontSize = 14.sp)
          }
        },
        onClick = {
          expanded = false
          val snap = AccessibilityStatusMonitor.refreshNow(ctx, speakIfTurnedOff = true)
          Toast.makeText(
              ctx,
              if (snap.isAccessibilityTrulyActive) "Accessibility সক্রিয় আছে ✓"
              else "সতর্কতা: Accessibility বন্ধ আছে!",
              Toast.LENGTH_SHORT,
            )
            .show()
        },
      )
    }
  }
}

@Composable
fun RiyaThreeLineMenuDialog(
  health: SystemHealthSnapshot,
  onNavigate: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ctx = LocalContext.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = CYBER_SURFACE,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        PremiumIconBadge(
          icon = Icons.Filled.AutoAwesome,
          contentDescription = "LXR--AI Menu",
          colors = listOf(CYBER_RED, CYBER_PURPLE, CYBER_BLUE),
          sizeDp = 40,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
          Text("LXR--AI Menu", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
          Text(
            if (health.isAccessibilityTrulyActive) "অ্যাক্সেসিবিলিটি: সচল ✓"
            else "অ্যাক্সেসিবিলিটি: বন্ধ ⚠",
            color = if (health.isAccessibilityTrulyActive) CYBER_GREEN else CYBER_RED,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
        PremiumThreeDotButton(
          onNavigate = {
            onDismiss()
            onNavigate(it)
          },
          onRunVoiceTest = {
            RiyaVoiceManager.speakUrgent(
              ctx,
              "নমস্কার বস, আমি এল এক্স আর এ আই। আমার কণ্ঠ এখন একদম স্পষ্ট ও সুন্দর শোনা যাচ্ছে।",
            )
          },
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MenuSectionRow(
          icon = Icons.Filled.TaskAlt,
          colors = listOf(CYBER_CYAN, CYBER_BLUE),
          title = "Tasks ও স্ক্রিন রিডার",
          subtitle = "দ্রুত টাস্ক + হয়েছে/কাজ শেষ ও উৎসাহ",
          tag = "menu_tasks",
        ) {
          onDismiss()
          onNavigate("tasks")
        }

        MenuSectionRow(
          icon = Icons.Filled.MarkChatRead,
          colors = listOf(CYBER_GREEN, CYBER_CYAN),
          title = "অটো রিপ্লাই (WhatsApp / imo / Messenger)",
          subtitle = "মেসেজ এলে বসকে জানিয়ে অনুমতি নেবে",
          tag = "menu_autoreply",
        ) {
          onDismiss()
          onNavigate("autoreply")
        }

        MenuSectionRow(
          icon = Icons.Filled.VerifiedUser,
          colors = listOf(CYBER_RED, CYBER_PURPLE),
          title = "Permissions ও Accessibility",
          subtitle =
            if (health.isAccessibilityTrulyActive) "সব সার্ভিস চালু আছে" else "বন্ধ — ট্যাপ করে চালু করুন",
          tag = "menu_perm",
        ) {
          onDismiss()
          onNavigate("perm")
        }

        MenuSectionRow(
          icon = Icons.Filled.PhoneAndroid,
          colors = listOf(CYBER_PURPLE, CYBER_BLUE),
          title = "Infinix Android 16 সার্চ ও imo গাইড",
          subtitle = "ইমো সেন্ড বনাম ইমোজি + স্পষ্ট ভয়েস",
          tag = "menu_playbook",
        ) {
          onDismiss()
          onNavigate("playbook")
        }

        MenuSectionRow(
          icon = Icons.Filled.Key,
          colors = listOf(CYBER_AMBER, CYBER_RED),
          title = "Gemini API Key ও Voice",
          subtitle = "Gemini 3.1 Flash TTS (ছেলে/মেয়ে ভয়েস) ও Bluetooth",
          tag = "menu_key",
        ) {
          onDismiss()
          onNavigate("key")
        }

        MenuSectionRow(
          icon = Icons.Filled.Memory,
          colors = listOf(CYBER_BLUE, CYBER_CYAN),
          title = "Memory (64 MB)",
          subtitle = "সংরক্ষিত স্মৃতি ও কথোপকথন",
          tag = "menu_mem",
        ) {
          onDismiss()
          onNavigate("mem")
        }

        MenuSectionRow(
          icon = Icons.Filled.Lock,
          colors = listOf(CYBER_RED, CYBER_AMBER),
          title = "Phone & App Lock",
          subtitle = "৮ ডিজিট PIN / প্যাটার্ন ভল্ট ও অটো আনলক",
          tag = "menu_lockvault",
        ) {
          onDismiss()
          onNavigate("lockvault")
        }

        MenuSectionRow(
          icon = Icons.Filled.Hub,
          colors = listOf(CYBER_PURPLE, CYBER_RED),
          title = "Extra Logic (15 Agents)",
          subtitle = "স্বয়ংক্রিয় ১৫ স্পেশালিস্ট এজেন্ট ও রিকভারি",
          tag = "menu_extra_logic",
        ) {
          onDismiss()
          onNavigate("extra_logic")
        }

        MenuSectionRow(
          icon = Icons.Filled.AccountBalanceWallet,
          colors = listOf(CYBER_GREEN, CYBER_CYAN),
          title = "হাওলাতের হিসাব (Loan Tracker)",
          subtitle = "পাওনা-দেনা, +৮৮ নম্বর ও হোয়াটসঅ্যাপ তাগাদা",
          tag = "menu_loans",
        ) {
          onDismiss()
          onNavigate("loans")
        }

        MenuSectionRow(
          icon = Icons.Filled.ShoppingCart,
          colors = listOf(CYBER_AMBER, CYBER_RED),
          title = "মেসের বাজারের হিসাব",
          subtitle = "মাথাপিছু গড় ও কে কাকে কত দেবে সেটেলমেন্ট",
          tag = "menu_mess_bazar",
        ) {
          onDismiss()
          onNavigate("mess_bazar")
        }

        MenuSectionRow(
          icon = Icons.Filled.WbSunny,
          colors = listOf(CYBER_AMBER, CYBER_CYAN),
          title = "রিমাইন্ডার ও ডেইলি ব্রিফিং",
          subtitle = "লাইভ আবহাওয়া, সকাল/দুপুর/রাত ব্রিফিং ও রিপিট",
          tag = "menu_reminders",
        ) {
          onDismiss()
          onNavigate("reminders")
        }

        MenuSectionRow(
          icon = Icons.Filled.MarkChatRead,
          colors = listOf(CYBER_GREEN, CYBER_BLUE),
          title = "অটো-রিপ্লাই কনসোল ও সেফটি গার্ড",
          subtitle = "২৪ ঘণ্টা OTP/লিংক সুরক্ষা, Pause/Stop ও প্রোফাইল",
          tag = "menu_automation",
        ) {
          onDismiss()
          onNavigate("automation")
        }

        MenuSectionRow(
          icon = Icons.Filled.AutoAwesome,
          colors = listOf(CYBER_CYAN, CYBER_PURPLE),
          title = "এজ গ্লো ও ক্যামেরা পিল স্টুডিও",
          subtitle = "স্ক্রিন বর্ডার গ্লো, নচ অ্যানিমেশন ও টেস্ট",
          tag = "menu_overlays",
        ) {
          onDismiss()
          onNavigate("overlays")
        }

        MenuSectionRow(
          icon = Icons.Filled.Face,
          colors = listOf(CYBER_RED, CYBER_PURPLE),
          title = "পার্সোনালিটি, ভয়েস পিচ ও প্রোফাইল",
          subtitle = "Care / Boss / Friend মোড, পিচ ও স্লিপ/ওয়েক",
          tag = "menu_profile",
        ) {
          onDismiss()
          onNavigate("profile")
        }

        MenuSectionRow(
          icon = Icons.Filled.Tune,
          colors = listOf(CYBER_CYAN, CYBER_PURPLE),
          title = "System Control Settings",
          subtitle = "Wi-Fi, Bluetooth, Always Listening, Extra Themes",
          tag = "menu_settings",
        ) {
          onDismiss()
          onNavigate("settings")
        }

        MenuSectionRow(
          icon = Icons.Filled.NotificationsActive,
          colors = listOf(CYBER_AMBER, CYBER_PURPLE),
          title = "Notification Access",
          subtitle = "অটো রিপ্লাই ও মেসেজ শোনার জন্য অনুমতি",
          tag = "menu_notif_access",
        ) {
          onDismiss()
          try {
            ctx.startActivity(
              Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
          } catch (_: Exception) {}
        }

        MenuSectionRow(
          tag = "menu_about",
          icon = Icons.Filled.Info,
          colors = listOf(CYBER_CYAN, CYBER_BLUE),
          title = "About LXR--AI",
          subtitle = "ডেভেলপার ও ভার্সন তথ্য",
          onClick = {
            onDismiss()
            onNavigate("about")
          },
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Close", color = CYBER_CYAN, fontWeight = FontWeight.Bold)
      }
    },
  )
}

@Composable
private fun MenuSectionRow(
  icon: ImageVector,
  colors: List<Color>,
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.965f else 1f,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
    label = "menu_row_scale",
  )
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .testTag(tag)
        .clip(RoundedCornerShape(14.dp))
        .background(CYBER_CARD)
        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    PremiumIconBadge(icon = icon, contentDescription = title, colors = colors, sizeDp = 36)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.2.sp)
      Text(subtitle, color = Color(0xFFAAB4D0), fontSize = 11.sp, maxLines = 1)
    }
  }
}

@Composable
fun RiyaChatDialog(close: () -> Unit) {
  val ctx = LocalContext.current
  val log by RiyaState.log.collectAsState()
  val liveRunning by RiyaState.running.collectAsState()
  val activeModelId by RiyaState.liveModelId.collectAsState()
  var input by remember { mutableStateOf("") }
  var generating by remember { mutableStateOf(false) }
  var streamText by remember { mutableStateOf("") }
  var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
  var showModelPicker by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val aiRepo = remember { RiyaAiRepository() }
  val prefs = remember { RiyaPreferences(ctx) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pickedImageUri = uri
      }
    }

  fun submitMessage() {
    val q = input.trim()
    val imgUri = pickedImageUri
    if ((q.isBlank() && imgUri == null) || generating) return
    input = ""
    pickedImageUri = null

    if (imgUri != null) {
      val promptText = q.ifBlank { "এই ছবিটা দেখে বিস্তারিত বলো বসকে" }
      RiyaState.addLog("বস [ছবি]: $promptText")
      generating = true
      streamText = ""
      scope.launch {
        try {
          val bmp =
            withContext(Dispatchers.IO) {
              ctx.contentResolver.openInputStream(imgUri)?.use { BitmapFactory.decodeStream(it) }
            }
          if (bmp == null) {
            RiyaState.addLog("LXR--AI: ছবিটি পড়া যায়নি বস।")
            return@launch
          }
          if (liveRunning && RiyaState.live?.isReady() == true) {
            val jpegBytes =
              withContext(Dispatchers.IO) {
                java.io.ByteArrayOutputStream().use { bos ->
                  bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, bos)
                  bos.toByteArray()
                }
              }
            RiyaState.live?.sendCameraInlineSnapshot(jpegBytes, promptText, triggerReply = true)
            return@launch
          }
          val snap = withContext(Dispatchers.IO) { RiyaAccessibilityService.instance?.readEntireScreenTree() }
          val accOk = withContext(Dispatchers.IO) { Keep.accessibilityOn(ctx) }
          var finalReply = ""
          aiRepo
            .streamAssistantReplyWithImage(
              userPrompt = promptText,
              bitmap = bmp,
              screenSummary = snap?.summaryLines?.take(8)?.joinToString(", ").orEmpty(),
              accessibilityActive = accOk,
              preferFastLowNet = Store.lowNetFastMode(ctx),
            )
            .collect { partial ->
              streamText = partial
              finalReply = partial
            }
          if (finalReply.isNotBlank()) {
            RiyaState.addLog("LXR--AI: $finalReply")
            withContext(Dispatchers.IO) { Store.remember(ctx, "LXR--AI: $finalReply") }
          }
        } catch (e: Exception) {
          RiyaState.addLog("LXR--AI: ছবি বিশ্লেষণে সমস্যা হয়েছে (${e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি"})।")
        } finally {
          streamText = ""
          generating = false
        }
      }
      return
    }

    if (liveRunning && RiyaState.live?.isReady() == true) {
      RiyaState.live?.sendText(q)
      return
    }

    // Fallback via Firebase AI Logic so Chat ALWAYS works smoothly even when Voice Live isn't started!
    RiyaState.addLog("বস: $q")
    generating = true
    streamText = ""
    scope.launch {
      try {
        val (snap, accOk, settings, combinedMemory, lowNetFast) =
          withContext(Dispatchers.IO) {
            Store.remember(ctx, "Boss(text): $q")
            val s = RiyaAccessibilityService.instance?.readEntireScreenTree()
            val a = Keep.accessibilityOn(ctx)
            val st = prefs.currentSettings()
            val matches = Store.searchMemory(ctx, q, maxDays = Store.RETENTION_DAYS)
            val recent = Store.recent(ctx, 2200)
            val mem =
              buildString {
                if (matches.isNotBlank()) appendLine(matches)
                if (recent.isNotBlank()) appendLine(recent)
              }
            Tuple5(s, a, st, mem, Store.lowNetFastMode(ctx))
          }
        var finalReply = ""
        aiRepo
          .streamAssistantReply(
            userPrompt = q,
            screenSummary = snap?.summaryLines?.take(12)?.joinToString(", ").orEmpty(),
            accessibilityActive = accOk,
            preferFastLowNet = lowNetFast,
            memoryContext = combinedMemory,
            context = ctx,
          )
          .collect { partial ->
            streamText = partial
            finalReply = partial
          }
        if (finalReply.isNotBlank()) {
          RiyaState.addLog("LXR--AI: $finalReply")
          withContext(Dispatchers.IO) { Store.remember(ctx, "LXR--AI: $finalReply") }
          if (settings.voiceOutputEnabled) {
            RiyaVoiceManager.initialize(ctx)
            RiyaVoiceManager.speak(finalReply)
          }
        }
      } catch (e: Exception) {
        val fallback =
          "বস, এই মুহূর্তে সরাসরি উত্তর আনা যায়নি (${e.localizedMessage ?: "নেটওয়ার্ক সমস্যা"})। তুমি চাইলে Menu > Gemini API Key ও Voice দিয়ে ভয়েস লাইভ চালু করতে পারো।"
        RiyaState.addLog("LXR--AI: $fallback")
      } finally {
        streamText = ""
        generating = false
      }
    }
  }

  AlertDialog(
    onDismissRequest = close,
    containerColor = CYBER_SURFACE,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        PremiumIconBadge(
          Icons.Filled.CheckCircle,
          "LXR--AI Chat",
          listOf(CYBER_CYAN, CYBER_BLUE),
          sizeDp = 32,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("LXR--AI Chat", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
              "ONLINE",
              color = Color.Black,
              fontSize = 9.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier =
                Modifier
                  .background(CYBER_GREEN, RoundedCornerShape(8.dp))
                  .padding(horizontal = 6.dp, vertical = 1.dp),
            )
          }
          Text(
            if (liveRunning) "Live Audio সংযুক্ত • ${Store.liveVoiceModelById(activeModelId).title}"
            else "Smart Text Mode প্রস্তুত",
            color = CYBER_CYAN,
            fontSize = 10.sp,
          )
        }
        IconButton(
          onClick = { showModelPicker = !showModelPicker },
          modifier = Modifier.size(36.dp).testTag("chat_model_switch_btn"),
        ) {
          Icon(Icons.Filled.Tune, contentDescription = "মডেল", tint = CYBER_CYAN, modifier = Modifier.size(18.dp))
        }
        IconButton(
          onClick = { RiyaState.log.value = emptyList() },
          modifier = Modifier.size(36.dp).testTag("chat_clear_btn"),
        ) {
          Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear Chat", tint = CYBER_RED, modifier = Modifier.size(18.dp))
        }
      }
    },
    text = {
      Column {
        if (showModelPicker) {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Store.LIVE_VOICE_MODEL_OPTIONS.forEach { opt ->
              val selected = Store.resolveLiveTransportModelId(activeModelId) == opt.modelId
              Text(
                text = opt.title.take(12),
                color = if (selected) Color.Black else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) CYBER_CYAN else CYBER_CARD)
                    .clickable {
                      Store.setModel(ctx, opt.modelId)
                      RiyaState.live?.switchModelAndReconnect(opt.modelId)
                      showModelPicker = false
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
          }
        }
        LazyColumn(Modifier.heightIn(max = 260.dp)) {
          itemsIndexed(log, key = { idx, _ -> idx }) { _, line ->
            Text(line, Modifier.padding(vertical = 3.dp), fontSize = 14.sp, color = Color.White)
          }
          if (streamText.isNotBlank()) {
            item {
              Text(
                "LXR--AI: $streamText",
                Modifier.padding(vertical = 3.dp),
                fontSize = 14.sp,
                color = CYBER_CYAN,
              )
            }
          }
        }
        if (generating) {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            color = CYBER_CYAN,
          )
        }
        if (pickedImageUri != null) {
          Text(
            "📷 ছবি যুক্ত হয়েছে — প্রশ্ন লিখে Send চাপুন",
            color = CYBER_GREEN,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp),
          )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          IconButton(
            onClick = {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier =
              Modifier
                .size(48.dp)
                .background(CYBER_CARD, RoundedCornerShape(12.dp))
                .border(1.dp, CYBER_CYAN.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .testTag("chat_photo_btn"),
          ) {
            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "ছবি যুক্ত করুন", tint = CYBER_CYAN)
          }
          OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.weight(1f).testTag("chat_input_field"),
            placeholder = { Text("LXR--AI কে কিছু লিখুন বস…", color = Color.Gray, fontSize = 12.sp) },
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = CYBER_CYAN,
                unfocusedBorderColor = Color(0xFF475073),
              ),
            trailingIcon = {
              TextButton(
                onClick = { submitMessage() },
                modifier = Modifier.testTag("chat_send_button"),
              ) {
                Text("Send", color = CYBER_RED, fontWeight = FontWeight.Bold)
              }
            },
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = close) { Text("Close", color = CYBER_CYAN, fontWeight = FontWeight.Bold) }
    },
  )
}

private data class Tuple5<A, B, C, D, E>(
  val first: A,
  val second: B,
  val third: C,
  val fourth: D,
  val fifth: E,
)
