package com.example.skills

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * Self-contained HTML + SVG Visual Architecture & Diagram Engine
 * inspired by cathrynlavery/diagram-design (MIT).
 *
 * Design discipline:
 * - 4px grid alignment
 * - 1px hairline strokes
 * - Single accent color (#0284C7)
 * - Capped border-radius (8px)
 * - Strict XML/HTML escaping (XSS-safe)
 * - Reflects ONLY real L.X.R Pro v2.70.5 components (never invents fake services).
 */
object LxrDiagramDesignEngine {

  enum class DiagramType(val label: String) {
    ARCHITECTURE("System Architecture"),
    AGENT_WORKFLOW("Agent Orchestrator Workflow"),
    FLOWCHART("Decision & Safety Flowchart"),
    SEQUENCE("Voice & Screen-First Sequence"),
    DATA_FLOW("Unified Memory Data-Flow"),
  }

  data class DiagramNode(val id: String, val title: String, val subtitle: String, val x: Int, val y: Int, val w: Int = 220, val h: Int = 64)
  data class DiagramEdge(val fromId: String, val toId: String, val label: String = "")

  data class DiagramResult(
    val type: DiagramType,
    val title: String,
    val htmlDocument: String,
    val svgContent: String,
    val nodeCount: Int,
    val edgeCount: Int,
    val exportedPath: String? = null,
    val exportVerified: Boolean = false,
  )

  fun escapeXml(raw: String): String =
    raw
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&#39;")

  fun generateLxrDiagram(type: DiagramType, customTitle: String = ""): DiagramResult {
    val (title, nodes, edges) =
      when (type) {
        DiagramType.ARCHITECTURE ->
          Triple(
            customTitle.ifBlank { "L.X.R Pro v2.70.5 — Actual System Architecture" },
            listOf(
              DiagramNode("ui", "Existing LxR Compose UI", "17 Glass Icons • Dark/System • ExtraLogic", 24, 24, 252, 64),
              DiagramNode("voice", "Voice & Timing Layer", "11 bn-BD TTS • Maya 5.2.71 • 700ms VAD", 300, 24, 252, 64),
              DiagramNode("brain", "Master Brain & 13 Modes", "Jarvis + 5 Wife Sub-Modes • ScreenGuard", 576, 24, 252, 64),
              DiagramNode("harness", "Harness & Security Guard", "L1-L4 Approval • Dedup • Retry • Verify", 24, 128, 252, 64),
              DiagramNode("agents", "Existing Agent Pools", "15 General + 16 YouTube Specialists", 300, 128, 252, 64),
              DiagramNode("termux", "LxR- Termux Terminal", "11-Step Root-Cause Repair • File Ops", 576, 128, 252, 64),
              DiagramNode("ov", "OpenViking (Local viking://)", "L0 Abstract • L1 Overview • L2 Detail", 24, 232, 252, 64),
              DiagramNode("am", "AgentMemory (Local A-F)", "Dedup • Secret Refusal • Provenance", 300, 232, 252, 64),
              DiagramNode("skills", "On-Device Skills + Remote", "Diagram • Audit • Scientific • Browser*", 576, 232, 252, 64),
            ),
            listOf(
              DiagramEdge("ui", "harness", "controls"),
              DiagramEdge("voice", "brain", "stream"),
              DiagramEdge("brain", "agents", "route"),
              DiagramEdge("harness", "agents", "guard"),
              DiagramEdge("agents", "termux", "build"),
              DiagramEdge("harness", "ov", "L0/L1/L2"),
              DiagramEdge("harness", "am", "A-F sync"),
              DiagramEdge("agents", "skills", "lazy load"),
            ),
          )
        DiagramType.AGENT_WORKFLOW ->
          Triple(
            customTitle.ifBlank { "Master Agent Orchestrator Workflow" },
            listOf(
              DiagramNode("p1", "1. THINK", "Parse Boss intent", 24, 32, 180, 60),
              DiagramNode("p2", "2. UNDERSTAND", "Domain & constraints", 232, 32, 180, 60),
              DiagramNode("p3", "3. ANALYZE", "Risk L1-L4 & context", 440, 32, 180, 60),
              DiagramNode("p4", "4. SELECT SKILL", "Lazy load minimum", 648, 32, 180, 60),
              DiagramNode("p5", "5. DECIDE", "Approval gate check", 648, 136, 180, 60),
              DiagramNode("p6", "6. EXECUTE", "Bounded retry loop", 440, 136, 180, 60),
              DiagramNode("p7", "7. VERIFY", "Independent check", 232, 136, 180, 60),
              DiagramNode("p8", "8. RESPOND", "Honest final report", 24, 136, 180, 60),
            ),
            listOf(
              DiagramEdge("p1", "p2"),
              DiagramEdge("p2", "p3"),
              DiagramEdge("p3", "p4"),
              DiagramEdge("p4", "p5"),
              DiagramEdge("p5", "p6", "allowed"),
              DiagramEdge("p6", "p7"),
              DiagramEdge("p7", "p8", "verified"),
            ),
          )
        DiagramType.FLOWCHART ->
          Triple(
            customTitle.ifBlank { "Security & Permission Approval Flowchart" },
            listOf(
              DiagramNode("in", "Incoming Action", "User or Agent Request", 300, 24, 240, 60),
              DiagramNode("cls", "Classify Level 1-4", "Read / Reversible / Sensitive / Destr.", 300, 116, 240, 60),
              DiagramNode("ok", "L1-L2 Proceed", "Execute with Harness verify", 60, 212, 240, 60),
              DiagramNode("gate", "L3-L4 Approval Gate", "Require explicit user consent", 540, 212, 240, 60),
              DiagramNode("out", "Harness Record", "Task ID • Result • Error", 300, 304, 240, 60),
            ),
            listOf(
              DiagramEdge("in", "cls"),
              DiagramEdge("cls", "ok", "L1 / L2"),
              DiagramEdge("cls", "gate", "L3 / L4"),
              DiagramEdge("ok", "out"),
              DiagramEdge("gate", "out", "approved/blocked"),
            ),
          )
        DiagramType.SEQUENCE ->
          Triple(
            customTitle.ifBlank { "Screen-First & Voice Timing Sequence" },
            listOf(
              DiagramNode("u", "User Voice", "bt / mic input", 24, 32, 184, 60),
              DiagramNode("vad", "LiveVadConfig", "700ms silence gate", 232, 32, 184, 60),
              DiagramNode("scr", "LxrScreenReadGuard", "Mandatory pre-read", 440, 32, 184, 60),
              DiagramNode("tts", "Gemini 3.1 TTS", "bn-BD • tags stripped", 648, 32, 184, 60),
              DiagramNode("post", "Post-Action Verify", "Confirm real UI change", 440, 140, 184, 60),
            ),
            listOf(
              DiagramEdge("u", "vad", "audio"),
              DiagramEdge("vad", "scr", "read first"),
              DiagramEdge("scr", "post", "act"),
              DiagramEdge("post", "tts", "report"),
            ),
          )
        DiagramType.DATA_FLOW ->
          Triple(
            customTitle.ifBlank { "Unified Memory Single-Ownership Data-Flow" },
            listOf(
              DiagramNode("req", "Memory Write Request", "Secret check first", 24, 88, 220, 64),
              DiagramNode("guard", "LxrSecurityApprovalGuard", "Block keys/tokens/passwords", 276, 88, 220, 64),
              DiagramNode("ovm", "OpenViking Canonical", "Cat A (Prefs), B (Arch), D (Sol.)", 548, 24, 264, 64),
              DiagramNode("amm", "AgentMemory Canonical", "Cat C (Tasks), E (Lessons), F (Temp)", 548, 148, 264, 64),
              DiagramNode("lxr", "Existing LxR Store", "180-day 64MB untouched", 276, 228, 220, 60),
            ),
            listOf(
              DiagramEdge("req", "guard", "validate"),
              DiagramEdge("guard", "ovm", "A, B, D"),
              DiagramEdge("guard", "amm", "C, E, F"),
              DiagramEdge("ovm", "amm", "L0 pointer"),
            ),
          )
      }

    val width = 856
    val height = (nodes.maxOf { it.y + it.h } + 40).coerceAtLeast(240)
    val svg = buildSvg(width, height, title, nodes, edges)
    val html = buildSelfContainedHtml(title, type.label, svg)
    return DiagramResult(
      type = type,
      title = title,
      htmlDocument = html,
      svgContent = svg,
      nodeCount = nodes.size,
      edgeCount = edges.size,
    )
  }

  private fun buildSvg(
    width: Int,
    height: Int,
    title: String,
    nodes: List<DiagramNode>,
    edges: List<DiagramEdge>,
  ): String {
    val byId = nodes.associateBy { it.id }
    val sb = StringBuilder()
    sb.appendLine("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $width $height" width="100%" height="$height" role="img" aria-label="${escapeXml(title)}">""")
    sb.appendLine("""  <defs>""")
    sb.appendLine("""    <pattern id="grid4" width="16" height="16" patternUnits="userSpaceOnUse"><path d="M 16 0 L 0 0 0 16" fill="none" stroke="#E2E8F0" stroke-width="0.5"/></pattern>""")
    sb.appendLine("""    <marker id="arrow" markerWidth="8" markerHeight="8" refX="7" refY="4" orient="auto"><path d="M0,0 L8,4 L0,8 z" fill="#0284C7"/></marker>""")
    sb.appendLine("""  </defs>""")
    sb.appendLine("""  <rect x="0" y="0" width="$width" height="$height" fill="#F8FAFC"/>""")
    sb.appendLine("""  <rect x="0" y="0" width="$width" height="$height" fill="url(#grid4)"/>""")

    edges.forEach { e ->
      val from = byId[e.fromId] ?: return@forEach
      val to = byId[e.toId] ?: return@forEach
      val x1 = from.x + from.w / 2
      val y1 = from.y + from.h / 2
      val x2 = to.x + to.w / 2
      val y2 = to.y + to.h / 2
      val midX = (x1 + x2) / 2
      val midY = (y1 + y2) / 2
      sb.appendLine("""  <line x1="$x1" y1="$y1" x2="$x2" y2="$y2" stroke="#0284C7" stroke-width="1" marker-end="url(#arrow)"/>""")
      if (e.label.isNotBlank()) {
        sb.appendLine("""  <rect x="${midX - 36}" y="${midY - 9}" width="72" height="18" rx="4" fill="#FFFFFF" stroke="#CBD5E1" stroke-width="1"/>""")
        sb.appendLine("""  <text x="$midX" y="${midY + 4}" text-anchor="middle" font-family="system-ui, sans-serif" font-size="10" fill="#0F172A">${escapeXml(e.label)}</text>""")
      }
    }

    nodes.forEach { n ->
      sb.appendLine("""  <rect x="${n.x}" y="${n.y}" width="${n.w}" height="${n.h}" rx="8" ry="8" fill="#FFFFFF" stroke="#0284C7" stroke-width="1"/>""")
      sb.appendLine("""  <rect x="${n.x}" y="${n.y}" width="4" height="${n.h}" rx="2" fill="#0284C7"/>""")
      sb.appendLine("""  <text x="${n.x + 16}" y="${n.y + 26}" font-family="system-ui, sans-serif" font-size="13" font-weight="700" fill="#0F172A">${escapeXml(n.title)}</text>""")
      sb.appendLine("""  <text x="${n.x + 16}" y="${n.y + 46}" font-family="system-ui, sans-serif" font-size="11" fill="#475569">${escapeXml(n.subtitle)}</text>""")
    }
    sb.appendLine("""</svg>""")
    return sb.toString()
  }

  private fun buildSelfContainedHtml(title: String, typeLabel: String, svg: String): String {
    val safeTitle = escapeXml(title)
    val safeType = escapeXml(typeLabel)
    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>$safeTitle</title>
<style>
  body{margin:0;padding:24px;background:#F1F5F9;color:#0F172A;font-family:system-ui,-apple-system,sans-serif}
  .sheet{max-width:920px;margin:0 auto;background:#FFFFFF;border:1px solid #CBD5E1;border-radius:8px;padding:20px}
  h1{margin:0 0 4px;font-size:18px;font-weight:700}
  .meta{font-size:12px;color:#475569;margin-bottom:16px}
  .note{margin-top:12px;font-size:11px;color:#64748B}
</style>
</head>
<body>
<div class="sheet">
  <h1>$safeTitle</h1>
  <div class="meta">L.X.R Pro v2.70.5 • Diagram Type: $safeType • 4px grid • 1px hairlines • Single accent #0284C7</div>
  $svg
  <div class="note">* Remote Browser Use executes externally via authenticated HTTPS backend only. Generated by LxR Diagram Design Engine.</div>
</div>
</body>
</html>"""
  }

  /**
   * Exports HTML diagram to Download/LxR/Diagrams/ when writable, otherwise app-private filesDir/diagrams/.
   * Verifies that the written file actually exists and is non-empty before returning exportVerified = true.
   */
  fun exportDiagram(ctx: Context, diagram: DiagramResult): DiagramResult {
    val safeName = "lxr_${diagram.type.name.lowercase()}_${System.currentTimeMillis()}.html"
    val targets =
      buildList {
        try {
          val dl = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "LxR/Diagrams")
          add(dl)
        } catch (_: Exception) {
          // Scoped storage fallback below
        }
        add(File(ctx.filesDir, "diagrams"))
      }
    for (dir in targets) {
      try {
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, safeName)
        file.writeText(diagram.htmlDocument, Charsets.UTF_8)
        if (file.exists() && file.length() > 200L) {
          return diagram.copy(exportedPath = file.absolutePath, exportVerified = true)
        }
      } catch (_: Exception) {
        // Try next writable directory
      }
    }
    return diagram.copy(exportedPath = null, exportVerified = false)
  }
}
