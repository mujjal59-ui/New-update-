package com.example.builder

import android.content.Context
import android.os.Build
import android.os.StatFs
import com.example.service.LxrSecretRedactor
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Explicitly distinguishes genuine PRoot Full Linux userspace from the isolated
 * Android /system/bin/sh fallback and external Termux bridge.
 * Never disguises /system/bin/sh as a Full Linux Runtime.
 */
enum class RuntimeBackendMode(val label: String, val isFullLinuxUserspace: Boolean) {
  PROOT_LINUX_USERSPACE("PROOT_LINUX_USERSPACE", true),
  ANDROID_SH_FALLBACK("ANDROID_SH_FALLBACK", false),
  EXTERNAL_TERMUX_BRIDGE("EXTERNAL_TERMUX_BRIDGE", false),
}

data class LinuxToolAvailability(
  val tool: String,
  val available: Boolean,
  val resolvedPath: String,
)

data class LinuxRuntimeEnvironmentInfo(
  val activeMode: RuntimeBackendMode,
  val fullLinuxUserspaceAvailable: Boolean,
  val prootBinaryPath: String?,
  val rootfsPath: String?,
  val distroIdentity: String,
  val executablePath: String,
  val homeDirPath: String,
  val supportedAbis: List<String>,
  val availableStorageMb: Long,
  val requiredAlpineStorageMb: Long = 150L,
  val requiredDebianStorageMb: Long = 450L,
  val toolAvailability: List<LinuxToolAvailability>,
  val architecturalGapNote: String,
  val licensingNote: String,
)

data class InternalRuntimeExecResult(
  val backendName: String = "ANDROID_SH_FALLBACK",
  val backendMode: RuntimeBackendMode = RuntimeBackendMode.ANDROID_SH_FALLBACK,
  val runId: String = UUID.randomUUID().toString().take(8),
  val executablePath: String,
  val processId: Long,
  val workingDir: String,
  val command: String,
  val exitCode: Int,
  val stdout: String,
  val stderr: String,
  val durationMs: Long,
  val timedOut: Boolean = false,
  val blockedBySafety: Boolean = false,
  val terminatedByUser: Boolean = false,
  val usedExternalTermux: Boolean = false,
) {
  val succeeded: Boolean
    get() = !blockedBySafety && !timedOut && !terminatedByUser && exitCode == 0

  fun toTelemetryHeader(): String {
    val pidText = if (processId > 0L) processId.toString() else "n/a"
    return "[Backend: $backendName | Mode: ${backendMode.label} | FullLinux: ${backendMode.isFullLinuxUserspace} | Bin: $executablePath | PID: $pidText | Run: $runId | CWD: $workingDir | Exit: $exitCode | ${durationMs}ms | ExternalTermux: $usedExternalTermux]"
  }
}

data class InternalRuntimeSelfTestReport(
  val envInfo: LinuxRuntimeEnvironmentInfo? = null,
  val results: List<InternalRuntimeExecResult>,
  val allPassed: Boolean,
  val summaryText: String,
  val checkedAtMs: Long = System.currentTimeMillis(),
)

/**
 * L.X.R PRO v2.70.6 (Phase 1 Repair) — Honest Android-Compatible Linux Runtime Manager.
 *
 * Key architectural rules:
 * 1) Never silently claims /system/bin/sh is a Full Linux Runtime.
 * 2) Auto-detects a legitimate user/system-provisioned PRoot binary + Linux rootfs under
 *    filesDir/lxr_linux_runtime/ (bin/proot or nativeLibraryDir/libproot.so + rootfs/).
 *    When present, routes commands inside real PRoot Linux userspace with persistent /root.
 * 3) When NO PRoot binary/rootfs is provisioned, clearly labels execution as ANDROID_SH_FALLBACK,
 *    verifies real tool availability (python3, git, apt, apk, pkg, node, gradle), and reports
 *    exact ABI, storage, licensing, and provisioning requirements.
 * 4) Tracks active processes for clean termination, prevents command leaks, enforces timeout,
 *    bounded output (64 KB), secret redaction, and blocks destructive operations.
 */
object LxrInternalRuntimeExecutor {

