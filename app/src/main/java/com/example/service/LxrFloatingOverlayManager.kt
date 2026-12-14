package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.Toast
import com.example.MainActivity
import com.example.R
import com.example.data.Store
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

data class OrbTaskBadgeState(
  val visible: Boolean = false,
  val taskLabel: String? = null,
  val isReadingScreen: Boolean = false,
  val isSpeaking: Boolean = false,
  val overlayPermitted: Boolean = false,
) {
  val compactBadgeText: String?
    get() {
      val cleanTask =
        taskLabel
          ?.trim()
          ?.removePrefix("কাজ করছে:")
          ?.trim()
          ?.ifBlank { null }
      return when {
        isReadingScreen && cleanTask != null -> "👁️ স্ক্রিন পড়ছে • $cleanTask"
        isReadingScreen -> "👁️ স্ক্রিন পড়ছে..."
        cleanTask != null -> "⚙️ $cleanTask"
        else -> null
      }
    }
}

/**
 * Floating L.X.R Live Female Avatar Overlay (`R.drawable.lxr_floating_avatar_orb`):
 * - Completely replaces the legacy rotating globe Orb with the transparent-alpha PNG portrait
 *   (`1280x1280`, untouched proportions, colors & 100% transparent background)
 * - Floats smoothly above other apps when L.X.R moves to the background or when summoned by wake/task
 * - Synchronizes lip/jaw/cheek articulation in real time with Gemini Live speech audio (`LxrLipSyncEngine`),
 *   blinks naturally, tracks listening/idle state cleanly, and resets immediately on interruption
 * - Draggable anywhere on screen; tapping opens/returns to L.X.R (`MainActivity`)
 * - Removes itself and cleans up immediately when stopped or terminated
 */
object LxrFloatingOverlayManager {
  private const val TAG = "LxrFloatingOverlay"
  const val OVERLAY_ALPHA = 1.0f
  const val ACTIVE_TASK_ALPHA = 1.0f

  private val mainHandler = Handler(Looper.getMainLooper())
  private var pendingHideRunnable: Runnable? = null
  private var idleFailsafeRunnable: Runnable? = null
  private val attachedContainers = LinkedHashSet<View>()
  @Volatile private var overlayGeneration: Long = 0L

  @Volatile private var windowManager: WindowManager? = null
  @Volatile private var rootContainer: android.widget.LinearLayout? = null
  @Volatile private var overlayView: LxrFloatingAvatarOrbView? = null
  @Volatile private var taskBadgeView: android.widget.TextView? = null
  @Volatile private var layoutParams: WindowManager.LayoutParams? = null
  @Volatile private var workBannerView: android.widget.TextView? = null

  val orbBadgeState = kotlinx.coroutines.flow.MutableStateFlow(OrbTaskBadgeState())

  @Volatile var isShowing: Boolean = false
    private set
  @Volatile var isSpeakingNow: Boolean = false
    private set
  @Volatile var isPinnedForBackground: Boolean = false
    private set
  internal fun activeAttachedViewCount(): Int = attachedContainers.size
  @Volatile var onInterruptSpeakRequest: (() -> Unit)? = null

  @Volatile private var lastWakeGreetAtMs: Long = 0L

  private val wakePatterns =
    listOf(
      Regex("\\bl[\\s.]*x[\\s.]*r(?:\\s*(?:orb|অরব))?\\b", RegexOption.IGNORE_CASE),
      Regex("\\bel[\\s.]*x[\\s.]*r(?:\\s*(?:orb|অরব))?\\b", RegexOption.IGNORE_CASE),
      Regex("\\b(?:alexander|alexar|lexar|elxr|elaxar)(?:\\s*(?:orb|অরব))?\\b", RegexOption.IGNORE_CASE),
      Regex("এল\\s*এক্স\\s*আর(?:\\s*অরব)?"),
      Regex("এলএক্সআর(?:\\s*অরব)?"),
      Regex("অ্যা?লেক্সা(?:র)?(?:\\s*অরব)?"),
      Regex("এলেক্সার(?:\\s*অরব)?"),
      Regex("লক্সার(?:\\s*অরব)?"),
      Regex("(?:অরব\\s*(?:আসো|দেখাও|অন\\s*করো|চালু\\s*করো)|vashoman\\s*orb)", RegexOption.IGNORE_CASE),
    )

  /** Returns true whenever Boss calls "LxR", "L.x.R", or "LxR অরব" in Bengali or English. */
  fun containsWakeWord(transcript: String): Boolean {
    val clean = transcript.trim()
    if (clean.isEmpty()) return false
    return wakePatterns.any { it.containsMatchIn(clean) }
  }

