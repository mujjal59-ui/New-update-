package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CameraPillPosition
import com.example.data.LxrPersonalityMode
import com.example.data.OverlayDisplayMode
import com.example.data.RiyaState
import com.example.data.Store
import com.example.data.WakeSensitivity
import com.example.data.WifeSubPersonality
import com.example.service.LxrEdgeGlowAndPillOverlay
import com.example.service.LxrUtilitiesRepository
import kotlin.math.roundToInt

data class PersonalityModeVisualSpec(
  val icon: ImageVector,
  val glowColors: List<Color>,
  val accentColor: Color,
)

fun personalityModeVisualSpec(mode: LxrPersonalityMode): PersonalityModeVisualSpec =
  when (mode) {
    LxrPersonalityMode.CARE ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Favorite,
        glowColors = listOf(Color(0xFF00F0FF), Color(0xFFFF3D8A), Color(0xFF3B82F6)),
        accentColor = Color(0xFF00F0FF),
      )
    LxrPersonalityMode.EXTRA_CARING ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.VolunteerActivism,
        glowColors = listOf(Color(0xFFFF4D94), Color(0xFFA855F7), Color(0xFF00F0FF)),
        accentColor = Color(0xFFFF4D94),
      )
    LxrPersonalityMode.BOSS ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Shield,
        glowColors = listOf(Color(0xFFF59E0B), Color(0xFF00F0FF), Color(0xFFEF4444)),
        accentColor = Color(0xFFF59E0B),
      )
    LxrPersonalityMode.FRIEND ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.EmojiEmotions,
        glowColors = listOf(Color(0xFF00E676), Color(0xFF00F0FF), Color(0xFF8B5CF6)),
        accentColor = Color(0xFF00E676),
      )
    LxrPersonalityMode.GIRLFRIEND ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Favorite,
        glowColors = listOf(Color(0xFFFF2E93), Color(0xFFD946EF), Color(0xFF8B5CF6)),
        accentColor = Color(0xFFFF4DA6),
      )
    LxrPersonalityMode.BADASS ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Bolt,
        glowColors = listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFF8B5CF6)),
        accentColor = Color(0xFFFB7185),
      )
    LxrPersonalityMode.FLIRTY_SWAG ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.AutoAwesome,
        glowColors = listOf(Color(0xFFEC4899), Color(0xFF00F0FF), Color(0xFFA855F7)),
        accentColor = Color(0xFFF472B6),
      )
    LxrPersonalityMode.FILMY ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Movie,
        glowColors = listOf(Color(0xFFEAB308), Color(0xFFEC4899), Color(0xFF6366F1)),
        accentColor = Color(0xFFFACC15),
      )
    LxrPersonalityMode.MIRCHI ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.LocalFireDepartment,
        glowColors = listOf(Color(0xFFFF5722), Color(0xFFFF1744), Color(0xFFF59E0B)),
        accentColor = Color(0xFFFF6D00),
      )
    LxrPersonalityMode.NEXUS ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Psychology,
        glowColors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF06B6D4)),
        accentColor = Color(0xFF38BDF8),
      )
    LxrPersonalityMode.AURA ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Spa,
        glowColors = listOf(Color(0xFF2DD4BF), Color(0xFF818CF8), Color(0xFF38BDF8)),
        accentColor = Color(0xFF2DD4BF),
      )
    LxrPersonalityMode.VORTEX ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.RocketLaunch,
        glowColors = listOf(Color(0xFFA855F7), Color(0xFF00F0FF), Color(0xFF22D3EE)),
        accentColor = Color(0xFFC084FC),
      )
    LxrPersonalityMode.DEVIL ->
      PersonalityModeVisualSpec(
        icon = Icons.Filled.Whatshot,
        glowColors = listOf(Color(0xFFFF1744), Color(0xFF9333EA), Color(0xFFF97316)),
        accentColor = Color(0xFFFF1744),
      )
  }

