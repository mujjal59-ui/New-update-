package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.LiveVoiceModelOption
import com.example.data.Store

/**
 * Animated rounded-square purple-violet Voice Model button placed right in front of the
 * upper-right potted plant on all 3 home themes, matching the Gemini Live sparkle icon.
 */
@Composable
fun LxrVoiceModelTreeButton(
  activeModelId: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeOption = remember(activeModelId) { Store.liveVoiceModelById(activeModelId) }
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()

  val pressScale by animateFloatAsState(
    targetValue = if (isPressed) 0.90f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "vm_btn_press_scale",
  )

  val inf = rememberInfiniteTransition(label = "voice_model_tree_btn")
  val pulse by inf.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "vm_pulse",
  )
  val sparkleSpin by inf.animateFloat(
    initialValue = -6f,
    targetValue = 6f,
    animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Reverse),
    label = "vm_sparkle_sway",
  )

  val shape = RoundedCornerShape(15.dp)

  Box(
    modifier =
      modifier
        .size(48.dp)
        .scale(pressScale * (1f + pulse * 0.045f))
        .testTag("voice_model_button")
        .semantics { contentDescription = "Voice model: ${activeOption.title}" }
        .shadow((10f + pulse * 8f).dp, shape, spotColor = Color(0xFF8B5CF6))
        .clip(shape)
        .background(
          Brush.linearGradient(
            colors = listOf(Color(0xFF7E3FF2), Color(0xFF6328D9), Color(0xFF4718B3)),
            start = Offset(0f, 0f),
            end = Offset(140f, 140f),
          ),
          shape,
        )
        .border(
          width = 1.6.dp,
          brush =
            Brush.linearGradient(
              listOf(
                Color(0xFF00F0FF).copy(alpha = 0.72f + pulse * 0.25f),
                Color(0xFFA78BFA).copy(alpha = 0.85f),
                Color(0xFF00F0FF).copy(alpha = 0.55f + (1f - pulse) * 0.35f),
              )
            ),
          shape = shape,
        )
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      // Subtle diagonal neon glass sheen
      drawCircle(
        brush =
          Brush.radialGradient(
            listOf(Color(0xFFC4B5FD).copy(alpha = 0.26f + pulse * 0.16f), Color.Transparent),
            center = Offset(w * 0.35f, h * 0.30f),
            radius = w * 0.72f,
          ),
        radius = w * 0.72f,
        center = Offset(w * 0.35f, h * 0.30f),
      )

      // 3 crisp white 4-point Gemini sparkles matching screenshot (IMG_20261122_075600_799)
      rotate(degrees = sparkleSpin, pivot = Offset(w * 0.44f, h * 0.50f)) {
        drawFourPointSparkle(
          center = Offset(w * 0.43f, h * 0.51f),
          radius = w * 0.22f,
          color = Color.White,
        )
      }
      drawFourPointSparkle(
        center = Offset(w * 0.69f, h * 0.31f),
        radius = w * 0.105f,
        color = Color.White.copy(alpha = 0.92f + pulse * 0.08f),
      )
      drawFourPointSparkle(
        center = Offset(w * 0.67f, h * 0.70f),
        radius = w * 0.105f,
        color = Color.White.copy(alpha = 0.88f + (1f - pulse) * 0.12f),
      )
    }
  }
}

private fun DrawScope.drawFourPointSparkle(
  center: Offset,
  radius: Float,
  color: Color,
) {
  val inner = radius * 0.28f
  val path =
    Path().apply {
      moveTo(center.x, center.y - radius)
      quadraticTo(center.x + inner * 0.45f, center.y - inner * 0.45f, center.x + radius, center.y)
      quadraticTo(center.x + inner * 0.45f, center.y + inner * 0.45f, center.x, center.y + radius)
      quadraticTo(center.x - inner * 0.45f, center.y + inner * 0.45f, center.x - radius, center.y)
      quadraticTo(center.x - inner * 0.45f, center.y - inner * 0.45f, center.x, center.y - radius)
      close()
    }
  drawPath(path, color = color)
}

/**
 * Animated "Voice model" selection dialog matching the dark rounded modal design with
 * violet checkmark and golden-amber Close action.
 */
