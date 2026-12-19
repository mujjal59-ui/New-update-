package com.example.builder

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.security.MessageDigest

data class ErrorSite(
  val relativeFilePath: String?,
  val lineNumber: Int?,
  val columnNumber: Int?,
  val focusMessage: String,
)

data class SourceInspectionContext(
  val site: ErrorSite,
  val resolvedFilePath: String?,
  val fileContent: String?,
  val surroundingWindow: String,
  val detectedImports: List<String>,
)

data class PatchValidationResult(
  val valid: Boolean,
  val reasonBn: String,
)

data class RootCauseRepairResult(
  val diagnosis: BuildErrorDiagnosis,
  val updatedFiles: Map<String, String>,
  val backups: List<FileBackupSnapshot>,
  val repairCommand: String?,
  val newAttemptRecord: FailedRepairAttempt,
  val blockedByAntiLoop: Boolean = false,
)

/**
 * L.X.R PRO Root-Cause-First Repair Engine.
 * Enforces: READ ERROR -> IDENTIFY ROOT CAUSE -> INSPECT SOURCE -> CREATE FIX -> APPLY PATCH ->
 * VALIDATE PATCH -> READY FOR REBUILD/VERIFY, with deterministic error fingerprinting & anti-loop guard.
 */
object LxrRootCauseRepairEngine {

  const val MAX_SESSION_REPAIR_ATTEMPTS = 3

  private val KOTLIN_COMMON_IMPORTS =
    mapOf(
      "MaterialTheme" to "import androidx.compose.material3.MaterialTheme",
      "Text" to "import androidx.compose.material3.Text",
      "Button" to "import androidx.compose.material3.Button",
      "OutlinedButton" to "import androidx.compose.material3.OutlinedButton",
      "Surface" to "import androidx.compose.material3.Surface",
      "Card" to "import androidx.compose.material3.Card",
      "Scaffold" to "import androidx.compose.material3.Scaffold",
      "Icon" to "import androidx.compose.material3.Icon",
      "IconButton" to "import androidx.compose.material3.IconButton",
      "OutlinedTextField" to "import androidx.compose.material3.OutlinedTextField",
      "Column" to "import androidx.compose.foundation.layout.Column",
      "Row" to "import androidx.compose.foundation.layout.Row",
      "Box" to "import androidx.compose.foundation.layout.Box",
      "Spacer" to "import androidx.compose.foundation.layout.Spacer",
      "fillMaxSize" to "import androidx.compose.foundation.layout.fillMaxSize",
      "fillMaxWidth" to "import androidx.compose.foundation.layout.fillMaxWidth",
      "padding" to "import androidx.compose.foundation.layout.padding",
      "remember" to "import androidx.compose.runtime.remember",
      "mutableStateOf" to "import androidx.compose.runtime.mutableStateOf",
      "LaunchedEffect" to "import androidx.compose.runtime.LaunchedEffect",
      "Composable" to "import androidx.compose.runtime.Composable",
      "Modifier" to "import androidx.compose.ui.Modifier",
      "Color" to "import androidx.compose.ui.graphics.Color",
      "dp" to "import androidx.compose.ui.unit.dp",
      "sp" to "import androidx.compose.ui.unit.sp",
      "LocalContext" to "import androidx.compose.ui.platform.LocalContext",
      "Toast" to "import android.widget.Toast",
      "Intent" to "import android.content.Intent",
      "Bundle" to "import android.os.Bundle",
      "Log" to "import android.util.Log",
    )

