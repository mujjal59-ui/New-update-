package com.example.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs

/**
 * Universal Send / Submit / Up-Arrow (↑) button detector across all Android apps:
 * - Supports classic inline-right messaging composers (WhatsApp, Messenger, SMS, Telegram, imo)
 * - Supports modern full-width multiline Compose / Material 3 AI & chat composers where `+`, `Mic`,
 *   and `↑ Send` sit in a toolbar row directly BELOW the EditText (Gemini, ChatGPT, Claude, etc.)
 * - Strictly excludes emoji, reaction, sticker, mic/voice, attachment, and keyboard-window nodes.
 */
object UniversalSendButtonFinder {
  private val BLOCKED_SUBSTRINGS =
    listOf(
      "emoji",
      "smiley",
      "emoticon",
      "sticker",
      "gif",
      "reaction",
      "heart",
      "kiss",
      "rose",
      "laugh",
      "thumb",
      "attach",
      "attachment",
      "camera",
      "gallery",
      "photo",
      "image",
      "microphone",
      "voice mode",
      "voice_mode",
      "voice note",
      "voice message",
      "use microphone",
      "start voice",
      "dictate",
      "gemini live",
      "live mode",
      "record audio",
      "plus",
      "more options",
      "keyboard",
      "dismiss",
      "cancel",
      "clear text",
      "stop generating",
      "stop streaming",
      "ইমোজি",
      "স্টিকার",
      "ভয়েস",
      "মাইক",
      "ক্যামেরা",
      "ছবি",
      "সংযুক্ত",
      "ফাইল",
      "কিবোর্ড",
    )

  private val BLOCKED_TOKEN_REGEX =
    Regex("""\b(mic|voice|audio|record|add|more|menu|like|love|file|back|close|copy|paste|stop|pause|live)\b""", RegexOption.IGNORE_CASE)

  private val EXPLICIT_SEND_SUBSTRINGS =
    listOf(
      "send prompt",
      "send message",
      "btn_send",
      "send_btn",
      "send_button",
      "chat_send",
      "composer_send",
      "im_send",
      "iv_send",
      "tv_send",
      "send_msg",
      "arrow_up",
      "arrow up",
      "up_arrow",
      "upward",
      "paper_plane",
      "paperplane",
      "পাঠান",
      "সেন্ড",
    )

  private val EXPLICIT_SEND_WORD_REGEX =
    Regex("""\b(send|submit|uparrow)\b""", RegexOption.IGNORE_CASE)

  private val SEND_OR_ARROW_INTENT_KEYWORDS =
    listOf(
      "send",
      "send button",
      "send prompt",
      "send message",
      "submit",
      "arrow",
      "up arrow",
      "arrow button",
      "arrow up",
      "↑",
      "সেন্ড",
      "সেন্ড বাটন",
      "পাঠান",
      "সাবমিট",
      "অ্যারো",
      "তীর",
      "উপরের তীর",
    )

  fun isSendOrArrowIntent(query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return false
    return SEND_OR_ARROW_INTENT_KEYWORDS.any { k -> q == k || (k.length >= 3 && q.contains(k)) }
  }

  fun isBlockedMediaOrReactionLabel(label: String): Boolean {
    val low = label.trim().lowercase()
    if (low.isEmpty()) return false
    if (BLOCKED_SUBSTRINGS.any { low.contains(it) }) return true
    return BLOCKED_TOKEN_REGEX.containsMatchIn(low)
  }

  fun isExplicitSendLabel(label: String): Boolean {
    val low = label.trim().lowercase()
    if (low.isEmpty()) return false
    if (isBlockedMediaOrReactionLabel(low)) return false
    if (EXPLICIT_SEND_SUBSTRINGS.any { low.contains(it) }) return true
    return EXPLICIT_SEND_WORD_REGEX.containsMatchIn(low)
  }

