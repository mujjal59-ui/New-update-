package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.Store
import com.example.data.VoiceGender
import com.example.service.ContactFirstWordMatcher
import com.example.service.LxrActivityRecord
import com.example.service.LxrAsyncNoticeDeliveryGuard
import com.example.service.LxrBackgroundTaskManager
import com.example.service.LxrBackgroundTaskStatus
import com.example.service.LxrCapabilityInspector
import com.example.service.LxrOwnerVerificationEngine
import com.example.service.LxrReferenceVoiceAnalyzer
import com.example.service.LxrTaskCompletionNotification
import com.example.service.LxrTemporalContextHelper
import com.example.service.MessageAgent
import com.example.service.OwnerVerificationStatus
import com.example.service.ScreenUnderstandingVerifier
import com.example.service.UnlockPolicyGuard
import com.example.ui.AboutPage
import com.example.ui.KeyPage
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.json.JSONObject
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
class LxrV248UpdateTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
    LxrOwnerVerificationEngine.clearForTesting(ctx)
  }

  @After
  fun tearDown() {
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
    LxrOwnerVerificationEngine.clearForTesting(ctx)
  }

  @Test
  fun versionMetadata_upgradedTo248_preservesApplicationIdAndStrictBossTumi() {
    assertEquals(78, BuildConfig.VERSION_CODE)
    assertEquals("2.60.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.51.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("THINK -> ANALYZE -> PLAN -> DECIDE -> EXECUTE -> VERIFY -> RESPOND"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("ZERO-MONOLOGUE"))

    listOf(
      RiyaPersona.TEXT,
      RiyaPersona.DIRECTIVES_V2,
      RiyaPersona.CAPABILITIES_A_TO_Z_BN,
      RiyaPersona.CREATOR_IDENTITY_BN,
    ).forEach { s ->
      assertFalse(s.contains("Priya"))
      assertFalse(s.contains("Riya"))
    }
    listOf(RiyaPersona.CAPABILITIES_A_TO_Z_BN, RiyaPersona.CREATOR_IDENTITY_BN).forEach { s ->
      assertFalse(s.contains("আপনি"))
      assertFalse(s.contains("আপনার"))
      assertFalse(s.contains("স্যার"))
    }

    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.60.0").assertIsDisplayed()
  }

  @Test
  fun enhancedVoiceDsp_calibratesAll3LiveModelsAndAll11VoicesWithoutGenderDrift() {
    assertEquals(3, Store.LIVE_VOICE_MODEL_OPTIONS.size)
    assertEquals(11, Store.VOICE_OPTIONS.size)

    Store.LIVE_VOICE_MODEL_OPTIONS.forEach { modelOpt ->
      Store.VOICE_OPTIONS.forEach { voiceOpt ->
        val gains = LxrReferenceVoiceAnalyzer.computeEffectiveBandGainsDb(ctx, voiceOpt.id, modelOpt.modelId)
        assertTrue(gains.lowGainDb in -6.5f..6.5f)
        assertTrue(gains.midGainDb in -6.5f..6.5f)
        assertTrue(gains.highGainDb in -6.5f..6.5f)
        assertTrue(gains.warmthDrive in 0.10f..0.28f)

        val cal = LxrReferenceVoiceAnalyzer.buildUnifiedVoiceCalibrationInstruction(ctx, voiceOpt.id, modelOpt.modelId)
        assertTrue(cal.contains("ActiveDSP"))
        if (voiceOpt.gender == VoiceGender.FEMALE) {
          assertTrue("Female voice ${voiceOpt.id} must preserve feminine clarity", cal.contains("Preserve feminine clarity"))
        } else {
          assertTrue("Male voice ${voiceOpt.id} must preserve masculine depth", cal.contains("Preserve natural masculine depth"))
        }
      }
    }

    // Verify PcmThreeBandEqualizer soft limiter prevents harsh flat clipping on loud peaks
    val n = 1200
    val pcm = ByteArray(n * 2)
    for (i in 0 until n) {
      val s = (29000.0 * sin(2.0 * PI * 600.0 * i / 24000.0)).toInt().toShort()
      pcm[i * 2] = (s.toInt() and 0xFF).toByte()
      pcm[i * 2 + 1] = ((s.toInt() ushr 8) and 0xFF).toByte()
    }
    val eq = LxrReferenceVoiceAnalyzer.PcmThreeBandEqualizer(24000)
    eq.applyInPlace(pcm, pcm.size, lowGainDb = 4f, midGainDb = 5f, highGainDb = 3f, warmthDrive = 0.22f)
    var peakCount = 0
    for (i in 0 until n) {
      val v = ((pcm[i * 2 + 1].toInt() shl 8) or (pcm[i * 2].toInt() and 0xFF)).toShort().toInt()
      if (abs(v) >= 32767) peakCount++
    }
    assertTrue("Soft limiter should prevent wide flat clipping runs (clipped=$peakCount)", peakCount < 20)

    composeTestRule.setContent {
      KeyPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("voice_equalizer_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_reference_pitch_graph").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Active DSP", substring = true).performScrollTo().assertIsDisplayed()
  }

  @Test
  fun step11_screenUnderstandingVerifier_enforcesValidReadAndTransitionVerification() {
    val badBlank = ScreenUnderstandingVerifier.verifyScreen("", "", 0)
    assertFalse(badBlank.screenVerified)
    assertNotNull(badBlank.errorReasonBn)

    val badPlaceholder = ScreenUnderstandingVerifier.verifyScreen("unknown", "(দৃশ্যমান টেক্সট কম বা খালি)", 0)
    assertFalse(badPlaceholder.screenVerified)

    val good = ScreenUnderstandingVerifier.verifyScreen("com.whatsapp", "Chats | Karim Bhai | Search", 18)
    assertTrue(good.screenVerified)
    assertNull(good.errorReasonBn)
    assertTrue(good.summaryLine.contains("com.whatsapp"))

    assertTrue(ScreenUnderstandingVerifier.verifyTransition("Home screen", "WhatsApp Chats", "com.whatsapp", "com.whatsapp"))
    assertFalse(ScreenUnderstandingVerifier.verifyTransition("Same", "Same", "com.other", "com.whatsapp"))
  }

  @Test
  fun step12_smartContactSearch_stripsHonorificsOrdersEnThenBnAndReportsCount() {
    assertEquals(listOf("karim"), ContactFirstWordMatcher.stripHonorifics("MD Karim Vai"))
    assertEquals(listOf("rahim"), ContactFirstWordMatcher.stripHonorifics("Sr Boss Rahim Manager"))
    assertEquals(listOf("sakib"), ContactFirstWordMatcher.stripHonorifics("em fr Sakib Helper"))

    val seq = ContactFirstWordMatcher.buildSearchQuerySequence("MD Karim Vai")
    val idxEn = seq.indexOf("karim")
    val idxBn = seq.indexOf("করিম")
    assertTrue("English token 'karim' must exist in search sequence: $seq", idxEn >= 0)
    assertTrue("Bengali fallback 'করিম' must exist in search sequence: $seq", idxBn >= 0)
    assertTrue("English root search must precede Bengali fallback: $seq", idxEn < idxBn)

    val entries =
      listOf(
        "MD Karim Vai" to "01711111111",
        "Karim Shop" to "01822222222",
        "Rahim Khan" to "01933333333",
      )
    val ranked = ContactFirstWordMatcher.rankMatches("Karim Vai", entries)
    assertEquals(2, ranked.size)
    val prompt = ContactFirstWordMatcher.buildReadBackConfirmationPrompt("Karim Vai", ranked, "মেসেজ")
    assertTrue("Prompt must mention total match count (2): $prompt", prompt.contains("মোট 2টি"))
    assertTrue("Prompt must require confirmed=true: $prompt", prompt.contains("confirmed=true"))

    assertEquals(false, MessageAgent.searchProfileForPackage("com.whatsapp")?.prefersBottomSearchIcon)
    assertEquals(true, MessageAgent.searchProfileForPackage("com.imo.android.imoim")?.prefersBottomSearchIcon)
    assertEquals("messenger", MessageAgent.searchProfileForPackage("com.facebook.orca")?.appKey)
    assertEquals("contacts", MessageAgent.searchProfileForPackage("com.google.android.contacts")?.appKey)
  }

  @Test
  fun step13_temporalContextHelper_classifiesDaysAndAll7WeekdaysInDhakaZone() {
    val bdZone = TimeZone.getTimeZone("Asia/Dhaka")
    val nowCal =
      Calendar.getInstance(bdZone).apply {
        set(2026, Calendar.DECEMBER, 3, 14, 0, 0)
        set(Calendar.MILLISECOND, 0)
      }
    val nowMs = nowCal.timeInMillis
    val yesterdayMs = nowMs - 24L * 60L * 60L * 1000L
    val prevDayMs = nowMs - 3L * 24L * 60L * 60L * 1000L

    assertEquals(LxrTemporalContextHelper.TemporalBucket.TODAY, LxrTemporalContextHelper.classifyTimestamp(nowMs, nowMs))
    assertEquals(LxrTemporalContextHelper.TemporalBucket.YESTERDAY, LxrTemporalContextHelper.classifyTimestamp(yesterdayMs, nowMs))
    assertEquals(LxrTemporalContextHelper.TemporalBucket.PREVIOUS_DAY, LxrTemporalContextHelper.classifyTimestamp(prevDayMs, nowMs))

    val weekdaysObserved =
      (0..6).map { offset ->
        LxrTemporalContextHelper.weekdayNameEn(nowMs + offset * 24L * 60L * 60L * 1000L)
      }.toSet()
    assertEquals(
      setOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"),
      weekdaysObserved,
    )

    val urgentCtx = LxrTemporalContextHelper.analyzeIncomingMessageContext("জরুরি কল দাও ASAP?", nowMs, isIncoming = true, nowMs = nowMs)
    assertTrue(urgentCtx.isTodayPriority)
    assertEquals("HIGH", urgentCtx.urgencyLabel)
    assertEquals("জরুরি ও তাগিদপূর্ণ", urgentCtx.toneBn)
  }

  @Test
  fun step2_taskPersistenceAndAntiMonologueGuard_suppressesStaleSyncAndDuplicateReports() {
    // 1. Standard status labels
    val statuses =
      mapOf(
        LxrBackgroundTaskStatus.COMPLETED to "Complete",
        LxrBackgroundTaskStatus.RUNNING to "In Progress",
        LxrBackgroundTaskStatus.PENDING to "In Progress",
        LxrBackgroundTaskStatus.PARTIALLY_COMPLETED to "Partial",
        LxrBackgroundTaskStatus.FAILED to "Failed",
        LxrBackgroundTaskStatus.WAITING_FOR_SYSTEM to "Waiting for User",
        LxrBackgroundTaskStatus.VERIFICATION_REQUIRED to "Blocked",
      )
    statuses.forEach { (st, expected) ->
      val rec = LxrActivityRecord("t_${st.name}", "cmd", "App", "op", st, 50, startedAtMs = 1000L)
      assertEquals(expected, rec.standardStatusLabel())
    }

    // 2. JSON persistence & legacy pre-v2.48 migration (missing reportedToBoss -> terminal = true)
    val legacyJson =
      JSONObject()
        .put("taskId", "legacy_done_1")
        .put("command", "old_cmd")
        .put("targetApp", "OldApp")
        .put("currentOperation", "Done")
        .put("status", LxrBackgroundTaskStatus.COMPLETED.name)
        .put("progressPercent", 100)
        .put("startedAtMs", 1000L)
        .put("completedAtMs", 2000L)
    val migrated = LxrActivityRecord.fromJson(legacyJson)
    assertTrue("Legacy pre-v2.48 terminal task must default reportedToBoss=true", migrated.reportedToBoss)
    assertFalse("Legacy task must default requiresCompletionReport=false", migrated.requiresCompletionReport)

    // 3. Synchronous telemetry (requiresCompletionReport=false) never fires unsolicited completion notice
    val listenerNotices = mutableListOf<LxrTaskCompletionNotification>()
    LxrBackgroundTaskManager.setCompletionListener { listenerNotices.add(it) }
    val syncRec =
      LxrBackgroundTaskManager.enqueueBackgroundTask(
        ctx = ctx,
        command = "telemetry_sync",
        targetApp = "System",
        operation = "Sync telemetry",
        scheduleOsJob = false,
        requiresCompletionReport = false,
      )
    LxrBackgroundTaskManager.finalizeVerified(ctx, syncRec.taskId, "Sync telemetry complete")
    assertEquals(0, listenerNotices.size)
    assertEquals(0, LxrBackgroundTaskManager.pendingCompletionNoticeCount())

    // 4. Cold-restart simulation recovers interrupted RUNNING tasks and suppresses stale (>10m) notices
    val oldTime = System.currentTimeMillis() - (LxrBackgroundTaskManager.STALE_NOTICE_AGE_MS + 60_000L)
    val staleUnreported =
      LxrActivityRecord(
        taskId = "stale_1",
        command = "old_async",
        targetApp = "Builder",
        currentOperation = "Old async",
        status = LxrBackgroundTaskStatus.COMPLETED,
        progressPercent = 100,
        retrievedInfo = "Old completed output",
        startedAtMs = oldTime,
        completedAtMs = oldTime,
        reportedToBoss = false,
        requiresCompletionReport = true,
      )
    LxrBackgroundTaskManager.upsertRecord(ctx, staleUnreported)
    val runningRec = LxrBackgroundTaskManager.createInitialRecord(ctx, "long_job", "Research", "Running", pendingSteps = listOf("verify", "summarize"))
    LxrBackgroundTaskManager.updateProgress(ctx, runningRec.taskId, LxrBackgroundTaskStatus.RUNNING, 45, "Step 1")

    LxrBackgroundTaskManager.resetLoadedCacheForTesting(ctx)
    LxrBackgroundTaskManager.setCompletionListener { listenerNotices.add(it) }
    val recovered = LxrBackgroundTaskManager.recoverInterruptedTasks(ctx)
    assertEquals(1, recovered)
    val postRunning = LxrBackgroundTaskManager.activities.value.first { it.taskId == runningRec.taskId }
    assertEquals(LxrBackgroundTaskStatus.WAITING_FOR_SYSTEM, postRunning.status)
    assertEquals(listOf("verify", "summarize"), postRunning.pendingSteps)
    val postStale = LxrBackgroundTaskManager.activities.value.first { it.taskId == "stale_1" }
    assertTrue("Stale (>10m) record must be marked reportedToBoss=true without speaking", postStale.reportedToBoss)
    assertEquals(0, listenerNotices.size)

    // 5. Async notice delivery guard enforces 8s session settle & 12s cooldown & coalesces stale/dups
    assertTrue(
      LxrAsyncNoticeDeliveryGuard.shouldDeferNotice(
        nowMs = 15_000L,
        sessionStartedAtMs = 10_000L,
        lastNoticeDeliveredAtMs = 0L,
        isAiSpeaking = false,
        isBossSpeaking = false,
        isExecutingTool = false,
        activeTurnHasStartedOutput = false,
      ),
    )
    assertTrue(
      LxrAsyncNoticeDeliveryGuard.shouldDeferNotice(
        nowMs = 25_000L,
        sessionStartedAtMs = 1_000L,
        lastNoticeDeliveredAtMs = 18_000L,
        isAiSpeaking = false,
        isBossSpeaking = false,
        isExecutingTool = false,
        activeTurnHasStartedOutput = false,
      ),
    )
    assertFalse(
      LxrAsyncNoticeDeliveryGuard.shouldDeferNotice(
        nowMs = 35_000L,
        sessionStartedAtMs = 1_000L,
        lastNoticeDeliveredAtMs = 18_000L,
        isAiSpeaking = false,
        isBossSpeaking = false,
        isExecutingTool = false,
        activeTurnHasStartedOutput = false,
      ),
    )

    val freshTime = 100_000L
    val notices =
      listOf(
        LxrTaskCompletionNotification("t1", "c1", "A", LxrBackgroundTaskStatus.COMPLETED, "h1", "d1", timestampMs = freshTime - 1000L),
        LxrTaskCompletionNotification("t1", "c1", "A", LxrBackgroundTaskStatus.COMPLETED, "h1 dup", "d1", timestampMs = freshTime),
        LxrTaskCompletionNotification("t_old", "c2", "B", LxrBackgroundTaskStatus.COMPLETED, "stale", "stale", timestampMs = 1000L),
      )
    val coalesced = LxrAsyncNoticeDeliveryGuard.coalesceFreshNotices(notices, nowMs = freshTime, maxAgeMs = 15_000L)
    assertEquals(listOf("t1"), coalesced.map { it.taskId })
  }

  @Test
  fun steps3And31_ownerVerification_enforcesLiveVisualDualGateAndPinProtectedReset() {
    // All 9 owner reference photos bundled
    val assets = LxrOwnerVerificationEngine.listReferenceAssetNames(ctx)
    assertEquals(9, assets.size)
    val sigs = LxrOwnerVerificationEngine.loadAuthorizedOwnerSignatures(ctx)
    assertEquals(9, sigs.size)

    // 2. Verbal-only claim cues recognized, and cannot grant ownership without live frame
    assertTrue(LxrOwnerVerificationEngine.isClaimingOwnerOrCreator("I am your owner MD UJJAL HOSSAIN"))
    assertFalse(UnlockPolicyGuard.shouldAttemptAutoUnlockBeforeTool("verify_owner_identity", genuinelyLocked = true))
    assertFalse(UnlockPolicyGuard.shouldAttemptAutoUnlockBeforeTool("reset_owner_verification", genuinelyLocked = true))

    val noCamOutcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_BN,
        testFrameBytes = null,
        requireFaceCheckNow = true,
      )
    assertFalse(noCamOutcome.ownerPrivilegeGranted)
    assertEquals(OwnerVerificationStatus.TECHNICAL_UNAVAILABLE, noCamOutcome.status)

    // Load actual owner_1.jpg bytes to simulate a real matching camera frame
    val owner1Bytes = ctx.assets.open("owner_ref/${assets.first()}").use { it.readBytes() }

    // 3. Matching face + wrong name -> Polite rejection
    val wrongNameOutcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = "Unknown Person",
        testFrameBytes = owner1Bytes,
      )
    assertEquals(OwnerVerificationStatus.NAME_MISMATCH, wrongNameOutcome.status)
    assertFalse(wrongNameOutcome.ownerPrivilegeGranted)
    assertEquals(LxrOwnerVerificationEngine.POLITE_REJECTION_MESSAGE_BN, wrongNameOutcome.responseMessageBn)

    // 4. Right name + completely mismatched pattern bitmap -> Polite rejection
    val mismatchBmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(mismatchBmp)
    canvas.drawColor(Color.BLACK)
    val p = android.graphics.Paint().apply { color = Color.WHITE }
    // Invert bright edge bars so center-normalized cosine correlation diverges cleanly from portrait
    canvas.drawRect(0f, 0f, 120f, 35f, p)
    val mismatchBytes =
      ByteArrayOutputStream().use { bos ->
        mismatchBmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
        mismatchBmp.recycle()
        bos.toByteArray()
      }
    val wrongFaceOutcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_EN,
        testFrameBytes = mismatchBytes,
      )
    assertFalse(wrongFaceOutcome.ownerPrivilegeGranted)
    assertTrue(
      "Expected FACE_MISMATCH or REJECTED_MISMATCH, got ${wrongFaceOutcome.status} (score=${wrongFaceOutcome.faceScore})",
      wrongFaceOutcome.status == OwnerVerificationStatus.FACE_MISMATCH ||
        wrongFaceOutcome.status == OwnerVerificationStatus.REJECTED_MISMATCH,
    )
    assertEquals(LxrOwnerVerificationEngine.POLITE_REJECTION_MESSAGE_BN, wrongFaceOutcome.responseMessageBn)

    // 5. Configure secondary LockVault PIN -> requires second factor before granting Owner privilege
    Store.setPhonePin(ctx, "4321")
    val awaitPinOutcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_BN,
        secondaryPin = "0000",
        testFrameBytes = owner1Bytes,
      )
    assertEquals(OwnerVerificationStatus.AWAITING_SECOND_FACTOR, awaitPinOutcome.status)
    assertFalse(awaitPinOutcome.ownerPrivilegeGranted)

    // 6. Dual-Gate success: matching live frame + মোঃ উজ্জল হোসেন + valid LockVault PIN
    val verifiedOutcome =
      LxrOwnerVerificationEngine.runLiveOwnerVerification(
        ctx = ctx,
        suppliedName = LxrOwnerVerificationEngine.OWNER_NAME_BN,
        secondaryPin = "4321",
        testFrameBytes = owner1Bytes,
      )
    assertEquals(OwnerVerificationStatus.VERIFIED_OWNER, verifiedOutcome.status)
    assertTrue(verifiedOutcome.ownerPrivilegeGranted)
    assertTrue(verifiedOutcome.faceScore >= 0.72f)
    assertNotNull(LxrOwnerVerificationEngine.loadPersistedOwnerProfile(ctx))

    // 7. Reset owner verification requires valid PIN
    val badReset = LxrOwnerVerificationEngine.resetVerifiedOwnerProfile(ctx, suppliedPin = "9999")
    assertFalse(badReset.first)
    assertNotNull(LxrOwnerVerificationEngine.loadPersistedOwnerProfile(ctx))

    val okReset = LxrOwnerVerificationEngine.resetVerifiedOwnerProfile(ctx, suppliedPin = "4321")
    assertTrue(okReset.first)
    assertNull(LxrOwnerVerificationEngine.loadPersistedOwnerProfile(ctx))
  }

  @Test
  fun capabilityInspector_listsOwnerVerificationAndEnhancedVoiceDsp() {
    val report = LxrCapabilityInspector.inspectLive(ctx)
    assertTrue(report.items.any { it.id == "owner_verification" })
    assertTrue(report.items.any { it.id == "enhanced_voice_dsp" })
  }
}
