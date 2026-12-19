package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import com.example.ai.isAppCheckErrorMessage
import com.example.ai.verifyAppCheckTokenOnce
import com.example.service.LxrDownloadStorage
import com.example.service.LxrStorageCategory
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

enum class ThumbnailStylePreset(val labelBn: String, val badgeEn: String) {
  AUTO_MATCH("অটো স্টাইল ম্যাচ (ভিডিও অনুযায়ী)", "AUTO MATCH"),
  ANIMATED_3D("৩ডি অ্যানিমেশন থাম্বনেইল", "3D ANIMATED"),
  PHOTOREALISTIC_CINEMATIC("সিনেম্যাটিক / রিয়েলিস্টিক", "CINEMATIC"),
  EDUCATIONAL_CLEAN("শিক্ষামূলক / টিউটোরিয়াল", "EDUCATIONAL"),
  GENERAL("জেনারেল / হাই-ক্লিক YouTube", "YOUTUBE CTR"),
}

enum class ThumbnailEngineChoice(val labelBn: String) {
  LOCAL_STUDIO_COMPOSER("Local Studio Composer (1280×720 ফটো/সিন)"),
  FIREBASE_AI_IMAGEN("Firebase AI Logic (gemini-nano-banana-2.1)"),
}

enum class ThumbnailExportFormat(val ext: String, val label: String) {
  JPEG("jpg", "JPEG (<=2MB YouTube)"),
  PNG("png", "PNG (Lossless <=2MB)"),
}

data class ThumbnailConceptResult(
  val id: String,
  val conceptTag: String, // "A", "B", "C"
  val style: ThumbnailStylePreset,
  val headlineBn: String,
  val visualPrompt: String,
  val filePath: String,
  val width: Int,
  val height: Int,
  val fileSizeBytes: Long,
  val format: ThumbnailExportFormat,
  val engineUsedLabel: String,
  val youtubeCompliant: Boolean,
)

data class ThumbnailBatchOutcome(
  val succeeded: Boolean,
  val concepts: List<ThumbnailConceptResult>,
  val usedEngineLabel: String,
  val errorMessageBn: String? = null,
)

/**
 * Professional YouTube Thumbnail Generator (1280x720, 16:9, <= 2MB).
 * Supports both:
 * 1) Firebase AI Logic (gemini-nano-banana-2.1) — honest failure if FirebaseApp / Blaze is unconfigured,
 *    never silently spoofing AI images.
 * 2) Local Studio Composer — builds 3 distinct A/B/C focal layouts from user PickVisualMedia photo,
 *    video frame, or active 3D scene plan.
 */
object ThumbnailGeneratorEngine {

  const val THUMBNAIL_WIDTH = 1280
  const val THUMBNAIL_HEIGHT = 720
  const val MAX_YOUTUBE_BYTES = 2 * 1024 * 1024L

  fun resolveEffectiveStyle(
    requested: ThumbnailStylePreset,
    videoType: VideoType?,
  ): ThumbnailStylePreset {
    if (requested != ThumbnailStylePreset.AUTO_MATCH) return requested
    return when (videoType) {
      VideoType.ANIMATION,
      VideoType.ANIMATION_2D,
      VideoType.ANIMATION_3D_STYLE,
      VideoType.CARTOON,
      VideoType.TALKING_PRODUCE,
      VideoType.STORYTELLING,
      VideoType.DRAMA_SERIAL -> ThumbnailStylePreset.ANIMATED_3D
      VideoType.DOCUMENTARY,
      VideoType.CINEMATIC,
      VideoType.FASHION_360 -> ThumbnailStylePreset.PHOTOREALISTIC_CINEMATIC
      VideoType.EDUCATIONAL,
      VideoType.EXPLAINER,
      VideoType.MOTION_GRAPHICS -> ThumbnailStylePreset.EDUCATIONAL_CLEAN
      else -> ThumbnailStylePreset.GENERAL
    }
  }

