package com.example.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.service.LxrUsageLedger
import com.example.service.RiyaVoiceManager
import com.example.video.CameraMovement22
import com.example.video.DurationPreset
import com.example.video.MotionChoreography
import com.example.video.OpenMontageFrameworkBridge
import com.example.video.PipelineRunStatus
import com.example.video.PipelineStage
import com.example.video.ProductionToolTab
import com.example.video.TalkingCharacterPreset
import com.example.video.UserMediaKind
import com.example.video.VideoAspectRatio
import com.example.video.VideoCreationInputMode
import com.example.video.VideoProductionMode
import com.example.video.VideoResolutionPreset
import com.example.video.VideoStudioCatalog
import com.example.video.VideoStudioUiState
import com.example.video.VideoStudioViewModel
import com.example.video.VideoType
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoCreatorStudioScreen(
  back: () -> Unit,
  onNavigate: (String) -> Unit,
  vm: VideoStudioViewModel = viewModel(),
) {
  BackHandler(onBack = back)
  val state by vm.uiState.collectAsState()
  val usage by LxrUsageLedger.snapshot.collectAsState()
  val ctx = LocalContext.current

  val pickVisualLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)) { uris ->
      if (uris.isNotEmpty()) vm.importUserMediaUris(uris)
    }

  val pickAudioLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) vm.importUserMediaUris(listOf(uri), UserMediaKind.AUDIO)
    }

  val onPickGalleryVisuals: () -> Unit = {
    pickVisualLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
  }
  val onPickCustomAudio: () -> Unit = {
    pickAudioLauncher.launch(arrayOf("audio/*"))
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .testTag("video_creator_screen")
      .lxrPageBackground()
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    // 1. Pinned Top Bar: L.X.R VIDEO STUDIO
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 6.dp)
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
        .padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = back,
        modifier = Modifier.size(48.dp).testTag("video_creator_screen_back_btn"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "হোম স্ক্রিনে ফিরুন",
          tint = LXR_FROST_NAVY,
        )
      }
      PremiumIconBadge(Icons.Filled.Videocam, "L.X.R VIDEO STUDIO", listOf(Color(0xFF38BDF8), Color(0xFF2563EB)), sizeDp = 32)
      Spacer(Modifier.width(8.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          "L.X.R VIDEO STUDIO",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          letterSpacing = 0.6.sp,
        )
        Text(
          "${state.bundledAssets.size} Assets • ২২ ক্যামেরা • ২৪fps H.264",
          color = LXR_FROST_ACCENT_TEXT,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      PremiumThreeDotButton(
        onNavigate = onNavigate,
        onRunVoiceTest = {
          RiyaVoiceManager.speakUrgent(
            ctx,
            "বস, আমি LXR--AI। ভিডিও স্টুডিও এবং ভয়েস স্পষ্টভাবে কাজ করছে।",
          )
        },
      )
    }

    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 4.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        state.lastActionBanner?.let { banner ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(Color(0xFFDCFCE7))
              .border(1.dp, LXR_FROST_GREEN_TEXT.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
              .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(banner, color = LXR_FROST_GREEN_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2)
            TextButton(onClick = { vm.clearBanner() }, contentPadding = PaddingValues(4.dp)) {
              Text("ঠিক আছে", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
            }
          }
        }

        // 2. Hero Visual Artwork Banner (Compact so initial viewport fits all primary controls & 4 tool cards)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, CYBER_AMBER.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_video_studio_hero),
            contentDescription = "L.X.R Video Studio Hero Artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Brush.horizontalGradient(listOf(Color(0xAA060A1B), Color(0x22060A1B)))),
          )
          Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Text("AI VIDEO CREATION", color = Color(0xFFFDE68A), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            Text("Free-First • ${state.settings.cameraMovement22.labelEn}", color = Color.White, fontSize = 10.sp)
          }
        }

        // 3. Clean Primary Prompt & ONE-Click "Create Video" Card ("তোমার ভিডিওর আইডিয়া লিখো")
        OneLinePromptCard(
          state = state,
          vm = vm,
          onPickVisuals = onPickGalleryVisuals,
          onPickAudio = onPickCustomAudio,
        )

        // 4. "AI নিজেই সব করবে" — Compact 2x3 Stage Grid matching clean studio flow
        AutoPipelineChecklistGrid(state = state)

        // 5. Compact 2x2 Main Production Tool Cards (All visible in initial 914dp viewport!)
        FourMainToolCardsGrid(
          selectedTab = state.selectedToolTab,
          onSelect = { vm.selectToolTab(it) },
        )

        // 6. Final Video Ready Status Banner + Complete Progress & Preview/Save/Export Card
        FinalVideoReadySummaryCard(state = state, vm = vm, onNavigate = onNavigate)

        ProgressDashboardCard(
          progress = state.progress,
          project = state.activeProject,
          vm = vm,
          onNavigate = onNavigate,
        )

        // 7. Active Tool Workspace Panel
        when (state.selectedToolTab) {
          ProductionToolTab.SCRIPT -> ToolCardScriptPanel(project = state.activeProject, vm = vm)
          ProductionToolTab.VOICE_OVER -> ToolCardVoicePanel(state = state, vm = vm)
          ProductionToolTab.IMAGE_VIDEO -> ToolCardImageVisualPanel(
            state = state,
            vm = vm,
            onPickVisuals = onPickGalleryVisuals,
            onPickAudio = onPickCustomAudio,
          )
          ProductionToolTab.EDIT -> ToolCardEditPanel(state = state, vm = vm)
        }

        // 8. Collapsible "Advanced Settings" (22 Camera Movements, T2V/I2V/V2V, Cast Lock, 20 Video Types, Mini World, OpenMontage Providers)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("video_advanced_settings_toggle")
            .lxrFrostedCard(cornerRadius = 16.dp, glowColor = CYBER_PURPLE)
            .clickable { vm.setShowSettingsSheet(!state.showSettingsSheet) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          PremiumIconBadge(Icons.Filled.Settings, "", listOf(Color(0xFFA855F7), Color(0xFF6366F1)), sizeDp = 32)
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Advanced Settings (২২ ক্যামেরা, স্টাইল, চরিত্র, এআই ইঞ্জিন)", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text(
              "Active: ${state.settings.creationInputMode.shortEn} • ${state.settings.cameraMovement22.labelBn} • ${state.selectedVideoType.labelBn}",
              color = LXR_FROST_SUBTEXT,
              fontSize = 10.5.sp,
            )
          }
          Icon(
            imageVector = if (state.showSettingsSheet) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = "সেটিংস টগল",
            tint = LXR_FROST_ACCENT_TEXT,
          )
        }

        AnimatedVisibility(visible = state.showSettingsSheet) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 22 Camera Movements & Input Mode (T2V / I2V / V2V) & Character Consistency Lock
            CameraMovement22AndDirectorCard(state = state, vm = vm)

            // Video Types (20), Motion Choreography, Talking Produce/Character Presets, Duration & Aspect Ratio
            VideoTypeAndSettingsCard(state = state, vm = vm)

            // 3D Cartoon Animation, Character Library & Episodic Series Studio
            CartoonSeriesStudioPanel(state = state, vm = vm)

            // Mini Production World (9 Stations) + Honest Usage Ledger
            MiniProductionWorldAndTelemetryCard(vm = vm, usage = usage)

            // OpenMontage Provider Registry
            OpenMontageIntegrationCard(state = state, vm = vm)
          }
        }

        Spacer(Modifier.height(14.dp))
      }
    }
  }

  val proj = state.activeProject
  if (state.showPreviewPlayerDialog && proj != null) {
    VideoPreviewPlayerDialog(
      project = proj,
      onDismiss = { vm.setShowPreviewDialog(false) },
    )
  }

  state.pendingPaidProviderConsentId?.let { pendingId ->
    val provider = OpenMontageFrameworkBridge.findProvider(pendingId)
    if (provider != null) {
      Dialog(
        onDismissRequest = { vm.declinePaidProviderConsent() },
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
            "Paid API অনুমতি প্রয়োজন (${provider.displayName})",
            color = LXR_FROST_AMBER_TEXT,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.5.sp,
          )
          Text(provider.availabilityNoteBn, color = LXR_FROST_NAVY, fontSize = 12.5.sp, lineHeight = 18.sp)
          Text(
            "প্রয়োজনীয় API Key: ${provider.requiredEnvVar}",
            color = LXR_FROST_ACCENT_TEXT,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
          )
          Text(
            "আপনার স্পষ্ট অনুমতি ছাড়া LXR--AI কখনো কোনো Paid API ব্যবহার করে না।",
            color = LXR_FROST_SUBTEXT,
            fontSize = 11.sp,
          )
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LxrGlossyOutlinedButton(
              text = "ফ্রি মোডে থাকুন",
              onClick = { vm.declinePaidProviderConsent() },
              modifier = Modifier.weight(1f),
            )
            LxrGlossyPillButton(
              text = "অনুমতি দিন",
              onClick = { vm.confirmPaidProviderConsent(provider.id) },
              colors = listOf(Color(0xFFF59E0B), LXR_FROST_AMBER_TEXT),
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OneLinePromptCard(
  state: VideoStudioUiState,
  vm: VideoStudioViewModel,
  onPickVisuals: () -> Unit,
  onPickAudio: () -> Unit,
) {
  val isRunning = state.progress.status == PipelineRunStatus.RUNNING
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      PremiumIconBadge(Icons.Filled.AutoAwesome, "", listOf(Color(0xFFF59E0B), Color(0xFFEA580C)), sizeDp = 26)
      Spacer(Modifier.width(8.dp))
      Text(
        "তোমার ভিডিওর আইডিয়া লিখো",
        color = LXR_FROST_NAVY,
        fontWeight = FontWeight.Bold,
        fontSize = 13.5.sp,
        modifier = Modifier.weight(1f),
      )
      if (state.totalVideosCreatedCount > 0) {
        Text(
          "তৈরি: ${state.totalVideosCreatedCount}টি",
          color = LXR_FROST_GREEN_TEXT,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    OutlinedTextField(
      value = state.promptInput,
      onValueChange = { vm.updatePrompt(it) },
      placeholder = { Text("একটি গ্রামের ছেলের সফল হওয়ার সিনেমাটিক গল্প তৈরি করো...", fontSize = 11.sp, color = LXR_FROST_SUBTEXT) },
      minLines = 2,
      maxLines = 2,
      modifier = Modifier.fillMaxWidth().testTag("video_prompt_input"),
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LXR_GLOW_BLUE,
        unfocusedBorderColor = LXR_FROST_BLUE,
        focusedTextColor = LXR_FROST_NAVY,
        unfocusedTextColor = LXR_FROST_NAVY,
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color(0xFFF8FBFF),
      ),
    )

    // Production Modes compact horizontal strip
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      VideoProductionMode.entries.forEach { mode ->
        FilterChip(
          selected = state.settings.productionMode == mode,
          onClick = { vm.selectProductionMode(mode) },
          modifier = Modifier.height(30.dp).testTag("mode_chip_${mode.name}"),
          label = { Text(mode.labelBn, fontSize = 10.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_GLOW_BLUE,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    // Compact Gallery Photo / Video / Screenshot / Audio Picker
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = onPickVisuals,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_AMBER_TEXT),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier.weight(1f).height(34.dp).testTag("pick_gallery_media_btn"),
      ) {
        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("+ ছবি/ভিডিও", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      OutlinedButton(
        onClick = onPickAudio,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_PURPLE_TEXT.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_PURPLE_TEXT),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier.weight(1f).height(34.dp).testTag("pick_custom_audio_btn"),
      ) {
        Icon(Icons.Filled.AudioFile, contentDescription = null, tint = LXR_FROST_PURPLE_TEXT, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("+ অডিও/ভয়েস", color = LXR_FROST_PURPLE_TEXT, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    if (state.userMediaItems.isNotEmpty()) {
      Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        state.userMediaItems.forEach { item ->
          val thumbBmp by produceState<android.graphics.Bitmap?>(initialValue = null, item.cachedFilePath, item.kind) {
            value =
              if (item.kind == UserMediaKind.IMAGE || item.kind == UserMediaKind.SCREENSHOT) {
                withContext(Dispatchers.IO) {
                  runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(item.cachedFilePath, opts)
                  }.getOrNull()
                }
              } else null
          }
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(LXR_FROST_CHIP_BG)
              .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(10.dp))
              .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val bmp = thumbBmp
            if (bmp != null) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)),
              )
              Spacer(Modifier.width(4.dp))
            }
            Text("${item.kind.labelBn}: ${item.displayName.take(12)}", color = LXR_FROST_NAVY, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            IconButton(onClick = { vm.removeUserMedia(item.id) }, modifier = Modifier.size(20.dp)) {
              Icon(Icons.Filled.Close, contentDescription = "বাদ দিন", tint = LXR_FROST_RED_TEXT, modifier = Modifier.size(12.dp))
            }
          }
        }
      }
    }

    // ONE primary Create Video CTA + compact 30s Test button
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = { vm.startFullPipeline() },
        enabled = !isRunning,
        shape = RoundedCornerShape(999.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier.weight(1f).height(40.dp).testTag("generate_full_video_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB77942), contentColor = Color.White),
      ) {
        Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          if (isRunning) "রিয়েল MP4 তৈরি হচ্ছে..." else "Create Video",
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = { vm.launch30SecondShowcaseTest() },
        enabled = !isRunning,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_AMBER_TEXT),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = Modifier.height(40.dp).testTag("test_30s_showcase_btn"),
      ) {
        Text("৩০সে. টেস্ট", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
      }
      OutlinedButton(
        onClick = { vm.launchBenchmarkDemoVideo() },
        enabled = !isRunning,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_GLOW_BLUE.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_ACCENT_TEXT),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = Modifier.height(40.dp).testTag("demo_3d_bengali_btn"),
      ) {
        Text("ডেমো 3D", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
      }
    }
  }
}

@Composable
private fun AutoPipelineChecklistGrid(state: VideoStudioUiState) {
  val completed = state.progress.completedStages
  val stageTiles = listOf(
    Triple(Icons.Filled.Description, "Script", PipelineStage.SCRIPT_GENERATION in completed),
    Triple(Icons.Filled.RecordVoiceOver, "Voiceover", PipelineStage.VOICEOVER_GEN in completed),
    Triple(Icons.Filled.PhotoLibrary, "Images & Video", PipelineStage.IMAGE_VISUAL_GEN in completed),
    Triple(Icons.Filled.MovieCreation, "Auto Editing", PipelineStage.SCENE_EDITING in completed),
    Triple(Icons.Filled.CameraAlt, "Cinematic Effects", PipelineStage.AUDIO_SYNC in completed),
    Triple(Icons.Filled.MovieFilter, "Final Rendering", PipelineStage.MP4_EXPORT in completed),
  )

  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text("AI নিজেই সব করবে", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
    for (rowIdx in 0..2) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (colIdx in 0..1) {
          val (icon, title, done) = stageTiles[rowIdx * 2 + colIdx]
          Row(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .background(if (done) Color(0xFFDCFCE7) else Color(0xF5FFFFFF))
              .border(1.dp, if (done) LXR_FROST_GREEN_TEXT else LXR_FROST_BLUE, RoundedCornerShape(10.dp))
              .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(icon, contentDescription = null, tint = if (done) LXR_FROST_GREEN_TEXT else LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(title, color = if (done) LXR_FROST_GREEN_TEXT else LXR_FROST_NAVY, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
          }
        }
      }
    }
  }
}

@Composable
private fun FinalVideoReadySummaryCard(
  state: VideoStudioUiState,
  vm: VideoStudioViewModel,
  onNavigate: (String) -> Unit,
) {
  val proj = state.activeProject
  val ready = state.progress.status == PipelineRunStatus.COMPLETED && proj != null
  val understanding = proj?.videoUnderstanding ?: state.currentVideoUnderstanding
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("final_video_ready_card")
      .lxrAnimatedGlowBorder(
        cornerRadiusDp = 14.dp,
        colors = if (ready) listOf(Color(0xFF10B981), LXR_GLOW_SKY) else listOf(LXR_GLOW_BLUE, Color(0xFFA855F7)),
        strokeWidthDp = 1.2.dp,
      )
      .clip(RoundedCornerShape(14.dp))
      .background(if (ready) Color(0xFFE6FAEF) else Color(0xF8FFFFFF))
      .clickable(enabled = proj != null) { vm.setShowPreviewDialog(true) }
      .padding(horizontal = 12.dp, vertical = 9.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Icon(
        Icons.Filled.CheckCircle,
        contentDescription = null,
        tint = if (ready) LXR_FROST_GREEN_TEXT else LXR_FROST_SUBTEXT,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.width(8.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          if (ready) "Final Video Ready ✓" else "Final Video Ready",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        )
        Text("Preview • Save • Export", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = {
          com.example.service.LxrStudioHandoff.requestSeoTab(1)
          vm.sendActiveVideoToSeoStudio(onNavigate)
        },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_FROST_ACCENT_TEXT.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_ACCENT_TEXT),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
        modifier = Modifier.height(34.dp).testTag("video_open_thumbnail_studio_btn"),
      ) {
        Text("থাম্বনেইল", color = LXR_FROST_ACCENT_TEXT, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
      }
    }
    if (understanding != null) {
      Text(
        text = "শ্রেণি: ${understanding.category.badgeEn} • ${understanding.keyVisualFocusBn}",
        color = if (understanding.isNonHumanInfographic) LXR_FROST_ACCENT_TEXT else LXR_FROST_AMBER_TEXT,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        modifier = Modifier.testTag("video_classification_badge"),
      )
    }
  }
}

@Composable
private fun FourMainToolCardsGrid(
  selectedTab: ProductionToolTab,
  onSelect: (ProductionToolTab) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      ToolGridCard(
        tab = ProductionToolTab.SCRIPT,
        icon = Icons.Filled.Description,
        accent = LXR_FROST_ACCENT_TEXT,
        selected = selectedTab == ProductionToolTab.SCRIPT,
        modifier = Modifier.weight(1f).testTag("tool_card_script"),
        onClick = { onSelect(ProductionToolTab.SCRIPT) },
      )
      ToolGridCard(
        tab = ProductionToolTab.VOICE_OVER,
        icon = Icons.Filled.RecordVoiceOver,
        accent = LXR_FROST_PURPLE_TEXT,
        selected = selectedTab == ProductionToolTab.VOICE_OVER,
        modifier = Modifier.weight(1f).testTag("tool_card_voice_over"),
        onClick = { onSelect(ProductionToolTab.VOICE_OVER) },
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      ToolGridCard(
        tab = ProductionToolTab.IMAGE_VIDEO,
        icon = Icons.Filled.PhotoLibrary,
        accent = LXR_GLOW_BLUE,
        selected = selectedTab == ProductionToolTab.IMAGE_VIDEO,
        modifier = Modifier.weight(1f).testTag("tool_card_image_video"),
        onClick = { onSelect(ProductionToolTab.IMAGE_VIDEO) },
      )
      ToolGridCard(
        tab = ProductionToolTab.EDIT,
        icon = Icons.Filled.Tune,
        accent = LXR_FROST_GREEN_TEXT,
        selected = selectedTab == ProductionToolTab.EDIT,
        modifier = Modifier.weight(1f).testTag("tool_card_edit"),
        onClick = { onSelect(ProductionToolTab.EDIT) },
      )
    }
  }
}

@Composable
private fun ToolGridCard(
  tab: ProductionToolTab,
  icon: ImageVector,
  accent: Color,
  selected: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Row(
    modifier = modifier
      .heightIn(min = 60.dp)
      .then(
        if (selected) {
          Modifier.lxrAnimatedGlowBorder(
            cornerRadiusDp = 14.dp,
            colors = listOf(accent, LXR_GLOW_SKY, accent),
            strokeWidthDp = 1.6.dp,
          )
        } else {
          Modifier.border(1.1.dp, LXR_FROST_BLUE, RoundedCornerShape(14.dp))
        }
      )
      .clip(RoundedCornerShape(14.dp))
      .background(if (selected) accent.copy(alpha = 0.14f) else Color(0xF8FFFFFF))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    PremiumIconBadge(icon, tab.badgeEn, listOf(accent, accent.copy(alpha = 0.78f)), sizeDp = 32)
    Spacer(Modifier.width(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(tab.badgeEn, color = accent, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, lineHeight = 13.sp, maxLines = 1)
      Text(tab.titleBn, color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, lineHeight = 14.sp, maxLines = 1)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CameraMovement22AndDirectorCard(state: VideoStudioUiState, vm: VideoStudioViewModel) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("camera_movement_22_panel")
      .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("🎬 মোড (T2V/I2V/V2V) ও ২২টি সিনেমাটিক ক্যামেরা মুভমেন্ট", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)

    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      VideoCreationInputMode.entries.forEach { m ->
        FilterChip(
          selected = state.settings.creationInputMode == m,
          onClick = { vm.selectCreationInputMode(m) },
          modifier = Modifier.testTag("creation_mode_${m.shortEn}"),
          label = { Text(m.labelBn, fontSize = 10.5.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_FROST_PURPLE_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text("Character Face Consistency Lock (সব দৃশ্যে একই মুখ)", color = LXR_FROST_NAVY, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
      LxrGlossySwitch(
        checked = state.settings.characterConsistencyLocked,
        onCheckedChange = { vm.toggleCharacterConsistencyLocked(it) },
      )
    }

    Text("২২টি ক্যামেরা মুভমেন্ট (Shot Director):", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      CameraMovement22.entries.forEach { move ->
        FilterChip(
          selected = state.settings.cameraMovement22 == move,
          onClick = { vm.selectCameraMovement22(move) },
          modifier = Modifier.testTag("cam22_${move.name}"),
          label = { Text("${move.index}. ${move.labelBn}", fontSize = 10.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_GLOW_BLUE,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoTypeAndSettingsCard(state: VideoStudioUiState, vm: VideoStudioViewModel) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("ভিডিও ধরন (${VideoType.entries.size}টি), মোশন ও কথা বলা চরিত্র", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.sp)

    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      VideoType.entries.forEach { type ->
        FilterChip(
          selected = state.selectedVideoType == type,
          onClick = { vm.selectVideoType(type) },
          label = { Text(type.labelBn, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_GLOW_BLUE,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    if (state.selectedVideoType == VideoType.CUSTOM) {
      OutlinedTextField(
        value = state.customVideoTypeInput,
        onValueChange = { vm.updateCustomVideoType(it) },
        label = { Text("কাস্টম ভিডিওর ধরন লিখুন", fontSize = 11.sp) },
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = LXR_GLOW_BLUE,
          unfocusedBorderColor = LXR_FROST_BLUE,
          focusedTextColor = LXR_FROST_NAVY,
          unfocusedTextColor = LXR_FROST_NAVY,
          focusedContainerColor = Color.White,
          unfocusedContainerColor = Color(0xFFF8FBFF),
        ),
      )
    }

    Text("মোশন ও মুভমেন্ট (Walking, Dancing, 360° Fashion, Lip-Sync):", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      MotionChoreography.entries.forEach { m ->
        FilterChip(
          selected = state.settings.preferredMotionStyle == m,
          onClick = { vm.selectMotionChoreography(m) },
          label = { Text(m.labelBn, fontSize = 10.5.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_FROST_AMBER_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    Text("কথা বলা চরিত্র (ফুলকপি, পাতাকপি, কলা, আপেল, ফুল, আঙ্গুল, ৩ডি):", color = LXR_FROST_PURPLE_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      TalkingCharacterPreset.entries.forEach { cp ->
        FilterChip(
          selected = state.settings.preferredCharacterPreset == cp,
          onClick = { vm.selectTalkingCharacterPreset(cp) },
          label = { Text(cp.labelBn, fontSize = 10.5.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_FROST_PURPLE_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      DurationPreset.entries.forEach { dpPreset ->
        FilterChip(
          selected = state.selectedDurationPreset == dpPreset,
          onClick = { vm.selectDurationPreset(dpPreset) },
          label = { Text(dpPreset.labelBn, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_GLOW_BLUE,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    Text("কাস্টম সময়কাল: ${state.customDurationSec} সেকেন্ড", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
    Slider(
      value = state.customDurationSec.coerceIn(10, 600).toFloat(),
      onValueChange = { vm.updateCustomDurationSeconds(it.toInt()) },
      valueRange = 10f..600f,
      colors = SliderDefaults.colors(thumbColor = LXR_GLOW_BLUE, activeTrackColor = LXR_GLOW_BLUE, inactiveTrackColor = LXR_FROST_BLUE),
    )

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      VideoAspectRatio.entries.forEach { ar ->
        FilterChip(
          selected = state.settings.aspectRatio == ar,
          onClick = { vm.updateSettings { it.copy(aspectRatio = ar) } },
          label = { Text(ar.labelBn, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_FROST_PURPLE_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
      VideoResolutionPreset.entries.forEach { res ->
        FilterChip(
          selected = state.settings.resolution == res,
          onClick = { vm.updateSettings { it.copy(resolution = res) } },
          label = { Text(res.label, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_FROST_GREEN_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }
  }
}

@Composable
private fun MiniProductionWorldAndTelemetryCard(
  vm: VideoStudioViewModel,
  usage: com.example.service.LxrUsageSnapshot,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("mini_production_world_strip")
      .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("LXR--AI Mini Production World (৯ স্টেশন দ্রুত অ্যাক্সেস)", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    val stations = listOf(
      "Story Room" to { vm.selectToolTab(ProductionToolTab.SCRIPT) },
      "Character Studio" to { vm.toggleCartoonSeriesStudio(true) },
      "Animation Studio" to { vm.toggleCartoonSeriesStudio(true) },
      "Voice Studio" to { vm.selectToolTab(ProductionToolTab.VOICE_OVER) },
      "Camera & Scene" to { vm.setShowSettingsSheet(true) },
      "Editing Room" to { vm.selectToolTab(ProductionToolTab.EDIT) },
      "Rendering Center" to { vm.startFullPipeline() },
      "AI Engine Center" to { vm.setShowOpenMontageDetails(true) },
      "Resource Center" to { vm.selectToolTab(ProductionToolTab.IMAGE_VIDEO) },
    )
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      stations.forEach { (stationTitle, action) ->
        OutlinedButton(
          onClick = action,
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.1.dp, LXR_FROST_BLUE),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stationTitle, color = LXR_FROST_NAVY, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }
      }
    }
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("video_usage_ledger_strip")
        .clip(RoundedCornerShape(12.dp))
        .background(LXR_FROST_INNER_CARD_BRUSH)
        .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
        .padding(9.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        "প্রকৃত ব্যবহার (Honest Telemetry) • LLM: ${usage.llmTokensLabelBn()} • Credits: ${usage.videoCreditsLabelBn()}",
        color = LXR_FROST_GREEN_TEXT,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
      )
      Text(
        "Render: ${String.format(Locale.US, "%.1fs", usage.renderTimeSec)} • Download/LxR: ${usage.storageLabelBn()}",
        color = LXR_FROST_SUBTEXT,
        fontSize = 10.sp,
      )
    }
  }
}

@Composable
private fun OpenMontageIntegrationCard(state: VideoStudioUiState, vm: VideoStudioViewModel) {
  val cap = state.capabilityReport
  var pexelsInput by remember(state.settings.pexelsApiKey) { mutableStateOf(state.settings.pexelsApiKey) }
  var pixabayInput by remember(state.settings.pixabayApiKey) { mutableStateOf(state.settings.pixabayApiKey) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .lxrFrostedCard(cornerRadius = 18.dp, glowColor = CYBER_AMBER)
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      PremiumIconBadge(Icons.Filled.MovieFilter, "", listOf(Color(0xFFF59E0B), Color(0xFFD97706)), sizeDp = 28)
      Spacer(Modifier.width(8.dp))
      Text("OPENMONTAGE PROVIDER REGISTRY", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
      TextButton(onClick = { vm.setShowOpenMontageDetails(!state.showOpenMontageDetails) }) {
        Text(if (state.showOpenMontageDetails) "লুকান" else "বিস্তারিত", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
    }

    Text(cap.aiVideoApiDisclosureBn, color = LXR_FROST_AMBER_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    Text(cap.onDeviceEncoderNote, color = LXR_FROST_GREEN_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    Text(cap.ffmpegNote, color = LXR_FROST_SUBTEXT, fontSize = 11.sp)

    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      state.videoProviders.forEach { provider ->
        val selected = state.settings.selectedVideoProviderId == provider.id
        val isPaid = provider.billingTier.isPaidApi
        FilterChip(
          selected = selected,
          onClick = { vm.requestSelectVideoProvider(provider.id) },
          modifier = Modifier.testTag("provider_chip_${provider.id}"),
          label = { Text("${provider.displayName.substringBefore(" (")} [${provider.billingTier.badgeText}]", fontSize = 10.sp) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = if (isPaid) LXR_FROST_RED_TEXT else LXR_FROST_GREEN_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    AnimatedVisibility(visible = state.showOpenMontageDetails) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Repo: ${cap.frameworkRepoUrl}", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text("Remotion/GSAP/Manim: ${cap.remotionNote}", color = LXR_FROST_AMBER_TEXT, fontSize = 11.sp)
        Text("Real Footage: ${cap.stockMediaNote}", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)

        val keyFieldColors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = LXR_GLOW_BLUE,
          unfocusedBorderColor = LXR_FROST_BLUE,
          focusedTextColor = LXR_FROST_NAVY,
          unfocusedTextColor = LXR_FROST_NAVY,
          focusedContainerColor = Color.White,
          unfocusedContainerColor = Color(0xFFF8FBFF),
        )

        OutlinedTextField(
          value = pexelsInput,
          onValueChange = {
            pexelsInput = it
            vm.updateFreeStockApiKeys(pexelsInput, pixabayInput)
          },
          label = { Text("ঐচ্ছিক ফ্রি Pexels API Key (ফ্রি স্টক HD ভিডিও)", fontSize = 10.5.sp) },
          singleLine = true,
          colors = keyFieldColors,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = pixabayInput,
          onValueChange = {
            pixabayInput = it
            vm.updateFreeStockApiKeys(pexelsInput, pixabayInput)
          },
          label = { Text("ঐচ্ছিক ফ্রি Pixabay API Key (ফ্রি স্টক ভিডিও)", fontSize = 10.5.sp) },
          singleLine = true,
          colors = keyFieldColors,
          modifier = Modifier.fillMaxWidth(),
        )
        state.activeProject?.pipelineYaml?.takeIf { it.isNotBlank() }?.let { yaml ->
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF060B19))
              .padding(8.dp),
          ) {
            Text(yaml.take(650), color = Color(0xFF38BDF8), fontSize = 10.sp)
          }
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = { vm.refreshCapabilities() },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, LXR_GLOW_BLUE.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
        modifier = Modifier.weight(1f),
      ) {
        Icon(Icons.Filled.Code, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("ডিভাইস যাচাই", color = LXR_FROST_NAVY, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
      }
      Button(
        onClick = { vm.runOpenMontageInTermux() },
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.weight(1f),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_AMBER_TEXT, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Termux-এ চালান", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
      }
    }
  }
}
