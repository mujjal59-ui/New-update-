package com.example.builder

import android.content.Context
import com.example.service.LxrSecretRedactor
import java.io.File

enum class LxrTerminalLineKind {
  PROMPT,
  OUTPUT,
  MONITOR,
  AUTO_FIX,
  SUCCESS,
  ERROR,
}

data class LxrTerminalLine(
  val kind: LxrTerminalLineKind,
  val text: String,
  val timestampLabel: String = "",
)

data class LxrCommandFixOutcome(
  val applied: Boolean,
  val summaryBn: String,
  val repairCommand: String,
  val diagnosis: BuildErrorDiagnosis?,
  val updatedFiles: Map<String, String>,
  val backups: List<FileBackupSnapshot> = emptyList(),
  val attemptRecord: FailedRepairAttempt? = null,
  val blockedByAntiLoop: Boolean = false,
  val repairStatus: RepairLifecycleStatus = diagnosis?.repairStatus ?: RepairLifecycleStatus.DETECTED,
)

sealed class LxrTerminalCommandAction {
  data class LocalOutput(
    val lines: List<LxrTerminalLine>,
    val clearFirst: Boolean = false,
  ) : LxrTerminalCommandAction()

  data class ApplyWorkspaceFileMutation(
    val updatedFiles: Map<String, String>,
    val changedPath: String,
    val backup: FileBackupSnapshot? = null,
    val outputLines: List<LxrTerminalLine>,
  ) : LxrTerminalCommandAction()

  data class RequestDeleteProjectFile(val filePath: String) : LxrTerminalCommandAction()
  data class OpenFileInEditor(val filePath: String) : LxrTerminalCommandAction()
  data class RollbackBackup(val filePath: String? = null) : LxrTerminalCommandAction()
  data class RequireUserApproval(
    val title: String,
    val message: String,
    val approvedAction: LxrTerminalCommandAction,
  ) : LxrTerminalCommandAction()

  data object ShowDiffPreview : LxrTerminalCommandAction()
  data object ShowBackupsList : LxrTerminalCommandAction()
  data object ShowCommandHistory : LxrTerminalCommandAction()
  data object StopExecution : LxrTerminalCommandAction()
  data object TriggerNetworkDiagnostics : LxrTerminalCommandAction()
  data object TriggerSyncAndBuildDebug : LxrTerminalCommandAction()
  data object TriggerSyncAndBuildRelease : LxrTerminalCommandAction()
  data object TriggerVerifyApk : LxrTerminalCommandAction()
  data object TriggerCommandAutoFix : LxrTerminalCommandAction()
  data object TriggerAiDeepFix : LxrTerminalCommandAction()
  data class ToggleLiveMonitoring(val enabled: Boolean) : LxrTerminalCommandAction()
  data class DispatchInternalShell(
    val shellCommand: String,
    val descriptionBn: String,
  ) : LxrTerminalCommandAction()
  data class DispatchTermuxShell(
    val shellCommand: String,
    val descriptionBn: String,
  ) : LxrTerminalCommandAction()
}

/**
 * Core command parser and root-cause-driven command/workspace repair engine for the LxR-Termux
 * terminal inside the Apps Builder workspace. Never fabricates outputs or blind-retries errors.
 */
object LxrTermuxTerminalEngine {

  const val PACKAGE_INSTALL_COMMAND =
    "pkg update -y && pkg install -y openjdk-17 gradle aapt2 wget unzip"

  const val LOCK_CLEANUP_COMMAND =
    "find ~/.gradle -name '*.lock' -delete && echo '[OK] Gradle locks cleared'"

  const val ENV_INSPECT_COMMAND =
    "for t in java gradle aapt2 wget unzip keytool sdkmanager; do which \$t >/dev/null 2>&1 && echo \"[OK] \$t\" || echo \"[MISSING] \$t\"; done"

  /** Clear empty-terminal state by default (zero fabricated build outputs). */
  fun defaultWelcomeLines(@Suppress("UNUSED_PARAMETER") project: AppBuilderProject?): List<LxrTerminalLine> =
    emptyList()

  fun promptPrefix(project: AppBuilderProject?): String {
    val slug = project?.slug ?: "MyApp"
    return "LxR@Termux:~/$slug $"
  }

