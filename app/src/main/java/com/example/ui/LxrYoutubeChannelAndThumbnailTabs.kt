package com.example.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Store
import com.example.service.AgentTaskStatus
import com.example.service.ChannelAccessMode
import com.example.service.ChannelMonitorConfig
import com.example.service.DiscoveredYoutubeChannel
import com.example.service.LxrYoutubeChannelEngine
import com.example.service.MasterAgentMissionReport
import com.example.service.MonitorMode
import com.example.service.MonitorRunState
import com.example.service.NextVideoPlanDraft
import com.example.service.OAuthTokenStore
import com.example.service.OwnerAnalyticsReport
import com.example.service.PublicChannelAnalysisResult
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
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = CYBER_CYAN,
    unfocusedBorderColor = Color(0xFF475073),
    focusedLabelColor = CYBER_CYAN,
    unfocusedLabelColor = Color(0xFFAAB4D0),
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
        .clip(RoundedCornerShape(16.dp))
        .background(CYBER_CARD)
        .border(1.dp, CYBER_CYAN.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Image, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Pro Thumbnail Studio (1280×720 • 16:9 • <=2MB)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      }

      OutlinedTextField(
        value = topic,
        onValueChange = { topic = it },
        modifier = Modifier.fillMaxWidth().testTag("thumb_topic_input"),
        label = { Text("ভিডিও টাইটেল / থাম্বনেইল বিষয়") },
        singleLine = true,
        colors = fieldColors,
      )

      OutlinedTextField(
        value = customHook,
        onValueChange = { customHook = it },
        modifier = Modifier.fillMaxWidth().testTag("thumb_hook_input"),
        label = { Text("সংক্ষিপ্ত হুক টেক্সট (৩-৫ শব্দ, ঐচ্ছিক)") },
        singleLine = true,
        colors = fieldColors,
      )

      Text("স্টাইল:", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ThumbnailStylePreset.entries.forEach { preset ->
          FilterChip(
            selected = selectedStyle == preset,
            onClick = { selectedStyle = preset },
            modifier = Modifier.testTag("thumb_style_${preset.name}"),
            label = { Text(preset.labelBn, fontSize = 10.5.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CYBER_CYAN,
              selectedLabelColor = Color.Black,
              labelColor = Color.White,
            ),
          )
        }
      }

      Text("ইঞ্জিন ও ফরম্যাট:", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
              selectedContainerColor = CYBER_PURPLE,
              selectedLabelColor = Color.White,
              labelColor = Color(0xFFCBD5E1),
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
              selectedContainerColor = CYBER_GREEN,
              selectedLabelColor = Color.Black,
              labelColor = Color(0xFFCBD5E1),
            ),
          )
        }
        OutlinedButton(
          onClick = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("pick_thumb_ref_photo_btn"),
        ) {
          Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = CYBER_AMBER, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (refPhotoUri != null) "ছবি বদলান ✓" else "ফটো দিন",
            color = CYBER_AMBER,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      Button(
        onClick = { runGenerateThumbnails() },
        enabled = !loading,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("thumb_generate_3_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN, contentColor = Color.Black),
      ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          if (loading) "৩টি থাম্বনেইল তৈরি হচ্ছে…" else "৩টি থাম্বনেইল তৈরি করুন (A/B/C)",
          fontWeight = FontWeight.Bold,
        )
      }
      if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CYBER_CYAN)
    }

    val batch = batchResult
    if (batch != null && !batch.succeeded && !batch.errorMessageBn.isNullOrBlank()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("thumb_error_banner")
          .clip(RoundedCornerShape(14.dp))
          .background(CYBER_RED.copy(alpha = 0.16f))
          .border(1.dp, CYBER_RED, RoundedCornerShape(14.dp))
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Warning, contentDescription = null, tint = CYBER_RED, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(batch.errorMessageBn, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { runGenerateThumbnails() },
            enabled = !loading,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("thumb_retry_btn"),
          ) {
            Text("পুনরায় চেষ্টা করুন", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
          Button(
            onClick = {
              selectedEngine = ThumbnailEngineChoice.LOCAL_STUDIO_COMPOSER
              runGenerateThumbnails()
            },
            enabled = !loading,
            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("thumb_fallback_local_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = CYBER_GREEN, contentColor = Color.Black),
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
private fun ThumbnailConceptCard(
  concept: ThumbnailConceptResult,
  onRegenerate: () -> Unit,
) {
  val previewBitmap by produceState<ImageBitmap?>(initialValue = null, concept.filePath) {
    value = withContext(Dispatchers.IO) {
      decodeSampledThumbnail(concept.filePath, maxDim = 640)?.asImageBitmap()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("thumb_concept_card_${concept.conceptTag}")
      .clip(RoundedCornerShape(16.dp))
      .background(Color(0xFF0C152B))
      .border(1.dp, CYBER_GREEN.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
      Text("Concept ${concept.conceptTag} • ${concept.headlineBn}", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
      Text(
        "${concept.width}×${concept.height} • ${(concept.fileSizeBytes / 1024L)}KB",
        color = if (concept.youtubeCompliant) CYBER_GREEN else CYBER_AMBER,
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
          .clip(RoundedCornerShape(10.dp))
          .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp)),
      )
    }
    Text("ইঞ্জিন: ${concept.engineUsedLabel} • ফরম্যাট: ${concept.format.name}", color = Color(0xFFCBD5E1), fontSize = 10.5.sp)
    Text("সেভ ফাইল: ${concept.filePath}", color = Color(0xFF94A3B8), fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    OutlinedButton(
      onClick = onRegenerate,
      modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
    ) {
      Icon(Icons.Filled.Refresh, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("পুনরায় তৈরি করুন", color = CYBER_CYAN, fontSize = 11.5.sp)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YoutubeChannelManagerTabContent(
  handoff: VideoToSeoHandoff?,
) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()

  var channelUrlInput by remember { mutableStateOf("") }
  var publicAnalysis by remember { mutableStateOf<PublicChannelAnalysisResult?>(null) }
  var oauthStatus by remember { mutableStateOf(OAuthTokenStore.getStatus(ctx)) }
  var discoveredChannels by remember { mutableStateOf(OAuthTokenStore.getDiscoveredChannels(ctx)) }
  var cloudAuth by remember { mutableStateOf(com.example.data.LxrCloudAuthManager.currentAuthSnapshot(ctx)) }
  var analyticsReport by remember { mutableStateOf<OwnerAnalyticsReport?>(null) }
  var draftPlan by remember { mutableStateOf<NextVideoPlanDraft?>(null) }
  var masterReport by remember { mutableStateOf<MasterAgentMissionReport?>(null) }
  var expandedAgentCode by remember { mutableStateOf<String?>(null) }
  var monitorConfig by remember { mutableStateOf(LxrYoutubeChannelEngine.loadMonitorConfig(ctx)) }
  var actionStatusMsg by remember { mutableStateOf("") }
  var loading by remember { mutableStateOf(false) }

  // Upload & Comment Reply confirmation states
  var uploadTitle by remember { mutableStateOf(handoff?.projectTitle ?: "") }
  var uploadPrivacy by remember { mutableStateOf("private") }
  var replyCommentId by remember { mutableStateOf("") }
  var replyText by remember { mutableStateOf("") }
  var pendingConfirmAction by remember { mutableStateOf<String?>(null) }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = CYBER_CYAN,
    unfocusedBorderColor = Color(0xFF475073),
    focusedLabelColor = CYBER_CYAN,
    unfocusedLabelColor = Color(0xFFAAB4D0),
  )

  if (pendingConfirmAction != null) {
    val act = pendingConfirmAction!!
    AlertDialog(
      onDismissRequest = { pendingConfirmAction = null },
      containerColor = Color(0xFF171C30),
      titleContentColor = Color.White,
      textContentColor = Color(0xFFD5DCF0),
      title = {
        Text(
          if (act == "upload") "YouTube ভিডিও আপলোড নিশ্চিত করুন" else "কমেন্ট রিপ্লাই নিশ্চিত করুন",
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          if (act == "upload") {
            "শিরোনাম: '${uploadTitle.ifBlank { "LXR Studio Video" }}'\nPrivacy: $uploadPrivacy\nআপনি কি সত্যিই আপনার সংযুক্ত YouTube চ্যানেলে এটি আপলোড করতে চান?"
          } else {
            "Comment ID: $replyCommentId\nউত্তর: \"$replyText\"\nআপনি কি সত্যিই পাবলিক রিপ্লাই পোস্ট করতে চান?"
          }
        )
      },
      confirmButton = {
        Button(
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
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_RED),
        ) {
          Text("হ্যাঁ, নিশ্চিত", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingConfirmAction = null }) {
          Text("বাতিল", color = Color(0xFF94A3B8))
        }
      },
    )
  }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("youtube_channel_tab_content"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Scope Truthfulness Badge + 9-Line Connection Truth Matrix
    val mode = if (oauthStatus.connected) ChannelAccessMode.OWNER_OAUTH_AUTHORIZED else ChannelAccessMode.PUBLIC_URL_ANALYSIS
    val truthMatrix = remember(oauthStatus, cloudAuth) {
      LxrYoutubeChannelEngine.buildConnectionTruthMatrix(ctx)
    }
    val disabledReasons = remember(oauthStatus, handoff?.mp4Path) {
      LxrYoutubeChannelEngine.evaluateActionDisabledReasons(ctx, handoff?.mp4Path.orEmpty())
    }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("channel_access_mode_badge")
        .clip(RoundedCornerShape(12.dp))
        .background(if (oauthStatus.connected) CYBER_GREEN.copy(alpha = 0.14f) else CYBER_BLUE.copy(alpha = 0.16f))
        .border(1.dp, if (oauthStatus.connected) CYBER_GREEN else CYBER_CYAN, RoundedCornerShape(12.dp))
        .padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = if (oauthStatus.connected) CYBER_GREEN else CYBER_CYAN, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Column {
        Text("মোড: ${mode.labelBn}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(
          if (oauthStatus.connected) "সংযুক্ত চ্যানেল: ${oauthStatus.channelTitle.ifBlank { oauthStatus.channelId }}"
          else "পাবলিক URL বিশ্লেষণে শুধুমাত্র প্রদর্শিত ডেটা দেখা যায়; প্রাইভেট অ্যানালিটিক্স ও আপলোডের জন্য Owner OAuth প্রয়োজন।",
          color = Color(0xFFCBD5E1),
          fontSize = 10.5.sp,
          lineHeight = 14.sp,
        )
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("yt_connection_truth_matrix")
        .clip(RoundedCornerShape(12.dp))
        .background(Color(0xFF09132B))
        .border(1.dp, Color(0xFF283A63), RoundedCornerShape(12.dp))
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text("সংযোগ সত্যতা ম্যাট্রিক্স (Connection Truth Matrix)", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
      truthMatrix.rows.forEach { row ->
        Text(
          "${if (row.granted) "✓" else "•"} ${row.labelBn}: ${row.statusTextBn}",
          color = if (row.granted) CYBER_GREEN else Color(0xFFCBD5E1),
          fontSize = 10.sp,
          lineHeight = 14.sp,
        )
      }
    }

    // 1. Public Channel URL Analyzer
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(CYBER_CARD)
        .border(1.dp, CYBER_BLUE.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("Public Channel URL বিশ্লেষণ (Read-Only)", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      OutlinedTextField(
        value = channelUrlInput,
        onValueChange = { channelUrlInput = it },
        modifier = Modifier.fillMaxWidth().testTag("yt_public_url_input"),
        label = { Text("YouTube Channel URL / @handle / UC...") },
        singleLine = true,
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("yt_analyze_public_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = CYBER_BLUE, contentColor = Color.White),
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
            .background(Color(0xFF0A1229))
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text("${pa.channelTitle} (${pa.resolvedChannelId.ifBlank { pa.handleOrSlug }})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          Text("সাবস্ক্রাইবার: ${pa.subscriberCountLabel} • মোট ভিউ: ${pa.totalViewsLabel}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
          Text("ভিডিও সংখ্যা: ${pa.videoCountLabel} • আপলোড গতি: ${pa.uploadCadenceLabel}", color = CYBER_CYAN, fontSize = 11.sp)
          if (pa.recentVideos.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("সাম্প্রতিক পাবলিক ভিডিও (${pa.recentVideos.size}টি):", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            pa.recentVideos.take(4).forEach { v ->
              Text("• ${v.title}", color = Color(0xFFB7C4E0), fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }

    // 2. 1-Tap Google Sign-In Connect (Zero Technical OAuth Hassle) + Analytics + AI Draft Plan
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(CYBER_CARD)
        .border(1.dp, CYBER_PURPLE.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("১-ট্যাপ Google Connect ও চ্যানেল অ্যানালিটিক্স", color = CYBER_PURPLE, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      Text(
        text = when {
          oauthStatus.connected -> "YouTube চ্যানেল অনুমোদিত ✓ (${oauthStatus.channelTitle.ifBlank { oauthStatus.channelId }})"
          cloudAuth.signedIn -> "Google অ্যাকাউন্ট সংযুক্ত ✓ (${cloudAuth.email.ifBlank { cloudAuth.displayName }}) — ক্লাউড রিপোর্ট সিঙ্ক সক্রিয়; প্রাইভেট YouTube অ্যানালিটিক্স/আপলোডে চ্যানেল স্কোপ অনুমতি প্রয়োজন।"
          else -> "কোনো জটিল সেটআপ ছাড়াই এক ট্যাপে Google অ্যাকাউন্ট যুক্ত করে আপনার চ্যানেল রিপোর্ট ও এজেন্ট ডেটা নিরাপদে সংরক্ষণ করুন।"
        },
        color = if (oauthStatus.connected || cloudAuth.signedIn) CYBER_GREEN else Color(0xFFCBD5E1),
        fontSize = 11.sp,
        lineHeight = 15.sp,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        com.example.data.LxrGoogleSignInButton(
          label = if (cloudAuth.signedIn) "অ্যাকাউন্ট যুক্ত আছে ✓" else "Google Connect",
          containerColor = CYBER_GREEN,
          contentColor = Color.Black,
          modifier = Modifier.weight(1f).testTag("yt_oauth_connect_btn"),
        ) { res ->
          res.fold(
            onSuccess = { snap ->
              cloudAuth = snap
              actionStatusMsg = "স্বাগতম বস! ${snap.email.ifBlank { snap.displayName }} সফলভাবে সংযুক্ত হয়েছে ✓"
            },
            onFailure = { err ->
              actionStatusMsg = err.message ?: "Google Sign-In সম্পন্ন হয়নি"
            },
          )
        }
        OutlinedButton(
          onClick = {
            scope.launch {
              val res = LxrYoutubeChannelEngine.disconnectAndRevoke(ctx)
              com.example.data.LxrCloudAuthManager.signOut(ctx)
              oauthStatus = OAuthTokenStore.getStatus(ctx)
              discoveredChannels = emptyList()
              cloudAuth = com.example.data.LxrCloudAuthManager.currentAuthSnapshot(ctx)
              analyticsReport = null
              actionStatusMsg = res.messageBn
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("yt_oauth_disconnect_btn"),
        ) {
          Text("Disconnect", color = CYBER_RED, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = {
            val authRes = LxrYoutubeChannelEngine.buildOAuthAuthorizationUrl(ctx)
            authRes.fold(
              onSuccess = { authUrl ->
                runCatching {
                  ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                  actionStatusMsg = "YouTube OAuth Consent পেজ ব্রাউজারে খোলা হয়েছে।"
                }.onFailure { err ->
                  actionStatusMsg = "ব্রাউজার চালু হয়নি: ${err.message}"
                }
              },
              onFailure = { err ->
                actionStatusMsg = err.message ?: "YouTube OAuth Client ID কনফিগার করা নেই।"
              },
            )
          },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("yt_oauth_consent_btn"),
        ) {
          Text("YouTube OAuth Consent", color = CYBER_CYAN, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = {
            loading = true
            scope.launch {
              val list = LxrYoutubeChannelEngine.discoverAuthorizedChannels(ctx)
              discoveredChannels = list
              oauthStatus = OAuthTokenStore.getStatus(ctx)
              loading = false
              actionStatusMsg =
                if (list.isNotEmpty()) "${list.size}টি অনুমোদিত YouTube চ্যানেল পাওয়া গেছে ✓"
                else "চ্যানেল খুঁজে পাওয়া যায়নি (আগে YouTube OAuth Consent দিন)।"
            }
          },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("yt_discover_channels_btn"),
        ) {
          Text("চ্যানেল খুঁজুন", color = CYBER_AMBER, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }

      if (discoveredChannels.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          discoveredChannels.forEach { ch ->
            FilterChip(
              selected = oauthStatus.channelId == ch.channelId,
              onClick = {
                OAuthTokenStore.selectActiveChannel(ctx, ch.channelId)
                oauthStatus = OAuthTokenStore.getStatus(ctx)
                analyticsReport = LxrYoutubeChannelEngine.cachedOwnerAnalytics
                actionStatusMsg = "সক্রিয় চ্যানেল নির্বাচিত: ${ch.title} ✓"
              },
              modifier = Modifier.testTag("yt_channel_chip_${ch.channelId}"),
              label = { Text(ch.title, fontSize = 10.5.sp) },
            )
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = {
            loading = true
            scope.launch {
              analyticsReport = LxrYoutubeChannelEngine.fetchOwnerChannelAnalytics(ctx)
              loading = false
              actionStatusMsg = analyticsReport?.statusBn.orEmpty()
            }
          },
          modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("yt_fetch_analytics_btn"),
        ) {
          Icon(Icons.Filled.Analytics, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("28d Analytics", color = CYBER_CYAN, fontSize = 11.sp, maxLines = 1)
        }
        OutlinedButton(
          onClick = {
            draftPlan = LxrYoutubeChannelEngine.buildNextVideoContentPlanDraft(
              topicInput = handoff?.projectTitle ?: channelUrlInput.ifBlank { "বাংলা ৩ডি কার্টুন ভিডিও" },
              channelTitle = oauthStatus.channelTitle.ifBlank { publicAnalysis?.channelTitle ?: "LxR YouTube Channel" },
              recentVideos = publicAnalysis?.recentVideos.orEmpty(),
            )
          },
          modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("yt_draft_plan_btn"),
        ) {
          Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CYBER_AMBER, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("AI Content Plan", color = CYBER_AMBER, fontSize = 11.sp, maxLines = 1)
        }
      }

      analyticsReport?.let { rep ->
        Text(
          "📊 ${rep.periodLabel}: Views=${rep.views} • Watch=${rep.watchTimeMinutes} • Subs=${rep.subscribersGained} (${rep.statusBn})",
          color = Color(0xFFDCE6FF),
          fontSize = 11.sp,
        )
      }

      draftPlan?.let { plan ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("yt_draft_plan_card")
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A1229))
            .border(1.dp, CYBER_AMBER.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text("📝 Next Video Draft (Draft Only • Auto-Publish নয়)", color = CYBER_AMBER, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          Text("টাইটেল আইডিয়া: ${plan.suggestedTitleBn}", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
          Text("থাম্বনেইল হুক: ${plan.thumbnailHookBn} • সময়: ${plan.targetUploadWindowBn}", color = CYBER_CYAN, fontSize = 10.5.sp)
          plan.outlinePointsBn.forEach { pt ->
            Text(pt, color = Color(0xFFCBD5E1), fontSize = 10.5.sp)
          }
        }
      }
    }

    // 3. Confirmation-Gated Video Upload & Comment Reply
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(CYBER_CARD)
        .border(1.dp, Color(0xFFFF179E).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("নিরাপদ চ্যানেল ম্যানেজমেন্ট (Confirmation Required)", color = Color(0xFFFF179E), fontWeight = FontWeight.Bold, fontSize = 13.sp)
      OutlinedTextField(
        value = uploadTitle,
        onValueChange = { uploadTitle = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("আপলোড ভিডিও শিরোনাম") },
        singleLine = true,
        colors = fieldColors,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("private", "unlisted", "public").forEach { priv ->
          FilterChip(
            selected = uploadPrivacy == priv,
            onClick = { uploadPrivacy = priv },
            label = { Text(priv, fontSize = 10.5.sp) },
          )
        }
        Spacer(Modifier.weight(1f))
        Button(
          onClick = { pendingConfirmAction = "upload" },
          enabled = disabledReasons.uploadDisabledReasonBn == null && !loading,
          modifier = Modifier.heightIn(min = 48.dp).testTag("yt_upload_video_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF179E)),
        ) {
          Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Upload MP4", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
      disabledReasons.uploadDisabledReasonBn?.let { reason ->
        Text(
          "বাধা/কারণ: $reason",
          color = Color(0xFFFBBF24),
          fontSize = 10.5.sp,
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
          colors = fieldColors,
        )
        OutlinedTextField(
          value = replyText,
          onValueChange = { replyText = it },
          modifier = Modifier.weight(1.4f),
          label = { Text("রিপ্লাই লিখুন") },
          singleLine = true,
          colors = fieldColors,
        )
      }
      OutlinedButton(
        onClick = { pendingConfirmAction = "reply" },
        enabled = replyCommentId.isNotBlank() && replyText.isNotBlank() && oauthStatus.connected,
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("yt_reply_comment_btn"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("কমেন্ট রিপ্লাই পাঠান (কনফার্মেশনসহ)", color = CYBER_CYAN, fontSize = 11.5.sp)
      }
    }

    // 3.5 YouTube Master Agent & 16 Specialist Agents Orchestrator
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .lxrAnimatedGlowBorder(cornerRadiusDp = 16.dp, colors = listOf(CYBER_CYAN, CYBER_PURPLE, CYBER_BLUE))
        .clip(RoundedCornerShape(16.dp))
        .background(CYBER_CARD)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Hub, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          "YouTube Master Agent ও ১৬ স্পেশালিস্ট এজেন্ট",
          color = CYBER_CYAN,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        )
      }
      Text(
        "অডিট, ট্রেন্ড, কীওয়ার্ড, হুক/থাম্বনেইল, রিটেনশন স্ক্রিপ্ট, শর্টস, ভেলোসিটি/আউটলায়ার ও সেফটি গার্ড একত্রে চালায় (চাইলে বিস্তারিত কার্ড ট্যাপ করে দেখুন)।",
        color = Color(0xFFB7C4E0),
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("yt_run_16_agents_btn"),
        colors = ButtonDefaults.buttonColors(containerColor = CYBER_PURPLE, contentColor = Color.White),
      ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("১৬ এজেন্ট মিশন চালান (Master Agent)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }

      masterReport?.let { mr ->
        Text(mr.mergedSummaryBn, color = CYBER_GREEN, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(mr.disclaimerBn, color = Color(0xFFFBBF24), fontSize = 10.5.sp)
        mr.agentTasks.forEach { task ->
          val expanded = expandedAgentCode == task.agent.code
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF0A1229))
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
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
              )
              Text(
                task.status.name,
                color = if (task.status == AgentTaskStatus.NEEDS_APPROVAL) CYBER_AMBER else CYBER_CYAN,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
              )
              Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = "Details",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(16.dp),
              )
            }
            Text(task.summaryBn, color = Color(0xFFCBD5E1), fontSize = 10.5.sp)
            if (expanded) {
              Text(task.technicalDetailBn, color = Color(0xFF94A3B8), fontSize = 10.sp)
            }
          }
        }
      }
    }

    // 3.8 Honest Disclosure of YouTube Studio-Only Features
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("yt_unsupported_api_card")
        .clip(RoundedCornerShape(14.dp))
        .background(Color(0xFF141126))
        .border(1.dp, Color(0xFF4C3A70), RoundedCornerShape(14.dp))
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text("YouTube Studio ওয়েব-অনলি সীমাবদ্ধতা (সৎ তথ্য)", color = CYBER_AMBER, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
      LxrYoutubeChannelEngine.UNSUPPORTED_STUDIO_ONLY_FEATURES_BN.forEach { feat ->
        Text("• ${feat.titleBn}: ${feat.reasonBn}", color = Color(0xFFCBD5E1), fontSize = 10.sp, lineHeight = 14.sp)
      }
    }

    // 4. JobScheduler Channel Monitor Controls (Start / Pause / Stop)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(CYBER_CARD)
        .border(1.dp, CYBER_GREEN.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("24h ব্যাকগ্রাউন্ড চ্যানেল মনিটর", color = CYBER_GREEN, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(monitorConfig.runState.labelBn, color = CYBER_CYAN, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("yt_monitor_state_label"))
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
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("শুধু Wi-Fi তে চেক", color = Color(0xFFD5DEF5), fontSize = 11.5.sp)
        Switch(
          checked = monitorConfig.wifiOnly,
          onCheckedChange = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, monitorConfig.copy(wifiOnly = it))
          },
          colors = SwitchDefaults.colors(checkedTrackColor = CYBER_GREEN),
        )
        Text("ব্যাটারি গার্ড", color = Color(0xFFD5DEF5), fontSize = 11.5.sp)
        Switch(
          checked = monitorConfig.batteryGuard,
          onCheckedChange = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(ctx, monitorConfig.copy(batteryGuard = it))
          },
          colors = SwitchDefaults.colors(checkedTrackColor = CYBER_GREEN),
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
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_monitor_start_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_GREEN, contentColor = Color.Black),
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
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_monitor_pause_btn"),
        ) {
          Icon(Icons.Filled.Pause, contentDescription = null, tint = CYBER_AMBER, modifier = Modifier.size(16.dp))
          Text("Pause", color = CYBER_AMBER, fontSize = 11.sp)
        }
        OutlinedButton(
          onClick = {
            monitorConfig = LxrYoutubeChannelEngine.configureChannelMonitor(
              ctx,
              monitorConfig.copy(enabled = false, runState = MonitorRunState.STOPPED),
            )
          },
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("yt_monitor_stop_btn"),
        ) {
          Icon(Icons.Filled.Stop, contentDescription = null, tint = CYBER_RED, modifier = Modifier.size(16.dp))
          Text("Stop", color = CYBER_RED, fontSize = 11.sp)
        }
      }
      Text("শেষ চেক: ${monitorConfig.lastCheckAtDhaka} — ${monitorConfig.lastCheckSummaryBn}", color = Color(0xFF94A3B8), fontSize = 10.5.sp)
    }

    if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CYBER_CYAN)
    if (actionStatusMsg.isNotBlank()) {
      Text(actionStatusMsg, color = CYBER_CYAN, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
  }
}
