package com.lxr.testapp.taskvault.data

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
      """
      CREATE TABLE IF NOT EXISTS $TABLE_ITEMS (
        $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
        $COL_TITLE TEXT NOT NULL,
        $COL_DETAILS TEXT NOT NULL DEFAULT '',
        $COL_CATEGORY TEXT NOT NULL DEFAULT 'General',
        $COL_IS_DONE INTEGER NOT NULL DEFAULT 0,
        $COL_CREATED_AT INTEGER NOT NULL,
        $COL_UPDATED_AT INTEGER NOT NULL
      )
      """.trimIndent(),
    )
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 2) {
      runCatching {
        db.execSQL("ALTER TABLE $TABLE_ITEMS ADD COLUMN $COL_CATEGORY TEXT NOT NULL DEFAULT 'General'")
      }
      runCatching {
        db.execSQL("ALTER TABLE $TABLE_ITEMS ADD COLUMN $COL_UPDATED_AT INTEGER NOT NULL DEFAULT 0")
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
        "$COL_UPDATED_AT DESC, $COL_ID DESC",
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
        "$COL_ID = ?",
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
      writableDatabase.update(TABLE_ITEMS, cv, "$COL_ID = ?", arrayOf(id.toString()))
    }

  fun toggleDone(id: Long, newDoneState: Boolean): Result<Int> =
    runCatching {
      val cv = ContentValues().apply {
        put(COL_IS_DONE, if (newDoneState) 1 else 0)
        put(COL_UPDATED_AT, System.currentTimeMillis())
      }
      writableDatabase.update(TABLE_ITEMS, cv, "$COL_ID = ?", arrayOf(id.toString()))
    }

  fun deleteItem(id: Long): Result<Int> =
    runCatching {
      writableDatabase.delete(TABLE_ITEMS, "$COL_ID = ?", arrayOf(id.toString()))
    }

  fun countAllItems(): Result<Int> =
    runCatching {
      readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_ITEMS", null).use { c ->
        if (c.moveToFirst()) c.getInt(0) else 0
      }
    }
}