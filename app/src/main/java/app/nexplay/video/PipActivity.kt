package app.nexplay.video
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Rational
import android.view.Gravity
import android.widget.TextView
import androidx.core.content.ContextCompat
import app.nexplay.R
import app.nexplay.media.PlaybackService
import app.nexplay.overlay.BubbleService
import app.nexplay.ui.MainActivity
class PipActivity : Activity() {
    private var web: VideoWeb? = null
    private val main = Handler(Looper.getMainLooper())
    private var entered = false
    private val actions = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == TOGGLE) web?.toggle()
            else if (Settings.canDrawOverlays(c)) BubbleService.start(c, "search")
            else startActivity(home().putExtra("search", true))
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            web?.status { pos, _ -> BubbleService.position = pos }
            main.postDelayed(this, 1500)
        }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        instance = this
        ContextCompat.registerReceiver(this, actions, IntentFilter(TOGGLE).apply { addAction(SEARCH) }, ContextCompat.RECEIVER_NOT_EXPORTED)
        load()
        main.postDelayed(tick, 3000)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        load()
        main.postDelayed({ if (!isInPictureInPictureMode) pip() }, 400)
    }
    private fun load() {
        web?.release()
        web = null
        if (BubbleService.videoId.isEmpty()) {
            setContentView(TextView(this).apply { text = "▶ NEXPLAY\ntoque e use a lupa"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(23, 24, 29)) })
        } else {
            PlaybackService.active?.pause()
            web = VideoWeb(this, BubbleService.videoId, BubbleService.position, true).also { setContentView(it) }
        }
    }
    private fun home() = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    private fun action(icon: Int, name: String, pending: PendingIntent) = RemoteAction(Icon.createWithResource(this, icon), name, name, pending)
    private fun broadcast(code: Int, name: String) = PendingIntent.getBroadcast(this, code, Intent(name).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
    private fun pipParams() = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).setActions(listOf(
        action(R.drawable.ic_home, "Página inicial", PendingIntent.getActivity(this, 3, home(), PendingIntent.FLAG_IMMUTABLE)),
        action(R.drawable.ic_playpause, "Tocar ou pausar", broadcast(1, TOGGLE)),
        action(R.drawable.ic_search, "Pesquisar", broadcast(2, SEARCH)))).build()
    private fun pip() { runCatching { enterPictureInPictureMode(pipParams()) } }
    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus && !entered) { entered = true; pip() }
    }
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pip()
    }
    override fun onPictureInPictureModeChanged(inPip: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(inPip, config)
        small = inPip
    }
    override fun onStop() {
        super.onStop()
        web?.pause()
        finishAndRemoveTask()
    }
    override fun onDestroy() {
        main.removeCallbacks(tick)
        unregisterReceiver(actions)
        web?.release()
        web = null
        if (instance === this) { instance = null; small = false }
        super.onDestroy()
    }
    companion object {
        private const val TOGGLE = "app.nexplay.TOGGLE"
        private const val SEARCH = "app.nexplay.SEARCH"
        private var instance: PipActivity? = null
        private var small = false
        val active get() = instance != null
        fun open(c: Context) = c.startActivity(Intent(c, PipActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        fun close() { instance?.finishAndRemoveTask() }
    }
}
