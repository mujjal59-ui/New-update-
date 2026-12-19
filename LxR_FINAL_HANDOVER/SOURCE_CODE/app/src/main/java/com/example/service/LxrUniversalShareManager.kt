package com.example.service

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.RiyaState
import com.example.data.Store
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SharedInboundItem(
  val id: String,
  val displayName: String,
  val mimeType: String,
  val localFilePath: String? = null,
  val sharedText: String? = null,
  val sizeBytes: Long = 0L,
  val receivedAtMs: Long = System.currentTimeMillis(),
) {
  val isImage: Boolean get() = mimeType.startsWith("image/", ignoreCase = true)
  val isVideo: Boolean get() = mimeType.startsWith("video/", ignoreCase = true)
  val isAudio: Boolean get() = mimeType.startsWith("audio/", ignoreCase = true)
  val isPdf: Boolean get() = mimeType.equals("application/pdf", ignoreCase = true) ||
    displayName.endsWith(".pdf", ignoreCase = true)
}

/**
 * Receives inbound Android Shares (ACTION_SEND / ACTION_SEND_MULTIPLE) from Gallery, Chrome,
 * Files, WhatsApp, YouTube, etc., stores copies in filesDir/lxr_shared_inbox/, exposes them
 * to Chat & Voice context, and dispatches exact shared files outbound via FileProvider URIs.
 */
object LxrUniversalShareManager {

  private const val INBOX_DIR_NAME = "lxr_shared_inbox"

  private val _items = MutableStateFlow<List<SharedInboundItem>>(emptyList())
  val items: StateFlow<List<SharedInboundItem>> = _items.asStateFlow()

  private val _activeItem = MutableStateFlow<SharedInboundItem?>(null)
  val activeItem: StateFlow<SharedInboundItem?> = _activeItem.asStateFlow()

  fun inboxDir(context: Context): File =
    File(context.filesDir, INBOX_DIR_NAME).apply { mkdirs() }

  @Suppress("DEPRECATION")
  fun ingestIntent(context: Context, intent: Intent?): List<SharedInboundItem> {
    if (intent == null) return emptyList()
    val action = intent.action ?: return emptyList()
    if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return emptyList()

    val baseMime = intent.type?.trim().orEmpty().ifBlank { "*/*" }
    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
    val subjectText = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
    val combinedText = listOf(subjectText, sharedText).filter { it.isNotBlank() }.joinToString("\n").trim()

    val uris = mutableListOf<Uri>()
    if (action == Intent.ACTION_SEND) {
      val singleUri = if (Build.VERSION.SDK_INT >= 33) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
      } else {
        intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
      }
      if (singleUri != null) uris.add(singleUri)
    } else {
      val listUris = if (Build.VERSION.SDK_INT >= 33) {
        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
      } else {
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
      }
      if (!listUris.isNullOrEmpty()) uris.addAll(listUris)
    }

    val newItems = mutableListOf<SharedInboundItem>()
    val now = System.currentTimeMillis()
    val dir = inboxDir(context)

    uris.forEachIndexed { idx, uri ->
      val resolvedMime = context.contentResolver.getType(uri)?.trim().orEmpty().ifBlank { baseMime }
      val rawName = queryDisplayName(context, uri)
      val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime)
        ?: rawName.substringAfterLast('.', "").takeIf { it.isNotBlank() }
        ?: "bin"
      val safeBase = rawName.ifBlank { "shared_${now}_${idx + 1}.$ext" }
        .replace(Regex("[^A-Za-z0-9._\\-]"), "_")
      val dest = File(dir, "${now}_${idx}_$safeBase")

