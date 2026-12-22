package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import com.example.data.model.AspectRatioOption
import com.example.data.model.BgmMood
import com.example.data.model.StoryboardScene
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates clean, atmospheric on-device mood-matched scene visuals so Video Studio
 * can still assemble a smooth 30 FPS playable MP4 with real voiceover dialogue & stereo BGM
 * even when cloud image-frame generation is temporarily unavailable or out of quota.
 */
object MoodSceneRenderer {

    fun paletteForMood(mood: BgmMood, sceneIndex: Int): IntArray = when (mood) {
        BgmMood.EPIC_CINEMATIC -> arrayOf(
            intArrayOf(Color.rgb(12, 18, 38), Color.rgb(34, 62, 118), Color.rgb(255, 168, 72)),
            intArrayOf(Color.rgb(18, 12, 34), Color.rgb(88, 36, 98), Color.rgb(255, 116, 134)),
            intArrayOf(Color.rgb(10, 26, 40), Color.rgb(20, 96, 132), Color.rgb(88, 224, 240))
        )[sceneIndex % 3]

        BgmMood.ROMANTIC_ACOUSTIC -> arrayOf(
            intArrayOf(Color.rgb(44, 18, 42), Color.rgb(156, 62, 108), Color.rgb(255, 184, 168)),
            intArrayOf(Color.rgb(34, 22, 54), Color.rgb(128, 78, 162), Color.rgb(255, 198, 222)),
            intArrayOf(Color.rgb(52, 24, 34), Color.rgb(186, 92, 96), Color.rgb(255, 214, 170))
        )[sceneIndex % 3]

        BgmMood.SUSPENSE_THRILLER -> arrayOf(
            intArrayOf(Color.rgb(8, 12, 20), Color.rgb(24, 42, 62), Color.rgb(72, 162, 188)),
            intArrayOf(Color.rgb(14, 10, 18), Color.rgb(52, 28, 56), Color.rgb(176, 64, 92)),
            intArrayOf(Color.rgb(10, 18, 18), Color.rgb(26, 62, 58), Color.rgb(112, 196, 168))
        )[sceneIndex % 3]

        BgmMood.UPBEAT_ACTION -> arrayOf(
            intArrayOf(Color.rgb(16, 16, 26), Color.rgb(186, 42, 42), Color.rgb(255, 196, 48)),
            intArrayOf(Color.rgb(10, 18, 32), Color.rgb(28, 92, 212), Color.rgb(0, 229, 255)),
            intArrayOf(Color.rgb(24, 12, 32), Color.rgb(168, 28, 148), Color.rgb(255, 96, 72))
        )[sceneIndex % 3]

        BgmMood.COMEDY_PLAYFUL -> arrayOf(
            intArrayOf(Color.rgb(28, 36, 96), Color.rgb(84, 122, 224), Color.rgb(255, 210, 72)),
            intArrayOf(Color.rgb(58, 24, 78), Color.rgb(182, 68, 168), Color.rgb(104, 228, 232)),
            intArrayOf(Color.rgb(18, 62, 72), Color.rgb(46, 178, 152), Color.rgb(255, 168, 112))
        )[sceneIndex % 3]

        BgmMood.CYBERPUNK_SYNTH -> arrayOf(
            intArrayOf(Color.rgb(8, 16, 32), Color.rgb(14, 72, 128), Color.rgb(0, 229, 255)),
            intArrayOf(Color.rgb(12, 10, 34), Color.rgb(66, 38, 148), Color.rgb(64, 212, 255)),
            intArrayOf(Color.rgb(8, 24, 28), Color.rgb(12, 118, 122), Color.rgb(88, 255, 206))
        )[sceneIndex % 3]

        BgmMood.DEVOTIONAL_PEACEFUL -> arrayOf(
            intArrayOf(Color.rgb(48, 22, 14), Color.rgb(168, 86, 24), Color.rgb(255, 206, 98)),
            intArrayOf(Color.rgb(36, 18, 38), Color.rgb(126, 62, 112), Color.rgb(255, 198, 128)),
            intArrayOf(Color.rgb(26, 28, 48), Color.rgb(92, 82, 148), Color.rgb(255, 218, 142))
        )[sceneIndex % 3]

        BgmMood.CALM_NATURE -> arrayOf(
            intArrayOf(Color.rgb(16, 48, 42), Color.rgb(42, 128, 102), Color.rgb(198, 236, 162)),
            intArrayOf(Color.rgb(14, 42, 68), Color.rgb(38, 116, 156), Color.rgb(168, 224, 242)),
            intArrayOf(Color.rgb(32, 46, 34), Color.rgb(88, 132, 76), Color.rgb(242, 218, 142))
        )[sceneIndex % 3]
    }

