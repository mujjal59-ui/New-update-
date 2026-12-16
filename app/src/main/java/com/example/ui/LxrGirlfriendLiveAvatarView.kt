package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.example.R
import com.example.service.AvatarConversationState
import com.example.service.AvatarExpressionMood
import com.example.service.LipViseme
import com.example.service.LxrLipSyncEngine
import com.example.service.LxrLipSyncFrame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Transparent hardware-accelerated Live Lip-Sync Mouth Overlay View for
 * `HomeTheme.AI_GIRLFRIEND` (v2.68.0).
 *
 * Strictly preserves the underlying 60fps video (`R.raw.ai_girlfriend_avatar`):
 * - Eyes, eyelids, hands, hair, clothing, and background run 100% untouched from the video.
 * - Renders ONLY a feathered, audio-driven mouth overlay (`R.drawable.gf_live_lips` + clipped
 *   oral cavity & subtle upper teeth) locked to `MediaPlayer.currentPosition` via cyclic
 *   keyframes across all head turns/tilts of the 9.75s loop.
 * - Stays completely transparent (`alpha = 0f`) whenever silent/idle/listening so the native
 *   video mouth remains untouched except during genuine speech.
 */
class LxrGirlfriendLiveAvatarView @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
) : View(context, attrs) {

  data class MouthPose(
    val nx: Float,
    val ny: Float,
    val widthFrac: Float,
    val angleDeg: Float,
  )

  data class MouthKeyframe(
    val timeMs: Int,
    val nx: Float,
    val ny: Float,
    val widthFrac: Float,
    val angleDeg: Float,
  )

  companion object {
    const val VIDEO_DURATION_MS = 9750L
    const val CANONICAL_VIDEO_W = 720f
    const val CANONICAL_VIDEO_H = 1280f

    // Built-in lip corner tilt inside gf_live_lips.png (left tip y=111 @ x=28, right tip y=60 @ x=445 => -6.97°)
    const val LIPS_INTRINSIC_ANGLE_DEG = -6.97f
    // Ratio of opaque pink lip width to full 480px cropped canvas width
    private const val LIPS_OPAQUE_WIDTH_FRAC = 0.9042f
    private const val LIPS_PIVOT_U = 0.4990f
    private const val LIPS_PIVOT_V = 0.4542f

    private const val LIP_MESH_COLS = 16
    private const val LIP_MESH_ROWS = 14

    // Pixel-calibrated seam curve v(u) across gf_live_lips.png (u = 0.0 .. 1.0 in tenths)
    private val SEAM_V_SAMPLES =
      floatArrayOf(
        0.470f, // 0.0
        0.471f, // 0.1
        0.496f, // 0.2
        0.471f, // 0.3
        0.454f, // 0.4
        0.454f, // 0.5
        0.412f, // 0.6
        0.379f, // 0.7
        0.350f, // 0.8
        0.271f, // 0.9
        0.250f, // 1.0
      )

    // Visually verified mouth keyframes across the full 9.75s 60fps reference video
    val MOUTH_KEYFRAMES: List<MouthKeyframe> =
      listOf(
        MouthKeyframe(0, 0.498f, 0.2444f, 0.059f, -5.0f),
        MouthKeyframe(500, 0.496f, 0.2450f, 0.059f, -2.0f),
        MouthKeyframe(1000, 0.498f, 0.2440f, 0.060f, 0.0f),
        MouthKeyframe(1500, 0.495f, 0.2440f, 0.060f, 2.0f),
        MouthKeyframe(2000, 0.464f, 0.2357f, 0.058f, 18.0f),
        MouthKeyframe(2500, 0.461f, 0.2367f, 0.058f, 20.0f),
        MouthKeyframe(3000, 0.464f, 0.2382f, 0.058f, 17.0f),
        MouthKeyframe(3500, 0.498f, 0.2440f, 0.060f, -2.0f),
        MouthKeyframe(4000, 0.506f, 0.2440f, 0.060f, -6.0f),
        MouthKeyframe(4500, 0.497f, 0.2465f, 0.060f, 0.0f),
        MouthKeyframe(5000, 0.466f, 0.2388f, 0.058f, 16.0f),
        MouthKeyframe(5500, 0.497f, 0.2430f, 0.060f, 0.0f),
        MouthKeyframe(6000, 0.497f, 0.2440f, 0.060f, -1.0f),
        MouthKeyframe(6500, 0.464f, 0.2373f, 0.058f, 19.0f),
        MouthKeyframe(7000, 0.464f, 0.2373f, 0.058f, 17.0f),
        MouthKeyframe(7500, 0.495f, 0.2450f, 0.060f, 0.0f),
        MouthKeyframe(8000, 0.497f, 0.2450f, 0.060f, -4.0f),
        MouthKeyframe(8500, 0.495f, 0.2450f, 0.060f, -3.0f),
        MouthKeyframe(9000, 0.494f, 0.2450f, 0.059f, -3.0f),
        MouthKeyframe(9500, 0.496f, 0.2448f, 0.059f, -4.0f),
      )

    fun seamVAtU(u: Float): Float {
      val clamped = u.coerceIn(0f, 1f) * 10f
      val idx = clamped.toInt().coerceIn(0, SEAM_V_SAMPLES.size - 2)
      val frac = clamped - idx
      val a = SEAM_V_SAMPLES[idx]
      val b = SEAM_V_SAMPLES[idx + 1]
      return a + (b - a) * frac
    }

    /**
     * Smoothly interpolates canonical video mouth position `(nx, ny)`, normalized mouth width
     * (`widthFrac`), and head-roll tilt (`angleDeg`) cyclically across [0 .. VIDEO_DURATION_MS).
     */
    fun interpolateMouthPose(posMs: Long): MouthPose {
      val t = ((posMs % VIDEO_DURATION_MS) + VIDEO_DURATION_MS) % VIDEO_DURATION_MS
      val list = MOUTH_KEYFRAMES
      var i0 = list.lastIndex
      var i1 = 0
      for (i in 0 until list.lastIndex) {
        if (t >= list[i].timeMs && t < list[i + 1].timeMs) {
          i0 = i
          i1 = i + 1
          break
        }
      }
      val k0 = list[i0]
      val k1 = list[i1]
      val t0 = k0.timeMs.toFloat()
      val t1 = if (i1 == 0) VIDEO_DURATION_MS.toFloat() else k1.timeMs.toFloat()
      val span = max(1f, t1 - t0)
      val linear = ((t.toFloat() - t0) / span).coerceIn(0f, 1f)
      val mu = (1f - cos(linear * PI.toFloat())) * 0.5f
      return MouthPose(
        nx = k0.nx + (k1.nx - k0.nx) * mu,
        ny = k0.ny + (k1.ny - k0.ny) * mu,
        widthFrac = k0.widthFrac + (k1.widthFrac - k0.widthFrac) * mu,
        angleDeg = k0.angleDeg + (k1.angleDeg - k0.angleDeg) * mu,
      )
    }

    /**
     * Prepares `gf_live_lips` once at decode time by:
     * 1) Hollowing a clean narrow slit along the curved inner lip seam `seamVAtU(u)` so when the
     *    mesh opens during speech, the dark oral cavity and teeth show cleanly without tearing.
     * 2) Softly feathering the outer 3px alpha boundary so the lips blend seamlessly onto video skin.
     */
    fun prepareFeatheredHollowLips(source: Bitmap): Bitmap {
      val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
      val w = mutable.width
      val h = mutable.height
      if (w <= 0 || h <= 0) return mutable

      val pixels = IntArray(w * h)
      mutable.getPixels(pixels, 0, w, 0, 0, w, h)
      val alphasOut = IntArray(w * h)

      // 1) Feather outer rim within a 3px radius from transparent background pixels
      val radius = 3
      for (y in 0 until h) {
        val rowOff = y * w
        for (x in 0 until w) {
          val a = (pixels[rowOff + x] ushr 24) and 0xFF
          if (a == 0) {
            alphasOut[rowOff + x] = 0
            continue
          }
          var minDistSq = (radius + 1) * (radius + 1)
          for (dy in -radius..radius) {
            val yy = y + dy
            if (yy !in 0 until h) {
              minDistSq = min(minDistSq, dy * dy)
              continue
            }
            val nRow = yy * w
            for (dx in -radius..radius) {
              val dSq = dx * dx + dy * dy
              if (dSq >= minDistSq) continue
              val xx = x + dx
              if (xx !in 0 until w || ((pixels[nRow + xx] ushr 24) and 0xFF) < 28) {
                minDistSq = dSq
              }
            }
          }
          val rimFactor =
            if (minDistSq <= radius * radius) {
              val d = kotlin.math.sqrt(minDistSq.toFloat())
              (d / (radius + 0.6f)).coerceIn(0.18f, 1f)
            } else {
              1f
            }
          alphasOut[rowOff + x] = (a * rimFactor).toInt().coerceIn(0, 255)
        }
      }

      // 2) Hollow narrow center slit along seamVAtU(u) for clean oral cavity separation when speaking
      for (y in 0 until h) {
        val v = y.toFloat() / h.toFloat()
        val rowOff = y * w
        for (x in 0 until w) {
          val a = alphasOut[rowOff + x]
          if (a < 10) {
            pixels[rowOff + x] = (a shl 24) or (pixels[rowOff + x] and 0x00FFFFFF)
            continue
          }
          val u = x.toFloat() / w.toFloat()
          var finalA = a
          if (u in 0.14f..0.86f) {
            val seamV = seamVAtU(u)
            val dv = abs(v - seamV)
            val cornerAtten =
              when {
                u < 0.22f -> ((u - 0.14f) / 0.08f).coerceIn(0f, 1f)
                u > 0.78f -> ((0.86f - u) / 0.08f).coerceIn(0f, 1f)
                else -> 1f
              }
            val slitHalfHeight = 0.030f * cornerAtten
            if (slitHalfHeight > 0.002f && dv < slitHalfHeight) {
              val slitFactor = (dv / slitHalfHeight).coerceIn(0f, 1f)
              val eased = slitFactor * slitFactor
              finalA = (finalA * eased).toInt().coerceIn(0, 255)
            }
          }
          pixels[rowOff + x] = (finalA shl 24) or (pixels[rowOff + x] and 0x00FFFFFF)
        }
      }
      mutable.setPixels(pixels, 0, w, 0, 0, w, h)
      return mutable
    }
  }

  /** Supplies real-time `MediaPlayer.currentPosition` (ms) on every rendered frame. */
  @Volatile var videoPositionProvider: () -> Int = { 0 }

  private var hollowLipsBmp: Bitmap? = null
  private var assetsLoaded = false
  private var released = false

  private val lipVerts = FloatArray((LIP_MESH_COLS + 1) * (LIP_MESH_ROWS + 1) * 2)

  private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val cavityPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val teethPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val teethShadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val clipPath = Path()
  private val teethPath = Path()
  private val mouthCavityRect = RectF()
  private val teethShadeRect = RectF()

  @Volatile private var targetLipFrame: LxrLipSyncFrame = LxrLipSyncFrame.REST
  @Volatile private var conversationState: AvatarConversationState = AvatarConversationState.IDLE
  private var lastFrameTickMs = SystemClock.uptimeMillis()

  private var curJaw = 0f
  private var curWidth = 1f
  private var curRound = 0f
  private var curUpperLip = 0f
  private var curSmile = 0f
  private var curTeeth = 0f
  private var mouthBlendAlpha = 0f

  init {
    setLayerType(LAYER_TYPE_HARDWARE, null)
    ensureAssetsDecoded()
  }

  fun updateState(
    lipFrame: LxrLipSyncFrame,
    state: AvatarConversationState,
  ) {
    targetLipFrame = lipFrame
    conversationState = state
    invalidate()
  }

  fun isOverlayVisibleOrFading(): Boolean = mouthBlendAlpha > 0.015f

  private fun ensureAssetsDecoded() {
    if (assetsLoaded || released) return
    assetsLoaded = true
    val rawLips = safeDecodeBitmap(R.drawable.gf_live_lips, maxDim = 512)
    hollowLipsBmp =
      rawLips?.let { bmp ->
        runCatching { prepareFeatheredHollowLips(bmp) }.getOrElse { bmp }.also { hollow ->
          if (hollow !== bmp && !bmp.isRecycled) bmp.recycle()
        }
      }
  }

  private fun safeDecodeBitmap(resId: Int, maxDim: Int): Bitmap? =
    runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeResource(resources, resId, bounds)
      var sample = 1
      val maxEdge = max(bounds.outWidth, bounds.outHeight)
      while (maxEdge / sample > maxDim) {
        sample *= 2
      }
      val opts =
        BitmapFactory.Options().apply {
          inSampleSize = sample
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      BitmapFactory.decodeResource(resources, resId, opts)
    }.getOrNull()

  fun release() {
    released = true
    hollowLipsBmp?.let { bmp ->
      if (!bmp.isRecycled) runCatching { bmp.recycle() }
    }
    hollowLipsBmp = null
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (!released) {
      ensureAssetsDecoded()
    }
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val vw = width.toFloat()
    val vh = height.toFloat()
    if (vw <= 1f || vh <= 1f || released) return

    ensureAssetsDecoded()

    val nowUptime = SystemClock.uptimeMillis()
    val dtSec = ((nowUptime - lastFrameTickMs).coerceIn(1L, 64L)) / 1000f
    lastFrameTickMs = nowUptime

    val engineFrame = LxrLipSyncEngine.resolveVisibleFrame()
    val desired =
      if (engineFrame.updatedAtMs >= targetLipFrame.updatedAtMs) engineFrame else targetLipFrame
    val speakingNow =
      desired.isSpeakingActive || conversationState == AvatarConversationState.SPEAKING

    val smoothRate = (dtSec * 24f).coerceIn(0.20f, 0.78f)
    val tJaw = if (speakingNow) desired.jawOpen else 0f
    val tWidth = if (speakingNow) desired.lipWidth else 1f
    val tRound = if (speakingNow) desired.lipRound else 0f
    val tUpper = if (speakingNow) desired.upperLipLift else 0f
    val tSmile = if (speakingNow) desired.smileLift else 0f
    val tTeeth = if (speakingNow) desired.teethVisibility else 0f
    val tBlend = if (speakingNow) 1f else 0f

    curJaw += (tJaw - curJaw) * smoothRate
    curWidth += (tWidth - curWidth) * smoothRate
    curRound += (tRound - curRound) * smoothRate
    curUpperLip += (tUpper - curUpperLip) * smoothRate
    curSmile += (tSmile - curSmile) * (smoothRate * 0.8f)
    curTeeth += (tTeeth - curTeeth) * smoothRate
    val blendRate = if (speakingNow) (dtSec * 18f).coerceIn(0.25f, 0.85f) else (dtSec * 10f).coerceIn(0.12f, 0.55f)
    mouthBlendAlpha += (tBlend - mouthBlendAlpha) * blendRate

    // Keep eyes, hands, and native closed lips 100% untouched whenever not speaking
    if (mouthBlendAlpha <= 0.015f) return

    val lips = hollowLipsBmp ?: return
    if (lips.isRecycled) return

    // Match exact center-crop transform of TextureView for 720x1280 portrait video
    val scale = max(vw / CANONICAL_VIDEO_W, vh / CANONICAL_VIDEO_H)
    val originX = (vw - CANONICAL_VIDEO_W * scale) * 0.5f
    val originY = (vh - CANONICAL_VIDEO_H * scale) * 0.5f

    val posMs = runCatching { videoPositionProvider().toLong() }.getOrDefault(0L)
    val pose = interpolateMouthPose(posMs)

    val centerX = originX + pose.nx * CANONICAL_VIDEO_W * scale
    val centerY = originY + pose.ny * CANONICAL_VIDEO_H * scale
    val pinkMouthW = pose.widthFrac * CANONICAL_VIDEO_W * scale
    val patchW = (pinkMouthW / LIPS_OPAQUE_WIDTH_FRAC).coerceAtLeast(12f)
    val patchH = patchW * (lips.height.toFloat() / lips.width.toFloat())

    val effectiveJaw =
      when (desired.viseme) {
        LipViseme.BILABIAL_CLOSED -> min(curJaw, 0.06f)
        else -> curJaw
      }

    val overlayAlphaByte = (mouthBlendAlpha * 255f).toInt().coerceIn(0, 255)

    canvas.save()
    canvas.translate(centerX, centerY)
    canvas.rotate(pose.angleDeg)

    // 1. Dynamic warm dark oral cavity & pearly upper teeth inside the true tilted mouth plane
    val cavityHalfW = (pinkMouthW * 0.38f * curWidth * (1f - curRound * 0.22f)).coerceAtLeast(4f)
    val cavityHalfH = ((patchH * 0.09f) + (effectiveJaw * patchH * 0.34f) + (curUpperLip * patchH * 0.07f)).coerceAtLeast(2f)

    if (effectiveJaw > 0.03f || curTeeth > 0.08f) {
      canvas.save()
      mouthCavityRect.set(-cavityHalfW, -cavityHalfH * 0.55f, cavityHalfW, cavityHalfH * 0.96f)
      clipPath.reset()
      clipPath.addOval(mouthCavityRect, Path.Direction.CW)
      canvas.clipPath(clipPath)

      cavityPaint.shader =
        RadialGradient(
          0f,
          cavityHalfH * 0.12f,
          max(cavityHalfW, cavityHalfH).coerceAtLeast(4f),
          Color.argb(overlayAlphaByte, 36, 9, 16),
          Color.argb(overlayAlphaByte, 88, 22, 34),
          Shader.TileMode.CLAMP,
        )
      canvas.drawRect(mouthCavityRect, cavityPaint)

      // Subtle natural upper teeth row revealed during open vowels / smiles
      if (curTeeth > 0.08f || effectiveJaw > 0.12f) {
        val teethW = cavityHalfW * 1.48f
        val teethTop = -cavityHalfH * 0.58f - (curUpperLip * patchH * 0.03f)
        val teethBottom = teethTop + (patchH * 0.23f)
        teethPath.reset()
        teethPath.moveTo(-teethW * 0.5f, teethTop)
        teethPath.lineTo(teethW * 0.5f, teethTop)
        teethPath.lineTo(teethW * 0.44f, teethBottom - patchH * 0.04f)
        teethPath.quadTo(0f, teethBottom + patchH * 0.03f, -teethW * 0.44f, teethBottom - patchH * 0.04f)
        teethPath.close()

        val teethAlpha =
          (mouthBlendAlpha * (curTeeth * 0.80f + effectiveJaw * 0.38f) * 230f)
            .toInt()
            .coerceIn(0, 230)
        teethPaint.color = Color.argb(teethAlpha, 245, 238, 234)
        canvas.drawPath(teethPath, teethPaint)

        teethShadeRect.set(-teethW * 0.5f, teethTop, teethW * 0.5f, teethBottom)
        teethShadePaint.shader =
          LinearGradient(
            0f,
            teethTop,
            0f,
            teethBottom,
            Color.argb((teethAlpha * 0.55f).toInt(), 90, 28, 36),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
          )
        canvas.drawPath(teethPath, teethShadePaint)
      }
      canvas.restore()
    }

    // 2. Compensate gf_live_lips intrinsic tilt (-6.97°) so lips align pixel-accurately at every head angle
    canvas.rotate(-LIPS_INTRINSIC_ANGLE_DEG)

    val lipOriginX = -patchW * LIPS_PIVOT_U
    val lipOriginY = -patchH * LIPS_PIVOT_V

    fillLipsMesh(
      outVerts = lipVerts,
      originX = lipOriginX,
      originY = lipOriginY,
      patchW = patchW,
      patchH = patchH,
      jawOpen = effectiveJaw,
      lipWidth = curWidth,
      lipRound = curRound,
      upperLipLift = curUpperLip,
      smileLift = curSmile,
      mood = desired.mood,
    )
    bitmapPaint.alpha = overlayAlphaByte
    canvas.drawBitmapMesh(
      lips,
      LIP_MESH_COLS,
      LIP_MESH_ROWS,
      lipVerts,
      0,
      null,
      0,
      bitmapPaint,
    )

    canvas.restore()
  }

  private fun fillLipsMesh(
    outVerts: FloatArray,
    originX: Float,
    originY: Float,
    patchW: Float,
    patchH: Float,
    jawOpen: Float,
    lipWidth: Float,
    lipRound: Float,
    upperLipLift: Float,
    smileLift: Float,
    mood: AvatarExpressionMood,
  ) {
    val cols = LIP_MESH_COLS
    val rows = LIP_MESH_ROWS

    val extraSmile =
      when (mood) {
        AvatarExpressionMood.LAUGHING -> 0.28f
        AvatarExpressionMood.LOVING, AvatarExpressionMood.HAPPY -> 0.12f
        AvatarExpressionMood.SERIOUS -> -0.08f
        else -> 0f
      }
    val effectiveSmile = (smileLift + extraSmile).coerceIn(-0.18f, 0.9f)
    val horizScale = (lipWidth * (1f - lipRound * 0.16f) + effectiveSmile * 0.05f).coerceIn(0.82f, 1.15f)

    val lowerDropAmp = jawOpen * patchH * 0.38f
    val upperLiftAmp = (upperLipLift * patchH * 0.09f) + (jawOpen * patchH * 0.05f)

    var idx = 0
    for (r in 0..rows) {
      val v = r.toFloat() / rows.toFloat()
      val baseY = originY + v * patchH
      val vEdgeFade =
        when {
          v < 0.08f -> (v / 0.08f).coerceIn(0f, 1f)
          v > 0.94f -> ((1f - v) / 0.06f).coerceIn(0f, 1f)
          else -> 1f
        }

      for (c in 0..cols) {
        val u = c.toFloat() / cols.toFloat()
        val rawX = originX + u * patchW

        val cornerNorm = (u - 0.50f) / 0.44f
        val bell = max(0f, 1f - cornerNorm * cornerNorm)
        val hEdgeFade =
          when {
            u < 0.06f -> (u / 0.06f).coerceIn(0f, 1f)
            u > 0.94f -> ((1f - u) / 0.06f).coerceIn(0f, 1f)
            else -> 1f
          }

        val stretchFactor = 1f + (horizScale - 1f) * hEdgeFade * vEdgeFade
        val outX = rawX * stretchFactor

        val seamV = seamVAtU(u)
        val yShift =
          if (v >= seamV) {
            val belowSpan = max(0.18f, 1f - seamV)
            val distNorm = ((v - seamV) / belowSpan).coerceIn(0f, 1f)
            val lowerProfile = sin((1f - distNorm * 0.55f) * PI.toFloat() * 0.5f)
            bell * lowerDropAmp * lowerProfile
          } else {
            val aboveSpan = max(0.18f, seamV)
            val distNorm = ((seamV - v) / aboveSpan).coerceIn(0f, 1f)
            val upperProfile = cos(distNorm * PI.toFloat() * 0.5f)
            -(bell * upperLiftAmp * upperProfile)
          }

        val cornerFactor = (abs(u - 0.50f) / 0.44f).coerceIn(0f, 1f) * hEdgeFade * vEdgeFade
        val smileY = -cornerFactor * effectiveSmile * (patchH * 0.08f)

        outVerts[idx++] = outX
        outVerts[idx++] = baseY + yShift + smileY
      }
    }
  }
}
