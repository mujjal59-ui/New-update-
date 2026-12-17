package com.example.ui

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * L.X.R PRO Global Premium Frosted Light-Blue Glass & Neumorphic Design Tokens.
 */
val LXR_FROST_WHITE = Color(0xFFF6FAFF)
val LXR_FROST_ICE = Color(0xFFDCEEFF)
val LXR_FROST_BLUE = Color(0xFFB7DAFF)
val LXR_FROST_NAVY = Color(0xFF0F2147)
val LXR_FROST_SUBTEXT = Color(0xFF3E5680)
val LXR_FROST_ACCENT_TEXT = Color(0xFF0369A1)
val LXR_FROST_GREEN_TEXT = Color(0xFF047857)
val LXR_FROST_AMBER_TEXT = Color(0xFFB45309)
val LXR_FROST_RED_TEXT = Color(0xFFB91C1C)
val LXR_FROST_PURPLE_TEXT = Color(0xFF6D28D9)
val LXR_FROST_CHIP_BG = Color(0xFFEAF3FF)
val LXR_GLOW_BLUE = Color(0xFF2F80FF)
val LXR_GLOW_SKY = Color(0xFF38BDF8)

val LXR_FROST_HEADER_BRUSH =
  Brush.horizontalGradient(listOf(Color(0xFFF6FAFF), Color(0xFFD9ECFF), Color(0xFFEFF6FF)))

val LXR_FROST_SURFACE_BRUSH =
  Brush.verticalGradient(listOf(Color(0xFFF5FAFF), Color(0xFFE2F0FF), Color(0xFFD2E6FF)))

val LXR_FROST_CARD_BRUSH =
  Brush.verticalGradient(listOf(Color(0xFCFFFFFF), Color(0xF5ECF5FF)))

val LXR_FROST_INNER_CARD_BRUSH =
  Brush.verticalGradient(listOf(Color(0xFFF7FBFF), Color(0xFFE5F1FF)))

val LXR_DARK_FROST_SURFACE_BRUSH =
  Brush.verticalGradient(listOf(Color(0xFF0E1B3A), Color(0xFF091229), Color(0xFF050A18)))

/**
 * Hardware-friendly animated neon border effect with zero per-frame Brush or Shader allocations.
 * Uses a cached Android SweepGradient Shader whose rotation Matrix updates smoothly in-place.
 */
fun Modifier.lxrAnimatedGlowBorder(
  cornerRadiusDp: Dp = 16.dp,
  colors: List<Color> = listOf(CYBER_CYAN, CYBER_PURPLE, CYBER_BLUE),
  strokeWidthDp: Dp = 1.4.dp,
  durationMs: Int = 3600,
): Modifier = composed {
  val palette = remember(colors) {
    val base = if (colors.size >= 2) colors else listOf(CYBER_CYAN, CYBER_BLUE)
    (base + base.first()).map { it.toArgb() }.toIntArray()
  }
  val inf = rememberInfiniteTransition(label = "lxr_glow_border")
  val angleDeg by inf.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = durationMs, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "lxr_glow_angle",
  )

  this.drawWithCache {
    val strokePx = strokeWidthDp.toPx()
    val cornerPx = cornerRadiusDp.toPx()
    val radius = CornerRadius(cornerPx, cornerPx)
    val outerGlowWidth = strokePx * 2.3f
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val shader = SweepGradient(cx, cy, palette, null)
    val matrix = Matrix()
    val cachedBrush = ShaderBrush(shader)
    onDrawWithContent {
      drawContent()
      matrix.setRotate(angleDeg, cx, cy)
      shader.setLocalMatrix(matrix)
      drawRoundRect(
        brush = cachedBrush,
        cornerRadius = radius,
        alpha = 0.24f,
        style = Stroke(width = outerGlowWidth),
      )
      drawRoundRect(
        brush = cachedBrush,
        cornerRadius = radius,
        alpha = 0.86f,
        style = Stroke(width = strokePx),
      )
    }
  }
}

