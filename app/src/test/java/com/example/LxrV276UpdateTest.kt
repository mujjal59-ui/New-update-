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
import com.example.builder.AppVerificationStage
import com.example.builder.GateStatus
import com.example.builder.LxrAppEngineeringQualityGate
import com.example.builder.LxrInternalRuntimeExecutor
import com.example.builder.LxrTerminalCommandAction
import com.example.builder.LxrTermuxTerminalEngine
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
  fun internalRuntime_executesAll9SpecCommandsWithoutExternalTermux() {
    val report = LxrInternalRuntimeExecutor.runInternalRuntimeSelfTest(ctx)
    println(report.summaryText)
    assertEquals(9, report.results.size)
    assertTrue("Expected all 9 internal runtime commands to succeed:\n${report.summaryText}", report.allPassed)
    report.results.forEach { res ->
      assertEquals("LXR_INTERNAL_RUNTIME", res.backendName)
      assertFalse("Must NOT invoke external Termux", res.usedExternalTermux)
      assertEquals("Expected exitCode 0 for `${res.command}` (stderr=${res.stderr})", 0, res.exitCode)
      assertTrue("Executable path must be non-blank", res.executablePath.isNotBlank())
      assertTrue("Working dir must be non-blank", res.workingDir.isNotBlank())
      assertTrue("Duration must be >= 0", res.durationMs >= 0L)
    }
    assertTrue(report.results.any { it.stdout.contains("LXR_INTERNAL_TERMINAL_TEST") })
    assertTrue(report.results.any { it.stdout.contains("INTERNAL_RUNTIME_OK") })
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
    val dummyCommands =
      listOf(
        "echo \"LXR_INTERNAL_TERMINAL_TEST\"",
        "pwd",
        "uname -a",
        "id",
        "whoami",
        "mkdir -p ~/lxr_internal_test",
        "cat ~/lxr_internal_test/test.txt",
      )
    dummyCommands.forEach { cmd ->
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
  fun appBuilderQualityGate_separates9Stages_detectsDefects_andBlocksRelease() {
    val flawedProject =
      AppBuilderProject(
        name = "FlawedTestApp",
        files =
          mapOf(
            "app/src/main/AndroidManifest.xml" to "<manifest package=\"com.test.flawed\"/>",
            "app/build.gradle.kts" to "android { }",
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
    assertEquals(9, report.stages.size)
    assertEquals(GateStatus.VERIFIED, report.stages[AppVerificationStage.SOURCE_GENERATED])
    assertEquals(GateStatus.FAILED_BLOCKED, report.stages[AppVerificationStage.FUNCTIONS_IMPLEMENTED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.BUILD_SUCCESS])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.APK_INSTALLATION_TESTED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.RUNTIME_TESTED])
    assertEquals(GateStatus.NOT_VERIFIED, report.stages[AppVerificationStage.FUNCTIONALITY_VERIFIED])
    assertFalse("Flawed project must NOT be approved for release", report.releaseApproved)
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
    assertTrue(fullAudit.summaryText.contains("22-Agent Matrix: Total=22"))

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

    val honestClaim =
      LxrSystemAndAgentAuditEngine.detectFalseSuccessClaim(
        claimText = "Source generated. Device install & runtime tests are NOT VERIFIED.",
        hasBuildArtifact = false,
        hasDeviceTestEvidence = false,
        internalRuntimeUsed = true,
        isReleaseKeySigned = false,
      )
    assertFalse(honestClaim.isFalseClaim)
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
