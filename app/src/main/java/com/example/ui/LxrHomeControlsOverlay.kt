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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.example.data.HomeTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean Original LXR--AI Foreground Icons & Controls matching Reference Image 2 cleanly with ZERO duplicate icons or ghosting:
 * - Top-left purple-pink-blue circular Menu button
 * - Camera pill, centered Microphone orb (breathing rings + symmetric sound waves), Chat pill
 * - Single horizontal Dock with exact original brand logos:
 *   WhatsApp (green speech bubble + handset), IMO (cyan speech bubble), Messenger (purple bubble + lightning),
 *   YouTube (red beamed music note), Contacts (yellow outline person), Settings (white-blue rotating gear)
 */
@Composable
fun LxrTopLeftMenuButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val inf = rememberInfiniteTransition(label = "menu_btn_pulse")
  val glow by
    inf.animateFloat(
      initialValue = 0.65f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "menu_glow",
    )

  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.91f else 0.98f + glow * 0.04f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "menu_scale",
  )

  Box(
    modifier =
      modifier
        .size(48.dp)
        .scale(scale)
        .testTag("menu_button")
        .semantics { contentDescription = "Open LXR AI Menu" }
        .lxrGlassOrbSurface(
          accentColor = LxrGlassIconPalette.FrostedSkyHalo,
          pulse = glow,
          elevation = (10f + glow * 4f).dp,
        )
        .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Filled.Menu,
      contentDescription = "Menu",
      tint = Color.White,
      modifier = Modifier.size(24.dp),
    )
  }
}

