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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

val LocalLxrDarkTheme = staticCompositionLocalOf { false }

/**
 * L.X.R PRO Global Neon Ice-Blue Glass 3D Design Tokens.
 * Styled after reference design 1: luminous cyan/blue/violet neon glass rims,
 * translucent layered ice-blue 3D surfaces, glossy circular 3D badges, and high-contrast ink.
 */
val LXR_FROST_WHITE = Color(0xFFF1F7FF)
val LXR_FROST_ICE = Color(0xFFD2E8FF)
val LXR_FROST_BLUE = Color(0xFF7CC4FF)
val LXR_FROST_NAVY = Color(0xFF071636)
val LXR_FROST_SUBTEXT = Color(0xFF173262)
val LXR_FROST_ACCENT_TEXT = Color(0xFF025A9D)
val LXR_FROST_GREEN_TEXT = Color(0xFF046C4E)
val LXR_FROST_AMBER_TEXT = Color(0xFF9A3412)
val LXR_FROST_RED_TEXT = Color(0xFFB91C1C)
val LXR_FROST_PURPLE_TEXT = Color(0xFF5B21B6)
val LXR_FROST_CHIP_BG = Color(0xFFD8ECFF)
val LXR_GLOW_BLUE = Color(0xFF2563EB)
val LXR_GLOW_SKY = Color(0xFF00D4FF)
val LXR_NEON_VIOLET = Color(0xFF9C27B0)

val LXR_FROST_HEADER_BRUSH =
  Brush.horizontalGradient(listOf(Color(0xF5E6F3FF), Color(0xF5C9E3FF), Color(0xF5E2F1FF)))

val LXR_FROST_SURFACE_BRUSH =
  Brush.verticalGradient(listOf(Color(0xFFEAF4FF), Color(0xFFD2E8FF), Color(0xFFBFDCFF)))

val LXR_FROST_CARD_BRUSH =
  Brush.verticalGradient(listOf(Color(0xF5F4FAFF), Color(0xEDE1F0FF), Color(0xE8CAE4FF)))

val LXR_FROST_INNER_CARD_BRUSH =
  Brush.verticalGradient(listOf(Color(0xF2EBF5FF), Color(0xE8D4E9FF)))

val LXR_DARK_FROST_SURFACE_BRUSH =
  Brush.verticalGradient(listOf(Color(0xFF0E1B3A), Color(0xFF091229), Color(0xFF050A18)))

val LXR_DARK_HEADER_BRUSH =
  Brush.horizontalGradient(listOf(Color(0xF5111F40), Color(0xF5162B5A), Color(0xF50E1B38)))

val LXR_DARK_CARD_BRUSH =
  Brush.verticalGradient(listOf(Color(0xF0152447), Color(0xEC0F1B37), Color(0xE80A1328)))

val LXR_DARK_INNER_CARD_BRUSH =
  Brush.verticalGradient(listOf(Color(0xEE18294E), Color(0xE8101C38)))

val LXR_DARK_DIALOG_FRAME_BRUSH =
  Brush.verticalGradient(listOf(Color(0xF5142346), Color(0xF00E1934), Color(0xEC091124)))

val LXR_NEON_ACTIVE_PILL_BRUSH =
  Brush.horizontalGradient(listOf(Color(0xFF29B6F6), Color(0xFF1D78FF), Color(0xFF2563EB)))

val LXR_NEON_DIALOG_FRAME_BRUSH =
  Brush.verticalGradient(listOf(Color(0xF2EDF6FF), Color(0xEBD6EBFF), Color(0xE8C4E1FF)))

@Composable
fun lxrSubPageBackgroundBrush(): Brush =
  if (LocalLxrDarkTheme.current) LXR_DARK_FROST_SURFACE_BRUSH else LXR_FROST_SURFACE_BRUSH

@Composable
fun lxrHeaderBrush(): Brush =
  if (LocalLxrDarkTheme.current) LXR_DARK_HEADER_BRUSH else LXR_FROST_HEADER_BRUSH