@Composable
fun rememberLxrPulseAlpha(durationMs: Int = 1800): Float {
  val inf = rememberInfiniteTransition(label = "lxr_pulse_alpha")
  val alpha by inf.animateFloat(
    initialValue = 0.45f,
    targetValue = 0.95f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = durationMs, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "lxr_pulse_val",
  )
  return alpha
}

/**
 * Frosted light-blue glassmorphism card modifier with subtle highlight & soft elevation.
 */
fun Modifier.lxrFrostedCard(
  cornerRadius: Dp = 18.dp,
  glowColor: Color = LXR_GLOW_SKY,
): Modifier =
  this
    .shadow(10.dp, RoundedCornerShape(cornerRadius), spotColor = glowColor.copy(alpha = 0.35f))
    .clip(RoundedCornerShape(cornerRadius))
    .background(LXR_FROST_CARD_BRUSH)
    .border(1.2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(cornerRadius))

/**
 * Premium Glossy 3D ON/OFF Toggle Switch matching the supplied Yaaddasht glassmorphism reference:
 * - ON: sky-blue to electric-cyan glossy gradient track with soft glow & elevated white thumb
 * - OFF: muted frosted glass track with left-aligned cool-blue thumb
 * Preserves full 48.dp touch target and Switch accessibility Role.
 */
@Composable
fun LxrGlossySwitch(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  @Suppress("UNUSED_PARAMETER") colors: Any? = null,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.93f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "lxr_switch_scale",
  )
  val thumbOffset by animateDpAsState(
    targetValue = if (checked) 24.dp else 3.dp,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
    label = "lxr_switch_thumb",
  )
  val trackStart by animateColorAsState(
    targetValue = if (checked) Color(0xFF60A5FA) else Color(0xFFCBD5E1),
    animationSpec = tween(220),
    label = "lxr_switch_start",
  )
  val trackEnd by animateColorAsState(
    targetValue = if (checked) Color(0xFF2563EB) else Color(0xFFE2E8F0),
    animationSpec = tween(220),
    label = "lxr_switch_end",
  )
  val borderColor by animateColorAsState(
    targetValue = if (checked) Color(0xFF93C5FD) else Color(0xFF94A3B8).copy(alpha = 0.55f),
    animationSpec = tween(220),
    label = "lxr_switch_border",
  )

  Box(
    modifier =
      modifier
        .defaultMinSize(minWidth = 54.dp, minHeight = 48.dp)
        .scale(scale)
        .clickable(
          enabled = enabled,
          role = Role.Switch,
          interactionSource = interaction,
          indication = null,
        ) {
          onCheckedChange(!checked)
        },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier
          .width(52.dp)
          .height(30.dp)
          .shadow(
            elevation = if (checked) 8.dp else 2.dp,
            shape = CircleShape,
            spotColor = if (checked) LXR_GLOW_BLUE else Color.Black.copy(alpha = 0.15f),
          )
          .clip(CircleShape)
          .background(Brush.horizontalGradient(listOf(trackStart, trackEnd)))
          .border(1.1.dp, borderColor, CircleShape),
      contentAlignment = Alignment.CenterStart,
    ) {
      Box(
        modifier =
          Modifier
            .offset(x = thumbOffset)
            .size(24.dp)
            .shadow(4.dp, CircleShape, spotColor = if (checked) Color(0xFF1D4ED8) else Color.Black.copy(alpha = 0.25f))
            .clip(CircleShape)
            .background(
              if (checked) {
                Brush.verticalGradient(listOf(Color.White, Color(0xFFE8F3FF)))
              } else {
                Brush.verticalGradient(listOf(Color(0xFF60A5FA), Color(0xFF3B82F6)))
              }
            )
            .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape),
      )
    }
  }
}

/**
 * Official L.X.R Branding Badge matching the metallic-white typography & blue/cyan neon glow spec:
 * "L.X.R"
 * "By The MD UJJAL HOSSAIN"
 */
