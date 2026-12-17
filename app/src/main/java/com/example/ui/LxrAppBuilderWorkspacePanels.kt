package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.builder.AppBuilderFileRepository
import com.example.builder.AppBuilderUiState
import com.example.builder.AppBuilderViewModel
import com.example.builder.BuildStatus
import com.example.builder.BuilderConfirmationRequest
import com.example.builder.DevelopmentStage
import com.example.builder.ReplicaPipelineStage
import com.example.builder.TermuxBuildBridge
import com.example.builder.TermuxExecutionState
import com.example.service.LxrSecretRedactor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdeCodeEditorTab(
  state: AppBuilderUiState,
  vm: AppBuilderViewModel,
) {
  val project = state.activeProject
  var showAddFileDialog by remember { mutableStateOf(false) }

  if (project == null || project.files.isEmpty()) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
          .padding(18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(Icons.Filled.Code, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(34.dp))
      Text("এখনো কোনো প্রজেক্ট কোড তৈরি হয়নি", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold)
      Text(
        "প্রথমে ড্যাশবোর্ড থেকে অ্যাপের বিবরণ দিয়ে 'স্বয়ংক্রিয় অ্যাপ তৈরি করুন' চাপুন অথবা History থেকে পুরনো প্রজেক্ট খুলুন।",
        color = LXR_FROST_SUBTEXT,
        fontSize = 12.sp,
      )
    }
    return
  }

  // Requirement Analysis & Architecture Summary Card
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = Color(0xFFA855F7))
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text("📋 Requirement Analysis ও Architecture", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
    Text(project.analysisReport, color = LXR_FROST_NAVY, fontSize = 11.5.sp, lineHeight = 16.sp)
    if (project.architecturePlan.isNotBlank()) {
      Text(project.architecturePlan, color = LXR_FROST_SUBTEXT, fontSize = 11.sp, lineHeight = 15.sp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = { vm.downloadSourceCodeZip() },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_download_source_zip_btn"),
      ) {
        Icon(Icons.Filled.Download, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Source ZIP", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
      OutlinedButton(
        onClick = { vm.backupProjectZip() },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_backup_zip_btn"),
      ) {
        Icon(Icons.Filled.Archive, contentDescription = null, tint = LXR_FROST_PURPLE_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Backup ZIP", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }
  }

  // File Explorer Strip
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("প্রজেক্ট ফাইলসমূহ (${project.files.size})", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
      IconButton(
        onClick = { showAddFileDialog = true },
        modifier = Modifier.size(48.dp).testTag("builder_add_file_btn"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Add File", tint = LXR_FROST_GREEN_TEXT)
      }
      IconButton(
        onClick = { vm.requestDeleteCodeFile(state.selectedFilePath) },
        modifier = Modifier.size(48.dp).testTag("builder_delete_file_btn"),
      ) {
        Icon(Icons.Filled.Delete, contentDescription = "Delete Selected File", tint = LXR_FROST_RED_TEXT)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      project.files.keys.forEach { path ->
        val selected = path == state.selectedFilePath
        val shortName = path.substringAfterLast('/')
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(if (selected) Color(0xFFDBEAFE) else LXR_FROST_CHIP_BG)
              .border(1.2.dp, if (selected) LXR_GLOW_BLUE else LXR_FROST_BLUE, RoundedCornerShape(10.dp))
              .clickable { vm.selectEditorFile(path) }
              .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
          Text(
            text = shortName,
            color = if (selected) LXR_GLOW_BLUE else LXR_FROST_NAVY,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          )
        }
      }
    }

    Text(
      text = "ফাইল পাথ: ${state.selectedFilePath}",
      color = LXR_FROST_SUBTEXT,
      fontSize = 10.5.sp,
      fontFamily = FontFamily.Monospace,
    )

    // Code Editor Surface
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 240.dp, max = 380.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF060913))
          .border(1.dp, CYBER_CYAN.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
          .padding(10.dp),
    ) {
      BasicTextField(
        value = state.editorText,
        onValueChange = { vm.updateEditorText(it) },
        textStyle =
          TextStyle(
            color = Color(0xFFE2E8F0),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            lineHeight = 16.5.sp,
          ),
        cursorBrush = SolidColor(CYBER_CYAN),
        modifier = Modifier.fillMaxWidth().testTag("builder_code_editor_field"),
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = { vm.requestSaveEditedFile() },
        enabled = state.editorModified,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_save_file_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (state.editorModified) "Save Code (অনুমতিসহ)" else "Saved ✓", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
      OutlinedButton(
        onClick = { vm.runCodeSecurityScan() },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
        modifier = Modifier.heightIn(min = 48.dp).testTag("builder_security_scan_btn"),
      ) {
        Icon(Icons.Filled.Security, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Security Scan", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
      }
    }
  }

  // Static Security & Code Quality Report
  state.securityAudit?.let { audit ->
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("builder_security_audit_card")
          .lxrFrostedCard(cornerRadius = 16.dp, glowColor = if (audit.score >= 80) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT)
          .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text("🛡️ কোড নিরাপত্তা ও মান যাচাই (${audit.score}/100)", color = if (audit.score >= 80) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      Text(audit.summaryBn, color = LXR_FROST_NAVY, fontSize = 11.5.sp)
      audit.findings.take(4).forEach { f ->
        Text("• [${f.severity}] ${f.filePath}: ${f.messageBn}", color = LXR_FROST_RED_TEXT, fontSize = 11.sp)
      }
    }
  }

  // GitHub Open-Source Project Search & Integration
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 16.dp, glowColor = LXR_GLOW_BLUE)
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("🐙 GitHub Open-Source Search & Integration", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = state.githubSearchQuery,
        onValueChange = { vm.updateGitHubSearchQuery(it) },
        label = { Text("GitHub রিপো বা লাইব্রেরি খুঁজুন", fontSize = 11.sp) },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("builder_github_search_input"),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = LXR_GLOW_BLUE,
          unfocusedBorderColor = LXR_FROST_BLUE,
          focusedTextColor = LXR_FROST_NAVY,
          unfocusedTextColor = LXR_FROST_NAVY,
          focusedContainerColor = Color.White,
          unfocusedContainerColor = Color(0xFFF8FBFF),
          focusedLabelColor = LXR_FROST_ACCENT_TEXT,
          unfocusedLabelColor = LXR_FROST_SUBTEXT,
        ),
      )
      Button(
        onClick = { vm.searchGitHubOpenSourceProjects() },
        enabled = !state.githubSearchLoading,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("builder_github_search_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.Search, contentDescription = "Search GitHub", modifier = Modifier.size(18.dp))
      }
    }
    if (state.githubSearchStatusBn.isNotBlank()) {
      Text(state.githubSearchStatusBn, color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
    }
    state.githubSearchResults.forEach { repoItem ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(LXR_FROST_INNER_CARD_BRUSH)
          .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
          .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("${repoItem.fullName} (★${repoItem.stars})", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          Text("${repoItem.language} • ${repoItem.licenseName} — ${repoItem.description.take(70)}", color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
        }
        Spacer(Modifier.width(6.dp))
        OutlinedButton(
          onClick = { vm.integrateGitHubRepoIntoProject(repoItem) },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.2.dp, LXR_FROST_GREEN_TEXT),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_GREEN_TEXT),
          modifier = Modifier.heightIn(min = 40.dp),
        ) {
          Text("যুক্ত করুন", color = LXR_FROST_GREEN_TEXT, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
        }
      }
    }
  }

  if (showAddFileDialog) {
    AddCodeFileDialog(
      onDismiss = { showAddFileDialog = false },
      onAdd = { path ->
        showAddFileDialog = false
        vm.addCustomCodeFile(path)
      },
    )
  }
}

@Composable
fun IdeBuildAndTermuxTab(
  state: AppBuilderUiState,
  vm: AppBuilderViewModel,
) {
  val ctx = LocalContext.current
  val termuxPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      vm.refreshHistoryAndTermux()
    }
  val safTreeLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      vm.onSafTreeGranted(uri)
    }

  // 1. Progress Bar & Stage Status Card
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Filled.Build, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
      Text(
        text = state.activeProject?.buildStatus?.labelBn ?: BuildStatus.IDLE.labelBn,
        color = LXR_FROST_NAVY,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = "${(state.pipelineProgress * 100).toInt()}%",
        color = LXR_FROST_ACCENT_TEXT,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 12.5.sp,
      )
    }

    LinearProgressIndicator(
      progress = { state.pipelineProgress.coerceIn(0f, 1f) },
      modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)).testTag("builder_progress_bar"),
      color = LXR_GLOW_BLUE,
      trackColor = LXR_FROST_ICE,
    )

    state.currentStage?.let { stage ->
      Text(
        text = "চলমান ধাপ (${stage.stepNumber}/10): ${stage.titleBn}",
        color = LXR_FROST_GREEN_TEXT,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
      )
    }
    if (state.termuxStepLabel.isNotBlank()) {
      Text(
        text = "Termux লাইভ অবস্থা: ${state.termuxStepLabel}",
        color = LXR_FROST_ACCENT_TEXT,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
      )
    }
  }

  // 1.2 Replica 11-Stage Pipeline Tracker Strip (Recon..Deploy with Deploy Approval Gate)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("builder_replica_stage_strip")
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = Color(0xFFA855F7))
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(
        text = "Replica 11-Stage Pipeline (${state.replicaStage.stepNumber}/11: ${state.replicaStage.titleEn})",
        color = LXR_FROST_ACCENT_TEXT,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = state.replicaStage.titleBn,
        color = LXR_FROST_NAVY,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ReplicaPipelineStage.entries.forEach { st ->
        val done = st in state.completedReplicaStages
        val active = st == state.replicaStage
        val bg =
          when {
            done -> Color(0xFFE7FFF4)
            active -> Color(0xFFDFF2FF)
            else -> LXR_FROST_CHIP_BG
          }
        val borderCol =
          when {
            done -> LXR_FROST_GREEN_TEXT
            active -> LXR_GLOW_BLUE
            st.requiresApproval -> LXR_FROST_AMBER_TEXT.copy(alpha = 0.7f)
            else -> LXR_FROST_BLUE
          }
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(bg)
              .border(1.dp, borderCol, RoundedCornerShape(8.dp))
              .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
          Text(
            text = "${st.stepNumber}.${st.titleEn}${if (done) " ✓" else ""}",
            color = if (done) LXR_FROST_GREEN_TEXT else if (active) LXR_GLOW_BLUE else LXR_FROST_NAVY,
            fontSize = 10.sp,
            fontWeight = if (active || done) FontWeight.Bold else FontWeight.Medium,
          )
        }
      }
    }
    if (state.activeProject != null) {
      OutlinedButton(
        onClick = { vm.requestDeployProject() },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_AMBER_TEXT),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("builder_deploy_approval_btn"),
      ) {
        Icon(Icons.Filled.InstallMobile, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Stage 11 Deploy / Install (অনুমতিসহ)", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
      }
    }
  }

  // 1.5 Interactive Live Preview Card visible right inside Build tab too
  LxrLiveAppPreviewCard(
    appName = state.activeProject?.name ?: state.projectName,
    description = state.activeProject?.description ?: state.appDescription,
    category = state.activeProject?.category ?: state.category,
    designTheme = state.activeProject?.designTheme ?: state.designTheme,
    isBuilding = state.isBuilding || state.isGenerating,
    stepLabel = state.termuxStepLabel,
  )

  // 2. Termux Free Build Integration Card
  val termux = state.termuxStatus
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("builder_termux_card")
        .lxrFrostedCard(
          cornerRadius = 18.dp,
          glowColor = if (termux.termuxInstalled && termux.runCommandPermissionGranted) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT,
        )
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Filled.Terminal, contentDescription = null, tint = LXR_FROST_GREEN_TEXT, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
      Text("Termux ও ফ্রি ওপেন-সোর্স বিল্ড সিস্টেম", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
      IconButton(onClick = { vm.refreshHistoryAndTermux() }, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Termux Status", tint = LXR_FROST_ACCENT_TEXT)
      }
    }

    Text(
      text =
        "Termux: ${if (termux.termuxInstalled) "ইনস্টল আছে ✓" else "পাওয়া যায়নি ✗"} • " +
          "RUN_COMMAND: ${if (termux.runCommandPermissionGranted) "চালু ✓" else "বন্ধ ⚠"} • " +
          "Download এক্সেস: ${termux.safFolderLabel.ifBlank { "চেকিং..." }}",
      color = if (termux.termuxInstalled && termux.runCommandPermissionGranted) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.Bold,
    )
    Text(termux.setupSummaryBn, color = LXR_FROST_SUBTEXT, fontSize = 11.5.sp)
    val tel = state.termuxTelemetry
    val telStateColor =
      when (tel.state) {
        TermuxExecutionState.SUCCEEDED -> LXR_FROST_GREEN_TEXT
        TermuxExecutionState.FAILED, TermuxExecutionState.CANCELLED -> LXR_FROST_RED_TEXT
        TermuxExecutionState.RUNNING, TermuxExecutionState.QUEUED -> LXR_FROST_ACCENT_TEXT
        TermuxExecutionState.IDLE -> LXR_FROST_SUBTEXT
      }
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("builder_termux_telemetry_box")
          .clip(RoundedCornerShape(12.dp))
          .background(LXR_FROST_INNER_CARD_BRUSH)
          .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
          .padding(9.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Execution State: ${tel.state.labelBn}", color = telStateColor, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text("Exit: ${tel.exitCode?.toString() ?: "—"} • ${tel.outputMode}", color = LXR_FROST_NAVY, fontSize = 10.sp)
      }
      Text("Working Dir: ${tel.workingDir}", color = LXR_FROST_SUBTEXT, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
      Text("Variant: ${tel.apkVariantLabel} • Changed: ${tel.changedFilesSummary}", color = LXR_FROST_ACCENT_TEXT, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
      if (tel.startedAtLabel.isNotBlank()) {
        Text("Started: ${tel.startedAtLabel}${if (tel.finishedAtLabel.isNotBlank()) " • Finished: ${tel.finishedAtLabel}" else ""}", color = LXR_FROST_SUBTEXT, fontSize = 10.sp)
      }
    }
    if (termux.sharedDownloadDirPath.isNotBlank()) {
      Text(
        text = "Shared Download Folder:\n${termux.sharedDownloadDirPath}",
        color = LXR_FROST_SUBTEXT,
        fontSize = 10.5.sp,
        fontFamily = FontFamily.Monospace,
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      if (!termux.runCommandPermissionGranted) {
        OutlinedButton(
          onClick = { termuxPermLauncher.launch(TermuxBuildBridge.TERMUX_RUN_COMMAND_PERMISSION) },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.2.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_AMBER_TEXT),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
          Text("Termux অনুমতি দিন", color = LXR_FROST_AMBER_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
      }
      if (!termux.hasSafAccess) {
        OutlinedButton(
          onClick = {
            runCatching {
              val initialUri =
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                  android.net.Uri.parse(
                    "content://com.android.externalstorage.documents/document/primary%3ADownload"
                  )
                } else {
                  null
                }
              safTreeLauncher.launch(initialUri)
            }
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_ACCENT_TEXT),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_grant_saf_btn"),
        ) {
          Text("Download এক্সেস", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
      }
      OutlinedButton(
        onClick = {
          val slug = state.activeProject?.slug ?: "amar_calculator"
          val cmd = TermuxBuildBridge.firstTimeTermuxSetupCommand(slug)
          val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
          cm?.setPrimaryClip(ClipData.newPlainText("Termux Setup", cmd))
          Toast.makeText(ctx, "Termux সেটআপ ও বিল্ড কমান্ড কপি হয়েছে!", Toast.LENGTH_SHORT).show()
          TermuxBuildBridge.openTermuxApp(ctx)
        },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_copy_termux_cmd_btn"),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text("কমান্ড কপি ও Termux", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = { vm.syncAndBuildViaTermux() },
        enabled = state.activeProject != null && !state.isBuilding && !state.isGenerating,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_run_termux_build_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (state.isBuilding) "বিল্ড চলছে..." else "Termux-এ APK Build", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
      OutlinedButton(
        onClick = {
          Toast.makeText(ctx, "APK ও Termux বিল্ড লগ যাচাই শুরু হয়েছে...", Toast.LENGTH_SHORT).show()
          vm.verifyAndFinalizeSharedBuild()
        },
        enabled = state.activeProject != null && !state.isVerifyingApk,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_verify_apk_btn"),
      ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = LXR_FROST_GREEN_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(if (state.isVerifyingApk) "যাচাই চলছে..." else "APK ও লগ যাচাই", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }

    var directTermuxCmd by remember {
      mutableStateOf(com.example.service.LxrDownloadStorage.termuxSyncDirectoriesCommand())
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = directTermuxCmd,
        onValueChange = { directTermuxCmd = it },
        label = { Text("Direct Termux Command", fontSize = 11.sp) },
        singleLine = true,
        textStyle = TextStyle(color = LXR_FROST_NAVY, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = LXR_GLOW_BLUE,
            unfocusedBorderColor = LXR_FROST_BLUE,
            focusedTextColor = LXR_FROST_NAVY,
            unfocusedTextColor = LXR_FROST_NAVY,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color(0xFFF8FBFF),
            focusedLabelColor = LXR_FROST_ACCENT_TEXT,
            unfocusedLabelColor = LXR_FROST_SUBTEXT,
          ),
        modifier = Modifier.weight(1f).testTag("builder_direct_termux_cmd_input"),
      )
      Button(
        onClick = { vm.runDirectTermuxCommand(directTermuxCmd) },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("builder_run_direct_termux_cmd_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
      ) {
        Text("Run", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }
  }

  // 3. Error Panel + 11-Status Root-Cause & Rollback Engine
  state.errorDiagnosis?.let { diag ->
    val statusBadgeColor =
      when (diag.repairStatus) {
        com.example.builder.RepairLifecycleStatus.VERIFIED -> LXR_FROST_GREEN_TEXT
        com.example.builder.RepairLifecycleStatus.PATCH_PREPARED,
        com.example.builder.RepairLifecycleStatus.VALIDATING,
        com.example.builder.RepairLifecycleStatus.REBUILDING -> LXR_FROST_ACCENT_TEXT
        com.example.builder.RepairLifecycleStatus.NEEDS_APPROVAL,
        com.example.builder.RepairLifecycleStatus.ROOT_CAUSE_FOUND,
        com.example.builder.RepairLifecycleStatus.FIXING -> LXR_FROST_AMBER_TEXT
        com.example.builder.RepairLifecycleStatus.BLOCKED,
        com.example.builder.RepairLifecycleStatus.FAILED -> LXR_FROST_RED_TEXT
        else -> LXR_FROST_ACCENT_TEXT
      }
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("builder_error_panel")
          .lxrAnimatedGlowBorder(
            cornerRadiusDp = 16.dp,
            colors = listOf(statusBadgeColor, LXR_FROST_AMBER_TEXT, LXR_FROST_RED_TEXT),
            strokeWidthDp = 1.4.dp,
          )
          .clip(RoundedCornerShape(16.dp))
          .background(Brush.verticalGradient(listOf(Color(0xFFFFF5F6), Color(0xFFFEE2E2))))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = statusBadgeColor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
          text = "Error Diagnosis (প্রচেষ্টা ${diag.attemptCount})",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.5.sp,
          modifier = Modifier.weight(1f),
        )
        Box(
          modifier =
            Modifier
              .testTag("builder_repair_status_badge")
              .clip(RoundedCornerShape(999.dp))
              .background(Color.White)
              .border(1.2.dp, statusBadgeColor, RoundedCornerShape(999.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
            text = diag.repairStatus.badgeText,
            color = statusBadgeColor,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 10.sp,
          )
        }
      }

      Text(
        text = "ক্যাটাগরি: ${diag.errorCategory.labelEn}${if (diag.errorFingerprint.isNotBlank()) " • FP: ${diag.errorFingerprint}" else ""}",
        color = LXR_FROST_ACCENT_TEXT,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
      )
      Text("কারণ: ${diag.rootCauseBn}", color = LXR_FROST_RED_TEXT, fontSize = 12.sp, fontWeight = FontWeight.Bold)
      Text("সমাধান: ${diag.suggestedFixBn}", color = LXR_FROST_NAVY, fontSize = 11.5.sp)

      if (!diag.affectedFile.isNullOrBlank()) {
        val lineStr = if (diag.lineNumber != null) ":${diag.lineNumber}" else ""
        Text(
          text = "ফাইল: ${diag.affectedFile}$lineStr",
          color = LXR_FROST_AMBER_TEXT,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          fontFamily = FontFamily.Monospace,
        )
      }

      if (diag.networkReportSummary.isNotBlank()) {
        Text(
          text = "নেটওয়ার্ক স্তর পরীক্ষা: ${diag.networkReportSummary}",
          color = LXR_FROST_ACCENT_TEXT,
          fontSize = 11.sp,
        )
      }

      if (diag.patchDiffPreview.isNotBlank()) {
        Text(
          text = diag.patchDiffPreview,
          color = Color(0xFF86EFAC),
          fontSize = 10.sp,
          fontFamily = FontFamily.Monospace,
          modifier =
            Modifier
              .fillMaxWidth()
              .testTag("builder_patch_diff_box")
              .background(Color(0xFF071A12), RoundedCornerShape(8.dp))
              .padding(8.dp),
        )
      }

      Text(
        text = diag.rawLogSnippet,
        color = Color(0xFFFDA4AF),
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        modifier =
          Modifier
            .fillMaxWidth()
            .background(Color(0xFF14040A), RoundedCornerShape(8.dp))
            .padding(8.dp),
      )

      if (diag.autoFixApplied && diag.repairStatus != com.example.builder.RepairLifecycleStatus.BLOCKED && !diag.isRepeatedSameError) {
        Button(
          onClick = { vm.syncAndBuildViaTermux() },
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("builder_retry_autofix_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_AMBER_TEXT, contentColor = Color.White),
        ) {
          Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("যাচাইকৃত প্যাচ প্রয়োগ হয়েছে — পুনরায় Build দিন", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = {
            Toast.makeText(ctx, "Root-Cause পরিদর্শন ও AI রিপিয়ার চলছে...", Toast.LENGTH_SHORT).show()
            vm.requestAiAutoRepair(rebuildAfterFix = false)
          },
          enabled = diag.repairStatus != com.example.builder.RepairLifecycleStatus.BLOCKED,
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_ACCENT_TEXT),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_ai_autofix_btn"),
        ) {
          Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(5.dp))
          Text("AI Root-Cause Fix", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
        }

        OutlinedButton(
          onClick = { vm.runNetworkDiagnostics(logToTerminal = false) },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.2.dp, LXR_FROST_BLUE),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_network_diag_btn"),
        ) {
          Text("Net & Repo Check", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
        }
      }

      if (state.fileBackups.isNotEmpty()) {
        OutlinedButton(
          onClick = { vm.rollbackLastBackup() },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.2.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_AMBER_TEXT),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("builder_rollback_patch_btn"),
        ) {
          Text("↩ পূর্বের ফাইল ব্যাকআপে Rollback করুন (${state.fileBackups.last().filePath})", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
        }
      }
    }
  }

  // 4. APK Result Card
  val apk = state.activeProject?.apkResult
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("builder_apk_result_card")
        .lxrAnimatedGlowBorder(
          cornerRadiusDp = 16.dp,
          colors = if (apk?.exists == true) listOf(LXR_FROST_GREEN_TEXT, LXR_GLOW_SKY) else listOf(LXR_GLOW_BLUE, Color(0xFFA855F7)),
          strokeWidthDp = 1.4.dp,
        )
        .shadow(8.dp, RoundedCornerShape(16.dp), spotColor = LXR_GLOW_SKY.copy(alpha = 0.25f))
        .clip(RoundedCornerShape(16.dp))
        .background(
          if (apk?.exists == true) Brush.verticalGradient(listOf(Color(0xFFEDFFF6), Color(0xFFD8FCEE)))
          else LXR_FROST_CARD_BRUSH
        )
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Filled.Android, contentDescription = null, tint = if (apk?.exists == true) LXR_FROST_GREEN_TEXT else LXR_FROST_SUBTEXT, modifier = Modifier.size(22.dp))
      Spacer(Modifier.width(8.dp))
      Text("APK Result Card", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
      Text(
        text =
          when {
            state.isVerifyingApk -> "যাচাই চলছে..."
            apk?.exists == true -> "Verified APK ✓"
            state.isBuilding -> "বিল্ড চলছে..."
            else -> "প্রস্তুত / অপেক্ষমান"
          },
        color = if (apk?.exists == true) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
      )
    }

    if (state.isVerifyingApk || state.apkVerifySummaryBn.isNotBlank()) {
      val inlineBg =
        when {
          state.isVerifyingApk -> Color(0xFFE0F2FE)
          apk?.exists == true -> Color(0xFFD1FAE5)
          else -> LXR_FROST_CHIP_BG
        }
      val inlineColor =
        when {
          state.isVerifyingApk -> LXR_FROST_ACCENT_TEXT
          apk?.exists == true -> LXR_FROST_GREEN_TEXT
          else -> LXR_FROST_AMBER_TEXT
        }
      Text(
        text = if (state.isVerifyingApk) "⏳ APK ও বিল্ড লগ যাচাই চলছে..." else state.apkVerifySummaryBn,
        color = inlineColor,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("builder_apk_verify_inline_status")
            .clip(RoundedCornerShape(10.dp))
            .background(inlineBg)
            .border(1.dp, inlineColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
      )
    }

    if (apk != null && apk.exists) {
      val kb = (apk.sizeBytes / 1024.0)
      val sizeLabel = if (kb >= 1024) String.format("%.2f MB", kb / 1024.0) else String.format("%.1f KB", kb)
      Text(
        text = "ফাইল: ${apk.apkFileName} ($sizeLabel) • মোড: ${apk.buildMode.labelBn}\nডাউনলোড পাথ: ${apk.downloadExportPath}",
        color = LXR_FROST_GREEN_TEXT,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = { vm.downloadApkToPublicFolder() },
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_download_apk_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Download APK", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Button(
          onClick = {
            val err = vm.installBuiltApk()
            if (err != null) Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
          },
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("builder_install_apk_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
        ) {
          Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Install APK", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }
    } else {
      val activeSlug = state.activeProject?.slug ?: "myapp"
      Text(
        text =
          if (state.isBuilding) "Termux-এ এখন APK কম্পাইল হচ্ছে... বিল্ড শেষ হওয়ামাত্র এখানে APK সাইজ, Download ও Install বাটন সক্রিয় হয়ে যাবে।"
          else "ফোল্ডার: Downloads/LXR-AppBuilder/$activeSlug/\nTermux-এ 'Termux-এ APK Build' চালালে বা শেষ হলে 'APK ও লগ যাচাই' চাপলে এখানে Download ও Install বাটন সক্রিয় হবে।",
        color = LXR_FROST_SUBTEXT,
        fontSize = 11.5.sp,
      )
    }
  }

  // 5. Build Console Log
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("builder_console_card")
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(
        text = "🖥 Build Console (${state.consoleLogs.size} lines)",
        color = LXR_FROST_NAVY,
        fontWeight = FontWeight.Bold,
        fontSize = 12.5.sp,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = { vm.verifyAndFinalizeSharedBuild() },
        enabled = state.activeProject != null,
      ) {
        Text("Refresh Log", color = LXR_FROST_GREEN_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
      TextButton(onClick = { vm.clearConsoleLogs() }) {
        Text("Clear", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
    }
    val logText =
      if (state.consoleLogs.isEmpty()) "প্রস্তুত — কোনো বিল্ড লগ এখনো তৈরি হয়নি।"
      else LxrSecretRedactor.redactSecrets(state.consoleLogs.joinToString("\n"))
    Text(
      text = logText,
      color = Color(0xFFCBD5E1),
      fontSize = 10.5.sp,
      fontFamily = FontFamily.Monospace,
      lineHeight = 15.sp,
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF060B18))
          .border(1.dp, LXR_FROST_BLUE.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
          .padding(10.dp),
    )
  }
}

@Composable
fun BuilderConfirmationDialog(
  request: BuilderConfirmationRequest,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = CYBER_SURFACE,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(request.title, color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 16.sp)
      }
    },
    text = {
      Text(request.message, color = LXR_FROST_SUBTEXT, fontSize = 13.sp, lineHeight = 18.sp)
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        modifier = Modifier.testTag("builder_confirm_action_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_RED_TEXT, contentColor = Color.White),
      ) {
        Text("অনুমতি দিন", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("বাতিল", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold)
      }
    },
  )
}

@Composable
private fun AddCodeFileDialog(
  onDismiss: () -> Unit,
  onAdd: (String) -> Unit,
) {
  var path by remember { mutableStateOf("app/src/main/java/com/lxr/Helper.kt") }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = CYBER_SURFACE,
    title = { Text("নতুন ফাইল তৈরি করুন", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
    text = {
      OutlinedTextField(
        value = path,
        onValueChange = { path = it },
        label = { Text("ফাইল পাথ") },
        singleLine = true,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = LXR_FROST_NAVY,
            unfocusedTextColor = LXR_FROST_NAVY,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color(0xFFF8FBFF),
            focusedBorderColor = LXR_GLOW_BLUE,
            unfocusedBorderColor = LXR_FROST_BLUE,
            focusedLabelColor = LXR_FROST_ACCENT_TEXT,
            unfocusedLabelColor = LXR_FROST_SUBTEXT,
          ),
      )
    },
    confirmButton = {
      Button(
        onClick = { onAdd(path) },
        colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
      ) { Text("যোগ করুন", fontWeight = FontWeight.Bold) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("বাতিল", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold) }
    },
  )
}