@Composable
fun lxrCardBrush(): Brush =
  if (LocalLxrDarkTheme.current) LXR_DARK_CARD_BRUSH else LXR_FROST_CARD_BRUSH

@Composable
fun lxrInnerCardBrush(): Brush =
  if (LocalLxrDarkTheme.current) LXR_DARK_INNER_CARD_BRUSH else LXR_FROST_INNER_CARD_BRUSH

@Composable
fun lxrDialogFrameBrush(): Brush =
  if (LocalLxrDarkTheme.current) LXR_DARK_DIALOG_FRAME_BRUSH else LXR_NEON_DIALOG_FRAME_BRUSH

@Composable
fun lxrPrimaryInk(): Color =
  if (LocalLxrDarkTheme.current) Color(0xFFF0F6FF) else LXR_FROST_NAVY

@Composable
fun lxrSubInk(): Color =
  if (LocalLxrDarkTheme.current) Color(0xFFBAE6FD) else LXR_FROST_SUBTEXT

@Composable
fun lxrAccentInk(): Color =
  if (LocalLxrDarkTheme.current) Color(0xFF38BDF8) else LXR_FROST_ACCENT_TEXT

@Composable
fun lxrGreenInk(): Color =
  if (LocalLxrDarkTheme.current) Color(0xFF34D399) else LXR_FROST_GREEN_TEXT

@Composable
fun lxrRedInk(): Color =
  if (LocalLxrDarkTheme.current) Color(0xFFF87171) else LXR_FROST_RED_TEXT

@Composable
fun lxrAmberInk(): Color =
  if (LocalLxrDarkTheme.current) Color(0xFFFBBF24) else LXR_FROST_AMBER_TEXT

fun Modifier.lxrPageBackground(): Modifier = composed {
  this.background(lxrSubPageBackgroundBrush())
}

/**
 * Hardware-friendly animated neon border effect with zero per-frame Brush or Shader allocations.
 * Uses a cached Android SweepGradient Shader whose rotation Matrix updates smoothly in-place.
 */
