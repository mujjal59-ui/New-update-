package com.example.builder

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.service.GitHubRepoResult
import com.example.service.LxrDownloadStorage
import com.example.service.LxrSecretRedactor
import com.example.service.LxrStorageCategory
import com.example.service.LxrUniversalApiClient
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class IdeWorkspaceTab(val titleBn: String) {
  DASHBOARD("ড্যাশবোর্ড"),
  EDITOR("কোড এডিটর"),
  BUILD("বিল্ড ও Termux"),
  LXR_TERMUX("LxR- Termux"),
}

data class AppBuilderUiState(
  val activeTab: IdeWorkspaceTab = IdeWorkspaceTab.DASHBOARD,
  val projectName: String = "Amar Calculator",
  val appDescription: String = "",
  val category: AppCategory = AppCategory.CALCULATOR,
  val designTheme: AppDesignTheme = AppDesignTheme.CYBER_NEON,
  val packageName: String = "com.lxr.appbuilder.calculator",
  val minSdk: AndroidApiLevel = AndroidApiLevel.API_26,
  val language: ProgrammingLanguage = ProgrammingLanguage.KOTLIN_COMPOSE,
  val buildMode: ApkBuildMode = ApkBuildMode.DEBUG,
  val activeProject: AppBuilderProject? = null,
  val history: List<AppBuilderProject> = emptyList(),
  val selectedFilePath: String = "",
  val editorText: String = "",
  val editorModified: Boolean = false,
  val pipelineProgress: Float = 0f,
  val currentStage: DevelopmentStage? = null,
  val replicaStage: ReplicaPipelineStage = ReplicaPipelineStage.RECON,
  val completedReplicaStages: Set<ReplicaPipelineStage> = emptySet(),
  val termuxStepLabel: String = "",
  val termuxTelemetry: TermuxCommandTelemetry = TermuxCommandTelemetry(),
  val isGenerating: Boolean = false,
  val isBuilding: Boolean = false,
  val isVerifyingApk: Boolean = false,
  val apkVerifySummaryBn: String = "",
  val consoleLogs: List<String> = emptyList(),
  val termuxStatus: TermuxEnvironmentStatus = TermuxEnvironmentStatus(),
  val errorDiagnosis: BuildErrorDiagnosis? = null,
  val lastErrorSignature: String? = null,
  val autoFixAttempts: Int = 0,
  val statusBanner: String? = null,
  val pendingConfirmation: BuilderConfirmationRequest? = null,
  val securityAudit: AppSecurityAuditReport? = null,
  val githubSearchQuery: String = "",
  val githubSearchLoading: Boolean = false,
  val githubSearchResults: List<GitHubRepoResult> = emptyList(),
  val githubSearchStatusBn: String = "",
  val lxrTermuxLiveMonitorEnabled: Boolean = true,
  val terminalLines: List<LxrTerminalLine> = emptyList(),
  val terminalCommandInput: String = "",
  val lastTerminalAutoFixSummary: String = "",
  val commandHistory: List<String> = emptyList(),
  val isTerminalFullscreen: Boolean = false,
  val showTerminalHistoryDialog: Boolean = false,
  val showTerminalNotificationsSheet: Boolean = false,
  val showTerminalEditPickerDialog: Boolean = false,
  val repairStatus: RepairLifecycleStatus? = null,
  val attemptHistory: List<FailedRepairAttempt> = emptyList(),
  val fileBackups: List<FileBackupSnapshot> = emptyList(),
  val executionRecords: List<TerminalExecutionRecord> = emptyList(),
  val lastNetworkReport: NetworkDiagnosticReport? = null,
  val lastTerminalDispatchedAtMs: Long = 0L,
  val lastTerminalCommandRun: String = "",
)

class AppBuilderViewModel(application: Application) : AndroidViewModel(application) {
  private val ctx = application.applicationContext
  private val repo = AppBuilderFileRepository(ctx)

  private val _uiState = MutableStateFlow(AppBuilderUiState())
  val uiState: StateFlow<AppBuilderUiState> = _uiState.asStateFlow()

  private var lastAppliedBridgeSeq = 0L

  init {
    refreshHistoryAndTermux()
    observeTermuxCallbacks()
    observeRuntimeBridge()
  }

  private fun observeRuntimeBridge() {
    viewModelScope.launch {
      AppBuilderRuntimeBridge.snapshot.collect { snap ->
        if (snap.versionSeq == 0L || snap.versionSeq == lastAppliedBridgeSeq) return@collect
        lastAppliedBridgeSeq = snap.versionSeq
        val history = withContext(Dispatchers.IO) { repo.loadProjectHistory() }
        val proj = snap.activeProject
        val defaultFile = pickDefaultEditorFile(proj)
        _uiState.update { state ->
          val fileKey =
            if (state.selectedFilePath.isNotBlank() && proj?.files?.containsKey(state.selectedFilePath) == true) {
              state.selectedFilePath
            } else {
              defaultFile
            }
          state.copy(
            projectName = proj?.name ?: state.projectName,
            appDescription = proj?.description ?: state.appDescription,
            category = proj?.category ?: state.category,
            designTheme = proj?.designTheme ?: state.designTheme,
            packageName = proj?.packageName ?: state.packageName,
            language = proj?.language ?: state.language,
            activeProject = proj ?: state.activeProject,
            history = history,
            selectedFilePath = fileKey,
            editorText = if (!state.editorModified && proj != null) proj.files[fileKey].orEmpty() else state.editorText,
            pipelineProgress = snap.pipelineProgress,
            currentStage = snap.currentStage ?: state.currentStage,
            replicaStage = snap.currentStage?.let { mapToReplicaStage(it) } ?: state.replicaStage,
            termuxStepLabel = snap.termuxStepLabel,
            isGenerating = snap.isGenerating,
            isBuilding = snap.isBuilding,
            consoleLogs = snap.consoleLogs.map { LxrSecretRedactor.redactSecrets(it) },
            errorDiagnosis = snap.errorDiagnosis,
            lastErrorSignature = snap.lastErrorSignature,
            autoFixAttempts = snap.autoFixAttempts,
            repairStatus = snap.repairStatus ?: state.repairStatus,
            attemptHistory = if (snap.attemptHistory.isNotEmpty()) snap.attemptHistory else state.attemptHistory,
            fileBackups = if (snap.fileBackups.isNotEmpty()) snap.fileBackups else state.fileBackups,
            lastNetworkReport = snap.lastNetworkReport ?: state.lastNetworkReport,
            statusBanner = snap.statusBanner ?: state.statusBanner,
            terminalLines =
              if (state.lxrTermuxLiveMonitorEnabled &&
                snap.termuxStepLabel.isNotBlank() &&
                (snap.isBuilding || snap.isGenerating || snap.errorDiagnosis != null)
              ) {
                val monitorLine =
                  LxrTerminalLine(
                    kind = LxrTerminalLineKind.MONITOR,
                    text = "[LxR-LIVE] ${snap.termuxStepLabel}",
                    timestampLabel = dhakaTimeLabel(),
                  )
                if (state.terminalLines.lastOrNull()?.text == monitorLine.text) state.terminalLines
                else (state.terminalLines + monitorLine).takeLast(160)
              } else {
                state.terminalLines
              },
          )
        }
      }
    }
  }

  fun onSafTreeGranted(uri: Uri?) {
    if (uri == null) return
    viewModelScope.launch(Dispatchers.IO) {
      repo.saveSafTreeUri(uri)
      val active = _uiState.value.activeProject
      val termux = TermuxBuildBridge.inspectEnvironment(ctx, repo, active)
      _uiState.update {
        it.copy(
          termuxStatus = termux,
          statusBanner = "Download ফোল্ডার SAF এক্সেস অনুমোদিত হয়েছে ✓ এখন APK ও লগ সরাসরি পড়া যাবে।",
        )
      }
    }
  }

  fun refreshHistoryAndTermux() {
    viewModelScope.launch(Dispatchers.IO) {
      val history = repo.loadProjectHistory()
      val active = _uiState.value.activeProject ?: history.firstOrNull()
      val termux = TermuxBuildBridge.inspectEnvironment(ctx, repo, active)
      _uiState.update { state ->
        val firstFile =
          if (state.selectedFilePath.isNotBlank() && active?.files?.containsKey(state.selectedFilePath) == true) {
            state.selectedFilePath
          } else {
            pickDefaultEditorFile(active)
          }
        state.copy(
          history = history,
          activeProject = active,
          termuxStatus = termux,
          selectedFilePath = firstFile,
          editorText = if (!state.editorModified) active?.files?.get(firstFile).orEmpty() else state.editorText,
          consoleLogs = if (state.consoleLogs.isEmpty()) active?.buildLogs.orEmpty() else state.consoleLogs,
        )
      }
    }
  }

