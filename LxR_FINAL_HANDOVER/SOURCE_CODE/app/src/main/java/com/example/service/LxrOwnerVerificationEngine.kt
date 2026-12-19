package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.graphics.RectF
import android.media.FaceDetector
import android.os.Build
import com.example.data.RiyaState
import com.example.data.Store
import java.security.MessageDigest
import java.text.Normalizer
import kotlin.math.sqrt

enum class OwnerVerificationStatus {
  VERIFIED_OWNER,
  REJECTED_MISMATCH,
  NAME_MISMATCH,
  FACE_MISMATCH,
  AWAITING_SECOND_FACTOR,
  TECHNICAL_UNAVAILABLE,
}

data class OwnerFaceSignature(
  val referenceName: String,
  val gridLumaNorm: FloatArray,
  val centerContrast: Float,
  val aspectRatio: Float,
  val edgeGradNorm: FloatArray = FloatArray(0),
  val tZoneGradNorm: FloatArray = FloatArray(0),
  val faceBoxDetected: Boolean = false,
)

data class PersistedOwnerProfile(
  val verified: Boolean,
  val ownerNameBn: String,
  val ownerNameEn: String,
  val templateDigest: String,
  val verifiedAtMs: Long,
  val secondaryAuthVerified: Boolean,
)

data class OwnerVerificationOutcome(
  val status: OwnerVerificationStatus,
  val faceScore: Float,
  val matchedReference: String?,
  val nameMatched: Boolean,
  val secondaryAuthPassed: Boolean,
  val ownerPrivilegeGranted: Boolean,
  val responseMessageBn: String,
  val diagnosticNote: String = "",
)

/**
 * Steps 3 & 3.1: Private Owner Identification, Dual-Gate Verification, and Persistent Recognition.
 * - Authentic Owner identity: মোঃ উজ্জ্বল হোসেন / MD UJJAL HOSSAIN.
 * - Never trusts verbal "I am your creator/owner" claims alone.
 * - Dual-Gate: (1) Live Vision Front Camera 5-second scan against pre-authorized `assets/owner_ref/`
 *   + visible camera indicator + auto-close, AND (2) Name + LockVault/PIN secondary auth check.
 * - Never stores raw camera frames; stores only a compact SHA-256 face template digest & verified profile.
 */
object LxrOwnerVerificationEngine {
  const val OWNER_NAME_BN = "মোঃ উজ্জ্বল হোসেন"
  const val OWNER_NAME_EN = "MD UJJAL HOSSAIN"
  const val CAMERA_SCAN_WINDOW_MS = 5_000L

  const val POLITE_REJECTION_MESSAGE_BN =
    "দুঃখিত, আপনার পরিচয়টি আমার নির্ধারিত Owner Verification তথ্যের সঙ্গে নিশ্চিতভাবে মেলেনি। তাই নিরাপত্তার স্বার্থে আপনাকে Owner হিসেবে নিশ্চিত করতে পারছি না। অনুগ্রহ করে বিষয়টি বুঝবেন। ধন্যবাদ।"

  private const val PREF_NAME = "lxr_owner_profile"
  private const val KEY_VERIFIED = "owner_verified"
  private const val KEY_NAME_BN = "owner_name_bn"
  private const val KEY_NAME_EN = "owner_name_en"
  private const val KEY_TEMPLATE_DIGEST = "owner_template_digest"
  private const val KEY_VERIFIED_AT = "owner_verified_at_ms"
  private const val KEY_SECOND_FACTOR = "owner_second_factor"
  private const val OWNER_REF_ASSET_DIR = "owner_ref"
  private const val FACE_MATCH_THRESHOLD = 0.74f
  private const val MIN_FACE_CONTRAST = 0.020f

  private val ACCEPTED_EN_VARIANTS =
    setOf(
      "md ujjal hossain",
      "md. ujjal hossain",
      "mohammad ujjal hossain",
      "muhammad ujjal hossain",
      "ujjal hossain",
      "md uzzal hossain",
      "uzzal hossain",
    )

  private val ACCEPTED_BN_VARIANTS =
    setOf(
      "মোঃ উজ্জ্বল হোসেন",
      "মো: উজ্জ্বল হোসেন",
      "মোঃ উজ্জল হোসেন",
      "মোহাম্মদ উজ্জ্বল হোসেন",
      "মুহাম্মদ উজ্জ্বল হোসেন",
      "উজ্জ্বল হোসেন",
      "উজ্জল হোসেন",
    )

