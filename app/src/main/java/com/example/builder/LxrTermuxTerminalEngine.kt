package com.example.builder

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
)

sealed class LxrTerminalCommandAction {
  data class LocalOutput(
    val lines: List<LxrTerminalLine>,
    val clearFirst: Boolean = false,
  ) : LxrTerminalCommandAction()

  data object TriggerSyncAndBuildDebug : LxrTerminalCommandAction()
  data object TriggerSyncAndBuildRelease : LxrTerminalCommandAction()
  data object TriggerVerifyApk : LxrTerminalCommandAction()
  data object TriggerCommandAutoFix : LxrTerminalCommandAction()
  data object TriggerAiDeepFix : LxrTerminalCommandAction()
  data class ToggleLiveMonitoring(val enabled: Boolean) : LxrTerminalCommandAction()
  data class DispatchTermuxShell(
    val shellCommand: String,
    val descriptionBn: String,
  ) : LxrTerminalCommandAction()
}

/**
 * Core command parser and command-driven self-repair engine for the LxR-Termux workspace
 * inside the Apps Builder section. Keeps project file inspection deterministic and produces
 * concrete shell + source repairs without unsafe arbitrary side effects.
 */
object LxrTermuxTerminalEngine {

  const val PACKAGE_INSTALL_COMMAND =
    "pkg update -y && pkg install -y openjdk-17 gradle aapt2 wget unzip"

  const val LOCK_CLEANUP_COMMAND =
    "find ~/.gradle -name '*.lock' -delete && echo '[OK] Gradle locks cleared'"

  const val ENV_INSPECT_COMMAND =
    "for t in java gradle aapt2 wget unzip keytool sdkmanager; do which \$t >/dev/null 2>&1 && echo \"[OK] \$t\" || echo \"[MISSING] \$t\"; done"

  fun defaultWelcomeLines(project: AppBuilderProject?): List<LxrTerminalLine> =
    listOf(
      LxrTerminalLine(
        kind = LxrTerminalLineKind.MONITOR,
        text = "LxR-Termux Live Monitoring প্রস্তুত • স্বয়ংক্রিয় সমস্যা শনাক্তকরণ ও কমান্ড-ভিত্তিক ফিক্স সক্রিয়",
      ),
      LxrTerminalLine(
        kind = LxrTerminalLineKind.OUTPUT,
        text = "\$ pkg install & build",
      ),
      LxrTerminalLine(
        kind = LxrTerminalLineKind.OUTPUT,
        text = "\$ ./gradlew ${project?.buildMode?.gradleTask ?: "assembleRelease"}",
      ),
      LxrTerminalLine(
        kind = LxrTerminalLineKind.SUCCESS,
        text =
          if (project?.apkResult?.exists == true) "[OK] APK Build Ready: ${project.apkResult.apkFileName}"
          else "[OK] LxR-Termux Terminal Ready (${project?.name ?: "কোনো প্রজেক্ট খোলা নেই"})",
      ),
    )

