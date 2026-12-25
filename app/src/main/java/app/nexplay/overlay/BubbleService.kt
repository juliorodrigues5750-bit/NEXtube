package app.nexplay.overlay
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ServiceCompat
import app.nexplay.R
import app.nexplay.core.Audius
import app.nexplay.core.Feed
import app.nexplay.core.Item
import app.nexplay.core.Net
import app.nexplay.core.Prefs
import app.nexplay.core.Store
import app.nexplay.core.YouTube
import app.nexplay.ui.MainActivity
import app.nexplay.ui.MusicView
import app.nexplay.ui.Ui
import app.nexplay.ui.itemRow
import app.nexplay.video.PipActivity
import kotlin.math.abs
class BubbleService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var ui: Ui
    private lateinit var ball: TextView
    private lateinit var ballParams: WindowManager.LayoutParams
    private var ready = false
    private var panel: View? = null
    private var music: MusicView? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        ui = Ui(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        notifyForeground()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        createBall()
        ready = true
        running = true
    }
    private fun notifyForeground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("bubble", "Bolinha flutuante", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "bubble").setSmallIcon(R.drawable.ic_stat).setContentTitle("NEXPLAY").setContentText("Bolinha ativa")
            .setContentIntent(open).addAction(Notification.Action.Builder(null, "Fechar bolinha", stop).build()).build()
        ServiceCompat.startForeground(this, 7, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop" || !ready) { stopSelf(); return START_NOT_STICKY }
        ui = Ui(this)
        notifyForeground()
        closePanel()
        styleBall()
        if (intent?.action == "search") openPanel(true)
        return START_STICKY
    }
    private fun screenW() = resources.displayMetrics.widthPixels
    private fun screenH() = resources.displayMetrics.heightPixels
    private fun params(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT)
    private fun createBall() {
        ball = TextView(this).apply { gravity = Gravity.CENTER; setTextColor(Color.WHITE); includeFontPadding = false }
        ballParams = params(1, 1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE).apply { gravity = Gravity.TOP or Gravity.START }
        styleBall()
        ballParams.x = prefs.i("bx", 0)
        ballParams.y = prefs.i("by", ui.px(160))
        clamp()
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        ball.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = ballParams.x; startY = ballParams.y; moved = false
                    if (prefs.animations) v.animate().scaleX(.88f).scaleY(.88f).setDuration(90).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val slop = ui.px(prefs.i("slop", 8))
                    if (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop) moved = true
                    if (moved) {
                        ballParams.x = startX + (e.rawX - downX).toInt()
                        ballParams.y = startY + (e.rawY - downY).toInt()
                        wm.updateViewLayout(v, ballParams)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                    if (e.action == MotionEvent.ACTION_UP) {
                        if (!moved) { v.performClick(); tap() }
                        else if (e.rawY > screenH() - ui.px(90)) { Toast.makeText(this, "Bolinha fechada", Toast.LENGTH_SHORT).show(); stopSelf() }
                        else snap()
                    }
                }
            }
            true
        }
        wm.addView(ball, ballParams)
    }
    private fun styleBall() {
        val size = ui.px(prefs.i("size", 56))
        ball.text = if (prefs.music) "♫" else "▶"
        ball.textSize = prefs.i("size", 56) / 2.8f
        ball.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            if (prefs.music) intArrayOf(Color.rgb(48, 48, 54), Color.BLACK) else intArrayOf(Color.rgb(110, 110, 120), Color.rgb(16, 16, 18))).apply {
            if (prefs.music) cornerRadius = size / 3f else shape = GradientDrawable.OVAL
            setStroke(ui.px(2), Color.argb(210, 255, 255, 255))
        }
        ball.alpha = prefs.i("alpha", 90) / 100f
        ballParams.width = size
        ballParams.height = size
        if (ball.isAttachedToWindow) wm.updateViewLayout(ball, ballParams)
    }
    private fun clamp() {
        ballParams.x = ballParams.x.coerceIn(0, maxOf(0, screenW() - ballParams.width))
        ballParams.y = ballParams.y.coerceIn(ui.px(32), maxOf(ui.px(32), screenH() - ballParams.height - ui.px(56)))
    }
    private fun snap() {
        val from = ballParams.x
        clamp()
        val to = if (from + ballParams.width / 2 < screenW() / 2) 0 else screenW() - ballParams.width
        prefs.set("bx", to)
        prefs.set("by", ballParams.y)
        if (!prefs.animations) { ballParams.x = to; wm.updateViewLayout(ball, ballParams); return }
        ValueAnimator.ofInt(from, to).apply {
            duration = 160
            addUpdateListener { if (ball.isAttachedToWindow) { ballParams.x = it.animatedValue as Int; wm.updateViewLayout(ball, ballParams) } }
        }.start()
    }
    private fun tap() {
        when {
            panel != null -> closePanel()
            prefs.music -> openPanel()

            videoId.isNotEmpty() && !PipActivity.active -> PipActivity.open(this)
            else -> openPanel()
        }
    }
    private fun openPanel(typing: Boolean = false) {
        ui = Ui(this)
        val isMusic = prefs.music
        val store = Store(this)
        val box = ui.column(12).apply { background = ui.shape(ui.solid, 24) }
        val header = ui.row()
        header.addView(ui.text(if (isMusic) "♫ Música" else "▶ Para você", 17f), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(ui.button("⌂") { closePanel(); startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
        if (!isMusic) header.addView(ui.button("⧉") { closePanel(); PipActivity.open(this) })
        header.addView(ui.button("✕") { closePanel() })
        box.addView(header)
        val player = if (isMusic) MusicView(ui, false).also { music = it; box.addView(ui.gap(it.view)) } else null
        val search = ui.input(if (isMusic) "Nome da música ou artista" else "Pesquisar vídeo")
        search.imeOptions = EditorInfo.IME_ACTION_SEARCH
        box.addView(ui.gap(search))
        val list = ui.column()
        fun message(t: String) { list.removeAllViews(); list.addView(ui.text(t, 13f, ui.dim)) }
        fun show(items: List<Item>) {
            list.removeAllViews()
            if (items.isEmpty()) message("Nada encontrado.")
            items.forEachIndexed { i, item ->
                list.addView(ui.itemRow(item, !prefs.eco && prefs.b("thumbs", true), !isMusic) {
                    if (player != null) { if (!player.play(items, i)) Toast.makeText(this, "Player iniciando, toque de novo", Toast.LENGTH_SHORT).show() }
                    else {
                        store.addHistory("videos", item)
                        videoId = item.id
                        videoTitle = item.title
                        position = 0
                        closePanel()
                        PipActivity.open(this)
                    }
                })
            }
        }
        fun forYou() {
            if (!isMusic && prefs.s("apikey").isEmpty()) return message("Abra o app e siga o Tutorial para colocar sua chave do YouTube.")
            message("Carregando…")
            Feed.forYou(this, isMusic, false) { r -> if (list.isAttachedToWindow) r.onSuccess { show(it) }.onFailure { message("Falha: ${it.message}") } }
        }
        search.setOnEditorActionListener { _, _, _ ->
            val query = search.text.toString().trim()
            val key = prefs.s("apikey")
            if (query.isNotEmpty() && (isMusic || key.isNotEmpty())) {
                store.addQuery(if (isMusic) "music" else "video", query)
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0)
                message("Buscando…")
                Net.run({ if (isMusic) Audius.search(query) else YouTube.search(key, query) }) { r -> if (list.isAttachedToWindow) r.onSuccess { show(it) }.onFailure { message("Falha: ${it.message}") } }
            }
            true
        }
        box.addView(ui.gap(ui.button("✦ Para você") { search.setText(""); forYou() }, 6))
        val height = minOf(ui.px(if (isMusic) 190 else 320), screenH() * (if (isMusic) 22 else 45) / 100)
        box.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, height))
        panel = box
        wm.addView(box, params(minOf(ui.px(320), screenW() - ui.px(16)), WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
            .apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = ui.px(36); softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN })
        ball.visibility = View.GONE
        if (prefs.animations) {
            box.alpha = 0f; box.scaleX = .9f; box.scaleY = .9f
            box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
        }
        box.post {
            forYou()
            if (typing) { search.requestFocus(); (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(search, InputMethodManager.SHOW_IMPLICIT) }
        }
    }
    private fun closePanel() {
        music?.release()
        music = null
        panel?.let { wm.removeView(it) }
        panel = null
        if (::ball.isInitialized) ball.visibility = View.VISIBLE
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!ready) return
        closePanel()
        clamp()
        wm.updateViewLayout(ball, ballParams)
    }
    override fun onDestroy() {
        if (ready) {
            closePanel()
            wm.removeView(ball)
            ready = false
        }
        running = false
        super.onDestroy()
    }
    companion object {
        var running = false
        var videoId = ""
        var videoTitle = ""
        var position = 0
        fun start(c: Context, action: String? = null) { c.startForegroundService(Intent(c, BubbleService::class.java).setAction(action)) }
        fun stop(c: Context) { c.stopService(Intent(c, BubbleService::class.java)) }
    }
}