@Composable
fun LxrMicMutePillButton(
  isMuted: Boolean,
  homeTheme: HomeTheme,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val inf = rememberInfiniteTransition(label = "mic_mute_btn")
  val pulse by
    inf.animateFloat(
      initialValue = 0.45f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(tween(if (isMuted) 950 else 1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "mute_pulse",
    )

  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.91f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "mute_scale",
  )

  val accentColor =
    when {
      isMuted -> CYBER_RED
      homeTheme == HomeTheme.LXR_STUDIO -> Color(0xFF00F0FF)
      homeTheme == HomeTheme.ARIA_CYBER_ROOM -> Color(0xFFA78BFA)
      homeTheme == HomeTheme.AI_GIRLFRIEND -> Color(0xFFFF4D9D)
      else -> Color(0xFF00E676)
    }
  val bgColors =
    when {
      isMuted -> listOf(Color(0xF03D081C), Color(0xF01C0410))
      homeTheme == HomeTheme.LXR_STUDIO -> listOf(Color(0xEB071B3D), Color(0xEC030D24))
      homeTheme == HomeTheme.ARIA_CYBER_ROOM -> listOf(Color(0xEB1B1038), Color(0xEC0B071C))
      homeTheme == HomeTheme.AI_GIRLFRIEND -> listOf(Color(0xEB3B0D28), Color(0xEC1A0618))
      else -> listOf(Color(0xEB072329), Color(0xEC041219))
    }

  val shape = remember { RoundedCornerShape(999.dp) }
  val label = if (isMuted) "Muted" else "Mute"

  Box(
    modifier =
      modifier
        .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
        .scale(scale)
        .testTag("mic_mute_button")
        .semantics {
          contentDescription = if (isMuted) "Unmute microphone" else "Mute microphone"
        }
        .clickable(interactionSource = interaction, indication = null, onClick = onToggle),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier
          .shadow((8f + pulse * 5f).dp, shape, spotColor = accentColor)
          .clip(shape)
          .background(
            Brush.verticalGradient(
              listOf(
                Color.White.copy(alpha = if (isMuted) 0.20f else 0.32f),
                bgColors.first(),
                bgColors.last(),
              )
            ),
            shape,
          )
          .border(
            width = 1.6.dp,
            brush =
              Brush.verticalGradient(
                listOf(
                  Color.White.copy(alpha = 0.88f),
                  accentColor.copy(alpha = if (isMuted) 0.78f + pulse * 0.22f else 0.65f + pulse * 0.30f),
                  Color.White.copy(alpha = 0.45f),
                )
              ),
            shape = shape,
          )
          .padding(horizontal = 13.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
        contentDescription = null,
        tint = if (isMuted) CYBER_RED else Color.White,
        modifier = Modifier.size(14.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text(
        text = label,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun LxrVoiceControlStrip(
  isRunning: Boolean,
  camOn: Boolean,
  onCam: () -> Unit,
  onMic: () -> Unit,
  onChat: () -> Unit,
  modifier: Modifier = Modifier,
  beamAccent: Color = Color(0xFF00F0FF),
) {
  val inf = rememberInfiniteTransition(label = "voice_strip")
  val pulse by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(if (isRunning) 1100 else 2100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "voice_pulse",
    )
  val waveExpand by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(if (isRunning) 1200 else 2400, easing = LinearEasing), RepeatMode.Restart),
      label = "mic_wave_expand",
    )

  Box(
    modifier = modifier.fillMaxWidth().height(84.dp),
    contentAlignment = Alignment.Center,
  ) {
    // Signature Theme 1 luminous horizontal cyan energy beam + twin side star flares + multi-pass radiant Mic halo + 3 crisp soundwave arcs
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width * 0.5f
      val cy = size.height * 0.5f
      val baseR = 36.dp.toPx()

      // Soft wide cyan-blue bloom behind Camera & Chat chamfered pills (Theme 1 neon parallax bloom)
      val camCx = size.width * 0.253f
      val chatCx = size.width * 0.747f
      drawCircle(
        brush =
          Brush.radialGradient(
            listOf(Color(0xFF00F0FF).copy(alpha = 0.26f + pulse * 0.14f), Color.Transparent),
            center = Offset(camCx, cy),
            radius = 44.dp.toPx(),
          ),
        radius = 44.dp.toPx(),
        center = Offset(camCx, cy),
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            listOf(Color(0xFF00F0FF).copy(alpha = 0.26f + (1f - pulse) * 0.14f), Color.Transparent),
            center = Offset(chatCx, cy),
            radius = 44.dp.toPx(),
          ),
        radius = 44.dp.toPx(),
        center = Offset(chatCx, cy),
      )

      // Multi-pass wide cyan-blue bloom behind center Mic orb matching Theme 1
      drawCircle(
        brush =
          Brush.radialGradient(
            listOf(
              Color(0xFF00F0FF).copy(alpha = 0.56f + pulse * 0.20f),
              Color(0xFF2563EB).copy(alpha = 0.36f + pulse * 0.12f),
              Color.Transparent,
            ),
            center = Offset(cx, cy),
            radius = 60.dp.toPx(),
          ),
        radius = 60.dp.toPx(),
        center = Offset(cx, cy),
      )

      // Bright horizontal energy beam behind Camera - Mic - Chat
      drawLine(
        brush =
          Brush.horizontalGradient(
            listOf(
              Color.Transparent,
              beamAccent.copy(alpha = 0.72f),
              Color.White.copy(alpha = 0.90f),
              beamAccent.copy(alpha = 0.72f),
              Color.Transparent,
            )
          ),
        start = Offset(size.width * 0.04f, cy),
        end = Offset(size.width * 0.96f, cy),
        strokeWidth = 2.2.dp.toPx(),
      )

      // Left & Right 4-point star flares beside Camera & Chat pills
      drawStarFlare(Offset(size.width * 0.125f, cy), (7.5f + pulse * 1.5f).dp.toPx(), beamAccent)
      drawStarFlare(Offset(size.width * 0.875f, cy), (7.5f + (1f - pulse) * 1.5f).dp.toPx(), beamAccent)

      // Concentric circular breathing wave around Mic
      val ringR = baseR + waveExpand * 18.dp.toPx()
      val ringAlpha = (1f - waveExpand) * (if (isRunning) 0.84f else 0.56f)
      drawCircle(
        brush = Brush.sweepGradient(listOf(Color(0xFF00F0FF), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFF00F0FF))),
        radius = ringR,
        center = Offset(cx, cy),
        alpha = ringAlpha,
        style = Stroke(width = if (isRunning) 2.6.dp.toPx() else 1.9.dp.toPx()),
      )

      // 3 crisp glowing curved cyan-white soundwave arcs closely hugging left and right of Microphone orb
      for (idx in 1..3) {
        val rx = (38.5f + idx * 5.8f).dp.toPx()
        val ry = (23f + idx * 3.5f).dp.toPx()
        val arcAlpha = (0.60f + pulse * 0.36f) * (1f - (idx - 1) * 0.18f)
        val arcColor = if (idx == 1) Color.White.copy(alpha = arcAlpha) else Color(0xFF00F0FF).copy(alpha = arcAlpha)
        drawArc(
          color = arcColor,
          startAngle = 146f,
          sweepAngle = 68f,
          useCenter = false,
          topLeft = Offset(cx - rx, cy - ry),
          size = Size(rx * 2f, ry * 2f),
          style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round),
        )
        drawArc(
          color = arcColor,
          startAngle = -34f,
          sweepAngle = 68f,
          useCenter = false,
          topLeft = Offset(cx - rx, cy - ry),
          size = Size(rx * 2f, ry * 2f),
          style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // 1. Glowing Cyan Camera Chamfered Pill
      OriginalCameraPillButton(
        camOn = camOn,
        pulse = pulse,
        onClick = onCam,
      )

      // 2. Centered Luminous Sky-Blue / White Frosted Halo Microphone Orb (Ref Images 1 & 2)
      val micInteraction = remember { MutableInteractionSource() }
      val micPressed by micInteraction.collectIsPressedAsState()
      val micScale by animateFloatAsState(
        targetValue = if (micPressed) 0.92f else 1f + pulse * (if (isRunning) 0.06f else 0.03f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "mic_scale",
      )
      Box(
        modifier =
          Modifier
            .size(76.dp)
            .scale(micScale)
            .testTag("mic_button")
            .semantics { contentDescription = "Microphone Toggle" }
            .shadow(22.dp, CircleShape, spotColor = if (isRunning) CYBER_RED else LxrGlassIconPalette.FrostedSkyHalo)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                colors =
                  if (isRunning) {
                    listOf(Color(0xFFFF4D8D), Color(0xFFE11D48), Color(0xFF38BDF8))
                  } else {
                    listOf(Color(0xFF93C5FD), Color(0xFF38BDF8), Color(0xFF2563EB))
                  }
              )
            )
            .border(
              width = 3.2.dp,
              brush =
                Brush.verticalGradient(
                  if (isRunning) listOf(Color.White, CYBER_RED, Color.White.copy(alpha = 0.8f))
                  else listOf(Color.White, Color(0xFF7DD3FC), Color.White.copy(alpha = 0.85f))
                ),
              shape = CircleShape,
            )
            .clickable(interactionSource = micInteraction, indication = null, onClick = onMic),
        contentAlignment = Alignment.Center,
      ) {
        // Inner crisp frosted white core orb matching Reference Image 1
        Box(
          modifier =
            Modifier
              .size(52.dp)
              .shadow(8.dp, CircleShape, spotColor = Color.White)
              .clip(CircleShape)
              .background(
                Brush.verticalGradient(
                  if (isRunning) listOf(Color(0xFFFFF1F5), Color(0xFFFECDD3))
                  else listOf(Color.White, Color(0xFFE0F2FE))
                )
              )
              .border(1.4.dp, Color.White, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Mic,
            contentDescription = "Microphone",
            tint = if (isRunning) Color(0xFFE11D48) else Color(0xFF0284C7),
            modifier = Modifier.size(30.dp),
          )
        }
      }

      // 3. Glowing Cyan Chat Chamfered Pill
      OriginalChatPillButton(
        pulse = 1f - pulse,
        onClick = onChat,
      )
    }
  }
}

@Composable
private fun OriginalCameraPillButton(
  camOn: Boolean,
  pulse: Float,
  onClick: () -> Unit,
) {
  val shape = remember { RoundedCornerShape(999.dp) }
  val glow = if (camOn) CYBER_GREEN else LxrGlassIconPalette.FrostedSkyHalo
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.92f else 0.985f + pulse * 0.03f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "cam_pill_scale",
  )

  Box(
    modifier =
      Modifier
        .scale(scale)
        .size(width = 68.dp, height = 44.dp)
        .testTag("cam_button")
        .semantics { contentDescription = "Camera" }
        .shadow((11f + pulse * 6f).dp, shape, spotColor = glow)
        .clip(shape)
        .background(
          Brush.verticalGradient(
            listOf(
              Color.White.copy(alpha = 0.72f),
              glow.copy(alpha = 0.42f),
              Color(0xDD1E3A8A),
            )
          ),
          shape,
        )
        .border(
          width = 2.0.dp,
          brush = Brush.verticalGradient(listOf(Color.White, glow.copy(alpha = 0.85f + pulse * 0.15f), Color.White.copy(alpha = 0.70f))),
          shape = shape,
        )
        .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(24.dp)) {
      val w = size.width
      val h = size.height
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.30f, h * 0.14f),
        size = Size(w * 0.40f, h * 0.18f),
        cornerRadius = CornerRadius(2.dp.toPx()),
      )
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.08f, h * 0.25f),
        size = Size(w * 0.84f, h * 0.60f),
        cornerRadius = CornerRadius(4.dp.toPx()),
      )
      drawCircle(
        color = Color(0xFF0A1D3E),
        radius = w * 0.18f,
        center = Offset(w * 0.50f, h * 0.56f),
      )
      drawCircle(
        color = Color.White,
        radius = w * 0.11f,
        center = Offset(w * 0.50f, h * 0.56f),
      )
      drawCircle(
        color = Color(0xFF0A1D3E),
        radius = w * 0.045f,
        center = Offset(w * 0.77f, h * 0.39f),
      )
    }
  }
}

