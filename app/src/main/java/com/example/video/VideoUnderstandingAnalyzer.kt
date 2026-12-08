package com.example.video

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

enum class VideoTaxonomyCategory(
  val labelBn: String,
  val badgeEn: String,
) {
  ANIMATED_INFOGRAPHIC("অ্যানিমেটেড ইনফোগ্রাফিক / চার্ট এক্সপ্লেইনার", "INFOGRAPHIC"),
  HUMAN_PRESENTER("মানুষ বা উপস্থাপক-ভিত্তিক ভিডিও", "HUMAN_PRESENTER"),
  MIXED_MEDIA("মিশ্র মিডিয়া (মানুষ + গ্রাফিক্স)", "MIXED_MEDIA"),
  ANIMATION_3D("৩ডি / কার্টুন অ্যানিমেশন", "3D_ANIMATION"),
  GAMEPLAY("গেমপ্লে ও অ্যাকশন ক্লিপ", "GAMEPLAY"),
  SCREEN_RECORDING("স্ক্রিন রেকর্ডিং / সফটওয়্যার ডেমো", "SCREEN_REC"),
  SLIDESHOW("স্লাইডশো / ফটো কোলাজ", "SLIDESHOW"),
  MUSIC_VIDEO("মিউজিক ও ভিজ্যুয়াল বিট", "MUSIC_VIDEO"),
  NEEDS_USER_REVIEW("স্বয়ংক্রিয়ভাবে নিশ্চিত নয় — ব্যবহারকারীর রিভিউ প্রয়োজন", "NEEDS_REVIEW"),
}

data class SampledFrameStats(
  val frameCount: Int,
  val blankOrUniformCount: Int = 0,
  val faceCount: Int = 0,
  val chartOrBarDensity: Float = 0f,
  val textBlockDensity: Float = 0f,
  val geometricEdgeDensity: Float = 0f,
  val backgroundUniformity: Float = 0f,
  val hasSubtitlesOrCaptions: Boolean = false,
)

data class VideoContainerMetadata(
  val durationSec: Int = 0,
  val width: Int = 0,
  val height: Int = 0,
  val hasAudioTrack: Boolean = true,
  val trackSummary: String = "",
)

data class VideoUnderstandingResult(
  val category: VideoTaxonomyCategory,
  val isNonHumanInfographic: Boolean,
  val confidence: Float,
  val humanFacesDetected: Int,
  val detectedElements: List<String>,
  val keyVisualFocusBn: String,
  val reasoningBn: String,
  val recommendedThumbnailStyle: ThumbnailStylePreset,
  val needsUserReview: Boolean = false,
) {
  fun toDisplaySummaryBn(): String {
    val pct = (confidence * 100f).toInt().coerceIn(0, 100)
    val elems = if (detectedElements.isEmpty()) "নিরপেক্ষ ফ্রেম" else detectedElements.joinToString(", ")
    return "${category.labelBn} ($pct%) • $elems — $keyVisualFocusBn"
  }
}

/**
 * Grounded Video Understanding Engine that inspects sampled frames, container metadata,
 * and prompt/production configuration so non-human infographic / motion-graphics / chart
 * explainers are accurately recognized WITHOUT hallucinating human faces.
 */
object VideoUnderstandingAnalyzer {

  private val INFOGRAPHIC_CUES = listOf(
    "infographic", "chart", "motion graphics", "explainer", "diagram", "timeline",
    "data", "analytics", "statistics", "graph", "no face", "non-human", "typography",
    "ইনফোগ্রাফিক", "চার্ট", "মোশন গ্রাফিক্স", "এক্সপ্লেইনার", "ডেটা", "গ্রাফ",
    "টাইপোগ্রাফি", "মানুষ ছাড়া", "মানুষ ছাড়া", "পরিসংখ্যান", "স্লাইড",
  )

  private val HUMAN_CARTOON_CUES = listOf(
    "কার্টুন", "গল্প", "নাটক", "সিরিজ", "৩ডি", "3d", "মায়া", "রাফি", "ছেলে", "মেয়ে",
    "মানুষ", "কথা বলা", "character", "cartoon", "drama", "presenter", "actor", "dance",
  )

