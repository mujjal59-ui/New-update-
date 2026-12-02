package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.RiyaState
import com.example.data.ScreenLockType
import com.example.data.Store
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt
import org.json.JSONObject

enum class OwnerVerificationStatus {
  VERIFIED_OWNER,
  REJECTED_MISMATCH,
  NAME_REQUIRED,
  SECONDARY_AUTH_REQUIRED,
  TECHNICAL_UNAVAILABLE,
}

data class VerifiedOwnerProfile(
  val verified: Boolean,
  val ownerNameBn: String,
  val ownerNameEn: String,
  val templateDigest: String,
  val referenceCount: Int,
  val verifiedAtMs: Long,
  val recognitionMandatory: Boolean = true,
) {
  fun toJson(): JSONObject =
    JSONObject()
      .put("verified", verified)
      .put("ownerNameBn", ownerNameBn)
      .put("ownerNameEn", ownerNameEn)
      .put("templateDigest", templateDigest)
      .put("referenceCount", referenceCount)
      .put("verifiedAtMs", verifiedAtMs)
      .put("recognitionMandatory", recognitionMandatory)

  companion object {
    fun fromJson(obj: JSONObject?): VerifiedOwnerProfile? {
      if (obj == null) return null
      val verified = obj.optBoolean("verified", false)
      val digest = obj.optString("templateDigest").trim()
      if (!verified || digest.isBlank()) return null
      return VerifiedOwnerProfile(
        verified = true,
        ownerNameBn = obj.optString("ownerNameBn", LxrOwnerVerificationEngine.OWNER_NAME_BN),
        ownerNameEn = obj.optString("ownerNameEn", LxrOwnerVerificationEngine.OWNER_NAME_EN),
        templateDigest = digest,
        referenceCount = obj.optInt("referenceCount", 0),
        verifiedAtMs = obj.optLong("verifiedAtMs", 0L),
        recognitionMandatory = obj.optBoolean("recognitionMandatory", true),
      )
    }
  }
}

data class OwnerVerificationResult(
  val status: OwnerVerificationStatus,
  val faceVerified: Boolean,
  val nameVerified: Boolean,
  val secondaryAuthVerified: Boolean,
  val similarityScore: Float,
  val matchedReferenceAsset: String?,
  val ownerPrivilegeGranted: Boolean,
  val messageBn: String,
)

/**
 * Step 3 & Step 3.1 Private Owner Identification, Live Front-Camera Verification,
 * Dual Face + Name Validation, and Persistent Owner Recognition Retention.
 */
object LxrOwnerVerificationEngine {
  const val OWNER_NAME_BN = "মোঃ উজ্জ্বল হোসেন"
  const val OWNER_NAME_BN_ALT = "মোঃ উজ্জল হোসেন"
  const val OWNER_NAME_EN = "MD UJJAL HOSSAIN"

  const val OWNER_REF_ASSET_DIR = "owner_ref"
  private const val PREF_NAME = "lxr_ai_prefs"
  private const val KEY_OWNER_PROFILE = "lxr_verified_owner_profile_v1"

  const val POLITE_REJECTION_BN =
    "দুঃখিত, আপনার পরিচয়টি আমার নির্ধারিত Owner Verification তথ্যের সঙ্গে নিশ্চিতভাবে মেলেনি। তাই নিরাপত্তার স্বার্থে আপনাকে Owner হিসেবে নিশ্চিত করতে পারছি না। অনুগ্রহ করে বিষয়টি বুঝবেন। ধন্যবাদ।"

  const val FACE_MATCH_THRESHOLD = 0.62f

  private val VERBAL_CLAIM_PATTERNS =
    listOf(
      "আমি তোমার creator",
      "আমি তোমার সৃষ্টিকর্তা",
      "আমি তোমাকে তৈরি করেছি",
      "আমি তোমার owner",
      "আমি তোমার মালিক",
      "আমি তোমার নির্মাতা",
      "i am your creator",
      "i am your owner",
      "i created you",
      "i made you",
      "i own you",
    )

  data class ReferenceDescriptor(
    val assetName: String,
    val grid16: FloatArray,
    val centerCropGrid16: FloatArray,
  )

  fun containsVerbalOwnerClaim(utterance: String): Boolean {
    val clean = utterance.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    if (clean.isBlank()) return false
    return VERBAL_CLAIM_PATTERNS.any { clean.contains(it) }
  }

