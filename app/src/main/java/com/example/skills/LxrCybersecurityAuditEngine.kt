package com.example.skills

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/**
 * Defensive Security & Audit Engine inspired by mukul975/Anthropic-Cybersecurity-Skills (Apache-2.0).
 *
 * Strictly defensive & read-only:
 * - Zero untrusted code execution.
 * - Requires explicit user authorization (LEVEL_3_SENSITIVE).
 * - Inspects REAL Android PackageManager permissions, application flags, backend HTTPS configs,
 *   and optional caller-supplied text snippets for secret leakage.
 * - Never exposes raw secret values in reports.
 */
object LxrCybersecurityAuditEngine {

  enum class Severity { INFO, LOW, MEDIUM, HIGH, CRITICAL }

  data class AuditFinding(
    val id: String,
    val severity: Severity,
    val area: String,
    val evidence: String,
    val recommendation: String,
  )

  data class SecurityAuditReport(
    val authorized: Boolean,
    val packageName: String,
    val findings: List<AuditFinding>,
    val scannedPermissionsCount: Int,
    val highOrCriticalCount: Int,
    val summaryText: String,
    val timestampMs: Long,
  )

  private val HIGH_RISK_PERMISSIONS =
    setOf(
      "android.permission.SYSTEM_ALERT_WINDOW",
      "android.permission.BIND_ACCESSIBILITY_SERVICE",
      "android.permission.READ_SMS",
      "android.permission.SEND_SMS",
      "android.permission.READ_CALL_LOG",
      "android.permission.READ_CONTACTS",
      "android.permission.CAMERA",
      "android.permission.RECORD_AUDIO",
      "android.permission.ACCESS_FINE_LOCATION",
      "android.permission.QUERY_ALL_PACKAGES",
    )

  fun runDefensiveAudit(
    ctx: Context,
    backendConfig: BackendConnectorConfig,
    explicitUserApproved: Boolean,
    extraConfigSnippet: String = "",
    nowMs: Long = System.currentTimeMillis(),
  ): SecurityAuditReport {
    val authCheck = LxrSecurityApprovalGuard.checkApproval("security_audit_defensive", explicitUserApproved)
    if (!authCheck.allowed) {
      return SecurityAuditReport(
        authorized = false,
        packageName = ctx.packageName,
        findings =
          listOf(
            AuditFinding(
              id = "AUTH-001",
              severity = Severity.INFO,
              area = "Authorization Gate",
              evidence = authCheck.reason,
              recommendation = "Confirm explicit user authorization to run defensive security audit.",
            ),
          ),
        scannedPermissionsCount = 0,
        highOrCriticalCount = 0,
        summaryText = "BLOCKED: Explicit user authorization required before running defensive security audit.",
        timestampMs = nowMs,
      )
    }

    val findings = mutableListOf<AuditFinding>()
    var scannedPerms = 0

    try {
      val pm = ctx.packageManager
      val pkgInfo =
        @Suppress("DEPRECATION")
        pm.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
      val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
      scannedPerms = requested.size
      val sensitiveHits = requested.filter { it in HIGH_RISK_PERMISSIONS }
      if (sensitiveHits.isNotEmpty()) {
        findings.add(
          AuditFinding(
            id = "PERM-001",
            severity = Severity.MEDIUM,
            area = "Sensitive Android Permissions",
            evidence = "App declares ${sensitiveHits.size} sensitive permission(s): ${sensitiveHits.joinToString { it.substringAfterLast('.') }}",
            recommendation = "Keep runtime consent flows active and avoid using sensitive permissions outside explicit user commands.",
          ),
        )
      } else {
        findings.add(
          AuditFinding(
            id = "PERM-OK",
            severity = Severity.INFO,
            area = "Permissions",
            evidence = "Scanned $scannedPerms requested permissions; no high-risk permissions declared.",
            recommendation = "Maintain least-privilege permissions.",
          ),
        )
      }

      val appFlags = pkgInfo.applicationInfo?.flags ?: 0
      if ((appFlags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0) {
        findings.add(
          AuditFinding(
            id = "CFG-BACKUP",
            severity = Severity.LOW,
            area = "Backup Configuration",
            evidence = "FLAG_ALLOW_BACKUP is enabled on this build.",
            recommendation = "Ensure backup extraction rules exclude credentials, tokens, and private logs.",
          ),
        )
      }
      if ((appFlags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
        findings.add(
          AuditFinding(
            id = "CFG-DEBUG",
            severity = Severity.INFO,
            area = "Build Mode",
            evidence = "Debug build detected (FLAG_DEBUGGABLE=true).",
            recommendation = "Use release signing without FLAG_DEBUGGABLE for public distribution.",
          ),
        )
      }
    } catch (e: Exception) {
      findings.add(
        AuditFinding(
          id = "PM-ERR",
          severity = Severity.LOW,
          area = "PackageManager Inspection",
          evidence = "Could not complete package inspection: ${e.javaClass.simpleName}",
          recommendation = "Re-run on device context with standard package visibility.",
        ),
      )
    }

    // Backend HTTPS audit
    listOf(
      "Browser Use" to backendConfig.browserUseUrl,
      "AgentMemory" to backendConfig.agentMemoryUrl,
      "OpenViking" to backendConfig.openVikingUrl,
    ).forEach { (name, url) ->
      if (url.isNotBlank() && !LxrSecurityApprovalGuard.isValidBackendUrl(url)) {
        findings.add(
          AuditFinding(
            id = "NET-${name.replace(" ", "").uppercase()}",
            severity = Severity.HIGH,
            area = "Transport Security ($name)",
            evidence = "Non-HTTPS or invalid backend URL configured.",
            recommendation = "Switch $name backend URL strictly to HTTPS with bearer authentication.",
          ),
        )
      }
    }

    // Optional snippet secret leak check (never echoes raw secret!)
    if (extraConfigSnippet.isNotBlank() && LxrSecurityApprovalGuard.containsSecret(extraConfigSnippet)) {
      findings.add(
        AuditFinding(
          id = "SEC-LEAK-001",
          severity = Severity.CRITICAL,
          area = "Secret Exposure Scan",
          evidence = "Detected credential/API-key/token pattern in inspected configuration text (value redacted).",
          recommendation = "Remove hardcoded credentials immediately and rotate the exposed token.",
        ),
      )
    }

    val highCrit = findings.count { it.severity == Severity.HIGH || it.severity == Severity.CRITICAL }
    val summary =
      buildString {
        appendLine("Defensive Security Audit • Package: ${ctx.packageName}")
        appendLine("Permissions Scanned: $scannedPerms • Findings: ${findings.size} (High/Critical: $highCrit)")
        findings.forEach { f ->
          appendLine("- [${f.severity}] ${f.id} (${f.area}): ${f.evidence}")
        }
      }.trim()

    return SecurityAuditReport(
      authorized = true,
      packageName = ctx.packageName,
      findings = findings,
      scannedPermissionsCount = scannedPerms,
      highOrCriticalCount = highCrit,
      summaryText = summary,
      timestampMs = nowMs,
    )
  }
}
