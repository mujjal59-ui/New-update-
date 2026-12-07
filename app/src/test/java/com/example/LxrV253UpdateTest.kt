package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaAiRepository
import com.example.ai.RiyaPersona
import com.example.builder.ApkBuildMode
import com.example.builder.AppBuilderProject
import com.example.builder.AppCategory
import com.example.builder.AutoErrorFixer
import com.example.builder.ProgrammingLanguage
import com.example.builder.TermuxBuildBridge
import com.example.data.LxrPersonalityMode
import com.example.data.Store
import com.example.data.VoiceGender
import com.example.service.LxrEdgeGlowAndPillOverlay
import com.example.service.RiyaService
import com.example.service.RiyaVoiceManager
import com.example.ui.AboutPage
import com.example.ui.LxrAppBuilderWorkspace
import com.example.video.AdvancedCharacterAnimator
import com.example.video.VideoProductionMode
import com.example.video.VideoScenePlan
import com.example.video.VideoStudioCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LxrV253UpdateTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun version253_andAll11Voices_stripTtsPerformanceTags_andPersonalityModesDistinct() {
    assertEquals(72, BuildConfig.VERSION_CODE)
    assertEquals("2.54.0", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.53.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.53.0"))

    // 1. All 11 Google Voices including Kore, Zephyr, Callirrhoe, Despina
    assertEquals(11, Store.VOICE_OPTIONS.size)
    assertEquals(11, VideoStudioCatalog.GOOGLE_VOICES.size)
    listOf("Kore", "Zephyr", "Callirrhoe", "Despina").forEach { id ->
      assertTrue("Missing voice $id in Store", Store.VOICE_OPTIONS.any { it.id == id && it.gender == VoiceGender.FEMALE })
      assertTrue("Missing voice $id in VideoStudioCatalog", VideoStudioCatalog.GOOGLE_VOICES.any { it.id == id })
    }

    // 2. Bracket performance tags from Gemini TTS must never be spoken aloud
    val spoken =
      RiyaVoiceManager.validateAndNormalizeSpeechOutput(
        "[thoughtful] শোনো বস! [chuckles] আমি এল এক্স আর বলছি [warm-tone] সব ঠিক আছে।"
      )
    assertFalse("Bracket cue leaked into TTS output: $spoken", spoken.contains("thoughtful", ignoreCase = true))
    assertFalse("Bracket cue leaked into TTS output: $spoken", spoken.contains("chuckles", ignoreCase = true))
    assertFalse("Bracket cue leaked into TTS output: $spoken", spoken.contains("warm-tone", ignoreCase = true))
    assertTrue(spoken.contains("শোনো বস") && spoken.contains("সব ঠিক আছে"))

    // 3. Personality directives honor aiSpokenName & produce distinct modes
    val bossDir = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.BOSS, "উজ্জল", aiSpokenName = "NovaX", personalBio = "টেস্ট")
    val friendDir = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.FRIEND, "উজ্জল", aiSpokenName = "NovaX", personalBio = "টেস্ট")
    assertTrue(bossDir.contains("BOSS MODE"))
    assertTrue(bossDir.contains("NovaX"))
    assertTrue(friendDir.contains("FRIEND MODE"))
    assertTrue(friendDir.contains("NovaX"))
  }

  @Test
  fun serviceAndAiGuards_preventCrashWhenColdStartedOrWithoutFirebaseApp() = kotlinx.coroutines.runBlocking {
    // RiyaService cold syncCameraState never crashes in headless/Robolectric context
    RiyaService.syncCameraState(ctx)

    // RiyaAiRepository model chain honors Thinking toggle and Extra Critical models cleanly
    Store.setThinkingModeEnabled(ctx, true)
    val repo = RiyaAiRepository()
    assertEquals(Store.DEFAULT_CODE_MODEL, repo.resolveActiveModelChain(ctx, preferFastLowNet = false).first())

    // Direct creator & capabilities routes still respond cleanly even without FirebaseApp initialized
    var creatorReply = ""
    repo.streamAssistantReply("তোমার নির্মাতা কে?", "", true, context = ctx).collect { creatorReply = it }
    assertTrue(creatorReply.contains("মোঃ উজ্জল হোসেন"))

    // General cloud prompt without FirebaseApp initialized fails fast with clear IllegalStateException rather than native/internal crash
    var caughtMissingFirebase = false
    try {
      repo.streamAssistantReply("হ্যালো", "", false, context = ctx).collect { }
    } catch (e: IllegalStateException) {
      caughtMissingFirebase = e.message?.contains("FirebaseApp") == true
    }
    assertTrue(caughtMissingFirebase)
  }

  @Test
  fun termuxBridge_guardsMissingApkDirHandlesExit130_andAutoErrorFixerRepairsExit130() {
    val sampleProject =
      AppBuilderProject(
        id = "proj_test_253",
        name = "Test App 253",
        packageName = "com.lxr.test253",
        category = AppCategory.CALCULATOR,
        language = ProgrammingLanguage.KOTLIN_COMPOSE,
        buildMode = ApkBuildMode.DEBUG,
        files = mapOf("gradle.properties" to "org.gradle.jvmargs=-Xmx1024m\nandroid.useAndroidX=true\n"),
      )

    val script = TermuxBuildBridge.generateTermuxBuildScript(sampleProject)
    assertTrue(script.contains("trap handle_interrupt INT TERM"))
    assertTrue(script.contains("[ -d \"app/build/outputs/apk\" ]"))
    assertTrue(script.contains("--max-workers=2"))

    val (diag, repaired) =
      AutoErrorFixer.diagnoseAndRepair(
        project = sampleProject,
        errorLog = "ERROR: Build failed with exit code 130 (SIGINT killed Gradle)",
        previousSignature = null,
        attemptCount = 1,
      )
    assertTrue(diag.autoFixApplied)
    assertTrue(diag.rootCauseBn.contains("Exit 130"))
    val patchedProps = repaired["gradle.properties"].orEmpty()
    assertTrue(patchedProps.contains("-Xmx640m"))
    assertTrue(patchedProps.contains("org.gradle.workers.max=2"))
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun cinemaRenderer_andAboutPage253_renderCleanly() {
    val realFootageScene =
      VideoScenePlan(
        index = 1,
        title = "City Rain",
        narrationText = "শহরের রাস্তায় সন্ধ্যা নামছে ধীরে ধীরে।",
        dialogueLine = "",
        characterName = "",
        voiceId = "Aoede",
        emotionalTone = "Calm",
        visualPrompt = "City street dusk rain",
        themeKeyword = "drama",
        visualSource = com.example.video.VisualSourceKind.FREE_STOCK_OPEN_MEDIA,
        effectTag = "cinematic",
        overlayHeadline = "Evening City",
        durationSec = 5f,
        productionMode = VideoProductionMode.REAL_FOOTAGE,
      )
    val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    AdvancedCharacterAnimator.drawAnimatedSceneToCanvas(
      context = ctx,
      canvas = canvas,
      scene = realFootageScene,
      width = 640,
      height = 360,
      framePhase = 0.35f,
      globalTimeSec = 1.2f,
      mouthOpen = 0.2f,
      showSubtitles = true,
    )
    assertFalse(bmp.isRecycled)

    // Overlay palette intact
    assertEquals(8, LxrEdgeGlowAndPillOverlay.EDGE_GLOW_PALETTE.size)

    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.onNodeWithText("Version\n2.54.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("What this app can do, A to Z").assertIsDisplayed()
  }
}
