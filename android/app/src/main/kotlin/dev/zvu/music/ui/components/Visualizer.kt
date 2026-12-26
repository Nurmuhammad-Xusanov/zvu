package dev.zvu.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.zvu.music.data.VisualizerMode
import dev.zvu.music.player.SpectrumBus
import dev.zvu.music.ui.theme.DreamPearl
import dev.zvu.music.ui.theme.LocalDreamcore
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Matches ~/.config/cava/config:
 *   channels = stereo
 *   reverse = 1
 * Left half = Left channel (bass on far left -> treble at center)
 * Right half = Right channel (treble at center -> bass on far right)
 */
private fun stereoReversedSample(
    left: FloatArray,
    right: FloatArray,
    i: Int,
    count: Int,
): Float {
    val half = count / 2
    return if (i < half) {
        val idx = ((i.toFloat() / (half - 1).coerceAtLeast(1)) * (left.size - 1))
            .toInt().coerceIn(0, left.size - 1)
        left[idx]
    } else {
        val distFromRightEdge = count - 1 - i
        val idx = ((distFromRightEdge.toFloat() / (half - 1).coerceAtLeast(1)) * (right.size - 1))
            .toInt().coerceIn(0, right.size - 1)
        right[idx]
    }
}

/**
 * Drives the zero-allocation [SpectrumBus] directly on Compose's display VSync clock,
 * delivering exact 1:1 speaker-synced frames with zero extra threads or GC allocations.
 */
@Composable
private fun rememberSyncedSpectrumTick(
    frameIntervalNs: Long = 16_000_000L,
): Int {
    var frameTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(frameIntervalNs) {
        var lastNs = 0L
        var idleFrames = 0
        while (true) {
            if (!SpectrumBus.isAudioActive && idleFrames > 28) {
                // Sleep cleanly when paused/silent so GPU GL buffers stay idle!
                delay(180L)
                if (!SpectrumBus.isAudioActive) continue
                idleFrames = 0
                lastNs = 0L
            }
            withFrameNanos { nowNs ->
                if (lastNs == 0L || (nowNs - lastNs) >= frameIntervalNs) {
                    val dtSec = if (lastNs == 0L) 1f / 60f
                    else ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.008f, 0.06f)
                    lastNs = nowNs
                    SpectrumBus.advanceTo(nowNs, dtSec)
                    idleFrames = if (SpectrumBus.isAudioActive) 0 else idleFrames + 1
                    frameTick++
                }
            }
        }
    }
    return frameTick
}

/**
 * Crisp Omarchy cava visualizer supporting 3 modes:
 * - BARS: sharp vertical bars with falling peak-hold square caps & Omarchy gradient
 * - MIRROR: symmetrical centered waveform bars
 * - BLOCKS: discrete stacked LED blocks
 *
 * Uses true stereo L/R channels with reverse=1 (bass lifts both outer edges)
 * and 1:1 speaker-latency ring-buffer sync.
 */