  /**
   * Generates a crisp 3-6 word complementary Bengali hook that NEVER verbatim repeats the full title.
   */
  fun buildDistinctHookHeadlines(titleOrTopic: String, customHook: String): List<String> {
    val cleanTopic = titleOrTopic.trim().ifBlank { "নতুন চমকপ্রদ ভিডিও" }
    val cleanCustom = customHook.trim()
    val seedA = if (cleanCustom.isNotBlank()) {
      cleanCustom.split(Regex("\\s+")).take(5).joinToString(" ")
    } else if (cleanTopic.any { it in '\u0980'..'\u09FF' }) {
      val words = cleanTopic.split(Regex("[\\s:|।,]+")).filter { it.length >= 2 }
      when {
        words.any { it.contains("কার্টুন") || it.contains("গল্প") || it.contains("৩ডি") || it.contains("3D") } ->
          "৩ডি গল্পে বড় চমক!"
        words.any { it.contains("বিজ্ঞান") || it.contains("টিউটোরিয়াল") || it.contains("শিক্ষা") } ->
          "সহজ ভাষায় আসল রহস্য!"
        else -> "না দেখলেই মিস করবেন!"
      }
    } else {
      "BIGGEST REVEAL INSIDE!"
    }
    val seedB = if (cleanTopic.any { it in '\u0980'..'\u09FF' }) {
      "নতুন অধ্যায় • সম্পূর্ণ বাংলায়"
    } else {
      "PRO GUIDE STEP BY STEP"
    }
    val seedC = if (cleanTopic.any { it in '\u0980'..'\u09FF' }) {
      "বাস্তব পরিবর্তন দেখুন এখনই"
    } else {
      "REAL RESULTS BREAKDOWN"
    }
    return listOf(seedA, seedB, seedC).mapIndexed { idx, h ->
      if (h.equals(cleanTopic, ignoreCase = true)) {
        listOf("আসল চমক দেখুন!", "নতুন আপডেট ২০২৬", "সম্পূর্ণ নতুন অভিজ্ঞতা")[idx]
      } else h
    }
  }

