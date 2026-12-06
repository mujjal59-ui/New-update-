package com.example.builder

import android.content.Context
import android.util.Log
import com.example.service.LxrAutonomousOrchestrator
import com.example.service.LxrCriticalNetworkEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

object AppProjectGenerator {
  private const val TAG = "LxrAppGenerator"

  fun inferCategoryAndNameFromPrompt(
    rawPrompt: String,
    requestedName: String? = null,
    requestedCategory: String? = null,
  ): Triple<String, AppCategory, ProgrammingLanguage> {
    val combined = "${requestedName.orEmpty()} ${requestedCategory.orEmpty()} $rawPrompt".lowercase()
    val category =
      when {
        combined.contains("calc") || combined.contains("ক্যালকুলেটর") || combined.contains("হিসাব") -> AppCategory.CALCULATOR
        combined.contains("game") || combined.contains("গেম") || combined.contains("tic") || combined.contains("puzzle") -> AppCategory.MINI_GAME
        combined.contains("ai") || combined.contains("assistant") || combined.contains("অ্যাসিস্ট্যান্ট") -> AppCategory.AI_ASSISTANT
        combined.contains("chat") || combined.contains("চ্যাট") -> AppCategory.CHATTING
        combined.contains("voice") || combined.contains("ভয়েস") -> AppCategory.VOICE_ASSISTANT
        combined.contains("note") || combined.contains("নোট") || combined.contains("diary") -> AppCategory.NOTES
        combined.contains("todo") || combined.contains("task") || combined.contains("টাস্ক") -> AppCategory.PRODUCTIVITY
        combined.contains("quiz") || combined.contains("কুইজ") || combined.contains("edu") || combined.contains("শিক্ষা") -> AppCategory.EDUCATION
        combined.contains("music") || combined.contains("মিউজিক") -> AppCategory.MUSIC_PLAYER
        combined.contains("video") || combined.contains("ভিডিও") -> AppCategory.VIDEO_PLAYER
        combined.contains("shop") || combined.contains("ecommerce") || combined.contains("ই-কমার্স") -> AppCategory.ECOMMERCE
        combined.contains("business") || combined.contains("বিজনেস") -> AppCategory.BUSINESS
        else -> AppCategory.CUSTOM
      }

    val defaultName =
      when (category) {
        AppCategory.CALCULATOR -> "LXR Smart Calculator"
        AppCategory.MINI_GAME -> "LXR Tic-Tac-Toe Arena"
        AppCategory.AI_ASSISTANT -> "LXR Pocket AI Assistant"
        AppCategory.NOTES -> "LXR Smart Notes"
        AppCategory.PRODUCTIVITY -> "LXR Task Planner"
        else -> "LXR Custom App"
      }
    val chosenName = requestedName?.trim()?.takeIf { it.isNotBlank() } ?: defaultName
    val lang =
      if (combined.contains("java")) ProgrammingLanguage.JAVA
      else if (combined.contains("xml")) ProgrammingLanguage.KOTLIN
      else ProgrammingLanguage.KOTLIN_COMPOSE
    return Triple(chosenName, category, lang)
  }

