package com.example.data.apk

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.domain.model.ConsoleSystem
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates aspect-preserving Android adaptive launcher icons (108dp foreground + background)
 * plus legacy square and circular PNGs across all mipmap densities without stretching images.
 */
object IconBitmapGenerator {
    private val LEGACY_DENSITIES = listOf(
        "mdpi" to 48,
        "hdpi" to 72,
        "xhdpi" to 96,
        "xxhdpi" to 144,
        "xxxhdpi" to 192,
    )

    private val ADAPTIVE_DENSITIES = listOf(
        "mdpi" to 108,
        "hdpi" to 162,
        "xhdpi" to 216,
        "xxhdpi" to 324,
        "xxxhdpi" to 432,
    )

    data class GeneratedIconSet(
        val squareByDensity: Map<String, ByteArray>,
        val roundByDensity: Map<String, ByteArray>,
        val foregroundByDensity: Map<String, ByteArray> = emptyMap(),
        val backgroundByDensity: Map<String, ByteArray> = emptyMap(),
    ) {
        fun pngForZipEntry(entryName: String): ByteArray? {
            for ((density, _) in LEGACY_DENSITIES) {
                val matchesDir = entryName.startsWith("res/mipmap-$density/") ||
                    entryName.startsWith("res/mipmap-$density-v4/")
                if (!matchesDir) continue
                return when {
                    entryName.endsWith("/ic_launcher.png") -> squareByDensity[density]
                    entryName.endsWith("/ic_launcher_round.png") -> roundByDensity[density]
                    entryName.endsWith("/ic_launcher_fg.png") -> foregroundByDensity[density]
                    entryName.endsWith("/ic_launcher_bg.png") -> backgroundByDensity[density]
                    else -> null
                }
            }
            return null
        }
    }

    fun generate(
        customIconFile: File?,
        system: ConsoleSystem,
        title: String,
    ): GeneratedIconSet {
        val customDecoded = customIconFile?.takeIf { it.isFile }?.let { decodePreservingAspect(it, 512) }
        val (fgMaster, bgMaster, legacyMaster) = if (customDecoded != null) {
            val edgeColor = sampleEdgeColor(customDecoded)
            val isNearlySquare = customDecoded.width.toFloat() / customDecoded.height.toFloat() in 0.90f..1.11f
            val hasTransparency = hasTransparentCorners(customDecoded)
            val bg = renderTintedBackground(edgeColor, 432)
            val fg = renderAdaptiveForegroundFromBitmap(
                src = customDecoded,
                size = 432,
                fillFraction = if (isNearlySquare && !hasTransparency) 1.0f else 0.70f,
                centerCrop = isNearlySquare && !hasTransparency,
            )
            val legacy = renderLegacyComposite(bg, fg, 512)
            customDecoded.recycle()
            Triple(fg, bg, legacy)
        } else {
            val bg = renderConsoleGradientBackground(system, 432)
            val fg = renderDefaultConsoleForeground(system, title, 432)
            val legacy = renderDefaultConsoleIcon(system, title, 512)
            Triple(fg, bg, legacy)
        }

        val square = LinkedHashMap<String, ByteArray>()
        val round = LinkedHashMap<String, ByteArray>()
        for ((density, size) in LEGACY_DENSITIES) {
            val scaled = Bitmap.createScaledBitmap(legacyMaster, size, size, true)
            square[density] = toPngBytes(scaled)
            val circular = maskCircle(scaled)
            round[density] = toPngBytes(circular)
            circular.recycle()
            if (scaled !== legacyMaster) scaled.recycle()
        }

        val foreground = LinkedHashMap<String, ByteArray>()
        val background = LinkedHashMap<String, ByteArray>()
        for ((density, size) in ADAPTIVE_DENSITIES) {
            val scaledFg = if (size == fgMaster.width) fgMaster else Bitmap.createScaledBitmap(fgMaster, size, size, true)
            val scaledBg = if (size == bgMaster.width) bgMaster else Bitmap.createScaledBitmap(bgMaster, size, size, true)
            foreground[density] = toPngBytes(scaledFg)
            background[density] = toPngBytes(scaledBg)
            if (scaledFg !== fgMaster) scaledFg.recycle()
            if (scaledBg !== bgMaster) scaledBg.recycle()
        }

        fgMaster.recycle()
        bgMaster.recycle()
        legacyMaster.recycle()
        return GeneratedIconSet(square, round, foreground, background)
    }