  private fun observeTermuxCallbacks() {
    viewModelScope.launch {
      TermuxBuildBridge.liveResults.collect { res ->
        val combinedLog =
          buildString {
            if (res.stdout.isNotBlank()) appendLine(res.stdout)
            if (res.stderr.isNotBlank()) appendLine(res.stderr)
            if (res.errmsg.isNotBlank()) appendLine(res.errmsg)
          }.trim()

        if (res.projectId == "lxr_termux_terminal") {
          val kind = if (res.exitCode == 0) LxrTerminalLineKind.SUCCESS else LxrTerminalLineKind.ERROR
          val elapsed =
            _uiState.value.lastTerminalDispatchedAtMs
              .takeIf { it > 0L }
              ?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) }
              ?: 0L
          val record =
            TerminalExecutionRecord(
              command = _uiState.value.lastTerminalCommandRun.ifBlank { "termux-command" },
              stdout = LxrSecretRedactor.redactSecrets(res.stdout),
              stderr = LxrSecretRedactor.redactSecrets(listOf(res.stderr, res.errmsg).filter { it.isNotBlank() }.joinToString("\n")),
              exitCode = res.exitCode,
              durationMs = elapsed,
              buildResult = if (res.exitCode == 0) "SUCCEEDED" else "FAILED",
              newErrors = if (res.exitCode != 0) combinedLog.take(300) else "",
              verificationStatus = if (res.exitCode == 0) "VERIFIED" else "FAILED",
              timestampLabel = dhakaTimeLabel(),
            )
          val lines =
            if (combinedLog.isBlank()) {
              listOf(
                LxrTerminalLine(
                  kind = kind,
                  text = "Process exited (${res.exitCode}) in ${elapsed}ms",
                  timestampLabel = dhakaTimeLabel(),
                )
              )
            } else {
              combinedLog.lines().filter { it.isNotBlank() }.takeLast(45).map { line ->
                LxrTerminalLine(
                  kind = kind,
                  text = LxrSecretRedactor.redactSecrets(line),
                  timestampLabel = dhakaTimeLabel(),
                )
              }
            }
          _uiState.update { cur ->
            cur.copy(
              executionRecords = (cur.executionRecords + record).takeLast(30),
              termuxTelemetry =
                cur.termuxTelemetry.copy(
                  state = if (res.exitCode == 0) TermuxExecutionState.SUCCEEDED else TermuxExecutionState.FAILED,
                  exitCode = res.exitCode,
                  finishedAtLabel = dhakaTimeLabel(),
                ),
            )
          }
          appendTerminalLines(lines)
          if (res.exitCode != 0 &&
            _uiState.value.lxrTermuxLiveMonitorEnabled &&
            _uiState.value.repairStatus != RepairLifecycleStatus.BLOCKED
          ) {
            runCommandAutoFixAndRebuild(rebuildAfterFix = false)
          }
          return@collect
        }

        val project = _uiState.value.activeProject ?: return@collect
        if (res.projectId.isNotBlank() && res.projectId != project.id) return@collect
        if (_uiState.value.isBuilding) {
          // AppBuilderRuntimeBridge is already handling the active Termux poll/callback cycle
          return@collect
        }

        if (res.exitCode == 0) {
          verifyAndFinalizeSharedBuild(extraLog = combinedLog)
        } else {
          handleBuildFailureLog(
            combinedLog.ifBlank { "Termux বিল্ড ব্যর্থ হয়েছে (Exit Code: ${res.exitCode})" }
          )
        }
      }
    }
  }

  fun selectTab(tab: IdeWorkspaceTab) {
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun clearConsoleLogs() {
    _uiState.update { it.copy(consoleLogs = emptyList(), termuxStepLabel = "লগ পরিষ্কার করা হয়েছে") }
  }

  fun updateForm(
    name: String? = null,
    description: String? = null,
    category: AppCategory? = null,
    designTheme: AppDesignTheme? = null,
    packageName: String? = null,
    minSdk: AndroidApiLevel? = null,
    language: ProgrammingLanguage? = null,
    buildMode: ApkBuildMode? = null,
  ) {
    _uiState.update { s ->
      val nextCat = category ?: s.category
      val nextName = name ?: s.projectName
      val autoPkg =
        if (category != null && packageName == null) {
          "com.lxr.appbuilder.${nextCat.name.lowercase().replace("_", "")}"
        } else {
          packageName ?: s.packageName
        }
      s.copy(
        projectName = nextName,
        appDescription = description ?: s.appDescription,
        category = nextCat,
        designTheme = designTheme ?: s.designTheme,
        packageName = autoPkg,
        minSdk = minSdk ?: s.minSdk,
        language = language ?: s.language,
        buildMode = buildMode ?: s.buildMode,
      )
    }
  }

  fun startNewProjectDraft() {
    _uiState.update {
      it.copy(
        activeTab = IdeWorkspaceTab.DASHBOARD,
        projectName = "New LXR App",
        appDescription = "",
        packageName = "com.lxr.appbuilder.customapp",
        errorDiagnosis = null,
        statusBanner = "নতুন প্রজেক্টের তথ্য লিখে 'AI দিয়ে অ্যাপ তৈরি করুন' চাপুন।",
      )
    }
  }

  fun requestGenerateProject() {
    val state = _uiState.value
    val targetName = state.projectName.trim().ifBlank { state.category.titleEn }
    viewModelScope.launch(Dispatchers.IO) {
      val exists = repo.hasExistingProjectNamed(targetName, excludingId = state.activeProject?.id)
      if (exists) {
        _uiState.update {
          it.copy(
            pendingConfirmation =
              BuilderConfirmationRequest.OverwriteExistingProject(targetName) {
                executeGenerateProject()
              }
          )
        }
      } else {
        executeGenerateProject()
      }
    }
  }

  private fun executeGenerateProject() {
    val s = _uiState.value
    val name = s.projectName.trim().ifBlank { s.category.titleEn }
    val desc = s.appDescription.trim().ifBlank { s.category.defaultFeatureHint }
    val draft =
      AppBuilderProject(
        name = name,
        description = desc,
        category = s.category,
        designTheme = s.designTheme,
        packageName = AppProjectTemplates.sanitizePackageName(s.packageName, name),
        minSdk = s.minSdk,
        language = s.language,
        buildMode = s.buildMode,
      )

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isGenerating = true,
          pipelineProgress = 0.05f,
          currentStage = DevelopmentStage.REQUIREMENT_ANALYSIS,
          replicaStage = ReplicaPipelineStage.RECON,
          completedReplicaStages = emptySet(),
          termuxStepLabel = "সোর্স কোড ও ডিজাইন তৈরি হচ্ছে...",
          termuxTelemetry =
            TermuxCommandTelemetry(
              commandPreview = "generate_android_project(${draft.slug})",
              workingDir = "~/storage/downloads/LxR/Apps/${draft.slug}",
              outputMode = "Buffered Callback",
              state = TermuxExecutionState.RUNNING,
              startedAtLabel = dhakaTimeLabel(),
              apkVariantLabel = "${draft.buildMode.labelBn} (debugConfig)",
            ),
          consoleLogs = listOf("▶ স্বয়ংক্রিয় অ্যাপ ডেভেলপমেন্ট পাইপলাইন শুরু হয়েছে..."),
          errorDiagnosis = null,
          lastErrorSignature = null,
          autoFixAttempts = 0,
          statusBanner = null,
          activeTab = IdeWorkspaceTab.BUILD,
        )
      }

      try {
        val completed =
          withContext(Dispatchers.Default) {
            AppProjectGenerator.runAutomaticDevelopmentPipeline(draft, context = ctx) { stage, prog, logLine ->
              val mapped = mapToReplicaStage(stage)
              val safeLog = LxrSecretRedactor.redactSecrets(logLine)
              _uiState.update { cur ->
                val nextDone = cur.completedReplicaStages + cur.replicaStage
                cur.copy(
                  currentStage = stage,
                  replicaStage = mapped,
                  completedReplicaStages = if (mapped == ReplicaPipelineStage.RECON) emptySet() else nextDone,
                  pipelineProgress = prog,
                  consoleLogs = (cur.consoleLogs + safeLog).takeLast(140),
                )
              }
            }
          }

        val saved = withContext(Dispatchers.IO) { repo.saveProject(completed) }
        val sharedSync = withContext(Dispatchers.IO) { TermuxBuildBridge.syncProjectToSharedWorkspace(repo, saved) }
        val termux = withContext(Dispatchers.IO) { TermuxBuildBridge.inspectEnvironment(ctx, repo, saved) }
        val history = withContext(Dispatchers.IO) { repo.loadProjectHistory() }
        val defaultFile = pickDefaultEditorFile(saved)
        val stageSet =
          ReplicaPipelineStage.entries.filter { it.stepNumber <= ReplicaPipelineStage.LAUNCH.stepNumber }.toSet()
        withContext(Dispatchers.IO) {
          persistStagesJson(saved, ReplicaPipelineStage.LAUNCH, stageSet)
        }

        _uiState.update { cur ->
          val syncMsg =
            sharedSync.fold(
              onSuccess = { "✓ ফাইল Download ফোল্ডারে সেভ হয়েছে: ${it.absolutePath}" },
              onFailure = { "⚠ Shared Sync নোট: ${it.message}" },
            )
          cur.copy(
            isGenerating = false,
            pipelineProgress = 1f,
            replicaStage = ReplicaPipelineStage.LAUNCH,
            completedReplicaStages = stageSet,
            termuxStepLabel = "প্রজেক্ট কোড তৈরি সম্পন্ন ✓",
            termuxTelemetry =
              cur.termuxTelemetry.copy(
                state = TermuxExecutionState.SUCCEEDED,
                exitCode = 0,
                finishedAtLabel = dhakaTimeLabel(),
                changedFilesSummary = "${saved.files.size} files (${saved.language.extension})",
              ),
            activeProject = saved,
            history = history,
            termuxStatus = termux,
            selectedFilePath = defaultFile,
            editorText = saved.files[defaultFile].orEmpty(),
            editorModified = false,
            consoleLogs = (cur.consoleLogs + LxrSecretRedactor.redactSecrets(syncMsg)).takeLast(140),
            statusBanner = "'${saved.name}' এর সম্পূর্ণ সোর্স কোড ও প্রজেক্ট তৈরি সম্পন্ন ✓",
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        val safeErr = LxrSecretRedactor.redactSecrets(e.message ?: "Unknown error")
        _uiState.update { cur ->
          cur.copy(
            isGenerating = false,
            termuxTelemetry =
              cur.termuxTelemetry.copy(
                state = TermuxExecutionState.FAILED,
                exitCode = 1,
                finishedAtLabel = dhakaTimeLabel(),
              ),
            consoleLogs = (cur.consoleLogs + "✗ জেনারেশন ত্রুটি: $safeErr").takeLast(140),
            statusBanner = "প্রজেক্ট জেনারেশনে সমস্যা: $safeErr",
          )
        }
      }
    }
  }

  fun openProjectFromHistory(projectId: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val target = repo.loadProjectHistory().firstOrNull { it.id == projectId } ?: return@launch
      val termux = TermuxBuildBridge.inspectEnvironment(ctx, repo, target)
      val fileKey = pickDefaultEditorFile(target)
      _uiState.update {
        it.copy(
          activeProject = target,
          projectName = target.name,
          appDescription = target.description,
          category = target.category,
          designTheme = target.designTheme,
          packageName = target.packageName,
          minSdk = target.minSdk,
          language = target.language,
          buildMode = target.buildMode,
          selectedFilePath = fileKey,
          editorText = target.files[fileKey].orEmpty(),
          editorModified = false,
          consoleLogs = target.buildLogs,
          termuxStatus = termux,
          errorDiagnosis = target.lastDiagnosis,
          activeTab = IdeWorkspaceTab.EDITOR,
          statusBanner = "প্রজেক্ট '${target.name}' খোলা হয়েছে",
        )
      }
    }
  }

  fun saveActiveProjectExplicitly() {
    val curProject = _uiState.value.activeProject ?: return
    val fileKey = _uiState.value.selectedFilePath
    val updatedFiles =
      if (fileKey.isNotBlank() && _uiState.value.editorModified) {
        curProject.files.toMutableMap().apply { put(fileKey, _uiState.value.editorText) }
      } else {
        curProject.files
      }
    viewModelScope.launch(Dispatchers.IO) {
      val saved = repo.saveProject(curProject.copy(files = updatedFiles))
      TermuxBuildBridge.syncProjectToSharedWorkspace(repo, saved)
      val history = repo.loadProjectHistory()
      _uiState.update {
        it.copy(
          activeProject = saved,
          history = history,
          editorModified = false,
          statusBanner = "প্রজেক্ট ও কোড সংরক্ষণ সম্পন্ন ✓",
        )
      }
    }
  }

  fun renameProject(projectId: String, newName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val updated = repo.renameProject(projectId, newName) ?: return@launch
      val history = repo.loadProjectHistory()
      _uiState.update { state ->
        state.copy(
          history = history,
          activeProject = if (state.activeProject?.id == projectId) updated else state.activeProject,
          projectName = if (state.activeProject?.id == projectId) updated.name else state.projectName,
          statusBanner = "প্রজেক্টের নাম '${updated.name}' এ পরিবর্তন হয়েছে ✓",
        )
      }
    }
  }

  fun requestDeleteProject(project: AppBuilderProject) {
    _uiState.update {
      it.copy(pendingConfirmation = BuilderConfirmationRequest.DeleteProject(project.id, project.name))
    }
  }

  fun selectEditorFile(filePath: String) {
    val project = _uiState.value.activeProject ?: return
    _uiState.update {
      it.copy(
        selectedFilePath = filePath,
        editorText = project.files[filePath].orEmpty(),
        editorModified = false,
      )
    }
  }

  fun updateEditorText(newText: String) {
    _uiState.update { it.copy(editorText = newText, editorModified = true) }
  }

  fun requestSaveEditedFile() {
    val s = _uiState.value
    if (s.selectedFilePath.isBlank()) return
    _uiState.update {
      it.copy(
        pendingConfirmation =
          BuilderConfirmationRequest.OverwriteEditedFile(s.selectedFilePath, s.editorText)
      )
    }
  }

  fun addCustomCodeFile(relativePath: String) {
    val clean = relativePath.trim().trimStart('/').replace("..", "")
    if (clean.isBlank()) return
    val project = _uiState.value.activeProject ?: return
    if (project.files.containsKey(clean)) {
      _uiState.update {
        it.copy(
          pendingConfirmation =
            BuilderConfirmationRequest.OverwriteEditedFile(clean, project.files[clean].orEmpty())
        )
      }
      return
    }
    val nextFiles = project.files.toMutableMap().apply { put(clean, "// New file: $clean\n") }
    viewModelScope.launch(Dispatchers.IO) {
      val saved = repo.saveProject(project.copy(files = nextFiles))
      _uiState.update {
        it.copy(
          activeProject = saved,
          selectedFilePath = clean,
          editorText = saved.files[clean].orEmpty(),
          editorModified = false,
          statusBanner = "নতুন ফাইল '$clean' যোগ করা হয়েছে ✓",
        )
      }
    }
  }

  fun requestDeleteCodeFile(filePath: String) {
    if (filePath.isBlank()) return
    _uiState.update { it.copy(pendingConfirmation = BuilderConfirmationRequest.DeleteCodeFile(filePath)) }
  }

  fun confirmPendingAction() {
    val pending = _uiState.value.pendingConfirmation ?: return
    _uiState.update { it.copy(pendingConfirmation = null) }
    when (pending) {
      is BuilderConfirmationRequest.DeleteProject -> {
        viewModelScope.launch(Dispatchers.IO) {
          repo.deleteProject(pending.projectId)
          val history = repo.loadProjectHistory()
          _uiState.update { state ->
            val nextActive =
              if (state.activeProject?.id == pending.projectId) history.firstOrNull() else state.activeProject
            val nextFile = pickDefaultEditorFile(nextActive)
            state.copy(
              history = history,
              activeProject = nextActive,
              selectedFilePath = nextFile,
              editorText = nextActive?.files?.get(nextFile).orEmpty(),
              statusBanner = "প্রজেক্ট '${pending.projectName}' মুছে ফেলা হয়েছে।",
            )
          }
        }
      }
      is BuilderConfirmationRequest.DeleteCodeFile -> {
        val project = _uiState.value.activeProject ?: return
        val nextFiles = project.files.toMutableMap().apply { remove(pending.filePath) }
        viewModelScope.launch(Dispatchers.IO) {
          val saved = repo.saveProject(project.copy(files = nextFiles))
          val nextFile = pickDefaultEditorFile(saved)
          _uiState.update {
            it.copy(
              activeProject = saved,
              selectedFilePath = nextFile,
              editorText = saved.files[nextFile].orEmpty(),
              editorModified = false,
              statusBanner = "ফাইল '${pending.filePath}' মুছে ফেলা হয়েছে।",
            )
          }
        }
      }
      is BuilderConfirmationRequest.OverwriteExistingProject -> pending.onConfirmAction()
      is BuilderConfirmationRequest.DeployProject -> pending.onConfirmDeploy()
      is BuilderConfirmationRequest.SensitiveTerminalOrPatchAction -> pending.onApprove()
      is BuilderConfirmationRequest.OverwriteEditedFile -> {
        val project = _uiState.value.activeProject ?: return
        val nextFiles = project.files.toMutableMap().apply { put(pending.filePath, pending.newContent) }
        val prevContent = project.files[pending.filePath]
        viewModelScope.launch(Dispatchers.IO) {
          val saved = repo.saveProject(project.copy(files = nextFiles))
          TermuxBuildBridge.syncProjectToSharedWorkspace(repo, saved)
          _uiState.update {
            it.copy(
              activeProject = saved,
              editorModified = false,
              fileBackups =
                if (prevContent != null) (it.fileBackups + FileBackupSnapshot(pending.filePath, prevContent, reason = "Before editor save")).takeLast(25)
                else it.fileBackups,
              statusBanner = "'${pending.filePath}' সংরক্ষণ করা হয়েছে ✓",
            )
          }
        }
      }
    }
  }

  fun dismissPendingAction() {
    _uiState.update { it.copy(pendingConfirmation = null) }
  }

  fun requestDeployProject() {
    val project = _uiState.value.activeProject ?: return
    _uiState.update {
      it.copy(
        pendingConfirmation =
          BuilderConfirmationRequest.DeployProject(project.name) {
            val doneSet = _uiState.value.completedReplicaStages + ReplicaPipelineStage.DEPLOY
            _uiState.update { cur ->
              cur.copy(
                replicaStage = ReplicaPipelineStage.DEPLOY,
                completedReplicaStages = doneSet,
                statusBanner = "'${project.name}' Deploy অনুমোদিত হয়েছে ✓",
              )
            }
            viewModelScope.launch(Dispatchers.IO) {
              persistStagesJson(project, ReplicaPipelineStage.DEPLOY, doneSet)
            }
            val apk = project.apkResult
            if (apk.exists && apk.apkFilePath.isNotBlank()) {
              val err = installBuiltApk()
              if (err != null) {
                _uiState.update { cur -> cur.copy(statusBanner = err) }
              }
            }
          }
      )
    }
  }

  fun syncAndBuildViaTermux() {
    val project = _uiState.value.activeProject ?: return
    _uiState.update {
      it.copy(
        isBuilding = true,
        errorDiagnosis = null,
        repairStatus = RepairLifecycleStatus.REBUILDING,
        attemptHistory = emptyList(),
        replicaStage = ReplicaPipelineStage.LAUNCH,
        termuxStepLabel = "Termux বিল্ড শুরু হচ্ছে...",
        termuxTelemetry =
          TermuxCommandTelemetry(
            commandPreview = "bash build_lxr_app.sh (${project.buildMode.gradleTask})",
            workingDir = "~/storage/downloads/LxR/Apps/${project.slug}",
            outputMode = "Buffered Callback",
            state = TermuxExecutionState.RUNNING,
            startedAtLabel = dhakaTimeLabel(),
            changedFilesSummary = "${project.files.size} files",
            apkVariantLabel =
              when (project.buildMode) {
                ApkBuildMode.PLAY_STORE_AAB -> "Play Store AAB (.aab)"
                ApkBuildMode.RELEASE -> "Release APK"
                ApkBuildMode.DEBUG -> "Debug APK (debugConfig)"
              },
          ),
        activeTab = if (it.activeTab == IdeWorkspaceTab.LXR_TERMUX) IdeWorkspaceTab.LXR_TERMUX else IdeWorkspaceTab.BUILD,
      )
    }
    AppBuilderRuntimeBridge.startUiBuildMonitor(ctx, project, narrateByVoice = true, resetSessionHistory = true)
  }

  fun verifyAndFinalizeSharedBuild(extraLog: String = "") {
    val project = _uiState.value.activeProject ?: return
    _uiState.update {
      it.copy(
        isVerifyingApk = true,
        apkVerifySummaryBn = "APK ও Termux বিল্ড লগ যাচাই চলছে...",
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      val (diskLog, parsedJson, foundApk) = TermuxBuildBridge.readSharedBuildArtifacts(repo, project)
      val mergedLogs = buildList {
        addAll(_uiState.value.consoleLogs)
        if (!diskLog.isNullOrBlank()) {
          addAll(diskLog.lines().filter { it.isNotBlank() }.takeLast(25))
        } else if (extraLog.isNotBlank()) {
          addAll(extraLog.lines().filter { it.isNotBlank() }.takeLast(20))
        }
      }.map { LxrSecretRedactor.redactSecrets(it) }.distinct().takeLast(140)

      if (foundApk != null && foundApk.exists) {
        val exportName =
          if (project.buildMode == ApkBuildMode.PLAY_STORE_AAB) "${project.slug}-playstore.aab"
          else "${project.slug}-${project.buildMode.name.lowercase()}.apk"
        val savedDownload = repo.saveApkToDownloads(File(foundApk.apkFilePath), exportName, project.slug).getOrDefault(foundApk.downloadExportPath)
        val verified = foundApk.copy(downloadExportPath = savedDownload)
        val updated =
          repo.saveProject(
            project.copy(
              buildStatus = BuildStatus.SUCCESS,
              buildLogs = mergedLogs,
              apkResult = verified,
              lastDiagnosis = null,
            )
          )
        val doneSet =
          _uiState.value.completedReplicaStages +
            ReplicaPipelineStage.entries.filter { it.stepNumber <= ReplicaPipelineStage.LAUNCH.stepNumber }
        persistStagesJson(updated, ReplicaPipelineStage.LAUNCH, doneSet)
        val history = repo.loadProjectHistory()
        val kb = verified.sizeBytes / 1024
        _uiState.update {
          it.copy(
            isBuilding = false,
            isVerifyingApk = false,
            apkVerifySummaryBn = "Verified APK ✓ ($kb KB • $exportName)",
            activeProject = updated,
            history = history,
            replicaStage = ReplicaPipelineStage.LAUNCH,
            completedReplicaStages = doneSet,
            consoleLogs = mergedLogs,
            errorDiagnosis = null,
            termuxStepLabel = "APK তৈরি ও যাচাই সম্পন্ন ✓",
            termuxTelemetry =
              it.termuxTelemetry.copy(
                state = TermuxExecutionState.SUCCEEDED,
                exitCode = 0,
                finishedAtLabel = dhakaTimeLabel(),
                changedFilesSummary = "${updated.files.size} files",
              ),
            statusBanner = "APK সফলভাবে যাচাই হয়েছে ($kb KB) ✓",
          )
        }
      } else {
        val isFailed =
          parsedJson?.status.equals("failed", ignoreCase = true) ||
            (!diskLog.isNullOrBlank() &&
              (diskLog.contains("BUILD FAILED") || diskLog.contains("ERROR:", ignoreCase = true)))
        if (isFailed) {
          _uiState.update {
            it.copy(
              isVerifyingApk = false,
              apkVerifySummaryBn = "বিল্ড ব্যর্থ হয়েছে (Exit ${parsedJson?.exitCode ?: -1}) — নিচের Error Panel দেখুন।",
            )
          }
          handleBuildFailureLog(diskLog ?: "Termux বিল্ড ব্যর্থ হয়েছে (Exit ${parsedJson?.exitCode ?: -1})")
        } else {
          _uiState.update {
            it.copy(
              isBuilding = false,
              isVerifyingApk = false,
              apkVerifySummaryBn = "এখনো APK পাওয়া যায়নি — Termux বিল্ড শেষ হলে অথবা Download SAF অনুমতি দিয়ে পুনরায় যাচাই করুন।",
              consoleLogs = mergedLogs,
              statusBanner = "Termux বিল্ড শেষ হলে অথবা Download ফোল্ডার SAF অনুমোদন দিয়ে পুনরায় যাচাই করুন।",
            )
          }
        }
      }
    }
  }

  fun handleBuildFailureLog(errorLog: String) {
    val project = _uiState.value.activeProject ?: return
    val redactedError = LxrSecretRedactor.redactSecrets(errorLog)
    viewModelScope.launch(Dispatchers.IO) {
      val termuxStatus = TermuxBuildBridge.inspectEnvironment(ctx, repo, project)
      val sharedDir = repo.sharedWorkspaceDir(project.slug)
      val priorHistory = _uiState.value.attemptHistory
      val repair =
        LxrRootCauseRepairEngine.runRootCauseRepair(
          project = project,
          errorLog = redactedError,
          failedCommand = _uiState.value.lastTerminalCommandRun.ifBlank { project.buildMode.gradleTask },
          attemptHistory = priorHistory,
          sharedDir = sharedDir,
          termuxStatus = termuxStatus,
          context = ctx,
        )
      val diagnosis = repair.diagnosis
      val newHistory = (priorHistory + repair.newAttemptRecord).takeLast(20)
      val newBackups = (_uiState.value.fileBackups + repair.backups).takeLast(25)

      val updatedProject =
        repo.saveProject(
          project.copy(
            files = repair.updatedFiles,
            buildStatus = if (diagnosis.autoFixApplied && !repair.blockedByAntiLoop) BuildStatus.AUTO_FIXING else BuildStatus.FAILED,
            buildLogs = (_uiState.value.consoleLogs + redactedError.lines().takeLast(20)).map { LxrSecretRedactor.redactSecrets(it) }.takeLast(140),
            lastDiagnosis = diagnosis,
          )
        )
      TermuxBuildBridge.syncProjectToSharedWorkspace(repo, updatedProject)

      _uiState.update {
        val nextPending =
          if (diagnosis.requiresUserApproval) {
            BuilderConfirmationRequest.SensitiveTerminalOrPatchAction(
              actionTitle = "সতর্কতা — প্যাচ অনুমোদন প্রয়োজন",
              actionDetails = diagnosis.approvalReasonBn,
              onApprove = { runCommandAutoFixAndRebuild(rebuildAfterFix = false) },
            )
          } else {
            it.pendingConfirmation
          }
        it.copy(
          isBuilding = false,
          activeProject = updatedProject,
          errorDiagnosis = diagnosis,
          lastErrorSignature = diagnosis.errorFingerprint,
          autoFixAttempts = newHistory.size,
          repairStatus = diagnosis.repairStatus,
          attemptHistory = newHistory,
          fileBackups = newBackups,
          pendingConfirmation = nextPending,
          consoleLogs = updatedProject.buildLogs,
          termuxTelemetry =
            it.termuxTelemetry.copy(
              state = TermuxExecutionState.FAILED,
              exitCode = 1,
              finishedAtLabel = dhakaTimeLabel(),
            ),
          statusBanner =
            when {
              repair.blockedByAntiLoop -> diagnosis.suggestedFixBn
              diagnosis.requiresUserApproval -> diagnosis.approvalReasonBn
              diagnosis.autoFixApplied -> "Root-Cause ফিক্স প্রয়োগ ও যাচাই হয়েছে — এখন Build দিন।"
              else -> diagnosis.rootCauseBn
            },
        )
      }
    }
  }

  fun requestAiAutoRepair(rebuildAfterFix: Boolean = false) {
    val project = _uiState.value.activeProject ?: return
    val diagSnippet = _uiState.value.errorDiagnosis?.rawLogSnippet.orEmpty()
    val errorLog =
      listOf(diagSnippet, _uiState.value.consoleLogs.takeLast(35).joinToString("\n"))
        .filter { it.isNotBlank() }
        .joinToString("\n")
        .ifBlank { "Build failed in Termux (${project.slug})" }
    val priorHistory = _uiState.value.attemptHistory
    val nextAttempt = priorHistory.size + 1

    _uiState.update {
      it.copy(
        repairStatus = RepairLifecycleStatus.INVESTIGATING,
        statusBanner = "🤖 সোর্স ফাইল পরিদর্শন ও স্ট্রাকচার্ড Gemini AI রিপিয়ার চলছে...",
        termuxStepLabel = "INVESTIGATING & ROOT CAUSE CHECK...",
      )
    }

    viewModelScope.launch(Dispatchers.IO) {
      val sharedDir = repo.sharedWorkspaceDir(project.slug)
      val result =
        AutoErrorFixer.autoRepairWithAi(
          context = getApplication(),
          project = project,
          errorLog = errorLog,
          attemptCount = nextAttempt,
          attemptHistory = priorHistory,
          sharedDir = sharedDir,
        )
      result.fold(
        onSuccess = { (diag, repairedFiles) ->
          if (diag.repairStatus == RepairLifecycleStatus.BLOCKED) {
            _uiState.update { cur ->
              cur.copy(
                errorDiagnosis = diag,
                repairStatus = RepairLifecycleStatus.BLOCKED,
                termuxStepLabel = "BLOCKED: পুনরাবৃত্ত ত্রুটি রোধ",
                statusBanner = diag.suggestedFixBn,
              )
            }
            appendTerminalLines(
              listOf(
                LxrTerminalLine(LxrTerminalLineKind.ERROR, "[BLOCKED] ${diag.rootCauseBn}", dhakaTimeLabel()),
                LxrTerminalLine(LxrTerminalLineKind.OUTPUT, diag.suggestedFixBn, dhakaTimeLabel()),
              )
            )
            return@fold
          }

          val changedBackups =
            repairedFiles.mapNotNull { (path, newContent) ->
              val old = project.files[path]
              if (old != null && old != newContent) {
                FileBackupSnapshot(path, old, reason = "Before AI Root-Cause Repair #$nextAttempt")
              } else null
            }

          val updated =
            repo.saveProject(
              project.copy(
                files = repairedFiles,
                buildStatus = BuildStatus.AUTO_FIXING,
                lastDiagnosis = diag,
              )
            )
          TermuxBuildBridge.syncProjectToSharedWorkspace(repo, updated)
          val selectedPath = _uiState.value.selectedFilePath
          val updatedEditor = updated.files[selectedPath] ?: _uiState.value.editorText
          _uiState.update {
            it.copy(
              activeProject = updated,
              editorText = updatedEditor,
              errorDiagnosis = diag,
              repairStatus = diag.repairStatus,
              fileBackups = (it.fileBackups + changedBackups).takeLast(25),
              autoFixAttempts = nextAttempt,
              termuxStepLabel = "${diag.repairStatus.badgeText} ✓",
              statusBanner = "🤖 ${diag.suggestedFixBn}",
            )
          }
          appendTerminalLines(
            listOfNotNull(
              LxrTerminalLine(LxrTerminalLineKind.AUTO_FIX, "[${diag.repairStatus.badgeText}] ${diag.rootCauseBn}", dhakaTimeLabel()),
              LxrTerminalLine(LxrTerminalLineKind.SUCCESS, diag.suggestedFixBn, dhakaTimeLabel()),
              diag.patchDiffPreview.takeIf { it.isNotBlank() }?.let {
                LxrTerminalLine(LxrTerminalLineKind.MONITOR, it, dhakaTimeLabel())
              },
            )
          )
          if (rebuildAfterFix && diag.autoFixApplied) {
            withContext(Dispatchers.Main) { syncAndBuildViaTermux() }
          }
        },
        onFailure = { err ->
          val errMsg = err.message ?: "AI থেকে বৈধ প্যাচ পাওয়া যায়নি"
          val site = LxrRootCauseRepairEngine.parseErrorSite(errorLog, project)
          val cat = LxrRootCauseRepairEngine.classifyErrorCategory(errorLog, site)
          val fp = LxrRootCauseRepairEngine.computeNormalizedFingerprint(errorLog, cat, site)
          val failedRec =
            FailedRepairAttempt(
              fingerprint = fp,
              category = cat,
              rootCause = errMsg,
              failedCommand = "ai-fix",
              affectedFile = site.relativeFilePath,
              lineNumber = site.lineNumber,
              attemptNumber = nextAttempt,
              attemptedSolution = "Gemini Structured AI Repair",
              previousResult = "FAILED: $errMsg",
            )
          _uiState.update {
            it.copy(
              repairStatus = RepairLifecycleStatus.FAILED,
              attemptHistory = (it.attemptHistory + failedRec).takeLast(20),
              termuxStepLabel = "FAILED: AI রিপিয়ার সম্পন্ন হয়নি",
              statusBanner = "AI রিপিয়ার ব্যর্থ: $errMsg",
            )
          }
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "[FAILED] AI Repair: $errMsg", dhakaTimeLabel()))
          )
        },
      )
    }
  }

  fun downloadSourceCodeZip() {
    val project = _uiState.value.activeProject ?: return
    viewModelScope.launch(Dispatchers.IO) {
      val res = repo.createProjectZipBackup(project, includeBackupSuffix = false)
      _uiState.update {
        it.copy(
          statusBanner =
            res.fold(
              onSuccess = { (_, pub) -> "Source Code ZIP সেভ হয়েছে: $pub ✓" },
              onFailure = { err -> "ZIP ডাউনলোড ব্যর্থ: ${err.message}" },
            )
        )
      }
    }
  }

  fun backupProjectZip() {
    val project = _uiState.value.activeProject ?: return
    viewModelScope.launch(Dispatchers.IO) {
      val res = repo.createProjectZipBackup(project, includeBackupSuffix = true)
      _uiState.update {
        it.copy(
          statusBanner =
            res.fold(
              onSuccess = { (_, pub) -> "Project Backup সংরক্ষিত: $pub ✓" },
              onFailure = { err -> "Backup ব্যর্থ: ${err.message}" },
            )
        )
      }
    }
  }

  fun runDirectTermuxCommand(rawCommand: String) {
    val cmd = rawCommand.trim()
    if (cmd.isBlank()) {
      _uiState.update { it.copy(statusBanner = "Termux-এ চালানোর জন্য একটি কমান্ড লিখুন।") }
      return
    }
    val safeLabel = LxrSecretRedactor.redactSecrets(cmd.take(100))
    val activeSlug = _uiState.value.activeProject?.slug ?: "workspace"
    _uiState.update { cur ->
      cur.copy(
        consoleLogs = (cur.consoleLogs + "▶ Termux cmd: $safeLabel").takeLast(140),
        termuxTelemetry =
          cur.termuxTelemetry.copy(
            commandPreview = safeLabel,
            workingDir = "~/storage/downloads/LxR/Apps/$activeSlug",
            outputMode = "Buffered Callback",
            state = TermuxExecutionState.RUNNING,
            exitCode = null,
            startedAtLabel = dhakaTimeLabel(),
            finishedAtLabel = "",
          ),
        statusBanner = "Termux কমান্ড চালানো হচ্ছে...",
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      val acc = com.example.service.RiyaAccessibilityService.instance
      val resultText =
        if (!TermuxBuildBridge.isPackageInstalled(ctx, TermuxBuildBridge.TERMUX_PACKAGE)) {
          "✗ Termux অ্যাপ ইনস্টল করা নেই।"
        } else if (acc != null && com.example.service.Keep.accessibilityOn(ctx)) {
          acc.executeTermuxCommandViaUi(ctx, cmd)
        } else {
          val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
          cm?.setPrimaryClip(android.content.ClipData.newPlainText("Termux Cmd", cmd))
          TermuxBuildBridge.openTermuxApp(ctx)
          "✓ কমান্ড ক্লিপবোর্ডে কপি করে Termux খোলা হয়েছে (সরাসরি পেস্ট অটোমেশনের জন্য Accessibility চালু করুন)।"
        }
      val redactedResult = LxrSecretRedactor.redactSecrets(resultText)
      val failed = redactedResult.startsWith("✗")
      _uiState.update { cur ->
        cur.copy(
          consoleLogs = (cur.consoleLogs + redactedResult).takeLast(140),
          termuxTelemetry =
            cur.termuxTelemetry.copy(
              state = if (failed) TermuxExecutionState.FAILED else TermuxExecutionState.SUCCEEDED,
              exitCode = if (failed) 1 else 0,
              finishedAtLabel = dhakaTimeLabel(),
            ),
          statusBanner = redactedResult.take(120),
        )
      }
    }
  }

  fun updateLxrTermuxInput(commandText: String) {
    _uiState.update { it.copy(terminalCommandInput = commandText) }
  }

  fun toggleTerminalFullscreen() {
    _uiState.update { it.copy(isTerminalFullscreen = !it.isTerminalFullscreen) }
  }

  fun setTerminalFullscreen(fullscreen: Boolean) {
    _uiState.update { it.copy(isTerminalFullscreen = fullscreen) }
  }

  fun setShowTerminalHistoryDialog(show: Boolean) {
    _uiState.update { it.copy(showTerminalHistoryDialog = show) }
  }

  fun setShowTerminalNotificationsSheet(show: Boolean) {
    _uiState.update { it.copy(showTerminalNotificationsSheet = show) }
  }

  fun setShowTerminalEditPickerDialog(show: Boolean) {
    _uiState.update { it.copy(showTerminalEditPickerDialog = show) }
  }

  fun stopTerminalOrBuildExecution() {
    AppBuilderRuntimeBridge.stopActiveBuild()
    _uiState.update { cur ->
      cur.copy(
        isGenerating = false,
        isBuilding = false,
        isVerifyingApk = false,
        termuxStepLabel = "থামানো হয়েছে (Stopped)",
        termuxTelemetry =
          cur.termuxTelemetry.copy(
            state = TermuxExecutionState.CANCELLED,
            finishedAtLabel = dhakaTimeLabel(),
          ),
        terminalLines =
          (cur.terminalLines + LxrTerminalLine(LxrTerminalLineKind.ERROR, "^C Execution stopped by user.", dhakaTimeLabel())).takeLast(160),
        statusBanner = "চলমান প্রসেস/বিল্ড থামানো হয়েছে।",
      )
    }
  }

  fun rollbackLastBackup(filePath: String? = null) {
    val backups = _uiState.value.fileBackups
    val project = _uiState.value.activeProject
    val targetBackup =
      if (filePath.isNullOrBlank()) backups.lastOrNull()
      else backups.lastOrNull { it.filePath.equals(filePath, ignoreCase = true) || it.filePath.endsWith(filePath, ignoreCase = true) }

    if (project == null || targetBackup == null) {
      appendTerminalLines(
        listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "কোনো রোলব্যাকযোগ্য ফাইল ব্যাকআপ পাওয়া যায়নি।", dhakaTimeLabel()))
      )
      return
    }

    val restoredFiles = project.files.toMutableMap().apply { put(targetBackup.filePath, targetBackup.originalContent) }
    val remainingBackups = backups.filterNot { it === targetBackup }
    viewModelScope.launch(Dispatchers.IO) {
      val saved = repo.saveProject(project.copy(files = restoredFiles))
      TermuxBuildBridge.syncProjectToSharedWorkspace(repo, saved)
      _uiState.update { cur ->
        cur.copy(
          activeProject = saved,
          fileBackups = remainingBackups,
          editorText = if (cur.selectedFilePath == targetBackup.filePath) targetBackup.originalContent else cur.editorText,
          editorModified = false,
          statusBanner = "রোলব্যাক সম্পন্ন: ${targetBackup.filePath} পূর্বের অবস্থায় ফিরেছে ✓",
        )
      }
      appendTerminalLines(
        listOf(LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[ROLLBACK OK] Restored ${targetBackup.filePath} (${targetBackup.reason})", dhakaTimeLabel()))
      )
    }
  }

  fun runNetworkDiagnostics(logToTerminal: Boolean = false) {
    viewModelScope.launch(Dispatchers.IO) {
      val report = LxrRootCauseRepairEngine.diagnoseNetworkLayers(ctx)
      val termux = TermuxBuildBridge.inspectEnvironment(ctx, repo, _uiState.value.activeProject)
      _uiState.update { cur ->
        cur.copy(
          lastNetworkReport = report,
          termuxStatus = termux,
          statusBanner = report.detailBn,
        )
      }
      if (logToTerminal) {
        appendTerminalLines(
          listOf(
            LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== L.X.R 7-Layer Diagnostics ===", dhakaTimeLabel()),
            LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "1. Device Network: ${if (report.deviceConnected) "Connected ✓" else "Disconnected ✗"}"),
            LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "2. DNS Resolution: ${if (report.dnsWorking) "OK ✓" else "Failed ✗"}"),
            LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "3. Google Maven TLS: ${if (report.tlsGoogleWorking) "OK ✓" else "Failed ✗"}"),
            LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "4. Maven Central: ${if (report.mavenRepoWorking) "OK ✓" else "Failed ✗"}"),
            LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "5. Termux App: ${if (termux.termuxInstalled) "Installed ✓" else "Missing ✗"} | RUN_COMMAND: ${if (termux.runCommandPermissionGranted) "Granted ✓" else "Denied ⚠"}"),
            LxrTerminalLine(
              kind = if (report.deviceConnected && report.dnsWorking) LxrTerminalLineKind.SUCCESS else LxrTerminalLineKind.ERROR,
              text = "Summary (${report.failureLayer}): ${report.detailBn}",
              timestampLabel = dhakaTimeLabel(),
            ),
          )
        )
      }
    }
  }

  fun setLxrLiveMonitoring(enabled: Boolean) {
    _uiState.update { cur ->
      val line =
        LxrTerminalLine(
          kind = LxrTerminalLineKind.MONITOR,
          text =
            if (enabled) "LxR Live Monitoring সক্রিয় ✓ — বিল্ড ও ত্রুটি স্বয়ংক্রিয়ভাবে পর্যবেক্ষণ চলছে"
            else "LxR Live Monitoring সাময়িকভাবে বন্ধ করা হয়েছে",
          timestampLabel = dhakaTimeLabel(),
        )
      cur.copy(
        lxrTermuxLiveMonitorEnabled = enabled,
        terminalLines = (cur.terminalLines + line).takeLast(160),
        statusBanner = line.text,
      )
    }
  }

  fun openWorkspaceFileManagerSummary() {
    runLxrTermuxCommand("ls")
  }

  fun installTermuxRequiredPackages() {
    runLxrTermuxCommand("pkg install")
  }

  fun runLxrTermuxCommand(rawCommand: String) {
    val cmd = rawCommand.trim()
    if (cmd.isBlank()) {
      _uiState.update { it.copy(statusBanner = "LxR- Termux টার্মিনালে চালানোর জন্য একটি কমান্ড লিখুন।") }
      return
    }
    val safePrompt = LxrSecretRedactor.redactSecrets(cmd)
    val s = _uiState.value
    val activeProj = s.activeProject
    val promptLine =
      LxrTerminalLine(
        kind = LxrTerminalLineKind.PROMPT,
        text = "${LxrTermuxTerminalEngine.promptPrefix(activeProj)} $safePrompt",
        timestampLabel = dhakaTimeLabel(),
      )
    val sharedDir = activeProj?.let { repo.sharedWorkspaceDir(it.slug) }
    val action =
      LxrTermuxTerminalEngine.interpretCommand(
        rawCommand = cmd,
        project = activeProj,
        termuxStatus = s.termuxStatus,
        sharedDir = sharedDir,
        liveMonitoringEnabled = s.lxrTermuxLiveMonitorEnabled,
      )

    _uiState.update { cur ->
      val updatedHistory =
        if (cur.commandHistory.lastOrNull() == safePrompt) cur.commandHistory
        else (cur.commandHistory + safePrompt).takeLast(40)
      val nextLines =
        if (action is LxrTerminalCommandAction.LocalOutput && action.clearFirst) {
          action.lines
        } else {
          (cur.terminalLines + promptLine).takeLast(160)
        }
      cur.copy(
        terminalCommandInput = "",
        commandHistory = updatedHistory,
        lastTerminalCommandRun = safePrompt,
        terminalLines = nextLines,
      )
    }

    executeTerminalAction(action)
  }

  private fun executeTerminalAction(action: LxrTerminalCommandAction) {
    when (action) {
      is LxrTerminalCommandAction.LocalOutput -> {
        if (!action.clearFirst) appendTerminalLines(action.lines)
      }
      is LxrTerminalCommandAction.ApplyWorkspaceFileMutation -> {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch(Dispatchers.IO) {
          val saved = repo.saveProject(proj.copy(files = action.updatedFiles))
          TermuxBuildBridge.syncProjectToSharedWorkspace(repo, saved)
          _uiState.update { cur ->
            cur.copy(
              activeProject = saved,
              selectedFilePath = action.changedPath,
              editorText = saved.files[action.changedPath].orEmpty(),
              editorModified = false,
              fileBackups =
                if (action.backup != null) (cur.fileBackups + action.backup).takeLast(25)
                else cur.fileBackups,
              statusBanner = "ফাইল আপডেট সম্পন্ন: ${action.changedPath} ✓",
            )
          }
          appendTerminalLines(action.outputLines)
        }
      }
      is LxrTerminalCommandAction.RequestDeleteProjectFile -> {
        _uiState.update {
          it.copy(
            pendingConfirmation = BuilderConfirmationRequest.DeleteCodeFile(action.filePath),
            repairStatus = RepairLifecycleStatus.NEEDS_APPROVAL,
          )
        }
        appendTerminalLines(
          listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "[NEEDS APPROVAL] '${action.filePath}' ডিলিট করতে ডায়ালগে অনুমতি দিন।", dhakaTimeLabel()))
        )
      }
      is LxrTerminalCommandAction.RequireUserApproval -> {
        _uiState.update {
          it.copy(
            pendingConfirmation =
              BuilderConfirmationRequest.SensitiveTerminalOrPatchAction(
                actionTitle = action.title,
                actionDetails = action.message,
                onApprove = { executeTerminalAction(action.approvedAction) },
              ),
            repairStatus = RepairLifecycleStatus.NEEDS_APPROVAL,
          )
        }
        appendTerminalLines(
          listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "[NEEDS APPROVAL] ${action.message}", dhakaTimeLabel()))
        )
      }
      is LxrTerminalCommandAction.OpenFileInEditor -> {
        selectEditorFile(action.filePath)
        _uiState.update { it.copy(activeTab = IdeWorkspaceTab.EDITOR, isTerminalFullscreen = false) }
      }
      is LxrTerminalCommandAction.RollbackBackup -> rollbackLastBackup(action.filePath)
      is LxrTerminalCommandAction.ShowDiffPreview -> {
        val diff = _uiState.value.errorDiagnosis?.patchDiffPreview.orEmpty()
        if (diff.isNotBlank()) {
          appendTerminalLines(listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, diff, dhakaTimeLabel())))
        } else {
          appendTerminalLines(listOf(LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "এখনো কোনো প্যাচ diff তৈরি হয়নি।", dhakaTimeLabel())))
        }
      }
      is LxrTerminalCommandAction.ShowBackupsList -> {
        val backups = _uiState.value.fileBackups
        if (backups.isEmpty()) {
          appendTerminalLines(listOf(LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "কোনো ফাইল ব্যাকআপ সংরক্ষিত নেই।", dhakaTimeLabel())))
        } else {
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== File Backups (${backups.size}) ===")) +
              backups.mapIndexed { idx, b -> LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "${idx + 1}. ${b.filePath} (${b.reason})") }
          )
        }
      }
      is LxrTerminalCommandAction.ShowCommandHistory -> setShowTerminalHistoryDialog(true)
      is LxrTerminalCommandAction.StopExecution -> stopTerminalOrBuildExecution()
      is LxrTerminalCommandAction.TriggerNetworkDiagnostics -> runNetworkDiagnostics(logToTerminal = true)
      is LxrTerminalCommandAction.ToggleLiveMonitoring -> setLxrLiveMonitoring(action.enabled)
      is LxrTerminalCommandAction.TriggerVerifyApk -> {
        appendTerminalLines(
          listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "APK ও build.log যাচাই শুরু হয়েছে...", dhakaTimeLabel()))
        )
        verifyAndFinalizeSharedBuild()
      }
      is LxrTerminalCommandAction.TriggerAiDeepFix -> {
        if (_uiState.value.repairStatus == RepairLifecycleStatus.BLOCKED && _uiState.value.attemptHistory.size >= LxrRootCauseRepairEngine.MAX_SESSION_REPAIR_ATTEMPTS) {
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "[BLOCKED] একই সেশনে সর্বোচ্চ রিট্রাই সীমা পূর্ণ হয়েছে — সোর্স পরিবর্তন বা 'rollback' অথবা নতুন তথ্য দিন।", dhakaTimeLabel()))
          )
        } else {
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.AUTO_FIX, "🤖 Root-Cause পরিদর্শন ও Gemini AI প্যাচ জেনারেশন চলছে...", dhakaTimeLabel()))
          )
          requestAiAutoRepair(rebuildAfterFix = false)
        }
      }
      is LxrTerminalCommandAction.TriggerCommandAutoFix -> runCommandAutoFixAndRebuild(rebuildAfterFix = true)
      is LxrTerminalCommandAction.TriggerSyncAndBuildDebug -> {
        val proj = _uiState.value.activeProject
        if (proj == null) {
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "কোনো সক্রিয় প্রজেক্ট নেই — প্রথমে Dashboard থেকে তৈরি করুন।", dhakaTimeLabel()))
          )
        } else {
          if (proj.buildMode != ApkBuildMode.DEBUG) {
            _uiState.update { it.copy(buildMode = ApkBuildMode.DEBUG, activeProject = proj.copy(buildMode = ApkBuildMode.DEBUG)) }
          }
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "▶ LxR Live Monitoring সহ Debug APK বিল্ড শুরু হচ্ছে...", dhakaTimeLabel()))
          )
          syncAndBuildViaTermux()
        }
      }
      is LxrTerminalCommandAction.TriggerSyncAndBuildRelease -> {
        val proj = _uiState.value.activeProject
        if (proj == null) {
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "কোনো সক্রিয় প্রজেক্ট নেই — প্রথমে Dashboard থেকে তৈরি করুন।", dhakaTimeLabel()))
          )
        } else {
          if (proj.buildMode != ApkBuildMode.RELEASE) {
            _uiState.update { it.copy(buildMode = ApkBuildMode.RELEASE, activeProject = proj.copy(buildMode = ApkBuildMode.RELEASE)) }
          }
          appendTerminalLines(
            listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "▶ LxR Live Monitoring সহ Release APK বিল্ড শুরু হচ্ছে...", dhakaTimeLabel()))
          )
          syncAndBuildViaTermux()
        }
      }
      is LxrTerminalCommandAction.DispatchInternalShell -> {
        executeInternalRuntimeCommand(action.shellCommand, action.descriptionBn)
      }
      is LxrTerminalCommandAction.DispatchTermuxShell -> {
        dispatchShellCommandWithLiveFeedback(action.shellCommand, action.descriptionBn)
      }
    }
  }

  private fun executeInternalRuntimeCommand(
    shellCommand: String,
    descriptionBn: String,
  ) {
    val safePreview = LxrSecretRedactor.redactSecrets(shellCommand.take(110))
    val nowMs = System.currentTimeMillis()
    _uiState.update { cur ->
      cur.copy(
        lastTerminalDispatchedAtMs = nowMs,
        lastTerminalCommandRun = safePreview,
        termuxTelemetry =
          cur.termuxTelemetry.copy(
            commandPreview = safePreview,
            state = TermuxExecutionState.RUNNING,
            startedAtLabel = dhakaTimeLabel(),
          ),
      )
    }
    appendTerminalLines(
      listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, descriptionBn, dhakaTimeLabel()))
    )
    viewModelScope.launch(Dispatchers.IO) {
      val exec = LxrInternalRuntimeExecutor.execute(ctx, shellCommand)
      val outLines = mutableListOf<LxrTerminalLine>()
      outLines +=
        LxrTerminalLine(
          kind = LxrTerminalLineKind.MONITOR,
          text = exec.toTelemetryHeader(),
          timestampLabel = dhakaTimeLabel(),
        )
      if (exec.stdout.isNotBlank()) {
        exec.stdout.lines().take(120).forEach { ln ->
          outLines += LxrTerminalLine(LxrTerminalLineKind.OUTPUT, ln, dhakaTimeLabel())
        }
      }
      if (exec.stderr.isNotBlank()) {
        exec.stderr.lines().take(60).forEach { ln ->
          outLines += LxrTerminalLine(LxrTerminalLineKind.ERROR, ln, dhakaTimeLabel())
        }
      }
      outLines +=
        LxrTerminalLine(
          kind = if (exec.succeeded) LxrTerminalLineKind.SUCCESS else LxrTerminalLineKind.ERROR,
          text =
            when {
              exec.blockedBySafety -> "[BLOCKED BY SAFETY GUARD] ${exec.stderr}"
              exec.timedOut -> "[TIMEOUT] exit=${exec.exitCode} (${exec.durationMs}ms)"
              exec.succeeded -> "[OK] ${exec.backendMode.label} completed (exit=0, ${exec.durationMs}ms)"
              else -> "[FAILED] ${exec.backendMode.label} exited with code ${exec.exitCode} (${exec.durationMs}ms)"
            },
          timestampLabel = dhakaTimeLabel(),
        )
      appendTerminalLines(outLines)
      _uiState.update { cur ->
        cur.copy(
          termuxTelemetry =
            cur.termuxTelemetry.copy(
              state = if (exec.succeeded) TermuxExecutionState.SUCCEEDED else TermuxExecutionState.FAILED,
              finishedAtLabel = dhakaTimeLabel(),
            ),
          executionRecords =
            (listOf(
              TerminalExecutionRecord(
                command = safePreview,
                stdout = exec.stdout.take(1500),
                stderr = exec.stderr.take(1500),
                exitCode = exec.exitCode,
                durationMs = exec.durationMs,
                buildResult = if (exec.succeeded) "INTERNAL_RUNTIME_OK" else "INTERNAL_RUNTIME_EXIT_${exec.exitCode}",
                newErrors = if (exec.succeeded) "" else exec.stderr.take(240),
                verificationStatus = if (exec.succeeded) "VERIFIED" else "FAILED",
                timestampLabel = dhakaTimeLabel(),
              )
            ) + cur.executionRecords).take(30),
        )
      }
    }
  }

  fun runCommandAutoFixAndRebuild(rebuildAfterFix: Boolean = false) {
    val project = _uiState.value.activeProject
    if (project == null) {
      appendTerminalLines(
        listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "সক্রিয় প্রজেক্ট না থাকায় অটো-ফিক্স চালানো যাচ্ছে না।", dhakaTimeLabel()))
      )
      return
    }
    val priorHistory = _uiState.value.attemptHistory
    val nextAttempt = priorHistory.size + 1
    viewModelScope.launch(Dispatchers.IO) {
      val sharedDir = repo.sharedWorkspaceDir(project.slug)
      val outcome =
        LxrTermuxTerminalEngine.diagnoseAndBuildFixCommand(
          project = project,
          consoleLogs = _uiState.value.consoleLogs,
          existingDiagnosis = _uiState.value.errorDiagnosis,
          termuxStatus = _uiState.value.termuxStatus,
          attemptCount = nextAttempt,
          attemptHistory = priorHistory,
          sharedDir = sharedDir,
          context = ctx,
        )

      if (outcome.blockedByAntiLoop) {
        val newHist = if (outcome.attemptRecord != null) (priorHistory + outcome.attemptRecord).takeLast(20) else priorHistory
        _uiState.update { cur ->
          cur.copy(
            errorDiagnosis = outcome.diagnosis,
            repairStatus = RepairLifecycleStatus.BLOCKED,
            attemptHistory = newHist,
            autoFixAttempts = newHist.size,
            lastTerminalAutoFixSummary = outcome.summaryBn,
            statusBanner = outcome.summaryBn,
          )
        }
        appendTerminalLines(
          listOf(
            LxrTerminalLine(LxrTerminalLineKind.ERROR, "[BLOCKED] ${outcome.diagnosis?.rootCauseBn ?: "পুনরাবৃত্ত ত্রুটি"}", dhakaTimeLabel()),
            LxrTerminalLine(LxrTerminalLineKind.OUTPUT, outcome.summaryBn, dhakaTimeLabel()),
          )
        )
        return@launch
      }

      if (outcome.repairStatus == RepairLifecycleStatus.NEEDS_APPROVAL) {
        _uiState.update { cur ->
          cur.copy(
            errorDiagnosis = outcome.diagnosis,
            repairStatus = RepairLifecycleStatus.NEEDS_APPROVAL,
            pendingConfirmation =
              BuilderConfirmationRequest.SensitiveTerminalOrPatchAction(
                actionTitle = "প্যাচ অনুমোদন প্রয়োজন",
                actionDetails = outcome.summaryBn,
                onApprove = { runCommandAutoFixAndRebuild(rebuildAfterFix = rebuildAfterFix) },
              ),
          )
        }
        appendTerminalLines(
          listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "[NEEDS APPROVAL] ${outcome.summaryBn}", dhakaTimeLabel()))
        )
        return@launch
      }

      val savedProj =
        if (outcome.updatedFiles != project.files) {
          val p = repo.saveProject(project.copy(files = outcome.updatedFiles, lastDiagnosis = outcome.diagnosis))
          TermuxBuildBridge.syncProjectToSharedWorkspace(repo, p)
          p
        } else {
          project
        }
      val newHist = if (outcome.attemptRecord != null) (priorHistory + outcome.attemptRecord).takeLast(20) else priorHistory
      val newBackups = (_uiState.value.fileBackups + outcome.backups).takeLast(25)
      val fixLines = buildList {
        add(LxrTerminalLine(LxrTerminalLineKind.AUTO_FIX, "[${outcome.repairStatus.badgeText}] ${outcome.summaryBn}", dhakaTimeLabel()))
        val diff = outcome.diagnosis?.patchDiffPreview.orEmpty()
        if (diff.isNotBlank()) add(LxrTerminalLine(LxrTerminalLineKind.MONITOR, diff, dhakaTimeLabel()))
        if (outcome.repairCommand.isNotBlank()) {
          add(LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "$ ${outcome.repairCommand}", dhakaTimeLabel()))
        }
      }
      _uiState.update { cur ->
        cur.copy(
          activeProject = savedProj,
          editorText = savedProj.files[cur.selectedFilePath] ?: cur.editorText,
          errorDiagnosis = outcome.diagnosis,
          repairStatus = outcome.repairStatus,
          attemptHistory = newHist,
          fileBackups = newBackups,
          autoFixAttempts = newHist.size,
          lastTerminalAutoFixSummary = outcome.summaryBn,
          terminalLines = (cur.terminalLines + fixLines).takeLast(160),
          statusBanner = outcome.summaryBn,
        )
      }
      if (outcome.applied && outcome.repairCommand.isNotBlank()) {
        dispatchShellCommandWithLiveFeedback(
          shellCommand = outcome.repairCommand,
          descriptionBn = "যাচাইকৃত সমাধান কমান্ড Termux-এ পাঠানো হয়েছে",
          suppressRebuild = !rebuildAfterFix || outcome.repairCommand.contains("lxr_termux_build.sh"),
        )
      }
    }
  }

  private fun dispatchShellCommandWithLiveFeedback(
    shellCommand: String,
    descriptionBn: String,
    suppressRebuild: Boolean = true,
  ) {
    val safePreview = LxrSecretRedactor.redactSecrets(shellCommand.take(110))
    val nowMs = System.currentTimeMillis()
    _uiState.update { cur ->
      cur.copy(
        lastTerminalDispatchedAtMs = nowMs,
        lastTerminalCommandRun = safePreview,
        termuxTelemetry =
          cur.termuxTelemetry.copy(
            commandPreview = safePreview,
            state = TermuxExecutionState.RUNNING,
            startedAtLabel = dhakaTimeLabel(),
          ),
      )
    }
    appendTerminalLines(
      listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, descriptionBn, dhakaTimeLabel()))
    )
    viewModelScope.launch(Dispatchers.IO) {
      val termux = TermuxBuildBridge.inspectEnvironment(ctx, repo, _uiState.value.activeProject)
      _uiState.update { it.copy(termuxStatus = termux) }
      val outcomeLine: LxrTerminalLine =
        if (!termux.termuxInstalled) {
          LxrTerminalLine(
            kind = LxrTerminalLineKind.ERROR,
            text = "BLOCKED [OPTIONAL EXTERNAL TERMUX]: ডিভাইসে Termux (com.termux) ইনস্টল নেই। সাধারণ শেল কমান্ড চালাতে 'termux:' প্রিফিক্স ছাড়াই চালান (LxR Internal Runtime ব্যবহৃত হবে)।",
            timestampLabel = dhakaTimeLabel(),
          )
        } else if (termux.runCommandPermissionGranted) {
          val res =
            TermuxBuildBridge.dispatchCommandToTermux(
              context = ctx,
              commandLine = shellCommand,
              requestId = "lxr_termux_terminal",
              runInBackground = false,
            )
          res.fold(
            onSuccess = { msg ->
              LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "✓ $msg", dhakaTimeLabel())
            },
            onFailure = { err ->
              val acc = com.example.service.RiyaAccessibilityService.instance
              if (acc != null && com.example.service.Keep.accessibilityOn(ctx)) {
                val uiOut = acc.executeTermuxCommandViaUi(ctx, shellCommand)
                LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "✓ Termux UI Execution: $uiOut", dhakaTimeLabel())
              } else {
                LxrTerminalLine(LxrTerminalLineKind.ERROR, "✗ কমান্ড পাঠানো যায়নি: ${err.message}", dhakaTimeLabel())
              }
            },
          )
        } else {
          val acc = com.example.service.RiyaAccessibilityService.instance
          if (acc != null && com.example.service.Keep.accessibilityOn(ctx)) {
            val uiOut = acc.executeTermuxCommandViaUi(ctx, shellCommand)
            LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "✓ Termux UI Execution: $uiOut", dhakaTimeLabel())
          } else {
            LxrTerminalLine(
              kind = LxrTerminalLineKind.ERROR,
              text = "NEEDS PERMISSION: উপরের ব্যানার থেকে Termux RUN_COMMAND অনুমতি দিন।",
              timestampLabel = dhakaTimeLabel(),
            )
          }
        }
      appendTerminalLines(listOf(outcomeLine))
      if (!suppressRebuild && _uiState.value.activeProject != null && termux.termuxInstalled && termux.runCommandPermissionGranted) {
        withContext(Dispatchers.Main) { syncAndBuildViaTermux() }
      }
    }
  }

  private fun appendTerminalLines(lines: List<LxrTerminalLine>) {
    if (lines.isEmpty()) return
    _uiState.update { cur ->
      cur.copy(terminalLines = (cur.terminalLines + lines).takeLast(160))
    }
  }

  fun downloadApkToPublicFolder() {
    val project = _uiState.value.activeProject ?: return
    val apk = project.apkResult
    if (!apk.exists || apk.apkFilePath.isBlank()) {
      _uiState.update { it.copy(statusBanner = "প্রথমে Termux-এ Build সম্পন্ন করে APK তৈরি করুন।") }
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      val res = repo.saveApkToDownloads(File(apk.apkFilePath), "${project.slug}.apk", project.slug)
      _uiState.update {
        it.copy(
          statusBanner =
            res.fold(
              onSuccess = { path -> "APK ডাউনলোড হয়েছে: $path ✓" },
              onFailure = { err -> "APK সেভ ব্যর্থ: ${err.message}" },
            )
        )
      }
    }
  }

  fun installBuiltApk(): String? {
    val project = _uiState.value.activeProject ?: return "সক্রিয় প্রজেক্ট নেই।"
    val apk = project.apkResult
    if (!apk.exists || apk.apkFilePath.isBlank()) return "ইনস্টল করার মতো ভেরিফায়েড APK পাওয়া যায়নি।"
    if (!repo.canRequestPackageInstalls()) {
      repo.openUnknownAppsInstallSettings()
      return "LXR--AI-এর জন্য 'Install unknown apps' অনুমতি চালু করে আবার চেষ্টা করুন।"
    }
    val intent = repo.createInstallApkIntent(File(apk.apkFilePath)) ?: return "APK URI তৈরি করা যায়নি।"
    return runCatching {
      ctx.startActivity(intent)
      null
    }.getOrElse { "ইনস্টলার খোলা যায়নি: ${it.message}" }
  }

  fun dismissBanner() {
    _uiState.update { it.copy(statusBanner = null) }
  }

  fun runCodeSecurityScan() {
    val project = _uiState.value.activeProject ?: return
    val report = LxrAppCodeSecurityAnalyzer.auditProject(project)
    _uiState.update {
      it.copy(
        securityAudit = report,
        statusBanner = report.summaryBn,
      )
    }
  }

  fun updateGitHubSearchQuery(query: String) {
    _uiState.update { it.copy(githubSearchQuery = query) }
  }

  fun searchGitHubOpenSourceProjects(overrideQuery: String? = null) {
    val q = (overrideQuery ?: _uiState.value.githubSearchQuery)
      .ifBlank { _uiState.value.activeProject?.description ?: _uiState.value.appDescription }
      .trim()
      .ifBlank { "android jetpack compose calculator" }
    _uiState.update {
      it.copy(
        githubSearchQuery = q,
        githubSearchLoading = true,
        githubSearchStatusBn = "GitHub ওপেন-সোর্স প্রজেক্ট খোঁজা হচ্ছে...",
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      val langHint = if (_uiState.value.language == ProgrammingLanguage.JAVA) "Java" else "Kotlin"
      val res = LxrUniversalApiClient.searchGitHubOpenSource(query = q, languageFilter = langHint, limit = 5)
      _uiState.update { cur ->
        res.fold(
          onSuccess = { repos ->
            cur.copy(
              githubSearchLoading = false,
              githubSearchResults = repos,
              githubSearchStatusBn =
                if (repos.isEmpty()) "GitHub-এ কোনো ম্যাচিং প্রজেক্ট পাওয়া যায়নি।"
                else "GitHub থেকে ${repos.size}টি ওপেন-সোর্স প্রজেক্ট পাওয়া গেছে ✓",
            )
          },
          onFailure = { err ->
            cur.copy(
              githubSearchLoading = false,
              githubSearchResults = emptyList(),
              githubSearchStatusBn = "GitHub অনুসন্ধান ব্যর্থ (নেটওয়ার্ক/লিমিট): ${err.message}",
            )
          },
        )
      }
    }
  }

  fun integrateGitHubRepoIntoProject(repoItem: GitHubRepoResult) {
    val project = _uiState.value.activeProject ?: return
    val pkgPath = project.packageName.replace('.', '/')
    val refFilePath = "app/src/main/java/$pkgPath/OpenSourceIntegrationRef.kt"
    val refCode = """
      package ${project.packageName}

      /**
       * Integrated Open-Source Reference via LXR--AI GitHub Explorer
       * Repository: ${repoItem.fullName}
       * URL: ${repoItem.htmlUrl}
       * Stars: ${repoItem.stars} | License: ${repoItem.licenseName}
       * Language: ${repoItem.language}
       * ${repoItem.gradleHint}
       */
      object OpenSourceIntegrationRef {
        const val REPOSITORY = "${repoItem.fullName}"
        const val SOURCE_URL = "${repoItem.htmlUrl}"
        const val LICENSE = "${repoItem.licenseName}"
      }
    """.trimIndent() + "\n"

    val updatedFiles = project.files.toMutableMap().apply {
      put(refFilePath, refCode)
    }
    val updatedDeps = (project.dependenciesSummary + "${repoItem.fullName} (${repoItem.licenseName})").distinct()
    viewModelScope.launch(Dispatchers.IO) {
      val saved = repo.saveProject(project.copy(files = updatedFiles, dependenciesSummary = updatedDeps))
      TermuxBuildBridge.syncProjectToSharedWorkspace(repo, saved)
      val audit = LxrAppCodeSecurityAnalyzer.auditProject(saved)
      _uiState.update {
        it.copy(
          activeProject = saved,
          selectedFilePath = refFilePath,
          editorText = refCode,
          editorModified = false,
          securityAudit = audit,
          statusBanner = "'${repoItem.fullName}' প্রজেক্ট রেফারেন্স হিসেবে যুক্ত হয়েছে ✓",
        )
      }
    }
  }

  private fun pickDefaultEditorFile(project: AppBuilderProject?): String {
    if (project == null || project.files.isEmpty()) return ""
    return project.files.keys.firstOrNull { it.endsWith("MainActivity.kt") || it.endsWith("MainActivity.java") }
      ?: project.files.keys.firstOrNull { it.endsWith("activity_main.xml") }
      ?: project.files.keys.first()
  }

  private fun dhakaTimeLabel(): String =
    SimpleDateFormat("hh:mm:ss a 'BST'", Locale.US)
      .apply { timeZone = TimeZone.getTimeZone("Asia/Dhaka") }
      .format(Date())

  private fun mapToReplicaStage(stage: DevelopmentStage): ReplicaPipelineStage =
    when (stage) {
      DevelopmentStage.REQUIREMENT_ANALYSIS -> ReplicaPipelineStage.RECON
      DevelopmentStage.APP_ARCHITECTURE -> ReplicaPipelineStage.ARCHITECT
      DevelopmentStage.UI_UX_DESIGN -> ReplicaPipelineStage.DESIGN
      DevelopmentStage.SOURCE_CODE,
      DevelopmentStage.RESOURCE_FILES -> ReplicaPipelineStage.BUILD
      DevelopmentStage.DEPENDENCIES -> ReplicaPipelineStage.BACKEND
      DevelopmentStage.BUILD_CONFIG -> ReplicaPipelineStage.TEST
      DevelopmentStage.PROJECT_STRUCTURE -> ReplicaPipelineStage.DIFF
      DevelopmentStage.ASSETS_RESOURCES -> ReplicaPipelineStage.BRAND
      DevelopmentStage.APPLICATION_BUILD -> ReplicaPipelineStage.LAUNCH
    }

  private fun persistStagesJson(
    proj: AppBuilderProject,
    current: ReplicaPipelineStage,
    completed: Set<ReplicaPipelineStage>,
  ) {
    runCatching {
      val root =
        JSONObject().apply {
          put("projectId", proj.id)
          put("projectName", proj.name)
          put("slug", proj.slug)
          put("currentStage", current.name)
          put("updatedAtDhaka", dhakaTimeLabel())
          put(
            "completedStages",
            JSONArray().apply { completed.sortedBy { it.stepNumber }.forEach { put(it.name) } },
          )
        }
      LxrDownloadStorage.saveTextDeliverable(
        context = ctx,
        category = LxrStorageCategory.APPS,
        projectSlug = proj.slug,
        fileName = "stages.json",
        content = root.toString(2),
        preserveUnique = false,
      )
    }
  }
}

