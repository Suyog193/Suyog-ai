package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.util.ArrayDeque
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class LocalPhotoEditIntent {
    CLEAN_WHITE_BG,
    STUDIO_BG,
    BLUR_BG,
    ENHANCE_HD,
    BLACK_AND_WHITE,
    REQUIRES_CLOUD_SEMANTIC_EDIT
}

data class LocalPhotoEditResult(
    val bitmap: Bitmap,
    val label: String
)

/**
 * Pixel-preserving on-device gallery photo editor used strictly as a real local fallback
 * when Gemini native image editing is temporarily quota-limited or offline.
 *
 * IMPORTANT: Never invents a different person or unrelated scene — every edit operates
 * directly on the pixels of the user's actual selected gallery photo.
 * Complex semantic edits (e.g. removing a specific person/object or changing clothes)
 * return null so the UI never pretends an unrelated image is an edit of the user's photo.
 */
object LocalGalleryPhotoEditor {

    fun detectEditIntent(instruction: String): LocalPhotoEditIntent {
        val lower = instruction.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return LocalPhotoEditIntent.REQUIRES_CLOUD_SEMANTIC_EDIT

        // 1. Specific object/person/subject removal, outfit changes, or adding new items MUST always
        //    go through Gemini multimodal editing — even if the user mentions "piche" ("behind me").
        val explicitSemanticObjectRemoval = listOf(
            "remove person", "remove man", "remove woman", "remove boy", "remove girl",
            "remove people", "remove crowd", "remove object", "remove subject", "remove car",
            "remove hand", "remove text", "remove logo", "remove watermark",
            "subject hata", "person hata", "ladka hata", "ladki hata", "object hata",
            "aadmi hata", "log hata", "insaan hata", "cheez hata", "extra subject",
            "unwanted person", "unwanted object",
            "change shirt", "change dress", "change cloth", "kapde bad", "suit pehn",
            "put me", "taj mahal", "beach", "mountain", "paris", "dubai",
            "smile", "hairstyle", "sunglasses", "beard", "makeup"
        )
        if (explicitSemanticObjectRemoval.any { it in lower }) {
            return LocalPhotoEditIntent.REQUIRES_CLOUD_SEMANTIC_EDIT
        }

        val mentionsBackground = listOf("background", "bg", "backdrop", "piche", "peeche", "pichla")
            .any { it in lower }

        if (mentionsBackground) {
            if (listOf("blur", "bokeh", "dslr", "portrait", "dhundhla").any { it in lower }) {
                return LocalPhotoEditIntent.BLUR_BG
            }
            if (listOf("studio", "gradient", "professional", "soft grey", "soft gray").any { it in lower }) {
                return LocalPhotoEditIntent.STUDIO_BG
            }
            if (listOf("clean", "remove", "white", "saaf", "safed", "plain", "clear", "hata", "hatado", "hatao", "transparent", "cutout", "cut out").any { it in lower }) {
                return LocalPhotoEditIntent.CLEAN_WHITE_BG
            }
            return LocalPhotoEditIntent.REQUIRES_CLOUD_SEMANTIC_EDIT
        }

        if (listOf("black and white", "black & white", "b&w", "monochrome", "grayscale", "kala safed").any { it in lower }) {
            return LocalPhotoEditIntent.BLACK_AND_WHITE
        }

        if (listOf("enhance", "hd", "4k", "sharp", "bright", "clarity", "retouch", "quality", "clear photo", "saaf photo", "lighting").any { it in lower }) {
            return LocalPhotoEditIntent.ENHANCE_HD
        }

        return LocalPhotoEditIntent.REQUIRES_CLOUD_SEMANTIC_EDIT
    }

    fun tryLocalEdit(source: Bitmap, instruction: String): LocalPhotoEditResult? {
        if (source.isRecycled || source.width < 32 || source.height < 32) return null
        val intent = detectEditIntent(instruction)
        return when (intent) {
            LocalPhotoEditIntent.CLEAN_WHITE_BG -> {
                val edited = replaceBackground(source, studioGradient = false)
                LocalPhotoEditResult(edited, "On-Device Photo Edit · Clean Background")
            }
            LocalPhotoEditIntent.STUDIO_BG -> {
                val edited = replaceBackground(source, studioGradient = true)
                LocalPhotoEditResult(edited, "On-Device Photo Edit · Studio Backdrop")
            }
            LocalPhotoEditIntent.BLUR_BG -> {
                val edited = blurBackgroundKeepSubject(source)
                LocalPhotoEditResult(edited, "On-Device Photo Edit · Portrait Blur")
            }
            LocalPhotoEditIntent.ENHANCE_HD -> {
                val edited = applyColorMatrix(
                    source = source,
                    contrast = 1.12f,
                    brightness = 8f,
                    saturation = 1.14f
                )
                LocalPhotoEditResult(edited, "On-Device Photo Edit · HD Clarity")
            }
            LocalPhotoEditIntent.BLACK_AND_WHITE -> {
                val edited = applyColorMatrix(
                    source = source,
                    contrast = 1.15f,
                    brightness = 4f,
                    saturation = 0f
                )
                LocalPhotoEditResult(edited, "On-Device Photo Edit · Monochrome")
            }
            LocalPhotoEditIntent.REQUIRES_CLOUD_SEMANTIC_EDIT -> null
        }
    }

