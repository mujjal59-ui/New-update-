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
import androidx.compose.foundation.layout.statusBarsPadding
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
 * Step 6 & Clean Opening Splash Screen (v2.46.0):
 * - Displays clean `splash_lxr_cinematic` with subtle breeze shimmer on flowing hair & saree pallu,
 *   soft glowing lotus/cherry petals, ONE rotating dual cyber ring, clean "Loading..." text strictly
 *   below the ring (ZERO % percentage counter), and a purple "⏩ Skip" button (min 48dp touch target)
 *   held for at least 3,000ms unless Skip is clicked.
 * - Exits cleanly straight into Home UI with ZERO opening-image overlay bleeding into Home UI.
 */
@Composable
fun LxrSplashAndLaunchOverlay(
  onSplashFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showSplash by remember { mutableStateOf(true) }

  LaunchedEffect(Unit) {
    delay(3200L)
    if (showSplash) {
      showSplash = false
      onSplashFinished()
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
  val petalDrift by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(6400, easing = LinearEasing), RepeatMode.Restart),
      label = "splash_petals",
    )

  AnimatedVisibility(
    visible = showSplash,
    enter = fadeIn(tween(160)),
    exit = fadeOut(tween(260)),
    modifier = modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color(0xFF030510))
          .testTag("lxr_splash_screen"),
    ) {
      val sh = maxHeight

      // Base Clean Reference Splash Image (NO baked-in circle, Loading, or Skip)
      Image(
        painter = painterResource(R.drawable.splash_lxr_cinematic),
        contentDescription = "LXR AI Splash Screen",
        modifier =
          Modifier
            .fillMaxSize()
            .graphicsLayer {
              val s = 1.0f + (pulse * 0.018f)
              scaleX = s
              scaleY = s
              translationX = windWave * 2.5f
            },
        contentScale = ContentScale.Crop,
      )

      // Ambient hair/pallu breeze shimmer + floating petals + clean cyber loading ring (NO % counter)
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        val breezeShift = windWave * 16.dp.toPx()
        for (i in 0..4) {
          val yPos = h * (0.30f + i * 0.11f)
          val p =
            Path().apply {
              moveTo(w * 0.04f, yPos + breezeShift * 0.3f)
              cubicTo(
                w * 0.32f,
                yPos - 12.dp.toPx() + breezeShift,
                w * 0.68f,
                yPos + 12.dp.toPx() - breezeShift,
                w * 0.96f,
                yPos - breezeShift * 0.4f,
              )
            }
          drawPath(
            path = p,
            color =
              (if (i % 2 == 0) Color(0xFF38BDF8) else Color(0xFFF472B6)).copy(
                alpha = 0.10f + pulse * 0.08f,
              ),
            style = Stroke(width = (1.4f + i * 0.25f).dp.toPx(), cap = StrokeCap.Round),
          )
        }

        // Subtle falling pink/purple sakura petals matching splash blossoms
        val petalXFracs = listOf(0.14f, 0.28f, 0.42f, 0.64f, 0.78f, 0.88f)
        petalXFracs.forEachIndexed { idx, xBase ->
          val phase = (petalDrift + idx * 0.17f) % 1f
          val px = w * xBase + sin(phase * 2f * PI.toFloat() + idx) * 14.dp.toPx()
          val py = h * (0.08f + phase * 0.78f)
          rotate(degrees = phase * 360f + idx * 35f, pivot = Offset(px, py)) {
            drawOval(
              color = (if (idx % 2 == 0) Color(0xFFF472B6) else Color(0xFFA855F7)).copy(alpha = 0.52f),
              topLeft = Offset(px - 4.dp.toPx(), py - 2.dp.toPx()),
              size = androidx.compose.ui.geometry.Size(8.dp.toPx(), 4.dp.toPx()),
            )
          }
        }

        // Single Clean Rotating Dual Cyber Energy Ring around Loading... area
        val ringCx = w * 0.50f
        val ringCy = h * 0.815f
        val ringR = minOf(w, h) * 0.064f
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

      // Official L.X.R / By The MD UJJAL HOSSAIN top branding pill
      Box(
        modifier =
          Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 18.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0x66061229))
            .border(1.dp, Color(0x997DD3FC), RoundedCornerShape(22.dp))
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("splash_brand_banner"),
        contentAlignment = Alignment.Center,
      ) {
        LxrBrandIdentityBanner()
      }

      // Clean "Loading..." text strictly below ring (ZERO percentage digits)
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
}