    fun decodePreservingAspect(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / (sample * 2) >= maxDimension) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        if (decoded.width <= maxDimension && decoded.height <= maxDimension) return decoded
        val scale = maxDimension.toFloat() / max(decoded.width, decoded.height).toFloat()
        val w = (decoded.width * scale).roundToInt().coerceAtLeast(1)
        val h = (decoded.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, w, h, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    fun decodeCenterCropped(file: File, targetSize: Int): Bitmap? {
        val decoded = decodePreservingAspect(file, targetSize * 2) ?: return null
        val side = min(decoded.width, decoded.height)
        val left = (decoded.width - side) / 2
        val top = (decoded.height - side) / 2
        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(decoded, Rect(left, top, left + side, top + side), Rect(0, 0, targetSize, targetSize), paint)
        decoded.recycle()
        return out
    }

    fun sampleEdgeColor(bitmap: Bitmap): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return 0xFF0B0D17.toInt()
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        val stepX = max(1, w / 16)
        val stepY = max(1, h / 16)
        fun sample(x: Int, y: Int) {
            val px = bitmap.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
            if (Color.alpha(px) >= 200) {
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
            }
        }
        for (x in 0 until w step stepX) {
            sample(x, 0)
            sample(x, h - 1)
        }
        for (y in 0 until h step stepY) {
            sample(0, y)
            sample(w - 1, y)
        }
        if (count == 0L) return 0xFF0B0D17.toInt()
        return Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }

    private fun hasTransparentCorners(bitmap: Bitmap): Boolean {
        val w = bitmap.width - 1
        val h = bitmap.height - 1
        if (w < 0 || h < 0) return false
        return Color.alpha(bitmap.getPixel(0, 0)) < 220 ||
            Color.alpha(bitmap.getPixel(w, 0)) < 220 ||
            Color.alpha(bitmap.getPixel(0, h)) < 220 ||
            Color.alpha(bitmap.getPixel(w, h)) < 220
    }

    private fun renderTintedBackground(baseColor: Int, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = size.toFloat()
        val top = blendColor(baseColor, Color.WHITE, 0.08f)
        val bottom = blendColor(baseColor, 0xFF0B0D17.toInt(), 0.28f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, s, s, top, bottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, s, s, paint)
        return bmp
    }

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(from) * inv + Color.red(to) * ratio).roundToInt().coerceIn(0, 255)
        val g = (Color.green(from) * inv + Color.green(to) * ratio).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(from) * inv + Color.blue(to) * ratio).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun renderAdaptiveForegroundFromBitmap(
        src: Bitmap,
        size: Int,
        fillFraction: Float,
        centerCrop: Boolean,
    ): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (centerCrop) {
            val side = min(src.width, src.height)
            val left = (src.width - side) / 2
            val top = (src.height - side) / 2
            canvas.drawBitmap(src, Rect(left, top, left + side, top + side), Rect(0, 0, size, size), paint)
        } else {
            val box = size * fillFraction
            val scale = min(box / src.width.toFloat(), box / src.height.toFloat())
            val dw = src.width * scale
            val dh = src.height * scale
            val left = (size - dw) / 2f
            val top = (size - dh) / 2f
            canvas.drawBitmap(src, null, RectF(left, top, left + dw, top + dh), paint)
        }
        return out
    }

    private fun renderLegacyComposite(bg: Bitmap, fg: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // Crop central 72/108 adaptive viewport so legacy icons match adaptive icons closely.
        val inset = (bg.width * (18f / 108f)).roundToInt()
        val srcRect = Rect(inset, inset, bg.width - inset, bg.height - inset)
        val dstRect = Rect(0, 0, size, size)
        canvas.drawBitmap(bg, srcRect, dstRect, paint)
        canvas.drawBitmap(fg, srcRect, dstRect, paint)
        return out
    }

    private fun renderConsoleGradientBackground(system: ConsoleSystem, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = size.toFloat()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, s, s, system.gradientTopArgb, system.gradientBottomArgb, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, s, s, bgPaint)
        return bmp
    }

    private fun renderDefaultConsoleForeground(system: ConsoleSystem, title: String, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = size.toFloat()
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(56, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = s * 0.018f
        }
        canvas.drawCircle(s * 0.5f, s * 0.45f, s * 0.19f, glowPaint)

        val initial = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: system.shortName.take(1)
        val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = s * 0.24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = letterPaint.fontMetrics
        canvas.drawText(initial, s * 0.5f, s * 0.46f - (fm.ascent + fm.descent) / 2f, letterPaint)

        val pillW = s * 0.36f
        val pillH = s * 0.11f
        val pillLeft = (s - pillW) / 2f
        val pillTop = s * 0.67f
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 11, 13, 23)
        }
        canvas.drawRoundRect(RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH), pillH / 2f, pillH / 2f, pillPaint)
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = s * 0.062f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tfm = tagPaint.fontMetrics
        canvas.drawText(system.shortName, s * 0.5f, pillTop + pillH / 2f - (tfm.ascent + tfm.descent) / 2f, tagPaint)
        return bmp
    }

    private fun renderDefaultConsoleIcon(system: ConsoleSystem, title: String, size: Int): Bitmap {
        val bg = renderConsoleGradientBackground(system, 432)
        val fg = renderDefaultConsoleForeground(system, title, 432)
        val out = renderLegacyComposite(bg, fg, size)
        bg.recycle()
        fg.recycle()
        return out
    }

    private fun maskCircle(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = src.width / 2f
        canvas.drawCircle(r, r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun toPngBytes(bitmap: Bitmap): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        return baos.toByteArray()
    }
}
