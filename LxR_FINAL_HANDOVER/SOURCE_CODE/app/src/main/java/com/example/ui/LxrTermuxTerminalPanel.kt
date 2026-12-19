package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.builder.AppBuilderUiState
import com.example.builder.AppBuilderViewModel
import com.example.builder.LxrTerminalLine
import com.example.builder.LxrTerminalLineKind
import com.example.builder.LxrTermuxTerminalEngine
import com.example.builder.RepairLifecycleStatus
import com.example.builder.TermuxBuildBridge

private val TERM_DARK_BG = Color(0xFF05070B)
private val TERM_IDENTITY_BG = Color(0xFF0A1324)
private val TERM_CHIP_BG = Color(0xFF0D182E)
private val TERM_GREEN = Color(0xFF22C55E)
private val TERM_RED = Color(0xFFEF4444)
private val TERM_CYAN = Color(0xFF38BDF8)
private val TERM_AMBER = Color(0xFFFBBF24)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LxrTermuxTerminalTab(
  state: AppBuilderUiState,
  vm: AppBuilderViewModel,
  onBack: () -> Unit = {},
) {
  val ctx = LocalContext.current
  val slug = state.activeProject?.slug ?: "MyApp"
  val workspaceScroll = rememberScrollState()
  val permLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      vm.refreshHistoryAndTermux()
      Toast.makeText(
        ctx,
        if (granted) "Termux RUN_COMMAND অনুমতি অনুমোদিত হয়েছে ✓"
        else "Termux অনুমতি প্রত্যাখ্যাত হয়েছে — বাস্তব শেল কমান্ড চালানো যাবে না।",
        Toast.LENGTH_SHORT,
      ).show()
    }

  LaunchedEffect(state.terminalLines.size, state.isBuilding) {
    if (workspaceScroll.maxValue > 0) {
      workspaceScroll.animateScrollTo(workspaceScroll.maxValue)
    }
  }

  val inf = rememberInfiniteTransition(label = "lxr_term_cursor")
  val cursorAlpha by inf.animateFloat(
    initialValue = 1f,
    targetValue = 0.15f,
    animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
    label = "cursor_blink",
  )

  val hasUnreadNotices = state.executionRecords.isNotEmpty() || state.attemptHistory.isNotEmpty()

  Column(
    modifier =
      Modifier
        .then(if (state.isTerminalFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
        .testTag("lxr_termux_terminal_root")
        .clip(RoundedCornerShape(if (state.isTerminalFullscreen) 0.dp else 20.dp))
        .background(Color(0xFF070E1D))
        .border(
          1.3.dp,
          Brush.verticalGradient(listOf(Color(0xFF93C5FD).copy(alpha = 0.65f), Color(0xFF1D4ED8).copy(alpha = 0.7f))),
          RoundedCornerShape(if (state.isTerminalFullscreen) 0.dp else 20.dp),
        )
        .padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Premium Light-Blue Terminal Header (matches Reference Image 1)
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("lxr_termux_header")
          .shadow(8.dp, RoundedCornerShape(999.dp), spotColor = LXR_GLOW_BLUE.copy(alpha = 0.35f))
          .clip(RoundedCornerShape(999.dp))
          .background(LXR_FROST_HEADER_BRUSH)
          .border(1.2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(999.dp))
          .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = {
          if (state.isTerminalFullscreen) vm.setTerminalFullscreen(false)
          else onBack()
        },
        modifier =
          Modifier
            .size(48.dp)
            .testTag("lxr_termux_back_btn"),
      ) {
        Box(
          modifier =
            Modifier
              .size(38.dp)
              .shadow(4.dp, CircleShape, spotColor = LXR_GLOW_BLUE.copy(alpha = 0.25f))
              .clip(CircleShape)
              .background(Color.White)
              .border(1.dp, LXR_FROST_ICE, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = LXR_FROST_NAVY,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Spacer(Modifier.width(8.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Terminal",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 20.sp,
          maxLines = 1,
        )
      }

      IconButton(
        onClick = { vm.setShowTerminalNotificationsSheet(true) },
        modifier =
          Modifier
            .size(48.dp)
            .testTag("lxr_termux_notification_btn"),
      ) {
        Box(
          modifier =
            Modifier
              .size(38.dp)
              .shadow(4.dp, CircleShape, spotColor = LXR_GLOW_BLUE.copy(alpha = 0.25f))
              .clip(CircleShape)
              .background(Color.White)
              .border(1.dp, LXR_FROST_ICE, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Notifications,
            contentDescription = "Notifications",
            tint = LXR_FROST_NAVY,
            modifier = Modifier.size(20.dp),
          )
          if (hasUnreadNotices) {
            Box(
              modifier =
                Modifier
                  .align(Alignment.TopEnd)
                  .padding(6.dp)
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(if (state.repairStatus == RepairLifecycleStatus.BLOCKED) TERM_RED else LXR_GLOW_BLUE),
            )
          }
        }
      }
    }

    // 2. Dark Identity Sub-bar (`>_ LxR@Termux: ~ | ~/MyApp` + History + Fullscreen)
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("lxr_termux_identity_bar")
          .clip(RoundedCornerShape(14.dp))
          .background(TERM_IDENTITY_BG)
          .border(1.dp, Color(0xFF2563EB).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
          .padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF062519))
            .border(1.dp, TERM_GREEN, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Terminal,
          contentDescription = null,
          tint = TERM_GREEN,
          modifier = Modifier.size(16.dp),
        )
      }
      Spacer(Modifier.width(8.dp))
      Text(
        text = "LxR@Termux: ~",
        color = TERM_GREEN,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 12.5.sp,
      )
      Text(
        text = "  |  ",
        color = Color(0xFF64748B),
        fontSize = 13.sp,
      )
      Icon(
        imageVector = Icons.Filled.FolderOpen,
        contentDescription = null,
        tint = Color(0xFFCBD5E1),
        modifier = Modifier.size(15.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text(
        text = "~/$slug",
        color = Color.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )

      IconButton(
        onClick = { vm.setShowTerminalHistoryDialog(true) },
        modifier =
          Modifier
            .size(48.dp)
            .testTag("lxr_termux_history_btn"),
      ) {
        Icon(
          imageVector = Icons.Filled.History,
          contentDescription = "Command History",
          tint = Color(0xFFE2E8F0),
          modifier = Modifier.size(20.dp),
        )
      }
      IconButton(
        onClick = { vm.toggleTerminalFullscreen() },
        modifier =
          Modifier
            .size(48.dp)
            .testTag("lxr_termux_fullscreen_btn"),
      ) {
        Icon(
          imageVector = if (state.isTerminalFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
          contentDescription = if (state.isTerminalFullscreen) "Exit Fullscreen" else "Fullscreen Terminal",
          tint = Color(0xFFE2E8F0),
          modifier = Modifier.size(20.dp),
        )
      }
    }

    // 3. Honest Termux Execution Permission Banner (NEVER fakes permission granted)
    val termux = state.termuxStatus
    if (!termux.termuxInstalled || !termux.runCommandPermissionGranted) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("lxr_termux_permission_banner")
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1F1215))
            .border(1.dp, TERM_AMBER.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Warning, contentDescription = null, tint = TERM_AMBER, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text =
              if (!termux.termuxInstalled) "ঐচ্ছিক বাহ্যিক Termux ইনস্টল নেই (Internal Runtime সক্রিয়)"
              else "ঐচ্ছিক বাহ্যিক Termux RUN_COMMAND অনুমতি অনুমোদিত নয়",
            color = TERM_AMBER,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { vm.refreshHistoryAndTermux() },
            modifier = Modifier.size(48.dp).testTag("lxr_termux_refresh_env_btn"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh Environment", tint = TERM_CYAN, modifier = Modifier.size(18.dp))
          }
        }
        Text(
          text =
            if (!termux.termuxInstalled) {
              "সাধারণ শেল কমান্ড (echo, pwd, uname, id, whoami, ls, mkdir, cat) সরাসরি LxR Internal Runtime (/system/bin/sh)-এ চলবে। কেবল বাহ্যিক Gradle APK বিল্ড বা 'termux:' কমান্ডের জন্য Termux প্রয়োজন।"
            } else {
              "কেবল বাহ্যিক Termux-এ ('termux:' বা Gradle বিল্ড) কমান্ড পাঠাতে Android 'com.termux.permission.RUN_COMMAND' অনুমতি প্রয়োজন। সাধারণ শেল কমান্ড LxR Internal Runtime-এ সরাসরি চলবে।"
            },
          color = Color(0xFFFDE68A),
          fontSize = 11.sp,
          lineHeight = 15.sp,
        )
        if (termux.termuxInstalled && !termux.runCommandPermissionGranted) {
          Button(
            onClick = { permLauncher.launch(TermuxBuildBridge.TERMUX_RUN_COMMAND_PERMISSION) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lxr_termux_grant_perm_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = TERM_AMBER, contentColor = Color.Black),
          ) {
            Text("Termux RUN_COMMAND অনুমতি দিন", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }
      }
    }

    // 4. Dark Nearly-Black Terminal Workspace (#05070B) with Neon Blue Border & Blinking Cursor
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .then(
            if (state.isTerminalFullscreen) Modifier.weight(1f)
            else Modifier.heightIn(min = 240.dp, max = 380.dp)
          )
          .testTag("lxr_termux_live_output_box")
          .lxrAnimatedGlowBorder(
            cornerRadiusDp = 16.dp,
            colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF0EA5E9)),
            strokeWidthDp = 1.4.dp,
            durationMs = 4500,
          )
          .clip(RoundedCornerShape(16.dp))
          .background(TERM_DARK_BG)
          .verticalScroll(workspaceScroll)
          .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (state.terminalLines.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().testTag("lxr_termux_empty_state"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "LxR Terminal প্রস্তুত (${state.activeProject?.name ?: "No active project"}) — আসল কমান্ড ও কোড পরিদর্শনের জন্য 'help', 'ls', 'cat', 'grep', 'doctor' বা 'fix' লিখুন।",
            color = Color(0xFF94A3B8),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
          )
          PromptWithCursorRow(slug = slug, cursorAlpha = cursorAlpha)
        }
      } else {
        state.terminalLines.forEach { entry ->
          TerminalFormattedLine(entry)
        }
        if (state.isBuilding || state.isGenerating) {
          Text(
            text = "> [LIVE] ${state.termuxStepLabel.ifBlank { "Executing..." }}",
            color = TERM_CYAN,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
          )
        }
        Spacer(Modifier.height(4.dp))
        PromptWithCursorRow(slug = slug, cursorAlpha = cursorAlpha)
      }
    }

    // 5. Bottom Quick Action Chips (`Copy`, `Paste`, `Edit`, `History`, `Stop`) matching Screenshot 1
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .testTag("lxr_termux_quick_chips_row"),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TerminalQuickChip(
        tag = "lxr_termux_chip_copy",
        label = "Copy",
        icon = Icons.Filled.ContentCopy,
        tint = Color(0xFFE2E8F0),
      ) {
        val textToCopy =
          state.terminalLines.joinToString("\n") { it.text }
            .ifBlank { state.terminalCommandInput.ifBlank { LxrTermuxTerminalEngine.promptPrefix(state.activeProject) } }
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("LxR Terminal Output", textToCopy))
        Toast.makeText(ctx, "টার্মিনাল আউটপুট কপি হয়েছে", Toast.LENGTH_SHORT).show()
      }

      TerminalQuickChip(
        tag = "lxr_termux_chip_paste",
        label = "Paste",
        icon = Icons.Filled.ContentPaste,
        tint = Color(0xFFE2E8F0),
      ) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
        if (clip.isNotBlank()) {
          vm.updateLxrTermuxInput(state.terminalCommandInput + clip)
        } else {
          Toast.makeText(ctx, "ক্লিপবোর্ড খালি আছে", Toast.LENGTH_SHORT).show()
        }
      }

      TerminalQuickChip(
        tag = "lxr_termux_chip_edit",
        label = "Edit",
        icon = Icons.Filled.Edit,
        tint = Color(0xFF93C5FD),
      ) {
        if (state.activeProject != null) {
          vm.setShowTerminalEditPickerDialog(true)
        } else {
          Toast.makeText(ctx, "প্রথমে একটি প্রজেক্ট খুলুন", Toast.LENGTH_SHORT).show()
        }
      }

      TerminalQuickChip(
        tag = "lxr_termux_chip_history",
        label = "History",
        icon = Icons.Filled.History,
        tint = Color(0xFFE2E8F0),
      ) {
        vm.setShowTerminalHistoryDialog(true)
      }

      TerminalQuickChip(
        tag = "lxr_termux_chip_stop",
        label = "Stop",
        icon = Icons.Filled.Stop,
        tint = TERM_RED,
      ) {
        vm.stopTerminalOrBuildExecution()
      }
    }

    // 6. Bottom Pill Input (`> Type a command...`) + Glowing Blue Circular Send Button (matches Screenshot 1)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF060B14))
            .border(
              1.3.dp,
              Brush.horizontalGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.7f), Color(0xFF2563EB).copy(alpha = 0.85f))),
              RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.ChevronRight,
          contentDescription = null,
          tint = TERM_GREEN,
          modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(4.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (state.terminalCommandInput.isEmpty()) {
            Text(
              text = "Type a command...",
              color = Color(0xFF64748B),
              fontFamily = FontFamily.Monospace,
              fontSize = 13.sp,
            )
          }
          BasicTextField(
            value = state.terminalCommandInput,
            onValueChange = { vm.updateLxrTermuxInput(it) },
            singleLine = true,
            cursorBrush = SolidColor(TERM_CYAN),
            textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions =
              KeyboardActions(
                onSend = {
                  val cmdToRun = state.terminalCommandInput.ifBlank { "status" }
                  vm.runLxrTermuxCommand(cmdToRun)
                }
              ),
            modifier = Modifier.fillMaxWidth().testTag("lxr_termux_cmd_input"),
          )
        }
      }

      Box(
        modifier =
          Modifier
            .size(50.dp)
            .testTag("lxr_termux_cmd_run_btn")
            .shadow(10.dp, CircleShape, spotColor = LXR_GLOW_BLUE)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF2563EB))))
            .border(1.2.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            .clickable {
              val cmdToRun = state.terminalCommandInput.ifBlank { "status" }
              vm.runLxrTermuxCommand(cmdToRun)
            },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Send,
          contentDescription = "Run Command",
          tint = Color.White,
          modifier = Modifier.size(22.dp),
        )
      }
    }

    // 7. Developer Watchdog & Repair Controls (compact frosted card below terminal when not fullscreen)
    if (!state.isTerminalFullscreen) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("lxr_termux_live_monitor_card")
            .lxrFrostedCard(cornerRadius = 16.dp, glowColor = LXR_GLOW_BLUE)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.Filled.Verified,
            contentDescription = null,
            tint = if (state.lxrTermuxLiveMonitorEnabled) LXR_FROST_GREEN_TEXT else LXR_FROST_SUBTEXT,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "LxR Live মনিটরিং ও Root-Cause স্বয়ংক্রিয় মেরামত",
              color = LXR_FROST_NAVY,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp,
            )
            Text(
              text =
                "স্ট্যাটাস: ${state.repairStatus?.badgeText ?: "IDLE"} • " +
                  "প্রচেষ্টা: ${state.attemptHistory.size}/${com.example.builder.LxrRootCauseRepairEngine.MAX_SESSION_REPAIR_ATTEMPTS} • " +
                  "ব্যাকআপ: ${state.fileBackups.size}",
              color = LXR_FROST_ACCENT_TEXT,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
          LxrGlossySwitch(
            checked = state.lxrTermuxLiveMonitorEnabled,
            onCheckedChange = { vm.setLxrLiveMonitoring(it) },
            modifier = Modifier.testTag("lxr_termux_monitor_switch"),
          )
        }

        FlowRow(
          modifier = Modifier.fillMaxWidth().testTag("lxr_termux_autofix_row"),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Button(
            onClick = { vm.runCommandAutoFixAndRebuild(rebuildAfterFix = false) },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_autofix_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_AMBER_TEXT, contentColor = Color.White),
          ) {
            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Root-Cause Fix", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          }

          OutlinedButton(
            onClick = { vm.runLxrTermuxCommand("ai-fix") },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_ACCENT_TEXT),
            modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_aifix_btn"),
          ) {
            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("AI Repair", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          }

          OutlinedButton(
            onClick = { vm.runNetworkDiagnostics(logToTerminal = true) },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
            modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_doctor_btn"),
          ) {
            Icon(Icons.Filled.NetworkCheck, contentDescription = null, tint = LXR_FROST_GREEN_TEXT, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Net & Env Check", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          }

          if (state.fileBackups.isNotEmpty()) {
            OutlinedButton(
              onClick = { vm.rollbackLastBackup() },
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(1.2.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.6f)),
              colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_AMBER_TEXT),
              modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_rollback_btn"),
            ) {
              Icon(Icons.Filled.Restore, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Rollback", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
            }
          }

          OutlinedButton(
            onClick = { vm.runLxrTermuxCommand("clean") },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
            modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_clean_btn"),
          ) {
            Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Lock Clear", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          }

          OutlinedButton(
            onClick = { vm.runLxrTermuxCommand("pkg check") },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
            colors = lxrNeonOutlinedButtonColors(LXR_FROST_NAVY),
            modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_pkg_check_btn"),
          ) {
            Icon(Icons.Filled.SystemUpdateAlt, contentDescription = null, tint = LXR_FROST_GREEN_TEXT, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("pkg Check", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          }

          OutlinedButton(
            onClick = { vm.runLxrTermuxCommand("clear") },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
            colors = lxrNeonOutlinedButtonColors(LXR_FROST_SUBTEXT),
            modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_clear_btn"),
          ) {
            Text("Clear", color = LXR_FROST_SUBTEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          }

          OutlinedButton(
            onClick = {
              val cmd = TermuxBuildBridge.firstTimeTermuxSetupCommand(slug)
              val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cm?.setPrimaryClip(ClipData.newPlainText("LxR Termux Command", cmd))
              Toast.makeText(ctx, "Termux কমান্ড কপি হয়েছে!", Toast.LENGTH_SHORT).show()
              TermuxBuildBridge.openTermuxApp(ctx)
            },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
            colors = lxrNeonOutlinedButtonColors(LXR_FROST_NAVY),
            modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_open_app_btn"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = LXR_FROST_GREEN_TEXT, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Termux খুলুন", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          }
        }
      }
    }
  }

  // Modal 1: Command History Dialog
  if (state.showTerminalHistoryDialog) {
    Dialog(
      onDismissRequest = { vm.setShowTerminalHistoryDialog(false) },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth(0.92f)
            .lxrNeonGlassDialogFrame(28.dp)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Command History (${state.commandHistory.size})",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          modifier = Modifier.testTag("lxr_termux_history_dialog"),
        )
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (state.commandHistory.isEmpty()) {
            Text("এখনো কোনো কমান্ড চালানো হয়নি।", color = LXR_FROST_SUBTEXT, fontSize = 12.sp)
          } else {
            state.commandHistory.reversed().forEach { pastCmd ->
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .lxrNeonGlassCapsule(selected = false, accentColor = CYBER_GREEN, cornerRadius = 16.dp)
                    .clickable {
                      vm.setShowTerminalHistoryDialog(false)
                      vm.updateLxrTermuxInput(pastCmd)
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "$ $pastCmd",
                  color = LXR_FROST_GREEN_TEXT,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 12.sp,
                  modifier = Modifier.weight(1f),
                )
                TextButton(
                  onClick = {
                    vm.setShowTerminalHistoryDialog(false)
                    vm.runLxrTermuxCommand(pastCmd)
                  },
                ) {
                  Text("Run", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }
              }
            }
          }
        }
        LxrGlossyOutlinedButton(
          text = "বন্ধ করুন",
          onClick = { vm.setShowTerminalHistoryDialog(false) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }

  // Modal 2: Terminal Bell Notifications (Execution Records, Failed Attempts, Network Check)
  if (state.showTerminalNotificationsSheet) {
    Dialog(
      onDismissRequest = { vm.setShowTerminalNotificationsSheet(false) },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth(0.92f)
            .lxrNeonGlassDialogFrame(28.dp)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Terminal Execution & Repair Log",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          modifier = Modifier.testTag("lxr_termux_notifications_dialog"),
        )
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("Repair Status: ${state.repairStatus?.badgeText ?: "IDLE"}", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          state.lastNetworkReport?.let { net ->
            Text("Network Check (${net.failureLayer}): ${net.detailBn}", color = LXR_FROST_NAVY, fontSize = 11.sp)
          }
          if (state.attemptHistory.isEmpty() && state.executionRecords.isEmpty()) {
            Text("এখনো কোনো এক্সিকিউশন বা এরর রেকর্ড জমা হয়নি।", color = LXR_FROST_SUBTEXT, fontSize = 12.sp)
          }
          if (state.attemptHistory.isNotEmpty()) {
            Text("Failed Attempts (${state.attemptHistory.size}):", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            state.attemptHistory.forEach { a ->
              Column(
                modifier = Modifier.fillMaxWidth().lxrFrostedCard(cornerRadius = 12.dp, glowColor = LXR_FROST_RED_TEXT).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text("#${a.attemptNumber} [${a.category.labelEn}] fp=${a.fingerprint}", color = LXR_FROST_RED_TEXT, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp)
                Text("Cause: ${a.rootCause}", color = LXR_FROST_NAVY, fontSize = 11.sp)
                Text("Result: ${a.previousResult}", color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
              }
            }
          }
          if (state.executionRecords.isNotEmpty()) {
            Text("Shell Executions (${state.executionRecords.size}):", color = LXR_FROST_GREEN_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            state.executionRecords.reversed().forEach { rec ->
              Column(
                modifier = Modifier.fillMaxWidth().lxrFrostedCard(cornerRadius = 12.dp, glowColor = LXR_GLOW_BLUE).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text("${rec.command} • Exit=${rec.exitCode} (${rec.durationMs}ms)", color = LXR_FROST_ACCENT_TEXT, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("Status: ${rec.verificationStatus} (${rec.timestampLabel})", color = LXR_FROST_NAVY, fontSize = 10.5.sp)
              }
            }
          }
        }
        LxrGlossyOutlinedButton(
          text = "ঠিক আছে",
          onClick = { vm.setShowTerminalNotificationsSheet(false) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }

  // Modal 3: Quick Edit File Picker (`Edit` chip)
  if (state.showTerminalEditPickerDialog) {
    val files = state.activeProject?.files?.keys?.sorted().orEmpty()
    Dialog(
      onDismissRequest = { vm.setShowTerminalEditPickerDialog(false) },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth(0.92f)
            .lxrNeonGlassDialogFrame(28.dp)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "ফাইল এডিট করুন",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          modifier = Modifier.testTag("lxr_termux_edit_picker_dialog"),
        )
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          files.forEach { filePath ->
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .defaultMinSize(minHeight = 48.dp)
                  .lxrNeonGlassCapsule(selected = false, accentColor = LXR_GLOW_SKY, cornerRadius = 16.dp)
                  .clickable {
                    vm.setShowTerminalEditPickerDialog(false)
                    vm.runLxrTermuxCommand("edit $filePath")
                  }
                  .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(filePath, color = LXR_FROST_NAVY, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp)
            }
          }
        }
        LxrGlossyOutlinedButton(
          text = "বাতিল",
          onClick = { vm.setShowTerminalEditPickerDialog(false) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun PromptWithCursorRow(
  slug: String,
  cursorAlpha: Float,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = "LxR@Termux:~/$slug ",
      color = TERM_GREEN,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
      fontSize = 12.sp,
    )
    Text(
      text = "$ ",
      color = TERM_CYAN,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
      fontSize = 12.sp,
    )
    Box(
      modifier =
        Modifier
          .width(8.dp)
          .height(15.dp)
          .alpha(cursorAlpha)
          .testTag("lxr_termux_cursor")
          .background(Color(0xFFDBEAFE), RoundedCornerShape(1.dp)),
    )
  }
}

@Composable
private fun TerminalFormattedLine(entry: LxrTerminalLine) {
  val text = entry.text
  val lower = text.lowercase()
  if (entry.kind == LxrTerminalLineKind.PROMPT && text.contains(" $ ")) {
    val idx = text.indexOf(" $ ")
    val prefix = text.substring(0, idx + 3)
    val cmdBody = text.substring(idx + 3)
    Text(
      text =
        buildAnnotatedString {
          withStyle(SpanStyle(color = TERM_GREEN, fontWeight = FontWeight.Bold)) { append(prefix) }
          withStyle(SpanStyle(color = Color.White)) { append(cmdBody) }
        },
      fontFamily = FontFamily.Monospace,
      fontSize = 11.5.sp,
      lineHeight = 16.sp,
    )
    return
  }

  val color =
    when {
      entry.kind == LxrTerminalLineKind.ERROR ||
        lower.startsWith("e:") ||
        lower.contains("build failed") ||
        lower.contains("failure:") ||
        lower.startsWith("[blocked]") -> TERM_RED
      entry.kind == LxrTerminalLineKind.SUCCESS ||
        lower.startsWith("[ok]") ||
        lower.contains("verified") -> Color(0xFF4ADE80)
      entry.kind == LxrTerminalLineKind.AUTO_FIX ||
        lower.contains("[patch") ||
        lower.contains("[needs approval]") -> TERM_AMBER
      entry.kind == LxrTerminalLineKind.MONITOR ||
        text.trimStart().startsWith("> Task ") -> TERM_CYAN
      else -> Color(0xFFE2E8F0)
    }

  Text(
    text = text,
    color = color,
    fontFamily = FontFamily.Monospace,
    fontSize = 11.5.sp,
    lineHeight = 16.sp,
    fontWeight = if (color == TERM_RED || color == TERM_CYAN) FontWeight.SemiBold else FontWeight.Normal,
  )
}

@Composable
private fun TerminalQuickChip(
  tag: String,
  label: String,
  icon: ImageVector,
  tint: Color,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .heightIn(min = 48.dp)
        .testTag(tag)
        .clip(RoundedCornerShape(999.dp))
        .background(TERM_CHIP_BG)
        .border(1.dp, Color(0xFF3B82F6).copy(alpha = 0.55f), RoundedCornerShape(999.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
    Text(text = label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
  }
}