  const val BACKEND_NAME = "LXR_INTERNAL_RUNTIME"
  private const val MAX_OUTPUT_BYTES = 64 * 1024
  private const val DEFAULT_TIMEOUT_MS = 15_000L
  private const val MIN_FREE_STORAGE_MB = 32L

  val TRACKED_LINUX_TOOLS: List<String> =
    listOf("sh", "ls", "cat", "mkdir", "python3", "git", "apk", "apt", "pkg", "node", "gradle")

  val SPEC_SELF_TEST_COMMANDS: List<String> =
    listOf(
      "echo \"LXR_INTERNAL_TERMINAL_TEST\"",
      "pwd",
      "uname -a",
      "id",
      "whoami",
      "ls -la",
      "mkdir -p ~/lxr_internal_test",
      "echo \"INTERNAL_RUNTIME_OK\" > ~/lxr_internal_test/test.txt",
      "cat ~/lxr_internal_test/test.txt",
    )

  private val DESTRUCTIVE_COMMAND_PATTERNS =
    listOf(
      Regex("""(?i)\brm\s+-[a-z]*r[a-z]*f?\s+/(?:\s|$|\*)"""),
      Regex("""(?i)\bmkfs(?:\.[a-z0-9]+)?\b"""),
      Regex("""(?i)\bdd\s+if=.*of=/dev/"""),
      Regex("""(?i):\s*\(\s*\)\s*\{\s*:\s*\|\s*:\s*&\s*\}\s*;"""),
      Regex("""(?i)\breboot\b|\bshutdown\b|\bpoweroff\b"""),
      Regex("""(?i)\bsu\s+-c\b"""),
    )

  private val activeProcesses = ConcurrentHashMap<String, Process>()

  fun runtimeRootDir(context: Context): File =
    File(context.filesDir, "lxr_internal_runtime").apply { mkdirs() }

  fun homeDir(context: Context): File =
    File(runtimeRootDir(context), "home").apply { mkdirs() }

  fun tmpDir(context: Context): File =
    File(runtimeRootDir(context), "tmp").apply { mkdirs() }

  fun prootBaseDir(context: Context): File =
    File(context.filesDir, "lxr_linux_runtime").apply { mkdirs() }

  fun prootRootfsDir(context: Context): File =
    File(prootBaseDir(context), "rootfs")

  fun prootHomeDir(context: Context): File =
    File(prootRootfsDir(context), "root")

  fun findProotBinary(context: Context): File? {
    val candidates =
      listOf(
        File(context.applicationInfo.nativeLibraryDir ?: "", "libproot.so"),
        File(prootBaseDir(context), "bin/proot"),
        File(context.filesDir, "proot/proot"),
      )
    return candidates.firstOrNull { it.exists() && it.isFile && it.canExecute() }
  }

  fun isValidLinuxRootfs(rootfsDir: File): Boolean {
    if (!rootfsDir.exists() || !rootfsDir.isDirectory) return false
    val hasSh = File(rootfsDir, "bin/sh").exists() || File(rootfsDir, "usr/bin/sh").exists()
    val hasOsRelease = File(rootfsDir, "etc/os-release").exists() || File(rootfsDir, "etc/alpine-release").exists()
    return hasSh && hasOsRelease
  }

  fun readDistroIdentity(rootfsDir: File?): String {
    if (rootfsDir == null) return "Android Shell Fallback (no Linux rootfs provisioned)"
    val osRelease = File(rootfsDir, "etc/os-release")
    if (osRelease.exists() && osRelease.canRead()) {
      val lines = runCatching { osRelease.readLines() }.getOrDefault(emptyList())
      val pretty = lines.firstOrNull { it.startsWith("PRETTY_NAME=") }
        ?.removePrefix("PRETTY_NAME=")
        ?.trim('"', '\'')
      if (!pretty.isNullOrBlank()) return pretty
    }
    val alpineRelease = File(rootfsDir, "etc/alpine-release")
    if (alpineRelease.exists() && alpineRelease.canRead()) {
      val ver = runCatching { alpineRelease.readText().trim() }.getOrDefault("")
      if (ver.isNotBlank()) return "Alpine Linux $ver"
    }
    return "Unknown Linux Rootfs"
  }