  suspend fun generateThreeThumbnails(
    context: Context,
    topicOrTitle: String,
    customHookHeadline: String = "",
    stylePreset: ThumbnailStylePreset = ThumbnailStylePreset.AUTO_MATCH,
    engineChoice: ThumbnailEngineChoice = ThumbnailEngineChoice.LOCAL_STUDIO_COMPOSER,
    exportFormat: ThumbnailExportFormat = ThumbnailExportFormat.JPEG,
    videoType: VideoType? = null,
    activeScene: VideoScenePlan? = null,
    referencePhotoPath: String = "",
    referencePhotoUri: Uri? = null,
    videoMp4Path: String = "",
    nonHumanInfographicMode: Boolean = false,
  ): ThumbnailBatchOutcome = withContext(Dispatchers.IO) {
    val effectiveStyle = resolveEffectiveStyle(stylePreset, videoType)
    val hooks = buildDistinctHookHeadlines(topicOrTitle, customHookHeadline)
    val slug = LxrDownloadStorage.sanitizeSlug(topicOrTitle, "thumbnail")

    val userBitmap = loadReferenceOrVideoBitmap(context, referencePhotoPath, referencePhotoUri, videoMp4Path)

    if (engineChoice == ThumbnailEngineChoice.FIREBASE_AI_IMAGEN) {
      return@withContext try {
        val firebaseReady = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        if (!firebaseReady) {
          userBitmap?.recycle()
          return@withContext ThumbnailBatchOutcome(
            succeeded = false,
            concepts = emptyList(),
            usedEngineLabel = engineChoice.labelBn,
            errorMessageBn = "Firebase App Check / AI Logic কনফিগার নেই (google-services.json অনুপস্থিত — এটি YouTube চ্যানেল সংযোগ সমস্যা নয়)। 'লোকাল স্টুডিওতে বানান' ব্যবহার করো।",
          )
        }
        val appCheckDiag = verifyAppCheckTokenOnce(context)
        if (!appCheckDiag.isValid) {
          userBitmap?.recycle()
          return@withContext ThumbnailBatchOutcome(
            succeeded = false,
            concepts = emptyList(),
            usedEngineLabel = engineChoice.labelBn,
            errorMessageBn = appCheckDiag.userMessageBn.ifBlank {
              "Firebase App Check টোকেন যাচাই হয়নি (YouTube চ্যানেল সংযোগ সমস্যা নয়)। লোকাল স্টুডিও কম্পোজার ব্যবহার করো।"
            },
          )
        }
        val config = generationConfig {
          responseModalities = listOf(ResponseModality.IMAGE)
          imageConfig = ImageConfig.builder()
            .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
            .setImageSize(ImageSize.SIZE_1K)
            .build()
        }
        val model = Firebase.ai.generativeModel(
          modelName = "gemini-nano-banana-2.1",
          generationConfig = config,
        )
        val conceptTags = listOf("A", "B", "C")
        val concepts = mutableListOf<ThumbnailConceptResult>()
        for (idx in 0 until 3) {
          val prompt = buildThumbnailAiPrompt(
            topicOrTitle = topicOrTitle,
            style = effectiveStyle,
            hook = hooks[idx],
            conceptTag = conceptTags[idx],
            nonHumanInfographicMode = nonHumanInfographicMode,
          )
          val rawAiBmp = withTimeout(55_000L) {
            val resp = if (userBitmap != null) {
              model.generateContent(content { image(userBitmap); text(prompt) })
            } else {
              model.generateContent(prompt)
            }
            resp.candidates.firstOrNull()?.content?.parts
              ?.filterIsInstance<ImagePart>()?.firstOrNull()?.image
          } ?: throw IllegalStateException("Firebase AI ছবি রিটার্ন করেনি (Concept ${conceptTags[idx]})")

          val finalBmp = scaleToExact1280x720(rawAiBmp)
          if (finalBmp !== rawAiBmp) rawAiBmp.recycle()
          overlayThumbnailTypography(finalBmp, hooks[idx], effectiveStyle, conceptTags[idx], addBadge = false)
          val saved = exportThumbnailBitmap(context, finalBmp, slug, conceptTags[idx], exportFormat)
          finalBmp.recycle()
          concepts.add(
            ThumbnailConceptResult(
              id = "thumb_${slug}_${conceptTags[idx]}_${System.currentTimeMillis() % 10000}",
              conceptTag = conceptTags[idx],
              style = effectiveStyle,
              headlineBn = hooks[idx],
              visualPrompt = prompt,
              filePath = saved.absolutePath,
              width = THUMBNAIL_WIDTH,
              height = THUMBNAIL_HEIGHT,
              fileSizeBytes = saved.length(),
              format = exportFormat,
              engineUsedLabel = "Firebase AI (gemini-nano-banana-2.1)",
              youtubeCompliant = saved.length() <= MAX_YOUTUBE_BYTES,
            )
          )
        }
        userBitmap?.recycle()
        ThumbnailBatchOutcome(
          succeeded = true,
          concepts = concepts,
          usedEngineLabel = "Firebase AI (gemini-nano-banana-2.1)",
        )
      } catch (c: CancellationException) {
        userBitmap?.recycle()
        throw c
      } catch (t: Throwable) {
        userBitmap?.recycle()
        val msg = t.message.orEmpty()
        val friendly = if (isAppCheckErrorMessage(msg)) {
          "Firebase App Check ত্রুটি: $msg (YouTube চ্যানেল সংযোগ সমস্যা নয়)। 'লোকাল স্টুডিওতে বানান' চাপুন।"
        } else {
          "Firebase AI থাম্বনেইল ব্যর্থ: ${msg.ifBlank { "অজানা ত্রুটি" }}"
        }
        ThumbnailBatchOutcome(
          succeeded = false,
          concepts = emptyList(),
          usedEngineLabel = engineChoice.labelBn,
          errorMessageBn = friendly,
        )
      }
    }

    // Local Studio Composer (1280x720 high-craft composition from user image, video frame, infographic scene, or 3D scene)
    val conceptTags = listOf("A", "B", "C")
    val concepts = conceptTags.mapIndexed { idx, tag ->
      val promptDesc = buildThumbnailAiPrompt(
        topicOrTitle = topicOrTitle,
        style = effectiveStyle,
        hook = hooks[idx],
        conceptTag = tag,
        nonHumanInfographicMode = nonHumanInfographicMode,
      )
      val composed = composeLocalThumbnail1280x720(
        context = context,
        topicOrTitle = topicOrTitle,
        hookHeadline = hooks[idx],
        style = effectiveStyle,
        conceptTag = tag,
        userBitmap = userBitmap,
        activeScene = activeScene,
        nonHumanInfographicMode = nonHumanInfographicMode,
      )
      val saved = exportThumbnailBitmap(context, composed, slug, tag, exportFormat)
      composed.recycle()
      ThumbnailConceptResult(
        id = "thumb_${slug}_${tag}_${System.currentTimeMillis() % 10000}",
        conceptTag = tag,
        style = effectiveStyle,
        headlineBn = hooks[idx],
        visualPrompt = promptDesc,
        filePath = saved.absolutePath,
        width = THUMBNAIL_WIDTH,
        height = THUMBNAIL_HEIGHT,
        fileSizeBytes = saved.length(),
        format = exportFormat,
        engineUsedLabel = "Local Studio Composer (1280×720)",
        youtubeCompliant = saved.length() <= MAX_YOUTUBE_BYTES,
      )
    }
    userBitmap?.recycle()
    ThumbnailBatchOutcome(
      succeeded = true,
      concepts = concepts,
      usedEngineLabel = "Local Studio Composer (1280×720)",
    )
  }

