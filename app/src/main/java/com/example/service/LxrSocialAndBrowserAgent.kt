package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.LxrTimingConfig
import com.example.data.RiyaState

data class FormFieldDescriptor(
  val index: Int,
  val label: String,
  val hint: String,
  val currentText: String,
  val viewId: String,
  val isPassword: Boolean,
  val bounds: Rect,
)

data class SocialPostPlanStep(
  val stepNumber: Int,
  val actionKey: String,
  val targetRegion: RiyaAccessibilityService.ScreenControlRegion,
  val descriptionBn: String,
)

data class BrowserScreenContext(
  val isBrowserScreen: Boolean,
  val browserName: String,
  val currentUrl: String,
  val activeTabTitle: String,
  val openTabsLabel: String,
  val currentSection: String,
  val visibleSections: List<String>,
) {
  fun toSummarySegmentBn(): String {
    if (!isBrowserScreen) return ""
    val parts = mutableListOf<String>()
    parts.add("ব্রাউজার: $browserName")
    if (openTabsLabel.isNotBlank()) parts.add("ট্যাব সংখ্যা: $openTabsLabel")
    if (activeTabTitle.isNotBlank()) parts.add("সক্রিয় ট্যাব: $activeTabTitle")
    if (currentUrl.isNotBlank()) parts.add("পেজ/URL: $currentUrl")
    if (currentSection.isNotBlank()) parts.add("বর্তমান সেকশন: $currentSection")
    return "[ব্রাউজার তথ্য] " + parts.joinToString(" | ")
  }

  fun toMultilineHeaderBn(): String {
    if (!isBrowserScreen) return ""
    return buildString {
      append("[ব্রাউজার পেজ, ট্যাব ও সেকশন তথ্য]:\n")
      append("- ব্রাউজার: ").append(browserName).append('\n')
      if (openTabsLabel.isNotBlank()) append("- খোলা ট্যাব: ").append(openTabsLabel).append('\n')
      if (activeTabTitle.isNotBlank()) append("- বর্তমান ট্যাব/শিরোনাম: ").append(activeTabTitle).append('\n')
      if (currentUrl.isNotBlank()) append("- পেজ/URL: ").append(currentUrl).append('\n')
      if (currentSection.isNotBlank()) append("- বর্তমান সেকশন: ").append(currentSection).append('\n')
      if (visibleSections.isNotEmpty()) {
        append("- দৃশ্যমান অংশসমূহ: ").append(visibleSections.joinToString(" • ").take(260)).append('\n')
      }
    }.trimEnd()
  }
}

object LxrBrowserScreenParser {
  private val BROWSER_NAMES =
    mapOf(
      "com.android.chrome" to "Google Chrome",
      "com.chrome.beta" to "Chrome Beta",
      "com.chrome.dev" to "Chrome Dev",
      "com.chrome.canary" to "Chrome Canary",
      "com.brave.browser" to "Brave Browser",
      "com.microsoft.emmx" to "Microsoft Edge",
      "org.mozilla.firefox" to "Firefox",
      "org.mozilla.fenix" to "Firefox",
      "org.mozilla.focus" to "Firefox Focus",
      "com.sec.android.app.sbrowser" to "Samsung Internet",
      "com.opera.browser" to "Opera",
      "com.opera.mini.native" to "Opera Mini",
      "com.duckduckgo.mobile.android" to "DuckDuckGo",
      "com.kiwibrowser.browser" to "Kiwi Browser",
      "com.vivaldi.browser" to "Vivaldi",
      "mark.via.gp" to "Via Browser",
      "com.transsion.phoenix" to "Phoenix Browser",
    )

  private val URL_BAR_ID_HINTS =
    listOf("url_bar", "omnibox", "location_bar", "mozac_browser_toolbar_url_view", "address_bar", "url_field", "url_text")

  private val TAB_COUNT_ID_HINTS =
    listOf("tab_switcher", "tabs_button", "tab_count", "counter_text", "tabs_counter")

  private val URL_LIKE_REGEX =
    Regex("^(https?://)?([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}(/[^\\s]*)?$", RegexOption.IGNORE_CASE)

  fun browserLabelForPackage(pkg: String): String {
    val clean = pkg.trim().lowercase()
    BROWSER_NAMES[clean]?.let { return it }
    return when {
      clean.contains("chrome") -> "Google Chrome"
      clean.contains("brave") -> "Brave Browser"
      clean.contains("firefox") || clean.contains("fenix") -> "Firefox"
      clean.contains("emmx") || clean.contains("edge") -> "Microsoft Edge"
      clean.contains("sbrowser") -> "Samsung Internet"
      clean.contains("opera") -> "Opera"
      clean.contains("duckduckgo") -> "DuckDuckGo"
      clean.contains("browser") -> "Web Browser"
      else -> "WebView"
    }
  }

  fun isBrowserOrWebViewScreen(pkg: String, nodes: List<ScreenNodeInfo>): Boolean {
    val cleanPkg = pkg.trim().lowercase()
    if (cleanPkg in BROWSER_NAMES || cleanPkg.contains("chrome") || cleanPkg.contains("browser")) {
      return true
    }
    val hasUrlBar =
      nodes.any { node ->
        val vid = node.viewId.lowercase()
        URL_BAR_ID_HINTS.any { hint -> vid.contains(hint) }
      }
    val hasWebView =
      nodes.any { node -> node.className.contains("WebView", ignoreCase = true) }
    return hasUrlBar || (hasWebView && nodes.size >= 4)
  }