  fun helpLines(): List<LxrTerminalLine> =
    listOf(
      LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== L.X.R PRO (LxR-Termux) Terminal — কমান্ড রেফারেন্স ==="),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "Navigation & Files:"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  ls / tree / pwd       -> প্রজেক্ট ও ডিস্ক ফাইল তালিকা"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  find <query>          -> নাম দিয়ে ফাইল খুঁজুন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  cat <file>            -> ফাইলের কোড দেখুন (লাইন নম্বরসহ)"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  grep <pat> [file]     -> প্রজেক্ট কোডের ভেতর টেক্সট খুঁজুন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  mkdir <dir>           -> নতুন ফোল্ডার তৈরি"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  touch <file>          -> নতুন ফাইল তৈরি"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  write <file> <<< txt  -> ফাইলে কোড লিখুন (ভ্যালিডেশনসহ)"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  replace <f> a => b    -> নির্দিষ্ট কোড অংশ পরিবর্তন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  mv <src> <dst> / cp   -> ফাইল সরান বা কপি করুন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  rm <file>             -> ফাইল মুছুন (অনুমতিসহ)"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  edit <file>           -> কোড এডিটরে ফাইল খুলুন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "Diagnostics, Patch & Rollback:"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  fix / ai-fix          -> Root-Cause বিশ্লেষণ ও টার্গেটেড প্যাচ"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  diff / backups        -> শেষ প্যাচের diff ও ব্যাকআপ দেখুন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  rollback [file]       -> শেষ ব্যাকআপে নিরাপদ রোলব্যাক"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  doctor / netcheck     -> ৭-স্তর নেটওয়ার্ক, DNS ও Termux চেক"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "Build & Execution:"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  build / build release -> Live Monitoring সহ APK বিল্ড"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  test / verify         -> ইউনিট টেস্ট ও APK যাচাই"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  <shell cmd>           -> LxR Internal Runtime (/system/bin/sh) সরাসরি"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  termux: <cmd>         -> ঐচ্ছিক বাহ্যিক Termux শেল কমান্ড"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  pkg install / check   -> ঐচ্ছিক Termux টুলস ইনস্টল ও পরীক্ষা"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  clean / stop / clear  -> লক পরিষ্কার, চলমান কাজ থামানো বা ক্লিয়ার"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  history / status      -> কমান্ড হিস্ট্রি ও পরিবেশ রিপোর্ট"),
    )

  fun interpretCommand(
    rawCommand: String,
    project: AppBuilderProject?,
    termuxStatus: TermuxEnvironmentStatus,
    sharedDir: File?,
    liveMonitoringEnabled: Boolean,
  ): LxrTerminalCommandAction {
    val cmd = rawCommand.trim()
    val low = cmd.lowercase()
    return when {
      low == "clear" || low == "cls" ->
        LxrTerminalCommandAction.LocalOutput(lines = emptyList(), clearFirst = true)

      low == "help" || low == "?" ->
        LxrTerminalCommandAction.LocalOutput(helpLines())

      low == "history" ->
        LxrTerminalCommandAction.ShowCommandHistory

      low == "stop" || low == "cancel" || low == "ctrl+c" ->
        LxrTerminalCommandAction.StopExecution

      low == "diff" ->
        LxrTerminalCommandAction.ShowDiffPreview

      low == "backups" || low == "backup list" ->
        LxrTerminalCommandAction.ShowBackupsList

      low == "rollback" || low.startsWith("rollback ") ->
        LxrTerminalCommandAction.RollbackBackup(cmd.removePrefix("rollback").trim().ifBlank { null })

      low == "doctor" || low == "netcheck" || low == "net check" ->
        LxrTerminalCommandAction.TriggerNetworkDiagnostics

      low == "monitor on" || low == "live on" ->
        LxrTerminalCommandAction.ToggleLiveMonitoring(true)

      low == "monitor off" || low == "live off" ->
        LxrTerminalCommandAction.ToggleLiveMonitoring(false)

      low == "pwd" ->
        LxrTerminalCommandAction.DispatchInternalShell(
          shellCommand = "pwd",
          descriptionBn = "LxR Internal Runtime-এ বর্তমান ডিরেক্টরি (pwd) যাচাই চলছে...",
        )

      low == "ls" || low == "ls -la" || low == "ls -l" || low == "dir" || low == "tree" -> {
        val lines = mutableListOf<LxrTerminalLine>()
        if (project == null) {
          if (sharedDir != null && sharedDir.exists()) {
            val top = sharedDir.listFiles()?.sortedBy { it.name }.orEmpty()
            if (top.isEmpty()) {
              lines += LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "(empty workspace)")
            } else {
              top.forEach { f ->
                val tag = if (f.isDirectory) "dir " else "file"
                lines += LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "$tag  ${f.name}")
              }
            }
          } else {
            lines += LxrTerminalLine(LxrTerminalLineKind.ERROR, "কোনো প্রজেক্ট খোলা নেই — Dashboard থেকে প্রজেক্ট তৈরি বা History থেকে খুলুন।")
          }
        } else {
          lines += LxrTerminalLine(LxrTerminalLineKind.MONITOR, "Workspace: ${project.name} (${project.files.size} files)")
          project.files.keys.sorted().forEach { p ->
            val len = project.files[p]?.length ?: 0
            lines += LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  $p  (${len} B)")
          }
          if (sharedDir != null && sharedDir.exists()) {
            val diskItems = sharedDir.listFiles()?.size ?: 0
            lines += LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[DISK] ${sharedDir.absolutePath} ($diskItems top entries)")
          }
        }
        LxrTerminalCommandAction.LocalOutput(lines)
      }

