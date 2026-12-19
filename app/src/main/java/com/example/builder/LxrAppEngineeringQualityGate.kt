package com.example.builder

import com.example.skills.LxrSecurityApprovalGuard

/**
 * L.X.R PRO v2.70.6 (Phase 1 Repair) — 12-Stage Independent App Engineering Quality Gate.
 *
 * Enforces:
 * 1) All 12 mandatory stages are strictly independent; an earlier stage NEVER implies a later stage passed.
 * 2) Scans generated source & Gradle files for:
 *    - TODO / FIXME / PLACEHOLDER / STUB markers
 *    - Empty onClick handlers
 *    - Mock/dummy API stubs
 *    - Hardcoded secrets / API keys (via LxrSecurityApprovalGuard)
 *    - Insecure cleartext http:// URLs
 *    - Unsafe release-to-debug signing fallback (`signingConfigs.getByName("debug")` inside release)
 *    - Real multi-screen Navigation Compose (`NavHost` / `rememberNavController`)
 *    - Real persistent storage (`SQLiteOpenHelper` / `RoomDatabase` + `onUpgrade` migration + `SharedPreferences`/`DataStore`)
 * 3) Blocks release approval on any critical/high issue, missing signature, unsafe signing fallback,
 *    or unverified device/database/navigation/logic stages.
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
    val hasNavigationCompose: Boolean,
    val hasPersistentDatabase: Boolean,
    val hasDatabaseMigration: Boolean,
    val hasSettingsStorage: Boolean,
    val hasUnsafeDebugSigningFallback: Boolean,
    val releaseApproved: Boolean,
    val releaseBlockReasons: List<String>,
    val summaryText: String,
  )

  private val TODO_FIXME_RX = Regex("""\b(TODO|FIXME|PLACEHOLDER|STUB)\b""", RegexOption.IGNORE_CASE)
  private val EMPTY_ONCLICK_RX = Regex("""onClick\s*=\s*\{\s*(/\*.*?\*/|//[^\n]*\n|\s)*\}""", RegexOption.DOT_MATCHES_ALL)
  private val MOCK_API_RX = Regex("""\b(mockApi|fakeResponse|dummyData|sampleResponse|stubBackend)\b""", RegexOption.IGNORE_CASE)
  private val INSECURE_HTTP_RX = Regex("""http://(?!(?:localhost|127\.0\.0\.1|schemas\.android\.com|www\.w3\.org)\b)[a-zA-Z0-9.-]+""", RegexOption.IGNORE_CASE)
  private val UNSAFE_DEBUG_FALLBACK_RX =
    Regex("""signingConfigs\.findByName\(\s*"release"\s*\)\s*\?:\s*signingConfigs\.getByName\(\s*"debug"\s*\)""")

  fun evaluateProject(
    project: AppBuilderProject,
    dependenciesResolved: Boolean = false,
    compileSuccess: Boolean = false,
    apkSignatureVerified: Boolean = false,
    installSuccess: Boolean = false,
    appLaunchSuccess: Boolean = false,
    navigationVerified: Boolean = false,
    databasePersistenceVerified: Boolean = false,
    applicationLogicVerified: Boolean = false,
    deviceFunctionalityVerified: Boolean = false,
    isSignedReleaseBuild: Boolean = false,
  ): QualityGateReport {
    val files = project.files
    val issues = mutableListOf<QualityIssue>()

    val hasManifest = files.keys.any { it.endsWith("AndroidManifest.xml", ignoreCase = true) }
    val hasGradle = files.keys.any { it.endsWith("build.gradle.kts") || it.endsWith("build.gradle") }
    val hasMainActivity = files.keys.any { it.contains("MainActivity.", ignoreCase = true) }
    val hasNavigationCompose =
      files.values.any { c -> c.contains("NavHost(") && c.contains("rememberNavController(") }
    val hasPersistentDatabase =
      files.values.any { c -> c.contains("SQLiteOpenHelper") || c.contains("RoomDatabase") }
    val hasDatabaseMigration =
      files.values.any { c -> c.contains("override fun onUpgrade(") || c.contains("Migration(") }
    val hasSettingsStorage =
      files.values.any { c -> c.contains("getSharedPreferences(") || c.contains("preferencesDataStore") || c.contains("DataStore") }
    val hasErrorHandling =
      files.values.any { c -> c.contains("try {") || c.contains("runCatching") || c.contains("catch (") }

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
    var hasUnsafeDebugSigningFallback = false

    files.forEach { (path, content) ->
      if (content.isBlank() || path.endsWith(".gitkeep")) return@forEach

      if (path.endsWith("build.gradle.kts") || path.endsWith("build.gradle")) {
        if (UNSAFE_DEBUG_FALLBACK_RX.containsMatchIn(content)) {
          hasUnsafeDebugSigningFallback = true
          issues +=
            QualityIssue(
              "SIGN-UNSAFE-FALLBACK",
              IssueSeverity.CRITICAL,
              path,
              "Unsafe fallback from release signing to debug signing detected.",
            )
        }
      }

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

    val projectGenerated =
      if (hasManifest && hasGradle && hasMainActivity) GateStatus.VERIFIED else GateStatus.FAILED_BLOCKED

    val sourceValidated =
      when {
        projectGenerated != GateStatus.VERIFIED -> GateStatus.FAILED_BLOCKED
        hasPlaceholderOrEmptyClick || hasMockStub || hasSecurityCritical || hasUnsafeDebugSigningFallback ->
          GateStatus.FAILED_BLOCKED
        issues.any { it.severity == IssueSeverity.HIGH || it.severity == IssueSeverity.CRITICAL } ->
          GateStatus.FAILED_BLOCKED
        else -> GateStatus.VERIFIED
      }

    // Strictly independent later stages: earlier stage NEVER implies a later stage passed.
    val depsStage = if (dependenciesResolved) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val compileStage = if (compileSuccess && dependenciesResolved) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val apkPackagedStage =
      if (project.apkResult.exists && project.apkResult.hasValidApkArchive && project.apkResult.sizeBytes > 0L) {
        GateStatus.VERIFIED
      } else {
        GateStatus.NOT_VERIFIED
      }
    val signatureStage =
      if (apkSignatureVerified && apkPackagedStage == GateStatus.VERIFIED) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val installStage =
      if (installSuccess && signatureStage == GateStatus.VERIFIED) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val launchStage =
      if (appLaunchSuccess && installStage == GateStatus.VERIFIED) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val navStage =
      if (navigationVerified && hasNavigationCompose) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val dbStage =
      if (databasePersistenceVerified && hasPersistentDatabase) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val logicStage =
      if (applicationLogicVerified && sourceValidated == GateStatus.VERIFIED) GateStatus.VERIFIED else GateStatus.NOT_VERIFIED
    val deviceFuncStage =
      if (deviceFunctionalityVerified && launchStage == GateStatus.VERIFIED && navStage == GateStatus.VERIFIED && dbStage == GateStatus.VERIFIED && logicStage == GateStatus.VERIFIED) {
        GateStatus.VERIFIED
      } else {
        GateStatus.NOT_VERIFIED
      }

    val stages =
      linkedMapOf(
        AppVerificationStage.PROJECT_GENERATED to projectGenerated,
        AppVerificationStage.SOURCE_VALIDATED to sourceValidated,
        AppVerificationStage.DEPENDENCIES_RESOLVED to depsStage,
        AppVerificationStage.COMPILE_SUCCESS to compileStage,
        AppVerificationStage.APK_PACKAGED to apkPackagedStage,
        AppVerificationStage.APK_SIGNATURE_VERIFIED to signatureStage,
        AppVerificationStage.INSTALL_SUCCESS to installStage,
        AppVerificationStage.APP_LAUNCH_SUCCESS to launchStage,
        AppVerificationStage.NAVIGATION_VERIFIED to navStage,
        AppVerificationStage.DATABASE_PERSISTENCE_VERIFIED to dbStage,
        AppVerificationStage.APPLICATION_LOGIC_VERIFIED to logicStage,
        AppVerificationStage.DEVICE_FUNCTIONALITY_VERIFIED to deviceFuncStage,
      )

    val blockReasons = mutableListOf<String>()
    if (hasUnsafeDebugSigningFallback) blockReasons += "Unsafe release-to-debug signing fallback detected."
    if (hasSecurityCritical) blockReasons += "Critical secret/credential leak detected in generated source."
    if (issues.any { it.severity == IssueSeverity.HIGH }) blockReasons += "High-severity quality or security issue(s) unresolved."
    if (hasPlaceholderOrEmptyClick || hasMockStub) blockReasons += "Placeholder/TODO/empty onClick/mock stub found."
    if (apkPackagedStage != GateStatus.VERIFIED) blockReasons += "Installable APK artifact not yet packaged/verified."
    if (!isSignedReleaseBuild || signatureStage != GateStatus.VERIFIED) blockReasons += "Artifact is not verified with an authorized release signing key."
    if (deviceFuncStage != GateStatus.VERIFIED) blockReasons += "Real-device install, launch, navigation, DB persistence, and end-to-end tests are NOT VERIFIED."

    val releaseApproved = blockReasons.isEmpty()
    val summary =
      buildString {
        appendLine("App Engineering 12-Stage Quality Gate • ${project.name}")
        appendLine("Capabilities: NavigationCompose=$hasNavigationCompose | PersistentDB=$hasPersistentDatabase | Migration=$hasDatabaseMigration | SettingsStore=$hasSettingsStorage | UnsafeDebugFallback=$hasUnsafeDebugSigningFallback")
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
      hasNavigationCompose = hasNavigationCompose,
      hasPersistentDatabase = hasPersistentDatabase,
      hasDatabaseMigration = hasDatabaseMigration,
      hasSettingsStorage = hasSettingsStorage,
      hasUnsafeDebugSigningFallback = hasUnsafeDebugSigningFallback,
      releaseApproved = releaseApproved,
      releaseBlockReasons = blockReasons,
      summaryText = summary,
    )
  }
}