fun Modifier.lxrAnimatedGlowBorder(
  cornerRadiusDp: Dp = 16.dp,
  colors: List<Color> = listOf(CYBER_CYAN, CYBER_PURPLE, CYBER_BLUE),
  strokeWidthDp: Dp = 1.5.dp,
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
    val outerGlowWidth = strokePx * 2.4f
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
        alpha = 0.28f,
        style = Stroke(width = outerGlowWidth),
      )
      drawRoundRect(
        brush = cachedBrush,
        cornerRadius = radius,
        alpha = 0.90f,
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
 * Translucent Ice-Blue 3D Neon Glass card modifier (adapts automatically to Dark/System Mode)
 * with outer neon glow shadow, luminous cyan/white rim, and upper glass specular sheen.
 */
fun Modifier.lxrFrostedCard(
  cornerRadius: Dp = 18.dp,
  glowColor: Color = LXR_GLOW_SKY,
): Modifier = composed {
  val isDark = LocalLxrDarkTheme.current
  this
    .shadow(12.dp, RoundedCornerShape(cornerRadius), spotColor = glowColor.copy(alpha = if (isDark) 0.56f else 0.42f))
    .clip(RoundedCornerShape(cornerRadius))
    .background(if (isDark) LXR_DARK_CARD_BRUSH else LXR_FROST_CARD_BRUSH)
    .drawWithCache {
      val radiusPx = cornerRadius.toPx()
      val glossBrush =
        Brush.verticalGradient(
          colors = listOf(Color.White.copy(alpha = if (isDark) 0.16f else 0.58f), Color.Transparent),
          startY = 0f,
          endY = (size.height * 0.28f).coerceAtLeast(18f),
        )
      onDrawWithContent {
        drawContent()
        drawRoundRect(
          brush = glossBrush,
          cornerRadius = CornerRadius(radiusPx, radiusPx),
          size = Size(size.width, (size.height * 0.28f).coerceAtLeast(18f)),
        )
      }
    }
    .border(
      width = 1.3.dp,
      brush =
        Brush.linearGradient(
          if (isDark) {
            listOf(
              Color(0xFF38BDF8).copy(alpha = 0.88f),
              glowColor.copy(alpha = 0.72f),
              Color(0xFF6366F1).copy(alpha = 0.78f),
            )
          } else {
            listOf(
              Color.White.copy(alpha = 0.95f),
              glowColor.copy(alpha = 0.65f),
              LXR_FROST_BLUE.copy(alpha = 0.85f),
            )
          }
        ),
      shape = RoundedCornerShape(cornerRadius),
    )
}

/**
 * Full-panel Neon Glass 3D Dialog/Popup frame matching Reference Design 1:
 * multi-stop Electric Cyan -> Neon Blue -> Electric Violet glowing border with
 * translucent ice-blue or dark-obsidian glass interior & top specular sheen.
 */
fun Modifier.lxrNeonGlassDialogFrame(
  cornerRadius: Dp = 30.dp,
): Modifier = composed {
  val isDark = LocalLxrDarkTheme.current
  this
    .shadow(24.dp, RoundedCornerShape(cornerRadius), spotColor = Color(0xFF00D4FF).copy(alpha = if (isDark) 0.62f else 0.48f))
    .clip(RoundedCornerShape(cornerRadius))
    .background(if (isDark) LXR_DARK_DIALOG_FRAME_BRUSH else LXR_NEON_DIALOG_FRAME_BRUSH)
    .drawWithCache {
      val radiusPx = cornerRadius.toPx()
      val topSheen =
        Brush.verticalGradient(
          listOf(Color.White.copy(alpha = if (isDark) 0.14f else 0.52f), Color.Transparent),
          startY = 0f,
          endY = (size.height * 0.20f).coerceAtLeast(24f),
        )
      onDrawWithContent {
        drawContent()
        drawRoundRect(
          brush = topSheen,
          cornerRadius = CornerRadius(radiusPx, radiusPx),
          size = Size(size.width, (size.height * 0.20f).coerceAtLeast(24f)),
        )
      }
    }
    .border(
      width = 1.8.dp,
      brush =
        Brush.linearGradient(
          listOf(
            Color(0xFF00E5FF),
            if (isDark) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.95f),
            Color(0xFF2563EB),
            Color(0xFF9C27B0).copy(alpha = 0.85f),
            Color(0xFF00E5FF),
          )
        ),
      shape = RoundedCornerShape(cornerRadius),
    )
}

/**
 * Capsule/pill Neon Glass 3D container for rows, option strips, and selectable cards.
 */
fun Modifier.lxrNeonGlassCapsule(
  selected: Boolean = false,
  accentColor: Color = LXR_GLOW_BLUE,
  cornerRadius: Dp = 26.dp,
): Modifier = composed {
  val isDark = LocalLxrDarkTheme.current
  this
    .shadow(
      elevation = if (selected) 10.dp else 6.dp,
      shape = RoundedCornerShape(cornerRadius),
      spotColor = if (selected) accentColor.copy(alpha = 0.50f) else LXR_GLOW_SKY.copy(alpha = 0.28f),
    )
    .clip(RoundedCornerShape(cornerRadius))
    .background(
      when {
        selected -> LXR_NEON_ACTIVE_PILL_BRUSH
        isDark -> LXR_DARK_CARD_BRUSH
        else -> LXR_FROST_CARD_BRUSH
      }
    )
    .border(
      width = if (selected) 1.4.dp else 1.2.dp,
      brush =
        if (selected) {
          Brush.linearGradient(listOf(Color(0xFFBAE6FD), Color.White.copy(alpha = 0.90f), Color(0xFF38BDF8)))
        } else if (isDark) {
          Brush.linearGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.72f), accentColor.copy(alpha = 0.55f), LXR_GLOW_SKY.copy(alpha = 0.58f)))
        } else {
          Brush.linearGradient(listOf(Color.White.copy(alpha = 0.96f), accentColor.copy(alpha = 0.42f), LXR_GLOW_SKY.copy(alpha = 0.48f)))
        },
      shape = RoundedCornerShape(cornerRadius),
    )
}

