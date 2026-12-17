package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.example.data.LxrPersonalityMode
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
val CYBER_SURFACE = Color(0xFFEAF3FF)
val CYBER_CARD = Color(0xF6FFFFFF)

val FULL_BG_GRADIENT = LXR_FROST_SURFACE_BRUSH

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
        .shadow(8.dp, RoundedCornerShape((sizeDp * 0.34f).dp), spotColor = colors.first().copy(alpha = 0.55f))
        .clip(RoundedCornerShape((sizeDp * 0.34f).dp))
        .background(Brush.linearGradient(colors))
        .border(1.2.dp, Color.White.copy(alpha = 0.72f), RoundedCornerShape((sizeDp * 0.34f).dp)),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier
          .matchParentSize()
          .background(
            Brush.verticalGradient(
              listOf(Color.White.copy(alpha = 0.34f), Color.Transparent, Color.Black.copy(alpha = 0.10f)),
            ),
          ),
    )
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
          .shadow(8.dp, CircleShape, spotColor = LXR_GLOW_BLUE.copy(alpha = 0.30f))
          .clip(CircleShape)
          .background(LXR_FROST_CARD_BRUSH)
          .border(1.2.dp, Color.White.copy(alpha = 0.9f), CircleShape),
    ) {
      Icon(
        imageVector = Icons.Filled.MoreVert,
        contentDescription = "Three Dot Menu",
        tint = LXR_FROST_NAVY,
      )
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier =
        Modifier
          .background(LXR_FROST_WHITE)
          .border(1.2.dp, LXR_FROST_BLUE, RoundedCornerShape(16.dp)),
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
            "overlays",
            "Edge Glow ও Camera Pill",
            Pair(Icons.Filled.AutoAwesome, listOf(CYBER_CYAN, CYBER_PURPLE)),
          ),
          Triple(
            "profile",
            "প্রোফাইল ও ব্যক্তিত্ব মোড",
            Pair(Icons.Filled.Person, listOf(CYBER_RED, CYBER_PURPLE)),
          ),
          Triple(
            "automation",
            "অটোমেশন ও সেফটি কনসোল",
            Pair(Icons.Filled.Shield, listOf(CYBER_GREEN, CYBER_BLUE)),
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
              Text(label, color = LXR_FROST_NAVY, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
          },
          onClick = {
            expanded = false
            onNavigate(route)
          },
        )
      }
      HorizontalDivider(color = LXR_FROST_BLUE.copy(alpha = 0.6f))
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
            Text("স্পষ্ট ভয়েস টেস্ট", color = LXR_FROST_NAVY, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
            Text("Accessibility রি-চেক", color = LXR_FROST_NAVY, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
    containerColor = Color(0xFFE6F2FF),
    shape = RoundedCornerShape(30.dp),
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        PremiumIconBadge(
          icon = Icons.Filled.AutoAwesome,
          contentDescription = "L.X.R Menu",
          colors = listOf(Color(0xFF00C6FF), Color(0xFF2563EB)),
          sizeDp = 44,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
          LxrBrandIdentityBanner(compact = true, lightSurface = true)
          Spacer(Modifier.height(2.dp))
          Text(
            if (health.isAccessibilityTrulyActive) "অ্যাক্সেসিবিলিটি: সচল ✓"
            else "অ্যাক্সেসিবিলিটি: বন্ধ ⚠",
            color = if (health.isAccessibilityTrulyActive) Color(0xFF047857) else Color(0xFFB91C1C),
            fontSize = 11.5.sp,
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
          icon = Icons.Filled.AccountBalanceWallet,
          colors = listOf(CYBER_GREEN, CYBER_CYAN),
          title = "Loan Tracker (হাওলাতের হিসাব)",
          subtitle = "হাওলাত, আংশিক পরিশোধ ও WhatsApp তাগাদা",
          tag = "menu_loans",
        ) {
          onDismiss()
          onNavigate("loans")
        }

        MenuSectionRow(
          icon = Icons.Filled.ShoppingCart,
          colors = listOf(CYBER_AMBER, CYBER_RED),
          title = "Mess Bazar (মেসের বাজারের হিসাব)",
          subtitle = "দৈনিক বাজার, অটো হিসাব ও মেস সেটেলমেন্ট",
          tag = "menu_mess",
        ) {
          onDismiss()
          onNavigate("mess")
        }

        MenuSectionRow(
          icon = Icons.Filled.WbSunny,
          colors = listOf(CYBER_CYAN, CYBER_AMBER),
          title = "Reminders & Daily Briefings",
          subtitle = "সকাল/দুপুর/রাত ব্রিফিং ও দৈনিক রিমাইন্ডার",
          tag = "menu_reminders",
        ) {
          onDismiss()
          onNavigate("reminders")
        }

        MenuSectionRow(
          icon = Icons.Filled.Shield,
          colors = listOf(CYBER_GREEN, CYBER_BLUE),
          title = "Automation Console & Bio",
          subtitle = "Pause / Stop All, ২৪ ঘণ্টা সেফটি গার্ড ও প্রোফাইল বায়ো",
          tag = "menu_automation",
        ) {
          onDismiss()
          onNavigate("automation")
        }

        MenuSectionRow(
          icon = Icons.Filled.AutoAwesome,
          colors = listOf(CYBER_CYAN, CYBER_PURPLE),
          title = "Edge Glow & Camera Pill",
          subtitle = "স্ক্রিন এজ লাইটিং, রঙ এবং ক্যামেরা পিল ওভারলে",
          tag = "menu_overlays",
        ) {
          onDismiss()
          onNavigate("overlays")
        }

        MenuSectionRow(
          icon = Icons.Filled.Person,
          colors = listOf(CYBER_RED, CYBER_PURPLE),
          title = "Profile & Personality Mode",
          subtitle = "Care / Extra Caring / Boss / Friend / AI Girlfriend",
          tag = "menu_profile",
        ) {
          onDismiss()
          onNavigate("profile")
        }

        MenuSectionRow(
          tag = "menu_about",
          icon = Icons.Filled.Info,
          colors = listOf(CYBER_CYAN, CYBER_BLUE),
          title = "About LXR--AI (A to Z)",
          subtitle = "ডেভেলপার ও সম্পূর্ণ A-to-Z সক্ষমতা",
          onClick = {
            onDismiss()
            onNavigate("about")
          },
        )
      }
    },
    confirmButton = {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .shadow(6.dp, RoundedCornerShape(999.dp), spotColor = LXR_GLOW_BLUE.copy(alpha = 0.25f))
            .clip(RoundedCornerShape(999.dp))
            .background(LXR_FROST_CARD_BRUSH)
            .border(1.2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(999.dp))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = LXR_FROST_NAVY, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Close", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
  val isFeatured = tag == "menu_tasks"
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .testTag(tag)
        .shadow(
          elevation = if (isFeatured) 10.dp else 6.dp,
          shape = RoundedCornerShape(26.dp),
          spotColor = if (isFeatured) LXR_GLOW_BLUE.copy(alpha = 0.48f) else LXR_GLOW_SKY.copy(alpha = 0.22f),
        )
        .clip(RoundedCornerShape(26.dp))
        .background(
          if (isFeatured) Brush.horizontalGradient(listOf(Color(0xFF2FA8FF), Color(0xFF1D6DFF)))
          else LXR_FROST_CARD_BRUSH
        )
        .border(
          1.2.dp,
          if (isFeatured) Color(0xFFBAE6FD) else Color.White.copy(alpha = 0.92f),
          RoundedCornerShape(26.dp),
        )
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    PremiumIconBadge(icon = icon, contentDescription = title, colors = colors, sizeDp = 38)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(
        title,
        color = if (isFeatured) Color.White else LXR_FROST_NAVY,
        fontWeight = FontWeight.Bold,
        fontSize = 14.5.sp,
        letterSpacing = 0.15.sp,
      )
      Text(
        subtitle,
        color = if (isFeatured) Color(0xFFE0F2FE) else LXR_FROST_SUBTEXT,
        fontSize = 11.sp,
        maxLines = 1,
      )
    }
    Spacer(Modifier.width(8.dp))
    Icon(
      imageVector = Icons.Filled.ChevronRight,
      contentDescription = null,
      tint = if (isFeatured) Color.White else LXR_GLOW_BLUE,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
fun RiyaChatDialog(close: () -> Unit) {
  val ctx = LocalContext.current
  val log by RiyaState.log.collectAsState()
  val liveRunning by RiyaState.running.collectAsState()
  val isSleeping by RiyaState.isSleeping.collectAsState()
  val liveModelId by RiyaState.liveModelId.collectAsState()
  val thinkingOn by RiyaState.thinkingModeEnabled.collectAsState()
  val jarvisOn by RiyaState.jarvisModeActive.collectAsState()
  val activePersonality by RiyaState.personalityMode.collectAsState()
  val isGirlfriendMode = !jarvisOn && activePersonality == LxrPersonalityMode.GIRLFRIEND
  val activeAiName = remember(activePersonality, jarvisOn) {
    if (jarvisOn) "LxR" else Store.personalityAssistantName(ctx, activePersonality)
  }
  val activeUserNickname = remember(activePersonality, jarvisOn) {
    if (jarvisOn) Store.ownerDisplayName(ctx) else Store.personalityUserNickname(ctx, activePersonality)
  }
  val sharedInboundItems by com.example.service.LxrUniversalShareManager.items.collectAsState()
  var input by remember { mutableStateOf("") }
  var attachedImageBytes by remember { mutableStateOf<ByteArray?>(null) }
  var attachedImageLabel by remember { mutableStateOf<String?>(null) }
  var generating by remember { mutableStateOf(false) }
  var streamText by remember { mutableStateOf("") }
  val scope = rememberCoroutineScope()
  val aiRepo = remember { RiyaAiRepository() }
  val prefs = remember { RiyaPreferences(ctx) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
      if (uri != null) {
        scope.launch {
          val bytes =
            withContext(Dispatchers.IO) {
              runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                .getOrNull()
            }
          if (bytes != null && bytes.isNotEmpty()) {
            attachedImageBytes = bytes
            attachedImageLabel = "ছবি যুক্ত (${bytes.size / 1024} KB)"
          } else {
            Toast.makeText(ctx, "ছবি পড়া যায়নি বস", Toast.LENGTH_SHORT).show()
          }
        }
      }
    }

  fun submitMessage() {
    val defaultImgQ = if (isGirlfriendMode) "এই ছবিটা দেখে বলো কেমন লাগছে জান।" else "এই ছবিটা দেখে বিস্তারিত বলো বস।"
    val q = input.trim().ifBlank { if (attachedImageBytes != null) defaultImgQ else "" }
    val pendingImg = attachedImageBytes
    if (q.isBlank() || generating) return
    input = ""
    attachedImageBytes = null
    attachedImageLabel = null

    if (liveRunning && RiyaState.live?.isReady() == true && pendingImg == null) {
      RiyaState.live?.sendText(q)
      return
    }

    // Fallback via Firebase AI Logic so Chat ALWAYS works smoothly even when Voice Live isn't started!
    RiyaState.addLog(if (pendingImg != null) "$activeUserNickname [📷]: $q" else "$activeUserNickname: $q")
    generating = true
    streamText = ""
    scope.launch {
      try {
        val activeScope = Store.activePersonalityScopeId(ctx)
        val (snap, accOk, settings, combinedMemory, lowNetFast) =
          withContext(Dispatchers.IO) {
            Store.rememberForScope(ctx, "$activeUserNickname(text): $q", activeScope)
            val s = RiyaAccessibilityService.instance?.readEntireScreenTree()
            val a = Keep.accessibilityOn(ctx)
            val st = prefs.currentSettings()
            val matches = Store.searchMemory(ctx, q, maxDays = Store.RETENTION_DAYS)
              .lineSequence()
              .filter { line ->
                val entryScope = Regex("\\[SCOPE:([a-z0-9_]+)]", RegexOption.IGNORE_CASE)
                  .find(line)?.groupValues?.getOrNull(1).orEmpty()
                Store.isScopeMemoryAllowed(entryScope, line, activeScope)
              }
              .joinToString("\n")
            val recent = Store.recentForScope(ctx, activeScope, 2200)
            val shareCtx = com.example.service.LxrUniversalShareManager.buildPromptContextBn()
            val mem =
              buildString {
                if (shareCtx.isNotBlank()) appendLine(shareCtx)
                if (matches.isNotBlank()) appendLine(matches)
                if (recent.isNotBlank()) appendLine(recent)
              }
            Tuple5(s, a, st, mem, Store.lowNetFastMode(ctx))
          }
        var finalReply = ""
        val replyFlow =
          if (pendingImg != null) {
            aiRepo.streamAssistantReplyWithImage(
              userPrompt = q,
              imageBytes = pendingImg,
              memoryContext = combinedMemory,
              context = ctx,
            )
          } else {
            aiRepo.streamAssistantReply(
              userPrompt = q,
              screenSummary = snap?.summaryLines?.take(12)?.joinToString(", ").orEmpty(),
              accessibilityActive = accOk,
              preferFastLowNet = lowNetFast,
              memoryContext = combinedMemory,
              context = ctx,
            )
          }
        replyFlow.collect { partial ->
          streamText = partial
          finalReply = partial
        }
        if (finalReply.isNotBlank()) {
          RiyaState.addLog("$activeAiName: $finalReply")
          withContext(Dispatchers.IO) { Store.rememberForScope(ctx, "$activeAiName: $finalReply", activeScope) }
          if (settings.voiceOutputEnabled) {
            RiyaVoiceManager.initialize(ctx)
            RiyaVoiceManager.speak(finalReply)
          }
        }
      } catch (e: Exception) {
        val fallback =
          if (isGirlfriendMode) {
            "জান, এই মুহূর্তে উত্তর আনতে সমস্যা হয়েছে (${e.localizedMessage ?: "নেটওয়ার্ক সমস্যা"})। একটু পর আবার চেষ্টা করো।"
          } else {
            "বস, এই মুহূর্তে সরাসরি উত্তর আনা যায়নি (${e.localizedMessage ?: "নেটওয়ার্ক সমস্যা"})। তুমি চাইলে Menu > Gemini API Key ও Voice দিয়ে ভয়েস লাইভ চালু করতে পারো।"
          }
        RiyaState.addLog("$activeAiName: $fallback")
      } finally {
        streamText = ""
        generating = false
      }
    }
  }

  AlertDialog(
    onDismissRequest = close,
    containerColor = Color(0xFFEAF3FF),
    shape = RoundedCornerShape(30.dp),
    title = {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PremiumIconBadge(
          Icons.Filled.CheckCircle,
          "$activeAiName Chat",
          if (isGirlfriendMode) listOf(Color(0xFFFF4DA6), CYBER_PURPLE) else listOf(Color(0xFF38BDF8), Color(0xFF2563EB)),
          sizeDp = 38,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              if (isGirlfriendMode) "$activeAiName • AI Girlfriend" else "LXR--AI Chat",
              color = LXR_FROST_NAVY,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 17.sp,
            )
            Text(
              text = if (isSleeping) "SLEEP" else if (liveRunning) "LIVE" else "ONLINE",
              color = if (isSleeping) LXR_FROST_AMBER_TEXT else LXR_FROST_GREEN_TEXT,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              modifier =
                Modifier
                  .background(
                    if (isSleeping) Color(0xFFFEF3C7) else Color(0xFFD1FAE5),
                    RoundedCornerShape(10.dp),
                  )
                  .border(
                    1.dp,
                    (if (isSleeping) LXR_FROST_AMBER_TEXT else LXR_FROST_GREEN_TEXT).copy(alpha = 0.45f),
                    RoundedCornerShape(10.dp),
                  )
                  .padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
          Text(
            when {
              jarvisOn -> "JARVIS Hybrid ON • 3.8 Live + 3.8 Flash"
              isGirlfriendMode -> Store.buildFormattedGreeting(ctx, LxrPersonalityMode.GIRLFRIEND)
              liveRunning -> "Live Audio সংযুক্ত"
              else -> "Gemini Chat + Photo Q&A প্রস্তুত"
            },
            color =
              when {
                jarvisOn -> LXR_FROST_AMBER_TEXT
                isGirlfriendMode -> Color(0xFFBE185D)
                else -> LXR_FROST_ACCENT_TEXT
              },
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
          )
        }
        IconButton(
          onClick = { RiyaState.log.value = emptyList() },
          modifier =
            Modifier
              .size(48.dp)
              .testTag("chat_clear_btn"),
        ) {
          Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear Chat", tint = LXR_FROST_SUBTEXT)
        }
      }
    },
    text = {
      Column {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val is31 = liveModelId == "gemini-3.1-flash-live-preview" && !thinkingOn && !jarvisOn
          val is38 = liveModelId == "gemini-3.8-live" && !thinkingOn && !jarvisOn
          val isThinkingOnly = thinkingOn && !jarvisOn
          FilterChip(
            selected = is31,
            onClick = {
              Store.setLxRSelection(ctx, "gemini-3.1-flash-live-preview")
              RiyaState.live?.switchModelAndReconnect("gemini-3.1-flash-live-preview")
              Toast.makeText(ctx, "Model: 3.1 Flash Live ✓", Toast.LENGTH_SHORT).show()
            },
            label = { Text("3.1 Live", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
            colors = FilterChipDefaults.filterChipColors(
              containerColor = Color.White.copy(alpha = 0.85f),
              labelColor = LXR_FROST_NAVY,
              selectedContainerColor = Color(0xFF2563EB),
              selectedLabelColor = Color.White,
            ),
          )
          FilterChip(
            selected = is38,
            onClick = {
              Store.setLxRSelection(ctx, "gemini-3.8-live")
              RiyaState.live?.switchModelAndReconnect("gemini-3.8-live")
              Toast.makeText(ctx, "Model: 3.8 Live ✓", Toast.LENGTH_SHORT).show()
            },
            label = { Text("3.8 Live", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
            colors = FilterChipDefaults.filterChipColors(
              containerColor = Color.White.copy(alpha = 0.85f),
              labelColor = LXR_FROST_NAVY,
              selectedContainerColor = Color(0xFF1D4ED8),
              selectedLabelColor = Color.White,
            ),
          )
          FilterChip(
            selected = isThinkingOnly,
            onClick = {
              val nextTarget = if (isThinkingOnly) "gemini-3.8-live" else "gemini-3.8-flash"
              val cfg = Store.setLxRSelection(ctx, nextTarget)
              RiyaState.live?.switchModelAndReconnect(cfg.liveVoiceModelId)
              Toast.makeText(ctx, "Model: ${cfg.badgeLabel} ✓", Toast.LENGTH_SHORT).show()
            },
            label = { Text("3.8 Thinking", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
            colors = FilterChipDefaults.filterChipColors(
              containerColor = Color.White.copy(alpha = 0.85f),
              labelColor = LXR_FROST_NAVY,
              selectedContainerColor = Color(0xFF047857),
              selectedLabelColor = Color.White,
            ),
          )
          FilterChip(
            selected = jarvisOn,
            onClick = {
              val cfg = Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
              RiyaState.live?.switchModelAndReconnect(cfg.liveVoiceModelId)
              Toast.makeText(ctx, "Jarvis Mode: 3.8 Live + 3.8 Flash ✓", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.testTag("chat_jarvis_mode_chip"),
            label = { Text("JARVIS", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            colors = FilterChipDefaults.filterChipColors(
              containerColor = Color.White.copy(alpha = 0.85f),
              labelColor = LXR_FROST_NAVY,
              selectedContainerColor = Color(0xFFD97706),
              selectedLabelColor = Color.White,
            ),
          )
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 120.dp, max = 260.dp)
              .clip(RoundedCornerShape(18.dp))
              .background(LXR_FROST_CARD_BRUSH)
              .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(18.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          itemsIndexed(log, key = { idx, _ -> idx }) { _, rawLine ->
            val cleanLine = remember(rawLine, isGirlfriendMode) {
              RiyaVoiceManager.validateAndNormalizeSpeechOutput(rawLine, preserveAiTransparency = isGirlfriendMode).ifBlank { rawLine }
            }
            Text(cleanLine, Modifier.padding(vertical = 3.dp), fontSize = 13.5.sp, color = LXR_FROST_NAVY)
          }
          if (streamText.isNotBlank()) {
            item {
              val cleanStream = remember(streamText, isGirlfriendMode) {
                RiyaVoiceManager.validateAndNormalizeSpeechOutput(streamText, preserveAiTransparency = isGirlfriendMode).ifBlank { streamText }
              }
              Text(
                "$activeAiName: $cleanStream",
                Modifier.padding(vertical = 3.dp),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LXR_FROST_ACCENT_TEXT,
              )
            }
          }
        }
        if (generating) {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            color = LXR_GLOW_BLUE,
          )
        }
        if (sharedInboundItems.isNotEmpty()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 6.dp, bottom = 6.dp)
              .testTag("chat_shared_inbound_banner")
              .clip(RoundedCornerShape(14.dp))
              .background(Color.White.copy(alpha = 0.92f))
              .border(1.dp, LXR_GLOW_SKY.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
              .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (sharedInboundItems.size == 1) {
                "শেয়ার: ${sharedInboundItems.first().displayName}"
              } else {
                "${sharedInboundItems.size}টি শেয়ার করা ফাইল প্রস্তুত"
              },
              color = LXR_FROST_ACCENT_TEXT,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.weight(1f),
            )
            val firstImage = sharedInboundItems.firstOrNull { it.isImage && !it.localFilePath.isNullOrBlank() }
            if (firstImage != null) {
              TextButton(
                onClick = {
                  val path = firstImage.localFilePath ?: return@TextButton
                  val bytes = runCatching { java.io.File(path).readBytes() }.getOrNull()
                  if (bytes != null && bytes.isNotEmpty()) {
                    attachedImageBytes = bytes
                    attachedImageLabel = "শেয়ারকৃত ছবি যুক্ত: ${firstImage.displayName}"
                  }
                },
              ) {
                Text("ছবি দেখো", color = LXR_FROST_GREEN_TEXT, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
              }
            }
            TextButton(
              onClick = { com.example.service.LxrUniversalShareManager.clearAll(ctx) },
              modifier = Modifier.testTag("chat_clear_shared_btn"),
            ) {
              Text("Clear", color = LXR_FROST_RED_TEXT, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
        attachedImageLabel?.let { lbl ->
          Text(lbl, color = LXR_FROST_GREEN_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = input,
          onValueChange = { input = it },
          modifier = Modifier.fillMaxWidth().testTag("chat_input_field"),
          shape = RoundedCornerShape(18.dp),
          placeholder = {
            Text(
              if (isGirlfriendMode) "$activeAiName কে মনের কথা লিখো $activeUserNickname…" else "LXR--AI কে কিছু লিখুন বস…",
              color = LXR_FROST_SUBTEXT,
            )
          },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = Color.White,
              unfocusedContainerColor = Color.White.copy(alpha = 0.92f),
              focusedTextColor = LXR_FROST_NAVY,
              unfocusedTextColor = LXR_FROST_NAVY,
              focusedBorderColor = LXR_GLOW_BLUE,
              unfocusedBorderColor = LXR_FROST_BLUE,
            ),
          leadingIcon = {
            IconButton(
              onClick = {
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier.testTag("chat_attach_photo_btn"),
            ) {
              Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "ছবি যুক্ত করুন", tint = LXR_GLOW_BLUE)
            }
          },
          trailingIcon = {
            TextButton(
              onClick = { submitMessage() },
              modifier = Modifier.testTag("chat_send_button"),
            ) {
              Text("Send", color = LXR_GLOW_BLUE, fontWeight = FontWeight.ExtraBold)
            }
          },
        )
      }
    },
    confirmButton = {
      LxrGlossyOutlinedButton(
        text = "Close",
        onClick = close,
        modifier = Modifier.fillMaxWidth(),
        accentColor = LXR_FROST_NAVY,
        leadingContent = {
          Icon(Icons.Filled.Close, contentDescription = null, tint = LXR_FROST_NAVY, modifier = Modifier.size(16.dp))
        },
      )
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