@Composable
fun PersonalityModeGlowIconBadge(
  spec: PersonalityModeVisualSpec,
  selected: Boolean,
  contentDescription: String,
  modifier: Modifier = Modifier,
) {
  val topCol = spec.glowColors.firstOrNull() ?: spec.accentColor
  val botCol = spec.glowColors.getOrElse(1) { spec.accentColor }
  Box(
    modifier =
      modifier
        .size(44.dp)
        .lxrAnimatedGlowBorder(
          cornerRadiusDp = 15.dp,
          colors = spec.glowColors,
          strokeWidthDp = if (selected) 2.1.dp else 1.2.dp,
        )
        .clip(RoundedCornerShape(15.dp))
        .background(
          Brush.linearGradient(
            colors = listOf(
              topCol.copy(alpha = if (selected) 1f else 0.85f),
              botCol.copy(alpha = if (selected) 1f else 0.85f),
            )
          )
        )
        .border(1.dp, Color.White.copy(alpha = 0.72f), RoundedCornerShape(15.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = spec.icon,
      contentDescription = contentDescription,
      tint = Color.White,
      modifier = Modifier.size(21.dp),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualOverlaysPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  BackHandler(onBack = back)

  var glowCfg by remember { mutableStateOf(Store.edgeGlowConfig(ctx)) }
  var pillCfg by remember { mutableStateOf(Store.cameraPillConfig(ctx)) }

  fun saveGlow(next: com.example.data.EdgeGlowConfig) {
    glowCfg = next
    Store.setEdgeGlowConfig(ctx, next)
    LxrEdgeGlowAndPillOverlay.updateLiveOverlays(ctx)
  }

  fun savePill(next: com.example.data.CameraPillConfig) {
    pillCfg = next
    Store.setCameraPillConfig(ctx, next)
    LxrEdgeGlowAndPillOverlay.updateLiveOverlays(ctx)
  }

  val isDark = LocalLxrDarkTheme.current
  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("visual_overlays_page")
        .lxrPageBackground()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      SubPageTopBar(
        title = "Edge Glow & Camera Pill",
        icon = Icons.Filled.AutoAwesome,
        iconColors = listOf(CYBER_CYAN, CYBER_PURPLE),
        onBack = back,
        onNavigate = onNavigate,
      )
    }

    // Edge Glow Section
    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
            .lxrAnimatedGlowBorder(
              cornerRadiusDp = 18.dp,
              colors = listOf(CYBER_CYAN, CYBER_BLUE, CYBER_PURPLE),
              strokeWidthDp = 1.25.dp,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("Edge Glow", color = lxrPrimaryInk(), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text("স্ক্রিনের চারপাশে রঙিন আলোর বর্ডার", color = lxrSubInk(), fontSize = 12.sp)
          }
          LxrGlossySwitch(checked = glowCfg.enabled, onCheckedChange = { saveGlow(glowCfg.copy(enabled = it)) })
        }

        Text("When should it glow?", color = lxrAccentInk(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        OverlayDisplayMode.entries.forEach { mode ->
          val selected = glowCfg.displayMode == mode
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .lxrPressBounce()
                .clip(RoundedCornerShape(12.dp))
                .background(
                  when {
                    selected && isDark -> Color(0xFF0F2948)
                    selected -> Color(0xFFD8EBFF)
                    isDark -> Color(0xFF0A1628).copy(alpha = 0.84f)
                    else -> LXR_FROST_CHIP_BG.copy(alpha = 0.65f)
                  }
                )
                .border(1.dp, if (selected) LXR_GLOW_BLUE else LXR_FROST_BLUE.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .clickable { saveGlow(glowCfg.copy(displayMode = mode)) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f)) {
              Text(mode.labelEn, color = if (selected) lxrAccentInk() else lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(mode.labelBn, color = lxrSubInk(), fontSize = 11.sp)
            }
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = lxrAccentInk())
          }
        }

        Text("Colour", color = lxrAccentInk(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Rainbow swatch
          Box(
            modifier =
              Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                  Brush.sweepGradient(
                    listOf(Color.Cyan, Color.Blue, Color.Magenta, Color.Red, Color.Yellow, Color.Green, Color.Cyan)
                  )
                )
                .border(
                  width = if (glowCfg.isRainbow) 3.dp else 1.2.dp,
                  color = if (glowCfg.isRainbow) lxrPrimaryInk() else Color.White.copy(alpha = 0.85f),
                  shape = CircleShape,
                )
                .clickable { saveGlow(glowCfg.copy(isRainbow = true)) },
          )
          // 8 solid preset colors
          LxrEdgeGlowAndPillOverlay.EDGE_GLOW_PALETTE.forEach { (_, argb) ->
            val selected = !glowCfg.isRainbow && glowCfg.colorArgb == argb
            Box(
              modifier =
                Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(Color(argb))
                  .border(
                    width = if (selected) 3.dp else 1.2.dp,
                    color = if (selected) lxrPrimaryInk() else Color.White.copy(alpha = 0.85f),
                    shape = CircleShape,
                  )
                  .clickable { saveGlow(glowCfg.copy(isRainbow = false, colorArgb = argb)) },
            )
          }
        }

        Text("Light: ${glowCfg.brightnessPercent}%", color = lxrPrimaryInk(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(
          value = glowCfg.brightnessPercent.toFloat(),
          onValueChange = { saveGlow(glowCfg.copy(brightnessPercent = it.roundToInt())) },
          valueRange = 15f..100f,
          colors = SliderDefaults.colors(thumbColor = LXR_GLOW_BLUE, activeTrackColor = LXR_GLOW_BLUE, inactiveTrackColor = Color(0xFFCBD5E1)),
        )

        Text("Thickness: ${glowCfg.thicknessDp} dp", color = lxrPrimaryInk(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(
          value = glowCfg.thicknessDp.toFloat(),
          onValueChange = { saveGlow(glowCfg.copy(thicknessDp = it.roundToInt())) },
          valueRange = 4f..24f,
          colors = SliderDefaults.colors(thumbColor = LXR_GLOW_BLUE, activeTrackColor = LXR_GLOW_BLUE, inactiveTrackColor = Color(0xFFCBD5E1)),
        )

        Text("Rainbow speed: ${glowCfg.rainbowSpeedPercent}%", color = lxrPrimaryInk(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(
          value = glowCfg.rainbowSpeedPercent.toFloat(),
          onValueChange = { saveGlow(glowCfg.copy(rainbowSpeedPercent = it.roundToInt())) },
          valueRange = 15f..100f,
          colors = SliderDefaults.colors(thumbColor = LXR_GLOW_BLUE, activeTrackColor = LXR_GLOW_BLUE, inactiveTrackColor = Color(0xFFCBD5E1)),
        )

        Text(
          "Shows the glow for 5 seconds with your current settings, even when LxR is not running.",
          color = lxrSubInk(),
          fontSize = 12.sp,
        )
        LxrGlossyOutlinedButton(
          text = "Test glow (5s)",
          onClick = {
            LxrEdgeGlowAndPillOverlay.testEdgeGlowForSeconds(ctx, 5)
            Toast.makeText(ctx, "৫ সেকেন্ডের জন্য Edge Glow চলছে", Toast.LENGTH_SHORT).show()
          },
          modifier = Modifier.testTag("edge_glow_test_btn"),
        )
      }
    }

    // Camera Pill Section
    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
            .lxrAnimatedGlowBorder(
              cornerRadiusDp = 18.dp,
              colors = listOf(CYBER_PURPLE, CYBER_CYAN, CYBER_BLUE),
              strokeWidthDp = 1.25.dp,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("Camera Pill", color = lxrPrimaryInk(), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text("ফ্রন্ট ক্যামেরা হোল ঘিরে অ্যানিমেটেড ইকুয়ালাইজার ও চোখ", color = lxrSubInk(), fontSize = 12.sp)
          }
          LxrGlossySwitch(checked = pillCfg.enabled, onCheckedChange = { savePill(pillCfg.copy(enabled = it)) })
        }

        CameraPillPosition.entries.forEach { pos ->
          val selected = pillCfg.position == pos
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .lxrPressBounce()
                .clip(RoundedCornerShape(12.dp))
                .background(
                  when {
                    selected && isDark -> Color(0xFF0F2948)
                    selected -> Color(0xFFD8EBFF)
                    isDark -> Color(0xFF0A1628).copy(alpha = 0.84f)
                    else -> LXR_FROST_CHIP_BG.copy(alpha = 0.65f)
                  }
                )
                .border(1.dp, if (selected) LXR_GLOW_BLUE else LXR_FROST_BLUE.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .clickable { savePill(pillCfg.copy(position = pos)) }
                .padding(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(pos.labelEn, color = if (selected) lxrAccentInk() else lxrPrimaryInk(), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
              if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = lxrAccentInk())
            }
            Text(pos.labelBn, color = lxrSubInk(), fontSize = 11.sp)
          }
        }

        Text("Size: ${pillCfg.sizePercent}%", color = lxrPrimaryInk(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(
          value = pillCfg.sizePercent.toFloat(),
          onValueChange = { savePill(pillCfg.copy(sizePercent = it.roundToInt())) },
          valueRange = 70f..140f,
          colors = SliderDefaults.colors(thumbColor = LXR_GLOW_BLUE, activeTrackColor = LXR_GLOW_BLUE, inactiveTrackColor = Color(0xFFCBD5E1)),
        )

        Text("Distance from the top: ${pillCfg.topMarginDp} dp", color = lxrPrimaryInk(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(
          value = pillCfg.topMarginDp.toFloat(),
          onValueChange = { savePill(pillCfg.copy(topMarginDp = it.roundToInt())) },
          valueRange = 0f..140f,
          colors = SliderDefaults.colors(thumbColor = LXR_GLOW_BLUE, activeTrackColor = LXR_GLOW_BLUE, inactiveTrackColor = Color(0xFFCBD5E1)),
        )

        Text(
          "Press Test, then move the sliders: the pill follows at once.",
          color = lxrSubInk(),
          fontSize = 12.sp,
        )
        LxrGlossyOutlinedButton(
          text = "Test pill (6s)",
          onClick = {
            LxrEdgeGlowAndPillOverlay.testPillForSeconds(ctx, 6)
            Toast.makeText(ctx, "৬ সেকেন্ডের জন্য Camera Pill চলছে", Toast.LENGTH_SHORT).show()
          },
          modifier = Modifier.testTag("camera_pill_test_btn"),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileAndPersonalityPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  BackHandler(onBack = back)

  var selectedMode by remember { mutableStateOf(Store.personalityMode(ctx)) }
  var selectedWifeSub by remember { mutableStateOf(Store.wifeSubPersonality(ctx)) }
  var sleeping by remember { mutableStateOf(Store.isSleeping(ctx)) }
  var sensitivity by remember { mutableStateOf(Store.wakeSensitivity(ctx)) }
  var wakeSamples by remember { mutableStateOf(LxrUtilitiesRepository.loadWakeSamples(ctx)) }
  var ownerName by remember { mutableStateOf(Store.ownerDisplayName(ctx)) }
  var aiName by remember { mutableStateOf(Store.aiSpokenName(ctx)) }
  var appLabel by remember { mutableStateOf(Store.appBrandName(ctx)) }
  var modeAssistantName by remember { mutableStateOf(Store.personalityAssistantName(ctx, selectedMode)) }
  var modeNickname by remember { mutableStateOf(Store.personalityUserNickname(ctx, selectedMode)) }
  var modeGreeting by remember { mutableStateOf(Store.personalityGreetingStyle(ctx, selectedMode)) }
  var modeCustomInstructions by remember { mutableStateOf(Store.personalityCustomInstructions(ctx, selectedMode)) }

  fun syncModeFields(mode: LxrPersonalityMode) {
    modeAssistantName = Store.personalityAssistantName(ctx, mode)
    modeNickname = Store.personalityUserNickname(ctx, mode)
    modeGreeting = Store.personalityGreetingStyle(ctx, mode)
    modeCustomInstructions = Store.personalityCustomInstructions(ctx, mode)
  }

  val isDark = LocalLxrDarkTheme.current
  val frostFieldColors = lxrNeonTextFieldColors()

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("profile_personality_page")
        .lxrPageBackground()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      SubPageTopBar(
        title = "প্রোফাইল ও ব্যক্তিত্ব মোড",
        icon = Icons.Filled.Person,
        iconColors = listOf(CYBER_RED, CYBER_PURPLE),
        onBack = back,
        onNavigate = onNavigate,
      )
    }

    // Personality Mode Selector Card (Frosted Glass)
    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
            .lxrAnimatedGlowBorder(
              cornerRadiusDp = 18.dp,
              colors = listOf(CYBER_CYAN, CYBER_PURPLE, CYBER_BLUE),
              strokeWidthDp = 1.25.dp,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Personality mode (১৩টি স্বাধীন ব্যক্তিত্ব)", color = lxrPrimaryInk(), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        Text(
          "ভয়েসেও বলতে পারেন \"switch to wife mode\", \"dashing lover mode\", \"devil mode\", \"boss mode\", \"badass mode\", \"nexus mode\", \"aura mode\" বা \"vortex mode\" — প্রতিটি মোডের স্মৃতি ও আচরণ সম্পূর্ণ আলাদা।",
          color = lxrSubInk(),
          fontSize = 12.sp,
        )
        LxrPersonalityMode.entries.forEach { mode ->
          val active = selectedMode == mode
          val spec = personalityModeVisualSpec(mode)
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .lxrPressBounce()
                .testTag("personality_mode_${mode.id}")
                .lxrAnimatedGlowBorder(
                  cornerRadiusDp = 14.dp,
                  colors = spec.glowColors,
                  strokeWidthDp = if (active) 2.1.dp else 0.9.dp,
                )
                .clip(RoundedCornerShape(14.dp))
                .background(
                  when {
                    active && isDark -> Color(0xFF0F2948)
                    active -> Color(0xFFD8EBFF)
                    isDark -> Color(0xFF0A1628).copy(alpha = 0.88f)
                    else -> Color.White.copy(alpha = 0.88f)
                  }
                )
                .clickable {
                  selectedMode = mode
                  Store.activatePersonalityModeAndSyncExecution(ctx, mode)
                  syncModeFields(mode)
                  RiyaState.live?.reconnectPreservingMemory("ব্যক্তিত্ব: ${mode.titleEn}")
                  Toast.makeText(ctx, "ব্যক্তিত্ব: ${mode.titleBn} সক্রিয় ✓", Toast.LENGTH_SHORT).show()
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            PersonalityModeGlowIconBadge(
              spec = spec,
              selected = active,
              contentDescription = mode.titleEn,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
              val activeTag =
                if (mode == LxrPersonalityMode.EXTRA_CARING) {
                  "${mode.titleEn} • ${selectedWifeSub.titleBn}"
                } else {
                  "${mode.titleEn} • ${mode.titleBn}"
                }
              Text(
                activeTag,
                color = if (active) lxrAccentInk() else lxrPrimaryInk(),
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
              )
              Text(mode.subtitleBn, color = lxrSubInk(), fontSize = 11.sp)
            }
            if (active) {
              Icon(Icons.Filled.Check, contentDescription = "সক্রিয়", tint = lxrAccentInk())
            }
          }
          if (mode == LxrPersonalityMode.EXTRA_CARING && selectedMode == LxrPersonalityMode.EXTRA_CARING) {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(start = 8.dp, top = 4.dp, bottom = 4.dp)
                  .lxrFrostedCard(cornerRadius = 16.dp, glowColor = Color(0xFFEC4899))
                  .padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                "Wife Mode — ৫টি সাব-পার্সোনালিটি নির্বাচন করো:",
                color = Color(0xFFBE185D),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
              )
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                WifeSubPersonality.entries.forEach { sub ->
                  val subSelected = selectedWifeSub == sub
                  FilterChip(
                    selected = subSelected,
                    onClick = {
                      selectedMode = LxrPersonalityMode.EXTRA_CARING
                      selectedWifeSub = sub
                      Store.selectWifeSubPersonalityAndSync(ctx, sub)
                      syncModeFields(LxrPersonalityMode.EXTRA_CARING)
                      RiyaState.live?.reconnectPreservingMemory("Wife: ${sub.titleEn}")
                      Toast.makeText(ctx, "Wife Mode — ${sub.titleBn} সক্রিয় ✓", Toast.LENGTH_SHORT).show()
                    },
                    label = {
                      Text(
                        "${sub.titleEn} • ${sub.titleBn}",
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                    modifier = Modifier.testTag("wife_sub_chip_${sub.id}"),
                    colors = lxrNeonChipColors(selectedColor = Color(0xFFDB2777)),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Sleep & 5-Sample Wake Trainer
    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_SKY)
            .lxrAnimatedGlowBorder(
              cornerRadiusDp = 18.dp,
              colors = listOf(CYBER_PURPLE, CYBER_RED, CYBER_CYAN),
              strokeWidthDp = 1.2.dp,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          if (sleeping) "অবস্থা: Sleep Mode (\"Hey LxR\" বললেই জাগবে)"
          else "অবস্থা: Active Awake Mode",
          color = if (sleeping) lxrAmberInk() else lxrGreenInk(),
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              sleeping = !sleeping
              Store.setSleeping(ctx, sleeping)
            },
            modifier = Modifier.weight(1f).height(48.dp).lxrPressBounce().testTag("sleep_toggle_btn"),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (sleeping) Color(0xFF059669) else Color(0xFF6D28D9),
                contentColor = Color.White,
              ),
          ) {
            Icon(
              if (sleeping) Icons.Filled.WbSunny else Icons.Filled.Nightlight,
              contentDescription = null,
            )
            Spacer(Modifier.width(4.dp))
            Text(
              if (sleeping) "Hey LxR (Wake)" else "Sleep LxR",
              fontWeight = FontWeight.Bold,
            )
          }
          OutlinedButton(
            onClick = {
              wakeSamples = LxrUtilitiesRepository.recordWakeSample(ctx, "Hey LxR", 0.68f)
              Toast.makeText(ctx, "ওয়েক স্যাম্পল রেকর্ড হয়েছে (${wakeSamples.size}/5)", Toast.LENGTH_SHORT).show()
            },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f).height(48.dp).lxrPressBounce().testTag("wake_trainer_sample_btn"),
            colors = lxrNeonOutlinedButtonColors(),
          ) {
            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = lxrAccentInk(), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
              "স্যাম্পল (${wakeSamples.size}/5)",
              color = lxrAccentInk(),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          WakeSensitivity.entries.forEach { s ->
            FilterChip(
              selected = sensitivity == s,
              onClick = {
                sensitivity = s
                Store.setWakeSensitivity(ctx, s)
              },
              label = { Text(s.labelBn, fontSize = 12.sp) },
              colors = lxrNeonChipColors(),
            )
          }
        }
      }
    }

    // Per-Personality Customization, Live Preview & Reset
    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag("personality_customization_card")
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = Color(0xFFEC4899))
            .lxrAnimatedGlowBorder(
              cornerRadiusDp = 18.dp,
              colors = listOf(Color(0xFFFF2E93), CYBER_CYAN, CYBER_PURPLE),
              strokeWidthDp = 1.2.dp,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "সক্রিয় মোড কাস্টমাইজেশন (${selectedMode.titleEn})",
          color = lxrPrimaryInk(),
          fontWeight = FontWeight.ExtraBold,
          fontSize = 14.sp,
        )
        OutlinedTextField(
          value = modeAssistantName,
          onValueChange = {
            modeAssistantName = it
            Store.setPersonalityAssistantName(ctx, selectedMode, it)
          },
          label = { Text("মোডের এআই নাম (যেমন: Muskan / Yesmin / LxR)") },
          modifier = Modifier.fillMaxWidth().testTag("personality_assistant_name_input"),
          singleLine = true,
          colors = frostFieldColors,
        )
        OutlinedTextField(
          value = modeNickname,
          onValueChange = {
            modeNickname = it
            Store.setPersonalityUserNickname(ctx, selectedMode, it)
          },
          label = {
            Text(
              when (selectedMode) {
                LxrPersonalityMode.GIRLFRIEND -> "তোমার ডাকনাম (ডিফল্ট: জান)"
                LxrPersonalityMode.FRIEND -> "তোমার ডাকনাম (ডিফল্ট: বন্ধু)"
                LxrPersonalityMode.DEVIL -> "তোমার ডাকনাম (ডিফল্ট: দোস্ত)"
                else -> "তোমার ডাকনাম (ডিফল্ট: বস)"
              },
            )
          },
          modifier = Modifier.fillMaxWidth().testTag("personality_nickname_input"),
          singleLine = true,
          colors = frostFieldColors,
        )
        OutlinedTextField(
          value = modeGreeting,
          onValueChange = {
            modeGreeting = it
            Store.setPersonalityGreetingStyle(ctx, selectedMode, it)
          },
          label = { Text("গ্রিটিং স্টাইল ({nickname} ও {assistant} ব্যবহার করা যাবে)") },
          modifier = Modifier.fillMaxWidth().testTag("personality_greeting_input"),
          maxLines = 2,
          colors = frostFieldColors,
        )
        OutlinedTextField(
          value = modeCustomInstructions,
          onValueChange = {
            modeCustomInstructions = it
            Store.setPersonalityCustomInstructions(ctx, selectedMode, it)
          },
          label = { Text("কাস্টম নির্দেশনা (${selectedMode.titleEn}-এর আচরণ)") },
          modifier = Modifier.fillMaxWidth().testTag("personality_custom_instructions_input"),
          minLines = 2,
          maxLines = 4,
          colors = frostFieldColors,
        )
        val previewText = Store.buildFormattedGreeting(ctx, selectedMode)
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(lxrInnerCardBrush(), RoundedCornerShape(12.dp))
              .border(1.dp, LXR_FROST_BLUE, RoundedCornerShape(12.dp))
              .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text("Live Preview:", color = lxrAccentInk(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
          Text(
            previewText,
            color = lxrPrimaryInk(),
            fontSize = 12.5.sp,
            modifier = Modifier.testTag("personality_live_preview_text"),
          )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              Store.setPersonalityAssistantName(ctx, selectedMode, modeAssistantName)
              Store.setPersonalityUserNickname(ctx, selectedMode, modeNickname)
              Store.setPersonalityGreetingStyle(ctx, selectedMode, modeGreeting)
              Store.setPersonalityCustomInstructions(ctx, selectedMode, modeCustomInstructions)
              com.example.data.RiyaState.live?.reconnectPreservingMemory("মোড সেটিংস: ${selectedMode.titleEn}")
              Toast.makeText(ctx, "${selectedMode.titleEn} কাস্টমাইজেশন সেভ হয়েছে ✓", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.weight(1f).height(48.dp).lxrPressBounce().testTag("personality_apply_custom_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDB2777), contentColor = Color.White),
          ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("সেভ ও প্রয়োগ", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          OutlinedButton(
            onClick = {
              Store.resetPersonalityCustomizationToDefault(ctx, selectedMode)
              syncModeFields(selectedMode)
              Toast.makeText(ctx, "${selectedMode.titleEn} ডিফল্টে রিসেট হয়েছে ✓", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.height(48.dp).lxrPressBounce().testTag("personality_reset_default_btn"),
            colors = lxrNeonOutlinedButtonColors(),
          ) {
            Text("Reset Default", color = lxrAccentInk(), fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }
      }
    }

    // Profile Names
    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .lxrFrostedCard(cornerRadius = 18.dp, glowColor = LXR_GLOW_BLUE)
            .lxrAnimatedGlowBorder(
              cornerRadiusDp = 18.dp,
              colors = listOf(CYBER_BLUE, CYBER_CYAN, CYBER_PURPLE),
              strokeWidthDp = 1.2.dp,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("নাম ও ব্র্যান্ড কাস্টমাইজেশন", color = lxrPrimaryInk(), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        OutlinedTextField(
          value = ownerName,
          onValueChange = {
            ownerName = it
            Store.setOwnerDisplayName(ctx, it)
          },
          label = { Text("তোমার ডাকনাম (ডিফল্ট: বস)") },
          modifier = Modifier.fillMaxWidth().testTag("owner_name_input"),
          singleLine = true,
          colors = frostFieldColors,
        )
        OutlinedTextField(
          value = aiName,
          onValueChange = {
            aiName = it
            Store.setAiSpokenName(ctx, it)
          },
          label = { Text("এআই-এর নাম (ডিফল্ট: LxR)") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          colors = frostFieldColors,
        )
        OutlinedTextField(
          value = appLabel,
          onValueChange = {
            appLabel = it
            Store.setAppBrandName(ctx, it)
          },
          label = { Text("অ্যাপ হেডার লেবেল (ডিফল্ট: LXR--AI)") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          colors = frostFieldColors,
        )
        Button(
          onClick = {
            Store.setOwnerDisplayName(ctx, ownerName)
            Store.setAiSpokenName(ctx, aiName)
            Store.setAppBrandName(ctx, appLabel)
            com.example.data.RiyaState.live?.reconnectPreservingMemory("নাম পরিবর্তন: $ownerName / $aiName")
            Toast.makeText(ctx, "নাম ও ব্র্যান্ড সেভ ও লাইভ প্রয়োগ হয়েছে ✓", Toast.LENGTH_SHORT).show()
          },
          modifier = Modifier.fillMaxWidth().height(48.dp).lxrPressBounce().testTag("profile_apply_names_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = LXR_GLOW_BLUE, contentColor = Color.White),
        ) {
          Icon(Icons.Filled.Check, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text("নাম সেভ ও লাইভ কথা বলায় প্রয়োগ করুন", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
