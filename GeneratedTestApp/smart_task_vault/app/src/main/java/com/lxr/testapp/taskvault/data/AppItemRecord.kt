package com.lxr.testapp.taskvault.data

data class AppItemRecord(
  val id: Long = 0L,
  val title: String,
  val details: String,
  val category: String = "General",
  val isDone: Boolean = false,
  val createdAtMs: Long = System.currentTimeMillis(),
  val updatedAtMs: Long = System.currentTimeMillis(),
)