    fun renderSceneCard(
        scene: StoryboardScene,
        sceneIndex: Int,
        totalScenes: Int,
        aspectRatio: AspectRatioOption
    ): Bitmap {
        val (w, h) = when (aspectRatio) {
            AspectRatioOption.PORTRAIT_9_16 -> 720 to 1280
            AspectRatioOption.SQUARE_1_1 -> 960 to 960
            AspectRatioOption.CLASSIC_4_3 -> 960 to 720
            AspectRatioOption.LANDSCAPE_16_9 -> 1280 to 720
        }
        val bitmap = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val colors = paletteForMood(scene.bgmMood, sceneIndex)

        // Deep atmospheric base gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                colors[0], colors[1],
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Soft glowing light orbs for depth during Ken Burns pan/zoom motion
        val angle = sceneIndex * 1.15
        val orb1X = w * (0.28f + 0.16f * cos(angle).toFloat())
        val orb1Y = h * (0.30f + 0.12f * sin(angle).toFloat())
        val orb1Radius = maxOf(w, h) * 0.45f
        val orbPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                orb1X, orb1Y, orb1Radius,
                intArrayOf(
                    Color.argb(145, Color.red(colors[2]), Color.green(colors[2]), Color.blue(colors[2])),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(orb1X, orb1Y, orb1Radius, orbPaint1)

        val orb2X = w * (0.76f - 0.12f * sin(angle).toFloat())
        val orb2Y = h * (0.72f + 0.10f * cos(angle).toFloat())
        val orb2Radius = maxOf(w, h) * 0.36f
        val orbPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                orb2X, orb2Y, orb2Radius,
                intArrayOf(
                    Color.argb(95, Color.red(colors[1]), Color.green(colors[1]), Color.blue(colors[1])),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(orb2X, orb2Y, orb2Radius, orbPaint2)

        // Subtle geometric horizon line & cinematic vignette
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(42, 255, 255, 255)
        }
        canvas.drawCircle(w * 0.5f, h * 0.48f, minOf(w, h) * 0.32f, ringPaint)
        canvas.drawCircle(w * 0.5f, h * 0.48f, minOf(w, h) * 0.44f, ringPaint)

        // Soft bottom scrim for crisp readability
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, h * 0.35f, 0f, h.toFloat(),
                Color.TRANSPARENT, Color.argb(180, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, h * 0.35f, w.toFloat(), h.toFloat(), scrimPaint)

        // Clean scene badge & title typography centered comfortably above caption band
        val padX = (w * 0.10f).toInt()
        val textWidth = (w - padX * 2).coerceAtLeast(240)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
            textSize = (minOf(w, h) * 0.036f).coerceIn(22f, 34f)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            letterSpacing = 0.16f
        }
        canvas.drawText(
            String.format(Locale.US, "SCENE %d / %d", sceneIndex + 1, totalScenes.coerceAtLeast(1)),
            w * 0.5f,
            h * 0.30f,
            badgePaint
        )

        val headline = scene.title.ifBlank { scene.sceneAction.take(44) }.ifBlank { scene.caption.take(44) }
        val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (minOf(w, h) * 0.072f).coerceIn(36f, 70f)
            isFakeBoldText = true
            setShadowLayer(12f, 0f, 4f, Color.argb(140, 0, 0, 0))
        }
        val titleLayout = StaticLayout.Builder
            .obtain(headline, 0, headline.length, headlinePaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.08f)
            .setMaxLines(3)
            .build()

        canvas.save()
        val titleTop = (h * 0.44f - titleLayout.height * 0.5f).coerceAtLeast(h * 0.34f)
        canvas.translate(padX.toFloat(), titleTop)
        titleLayout.draw(canvas)
        canvas.restore()

        val subtitle = scene.sceneAction.ifBlank { scene.visualPrompt }.take(120)
        if (subtitle.isNotBlank()) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 238, 244, 255)
                textSize = (minOf(w, h) * 0.038f).coerceIn(20f, 34f)
            }
            val subLayout = StaticLayout.Builder
                .obtain(subtitle, 0, subtitle.length, subPaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.12f)
                .setMaxLines(3)
                .build()
            canvas.save()
            canvas.translate(padX.toFloat(), (titleTop + titleLayout.height + 24f).coerceAtMost(h * 0.72f))
            subLayout.draw(canvas)
            canvas.restore()
        }

        return bitmap
    }
}
