package dev.zvu.music.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import dev.zvu.music.data.CoverLoader
import dev.zvu.music.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a cutting-edge minimalist vertical Story Card PNG (1080x1920) featuring:
 * - Real album cover art (rounded with hairline border & subtle glow)
 * - Soft ambient background gradient derived from the cover's dominant tone
 * - Ultra-clean editorial typography & tiny zvu spectrum emblem
 * Recycles all temporary bitmaps immediately after writing (~0 steady RAM).
 */
object ShareCardHelper {
    suspend fun shareTrackCard(context: Context, track: Track) {
        val coverUrl = track.coverUrlLarge ?: track.coverUrl
        val coverBmp = coverUrl?.let { CoverLoader.loadBitmapRaw(context, it, maxSizePx = 720) }

        val uri = withContext(Dispatchers.IO) {
            val bitmap = renderCard(track, coverBmp)
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val file = File(dir, "zvu_card.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 94, out)
            }
            bitmap.recycle()
            coverBmp?.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }

        val text = buildString {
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

    private fun extractAmbientColor(bmp: Bitmap?): Int {
        if (bmp == null) return Color.rgb(28, 28, 32)
        val px = bmp.getPixel(bmp.width / 2, bmp.height / 2)
        // Darken sharply for sleek monochrome editorial feel
        val r = (Color.red(px) * 0.28f).toInt().coerceIn(14, 72)
        val g = (Color.green(px) * 0.28f).toInt().coerceIn(14, 72)
        val b = (Color.blue(px) * 0.28f).toInt().coerceIn(14, 78)
        return Color.rgb(r, g, b)
    }

    private fun renderCard(track: Track, cover: Bitmap?): Bitmap {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val canvas = Canvas(bmp)
        val ambient = extractAmbientColor(cover)

        // Deep Vantablack ambient gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(ambient, Color.rgb(10, 10, 12), Color.BLACK),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Outer glass-like editorial frame
        val cardRect = RectF(84f, 300f, w - 84f, h - 300f)
        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 12, 12, 14)
        }
        canvas.drawRoundRect(cardRect, 68f, 68f, cardBg)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(55, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(cardRect, 68f, 68f, borderPaint)

        // Top mini header: tiny 5-bar zvu logo + label
        val headerY = 408f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val logoHeights = floatArrayOf(14f, 26f, 34f, 22f, 12f)
        var lx = 152f
        for (lh in logoHeights) {
            canvas.drawRoundRect(RectF(lx, headerY - lh / 2f, lx + 6f, headerY + lh / 2f), 3f, 3f, barPaint)
            lx += 11f
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(165, 255, 255, 255)
            textSize = 26f
            letterSpacing = 0.22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText("ZVU", lx + 14f, headerY + 9f, tagPaint)

        val rightTagPaint = Paint(tagPaint).apply {
            textAlign = Paint.Align.RIGHT
            color = Color.argb(115, 255, 255, 255)
        }
        canvas.drawText("NOW LISTENING", w - 152f, headerY + 9f, rightTagPaint)

        // Real Album Art square (760x760)
        val artLeft = (w - 760f) / 2f
        val artTop = 486f
        val artRect = RectF(artLeft, artTop, artLeft + 760f, artTop + 760f)
        val clipPath = Path().apply { addRoundRect(artRect, 48f, 48f, Path.Direction.CW) }

        if (cover != null) {
            canvas.save()
            canvas.clipPath(clipPath)
            val srcSize = minOf(cover.width, cover.height)
            val sx = (cover.width - srcSize) / 2
            val sy = (cover.height - srcSize) / 2
            val src = Rect(sx, sy, sx + srcSize, sy + srcSize)
            canvas.drawBitmap(cover, src, artRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            canvas.restore()
        } else {
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(26, 26, 30) }
            canvas.drawRoundRect(artRect, 48f, 48f, fallbackPaint)
            val heights = floatArrayOf(120f, 240f, 320f, 200f, 96f)
            val bw = 28f; val gap = 36f
            val totalW = heights.size * bw + (heights.size - 1) * gap
            var bx = w / 2f - totalW / 2f
            val cy = artRect.centerY()
            for (bh in heights) {
                canvas.drawRoundRect(RectF(bx, cy - bh / 2f, bx + bw, cy + bh / 2f), 14f, 14f, barPaint)
                bx += bw + gap
            }
        }
        // Subtle hairline stroke around cover
        canvas.drawRoundRect(artRect, 48f, 48f, borderPaint)

        // Editorial left-aligned Title + Artist
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 60f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 255, 255)
            textSize = 36f
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText(ellipsize(track.title, 22), artLeft, 1344f, titlePaint)
        canvas.drawText(ellipsize(track.artists, 32), artLeft, 1404f, artistPaint)

        // Minimalist decorative hairline progress bar
        val barY = 1468f
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(55, 255, 255, 255)
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }
        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(artLeft, barY, artLeft + 760f, barY, trackPaint)
        val dotX = artLeft + 760f * 0.42f
        canvas.drawLine(artLeft, barY, dotX, barY, activePaint)
        canvas.drawCircle(dotX, barY, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Subtle footer metadata
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 255, 255, 255)
            textSize = 24f
            letterSpacing = 0.08f
            textAlign = Paint.Align.LEFT
        }
        val durSecs = (track.durationMs / 1000L).coerceAtLeast(0L)
        val durStr = "${durSecs / 60L}:${(durSecs % 60L).toString().padStart(2, '0')}"
        canvas.drawText(if (track.isLocal) "LOCAL" else "ZVU", artLeft, 1546f, footPaint)
        canvas.drawText(durStr, artLeft + 760f, 1546f, Paint(footPaint).apply { textAlign = Paint.Align.RIGHT })

        return bmp
    }

    private fun ellipsize(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max - 1) + "…"
}
