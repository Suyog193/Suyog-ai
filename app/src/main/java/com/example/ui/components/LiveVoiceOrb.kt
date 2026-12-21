package com.example.ui.components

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class LiveOrbVisualState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    PAUSED
}

/**
 * Ultra-smooth 60–144Hz Google Assistant / Gemini Live-inspired audio-reactive voice orb.
 *
 * Uses a single lightweight `Canvas` pass with spring-smoothed audio amplitude so it never
 * causes layout thrashing, jank, or frame drops during live voice conversations.
 */
@Composable
fun LiveVoiceOrb(
    state: LiveOrbVisualState,
    rmsLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 112.dp
) {
    val smoothRms by animateFloatAsState(
        targetValue = when (state) {
            LiveOrbVisualState.LISTENING -> rmsLevel.coerceIn(0.12f, 1f)
            LiveOrbVisualState.SPEAKING -> 0.58f
            LiveOrbVisualState.THINKING -> 0.32f
            else -> 0.08f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "live_orb_rms"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "live_orb_motion")
    val phaseAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    LiveOrbVisualState.THINKING -> 1100
                    LiveOrbVisualState.SPEAKING -> 1400
                    LiveOrbVisualState.LISTENING -> 1700
                    else -> 3600
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase_angle"
    )

    val breath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    // Google/Gemini-inspired luminous harmonic colors derived cleanly from theme + brand spectrum
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    val auraColors = remember(state, primaryColor, secondaryColor, tertiaryColor, errorColor) {
        when (state) {
            LiveOrbVisualState.LISTENING -> listOf(
                Color(0xFF4285F4),
                Color(0xFF34A853),
                Color(0xFFFBBC05),
                Color(0xFFEA4335)
            )
            LiveOrbVisualState.THINKING -> listOf(
                Color(0xFF4285F4),
                Color(0xFF8B5CF6),
                Color(0xFF06B6D4),
                primaryColor
            )
            LiveOrbVisualState.SPEAKING -> listOf(
                Color(0xFF2563EB),
                Color(0xFF7C3AED),
                Color(0xFF06B6D4),
                secondaryColor
            )
            LiveOrbVisualState.PAUSED -> listOf(
                secondaryColor.copy(alpha = 0.7f),
                tertiaryColor.copy(alpha = 0.7f)
            )
            LiveOrbVisualState.IDLE -> listOf(
                Color(0xFF3B82F6),
                Color(0xFF7C3AED),
                primaryColor
            )
        }
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(orbSize)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            val coreR = maxR * 0.56f

            // Outer audio-reactive halo ring
            val outerR = coreR + (maxR - coreR) * (0.35f + 0.65f * smoothRms) * (0.90f + 0.10f * breath)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auraColors.first().copy(alpha = if (state == LiveOrbVisualState.IDLE) 0.16f else 0.34f),
                        auraColors.last().copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerR
                ),
                radius = outerR,
                center = center
            )

            // Secondary harmonic pulsing ring when Listening / Speaking / Thinking
            if (state != LiveOrbVisualState.IDLE && state != LiveOrbVisualState.PAUSED) {
                val ringR = coreR + (maxR - coreR) * (0.28f + 0.55f * ((sin(phaseAngle) + 1f) / 2f) * smoothRms)
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = auraColors + auraColors.first(),
                        center = center
                    ),
                    radius = ringR,
                    center = center,
                    style = Stroke(width = 3.dp.toPx()),
                    alpha = 0.75f
                )

                // Orbiting luminous Gemini-style energy spark while thinking
                if (state == LiveOrbVisualState.THINKING) {
                    val orbitR = coreR + (maxR - coreR) * 0.45f
                    val sparkCenter = Offset(
                        x = center.x + cos(phaseAngle) * orbitR,
                        y = center.y + sin(phaseAngle) * orbitR
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f),
                        radius = 4.dp.toPx(),
                        center = sparkCenter
                    )
                }
            }
        }

        // Tactile core button with live 4-bar Google Assistant equalizer when speaking/listening
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = if (state == LiveOrbVisualState.IDLE) 6.dp else 10.dp,
            modifier = Modifier
                .size(orbSize * 0.62f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                    role = Role.Button,
                    onClick = onClick
                )
                .testTag("assistant_mic_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val shift = sin(phaseAngle) * size.width * 0.18f
                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = if (state == LiveOrbVisualState.LISTENING) {
                                listOf(Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFF0EA5E9))
                            } else if (state == LiveOrbVisualState.SPEAKING) {
                                listOf(Color(0xFF4F46E5), Color(0xFF06B6D4), Color(0xFF8B5CF6))
                            } else {
                                listOf(primaryColor, secondaryColor)
                            },
                            start = Offset(shift, 0f),
                            end = Offset(size.width - shift, size.height)
                        )
                    )

                    // Draw animated 4-bar Google Assistant voice equalizer inside orb when Speaking or Listening
                    if (state == LiveOrbVisualState.LISTENING || state == LiveOrbVisualState.SPEAKING) {
                        val barCount = 4
                        val barWidth = 4.5.dp.toPx()
                        val gap = 4.5.dp.toPx()
                        val totalW = barCount * barWidth + (barCount - 1) * gap
                        val startX = (size.width - totalW) / 2f
                        val barColors = listOf(
                            Color.White,
                            Color(0xFFE0F2FE),
                            Color.White,
                            Color(0xFFEDE9FE)
                        )
                        for (i in 0 until barCount) {
                            val wave = (sin(phaseAngle * 1.8f + i * 1.15f) + 1f) / 2f
                            val amp = (0.28f + 0.72f * wave * smoothRms).coerceIn(0.22f, 1f)
                            val barH = size.height * 0.44f * amp
                            val x = startX + i * (barWidth + gap)
                            val y = (size.height - barH) / 2f
                            drawRoundRect(
                                color = barColors[i],
                                topLeft = Offset(x, y),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                            )
                        }
                    }
                }

                when (state) {
                    LiveOrbVisualState.THINKING -> CircularProgressIndicator(
                        color = onPrimaryColor,
                        strokeWidth = 2.8.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    LiveOrbVisualState.PAUSED -> Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = "Resume voice assistant",
                        tint = onPrimaryColor,
                        modifier = Modifier.size(30.dp)
                    )
                    LiveOrbVisualState.IDLE -> Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = "Start Suyog AI Studio Voice Assistant",
                        tint = onPrimaryColor,
                        modifier = Modifier.size(30.dp)
                    )
                    LiveOrbVisualState.LISTENING -> {
                        // Bars already render live audio amplitude; add accessible semantic overlay via clickable orb
                    }
                    LiveOrbVisualState.SPEAKING -> {
                        // Harmonic bars render live speech state; tapping interrupts immediately (barge-in)
                    }
                }
            }
        }
    }
}