    /**
     * Synthesizes a smooth, lighting-matched studio/mood backdrop behind the subject cutout
     * when cloud semantic background replacement is unavailable.
     */
    fun trySmartMoodBackdrop(source: Bitmap, instruction: String): LocalPhotoEditResult? {
        if (source.isRecycled || source.width < 32 || source.height < 32) return null
        val lower = instruction.trim().lowercase(Locale.ROOT)
        val palette = backdropColorsForInstruction(lower) ?: return null

        val work = ensureMutableArgb(source)
        val w = work.width
        val h = work.height
        val fgAlpha = computeForegroundAlphaMask(work)

        val backdrop = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bgCanvas = Canvas(backdrop)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w * 0.25f, h.toFloat(),
                palette,
                null,
                Shader.TileMode.CLAMP
            )
        }
        bgCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

        val srcPixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        work.getPixels(srcPixels, 0, w, 0, 0, w, h)
        backdrop.getPixels(bgPixels, 0, w, 0, 0, w, h)

        val outPixels = IntArray(w * h)
        for (i in srcPixels.indices) {
            val a = fgAlpha[i].coerceIn(0f, 1f)
            val inv = 1f - a
            val sp = srcPixels[i]
            val bp = bgPixels[i]
            outPixels[i] = Color.rgb(
                (Color.red(sp) * a + Color.red(bp) * inv).toInt().coerceIn(0, 255),
                (Color.green(sp) * a + Color.green(bp) * inv).toInt().coerceIn(0, 255),
                (Color.blue(sp) * a + Color.blue(bp) * inv).toInt().coerceIn(0, 255)
            )
        }
        backdrop.recycle()
        if (work != source) work.recycle()

        val result = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(outPixels, 0, w, 0, 0, w, h)
        return LocalPhotoEditResult(result, "Smart Studio Backdrop")
    }

    internal fun backdropColorsForInstruction(lower: String): IntArray? = when {
        listOf("white", "safed", "clean", "plain").any { it in lower } ->
            intArrayOf(Color.rgb(252, 252, 254), Color.rgb(240, 243, 247))
        listOf("black", "dark", "kala", "moody").any { it in lower } ->
            intArrayOf(Color.rgb(18, 22, 32), Color.rgb(8, 10, 14))
        listOf("sunset", "golden", "suraj", "evening", "shaam", "beach").any { it in lower } ->
            intArrayOf(Color.rgb(255, 166, 98), Color.rgb(228, 94, 114), Color.rgb(66, 46, 96))
        listOf("ocean", "sea", "water", "blue", "sky", "neela", "beach").any { it in lower } ->
            intArrayOf(Color.rgb(92, 198, 248), Color.rgb(26, 116, 192), Color.rgb(12, 54, 112))
        listOf("forest", "nature", "green", "garden", "park", "hara", "jungle").any { it in lower } ->
            intArrayOf(Color.rgb(122, 196, 134), Color.rgb(42, 118, 78), Color.rgb(18, 52, 38))
        listOf("night", "space", "star", "raat", "galaxy", "moon").any { it in lower } ->
            intArrayOf(Color.rgb(16, 22, 58), Color.rgb(46, 26, 86), Color.rgb(12, 14, 28))
        listOf("neon", "cyber", "party", "club", "purple").any { it in lower } ->
            intArrayOf(Color.rgb(138, 36, 212), Color.rgb(34, 152, 232), Color.rgb(18, 14, 42))
        listOf("pink", "rose", "pastel", "flower", "romantic", "love").any { it in lower } ->
            intArrayOf(Color.rgb(255, 212, 226), Color.rgb(238, 152, 186), Color.rgb(186, 118, 184))
        listOf("gold", "royal", "luxury", "wedding", "warm", "amber").any { it in lower } ->
            intArrayOf(Color.rgb(248, 212, 128), Color.rgb(198, 128, 48), Color.rgb(82, 42, 20))
        listOf("red", "fire", "dramatic", "laal").any { it in lower } ->
            intArrayOf(Color.rgb(218, 62, 62), Color.rgb(128, 24, 34), Color.rgb(34, 12, 18))
        listOf("studio", "office", "professional", "grey", "gray").any { it in lower } ->
            intArrayOf(Color.rgb(240, 244, 248), Color.rgb(206, 214, 224))
        else ->
            intArrayOf(Color.rgb(232, 238, 246), Color.rgb(176, 196, 220))
    }

    private fun replaceBackground(source: Bitmap, studioGradient: Boolean): Bitmap {
        val work = ensureMutableArgb(source)
        val w = work.width
        val h = work.height
        val fgAlpha = computeForegroundAlphaMask(work)

        val backdrop = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bgCanvas = Canvas(backdrop)
        if (studioGradient) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        Color.rgb(244, 247, 250),
                        Color.rgb(228, 234, 240)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            bgCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        } else {
            bgCanvas.drawColor(Color.WHITE)
        }

        val srcPixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        work.getPixels(srcPixels, 0, w, 0, 0, w, h)
        backdrop.getPixels(bgPixels, 0, w, 0, 0, w, h)

        val outPixels = IntArray(w * h)
        for (i in srcPixels.indices) {
            val a = fgAlpha[i].coerceIn(0f, 1f)
            val inv = 1f - a
            val sp = srcPixels[i]
            val bp = bgPixels[i]
            val r = (Color.red(sp) * a + Color.red(bp) * inv).toInt().coerceIn(0, 255)
            val g = (Color.green(sp) * a + Color.green(bp) * inv).toInt().coerceIn(0, 255)
            val b = (Color.blue(sp) * a + Color.blue(bp) * inv).toInt().coerceIn(0, 255)
            outPixels[i] = Color.rgb(r, g, b)
        }
        backdrop.recycle()
        if (work != source) work.recycle()

        val result = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(outPixels, 0, w, 0, 0, w, h)
        return result
    }

    private fun blurBackgroundKeepSubject(source: Bitmap): Bitmap {
        val work = ensureMutableArgb(source)
        val w = work.width
        val h = work.height
        val fgAlpha = computeForegroundAlphaMask(work)

        // Create smooth DSLR-style bokeh background by downscale-blur-upscale
        val smallW = max(24, w / 10)
        val smallH = max(24, h / 10)
        val tiny = work.scale(smallW, smallH)
        val blurredBg = tiny.scale(w, h)
        tiny.recycle()

        val srcPixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        work.getPixels(srcPixels, 0, w, 0, 0, w, h)
        blurredBg.getPixels(bgPixels, 0, w, 0, 0, w, h)
        blurredBg.recycle()
        if (work != source) work.recycle()

        val outPixels = IntArray(w * h)
        for (i in srcPixels.indices) {
            val a = fgAlpha[i].coerceIn(0f, 1f)
            val inv = 1f - a
            val sp = srcPixels[i]
            val bp = bgPixels[i]
            val r = (Color.red(sp) * a + Color.red(bp) * inv).toInt().coerceIn(0, 255)
            val g = (Color.green(sp) * a + Color.green(bp) * inv).toInt().coerceIn(0, 255)
            val b = (Color.blue(sp) * a + Color.blue(bp) * inv).toInt().coerceIn(0, 255)
            outPixels[i] = Color.rgb(r, g, b)
        }

        val result = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(outPixels, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Border-seeded foreground matte estimator with 3x3 feathered edge smoothing.
     * Operates on a working copy and expands cleanly back to full resolution.
     */
    private fun computeForegroundAlphaMask(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val maxDim = 240
        val scale = min(1f, maxDim.toFloat() / max(w, h).toFloat())
        val sw = max(32, (w * scale).toInt())
        val sh = max(32, (h * scale).toInt())
        val small = if (sw != w || sh != h) bitmap.scale(sw, sh) else bitmap

        val pixels = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        if (small != bitmap) small.recycle()

        // Sample border pixels as background seeds (top, left, right — avoiding bottom-center torso)
        val bgSeeds = mutableListOf<Int>()
        for (x in 0 until sw step max(1, sw / 24)) {
            bgSeeds += pixels[x]
        }
        for (y in 0 until (sh * 0.78f).toInt() step max(1, sh / 24)) {
            bgSeeds += pixels[y * sw]
            bgSeeds += pixels[y * sw + (sw - 1)]
        }

        val isBackground = BooleanArray(sw * sh)
        val queue = ArrayDeque<Int>()

        fun colorDist(p1: Int, p2: Int): Float {
            val dr = Color.red(p1) - Color.red(p2)
            val dg = Color.green(p1) - Color.green(p2)
            val db = Color.blue(p1) - Color.blue(p2)
            return sqrt((dr * dr + dg * dg + db * db).toFloat())
        }

        fun matchesBorderPalette(px: Int): Boolean {
            for (seed in bgSeeds) {
                if (colorDist(px, seed) <= 44f) return true
            }
            return false
        }

        // Seed BFS from image perimeter
        for (x in 0 until sw) {
            val topIdx = x
            if (!isBackground[topIdx]) {
                isBackground[topIdx] = true
                queue.add(topIdx)
            }
        }
        for (y in 0 until (sh * 0.85f).toInt()) {
            val leftIdx = y * sw
            val rightIdx = y * sw + (sw - 1)
            if (!isBackground[leftIdx]) {
                isBackground[leftIdx] = true
                queue.add(leftIdx)
            }
            if (!isBackground[rightIdx]) {
                isBackground[rightIdx] = true
                queue.add(rightIdx)
            }
        }

        val centerProtectLeft = (sw * 0.30f).toInt()
        val centerProtectRight = (sw * 0.70f).toInt()
        val centerProtectTop = (sh * 0.24f).toInt()
        val centerProtectBottom = (sh * 0.88f).toInt()

        val dirs = intArrayOf(-1, 1, -sw, sw)
        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val curColor = pixels[idx]
            val cx = idx % sw
            val cy = idx / sw

            for (d in dirs) {
                val nIdx = idx + d
                if (nIdx !in pixels.indices || isBackground[nIdx]) continue
                val nx = nIdx % sw
                val ny = nIdx / sw
                if (abs(nx - cx) + abs(ny - cy) != 1) continue

                val nColor = pixels[nIdx]
                val inCoreSubjectZone = nx in centerProtectLeft..centerProtectRight &&
                    ny in centerProtectTop..centerProtectBottom
                val localThreshold = if (inCoreSubjectZone) 20f else 34f

                if (colorDist(curColor, nColor) <= localThreshold && matchesBorderPalette(nColor)) {
                    isBackground[nIdx] = true
                    queue.add(nIdx)
                }
            }
        }

        // Convert to float foreground matte + 2 feather passes for clean natural subject edges
        var matte = FloatArray(sw * sh) { i -> if (isBackground[i]) 0f else 1f }
        repeat(2) {
            val next = FloatArray(sw * sh)
            for (y in 0 until sh) {
                for (x in 0 until sw) {
                    var sum = 0f
                    var count = 0
                    for (dy in -1..1) {
                        val yy = (y + dy).coerceIn(0, sh - 1)
                        for (dx in -1..1) {
                            val xx = (x + dx).coerceIn(0, sw - 1)
                            sum += matte[yy * sw + xx]
                            count++
                        }
                    }
                    next[y * sw + x] = sum / count
                }
            }
            matte = next
        }

        if (sw == w && sh == h) return matte

        // Bilinearly upscale foreground matte to full resolution
        val fullMatte = FloatArray(w * h)
        for (y in 0 until h) {
            val sy = (y.toFloat() / h) * (sh - 1)
            val y0 = sy.toInt().coerceIn(0, sh - 1)
            val y1 = min(y0 + 1, sh - 1)
            val fy = sy - y0
            for (x in 0 until w) {
                val sx = (x.toFloat() / w) * (sw - 1)
                val x0 = sx.toInt().coerceIn(0, sw - 1)
                val x1 = min(x0 + 1, sw - 1)
                val fx = sx - x0
                val top = matte[y0 * sw + x0] * (1f - fx) + matte[y0 * sw + x1] * fx
                val bot = matte[y1 * sw + x0] * (1f - fx) + matte[y1 * sw + x1] * fx
                fullMatte[y * w + x] = top * (1f - fy) + bot * fy
            }
        }
        return fullMatte
    }

    private fun applyColorMatrix(
        source: Bitmap,
        contrast: Float,
        brightness: Float,
        saturation: Float
    ): Bitmap {
        val out = createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val translate = (-.5f * contrast + .5f) * 255f + brightness
        val cm = ColorMatrix().apply {
            setSaturation(saturation)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun ensureMutableArgb(source: Bitmap): Bitmap {
        return if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
    }
}
