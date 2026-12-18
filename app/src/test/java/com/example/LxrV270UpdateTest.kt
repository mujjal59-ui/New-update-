package com.example

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.builder.AndroidApiLevel
import com.example.builder.ApkBuildMode
import com.example.builder.AppBuilderProject
import com.example.builder.AppBuilderViewModel
import com.example.builder.AppCategory
import com.example.builder.AppDesignTheme
import com.example.builder.LxrTerminalCommandAction
import com.example.builder.LxrTermuxTerminalEngine
import com.example.builder.ProgrammingLanguage
import com.example.builder.TermuxEnvironmentStatus
import com.example.data.HomeTheme
import com.example.data.LxrCapabilityRegistry
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.LxrCapabilityInspector
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.LxrAppBuilderWorkspace
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV270UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context
  private lateinit var app: Application

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    ctx = app
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.running.value = false
  }

  @After
  fun tearDown() {
    Store.clear(ctx)
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.running.value = false
  }

  @Test
  fun v270_versionPersonaCapabilitiesAndAboutPageReflectLxrTermuxTerminal() {
    assertEquals(92, BuildConfig.VERSION_CODE)
    assertEquals("2.70.4", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.70.4"))
    assertTrue(RiyaPersona.TEXT.contains("v2.70.1"))
    assertTrue(RiyaPersona.TEXT.contains("v2.70.0"))
    assertTrue(RiyaPersona.TEXT.contains("v2.69.0"))
    assertTrue(RiyaPersona.TEXT.contains("v2.51.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.4"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.1"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.51.0"))
    assertTrue(RiyaPersona.SPEAKABLE_CAPABILITIES_SUMMARY_BN.contains("LxR-Termux"))

    val builderCap =
      LxrCapabilityRegistry.buildAllCapabilities(ctx).firstOrNull { it.id == "termux_app_builder_osint" }
    assertNotNull(builderCap)
    assertTrue(builderCap!!.titleBn.contains("LxR-Termux"))
    assertTrue(builderCap.titleEn.contains("LxR-Termux"))

    val speakableSummary = LxrCapabilityInspector.buildSpeakableCapabilitySummaryBn(ctx)
    assertTrue(speakableSummary.contains("LxR-Termux"))

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Version 2.70.4 (build 92)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("App builder & LxR-Termux Terminal").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun lxrTermuxTab_matchesScreenshotLayout_runsCommands_andTogglesLiveMonitor() {
    val vm = AppBuilderViewModel(app)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LxrAppBuilderWorkspace(back = {}, onNavigate = {}, vm = vm)
      }
    }
    composeTestRule.waitForIdle()

    // LxR- Termux tab is present inside Apps Builder alongside preserved tabs
    composeTestRule.onNodeWithTag("builder_tab_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("builder_tab_editor").assertIsDisplayed()
    composeTestRule.onNodeWithTag("builder_tab_build").assertIsDisplayed()
    composeTestRule.onNodeWithTag("builder_tab_lxr_termux").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Upgraded Reference-1 Terminal header, identity bar, dark workspace, empty state, cursor, quick chips & pill input
    composeTestRule.onNodeWithTag("lxr_termux_terminal_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_header").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_identity_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_live_output_box").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_empty_state").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_cursor").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_quick_chips_row").performScrollTo().assertIsDisplayed()

    // Live Monitoring card + Interactive Shell + Command Auto-Fix controls
    composeTestRule.onNodeWithTag("lxr_termux_live_monitor_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_monitor_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_cmd_input").performScrollTo().performTextReplacement("help")
    composeTestRule.onNodeWithTag("lxr_termux_cmd_run_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertTrue(vm.uiState.value.terminalLines.any { it.text.contains("LxR-Termux") && it.text.contains("কমান্ড") })
    composeTestRule.onNodeWithTag("lxr_termux_autofix_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_clean_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_pkg_check_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_aifix_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lxr_termux_open_app_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun lxrTermuxEngine_parsesAllCommands_andGeneratesSelfFixCommandsForErrors() {
    val sampleProject =
      AppBuilderProject(
        id = "proj_270",
        name = "Demo Calculator",
        packageName = "com.lxr.demo.calc",
        description = "Calculator app",
        category = AppCategory.CALCULATOR,
        designTheme = AppDesignTheme.CYBER_NEON,
        minSdk = AndroidApiLevel.API_26,
        language = ProgrammingLanguage.KOTLIN_COMPOSE,
        buildMode = ApkBuildMode.RELEASE,
        files =
          mapOf(
            "app/build.gradle.kts" to "android { namespace = \"com.lxr.demo.calc\" }",
            "app/src/main/java/com/lxr/demo/calc/MainActivity.kt" to
              "class MainActivity {\n  // Missing Compose import\n  val x = MaterialTheme.colorScheme\n}",
          ),
      )
    val env = TermuxEnvironmentStatus(termuxInstalled = true, runCommandPermissionGranted = true)

    // 1. Interpret local & build/fix commands deterministically
    val lsAction = LxrTermuxTerminalEngine.interpretCommand("ls", sampleProject, env, null, true)
    assertTrue(lsAction is LxrTerminalCommandAction.LocalOutput)
    assertTrue((lsAction as LxrTerminalCommandAction.LocalOutput).lines.any { it.text.contains("MainActivity.kt") })

    val catAction = LxrTermuxTerminalEngine.interpretCommand("cat build.gradle.kts", sampleProject, env, null, true)
    assertTrue(catAction is LxrTerminalCommandAction.LocalOutput)
    assertTrue((catAction as LxrTerminalCommandAction.LocalOutput).lines.any { it.text.contains("com.lxr.demo.calc") })

    val pkgAction = LxrTermuxTerminalEngine.interpretCommand("pkg install", sampleProject, env, null, true)
    assertTrue(pkgAction is LxrTerminalCommandAction.DispatchTermuxShell)
    assertTrue((pkgAction as LxrTerminalCommandAction.DispatchTermuxShell).shellCommand.contains("openjdk-17"))

    assertTrue(LxrTermuxTerminalEngine.interpretCommand("build", sampleProject, env, null, true) is LxrTerminalCommandAction.TriggerSyncAndBuildDebug)
    assertTrue(LxrTermuxTerminalEngine.interpretCommand("build release", sampleProject, env, null, true) is LxrTerminalCommandAction.TriggerSyncAndBuildRelease)
    assertTrue(LxrTermuxTerminalEngine.interpretCommand("fix", sampleProject, env, null, true) is LxrTerminalCommandAction.TriggerCommandAutoFix)

    // 2. Command-driven self-fix for Termux allow-external-apps error
    val permOutcome =
      LxrTermuxTerminalEngine.diagnoseAndBuildFixCommand(
        project = sampleProject,
        consoleLogs = listOf("Permission denied: allow-external-apps must be set to true in termux.properties"),
        existingDiagnosis = null,
        termuxStatus = env,
      )
    assertTrue(permOutcome.applied)
    assertTrue(permOutcome.repairCommand.contains("allow-external-apps=true"))
    assertTrue(permOutcome.repairCommand.contains("termux-reload-settings"))

    // 3. Command-driven self-fix for missing gradle / openjdk-17 / aapt2
    val pkgOutcome =
      LxrTermuxTerminalEngine.diagnoseAndBuildFixCommand(
        project = sampleProject,
        consoleLogs = listOf("bash: gradle: command not found"),
        existingDiagnosis = null,
        termuxStatus = env,
      )
    assertTrue(pkgOutcome.applied)
    assertTrue(pkgOutcome.repairCommand.contains("pkg install -y openjdk-17 gradle aapt2"))

    // 4. Command-driven self-fix for missing ANDROID_HOME / SDK platform 36
    val sdkOutcome =
      LxrTermuxTerminalEngine.diagnoseAndBuildFixCommand(
        project = sampleProject,
        consoleLogs = listOf("SDK location not found. Define a valid SDK location with an ANDROID_HOME environment variable."),
        existingDiagnosis = null,
        termuxStatus = env,
      )
    assertTrue(sdkOutcome.applied)
    assertTrue(sdkOutcome.repairCommand.contains("platforms;android-36"))
    assertTrue(sdkOutcome.repairCommand.contains("local.properties"))

    // 5. Command-driven source repair via AutoErrorFixer + Gradle lock cleanup
    val codeOutcome =
      LxrTermuxTerminalEngine.diagnoseAndBuildFixCommand(
        project = sampleProject,
        consoleLogs = listOf("e: file:///MainActivity.kt: Unresolved reference: MaterialTheme"),
        existingDiagnosis = null,
        termuxStatus = env,
      )
    assertTrue(codeOutcome.applied)
    assertTrue(codeOutcome.repairCommand.contains("*.lock"))
    assertTrue(codeOutcome.updatedFiles.values.any { it.contains("import androidx.compose.material3.MaterialTheme") })
  }

  @Test
  fun v269Preservation_theme04VideoAndFriendModeIsolationUnchanged() {
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.FRIEND, syncTheme = false)
    Store.setHomeTheme(ctx, HomeTheme.AI_GIRLFRIEND)
    Store.rememberForScope(ctx, "Friend secret pizza night", LxrPersonalityMode.FRIEND.id)
    assertFalse(Store.recentForScope(ctx, LxrPersonalityMode.GIRLFRIEND.id).contains("pizza night"))
    assertTrue(Store.recentForScope(ctx, LxrPersonalityMode.FRIEND.id).contains("pizza night"))

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaHomeScreen(
          status = "Listening",
          running = true,
          camOn = false,
          accessibilityOn = true,
          notifListenerOn = true,
          onMenu = {},
          onMic = {},
          onCam = {},
          onChat = {},
          onSettings = {},
          onFixAccessibility = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("gf_live_video_avatar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gf_live_rig_avatar").assertDoesNotExist()
  }
}
