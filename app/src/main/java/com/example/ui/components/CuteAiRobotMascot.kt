package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Playful, family-friendly animated AI Robot assistant mascot rendered cleanly in Compose Canvas.
 * Features a gentle floating bounce, glowing blue-purple antenna orb, rosy cheeks, and friendly smile.
 */
@Composable
fun CuteAiRobotMascot(
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    animate: Boolean = true,
    contentDescriptionText: String = "Friendly AI Robot Assistant"
) {
    val transition = rememberInfiniteTransition(label = "cute_robot_anim")
    val floatOffset by transition.animateFloat(
        initialValue = if (animate) -3.5f else 0f,
        targetValue = if (animate) 3.5f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robot_float"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robot_antenna_glow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDescriptionText }
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val bobY = if (animate) floatOffset * (h / 100f) else 0f

            // Soft pastel ground shadow
            drawOval(
                color = Color(0xFF3B82F6).copy(alpha = 0.16f),
                topLeft = Offset(w * 0.24f, h * 0.88f),
                size = Size(w * 0.52f, h * 0.09f)
            )

            // Antenna stem
            drawLine(
                color = Color(0xFF6366F1),
                start = Offset(w * 0.50f, h * 0.25f + bobY),
                end = Offset(w * 0.50f, h * 0.13f + bobY),
                strokeWidth = w * 0.045f,
                cap = StrokeCap.Round
            )

            // Glowing antenna orb
            drawCircle(
                color = Color(0xFF8B5CF6).copy(alpha = 0.28f * glowPulse),
                radius = w * 0.10f,
                center = Offset(w * 0.50f, h * 0.11f + bobY)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF93C5FD), Color(0xFF7C3AED)),
                    center = Offset(w * 0.48f, h * 0.09f + bobY),
                    radius = w * 0.07f
                ),
                radius = w * 0.062f,
                center = Offset(w * 0.50f, h * 0.11f + bobY)
            )

            // Cute side ear pods
            drawRoundRect(
                color = Color(0xFF7C3AED),
                topLeft = Offset(w * 0.11f, h * 0.36f + bobY),
                size = Size(w * 0.10f, h * 0.17f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
            )
            drawRoundRect(
                color = Color(0xFF7C3AED),
                topLeft = Offset(w * 0.79f, h * 0.36f + bobY),
                size = Size(w * 0.10f, h * 0.17f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
            )

            // Rounded cute body
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFEFF6FF), Color(0xFFDBEAFE))
                ),
                topLeft = Offset(w * 0.27f, h * 0.62f + bobY),
                size = Size(w * 0.46f, h * 0.23f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
            )
            drawRoundRect(
                color = Color(0xFF3B82F6),
                topLeft = Offset(w * 0.27f, h * 0.62f + bobY),
                size = Size(w * 0.46f, h * 0.23f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                style = Stroke(width = w * 0.025f)
            )

            // Chest heart/spark badge
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF38BDF8), Color(0xFF8B5CF6))
                ),
                radius = w * 0.055f,
                center = Offset(w * 0.50f, h * 0.74f + bobY)
            )

            // Friendly waving arms
            drawRoundRect(
                color = Color(0xFF3B82F6),
                topLeft = Offset(w * 0.14f, h * 0.65f + bobY),
                size = Size(w * 0.11f, h * 0.15f),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
            )
            drawRoundRect(
                color = Color(0xFF3B82F6),
                topLeft = Offset(w * 0.75f, h * 0.59f + bobY),
                size = Size(w * 0.11f, h * 0.16f),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
            )

            // Head outer shell (clean white & soft blue gradient)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFEFF6FF))
                ),
                topLeft = Offset(w * 0.18f, h * 0.23f + bobY),
                size = Size(w * 0.64f, h * 0.43f),
                cornerRadius = CornerRadius(w * 0.20f, w * 0.20f)
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF3B82F6), Color(0xFF8B5CF6))
                ),
                topLeft = Offset(w * 0.18f, h * 0.23f + bobY),
                size = Size(w * 0.64f, h * 0.43f),
                cornerRadius = CornerRadius(w * 0.20f, w * 0.20f),
                style = Stroke(width = w * 0.032f)
            )

            // Dark friendly visor screen
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF1E293B), Color(0xFF312E81))
                ),
                topLeft = Offset(w * 0.25f, h * 0.30f + bobY),
                size = Size(w * 0.50f, h * 0.28f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
            )

            // Bright cheerful sky-blue eyes with sparkle highlight
            val leftEyeCenter = Offset(w * 0.39f, h * 0.42f + bobY)
            val rightEyeCenter = Offset(w * 0.61f, h * 0.42f + bobY)
            drawCircle(color = Color(0xFF38BDF8), radius = w * 0.055f, center = leftEyeCenter)
            drawCircle(color = Color(0xFF38BDF8), radius = w * 0.055f, center = rightEyeCenter)
            drawCircle(
                color = Color.White,
                radius = w * 0.022f,
                center = Offset(leftEyeCenter.x - w * 0.016f, leftEyeCenter.y - w * 0.016f)
            )
            drawCircle(
                color = Color.White,
                radius = w * 0.022f,
                center = Offset(rightEyeCenter.x - w * 0.016f, rightEyeCenter.y - w * 0.016f)
            )

            // Soft rosy pastel cheeks
            drawOval(
                color = Color(0xFFF472B6).copy(alpha = 0.55f),
                topLeft = Offset(w * 0.28f, h * 0.47f + bobY),
                size = Size(w * 0.08f, h * 0.045f)
            )
            drawOval(
                color = Color(0xFFF472B6).copy(alpha = 0.55f),
                topLeft = Offset(w * 0.64f, h * 0.47f + bobY),
                size = Size(w * 0.08f, h * 0.045f)
            )

            // Happy smiling mouth curve
            val smilePath = Path().apply {
                moveTo(w * 0.43f, h * 0.50f + bobY)
                quadraticTo(
                    w * 0.50f,
                    h * 0.56f + bobY,
                    w * 0.57f,
                    h * 0.50f + bobY
                )
            }
            drawPath(
                path = smilePath,
                color = Color(0xFF7DD3FC),
                style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
            )
        }
    }
}