  private val planSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "requirementSummary" to Schema.string(description = "Concise Bengali requirement analysis of the requested Android app."),
        "architecturePlan" to Schema.string(description = "Concise architecture breakdown (packages, screens, components) in Bengali/English."),
        "keyFeatures" to Schema.array(items = Schema.string(), description = "3 to 5 key screens or features to implement."),
      )
    )
  }

  private val freePlanModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.5-flash-lite",
      generationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
      },
    )
  }

  private val freeCodeModel by lazy {
    Firebase.ai.generativeModel(modelName = "gemini-3.8-flash")
  }

  internal fun resolveConfiguredCodeModelName(context: Context? = null): String {
    val raw =
      (context?.let { com.example.data.Store.customCodeModelName(it) }
        ?: com.example.data.RiyaState.customCodeModel.value)
        .trim()
    return if (raw.isNotBlank() && raw.startsWith("gemini-", ignoreCase = true)) raw else "gemini-3.8-flash"
  }

  internal fun activeCodeModel(context: Context? = null): com.google.firebase.ai.GenerativeModel {
    val configured = resolveConfiguredCodeModelName(context)
    return if (!configured.equals("gemini-3.8-flash", ignoreCase = true)) {
      Firebase.ai.generativeModel(modelName = configured)
    } else {
      freeCodeModel
    }
  }

  suspend fun runAutomaticDevelopmentPipeline(
    draft: AppBuilderProject,
    context: Context? = null,
    onStageProgress: (stage: DevelopmentStage, progress: Float, logLine: String) -> Unit,
  ): AppBuilderProject {
    val pkg = AppProjectTemplates.sanitizePackageName(draft.packageName, draft.slug)
    val baseProject = draft.copy(packageName = pkg)
    val collectedLogs = mutableListOf<String>()

    fun step(stage: DevelopmentStage, msg: String) {
      val progress = stage.stepNumber / 10f
      val formatted = "[ধাপ ${stage.stepNumber}/10 • ${stage.titleBn}] $msg"
      collectedLogs.add(formatted)
      onStageProgress(stage, progress, formatted)
    }

    // 1. Requirement Analysis (15-Agent Collaboration + Free Firebase AI + Local Offline Hybrid)
    val agentCodes = LxrCriticalNetworkEngine.selectAgentCodesForPrompt("${baseProject.name} ${baseProject.description} android app kotlin compose")
    val specialistReport =
      if (context != null) {
        withTimeoutOrNull(4_500L) {
          runCatching {
            LxrAutonomousOrchestrator.executeAutonomousTask(
              ctx = context,
              prompt = "Android App architecture & QA plan for ${baseProject.name}: ${baseProject.description}",
              screenContext = "AppBuilder:${baseProject.category.titleEn}",
              recordInMonitor = false,
            )
          }.getOrNull()
        }
      } else null

    step(
      DevelopmentStage.REQUIREMENT_ANALYSIS,
      "১৫-এজেন্ট (${agentCodes.joinToString(", ") { it.name }}) ও বিবরণ বিশ্লেষণ চলছে...",
    )
    val (analysisText, archText) = analyzeRequirementsWithFreeAiOrLocal(baseProject, specialistReport?.finalSummaryBn)
    delay(120)

    // 2. App Architecture
    step(DevelopmentStage.APP_ARCHITECTURE, "MVVM এবং Clean Android প্যাকেজ আর্কিটেকচার সাজানো হয়েছে ($pkg)")
    delay(100)

    // 3. UI/UX Design
    step(
      DevelopmentStage.UI_UX_DESIGN,
      "ডিজাইন থিম '${baseProject.designTheme.labelBn}' (${baseProject.designTheme.primaryHex}) প্রয়োগ করা হয়েছে",
    )
    delay(100)

    // 4-9. Source, XML/Kotlin/Java, Resources, Structure, Dependencies, Build Config
    step(DevelopmentStage.SOURCE_CODE, "${baseProject.language.labelBn} সোর্স কোড তৈরি হচ্ছে...")
    val generatedFiles = AppProjectTemplates.generateFullProjectFiles(baseProject).toMutableMap()

    // Enhance primary screen source code via free Firebase AI when user provided rich custom description
    if (baseProject.description.trim().length >= 12) {
      tryAiCustomMainScreen(baseProject, generatedFiles, context)?.let { enhancementNote ->
        collectedLogs.add("✓ ফ্রি AI কোড কাস্টমাইজেশন যুক্ত হয়েছে: $enhancementNote")
      }
    }

    step(
      DevelopmentStage.RESOURCE_FILES,
      "Kotlin/Java ও XML লেআউট ফাইল লেখা হয়েছে (${generatedFiles.keys.count { it.endsWith(".kt") || it.endsWith(".java") || it.endsWith(".xml") }}টি)",
    )
    delay(80)

    step(DevelopmentStage.ASSETS_RESOURCES, "Adaptive Vector Icon, strings.xml, colors.xml ও themes.xml প্রস্তুত")
    delay(80)

    step(DevelopmentStage.PROJECT_STRUCTURE, "Android স্ট্যান্ডার্ড ফোল্ডার স্ট্রাকচার সাজানো সম্পন্ন (${generatedFiles.size}টি ফাইল)")
    delay(80)

    step(
      DevelopmentStage.DEPENDENCIES,
      "ফ্রি ওপেন-সোর্স ডিপেন্ডেন্সি নির্ধারণ: ${baseProject.category.defaultDependencies.joinToString()}",
    )
    delay(80)

    step(
      DevelopmentStage.BUILD_CONFIG,
      "Gradle 9.1 / AGP 9.1.1 ও ${baseProject.minSdk.label} বিল্ড কনফিগ সম্পন্ন",
    )
    delay(80)

    step(
      DevelopmentStage.APPLICATION_BUILD,
      "প্রজেক্ট সোর্স কোড ও বিল্ড স্ক্রিপ্ট প্রস্তুত — Termux বিল্ডের জন্য তৈরি",
    )

    return baseProject.copy(
      updatedAtMs = System.currentTimeMillis(),
      analysisReport = analysisText,
      architecturePlan = archText,
      dependenciesSummary = baseProject.category.defaultDependencies,
      files = generatedFiles,
      buildStatus = BuildStatus.GENERATED,
      buildLogs = collectedLogs,
      lastDiagnosis = null,
    )
  }

  private suspend fun analyzeRequirementsWithFreeAiOrLocal(
    project: AppBuilderProject,
    specialistNotes: String? = null,
  ): Pair<String, String> {
    val fallbackAnalysis = buildString {
      appendLine("অ্যাপের নাম: ${project.name}")
      appendLine("ক্যাটাগরি: ${project.category.titleEn} (${project.category.titleBn})")
      appendLine("মূল ফিচার: ${project.description.ifBlank { project.category.defaultFeatureHint }}")
      appendLine("ভাষা ও টার্গেট: ${project.language.labelBn} • ${project.minSdk.label}")
      if (!specialistNotes.isNullOrBlank()) {
        appendLine("বিশেষজ্ঞ এজেন্ট নোট: ${specialistNotes.take(240)}")
      }
    }.trim()

    val fallbackArch = buildString {
      appendLine("প্যাকেজ: ${project.packageName}")
      appendLine("প্যাটার্ন: Single-Activity + Modular UI + Adaptive Material 3 Resources")
      appendLine("ইন্টারফেস: ${project.designTheme.labelBn} (${project.designTheme.primaryHex} / ${project.designTheme.accentHex})")
      appendLine("বিল্ড সিস্টেম: Free Open-Source Gradle + Termux ARM64 AAPT2")
    }.trim()

    return try {
      val prompt =
        """
        Android App Requirement Analysis তৈরি করো (ফ্রি ওপেন-সোর্স স্ট্যান্ডার্ড):
        Name: ${project.name}
        Category: ${project.category.titleEn}
        Language: ${project.language.labelBn}
        Description: ${project.description.ifBlank { project.category.defaultFeatureHint }}
        MinSDK: ${project.minSdk.label}
        ${if (!specialistNotes.isNullOrBlank()) "Specialist Context: ${specialistNotes.take(220)}" else ""}
        সংক্ষেপে বাংলায় requirementSummary, architecturePlan এবং keyFeatures দাও।
        """.trimIndent()
      val resp = withTimeout(18_000L) { freePlanModel.generateContent(prompt) }
      val json = JSONObject(resp.text.orEmpty())
      val req = json.optString("requirementSummary").takeIf { it.isNotBlank() } ?: fallbackAnalysis
      val arch = json.optString("architecturePlan").takeIf { it.isNotBlank() } ?: fallbackArch
      val arr = json.optJSONArray("keyFeatures")
      val featuresLine =
        if (arr != null && arr.length() > 0) {
          "\nপ্রস্তাবিত ফিচার:\n" +
            (0 until arr.length()).joinToString("\n") { "• " + arr.optString(it) }
        } else {
          ""
        }
      (req + featuresLine) to arch
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Offline/fallback local analysis used: ${e.message}")
      fallbackAnalysis to fallbackArch
    }
  }

  private suspend fun tryAiCustomMainScreen(
    project: AppBuilderProject,
    files: MutableMap<String, String>,
    context: Context? = null,
  ): String? {
    val effective = AppRichScreenTemplates.resolveEffectiveCategory(project.category, project.description)
    if (
      effective == AppCategory.CALCULATOR ||
        effective == AppCategory.MINI_GAME ||
        effective == AppCategory.AI_ASSISTANT ||
        effective == AppCategory.CHATTING ||
        effective == AppCategory.VOICE_ASSISTANT
    ) {
      return null
    }
    val pkgPath = project.packageName.replace('.', '/')
    val mainFilePath =
      if (project.language == ProgrammingLanguage.JAVA) "app/src/main/java/$pkgPath/MainActivity.java"
      else "app/src/main/java/$pkgPath/MainActivity.kt"
    val currentSource = files[mainFilePath] ?: return null
    val layoutXml = files["app/src/main/res/layout/activity_main.xml"]
    val extractedIds =
      if (layoutXml != null) {
        Regex("@\\+id/([A-Za-z0-9_]+)").findAll(layoutXml).map { it.groupValues[1] }.distinct().joinToString(", ")
      } else ""

    return try {
      val prompt =
        """
        You are an expert Android engineer. Enhance this ${project.language.labelBn} MainActivity strictly so it compiles cleanly with ZERO missing imports or undefined view IDs.
        Package: ${project.packageName}
        App Name: ${project.name}
        User Description: ${project.description}
        ${if (extractedIds.isNotBlank()) "Existing activity_main.xml IDs MUST stay identical ($extractedIds)." else ""}
        Current working file:
        ```
        $currentSource
        ```
        Return ONLY valid complete file code (no markdown explanation) preserving the exact package statement `package ${project.packageName}` and class `MainActivity`.
        """.trimIndent()
      val resp = withTimeout(22_000L) { activeCodeModel(context).generateContent(prompt) }
      val cleaned = extractCleanCodeBlock(resp.text.orEmpty())
      if (isValidMainActivityCandidate(cleaned, project.packageName, project.language, layoutXml != null)) {
        files[mainFilePath] = cleaned
        "MainActivity কাস্টমাইজড"
      } else {
        null
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    }
  }

  private fun extractCleanCodeBlock(raw: String): String {
    val fenced = Regex("```(?:kotlin|java)?\\s*([\\s\\S]*?)```").find(raw)
    return (fenced?.groupValues?.getOrNull(1) ?: raw).trim()
  }

  internal fun isValidMainActivityCandidate(
    code: String,
    pkg: String,
    lang: ProgrammingLanguage,
    usesXmlLayout: Boolean,
  ): Boolean {
    if (code.length < 180) return false
    if (!code.contains("package $pkg")) return false
    if (!code.contains("class MainActivity")) return false
    if (!code.contains("onCreate")) return false
    if (usesXmlLayout && !code.contains("R.layout.activity_main")) return false
    if (lang == ProgrammingLanguage.JAVA && !code.endsWith("}")) return false
    val openBraces = code.count { it == '{' }
    val closeBraces = code.count { it == '}' }
    return openBraces > 2 && openBraces == closeBraces
  }
}

