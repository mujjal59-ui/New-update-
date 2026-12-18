package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.service.AgentTaskStatus
import com.example.service.ChannelAccessMode
import com.example.service.ChannelMonitorConfig
import com.example.service.GmailMessageDetail
import com.example.service.GmailMessageSummary
import com.example.service.GoogleAccessLaunchOutcome
import com.example.service.LxrGmailInboxEngine
import com.example.service.LxrYoutubeChannelEngine
import com.example.service.MasterAgentMissionReport
import com.example.service.MonitorMode
import com.example.service.MonitorRunState
import com.example.service.NextVideoPlanDraft
import com.example.service.OAuthTokenStore
import com.example.service.OwnerAnalyticsReport
import com.example.service.PublicChannelAnalysisResult
import com.example.service.UnifiedConnectionStatus
import com.example.service.VideoToSeoHandoff
import com.example.service.YouTubeMasterAgent
import com.example.video.ThumbnailBatchOutcome
import com.example.video.ThumbnailConceptResult
import com.example.video.ThumbnailEngineChoice
import com.example.video.ThumbnailExportFormat
import com.example.video.ThumbnailGeneratorEngine
import com.example.video.ThumbnailStylePreset
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private tailrec fun Context.findHostActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
  }

internal fun decodeSampledThumbnail(filePath: String, maxDim: Int = 640): android.graphics.Bitmap? =
  runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(filePath, opts)
    var sampleSize = 1
    while ((opts.outWidth / sampleSize) > maxDim || (opts.outHeight / sampleSize) > maxDim) {
      sampleSize *= 2
    }
    BitmapFactory.Options().apply { inSampleSize = sampleSize.coerceAtLeast(1) }
      .let { decodeOpts -> BitmapFactory.decodeFile(filePath, decodeOpts) }
  }.getOrNull()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThumbnailsStudioTabContent(
  handoff: VideoToSeoHandoff?,
) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()

  var topic by remember { mutableStateOf(handoff?.projectTitle ?: "") }
  var customHook by remember { mutableStateOf("") }
  var selectedStyle by remember { mutableStateOf(ThumbnailStylePreset.AUTO_MATCH) }
  var selectedEngine by remember { mutableStateOf(ThumbnailEngineChoice.LOCAL_STUDIO_COMPOSER) }
  var selectedFormat by remember { mutableStateOf(ThumbnailExportFormat.JPEG) }
  var refPhotoUri by remember { mutableStateOf<Uri?>(null) }
  var loading by remember { mutableStateOf(false) }
  var batchResult by remember { mutableStateOf<ThumbnailBatchOutcome?>(null) }

  LaunchedEffect(handoff?.projectTitle) {
    if (topic.isBlank() && !handoff?.projectTitle.isNullOrBlank()) {
      topic = handoff!!.projectTitle
    }
  }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      refPhotoUri = uri
      Toast.makeText(ctx, "রেফারেন্স ছবি যুক্ত হয়েছে ✓", Toast.LENGTH_SHORT).show()
    }
  }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LXR_FROST_NAVY,
    unfocusedTextColor = LXR_FROST_NAVY,
    focusedContainerColor = LXR_FROST_WHITE,
    unfocusedContainerColor = LXR_FROST_WHITE.copy(alpha = 0.85f),
    focusedBorderColor = LXR_GLOW_BLUE,
    unfocusedBorderColor = LXR_FROST_BLUE,
    focusedLabelColor = LXR_FROST_ACCENT_TEXT,
    unfocusedLabelColor = LXR_FROST_SUBTEXT,
    cursorColor = LXR_GLOW_BLUE,
  )

  fun runGenerateThumbnails() {
    val cleanTopic = topic.trim().ifBlank { handoff?.projectTitle ?: "বাংলা ৩ডি কার্টুন গল্প" }
    if (topic.isBlank()) topic = cleanTopic
    loading = true
    scope.launch {
      val outcome = ThumbnailGeneratorEngine.generateThreeThumbnails(
        context = ctx,
        topicOrTitle = cleanTopic,
        customHookHeadline = customHook,
        stylePreset = selectedStyle,
        engineChoice = selectedEngine,
        exportFormat = selectedFormat,
        videoMp4Path = handoff?.mp4Path.orEmpty(),
        referencePhotoUri = refPhotoUri,
        nonHumanInfographicMode = handoff?.isNonHumanInfographic == true,
      )
      batchResult = outcome
      loading = false
      if (outcome.succeeded) {
        Toast.makeText(ctx, "${outcome.concepts.size}টি ১২৮০×৭২০ থাম্বনেইল প্রস্তুত ✓", Toast.LENGTH_SHORT).show()
      }
    }
  }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("thumbnails_studio_tab_content"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Image, contentDescription = null, tint = LXR_GLOW_BLUE, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Pro Thumbnail Studio (1280×720 • 16:9 • <=2MB)", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      }

      OutlinedTextField(
        value = topic,
        onValueChange = { topic = it },
        modifier = Modifier.fillMaxWidth().testTag("thumb_topic_input"),
        label = { Text("ভিডিও টাইটেল / থাম্বনেইল বিষয়") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors,
      )

      OutlinedTextField(
        value = customHook,
        onValueChange = { customHook = it },
        modifier = Modifier.fillMaxWidth().testTag("thumb_hook_input"),
        label = { Text("সংক্ষিপ্ত হুক টেক্সট (৩-৫ শব্দ, ঐচ্ছিক)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors,
      )

      Text("স্টাইল:", color = LXR_FROST_SUBTEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ThumbnailStylePreset.entries.forEach { preset ->
          FilterChip(
            selected = selectedStyle == preset,
            onClick = { selectedStyle = preset },
            modifier = Modifier.testTag("thumb_style_${preset.name}"),
            label = { Text(preset.labelBn, fontSize = 10.5.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = LXR_GLOW_BLUE,
              selectedLabelColor = Color.White,
              containerColor = LXR_FROST_CHIP_BG,
              labelColor = LXR_FROST_NAVY,
            ),
          )
        }
      }

      Text("ইঞ্জিন ও ফরম্যাট:", color = LXR_FROST_SUBTEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ThumbnailEngineChoice.entries.forEach { eng ->
          FilterChip(
            selected = selectedEngine == eng,
            onClick = { selectedEngine = eng },
            modifier = Modifier.testTag("thumb_engine_${eng.name}"),
            label = { Text(eng.labelBn, fontSize = 10.sp, maxLines = 1, softWrap = false) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = LXR_FROST_PURPLE_TEXT,
              selectedLabelColor = Color.White,
              containerColor = LXR_FROST_CHIP_BG,
              labelColor = LXR_FROST_NAVY,
            ),
          )
        }
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ThumbnailExportFormat.entries.forEach { fmt ->
          FilterChip(
            selected = selectedFormat == fmt,
            onClick = { selectedFormat = fmt },
            modifier = Modifier.testTag("thumb_format_${fmt.name}"),
            label = { Text(fmt.label, fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = LXR_FROST_GREEN_TEXT,
              selectedLabelColor = Color.White,
              containerColor = LXR_FROST_CHIP_BG,
              labelColor = LXR_FROST_NAVY,
            ),
          )
        }
        OutlinedButton(
          onClick = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.heightIn(min = 48.dp).testTag("pick_thumb_ref_photo_btn"),
        ) {
          Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (refPhotoUri != null) "ছবি বদলান ✓" else "ফটো দিন",
            color = LXR_FROST_AMBER_TEXT,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      Button(
        onClick = { runGenerateThumbnails() },
        enabled = !loading,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("thumb_generate_3_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          if (loading) "৩টি থাম্বনেইল তৈরি হচ্ছে…" else "৩টি থাম্বনেইল তৈরি করুন (A/B/C)",
          fontWeight = FontWeight.Bold,
        )
      }
      if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LXR_GLOW_BLUE)
    }

    val batch = batchResult
    if (batch != null && !batch.succeeded && !batch.errorMessageBn.isNullOrBlank()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("thumb_error_banner")
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xFFFEE2E2))
          .border(1.dp, LXR_FROST_RED_TEXT, RoundedCornerShape(14.dp))
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Warning, contentDescription = null, tint = LXR_FROST_RED_TEXT, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(batch.errorMessageBn, color = LXR_FROST_NAVY, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { runGenerateThumbnails() },
            enabled = !loading,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, LXR_FROST_BLUE),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("thumb_retry_btn"),
          ) {
            Text("পুনরায় চেষ্টা করুন", color = LXR_FROST_NAVY, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
          Button(
            onClick = {
              selectedEngine = ThumbnailEngineChoice.LOCAL_STUDIO_COMPOSER
              runGenerateThumbnails()
            },
            enabled = !loading,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("thumb_fallback_local_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
          ) {
            Text("লোকাল স্টুডিওতে বানান", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    batch?.concepts?.forEach { concept ->
      ThumbnailConceptCard(
        concept = concept,
        onRegenerate = { runGenerateThumbnails() },
      )
    }
  }
}

@Composable
fun ThumbnailConceptCard(
  concept: ThumbnailConceptResult,
  onRegenerate: () -> Unit,
) {
  val ctx = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val previewBitmap by produceState<ImageBitmap?>(initialValue = null, concept.filePath) {
    value = withContext(Dispatchers.IO) {
      decodeSampledThumbnail(concept.filePath, maxDim = 640)?.asImageBitmap()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("thumb_concept_card_${concept.conceptTag}")
      .lxrFrostedCard(cornerRadius = 16.dp, glowColor = LXR_FROST_GREEN_TEXT)
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
      Text("Concept ${concept.conceptTag} • ${concept.headlineBn}", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
      Text(
        "${concept.width}×${concept.height} • ${(concept.fileSizeBytes / 1024L)}KB",
        color = if (concept.youtubeCompliant) LXR_FROST_GREEN_TEXT else LXR_FROST_AMBER_TEXT,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
      )
    }
    if (previewBitmap != null) {
      Image(
        bitmap = previewBitmap!!,
        contentDescription = "Thumbnail Concept ${concept.conceptTag}",
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 9f)
          .clip(RoundedCornerShape(12.dp))
          .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp)),
      )
    }
    Text("ইঞ্জিন: ${concept.engineUsedLabel} • ফরম্যাট: ${concept.format.name}", color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
    Text("সেভ ফাইল: ${concept.filePath}", color = LXR_FROST_SUBTEXT, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (concept.visualPrompt.isNotBlank()) {
      Text(
        "প্রম্পট: ${concept.visualPrompt}",
        color = LXR_FROST_ACCENT_TEXT,
        fontSize = 10.5.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = {
            clipboard.setText(AnnotatedString(concept.visualPrompt))
            Toast.makeText(ctx, "প্রম্পট কপি হয়েছে ✓", Toast.LENGTH_SHORT).show()
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_GLOW_BLUE.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("thumb_copy_prompt_${concept.conceptTag}"),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("প্রম্পট কপি", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
          onClick = {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_SUBJECT, "Thumbnail Prompt ${concept.conceptTag}")
              putExtra(Intent.EXTRA_TEXT, concept.visualPrompt)
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
              ctx.startActivity(Intent.createChooser(sendIntent, "Share Prompt").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_GREEN_TEXT.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("thumb_share_prompt_${concept.conceptTag}"),
        ) {
          Icon(Icons.Filled.Share, contentDescription = null, tint = LXR_FROST_GREEN_TEXT, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("শেয়ার", color = LXR_FROST_GREEN_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
    OutlinedButton(
      onClick = onRegenerate,
      shape = RoundedCornerShape(999.dp),
      border = BorderStroke(1.dp, LXR_FROST_BLUE),
      colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
      Icon(Icons.Filled.Refresh, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("পুনরায় তৈরি করুন", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YoutubeChannelManagerTabContent(
  handoff: VideoToSeoHandoff?,
) {
  val ctx = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()

  var activeSubTab by remember { mutableIntStateOf(0) } // 0 = Studio, 1 = Inbox (Gmail)
  var channelUrlInput by remember { mutableStateOf("") }
  var publicAnalysis by remember { mutableStateOf<PublicChannelAnalysisResult?>(null) }
  var oauthStatus by remember { mutableStateOf(OAuthTokenStore.getStatus(ctx)) }
  var discoveredChannels by remember { mutableStateOf(OAuthTokenStore.getDiscoveredChannels(ctx)) }
  var cloudAuth by remember { mutableStateOf(com.example.data.LxrCloudAuthManager.currentAuthSnapshot(ctx)) }
  var designatedStatus by remember { mutableStateOf(LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx)) }
  var analyticsReport by remember { mutableStateOf<OwnerAnalyticsReport?>(null) }
  var draftPlan by remember { mutableStateOf<NextVideoPlanDraft?>(null) }
  var masterReport by remember { mutableStateOf<MasterAgentMissionReport?>(null) }
  var expandedAgentCode by remember { mutableStateOf<String?>(null) }
  var monitorConfig by remember { mutableStateOf(LxrYoutubeChannelEngine.loadMonitorConfig(ctx)) }
  var actionStatusMsg by remember { mutableStateOf("") }
  var loading by remember { mutableStateOf(false) }

  // Gmail Inbox states
  var inboxQuery by remember { mutableStateOf("") }
  var inboxMessages by remember { mutableStateOf(LxrGmailInboxEngine.loadCachedInboxMessages(ctx)) }
  var inboxStatusMsg by remember { mutableStateOf("") }
  var selectedEmailDetail by remember { mutableStateOf<GmailMessageDetail?>(null) }
  var composeMode by remember { mutableStateOf<String?>(null) } // "reply" | "forward"
  var composeToEmail by remember { mutableStateOf("") }
  var composeBodyText by remember { mutableStateOf("") }

  val lifecycleOwner = LocalLifecycleOwner.current
  var universalAudit by remember { mutableStateOf(LxrYoutubeChannelEngine.cachedUniversalAudit) }
  var verifyingAll by remember { mutableStateOf(false) }
  var awaitingExternalReturnSync by remember { mutableStateOf(false) }
  var pendingAuditAfterConsent by remember { mutableStateOf(false) }

  // Upload & Comment Reply confirmation states
  var uploadTitle by remember { mutableStateOf(handoff?.projectTitle ?: "") }
  var uploadPrivacy by remember { mutableStateOf("private") }
  var replyCommentId by remember { mutableStateOf("") }
  var replyText by remember { mutableStateOf("") }
  var pendingConfirmAction by remember { mutableStateOf<String?>(null) }

  fun refreshLocalAuthAndDesignatedState() {
    oauthStatus = OAuthTokenStore.getStatus(ctx)
    discoveredChannels = OAuthTokenStore.getDiscoveredChannels(ctx)
    cloudAuth = com.example.data.LxrCloudAuthManager.currentAuthSnapshot(ctx)
    designatedStatus = LxrGmailInboxEngine.evaluateDesignatedAccountStatus(ctx)
  }

  suspend fun loadRealInbox(query: String = inboxQuery) {
    loading = true
    val res = LxrGmailInboxEngine.listInboxMessages(ctx, query = query)
    loading = false
    inboxMessages = res.messages
    inboxStatusMsg = res.statusMessageBn
    refreshLocalAuthAndDesignatedState()
  }

  suspend fun executeUniversalVerifyAll() {
    if (verifyingAll) return
    verifyingAll = true
    loading = true
    val hint = channelUrlInput.trim().ifBlank { publicAnalysis?.resolvedChannelId.orEmpty() }
    val audit = LxrYoutubeChannelEngine.runEnableAllConnectionsAndVerify(ctx, channelHintInput = hint)
    universalAudit = audit
    refreshLocalAuthAndDesignatedState()
    if (audit.designatedEmailStatus.gmailInboxAuthorized) {
      val inboxRes = LxrGmailInboxEngine.listInboxMessages(ctx, query = inboxQuery)
      inboxMessages = inboxRes.messages
      inboxStatusMsg = inboxRes.statusMessageBn
    }
    actionStatusMsg = audit.summaryBn
    loading = false
    verifyingAll = false
  }

  // Automatic ON_RESUME return sync after accepting YouTube Studio Invite or enabling Cloud API in Chrome
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME && awaitingExternalReturnSync && !verifyingAll) {
        awaitingExternalReturnSync = false
        scope.launch { executeUniversalVerifyAll() }
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Silent session restoration across app restarts / 1h+ token expiry
  LaunchedEffect(Unit) {
    refreshLocalAuthAndDesignatedState()
    if (oauthStatus.hasPersistentConnection && !oauthStatus.connected) {
      val refreshed = LxrYoutubeChannelEngine.refreshAccessTokenIfNeeded(ctx)
      refreshLocalAuthAndDesignatedState()
      if (!refreshed.isNullOrBlank()) {
        if (OAuthTokenStore.getDiscoveredChannels(ctx).isEmpty()) {
          LxrYoutubeChannelEngine.discoverAuthorizedChannels(ctx)
          refreshLocalAuthAndDesignatedState()
        }
        if (activeSubTab == 1 && inboxMessages.isEmpty()) {
          loadRealInbox()
        }
      }
    } else if (oauthStatus.connected && activeSubTab == 1 && inboxMessages.isEmpty()) {
      loadRealInbox()
    }
  }

  val authConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    val act = ctx.findHostActivity()
    if (act == null) {
      pendingAuditAfterConsent = false
      actionStatusMsg = "Google অনুমতির ফলাফল পড়তে সক্রিয় স্ক্রিন পাওয়া যায়নি।"
      return@rememberLauncherForActivityResult
    }
    loading = true
    scope.launch {
      when (val outcome = LxrGmailInboxEngine.handleConsentActivityResult(act, result.data)) {
        is GoogleAccessLaunchOutcome.AlreadyAuthorized -> {
          refreshLocalAuthAndDesignatedState()
          actionStatusMsg = outcome.messageBn
          if (pendingAuditAfterConsent) {
            pendingAuditAfterConsent = false
            executeUniversalVerifyAll()
          } else {
            loadRealInbox()
          }
        }
        is GoogleAccessLaunchOutcome.Failed -> {
          pendingAuditAfterConsent = false
          loading = false
          actionStatusMsg = outcome.messageBn
        }
        is GoogleAccessLaunchOutcome.NeedsConsentSheet -> {
          pendingAuditAfterConsent = false
          loading = false
          actionStatusMsg = "পুনরায় Google অনুমতি সম্পন্ন করুন।"
        }
      }
    }
  }

  fun launchUnifiedGoogleConnect(runFullVerifyAfter: Boolean = false) {
    val act = ctx.findHostActivity()
    if (act == null) {
      actionStatusMsg = "Google Connect চালু করতে সক্রিয় Activity পাওয়া যায়নি।"
      return
    }
    pendingAuditAfterConsent = runFullVerifyAfter
    loading = true
    scope.launch {
      when (val outcome = LxrGmailInboxEngine.requestUnifiedGoogleAuthorization(act)) {
        is GoogleAccessLaunchOutcome.NeedsConsentSheet -> {
          loading = false
          runCatching {
            authConsentLauncher.launch(IntentSenderRequest.Builder(outcome.intentSender).build())
          }.onFailure { err ->
            pendingAuditAfterConsent = false
            actionStatusMsg = "Google অনুমতি শিট খোলা যায়নি: ${err.message}"
          }
        }
        is GoogleAccessLaunchOutcome.AlreadyAuthorized -> {
          refreshLocalAuthAndDesignatedState()
          actionStatusMsg = outcome.messageBn
          if (pendingAuditAfterConsent) {
            pendingAuditAfterConsent = false
            executeUniversalVerifyAll()
          } else {
            loadRealInbox()
          }
        }
        is GoogleAccessLaunchOutcome.Failed -> {
          pendingAuditAfterConsent = false
          loading = false
          refreshLocalAuthAndDesignatedState()
          actionStatusMsg = outcome.messageBn
        }
      }
    }
  }

  val fieldColors = lxrNeonTextFieldColors()

  if (pendingConfirmAction != null) {
    val act = pendingConfirmAction!!
    Dialog(
      onDismissRequest = { pendingConfirmAction = null },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 18.dp)
            .widthIn(max = 420.dp)
            .lxrNeonGlassDialogFrame(cornerRadius = 28.dp)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          if (act == "upload") "YouTube ভিডিও আপলোড নিশ্চিত করুন" else "কমেন্ট রিপ্লাই নিশ্চিত করুন",
          color = lxrPrimaryInk(),
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
        )
        Text(
          if (act == "upload") {
            "শিরোনাম: '${uploadTitle.ifBlank { "LXR Studio Video" }}'\nPrivacy: $uploadPrivacy\nআপনি কি সত্যিই আপনার সংযুক্ত YouTube চ্যানেলে এটি আপলোড করতে চান?"
          } else {
            "Comment ID: $replyCommentId\nউত্তর: \"$replyText\"\nআপনি কি সত্যিই পাবলিক রিপ্লাই পোস্ট করতে চান?"
          },
          color = lxrSubInk(),
          fontSize = 13.sp,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          LxrGlossyOutlinedButton(
            text = "বাতিল",
            onClick = { pendingConfirmAction = null },
            modifier = Modifier.weight(1f),
            accentColor = lxrSubInk(),
          )
          LxrGlossyPillButton(
            text = "হ্যাঁ, নিশ্চিত",
            onClick = {
              pendingConfirmAction = null
              loading = true
              scope.launch {
                val res = if (act == "upload") {
                  val mp4 = File(handoff?.mp4Path.orEmpty())
                  LxrYoutubeChannelEngine.uploadVideoResumable(
                    context = ctx,
                    mp4File = mp4,
                    title = uploadTitle.ifBlank { "LXR Video Studio Export" },
                    description = handoff?.scriptSummary.orEmpty(),
                    tags = listOf("bangla", "lxr", "ai video"),
                    privacyStatus = uploadPrivacy,
                    confirmedByUser = true,
                  )
                } else {
                  LxrYoutubeChannelEngine.replyToComment(
                    context = ctx,
                    parentCommentId = replyCommentId,
                    replyText = replyText,
                    confirmedByUser = true,
                  )
                }
                loading = false
                actionStatusMsg = res.messageBn
              }
            },
            modifier = Modifier.weight(1f),
            colors = listOf(Color(0xFFEF4444), LXR_FROST_RED_TEXT),
          )
        }
      }
    }
  }

  // Reply / Forward composer modal for selected real Gmail message
  val detailForCompose = selectedEmailDetail
  if (composeMode != null && detailForCompose != null) {
    val isReply = composeMode == "reply"
    Dialog(
      onDismissRequest = { composeMode = null },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 18.dp)
            .widthIn(max = 440.dp)
            .lxrNeonGlassDialogFrame(cornerRadius = 28.dp)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          if (isReply) "রিপ্লাই লিখুন" else "ইমেইল ফরওয়ার্ড করুন",
          color = lxrPrimaryInk(),
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
        )
        Text(
          if (isReply) "প্রাপক: ${detailForCompose.from}" else "বিষয়: Fwd: ${detailForCompose.subject}",
          fontSize = 11.5.sp,
          color = lxrAccentInk(),
          fontWeight = FontWeight.SemiBold,
        )
        if (!isReply) {
          OutlinedTextField(
            value = composeToEmail,
            onValueChange = { composeToEmail = it },
            label = { Text("প্রাপকের ইমেইল") },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("yt_inbox_forward_to_input"),
          )
        }
        OutlinedTextField(
          value = composeBodyText,
          onValueChange = { composeBodyText = it },
          label = { Text(if (isReply) "উত্তর লিখুন" else "সংক্ষিপ্ত নোট (ঐচ্ছিক)") },
          minLines = 3,
          colors = fieldColors,
          modifier = Modifier.fillMaxWidth().testTag("yt_inbox_compose_body_input"),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          LxrGlossyOutlinedButton(
            text = "বাতিল",
            onClick = { composeMode = null },
            modifier = Modifier.weight(1f),
            accentColor = lxrSubInk(),
          )
          LxrGlossyPillButton(
            text = "পাঠান",
            onClick = {
              val modeSnapshot = composeMode
              composeMode = null
              loading = true
              scope.launch {
                val res = if (modeSnapshot == "reply") {
                  LxrGmailInboxEngine.replyToMessage(ctx, detailForCompose, composeBodyText)
                } else {
                  LxrGmailInboxEngine.forwardMessage(ctx, detailForCompose, composeToEmail, composeBodyText)
                }
                loading = false
                inboxStatusMsg = res.messageBn
                composeBodyText = ""
                composeToEmail = ""
              }
            },
            modifier = Modifier.weight(1f).testTag("yt_inbox_send_btn"),
            colors = listOf(Color(0xFF10B981), LXR_FROST_GREEN_TEXT),
          )
        }
      }
    }
  }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("youtube_channel_tab_content"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Sub-tab switcher: Studio | Inbox (Gmail)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .shadow(6.dp, RoundedCornerShape(999.dp), spotColor = LXR_GLOW_SKY.copy(alpha = 0.25f))
        .clip(RoundedCornerShape(999.dp))
        .background(LXR_FROST_INNER_CARD_BRUSH)
        .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(999.dp))
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Button(
        onClick = { activeSubTab = 0 },
        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_subtab_studio"),
        colors = ButtonDefaults.buttonColors(
          containerColor = if (activeSubTab == 0) LXR_GLOW_BLUE else Color.Transparent,
          contentColor = if (activeSubTab == 0) Color.White else LXR_FROST_NAVY,
        ),
        shape = RoundedCornerShape(999.dp),
      ) {
        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Studio", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
      Button(
        onClick = {
          activeSubTab = 1
          if ((oauthStatus.connected || oauthStatus.hasPersistentConnection) && inboxMessages.isEmpty()) {
            scope.launch { loadRealInbox() }
          }
        },
        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_subtab_inbox"),
        colors = ButtonDefaults.buttonColors(
          containerColor = if (activeSubTab == 1) LXR_FROST_PURPLE_TEXT else Color.Transparent,
          contentColor = if (activeSubTab == 1) Color.White else LXR_FROST_NAVY,
        ),
        shape = RoundedCornerShape(999.dp),
      ) {
        Icon(Icons.Filled.Inbox, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Inbox (${inboxMessages.count { it.isUnread }})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }

    if (activeSubTab == 1) {
      // ==================== REAL GMAIL INBOX TAB ====================
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("yt_gmail_inbox_tab_content")
          .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_FROST_PURPLE_TEXT)
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Email, contentDescription = null, tint = LXR_GLOW_BLUE, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Column {
              Text("LxR Gmail ইনবক্স", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
              Text(
                designatedStatus.activeSignedInEmail.ifBlank { LxrGmailInboxEngine.DESIGNATED_GMAIL },
                color = LXR_FROST_SUBTEXT,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = { scope.launch { loadRealInbox() } },
            modifier = Modifier.size(48.dp).testTag("yt_inbox_refresh_btn"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh Inbox", tint = LXR_FROST_GREEN_TEXT)
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = inboxQuery,
            onValueChange = { inboxQuery = it },
            modifier = Modifier.weight(1f).testTag("yt_inbox_search_input"),
            label = { Text("ইমেইল খুঁজুন (YouTube / Studio / Subject)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
          )
          Button(
            onClick = { scope.launch { loadRealInbox(inboxQuery) } },
            enabled = !loading,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("yt_inbox_search_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE),
          ) {
            Icon(Icons.Filled.Search, contentDescription = "Search Inbox", tint = Color.White, modifier = Modifier.size(18.dp))
          }
        }

        if (inboxStatusMsg.isNotBlank()) {
          Text(inboxStatusMsg, color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }

        val currentDetail = selectedEmailDetail
        if (currentDetail != null) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("yt_inbox_detail_card")
              .clip(RoundedCornerShape(14.dp))
              .background(LXR_FROST_INNER_CARD_BRUSH)
              .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(14.dp))
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(currentDetail.subject, color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
              TextButton(onClick = { selectedEmailDetail = null }) {
                Text("তালিকায় ফিরুন", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              }
            }
            Text("প্রেরক: ${currentDetail.from}", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
            if (currentDetail.date.isNotBlank()) {
              Text("তারিখ: ${currentDetail.date}", color = LXR_FROST_SUBTEXT, fontSize = 10.sp)
            }

            // Highlighted YouTube Studio Channel Invitation Box
            if (currentDetail.invitation.detected) {
              val inv = currentDetail.invitation
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("yt_invitation_card")
                  .clip(RoundedCornerShape(12.dp))
                  .background(Color(0xFFDCFCE7))
                  .border(1.dp, LXR_FROST_GREEN_TEXT, RoundedCornerShape(12.dp))
                  .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text("🎬 YouTube Channel Invitation শনাক্ত হয়েছে", color = LXR_FROST_GREEN_TEXT, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(
                  "চ্যানেল: ${inv.channelTitle}\nভূমিকা: ${inv.roleLabel}\nপ্রেরক: ${inv.inviterLabel}\n${inv.summaryBn}",
                  color = LXR_FROST_NAVY,
                  fontSize = 11.sp,
                  lineHeight = 15.sp,
                  modifier = Modifier.testTag("yt_invitation_details_text"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                  Button(
                    onClick = {
                      OAuthTokenStore.recordAcceptedInvitation(ctx, inv)
                      val openRes = LxrGmailInboxEngine.openInvitationAcceptLink(ctx, inv.acceptUrl)
                      openRes.fold(
                        onSuccess = {
                          awaitingExternalReturnSync = true
                          inboxStatusMsg = "Invitation গ্রহণ লিংক খোলা হয়েছে — ব্রাউজারে Accept করে অ্যাপে ফিরলেই স্বয়ংক্রিয়ভাবে চ্যানেল যাচাই হবে।"
                        },
                        onFailure = { e ->
                          inboxStatusMsg = e.message ?: "Invitation লিংক পাওয়া যায়নি।"
                        },
                      )
                    },
                    enabled = inv.acceptUrl.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_accept_invitation_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
                  ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Accept Invitation", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                  }
                  OutlinedButton(
                    onClick = {
                      loading = true
                      scope.launch {
                        val list = LxrYoutubeChannelEngine.discoverAuthorizedChannels(ctx)
                        loading = false
                        refreshLocalAuthAndDesignatedState()
                        inboxStatusMsg =
                          if (list.isNotEmpty()) "${list.size}টি YouTube চ্যানেল যাচাই ও সংযুক্ত ✓"
                          else "এখনও অনুমোদিত চ্যানেল পাওয়া যায়নি — Studio Invitation Accept সম্পন্ন করে আবার চেষ্টা করুন।"
                      }
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, LXR_FROST_BLUE),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_verify_invite_channel_btn"),
                  ) {
                    Text("চ্যানেল যাচাই করুন", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }

            Text(
              currentDetail.bodyText.take(3500),
              color = LXR_FROST_NAVY,
              fontSize = 11.5.sp,
              lineHeight = 17.sp,
            )

            if (currentDetail.attachments.isNotEmpty()) {
              Text("সংযুক্ত ফাইল (${currentDetail.attachments.size}):", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
              currentDetail.attachments.forEach { att ->
                OutlinedButton(
                  onClick = {
                    loading = true
                    scope.launch {
                      val dl = LxrGmailInboxEngine.downloadAttachment(ctx, currentDetail.id, att)
                      loading = false
                      dl.fold(
                        onSuccess = { file ->
                          runCatching {
                            val uri = FileProvider.getUriForFile(ctx, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                              setDataAndType(uri, att.mimeType)
                              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            ctx.startActivity(openIntent)
                          }.onFailure {
                            inboxStatusMsg = "ফাইল সংরক্ষিত: ${file.name}"
                          }
                        },
                        onFailure = { e -> inboxStatusMsg = e.message ?: "ডাউনলোড ব্যর্থ।" },
                      )
                    }
                  },
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(1.dp, LXR_FROST_BLUE),
                  colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
                ) {
                  Icon(Icons.Filled.AttachFile, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("${att.fileName} (${(att.sizeBytes / 1024L).coerceAtLeast(1)} KB)", color = LXR_FROST_NAVY, fontSize = 11.sp)
                }
              }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedButton(
                onClick = {
                  composeBodyText = ""
                  composeMode = "reply"
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, LXR_FROST_BLUE),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
                modifier = Modifier.heightIn(min = 42.dp).testTag("yt_inbox_reply_btn"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reply", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp)
              }
              OutlinedButton(
                onClick = {
                  composeToEmail = ""
                  composeBodyText = ""
                  composeMode = "forward"
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, LXR_FROST_BLUE),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
                modifier = Modifier.heightIn(min = 42.dp).testTag("yt_inbox_forward_btn"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Forward", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp)
              }
              OutlinedButton(
                onClick = {
                  scope.launch {
                    val res = LxrGmailInboxEngine.setReadState(ctx, currentDetail.id, markAsRead = currentDetail.isUnread)
                    inboxStatusMsg = res.messageBn
                    if (res.succeeded) {
                      selectedEmailDetail = currentDetail.copy(isUnread = !currentDetail.isUnread)
                      loadRealInbox()
                    }
                  }
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
                modifier = Modifier.heightIn(min = 42.dp).testTag("yt_inbox_toggle_read_btn"),
              ) {
                Icon(
                  if (currentDetail.isUnread) Icons.Filled.MarkEmailRead else Icons.Filled.MarkEmailUnread,
                  contentDescription = null,
                  tint = LXR_FROST_AMBER_TEXT,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (currentDetail.isUnread) "Mark Read" else "Mark Unread", color = LXR_FROST_AMBER_TEXT, fontSize = 11.sp)
              }
              OutlinedButton(
                onClick = {
                  scope.launch {
                    val res = LxrGmailInboxEngine.archiveMessage(ctx, currentDetail.id)
                    inboxStatusMsg = res.messageBn
                    if (res.succeeded) {
                      selectedEmailDetail = null
                      loadRealInbox()
                    }
                  }
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, LXR_FROST_BLUE),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
                modifier = Modifier.heightIn(min = 42.dp).testTag("yt_inbox_archive_btn"),
              ) {
                Icon(Icons.Filled.Archive, contentDescription = null, tint = LXR_FROST_SUBTEXT, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Archive", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
              }
              OutlinedButton(
                onClick = {
                  scope.launch {
                    val res = LxrGmailInboxEngine.deleteMessage(ctx, currentDetail.id)
                    inboxStatusMsg = res.messageBn
                    if (res.succeeded) {
                      selectedEmailDetail = null
                      loadRealInbox()
                    }
                  }
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, LXR_FROST_RED_TEXT.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
                modifier = Modifier.heightIn(min = 42.dp).testTag("yt_inbox_delete_btn"),
              ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = LXR_FROST_RED_TEXT, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete", color = LXR_FROST_RED_TEXT, fontSize = 11.sp)
              }
            }
          }
        } else if (inboxMessages.isEmpty()) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("yt_inbox_empty_state")
              .clip(RoundedCornerShape(12.dp))
              .background(LXR_FROST_INNER_CARD_BRUSH)
              .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              if (oauthStatus.connected) "ইনবক্সে এখন কোনো প্রদর্শিত মেইল লোড করা নেই বা ইনবক্স ফাঁকা। Refresh চাপুন।"
              else "প্রকৃত Gmail ইনবক্স (YouTube Studio Manager Invitation সহ) দেখতে ${LxrGmailInboxEngine.DESIGNATED_GMAIL} দিয়ে Google Connect করুন।",
              color = LXR_FROST_SUBTEXT,
              fontSize = 11.5.sp,
              lineHeight = 16.sp,
            )
            if (!oauthStatus.connected) {
              Button(
                onClick = { launchUnifiedGoogleConnect() },
                enabled = !loading,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("yt_inbox_connect_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
              ) {
                Text("Google Connect দিয়ে ইনবক্স খুলুন", fontWeight = FontWeight.Bold)
              }
            }
          }
        } else {
          inboxMessages.forEach { msg ->
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("yt_inbox_row_${msg.id}")
                .clip(RoundedCornerShape(12.dp))
                .background(if (msg.invitation.detected) Color(0xFFECFDF5) else LXR_FROST_WHITE)
                .border(
                  1.dp,
                  if (msg.invitation.detected) LXR_FROST_GREEN_TEXT else LXR_FROST_BLUE,
                  RoundedCornerShape(12.dp),
                )
                .clickable {
                  loading = true
                  scope.launch {
                    val res = LxrGmailInboxEngine.getMessageDetail(ctx, msg.id)
                    loading = false
                    res.fold(
                      onSuccess = { selectedEmailDetail = it },
                      onFailure = { e -> inboxStatusMsg = e.message ?: "ইমেইল খোলা যায়নি।" },
                    )
                  }
                }
                .padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (msg.isUnread) {
                  Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(LXR_GLOW_BLUE))
                  Spacer(Modifier.width(6.dp))
                }
                Text(
                  msg.subject,
                  color = LXR_FROST_NAVY,
                  fontWeight = if (msg.isUnread) FontWeight.Bold else FontWeight.SemiBold,
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                if (msg.hasAttachments) {
                  Icon(Icons.Filled.AttachFile, contentDescription = "Attachment", tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(14.dp))
                }
              }
              Text(msg.from, color = LXR_FROST_ACCENT_TEXT, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(msg.snippet, color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
              if (msg.invitation.detected) {
                Text("🎬 YouTube Studio Invitation • ট্যাপ করে Accept করুন", color = LXR_FROST_GREEN_TEXT, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
      if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LXR_GLOW_BLUE)
      return@Column
    }

    // ==================== STUDIO TAB ====================

    // 1. Designated LxR Gmail + Channel Verification Card (Zero OAuth jargon)
    val mode = if (oauthStatus.connected && oauthStatus.channelVerified) {
      ChannelAccessMode.OWNER_OAUTH_AUTHORIZED
    } else {
      ChannelAccessMode.PUBLIC_URL_ANALYSIS
    }
    val disabledReasons = remember(oauthStatus, handoff?.mp4Path) {
      LxrYoutubeChannelEngine.evaluateActionDisabledReasons(ctx, handoff?.mp4Path.orEmpty())
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("yt_designated_account_card")
        .lxrFrostedCard(
          cornerRadius = 18.dp,
          glowColor = if (oauthStatus.connected && oauthStatus.channelVerified) LXR_FROST_GREEN_TEXT else LXR_GLOW_BLUE,
        )
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          Icons.Filled.VerifiedUser,
          contentDescription = null,
          tint = if (oauthStatus.connected && oauthStatus.channelVerified) LXR_FROST_GREEN_TEXT else LXR_GLOW_BLUE,
          modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text("মোড: ${mode.labelBn}", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.testTag("channel_access_mode_badge"))
          Text(
            "LxR Gmail: ${LxrGmailInboxEngine.DESIGNATED_GMAIL}",
            color = LXR_FROST_ACCENT_TEXT,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
        IconButton(
          onClick = {
            clipboard.setText(AnnotatedString(LxrGmailInboxEngine.DESIGNATED_GMAIL))
            Toast.makeText(ctx, "${LxrGmailInboxEngine.DESIGNATED_GMAIL} কপি হয়েছে ✓", Toast.LENGTH_SHORT).show()
          },
          modifier = Modifier.size(48.dp).testTag("yt_copy_lxr_gmail_btn"),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = "Copy LxR Gmail", tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(18.dp))
        }
      }

      Text(
        designatedStatus.statusSummaryBn,
        color = if (designatedStatus.channelVerified) LXR_FROST_GREEN_TEXT else LXR_FROST_NAVY,
        fontSize = 11.sp,
        lineHeight = 15.sp,
      )
      Text(
        "ইনভাইট ধাপ: YouTube Studio -> Permissions -> Invite-এ '${LxrGmailInboxEngine.DESIGNATED_GMAIL}' বসান -> উপরে Inbox ট্যাব থেকে Invitation Accept করে 'চ্যানেল খুঁজুন' চাপুন।",
        color = LXR_FROST_SUBTEXT,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
      )

      // ONE-CLICK UNIVERSAL CONNECTION SYSTEM ("Enable All Connections & Verify")
      Button(
        onClick = {
          if (!oauthStatus.connected) {
            launchUnifiedGoogleConnect(runFullVerifyAfter = true)
          } else {
            scope.launch { executeUniversalVerifyAll() }
          }
        },
        enabled = !loading && !verifyingAll,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("yt_enable_all_verify_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          if (verifyingAll) "যাচাই চলছে..." else "Enable All Connections & Verify",
          fontWeight = FontWeight.Bold,
          fontSize = 12.5.sp,
        )
      }

      universalAudit?.let { audit ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("yt_universal_audit_card")
            .clip(RoundedCornerShape(12.dp))
            .background(LXR_FROST_INNER_CARD_BRUSH)
            .border(
              1.dp,
              when (audit.overallStatus) {
                UnifiedConnectionStatus.VERIFIED, UnifiedConnectionStatus.CONNECTED -> LXR_FROST_GREEN_TEXT
                UnifiedConnectionStatus.PENDING -> LXR_FROST_AMBER_TEXT
                UnifiedConnectionStatus.ACTION_REQUIRED -> Color(0xFFC2410C)
                UnifiedConnectionStatus.FAILED -> LXR_FROST_RED_TEXT
              },
              RoundedCornerShape(12.dp),
            )
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            "সিস্টেম সংযোগ অবস্থা: ${audit.overallStatus.labelBn} (${audit.checkedAtDhaka})",
            color = LXR_FROST_NAVY,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
          )
          Text(audit.summaryBn, color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp, lineHeight = 14.sp)
          audit.services.forEach { svc ->
            val badgeColor = when (svc.status) {
              UnifiedConnectionStatus.VERIFIED, UnifiedConnectionStatus.CONNECTED -> LXR_FROST_GREEN_TEXT
              UnifiedConnectionStatus.PENDING -> LXR_FROST_AMBER_TEXT
              UnifiedConnectionStatus.ACTION_REQUIRED -> Color(0xFFC2410C)
              UnifiedConnectionStatus.FAILED -> LXR_FROST_RED_TEXT
            }
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("yt_api_status_${svc.apiId}")
                .clip(RoundedCornerShape(10.dp))
                .background(LXR_FROST_WHITE)
                .border(1.dp, LXR_FROST_BLUE.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                .padding(8.dp),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  Icon(
                    when (svc.status) {
                      UnifiedConnectionStatus.VERIFIED, UnifiedConnectionStatus.CONNECTED -> Icons.Filled.CheckCircle
                      UnifiedConnectionStatus.PENDING -> Icons.Filled.Pending
                      UnifiedConnectionStatus.ACTION_REQUIRED -> Icons.Filled.Warning
                      UnifiedConnectionStatus.FAILED -> Icons.Filled.ErrorOutline
                    },
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(Modifier.width(5.dp))
                  Text(svc.displayName, color = LXR_FROST_NAVY, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                }
                Text(svc.status.labelBn, color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
              }
              Text(svc.detailBn, color = LXR_FROST_SUBTEXT, fontSize = 10.sp, lineHeight = 13.5.sp)
              if (svc.enableUrl.isNotBlank() && svc.status == UnifiedConnectionStatus.ACTION_REQUIRED) {
                TextButton(
                  onClick = {
                    runCatching {
                      awaitingExternalReturnSync = true
                      ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(svc.enableUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                      )
                      actionStatusMsg = "${svc.displayName} কনসোল পেজ খোলা হয়েছে — Enable করে ফিরলেই অটো যাচাই হবে।"
                    }.onFailure { err ->
                      actionStatusMsg = "ব্রাউজার চালু হয়নি: ${err.message}"
                    }
                  },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  modifier = Modifier.testTag("yt_enable_api_link_${svc.apiId}"),
                ) {
                  Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(14.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("ব্রাউজারে ${svc.displayName} Enable করুন", color = LXR_FROST_ACCENT_TEXT, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = { launchUnifiedGoogleConnect(runFullVerifyAfter = true) },
          enabled = !loading,
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("yt_google_connect_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
        ) {
          Text(
            if (oauthStatus.connected) "অ্যাকাউন্ট যুক্ত ✓" else "Google Connect",
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
          )
        }
        OutlinedButton(
          onClick = {
            scope.launch {
              val res = LxrYoutubeChannelEngine.disconnectAndRevoke(ctx)
              com.example.data.LxrCloudAuthManager.signOut(ctx)
              universalAudit = null
              refreshLocalAuthAndDesignatedState()
              analyticsReport = null
              inboxMessages = emptyList()
              actionStatusMsg = res.messageBn
            }
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_RED_TEXT.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.heightIn(min = 48.dp).testTag("yt_google_disconnect_btn"),
        ) {
          Text("Disconnect", color = LXR_FROST_RED_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = {
            loading = true
            scope.launch {
              val hint = channelUrlInput.trim().ifBlank { publicAnalysis?.resolvedChannelId.orEmpty() }
              val list = LxrYoutubeChannelEngine.discoverAuthorizedChannels(ctx, channelHintInput = hint)
              loading = false
              refreshLocalAuthAndDesignatedState()
              actionStatusMsg =
                if (list.isNotEmpty()) "${list.size}টি যাচাইকৃত YouTube চ্যানেল পাওয়া গেছে ✓ (${list.joinToString(", ") { it.title }})"
                else "চ্যানেল খুঁজে পাওয়া যায়নি — আগে Google Connect ও YouTube Studio ইনভাইট Accept সম্পন্ন করুন (চাইলে নিচে চ্যানেল URL/নাম লিখে আবার খুঁজুন)।"
            }
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("yt_discover_channels_btn"),
        ) {
          Text("চ্যানেল খুঁজুন", color = LXR_FROST_AMBER_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        if (designatedStatus.setupNeeded) {
          OutlinedButton(
            onClick = {
              runCatching {
                ctx.startActivity(
                  Intent(Intent.ACTION_VIEW, Uri.parse(LxrGmailInboxEngine.GOOGLE_SIGNUP_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                actionStatusMsg = "Google অ্যাকাউন্ট তৈরি/লগইন পেজ খোলা হয়েছে — তৈরি করে ${LxrGmailInboxEngine.DESIGNATED_GMAIL} দিয়ে Connect করুন।"
              }.onFailure { err ->
                actionStatusMsg = "ব্রাউজার চালু হয়নি: ${err.message}"
              }
            },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, LXR_FROST_BLUE),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("yt_create_gmail_btn"),
          ) {
            Text("Gmail তৈরি গাইড", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      if (discoveredChannels.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          discoveredChannels.forEach { ch ->
            FilterChip(
              selected = oauthStatus.channelId == ch.channelId,
              onClick = {
                OAuthTokenStore.selectActiveChannel(ctx, ch.channelId)
                refreshLocalAuthAndDesignatedState()
                analyticsReport = LxrYoutubeChannelEngine.cachedOwnerAnalytics
                actionStatusMsg = "সক্রিয় চ্যানেল নির্বাচিত: ${ch.title} (${ch.accessRole}) ✓"
              },
              modifier = Modifier.testTag("yt_channel_chip_${ch.channelId}"),
              label = { Text("${ch.title} • ${ch.accessRole}", fontSize = 10.5.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = LXR_GLOW_BLUE,
                selectedLabelColor = Color.White,
                containerColor = LXR_FROST_CHIP_BG,
                labelColor = LXR_FROST_NAVY,
              ),
            )
          }
        }
      }
    }

    // 2. Public Channel URL Analyzer
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("Public Channel URL বিশ্লেষণ (Read-Only)", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      OutlinedTextField(
        value = channelUrlInput,
        onValueChange = { channelUrlInput = it },
        modifier = Modifier.fillMaxWidth().testTag("yt_public_url_input"),
        label = { Text("YouTube Channel URL / @handle / UC...") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors,
      )
      Button(
        onClick = {
          loading = true
          scope.launch {
            val res = LxrYoutubeChannelEngine.analyzePublicChannel(ctx, channelUrlInput)
            publicAnalysis = res
            loading = false
            actionStatusMsg = res.statusMessageBn
          }
        },
        enabled = !loading,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("yt_analyze_public_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("চ্যানেল বিশ্লেষণ করুন", fontWeight = FontWeight.Bold)
      }

      publicAnalysis?.let { pa ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LXR_FROST_INNER_CARD_BRUSH)
            .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text("${pa.channelTitle} (${pa.resolvedChannelId.ifBlank { pa.handleOrSlug }})", color = LXR_FROST_NAVY, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          Text("সাবস্ক্রাইবার: ${pa.subscriberCountLabel} • মোট ভিউ: ${pa.totalViewsLabel}", color = LXR_FROST_SUBTEXT, fontSize = 11.sp)
          Text("ভিডিও সংখ্যা: ${pa.videoCountLabel} • আপলোড গতি: ${pa.uploadCadenceLabel}", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp)
          if (pa.recentVideos.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("সাম্প্রতিক পাবলিক ভিডিও (${pa.recentVideos.size}টি):", color = LXR_FROST_NAVY, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            pa.recentVideos.take(4).forEach { v ->
              Text("• ${v.title}", color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }

    // 3. 28d Analytics & AI Content Plan
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_FROST_PURPLE_TEXT)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("চ্যানেল অ্যানালিটিক্স ও কন্টেন্ট প্ল্যান", color = LXR_FROST_PURPLE_TEXT, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = {
            loading = true
            scope.launch {
              analyticsReport = LxrYoutubeChannelEngine.fetchOwnerChannelAnalytics(ctx)
              loading = false
              refreshLocalAuthAndDesignatedState()
              actionStatusMsg = analyticsReport?.statusBn.orEmpty()
            }
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_BLUE),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("yt_fetch_analytics_btn"),
        ) {
          Icon(Icons.Filled.Analytics, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("28d Analytics", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        OutlinedButton(
          onClick = {
            draftPlan = LxrYoutubeChannelEngine.buildNextVideoContentPlanDraft(
              topicInput = handoff?.projectTitle ?: channelUrlInput.ifBlank { "বাংলা ৩ডি কার্টুন ভিডিও" },
              channelTitle = oauthStatus.channelTitle.ifBlank { publicAnalysis?.channelTitle ?: "LxR YouTube Channel" },
              recentVideos = publicAnalysis?.recentVideos.orEmpty(),
            )
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("yt_draft_plan_btn"),
        ) {
          Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("AI Content Plan", color = LXR_FROST_AMBER_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
      }

      analyticsReport?.let { rep ->
        Text(
          "📊 ${rep.periodLabel}: Views=${rep.views} • Watch=${rep.watchTimeMinutes} • Subs=${rep.subscribersGained} (${rep.statusBn})",
          color = LXR_FROST_NAVY,
          fontSize = 11.sp,
        )
      }

      draftPlan?.let { plan ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("yt_draft_plan_card")
            .clip(RoundedCornerShape(12.dp))
            .background(LXR_FROST_INNER_CARD_BRUSH)
            .border(1.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text("📝 Next Video Draft (Draft Only • Auto-Publish নয়)", color = LXR_FROST_AMBER_TEXT, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          Text("টাইটেল আইডিয়া: ${plan.suggestedTitleBn}", color = LXR_FROST_NAVY, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
          Text("থাম্বনেইল হুক: ${plan.thumbnailHookBn} • সময়: ${plan.targetUploadWindowBn}", color = LXR_FROST_ACCENT_TEXT, fontSize = 10.5.sp)
          plan.outlinePointsBn.forEach { pt ->
            Text(pt, color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
          }
        }
      }
    }

    // 4. Confirmation-Gated Video Upload & Comment Reply
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = Color(0xFFBE185D))
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("নিরাপদ চ্যানেল ম্যানেজমেন্ট (Confirmation Required)", color = Color(0xFFBE185D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
      OutlinedTextField(
        value = uploadTitle,
        onValueChange = { uploadTitle = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("আপলোড ভিডিও শিরোনাম") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("private", "unlisted", "public").forEach { priv ->
          FilterChip(
            selected = uploadPrivacy == priv,
            onClick = { uploadPrivacy = priv },
            label = { Text(priv, fontSize = 10.5.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = Color(0xFFBE185D),
              selectedLabelColor = Color.White,
              containerColor = LXR_FROST_CHIP_BG,
              labelColor = LXR_FROST_NAVY,
            ),
          )
        }
        Spacer(Modifier.weight(1f))
        Button(
          onClick = { pendingConfirmAction = "upload" },
          enabled = disabledReasons.uploadDisabledReasonBn == null && !loading,
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("yt_upload_video_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBE185D), contentColor = Color.White),
        ) {
          Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Upload MP4", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
      disabledReasons.uploadDisabledReasonBn?.let { reason ->
        Text(
          "বাধা/কারণ: $reason",
          color = LXR_FROST_AMBER_TEXT,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.testTag("yt_upload_disabled_reason"),
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          value = replyCommentId,
          onValueChange = { replyCommentId = it },
          modifier = Modifier.weight(1f),
          label = { Text("Comment ID") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = fieldColors,
        )
        OutlinedTextField(
          value = replyText,
          onValueChange = { replyText = it },
          modifier = Modifier.weight(1.4f),
          label = { Text("রিপ্লাই লিখুন") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = fieldColors,
        )
      }
      OutlinedButton(
        onClick = { pendingConfirmAction = "reply" },
        enabled = replyCommentId.isNotBlank() && replyText.isNotBlank() && oauthStatus.connected,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, LXR_FROST_BLUE),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("yt_reply_comment_btn"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = null, tint = LXR_FROST_ACCENT_TEXT, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("কমেন্ট রিপ্লাই পাঠান (কনফার্মেশনসহ)", color = LXR_FROST_ACCENT_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
      }
    }

    // 5. YouTube Master Agent & 16 Specialist Agents Orchestrator
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .lxrAnimatedGlowBorder(cornerRadiusDp = 18.dp, colors = listOf(LXR_GLOW_SKY, LXR_FROST_PURPLE_TEXT, LXR_GLOW_BLUE))
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Hub, contentDescription = null, tint = LXR_GLOW_BLUE, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          "YouTube Master Agent ও ১৬ স্পেশালিস্ট এজেন্ট",
          color = LXR_FROST_NAVY,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        )
      }
      Text(
        "অডিট, ট্রেন্ড, কীওয়ার্ড, হুক/থাম্বনেইল, রিটেনশন স্ক্রিপ্ট, শর্টস, ভেলোসিটি/আউটলায়ার ও সেফটি গার্ড একত্রে চালায় (চাইলে বিস্তারিত কার্ড ট্যাপ করে দেখুন)।",
        color = LXR_FROST_SUBTEXT,
        fontSize = 11.sp,
      )
      Button(
        onClick = {
          loading = true
          scope.launch {
            val topicTarget =
              channelUrlInput.ifBlank { uploadTitle }.ifBlank { handoff?.projectTitle ?: "বাংলা টেক ও এআই চ্যানেল" }
            val report = YouTubeMasterAgent.runMission(
              context = ctx,
              topicOrChannelUrl = topicTarget,
              requestedAction = "analyze_and_plan",
              confirmedByBoss = false,
              useIdempotencyCache = false,
              includeAll16Agents = true,
            )
            masterReport = report
            if (cloudAuth.signedIn) {
              runCatching {
                com.example.data.LxrCloudSyncRepository(ctx).syncYoutubeChannelReport(
                  channelId = publicAnalysis?.resolvedChannelId?.ifBlank { topicTarget.take(24) } ?: "primary_channel",
                  channelTitle = publicAnalysis?.channelTitle ?: topicTarget.take(60),
                  accessMode = if (oauthStatus.connected) "OWNER_OAUTH_AUTHORIZED" else "GOOGLE_SIGNIN_AUTHORIZED",
                  lastReportSummary = report.mergedSummaryBn,
                  activeAgentsCount = report.agentTasks.size,
                )
              }
            }
            loading = false
            actionStatusMsg = report.mergedSummaryBn
          }
        },
        enabled = !loading,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("yt_run_16_agents_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_PURPLE_TEXT, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("১৬ এজেন্ট মিশন চালান (Master Agent)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }

      masterReport?.let { mr ->
        Text(mr.mergedSummaryBn, color = LXR_FROST_GREEN_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(mr.disclaimerBn, color = LXR_FROST_AMBER_TEXT, fontSize = 10.5.sp)
        mr.agentTasks.forEach { task ->
          val expanded = expandedAgentCode == task.agent.code
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(LXR_FROST_INNER_CARD_BRUSH)
              .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
              .clickable {
                expandedAgentCode = if (expanded) null else task.agent.code
              }
              .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                "${task.agent.displayNameEn} • ${task.agent.domainTag}",
                color = LXR_FROST_NAVY,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
              )
              Text(
                task.status.name,
                color = if (task.status == AgentTaskStatus.NEEDS_APPROVAL) LXR_FROST_AMBER_TEXT else LXR_FROST_ACCENT_TEXT,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
              )
              Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = "Details",
                tint = LXR_FROST_SUBTEXT,
                modifier = Modifier.size(16.dp),
              )
            }
            Text(task.summaryBn, color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
            if (expanded) {
              Text(task.technicalDetailBn, color = LXR_FROST_SUBTEXT, fontSize = 10.sp)
            }
          }
        }
      }
    }

    // 6. JobScheduler Channel Monitor Controls (Start / Pause / Stop)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_FROST_GREEN_TEXT)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("24h ব্যাকগ্রাউন্ড চ্যানেল মনিটর", color = LXR_FROST_GREEN_TEXT, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(monitorConfig.runState.labelBn, color = LXR_FROST_ACCENT_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("yt_monitor_state_label"))
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MonitorMode.entries.forEach { m ->
          FilterChip(
            selected = monitorConfig.mode == m,
            onClick = {
              monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, monitorConfig.copy(mode = m))
            },
            modifier = Modifier.testTag("yt_monitor_mode_${m.name}"),
            label = { Text(m.labelBn, fontSize = 10.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = LXR_GLOW_BLUE,
              selectedLabelColor = Color.White,
              containerColor = LXR_FROST_CHIP_BG,
              labelColor = LXR_FROST_NAVY,
            ),
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(15, 60, 180).forEach { mins ->
          FilterChip(
            selected = monitorConfig.intervalMinutes == mins,
            onClick = {
              monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, monitorConfig.copy(intervalMinutes = mins))
            },
            label = { Text("${mins}m", fontSize = 11.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = LXR_FROST_GREEN_TEXT,
              selectedLabelColor = Color.White,
              containerColor = LXR_FROST_CHIP_BG,
              labelColor = LXR_FROST_NAVY,
            ),
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("শুধু Wi-Fi তে চেক", color = LXR_FROST_NAVY, fontSize = 11.5.sp)
        LxrGlossySwitch(
          checked = monitorConfig.wifiOnly,
          onCheckedChange = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, monitorConfig.copy(wifiOnly = it))
          },
        )
        Text("ব্যাটারি গার্ড", color = LXR_FROST_NAVY, fontSize = 11.5.sp)
        LxrGlossySwitch(
          checked = monitorConfig.batteryGuard,
          onCheckedChange = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, monitorConfig.copy(batteryGuard = it))
          },
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(
              ctx,
              monitorConfig.copy(enabled = true, runState = MonitorRunState.RUNNING),
            )
          },
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_monitor_start_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = LXR_FROST_GREEN_TEXT, contentColor = Color.White),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
          Text("Start", fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        OutlinedButton(
          onClick = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(
              ctx,
              monitorConfig.copy(enabled = true, runState = MonitorRunState.PAUSED),
            )
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_AMBER_TEXT.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_monitor_pause_btn"),
        ) {
          Icon(Icons.Filled.Pause, contentDescription = null, tint = LXR_FROST_AMBER_TEXT, modifier = Modifier.size(16.dp))
          Text("Pause", color = LXR_FROST_AMBER_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
          onClick = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(
              ctx,
              monitorConfig.copy(enabled = false, runState = MonitorRunState.STOPPED),
            )
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, LXR_FROST_RED_TEXT.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = LXR_FROST_WHITE),
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_monitor_stop_btn"),
        ) {
          Icon(Icons.Filled.Stop, contentDescription = null, tint = LXR_FROST_RED_TEXT, modifier = Modifier.size(16.dp))
          Text("Stop", color = LXR_FROST_RED_TEXT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
      }
      Text("শেষ চেক: ${monitorConfig.lastCheckAtDhaka} — ${monitorConfig.lastCheckSummaryBn}", color = LXR_FROST_SUBTEXT, fontSize = 10.5.sp)
    }

    if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LXR_GLOW_BLUE)
    if (actionStatusMsg.isNotBlank()) {
      Text(actionStatusMsg, color = LXR_FROST_ACCENT_TEXT, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
  }
}