/**
 * Sleek 20-bar audio-reactive spectrum strip (Google Assistant / Gemini Live style).
 * Renders cleanly on a single lightweight `Canvas` at native display refresh rate (40–144Hz).
 */
@Composable
fun LiveAudioSpectrumWave(
    state: LiveOrbVisualState,
    rmsLevel: Float,
    modifier: Modifier = Modifier
) {
    val active = state == LiveOrbVisualState.LISTENING || state == LiveOrbVisualState.SPEAKING
    val smoothAmp by animateFloatAsState(
        targetValue = when (state) {
            LiveOrbVisualState.LISTENING -> rmsLevel.coerceIn(0.18f, 1f)
            LiveOrbVisualState.SPEAKING -> 0.72f
            else -> 0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "spectrum_amp"
    )

    val transition = rememberInfiniteTransition(label = "spectrum_wave")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spectrum_phase"
    )

    val spectrumColors = remember {
        listOf(
            Color(0xFF4285F4),
            Color(0xFF6366F1),
            Color(0xFF8B5CF6),
            Color(0xFF06B6D4),
            Color(0xFF34A853)
        )
    }

    if (!active && smoothAmp < 0.03f) return

    Canvas(modifier = modifier) {
        val barCount = 20
        val gap = 4.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = ((size.width - totalGap) / barCount).coerceIn(3.dp.toPx(), 7.dp.toPx())
        val contentWidth = barCount * barWidth + totalGap
        val startX = (size.width - contentWidth) / 2f
        val mid = (barCount - 1) / 2f

        for (i in 0 until barCount) {
            // Taper heights cleanly toward the left/right edges like a real voice envelope
            val distFromCenter = kotlin.math.abs(i - mid) / mid
            val envelope = (1f - 0.58f * distFromCenter * distFromCenter).coerceIn(0.25f, 1f)
            val rippleWave = (sin(wavePhase * 2f + i * 0.62f) + 1f) / 2f
            val heightFraction = (0.18f + 0.82f * rippleWave * smoothAmp * envelope).coerceIn(0.14f, 1f)
            val barH = size.height * heightFraction
            val x = startX + i * (barWidth + gap)
            val y = (size.height - barH) / 2f
            val color = spectrumColors[i % spectrumColors.size].copy(alpha = 0.88f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