  fun sha256(raw: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }.take(16)
  }

  fun parseErrorSite(errorLog: String, project: AppBuilderProject): ErrorSite {
    // 1. Gradle Script compilation error format: Build file '.../app/build.gradle.kts' line: 11
    val buildFileMatch = Regex("""Build file ['"]([^'"]+)['"]\s+line:\s*(\d+)""").find(errorLog)
    val explicitLineMatch = Regex("""Line\s+(\d+):""").find(errorLog)

    // 2. Kotlin / Compiler URI format: e: file:///.../path/File.kt:12:40 message
    val kotlinMatch =
      Regex("""(?:e:\s*)?(?:file://)?([^\s:]+\.(?:kts|kt|java|xml)):(\d+)(?::(\d+))?\s*(.*)""")
        .find(errorLog)

    // 3. Java/XML/AAPT2 line format: .../strings.xml:14: error: ...
    val colonMatch =
      Regex("""([^\s:]+\.(?:xml|kt|kts|java|properties)):(\d+)(?::(\d+))?:\s*(?:AAPT:\s*)?(?:error:\s*)?(.*)""", RegexOption.IGNORE_CASE)
        .find(errorLog)

    // 4. Runtime StackTrace frame matching project's files
    val stackMatch = Regex("""at\s+[\w.$]+\(([\w.-]+\.(?:kt|java)):(\d+)\)""").find(errorLog)

    val rawPath: String?
    val lineNum: Int?
    val colNum: Int?
    val msg: String

    when {
      kotlinMatch != null -> {
        rawPath = kotlinMatch.groupValues[1]
        lineNum = kotlinMatch.groupValues[2].toIntOrNull()
        colNum = kotlinMatch.groupValues[3].toIntOrNull()
        msg = kotlinMatch.groupValues[4].trim()
      }
      buildFileMatch != null -> {
        rawPath = buildFileMatch.groupValues[1]
        lineNum = buildFileMatch.groupValues[2].toIntOrNull() ?: explicitLineMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        colNum = null
        msg = explicitLineMatch?.let { errorLog.substring(it.range.first).lines().take(3).joinToString(" ") } ?: ""
      }
      colonMatch != null -> {
        rawPath = colonMatch.groupValues[1]
        lineNum = colonMatch.groupValues[2].toIntOrNull()
        colNum = colonMatch.groupValues[3].toIntOrNull()
        msg = colonMatch.groupValues[4].trim()
      }
      stackMatch != null -> {
        rawPath = stackMatch.groupValues[1]
        lineNum = stackMatch.groupValues[2].toIntOrNull()
        colNum = null
        msg = errorLog.lines().firstOrNull { it.contains("Exception") || it.contains("Error") }.orEmpty().trim()
      }
      else -> {
        rawPath =
          project.files.keys.firstOrNull { key ->
            errorLog.contains(key, ignoreCase = true) ||
              errorLog.contains(key.substringAfterLast('/'), ignoreCase = true)
          }
        lineNum = explicitLineMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        colNum = null
        msg = AutoErrorFixer.extractRealErrorSnippet(errorLog, 300)
      }
    }

    val matchedRelPath = resolveProjectRelativePath(rawPath, project)
    return ErrorSite(matchedRelPath, lineNum, colNum, msg)
  }

  private fun resolveProjectRelativePath(rawPath: String?, project: AppBuilderProject): String? {
    if (rawPath.isNullOrBlank()) return null
    val norm = rawPath.replace('\\', '/')
    return project.files.keys.firstOrNull { norm.endsWith(it) || norm == it }
      ?: project.files.keys.firstOrNull { norm.substringAfterLast('/') == it.substringAfterLast('/') }
      ?: norm.substringAfter("/${project.slug}/", missingDelimiterValue = norm)
  }

  fun classifyErrorCategory(errorLog: String, site: ErrorSite): ErrorCategory {
    val low = errorLog.lowercase()
    val pathLow = site.relativeFilePath.orEmpty().lowercase()
    return when {
      low.contains("allow-external-apps") ||
        low.contains("sdk location not found") ||
        low.contains("android_home") ||
        low.contains("command not found") ||
        low.contains("outofmemory") ||
        low.contains("daemon disappeared") ||
        low.contains("metaspace") ||
        low.contains("exit code 130") ||
        low.contains("phantom process") ||
        (low.contains("termux") && low.contains("permission")) ->
        ErrorCategory.ENVIRONMENT_TOOLING

      pathLow.endsWith("build.gradle.kts") ||
        pathLow.endsWith("settings.gradle.kts") ||
        low.contains("script compilation error") ||
        low.contains("javapluginextension") ||
        low.contains("cannot infer type for type parameter") && pathLow.contains("gradle") ->
        ErrorCategory.GRADLE_KOTLIN_DSL

      low.contains("fatal exception") ||
        low.contains("activitynotfoundexception") ||
        low.contains("nullpointerexception") ||
        low.contains("uninitializedpropertyaccessexception") ||
        low.contains("resources\$notfoundexception") ||
        (low.contains("securityexception") && low.contains("at ")) ->
        ErrorCategory.RUNTIME_CRASH

      pathLow.endsWith("androidmanifest.xml") ||
        low.contains("manifest merger failed") ||
        low.contains("androidmanifest.xml") ||
        low.contains("android:exported") ->
        ErrorCategory.ANDROID_MANIFEST

      pathLow.endsWith(".xml") ||
        low.contains("aapt") ||
        low.contains("not well-formed") ||
        low.contains("xml") && low.contains("parse") ||
        low.contains("exec format error") ->
        ErrorCategory.ANDROID_RESOURCE_XML

      isStrictNetworkFailure(low) -> ErrorCategory.NETWORK_DIAGNOSTIC

      isStrictDependencyFailure(low) -> ErrorCategory.DEPENDENCY_RESOLUTION

      pathLow.endsWith(".java") || low.contains("cannot find symbol") -> ErrorCategory.JAVA_SOURCE

      pathLow.endsWith(".kt") ||
        low.contains("unresolved reference") ||
        low.contains("type mismatch") ||
        low.contains("expecting") ||
        low.contains("syntax error") ->
        ErrorCategory.KOTLIN_SOURCE

      else -> ErrorCategory.UNKNOWN
    }
  }

  /** Strict network matchers — NEVER matches "unresolved reference"! */
  fun isStrictNetworkFailure(low: String): Boolean =
    low.contains("unknownhostexception") ||
      low.contains("could not resolve host") ||
      low.contains("temporary failure in name resolution") ||
      low.contains("network is unreachable") ||
      low.contains("no route to host") ||
      low.contains("sockettimeoutexception") ||
      low.contains("connectexception") ||
      low.contains("connection refused") ||
      low.contains("sslhandshakeexception") ||
      low.contains("pkix path building failed") ||
      low.contains("received status code 401") ||
      low.contains("received status code 403") ||
      low.contains("received status code 502") ||
      low.contains("received status code 503") ||
      low.contains("could not get 'https://") ||
      low.contains("could not head 'https://")

  fun isStrictDependencyFailure(low: String): Boolean =
    low.contains("could not find com.") ||
      low.contains("could not find androidx.") ||
      low.contains("could not find org.") ||
      low.contains("could not find io.") ||
      low.contains("could not resolve all dependencies") ||
      low.contains("could not resolve all files for configuration") ||
      low.contains("package androidx.appcompat") ||
      low.contains("unresolved reference: appcompat") ||
      low.contains("unresolved reference: navhost") ||
      low.contains("unresolved reference: coil") ||
      low.contains("unresolved reference: asyncimage") ||
      low.contains("unresolved reference: retrofit2") ||
      low.contains("unresolved reference: okhttp3") ||
      (low.contains("does not exist") && low.contains("package "))

  fun computeNormalizedFingerprint(
    errorLog: String,
    category: ErrorCategory,
    site: ErrorSite,
  ): String {
    val coreLine =
      errorLog
        .lineSequence()
        .firstOrNull { line ->
          val l = line.lowercase()
          l.contains("unresolved reference") ||
            l.contains("cannot infer type") ||
            l.contains("script compilation") ||
            l.contains("execution failed for task") ||
            l.contains("exception") ||
            l.contains("could not find") ||
            l.contains("aapt") ||
            l.contains("error:") ||
            l.contains("e:")
        }
        ?.trim()
        ?: AutoErrorFixer.computeErrorSignature(errorLog)
    val normalizedMsg =
      coreLine
        .replace(Regex("/data/data/com\\.termux/files/home/LXR-AppBuilder/[^/\\s]+/"), "<WS>/")
        .replace(Regex("\\d+s$"), "")
        .trim()
    return sha256("${category.name}|${site.relativeFilePath.orEmpty()}|${site.lineNumber ?: 0}|$normalizedMsg")
  }

  fun inspectAffectedSource(
    project: AppBuilderProject,
    site: ErrorSite,
    sharedDir: File? = null,
  ): SourceInspectionContext {
    val targetPath =
      site.relativeFilePath
        ?: project.files.keys.firstOrNull { it.endsWith("build.gradle.kts") && it.startsWith("app/") }
    val diskContent =
      if (targetPath != null && sharedDir != null) {
        val f = File(sharedDir, targetPath)
        if (f.exists() && f.isFile && f.canRead()) runCatching { f.readText(Charsets.UTF_8) }.getOrNull() else null
      } else null
    val content = diskContent ?: targetPath?.let { project.files[it] }
    val lines = content?.lines().orEmpty()
    val window =
      if (lines.isNotEmpty()) {
        val targetLine = (site.lineNumber ?: 1).coerceIn(1, lines.size)
        val from = (targetLine - 5).coerceAtLeast(1)
        val to = (targetLine + 5).coerceAtMost(lines.size)
        (from..to).joinToString("\n") { ln ->
          val marker = if (ln == targetLine) ">>" else "  "
          "$marker ${ln.toString().padStart(3)}: ${lines[ln - 1]}"
        }
      } else {
        ""
      }
    val imports = lines.filter { it.trimStart().startsWith("import ") }.map { it.trim() }
    return SourceInspectionContext(site, targetPath, content, window, imports)
  }

  fun buildUnifiedDiff(filePath: String, before: String, after: String): String {
    if (before == after) return "(কোনো পরিবর্তন নেই)"
    val oldLines = before.lines()
    val newLines = after.lines()
    val sb = StringBuilder("--- $filePath\n+++ $filePath\n")
    val max = maxOf(oldLines.size, newLines.size)
    var shown = 0
    for (i in 0 until max) {
      val o = oldLines.getOrNull(i)
      val n = newLines.getOrNull(i)
      if (o != n) {
        if (o != null) sb.appendLine("- ${i + 1}: $o")
        if (n != null) sb.appendLine("+ ${i + 1}: $n")
        shown++
        if (shown >= 14) {
          sb.appendLine("... (আরো পরিবর্তিত লাইন আছে)")
          break
        }
      }
    }
    return sb.toString().trimEnd()
  }

  fun validatePatchedContent(filePath: String, content: String): PatchValidationResult {
    if (content.isBlank()) return PatchValidationResult(false, "$filePath খালি রাখা যাবে না।")
    return when {
      filePath.endsWith(".kt") || filePath.endsWith(".kts") || filePath.endsWith(".java") -> {
        val openBraces = content.count { it == '{' }
        val closeBraces = content.count { it == '}' }
        val openParens = content.count { it == '(' }
        val closeParens = content.count { it == ')' }
        when {
          openBraces != closeBraces ->
            PatchValidationResult(false, "$filePath-এ বন্ধনী '{' ($openBraces) এবং '}' ($closeBraces) মিলছে না।")
          openParens != closeParens ->
            PatchValidationResult(false, "$filePath-এ বন্ধনী '(' ($openParens) এবং ')' ($closeParens) মিলছে না।")
          else -> PatchValidationResult(true, "$filePath সিনট্যাক্স ও বন্ধনী যাচাই পাস করেছে ✓")
        }
      }
      filePath.endsWith(".xml") -> {
        val trimmed = content.trim()
        val hasAngle = trimmed.startsWith("<") && trimmed.endsWith(">")
        val hasUnescapedAmp = Regex("&(?!amp;|lt;|gt;|quot;|apos;|#\\d+;|#x[0-9a-fA-F]+;)").containsMatchIn(content)
        when {
          !hasAngle -> PatchValidationResult(false, "$filePath বৈধ XML ট্যাগ দিয়ে শুরু/শেষ হয়নি।")
          hasUnescapedAmp -> PatchValidationResult(false, "$filePath-এ অসমর্থিত '&' ক্যারেক্টার রয়েছে।")
          else -> PatchValidationResult(true, "$filePath XML কাঠামো যাচাই পাস করেছে ✓")
        }
      }
      else -> PatchValidationResult(true, "$filePath যাচাই সম্পন্ন ✓")
    }
  }

  fun requiresSensitiveApproval(
    targetPath: String?,
    before: String?,
    after: String?,
    repairCommand: String?,
  ): String? {
    val p = targetPath.orEmpty().lowercase()
    if (p.endsWith(".jks") || p.endsWith(".keystore") || p.contains("keystore.properties")) {
      return "Signing credential ফাইল ($targetPath) পরিবর্তনের আগে আপনার অনুমতি প্রয়োজন।"
    }
    if (p == ".env" || p.contains("secret")) {
      return "সুরক্ষিত সিক্রেট ফাইল ($targetPath) পরিবর্তনের আগে আপনার অনুমতি প্রয়োজন।"
    }
    val cmd = repairCommand.orEmpty().lowercase()
    if (Regex("""\brm\s+-rf\s+[/~]""").containsMatchIn(cmd) || cmd.contains("chmod 777 /")) {
      return "বিপজ্জনক শেল কমান্ড ($repairCommand) চালানোর আগে আপনার অনুমতি প্রয়োজন।"
    }
    if (p.endsWith("androidmanifest.xml") && before != null && after != null) {
      val dangerousPerms = listOf("CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "READ_CONTACTS", "CALL_PHONE")
      val addedDangerous = dangerousPerms.filter { perm -> !before.contains(perm) && after.contains(perm) }
      if (addedDangerous.isNotEmpty()) {
        return "নতুন সেনসিটিভ পারমিশন (${addedDangerous.joinToString()}) Manifest-এ যুক্ত করতে আপনার অনুমতি প্রয়োজন।"
      }
    }
    return null
  }

  fun diagnoseNetworkLayers(context: Context?): NetworkDiagnosticReport {
    val deviceConnected =
      if (context != null) {
        runCatching {
          val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
          val net = cm?.activeNetwork
          val caps = if (net != null) cm.getNetworkCapabilities(net) else null
          caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
      } else {
        true
      }

    if (!deviceConnected) {
      return NetworkDiagnosticReport(
        deviceConnected = false,
        dnsWorking = false,
        tlsGoogleWorking = false,
        mavenRepoWorking = false,
        failureLayer = "DEVICE_CONNECTIVITY",
        detailBn = "ডিভাইসে সক্রিয় ইন্টারনেট/নেটওয়ার্ক কানেকশন পাওয়া যায়নি (ConnectivityManager verified)।",
      )
    }

    val dnsOk = runCatching { InetAddress.getByName("dl.google.com") != null }.getOrDefault(false)
    if (!dnsOk) {
      return NetworkDiagnosticReport(
        deviceConnected = true,
        dnsWorking = false,
        tlsGoogleWorking = false,
        mavenRepoWorking = false,
        failureLayer = "DNS_RESOLUTION",
        detailBn = "ডিভাইসে নেটওয়ার্ক আছে, কিন্তু DNS (dl.google.com) রেজোলিউশন ব্যর্থ হয়েছে।",
      )
    }

    val googleStatus = probeHttpHead("https://dl.google.com/dl/android/maven2/master-index.xml")
    val mavenStatus = probeHttpHead("https://repo.maven.apache.org/maven2/")
    val tlsOk = googleStatus in 200..399
    val mavenOk = mavenStatus in 200..399

    val layer =
      when {
        !tlsOk && googleStatus == -1 -> "HTTPS_TLS_OR_FIREWALL"
        !tlsOk -> "GOOGLE_MAVEN_HTTP_$googleStatus"
        !mavenOk -> "MAVEN_CENTRAL_HTTP_$mavenStatus"
        else -> "REPO_OR_ARTIFACT_SPECIFIC"
      }
    val detail =
      when {
        tlsOk && mavenOk ->
          "ডিভাইস ইন্টারনেট ✓, DNS ✓, Google Maven ($googleStatus) ✓ ও Maven Central ($mavenStatus) ✓ সব সচল — সমস্যাটি নির্দিষ্ট ডিপেন্ডেন্সি বা রিপোজিটরি ভার্সনে।"
        !tlsOk ->
          "ইন্টারনেট ও DNS সচল, কিন্তু Google Maven HTTPS সংযোগ ব্যর্থ (HTTP $googleStatus)।"
        else ->
          "ইন্টারনেট ও Google Maven সচল, কিন্তু Maven Central ব্যর্থ (HTTP $mavenStatus)।"
      }
    return NetworkDiagnosticReport(deviceConnected, dnsOk, tlsOk, mavenOk, layer, detail)
  }

  private fun probeHttpHead(urlStr: String): Int =
    runCatching {
      val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "HEAD"
        connectTimeout = 2500
        readTimeout = 2500
      }
      val code = conn.responseCode
      conn.disconnect()
      code
    }.getOrDefault(-1)

  /**
   * Executes the full Root-Cause-First diagnostic & surgical repair pipeline with Anti-Loop checks.
   */
  fun runRootCauseRepair(
    project: AppBuilderProject,
    errorLog: String,
    failedCommand: String,
    attemptHistory: List<FailedRepairAttempt>,
    sharedDir: File? = null,
    termuxStatus: TermuxEnvironmentStatus = TermuxEnvironmentStatus(),
    context: Context? = null,
  ): RootCauseRepairResult {
    val realSnippet = AutoErrorFixer.extractRealErrorSnippet(errorLog)
    val site = parseErrorSite(errorLog, project)
    val category = classifyErrorCategory(errorLog, site)
    val fingerprint = computeNormalizedFingerprint(errorLog, category, site)
    val nextAttemptNum = attemptHistory.size + 1
    val inspection = inspectAffectedSource(project, site, sharedDir)

    // Anti-Loop Rule 1 & 6: Check prior attempts with identical fingerprint
    val sameFingerprintAttempts = attemptHistory.filter { it.fingerprint == fingerprint }
    val tooManyTotalAttempts = attemptHistory.size >= MAX_SESSION_REPAIR_ATTEMPTS

    val workingFiles = project.files.toMutableMap()
    val backups = mutableListOf<FileBackupSnapshot>()
    var rootCauseBn = ""
    var suggestedFixBn = ""
    var affectedPath: String? = inspection.resolvedFilePath
    var repairCmd: String? = null
    var appliedPatch = false
    var isTransientNet = false
    var networkSummary = ""

    when (category) {
      ErrorCategory.GRADLE_KOTLIN_DSL -> {
        val gradlePath = inspection.resolvedFilePath?.takeIf { it.endsWith(".kts") } ?: "app/build.gradle.kts"
        val orig = workingFiles[gradlePath].orEmpty()
        val low = errorLog.lowercase()
        var patched = orig
        if (
          (low.contains("javapluginextension") || low.contains("unresolved reference 'util'") || low.contains("unresolved reference: util")) &&
            orig.contains("java.util.Properties")
        ) {
          rootCauseBn =
            "$gradlePath-এর লাইন ${site.lineNumber ?: 11}-এ Gradle Kotlin DSL `java` প্লাগইন এক্সটেনশনের সাথে `java.util.Properties()` কনফ্লিক্ট হয়ে Type Inference ('R') ভেঙে গেছে।"
          if (!patched.contains("import java.util.Properties")) {
            patched = "import java.io.InputStream\nimport java.util.Properties\n\n$patched"
          } else if (!patched.contains("import java.io.InputStream")) {
            patched = "import java.io.InputStream\n$patched"
          }
          patched = patched.replace("java.util.Properties()", "Properties()")
          patched = patched.replace(
            Regex("""\.inputStream\(\)\.use\s*\{\s*releaseProps\.load\(it\)\s*\}"""),
            ".inputStream().use<InputStream, Unit> { stream -> releaseProps.load(stream) }",
          )
          suggestedFixBn =
            "$gradlePath-এর শীর্ষে `import java.util.Properties` ও `InputStream` যোগ করে `Properties()` এবং টাইপ-সেফ `.use<InputStream, Unit>` প্যাচ করা হয়েছে।"
          affectedPath = gradlePath
        } else if (low.contains("cannot infer type for type parameter") && orig.contains(".inputStream().use")) {
          rootCauseBn = "$gradlePath ফাইলে `.inputStream().use { ... }` ল্যাম্বডার রিটার্ন টাইপ 'R' অনুমান করা যাচ্ছে না।"
          if (!patched.contains("import java.io.InputStream")) {
            patched = "import java.io.InputStream\n$patched"
          }
          patched = patched.replace(
            Regex("""\.inputStream\(\)\.use\s*\{\s*releaseProps\.load\(it\)\s*\}"""),
            ".inputStream().use<InputStream, Unit> { stream -> releaseProps.load(stream) }",
          )
          suggestedFixBn = "$gradlePath-এ explicit `use<InputStream, Unit>` টাইপ প্যারামিটার যোগ করা হয়েছে।"
          affectedPath = gradlePath
        }

        if (patched != orig && patched.isNotBlank()) {
          val valRes = validatePatchedContent(gradlePath, patched)
          if (valRes.valid) {
            backups += FileBackupSnapshot(gradlePath, orig, reason = "Before Gradle Kotlin DSL repair")
            workingFiles[gradlePath] = patched
            appliedPatch = true
          } else {
            rootCauseBn = valRes.reasonBn
          }
        }
        if (!appliedPatch && rootCauseBn.isBlank()) {
          rootCauseBn = "$gradlePath-এ Gradle Kotlin DSL স্ক্রিপ্ট কম্পাইলেশন ত্রুটি (Line ${site.lineNumber ?: "?"}): ${site.focusMessage}"
          suggestedFixBn = "সোর্স ফাইল পরিদর্শন সম্পন্ন — অটো-প্যাচ নিশ্চিত না হওয়ায় কোড এডিটরে লাইন ${site.lineNumber ?: 1} যাচাই অথবা AI রিপিয়ার ব্যবহার করুন।"
        }
      }

      ErrorCategory.KOTLIN_SOURCE -> {
        val ktPath =
          inspection.resolvedFilePath?.takeIf { it.endsWith(".kt") }
            ?: workingFiles.keys.firstOrNull { it.endsWith("MainActivity.kt") }
        val orig = ktPath?.let { workingFiles[it] }.orEmpty()
        var patched = orig
        val unresolvedMatch = Regex("""Unresolved reference(?::|\s+')\s*([A-Za-z0-9_]+)'?""").find(errorLog)
        val missingSym = unresolvedMatch?.groupValues?.getOrNull(1)
        if (ktPath != null && orig.isNotBlank() && missingSym != null) {
          val importLine =
            if (missingSym == "R") "import ${project.packageName}.R"
            else KOTLIN_COMMON_IMPORTS[missingSym]
          if (importLine != null && !orig.contains(importLine)) {
            val pkgLineEnd = orig.indexOf('\n', orig.indexOf("package ").coerceAtLeast(0))
            patched =
              if (pkgLineEnd > 0) orig.substring(0, pkgLineEnd + 1) + "\n$importLine\n" + orig.substring(pkgLineEnd + 1)
              else "$importLine\n$orig"
            rootCauseBn = "$ktPath-এ `$missingSym` রেফারেন্সের ইম্পোর্ট মিসিং ছিল (Line ${site.lineNumber ?: "?"})।"
            suggestedFixBn = "$ktPath-এ `$importLine` টার্গেটেড প্যাচ হিসেবে যোগ করা হয়েছে।"
          }
        }
        if (patched != orig && ktPath != null) {
          val valRes = validatePatchedContent(ktPath, patched)
          if (valRes.valid) {
            backups += FileBackupSnapshot(ktPath, orig, reason = "Before Kotlin import/source repair")
            workingFiles[ktPath] = patched
            affectedPath = ktPath
            appliedPatch = true
          }
        }
        if (!appliedPatch) {
          rootCauseBn = "${ktPath ?: "Kotlin file"} (Line ${site.lineNumber ?: "?"})-এ কোড ত্রুটি: ${site.focusMessage.take(160)}"
          suggestedFixBn = "সংশ্লিষ্ট লাইন ও সিনট্যাক্স পরিদর্শন করা হয়েছে; কাস্টম লজিক ঠিক করতে কোড এডিটর বা Gemini স্ট্রাকচার্ড রিপিয়ার ব্যবহার করুন।"
        }
      }

      ErrorCategory.JAVA_SOURCE -> {
        val javaPath = inspection.resolvedFilePath ?: workingFiles.keys.firstOrNull { it.endsWith(".java") }
        rootCauseBn = "${javaPath ?: "Java source"} (Line ${site.lineNumber ?: "?"}): ${site.focusMessage.take(160)}"
        suggestedFixBn = "Java সিম্বল ও ইম্পোর্ট পরীক্ষা করুন।"
      }

      ErrorCategory.DEPENDENCY_RESOLUTION -> {
        val gradlePath = "app/build.gradle.kts"
        val orig = workingFiles[gradlePath].orEmpty()
        val low = errorLog.lowercase()
        var patched = orig
        val added = mutableListOf<String>()
        if ((low.contains("appcompat") || low.contains("material")) && !patched.contains("androidx.appcompat:appcompat")) {
          added += """  implementation("androidx.appcompat:appcompat:1.7.0")"""
          added += """  implementation("com.google.android.material:material:1.12.0")"""
        }
        if ((low.contains("coil") || low.contains("asyncimage")) && !patched.contains("io.coil-kt:coil-compose")) {
          added += """  implementation("io.coil-kt:coil-compose:2.7.0")"""
        }
        if (low.contains("retrofit") && !patched.contains("com.squareup.retrofit2:retrofit")) {
          added += """  implementation("com.squareup.retrofit2:retrofit:2.11.0")"""
        }
        if (low.contains("okhttp") && !patched.contains("com.squareup.okhttp3:okhttp")) {
          added += """  implementation("com.squareup.okhttp3:okhttp:4.12.0")"""
        }
        if ((low.contains("navigation") || low.contains("navhost")) && !patched.contains("navigation-compose")) {
          added += """  implementation("androidx.navigation:navigation-compose:2.8.9")"""
        }
        if (low.contains("compose") && !patched.contains("compose-bom")) {
          added += """  implementation(platform("androidx.compose:compose-bom:2024.09.00"))"""
          added += """  implementation("androidx.compose.material3:material3")"""
        }
        if (added.isNotEmpty() && patched.contains("dependencies {")) {
          patched = patched.replaceFirst("dependencies {", "dependencies {\n${added.joinToString("\n")}")
          val valRes = validatePatchedContent(gradlePath, patched)
          if (valRes.valid) {
            backups += FileBackupSnapshot(gradlePath, orig, reason = "Before dependency coordinate patch")
            workingFiles[gradlePath] = patched
            affectedPath = gradlePath
            appliedPatch = true
            rootCauseBn = "মিসিং Android/Jetpack ডিপেন্ডেন্সি শনাক্ত হয়েছে।"
            suggestedFixBn = "$gradlePath-এ নির্দিষ্ট ডিপেন্ডেন্সি যোগ ও যাচাই করা হয়েছে।"
          }
        }
        if (!appliedPatch) {
          rootCauseBn = "ডিপেন্ডেন্সি রেজোলিউশন ব্যর্থ: ${site.focusMessage.take(180)}"
          suggestedFixBn = "settings.gradle.kts-এ `google()`/`mavenCentral()` ও লাইব্রেরির ভার্সন কো-অর্ডিনেট যাচাই করুন।"
        }
      }

      ErrorCategory.ANDROID_RESOURCE_XML -> {
        val low = errorLog.lowercase()
        val isAaptBinary =
          low.contains("exec format error") ||
            (low.contains("aapt2") && (low.contains("cannot run program") || low.contains("aapt2daemon") || low.contains("loading shared libraries")))
        if (isAaptBinary) {
          val gpPath = "gradle.properties"
          val orig = workingFiles[gpPath].orEmpty()
          val overrideLine = "android.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2"
          if (!orig.contains(overrideLine)) {
            val patched = (orig.lines().filterNot { it.startsWith("android.aapt2FromMavenOverride=") } + overrideLine).joinToString("\n").trim() + "\n"
            backups += FileBackupSnapshot(gpPath, orig, reason = "Before native Termux AAPT2 override")
            workingFiles[gpPath] = patched
            affectedPath = gpPath
            appliedPatch = true
            rootCauseBn = "Termux ARM64 ফোনে বিল্ট-ইন AAPT2 বাইনারি incompatible।"
            suggestedFixBn = "gradle.properties-এ Termux নেটিভ AAPT2 ওভাররাইড সেট করা হয়েছে।"
          }
        } else {
          val xmlPath =
            inspection.resolvedFilePath?.takeIf { it.endsWith(".xml") }
              ?: workingFiles.keys.firstOrNull { it.endsWith("strings.xml") || it.endsWith("activity_main.xml") }
          val orig = xmlPath?.let { workingFiles[it] }.orEmpty()
          if (xmlPath != null && orig.isNotBlank()) {
            val repairedXml = orig.replace(Regex("&(?!amp;|lt;|gt;|quot;|apos;|#\\d+;|#x[0-9a-fA-F]+;)"), "&amp;")
            if (repairedXml != orig && validatePatchedContent(xmlPath, repairedXml).valid) {
              backups += FileBackupSnapshot(xmlPath, orig, reason = "Before XML entity repair")
              workingFiles[xmlPath] = repairedXml
              affectedPath = xmlPath
              appliedPatch = true
              rootCauseBn = "$xmlPath-এ আন-এস্কেপড '&' বা XML সিনট্যাক্স ত্রুটি পাওয়া গেছে (Line ${site.lineNumber ?: "?"})।"
              suggestedFixBn = "$xmlPath পরিষ্কার XML-এ মেরামত ও যাচাই করা হয়েছে।"
            }
          }
        }
        if (!appliedPatch && rootCauseBn.isBlank()) {
          rootCauseBn = "${site.relativeFilePath ?: "XML Resource"} (Line ${site.lineNumber ?: "?"})-এ রিসোর্স ত্রুটি: ${site.focusMessage.take(160)}"
          suggestedFixBn = "সংশ্লিষ্ট XML ট্যাগ, অ্যাট্রিবিউট ও রিসোর্স নাম যাচাই করুন।"
        }
      }

      ErrorCategory.ANDROID_MANIFEST -> {
        val mfPath = "app/src/main/AndroidManifest.xml"
        val orig = workingFiles[mfPath].orEmpty()
        var patched = orig
        if (orig.isNotBlank()) {
          // Fix misplaced <uses-permission .../> nested inside <application>
          val appIdx = patched.indexOf("<application")
          val closeAppIdx = patched.indexOf("</application>")
          if (appIdx in 0 until closeAppIdx) {
            val insideApp = patched.substring(appIdx, closeAppIdx)
            val misplaced = Regex("""<uses-permission[^>]*/>\s*""").findAll(insideApp).map { it.value.trim() }.toList()
            if (misplaced.isNotEmpty()) {
              var fixedBody = insideApp
              misplaced.forEach { m -> fixedBody = fixedBody.replace(m, "") }
              patched = patched.substring(0, appIdx) + misplaced.joinToString("\n    ") + "\n    " + fixedBody + patched.substring(closeAppIdx)
            }
          }
          // Fix missing android:exported="true" on launcher activity
          if (patched.contains("android.intent.action.MAIN") && !patched.contains("android:exported=")) {
            patched = patched.replaceFirst("android:name=\".MainActivity\"", "android:name=\".MainActivity\"\n            android:exported=\"true\"")
          }
        }
        if (patched != orig && validatePatchedContent(mfPath, patched).valid) {
          backups += FileBackupSnapshot(mfPath, orig, reason = "Before Manifest structural repair")
          workingFiles[mfPath] = patched
          affectedPath = mfPath
          appliedPatch = true
          rootCauseBn = "AndroidManifest.xml-এ `<uses-permission>` অবস্থান বা `android:exported` কনফিগারেশন ত্রুটি ছিল।"
          suggestedFixBn = "AndroidManifest.xml কাঠামো সংশোধন ও ভ্যালিডেট করা হয়েছে।"
        } else {
          rootCauseBn = "AndroidManifest.xml ত্রুটি (Line ${site.lineNumber ?: "?"}): ${site.focusMessage.take(160)}"
          suggestedFixBn = "Manifest ডিক্লারেশন, প্যাকেজ বা পারমিশন মার্জ কনফ্লিক্ট যাচাই করুন।"
        }
      }

      ErrorCategory.RUNTIME_CRASH -> {
        val traceFile = inspection.resolvedFilePath
        rootCauseBn =
          "রানটাইম ক্র্যাশ (${traceFile ?: "Runtime"} Line ${site.lineNumber ?: "?"}): ${site.focusMessage.take(180)}"
        suggestedFixBn =
          when {
            errorLog.contains("ActivityNotFoundException") ->
              "AndroidManifest.xml-এ লক্ষ্য Activity রেজিস্টার করা আছে কিনা এবং প্যাকেজ নাম সঠিক কিনা যাচাই করুন।"
            errorLog.contains("SecurityException") ->
              "AndroidManifest.xml-এ প্রয়োজনীয় পারমিশন ডিক্লেয়ার এবং রানটাইম পারমিশন রিকোয়েস্ট যাচাই করুন।"
            else -> "স্ট্যাক ট্রেসের লাইন ${site.lineNumber ?: "?"} পরিদর্শন করে Null/State চেক যোগ করুন।"
          }
      }

      ErrorCategory.ENVIRONMENT_TOOLING -> {
        val low = errorLog.lowercase()
        when {
          low.contains("allow-external-apps") || (low.contains("termux") && low.contains("permission")) -> {
            rootCauseBn = "Termux-এ `allow-external-apps=true` বা `RUN_COMMAND` অনুমতি সক্রিয় নেই।"
            suggestedFixBn = "Termux কনফিগারেশন ফিক্স কমান্ড প্রস্তুত করা হয়েছে।"
            repairCmd = "mkdir -p ~/.termux && (grep -q 'allow-external-apps' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties) && termux-reload-settings"
            appliedPatch = true
          }
          low.contains("command not found") -> {
            rootCauseBn = "Termux-এ প্রয়োজনীয় প্যাকেজ (openjdk-17 / gradle / aapt2) ইনস্টল নেই।"
            suggestedFixBn = "`pkg install` কমান্ড দিয়ে প্রয়োজনীয় টুল ইনস্টল করা প্রয়োজন।"
            repairCmd = LxrTermuxTerminalEngine.PACKAGE_INSTALL_COMMAND
            appliedPatch = true
          }
          low.contains("sdk location not found") || low.contains("android_home") || low.contains("failed to find target with hash string") -> {
            rootCauseBn = "Android SDK পাথ (`ANDROID_HOME` / `local.properties`) বা প্ল্যাটফর্ম ৩৬ অনুপস্থিত।"
            suggestedFixBn = "`local.properties` ও `sdkmanager platforms;android-36` সেটআপ কমান্ড প্রস্তুত হয়েছে।"
            repairCmd =
              "mkdir -p ~/android-sdk/cmdline-tools && export ANDROID_HOME=~/android-sdk ANDROID_SDK_ROOT=~/android-sdk && printf 'sdk.dir=%s\\n' \"\$ANDROID_HOME\" > ~/LXR-AppBuilder/${project.slug}/local.properties && (yes | sdkmanager --licenses >/dev/null 2>&1 || true) && sdkmanager 'platforms;android-36' 'build-tools;35.0.0'"
            appliedPatch = true
          }
          low.contains("outofmemory") || low.contains("metaspace") || low.contains("exit code 130") -> {
            val gpPath = "gradle.properties"
            val orig = workingFiles[gpPath].orEmpty()
            val patched = "org.gradle.jvmargs=-Xmx640m -Dfile.encoding=UTF-8\norg.gradle.daemon=false\norg.gradle.parallel=false\norg.gradle.workers.max=2\nkotlin.compiler.execution.strategy=in-process\nandroid.useAndroidX=true\nandroid.nonTransitiveRClass=true\n"
            if (patched != orig) {
              backups += FileBackupSnapshot(gpPath, orig, reason = "Before low-memory Termux Gradle patch")
              workingFiles[gpPath] = patched
              affectedPath = gpPath
              repairCmd = LxrTermuxTerminalEngine.LOCK_CLEANUP_COMMAND
              appliedPatch = true
              rootCauseBn = "Exit 130 / OOM — Termux মেমোরি বা Phantom Process Killer-এর কারণে Gradle বন্ধ হয়েছে।"
              suggestedFixBn = "gradle.properties-এ `-Xmx640m` ও `--no-daemon` প্রয়োগ এবং লক পরিষ্কার করা হয়েছে।"
            }
          }
        }
      }

      ErrorCategory.NETWORK_DIAGNOSTIC -> {
        val netReport = diagnoseNetworkLayers(context)
        networkSummary = netReport.detailBn
        isTransientNet = netReport.deviceConnected && netReport.dnsWorking
        rootCauseBn = netReport.detailBn
        suggestedFixBn =
          if (!netReport.deviceConnected) {
            "ডিভাইসে ইন্টারনেট সংযোগ চালু করে পুনরায় চেষ্টা করুন (সোর্স কোড ফাইল অক্ষত আছে)।"
          } else {
            "ইন্টারনেট ও DNS সচল আছে (${netReport.failureLayer}) — অস্থায়ী নেটওয়ার্ক বিরতির কারণে ১ বার রিট্রাই করা যেতে পারে অথবা রিপোজিটরি URL যাচাই করুন।"
          }
      }

      ErrorCategory.UNKNOWN -> {
        rootCauseBn = "অজানা বা অস্পষ্ট ত্রুটি: ${site.focusMessage.take(180)}"
        suggestedFixBn = "NEEDS INVESTIGATION — অনুমান করে কোনো পরিবর্তন করা হয়নি; সম্পূর্ণ বিল্ড লগ অথবা সংশ্লিষ্ট সোর্স ফাইল পরিদর্শন করুন।"
      }
    }

    val diffText =
      if (affectedPath != null && workingFiles[affectedPath] != project.files[affectedPath]) {
        buildUnifiedDiff(affectedPath, project.files[affectedPath].orEmpty(), workingFiles[affectedPath].orEmpty())
      } else {
        ""
      }
    val patchHash = sha256("$diffText|${repairCmd.orEmpty()}")

    // Enforce Anti-Loop Rule 1, 2, 3, 4 & 6
    val duplicatePatchFailedBefore =
      sameFingerprintAttempts.any { prev ->
        prev.patchHash == patchHash || (!appliedPatch && prev.attemptedSolution == suggestedFixBn)
      }
    val blockedUnchangedSourceError =
      sameFingerprintAttempts.isNotEmpty() &&
        !appliedPatch &&
        !isTransientNet

    val isLoopBlocked =
      (sameFingerprintAttempts.isNotEmpty() && duplicatePatchFailedBefore) ||
        blockedUnchangedSourceError ||
        tooManyTotalAttempts

    val approvalReason =
      if (!isLoopBlocked) {
        requiresSensitiveApproval(
          targetPath = affectedPath,
          before = affectedPath?.let { project.files[it] },
          after = affectedPath?.let { workingFiles[it] },
          repairCommand = repairCmd,
        )
      } else null

    val finalFiles =
      if (isLoopBlocked || approvalReason != null) project.files
      else workingFiles

    val finalApplied = appliedPatch && !isLoopBlocked && approvalReason == null
    val finalStatus =
      when {
        approvalReason != null -> RepairLifecycleStatus.NEEDS_APPROVAL
        isLoopBlocked -> RepairLifecycleStatus.BLOCKED
        finalApplied -> RepairLifecycleStatus.PATCH_PREPARED
        category == ErrorCategory.ENVIRONMENT_TOOLING && !termuxStatus.termuxInstalled -> RepairLifecycleStatus.BLOCKED
        category == ErrorCategory.NETWORK_DIAGNOSTIC && !isTransientNet -> RepairLifecycleStatus.BLOCKED
        else -> RepairLifecycleStatus.ROOT_CAUSE_FOUND
      }

    if (isLoopBlocked && sameFingerprintAttempts.isNotEmpty()) {
      val prev = sameFingerprintAttempts.last()
      suggestedFixBn =
        "একই ত্রুটি (${category.labelEn}, প্রচেষ্টা #${prev.attemptNumber}) পুনরাবৃত্তি হওয়ায় অন্ধ রিট্রাই ব্লক করা হয়েছে। সোর্স কোড বা পরিবেশ পরিবর্তন ছাড়া একই কমান্ড আর চালানো হবে না।"
    }

    val diag =
      BuildErrorDiagnosis(
        rawLogSnippet = realSnippet,
        rootCauseBn = rootCauseBn,
        suggestedFixBn = approvalReason ?: suggestedFixBn,
        affectedFile = affectedPath,
        autoFixApplied = finalApplied,
        attemptCount = nextAttemptNum,
        isRepeatedSameError = isLoopBlocked || sameFingerprintAttempts.isNotEmpty(),
        repairStatus = finalStatus,
        errorCategory = category,
        errorFingerprint = fingerprint,
        lineNumber = site.lineNumber,
        patchDiffPreview = diffText,
        patchHash = patchHash,
        requiresUserApproval = approvalReason != null,
        approvalReasonBn = approvalReason.orEmpty(),
        isTemporaryNetworkFailure = isTransientNet && !isLoopBlocked,
        networkReportSummary = networkSummary,
      )

    val attemptRecord =
      FailedRepairAttempt(
        fingerprint = fingerprint,
        category = category,
        rootCause = rootCauseBn,
        failedCommand = failedCommand,
        affectedFile = affectedPath,
        lineNumber = site.lineNumber,
        attemptNumber = nextAttemptNum,
        attemptedSolution = suggestedFixBn,
        patchHash = patchHash,
        previousResult = if (finalApplied) "PATCH_VALIDATED" else finalStatus.badgeText,
        isTransientNetworkError = isTransientNet,
      )

    return RootCauseRepairResult(
      diagnosis = diag,
      updatedFiles = finalFiles,
      backups = if (finalApplied) backups else emptyList(),
      repairCommand = if (isLoopBlocked || approvalReason != null) null else repairCmd,
      newAttemptRecord = attemptRecord,
      blockedByAntiLoop = isLoopBlocked,
    )
  }
}
