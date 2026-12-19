package com.example.service

import android.content.Context
import android.os.Environment
import java.io.File
import java.util.Locale

enum class DownloadFileBucket(val folderName: String, val labelBn: String) {
  PDF_DOCUMENTS("PDF_Documents", "পিডিএফ (PDF)"),
  DOCUMENTS("Documents", "ডকুমেন্টস (Docs/TXT/Sheet)"),
  APK_PACKAGES("APK_Files", "অ্যাপ প্যাকেজ (APK/AAB)"),
  IMAGES("Images", "ছবি (Images)"),
  VIDEOS("Videos", "ভিডিও (Videos)"),
  AUDIO("Audio", "অডিও (Audio)"),
  ARCHIVES("Archives", "জিপ ও আর্কাইভ (ZIP/RAR)"),
  OTHER("Other_Files", "অন্যান্য ফাইল"),
}

data class DownloadOrganizeOptions(
  val dryRun: Boolean = false,
  val onlyPdf: Boolean = false,
  val targetSubfolderRoot: String = "LxR_Organized",
  val customRootDir: File? = null,
)

data class DownloadOrganizeReport(
  val status: String, // "PASS", "PARTIAL", "BLOCKED"
  val rootPath: String,
  val scannedFilesCount: Int,
  val matchedTargetFilesCount: Int,
  val movedFilesCount: Int,
  val skippedDirectoriesCount: Int,
  val errorCount: Int,
  val categoryCounts: Map<DownloadFileBucket, Int>,
  val movedItems: List<String>,
  val errors: List<String>,
  val summaryBn: String,
)

/**
 * Tier 3 Automation Engine: Real Download Folder PDF & File Organizer.
 * - Categorizes loose files safely into LxR_Organized/<Category>/ folders.
 * - Uses LxrDownloadStorage.uniqueTargetFile(...) so existing files are NEVER overwritten.
 * - On Android 11+ Scoped Storage restrictions when directory listing isn't accessible,
 *   truthfully reports BLOCKED instead of fabricating results or requesting prohibited permissions.
 */
object LxrDownloadFileOrganizer {

