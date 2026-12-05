package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import com.example.data.CameraPillConfig
import com.example.data.CameraPillPosition
import com.example.data.EdgeGlowConfig
import com.example.data.OverlayDisplayMode
import com.example.data.Store
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VisualOverlayRuntimeState(
  val edgeGlowVisible: Boolean = false,
  val cameraPillVisible: Boolean = false,
  val overlayPermitted: Boolean = false,
)

/**
 * Real Android WindowManager overlays for Screen Edge Glow and Top Camera-Cutout Pill Animation.
 * Strict FLAG_NOT_TOUCHABLE + FLAG_NOT_FOCUSABLE keeps touches flowing transparently to underlying apps.
 */
object LxrEdgeGlowAndPillOverlay {
  private val mainHandler = Handler(Looper.getMainLooper())
  private var wm: WindowManager? = null
  private var edgeView: EdgeGlowOverlayView? = null
  private var pillView: CameraPillOverlayView? = null
  private var testEdgeOffRunnable: Runnable? = null
  private var testPillOffRunnable: Runnable? = null

  @Volatile private var testingEdgeUntilMs: Long = 0L
  @Volatile private var testingPillUntilMs: Long = 0L

  private val _state = MutableStateFlow(VisualOverlayRuntimeState())
  val state: StateFlow<VisualOverlayRuntimeState> = _state.asStateFlow()

  val EDGE_COLORS =
    intArrayOf(
      Color.parseColor("#00E5FF"), // Cyan
      Color.parseColor("#0051FF"), // Electric Blue
      Color.parseColor("#9C27B0"), // Violet
      Color.parseColor("#FF0D55"), // Crimson
      Color.parseColor("#00E676"), // Emerald
      Color.parseColor("#FFB300"), // Amber
      Color.parseColor("#FFFFFF"), // Pure White
    )

