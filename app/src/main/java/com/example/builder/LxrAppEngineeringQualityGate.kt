package com.example.builder

import com.example.skills.LxrSecurityApprovalGuard

/**
 * L.X.R PRO v2.70.6 — Real App Engineering Quality Gate & 9-Stage Verification Evaluator.
 *
 * Strictly enforces:
 * 1) Earlier stages (SOURCE_GENERATED) NEVER auto-promote later stages (BUILD_SUCCESS,
 *    APK_INSTALLATION_TESTED, RUNTIME_TESTED, FUNCTIONALITY_VERIFIED).
 * 2) Scans generated source files for TODO/FIXME placeholders, empty onClick handlers,
 *    mock/dummy API stubs, hardcoded API keys/secrets, and insecure http:// URLs.
 * 3) Blocks release approval on any Critical/High security issue, placeholder in core code,
 *    unverified build artifact, or missing device runtime evidence.
 */
object LxrAppEngineeringQualityGate {

  enum class IssueSeverity { INFO, WARNING, HIGH, CRITICAL }

  data class QualityIssue(
    val code: String,
    val severity: IssueSeverity,
    val filePath: String,
    val message: String,
  )

  data class QualityGateReport(
    val projectName: String,
    val stages: Map<AppVerificationStage, GateStatus>,
    val issues: List<QualityIssue>,
    val releaseApproved: Boolean,
    val releaseBlockReasons: List<String>,
    val summaryText: String,
  )

  private val TODO_FIXME_RX = Regex("""\b(TODO|FIXME|PLACEHOLDER|STUB)\b""", RegexOption.IGNORE_CASE)
  private val EMPTY_ONCLICK_RX = Regex("""onClick\s*=\s*\{\s*(/\*.*?\*/|//[^\n]*\n|\s)*\}""", RegexOption.DOT_MATCHES_ALL)
  private val MOCK_API_RX = Regex("""\b(mockApi|fakeResponse|dummyData|sampleResponse|stubBackend)\b""", RegexOption.IGNORE_CASE)
  private val INSECURE_HTTP_RX = Regex("""http://(?!(?:localhost|127\.0\.0\.1|schemas\.android\.com|www\.w3\.org)\b)[a-zA-Z0-9.-]+""", RegexOption.IGNORE_CASE)

