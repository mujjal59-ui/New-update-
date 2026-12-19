package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.builder.AppBuilderProject
import com.example.builder.LxrAppCodeSecurityAnalyzer
import com.example.service.DownloadFileBucket
import com.example.service.DownloadOrganizeOptions
import com.example.service.LxrApiAuthType
import com.example.service.LxrArchitectureTier
import com.example.service.LxrCapabilityInspector
import com.example.service.LxrDownloadFileOrganizer
import com.example.service.LxrParallelToolPlanner
import com.example.service.LxrPublicApiBrainRegistry
import com.example.service.LxrResearchEngine
import com.example.service.LxrUniversalApiClient
import com.example.service.YoutubeSeoPackage
import com.example.video.AdvancedCharacterAnimator
import com.example.video.CameraMovement22
import com.example.video.OpenMontageFrameworkBridge
import com.example.video.ProductionSettings
import com.example.video.VideoCreationInputMode
import com.example.video.VideoProject
import com.example.video.VideoScenePlan
import com.example.video.VisualSourceKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LxrContinuousUpdateTest {

  private fun appContext(): Application = ApplicationProvider.getApplicationContext()

  @Test
  fun publicApiBrain_hasExactly51Categories_withUniqueIdsAndFreePriority() {
    val categories = LxrPublicApiBrainRegistry.ALL_51_CATEGORIES
    assertEquals(51, categories.size)
    assertEquals((1..51).toList(), categories.map { it.index })
    assertEquals(51, categories.map { it.id }.distinct().size)
    assertEquals(4, LxrArchitectureTier.entries.size)

    val (weatherCat, weatherApis) = LxrPublicApiBrainRegistry.selectRelevantApis("Dhaka weather forecast today")
    assertEquals("weather", weatherCat.id)
    assertTrue(weatherApis.isNotEmpty())
    assertEquals(LxrApiAuthType.NONE, weatherApis.first().authType)

    val blankRes = LxrUniversalApiClient.executeQuery("   ")
    assertEquals("FAILED", blankRes.status)
  }

  @Test
  fun publicApiBrain_parsersDecodeRealJsonCleanly() {
    val weatherSummary = LxrUniversalApiClient.parseOpenMeteoJson(
      """{"current":{"temperature_2m":29.5,"relative_humidity_2m":68,"wind_speed_10m":11.2}}""",
      "Dhaka",
    )
    assertTrue(weatherSummary.contains("29.5"))
    assertTrue(weatherSummary.contains("Dhaka"))

    val fxSummary = LxrUniversalApiClient.parseFrankfurterJson(
      """{"base":"USD","date":"2026-12-04","rates":{"EUR":0.92,"GBP":0.79}}""",
    )
    assertTrue(fxSummary.contains("EUR=0.92"))

    val dictSummary = LxrUniversalApiClient.parseFreeDictionaryJson(
      """[{"word":"logic","phonetic":"/ˈlɒdʒɪk/","meanings":[{"definitions":[{"definition":"Reasoning conducted according to strict principles."}]}]}]""",
    )
    assertTrue(dictSummary.contains("logic"))

    val countrySummary = LxrUniversalApiClient.parseRestCountriesJson(
      """[{"name":{"common":"Bangladesh"},"capital":["Dhaka"],"region":"Asia","population":170000000}]""",
    )
    assertTrue(countrySummary.contains("Dhaka"))

    val repos = LxrUniversalApiClient.parseGitHubReposJson(
      """{"items":[{"full_name":"OpenMontageInc/OpenMontage","description":"Video framework","html_url":"https://github.com/OpenMontageInc/OpenMontage","stargazers_count":1200,"language":"Python","license":{"spdx_id":"MIT"}}]}""",
    )
    assertEquals(1, repos.size)
    assertEquals("MIT", repos.first().licenseName)
  }

  @Test
  fun downloadOrganizer_safelyMovesWithoutOverwriting_andReportsBlockedWhenMissing() {
    val ctx = appContext()
    assertEquals(DownloadFileBucket.PDF_DOCUMENTS, LxrDownloadFileOrganizer.classifyExtension("invoice.PDF"))
    assertEquals(DownloadFileBucket.APK_PACKAGES, LxrDownloadFileOrganizer.classifyExtension("app-release.aab"))

    val blocked = LxrDownloadFileOrganizer.organizeDownloads(
      ctx,
      DownloadOrganizeOptions(customRootDir = File(ctx.cacheDir, "does_not_exist_dir")),
    )
    assertEquals("BLOCKED", blocked.status)

    val tempDir = File(ctx.cacheDir, "dl_org_test_${System.currentTimeMillis()}").apply { mkdirs() }
    try {
      File(tempDir, "notes.pdf").writeText("pdf1")
      File(tempDir, "notes.txt").writeText("txt1")
      File(tempDir, "photo.jpg").writeText("img1")

      val preview = LxrDownloadFileOrganizer.organizeDownloads(
        ctx,
        DownloadOrganizeOptions(dryRun = true, onlyPdf = true, customRootDir = tempDir),
      )
      assertEquals("PASS", preview.status)
      assertEquals(1, preview.matchedTargetFilesCount)
      assertTrue(File(tempDir, "notes.pdf").exists())

      val pdfMove = LxrDownloadFileOrganizer.organizeDownloads(
        ctx,
        DownloadOrganizeOptions(dryRun = false, onlyPdf = true, customRootDir = tempDir),
      )
      assertEquals("PASS", pdfMove.status)
      assertEquals(1, pdfMove.movedFilesCount)
      assertFalse(File(tempDir, "notes.pdf").exists())
      assertTrue(File(tempDir, "LxR_Organized/PDF_Documents/notes.pdf").exists())

      // Re-add duplicate notes.pdf and organize remaining files -> must create _v2 instead of overwriting!
      File(tempDir, "notes.pdf").writeText("pdf2")
      val fullMove = LxrDownloadFileOrganizer.organizeDownloads(
        ctx,
        DownloadOrganizeOptions(dryRun = false, onlyPdf = false, customRootDir = tempDir),
      )
      assertEquals("PASS", fullMove.status)
      assertEquals(3, fullMove.movedFilesCount)
      assertTrue(File(tempDir, "LxR_Organized/PDF_Documents/notes_v2.pdf").exists())
      assertEquals("pdf1", File(tempDir, "LxR_Organized/PDF_Documents/notes.pdf").readText())
      assertTrue(File(tempDir, "LxR_Organized/Documents/notes.txt").exists())
      assertTrue(File(tempDir, "LxR_Organized/Images/photo.jpg").exists())
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun appCodeSecurityAnalyzer_scoresCleanProject100_andFlagsSecretsOrSyntaxErrors() {
    val cleanProject = AppBuilderProject(
      name = "Clean App",
      files = mapOf(
        "app/build.gradle.kts" to "android {\n  namespace = \"com.demo\"\n  defaultConfig { applicationId = \"com.demo\" }\n}",
        "app/src/main/AndroidManifest.xml" to "<manifest><application android:label=\"Clean\"></application></manifest>",
        "app/src/main/java/com/demo/MainActivity.kt" to "package com.demo\nclass MainActivity {\n  fun hello() = Unit\n}",
      ),
    )
    val cleanReport = LxrAppCodeSecurityAnalyzer.auditProject(cleanProject)
    assertEquals(100, cleanReport.score)
    assertTrue(cleanReport.playStoreBundleReady)
    assertTrue(cleanReport.findings.isEmpty())

    val riskyProject = cleanProject.copy(
      files = cleanProject.files + (
        "app/src/main/java/com/demo/Secrets.kt" to "class Secrets { val token = \"ghp_1234567890abcdef1234567890abcdef\" "
      ),
    )
    val riskyReport = LxrAppCodeSecurityAnalyzer.auditProject(riskyProject)
    assertTrue(riskyReport.score < 70)
    assertTrue(riskyReport.findings.any { it.severity == "HIGH" })
  }

  @Test
  fun videoStudio_supports22CameraMovements_consistency_andOpenMontageSkills() {
    assertEquals(22, CameraMovement22.entries.size)
    assertEquals((1..22).toList(), CameraMovement22.entries.map { it.index })
    assertEquals(3, VideoCreationInputMode.entries.size)

    val skills = OpenMontageFrameworkBridge.buildSkillsBundle()
    assertTrue(skills.containsKey("skills/still_to_film.md"))
    assertTrue(skills.containsKey("skills/shot_director.md"))

    val sampleScene = VideoScenePlan(
      index = 0,
      title = "Opening Shot",
      narrationText = "গল্পের শুরু",
      dialogueLine = "চলুন শুরু করি",
      characterName = "রাফি",
      voiceId = "Aoede",
      emotionalTone = "Warm",
      visualPrompt = "Village sunrise cinematic view",
      themeKeyword = "sunrise",
      visualSource = VisualSourceKind.DEPTH_3D_STYLE,
      effectTag = "Dolly In",
      overlayHeadline = "গল্পের সূচনা",
      durationSec = 5f,
      cameraMovement22 = CameraMovement22.DOLLY_IN,
      characterConsistencyToken = "CAST_SEED_RAFI_99",
    )
    val project = VideoProject(
      id = "vid1",
      slug = "vid1",
      title = "Test Film",
      prompt = "Test cinematic film",
      scenes = listOf(sampleScene),
      settings = ProductionSettings(
        cameraMovement22 = CameraMovement22.DOLLY_IN,
        creationInputMode = VideoCreationInputMode.IMAGE_TO_VIDEO,
        characterConsistencyToken = "CAST_SEED_RAFI_99",
      ),
    )
    val yaml = OpenMontageFrameworkBridge.buildPipelineYaml(project)
    assertTrue(yaml.contains("camera_movement_22: \"DOLLY_IN\""))
    assertTrue(yaml.contains("creation_input_mode: \"I2V\""))
    assertTrue(yaml.contains("character_consistency_token: \"CAST_SEED_RAFI_99\""))

    val bmpA = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
    val bmpB = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
    AdvancedCharacterAnimator.drawAnimatedSceneToCanvas(
      context = appContext(),
      canvas = Canvas(bmpA),
      scene = sampleScene,
      width = 160,
      height = 90,
      framePhase = 0.05f,
      globalTimeSec = 0.25f,
      mouthOpen = 0.2f,
      showSubtitles = false,
    )
    AdvancedCharacterAnimator.drawAnimatedSceneToCanvas(
      context = appContext(),
      canvas = Canvas(bmpB),
      scene = sampleScene,
      width = 160,
      height = 90,
      framePhase = 0.85f,
      globalTimeSec = 4.25f,
      mouthOpen = 0.7f,
      showSubtitles = false,
    )
    val hasDiff = (0 until 160 step 10).any { x ->
      (0 until 90 step 10).any { y -> bmpA.getPixel(x, y) != bmpB.getPixel(x, y) }
    }
    assertTrue("Expected camera zoom/motion pixel delta between frames", hasDiff)
    bmpA.recycle()
    bmpB.recycle()
  }

  @Test
  fun youtubeSeo_extractsVideoId_computesDeterministicScore_andGeneratesCompleteMarkdown() {
    assertEquals("dQw4w9WgXcQ", LxrResearchEngine.extractYoutubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s"))
    assertEquals("dQw4w9WgXcQ", LxrResearchEngine.extractYoutubeVideoId("https://youtu.be/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", LxrResearchEngine.extractYoutubeVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", LxrResearchEngine.extractYoutubeVideoId("dQw4w9WgXcQ"))
    assertEquals("", LxrResearchEngine.extractYoutubeVideoId("https://example.com/not-youtube"))

    val weakPkg = YoutubeSeoPackage(
      topic = "Demo",
      languageLabel = "Bangla",
      titles = listOf("Hi"),
      keywords = listOf("demo"),
      hashtags = listOf("#demo"),
      description = "short",
      scriptHookBn = "hi",
      thumbnailTextIdea = "",
      checklist = emptyList(),
      sources = emptyList(),
      providerLabel = "Test",
      checkedAtDhaka = "2026-12-04",
    )
    val (weakScore, suggestions) = LxrResearchEngine.computeSeoQualityScore(weakPkg)
    assertTrue(weakScore < 50)
    assertTrue(suggestions.size >= 4)

    val fullPkg = LxrResearchEngine.generateYoutubeSeoPackage(
      context = appContext(),
      topic = "Kotlin Jetpack Compose Bangla Tutorial",
    )
    assertTrue(fullPkg.seoQualityScore >= 75)
    assertTrue(fullPkg.searchIntentBn.isNotBlank())
    assertTrue(fullPkg.competitorInsights.isNotEmpty())
    assertTrue(fullPkg.thumbnailPrompt.isNotBlank())
    assertTrue(fullPkg.chaptersTimeline.size >= 3)
    val md = fullPkg.toExportMarkdown()
    assertTrue(md.contains("SEO Quality Score:"))
    assertTrue(md.contains("## Thumbnail AI Design Prompt"))
    assertTrue(md.contains("## Chapters & Timestamps"))
  }

  @Test
  fun brainAndCapabilityWiring_exposesNewToolsAndPreservesCreatorIdentity() {
    val report = LxrCapabilityInspector.inspectLive(appContext())
    assertTrue(report.items.any { it.id == "public_api_brain_51" })
    assertTrue(report.items.any { it.id == "download_file_organizer" })
    assertTrue(report.summaryBn.contains("৫১-ক্যাটাগরি"))

    assertTrue(LxrParallelToolPlanner.isParallelSafeTool("query_public_api"))
    assertTrue(LxrParallelToolPlanner.isParallelSafeTool("organize_downloads_files"))
    assertTrue(LxrParallelToolPlanner.isParallelSafeTool("analyze_youtube_url_seo"))
    assertTrue(LxrParallelToolPlanner.isParallelSafeTool("search_github_open_source"))

    assertTrue(RiyaPersona.CREATOR_IDENTITY_BN.contains("মোঃ উজ্জল হোসেন"))
    assertTrue(RiyaPersona.CAPABILITIES_A_TO_Z_BN.contains("৫১-ক্যাটাগরি"))
    assertTrue(RiyaPersona.CAPABILITIES_A_TO_Z_BN.contains("২২টি ক্যামেরা মুভমেন্ট"))
  }
}
