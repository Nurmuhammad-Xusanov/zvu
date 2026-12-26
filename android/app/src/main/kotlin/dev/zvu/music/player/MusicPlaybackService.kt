package dev.zvu.music.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.zvu.music.MainActivity
import dev.zvu.music.R
import dev.zvu.music.data.Track

/**
 * Lightweight bridge so notification / lock-screen / Bluetooth Next & Previous buttons
 * trigger the active queue logic AND reopening the app after swiping from Recents
 * seamlessly restores the currently playing track & queue state (zero extra RAM).
 */
object MediaTransportBridge {
    @Volatile
    var onNext: (() -> Unit)? = null

    @Volatile
    var onPrevious: (() -> Unit)? = null

    @Volatile
    var currentTrack: Track? = null

    @Volatile
    var currentQueue: List<Track> = emptyList()

    @Volatile
    var currentQueueIndex: Int = -1

    @Volatile
    var currentQualityLabel: String = ""

    @Volatile
    var startedFromWave: Boolean = false

    @Volatile
    var waveBatchId: String = ""

    @Volatile
    var onPlayPause: (() -> Unit)? = null

    fun clear() {
        currentTrack = null
        currentQueue = emptyList()
        currentQueueIndex = -1
        currentQualityLabel = ""
        startedFromWave = false
        waveBatchId = ""
    }
}

/**
 * Low-RAM foreground Media3 service:
 * - Capped 4 MB audio buffer (instead of ExoPlayer's ~50 MB default)
 * - Always exposes Previous, Play/Pause, AND Next on lock-screen/notification/Bluetooth
 * - Stereo FFT spectrum extraction via [FftAudioProcessor]
 */
class MusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val fftProcessor = FftAudioProcessor()
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(fftProcessor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        // Ultra-low audio buffer cap for minimal native RAM (~1 MB ≈ 26–60s buffered audio!)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 8_000,
                /* maxBufferMs = */ 15_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000,
            )
            .setTargetBufferBytes(1 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Attach zero-RAM native Android EQ + LoudnessEnhancer to ExoPlayer's audio session
        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioFxController.attach(audioSessionId)
            }
        })
        AudioFxController.attach(exoPlayer.audioSessionId)

        // Wrap ExoPlayer so Next & Previous are ALWAYS enabled in Android/One UI media controls
        val sessionPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean = true
            override fun hasPreviousMediaItem(): Boolean = true

            override fun seekToNext() {
                MediaTransportBridge.onNext?.invoke()
            }

            override fun seekToNextMediaItem() {
                MediaTransportBridge.onNext?.invoke()
            }

            override fun seekToPrevious() {
                MediaTransportBridge.onPrevious?.invoke()
            }

            override fun seekToPreviousMediaItem() {
                MediaTransportBridge.onPrevious?.invoke()
            }
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notificationProvider = DefaultMediaNotificationProvider(this).apply {
            setSmallIcon(R.drawable.ic_zvu_notification)
        }
        setMediaNotificationProvider(notificationProvider)

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(openAppIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        SpectrumBus.reset()
        AudioFxController.release()
        MediaTransportBridge.clear()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
