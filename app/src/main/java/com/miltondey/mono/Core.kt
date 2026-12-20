package com.miltondey.mono

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Pl.init(this)
    }
}

object Pl {
    lateinit var exo: ExoPlayer
    var eq: Equalizer? = null

    fun init(c: Context) {
        exo = ExoPlayer.Builder(c)
            .setAudioAttributes(AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                eq?.release()
                eq = try { Equalizer(0, audioSessionId).apply { enabled = true } } catch (e: Exception) { null }
            }
            override fun onEvents(player: Player, events: Player.Events) { MonoWidget.refresh(c) }
        })
    }
}

object Sleep {
    private val h = Handler(Looper.getMainLooper())
    private var r: Runnable? = null
    fun set(min: Int) {
        r?.let { h.removeCallbacks(it) }
        r = null
        if (min > 0) {
            val x = Runnable { Pl.exo.pause() }
            r = x
            h.postDelayed(x, min * 60_000L)
        }
    }
}

class PlayerService : MediaSessionService() {
    private var session: MediaSession? = null
    override fun onCreate() {
        super.onCreate()
        session = MediaSession.Builder(this, Pl.exo).build()
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session
    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}

class MonoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) { refresh(context) }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "mono.TOGGLE") {
            Handler(Looper.getMainLooper()).post { if (Pl.exo.isPlaying) Pl.exo.pause() else Pl.exo.play() }
        }
    }

    companion object {
        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, MonoWidget::class.java))
            if (ids.isEmpty()) return
            val v = RemoteViews(c.packageName, R.layout.widget)
            val md = Pl.exo.mediaMetadata
            v.setTextViewText(R.id.w_title, md.title ?: "Mono Music")
            v.setTextViewText(R.id.w_artist, md.artist ?: "")
            v.setImageViewResource(R.id.w_play, if (Pl.exo.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            val pi = PendingIntent.getBroadcast(c, 0, Intent(c, MonoWidget::class.java).setAction("mono.TOGGLE"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.w_play, pi)
            m.updateAppWidget(ids, v)
        }
    }
}
