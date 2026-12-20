package dev.zvu.music.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.zvu.music.data.AppPreferences
import dev.zvu.music.data.AudioQuality
import dev.zvu.music.data.DownloadResult
import dev.zvu.music.data.LyricLine
import dev.zvu.music.data.Playlist
import dev.zvu.music.data.RepeatMode
import dev.zvu.music.data.ThemeMode
import dev.zvu.music.data.Track
import dev.zvu.music.data.TrackDownloader
import dev.zvu.music.data.VisualizerMode
import dev.zvu.music.data.YandexMusicClient
import dev.zvu.music.player.MediaTransportBridge
import dev.zvu.music.player.MusicPlaybackService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    WAVE("Wave"),
    LIKED("Liked"),
    PLAYLISTS("Playlists"),
    SEARCH("Search"),
    SETTINGS("Settings"),
}

data class ZvuUiState(
    val isAuthenticated: Boolean = false,
    val isConnecting: Boolean = false,
    val authError: String? = null,
    val userName: String = "",
    val activeTab: AppTab = AppTab.WAVE,
    val themeMode: ThemeMode = ThemeMode.ADAPTIVE,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val visualizerMode: VisualizerMode = VisualizerMode.BARS,
    val shuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    // Lists
    val waveTracks: List<Track> = emptyList(),
    val waveBatchId: String = "",
    val waveLoading: Boolean = false,
    val likedTracks: List<Track> = emptyList(),
    val likedIds: Set<String> = emptySet(),
    val likedLoading: Boolean = false,
    val playlists: List<Playlist> = emptyList(),
    val playlistsLoading: Boolean = false,
    val openPlaylist: Playlist? = null,
    val playlistTracks: List<Track> = emptyList(),
    val playlistTracksLoading: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<Track> = emptyList(),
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
    // Overlays / status
    val statusMessage: String? = null,
    val showNowPlaying: Boolean = false,
    val showLyricsInPlayer: Boolean = false,
    val showQueueSheet: Boolean = false,
)

class ZvuViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = AppPreferences(app)
    private var api: YandexMusicClient? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var playTrackJob: Job? = null
    private var lyricsJob: Job? = null
    private var waveFetchInFlight = false
    private var currentTrackStartedFromWave = false
    private var pendingSeekTargetMs: Long? = null
    private var pendingSeekUntilMs: Long = 0L

    private val _state = MutableStateFlow(
        ZvuUiState(
            themeMode = prefs.themeMode,
            audioQuality = prefs.audioQuality,
            visualizerMode = prefs.visualizerMode,
        ),
    )
    val state: StateFlow<ZvuUiState> = _state.asStateFlow()

    init {
        MediaTransportBridge.onNext = { playNext() }
        MediaTransportBridge.onPrevious = { playPrevious() }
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
                restoreRunningPlayback(controller)
                startPositionLoop()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * When the user swipes the app away from Recents while music keeps playing in
     * [MusicPlaybackService] and later reopens the app, seamlessly restore the UI state.
     */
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
        // Re-fetch lyrics when API is ready if user opens Now Playing
        val client = api
        if (client != null) {
            lyricsJob?.cancel()
            lyricsJob = viewModelScope.launch {
                val lines = client.getLyrics(restoredTrack.id, restoredTrack.artists, restoredTrack.title)
                if (_state.value.currentTrack?.id == restoredTrack.id) {
                    _state.update { it.copy(lyrics = lines, lyricsLoading = false) }
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update { it.copy(isBuffering = buffering) }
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
                            // Hold displayed position while streamed MP3 buffers to new offset
                            pending
                        }
                    } else {
                        pendingSeekTargetMs = null
                        rawPos
                    }
                    _state.update {
                        if (it.positionMs != pos || it.durationMs != dur) {
                            it.copy(positionMs = pos, durationMs = dur)
                        } else {
                            it
                        }
                    }
                }
                delay(200L)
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
                }
                .onFailure { err ->
                    if (isAutoLogin) {
                        prefs.clearToken()
                    }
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
        MediaTransportBridge.clear()
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _state.update {
            ZvuUiState(
                themeMode = it.themeMode,
                audioQuality = it.audioQuality,
                visualizerMode = it.visualizerMode,
            )
        }
    }

    fun setTab(tab: AppTab) {
        _state.update { it.copy(activeTab = tab) }
        if (tab == AppTab.WAVE && _state.value.waveTracks.isEmpty()) {
            loadMyWave(reset = true)
        } else if (tab == AppTab.LIKED && _state.value.likedTracks.isEmpty()) {
            loadLikedTracks()
        } else if (tab == AppTab.PLAYLISTS && _state.value.playlists.isEmpty()) {
            loadPlaylists()
        }
    }

    fun loadMyWave(reset: Boolean = false) {
        val client = api ?: return
        if (waveFetchInFlight) return
        waveFetchInFlight = true
        viewModelScope.launch {
            _state.update { it.copy(waveLoading = true) }
            val lastTrackId = if (reset) null else _state.value.waveTracks.lastOrNull()?.id
            client.getMyWave(lastTrackId)
                .onSuccess { batch ->
                    val likedIds = _state.value.likedIds
                    val tagged = batch.tracks.map { t ->
                        t.copy(liked = t.liked || t.id in likedIds)
                    }
                    _state.update { s ->
                        val updatedWave = if (reset) tagged else (s.waveTracks + tagged).distinctBy { it.id }
                        // Also extend active queue if user is listening to My Wave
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
                    _state.update {
                        it.copy(
                            waveLoading = false,
                            statusMessage = "My Wave: ${err.message}",
                        )
                    }
                }
            waveFetchInFlight = false
        }
    }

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
                            currentTrack = s.currentTrack?.copy(liked = s.currentTrack.id in ids),
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            likedLoading = false,
                            statusMessage = "Liked: ${err.message}",
                        )
                    }
                }
        }
    }

    fun loadPlaylists() {
        val client = api ?: return
        viewModelScope.launch {
            _state.update { it.copy(playlistsLoading = true) }
            client.getPlaylists()
                .onSuccess { list ->
                    _state.update { it.copy(playlists = list, playlistsLoading = false) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            playlistsLoading = false,
                            statusMessage = "Playlists: ${err.message}",
                        )
                    }
                }
        }
    }

    fun openPlaylist(playlist: Playlist) {
        val client = api ?: return
        _state.update {
            it.copy(
                openPlaylist = playlist,
                playlistTracks = emptyList(),
                playlistTracksLoading = true,
            )
        }
        viewModelScope.launch {
            client.getPlaylistTracks(playlist.ownerUid, playlist.kind)
                .onSuccess { tracks ->
                    val likedIds = _state.value.likedIds
                    _state.update {
                        it.copy(
                            playlistTracks = tracks.map { t -> t.copy(liked = t.id in likedIds) },
                            playlistTracksLoading = false,
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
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

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun submitSearch() {
        val client = api ?: return
        val q = _state.value.searchQuery.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(searchLoading = true) }
            client.search(q)
                .onSuccess { tracks ->
                    val likedIds = _state.value.likedIds
                    _state.update {
                        it.copy(
                            searchResults = tracks.map { t -> t.copy(liked = t.id in likedIds) },
                            searchLoading = false,
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            searchLoading = false,
                            statusMessage = "Search: ${err.message}",
                        )
                    }
                }
        }
    }

    fun playFromList(tracks: List<Track>, index: Int, fromWave: Boolean = false) {
        if (tracks.isEmpty() || index !in tracks.indices) return
        currentTrackStartedFromWave = fromWave
        _state.update {
            it.copy(
                queue = tracks,
                queueIndex = index,
            )
        }
        playTrackInternal(tracks[index])
    }

    fun shufflePlayList(tracks: List<Track>, fromWave: Boolean = false) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        currentTrackStartedFromWave = fromWave
        _state.update {
            it.copy(
                queue = shuffled,
                queueIndex = 0,
                shuffle = true,
            )
        }
        playTrackInternal(shuffled.first())
    }

    fun addToQueue(track: Track) {
        _state.update { s ->
            val updated = s.queue + track
            s.copy(
                queue = updated,
                statusMessage = "Added to queue: ${track.title}",
            )
        }
    }

    private fun playTrackInternal(track: Track) {
        val client = api ?: return
        playTrackJob?.cancel()
        lyricsJob?.cancel()

        val prev = _state.value.currentTrack
        val prevPlayedSecs = _state.value.positionMs / 1000.0
        val waveBatch = _state.value.waveBatchId
        if (prev != null && currentTrackStartedFromWave && waveBatch.isNotBlank()) {
            viewModelScope.launch {
                client.sendRotorFeedback(waveBatch, "skip", prev.id, prevPlayedSecs)
            }
        }

        _state.update {
            it.copy(
                currentTrack = track,
                positionMs = 0L,
                durationMs = track.durationMs,
                isBuffering = true,
                lyrics = emptyList(),
                lyricsLoading = true,
            )
        }
        // Keep service bridge in sync so reopening after swipe-from-Recents restores everything
        MediaTransportBridge.currentTrack = track
        MediaTransportBridge.currentQueue = _state.value.queue
        MediaTransportBridge.currentQueueIndex = _state.value.queueIndex
        MediaTransportBridge.startedFromWave = currentTrackStartedFromWave
        MediaTransportBridge.waveBatchId = waveBatch

        // Fetch lyrics in parallel
        lyricsJob = viewModelScope.launch {
            val lines = client.getLyrics(track.id, track.artists, track.title)
            if (_state.value.currentTrack?.id == track.id) {
                _state.update { it.copy(lyrics = lines, lyricsLoading = false) }
            }
        }

        // Resolve stream URL and start ExoPlayer streaming
        playTrackJob = viewModelScope.launch {
            val quality = _state.value.audioQuality
            client.getStreamUrl(track.id, quality)
                .onSuccess { (url, label) ->
                    if (_state.value.currentTrack?.id != track.id) return@onSuccess
                    MediaTransportBridge.currentQualityLabel = label
                    _state.update { it.copy(currentQualityLabel = label) }
                    val controller = mediaController ?: return@onSuccess
                    val metadata = MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artists)
                        .setAlbumTitle(track.album)
                        .apply {
                            track.coverUrlLarge?.let { setArtworkUri(Uri.parse(it)) }
                        }
                        .build()
                    val item = MediaItem.Builder()
                        .setMediaId(track.id)
                        .setUri(url)
                        .setMediaMetadata(metadata)
                        .build()
                    controller.setMediaItem(item)
                    controller.prepare()
                    controller.play()

                    if (currentTrackStartedFromWave && waveBatch.isNotBlank()) {
                        client.sendRotorFeedback(waveBatch, "trackStarted", track.id, 0.0)
                    }

                    // Prefetch next My Wave batch when nearing the end
                    val s = _state.value
                    if (currentTrackStartedFromWave && s.queue.size - s.queueIndex <= 3) {
                        loadMyWave(reset = false)
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            statusMessage = "Playback error: ${err.message}",
                        )
                    }
                }
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun seekTo(ms: Long) {
        val controller = mediaController ?: return
        val target = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        pendingSeekTargetMs = target
        pendingSeekUntilMs = System.currentTimeMillis() + 1800L
        controller.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun playNext() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val nextIdx = if (s.shuffle && s.queue.size > 1) {
            val candidates = s.queue.indices.filter { it != s.queueIndex }
            candidates.random()
        } else {
            val candidate = s.queueIndex + 1
            when {
                candidate < s.queue.size -> candidate
                s.repeatMode == RepeatMode.ALL -> 0
                else -> return
            }
        }
        _state.update { it.copy(queueIndex = nextIdx) }
        playTrackInternal(s.queue[nextIdx])
    }

    fun playPrevious() {
        val s = _state.value
        if (s.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        if (s.queue.isEmpty() || s.queueIndex <= 0) {
            seekTo(0L)
            return
        }
        val prevIdx = s.queueIndex - 1
        _state.update { it.copy(queueIndex = prevIdx) }
        playTrackInternal(s.queue[prevIdx])
    }

    private fun onTrackEnded() {
        val s = _state.value
        val finished = s.currentTrack
        if (finished != null && currentTrackStartedFromWave && s.waveBatchId.isNotBlank()) {
            val played = s.durationMs / 1000.0
            viewModelScope.launch {
                api?.sendRotorFeedback(s.waveBatchId, "trackFinished", finished.id, played)
            }
        }
        if (s.repeatMode == RepeatMode.ONE && finished != null) {
            seekTo(0L)
            mediaController?.play()
        } else {
            playNext()
        }
    }

    fun toggleLike(track: Track) {
        val client = api ?: return
        val newLiked = !track.liked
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
                            searchResults = s.searchResults.map { if (it.id == track.id) it.copy(liked = newLiked) else it },
                            queue = s.queue.map { if (it.id == track.id) it.copy(liked = newLiked) else it },
                            currentTrack = if (s.currentTrack?.id == track.id) s.currentTrack.copy(liked = newLiked) else s.currentTrack,
                            statusMessage = if (newLiked) "Liked" else "Removed from Liked",
                        )
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(statusMessage = "Like failed: ${err.message}") }
                }
        }
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffle = !it.shuffle) }
    }

    fun cycleRepeat() {
        _state.update { it.copy(repeatMode = it.repeatMode.next()) }
    }

    fun cycleTheme() {
        val next = _state.value.themeMode.next()
        prefs.themeMode = next
        _state.update { it.copy(themeMode = next) }
    }

    fun setTheme(mode: ThemeMode) {
        prefs.themeMode = mode
        _state.update { it.copy(themeMode = mode) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        prefs.audioQuality = quality
        _state.update {
            it.copy(
                audioQuality = quality,
                statusMessage = "Audio quality: ${quality.label}",
            )
        }
    }

    fun cycleVisualizerMode() {
        val next = _state.value.visualizerMode.next()
        prefs.visualizerMode = next
        _state.update { it.copy(visualizerMode = next) }
    }

    fun setShowNowPlaying(show: Boolean) {
        _state.update { it.copy(showNowPlaying = show) }
    }

    fun toggleLyricsInPlayer() {
        _state.update { it.copy(showLyricsInPlayer = !it.showLyricsInPlayer) }
    }

    fun setShowQueueSheet(show: Boolean) {
        _state.update { it.copy(showQueueSheet = show) }
    }

    fun downloadTrack(track: Track) {
        val client = api ?: return
        if (track.id in _state.value.downloadingIds) return
        val quality = _state.value.audioQuality
        val context = getApplication<Application>()

        _state.update { it.copy(downloadingIds = it.downloadingIds + track.id) }
        viewModelScope.launch {
            val streamRes = client.getStreamUrl(track.id, quality)
            val saveRes = streamRes.mapCatching { (url, label) ->
                TrackDownloader.save(context, track, url, label).getOrThrow()
            }
            saveRes
                .onSuccess { result ->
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
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            downloadingIds = it.downloadingIds - track.id,
                            statusMessage = "Download failed: ${err.message}",
                        )
                    }
                }
        }
    }

    fun clearStatus() {
        _state.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        MediaTransportBridge.onNext = null
        MediaTransportBridge.onPrevious = null
        positionJob?.cancel()
        playTrackJob?.cancel()
        lyricsJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        super.onCleared()
    }
}