  fun resolveShellExecutable(): String {
    val candidates = listOf("/system/bin/sh", "/bin/sh", "/usr/bin/sh")
    candidates.forEach { path ->
      val f = File(path)
      if (f.exists() && f.canExecute()) return f.absolutePath
    }
    return "sh"
  }

  fun availableStorageMb(context: Context): Long =
    runCatching {
      val stat = StatFs(context.filesDir.absolutePath)
      if (stat.blockCountLong <= 0L) -1L else (stat.availableBytes / (1024L * 1024L)).coerceAtLeast(0L)
    }.getOrDefault(-1L)

  fun inspectEnvironment(context: Context): LinuxRuntimeEnvironmentInfo {
    val prootBin = findProotBinary(context)
    val rootfs = prootRootfsDir(context).takeIf { isValidLinuxRootfs(it) }
    val fullLinux = prootBin != null && rootfs != null
    val mode = if (fullLinux) RuntimeBackendMode.PROOT_LINUX_USERSPACE else RuntimeBackendMode.ANDROID_SH_FALLBACK
    val exePath = if (fullLinux) prootBin!!.absolutePath else resolveShellExecutable()
    val home = if (fullLinux) prootHomeDir(context).apply { mkdirs() } else homeDir(context)
    val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
    val freeMb = availableStorageMb(context)
    val tools =
      TRACKED_LINUX_TOOLS.map { tool ->
        val probe = probeToolPath(context, tool, fullLinux, prootBin, rootfs)
        LinuxToolAvailability(tool = tool, available = probe != null, resolvedPath = probe.orEmpty())
      }
    val gapNote =
      if (fullLinux) {
        "PRoot Linux userspace detected at ${rootfs!!.absolutePath} (${readDistroIdentity(rootfs)})."
      } else {
        "No embedded PRoot binary (libproot.so) or Linux rootfs found in APK/filesDir. Falling back honestly to ANDROID_SH_FALLBACK ($exePath). Full apt/pkg/python3/git/node/gradle support requires provisioning a compatible PRoot + rootfs (${abis.joinToString()} ABI) or optional external Termux."
      }
    return LinuxRuntimeEnvironmentInfo(
      activeMode = mode,
      fullLinuxUserspaceAvailable = fullLinux,
      prootBinaryPath = prootBin?.absolutePath,
      rootfsPath = rootfs?.absolutePath,
      distroIdentity = readDistroIdentity(rootfs),
      executablePath = exePath,
      homeDirPath = home.absolutePath,
      supportedAbis = abis,
      availableStorageMb = freeMb,
      toolAvailability = tools,
      architecturalGapNote = gapNote,
      licensingNote = "PRoot is GPL-2.0; Alpine Linux packages are MIT/GPL/BSD; Debian/Ubuntu follow DFSG. Do not bundle unverified or mismatched-ABI binaries inside release APKs without license notices.",
    )
  }

  private fun probeToolPath(
    context: Context,
    tool: String,
    fullLinux: Boolean,
    prootBin: File?,
    rootfs: File?,
  ): String? {
    if (fullLinux && prootBin != null && rootfs != null) {
      val res = executeInternal(context, "command -v $tool 2>/dev/null || true", null, 5_000L, true, null, true)
      val found = res.stdout.lines().firstOrNull()?.trim()
      return found?.takeIf { it.isNotBlank() && it.startsWith("/") }
    }
    val safeTool = tool.replace(Regex("[^a-zA-Z0-9._-]"), "")
    if (safeTool.isBlank()) return null
    val res = executeInternal(context, "command -v $safeTool 2>/dev/null || true", null, 3_000L, true, null, false)
    val found = res.stdout.lines().firstOrNull()?.trim()
    return found?.takeIf { it.isNotBlank() }
  }

  fun isBlockedDestructiveCommand(command: String): String? {
    val hit = DESTRUCTIVE_COMMAND_PATTERNS.firstOrNull { it.containsMatchIn(command) }
    return if (hit != null) {
      "Safety Guard blocked potentially destructive system command inside runtime."
    } else {
      null
    }
  }

  fun activeProcessCount(): Int = activeProcesses.size

  fun terminateProcess(runId: String): Boolean {
    val proc = activeProcesses.remove(runId) ?: return false
    return runCatching {
      proc.destroy()
      if (!proc.waitFor(300L, TimeUnit.MILLISECONDS)) {
        proc.destroyForcibly()
      }
      true
    }.getOrDefault(false)
  }