object AutoErrorFixer {
  fun extractRealErrorSnippet(errorLog: String, maxChars: Int = 900): String {
    val lines = errorLog.lines()
    val focusIdx =
      lines.indexOfFirst { line ->
        line.contains("* What went wrong:", ignoreCase = true) ||
          line.contains("FAILURE: Build failed", ignoreCase = true) ||
          line.contains("Execution failed for task", ignoreCase = true) ||
          line.contains("error:", ignoreCase = true)
      }
    if (focusIdx >= 0) {
      val from = (focusIdx - 2).coerceAtLeast(0)
      val to = (focusIdx + 18).coerceAtMost(lines.size)
      val joined = lines.subList(from, to).joinToString("\n").trim()
      if (joined.isNotBlank()) return joined.take(maxChars)
    }
    return errorLog.trim().takeLast(maxChars)
  }

  fun computeErrorSignature(errorLog: String): String =
    errorLog
      .lineSequence()
      .firstOrNull { line ->
        line.contains("What went wrong:", ignoreCase = true) ||
          line.contains("Execution failed for task", ignoreCase = true) ||
          line.contains("error:", ignoreCase = true) ||
          line.contains("exception", ignoreCase = true) ||
          line.contains("unresolved reference", ignoreCase = true) ||
          line.contains("BUILD FAILED", ignoreCase = true) ||
          line.contains("failed with exit code", ignoreCase = true)
      }
      ?.trim()
      ?.take(120)
      ?: errorLog.trim().take(120)

