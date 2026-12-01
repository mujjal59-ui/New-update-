package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Step 6 & Transparent Mitali Launch Transition:
 * 1) Displays `splash_lxr_cinematic` with neon glow ring ("Loading..." only — ZERO % counter),
 *    flowing wind-blown Mitali hair/saree overlay shimmer, and an active purple "⏩ Skip" button
 *    held for at least 3,000ms (unless Skip is clicked).
 * 2) When Splash finishes, displays a smooth 1.4s transparent Mitali wind-blown cutout transition
 *    with flowing hair strands and rippling saree pallu over the live Home background without any
 *    opaque card or background rectangle.
 */
@Composable
fun LxrSplashAndLaunchOverlay(
  onSplashFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showSplash by remember { mutableStateOf(true) }
  var showTransparentMitaliTransition by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    delay(3200L)
    if (showSplash) {
      showSplash = false
      showTransparentMitaliTransition = true
      onSplashFinished()
    }
  }

  val transitionAlpha = remember { Animatable(1f) }
  val transitionSlide = remember { Animatable(0f) }
  LaunchedEffect(showTransparentMitaliTransition) {
    if (showTransparentMitaliTransition) {
      transitionSlide.animateTo(1f, tween(1350, easing = FastOutSlowInEasing))
      transitionAlpha.animateTo(0f, tween(450, easing = FastOutSlowInEasing))
      showTransparentMitaliTransition = false
    }
  }

  val inf = rememberInfiniteTransition(label = "lxr_splash_anim")
  val ringRot by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
      label = "ring_rot",
    )
  val pulse by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "pulse",
    )
  val windWave by
    inf.animateFloat(
      initialValue = -1f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(2100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "wind",
    )

  AnimatedVisibility(
    visible = showSplash,
    enter = fadeIn(tween(180)),
    exit = fadeOut(tween(360)),
    modifier = modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color(0xFF030510))
          .testTag("lxr_splash_screen"),
    ) {
      val sw = maxWidth
      val sh = maxHeight

      // Base Splash Image
      Image(
        painter = painterResource(R.drawable.splash_lxr_cinematic),
        contentDescription = "LXR AI Splash Screen",
        modifier =
          Modifier
            .fillMaxSize()
            .graphicsLayer {
              val s = 1.0f + (pulse * 0.022f)
              scaleX = s
              scaleY = s
            },
        contentScale = ContentScale.Crop,
      )

      // Ambient wind shimmer + glowing energy particles + flowing ring (NO numeric percentages)
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Subtle wind breeze aura streaks across hair & saree pallu zone
        val breezeShift = windWave * 18.dp.toPx()
        for (i in 0..4) {
          val yPos = h * (0.28f + i * 0.11f)
          val p =
            Path().apply {
              moveTo(w * 0.04f, yPos + breezeShift * 0.3f)
              cubicTo(
                w * 0.32f,
                yPos - 14.dp.toPx() + breezeShift,
                w * 0.68f,
                yPos + 14.dp.toPx() - breezeShift,
                w * 0.96f,
                yPos - breezeShift * 0.4f,
              )
            }
          drawPath(
            path = p,
            color =
              (if (i % 2 == 0) Color(0xFF38BDF8) else Color(0xFFF472B6)).copy(
                alpha = 0.12f + pulse * 0.10f,
              ),
            style = Stroke(width = (1.6f + i * 0.3f).dp.toPx(), cap = StrokeCap.Round),
          )
        }

        // Rotating dual cyber energy ring around Loading... area
        val ringCx = w * 0.50f
        val ringCy = h * 0.825f
        val ringR = minOf(w, h) * 0.068f
        rotate(degrees = ringRot, pivot = Offset(ringCx, ringCy)) {
          drawArc(
            brush =
              Brush.sweepGradient(
                listOf(
                  Color(0xFF00E5FF),
                  Color(0xFFA855F7),
                  Color(0xFFEC4899),
                  Color(0xFF00E5FF),
                ),
                center = Offset(ringCx, ringCy),
              ),
            startAngle = 0f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(ringCx - ringR, ringCy - ringR),
            size = androidx.compose.ui.geometry.Size(ringR * 2f, ringR * 2f),
            style = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round),
          )
        }
        rotate(degrees = -ringRot * 1.3f, pivot = Offset(ringCx, ringCy)) {
          drawArc(
            color = Color(0xFF60A5FA).copy(alpha = 0.65f + pulse * 0.30f),
            startAngle = 35f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(ringCx - ringR * 0.72f, ringCy - ringR * 0.72f),
            size = androidx.compose.ui.geometry.Size(ringR * 1.44f, ringR * 1.44f),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
          )
        }
      }

      // Clean "Loading..." text strictly below ring (NO percentage digits)
      Text(
        text = "Loading...",
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = (sh * 0.088f).coerceAtLeast(62.dp))
            .testTag("splash_loading_label"),
      )

      // Bottom-Right Purple "⏩ Skip" Pill Button (Minimum 48dp touch target)
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 18.dp, bottom = 22.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xFF4C1D95), Color(0xFF7E22CE), Color(0xFF9333EA)),
              ),
            )
            .border(1.4.dp, Color(0xFFE879F9), RoundedCornerShape(24.dp))
            .clickable {
              showSplash = false
              showTransparentMitaliTransition = true
              onSplashFinished()
            }
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("splash_skip_button"),
        contentAlignment = Alignment.Center,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
          Text("⏩", fontSize = 15.sp, color = Color.White)
          Spacer(Modifier.width(6.dp))
          Text("Skip", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        }
      }
    }
  }

  // Smooth Completely Transparent Mitali Wind-Blown Hair & Saree Pallu Transition Layer
  AnimatedVisibility(
    visible = showTransparentMitaliTransition,
    enter = fadeIn(tween(220)),
    exit = fadeOut(tween(420)),
    modifier = modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxSize()
          .alpha(transitionAlpha.value)
          .testTag("mitali_transparent_launch_overlay"),
    ) {
      val sw = maxWidth
      val sh = maxHeight
      val charW = (sw * 0.56f).coerceIn(220.dp, 360.dp)
      val charH = (sh * 0.64f).coerceIn(360.dp, 560.dp)
      val swayTilt = windWave * 1.45f
      val driftX = (1f - transitionSlide.value) * -18f + (windWave * 3.5f)
      val scaleFactor = 0.96f + transitionSlide.value * 0.04f

      // Completely background-free transparent Mitali cutout with dual wind wave clipping on hair & pallu
      Box(
        modifier =
          Modifier
            .align(Alignment.Center)
            .offset(x = driftX.dp, y = (sh * 0.02f))
            .size(width = charW, height = charH)
            .graphicsLayer {
              transformOrigin = TransformOrigin(0.5f, 1.0f)
              rotationZ = swayTilt * 0.45f
              scaleX = scaleFactor
              scaleY = scaleFactor
            },
      ) {
        // Primary body & upper hair
        Image(
          painter = painterResource(R.drawable.char_mitali_launch),
          contentDescription = "Mitali transparent breeze animation",
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )
        // Left flowing hair strands + lower right saree pallu wave overlay
        Image(
          painter = painterResource(R.drawable.char_mitali_launch),
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier =
            Modifier
              .fillMaxSize()
              .graphicsLayer {
                transformOrigin = TransformOrigin(0.45f, 0.25f)
                rotationZ = windWave * 1.9f
                translationX = windWave * 4.5f
              }
              .drawWithContent {
                val w = size.width
                val h = size.height
                val hairWaveClip =
                  Path().apply {
                    moveTo(0f, h * 0.14f)
                    lineTo(w * 0.34f, h * 0.14f)
                    lineTo(w * 0.26f, h * 0.52f)
                    lineTo(0f, h * 0.52f)
                    close()
                  }
                val sareePalluClip =
                  Path().apply {
                    moveTo(w * 0.58f, h * 0.50f)
                    lineTo(w, h * 0.50f)
                    lineTo(w, h * 0.94f)
                    lineTo(w * 0.62f, h * 0.94f)
                    close()
                  }
                clipPath(hairWaveClip) { this@drawWithContent.drawContent() }
                clipPath(sareePalluClip) { this@drawWithContent.drawContent() }
              },
        )
      }
    }
  }
}
