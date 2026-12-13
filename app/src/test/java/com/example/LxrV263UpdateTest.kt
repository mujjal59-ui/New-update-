package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.ActivationClassification
import com.example.service.LockVaultManager
import com.example.service.LxrAppDiscoveryEngine
import com.example.service.LxrCognitiveBrain
import com.example.service.OAuthTokenStore
import com.example.service.RiyaAccessibilityService
import com.example.service.RiyaVoiceManager
import com.example.service.VideoToSeoHandoff
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.ThumbnailsStudioTabContent
import com.example.video.DurationPreset
import com.example.video.ProductionSettings
import com.example.video.ThumbnailEngineChoice
import com.example.video.ThumbnailExportFormat
import com.example.video.ThumbnailGeneratorEngine
import com.example.video.ThumbnailStylePreset
import com.example.video.VideoQualityGate
import com.example.video.VideoScriptAndMediaGenerator
import com.example.video.VideoType
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV263UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    runCatching {
      val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
      field.isAccessible = true
      (field.get(null) as? MutableMap<*, *>)?.clear()
    }
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_yt_oauth_tokens", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    OAuthTokenStore.clear(ctx)
    RiyaState.jarvisModeActive.value = false
    RiyaState.running.value = false
    RiyaState.isUiForeground = false
  }

  @After
  fun tearDown() {
    OAuthTokenStore.clear(ctx)
    Store.clear(ctx)
  }

  @Test
  fun version263_inPlaceMetadata_andFullBleedAboutPageWithoutTopHeaderBar() {
    assertTrue(BuildConfig.VERSION_CODE >= 81)
    assertTrue(BuildConfig.VERSION_NAME.startsWith("2.6"))
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.63.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.63.0"))

    val backPressed = AtomicBoolean(false)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = { backPressed.set(true) }, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("about_page_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_poster_image").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_back_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_version_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("Version\n${BuildConfig.VERSION_NAME}").assertIsDisplayed()
    // Unwanted black top bar ("About L.X.R" / "v2.63.0") MUST NOT exist above the poster
    assertTrue(composeTestRule.onAllNodesWithText("About L.X.R").fetchSemanticsNodes().isEmpty())

    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_back_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(backPressed.get())
  }

  @Test
  fun facebookPostSettingsClickGuard_rejectsAllBlacklistedRows_andSelectsStrictTopRightShare() {
    val candidates = listOf(
      RiyaAccessibilityService.Companion.ClickTextCandidate(
        label = "Share to story",
        rowContextText = "Share to story Story privacy is set to Public.",
        bounds = Rect(120, 720, 960, 840),
        isExactMatch = false,
      ),
      RiyaAccessibilityService.Companion.ClickTextCandidate(
        label = "Share to groups",
        rowContextText = "Share to groups You can now automatically share to relevant groups.",
        bounds = Rect(120, 880, 960, 1000),
        isExactMatch = false,
      ),
      RiyaAccessibilityService.Companion.ClickTextCandidate(
        label = "SHARE",
        rowContextText = "Post settings SHARE",
        bounds = Rect(840, 110, 1040, 210),
        isExactMatch = true,
      ),
    )

    val pickedIdx = RiyaAccessibilityService.selectBestClickCandidateIndex(
      candidates = candidates,
      query = "Share",
      packageName = "com.facebook.katana",
      hasPostSettingsHeader = true,
      screenW = 1080,
      screenH = 2400,
    )
    assertEquals(2, pickedIdx)

    // Even if SHARE is absent, MUST NOT click "Share to story" or "Share to groups"
    val onlyBlacklistedIdx = RiyaAccessibilityService.selectBestClickCandidateIndex(
      candidates = candidates.subList(0, 2),
      query = "Share",
      packageName = "com.facebook.katana",
      hasPostSettingsHeader = true,
      screenW = 1080,
      screenH = 2400,
    )
    assertEquals(-1, onlyBlacklistedIdx)

    assertTrue(RiyaAccessibilityService.isBlacklistedFacebookPostSettingsRow("Story privacy is set to Public."))
    assertTrue(RiyaAccessibilityService.isBlacklistedFacebookPostSettingsRow("Automatically share to relevant groups."))
  }

  @Test
  fun youtubeSecondSongSwitcher_skipsAdsMiniplayerAndPreviousSong() {
    val candidates = listOf(
      RiyaAccessibilityService.Companion.YoutubeVideoCandidate(
        index = 0,
        description = "Sponsored Amazing Deal 1 minute 10 seconds Play video",
        bounds = Rect(20, 240, 1060, 520),
      ),
      RiyaAccessibilityService.Companion.YoutubeVideoCandidate(
        index = 1,
        description = "Amar Sonar Bangla Official Song 4 minutes 20 seconds Play video",
        bounds = Rect(20, 540, 1060, 860),
      ),
      RiyaAccessibilityService.Companion.YoutubeVideoCandidate(
        index = 2,
        description = "Kesariya Tera Ishq Hai Piya Arijit Singh 4 minutes 28 seconds Play video",
        bounds = Rect(20, 880, 1060, 1200),
      ),
      RiyaAccessibilityService.Companion.YoutubeVideoCandidate(
        index = 3,
        description = "Kesariya Miniplayer 4 minutes 28 seconds Play video",
        bounds = Rect(0, 2120, 1080, 2280),
      ),
    )

    val pickedSecondSong = RiyaAccessibilityService.selectBestYoutubeVideoIndex(
      candidates = candidates,
      query = "Kesariya Arijit Singh",
      excludeTitle = "Amar Sonar Bangla",
      screenH = 2400,
    )
    assertEquals(2, pickedSecondSong)
  }

  @Test
  fun thumbnailStudio_generates1280x720Concepts_withPrompts(): Unit = runBlocking {
    val batch = ThumbnailGeneratorEngine.generateThreeThumbnails(
      context = ctx,
      topicOrTitle = "গ্রামের সকাল ও মা-ছেলের গল্প",
      stylePreset = ThumbnailStylePreset.ANIMATED_3D,
      engineChoice = ThumbnailEngineChoice.LOCAL_STUDIO_COMPOSER,
      exportFormat = ThumbnailExportFormat.JPEG,
      videoType = VideoType.ANIMATION_3D_STYLE,
    )
    assertTrue(batch.succeeded)
    assertEquals(3, batch.concepts.size)
    batch.concepts.forEach { concept ->
      assertEquals(1280, concept.width)
      assertEquals(720, concept.height)
      assertTrue(concept.youtubeCompliant)
      assertTrue(concept.visualPrompt.isNotBlank())
    }
  }

  @Test
  fun thumbnailStudio_cardExposesCopyAndSharePromptButtons() {
    val concept = com.example.video.ThumbnailConceptResult(
      id = "thumb_v263_a",
      conceptTag = "A",
      style = ThumbnailStylePreset.ANIMATED_3D,
      headlineBn = "গ্রামের সুন্দর সকাল",
      visualPrompt = "3D animated warm morning park scene with mother and son smiling",
      filePath = ctx.cacheDir.resolve("nonexistent_preview.jpg").absolutePath,
      width = 1280,
      height = 720,
      fileSizeBytes = 148 * 1024L,
      format = ThumbnailExportFormat.JPEG,
      engineUsedLabel = "Local Studio Composer (1280×720)",
      youtubeCompliant = true,
    )
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          com.example.ui.ThumbnailConceptCard(concept = concept, onRegenerate = {})
          ThumbnailsStudioTabContent(
            handoff = VideoToSeoHandoff(
              projectTitle = "গ্রামের সকাল ও মা-ছেলের গল্প",
              scriptSummary = "মা ও ছেলে পার্কে হাঁটছে",
              actualDurationSec = 30,
              aspectRatioLabel = "16:9",
              sceneHeadlines = listOf("মা ও ছেলে", "পার্কের হাঁটা", "আনন্দময় সকাল"),
              mp4Path = "",
              publicFolderLabel = "Download/LxR/Videos",
              createdAtDhaka = "2026-12-12 10:00",
            )
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("thumb_copy_prompt_A").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("thumb_share_prompt_A").assertIsDisplayed()
    composeTestRule.onNodeWithTag("thumb_generate_3_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun videoEngineAndQualityGate_generateCleanMultiSceneFrames(): Unit = runBlocking {
    val blueprint = VideoScriptAndMediaGenerator.generateTopicAndScript(
      context = ctx,
      prompt = "মা আর ছোট ছেলে সুন্দর পার্কে হাঁটছে এবং কথা বলছে",
      videoType = VideoType.ANIMATION_3D_STYLE,
      customTypeLabel = "",
      durationPreset = DurationPreset.SHORT_15_60S,
      customDurationSec = 30,
      settings = ProductionSettings(),
      allowNetworkCloudTry = false,
    )
    assertTrue(blueprint.scenes.size >= 4)

    // Render 3 dynamic synthetic frames with real pixel buffer writes so Robolectric audits genuine motion
    val frames = (0 until 3).map { idx ->
      val bmp = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
      bmp.eraseColor(Color.rgb(34 + idx * 24, 92 + idx * 18, 48 + idx * 16))
      val fgColor = Color.rgb(240, 210 - idx * 35, 70 + idx * 30)
      val xStart = 20 + idx * 35
      for (y in 20 until 70) {
        for (x in xStart until (xStart + 36)) {
          bmp.setPixel(x, y, fgColor)
        }
      }
      bmp
    }
    val audit = VideoQualityGate.auditBitmapSequence(frames)
    frames.forEach { it.recycle() }
    assertFalse(audit.blackOrCorruptDetected)
    assertFalse(audit.checkerboardDetected)
    assertTrue(audit.averageDeltaPercent > 1.0f)
  }

  @Test
  fun lockGuard_cognitiveBrainVoice_and291AppCatalogRemainIntact() {
    // Bottom edge upward swipe guard prevents accidental lockscreen re-trigger
    assertTrue(LockVaultManager.shouldBlockBottomEdgeSwipe(isUnlocked = true, inHomeOrExitTransition = false, startY = 2200f, endY = 1200f, screenHeight = 2400f))
    assertTrue(LockVaultManager.shouldBlockBottomEdgeSwipe(isUnlocked = true, inHomeOrExitTransition = true, startY = 1600f, endY = 1500f, screenHeight = 2400f))

    // First-ever tap greeting vs 0ms return tap + mid-speech recovery hint
    Store.setCompletedFirstEverVoiceGreeting(ctx, false)
    val firstOpening = LxrCognitiveBrain.classifyActivationAndOpening(ctx)
    assertEquals(ActivationClassification.FIRST_EVER_ACTIVATION, firstOpening.classification)
    assertTrue(firstOpening.shouldSpeakOpeningGreeting)

    Store.setCompletedFirstEverVoiceGreeting(ctx, true)
    val returnOpening = LxrCognitiveBrain.classifyActivationAndOpening(ctx)
    assertFalse(returnOpening.shouldSpeakOpeningGreeting)
    assertTrue(returnOpening.silentMicReadyImmediately)

    Store.setLastInterruptedSpeech(ctx, "বস আমি তোমার ইউটিউব চ্যানেলের অ্যানালিটিক্স তৈরি করছিলাম")
    val recovery = LxrCognitiveBrain.buildInterruptedSpeechRecoveryHintBn(ctx)
    assertTrue(recovery.contains("ইউটিউব চ্যানেলের অ্যানালিটিক্স"))

    // Voice tag stripping + JARVIS deep pitch
    val cleanSpeech = RiyaVoiceManager.validateAndNormalizeSpeechOutput("[whispering] বস প্রস্তুত আছি।")
    assertFalse(cleanSpeech.contains("whispering", ignoreCase = true))
    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    assertTrue(Store.effectiveVoicePitch(ctx) < 1.0f)

    // 291+ App catalog check
    assertTrue(LxrAppDiscoveryEngine.recognizedAppCount() >= 291)
  }
}
