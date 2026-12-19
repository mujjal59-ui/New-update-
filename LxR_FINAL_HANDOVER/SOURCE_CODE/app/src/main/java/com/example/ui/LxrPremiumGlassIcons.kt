package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared 3D Frosted Neon Glass design primitives for the 17 Home UI icons (v2.70.4),
 * combining the luminous white-blue frosted dock/halo aesthetic and glossy neon bevel tiles.
 */
object LxrGlassIconPalette {
  val FrostedWhiteTop = Color(0xEAF4FAFF)
  val FrostedBlueMid = Color(0xD6DCEEFF)
  val FrostedIceBottom = Color(0xCEBFD8FF)
  val FrostedDockEdge = Color(0xFFFFFFFF)
  val FrostedSkyHalo = Color(0xFF38BDF8)
  val FrostedDeepBlue = Color(0xFF1D4ED8)
  val FrostedCyanGlow = Color(0xFF00E5FF)
  val FrostedPurpleGlow = Color(0xFFA855F7)
  val FrostedMagentaGlow = Color(0xFFE879F9)
  val FrostedSteelBlue = Color(0xFF1E3A5F)

  val GlassOrbTop = Color(0xCCF1F5F9)
  val GlassOrbMid = Color(0x9938BDF8)
  val GlassOrbBottom = Color(0xCC1E3A8A)

  val WhatsAppGreen = Color(0xFF00D866)
  val WhatsAppGreenDark = Color(0xFF00A94F)
  val ImoCyan = Color(0xFF00C8FF)
  val ImoCyanDark = Color(0xFF0284C7)
  val MessengerPurple = Color(0xFFD946EF)
  val MessengerViolet = Color(0xFF7C3AED)
  val YouTubeRed = Color(0xFFFF173A)
  val YouTubeRedDark = Color(0xFFD5002C)
  val ContactsGold = Color(0xFFFFD000)
  val ContactsAmber = Color(0xFFF59E0B)
  val SettingsSteel = Color(0xFF0F172A)
  val SettingsBlue = Color(0xFF334155)
}

/**
 * Applies a luminous 3D frosted circular glass orb style (used for Menu & Profile buttons).
 */
fun Modifier.lxrGlassOrbSurface(
  accentColor: Color = LxrGlassIconPalette.FrostedCyanGlow,
  pulse: Float = 0.5f,
  elevation: Dp = 12.dp,
): Modifier =
  this
    .shadow(elevation, CircleShape, spotColor = accentColor, ambientColor = LxrGlassIconPalette.FrostedSkyHalo)
    .clip(CircleShape)
    .background(
      Brush.verticalGradient(
        colors = listOf(
          LxrGlassIconPalette.FrostedWhiteTop.copy(alpha = 0.44f),
          accentColor.copy(alpha = 0.36f + pulse * 0.14f),
          LxrGlassIconPalette.FrostedDeepBlue.copy(alpha = 0.72f),
        )
      ),
      CircleShape,
    )
    .border(
      width = 1.6.dp,
      brush =
        Brush.verticalGradient(
          colors = listOf(
            Color.White.copy(alpha = 0.92f),
            accentColor.copy(alpha = 0.65f + pulse * 0.25f),
            Color.White.copy(alpha = 0.50f),
          )
        ),
      shape = CircleShape,
    )
    .drawWithContent {
      drawContent()
      // Upper specular glass crescent
      drawArc(
        brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.52f), Color.Transparent)),
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(size.width * 0.12f, size.height * 0.08f),
        size = Size(size.width * 0.76f, size.height * 0.46f),
        style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round),
      )
    }

/**
 * Applies a frosted 3D rounded glass square tile style (used for Voice Model & Personality tiles).
 */
fun Modifier.lxrGlassTileSurface(
  cornerRadius: Dp = 15.dp,
  topColor: Color = Color(0xFF8B5CF6),
  midColor: Color = Color(0xFF4F46E5),
  bottomColor: Color = Color(0xFF1E3A8A),
  rimColor: Color = LxrGlassIconPalette.FrostedCyanGlow,
  pulse: Float = 0.5f,
): Modifier {
  val shape = RoundedCornerShape(cornerRadius)
  return this
    .shadow((10f + pulse * 6f).dp, shape, spotColor = rimColor)
    .clip(shape)
    .background(
      Brush.verticalGradient(listOf(topColor, midColor, bottomColor)),
      shape,
    )
    .border(
      width = 1.7.dp,
      brush =
        Brush.linearGradient(
          listOf(
            Color.White.copy(alpha = 0.92f),
            rimColor.copy(alpha = 0.78f + pulse * 0.20f),
            Color.White.copy(alpha = 0.62f),
          )
        ),
      shape = shape,
    )
    .drawWithContent {
      drawContent()
      val r = cornerRadius.toPx() * 0.72f
      drawRoundRect(
        brush =
          Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.34f), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.46f,
          ),
        topLeft = Offset(2.dp.toPx(), 1.5.dp.toPx()),
        size = Size(size.width - 4.dp.toPx(), size.height * 0.42f),
        cornerRadius = CornerRadius(r),
      )
    }
}

