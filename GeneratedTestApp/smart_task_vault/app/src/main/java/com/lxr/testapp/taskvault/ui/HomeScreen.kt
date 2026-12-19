package com.lxr.testapp.taskvault.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lxr.testapp.taskvault.data.AppItemRecord

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  appTitle: String,
  items: List<AppItemRecord>,
  activeFilter: String,
  showCompleted: Boolean,
  statusMessage: String?,
  errorMessage: String?,
  onFilterChange: (String) -> Unit,
  onAddClick: () -> Unit,
  onEditClick: (Long) -> Unit,
  onToggleDone: (AppItemRecord) -> Unit,
  onDeleteConfirm: (AppItemRecord) -> Unit,
  onSettingsClick: () -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var pendingDelete by remember { mutableStateOf<AppItemRecord?>(null) }

  val visibleItems = remember(items, searchQuery, activeFilter, showCompleted) {
    items.filter { rec ->
      val filterOk = when (activeFilter) {
        "ACTIVE" -> !rec.isDone
        "DONE" -> rec.isDone
        else -> showCompleted || !rec.isDone
      }
      val q = searchQuery.trim()
      val searchOk = q.isEmpty() ||
        rec.title.contains(q, ignoreCase = true) ||
        rec.details.contains(q, ignoreCase = true) ||
        rec.category.contains(q, ignoreCase = true)
      filterOk && searchOk
    }
  }

  val doneCount = remember(items) { items.count { it.isDone } }
  val activeCount = items.size - doneCount

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(appTitle, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
              "Total: ${items.size} | Active: $activeCount | Done: $doneCount",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(onClick = onSettingsClick) {
            Icon(Icons.Filled.Settings, contentDescription = "Open Settings")
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(onClick = onAddClick) {
        Icon(Icons.Filled.Add, contentDescription = "Add New Item")
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (!errorMessage.isNullOrBlank()) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
          Text(
            text = errorMessage,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      } else if (!statusMessage.isNullOrBlank()) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
          Text(
            text = statusMessage,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search items, notes, or category") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("ALL" to "All", "ACTIVE" to "Active", "DONE" to "Done").forEach { (code, label) ->
          FilterChip(
            selected = activeFilter == code,
            onClick = { onFilterChange(code) },
            label = { Text(label) },
          )
        }
      }

      if (visibleItems.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text("No saved items match your view.", style = MaterialTheme.typography.titleMedium)
          Spacer(Modifier.height(6.dp))
          Text("Tap + to create a persistent SQLite record.", style = MaterialTheme.typography.bodySmall)
        }
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(visibleItems, key = { it.id }) { rec ->
            Card(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onEditClick(rec.id) },
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(onClick = { onToggleDone(rec) }) {
                  Icon(
                    imageVector = if (rec.isDone) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = "Toggle completion",
                    tint = if (rec.isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = rec.title,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (rec.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (rec.details.isNotBlank()) {
                    Text(
                      text = rec.details,
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Text(
                    text = rec.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                IconButton(onClick = { pendingDelete = rec }) {
                  Icon(Icons.Filled.Delete, contentDescription = "Delete item")
                }
              }
            }
          }
        }
      }
    }
  }

  val toDelete = pendingDelete
  if (toDelete != null) {
    AlertDialog(
      onDismissRequest = { pendingDelete = null },
      title = { Text("Delete Record?") },
      text = { Text("Remove '${toDelete.title}' permanently from local SQLite storage?") },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteConfirm(toDelete)
            pendingDelete = null
          },
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
      },
    )
  }
}