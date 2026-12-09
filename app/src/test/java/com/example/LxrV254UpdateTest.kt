package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.Store
import com.example.service.ChannelAccessMode
import com.example.service.LxrAppDiscoveryEngine
import com.example.service.LxrYoutubeChannelEngine
import com.example.service.MonitorRunState
import com.example.service.OAuthTokenStore
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.ProfileAndPersonalityPage
import com.example.ui.SeoStudioScreen
import com.example.video.CameraMovement22
import com.example.video.FetchedStockClip
import com.example.video.PipelineRunStatus
import com.example.video.StudioMediaLibrary
import com.example.video.ThumbnailEngineChoice
import com.example.video.ThumbnailExportFormat
import com.example.video.ThumbnailGeneratorEngine
import com.example.video.ThumbnailStylePreset
import com.example.video.VideoProductionMode
import com.example.video.VideoQualityGate
import com.example.video.VideoScenePlan
import com.example.video.VideoStudioViewModel
import com.example.video.VideoType
import com.example.video.VisualSourceKind
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h914dp-xhdpi")
class LxrV254UpdateTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Application

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_yt_oauth_tokens", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_yt_channel_monitor", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun version254_preservesV247AndV253Capabilities_andUpdatesAboutPage() {
    assertEquals(75, BuildConfig.VERSION_CODE)
    assertEquals("2.57.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.54.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.54.0"))
    assertEquals(11, Store.VOICE_OPTIONS.size)

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.onNodeWithText("Version\n2.57.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Thumbnail Studio (1280×720 A/B/C)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("LxR YouTube Channel & Inbox").performScrollTo().assertIsDisplayed()
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun videoPipeline_disablesAutoBundledCutouts_detectsCheckerboard_andCompletesBengaliDemo() = runBlocking {
    // 1. Auto-bundled sprite cutouts must NOT be injected unless user explicitly chooses them
    val noAutoMatch = StudioMediaLibrary.matchAssetsForScene(
      context = ctx,
      prompt = "girl happy cartoon",
      sceneText = "মায়া হাসছে",
      videoType = VideoType.ANIMATION_3D_STYLE,
      sceneIndex = 1,
      selectedBundledFiles = emptyList(),
      userMediaItems = emptyList(),
      allowAutoBundledFallback = false,
    )
    assertEquals(null, noAutoMatch.first)
    assertEquals(null, noAutoMatch.second)

    // 2. Explicit selection MUST work cleanly when user picks it
    val bundled = StudioMediaLibrary.listBundledAssets(ctx)
    assertTrue(bundled.isNotEmpty())
    val manualPick = bundled.first().fileName
    val explicitMatch = StudioMediaLibrary.matchAssetsForScene(
      context = ctx,
      prompt = "girl happy cartoon",
      sceneText = "মায়া হাসছে",
      videoType = VideoType.ANIMATION_3D_STYLE,
      sceneIndex = 1,
      selectedBundledFiles = listOf(manualPick),
      userMediaItems = emptyList(),
      allowAutoBundledFallback = false,
    )
    assertTrue(explicitMatch.first?.fileName == manualPick || explicitMatch.second?.fileName == manualPick)

    // 3. Checkerboard transparency artifact detector catches fake checkerboard grids
    val checkerBmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
    val checkerCanvas = Canvas(checkerBmp)
    val p1 = Paint().apply { color = Color.rgb(240, 240, 240) }
    val p2 = Paint().apply { color = Color.rgb(200, 200, 200) }
    val cell = 32
    for (y in 0 until 360 step cell) {
      for (x in 0 until 640 step cell) {
        val paint = if (((x / cell) + (y / cell)) % 2 == 0) p1 else p2
        checkerCanvas.drawRect(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat(), paint)
      }
    }
    assertTrue(VideoQualityGate.hasCheckerboardArtifact(checkerBmp))
    checkerBmp.recycle()

    // 4. Stock media fetcher carries explicit license metadata
    val stockMeta = FetchedStockClip(
      sourceName = "Pexels",
      mediaUrl = "https://www.pexels.com/video/1/",
      localFilePath = "",
      isVideo = true,
      attribution = "Pexels Free Contributor",
      license = "Pexels Free License",
      commercialUseAllowed = true,
      redistributionAllowed = false,
      attributionRequired = false,
    )
    assertTrue(stockMeta.commercialUseAllowed)
    assertFalse(stockMeta.attributionRequired)

    // 5. Execute benchmark demo video synchronously
    val vm = VideoStudioViewModel(ctx)
    vm.updatePrompt("একটি প্রফেশনাল বাংলা 3D কার্টুন গল্প: মায়া ও রাফি পার্কে হাঁটছে এবং কথা বলছে")
    vm.selectVideoType(VideoType.ANIMATION_3D_STYLE)
    vm.updateCustomDurationSeconds(16)
    vm.runPipelineSynchronouslyForTest(allowNetworkCloudTry = false)

    val st = vm.uiState.value
    assertEquals(PipelineRunStatus.COMPLETED, st.progress.status)
    val proj = st.activeProject!!
    assertTrue(proj.scenes.size >= 4)
    assertTrue("Auto bundled sprites must remain empty", proj.scenes.all { it.matchedAssetFile.isBlank() && !it.explicitlySelectedAsset })
    assertTrue(File(proj.artifacts.subtitleSrtPath).exists())
    assertTrue(File(proj.artifacts.voiceWavPath).exists())
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun thumbnailStudio_generates3Concepts_1280x720_under2Mb_andFailsHonestlyWithoutFirebaseApp() = runBlocking {
    // 1. Local Studio Composer builds 3 concepts (A/B/C), exact 1280x720, <= 2MB
    val batch = ThumbnailGeneratorEngine.generateThreeThumbnails(
      context = ctx,
      topicOrTitle = "বাংলা ৩ডি কার্টুন গল্প",
      stylePreset = ThumbnailStylePreset.ANIMATED_3D,
      engineChoice = ThumbnailEngineChoice.LOCAL_STUDIO_COMPOSER,
      exportFormat = ThumbnailExportFormat.JPEG,
    )
    assertTrue(batch.succeeded)
    assertEquals(3, batch.concepts.size)
    val hooks = batch.concepts.map { it.headlineBn }.toSet()
    assertEquals(3, hooks.size)
    batch.concepts.forEach { concept ->
      assertEquals(1280, concept.width)
      assertEquals(720, concept.height)
      assertTrue(concept.fileSizeBytes in 1000L..ThumbnailGeneratorEngine.MAX_YOUTUBE_BYTES)
      assertTrue(concept.youtubeCompliant)
      assertNotEquals("বাংলা ৩ডি কার্টুন গল্প", concept.headlineBn)
      val f = File(concept.filePath)
      assertTrue(f.exists())
      val decoded = BitmapFactory.decodeFile(f.absolutePath)
      assertEquals(1280, decoded.width)
      assertEquals(720, decoded.height)
      decoded.recycle()
    }

    // 2. Firebase AI Logic option MUST fail honestly when FirebaseApp is not configured (no silent fallback)
    val fbOutcome = ThumbnailGeneratorEngine.generateThreeThumbnails(
      context = ctx,
      topicOrTitle = "AI Thumbnail Test",
      engineChoice = ThumbnailEngineChoice.FIREBASE_AI_IMAGEN,
    )
    assertFalse(fbOutcome.succeeded)
    assertTrue(fbOutcome.concepts.isEmpty())
    assertTrue(!fbOutcome.errorMessageBn.isNullOrBlank())
  }

  @Test
  fun youtubeChannelEngine_parsesUrlsRssPkce_gatesConfirmation_andPersistsMonitor() = runBlocking {
    // 1. URL / Handle parser
    val p1 = LxrYoutubeChannelEngine.parseYoutubeChannelUrl("https://www.youtube.com/@LxrCreatorBD")
    assertEquals("LxrCreatorBD", p1.handle)
    val p2 = LxrYoutubeChannelEngine.parseYoutubeChannelUrl("https://youtube.com/channel/UC1234567890123456789012")
    assertEquals("UC1234567890123456789012", p2.channelId)
    val p3 = LxrYoutubeChannelEngine.parseYoutubeChannelUrl("@banglatech")
    assertEquals("banglatech", p3.handle)

    // 2. Atom RSS feed parser
    val sampleXml = """
      <feed>
        <entry>
          <yt:videoId>dQw4w9WgXcQ</yt:videoId>
          <title>Bangla 3D Demo</title>
          <published>2026-12-01T10:00:00+00:00</published>
        </entry>
      </feed>
    """.trimIndent()
    val feedVideos = LxrYoutubeChannelEngine.parseYoutubeAtomFeed(sampleXml)
    assertEquals(1, feedVideos.size)
    assertEquals("dQw4w9WgXcQ", feedVideos.first().videoId)

    // 3. PKCE S256 & OAuth redirect URI / least-privilege scopes
    val verifier = LxrYoutubeChannelEngine.generatePkceVerifier()
    val challenge1 = LxrYoutubeChannelEngine.computeS256CodeChallenge(verifier)
    val challenge2 = LxrYoutubeChannelEngine.computeS256CodeChallenge(verifier)
    assertEquals(challenge1, challenge2)
    assertTrue(challenge1.length >= 32)

    Store.setGoogleOAuthClientId(ctx, "1234567890-testclient.apps.googleusercontent.com")
    val urlRes = LxrYoutubeChannelEngine.buildOAuthAuthorizationUrl(ctx)
    assertTrue(urlRes.isSuccess)
    val authUrl = urlRes.getOrThrow()
    assertTrue(authUrl.contains("com.aistudio.riyaai.krmxvp%3A%2Foauth2redirect"))
    assertTrue(authUrl.contains("code_challenge_method=S256"))
    assertTrue(authUrl.contains("youtube.readonly"))

    // 4. Upload & Reply MUST reject unconfirmed actions
    val dummyMp4 = File(ctx.filesDir, "dummy.mp4").apply { writeBytes(ByteArray(2048) { 1 }) }
    val unconfirmedUpload = LxrYoutubeChannelEngine.uploadVideoResumable(
      context = ctx,
      mp4File = dummyMp4,
      title = "Test",
      description = "Desc",
      tags = emptyList(),
      privacyStatus = "private",
      confirmedByUser = false,
    )
    assertFalse(unconfirmedUpload.succeeded)
    assertTrue(unconfirmedUpload.messageBn.contains("কনফার্মেশন"))

    val unconfirmedReply = LxrYoutubeChannelEngine.replyToComment(
      context = ctx,
      parentCommentId = "Ugx123",
      replyText = "Thanks!",
      confirmedByUser = false,
    )
    assertFalse(unconfirmedReply.succeeded)

    // 5. Monitor Start / Pause / Stop persistence
    val started = LxrYoutubeChannelEngine.configureChannelMonitor(
      ctx,
      LxrYoutubeChannelEngine.loadMonitorConfig(ctx).copy(enabled = true, runState = MonitorRunState.RUNNING, intervalMinutes = 15),
    )
    assertEquals(MonitorRunState.RUNNING, started.runState)
    val paused = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, started.copy(runState = MonitorRunState.PAUSED))
    assertEquals(MonitorRunState.PAUSED, paused.runState)
    val stopped = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, paused.copy(enabled = false))
    assertEquals(MonitorRunState.STOPPED, stopped.runState)
    assertEquals(ChannelAccessMode.PUBLIC_URL_ANALYSIS, OAuthTokenStore.getStatus(ctx).accessMode)
  }

  @Test
  fun seoStudioTabs_removeNotConfiguredChips_andProfileWakeButtonClean() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        SeoStudioScreen(back = {}, onNavigate = {})
      }
    }
    composeTestRule.onNodeWithTag("seo_provider_registry_strip").assertDoesNotExist()
    composeTestRule.onNodeWithTag("seo_tab_seo").assertIsDisplayed()
    composeTestRule.onNodeWithTag("seo_tab_thumbnails").assertIsDisplayed()
    composeTestRule.onNodeWithTag("seo_tab_channel").assertIsDisplayed()
    composeTestRule.onNodeWithTag("seo_topic_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("seo_generate_btn").assertIsDisplayed()

    composeTestRule.onNodeWithTag("seo_tab_thumbnails").performClick()
    composeTestRule.onNodeWithTag("thumbnails_studio_tab_content").assertIsDisplayed()
    composeTestRule.onNodeWithTag("thumb_generate_3_btn").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("seo_tab_channel").performClick()
    composeTestRule.onNodeWithTag("youtube_channel_tab_content").assertIsDisplayed()
    composeTestRule.onNodeWithTag("channel_access_mode_badge").assertIsDisplayed()
  }

  @Test
  fun wakeTrainerButton_andExpandedAppDiscoveryAliasesWork() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        ProfileAndPersonalityPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.onAllNodes(hasScrollAction()).onFirst()
      .performScrollToNode(hasTestTag("wake_trainer_sample_btn"))
    composeTestRule.onNodeWithTag("wake_trainer_sample_btn").assertIsDisplayed()
    composeTestRule.onNodeWithText("স্যাম্পল (0/5)").assertIsDisplayed()

    val threadsTerms = LxrAppDiscoveryEngine.expandSearchTerms("থ্রেডস খোলো")
    assertTrue(threadsTerms.contains("threads"))
    val canvaTerms = LxrAppDiscoveryEngine.expandSearchTerms("ক্যানভা অ্যাপ")
    assertTrue(canvaTerms.contains("canva"))
  }
}