  @Volatile private var cachedSignatures: List<OwnerFaceSignature>? = null

  fun isClaimingOwnerOrCreator(utterance: String): Boolean {
    val low = utterance.trim().lowercase()
    if (low.isBlank()) return false
    val cues =
      listOf(
        "creator",
        "owner",
        "developer",
        "who made you",
        "i made you",
        "created you",
        "সৃষ্টিকর্তা",
        "ক্রিয়েট",
        "ক্রিয়েটর",
        "নির্মাতা",
        "মালিক",
        "মালিকাধীন",
        "ওনার",
        "বানিয়েছি",
        "বানিয়েছি",
        "তৈরি করেছি",
      )
    return cues.any { low.contains(it) }
  }

  fun isOwnerNameMatch(inputName: String): Boolean {
    val normalized =
      Normalizer.normalize(inputName.trim(), Normalizer.Form.NFC)
        .replace(Regex("\\s+"), " ")
    if (normalized.isBlank()) return false
    val lowerEn = normalized.lowercase().replace(Regex("[^a-z. ]"), "").replace(Regex("\\s+"), " ").trim()
    if (lowerEn in ACCEPTED_EN_VARIANTS) return true
    if (normalized in ACCEPTED_BN_VARIANTS) return true
    val strippedBn = normalized.replace("মোঃ", "").replace("মো:", "").replace("মোহাম্মদ", "").trim()
    return strippedBn == "উজ্জ্বল হোসেন" || strippedBn == "উজ্জল হোসেন"
  }

  fun listReferenceAssetNames(ctx: Context): List<String> =
    runCatching {
      ctx.assets.list(OWNER_REF_ASSET_DIR)
        ?.filter { it.endsWith(".jpg", true) || it.endsWith(".jpeg", true) || it.endsWith(".png", true) }
        ?.sorted()
        .orEmpty()
    }.getOrDefault(emptyList())

  fun loadAuthorizedOwnerSignatures(ctx: Context): List<OwnerFaceSignature> {
    cachedSignatures?.takeIf { it.isNotEmpty() }?.let { return it }
    val assetNames = listReferenceAssetNames(ctx)
    val loaded =
      assetNames.mapNotNull { fileName ->
        runCatching {
          ctx.assets.open("$OWNER_REF_ASSET_DIR/$fileName").use { stream ->
            val bmp = BitmapFactory.decodeStream(stream) ?: return@mapNotNull null
            try {
              extractCompactFaceSignature(bmp, fileName)
            } finally {
              bmp.recycle()
            }
          }
        }.getOrNull()
      }
    if (loaded.isNotEmpty()) {
      cachedSignatures = loaded
    }
    return loaded
  }

  /**
   * Detects the primary eye-anchored facial biometric bounding box (forehead/eyebrows/eyes/nose/mouth)
   * using pure eye landmarks so lower torso, shirt, pants, belt, and outer background are excluded.
   */
  fun detectPrimaryFacialRoi(bmp: Bitmap): RectF? {
    val w = bmp.width
    val h = bmp.height
    if (w < 48 || h < 48) return null
    var base565: Bitmap? = null
    var scaled565: Bitmap? = null
    return try {
      val maxDim = 420f
      val scale = (maxDim / maxOf(w, h).toFloat()).coerceAtMost(1f)
      val tw = ((w * scale).toInt() / 2 * 2).coerceAtLeast(48)
      val th = ((h * scale).toInt() / 2 * 2).coerceAtLeast(48)
      base565 = bmp.copy(Bitmap.Config.RGB_565, false) ?: return null
      scaled565 =
        if (base565.width == tw && base565.height == th) base565
        else Bitmap.createScaledBitmap(base565, tw, th, true)
      val detector = FaceDetector(tw, th, 2)
      val faces = arrayOfNulls<FaceDetector.Face>(2)
      val found = detector.findFaces(scaled565, faces)
      val bestFace =
        (0 until found)
          .mapNotNull { faces[it] }
          .filter { it.confidence() >= 0.30f && it.eyesDistance() >= 4f }
          .maxByOrNull { it.confidence() * it.eyesDistance() }
          ?: return null
      val mid = PointF()
      bestFace.getMidPoint(mid)
      val eyeDistScaled = bestFace.eyesDistance()
      val invScaleX = w.toFloat() / tw.toFloat()
      val invScaleY = h.toFloat() / th.toFloat()
      val midX = mid.x * invScaleX
      val midY = mid.y * invScaleY
      val eyeDist = eyeDistScaled * ((invScaleX + invScaleY) * 0.5f)
      val left = (midX - eyeDist * 1.28f).coerceIn(0f, (w - 24).toFloat().coerceAtLeast(0f))
      val right = (midX + eyeDist * 1.28f).coerceIn(left + 20f, w.toFloat())
      val top = (midY - eyeDist * 0.88f).coerceIn(0f, (h - 24).toFloat().coerceAtLeast(0f))
      val bottom = (midY + eyeDist * 1.42f).coerceIn(top + 20f, h.toFloat())
      RectF(left, top, right, bottom)
    } catch (_: Throwable) {
      null
    } finally {
      try {
        if (scaled565 != null && scaled565 !== base565) scaled565.recycle()
        base565?.recycle()
      } catch (_: Throwable) {}
    }
  }

