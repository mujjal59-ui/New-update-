package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ReplyDelayOption
import com.example.data.ReplyLimitOption

private val PANEL_BORDER = Color.White.copy(alpha = 0.9f)
private val SECTION_BLUE = LXR_FROST_ACCENT_TEXT
private val PILL_SELECTED_BG = Color(0xFFD1FAE5)
private val PILL_SELECTED_BORDER = Color(0xFF059669)
private val PILL_SELECTED_DOT = Color(0xFF10B981)
private val PILL_SELECTED_TEXT = Color(0xFF065F46)
private val PILL_UNSELECTED_BG = LXR_FROST_CHIP_BG
private val PILL_UNSELECTED_BORDER = LXR_FROST_BLUE
private val PILL_UNSELECTED_TEXT = LXR_FROST_NAVY
private val FOOTNOTE_MUTED = LXR_FROST_SUBTEXT

@Composable
fun ReplyDelayLimitPanel(
  selectedDelay: ReplyDelayOption,
  selectedLimit: ReplyLimitOption,
  onSelectDelay: (ReplyDelayOption) -> Unit,
  onSelectLimit: (ReplyLimitOption) -> Unit,
  modifier: Modifier = Modifier,
  dispatchedCount: Int = 0,
  onResetCount: (() -> Unit)? = null,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .testTag("reply_delay_limit_card")
        .lxrFrostedCard(cornerRadius = 20.dp, glowColor = LXR_GLOW_SKY)
        .border(1.2.dp, PANEL_BORDER, RoundedCornerShape(20.dp))
        .padding(18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Reply Delay and Reply Limit",
      color = LXR_FROST_NAVY,
      fontSize = 18.sp,
      fontWeight = FontWeight.ExtraBold,
    )

    Text(
      text = "Reply Delay",
      color = SECTION_BLUE,
      fontSize = 15.sp,
      fontWeight = FontWeight.SemiBold,
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ReplyDelayOption.entries.forEach { option ->
        RadioPillChip(
          label = option.optionLabel,
          selected = selectedDelay == option,
          tag = "reply_delay_option_${option.seconds}",
          onClick = { onSelectDelay(option) },
        )
      }
    }

    Text(
      text = selectedDelay.selectedLabel,
      color = LXR_FROST_NAVY,
      fontSize = 14.5.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.testTag("reply_delay_selected_text"),
    )

    Text(
      text = "Reply Limit",
      color = SECTION_BLUE,
      fontSize = 15.sp,
      fontWeight = FontWeight.SemiBold,
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ReplyLimitOption.entries.forEach { option ->
        val suffix = if (option.maxReplies < 0) "unlimited" else option.maxReplies.toString()
        RadioPillChip(
          label = option.optionLabel,
          selected = selectedLimit == option,
          tag = "reply_limit_option_$suffix",
          onClick = { onSelectLimit(option) },
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = selectedLimit.selectedLabel,
          color = LXR_FROST_NAVY,
          fontSize = 14.5.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.testTag("reply_limit_selected_text"),
        )
        val quotaText =
          if (selectedLimit.maxReplies < 0) "Sent: $dispatchedCount / Unlimited"
          else "Sent: $dispatchedCount / ${selectedLimit.maxReplies}"
        Text(
          text = quotaText,
          color =
            if (selectedLimit.maxReplies > 0 && dispatchedCount >= selectedLimit.maxReplies)
              LXR_FROST_RED_TEXT
            else LXR_FROST_GREEN_TEXT,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.testTag("reply_limit_usage_text"),
        )
      }

      if (onResetCount != null) {
        Box(
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .testTag("reply_limit_reset_btn")
              .lxrPressBounce()
              .lxrNeonGlassCapsule(selected = false, accentColor = SECTION_BLUE, cornerRadius = 50.dp)
              .clickable(onClick = onResetCount)
              .padding(horizontal = 16.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Reset",
            color = SECTION_BLUE,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    Text(
      text = "Saved automatically; stays after restart. A wait already running keeps its old time.",
      color = FOOTNOTE_MUTED,
      fontSize = 12.5.sp,
      lineHeight = 18.sp,
      modifier = Modifier.testTag("reply_delay_limit_note"),
    )
  }
}

@Composable
private fun RadioPillChip(
  label: String,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed) 0.96f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "pill_press_scale",
  )
  val bg by animateColorAsState(
    targetValue = if (selected) PILL_SELECTED_BG else PILL_UNSELECTED_BG,
    animationSpec = tween(220),
    label = "pill_bg",
  )
  val borderCol by animateColorAsState(
    targetValue = if (selected) PILL_SELECTED_BORDER else LXR_GLOW_SKY.copy(alpha = 0.72f),
    animationSpec = tween(220),
    label = "pill_border",
  )
  val inf = rememberInfiniteTransition(label = "pill_dot_pulse")
  val dotPulse by inf.animateFloat(
    initialValue = 0.85f,
    targetValue = 1.18f,
    animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "dot_scale",
  )

  Row(
    modifier =
      Modifier
        .scale(pressScale)
        .heightIn(min = 48.dp)
        .testTag(tag)
        .lxrNeonGlassCapsule(
          selected = false,
          accentColor = if (selected) PILL_SELECTED_BORDER else LXR_GLOW_SKY,
          cornerRadius = 50.dp,
        )
        .background(bg)
        .border(
          width = if (selected) 1.6.dp else 1.1.dp,
          color = borderCol,
          shape = RoundedCornerShape(50),
        )
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          role = Role.RadioButton,
          onClick = onClick,
        )
        .padding(horizontal = 18.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (selected) {
      Box(
        modifier =
          Modifier
            .size(9.dp)
            .scale(dotPulse)
            .background(PILL_SELECTED_DOT, CircleShape)
      )
    } else {
      Box(
        modifier =
          Modifier
            .size(9.dp)
            .border(1.4.dp, LXR_FROST_SUBTEXT.copy(alpha = 0.75f), CircleShape)
      )
    }
    Spacer(Modifier.width(10.dp))
    Text(
      text = label,
      color = if (selected) PILL_SELECTED_TEXT else PILL_UNSELECTED_TEXT,
      fontSize = 14.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
    )
  }
}