  fun terminateAllProcesses(): Int {
    val keys = activeProcesses.keys.toList()
    var killed = 0
    keys.forEach { id ->
      if (terminateProcess(id)) killed++
    }
    return killed
  }

  fun execute(
    context: Context,
    rawCommand: String,
    workingDirOverride: File? = null,
    timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    allowSensitiveApprovalBypass: Boolean = false,
  ): InternalRuntimeExecResult {
    val prootBin = findProotBinary(context)
    val rootfs = prootRootfsDir(context).takeIf { isValidLinuxRootfs(it) }
    val useProot = prootBin != null && rootfs != null
    return executeInternal(
      context = context,
      rawCommand = rawCommand,
      workingDirOverride = workingDirOverride,
      timeoutMs = timeoutMs,
      allowSensitiveApprovalBypass = allowSensitiveApprovalBypass,
      onOutputLine = null,
      forceProot = useProot,
    )
  }

  fun executeStreaming(
    context: Context,
    rawCommand: String,
    onOutputLine: (isError: Boolean, line: String) -> Unit,
    workingDirOverride: File? = null,
    timeoutMs: Long = DEFAULT_TIMEOUT_MS,
  ): InternalRuntimeExecResult {
    val prootBin = findProotBinary(context)
    val rootfs = prootRootfsDir(context).takeIf { isValidLinuxRootfs(it) }
    return executeInternal(
      context = context,
      rawCommand = rawCommand,
      workingDirOverride = workingDirOverride,
      timeoutMs = timeoutMs,
      allowSensitiveApprovalBypass = false,
      onOutputLine = onOutputLine,
      forceProot = prootBin != null && rootfs != null,
    )
  }

