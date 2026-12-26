package dev.zvu.music.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import dev.zvu.music.data.CoverLoader
import dev.zvu.music.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Generates Dreamcore Pearl Mist Story Cards (1080x1920):
 * - Style 1 (Aura): Cover art with seamless dithered Pearl Mist atmosphere, glowing title, ZVU footer.
 * - Style 2 (Lyric): Compact cover header + exact paused/active lyric quote with boxless optical bloom.
 * Uses ARGB_8888 + dithering + elliptical haze so there is ZERO circular color-banding ring,
 * and recycles all temporary bitmaps immediately after writing the PNG (0 MB steady RAM).
 */
object ShareCardHelper {
    suspend fun shareTrackCard(
        context: Context,
        track: Track,
        qualityLabel: String = "FLAC",
        positionMs: Long = 0L,
        progressFraction: Float = 0.38f,
        lyricLine: String? = null,
        prevLyric: String? = null,
        nextLyric: String? = null,
    ) {
        val coverUrl = track.coverUrlLarge ?: track.coverUrl
        val coverBmp = coverUrl?.let { CoverLoader.loadBitmapRaw(context, it, maxSizePx = 720) }

        val uri = withContext(Dispatchers.IO) {
            val bitmap = if (!lyricLine.isNullOrBlank()) {
                renderLyricCard(track, coverBmp, lyricLine, prevLyric, nextLyric, progressFraction)
            } else {
                renderAuraCard(track, coverBmp, qualityLabel, positionMs, progressFraction)
            }
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val file = File(dir, "zvu_card.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()
            coverBmp?.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }

        val text = buildString {
            if (!lyricLine.isNullOrBlank()) {
                append("\"$lyricLine\"\n")
            }
            append("${track.title} — ${track.artists}")
            if (!track.isLocal) {
                append("\nhttps://music.yandex.ru/track/${track.id}")
            }
            append("\n#zvu")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    /**
     * Smooth, banding-free elliptical ambient mist behind cards (ARGB_8888 + dither + subtle grain).
     * Eliminates the harsh concentric circular rings caused by RGB_565 radial gradients.
     */
    private fun drawSeamlessAtmosphere(canvas: Canvas, w: Int, h: Int, centerY: Float, peakAlpha: Int) {
        canvas.drawColor(Color.BLACK)

        val grad = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(
                Color.argb(peakAlpha, 210, 224, 255),
                Color.argb((peakAlpha * 0.56f).toInt(), 188, 206, 250),
                Color.argb((peakAlpha * 0.24f).toInt(), 160, 182, 232),
                Color.argb((peakAlpha * 0.08f).toInt(), 120, 140, 195),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.26f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        val matrix = Matrix().apply {
            postScale(w * 0.92f, h * 0.42f)
            postTranslate(w * 0.48f, centerY)
        }
        grad.setLocalMatrix(matrix)

        val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            isDither = true
            shader = grad
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), mistPaint)

        // Second subtle off-center wash to dissolve any residual radial symmetry
        val wash = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(
                Color.argb((peakAlpha * 0.45f).toInt(), 255, 255, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        val washMatrix = Matrix().apply {
            postScale(w * 0.85f, h * 0.28f)
            postTranslate(w * 0.62f, centerY - h * 0.06f)
        }
        wash.setLocalMatrix(washMatrix)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.DITHER_FLAG).apply {
            isDither = true
            shader = wash
        })

        // Tiny deterministic film-grain dither breaks 8-bit gradient quantization completely
        val grain = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        var seed = 0x5A3C9E17
        val px = IntArray(128 * 128)
        for (i in px.indices) {
            seed = seed * 1664525 + 1013904223
            val n = (seed ushr 24) and 0xFF
            val v = if (n > 128) 255 else 0
            val a = ((kotlin.math.abs(n - 128) * 5) / 128).coerceIn(0, 6)
            px[i] = Color.argb(a, v, v, v)
        }
        grain.setPixels(px, 0, 128, 0, 0, 128, 128)
        val grainPaint = Paint().apply {
            shader = android.graphics.BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), grainPaint)
        grain.recycle()
    }

    /** Style 1: Aura — Dreamcore Pearl Mist cover showcase */
    private fun renderAuraCard(
        track: Track,
        cover: Bitmap?,
        qualityLabel: String,
        positionMs: Long,
        progressFraction: Float,
    ): Bitmap {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawSeamlessAtmosphere(canvas, w, h, centerY = 790f, peakAlpha = 54)

        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 255, 255)
            textSize = 26f
            letterSpacing = 0.18f
        }
        canvas.drawText("NOW PLAYING", 140f, 220f, topPaint)
        canvas.drawText(
            if (track.isLocal) "LOCAL" else qualityLabel.uppercase(),
            w - 140f,
            220f,
            Paint(topPaint).apply { textAlign = Paint.Align.RIGHT },
        )

