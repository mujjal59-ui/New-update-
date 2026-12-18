package com.example.service

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.RiyaState
import com.example.data.Store
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LxrCapturedScreenshot(
  val id: String,
  val fileName: String,
  val filePath: String,
  val appPackage: String,
  val label: String,
  val width: Int,
  val height: Int,
  val sizeBytes: Long,
  val capturedAtMs: Long,
  val mimeType: String = "image/png",
) {
  fun formattedTimeBn(): String =
    SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(capturedAtMs))
}

data class ScreenshotCaptureOutcome(
  val succeeded: Boolean,
  val screenshot: LxrCapturedScreenshot? = null,
  val protectedWindowBlocked: Boolean = false,
  val errorCode: Int = 0,
  val messageBn: String,
)

/**
 * Universal Screenshot Capture, History Index & Confirmation-Gated Sharing Manager.
 * Stores lossless full-resolution PNG screenshots in filesDir/lxr_screenshots/, exposes
 * searchable history, previews, and builds FileProvider share Intents without ever bypassing
 * Android FLAG_SECURE or sending unconfirmed outbound shares.
 */
object LxrScreenshotAndShareManager {
  private const val SCREENSHOT_DIR = "lxr_screenshots"
  private const val PREF_NAME = "lxr_screenshot_index_prefs"
  private const val KEY_INDEX_JSON = "screenshots_json"
  private const val MAX_HISTORY = 40

  private val _history = MutableStateFlow<List<LxrCapturedScreenshot>>(emptyList())
  val history: StateFlow<List<LxrCapturedScreenshot>> = _history.asStateFlow()

  private val _latest = MutableStateFlow<LxrCapturedScreenshot?>(null)
  val latest: StateFlow<LxrCapturedScreenshot?> = _latest.asStateFlow()

  fun screenshotsDir(context: Context): File =
    File(context.filesDir, SCREENSHOT_DIR).apply { mkdirs() }

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