@Composable
private fun OriginalChatPillButton(
  pulse: Float,
  onClick: () -> Unit,
) {
  val shape = remember { RoundedCornerShape(999.dp) }
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.92f else 0.985f + pulse * 0.03f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "chat_pill_scale",
  )

  Box(
    modifier =
      Modifier
        .scale(scale)
        .size(width = 68.dp, height = 44.dp)
        .testTag("chat_button")
        .semantics { contentDescription = "Chat" }
        .shadow((11f + pulse * 6f).dp, shape, spotColor = LxrGlassIconPalette.FrostedSkyHalo)
        .clip(shape)
        .background(
          Brush.verticalGradient(
            listOf(
              Color.White.copy(alpha = 0.72f),
              LxrGlassIconPalette.FrostedSkyHalo.copy(alpha = 0.42f),
              Color(0xDD1E3A8A),
            )
          ),
          shape,
        )
        .border(
          width = 2.0.dp,
          brush = Brush.verticalGradient(listOf(Color.White, LxrGlassIconPalette.FrostedCyanGlow.copy(alpha = 0.85f + pulse * 0.15f), Color.White.copy(alpha = 0.70f))),
          shape = shape,
        )
        .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(22.dp)) {
      val w = size.width
      val h = size.height
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.10f, h * 0.14f),
        size = Size(w * 0.80f, h * 0.58f),
        cornerRadius = CornerRadius(3.5.dp.toPx()),
        style = Stroke(width = 2.0.dp.toPx()),
      )
      drawLine(
        color = Color.White,
        start = Offset(w * 0.28f, h * 0.36f),
        end = Offset(w * 0.72f, h * 0.36f),
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round,
      )
      drawLine(
        color = Color.White,
        start = Offset(w * 0.28f, h * 0.51f),
        end = Offset(w * 0.58f, h * 0.51f),
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }
  }
}

