package com.example.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.Store
import com.example.service.CriticalNetworkResult
import com.example.service.CriticalTaskCheckpoint
import com.example.service.ElevenLabsAccountStatus
import com.example.service.LxrAgentCode
import com.example.service.LxrAutonomousOrchestrator
import com.example.service.LxrCriticalNetworkEngine
import com.example.service.LxrCriticalTaskCheckpointStore
import com.example.service.LxrExecutionMonitor
import com.example.service.LxrModelRegistry
import com.example.service.LxrProviderGateway
import com.example.service.LxrProviderRegistry
import com.example.service.LxrSpecialistRegistry
import com.example.service.LxrUsageLedger
import com.example.service.ModelAvailabilityReport
import com.example.service.NetworkStabilityGuard
import com.example.service.ProviderCircuitState
import com.example.service.ProviderConnectionTestResult
import com.example.service.RiyaVoiceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AdvancedNetworkPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var refreshTick by remember { mutableIntStateOf(0) }
  var primaryProvider by remember { mutableStateOf(Store.primaryNetworkProvider(ctx)) }
  var autoSwitch by remember { mutableStateOf(Store.autoProviderSwitching(ctx)) }
  var extraModel by remember { mutableStateOf(Store.extraCriticalModel(ctx)) }
  var testingAll by remember { mutableStateOf(false) }
  var checkingModels by remember { mutableStateOf(false) }
  var checkingElevenQuota by remember { mutableStateOf(false) }
  var modelReport by remember { mutableStateOf<ModelAvailabilityReport?>(null) }
  var elevenStatus by remember { mutableStateOf(RiyaVoiceManager.lastElevenLabsAccountStatus) }
  val testResults = remember { mutableStateMapOf<String, ProviderConnectionTestResult>() }
  val usageSnap by LxrUsageLedger.snapshot.collectAsState()

  val cm = remember(ctx) { ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }
  val hasInternet = remember(refreshTick) { if (cm != null) NetworkStabilityGuard.hasValidatedInternet(cm) else false }
  val providerStatuses = remember(refreshTick) { LxrProviderRegistry.inspectProviders(ctx) }
  val gwSnapshots = remember(refreshTick) { LxrProviderGateway.healthMonitor.allSnapshots() }
  val fallbackHistory = remember(refreshTick) { LxrProviderGateway.recentFallbackHistory(12) }

  LaunchedEffect(Unit) {
    withContext(Dispatchers.IO) { LxrUsageLedger.refreshStorageUsage(ctx) }
    refreshTick++
  }

  val providerChoices =
    listOf(
      "auto" to "Auto Free-First",
      "gemini" to "Gemini",
      "freellmapi" to "FreeLLMAPI",
      "omniroute" to "OmniRoute",
      "openai_compat" to "OpenAI-Compat",
      "perplexity" to "Perplexity",
    )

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
      title = "Advanced Network",
      icon = Icons.Filled.Router,
      iconColors = listOf(CYBER_CYAN, CYBER_BLUE),
      onBack = back,
      onNavigate = onNavigate,
    )

    // 18. Active Provider Display & 7. Network Failure Detection Banner
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("adv_net_active_banner")
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.2.dp, (if (hasInternet) CYBER_CYAN else CYBER_RED).copy(alpha = 0.65f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text("সক্রিয় প্রোভাইডার (Active Route)", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        Text(
          if (hasInternet) "নেটওয়ার্ক সচল ✓" else "অফলাইন / সংযোগ নেই ⚠",
          color = if (hasInternet) CYBER_GREEN else CYBER_RED,
          fontWeight = FontWeight.Bold,
          fontSize = 11.5.sp,
          modifier = Modifier.testTag("adv_net_failure_status"),
        )
      }
      Text(
        "সক্রিয় রুট: ${LxrProviderGateway.activeProviderDisplayId}",
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
      )
      Text(
        LxrProviderGateway.lastActiveRouteStatusBn,
        color = Color(0xFFD0DAF2),
        fontSize = 11.5.sp,
      )
      Text(
        "সতর্কতা: কোনো প্রোভাইডারের API Key/Access না থাকলে সেটিকে কখনোই Connected দেখানো হয় না।",
        color = Color(0xFF9FB0D4),
        fontSize = 10.5.sp,
      )
    }

    // 1. Primary Provider Selection + 2. Auto Provider Switching + 3. Critical Task Routing
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("adv_net_routing_card")
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.dp, CYBER_PURPLE.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("১-৩. প্রাইমারি প্রোভাইডার ও স্বয়ংক্রিয় সুইচিং", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        providerChoices.forEach { (id, label) ->
          val selected = primaryProvider.equals(id, ignoreCase = true)
          Box(
            modifier =
              Modifier
                .heightIn(min = 48.dp)
                .testTag("primary_provider_chip_$id")
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) CYBER_CYAN.copy(alpha = 0.22f) else Color(0xFF0E152E))
                .border(1.dp, if (selected) CYBER_CYAN else Color(0xFF344168), RoundedCornerShape(12.dp))
                .clickable {
                  primaryProvider = id
                  Store.setPrimaryNetworkProvider(ctx, id)
                  refreshTick++
                }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(label, color = if (selected) CYBER_CYAN else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
          Text("স্বয়ংক্রিয় প্রোভাইডার সুইচিং (Auto Failover)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Text(
            if (autoSwitch) "একটি প্রোভাইডার ব্যর্থ হলে LXR নিজে থেকে পরবর্তী সক্রিয় রুটে যাবে ✓"
            else "বন্ধ — শুধু নির্বাচিত প্রাইমারি প্রোভাইডার ব্যবহার হবে",
            color = if (autoSwitch) CYBER_GREEN else Color(0xFFAAB4D0),
            fontSize = 11.sp,
          )
        }
        Switch(
          checked = autoSwitch,
          onCheckedChange = {
            autoSwitch = it
            Store.setAutoProviderSwitching(ctx, it)
          },
          modifier = Modifier.testTag("auto_provider_switch"),
          colors = SwitchDefaults.colors(checkedTrackColor = CYBER_GREEN, checkedThumbColor = Color.White),
        )
      }

      Text("ক্রিটিক্যাল টাস্ক মডেল রাউটিং ($extraModel):", color = CYBER_CYAN, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Store.EXTRA_CRITICAL_MODEL_OPTIONS.forEach { opt ->
          val sel = extraModel.equals(opt.modelId, ignoreCase = true)
          Box(
            modifier =
              Modifier
                .heightIn(min = 48.dp)
                .testTag("adv_critical_model_${opt.id}")
                .clip(RoundedCornerShape(10.dp))
                .background(if (sel) CYBER_PURPLE.copy(alpha = 0.28f) else Color(0xFF0E152E))
                .border(1.dp, if (sel) CYBER_PURPLE else Color(0xFF2D3759), RoundedCornerShape(10.dp))
                .clickable {
                  extraModel = opt.modelId
                  Store.setExtraCriticalModel(ctx, opt.modelId)
                }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text("${opt.modelId} (${opt.badge})", color = if (sel) Color.White else Color(0xFFC4CFE8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // 4-6, 13-14. Live Provider Status, Real API Connection Test & Model Availability Checking
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("adv_net_providers_card")
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.dp, CYBER_BLUE.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
          Text("৪-৬, ১৩-১৪. লাইভ প্রোভাইডার স্বাস্থ্য ও কানেকশন টেস্ট", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("API Access ছাড়া কোনো প্রোভাইডার Connected দেখাবে না", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        }
        Button(
          onClick = {
            if (!testingAll) {
              testingAll = true
              scope.launch {
                val keys = listOf("gemini", "freellmapi", "omniroute", "openai_compat", "perplexity")
                for (k in keys) {
                  val res = withContext(Dispatchers.IO) { LxrProviderGateway.testProviderConnection(ctx, k) }
                  testResults[k] = res
                }
                testingAll = false
                refreshTick++
              }
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("adv_test_all_providers_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_BLUE),
        ) {
          if (testingAll) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
          } else {
            Text("সব টেস্ট", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      val apiProviders =
        listOf(
          Triple("gemini", "Gemini Official (3.8 Flash / 3.1 Flash Lite)", Store.apiKey(ctx).isNotBlank()),
          Triple("freellmapi", "FreeLLMAPI Gateway", Store.freeLlmApiBaseUrl(ctx).startsWith("https://", true) || Store.freeLlmApiKey(ctx).isNotBlank()),
          Triple("omniroute", "OmniRoute Aggregator", Store.omniRouteBaseUrl(ctx).startsWith("https://", true)),
          Triple("openai_compat", "OpenAI-Compatible BYO", Store.openAiCompatBaseUrl(ctx).startsWith("https://", true) && Store.openAiCompatModel(ctx).isNotBlank()),
          Triple("perplexity", "Perplexity Sonar", Store.perplexityApiKey(ctx).isNotBlank()),
        )

      apiProviders.forEach { (pKey, title, hasAccess) ->
        val snap = gwSnapshots.entries.firstOrNull { it.key.startsWith("$pKey:") }?.value
        val lastTest = testResults[pKey]
        val liveBadge =
          when {
            !hasAccess -> "DISCONNECTED (No API Access)"
            lastTest?.connected == true -> "CONNECTED (${lastTest.latencyMs}ms)"
            lastTest != null && !lastTest.connected -> "ERROR (HTTP ${lastTest.httpCode})"
            else -> "CONFIGURED (Unverified)"
          }
        val badgeColor =
          when {
            !hasAccess -> CYBER_RED
            lastTest?.connected == true -> CYBER_GREEN
            lastTest != null -> CYBER_AMBER
            else -> CYBER_CYAN
          }
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .testTag("provider_status_row_$pKey")
              .background(Color(0xFF0E152E), RoundedCornerShape(12.dp))
              .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
              .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
              Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              Text(liveBadge, color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
              if (snap != null) {
                Text(
                  "Circuit: ${snap.circuitState.name} • Avg ${snap.avgLatencyMs}ms • OK=${snap.successCount}/Err=${snap.failureCount}",
                  color = Color(0xFFB7C4E0),
                  fontSize = 10.5.sp,
                )
              }
              if (lastTest != null) {
                Text(lastTest.messageBn, color = Color(0xFFD5DEF5), fontSize = 10.5.sp)
              }
            }
            OutlinedButton(
              onClick = {
                scope.launch {
                  val res = withContext(Dispatchers.IO) { LxrProviderGateway.testProviderConnection(ctx, pKey) }
                  testResults[pKey] = res
                  refreshTick++
                }
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("test_provider_btn_$pKey"),
            ) {
              Text("Test", color = CYBER_CYAN, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Free no-key local/open providers from registry
      providerStatuses.filter { it.id == "duckduckgo_wiki" || it.id == "openmontage_local" }.forEach { st ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(Color(0xFF0D1B2A), RoundedCornerShape(10.dp))
              .padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Filled.CheckCircle, contentDescription = st.displayName, tint = CYBER_GREEN, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(8.dp))
          Column {
            Text("${st.displayName} (${st.tierLabel})", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text(st.detailBn, color = Color(0xFFB7C4E0), fontSize = 10.5.sp)
          }
        }
      }

      // 6. Model Availability Checking (/v1beta/models)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = {
            if (!checkingModels) {
              checkingModels = true
              scope.launch {
                modelReport = withContext(Dispatchers.IO) { LxrModelRegistry.verifyModelsAvailability(Store.apiKey(ctx)) }
                checkingModels = false
                refreshTick++
              }
            }
          },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("check_models_btn"),
        ) {
          Text(if (checkingModels) "যাচাই হচ্ছে..." else "মডেল প্রাপ্যতা যাচাই", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = {
            LxrProviderGateway.healthMonitor.reset()
            refreshTick++
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("reset_circuits_btn"),
        ) {
          Icon(Icons.Filled.Refresh, contentDescription = "Reset Circuits", tint = CYBER_AMBER, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("সার্কিট রিসেট", color = CYBER_AMBER, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
      }
      modelReport?.let { rep ->
        Text(
          "${rep.summaryBn}\ngenerateContent সমর্থিত: ${rep.generateContentModels.take(8).joinToString(", ").ifBlank { "কোনোটি নয়" }}",
          color = if (rep.reachable) CYBER_GREEN else CYBER_AMBER,
          fontSize = 11.sp,
          modifier = Modifier.testTag("model_availability_result"),
        )
      }
    }

    // 8-12. HTTP Classification, Retry & Backoff, Circuit Breaker States (CLOSED / OPEN / HALF_OPEN), Auto Recovery
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("adv_net_resilience_card")
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.dp, CYBER_AMBER.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("৮-১২. HTTP ত্রুটি শ্রেণিবিন্যাস, ব্যাকঅফ ও সার্কিট ব্রেকার", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Text(
        "• HTTP Error Classification: 401/403 (Auth), 402 (Quota/Tier), 429 (Rate Limit), 404 (Model Not Found), 5xx (Server), Timeout\n" +
          "• Retry & Exponential Backoff: 350ms → 700ms → 1400ms (+ Retry-After হেডার সম্মান)\n" +
          "• Circuit Breaker States: CLOSED (সচল) → OPEN (৪৫s/১২০s কুলডাউন) → HALF_OPEN (স্বয়ংক্রিয় রিকভারি প্রোব)",
        color = Color(0xFFD0DAF2),
        fontSize = 11.sp,
      )
      if (gwSnapshots.isEmpty()) {
        Text("বর্তমানে সব সার্কিট ব্রেকার CLOSED অবস্থায় প্রস্তুত আছে ✓", color = CYBER_GREEN, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
      } else {
        gwSnapshots.values.forEach { m ->
          val stColor =
            when (m.circuitState) {
              ProviderCircuitState.CLOSED -> CYBER_GREEN
              ProviderCircuitState.OPEN -> CYBER_RED
              ProviderCircuitState.HALF_OPEN -> CYBER_AMBER
            }
          Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF0E152E), RoundedCornerShape(10.dp)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f)) {
              Text("${m.providerId} [${m.circuitState.name}]", color = stColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text("Latency: ${m.avgLatencyMs}ms • HTTP ${m.lastHttpCode} • ${m.lastErrorBn ?: "সুস্থ"}", color = Color(0xFFB7C4E0), fontSize = 10.5.sp)
            }
            Text(
              "রিসেট",
              color = CYBER_CYAN,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier =
                Modifier
                  .clickable {
                    LxrProviderGateway.healthMonitor.resetProvider(m.providerId)
                    refreshTick++
                  }
                  .padding(8.dp),
            )
          }
        }
      }
    }

    // 15-16. Provider Usage & Token Tracking + Free Quota Monitoring (including ElevenLabs check)
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("adv_net_usage_card")
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.dp, CYBER_GREEN.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("১৫-১৬. টোকেন ব্যবহার ও ফ্রি কোটা মনিটরিং", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Text(
        "• LLM টোকেন ব্যবহৃত: ${usageSnap.llmTokensLabelBn()}\n" +
          "• লোকাল স্টোরেজ (Download/LxR): ${usageSnap.storageLabelBn()}\n" +
          "• আপডেট সময়: ${usageSnap.lastUpdatedDhaka.ifBlank { "সেশন চলমান" }}",
        color = Color(0xFFD5DEF5),
        fontSize = 11.5.sp,
      )
      OutlinedButton(
        onClick = {
          if (!checkingElevenQuota) {
            checkingElevenQuota = true
            scope.launch {
              elevenStatus = withContext(Dispatchers.IO) { RiyaVoiceManager.checkElevenLabsAccountHealth(ctx) }
              checkingElevenQuota = false
            }
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("check_elevenlabs_quota_btn"),
      ) {
        Text(
          if (checkingElevenQuota) "ElevenLabs কোটা যাচাই হচ্ছে..." else "ElevenLabs ফ্রি কোটা ও Voice ID যাচাই (০ ক্রেডিট)",
          color = Color.White,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }
      elevenStatus?.let { el ->
        Text(
          el.summaryBn + (el.voiceLibraryWarningBn?.let { "\n⚠️ $it" } ?: ""),
          color = if (el.reachable) CYBER_GREEN else CYBER_AMBER,
          fontSize = 11.sp,
          modifier = Modifier.testTag("elevenlabs_quota_summary"),
        )
      }
    }

    // 17. Fallback History
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("adv_net_fallback_history_card")
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.dp, CYBER_CYAN.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text("১৭. ফলব্যাক ইতিহাস (Fallback History)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      if (fallbackHistory.isEmpty()) {
        Text("এখনো কোনো প্রোভাইডার ফলব্যাক ঘটেনি।", color = Color(0xFFAAB4D0), fontSize = 11.5.sp)
      } else {
        fallbackHistory.forEach { h ->
          Text(
            "• ${h.fromProviderId} → ${h.toProviderId} (HTTP ${h.httpCode}): ${h.reasonBn}",
            color = Color(0xFFD5DEF5),
            fontSize = 11.sp,
          )
        }
      }
    }
  }
}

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
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.2.dp, CYBER_PURPLE.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("স্বয়ংক্রিয় মাল্টি-এজেন্ট সহযোগিতা (Autonomous Workflow)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Text(
        "ORCHESTRATOR → PLANNING → প্রাসঙ্গিক Specialist (সব ১৫টি নয়) → CODE_SECURITY → QA_AGENT যাচাই ও ডকুমেন্টেশন",
        color = CYBER_CYAN,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
      )
      OutlinedTextField(
        value = taskInput,
        onValueChange = { taskInput = it },
        modifier = Modifier.fillMaxWidth().testTag("extra_logic_task_input"),
        label = { Text("জটিল কাজ বা কমান্ড লিখুন (যেমন Python কোড ও নিরাপত্তা অডিট)") },
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CYBER_PURPLE,
            unfocusedBorderColor = Color(0xFF3A446B),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
          ),
      )
      Button(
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("extra_logic_run_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = CYBER_PURPLE),
      ) {
        Icon(Icons.Filled.Bolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          if (runningWorkflow) "এজেন্ট সমন্বয় চলছে..." else "স্বয়ংক্রিয় মাল্টি-এজেন্ট চালাও",
          fontWeight = FontWeight.Bold,
        )
      }

      lastReport?.let { rep ->
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .testTag("extra_logic_last_report")
              .background(Color(0xFF0E152E), RoundedCornerShape(12.dp))
              .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            "ফলাফল [${rep.status.name}] • নির্বাচিত: ${rep.selectedAgents.joinToString(" → ") { it.name }}",
            color = CYBER_GREEN,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
          )
          Text(rep.summaryBn.take(700), color = Color.White, fontSize = 11.5.sp)
        }
      }
      if (singleAgentNote.isNotBlank()) {
        Text(singleAgentNote, color = CYBER_CYAN, fontSize = 11.5.sp, modifier = Modifier.testTag("single_agent_result_note"))
      }
    }

    // All 15 Specialist Agents List with Status & Real Run Action
    Text("১৫টি স্পেশালিস্ট এজেন্ট (লাইভ স্ট্যাটাস ও ডিরেক্ট হ্যান্ডলার)", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    LxrAgentCode.entries.forEachIndexed { idx, code ->
      val st = runtimeStates[code]
      val statusStr = st?.statusLabel ?: "IDLE"
      val statusColor =
        when (statusStr) {
          "DONE" -> CYBER_GREEN
          "RUNNING" -> CYBER_CYAN
          "WARN" -> CYBER_AMBER
          else -> Color(0xFF9AA8CC)
        }
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("specialist_agent_card_${code.name}")
            .background(CYBER_CARD, RoundedCornerShape(14.dp))
            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Column(Modifier.weight(1f)) {
            Text("${idx + 1}. ${code.name} • $statusStr", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(code.titleBn, color = CYBER_CYAN, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(code.selectionRuleBn, color = Color(0xFFB7C4E0), fontSize = 10.5.sp)
            if (st != null && st.runCount > 0) {
              Text(
                "Runs: ${st.runCount} • ${st.lastLatencyMs}ms • ${st.lastSummaryBn.take(120)}",
                color = CYBER_GREEN,
                fontSize = 10.5.sp,
              )
            }
          }
          Spacer(Modifier.width(8.dp))
          OutlinedButton(
            onClick = {
              val prompt = taskInput.trim().ifBlank { "${code.name}: পরীক্ষা ও স্ট্যাটাস রিপোর্ট দাও" }
              scope.launch {
                val out = withContext(Dispatchers.IO) { LxrAutonomousOrchestrator.executeSingleSpecialistAgent(ctx, code, prompt) }
                singleAgentNote = "[${code.name}] (${out.latencyMs}ms): ${out.summaryBn.take(260)}"
                refreshTick++
              }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("run_agent_btn_${code.name}"),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "Run ${code.name}", tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
            Text("Run", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Execution History + Disk Checkpoints (lxr_critical_tasks.json)
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("extra_logic_history_card")
          .background(CYBER_CARD, RoundedCornerShape(18.dp))
          .border(1.dp, CYBER_CYAN.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.History, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("এক্সিকিউশন ইতিহাস ও চেকপয়েন্ট রিকভারি", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      }
      if (execHistory.isEmpty()) {
        Text("এই সেশনে এখনো কোনো মাল্টি-এজেন্ট টাস্ক চালানো হয়নি।", color = Color(0xFFAAB4D0), fontSize = 11.sp)
      } else {
        execHistory.take(6).forEach { rec ->
          Text(
            "• [${rec.status.name}] ${rec.selectedAgents.joinToString("+") { it.name }} (${rec.totalDurationMs}ms)",
            color = Color(0xFFD5DEF5),
            fontSize = 11.sp,
          )
        }
      }
      checkpoints.take(4).forEach { cp: CriticalTaskCheckpoint ->
        Row(
          modifier = Modifier.fillMaxWidth().background(Color(0xFF0E152E), RoundedCornerShape(10.dp)).padding(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text("${cp.taskId} [${cp.status}]", color = CYBER_CYAN, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(cp.prompt.take(90), color = Color.White, fontSize = 10.5.sp)
          }
          OutlinedButton(
            onClick = {
              scope.launch {
                lastReport = withContext(Dispatchers.IO) { LxrCriticalTaskCheckpointStore.resumeInterruptedTask(ctx, cp.taskId) }
                refreshTick++
              }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("resume_checkpoint_btn_${cp.taskId}"),
          ) {
            Text("রিজিউম", color = CYBER_GREEN, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
