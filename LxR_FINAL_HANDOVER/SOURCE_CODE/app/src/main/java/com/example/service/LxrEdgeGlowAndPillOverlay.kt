package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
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

object LxrEdgeGlowAndPillOverlay {
  data class FullScreenBoundsPx(val widthPx: Int, val heightPx: Int)
  val EDGE_GLOW_PALETTE: List<Pair<String, Long>> =
    listOf(
      "Cyan" to 0xFF00E5FFL,
      "Electric Blue" to 0xFF2979FFL,
      "Purple" to 0xFFAA00FFL,
      "Pink" to 0xFFFF4081L,
      "Crimson" to 0xFFFF1744L,
      "Amber" to 0xFFFF9100L,
      "Emerald" to 0xFF00E676L,
      "White" to 0xFFFFFFFFL,
    )

  private val RAINBOW_COLORS =
    intArrayOf(
      Color.CYAN,
      Color.BLUE,
      Color.MAGENTA,
      0xFFFF4081.toInt(),
      0xFFFF9100.toInt(),
      Color.GREEN,
      Color.CYAN,
    )

  private const val PILL_BG_COLOR = 0xE6061326.toInt()
  private const val PILL_BORDER_COLOR = 0xFF6AD7FF.toInt()
  private const val PILL_BAR_COLOR = 0xFF38BDF8.toInt()
  private const val PILL_PUPIL_COLOR = 0xFF0B162C.toInt()
  private const val PILL_BLUSH_ACTIVE = 0xAAFF6B9D.toInt()
  private const val PILL_BLUSH_IDLE = 0x55FF6B9D.toInt()

  private val mainHandler = Handler(Looper.getMainLooper())
  private var glowView: EdgeGlowOverlayView? = null
  private var pillView: CameraPillOverlayView? = null
  @Volatile private var currentlySpeaking = false
  @Volatile private var testGlowUntilMs = 0L
  @Volatile private var testPillUntilMs = 0L

  private val clearTestRunnable = Runnable { refreshOverlaysIfReady() }
  @Volatile private var appCtx: Context? = null

