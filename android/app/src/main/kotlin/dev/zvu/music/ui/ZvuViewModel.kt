package dev.zvu.music.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.zvu.music.data.AppPreferences
import dev.zvu.music.data.AudioQuality
import dev.zvu.music.data.DailyMix
import dev.zvu.music.data.DetailPage
import dev.zvu.music.data.DownloadResult
import dev.zvu.music.data.EqPreset
import dev.zvu.music.data.HomeFeed
import dev.zvu.music.data.LocalStore
import dev.zvu.music.data.LyricLine
import dev.zvu.music.data.Playlist
import dev.zvu.music.data.RepeatMode
import dev.zvu.music.data.RewindStats
import dev.zvu.music.data.SearchCategory
import dev.zvu.music.data.SearchItem
import dev.zvu.music.data.ThemeMode
import dev.zvu.music.data.Track
import dev.zvu.music.data.TrackDownloader
import dev.zvu.music.data.VisualizerMode
import dev.zvu.music.data.WaveSettings
import dev.zvu.music.data.YandexMusicClient
import dev.zvu.music.player.AudioFxController
import dev.zvu.music.player.MediaTransportBridge
import dev.zvu.music.player.MusicPlaybackService
import dev.zvu.music.share.ShareCardHelper
import dev.zvu.music.widget.ZvuWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    WAVE("Wave"),
    HOME("Home"),
    LIBRARY("Library"),
    SEARCH("Search"),
    SETTINGS("Settings"),
}

enum class LibrarySubTab(val label: String) {
    LIKED("Liked"),
    PLAYLISTS("Playlists"),
    HISTORY("History"),
    LOCAL("Local"),
}

data class ZvuUiState(
    val isAuthenticated: Boolean = false,
    val isConnecting: Boolean = false,
    val authError: String? = null,
    val userName: String = "",
    val activeTab: AppTab = AppTab.WAVE,
    val librarySubTab: LibrarySubTab = LibrarySubTab.LIKED,
    val themeMode: ThemeMode = ThemeMode.ADAPTIVE,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val playbackSpeed: Float = 1.0f,
    val crossfadeSecs: Int = 0,
    val normalizeAudio: Boolean = false,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqBands: List<Int> = EqPreset.FLAT.bands,
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val preampMb: Int = 0,
    val sleepMinutesRemaining: Int = 0,
    val slideDirection: Int = 1, // +1 next (slide left), -1 prev (slide right)
    val shuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    // Wave
    val waveSettings: WaveSettings = WaveSettings(),
    val waveTracks: List<Track> = emptyList(),
    val waveBatchId: String = "",
    val waveLoading: Boolean = false,
    // Home
    val homeFeed: HomeFeed = HomeFeed(),
    val homeLoading: Boolean = false,
    // Library
    val likedTracks: List<Track> = emptyList(),
    val likedIds: Set<String> = emptySet(),
    val likedLoading: Boolean = false,
    val playlists: List<Playlist> = emptyList(),
    val playlistsLoading: Boolean = false,
    val openPlaylist: Playlist? = null,
    val playlistTracks: List<Track> = emptyList(),
    val playlistTracksLoading: Boolean = false,
    val historyTracks: List<Track> = emptyList(),
    val localTracks: List<Track> = emptyList(),
    val rewindStats: RewindStats = RewindStats(),
    // Search
    val searchQuery: String = "",
    val searchCategory: SearchCategory = SearchCategory.TRACK,
    val searchItems: List<SearchItem> = emptyList(),
    val searchLoading: Boolean = false,
    // Queue & playback
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val currentTrack: Track? = null,
    val currentQualityLabel: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    // Lyrics
    val lyrics: List<LyricLine> = emptyList(),
    val lyricsLoading: Boolean = false,
    // Downloads
    val downloadingIds: Set<String> = emptySet(),
    val downloadedIds: Set<String> = emptySet(),
    // Overlays
    val statusMessage: String? = null,
    val showNowPlaying: Boolean = false,
    val showLyricsInPlayer: Boolean = false,
    val showCavaInPlayer: Boolean = false,
    val cavaMode: VisualizerMode = VisualizerMode.BARS,
    val showQueueSheet: Boolean = false,
    val showAudioSheet: Boolean = false,
    val showRewindSheet: Boolean = false,
    val addToPlaylistTrack: Track? = null,
    val detailPage: DetailPage? = null,
)

class ZvuViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = AppPreferences(app)
    private val localStore = LocalStore(app)
    private var api: YandexMusicClient? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var playTrackJob: Job? = null
    private var lyricsJob: Job? = null
    private var sleepJob: Job? = null
    private var waveFetchInFlight = false
    private var currentTrackStartedFromWave = false
    private var pendingSeekTargetMs: Long? = null
    private var pendingSeekUntilMs: Long = 0L
    private var autoAdvancedFadeIn: Boolean = false
    // Track-ID-based deterministic shuffle & back/forward history (survives reorder, delete, Wave append!)
    private val playBackStack = ArrayDeque<String>()
    private val playForwardStack = ArrayDeque<String>()
    private val shuffleBag = ArrayDeque<String>()
    private val maxHistoryDepth = 100

    private val _state = MutableStateFlow(
        ZvuUiState(
            // Start straight inside the app when a saved token exists (prevents 0.5s login flash!)
            isAuthenticated = prefs.token.isNotBlank(),
            themeMode = prefs.themeMode,
            audioQuality = prefs.audioQuality,
            playbackSpeed = prefs.playbackSpeed,
            crossfadeSecs = prefs.crossfadeSecs,
            normalizeAudio = prefs.normalizeAudio,
            eqPreset = EqPreset.matchBands(prefs.eqBands),
            eqBands = prefs.eqBands,
            bassBoost = prefs.bassBoost,
            virtualizer = prefs.virtualizer,
            preampMb = prefs.preampMb,
            waveSettings = prefs.waveSettings,
            historyTracks = localStore.loadHistory(),
            localTracks = localStore.loadLocalTracks(),
            rewindStats = localStore.loadRewindStats(),
        ),
    )
    val state: StateFlow<ZvuUiState> = _state.asStateFlow()

    init {
        AudioFxController.applyBands(prefs.eqBands)
        AudioFxController.applyBassBoost(prefs.bassBoost)
        AudioFxController.applyVirtualizer(prefs.virtualizer)
        AudioFxController.applyPreampMb(prefs.preampMb)
        AudioFxController.applyNormalize(prefs.normalizeAudio)
        MediaTransportBridge.onNext = { playNext() }
        MediaTransportBridge.onPrevious = { playPrevious() }
        MediaTransportBridge.onPlayPause = { togglePlayPause() }
        initMediaController()
        val savedToken = prefs.token
        if (savedToken.isNotBlank()) {
            connectWithToken(savedToken, isAutoLogin = true)
        }
    }

    private fun initMediaController() {
        val context = getApplication<Application>()
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching {
                val controller = future.get()
                mediaController = controller
                controller.addListener(playerListener)
                controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                restoreRunningPlayback(controller)
                startPositionLoop()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun restoreRunningPlayback(controller: MediaController) {
        val item = controller.currentMediaItem ?: return
        val restoredTrack = MediaTransportBridge.currentTrack ?: run {
            val md = item.mediaMetadata
            Track(
                id = item.mediaId,
                title = md.title?.toString().orEmpty().ifBlank { "Playing" },
                artists = md.artist?.toString().orEmpty(),
                album = md.albumTitle?.toString().orEmpty(),
                durationMs = controller.duration.coerceAtLeast(0L),
                coverUrl = md.artworkUri?.toString(),
            )
        }
        currentTrackStartedFromWave = MediaTransportBridge.startedFromWave
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it > 0L } ?: restoredTrack.durationMs
        _state.update {
            it.copy(
                currentTrack = restoredTrack,
                queue = MediaTransportBridge.currentQueue.ifEmpty { listOf(restoredTrack) },
                queueIndex = MediaTransportBridge.currentQueueIndex.coerceAtLeast(0),
                currentQualityLabel = MediaTransportBridge.currentQualityLabel,
                waveBatchId = MediaTransportBridge.waveBatchId.ifBlank { it.waveBatchId },
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                positionMs = pos,
                durationMs = dur,
            )
        }
        ZvuWidgetProvider.updateAll(getApplication(), controller.isPlaying)
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            ZvuWidgetProvider.updateAll(getApplication(), isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
            if (playbackState == Player.STATE_ENDED) {
                onTrackEnded()
            }
        }
    }

    private fun startPositionLoop() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (true) {
                val controller = mediaController
                if (controller != null && _state.value.currentTrack != null) {
                    val rawPos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: _state.value.currentTrack?.durationMs
                        ?: 0L
                    val now = System.currentTimeMillis()
                    val pending = pendingSeekTargetMs
                    val pos = if (pending != null && now < pendingSeekUntilMs) {
                        if (kotlin.math.abs(rawPos - pending) < 2000L) {
                            pendingSeekTargetMs = null
                            rawPos
                        } else {
                            pending
                        }
                    } else {
                        pendingSeekTargetMs = null
                        rawPos
                    }
                    // Smooth equal-power crossfade: fade-out at track end, fade-in ONLY on auto-advance (never silent on manual play!)
                    val fadeMs = _state.value.crossfadeSecs * 1000L
                    if (fadeMs > 0L && dur > fadeMs * 2 && controller.isPlaying) {
                        val remaining = dur - pos
                        val targetVol = when {
                            autoAdvancedFadeIn && pos < fadeMs -> {
                                val t = (pos.toFloat() / fadeMs).coerceIn(0f, 1f)
                                kotlin.math.sin(t * kotlin.math.PI / 2.0).toFloat().coerceIn(0.18f, 1f)
                            }
                            remaining < fadeMs -> {
                                val t = (remaining.toFloat() / fadeMs).coerceIn(0f, 1f)
                                kotlin.math.sin(t * kotlin.math.PI / 2.0).toFloat().coerceIn(0.08f, 1f)
                            }
                            else -> {
                                autoAdvancedFadeIn = false
                                1f
                            }
                        }
                        controller.volume = targetVol
                    } else if (controller.volume < 0.99f) {
                        autoAdvancedFadeIn = false
                        controller.volume = 1f
                    }
                    _state.update {
                        if (it.positionMs != pos || it.durationMs != dur) {
                            it.copy(positionMs = pos, durationMs = dur)
                        } else {
                            it
                        }
                    }
                }
                delay(if (controller?.isPlaying == true) 250L else 800L)
            }
        }
    }

    fun connectWithToken(rawInput: String, isAutoLogin: Boolean = false) {
        val token = AppPreferences.extractToken(rawInput)
        if (token.isBlank()) {
            _state.update { it.copy(authError = "Please paste your Yandex Music OAuth token.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isConnecting = true, authError = null) }
            val client = YandexMusicClient(token)
            client.connect()
                .onSuccess {
                    api = client
                    prefs.token = token
                    _state.update {
                        it.copy(
                            isAuthenticated = true,
                            isConnecting = false,
                            authError = null,
                            userName = client.userName,
                        )
                    }
                    loadMyWave(reset = true)
                    loadLikedTracks()
                    loadPlaylists()
                    loadHomeFeed()
                }
                .onFailure { err ->
                    val rejected = err.message?.contains("401") == true || err.message?.contains("403") == true
                    if (isAutoLogin && !rejected) {
                        // Transient network issue — keep user inside app (offline local tracks still work!)
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                statusMessage = "Offline mode: ${err.message}",
                            )
                        }
                        return@onFailure
                    }
                    if (isAutoLogin) prefs.clearToken()
                    _state.update {
                        it.copy(
                            isConnecting = false,
                            isAuthenticated = false,
                            authError = err.message ?: "Failed to connect to Yandex Music.",
                        )
                    }
                }
        }
    }

    fun signOut() {
        prefs.clearToken()
        api = null
        playBackStack.clear()
        playForwardStack.clear()
        shuffleBag.clear()
        dev.zvu.music.data.CoverLoader.trimMemory()
        MediaTransportBridge.clear()
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _state.update {
            ZvuUiState(
                themeMode = it.themeMode,
                audioQuality = it.audioQuality,
                playbackSpeed = it.playbackSpeed,
                crossfadeSecs = it.crossfadeSecs,
                normalizeAudio = it.normalizeAudio,
                eqPreset = it.eqPreset,
                eqBands = it.eqBands,
                localTracks = it.localTracks,
                historyTracks = it.historyTracks,
                rewindStats = it.rewindStats,
            )
        }
    }

    fun setTab(tab: AppTab) {
        val sameTab = _state.value.activeTab == tab
        if (sameTab) {
            // Re-tapping active tab resets straight back to its initial section!
            _state.update { s ->
                s.copy(
                    detailPage = null,
                    openPlaylist = if (tab == AppTab.LIBRARY) null else s.openPlaylist,
                    librarySubTab = if (tab == AppTab.LIBRARY) LibrarySubTab.LIKED else s.librarySubTab,
                    searchCategory = if (tab == AppTab.SEARCH) SearchCategory.TRACK else s.searchCategory,
                )
            }
            return
        }
        _state.update { it.copy(activeTab = tab, detailPage = null) }
        when (tab) {
            AppTab.WAVE -> if (_state.value.waveTracks.isEmpty()) loadMyWave(reset = true)
            AppTab.HOME -> if (_state.value.homeFeed.chart.isEmpty() && _state.value.homeFeed.mixes.isEmpty()) loadHomeFeed()
            AppTab.LIBRARY -> {
                if (_state.value.likedTracks.isEmpty()) loadLikedTracks()
                if (_state.value.playlists.isEmpty()) loadPlaylists()
            }
            else -> {}
        }
    }

    fun openArtist(artistId: String, name: String, coverUrl: String? = null) {
        val client = api ?: return
        val listenedMins = localStore.getArtistMinutes(name)
        _state.update {
            it.copy(
                showNowPlaying = false,
                detailPage = DetailPage(
                    title = name,
                    subtitle = "Artist",
                    coverUrl = coverUrl,
                    loading = true,
                    listenedMinutes = listenedMins,
                    isArtist = true,
                ),
            )
        }
        viewModelScope.launch {
            val infoLine = client.getArtistInfo(artistId)
            client.getArtistTracks(artistId)
                .onSuccess { (cover, tracks) ->
                    val likedIds = _state.value.likedIds
                    _state.update {
                        it.copy(
                            detailPage = DetailPage(
                                title = name,
                                subtitle = "${tracks.size} tracks",
                                coverUrl = coverUrl ?: cover,
                                tracks = tracks.map { t -> t.copy(liked = t.id in likedIds) },
                                loading = false,
                                infoLine = infoLine,
                                listenedMinutes = listenedMins,
                                isArtist = true,
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            detailPage = it.detailPage?.copy(loading = false, infoLine = infoLine),
                            statusMessage = "Artist: ${err.message}",
                        )
                    }
                }
        }
    }

    fun openArtistByName(name: String) {
        val client = api ?: return
        val cleanName = name.substringBefore(',').trim()
        if (cleanName.isBlank()) return
        _state.update {
            it.copy(
                showNowPlaying = false,
                detailPage = DetailPage(title = cleanName, subtitle = "Artist", loading = true),
            )
        }
        viewModelScope.launch {
            val id = client.findArtistIdByName(cleanName)
            if (id != null) {
                openArtist(id, cleanName)
            } else {
                _state.update {
                    it.copy(detailPage = null, statusMessage = "Artist not found")
                }
            }
        }
    }

    fun openAlbum(albumId: String, title: String, subtitle: String, coverUrl: String? = null) {
        val client = api ?: return
        _state.update {
            it.copy(
                showNowPlaying = false,
                detailPage = DetailPage(title = title, subtitle = subtitle, coverUrl = coverUrl, loading = true),
            )
        }
        viewModelScope.launch {
            client.getAlbumTracks(albumId)
                .onSuccess { (cover, tracks) ->
                    val likedIds = _state.value.likedIds
                    _state.update {
                        it.copy(
                            detailPage = DetailPage(
                                title = title,
                                subtitle = "$subtitle • ${tracks.size} tracks",
                                coverUrl = coverUrl ?: cover,
                                tracks = tracks.map { t -> t.copy(liked = t.id in likedIds) },
                                loading = false,
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            detailPage = it.detailPage?.copy(loading = false),
                            statusMessage = "Album: ${err.message}",
                        )
                    }
                }
        }
    }

    fun closeDetailPage() {
        _state.update { it.copy(detailPage = null) }
    }

    fun setLibrarySubTab(sub: LibrarySubTab) {
        _state.update { it.copy(librarySubTab = sub) }
    }

    // --- Wave ---
    fun updateWaveSettings(newSettings: WaveSettings) {
        prefs.waveSettings = newSettings
        _state.update { it.copy(waveSettings = newSettings) }
        viewModelScope.launch {
            api?.applyWaveSettings(newSettings)
            loadMyWave(reset = true)
        }
    }

    fun loadMyWave(reset: Boolean = false) {
        val client = api ?: return
        if (waveFetchInFlight) return
        waveFetchInFlight = true
        viewModelScope.launch {
            _state.update { it.copy(waveLoading = true) }
            val lastTrackId = if (reset) null else _state.value.waveTracks.lastOrNull()?.id
            client.getMyWave(lastTrackId, _state.value.waveSettings)
                .onSuccess { batch ->
                    val likedIds = _state.value.likedIds
                    val tagged = batch.tracks.map { it.copy(liked = it.liked || it.id in likedIds) }
                    _state.update { s ->
                        val updatedWave = if (reset) tagged else (s.waveTracks + tagged).distinctBy { it.id }
                        val updatedQueue = if (!reset && currentTrackStartedFromWave) {
                            (s.queue + tagged).distinctBy { it.id }
                        } else {
                            s.queue
                        }
                        s.copy(
                            waveTracks = updatedWave,
                            waveBatchId = batch.batchId.ifBlank { s.waveBatchId },
                            queue = updatedQueue,
                            waveLoading = false,
                        )
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(waveLoading = false, statusMessage = "My Wave: ${err.message}") }
                }
            waveFetchInFlight = false
        }
    }

    fun dislikeTrack(track: Track) {
        if (track.isLocal) return
        viewModelScope.launch {
            api?.dislikeTrack(track.id)
            val wasPlaying = _state.value.currentTrack?.id == track.id
            _state.update { s ->
                s.copy(
                    waveTracks = s.waveTracks.filterNot { it.id == track.id },
                    queue = s.queue.filterNot { it.id == track.id },
                    statusMessage = "Disliked",
                )
            }
            if (wasPlaying) playNext()
        }
    }

    // --- Home ---
    fun loadHomeFeed() {
        val client = api ?: return
        viewModelScope.launch {
            _state.update { it.copy(homeLoading = true) }
            client.getHomeFeed()
                .onSuccess { feed -> _state.update { it.copy(homeFeed = feed, homeLoading = false) } }
                .onFailure { _state.update { it.copy(homeLoading = false) } }
        }
    }

    fun openDailyMix(mix: DailyMix) {
        val pl = Playlist(mix.kind, mix.ownerUid, mix.title, 0L, 1, mix.coverUrl)
        _state.update { it.copy(activeTab = AppTab.LIBRARY, librarySubTab = LibrarySubTab.PLAYLISTS) }
        openPlaylist(pl)
    }

    // --- Library ---
    fun loadLikedTracks() {
        val client = api ?: return
        viewModelScope.launch {
            _state.update { it.copy(likedLoading = true) }
            client.getLikedTracks()
                .onSuccess { tracks ->
                    val ids = tracks.map { it.id }.toSet()
                    _state.update { s ->
                        s.copy(
                            likedTracks = tracks,
                            likedIds = ids,
                            likedLoading = false,
                            waveTracks = s.waveTracks.map { it.copy(liked = it.id in ids) },
                            currentTrack = s.currentTrack?.let { c -> if (c.isLocal) c else c.copy(liked = c.id in ids) },
                        )
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(likedLoading = false, statusMessage = "Liked: ${err.message}") }
                }
        }
    }

    fun loadPlaylists() {
        val client = api ?: return
        viewModelScope.launch {
            _state.update { it.copy(playlistsLoading = true) }
            client.getPlaylists()
                .onSuccess { list -> _state.update { it.copy(playlists = list, playlistsLoading = false) } }
                .onFailure { err -> _state.update { it.copy(playlistsLoading = false, statusMessage = "Playlists: ${err.message}") } }
        }
    }

    fun createPlaylist(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        val client = api ?: return
        viewModelScope.launch {
            client.createPlaylist(clean)
                .onSuccess { pl ->
                    _state.update { it.copy(playlists = listOf(pl) + it.playlists, statusMessage = "Created \"$clean\"") }
                }
                .onFailure { err -> _state.update { it.copy(statusMessage = "Create failed: ${err.message}") } }
        }
    }

    fun renamePlaylist(playlist: Playlist, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        val client = api ?: return
        viewModelScope.launch {
            client.renamePlaylist(playlist.kind, clean)
                .onSuccess {
                    _state.update { s ->
                        s.copy(
                            playlists = s.playlists.map { if (it.kind == playlist.kind) it.copy(title = clean) else it },
                            openPlaylist = if (s.openPlaylist?.kind == playlist.kind) s.openPlaylist.copy(title = clean) else s.openPlaylist,
                            statusMessage = "Renamed",
                        )
                    }
                }
                .onFailure { err -> _state.update { it.copy(statusMessage = "Rename failed: ${err.message}") } }
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        val client = api ?: return
        viewModelScope.launch {
            client.deletePlaylist(playlist.kind)
                .onSuccess {
                    _state.update { s ->
                        s.copy(
                            playlists = s.playlists.filterNot { it.kind == playlist.kind },
                            openPlaylist = if (s.openPlaylist?.kind == playlist.kind) null else s.openPlaylist,
                            statusMessage = "Deleted \"${playlist.title}\"",
                        )
                    }
                }
                .onFailure { err -> _state.update { it.copy(statusMessage = "Delete failed: ${err.message}") } }
        }
    }

    fun openAddToPlaylist(track: Track) {
        _state.update { it.copy(addToPlaylistTrack = track) }
    }

    fun closeAddToPlaylist() {
        _state.update { it.copy(addToPlaylistTrack = null) }
    }

    fun addTrackToPlaylist(playlist: Playlist, track: Track) {
        closeAddToPlaylist()
        if (track.isLocal) {
            localStore.addLocalTrackToPlaylist(playlist.kind, track.id)
            _state.update { it.copy(statusMessage = "Added local track to ${playlist.title}") }
            if (_state.value.openPlaylist?.kind == playlist.kind) openPlaylist(playlist)
            return
        }
        val client = api ?: return
        viewModelScope.launch {
            client.addTrackToPlaylist(playlist.kind, track, playlist.revision)
                .onSuccess { newRev ->
                    _state.update { s ->
                        s.copy(
                            playlists = s.playlists.map {
                                if (it.kind == playlist.kind) it.copy(revision = newRev, trackCount = it.trackCount + 1) else it
                            },
                            statusMessage = "Added to ${playlist.title}",
                        )
                    }
                }
                .onFailure { err -> _state.update { it.copy(statusMessage = "Add failed: ${err.message}") } }
        }
    }

    fun openPlaylist(playlist: Playlist) {
        val client = api ?: return
        _state.update { it.copy(openPlaylist = playlist, playlistTracks = emptyList(), playlistTracksLoading = true) }
        viewModelScope.launch {
            val localIds = localStore.getLocalPlaylistTrackIds(playlist.kind)
            val localForPl = _state.value.localTracks.filter { it.id in localIds }
            client.getPlaylistTracks(playlist.ownerUid, playlist.kind)
                .onSuccess { tracks ->
                    val likedIds = _state.value.likedIds
                    val remote = tracks.map { it.copy(liked = it.id in likedIds) }
                    _state.update { it.copy(playlistTracks = localForPl + remote, playlistTracksLoading = false) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            playlistTracks = localForPl,
                            playlistTracksLoading = false,
                            statusMessage = "Playlist: ${err.message}",
                        )
                    }
                }
        }
    }

    fun closePlaylist() {
        _state.update { it.copy(openPlaylist = null, playlistTracks = emptyList()) }
    }

    // --- Private Local Audio Import ---
    fun importLocalAudio(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val track = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                val retriever = MediaMetadataRetriever()
                val hash = uri.toString().hashCode()
                var title = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Local track"
                var artist = "Local file"
                var album = ""
                var durationMs = 0L
                var coverUrl: String? = null
                runCatching {
                    retriever.setDataSource(context, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { title = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { artist = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { album = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { durationMs = it }
                    // Extract embedded cover art and store as a compact JPEG in app-private filesDir
                    val artBytes = retriever.embeddedPicture
                    if (artBytes != null && artBytes.isNotEmpty()) {
                        val bmp = BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size)
                        if (bmp != null) {
                            val dir = File(context.filesDir, "local_covers").apply { mkdirs() }
                            val file = File(dir, "$hash.jpg")
                            val maxDim = 600
                            val scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
                                val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
                                Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
                            } else bmp
                            FileOutputStream(file).use { out ->
                                scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
                            }
                            if (scaled !== bmp) bmp.recycle()
                            scaled.recycle()
                            coverUrl = Uri.fromFile(file).toString()
                        }
                    }
                }
                runCatching { retriever.release() }
                Track(
                    id = "local_$hash",
                    title = title,
                    artists = artist,
                    album = album,
                    durationMs = durationMs,
                    liked = false,
                    coverUrl = coverUrl,
                    localUri = uri.toString(),
                )
            }
            localStore.addLocalTrack(track)
            _state.update {
                it.copy(
                    localTracks = localStore.loadLocalTracks(),
                    statusMessage = "Imported: ${track.title}",
                )
            }
        }
    }

    fun removeLocalTrack(track: Track) {
        localStore.removeLocalTrack(track.id)
        _state.update { it.copy(localTracks = localStore.loadLocalTracks(), statusMessage = "Removed local track") }
    }

    fun clearHistory() {
        localStore.clearHistory()
        _state.update { it.copy(historyTracks = emptyList(), statusMessage = "History cleared") }
    }

    // --- Search ---
    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun setSearchCategory(cat: SearchCategory) {
        _state.update { it.copy(searchCategory = cat) }
        if (_state.value.searchQuery.isNotBlank()) submitSearch()
    }

    fun submitSearch() {
        val client = api ?: return
        val q = _state.value.searchQuery.trim()
        if (q.isBlank()) return
        val cat = _state.value.searchCategory
        viewModelScope.launch {
            _state.update { it.copy(searchLoading = true) }
            client.searchByCategory(q, cat)
                .onSuccess { items ->
                    val likedIds = _state.value.likedIds
                    val tagged = items.map { item ->
                        item.copy(track = item.track?.copy(liked = item.track.id in likedIds))
                    }
                    _state.update { it.copy(searchItems = tagged, searchLoading = false) }
                }
                .onFailure { err ->
                    _state.update { it.copy(searchLoading = false, statusMessage = "Search: ${err.message}") }
                }
        }
    }

    // --- Playback & Queue ---
    private fun pushHistory(stack: ArrayDeque<String>, trackId: String) {
        if (stack.lastOrNull() == trackId) return
        stack.addLast(trackId)
        while (stack.size > maxHistoryDepth) stack.removeFirst()
    }

    private fun refillShuffleBag(queue: List<Track>, excludeId: String?) {
        shuffleBag.clear()
        val ids = queue.map { it.id }.filter { it != excludeId }.distinct().shuffled()
        ids.forEach { shuffleBag.addLast(it) }
    }

    fun playFromList(tracks: List<Track>, index: Int, fromWave: Boolean = false) {
        if (tracks.isEmpty() || index !in tracks.indices) return
        currentTrackStartedFromWave = fromWave
        val picked = tracks[index]
        playBackStack.clear()
        playForwardStack.clear()
        if (_state.value.shuffle) refillShuffleBag(tracks, picked.id) else shuffleBag.clear()
        _state.update { it.copy(queue = tracks, queueIndex = index) }
        playTrackInternal(picked)
    }

    fun shufflePlayList(tracks: List<Track>, fromWave: Boolean = false) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        currentTrackStartedFromWave = fromWave
        playBackStack.clear()
        playForwardStack.clear()
        shuffleBag.clear()
        shuffled.drop(1).forEach { shuffleBag.addLast(it.id) }
        _state.update { it.copy(queue = shuffled, queueIndex = 0, shuffle = true) }
        playTrackInternal(shuffled.first())
    }

    fun addToQueue(track: Track) {
        _state.update { s ->
            val updated = s.queue + track
            MediaTransportBridge.currentQueue = updated
            s.copy(queue = updated, statusMessage = "Added to queue: ${track.title}")
        }
    }

    fun moveQueueItem(index: Int, delta: Int) {
        _state.update { s ->
            val target = index + delta
            if (index !in s.queue.indices || target !in s.queue.indices) return@update s
            val mutable = s.queue.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            val newIdx = when (s.queueIndex) {
                index -> target
                target -> index
                else -> s.queueIndex
            }
            MediaTransportBridge.currentQueue = mutable
            MediaTransportBridge.currentQueueIndex = newIdx
            s.copy(queue = mutable, queueIndex = newIdx)
        }
    }

    fun removeQueueItem(index: Int) {
        _state.update { s ->
            if (index !in s.queue.indices || s.queue.size <= 1) return@update s
            val mutable = s.queue.toMutableList()
            mutable.removeAt(index)
            val newIdx = when {
                index < s.queueIndex -> s.queueIndex - 1
                s.queueIndex >= mutable.size -> mutable.lastIndex
                else -> s.queueIndex
            }
            MediaTransportBridge.currentQueue = mutable
            MediaTransportBridge.currentQueueIndex = newIdx
            s.copy(queue = mutable, queueIndex = newIdx)
        }
    }

    private fun playTrackInternal(track: Track, isAutoAdvance: Boolean = false) {
        playTrackJob?.cancel()
        lyricsJob?.cancel()
        autoAdvancedFadeIn = isAutoAdvance && _state.value.crossfadeSecs > 0
        if (!autoAdvancedFadeIn) {
            mediaController?.volume = 1f
        }

        val prev = _state.value.currentTrack
        val prevPlayedSecs = _state.value.positionMs / 1000.0
        val waveBatch = _state.value.waveBatchId
        if (prev != null && !prev.isLocal && currentTrackStartedFromWave && waveBatch.isNotBlank()) {
            viewModelScope.launch {
                api?.sendRotorFeedback(waveBatch, "skip", prev.id, prevPlayedSecs)
            }
        }

        localStore.recordPlay(track)
        _state.update {
            it.copy(
                currentTrack = track,
                positionMs = 0L,
                durationMs = track.durationMs,
                isBuffering = true,
                lyrics = emptyList(),
                lyricsLoading = !track.isLocal,
                historyTracks = localStore.loadHistory(),
                rewindStats = localStore.loadRewindStats(),
            )
        }
        MediaTransportBridge.currentTrack = track
        MediaTransportBridge.currentQueue = _state.value.queue
        MediaTransportBridge.currentQueueIndex = _state.value.queueIndex
        MediaTransportBridge.startedFromWave = currentTrackStartedFromWave
        MediaTransportBridge.waveBatchId = waveBatch
        ZvuWidgetProvider.updateAll(getApplication(), true)

        // Private local audio file — play directly from content:// URI!
        if (track.isLocal) {
            val controller = mediaController ?: return
            val label = "LOCAL"
            MediaTransportBridge.currentQualityLabel = label
            _state.update { it.copy(currentQualityLabel = label) }
            val md = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artists)
                .setAlbumTitle(track.album)
                .build()
            val item = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(Uri.parse(track.localUri))
                .setMediaMetadata(md)
                .build()
            controller.setMediaItem(item)
            controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
            controller.prepare()
            controller.play()
            return
        }

        val client = api ?: return
        lyricsJob = viewModelScope.launch {
            val lines = client.getLyrics(track.id, track.artists, track.title)
            if (_state.value.currentTrack?.id == track.id) {
                _state.update { it.copy(lyrics = lines, lyricsLoading = false) }
            }
        }

        playTrackJob = viewModelScope.launch {
            client.getStreamUrl(track.id, _state.value.audioQuality)
                .onSuccess { (url, label) ->
                    if (_state.value.currentTrack?.id != track.id) return@onSuccess
                    MediaTransportBridge.currentQualityLabel = label
                    _state.update { it.copy(currentQualityLabel = label) }
                    val controller = mediaController ?: return@onSuccess
                    val md = MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artists)
                        .setAlbumTitle(track.album)
                        .apply { track.coverUrlLarge?.let { setArtworkUri(Uri.parse(it)) } }
                        .build()
                    val item = MediaItem.Builder()
                        .setMediaId(track.id)
                        .setUri(url)
                        .setMediaMetadata(md)
                        .build()
                    controller.setMediaItem(item)
                    controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
                    controller.prepare()
                    controller.play()

                    if (currentTrackStartedFromWave && waveBatch.isNotBlank()) {
                        client.sendRotorFeedback(waveBatch, "trackStarted", track.id, 0.0)
                    }
                    val s = _state.value
                    if (currentTrackStartedFromWave && s.queue.size - s.queueIndex <= 3) {
                        loadMyWave(reset = false)
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(isBuffering = false, statusMessage = "Playback error: ${err.message}") }
                }
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun seekTo(ms: Long) {
        val controller = mediaController ?: return
        val target = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        pendingSeekTargetMs = target
        pendingSeekUntilMs = System.currentTimeMillis() + 1800L
        autoAdvancedFadeIn = false
        controller.volume = 1f
        controller.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun playNext(isAutoAdvance: Boolean = false) {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val curId = s.currentTrack?.id ?: s.queue.getOrNull(s.queueIndex)?.id

        // 1. If user stepped back with Previous, Next replays the exact track they came from!
        var nextIdx = -1
        while (playForwardStack.isNotEmpty() && nextIdx < 0) {
            val fwdId = playForwardStack.removeLast()
            if (fwdId == curId) continue
            val idx = s.queue.indexOfFirst { it.id == fwdId }
            if (idx >= 0) nextIdx = idx
        }

        // 2. Otherwise pick next track deterministically
        if (nextIdx < 0) {
            if (s.shuffle && s.queue.size > 1) {
                // Keep only valid queued IDs inside bag and avoid immediate repeat
                while (shuffleBag.isNotEmpty() && nextIdx < 0) {
                    val bagId = shuffleBag.removeFirst()
                    if (bagId == curId) continue
                    val idx = s.queue.indexOfFirst { it.id == bagId }
                    if (idx >= 0) nextIdx = idx
                }
                if (nextIdx < 0) {
                    refillShuffleBag(s.queue, curId)
                    while (shuffleBag.isNotEmpty() && nextIdx < 0) {
                        val bagId = shuffleBag.removeFirst()
                        val idx = s.queue.indexOfFirst { it.id == bagId }
                        if (idx >= 0) nextIdx = idx
                    }
                }
            } else {
                val candidate = s.queueIndex + 1
                nextIdx = when {
                    candidate < s.queue.size -> candidate
                    s.repeatMode == RepeatMode.ALL -> 0
                    else -> return
                }
            }
        }

        if (nextIdx !in s.queue.indices) return
        if (curId != null) pushHistory(playBackStack, curId)
        _state.update { it.copy(queueIndex = nextIdx, slideDirection = 1) }
        playTrackInternal(s.queue[nextIdx], isAutoAdvance = isAutoAdvance)
    }

    fun playPrevious() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (s.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        val curId = s.currentTrack?.id ?: s.queue.getOrNull(s.queueIndex)?.id

        // 1. Pop the EXACT previously played track from backStack (even in Shuffle mode!)
        var prevIdx = -1
        while (playBackStack.isNotEmpty() && prevIdx < 0) {
            val prevId = playBackStack.removeLast()
            if (prevId == curId) continue
            val idx = s.queue.indexOfFirst { it.id == prevId }
            if (idx >= 0) prevIdx = idx
        }

        // 2. Fallback to sequential previous when history is empty
        if (prevIdx < 0) {
            if (s.queueIndex > 0) {
                prevIdx = s.queueIndex - 1
            } else {
                seekTo(0L)
                return
            }
        }

        if (curId != null) pushHistory(playForwardStack, curId)
        _state.update { it.copy(queueIndex = prevIdx, slideDirection = -1) }
        playTrackInternal(s.queue[prevIdx])
    }

    private fun onTrackEnded() {
        val s = _state.value
        val finished = s.currentTrack
        if (finished != null && !finished.isLocal && currentTrackStartedFromWave && s.waveBatchId.isNotBlank()) {
            viewModelScope.launch {
                api?.sendRotorFeedback(s.waveBatchId, "trackFinished", finished.id, s.durationMs / 1000.0)
            }
        }
        if (s.repeatMode == RepeatMode.ONE && finished != null) {
            seekTo(0L)
            mediaController?.play()
        } else {
            playNext(isAutoAdvance = true)
        }
    }

    fun toggleLike(track: Track) {
        val newLiked = !track.liked
        if (track.isLocal) {
            localStore.setLocalTrackLiked(track.id, newLiked)
            _state.update { s ->
                s.copy(
                    localTracks = localStore.loadLocalTracks(),
                    currentTrack = if (s.currentTrack?.id == track.id) s.currentTrack.copy(liked = newLiked) else s.currentTrack,
                    statusMessage = if (newLiked) "Liked" else "Removed from Liked",
                )
            }
            return
        }
        val client = api ?: return
        viewModelScope.launch {
            client.likeTrack(track.id, newLiked)
                .onSuccess {
                    _state.update { s ->
                        val updatedIds = if (newLiked) s.likedIds + track.id else s.likedIds - track.id
                        val updatedLiked = if (newLiked) {
                            (listOf(track.copy(liked = true)) + s.likedTracks).distinctBy { it.id }
                        } else {
                            s.likedTracks.filterNot { it.id == track.id }
                        }
                        s.copy(
                            likedIds = updatedIds,
                            likedTracks = updatedLiked,
                            waveTracks = s.waveTracks.map { if (it.id == track.id) it.copy(liked = newLiked) else it },
                            playlistTracks = s.playlistTracks.map { if (it.id == track.id) it.copy(liked = newLiked) else it },
                            queue = s.queue.map { if (it.id == track.id) it.copy(liked = newLiked) else it },
                            currentTrack = if (s.currentTrack?.id == track.id) s.currentTrack.copy(liked = newLiked) else s.currentTrack,
                            statusMessage = if (newLiked) "Liked" else "Removed from Liked",
                        )
                    }
                }
                .onFailure { err -> _state.update { it.copy(statusMessage = "Like failed: ${err.message}") } }
        }
    }

    // --- Audio controls ---
    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        prefs.playbackSpeed = clamped
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setCrossfadeSecs(secs: Int) {
        val clamped = secs.coerceIn(0, 12)
        prefs.crossfadeSecs = clamped
        _state.update { it.copy(crossfadeSecs = clamped) }
    }

    fun setNormalizeAudio(enabled: Boolean) {
        prefs.normalizeAudio = enabled
        AudioFxController.applyNormalize(enabled)
        _state.update { it.copy(normalizeAudio = enabled) }
    }

    fun setEqPreset(preset: EqPreset) {
        if (preset == EqPreset.CUSTOM) return
        prefs.eqPreset = preset
        prefs.eqBands = preset.bands
        AudioFxController.applyBands(preset.bands)
        _state.update { it.copy(eqPreset = preset, eqBands = preset.bands) }
    }

    fun setEqBand(index: Int, value: Int) {
        val bands = _state.value.eqBands.toMutableList()
        if (index !in bands.indices) return
        val clamped = value.coerceIn(-6, 6)
        if (bands[index] == clamped) return
        bands[index] = clamped
        val matched = EqPreset.matchBands(bands)
        prefs.eqPreset = matched
        prefs.eqBands = bands
        AudioFxController.applyBands(bands)
        _state.update { it.copy(eqPreset = matched, eqBands = bands) }
    }

    fun setBassBoost(strength: Int) {
        val v = strength.coerceIn(0, 1000)
        prefs.bassBoost = v
        AudioFxController.applyBassBoost(v)
        _state.update { it.copy(bassBoost = v) }
    }

    fun setVirtualizer(strength: Int) {
        val v = strength.coerceIn(0, 1000)
        prefs.virtualizer = v
        AudioFxController.applyVirtualizer(v)
        _state.update { it.copy(virtualizer = v) }
    }

    fun setPreampMb(gainMb: Int) {
        val v = gainMb.coerceIn(0, 800)
        prefs.preampMb = v
        AudioFxController.applyPreampMb(v)
        _state.update { it.copy(preampMb = v) }
    }

    fun resetAudioFx() {
        setEqPreset(EqPreset.FLAT)
        setBassBoost(0)
        setVirtualizer(0)
        setPreampMb(0)
    }

    fun shareTrackCard(track: Track, isLyricsMode: Boolean = false) {
        val ctx = getApplication<Application>()
        val s = _state.value
        val showLyricsMode = isLyricsMode && s.lyrics.isNotEmpty()
        var activeIdx = -1
        if (showLyricsMode) {
            for (i in s.lyrics.indices) {
                val t = s.lyrics[i].timeMs ?: continue
                if (t <= s.positionMs + 300L) activeIdx = i else break
            }
        }
        val activeLyric = if (showLyricsMode && activeIdx in s.lyrics.indices) s.lyrics[activeIdx].text else null
        val prevLyric = if (showLyricsMode && (activeIdx - 1) in s.lyrics.indices) s.lyrics[activeIdx - 1].text else null
        val nextLyric = if (showLyricsMode && (activeIdx + 1) in s.lyrics.indices) s.lyrics[activeIdx + 1].text else null
        val progFrac = if (s.durationMs > 0L) (s.positionMs.toFloat() / s.durationMs.toFloat()).coerceIn(0f, 1f) else 0.38f

        viewModelScope.launch {
            runCatching {
                ShareCardHelper.shareTrackCard(
                    context = ctx,
                    track = track,
                    qualityLabel = s.currentQualityLabel.ifBlank { s.audioQuality.shortLabel },
                    positionMs = s.positionMs,
                    progressFraction = progFrac,
                    lyricLine = activeLyric,
                    prevLyric = prevLyric,
                    nextLyric = nextLyric,
                )
            }.onFailure { err ->
                _state.update { it.copy(statusMessage = "Share failed: ${err.message}") }
            }
        }
    }

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepMinutesRemaining = 0, statusMessage = "Sleep timer off") }
            return
        }
        _state.update { it.copy(sleepMinutesRemaining = minutes, statusMessage = "Sleep timer: ${minutes}m") }
        sleepJob = viewModelScope.launch {
            var left = minutes
            while (left > 0) {
                delay(60_000L)
                left--
                _state.update { it.copy(sleepMinutesRemaining = left) }
            }
            mediaController?.pause()
            _state.update { it.copy(statusMessage = "Paused by sleep timer") }
        }
    }

    fun toggleShuffle() {
        val s = _state.value
        val nextShuffle = !s.shuffle
        playForwardStack.clear()
        if (nextShuffle) {
            refillShuffleBag(s.queue, s.currentTrack?.id)
        } else {
            shuffleBag.clear()
        }
        _state.update { it.copy(shuffle = nextShuffle) }
    }
    fun cycleRepeat() { _state.update { it.copy(repeatMode = it.repeatMode.next()) } }
    fun setTheme(mode: ThemeMode) { prefs.themeMode = mode; _state.update { it.copy(themeMode = mode) } }
    fun setAudioQuality(quality: AudioQuality) {
        prefs.audioQuality = quality
        _state.update { it.copy(audioQuality = quality, statusMessage = "Audio quality: ${quality.label}") }
    }
    fun setShowNowPlaying(show: Boolean) {
        if (!show) dev.zvu.music.data.CoverLoader.evictLarge()
        _state.update { it.copy(showNowPlaying = show) }
    }
    fun toggleLyricsInPlayer() { _state.update { it.copy(showLyricsInPlayer = !it.showLyricsInPlayer) } }
    fun toggleCavaInPlayer() { _state.update { it.copy(showCavaInPlayer = !it.showCavaInPlayer) } }
    fun cycleCavaMode() {
        val next = _state.value.cavaMode.next()
        prefs.visualizerMode = next
        _state.update { it.copy(cavaMode = next) }
    }
    fun setShowQueueSheet(show: Boolean) { _state.update { it.copy(showQueueSheet = show) } }
    fun setShowAudioSheet(show: Boolean) { _state.update { it.copy(showAudioSheet = show) } }
    fun setShowRewindSheet(show: Boolean) { _state.update { it.copy(showRewindSheet = show) } }
    fun clearStatus() { _state.update { it.copy(statusMessage = null) } }

    fun downloadTrack(track: Track) {
        if (track.isLocal) {
            _state.update { it.copy(statusMessage = "Already a local file") }
            return
        }
        val client = api ?: return
        if (track.id in _state.value.downloadingIds) return
        val quality = _state.value.audioQuality
        val context = getApplication<Application>()

        _state.update { it.copy(downloadingIds = it.downloadingIds + track.id) }
        viewModelScope.launch {
            val res = client.getStreamUrl(track.id, quality).mapCatching { (url, label) ->
                TrackDownloader.save(context, track, url, label).getOrThrow()
            }
            res.onSuccess { result ->
                val message = when (result) {
                    is DownloadResult.Saved -> "Saved to Music/zvu/${result.displayName}"
                    is DownloadResult.AlreadyExists -> "Already saved in Music/zvu/"
                }
                _state.update {
                    it.copy(
                        downloadingIds = it.downloadingIds - track.id,
                        downloadedIds = it.downloadedIds + track.id,
                        statusMessage = message,
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        downloadingIds = it.downloadingIds - track.id,
                        statusMessage = "Download failed: ${err.message}",
                    )
                }
            }
        }
    }

    override fun onCleared() {
        MediaTransportBridge.onNext = null
        MediaTransportBridge.onPrevious = null
        MediaTransportBridge.onPlayPause = null
        positionJob?.cancel()
        playTrackJob?.cancel()
        lyricsJob?.cancel()
        sleepJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        super.onCleared()
    }
}
