package dev.zvu.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-allocation, timestamped stereo spectrum bus for 1:1 audio-visual sync.
 *
 * ExoPlayer's AudioProcessor runs AHEAD of the speaker because AudioTrack/HAL/Bluetooth
 * buffer ~150-300 ms of PCM before sound reaches your ears.
 * We push each FFT frame into a tiny 64-slot ring buffer (~8 KB total RAM) stamped with
 * `targetTimeNs = now + syncDelayMs`, and the Compose Canvas drains the frame matching
 * the exact display VSync timestamp.
 */
object SpectrumBus {
    const val HALF_BARS = 16
    const val BAR_COUNT = HALF_BARS * 2 // 32 total (16 left, 16 right)
    private const val RING_SIZE = 64

    // User-tunable audio latency compensation in ms (phone speaker ~180ms, BT earbuds ~250-350ms)
    @Volatile
    var syncDelayMs: Long = 190L

    @Volatile
    var isAudioActive: Boolean = false

    // Tiny pre-allocated ring buffer (~8 KB RAM total)
    private val ringTimeNs = LongArray(RING_SIZE)
    private val ringLeft = Array(RING_SIZE) { FloatArray(HALF_BARS) }
    private val ringRight = Array(RING_SIZE) { FloatArray(HALF_BARS) }
    @Volatile
    private var writeIdx = 0

    // Live smoothed display buffers (mutated only on UI VSync thread, zero allocations)
    val leftBars = FloatArray(HALF_BARS)
    val rightBars = FloatArray(HALF_BARS)
    val leftPeaks = FloatArray(HALF_BARS)
    val rightPeaks = FloatArray(HALF_BARS)

    // Gravity state for ultra-crisp cava response at display VSync (60/120 Hz)
    private val fallL = FloatArray(HALF_BARS)
    private val fallR = FloatArray(HALF_BARS)
    private var lastReadIdx = -1

    internal fun pushFrame(targetTimeNs: Long, rawL: FloatArray, rawR: FloatArray) {
        val idx = writeIdx % RING_SIZE
        ringTimeNs[idx] = targetTimeNs
        System.arraycopy(rawL, 0, ringLeft[idx], 0, HALF_BARS)
        System.arraycopy(rawR, 0, ringRight[idx], 0, HALF_BARS)
        writeIdx++
        isAudioActive = true
    }

    /**
     * Called once per display VSync (`withFrameNanos`) from Compose.
     * Picks the FFT frame whose scheduled speaker timestamp matches [nowNs] (1:1 sync),
     * then applies crisp cava attack & gravity falloff.
     */
    fun advanceTo(nowNs: Long, dtSec: Float) {
        val w = writeIdx
        if (w == 0 || !isAudioActive) {
            decayToZero(dtSec)
            return
        }

        // Find the newest ring slot with ringTimeNs <= nowNs
        var bestIdx = -1
        var bestTime = Long.MIN_VALUE
        val count = minOf(w, RING_SIZE)
        for (i in 0 until count) {
            val idx = (w - 1 - i) % RING_SIZE
            val t = ringTimeNs[idx]
            if (t in (bestTime + 1)..nowNs) {
                bestTime = t
                bestIdx = idx
            }
        }

        val targetL: FloatArray?
        val targetR: FloatArray?
        if (bestIdx >= 0 && (nowNs - bestTime) < 400_000_000L) {
            targetL = ringLeft[bestIdx]
            targetR = ringRight[bestIdx]
            lastReadIdx = bestIdx
        } else if (lastReadIdx >= 0 && (nowNs - ringTimeNs[lastReadIdx]) < 350_000_000L) {
            targetL = ringLeft[lastReadIdx]
            targetR = ringRight[lastReadIdx]
        } else {
            targetL = null
            targetR = null
        }

        val scale = (dtSec * 60f).coerceIn(0.25f, 3.0f)
        if (targetL != null && targetR != null) {
            stepChannel(targetL, leftBars, leftPeaks, fallL, scale)
            stepChannel(targetR, rightBars, rightPeaks, fallR, scale)
        } else {
            decayToZero(dtSec)
        }
    }

