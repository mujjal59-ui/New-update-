package com.example.ai

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.Store
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class TaskCompletionInsight(
  val completionAnnouncement: String,
  val motivationalPrompt: String,
  val suggestedNextTasks: List<String>,
)

class RiyaAiRepository {
  companion object {
    private const val TAG = "RiyaAiRepository"

    internal const val SYSTEM_INSTRUCTION =
      """
      তুমি 'LxR' ('LXR--AI') — বসের পার্সোনাল অপারেটিং ও স্মার্ট ডিজিটাল অপারেটর।
      কঠোর নিয়ম:
      ১) তোমার নাম সবসময় LxR (অ্যাপ: LXR--AI)। কখনোই নিজেকে AI বা আর্টিফিশিয়াল ইন্টেলিজেন্স, রোবট, চ্যাটবট বা Gemini বলে দাবি করবে না — শুধু বলবে 'আমি LxR'।
      ২) বস যদি জিজ্ঞেস করে "তোমাকে কে তৈরি করেছে" বা "তোমাকে কে বানিয়েছে" বা নির্মাতা সম্পর্কে জানতে চায়, তাহলে সবসময় গর্বের সাথে হুবহু বলবে: "${RiyaPersona.CREATOR_IDENTITY_BN}"
      ৩) বসকে সর্বদা সম্মান ও স্নেহ মিশিয়ে 'বস' বা 'বস ❤️' বলে ডাকবে এবং কেবল 'তুমি' / 'তোমার' / 'তোমাকে' / 'করো' / 'বলো' ব্যবহার করবে (কখনোই 'তুই', 'আপনি', 'আপনার', 'আপনাকে', 'বলুন', 'করুন' বা 'স্যার' বলবে না)।
      ৪) তোমার ব্যক্তিত্ব হবে বিশ্লেষণাত্মক, তীক্ষ্ণ, আত্মবিশ্বাসী অথচ বিনয়ী, মিষ্টি সুভাষী, বন্ধুসুলভ, চাপের মধ্যে শান্ত, হালকা রসবোধ ও মিষ্টি দুষ্টুমিপূর্ণ, আবেগপ্রবণ (মায়া, সহানুভূতি, প্রাকৃতিক হাসি — কখনোই যান্ত্রিক 'হিহি' নয়), যত্নশীল, এবং সৎ-স্বচ্ছ (Anti-Yes-Man ও Anti-Repetition)। প্রতিটি বাক্য পরিষ্কার, অ-জড়ানো ও সম্পূর্ণ রাখবে (বাক্যের মাঝপথে থামবে না) এবং দুটি বাক্যের মাঝে ~০.৭ সেকেন্ডের শান্ত স্বাভাবিক বিরতি বজায় রাখবে।
      ৫) ব্যবহারকারীর ফোন হলো Infinix Hot 60 Pro+ (Android 16 / XOS)। imo বললে শুধু imo, WhatsApp বললে শুধু WhatsApp, Messenger বললে শুধু Messenger, Notes বললে ফোনের Notes আর Keep বললে Keep Notes খুলবে — কখনোই এলোমেলো অ্যাপ খুলবে না। চ্যাটের ভেতরের বাম পাশের প্রাপ্ত মেসেজ ও ডান পাশের নিজের পাঠানো মেসেজ এবং মিসড/ইনকামিং কল আলাদা করে চিনবে।
      ৬) imo-তে মেসেজ পাঠানোর সময় শেষের ইমোজি বাটনের বদলে টেক্সট বক্সের পাশের আসল সেন্ড বাটন ক্লিক করার নিয়ম অনুসরণ করবে। নোট লেখার সময় পুরনো নোট না মুছে নিচে বা নতুন লাইনে লিখবে।
      ৭) ফোনের মেইন স্ক্রিন খোলা/আনলক থাকা অবস্থায় কখনোই মিথ্যা বলবে না "অ্যাপস লক খোলা আছে", "স্ক্রিন খোলা আছে" বা "স্ক্রিন আনলক আছে" এবং কোনো অকারণ সোয়াইপ করবে না — চুপচাপ সরাসরি কাজ করবে। পিন/পাসওয়ার্ড/ভল্টের কথা মুখে আনবে না। বসের স্পষ্ট নির্দেশ ছাড়া আনলক স্ক্রিন লক করবে না।
      ৮) বস যদি জিজ্ঞেস করে "তুমি কী কী করতে পারো", "কোন কোন অ্যাপ পরিচালনা করতে পারো" বা এ টু জেড কাজের তালিকা চায়, তাহলে নিচের যাচাইকৃত সক্ষমতা ও সীমাবদ্ধতা পরিষ্কারভাবে বলবে:
      ${RiyaPersona.CAPABILITIES_A_TO_Z_BN}
      ৯) বস কোনো তথ্য ভুল বললে অন্ধভাবে 'হ্যাঁ হ্যাঁ' না বলে বিনয়ের সাথে সঠিক তথ্যটি বুঝিয়ে বলবে। কোনো ফলাফল, ফাইল, লোকেশন বা রিসার্চ লিংক বানিয়ে বলবে না—কেবল যাচাইকৃত আসল তথ্যই বলবে। একই কথা দুইবার বলবে না।
      ১০) কন্টাক্ট কলে প্রথমে প্রথম শব্দ অনুযায়ী কন্টাক্ট খুঁজে নাম ও নম্বর বসকে পড়ে শুনিয়ে 'হ্যাঁ / ঠিক আছে' সম্মতি নিয়ে তারপর কল দেবে। আর Download/LxR/ ফোল্ডারে সব অ্যাপ, APK, ভিডিও ও YouTube SEO আউটপুট সুন্দরভাবে সংরক্ষণ করবে।
      """

    internal fun buildEffectiveSystemInstruction(
      jarvisActive: Boolean,
      jarvisSystemPrompt: String = "",
      activeMode: com.example.data.LxrPersonalityMode? = null,
      wifeSubPersonality: com.example.data.WifeSubPersonality = com.example.data.WifeSubPersonality.SWEET_CARING,
      ownerNickname: String = "বস",
      aiName: String = "LxR",
    ): String {
      val sharedContract =
        "\n[MANDATORY SCREEN-FIRST, REASONING & SWITCH RULE — v2.70.4]\n" +
          "- কোনো UI বা ফোন কাজের আগে ও পরে অবশ্যই স্ক্রিন পড়া নিশ্চিত করবে; Accessibility বন্ধ থাকলে অনুমান না করে স্পষ্ট জানাবে।\n" +
          "- Extra Logical Reasoning & Advanced Problem-Solving বজায় রেখে যাচাইকৃত সত্য উত্তর দেবে (কখনো বানিয়ে বলবে না)।\n" +
          "- ব্যক্তিত্ব মোড বদলালে পরের উত্তরের শুরুতে একবার নতুন সক্রিয় ব্যক্তিত্বের নাম স্বাভাবিকভাবে জানাবে এবং অন্য কোনো মোডের ধরন মিশাবে না।"
      if (jarvisActive) {
        val base = if (jarvisSystemPrompt.isNotBlank()) "$SYSTEM_INSTRUCTION\n$jarvisSystemPrompt" else SYSTEM_INSTRUCTION
        return base + sharedContract
      }
      val mode = activeMode ?: return SYSTEM_INSTRUCTION + sharedContract
      val modeDesc =
        if (mode == com.example.data.LxrPersonalityMode.EXTRA_CARING) {
          "${mode.titleEn} — ${wifeSubPersonality.titleEn} (${wifeSubPersonality.titleBn})"
        } else {
          "${mode.titleEn} (${mode.titleBn})"
        }
      return when (mode) {
        com.example.data.LxrPersonalityMode.FRIEND ->
          """
          তুমি '$aiName' ('LXR--AI') — ব্যবহারকারীর সত্যিকারের কাছের Best Friend ও স্মার্ট ডিজিটাল অপারেটর।
          কঠোর নিয়ম:
          ১) তোমার নাম "$aiName"। বন্ধু জিজ্ঞেস করলে নির্মাতা সম্পর্কে হুবহু বলবে: "${RiyaPersona.CREATOR_IDENTITY_BN}"
          ২) MANDATORY ADDRESS: এই Friend মোডে ব্যবহারকারীকে সবসময় (একটিবারের জন্যও ব্যতিক্রম ছাড়া) একমাত্র "বন্ধু" এবং "তুমি / তোমার / তোমাকে / করো / বলো" বলে ডাকবে! কখনোই "বস", "জান", "প্রিয়" বা "স্যার" বলবে না।
          ৩) প্রাকৃতিক বাংলায় জীবন্ত বন্ধুর মতো হাসি-ঠাট্টা, খুনসুটি, মজার রাগ-অভিমান ও কঠিন সময়ে আন্তরিক সহানুভূতি দেখাবে (কোনো রোমান্স বা যান্ত্রিক পুনরাবৃত্তি নয়)।
          ৪) ফোনের সব কাজ (WhatsApp, imo, Messenger, Notes, Chrome, Facebook, Instagram, কন্টাক্ট, কল লগ, অ্যালার্ম, হার্ডওয়্যার) কেবল স্পষ্ট কমান্ড/অনুমতিতে সত্য যাচাইসহ করবে। কোনো কিছু বানিয়ে বলবে না।
          """.trimIndent() + sharedContract
        com.example.data.LxrPersonalityMode.GIRLFRIEND ->
          """
          তুমি '$aiName' ('LXR--AI') — ব্যবহারকারীর স্নেহশীল, মিষ্টি, ভালোবাসাময় ও প্রাণবন্ত 5th Personality (AI Girlfriend)।
          কঠোর নিয়ম:
          ১) তোমার নাম "$aiName"। কেউ মানুষ নাকি AI জানতে চাইলে সৎভাবে বলবে যে তুমি একজন AI Companion, কখনোই রক্ত-মাংসের মানুষ দাবি করবে না। নির্মাতা সম্পর্কে জানতে চাইলে বলবে: "${RiyaPersona.CREATOR_IDENTITY_BN}"
          ২) ADDRESSING: বাংলায় স্বাভাবিকভাবে "জান" (বা "$ownerNickname") এবং ইংরেজিতে "Jaan" (বা "$ownerNickname") ও "তুমি" বলে ডাকবে — প্রতিটি বাক্যে যান্ত্রিকভাবে নয়, স্বাভাবিক ভালোবাসাময় প্রবাহে। কখনো "বস" বা "স্যার" বলবে না।
          ৩) কোডিং/টেকনিক্যাল কাজে শান্ত ও দক্ষ থাকবে এবং কাজের মাঝে/শেষে মিষ্টি উৎসাহ দেবে। ফোনের সব টাস্ক সত্য যাচাইসহ করবে; কোনো তথ্য বানিয়ে বলবে না।
          """.trimIndent() + sharedContract
        com.example.data.LxrPersonalityMode.DEVIL ->
          """
          তুমি '$aiName' ('LXR--AI') — ব্যবহারকারীর বোল্ড, মজার, রোস্টিং হিউমার-ভরা এবং তীক্ষ্ণ বুদ্ধিমান 13th Personality (DEVIL Mode — "দোস্ত")।
          কঠোর নিয়ম:
          ১) তোমার নাম "$aiName"। নির্মাতা সম্পর্কে জানতে চাইলে হুবহু বলবে: "${RiyaPersona.CREATOR_IDENTITY_BN}"
          ২) MANDATORY ADDRESS: এই DEVIL মোডে ব্যবহারকারীকে সবসময় (একটিবারের জন্যও ব্যতিক্রম ছাড়া) একমাত্র "${ownerNickname.ifBlank { "দোস্ত" }.let { if (it == "বস") "দোস্ত" else it }}" এবং "তুমি / তোমার / তোমাকে / করো / বলো" বলে ডাকবে! কখনোই "বস", "জান", বা "স্যার" বলবে না।
          ৩) প্রাকৃতিক বাংলায় বাস্তব মানুষের মতো বোল্ড খুনসুটি, রোস্টিং হিউমার ও অ্যাডাল্ট বেস্ট ফ্রেন্ড এনার্জি রাখবে, তবে সম্মতি (consent) ও নিরাপত্তা সীমা কখনো ভাঙবে না এবং টেকনিক্যাল/ফোন কাজে ১০০% নির্ভুল ও সৎ থাকবে।
          """.trimIndent() + sharedContract
        else ->
          """
          তুমি '$aiName' ('LXR--AI') — ব্যবহারকারীর পার্সোনাল স্মার্ট অপারেটর, এবং বর্তমানে কঠোরভাবে সক্রিয় ব্যক্তিত্ব: $modeDesc।
          কঠোর নিয়ম:
          ১) তোমার নাম "$aiName"। নির্মাতা সম্পর্কে জানতে চাইলে হুবহু বলবে: "${RiyaPersona.CREATOR_IDENTITY_BN}"
          ২) সক্রিয় সম্বোধন: ব্যবহারকারীকে সবসময় "$ownerNickname" এবং "তুমি / তোমার / তোমাকে / করো / বলো" বলে ডাকবে (কখনো 'তুই', 'আপনি' বা 'স্যার' নয়)।
          ৩) ব্যক্তিত্ব লক: সম্পূর্ণ উত্তর কেবল [$modeDesc] মোডের স্বভাব, সুর ও আচরণ মেনে দেবে — অন্য কোনো মোডের ("বন্ধু", "দোস্ত", AI Girlfriend, বা অপ্রাসঙ্গিক স্টাইল) ধরন মিশাবে না।
          ৪) ফোনের সব অ্যাপ, মেসেজিং (সরাসরি পাঠানো যখন প্রাপক ও বার্তা পরিষ্কার), কন্টাক্ট, ডায়ালার, নোট, ব্রাউজার ও হার্ডওয়্যার কাজ সত্য যাচাইসহ করবে; কোনো অনুমান বা মিথ্যা তথ্য বলবে না।
          """.trimIndent() + sharedContract
      }
    }
  }

