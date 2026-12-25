package app.nexplay.ui
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.util.Size
import android.widget.LinearLayout
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import app.nexplay.core.Images
import app.nexplay.core.Item
import app.nexplay.core.Prefs
import app.nexplay.core.Store
import app.nexplay.core.clock
import app.nexplay.media.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executors
class MusicView(private val ui: Ui, private val full: Boolean, onOpen: (() -> Unit)? = null) {
    private val c: Context = ui.c
    private val prefs = Prefs(c)
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var future: ListenableFuture<MediaController>? = null
    var controller: MediaController? = null
        private set
    private var tick: Runnable? = null
    val view: LinearLayout = ui.column(12).apply { background = ui.shape(radius = 22) }
    init {
        val side = if (full) minOf(c.resources.displayMetrics.widthPixels - ui.px(80), c.resources.displayMetrics.heightPixels * 38 / 100) else ui.px(56)
        val cover = ui.picture("", if (full) 24 else 14)
        val title = ui.text("Nada tocando", if (full) 21f else 15f, ui.fg, if (full) 2 else 1)
        val artist = ui.text("Escolha uma música", 13f, ui.dim, 1)
        if (full) {
            view.gravity = Gravity.CENTER_HORIZONTAL
            title.gravity = Gravity.CENTER
            artist.gravity = Gravity.CENTER
            view.addView(cover, LinearLayout.LayoutParams(side, side).apply { bottomMargin = ui.px(14) })
            view.addView(title)
            view.addView(artist)
        } else {
            val head = ui.row()
            head.addView(cover, LinearLayout.LayoutParams(side, side).apply { rightMargin = ui.px(12) })
            val info = ui.column()
            info.addView(title)
            info.addView(artist)
            head.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            if (onOpen != null) { ui.bouncy(head); head.setOnClickListener { onOpen() } }
            view.addView(head)
        }
        val time = ui.text("0:00 / 0:00", 11f, ui.dim)
        val seek = ui.slider(1000, 0, false) { val p = controller; if (p != null && p.duration > 0) p.seekTo(p.duration * it / 1000) }
        val play = ui.button("▶", true) { val p = controller; if (p != null) { if (p.isPlaying) p.pause() else p.play() } }
        val shuffle = ui.button("⇄") { val p = controller; if (p != null) p.shuffleModeEnabled = !p.shuffleModeEnabled }
        val repeat = ui.button("↻") { val p = controller; if (p != null) p.repeatMode = (p.repeatMode + 1) % 3 }
        val controls = ui.row()
        val previous = ui.button("⏮") { controller?.seekToPrevious() }
        val next = ui.button("⏭") { controller?.seekToNext() }
        (if (full) listOf(shuffle, previous, play, next, repeat) else listOf(previous, play, next))
            .forEach { controls.addView(ui.gap(it, 2, 1f)) }
        view.addView(seek)
        view.addView(time)
        view.addView(controls)
        if (full) {
            val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val volume = ui.slider(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), audio.getStreamVolume(AudioManager.STREAM_MUSIC)) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }
            val line = ui.row()
            line.addView(ui.text("Volume", 12f, ui.dim))
            line.addView(volume, LinearLayout.LayoutParams(0, -2, 1f))
            view.addView(line)
        }
        var shown: String? = null
        fun refresh(p: MediaController) {
            val m = p.mediaMetadata
            title.text = m.title ?: "Nada tocando"
            artist.text = m.artist ?: "Escolha uma música"
            play.text = if (p.isPlaying) "⏸" else "▶"
            shuffle.alpha = if (p.shuffleModeEnabled) 1f else .45f
            repeat.alpha = if (p.repeatMode == Player.REPEAT_MODE_OFF) .45f else 1f
            repeat.text = if (p.repeatMode == Player.REPEAT_MODE_ONE) "↻1" else "↻"
            val id = p.currentMediaItem?.mediaId
            if (id != shown) {
                shown = id
                cover.setImageDrawable(null)
                cover.tag = null
                val art = m.artworkUri
                if (!prefs.eco && art != null) Images.load(cover, art.toString())
                else if (!prefs.eco && id != null && id.startsWith("content:")) io.execute {
                    val bmp = runCatching { c.contentResolver.loadThumbnail(Uri.parse(id), Size(side, side), null) }.getOrNull()
                    main.post { if (shown == id) cover.setImageBitmap(bmp) }
                }
            }
        }
        future = PlaybackService.connect(c) { p ->
            controller = p
            p.addListener(object : Player.Listener { override fun onEvents(player: Player, events: Player.Events) { refresh(p) } })
            refresh(p)
            val run = object : Runnable {
                override fun run() {
                    val total = p.duration.coerceAtLeast(0)
                    if (!seek.isPressed) seek.progress = if (total > 0) (p.currentPosition * 1000 / total).toInt() else 0
                    time.text = "${clock((p.currentPosition / 1000).toInt())} / ${clock((total / 1000).toInt())}"
                    main.postDelayed(this, if (prefs.eco) 2000L else 1000L)
                }
            }
            tick = run
            main.post(run)
        }
    }
    fun play(list: List<Item>, index: Int): Boolean {
        val p = controller ?: return false
        p.setMediaItems(list.map { PlaybackService.mediaItem(it) }, index, 0)
        p.prepare()
        p.play()
        Store(c).addHistory("songs", list[index])
        return true
    }
    fun release() {
        tick?.let { main.removeCallbacks(it) }
        tick = null
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
    }
}
