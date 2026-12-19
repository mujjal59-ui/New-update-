package com.example

import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.builder.ApkVerificationResult
import com.example.builder.AppBuilderProject
import com.example.builder.AppCategory
import com.example.builder.AppDesignTheme
import com.example.builder.AppProjectTemplates
import com.example.builder.AppVerificationStage
import com.example.builder.GateStatus
import com.example.builder.LxrAppEngineeringQualityGate
import com.example.builder.LxrInternalRuntimeExecutor
import com.example.builder.LxrTerminalCommandAction
import com.example.builder.LxrTermuxTerminalEngine
import com.example.builder.ProgrammingLanguage
import com.example.builder.RuntimeBackendMode
import com.example.builder.TermuxEnvironmentStatus
import com.example.data.LxrPersonalityMode
import com.example.data.Store
import com.example.data.WifeSubPersonality
import com.example.service.LiveVadConfig
import com.example.service.LxrAgentCode
import com.example.service.RiyaVoiceManager
import com.example.skills.LxrSystemAndAgentAuditEngine
import com.example.skills.SkillModuleId
import com.example.ui.AboutPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE], qualifiers = "w411dp-h891dp-xxhdpi")
class LxrV276UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val ctx: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun internalRuntime_honestlyReportsFallbackOrProot_andRuns9Commands() {
    val report = LxrInternalRuntimeExecutor.runInternalRuntimeSelfTest(ctx)
    println(report.summaryText)
    assertEquals(9, report.results.size)
    assertTrue("Expected all 9 commands to succeed:\n${report.summaryText}", report.allPassed)
    report.results.forEach { res ->
      assertEquals(RuntimeBackendMode.ANDROID_SH_FALLBACK, res.backendMode)
      assertEquals("ANDROID_SH_FALLBACK", res.backendName)
      assertFalse("Must NOT pretend /system/bin/sh is Full Linux userspace", res.backendMode.isFullLinuxUserspace)
      assertFalse("Must NOT invoke external Termux", res.usedExternalTermux)
      assertEquals("Expected exitCode 0 for `${res.command}` (stderr=${res.stderr})", 0, res.exitCode)
      assertTrue("Executable path must be non-blank", res.executablePath.isNotBlank())
      assertTrue("Working dir must be non-blank", res.workingDir.isNotBlank())
    }
    assertTrue(report.results.any { it.stdout.contains("LXR_INTERNAL_TERMINAL_TEST") })
    assertTrue(report.results.any { it.stdout.contains("INTERNAL_RUNTIME_OK") })
    assertEquals(0, LxrInternalRuntimeExecutor.activeProcessCount())
  }

  @Test
  fun internalRuntime_blocksDestructiveCommandsAndRedactsSecrets() {
    val blocked = LxrInternalRuntimeExecutor.execute(ctx, "rm -rf /")
    assertTrue(blocked.blockedBySafety)
    assertFalse(blocked.succeeded)
    assertEquals(126, blocked.exitCode)

    val redacted = LxrInternalRuntimeExecutor.execute(ctx, "echo api_key=sk-1234567890abcdefghijklmno")
    assertTrue(redacted.succeeded)
    assertFalse(redacted.stdout.contains("sk-1234567890abcdefghijklmno"))
    assertTrue(redacted.stdout.contains("[REDACTED]"))
  }

  @Test
  fun terminalRouter_defaultsShellToInternalRuntime_andKeepsTermuxOptional() {
    val termuxMissing = TermuxEnvironmentStatus(termuxInstalled = false, runCommandPermissionGranted = false)
    val cmds =
      listOf(
        "echo \"LXR_INTERNAL_TERMINAL_TEST\"",
        "pwd",
        "uname -a",
        "id",
        "whoami",
        "mkdir -p ~/lxr_internal_test",
        "cat ~/lxr_internal_test/test.txt",
      )
    cmds.forEach { cmd ->
      val action = LxrTermuxTerminalEngine.interpretCommand(cmd, null, termuxMissing, null, true)
      assertTrue("Command '$cmd' must route to DispatchInternalShell, got $action", action is LxrTerminalCommandAction.DispatchInternalShell)
    }

    val explicitExt = LxrTermuxTerminalEngine.interpretCommand("termux: pkg update", null, termuxMissing, null, true)
    assertTrue(explicitExt is LxrTerminalCommandAction.DispatchTermuxShell)
    assertEquals("pkg update", (explicitExt as LxrTerminalCommandAction.DispatchTermuxShell).shellCommand)

    val pkgInstall = LxrTermuxTerminalEngine.interpretCommand("pkg install", null, termuxMissing, null, true)
    assertTrue(pkgInstall is LxrTerminalCommandAction.DispatchTermuxShell)
  }

  @Test
  fun appBuilder_generatesReal3ScreenPersistentApp_withoutUnsafeDebugSigningFallback() {
    val project =
      AppBuilderProject(
        name = "Smart Task Vault",
        description = "Multi-screen persistent task and note manager with SQLite CRUD and settings.",
        category = AppCategory.PRODUCTIVITY,
        designTheme = AppDesignTheme.CYBER_NEON,
        packageName = "com.lxr.testapp.taskvault",
        language = ProgrammingLanguage.KOTLIN_COMPOSE,
      )
    val files = AppProjectTemplates.generateFullProjectFiles(project)
    val gradle = files["app/build.gradle.kts"].orEmpty()
    assertTrue("Must declare navigation-compose dependency", gradle.contains("navigation-compose:2.8.9"))
    assertFalse("Must NOT silently fall back from release signing to debug signing", gradle.contains("?: signingConfigs.getByName(\"debug\")"))
    assertTrue("Must fail loudly when release signing credentials are missing", gradle.contains("Release signing is not configured"))

    val builtProject = project.copy(files = files)
    val report = LxrAppEngineeringQualityGate.evaluateProject(builtProject)
    assertEquals(12, report.stages.size)
    assertTrue("Must generate NavHost/rememberNavController", report.hasNavigationCompose)
    assertTrue("Must generate SQLiteOpenHelper database", report.hasPersistentDatabase)
    assertTrue("Must generate onUpgrade DB migration", report.hasDatabaseMigration)
    assertTrue("Must generate SharedPreferences settings store", report.hasSettingsStorage)
    assertFalse("Must have zero unsafe debug signing fallback", report.hasUnsafeDebugSigningFallback)
    assertEquals(GateStatus.VERIFIED, report.stages[AppVerificationStage.PROJECT_GENERATED])
    assertEquals("Issues: ${report.issues}", GateStatus.VERIFIED, report.stages[AppVerificationStage.SOURCE_VALIDATED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.DEPENDENCIES_RESOLVED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.COMPILE_SUCCESS])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.APK_PACKAGED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.APK_SIGNATURE_VERIFIED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.INSTALL_SUCCESS])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.APP_LAUNCH_SUCCESS])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.NAVIGATION_VERIFIED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.DATABASE_PERSISTENCE_VERIFIED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.APPLICATION_LOGIC_VERIFIED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.DEVICE_FUNCTIONALITY_VERIFIED])
    assertFalse("Cannot approve release without verified build/signature/device tests", report.releaseApproved)

    // Export standalone artifact strictly under GeneratedTestApp/ (separate from LxR & user projects)
    val exportDir = java.io.File(System.getProperty("user.dir") ?: ".", "../GeneratedTestApp/smart_task_vault")
    if (exportDir.exists()) exportDir.deleteRecursively()
    exportDir.mkdirs()
    files.forEach { (relPath, content) ->
      val outFile = java.io.File(exportDir, relPath)
      outFile.parentFile?.mkdirs()
      outFile.writeText(content, Charsets.UTF_8)
    }
    assertTrue(java.io.File(exportDir, "app/src/main/java/com/lxr/testapp/taskvault/MainActivity.kt").exists())
    assertTrue(java.io.File(exportDir, "app/src/main/java/com/lxr/testapp/taskvault/data/AppDatabaseHelper.kt").exists())
    assertTrue(java.io.File(exportDir, "app/src/main/java/com/lxr/testapp/taskvault/ui/AppNavigation.kt").exists())
  }

  @Test
  fun appBuilderQualityGate_detectsUnsafeSigningFallback_todo_mock_emptyClick_secret_http() {
    val flawedProject =
      AppBuilderProject(
        name = "FlawedTestApp",
        files =
          mapOf(
            "app/src/main/AndroidManifest.xml" to "<manifest package=\"com.test.flawed\"/>",
            "app/build.gradle.kts" to "android { buildTypes { release { signingConfig = signingConfigs.findByName(\"release\") ?: signingConfigs.getByName(\"debug\") } } }",
            "app/src/main/java/MainActivity.kt" to
              """
              class MainActivity {
                val url = "http://insecure.example.com/api"
                val key = "api_key=AIzaSyDummySecretValueForTesting123456"
                fun render() {
                  // TODO: implement login
                  val x = mockApi()
                  Button(onClick = { })
                }
              }
              """.trimIndent(),
          ),
        apkResult = ApkVerificationResult(exists = false, hasValidApkArchive = false, sizeBytes = 0L),
      )

    val report = LxrAppEngineeringQualityGate.evaluateProject(flawedProject)
    assertEquals(12, report.stages.size)
    assertTrue(report.hasUnsafeDebugSigningFallback)
    assertEquals(GateStatus.VERIFIED, report.stages[AppVerificationStage.PROJECT_GENERATED])
    assertEquals(GateStatus.FAILED_BLOCKED, report.stages[AppVerificationStage.SOURCE_VALIDATED])
    assertFalse(report.releaseApproved)
    assertTrue(report.issues.any { it.code == "SIGN-UNSAFE-FALLBACK" })
    assertTrue(report.issues.any { it.code == "QUAL-TODO" })
    assertTrue(report.issues.any { it.code == "QUAL-EMPTY-CLICK" })
    assertTrue(report.issues.any { it.code == "QUAL-MOCK" })
    assertTrue(report.issues.any { it.code == "SEC-SECRET" })
    assertTrue(report.issues.any { it.code == "SEC-HTTP" })
  }

  @Test
  fun systemAnd22AgentAudit_inventoriesAll22Entries_andBlocksFalseSuccessClaims() {
    val fullAudit = LxrSystemAndAgentAuditEngine.runFullSystemAudit(ctx, activeProject = null, securityAuditApproved = false)
    assertEquals(22, fullAudit.agents.size)
    assertEquals(15, fullAudit.existingCount)
    assertEquals(7, fullAudit.newSkillCount)
    assertEquals(LxrAgentCode.entries.size, fullAudit.existingCount)
    assertEquals(SkillModuleId.entries.size, fullAudit.newSkillCount)
    assertTrue(fullAudit.internalRuntimeReport.allPassed)
    assertTrue(fullAudit.summaryText.contains("L.X.R PRO v2.70.6 REAL SYSTEM AUDIT"))

    val browserEntry = fullAudit.agents.first { it.id == "browser_use" }
    assertEquals(LxrSystemAndAgentAuditEngine.CapabilityClass.REMOTE_BACKEND_REQUIRED, browserEntry.capabilityClass)
    assertEquals(GateStatus.FAILED_BLOCKED, browserEntry.status)

    val falseClaim =
      LxrSystemAndAgentAuditEngine.detectFalseSuccessClaim(
        claimText = "APK Ready! Signed release APK fully tested on device and internal runtime verified.",
        hasBuildArtifact = false,
        hasDeviceTestEvidence = false,
        internalRuntimeUsed = false,
        isReleaseKeySigned = false,
      )
    assertTrue(falseClaim.isFalseClaim)
    assertEquals(4, falseClaim.violations.size)
  }

  @Test
  fun regressions_version94_personalities_voices_timing_andAboutPage() {
    assertEquals(94, BuildConfig.VERSION_CODE)
    assertEquals("2.70.6", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertEquals(13, LxrPersonalityMode.entries.size)
    assertEquals(5, WifeSubPersonality.entries.size)
    assertEquals("bn-BD", RiyaVoiceManager.TTS_LOCALE_CODE)
    assertEquals(11, Store.VOICE_OPTIONS.size)
    val iapetus = Store.VOICE_OPTIONS.first { it.id.equals("Iapetus", ignoreCase = true) }
    val despina = Store.VOICE_OPTIONS.first { it.id.equals("Despina", ignoreCase = true) }
    assertTrue(iapetus.id != despina.id)
    assertEquals(700, LiveVadConfig.SILENCE_DURATION_MS)
    assertTrue(RiyaPersona.TEXT.contains("v2.70.6"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.6"))
    assertTrue(RiyaPersona.SPEAKABLE_CAPABILITIES_SUMMARY_BN.contains("২.৭০.৬"))

    composeTestRule.setContent {
      AboutPage(back = {})
    }
    composeTestRule.onNodeWithText("Version 2.70.6 (build 94)").performScrollTo().assertIsDisplayed()
  }
}