  /**
   * Analyzes Gradle / AAPT2 / Kotlin / Java / XML error logs and returns a diagnosis + optional
   * automatic file repair map. If [previousSignature] matches the current error signature (or
   * repeated auto-fix attempts exceed safe limit), sets [BuildErrorDiagnosis.isRepeatedSameError] = true
   * and [BuildErrorDiagnosis.autoFixApplied] = false to prevent infinite retry loops.
   */
  fun diagnoseAndRepair(
    project: AppBuilderProject,
    errorLog: String,
    previousSignature: String?,
    attemptCount: Int,
  ): Pair<BuildErrorDiagnosis, Map<String, String>> {
    val lower = errorLog.lowercase()
    val signature = computeErrorSignature(errorLog)
    val repeatedSignature = previousSignature != null && previousSignature == signature && attemptCount > 1
    val updatedFiles = project.files.toMutableMap()
    val realSnippet = extractRealErrorSnippet(errorLog)

    // Rule 0: Gradle OOM / Daemon / Kotlin compiler daemon crash in Termux -> force low-memory in-process build
    if (lower.contains("outofmemory") || lower.contains("daemon disappeared") || lower.contains("metaspace") || lower.contains("heap space")) {
      val gp = updatedFiles["gradle.properties"].orEmpty()
      val patched = buildString {
        appendLine("org.gradle.jvmargs=-Xmx768m -Dfile.encoding=UTF-8")
        appendLine("org.gradle.daemon=false")
        appendLine("kotlin.compiler.execution.strategy=in-process")
        appendLine("android.useAndroidX=true")
        appendLine("android.nonTransitiveRClass=true")
        if (gp.contains("android.aapt2FromMavenOverride=")) {
          val line = gp.lineSequence().firstOrNull { it.startsWith("android.aapt2FromMavenOverride=") }
          if (line != null) appendLine(line)
        }
      }.trimEnd()
      if (!repeatedSignature && attemptCount < 3) {
        updatedFiles["gradle.properties"] = patched
        return BuildErrorDiagnosis(
          rawLogSnippet = realSnippet,
          rootCauseBn = "Termux র‍্যাম সীমাবদ্ধতার কারণে Gradle/Kotlin Daemon ক্র্যাশ করেছে।",
          suggestedFixBn = "gradle.properties-এ কম মেমোরি (-Xmx768m) ও in-process কম্পাইলার সেট করা হয়েছে।",
          affectedFile = "gradle.properties",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        ) to updatedFiles
      }
    }

    // Rule 0b: Termux Exit Code 130 / SIGINT / Phantom Process Killer
    if (lower.contains("exit code 130") || lower.contains("sigint") || lower.contains("phantom process") || (lower.contains("killed") && lower.contains("gradle"))) {
      val gp = updatedFiles["gradle.properties"].orEmpty()
      val patched = buildString {
        appendLine("org.gradle.jvmargs=-Xmx640m -Dfile.encoding=UTF-8")
        appendLine("org.gradle.daemon=false")
        appendLine("org.gradle.parallel=false")
        appendLine("org.gradle.workers.max=2")
        appendLine("kotlin.compiler.execution.strategy=in-process")
        appendLine("android.useAndroidX=true")
        appendLine("android.nonTransitiveRClass=true")
        if (gp.contains("android.aapt2FromMavenOverride=")) {
          val line = gp.lineSequence().firstOrNull { it.startsWith("android.aapt2FromMavenOverride=") }
          if (line != null) appendLine(line)
        }
      }.trimEnd()
      if (!repeatedSignature && attemptCount < 3) {
        updatedFiles["gradle.properties"] = patched
        return BuildErrorDiagnosis(
          rawLogSnippet = realSnippet,
          rootCauseBn = "Android সিস্টেম (Phantom Process Killer / Battery Saver) বা ব্যবহারকারী Termux Gradle প্রক্রিয়াটি Exit 130-এ বন্ধ করেছে।",
          suggestedFixBn = "gradle.properties-এ আল্ট্রা-লো মেমোরি (-Xmx640m) ও ২টি ওয়ার্কার সীমা প্রয়োগ করা হয়েছে; অনুগ্রহ করে Termux-এর Battery Optimization 'Unrestricted' রাখুন।",
          affectedFile = "gradle.properties",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        ) to updatedFiles
      }
    }

    // Rule 1: Genuine Termux ARM64 AAPT2 binary incompatibility (NOT triggered by "Using Termux AAPT2" + "Daemon will be stopped")
    val isRealAapt2Failure =
      lower.contains("exec format error") ||
        (lower.contains("aapt2") &&
          (lower.contains("cannot run program") ||
            lower.contains("aapt2daemon") ||
            lower.contains("failed to execute aapt2") ||
            lower.contains("error while loading shared libraries") ||
            lower.contains("aapt2 process unexpectedly exit")))
    if (isRealAapt2Failure) {
      val gp = updatedFiles["gradle.properties"].orEmpty()
      val aapt2OverrideLine = "android.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2"
      val alreadyPatched = gp.contains(aapt2OverrideLine)
      val repeatedAapt2 = repeatedSignature || attemptCount >= 3 || (alreadyPatched && attemptCount > 1)
      if (!repeatedAapt2) {
        val filteredLines = gp.lines().filterNot { it.trim().startsWith("android.aapt2FromMavenOverride=") }
        val patched = (filteredLines + aapt2OverrideLine).joinToString("\n").trim() + "\n"
        updatedFiles["gradle.properties"] = patched
      }
      return BuildErrorDiagnosis(
        rawLogSnippet = realSnippet,
        rootCauseBn = "Termux ARM64 ফোনে AAPT2 বাইনারি বা শেয়ার্ড লাইব্রেরি চালানো যায়নি।",
        suggestedFixBn =
          if (repeatedAapt2) "অটো-ফিক্স ইতিমধ্যেই gradle.properties-এ প্রয়োগ করা আছে, কিন্তু ত্রুটিটি রয়ে গেছে — অনুগ্রহ করে Error Details দেখে Termux-এ 'pkg install aapt2' যাচাই করুন।"
          else "gradle.properties-এ Termux নেটিভ aapt2 পাথ ও LD_LIBRARY_PATH override আপডেট করা হয়েছে।",
        affectedFile = "gradle.properties",
        autoFixApplied = !repeatedAapt2,
        attemptCount = attemptCount,
        isRepeatedSameError = repeatedAapt2,
      ) to updatedFiles
    }
    val repeated = repeatedSignature || attemptCount >= 3

    // Rule 2: Missing dependency / unresolved material or appcompat
    if (lower.contains("unresolved reference") || lower.contains("package androidx.appcompat") || lower.contains("does not exist")) {
      val buildFile = updatedFiles["app/build.gradle.kts"].orEmpty()
      var patched = buildFile
      if (!patched.contains("appcompat")) {
        patched = patched.replace(
          "dependencies {",
          "dependencies {\n  implementation(\"androidx.appcompat:appcompat:1.7.0\")\n  implementation(\"com.google.android.material:material:1.12.0\")",
        )
      }
      if (!patched.contains("core-ktx") && project.language != ProgrammingLanguage.JAVA) {
        patched = patched.replace("dependencies {", "dependencies {\n  implementation(\"androidx.core:core-ktx:1.15.0\")")
      }
      if (patched != buildFile && !repeated) {
        updatedFiles["app/build.gradle.kts"] = patched
        return BuildErrorDiagnosis(
          rawLogSnippet = realSnippet,
          rootCauseBn = "অপ্রস্তুত বা মিসিং AndroidX/Material ডিপেন্ডেন্সি বা ইম্পোর্ট শনাক্ত হয়েছে।",
          suggestedFixBn = "app/build.gradle.kts-এ প্রয়োজনীয় AndroidX ও Material ডিপেন্ডেন্সি যোগ করা হয়েছে।",
          affectedFile = "app/build.gradle.kts",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        ) to updatedFiles
      }
    }

    // Rule 2b: Unresolved Jetpack Compose or Permission missing
    if (lower.contains("compose") && (lower.contains("unresolved") || lower.contains("does not exist"))) {
      val buildFile = updatedFiles["app/build.gradle.kts"].orEmpty()
      if (buildFile.isNotBlank() && !buildFile.contains("compose.material3") && !repeated) {
        val patched = buildFile.replace(
          "dependencies {",
          "dependencies {\n  implementation(platform(\"androidx.compose:compose-bom:2024.12.01\"))\n  implementation(\"androidx.compose.material3:material3\")",
        )
        updatedFiles["app/build.gradle.kts"] = patched
        return BuildErrorDiagnosis(
          rawLogSnippet = realSnippet,
          rootCauseBn = "Jetpack Compose BOM বা Material 3 ডিপেন্ডেন্সি মিসিং আছে।",
          suggestedFixBn = "app/build.gradle.kts-এ Compose BOM ও Material 3 যোগ করা হয়েছে।",
          affectedFile = "app/build.gradle.kts",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        ) to updatedFiles
      }
    }

    // Rule 3: XML parsing error -> regenerate valid clean XML resources
    if (lower.contains("xml") && (lower.contains("parse") || lower.contains("not well-formed") || lower.contains("strings.xml") || lower.contains("activity_main.xml"))) {
      val cleanTemplate = AppProjectTemplates.generateFullProjectFiles(project)
      if (!repeated) {
        cleanTemplate.filterKeys { it.endsWith(".xml") }.forEach { (k, v) -> updatedFiles[k] = v }
        return BuildErrorDiagnosis(
          rawLogSnippet = realSnippet,
          rootCauseBn = "XML রিসোর্স ফাইলে সিনট্যাক্স বা ক্যারেক্টার ত্রুটি পাওয়া গেছে।",
          suggestedFixBn = "সব XML রিসোর্স ও ম্যানিফেস্ট ফাইল স্বয়ংক্রিয়ভাবে পরিষ্কার XML-এ মেরামত করা হয়েছে।",
          affectedFile = "app/src/main/res/",
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        ) to updatedFiles
      }
    }

    // Rule 4: Kotlin/Java MainActivity syntax error -> restore verified clean MainActivity
    if (lower.contains("mainactivity.kt") || lower.contains("mainactivity.java") || lower.contains("syntax error") || lower.contains("expecting")) {
      val cleanTemplate = AppProjectTemplates.generateFullProjectFiles(project)
      val pkgPath = project.packageName.replace('.', '/')
      val target =
        if (project.language == ProgrammingLanguage.JAVA) "app/src/main/java/$pkgPath/MainActivity.java"
        else "app/src/main/java/$pkgPath/MainActivity.kt"
      val fallbackMain = cleanTemplate[target]
      if (fallbackMain != null && updatedFiles[target] != fallbackMain && !repeated) {
        updatedFiles[target] = fallbackMain
        return BuildErrorDiagnosis(
          rawLogSnippet = realSnippet,
          rootCauseBn = "$target ফাইলে কম্পাইলেশন বা সিনট্যাক্স ত্রুটি পাওয়া গেছে।",
          suggestedFixBn = "সোর্স কোডটি ভেরিফাইড কম্পাইলেবল কোডে অটো-ফিক্স করা হয়েছে।",
          affectedFile = target,
          autoFixApplied = true,
          attemptCount = attemptCount,
          isRepeatedSameError = false,
        ) to updatedFiles
      }
    }

    // Rule 5: Missing Termux packages / SDK / permission / generic repeated error -> report clearly
    val cause =
      when {
        lower.contains("sdk location not found") || lower.contains("android_home") ->
          "Android SDK পাথ (`local.properties` বা `ANDROID_HOME`) পাওয়া যায়নি — Termux সেটআপ পুনরায় চালান।"
        lower.contains("termux") && lower.contains("permission") ->
          "Termux-এ 'allow-external-apps=true' অথবা RUN_COMMAND পারমিশন চালু নেই।"
        lower.contains("gradle: command not found") || lower.contains("command not found") ->
          "Termux-এ Gradle বা OpenJDK ইনস্টল করা নেই — প্রথমে সেটআপ কমান্ড চালান।"
        lower.contains("network") || lower.contains("unknownhost") || lower.contains("resolve") ->
          "ডিপেন্ডেন্সি ডাউনলোডের সময় ইন্টারনেট সংযোগ বিচ্ছিন্ন হয়েছে।"
        else -> "বিল্ড লগে প্রকৃত ত্রুটি (* What went wrong) শনাক্ত হয়েছে — নিচের লগ দেখে যাচাই করুন।"
      }

    return BuildErrorDiagnosis(
      rawLogSnippet = realSnippet,
      rootCauseBn = cause,
      suggestedFixBn =
        if (repeated) "একই ত্রুটি বারবার হচ্ছে — নিচের AI অটো-ফিক্স চাপুন অথবা Error Details দেখে Termux সেটআপ ঠিক করুন।"
        else "Termux সেটআপ নির্দেশনা অনুসরণ করে অথবা AI অটো-ফিক্স চালিয়ে আবার বিল্ড দিন।",
      affectedFile = null,
      autoFixApplied = false,
      attemptCount = attemptCount,
      isRepeatedSameError = repeated,
    ) to updatedFiles
  }