  fun canDrawOverlays(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.M || runCatching { Settings.canDrawOverlays(ctx) }.getOrDefault(false)

  fun shouldShowEdgeGlow(cfg: EdgeGlowConfig, isTalking: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (nowMs < testingEdgeUntilMs) return true
    if (!cfg.enabled) return false
    return cfg.mode == OverlayDisplayMode.ALWAYS || isTalking
  }

  fun shouldShowCameraPill(cfg: CameraPillConfig, isTalking: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (nowMs < testingPillUntilMs) return true
    if (!cfg.enabled) return false
    return cfg.mode == OverlayDisplayMode.ALWAYS || isTalking
  }

  fun sync(ctx: Context, isTalkingNow: Boolean = RiyaVoiceManager.isSpeaking.value) {
    val appCtx = ctx.applicationContext
    val egCfg = Store.edgeGlowConfig(appCtx)
    val cpCfg = Store.cameraPillConfig(appCtx)
    val nowMs = System.currentTimeMillis()
    val permitted = canDrawOverlays(appCtx)

    val showEdge = shouldShowEdgeGlow(egCfg, isTalkingNow, nowMs)
    val showPill = shouldShowCameraPill(cpCfg, isTalkingNow, nowMs)
    _state.value = VisualOverlayRuntimeState(showEdge && permitted, showPill && permitted, permitted)

    if (!permitted || Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
      return
    }

    mainHandler.post {
      val manager = wm ?: (appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.also { wm = it } ?: return@post
      if (showEdge) showOrUpdateEdge(manager, appCtx, egCfg) else removeEdge(manager)
      if (showPill) showOrUpdatePill(manager, appCtx, cpCfg, isTalkingNow || nowMs < testingPillUntilMs) else removePill(manager)
    }
  }

  fun testEdgeGlow5s(ctx: Context) {
    testingEdgeUntilMs = System.currentTimeMillis() + 5_000L
    sync(ctx, isTalkingNow = true)
    testEdgeOffRunnable?.let { mainHandler.removeCallbacks(it) }
    val r = Runnable {
      testingEdgeUntilMs = 0L
      sync(ctx, isTalkingNow = RiyaVoiceManager.isSpeaking.value)
    }
    testEdgeOffRunnable = r
    mainHandler.postDelayed(r, 5_000L)
  }

  fun testCameraPill6s(ctx: Context) {
    testingPillUntilMs = System.currentTimeMillis() + 6_000L
    sync(ctx, isTalkingNow = true)
    testPillOffRunnable?.let { mainHandler.removeCallbacks(it) }
    val r = Runnable {
      testingPillUntilMs = 0L
      sync(ctx, isTalkingNow = RiyaVoiceManager.isSpeaking.value)
    }
    testPillOffRunnable = r
    mainHandler.postDelayed(r, 6_000L)
  }

  fun hideAll() {
    testingEdgeUntilMs = 0L
    testingPillUntilMs = 0L
    _state.value = _state.value.copy(edgeGlowVisible = false, cameraPillVisible = false)
    if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
    mainHandler.post {
      wm?.let {
        removeEdge(it)
        removePill(it)
      }
    }
  }

  private fun overlayWindowType(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

  private fun showOrUpdateEdge(manager: WindowManager, ctx: Context, cfg: EdgeGlowConfig) {
    val v = edgeView ?: EdgeGlowOverlayView(ctx).also { edgeView = it }
    v.updateConfig(cfg)
    if (v.parent == null) {
      val lp =
        WindowManager.LayoutParams(
          WindowManager.LayoutParams.MATCH_PARENT,
          WindowManager.LayoutParams.MATCH_PARENT,
          overlayWindowType(),
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
          PixelFormat.TRANSLUCENT,
        )
      runCatching { manager.addView(v, lp) }
    }
  }

  private fun removeEdge(manager: WindowManager) {
    edgeView?.let { v ->
      v.stopAnim()
      if (v.parent != null) runCatching { manager.removeViewImmediate(v) }
    }
    edgeView = null
  }

  private fun showOrUpdatePill(manager: WindowManager, ctx: Context, cfg: CameraPillConfig, activeSpeak: Boolean) {
    val v = pillView ?: CameraPillOverlayView(ctx).also { pillView = it }
    v.updateConfig(cfg, activeSpeak)
    val density = ctx.resources.displayMetrics.density
    val scale = cfg.sizePercent / 100f
    val widthPx = (146f * density * scale).toInt().coerceAtLeast(80)
    val heightPx = (34f * density * scale).toInt().coerceAtLeast(24)
    val yOffsetPx =
      if (cfg.position == CameraPillPosition.OVER_CAMERA) (4f * density).toInt()
      else ((28f + cfg.topMarginDp) * density).toInt()

    val lp =
      WindowManager.LayoutParams(
        widthPx,
        heightPx,
        overlayWindowType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = yOffsetPx
      }
    if (v.parent == null) {
      runCatching { manager.addView(v, lp) }
    } else {
      runCatching { manager.updateViewLayout(v, lp) }
    }
  }

  private fun removePill(manager: WindowManager) {
    pillView?.let { v ->
      v.stopAnim()
      if (v.parent != null) runCatching { manager.removeViewImmediate(v) }
    }
    pillView = null
  }

  private class EdgeGlowOverlayView(ctx: Context) : View(ctx) {
    private var cfg = EdgeGlowConfig()
    private var phase = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val anim =
      ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
          phase = it.animatedValue as Float
          invalidate()
        }
      }

    fun updateConfig(c: EdgeGlowConfig) {
      cfg = c
      anim.duration = (3200L - c.speed * 260L).coerceIn(600L, 3000L)
      if (!anim.isStarted) anim.start()
      invalidate()
    }

    fun stopAnim() {
      anim.cancel()
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val strokePx = cfg.thicknessDp * resources.displayMetrics.density
      val alpha = ((cfg.brightnessPercent / 100f) * 235).toInt().coerceIn(30, 255)
      val baseColor = EDGE_COLORS[cfg.colorIndex.coerceIn(0, EDGE_COLORS.lastIndex)]
      if (cfg.rainbow) {
        val c1 = Color.HSVToColor(alpha, floatArrayOf((phase * 360f) % 360f, 0.95f, 1f))
        val c2 = Color.HSVToColor(alpha, floatArrayOf(((phase * 360f) + 120f) % 360f, 0.95f, 1f))
        val c3 = Color.HSVToColor(alpha, floatArrayOf(((phase * 360f) + 240f) % 360f, 0.95f, 1f))
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), intArrayOf(c1, c2, c3, c1), null, Shader.TileMode.CLAMP)
      } else {
        paint.shader = null
        paint.color = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
      }
      paint.strokeWidth = strokePx
      val half = strokePx / 2f
      val r = 24f * resources.displayMetrics.density
      canvas.drawRoundRect(RectF(half, half, width - half, height - half), r, r, paint)
    }
  }

  private class CameraPillOverlayView(ctx: Context) : View(ctx) {
    private var cfg = CameraPillConfig()
    private var activeSpeak = false
    private var phase = 0f
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6060D1E") }
    private val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#00E5FF")
        strokeWidth = 2.5f
      }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00E5FF") }
    private val anim =
      ValueAnimator.ofFloat(0f, 6.283f).apply {
        duration = 1400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
          phase = it.animatedValue as Float
          invalidate()
        }
      }

    fun updateConfig(c: CameraPillConfig, speaking: Boolean) {
      cfg = c
      activeSpeak = speaking
      if (!anim.isStarted) anim.start()
      invalidate()
    }

    fun stopAnim() {
      anim.cancel()
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val w = width.toFloat()
      val h = height.toFloat()
      val r = h / 2f
      canvas.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, bgPaint)
      canvas.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, borderPaint)

      val blinkScale = if (sin(phase * 0.5f) > 0.94f) 0.25f else 1f
      val eyeR = h * 0.14f
      canvas.drawOval(
        RectF(w * 0.26f - eyeR, h * 0.5f - eyeR * blinkScale, w * 0.26f + eyeR, h * 0.5f + eyeR * blinkScale),
        eyePaint,
      )
      canvas.drawOval(
        RectF(w * 0.74f - eyeR, h * 0.5f - eyeR * blinkScale, w * 0.74f + eyeR, h * 0.5f + eyeR * blinkScale),
        eyePaint,
      )
      for (i in 0 until 4) {
        val amp = if (activeSpeak) (0.25f + 0.55f * ((sin(phase * 2f + i) + 1f) * 0.5f)) else 0.22f
        val barH = h * 0.48f * amp
        val x = w * (0.41f + i * 0.06f)
        canvas.drawRoundRect(RectF(x - 2f, h * 0.5f - barH, x + 2f, h * 0.5f + barH), 2f, 2f, eyePaint)
      }
    }
  }
}