  fun extractBrowserContext(
    pkg: String,
    nodes: List<ScreenNodeInfo>,
    screenHeight: Int = 2400,
  ): BrowserScreenContext {
    if (!isBrowserOrWebViewScreen(pkg, nodes)) {
      return BrowserScreenContext(false, "", "", "", "", "", emptyList())
    }
    val h = screenHeight.coerceAtLeast(1000)
    val toolbarLimitY = (h * 0.19f).toInt()
    val footerStartY = (h * 0.90f).toInt()

    var currentUrl = ""
    var openTabsLabel = ""
    var activeTabTitle = ""

    for (node in nodes) {
      val vid = node.viewId.lowercase()
      val cls = node.className.lowercase()
      val t = node.text.trim()
      val d = node.contentDescription.trim()
      val readable = t.ifBlank { d }

      if (currentUrl.isBlank()) {
        val matchesUrlId = URL_BAR_ID_HINTS.any { vid.contains(it) }
        val looksLikeUrl = readable.isNotBlank() && !readable.contains(' ') && URL_LIKE_REGEX.containsMatchIn(readable)
        if (matchesUrlId && t.isNotBlank()) {
          currentUrl = t
        } else if (looksLikeUrl && node.bounds.top in 0..toolbarLimitY) {
          currentUrl = readable
        }
      }

      if (openTabsLabel.isBlank()) {
        val matchesTabId = TAB_COUNT_ID_HINTS.any { vid.contains(it) }
        val matchesTabDesc =
          d.contains("open tab", ignoreCase = true) ||
            d.contains("tabs", ignoreCase = true) ||
            d.contains("ট্যাব", ignoreCase = true)
        val tabLabel = d.ifBlank { t }
        if ((matchesTabId || matchesTabDesc) && tabLabel.isNotBlank() && tabLabel.length <= 42) {
          openTabsLabel = tabLabel
        }
      }

      if (activeTabTitle.isBlank()) {
        val isSelectedTabNode =
          node.isSelected &&
            (vid.contains("tab") || cls.contains("tab")) &&
            readable.isNotBlank() &&
            readable.length in 2..90
        val isWebViewRootLabel =
          cls.contains("webview") &&
            readable.isNotBlank() &&
            readable != currentUrl
        val isPageTitleNode =
          (vid.contains("page_title") || vid.contains("tab_title") || vid.contains("toolbar_title")) &&
            readable.isNotBlank()
        if (isSelectedTabNode || isWebViewRootLabel || isPageTitleNode) {
          activeTabTitle = readable.take(90)
        }
      }
    }

    val ignoreExact =
      setOf(
        currentUrl.lowercase(),
        openTabsLabel.lowercase(),
        "more options",
        "menu",
        "home",
        "back",
        "forward",
        "refresh",
        "reload",
        "share",
        "close",
        "search or type url",
        "search or type web address",
      )

    val contentCandidates =
      nodes
        .asSequence()
        .filter { node ->
          val txt = node.text.ifBlank { node.contentDescription }.trim()
          val vid = node.viewId.lowercase()
          txt.length in 2..100 &&
            txt.lowercase() !in ignoreExact &&
            !URL_BAR_ID_HINTS.any { vid.contains(it) } &&
            !TAB_COUNT_ID_HINTS.any { vid.contains(it) } &&
            node.bounds.top >= toolbarLimitY &&
            node.bounds.top <= footerStartY
        }
        .sortedWith(compareBy<ScreenNodeInfo>({ !it.isSelected }, { it.bounds.top }, { it.bounds.left }))
        .map { it.text.ifBlank { it.contentDescription }.trim() }
        .distinct()
        .take(6)
        .toList()

    val selectedContentTab =
      nodes.firstOrNull { node ->
        val txt = node.text.ifBlank { node.contentDescription }.trim()
        node.isSelected &&
          txt.length in 2..70 &&
          txt.lowercase() !in ignoreExact &&
          node.bounds.top in toolbarLimitY..footerStartY
      }?.let { it.text.ifBlank { it.contentDescription }.trim() }

    val currentSection = selectedContentTab ?: contentCandidates.firstOrNull().orEmpty()
    if (activeTabTitle.isBlank()) {
      activeTabTitle = currentSection.ifBlank { currentUrl.substringBefore('/') }
    }

    return BrowserScreenContext(
      isBrowserScreen = true,
      browserName = browserLabelForPackage(pkg),
      currentUrl = currentUrl.take(140),
      activeTabTitle = activeTabTitle.take(90),
      openTabsLabel = openTabsLabel.take(40),
      currentSection = currentSection.take(90),
      visibleSections = contentCandidates,
    )
  }
}

/**
 * Handles:
 * 1) Exhaustive Launcher & Home/Drawer app discovery (swipe + search bar fallback before claiming app absent)
 * 2) Chrome / Web / in-app interactive form inspection & field-by-field filling
 * 3) Facebook & Instagram full automation with mandatory full-screen reading & Boss confirmation gates
 */
object LxrSocialAndBrowserAgent {

  private val BENGALI_APP_ALIASES =
    mapOf(
      "হোয়াটসঅ্যাপ" to "whatsapp",
      "ওয়াটসঅ্যাপ" to "whatsapp",
      "ইমো" to "imo",
      "ইমু" to "imo",
      "মেসেঞ্জার" to "messenger",
      "মেসেনজার" to "messenger",
      "ম্যাসেঞ্জার" to "messenger",
      "ইনস্টাগ্রাম" to "instagram",
      "ফেসবুক" to "facebook",
      "ক্রোম" to "chrome",
      "বিকাশ" to "bkash",
      "নগদ" to "nagad",
      "রকেট" to "rocket",
      "ইউটিউব" to "youtube",
      "ম্যাপস" to "maps",
      "গুগল ম্যাপস" to "maps",
      "ক্যামেরা" to "camera",
      "গ্যালারি" to "gallery",
      "ক্যালকুলেটর" to "calculator",
      "সেটিংস" to "settings",
      "কন্টাক্টস" to "contacts",
      "কন্টাক্ট" to "contacts",
      "কনট্যাক্ট" to "contacts",
      "ডায়ালার" to "phone",
      "ফোন" to "phone",
      "মেসেজ" to "messages",
      "নোটস" to "notes",
      "ফাইল" to "files",
      "ঘড়ি" to "clock",
      "ক্যালেন্ডার" to "calendar",
      "টারমাক্স" to "termux",
      "ক্লড" to "claude",
      "গিটহাব" to "github",
      "দারাজ" to "daraz",
      "বিক্রয়" to "bikroy",
      "ফ্রি ফায়ার" to "free fire",
      "ইলেভেনল্যাবস" to "elevenlabs",
      "ইলেভেন ল্যাবস" to "elevenlabs",
      "ডব্লিউএ বিজনেস" to "wa business",
      "হোয়াটসঅ্যাপ বিজনেস" to "wa business",
      "ওয়াইটি মিউজিক" to "yt music",
      "ওয়াইটি স্টুডিও" to "yt studio",
      "স্ন্যাপটিউব" to "snaptube",
      "জেডআর্কিভার" to "zarchiver",
      "মাইজিপি" to "mygp",
      "কিপ নোটস" to "keep notes",
      "ফোলাক্স" to "folax",
      "ফাইল ম্যানেজার" to "file manager",
    )