/**
 * Applies the luminous white-blue frosted dock bar style matching Reference Images 1 & 2.
 */
fun Modifier.lxrFrostedGlassDockBar(
  pulse: Float = 0.5f,
  cornerRadius: Dp = 26.dp,
): Modifier {
  val shape = RoundedCornerShape(cornerRadius)
  return this
    .shadow((14f + pulse * 6f).dp, shape, spotColor = LxrGlassIconPalette.FrostedSkyHalo, ambientColor = Color.White)
    .clip(shape)
    .background(
      Brush.verticalGradient(
        colors = listOf(
          LxrGlassIconPalette.FrostedWhiteTop.copy(alpha = 0.92f),
          LxrGlassIconPalette.FrostedBlueMid.copy(alpha = 0.86f),
          LxrGlassIconPalette.FrostedIceBottom.copy(alpha = 0.88f),
        )
      ),
      shape,
    )
    .border(
      width = 2.0.dp,
      brush =
        Brush.horizontalGradient(
          colors = listOf(
            Color.White.copy(alpha = 0.96f),
            LxrGlassIconPalette.FrostedSkyHalo.copy(alpha = 0.72f + pulse * 0.24f),
            Color.White.copy(alpha = 0.98f),
            LxrGlassIconPalette.FrostedSkyHalo.copy(alpha = 0.72f + pulse * 0.24f),
            Color.White.copy(alpha = 0.96f),
          )
        ),
      shape = shape,
    )
    .drawWithContent {
      drawContent()
      // Crisp top inner glass reflection band
      drawRoundRect(
        brush =
          Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.34f,
          ),
        topLeft = Offset(6.dp.toPx(), 1.5.dp.toPx()),
        size = Size(size.width - 12.dp.toPx(), size.height * 0.30f),
        cornerRadius = CornerRadius((cornerRadius - 4.dp).toPx()),
      )
    }
}

/**
 * Draws the 3D glossy top specular highlight bevel onto any chamfered Studio card.
 */
fun DrawScope.drawGlossyCardBevel(path: Path, heightPx: Float, accentAlpha: Float = 0.24f) {
  drawPath(
    path = path,
    brush =
      Brush.verticalGradient(
        colors = listOf(
          Color.White.copy(alpha = accentAlpha),
          Color.White.copy(alpha = accentAlpha * 0.30f),
          Color.Transparent,
        ),
        startY = 0f,
        endY = heightPx * 0.44f,
      ),
  )
}