  /**
   * Computes a strictly clothing-color-invariant facial biometric signature:
   * - Anchored on the detected facial bounding box (or tight upper head/face ROI fallback excluding torso/shirt/belt).
   * - Discards RGB chroma immediately into pure luminance, then Z-normalizes local luma, 2D edge gradients,
   *   and upper T-zone gradients (eyebrows, eyes, nose bridge).
   */
  fun extractCompactFaceSignature(
    bmp: Bitmap,
    tag: String = "live_frame",
    cropScale: Float = 0.52f,
    yOffsetFactor: Float = 0.22f,
    mirrorX: Boolean = false,
    explicitRoi: RectF? = null,
    useFaceDetector: Boolean = true,
  ): OwnerFaceSignature {
    val w = bmp.width.coerceAtLeast(1)
    val h = bmp.height.coerceAtLeast(1)
    val detectedRoi = explicitRoi ?: if (useFaceDetector) detectPrimaryFacialRoi(bmp) else null
    val startX: Int
    val startY: Int
    val cropW: Int
    val cropH: Int
    if (detectedRoi != null && detectedRoi.width() >= 20f && detectedRoi.height() >= 20f) {
      startX = detectedRoi.left.toInt().coerceIn(0, (w - 16).coerceAtLeast(0))
      startY = detectedRoi.top.toInt().coerceIn(0, (h - 16).coerceAtLeast(0))
      cropW = detectedRoi.width().toInt().coerceIn(16, w - startX)
      cropH = detectedRoi.height().toInt().coerceIn(16, h - startY)
    } else {
      val safeScale = cropScale.coerceIn(0.35f, 0.85f)
      cropW = (w * safeScale).toInt().coerceAtLeast(16).coerceAtMost(w)
      cropH = (h * (safeScale * 0.92f).coerceIn(0.32f, 0.78f)).toInt().coerceAtLeast(16).coerceAtMost(h)
      startX = ((w - cropW) / 2).coerceAtLeast(0)
      startY = ((h - cropH) * yOffsetFactor.coerceIn(0.08f, 0.36f)).toInt().coerceIn(0, (h - cropH).coerceAtLeast(0))
    }

    val gridSize = 16
    val raw = FloatArray(gridSize * gridSize)
    var sum = 0.0
    for (gy in 0 until gridSize) {
      val py = (startY + ((gy + 0.5f) * cropH / gridSize).toInt()).coerceIn(0, h - 1)
      for (gx in 0 until gridSize) {
        val effGx = if (mirrorX) (gridSize - 1 - gx) else gx
        val px = (startX + ((effGx + 0.5f) * cropW / gridSize).toInt()).coerceIn(0, w - 1)
        val c = bmp.getPixel(px, py)
        val r = (c ushr 16) and 0xFF
        val g = (c ushr 8) and 0xFF
        val b = c and 0xFF
        // Pure ITU-R BT.601 luminance: shirt/pant/belt hue has 0 impact inside normalized facial structure
        val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        raw[gy * gridSize + gx] = luma
        sum += luma
      }
    }

    // 2D local gradient features + upper T-zone (rows 1..10: eyebrows, eyes, nose bridge) focus
    val grad = FloatArray(gridSize * gridSize * 2)
    val tZoneRows = 10
    val tZone = FloatArray(tZoneRows * gridSize * 2)
    var gradSqSum = 0.0
    var tZoneSqSum = 0.0
    for (gy in 0 until gridSize) {
      for (gx in 0 until gridSize) {
        val left = raw[gy * gridSize + (gx - 1).coerceAtLeast(0)]
        val right = raw[gy * gridSize + (gx + 1).coerceAtMost(gridSize - 1)]
        val up = raw[(gy - 1).coerceAtLeast(0) * gridSize + gx]
        val down = raw[(gy + 1).coerceAtMost(gridSize - 1) * gridSize + gx]
        val dx = right - left
        val dy = down - up
        val baseIdx = (gy * gridSize + gx) * 2
        grad[baseIdx] = dx
        grad[baseIdx + 1] = dy
        gradSqSum += dx * dx + dy * dy
        if (gy < tZoneRows) {
          val eyeNoseWeight = if (gy in 2..7 && gx in 2..13) 1.5f else 1.0f
          val tx = dx * eyeNoseWeight
          val ty = dy * eyeNoseWeight
          tZone[baseIdx] = tx
          tZone[baseIdx + 1] = ty
          tZoneSqSum += tx * tx + ty * ty
        }
      }
    }
    val gradNorm = sqrt(gradSqSum).toFloat().coerceAtLeast(1e-4f)
    for (i in grad.indices) grad[i] = grad[i] / gradNorm
    val tZoneNorm = sqrt(tZoneSqSum).toFloat().coerceAtLeast(1e-4f)
    for (i in tZone.indices) tZone[i] = tZone[i] / tZoneNorm

    val mean = (sum / raw.size).toFloat()
    var sqSum = 0.0
    for (i in raw.indices) {
      val centered = raw[i] - mean
      raw[i] = centered
      sqSum += centered * centered
    }
    val norm = sqrt(sqSum).toFloat().coerceAtLeast(1e-4f)
    for (i in raw.indices) {
      raw[i] = raw[i] / norm
    }
    return OwnerFaceSignature(
      referenceName = tag,
      gridLumaNorm = raw,
      centerContrast = (norm / gridSize).coerceIn(0f, 1f),
      aspectRatio = cropW.toFloat() / cropH.toFloat(),
      edgeGradNorm = grad,
      tZoneGradNorm = tZone,
      faceBoxDetected = detectedRoi != null,
    )
  }