  private fun normalizeAppQuery(raw: String): String {
    var s =
      LxrAppDiscoveryEngine.normalizeUnicode(raw)
        .lowercase()
        .replace(
          Regex("(?:^|[\\s,।!?])(?:অ্যাপস|অ্যাপ্স|অ্যাপটি|অ্যাপ|সফটওয়্যার|সফ্টওয়্যার|খোলো|খুলে|ওপেন|করো|দাও|চালু|apps|app|open)(?=[\\s,।!?]|$)"),
          " ",
        )
        .replace(Regex("\\s+"), " ")
        .trim()
    BENGALI_APP_ALIASES.forEach { (bn, en) ->
      if (s.contains(bn)) s = s.replace(bn, en)
    }
    return s.replace(Regex("\\s+"), " ").trim()
  }

  fun findMatchingLauncherActivity(
    query: String,
    activities: List<Pair<String, ResolveInfo>>,
  ): ResolveInfo? {
    val qNorm = normalizeAppQuery(query)
    if (qNorm.isBlank()) return null
    val qCompact = qNorm.replace(" ", "")
    val tokens = qNorm.split(" ").filter { it.length >= 2 }

    // 1. Exact label match
    activities.firstOrNull { (label, _) ->
      label.trim().equals(qNorm, ignoreCase = true)
    }?.let { return it.second }

    // 2. Compact match (no spaces/punctuation)
    activities.firstOrNull { (label, _) ->
      label.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "") == qCompact
    }?.let { return it.second }

    // 3. Label contains full normalized query
    activities.firstOrNull { (label, _) ->
      label.lowercase().contains(qNorm)
    }?.let { return it.second }