/** Glossy 3D WhatsApp tile icon: green rounded speech bubble + crisp white handset. */
fun DrawScope.drawGlass3DWhatsAppIcon(pulse: Float) {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.46f
  val r = w * 0.41f
  // Ambient soft glow
  drawCircle(
    brush = Brush.radialGradient(listOf(LxrGlassIconPalette.WhatsAppGreen.copy(alpha = 0.30f + pulse * 0.16f), Color.Transparent)),
    radius = w * 0.58f,
    center = Offset(cx, cy),
  )
  // Filled glossy green bubble
  val tail =
    Path().apply {
      moveTo(cx - r * 0.58f, cy + r * 0.58f)
      lineTo(w * 0.10f, h * 0.90f)
      lineTo(cx - r * 0.08f, cy + r * 0.88f)
      close()
    }
  drawPath(tail, brush = Brush.linearGradient(listOf(LxrGlassIconPalette.WhatsAppGreen, LxrGlassIconPalette.WhatsAppGreenDark)))
  drawCircle(
    brush = Brush.verticalGradient(listOf(Color(0xFF4ADE80), LxrGlassIconPalette.WhatsAppGreen, LxrGlassIconPalette.WhatsAppGreenDark)),
    radius = r,
    center = Offset(cx, cy),
  )
  // Gloss highlight arc
  drawCircle(
    brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), center = Offset(cx - r * 0.25f, cy - r * 0.32f), radius = r * 0.72f),
    radius = r * 0.72f,
    center = Offset(cx - r * 0.20f, cy - r * 0.26f),
  )
  // Crisp white handset curve
  val phone =
    Path().apply {
      moveTo(w * 0.34f, h * 0.30f)
      quadraticTo(w * 0.29f, h * 0.47f, w * 0.42f, h * 0.58f)
      quadraticTo(w * 0.54f, h * 0.67f, w * 0.67f, h * 0.61f)
    }
  drawPath(
    phone,
    color = Color.White,
    style = Stroke(width = 2.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}

/** Glossy 3D IMO tile icon: vibrant cyan speech bubble with clean white inner mark. */
fun DrawScope.drawGlass3DImoIcon(pulse: Float) {
  val w = size.width
  val h = size.height
  drawCircle(
    brush = Brush.radialGradient(listOf(LxrGlassIconPalette.ImoCyan.copy(alpha = 0.28f + pulse * 0.16f), Color.Transparent)),
    radius = w * 0.58f,
  )
  val tail =
    Path().apply {
      moveTo(w * 0.24f, h * 0.66f)
      lineTo(w * 0.16f, h * 0.89f)
      lineTo(w * 0.42f, h * 0.70f)
      close()
    }
  drawPath(tail, color = LxrGlassIconPalette.ImoCyanDark)
  drawRoundRect(
    brush = Brush.verticalGradient(listOf(Color(0xFF67E8F9), LxrGlassIconPalette.ImoCyan, LxrGlassIconPalette.ImoCyanDark)),
    topLeft = Offset(w * 0.10f, h * 0.12f),
    size = Size(w * 0.80f, h * 0.62f),
    cornerRadius = CornerRadius(6.dp.toPx()),
  )
  // Gloss highlight strip
  drawRoundRect(
    color = Color.White.copy(alpha = 0.32f),
    topLeft = Offset(w * 0.16f, h * 0.16f),
    size = Size(w * 0.68f, h * 0.18f),
    cornerRadius = CornerRadius(4.dp.toPx()),
  )
  // Inner crisp message frame
  drawRoundRect(
    color = LxrGlassIconPalette.SettingsSteel.copy(alpha = 0.82f),
    topLeft = Offset(w * 0.26f, h * 0.29f),
    size = Size(w * 0.48f, h * 0.28f),
    cornerRadius = CornerRadius(3.dp.toPx()),
    style = Stroke(width = 1.9.dp.toPx()),
  )
}

/** Glossy 3D Messenger tile icon: purple-magenta gradient bubble + crisp white lightning bolt. */
fun DrawScope.drawGlass3DMessengerIcon(pulse: Float) {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.46f
  val r = w * 0.41f
  drawCircle(
    brush = Brush.radialGradient(listOf(LxrGlassIconPalette.MessengerPurple.copy(alpha = 0.30f + pulse * 0.16f), Color.Transparent)),
    radius = w * 0.60f,
    center = Offset(cx, cy),
  )
  val tail =
    Path().apply {
      moveTo(w * 0.22f, h * 0.70f)
      lineTo(w * 0.16f, h * 0.90f)
      lineTo(w * 0.40f, h * 0.76f)
      close()
    }
  drawPath(tail, color = LxrGlassIconPalette.MessengerViolet)
  drawCircle(
    brush = Brush.linearGradient(listOf(Color(0xFFF0ABFC), LxrGlassIconPalette.MessengerPurple, LxrGlassIconPalette.MessengerViolet)),
    radius = r,
    center = Offset(cx, cy),
  )
  // Top specular gloss
  drawCircle(
    brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.40f), Color.Transparent), center = Offset(cx - r * 0.2f, cy - r * 0.32f), radius = r * 0.65f),
    radius = r * 0.65f,
    center = Offset(cx - r * 0.2f, cy - r * 0.32f),
  )
  // Crisp white lightning bolt
  val bolt =
    Path().apply {
      moveTo(w * 0.27f, h * 0.54f)
      lineTo(w * 0.46f, h * 0.31f)
      lineTo(w * 0.53f, h * 0.44f)
      lineTo(w * 0.73f, h * 0.35f)
      lineTo(w * 0.53f, h * 0.60f)
      lineTo(w * 0.46f, h * 0.47f)
      close()
    }
  drawPath(bolt, color = Color.White)
}

