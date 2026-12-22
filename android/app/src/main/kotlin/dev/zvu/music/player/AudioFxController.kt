package dev.zvu.music.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer

/**
 * Zero-RAM native Android DSP controller attached to ExoPlayer's audio session:
 * - 5-band Equalizer (-12 .. +12 dB mapped cleanly across hardware bands)
 * - Bass Boost (0 .. 1000 strength)
 * - Virtualizer / Stereo Widening (0 .. 1000 strength)
 * - LoudnessEnhancer (volume normalization / preamp boost)
 */
object AudioFxController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    @Volatile private var pendingBands: List<Int> = List(10) { 0 }
    @Volatile private var pendingBassBoost: Int = 0
    @Volatile private var pendingVirtualizer: Int = 0
    @Volatile private var pendingLoudnessMb: Int = 0
    @Volatile private var pendingNormalize: Boolean = false

    fun attach(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId
        runCatching {
            equalizer = Equalizer(0, audioSessionId)
            applyBands(pendingBands)
        }
        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
            applyBassBoost(pendingBassBoost)
        }
        runCatching {
            virtualizer = Virtualizer(0, audioSessionId)
            applyVirtualizer(pendingVirtualizer)
        }
        runCatching {
            loudness = LoudnessEnhancer(audioSessionId)
            updateLoudness()
        }
    }

    fun applyBands(bands: List<Int>) {
        pendingBands = bands
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = bands.any { it != 0 }
            val numBands = eq.numberOfBands.toInt()
            val minMb = eq.bandLevelRange[0].toInt()
            val maxMb = eq.bandLevelRange[1].toInt()
            val rangeHalf = (maxMb - minMb) / 2
            val center = (maxMb + minMb) / 2
            val maxIdx = (bands.size - 1).coerceAtLeast(1)
            for (i in 0 until numBands) {
                val mappedPos = if (numBands <= 1) 0f else (i.toFloat() / (numBands - 1)) * maxIdx
                val lo = mappedPos.toInt().coerceIn(0, maxIdx)
                val hi = (lo + 1).coerceIn(0, maxIdx)
                val frac = mappedPos - lo
                val step = bands[lo] * (1f - frac) + bands[hi] * frac
                val targetMb = (center + (step / 6f) * rangeHalf * 0.85f).toInt().coerceIn(minMb, maxMb)
                eq.setBandLevel(i.toShort(), targetMb.toShort())
            }
        }
    }

    fun applyBassBoost(strength: Int) {
        pendingBassBoost = strength.coerceIn(0, 1000)
        val bb = bassBoost ?: return
        runCatching {
            bb.enabled = pendingBassBoost > 0
            if (bb.strengthSupported) {
                bb.setStrength(pendingBassBoost.toShort())
            }
        }
    }

    fun applyVirtualizer(strength: Int) {
        pendingVirtualizer = strength.coerceIn(0, 1000)
        val v = virtualizer ?: return
        runCatching {
            v.enabled = pendingVirtualizer > 0
            if (v.strengthSupported) {
                v.setStrength(pendingVirtualizer.toShort())
            }
        }
    }

    fun applyPreampMb(gainMb: Int) {
        pendingLoudnessMb = gainMb.coerceIn(0, 800)
        updateLoudness()
    }

    fun applyNormalize(enabled: Boolean) {
        pendingNormalize = enabled
        updateLoudness()
    }

    private fun updateLoudness() {
        val le = loudness ?: return
        val total = pendingLoudnessMb + if (pendingNormalize) 300 else 0
        runCatching {
            le.setTargetGain(total)
            le.enabled = total > 0
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
        attachedSessionId = 0
    }
}