      val copiedBytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
          dest.outputStream().use { output -> input.copyTo(output) }
        } ?: -1L
      }.getOrDefault(-1L)

      if (copiedBytes >= 0L && dest.exists()) {
        newItems.add(
          SharedInboundItem(
            id = "sh_${now}_$idx",
            displayName = rawName.ifBlank { dest.name },
            mimeType = resolvedMime,
            localFilePath = dest.absolutePath,
            sharedText = combinedText.ifBlank { null },
            sizeBytes = dest.length(),
            receivedAtMs = now,
          )
        )
      }
    }

    if (newItems.isEmpty() && combinedText.isNotBlank()) {
      newItems.add(
        SharedInboundItem(
          id = "sh_txt_$now",
          displayName = combinedText.take(40),
          mimeType = "text/plain",
          localFilePath = null,
          sharedText = combinedText,
          sizeBytes = combinedText.toByteArray().size.toLong(),
          receivedAtMs = now,
        )
      )
    }

    if (newItems.isNotEmpty()) {
      _items.value = newItems
      _activeItem.value = if (newItems.size == 1) newItems.first() else null
      val summary = if (newItems.size == 1) {
        val it = newItems.first()
        "শেয়ার গ্রহণ সম্পন্ন: ${it.displayName} (${it.mimeType})"
      } else {
        "${newItems.size}টি শেয়ার করা ফাইল ইনবক্সে এসেছে: ${newItems.joinToString(", ") { it.displayName }}"
      }
      RiyaState.addLog("LXR Share: $summary")
      Store.remember(context, "[INBOUND SHARE]: $summary")
    }
    return newItems
  }

  fun setItemsForTest(list: List<SharedInboundItem>) {
    _items.value = list
    _activeItem.value = if (list.size == 1) list.first() else null
  }

  fun selectActiveItem(itemId: String): SharedInboundItem? {
    val found = _items.value.firstOrNull { it.id == itemId }
    _activeItem.value = found
    return found
  }

  fun findMatchingItem(selector: String): List<SharedInboundItem> {
    val all = _items.value
    if (all.isEmpty()) return emptyList()
    val q = selector.trim().lowercase(Locale.US)
    if (q.isBlank()) {
      val single = _activeItem.value
      return if (single != null) listOf(single) else all
    }
    if (q == "all" || q == "সব" || q == "সবগুলো") return all
    val idx = q.toIntOrNull()
    if (idx != null && idx in 1..all.size) return listOf(all[idx - 1])
    val matched = all.filter {
      it.displayName.lowercase(Locale.US).contains(q) ||
        it.mimeType.lowercase(Locale.US).contains(q)
    }
    return matched.ifEmpty { _activeItem.value?.let { listOf(it) } ?: emptyList() }
  }

  fun clearAll(context: Context? = null) {
    _items.value = emptyList()
    _activeItem.value = null
    if (context != null) {
      runCatching { inboxDir(context).listFiles()?.forEach { it.delete() } }
    }
  }

  fun buildPromptContextBn(): String {
    val list = _items.value
    if (list.isEmpty()) return ""
    return buildString {
      appendLine("[সক্রিয় শেয়ার করা ইনবাউন্ড আইটেম (${list.size}টি)]:")
      list.forEachIndexed { i, item ->
        appendLine("${i + 1}. নাম: ${item.displayName} | ধরন: ${item.mimeType}${item.localFilePath?.let { " | পাথ: $it" } ?: ""}${item.sharedText?.let { " | টেক্সট: ${it.take(80)}" } ?: ""}")
      }
      if (list.size > 1) {
        appendLine("নির্দেশনা: একাধিক শেয়ার করা ফাইল আছে — কোনটি পাঠাবেন বা কী করতে হবে বসের কাছে আগে জিজ্ঞাসা করো।")
      }
    }.trim()
  }

  fun resolveTargetPackageCandidates(targetAppQuery: String): Pair<String, List<String>> {
    val q = targetAppQuery.trim().lowercase(Locale.US)
    return when {
      q.contains("facebook") || q.contains("ফেসবুক") || q == "fb" ->
        "Facebook" to listOf("com.facebook.katana", "com.facebook.lite")
      q.contains("instagram") || q.contains("ইনস্টাগ্রাম") || q == "ig" ->
        "Instagram" to listOf("com.instagram.android")
      q.contains("whatsapp") || q.contains("হোয়াটসঅ্যাপ") || q.contains("হোয়াটসঅ্যাপ") ->
        "WhatsApp" to listOf("com.whatsapp", "com.whatsapp.w4b")
      q.contains("messenger") || q.contains("মেসেঞ্জার") || q.contains("ম্যাসেঞ্জার") ->
        "Messenger" to listOf("com.facebook.orca", "com.facebook.mlite")
      q.contains("imo") || q.contains("ইমো") || q.contains("ইমু") ->
        "imo" to listOf("com.imo.android.imoim", "com.imo.android.imoimhd", "com.imo.android.imoimlite")
      q.contains("youtube") || q.contains("ইউটিউব") ->
        "YouTube" to listOf("com.google.android.youtube")
      else -> targetAppQuery.ifBlank { "Target App" } to emptyList()
    }
  }

  fun createShareIntentForTarget(
    context: Context,
    itemsToSend: List<SharedInboundItem>,
    targetAppQuery: String,
    caption: String = "",
  ): Result<Intent> {
    if (itemsToSend.isEmpty()) {
      return Result.failure(IllegalArgumentException("শেয়ার করার জন্য কোনো ফাইল নির্বাচিত নয়।"))
    }
    val (label, candidates) = resolveTargetPackageCandidates(targetAppQuery)
    val pm = context.packageManager
    val installedPkg = candidates.firstOrNull { pkg ->
      runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
    }
    if (candidates.isNotEmpty() && installedPkg == null) {
      return Result.failure(IllegalStateException("ফোনে $label অ্যাপ ইনস্টল করা নেই।"))
    }

    val fileItems = itemsToSend.mapNotNull { item ->
      val path = item.localFilePath ?: return@mapNotNull null
      val f = File(path)
      if (f.exists()) item to f else null
    }
    val combinedCaption = caption.trim().ifBlank {
      itemsToSend.mapNotNull { it.sharedText }.joinToString("\n").trim()
    }

    if (fileItems.isEmpty()) {
      if (combinedCaption.isBlank()) {
        return Result.failure(IllegalStateException("শেয়ার করার মতো বৈধ ফাইল বা লেখা পাওয়া যায়নি।"))
      }
      val txtIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, combinedCaption)
        if (installedPkg != null) setPackage(installedPkg)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      return Result.success(txtIntent)
    }

    val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
    val uris = ArrayList<Uri>()
    fileItems.forEach { (_, file) ->
      uris.add(FileProvider.getUriForFile(context, authority, file))
    }

    val mimeTypes = fileItems.map { it.first.mimeType }.distinct()
    val effectiveMime = if (mimeTypes.size == 1) mimeTypes.first() else "*/*"

    val intent = if (uris.size == 1) {
      Intent(Intent.ACTION_SEND).apply {
        type = effectiveMime
        putExtra(Intent.EXTRA_STREAM, uris.first())
        clipData = ClipData.newUri(context.contentResolver, "SharedMedia", uris.first())
      }
    } else {
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = effectiveMime
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        val cd = ClipData.newUri(context.contentResolver, "SharedMedia", uris.first())
        for (i in 1 until uris.size) cd.addItem(ClipData.Item(uris[i]))
        clipData = cd
      }
    }

    if (combinedCaption.isNotBlank()) {
      intent.putExtra(Intent.EXTRA_TEXT, combinedCaption)
    }
    if (installedPkg != null) {
      intent.setPackage(installedPkg)
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    return Result.success(intent)
  }

  fun dispatchSharedMediaToApp(
    context: Context,
    acc: RiyaAccessibilityService?,
    targetApp: String,
    caption: String = "",
    itemSelector: String = "",
    confirmed: Boolean = false,
  ): String {
    val all = _items.value
    if (all.isEmpty()) {
      return "শেয়ার ইনবক্সে কোনো ফাইল নেই বস। গ্যালারি বা ফাইল ম্যানেজার থেকে LXR--AI-তে Share করুন।"
    }
    if (all.size > 1 && itemSelector.isBlank() && _activeItem.value == null) {
      val listTxt = all.mapIndexed { i, it -> "${i + 1}. ${it.displayName} (${it.mimeType})" }.joinToString("\n")
      return "একাধিক শেয়ার করা ফাইল আছে বস:\n$listTxt\nকোনটি (নম্বর বা নাম) এবং 'all' কোনটি $targetApp-এ পাঠাবো বলুন।"
    }

    val selected = findMatchingItem(itemSelector)
    if (selected.isEmpty()) {
      return "'$itemSelector' নামের কোনো শেয়ার করা ফাইল পাওয়া যায়নি বস।"
    }

    val (label, _) = resolveTargetPackageCandidates(targetApp)
    if (!confirmed) {
      val names = selected.joinToString(", ") { it.displayName }
      return "বস, '$names' ফাইলটি $label-এ পাঠানোর আগে নিশ্চিত হচ্ছি${if (caption.isNotBlank()) " (ক্যাপশন/মেসেজ: \"$caption\")" else ""}। হ্যাঁ বললে $label Share স্ক্রিনে পাঠিয়ে দিচ্ছি।"
    }

    val intentRes = createShareIntentForTarget(context, selected, targetApp, caption)
    val shareIntent = intentRes.getOrElse { err ->
      return "ফাইল প্রস্তুত করা যায়নি: ${err.message}"
    }

    val started = runCatching {
      context.startActivity(shareIntent)
      true
    }.getOrDefault(false)
    if (!started) {
      return "$label অ্যাপের Share স্ক্রিন চালু করা যায়নি বস।"
    }

    if (acc != null) {
      Thread.sleep(900L)
      acc.readEntireScreenTree()
      val screenText = acc.readScreen()
      return "$label অ্যাপে নির্ভুল ফাইল (${selected.joinToString(", ") { it.displayName }}) পাঠানো হয়েছে এবং Composer খোলা আছে। [বর্তমান স্ক্রিন যাচাই]: ${screenText.take(650)} (চূড়ান্ত Send/Post বাটনে ট্যাপ না হওয়া পর্যন্ত Sent দাবি করা হয়নি)"
    }
    return "$label অ্যাপে ফাইল (${selected.joinToString(", ") { it.displayName }}) নিয়ে Share স্ক্রিন খোলা হয়েছে — পর্দায় দেখে Send/Post নিশ্চিত করুন।"
  }

  private fun queryDisplayName(context: Context, uri: Uri): String {
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
          val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) {
            val v = c.getString(idx)
            if (!v.isNullOrBlank()) return v
          }
        }
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "" }.orEmpty()
  }
}
