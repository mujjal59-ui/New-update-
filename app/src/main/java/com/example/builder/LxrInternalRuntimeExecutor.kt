package com.example.builder

import android.content.Context
import android.os.Build
import com.example.service.LxrSecretRedactor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

data class InternalRuntimeExecResult(
  val backendName: String = "LXR_INTERNAL_RUNTIME",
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
  val usedExternalTermux: Boolean = false,
) {
  val succeeded: Boolean
    get() = !blockedBySafety && !timedOut && exitCode == 0

  fun toTelemetryHeader(): String {
    val pidText = if (processId > 0L) processId.toString() else "n/a"
    return "[Backend: $backendName | Bin: $executablePath | PID: $pidText | CWD: $workingDir | Exit: $exitCode | ${durationMs}ms | ExternalTermux: $usedExternalTermux]"
  }
}

data class InternalRuntimeSelfTestReport(
  val results: List<InternalRuntimeExecResult>,
  val allPassed: Boolean,
  val summaryText: String,
  val checkedAtMs: Long = System.currentTimeMillis(),
)

/**
 * L.X.R PRO v2.70.6 — Real Sandboxed Internal Shell Runtime Executor.
 *
 * Runs general shell commands directly inside LxR's own Android app sandbox
 * via /system/bin/sh (NO external com.termux app required).
 * - External Termux stays strictly optional (explicit "termux: <cmd>" or Termux Gradle APK builds).
 * - Captures real PID, executable path, working directory, exitCode, stdout, stderr, and durationMs.
 * - Redacts secrets before returning or logging output.
 * - Enforces bounded timeout, bounded output size (64 KB), and destructive command blocking.
 */
object LxrInternalRuntimeExecutor {

  const val BACKEND_NAME = "LXR_INTERNAL_RUNTIME"
  private const val MAX_OUTPUT_BYTES = 64 * 1024
  private const val DEFAULT_TIMEOUT_MS = 15_000L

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

  fun runtimeRootDir(context: Context): File =
    File(context.filesDir, "lxr_internal_runtime").apply { mkdirs() }

  fun homeDir(context: Context): File =
    File(runtimeRootDir(context), "home").apply { mkdirs() }

  fun tmpDir(context: Context): File =
    File(runtimeRootDir(context), "tmp").apply { mkdirs() }

  fun resolveShellExecutable(): String {
    val candidates = listOf("/system/bin/sh", "/bin/sh", "/usr/bin/sh")
    candidates.forEach { path ->
      val f = File(path)
      if (f.exists() && f.canExecute()) return f.absolutePath
    }
    return "sh"
  }

  fun isBlockedDestructiveCommand(command: String): String? {
    val hit = DESTRUCTIVE_COMMAND_PATTERNS.firstOrNull { it.containsMatchIn(command) }
    return if (hit != null) {
      "Safety Guard blocked potentially destructive system command inside internal runtime."
    } else {
      null
    }
  }