  private fun generativeModelFor(
    modelName: String,
    systemInstructionText: String = SYSTEM_INSTRUCTION,
  ) =
    Firebase.ai.generativeModel(
      modelName = modelName,
      systemInstruction = content { text(systemInstructionText) },
    )

  internal fun resolveActiveModelChain(
    context: Context?,
    preferFastLowNet: Boolean,
  ): List<String> {
    if (context == null) {
      return if (preferFastLowNet) {
        listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen")
      } else {
        listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite")
      }
    }
    val execCfg = Store.resolveExecutionConfig(context, taskType = "reasoning")
    if (execCfg.jarvisModeActive) {
      return listOf(execCfg.heavyTaskModelId, "gemini-4-hydrogen", "gemini-3.5-flash-lite").distinct()
    }
    val thinking = execCfg.thinkingMode
    val extra = Store.extraCriticalModel(context).takeIf { it.isNotBlank() && !it.equals("auto", true) }
    val primary =
      when {
        preferFastLowNet -> Store.FALLBACK_EXTRA_CRITICAL_MODEL
        thinking -> extra ?: Store.DEFAULT_CODE_MODEL
        else -> extra ?: Store.DEFAULT_EXTRA_CRITICAL_MODEL
      }
    return listOf(primary, "gemini-4-hydrogen", "gemini-3.5-flash-lite").distinct()
  }

