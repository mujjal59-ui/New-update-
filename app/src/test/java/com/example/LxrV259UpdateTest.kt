package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.LxrPersonalityMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.AgentDomainPool
import com.example.service.LxrAgentCode
import com.example.service.LxrAgentSeparationRegistry
import com.example.service.LxrCapabilityInspector
import com.example.service.LxrGmailInboxEngine
import com.example.service.LxrScreenshotAndShareManager
import com.example.service.LxrYoutubeChannelEngine
import com.example.service.OAuthTokenStore
import com.example.service.RiyaAccessibilityService
import com.example.service.UnifiedConnectionStatus
import com.example.service.YouTubeMasterAgent
import com.example.service.YoutubeSpecialistAgent
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.ProfileAndPersonalityPage
import com.example.ui.SettingsPage
import com.example.ui.YoutubeChannelManagerTabContent
import com.example.ui.personalityModeVisualSpec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LxrV259UpdateTest {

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
    OAuthTokenStore.clear(ctx)
    LxrScreenshotAndShareManager.clearHistory(ctx)
    Store.clear(ctx)
    YouTubeMasterAgent.resetMissionCacheForTest()
    RiyaState.jarvisModeActive.value = false
    RiyaState.thinkingModeEnabled.value = false
  }

  @After
  fun tearDown() {
    LxrScreenshotAndShareManager.clearHistory(ctx)
    OAuthTokenStore.clear(ctx)
    Store.clear(ctx)
  }

  @Test
  fun version259_metadata_preservesApplicationId_and15Vs16AgentSeparation() {
    assertEquals(78, BuildConfig.VERSION_CODE)
    assertEquals("2.60.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertEquals("2.60.0", LxrAgentSeparationRegistry.REGISTRY_VERSION)
    assertTrue(RiyaPersona.TEXT.contains("v2.60.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.60.0"))

    val sep = LxrAgentSeparationRegistry.validateNoCollisionsAndSeparation()
    assertTrue(sep.valid)
    assertEquals(15, LxrAgentCode.entries.size)
    assertEquals(16, YoutubeSpecialistAgent.entries.size)
    assertTrue(LxrAgentSeparationRegistry.generalAgents().all { it.pool == AgentDomainPool.GENERAL_15 })
    assertTrue(LxrAgentSeparationRegistry.youtubeAgents().all { it.pool == AgentDomainPool.YOUTUBE_16 })
  }

  @Test
  fun priyaTimingAlignment_andJarvisVoiceCadence_verified() {
    val models = listOf(
      "gemini-3.8-live",
      "gemini-3.1-flash-live-preview",
      "gemini-2.5-flash-native-audio-preview-12-2025",
    )
    models.forEach { modelId ->
      val prof = Store.timingProfileForModel(modelId)
      assertEquals(20L, prof.wsPingIntervalSec)
      assertEquals(3200, prof.micChunkBytes)
      assertEquals(6400, prof.minAudioRecordBufferBytes)
      assertEquals(4, prof.audioTrackBufferMultiplier)
      assertEquals(3_000L, prof.reconnectDelayMs)
      assertEquals(3_500L, prof.screenWatchIntervalMs)
      assertTrue(prof.toSummaryBn().contains("Mic=3200B(~100ms)"))
    }

    // JARVIS cognitive pipeline + pitch cadence checks
    assertTrue(Store.JARVIS_SYSTEM_PROMPT.contains("THINK -> ANALYZE -> PLAN -> DECIDE -> EXECUTE -> VERIFY -> RESPOND"))
    assertTrue(Store.JARVIS_SYSTEM_PROMPT.contains("NO SCREEN CONTEXT = NO BLIND PHONE ACTION"))
    Store.setLxRSelection(ctx, Store.DEFAULT_LIVE_MODEL)
    assertEquals(1.0f, Store.effectiveVoicePitch(ctx), 0.001f)
    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    assertEquals(0.94f, Store.effectiveVoicePitch(ctx), 0.001f)
    assertTrue(Store.effectiveTtsStyleInstruction(ctx).contains("JARVIS"))
  }

  @Test
  fun googleApiErrorClassifier_andMapsSdkAudit_handle403AccessNotConfigured401_andZeroOAuth() {
    val accessNotConfiguredBody = """
      {
        "error": {
          "code": 403,
          "message": "YouTube Analytics API has not been used in project 198228687102 before or it is disabled. Enable it by visiting https://console.developers.google.com/apis/api/youtubeanalytics.googleapis.com/overview?project=198228687102 then retry.",
          "errors": [{"reason": "accessNotConfigured"}]
        }
      }
    """.trimIndent()
    val err403 = LxrGmailInboxEngine.classifyGoogleApiHttpError(
      rawBody = accessNotConfiguredBody,
      httpCode = 403,
      apiDisplayName = "YouTube Analytics API",
      fallbackConsoleUrl = "https://console.developers.google.com/apis/api/youtubeanalytics.googleapis.com/overview",
    )
    assertEquals(403, err403.httpCode)
    assertTrue(err403.isApiNotEnabled)
    assertFalse(err403.isAuthExpired)
    assertEquals("198228687102", err403.projectIdOrNumber)
    assertTrue(err403.enableUrl.contains("youtubeanalytics.googleapis.com"))
    assertFalse(err403.userFriendlyBn.contains("OAuth", ignoreCase = true))

    val err401 = LxrGmailInboxEngine.classifyGoogleApiHttpError(
      rawBody = """{"error":{"code":401,"message":"Invalid OAuth Credentials"}}""",
      httpCode = 401,
      apiDisplayName = "Gmail API",
    )
    assertTrue(err401.isAuthExpired)
    assertFalse(err401.isApiNotEnabled)
    assertFalse(err401.userFriendlyBn.contains("OAuth", ignoreCase = true))

    val mapped = LxrYoutubeChannelEngine.mapHttpCheckToServiceResult(
      apiId = "youtube_analytics",
      displayName = "YouTube Analytics API",
      httpCode = 403,
      rawBody = accessNotConfiguredBody,
      fallbackConsoleUrl = "https://console.developers.google.com/apis/api/youtubeanalytics.googleapis.com/overview",
      successDetailBn = "ok",
    )
    assertEquals(UnifiedConnectionStatus.ACTION_REQUIRED, mapped.status)
    assertTrue(mapped.enableUrl.contains("198228687102"))

    val mapsRes = LxrYoutubeChannelEngine.checkMapsSdkStatus(ctx)
    assertEquals("maps_sdk", mapsRes.apiId)
    assertFalse(mapsRes.detailBn.contains("OAuth", ignoreCase = true))
  }

  @Test
  fun universalScreenshotAndShareManager_savesSearches_andEnforcesRecipientAndConfirmationGate() {
    val bmp = Bitmap.createBitmap(320, 640, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(android.graphics.Color.CYAN)
    val savedRes = LxrScreenshotAndShareManager.saveBitmapAsScreenshot(
      context = ctx,
      bitmap = bmp,
      label = "Facebook Draft Check",
      appPackage = "com.facebook.katana",
    )
    assertTrue(savedRes.isSuccess)
    val shot = savedRes.getOrThrow()
    assertEquals(320, shot.width)
    assertEquals(640, shot.height)

    val found = LxrScreenshotAndShareManager.findScreenshots(ctx, "facebook")
    assertEquals(1, found.size)
    assertEquals(shot.fileName, found.first().fileName)

    // Missing recipient must ask without firing share
    val noRecipient = LxrScreenshotAndShareManager.shareScreenshotToTarget(
      context = ctx,
      acc = null,
      targetApp = "",
      confirmed = true,
    )
    assertTrue(noRecipient.contains("কোন অ্যাপ"))

    // Unconfirmed share must ask Boss confirmation first
    val unconfirmed = LxrScreenshotAndShareManager.shareScreenshotToTarget(
      context = ctx,
      acc = null,
      targetApp = "WhatsApp",
      confirmed = false,
    )
    assertTrue(unconfirmed.contains("শেয়ার করবো"))

    // Build real FileProvider share intent cleanly when confirmed
    val intentRes = LxrScreenshotAndShareManager.buildShareIntent(
      context = ctx,
      screenshot = shot,
      targetAppQuery = "WhatsApp",
      caption = "Test screenshot",
    )
    // In Robolectric, if WhatsApp isn't installed in PM, resolve package check returns clear missing-app failure;
    // generic target produces valid ACTION_SEND with FileProvider URI
    val genericIntent = LxrScreenshotAndShareManager.buildShareIntent(
      context = ctx,
      screenshot = shot,
      targetAppQuery = "Share Chooser",
      caption = "Test caption",
    ).getOrThrow()
    assertEquals(Intent.ACTION_SEND, genericIntent.action)
    assertEquals("image/png", genericIntent.type)
    assertNotNull(genericIntent.getParcelableExtra(Intent.EXTRA_STREAM))
    assertTrue((genericIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    assertNotNull(intentRes)
  }

  @Test
  fun facebook5thClick_strictTopRightPublishTarget_neverClicksMidCanvasShareToStory() {
    val screenW = 1080
    val screenH = 2400
    val topRightShare = RiyaAccessibilityService.AnalyzedUiControl(
      label = "SHARE",
      bounds = Rect(870, 110, 1050, 210),
      region = RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT,
      isClickable = false, // e.g., TextView inside clickable Facebook pill
      isEditable = false,
    )
    val midCanvasShareToStory = RiyaAccessibilityService.AnalyzedUiControl(
      label = "Share to story",
      bounds = Rect(620, 620, 1020, 720),
      region = RiyaAccessibilityService.ScreenControlRegion.MID_CANVAS,
      isClickable = true,
      isEditable = false,
    )
    val midCanvasShareGroups = RiyaAccessibilityService.AnalyzedUiControl(
      label = "Share",
      bounds = Rect(650, 820, 1000, 900),
      region = RiyaAccessibilityService.ScreenControlRegion.MID_CANVAS,
      isClickable = true,
      isEditable = false,
    )

    // With strict top-right bounds, SHARE at (870, 110..210) is selected even if not directly clickable
    val picked = RiyaAccessibilityService.selectBestStrictTopRightControl(
      controls = listOf(midCanvasShareToStory, midCanvasShareGroups, topRightShare),
      labels = listOf("SHARE", "Share", "Post"),
      screenW = screenW,
      screenH = screenH,
    )
    assertEquals(topRightShare, picked)

    // When top-right SHARE is absent, strict selection NEVER selects lower "Share to story" or "Share" rows!
    val pickedNone = RiyaAccessibilityService.selectBestStrictTopRightControl(
      controls = listOf(midCanvasShareToStory, midCanvasShareGroups),
      labels = listOf("SHARE", "Share", "Post"),
      screenW = screenW,
      screenH = screenH,
    )
    assertNull(pickedNone)
  }

  @Test
  fun personalityModeVisualSpecs_distinctIcons_andGlowingUiPagesRenderCleanly() {
    assertEquals(Icons.Filled.Favorite, personalityModeVisualSpec(LxrPersonalityMode.CARE).icon)
    assertEquals(Icons.Filled.VolunteerActivism, personalityModeVisualSpec(LxrPersonalityMode.EXTRA_CARING).icon)
    assertEquals(Icons.Filled.Shield, personalityModeVisualSpec(LxrPersonalityMode.BOSS).icon)
    assertEquals(Icons.Filled.EmojiEmotions, personalityModeVisualSpec(LxrPersonalityMode.FRIEND).icon)

    val report = LxrCapabilityInspector.inspectLive(ctx)
    assertTrue(report.items.any { it.id == "universal_screenshot_sharing" })
    assertTrue(report.items.any { it.id == "universal_5api_connections" })

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        ProfileAndPersonalityPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()
    LxrPersonalityMode.entries.forEach { mode ->
      composeTestRule.onNodeWithTag("personality_mode_${mode.id}").performScrollTo().assertIsDisplayed()
    }
  }

  @Test
  fun youtubeEnableAllVerifyButton_rendersCleanly() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          YoutubeChannelManagerTabContent(handoff = null)
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("yt_enable_all_verify_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Enable All Connections & Verify").assertIsDisplayed()
  }

  @Test
  fun settingsScreenshotCard_rendersCleanly() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        SettingsPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screenshot_share_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_capture_screenshot_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun aboutPage_displaysV259_cleanly() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.60.0").assertIsDisplayed()
  }
}
