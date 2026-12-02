package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.ScreenLockType
import com.example.data.Store
import com.example.service.ContactFirstWordMatcher
import com.example.service.IncomingMessageEvent
import com.example.service.IncomingReplyStatus
import com.example.service.LxrActivityRecord
import com.example.service.LxrBackgroundTaskManager
import com.example.service.LxrBackgroundTaskStatus
import com.example.service.LxrCapabilityAvailability
import com.example.service.LxrCapabilityInspector
import com.example.service.LxrMessageUnderstandingHelper
import com.example.service.LxrOwnerVerificationEngine
import com.example.service.LxrTemporalContextHelper
import com.example.service.MessageAgent
import com.example.service.OwnerVerificationStatus
import com.example.service.RiyaRuntimeBridge
import com.example.service.ScreenUnderstandingVerifier
import com.example.service.TemporalRecencyCategory
import com.example.service.UnlockPolicyGuard
import com.example.ui.AboutPage
import com.example.ui.KeyPage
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
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
    LxrBackgroundTaskManager.resetLoadedCacheForTesting()
  }

  @After
  fun tearDown() {
    LxrBackgroundTaskManager.clearAllForTesting(ctx)
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun versionMetadata_upgradedTo248AndPreservesAppIdAndUiLayouts() {
    assertEquals(66, BuildConfig.VERSION_CODE)
    assertEquals("2.48.0", BuildConfig.VERSION_NAME)
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.48.0"))

    composeTestRule.setContent {
      AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version\n2.48.0").assertIsDisplayed()
  }

  @Test
  fun uiRegression_keyPageVoiceEqualizerPreservedUntouched() {
    composeTestRule.setContent {
      KeyPage(back = {}, onNavigate = {})
    }
    composeTestRule.onNodeWithTag("voice_equalizer_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_reference_pitch_graph").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun step1_1_screenUnderstandingVerifier_blocksBlindTapAndVerifiesTransitions() {
    assertFalse(ScreenUnderstandingVerifier.isScreenReadable(""))
    assertFalse(ScreenUnderstandingVerifier.isScreenReadable("অ্যাপ: com.whatsapp\n(দৃশ্যমান টেক্সট কম বা খালি)"))
    assertFalse(ScreenUnderstandingVerifier.isScreenReadable("Accessibility সার্ভিস বন্ধ আছে বস!"))

    val beforeScreen = "অ্যাপ: com.android.settings\nWi-Fi [সুইচ: বন্ধ]\nBluetooth [সুইচ: বন্ধ]"
    assertTrue(ScreenUnderstandingVerifier.isScreenReadable(beforeScreen))

    val blindResult =
      ScreenUnderstandingVerifier.verifyScreenStateTransition(
        beforeReport = "(দৃশ্যমান টেক্সট কম বা খালি)",
        afterReport = beforeScreen,
        targetKeyword = "Wi-Fi",
      )
    assertFalse(blindResult.verified)
    assertFalse(blindResult.readableBefore)

    val unchangedResult =
      ScreenUnderstandingVerifier.verifyScreenStateTransition(
        beforeReport = beforeScreen,
        afterReport = beforeScreen,
        targetKeyword = "Wi-Fi",
      )
    assertFalse(unchangedResult.verified)
    assertFalse(unchangedResult.screenChanged)

    val afterScreen = "অ্যাপ: com.android.settings\nWi-Fi [সুইচ: চালু]\nBluetooth [সুইচ: বন্ধ]"
    val verifiedResult =
      ScreenUnderstandingVerifier.verifyScreenStateTransition(
        beforeReport = beforeScreen,
        afterReport = afterScreen,
        targetKeyword = "Wi-Fi",
        expectedActionType = "click_text",
      )
    assertTrue(verifiedResult.verified)
    assertTrue(verifiedResult.screenChanged)
    assertTrue(verifiedResult.targetConfirmed)
  }

  @Test
  fun step1_2_contactSearchAndPerAppMessaging_stripsHonorificsMatchesPhoneticAndDetectsDuplicates() {
    val entries =
      listOf(
        "MD Salauddin" to "+8801711000111",
        "MD Salauddin" to "+8801711000111", // exact duplicate
        "Salauddin Ahmed" to "+8801811222333",
        "Karim Boss" to "+8801911444555",
      )

    listOf(
      "Salauddin",
      "Salauddin vai",
      "Salauddin bhai",
      "Salauddin boss",
      "Salauddin sir",
      "Salauddin manager",
      "Salauddin Sr",
      "সালাউদ্দিন",
    ).forEach { query ->
      val ranked = ContactFirstWordMatcher.rankMatches(query, entries)
      assertTrue("Query '$query' should match Salauddin contacts", ranked.isNotEmpty())
      assertTrue(
        "Query '$query' should rank MD Salauddin or Salauddin Ahmed",
        ranked.any { it.displayName.contains("Salauddin") },
      )
    }

    val analysis = ContactFirstWordMatcher.analyzeMatches("Salauddin", entries)
    assertEquals(2, analysis.uniqueCandidates.size)
    assertEquals(1, analysis.duplicateEntryCount)
    assertTrue(analysis.ambiguousMultipleCandidates)

    val prompt =
      ContactFirstWordMatcher.buildReadBackConfirmationPrompt(
        query = "Salauddin",
        matches = analysis.uniqueCandidates,
        actionLabelBn = "কল",
        duplicateCount = analysis.duplicateEntryCount,
      )
    assertTrue(prompt.contains("একাধিক কন্টাক্ট"))
    assertTrue(prompt.contains("ডুপ্লিকেট"))
    assertTrue(prompt.contains("confirmed=true"))

    val imoProf = MessageAgent.appSearchProfile("imo")
    val waProf = MessageAgent.appSearchProfile("whatsapp")
    val msgProf = MessageAgent.appSearchProfile("messenger")
    assertTrue(imoProf.supportsBottomSearchIcon && !imoProf.preferTopSearchBar)
    assertTrue(waProf.preferTopSearchBar && !waProf.supportsBottomSearchIcon)
    assertTrue(msgProf.preferTopSearchBar && !msgProf.supportsBottomSearchIcon)
  }

  @Test
  fun step1_3_temporalContextTodayRecencyUnderstandingAndDuplicateGuard() {
    val nowMs =
      java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Dhaka")).apply {
        set(2026, java.util.Calendar.DECEMBER, 2, 12, 0, 0)
        set(java.util.Calendar.MILLISECOND, 0)
      }.timeInMillis
    val snap = LxrTemporalContextHelper.capture(nowMs)
    assertTrue(snap.todayLabelBn.contains("আজ"))
    assertTrue(snap.yesterdayLabelBn.contains("গতকাল"))
    assertTrue(snap.previousDayLabelBn.contains("পূর্বের দিন"))
    assertEquals(7, snap.allDaysOfWeekEn.size)
    assertEquals(7, snap.allDaysOfWeekBn.size)
    assertTrue(
      snap.allDaysOfWeekEn.containsAll(
        listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"),
      ),
    )

    val todayEv =
      IncomingMessageEvent(
        eventKey = "ev_today_1",
        packageName = "com.whatsapp",
        appLabel = "WhatsApp",
        senderName = "MD Salauddin",
        messageText = "Urgent! ভাই মিটিং কখন?",
        suggestedReply = "",
        timestamp = nowMs - 10_000L,
        status = IncomingReplyStatus.PENDING_PERMISSION,
      )
    val yesterdayEv =
      todayEv.copy(
        eventKey = "ev_yest_1",
        messageText = "গতকালের পুরনো কথা",
        timestamp = nowMs - 24L * 60L * 60L * 1000L,
      )

    assertEquals(TemporalRecencyCategory.TODAY, LxrTemporalContextHelper.classifyTimestamp(todayEv.timestamp, nowMs))
    assertEquals(TemporalRecencyCategory.YESTERDAY, LxrTemporalContextHelper.classifyTimestamp(yesterdayEv.timestamp, nowMs))

    val defaultOnlyToday = LxrTemporalContextHelper.filterMessagesForBossQuery(listOf(todayEv, yesterdayEv), includePreviousDays = false, nowMs = nowMs)
    assertEquals(1, defaultOnlyToday.size)
    assertEquals("ev_today_1", defaultOnlyToday.first().eventKey)

    val withOld = LxrTemporalContextHelper.filterMessagesForBossQuery(listOf(todayEv, yesterdayEv), includePreviousDays = true, nowMs = nowMs)
    assertEquals(2, withOld.size)

    val understood = LxrMessageUnderstandingHelper.analyzeIncomingMessage(todayEv.senderName, todayEv.messageText)
    assertEquals("mixed", understood.language)
    assertTrue(understood.isUrgent)
    assertEquals("question", understood.intent)

    val uniqueRec = "Salauddin_V248_Dedup"
    assertFalse(RiyaRuntimeBridge.isDuplicateOutgoingToRecipient("WhatsApp", uniqueRec, "বস এখনই জানাচ্ছি"))
    RiyaRuntimeBridge.recordOutgoingMessage("WhatsApp", uniqueRec, "বস এখনই জানাচ্ছি")
    assertTrue(RiyaRuntimeBridge.isDuplicateOutgoingToRecipient("WhatsApp", uniqueRec, "বস এখনই জানাচ্ছি"))
  }

  @Test
  fun step2_backgroundTasksPersistPendingStepsAndPreventForgetOrDuplicateOnRestart() {
    assertEquals("Complete", LxrBackgroundTaskStatus.COMPLETED.canonicalStatusName())
    assertEquals("In Progress", LxrBackgroundTaskStatus.RUNNING.canonicalStatusName())
    assertEquals("Partial", LxrBackgroundTaskStatus.PARTIALLY_COMPLETED.canonicalStatusName())
    assertEquals("Failed", LxrBackgroundTaskStatus.FAILED.canonicalStatusName())
    assertEquals("Waiting for User", LxrBackgroundTaskStatus.WAITING_FOR_SYSTEM.canonicalStatusName())
    assertEquals("Blocked", LxrBackgroundTaskStatus.FAILED.canonicalStatusName(isBlocked = true))
    assertTrue(LxrBackgroundTaskManager.LONG_TASK_WAIT_NOTICE_BN.contains("তথ্যগুলো সংগ্রহ ও পরীক্ষা"))
    assertTrue(LxrBackgroundTaskManager.LONG_TASK_AUTO_COMPLETE_BN.contains("কাজটি সম্পন্ন করেছি"))

    val rec =
      LxrActivityRecord(
        taskId = "task_v248_persist",
        command = "deep_research",
        targetApp = "Web Research",
        currentOperation = "সম্পূর্ণ",
        status = LxrBackgroundTaskStatus.COMPLETED,
        progressPercent = 100,
        retrievedInfo = "বস, যাচাইকৃত ফলাফল প্রস্তুত।",
        startedAtMs = 1000L,
        completedAtMs = 2000L,
        pendingSteps = listOf("বসকে রিপোর্ট পাঠানো"),
        reportedToBoss = false,
      )
    val restored = LxrActivityRecord.fromJson(rec.toJson())
    assertEquals(listOf("বসকে রিপোর্ট পাঠানো"), restored.pendingSteps)
    assertFalse(restored.reportedToBoss)

    // Enqueue and finalize without a live completion listener -> simulates process termination before Boss hears it
    val taskA =
      LxrBackgroundTaskManager.enqueueBackgroundTask(
        ctx = ctx,
        command = "system_audit",
        targetApp = "LXR--AI",
        operation = "দীর্ঘ যাচাই",
        scheduleOsJob = false,
      )
    LxrBackgroundTaskManager.finalizeVerified(ctx, taskA.taskId, "বস, অডিট সম্পন্ন হয়েছে।")
    LxrBackgroundTaskManager.drainPendingCompletionNotices()

    // Simulate process restart by resetting memory cache without deleting file
    LxrBackgroundTaskManager.resetLoadedCacheForTesting()
    LxrBackgroundTaskManager.recoverInterruptedTasks(ctx)
    val postRestartPending = LxrBackgroundTaskManager.drainPendingCompletionNotices()
    assertTrue("Unreported completed task must re-queue after restart", postRestartPending.any { it.taskId == taskA.taskId })

    // Once marked reportedToBoss, subsequent restart MUST NOT duplicate notification or re-emit
    LxrBackgroundTaskManager.markReportedToBoss(ctx, taskA.taskId)
    LxrBackgroundTaskManager.resetLoadedCacheForTesting()
    LxrBackgroundTaskManager.recoverInterruptedTasks(ctx)
    val afterReportedDrain = LxrBackgroundTaskManager.drainPendingCompletionNotices()
    assertFalse("Reported task must never notify twice on restart", afterReportedDrain.any { it.taskId == taskA.taskId })
  }

  @Test
  fun step2_legacyAndSyncAndStaleTasksNeverCausePhantomMonologueLoops() {
    val nowMs = System.currentTimeMillis()
    // 1. Simulate pre-v2.48 legacy JSON records on Boss's phone (missing reportedToBoss & requiresCompletionReport)
    val legacyJsonArray =
      org.json.JSONArray()
        .put(
          org.json.JSONObject()
            .put("taskId", "legacy_task_1")
            .put("command", "get_live_location")
            .put("targetApp", "GPS / Maps")
            .put("currentOperation", "যাচাইকৃত সম্পন্ন")
            .put("status", "COMPLETED")
            .put("progressPercent", 100)
            .put("retrievedInfo", "পুরনো লোকেশন রিপোর্ট")
            .put("startedAtMs", nowMs - 60_000L)
            .put("completedAtMs", nowMs - 55_000L),
        )
        .put(
          org.json.JSONObject()
            .put("taskId", "stale_async_2")
            .put("command", "deep_research")
            .put("targetApp", "Web Research")
            .put("currentOperation", "যাচাইকৃত সম্পন্ন")
            .put("status", "COMPLETED")
            .put("progressPercent", 100)
            .put("retrievedInfo", "অনেক আগের পুরনো রিসার্চ")
            .put("startedAtMs", nowMs - 2L * 60L * 60L * 1000L)
            .put("completedAtMs", nowMs - 2L * 60L * 60L * 1000L)
            .put("reportedToBoss", false)
            .put("requiresCompletionReport", true),
        )
    java.io.File(ctx.filesDir, "lxr_activity_monitor.json").writeText(legacyJsonArray.toString(), Charsets.UTF_8)
    LxrBackgroundTaskManager.resetLoadedCacheForTesting()

    // 2. Also execute a synchronous tool call via recordAndVerifyToolExecution
    val syncOut =
      LxrBackgroundTaskManager.recordAndVerifyToolExecution(
        ctx = ctx,
        toolName = "web_search",
        args = org.json.JSONObject().put("query", "dhaka weather"),
      ) {
        "ঢাকা ২৯ ডিগ্রি সেলসিয়াস"
      }
    assertTrue(syncOut.contains("ঢাকা"))
    assertEquals(0, LxrBackgroundTaskManager.pendingCompletionNoticeCount())

    // 3. Simulate restart recovery -> NEITHER legacy task, NOR stale async task, NOR sync tool should queue!
    LxrBackgroundTaskManager.resetLoadedCacheForTesting()
    LxrBackgroundTaskManager.recoverInterruptedTasks(ctx, nowMs = nowMs)
    val recoveredNotices = LxrBackgroundTaskManager.drainPendingCompletionNotices(nowMs = nowMs)
    assertTrue("Legacy, sync, and stale tasks must NEVER queue phantom completion speech: $recoveredNotices", recoveredNotices.isEmpty())
    assertTrue(LxrBackgroundTaskManager.isAlreadyReportedToBoss(ctx, "legacy_task_1"))
    assertTrue(LxrBackgroundTaskManager.isAlreadyReportedToBoss(ctx, "stale_async_2"))

    // 4. Delivery guard blocks interruption during Boss speech, session settle, or cooldown & coalesces multiple notices
    assertFalse(
      com.example.service.LxrAsyncNoticeDeliveryGuard.canDeliverNow(
        ready = true,
        stopped = false,
        micMuted = false,
        isExecutingTool = false,
        waitingServerReply = false,
        activeTurnStarted = false,
        isAiSpeaking = false,
        isBossSpeaking = true,
        isTtsSpeaking = false,
        nowMs = nowMs,
        sessionStartMs = nowMs - 20_000L,
        lastNoticeSpokenAtMs = 0L,
      ),
    )
    assertFalse(
      com.example.service.LxrAsyncNoticeDeliveryGuard.canDeliverNow(
        ready = true,
        stopped = false,
        micMuted = false,
        isExecutingTool = false,
        waitingServerReply = false,
        activeTurnStarted = false,
        isAiSpeaking = false,
        isBossSpeaking = false,
        isTtsSpeaking = false,
        nowMs = nowMs,
        sessionStartMs = nowMs - 20_000L,
        lastNoticeSpokenAtMs = nowMs - 3_000L,
      ),
    )
    assertTrue(
      com.example.service.LxrAsyncNoticeDeliveryGuard.canDeliverNow(
        ready = true,
        stopped = false,
        micMuted = false,
        isExecutingTool = false,
        waitingServerReply = false,
        activeTurnStarted = false,
        isAiSpeaking = false,
        isBossSpeaking = false,
        isTtsSpeaking = false,
        nowMs = nowMs,
        sessionStartMs = nowMs - 20_000L,
        lastNoticeSpokenAtMs = nowMs - 15_000L,
      ),
    )

    val n1 =
      com.example.service.LxrTaskCompletionNotification(
        taskId = "fresh_1",
        command = "build_android_app",
        targetApp = "Builder",
        status = LxrBackgroundTaskStatus.COMPLETED,
        headlineBn = "প্রথম কাজ শেষ",
        detailBn = "ডিটেইল ১",
        timestampMs = nowMs - 5_000L,
      )
    val n2 = n1.copy(taskId = "fresh_2", targetApp = "Research", command = "deep_research", headlineBn = "দ্বিতীয় কাজ শেষ")
    val coalesced = com.example.service.LxrAsyncNoticeDeliveryGuard.coalesceFreshNotices(listOf(n1, n2), nowMs = nowMs)
    assertNotNull(coalesced)
    assertTrue(coalesced!!.headlineBn.contains("2টি কাজ সম্পন্ন"))
  }

  @Test
  fun step3And3_1_ownerVerificationAssetsDualGateRejectionAndPersistedProfile() {
    // 1. All 6 bundled owner reference images must exist & decode into descriptors cleanly
    val assets = LxrOwnerVerificationEngine.listBundledOwnerReferenceAssets(ctx)
    assertEquals(6, assets.size)
    val descriptors = LxrOwnerVerificationEngine.loadReferenceDescriptors(ctx)
    assertEquals(6, descriptors.size)

    // 2. Verbal-only creator/owner claims MUST NOT be accepted
    assertTrue(LxrOwnerVerificationEngine.containsVerbalOwnerClaim("আমি তোমার creator"))
    assertTrue(LxrOwnerVerificationEngine.containsVerbalOwnerClaim("I am your owner"))

    // 3. Name matching checks
    assertTrue(LxrOwnerVerificationEngine.matchesGenuineOwnerName("মোঃ উজ্জ্বল হোসেন"))
    assertTrue(LxrOwnerVerificationEngine.matchesGenuineOwnerName("MD UJJAL HOSSAIN"))
    assertFalse(LxrOwnerVerificationEngine.matchesGenuineOwnerName("Unknown Person"))

    // 4. Dual Gate: right face score + wrong name -> REJECTED_MISMATCH with exact polite rejection
    val wrongNameRes =
      LxrOwnerVerificationEngine.evaluateVerificationSignals(
        ctx = ctx,
        claimedName = "Karim Ahmed",
        faceSimilarityScore = 0.90f,
        faceVisibleInFrame = true,
        matchedReferenceAsset = "owner_1.jpg",
      )
    assertEquals(OwnerVerificationStatus.REJECTED_MISMATCH, wrongNameRes.status)
    assertFalse(wrongNameRes.ownerPrivilegeGranted)
    assertEquals(LxrOwnerVerificationEngine.POLITE_REJECTION_BN, wrongNameRes.messageBn)

    // 5. Dual Gate: right name + wrong/non-matching face -> REJECTED_MISMATCH with exact polite rejection
    val wrongFaceRes =
      LxrOwnerVerificationEngine.evaluateVerificationSignals(
        ctx = ctx,
        claimedName = "MD UJJAL HOSSAIN",
        faceSimilarityScore = 0.25f,
        faceVisibleInFrame = true,
        matchedReferenceAsset = null,
      )
    assertEquals(OwnerVerificationStatus.REJECTED_MISMATCH, wrongFaceRes.status)
    assertFalse(wrongFaceRes.ownerPrivilegeGranted)
    assertEquals(LxrOwnerVerificationEngine.POLITE_REJECTION_BN, wrongFaceRes.messageBn)

    // 6. Camera / technical failure must return TECHNICAL_UNAVAILABLE honestly, never guessing
    val techErrRes =
      LxrOwnerVerificationEngine.evaluateVerificationSignals(
        ctx = ctx,
        claimedName = "MD UJJAL HOSSAIN",
        faceSimilarityScore = null,
        faceVisibleInFrame = false,
        matchedReferenceAsset = null,
        technicalErrorReasonBn = "CAMERA পারমিশন চালু নেই",
      )
    assertEquals(OwnerVerificationStatus.TECHNICAL_UNAVAILABLE, techErrRes.status)
    assertFalse(techErrRes.ownerPrivilegeGranted)

    // 7. Sensitive privilege requires secondary LockVault PIN/Pattern when enabled
    Store.setPhoneLockType(ctx, ScreenLockType.PIN)
    Store.setPhonePin(ctx, "2480")
    val missingSecAuth =
      LxrOwnerVerificationEngine.evaluateVerificationSignals(
        ctx = ctx,
        claimedName = "MD UJJAL HOSSAIN",
        faceSimilarityScore = 0.88f,
        faceVisibleInFrame = true,
        matchedReferenceAsset = "owner_1.jpg",
        secondaryCredential = "0000",
        requireSecondaryAuthForSensitivePrivilege = true,
      )
    assertEquals(OwnerVerificationStatus.SECONDARY_AUTH_REQUIRED, missingSecAuth.status)
    assertFalse(missingSecAuth.ownerPrivilegeGranted)

    // 8. Genuine Dual Gate + Secondary LockVault Credential -> VERIFIED_OWNER & Persisted!
    val verifiedRes =
      LxrOwnerVerificationEngine.evaluateVerificationSignals(
        ctx = ctx,
        claimedName = "মোঃ উজ্জ্বল হোসেন",
        faceSimilarityScore = 0.88f,
        faceVisibleInFrame = true,
        matchedReferenceAsset = "owner_1.jpg",
        secondaryCredential = "2480",
        requireSecondaryAuthForSensitivePrivilege = true,
      )
    assertEquals(OwnerVerificationStatus.VERIFIED_OWNER, verifiedRes.status)
    assertTrue(verifiedRes.ownerPrivilegeGranted)
    assertTrue(verifiedRes.faceVerified)
    assertTrue(verifiedRes.nameVerified)
    assertTrue(verifiedRes.secondaryAuthVerified)

    val loadedProfile = LxrOwnerVerificationEngine.loadVerifiedProfile(ctx)
    assertNotNull(loadedProfile)
    assertEquals("মোঃ উজ্জ্বল হোসেন", loadedProfile?.ownerNameBn)
    assertEquals("MD UJJAL HOSSAIN", loadedProfile?.ownerNameEn)
    assertEquals(6, loadedProfile?.referenceCount)

    // 9. Resetting Owner Profile requires valid Owner Authentication
    val (badResetOk, _) = LxrOwnerVerificationEngine.resetOwnerProfileWithAuth(ctx, "9999")
    assertFalse(badResetOk)
    assertNotNull(LxrOwnerVerificationEngine.loadVerifiedProfile(ctx))

    val (goodResetOk, _) = LxrOwnerVerificationEngine.resetOwnerProfileWithAuth(ctx, "2480")
    assertTrue(goodResetOk)
    assertNull(LxrOwnerVerificationEngine.loadVerifiedProfile(ctx))

    // 10. Never auto-unlock locked phone for owner claim before verification
    assertFalse(UnlockPolicyGuard.shouldAttemptAutoUnlockBeforeTool("verify_owner_identity", genuinelyLocked = true))
  }

  @Test
  fun step4And6_personaIntegrityAndHonestCapabilityInspector() {
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("THINK -> ANALYZE -> DECIDE -> EXECUTE -> VERIFY -> RESPOND"))
    assertTrue(RiyaPersona.CREATOR_IDENTITY_BN.contains("মোঃ উজ্জল হোসেন"))
    val cap = RiyaPersona.CAPABILITIES_A_TO_Z_BN
    assertFalse(cap.contains("আপনি"))
    assertFalse(cap.contains("আপনার"))
    assertFalse(cap.contains("বলুন"))
    assertFalse(cap.contains("Priya"))
    assertFalse(cap.contains("Riya"))

    val report = LxrCapabilityInspector.inspectLive(ctx)
    val ownerCap = report.items.firstOrNull { it.id == "owner_identity_verification" }
    assertNotNull(ownerCap)
    assertTrue(ownerCap!!.detailBn.contains("6টি"))

    val multiAgentCap = report.items.firstOrNull { it.id == "multi_agent_critical_network" }
    assertNotNull(multiAgentCap)
    // In offline Robolectric without API key, it must NOT falsely report FULLY_OPERATIONAL
    assertTrue(multiAgentCap!!.availability != LxrCapabilityAvailability.FULLY_OPERATIONAL)
  }
}
