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

    val preliminaryProject =
      baseProject.copy(
        updatedAtMs = System.currentTimeMillis(),
        analysisReport = analysisText,
        architecturePlan = archText,
        dependenciesSummary = baseProject.category.defaultDependencies,
        files = generatedFiles,
        buildStatus = BuildStatus.GENERATED,
        buildLogs = collectedLogs,
        lastDiagnosis = null,
      )
    val gateReport = LxrAppEngineeringQualityGate.evaluateProject(preliminaryProject)
    val verifiedSummary =
      gateReport.stages.entries.joinToString(", ") { "${it.key.name}=${it.value.label}" }
    collectedLogs.add("[Quality Gate v2.70.6] Issues=${gateReport.issues.size} | ReleaseApproved=${gateReport.releaseApproved} | $verifiedSummary")

    return preliminaryProject.copy(
      buildLogs = collectedLogs,
      verificationStages = gateReport.stages,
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
          line.contains("Script compilation errors:", ignoreCase = true) ||
          line.contains("FATAL EXCEPTION", ignoreCase = true) ||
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
          line.contains("cannot infer type", ignoreCase = true) ||
          line.contains("BUILD FAILED", ignoreCase = true) ||
          line.contains("failed with exit code", ignoreCase = true)
      }
      ?.trim()
      ?.take(120)
      ?: errorLog.trim().take(120)

  fun diagnoseAndRepair(
    project: AppBuilderProject,
    errorLog: String,
    previousSignature: String?,
    attemptCount: Int,
    attemptHistory: List<FailedRepairAttempt> = emptyList(),
    sharedDir: java.io.File? = null,
    context: Context? = null,
  ): Pair<BuildErrorDiagnosis, Map<String, String>> {
    val effectiveHistory =
      if (attemptHistory.isNotEmpty()) {
        attemptHistory
      } else if (previousSignature != null && attemptCount > 1) {
        val site = LxrRootCauseRepairEngine.parseErrorSite(errorLog, project)
        val cat = LxrRootCauseRepairEngine.classifyErrorCategory(errorLog, site)
        val fp = LxrRootCauseRepairEngine.computeNormalizedFingerprint(errorLog, cat, site)
        listOf(
          FailedRepairAttempt(
            fingerprint = fp,
            category = cat,
            rootCause = "Previous failed attempt ($previousSignature)",
            failedCommand = "./gradlew ${project.buildMode.gradleTask}",
            affectedFile = site.relativeFilePath,
            lineNumber = site.lineNumber,
            attemptNumber = attemptCount - 1,
            attemptedSolution = "Previous repair did not resolve error",
            previousResult = "FAILED",
          )
        )
      } else {
        emptyList()
      }

    val result =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        project = project,
        errorLog = errorLog,
        failedCommand = "./gradlew ${project.buildMode.gradleTask}",
        attemptHistory = effectiveHistory,
        sharedDir = sharedDir,
        context = context,
      )
    return result.diagnosis.copy(attemptCount = attemptCount) to result.updatedFiles
  }

  private val aiRepairSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "errorCategory" to Schema.string(description = "Error category e.g. GRADLE_KOTLIN_DSL, KOTLIN_SOURCE, DEPENDENCY_RESOLUTION, ANDROID_MANIFEST, ANDROID_RESOURCE_XML, RUNTIME_CRASH"),
        "rootCauseBn" to Schema.string(description = "1 clear Bengali sentence identifying the exact technical root cause from logs and inspected source."),
        "summaryBn" to Schema.string(description = "1-2 Bengali sentences summarizing the exact targeted patch applied."),
        "affectedFile" to Schema.string(description = "Primary relative file path that failed."),
        "filesToFix" to Schema.array(
          items = Schema.obj(
            properties = mapOf(
              "path" to Schema.string(description = "Relative workspace file path"),
              "content" to Schema.string(description = "Complete repaired file content"),
            )
          ),
          description = "Repaired files with complete updated content.",
        ),
      )
    )
  }

  suspend fun autoRepairWithAi(
    context: Context,
    project: AppBuilderProject,
    errorLog: String,
    attemptCount: Int = 1,
    attemptHistory: List<FailedRepairAttempt> = emptyList(),
    sharedDir: java.io.File? = null,
  ): Result<Pair<BuildErrorDiagnosis, Map<String, String>>> = runCatching {
    // Step 1: ALWAYS run deterministic Root-Cause-First engine first (handles Gradle Kotlin DSL, XML, Manifest, imports, anti-loop)
    val rootRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        project = project,
        errorLog = errorLog,
        failedCommand = "./gradlew ${project.buildMode.gradleTask}",
        attemptHistory = attemptHistory,
        sharedDir = sharedDir,
        context = context,
      )
    if (rootRes.blockedByAntiLoop) {
      return@runCatching rootRes.diagnosis to project.files
    }
    if (rootRes.diagnosis.autoFixApplied && rootRes.updatedFiles != project.files) {
      return@runCatching rootRes.diagnosis to rootRes.updatedFiles
    }

    if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
      error("Firebase AI প্রস্তুত নয় — অনুগ্রহ করে অ্যাপে Firebase ও নেটওয়ার্ক যাচাই করুন।")
    }

    val site = LxrRootCauseRepairEngine.parseErrorSite(errorLog, project)
    val inspection = LxrRootCauseRepairEngine.inspectAffectedSource(project, site, sharedDir)
    val realSnippet = extractRealErrorSnippet(errorLog, maxChars = 1800)
    val inspectedPath = inspection.resolvedFilePath
    val inspectedSource = inspectedPath?.let { project.files[it] }.orEmpty().take(6500)
    val buildGradle = project.files["app/build.gradle.kts"].orEmpty().take(3500)
    val settingsGradle = project.files["settings.gradle.kts"].orEmpty().take(1200)
    val gradleProps = project.files["gradle.properties"].orEmpty().take(1200)
    val manifest = project.files["app/src/main/AndroidManifest.xml"].orEmpty().take(2500)
    val pkgPath = project.packageName.replace('.', '/')
    val mainPath =
      if (project.language == ProgrammingLanguage.JAVA) "app/src/main/java/$pkgPath/MainActivity.java"
      else "app/src/main/java/$pkgPath/MainActivity.kt"
    val mainCode = project.files[mainPath].orEmpty().take(6500)

    val historySummary =
      if (attemptHistory.isEmpty()) "None"
      else attemptHistory.joinToString("\n") { a ->
        "- Attempt #${a.attemptNumber} [${a.category.labelEn}] file=${a.affectedFile ?: "?"}:${a.lineNumber ?: "?"} | patchHash=${a.patchHash} | tried=${a.attemptedSolution} | result=${a.previousResult}"
      }

    val prompt = """
      You are LxR PRO Senior Software & Android Root-Cause Repair Engineer.
      ROOT-CAUSE-FIRST POLICY: Read error -> inspect actual source -> propose targeted minimal patch.
      NEVER blame "Internet Disconnected" unless real network/DNS/Maven error exists.
      NEVER repeat any previously failed solution below.

      Project: ${project.name} (${project.packageName}), language=${project.language.name}
      Parsed Error Site: file=${inspectedPath ?: "unknown"}, line=${site.lineNumber ?: "?"}
      Source Context Around Error:
      ${inspection.surroundingWindow.ifBlank { "(N/A)" }}

      Previous Failed Attempts (DO NOT REPEAT):
      $historySummary

      Full Build / Runtime Error Snippet:
      $realSnippet

      settings.gradle.kts:
      $settingsGradle

      app/build.gradle.kts:
      $buildGradle

      gradle.properties:
      $gradleProps

      AndroidManifest.xml:
      $manifest

      ${if (inspectedPath != null && inspectedPath != "app/build.gradle.kts" && inspectedPath != mainPath) "Affected file ($inspectedPath):\n$inspectedSource\n" else ""}
      $mainPath:
      $mainCode

      Return valid JSON adhering strictly to the schema (`filesToFix` array of `{ "path", "content" }`).
      Include ONLY files that genuinely change and compile cleanly.
    """.trimIndent()

    val models = listOf(AppProjectGenerator.resolveConfiguredCodeModelName(context), "gemini-2.5-flash").distinct()
    var rawResp = ""
    for (m in models) {
      val candidate = runCatching {
        withTimeout(24_000L) {
          Firebase.ai.generativeModel(
            modelName = m,
            generationConfig = generationConfig {
              responseMimeType = "application/json"
              responseSchema = aiRepairSchema
            },
          ).generateContent(prompt).text.orEmpty()
        }
      }.getOrNull().orEmpty().ifBlank {
        // Fallback without responseSchema if custom model rejects schema constraint
        runCatching {
          withTimeout(24_000L) {
            Firebase.ai.generativeModel(modelName = m).generateContent(prompt).text.orEmpty()
          }
        }.getOrNull().orEmpty()
      }
      if (candidate.isNotBlank()) {
        rawResp = candidate
        break
      }
    }

    val cleanJson = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(rawResp)?.groupValues?.getOrNull(1)?.trim() ?: rawResp.trim()
    val startIdx = cleanJson.indexOf('{')
    val endIdx = cleanJson.lastIndexOf('}')
    if (startIdx < 0 || endIdx <= startIdx) {
      error("Gemini AI থেকে বৈধ JSON ফিক্স পাওয়া যায়নি — অনুগ্রহ করে Error Details দেখে ম্যানুয়ালি এডিট বা নেটওয়ার্ক যাচাই করুন।")
    }
    val obj = JSONObject(cleanJson.substring(startIdx, endIdx + 1))

    val updatedFiles = project.files.toMutableMap()
    val appliedPaths = mutableListOf<String>()
    val diffChunks = mutableListOf<String>()

    // Support both array `filesToFix` (schema) and legacy map `fixedFiles`
    val arr = obj.optJSONArray("filesToFix")
    if (arr != null) {
      for (i in 0 until arr.length()) {
        val entry = arr.optJSONObject(i) ?: continue
        val path = entry.optString("path").trim().trimStart('/').replace("..", "")
        val content = entry.optString("content")
        if (path.isNotBlank() && content.isNotBlank() && content != project.files[path]) {
          val valRes = LxrRootCauseRepairEngine.validatePatchedContent(path, content)
          if (!valRes.valid) error("AI প্যাচ যাচাই ব্যর্থ: ${valRes.reasonBn}")
          val approval = LxrRootCauseRepairEngine.requiresSensitiveApproval(path, project.files[path], content, null)
          if (approval != null) error(approval)
          diffChunks += LxrRootCauseRepairEngine.buildUnifiedDiff(path, project.files[path].orEmpty(), content)
          updatedFiles[path] = content
          appliedPaths += path
        }
      }
    }

    val fixedObj = obj.optJSONObject("fixedFiles")
    if (fixedObj != null) {
      val keys = fixedObj.keys()
      while (keys.hasNext()) {
        val path = keys.next().trim().trimStart('/').replace("..", "")
        val content = fixedObj.optString(path)
        if (path.isNotBlank() && content.isNotBlank() && content != project.files[path]) {
          val valRes = LxrRootCauseRepairEngine.validatePatchedContent(path, content)
          if (!valRes.valid) error("AI প্যাচ যাচাই ব্যর্থ: ${valRes.reasonBn}")
          val approval = LxrRootCauseRepairEngine.requiresSensitiveApproval(path, project.files[path], content, null)
          if (approval != null) error(approval)
          diffChunks += LxrRootCauseRepairEngine.buildUnifiedDiff(path, project.files[path].orEmpty(), content)
          updatedFiles[path] = content
          appliedPaths += path
        }
      }
    }

    if (appliedPaths.isEmpty()) {
      error("AI কোনো কার্যকর সোর্স ফাইল পরিবর্তন তৈরি করেনি — লুপ প্রতিরোধে একই কোড আবার বিল্ড করা হয়নি।")
    }

    val patchHash = LxrRootCauseRepairEngine.sha256(diffChunks.joinToString("\n"))
    if (attemptHistory.any { it.patchHash == patchHash }) {
      error("এই একই প্যাচ আগেও ব্যর্থ হয়েছে (patchHash=$patchHash) — লুপ প্রতিরোধে প্রত্যাখ্যান করা হয়েছে।")
    }

    val diag = BuildErrorDiagnosis(
      rawLogSnippet = realSnippet.take(900),
      rootCauseBn = obj.optString("rootCauseBn").ifBlank { rootRes.diagnosis.rootCauseBn },
      suggestedFixBn = obj.optString("summaryBn").ifBlank { "AI দ্বারা টার্গেটেড প্যাচ প্রয়োগ ও ভ্যালিডেট হয়েছে (${appliedPaths.joinToString(", ")})।" },
      affectedFile = appliedPaths.joinToString(", "),
      autoFixApplied = true,
      attemptCount = attemptCount,
      isRepeatedSameError = false,
      repairStatus = RepairLifecycleStatus.VALIDATING,
      errorCategory = rootRes.diagnosis.errorCategory,
      errorFingerprint = rootRes.diagnosis.errorFingerprint,
      lineNumber = site.lineNumber,
      patchDiffPreview = diffChunks.joinToString("\n\n").take(1200),
      patchHash = patchHash,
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
