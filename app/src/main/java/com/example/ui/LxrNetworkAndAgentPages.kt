package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.CriticalNetworkResult
import com.example.service.CriticalTaskCheckpoint
import com.example.service.LxrAgentCode
import com.example.service.LxrAutonomousOrchestrator
import com.example.service.LxrCriticalNetworkEngine
import com.example.service.LxrCriticalTaskCheckpointStore
import com.example.service.LxrExecutionMonitor
import com.example.service.LxrSpecialistRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ExtraLogicAgentsPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val runtimeStates by LxrSpecialistRegistry.runtimeStatesFlow.collectAsState()
  var taskInput by remember { mutableStateOf("") }
  var runningWorkflow by remember { mutableStateOf(false) }
  var lastReport by remember { mutableStateOf<CriticalNetworkResult?>(null) }
  var singleAgentNote by remember { mutableStateOf("") }
  var refreshTick by remember { mutableIntStateOf(0) }

  val execHistory = remember(refreshTick, runningWorkflow) { LxrExecutionMonitor.recent(10) }
  val checkpoints = remember(refreshTick, runningWorkflow) { LxrCriticalTaskCheckpointStore.loadCheckpoints(ctx) }

  Column(
    Modifier
      .fillMaxSize()
      .background(FULL_BG_GRADIENT)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SubPageTopBar(
      title = "Extra Logic (15 Agents)",
      icon = Icons.Filled.Hub,
      iconColors = listOf(CYBER_PURPLE, CYBER_CYAN),
      onBack = back,
      onNavigate = onNavigate,
    )

    // Autonomous Multi-Agent Task Runner + Selective Workflow Diagram
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("extra_logic_runner_card")
          .lxrFrostedCard(cornerRadius = 20.dp, glowColor = CYBER_PURPLE)
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("স্বয়ংক্রিয় মাল্টি-এজেন্ট সহযোগিতা (Autonomous Workflow)", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 15.sp)
      Text(
        "ORCHESTRATOR → PLANNING → প্রাসঙ্গিক Specialist (সব ১৫টি নয়) → CODE_SECURITY → QA_AGENT যাচাই ও ডকুমেন্টেশন",
        color = LXR_FROST_ACCENT_TEXT,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
      )
      OutlinedTextField(
        value = taskInput,
        onValueChange = { taskInput = it },
        modifier = Modifier.fillMaxWidth().testTag("extra_logic_task_input"),
        shape = RoundedCornerShape(16.dp),
        label = { Text("জটিল কাজ বা কমান্ড লিখুন (যেমন Python কোড ও নিরাপত্তা অডিট)") },
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White.copy(alpha = 0.92f),
            focusedBorderColor = LXR_GLOW_BLUE,
            unfocusedBorderColor = LXR_FROST_BLUE,
            focusedTextColor = LXR_FROST_NAVY,
            unfocusedTextColor = LXR_FROST_NAVY,
            focusedLabelColor = LXR_FROST_ACCENT_TEXT,
            unfocusedLabelColor = LXR_FROST_SUBTEXT,
          ),
      )
      LxrGlossyPillButton(
        text = if (runningWorkflow) "এজেন্ট সমন্বয় চলছে..." else "স্বয়ংক্রিয় মাল্টি-এজেন্ট চালাও",
        onClick = {
          val prompt = taskInput.trim()
          if (prompt.isNotBlank() && !runningWorkflow) {
            runningWorkflow = true
            scope.launch {
              lastReport = withContext(Dispatchers.IO) { LxrCriticalNetworkEngine.executeWithCriticalNetwork(ctx, prompt) }
              runningWorkflow = false
              refreshTick++
            }
          }
        },
        modifier = Modifier.fillMaxWidth().testTag("extra_logic_run_btn"),
        colors = listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9)),
        leadingContent = {
          Icon(Icons.Filled.Bolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        },
      )

      lastReport?.let { rep ->
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .testTag("extra_logic_last_report")
              .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(14.dp))
              .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(14.dp))
              .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            "ফলাফল [${rep.status.name}] • নির্বাচিত: ${rep.selectedAgents.joinToString(" → ") { it.name }}",
            color = LXR_FROST_GREEN_TEXT,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
          )
          Text(rep.summaryBn.take(700), color = LXR_FROST_NAVY, fontSize = 11.5.sp)
        }
      }
      if (singleAgentNote.isNotBlank()) {
        Text(singleAgentNote, color = LXR_FROST_ACCENT_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("single_agent_result_note"))
      }
    }

    // All 15 Specialist Agents List with Status & Real Run Action
    Text("১৫টি স্পেশালিস্ট এজেন্ট (লাইভ স্ট্যাটাস ও ডিরেক্ট হ্যান্ডলার)", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
    LxrAgentCode.entries.forEachIndexed { idx, code ->
      val st = runtimeStates[code]
      val statusStr = st?.statusLabel ?: "IDLE"
      val statusColor =
        when (statusStr) {
          "DONE" -> LXR_FROST_GREEN_TEXT
          "RUNNING" -> LXR_FROST_ACCENT_TEXT
          "WARN" -> LXR_FROST_AMBER_TEXT
          else -> LXR_FROST_SUBTEXT
        }
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("specialist_agent_card_${code.name}")
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = statusColor)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Column(Modifier.weight(1f)) {
            Text("${idx + 1}. ${code.name} • $statusStr", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            Text(code.titleBn, color = LXR_FROST_ACCENT_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(code.selectionRuleBn, color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
            if (st != null && st.runCount > 0) {
              Text(
                "Runs: ${st.runCount} • ${st.lastLatencyMs}ms • ${st.lastSummaryBn.take(120)}",
                color = LXR_FROST_GREEN_TEXT,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
              )
            }
          }
          Spacer(Modifier.width(8.dp))
          LxrGlossyOutlinedButton(
            text = "Run",
            onClick = {
              val prompt = taskInput.trim().ifBlank { "${code.name}: পরীক্ষা ও স্ট্যাটাস রিপোর্ট দাও" }
              scope.launch {
                val out = withContext(Dispatchers.IO) { LxrAutonomousOrchestrator.executeSingleSpecialistAgent(ctx, code, prompt) }
                singleAgentNote = "[${code.name}] (${out.latencyMs}ms): ${out.summaryBn.take(260)}"
                refreshTick++
              }
            },
            modifier = Modifier.testTag("run_agent_btn_${code.name}"),
            accentColor = LXR_FROST_ACCENT_TEXT,
            leadingContent = {
              Icon(Icons.Filled.PlayArrow, contentDescription = "Run ${code.name}", tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
            },
          )
        }
      }
    }

    // Execution History + Disk Checkpoints (lxr_critical_tasks.json)
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("extra_logic_history_card")
          .lxrFrostedCard(cornerRadius = 20.dp, glowColor = LXR_GLOW_SKY)
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.History, contentDescription = null, tint = LXR_GLOW_BLUE, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("এক্সিকিউশন ইতিহাস ও চেকপয়েন্ট রিকভারি", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      }
      if (execHistory.isEmpty()) {
        Text("এই সেশনে এখনো কোনো মাল্টি-এজেন্ট টাস্ক চালানো হয়নি।", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
      } else {
        execHistory.take(6).forEach { rec ->
          Text(
            "• [${rec.status.name}] ${rec.selectedAgents.joinToString("+") { it.name }} (${rec.totalDurationMs}ms)",
            color = LXR_FROST_NAVY,
            fontSize = 11.sp,
          )
        }
      }
      checkpoints.take(4).forEach { cp: CriticalTaskCheckpoint ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(LXR_FROST_INNER_CARD_BRUSH, RoundedCornerShape(12.dp))
              .border(1.dp, LXR_FROST_BLUE.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
              .padding(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text("${cp.taskId} [${cp.status}]", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(cp.prompt.take(90), color = LXR_FROST_NAVY, fontSize = 10.5.sp)
          }
          LxrGlossyOutlinedButton(
            text = "রিজিউম",
            onClick = {
              scope.launch {
                lastReport = withContext(Dispatchers.IO) { LxrCriticalTaskCheckpointStore.resumeInterruptedTask(ctx, cp.taskId) }
                refreshTick++
              }
            },
            modifier = Modifier.testTag("resume_checkpoint_btn_${cp.taskId}"),
            accentColor = LXR_FROST_GREEN_TEXT,
          )
        }
      }
    }
  }
}