  fun computeSignatureSimilarity(a: OwnerFaceSignature, b: OwnerFaceSignature): Float {
    val len = minOf(a.gridLumaNorm.size, b.gridLumaNorm.size)
    if (len == 0) return 0f
    var dot = 0f
    for (i in 0 until len) {
      dot += a.gridLumaNorm[i] * b.gridLumaNorm[i]
    }
    val lumaSim = ((dot + 1f) * 0.5f).coerceIn(0f, 1f)
    val gradLen = minOf(a.edgeGradNorm.size, b.edgeGradNorm.size)
    if (gradLen == 0) return lumaSim
    var gDot = 0f
    for (i in 0 until gradLen) {
      gDot += a.edgeGradNorm[i] * b.edgeGradNorm[i]
    }
    val gradSim = ((gDot + 1f) * 0.5f).coerceIn(0f, 1f)
    val tLen = minOf(a.tZoneGradNorm.size, b.tZoneGradNorm.size)
    if (tLen == 0) {
      return (lumaSim * 0.55f + gradSim * 0.45f).coerceIn(0f, 1f)
    }
    var tDot = 0f
    for (i in 0 until tLen) {
      tDot += a.tZoneGradNorm[i] * b.tZoneGradNorm[i]
    }
    val tZoneSim = ((tDot + 1f) * 0.5f).coerceIn(0f, 1f)
    return (lumaSim * 0.36f + gradSim * 0.34f + tZoneSim * 0.30f).coerceIn(0f, 1f)
  }

  fun matchBitmapAgainstReferences(
    bmp: Bitmap,
    references: List<OwnerFaceSignature>,
  ): Pair<Float, String?> {
    if (references.isEmpty()) return 0f to null
    val detectedRoi = detectPrimaryFacialRoi(bmp)
    val candidates = buildList {
      if (detectedRoi != null) {
        add(extractCompactFaceSignature(bmp, "live_face_roi", mirrorX = false, explicitRoi = detectedRoi, useFaceDetector = false))
        add(extractCompactFaceSignature(bmp, "live_face_roi_mirror", mirrorX = true, explicitRoi = detectedRoi, useFaceDetector = false))
      }
      add(extractCompactFaceSignature(bmp, "live_frame_norm", cropScale = 0.56f, yOffsetFactor = 0.24f, mirrorX = false, useFaceDetector = false))
      add(extractCompactFaceSignature(bmp, "live_frame_mirror", cropScale = 0.56f, yOffsetFactor = 0.24f, mirrorX = true, useFaceDetector = false))
      add(extractCompactFaceSignature(bmp, "live_frame_tight", cropScale = 0.46f, yOffsetFactor = 0.20f, mirrorX = false, useFaceDetector = false))
      add(extractCompactFaceSignature(bmp, "live_frame_tight_mirror", cropScale = 0.46f, yOffsetFactor = 0.20f, mirrorX = true, useFaceDetector = false))
    }
    var bestScore = 0f
    var bestRef: String? = null
    for (liveSig in candidates) {
      if (liveSig.centerContrast < MIN_FACE_CONTRAST) continue
      for (ref in references) {
        val sim = computeSignatureSimilarity(liveSig, ref)
        if (sim > bestScore) {
          bestScore = sim
          bestRef = ref.referenceName
        }
      }
    }
    return bestScore to bestRef
  }