  fun buildThumbnailAiPrompt(
    topicOrTitle: String,
    style: ThumbnailStylePreset,
    hook: String,
    conceptTag: String,
    nonHumanInfographicMode: Boolean = false,
  ): String {
    val styleCue = if (nonHumanInfographicMode) {
      "Animated infographic & motion graphics visual: crisp geometric charts, glowing data bars, vector explainer icons, dark high-contrast grid backdrop, ZERO human faces or portraits"
    } else {
      when (style) {
        ThumbnailStylePreset.ANIMATED_3D -> "Pixar/Blender stylized 3D animated characters, expressive face, rim lighting, vibrant depth"
        ThumbnailStylePreset.PHOTOREALISTIC_CINEMATIC -> "Ultra-sharp photorealistic DSLR editorial shot, dramatic key light, shallow depth of field"
        ThumbnailStylePreset.EDUCATIONAL_CLEAN -> "Clean studio contrast backdrop, clear infographic focal point, crisp visual hierarchy"
        else -> "High-CTR YouTube hero composition, strong subject separation, bold warm-vs-cool contrast"
      }
    }
    val layoutCue = when (conceptTag) {
      "A" -> if (nonHumanInfographicMode) "Animated bar/metric card on right 48%, strong typography negative space on left" else "Hero subject large on right 45%, strong typography negative space on left"
      "B" -> if (nonHumanInfographicMode) "Centered glowing orbital diagram & milestone chart with split accent backdrop" else "Centered dramatic close-up with radial spotlight and split accent backdrop"
      else -> "Dynamic diagonal motion framing, secondary chart/diagram callout, clean corner contrast"
    }
    return "YouTube 16:9 thumbnail for '$topicOrTitle'. Style: $styleCue. Layout: $layoutCue. Focal text hook: '$hook'. No clutter, no watermarks."
  }

  private fun loadReferenceOrVideoBitmap(
    context: Context,
    photoPath: String,
    photoUri: Uri?,
    videoMp4Path: String,
  ): Bitmap? {
    if (photoPath.isNotBlank() && File(photoPath).exists()) {
      runCatching { BitmapFactory.decodeFile(photoPath) }.getOrNull()?.let { return it }
    }
    if (photoUri != null) {
      runCatching {
        context.contentResolver.openInputStream(photoUri)?.use { BitmapFactory.decodeStream(it) }
      }.getOrNull()?.let { return it }
    }
    if (videoMp4Path.isNotBlank() && File(videoMp4Path).exists()) {
      StudioMediaLibrary.extractVideoFrameAtTime(videoMp4Path, 1_500_000L, maxDim = 1280)?.let { return it }
    }
    return null
  }

  private fun scaleToExact1280x720(src: Bitmap): Bitmap {
    if (src.width == THUMBNAIL_WIDTH && src.height == THUMBNAIL_HEIGHT) return src
    return Bitmap.createScaledBitmap(src, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT, true)
  }

