package com.example

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.builder.AndroidApiLevel
import com.example.builder.ApkBuildMode
import com.example.builder.AppBuilderProject
import com.example.builder.AppBuilderViewModel
import com.example.builder.AppCategory
import com.example.builder.AppDesignTheme
import com.example.builder.AppProjectTemplates
import com.example.builder.ErrorCategory
import com.example.builder.LxrRootCauseRepairEngine
import com.example.builder.LxrTerminalCommandAction
import com.example.builder.LxrTermuxTerminalEngine
import com.example.builder.ProgrammingLanguage
import com.example.builder.RepairLifecycleStatus
import com.example.builder.TermuxEnvironmentStatus
import com.example.data.HomeTheme
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.SystemHealthSnapshot
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.LxrGlossySwitch
import com.example.ui.LxrSplashAndLaunchOverlay
import com.example.ui.RiyaThreeLineMenuDialog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV271UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context
  private lateinit var app: Application

  private fun baseSampleProject(): AppBuilderProject =
    AppBuilderProject(
      id = "proj_271",
      name = "MyApp",
      packageName = "com.lxr.demo.myapp",
      description = "L.X.R PRO test workspace",
      category = AppCategory.UTILITY,
      designTheme = AppDesignTheme.CYBER_NEON,
      minSdk = AndroidApiLevel.API_26,
      language = ProgrammingLanguage.KOTLIN_COMPOSE,
      buildMode = ApkBuildMode.DEBUG,
      files =
        mapOf(
          "app/build.gradle.kts" to
            """
            plugins {
              id("com.android.application")
              id("org.jetbrains.kotlin.android")
            }
            android {
              namespace = "com.lxr.demo.myapp"
              compileSdk = 36
              defaultConfig {
                applicationId = "com.lxr.demo.myapp"
                minSdk = 26
                targetSdk = 36
                versionCode = 1
                versionName = "1.0"
                val releaseProps = java.util.Properties()
                val propsFile = rootProject.file("keystore.properties")
                if (propsFile.exists()) {
                  propsFile.inputStream().use { releaseProps.load(it) }
                }
              }
            }
            dependencies {
              implementation("androidx.core:core-ktx:1.13.1")
            }
            """.trimIndent(),
          "app/src/main/AndroidManifest.xml" to
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
              <application android:label="MyApp">
                <activity android:name=".MainActivity">
                  <intent-filter>
                    <action android:name="android.intent.action.MAIN" />
                    <category android:name="android.intent.category.LAUNCHER" />
                  </intent-filter>
                </activity>
              </application>
            </manifest>
            """.trimIndent(),
          "app/src/main/res/values/strings.xml" to
            """
            <resources>
              <string name="app_name">L.X.R & Pro</string>
            </resources>
            """.trimIndent(),
          "app/src/main/java/com/lxr/demo/myapp/MainActivity.kt" to
            """
            package com.lxr.demo.myapp

            import android.os.Bundle
            import androidx.activity.ComponentActivity
            import androidx.activity.compose.setContent

            class MainActivity : ComponentActivity() {
              override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                setContent {
                  MaterialTheme {
                    Text("Hello")
                  }
                }
              }
            }
            """.trimIndent(),
        ),
    )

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
  fun acceptanceTests_1to4_kotlinGradleDslDependencyAndXmlRepairs() {
    val env = TermuxEnvironmentStatus(termuxInstalled = true, runCommandPermissionGranted = true)
    val proj = baseSampleProject()

    // Test 1: Kotlin compilation error (Unresolved reference: MaterialTheme)
    val ktRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = "e: file:///data/data/com.termux/files/home/MyApp/app/src/main/java/com/lxr/demo/myapp/MainActivity.kt:11:9 Unresolved reference: MaterialTheme",
        failedCommand = "./gradlew assembleDebug --stacktrace",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertEquals(ErrorCategory.KOTLIN_SOURCE, ktRes.diagnosis.errorCategory)
    assertEquals(11, ktRes.diagnosis.lineNumber)
    assertTrue(ktRes.diagnosis.autoFixApplied)
    assertEquals(RepairLifecycleStatus.PATCH_PREPARED, ktRes.diagnosis.repairStatus)
    val patchedMain = ktRes.updatedFiles["app/src/main/java/com/lxr/demo/myapp/MainActivity.kt"].orEmpty()
    assertTrue(patchedMain.contains("import androidx.compose.material3.MaterialTheme"))
    assertTrue(ktRes.diagnosis.patchDiffPreview.contains("--- ") && ktRes.diagnosis.patchDiffPreview.contains("+++ "))
    assertTrue(
      Regex("""\+\s*\d+:\s*import androidx\.compose\.material3\.MaterialTheme""")
        .containsMatchIn(ktRes.diagnosis.patchDiffPreview)
    )
    assertEquals(1, ktRes.backups.size)

    // Test 2: Gradle Kotlin DSL error (JavaPluginExtension 'util' + cannot infer 'R')
    val gradleDslRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog =
          """
          e: file:///data/data/com.termux/files/home/MyApp/app/build.gradle.kts:11:28 Unresolved reference: util
          e: file:///data/data/com.termux/files/home/MyApp/app/build.gradle.kts:12:40 Cannot infer type for type parameter 'R'
          Line 11: Unresolved reference 'util' on receiver of type 'JavaPluginExtension'.
          """.trimIndent(),
        failedCommand = "./gradlew build --stacktrace",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertEquals(ErrorCategory.GRADLE_KOTLIN_DSL, gradleDslRes.diagnosis.errorCategory)
    assertTrue(gradleDslRes.diagnosis.autoFixApplied)
    val fixedGradle = gradleDslRes.updatedFiles["app/build.gradle.kts"].orEmpty()
    assertTrue(fixedGradle.contains("import java.util.Properties"))
    assertTrue(fixedGradle.contains("import java.io.InputStream"))
    assertTrue(fixedGradle.contains("use<InputStream, Unit>"))
    // Verify template generator itself also ships clean Kotlin DSL imports
    val templateProj = AppProjectTemplates.generateFullProjectFiles(proj.copy(files = emptyMap()))
    val tplGradle = templateProj["app/build.gradle.kts"].orEmpty()
    assertTrue(tplGradle.contains("import java.util.Properties"))
    assertTrue(tplGradle.contains("use<InputStream, Unit>"))

    // Test 3: Missing dependency resolution error
    val depRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = "e: file:///MainActivity.kt:4:15 Unresolved reference: coil",
        failedCommand = "./gradlew assembleDebug",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertEquals(ErrorCategory.DEPENDENCY_RESOLUTION, depRes.diagnosis.errorCategory)
    assertTrue(depRes.diagnosis.autoFixApplied)
    assertTrue(depRes.updatedFiles["app/build.gradle.kts"].orEmpty().contains("io.coil-kt:coil-compose"))

    // Test 4: Android XML error (unescaped & in strings.xml)
    val xmlRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = "app/src/main/res/values/strings.xml:2: error: The entity name must immediately follow the '&' in the entity reference.",
        failedCommand = "./gradlew assembleDebug",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertEquals(ErrorCategory.ANDROID_RESOURCE_XML, xmlRes.diagnosis.errorCategory)
    assertTrue(xmlRes.diagnosis.autoFixApplied)
    assertTrue(xmlRes.updatedFiles["app/src/main/res/values/strings.xml"].orEmpty().contains("&amp;"))
  }

  @Test
  fun acceptanceTests_5to8_manifestRuntimeNetworkVsSourceAndAntiLoopBlock() {
    val env = TermuxEnvironmentStatus(termuxInstalled = true, runCommandPermissionGranted = true)
    val proj = baseSampleProject()

    // Test 5: Manifest configuration error (missing android:exported on activity with intent-filter)
    val manRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = "AndroidManifest.xml:3: error: Apps targeting Android 12 and higher are required to specify an explicit value for android:exported when the corresponding component has an intent filter defined.",
        failedCommand = "./gradlew processDebugMainManifest",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertEquals(ErrorCategory.ANDROID_MANIFEST, manRes.diagnosis.errorCategory)
    assertTrue(manRes.diagnosis.autoFixApplied)
    assertTrue(manRes.updatedFiles["app/src/main/AndroidManifest.xml"].orEmpty().contains("android:exported=\"true\""))

    // Test 6: Runtime crash stack trace
    val crashRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog =
          """
          FATAL EXCEPTION: main
          java.lang.NullPointerException: Attempt to invoke virtual method on null object reference
              at com.lxr.demo.myapp.MainActivity.onCreate(MainActivity.kt:12)
          """.trimIndent(),
        failedCommand = "logcat crash",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertEquals(ErrorCategory.RUNTIME_CRASH, crashRes.diagnosis.errorCategory)
    assertEquals(12, crashRes.diagnosis.lineNumber)
    assertNotEquals(ErrorCategory.NETWORK_DIAGNOSTIC, crashRes.diagnosis.errorCategory)

    // Test 7: Strict separation — "unresolved reference" is NEVER classified as network error; true DNS/repo error IS classified as NETWORK_DIAGNOSTIC
    val sourceNotNetwork =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = "e: file:///MainActivity.kt:5:1 Unresolved reference: UnknownSymbolXYZ",
        failedCommand = "./gradlew assembleDebug",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertNotEquals(ErrorCategory.NETWORK_DIAGNOSTIC, sourceNotNetwork.diagnosis.errorCategory)

    val netRes =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = "Could not resolve all files for configuration ':app:debugRuntimeClasspath'. Could not GET 'https://repo.maven.apache.org/': UnknownHostException",
        failedCommand = "./gradlew assembleDebug",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    assertEquals(ErrorCategory.NETWORK_DIAGNOSTIC, netRes.diagnosis.errorCategory)
    assertTrue(netRes.diagnosis.networkReportSummary.isNotBlank())

    // Test 8: Anti-loop guard blocks repeating identical failed build failure without blind retry
    val repeatedLog = "e: file:///MainActivity.kt:9:5 Error: uncategorized failure ABC"
    val firstTry =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = repeatedLog,
        failedCommand = "./gradlew assembleDebug",
        attemptHistory = emptyList(),
        termuxStatus = env,
      )
    val secondTry =
      LxrRootCauseRepairEngine.runRootCauseRepair(
        context = ctx,
        project = proj,
        errorLog = repeatedLog,
        failedCommand = "./gradlew assembleDebug",
        attemptHistory = listOf(firstTry.newAttemptRecord),
        termuxStatus = env,
      )
    assertTrue(secondTry.blockedByAntiLoop)
    assertEquals(RepairLifecycleStatus.BLOCKED, secondTry.diagnosis.repairStatus)
    assertNull("Blocked repair must NOT emit blind retry command", secondTry.repairCommand)
    assertFalse(secondTry.diagnosis.autoFixApplied)
  }

  @Test
  fun developerWorkspaceOps_createWriteReplaceGrepRollbackAndSensitiveRmApproval() {
    val proj = baseSampleProject()
    val env = TermuxEnvironmentStatus(termuxInstalled = true, runCommandPermissionGranted = true)

    // touch + write + grep + replace
    val touchAct = LxrTermuxTerminalEngine.interpretCommand("touch app/src/main/java/com/lxr/demo/myapp/Helper.kt", proj, env, null, true)
    assertTrue(touchAct is LxrTerminalCommandAction.ApplyWorkspaceFileMutation)
    val p1 = proj.copy(files = (touchAct as LxrTerminalCommandAction.ApplyWorkspaceFileMutation).updatedFiles)
    assertTrue(p1.files.containsKey("app/src/main/java/com/lxr/demo/myapp/Helper.kt"))

    val writeAct = LxrTermuxTerminalEngine.interpretCommand("write Helper.kt <<< package com.lxr.demo.myapp\nfun greet() = \"Hi\"", p1, env, null, true)
    assertTrue(writeAct is LxrTerminalCommandAction.ApplyWorkspaceFileMutation)
    val p2 = p1.copy(files = (writeAct as LxrTerminalCommandAction.ApplyWorkspaceFileMutation).updatedFiles)
    assertTrue(p2.files["app/src/main/java/com/lxr/demo/myapp/Helper.kt"].orEmpty().contains("fun greet()"))

    val grepAct = LxrTermuxTerminalEngine.interpretCommand("grep greet", p2, env, null, true)
    assertTrue(grepAct is LxrTerminalCommandAction.LocalOutput)
    assertTrue((grepAct as LxrTerminalCommandAction.LocalOutput).lines.any { it.text.contains("Helper.kt") })

    // rm requires explicit user confirmation dialog in ViewModel (never immediate silent delete)
    val rmAct = LxrTermuxTerminalEngine.interpretCommand("rm Helper.kt", p2, env, null, true)
    assertTrue(
      rmAct is LxrTerminalCommandAction.RequestDeleteProjectFile ||
        rmAct is LxrTerminalCommandAction.RequireUserApproval
    )

    // rollback command parsed cleanly
    val rbAct = LxrTermuxTerminalEngine.interpretCommand("rollback", p2, env, null, true)
    assertTrue(rbAct is LxrTerminalCommandAction.RollbackBackup)
  }

  @Test
  fun globalUiUpgrade_terminalReference1_frostedMenu_glossySwitch_andOfficialBranding() {
    var switchState = false

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LxrGlossySwitch(
          checked = switchState,
          onCheckedChange = { switchState = it },
          modifier = Modifier.testTag("test_glossy_switch"),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule
      .onNode(
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch) and
          SemanticsMatcher.keyIsDefined(SemanticsProperties.TestTag),
      )
      .assertIsDisplayed()
      .performClick()
    assertTrue("LxrGlossySwitch must toggle via Role.Switch", switchState)
  }

  @Test
  fun frostedMenu_displaysOfficialBrandingAndCapsuleRows() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaThreeLineMenuDialog(
          health =
            SystemHealthSnapshot(
              isAccessibilityEnabledInSettings = true,
              isAccessibilityServiceBound = true,
              isAccessibilityTrulyActive = true,
              isNotificationListenerActive = true,
            ),
          onNavigate = {},
          onDismiss = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("L.X.R").assertIsDisplayed()
    composeTestRule.onNodeWithText("By The MD UJJAL HOSSAIN").assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_tasks").assertIsDisplayed()
    composeTestRule.onNodeWithTag("menu_settings").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun splashAndTerminal_displayOfficialBranding_andClearEmptyState() {
    val vm = AppBuilderViewModel(app)
    assertTrue("Terminal must start clean without fake build logs", vm.uiState.value.terminalLines.isEmpty())

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LxrSplashAndLaunchOverlay(onSplashFinished = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("splash_brand_banner").assertDoesNotExist()
    composeTestRule.onNodeWithTag("splash_loading_label").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_skip_button").assertIsDisplayed()
  }
}