      low.startsWith("find ") -> {
        val q = cmd.substring(5).trim()
        if (q.isBlank()) {
          LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: find <filename-pattern>")))
        } else {
          val matches = project?.files?.keys?.filter { it.contains(q, ignoreCase = true) }?.sorted().orEmpty()
          if (matches.isEmpty()) {
            LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "কোনো ম্যাচিং ফাইল '$q' পাওয়া যায়নি।")))
          } else {
            LxrTerminalCommandAction.LocalOutput(
              listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "${matches.size}টি ফাইল পাওয়া গেছে:")) +
                matches.map { LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  $it") }
            )
          }
        }
      }

      low.startsWith("cat ") -> {
        val query = cmd.substring(4).trim()
        val isShellPath =
          query.startsWith("~") || query.startsWith("/") || query.contains("&&") || query.contains("|") || query.contains(">")
        if (isShellPath || project == null) {
          LxrTerminalCommandAction.DispatchInternalShell(
            shellCommand = cmd,
            descriptionBn = "LxR Internal Runtime-এ ফাইল পড়া হচ্ছে: $cmd",
          )
        } else {
          val matchKey = resolveProjectFileKey(project, query)
          if (matchKey == null) {
            LxrTerminalCommandAction.DispatchInternalShell(
              shellCommand = cmd,
              descriptionBn = "ওয়ার্কস্পেসে নেই — LxR Internal Runtime-এ চেষ্টা চলছে: $cmd",
            )
          } else {
            val diskFile = sharedDir?.let { File(it, matchKey) }
            val rawText =
              if (diskFile != null && diskFile.exists() && diskFile.isFile && diskFile.canRead()) {
                runCatching { diskFile.readText(Charsets.UTF_8) }.getOrNull() ?: project.files[matchKey].orEmpty()
              } else {
                project.files[matchKey].orEmpty()
              }
            val lines =
              LxrSecretRedactor.redactSecrets(rawText)
                .lines()
                .take(150)
                .mapIndexed { idx, line ->
                  LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "${(idx + 1).toString().padStart(3)}: $line")
                }
            LxrTerminalCommandAction.LocalOutput(
              listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== $matchKey ===")) + lines
            )
          }
        }
      }

      low.startsWith("grep ") -> {
        if (project == null) {
          LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "কোনো প্রজেক্ট খোলা নেই।")))
        } else {
          val args = cmd.substring(5).trim()
          val parts = args.split(Regex("\\s+"), limit = 2)
          val pattern = parts.getOrNull(0).orEmpty().trim('"', '\'')
          val fileFilter = parts.getOrNull(1)?.trim()
          if (pattern.isBlank()) {
            LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: grep <pattern> [file]")))
          } else {
            val candidateKeys =
              if (fileFilter.isNullOrBlank()) project.files.keys.sorted()
              else listOfNotNull(resolveProjectFileKey(project, fileFilter))
            val hits = mutableListOf<LxrTerminalLine>()
            candidateKeys.forEach { key ->
              val content = LxrSecretRedactor.redactSecrets(project.files[key].orEmpty())
              content.lines().forEachIndexed { idx, line ->
                if (line.contains(pattern, ignoreCase = true) && hits.size < 60) {
                  hits += LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "$key:${idx + 1}: ${line.trim()}")
                }
              }
            }
            if (hits.isEmpty()) {
              LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "grep: '$pattern' এর কোনো মিল পাওয়া যায়নি।")))
            } else {
              LxrTerminalCommandAction.LocalOutput(
                listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== grep '$pattern' (${hits.size} matches) ===")) + hits
              )
            }
          }
        }
      }

      low.startsWith("mkdir ") -> {
        val rawArg = cmd.substring(6).trim()
        val isShellMkdir = rawArg.startsWith("-") || rawArg.startsWith("~") || rawArg.startsWith("/") || rawArg.contains("&&") || rawArg.contains(";")
        if (isShellMkdir) {
          LxrTerminalCommandAction.DispatchInternalShell(
            shellCommand = cmd,
            descriptionBn = "LxR Internal Runtime-এ ডিরেক্টরি তৈরি হচ্ছে: $cmd",
          )
        } else {
          val dirArg = sanitizeRelPath(rawArg)
          if (dirArg.isBlank()) {
            LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: mkdir <directory>")))
          } else {
            val target = sharedDir?.let { File(it, dirArg) }
            if (target != null) {
              runCatching { target.mkdirs() }
            }
            if (project != null) {
              val keepPath = "$dirArg/.gitkeep"
              val nextFiles = project.files.toMutableMap()
              if (!nextFiles.containsKey(keepPath)) nextFiles[keepPath] = ""
              LxrTerminalCommandAction.ApplyWorkspaceFileMutation(
                updatedFiles = nextFiles,
                changedPath = keepPath,
                outputLines = listOf(LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[OK] Directory ready: $dirArg")),
              )
            } else {
              LxrTerminalCommandAction.DispatchInternalShell(
                shellCommand = "mkdir -p \"$dirArg\"",
                descriptionBn = "LxR Internal Runtime-এ ডিরেক্টরি তৈরি হচ্ছে: $dirArg",
              )
            }
          }
        }
      }

      low.startsWith("touch ") -> {
        val filePath = sanitizeRelPath(cmd.substring(6))
        if (project == null) {
          LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "প্রথমে একটি প্রজেক্ট খুলুন।")))
        } else if (filePath.isBlank()) {
          LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: touch <relative/file/path>")))
        } else {
          val existing = project.files[filePath]
          val nextFiles = project.files.toMutableMap()
          if (!nextFiles.containsKey(filePath)) nextFiles[filePath] = ""
          LxrTerminalCommandAction.ApplyWorkspaceFileMutation(
            updatedFiles = nextFiles,
            changedPath = filePath,
            backup = existing?.let { FileBackupSnapshot(filePath, it, reason = "Before touch $filePath") },
            outputLines = listOf(LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[OK] File ready: $filePath")),
          )
        }
      }

      low.startsWith("write ") -> handleWriteCommand(cmd, project)

      low.startsWith("replace ") -> handleReplaceCommand(cmd, project)

      low.startsWith("mv ") -> handleMoveOrCopyCommand(cmd, project, isCopy = false)

      low.startsWith("cp ") -> handleMoveOrCopyCommand(cmd, project, isCopy = true)

      low.startsWith("rm ") -> {
        val query = cmd.substring(3).trim()
        if (project == null) {
          LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "প্রথমে একটি প্রজেক্ট খুলুন।")))
        } else {
          val matchKey = resolveProjectFileKey(project, query)
          if (matchKey == null) {
            LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "rm: $query: No such file")))
          } else {
            LxrTerminalCommandAction.RequestDeleteProjectFile(matchKey)
          }
        }
      }

      low.startsWith("edit ") -> {
        val query = cmd.substring(5).trim()
        if (project == null) {
          LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "প্রথমে একটি প্রজেক্ট খুলুন।")))
        } else {
          val matchKey = resolveProjectFileKey(project, query)
          if (matchKey == null) {
            LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ফাইল '$query' পাওয়া যায়নি।")))
          } else {
            LxrTerminalCommandAction.OpenFileInEditor(matchKey)
          }
        }
      }

      low == "status" || low == "env" -> {
        val lines =
          listOf(
            LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== LxR-Termux লাইভ পরিবেশ রিপোর্ট ==="),
            LxrTerminalLine(
              LxrTerminalLineKind.OUTPUT,
              "• Termux: ${if (termuxStatus.termuxInstalled) "ইনস্টল আছে ✓" else "পাওয়া যায়নি ✗"} | RUN_COMMAND: ${if (termuxStatus.runCommandPermissionGranted) "চালু ✓" else "বন্ধ ⚠"}",
            ),
            LxrTerminalLine(
              LxrTerminalLineKind.OUTPUT,
              "• SAF Download এক্সেস: ${termuxStatus.safFolderLabel.ifBlank { "অপেক্ষমান" }} | Live Monitoring: ${if (liveMonitoringEnabled) "ON ✓" else "OFF"}",
            ),
            LxrTerminalLine(
              LxrTerminalLineKind.OUTPUT,
              "• Workspace Path: ${sharedDir?.absolutePath ?: termuxStatus.sharedDownloadDirPath.ifBlank { "Downloads/LXR-AppBuilder" }}",
            ),
            LxrTerminalLine(
              LxrTerminalLineKind.OUTPUT,
              "• Active Project: ${project?.name ?: "None"} (${project?.buildStatus?.labelBn ?: "Idle"})",
            ),
          )
        LxrTerminalCommandAction.LocalOutput(lines)
      }

      low == "pkg install" || low == "pkg install & build" || low == "setup" ->
        LxrTerminalCommandAction.DispatchTermuxShell(
          shellCommand = PACKAGE_INSTALL_COMMAND,
          descriptionBn = "প্রয়োজনীয় Termux বিল্ড প্যাকেজ (openjdk-17, gradle, aapt2, wget, unzip) ইনস্টল হচ্ছে...",
        )

      low == "pkg check" || low == "sdk check" ->
        LxrTerminalCommandAction.DispatchTermuxShell(
          shellCommand = ENV_INSPECT_COMMAND,
          descriptionBn = "Termux-এ Java, Gradle, AAPT2 ও Android SDK টুলস পরীক্ষা চলছে...",
        )

      low == "clean" || low == "unlock" ->
        LxrTerminalCommandAction.DispatchTermuxShell(
          shellCommand = LOCK_CLEANUP_COMMAND,
          descriptionBn = "Gradle .lock ফাইল ও আটকে থাকা বিল্ড লক পরিষ্কার করা হচ্ছে...",
        )

      low == "build" || low == "./gradlew assembledebug" || low == "gradle assembledebug" || low == "run" ->
        LxrTerminalCommandAction.TriggerSyncAndBuildDebug

      low == "build release" || low == "./gradlew assemblerelease" || low == "gradle assemblerelease" ->
        LxrTerminalCommandAction.TriggerSyncAndBuildRelease

      low == "test" || low == "./gradlew test" || low == "./gradlew testdebugunittest" -> {
        val slug = project?.slug ?: "workspace"
        LxrTerminalCommandAction.DispatchTermuxShell(
          shellCommand = "cd ~/LXR-AppBuilder/$slug && ./gradlew testDebugUnitTest --stacktrace",
          descriptionBn = "প্রজেক্টের Gradle ইউনিট টেস্ট চালানো হচ্ছে...",
        )
      }

      low == "verify" || low == "check apk" ->
        LxrTerminalCommandAction.TriggerVerifyApk

      low == "fix" || low == "autofix" || low == "auto-fix" ->
        LxrTerminalCommandAction.TriggerCommandAutoFix

      low == "ai-fix" || low == "aifix" ->
        LxrTerminalCommandAction.TriggerAiDeepFix

      low.startsWith("termux:") || low.startsWith("external:") -> {
        val externalCmd = cmd.substringAfter(':').trim()
        if (externalCmd.isBlank()) {
          LxrTerminalCommandAction.LocalOutput(
            listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: termux: <command>"))
          )
        } else {
          val dangerReason =
            LxrRootCauseRepairEngine.requiresSensitiveApproval(
              targetPath = null,
              before = null,
              after = null,
              repairCommand = externalCmd,
            )
          val extAction =
            LxrTerminalCommandAction.DispatchTermuxShell(
              shellCommand = externalCmd,
              descriptionBn = "[OPTIONAL EXTERNAL TERMUX] কমান্ড পাঠানো হচ্ছে: $externalCmd",
            )
          if (dangerReason != null) {
            LxrTerminalCommandAction.RequireUserApproval(
              title = "ঝুঁকিপূর্ণ বাহ্যিক Termux কমান্ডের অনুমতি প্রয়োজন",
              message = dangerReason,
              approvedAction = extAction,
            )
          } else {
            extAction
          }
        }
      }

      else -> {
        val dangerReason =
          LxrRootCauseRepairEngine.requiresSensitiveApproval(
            targetPath = null,
            before = null,
            after = null,
            repairCommand = cmd,
          )
        val internalAction =
          LxrTerminalCommandAction.DispatchInternalShell(
            shellCommand = cmd,
            descriptionBn = "LxR Internal Runtime (${LxrInternalRuntimeExecutor.resolveShellExecutable()}) কমান্ড চলছে: $cmd",
          )
        if (dangerReason != null) {
          LxrTerminalCommandAction.RequireUserApproval(
            title = "ঝুঁকিপূর্ণ কমান্ডের অনুমতি প্রয়োজন",
            message = dangerReason,
            approvedAction = internalAction,
          )
        } else {
          internalAction
        }
      }
    }
  }

  private fun handleWriteCommand(cmd: String, project: AppBuilderProject?): LxrTerminalCommandAction {
    if (project == null) {
      return LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "প্রথমে একটি প্রজেক্ট খুলুন।")))
    }
    val sep = "<<<"
    val bodyIdx = cmd.indexOf(sep)
    if (bodyIdx <= 6) {
      return LxrTerminalCommandAction.LocalOutput(
        listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: write <file> <<< <content>"))
      )
    }
    val rawPath = cmd.substring(6, bodyIdx).trim()
    val resolved = resolveProjectFileKey(project, rawPath) ?: sanitizeRelPath(rawPath)
    if (resolved.isBlank()) {
      return LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "অবৈধ ফাইল পাথ।")))
    }
    val content = cmd.substring(bodyIdx + sep.length).trimStart().replace("\\n", "\n")
    val validation = LxrRootCauseRepairEngine.validatePatchedContent(resolved, content)
    if (!validation.valid) {
      return LxrTerminalCommandAction.LocalOutput(
        listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ভ্যালিডেশন ব্যর্থ: ${validation.reasonBn}"))
      )
    }
    val orig = project.files[resolved]
    val nextFiles = project.files.toMutableMap().apply { put(resolved, content) }
    val diffPreview = LxrRootCauseRepairEngine.buildUnifiedDiff(resolved, orig.orEmpty(), content)
    val mutation =
      LxrTerminalCommandAction.ApplyWorkspaceFileMutation(
        updatedFiles = nextFiles,
        changedPath = resolved,
        backup = orig?.let { FileBackupSnapshot(resolved, it, reason = "Before terminal write $resolved") },
        outputLines =
          listOf(
            LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[OK] Written & validated: $resolved"),
            LxrTerminalLine(LxrTerminalLineKind.MONITOR, diffPreview),
          ),
      )
    val approvalReason = LxrRootCauseRepairEngine.requiresSensitiveApproval(resolved, orig, content, null)
    return if (approvalReason != null) {
      LxrTerminalCommandAction.RequireUserApproval(
        title = "সংবেদনশীল ফাইল পরিবর্তনের অনুমতি",
        message = approvalReason,
        approvedAction = mutation,
      )
    } else {
      mutation
    }
  }

  private fun handleReplaceCommand(cmd: String, project: AppBuilderProject?): LxrTerminalCommandAction {
    if (project == null) {
      return LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "প্রথমে একটি প্রজেক্ট খুলুন।")))
    }
    val rest = cmd.substring(8).trim()
    val firstSpace = rest.indexOf(' ')
    val arrowIdx = rest.indexOf("=>")
    if (firstSpace <= 0 || arrowIdx <= firstSpace) {
      return LxrTerminalCommandAction.LocalOutput(
        listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: replace <file> <old> => <new>"))
      )
    }
    val query = rest.substring(0, firstSpace).trim()
    val matched = resolveProjectFileKey(project, query)
      ?: return LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ফাইল '$query' পাওয়া যায়নি।")))
    val oldText = rest.substring(firstSpace + 1, arrowIdx).trim().replace("\\n", "\n")
    val newText = rest.substring(arrowIdx + 2).trim().replace("\\n", "\n")
    val orig = project.files[matched].orEmpty()
    if (!orig.contains(oldText)) {
      return LxrTerminalCommandAction.LocalOutput(
        listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "replace: '$oldText' অংশটি $matched-এ পাওয়া যায়নি।"))
      )
    }
    val updated = orig.replaceFirst(oldText, newText)
    val validation = LxrRootCauseRepairEngine.validatePatchedContent(matched, updated)
    if (!validation.valid) {
      return LxrTerminalCommandAction.LocalOutput(
        listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "প্যাচ ভ্যালিডেশন ব্যর্থ: ${validation.reasonBn}"))
      )
    }
    val diff = LxrRootCauseRepairEngine.buildUnifiedDiff(matched, orig, updated)
    val nextFiles = project.files.toMutableMap().apply { put(matched, updated) }
    val mutation =
      LxrTerminalCommandAction.ApplyWorkspaceFileMutation(
        updatedFiles = nextFiles,
        changedPath = matched,
        backup = FileBackupSnapshot(matched, orig, reason = "Before terminal replace $matched"),
        outputLines =
          listOf(
            LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[PATCH VALIDATED] $matched"),
            LxrTerminalLine(LxrTerminalLineKind.MONITOR, diff),
          ),
      )
    val approvalReason = LxrRootCauseRepairEngine.requiresSensitiveApproval(matched, orig, updated, null)
    return if (approvalReason != null) {
      LxrTerminalCommandAction.RequireUserApproval(
        title = "সংবেদনশীল ফাইল প্যাচের অনুমতি",
        message = approvalReason,
        approvedAction = mutation,
      )
    } else {
      mutation
    }
  }

  private fun handleMoveOrCopyCommand(
    cmd: String,
    project: AppBuilderProject?,
    isCopy: Boolean,
  ): LxrTerminalCommandAction {
    if (project == null) {
      return LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "প্রথমে একটি প্রজেক্ট খুলুন।")))
    }
    val parts = cmd.substring(3).trim().split(Regex("\\s+"), limit = 2)
    val srcQuery = parts.getOrNull(0).orEmpty()
    val dstRaw = sanitizeRelPath(parts.getOrNull(1).orEmpty())
    val srcKey = resolveProjectFileKey(project, srcQuery)
    if (srcKey == null || dstRaw.isBlank()) {
      val op = if (isCopy) "cp" else "mv"
      return LxrTerminalCommandAction.LocalOutput(listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ব্যবহার: $op <source> <dest>")))
    }
    val content = project.files[srcKey].orEmpty()
    val nextFiles = project.files.toMutableMap()
    nextFiles[dstRaw] = content
    if (!isCopy && srcKey != dstRaw) nextFiles.remove(srcKey)
    val verb = if (isCopy) "Copied" else "Moved"
    return LxrTerminalCommandAction.ApplyWorkspaceFileMutation(
      updatedFiles = nextFiles,
      changedPath = dstRaw,
      backup = FileBackupSnapshot(srcKey, content, reason = "Before $verb $srcKey -> $dstRaw"),
      outputLines = listOf(LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[OK] $verb $srcKey -> $dstRaw")),
    )
  }

  fun resolveProjectFileKey(project: AppBuilderProject, query: String): String? {
    val clean = query.trim().trimStart('/')
    if (clean.isBlank()) return null
    return project.files.keys.firstOrNull { it.equals(clean, ignoreCase = true) }
      ?: project.files.keys.firstOrNull { it.endsWith("/$clean", ignoreCase = true) }
      ?: project.files.keys.firstOrNull { it.endsWith(clean, ignoreCase = true) }
      ?: project.files.keys.firstOrNull { it.contains(clean, ignoreCase = true) }
  }

  private fun sanitizeRelPath(raw: String): String =
    raw.trim()
      .trim('"', '\'')
      .replace('\\', '/')
      .split('/')
      .filter { it.isNotBlank() && it != "." && it != ".." }
      .joinToString("/")

  /**
   * Delegates all failure analysis and repair strictly through LxrRootCauseRepairEngine:
   * READ ERROR -> IDENTIFY ROOT CAUSE -> INSPECT SOURCE -> CREATE FIX -> APPLY PATCH -> VALIDATE.
   * Respects anti-loop blocking and sensitive user-approval gates.
   */
  fun diagnoseAndBuildFixCommand(
    project: AppBuilderProject,
    consoleLogs: List<String>,
    existingDiagnosis: BuildErrorDiagnosis?,
    termuxStatus: TermuxEnvironmentStatus,
    attemptCount: Int = 1,
    attemptHistory: List<FailedRepairAttempt> = emptyList(),
    sharedDir: File? = null,
    context: Context? = null,
  ): LxrCommandFixOutcome {
    val combinedLog =
      listOfNotNull(
        existingDiagnosis?.rawLogSnippet,
        consoleLogs.takeLast(45).joinToString("\n"),
      ).joinToString("\n").trim()

    val effectiveHistory =
      if (attemptHistory.isNotEmpty()) {
        attemptHistory
      } else if (existingDiagnosis != null && existingDiagnosis.errorFingerprint.isNotBlank()) {
        listOf(
          FailedRepairAttempt(
            fingerprint = existingDiagnosis.errorFingerprint,
            category = existingDiagnosis.errorCategory,
            rootCause = existingDiagnosis.rootCauseBn,
            failedCommand = "previous",
            affectedFile = existingDiagnosis.affectedFile,
            lineNumber = existingDiagnosis.lineNumber,
            attemptNumber = existingDiagnosis.attemptCount.coerceAtLeast(1),
            attemptedSolution = existingDiagnosis.suggestedFixBn,
            patchHash = existingDiagnosis.patchHash,
            previousResult = existingDiagnosis.repairStatus.badgeText,
            isTransientNetworkError = existingDiagnosis.isTemporaryNetworkFailure,
          )
        )
      } else {
        emptyList()
      }

    val repair =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        project = project,
        errorLog = combinedLog.ifBlank { "check project source and build environment" },
        failedCommand = "fix",
        attemptHistory = effectiveHistory,
        sharedDir = sharedDir,
        termuxStatus = termuxStatus,
        context = context,
      )

    if (repair.blockedByAntiLoop || repair.diagnosis.requiresUserApproval) {
      return LxrCommandFixOutcome(
        applied = false,
        summaryBn = repair.diagnosis.approvalReasonBn.ifBlank { repair.diagnosis.suggestedFixBn },
        repairCommand = "",
        diagnosis = repair.diagnosis.copy(attemptCount = maxOf(attemptCount, repair.diagnosis.attemptCount)),
        updatedFiles = project.files,
        backups = emptyList(),
        attemptRecord = repair.newAttemptRecord,
        blockedByAntiLoop = repair.blockedByAntiLoop,
        repairStatus = repair.diagnosis.repairStatus,
      )
    }

    if (repair.diagnosis.autoFixApplied) {
      val repairCmd =
        repair.repairCommand
          ?: "$LOCK_CLEANUP_COMMAND && bash /sdcard/Download/LXR-AppBuilder/${project.slug}/lxr_termux_build.sh"
      return LxrCommandFixOutcome(
        applied = true,
        summaryBn = repair.diagnosis.suggestedFixBn,
        repairCommand = repairCmd,
        diagnosis = repair.diagnosis.copy(attemptCount = maxOf(attemptCount, repair.diagnosis.attemptCount)),
        updatedFiles = repair.updatedFiles,
        backups = repair.backups,
        attemptRecord = repair.newAttemptRecord,
        blockedByAntiLoop = false,
        repairStatus = repair.diagnosis.repairStatus,
      )
    }

    return LxrCommandFixOutcome(
      applied = false,
      summaryBn = repair.diagnosis.suggestedFixBn,
      repairCommand = "",
      diagnosis = repair.diagnosis.copy(attemptCount = maxOf(attemptCount, repair.diagnosis.attemptCount)),
      updatedFiles = project.files,
      backups = emptyList(),
      attemptRecord = repair.newAttemptRecord,
      blockedByAntiLoop = false,
      repairStatus = repair.diagnosis.repairStatus,
    )
  }
}
