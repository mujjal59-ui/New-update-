package com.example

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RiyaPersona
import com.example.builder.AppBuilderViewModel
import com.example.data.HomeTheme
import com.example.data.LxrPersonalityMode
import com.example.data.ReplyDelayOption
import com.example.data.ReplyLimitOption
import com.example.data.RiyaState
import com.example.data.Store
import com.example.ui.AboutPage
import com.example.ui.CYBER_BLUE
import com.example.ui.CYBER_RED
import com.example.ui.LxrAppBuilderWorkspace
import com.example.ui.LxrSplashAndLaunchOverlay
import com.example.ui.LxrVoiceModelPopupDialog
import com.example.ui.ReplyDelayLimitPanel
import com.example.ui.RiyaChatDialog
import com.example.ui.SettingsPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class LxrV272UpdateTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var ctx: Context
  private lateinit var app: Application

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    ctx = app
    Store.clear(ctx)
  }

  @After
  fun tearDown() {
    Store.clear(ctx)
    RiyaState.personalityMode.value = LxrPersonalityMode.CARE
    RiyaState.homeThemeIndex.value = HomeTheme.LXR_STUDIO.id
    RiyaState.running.value = false
  }

  @Test
  fun v2702_versionMetadataAndAboutPage_reflectBuild90() {
    assertEquals(91, BuildConfig.VERSION_CODE)
    assertEquals("2.70.3", BuildConfig.VERSION_NAME)
    assertTrue(RiyaPersona.TEXT.contains("v2.70.3"))
    assertTrue(RiyaPersona.DIRECTIVES_V2.contains("v2.70.3"))

    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        AboutPage(back = {}, versionName = BuildConfig.VERSION_NAME)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Version 2.70.3 (build 91)").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun splashOverlay_removesTopBrandBanner_whilePreservingLoadingRingAndSkipButton() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LxrSplashAndLaunchOverlay(onSplashFinished = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lxr_splash_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_brand_banner").assertDoesNotExist()
    composeTestRule.onNodeWithTag("splash_loading_label").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_skip_button").assertIsDisplayed()
  }

  @Test
  fun frostedUiComponents_renderVoiceSelectorChatSettingsDelayPanelAndBuilderCleanly() {
    val activeModel = Store.liveVoiceModelOption(ctx)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LxrVoiceModelPopupDialog(
          activeModelId = activeModel.id,
          onSelectModel = {},
          onDismiss = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("voice_model_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_model_option_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_model_close_btn").assertIsDisplayed()
  }

  @Test
  fun frostedChatDialog_rendersInputAndSendControls() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        RiyaChatDialog(close = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_send_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_clear_btn").assertIsDisplayed()
  }

  @Test
  fun frostedDelayPanelSettingsAndBuilder_renderKeyInteractiveTags() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
          ReplyDelayLimitPanel(
            selectedDelay = ReplyDelayOption.INSTANT,
            selectedLimit = ReplyLimitOption.UNLIMITED,
            onSelectDelay = {},
            onSelectLimit = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("reply_delay_limit_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("reply_delay_selected_text").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("reply_limit_selected_text").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun builderWorkspace_rendersCleanlyAfterFrostedUpgrade() {
    val vm = AppBuilderViewModel(app)
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        LxrAppBuilderWorkspace(back = {}, onNavigate = {}, vm = vm)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("builder_tab_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("builder_tab_lxr_termux").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun settingsPage_rendersCleanlyAfterFrostedUpgrade() {
    composeTestRule.setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = CYBER_RED, secondary = CYBER_BLUE)) {
        SettingsPage(back = {}, onNavigate = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
  }
}
