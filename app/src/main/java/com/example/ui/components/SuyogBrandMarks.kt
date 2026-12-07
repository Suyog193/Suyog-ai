package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AuthCanvasBg
import com.example.ui.theme.AuthEmblemEnd
import com.example.ui.theme.AuthEmblemMid
import com.example.ui.theme.AuthEmblemStart
import com.example.ui.theme.AuthTextPrimary
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioViolet
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

@Composable
private fun brandAccentBrush(): Brush = Brush.linearGradient(
    colors = listOf(AuthEmblemStart, AuthEmblemMid, AuthEmblemEnd)
)

@Composable
private fun brandBorderBrush(): Brush = Brush.linearGradient(
    colors = listOf(
        AuthEmblemStart.copy(alpha = 0.95f),
        ElectricCyan.copy(alpha = 0.90f),
        StudioViolet.copy(alpha = 0.85f)
    )
)

/**
 * Square app mark rendering the sculptural Suyog "S" emblem inside a luminous emerald-framed tile
 * with an optional soft emerald radial glow halo.
 */
@Composable
fun SuyogSquareAppMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    cornerRadius: Dp = 10.dp,
    glowEnabled: Boolean = false,
    contentDescription: String? = stringResource(R.string.cd_studio_logo)
) {
    val shape = RoundedCornerShape(cornerRadius)
    val glowModifier = if (glowEnabled) {
        Modifier.drawBehind {
            val haloRadius = this.size.maxDimension * 0.92f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.42f),
                        StudioViolet.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = haloRadius
                ),
                radius = haloRadius,
                center = center
            )
        }
    } else {
        Modifier
    }
    Surface(
        color = Color.Black,
        shape = shape,
        border = BorderStroke(1.25.dp, brandBorderBrush()),
        modifier = modifier
            .then(glowModifier)
            .size(size)
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_suyog_s_brand_1796553731073),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
        )
    }
}

/**
 * Compact inline Suyog "S" brand symbol used in buttons, navigation tabs, cards, and badges.
 */
@Composable
fun SuyogSymbolIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    alpha: Float = 1f,
    contentDescription: String? = null
) {
    val radius = (size * 0.28f).coerceAtLeast(4.dp)
    SuyogSquareAppMark(
        size = size,
        cornerRadius = radius,
        contentDescription = contentDescription,
        modifier = modifier.graphicsLayer { this.alpha = alpha }
    )
}

/**
 * Main horizontal brand lockup (symbol + SUYOG AI STUDIO) for top app bar and headers.
 */
@Composable
fun SuyogHorizontalBrandLogo(
    subtitle: String,
    subtitleColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        SuyogSquareAppMark(
            size = 34.dp,
            cornerRadius = 9.dp,
            glowEnabled = true
        )
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "SUYOG",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "AI STUDIO",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                        brush = brandAccentBrush()
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Centered luxury brand lockup for Login & Welcome screens.
 */
@Composable
fun SuyogLoginBrandLogo(
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        SuyogSquareAppMark(
            size = 90.dp,
            cornerRadius = 24.dp,
            glowEnabled = true,
            contentDescription = stringResource(R.string.cd_studio_logo)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "SUYOG",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                letterSpacing = 4.sp
            ),
            color = AuthTextPrimary
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, StudioViolet.copy(alpha = 0.85f))
                        )
                    )
            )
            Text(
                text = "AI STUDIO",
                style = TextStyle(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 2.8.sp,
                    brush = brandAccentBrush()
                )
            )
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(AuthEmblemEnd.copy(alpha = 0.85f), Color.Transparent)
                        )
                    )
            )
        }
    }
}

/**
 * Compact dashboard sidebar brand header.
 */
@Composable
fun SuyogSidebarBrandLogo(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        SuyogSquareAppMark(
            size = 36.dp,
            cornerRadius = 10.dp,
            contentDescription = null
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Animated loading brand mark for splash / cloud sync loading states.
 */
@Composable
fun SuyogLoadingBrandLogo(
    label: String = "SUYOG AI STUDIO",
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "suyog_brand_loading")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brand_loading_scale"
    )
    val alpha by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brand_loading_alpha"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        SuyogSquareAppMark(
            size = 64.dp,
            cornerRadius = 18.dp,
            glowEnabled = true,
            contentDescription = label,
            modifier = Modifier.graphicsLayer {
                scaleX = pulse
                scaleY = pulse
                this.alpha = alpha
            }
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                letterSpacing = 2.sp,
                brush = brandAccentBrush()
            )
        )
    }
}

private fun easeOutQuart(t: Float): Float {
    val u = t.coerceIn(0f, 1f)
    return 1f - (1f - u).pow(4)
}

private fun easeInOutCubic(t: Float): Float {
    val u = t.coerceIn(0f, 1f)
    return if (u < 0.5f) 4f * u * u * u else 1f - (-2f * u + 2f).pow(3) / 2f
}

private fun segmentProgress(elapsedSec: Float, startSec: Float, durationSec: Float): Float {
    if (durationSec <= 0f) return if (elapsedSec >= startSec) 1f else 0f
    return ((elapsedSec - startSec) / durationSec).coerceIn(0f, 1f)
}