@Composable
fun lxrNeonChipColors(
  selectedColor: Color = LXR_GLOW_BLUE,
): SelectableChipColors {
  val isDark = LocalLxrDarkTheme.current
  return FilterChipDefaults.filterChipColors(
    containerColor = if (isDark) Color(0xFF172B52) else Color(0xFFD8ECFF),
    labelColor = if (isDark) Color(0xFFF0F6FF) else LXR_FROST_NAVY,
    iconColor = if (isDark) Color(0xFF38BDF8) else LXR_FROST_ACCENT_TEXT,
    selectedContainerColor = selectedColor,
    selectedLabelColor = Color.White,
    selectedLeadingIconColor = Color.White,
  )
}

@Composable
fun lxrNeonTextFieldColors(): TextFieldColors {
  val isDark = LocalLxrDarkTheme.current
  return OutlinedTextFieldDefaults.colors(
    focusedTextColor = if (isDark) Color(0xFFF0F6FF) else LXR_FROST_NAVY,
    unfocusedTextColor = if (isDark) Color(0xFFE2E8F0) else LXR_FROST_NAVY,
    focusedContainerColor = if (isDark) Color(0xFF112142) else Color(0xFFF3F9FF),
    unfocusedContainerColor = if (isDark) Color(0xFF0C1833) else Color(0xFFE6F2FF),
    focusedBorderColor = if (isDark) Color(0xFF38BDF8) else LXR_GLOW_BLUE,
    unfocusedBorderColor = if (isDark) Color(0xFF3B82F6).copy(alpha = 0.65f) else LXR_FROST_BLUE,
    focusedLabelColor = if (isDark) Color(0xFF38BDF8) else LXR_FROST_ACCENT_TEXT,
    unfocusedLabelColor = if (isDark) Color(0xFFBAE6FD) else LXR_FROST_SUBTEXT,
    cursorColor = if (isDark) Color(0xFF38BDF8) else LXR_GLOW_BLUE,
  )
}

@Composable
fun lxrNeonOutlinedButtonColors(
  contentColor: Color = LXR_FROST_ACCENT_TEXT,
): ButtonColors {
  val isDark = LocalLxrDarkTheme.current
  val effectiveContent =
    if (isDark && (contentColor == LXR_FROST_NAVY || contentColor == LXR_FROST_ACCENT_TEXT)) {
      Color(0xFFE0F2FE)
    } else {
      contentColor
    }
  return ButtonDefaults.outlinedButtonColors(
    containerColor = if (isDark) Color(0xFF142549) else Color(0xFFE4F2FF),
    contentColor = effectiveContent,
  )
}

/**
 * Premium Glossy 3D ON/OFF Toggle Switch with Neon Cyan/Blue halo & specular spherical thumb.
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
    targetValue = if (checked) Color(0xFF38BDF8) else Color(0xFFCAE3FF),
    animationSpec = tween(220),
    label = "lxr_switch_start",
  )
  val trackEnd by animateColorAsState(
    targetValue = if (checked) Color(0xFF1D4ED8) else Color(0xFFE6F2FF),
    animationSpec = tween(220),
    label = "lxr_switch_end",
  )
  val borderColor by animateColorAsState(
    targetValue = if (checked) Color(0xFF7DD3FC) else Color(0xFF7CC4FF),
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
            elevation = if (checked) 10.dp else 4.dp,
            shape = CircleShape,
            spotColor = if (checked) LXR_GLOW_SKY else LXR_GLOW_BLUE.copy(alpha = 0.25f),
          )
          .clip(CircleShape)
          .background(Brush.horizontalGradient(listOf(trackStart, trackEnd)))
          .border(1.2.dp, borderColor, CircleShape),
      contentAlignment = Alignment.CenterStart,
    ) {
      Box(
        modifier =
          Modifier
            .offset(x = thumbOffset)
            .size(24.dp)
            .shadow(5.dp, CircleShape, spotColor = if (checked) Color(0xFF1D4ED8) else Color(0xFF0284C7))
            .clip(CircleShape)
            .background(
              if (checked) {
                Brush.verticalGradient(listOf(Color.White, Color(0xFFD8EEFF)))
              } else {
                Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF2563EB)))
              }
            )
            .border(1.1.dp, Color.White.copy(alpha = 0.94f), CircleShape),
      )
    }
  }
}

/**
 * Official L.X.R Branding Badge matching the metallic typography & blue/cyan neon glow spec:
 * "L.X.R"
 * "By The MD UJJAL HOSSAIN"
 */
