package dev.zvu.music.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.zvu.music.data.AudioQuality
import dev.zvu.music.data.CoverLoader
import dev.zvu.music.data.DailyMix
import dev.zvu.music.data.DetailPage
import dev.zvu.music.data.EqPreset
import dev.zvu.music.data.HomeFeed
import dev.zvu.music.data.Playlist
import dev.zvu.music.data.RepeatMode
import dev.zvu.music.data.RewindStats
import dev.zvu.music.data.SearchCategory
import dev.zvu.music.data.SearchItem
import dev.zvu.music.data.ThemeMode
import dev.zvu.music.data.Track
import dev.zvu.music.data.WaveSettings
import dev.zvu.music.data.VisualizerMode
import dev.zvu.music.data.YandexMusicClient
import dev.zvu.music.share.ShareCardHelper
import dev.zvu.music.ui.components.CircularWaveVisualizer
import dev.zvu.music.ui.components.MiniSpectrum
import dev.zvu.music.ui.components.OrganicNavIcon
import dev.zvu.music.ui.components.OrganicPlayerIcon
import dev.zvu.music.ui.components.PlayerGlyph
import dev.zvu.music.ui.components.SpectrumVisualizer
import dev.zvu.music.ui.theme.DreamPearl
import dev.zvu.music.ui.theme.LocalDreamcore
import dev.zvu.music.ui.theme.ZvuTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZvuApp(viewModel: ZvuViewModel) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importLocalAudio(uri)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatus()
    }

    ZvuTheme(mode = state.themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (!state.isAuthenticated) {
                TokenSetupScreen(
                    isConnecting = state.isConnecting,
                    errorMessage = state.authError,
                    onConnect = { viewModel.connectWithToken(it) },
                )
            } else {
                BackHandler(enabled = state.showNowPlaying) { viewModel.setShowNowPlaying(false) }
                BackHandler(enabled = !state.showNowPlaying && state.detailPage != null) { viewModel.closeDetailPage() }
                BackHandler(
                    enabled = !state.showNowPlaying && state.detailPage == null && state.activeTab == AppTab.LIBRARY && state.openPlaylist != null,
                ) { viewModel.closePlaylist() }

                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            Column(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surface)
                                    .navigationBarsPadding(),
                            ) {
                                state.currentTrack?.let { track ->
                                    MiniPlayer(
                                        track = track,
                                        slideDirection = state.slideDirection,
                                        isPlaying = state.isPlaying,
                                        isBuffering = state.isBuffering,
                                        positionMs = state.positionMs,
                                        durationMs = state.durationMs,
                                        onClick = { viewModel.setShowNowPlaying(true) },
                                        onPlayPause = { viewModel.togglePlayPause() },
                                        onNext = { viewModel.playNext() },
                                        onPrev = { viewModel.playPrevious() },
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    thickness = 0.5.dp,
                                )
                                // Updated Set C organic bottom nav applied to ALL themes (Pearl Mist glow ONLY in Dreamcore!)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceAround,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OrganicNavIcon(AppTab.WAVE, state.activeTab, viewModel::setTab)
                                    OrganicNavIcon(AppTab.HOME, state.activeTab, viewModel::setTab)
                                    OrganicNavIcon(AppTab.LIBRARY, state.activeTab, viewModel::setTab)
                                    OrganicNavIcon(AppTab.SEARCH, state.activeTab, viewModel::setTab)
                                    OrganicNavIcon(AppTab.SETTINGS, state.activeTab, viewModel::setTab)
                                }
                            }
                        },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            val activeDetail = state.detailPage
                            if (activeDetail != null) {
                                DetailPageScreen(
                                    page = activeDetail,
                                    currentTrackId = state.currentTrack?.id,
                                    isPlaying = state.isPlaying,
                                    onBack = viewModel::closeDetailPage,
                                    onShufflePlay = { viewModel.shufflePlayList(activeDetail.tracks) },
                                    onTrackClick = { idx -> viewModel.playFromList(activeDetail.tracks, idx) },
                                    onLike = viewModel::toggleLike,
                                    onAddToQueue = viewModel::addToQueue,
                                )
                            } else {
                            // Smooth GPU-only crossfade between tabs (~0 extra RAM)
                            Crossfade(
                                targetState = state.activeTab,
                                animationSpec = tween(durationMillis = 180),
                                label = "tabCrossfade",
                            ) { tab ->
                                when (tab) {
                                    AppTab.WAVE -> WaveScreen(
                                        tracks = state.waveTracks,
                                        loading = state.waveLoading,
                                        settings = state.waveSettings,
                                        currentTrack = state.currentTrack,
                                        isPlaying = state.isPlaying,
                                        isBuffering = state.isBuffering,
                                        onUpdateSettings = viewModel::updateWaveSettings,
                                        onHeroPlayPause = {
                                            if (state.currentTrack != null && state.waveTracks.any { it.id == state.currentTrack?.id }) {
                                                viewModel.togglePlayPause()
                                            } else if (state.waveTracks.isNotEmpty()) {
                                                viewModel.playFromList(state.waveTracks, 0, fromWave = true)
                                            } else {
                                                viewModel.loadMyWave(reset = true)
                                            }
                                        },
                                        onRefresh = { viewModel.loadMyWave(reset = true) },
                                        onShufflePlay = { viewModel.shufflePlayList(state.waveTracks, fromWave = true) },
                                        onTrackClick = { idx -> viewModel.playFromList(state.waveTracks, idx, fromWave = true) },
                                        onLike = viewModel::toggleLike,
                                        onDislike = viewModel::dislikeTrack,
                                        onAddToQueue = viewModel::addToQueue,
                                    )

                                    AppTab.HOME -> HomeScreen(
                                        feed = state.homeFeed,
                                        loading = state.homeLoading,
                                        currentTrackId = state.currentTrack?.id,
                                        isPlaying = state.isPlaying,
                                        onRefresh = viewModel::loadHomeFeed,
                                        onMixClick = viewModel::openDailyMix,
                                        onPlayTrack = { list, idx -> viewModel.playFromList(list, idx) },
                                        onLike = viewModel::toggleLike,
                                        onAddToQueue = viewModel::addToQueue,
                                    )

                                    AppTab.LIBRARY -> LibraryScreen(
                                        state = state,
                                        onSubTab = viewModel::setLibrarySubTab,
                                        onRefreshLiked = viewModel::loadLikedTracks,
                                        onRefreshPlaylists = viewModel::loadPlaylists,
                                        onCreatePlaylist = viewModel::createPlaylist,
                                        onRenamePlaylist = viewModel::renamePlaylist,
                                        onDeletePlaylist = viewModel::deletePlaylist,
                                        onOpenPlaylist = viewModel::openPlaylist,
                                        onClosePlaylist = viewModel::closePlaylist,
                                        onPlayFromList = { list, idx -> viewModel.playFromList(list, idx) },
                                        onShufflePlay = { list -> viewModel.shufflePlayList(list) },
                                        onLike = viewModel::toggleLike,
                                        onAddToQueue = viewModel::addToQueue,
                                        onAddToPlaylist = viewModel::openAddToPlaylist,
                                        onImportLocal = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                        onRemoveLocal = viewModel::removeLocalTrack,
                                        onClearHistory = viewModel::clearHistory,
                                        onOpenRewind = { viewModel.setShowRewindSheet(true) },
                                    )

                                    AppTab.SEARCH -> SearchScreen(
                                        query = state.searchQuery,
                                        category = state.searchCategory,
                                        items = state.searchItems,
                                        loading = state.searchLoading,
                                        currentTrackId = state.currentTrack?.id,
                                        isPlaying = state.isPlaying,
                                        onQueryChange = viewModel::updateSearchQuery,
                                        onCategoryChange = viewModel::setSearchCategory,
                                        onSubmit = viewModel::submitSearch,
                                        onItemClick = { item ->
                                            when {
                                                item.track != null -> {
                                                    val tracks = state.searchItems.mapNotNull { it.track }
                                                    val idx = tracks.indexOfFirst { it.id == item.track.id }.coerceAtLeast(0)
                                                    viewModel.playFromList(tracks, idx)
                                                }
                                                item.category == SearchCategory.ARTIST -> {
                                                    viewModel.openArtist(item.id, item.title, item.coverUrl)
                                                }
                                                item.category == SearchCategory.ALBUM -> {
                                                    viewModel.openAlbum(item.id, item.title, item.subtitle, item.coverUrl)
                                                }
                                                item.playlist != null -> {
                                                    viewModel.setTab(AppTab.LIBRARY)
                                                    viewModel.setLibrarySubTab(LibrarySubTab.PLAYLISTS)
                                                    viewModel.openPlaylist(item.playlist)
                                                }
                                            }
                                        },
                                        onLike = viewModel::toggleLike,
                                        onAddToQueue = viewModel::addToQueue,
                                    )

                                    AppTab.SETTINGS -> SettingsScreen(
                                        userName = state.userName,
                                        themeMode = state.themeMode,
                                        audioQuality = state.audioQuality,
                                        crossfadeSecs = state.crossfadeSecs,
                                        normalizeAudio = state.normalizeAudio,
                                        eqPreset = state.eqPreset,
                                        sleepMinutes = state.sleepMinutesRemaining,
                                        onSelectTheme = viewModel::setTheme,
                                        onSelectQuality = viewModel::setAudioQuality,
                                        onCrossfadeChange = viewModel::setCrossfadeSecs,
                                        onNormalizeChange = viewModel::setNormalizeAudio,
                                        onOpenAudioSheet = { viewModel.setShowAudioSheet(true) },
                                        onOpenRewind = { viewModel.setShowRewindSheet(true) },
                                        onSignOut = viewModel::signOut,
                                    )
                                }
                            }
                            }
                        }
                    }

                    // Full-screen Now Playing overlay
                    AnimatedVisibility(
                        visible = state.showNowPlaying && state.currentTrack != null,
                        enter = slideInVertically { it },
                        exit = slideOutVertically { it },
                    ) {
                        state.currentTrack?.let { track ->
                            NowPlayingOverlay(
                                track = track,
                                slideDirection = state.slideDirection,
                                qualityLabel = state.currentQualityLabel.ifBlank { state.audioQuality.shortLabel },
                                speed = state.playbackSpeed,
                                sleepMinutes = state.sleepMinutesRemaining,
                                isPlaying = state.isPlaying,
                                isBuffering = state.isBuffering,
                                positionMs = state.positionMs,
                                durationMs = state.durationMs,
                                shuffle = state.shuffle,
                                repeatMode = state.repeatMode,
                                showLyrics = state.showLyricsInPlayer,
                                bgCavaActive = state.showCavaInPlayer,
                                cavaMode = state.cavaMode,
                                lyrics = state.lyrics,
                                lyricsLoading = state.lyricsLoading,
                                isDownloading = track.id in state.downloadingIds,
                                isDownloaded = track.id in state.downloadedIds,
                                onDismiss = { viewModel.setShowNowPlaying(false) },
                                onPlayPause = viewModel::togglePlayPause,
                                onPrev = viewModel::playPrevious,
                                onNext = viewModel::playNext,
                                onSeek = viewModel::seekTo,
                                onToggleLike = { viewModel.toggleLike(track) },
                                onDislike = { viewModel.dislikeTrack(track) },
                                onToggleShuffle = viewModel::toggleShuffle,
                                onCycleRepeat = viewModel::cycleRepeat,
                                onToggleLyrics = viewModel::toggleLyricsInPlayer,
                                onToggleCava = viewModel::toggleCavaInPlayer,
                                onCycleCavaMode = viewModel::cycleCavaMode,
                                onDownload = { viewModel.downloadTrack(track) },
                                onShare = { lyricsOpen -> viewModel.shareTrackCard(track, lyricsOpen) },
                                onOpenAudio = { viewModel.setShowAudioSheet(true) },
                                onOpenQueue = { viewModel.setShowQueueSheet(true) },
                                onOpenArtist = { if (!track.isLocal) viewModel.openArtistByName(track.artists) },
                            )
                        }
                    }

                    if (state.showQueueSheet) {
                        val queueSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
                        ModalBottomSheet(
                            onDismissRequest = { viewModel.setShowQueueSheet(false) },
                            sheetState = queueSheetState,
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            QueueSheetContent(
                                queue = state.queue,
                                currentIndex = state.queueIndex,
                                isPlaying = state.isPlaying,
                                onTrackClick = { idx ->
                                    viewModel.playFromList(state.queue, idx)
                                    viewModel.setShowQueueSheet(false)
                                },
                                onMoveUp = { idx -> viewModel.moveQueueItem(idx, -1) },
                                onMoveDown = { idx -> viewModel.moveQueueItem(idx, 1) },
                                onRemove = viewModel::removeQueueItem,
                            )
                        }
                    }

                    if (state.showAudioSheet) {
                        val audioSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                        ModalBottomSheet(
                            onDismissRequest = { viewModel.setShowAudioSheet(false) },
                            sheetState = audioSheetState,
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            AudioSheetContent(
                                speed = state.playbackSpeed,
                                sleepMinutes = state.sleepMinutesRemaining,
                                eqPreset = state.eqPreset,
                                eqBands = state.eqBands,
                                bassBoost = state.bassBoost,
                                virtualizer = state.virtualizer,
                                preampMb = state.preampMb,
                                onSpeedChange = viewModel::setPlaybackSpeed,
                                onSleepChange = viewModel::setSleepTimer,
                                onPresetChange = viewModel::setEqPreset,
                                onBandChange = viewModel::setEqBand,
                                onBassBoostChange = viewModel::setBassBoost,
                                onVirtualizerChange = viewModel::setVirtualizer,
                                onPreampChange = viewModel::setPreampMb,
                                onReset = viewModel::resetAudioFx,
                            )
                        }
                    }

                    if (state.showRewindSheet) {
                        ModalBottomSheet(
                            onDismissRequest = { viewModel.setShowRewindSheet(false) },
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            RewindSheetContent(stats = state.rewindStats)
                        }
                    }

                    state.addToPlaylistTrack?.let { tr ->
                        ModalBottomSheet(
                            onDismissRequest = viewModel::closeAddToPlaylist,
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            AddToPlaylistSheet(
                                track = tr,
                                playlists = state.playlists,
                                onSelect = { pl -> viewModel.addTrackToPlaylist(pl, tr) },
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun TokenSetupScreen(
    isConnecting: Boolean,
    errorMessage: String?,
    onConnect: (String) -> Unit,
) {
    val context = LocalContext.current
    var tokenInput by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "zvu",
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 32.sp),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Lightweight Yandex Music client",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Quick setup", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "1. Open Yandex OAuth in your browser.\n2. Approve access (requires Yandex Plus for full tracks).\n3. Copy the redirect URL and paste it below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
            )
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(YandexMusicClient.OAUTH_URL)))
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Yandex Login")
            }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("OAuth token or redirect URL") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                keyboard?.hide()
                if (tokenInput.isNotBlank() && !isConnecting) onConnect(tokenInput)
            }),
            colors = fieldColors(),
        )
        if (!errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                keyboard?.hide()
                onConnect(tokenInput)
            },
            enabled = tokenInput.isNotBlank() && !isConnecting,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            if (isConnecting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("Connect", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WaveScreen(
    tracks: List<Track>,
    loading: Boolean,
    settings: WaveSettings,
    currentTrack: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onUpdateSettings: (WaveSettings) -> Unit,
    onHeroPlayPause: () -> Unit,
    onRefresh: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onLike: (Track) -> Unit,
    onDislike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    var showFilters by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item {
            Column(modifier = Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("My Wave", style = MaterialTheme.typography.headlineSmall)
                        Text(settings.summary(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { showFilters = !showFilters }) {
                        OrganicPlayerIcon(
                            glyph = PlayerGlyph.EQ,
                            size = 18.dp,
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                            active = showFilters,
                            glowStrength = if (showFilters) 0.7f else 0.3f,
                        )
                    }
                    if (tracks.isNotEmpty()) {
                        IconButton(onClick = onShufflePlay) {
                            OrganicPlayerIcon(
                                glyph = PlayerGlyph.SHUFFLE,
                                size = 16.5.dp,
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                glowStrength = 0.3f,
                            )
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        OrganicPlayerIcon(
                            glyph = PlayerGlyph.REFRESH,
                            size = 17.dp,
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.82f),
                            glowStrength = 0.25f,
                        )
                    }
                }

                if (showFilters) {
                    val dreamFilters = LocalDreamcore.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                if (dreamFilters) Color(0xFF0A0C12).copy(alpha = 0.88f)
                                else MaterialTheme.colorScheme.surface,
                            )
                            .border(
                                0.6.dp,
                                if (dreamFilters) DreamPearl.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(22.dp),
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilterChipRow("Mood", listOf("Any", "Calm", "Energetic", "Sad", "Happy"), settings.mood) {
                            onUpdateSettings(settings.copy(mood = it))
                        }
                        FilterChipRow("Activity", listOf("Any", "Focus", "Workout", "Drive"), settings.activity) {
                            onUpdateSettings(settings.copy(activity = it))
                        }
                        FilterChipRow("Style", listOf("Default", "Discover", "Popular"), settings.diversity) {
                            onUpdateSettings(settings.copy(diversity = it))
                        }
                        FilterChipRow("Lang", listOf("Any", "uz", "ru", "en"), settings.language) {
                            onUpdateSettings(settings.copy(language = it))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        // Hero circular wave visualizer
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val dreamcore = LocalDreamcore.current
                Box(
                    modifier = Modifier
                        .size(if (dreamcore) 258.dp else 240.dp)
                        .then(
                            if (dreamcore) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onHeroPlayPause,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularWaveVisualizer(isPlaying = isPlaying, modifier = Modifier.fillMaxSize())
                    if (!dreamcore) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onHeroPlayPause,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isBuffering && currentTrack != null) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onBackground)
                            } else {
                                OrganicPlayerIcon(
                                    glyph = if (isPlaying) PlayerGlyph.PAUSE else PlayerGlyph.PLAY,
                                    size = 26.dp,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    } else if (isBuffering && currentTrack != null) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 1.8.dp, color = DreamPearl.copy(alpha = 0.7f))
                    }
                }
                Text(
                    text = currentTrack?.title ?: if (loading) "Loading your Wave..." else "Tap to start My Wave",
                    style = if (dreamcore && currentTrack != null) {
                        MaterialTheme.typography.titleMedium.copy(
                            shadow = Shadow(
                                color = DreamPearl.copy(alpha = 0.50f),
                                offset = Offset.Zero,
                                blurRadius = 14f,
                            ),
                        )
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
                currentTrack?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(it.artists, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 32.dp))
                }
            }
        }

        if (tracks.isNotEmpty()) {
            item {
                Text(
                    text = "Up next",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            itemsIndexed(tracks, key = { idx, t -> "${t.id}_wave_$idx" }) { idx, track ->
                TrackRow(
                    track = track,
                    isCurrent = track.id == currentTrack?.id,
                    isPlaying = isPlaying,
                    onClick = { onTrackClick(idx) },
                    onLike = { onLike(track) },
                    onDislike = { onDislike(track) },
                    onAddToQueue = { onAddToQueue(track) },
                )
            }
        } else if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            }
        }
    }
}