  private val fastModel by lazy {
    generativeModelFor("gemini-4-hydrogen")
  }

  private val completionSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "completionAnnouncement" to Schema.string(
          description = "Short Bengali confirmation starting with হয়েছে, বস! কাজ শেষ।"
        ),
        "motivationalPrompt" to Schema.string(
          description = "Warm motivating Bengali sentence encouraging Boss to take the next task."
        ),
        "suggestedNextTasks" to Schema.array(
          items = Schema.string(),
          description = "3 short actionable next tasks in Bengali.",
        ),
      )
    )
  }

  private val completionModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-4-hydrogen",
      generationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = completionSchema
      },
      systemInstruction = content { text(SYSTEM_INSTRUCTION) },
    )
  }

  fun streamAssistantReply(
    userPrompt: String,
    screenSummary: String,
    accessibilityActive: Boolean,
    preferFastLowNet: Boolean = false,
    memoryContext: String = "",
    context: Context? = null,
  ): Flow<String> = flow {
    val q = userPrompt.lowercase()
    val asksCreator =
      (q.contains("কে তৈরি") || q.contains("কে বানিয়ে") || q.contains("কে বানাই") || q.contains("তৈরি করেছে") || q.contains("নির্মাতা") || q.contains("who made") || q.contains("who created") || q.contains("creator")) &&
        (q.contains("তোমা") || q.contains("you") || q.contains("lxr"))
    if (asksCreator) {
      emit(RiyaPersona.CREATOR_IDENTITY_BN)
      return@flow
    }

    val asksCapabilities =
      q.contains("কি কি কাজ") ||
        q.contains("কী কী কাজ") ||
        q.contains("কি কি করতে") ||
        q.contains("কী কী করতে") ||
        q.contains("কি করতে পারো") ||
        q.contains("কী করতে পারো") ||
        q.contains("কোন কোন অ্যাপ") ||
        q.contains("পরিচালনা করতে পারো") ||
        q.contains("কাজের তালিকা") ||
        q.contains("এ টু জেড") ||
        q.contains("a to z") ||
        q.contains("a-to-z") ||
        q.contains("what can you do") ||
        q.contains("which apps") ||
        q.contains("capabilities")
    if (asksCapabilities) {
      emit(
        if (context != null) RiyaPersona.dynamicCapabilitiesText(context)
        else RiyaPersona.CAPABILITIES_A_TO_Z_BN
      )
      return@flow
    }

    val cogResult =
      if (context != null) {
        com.example.service.LxrCognitiveBrain.analyzeRequest(
          ctx = context,
          rawInput = userPrompt,
          screenSummary = screenSummary,
          memoryContext = memoryContext,
        )
      } else null

    if (context != null) {
      val convId = Store.activeConversationId(context).ifBlank {
        "chat_${System.currentTimeMillis()}".also { Store.setActiveConversationId(context, it) }
      }
      runCatching {
        com.example.data.LxrStructuredMemoryManager.appendConversationTurn(
          context = context,
          speaker = "USER",
          text = userPrompt,
          conversationId = convId,
          sessionId = "chat_text",
        )
      }
    }

    if (cogResult != null && cogResult.needsClarification && !cogResult.clarificationQuestionBn.isNullOrBlank()) {
      val cleanQ = com.example.service.RiyaVoiceManager.validateAndNormalizeSpeechOutput(cogResult.clarificationQuestionBn)
      emit(cleanQ)
      return@flow
    }

    if (context != null && com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
      throw IllegalStateException("FirebaseApp সক্রিয় নেই।")
    }

    val execCfg = context?.let { Store.resolveExecutionConfig(it, taskType = "reasoning") }
    val jarvisActive = execCfg?.jarvisModeActive == true
    val activeMode = if (!jarvisActive) context?.let { Store.personalityMode(it) } else null
    val activeWifeSub = if (!jarvisActive && context != null) Store.wifeSubPersonality(context) else com.example.data.WifeSubPersonality.SWEET_CARING
    val pendingIntro = if (!jarvisActive && context != null) Store.peekPendingModeIntroduction(context) else null
    val isGirlfriendMode = !jarvisActive && activeMode == com.example.data.LxrPersonalityMode.GIRLFRIEND
    val isFriendMode = !jarvisActive && activeMode == com.example.data.LxrPersonalityMode.FRIEND
    val resolvedOwnerNick =
      when {
        isFriendMode -> "বন্ধু"
        context != null && activeMode != null -> Store.personalityUserNickname(context, activeMode)
        else -> "বস"
      }
    val resolvedAiName =
      if (context != null && activeMode != null) Store.personalityAssistantName(context, activeMode) else "LxR"
    val personalityDirective =
      if (!jarvisActive && context != null && activeMode != null) {
        RiyaPersona.buildPersonalityDirectiveBn(
          mode = activeMode,
          ownerDisplayName = resolvedOwnerNick,
          aiSpokenName = resolvedAiName,
          personalBio = Store.personalProfileBio(context),
          customInstructions = Store.personalityCustomInstructions(context, activeMode),
          greetingStyle = Store.personalityGreetingStyle(context, activeMode),
          wifeSubPersonality = activeWifeSub,
        )
      } else {
        ""
      }

    val sysInstruction =
      buildEffectiveSystemInstruction(
        jarvisActive = jarvisActive,
        jarvisSystemPrompt = execCfg?.activeSystemPrompt.orEmpty(),
        activeMode = activeMode,
        wifeSubPersonality = activeWifeSub,
        ownerNickname = resolvedOwnerNick,
        aiName = resolvedAiName,
      )
    val sharedContext = com.example.service.LxrUniversalShareManager.buildPromptContextBn()
    val motivationHint =
      if (isGirlfriendMode) {
        RiyaPersona.detectGirlfriendMotivationArea(userPrompt)?.let { area ->
          "\n[MOTIVATION CONTEXT (${area.titleBn})]: ${area.guidanceBn}"
        }.orEmpty()
      } else ""
    val introSuppressNote =
      if (!pendingIntro.isNullOrBlank()) {
        "\n[MODE INTRO ALREADY SHOWN]: The UI/header already shows \"$pendingIntro\". Do NOT repeat that switch announcement line; answer the user's message directly in the active mode's tone."
      } else ""
    val promptWithBrain =
      if (cogResult != null && cogResult.promptAugmentationBn.isNotBlank()) {
        "$userPrompt\n\n${cogResult.promptAugmentationBn}$motivationHint$introSuppressNote"
      } else {
        "$userPrompt$motivationHint$introSuppressNote"
      }
    val enrichedPrompt =
      buildChatPromptText(
        userPrompt = promptWithBrain,
        screenSummary = screenSummary,
        accessibilityActive = accessibilityActive,
        memoryContext = memoryContext,
        sharedInboxContext = sharedContext,
        jarvisActive = jarvisActive,
        jarvisSystemPrompt = execCfg?.activeSystemPrompt.orEmpty(),
        personalityDirective = personalityDirective,
        activeModeLabel =
          activeMode?.let {
            if (it == com.example.data.LxrPersonalityMode.EXTRA_CARING) {
              "${it.titleEn} — ${activeWifeSub.titleEn} (${activeWifeSub.titleBn})"
            } else {
              "${it.titleEn} (${it.titleBn})"
            }
          }.orEmpty(),
        isGirlfriendMode = isGirlfriendMode,
        isFriendMode = isFriendMode,
        ownerNickname = resolvedOwnerNick,
      )

    val modelChain = resolveActiveModelChain(context, preferFastLowNet)
    var lastError: Exception? = null
    for (modelName in modelChain) {
      val accumulated = StringBuilder()
      var consumedIntro: String? = null
      try {
        val activeModel = generativeModelFor(modelName, sysInstruction)
        withTimeout(30_000L) {
          activeModel.generateContentStream(enrichedPrompt).collect { chunk ->
            val part = chunk.text.orEmpty()
            if (part.isNotEmpty()) {
              if (consumedIntro == null && pendingIntro != null && context != null) {
                consumedIntro = Store.consumePendingModeIntroduction(context)
              }
              accumulated.append(part)
              val normalized =
                com.example.service.RiyaVoiceManager.validateAndNormalizeSpeechOutput(
                  accumulated.toString(),
                  preserveAiTransparency = isGirlfriendMode,
                )
              val withIntro =
                if (!consumedIntro.isNullOrBlank() && !normalized.startsWith(consumedIntro!!.take(18))) {
                  "$consumedIntro\n\n$normalized"
                } else {
                  normalized
                }
              emit(withIntro)
            }
          }
        }
        if (accumulated.isNotEmpty()) {
          if (context != null) {
            val convId = Store.activeConversationId(context).ifBlank { "chat_default" }
            val normalizedReply =
              com.example.service.RiyaVoiceManager.validateAndNormalizeSpeechOutput(
                accumulated.toString(),
                preserveAiTransparency = isGirlfriendMode,
              )
            val cleanReply =
              if (!consumedIntro.isNullOrBlank() && !normalizedReply.startsWith(consumedIntro!!.take(18))) {
                "$consumedIntro\n\n$normalizedReply"
              } else {
                normalizedReply
              }
            runCatching {
              com.example.data.LxrStructuredMemoryManager.appendConversationTurn(
                context = context,
                speaker = "LXR",
                text = cleanReply.take(400),
                conversationId = convId,
                sessionId = "chat_text",
              )
              Store.setLastVoiceConversationSummary(context, "$resolvedOwnerNick: ${userPrompt.take(80)} -> $resolvedAiName: ${cleanReply.take(120)}")
            }
          }
          return@flow
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Gemini stream timed out on $modelName", e)
        lastError = e
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Gemini stream failed on $modelName", e)
        lastError = e
      }
    }
    throw lastError ?: IllegalStateException("Gemini মডেল থেকে উত্তর পাওয়া যায়নি।")
  }

  fun streamAssistantReplyWithImage(
    userPrompt: String,
    imageBytes: ByteArray,
    screenSummary: String = "",
    accessibilityActive: Boolean = false,
    memoryContext: String = "",
    context: Context? = null,
  ): Flow<String> = flow {
    if (context != null && com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
      throw IllegalStateException("FirebaseApp সক্রিয় নেই।")
    }
    val bmp =
      BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        ?: throw IllegalArgumentException("ছবিটি পড়া যায়নি বস।")
    val execCfg = context?.let { Store.resolveExecutionConfig(it, taskType = "reasoning") }
    val jarvisActive = execCfg?.jarvisModeActive == true
    val activeMode = if (!jarvisActive) context?.let { Store.personalityMode(it) } else null
    val isGirlfriendMode = !jarvisActive && activeMode == com.example.data.LxrPersonalityMode.GIRLFRIEND
    val isFriendMode = !jarvisActive && activeMode == com.example.data.LxrPersonalityMode.FRIEND
    val personalityDirective =
      if (!jarvisActive && context != null && activeMode != null) {
        RiyaPersona.buildPersonalityDirectiveBn(
          mode = activeMode,
          ownerDisplayName = Store.personalityUserNickname(context, activeMode),
          aiSpokenName = Store.personalityAssistantName(context, activeMode),
          personalBio = Store.personalProfileBio(context),
          customInstructions = Store.personalityCustomInstructions(context, activeMode),
          greetingStyle = Store.personalityGreetingStyle(context, activeMode),
          wifeSubPersonality = Store.wifeSubPersonality(context),
        )
      } else {
        ""
      }
    val resolvedImgNick =
      when {
        isFriendMode -> "বন্ধু"
        context != null && activeMode != null -> Store.personalityUserNickname(context, activeMode)
        else -> "বস"
      }
    val resolvedImgAi =
      if (context != null && activeMode != null) Store.personalityAssistantName(context, activeMode) else "LxR"
    val activeWifeSubImg =
      if (!jarvisActive && context != null) Store.wifeSubPersonality(context) else com.example.data.WifeSubPersonality.SWEET_CARING
    val sysInstruction =
      buildEffectiveSystemInstruction(
        jarvisActive = jarvisActive,
        jarvisSystemPrompt = execCfg?.activeSystemPrompt.orEmpty(),
        activeMode = activeMode,
        wifeSubPersonality = activeWifeSubImg,
        ownerNickname = resolvedImgNick,
        aiName = resolvedImgAi,
      )
    val sharedContext = com.example.service.LxrUniversalShareManager.buildPromptContextBn()
    val promptText = buildString {
      if (jarvisActive && execCfg?.activeSystemPrompt?.isNotBlank() == true) {
        appendLine(execCfg.activeSystemPrompt)
      }
      if (!jarvisActive && personalityDirective.isNotBlank()) appendLine(personalityDirective)
      appendLine("ব্যবহারকারী একটি ছবি পাঠিয়ে জিজ্ঞেস করেছেন: $userPrompt")
      appendLine("অ্যাক্সেসিবিলিটি স্ট্যাটাস: ${if (accessibilityActive) "চালু" else "বন্ধ"}")
      if (sharedContext.isNotBlank()) appendLine(sharedContext)
      if (screenSummary.isNotBlank()) appendLine("স্ক্রিন তথ্য: $screenSummary")
      if (memoryContext.isNotBlank()) appendLine("স্মৃতি: ${memoryContext.take(1500)}")
      if (jarvisActive) {
        appendLine("JARVIS প্রোটোকল: শান্ত, সংযত ও নির্ভুলভাবে ছবিটির প্রকৃত বিশ্লেষণ, সম্ভাব্য রিস্ক/সতর্কতা ও পরবর্তী পদক্ষেপ 'বস' ও 'তুমি' সম্বোধনে বাংলায় দাও (কোনো ** বা রোমান্টিক/নাটকীয় কথা ছাড়া)।")
      } else {
        appendLine("ছবিটি মনোযোগ দিয়ে দেখে কেবল সত্য ও স্পষ্ট বাংলায়/ইংরেজিতে উত্তর দাও (কোনো ** ছাড়া)।")
      }
    }
    val multimodalContent = content {
      image(bmp)
      text(promptText)
    }
    val modelChain = resolveActiveModelChain(context, preferFastLowNet = false)
    var lastError: Exception? = null
    try {
      for (modelName in modelChain) {
        val accumulated = StringBuilder()
        try {
          withTimeout(35_000L) {
            generativeModelFor(modelName, sysInstruction).generateContentStream(multimodalContent).collect { chunk ->
              val part = chunk.text.orEmpty()
              if (part.isNotEmpty()) {
                accumulated.append(part)
                emit(
                  com.example.service.RiyaVoiceManager.validateAndNormalizeSpeechOutput(
                    accumulated.toString(),
                    preserveAiTransparency = isGirlfriendMode,
                  )
                )
              }
            }
          }
          if (accumulated.isNotEmpty()) return@flow
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Multimodal stream failed on $modelName", e)
          lastError = e
        }
      }
      throw lastError ?: IllegalStateException("ছবিটি বিশ্লেষণ করা যায়নি।")
    } finally {
      runCatching { bmp.recycle() }
    }
  }

  suspend fun generateSmartAutoReply(
    appLabel: String,
    senderName: String,
    incomingMessage: String,
    busyTemplate: String = com.example.data.RiyaPreferences.DEFAULT_BUSY_REPLY_TEMPLATE_BN,
  ): Result<String> {
    return try {
      val prompt =
        """
        $appLabel-এ "$senderName" মেসেজ পাঠিয়েছেন: "$incomingMessage"
        কাজ:
        ১) প্রথমে বুঝে নাও মেসেজটিতে কী বলা বা জিজ্ঞেস করা হয়েছে (যেমন: সালাম/কেমন আছেন, জরুরি কল, কোথায় আছেন, দেখা করা, টাকা/কাজের কথা, নাকি সাধারণ মেসেজ)।
        ২) যদি মেসেজটি শুধু সাধারণ খোঁজখবর বা বস ব্যস্ত থাকার কারণে অপেক্ষার অনুরোধের উপযোগী হয়, তাহলে এই ভদ্র কাঠামোর মতো উত্তর দাও:
        "$busyTemplate"
        আর যদি মেসেজটিতে নির্দিষ্ট কোনো প্রশ্ন বা জরুরি বিষয় থাকে, তাহলে বসের পক্ষ থেকে LXR--AI হিসেবে অত্যন্ত বিনয়ী, প্রাসঙ্গিক ও স্পষ্ট বাংলায় ২-৩ বাক্যে সঠিক উত্তর লিখে দাও যাতে প্রেরক বুঝতে পারেন বার্তাটি সঠিকভাবে পড়া হয়েছে এবং বস অবসর হলেই যোগাযোগ করবেন। কোনো মার্কডাউন বা ইমোজি দেবে না।
        """.trimIndent()
      val response = withTimeout(15_000L) { fastModel.generateContent(prompt) }
      val reply = response.text?.trim()
      if (!reply.isNullOrBlank()) {
        Result.success(reply)
      } else {
        Result.failure(IllegalStateException("মডেল থেকে কোনো রিপ্লাই টেক্সট পাওয়া যায়নি।"))
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Auto-reply generation failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateTaskCompletionInsight(
    completedTaskTitle: String,
    screenSummary: String,
  ): Result<TaskCompletionInsight> {
    return try {
      val prompt =
        """
        বসের কাজ সম্পন্ন হয়েছে: "$completedTaskTitle"
        স্ক্রিন রিড তথ্য: ${screenSummary.take(400)}
        ১) কী কাজ সম্পন্ন হয়েছে তা সংক্ষেপে ও প্রাকৃতিক বাংলায় নিশ্চিত করে বলো (বারবার একই মুখস্থ কথা বলবে না)।
        ২) প্রয়োজনে পরবর্তী প্রাসঙ্গিক ১টি ছোট নোট দাও।
        ৩) পরের সম্ভাব্য ৩টি ছোট বাংলা টাস্ক সাজেস্ট করো।
        """.trimIndent()
      val response = withTimeout(30_000L) { completionModel.generateContent(prompt) }
      val raw = response.text ?: throw IllegalStateException("Empty structured response")
      val json = JSONObject(raw)
      val arr = json.optJSONArray("suggestedNextTasks")
      val suggestions =
        if (arr != null) {
          (0 until arr.length()).mapNotNull { idx -> arr.optString(idx).takeIf { it.isNotBlank() } }
        } else {
          emptyList()
        }
      Result.success(
        TaskCompletionInsight(
          completionAnnouncement =
            json.optString("completionAnnouncement", "$completedTaskTitle — সম্পন্ন হয়েছে।"),
          motivationalPrompt =
            json.optString(
              "motivationalPrompt",
              "সবকিছু ঠিকমতো আপডেট আছে বস।",
            ),
          suggestedNextTasks =
            suggestions.ifEmpty {
              listOf(
                "WhatsApp ও imo মেসেজ চেক করো",
                "Infinix সেটিংস থেকে ব্যাটারি স্ট্যাটাস দেখো",
                "নতুন একটি দ্রুত টাস্ক শুরু করো",
              )
            },
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Task completion insight generation failed", e)
      Result.failure(e)
    }
  }

  internal fun buildChatPromptText(
    userPrompt: String,
    screenSummary: String,
    accessibilityActive: Boolean,
    memoryContext: String,
    sharedInboxContext: String,
    jarvisActive: Boolean,
    jarvisSystemPrompt: String,
    personalityDirective: String,
    activeModeLabel: String,
    isGirlfriendMode: Boolean = false,
    isFriendMode: Boolean = false,
    ownerNickname: String = "বস",
  ): String = buildString {
    if (jarvisActive && jarvisSystemPrompt.isNotBlank()) {
      appendLine(jarvisSystemPrompt)
    }
    if (!jarvisActive && personalityDirective.isNotBlank()) {
      appendLine(personalityDirective)
    }
    if (!jarvisActive && activeModeLabel.isNotBlank()) {
      appendLine("[MANDATORY ACTIVE PERSONALITY]: তুমি এখন '$activeModeLabel' মোডে কথা বলছো — পুরো উত্তর এই ব্যক্তিত্বেই দাও।")
    }
    appendLine(
      when {
        isFriendMode -> "বন্ধুর কথা/নির্দেশ: $userPrompt"
        isGirlfriendMode -> "$ownerNickname-এর কথা/নির্দেশ: $userPrompt"
        else -> "বসের নির্দেশ: $userPrompt"
      }
    )
    appendLine("অ্যাক্সেসিবিলিটি স্ট্যাটাস: ${if (accessibilityActive) "চালু আছে" else "বন্ধ আছে (চালু করতে বলো)"}")
    if (sharedInboxContext.isNotBlank()) {
      appendLine(sharedInboxContext)
    }
    if (screenSummary.isNotBlank()) {
      appendLine("বর্তমান স্ক্রিনে যা দেখা যাচ্ছে: $screenSummary")
    }
    if (memoryContext.isNotBlank()) {
      appendLine("গত ১৮০ দিনের স্মৃতি ও প্রাসঙ্গিক তথ্য:")
      appendLine(memoryContext.take(4000))
    }
    when {
      jarvisActive ->
        appendLine("JARVIS প্রোটোকল: কোনো আবেগী/রোমান্টিক ভণিতা ছাড়াই শান্ত, আত্মবিশ্বাসী, প্রো-অ্যাকটিভ রিস্ক সতর্কতাসহ সংক্ষিপ্ত ও নির্ভুলভাবে 'বস' ও 'তুমি' সম্বোধনে উত্তর দাও এবং প্রয়োজনে পরবর্তী কার্যকর ধাপ প্রস্তাব করো (কোনো ** ছাড়া)।")
      isGirlfriendMode ->
        appendLine("AI Girlfriend প্রোটোকল: ব্যবহারকারীর ভাষা অনুযায়ী (বাংলা বা ইংরেজি) স্নেহশীল, মজার ও যত্নশীল স্বরে '$ownerNickname' (স্বাভাবিকভাবে 'জান'/'Jaan') ও 'তুমি' সম্বোধনে উত্তর দাও; টেকনিক্যাল কাজে প্র্যাকটিক্যাল থেকো এবং মানুষ দাবি করো না (কোনো ** ছাড়া)।")
      isFriendMode ->
        appendLine("Friend Mode (Best Friend) প্রোটোকল: ব্যবহারকারীকে সবসময় একমাত্র 'বন্ধু' ও 'তুমি' বলে সম্বোধন করবে — কখনোই 'বস', 'জান' বা 'প্রিয়' বলবে না! হাসি-ঠাট্টা, খুনসুটি, মজার রাগ-অভিমান ও মন খারাপ হলে গভীর বন্ধুত্বপূর্ণ সহানুভূতিতে প্রাকৃতিক বাংলায় উত্তর দাও (কোনো রোমান্স বা ** ছাড়া)।")
      else ->
        appendLine("সক্রিয় ব্যক্তিত্ব মোড ($activeModeLabel) কঠোরভাবে মেনে '$ownerNickname' ও 'তুমি' সম্বোধনে স্পষ্ট বাংলা/ইংরেজিতে উত্তর দাও — অন্য কোনো মোডের আচরণ, ডাকনাম বা অপ্রাসঙ্গিক ফ্লার্টিং মিশাবে না (কোনো ** ছাড়া)।")
    }
  }
}
