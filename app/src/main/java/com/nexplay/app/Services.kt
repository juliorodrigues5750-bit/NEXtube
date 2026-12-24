package com.nexplay.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.IBinder
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.*
import android.widget.*

private fun Context.channel(): String {
    getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("m", "Reprodução", NotificationManager.IMPORTANCE_LOW))
    return "m"
}

class Music : Service() {
    companion object { var instance: Music? = null }
    private var player: MediaPlayer? = null
    private lateinit var session: MediaSession
    private var index = 0
    var title = ""
    var shuffle = false
    var repeat = false
    private var ready = false
    val duration: Int get() = if (ready) player?.duration ?: 0 else 0
    val position: Int get() = if (ready) player?.currentPosition ?: 0 else 0
    private val playing: Boolean get() = ready && player?.isPlaying == true
    private val focus: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener { if (it < 0 && playing) toggle() }.build()
    }
    private val tracks: List<String> get() = prefs.getString("tracks", "")!!.split('\n').filter { it.isNotBlank() }
    fun time() = listOf(position, duration).joinToString(" / ") { "%d:%02d".format(it / 60000, it / 1000 % 60) }

    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        instance = this
        session = MediaSession(this, "nexplay")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { if (!playing) toggle() }
            override fun onPause() { if (playing) toggle() }
            override fun onSkipToNext() { skip(1) }
            override fun onSkipToPrevious() { skip(-1) }
            override fun onSeekTo(pos: Long) { seek(pos.toInt()) }
        })
        session.isActive = true
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        notifyState()
        when (i?.action) {
            "play" -> play(i.getIntExtra("index", 0))
            "toggle" -> toggle()
            "next" -> skip(1)
            "prev" -> skip(-1)
        }
        return START_NOT_STICKY
    }
    private fun play(n: Int) {
        val list = tracks
        if (list.isEmpty()) { stopSelf(); return }
        index = Math.floorMod(n, list.size)
        val uri = Uri.parse(list[index])
        title = try { contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) } } catch (e: Exception) { "Música" }
        player?.release(); player = null; ready = false
        getSystemService(AudioManager::class.java).requestAudioFocus(focus)
        try {
            val p = MediaPlayer()
            player = p
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            p.setDataSource(this, uri)
            p.setOnPreparedListener { ready = true; it.start(); notifyState() }
            p.setOnCompletionListener { if (repeat) play(index) else skip(1) }
            p.setOnErrorListener { _, _, _ -> ready = false; true }
            p.prepareAsync()
        } catch (e: Exception) { title = "Erro ao abrir arquivo" }
        notifyState()
    }
    fun skip(d: Int) {
        val size = tracks.size
        play(if (shuffle && size > 1) (0 until size).filter { it != index }.random() else index + d)
    }
    fun toggle() {
        val p = player ?: return
        if (!ready) return
        if (p.isPlaying) p.pause() else { getSystemService(AudioManager::class.java).requestAudioFocus(focus); p.start() }
        notifyState()
    }
    fun seek(ms: Int) { if (ready) player?.seekTo(ms); notifyState() }
    private fun action(icon: Int, label: String, a: String): Notification.Action = Notification.Action.Builder(
        android.graphics.drawable.Icon.createWithResource(this, icon), label,
        PendingIntent.getService(this, a.hashCode(), Intent(this, Music::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build()
    private fun notifyState() {
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putLong(MediaMetadata.METADATA_KEY_DURATION, duration.toLong()).build())
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, position.toLong(), 1f).build())
        startForeground(1, Notification.Builder(this, channel()).setSmallIcon(R.drawable.icon).setContentTitle(title.ifBlank { "NEXPLAY" })
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, Main::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(action(android.R.drawable.ic_media_previous, "Anterior", "prev"))
            .addAction(action(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, "Play/Pause", "toggle"))
            .addAction(action(android.R.drawable.ic_media_next, "Próxima", "next"))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2)).build())
    }
    override fun onDestroy() {
        instance = null; player?.release(); player = null; session.release()
        getSystemService(AudioManager::class.java).abandonAudioFocusRequest(focus)
        super.onDestroy()
    }
}

class Bubble : Service() {
    private var bubble: View? = null
    private var panel: View? = null
    private val wm: WindowManager get() = getSystemService(WindowManager::class.java)
    private fun lp(w: Int, h: Int) = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        startForeground(2, Notification.Builder(this, channel()).setSmallIcon(R.drawable.icon).setContentTitle("Bolinha NEXPLAY ativa").build())
        if (bubble != null || !Settings.canDrawOverlays(this)) return START_NOT_STICKY
        val music = prefs.getString("mode", "") == "music"
        val v = TextView(this)
        v.text = if (music) "♫" else "▶"; v.textSize = 20f; v.gravity = Gravity.CENTER; v.setTextColor(Color.WHITE)
        v.background = round(Color.argb(220, 30, 30, 34), 40); v.elevation = 8f
        val size = dp(prefs.getInt("size", 56))
        val p = lp(size, size)
        var x = 0f; var y = 0f; var sx = 0; var sy = 0; var moved = false
        v.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) { x = e.rawX; y = e.rawY; sx = p.x; sy = p.y; moved = false }
            else if (e.action == MotionEvent.ACTION_MOVE) {
                if (Math.abs(e.rawX - x) + Math.abs(e.rawY - y) > dp(8)) moved = true
                if (moved) { p.x = sx + (e.rawX - x).toInt(); p.y = sy + (e.rawY - y).toInt(); wm.updateViewLayout(v, p) }
            } else if (e.action == MotionEvent.ACTION_UP && !moved) tap(music)
            true
        }
        bubble = v; wm.addView(v, p)
        return START_NOT_STICKY
    }
    private fun go(i: Intent) { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    private fun closePanel() { panel?.let { wm.removeView(it) }; panel = null }
    private fun control(row: LinearLayout, label: String, f: () -> Unit) {
        val b = Button(this)
        b.text = label; b.isAllCaps = false; b.setOnClickListener { f() }
        row.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
    }
    private fun tap(music: Boolean) {
        if (!music) {
            val last = prefs.getString("last", null)
            go(if (last == null) Intent(this, Main::class.java) else Intent(this, Player::class.java).putExtra("id", last).putExtra("pip", true))
            return
        }
        if (panel != null) { closePanel(); return }
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL; box.background = round(Color.argb(240, 28, 28, 32)); box.setPadding(dp(12), dp(12), dp(12), dp(12))
        val title = TextView(this)
        title.setTextColor(Color.WHITE); title.maxLines = 2
        box.addView(title)
        val media = LinearLayout(this)
        control(media, "⏮") { Music.instance?.skip(-1) }
        control(media, "⏯") { Music.instance?.toggle() }
        control(media, "⏭") { Music.instance?.skip(1) }
        box.addView(media)
        val nav = LinearLayout(this)
        control(nav, "🔍 Início") { closePanel(); go(Intent(this, Main::class.java)) }
        control(nav, "Fechar") { closePanel() }
        box.addView(nav)
        panel = box; wm.addView(box, lp(dp(260), -2))
        title.post(object : Runnable {
            override fun run() {
                if (panel !== box) return
                val m = Music.instance
                title.text = if (m != null) m.title + "\n" + m.time() else "Nada tocando"
                title.postDelayed(this, 1000)
            }
        })
    }
    override fun onDestroy() { closePanel(); bubble?.let { wm.removeView(it) }; bubble = null; super.onDestroy() }
}