@Composable
private fun FilterChipRow(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val dreamcore = LocalDreamcore.current
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
            modifier = Modifier.width(50.dp),
        )
        options.forEach { opt ->
            val active = opt == selected
            val bg = when {
                active && dreamcore -> DreamPearl.copy(alpha = 0.18f)
                active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
            val border = when {
                active && dreamcore -> DreamPearl.copy(alpha = 0.44f)
                active -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .border(0.6.dp, border, RoundedCornerShape(999.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(opt) }
                    .padding(horizontal = 13.dp, vertical = 6.dp),
            ) {
                Text(
                    text = opt.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        letterSpacing = 0.06.sp,
                    ),
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    feed: HomeFeed,
    loading: Boolean,
    currentTrackId: String?,
    isPlaying: Boolean,
    onRefresh: () -> Unit,
    onMixClick: (DailyMix) -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Home", style = MaterialTheme.typography.headlineSmall)
                    Text("Mixes, new releases & charts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
            }
        }

        if (loading && feed.mixes.isEmpty() && feed.chart.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            }
        }

        if (feed.mixes.isNotEmpty()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(feed.mixes, key = { it.id }) { mix ->
                        Column(
                            modifier = Modifier
                                .width(148.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable { onMixClick(mix) }
                                .padding(14.dp),
                        ) {
                            Text("DAILY MIX", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(20.dp))
                            Text(mix.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }

        if (feed.newReleases.isNotEmpty()) {
            item {
                Text("New releases", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            itemsIndexed(feed.newReleases, key = { i, t -> "nr_${t.id}_$i" }) { idx, tr ->
                TrackRow(
                    track = tr,
                    isCurrent = tr.id == currentTrackId,
                    isPlaying = isPlaying,
                    onClick = { onPlayTrack(feed.newReleases, idx) },
                    onLike = { onLike(tr) },
                    onAddToQueue = { onAddToQueue(tr) },
                )
            }
        }

        if (feed.chart.isNotEmpty()) {
            item {
                Text("Chart", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp))
            }
            itemsIndexed(feed.chart, key = { i, t -> "ch_${t.id}_$i" }) { idx, tr ->
                TrackRow(
                    track = tr,
                    isCurrent = tr.id == currentTrackId,
                    isPlaying = isPlaying,
                    onClick = { onPlayTrack(feed.chart, idx) },
                    onLike = { onLike(tr) },
                    onAddToQueue = { onAddToQueue(tr) },
                )
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    state: ZvuUiState,
    onSubTab: (LibrarySubTab) -> Unit,
    onRefreshLiked: () -> Unit,
    onRefreshPlaylists: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Playlist, String) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onClosePlaylist: () -> Unit,
    onPlayFromList: (List<Track>, Int) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onImportLocal: () -> Unit,
    onRemoveLocal: (Track) -> Unit,
    onClearHistory: () -> Unit,
    onOpenRewind: () -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }

    if (showCreateDialog) {
        TextInputDialog(
            title = "New playlist",
            initial = "",
            confirmText = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            },
        )
    }

    renameTarget?.let { target ->
        TextInputDialog(
            title = "Rename playlist",
            initial = target.title,
            confirmText = "Save",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                onRenamePlaylist(target, name)
                renameTarget = null
            },
        )
    }

    val openPl = state.openPlaylist
    if (openPl != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClosePlaylist) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                Column(modifier = Modifier.weight(1f)) {
                    Text(openPl.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${state.playlistTracks.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { renameTarget = openPl }) { Icon(Icons.Rounded.Edit, contentDescription = "Rename") }
                IconButton(onClick = { onDeletePlaylist(openPl) }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete") }
                if (state.playlistTracks.isNotEmpty()) {
                    IconButton(onClick = { onShufflePlay(state.playlistTracks) }) { Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle") }
                }
            }
            if (state.playlistTracksLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp) }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    itemsIndexed(state.playlistTracks, key = { i, t -> "pl_${t.id}_$i" }) { idx, tr ->
                        TrackRow(
                            track = tr,
                            isCurrent = tr.id == state.currentTrack?.id,
                            isPlaying = state.isPlaying,
                            onClick = { onPlayFromList(state.playlistTracks, idx) },
                            onLike = { onLike(tr) },
                            onAddToQueue = { onAddToQueue(tr) },
                        )
                    }
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Library", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onOpenRewind, shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                Text("Rewind", style = MaterialTheme.typography.labelSmall)
            }
        }

        // Sub-tabs
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LibrarySubTab.entries.forEach { sub ->
                val selected = sub == state.librarySubTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background)
                        .clickable { onSubTab(sub) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = sub.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp, modifier = Modifier.padding(top = 6.dp))

        Crossfade(targetState = state.librarySubTab, animationSpec = tween(150), label = "libSub") { sub ->
            when (sub) {
                LibrarySubTab.LIKED -> {
                    val combined = remember(state.likedTracks, state.localTracks) {
                        state.likedTracks + state.localTracks.filter { it.liked }
                    }
                    if (state.likedLoading && combined.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp) }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                            item {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${combined.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onShufflePlay(combined) }) { Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle") }
                                    IconButton(onClick = onRefreshLiked) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
                                }
                            }
                            itemsIndexed(combined, key = { i, t -> "lk_${t.id}_$i" }) { idx, tr ->
                                TrackRow(
                                    track = tr,
                                    isCurrent = tr.id == state.currentTrack?.id,
                                    isPlaying = state.isPlaying,
                                    onClick = { onPlayFromList(combined, idx) },
                                    onLike = { onLike(tr) },
                                    onAddToQueue = { onAddToQueue(tr) },
                                )
                            }
                        }
                    }
                }

                LibrarySubTab.PLAYLISTS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${state.playlists.size} playlists", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                IconButton(onClick = onRefreshPlaylists) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
                                Button(
                                    onClick = { showCreateDialog = true },
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        items(state.playlists, key = { "${it.ownerUid}_${it.kind}" }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                    .clickable { onOpenPlaylist(pl) }
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${pl.trackCount} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                LibrarySubTab.HISTORY -> {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${state.historyTracks.size} recent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                if (state.historyTracks.isNotEmpty()) {
                                    TextButton(onClick = onClearHistory) { Text("Clear") }
                                }
                            }
                        }
                        itemsIndexed(state.historyTracks, key = { i, t -> "hs_${t.id}_$i" }) { idx, tr ->
                            TrackRow(
                                track = tr,
                                isCurrent = tr.id == state.currentTrack?.id,
                                isPlaying = state.isPlaying,
                                onClick = { onPlayFromList(state.historyTracks, idx) },
                                onLike = { onLike(tr) },
                                onAddToQueue = { onAddToQueue(tr) },
                            )
                        }
                    }
                }

                LibrarySubTab.LOCAL -> {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Private local import", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Import MP3/FLAC files not on Yandex. Visible only inside zvu — like them or add to any playlist.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(onClick = onImportLocal, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import audio file")
                                }
                            }
                        }
                        itemsIndexed(state.localTracks, key = { i, t -> "loc_${t.id}_$i" }) { idx, tr ->
                            TrackRow(
                                track = tr,
                                isCurrent = tr.id == state.currentTrack?.id,
                                isPlaying = state.isPlaying,
                                onClick = { onPlayFromList(state.localTracks, idx) },
                                onLike = { onLike(tr) },
                                onDislike = { onRemoveLocal(tr) },
                                onAddToQueue = { onAddToPlaylist(tr) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(
    query: String,
    category: SearchCategory,
    items: List<SearchItem>,
    loading: Boolean,
    currentTrackId: String?,
    isPlaying: Boolean,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (SearchCategory) -> Unit,
    onSubmit: () -> Unit,
    onItemClick: (SearchItem) -> Unit,
    onLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("Search", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); onSubmit() }),
                colors = fieldColors(),
            )
            Spacer(Modifier.height(10.dp))
            // Modern capsule segmented switcher (zero chunky bordered FilterChips!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SearchCategory.entries.forEach { cat ->
                    val active = cat == category
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onCategoryChange(cat) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp) }
        } else if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (query.isBlank()) "Search Yandex Music" else "No results", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(items, key = { i, it -> "${it.id}_$i" }) { _, item ->
                    val tr = item.track
                    if (tr != null) {
                        TrackRow(
                            track = tr,
                            isCurrent = tr.id == currentTrackId,
                            isPlaying = isPlaying,
                            onClick = { onItemClick(item) },
                            onLike = { onLike(tr) },
                            onAddToQueue = { onAddToQueue(tr) },
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onItemClick(item) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverArt(url = item.coverUrl, size = 46.dp, cornerRadius = 8.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    userName: String,
    themeMode: ThemeMode,
    audioQuality: AudioQuality,
    crossfadeSecs: Int,
    normalizeAudio: Boolean,
    eqPreset: EqPreset,
    sleepMinutes: Int,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectQuality: (AudioQuality) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onNormalizeChange: (Boolean) -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenRewind: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        // Account
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(userName.ifBlank { "Connected" }, style = MaterialTheme.typography.titleMedium)
                Text("zvu 0.2 • Private • No ads", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onSignOut) { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out") }
        }

        SettingSection("Theme") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ThemeMode.entries.forEach { m ->
                    val active = m == themeMode
                    val shortName = when (m) {
                        ThemeMode.ADAPTIVE -> "Auto"
                        ThemeMode.VANTABLACK -> "Black"
                        ThemeMode.DREAMCORE -> "Dream"
                        ThemeMode.WHITE -> "White"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelectTheme(m) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            shortName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        SettingSection("Audio quality") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                AudioQuality.entries.forEach { q ->
                    val active = q == audioQuality
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelectQuality(q) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            q.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Crossfade", style = MaterialTheme.typography.titleMedium)
                Text(if (crossfadeSecs == 0) "Off" else "${crossfadeSecs}s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MinimalSeekBar(
                value = crossfadeSecs / 12f,
                dragging = false,
                onValueChange = { onCrossfadeChange((it * 12f).toInt()) },
                onValueChangeFinished = {},
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Volume normalization", style = MaterialTheme.typography.titleMedium)
                    Text("Native LoudnessEnhancer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = normalizeAudio, onCheckedChange = onNormalizeChange)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenAudioSheet, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Text("EQ: ${eqPreset.label}")
            }
            OutlinedButton(onClick = onOpenAudioSheet, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Text(if (sleepMinutes > 0) "Timer: ${sleepMinutes}m" else "Sleep timer")
            }
        }

        OutlinedButton(onClick = onOpenRewind, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Text("Open zvu Rewind (local stats)")
        }

        // About / Developer & Bug Report links
        val ctx = LocalContext.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("About & Support", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Nurmuhammad-Xusanov/zvu")))
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("GitHub", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/nismo_xn")))
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Telegram (Bugs)", style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                text = "Developer: @Nurmuhammad-Xusanov • Open source (MIT)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
)

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.onBackground,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.onBackground,
    cursorColor = MaterialTheme.colorScheme.onBackground,
)

@Composable
private fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLike: () -> Unit,
    onAddToQueue: () -> Unit,
    onDislike: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f) else MaterialTheme.colorScheme.background)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            CoverArt(url = track.coverUrl, size = 46.dp, cornerRadius = 8.dp)
            if (isCurrent) {
                Box(
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) { MiniSpectrum(isPlaying = isPlaying, modifier = Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.isLocal) {
                    Text(
                        text = "LOCAL",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.border(0.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            Text(
                text = "${track.artists} • ${formatTime(track.durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onDislike != null) {
            IconButton(onClick = onDislike, modifier = Modifier.size(34.dp)) {
                OrganicPlayerIcon(
                    glyph = PlayerGlyph.DISLIKE,
                    size = 14.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
        }
        IconButton(onClick = onLike, modifier = Modifier.size(36.dp)) {
            OrganicPlayerIcon(
                glyph = if (track.liked) PlayerGlyph.LIKE_FILLED else PlayerGlyph.LIKE,
                size = 16.5.dp,
                tint = if (track.liked) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                active = track.liked,
                glowStrength = if (track.liked) 0.72f else 0f,
            )
        }
        IconButton(onClick = onAddToQueue, modifier = Modifier.size(36.dp)) {
            OrganicPlayerIcon(
                glyph = PlayerGlyph.QUEUE,
                size = 16.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun MiniPlayer(
    track: Track,
    slideDirection: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrev by rememberUpdatedState(onPrev)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        swipeOffset = (swipeOffset + dragAmount).coerceIn(-260f, 260f)
                    },
                    onDragEnd = {
                        if (swipeOffset < -110f) currentOnNext()
                        else if (swipeOffset > 110f) currentOnPrev()
                        swipeOffset = 0f
                    },
                    onDragCancel = { swipeOffset = 0f },
                )
            },
    ) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = MaterialTheme.colorScheme.onBackground,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = swipeOffset * 0.4f
                    alpha = 1f - (kotlin.math.abs(swipeOffset) / 520f).coerceIn(0f, 0.4f)
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = track,
                transitionSpec = {
                    val dir = if (slideDirection >= 0) 1 else -1
                    (slideInHorizontally(tween(220)) { w -> dir * (w / 3) } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(200)) { w -> -dir * (w / 3) } + fadeOut(tween(150)))
                },
                modifier = Modifier.weight(1f),
                label = "miniTrackSlide",
            ) { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverArt(url = t.coverUrl, size = 44.dp, cornerRadius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.artists, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (isBuffering) {
                CircularProgressIndicator(modifier = Modifier.padding(horizontal = 12.dp).size(18.dp), strokeWidth = 1.8.dp)
            } else {
                IconButton(onClick = onPlayPause) {
                    OrganicPlayerIcon(
                        glyph = if (isPlaying) PlayerGlyph.PAUSE else PlayerGlyph.PLAY,
                        size = 20.dp,
                        tint = MaterialTheme.colorScheme.onBackground,
                        glowStrength = 0.7f,
                    )
                }
            }
            IconButton(onClick = onNext) {
                OrganicPlayerIcon(
                    glyph = PlayerGlyph.NEXT,
                    size = 18.dp,
                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                    glowStrength = 0.3f,
                )
            }
        }
    }
}

@Composable
private fun NowPlayingOverlay(
    track: Track,
    slideDirection: Int,
    qualityLabel: String,
    speed: Float,
    sleepMinutes: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffle: Boolean,
    repeatMode: RepeatMode,
    showLyrics: Boolean,
    bgCavaActive: Boolean,
    cavaMode: VisualizerMode,
    lyrics: List<dev.zvu.music.data.LyricLine>,
    lyricsLoading: Boolean,
    isDownloading: Boolean,
    isDownloaded: Boolean,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onDislike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleCava: () -> Unit,
    onCycleCavaMode: () -> Unit,
    onDownload: () -> Unit,
    onShare: (Boolean) -> Unit,
    onOpenAudio: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenArtist: () -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val displayPos = if (dragging) (dragFraction * durationMs).toLong() else positionMs
    val sliderValue = if (dragging) dragFraction else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val dragDownOffset = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragDownOffset.value }
            .background(MaterialTheme.colorScheme.background)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {})
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        val next = (dragDownOffset.value + dragAmount).coerceAtLeast(0f)
                        if (dragDownOffset.value > 0f || dragAmount > 0f) {
                            change.consume()
                            dragScope.launch { dragDownOffset.snapTo(next) }
                        }
                    },
                    onDragEnd = {
                        if (dragDownOffset.value > 200f) currentOnDismiss()
                        else dragScope.launch { dragDownOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                    },
                    onDragCancel = {
                        dragScope.launch { dragDownOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                    },
                )
            },
    ) {
        // FULL-SCREEN EDGE-TO-EDGE BACKGROUND CAVA (shown behind all controls on double-tap!)
        AnimatedVisibility(
            visible = bgCavaActive,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SpectrumVisualizer(
                    mode = cavaMode,
                    height = null,
                    useOmarchyGradient = true,
                    modifier = Modifier.fillMaxSize(),
                )
                // Soft subtle vignette so foreground controls stay crisp & readable
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.28f)),
                )
            }
        }

        // Foreground player chrome (no offscreen saveLayer alpha -> keeps GPU memory flat!)
        val chromeColorAlpha = if (bgCavaActive) 0.78f else 1.0f
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    OrganicPlayerIcon(
                        glyph = PlayerGlyph.CLOSE,
                        size = 18.dp,
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.76f),
                        glowStrength = 0.35f,
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NOW PLAYING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val meta = buildString {
                        append(qualityLabel)
                        if (speed != 1.0f) append(" • ${speed}x")
                        if (sleepMinutes > 0) append(" • ${sleepMinutes}m")
                    }
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { if (bgCavaActive) onCycleCavaMode() else onOpenAudio() }) {
                    OrganicPlayerIcon(
                        glyph = if (bgCavaActive) PlayerGlyph.CAVA else PlayerGlyph.EQ,
                        size = 18.dp,
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.86f),
                        active = bgCavaActive,
                        glowStrength = if (bgCavaActive) 0.75f else 0.42f,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            var swipeOffset by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(track.id, showLyrics) {
                        if (showLyrics) return@pointerInput
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                swipeOffset = (swipeOffset + dragAmount).coerceIn(-360f, 360f)
                            },
                            onDragEnd = {
                                if (swipeOffset < -140f) onNext()
                                else if (swipeOffset > 140f) onPrev()
                                swipeOffset = 0f
                            },
                            onDragCancel = { swipeOffset = 0f },
                        )
                    }
                    .pointerInput(showLyrics) {
                        if (showLyrics) return@pointerInput
                        detectTapGestures(
                            onDoubleTap = { onToggleCava() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Crossfade(targetState = showLyrics, animationSpec = tween(180), label = "coverLyrics") { lyricsMode ->
                    if (lyricsMode) {
                        LyricsView(lyrics = lyrics, loading = lyricsLoading, positionMs = positionMs, onSeek = onSeek)
                    } else {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !bgCavaActive,
                            enter = fadeIn(tween(240)),
                            exit = fadeOut(tween(220)),
                        ) {
                            AnimatedContent(
                                targetState = track,
                                transitionSpec = {
                                    val dir = if (slideDirection >= 0) 1 else -1
                                    (slideInHorizontally(tween(260)) { w -> dir * w / 2 } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(220)) { w -> -dir * w / 2 } + fadeOut(tween(180)))
                                },
                                label = "coverSlide",
                            ) { t ->
                                val dreamcoreCover = LocalDreamcore.current
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.92f)
                                        .aspectRatio(1f)
                                        .then(
                                            if (dreamcoreCover) {
                                                Modifier.drawWithCache {
                                                    val brush = Brush.radialGradient(
                                                        colors = listOf(
                                                            Color.White.copy(alpha = 0.16f),
                                                            DreamPearl.copy(alpha = 0.08f),
                                                            Color.Transparent,
                                                        ),
                                                        radius = size.maxDimension * 0.72f,
                                                    )
                                                    onDrawBehind {
                                                        drawCircle(brush = brush, radius = size.maxDimension * 0.72f)
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .graphicsLayer {
                                            translationX = swipeOffset * 0.45f
                                            alpha = 1f - (kotlin.math.abs(swipeOffset) / 650f).coerceIn(0f, 0.45f)
                                        },
                                ) {
                                    CoverArt(
                                        url = t.coverUrlLarge ?: t.coverUrl,
                                        size = null,
                                        cornerRadius = 20.dp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val dreamcoreNp = LocalDreamcore.current
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = if (dreamcoreNp) {
                                MaterialTheme.typography.titleLarge.copy(
                                    shadow = Shadow(
                                        color = DreamPearl.copy(alpha = 0.58f),
                                        offset = Offset.Zero,
                                        blurRadius = 18f,
                                    ),
                                )
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = chromeColorAlpha),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artists,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = chromeColorAlpha),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(enabled = !track.isLocal, onClick = onOpenArtist),
                        )
                    }
                    if (!track.isLocal) {
                        IconButton(onClick = onDislike) {
                            OrganicPlayerIcon(
                                glyph = PlayerGlyph.DISLIKE,
                                size = 15.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                                glowStrength = 0.18f,
                            )
                        }
                    }
                    IconButton(onClick = onToggleLike) {
                        OrganicPlayerIcon(
                            glyph = if (track.liked) PlayerGlyph.LIKE_FILLED else PlayerGlyph.LIKE,
                            size = 18.5.dp,
                            tint = if (track.liked) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            active = track.liked,
                            glowStrength = if (track.liked) 0.95f else 0.2f,
                            ambientMistRadius = if (track.liked) 28.dp else 0.dp,
                        )
                    }
                }

                MinimalSeekBar(
                    value = sliderValue,
                    dragging = dragging,
                    onValueChange = { dragging = true; dragFraction = it },
                    onValueChangeFinished = { onSeek((dragFraction * durationMs).toLong()); dragging = false },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(displayPos), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                    Text(formatTime(durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                }

                Spacer(Modifier.height(14.dp))

                // Ergonomic centered transport layout: Shuffle | (Prev — Play/Pause — Next) | Repeat (zero dots!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(44.dp)) {
                        OrganicPlayerIcon(
                            glyph = PlayerGlyph.SHUFFLE,
                            size = 15.dp,
                            tint = if (shuffle) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f),
                            active = shuffle,
                            glowStrength = if (shuffle) 0.85f else 0f,
                            ambientMistRadius = if (shuffle) 24.dp else 0.dp,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                            OrganicPlayerIcon(
                                glyph = PlayerGlyph.PREV,
                                size = 19.dp,
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.90f),
                                glowStrength = 0.45f,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onPlayPause,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isBuffering) {
                                CircularProgressIndicator(modifier = Modifier.size(21.dp), strokeWidth = 1.8.dp, color = MaterialTheme.colorScheme.onBackground)
                            } else {
                                OrganicPlayerIcon(
                                    glyph = if (isPlaying) PlayerGlyph.PAUSE else PlayerGlyph.PLAY,
                                    size = 25.dp,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    active = true,
                                    glowStrength = 1.15f,
                                    ambientMistRadius = 48.dp,
                                )
                            }
                        }
                        IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                            OrganicPlayerIcon(
                                glyph = PlayerGlyph.NEXT,
                                size = 19.dp,
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.90f),
                                glowStrength = 0.45f,
                            )
                        }
                    }
                    val repeatOn = repeatMode != RepeatMode.OFF
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(44.dp)) {
                        OrganicPlayerIcon(
                            glyph = if (repeatMode == RepeatMode.ONE) PlayerGlyph.REPEAT_ONE else PlayerGlyph.REPEAT,
                            size = 15.dp,
                            tint = if (repeatOn) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f),
                            active = repeatOn,
                            glowStrength = if (repeatOn) 0.85f else 0f,
                            ambientMistRadius = if (repeatOn) 24.dp else 0.dp,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                HorizontalDivider(
                    color = if (dreamcoreNp) DreamPearl.copy(alpha = 0.12f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    thickness = 0.5.dp,
                )
                Spacer(Modifier.height(6.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    CompactToolButton(PlayerGlyph.LYRICS, if (showLyrics) "Cover" else "Lyrics", showLyrics, onToggleLyrics)
                    CompactToolButton(
                        if (isDownloaded) PlayerGlyph.SAVED else PlayerGlyph.SAVE,
                        when { isDownloading -> "Saving"; isDownloaded -> "Saved"; else -> "Save" },
                        isDownloaded || isDownloading,
                        onDownload,
                        enabled = !isDownloading,
                    )
                    CompactToolButton(PlayerGlyph.SHARE, "Share", false, { onShare(showLyrics) })
                    CompactToolButton(PlayerGlyph.QUEUE, "Queue", false, onOpenQueue)
                }
            }
        }
    }
}