  fun composeLocalThumbnail1280x720(
    context: Context,
    topicOrTitle: String,
    hookHeadline: String,
    style: ThumbnailStylePreset,
    conceptTag: String,
    userBitmap: Bitmap? = null,
    activeScene: VideoScenePlan? = null,
    nonHumanInfographicMode: Boolean = false,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // 1. Style & Concept distinct backdrop palette
    val (bgTop, bgBot, accentHex) = when (conceptTag) {
      "A" -> when (style) {
        ThumbnailStylePreset.ANIMATED_3D -> Triple(Color.rgb(18, 28, 78), Color.rgb(6, 12, 34), Color.rgb(250, 204, 21))
        ThumbnailStylePreset.EDUCATIONAL_CLEAN -> Triple(Color.rgb(12, 58, 74), Color.rgb(8, 22, 38), Color.rgb(34, 211, 238))
        else -> Triple(Color.rgb(28, 18, 48), Color.rgb(8, 10, 22), Color.rgb(249, 115, 22))
      }
      "B" -> Triple(Color.rgb(58, 12, 52), Color.rgb(10, 14, 34), Color.rgb(52, 211, 153))
      else -> Triple(Color.rgb(15, 38, 84), Color.rgb(6, 12, 26), Color.rgb(244, 63, 94))
    }

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = LinearGradient(0f, 0f, THUMBNAIL_WIDTH.toFloat(), THUMBNAIL_HEIGHT.toFloat(), bgTop, bgBot, Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, THUMBNAIL_WIDTH.toFloat(), THUMBNAIL_HEIGHT.toFloat(), bgPaint)

    // 2. Subject visual: user reference, non-human infographic graphics, OR active 3D scene
    val subjectX = when (conceptTag) {
      "A" -> THUMBNAIL_WIDTH * 0.67f
      "B" -> THUMBNAIL_WIDTH * 0.50f
      else -> THUMBNAIL_WIDTH * 0.72f
    }
    if (userBitmap != null) {
      val destRect = when (conceptTag) {
        "A" -> RectF(THUMBNAIL_WIDTH * 0.44f, 40f, THUMBNAIL_WIDTH - 32f, THUMBNAIL_HEIGHT - 40f)
        "B" -> RectF(0f, 0f, THUMBNAIL_WIDTH.toFloat(), THUMBNAIL_HEIGHT.toFloat())
        else -> RectF(THUMBNAIL_WIDTH * 0.48f, 0f, THUMBNAIL_WIDTH.toFloat(), THUMBNAIL_HEIGHT.toFloat())
      }
      canvas.save()
      if (conceptTag == "A") {
        val clip = Path().apply { addRoundRect(destRect, 34f, 34f, Path.Direction.CW) }
        canvas.clipPath(clip)
      }
      val srcRatio = userBitmap.width.toFloat() / userBitmap.height.coerceAtLeast(1)
      val dstRatio = destRect.width() / destRect.height().coerceAtLeast(1f)
      val srcRect = if (srcRatio > dstRatio) {
        val targetW = (userBitmap.height * dstRatio).toInt()
        val left = ((userBitmap.width - targetW) / 2).coerceAtLeast(0)
        Rect(left, 0, left + targetW, userBitmap.height)
      } else {
        val targetH = (userBitmap.width / dstRatio).toInt()
        val top = ((userBitmap.height - targetH) / 2).coerceAtLeast(0)
        Rect(0, top, userBitmap.width, top + targetH)
      }
      canvas.drawBitmap(userBitmap, srcRect, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
      canvas.restore()
    } else if (nonHumanInfographicMode) {
      val graphicKind = when (conceptTag) {
        "A" -> MotionGraphicKind.ANIMATED_CHART
        "B" -> MotionGraphicKind.INFOGRAPHIC_STEPS
        else -> MotionGraphicKind.ANIMATED_MAP_TIMELINE
      }
      val infoScene = (activeScene ?: VideoScenePlan(
        index = 1,
        title = topicOrTitle,
        narrationText = hookHeadline,
        dialogueLine = "",
        characterName = "",
        voiceId = "Iapetus",
        emotionalTone = "Clear",
        visualPrompt = topicOrTitle,
        themeKeyword = "infographic",
        visualSource = VisualSourceKind.IMAGE_TO_VIDEO_MOTION,
        effectTag = "Infographic Hero",
        overlayHeadline = topicOrTitle.take(28),
        durationSec = 4f,
      )).copy(
        overlayHeadline = topicOrTitle.take(28),
        productionMode = VideoProductionMode.MOTION_GRAPHICS,
        motionStyle = MotionChoreography.MOTION_GRAPHICS,
        motionGraphicKind = graphicKind,
        castNames = emptyList(),
      )
      canvas.save()
      if (conceptTag == "A" || conceptTag == "C") {
        canvas.translate(THUMBNAIL_WIDTH * 0.14f, 0f)
      }
      MotionGraphicsRenderer.drawMotionGraphicsLayer(
        canvas = canvas,
        scene = infoScene,
        w = THUMBNAIL_WIDTH.toFloat(),
        h = THUMBNAIL_HEIGHT.toFloat(),
        scale = 1.0f,
        phase = if (conceptTag == "B") 0.65f else if (conceptTag == "C") 0.80f else 0.55f,
        globalTimeSec = 2.4f,
        mouthOpen = 0.45f,
      )
      canvas.restore()
    } else {
      val scene = activeScene ?: VideoScenePlan(
        index = 1,
        title = topicOrTitle,
        narrationText = hookHeadline,
        dialogueLine = "",
        characterName = "মায়া",
        voiceId = "Aoede",
        emotionalTone = "Excited",
        visualPrompt = topicOrTitle,
        themeKeyword = "general",
        visualSource = VisualSourceKind.DEPTH_3D_STYLE,
        effectTag = "Thumbnail Hero",
        overlayHeadline = "",
        durationSec = 4f,
        motionStyle = if (conceptTag == "C") MotionChoreography.JUMPING else MotionChoreography.HAND_WAVE_GESTURE,
        environment = when (conceptTag) {
          "A" -> EnvironmentSetting.PARK_GARDEN
          "B" -> EnvironmentSetting.CONCERT_STAGE
          else -> EnvironmentSetting.CLASSROOM
        },
        cameraShot = CameraShotType.CLOSE_UP,
        castNames = listOf("মায়া", "রাফি"),
        castPrimaryColors = listOf(0xFF00E5FF, 0xFFFFB300),
        castHairColors = listOf(0xFF1E293B, 0xFF334155),
        castAgeGroups = listOf(CharacterAgeGroup.YOUNG_ADULT, CharacterAgeGroup.TEEN),
      )
      canvas.save()
      val clipLeft = if (conceptTag == "A") THUMBNAIL_WIDTH * 0.42f else if (conceptTag == "C") THUMBNAIL_WIDTH * 0.36f else 0f
      val heroBmp = VideoScriptAndMediaGenerator.renderSceneBitmap(
        scene = scene.copy(overlayHeadline = ""),
        width = THUMBNAIL_WIDTH,
        height = THUMBNAIL_HEIGHT,
        framePhase = if (conceptTag == "B") 0.52f else if (conceptTag == "C") 0.78f else 0.28f,
        showSubtitles = false,
        context = context,
        mouthOpen = 0.62f,
      )
      if (clipLeft > 0f) {
        canvas.clipRect(clipLeft, 0f, THUMBNAIL_WIDTH.toFloat(), THUMBNAIL_HEIGHT.toFloat())
      }
      canvas.drawBitmap(heroBmp, 0f, 0f, null)
      heroBmp.recycle()
      canvas.restore()
    }

    // 3. Dramatic radial glow & directional readability scrim
    val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = RadialGradient(
        subjectX,
        THUMBNAIL_HEIGHT * 0.44f,
        520f,
        Color.argb(95, Color.red(accentHex), Color.green(accentHex), Color.blue(accentHex)),
        Color.TRANSPARENT,
        Shader.TileMode.CLAMP,
      )
    }
    canvas.drawCircle(subjectX, THUMBNAIL_HEIGHT * 0.44f, 520f, glow)

    val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = if (conceptTag == "B") {
        LinearGradient(0f, THUMBNAIL_HEIGHT * 0.48f, 0f, THUMBNAIL_HEIGHT.toFloat(), Color.TRANSPARENT, Color.argb(225, 4, 8, 22), Shader.TileMode.CLAMP)
      } else {
        LinearGradient(0f, 0f, THUMBNAIL_WIDTH * 0.62f, 0f, Color.argb(235, 6, 10, 26), Color.TRANSPARENT, Shader.TileMode.CLAMP)
      }
    }
    canvas.drawRect(0f, 0f, THUMBNAIL_WIDTH.toFloat(), THUMBNAIL_HEIGHT.toFloat(), scrim)

