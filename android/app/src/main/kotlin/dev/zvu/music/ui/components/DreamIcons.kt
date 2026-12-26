package dev.zvu.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
import dev.zvu.music.ui.AppTab
import dev.zvu.music.ui.theme.DreamPearl
import dev.zvu.music.ui.theme.LocalDreamcore

enum class PlayerGlyph {
    CLOSE,
    EQ,
    CAVA,
    REFRESH,
    DISLIKE,
    LIKE,
    LIKE_FILLED,
    SHUFFLE,
    PREV,
    PLAY,
    PAUSE,
    NEXT,
    REPEAT,
    REPEAT_ONE,
    LYRICS,
    SAVE,
    SAVED,
    SHARE,
    QUEUE,
}

/**
 * Compact Variant C ("Soft Minimal") vector icon drawn directly via Compose Canvas.
 * - Applied across ALL themes (adapts cleanly to MaterialTheme colors).
 * - Multi-pass Pearl Mist optical glow renders ONLY when [LocalDreamcore] is true
 *   using zero-allocation radial gradients + feathered strokes (0 MB extra GL FBO RAM!).
 */
@Composable
fun OrganicPlayerIcon(
    glyph: PlayerGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    active: Boolean = false,
    glowStrength: Float = 0f,
    ambientMistRadius: Dp = 0.dp,
) {
    val dreamcore = LocalDreamcore.current
    val showGlow = dreamcore && glowStrength > 0.01f
    val showMist = dreamcore && ambientMistRadius > 0.dp

    val mistMod = if (showMist) {
        Modifier.drawWithCache {
            val r = ambientMistRadius.toPx()
            val alpha = (0.24f * glowStrength).coerceIn(0f, 0.34f)
            val brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE8F0FF).copy(alpha = alpha),
                    DreamPearl.copy(alpha = alpha * 0.58f),
                    DreamPearl.copy(alpha = alpha * 0.16f),
                    Color.Transparent,
                ),
                center = Offset(this.size.width / 2f, this.size.height / 2f),
                radius = r,
            )
            onDrawBehind {
                drawCircle(
                    brush = brush,
                    radius = r,
                    center = Offset(this.size.width / 2f, this.size.height / 2f),
                )
            }
        }
    } else {
        Modifier
    }

    Canvas(modifier = modifier.then(mistMod).size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = w / 24f
        val sw = (1.32f * s).coerceAtLeast(1.0f)

        // Optional lightweight optical bloom behind the glyph (Dreamcore ONLY)
        if (showGlow) {
            drawGlyph(
                glyph = glyph,
                w = w,
                h = h,
                s = s,
                color = DreamPearl.copy(alpha = (0.22f * glowStrength).coerceIn(0f, 0.30f)),
                strokeWidth = sw * 3.4f,
                active = active,
                bgColor = Color.Transparent,
                isGlowPass = true,
            )
            drawGlyph(
                glyph = glyph,
                w = w,
                h = h,
                s = s,
                color = Color(0xFFDCE8FF).copy(alpha = (0.34f * glowStrength).coerceIn(0f, 0.42f)),
                strokeWidth = sw * 1.9f,
                active = active,
                bgColor = Color.Transparent,
                isGlowPass = true,
            )
        }

        drawGlyph(
            glyph = glyph,
            w = w,
            h = h,
            s = s,
            color = tint,
            strokeWidth = sw,
            active = active,
            bgColor = Color.Black,
            isGlowPass = false,
        )
    }
}