/**
 * Single Original Horizontal Dock Panel matching Theme 1 (`home_bg.png`) neon cyan glow & clean glass tiles:
 * WhatsApp (Green), IMO (Cyan), Messenger (Purple), YouTube (Red Music Note), Contacts (Yellow), Settings (White/Blue Rotating Gear).
 */
@Composable
fun LxrDockAppsRow(
  onWhatsApp: () -> Unit,
  onImo: () -> Unit,
  onMessenger: () -> Unit,
  onYouTube: () -> Unit,
  onContacts: () -> Unit,
  onSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val inf = rememberInfiniteTransition(label = "dock_animations")
  val gearAngle by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(tween(6500, easing = LinearEasing)),
      label = "settings_gear_rotate",
    )
  val pulse by
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "dock_pulse",
    )

  Box(
    modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .lxrFrostedGlassDockBar(pulse = pulse, cornerRadius = 24.dp)
          .padding(horizontal = 8.dp, vertical = 7.dp),
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DockOriginalItem(
        label = "WhatsApp",
        accent = LxrGlassIconPalette.WhatsAppGreen,
        pulse = pulse,
        tag = "dock_whatsapp",
        onClick = onWhatsApp,
        modifier = Modifier.weight(1f),
      ) {
        drawGlass3DWhatsAppIcon(pulse)
      }
      DockOriginalItem(
        label = "IMO",
        accent = LxrGlassIconPalette.ImoCyan,
        pulse = 1f - pulse,
        tag = "dock_imo",
        onClick = onImo,
        modifier = Modifier.weight(1f),
      ) {
        drawGlass3DImoIcon(1f - pulse)
      }
      DockOriginalItem(
        label = "Messenger",
        accent = LxrGlassIconPalette.MessengerPurple,
        pulse = pulse,
        tag = "dock_messenger",
        onClick = onMessenger,
        modifier = Modifier.weight(1f),
      ) {
        drawGlass3DMessengerIcon(pulse)
      }
      DockOriginalItem(
        label = "YouTube",
        accent = LxrGlassIconPalette.YouTubeRed,
        pulse = 1f - pulse,
        tag = "dock_youtube",
        onClick = onYouTube,
        modifier = Modifier.weight(1f),
      ) {
        drawGlass3DYouTubePlayIcon(1f - pulse)
      }
      DockOriginalItem(
        label = "Contacts",
        accent = LxrGlassIconPalette.ContactsGold,
        pulse = pulse,
        tag = "dock_contacts",
        onClick = onContacts,
        modifier = Modifier.weight(1f),
      ) {
        drawGlass3DContactsIcon(pulse)
      }
      DockOriginalItem(
        label = "Settings",
        accent = LxrGlassIconPalette.FrostedSteelBlue,
        pulse = 1f - pulse,
        tag = "dock_settings",
        onClick = onSettings,
        modifier = Modifier.weight(1f),
        iconRotationDeg = gearAngle,
      ) {
        drawGlass3DSettingsGearIcon()
      }
    }

    // Top-center and Bottom-center subtle diamond energy nodes
    Canvas(modifier = Modifier.matchParentSize()) {
      drawDiamondStarNode(Offset(size.width * 0.5f, 1.dp.toPx()), (4.0f + pulse * 1.2f).dp.toPx(), Color(0xFF00E5FF))
      drawDiamondStarNode(Offset(size.width * 0.5f, size.height - 1.dp.toPx()), (4.0f + (1f - pulse) * 1.2f).dp.toPx(), Color(0xFF00E5FF))
    }
  }
}