@Composable
fun LxrVoiceModelPopupDialog(
  activeModelId: String,
  onSelectModel: (LiveVoiceModelOption) -> Unit,
  onDismiss: () -> Unit,
  thinkingModeEnabled: Boolean = false,
  onToggleThinkingMode: ((Boolean) -> Unit)? = null,
  jarvisModeEnabled: Boolean = false,
  onToggleJarvisMode: ((Boolean) -> Unit)? = null,
) {
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val selectedOption = remember(activeModelId) { Store.liveVoiceModelById(activeModelId) }
  var localJarvis by androidx.compose.runtime.remember(jarvisModeEnabled) {
    androidx.compose.runtime.mutableStateOf(
      jarvisModeEnabled || Store.isJarvisModeActive(ctx)
    )
  }
  var localThinking by androidx.compose.runtime.remember(thinkingModeEnabled, jarvisModeEnabled) {
    androidx.compose.runtime.mutableStateOf(
      !localJarvis && (thinkingModeEnabled || Store.thinkingModeEnabled(ctx))
    )
  }
  val inf = rememberInfiniteTransition(label = "voice_model_dialog_glow")
  val borderGlow by inf.animateFloat(
    initialValue = 0.45f,
    targetValue = 0.92f,
    animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "vm_dialog_border",
  )

  Dialog(onDismissRequest = onDismiss) {
    val dialogShape = RoundedCornerShape(26.dp)
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .widthIn(max = 380.dp)
          .heightIn(max = 620.dp)
          .testTag("voice_model_dialog")
          .shadow(22.dp, dialogShape, spotColor = Color(0xFF00B8FF))
          .clip(dialogShape)
          .background(
            Brush.verticalGradient(listOf(Color(0xFF0B1C38), Color(0xFF071226))),
            dialogShape,
          )
          .border(
            width = 1.3.dp,
            brush =
              Brush.linearGradient(
                listOf(
                  Color(0xFF00E5FF).copy(alpha = borderGlow * 0.85f),
                  Color(0xFF8B5CF6).copy(alpha = borderGlow),
                  Color(0xFF00E5FF).copy(alpha = borderGlow * 0.72f),
                )
              ),
            shape = dialogShape,
          )
          .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
      Text(
        text = "Select Model",
        color = Color(0xFF38BDF8),
        fontSize = 20.sp,
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 12.dp),
      )

      Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Store.ALL_VOICE_MODEL_OPTIONS.forEachIndexed { index, option ->
          val isSelected = selectedOption.id == option.id && !localThinking && !localJarvis
          val rowShape = RoundedCornerShape(16.dp)
          val rowInteraction = remember { MutableInteractionSource() }
          val rowPressed by rowInteraction.collectIsPressedAsState()
          val rowScale by animateFloatAsState(
            targetValue = if (rowPressed) 0.965f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "vm_row_scale_$index",
          )
          val displayHeadline =
            when (option.id) {
              "gemini_3_1_flash_live" -> "3.1 Flash Live"
              "gemini_3_8_live" -> "3.8 Live"
              else -> option.title
            }
          val subtitleLine =
            when (option.id) {
              "gemini_3_1_flash_live" -> "Default. Thinks a little • ${option.modelId}"
              "gemini_3_8_live" -> "Fast voice • ${option.modelId}"
              else -> "Stable voice • ${option.modelId}"
            }
          val badgeTint =
            when (option.id) {
              "gemini_3_1_flash_live" -> Color(0xFF38BDF8)
              "gemini_3_8_live" -> Color(0xFFA78BFA)
              else -> Color(0xFF34D399)
            }
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .scale(rowScale)
                .heightIn(min = 54.dp)
                .testTag("voice_model_option_$index")
                .clip(rowShape)
                .background(
                  if (isSelected) Color(0xFF15315B) else Color(0xFF0A172F),
                  rowShape,
                )
                .border(
                  1.dp,
                  if (isSelected) badgeTint.copy(alpha = 0.7f) else Color(0xFF1D335B),
                  rowShape,
                )
                .clickable(interactionSource = rowInteraction, indication = null) {
                  localJarvis = false
                  localThinking = false
                  Store.setLxRSelection(ctx, option.modelId)
                  onSelectModel(option)
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .size(34.dp)
                  .clip(RoundedCornerShape(17.dp))
                  .background(badgeTint.copy(alpha = 0.16f))
                  .border(1.2.dp, badgeTint.copy(alpha = 0.75f), RoundedCornerShape(17.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Text("✦", color = badgeTint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = displayHeadline,
                color = if (isSelected) Color(0xFF38BDF8) else Color.White,
                fontSize = 16.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
              )
              Text(
                text = subtitleLine,
                color = Color(0xFF9FB2D6),
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
              )
            }
            if (isSelected) {
              Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Selected",
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        // 3.8 Thinking card matching screenshot (Deeper reasoning, async tools)
        val thinkingShape = RoundedCornerShape(16.dp)
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 54.dp)
              .testTag("voice_model_thinking_option")
              .clip(thinkingShape)
              .background(
                if (localThinking && !localJarvis) Color(0xFF113537) else Color(0xFF0A172F),
                thinkingShape,
              )
              .border(
                1.dp,
                if (localThinking && !localJarvis) Color(0xFF34D399) else Color(0xFF1D335B),
                thinkingShape,
              )
              .clickable {
                val next = !(localThinking && !localJarvis)
                localJarvis = false
                localThinking = next
                if (next) {
                  Store.setLxRSelection(ctx, "gemini-3.8-flash")
                } else {
                  Store.setLxRSelection(ctx, selectedOption.modelId)
                }
                onToggleThinkingMode?.invoke(next)
              }
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Color(0xFF34D399).copy(alpha = 0.16f))
                .border(1.2.dp, Color(0xFF34D399).copy(alpha = 0.78f), RoundedCornerShape(17.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Text("✦", color = Color(0xFF34D399), fontSize = 15.sp, fontWeight = FontWeight.Bold)
          }
          Spacer(Modifier.size(12.dp))
          Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = "3.8 Thinking",
              color = if (localThinking && !localJarvis) Color(0xFF34D399) else Color.White,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Deeper reasoning, async tools • gemini-3.8-flash",
              color = Color(0xFF9FB2D6),
              fontSize = 11.5.sp,
            )
          }
          if (localThinking && !localJarvis) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = "Selected Thinking",
              tint = Color(0xFF34D399),
              modifier = Modifier.size(20.dp),
            )
          }
        }

        // Jarvis Mode (Hybrid Pro): Dual-Model Routing (3.8 Live Voice + 3.8 Flash Heavy Reasoning/Code)
        val jarvisShape = RoundedCornerShape(16.dp)
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 54.dp)
              .testTag("voice_model_jarvis_option")
              .clip(jarvisShape)
              .background(if (localJarvis) Color(0xFF281744) else Color(0xFF0A172F), jarvisShape)
              .border(
                1.2.dp,
                if (localJarvis) Color(0xFFF59E0B) else Color(0xFF3B2C5E),
                jarvisShape,
              )
              .clickable {
                localJarvis = true
                localThinking = false
                Store.setLxRSelection(ctx, Store.JARVIS_OPTION_ID)
                onToggleJarvisMode?.invoke(true)
              }
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Color(0xFFF59E0B).copy(alpha = 0.18f))
                .border(1.2.dp, Color(0xFFF59E0B).copy(alpha = 0.85f), RoundedCornerShape(17.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Text("⚡", color = Color(0xFFF59E0B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
          }
          Spacer(Modifier.size(12.dp))
          Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = "Jarvis Mode (Hybrid Pro)",
              color = if (localJarvis) Color(0xFFFCD34D) else Color.White,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Gemini 3.8 Live (কথা ও কমান্ড) + 3.8 Flash (কোড ও বিশ্লেষণ)",
              color = Color(0xFFD6C8F2),
              fontSize = 11.5.sp,
              lineHeight = 15.sp,
            )
          }
          if (localJarvis) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = "Selected Jarvis Mode",
              tint = Color(0xFFFCD34D),
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      Spacer(Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp).testTag("voice_model_close_btn"),
        ) {
          Text(
            text = "Close",
            color = Color(0xFFF5B041),
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