  /**
   * Executes a shell command inside LxR's internal runtime sandbox.
   */
  fun execute(
    context: Context,
    rawCommand: String,
    workingDirOverride: File? = null,
    timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    allowSensitiveApprovalBypass: Boolean = false,
  ): InternalRuntimeExecResult {
    val cmd = rawCommand.trim()
    val exePath = resolveShellExecutable()
    val home = homeDir(context)
    val tmp = tmpDir(context)
    val cwd =
      (workingDirOverride?.takeIf { it.exists() && it.isDirectory } ?: home).apply {
        if (!exists()) mkdirs()
      }

    if (cmd.isBlank()) {
      return InternalRuntimeExecResult(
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

    if (!allowSensitiveApprovalBypass) {
      val blockReason = isBlockedDestructiveCommand(cmd)
      if (blockReason != null) {
        return InternalRuntimeExecResult(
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
      val pb = ProcessBuilder(exePath, "-c", cmd)
      pb.directory(cwd)
      val env = pb.environment()
      env["HOME"] = home.absolutePath
      env["TMPDIR"] = tmp.absolutePath
      env["LXR_RUNTIME_BACKEND"] = BACKEND_NAME
      env["LXR_INTERNAL_SANDBOX"] = runtimeRootDir(context).absolutePath
      env["TERM"] = "xterm-256color"

      process = pb.start()
      val pid = extractProcessPid(process)

      val stdoutBuf = ByteArrayOutputStream()
      val stderrBuf = ByteArrayOutputStream()
      val outThread =
        thread(start = true, isDaemon = true, name = "lxr_rt_out") {
          drainBounded(process.inputStream, stdoutBuf, MAX_OUTPUT_BYTES)
        }
      val errThread =
        thread(start = true, isDaemon = true, name = "lxr_rt_err") {
          drainBounded(process.errorStream, stderrBuf, MAX_OUTPUT_BYTES)
        }

      val finished = process.waitFor(timeoutMs.coerceIn(500L, 60_000L), TimeUnit.MILLISECONDS)
      if (!finished) {
        process.destroyForcibly()
        outThread.join(300L)
        errThread.join(300L)
        val dur = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        return InternalRuntimeExecResult(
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
        executablePath = exePath,
        processId = -1L,
        workingDir = cwd.absolutePath,
        command = LxrSecretRedactor.redactSecrets(cmd),
        exitCode = -1,
        stdout = "",
        stderr = LxrSecretRedactor.redactSecrets("Internal runtime execution error: ${e.javaClass.simpleName}: ${e.message}"),
        durationMs = dur,
      )
    } finally {
      runCatching { process?.inputStream?.close() }
      runCatching { process?.errorStream?.close() }
      runCatching { process?.outputStream?.close() }
    }
  }

  /**
   * Executes the full 9-command mandatory verification suite strictly inside LxR's internal runtime.
   */
  fun runInternalRuntimeSelfTest(context: Context): InternalRuntimeSelfTestReport {
    val results = SPEC_SELF_TEST_COMMANDS.map { cmd -> execute(context, cmd) }
    val passedCount = results.count { it.succeeded }
    val allPassed =
      passedCount == results.size &&
        results.any { it.stdout.contains("LXR_INTERNAL_TERMINAL_TEST") } &&
        results.any { it.stdout.contains("INTERNAL_RUNTIME_OK") }
    val summary =
      buildString {
        appendLine("L.X.R Internal Runtime Self-Test: $passedCount/${results.size} passed (allPassed=$allPassed)")
        appendLine("Backend: $BACKEND_NAME | ExternalTermuxUsed: false | Executable: ${resolveShellExecutable()}")
        results.forEachIndexed { idx, r ->
          val pidLabel = if (r.processId > 0L) r.processId.toString() else "n/a"
          val preview = r.stdout.replace("\n", " | ").take(90).ifBlank { r.stderr.take(90) }
          appendLine("${idx + 1}. [${if (r.succeeded) "OK" else "FAIL"}] `${r.command}` (exit=${r.exitCode}, pid=$pidLabel, ${r.durationMs}ms) -> $preview")
        }
      }.trim()
    return InternalRuntimeSelfTestReport(
      results = results,
      allPassed = allPassed,
      summaryText = summary,
    )
  }

  private fun drainBounded(stream: InputStream, target: ByteArrayOutputStream, maxBytes: Int) {
    try {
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
    } catch (_: Exception) {
      // Stream closed when process exits
    }
  }

  private fun extractProcessPid(process: Process): Long {
    // JDK 9+ / modern JVM (including Robolectric & newer ART)
    runCatching {
      val method = process.javaClass.getMethod("pid")
      val value = method.invoke(process)
      if (value is Long && value > 0L) return value
      if (value is Int && value > 0) return value.toLong()
    }
    // Android UNIXProcess legacy reflection fallback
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