  fun loadHistory(context: Context): List<LxrCapturedScreenshot> {
    val raw = prefs(context).getString(KEY_INDEX_JSON, null).orEmpty()
    if (raw.isBlank()) {
      _history.value = emptyList()
      _latest.value = null
      return emptyList()
    }
    val parsed =
      runCatching {
        val arr = JSONArray(raw)
        val out = mutableListOf<LxrCapturedScreenshot>()
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val path = o.optString("filePath")
          val f = File(path)
          if (path.isBlank() || !f.exists() || f.length() <= 0L) continue
          out.add(
            LxrCapturedScreenshot(
              id = o.optString("id"),
              fileName = o.optString("fileName"),
              filePath = path,
              appPackage = o.optString("appPackage"),
              label = o.optString("label"),
              width = o.optInt("width"),
              height = o.optInt("height"),
              sizeBytes = f.length(),
              capturedAtMs = o.optLong("capturedAtMs"),
              mimeType = o.optString("mimeType", "image/png"),
            )
          )
        }
        out.sortedByDescending { it.capturedAtMs }
      }.getOrDefault(emptyList())
    _history.value = parsed
    _latest.value = parsed.firstOrNull()
    return parsed
  }

  private fun persistHistory(context: Context, list: List<LxrCapturedScreenshot>) {
    val trimmed = list.sortedByDescending { it.capturedAtMs }.take(MAX_HISTORY)
    val arr = JSONArray()
    trimmed.forEach { s ->
      arr.put(
        JSONObject().apply {
          put("id", s.id)
          put("fileName", s.fileName)
          put("filePath", s.filePath)
          put("appPackage", s.appPackage)
          put("label", s.label)
          put("width", s.width)
          put("height", s.height)
          put("sizeBytes", s.sizeBytes)
          put("capturedAtMs", s.capturedAtMs)
          put("mimeType", s.mimeType)
        }
      )
    }
    prefs(context).edit().putString(KEY_INDEX_JSON, arr.toString()).commit()
    _history.value = trimmed
    _latest.value = trimmed.firstOrNull()
  }

  fun captureCurrentScreen(
    context: Context,
    acc: RiyaAccessibilityService?,
    labelHint: String = "",
  ): ScreenshotCaptureOutcome {
    if (acc == null) {
      return ScreenshotCaptureOutcome(
        succeeded = false,
        messageBn = "যেকোনো অ্যাপের উপর থেকে স্ক্রিনশট নেওয়ার জন্য Accessibility সার্ভিস চালু থাকা প্রয়োজন বস।",
      )
    }
    val now = System.currentTimeMillis()
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
    val activePkg = acc.rootInActiveWindow?.packageName?.toString()?.trim().orEmpty()
      .ifBlank { RiyaAccessibilityService.currentApp }
      .ifBlank { context.packageName }
    val cleanLabel = labelHint.trim().ifBlank {
      val shortApp = activePkg.substringAfterLast('.').ifBlank { "screen" }
      "Screenshot ($shortApp)"
    }
    val fileName = "lxr_shot_${stamp}.png"
    val outFile = File(screenshotsDir(context), fileName)

    val latch = CountDownLatch(1)
    var ok = false
    var errCode = 0
    var w = 0
    var h = 0
    var msg = ""

    acc.captureFullScreenPng(outFile) { succeeded, code, width, height, messageBn ->
      ok = succeeded
      errCode = code
      w = width
      h = height
      msg = messageBn
      latch.countDown()
    }

    val finished = runCatching { latch.await(4500L, TimeUnit.MILLISECONDS) }.getOrDefault(false)
    if (!finished) {
      return ScreenshotCaptureOutcome(
        succeeded = false,
        errorCode = -5,
        messageBn = "স্ক্রিনশট ক্যাপচার টাইমআউট হয়েছে বস — আবার চেষ্টা করুন।",
      )
    }
    if (!ok || !outFile.exists() || outFile.length() <= 0L) {
      val protectedWindow = errCode == 3 // TakeScreenshotCallback.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW
      return ScreenshotCaptureOutcome(
        succeeded = false,
        protectedWindowBlocked = protectedWindow,
        errorCode = errCode,
        messageBn = msg.ifBlank { "স্ক্রিনশট ক্যাপচার করা যায়নি বস।" },
      )
    }

    val record = LxrCapturedScreenshot(
      id = "shot_$now",
      fileName = fileName,
      filePath = outFile.absolutePath,
      appPackage = activePkg,
      label = cleanLabel,
      width = w,
      height = h,
      sizeBytes = outFile.length(),
      capturedAtMs = now,
    )
    val updated = listOf(record) + loadHistory(context).filterNot { it.id == record.id }
    persistHistory(context, updated)
    exportToPublicGallery(context, outFile)
    RiyaState.addLog("LXR Screenshot saved: ${record.fileName} (${w}x$h)")
    Store.remember(context, "[SCREENSHOT]: ${record.label} (${record.fileName}, ${w}x$h)")
    return ScreenshotCaptureOutcome(
      succeeded = true,
      screenshot = record,
      messageBn = "পূর্ণ রেজোলিউশন স্ক্রিনশট সংরক্ষণ হয়েছে ✓ (${record.fileName}, ${w}x$h)",
    )
  }

  /** Registers an existing PNG file or bitmap cleanly (also used in tests & studio captures). */
  fun saveBitmapAsScreenshot(
    context: Context,
    bitmap: Bitmap,
    label: String = "Captured Screenshot",
    appPackage: String = context.packageName,
  ): Result<LxrCapturedScreenshot> = runCatching {
    val now = System.currentTimeMillis()
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
    val fileName = "lxr_shot_${stamp}_${now % 1000}.png"
    val outFile = File(screenshotsDir(context), fileName)
    outFile.outputStream().use { out ->
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      out.flush()
    }
    val item = LxrCapturedScreenshot(
      id = "shot_$now",
      fileName = fileName,
      filePath = outFile.absolutePath,
      appPackage = appPackage,
      label = label.ifBlank { fileName },
      width = bitmap.width,
      height = bitmap.height,
      sizeBytes = outFile.length(),
      capturedAtMs = now,
    )
    val next = listOf(item) + loadHistory(context).filterNot { it.id == item.id }
    persistHistory(context, next)
    exportToPublicGallery(context, outFile)
    item
  }

  /**
   * Exports a persisted screenshot PNG into the device's public Gallery (Pictures/LXR Screenshots)
   * via MediaStore without requesting legacy broad storage permissions. Returns null safely if
   * the platform environment does not support external MediaStore writes (e.g., headless tests).
   */
  fun exportToPublicGallery(context: Context, file: File): Uri? =
    runCatching {
      if (!file.exists() || file.length() <= 0L) return@runCatching null
      val resolver = context.applicationContext.contentResolver
      val values =
        ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
          put(MediaStore.Images.Media.MIME_TYPE, "image/png")
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(
              MediaStore.Images.Media.RELATIVE_PATH,
              Environment.DIRECTORY_PICTURES + "/LXR Screenshots",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
          }
        }
      val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: return@runCatching null
      resolver.openOutputStream(uri)?.use { out ->
        file.inputStream().use { input -> input.copyTo(out) }
        out.flush()
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
      }
      uri
    }.getOrNull()

  fun latestPersistedScreenshot(context: Context): LxrCapturedScreenshot? =
    loadHistory(context).firstOrNull()

  fun findScreenshots(context: Context, query: String): List<LxrCapturedScreenshot> {
    val all = loadHistory(context)
    val q = query.trim().lowercase(Locale.US)
    if (q.isBlank() || q == "latest" || q == "last" || q == "সর্বশেষ") {
      return all.firstOrNull()?.let { listOf(it) } ?: emptyList()
    }
    val idx = q.toIntOrNull()
    if (idx != null && idx in 1..all.size) return listOf(all[idx - 1])
    return all.filter {
      it.label.lowercase(Locale.US).contains(q) ||
        it.fileName.lowercase(Locale.US).contains(q) ||
        it.appPackage.lowercase(Locale.US).contains(q)
    }
  }

  fun resolveShareTargetPackage(targetAppQuery: String): Pair<String, List<String>> {
    val q = targetAppQuery.trim().lowercase(Locale.US)
    return when {
      q.contains("gmail") || q.contains("জিমেইল") || q.contains("email") || q.contains("mail") ->
        "Gmail" to listOf("com.google.android.gm")
      q.contains("telegram") || q.contains("টেলিগ্রাম") ->
        "Telegram" to listOf("org.telegram.messenger", "org.thunderdog.challegram")
      else -> LxrUniversalShareManager.resolveTargetPackageCandidates(targetAppQuery)
    }
  }

  fun buildShareIntent(
    context: Context,
    screenshot: LxrCapturedScreenshot,
    targetAppQuery: String,
    caption: String = "",
  ): Result<Intent> {
    val file = File(screenshot.filePath)
    if (!file.exists() || file.length() <= 0L) {
      return Result.failure(IllegalStateException("স্ক্রিনশট ফাইলটি ফোনে খুঁজে পাওয়া যায়নি বস (${screenshot.fileName})।"))
    }
    val (appLabel, candidates) = resolveShareTargetPackage(targetAppQuery)
    val pm = context.packageManager
    val installedPkg = candidates.firstOrNull { pkg ->
      runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
    }
    if (candidates.isNotEmpty() && installedPkg == null) {
      return Result.failure(IllegalStateException("ফোনে $appLabel অ্যাপ ইনস্টল করা নেই বস।"))
    }
    val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
    val uri: Uri = FileProvider.getUriForFile(context, authority, file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = screenshot.mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      clipData = ClipData.newUri(context.contentResolver, "LXR Screenshot", uri)
      if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption.trim())
      if (installedPkg != null) setPackage(installedPkg)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return Result.success(intent)
  }

  fun shareScreenshotToTarget(
    context: Context,
    acc: RiyaAccessibilityService?,
    targetApp: String,
    selector: String = "",
    caption: String = "",
    confirmed: Boolean = false,
  ): String {
    val cleanTarget = targetApp.trim()
    if (cleanTarget.isBlank()) {
      return "বস, স্ক্রিনশটটি কোন অ্যাপ বা কার কাছে শেয়ার করবো? (যেমন: WhatsApp, Messenger, imo, Gmail বা Facebook)"
    }
    val matches = findScreenshots(context, selector)
    val picked = matches.firstOrNull()
      ?: return "শেয়ার করার মতো কোনো সংরক্ষিত স্ক্রিনশট পাওয়া যায়নি বস। আগে স্ক্রিনশট নিন।"
    val file = File(picked.filePath)
    if (!file.exists() || file.length() <= 0L) {
      return "স্ক্রিনশট ফাইলটি মুছে গেছে বা পাওয়া যাচ্ছে না বস (${picked.fileName})।"
    }
    val (appLabel, _) = resolveShareTargetPackage(cleanTarget)
    if (!confirmed) {
      return "বস, '${picked.label}' (${picked.fileName}, ${picked.width}x${picked.height}) স্ক্রিনশটটি কি $appLabel-এ শেয়ার করবো? হ্যাঁ বললে পাঠিয়ে দিচ্ছি।"
    }
    val intent = buildShareIntent(context, picked, cleanTarget, caption).getOrElse { err ->
      return err.message ?: "স্ক্রিনশট শেয়ার প্রস্তুত করা যায়নি বস।"
    }
    val launched = runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)
    if (!launched) {
      return "$appLabel-এ শেয়ার স্ক্রিন চালু করা যায়নি বস।"
    }
    if (acc != null) {
      Thread.sleep(750L)
      acc.readEntireScreenTree()
      val screenPreview = acc.readScreen().take(500)
      return "হয়েছে বস — '${picked.fileName}' ($appLabel-এ) শেয়ার স্ক্রিনে পাঠানো হয়েছে। স্ক্রিনে প্রাপক বেছে Send চাপুন।\n[স্ক্রিন]: $screenPreview"
    }
    return "হয়েছে বস — '${picked.fileName}' ($appLabel-এ) শেয়ার স্ক্রিন খোলা হয়েছে।"
  }

  fun deleteScreenshot(context: Context, id: String) {
    val all = loadHistory(context)
    val target = all.firstOrNull { it.id == id }
    if (target != null) runCatching { File(target.filePath).delete() }
    persistHistory(context, all.filterNot { it.id == id })
  }

  fun clearHistory(context: Context) {
    runCatching { screenshotsDir(context).listFiles()?.forEach { it.delete() } }
    prefs(context).edit().clear().commit()
    _history.value = emptyList()
    _latest.value = null
  }
}
