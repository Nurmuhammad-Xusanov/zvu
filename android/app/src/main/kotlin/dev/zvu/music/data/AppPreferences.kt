package dev.zvu.music.data

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("zvu_prefs", Context.MODE_PRIVATE)

    var token: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TOKEN, value.trim()).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString(KEY_THEME, ThemeMode.ADAPTIVE.key))
        set(value) = prefs.edit().putString(KEY_THEME, value.key).apply()

    var audioQuality: AudioQuality
        get() = AudioQuality.fromKey(prefs.getString(KEY_QUALITY, AudioQuality.HIGH.key))
        set(value) = prefs.edit().putString(KEY_QUALITY, value.key).apply()

    var visualizerMode: VisualizerMode
        get() = VisualizerMode.fromKey(prefs.getString(KEY_VISUALIZER, VisualizerMode.BARS.key))
        set(value) = prefs.edit().putString(KEY_VISUALIZER, value.key).apply()

    var playbackSpeed: Float
        get() = prefs.getFloat(KEY_SPEED, 1.0f).coerceIn(0.5f, 2.0f)
        set(value) = prefs.edit().putFloat(KEY_SPEED, value.coerceIn(0.5f, 2.0f)).apply()

    var crossfadeSecs: Int
        get() = prefs.getInt(KEY_CROSSFADE, 0).coerceIn(0, 12)
        set(value) = prefs.edit().putInt(KEY_CROSSFADE, value.coerceIn(0, 12)).apply()

    var normalizeAudio: Boolean
        get() = prefs.getBoolean(KEY_NORMALIZE, false)
        set(value) = prefs.edit().putBoolean(KEY_NORMALIZE, value).apply()

    var eqPreset: EqPreset
        get() = EqPreset.fromKey(prefs.getString(KEY_EQ_PRESET, EqPreset.FLAT.key))
        set(value) = prefs.edit().putString(KEY_EQ_PRESET, value.key).apply()

    var eqBands: List<Int>
        get() {
            val raw = prefs.getString(KEY_EQ_BANDS, null) ?: return EqPreset.FLAT.bands
            val parsed = raw.split(',').mapNotNull { it.trim().toIntOrNull()?.coerceIn(-6, 6) }
            return if (parsed.size == 10) parsed else EqPreset.FLAT.bands
        }
        set(value) {
            prefs.edit().putString(KEY_EQ_BANDS, value.take(10).joinToString(",")).apply()
        }

    var bassBoost: Int
        get() = prefs.getInt(KEY_BASS_BOOST, 0).coerceIn(0, 1000)
        set(value) = prefs.edit().putInt(KEY_BASS_BOOST, value.coerceIn(0, 1000)).apply()

    var virtualizer: Int
        get() = prefs.getInt(KEY_VIRTUALIZER, 0).coerceIn(0, 1000)
        set(value) = prefs.edit().putInt(KEY_VIRTUALIZER, value.coerceIn(0, 1000)).apply()

    var preampMb: Int
        get() = prefs.getInt(KEY_PREAMP_MB, 0).coerceIn(0, 800)
        set(value) = prefs.edit().putInt(KEY_PREAMP_MB, value.coerceIn(0, 800)).apply()

    var waveSettings: WaveSettings
        get() = WaveSettings(
            mood = prefs.getString(KEY_WAVE_MOOD, "Any") ?: "Any",
            activity = prefs.getString(KEY_WAVE_ACTIVITY, "Any") ?: "Any",
            diversity = prefs.getString(KEY_WAVE_DIVERSITY, "Default") ?: "Default",
            language = prefs.getString(KEY_WAVE_LANG, "Any") ?: "Any",
        )
        set(value) {
            prefs.edit()
                .putString(KEY_WAVE_MOOD, value.mood)
                .putString(KEY_WAVE_ACTIVITY, value.activity)
                .putString(KEY_WAVE_DIVERSITY, value.diversity)
                .putString(KEY_WAVE_LANG, value.language)
                .apply()
        }

    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).apply()
    }

    companion object {
        private const val KEY_TOKEN = "yandex_token"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_QUALITY = "audio_quality"
        private const val KEY_VISUALIZER = "visualizer_mode"
        private const val KEY_SPEED = "playback_speed"
        private const val KEY_CROSSFADE = "crossfade_secs"
        private const val KEY_NORMALIZE = "normalize_audio"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BANDS = "eq_bands"
        private const val KEY_BASS_BOOST = "eq_bass_boost"
        private const val KEY_VIRTUALIZER = "eq_virtualizer"
        private const val KEY_PREAMP_MB = "eq_preamp_mb"
        private const val KEY_WAVE_MOOD = "wave_mood"
        private const val KEY_WAVE_ACTIVITY = "wave_activity"
        private const val KEY_WAVE_DIVERSITY = "wave_diversity"
        private const val KEY_WAVE_LANG = "wave_lang"

        fun extractToken(rawInput: String): String {
            val trimmed = rawInput.trim()
            val marker = "access_token="
            val idx = trimmed.indexOf(marker)
            if (idx >= 0) {
                val after = trimmed.substring(idx + marker.length)
                val end = after.indexOf('&')
                return if (end >= 0) after.substring(0, end) else after
            }
            return trimmed
        }
    }
}
