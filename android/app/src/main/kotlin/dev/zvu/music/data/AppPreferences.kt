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

    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).apply()
    }

    companion object {
        private const val KEY_TOKEN = "yandex_token"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_QUALITY = "audio_quality"
        private const val KEY_VISUALIZER = "visualizer_mode"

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