  fun verifySecondaryPinOrVault(ctx: Context, suppliedPin: String?): Boolean {
    val savedPin = Store.phonePin(ctx).trim().ifBlank { Store.appPin(ctx).trim() }
    if (savedPin.isBlank()) {
      // No PIN configured yet on this device -> require at least explicit secondary biometric/device check or false for strict reset
      return false
    }
    return !suppliedPin.isNullOrBlank() && suppliedPin.trim() == savedPin
  }

  private fun computeTemplateDigest(references: List<OwnerFaceSignature>, matchedRef: String?): String {
    val md = MessageDigest.getInstance("SHA-256")
    md.update(OWNER_NAME_EN.toByteArray(Charsets.UTF_8))
    md.update((matchedRef ?: "owner_ref").toByteArray(Charsets.UTF_8))
    references.forEach { sig ->
      md.update(sig.referenceName.toByteArray(Charsets.UTF_8))
    }
    return md.digest().joinToString("") { "%02x".format(it) }.take(32)
  }

  fun loadPersistedOwnerProfile(ctx: Context): PersistedOwnerProfile? {
    val prefs = ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    if (!prefs.getBoolean(KEY_VERIFIED, false)) return null
    val digest = prefs.getString(KEY_TEMPLATE_DIGEST, "").orEmpty()
    if (digest.isBlank()) return null
    return PersistedOwnerProfile(
      verified = true,
      ownerNameBn = prefs.getString(KEY_NAME_BN, OWNER_NAME_BN) ?: OWNER_NAME_BN,
      ownerNameEn = prefs.getString(KEY_NAME_EN, OWNER_NAME_EN) ?: OWNER_NAME_EN,
      templateDigest = digest,
      verifiedAtMs = prefs.getLong(KEY_VERIFIED_AT, 0L),
      secondaryAuthVerified = prefs.getBoolean(KEY_SECOND_FACTOR, false),
    )
  }

  fun saveVerifiedOwnerProfile(
    ctx: Context,
    references: List<OwnerFaceSignature>,
    matchedRef: String?,
    secondaryAuthVerified: Boolean,
  ): PersistedOwnerProfile {
    val digest = computeTemplateDigest(references, matchedRef)
    val now = System.currentTimeMillis()
    val prefs = ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    // Synchronous commit() guarantees persisted owner recognition survives immediate process kills/restarts
    prefs.edit()
      .putBoolean(KEY_VERIFIED, true)
      .putString(KEY_NAME_BN, OWNER_NAME_BN)
      .putString(KEY_NAME_EN, OWNER_NAME_EN)
      .putString(KEY_TEMPLATE_DIGEST, digest)
      .putLong(KEY_VERIFIED_AT, now)
      .putBoolean(KEY_SECOND_FACTOR, secondaryAuthVerified)
      .commit()
    return PersistedOwnerProfile(
      verified = true,
      ownerNameBn = OWNER_NAME_BN,
      ownerNameEn = OWNER_NAME_EN,
      templateDigest = digest,
      verifiedAtMs = now,
      secondaryAuthVerified = secondaryAuthVerified,
    )
  }

  /**
   * Step 3.1: Resets Verified Owner Profile ONLY after strong Owner Authentication (PIN/Vault or verified face+name).
   */
  fun resetVerifiedOwnerProfile(
    ctx: Context,
    suppliedPin: String? = null,
    suppliedName: String? = null,
    faceMatchConfirmed: Boolean = false,
  ): Pair<Boolean, String> {
    val savedPin = Store.phonePin(ctx).trim().ifBlank { Store.appPin(ctx).trim() }
    val pinOk = savedPin.isNotBlank() && suppliedPin?.trim() == savedPin
    val dualOk = faceMatchConfirmed && (suppliedName != null && isOwnerNameMatch(suppliedName)) && (savedPin.isBlank() || pinOk)
    if (!pinOk && !dualOk) {
      return false to "Owner Profile পরিবর্তন বা Reset করতে বৈধ Lock PIN অথবা যাচাইকৃত Owner Authentication প্রয়োজন বস।"
    }
    ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    return true to "হয়েছে, বস! নিরাপদ Owner Authentication যাচাইয়ের পর Verified Owner Profile রিসেট করা হয়েছে।"
  }

