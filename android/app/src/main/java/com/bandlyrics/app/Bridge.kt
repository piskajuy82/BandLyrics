package com.bandlyrics.app

import android.app.*
import android.content.Intent
import android.media.session.PlaybackState
import android.os.*
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.ceil

class Bridge : Service() {
    companion object {
        var active: Bridge? = null
            private set
        var observe: (() -> Unit)? = null
    }
    lateinit var sessions: Sessions
    private lateinit var link: BandLink
    private lateinit var library: Library
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newFixedThreadPool(2)
    private var job: Future<*>? = null
    private var revision = 0
    private var seq = SystemClock.elapsedRealtimeNanos() / 1000
    private var previous = ""
    private var lyrics = Lyrics("idle")
    private var manual = 0
    private var offset = 0
    var track: Track? = null
        private set
    var frame = JSONObject()
        private set
    var connection = "Поиск браслета"
        private set
    private val tick = Runnable { render() }
    private val retryLookup = Runnable { if (lyrics.mode == "offline") reload() }

    override fun onCreate() {
        super.onCreate()
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel("bridge", "Суфлёр", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        startForeground(17, Notification.Builder(this, "bridge").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("BandLyrics").setContentText("Синхронизация с браслетом").setOngoing(true).setContentIntent(open).build())
        active = this
        library = Library(this)
        link = BandLink(this, { connection = it; observe?.invoke() }, ::command)
        sessions = Sessions(this) {
            val next = sessions.selected?.track()
            if (track != next) { track = next; reload() } else render()
        }
        sessions.refresh()
        link.start()
    }
    fun syncNow() {
        sessions.refresh()
        render(true)
    }

    fun reload() {
        val token = ++revision
        main.removeCallbacks(retryLookup)
        job?.cancel(true)
        val item = track
        lyrics = Lyrics(if (item == null) "idle" else "loading")
        manual = 0
        offset = item?.let { getSharedPreferences("timing", MODE_PRIVATE).getInt(it.key, 0) } ?: 0
        render()
        if (item != null) job = io.submit {
            val result = runCatching { library.load(item) }.getOrElse { Lyrics("offline") }
            main.post {
                if (token == revision) {
                    lyrics = result
                    render()
                    if (result.mode == "offline") main.postDelayed(retryLookup, 60000)
                }
            }
        }
    }
    fun adjust(delta: Int?) {
        val item = track ?: return
        offset = if (delta == null) 0 else (offset + delta).coerceIn(-120000,120000)
        getSharedPreferences("timing", MODE_PRIVATE).edit().putInt(item.key, offset).apply()
        render()
    }
    private fun command(action: String) {
        val controls = sessions.selected?.transportControls
        when (action) {
            "sync" -> render(true)
            "toggle" -> if (frame.optBoolean("play")) controls?.pause() else controls?.play()
            "next" -> controls?.skipToNext()
            "prev" -> controls?.skipToPrevious()
            "up", "down" -> {
                val direction = if (action == "up") 1 else -1
                if (lyrics.mode == "plain") {
                    manual = (manual + direction).coerceIn(0, lyrics.lines.lastIndex)
                    render()
                } else if (lyrics.mode == "synced") adjust(direction * 500)
            }
        }
    }
    private fun render(force: Boolean = false) {
        main.removeCallbacks(tick)
        val state = sessions.selected?.playbackState
        val playing = state?.state == PlaybackState.STATE_PLAYING
        val speed = state?.playbackSpeed?.toDouble() ?: 0.0
        val elapsed = if (playing && state.lastPositionUpdateTime > 0)
            SystemClock.elapsedRealtime() - state.lastPositionUpdateTime else 0
        val position = ((state?.position ?: 0) + elapsed * speed).toLong().coerceAtLeast(0) + offset
        val index = if (lyrics.mode == "plain") manual else lyrics.index(position)
        val lines = lyrics.lines
        val next = lines.getOrNull(index + 1)
        if (playing && speed > 0 && lyrics.mode == "synced" && next != null)
            main.postDelayed(tick, ceil((next.time - position) / speed).toLong().coerceAtLeast(1))
        val fresh = JSONObject().put("v", 2).put("t", "frame").put("mode", lyrics.mode)
            .put("title", track?.title.orEmpty().take(80)).put("artist", track?.artist.orEmpty().take(64))
            .put("p", lines.getOrNull(index-1)?.text.orEmpty().take(160))
            .put("c", lines.getOrNull(index)?.text.orEmpty().take(200)).put("n", next?.text.orEmpty().take(160))
            .put("play", playing).put("off", offset)
        val snapshot = fresh.toString()
        if (force || previous != snapshot) {
            previous = snapshot
            frame = fresh.put("s", ++seq)
            link.send(frame)
            observe?.invoke()
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onBind(intent: Intent?) = null
    override fun onDestroy() {
        revision++
        active = null
        main.removeCallbacksAndMessages(null)
        sessions.stop()
        link.stop()
        io.shutdownNow()
        observe?.invoke()
        super.onDestroy()
    }
}

