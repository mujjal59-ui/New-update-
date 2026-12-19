package com.lxr.testapp.taskvault.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lxr.testapp.taskvault.data.AppItemRecord

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
  existingItem: AppItemRecord?,
  onBack: () -> Unit,
  onSave: (title: String, details: String, category: String, isDone: Boolean) -> String?,
  onDelete: ((Long) -> Unit)?,
) {
  var title by remember(existingItem?.id) { mutableStateOf(existingItem?.title.orEmpty()) }
  var details by remember(existingItem?.id) { mutableStateOf(existingItem?.details.orEmpty()) }
  var category by remember(existingItem?.id) { mutableStateOf(existingItem?.category ?: "General") }
  var isDone by remember(existingItem?.id) { mutableStateOf(existingItem?.isDone ?: false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  val categories = listOf("General", "Work", "Personal", "Finance")

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(if (existingItem == null) "Create Record" else "Edit Record") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          if (existingItem != null && onDelete != null) {
            IconButton(onClick = { onDelete(existingItem.id) }) {
              Icon(Icons.Filled.Delete, contentDescription = "Delete Record")
            }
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
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedTextField(
        value = title,
        onValueChange = {
          title = it
          validationError = null
        },
        label = { Text("Title (required)") },
        isError = validationError != null,
        supportingText = {
          Text(validationError ?: "${title.length}/80 characters")
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = details,
        onValueChange = { if (it.length <= 1000) details = it },
        label = { Text("Details / Notes") },
        supportingText = { Text("${details.length}/1000 characters") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )

      Text("Category", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { cat ->
          FilterChip(
            selected = category == cat,
            onClick = { category = cat },
            label = { Text(cat) },
          )
        }
      }

      if (existingItem != null) {
        FilterChip(
          selected = isDone,
          onClick = { isDone = !isDone },
          label = { Text(if (isDone) "Status: Completed" else "Status: Active") },
        )
      }

      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onBack,
          modifier = Modifier.weight(1f),
        ) { Text("Cancel") }

        Button(
          onClick = {
            val clean = title.trim()
            if (clean.length < 2) {
              validationError = "Please enter at least 2 characters for the title."
            } else if (clean.length > 80) {
              validationError = "Title must be 80 characters or fewer."
            } else {
              val saveErr = onSave(clean, details.trim(), category, isDone)
              if (saveErr != null) {
                validationError = saveErr
              }
            }
          },
          modifier = Modifier.weight(1f),
        ) { Text(if (existingItem == null) "Save" else "Update") }
      }
    }
  }
}