    // 4. Clean accent framing edge & crisp high-contrast hook typography (3-6 words, zero clutter)
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.style = Paint.Style.STROKE
      strokeWidth = 8f
      color = accentHex
    }
    canvas.drawRect(14f, 14f, THUMBNAIL_WIDTH - 14f, THUMBNAIL_HEIGHT - 14f, borderPaint)

    overlayThumbnailTypography(bmp, hookHeadline, style, conceptTag, addBadge = true, accentColor = accentHex)
    return bmp
  }

  private fun overlayThumbnailTypography(
    bmp: Bitmap,
    headline: String,
    style: ThumbnailStylePreset,
    conceptTag: String,
    addBadge: Boolean,
    accentColor: Int = Color.rgb(250, 204, 21),
  ) {
    val canvas = Canvas(bmp)
    val words = headline.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val line1 = words.take(2).joinToString(" ")
    val line2 = words.drop(2).take(4).joinToString(" ")

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = if (conceptTag == "B") 78f else 84f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      setShadowLayer(12f, 3f, 5f, Color.BLACK)
    }
    val accentPaint = Paint(textPaint).apply {
      color = accentColor
      textSize = if (conceptTag == "B") 82f else 88f
    }

    val startX = if (conceptTag == "B") 72f else 64f
    val startY = if (conceptTag == "B") THUMBNAIL_HEIGHT - 165f else 260f

    if (addBadge) {
      val pillRect = RectF(startX, startY - 120f, startX + 240f, startY - 72f)
      canvas.drawRoundRect(pillRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor })
      val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 24f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      canvas.drawText(style.badgeEn, startX + 18f, startY - 88f, badgeText)
    }

    if (line1.isNotBlank()) canvas.drawText(line1, startX, startY, textPaint)
    if (line2.isNotBlank()) canvas.drawText(line2, startX, startY + 104f, accentPaint)
  }

  fun exportThumbnailBitmap(
    context: Context,
    bmp: Bitmap,
    projectSlug: String,
    conceptTag: String,
    format: ThumbnailExportFormat,
  ): File {
    val appDir = File(context.filesDir, "lxr_video_studio/thumbnails/$projectSlug").apply { mkdirs() }
    val outFile = File(appDir, "thumb_${conceptTag.lowercase()}_${System.currentTimeMillis() % 10000}.${format.ext}")

    if (format == ThumbnailExportFormat.PNG) {
      FileOutputStream(outFile).use { fos ->
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
      }
      // If PNG exceeds YouTube 2MB cap, automatically re-encode high-quality JPEG under 2MB
      if (outFile.length() > MAX_YOUTUBE_BYTES) {
        val jpgFallback = File(appDir, outFile.nameWithoutExtension + ".jpg")
        compressJpegUnderLimit(bmp, jpgFallback)
        outFile.delete()
        mirrorThumbnailPublic(context, jpgFallback, projectSlug)
        return jpgFallback
      }
    } else {
      compressJpegUnderLimit(bmp, outFile)
    }
    mirrorThumbnailPublic(context, outFile, projectSlug)
    return outFile
  }

  private fun compressJpegUnderLimit(bmp: Bitmap, target: File) {
    var quality = 94
    var bytes: ByteArray
    while (true) {
      val baos = ByteArrayOutputStream()
      bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
      bytes = baos.toByteArray()
      if (bytes.size <= MAX_YOUTUBE_BYTES || quality <= 60) break
      quality -= 6
    }
    FileOutputStream(target).use { it.write(bytes) }
  }

  private fun mirrorThumbnailPublic(context: Context, srcFile: File, projectSlug: String) {
    LxrDownloadStorage.copyFileDeliverable(
      context = context,
      srcFile = srcFile,
      category = LxrStorageCategory.THUMBNAILS,
      projectSlug = projectSlug,
      desiredFileName = srcFile.name,
    )
    runCatching {
      val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
      if (downloads != null) {
        val dir = File(downloads, "LXR-VideoStudio/Thumbnails/$projectSlug").apply { mkdirs() }
        srcFile.copyTo(File(dir, srcFile.name), overwrite = true)
      }
    }
  }
}
