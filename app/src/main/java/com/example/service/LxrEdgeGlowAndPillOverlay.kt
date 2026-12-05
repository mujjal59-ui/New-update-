package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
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

  private fun showOrUpdateGlow(wm: WindowManager, c: Context, cfg: EdgeGlowConfig) {
    val lp =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
      )
    val existing = glowView
    if (existing == null) {
      val v = EdgeGlowOverlayView(c).apply { updateConfig(cfg) }
      glowView = v
      runCatching { wm.addView(v, lp) }
    } else {
      existing.updateConfig(cfg)
      runCatching { wm.updateViewLayout(existing, lp) }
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
    val extraTopOffset =
      if (cfg.position == CameraPillPosition.BELOW_CAMERA) 28 else 0
    val topMarginPx = ((cfg.topMarginDp + extraTopOffset) * density).toInt()

    val lp =
      WindowManager.LayoutParams(
        pillWidthPx,
        pillHeightPx,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = topMarginPx
      }
    val existing = pillView
    if (existing == null) {
      val v = CameraPillOverlayView(c).apply { updateState(animatingSpeech) }
      pillView = v
      runCatching { wm.addView(v, lp) }
    } else {
      existing.updateState(animatingSpeech)
      runCatching { wm.updateViewLayout(existing, lp) }
    }
  }

  private class EdgeGlowOverlayView(context: Context) : View(context) {
    private var cfg = EdgeGlowConfig()
    private var rotationDeg = 0f
    private val shaderMatrix = Matrix()
    private val rect = RectF()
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
      setLayerType(LAYER_TYPE_SOFTWARE, null)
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
      val density = resources.displayMetrics.density
      val strokePx = cfg.thicknessDp * density
      paint.strokeWidth = strokePx
      paint.alpha = ((cfg.brightnessPercent / 100f) * 235f).toInt().coerceIn(35, 255)
      paint.maskFilter = BlurMaskFilter(strokePx * 0.75f, BlurMaskFilter.Blur.NORMAL)

      val cx = width / 2f
      val cy = height / 2f
      if (cfg.isRainbow) {
        val colors =
          intArrayOf(
            Color.CYAN,
            Color.BLUE,
            Color.MAGENTA,
            Color.parseColor("#FF4081"),
            Color.parseColor("#FF9100"),
            Color.GREEN,
            Color.CYAN,
          )
        val sweep = SweepGradient(cx, cy, colors, null)
        shaderMatrix.setRotate(rotationDeg, cx, cy)
        sweep.setLocalMatrix(shaderMatrix)
        paint.shader = sweep
      } else {
        paint.shader = null
        paint.color = cfg.colorArgb.toInt()
      }
      val inset = strokePx / 2f
      val corner = 26f * density
      rect.set(inset, inset, width - inset, height - inset)
      canvas.drawRoundRect(rect, corner, corner, paint)
    }
  }

  private class CameraPillOverlayView(context: Context) : View(context) {
    private var phase = 0f
    private var speaking = true
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private val animator =
      ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
        duration = 1100L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
          phase = it.animatedValue as Float
          invalidate()
        }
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
      val r = h / 2f
      rect.set(2f, 2f, w - 2f, h - 2f)

      bgPaint.color = Color.parseColor("#E6061326")
      canvas.drawRoundRect(rect, r, r, bgPaint)

      borderPaint.strokeWidth = h * 0.06f
      borderPaint.color = Color.parseColor("#FF6AD7FF")
      canvas.drawRoundRect(rect, r, r, borderPaint)

      // Left speech equalizer bars
      barPaint.strokeWidth = (w * 0.022f).coerceAtLeast(3f)
      barPaint.color = Color.parseColor("#FF38BDF8")
      val barCount = 5
      val startX = w * 0.12f
      val gap = w * 0.045f
      for (i in 0 until barCount) {
        val x = startX + i * gap
        val amp =
          if (speaking) {
            0.22f + 0.34f * ((sin((phase * 2f + i * 0.85f).toDouble()).toFloat() + 1f) / 2f)
          } else {
            0.16f
          }
        val halfH = h * amp
        canvas.drawLine(x, h / 2f - halfH, x, h / 2f + halfH, barPaint)
      }

      // Cute blinking pill eyes on the right side
      val eyeRadius = h * 0.16f
      val leftEyeX = w * 0.56f
      val rightEyeX = w * 0.78f
      val cy = h * 0.50f

      eyePaint.color = Color.WHITE
      canvas.drawCircle(leftEyeX, cy, eyeRadius, eyePaint)
      canvas.drawCircle(rightEyeX, cy, eyeRadius, eyePaint)

      eyePaint.color = Color.parseColor("#0B162C")
      canvas.drawCircle(leftEyeX + 1.5f, cy, eyeRadius * 0.55f, eyePaint)
      canvas.drawCircle(rightEyeX + 1.5f, cy, eyeRadius * 0.55f, eyePaint)

      eyePaint.color = Color.WHITE
      canvas.drawCircle(leftEyeX - eyeRadius * 0.25f, cy - eyeRadius * 0.25f, eyeRadius * 0.22f, eyePaint)
      canvas.drawCircle(rightEyeX - eyeRadius * 0.25f, cy - eyeRadius * 0.25f, eyeRadius * 0.22f, eyePaint)

      blushPaint.color = Color.parseColor(if (speaking) "#AAFF6B9D" else "#55FF6B9D")
      canvas.drawCircle(w * 0.67f, h * 0.68f, eyeRadius * 0.45f, blushPaint)
    }
  }
}