/** Glossy 3D YouTube tile icon: vibrant red rounded play button badge matching Reference Image 2. */
fun DrawScope.drawGlass3DYouTubePlayIcon(pulse: Float) {
  val w = size.width
  val h = size.height
  drawCircle(
    brush = Brush.radialGradient(listOf(LxrGlassIconPalette.YouTubeRed.copy(alpha = 0.30f + pulse * 0.16f), Color.Transparent)),
    radius = w * 0.60f,
  )
  val badgeTop = h * 0.20f
  val badgeH = h * 0.60f
  drawRoundRect(
    brush = Brush.verticalGradient(listOf(Color(0xFFFF4B6B), LxrGlassIconPalette.YouTubeRed, LxrGlassIconPalette.YouTubeRedDark)),
    topLeft = Offset(w * 0.06f, badgeTop),
    size = Size(w * 0.88f, badgeH),
    cornerRadius = CornerRadius(5.5.dp.toPx()),
  )
  // Gloss highlight strip
  drawRoundRect(
    color = Color.White.copy(alpha = 0.28f),
    topLeft = Offset(w * 0.12f, badgeTop + 1.5.dp.toPx()),
    size = Size(w * 0.76f, badgeH * 0.30f),
    cornerRadius = CornerRadius(4.dp.toPx()),
  )
  // Crisp white play triangle
  val play =
    Path().apply {
      moveTo(w * 0.41f, h * 0.34f)
      lineTo(w * 0.67f, h * 0.50f)
      lineTo(w * 0.41f, h * 0.66f)
      close()
    }
  drawPath(play, color = Color.White)
}

/** Glossy 3D Contacts tile icon: warm golden-amber person silhouette matching Reference Image 2. */
fun DrawScope.drawGlass3DContactsIcon(pulse: Float) {
  val w = size.width
  val h = size.height
  drawCircle(
    brush = Brush.radialGradient(listOf(LxrGlassIconPalette.ContactsGold.copy(alpha = 0.30f + pulse * 0.16f), Color.Transparent)),
    radius = w * 0.58f,
  )
  val goldBrush = Brush.verticalGradient(listOf(Color(0xFFFFEA70), LxrGlassIconPalette.ContactsGold, LxrGlassIconPalette.ContactsAmber))
  drawCircle(brush = goldBrush, radius = w * 0.19f, center = Offset(w * 0.50f, h * 0.31f))
  val body =
    Path().apply {
      moveTo(w * 0.16f, h * 0.84f)
      quadraticTo(w * 0.18f, h * 0.54f, w * 0.50f, h * 0.54f)
      quadraticTo(w * 0.82f, h * 0.54f, w * 0.84f, h * 0.84f)
      close()
    }
  drawPath(body, brush = goldBrush)
  drawPath(
    body,
    color = Color(0xFF92400E).copy(alpha = 0.45f),
    style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
  drawCircle(
    color = Color.White.copy(alpha = 0.45f),
    radius = w * 0.06f,
    center = Offset(w * 0.44f, h * 0.25f),
  )
}

/** Glossy 3D Settings tile icon: crisp steel-blue beveled gear matching Reference Image 2. */
fun DrawScope.drawGlass3DSettingsGearIcon() {
  val cx = size.width * 0.50f
  val cy = size.height * 0.50f
  val outerR = size.width * 0.41f
  val innerR = size.width * 0.27f
  val holeR = size.width * 0.135f
  val gearBrush = Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A), Color(0xFF1E3A8A)))

  for (i in 0..7) {
    val angle = (i * 45.0) * PI / 180.0
    drawLine(
      brush = gearBrush,
      start = Offset(cx + (cos(angle) * innerR * 0.82f).toFloat(), cy + (sin(angle) * innerR * 0.82f).toFloat()),
      end = Offset(cx + (cos(angle) * outerR).toFloat(), cy + (sin(angle) * outerR).toFloat()),
      strokeWidth = 3.8.dp.toPx(),
      cap = StrokeCap.Round,
    )
  }
  drawCircle(brush = gearBrush, radius = innerR, center = Offset(cx, cy), style = Stroke(width = 3.2.dp.toPx()))
  drawCircle(color = Color.White.copy(alpha = 0.86f), radius = holeR, center = Offset(cx, cy))
  drawCircle(color = Color(0xFF0F172A), radius = holeR, center = Offset(cx, cy), style = Stroke(width = 1.2.dp.toPx()))
}