  fun canDrawOverlay(c: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
      runCatching { Settings.canDrawOverlays(c) }.getOrDefault(false)

  fun isTestGlowActive(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < testGlowUntilMs

  fun isTestPillActive(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < testPillUntilMs

  fun notifySpeakingStateChanged(c: Context, speaking: Boolean) {
    appCtx = c.applicationContext
    currentlySpeaking = speaking
    mainHandler.post { refreshOverlaysIfReady() }
  }

  fun updateLiveOverlays(c: Context) {
    appCtx = c.applicationContext
    mainHandler.post { refreshOverlaysIfReady() }
  }

  fun testEdgeGlowForSeconds(c: Context, seconds: Int = 5) {
    appCtx = c.applicationContext
    testGlowUntilMs = System.currentTimeMillis() + (seconds.coerceIn(1, 20) * 1000L)
    mainHandler.post {
      refreshOverlaysIfReady()
      mainHandler.removeCallbacks(clearTestRunnable)
      mainHandler.postDelayed(clearTestRunnable, seconds.coerceIn(1, 20) * 1000L + 80L)
    }
  }

  fun testPillForSeconds(c: Context, seconds: Int = 6) {
    appCtx = c.applicationContext
    testPillUntilMs = System.currentTimeMillis() + (seconds.coerceIn(1, 20) * 1000L)
    mainHandler.post {
      refreshOverlaysIfReady()
      mainHandler.removeCallbacks(clearTestRunnable)
      mainHandler.postDelayed(clearTestRunnable, seconds.coerceIn(1, 20) * 1000L + 80L)
    }
  }

  fun hideAll(c: Context? = null) {
    if (c != null) appCtx = c.applicationContext
    testGlowUntilMs = 0L
    testPillUntilMs = 0L
    currentlySpeaking = false
    mainHandler.post {
      val wm = appCtx?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
      glowView?.let { v -> runCatching { wm?.removeViewImmediate(v) } }
      pillView?.let { v -> runCatching { wm?.removeViewImmediate(v) } }
      glowView = null
      pillView = null
    }
  }

  private fun refreshOverlaysIfReady() {
    val c = appCtx ?: return
    if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
    if (!canDrawOverlay(c)) return
    val wm = c.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return

    val now = System.currentTimeMillis()
    val glowCfg = Store.edgeGlowConfig(c)
    val shouldShowGlow =
      (now < testGlowUntilMs) ||
        (glowCfg.enabled &&
          (glowCfg.displayMode == OverlayDisplayMode.ALWAYS_ON || currentlySpeaking))

    if (shouldShowGlow) {
      showOrUpdateGlow(wm, c, glowCfg)
    } else {
      glowView?.let { v -> runCatching { wm.removeViewImmediate(v) } }
      glowView = null
    }

    val pillCfg = Store.cameraPillConfig(c)
    val shouldShowPill = (now < testPillUntilMs) || pillCfg.enabled
    if (shouldShowPill) {
      showOrUpdatePill(wm, c, pillCfg, animatingSpeech = currentlySpeaking || (now < testPillUntilMs))
    } else {
      pillView?.let { v -> runCatching { wm.removeViewImmediate(v) } }
      pillView = null
    }
  }

  private fun applyDisplayCutoutMode(lp: WindowManager.LayoutParams) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
  }

  fun computeFullScreenOverlayBoundsPx(wm: WindowManager?, c: Context): FullScreenBoundsPx {
    if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val maxBounds = runCatching { wm.maximumWindowMetrics.bounds }.getOrNull()
      if (maxBounds != null && maxBounds.width() > 0 && maxBounds.height() > 0) {
        return FullScreenBoundsPx(maxBounds.width(), maxBounds.height())
      }
    }
    if (wm != null) {
      @Suppress("DEPRECATION")
      val disp = runCatching { wm.defaultDisplay }.getOrNull()
      if (disp != null) {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        runCatching { disp.getRealMetrics(dm) }
        if (dm.widthPixels > 0 && dm.heightPixels > 0) {
          return FullScreenBoundsPx(dm.widthPixels, dm.heightPixels)
        }
      }
    }
    val resDm = c.resources.displayMetrics
    return FullScreenBoundsPx(
      widthPx = resDm.widthPixels.coerceAtLeast(1),
      heightPx = resDm.heightPixels.coerceAtLeast(1),
    )
  }

  private fun showOrUpdateGlow(wm: WindowManager, c: Context, cfg: EdgeGlowConfig) {
    val overlayType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
      }
    val bounds = computeFullScreenOverlayBoundsPx(wm, c)
    val lp =
      WindowManager.LayoutParams(
        bounds.widthPx,
        bounds.heightPx,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
      ).also {
        it.gravity = Gravity.TOP or Gravity.START
        it.x = 0
        it.y = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          it.fitInsetsTypes = 0
        }
        applyDisplayCutoutMode(it)
      }