  fun evaluateProject(
    project: AppBuilderProject,
    apkInstallTested: Boolean = false,
    runtimeTested: Boolean = false,
    functionalityVerified: Boolean = false,
    isSignedReleaseBuild: Boolean = false,
  ): QualityGateReport {
    val files = project.files
    val issues = mutableListOf<QualityIssue>()

    val hasManifest = files.keys.any { it.endsWith("AndroidManifest.xml", ignoreCase = true) }
    val hasGradle = files.keys.any { it.endsWith("build.gradle.kts") || it.endsWith("build.gradle") }
    val hasMainActivity = files.keys.any { it.contains("MainActivity.", ignoreCase = true) }
    val hasUiFiles =
      files.entries.any { (p, content) ->
        (p.endsWith(".xml") && p.contains("layout")) ||
          ((p.endsWith(".kt") || p.endsWith(".java")) &&
            (content.contains("@Composable") || content.contains("setContent") || content.contains("setContentView")))
      }
    val hasPersistence =
      files.values.any { c ->
        c.contains("SharedPreferences") || c.contains("RoomDatabase") || c.contains("SQLiteOpenHelper") || c.contains("DataStore")
      }
    val hasBackendOrNet =
      files.values.any { c ->
        c.contains("HttpURLConnection") || c.contains("Retrofit") || c.contains("OkHttpClient") || c.contains("Firebase") || c.contains("https://")
      }
    val hasErrorHandling =
      files.values.any { c ->
        c.contains("try {") || c.contains("runCatching") || c.contains("catch (")
      }

    if (!hasManifest) {
      issues += QualityIssue("STRUCT-MANIFEST", IssueSeverity.CRITICAL, "AndroidManifest.xml", "Missing AndroidManifest.xml.")
    }
    if (!hasGradle) {
      issues += QualityIssue("STRUCT-GRADLE", IssueSeverity.CRITICAL, "build.gradle.kts", "Missing Gradle build configuration.")
    }
    if (!hasMainActivity) {
      issues += QualityIssue("STRUCT-ENTRY", IssueSeverity.HIGH, "MainActivity", "Missing MainActivity entry point.")
    }
    if (!hasErrorHandling && files.isNotEmpty()) {
      issues += QualityIssue("QUAL-ERR", IssueSeverity.WARNING, "(project)", "No try/catch or runCatching error handling detected.")
    }

    var hasPlaceholderOrEmptyClick = false
    var hasSecurityCritical = false
    var hasMockStub = false

    files.forEach { (path, content) ->
      if (content.isBlank() || path.endsWith(".gitkeep")) return@forEach

      val todoMatch = TODO_FIXME_RX.find(content)
      if (todoMatch != null) {
        hasPlaceholderOrEmptyClick = true
        issues += QualityIssue("QUAL-TODO", IssueSeverity.WARNING, path, "Contains '${todoMatch.value}' placeholder marker.")
      }

      if (EMPTY_ONCLICK_RX.containsMatchIn(content)) {
        hasPlaceholderOrEmptyClick = true
        issues += QualityIssue("QUAL-EMPTY-CLICK", IssueSeverity.HIGH, path, "Empty onClick handler detected (no-op UI button).")
      }

      val mockMatch = MOCK_API_RX.find(content)
      if (mockMatch != null) {
        hasMockStub = true
        issues += QualityIssue("QUAL-MOCK", IssueSeverity.HIGH, path, "Mock/dummy stub identifier '${mockMatch.value}' detected.")
      }

      if (LxrSecurityApprovalGuard.containsSecret(content)) {
        hasSecurityCritical = true
        issues += QualityIssue("SEC-SECRET", IssueSeverity.CRITICAL, path, "Potential hardcoded credential/API key detected (redacted).")
      }

      val httpMatch = INSECURE_HTTP_RX.find(content)
      if (httpMatch != null) {
        issues += QualityIssue("SEC-HTTP", IssueSeverity.HIGH, path, "Insecure cleartext HTTP endpoint detected (${httpMatch.value}).")
      }
    }

    val sourceGenerated = if (hasManifest && hasGradle && hasMainActivity) GateStatus.VERIFIED else GateStatus.FAILED_BLOCKED
    val uiGenerated = if (hasUiFiles) GateStatus.VERIFIED else if (files.isEmpty()) GateStatus.NOT_VERIFIED else GateStatus.FAILED_BLOCKED
    val functionsImplemented =
      when {
        !hasMainActivity || files.isEmpty() -> GateStatus.NOT_VERIFIED
        hasPlaceholderOrEmptyClick || hasMockStub -> GateStatus.FAILED_BLOCKED
        else -> GateStatus.VERIFIED
      }
    val backendConnected = if (hasBackendOrNet && !hasMockStub) GateStatus.NOT_VERIFIED else GateStatus.NOT_VERIFIED
    val databaseVerified = if (hasPersistence) GateStatus.NOT_VERIFIED else GateStatus.NOT_VERIFIED
    val buildSuccess =
      if (project.apkResult.exists && project.apkResult.hasValidApkArchive && project.apkResult.sizeBytes > 0L) {
        GateStatus.VERIFIED
      } else {
        GateStatus.NOT_VERIFIED
      }
    // NEVER infer install/runtime/functionality verification from source generation or build success!
    val installStatus = if (apkInstallTested && buildSuccess == GateStatus.VERIFIED) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val runtimeStatus = if (runtimeTested && installStatus == GateStatus.VERIFIED) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val functionalStatus = if (functionalityVerified && runtimeStatus == GateStatus.VERIFIED) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED

    val stages =
      linkedMapOf(
        AppVerificationStage.SOURCE_GENERATED to sourceGenerated,
        AppVerificationStage.UI_GENERATED to uiGenerated,
        AppVerificationStage.FUNCTIONS_IMPLEMENTED to functionsImplemented,
        AppVerificationStage.BACKEND_CONNECTED to backendConnected,
        AppVerificationStage.DATABASE_VERIFIED to databaseVerified,
        AppVerificationStage.BUILD_SUCCESS to buildSuccess,
        AppVerificationStage.APK_INSTALLATION_TESTED to installStatus,
        AppVerificationStage.RUNTIME_TESTED to runtimeStatus,
        AppVerificationStage.FUNCTIONALITY_VERIFIED to functionalStatus,
      )

    val blockReasons = mutableListOf<String>()
    if (hasSecurityCritical) blockReasons += "Critical secret/credential leak detected in generated source."
    if (issues.any { it.severity == IssueSeverity.HIGH }) blockReasons += "High-severity quality or security issue(s) unresolved."
    if (hasPlaceholderOrEmptyClick || hasMockStub) blockReasons += "Placeholder/TODO/empty onClick/mock stub found."
    if (buildSuccess != GateStatus.VERIFIED) blockReasons += "Valid APK build artifact not yet verified."
    if (!isSignedReleaseBuild) blockReasons += "Artifact is not a release-key signed build."
    if (installStatus != GateStatus.VERIFIED || runtimeStatus != GateStatus.VERIFIED || functionalStatus != GateStatus.VERIFIED) {
      blockReasons += "Real-device APK install, runtime launch, and functional tests are NOT VERIFIED."
    }

    val releaseApproved = blockReasons.isEmpty()
    val summary =
      buildString {
        appendLine("App Engineering Quality Gate • ${project.name}")
        stages.forEach { (st, status) ->
          appendLine("- ${st.name}: ${status.label} (${st.labelBn})")
        }
        appendLine("Issues: ${issues.size} (Critical=${issues.count { it.severity == IssueSeverity.CRITICAL }}, High=${issues.count { it.severity == IssueSeverity.HIGH }})")
        appendLine("Release Approved: $releaseApproved")
        if (blockReasons.isNotEmpty()) {
          appendLine("Block Reasons: ${blockReasons.joinToString(" | ")}")
        }
      }.trim()

    return QualityGateReport(
      projectName = project.name,
      stages = stages,
      issues = issues,
      releaseApproved = releaseApproved,
      releaseBlockReasons = blockReasons,
      summaryText = summary,
    )
  }
}