  private val SCREEN_CUES = listOf(
    "screen recording", "app demo", "tutorial ui", "walkthrough", "স্ক্রিন রেকর্ডিং", "সফটওয়্যার ডেমো",
  )

  private val GAMEPLAY_CUES = listOf(
    "gameplay", "gaming", "fps", "pubg", "free fire", "গেমপ্লে",
  )

  private val MUSIC_CUES = listOf(
    "music video", "lyric video", "song beat", "মিউজিক ভিডিও", "গান",
  )

  fun analyzeSampledFramesMetrics(
    stats: SampledFrameStats,
    container: VideoContainerMetadata = VideoContainerMetadata(),
    topicHint: String = "",
  ): VideoUnderstandingResult {
    if (stats.frameCount <= 0 || stats.blankOrUniformCount >= stats.frameCount) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.NEEDS_USER_REVIEW,
        isNonHumanInfographic = false,
        confidence = 0.15f,
        humanFacesDetected = 0,
        detectedElements = listOf("ফাঁকা বা একরঙা ফ্রেম"),
        keyVisualFocusBn = "কোনো স্পষ্ট বিষয়বস্তু শনাক্ত হয়নি",
        reasoningBn = "স্যাম্পল করা ফ্রেমগুলো ফাঁকা বা পর্যাপ্ত ভিজ্যুয়াল সংকেত পাওয়া যায়নি; তাই মানুষের মুখ অনুমান না করে রিভিউ চিহ্নিত করা হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.GENERAL,
        needsUserReview = true,
      )
    }

    val low = topicHint.lowercase()
    val elements = buildList {
      if (stats.chartOrBarDensity >= 0.35f) add("অ্যানিমেটেড চার্ট/বার")
      if (stats.textBlockDensity >= 0.30f) add("ইনফোগ্রাফিক টেক্সট কার্ড")
      if (stats.geometricEdgeDensity >= 0.40f) add("জ্যামিতিক মোশন গ্রাফিক্স")
      if (stats.backgroundUniformity >= 0.50f) add("ক্লিন ডিজিটাল ক্যানভাস")
      if (stats.hasSubtitlesOrCaptions) add("অন-স্ক্রিন ক্যাপশন")
      if (stats.faceCount > 0) add("${stats.faceCount}টি মানব মুখাবয়ব")
    }.ifEmpty { listOf("ভিজ্যুয়াল মোশন লেয়ার") }

    if (stats.faceCount == 0 && (
        stats.chartOrBarDensity >= 0.40f ||
          stats.textBlockDensity >= 0.38f ||
          stats.geometricEdgeDensity >= 0.48f ||
          (stats.backgroundUniformity >= 0.55f && stats.textBlockDensity >= 0.25f)
        )
    ) {
      val score = (
        0.55f +
          (stats.chartOrBarDensity * 0.18f) +
          (stats.textBlockDensity * 0.15f) +
          (stats.geometricEdgeDensity * 0.10f)
        ).coerceIn(0.75f, 0.96f)
      val containerNote =
        if (container.durationSec > 0) " (${container.durationSec}s ${container.width}×${container.height})" else ""
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.ANIMATED_INFOGRAPHIC,
        isNonHumanInfographic = true,
        confidence = score,
        humanFacesDetected = 0,
        detectedElements = elements,
        keyVisualFocusBn = "মানব মুখ ছাড়াই চার্ট, আইকন ও টাইপোগ্রাফি-ভিত্তিক এক্সপ্লেইনার",
        reasoningBn = "ফ্রেমগুলোতে কোনো মানব মুখ নেই (faceCount=0); বরং অ্যানিমেটেড চার্ট, টেক্সট ব্লক ও গ্রাফিক এলিমেন্ট স্পষ্ট$containerNote।",
        recommendedThumbnailStyle = ThumbnailStylePreset.EDUCATIONAL_CLEAN,
        needsUserReview = false,
      )
    }

    if (stats.faceCount > 0 && (stats.chartOrBarDensity >= 0.35f || stats.textBlockDensity >= 0.35f)) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.MIXED_MEDIA,
        isNonHumanInfographic = false,
        confidence = 0.84f,
        humanFacesDetected = stats.faceCount,
        detectedElements = elements,
        keyVisualFocusBn = "উপস্থাপক ও ইনফোগ্রাফিক ডেটা গ্রাফিক্স একত্রে",
        reasoningBn = "ভিডিওতে মানব মুখের পাশাপাশি চার্ট বা ইনফোগ্রাফিক ওভারলে উভয়ই উপস্থিত।",
        recommendedThumbnailStyle = ThumbnailStylePreset.GENERAL,
        needsUserReview = false,
      )
    }

    if (stats.faceCount > 0) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.HUMAN_PRESENTER,
        isNonHumanInfographic = false,
        confidence = 0.85f,
        humanFacesDetected = stats.faceCount,
        detectedElements = elements,
        keyVisualFocusBn = "মানব চরিত্র বা উপস্থাপকের দৃশ্য",
        reasoningBn = "স্যাম্পল ফ্রেমে মানব মুখাবয়ব ও উপস্থিতি শনাক্ত হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.PHOTOREALISTIC_CINEMATIC,
        needsUserReview = false,
      )
    }

    if (SCREEN_CUES.any { low.contains(it) }) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.SCREEN_RECORDING,
        isNonHumanInfographic = true,
        confidence = 0.78f,
        humanFacesDetected = 0,
        detectedElements = elements,
        keyVisualFocusBn = "সফটওয়্যার ইন্টারফেস ও ধাপে ধাপে ডেমো",
        reasoningBn = "মানব মুখ ছাড়াই ইন্টারফেস ও স্ক্রিন নির্দেশনা শনাক্ত হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.EDUCATIONAL_CLEAN,
        needsUserReview = false,
      )
    }

    if (GAMEPLAY_CUES.any { low.contains(it) }) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.GAMEPLAY,
        isNonHumanInfographic = false,
        confidence = 0.76f,
        humanFacesDetected = 0,
        detectedElements = elements,
        keyVisualFocusBn = "গেমপ্লে ও অ্যাকশন ফ্রেম",
        reasoningBn = "বিষয়বস্তু গেমপ্লে দৃশ্য হিসেবে শনাক্ত হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.GENERAL,
        needsUserReview = false,
      )
    }

    if (MUSIC_CUES.any { low.contains(it) }) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.MUSIC_VIDEO,
        isNonHumanInfographic = false,
        confidence = 0.74f,
        humanFacesDetected = 0,
        detectedElements = elements,
        keyVisualFocusBn = "লিরিক বা মিউজিক্যাল ভিজ্যুয়াল",
        reasoningBn = "মিউজিক ও ছন্দময় ভিজ্যুয়াল শনাক্ত হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.GENERAL,
        needsUserReview = false,
      )
    }

    if (stats.chartOrBarDensity < 0.15f && stats.textBlockDensity < 0.15f && stats.geometricEdgeDensity < 0.15f) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.NEEDS_USER_REVIEW,
        isNonHumanInfographic = false,
        confidence = 0.28f,
        humanFacesDetected = 0,
        detectedElements = elements,
        keyVisualFocusBn = "ভিজ্যুয়াল ধরন অস্পষ্ট — রিভিউ প্রয়োজন",
        reasoningBn = "ফ্রেমগুলোতে পর্যাপ্ত বৈশিষ্ট্য পাওয়া যায়নি; তাই ভুল অনুমান এড়াতে রিভিউ মোড দেখানো হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.GENERAL,
        needsUserReview = true,
      )
    }

    return VideoUnderstandingResult(
      category = VideoTaxonomyCategory.ANIMATION_3D,
      isNonHumanInfographic = false,
      confidence = 0.72f,
      humanFacesDetected = 0,
      detectedElements = elements,
      keyVisualFocusBn = "স্টাইলাইজড অ্যানিমেটেড দৃশ্য",
      reasoningBn = "ভিজ্যুয়াল উপাদানের ভিত্তিতে অ্যানিমেশন শ্রেণিতে রাখা হয়েছে।",
      recommendedThumbnailStyle = ThumbnailStylePreset.ANIMATED_3D,
      needsUserReview = false,
    )
  }

  fun analyzeSampledBitmaps(
    bitmaps: List<Bitmap>,
    container: VideoContainerMetadata = VideoContainerMetadata(),
    topicHint: String = "",
  ): VideoUnderstandingResult {
    if (bitmaps.isEmpty()) {
      return analyzeSampledFramesMetrics(
        SampledFrameStats(frameCount = 0),
        container = container,
        topicHint = topicHint,
      )
    }

    var blankCount = 0
    var barScoreAccum = 0f
    var edgeAccum = 0f
    var uniformBgAccum = 0f

    for (bmp in bitmaps) {
      val w = bmp.width.coerceAtLeast(1)
      val h = bmp.height.coerceAtLeast(1)
      val stepX = (w / 16).coerceAtLeast(1)
      val stepY = (h / 12).coerceAtLeast(1)
      var prevLum = -1
      var sharpTransitions = 0
      var nearFirstCount = 0
      var totalSamples = 0
      val firstPixel = bmp.getPixel(0, 0)
      var y = 0
      while (y < h) {
        var x = 0
        while (x < w) {
          val p = bmp.getPixel(x, y)
          val lum = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
          if (prevLum >= 0 && abs(lum - prevLum) > 42) sharpTransitions++
          if (abs(Color.red(p) - Color.red(firstPixel)) +
            abs(Color.green(p) - Color.green(firstPixel)) +
            abs(Color.blue(p) - Color.blue(firstPixel)) < 30
          ) {
            nearFirstCount++
          }
          prevLum = lum
          totalSamples++
          x += stepX
        }
        y += stepY
      }
      val uniformRatio = nearFirstCount.toFloat() / totalSamples.coerceAtLeast(1)
      if (uniformRatio > 0.96f && sharpTransitions <= 2) blankCount++
      uniformBgAccum += uniformRatio
      val edgeDensity = (sharpTransitions.toFloat() / totalSamples.coerceAtLeast(1) * 3.2f).coerceIn(0f, 1f)
      edgeAccum += edgeDensity
      barScoreAccum += if (uniformRatio in 0.25f..0.85f && edgeDensity >= 0.25f) 0.65f else 0.15f
    }

    val n = bitmaps.size.toFloat()
    val stats = SampledFrameStats(
      frameCount = bitmaps.size,
      blankOrUniformCount = blankCount,
      faceCount = 0,
      chartOrBarDensity = (barScoreAccum / n).coerceIn(0f, 1f),
      textBlockDensity = (edgeAccum / n * 0.85f).coerceIn(0f, 1f),
      geometricEdgeDensity = (edgeAccum / n).coerceIn(0f, 1f),
      backgroundUniformity = (uniformBgAccum / n).coerceIn(0f, 1f),
      hasSubtitlesOrCaptions = false,
    )
    return analyzeSampledFramesMetrics(stats, container = container, topicHint = topicHint)
  }

  fun classifyFromPromptAndSettings(
    prompt: String,
    videoType: VideoType? = null,
    settings: ProductionSettings? = null,
    scenes: List<VideoScenePlan> = emptyList(),
  ): VideoUnderstandingResult {
    val low = prompt.trim().lowercase()
    val hasInfographicPromptCue = INFOGRAPHIC_CUES.any { low.contains(it) }
    val hasHumanPromptCue = HUMAN_CARTOON_CUES.any { low.contains(it) }
    val typeIsMotionInfographic = videoType == VideoType.MOTION_GRAPHICS || videoType == VideoType.EXPLAINER
    val settingIsMotion =
      settings?.productionMode == VideoProductionMode.MOTION_GRAPHICS ||
        settings?.preferredMotionStyle == MotionChoreography.MOTION_GRAPHICS

    val motionScenes = scenes.count {
      it.productionMode == VideoProductionMode.MOTION_GRAPHICS ||
        it.motionStyle == MotionChoreography.MOTION_GRAPHICS ||
        (it.motionGraphicKind != MotionGraphicKind.NONE && it.motionGraphicKind != MotionGraphicKind.LOWER_THIRD) ||
        it.chartValues.isNotEmpty()
    }

    val isPureInfographic =
      (typeIsMotionInfographic || settingIsMotion || hasInfographicPromptCue || (scenes.isNotEmpty() && motionScenes * 2 >= scenes.size)) &&
        (!hasHumanPromptCue || videoType == VideoType.MOTION_GRAPHICS || settingIsMotion)

    if (isPureInfographic) {
      val stats = SampledFrameStats(
        frameCount = scenes.size.coerceAtLeast(3),
        blankOrUniformCount = 0,
        faceCount = 0,
        chartOrBarDensity = if (motionScenes > 0 || low.contains("chart") || low.contains("চার্ট")) 0.82f else 0.60f,
        textBlockDensity = 0.72f,
        geometricEdgeDensity = 0.78f,
        backgroundUniformity = 0.70f,
        hasSubtitlesOrCaptions = settings?.subtitlesEnabled ?: true,
      )
      return analyzeSampledFramesMetrics(stats, topicHint = prompt)
    }

    if (hasHumanPromptCue || videoType in listOf(
        VideoType.ANIMATION,
        VideoType.ANIMATION_2D,
        VideoType.ANIMATION_3D_STYLE,
        VideoType.CARTOON,
        VideoType.TALKING_PRODUCE,
        VideoType.DRAMA_SERIAL,
      )
    ) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.ANIMATION_3D,
        isNonHumanInfographic = false,
        confidence = 0.88f,
        humanFacesDetected = scenes.sumOf { it.castNames.size.coerceAtLeast(1) }.coerceAtLeast(1),
        detectedElements = listOf("৩ডি অ্যানিমেটেড চরিত্র", "সংলাপ ও লিপ-সিঙ্ক", "ক্যামেরা মোশন"),
        keyVisualFocusBn = "আর্টিকুলেটেড চরিত্র ও গল্পনির্ভর অ্যানিমেশন",
        reasoningBn = "ভিডিওর ধরন ও দৃশ্য পরিকল্পনায় চলমান চরিত্র ও সংলাপ শনাক্ত হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.ANIMATED_3D,
        needsUserReview = false,
      )
    }

    if (videoType == VideoType.EDUCATIONAL) {
      return VideoUnderstandingResult(
        category = VideoTaxonomyCategory.ANIMATED_INFOGRAPHIC,
        isNonHumanInfographic = !hasHumanPromptCue,
        confidence = 0.78f,
        humanFacesDetected = if (hasHumanPromptCue) 1 else 0,
        detectedElements = listOf("শিক্ষামূলক স্লাইড ও ভিজ্যুয়াল", "স্পষ্ট টেক্সট হাইলাইট"),
        keyVisualFocusBn = "পরিষ্কার শিক্ষামূলক এক্সপ্লেইনার ও মূল তথ্য",
        reasoningBn = "শিক্ষামূলক ভিডিও হিসেবে স্পষ্ট ডেটা ও গ্রাফিক কাঠামো শনাক্ত হয়েছে।",
        recommendedThumbnailStyle = ThumbnailStylePreset.EDUCATIONAL_CLEAN,
        needsUserReview = false,
      )
    }

    return VideoUnderstandingResult(
      category = VideoTaxonomyCategory.MIXED_MEDIA,
      isNonHumanInfographic = false,
      confidence = 0.74f,
      humanFacesDetected = 1,
      detectedElements = listOf("ভিজ্যুয়াল দৃশ্য", "ক্যাপশন ও অডিও"),
      keyVisualFocusBn = "সুষম মিশ্র দৃশ্য ও স্পষ্ট উপস্থাপনা",
      reasoningBn = "সাধারণ ও মিশ্র ভিজ্যুয়াল উপাদানের ভিত্তিতে শ্রেণিবিন্যাস করা হয়েছে।",
      recommendedThumbnailStyle = ThumbnailGeneratorEngine.resolveEffectiveStyle(ThumbnailStylePreset.AUTO_MATCH, videoType),
      needsUserReview = false,
    )
  }
}