  fun matchesGenuineOwnerName(claimedName: String): Boolean {
    val norm = normalizeName(claimedName)
    if (norm.isBlank()) return false
    val allowed =
      setOf(
        normalizeName(OWNER_NAME_BN),
        normalizeName(OWNER_NAME_BN_ALT),
        "উজ্জ্বল হোসেন",
        "উজ্জল হোসেন",
        "md ujjal hossain",
        "mdujjalhossain",
        "ujjal hossain",
        "mohammad ujjal hossain",
        "md uzzal hossain",
        "mduzzalhossain",
        "uzzal hossain",
      )
    val compact = norm.replace(" ", "")
    return norm in allowed || compact in allowed.map { it.replace(" ", "") }
  }

  private fun normalizeName(raw: String): String =
    java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFC)
      .lowercase(Locale.ROOT)
      .replace(".", " ")
      .replace("-", " ")
      .replace("_", " ")
      .replace("মো:", "মোঃ")
      .replace(Regex("\\s+"), " ")
      .trim()

  fun listBundledOwnerReferenceAssets(ctx: Context): List<String> =
    runCatching {
      ctx.assets.list(OWNER_REF_ASSET_DIR)
        ?.filter { it.endsWith(".jpg", true) || it.endsWith(".jpeg", true) || it.endsWith(".png", true) }
        ?.sorted()
        .orEmpty()
    }.getOrDefault(emptyList())

  fun loadReferenceDescriptors(ctx: Context): List<ReferenceDescriptor> {
    val files = listBundledOwnerReferenceAssets(ctx)
    if (files.isEmpty()) return emptyList()
    val out = ArrayList<ReferenceDescriptor>(files.size)
    for (fileName in files) {
      runCatching {
        ctx.assets.open("$OWNER_REF_ASSET_DIR/$fileName").use { stream ->
          val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
          val bmp = BitmapFactory.decodeStream(stream, null, opts)
          if (bmp != null) {
            try {
              val fullGrid = extractNormalized16x16(bmp, centerFocus = false)
              val centerGrid = extractNormalized16x16(bmp, centerFocus = true)
              if (fullGrid != null && centerGrid != null) {
                out.add(ReferenceDescriptor(fileName, fullGrid, centerGrid))
              }
            } finally {
              if (!bmp.isRecycled) bmp.recycle()
            }
          }
        }
      }
    }
    return out
  }

  /**
   * Computes a normalized zero-mean unit-variance 16x16 luma grid descriptor for an image.
   * Safe against arbitrary aspect ratios and never retains raw pixels on disk.
   */
  fun extractNormalized16x16(bmp: Bitmap, centerFocus: Boolean): FloatArray? {
    val w = bmp.width
    val h = bmp.height
    if (w < 8 || h < 8) return null
    val cropX = if (centerFocus) (w * 0.18f).toInt() else 0
    val cropY = if (centerFocus) (h * 0.12f).toInt() else 0
    val cropW = (w - cropX * 2).coerceAtLeast(8)
    val cropH = (h - cropY * 2).coerceAtLeast(8)
    val cropped =
      if (centerFocus && cropW < w && cropH < h) {
        Bitmap.createBitmap(bmp, cropX, cropY, cropW, cropH)
      } else {
        bmp
      }
    val scaled = Bitmap.createScaledBitmap(cropped, 16, 16, true)
    return try {
      val vals = FloatArray(256)
      var sum = 0.0
      for (y in 0 until 16) {
        for (x in 0 until 16) {
          val px = scaled.getPixel(x, y)
          val r = (px ushr 16) and 0xFF
          val g = (px ushr 8) and 0xFF
          val b = px and 0xFF
          val luma = (0.299f * r + 0.587f * g + 0.114f * b)
          val idx = y * 16 + x
          vals[idx] = luma
          sum += luma
        }
      }
      val mean = (sum / 256.0).toFloat()
      var sqSum = 0.0
      for (i in vals.indices) {
        vals[i] = vals[i] - mean
        sqSum += vals[i] * vals[i]
      }
      val norm = sqrt(sqSum).toFloat()
      if (norm <= 1e-4f) return null
      for (i in vals.indices) vals[i] = vals[i] / norm
      vals
    } finally {
      if (!scaled.isRecycled && scaled !== cropped) scaled.recycle()
      if (!cropped.isRecycled && cropped !== bmp) cropped.recycle()
    }
  }

  fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
    if (a.size != b.size || a.isEmpty()) return 0f
    var dot = 0f
    for (i in a.indices) dot += a[i] * b[i]
    return dot.coerceIn(-1f, 1f)
  }

  fun buildTemplateDigest(descriptors: List<ReferenceDescriptor>): String {
    if (descriptors.isEmpty()) return ""
    val md = MessageDigest.getInstance("SHA-256")
    for (desc in descriptors) {
      md.update(desc.assetName.toByteArray(Charsets.UTF_8))
      for (v in desc.centerCropGrid16) {
        val q = (v * 1000f).toInt()
        md.update((q and 0xFF).toByte())
        md.update(((q ushr 8) and 0xFF).toByte())
      }
    }
    return md.digest().joinToString("") { "%02x".format(it) }.take(32)
  }

  fun loadVerifiedProfile(ctx: Context): VerifiedOwnerProfile? {
    val raw = ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_OWNER_PROFILE, null)
    if (raw.isNullOrBlank()) return null
    return runCatching { VerifiedOwnerProfile.fromJson(JSONObject(raw)) }.getOrNull()
  }

  fun isOwnerAlreadyVerifiedPersisted(ctx: Context): Boolean = loadVerifiedProfile(ctx)?.verified == true

  private fun saveVerifiedProfile(ctx: Context, profile: VerifiedOwnerProfile) {
    ctx.applicationContext
      .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_OWNER_PROFILE, profile.toJson().toString())
      .commit()
  }

  /**
   * Validates secondary credential against stored Lock Vault credentials when configured.
   */
  fun verifySecondaryCredential(ctx: Context, providedCredential: String?): Boolean {
    val appCtx = ctx.applicationContext
    if (!Store.hasAnyPhoneLockSaved(appCtx) && !Store.hasAnyAppLockSaved(appCtx)) {
      // If Boss has not configured LockVault PIN/Pattern, allow explicit confirmed secondary check only if non-blank passphrase matches owner
      return false
    }
    val cred = providedCredential?.trim().orEmpty()
    if (cred.isBlank()) return false
    val phoneType = Store.phoneLockType(appCtx)
    val phoneCred =
      when (phoneType) {
        ScreenLockType.PIN -> Store.phonePin(appCtx)
        ScreenLockType.PATTERN -> Store.phonePattern(appCtx)
        ScreenLockType.NONE -> ""
      }
    val appType = Store.appLockType(appCtx)
    val appCred =
      when (appType) {
        ScreenLockType.PIN -> Store.appPin(appCtx)
        ScreenLockType.PATTERN -> Store.appPattern(appCtx)
        ScreenLockType.NONE -> ""
      }
    return (phoneCred.isNotBlank() && cred == phoneCred) ||
      (appCred.isNotBlank() && cred == appCred)
  }

  /**
   * Resets or replaces stored Verified Owner Profile ONLY after strict Owner Authentication.
   */
  fun resetOwnerProfileWithAuth(ctx: Context, secondaryCredential: String): Pair<Boolean, String> {
    if (!isOwnerAlreadyVerifiedPersisted(ctx)) {
      return false to "এখনো কোনো Verified Owner Profile সংরক্ষিত নেই।"
    }
    if (!verifySecondaryCredential(ctx, secondaryCredential)) {
      return false to POLITE_REJECTION_BN
    }
    ctx.applicationContext
      .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_OWNER_PROFILE)
      .commit()
    return true to "অনুমোদিত Owner Authentication যাচাইয়ের পর Owner Profile রিসেট করা হয়েছে।"
  }

  /**
   * Pure evaluation helper usable in unit & Robolectric tests without physical Camera2 hardware.
   */
  fun evaluateVerificationSignals(
    ctx: Context,
    claimedName: String,
    faceSimilarityScore: Float?,
    faceVisibleInFrame: Boolean,
    matchedReferenceAsset: String?,
    technicalErrorReasonBn: String? = null,
    secondaryCredential: String? = null,
    requireSecondaryAuthForSensitivePrivilege: Boolean = false,
    referenceCountOverride: Int? = null,
    templateDigestOverride: String? = null,
  ): OwnerVerificationResult {
    if (!technicalErrorReasonBn.isNullOrBlank()) {
      return OwnerVerificationResult(
        status = OwnerVerificationStatus.TECHNICAL_UNAVAILABLE,
        faceVerified = false,
        nameVerified = false,
        secondaryAuthVerified = false,
        similarityScore = 0f,
        matchedReferenceAsset = null,
        ownerPrivilegeGranted = false,
        messageBn =
          "প্রযুক্তিগত সমস্যার কারণে এখনই Owner Verification সম্পন্ন করা যায়নি ($technicalErrorReasonBn)। নিরাপত্তার স্বার্থে অনুমান করে কাউকে Owner বা Non-Owner ঘোষণা করছি না।",
      )
    }

    val nameOk = matchesGenuineOwnerName(claimedName)
    if (claimedName.isBlank()) {
      return OwnerVerificationResult(
        status = OwnerVerificationStatus.NAME_REQUIRED,
        faceVerified = false,
        nameVerified = false,
        secondaryAuthVerified = false,
        similarityScore = faceSimilarityScore ?: 0f,
        matchedReferenceAsset = matchedReferenceAsset,
        ownerPrivilegeGranted = false,
        messageBn = "দ্বিতীয় যাচাইয়ের জন্য দয়া করে আপনার পূর্ণ নাম বলুন।",
      )
    }

    val score = faceSimilarityScore ?: 0f
    val faceOk = faceVisibleInFrame && score >= FACE_MATCH_THRESHOLD
    if (!faceOk || !nameOk) {
      return OwnerVerificationResult(
        status = OwnerVerificationStatus.REJECTED_MISMATCH,
        faceVerified = faceOk,
        nameVerified = nameOk,
        secondaryAuthVerified = false,
        similarityScore = score,
        matchedReferenceAsset = matchedReferenceAsset,
        ownerPrivilegeGranted = false,
        messageBn = POLITE_REJECTION_BN,
      )
    }

    val secAuthOk =
      if (requireSecondaryAuthForSensitivePrivilege) verifySecondaryCredential(ctx, secondaryCredential)
      else true
    if (requireSecondaryAuthForSensitivePrivilege && !secAuthOk) {
      return OwnerVerificationResult(
        status = OwnerVerificationStatus.SECONDARY_AUTH_REQUIRED,
        faceVerified = true,
        nameVerified = true,
        secondaryAuthVerified = false,
        similarityScore = score,
        matchedReferenceAsset = matchedReferenceAsset,
        ownerPrivilegeGranted = false,
        messageBn = "মুখ ও নাম যাচাই হয়েছে, তবে সংবেদনশীল Owner privilege চালুর আগে অনুমোদিত Lock Vault PIN/Pattern যাচাই প্রয়োজন।",
      )
    }

    val refAssets = listBundledOwnerReferenceAssets(ctx)
    val refCount = referenceCountOverride ?: refAssets.size
    val digest =
      templateDigestOverride?.takeIf { it.isNotBlank() }
        ?: loadReferenceDescriptors(ctx).let { buildTemplateDigest(it) }.ifBlank { "owner_ref_${refCount}_sha256" }

    val profile =
      VerifiedOwnerProfile(
        verified = true,
        ownerNameBn = OWNER_NAME_BN,
        ownerNameEn = OWNER_NAME_EN,
        templateDigest = digest,
        referenceCount = refCount,
        verifiedAtMs = System.currentTimeMillis(),
        recognitionMandatory = true,
      )
    saveVerifiedProfile(ctx, profile)

    return OwnerVerificationResult(
      status = OwnerVerificationStatus.VERIFIED_OWNER,
      faceVerified = true,
      nameVerified = true,
      secondaryAuthVerified = secAuthOk,
      similarityScore = score,
      matchedReferenceAsset = matchedReferenceAsset,
      ownerPrivilegeGranted = true,
      messageBn =
        "পরিচয় যাচাই সফল হয়েছে, বস ❤️ ($OWNER_NAME_BN / $OWNER_NAME_EN)। আমি তোমাকে আমার প্রকৃত Owner হিসেবে চিনে নিরাপদ Profile-এ সংরক্ষণ করেছি।",
    )
  }

  /**
   * Executes full live verification using bundled owner_ref images + visible Live Vision Front Camera.
   * Never opens camera covertly and always closes transient background camera right after verification.
   */
  fun verifyOwnerWithLiveFrontCamera(
    ctx: Context,
    claimedName: String,
    secondaryCredential: String? = null,
    requireSecondaryAuthForSensitivePrivilege: Boolean = false,
  ): OwnerVerificationResult {
    val appCtx = ctx.applicationContext
    val refs = loadReferenceDescriptors(appCtx)
    if (refs.isEmpty()) {
      return evaluateVerificationSignals(
        ctx = appCtx,
        claimedName = claimedName,
        faceSimilarityScore = null,
        faceVisibleInFrame = false,
        matchedReferenceAsset = null,
        technicalErrorReasonBn = "Owner Reference Image পাওয়া যায়নি",
      )
    }

    // Never accept claims when CAMERA permission is missing
    if (!LxrCameraVisionEngine.hasCameraPermission(appCtx)) {
      return evaluateVerificationSignals(
        ctx = appCtx,
        claimedName = claimedName,
        faceSimilarityScore = null,
        faceVisibleInFrame = false,
        matchedReferenceAsset = null,
        technicalErrorReasonBn = "CAMERA পারমিশন চালু নেই",
      )
    }

    val wasCameraActiveBefore = RiyaState.visionCameraActive.value
    val prevFrontLens = RiyaState.useFrontCamera.value
    return try {
      // Visible Front Camera indicator + fresh frame capture (never covert)
      val snap =
        LxrCameraVisionEngine.captureOrAwaitFreshFrame(
          ctx = appCtx,
          requestedFrontLens = true,
          timeoutMs = 2400L,
        )
      val ver = LxrCameraVisionGuard.evaluateFrameUsability(snap)
      val jpeg = snap?.jpegBytes
      if (!ver.hasFreshFrame || jpeg == null || jpeg.isEmpty()) {
        return evaluateVerificationSignals(
          ctx = appCtx,
          claimedName = claimedName,
          faceSimilarityScore = null,
          faceVisibleInFrame = false,
          matchedReferenceAsset = null,
          technicalErrorReasonBn = LxrCameraVisionEngine.lastErrorMessageBn() ?: ver.statusReasonBn,
        )
      }
      if (!ver.isReadableBrightness) {
        return evaluateVerificationSignals(
          ctx = appCtx,
          claimedName = claimedName,
          faceSimilarityScore = null,
          faceVisibleInFrame = false,
          matchedReferenceAsset = null,
          technicalErrorReasonBn = "ক্যামেরার আলো অত্যন্ত কম বা লেন্স ঢাকা (${ver.averageLuma}/255)",
        )
      }

      val liveBmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
      val liveCenter = liveBmp?.let {
        try {
          extractNormalized16x16(it, centerFocus = true) ?: extractNormalized16x16(it, centerFocus = false)
        } finally {
          if (!it.isRecycled) it.recycle()
        }
      }
      if (liveCenter == null) {
        return evaluateVerificationSignals(
          ctx = appCtx,
          claimedName = claimedName,
          faceSimilarityScore = null,
          faceVisibleInFrame = false,
          matchedReferenceAsset = null,
          technicalErrorReasonBn = "লাইভ ফ্রেম বিশ্লেষণ করা যায়নি",
        )
      }

      var bestScore = 0f
      var bestAsset: String? = null
      for (ref in refs) {
        val simCenter = cosineSimilarity(liveCenter, ref.centerCropGrid16)
        val simFull = cosineSimilarity(liveCenter, ref.grid16)
        val s = maxOf(simCenter, simFull * 0.94f)
        if (s > bestScore) {
          bestScore = s
          bestAsset = ref.assetName
        }
      }

      // Raw camera frames are never written to disk; snapshot memory cleaned when transient
      evaluateVerificationSignals(
        ctx = appCtx,
        claimedName = claimedName,
        faceSimilarityScore = bestScore,
        faceVisibleInFrame = ver.isFaceVisibleNow,
        matchedReferenceAsset = bestAsset,
        secondaryCredential = secondaryCredential,
        requireSecondaryAuthForSensitivePrivilege = requireSecondaryAuthForSensitivePrivilege,
        referenceCountOverride = refs.size,
        templateDigestOverride = buildTemplateDigest(refs),
      )
    } finally {
      if (!wasCameraActiveBefore) {
        RiyaState.setVisionCameraActive(false)
        RiyaState.useFrontCamera.value = prevFrontLens
        LxrCameraVisionEngine.clearSnapshot()
        LxrCameraVisionEngine.stopBackgroundCamera()
        runCatching { RiyaService.syncCameraState(appCtx) }
      } else {
        RiyaState.useFrontCamera.value = prevFrontLens
      }
    }
  }
}
