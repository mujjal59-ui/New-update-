package com.lxr.testapp.taskvault.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lxr.testapp.taskvault.data.AppDatabaseHelper
import com.lxr.testapp.taskvault.data.AppSettingsState
import com.lxr.testapp.taskvault.data.AppSettingsStore

object AppRoutes {
  const val HOME = "home"
  const val EDITOR = "editor/{itemId}"
  const val SETTINGS = "settings"
  fun editorRoute(itemId: Long = -1L): String = "editor/$itemId"
}

@Composable
fun AppNavGraph(
  appTitle: String,
  db: AppDatabaseHelper,
  settingsStore: AppSettingsStore,
  settings: AppSettingsState,
  onSettingsUpdated: (AppSettingsState) -> Unit,
) {
  val navController = rememberNavController()
  var items by remember { mutableStateOf(db.getAllItems().getOrDefault(emptyList())) }
  var activeFilter by remember(settings.defaultFilter) { mutableStateOf(settings.defaultFilter) }
  var statusMsg by remember { mutableStateOf<String?>(null) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  fun reload(successBanner: String? = null) {
    db.getAllItems()
      .onSuccess {
        items = it
        errorMsg = null
        if (successBanner != null) statusMsg = successBanner
      }
      .onFailure {
        errorMsg = "Database read error: ${it.message ?: "unknown"}"
      }
  }

  NavHost(navController = navController, startDestination = AppRoutes.HOME) {
    composable(AppRoutes.HOME) {
      HomeScreen(
        appTitle = appTitle,
        items = items,
        activeFilter = activeFilter,
        showCompleted = settings.showCompleted,
        statusMessage = statusMsg,
        errorMessage = errorMsg,
        onFilterChange = { activeFilter = it },
        onAddClick = { navController.navigate(AppRoutes.editorRoute(-1L)) },
        onEditClick = { id -> navController.navigate(AppRoutes.editorRoute(id)) },
        onToggleDone = { rec ->
          db.toggleDone(rec.id, !rec.isDone)
            .onSuccess { reload(if (!rec.isDone) "Marked completed." else "Marked active.") }
            .onFailure { errorMsg = "Update failed: ${it.message}" }
        },
        onDeleteConfirm = { rec ->
          db.deleteItem(rec.id)
            .onSuccess { reload("Record deleted.") }
            .onFailure { errorMsg = "Delete failed: ${it.message}" }
        },
        onSettingsClick = { navController.navigate(AppRoutes.SETTINGS) },
      )
    }

    composable(
      route = AppRoutes.EDITOR,
      arguments = listOf(navArgument("itemId") { type = NavType.LongType; defaultValue = -1L }),
    ) { entry ->
      val itemId = entry.arguments?.getLong("itemId") ?: -1L
      val existing = if (itemId > 0L) db.getItemById(itemId).getOrNull() else null
      EditorScreen(
        existingItem = existing,
        onBack = { navController.popBackStack() },
        onSave = { title, details, category, isDone ->
          val result =
            if (existing == null) {
              db.insertItem(title, details, category).map { "Record saved to SQLite." }
            } else {
              db.updateItem(existing.id, title, details, category, isDone).map { "Record updated." }
            }
          result.fold(
            onSuccess = { msg ->
              reload(msg)
              navController.popBackStack()
              null
            },
            onFailure = { err ->
              err.message ?: "Failed to persist record."
            },
          )
        },
        onDelete =
          if (existing != null) {
            { id ->
              db.deleteItem(id)
                .onSuccess {
                  reload("Record deleted.")
                  navController.popBackStack()
                }
                .onFailure {
                  errorMsg = "Delete failed: ${it.message}"
                }
            }
          } else {
            null
          },
      )
    }

    composable(AppRoutes.SETTINGS) {
      SettingsScreen(
        settings = settings,
        recordCount = items.size,
        onBack = { navController.popBackStack() },
        onDarkThemeChange = {
          settingsStore.saveDarkTheme(it)
          onSettingsUpdated(settingsStore.load())
        },
        onShowCompletedChange = {
          settingsStore.saveShowCompleted(it)
          onSettingsUpdated(settingsStore.load())
        },
        onDefaultFilterChange = {
          settingsStore.saveDefaultFilter(it)
          activeFilter = it
          onSettingsUpdated(settingsStore.load())
        },
      )
    }
  }
}