  fun collectSubtreeLabel(node: AccessibilityNodeInfo?, maxDepth: Int = 3): String {
    if (node == null) return ""
    val sb = StringBuilder()
    fun walk(n: AccessibilityNodeInfo?, depth: Int) {
      if (n == null || depth > maxDepth) return
      n.text?.toString()?.takeIf { it.isNotBlank() }?.let { sb.append(it).append(' ') }
      n.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { sb.append(it).append(' ') }
      n.viewIdResourceName?.takeIf { it.isNotBlank() }?.let { sb.append(it).append(' ') }
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        n.stateDescription?.toString()?.takeIf { it.isNotBlank() }?.let { sb.append(it).append(' ') }
      }
      for (i in 0 until n.childCount) {
        walk(n.getChild(i), depth + 1)
      }
    }
    walk(node, 0)
    return sb.toString().trim()
  }

  fun findBestSendAccessibilityNode(
    root: AccessibilityNodeInfo?,
    inputBox: AccessibilityNodeInfo,
    screenHeight: Int = 2400,
    imeTop: Int? = null,
  ): AccessibilityNodeInfo? {
    if (root == null) return null
    val rawNodes = mutableListOf<AccessibilityNodeInfo>()
    val labeledNodes = mutableListOf<Pair<ScreenNodeInfo, String>>()
    val inputRect = Rect().also { inputBox.getBoundsInScreen(it) }
    val inputInfo = nodeToScreenInfo(inputBox, inputRect)

    fun walk(n: AccessibilityNodeInfo?, depth: Int) {
      if (n == null || depth > 45 || rawNodes.size > 600) return
      if (n.isClickable && n != inputBox) {
        val r = Rect()
        n.getBoundsInScreen(r)
        if (r.width() > 0 && r.height() > 0 && !r.contains(inputRect)) {
          val info = nodeToScreenInfo(n, r)
          val aggLabel = collectSubtreeLabel(n)
          rawNodes.add(n)
          labeledNodes.add(info to aggLabel)
        }
      }
      for (i in 0 until n.childCount) {
        walk(n.getChild(i), depth + 1)
      }
    }
    walk(root, 0)

    val (pickedInfo, _) = findBestSendCandidate(labeledNodes, inputInfo, screenHeight, imeTop)
    if (pickedInfo == null) return null
    val idx = labeledNodes.indexOfFirst { it.first === pickedInfo }
    return rawNodes.getOrNull(idx)
  }

  private fun nodeToScreenInfo(n: AccessibilityNodeInfo, r: Rect): ScreenNodeInfo =
    ScreenNodeInfo(
      text = n.text?.toString().orEmpty(),
      contentDescription = n.contentDescription?.toString().orEmpty(),
      viewId = n.viewIdResourceName.orEmpty(),
      className = n.className?.toString().orEmpty(),
      isClickable = n.isClickable,
      isEditable = n.isEditable,
      isScrollable = n.isScrollable,
      bounds = Rect(r),
      isSelected = n.isSelected,
    )

  fun findBestSendNode(
    nodes: List<ScreenNodeInfo>,
    inputBox: ScreenNodeInfo,
    screenHeight: Int = 2400,
    imeTop: Int? = null,
  ): ScreenNodeInfo? {
    val candidates =
      nodes
        .filter { it.isClickable && it !== inputBox && it.bounds.width() > 0 && it.bounds.height() > 0 && !it.bounds.contains(inputBox.bounds) }
        .map { it to "${it.contentDescription} ${it.text} ${it.viewId}".trim() }
    return findBestSendCandidate(candidates, inputBox, screenHeight, imeTop).first
  }

  fun findBestSendCandidate(
    clickableCandidates: List<Pair<ScreenNodeInfo, String>>,
    inputBox: ScreenNodeInfo,
    screenHeight: Int = 2400,
    imeTop: Int? = null,
  ): Pair<ScreenNodeInfo?, String> {
    val bb = inputBox.bounds
    if (bb.width() <= 0 || bb.height() <= 0) return null to "invalid_input_bounds"

    val minAllowedTop = bb.top - 24 // Strictly below floating emoji reaction bars above EditText
    val inlineVerticalTol = (bb.height().coerceAtLeast(60) * 0.85f).toInt()
    val rawSubBottom = bb.bottom + maxOf(340, (bb.height() * 2.2f).toInt(), (screenHeight * 0.16f).toInt())
    val maxComposerBottom =
      if (imeTop != null && imeTop > bb.bottom) minOf(rawSubBottom, imeTop + 12)
      else rawSubBottom
    val maxButtonWidth = maxOf(320, (bb.width() * 0.35f).toInt())

    val cleanCandidates =
      clickableCandidates.filter { (node, aggLabel) ->
        val r = node.bounds
        val effectiveLabel =
          aggLabel.ifBlank { "${node.contentDescription} ${node.text} ${node.viewId}" }
        val inImeWindow = imeTop != null && imeTop > bb.bottom && r.centerY() >= imeTop
        r.width() in 20..maxButtonWidth &&
          r.height() in 20..260 &&
          r.top >= minAllowedTop &&
          r.bottom <= maxComposerBottom + 60 &&
          !inImeWindow &&
          !isBlockedMediaOrReactionLabel(effectiveLabel)
      }

    fun inInlineRightZone(r: Rect): Boolean =
      r.top >= minAllowedTop &&
        r.left >= bb.right - 20 &&
        abs(r.centerY() - bb.centerY()) <= inlineVerticalTol

    fun inBottomRightToolbarZone(r: Rect): Boolean =
      r.top >= bb.bottom - 28 &&
        r.bottom <= maxComposerBottom &&
        r.centerX() >= bb.centerX()

    // Priority 1: Explicit Send / Submit / Up-Arrow label inside composer zones (Inline Right or Bottom Toolbar)
    val explicitInComposer =
      cleanCandidates
        .filter { (node, aggLabel) ->
          val r = node.bounds
          val effectiveLabel =
            aggLabel.ifBlank { "${node.contentDescription} ${node.text} ${node.viewId}" }
          isExplicitSendLabel(effectiveLabel) &&
            (inInlineRightZone(r) || inBottomRightToolbarZone(r) || r.top >= minAllowedTop)
        }
        .sortedWith(
          compareByDescending<Pair<ScreenNodeInfo, String>> { (node, _) ->
            inInlineRightZone(node.bounds) || inBottomRightToolbarZone(node.bounds)
          }.thenByDescending { it.first.bounds.right }
        )
    explicitInComposer.firstOrNull()?.let {
      return it.first to "explicit_composer_send_or_arrow"
    }

    // Priority 2: Inline right unlabeled circular/arrow button (classic WhatsApp / imo / Messenger / Telegram)
    val inlineRightSpatial =
      cleanCandidates
        .filter { (node, _) -> inInlineRightZone(node.bounds) }
        .maxByOrNull { it.first.bounds.right }
    if (inlineRightSpatial != null) {
      return inlineRightSpatial.first to "spatial_inline_right_send"
    }

    // Priority 3: Bottom-right composer toolbar action button (Gemini / ChatGPT full-width multiline cards
    // where `+` sits on left, `Mic/Voice` is filtered out, and `↑` Send sits on far bottom-right)
    val micRightBound =
      clickableCandidates
        .filter { (node, aggLabel) ->
          val r = node.bounds
          val effectiveLabel =
            aggLabel.ifBlank { "${node.contentDescription} ${node.text} ${node.viewId}" }.lowercase()
          r.top >= bb.bottom - 28 &&
            r.bottom <= maxComposerBottom &&
            (effectiveLabel.contains("mic") || effectiveLabel.contains("voice") || effectiveLabel.contains("মাইক") || effectiveLabel.contains("ভয়েস"))
        }
        .maxOfOrNull { it.first.bounds.right }

    val bottomRightCandidates =
      cleanCandidates
        .filter { (node, _) ->
          val r = node.bounds
          inBottomRightToolbarZone(r) &&
            (micRightBound == null || r.centerX() >= micRightBound - 10)
        }
        .sortedByDescending { it.first.bounds.right }

    val pickedBottomRight =
      bottomRightCandidates.firstOrNull()
        ?: cleanCandidates
          .filter { (node, _) -> inBottomRightToolbarZone(node.bounds) }
          .maxByOrNull { it.first.bounds.right }

    if (pickedBottomRight != null) {
      return pickedBottomRight.first to "spatial_bottom_right_composer_arrow"
    }

    return null to "none_found"
  }
}