@Composable
fun LxrBrandIdentityBanner(
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  lightSurface: Boolean = false,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp),
  ) {
    Text(
      text = "L.X.R",
      style =
        TextStyle(
          fontSize = if (compact) 18.sp else 24.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 3.sp,
          brush =
            if (lightSurface) {
              Brush.verticalGradient(listOf(Color(0xFF0A1D45), Color(0xFF1E3A8A), Color(0xFF2563EB)))
            } else {
              Brush.verticalGradient(listOf(Color.White, Color(0xFFD6EEFF), Color(0xFF93C5FD)))
            },
          shadow =
            Shadow(
              color = if (lightSurface) Color(0xFF38BDF8).copy(alpha = 0.45f) else Color(0xFF00E5FF).copy(alpha = 0.72f),
              offset = Offset(0f, 2f),
              blurRadius = 10f,
            ),
        ),
    )
    Text(
      text = "By The MD UJJAL HOSSAIN",
      style =
        TextStyle(
          fontSize = if (compact) 10.5.sp else 12.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.6.sp,
          color = if (lightSurface) Color(0xFF1E3A8A) else Color(0xFFE0F2FE),
          shadow =
            Shadow(
              color = if (lightSurface) Color.White.copy(alpha = 0.75f) else Color(0xFF2563EB).copy(alpha = 0.65f),
              offset = Offset(0f, 1f),
              blurRadius = 6f,
            ),
        ),
    )
  }
}

/**
 * Glossy 3D press-animated pill action button matching L.X.R PRO frosted glass design.
 */
@Composable
fun LxrGlossyPillButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  colors: List<Color> = listOf(Color(0xFF38BDF8), Color(0xFF2563EB)),
  textColor: Color = Color.White,
  enabled: Boolean = true,
  leadingContent: (@Composable () -> Unit)? = null,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && enabled) 0.96f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "lxr_pill_scale",
  )

  Row(
    modifier =
      modifier
        .defaultMinSize(minHeight = 48.dp)
        .scale(scale)
        .shadow(
          elevation = if (enabled) 8.dp else 0.dp,
          shape = RoundedCornerShape(999.dp),
          spotColor = colors.last().copy(alpha = 0.45f),
        )
        .clip(RoundedCornerShape(999.dp))
        .background(
          if (enabled) Brush.horizontalGradient(colors)
          else Brush.horizontalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
        )
        .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
        .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    if (leadingContent != null) {
      leadingContent()
      Spacer(Modifier.width(6.dp))
    }
    Text(
      text = text,
      color = textColor,
      fontWeight = FontWeight.Bold,
      fontSize = 12.5.sp,
    )
  }
}

/**
 * Frosted white/ice-blue glass pill button for secondary actions on light-blue frosted panels.
 */
@Composable
fun LxrGlossyOutlinedButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  accentColor: Color = LXR_FROST_ACCENT_TEXT,
  enabled: Boolean = true,
  leadingContent: (@Composable () -> Unit)? = null,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && enabled) 0.96f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "lxr_outline_pill_scale",
  )

  Row(
    modifier =
      modifier
        .defaultMinSize(minHeight = 48.dp)
        .scale(scale)
        .shadow(
          elevation = if (enabled) 5.dp else 0.dp,
          shape = RoundedCornerShape(999.dp),
          spotColor = accentColor.copy(alpha = 0.25f),
        )
        .clip(RoundedCornerShape(999.dp))
        .background(LXR_FROST_CARD_BRUSH)
        .border(1.3.dp, accentColor.copy(alpha = if (enabled) 0.55f else 0.22f), RoundedCornerShape(999.dp))
        .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    if (leadingContent != null) {
      leadingContent()
      Spacer(Modifier.width(6.dp))
    }
    Text(
      text = text,
      color = if (enabled) accentColor else LXR_FROST_SUBTEXT,
      fontWeight = FontWeight.Bold,
      fontSize = 12.5.sp,
    )
  }
}

/**
 * Reusable glossy bounce scale for clickable cards and controls.
 */
fun Modifier.lxrPressBounce(
  enabled: Boolean = true,
  pressedScale: Float = 0.965f,
): Modifier = composed {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && enabled) pressedScale else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "lxr_bounce_scale",
  )
  this.scale(scale)
}

