package com.lxr.testapp.taskvault.data

import android.content.Context

data class AppSettingsState(
  val darkTheme: Boolean = true,
  val showCompleted: Boolean = true,
  val defaultFilter: String = "ALL",
)

class AppSettingsStore(context: Context) {
  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): AppSettingsState =
    AppSettingsState(
      darkTheme = prefs.getBoolean(KEY_DARK_THEME, true),
      showCompleted = prefs.getBoolean(KEY_SHOW_COMPLETED, true),
      defaultFilter = prefs.getString(KEY_DEFAULT_FILTER, "ALL") ?: "ALL",
    )

  fun saveDarkTheme(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
  }

  fun saveShowCompleted(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SHOW_COMPLETED, enabled).apply()
  }

  fun saveDefaultFilter(filter: String) {
    val safe = if (filter in setOf("ALL", "ACTIVE", "DONE")) filter else "ALL"
    prefs.edit().putString(KEY_DEFAULT_FILTER, safe).apply()
  }

  companion object {
    private const val PREFS_NAME = "lxr_app_settings"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_SHOW_COMPLETED = "show_completed"
    private const val KEY_DEFAULT_FILTER = "default_filter"
  }
}