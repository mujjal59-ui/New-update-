package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.skills.BackendConnectorConfig
import com.example.skills.LxrCybersecurityAuditEngine
import com.example.skills.LxrDiagramDesignEngine
import com.example.skills.LxrHarnessEngine
import com.example.skills.LxrMasterSkillOrchestrator
import com.example.skills.LxrSecurityApprovalGuard
import com.example.skills.SkillLifecycleState
import com.example.skills.SkillModuleId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Integrated inside the existing ExtraLogicAgentsPage (ZERO duplicate screens).
 * Displays live status, backend config, self-tests, HTML+SVG diagram export,
 * authorized defensive security audit, and Harness execution history.
 */
@Composable
fun LxrSevenSkillsHubPanel() {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val statuses by LxrMasterSkillOrchestrator.statuses.collectAsState()
  val diagnosticSummary by LxrMasterSkillOrchestrator.lastDiagnosticSummary.collectAsState()

  var isRunningDiag by remember { mutableStateOf(false) }
  var showBackendConfig by remember { mutableStateOf(false) }
  var showAuditConfirmDialog by remember { mutableStateOf(false) }
  var actionOutput by remember { mutableStateOf("") }
  var historyTick by remember { mutableIntStateOf(0) }

  val initialCfg = remember { LxrMasterSkillOrchestrator.loadBackendConfig(ctx) }
  var buUrl by remember { mutableStateOf(initialCfg.browserUseUrl) }
  var buKey by remember { mutableStateOf(initialCfg.browserUseApiKey) }
  var amUrl by remember { mutableStateOf(initialCfg.agentMemoryUrl) }
  var amKey by remember { mutableStateOf(initialCfg.agentMemoryApiKey) }
  var ovUrl by remember { mutableStateOf(initialCfg.openVikingUrl) }
  var ovKey by remember { mutableStateOf(initialCfg.openVikingApiKey) }

  val harnessHistory = remember(historyTick, isRunningDiag) { LxrHarnessEngine.recentHistory(ctx, 8) }
  val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("seven_skills_hub_panel")
        .lxrFrostedCard(cornerRadius = 20.dp, glowColor = CYBER_CYAN)
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Icon(Icons.Filled.Extension, contentDescription = "Seven GitHub Skills Hub", tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
      Column(Modifier.weight(1f)) {
        Text("৭টি GitHub Agent Skills ও Harness Hub (v2.70.6)", color = lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
        Text(diagnosticSummary, color = lxrAccentInk(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      }
    }

    // Primary Actions Row 1
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      LxrGlossyPillButton(
        text = if (isRunningDiag) "পরীক্ষা চলছে..." else "Run Self-Tests",
        onClick = {
          if (!isRunningDiag) {
            isRunningDiag = true
            scope.launch {
              withContext(Dispatchers.IO) { LxrMasterSkillOrchestrator.runDiagnosticsAndSelfTests(ctx) }
              isRunningDiag = false
              historyTick++
            }
          }
        },
        modifier = Modifier.weight(1f).testTag("seven_skills_run_tests_btn"),
        colors = listOf(Color(0xFF0284C7), Color(0xFF0369A1)),
        leadingContent = {
          Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        },
      )
      LxrGlossyOutlinedButton(
        text = if (showBackendConfig) "Hide APIs" else "Remote APIs",
        onClick = { showBackendConfig = !showBackendConfig },
        modifier = Modifier.testTag("seven_skills_toggle_config_btn"),
        accentColor = LXR_FROST_ACCENT_TEXT,
        leadingContent = {
          Icon(Icons.Filled.SettingsEthernet, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
        },
      )
    }

    // Primary Actions Row 2 (Diagram Export + Authorized Security Audit + Clear History)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      LxrGlossyOutlinedButton(
        text = "Export Diagram",
        onClick = {
          scope.launch {
            val exported =
              withContext(Dispatchers.IO) {
                val diag = LxrDiagramDesignEngine.generateLxrDiagram(LxrDiagramDesignEngine.DiagramType.ARCHITECTURE)
                LxrDiagramDesignEngine.exportDiagram(ctx, diag)
              }
            actionOutput =
              if (exported.exportVerified && exported.exportedPath != null) {
                "ডায়াগ্রাম সফলভাবে সেভ হয়েছে (${exported.nodeCount} nodes, ${exported.edgeCount} edges):\n${exported.exportedPath}"
              } else {
                "ডায়াগ্রাম জেনারেট হয়েছে কিন্তু ফাইল সেভ যাচাই করা যায়নি।"
              }
          }
        },
        modifier = Modifier.weight(1f).testTag("seven_skills_export_diagram_btn"),
        accentColor = LXR_FROST_ACCENT_TEXT,
        leadingContent = {
          Icon(Icons.Filled.AccountTree, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
        },
      )
      LxrGlossyOutlinedButton(
        text = "Security Audit",
        onClick = { showAuditConfirmDialog = true },
        modifier = Modifier.weight(1f).testTag("seven_skills_security_audit_btn"),
        accentColor = LXR_FROST_AMBER_TEXT,
        leadingContent = {
          Icon(Icons.Filled.Security, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
        },
      )
    }

    // Real Internal Runtime + 22-Agent + App Quality Gate Audit (v2.70.6)
    LxrGlossyOutlinedButton(
      text = if (isRunningDiag) "সিস্টেম অডিট চলছে..." else "Run Internal Runtime & 22-Agent Audit",
      onClick = {
        if (!isRunningDiag) {
          isRunningDiag = true
          scope.launch {
            val report =
              withContext(Dispatchers.IO) {
                com.example.skills.LxrSystemAndAgentAuditEngine.runFullSystemAudit(
                  ctx = ctx,
                  activeProject = com.example.builder.AppBuilderRuntimeBridge.snapshot.value.activeProject,
                  securityAuditApproved = false,
                )
              }
            actionOutput = report.summaryText
            isRunningDiag = false
          }
        }
      },
      modifier = Modifier.fillMaxWidth().testTag("seven_skills_system_audit_btn"),
      accentColor = LXR_FROST_ACCENT_TEXT,
      leadingContent = {
        Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
      },
    )

    if (showBackendConfig) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("seven_skills_backend_config_box")
            .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(14.dp))
            .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("ঐচ্ছিক Remote HTTPS ব্যাকএন্ড কনফিগারেশন (কোনো কী হার্ডকোড নয়)", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
        OutlinedTextField(
          value = buUrl,
          onValueChange = { buUrl = it },
          label = { Text("Browser Use HTTPS URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("backend_browser_use_url"),
          colors = lxrNeonTextFieldColors(),
        )
        OutlinedTextField(
          value = buKey,
          onValueChange = { buKey = it },
          label = { Text("Browser Use Bearer Key") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth().testTag("backend_browser_use_key"),
          colors = lxrNeonTextFieldColors(),
        )
        OutlinedTextField(
          value = amUrl,
          onValueChange = { amUrl = it },
          label = { Text("AgentMemory HTTPS URL (:3111)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("backend_agent_memory_url"),
          colors = lxrNeonTextFieldColors(),
        )
        OutlinedTextField(
          value = amKey,
          onValueChange = { amKey = it },
          label = { Text("AgentMemory Bearer Key") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth().testTag("backend_agent_memory_key"),
          colors = lxrNeonTextFieldColors(),
        )
        OutlinedTextField(
          value = ovUrl,
          onValueChange = { ovUrl = it },
          label = { Text("OpenViking HTTPS URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("backend_open_viking_url"),
          colors = lxrNeonTextFieldColors(),
        )
        OutlinedTextField(
          value = ovKey,
          onValueChange = { ovKey = it },
          label = { Text("OpenViking Bearer Key") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth().testTag("backend_open_viking_key"),
          colors = lxrNeonTextFieldColors(),
        )
        LxrGlossyPillButton(
          text = "Save HTTPS Endpoints",
          onClick = {
            val urls = listOf(buUrl, amUrl, ovUrl).filter { it.isNotBlank() }
            val invalid = urls.firstOrNull { !LxrSecurityApprovalGuard.isValidBackendUrl(it) }
            if (invalid != null) {
              actionOutput = "অবৈধ URL প্রত্যাখ্যাত: কেবল HTTPS ব্যাকএন্ড অনুমোদিত।"
            } else {
              LxrMasterSkillOrchestrator.saveBackendConfig(
                ctx,
                BackendConnectorConfig(buUrl, buKey, amUrl, amKey, ovUrl, ovKey),
              )
              actionOutput = "রিমোট ব্যাকএন্ড কনফিগারেশন নিরাপদে সংরক্ষিত হয়েছে। এখন Run Self-Tests চাপুন।"
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("seven_skills_save_config_btn"),
          colors = listOf(Color(0xFF059669), Color(0xFF047857)),
        )
      }
    }

    if (actionOutput.isNotBlank()) {
      Text(
        actionOutput,
        color = LXR_FROST_NAVY,
        fontSize = 11.sp,
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("seven_skills_action_output")
            .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(12.dp))
            .border(1.dp, LXR_FROST_BLUE.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(10.dp),
      )
    }

    // All 7 Module Cards with Honest Lifecycle Status
    SkillModuleId.entries.forEach { id ->
      val st = statuses[id]
      val state = st?.lifecycleState ?: SkillLifecycleState.NOT_INSTALLED
      val stateColor =
        when (state) {
          SkillLifecycleState.VERIFIED, SkillLifecycleState.CONNECTED -> LXR_FROST_GREEN_TEXT
          SkillLifecycleState.FAILED -> Color(0xFFDC2626)
          SkillLifecycleState.CONFIGURED -> LXR_FROST_ACCENT_TEXT
          else -> LXR_FROST_AMBER_TEXT
        }
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("skill_module_card_${id.name}")
            .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(14.dp))
            .border(1.dp, stateColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text(id.displayName, color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
          Text(state.label, color = stateColor, fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp)
        }
        Text("${id.repoSlug} • ${id.license}", color = LXR_FROST_SUBTEXT, fontSize = 10.sp)
        Text(
          "Backend: ${if (id.requiresExternalBackend) "Required (Remote HTTPS)" else "On-device Ready"} • ${if (st?.lastVerifiedMs ?: 0L > 0L) "Verified ${fmt.format(Date(st!!.lastVerifiedMs))}" else "Not verified yet"}",
          color = LXR_FROST_ACCENT_TEXT,
          fontSize = 10.sp,
          fontWeight = FontWeight.Medium,
        )
        if (!st?.testSummary.isNullOrBlank()) {
          Text(st!!.testSummary, color = LXR_FROST_NAVY, fontSize = 10.sp)
        }
        if (!st?.lastError.isNullOrBlank()) {
          Text("Note: ${st!!.lastError}", color = LXR_FROST_AMBER_TEXT, fontSize = 10.sp)
        }
      }
    }

    // Harness Execution History Summary
    Spacer(Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text("Harness টাস্ক ইতিহাস (${harnessHistory.size})", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
      LxrGlossyOutlinedButton(
        text = "Clear",
        onClick = {
          LxrHarnessEngine.clearHistory(ctx)
          historyTick++
        },
        modifier = Modifier.testTag("seven_skills_clear_history_btn"),
        accentColor = LXR_FROST_SUBTEXT,
        leadingContent = {
          Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear Harness History", tint = LXR_FROST_SUBTEXT, modifier = Modifier.size(16.dp))
        },
      )
    }
    if (harnessHistory.isEmpty()) {
      Text("এখনো কোনো Harness টাস্ক রেকর্ড নেই।", color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
    } else {
      harnessHistory.take(5).forEach { rec ->
        Text(
          "• ${rec.taskId} [${rec.status}] ${rec.selectedSkill?.displayName ?: "General"} (${rec.permissionLevel.label})",
          color = LXR_FROST_NAVY,
          fontSize = 10.5.sp,
        )
      }
    }
  }

  if (showAuditConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showAuditConfirmDialog = false },
      title = { Text("Defensive Security Audit অনুমোদন") },
      text = { Text("এটি LEVEL 3 (SENSITIVE) রিড-অনলি অডিট। এই অ্যাপের অনুমতি, HTTPS কনফিগারেশন ও বিল্ড ফ্ল্যাগ পরীক্ষা করতে অনুমতি দিচ্ছেন কি?") },
      confirmButton = {
        TextButton(
          onClick = {
            showAuditConfirmDialog = false
            scope.launch {
              val rep =
                withContext(Dispatchers.IO) {
                  LxrCybersecurityAuditEngine.runDefensiveAudit(
                    ctx,
                    LxrMasterSkillOrchestrator.loadBackendConfig(ctx),
                    explicitUserApproved = true,
                  )
                }
              actionOutput = rep.summaryText
            }
          },
          modifier = Modifier.testTag("confirm_security_audit_btn"),
        ) { Text("অনুমোদন করুন") }
      },
      dismissButton = {
        TextButton(onClick = { showAuditConfirmDialog = false }) { Text("বাতিল") }
      },
    )
  }
}