@Composable
fun LxrBrandIdentityBanner(
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  lightSurface: Boolean = false,
) {
  val useLightInk = !lightSurface || LocalLxrDarkTheme.current
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp),
  ) {
    Text(
      text = "L.X.R",
      style =
        TextStyle(
          fontSize = if (compact) 19.sp else 24.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 2.8.sp,
          brush =
            if (!useLightInk) {
              Brush.verticalGradient(listOf(Color(0xFF071636), Color(0xFF173A8A), Color(0xFF2563EB)))
            } else {
              Brush.verticalGradient(listOf(Color.White, Color(0xFFD6EEFF), Color(0xFF93C5FD)))
            },
          shadow =
            Shadow(
              color = if (!useLightInk) Color(0xFF00D4FF).copy(alpha = 0.45f) else Color(0xFF00E5FF).copy(alpha = 0.72f),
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
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.5.sp,
          color = if (!useLightInk) Color(0xFF12306E) else Color(0xFFE0F2FE),
          shadow =
            Shadow(
              color = if (!useLightInk) Color.White.copy(alpha = 0.85f) else Color(0xFF2563EB).copy(alpha = 0.65f),
              offset = Offset(0f, 1f),
              blurRadius = 6f,
            ),
        ),
    )
  }
}

/**
 * Glossy 3D press-animated pill action button matching L.X.R PRO Neon Glass 3D design.
 */
@Composable
fun LxrGlossyPillButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  colors: List<Color> = listOf(Color(0xFF29B6F6), Color(0xFF1D6DFF)),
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
          elevation = if (enabled) 10.dp else 0.dp,
          shape = RoundedCornerShape(999.dp),
          spotColor = colors.last().copy(alpha = 0.52f),
        )
        .clip(RoundedCornerShape(999.dp))
        .background(
          if (enabled) Brush.horizontalGradient(colors)
          else Brush.horizontalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
        )
        .border(
          1.3.dp,
          if (enabled) Color(0xFFBAE6FD).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.25f),
          RoundedCornerShape(999.dp),
        )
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
 * Translucent ice-blue Neon Glass 3D pill button for secondary actions.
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
  val isDark = LocalLxrDarkTheme.current
  val effectiveAccent =
    if (isDark && (accentColor == LXR_FROST_NAVY || accentColor == LXR_FROST_ACCENT_TEXT)) {
      Color(0xFFE0F2FE)
    } else {
      accentColor
    }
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
          elevation = if (enabled) 7.dp else 0.dp,
          shape = RoundedCornerShape(999.dp),
          spotColor = effectiveAccent.copy(alpha = 0.32f),
        )
        .clip(RoundedCornerShape(999.dp))
        .background(if (isDark) LXR_DARK_CARD_BRUSH else LXR_FROST_CARD_BRUSH)
        .border(
          width = 1.4.dp,
          brush =
            Brush.linearGradient(
              listOf(
                if (isDark) Color(0xFF38BDF8).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.95f),
                effectiveAccent.copy(alpha = if (enabled) 0.65f else 0.25f),
                LXR_GLOW_SKY.copy(alpha = if (enabled) 0.55f else 0.20f),
              )
            ),
          shape = RoundedCornerShape(999.dp),
        )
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
      color = if (enabled) effectiveAccent else lxrSubInk(),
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