    val existing = glowView
    if (existing == null || !existing.isAttachedToWindow) {
      if (existing != null) runCatching { wm.removeViewImmediate(existing) }
      val v = EdgeGlowOverlayView(c).apply { updateConfig(cfg) }
      glowView = v
      runCatching { wm.addView(v, lp) }
    } else {
      existing.updateConfig(cfg)
      runCatching { wm.updateViewLayout(existing, lp) }
    }
  }

  private fun resolveCutoutYOffsetPx(
    wm: WindowManager,
    density: Float,
    cfg: CameraPillConfig,
    pillHeightPx: Int,
  ): Int {
    val cutout =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { wm.currentWindowMetrics.windowInsets.displayCutout }.getOrNull()
      } else {
        null
      }
    val cutoutRect = cutout?.boundingRects?.firstOrNull()
    val safeTop = cutout?.safeInsetTop ?: 0
    return if (cfg.position == CameraPillPosition.OVER_CAMERA) {
      if (cutoutRect != null && cutoutRect.height() > 0) {
        val centeredY = cutoutRect.centerY() - (pillHeightPx / 2)
        (centeredY + (cfg.topMarginDp * density).toInt()).coerceAtLeast(0)
      } else {
        ((6f + cfg.topMarginDp) * density).toInt().coerceAtLeast(0)
      }
    } else {
      val baseBelow =
        when {
          cutoutRect != null && cutoutRect.bottom > 0 -> cutoutRect.bottom + (4f * density).toInt()
          safeTop > 0 -> safeTop + (4f * density).toInt()
          else -> (32f * density).toInt()
        }
      (baseBelow + (cfg.topMarginDp * density).toInt()).coerceAtLeast(0)
    }
  }

  private fun showOrUpdatePill(
    wm: WindowManager,
    c: Context,
    cfg: CameraPillConfig,
    animatingSpeech: Boolean,
  ) {
    val density = c.resources.displayMetrics.density
    val scale = cfg.sizePercent / 100f
    val pillWidthPx = (184 * density * scale).toInt().coerceAtLeast(120)
    val pillHeightPx = (40 * density * scale).toInt().coerceAtLeast(30)
    val topMarginPx = resolveCutoutYOffsetPx(wm, density, cfg, pillHeightPx)
    val overlayType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
      }

    val lp =
      WindowManager.LayoutParams(
        pillWidthPx,
        pillHeightPx,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = topMarginPx
        applyDisplayCutoutMode(this)
      }
    val existing = pillView
    if (existing == null || !existing.isAttachedToWindow) {
      if (existing != null) runCatching { wm.removeViewImmediate(existing) }
      val v = CameraPillOverlayView(c).apply { updateState(animatingSpeech) }
      pillView = v
      runCatching { wm.addView(v, lp) }
    } else {
      existing.updateState(animatingSpeech)
      runCatching { wm.updateViewLayout(existing, lp) }
    }
  }

  /**
   * Hardware-accelerated 60fps Edge Glow renderer:
   * - Uses LAYER_TYPE_HARDWARE (never CPU software blur on 2.5MP full-screen layer)
   * - Caches SweepGradient shader in onSizeChanged() and transforms via Matrix only
   * - Draws 3 layered translucent glow strokes (outer aura, mid bloom, crisp core)
   */
  private class EdgeGlowOverlayView(context: Context) : View(context) {
    private var cfg = EdgeGlowConfig()
    private var rotationDeg = 0f
    private val shaderMatrix = Matrix()
    private val rect = RectF()
    private var cachedSweep: SweepGradient? = null
    private val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
      }

    private val animator =
      ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
          rotationDeg = it.animatedValue as Float
          invalidate()
        }
      }

    init {
      setLayerType(LAYER_TYPE_HARDWARE, null)
      @Suppress("DEPRECATION")
      systemUiVisibility =
        SYSTEM_UI_FLAG_LAYOUT_STABLE or
          SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
          SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      if (w > 0 && h > 0) {
        cachedSweep = SweepGradient(w * 0.5f, h * 0.5f, RAINBOW_COLORS, null)
      }
    }

    fun updateConfig(newCfg: EdgeGlowConfig) {
      cfg = newCfg
      val speedRatio = (newCfg.rainbowSpeedPercent / 100f).coerceIn(0.15f, 1.5f)
      animator.duration = (4200f / speedRatio).toLong().coerceIn(900L, 8000L)
      if (!animator.isStarted && newCfg.isRainbow) animator.start()
      else if (animator.isStarted && !newCfg.isRainbow) animator.cancel()
      invalidate()
    }

    override fun onDetachedFromWindow() {
      super.onDetachedFromWindow()
      animator.cancel()
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val w = width.toFloat()
      val h = height.toFloat()
      if (w <= 0f || h <= 0f) return
      val density = resources.displayMetrics.density
      val coreStrokePx = cfg.thicknessDp * density
      val masterAlpha = ((cfg.brightnessPercent / 100f) * 240f).toInt().coerceIn(35, 255)

      val cx = w * 0.5f
      val cy = h * 0.5f
      if (cfg.isRainbow) {
        val sweep = cachedSweep ?: SweepGradient(cx, cy, RAINBOW_COLORS, null).also { cachedSweep = it }
        shaderMatrix.setRotate(rotationDeg, cx, cy)
        sweep.setLocalMatrix(shaderMatrix)
        paint.shader = sweep
      } else {
        paint.shader = null
        paint.color = cfg.colorArgb.toInt()
      }

      val corner = 26f * density
      // Outer soft glow ring
      paint.strokeWidth = coreStrokePx * 2.2f
      paint.alpha = (masterAlpha * 0.24f).toInt().coerceIn(12, 120)
      val outerInset = paint.strokeWidth * 0.5f
      rect.set(outerInset, outerInset, w - outerInset, h - outerInset)
      canvas.drawRoundRect(rect, corner, corner, paint)

      // Mid bloom ring
      paint.strokeWidth = coreStrokePx * 1.45f
      paint.alpha = (masterAlpha * 0.50f).toInt().coerceIn(20, 180)
      val midInset = paint.strokeWidth * 0.5f
      rect.set(midInset, midInset, w - midInset, h - midInset)
      canvas.drawRoundRect(rect, corner, corner, paint)

      // Crisp inner core neon border
      paint.strokeWidth = coreStrokePx
      paint.alpha = masterAlpha
      val coreInset = coreStrokePx * 0.5f
      rect.set(coreInset, coreInset, w - coreInset, h - coreInset)
      canvas.drawRoundRect(rect, corner, corner, paint)
    }
  }

  private class CameraPillOverlayView(context: Context) : View(context) {
    private var phase = 0f
    private var speaking = true
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PILL_BG_COLOR }
    private val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = PILL_BORDER_COLOR
      }
    private val barPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        color = PILL_BAR_COLOR
      }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private val animator =
      ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
        duration = 1400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
          phase = it.animatedValue as Float
          invalidate()
        }
      }

    init {
      setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun updateState(isSpeaking: Boolean) {
      speaking = isSpeaking
      if (!animator.isStarted) animator.start()
      invalidate()
    }

    override fun onDetachedFromWindow() {
      super.onDetachedFromWindow()
      animator.cancel()
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val w = width.toFloat()
      val h = height.toFloat()
      if (w <= 0f || h <= 0f) return
      val r = h / 2f
      rect.set(2f, 2f, w - 2f, h - 2f)

      canvas.drawRoundRect(rect, r, r, bgPaint)

      borderPaint.strokeWidth = h * 0.06f
      canvas.drawRoundRect(rect, r, r, borderPaint)

      // Left speech equalizer bars
      barPaint.strokeWidth = (w * 0.022f).coerceAtLeast(3f)
      val barCount = 5
      val startX = w * 0.12f
      val gap = w * 0.045f
      for (i in 0 until barCount) {
        val x = startX + i * gap
        val amp =
          if (speaking) {
            0.22f + 0.34f * ((sin((phase * 2f + i * 0.85f).toDouble()).toFloat() + 1f) / 2f)
          } else {
            0.16f + 0.06f * ((sin((phase + i * 0.7f).toDouble()).toFloat() + 1f) / 2f)
          }
        val halfH = h * amp
        canvas.drawLine(x, h / 2f - halfH, x, h / 2f + halfH, barPaint)
      }

      // Cute blinking pill eyes on the right side
      val eyeRadius = h * 0.16f
      val leftEyeX = w * 0.56f
      val rightEyeX = w * 0.78f
      val cy = h * 0.50f
      val blinkGate = sin(phase.toDouble()).toFloat()
      val isBlinking = blinkGate > 0.94f

      if (isBlinking) {
        eyePaint.color = Color.WHITE
        eyePaint.strokeWidth = (h * 0.06f).coerceAtLeast(2f)
        canvas.drawLine(leftEyeX - eyeRadius, cy, leftEyeX + eyeRadius, cy, eyePaint)
        canvas.drawLine(rightEyeX - eyeRadius, cy, rightEyeX + eyeRadius, cy, eyePaint)
      } else {
        eyePaint.color = Color.WHITE
        canvas.drawCircle(leftEyeX, cy, eyeRadius, eyePaint)
        canvas.drawCircle(rightEyeX, cy, eyeRadius, eyePaint)

        eyePaint.color = PILL_PUPIL_COLOR
        canvas.drawCircle(leftEyeX + 1.5f, cy, eyeRadius * 0.55f, eyePaint)
        canvas.drawCircle(rightEyeX + 1.5f, cy, eyeRadius * 0.55f, eyePaint)

        eyePaint.color = Color.WHITE
        canvas.drawCircle(leftEyeX - eyeRadius * 0.25f, cy - eyeRadius * 0.25f, eyeRadius * 0.22f, eyePaint)
        canvas.drawCircle(rightEyeX - eyeRadius * 0.25f, cy - eyeRadius * 0.25f, eyeRadius * 0.22f, eyePaint)
      }

      blushPaint.color = if (speaking) PILL_BLUSH_ACTIVE else PILL_BLUSH_IDLE
      canvas.drawCircle(w * 0.67f, h * 0.68f, eyeRadius * 0.45f, blushPaint)
    }
  }
}