  /**
   * Deep AI-assisted build repair using Gemini Code model when rule-based repair isn't enough.
   * Parses JSON `{ "rootCauseBn": "...", "summaryBn": "...", "fixedFiles": { "rel/path": "content" } }`.
   */
  suspend fun autoRepairWithAi(
    context: Context,
    project: AppBuilderProject,
    errorLog: String,
    attemptCount: Int = 1,
  ): Result<Pair<BuildErrorDiagnosis, Map<String, String>>> = runCatching {
    if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
      error("Firebase AI প্রস্তুত নয় — অনুগ্রহ করে অ্যাপে ইন্টারনেট ও Firebase যাচাই করুন।")
    }
    val realSnippet = extractRealErrorSnippet(errorLog, maxChars = 1800)
    val buildGradle = project.files["app/build.gradle.kts"].orEmpty().take(3500)
    val gradleProps = project.files["gradle.properties"].orEmpty().take(1200)
    val manifest = project.files["app/src/main/AndroidManifest.xml"].orEmpty().take(2500)
    val pkgPath = project.packageName.replace('.', '/')
    val mainPath =
      if (project.language == ProgrammingLanguage.JAVA) "app/src/main/java/$pkgPath/MainActivity.java"
      else "app/src/main/java/$pkgPath/MainActivity.kt"
    val mainCode = project.files[mainPath].orEmpty().take(6500)

