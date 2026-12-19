package com.lxr.testapp.taskvault.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lxr.testapp.taskvault.data.AppDatabaseHelper
import com.lxr.testapp.taskvault.data.AppSettingsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  settings: AppSettingsState,
  recordCount: Int,
  onBack: () -> Unit,
  onDarkThemeChange: (Boolean) -> Unit,
  onShowCompletedChange: (Boolean) -> Unit,
  onDefaultFilterChange: (String) -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Settings") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Card(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(Modifier.weight(1f)) {
            Text("Dark Theme", fontWeight = FontWeight.SemiBold)
            Text("Persisted in SharedPreferences", style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = settings.darkTheme, onCheckedChange = onDarkThemeChange)
        }
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(Modifier.weight(1f)) {
            Text("Show Completed Items", fontWeight = FontWeight.SemiBold)
            Text("Controls default Home list visibility", style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = settings.showCompleted, onCheckedChange = onShowCompletedChange)
        }
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("Default Filter", fontWeight = FontWeight.SemiBold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All", "ACTIVE" to "Active", "DONE" to "Done").forEach { (code, label) ->
              FilterChip(
                selected = settings.defaultFilter == code,
                onClick = { onDefaultFilterChange(code) },
                label = { Text(label) },
              )
            }
          }
        }
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text("Persistent Storage Diagnostics", fontWeight = FontWeight.SemiBold)
          Text("DB File: ${AppDatabaseHelper.DATABASE_NAME}", style = MaterialTheme.typography.bodySmall)
          Text("Schema Version: v${AppDatabaseHelper.DATABASE_VERSION} (migration ready)", style = MaterialTheme.typography.bodySmall)
          Text("Stored Records: $recordCount", style = MaterialTheme.typography.bodySmall)
          Text("Summary: Multi-screen persistent task and note manager with SQLite CRUD and settings.", style = MaterialTheme.typography.bodySmall)
        }
      }
    }
  }
}