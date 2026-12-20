package dev.zvu.music.data

data class Track(
    val id: String,
    val title: String,
    val artists: String,
    val album: String,
    val durationMs: Long,
    val liked: Boolean = false,
    val coverUrl: String? = null,
) {
    val coverUrlLarge: String?
        get() = coverUrl?.replace("200x200", "600x600")
}

data class Playlist(
    val kind: Long,
    val ownerUid: Long,
    val title: String,
    val trackCount: Long,
)

data class LyricLine(
    val timeMs: Long?,
    val text: String,
)

data class WaveBatch(
    val batchId: String,
    val tracks: List<Track>,
)

enum class ThemeMode(val key: String, val label: String) {
    ADAPTIVE("adaptive", "Adaptive"),
    VANTABLACK("vantablack", "Vantablack"),
    WHITE("white", "White");

    fun next(): ThemeMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: ADAPTIVE
    }
}

enum class AudioQuality(val key: String, val label: String, val shortLabel: String) {
    HIGH("high", "High (320k)", "320k"),
    MEDIUM("medium", "Medium (192k)", "192k"),
    LOW("low", "Low (128k)", "128k");

    fun next(): AudioQuality = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(key: String?): AudioQuality =
            entries.firstOrNull { it.key == key } ?: HIGH
    }
}

enum class VisualizerMode(val key: String, val label: String) {
    BARS("bars", "Bars"),
    MIRROR("mirror", "Mirror"),
    BLOCKS("blocks", "Blocks");

    fun next(): VisualizerMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(key: String?): VisualizerMode =
            entries.firstOrNull { it.key == key } ?: BARS
    }
}

enum class RepeatMode(val label: String) {
    OFF("Off"),
    ALL("All"),
    ONE("One");

    fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}