  private val docExts = setOf("doc", "docx", "txt", "md", "rtf", "csv", "xls", "xlsx", "ppt", "pptx", "odt")
  private val apkExts = setOf("apk", "aab", "xapk", "apks")
  private val imgExts = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "svg")
  private val vidExts = setOf("mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v")
  private val audExts = setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "opus")
  private val arcExts = setOf("zip", "rar", "7z", "tar", "gz")

  fun classifyExtension(fileName: String): DownloadFileBucket {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
      ext == "pdf" -> DownloadFileBucket.PDF_DOCUMENTS
      ext in docExts -> DownloadFileBucket.DOCUMENTS
      ext in apkExts -> DownloadFileBucket.APK_PACKAGES
      ext in imgExts -> DownloadFileBucket.IMAGES
      ext in vidExts -> DownloadFileBucket.VIDEOS
      ext in audExts -> DownloadFileBucket.AUDIO
      ext in arcExts -> DownloadFileBucket.ARCHIVES
      else -> DownloadFileBucket.OTHER
    }
  }

  fun organizeDownloads(
    context: Context,
    options: DownloadOrganizeOptions = DownloadOrganizeOptions(),
  ): DownloadOrganizeReport {
    val rootDir =
      options.customRootDir
        ?: runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }
          .getOrNull()
        ?: File(context.filesDir, "downloads_fallback")

    if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead()) {
      return DownloadOrganizeReport(
        status = "BLOCKED",
        rootPath = rootDir.absolutePath,
        scannedFilesCount = 0,
        matchedTargetFilesCount = 0,
        movedFilesCount = 0,
        skippedDirectoriesCount = 0,
        errorCount = 0,
        categoryCounts = emptyMap(),
        movedItems = emptyList(),
        errors = listOf("Scoped Storage নীতিমালার কারণে '${rootDir.absolutePath}' ডিরেক্টরি রিড করা যায়নি।"),
        summaryBn = "BLOCKED: অ্যান্ড্রয়েডের Scoped Storage সীমাবদ্ধতার কারণে সরাসরি Download ফোল্ডারের অন্য অ্যাপের ফাইল অ্যাক্সেস করা যায়নি (${rootDir.absolutePath})।",
      )
    }

    val children = rootDir.listFiles()
      ?: return DownloadOrganizeReport(
        status = "BLOCKED",
        rootPath = rootDir.absolutePath,
        scannedFilesCount = 0,
        matchedTargetFilesCount = 0,
        movedFilesCount = 0,
        skippedDirectoriesCount = 0,
        errorCount = 0,
        categoryCounts = emptyMap(),
        movedItems = emptyList(),
        errors = listOf("listFiles() null এসেছে"),
        summaryBn = "BLOCKED: ফোল্ডার তালিকা পড়া যায়নি।",
      )

    val skippedDirs = children.count { it.isDirectory }
    val topLevelFiles = children.filter { it.isFile }
    val categoryCounts = linkedMapOf<DownloadFileBucket, Int>()
    val movedItems = mutableListOf<String>()
    val errors = mutableListOf<String>()
    var matchedCount = 0
    var movedCount = 0

    val organizedRoot = File(rootDir, options.targetSubfolderRoot.ifBlank { "LxR_Organized" })

    for (file in topLevelFiles) {
      val bucket = classifyExtension(file.name)
      categoryCounts[bucket] = (categoryCounts[bucket] ?: 0) + 1
      if (options.onlyPdf && bucket != DownloadFileBucket.PDF_DOCUMENTS) {
        continue
      }
      matchedCount++

      val targetFolder = File(organizedRoot, bucket.folderName)
      if (options.dryRun) {
        movedItems.add("[DryRun] ${file.name} -> ${organizedRoot.name}/${bucket.folderName}/${file.name}")
        continue
      }

      if (!targetFolder.exists() && !targetFolder.mkdirs()) {
        errors.add("${file.name}: ফোল্ডার তৈরি করা যায়নি (${targetFolder.absolutePath})")
        continue
      }

      val dest = LxrDownloadStorage.uniqueTargetFile(targetFolder, file.name)
      val movedOk = moveSafelyWithoutOverwrite(file, dest)
      if (movedOk) {
        movedCount++
        movedItems.add("${file.name} -> ${organizedRoot.name}/${bucket.folderName}/${dest.name}")
      } else {
        errors.add("${file.name}: সরানো যায়নি (Permission / I/O সীমাবদ্ধতা)")
      }
    }

    val status = when {
      matchedCount == 0 && errors.isEmpty() -> "PASS"
      errors.isEmpty() -> "PASS"
      movedCount > 0 -> "PARTIAL"
      else -> "BLOCKED"
    }

    val scopeLabel = if (options.onlyPdf) "শুধু PDF ফাইল" else "সব ধরনের ফাইল"
    val summary = buildString {
      if (options.dryRun) {
        append("$status (Preview / Dry-Run): '${rootDir.name}' এ $matchedCount টি $scopeLabel পাওয়া গেছে (মোট ফাইল ${topLevelFiles.size}টি)।")
      } else {
        append("$status: '$scopeLabel' অর্গানাইজ সম্পন্ন — সরানো হয়েছে $movedCount/$matchedCount টি (মোট ফাইল ${topLevelFiles.size}টি)।")
      }
      if (categoryCounts.isNotEmpty()) {
        val breakdown = categoryCounts.entries.joinToString(", ") { "${it.key.labelBn}: ${it.value}" }
        append(" ক্যাটাগরি: $breakdown।")
      }
    }

    return DownloadOrganizeReport(
      status = status,
      rootPath = rootDir.absolutePath,
      scannedFilesCount = topLevelFiles.size,
      matchedTargetFilesCount = matchedCount,
      movedFilesCount = movedCount,
      skippedDirectoriesCount = skippedDirs,
      errorCount = errors.size,
      categoryCounts = categoryCounts,
      movedItems = movedItems,
      errors = errors,
      summaryBn = summary,
    )
  }

  private fun moveSafelyWithoutOverwrite(src: File, dest: File): Boolean {
    if (dest.exists()) return false
    if (runCatching { src.renameTo(dest) }.getOrDefault(false) && dest.exists()) {
      return true
    }
    return runCatching {
      val expectedLen = src.length()
      src.inputStream().use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
      }
      if (dest.exists() && dest.length() == expectedLen) {
        src.delete()
        true
      } else {
        dest.delete()
        false
      }
    }.getOrDefault(false)
  }
}