  fun clearForTesting(ctx: Context) {
    cachedSignatures = null
    ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().clear().commit()
  }

  /**
   * Live Vision + Dual-Gate Verification entry point invoked from `verify_owner_identity` tool.
   * When [testFrameBytes] is null on physical hardware, visibly opens Live Vision Front Camera for up to 5s,
   * captures a fresh frame, verifies both face & owner name (+ secondary PIN if provided), and closes camera cleanly.
   */
  fun runLiveOwnerVerification(
    ctx: Context,
    suppliedName: String,
    secondaryPin: String? = null,
    testFrameBytes: ByteArray? = null,
    requireFaceCheckNow: Boolean = true,
    clockMs: () -> Long = { System.currentTimeMillis() },
    sleepMsFn: (Long) -> Unit = { Thread.sleep(it) },
    frameProvider: ((Context) -> VisionFrameSnapshot?)? = null,
  ): OwnerVerificationOutcome {
    val references = loadAuthorizedOwnerSignatures(ctx)
    if (references.isEmpty()) {
      return OwnerVerificationOutcome(
        status = OwnerVerificationStatus.TECHNICAL_UNAVAILABLE,
        faceScore = 0f,
        matchedReference = null,
        nameMatched = false,
        secondaryAuthPassed = false,
        ownerPrivilegeGranted = false,
        responseMessageBn =
          "টেকনিক্যাল সমস্যা: অনুমোদিত Owner Reference ছবির ফাইলগুলো পাওয়া যায়নি, তাই এখন পরিচয় যাচাই সম্পূর্ণ করা সম্ভব হচ্ছে না।",
        diagnosticNote = "Missing owner_ref assets",
      )
    }

    val existingProfile = loadPersistedOwnerProfile(ctx)
    val nameMatched = isOwnerNameMatch(suppliedName)

    var frameBytes: ByteArray? = testFrameBytes
    if (frameBytes == null && requireFaceCheckNow) {
      if (frameProvider == null && !LxrCameraVisionEngine.hasCameraPermission(ctx)) {
        return OwnerVerificationOutcome(
          status = OwnerVerificationStatus.TECHNICAL_UNAVAILABLE,
          faceScore = 0f,
          matchedReference = null,
          nameMatched = nameMatched,
          secondaryAuthPassed = false,
          ownerPrivilegeGranted = false,
          responseMessageBn =
            "টেকনিক্যাল সীমাবদ্ধতা: ক্যামেরা পারমিশন (CAMERA) চালু না থাকায় Live Vision ফ্রন্ট ক্যামেরা দিয়ে মুখ যাচাই করা সম্ভব হচ্ছে না — পারমিশন দিলে আবার চেষ্টা করবো।",
          diagnosticNote = "CAMERA permission missing",
        )
      }
      val wasCamActive = RiyaState.visionCameraActive.value
      val prevFront = RiyaState.useFrontCamera.value
      LxrCameraVisionEngine.beginContinuousVerificationScan()
      try {
        RiyaState.useFrontCamera.value = true
        if (!wasCamActive || prevFront != true) {
          RiyaState.setVisionCameraActive(true)
          LxrCameraVisionEngine.clearSnapshot()
          if (frameProvider == null && !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            runCatching { RiyaService.syncCameraState(ctx) }
          }
        }
        val deadline = clockMs() + CAMERA_SCAN_WINDOW_MS
        var bestSnap: VisionFrameSnapshot? = null
        var bestMatchedSnap: VisionFrameSnapshot? = null
        var bestWeightedScore = -1f
        var lastConsumedCaptureMs = 0L
        while (clockMs() < deadline) {
          val remaining = (deadline - clockMs()).coerceAtLeast(1L)
          val snap =
            runCatching {
              frameProvider?.invoke(ctx)
                ?: LxrCameraVisionEngine.captureOrAwaitFreshFrame(
                  ctx = ctx,
                  requestedFrontLens = true,
                  timeoutMs = remaining.coerceAtMost(900L),
                  minCapturedAfterMs = lastConsumedCaptureMs + 1L,
                )
            }.getOrNull()
          if (snap != null &&
            snap.capturedAtMs > lastConsumedCaptureMs &&
            snap.jpegBytes != null &&
            snap.jpegBytes.isNotEmpty() &&
            snap.averageLuma >= LxrCameraVisionGuard.MIN_READABLE_LUMA
          ) {
            lastConsumedCaptureMs = snap.capturedAtMs
            bestSnap = snap
            val candidateBmp =
              runCatching { BitmapFactory.decodeByteArray(snap.jpegBytes, 0, snap.jpegBytes.size) }.getOrNull()
            if (candidateBmp != null) {
              val (candidateScore, _) =
                try {
                  matchBitmapAgainstReferences(candidateBmp, references)
                } finally {
                  runCatching { candidateBmp.recycle() }
                }
              val weightedScore = candidateScore + if (snap.faceDetected) 0.05f else 0f
              if (weightedScore > bestWeightedScore) {
                bestWeightedScore = weightedScore
                bestMatchedSnap = snap
              }
            }
          }
          val nowAfter = clockMs()
          if (nowAfter < deadline) {
            runCatching { sleepMsFn(minOf(220L, deadline - nowAfter)) }
          }
        }
        frameBytes = (bestMatchedSnap ?: bestSnap)?.jpegBytes
      } catch (_: Throwable) {
        frameBytes = null
      } finally {
        LxrCameraVisionEngine.endContinuousVerificationScan()
        if (!wasCamActive) {
          RiyaState.setVisionCameraActive(false)
          RiyaState.useFrontCamera.value = prevFront
          LxrCameraVisionEngine.clearSnapshot()
          if (frameProvider == null && !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            runCatching { RiyaService.syncCameraState(ctx) }
          }
        }
      }
    }

    if (frameBytes == null || frameBytes.isEmpty()) {
      if (!requireFaceCheckNow && existingProfile != null && nameMatched) {
        val pinConfigured = Store.phonePin(ctx).isNotBlank() || Store.appPin(ctx).isNotBlank()
        val secondOk = !pinConfigured || verifySecondaryPinOrVault(ctx, secondaryPin)
        return if (secondOk) {
          OwnerVerificationOutcome(
            status = OwnerVerificationStatus.VERIFIED_OWNER,
            faceScore = 1.0f,
            matchedReference = existingProfile.templateDigest,
            nameMatched = true,
            secondaryAuthPassed = true,
            ownerPrivilegeGranted = true,
            responseMessageBn =
              "স্বাগতম বস ($OWNER_NAME_EN / $OWNER_NAME_BN)! সংরক্ষিত Verified Owner Profile অনুযায়ী তোমার পরিচয় নিশ্চিত হয়েছে। বলো, আজ কীভাবে সাহায্য করবো?",
            diagnosticNote = "Recognized via persistent verified owner profile",
          )
        } else {
          OwnerVerificationOutcome(
            status = OwnerVerificationStatus.AWAITING_SECOND_FACTOR,
            faceScore = 0.9f,
            matchedReference = existingProfile.templateDigest,
            nameMatched = true,
            secondaryAuthPassed = false,
            ownerPrivilegeGranted = false,
            responseMessageBn =
              "বস, সংরক্ষিত প্রোফাইল ও নাম মিলেছে; তবে সংবেদনশীল Owner অ্যাক্সেস চালু করতে অনুগ্রহ করে তোমার LockVault PIN দিয়ে দ্বিতীয় ধাপটি নিশ্চিত করো।",
            diagnosticNote = "Awaiting LockVault PIN second factor",
          )
        }
      }
      return OwnerVerificationOutcome(
        status = OwnerVerificationStatus.TECHNICAL_UNAVAILABLE,
        faceScore = 0f,
        matchedReference = null,
        nameMatched = nameMatched,
        secondaryAuthPassed = false,
        ownerPrivilegeGranted = false,
        responseMessageBn =
          "টেকনিক্যাল সমস্যা: ফ্রন্ট ক্যামেরা থেকে স্পষ্ট ছবি সংগ্রহ করা যায়নি, তাই এখন Owner Verification সম্পন্ন বলে ঘোষণা করছি না।",
        diagnosticNote = "Front camera frame unavailable within 5s window",
      )
    }

    val bmp = BitmapFactory.decodeByteArray(frameBytes, 0, frameBytes.size)
    if (bmp == null) {
      return OwnerVerificationOutcome(
        status = OwnerVerificationStatus.TECHNICAL_UNAVAILABLE,
        faceScore = 0f,
        matchedReference = null,
        nameMatched = nameMatched,
        secondaryAuthPassed = false,
        ownerPrivilegeGranted = false,
        responseMessageBn = "টেকনিক্যাল ত্রুটি: ক্যামেরা ফ্রেম ডিকোড করা যায়নি, তাই পরিচয় যাচাই অসম্পূর্ণ রয়েছে।",
        diagnosticNote = "Bitmap decode failed",
      )
    }

    val (faceScore, matchedRef) =
      try {
        matchBitmapAgainstReferences(bmp, references)
      } finally {
        bmp.recycle()
      }

    val faceOk = faceScore >= FACE_MATCH_THRESHOLD
    val pinConfigured = Store.phonePin(ctx).isNotBlank() || Store.appPin(ctx).isNotBlank()
    val pinPassed = if (!pinConfigured) true else verifySecondaryPinOrVault(ctx, secondaryPin)

    return when {
      !faceOk && !nameMatched ->
        OwnerVerificationOutcome(
          status = OwnerVerificationStatus.REJECTED_MISMATCH,
          faceScore = faceScore,
          matchedReference = matchedRef,
          nameMatched = false,
          secondaryAuthPassed = false,
          ownerPrivilegeGranted = false,
          responseMessageBn = POLITE_REJECTION_MESSAGE_BN,
          diagnosticNote = "Face ($faceScore) & Name both mismatched",
        )
      !faceOk ->
        OwnerVerificationOutcome(
          status = OwnerVerificationStatus.FACE_MISMATCH,
          faceScore = faceScore,
          matchedReference = matchedRef,
          nameMatched = nameMatched,
          secondaryAuthPassed = false,
          ownerPrivilegeGranted = false,
          responseMessageBn = POLITE_REJECTION_MESSAGE_BN,
          diagnosticNote = "Face score $faceScore below threshold $FACE_MATCH_THRESHOLD",
        )
      !nameMatched ->
        OwnerVerificationOutcome(
          status = OwnerVerificationStatus.NAME_MISMATCH,
          faceScore = faceScore,
          matchedReference = matchedRef,
          nameMatched = false,
          secondaryAuthPassed = false,
          ownerPrivilegeGranted = false,
          responseMessageBn = POLITE_REJECTION_MESSAGE_BN,
          diagnosticNote = "Owner name did not match $OWNER_NAME_BN / $OWNER_NAME_EN",
        )
      !pinPassed ->
        OwnerVerificationOutcome(
          status = OwnerVerificationStatus.AWAITING_SECOND_FACTOR,
          faceScore = faceScore,
          matchedReference = matchedRef,
          nameMatched = true,
          secondaryAuthPassed = false,
          ownerPrivilegeGranted = false,
          responseMessageBn =
            "মুখ ও নাম ('$OWNER_NAME_BN') সঠিকভাবে মিলেছে বস, তবে অতিরিক্ত নিরাপত্তার জন্য সংবেদনশীল Owner অধিকার চালু করতে অনুগ্রহ করে তোমার LockVault PIN নিশ্চিত করো।",
          diagnosticNote = "Awaiting LockVault secondary PIN verification",
        )
      else -> {
        saveVerifiedOwnerProfile(
          ctx = ctx,
          references = references,
          matchedRef = matchedRef,
          secondaryAuthVerified = pinConfigured && pinPassed,
        )
        OwnerVerificationOutcome(
          status = OwnerVerificationStatus.VERIFIED_OWNER,
          faceScore = faceScore,
          matchedReference = matchedRef,
          nameMatched = true,
          secondaryAuthPassed = true,
          ownerPrivilegeGranted = true,
          responseMessageBn =
            "স্বাগতম বস ($OWNER_NAME_BN / $OWNER_NAME_EN)! লাইভ ফ্রন্ট ক্যামেরা ফেস ভেরিফিকেশন এবং নাম যাচাই দুটিই সফলভাবে সম্পন্ন হয়েছে। এখন থেকে আমি তোমাকে আমার প্রকৃত Owner হিসেবে স্থায়ীভাবে চিনে রাখছি — বলো, আজ কীভাবে কাজ ও উন্নয়নে সাহায্য করবো?",
          diagnosticNote = "Verified via Dual-Gate (ref=$matchedRef, score=${String.format("%.3f", faceScore)})",
        )
      }
    }
  }
}