  private fun executeInternal(
    context: Context,
    rawCommand: String,
    workingDirOverride: File?,
    timeoutMs: Long,
    allowSensitiveApprovalBypass: Boolean,
    onOutputLine: ((Boolean, String) -> Unit)?,
    forceProot: Boolean,
  ): InternalRuntimeExecResult {
    val runId = UUID.randomUUID().toString().take(8)
    val cmd = rawCommand.trim()
    val prootBin = if (forceProot) findProotBinary(context) else null
    val rootfs = if (forceProot) prootRootfsDir(context).takeIf { isValidLinuxRootfs(it) } else null
    val useProot = forceProot && prootBin != null && rootfs != null
    val mode = if (useProot) RuntimeBackendMode.PROOT_LINUX_USERSPACE else RuntimeBackendMode.ANDROID_SH_FALLBACK
    val backendLabel = if (useProot) "LXR_PROOT_LINUX_RUNTIME" else "ANDROID_SH_FALLBACK"
    val exePath = if (useProot) prootBin!!.absolutePath else resolveShellExecutable()
    val home = if (useProot) prootHomeDir(context).apply { mkdirs() } else homeDir(context)
    val tmp = tmpDir(context)
    val cwd = (workingDirOverride?.takeIf { it.exists() && it.isDirectory } ?: home).apply { if (!exists()) mkdirs() }

    if (cmd.isBlank()) {
      return InternalRuntimeExecResult(
        backendName = backendLabel,
        backendMode = mode,
        runId = runId,
        executablePath = exePath,
        processId = -1L,
        workingDir = cwd.absolutePath,
        command = cmd,
        exitCode = 2,
        stdout = "",
        stderr = "Empty command.",
        durationMs = 0L,
      )
    }

    val freeMb = availableStorageMb(context)
    if (freeMb in 0L until MIN_FREE_STORAGE_MB) {
      return InternalRuntimeExecResult(
        backendName = backendLabel,
        backendMode = mode,
        runId = runId,
        executablePath = exePath,
        processId = -1L,
        workingDir = cwd.absolutePath,
        command = LxrSecretRedactor.redactSecrets(cmd),
        exitCode = 28,
        stdout = "",
        stderr = "Low storage guard: only ${freeMb}MB free (minimum ${MIN_FREE_STORAGE_MB}MB required).",
        durationMs = 0L,
      )
    }

    if (!allowSensitiveApprovalBypass) {
      val blockReason = isBlockedDestructiveCommand(cmd)
      if (blockReason != null) {
        return InternalRuntimeExecResult(
          backendName = backendLabel,
          backendMode = mode,
          runId = runId,
          executablePath = exePath,
          processId = -1L,
          workingDir = cwd.absolutePath,
          command = LxrSecretRedactor.redactSecrets(cmd),
          exitCode = 126,
          stdout = "",
          stderr = blockReason,
          durationMs = 0L,
          blockedBySafety = true,
        )
      }
    }

    val startMs = System.currentTimeMillis()
    var process: Process? = null
    return try {
      val pb =
        if (useProot) {
          ProcessBuilder(
            prootBin!!.absolutePath,
            "--link2symlink",
            "-0",
            "--rootfs=${rootfs!!.absolutePath}",
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "${tmp.absolutePath}:/tmp",
            "-w", "/root",
            "/bin/sh", "-c", cmd,
          )
        } else {
          ProcessBuilder(exePath, "-c", cmd)
        }
      pb.directory(cwd)
      val env = pb.environment()
      env["HOME"] = if (useProot) "/root" else home.absolutePath
      env["TMPDIR"] = if (useProot) "/tmp" else tmp.absolutePath
      env["LXR_RUNTIME_BACKEND"] = backendLabel
      env["LXR_RUNTIME_MODE"] = mode.label
      env["LXR_INTERNAL_SANDBOX"] = runtimeRootDir(context).absolutePath
      env["TERM"] = "xterm-256color"
      if (useProot) {
        env["PROOT_TMP_DIR"] = tmp.absolutePath
      }

      process = pb.start()
      activeProcesses[runId] = process
      val pid = extractProcessPid(process)

      val stdoutBuf = ByteArrayOutputStream()
      val stderrBuf = ByteArrayOutputStream()
      val outThread =
        thread(start = true, isDaemon = true, name = "lxr_rt_out_$runId") {
          drainStream(process.inputStream, stdoutBuf, MAX_OUTPUT_BYTES, false, onOutputLine)
        }
      val errThread =
        thread(start = true, isDaemon = true, name = "lxr_rt_err_$runId") {
          drainStream(process.errorStream, stderrBuf, MAX_OUTPUT_BYTES, true, onOutputLine)
        }

      val finished = process.waitFor(timeoutMs.coerceIn(500L, 60_000L), TimeUnit.MILLISECONDS)
      if (!finished) {
        process.destroyForcibly()
        outThread.join(300L)
        errThread.join(300L)
        val dur = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        return InternalRuntimeExecResult(
          backendName = backendLabel,
          backendMode = mode,
          runId = runId,
          executablePath = exePath,
          processId = pid,
          workingDir = cwd.absolutePath,
          command = LxrSecretRedactor.redactSecrets(cmd),
          exitCode = 124,
          stdout = LxrSecretRedactor.redactSecrets(stdoutBuf.toString(Charsets.UTF_8.name()).trimEnd()),
          stderr = "Command timed out after ${timeoutMs}ms and was terminated.",
          durationMs = dur,
          timedOut = true,
        )
      }

      outThread.join(500L)
      errThread.join(500L)
      val code = process.exitValue()
      val dur = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
      InternalRuntimeExecResult(
        backendName = backendLabel,
        backendMode = mode,
        runId = runId,
        executablePath = exePath,
        processId = pid,
        workingDir = cwd.absolutePath,
        command = LxrSecretRedactor.redactSecrets(cmd),
        exitCode = code,
        stdout = LxrSecretRedactor.redactSecrets(stdoutBuf.toString(Charsets.UTF_8.name()).trimEnd()),
        stderr = LxrSecretRedactor.redactSecrets(stderrBuf.toString(Charsets.UTF_8.name()).trimEnd()),
        durationMs = dur,
      )
    } catch (e: Exception) {
      val dur = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
      InternalRuntimeExecResult(
        backendName = backendLabel,
        backendMode = mode,
        runId = runId,
        executablePath = exePath,
        processId = -1L,
        workingDir = cwd.absolutePath,
        command = LxrSecretRedactor.redactSecrets(cmd),
        exitCode = -1,
        stdout = "",
        stderr = LxrSecretRedactor.redactSecrets("Runtime execution error: ${e.javaClass.simpleName}: ${e.message}"),
        durationMs = dur,
      )
    } finally {
      activeProcesses.remove(runId)
      runCatching { process?.inputStream?.close() }
      runCatching { process?.errorStream?.close() }
      runCatching { process?.outputStream?.close() }
    }
  }