  const val ORB_WAKE_GREETING_BN = "বস কেনোও ডেকেছ বলো কি করতে হবে"

  fun isAiWakeGreeting(reply: String): Boolean {
    val clean = reply.trim()
    if (clean.isEmpty()) return false
    return clean.contains("কেনোও ডেকেছ") ||
      clean.contains("কেন ডেকেছো") ||
      clean.contains("কেন ডেকেছ") ||
      clean.contains("কী করতে হবে") ||
      clean.contains("কেনো ডেকেছেন") ||
      (clean.contains("বস") && clean.contains("কি করতে হবে"))
  }

  fun isPureWakeCall(transcript: String): Boolean {
    val clean = transcript.trim()
    if (!containsWakeWord(clean)) return false
    var stripped = clean
    wakePatterns.forEach { pat -> stripped = stripped.replace(pat, " ") }
    stripped =
      stripped
        .replace(Regex("[.,!?❤️♥।\\s]+"), " ")
        .replace(Regex("\\b(?:hey|hi|hello|boss|ok|okay|orb|come|show)\\b", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("(?:হেই|হ্যালো|ওই|শোন|শোনো|এই|বস|অরব|আসো|দেখাও|বলো)"), " ")
        .trim()
    return stripped.length <= 3
  }

  fun canTriggerWakeGreetingNow(): Boolean {
    val now = System.currentTimeMillis()
    if (now - lastWakeGreetAtMs < 4500L) return false
    lastWakeGreetAtMs = now
    return true
  }

  /** Computes clean centered 1:1 crop bounds without distorting non-transparent pixels. */
  fun computeCenteredSquareCrop(
    imgWidth: Int,
    imgHeight: Int,
    minX: Int,
    minY: Int,
    maxX: Int,
    maxY: Int,
  ): Rect {
    if (imgWidth <= 0 || imgHeight <= 0) return Rect(0, 0, 1, 1)
    if (maxX <= minX || maxY <= minY) {
      val side = minOf(imgWidth, imgHeight)
      val left = (imgWidth - side) / 2
      val top = (imgHeight - side) / 2
      return Rect(left, top, left + side, top + side)
    }
    val opaqueW = maxX - minX + 1
    val opaqueH = maxY - minY + 1
    val side = maxOf(opaqueW, opaqueH).coerceAtMost(minOf(imgWidth, imgHeight))
    val cx = (minX + maxX) / 2
    val cy = (minY + maxY) / 2
    val left = (cx - side / 2).coerceIn(0, (imgWidth - side).coerceAtLeast(0))
    val top = (cy - side / 2).coerceIn(0, (imgHeight - side).coerceAtLeast(0))
    return Rect(left, top, left + side, top + side)
  }

  fun cancelPendingHide() {
    pendingHideRunnable?.let { mainHandler.removeCallbacks(it) }
    pendingHideRunnable = null
    idleFailsafeRunnable?.let { mainHandler.removeCallbacks(it) }
    idleFailsafeRunnable = null
  }

  fun scheduleAutoHide(
    context: Context,
    delayMs: Long = com.example.data.LxrTimingConfig.FLOATING_ORB_HIDE_DELAY_MAX_MS,
  ) {
    if (isPinnedForBackground) return
    val appCtx = context.applicationContext
    cancelPendingHide()
    val r = Runnable {
      pendingHideRunnable = null
      if (!isPinnedForBackground) {
        hide(appCtx)
      }
    }
    pendingHideRunnable = r
    mainHandler.postDelayed(
      r,
      delayMs.coerceAtLeast(com.example.data.LxrTimingConfig.FLOATING_ORB_HIDE_DELAY_MIN_MS),
    )
  }

  fun scheduleIdleFailsafeHide(
    context: Context,
    delayMs: Long = com.example.data.LxrTimingConfig.FLOATING_ORB_IDLE_MAX_MS,
  ) {
    if (isPinnedForBackground) return
    val appCtx = context.applicationContext
    idleFailsafeRunnable?.let { mainHandler.removeCallbacks(it) }
    val r = Runnable {
      idleFailsafeRunnable = null
      if (isPinnedForBackground) return@Runnable
      val cur = orbBadgeState.value
      if (!cur.isReadingScreen && !cur.isSpeaking) {
        completeTaskAndScheduleHide(
          appCtx,
          hideDelayMs = com.example.data.LxrTimingConfig.FLOATING_ORB_HIDE_DELAY_MIN_MS,
          keepShowingForWake = false,
        )
      }
    }
    idleFailsafeRunnable = r
    mainHandler.postDelayed(r, delayMs.coerceAtLeast(1200L))
  }

  /**
   * Displays the transparent floating avatar above other apps when the user leaves L.X.R
   * or moves it into the background while Gemini Live is active.
   */
  fun showForBackground(context: Context): Boolean {
    val appCtx = context.applicationContext
    if (!Store.floatingOrbEnabled(appCtx) || Store.userStoppedService(appCtx) || Store.appClosedByUser(appCtx)) {
      return false
    }
    isPinnedForBackground = true
    cancelPendingHide()
    val cur = orbBadgeState.value
    orbBadgeState.value =
      cur.copy(
        visible = true,
        isSpeaking = isSpeakingNow,
        overlayPermitted = Settings.canDrawOverlays(appCtx),
      )
    val shown = show(appCtx, openPermissionIfMissing = false, forceShow = false)
    if (!shown) {
      isPinnedForBackground = false
      orbBadgeState.value = orbBadgeState.value.copy(visible = false)
    }
    return shown
  }

  /**
   * Hides the background-pinned floating overlay once the user returns inside MainActivity.
   */
  fun onAppReturnedToForeground(context: Context) {
    if (!isPinnedForBackground) return
    isPinnedForBackground = false
    val cur = orbBadgeState.value
    if (cur.taskLabel == null && !cur.isReadingScreen) {
      hide(context.applicationContext)
    }
  }

  fun showForWakeOrMic(context: Context): Boolean {
    cancelPendingHide()
    if (!Store.floatingOrbEnabled(context)) return false
    val cur = orbBadgeState.value
    orbBadgeState.value =
      cur.copy(
        visible = true,
        overlayPermitted = Settings.canDrawOverlays(context.applicationContext),
      )
    val shown = show(context, openPermissionIfMissing = false, forceShow = false)
    if (shown && !isPinnedForBackground && cur.taskLabel == null && !cur.isReadingScreen) {
      scheduleIdleFailsafeHide(context, delayMs = com.example.data.LxrTimingConfig.FLOATING_ORB_IDLE_MAX_MS)
    }
    return shown
  }

  fun showForTask(
    context: Context,
    taskLabel: String?,
    isReadingScreen: Boolean = false,
  ): Boolean {
    val appCtx = context.applicationContext
    cancelPendingHide()
    val cleanTask = taskLabel?.trim()?.ifBlank { null }
    com.example.data.RiyaState.activeWorkLabel.value = cleanTask
    val enabled = Store.floatingOrbEnabled(appCtx)
    val canOverlay = Settings.canDrawOverlays(appCtx)
    orbBadgeState.value =
      orbBadgeState.value.copy(
        visible = enabled,
        taskLabel = cleanTask,
        isReadingScreen = isReadingScreen,
        isSpeaking = isSpeakingNow,
        overlayPermitted = canOverlay,
      )
    if (!enabled) return false
    val shown = show(appCtx, openPermissionIfMissing = false, forceShow = false)
    refreshBadgeUi(appCtx)
    return shown
  }

  fun setScreenReading(
    context: Context,
    reading: Boolean,
    taskLabelOverride: String? = null,
  ) {
    val appCtx = context.applicationContext
    val cur = orbBadgeState.value
    val nextTask = taskLabelOverride?.trim()?.ifBlank { null } ?: cur.taskLabel
    val enabled = Store.floatingOrbEnabled(appCtx)
    val canOverlay = Settings.canDrawOverlays(appCtx)
    orbBadgeState.value =
      cur.copy(
        visible = if (reading && enabled) true else cur.visible,
        taskLabel = nextTask,
        isReadingScreen = reading,
        isSpeaking = isSpeakingNow,
        overlayPermitted = canOverlay,
      )
    if (reading && enabled) {
      cancelPendingHide()
      if (!isShowing) {
        show(appCtx, openPermissionIfMissing = false, forceShow = false)
      }
    }
    refreshBadgeUi(appCtx)
  }

  fun completeTaskAndScheduleHide(
    context: Context,
    hideDelayMs: Long = 1000L,
    keepShowingForWake: Boolean = false,
  ) {
    val appCtx = context.applicationContext
    com.example.data.RiyaState.activeWorkLabel.value = null
    orbBadgeState.value =
      orbBadgeState.value.copy(
        taskLabel = null,
        isReadingScreen = false,
        isSpeaking = isSpeakingNow,
      )
    refreshBadgeUi(appCtx)
    if (isPinnedForBackground) return
    val targetDelay =
      if (keepShowingForWake) maxOf(hideDelayMs, com.example.data.LxrTimingConfig.FLOATING_ORB_IDLE_MAX_MS)
      else hideDelayMs
    scheduleAutoHide(appCtx, targetDelay)
  }

  private fun buildBadgeDrawable(density: Float, isReading: Boolean): android.graphics.drawable.GradientDrawable {
    return android.graphics.drawable.GradientDrawable().apply {
      shape = android.graphics.drawable.GradientDrawable.RECTANGLE
      cornerRadius = 12f * density
      setColor(Color.parseColor("#D908142B"))
      setStroke(
        (1.4f * density).toInt().coerceAtLeast(2),
        if (isReading) Color.parseColor("#00E5FF") else Color.parseColor("#FF4D9D"),
      )
    }
  }

  private fun refreshBadgeUi(appCtx: Context) {
    mainHandler.post {
      val state = orbBadgeState.value
      val badgeText = state.compactBadgeText
      val orb = overlayView
      val badge = taskBadgeView
      val container = rootContainer
      if (orb != null) {
        orb.alpha = if (badgeText != null) ACTIVE_TASK_ALPHA else OVERLAY_ALPHA
        orb.setScreenReadingPulse(state.isReadingScreen)
      }
      if (badge != null) {
        val density = appCtx.resources.displayMetrics.density
        if (badgeText != null) {
          badge.text = badgeText
          badge.setTextColor(
            if (state.isReadingScreen) Color.parseColor("#00E5FF") else Color.WHITE
          )
          badge.background = buildBadgeDrawable(density, state.isReadingScreen)
          badge.visibility = View.VISIBLE
        } else {
          badge.visibility = View.GONE
        }
      }
      val wm = windowManager
      val params = layoutParams
      if (wm != null && container != null && container.isAttachedToWindow && params != null) {
        try {
          wm.updateViewLayout(container, params)
        } catch (_: Throwable) {}
      }
    }
  }

  fun show(
    context: Context,
    openPermissionIfMissing: Boolean = false,
    forceShow: Boolean = false,
  ): Boolean {
    val appCtx = context.applicationContext
    if (!forceShow && !Store.floatingOrbEnabled(appCtx)) {
      return false
    }
    cancelPendingHide()

    if (!Settings.canDrawOverlays(appCtx)) {
      if (openPermissionIfMissing) {
        try {
          appCtx.startActivity(
            Intent(
              Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
              android.net.Uri.parse("package:${appCtx.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          )
        } catch (_: Throwable) {}
      }
      return false
    }

    val reqGen = ++overlayGeneration
    mainHandler.post {
      try {
        if (reqGen != overlayGeneration) return@post
        if (!forceShow && !Store.floatingOrbEnabled(appCtx)) return@post
        val wm = windowManager ?: (appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
        val existingContainer = rootContainer
        val existingOrb = overlayView

        if (attachedContainers.isNotEmpty()) {
          val stale = attachedContainers.filter { it !== existingContainer }
          for (orphan in stale) {
            runCatching { wm.removeViewImmediate(orphan) }
            attachedContainers.remove(orphan)
          }
        }

        if (existingContainer != null && existingOrb != null) {
          existingOrb.alpha = OVERLAY_ALPHA
          existingOrb.pulseWake()
          isShowing = true
          refreshBadgeUi(appCtx)
          return@post
        }

        val dm = appCtx.resources.displayMetrics
        val avatarSizePx = (112f * dm.density).toInt().coerceAtLeast(224)
        val maxPillWidthPx = (186f * dm.density).toInt().coerceAtLeast(320)
        val type =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
          } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
          }

        val initX = (dm.widthPixels - avatarSizePx - (14f * dm.density).toInt()).coerceAtLeast(0)
        val initY = (104f * dm.density).toInt()
        val params =
          WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
              WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
              WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
          ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initX
            y = initY
          }

        val container =
          android.widget.LinearLayout(appCtx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.TRANSPARENT)
          }

        val orb =
          LxrFloatingAvatarOrbView(appCtx).apply {
            alpha = OVERLAY_ALPHA
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams =
              android.widget.LinearLayout.LayoutParams(avatarSizePx, avatarSizePx).apply {
                gravity = Gravity.CENTER_HORIZONTAL
              }
          }

        val padH = (9f * dm.density).toInt()
        val padV = (4f * dm.density).toInt()
        val badgeTopMarginPx = (3f * dm.density).toInt()
        val badge =
          android.widget.TextView(appCtx).apply {
            textSize = 10.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxWidth = maxPillWidthPx
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(padH, padV, padH, padV)
            background = buildBadgeDrawable(dm.density, orbBadgeState.value.isReadingScreen)
            val initText = orbBadgeState.value.compactBadgeText
            if (initText != null) {
              text = initText
              visibility = View.VISIBLE
            } else {
              visibility = View.GONE
            }
            layoutParams =
              android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
              ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = badgeTopMarginPx
              }
          }

        container.addView(orb)
        container.addView(badge)
        orb.attachWindowDragListener(container, wm, params, appCtx)

        wm.addView(container, params)
        attachedContainers.add(container)
        windowManager = wm
        rootContainer = container
        overlayView = orb
        taskBadgeView = badge
        layoutParams = params
        isShowing = true
        refreshBadgeUi(appCtx)
      } catch (t: Throwable) {
        Log.w(TAG, "Unable to attach LxR floating avatar overlay safely", t)
      }
    }
    return true
  }