    val prompt = """
      You are LxR Senior Android/Termux Gradle Auto-Fix Engineer.
      Fix the following Android/Termux build failure surgically.
      Project: ${project.name} (${project.packageName}), language=${project.language.name}
      Build Error Snippet:
      $realSnippet

      Current app/build.gradle.kts:
      $buildGradle

      Current gradle.properties:
      $gradleProps

      Current AndroidManifest.xml:
      $manifest

      Current $mainPath:
      $mainCode

      Return ONLY valid JSON (no markdown fences) with schema:
      {
        "rootCauseBn": "১ বাক্যে বাংলায় আসল কারণ",
        "summaryBn": "১-২ বাক্যে বাংলায় কী ঠিক করা হলো",
        "fixedFiles": {
          "relative/file/path": "complete updated file content"
        }
      }
      Only include files that genuinely need changes. Keep `package ${project.packageName}` and `MainActivity` intact if modifying MainActivity.
    """.trimIndent()

    val models = listOf(AppProjectGenerator.resolveConfiguredCodeModelName(context), "gemini-2.5-flash").distinct()
    var rawResp = ""
    for (m in models) {
      val candidate = runCatching {
        withTimeout(22_000L) { Firebase.ai.generativeModel(modelName = m).generateContent(prompt).text.orEmpty() }
      }.getOrNull().orEmpty()
      if (candidate.isNotBlank()) {
        rawResp = candidate
        break
      }
    }
    val cleanJson = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(rawResp)?.groupValues?.getOrNull(1)?.trim() ?: rawResp.trim()
    val startIdx = cleanJson.indexOf('{')
    val endIdx = cleanJson.lastIndexOf('}')
    if (startIdx < 0 || endIdx <= startIdx) error("AI থেকে বৈধ JSON ফিক্স পাওয়া যায়নি।")
    val obj = JSONObject(cleanJson.substring(startIdx, endIdx + 1))
    val fixedObj = obj.optJSONObject("fixedFiles") ?: JSONObject()
    val updatedFiles = project.files.toMutableMap()
    val appliedPaths = mutableListOf<String>()
    val keys = fixedObj.keys()
    while (keys.hasNext()) {
      val path = keys.next().trim().trimStart('/').replace("..", "")
      val content = fixedObj.optString(path)
      if (path.isNotBlank() && content.isNotBlank()) {
        updatedFiles[path] = content
        appliedPaths += path
      }
    }
    if (appliedPaths.isEmpty()) error("AI কোনো ফাইল পরিবর্তনের প্রয়োজন দেখেনি।")

