package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.builder.AppBuilderUiState
import com.example.builder.AppBuilderViewModel
import com.example.builder.LxrTerminalLineKind
import com.example.builder.LxrTermuxTerminalEngine
import com.example.builder.TermuxBuildBridge

private val TERMUX_BG_GRADIENT =
  Brush.verticalGradient(listOf(Color(0xFF1A0D36), Color(0xFF120A28), Color(0xFF0A0818)))
private val TERMUX_PANEL_BG = Color(0xFF0B141A)
private val TERMUX_INNER_TERMINAL_BG = Color(0xFF060E12)
private val TERMUX_EMERALD = Color(0xFF22C55E)
private val TERMUX_MINT = Color(0xFF34D399)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LxrTermuxTerminalTab(
  state: AppBuilderUiState,
  vm: AppBuilderViewModel,
) {
  val ctx = LocalContext.current
  val displayLines =
    if (state.terminalLines.isEmpty()) LxrTermuxTerminalEngine.defaultWelcomeLines(state.activeProject)
    else state.terminalLines

  // 1. Screenshot-Aligned Hero Dashboard Container ("TOOL #3 • TERMUX" + 3 Right Feature Cards + Bottom Pill)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("lxr_termux_terminal_root")
        .clip(RoundedCornerShape(18.dp))
        .background(TERMUX_BG_GRADIENT)
        .border(1.4.dp, TERMUX_EMERALD.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val wideLayout = maxWidth >= 520.dp
      if (wideLayout) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.Top,
        ) {
          LxrTermuxHeroCard(
            state = state,
            terminalLines = displayLines,
            modifier = Modifier.weight(1.08f),
          )
          Column(
            modifier = Modifier.weight(0.92f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            LxrTermuxSideActionCards(state = state, vm = vm)
          }
        }
      } else {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          LxrTermuxHeroCard(
            state = state,
            terminalLines = displayLines,
            modifier = Modifier.fillMaxWidth(),
          )
          LxrTermuxSideActionCards(state = state, vm = vm)
        }
      }
    }

    // Bottom Pill Banner matching screenshot footer
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("lxr_termux_bottom_pill")
          .clip(RoundedCornerShape(12.dp))
          .background(TERMUX_PANEL_BG)
          .border(1.2.dp, TERMUX_EMERALD.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "৩. LxR- Termux: ফাইল ম্যানেজ, প্যাকেজ ইনস্টল ও অ্যাপ বিল্ড",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        )
        Text(
          text = "Tool 3 • Termux Mobile Build, Live Monitor & Command Auto-Fix Environment",
          color = TERMUX_MINT,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
        )
      }
      IconButton(
        onClick = { vm.refreshHistoryAndTermux() },
        modifier = Modifier.testTag("lxr_termux_refresh_env_btn"),
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Environment", tint = TERMUX_MINT, modifier = Modifier.size(20.dp))
      }
    }
  }

  // 2. LxR Live Monitoring + Self-Fix Watchdog Card
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("lxr_termux_live_monitor_card")
        .clip(RoundedCornerShape(16.dp))
        .background(Color(0xFF0A1622))
        .border(1.2.dp, if (state.lxrTermuxLiveMonitorEnabled) CYBER_CYAN.copy(alpha = 0.7f) else Color(0xFF334155), RoundedCornerShape(16.dp))
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        Icons.Filled.Verified,
        contentDescription = null,
        tint = if (state.lxrTermuxLiveMonitorEnabled) TERMUX_EMERALD else Color(0xFF94A3B8),
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.width(8.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "LxR Live মনিটরিং ও স্বয়ংক্রিয় কমান্ড ফিক্স",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 13.5.sp,
        )
        Text(
          text =
            if (state.lxrTermuxLiveMonitorEnabled) "সক্রিয় • প্রতিটি অ্যাপ বিল্ড রিয়েল-টাইমে পর্যবেক্ষণ ও ত্রুটি ফিক্স হবে"
            else "বন্ধ আছে — ম্যানুয়াল মোড",
          color = Color(0xFFAAB4D0),
          fontSize = 11.sp,
        )
      }
      Switch(
        checked = state.lxrTermuxLiveMonitorEnabled,
        onCheckedChange = { vm.setLxrLiveMonitoring(it) },
        modifier = Modifier.testTag("lxr_termux_monitor_switch"),
        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = TERMUX_EMERALD),
      )
    }

    val termux = state.termuxStatus
    Text(
      text =
        "Termux: ${if (termux.termuxInstalled) "OK ✓" else "Missing ✗"} • " +
          "RUN_COMMAND: ${if (termux.runCommandPermissionGranted) "ON ✓" else "OFF ⚠"} • " +
          "Auto-Fix প্রচেষ্টা: ${state.autoFixAttempts} • " +
          "প্রজেক্ট: ${state.activeProject?.name ?: "প্রস্তুত"}",
      color = if (termux.termuxInstalled) TERMUX_MINT else CYBER_AMBER,
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
    )
    if (state.lastTerminalAutoFixSummary.isNotBlank()) {
      Text(
        text = "সর্বশেষ ফিক্স: ${state.lastTerminalAutoFixSummary}",
        color = CYBER_AMBER,
        fontSize = 11.sp,
      )
    }
  }

  // 3. Interactive Command Shell + Quick Command Auto-Fix Actions
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("lxr_termux_shell_card")
        .clip(RoundedCornerShape(16.dp))
        .background(TERMUX_PANEL_BG)
        .border(1.2.dp, TERMUX_EMERALD.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Icon(Icons.Filled.Terminal, contentDescription = null, tint = TERMUX_MINT, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text(
        text = "ইন্টারেক্টিভ LxR- Termux শেল কমান্ড",
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 13.5.sp,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = { vm.runLxrTermuxCommand("help") },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_help_btn"),
      ) {
        Text("help", color = TERMUX_MINT, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
      TextButton(
        onClick = { vm.runLxrTermuxCommand("clear") },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_clear_btn"),
      ) {
        Text("clear", color = CYBER_AMBER, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = state.terminalCommandInput,
        onValueChange = { vm.updateLxrTermuxInput(it) },
        label = { Text("কমান্ড লিখুন (যেমন: ls, pkg install, build, fix, cat MainActivity)", fontSize = 11.sp) },
        singleLine = true,
        textStyle = TextStyle(color = TERMUX_MINT, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TERMUX_EMERALD,
            unfocusedBorderColor = Color(0xFF1E3A2F),
            focusedTextColor = TERMUX_MINT,
            unfocusedTextColor = TERMUX_MINT,
            focusedLabelColor = TERMUX_MINT,
            unfocusedLabelColor = Color(0xFF94A3B8),
          ),
        modifier = Modifier.weight(1f).testTag("lxr_termux_cmd_input"),
      )
      Button(
        onClick = {
          val cmdToRun = state.terminalCommandInput.ifBlank { "status" }
          vm.runLxrTermuxCommand(cmdToRun)
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_cmd_run_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = TERMUX_EMERALD, contentColor = Color.Black),
      ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = "Run Command", modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Run", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }

    // Quick Action & Self-Fix Command Row
    FlowRow(
      modifier = Modifier.fillMaxWidth().testTag("lxr_termux_autofix_row"),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = { vm.runCommandAutoFixAndRebuild(rebuildAfterFix = true) },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_autofix_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = CYBER_AMBER, contentColor = Color.Black),
      ) {
        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("🔧 কমান্ড দিয়ে ফিক্স ও বিল্ড", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
      }

      OutlinedButton(
        onClick = { vm.runLxrTermuxCommand("clean") },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_clean_btn"),
      ) {
        Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("Gradle Lock Clear", color = Color.White, fontSize = 11.5.sp)
      }

      OutlinedButton(
        onClick = { vm.runLxrTermuxCommand("pkg check") },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_pkg_check_btn"),
      ) {
        Icon(Icons.Filled.SystemUpdateAlt, contentDescription = null, tint = TERMUX_MINT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("pkg & SDK যাচাই", color = Color.White, fontSize = 11.5.sp)
      }

      OutlinedButton(
        onClick = { vm.runLxrTermuxCommand("ai-fix") },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_aifix_btn"),
      ) {
        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("🤖 AI Deep Fix", color = CYBER_CYAN, fontSize = 11.5.sp)
      }

      OutlinedButton(
        onClick = {
          val cmd = TermuxBuildBridge.firstTimeTermuxSetupCommand(state.activeProject?.slug ?: "lxr_app")
          val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
          cm?.setPrimaryClip(ClipData.newPlainText("LxR Termux Command", cmd))
          Toast.makeText(ctx, "Termux সেটআপ কমান্ড কপি হয়েছে!", Toast.LENGTH_SHORT).show()
          TermuxBuildBridge.openTermuxApp(ctx)
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("lxr_termux_open_app_btn"),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = TERMUX_MINT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("Termux খুলুন", color = Color.White, fontSize = 11.5.sp)
      }
    }
  }
}

@Composable
private fun LxrTermuxHeroCard(
  state: AppBuilderUiState,
  terminalLines: List<com.example.builder.LxrTerminalLine>,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .testTag("lxr_termux_hero_card")
        .clip(RoundedCornerShape(16.dp))
        .background(TERMUX_PANEL_BG)
        .border(1.4.dp, TERMUX_EMERALD.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
        .padding(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Terminal icon box matching screenshot `>_`
    Box(
      modifier =
        Modifier
          .size(60.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xFF04090C))
          .border(1.5.dp, Color(0xFFA7F3D0).copy(alpha = 0.85f), RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.Terminal,
        contentDescription = "LxR Termux Terminal",
        tint = Color.White,
        modifier = Modifier.size(34.dp),
      )
    }

    // Pill badge: TOOL #3 • TERMUX
    Box(
      modifier =
        Modifier
          .clip(RoundedCornerShape(50.dp))
          .background(TERMUX_EMERALD)
          .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
      Text(
        text = "TOOL #3 • LxR-TERMUX",
        color = Color(0xFF03150B),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.sp,
      )
    }

    Text(
      text = "মোবাইলে কমান্ড লাইন পরিবেশ",
      color = Color.White,
      fontWeight = FontWeight.Bold,
      fontSize = 15.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    // Embedded Live Terminal Output Window
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 132.dp, max = 230.dp)
          .testTag("lxr_termux_live_output_box")
          .clip(RoundedCornerShape(12.dp))
          .background(TERMUX_INNER_TERMINAL_BG)
          .border(1.dp, TERMUX_EMERALD.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
          .horizontalScroll(rememberScrollState())
          .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      terminalLines.takeLast(14).forEach { entry ->
        val lineColor =
          when (entry.kind) {
            LxrTerminalLineKind.PROMPT -> Color(0xFF34D399)
            LxrTerminalLineKind.OUTPUT -> Color(0xFFFDE68A)
            LxrTerminalLineKind.MONITOR -> Color(0xFF38BDF8)
            LxrTerminalLineKind.AUTO_FIX -> Color(0xFFFBBF24)
            LxrTerminalLineKind.SUCCESS -> Color(0xFF4ADE80)
            LxrTerminalLineKind.ERROR -> Color(0xFFF87171)
          }
        Text(
          text = entry.text,
          color = lineColor,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          lineHeight = 15.sp,
        )
      }
      if (state.isBuilding || state.isGenerating) {
        Text(
          text = "[LIVE] ${state.termuxStepLabel.ifBlank { "অ্যাপ বিল্ড চলছে..." }}",
          color = CYBER_CYAN,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun LxrTermuxSideActionCards(
  state: AppBuilderUiState,
  vm: AppBuilderViewModel,
) {
  LxrTermuxFeatureCard(
    tag = "lxr_termux_card_files",
    titleBn = "ফাইল ম্যানেজ করা",
    subtitleEn = "Manage Project Files (${state.activeProject?.files?.size ?: 0})",
    icon = Icons.Filled.FolderOpen,
    onClick = { vm.openWorkspaceFileManagerSummary() },
  )
  LxrTermuxFeatureCard(
    tag = "lxr_termux_card_packages",
    titleBn = "প্রয়োজনীয় প্যাকেজ ইনস্টল",
    subtitleEn = "Install Required Packages",
    icon = Icons.Filled.SystemUpdateAlt,
    onClick = { vm.installTermuxRequiredPackages() },
  )
  LxrTermuxFeatureCard(
    tag = "lxr_termux_card_build",
    titleBn = "কোড রান করে অ্যাপ তৈরি",
    subtitleEn = "Compile & Build Final APK",
    icon = Icons.Filled.Build,
    onClick = {
      if (state.activeProject == null) {
        vm.runLxrTermuxCommand("status")
      } else {
        vm.syncAndBuildViaTermux()
      }
    },
  )
}

@Composable
private fun LxrTermuxFeatureCard(
  tag: String,
  titleBn: String,
  subtitleEn: String,
  icon: ImageVector,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .testTag(tag)
        .clip(RoundedCornerShape(14.dp))
        .background(TERMUX_PANEL_BG)
        .border(1.3.dp, TERMUX_EMERALD.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(
        text = titleBn,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
      )
      Text(
        text = subtitleEn,
        color = TERMUX_MINT,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
      )
    }
    Spacer(Modifier.width(8.dp))
    Icon(
      imageVector = icon,
      contentDescription = titleBn,
      tint = TERMUX_MINT,
      modifier = Modifier.size(20.dp),
    )
  }
}
