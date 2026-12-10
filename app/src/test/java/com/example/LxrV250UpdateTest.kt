package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.BossAppCommandGuard
import com.example.service.LockVaultManager
import com.example.service.LxrAgentCode
import com.example.service.LxrBrowserScreenParser
import com.example.service.LxrCameraVisionEngine
import com.example.service.LxrOwnerVerificationEngine
import com.example.service.OwnerVerificationStatus
import com.example.service.ScreenNodeInfo
import com.example.service.VisionFrameSnapshot
import com.example.ui.AboutPage
import java.io.ByteArrayOutputStream
import kotlin.math.abs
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
@Config(sdk = [36])
class LxrV250UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    LxrOwnerVerificationEngine.clearForTesting(ctx)
    LxrCameraVisionEngine.endContinuousVerificationScan()
    RiyaState.setVisionCameraActive(false)
    RiyaState.useFrontCamera.value = true
  }

  @After
  fun tearDown() {
    LxrOwnerVerificationEngine.clearForTesting(ctx)
    LxrCameraVisionEngine.endContinuousVerificationScan()
    RiyaState.setVisionCameraActive(false)
  }

  @Test
  fun version250_all12AnalyticalPillars_coreWorkflow_andForbiddenWordChecks() {
    assertEquals(77, BuildConfig.VERSION_CODE)
    assertEquals("2.59.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.51.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.51.0"))

    // Verify 12 core pillars + main goal + workflow + identity from user spec
    val requiredPillars =
      listOf(
        "1. Advanced Intelligence",
        "2. Extra Logical Reasoning",
        "3. Smart Decision Making",
        "4. Lightning-Fast Response",
        "5. Advanced Problem Solving",
        "6. Contextual Intelligence",
        "7. Autonomous Operation",
        "8. Multi-Agent Intelligence",
        "9. Adaptive Intelligence",
        "10. Human-Like Communication",
        "11. Accuracy & Honesty",
        "12. Continuous Improvement",
        "তোমার মূল লক্ষ্য",
        "THINK → ANALYZE → DECIDE → EXECUTE → VERIFY → RESPOND",
        "তোমার পরিচয় একটাই — LxR।",
      )
    requiredPillars.forEach { marker ->
      assertTrue("Missing v2.50.0 persona marker: $marker", RiyaPersona.TEXT.contains(marker))
    }

    // Verify all 3 voice models, 7 TTS voices, 5 Deep Reasoning models & 15 Specialist Agents remain intact
    assertEquals(3, Store.LIVE_VOICE_MODEL_OPTIONS.size)
    assertEquals(11, Store.VOICE_OPTIONS.size)
    assertEquals(5, Store.EXTRA_CRITICAL_MODEL_OPTIONS.size)
    assertEquals(15, LxrAgentCode.entries.size)

    // Verify CAPABILITIES_A_TO_Z_BN continuity & zero forbidden words
    val caps = RiyaPersona.CAPABILITIES_A_TO_Z_BN
    listOf("ডাবল ট্যাপ", "Episode 01", "ACTION_DISMISS_ALARM", "Self-Diagnosis", "কী লিখেছি তাও জানিয়ে দেই")
      .forEach { keep -> assertTrue("Missing preserved capability token: $keep", caps.contains(keep)) }
    listOf("*", "Priya", "Riya", "আপনি", "আপনার", "আপনাকে", "বলুন", "করুন", "স্যার", "সংরক্ষিত পিন", "সংরক্ষিত পাসওয়ার্ড")
      .forEach { banned -> assertFalse("Forbidden token leaked into CAPABILITIES_A_TO_Z_BN: $banned", caps.contains(banned)) }

    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.59.0").assertIsDisplayed()
  }

  @Test
  fun ownerVerification_9Portraits_continuousScan_clothingColorInvariance_persistence_andStrictPinRejection() {
    // 1. All 9 owner portraits must be bundled cleanly
    val assets = LxrOwnerVerificationEngine.listReferenceAssetNames(ctx)
    assertEquals(9, assets.size)
    for (i in 1..9) {
      assertTrue("Missing owner_$i.jpg", assets.contains("owner_$i.jpg"))
    }
    val refs = LxrOwnerVerificationEngine.loadAuthorizedOwnerSignatures(ctx)
    assertEquals(9, refs.size)

    // 2. Shirt/pant/belt color changes in lower torso area must NOT alter facial ROI match score
    val baseBytes = ctx.assets.open("owner_ref/owner_8.jpg").use { it.readBytes() }
    val baseBmp = BitmapFactory.decodeByteArray(baseBytes, 0, baseBytes.size)
    assertNotNull(baseBmp)
    val scoresByShirtColor =
      listOf(Color.RED, Color.BLUE, Color.GREEN, Color.YELLOW, Color.BLACK).map { shirtColor ->
        val mutable = baseBmp.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        // Paint lower 22% with arbitrary clothing / belt colors
        val torsoPaint = Paint().apply { color = shirtColor }
        canvas.drawRect(0f, mutable.height * 0.78f, mutable.width.toFloat(), mutable.height.toFloat(), torsoPaint)
        val (score, _) = LxrOwnerVerificationEngine.matchBitmapAgainstReferences(mutable, refs)
        mutable.recycle()
        score
      }
    baseBmp.recycle()
    val minScore = scoresByShirtColor.minOrNull() ?: 0f
    val maxScore = scoresByShirtColor.maxOrNull() ?: 0f
    assertTrue("Shirt/pant/belt color change altered score too much ($minScore vs $maxScore)", abs(maxScore - minScore) <= 0.08f)
    assertTrue("Portrait with varying shirt color must still score >= 0.74 (was $minScore)", minScore >= 0.74f)

    // 3. Verify owner_9.jpg also matches authorized profile cleanly and persists synchronously across reload
    val owner9Bytes = ctx.assets.open("owner_ref/owner_9.jpg").use { it.readBytes() }
    var fakeClockMs = 50_000L
    var seenContinuousScanFlag = false
    var framesScanned = 0
    val verifiedOutcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_BN,
        requireFaceCheckNow = true,
        clockMs = { fakeClockMs },
        sleepMsFn = { dt -> fakeClockMs += dt },
        frameProvider = {
          framesScanned++
          if (LxrCameraVisionEngine.isContinuousVerificationScanActive()) {
            seenContinuousScanFlag = true
          }
          fakeClockMs += 300L
          VisionFrameSnapshot(
            jpegBytes = owner9Bytes,
            capturedAtMs = fakeClockMs,
            isFrontCamera = true,
            faceDetected = true,
            faceCount = 1,
            averageLuma = 135,
            sourceMode = "test_front",
          )
        },
      )
    assertTrue("Continuous verification scan flag must be true during scan", seenContinuousScanFlag)
    assertFalse("Continuous verification scan flag must reset cleanly after completion", LxrCameraVisionEngine.isContinuousVerificationScanActive())
    assertTrue("Scan must remain active >= 5000ms without restarting", fakeClockMs - 50_000L >= 5_000L)
    assertTrue("Scan must evaluate multiple frames continuously", framesScanned >= 5)
    assertEquals(OwnerVerificationStatus.VERIFIED_OWNER, verifiedOutcome.status)
    assertTrue(verifiedOutcome.ownerPrivilegeGranted)

    // Persisted profile must survive immediately via synchronous commit
    val reloaded = LxrOwnerVerificationEngine.loadPersistedOwnerProfile(ctx)
    assertNotNull(reloaded)
    assertEquals(LxrOwnerVerificationEngine.OWNER_NAME_BN, reloaded!!.ownerNameBn)

    // 4. Strict final verification: even with valid PIN configured & provided, impostor non-face MUST be strictly rejected!
    Store.setAppPin(ctx, "4321")
    Store.setPhonePin(ctx, "4321")
    val fakeImpostorBmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
    val impCanvas = Canvas(fakeImpostorBmp)
    impCanvas.drawColor(Color.DKGRAY)
    impCanvas.drawRect(10f, 10f, 150f, 50f, Paint().apply { color = Color.LTGRAY })
    val impostorBytes =
      ByteArrayOutputStream().use { bos ->
        fakeImpostorBmp.compress(Bitmap.CompressFormat.JPEG, 92, bos)
        fakeImpostorBmp.recycle()
        bos.toByteArray()
      }
    val strictReject =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_BN,
        secondaryPin = "4321",
        testFrameBytes = impostorBytes,
        requireFaceCheckNow = true,
      )
    assertFalse("Impostor must NEVER gain owner privileges even when PIN matches", strictReject.ownerPrivilegeGranted)
    assertTrue(
      strictReject.status == OwnerVerificationStatus.FACE_MISMATCH ||
        strictReject.status == OwnerVerificationStatus.REJECTED_MISMATCH,
    )
    assertEquals(LxrOwnerVerificationEngine.POLITE_REJECTION_MESSAGE_BN, strictReject.responseMessageBn)
  }

  @Test
  fun browserScreenParser_readsPageUrlTabCountSelectedTabAndSectionClearly() {
    val chromeNodes =
      listOf(
        ScreenNodeInfo(
          className = "android.widget.EditText",
          text = "en.wikipedia.org/wiki/Artificial_intelligence",
          contentDescription = "",
          viewId = "com.android.chrome:id/url_bar",
          isClickable = true,
          isEditable = true,
          isScrollable = false,
          isSelected = false,
          bounds = Rect(140, 80, 820, 180),
        ),
        ScreenNodeInfo(
          className = "android.widget.ImageButton",
          text = "4",
          contentDescription = "4 open tabs",
          viewId = "com.android.chrome:id/tab_switcher_button",
          isClickable = true,
          isEditable = false,
          isScrollable = false,
          isSelected = false,
          bounds = Rect(840, 80, 960, 180),
        ),
        ScreenNodeInfo(
          className = "android.view.View",
          text = "Artificial intelligence - Wikipedia",
          contentDescription = "",
          viewId = "com.android.chrome:id/tab_title",
          isClickable = false,
          isEditable = false,
          isScrollable = false,
          isSelected = true,
          bounds = Rect(40, 210, 900, 280),
        ),
        ScreenNodeInfo(
          className = "android.widget.TextView",
          text = "History and Applications",
          contentDescription = "",
          viewId = "",
          isClickable = false,
          isEditable = false,
          isScrollable = false,
          isSelected = true,
          bounds = Rect(40, 520, 900, 600),
        ),
      )

    val bCtx = LxrBrowserScreenParser.extractBrowserContext("com.android.chrome", chromeNodes, screenHeight = 2400)
    assertTrue(bCtx.isBrowserScreen)
    assertEquals("Google Chrome", bCtx.browserName)
    assertEquals("en.wikipedia.org/wiki/Artificial_intelligence", bCtx.currentUrl)
    assertEquals("4 open tabs", bCtx.openTabsLabel)
    assertEquals("Artificial intelligence - Wikipedia", bCtx.activeTabTitle)
    assertEquals("History and Applications", bCtx.currentSection)

    val summarySeg = bCtx.toSummarySegmentBn()
    assertTrue(summarySeg.contains("[ব্রাউজার তথ্য]"))
    assertTrue(summarySeg.contains("Google Chrome"))
    assertTrue(summarySeg.contains("en.wikipedia.org/wiki/Artificial_intelligence"))
    assertTrue(summarySeg.contains("4 open tabs"))
    assertTrue(summarySeg.contains("History and Applications"))

    // Non-browser app must not trigger false browser context
    val settingsCtx = LxrBrowserScreenParser.extractBrowserContext("com.android.settings", emptyList(), screenHeight = 2400)
    assertFalse(settingsCtx.isBrowserScreen)
  }

  @Test
  fun bossAppCommandGuard_blocksUnsolicitedAndQuestionLaunches_andAllowsExplicitCommands() {
    // 1. Synthetic/system proactive prompts are strictly blocked
    assertFalse(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "YouTube",
        latestBossUtterance = "YouTube খোলো",
        utteranceAgeMs = 1_000L,
        isSystemPromptTurn = true,
      ).allowed,
    )

    // 2. Stale / expired utterance blocked
    assertFalse(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "Chrome",
        latestBossUtterance = "Chrome খোলো",
        utteranceAgeMs = 60_000L,
        isSystemPromptTurn = false,
      ).allowed,
    )

    // 3. Noise fragments blocked
    assertFalse(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "Facebook",
        latestBossUtterance = "hmm",
        utteranceAgeMs = 500L,
        isSystemPromptTurn = false,
      ).allowed,
    )

    // 4. Negations blocked
    assertFalse(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "WhatsApp",
        latestBossUtterance = "WhatsApp খুলবে না",
        utteranceAgeMs = 500L,
        isSystemPromptTurn = false,
      ).allowed,
    )

    // 5. Capability questions & browser tab questions WITHOUT open command blocked
    assertFalse(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "WhatsApp",
        latestBossUtterance = "তুমি কোন কোন অ্যাপ পরিচালনা করতে পারো?",
        utteranceAgeMs = 500L,
        isSystemPromptTurn = false,
      ).allowed,
    )
    assertFalse(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "Chrome",
        latestBossUtterance = "Chrome এ আমি কোন পেজে বা কোন ট্যাবে আছি?",
        utteranceAgeMs = 500L,
        isSystemPromptTurn = false,
      ).allowed,
    )

    // 6. Explicit Boss commands ALLOWED
    assertTrue(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "Chrome",
        latestBossUtterance = "Chrome খোলো",
        utteranceAgeMs = 1_500L,
        isSystemPromptTurn = false,
      ).allowed,
    )
    assertTrue(
      BossAppCommandGuard.isAppLaunchAuthorizedByBoss(
        requestedTarget = "YouTube",
        latestBossUtterance = "YouTube এ একটা সূরা প্লে করো",
        utteranceAgeMs = 2_000L,
        isSystemPromptTurn = false,
      ).allowed,
    )
  }
}