@Composable
private fun DockOriginalItem(
  label: String,
  accent: Color,
  pulse: Float,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  iconRotationDeg: Float = 0f,
  drawIcon: DrawScope.() -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.90f else 1f + pulse * 0.025f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "dock_item_scale_$tag",
  )

  Column(
    modifier =
      modifier
        .scale(scale)
        .heightIn(min = 54.dp)
        .testTag(tag)
        .semantics { contentDescription = label }
        .clip(RoundedCornerShape(14.dp))
        .background(
          Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.84f), Color(0xFFE0EEFF).copy(alpha = 0.72f))
          )
        )
        .border(
          width = 1.1.dp,
          brush = Brush.verticalGradient(listOf(Color.White, accent.copy(alpha = 0.35f + pulse * 0.25f))),
          shape = RoundedCornerShape(14.dp),
        )
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .padding(vertical = 5.dp, horizontal = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier =
        Modifier
          .size(26.dp)
          .let { if (iconRotationDeg != 0f) it.rotate(iconRotationDeg) else it },
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawIcon()
      }
    }
    Spacer(Modifier.height(3.dp))
    Text(
      text = label,
      color = Color(0xFF0F172A),
      fontSize = 8.8.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun DrawScope.drawStarFlare(center: Offset, r: Float, color: Color) {
  drawCircle(
    brush = Brush.radialGradient(listOf(Color.White, color.copy(alpha = 0.6f), Color.Transparent), center = center, radius = r * 1.6f),
    radius = r * 1.6f,
    center = center,
  )
  val path =
    Path().apply {
      moveTo(center.x, center.y - r)
      lineTo(center.x + r * 0.25f, center.y - r * 0.25f)
      lineTo(center.x + r, center.y)
      lineTo(center.x + r * 0.25f, center.y + r * 0.25f)
      lineTo(center.x, center.y + r)
      lineTo(center.x - r * 0.25f, center.y + r * 0.25f)
      lineTo(center.x - r, center.y)
      lineTo(center.x - r * 0.25f, center.y - r * 0.25f)
      close()
    }
  drawPath(path, color = Color.White.copy(alpha = 0.92f))
}

private fun DrawScope.drawDiamondStarNode(center: Offset, r: Float, color: Color) {
  drawCircle(
    brush = Brush.radialGradient(listOf(color.copy(alpha = 0.70f), Color.Transparent), center = center, radius = r * 2.2f),
    radius = r * 2.2f,
    center = center,
  )
  val path =
    Path().apply {
      moveTo(center.x, center.y - r)
      lineTo(center.x + r * 0.85f, center.y)
      lineTo(center.x, center.y + r)
      lineTo(center.x - r * 0.85f, center.y)
      close()
    }
  drawPath(path, color = color.copy(alpha = 0.95f))
  drawCircle(color = Color.White, radius = r * 0.38f, center = center)
}
