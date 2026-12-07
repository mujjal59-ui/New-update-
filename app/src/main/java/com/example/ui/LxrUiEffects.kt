package com.example.ui

import android.graphics.Matrix
import android.graphics.SweepGradient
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
