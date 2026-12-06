package com.example.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-friendly animated neon border effect with zero software-layer or heavy blur allocations.
 * Uses GPU-accelerated linear gradients whose sweep angle rotates smoothly without triggering
 * per-frame Brush or Path allocations.
 */
fun Modifier.lxrAnimatedGlowBorder(
  cornerRadiusDp: Dp = 16.dp,
  colors: List<Color> = listOf(CYBER_CYAN, CYBER_PURPLE, CYBER_BLUE),
  strokeWidthDp: Dp = 1.4.dp,
  durationMs: Int = 3600,
): Modifier = composed {
  val palette = remember(colors) {
    if (colors.size >= 2) colors else listOf(CYBER_CYAN, CYBER_BLUE)
  }
  val inf = rememberInfiniteTransition(label = "lxr_glow_border")
  val phase by inf.animateFloat(
    initialValue = 0f,
    targetValue = (2.0 * PI).toFloat(),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = durationMs, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "lxr_glow_phase",
  )

  this.drawWithCache {
    val strokePx = strokeWidthDp.toPx()
    val cornerPx = cornerRadiusDp.toPx()
    val radius = CornerRadius(cornerPx, cornerPx)
    val outerGlowWidth = strokePx * 2.3f
    onDrawWithContent {
      drawContent()
      val cx = size.width * 0.5f
      val cy = size.height * 0.5f
      val rx = size.width.coerceAtLeast(1f) * 0.6f
      val ry = size.height.coerceAtLeast(1f) * 0.6f
      val dx = cos(phase) * rx
      val dy = sin(phase) * ry
      val brush = Brush.linearGradient(
        colors = palette,
        start = Offset(cx - dx, cy - dy),
        end = Offset(cx + dx, cy + dy),
      )
      drawRoundRect(
        brush = brush,
        cornerRadius = radius,
        alpha = 0.24f,
        style = Stroke(width = outerGlowWidth),
      )
      drawRoundRect(
        brush = brush,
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
