package com.example

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.data.HomeTheme
import com.example.data.LxrCapabilityRegistry
import com.example.data.Store
import com.example.service.LxrCapabilityInspector
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import java.util.concurrent.atomic.AtomicBoolean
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
class LxrV264UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    Store.clear(ctx)
  }

  @After
  fun tearDown() {
    Store.clear(ctx)
  }

  @Test
  fun version264_inPlacePackageAndMetadata_preserveExistingInstallCompatibility() {
    assertTrue(BuildConfig.VERSION_CODE >= 82)
    assertTrue(BuildConfig.VERSION_NAME.startsWith("2.6"))
    assertEquals("com.aistudio.riyaai.krmxvp", BuildConfig.APPLICATION_ID)
    assertTrue(RiyaPersona.TEXT.contains("v2.64.0"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.64.0"))
    assertEquals(4, HomeTheme.entries.size)
  }

  @Test
  fun speakableCapabilitySummary_teachesFullAtoZCapabilitiesWithoutMarkdown() {
    val staticSpeakable = RiyaPersona.SPEAKABLE_CAPABILITIES_SUMMARY_BN
    assertTrue(staticSpeakable.contains("L.X.R"))
    assertTrue(staticSpeakable.contains("AI Girlfriend"))
    assertTrue(staticSpeakable.contains("৪টি লাইভ থিম"))
    assertTrue(staticSpeakable.contains("১৫টি জেনারেল স্পেশালিস্ট এজেন্ট"))
    assertTrue(staticSpeakable.contains("১৬টি ইউটিউব স্পেশালিস্ট এজেন্ট"))
    assertFalse(staticSpeakable.contains("**"))
    assertFalse(staticSpeakable.contains("##"))

    val liveSpeakable = LxrCapabilityInspector.buildSpeakableCapabilitySummaryBn(ctx)
    assertTrue(liveSpeakable.contains("L.X.R"))
    assertTrue(liveSpeakable.contains("৪টি লাইভ হোম থিম"))
    assertTrue(liveSpeakable.contains("AI Girlfriend"))
    assertTrue(liveSpeakable.contains("১৬টি ইউটিউব"))
    assertFalse(liveSpeakable.contains("**"))
    assertFalse(liveSpeakable.contains("##"))

    val personalityCap =
      LxrCapabilityRegistry.buildAllCapabilities(ctx).firstOrNull { it.id == "core_personality_modes" }
    assertTrue(personalityCap != null && personalityCap.titleEn.contains("4 Live Themes"))
  }

  @Test
  fun aboutPage_displaysVersion264AndConciseUpdatedFeatures() {
    val backPressed = AtomicBoolean(false)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = { backPressed.set(true) }, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("about_page_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_poster_image").assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_version_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("Version\n${BuildConfig.VERSION_NAME}").assertIsDisplayed()
    assertTrue(composeTestRule.onAllNodesWithText("About L.X.R").fetchSemanticsNodes().isEmpty())

    composeTestRule.onNodeWithTag("about_read_aloud_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_a_to_z_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Moods & 4 Live Themes").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("about_back_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(backPressed.get())
  }
}