    private fun stepChannel(
        target: FloatArray,
        bars: FloatArray,
        peaks: FloatArray,
        fall: FloatArray,
        scale: Float,
    ) {
        val gravity = 0.0045f * scale
        val peakDrop = 0.010f * scale
        for (b in 0 until HALF_BARS) {
            val tgt = target[b].coerceIn(0f, 1f)
            val cur = bars[b]
            val next = if (tgt >= cur) {
                // Smooth, natural rise
                fall[b] = 0f
                cur * 0.55f + tgt * 0.45f
            } else {
                // Gentle accelerating falloff
                fall[b] += gravity
                (cur - fall[b]).coerceAtLeast(tgt)
            }
            bars[b] = next
            if (next >= peaks[b]) {
                peaks[b] = next
            } else {
                peaks[b] = (peaks[b] - peakDrop).coerceAtLeast(0f)
            }
        }
    }

    private fun decayToZero(dtSec: Float) {
        val drop = (dtSec * 2.4f).coerceIn(0.01f, 0.25f)
        for (b in 0 until HALF_BARS) {
            leftBars[b] = (leftBars[b] - drop).coerceAtLeast(0f)
            rightBars[b] = (rightBars[b] - drop).coerceAtLeast(0f)
            leftPeaks[b] = (leftPeaks[b] - drop * 0.7f).coerceAtLeast(0f)
            rightPeaks[b] = (rightPeaks[b] - drop * 0.7f).coerceAtLeast(0f)
            fallL[b] = 0f
            fallR[b] = 0f
        }
    }

    fun reset() {
        isAudioActive = false
        writeIdx = 0
        lastReadIdx = -1
        ringTimeNs.fill(0L)
        leftBars.fill(0f)
        rightBars.fill(0f)
        leftPeaks.fill(0f)
        rightPeaks.fill(0f)
        fallL.fill(0f)
        fallR.fill(0f)
    }
}

/**
 * Stereo radix-2 FFT AudioProcessor tuned to match the user's real Omarchy cava:
 * - True stereo L/R channels, reverse=1 (bass on BOTH outer edges, highs in center)
 * - Fast 256-sample Hann-windowed FFT -> sharp transient response & crisp spikes
 * - Peak magnitude per band with power compression (pow 0.65) for authentic cava shape
 * - Zero per-frame heap allocations on the audio thread
 * - Timestamped into [SpectrumBus] ring buffer for 1:1 speaker synchronization
 */
@UnstableApi
class FftAudioProcessor : BaseAudioProcessor() {
    // 512 samples @ 44.1 kHz = ~11.6 ms window (ultra-responsive!)
    private val fftSize = 512
    private val halfFft = fftSize / 2
    private val halfBars = SpectrumBus.HALF_BARS

    private val leftSamples = FloatArray(fftSize)
    private val rightSamples = FloatArray(fftSize)
    private var samplePos = 0