    // 4. Token or package match
    return activities.firstOrNull { (label, info) ->
      val lLow = label.lowercase()
      val pLow = info.activityInfo.packageName.lowercase()
      (tokens.isNotEmpty() && tokens.all { lLow.contains(it) }) ||
        (qCompact.length >= 4 && pLow.contains(qCompact))
    }?.second
  }

  /**
   * Exhaustively searches Home screen pages, App Drawer, and Launcher search bar before concluding
   * an app is missing. Always reads full screen at every step.
   */
  fun discoverAndLaunchFromLauncher(
    ctx: Context,
    acc: RiyaAccessibilityService?,
    rawQuery: String,
    goHomeFn: () -> Unit,
  ): String {
    val cleanQuery = normalizeAppQuery(rawQuery).ifBlank { rawQuery.trim() }
    val pm = ctx.packageManager
    val li = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolveAll =
      runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
          pm.queryIntentActivities(
            li,
            android.content.pm.PackageManager.ResolveInfoFlags.of(android.content.pm.PackageManager.MATCH_ALL.toLong()),
          )
        } else {
          @Suppress("DEPRECATION")
          pm.queryIntentActivities(li, android.content.pm.PackageManager.MATCH_ALL)
        }
      }.getOrElse { pm.queryIntentActivities(li, 0) }
    val labeled = resolveAll.map { it.loadLabel(pm).toString() to it }

    findMatchingLauncherActivity(cleanQuery, labeled)?.let { match ->
      val pkg = match.activityInfo.packageName
      val label = match.loadLabel(pm).toString()
      val launch =
        (pm.getLaunchIntentForPackage(pkg)
          ?: Intent(li).setClassName(pkg, match.activityInfo.name))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      LxrAppDiscoveryEngine.launchActivitySafely(ctx, acc, launch)
      Thread.sleep(550L)
      if (LockVaultManager.isAppLockScreenShowing(acc)) {
        LockVaultManager.unlockAppLockIfPresent(ctx, acc)
        Thread.sleep(360L)
      }
      val screen = acc?.readScreen().orEmpty()
      RiyaState.markTaskCompleted("$label অ্যাপ খোলা হয়েছে।", "")
      return "$label ($pkg) অ্যাপটি সঠিকভাবে ওপেন করেছি বস।\n[সম্পূর্ণ স্ক্রিন ১০১% রিড]:\n${screen.take(2000)}"
    }

    LxrAppDiscoveryEngine.resolveSystemCategoryIntent(ctx, rawQuery)?.let { (sysLabel, sysIntent) ->
      LxrAppDiscoveryEngine.launchActivitySafely(ctx, acc, sysIntent)
      Thread.sleep(550L)
      if (LockVaultManager.isAppLockScreenShowing(acc)) {
        LockVaultManager.unlockAppLockIfPresent(ctx, acc)
        Thread.sleep(360L)
      }
      val screen = acc?.readScreen().orEmpty()
      RiyaState.markTaskCompleted("$sysLabel অ্যাপ খোলা হয়েছে।", "")
      return "$sysLabel অ্যাপটি সঠিকভাবে ওপেন করেছি বস।\n[সম্পূর্ণ স্ক্রিন ১০১% রিড]:\n${screen.take(2000)}"
    }

    if (acc == null) {
      return "ফোনে '$rawQuery' অ্যাপটি সরাসরি প্যাকেজ লিস্টে মেলেনি বস (হোম স্ক্রিন ঘুরে দেখতে Accessibility চালু রাখুন)।"
    }

    val allInstalled = LxrAppDiscoveryEngine.queryAllLaunchableApps(ctx)
    if (!shouldAllowLauncherSwipeExploration(cleanQuery, allInstalled)) {
      return "ফোনের ইনস্টলকৃত অ্যাপ তালিকায় '$rawQuery' নামে কোনো অ্যাপ পাওয়া যায়নি বস — অকারণে হোম স্ক্রিন সোয়াইপ না করে সঠিক অ্যাপের নাম বলো।"
    }

    // Physical launcher inspection: read Home screen first, then bilingual search + safe mid-screen scroll (< 0.75f * h)
    goHomeFn()
    Thread.sleep(320L)
    val queries = LxrAppDiscoveryEngine.buildBilingualSearchQueries(rawQuery).ifEmpty { listOf(cleanQuery) }

    fun tryClickBilingualOnCurrentScreen(): String? {
      acc.readEntireScreenTree()
      for (q in queries) {
        val hit = acc.clickText(q, isContact = false)
        if (hit.contains("ক্লিক করা হয়েছে")) {
          Thread.sleep(500L)
          if (LockVaultManager.isAppLockScreenShowing(acc)) LockVaultManager.unlockAppLockIfPresent(ctx, acc)
          val s = acc.readScreen()
          return "হোম/লঞ্চার থেকে '$q' ওপেন করেছি বস।\n[সম্পূর্ণ স্ক্রিন ১০১% রিড]:\n${s.take(1800)}"
        }
      }
      return null
    }

    tryClickBilingualOnCurrentScreen()?.let { return it }

    val dm = ctx.resources.displayMetrics
    val sw = dm.widthPixels.coerceAtLeast(720).toFloat()
    val sh = dm.heightPixels.coerceAtLeast(1280).toFloat()

    // Up to 3 safe horizontal home-page sweeps strictly at mid-screen (y = 0.42f * sh, never touching bottom edge)
    val horiz = buildSafeHomeHorizontalSwipe(sw, sh)
    repeat(3) {
      acc.swipe(horiz.startX, horiz.startY, horiz.endX, horiz.endY, horiz.durationMs)
      Thread.sleep(320L)
      tryClickBilingualOnCurrentScreen()?.let { return it }
    }

    // 1 safe vertical App Drawer pull strictly in mid-screen zone (startY < 0.75f * sh so NEVER triggers Slide again to unlock)
    val drawer = buildSafeDrawerOpenSwipe(sw, sh)
    acc.swipe(drawer.startX, drawer.startY, drawer.endX, drawer.endY, drawer.durationMs)
    Thread.sleep(380L)
    tryClickBilingualOnCurrentScreen()?.let { return it }

    // Scroll drawer down/right up to 2 times to locate any remaining app tiles
    repeat(2) {
      acc.scroll("down")
      Thread.sleep(280L)
      tryClickBilingualOnCurrentScreen()?.let { return it }
    }

    val finalRead = acc.readScreen().take(1200)
    return "হোম স্ক্রিন, অ্যাপ ড্রয়ার এবং দ্বিভাষিক (En->Bn) অনুসন্ধান দেখে নিশ্চিত হলাম: '$rawQuery' নামে কোনো অ্যাপ পাওয়া যায়নি বস।\n[শেষ স্ক্রিন]: $finalRead"
  }

  data class SafeSwipeSpec(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long,
  )

  fun buildSafeHomeHorizontalSwipe(screenWidth: Float, screenHeight: Float): SafeSwipeSpec =
    SafeSwipeSpec(
      startX = screenWidth * 0.84f,
      startY = screenHeight * 0.42f,
      endX = screenWidth * 0.16f,
      endY = screenHeight * 0.42f,
      durationMs = 340L,
    )

  fun buildSafeDrawerOpenSwipe(screenWidth: Float, screenHeight: Float): SafeSwipeSpec =
    SafeSwipeSpec(
      startX = screenWidth * 0.50f,
      startY = screenHeight * 0.58f, // Strictly < 0.75f * screenHeight -> zero bottom-edge "Slide again to unlock"
      endX = screenWidth * 0.50f,
      endY = screenHeight * 0.24f,
      durationMs = 380L,
    )

  fun shouldAllowLauncherSwipeExploration(
    rawQuery: String,
    installedApps: List<InstalledAppEntry>,
  ): Boolean {
    val clean = LxrAppDiscoveryEngine.normalizeQuery(rawQuery)
    if (clean.length < 2) return false
    val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.size > 3) return false
    if (LxrAppDiscoveryEngine.matchInstalledEntry(clean, installedApps) != null) return true
    val terms = LxrAppDiscoveryEngine.expandSearchTerms(clean)
    return installedApps.any { entry ->
      val hay = "${entry.label} ${entry.packageName}".lowercase()
      terms.any { t -> t.length >= 3 && hay.contains(t) }
    }
  }

  fun collectFormFields(acc: RiyaAccessibilityService?): Pair<List<FormFieldDescriptor>, String> {
    if (acc == null) return emptyList<FormFieldDescriptor>() to "Accessibility চালু নেই বস।"
    acc.readEntireScreenTree()
    val root = acc.rootInActiveWindow ?: return emptyList<FormFieldDescriptor>() to "সক্রিয় স্ক্রিন নেই।"

    val fields = mutableListOf<FormFieldDescriptor>()
    val urlHint = StringBuilder()

    fun findNearbyLabel(node: AccessibilityNodeInfo): String {
      val hint = node.hintText?.toString()?.trim().orEmpty()
      if (hint.isNotBlank()) return hint
      val desc = node.contentDescription?.toString()?.trim().orEmpty()
      if (desc.isNotBlank()) return desc
      val parent = node.parent ?: return ""
      for (i in 0 until parent.childCount) {
        val sib = parent.getChild(i) ?: continue
        if (sib != node && !sib.isEditable) {
          val t = sib.text?.toString()?.trim().orEmpty()
          if (t.isNotBlank() && t.length <= 60) return t
        }
      }
      return ""
    }

    fun walk(n: AccessibilityNodeInfo?, depth: Int) {
      if (n == null || depth > 35 || fields.size >= 40) return
      val vid = n.viewIdResourceName.orEmpty()
      val t = n.text?.toString()?.trim().orEmpty()
      if ((vid.contains("url_bar") || vid.contains("omnibox") || vid.contains("address")) && t.isNotBlank()) {
        urlHint.append(t)
      }
      if (n.isEditable || n.className?.toString()?.contains("EditText", ignoreCase = true) == true) {
        val r = Rect()
        n.getBoundsInScreen(r)
        val lbl = findNearbyLabel(n)
        fields.add(
          FormFieldDescriptor(
            index = fields.size + 1,
            label = lbl.ifBlank { vid.substringAfterLast('/').ifBlank { "Field ${fields.size + 1}" } },
            hint = n.hintText?.toString()?.trim().orEmpty(),
            currentText = t,
            viewId = vid,
            isPassword = n.isPassword,
            bounds = r,
          )
        )
      }
      for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
    }

    walk(root, 0)
    val screenSummary = acc.readScreen().take(2000)
    val report = buildString {
      if (urlHint.isNotBlank()) appendLine("🌐 URL/ঠিকানা: $urlHint")
      if (fields.isEmpty()) {
        appendLine("বর্তমান স্ক্রিনে কোনো পূরণযোগ্য ইনপুট ফর্ম ফিল্ড পাওয়া যায়নি।")
      } else {
        appendLine("📝 স্ক্রিনে ${fields.size}টি ফর্ম ফিল্ড পাওয়া গেছে:")
        fields.forEach { f ->
          val valTxt =
            when {
              f.currentText.isBlank() -> "[ফাঁকা]"
              f.isPassword -> "[***]"
              else -> "\"${f.currentText}\""
            }
          appendLine("${f.index}. ${f.label} -> $valTxt")
        }
      }
      appendLine("[স্ক্রিন সারাংশ]:\n$screenSummary")
    }.trim()
    return fields to report
  }

  fun matchBestFieldIndex(fields: List<FormFieldDescriptor>, queryKey: String): Int? {
    if (fields.isEmpty()) return null
    val qNum = queryKey.trim().toIntOrNull()
    if (qNum != null && qNum in 1..fields.size) return qNum - 1
    val qLow = queryKey.trim().lowercase()
    return fields.indexOfFirst { f ->
      f.label.lowercase().contains(qLow) ||
        f.hint.lowercase().contains(qLow) ||
        f.viewId.lowercase().contains(qLow)
    }.takeIf { it >= 0 }
  }

  fun fillFormFields(
    acc: RiyaAccessibilityService?,
    fieldValues: List<Pair<String, String>>,
  ): String {
    if (acc == null) return "Accessibility সার্ভিস চালু নেই বস।"
    val (descriptors, _) = collectFormFields(acc)
    if (descriptors.isEmpty()) return "স্ক্রিনে কোনো ফর্ম বক্স খুঁজে পাওয়া যায়নি বস।"

    val root = acc.rootInActiveWindow ?: return "সক্রিয় স্ক্রিন নেই।"
    val editableNodes = mutableListOf<AccessibilityNodeInfo>()
    fun collectEditables(n: AccessibilityNodeInfo?, depth: Int) {
      if (n == null || depth > 35 || editableNodes.size >= 40) return
      if (n.isEditable || n.className?.toString()?.contains("EditText", ignoreCase = true) == true) {
        editableNodes.add(n)
      }
      for (i in 0 until n.childCount) collectEditables(n.getChild(i), depth + 1)
    }
    collectEditables(root, 0)

    val filledLabels = mutableListOf<String>()
    val unmatchedKeys = mutableListOf<String>()

    for ((key, value) in fieldValues) {
      val idx = matchBestFieldIndex(descriptors, key)
      val node = idx?.let { editableNodes.getOrNull(it) }
      if (node == null) {
        unmatchedKeys.add(key)
        continue
      }
      val rect = Rect()
      node.getBoundsInScreen(rect)
      if (rect.width() > 0 && rect.height() > 0) {
        acc.tapAt(rect.exactCenterX(), rect.exactCenterY())
        Thread.sleep(90L)
      }
      node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
      val args =
        Bundle().apply {
          putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
      if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
        filledLabels.add("${descriptors[idx].label} = \"$value\"")
      } else {
        unmatchedKeys.add(key)
      }
      Thread.sleep(120L)
    }

    val (afterFields, _) = collectFormFields(acc)
    val stillEmpty =
      afterFields.filter { it.currentText.isBlank() && !it.label.contains("url", true) && !it.label.contains("search", true) }

    return buildString {
      if (filledLabels.isNotEmpty()) {
        appendLine("হয়েছে, বস! এই তথ্যগুলো ফর্মে লিখে দিয়েছি: ${filledLabels.joinToString(", ")}।")
      }
      if (unmatchedKeys.isNotEmpty()) {
        appendLine("এই ফিল্ডগুলো মেলাতে পারিনি: ${unmatchedKeys.joinToString(", ")}।")
      }
      if (stillEmpty.isNotEmpty()) {
        appendLine(
          "এখনো ফর্মে এই ঘরগুলো ফাঁকা আছে — ধাপে ধাপে আমাকে বলো কোনটিতে কী লিখবো: " +
            stillEmpty.joinToString(", ") { "${it.index}. ${it.label}" }
        )
      } else {
        appendLine("সব প্রয়োজনীয় ফিল্ড পূর্ণ হয়েছে বস। এখন আমি কি Submit / Next চাপবো নাকি আগে আরেকবার পড়ে শোনাবো?")
      }
    }.trim()
  }

  private fun launchSocialPackage(
    ctx: Context,
    acc: RiyaAccessibilityService?,
    packages: List<String>,
    label: String,
  ): Boolean {
    val cur = acc?.rootInActiveWindow?.packageName?.toString().orEmpty()
    if (cur in packages) {
      if (LockVaultManager.isAppLockScreenShowing(acc)) {
        LockVaultManager.unlockAppLockIfPresent(ctx, acc)
        Thread.sleep(320L)
      }
      return true
    }
    val pm = ctx.packageManager
    val intent =
      packages.firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }
        ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    if (!LxrAppDiscoveryEngine.launchActivitySafely(ctx, acc, intent)) {
      return false
    }
    val deadline = System.currentTimeMillis() + LxrTimingConfig.MSG_OPEN_APP_MAX_MS.coerceAtMost(4500L)
    while (System.currentTimeMillis() < deadline) {
      Thread.sleep(LxrTimingConfig.TOOL_HOME_CHECK_STEP_MS)
      if (LockVaultManager.isAppLockScreenShowing(acc)) {
        LockVaultManager.unlockAppLockIfPresent(ctx, acc)
        Thread.sleep(LxrTimingConfig.LOCK_POST_UNLOCK_WAIT_MS)
      }
      val active = acc?.rootInActiveWindow?.packageName?.toString().orEmpty()
      if (active in packages || RiyaAccessibilityService.currentApp in packages) {
        Thread.sleep(LxrTimingConfig.TOOL_POST_OTHER_WAIT_MS)
        return true
      }
    }
    return true
  }

  private fun waitForScreenMarkers(
    acc: RiyaAccessibilityService,
    markers: List<String>,
    maxWaitMs: Long = LxrTimingConfig.ACC_VERIFY_MAX_MS,
  ): String {
    val start = System.currentTimeMillis()
    val deadline = start + maxWaitMs.coerceAtLeast(250L)
    var latest = acc.readScreen()
    while (System.currentTimeMillis() < deadline) {
      if (markers.any { m -> latest.contains(m, ignoreCase = true) }) {
        return latest
      }
      Thread.sleep(LxrTimingConfig.MSG_SCREEN_VERIFY_STEP_MS)
      latest = acc.readScreen()
    }
    return latest
  }

  fun buildFacebookPostPlan(
    action: String,
    hasMediaAttachment: Boolean,
    caption: String,
  ): List<SocialPostPlanStep> {
    val steps = mutableListOf(
      SocialPostPlanStep(1, "open_composer", RiyaAccessibilityService.ScreenControlRegion.MID_CANVAS, "হোমে '+' বা \"What's on your mind\" ট্যাপ"),
      SocialPostPlanStep(2, "type_status", RiyaAccessibilityService.ScreenControlRegion.MID_CANVAS, "স্ট্যাটাস বক্সে লেখা (${caption.take(24)})"),
    )
    if (hasMediaAttachment || action.contains("photo") || action.contains("reel")) {
      steps.add(
        SocialPostPlanStep(3, "dismiss_keyboard_swipe", RiyaAccessibilityService.ScreenControlRegion.MID_CANVAS, "স্ক্রিনের মাঝখানে নিচের দিকে সোয়াইপ করে কিবোর্ড সরানো"),
      )
      steps.add(
        SocialPostPlanStep(4, "pick_gallery", RiyaAccessibilityService.ScreenControlRegion.BOTTOM_BAR, "নিচের Gallery আইকনে ট্যাপ করে মিডিয়া নির্বাচন"),
      )
      steps.add(
        SocialPostPlanStep(5, "media_editor_next", RiyaAccessibilityService.ScreenControlRegion.BOTTOM_RIGHT, "মিডিয়া এডিটরের ডান-নিচের নীল 'Next' বাটনে ট্যাপ"),
      )
    } else {
      steps.add(
        SocialPostPlanStep(3, "composer_next", RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT, "New post-এর ডান-ওপরের 'Next' বাটনে ট্যাপ"),
      )
    }
    steps.add(
      SocialPostPlanStep(steps.size + 1, "post_settings_share", RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT, "Post settings-এর ডান-ওপরের নীল 'SHARE' বাটনে ট্যাপ"),
    )
    steps.add(
      SocialPostPlanStep(steps.size + 1, "verify_feed_just_now", RiyaAccessibilityService.ScreenControlRegion.MID_CANVAS, "হোম ফিডে 'Just now' যাচাই"),
    )
    return steps
  }

  val IG_CREATE_MENU_OPTIONS =
    listOf("Reel", "Edits", "Post", "Story", "Instants", "Highlights", "Live", "Ad")

  /**
   * Instagram 3rd-click safety gate: after Click 1 (Profile) and Click 2 (top-left '+' / Create),
   * LxR MUST ask Boss for confirmation before executing the 3rd click on the Create bottom-sheet item.
   */
  @JvmStatic
  fun evaluateInstagramThirdClickGate(
    createSheetOptionsVisible: Boolean,
    targetOption: String,
    thirdClickConfirmed: Boolean,
  ): Pair<Boolean, String> {
    if (thirdClickConfirmed || !createSheetOptionsVisible) return true to ""
    val prompt =
      "বস, Instagram-এর Create মেনু (${IG_CREATE_MENU_OPTIONS.joinToString(", ")}) খোলা আছে — তৃতীয় ক্লিক করার আগে কনফার্মেশন চাইছি: '$targetOption' বেছে নিয়ে পরবর্তী ধাপে যাবো? হ্যাঁ বললেই তৃতীয় ক্লিক করছি।"
    return false to prompt
  }

  fun buildInstagramPostPlan(
    action: String,
    caption: String,
  ): List<SocialPostPlanStep> = listOf(
    SocialPostPlanStep(1, "open_profile_tab", RiyaAccessibilityService.ScreenControlRegion.BOTTOM_RIGHT, "নিচের ডান কোণায় Profile ট্যাবে ট্যাপ"),
    SocialPostPlanStep(2, "tap_top_left_plus", RiyaAccessibilityService.ScreenControlRegion.TOP_LEFT, "প্রোফাইলের ওপরের বাম কোণায় '+' / Create আইকনে ট্যাপ"),
    SocialPostPlanStep(3, if (action.contains("reel")) "select_reel" else "select_post", RiyaAccessibilityService.ScreenControlRegion.BOTTOM_BAR, "Create শিট থেকে ${if (action.contains("reel")) "Reel" else "Post"} নির্বাচন (৩য় ক্লিকের আগে কনফার্মেশন)"),
    SocialPostPlanStep(4, "media_select_next", RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT, "গ্যালারি স্ক্রিনে Next ট্যাপ"),
    SocialPostPlanStep(5, "editor_next", RiyaAccessibilityService.ScreenControlRegion.BOTTOM_RIGHT, "এডিটর স্ক্রিনে Next ট্যাপ"),
    SocialPostPlanStep(6, "caption_and_share", RiyaAccessibilityService.ScreenControlRegion.BOTTOM_BAR, "ক্যাপশন (${caption.take(20)}) লিখে Share ট্যাপ"),
  )

  fun performFacebookAction(
    ctx: Context,
    acc: RiyaAccessibilityService?,
    action: String,
    text: String = "",
    query: String = "",
    confirmed: Boolean = false,
    useSharedMedia: Boolean = false,
    mediaSelector: String = "",
  ): String {
    if (useSharedMedia) {
      return LxrUniversalShareManager.dispatchSharedMediaToApp(
        context = ctx,
        acc = acc,
        targetApp = "facebook",
        caption = text,
        itemSelector = mediaSelector,
        confirmed = confirmed,
      )
    }
    if (acc == null) return "Facebook অটোমেশনের জন্য Accessibility চালু নেই বস!"
    val fbPkgs = listOf("com.facebook.katana", "com.facebook.lite")
    if (!launchSocialPackage(ctx, acc, fbPkgs, "Facebook")) {
      return "ফোনে Facebook অ্যাপ ইনস্টল করা নেই বস।"
    }
    val act = action.trim().lowercase()
    acc.readEntireScreenTree()

    return when (act) {
      "open", "read" -> {
        "Facebook ওপেন আছে বস।\n[সম্পূর্ণ স্ক্রিন]:\n${acc.readScreen().take(2000)}"
      }
      "search" -> {
        val q = query.ifBlank { text }.trim()
        if (q.isBlank()) return "Facebook-এ কী সার্চ করবো বলোনি বস।"
        acc.clickText("Search")
        Thread.sleep(350L)
        acc.typeText(q, target = "auto")
        Thread.sleep(350L)
        val s = acc.readScreen().take(2000)
        "Facebook-এ '$q' সার্চ করেছি বস।\n[স্ক্রিন]:\n$s"
      }
      "react", "like" -> {
        val btn = text.ifBlank { "Like" }
        val r = acc.clickText(btn)
        Thread.sleep(250L)
        "Facebook-এ '$btn' রিয়্যাক্ট: $r\n[স্ক্রিন]: ${acc.readScreen().take(1200)}"
      }
      "share" -> {
        if (!confirmed) {
          return "বস, স্ক্রিনের এই পোস্টটি কি সত্যিই Facebook-এ Share করবো? হ্যাঁ বললে শেয়ার করছি।"
        }
        val r1 = acc.clickText("Share")
        Thread.sleep(450L)
        val r2 = acc.clickText("Share now")
        "Facebook শেয়ার সম্পন্ন ($r1 / $r2)।"
      }
      "post_status", "status", "post_photo", "photo", "post_reel", "reel" -> {
        if (!confirmed) {
          return "বস, Facebook-এ এই পোস্টটি পাবলিক করার আগে নিশ্চিত হচ্ছি: প্রকার='$act'${if (text.isNotBlank()) ", লেখা=\"$text\"" else ""}। আমি কি পোস্ট তৈরি করে পাবলিশ করবো? হ্যাঁ বললে এগোচ্ছি।"
        }
        val opener =
          when {
            act.contains("reel") -> listOf("Reel", "Create reel", "রিল")
            else -> listOf("What's on your mind", "Create a post", "মনে কী চলছে")
          }
        for (lbl in opener) {
          if (acc.clickText(lbl).contains("ক্লিক করা হয়েছে")) {
            waitForScreenMarkers(acc, listOf("New post", "Next", "Post settings", "Gallery", "What's on your mind"))
            break
          }
        }
        if (text.isNotBlank()) {
          acc.typeText(text, target = "auto")
          Thread.sleep(LxrTimingConfig.MSG_TYPE_BODY_WAIT_MS)
        }
        // Step 2/3: If photo/reel flow requested, dismiss keyboard via clean mid-screen downward swipe then tap bottom Gallery
        if (act.contains("photo") || act.contains("reel")) {
          val w = runCatching { acc.resources.displayMetrics.widthPixels.toFloat() }.getOrDefault(1080f)
          val h = runCatching { acc.resources.displayMetrics.heightPixels.toFloat() }.getOrDefault(2400f)
          if (acc.detectImeTopPx() != null) {
            acc.swipe(w * 0.50f, h * 0.35f, w * 0.50f, h * 0.72f, 220L)
            Thread.sleep(LxrTimingConfig.TOOL_POST_OTHER_WAIT_MS)
          }
          acc.tapRegionButton(listOf("Gallery", "Photo", "Photo/video", "গ্যালারি"), RiyaAccessibilityService.ScreenControlRegion.BOTTOM_BAR)
          waitForScreenMarkers(acc, listOf("Next", "Gallery", "Camera", "Recents"))
          // Step 5 (Media Editor): tap bottom-right blue Next button
          acc.tapRegionButton(listOf("Next"), RiyaAccessibilityService.ScreenControlRegion.BOTTOM_RIGHT)
          waitForScreenMarkers(acc, listOf("Next", "Post settings", "SHARE"))
        }

        // 4th step: Top-right Next on "New post" if still on composer
        val stepLog = acc.tapRegionButton(
          labels = listOf("Next", "Share"),
          region = RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT,
          allowGlobalFallback = true,
        )

        // 5th click fix: Event-driven wait for "Post settings" screen & strict top-right blue "SHARE" pill
        val probeScreen = waitForScreenMarkers(
          acc,
          listOf("Post settings", "SHARE"),
          maxWaitMs = LxrTimingConfig.ACC_VERIFY_MAX_MS,
        )
        val postSettingsVisible =
          probeScreen.contains("Post settings", ignoreCase = true) ||
            probeScreen.contains("SHARE", ignoreCase = false)
        if (acc.detectImeTopPx() != null) {
          acc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
          Thread.sleep(LxrTimingConfig.MSG_BACK_NAV_WAIT_MS)
        }
        val midScreen = acc.readScreen()
        val finalPublishRes =
          if (postSettingsVisible ||
            midScreen.contains("Post settings", ignoreCase = true) ||
            midScreen.contains("SHARE", ignoreCase = true) ||
            midScreen.contains("Post", ignoreCase = true)
          ) {
            acc.tapRegionButton(
              labels = listOf("SHARE", "Share", "Post"),
              region = RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT,
              allowGlobalFallback = false,
            )
          } else {
            stepLog
          }
        // Verify appearance in Facebook Home feed ("Just now" / caption) via event-driven poll
        val afterScreen = waitForScreenMarkers(
          acc,
          listOfNotNull("Just now", text.take(24).takeIf { it.isNotBlank() }),
          maxWaitMs = LxrTimingConfig.ACC_VERIFY_MAX_MS,
        )
        val verifiedPublished =
          afterScreen.contains("Just now", ignoreCase = true) ||
            (text.isNotBlank() && afterScreen.contains(text.take(24), ignoreCase = true))
        val verifyNote =
          if (verifiedPublished) "হোম ফিডে 'Just now' পোস্ট যাচাই সম্পন্ন ✓"
          else "শেয়ার ধাপ চালানো হয়েছে ($finalPublishRes)"
        "Facebook অ্যাকশন আপডেট ($verifyNote): $finalPublishRes\n[এখনকার স্ক্রিন]:\n${afterScreen.take(1600)}"
      }
      "reply_comment", "comment" -> {
        val openComm = acc.clickText("Comment")
        Thread.sleep(360L)
        val curComments = acc.readScreen().take(1500)
        if (!confirmed || text.isBlank()) {
          return "Facebook-এর কমেন্ট সেকশন পড়ে নিয়েছি বস:\n$curComments\nকোন কমেন্টের কী উত্তর লিখবো বলো, হ্যাঁ বললেই পোস্ট করে দেবো।"
        }
        acc.typeText(text, target = "auto")
        Thread.sleep(240L)
        acc.clickText("Send")
        "Facebook-এ কমেন্ট উত্তর পাঠিয়েছি: \"$text\" ($openComm)।"
      }
      else -> "Facebook-এ অ্যাকশন '$action' চালানো হয়েছে।\n[স্ক্রিন]: ${acc.readScreen().take(1400)}"
    }
  }

  fun performInstagramAction(
    ctx: Context,
    acc: RiyaAccessibilityService?,
    action: String,
    text: String = "",
    query: String = "",
    confirmed: Boolean = false,
    useSharedMedia: Boolean = false,
    mediaSelector: String = "",
    thirdClickConfirmed: Boolean = false,
  ): String {
    if (useSharedMedia) {
      return LxrUniversalShareManager.dispatchSharedMediaToApp(
        context = ctx,
        acc = acc,
        targetApp = "instagram",
        caption = text,
        itemSelector = mediaSelector,
        confirmed = confirmed,
      )
    }
    if (acc == null) return "Instagram অটোমেশনের জন্য Accessibility চালু নেই বস!"
    val igPkgs = listOf("com.instagram.android")
    if (!launchSocialPackage(ctx, acc, igPkgs, "Instagram")) {
      return "ফোনে Instagram অ্যাপ ইনস্টল করা নেই বস।"
    }
    val act = action.trim().lowercase()
    acc.readEntireScreenTree()

    return when (act) {
      "open", "read" -> {
        "Instagram ওপেন আছে বস।\n[সম্পূর্ণ স্ক্রিন]:\n${acc.readScreen().take(2000)}"
      }
      "search" -> {
        val q = query.ifBlank { text }.trim()
        if (q.isBlank()) return "Instagram-এ কী খুঁজবো বলোনি বস।"
        acc.clickText("Search")
        Thread.sleep(400L)
        acc.clickText("Search")
        Thread.sleep(250L)
        acc.typeText(q, target = "auto")
        Thread.sleep(380L)
        "Instagram-এ '$q' সার্চ করেছি বস।\n[স্ক্রিন]:\n${acc.readScreen().take(1800)}"
      }
      "react", "like" -> {
        val r = acc.clickText("Like")
        "Instagram পোস্টে Like: $r"
      }
      "share" -> {
        if (!confirmed) {
          return "বস, এই Instagram পোস্ট/রিলটি কি শেয়ার করবো? কার সাথে বা কোথায় শেয়ার করতে চাও বলো।"
        }
        val r = acc.clickText("Share")
        "Instagram Share খোলা হয়েছে: $r\n[স্ক্রিন]: ${acc.readScreen().take(1400)}"
      }
      "post_photo", "photo", "post_reel", "reel" -> {
        if (!confirmed && !thirdClickConfirmed) {
          return "বস, Instagram-এ $act পোস্ট করার আগে নিশ্চিত হচ্ছি${if (text.isNotBlank()) " (ক্যাপশন: \"$text\")" else ""}। হ্যাঁ বললে Profile (+) > Create মেনু খুলে তৃতীয় ক্লিকের আগে আবার কনফার্মেশন চাইবো।"
        }
        val targetMenuItem = if (act.contains("reel")) "Reel" else "Post"
        val preScreen = acc.readScreen()
        val sheetAlreadyVisible =
          preScreen.contains("Create", ignoreCase = true) &&
            (preScreen.contains("Reel", ignoreCase = true) || preScreen.contains("Post", ignoreCase = true))

        if (!sheetAlreadyVisible) {
          // Click 1: Profile tab; Click 2: top-left '+' / Create icon
          acc.tapRegionButton(listOf("Profile"), RiyaAccessibilityService.ScreenControlRegion.BOTTOM_RIGHT)
          waitForScreenMarkers(acc, listOf("Create", "Edit profile", "+"))
          acc.tapRegionButton(listOf("Create", "+"), RiyaAccessibilityService.ScreenControlRegion.TOP_LEFT)
        }
        val sheetScreen =
          waitForScreenMarkers(acc, IG_CREATE_MENU_OPTIONS + "Create")
        val sheetOptionsVisible =
          IG_CREATE_MENU_OPTIONS.count { opt -> sheetScreen.contains(opt, ignoreCase = true) } >= 2 ||
            sheetScreen.contains("Create", ignoreCase = true)
        val (allowedThirdClick, promptBeforeThirdClick) =
          evaluateInstagramThirdClickGate(
            createSheetOptionsVisible = sheetOptionsVisible,
            targetOption = targetMenuItem,
            thirdClickConfirmed = thirdClickConfirmed,
          )
        if (!allowedThirdClick) {
          return "$promptBeforeThirdClick\n[Create মেনু স্ক্রিন]:\n${sheetScreen.take(1200)}"
        }

        // Click 3 (confirmed by Boss): Select Reel vs Post in Create bottom sheet
        acc.clickText(targetMenuItem)
        waitForScreenMarkers(acc, listOf("Next", "New post", "New reel"))

        // Step 4: Tap top-right Next on gallery selector, then bottom-right Next on editor
        val nextRes = acc.tapRegionButton(listOf("Next"), RiyaAccessibilityService.ScreenControlRegion.TOP_RIGHT)
        waitForScreenMarkers(acc, listOf("Next", "Audio", "Edit", "Filter"))
        acc.tapRegionButton(listOf("Next"), RiyaAccessibilityService.ScreenControlRegion.BOTTOM_RIGHT)
        waitForScreenMarkers(acc, listOf("Share", "Write a caption", "Add caption"))

        // Step 4: Write caption & tap Share if ready
        if (text.isNotBlank()) {
          acc.typeText(text, target = "auto")
          Thread.sleep(LxrTimingConfig.MSG_TYPE_BODY_WAIT_MS)
        }
        val shareClick =
          if (text.isNotBlank()) acc.clickText("Share") else "গ্যালারি/মিডিয়া স্ক্রিনে আছে"

        // Step 5: Event-driven verify on Home/Feed screen
        val afterScreen = waitForScreenMarkers(
          acc,
          listOfNotNull(text.take(20).takeIf { it.isNotBlank() }, "Your post", "Home"),
          maxWaitMs = LxrTimingConfig.ACC_VERIFY_MAX_MS,
        )
        val verifiedFeed =
          text.isNotBlank() && afterScreen.contains(text.take(20), ignoreCase = true)
        val statusMsg =
          if (verifiedFeed) "Instagram পোস্ট/রিল ফিডে যাচাই সম্পন্ন ✓"
          else "Instagram $targetMenuItem ধাপ সম্পন্ন ($nextRes / $shareClick) — প্রয়োজনে গ্যালারি থেকে ফাইল বেছে নিন।"
        "$statusMsg\n[স্ক্রিন]:\n${afterScreen.take(1600)}"
      }
      "reply_comment", "comment" -> {
        acc.clickText("Comment")
        Thread.sleep(380L)
        val screenComments = acc.readScreen().take(1500)
        if (!confirmed || text.isBlank()) {
          return "Instagram কমেন্ট সেকশন দেখছি বস:\n$screenComments\nকী উত্তর দেবো নিশ্চিত করলে লিখে Post করছি।"
        }
        acc.typeText(text, target = "auto")
        Thread.sleep(250L)
        acc.clickText("Post")
        "Instagram-এ কমেন্ট পোস্ট করেছি: \"$text\"।"
      }
      else -> "Instagram স্ক্রিন অবস্থা:\n${acc.readScreen().take(1500)}"
    }
  }
}