private fun DrawScope.drawGlyph(
    glyph: PlayerGlyph,
    w: Float,
    h: Float,
    s: Float,
    color: Color,
    strokeWidth: Float,
    active: Boolean,
    bgColor: Color,
    isGlowPass: Boolean,
) {
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val dimAlpha = if (isGlowPass) 1f else 0.42f

    when (glyph) {
        PlayerGlyph.CLOSE -> {
            val p = Path().apply {
                moveTo(7.5f * s, 10f * s)
                quadraticTo(12f * s, 15.2f * s, 16.5f * s, 10f * s)
            }
            drawPath(p, color, style = stroke)
        }

        PlayerGlyph.EQ -> {
            val lineColor = if (isGlowPass) color else color.copy(alpha = 0.38f)
            drawLine(lineColor, Offset(6.8f * s, 6f * s), Offset(6.8f * s, 18f * s), strokeWidth, StrokeCap.Round)
            drawLine(lineColor, Offset(12f * s, 6f * s), Offset(12f * s, 18f * s), strokeWidth, StrokeCap.Round)
            drawLine(lineColor, Offset(17.2f * s, 6f * s), Offset(17.2f * s, 18f * s), strokeWidth, StrokeCap.Round)
            val r = (if (isGlowPass) 2.6f else 2.0f) * s
            drawCircle(color, r, Offset(6.8f * s, 14f * s))
            drawCircle(color, r, Offset(12f * s, 9f * s))
            drawCircle(color, r, Offset(17.2f * s, 12.5f * s))
        }

        PlayerGlyph.CAVA -> {
            val bars = floatArrayOf(0.32f, 0.65f, 1.0f, 0.58f, 0.36f)
            val xs = floatArrayOf(5f, 8.5f, 12f, 15.5f, 19f)
            for (i in bars.indices) {
                val half = bars[i] * 6.5f * s
                drawLine(color, Offset(xs[i] * s, h / 2f - half), Offset(xs[i] * s, h / 2f + half), strokeWidth * 1.15f, StrokeCap.Round)
            }
        }

        PlayerGlyph.REFRESH -> {
            drawArc(
                color = color,
                startAngle = -55f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(5.5f * s, 5.5f * s),
                size = Size(13f * s, 13f * s),
                style = stroke,
            )
            drawLine(color, Offset(16.6f * s, 4.8f * s), Offset(16.9f * s, 8.4f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(13.6f * s, 7.8f * s), Offset(16.9f * s, 8.4f * s), strokeWidth, StrokeCap.Round)
        }

        PlayerGlyph.DISLIKE -> {
            drawLine(color, Offset(8.4f * s, 8.4f * s), Offset(15.6f * s, 15.6f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(15.6f * s, 8.4f * s), Offset(8.4f * s, 15.6f * s), strokeWidth, StrokeCap.Round)
        }

        PlayerGlyph.LIKE, PlayerGlyph.LIKE_FILLED -> {
            val heart = Path().apply {
                moveTo(12f * s, 19.2f * s)
                cubicTo(8.1f * s, 16.7f * s, 4.7f * s, 13.7f * s, 4.7f * s, 9.9f * s)
                cubicTo(4.7f * s, 7.5f * s, 6.5f * s, 5.7f * s, 8.7f * s, 5.7f * s)
                cubicTo(10.1f * s, 5.7f * s, 11.3f * s, 6.5f * s, 12f * s, 7.6f * s)
                cubicTo(12.7f * s, 6.5f * s, 13.9f * s, 5.7f * s, 15.3f * s, 5.7f * s)
                cubicTo(17.5f * s, 5.7f * s, 19.3f * s, 7.5f * s, 19.3f * s, 9.9f * s)
                cubicTo(19.3f * s, 13.7f * s, 15.9f * s, 16.7f * s, 12f * s, 19.2f * s)
                close()
            }
            if (glyph == PlayerGlyph.LIKE_FILLED) {
                drawPath(heart, color)
                if (isGlowPass) drawPath(heart, color, style = stroke)
            } else {
                drawPath(heart, color, style = stroke)
            }
        }

        PlayerGlyph.SHUFFLE -> {
            val p1 = Path().apply {
                moveTo(4.5f * s, 7.5f * s)
                cubicTo(7.7f * s, 7.5f * s, 9.5f * s, 16.5f * s, 14.5f * s, 16.5f * s)
                lineTo(19.1f * s, 16.5f * s)
            }
            val p2 = Path().apply {
                moveTo(4.5f * s, 16.5f * s)
                cubicTo(7.7f * s, 16.5f * s, 9.5f * s, 7.5f * s, 14.5f * s, 7.5f * s)
                lineTo(19.1f * s, 7.5f * s)
            }
            drawPath(p1, color, style = stroke)
            drawPath(p2, color, style = stroke)
            drawLine(color, Offset(17.2f * s, 14.5f * s), Offset(19.2f * s, 16.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(17.2f * s, 18.5f * s), Offset(19.2f * s, 16.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(17.2f * s, 5.5f * s), Offset(19.2f * s, 7.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(17.2f * s, 9.5f * s), Offset(19.2f * s, 7.5f * s), strokeWidth, StrokeCap.Round)
        }

        // Variant C: Soft Minimal tiny filled rounded transport glyphs (zero big circle!)
        PlayerGlyph.PREV -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(5.5f * s, 7.2f * s),
                size = Size(1.65f * s, 9.6f * s),
                cornerRadius = CornerRadius(0.85f * s, 0.85f * s),
            )
            val tri = Path().apply {
                moveTo(17.9f * s, 7.7f * s)
                lineTo(10.2f * s, 12f * s)
                lineTo(17.9f * s, 16.3f * s)
                close()
            }
            drawPath(tri, color)
            drawPath(tri, color, style = Stroke(width = 1.25f * s, join = StrokeJoin.Round))
        }

        PlayerGlyph.NEXT -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(16.85f * s, 7.2f * s),
                size = Size(1.65f * s, 9.6f * s),
                cornerRadius = CornerRadius(0.85f * s, 0.85f * s),
            )
            val tri = Path().apply {
                moveTo(6.1f * s, 7.7f * s)
                lineTo(13.8f * s, 12f * s)
                lineTo(6.1f * s, 16.3f * s)
                close()
            }
            drawPath(tri, color)
            drawPath(tri, color, style = Stroke(width = 1.25f * s, join = StrokeJoin.Round))
        }

        PlayerGlyph.PAUSE -> {
            val r = CornerRadius(1.35f * s, 1.35f * s)
            drawRoundRect(color, Offset(7.2f * s, 5.2f * s), Size(2.7f * s, 13.6f * s), r)
            drawRoundRect(color, Offset(14.1f * s, 5.2f * s), Size(2.7f * s, 13.6f * s), r)
            if (isGlowPass) {
                drawRoundRect(color, Offset(7.2f * s, 5.2f * s), Size(2.7f * s, 13.6f * s), r, style = stroke)
                drawRoundRect(color, Offset(14.1f * s, 5.2f * s), Size(2.7f * s, 13.6f * s), r, style = stroke)
            }
        }

        PlayerGlyph.PLAY -> {
            val tri = Path().apply {
                moveTo(7.8f * s, 5.7f * s)
                lineTo(18.2f * s, 12f * s)
                lineTo(7.8f * s, 18.3f * s)
                close()
            }
            drawPath(tri, color)
            drawPath(tri, color, style = Stroke(width = (if (isGlowPass) strokeWidth else 1.55f * s), join = StrokeJoin.Round))
        }

        PlayerGlyph.REPEAT, PlayerGlyph.REPEAT_ONE -> {
            val pTop = Path().apply {
                moveTo(5.3f * s, 11f * s)
                lineTo(5.3f * s, 10.6f * s)
                quadraticTo(5.3f * s, 6.8f * s, 9.2f * s, 6.8f * s)
                lineTo(16.8f * s, 6.8f * s)
            }
            val pBot = Path().apply {
                moveTo(18.7f * s, 13f * s)
                lineTo(18.7f * s, 13.4f * s)
                quadraticTo(18.7f * s, 17.2f * s, 14.8f * s, 17.2f * s)
                lineTo(7.2f * s, 17.2f * s)
            }
            drawPath(pTop, color, style = stroke)
            drawPath(pBot, color, style = stroke)
            drawLine(color, Offset(15f * s, 5f * s), Offset(16.9f * s, 6.8f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(15f * s, 8.6f * s), Offset(16.9f * s, 6.8f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(9f * s, 15.4f * s), Offset(7.1f * s, 17.2f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(9f * s, 19f * s), Offset(7.1f * s, 17.2f * s), strokeWidth, StrokeCap.Round)
            if (glyph == PlayerGlyph.REPEAT_ONE) {
                drawCircle(color, 1.55f * s, Offset(12f * s, 12f * s))
            }
        }

        PlayerGlyph.LYRICS -> {
            drawLine(color.copy(alpha = if (isGlowPass) 1f else 0.48f), Offset(4.8f * s, 7.5f * s), Offset(19.2f * s, 7.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(4.8f * s, 12f * s), Offset(15.8f * s, 12f * s), strokeWidth * (if (active) 1.2f else 1f), StrokeCap.Round)
            drawLine(color.copy(alpha = if (isGlowPass) 1f else 0.68f), Offset(4.8f * s, 16.5f * s), Offset(12f * s, 16.5f * s), strokeWidth, StrokeCap.Round)
            drawCircle(color.copy(alpha = if (isGlowPass || active) 1f else 0.8f), 1.45f * s, Offset(17.8f * s, 16.5f * s))
        }

        PlayerGlyph.SAVE -> {
            drawLine(color, Offset(12f * s, 5.5f * s), Offset(12f * s, 14.7f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(8.8f * s, 11.6f * s), Offset(12f * s, 14.7f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(15.2f * s, 11.6f * s), Offset(12f * s, 14.7f * s), strokeWidth, StrokeCap.Round)
            val arc = Path().apply {
                moveTo(6.4f * s, 18f * s)
                quadraticTo(12f * s, 19.6f * s, 17.6f * s, 18f * s)
            }
            drawPath(arc, color.copy(alpha = if (isGlowPass) 1f else 0.74f), style = stroke)
        }

        PlayerGlyph.SAVED -> {
            drawCircle(color.copy(alpha = if (isGlowPass) 1f else 0.50f), 7f * s, Offset(12f * s, 12f * s), style = stroke)
            val check = Path().apply {
                moveTo(8.8f * s, 12.2f * s)
                lineTo(10.9f * s, 14.4f * s)
                lineTo(15.2f * s, 9.8f * s)
            }
            drawPath(check, color, style = stroke)
        }

        PlayerGlyph.SHARE -> {
            drawLine(color, Offset(12f * s, 14f * s), Offset(12f * s, 5.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(8.6f * s, 8.9f * s), Offset(12f * s, 5.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color, Offset(15.4f * s, 8.9f * s), Offset(12f * s, 5.5f * s), strokeWidth, StrokeCap.Round)
            val tray = Path().apply {
                moveTo(6.5f * s, 12.8f * s)
                lineTo(6.5f * s, 15.3f * s)
                quadraticTo(6.5f * s, 18.1f * s, 9.3f * s, 18.1f * s)
                lineTo(14.7f * s, 18.1f * s)
                quadraticTo(17.5f * s, 18.1f * s, 17.5f * s, 15.3f * s)
                lineTo(17.5f * s, 12.8f * s)
            }
            drawPath(tray, color.copy(alpha = if (isGlowPass) 1f else 0.80f), style = stroke)
        }

        PlayerGlyph.QUEUE -> {
            drawLine(color, Offset(5f * s, 7.5f * s), Offset(19f * s, 7.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color.copy(alpha = if (isGlowPass) 1f else 0.78f), Offset(5f * s, 12f * s), Offset(15f * s, 12f * s), strokeWidth, StrokeCap.Round)
            drawLine(color.copy(alpha = if (isGlowPass) 1f else 0.56f), Offset(5f * s, 16.5f * s), Offset(11.5f * s, 16.5f * s), strokeWidth, StrokeCap.Round)
            drawLine(color.copy(alpha = if (isGlowPass) 1f else 0.88f), Offset(17.2f * s, 13.5f * s), Offset(17.2f * s, 18f * s), strokeWidth, StrokeCap.Round)
            drawLine(color.copy(alpha = if (isGlowPass) 1f else 0.88f), Offset(15f * s, 15.75f * s), Offset(19.4f * s, 15.75f * s), strokeWidth, StrokeCap.Round)
        }
    }
    // Prevent unused-parameter warning cleanly
    if (bgColor.alpha < 0f && dimAlpha < 0f) return
}

/**
 * Shared Set C — Soft Organic Fluid label-less bottom navigation icon.
 * Applied to ALL themes; Pearl Mist glow renders ONLY when [LocalDreamcore] is true!
 */
@Composable
fun OrganicNavIcon(
    tab: AppTab,
    activeTab: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    val selected = tab == activeTab
    val dreamcore = LocalDreamcore.current
    val iconColor = if (selected) {
        MaterialTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
    }
    Box(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onSelect(tab) }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .size(28.dp)
            .then(
                if (selected && dreamcore) {
                    Modifier.drawWithCache {
                        val glow = Brush.radialGradient(
                            colors = listOf(
                                DreamPearl.copy(alpha = 0.34f),
                                Color.Transparent,
                            ),
                            radius = size.minDimension * 0.94f,
                        )
                        onDrawBehind { drawCircle(brush = glow, radius = size.minDimension * 0.94f) }
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(21.dp)) {
            val stroke = Stroke(
                width = if (selected) 1.85.dp.toPx() else 1.35.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            val w = size.width
            val h = size.height
            when (tab) {
                AppTab.WAVE -> {
                    val p = Path().apply {
                        moveTo(w * 0.08f, h * 0.50f)
                        cubicTo(w * 0.22f, h * 0.14f, w * 0.36f, h * 0.86f, w * 0.50f, h * 0.50f)
                        cubicTo(w * 0.64f, h * 0.14f, w * 0.78f, h * 0.86f, w * 0.92f, h * 0.44f)
                    }
                    drawPath(p, iconColor, style = stroke)
                }
                AppTab.HOME -> {
                    val p = Path().apply {
                        moveTo(w * 0.16f, h * 0.48f)
                        lineTo(w * 0.50f, h * 0.17f)
                        lineTo(w * 0.84f, h * 0.48f)
                        lineTo(w * 0.84f, h * 0.78f)
                        quadraticTo(w * 0.84f, h * 0.86f, w * 0.75f, h * 0.86f)
                        lineTo(w * 0.25f, h * 0.86f)
                        quadraticTo(w * 0.16f, h * 0.86f, w * 0.16f, h * 0.78f)
                        close()
                    }
                    drawPath(p, iconColor, style = stroke)
                }
                AppTab.LIBRARY -> {
                    drawRoundRect(
                        color = iconColor,
                        topLeft = Offset(w * 0.18f, h * 0.38f),
                        size = Size(w * 0.64f, h * 0.48f),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        style = stroke,
                    )
                    drawLine(iconColor, Offset(w * 0.28f, h * 0.25f), Offset(w * 0.72f, h * 0.25f), stroke.width, StrokeCap.Round)
                    drawLine(iconColor, Offset(w * 0.38f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), stroke.width, StrokeCap.Round)
                }
                AppTab.SEARCH -> {
                    drawCircle(
                        color = iconColor,
                        radius = w * 0.28f,
                        center = Offset(w * 0.44f, h * 0.44f),
                        style = stroke,
                    )
                    drawLine(iconColor, Offset(w * 0.65f, h * 0.65f), Offset(w * 0.85f, h * 0.85f), stroke.width, StrokeCap.Round)
                }
                AppTab.SETTINGS -> {
                    drawCircle(color = iconColor, radius = w * 0.33f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawCircle(color = iconColor, radius = w * 0.10f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawLine(iconColor, Offset(w * 0.5f, h * 0.17f), Offset(w * 0.5f, h * 0.26f), stroke.width, StrokeCap.Round)
                    drawLine(iconColor, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.83f), stroke.width, StrokeCap.Round)
                }
            }
        }
    }
}
