package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.builder.AndroidApiLevel
import com.example.builder.ApkBuildMode
import com.example.builder.AppBuilderProject
import com.example.builder.AppBuilderUiState
import com.example.builder.AppBuilderViewModel
import com.example.builder.AppCategory
import com.example.builder.AppDesignTheme
import com.example.builder.IdeWorkspaceTab
import com.example.builder.ProgrammingLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LxrAppBuilderWorkspace(
  back: () -> Unit,
  onNavigate: (String) -> Unit,
  vm: AppBuilderViewModel = viewModel(),
) {
  val state by vm.uiState.collectAsState()
  val terminalFullscreen = state.isTerminalFullscreen && state.activeTab == IdeWorkspaceTab.LXR_TERMUX
  BackHandler {
    if (terminalFullscreen) vm.setTerminalFullscreen(false) else back()
  }
  var renameTarget by remember { mutableStateOf<AppBuilderProject?>(null) }

  if (terminalFullscreen) {
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .testTag("app_builder_screen")
          .background(Color(0xFF05070B))
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(8.dp),
    ) {
      LxrTermuxTerminalTab(
        state = state,
        vm = vm,
        onBack = { vm.setTerminalFullscreen(false) },
      )
    }
  } else {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .testTag("app_builder_screen")
          .background(FULL_BG_GRADIENT)
          .statusBarsPadding()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SubPageTopBar(
          title = "AI App Builder IDE",
          icon = Icons.Filled.Apps,
          iconColors = listOf(Color(0xFFA855F7), CYBER_BLUE),
          onBack = back,
          onNavigate = onNavigate,
        )

        // Free-Only Open-Source Toolchain Banner
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .shadow(6.dp, RoundedCornerShape(14.dp), spotColor = LXR_FROST_GREEN_TEXT.copy(alpha = 0.22f))
              .clip(RoundedCornerShape(14.dp))
              .background(Brush.horizontalGradient(listOf(Color(0xFFE7FFF4), Color(0xFFF3FFF9))))
              .border(1.2.dp, LXR_FROST_GREEN_TEXT.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
              .padding(horizontal = 12.dp, vertical = 9.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Filled.Verified, contentDescription = null, tint = LXR_FROST_GREEN_TEXT, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = "১০০% ফ্রি ও ওপেন-সোর্স • কোনো Paid API নেই • Termux Local Build",
            color = LXR_FROST_GREEN_TEXT,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
          )
        }

        // Status feedback banner
        state.statusBanner?.let { banner ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .lxrFrostedCard(cornerRadius = 14.dp, glowColor = LXR_GLOW_BLUE)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = banner,
              color = LXR_FROST_NAVY,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.dismissBanner() }, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Filled.Close, contentDescription = "Close Banner", tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
            }
          }
        }

        // IDE Tab Switcher (4 Tabs incl. LxR- Termux)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IdeWorkspaceTab.entries.forEach { tab ->
            val active = state.activeTab == tab
            val activeGrad =
              if (tab == IdeWorkspaceTab.LXR_TERMUX) listOf(Color(0xFF38BDF8), Color(0xFF2563EB))
              else listOf(Color(0xFF8B5CF6), Color(0xFF2563EB))
            Box(
              modifier =
                Modifier
                  .widthIn(min = 96.dp)
                  .heightIn(min = 48.dp)
                  .testTag("builder_tab_${tab.name.lowercase()}")
                  .shadow(
                    elevation = if (active) 8.dp else 4.dp,
                    shape = RoundedCornerShape(14.dp),
                    spotColor = if (active) activeGrad.last().copy(alpha = 0.45f) else LXR_GLOW_SKY.copy(alpha = 0.2f),
                  )
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    if (active) Brush.linearGradient(activeGrad)
                    else LXR_FROST_CARD_BRUSH
                  )
                  .border(
                    1.2.dp,
                    if (active) Color.White.copy(alpha = 0.65f) else LXR_FROST_BLUE,
                    RoundedCornerShape(14.dp),
                  )
                  .clickable { vm.selectTab(tab) }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = tab.titleBn,
                color = if (active) Color.White else LXR_FROST_NAVY,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
              )
            }
          }
        }

        when (state.activeTab) {
          IdeWorkspaceTab.DASHBOARD ->
            IdeDashboardTab(
              state = state,
              vm = vm,
              onRequestRename = { renameTarget = it },
            )
          IdeWorkspaceTab.EDITOR -> IdeCodeEditorTab(state = state, vm = vm)
          IdeWorkspaceTab.BUILD -> IdeBuildAndTermuxTab(state = state, vm = vm)
          IdeWorkspaceTab.LXR_TERMUX ->
            LxrTermuxTerminalTab(
              state = state,
              vm = vm,
              onBack = { vm.selectTab(IdeWorkspaceTab.DASHBOARD) },
            )
        }

        OutlinedButton(
          onClick = back,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("app_builder_screen_back_btn"),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.3.dp, LXR_FROST_BLUE),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE, contentColor = LXR_FROST_NAVY),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = null,
            tint = LXR_FROST_PURPLE_TEXT,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(text = stringResource(R.string.back_to_home_label), fontWeight = FontWeight.Bold)
        }
      }
    }
  }

  state.pendingConfirmation?.let { req ->
    BuilderConfirmationDialog(
      request = req,
      onConfirm = { vm.confirmPendingAction() },
      onDismiss = { vm.dismissPendingAction() },
    )
  }

  renameTarget?.let { proj ->
    RenameProjectDialog(
      initialName = proj.name,
      onDismiss = { renameTarget = null },
      onConfirm = { newName ->
        renameTarget = null
        vm.renameProject(proj.id, newName)
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdeDashboardTab(
  state: AppBuilderUiState,
  vm: AppBuilderViewModel,
  onRequestRename: (AppBuilderProject) -> Unit,
) {
  val fieldColors =
    OutlinedTextFieldDefaults.colors(
      focusedTextColor = LXR_FROST_NAVY,
      unfocusedTextColor = LXR_FROST_NAVY,
      focusedContainerColor = Color.White,
      unfocusedContainerColor = Color(0xFFF8FBFF),
      focusedBorderColor = LXR_GLOW_BLUE,
      unfocusedBorderColor = LXR_FROST_BLUE,
      focusedLabelColor = LXR_FROST_ACCENT_TEXT,
      unfocusedLabelColor = LXR_FROST_SUBTEXT,
    )

  // Project Creation Card
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("builder_creation_card")
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = Color(0xFFA855F7))
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("🚀 নতুন অ্যাপ তৈরি করুন (Dashboard)", color = LXR_FROST_NAVY, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
      TextButton(
        onClick = { vm.startNewProjectDraft() },
        modifier = Modifier.heightIn(min = 48.dp).testTag("builder_new_project_btn"),
      ) {
        Icon(Icons.Filled.AddCircleOutline, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("New", color = LXR_FROST_ACCENT_TEXT, fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
      if (state.activeProject != null) {
        IconButton(onClick = { vm.saveActiveProjectExplicitly() }, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Filled.Save, contentDescription = "Save Project", tint = LXR_FROST_GREEN_TEXT)
        }
      }
    }

    OutlinedTextField(
      value = state.projectName,
      onValueChange = { vm.updateForm(name = it) },
      modifier = Modifier.fillMaxWidth().testTag("builder_project_name_input"),
      label = { Text("Project Name (অ্যাপের নাম)") },
      singleLine = true,
      colors = fieldColors,
    )

    OutlinedTextField(
      value = state.appDescription,
      onValueChange = { vm.updateForm(description = it) },
      modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp).testTag("builder_app_desc_input"),
      label = { Text("App Description (কী ধরনের অ্যাপ তৈরি করতে চান লিখুন)") },
      placeholder = { Text("যেমন: একটি আধুনিক ক্যালকুলেটর বা নোটস অ্যাপ যেখানে ইতিহাস সেভ থাকবে...", color = LXR_FROST_SUBTEXT) },
      maxLines = 4,
      colors = fieldColors,
    )

    Text("App Category (${AppCategory.entries.size} ধরনের অ্যাপ)", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      AppCategory.entries.forEach { cat ->
        val selected = state.category == cat
        FilterChip(
          selected = selected,
          onClick = { vm.updateForm(category = cat) },
          modifier = Modifier.testTag("builder_cat_${cat.name.lowercase()}"),
          label = { Text("${cat.titleEn} (${cat.titleBn})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
          colors =
            FilterChipDefaults.filterChipColors(
              containerColor = LXR_FROST_CHIP_BG,
              labelColor = LXR_FROST_NAVY,
              selectedContainerColor = Color(0xFF7E22CE),
              selectedLabelColor = Color.White,
            ),
        )
      }
    }

    Text("App Design Selection", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AppDesignTheme.entries.forEach { theme ->
        val selected = state.designTheme == theme
        val swatch = Color(android.graphics.Color.parseColor(theme.primaryHex))
        Row(
          modifier =
            Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(if (selected) swatch.copy(alpha = 0.16f) else LXR_FROST_CHIP_BG)
              .border(1.3.dp, if (selected) swatch else LXR_FROST_BLUE, RoundedCornerShape(12.dp))
              .clickable { vm.updateForm(designTheme = theme) }
              .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(Modifier.size(12.dp).background(swatch, CircleShape))
          Spacer(Modifier.width(6.dp))
          Text(theme.labelBn, color = LXR_FROST_NAVY, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }

    OutlinedTextField(
      value = state.packageName,
      onValueChange = { vm.updateForm(packageName = it) },
      modifier = Modifier.fillMaxWidth().testTag("builder_package_name_input"),
      label = { Text("Package Name (যেমন: com.lxr.app.myapp)") },
      singleLine = true,
      colors = fieldColors,
    )

    Text("Programming Language & UI", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      ProgrammingLanguage.entries.forEach { lang ->
        FilterChip(
          selected = state.language == lang,
          onClick = { vm.updateForm(language = lang) },
          modifier = Modifier.testTag("builder_lang_${lang.name.lowercase()}"),
          label = { Text(lang.labelBn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_GLOW_BLUE,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    Text("Minimum Android Version ও Build Type", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      AndroidApiLevel.entries.forEach { api ->
        FilterChip(
          selected = state.minSdk == api,
          onClick = { vm.updateForm(minSdk = api) },
          label = { Text("API ${api.sdkInt}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_FROST_PURPLE_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
      ApkBuildMode.entries.forEach { mode ->
        FilterChip(
          selected = state.buildMode == mode,
          onClick = { vm.updateForm(buildMode = mode) },
          label = { Text(mode.labelBn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = LXR_FROST_CHIP_BG,
            labelColor = LXR_FROST_NAVY,
            selectedContainerColor = LXR_FROST_GREEN_TEXT,
            selectedLabelColor = Color.White,
          ),
        )
      }
    }

    Button(
      onClick = { vm.requestGenerateProject() },
      enabled = !state.isGenerating && !state.isBuilding,
      shape = RoundedCornerShape(999.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).shadow(8.dp, RoundedCornerShape(999.dp), spotColor = Color(0xFF7E22CE).copy(alpha = 0.45f)).testTag("builder_generate_btn"),
      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7E22CE), contentColor = Color.White),
    ) {
      Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(
        text = if (state.isGenerating) "AI তৈরি করছে..." else "⚡ AI দিয়ে স্বয়ংক্রিয় অ্যাপ তৈরি করুন",
        fontWeight = FontWeight.Bold,
        fontSize = 13.5.sp,
      )
    }
  }

  // Live Interactive App Preview / Demo
  LxrLiveAppPreviewCard(
    appName = state.projectName,
    description = state.appDescription,
    category = state.category,
    designTheme = state.designTheme,
    isBuilding = state.isGenerating || state.isBuilding,
    stepLabel = state.termuxStepLabel,
  )

  // Project History Card
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("builder_history_card")
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Filled.History, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Project History (${state.history.size})", color = LXR_FROST_NAVY, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    }
    if (state.history.isEmpty()) {
      Text("এখনো কোনো সেভ করা প্রজেক্ট নেই।", color = LXR_FROST_SUBTEXT, fontSize = 12.sp)
    } else {
      val fmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
      state.history.forEach { proj ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(LXR_FROST_INNER_CARD_BRUSH)
              .border(1.2.dp, if (state.activeProject?.id == proj.id) LXR_GLOW_BLUE else LXR_FROST_BLUE, RoundedCornerShape(14.dp))
              .padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(proj.name, color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(
              "${proj.category.titleEn} • ${proj.language.name} • ${fmt.format(Date(proj.updatedAtMs))}",
              color = LXR_FROST_SUBTEXT,
              fontSize = 10.5.sp,
            )
            Text(proj.buildStatus.labelBn, color = LXR_FROST_GREEN_TEXT, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp)
          }
          IconButton(onClick = { vm.openProjectFromHistory(proj.id) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.FolderOpen, contentDescription = "Open Project", tint = LXR_FROST_ACCENT_TEXT)
          }
          IconButton(onClick = { onRequestRename(proj) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Edit, contentDescription = "Rename Project", tint = LXR_FROST_AMBER_TEXT)
          }
          IconButton(onClick = { vm.backupProjectZip() }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Archive, contentDescription = "Backup Project", tint = LXR_FROST_PURPLE_TEXT)
          }
          IconButton(onClick = { vm.requestDeleteProject(proj) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete Project", tint = LXR_FROST_RED_TEXT)
          }
        }
      }
    }
  }
}

@Composable
private fun RenameProjectDialog(
  initialName: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var name by remember { mutableStateOf(initialName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = CYBER_SURFACE,
    title = { Text("প্রজেক্ট Rename করুন", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("নতুন নাম") },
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
        onClick = { onConfirm(name) },
        colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
      ) { Text("সংরক্ষণ", fontWeight = FontWeight.Bold) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("বাতিল", color = LXR_FROST_ACCENT_TEXT, fontWeight = FontWeight.Bold) }
    },
  )
}
