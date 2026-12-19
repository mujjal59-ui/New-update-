package com.example.builder

/**
 * Generates genuinely functional, multi-screen Kotlin + Jetpack Compose Android applications
 * with:
 * - Real Navigation Compose (NavHost, rememberNavController, 3 screens, back stack)
 * - Real persistent SQLiteOpenHelper database (v2 schema + explicit onUpgrade migration + full CRUD)
 * - Real SharedPreferences settings store (Dark theme, Show Completed, Default Filter)
 * - Real input validation, error handling (Result<T>), search/filter, loading/error/success banners
 * - Zero placeholder functions, zero empty onClick handlers, zero hardcoded secrets
 */
object AppMultiScreenPersistentTemplates {

  fun supportsMultiScreenPersistentTemplate(category: AppCategory): Boolean =
    category != AppCategory.CALCULATOR && category != AppCategory.MINI_GAME

  fun generateProjectSources(
    pkg: String,
    pkgPath: String,
    appTitle: String,
    desc: String,
    theme: AppDesignTheme,
  ): Map<String, String> {
    val titleEsc = appTitle.replace("\"", "").replace("$", "").ifBlank { "Smart Vault" }
    val descEsc = desc.take(140).replace("\"", "").replace("$", "").ifBlank { "Persistent multi-screen task & note manager" }
    val primaryHex = "0xFF${theme.primaryHex.removePrefix("#")}"
    val accentHex = "0xFF${theme.accentHex.removePrefix("#")}"

    val files = linkedMapOf<String, String>()

    files["app/src/main/java/$pkgPath/data/AppItemRecord.kt"] =
      """
      package $pkg.data

      data class AppItemRecord(
        val id: Long = 0L,
        val title: String,
        val details: String,
        val category: String = "General",
        val isDone: Boolean = false,
        val createdAtMs: Long = System.currentTimeMillis(),
        val updatedAtMs: Long = System.currentTimeMillis(),
      )
      """.trimIndent()

    files["app/src/main/java/$pkgPath/data/AppDatabaseHelper.kt"] =
      """
      package $pkg.data

      import android.content.ContentValues
      import android.content.Context
      import android.database.sqlite.SQLiteDatabase
      import android.database.sqlite.SQLiteOpenHelper

      /**
       * Persistent SQLite database with explicit schema versioning and v1 -> v2 migration.
       * All queries use parameterized selection arguments (zero SQL injection risk).
       */
      class AppDatabaseHelper(context: Context) :
        SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

        companion object {
          const val DATABASE_NAME = "lxr_generated_app.db"
          const val DATABASE_VERSION = 2
          const val TABLE_ITEMS = "items"

          const val COL_ID = "id"
          const val COL_TITLE = "title"
          const val COL_DETAILS = "details"
          const val COL_CATEGORY = "category"
          const val COL_IS_DONE = "is_done"
          const val COL_CREATED_AT = "created_at_ms"
          const val COL_UPDATED_AT = "updated_at_ms"
        }

        override fun onCreate(db: SQLiteDatabase) {
          db.execSQL(
            ""${'"'}
            CREATE TABLE IF NOT EXISTS ${'$'}TABLE_ITEMS (
              ${'$'}COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
              ${'$'}COL_TITLE TEXT NOT NULL,
              ${'$'}COL_DETAILS TEXT NOT NULL DEFAULT '',
              ${'$'}COL_CATEGORY TEXT NOT NULL DEFAULT 'General',
              ${'$'}COL_IS_DONE INTEGER NOT NULL DEFAULT 0,
              ${'$'}COL_CREATED_AT INTEGER NOT NULL,
              ${'$'}COL_UPDATED_AT INTEGER NOT NULL
            )
            ""${'"'}.trimIndent(),
          )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
          if (oldVersion < 2) {
            runCatching {
              db.execSQL("ALTER TABLE ${'$'}TABLE_ITEMS ADD COLUMN ${'$'}COL_CATEGORY TEXT NOT NULL DEFAULT 'General'")
            }
            runCatching {
              db.execSQL("ALTER TABLE ${'$'}TABLE_ITEMS ADD COLUMN ${'$'}COL_UPDATED_AT INTEGER NOT NULL DEFAULT 0")
            }
          }
        }

        fun insertItem(title: String, details: String, category: String): Result<Long> =
          runCatching {
            val cleanTitle = title.trim()
            require(cleanTitle.length >= 2) { "Title must be at least 2 characters." }
            val now = System.currentTimeMillis()
            val cv = ContentValues().apply {
              put(COL_TITLE, cleanTitle)
              put(COL_DETAILS, details.trim())
              put(COL_CATEGORY, category.trim().ifBlank { "General" })
              put(COL_IS_DONE, 0)
              put(COL_CREATED_AT, now)
              put(COL_UPDATED_AT, now)
            }
            val rowId = writableDatabase.insertOrThrow(TABLE_ITEMS, null, cv)
            rowId
          }

        fun getAllItems(): Result<List<AppItemRecord>> =
          runCatching {
            val out = mutableListOf<AppItemRecord>()
            readableDatabase.query(
              TABLE_ITEMS,
              arrayOf(COL_ID, COL_TITLE, COL_DETAILS, COL_CATEGORY, COL_IS_DONE, COL_CREATED_AT, COL_UPDATED_AT),
              null,
              null,
              null,
              null,
              "${'$'}COL_UPDATED_AT DESC, ${'$'}COL_ID DESC",
            ).use { cursor ->
              while (cursor.moveToNext()) {
                out.add(
                  AppItemRecord(
                    id = cursor.getLong(0),
                    title = cursor.getString(1),
                    details = cursor.getString(2),
                    category = cursor.getString(3),
                    isDone = cursor.getInt(4) == 1,
                    createdAtMs = cursor.getLong(5),
                    updatedAtMs = cursor.getLong(6),
                  ),
                )
              }
            }
            out
          }

        fun getItemById(id: Long): Result<AppItemRecord?> =
          runCatching {
            readableDatabase.query(
              TABLE_ITEMS,
              arrayOf(COL_ID, COL_TITLE, COL_DETAILS, COL_CATEGORY, COL_IS_DONE, COL_CREATED_AT, COL_UPDATED_AT),
              "${'$'}COL_ID = ?",
              arrayOf(id.toString()),
              null,
              null,
              null,
            ).use { cursor ->
              if (cursor.moveToFirst()) {
                AppItemRecord(
                  id = cursor.getLong(0),
                  title = cursor.getString(1),
                  details = cursor.getString(2),
                  category = cursor.getString(3),
                  isDone = cursor.getInt(4) == 1,
                  createdAtMs = cursor.getLong(5),
                  updatedAtMs = cursor.getLong(6),
                )
              } else {
                null
              }
            }
          }

        fun updateItem(id: Long, title: String, details: String, category: String, isDone: Boolean): Result<Int> =
          runCatching {
            val cleanTitle = title.trim()
            require(cleanTitle.length >= 2) { "Title must be at least 2 characters." }
            val cv = ContentValues().apply {
              put(COL_TITLE, cleanTitle)
              put(COL_DETAILS, details.trim())
              put(COL_CATEGORY, category.trim().ifBlank { "General" })
              put(COL_IS_DONE, if (isDone) 1 else 0)
              put(COL_UPDATED_AT, System.currentTimeMillis())
            }
            writableDatabase.update(TABLE_ITEMS, cv, "${'$'}COL_ID = ?", arrayOf(id.toString()))
          }

        fun toggleDone(id: Long, newDoneState: Boolean): Result<Int> =
          runCatching {
            val cv = ContentValues().apply {
              put(COL_IS_DONE, if (newDoneState) 1 else 0)
              put(COL_UPDATED_AT, System.currentTimeMillis())
            }
            writableDatabase.update(TABLE_ITEMS, cv, "${'$'}COL_ID = ?", arrayOf(id.toString()))
          }

        fun deleteItem(id: Long): Result<Int> =
          runCatching {
            writableDatabase.delete(TABLE_ITEMS, "${'$'}COL_ID = ?", arrayOf(id.toString()))
          }

        fun countAllItems(): Result<Int> =
          runCatching {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM ${'$'}TABLE_ITEMS", null).use { c ->
              if (c.moveToFirst()) c.getInt(0) else 0
            }
          }
      }
      """.trimIndent()

    files["app/src/main/java/$pkgPath/data/AppSettingsStore.kt"] =
      """
      package $pkg.data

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
      """.trimIndent()

    files["app/src/main/java/$pkgPath/ui/HomeScreen.kt"] =
      """
      package $pkg.ui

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
      import $pkg.data.AppItemRecord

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
                    "Total: ${'$'}{items.size} | Active: ${'$'}activeCount | Done: ${'$'}doneCount",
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
            text = { Text("Remove '${'$'}{toDelete.title}' permanently from local SQLite storage?") },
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
      """.trimIndent()

    files["app/src/main/java/$pkgPath/ui/EditorScreen.kt"] =
      """
      package $pkg.ui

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
      import $pkg.data.AppItemRecord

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
                Text(validationError ?: "${'$'}{title.length}/80 characters")
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
              value = details,
              onValueChange = { if (it.length <= 1000) details = it },
              label = { Text("Details / Notes") },
              supportingText = { Text("${'$'}{details.length}/1000 characters") },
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
      """.trimIndent()

    files["app/src/main/java/$pkgPath/ui/SettingsScreen.kt"] =
      """
      package $pkg.ui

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
      import $pkg.data.AppDatabaseHelper
      import $pkg.data.AppSettingsState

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
                Text("DB File: ${'$'}{AppDatabaseHelper.DATABASE_NAME}", style = MaterialTheme.typography.bodySmall)
                Text("Schema Version: v${'$'}{AppDatabaseHelper.DATABASE_VERSION} (migration ready)", style = MaterialTheme.typography.bodySmall)
                Text("Stored Records: ${'$'}recordCount", style = MaterialTheme.typography.bodySmall)
                Text("Summary: $descEsc", style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      }
      """.trimIndent()

    files["app/src/main/java/$pkgPath/ui/AppNavigation.kt"] =
      """
      package $pkg.ui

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
      import $pkg.data.AppDatabaseHelper
      import $pkg.data.AppSettingsState
      import $pkg.data.AppSettingsStore

      object AppRoutes {
        const val HOME = "home"
        const val EDITOR = "editor/{itemId}"
        const val SETTINGS = "settings"
        fun editorRoute(itemId: Long = -1L): String = "editor/${'$'}itemId"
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
              errorMsg = "Database read error: ${'$'}{it.message ?: "unknown"}"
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
                  .onFailure { errorMsg = "Update failed: ${'$'}{it.message}" }
              },
              onDeleteConfirm = { rec ->
                db.deleteItem(rec.id)
                  .onSuccess { reload("Record deleted.") }
                  .onFailure { errorMsg = "Delete failed: ${'$'}{it.message}" }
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
                        errorMsg = "Delete failed: ${'$'}{it.message}"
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
      """.trimIndent()

    files["app/src/main/java/$pkgPath/MainActivity.kt"] =
      """
      package $pkg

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
      import $pkg.data.AppDatabaseHelper
      import $pkg.data.AppSettingsStore
      import $pkg.ui.AppNavGraph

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
                  primary = Color($primaryHex),
                  secondary = Color($accentHex),
                )
              } else {
                lightColorScheme(
                  primary = Color($primaryHex),
                  secondary = Color($accentHex),
                )
              }

            MaterialTheme(colorScheme = scheme) {
              Surface(color = MaterialTheme.colorScheme.background) {
                AppNavGraph(
                  appTitle = "$titleEsc",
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
      """.trimIndent()

    return files
  }
}