  fun helpLines(): List<LxrTerminalLine> =
    listOf(
      LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== LxR-Termux কমান্ড তালিকা ==="),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• help                  -> সব কমান্ড দেখান"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• ls / tree             -> প্রজেক্ট ফাইল ও Download ওয়ার্কস্পেস দেখুন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• cat <file>            -> নির্দিষ্ট ফাইলের কোড দেখুন"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• status / env          -> Termux, SDK, SAF, Live Monitor অবস্থা"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• pkg install           -> Termux-এ openjdk-17, gradle, aapt2, wget ইনস্টল"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• clean                 -> Gradle .lock ও ক্যাশ পরিষ্কার কমান্ড"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• build / build release -> Live Monitoring সহ APK বিল্ড শুরু"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• verify                -> build.log ও APK আউটপুট যাচাই"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• fix / ai-fix          -> কমান্ড ও কোড দিয়ে স্বয়ংক্রিয় সমস্যা ফিক্স"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• monitor on | off      -> LxR Live মনিটরিং চালু/বন্ধ"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• clear                 -> টার্মিনাল স্ক্রিন পরিষ্কার"),
      LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "• যেকোনো Termux শেল কমান্ড (যেমন: gradle -v, pkg list-installed, ls -la)"),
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
        LxrTerminalCommandAction.LocalOutput(
          lines = listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "টার্মিনাল স্ক্রিন পরিষ্কার করা হয়েছে ✓")),
          clearFirst = true,
        )

      low == "help" || low == "?" ->
        LxrTerminalCommandAction.LocalOutput(helpLines())

      low == "monitor on" || low == "live on" ->
        LxrTerminalCommandAction.ToggleLiveMonitoring(true)

      low == "monitor off" || low == "live off" ->
        LxrTerminalCommandAction.ToggleLiveMonitoring(false)

      low == "ls" || low == "dir" || low == "tree" -> {
        val lines = mutableListOf<LxrTerminalLine>()
        if (project == null) {
          lines += LxrTerminalLine(LxrTerminalLineKind.ERROR, "কোনো প্রজেক্ট সক্রিয় নেই — প্রথমে Dashboard থেকে অ্যাপ তৈরি বা History থেকে খুলুন।")
        } else {
          lines += LxrTerminalLine(LxrTerminalLineKind.MONITOR, "প্রজেক্ট: ${project.name} (${project.files.size}টি ফাইল)")
          project.files.keys.sorted().forEach { p ->
            val bytes = project.files[p]?.length ?: 0
            lines += LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "  • $p ($bytes chars)")
          }
          if (sharedDir != null && sharedDir.exists()) {
            val diskCount = sharedDir.listFiles()?.size ?: 0
            lines += LxrTerminalLine(LxrTerminalLineKind.SUCCESS, "[SYNC DIR] ${sharedDir.absolutePath} ($diskCount top items)")
          }
        }
        LxrTerminalCommandAction.LocalOutput(lines)
      }

      low.startsWith("cat ") -> {
        val query = cmd.substring(4).trim()
        if (project == null) {
          LxrTerminalCommandAction.LocalOutput(
            listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "কোনো প্রজেক্ট খোলা নেই।"))
          )
        } else {
          val matchKey =
            project.files.keys.firstOrNull { it.equals(query, ignoreCase = true) }
              ?: project.files.keys.firstOrNull { it.endsWith(query, ignoreCase = true) }
              ?: project.files.keys.firstOrNull { it.contains(query, ignoreCase = true) }
          if (matchKey == null) {
            LxrTerminalCommandAction.LocalOutput(
              listOf(LxrTerminalLine(LxrTerminalLineKind.ERROR, "ফাইল '$query' পাওয়া যায়নি।"))
            )
          } else {
            val previewLines =
              LxrSecretRedactor.redactSecrets(project.files[matchKey].orEmpty())
                .lines()
                .take(40)
                .mapIndexed { idx, line ->
                  LxrTerminalLine(LxrTerminalLineKind.OUTPUT, "${(idx + 1).toString().padStart(3)}: $line")
                }
            LxrTerminalCommandAction.LocalOutput(
              listOf(LxrTerminalLine(LxrTerminalLineKind.MONITOR, "=== $matchKey ===")) + previewLines
            )
          }
        }
      }

      low == "status" || low == "env" || low == "pwd" -> {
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

      low == "verify" || low == "check apk" ->
        LxrTerminalCommandAction.TriggerVerifyApk

      low == "fix" || low == "autofix" || low == "auto-fix" ->
        LxrTerminalCommandAction.TriggerCommandAutoFix

      low == "ai-fix" || low == "aifix" ->
        LxrTerminalCommandAction.TriggerAiDeepFix

      else ->
        LxrTerminalCommandAction.DispatchTermuxShell(
          shellCommand = cmd,
          descriptionBn = "Termux শেল কমান্ড চালানো হচ্ছে: $cmd",
        )
    }
  }

  /**
   * Diagnoses build, environment, lock, AAPT2, SDK, permission, or source errors and returns BOTH:
   * 1) repaired workspace files (when applicable), and
   * 2) the concrete Termux repair shell command to execute automatically.
   */
  fun diagnoseAndBuildFixCommand(
    project: AppBuilderProject,
    consoleLogs: List<String>,
    existingDiagnosis: BuildErrorDiagnosis?,
    termuxStatus: TermuxEnvironmentStatus,
    attemptCount: Int = 1,
  ): LxrCommandFixOutcome {
    val combinedLog =
      listOfNotNull(
        existingDiagnosis?.rawLogSnippet,
        consoleLogs.takeLast(35).joinToString("\n"),
      ).joinToString("\n").trim()
    val low = combinedLog.lowercase()

    // Case 1: Missing Termux setup / RUN_COMMAND external apps setting
    if (low.contains("allow-external-apps") || (low.contains("termux") && low.contains("permission"))) {
      val setupCmd =
        "mkdir -p ~/.termux && (grep -q 'allow-external-apps' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties) && termux-reload-settings && echo '[OK] allow-external-apps enabled'"
      val diag =
        BuildErrorDiagnosis(
          rawLogSnippet = combinedLog.takeLast(600),
          rootCauseBn = "Termux-এ বাহ্যিক কমান্ড চালানোর অনুমতি (`allow-external-apps=true`) সক্রিয় নেই।",
          suggestedFixBn = "Termux কনফিগারেশন ফিক্স কমান্ড (`allow-external-apps=true` + reload) প্রস্তুত ও পাঠানো হয়েছে।",
          affectedFile = "~/.termux/termux.properties",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        )
      return LxrCommandFixOutcome(
        applied = true,
        summaryBn = diag.suggestedFixBn,
        repairCommand = setupCmd,
        diagnosis = diag,
        updatedFiles = project.files,
      )
    }

    // Case 2: Missing command (java / gradle / aapt2 / wget / unzip)
    if (low.contains("command not found") || low.contains("not found") && (low.contains("gradle") || low.contains("aapt2") || low.contains("java"))) {
      val diag =
        BuildErrorDiagnosis(
          rawLogSnippet = combinedLog.takeLast(600),
          rootCauseBn = "Termux-এ প্রয়োজনীয় বিল্ড টুলস (OpenJDK 17, Gradle বা AAPT2) ইনস্টল নেই।",
          suggestedFixBn = "অটো-প্যাকেজ ইনস্টল কমান্ড (`pkg install -y openjdk-17 gradle aapt2 wget unzip`) চালু করা হয়েছে।",
          affectedFile = "Termux packages",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        )
      return LxrCommandFixOutcome(
        applied = true,
        summaryBn = diag.suggestedFixBn,
        repairCommand = PACKAGE_INSTALL_COMMAND,
        diagnosis = diag,
        updatedFiles = project.files,
      )
    }

    // Case 3: Missing Android SDK / ANDROID_HOME
    if (low.contains("sdk location not found") || low.contains("android_home") || low.contains("failed to find target with hash string")) {
      val sdkCmd =
        "mkdir -p ~/android-sdk/cmdline-tools && export ANDROID_HOME=~/android-sdk ANDROID_SDK_ROOT=~/android-sdk && printf 'sdk.dir=%s\\n' \"\$ANDROID_HOME\" > ~/LXR-AppBuilder/${project.slug}/local.properties && (yes | sdkmanager --licenses >/dev/null 2>&1 || true) && sdkmanager 'platforms;android-36' 'build-tools;35.0.0'"
      val diag =
        BuildErrorDiagnosis(
          rawLogSnippet = combinedLog.takeLast(600),
          rootCauseBn = "Android SDK (`ANDROID_HOME` / `local.properties`) বা টার্গেট প্ল্যাটফর্ম ৩৬ মিসিং আছে।",
          suggestedFixBn = "`local.properties` + `sdkmanager platforms;android-36` ফিক্স কমান্ড পাঠানো হয়েছে।",
          affectedFile = "local.properties",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        )
      return LxrCommandFixOutcome(
        applied = true,
        summaryBn = diag.suggestedFixBn,
        repairCommand = sdkCmd,
        diagnosis = diag,
        updatedFiles = project.files,
      )
    }

    // Case 4: Delegate to AutoErrorFixer (OOM, Exit 130, AAPT2 ARM64, Dependencies, Compose, XML, MainActivity)
    val prevSig = existingDiagnosis?.let { AutoErrorFixer.computeErrorSignature(it.rawLogSnippet) }
    val (diag, repairedFiles) =
      AutoErrorFixer.diagnoseAndRepair(
        project = project,
        errorLog = combinedLog.ifBlank { "check gradle lock and project health" },
        previousSignature = prevSig,
        attemptCount = attemptCount,
      )

    if (diag.autoFixApplied) {
      val cleanAndRebuildCmd =
        "$LOCK_CLEANUP_COMMAND && bash /sdcard/Download/LXR-AppBuilder/${project.slug}/lxr_termux_build.sh"
      return LxrCommandFixOutcome(
        applied = true,
        summaryBn = "${diag.suggestedFixBn} (সোর্স ফাইল সিঙ্ক ও Termux লক পরিষ্কার করা হয়েছে)",
        repairCommand = cleanAndRebuildCmd,
        diagnosis = diag,
        updatedFiles = repairedFiles,
      )
    }

    // Case 5: Preventive health check & Gradle lock clear + workspace refresh
    val preventiveCmd =
      if (!termuxStatus.termuxInstalled) LOCK_CLEANUP_COMMAND
      else "$LOCK_CLEANUP_COMMAND && $ENV_INSPECT_COMMAND"
    val fallbackDiag =
      BuildErrorDiagnosis(
        rawLogSnippet = combinedLog.takeLast(600),
        rootCauseBn = if (combinedLog.isBlank()) "সক্রিয় বিল্ড কোনো গুরুতর ত্রুটি দেখায়নি।" else diag.rootCauseBn,
        suggestedFixBn =
          "Gradle .lock ফাইল পরিষ্কার ও পরিবেশ যাচাই কমান্ড চালানো হয়েছে; জটিল কোড ত্রুটির জন্য AI Deep Fix ব্যবহার করুন।",
        affectedFile = diag.affectedFile,
        autoFixApplied = false,
        attemptCount = attemptCount,
        isRepeatedSameError = diag.isRepeatedSameError,
      )
    return LxrCommandFixOutcome(
      applied = false,
      summaryBn = fallbackDiag.suggestedFixBn,
      repairCommand = preventiveCmd,
      diagnosis = fallbackDiag,
      updatedFiles = project.files,
    )
  }
}