    private val real = DoubleArray(fftSize)
    private val imag = DoubleArray(fftSize)
    private val window = DoubleArray(fftSize) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))
    }

    private val rawL = FloatArray(halfBars)
    private val rawR = FloatArray(halfBars)

    // Real cava autosens (starts snappy and avoids brick-wall clipping)
    private var sens = 1.0f

    private var lastPublishNs = 0L
    private var channelCount = 2
    private var sampleRate = 44100
    private var encoding = C.ENCODING_PCM_16BIT

    // Precomputed log-spaced frequency bins (50 Hz – 9,500 Hz)
    private val binLow = IntArray(halfBars)
    private val binHigh = IntArray(halfBars)

    // Perceptual EQ weights: keeps outer bass punchy, mids soaring, and center alive
    private val eqWeight = FloatArray(halfBars) { b ->
        val t = b.toFloat() / (halfBars - 1).coerceAtLeast(1)
        0.78f + t * 2.1f + t * t * 1.4f
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        samplePos = 0
        computeFrequencyBins()
        return inputAudioFormat
    }

    private fun computeFrequencyBins() {
        val minFreq = 50.0
        val maxFreq = (sampleRate / 2.0).coerceAtMost(9_500.0)
        val ratio = maxFreq / minFreq
        for (b in 0 until halfBars) {
            val fLo = minFreq * ratio.pow(b.toDouble() / halfBars)
            val fHi = minFreq * ratio.pow((b + 1).toDouble() / halfBars)
            val lo = (fLo * fftSize / sampleRate).toInt().coerceIn(1, halfFft - 1)
            val hi = (fHi * fftSize / sampleRate).toInt().coerceIn(lo, halfFft - 1)
            binLow[b] = lo
            binHigh[b] = hi
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val duplicate = inputBuffer.duplicate().order(inputBuffer.order())
        if (encoding == C.ENCODING_PCM_16BIT) {
            val frameBytes = channelCount * 2
            while (duplicate.remaining() >= frameBytes) {
                val l = duplicate.short / 32768f
                val r = if (channelCount >= 2) duplicate.short / 32768f else l
                for (ch in 2 until channelCount) {
                    duplicate.short
                }
                pushStereoSample(l, r)
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frameBytes = channelCount * 4
            while (duplicate.remaining() >= frameBytes) {
                val l = duplicate.float.coerceIn(-1f, 1f)
                val r = if (channelCount >= 2) duplicate.float.coerceIn(-1f, 1f) else l
                for (ch in 2 until channelCount) {
                    duplicate.float
                }
                pushStereoSample(l, r)
            }
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        samplePos = 0
        sens = 1.0f
        SpectrumBus.reset()
    }

    override fun onReset() {
        samplePos = 0
        sens = 1.0f
        SpectrumBus.reset()
    }

    private fun pushStereoSample(l: Float, r: Float) {
        leftSamples[samplePos] = l
        rightSamples[samplePos] = r
        samplePos++
        if (samplePos >= fftSize) {
            samplePos = 0
            val now = System.nanoTime()
            // Sample every ~12 ms so ring buffer has crisp 1:1 timing resolution
            if (now - lastPublishNs >= 12_000_000L) {
                lastPublishNs = now
                computeAndEnqueue(now)
            }
        }
    }

    private fun computeChannelBars(samples: FloatArray, outBars: FloatArray) {
        for (i in 0 until fftSize) {
            real[i] = samples[i] * window[i]
            imag[i] = 0.0
        }
        fft(real, imag)

        for (b in 0 until halfBars) {
            val lo = binLow[b]
            val hi = binHigh[b]
            var peakMag = 0.0
            for (k in lo..hi) {
                val mag = sqrt(real[k] * real[k] + imag[k] * imag[k])
                if (mag > peakMag) peakMag = mag
            }
            // Authentic spiky cava shape: sharp transients soar cleanly above neighbors
            val normalized = (peakMag / (fftSize * 0.11)).coerceAtLeast(0.0)
            outBars[b] = (normalized.toFloat().pow(0.72f) * eqWeight[b]).coerceAtLeast(0f)
        }
    }

    private fun computeAndEnqueue(nowNs: Long) {
        computeChannelBars(leftSamples, rawL)
        computeChannelBars(rightSamples, rawR)

        // cava autosens: dynamically scales so peaks sit cleanly around 0.82-0.95
        var frameMax = 0f
        for (b in 0 until halfBars) {
            if (rawL[b] > frameMax) frameMax = rawL[b]
            if (rawR[b] > frameMax) frameMax = rawR[b]
        }
        val scaledMax = frameMax * sens
        if (scaledMax > 1.0f) {
            sens = (sens * 0.92f).coerceAtLeast(0.25f)
        } else if (scaledMax > 0.02f && scaledMax < 0.78f) {
            sens = (sens * 1.015f).coerceAtMost(2.8f)
        }

        for (b in 0 until halfBars) {
            rawL[b] = (rawL[b] * sens).coerceIn(0f, 1f)
            rawR[b] = (rawR[b] * sens).coerceIn(0f, 1f)
        }

        val targetTimeNs = nowNs + (SpectrumBus.syncDelayMs * 1_000_000L)
        SpectrumBus.pushFrame(targetTimeNs, rawL, rawR)
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenR = cos(ang)
            val wLenI = sin(ang)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until len / 2) {
                    val uR = re[i + k]
                    val uI = im[i + k]
                    val vR = re[i + k + len / 2] * wR - im[i + k + len / 2] * wI
                    val vI = re[i + k + len / 2] * wI + im[i + k + len / 2] * wR
                    re[i + k] = uR + vR
                    im[i + k] = uI + vI
                    re[i + k + len / 2] = uR - vR
                    im[i + k + len / 2] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