@Composable
private fun CompactToolButton(
    glyph: PlayerGlyph,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val tint = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
    Box(
        modifier = Modifier
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        OrganicPlayerIcon(
            glyph = glyph,
            size = 15.5.dp,
            tint = tint,
            active = active,
            glowStrength = if (active) 0.78f else 0.30f,
            ambientMistRadius = if (active) 22.dp else 0.dp,
        )
    }
}

@Composable
private fun AudioSheetContent(
    speed: Float,
    sleepMinutes: Int,
    eqPreset: EqPreset,
    eqBands: List<Int>,
    bassBoost: Int,
    virtualizer: Int,
    preampMb: Int,
    onSpeedChange: (Float) -> Unit,
    onSleepChange: (Int) -> Unit,
    onPresetChange: (EqPreset) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onPreampChange: (Int) -> Unit,
    onReset: () -> Unit,
) {
    val speeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
    val timers = listOf(0, 15, 30, 60)
    val bandLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Audio & EQ", style = MaterialTheme.typography.titleLarge)
                Text("10-band • Custom curve", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "Reset",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .clickable(onClick = onReset)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }

        // Sleek horizontal preset pills (hide CUSTOM pill unless active)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { p ->
                val active = p == eqPreset
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .border(0.5.dp, if (active) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                        .clickable { onPresetChange(p) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        p.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Sculpted glowing bezier EQ curve visualizer + free 2D drag across all 10 bands
        val currentBandCount by rememberUpdatedState(eqBands.size.coerceAtLeast(1))
        val currentOnBandChange by rememberUpdatedState(onBandChange)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Custom Curve", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(eqPreset.label, style = MaterialTheme.typography.labelSmall, color = DreamPearl)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val count = currentBandCount
                            fun applyAt(pos: Offset) {
                                val idx = ((pos.x / size.width.toFloat()) * count).toInt().coerceIn(0, count - 1)
                                val frac = (1f - (pos.y / size.height.toFloat())).coerceIn(0f, 1f)
                                val db = kotlin.math.round((frac * 12f) - 6f).toInt().coerceIn(-6, 6)
                                currentOnBandChange(idx, db)
                            }
                            applyAt(down.position)
                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.pressed) {
                                    change.consume()
                                    applyAt(change.position)
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, midY), Offset(w, midY), 1.5f)
                val count = eqBands.size.coerceAtLeast(2)
                val step = w / count
                val pts = eqBands.mapIndexed { i, v ->
                    Offset(step * i + step / 2f, midY - (v / 6f) * (h * 0.39f))
                }
                // Faint vertical hairline tracks
                pts.forEach { pt ->
                    drawLine(Color.White.copy(alpha = 0.08f), Offset(pt.x, 6f), Offset(pt.x, h - 6f), 1.5f, StrokeCap.Round)
                }
                val linePath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) {
                        val cx = (pts[i].x + pts[i + 1].x) / 2f
                        cubicTo(cx, pts[i].y, cx, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y)
                    }
                }
                val fillPath = androidx.compose.ui.graphics.Path().apply {
                    addPath(linePath)
                    lineTo(pts.last().x, h)
                    lineTo(pts.first().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(DreamPearl.copy(alpha = 0.24f), Color.Transparent)),
                )
                drawPath(linePath, DreamPearl.copy(alpha = 0.36f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 7f, cap = StrokeCap.Round))
                drawPath(linePath, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.6f, cap = StrokeCap.Round))
                pts.forEach { pt ->
                    drawCircle(DreamPearl.copy(alpha = 0.38f), 9f, pt)
                    drawCircle(Color.White, 4.2f, pt)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                bandLabels.forEachIndexed { idx, lbl ->
                    val v = eqBands.getOrElse(idx) { 0 }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(lbl, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (v > 0) "+$v" else "$v",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = if (v != 0) DreamPearl else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }

        // DSP Sliders card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Bass Boost", style = MaterialTheme.typography.bodySmall)
                Text("${bassBoost / 10}%", style = MaterialTheme.typography.labelSmall, color = DreamPearl)
            }
            MinimalSeekBar(value = bassBoost / 1000f, dragging = false, onValueChange = { onBassBoostChange((it * 1000f).toInt()) }, onValueChangeFinished = {})

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Virtualizer", style = MaterialTheme.typography.bodySmall)
                Text("${virtualizer / 10}%", style = MaterialTheme.typography.labelSmall, color = DreamPearl)
            }
            MinimalSeekBar(value = virtualizer / 1000f, dragging = false, onValueChange = { onVirtualizerChange((it * 1000f).toInt()) }, onValueChangeFinished = {})

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Preamp Gain", style = MaterialTheme.typography.bodySmall)
                Text("+${preampMb / 100} dB", style = MaterialTheme.typography.labelSmall, color = DreamPearl)
            }
            MinimalSeekBar(value = preampMb / 800f, dragging = false, onValueChange = { onPreampChange((it * 800f).toInt()) }, onValueChangeFinished = {})
        }

        // Speed & Sleep capsule selectors
        Text("Speed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            speeds.forEach { s ->
                val active = kotlin.math.abs(speed - s) < 0.05f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onSpeedChange(s) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${s}x", style = MaterialTheme.typography.labelSmall, color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text("Sleep timer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            timers.forEach { m ->
                val active = (m == 0 && sleepMinutes == 0) || (m > 0 && sleepMinutes in (m - 1)..m)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onSleepChange(m) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (m == 0) "Off" else "${m}m", style = MaterialTheme.typography.labelSmall, color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun QueueSheetContent(
    queue: List<Track>,
    currentIndex: Int,
    isPlaying: Boolean,
    onTrackClick: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    // Expandable all the way to full screen (no hardcoded 380.dp cap!)
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.95f).navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Queue · ${queue.size}", style = MaterialTheme.typography.titleLarge)
            Text("Drag up for full screen", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(queue, key = { idx, t -> "${t.id}_q_$idx" }) { idx, track ->
                val isCurrent = idx == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isCurrent) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { onTrackClick(idx) }
                        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverArt(url = track.coverUrl, size = 42.dp, cornerRadius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                            color = if (isCurrent) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(track.artists, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (isCurrent) {
                        MiniSpectrum(isPlaying = isPlaying, modifier = Modifier.size(16.dp).padding(end = 2.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(onClick = { onMoveUp(idx) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onMoveDown(idx) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onRemove(idx) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun RewindSheetContent(stats: RewindStats) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("zvu Rewind", style = MaterialTheme.typography.titleLarge)
        Text("Stored locally on your phone only.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(14.dp)) {
                Text("${stats.totalMinutes} min", style = MaterialTheme.typography.titleLarge)
                Text("Listened", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(14.dp)) {
                Text("${stats.totalPlays}", style = MaterialTheme.typography.titleLarge)
                Text("Plays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (stats.topArtists.isNotEmpty()) {
            Text("Top artists", style = MaterialTheme.typography.titleMedium)
            stats.topArtists.forEachIndexed { idx, (name, mins) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${idx + 1}. $name", style = MaterialTheme.typography.bodyMedium)
                    Text("${mins}m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AddToPlaylistSheet(track: Track, playlists: List<Playlist>, onSelect: (Playlist) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Text("Add \"${track.title}\" to", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
        playlists.forEach { pl ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(pl) }.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(pl.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${pl.trackCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, colors = fieldColors()) },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun LyricsView(
    lyrics: List<dev.zvu.music.data.LyricLine>,
    loading: Boolean,
    positionMs: Long,
    onSeek: (Long) -> Unit,
) {
    if (loading) { CircularProgressIndicator(strokeWidth = 2.dp); return }
    if (lyrics.isEmpty()) { Text("No lyrics available.", color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val activeIndex = remember(lyrics, positionMs) {
        var idx = -1
        for (i in lyrics.indices) {
            val t = lyrics[i].timeMs ?: continue
            if (t <= positionMs + 300L) idx = i else break
        }
        idx
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) { if (activeIndex >= 0) listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0)) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lyrics) { idx, line ->
            val isActive = idx == activeIndex
            val dist = if (activeIndex >= 0) kotlin.math.abs(idx - activeIndex) else 2
            val glow by animateFloatAsState(
                targetValue = if (isActive) 1f else 0f,
                animationSpec = tween(durationMillis = 320),
                label = "lyricGlow",
            )
            val dreamcoreLyrics = LocalDreamcore.current
            val targetAlpha = when {
                isActive -> 1f
                dist == 1 -> 0.50f
                dist == 2 -> 0.30f
                else -> 0.18f
            }
            val textAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = tween(durationMillis = 300),
                label = "lyricAlpha",
            )
            val baseStyle = MaterialTheme.typography.titleLarge.copy(
                fontSize = if (isActive) 20.sp else 17.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = 27.sp,
            )
            val clickModifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = line.timeMs != null,
                ) { line.timeMs?.let(onSeek) }
                .padding(vertical = 3.dp)

            Box(modifier = clickModifier) {
                // Soft outer dreamcore bloom directly from letter glyphs (Dreamcore ONLY, zero Modifier.blur FBO RAM!)
                if (dreamcoreLyrics && glow > 0.02f) {
                    Text(
                        text = line.text,
                        style = baseStyle.copy(
                            shadow = Shadow(
                                color = DreamPearl.copy(alpha = 0.44f * glow),
                                offset = Offset.Zero,
                                blurRadius = 38f * glow,
                            ),
                        ),
                        color = DreamPearl.copy(alpha = 0.28f * glow),
                    )
                }
                Text(
                    text = line.text,
                    style = if (dreamcoreLyrics && glow > 0.02f) {
                        baseStyle.copy(
                            shadow = Shadow(
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f * glow),
                                offset = Offset.Zero,
                                blurRadius = 15f * glow,
                            ),
                        )
                    } else {
                        baseStyle
                    },
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onBackground.copy(alpha = textAlpha)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = textAlpha)
                    },
                )
            }
        }
    }
}

@Composable
private fun DetailPageScreen(
    page: DetailPage,
    currentTrackId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            CoverArt(url = page.coverUrl, size = 44.dp, cornerRadius = 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(page.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(page.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (page.tracks.isNotEmpty()) {
                IconButton(onClick = onShufflePlay) { Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle") }
            }
        }
        if (page.isArtist && (!page.infoLine.isNullOrBlank() || page.listenedMinutes > 0L)) {
            val hrs = page.listenedMinutes / 60L
            val mins = page.listenedMinutes % 60L
            val listenedLabel = when {
                page.listenedMinutes <= 0L -> "Not listened yet"
                hrs > 0L -> "${hrs}h ${mins}m listened"
                else -> "${mins}m listened"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!page.infoLine.isNullOrBlank()) {
                    Text(page.infoLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = "Your listening time: $listenedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        if (page.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp) }
        } else if (page.tracks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No tracks found.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(page.tracks, key = { i, t -> "dt_${t.id}_$i" }) { idx, tr ->
                    TrackRow(
                        track = tr,
                        isCurrent = tr.id == currentTrackId,
                        isPlaying = isPlaying,
                        onClick = { onTrackClick(idx) },
                        onLike = { onLike(tr) },
                        onAddToQueue = { onAddToQueue(tr) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CoverArt(url: String?, size: Dp? = 48.dp, cornerRadius: Dp = 8.dp, modifier: Modifier = Modifier) {
    val maxPx = if (size == null) 512 else 128
    var bitmap by remember(url, maxPx) { mutableStateOf<ImageBitmap?>(url?.let { CoverLoader.getCached(it, maxPx) }) }
    LaunchedEffect(url, maxPx) {
        if (url != null) {
            val loaded = CoverLoader.load(url, maxPx)
            if (loaded != null) bitmap = loaded
        }
    }
    val sizedModifier = if (size != null) modifier.size(size) else modifier
    Box(
        modifier = sizedModifier.clip(RoundedCornerShape(cornerRadius)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val img = bitmap
        if (img != null) {
            Image(bitmap = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun MinimalSeekBar(
    value: Float,
    dragging: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = MaterialTheme.colorScheme.onBackground
    val inactiveColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    val clamped = value.coerceIn(0f, 1f)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    currentOnValueChange(frac)
                    currentOnFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> currentOnValueChange((offset.x / size.width.toFloat()).coerceIn(0f, 1f)) },
                    onHorizontalDrag = { change, _ -> change.consume(); currentOnValueChange((change.position.x / size.width.toFloat()).coerceIn(0f, 1f)) },
                    onDragEnd = { currentOnFinished() },
                    onDragCancel = { currentOnFinished() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val dreamcoreSeek = LocalDreamcore.current
        Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
            val midY = size.height / 2f
            val strokePx = if (dragging) 3.5.dp.toPx() else 2.5.dp.toPx()
            val thumbRadius = if (dragging) 6.5.dp.toPx() else 4.5.dp.toPx()
            val x = (clamped * size.width).coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius))
            drawLine(inactiveColor, Offset(0f, midY), Offset(size.width, midY), strokePx, StrokeCap.Round)
            if (dreamcoreSeek) {
                drawLine(DreamPearl.copy(alpha = 0.28f), Offset(0f, midY), Offset(x, midY), strokePx * 3.0f, StrokeCap.Round)
                drawCircle(DreamPearl.copy(alpha = 0.34f), thumbRadius * 2.1f, Offset(x, midY))
            }
            drawLine(activeColor, Offset(0f, midY), Offset(x, midY), strokePx, StrokeCap.Round)
            drawCircle(activeColor, thumbRadius, Offset(x, midY))
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSecs = (ms / 1000L).coerceAtLeast(0L)
    return "${totalSecs / 60L}:${(totalSecs % 60L).toString().padStart(2, '0')}"
}