        val artLeft = (w - 800f) / 2f
        val artTop = 390f
        drawRoundedCover(canvas, cover, RectF(artLeft, artTop, artLeft + 800f, artTop + 800f), 54f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(26f, 0f, 0f, Color.argb(150, 200, 216, 255))
        }
        canvas.drawText(ellipsize(track.title, 22), artLeft, 1320f, titlePaint)

        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(155, 255, 255, 255)
            textSize = 40f
        }
        canvas.drawText(ellipsize(track.artists, 32), artLeft, 1384f, artistPaint)

        val barY = 1480f
        drawGlowingProgress(canvas, artLeft, barY, 800f, progressFraction)

        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 255, 255)
            textSize = 26f
            typeface = Typeface.MONOSPACE
        }
        val durSecs = (track.durationMs / 1000L).coerceAtLeast(0L)
        val posSecs = (positionMs / 1000L).coerceIn(0L, durSecs.coerceAtLeast(1L))
        canvas.drawText(fmt(posSecs), artLeft, 1542f, timePaint)
        canvas.drawText(fmt(durSecs), artLeft + 800f, 1542f, Paint(timePaint).apply { textAlign = Paint.Align.RIGHT })

        drawOrganicWaveGlyph(canvas, artLeft, 1730f, 52f, Color.argb(190, 255, 255, 255))
        val zvuPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 255, 255, 255)
            textSize = 32f
            letterSpacing = 0.28f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("ZVU", artLeft + 800f, 1742f, zvuPaint)

        return bmp
    }

    /** Style 2: Lyric — Exact active/paused lyric quote with boxless Dreamcore glow */
    private fun renderLyricCard(
        track: Track,
        cover: Bitmap?,
        lyricLine: String,
        prevLyric: String?,
        nextLyric: String?,
        progressFraction: Float,
    ): Bitmap {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawSeamlessAtmosphere(canvas, w, h, centerY = h * 0.50f, peakAlpha = 42)

        val padX = 110f
        val textW = (w - padX * 2).toInt()

        drawRoundedCover(canvas, cover, RectF(padX, 220f, padX + 132f, 352f), 26f)
        val hTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val hArtist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 255, 255, 255)
            textSize = 32f
        }
        canvas.drawText(ellipsize(track.title, 24), padX + 168f, 276f, hTitle)
        canvas.drawText(ellipsize(track.artists, 30), padX + 168f, 326f, hArtist)

        val neighborPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 220, 228, 245)
            textSize = 48f
            maskFilter = BlurMaskFilter(2.5f, BlurMaskFilter.Blur.NORMAL)
        }

        val activeOuter = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 200, 216, 255)
            textSize = 74f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(42f, 0f, 0f, Color.argb(150, 200, 216, 255))
        }
        val activeCore = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 74f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(16f, 0f, 0f, Color.argb(190, 255, 255, 255))
        }

        val activeLayout = StaticLayout.Builder.obtain(lyricLine, 0, lyricLine.length, activeCore, textW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(12f, 1.0f)
            .build()
        val activeY = h * 0.50f - activeLayout.height / 2f

        if (!prevLyric.isNullOrBlank()) {
            val prevL = StaticLayout.Builder.obtain(prevLyric, 0, prevLyric.length, neighborPaint, textW).build()
            canvas.save()
            canvas.translate(padX, activeY - prevL.height - 64f)
            prevL.draw(canvas)
            canvas.restore()
        }

        val outerLayout = StaticLayout.Builder.obtain(lyricLine, 0, lyricLine.length, activeOuter, textW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(12f, 1.0f)
            .build()
        canvas.save()
        canvas.translate(padX, activeY)
        outerLayout.draw(canvas)
        activeLayout.draw(canvas)
        canvas.restore()

        if (!nextLyric.isNullOrBlank()) {
            val nextL = StaticLayout.Builder.obtain(nextLyric, 0, nextLyric.length, neighborPaint, textW).build()
            canvas.save()
            canvas.translate(padX, activeY + activeLayout.height + 64f)
            nextL.draw(canvas)
            canvas.restore()
        }

        drawGlowingProgress(canvas, padX, 1620f, w - padX * 2, progressFraction)
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 255, 255)
            textSize = 26f
            letterSpacing = 0.20f
        }
        canvas.drawText("LYRIC", padX, 1720f, footPaint)
        canvas.drawText(
            "ZVU",
            w - padX,
            1720f,
            Paint(footPaint).apply {
                textAlign = Paint.Align.RIGHT
                color = Color.argb(180, 255, 255, 255)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
        )

        return bmp
    }

    private fun drawRoundedCover(canvas: Canvas, cover: Bitmap?, rect: RectF, radius: Float) {
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        if (cover != null) {
            canvas.save()
            canvas.clipPath(clip)
            val srcSize = minOf(cover.width, cover.height)
            val sx = (cover.width - srcSize) / 2
            val sy = (cover.height - srcSize) / 2
            canvas.drawBitmap(cover, Rect(sx, sy, sx + srcSize, sy + srcSize), rect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            canvas.restore()
        } else {
            canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 20, 26) })
            drawOrganicWaveGlyph(canvas, rect.centerX() - rect.width() * 0.22f, rect.centerY(), rect.width() * 0.44f, Color.argb(180, 255, 255, 255))
        }
        canvas.drawRoundRect(
            rect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2f
            },
        )
    }

    private fun drawGlowingProgress(canvas: Canvas, x: Float, y: Float, width: Float, fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        val dotX = x + width * f
        canvas.drawLine(
            x, y, x + width, y,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(45, 255, 255, 255)
                strokeWidth = 5f
                strokeCap = Paint.Cap.ROUND
            },
        )
        canvas.drawLine(
            x, y, dotX, y,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, 200, 216, 255)
                strokeWidth = 14f
                strokeCap = Paint.Cap.ROUND
            },
        )
        canvas.drawLine(
            x, y, dotX, y,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeWidth = 5f
                strokeCap = Paint.Cap.ROUND
            },
        )
        canvas.drawCircle(dotX, y, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(75, 200, 216, 255) })
        canvas.drawCircle(dotX, y, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    private fun drawOrganicWaveGlyph(canvas: Canvas, startX: Float, midY: Float, width: Float, color: Int) {
        val p = Path().apply {
            moveTo(startX, midY)
            cubicTo(startX + width * 0.14f, midY - width * 0.42f, startX + width * 0.28f, midY + width * 0.42f, startX + width * 0.46f, midY)
            cubicTo(startX + width * 0.64f, midY - width * 0.42f, startX + width * 0.78f, midY + width * 0.42f, startX + width, midY - width * 0.08f)
        }
        canvas.drawPath(
            p,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = 4.5f
                strokeCap = Paint.Cap.ROUND
            },
        )
    }

    private fun fmt(secs: Long): String = "${secs / 60L}:${(secs % 60L).toString().padStart(2, '0')}"

    private fun ellipsize(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max - 1) + "…"
}