  fun setSpeakingBoost(speaking: Boolean) {
    isSpeakingNow = speaking
    orbBadgeState.value = orbBadgeState.value.copy(isSpeaking = speaking)
    mainHandler.post {
      overlayView?.setSpeakingBoost(speaking)
    }
  }

  fun updateActiveWorkBanner(context: Context, label: String?) {
    val appCtx = context.applicationContext
    val clean = label?.trim()?.ifBlank { null }
    com.example.data.RiyaState.activeWorkLabel.value = clean
    orbBadgeState.value =
      orbBadgeState.value.copy(
        taskLabel = clean,
        isReadingScreen = if (clean == null) false else orbBadgeState.value.isReadingScreen,
      )
    mainHandler.post {
      try {
        workBannerView?.let { v ->
          val wm =
            windowManager
              ?: (appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
          if (v.isAttachedToWindow) wm?.removeViewImmediate(v)
        }
      } catch (_: Throwable) {
      } finally {
        workBannerView = null
      }
    }
    refreshBadgeUi(appCtx)
  }

  fun hide(context: Context? = null) {
    overlayGeneration++
    isPinnedForBackground = false
    cancelPendingHide()
    isShowing = false
    com.example.data.RiyaState.activeWorkLabel.value = null
    orbBadgeState.value = OrbTaskBadgeState(visible = false)
    mainHandler.post {
      try {
        val container = rootContainer
        val view = overlayView
        val banner = workBannerView
        val wm =
          windowManager
            ?: (context?.applicationContext?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
        view?.stopAnimation()
        val toRemove = LinkedHashSet<View>(attachedContainers)
        if (container != null) toRemove.add(container)
        for (v in toRemove) {
          runCatching { wm?.removeViewImmediate(v) }
        }
        attachedContainers.clear()
        if (container == null && view != null && view.isAttachedToWindow) {
          runCatching { wm?.removeViewImmediate(view) }
        }
        if (banner != null && banner.isAttachedToWindow) {
          runCatching { wm?.removeViewImmediate(banner) }
        }
      } catch (_: Throwable) {
      } finally {
        attachedContainers.clear()
        rootContainer = null
        overlayView = null
        taskBadgeView = null
        layoutParams = null
        workBannerView = null
        isShowing = false
      }
    }
  }

  /**
   * Transparent-background live female avatar floating View driven by `R.drawable.lxr_floating_avatar_orb`
   * with real-time Gemini Live lip-sync mesh articulation, eye blinking, breathing motion, and interruption reset.
   * Preserves exact 1:1 image proportions, alpha channel, and 100% transparent backdrop (never adds box/circle fill).
   */
  private class LxrFloatingAvatarOrbView(context: Context) : View(context) {
    private val avatarBitmap: Bitmap? = loadAvatarBitmap(context)
    private val avatarPaint =
      Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyelidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lashPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FF201014")
      }

    private val meshCols = 14
    private val meshRows = 14
    private val meshVerts = FloatArray((meshCols + 1) * (meshRows + 1) * 2)
    private val drawRect = RectF()
    private val slitPath = Path()
    private val blinkPath = Path()

    private var phaseRad = 0f
    private var speakingBoost = false
    private var screenReadingPulse = false
    private var pulseScale = 1f
    private var smoothJaw = 0f
    private var smoothWidth = 1f
    private var smoothRound = 0f
    private var smoothSmile = 0f
    private var smoothTiltDeg = 0f
    private var blinkProgress = 0f
    private var lastBlinkAtMs = System.currentTimeMillis()
    private var animator: ValueAnimator? = null

    private fun loadAvatarBitmap(ctx: Context): Bitmap? {
      return try {
        val opts =
          BitmapFactory.Options().apply {
            inSampleSize = 2
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
          }
        BitmapFactory.decodeResource(ctx.resources, R.drawable.lxr_floating_avatar_orb, opts)
      } catch (_: Throwable) {
        null
      }
    }

    fun pulseWake() {
      pulseScale = 1.07f
      invalidate()
    }

    fun setSpeakingBoost(speaking: Boolean) {
      speakingBoost = speaking
      if (!speaking) {
        // Immediate rest decay trigger on interruption
        smoothJaw *= 0.25f
      }
    }

    fun setScreenReadingPulse(reading: Boolean) {
      if (screenReadingPulse != reading) {
        screenReadingPulse = reading
        if (reading) pulseWake() else invalidate()
      }
    }

    override fun onAttachedToWindow() {
      super.onAttachedToWindow()
      alpha = OVERLAY_ALPHA
      startAnimation()
    }

    override fun onDetachedFromWindow() {
      stopAnimation()
      super.onDetachedFromWindow()
    }

    private fun startAnimation() {
      if (animator?.isRunning == true) return
      animator =
        ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
          duration = 3200L
          repeatCount = ValueAnimator.INFINITE
          interpolator = LinearInterpolator()
          addUpdateListener { anim ->
            phaseRad = anim.animatedValue as Float
            val nowMs = System.currentTimeMillis()
            val lip = LxrLipSyncEngine.resolveVisibleFrame(nowMs)
            val speakingActive = lip.isSpeakingActive && lip.jawOpen > 0.015f

            val targetJaw = if (speakingActive) lip.jawOpen.coerceIn(0f, 1f) else 0f
            val targetW = if (speakingActive) lip.lipWidth.coerceIn(0.84f, 1.14f) else 1f
            val targetR = if (speakingActive) lip.lipRound.coerceIn(0f, 1f) else 0f
            val targetSmile = if (speakingActive) lip.smileLift.coerceIn(0f, 1f) else 0f
            val targetTilt =
              when {
                speakingActive -> lip.headNodOffset * 1.4f + sin(phaseRad * 1.5f) * 0.45f
                speakingBoost -> sin(phaseRad * 1.3f) * 0.55f
                else -> -lip.userMicLevel * 1.15f + sin(phaseRad) * 0.40f
              }

            val k = if (speakingActive) 0.48f else 0.58f
            smoothJaw += (targetJaw - smoothJaw) * k
            smoothWidth += (targetW - smoothWidth) * k
            smoothRound += (targetR - smoothRound) * k
            smoothSmile += (targetSmile - smoothSmile) * k
            smoothTiltDeg += (targetTilt - smoothTiltDeg) * 0.28f

            if (pulseScale > 1.001f) {
              pulseScale = 1f + (pulseScale - 1f) * 0.86f
            } else {
              pulseScale = 1f
            }

            // Natural eyelid blink every ~3.7 seconds
            val sinceBlink = nowMs - lastBlinkAtMs
            blinkProgress =
              when {
                sinceBlink in 0L..90L -> (sinceBlink / 90f).coerceIn(0f, 1f)
                sinceBlink in 91L..195L -> (1f - (sinceBlink - 90L) / 105f).coerceIn(0f, 1f)
                sinceBlink > 3700L -> {
                  lastBlinkAtMs = nowMs
                  0.08f
                }
                else -> 0f
              }
            invalidate()
          }
          start()
        }
    }

    fun stopAnimation() {
      try {
        animator?.cancel()
      } catch (_: Throwable) {}
      animator = null
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val w = width.toFloat()
      val h = height.toFloat()
      if (w <= 0f || h <= 0f) return

      val bmp = avatarBitmap
      if (bmp == null || bmp.isRecycled) return

      // Preserve exact original image aspect ratio inside transparent view without clipping/background
      val bmpRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
      val viewRatio = w / h
      val targetW: Float
      val targetH: Float
      if (bmpRatio > viewRatio) {
        targetW = w
        targetH = w / bmpRatio
      } else {
        targetH = h
        targetW = h * bmpRatio
      }
      val left = (w - targetW) * 0.5f
      val top = (h - targetH) * 0.5f

      val breathe = 1f + sin(phaseRad) * 0.011f
      val totalScale = breathe * pulseScale
      val cx = left + targetW * 0.5f
      val cy = top + targetH * 0.55f

      canvas.save()
      canvas.scale(totalScale, totalScale, cx, cy)
      canvas.rotate(smoothTiltDeg, cx, cy)

      val needsMesh =
        smoothJaw > 0.012f || abs(smoothWidth - 1f) > 0.01f || smoothRound > 0.01f || smoothSmile > 0.01f

      // Measured anatomical center of lips on `lxr_floating_avatar_orb.png` (1280x1280)
      val mouthCx = left + 0.583f * targetW
      val mouthCy = top + 0.634f * targetH

      if (!needsMesh) {
        drawRect.set(left, top, left + targetW, top + targetH)
        canvas.drawBitmap(bmp, null, drawRect, avatarPaint)
      } else {
        val mouthRx = 0.145f * targetW
        val jawRy = 0.105f * targetH
        val widthDelta = (smoothWidth - 1f) - smoothRound * 0.16f

        var idx = 0
        for (r in 0..meshRows) {
          val v = r.toFloat() / meshRows.toFloat()
          val yBase = top + v * targetH
          for (c in 0..meshCols) {
            val u = c.toFloat() / meshCols.toFloat()
            val xBase = left + u * targetW
            var dx = 0f
            var dy = 0f

            val nx = (xBase - mouthCx) / mouthRx
            val ny = (yBase - mouthCy) / jawRy
            if (abs(nx) < 1.85f && ny > -0.78f && ny < 1.72f) {
              val gaussX = exp(-(nx * nx) * 0.90f)
              val lowerMask =
                when {
                  ny >= -0.05f && ny <= 1.35f -> exp(-((ny - 0.36f) * (ny - 0.36f)) * 1.80f)
                  ny < -0.05f -> -exp(-((ny + 0.10f) * (ny + 0.10f)) * 9.0f) * 0.16f
                  else -> 0f
                }
              dy += smoothJaw * (0.042f * targetH) * gaussX * lowerMask
              val cornerZone = exp(-(ny * ny) * 2.4f) * exp(-((abs(nx) - 0.65f) * (abs(nx) - 0.65f)) * 1.35f)
              dx += (if (nx >= 0f) 1f else -1f) * widthDelta * (0.022f * targetW) * cornerZone
              dy -= smoothSmile * (0.011f * targetH) * cornerZone
            }

            meshVerts[idx++] = xBase + dx
            meshVerts[idx++] = yBase + dy
          }
        }

        val meshDrawn =
          runCatching {
            canvas.drawBitmapMesh(bmp, meshCols, meshRows, meshVerts, 0, null, 0, avatarPaint)
          }.isSuccess
        if (!meshDrawn) {
          drawRect.set(left, top, left + targetW, top + targetH)
          canvas.drawBitmap(bmp, null, drawRect, avatarPaint)
        }

        // Feathered inner oral articulation & teeth gleam during open vowels
        if (smoothJaw > 0.05f) {
          val openH = (smoothJaw * 0.030f * targetH).coerceAtLeast(1.8f)
          val openW = (0.088f * targetW * smoothWidth * (1f - smoothRound * 0.24f)).coerceAtLeast(5f)
          canvas.save()
          canvas.rotate(-8.5f, mouthCx, mouthCy)
          slitPath.reset()
          slitPath.moveTo(mouthCx - openW, mouthCy)
          slitPath.quadTo(mouthCx, mouthCy - openH * 0.32f, mouthCx + openW, mouthCy)
          slitPath.quadTo(mouthCx, mouthCy + openH * 1.05f, mouthCx - openW, mouthCy)
          slitPath.close()
          canvas.clipPath(slitPath)
          mouthPaint.shader =
            LinearGradient(
              mouthCx,
              mouthCy - openH,
              mouthCx,
              mouthCy + openH,
              intArrayOf(
                Color.argb((smoothJaw * 185).toInt().coerceIn(0, 195), 40, 9, 16),
                Color.argb((smoothJaw * 160).toInt().coerceIn(0, 175), 72, 18, 30),
              ),
              null,
              Shader.TileMode.CLAMP,
            )
          canvas.drawRect(mouthCx - openW, mouthCy - openH, mouthCx + openW, mouthCy + openH * 1.2f, mouthPaint)
          mouthPaint.shader = null
          if (smoothJaw > 0.16f && smoothRound < 0.48f) {
            val teethAlpha = ((smoothJaw - 0.14f) * (1f - smoothRound * 0.65f) * 140f).toInt().coerceIn(0, 115)
            mouthPaint.color = Color.argb(teethAlpha, 246, 236, 234)
            canvas.drawOval(
              mouthCx - openW * 0.65f,
              mouthCy - openH * 0.30f,
              mouthCx + openW * 0.65f,
              mouthCy + openH * 0.32f,
              mouthPaint,
            )
          }
          canvas.restore()
        }
      }

      // Natural soft eyelid blink over measured eye positions on `lxr_floating_avatar_orb.png`
      if (blinkProgress > 0.04f) {
        drawNaturalEyelidBlink(canvas, left + 0.442f * targetW, top + 0.465f * targetH, targetW * 0.072f, targetH * 0.036f, blinkProgress)
        drawNaturalEyelidBlink(canvas, left + 0.654f * targetW, top + 0.429f * targetH, targetW * 0.070f, targetH * 0.035f, blinkProgress)
      }

      canvas.restore()
    }

    private fun drawNaturalEyelidBlink(
      canvas: Canvas,
      eyeCx: Float,
      eyeCy: Float,
      eyeRx: Float,
      eyeRy: Float,
      progress: Float,
    ) {
      val lidH = eyeRy * (0.4f + 1.4f * progress)
      canvas.save()
      canvas.rotate(-8.5f, eyeCx, eyeCy)
      blinkPath.reset()
      blinkPath.moveTo(eyeCx - eyeRx, eyeCy - eyeRy * 0.4f)
      blinkPath.quadTo(eyeCx, eyeCy - eyeRy * 1.15f, eyeCx + eyeRx, eyeCy - eyeRy * 0.4f)
      blinkPath.quadTo(eyeCx, eyeCy - eyeRy * 0.4f + lidH * 1.45f, eyeCx - eyeRx, eyeCy - eyeRy * 0.4f)
      blinkPath.close()

      eyelidPaint.shader =
        RadialGradient(
          eyeCx,
          eyeCy,
          eyeRx.coerceAtLeast(4f),
          intArrayOf(
            Color.argb((235 * progress).toInt().coerceIn(0, 240), 232, 180, 162),
            Color.argb((195 * progress).toInt().coerceIn(0, 210), 208, 146, 130),
          ),
          null,
          Shader.TileMode.CLAMP,
        )
      canvas.drawPath(blinkPath, eyelidPaint)
      eyelidPaint.shader = null

      lashPaint.strokeWidth = (eyeRy * 0.24f).coerceAtLeast(1.6f)
      lashPaint.alpha = (225 * progress).toInt().coerceIn(0, 235)
      canvas.drawArc(
        eyeCx - eyeRx,
        eyeCy - eyeRy * 0.55f,
        eyeCx + eyeRx,
        eyeCy - eyeRy * 0.55f + lidH * 1.2f,
        15f,
        150f,
        false,
        lashPaint,
      )
      canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachWindowDragListener(
      container: View,
      wm: WindowManager,
      params: WindowManager.LayoutParams,
      appCtx: Context,
    ) {
      var startX = 0
      var startY = 0
      var downRawX = 0f
      var downRawY = 0f
      var moved = false
      var downAt = 0L

      container.setOnTouchListener { _, ev ->
        when (ev.action) {
          MotionEvent.ACTION_DOWN -> {
            startX = params.x
            startY = params.y
            downRawX = ev.rawX
            downRawY = ev.rawY
            moved = false
            downAt = System.currentTimeMillis()
            true
          }
          MotionEvent.ACTION_MOVE -> {
            val dx = ev.rawX - downRawX
            val dy = ev.rawY - downRawY
            if (abs(dx) > 8f || abs(dy) > 8f) moved = true
            if (moved) {
              val dm = appCtx.resources.displayMetrics
              val maxX = (dm.widthPixels - container.width).coerceAtLeast(0)
              val maxY = (dm.heightPixels - container.height).coerceAtLeast(0)
              params.x = (startX + dx.toInt()).coerceIn(0, maxX)
              params.y = (startY + dy.toInt()).coerceIn(0, maxY)
              try {
                wm.updateViewLayout(container, params)
              } catch (_: Throwable) {}
            }
            true
          }
          MotionEvent.ACTION_UP -> {
            val heldMs = System.currentTimeMillis() - downAt
            if (!moved) {
              if (heldMs >= 750L) {
                hide(appCtx)
                Toast.makeText(
                  appCtx,
                  "LxR ফ্লোটিং অ্যাভাটার লুকানো হয়েছে — আবার 'LxR' বললেই দেখাবে",
                  Toast.LENGTH_SHORT,
                ).show()
              } else {
                // Tapping the floating avatar opens or returns to L.X.R interface
                pulseWake()
                try {
                  appCtx.startActivity(
                    Intent(appCtx, MainActivity::class.java)
                      .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                          Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                          Intent.FLAG_ACTIVITY_SINGLE_TOP
                      )
                  )
                } catch (_: Throwable) {}
              }
            }
            true
          }
          else -> false
        }
      }
    }
  }
}