    val diag = BuildErrorDiagnosis(
      rawLogSnippet = realSnippet.take(900),
      rootCauseBn = obj.optString("rootCauseBn").ifBlank { "Gemini AI দ্বারা বিল্ড ত্রুটি বিশ্লেষণ সম্পন্ন।" },
      suggestedFixBn = obj.optString("summaryBn").ifBlank { "AI দ্বারা ফাইল অটো-ফিক্স প্রয়োগ হয়েছে (${appliedPaths.joinToString(", ")})।" },
      affectedFile = appliedPaths.joinToString(", "),
      autoFixApplied = true,
      attemptCount = attemptCount,
      isRepeatedSameError = false,
    )
    diag to updatedFiles
  }
}

data class AppSecurityFinding(
  val severity: String, // "HIGH", "MEDIUM", "LOW"
  val filePath: String,
  val messageBn: String,
)

data class AppSecurityAuditReport(
  val score: Int, // 0..100
  val scannedFilesCount: Int,
  val findings: List<AppSecurityFinding>,
  val playStoreBundleReady: Boolean,
  val summaryBn: String,
)

/**
 * Static Security & Code Quality Analyzer for Apps Create projects.
 */
object LxrAppCodeSecurityAnalyzer {

  private val secretRegex = Regex("""(github_pat_[A-Za-z0-9_]+|ghp_[A-Za-z0-9]+|AIza[0-9A-Za-z\-_]{20,}|sk-[A-Za-z0-9]{16,})""")

