package dev.zvu.music.data

data class Track(
    val id: String,
    val title: String,
    val artists: String,
    val album: String,
    val durationMs: Long,
    val liked: Boolean = false,
    val coverUrl: String? = null,
    val localUri: String? = null,
    val albumId: String? = null,
) {
    val isLocal: Boolean
        get() = !localUri.isNullOrBlank()

    val coverUrlLarge: String?
        get() = coverUrl?.replace("200x200", "600x600")
}

data class Playlist(
    val kind: Long,
    val ownerUid: Long,
    val title: String,
    val trackCount: Long,
    val revision: Int = 1,
    val coverUrl: String? = null,
)

data class LyricLine(
    val timeMs: Long?,
    val text: String,
)

data class WaveBatch(
    val batchId: String,
    val tracks: List<Track>,
)

data class WaveSettings(
    val mood: String = "Any",      // Any, Calm, Energetic, Sad, Happy
    val activity: String = "Any",  // Any, Focus, Workout, Drive
    val diversity: String = "Default", // Default, Discover, Popular
    val language: String = "Any",  // Any, uz, ru, en
) {
    fun summary(): String {
        val parts = buildList {
            if (mood != "Any") add(mood)
            if (activity != "Any") add(activity)
            if (diversity != "Default") add(diversity)
            if (language != "Any") add(language.uppercase())
        }
        return if (parts.isEmpty()) "Personalized stream" else parts.joinToString(" • ")
    }
}

data class DailyMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val kind: Long = 0L,
    val ownerUid: Long = 0L,
    val coverUrl: String? = null,
)

data class HomeFeed(
    val mixes: List<DailyMix> = emptyList(),
    val newReleases: List<Track> = emptyList(),
    val chart: List<Track> = emptyList(),
)

enum class SearchCategory(val key: String, val label: String) {
    TRACK("track", "Tracks"),
    ARTIST("artist", "Artists"),
    ALBUM("album", "Albums"),
    PLAYLIST("playlist", "Playlists"),
}

data class SearchItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverUrl: String? = null,
    val category: SearchCategory,
    val track: Track? = null,
    val playlist: Playlist? = null,
)

data class RewindStats(
    val totalMinutes: Long = 0L,
    val totalPlays: Int = 0,
    val topArtists: List<Pair<String, Long>> = emptyList(), // name -> minutes
    val topTracks: List<Pair<String, Int>> = emptyList(),   // title -> play count
)

enum class ThemeMode(val key: String, val label: String) {
    ADAPTIVE("adaptive", "Adaptive"),
    VANTABLACK("vantablack", "Vantablack"),
    DREAMCORE("dreamcore", "Dreamcore"),
    WHITE("white", "White");

    fun next(): ThemeMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: ADAPTIVE
    }
}

enum class AudioQuality(val key: String, val label: String, val shortLabel: String, val maxBitrate: Int) {
    LOW_64("64k", "64 kbps", "64k", 64),
    LOW("low", "128 kbps", "128k", 128),
    MEDIUM("medium", "192 kbps", "192k", 192),
    HIGH("high", "320 kbps", "320k", 320),
    LOSSLESS("flac", "Lossless (FLAC)", "FLAC", 2000);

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

enum class EqPreset(val key: String, val label: String, val bands: List<Int>) {
    FLAT("flat", "Flat", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    BASS("bass", "Bass", listOf(6, 5, 4, 2, 0, 0, -1, 0, 1, 2)),
    VOCAL("vocal", "Vocal", listOf(-2, -2, -1, 1, 3, 4, 4, 2, 0, -1)),
    NIGHT("night", "Night", listOf(2, 2, 1, 0, -1, -1, -2, -3, -4, -4)),
    ROCK("rock", "Rock", listOf(5, 4, 2, 0, -1, -1, 1, 3, 4, 5)),
    ELECTRONIC("electronic", "Electro", listOf(6, 5, 2, 0, -1, 1, 2, 4, 5, 6)),
    ACOUSTIC("acoustic", "Acoustic", listOf(2, 2, 1, 0, 0, 1, 2, 3, 3, 2)),
    CUSTOM("custom", "Custom", emptyList());

    companion object {
        fun fromKey(key: String?): EqPreset =
            entries.firstOrNull { it.key == key } ?: FLAT

        fun matchBands(bands: List<Int>): EqPreset =
            entries.firstOrNull { it != CUSTOM && it.bands == bands } ?: CUSTOM
    }
}

data class DetailPage(
    val title: String,
    val subtitle: String,
    val coverUrl: String? = null,
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = false,
    val infoLine: String? = null,
    val listenedMinutes: Long = 0L,
    val isArtist: Boolean = false,
)