  /**
   * Executes the 9-command self-test inside whichever runtime mode is genuinely active
   * (PROOT_LINUX_USERSPACE when provisioned, otherwise explicitly ANDROID_SH_FALLBACK).
   */
  fun runInternalRuntimeSelfTest(context: Context): InternalRuntimeSelfTestReport {
    val envInfo = inspectEnvironment(context)
    val results = SPEC_SELF_TEST_COMMANDS.map { cmd -> execute(context, cmd) }
    val passedCount = results.count { it.succeeded }
    val allPassed =
      passedCount == results.size &&
        results.any { it.stdout.contains("LXR_INTERNAL_TERMINAL_TEST") } &&
        results.any { it.stdout.contains("INTERNAL_RUNTIME_OK") }
    val summary =
      buildString {
        appendLine("L.X.R Runtime Self-Test: $passedCount/${results.size} passed (allPassed=$allPassed)")
        appendLine("Mode: ${envInfo.activeMode.label} | FullLinuxUserspace: ${envInfo.fullLinuxUserspaceAvailable} | Distro: ${envInfo.distroIdentity}")
        appendLine("Executable: ${envInfo.executablePath} | ABIs: ${envInfo.supportedAbis.joinToString()} | FreeStorage: ${envInfo.availableStorageMb}MB")
        appendLine("Gap Note: ${envInfo.architecturalGapNote}")
        appendLine("Tool Availability: ${envInfo.toolAvailability.joinToString(", ") { "${it.tool}=${if (it.available) "YES" else "NO"}" }}")
        results.forEachIndexed { idx, r ->
          val pidLabel = if (r.processId > 0L) r.processId.toString() else "n/a"
          val preview = r.stdout.replace("\n", " | ").take(90).ifBlank { r.stderr.take(90) }
          appendLine("${idx + 1}. [${if (r.succeeded) "OK" else "FAIL"}] `${r.command}` (exit=${r.exitCode}, pid=$pidLabel, ${r.durationMs}ms) -> $preview")
        }
      }.trim()
    return InternalRuntimeSelfTestReport(
      envInfo = envInfo,
      results = results,
      allPassed = allPassed,
      summaryText = summary,
    )
  }

  private fun drainStream(
    stream: InputStream,
    target: ByteArrayOutputStream,
    maxBytes: Int,
    isError: Boolean,
    onOutputLine: ((Boolean, String) -> Unit)?,
  ) {
    try {
      if (onOutputLine == null) {
        val buf = ByteArray(2048)
        var total = 0
        while (true) {
          val read = stream.read(buf)
          if (read <= 0) break
          val remaining = maxBytes - total
          if (remaining > 0) {
            val toWrite = minOf(read, remaining)
            target.write(buf, 0, toWrite)
            total += toWrite
          }
        }
      } else {
        val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
        var total = 0
        while (true) {
          val line = reader.readLine() ?: break
          val redacted = LxrSecretRedactor.redactSecrets(line)
          onOutputLine(isError, redacted)
          val bytes = (redacted + "\n").toByteArray(Charsets.UTF_8)
          val remaining = maxBytes - total
          if (remaining > 0) {
            target.write(bytes, 0, minOf(bytes.size, remaining))
            total += minOf(bytes.size, remaining)
          }
        }
      }
    } catch (_: Exception) {
      // Stream closed cleanly when process exits or is terminated
    }
  }

  private fun extractProcessPid(process: Process): Long {
    runCatching {
      val method = process.javaClass.getMethod("pid")
      val value = method.invoke(process)
      if (value is Long && value > 0L) return value
      if (value is Int && value > 0) return value.toLong()
    }
    return runCatching {
      val field = process.javaClass.getDeclaredField("pid")
      field.isAccessible = true
      val value = field.get(process)
      when (value) {
        is Int -> value.toLong()
        is Long -> value
        else -> -1L
      }
    }.getOrDefault(-1L).let { pid ->
      if (pid <= 0L && Build.VERSION.SDK_INT >= 33) -1L else pid
    }
  }
}