  fun auditProject(project: AppBuilderProject): AppSecurityAuditReport {
    val findings = mutableListOf<AppSecurityFinding>()
    var deduction = 0

    val buildGradle = project.files["app/build.gradle.kts"].orEmpty()
    val manifest = project.files["app/src/main/AndroidManifest.xml"].orEmpty()
    val playBundleReady = buildGradle.contains("applicationId") && buildGradle.contains("namespace") && manifest.contains("<application")

    if (!playBundleReady) {
      findings += AppSecurityFinding("HIGH", "app/build.gradle.kts", "Play Store AAB/APK-এর জন্য namespace/applicationId বা AndroidManifest সম্পূর্ণ নয়।")
      deduction += 25
    }

    project.files.forEach { (path, content) ->
      if (secretRegex.containsMatchIn(content)) {
        findings += AppSecurityFinding("HIGH", path, "হার্ডকোডেড API Key/Token পাওয়া গেছে — BuildConfig বা Secrets ব্যবহার করুন।")
        deduction += 30
      }
      if (content.contains("MODE_WORLD_READABLE") || content.contains("MODE_WORLD_WRITEABLE")) {
        findings += AppSecurityFinding("HIGH", path, "অসুরক্ষিত MODE_WORLD_READABLE/WRITEABLE ফাইল মোড শনাক্ত হয়েছে।")
        deduction += 20
      }
      if (content.contains("usesCleartextTraffic=\"true\"")) {
        findings += AppSecurityFinding("MEDIUM", path, "Cleartext HTTP ট্র্যাফিক অনুমোদিত আছে — HTTPS ব্যবহার করুন।")
        deduction += 10
      }
      if (path.endsWith(".kt") || path.endsWith(".java")) {
        val opens = content.count { it == '{' }
        val closes = content.count { it == '}' }
        if (opens != closes) {
          findings += AppSecurityFinding("HIGH", path, "সিনট্যাক্স ত্রুটি: '{' ($opens) এবং '}' ($closes) সংখ্যা মিলছে না।")
          deduction += 20
        }
      }
    }

    val score = (100 - deduction).coerceIn(0, 100)
    val summary = if (findings.isEmpty()) {
      "নিরাপত্তা ও কোড কোয়ালিটি স্কোর: $score/100 ✓ (${project.files.size} ফাইল যাচাইকৃত, কোনো ঝুঁকি নেই • Play Store AAB প্রস্তুত: $playBundleReady)"
    } else {
      "নিরাপত্তা স্কোর: $score/100 — ${findings.size}টি সতর্কতা পাওয়া গেছে (${findings.count { it.severity == "HIGH" }} High)।"
    }

    return AppSecurityAuditReport(
      score = score,
      scannedFilesCount = project.files.size,
      findings = findings,
      playStoreBundleReady = playBundleReady,
      summaryBn = summary,
    )
  }
}
