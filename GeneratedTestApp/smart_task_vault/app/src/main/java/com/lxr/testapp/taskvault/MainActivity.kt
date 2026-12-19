package com.lxr.testapp.taskvault

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.lxr.testapp.taskvault.data.AppDatabaseHelper
import com.lxr.testapp.taskvault.data.AppSettingsStore
import com.lxr.testapp.taskvault.ui.AppNavGraph

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      val db = remember { AppDatabaseHelper(applicationContext) }
      val settingsStore = remember { AppSettingsStore(applicationContext) }
      var settings by remember { mutableStateOf(settingsStore.load()) }

      DisposableEffect(db) {
        onDispose { runCatching { db.close() } }
      }

      val scheme =
        if (settings.darkTheme) {
          darkColorScheme(
            primary = Color(0xFF00E5FF),
            secondary = Color(0xFFA855F7),
          )
        } else {
          lightColorScheme(
            primary = Color(0xFF00E5FF),
            secondary = Color(0xFFA855F7),
          )
        }

      MaterialTheme(colorScheme = scheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
          AppNavGraph(
            appTitle = "Smart Task Vault",
            db = db,
            settingsStore = settingsStore,
            settings = settings,
            onSettingsUpdated = { settings = it },
          )
        }
      }
    }
  }
}