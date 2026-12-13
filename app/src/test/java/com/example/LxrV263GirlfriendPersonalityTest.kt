package com.example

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
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.LxrCapabilityRegistry
import com.example.data.LxrPersonalityMode
import com.example.data.LxrStructuredMemoryManager
import com.example.data.RiyaState
import com.example.data.Store
import com.example.service.LxrCognitiveBrain
import com.example.service.RiyaVoiceManager
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.ProfileAndPersonalityPage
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
class LxrV263GirlfriendPersonalityTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    ctx.getSharedPreferences("lxr", Context.MODE_PRIVATE).edit().clear().commit()
    ctx.getSharedPreferences("lxr_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    Store.clear(ctx)
    RiyaState.jarvisModeActive.value = false
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
  }

  @After
  fun tearDown() {
    Store.clear(ctx)
    RiyaState.jarvisModeActive.value = false
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
  }

  @Test
  fun existingFourPersonalitiesAndJarvisMode_areUnchanged() {
    assertEquals(5, LxrPersonalityMode.entries.size)
    assertEquals("Care mode", LxrPersonalityMode.CARE.titleEn)
    assertEquals("Extra caring partner", LxrPersonalityMode.EXTRA_CARING.titleEn)
    assertEquals("Boss mode", LxrPersonalityMode.BOSS.titleEn)
    assertEquals("Friend mode", LxrPersonalityMode.FRIEND.titleEn)
    assertEquals("AI Girlfriend", LxrPersonalityMode.GIRLFRIEND.titleEn)

    val careDirective = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.CARE)
    val extraDirective = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.EXTRA_CARING)
    val bossDirective = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.BOSS)
    val friendDirective = RiyaPersona.buildPersonalityDirectiveBn(LxrPersonalityMode.FRIEND)

    assertTrue(careDirective.contains("CARE MODE"))
    assertTrue(extraDirective.contains("EXTRA CARING PARTNER"))
    assertTrue(bossDirective.contains("BOSS MODE"))
    assertTrue(friendDirective.contains("FRIEND MODE"))

    // Non-Girlfriend modes preserve existing non-AI persona rewriting
    val rewrittenNonGf = RiyaVoiceManager.validateAndNormalizeSpeechOutput("আমি একজন AI", preserveAiTransparency = false)
    assertFalse(rewrittenNonGf.contains("AI"))

    // Capability registry lists all 5 personalities
    val cap = LxrCapabilityRegistry.buildAllCapabilities(ctx).firstOrNull { it.id == "core_personality_modes" }
    assertNotNull(cap)
    assertTrue(cap!!.titleEn.contains("5 Personality Modes"))
    assertTrue(cap.titleEn.contains("AI Girlfriend"))
  }

  @Test
  fun girlfriendPersonality_directiveHasJaanAiTransparency10MotivationsAndTaskShift() {
    val directive =
      RiyaPersona.buildPersonalityDirectiveBn(
        mode = LxrPersonalityMode.GIRLFRIEND,
        ownerDisplayName = "জান",
        aiSpokenName = "Muskan",
        customInstructions = "Speak softly and encourage my YouTube study channel.",
        greetingStyle = "Hi, {nickname} — I'm {assistant}.",
      )
    assertTrue(directive.contains("5TH MODE — AI GIRLFRIEND"))
    assertTrue(directive.contains("Muskan"))
    assertTrue(directive.contains("জান"))
    assertTrue(directive.contains("Jaan"))
    assertTrue(directive.contains("PRACTICAL TASK MODE SHIFT"))
    assertTrue(directive.contains("AI TRANSPARENCY RULE"))
    assertTrue(directive.contains("10 CONTEXTUAL MOTIVATION PILLARS"))
    assertTrue(directive.contains("Speak softly and encourage my YouTube study channel."))

    // Verify 10 motivation pillars & detector
    assertEquals(10, RiyaPersona.GirlfriendMotivationArea.entries.size)
    assertEquals(
      RiyaPersona.GirlfriendMotivationArea.VIDEO_CHANNEL_GROWTH,
      RiyaPersona.detectGirlfriendMotivationArea("আমার চ্যানেল গ্রোথ নিয়ে একটু চিন্তায় আছি"),
    )
    assertEquals(
      RiyaPersona.GirlfriendMotivationArea.PROJECT_FAILURE_RECOVERY,
      RiyaPersona.detectGirlfriendMotivationArea("আজকের প্রজেক্টটা পুরো failed হয়ে গেছে"),
    )
    assertEquals(
      RiyaPersona.GirlfriendMotivationArea.CELEBRATE_MILESTONES,
      RiyaPersona.detectGirlfriendMotivationArea("আমরা ১০ হাজার milestone জিতেছি!"),
    )

    // AI transparency must NOT be scrubbed when preserveAiTransparency = true
    val honestBn = RiyaVoiceManager.validateAndNormalizeSpeechOutput("আমি একজন AI সঙ্গী, তবে মন থেকে জান-এর পাশে আছি।", preserveAiTransparency = true)
    assertTrue(honestBn.contains("AI"))
    val honestEn = RiyaVoiceManager.validateAndNormalizeSpeechOutput("I am an AI companion, Jaan.", preserveAiTransparency = true)
    assertTrue(honestEn.contains("AI companion"))
  }

  @Test
  fun switchingAndMemoryIsolation_preventsGirlfriendAndBossJarvisCrossLeakage() {
    // Switch to Girlfriend and verify JARVIS mode is cleanly deactivated
    Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
    assertTrue(Store.isJarvisModeActive(ctx))
    Store.activatePersonalityModeAndSyncExecution(ctx, LxrPersonalityMode.GIRLFRIEND)
    assertFalse(Store.isJarvisModeActive(ctx))
    assertEquals(LxrPersonalityMode.GIRLFRIEND, Store.personalityMode(ctx))
    assertEquals("girlfriend", Store.activePersonalityScopeId(ctx))

    // Store Girlfriend conversation turn + structured turn
    Store.rememberForScope(ctx, "Hi, Jaan! মনটা কেমন আছে সোনার জান?", LxrPersonalityMode.GIRLFRIEND.id)
    LxrStructuredMemoryManager.appendConversationTurn(
      context = ctx,
      speaker = "LXR",
      text = "হ্যাঁ জান, আজ ইউটিউব ভিডিও নিয়ে সুন্দর পরিকল্পনা করবো!",
      conversationId = "gf_conv_1",
      sessionId = "gf_sess_1",
      personalityScope = LxrPersonalityMode.GIRLFRIEND.id,
    )

    // Store Boss / JARVIS tactical turn
    Store.rememberForScope(ctx, "বস, Gradle build status ready.", LxrPersonalityMode.BOSS.id)
    Store.rememberForScope(ctx, "JARVIS security audit completed.", "jarvis")

    // Verify BOSS scope cannot see GIRLFRIEND entries
    val bossRecent = Store.recentForScope(ctx, LxrPersonalityMode.BOSS.id)
    assertTrue(bossRecent.contains("Gradle build status"))
    assertFalse(bossRecent.contains("সোনার জান"))
    assertFalse(bossRecent.contains("Hi, Jaan"))

    // Verify JARVIS scope cannot see GIRLFRIEND entries
    val jarvisRecent = Store.recentForScope(ctx, "jarvis")
    assertTrue(jarvisRecent.contains("JARVIS security audit"))
    assertFalse(jarvisRecent.contains("সোনার জান"))

    // Verify GIRLFRIEND scope sees GIRLFRIEND entries and NOT BOSS/JARVIS entries
    val gfRecent = Store.recentForScope(ctx, LxrPersonalityMode.GIRLFRIEND.id)
    assertTrue(gfRecent.contains("Hi, Jaan"))
    assertFalse(gfRecent.contains("Gradle build status"))
    assertFalse(gfRecent.contains("JARVIS security audit"))

    // First-ever activation greeting respects GIRLFRIEND template when active
    Store.setCompletedFirstEverVoiceGreeting(ctx, false)
    Store.setPersonalityAssistantName(ctx, LxrPersonalityMode.GIRLFRIEND, "Yesmin")
    Store.setPersonalityUserNickname(ctx, LxrPersonalityMode.GIRLFRIEND, "Jaan")
    val opening = LxrCognitiveBrain.classifyActivationAndOpening(ctx)
    assertTrue(opening.shouldSpeakOpeningGreeting)
    assertTrue(opening.greetingTextBn.contains("Jaan"))
    assertTrue(opening.greetingTextBn.contains("Yesmin"))
  }

  @Test
  fun profileAndPersonalityUi_displaysFiveModesAndPersistsCustomizationAndReset() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        ProfileAndPersonalityPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()

    // All 5 personality rows exist
    composeTestRule.onNodeWithTag("personality_mode_care").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("personality_mode_extra_caring").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("personality_mode_boss").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("personality_mode_friend").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("personality_mode_girlfriend").performScrollTo().assertIsDisplayed()

    // Activate 5th personality AI Girlfriend
    composeTestRule.onNodeWithTag("personality_mode_girlfriend").performClick()
    composeTestRule.waitForIdle()
    assertEquals(LxrPersonalityMode.GIRLFRIEND, Store.personalityMode(ctx))

    // Scroll LazyColumn to Per-Personality Customization item (index 3)
    composeTestRule.onNodeWithTag("profile_personality_page").performScrollToIndex(3)
    composeTestRule.waitForIdle()

    // Customize assistant name, nickname, greeting, custom instructions
    composeTestRule.onNodeWithTag("personality_assistant_name_input").performScrollTo().performTextReplacement("Muskan")
    composeTestRule.onNodeWithTag("personality_nickname_input").performScrollTo().performTextReplacement("Jaan")
    composeTestRule.onNodeWithTag("personality_greeting_input").performScrollTo().performTextReplacement("Hey {nickname}, {assistant} is here for you!")
    composeTestRule.onNodeWithTag("personality_custom_instructions_input").performScrollTo().performTextReplacement("Motivate me daily.")
    composeTestRule.onNodeWithTag("personality_apply_custom_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals("Muskan", Store.personalityAssistantName(ctx, LxrPersonalityMode.GIRLFRIEND))
    assertEquals("Jaan", Store.personalityUserNickname(ctx, LxrPersonalityMode.GIRLFRIEND))
    assertEquals("Motivate me daily.", Store.personalityCustomInstructions(ctx, LxrPersonalityMode.GIRLFRIEND))
    composeTestRule.onNodeWithTag("personality_live_preview_text").performScrollTo()
    composeTestRule.onNodeWithText("Hey Jaan, Muskan is here for you!").assertIsDisplayed()

    // Reset back to defaults
    composeTestRule.onNodeWithTag("personality_reset_default_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("জান", Store.personalityUserNickname(ctx, LxrPersonalityMode.GIRLFRIEND))
    assertEquals("", Store.personalityCustomInstructions(ctx, LxrPersonalityMode.GIRLFRIEND))
  }
}