/**
 * 4-second universal 60/120Hz entrance splash animating the Suyog "S" brand symbol above
 * "SUYOG AI STUDIO" silky-smoothly from the bottom up to the center before opening the app.
 *
 * Driven purely by VSYNC-synchronized `withFrameNanos` + draw/layer-phase `graphicsLayer`
 * (ZERO recompositions per frame, immune to OEM Battery Saver / 0x animator-scale settings,
 * and smooth on every Android 7.0 – 16 device from budget phones to 120Hz flagships).
 */
@Composable
fun SuyogIntroSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val elapsedState = remember { mutableFloatStateOf(0f) }
    val totalDurationSec = 4.0f

    LaunchedEffect(Unit) {
        // Wait 2 settled VSYNC frames so cold-start inflation on slower phones never skips opening frames
        withFrameNanos { }
        withFrameNanos { }

        val startNanos = withFrameNanos { it }
        while (true) {
            val frameNanos = withFrameNanos { it }
            val sec = ((frameNanos - startNanos).coerceAtLeast(0L) / 1_000_000_000f)
                .coerceIn(0f, totalDurationSec)
            elapsedState.floatValue = sec
            if (sec >= totalDurationSec) {
                break
            }
        }
        onFinished()
    }

    val touchBlockerSource = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = touchBlockerSource,
                indication = null,
                onClick = {}
            )
            .graphicsLayer {
                // Feather-soft exit fade over the final 0.45s straight into the ready app
                val exitP = easeInOutCubic(segmentProgress(elapsedState.floatValue, 3.55f, 0.45f))
                alpha = 1f - exitP
            }
            .drawBehind {
                // GPU-only ambient dark canvas + breathing aurora halo (zero recompositions)
                drawRect(color = AuthCanvasBg)
                val t = elapsedState.floatValue
                val glowIntro = easeOutQuart(segmentProgress(t, 0.0f, 1.4f))
                val breathe = 0.88f + 0.12f * sin((t * 2.2f).toDouble()).toFloat()
                val glowRadius = (size.minDimension * 0.72f).coerceAtLeast(240f) * (0.85f + 0.15f * glowIntro)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.34f * glowIntro * breathe),
                            StudioViolet.copy(alpha = 0.16f * glowIntro * breathe),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.46f),
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = Offset(size.width * 0.5f, size.height * 0.46f)
                )
            }
            .systemBarsPadding()
            .testTag("suyog_intro_splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val travelPx = remember(maxHeight, density) {
            with(density) { (maxHeight * 0.34f).coerceIn(140.dp, 320.dp).toPx() }
        }
        val logoSize = remember(maxWidth) {
            if (maxWidth < 360.dp) 84.dp else 98.dp
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    // Subtle cinematic zoom-out bloom on exit
                    val exitP = easeInOutCubic(segmentProgress(elapsedState.floatValue, 3.55f, 0.45f))
                    val exitScale = 1f + 0.045f * exitP
                    scaleX = exitScale
                    scaleY = exitScale
                    compositingStrategy = CompositingStrategy.Offscreen
                }
        ) {
            // 1. Suyog "S" Brand Symbol — leads the upward glide with soft emerald halo & scale bloom
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    val t = elapsedState.floatValue
                    val rise = easeOutQuart(segmentProgress(t, 0.04f, 2.05f))
                    val fade = easeOutQuart(segmentProgress(t, 0.04f, 0.65f))
                    val settlePulse = if (t > 2.05f) {
                        1f + 0.018f * sin((t - 2.05f) * PI).toFloat()
                    } else {
                        1f
                    }
                    val scale = (0.80f + 0.20f * rise) * settlePulse
                    translationY = travelPx * (1f - rise)
                    alpha = fade
                    scaleX = scale
                    scaleY = scale
                }
            ) {
                SuyogSquareAppMark(
                    size = logoSize,
                    cornerRadius = 26.dp,
                    glowEnabled = true,
                    contentDescription = stringResource(R.string.cd_studio_logo)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 2. "SUYOG" Primary Title — silky +100ms follow-through behind the symbol
            Text(
                text = "SUYOG",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 32.sp,
                    letterSpacing = 5.5.sp
                ),
                color = AuthTextPrimary,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    val t = elapsedState.floatValue
                    val rise = easeOutQuart(segmentProgress(t, 0.14f, 2.10f))
                    val fade = easeOutQuart(segmentProgress(t, 0.14f, 0.72f))
                    val scale = 0.90f + 0.10f * rise
                    translationY = travelPx * (1f - rise)
                    alpha = fade
                    scaleX = scale
                    scaleY = scale
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 3. "AI STUDIO" Gradient Subtitle & Accent Bars — silky +180ms follow-through
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.graphicsLayer {
                    val t = elapsedState.floatValue
                    val rise = easeOutQuart(segmentProgress(t, 0.22f, 2.12f))
                    val fade = easeOutQuart(segmentProgress(t, 0.22f, 0.78f))
                    translationY = travelPx * (1f - rise)
                    alpha = fade
                }
            ) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(1.5.dp)
                        .graphicsLayer {
                            scaleX = easeOutQuart(segmentProgress(elapsedState.floatValue, 0.45f, 1.4f))
                        }
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, StudioViolet)
                            )
                        )
                )
                Text(
                    text = "AI STUDIO",
                    style = TextStyle(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 3.6.sp,
                        brush = brandAccentBrush()
                    ),
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(1.5.dp)
                        .graphicsLayer {
                            scaleX = easeOutQuart(segmentProgress(elapsedState.floatValue, 0.45f, 1.4f))
                        }
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(ElectricCyan, Color.Transparent)
                            )
                        )
                )
            }
        }
    }
}