@Composable
fun SpectrumVisualizer(
    mode: VisualizerMode,
    modifier: Modifier = Modifier,
    height: Dp? = 72.dp,
    barColor: Color = MaterialTheme.colorScheme.onBackground,
    peakColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    useOmarchyGradient: Boolean = true,
    onCycleMode: (() -> Unit)? = null,
) {
    val frameTick = rememberSyncedSpectrumTick()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val clickModifier = if (onCycleMode != null) {
        Modifier.clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() },
            onClick = onCycleMode,
        )
    } else {
        Modifier
    }

    val sizedModifier = if (height != null) {
        modifier.fillMaxWidth().height(height)
    } else {
        modifier.fillMaxWidth()
    }

    Canvas(
        modifier = sizedModifier
            .then(clickModifier)
            .drawWithCache {
                // Cache vertical gradient shader once per size/theme (prevents 120 FPS Skia GPU spike!)
                val cachedBrush: Brush = if (useOmarchyGradient) {
                    if (isDark) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFC6C6C6),
                                Color(0xFFAAAAAA),
                                Color(0xFF8D8D8D),
                                Color(0xFF636363),
                                Color(0xFF474747),
                                Color(0xFF2A2A2A),
                            ),
                            startY = 0f,
                            endY = size.height,
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1A1A1A),
                                Color(0xFF3A3A3A),
                                Color(0xFF5E5E5E),
                                Color(0xFF888888),
                                Color(0xFFACACAC),
                                Color(0xFFC8C8C8),
                            ),
                            startY = 0f,
                            endY = size.height,
                        )
                    }
                } else {
                    Brush.verticalGradient(listOf(barColor, barColor))
                }
                onDrawBehind {
                    val _ignored = frameTick
                    val leftBars = SpectrumBus.leftBars
                    val rightBars = SpectrumBus.rightBars
                    val leftPeaks = SpectrumBus.leftPeaks
                    val rightPeaks = SpectrumBus.rightPeaks
                    val count = SpectrumBus.BAR_COUNT
                    val gap = size.width * 0.011f
                    val totalGap = gap * (count - 1)
                    val barWidth = ((size.width - totalGap) / count).coerceAtLeast(2f)
                    val w = size.width
                    val h = size.height

                    when (mode) {
                        VisualizerMode.BARS -> {
                            for (i in 0 until count) {
                                val v = stereoReversedSample(leftBars, rightBars, i, count).coerceIn(0f, 1f)
                                val p = stereoReversedSample(leftPeaks, rightPeaks, i, count).coerceIn(0f, 1f)
                                val x = i * (barWidth + gap)
                                val barH = (v * h).coerceAtLeast(3f)
                                drawRect(
                                    brush = cachedBrush,
                                    topLeft = Offset(x, h - barH),
                                    size = Size(barWidth, barH),
                                )
                                if (p > v + 0.04f && p > 0.08f) {
                                    val peakSize = barWidth.coerceAtMost(6f)
                                    val peakY = (h - p * h - peakSize - 2f).coerceIn(0f, h - peakSize)
                                    drawRect(
                                        color = peakColor.copy(alpha = 0.78f),
                                        topLeft = Offset(x + (barWidth - peakSize) / 2f, peakY),
                                        size = Size(peakSize, peakSize),
                                    )
                                }
                            }
                        }

                        VisualizerMode.MIRROR -> {
                            val midY = h / 2f
                            for (i in 0 until count) {
                                val v = stereoReversedSample(leftBars, rightBars, i, count).coerceIn(0f, 1f)
                                val x = i * (barWidth + gap)
                                val halfH = (v * midY * 0.96f).coerceAtLeast(1.5f)
                                drawRect(
                                    brush = cachedBrush,
                                    topLeft = Offset(x, midY - halfH),
                                    size = Size(barWidth, halfH * 2f),
                                )
                            }
                            drawLine(
                                color = peakColor.copy(alpha = 0.25f),
                                start = Offset(0f, midY),
                                end = Offset(w, midY),
                                strokeWidth = 1.2f,
                            )
                        }

                        VisualizerMode.BLOCKS -> {
                            val rows = 16
                            val rowGap = 2.5.dp.toPx()
                            val blockH = ((h - rowGap * (rows - 1)) / rows).coerceAtLeast(2f)
                            for (i in 0 until count) {
                                val v = stereoReversedSample(leftBars, rightBars, i, count).coerceIn(0f, 1f)
                                val filledRows = ceil(v * rows).toInt().coerceIn(0, rows)
                                val x = i * (barWidth + gap)
                                for (r in 0 until rows) {
                                    val y = h - (r + 1) * blockH - r * rowGap
                                    val active = r < filledRows
                                    if (active) {
                                        drawRect(
                                            brush = cachedBrush,
                                            topLeft = Offset(x, y),
                                            size = Size(barWidth, blockH),
                                        )
                                    } else {
                                        drawRect(
                                            color = peakColor.copy(alpha = 0.10f),
                                            topLeft = Offset(x, y),
                                            size = Size(barWidth, blockH),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
    ) {}
}

/**
 * Smooth, ultra-lightweight circular wave visualizer for the My Wave hero button.
 * Pure vector Canvas math — zero bitmaps, zero shaders, zero per-frame allocations.
 */
@Composable
fun CircularWaveVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    val frameTick = rememberSyncedSpectrumTick(frameIntervalNs = 30_000_000L)
    var phase by remember { mutableFloatStateOf(0f) }
    val path = remember { Path() }
    val ptsX = remember { FloatArray(56) }
    val ptsY = remember { FloatArray(56) }

    LaunchedEffect(isPlaying) {
        var lastNs = 0L
        while (true) {
            if (!isPlaying) {
                // Slow gentle ambient breath capped low when paused (minimal GPU wakeups)
                delay(80L)
                phase += 0.022f
                lastNs = 0L
                continue
            }
            withFrameNanos { ns ->
                if (lastNs == 0L || (ns - lastNs) >= 30_000_000L) {
                    if (lastNs != 0L) {
                        val dt = ((ns - lastNs) / 1_000_000_000f).coerceAtMost(0.06f)
                        phase += dt * 1.65f
                    }
                    lastNs = ns
                }
            }
        }
    }

    val dreamcore = LocalDreamcore.current
    Canvas(
        modifier = modifier.drawWithCache {
            val center = Offset(size.width / 2f, size.height / 2f)
            val mistBaseR = size.minDimension * 0.54f
            // Cache radial gradient shader once per size (prevents 30–60 shader allocs/sec!)
            val cachedMistBrush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.16f),
                    DreamPearl.copy(alpha = 0.09f),
                    DreamPearl.copy(alpha = 0.025f),
                    Color.Transparent,
                ),
                center = center,
                radius = mistBaseR,
            )
            onDrawBehind {
                val _ignored = frameTick
                val left = SpectrumBus.leftBars
                val right = SpectrumBus.rightBars
                val bass = ((left[0] + right[0] + left[1] + right[1]) * 0.25f).coerceIn(0f, 1f)
                val mid = ((left[5] + right[5] + left[7] + right[7]) * 0.25f).coerceIn(0f, 1f)
                val high = ((left[11] + right[11] + left[13] + right[13]) * 0.25f).coerceIn(0f, 1f)

                val baseRadius = size.minDimension * 0.31f
                val maxExtra = size.minDimension * 0.16f
                val energy = if (isPlaying) (bass * 0.6f + mid * 0.3f + high * 0.1f) else 0f

                if (dreamcore) {
                    // Pure Wave: C¹-periodic seamless 9-layer aurora-orbital ribbons (zero right-side seam!)
                    drawCircle(
                        brush = cachedMistBrush,
                        radius = mistBaseR,
                        center = center,
                        alpha = (0.78f + energy * 0.22f).coerceIn(0f, 1f),
                    )

                    val layers = 9
                    val segs = ptsX.size
                    val beat = if (isPlaying) (bass * 0.65f + mid * 0.35f) else 0.06f
                    val lastBin = (left.size - 1).coerceAtLeast(1)

                    for (l in 0 until layers) {
                        val t = l.toFloat() / (layers - 1)
                        val ringR = size.minDimension * (0.21f + t * 0.105f) + maxExtra * beat * (0.22f + t * 0.26f)
                        val layerAlpha = (0.09f + sin(t * PI).toFloat() * 0.31f) * if (isPlaying) 1f else 0.62f
                        val amp = (if (isPlaying) 0.088f + beat * 0.105f else 0.030f) * (0.55f + t * 0.65f)
                        val rot = phase * (0.52f + t * 0.20f) + l * 0.28f

                        // Compute strictly 2π-periodic points (angle = 0 and 2π share identical radius & derivative!)
                        for (s in 0 until segs) {
                            val angle = (s.toFloat() / segs) * (2.0 * PI)
                            // Symmetric cosine mapping: 0 at angle=0/2π (bass), 1 at angle=π (treble) — perfectly seamless!
                            val symFrac = ((1.0 - cos(angle)) * 0.5).toFloat() * (lastBin * 0.72f)
                            val b0 = symFrac.toInt().coerceIn(0, lastBin)
                            val b1 = (b0 + 1).coerceIn(0, lastBin)
                            val frac = symFrac - b0
                            val lVal = left[b0] + (left[b1] - left[b0]) * frac
                            val rVal = right[b0] + (right[b1] - right[b0]) * frac
                            val audioMod = if (isPlaying) (lVal + rVal) * 0.048f else 0f

                            // Integer harmonics only (5, 3, 8) guarantee C∞ periodicity at 2π!
                            val wobble =
                                sin(angle * 5.0 + rot) * 0.52 +
                                cos(angle * 3.0 - rot * 1.15) * 0.33 +
                                sin(angle * 8.0 + phase * 0.75 + l * 0.4) * 0.15
                            val r = ringR * (1.0 + wobble * amp + audioMod).toFloat()
                            ptsX[s] = center.x + cos(angle).toFloat() * r
                            ptsY[s] = center.y + sin(angle).toFloat() * r
                        }

                        // Closed midpoint quadratic Bézier spline — mathematically zero kink or seam!
                        path.reset()
                        val startMidX = (ptsX[segs - 1] + ptsX[0]) * 0.5f
                        val startMidY = (ptsY[segs - 1] + ptsY[0]) * 0.5f
                        path.moveTo(startMidX, startMidY)
                        for (s in 0 until segs) {
                            val next = (s + 1) % segs
                            val midX = (ptsX[s] + ptsX[next]) * 0.5f
                            val midY = (ptsY[s] + ptsY[next]) * 0.5f
                            path.quadraticTo(ptsX[s], ptsY[s], midX, midY)
                        }
                        path.close()
                        drawPath(
                            path = path,
                            color = (if (l % 3 == 0) Color.White else DreamPearl).copy(alpha = layerAlpha),
                            style = Stroke(width = if (l == 4) 2.1f else 1.2f),
                        )
                    }
                    return@onDrawBehind
                } else {
                    drawCircle(
                        color = color.copy(alpha = 0.05f + energy * 0.07f),
                        radius = baseRadius + maxExtra * (0.45f + bass * 0.55f),
                        center = center,
                    )
                    drawCircle(
                        color = color.copy(alpha = 0.08f + energy * 0.08f),
                        radius = baseRadius + maxExtra * (0.22f + mid * 0.40f),
                        center = center,
                    )
                }

                val segments = 56
                for (layer in 0..1) {
                    path.reset()
                    val layerSpeed = if (layer == 0) 1.0f else -0.75f
                    val ampBase = if (isPlaying) (0.04f + bass * 0.08f + mid * 0.05f) else 0.025f
                    val ringRadius = baseRadius * (1.07f + layer * 0.11f) + maxExtra * energy * (0.25f + layer * 0.2f)
                    val freqA = if (layer == 0) 3.0 else 4.0
                    val freqB = if (layer == 0) 5.0 else 2.0

                    for (s in 0 until segments) {
                        val angle = (s.toFloat() / segments) * (2.0 * PI)
                        val wave =
                            sin(angle * freqA + phase * layerSpeed) * 0.6 +
                            cos(angle * freqB - phase * layerSpeed * 1.3) * 0.4
                        val r = ringRadius * (1.0 + wave * ampBase).toFloat()
                        ptsX[s] = center.x + cos(angle).toFloat() * r
                        ptsY[s] = center.y + sin(angle).toFloat() * r
                    }
                    val startMidX = (ptsX[segments - 1] + ptsX[0]) * 0.5f
                    val startMidY = (ptsY[segments - 1] + ptsY[0]) * 0.5f
                    path.moveTo(startMidX, startMidY)
                    for (s in 0 until segments) {
                        val next = (s + 1) % segments
                        path.quadraticTo(ptsX[s], ptsY[s], (ptsX[s] + ptsX[next]) * 0.5f, (ptsY[s] + ptsY[next]) * 0.5f)
                    }
                    path.close()
                    drawPath(
                        path = path,
                        color = color.copy(alpha = if (layer == 0) 0.55f else 0.24f),
                        style = Stroke(width = if (layer == 0) 2.5f else 1.5f),
                    )
                }

                val tickCount = 32
                val tickBase = baseRadius + 6.dp.toPx()
                for (i in 0 until tickCount) {
                    val angle = (i.toFloat() / tickCount) * (2.0 * PI) - PI / 2.0
                    val v = if (isPlaying) stereoReversedSample(left, right, i, tickCount) else 0.06f
                    val tickLen = (2.dp.toPx() + v * maxExtra * 0.85f)
                    val cosA = cos(angle).toFloat()
                    val sinA = sin(angle).toFloat()
                    drawLine(
                        color = color.copy(alpha = 0.22f + v * 0.65f),
                        start = Offset(center.x + cosA * tickBase, center.y + sinA * tickBase),
                        end = Offset(center.x + cosA * (tickBase + tickLen), center.y + sinA * (tickBase + tickLen)),
                        strokeWidth = 2.2f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        },
    ) {}
}

/**
 * Compact 5-bar indicator for the mini player & active track row.
 */
@Composable
fun MiniSpectrum(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    val frameTick = rememberSyncedSpectrumTick()

    Canvas(modifier = modifier) {
        val _ignored = frameTick
        val left = SpectrumBus.leftBars
        val right = SpectrumBus.rightBars
        val count = 5
        val gap = size.width * 0.10f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        for (i in 0 until count) {
            val level = if (isPlaying) {
                stereoReversedSample(left, right, i, count).coerceIn(0.15f, 1f)
            } else {
                0.18f
            }
            val h = size.height * level
            val x = i * (barWidth + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barWidth, h),
                cornerRadius = radius,
            )
        }
    }
}
