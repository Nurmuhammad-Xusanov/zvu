package dev.zvu.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import dev.zvu.music.MainActivity
import dev.zvu.music.R
import dev.zvu.music.data.CoverLoader
import dev.zvu.music.player.MediaTransportBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Cutting-edge minimalist monochrome Home Screen Widget:
 * - Rounded album art thumbnail (128px RGB_565, ~32 KB)
 * - Crisp custom vector transport icons (no system emoji glyphs!)
 * - Zero Glance dependency (~0 KB steady RAM)
 */
class ZvuWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val views = buildViews(context, isPlaying = false, cover = null)
        for (id in widgetIds) {
            manager.updateAppWidget(id, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE -> MediaTransportBridge.onPlayPause?.invoke()
            ACTION_NEXT -> MediaTransportBridge.onNext?.invoke()
            ACTION_PREV -> MediaTransportBridge.onPrevious?.invoke()
        }
    }

    companion object {
        private const val ACTION_PLAY_PAUSE = "dev.zvu.music.widget.PLAY_PAUSE"
        private const val ACTION_NEXT = "dev.zvu.music.widget.NEXT"
        private const val ACTION_PREV = "dev.zvu.music.widget.PREV"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun updateAll(context: Context, isPlaying: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ZvuWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val baseViews = buildViews(context, isPlaying, cover = null)
            for (id in ids) {
                manager.updateAppWidget(id, baseViews)
            }

            val coverUrl = MediaTransportBridge.currentTrack?.coverUrl ?: return
            val appCtx = context.applicationContext
            scope.launch {
                val bmp = CoverLoader.loadBitmapRaw(appCtx, coverUrl, maxSizePx = 128) ?: return@launch
                val scaled = Bitmap.createScaledBitmap(bmp, 128, 128, true)
                val viewsWithArt = buildViews(appCtx, isPlaying, cover = scaled)
                for (id in ids) {
                    manager.updateAppWidget(id, viewsWithArt)
                }
                if (scaled !== bmp) bmp.recycle()
            }
        }

        private fun buildViews(context: Context, isPlaying: Boolean, cover: Bitmap?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.zvu_widget)
            val track = MediaTransportBridge.currentTrack
            views.setTextViewText(R.id.widget_title, track?.title ?: "zvu")
            views.setTextViewText(R.id.widget_artist, track?.artists ?: "Tap to play")
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            if (cover != null) {
                views.setImageViewBitmap(R.id.widget_cover, cover)
            } else {
                views.setImageViewResource(R.id.widget_cover, R.drawable.ic_zvu_notification)
            }

            val openIntent = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openIntent)
            views.setOnClickPendingIntent(R.id.widget_prev, actionIntent(context, ACTION_PREV, 1))
            views.setOnClickPendingIntent(R.id.widget_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 2))
            views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, ACTION_NEXT, 3))
            return views
        }

        private fun actionIntent(context: Context, action: String, code: Int): PendingIntent {
            val intent = Intent(context, ZvuWidgetProvider::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context, code, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}
